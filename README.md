# inkduo

Sixteen pen games for two people sharing one Onyx Boox tablet or a phone. Lift the pen to play: every move is
drawn by hand and accepted the moment the pen leaves the screen. Fully offline: no account, no
server, no tracking, no permissions.

Two players always share one tablet — passed back and forth. A round takes 2 to 15 minutes.
The design lives in [docs/spec.md](docs/spec.md) and what is still open or unbuilt in
[docs/backlog.md](docs/backlog.md); the rule details that the spec left open are written
down in [docs/rules-notes.md](docs/rules-notes.md).

<p>
  <img src="docs/design/screens/menu-duel.png" width="250" alt="inkduo menu: Duel tab with eight games">
  <img src="docs/design/screens/game-tictactoe-win.png" width="250" alt="Tic Tac Toe duel on the tablet">
  <img src="docs/design/screens/monster-drawing.png" width="250" alt="Folded Monster with Undo, Redo, Eraser and Done">
</p>

## The games

The menu has two tabs, **Duel** (eight games) and **Together** (eight games), each with the Gallery. On tablets from 750 dp the Together tab uses three columns with the Gallery filling the last two.

**Duel** — two players compete on one board.

- **Tic Tac Toe** — marks are hand-drawn (an X takes two strokes); the cell holding most of the
  stroke counts.
- **Ultimate Tic Tac Toe** — nine small boards in one big one; your cell decides which board the
  other player plays in next.
- **Dots and Boxes** — 6 × 6 dots (25 boxes) or a quick 4 × 4 board; closing a box gives a turn.
- **Paper Soccer** — draw from the ball to a neighbour; landing on a line or the border bounces. A dot grid on white paper, goals shown in boxes with the scorers' colours.
- **Sim** — join two dots at a time; whoever completes a triangle loses.
- **Racetrack** — drive from dot to dot around a closed track: each move is like your last one,
  give or take one dot in each direction, and the whole line stays on the track. Too fast and you
  crash and start again from standstill. Three ready tracks or draw your own; one lap in the
  arrow's direction, the other player gets one last move after a finish, and crossing the line
  backwards counts minus one.
- **Sprouts** — join two dots with a line, or a dot back to itself, without crossing or touching
  any line or dot; the app puts a new dot on every line. A dot takes three line ends and turns
  solid black when it is full; whoever draws the last line wins.
- **Sink the Fleet** — each player has an 8 × 8 sea: draw a straight line through the cells of a
  ship to place it. The fleet is 4, 3, 3 and 2 cells, ships may not touch (not even at the
  corners) and can be moved until **Ready**; "Place them for me" fills the rest at random. Each
  turn is three shots — draw a cross in a cell — and the results show together: miss, hit, or
  sunk with the ship outlined. The big sea above is the other player's, your own small sea is
  below. Both get the same number of turns: when the starter sinks everything first, the other
  still has one last turn; both fleets sunk is a draw. A handover page hides both seas before
  every placement and every turn (the window keeps the fleets out of screenshots too), and the
  bot only ever sees what a player may see.

Every duel opens on a choice page: two players, or Against Owl with a level (Easy, Medium and Hard;
Sprouts has Easy and Medium). The two-player game and the Owl game keep separate
saves and scores.

**Together** — both players work on the same picture.

- **Squiggle** — Fox draws one continuous squiggle and lifts the pen; Owl turns it into a picture and titles it, then they swap.
- **Folded Monster** — Fox draws the head, Owl the body and Fox the legs; only a thin strip at the
  fold above your zone shows, then the monster is named.
- **Two Halves** — both draw the same prompt, Fox the left half and Owl the right; a line is
  cut off at the seam, so neither half runs into the other.
- **Blind Portrait** — draw each other; the ink stays hidden until both are done, then both
  portraits are revealed.
- **One Line Each** — take turns, one line each, twelve lines, then title and save the picture.
- **What Is It?** — four pictures, two each: Fox draws a secret prompt, Owl writes down what it is
  and draws the next one, and so on; at the end each picture is shown with its real prompt and the
  handwritten guess, and saved in the gallery.
