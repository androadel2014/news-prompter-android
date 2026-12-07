#!/usr/bin/env python3
"""
send_assignment.py — send a filming assignment to the News Prompter app.

What it does
  1. Writes the assignment as one JSON file into Google Drive:
       News Prompter / Assignments / <assignment_id>.json
       {"id": "...", "headline": "...", "script": "...", "created_at": "2026-12-07T19:37:05Z"}
  2. Reads the phone's push address from News Prompter / fcm-token.txt
  3. Sends a high-priority FCM data message {"assignment_id", "headline"}.
     The phone shows a heads-up notification; tapping it opens the script, ready to film.

Credentials (never hard-coded): see drive_common.py
  Drive  → assistant OAuth ("Desktop app" client_secret.json, browser sign-in once)
  FCM    → NEWS_PROMPTER_SERVICE_ACCOUNT (Firebase service-account key)

Examples
  python send_assignment.py --headline "Breaking: storm reaches the coast" --script-file story.txt
  python send_assignment.py --headline "عاجل: ..." --script "الفقرة الأولى"
  python send_assignment.py --headline "Test" --script-file example_script.txt --dry-run
  python send_assignment.py --headline "Quiet one" --script-file story.txt --no-push
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import re
import secrets
import sys
from pathlib import Path

from drive_common import (
    ASSIGNMENTS_FOLDER_ID, FCM_TOKEN_FILE, ROOT_FOLDER_ID,
    die, drive_service, init_firebase, list_folder,
)


def make_assignment_id(now: dt.datetime) -> str:
    # Readable, sortable, safe for file names: 20261207-143705-a1b2c3
    return now.strftime("%Y%m%d-%H%M%S") + "-" + secrets.token_hex(3)


def read_script(args: argparse.Namespace) -> str:
    if args.script_file:
        path = Path(args.script_file).expanduser()
        if not path.is_file():
            die(f"Script file not found: {path}")
        text = path.read_text(encoding="utf-8-sig")
    else:
        text = args.script
    text = text.replace("\r\n", "\n").strip()
    if not text:
        die("The script is empty.")
    return text


def read_fcm_token(service) -> str:
    files = list_folder(service, ROOT_FOLDER_ID, f"name = '{FCM_TOKEN_FILE}'", order_by="modifiedTime desc")
    if not files:
        die(
            f"No {FCM_TOKEN_FILE} in the News Prompter Drive folder yet. Open the app on the phone and "
            "sign in with Google (it writes the file), or pass --token / --topic."
        )
    data = service.files().get_media(fileId=files[0]["id"], supportsAllDrives=True).execute()
    token = data.decode("utf-8").strip()
    if not token:
        die(f"{FCM_TOKEN_FILE} is empty. Open the app → Settings → Re-send to Drive.")
    return token


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Send a filming assignment to the News Prompter app (Google Drive + FCM).",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="Examples" + __doc__.split("Examples", 1)[-1] if __doc__ else None,
    )
    parser.add_argument("--headline", required=True, help="Headline shown in the notification and inbox.")
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--script-file", help="UTF-8 text file with the full script (one paragraph per line).")
    source.add_argument("--script", help="The full script as text.")
    parser.add_argument("--id", dest="assignment_id", help="Custom assignment id (default: timestamp + random suffix).")
    target = parser.add_mutually_exclusive_group()
    target.add_argument("--token", help="Push to this FCM token instead of the one in fcm-token.txt.")
    target.add_argument("--topic", help="Push to an FCM topic instead (the app also listens on 'newsprompter').")
    parser.add_argument("--no-push", action="store_true", help="Only write the file to Drive; don't send a push.")
    parser.add_argument("--dry-run", action="store_true",
                        help="Don't write to Drive; validate the push with Firebase without delivering it.")
    args = parser.parse_args()

    headline = args.headline.strip()
    if not headline:
        die("The headline is empty.")
    script = read_script(args)

    now = dt.datetime.now(dt.timezone.utc)
    assignment_id = (args.assignment_id or make_assignment_id(now.astimezone())).strip()
    if not assignment_id or not re.fullmatch(r"[A-Za-z0-9_\-]+", assignment_id):
        die("--id may only contain letters, digits, '-' and '_'.")

    payload = {
        "id": assignment_id,
        "headline": headline,
        "script": script,
        "created_at": now.replace(microsecond=0).isoformat().replace("+00:00", "Z"),
    }

    service = drive_service()

    if args.dry_run:
        print(f"[DRY RUN] Would write Assignments/{assignment_id}.json ({len(script)} characters).")
    else:
        from googleapiclient.http import MediaInMemoryUpload
        body = json.dumps(payload, ensure_ascii=False, indent=2).encode("utf-8")
        created = service.files().create(
            body={"name": f"{assignment_id}.json", "parents": [ASSIGNMENTS_FOLDER_ID], "mimeType": "application/json"},
            media_body=MediaInMemoryUpload(body, mimetype="application/json", resumable=False),
            fields="id, name", supportsAllDrives=True,
        ).execute()
        print(f"Saved Drive file Assignments/{created['name']} (id {created['id']})")

    if args.no_push:
        print("Push skipped (--no-push). The phone will see it on its next 'Check for new'.")
        return

    init_firebase()
    from firebase_admin import messaging

    token = None if args.topic else (args.token or read_fcm_token(service))
    message = messaging.Message(
        data={"assignment_id": assignment_id, "headline": headline},
        android=messaging.AndroidConfig(priority="high", ttl=dt.timedelta(hours=24)),
        token=token,
        topic=args.topic if not token else None,
    )
    try:
        message_id = messaging.send(message, dry_run=args.dry_run)
    except messaging.UnregisteredError:
        die("FCM says the phone's token is no longer valid. Open the app once (it re-saves fcm-token.txt), then retry.")
    where = f"topic '{args.topic}'" if args.topic else f"token {token[:14]}…"
    print(("[DRY RUN] Validated" if args.dry_run else "Sent") + f" push to {where}: {message_id}")
    print(f"  assignment_id : {assignment_id}")
    print(f"  headline      : {headline}")
    print(f"  video will be : Recordings/{assignment_id}__<yyyyMMdd-HHmmss>.mp4")
    print(f"  after upload  : Assignments/DONE_{assignment_id}.json")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(130)
