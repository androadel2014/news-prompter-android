# News Prompter — build brief for Claude (paste this whole message into the NEW dedicated Claude chat)

You are building a complete Android app for me, start to finish, as a full project (never patches, never partial files). Deliver the ENTIRE project so it can be pushed to a public GitHub repo and built by GitHub Actions into a signed AAB for Google Play internal testing. Work at your highest quality: premium, polished UI — never plain.

## What the app is
"News Prompter" — a teleprompter app for a news YouTuber who films himself selfie-style. He reads a script while it scrolls over/near his camera preview, records inside the app, receives filming assignments ("news just broke — film this now") as push notifications from his assistant, and after recording, the video uploads back to cloud storage so the assistant can download it, subtitle it, edit it and publish it.

## Part 1 — Teleprompter (faithful port of my existing web teleprompter — same controls, same numbers, same behavior)
My current web teleprompter works like this; reproduce it exactly as native Android UI:
- A script picker: list of saved scripts (title + body split into paragraphs).
- Play/Pause auto-scroll (smooth, frame-based scrolling like requestAnimationFrame).
- Scroll speed: range 5–220, DEFAULT 38, adjusted by a slider AND by − / + stepper buttons that change it by EXACTLY ±1 per tap. This ±1 rule is absolute — never ±5.
- Font size: range 26–80, DEFAULT 44, slider + − / + steppers.
- Paragraph navigation: "previous paragraph", "next paragraph", "restart from top" buttons; tapping a paragraph jumps the scroll to it.
- A reading guide: the current paragraph is positioned/highlighted at 38% of the screen height.
- Mirror mode toggle (horizontal flip of the text for teleprompter glass).
- Fullscreen prompting mode; a control to hide/show the control bar.
- Keep-screen-awake while prompting (equivalent of WakeLock + fallback).
- Script library: create / edit / save / delete scripts stored locally on the device (Room or DataStore — your choice, must persist).
- Full Arabic RTL support (most scripts are Arabic — text direction, paragraph alignment and scrolling must be correct RTL) and English LTR.
- Dark, high-contrast prompting screen (white text on black by default).
- All settings (speed, font size, mirror, layout choices below) remembered between sessions.

## Part 2 — In-app camera filming (the core new feature)
- Record video from inside the app WHILE the script scrolls — CameraX, front camera by default (selfie filming), switchable to back camera.
- LAYOUT CONTROL (explicit user requirement): the user chooses (a) script text position: TOP of screen or BOTTOM of screen; (b) camera preview position: ABOVE or BELOW the script area. Both choices are simple labeled toggles, remembered between sessions. The script area and preview must not overlap awkwardly — split-screen style layout.
- Big, clearly LABELED record start/stop button (text label, not icon-only), recording timer, and a clear recording indicator.
- Recordings saved in the app: a "My recordings" list with date, duration, script title, and upload state (see Part 4).

## Part 3 — News assignment inbox + push notifications (Firebase Cloud Messaging)
- Firebase project integration: include `google-services.json` PLACEHOLDER wiring + clear instructions in the README for exactly which Firebase console steps produce the real file (project creation, adding the Android app with the package name, enabling Cloud Messaging + Storage). Structure the code so dropping in the real google-services.json + server key is the ONLY manual step.
- An "Assignments" inbox screen: each assignment = headline + full filming script + received time. Empty state must explain itself in plain words ("No assignments yet — when your assistant sends you a story, it appears here").
- On FCM push: notification shows the headline; tapping it opens the app DIRECTLY on that assignment's script in the prompter, ready to film. Notification must be high-importance (heads-up) — the use case is "film this NOW".
- Data message format (document it in the README): fields `assignment_id`, `headline`, `script` (script may be long — if it exceeds FCM payload limits, the push carries the id + headline and the app fetches the full script from Firestore/Storage; implement whichever you judge reliable, and document the choice).

## Part 4 — Upload-back
- After a recording stops, it uploads automatically (with a manual "Upload" button fallback and retry on failure) to Firebase Storage under `recordings/<assignment_id or 'free'>/<timestamp>.mp4`, so the assistant can download it from the Firebase console / a documented path.
- Every recording in the list shows its state in plain words: "Waiting to upload" / "Uploading…" / "Uploaded". Uploads resume/retry sensibly; don't lose a recording if the app closes mid-upload (WorkManager is fine).

## Part 5 — Kiko-side sender (include in the repo under `kiko-sender/`)
- A small Python script `send_assignment.py` that the assistant runs: takes `--headline "..."` and `--script-file path.txt` (or `--script "..."`), stores the assignment where the app can fetch it (per your Part 3 design), and sends the FCM push to the app's topic/device. Read the FCM server credential from an environment variable, never hardcode it. Include a `requirements.txt` and usage examples in the README.

## Engineering requirements
- Kotlin + Jetpack Compose, min SDK 26, target the current SDK. CameraX for recording, WorkManager for uploads, Firebase BOM for FCM/Storage/Firestore as needed.
- `applicationId` must be a single easily-changed line (parameterize it): default `com.andrewmetry.newsprompter` — Play availability is verified separately before release signing, so keep it changeable in exactly one place.
- Include a GitHub Actions workflow `.github/workflows/build.yml` that builds a signed AAB (`bundleRelease`) using secrets for the keystore (document the 4 secrets needed: keystore base64, alias, store password, key password) and uploads the AAB as a workflow artifact.
- Permissions: camera, microphone, notifications (Android 13+ runtime request with a plain-language explanation screen), storage via app-specific directories only.
- UI rules: PREMIUM look (this is a store product, not a utility demo); every main action has a PLAIN TEXT label (no icon-only buttons); a short first-run intro (2–3 screens max: what the app does, grant camera/mic, done); every empty state explains itself; large touch targets (the user operates it while filming).
- Include a complete README: project overview, how to build, Firebase setup steps in order, the FCM data-message format, the kiko-sender usage, and the Actions secrets list.

## Deliverable format
Output the complete project as a file tree with full file contents (or a downloadable zip if the interface offers one) — every file complete, no placeholders like "// rest of code here", no TODO stubs in core flows. When finished, list exactly what you built and any step that still needs a human in a console (Firebase/Play), in order.

Start now with the full project.
