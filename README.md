# News Prompter (v1.0.7+)

News Prompter is a teleprompter and camera app for Android. It is built for a news YouTuber who films himself selfie-style:

- **Read while you film.** The controls match the owner's web teleprompter, `teleprompter-v5.html`. A small portrait camera preview sits above or below the script.
- **Record inside the app.** Front camera by default, back camera available, with **START / STOP VIDEO RECORDING**, a timer and a REC badge.
- **Assignments via Google Drive + push.** The assistant drops a JSON file into the owner's Drive and sends a push. Tapping the notification opens the script in the prompter, ready to film.
- **Upload-back to Google Drive.** Finished videos go to *News Prompter › Recordings* with resumable uploads. The assignment file is then renamed `DONE_…`.

Built with Kotlin, Jetpack Compose, CameraX, WorkManager, Google Identity Services (Drive access) and Firebase Cloud Messaging (**push only**). Minimum Android version is 8.0 (API 26); the app targets API 36.

> **What changed from 1.0.6:** Firestore, Firebase Storage and anonymous Auth are gone. Google Drive is now the backend, and Firebase is only used for push. The prompter now has exact parity with the HTML. The camera preview is a small, undistorted portrait box. Recordings that were still waiting in 1.0.6 upload to Drive automatically after the update.

---

