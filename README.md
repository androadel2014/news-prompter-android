# News Prompter

News Prompter is a teleprompter and camera app for Android. It is built for a news YouTuber who films himself selfie-style:

- **Read while you film.** The script scrolls in one part of the screen and the camera preview shows in the other.
- **Record inside the app.** The front camera is the default, and you can switch to the back camera.
- **Get assignments by push.** The assistant runs one command. A heads-up notification appears on the phone, and tapping it opens that story's script in the prompter, ready to film.
- **Upload automatically.** Each finished video goes to Firebase Storage. The assistant downloads it from a known path, then subtitles, edits and publishes it.

Built with Kotlin, Jetpack Compose, CameraX, WorkManager and Firebase (Cloud Messaging, Firestore, Storage and anonymous Auth). Minimum Android version is 8.0 (API 26). The app targets API 36, which Google Play requires for new apps.

---

## Contents

1. [Features](#features)
2. [Project layout](#project-layout)
3. [Build it](#build-it)
4. [Firebase setup (in order)](#firebase-setup-in-order)
5. [GitHub Actions: signed AAB](#github-actions-signed-aab)
6. [Google Play internal testing](#google-play-internal-testing)
7. [FCM data-message format](#fcm-data-message-format)
8. [kiko-sender (assistant side)](#kiko-sender-assistant-side)
9. [Where recordings go](#where-recordings-go)
10. [Changing the app ID](#changing-the-app-id)
11. [Design notes](#design-notes)

---

## Features

### Teleprompter (same controls and numbers as the web prompter)
| Control | Behaviour |
|---|---|
| Play / Pause | Smooth auto-scroll, updated every frame (`withFrameNanos`). |
| Scroll speed | Range **5–220**, default **38**. Adjust with a slider, or with the **−1 / +1** buttons, which change it by exactly 1 per tap. |
| Text size | Range **26–80**, default **44**. Slider plus −1 / +1 buttons. |
| Previous / Next / Restart | Previous paragraph, next paragraph, back to the top. **Tap any paragraph** to jump to it. |
| Reading guide | The current paragraph is highlighted on a gold guide **38%** of the way down the script area. Other paragraphs are dimmed. |
| Mirror text | Flips the text horizontally for teleprompter glass. |
| Full screen | Hides the status and navigation bars. |
| Hide controls | Leaves a slim bar with **Show controls**, **Play/Pause** and **Start/Stop recording**. |
| Screen awake | The screen never sleeps while the prompter is open. |
| Arabic and English | Direction is detected **per paragraph**. Arabic is right-to-left and right-aligned, English is left-to-right and left-aligned, whatever the phone's language. |
| Remembered | Speed, text size, mirror, full screen, camera on/off, front/back, layout and hidden controls all persist between sessions. |

Scripts are stored on the phone. You can create, edit, save and delete them, and each line of a script is one paragraph. Two practice scripts, one Arabic and one English, are added on first launch.

### Camera filming
- CameraX records 1080p video (it falls back to the best quality available) with sound, while the script scrolls.
- Layout is set with two labeled toggles under **More options**:
  - **Script position:** *Top of screen* / *Bottom of screen*
  - **Camera preview:** *Above the script* / *Below the script*

  The screen is split into two panes with no overlap: script about 60%, camera about 40%. The two toggles describe the same split, so changing one updates the other. For example, *Script: Top* is the same layout as *Camera: Below the script*. In landscape the panes sit side by side.
- A large red **START RECORDING / STOP RECORDING** button shows the running time. While recording, a pulsing **REC 00:42** badge and a red frame appear around the preview.
- Leaving the screen mid-recording asks first, and the video recorded so far is still saved.

### Assignments
- An inbox lists each assignment's headline, received time and script preview, with **Film now**, **Save to Scripts** and **Remove** buttons.
- Pushes arrive on a high-importance (heads-up) channel. Tapping one opens the prompter directly on that assignment.
- **Check for new** pulls the latest assignments from Firestore, so a lost push doesn't mean a lost story.

### Upload-back
- Every finished recording uploads automatically through WorkManager with a **resumable** Firebase upload session. If the app is closed, the phone restarts or the network drops, the upload continues later instead of starting over.
- Status is shown in plain words: **Waiting to upload**, **Uploading… 42%** or **Uploaded**. **Upload now** / **Upload — try again** buttons are there as a manual fallback.
- Videos are never deleted automatically. Each card also has **Play** and **Share** buttons.

### First run, permissions and empty states
- A 3-screen intro. The last screen explains notifications in plain language and asks for permission on Android 13 and later.
- Camera and microphone access is requested in the prompter, with an explanation card.
- Every empty list explains itself. Every main action has a text label, and touch targets are at least 48 dp.
- Videos are stored only in app-specific storage, so no storage permission is needed.

---

## Project layout

```
.
├── .github/workflows/build.yml      # CI: signed release AAB → workflow artifact
├── app/
│   ├── build.gradle.kts             # ← applicationId is ONE line here
│   ├── google-services.json         # ← PLACEHOLDER: replace with your real file
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/andrewmetry/newsprompter/
│       │   ├── NewsPrompterApp.kt   # app start: repos, channels, cloud connect, upload re-queue
│       │   ├── MainActivity.kt      # handles "open assignment" notification taps
│       │   ├── AppGraph.kt          # repositories + sample scripts
│       │   ├── data/                # models, JSON file stores, settings, RTL detection
│       │   ├── cloud/               # CloudConfig (topic etc.), CloudSync, FCM service, notifications
│       │   ├── upload/              # UploadWorker + UploadScheduler (WorkManager)
│       │   ├── camera/              # RecorderController (CameraX)
│       │   ├── ui/                  # Compose screens: onboarding, home tabs, editor, prompter, settings
│       │   └── util/
│       └── res/                     # adaptive icon, notification icon, theme
├── firebase/
│   ├── firestore.rules              # paste into Firestore → Rules
│   └── storage.rules                # paste into Storage → Rules
├── kiko-sender/
│   ├── send_assignment.py           # assistant: send an assignment
│   ├── download_recordings.py       # assistant: download uploaded videos
│   ├── example_script.txt
│   └── requirements.txt
├── gradle/ (wrapper + libs.versions.toml)
├── gradlew, gradlew.bat
└── settings.gradle.kts, build.gradle.kts, gradle.properties
```

---

## Build it

**On GitHub (no computer setup needed):** push to `main` or run the workflow by hand. See [GitHub Actions](#github-actions-signed-aab).

**Locally:**
1. Install Android Studio (a recent stable version with JDK 17 or newer).
2. Open the project folder. Gradle syncs and downloads everything.
3. Debug build: `./gradlew :app:assembleDebug`, or press Run.
4. Signed release bundle: create `keystore.properties` in the project root (it is git-ignored):
   ```properties
   storeFile=/absolute/path/to/upload-keystore.jks
   storePassword=...
   keyAlias=upload
   keyPassword=...
   ```
   Then run `./gradlew :app:bundleRelease`. The output is `app/build/outputs/bundle/release/app-release.aab`.

The app **builds and runs with the placeholder `google-services.json`**. The teleprompter, scripts, camera and recordings all work. The Assignments and Recordings screens show a clear "Cloud not connected yet" notice until you add the real file.

---

## Firebase setup (in order)

Do these steps once, at <https://console.firebase.google.com>.

1. **Create the project.** Click *Add project* and name it (e.g. `news-prompter`). Google Analytics is optional; you can turn it off.
2. **Switch to the Blaze plan.** Go to *Upgrade* (bottom-left) and choose *Blaze (pay as you go)*. New projects need Blaze to create a Cloud Storage bucket. The free monthly allowances still apply, so a single YouTuber usually stays within them. Setting a budget alert is a good idea.
3. **Add the Android app.** On the project overview, click the **Android** icon.
   - *Android package name:* `com.andrewmetry.newsprompter` (or your value; see [Changing the app ID](#changing-the-app-id)).
   - *App nickname:* `News Prompter`. You can skip the SHA-1.
   - Click **Download google-services.json**.
   - **Replace `app/google-services.json` in this repo with that file and commit it.** This is the only change the app needs. Alternatively, keep it out of git and paste its contents into the `GOOGLE_SERVICES_JSON` Actions secret (see below).
   - You can skip the "add SDK" steps; this project already includes them.
4. **Check Cloud Messaging.** Go to *Project settings → Cloud Messaging*. **Firebase Cloud Messaging API (V1)** should show **Enabled**, which is the default for new projects. If it doesn't, click the ⋮ menu and enable it. FCM's old "server key" has been retired; the sender authenticates with a **service account** instead (step 8).
5. **Turn on anonymous sign-in.** Go to *Build → Authentication → Get started → Sign-in method → Anonymous → Enable → Save*. The app signs in silently, so the security rules can require a signed-in app.
6. **Create Firestore.** Go to *Build → Firestore Database → Create database*. Choose a location near you and **Production mode**. Then open the **Rules** tab, replace everything with the contents of [`firebase/firestore.rules`](firebase/firestore.rules) and click **Publish**.
7. **Create Storage.** Go to *Build → Storage → Get started*. Choose the same location and **Production mode**. Then open the **Rules** tab, paste [`firebase/storage.rules`](firebase/storage.rules) and click **Publish**. Note the bucket name shown at the top (e.g. `news-prompter.firebasestorage.app`).
8. **Create the assistant's credential.** Go to *Project settings → Service accounts → Generate new private key*. This downloads a JSON file. **Keep it private** and never commit it. kiko-sender uses it.

After that, build and install the app. Open **Settings**: *Cloud connection* should say **Connected**.

---

## GitHub Actions: signed AAB

The workflow is `.github/workflows/build.yml`. It runs on every push to `main` and with *Run workflow* (`workflow_dispatch`). It:
1. sets up JDK 17, the Android SDK and Gradle caching;
2. optionally writes `app/google-services.json` from a secret;
3. decodes your upload keystore;
4. runs `./gradlew :app:bundleRelease` with `versionCode = run number`, so every build is accepted by Play;
5. checks the signature with `jarsigner -verify`;
6. uploads the **AAB**, and the R8 mapping file, as workflow artifacts.

### Create an upload keystore (once)
```bash
keytool -genkeypair -v -keystore upload-keystore.jks -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```
Keep this file and its passwords safe and outside the repo.

Base64-encode it for the secret:
```bash
# Linux
base64 -w 0 upload-keystore.jks > keystore.b64
# macOS
base64 -i upload-keystore.jks | tr -d '\n' > keystore.b64
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("upload-keystore.jks")) | Out-File keystore.b64 -NoNewline
```

### Repository secrets
Add these under *GitHub → repo → Settings → Secrets and variables → Actions → New repository secret*.

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Contents of `keystore.b64` |
| `KEY_ALIAS` | The alias, e.g. `upload` |
| `KEYSTORE_PASSWORD` | The keystore (store) password |
| `KEY_PASSWORD` | The key password (often the same) |
| `GOOGLE_SERVICES_JSON` *(optional)* | Full text of your real `google-services.json`, if you'd rather not commit it |

To download the bundle, open *Actions → the run → Artifacts → `news-prompter-release-aab-<n>`*.

---

## Google Play internal testing

1. Go to <https://play.google.com/console>, click **Create app**, and enter the name, language, *App* and *Free*.
2. Open *Test and release → Testing → Internal testing → Testers*, create an email list and add the testers.
3. In *Internal testing*, click **Create new release**. Accept **Play App Signing** if asked; your keystore becomes the *upload* key. Upload the AAB from the Actions artifact, then save, review and roll out.
4. Play may ask you to finish some *App content* declarations first: privacy policy URL, Data safety, content rating, target audience and ads. For Data safety, note that the app **collects video and audio recordings and uploads them** to your own Firebase project, and uses an anonymous app ID for sign-in.
5. Share the opt-in link from *Testers* with the testers. They accept it and install from Play.

Every push to `main` makes a new AAB with a higher `versionCode`. Upload it as a new internal release.

---

## FCM data-message format

The assistant sends a **data-only** FCM message (no `notification` block) with **Android priority `high`** to the topic **`newsprompter`**, or to one device token. The app's `FirebaseMessagingService` handles every message itself, whether the app is in the foreground, in the background or closed. It shows a heads-up notification on the **"News assignments"** channel (importance HIGH).

| Field | Required | Meaning |
|---|---|---|
| `assignment_id` | yes | ID of the Firestore document `assignments/<assignment_id>`. Also used as the upload folder `recordings/<assignment_id>/`. |
| `headline` | yes | Shown as the notification title and in the inbox. |
| `script` | no | The full script, included **only when the whole payload is 3,000 bytes or less** (FCM's hard limit is 4,096 bytes). |
| `created_at` | no | Epoch milliseconds when the assistant sent it. |
| `type` | no | Always `"assignment"` (reserved for future message types). |

Example:
```json
{
  "message": {
    "topic": "newsprompter",
    "android": { "priority": "high", "ttl": "86400s" },
    "data": {
      "type": "assignment",
      "assignment_id": "20261207-143705-a1b2c3",
      "headline": "Breaking: storm reaches the coast",
      "created_at": "1765136225000",
      "script": "First paragraph…\nSecond paragraph…"
    }
  }
}
```

**Design choice, and why it's reliable:** the **full script is always saved in Firestore** first, at `assignments/<assignment_id>` with the fields `headline`, `script` and `createdAt`. The push is only the doorbell:
- If the script fits, it rides inside the push and is available instantly, even offline.
- If it doesn't fit, the phone fetches it from Firestore the moment the push arrives, before showing the notification. If that fails, it fetches again when the assignment is opened.
- **Check for new** and every app start pull the latest 50 assignments. If a push is dropped (battery saver, the phone was off for over 24 hours, or similar), the story still shows up.

The topic name and collection name live in one place in the app (`cloud/CloudSync.kt → CloudConfig`) and at the top of `send_assignment.py`.

---

## kiko-sender (assistant side)

### Setup (once)
```bash
cd kiko-sender
python3 -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
pip install -r requirements.txt

# Point it to the service-account key from Firebase step 8 (never commit this file)
export NEWS_PROMPTER_SERVICE_ACCOUNT=~/secrets/news-prompter-service-account.json
# Windows PowerShell: $env:NEWS_PROMPTER_SERVICE_ACCOUNT="C:\secrets\news-prompter-sa.json"
```
`NEWS_PROMPTER_SERVICE_ACCOUNT` can also hold the JSON text itself, which is handy for CI or automation. `GOOGLE_APPLICATION_CREDENTIALS` is accepted as a fallback.

### Send an assignment
```bash
# From a file (UTF-8, one paragraph per line) — the usual way
python send_assignment.py --headline "Breaking: storm reaches the coast" --script-file story.txt

# Inline text (Arabic is fine)
python send_assignment.py --headline "عاجل: ..." --script "الفقرة الأولى
الفقرة الثانية"

# Check everything with Firebase without saving or delivering anything
python send_assignment.py --headline "Test" --script-file example_script.txt --dry-run

# Send to one phone only (token is on the app's Settings screen → Copy token)
python send_assignment.py --headline "Test" --script "Hello" --token <DEVICE_TOKEN>

# Choose the ID yourself (it becomes the upload folder name)
python send_assignment.py --id storm-coast-0712 --headline "..." --script-file story.txt
```
The output shows the assignment ID and where its recordings will appear.

### Download the videos
```bash
python download_recordings.py                     # everything new → ./downloads/<assignment_id>/<timestamp>.mp4
python download_recordings.py --assignment 20261207-143705-a1b2c3
python download_recordings.py --list              # just list what's uploaded
```
The bucket is taken from `--bucket`, then `NEWS_PROMPTER_BUCKET`, then `<project_id>.firebasestorage.app`. Older projects use `<project_id>.appspot.com`; the real name is the `storage_bucket` value in `google-services.json`.

---

## Where recordings go

| Place | Path |
|---|---|
| Phone (app-specific, no permission needed) | `Android/data/com.andrewmetry.newsprompter/files/Movies/recordings/NewsPrompter_<yyyyMMdd_HHmmss>.mp4` |
| Firebase Storage | **`recordings/<assignment_id or free>/<yyyy-MM-dd_HH-mm-ss>.mp4`** |

Each uploaded file carries metadata: `scriptTitle`, `assignmentId`, `durationMs`, `recordedAt`, `camera` and `device`. The assistant can download from the Firebase console (*Storage → recordings → folder → file → Download*) or with `download_recordings.py`.

Videos recorded from a normal script, not an assignment, go to `recordings/free/`.

---

## Changing the app ID

1. Edit the single line in `app/build.gradle.kts`:
   ```kotlin
   val appId = "com.andrewmetry.newsprompter"
   ```
2. In Firebase, add an Android app with the **same** package name and download its `google-services.json`. The Google Services plugin refuses to build if the package names don't match, and the bundled placeholder is for `com.andrewmetry.newsprompter`. If you change the ID before you have a real file, edit `package_name` in the placeholder too.

The Kotlin package (`namespace`) stays `com.andrewmetry.newsprompter`, which is normal and invisible to users.

---

## Design notes

- **Speed units:** 1 speed unit is 1 dp per second of scroll, so the default 38 moves the text 38 dp/s. To fine-tune the feel against the web prompter, change the single constant `SPEED_DP_PER_SECOND_PER_UNIT` in `ui/prompter/PrompterScreen.kt`. The ranges, defaults and ±1 steps never change.
- **The 38% guide and resizing:** a spacer exactly 38% of the script area's height sits above the first paragraph. Because of that, the line under the guide stays the same when the area resizes, for example when you hide controls or turn the camera on. Changing the text size keeps the current paragraph on the guide.
- **Storage:** scripts, assignments and the recordings list are small JSON files in app-private storage, written atomically (temp file, then rename). Settings use SharedPreferences.
- **Security:** the app signs in anonymously. Its Firestore access is read-only on `assignments`. In Storage it can only create `.mp4` files under `recordings/`, up to 4 GB; it cannot list, read or delete anything. Only the Admin SDK (kiko-sender) writes assignments and reads videos.
- **No foreground service:** uploads run as normal WorkManager jobs. If Android stops a long upload, the saved resumable session means the next run continues from where it stopped. So no special Play "foreground service" declaration is needed.
