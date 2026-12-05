# Live Translation (Android)

An open-source Android app (Android 10+ / API 29+) that listens to **on-device playback audio** (or microphone input) and displays a **floating subtitle overlay** with the **Japanese text on top** and **English translation below**.

## Features

- **Internal Device Audio Capture (`AudioPlaybackCapture`)**: Translates audio playing from other apps (YouTube, games, streams, browsers) without needing external speakers, plus a **Microphone** fallback toggle.
- **Floating Subtitle Window**:
  - Draggable, width-resizable, collapsible overlay window (`SYSTEM_ALERT_WINDOW`).
  - Displays Japanese text on top and English translation directly below, with optional faded previous line.
  - Adjustable opacity, font size, pause/resume, and stop controls directly on the overlay.
- **Hybrid Translation Engines**:
  - **Offline (Default — 100% On-Device, No API Key)**:
    - Speech recognition via [Vosk](https://alphacephei.com/vosk/) (`vosk-model-small-ja-0.22`, ~48 MB downloaded in-app).
    - Translation via Google ML Kit On-Device Translation (`ja → en`, ~30 MB downloaded in-app).
  - **Gemini API (BYOK)**: Single-step multimodal audio transcription + English translation (`gemini-4-hydrogen` default, configurable).
  - **OpenAI-Compatible API (BYOK)**: Configurable Base URL, transcription model (`gpt-transcribe`, `whisper-1`, Groq Whisper, etc.), and translation chat model.
- **Session History**: Copy individual lines or export/share the full transcript.

## Requirements & Limitations

- **Android 10 (API 29) or higher** is required for internal audio capture (`AudioPlaybackCapture`).
- **App Capture Restrictions**: Android allows apps to opt out of internal audio capture (`android:allowAudioPlaybackCapture="false"`). DRM-protected video apps (e.g., Netflix, Prime Video) will yield silence in internal audio mode — switch to **Microphone** mode as a fallback.
- **Permissions Used**:
  - `RECORD_AUDIO` — required by Android for both `AudioPlaybackCapture` and microphone input.
  - `SYSTEM_ALERT_WINDOW` — required for the floating subtitle overlay.
  - `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PROJECTION` / `FOREGROUND_SERVICE_MICROPHONE` — required to keep live capture active while using other apps.
  - `POST_NOTIFICATIONS` — displays the persistent capture status notification with Pause/Stop controls.

## Building from Source

```bash
./gradlew :androidApp:assembleDebug
```

To build a release APK:

```bash
./gradlew :androidApp:assembleRelease
```

## GitHub Releases & Signing

A GitHub Actions workflow is included at [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml).

- Pushing a tag like `v1.0.0` (or manually triggering the workflow) builds and attaches an installable `.apk` to the GitHub Release.
- By default, release builds fall back to debug signing so the APK can be sideloaded immediately. For persistent production signing across updates, add these repository secrets in GitHub:
  - `ANDROID_KEYSTORE_BASE64`
  - `ANDROID_KEYSTORE_PASSWORD`
  - `ANDROID_KEY_ALIAS`
  - `ANDROID_KEY_PASSWORD`

## License

MIT — see [LICENSE](LICENSE).
