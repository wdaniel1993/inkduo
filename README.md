# inkduo

A small open source collection of pen games for two people sharing one Onyx Boox tablet.
Fully offline: no account, no server, no tracking, no permissions.

Two players always share one tablet — passed back and forth. A round takes 2 to 15 minutes.
The design and the full backlog live in [docs/spec.md](docs/spec.md); the rule details that the
spec left open are written down in [docs/rules-notes.md](docs/rules-notes.md).

## The games (version 1)

- **Squiggle** (co-op) — A draws one squiggle, B turns it into a picture and titles it; then swap.
- **Tic Tac Toe** (duel) — marks are hand-drawn; the cell holding most of the stroke counts.
- **Folded Monster** (co-op) — head, body, legs, one equal zone each, with only the fold strip above your zone visible.
- **Dots and Boxes** (duel) — 6 × 6 dots (25 boxes) or a quick 4 × 4 board; closing a box gives a turn.
- **Paper Soccer** (duel) — draw from the ball to a neighbour; landing on a line or the border bounces.

Every game opens with a one-screen rule card (one picture, at most three sentences), autosaves
after every committed move, and survives sleep, app switching and restart. The pen plays and the
finger navigates: moves are drawn and committed with **Done**; ink can be redrawn until then.

Finished pictures (Squiggle, Folded Monster) go to the in-app **Gallery**, where they can be
exported and shared as PNG through Android's share sheet.

## Install

Download `inkduo-<version>.apk` from a release or the `inkduo-debug-apk` artifact of a CI run:

```sh
adb install -r inkduo-<version>.apk
```

## Build and test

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
  Maven Central (same exclusions SadPaint uses).
- The app declares no permissions; the SDK manifest's storage permission is stripped at merge.

## Code layout

One app module, the three layers of the spec:

- `core/ink` — `InkSurface`, `Stroke`, the fold-strip geometry (`MaskGeometry`) and the two
  surfaces: `core/ink/onyx` (Onyx Pen SDK) and `core/ink/basic` (MotionEvent fallback, with the
  pointer rules in the tested `StrokeTracker`).
- `core/game` — the `Game<S, M>` interface, `Area`, `MoveResult`, `Outcome`, `InkStyle`.
- `core/snap` — shared snapping to a cell (share of the drawn length, 60% minimum) or a node.
- `core/data` — a tiny JSON tree, versioned sessions and the gallery, and the `Store` files.
- `games/*` — one package per game: pure Kotlin state, rules, codec and tests.
- `app` — menu, rule cards, the game screens, the ink board view, the pen session, the gallery
  and PNG export.

Game rules are plain Kotlin with no Android or Onyx imports, so they run as fast JVM unit tests
(`app/src/test`): snapping, Tic Tac Toe (60% cell, taken cells, draw, multi-stroke marks), Dots and
Boxes (extra turns, double boxes, final score), Paper Soccer (bounce chains, dead ends, own
goals), the Squiggle and Folded Monster flows, and the JSON codecs.

## Releases (maintainer only)

1. Create a release keystore, keep the only offline copy yourself, and add four repository secrets:
   `INKDUO_KEYSTORE_BASE64` (base64 of the `.jks`), `INKDUO_KEYSTORE_PASSWORD`,
   `INKDUO_KEY_ALIAS`, `INKDUO_KEY_PASSWORD`.
2. Tag and push: `git tag v0.1.0 && git push origin v0.1.0`.
3. The `Release` workflow runs the unit tests, builds a signed release APK, verifies the
   signature, writes `SHA256SUMS` and publishes a GitHub release.

## License

[Apache-2.0](LICENSE).
