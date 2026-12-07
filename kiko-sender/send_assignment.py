#!/usr/bin/env python3
"""
send_assignment.py — send a filming assignment to the News Prompter app.

What it does
  1. Saves the assignment (headline + full script) in Firestore: assignments/<assignment_id>
  2. Sends a high-priority FCM data message to the app (topic "newsprompter" by default)
     with assignment_id + headline, plus the full script when it fits in the push.
     If the script is too big for a push, the app fetches it from Firestore.

Credentials (never hard-coded):
  NEWS_PROMPTER_SERVICE_ACCOUNT   path to the Firebase service-account JSON file,
                                  or the JSON text itself
  (falls back to GOOGLE_APPLICATION_CREDENTIALS if that is set instead)

Examples
  python send_assignment.py --headline "Breaking: storm reaches the coast" --script-file story.txt
  python send_assignment.py --headline "عاجل: ..." --script "النص الكامل هنا"
  python send_assignment.py --headline "Test" --script "Hello" --dry-run
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import os
import secrets
import sys
from pathlib import Path

DEFAULT_TOPIC = "newsprompter"          # must match CloudConfig.TOPIC in the app
COLLECTION = "assignments"              # must match CloudConfig.ASSIGNMENTS_COLLECTION
# FCM data payloads are limited to 4096 bytes. Keep a safety margin for keys/overhead.
INLINE_SCRIPT_LIMIT_BYTES = 3000
FIRESTORE_DOC_LIMIT_BYTES = 900_000     # Firestore hard limit is 1 MiB per document


def die(message: str, code: int = 1) -> None:
    print(f"Error: {message}", file=sys.stderr)
    sys.exit(code)


def load_credentials():
    from firebase_admin import credentials

    raw = os.environ.get("NEWS_PROMPTER_SERVICE_ACCOUNT", "").strip()
    if raw:
        if raw.startswith("{"):
            try:
                return credentials.Certificate(json.loads(raw))
            except ValueError as exc:
                die(f"NEWS_PROMPTER_SERVICE_ACCOUNT contains invalid JSON ({exc}).")
        path = Path(raw).expanduser()
        if not path.is_file():
            die(f"NEWS_PROMPTER_SERVICE_ACCOUNT points to '{path}', which does not exist.")
        return credentials.Certificate(str(path))

    gac = os.environ.get("GOOGLE_APPLICATION_CREDENTIALS", "").strip()
    if gac:
        path = Path(gac).expanduser()
        if not path.is_file():
            die(f"GOOGLE_APPLICATION_CREDENTIALS points to '{path}', which does not exist.")
        return credentials.Certificate(str(path))

    die(
        "No Firebase credentials. Set NEWS_PROMPTER_SERVICE_ACCOUNT to the path of your "
        "service-account JSON (Firebase console > Project settings > Service accounts > "
        "Generate new private key)."
    )


def make_assignment_id(now: dt.datetime) -> str:
    # Readable, sortable and safe for Storage paths: 20261207-143705-a1b2c3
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


def build_data(assignment_id: str, headline: str, script: str, created_ms: int) -> tuple[dict, bool]:
    data = {
        "type": "assignment",
        "assignment_id": assignment_id,
        "headline": headline,
        "created_at": str(created_ms),
    }
    with_script = dict(data, script=script)
    size = len(json.dumps(with_script, ensure_ascii=False).encode("utf-8"))
    if size <= INLINE_SCRIPT_LIMIT_BYTES:
        return with_script, True
    return data, False


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Send a filming assignment to the News Prompter app.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__.split("Examples", 1)[-1] if __doc__ else None,
    )
    parser.add_argument("--headline", required=True, help="Headline shown in the notification and inbox.")
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--script-file", help="Path to a UTF-8 text file with the full script (one paragraph per line).")
    source.add_argument("--script", help="The full script as text.")
    parser.add_argument("--id", dest="assignment_id", help="Custom assignment id (default: timestamp + random suffix).")
    target = parser.add_mutually_exclusive_group()
    target.add_argument("--topic", default=DEFAULT_TOPIC, help=f"FCM topic (default: {DEFAULT_TOPIC}).")
    target.add_argument("--token", help="Send to one device token instead of the topic (shown in the app's Settings).")
    parser.add_argument("--dry-run", action="store_true",
                        help="Validate everything with Firebase but don't save the assignment or deliver the push.")
    args = parser.parse_args()

    headline = args.headline.strip()
    if not headline:
        die("The headline is empty.")
    if len(headline) > 300:
        die("The headline is longer than 300 characters; please shorten it.")
    script = read_script(args)
    if len(script.encode("utf-8")) > FIRESTORE_DOC_LIMIT_BYTES:
        die("The script is too large (over ~900 KB).")

    try:
        import firebase_admin
        from firebase_admin import firestore, messaging
    except ImportError:
        die("firebase-admin is not installed. Run: pip install -r requirements.txt")

    cred = load_credentials()
    firebase_admin.initialize_app(cred)

    now = dt.datetime.now()
    created_ms = int(now.timestamp() * 1000)
    assignment_id = (args.assignment_id or make_assignment_id(now)).strip()
    if "/" in assignment_id or not assignment_id:
        die("--id must be non-empty and must not contain '/'.")

    if not args.dry_run:
        db = firestore.client()
        db.collection(COLLECTION).document(assignment_id).set({
            "headline": headline,
            "script": script,
            "createdAt": firestore.SERVER_TIMESTAMP,
            "createdAtMs": created_ms,
            "source": "kiko-sender",
        })
        print(f"Saved Firestore document {COLLECTION}/{assignment_id}")

    data, inline = build_data(assignment_id, headline, script, created_ms)
    message = messaging.Message(
        data=data,
        android=messaging.AndroidConfig(priority="high", ttl=dt.timedelta(hours=24)),
        topic=None if args.token else args.topic,
        token=args.token,
    )
    message_id = messaging.send(message, dry_run=args.dry_run)

    where = f"device token {args.token[:12]}…" if args.token else f"topic '{args.topic}'"
    print(("[DRY RUN] Validated" if args.dry_run else "Sent") + f" push to {where}: {message_id}")
    print(f"  assignment_id : {assignment_id}")
    print(f"  headline      : {headline}")
    print("  script        : " + ("inside the push" if inline else "too large for a push — the app fetches it from Firestore"))
    print(f"  recordings go : recordings/{assignment_id}/<timestamp>.mp4")


if __name__ == "__main__":
    main()
