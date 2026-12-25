# inkduo

A small open source collection of pen games for two people sharing one Onyx Boox tablet.
Fully offline: no account, no server, no tracking.

**Status: M0 — pen test.** The app is one screen that proves live ink, pause/redraw/resume and the
fold mask on a real tablet. No game code yet: games start only after M0 passes on the device.
The plan is in [docs/spec.md](docs/spec.md).

## What M0 does

- Draw with the stylus on a Boox tablet (raw pen input through the Onyx Pen SDK), or with a
  mouse/stylus in the emulator (MotionEvent fallback).
- **Done** pauses raw drawing, redraws the app's own copy of the ink, and resumes — the cycle
  every committed move needs, because the panel does not refresh while raw drawing is on.
- **Hide / Reveal** masks everything except a 5% strip at the fold (the Folded Monster
  handover) with a full refresh, so ghosting can be checked; the pen is paused while masked.
- **Refresh** forces a clean (GC) refresh. **Clear** empties the board.

The device checklist is [docs/m0-device-test.md](docs/m0-device-test.md).

## Install

Download the APK from a release (or the `inkduo-debug-apk` artifact of a CI run), then:

```sh
adb install -r inkduo-0.1.0.apk
```

## Build

Needs JDK 17+ and Android SDK platform 35 (`ANDROID_HOME` set).

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

- The Onyx Pen SDK is pinned to `onyxsdk-pen:1.5.4.4`, fetched from `https://repo.boox.com`
  restricted to the `com.onyx.android.sdk` group.
- Every dependency checksum is pinned in `gradle/verification-metadata.xml`; a changed artifact
  fails the build. After a deliberate dependency change, regenerate it with
  `./gradlew --write-verification-metadata sha256 :app:assembleDebug`.
- Three legacy transitive dependencies of the SDK are excluded because they are no longer on
  Maven Central (see `app/build.gradle.kts`, same exclusions SadPaint uses).
- The app declares no permissions; the SDK manifest's storage permission is stripped at merge.

## Code layout

One app module, three packages, as in the spec:

- `core/ink` — `InkSurface`, `StrokeListener`, `Stroke`, the fold-strip geometry (`MaskGeometry`),
  and the two surfaces: `core/ink/onyx` (Onyx Pen SDK) and `core/ink/basic` (MotionEvent fallback).
- `app` — the board view and the M0 screen.
- `games` — empty until M0 passes.

Game rules are plain Kotlin with no Android imports, so they run as fast JVM unit tests
(`app/src/test`).

## Releases (maintainer only)

1. Create a release keystore, keep the only offline copy yourself, and add four repository secrets:
   `INKDUO_KEYSTORE_BASE64` (base64 of the `.jks`), `INKDUO_KEYSTORE_PASSWORD`,
   `INKDUO_KEY_ALIAS`, `INKDUO_KEY_PASSWORD`.
2. Tag and push: `git tag v0.2.0 && git push origin v0.2.0`.
3. The `Release` workflow runs the unit tests, builds a signed release APK, verifies the
   signature, writes `SHA256SUMS` and publishes a GitHub release.

## License

[Apache-2.0](LICENSE).