## Contents
1. [Prompter: parity with teleprompter-v5.html](#prompter-parity-with-teleprompter-v5html)
2. [Camera](#camera)
3. [How the Drive backend works](#how-the-drive-backend-works)
4. [Build it](#build-it)
5. [One-time setup: Firebase (push only)](#one-time-setup-firebase-push-only)
6. [One-time setup: Google Cloud (Drive access)](#one-time-setup-google-cloud-drive-access)
7. [GitHub Actions: signed AAB](#github-actions-signed-aab)
8. [Google Play internal testing](#google-play-internal-testing)
9. [Push message format](#push-message-format)
10. [kiko-sender (assistant side)](#kiko-sender-assistant-side)
11. [Project layout](#project-layout)

---

## Prompter: parity with teleprompter-v5.html

| # | HTML control | In the app |
|---|---|---|
| 1 | Script dropdown (`#scriptSel`) | A dropdown at the top of the control bar with two labeled groups, **Scripts** and **Assignments**. Choosing one loads it at the top, paused (same as `load()`). |
| 2 | ▶ Play / ⏸ Pause | Smooth scrolling, updated every frame, using **the HTML formula**: `pos += speed × min(dt, 0.05 s)` with CSS px = dp. It stops at the end (`scrollTop ≥ max − 2`). |
| 3 | ⏮ previous / next ⏭ paragraph | Instant jump to `offsetTop − guide + 10`. The current paragraph is the last one where `offsetTop − guide ≤ scrollTop + 20`. |
| 4 | ↺ restart | `scrollTop = 0`. Playback keeps its current state, as in the HTML. |
| 5 | Speed slider 5–220, step 1, default 38, with ➖ ➕ | Same range and default. ➖ ➕ change it by **exactly 1** per tap (the HTML file steps by 5; the owner's ±1 rule wins). |
| 6 | Font slider 26–80, default 44, with ➖ ➕ | Same range and default; ➖ ➕ change it by **exactly 1** (the HTML steps by 2). |
| 7 | Tap a paragraph | Jumps the scroll to that paragraph, using the same formula as #3. |
| 8 | Guide at 38% | A 2 dp gold line at 38% of the **script area** with a ◀ marker on the right, as in the HTML. |
| 9 | 🪞 Mirror | Flips each paragraph horizontally (`scaleX(-1)`), as in the HTML. |
| 10 | ⛶ Fullscreen | Hides the status and navigation bars. Its label shows On/Off. |
| 11 | 🔆 Screen awake: yes/no | A toggle whose label shows its state; **default Off**. The screen **always** stays on while playing or recording, whatever the toggle says. |
| 12 | Hide bar | **Hide controls** collapses the bar. A slim strip keeps **Show controls**, Play/Pause and Record. The back gesture also brings the bar back. |
| 13 | Arabic RTL + persistence | Direction is set per paragraph, so Arabic is right-to-left and right-aligned. Speed, font, mirror, fullscreen, screen awake, camera on/off, front/back, camera position and hidden bar all persist. |

Also ported from the HTML:
- Layout values: text padding 25% top, 65% bottom and 6% at the sides; line height 1.9; a 1.2em gap after each paragraph; weight 600; text colour `#f5edd8`.
- **Dragging the text while it plays pauses the auto-scroll** and keeps your new position, as in the HTML.

---

## Camera
- **Portrait, never distorted.** Preview and video both use the camera's 16:9 stream, held upright as 9:16. They are shown in a 9:16 box with "fill center" scaling, so the picture is never stretched or squeezed. The app is locked to portrait.
- **Small.** The camera strip takes about 28% of the area, between 120 and 230 dp. The script gets the rest.
- **Above or below.** An always-visible **Camera position: Camera above script / Camera below script** toggle sits at the top of the control bar. It applies instantly and is remembered. It is locked while recording.
- Front camera by default, with a **Switch to back camera** button, plus **● START VIDEO RECORDING / ■ STOP VIDEO RECORDING 00:42**, a pulsing **REC** badge and a red frame.
- Leaving mid-recording asks first, and the footage recorded so far is saved.

---

## How the Drive backend works

The owner's Drive already has this layout, and the app uses these folder IDs (`drive/DriveConfig.kt`):

| Folder | ID | Used for |
|---|---|---|
| News Prompter (root) | `1TGj5nADXIIUkHD19-9daPMuojsupneto` | `fcm-token.txt`, the phone's push address |
| Recordings | `1us27jLYODf7DZedXeNTHe0ZlJl6LIR4D` | Videos uploaded by the app |
| Assignments | `1aF4zJ5_8e4LP6Ru-DmOZpogMsdI7-dyx` | One JSON file per assignment, written by the assistant |

- **Sign-in:** Google sign-in for `andrewadel982023@gmail.com` with the **full Drive scope** (`https://www.googleapis.com/auth/drive`). The app must read files that the assistant writes. It uses Google Identity Services' `AuthorizationClient`, so background uploads get fresh tokens silently.
- **Assignments:** each file in *Assignments* is `{"id": "...", "headline": "...", "script": "...", "created_at": "..."}`. `created_at` may be ISO-8601 or epoch seconds/ms. The inbox lists them newest first. **Check for new** re-reads the folder, and only new or changed files are downloaded.
- **Done marking:** after the video for an assignment has **finished uploading**, the app renames that assignment's file to `DONE_<name>`. Doing it after the upload, rather than at the moment filming stops, means the assistant never sees `DONE_` before the video exists. If the phone is offline, the rename waits and retries.
- **Upload-back:** each video becomes `<assignmentId or free>__<yyyyMMdd-HHmmss>.mp4` in *Recordings*. It is sent as a resumable Drive upload in 8 MiB chunks, with the session saved after every chunk. States are shown as **Waiting to upload**, **Uploading… n%** and **Uploaded**.
- **Push address handoff:** on sign-in and on every FCM token refresh, the app writes `fcm-token.txt` into the root folder, creating or overwriting it.
- **Push:** `{"assignment_id", "headline"}`. On arrival the app refreshes Drive, then shows a heads-up notification. Tapping it opens the prompter on that assignment.
- **Offline / signed out:** the prompter and camera work fully. Recordings queue on the phone and upload as soon as Drive is available.

---

## Build it

**On GitHub:** push to `main`, or use *Actions → Build signed AAB → Run workflow*.

**Locally:** open the folder in Android Studio (JDK 17 or newer), then run `./gradlew :app:assembleDebug`. For a signed release bundle, create `keystore.properties` in the project root (it is git-ignored):
```properties
storeFile=/absolute/path/upload-keystore.jks
storePassword=...
keyAlias=upload
keyPassword=...
```
Then run `./gradlew :app:bundleRelease`.

**Versioning:** `versionCode = max(7, GitHub run number)` and `versionName = 1.0.<versionCode>`. Every build is therefore above the live 1.0.6 (6), and every CI run is higher than the last. The floor is `MIN_VERSION_CODE` in `app/build.gradle.kts`.

The app builds with the placeholder `app/google-services.json`, but pushes only work with the real file (project `news-prompter-28639`). Supply it with the `GOOGLE_SERVICES_JSON` secret or commit it.

---

## One-time setup: Firebase (push only)

In the Firebase console, project **news-prompter-28639**:
1. *Project settings → General*: an Android app with package `com.andrewmetry.newsprompter` must exist. Download its `google-services.json`.
2. Put the file's full text into the GitHub secret **`GOOGLE_SERVICES_JSON`**, or replace `app/google-services.json` and commit it.
3. *Project settings → Cloud Messaging*: **Firebase Cloud Messaging API (V1)** should show *Enabled*.
4. *Project settings → Service accounts → Generate new private key*. Give that JSON to the assistant as `NEWS_PROMPTER_SERVICE_ACCOUNT`. It is used **only** to send pushes.

Firestore, Storage and Authentication are **not used any more**. You can leave them as they are or delete them.

---

## One-time setup: Google Cloud (Drive access)

The Firebase project is also a Google Cloud project. Open <https://console.cloud.google.com> and select **news-prompter-28639**.

1. **Enable the Drive API.** Go to *APIs & Services → Library → Google Drive API → Enable*.
2. **Set up the consent screen.** Go to *APIs & Services → OAuth consent screen* (or *Google Auth Platform*):
   - User type **External**. Fill in the app name, support email and developer email.
   - **Data access / Scopes:** add `https://www.googleapis.com/auth/drive`.
   - **Audience / Test users:** add `andrewadel982023@gmail.com`, plus the assistant's Google account if it's different.
   - A personal app doesn't need Google verification. While the app is in **Testing**, Google may ask testers to sign in again after a few days. If that becomes annoying, click **Publish app**. Unverified apps with under 100 users still work; Google shows an "unverified app" screen, and you tap *Advanced → Continue*.
3. **Get the SHA-1 fingerprints.** The app is identified by its signing certificate:
   - **Play App Signing key** (needed for installs from Play): Play Console → your app → *Test and release → Setup → App signing* → copy **SHA-1** under *App signing key certificate*.
   - **Upload key** (needed only to sideload a CI-built APK): `keytool -list -v -keystore upload-keystore.jks -alias upload`, then copy the SHA-1.
4. **Create Android OAuth clients.** Go to *APIs & Services → Credentials → Create credentials → OAuth client ID → Android*. Use package `com.andrewmetry.newsprompter` and the SHA-1 from step 3. Create **one client per SHA-1**; at least create the Play App Signing one. No client ID goes into the app, because Google matches it by package and SHA-1. If this step is missing, the app shows "Google sign-in isn't set up for this app build yet".
5. **Create the assistant's OAuth client.** Go to *Credentials → Create credentials → OAuth client ID → **Desktop app***. Download the JSON as `kiko-sender/client_secret.json`; it is git-ignored.
6. **Check sharing.** The three folders belong to `andrewadel982023@gmail.com`. If the assistant uses a **different** Google account, share the *News Prompter* folder with it as **Editor**.

---

## GitHub Actions: signed AAB

The workflow is `.github/workflows/build.yml`. It sets up JDK 17, the Android SDK and Gradle, then writes `google-services.json` from the secret if one is set. It decodes the keystore, runs `bundleRelease` with `VERSION_CODE = run number` (floored at 7), verifies the signature, and uploads the **AAB** and R8 mapping as artifacts.

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Base64 of the upload keystore (`base64 -w 0 upload-keystore.jks`) |
| `KEY_ALIAS` | Key alias, e.g. `upload` |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password |
| `GOOGLE_SERVICES_JSON` | Full text of the real `google-services.json` (news-prompter-28639) |

Create an upload keystore once with:
`keytool -genkeypair -v -keystore upload-keystore.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000`

## Google Play internal testing
1. Download the AAB from *Actions → run → Artifacts*.
2. In Play Console, go to *Internal testing → Create new release*, upload the AAB, then save and roll out. The version is 1.0.7 or higher, so Play accepts it as an upgrade over 1.0.6.
3. **First time with Drive:** copy the **App signing** SHA-1 into an Android OAuth client (Google Cloud step 4). Without it, sign-in fails on Play installs.
4. Play may ask you to update **Data safety**. The app now sends videos to the user's own Google Drive and uses Google sign-in (email).

---

## Push message format

The assistant sends a **data-only** FCM message with Android priority **high** to the token stored in `News Prompter/fcm-token.txt`:
```json
{
  "message": {
    "token": "<contents of fcm-token.txt>",
    "android": { "priority": "high", "ttl": "86400s" },
    "data": { "assignment_id": "20261207-143705-a1b2c3", "headline": "Breaking: storm reaches the coast" }
  }
}
```
`assignment_id` matches the `"id"` inside the Drive JSON file. The app also listens on the topic `newsprompter` as a fallback (`--topic newsprompter`).

---

## kiko-sender (assistant side)

```bash
cd kiko-sender
python3 -m venv .venv && source .venv/bin/activate      # Windows: .venv\Scripts\activate
pip install -r requirements.txt
# Google Cloud step 5 → save the Desktop OAuth client as kiko-sender/client_secret.json
export NEWS_PROMPTER_SERVICE_ACCOUNT=~/secrets/news-prompter-28639-firebase-adminsdk.json
```

| Variable | Purpose | Default |
|---|---|---|
| `NEWS_PROMPTER_DRIVE_CLIENT_SECRETS` | Desktop OAuth client file | `kiko-sender/client_secret.json` |
| `NEWS_PROMPTER_DRIVE_TOKEN` | Where the Drive login is cached after the first browser sign-in | `~/.config/news-prompter/drive-token.json` |
| `NEWS_PROMPTER_SERVICE_ACCOUNT` | Firebase service-account key (path or JSON text), for FCM only | — |
| `NEWS_PROMPTER_ROOT_FOLDER` / `_ASSIGNMENTS_FOLDER` / `_RECORDINGS_FOLDER` | Override folder IDs | the IDs above |

**Send an assignment:**
```bash
python send_assignment.py --headline "Breaking: storm reaches the coast" --script-file story.txt
python send_assignment.py --headline "عاجل: ..." --script "الفقرة الأولى
الفقرة الثانية"
python send_assignment.py --headline "Test" --script-file example_script.txt --dry-run   # no Drive write; push validated only
python send_assignment.py --headline "..." --script-file story.txt --no-push            # Drive file only
```
The first run opens a browser for the assistant's Google sign-in. Later runs use the cached login.

**Download videos:**
```bash
python download_recordings.py            # new videos → ./downloads/
python download_recordings.py --list
python download_recordings.py --assignment 20261207-143705-a1b2c3
```

---

## Project layout
```
app/src/main/java/com/andrewmetry/newsprompter/
  drive/      DriveConfig (folder IDs), DriveAuth (Google sign-in), DriveApi (REST + resumable), DriveSync
  cloud/      Push (FCM + fcm-token.txt worker), AssignmentMessagingService, Notifications
  upload/     UploadWorker (Drive resumable upload + DONE_ rename), UploadScheduler
  camera/     RecorderController (CameraX, 16:9 / portrait)
  ui/prompter PrompterText (HTML-parity rendering), PrompterControls (control bar), CameraPane, PrompterScreen
  ui/…        onboarding, home tabs (Scripts / Assignments / Recordings), editor, settings
kiko-sender/  send_assignment.py, download_recordings.py, drive_common.py, requirements.txt
```
