# AsarTube — Gemini Agent Rules

AsarTube is a phone-only YouTube & Music client fork (`asarcode.asartube.app`, module `mobile`, flavor `stmobile`).

## Hard Boundaries — Never Touch Playback or Extractor Code

Do **NOT** edit playback, streaming, networking, or extractor code unless explicitly asked:

- `mobile/src/stmobile/java/com/newtube/mobile/player/**`
- `MediaServiceCore/**`
- `SharedModules/**`
- `sabr-media3/**`
- `doubletapplayerview-media3/**`
- `common/src/main/java/com/liskovsoft/smartyoutubetv2/common/exoplayer/**`
- `common/src/main/java/com/liskovsoft/smartyoutubetv2/common/proxy/**`
- `mobile/src/stmobile/java/com/newtube/mobile/downloads/**`
- `mobile/src/stmobile/java/com/newtube/mobile/casting/**`
- `mobile/src/stmobile/java/com/newtube/mobile/MobileMainApplication.java`

## Branding

- App name: **AsarTube** (music side: **AsarTube Music**)
- Package / `applicationId`: **`asarcode.asartube.app`**
- Repository / Updater: **`asarcode/asartube`**
- Preserve `LICENSE` and GPL-3.0 compliance.

## Build & Release

```bash
./gradlew :mobile:assembleStmobileRelease
```

GitHub Actions (`.github/workflows/CI.yml`) automatically builds and publishes the signed `AsarTube_<version>_arm64-v8a.apk` to the **Latest GitHub Release** on every push to `main`.
