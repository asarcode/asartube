# AsarTube — Gemini Agent Rules

AsarTube is a phone-only YouTube & Music client fork (`asarcode.fusion.app`, module `mobile`, flavor `stmobile`).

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
- Package / `applicationId`: **`asarcode.fusion.app`** (kept intentionally so AsarTube updates in place over existing Fusion installs with the same signing key)
- Repository / Updater: **`asarcode/asartube`** (`AsarTube_<version>_arm64-v8a.apk`, `asartube.json`)
- Preserve `LICENSE` and GPL-3.0 compliance.

## Upstream MeeTube Sync (`meetube` branch)

- Keep upstream MeeTube tracking on the dedicated **`meetube`** branch.
- When MeeTube releases an update:
  1. Check upstream MeeTube's latest commits/fixes and update the **`meetube`** branch.
  2. Cherry-pick or merge **only necessary bug fixes** into **`main`** (AsarTube).
  3. Never break custom AsarTube branding, UI, Shorts, or any hard-boundary directories listed above.
  4. Verify changes and push to `main`.

## Build & Release

```bash
./gradlew :mobile:assembleStmobileRelease
```

GitHub Actions (`.github/workflows/CI.yml`) automatically builds and publishes the signed `AsarTube_<version>_arm64-v8a.apk` and `asartube.json` to the **Latest GitHub Release** on every push to `main`.
