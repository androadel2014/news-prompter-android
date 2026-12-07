#!/usr/bin/env python3
"""
download_recordings.py — download new videos from News Prompter / Recordings in Google Drive.

The app names uploads "<assignment_id or free>__<yyyyMMdd-HHmmss>.mp4".
Files already downloaded with the same size are skipped, so it's safe to run repeatedly.

Examples
  python download_recordings.py                          # everything new → ./downloads/
  python download_recordings.py --assignment 20261207-143705-a1b2c3
  python download_recordings.py --list                   # just show what's in Drive
  python download_recordings.py --out ~/Videos/news
"""

from __future__ import annotations

import argparse
import io
import sys
from pathlib import Path

from drive_common import RECORDINGS_FOLDER_ID, die, drive_service, list_folder


def main() -> None:
    parser = argparse.ArgumentParser(description="Download News Prompter recordings from Google Drive.")
    parser.add_argument("--out", default="downloads", help="Folder to save videos into (default: ./downloads).")
    parser.add_argument("--assignment", help="Only videos for this assignment id (use 'free' for free recordings).")
    parser.add_argument("--list", action="store_true", help="Only list what's in Drive; don't download.")
    args = parser.parse_args()

    service = drive_service()
    query = "mimeType contains 'video/' or name contains '.mp4'"
    if args.assignment:
        query = f"name contains '{args.assignment.replace(chr(39), '')}__'"
    files = [f for f in list_folder(service, RECORDINGS_FOLDER_ID, query) if f["name"].lower().endswith(".mp4")]
    if args.assignment:
        files = [f for f in files if f["name"].startswith(args.assignment + "__")]
    if not files:
        print("No recordings found in News Prompter / Recordings.")
        return

    from googleapiclient.http import MediaIoBaseDownload

    out_root = Path(args.out).expanduser()
    downloaded = skipped = 0
    for f in sorted(files, key=lambda x: x["name"]):
        size = int(f.get("size", 0))
        mb = size / (1024 * 1024)
        if args.list:
            print(f"{f['name']}  ({mb:.1f} MB)  uploaded {f.get('createdTime', '')}")
            continue
        target = out_root / f["name"]
        if target.exists() and target.stat().st_size == size:
            skipped += 1
            continue
        out_root.mkdir(parents=True, exist_ok=True)
        print(f"Downloading {f['name']} ({mb:.1f} MB)…", flush=True)
        partial = target.with_suffix(".mp4.part")
        with io.FileIO(partial, "wb") as fh:
            request = service.files().get_media(fileId=f["id"], supportsAllDrives=True)
            downloader = MediaIoBaseDownload(fh, request, chunksize=16 * 1024 * 1024)
            done = False
            while not done:
                status, done = downloader.next_chunk()
                if status:
                    print(f"  {int(status.progress() * 100)}%", end="\r", flush=True)
        partial.replace(target)
        downloaded += 1
        print(f"  saved {target}")

    if not args.list:
        print(f"Done. {downloaded} downloaded, {skipped} already present → {out_root.resolve()}")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(130)
