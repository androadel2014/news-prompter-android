# News Prompter (Android)

A news-filming teleprompter for Andrew Metry: the script scrolls beside the camera while he films; his assistant (Kiko) can push a breaking-news assignment + filming script straight to the phone; finished recordings upload back to the cloud for subtitling, editing and publishing.

**Status:** build brief ready (`CLAUDE-BRIEF.md` in the build workspace); app source lands here from the Claude build. Package (proposed, pending Play availability check): `com.andrewmetry.newsprompter`.

See `CLAUDE-BRIEF.md` for the full feature spec — prompter port (speed 5–220 default 38, ±1 steppers, font 26–80 default 44, mirror, paragraph nav, Arabic RTL), in-app CameraX filming with top/bottom script + preview layout control, FCM assignment inbox, and Firebase Storage upload-back with per-recording state.