- **Growing Map** — one shared map. Fox draws the coast with one closed line, then draws a first
  place from a prompt. Every turn has two steps: draw a place anywhere on the map (Undo, Redo and
  Eraser for this turn's lines), then write a rumour about it in the strip below. The other player
  reads that rumour at the top of the map and draws a place that answers it — "Give me an idea"
  offers a prompt instead. Every finished place gets a small number beside it, never on the ink.
  After eight places the map is named and saved in the gallery with its rumours; from the gallery
  it can **Keep growing**, four more places at a time, up to sixteen in total.
- **Bridge Builders** — both build one bridge together from shared ink: pick **wood** (stiff,
  pushes and pulls, the only road) or **rope** (pulls only, half the ink, longer, slack under
  pressure) — bridge 1 has wood only. Draw from dot to dot and close the road across the gap,
  over towers, around a boat or under an overhanging rock; then test it. On foot, then by bicycle,
  loaded cart or bus: a vehicle must cross, and a heavier bonus vehicle is the third star next to
  the ink star; the goals are named before you build. A broken bridge stays for repairs; seven
  bridges so far, more bridges and vehicles to come.

Every game shows whose turn it is and what to do, plays a short "rule card" the first time it is
opened, and **autosaves after every stroke** — sleep, app switching, closing and reopening all
bring the game back mid-turn. **Keep playing** on the menu returns to the game you played last,
with the right player to move.

## Drawing tools and the menu

- **Lift the pen to play.** Moves are committed when the pen leaves the screen; there is no
  confirm step.
- **Tidy lines in the duels** (on by default, switchable in Settings): straight lines between
  dots and clean X and O marks in their cells, Fox solid and Owl dashed. The hand-drawn
  strokes are kept — the switch only changes what is shown.
- **Running score** in each duel (for example "Fox 3 : 2 Owl"): a win counts once its result
  shows, Undo takes the point back, and the header menu can reset the score to 0 : 0.
- **Undo** and **Redo** in the drawing games (Bridge Builders has Undo only), walking back
  through all lines of the current turn. **Eraser** (Squiggle, Folded Monster, Two Halves, What
  Is It?, Growing Map, Bridge Builders): stroke over lines to remove whole lines — one Undo brings them back;
  the pen's own eraser or side button does the same.
- **Scribble to erase** (off by default, switchable in Settings): in Squiggle's add phase,
  Folded Monster and Two Halves a tight back-and-forth zigzag over the lines of this turn
  rubs them out like a finger on paper — the zigzag itself never stays as ink, Undo brings the
  lines back, and on empty paper the zigzag is ordinary ink. Shading, hatching and fur strokes
  are longer sweeps, so they stay ink.
- **Done** on drawing games that have a handover, and **Back to drawing** on the handover page if
  the tablet was passed too early.
- **Menu** in the header of every game: Restart, Rules, Back to games — at any moment during
  play, including the handover. It asks only when something has been drawn.
- **Gallery** keeps every finished picture; tap one to share it as a PNG, rename it, or delete it
  (with a confirmation). A Growing Map in the gallery also has **Keep growing**.

## Settings

The menu's Settings page holds everything that is not a game:

- **Player names** — Fox and Owl (Fuchs and Eule in German) stay the default; the names appear
  everywhere in the app, capped at 14 characters so a long name cannot break a card.
- **Tidy lines in duels** (on by default), **finger drawing** (on by default only without a
  pen) and **scribble to erase** (off by default) — each applies as soon as it is flipped.
- **Show all rules** opens every game's rule card in one list.
- **Backup**: export all pictures with their titles to one file and import them again through
  the Android file picker — no storage permission needed. Importing the same file twice adds
  no duplicates, and an existing gallery is kept.
- **About**: the build stamp, the licences, and **Copy problem report** — version, commit,
  package, device model, Android version and pen state only, no personal data. A test build
  shows `Test build <commit> · PR #<n>` and the commit time (e.g. `29 Dec 2026, 09:54 · for
  version 0.6.0`), plus the short commit in small grey type at the bottom of the start screen;
  a real release shows `Version <version> (<commit>)` and carries no stamp.
- The app follows the device language: English and German, with English as the fallback.

The pen plays and the finger navigates. On a device without a pen (a phone or tablet with the
MotionEvent fallback) fingers draw instead; finger drawing is on by default there. A device with
a pen — a BOOX, a stylus digitizer or a Samsung S Pen — starts with finger drawing off and a palm
never draws; it can be switched on in Settings, and once a pen has been used the default stays
off. On a Samsung Galaxy Tab S6, the S Pen's side button and its eraser tip erase in the games
that have an Eraser, like the pen's own eraser on a BOOX; in a game without one (the duels,
Blind Portrait, One Line Each) they do nothing.

