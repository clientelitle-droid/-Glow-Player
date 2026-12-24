# Glow Player

Independent Android player project. This repository does not reuse code, package IDs, signatures, or data from LumaTV or PlayerOne.

## First milestone: interface and controls

- One sample channel.
- Play/pause demo state.
- Seek/progress control.
- Quality, audio and subtitle selectors.
- Fullscreen toggle.
- Phone/TV interface mode toggle.
- Expandable settings panel.

**Important:** version 0.1.0 is an interface/control test. It does not yet connect a video stream or include a playback engine. Real playback will be added only after the controls are reviewed.

## Build

GitHub Actions builds a debug APK on every push to `main` and on manual workflow dispatch. Download the `Glow-Player-debug` artifact from the Actions run.

- Application ID: `com.clientelitle.glowplayer`
- Minimum Android: 5.1 (API 22)
- Compile SDK: 35
- Version: 0.1.0 (versionCode 1)

Build workflow: `.github/workflows/android.yml`.

The CI workflow installs the Android SDK directly on the GitHub runner to keep setup reproducible.

CI uses the maintained Android SDK setup action and installs only the required API 35 platform/build tools.
