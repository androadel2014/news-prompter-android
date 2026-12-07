"""
Shared helpers for the kiko-sender tools: Google Drive (assistant OAuth) and Firebase (FCM).

Environment variables
  NEWS_PROMPTER_DRIVE_CLIENT_SECRETS  OAuth client file ("Desktop app" client from Google Cloud)
                                      default: ./client_secret.json (next to these scripts)
  NEWS_PROMPTER_DRIVE_TOKEN           where the assistant's Drive login is cached
                                      default: ~/.config/news-prompter/drive-token.json
  NEWS_PROMPTER_SERVICE_ACCOUNT       Firebase service-account key (path or JSON text) — used ONLY for FCM
  NEWS_PROMPTER_ROOT_FOLDER           override the folder IDs below if the folders ever move
  NEWS_PROMPTER_ASSIGNMENTS_FOLDER
  NEWS_PROMPTER_RECORDINGS_FOLDER
"""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent

# Must match app/src/main/java/.../drive/DriveConfig.kt
ROOT_FOLDER_ID = os.environ.get("NEWS_PROMPTER_ROOT_FOLDER", "1TGj5nADXIIUkHD19-9daPMuojsupneto")
RECORDINGS_FOLDER_ID = os.environ.get("NEWS_PROMPTER_RECORDINGS_FOLDER", "1us27jLYODf7DZedXeNTHe0ZlJl6LIR4D")
ASSIGNMENTS_FOLDER_ID = os.environ.get("NEWS_PROMPTER_ASSIGNMENTS_FOLDER", "1aF4zJ5_8e4LP6Ru-DmOZpogMsdI7-dyx")
FCM_TOKEN_FILE = "fcm-token.txt"

DRIVE_SCOPES = ["https://www.googleapis.com/auth/drive"]


def die(message: str, code: int = 1) -> None:
    print(f"Error: {message}", file=sys.stderr)
    sys.exit(code)


def drive_service():
    """Drive v3 client logged in as the assistant (browser sign-in the first time, cached after)."""
    try:
        from google.auth.transport.requests import Request
        from google.oauth2.credentials import Credentials
        from google_auth_oauthlib.flow import InstalledAppFlow
        from googleapiclient.discovery import build
    except ImportError:
        die("Google libraries are not installed. Run: pip install -r requirements.txt")

    secrets_path = Path(os.environ.get("NEWS_PROMPTER_DRIVE_CLIENT_SECRETS", HERE / "client_secret.json")).expanduser()
    token_path = Path(os.environ.get("NEWS_PROMPTER_DRIVE_TOKEN", "~/.config/news-prompter/drive-token.json")).expanduser()

    creds = None
    if token_path.is_file():
        creds = Credentials.from_authorized_user_file(str(token_path), DRIVE_SCOPES)
    if creds and creds.expired and creds.refresh_token:
        try:
            creds.refresh(Request())
        except Exception:  # revoked or expired refresh token → sign in again
            creds = None
    if not creds or not creds.valid:
        if not secrets_path.is_file():
            die(
                f"Drive OAuth client file not found: {secrets_path}\n"
                "Create a 'Desktop app' OAuth client in Google Cloud (README → Google Cloud step 5), "
                "download it as client_secret.json, or set NEWS_PROMPTER_DRIVE_CLIENT_SECRETS."
            )
        flow = InstalledAppFlow.from_client_secrets_file(str(secrets_path), DRIVE_SCOPES)
        print("Opening a browser to sign in to Google Drive (first run only)…")
        creds = flow.run_local_server(port=0, open_browser=True)
        token_path.parent.mkdir(parents=True, exist_ok=True)
        token_path.write_text(creds.to_json(), encoding="utf-8")
        try:
            os.chmod(token_path, 0o600)
        except OSError:
            pass
    return build("drive", "v3", credentials=creds, cache_discovery=False)


def list_folder(service, folder_id: str, extra_query: str | None = None, order_by: str = "createdTime desc"):
    q = f"'{folder_id}' in parents and trashed = false"
    if extra_query:
        q += f" and ({extra_query})"
    files, page = [], None
    while True:
        resp = service.files().list(
            q=q, orderBy=order_by, pageSize=200, pageToken=page,
            fields="nextPageToken, files(id, name, mimeType, size, createdTime, modifiedTime)",
            supportsAllDrives=True, includeItemsFromAllDrives=True,
        ).execute()
        files.extend(resp.get("files", []))
        page = resp.get("nextPageToken")
        if not page:
            return files


def init_firebase():
    """Initialises firebase_admin with the service account (FCM only)."""
    try:
        import firebase_admin
        from firebase_admin import credentials
    except ImportError:
        die("firebase-admin is not installed. Run: pip install -r requirements.txt")

    raw = os.environ.get("NEWS_PROMPTER_SERVICE_ACCOUNT", "").strip() or \
        os.environ.get("GOOGLE_APPLICATION_CREDENTIALS", "").strip()
    if not raw:
        die(
            "No Firebase credentials. Set NEWS_PROMPTER_SERVICE_ACCOUNT to the service-account JSON "
            "(Firebase console > Project settings > Service accounts > Generate new private key)."
        )
    if raw.startswith("{"):
        try:
            cred = credentials.Certificate(json.loads(raw))
        except ValueError as exc:
            die(f"NEWS_PROMPTER_SERVICE_ACCOUNT contains invalid JSON ({exc}).")
    else:
        path = Path(raw).expanduser()
        if not path.is_file():
            die(f"Service-account file not found: {path}")
        cred = credentials.Certificate(str(path))
    if not firebase_admin._apps:
        firebase_admin.initialize_app(cred)