## Devices

- **Onyx BOOX** (tested on the Note Air6 C): raw pen input and live ink through the Onyx Pen
  SDK 1.5.4.4; the pen's side button and eraser erase where the game has an Eraser.
- **Samsung Galaxy Tab S6** (Android 10+ S Pen): supported, not yet tested on the device. The
  MotionEvent fallback; the S Pen draws, and its side button and eraser tip erase where the game
  has an Eraser (and do nothing in the duels and the other games without one); fingers navigate,
  finger drawing can be turned on in Settings.
- **Other tablets with a pen** may work through the same fallback — the stylus draws and, where
  the system reports the eraser or side button, erases the same way; only the BOOX Note Air6 C is
  tested so far.
- **Phones**: phones work with a finger. Below 600 dp the app scales itself evenly to its
  600 dp layout, so every screen fits from 360 dp up; phones stay in portrait.

## Install on the tablet

Either install the APK by hand from the release page, or let **Obtainium** handle installs and
updates for you.

### With Obtainium (updates automatically)

[Obtainium](https://github.com/ImranR98/Obtainium) installs apps directly from their GitHub
releases and tells you when a newer one ships.

1. Install Obtainium on the tablet (from [F-Droid](https://f-droid.org/packages/dev.imranr.obtainium.fdroid/)
   or the Obtainium GitHub releases).
2. In Obtainium tap **Add App** and paste the repository address:
   `https://github.com/wdaniel1993/inkduo`
3. Add it; Obtainium picks the release APK asset `inkduo-<version>.apk`. Leave **include
   prereleases** off unless you want the rolling **Test build** (`Inkduo Test`, installs beside
   the real app). Check the version it offers (currently 0.6.0) and tap **Install**; Android may
   ask to allow installing apps from Obtainium.
4. From then on Obtainium shows a new version when a release is tagged and updates the app in
   place — same signing key, so your gallery and settings stay.

### By hand

1. On the tablet, open the [latest release](https://github.com/wdaniel1993/inkduo/releases/latest)
   in the browser.
2. Under **Assets**, tap `inkduo-<version>.apk` to download it.
3. Open the downloaded file (from the notification or the Downloads app) and confirm the install.
   Android may ask you to allow installing apps from this source, and Play Protect may warn about
   an app from outside the Play Store — choose to install anyway.
4. Open **inkduo** from the app drawer. No account, no permissions, no internet needed.

For a connected device, `adb install -r inkduo-<version>.apk` works as well. Debug builds from CI
install beside the real app as **Inkduo Test**.

## Build and test

Needs JDK 17+ and Android SDK platform 35 (`ANDROID_HOME` set).

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

- The Onyx Pen SDK is pinned to `onyxsdk-pen:1.5.4.4`, fetched from `https://repo.boox.com`
  restricted to the `com.onyx.android.sdk` group.
- Every dependency checksum is pinned in `gradle/verification-metadata.xml`; a changed artifact
  fails the build. After a deliberate dependency change, regenerate it with
  `./gradlew --write-verification-metadata sha256 :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`.
- Three legacy transitive dependencies of the SDK are excluded because they are no longer on
  Maven Central (same exclusions SadPaint uses).
- The app declares no permissions; the SDK manifest's storage permission is stripped at merge.

## Code layout

One app module, the layers of the spec:

- `core/ink` — `InkSurface`, `Stroke`, the fold-strip geometry (`MaskGeometry`) and the two
  surfaces: `core/ink/onyx` (Onyx Pen SDK) and `core/ink/basic` (MotionEvent fallback, with the
  pointer rules in the tested `StrokeTracker`).
- `core/game` — the `Game<S, M>` interface, `Area`, `MoveResult`, `Outcome`, `InkStyle`, the
  pen-driven `GridFlow` and the shared `LineTools` (Undo, Redo, Eraser).
- `core/snap` — shared snapping to a cell (share of the drawn length, 60% minimum) or a node.
- `core/data` — a tiny JSON tree, versioned sessions and the gallery, and the `Store` files.
- `games/*` — one package per game: pure Kotlin state, rules, codec and tests.
- `app` — menu, rule cards, the game screens, the ink board view, the pen session, dialogs, the
  gallery and PNG export.

Game rules are plain Kotlin with no Android or Onyx imports, so they run as fast JVM unit tests
(`app/src/test`): snapping, Tic Tac Toe and Ultimate, Dots and Boxes, Paper Soccer, Sim, Racetrack,
Sprouts and Sink the Fleet, the drawing games' state and tools, the JSON codecs, and screen-level Robolectric tests that reopen
games mid-phase and drive strokes through the pen listener.

## Test builds

Every green CI run on `main` and on pull requests from this repository (never forks) replaces the
rolling prerelease [**Test build**](https://github.com/wdaniel1993/inkduo/releases/tag/test-build):
one APK, debug-signed with the test-only key in the repo, as **Inkduo Test**
(`io.github.wdaniel1993.inkduo.test`) so it installs next to the real app. The file name carries
the PR number (or `main`) and the short commit; the release notes carry the commit and its SHA-256.
The commit is stamped into the APK at build time — the pull request's head commit, not the
temporary merge commit, with that commit's time (not the build time, so a rebuild stays
identical) — and `publish-test` refuses to publish when the commit inside the APK does not
match its file name.

## Releases (maintainer only)

1. The signing keystore stays off the repository. Its four secrets live in the GitHub environment
   `release`, which only accepts `v*` tags: `INKDUO_KEYSTORE_BASE64` (base64 of the `.p12`),
   `INKDUO_KEYSTORE_PASSWORD`, `INKDUO_KEY_ALIAS` (`inkduo`), `INKDUO_KEY_PASSWORD`.
2. Raise `versionName` and `versionCode` (`MAJOR*1000000 + MINOR*1000 + PATCH`) in
   `gradle.properties` at the start of every new version. The release still takes its number
   from the tag and fails when `gradle.properties` says something else.
3. Write the release notes in `docs/release-notes/v<version>.md` (e.g. `v0.2.0.md`). The workflow
   publishes exactly this file as the release body and **fails if it is missing**.
4. Commit the notes, then tag and push: `git tag v0.1.0 && git push origin v0.1.0`.
5. The `Release` workflow checks the notes file and the version, runs the unit tests, builds a
   signed release APK, verifies the signature, writes `SHA256SUMS` and publishes a GitHub release.

Release certificate (SHA-256 fingerprint, RSA 4096, valid until 2054-05-12):

```
D0:8D:19:39:15:B6:D4:09:39:B6:A9:E2:E2:40:20:51:0E:37:DE:E7:F8:65:F7:0A:AB:ED:40:6F:28:75:C2:79
```

`apksigner verify --print-certs inkduo-<version>.apk` prints this digest **without colons**
(`d0d81939…c279`); the release workflow strips the colons before comparing it with the value above.

## License

[Apache-2.0](LICENSE).
