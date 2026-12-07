# News Prompter — spec & pipeline status

Owner: Andrew Metry. Ordered Dec 7, 2026. Builder: **Claude** (Andrew's explicit per-task exception to the ChatGPT default — "build it before the Claude subscription lapses", priority).

## Source of truth for the prompter port
`~/workspace/your_files/teleprompter-v5.html` (Andrew's working web teleprompter). Extracted mechanics (verified by reading the file, Dec 7):
- Script picker (saved scripts = title + paragraphs), tap a paragraph to jump scroll to it
- Play/Pause smooth auto-scroll; reading guide at 38% of screen height
- Speed slider 5–220 step 1, default 38; −/+ steppers ±1 per tap (Andrew's absolute rule)
- Font slider 26–80, default 44; −/+ steppers
- Prev/next paragraph, restart; mirror toggle; fullscreen; hide-controls; keep-awake (WakeLock + fallback video)
- Arabic-first UI in v5; app must do Arabic RTL + English LTR

## New features (Andrew, Dec 7 — his words)
1. In-app camera filming while the script scrolls; user controls: script TOP or BOTTOM; camera preview ABOVE or BELOW the script; choices remembered.
2. Assignment push: Kiko sends a news item + script → phone notification immediately → tap opens that script in the prompter ready to film.
3. Upload-back: after recording, the clip uploads to cloud storage Kiko can download from (subtitle/edit/publish on Kiko's side). Per-recording upload state visible.

## Pipeline (RideOffer pattern)
- Repo: public GitHub `androadel2014/news-prompter-android`
- Build: GitHub Actions → signed AAB (local Gradle blocked by sandbox TCP gate)
- Package: `com.andrewmetry.newsprompter` (PROPOSED — Play Console availability NOT yet verified; verify before any release signing/upload; applicationId kept as a one-line change in the project)
- Play: INTERNAL testing track only
- Push/upload: Firebase (FCM + Storage, Firestore if needed for long scripts) — console setup needs a human in the Firebase console with Andrew's Google login; everything else prepared in the brief.

## Status (Dec 7, 2026)
- [x] v5 teleprompter mechanics extracted and spec'd
- [x] Complete Claude build brief written: `CLAUDE-BRIEF.md` (paste-ready)
- [x] GitHub repo created + scaffold pushed
- [ ] Claude build delegation — NEEDS the live cloud browser (standing Claude session); subagent cannot operate it → parent agent step
- [ ] Firebase console: create project, add Android app (package above), enable FCM + Storage, download google-services.json → human-in-console step (Andrew's login), or parent via browser if session allows
- [ ] Push Claude's project to repo, run Actions, verify AAB artifact
- [ ] Play Console: verify package availability, create app, upload AAB to internal track — browser step
- [ ] Kiko sender live test (needs Firebase server credential from the console step)
