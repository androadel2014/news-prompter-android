#!/usr/bin/env python3
"""
download_recordings.py — download videos uploaded by the News Prompter app.

Videos live in Firebase Storage at:
    recordings/<assignment_id or 'free'>/<yyyy-MM-dd_HH-mm-ss>.mp4

Files already downloaded (same size) are skipped, so it is safe to run repeatedly.

Credentials: same as send_assignment.py (NEWS_PROMPTER_SERVICE_ACCOUNT).
Bucket:      NEWS_PROMPTER_BUCKET, or --bucket, or "<project_id>.firebasestorage.app"
             (older projects use "<project_id>.appspot.com"; see google-services.json "storage_bucket").

Examples
  python download_recordings.py
  python download_recordings.py --assignment 20261207-143705-a1b2c3
  python download_recordings.py --out ~/Videos/news --list
"""

from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

from send_assignment import die, load_credentials


def main() -> None:
    parser = argparse.ArgumentParser(description="Download News Prompter recordings from Firebase Storage.")
    parser.add_argument("--out", default="downloads", help="Folder to save videos into (default: ./downloads).")
    parser.add_argument("--assignment", help="Only this assignment id (use 'free' for free recordings).")
    parser.add_argument("--bucket", help="Storage bucket name (overrides NEWS_PROMPTER_BUCKET).")
    parser.add_argument("--list", action="store_true", help="Only list what's in the cloud; don't download.")
    args = parser.parse_args()

    try:
        import firebase_admin
        from firebase_admin import storage
    except ImportError:
        die("firebase-admin is not installed. Run: pip install -r requirements.txt")

    cred = load_credentials()
    bucket_name = args.bucket or os.environ.get("NEWS_PROMPTER_BUCKET", "").strip()
    if not bucket_name:
        project_id = getattr(cred, "project_id", None)
        if not project_id:
            die("Can't work out the bucket name. Pass --bucket or set NEWS_PROMPTER_BUCKET.")
        bucket_name = f"{project_id}.firebasestorage.app"
    firebase_admin.initialize_app(cred, {"storageBucket": bucket_name})
    bucket = storage.bucket()

    prefix = "recordings/" + (f"{args.assignment.strip('/')}/" if args.assignment else "")
    blobs = [b for b in bucket.list_blobs(prefix=prefix) if b.name.endswith(".mp4")]
    if not blobs:
        print(f"No recordings found under gs://{bucket_name}/{prefix}")
        return

    out_root = Path(args.out).expanduser()
    downloaded = skipped = 0
    for blob in sorted(blobs, key=lambda b: b.name):
        size_mb = (blob.size or 0) / (1024 * 1024)
        meta = blob.metadata or {}
        title = meta.get("scriptTitle", "")
        if args.list:
            print(f"{blob.name}  ({size_mb:.1f} MB)  {title}")
            continue
        target = out_root / Path(blob.name).relative_to("recordings")
        if target.exists() and target.stat().st_size == blob.size:
            skipped += 1
            continue
        target.parent.mkdir(parents=True, exist_ok=True)
        print(f"Downloading {blob.name} ({size_mb:.1f} MB) {title}")
        blob.download_to_filename(str(target))
        downloaded += 1

    if not args.list:
        print(f"Done. {downloaded} downloaded, {skipped} already present → {out_root.resolve()}")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(130)
