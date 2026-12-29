# E-Ink Duo Games: Spec

Working title. Draft 2, 25 December 2026.

A small open source collection of pen games for two people on Onyx Boox tablets. Two people always share one tablet. Some are duels, some are cooperative. A round takes 2 to 15 minutes.

## 1. Scope

**Version 1**

- One tablet, shared side by side or passed back and forth
- Five games
- Fully offline: no account, no server, no tracking
- Runs on Boox tablets with a stylus

**Not in version 1**

- Handwriting recognition or AI
- Computer opponents
- Other brands (the design leaves room for them)

**Never in scope:** two-tablet or online play. Every game must work on one shared tablet, so the app needs no networking.

## 2. Design rules

1. **The pen plays, the finger navigates.** Moves are drawn. Menus are tapped.
2. **Your ink stays — in the drawing games.** The app snaps a move to the board logically and
   keeps the hand-drawn stroke in Squiggle, Folded Monster, Two Halves, Blind Portrait and One
   Line Each. The duels tidy the lines: an accepted line is drawn as a straight line between its
   two dots, an accepted mark as a clean X or O centred in its cell (the first stroke is enough,
   more strokes in that cell are absorbed and never count). Fox stays solid, Owl stays dashed;
   the original strokes stay in the saved game, tidying happens only when drawing.
3. **No colour needed.** Players differ by solid and dashed lines, or by shape.
4. **No animation — except the bridge test.** Every state must read clearly as a still image; the one allowed animation is the Bridge Builders test drive (bending, break, fall, splash, stars), and nowhere else.
5. **Lift to play, undo if wrong.** Lifting the pen plays the move; Undo takes back the last move. Squiggle and Folded Monster keep Done for multi-stroke turns.
6. **One-screen rules.** Each game explains itself with one picture and at most three sentences.

## 3. Game priorities

Ranked by fun for two, build effort, reuse of shared parts, and fit with a shared tablet. These are design judgements, not user data.

| # | Game | Type | Effort | Needs | Release |
|---|---|---|---|---|---|
| 1 | Squiggle | Co-op | S | Free ink, handover | **P0** |
| 2 | Tic Tac Toe | Duel | S | Grid snapping | **P0** |
| 3 | Folded Monster | Co-op | M | Free ink, handover, masking | **P0** |
| 4 | Dots and Boxes | Duel | M | Edge snapping | **P0** |
| 5 | Paper Soccer | Duel | M | Node snapping, move rules | **P0** |
| 6 | Blind Portrait | Silly | S | Hidden ink | P1 |
| 7 | Two Halves | Co-op | S | Masking | P1 |
| 8 | Ultimate Tic Tac Toe | Duel | S | Nested grid | P1 |
| 9 | Bridge Builders | Co-op | L | Ink budget, simple physics | P1 |
| 10 | Sim | Duel | S | Node snapping | P2 |
| 11 | One Line Each | Co-op | S | Prompt list, handover | P2 |
| 12 | What Is It? | Silly | M | Saved games, handover | P2 |
| 13 | Growing Map | Co-op | M | Saved games, prompt list | P2 |
| 14 | Racetrack | Duel | L | Track detection, vectors | P2 |
| 15 | Sprouts | Duel | L | Curve intersection | P2 |

**Build order:** Squiggle first, because it proves the pen, the refresh and the handover with almost no game logic. Tic Tac Toe second, because it proves the grid.

**First after launch:** Bridge Builders. It is the most original idea here and the likeliest reason to remember the app, but it needs prototyping.

## 4. P0 game specs

### 4.1 Squiggle

- **Goal:** turn each other's scribble into a picture.
- **Flow:** A draws one continuous stroke. Handover. B adds to it until happy, then gives it a title. Swap roles.
- **Input:** A's turn ends at the first pen lift. B draws freely.
- **End:** after two pictures, show both side by side. No score.
- **Edge case:** a stroke that is too short is rejected with "Go a bit wilder".
- **Done when:** the original squiggle stays visibly distinct (heavier line) and both pictures can be saved as PNG.

### 4.2 Tic Tac Toe

- **Goal:** three in a row on a 3 x 3 grid.
- **Input:** any mark inside a cell counts. The app knows whose turn it is, so it does not need to recognise X or O.
- **Lift to play:** the first valid stroke claims the cell. More strokes in that cell belong to the same mark (for an X) until the other player plays in a free cell; a stroke in any other taken cell is refused and removed with its reason. The pen stays on: the screen redraws once the pen has rested a moment (about 0.4 s), so a multi-stroke mark is drawn in one go.
- **Snapping:** the cell holding most of the stroke length wins. If no cell holds at least 60%, the stroke is refused and removed with its reason.
- **End:** win line or draw, shown after about one second so the last mark can land; the pen stays on and more ink on the mark claimed last is accepted meanwhile, restarting that second. Then the pen pauses and a full GC refresh shows the result. Offer a rematch with the other player starting; New game appears only when the game is over, and Undo takes back even a winning move.
- **Done when:** marks in taken cells are refused (except more ink on the mark claimed last), multi-stroke marks such as an X count as one move, and undo after a win leaves the game running.

### 4.3 Folded Monster

- **Goal:** draw one creature without seeing each other's parts.
- **Flow:** A draws the head, B the body, A the legs. The next round starts with B.
- **Folds:** the page is folded into three equal zones — head, body, legs — with folds at 1/3 and 2/3 of the page height.
- **Masking:** while a player draws a part, show only a thin strip at the fold above that part (about 5% of page height), so lines can be continued. After each part the page is hidden the same way for the handover.
- **Ink limit:** a player's ink must stay inside their own zone plus a small overlap at the folds that bound it; ink outside is refused.
- **Zone marker:** the zone being drawn is marked on the page.
- **End:** full reveal, then name the monster.
- **Done when:** no hidden part is ever visible during handover, including as e-ink ghosting; ink outside the active zone is refused; strip position per part is covered by unit tests.

### 4.4 Dots and Boxes

- **Goal:** claim the most boxes.
- **Board:** 6 x 6 dots, giving 25 boxes, so there is no tie. A small 4 x 4 dot board (9 boxes) for quick games.
- **Input:** draw a line between two neighbouring dots and lift the pen; the line is played at once (no Done). A refused line is removed and the reason shows in the status line.
- **Snapping:** match the stroke's start and end to the nearest dots. They must be direct neighbours and the edge must be free.
- **Rule:** closing a box claims it and gives another turn. One line can close two boxes.
- **Display:** claimed boxes get a pattern per player, solid hatch or dots.
- **Undo:** one Undo button takes back the last line, including a box it closed and the extra turn that came with it. New game appears only when the game is over.
- **Done when:** extra turns, double boxes, the final score and undo after a closed box are covered by unit tests.

### 4.5 Paper Soccer

- **Goal:** move the shared ball into the opponent's goal.
- **Board:** 8 x 10 squares, with a goal two squares wide at each short end. The ball starts in the centre.
- **Input:** draw from the ball to one of the 8 neighbouring points.
- **Rules:**
  - A line can be used only once.
  - Moving along the outer border is not allowed.
  - Landing on the border or on a point already visited bounces the ball, and the same player moves again.
  - A player who cannot move loses.
  - A ball in a goal scores for the player attacking it, whoever moved it there.
- **Display:** a large ring marks the ball. Small ticks show legal moves, and can be turned off.
- **Undo:** the line is played when the pen lifts; Undo takes back the last move, including a bounce (the ball, the line and the turn come back) and a goal. New game appears only when the game is over.
- **Done when:** bounce chains, dead ends, own goals and undo after a bounce are covered by unit tests.

## 5. P1 and P2 in brief

**P1**

- **Blind Portrait:** both draw the other person while the ink stays hidden, then reveal together.
- **Two Halves:** each draws half of the same prompt. Only the seam is shared.
- **Ultimate Tic Tac Toe:** nine boards in one. The cell you choose decides the board your opponent plays next.
- **Bridge Builders:** build together with wood and rope from a shared ink budget to get a figure across a gap. The test is one slow drive (about 5 seconds) interpolated between five still positions that alone decide holding or breaking; it ends in either a stop with the stars appearing one after the other or a break with pause, fall and splash (about 1.5 seconds). A tap skips it, and with system animations off only start and result show. No other screen animates.

**P2**

- **Sim:** connect six dots. Making a triangle of your own lines loses.
- **One Line Each:** alternate single strokes on a secret prompt. A third person guesses.
- **What Is It?:** Fox draws a secret prompt, Owl writes what it is and draws the next one; four pictures, then the real prompts are revealed.
- **Growing Map:** each turn adds one place and one rumour. No winner, and the map is kept.
- **Racetrack:** draw a track, then race. Each move may change the last move by one square in each direction.
- **Sprouts:** join dots with curves and add a new dot on each. No crossings, and at most three lines per dot. The player who cannot move loses.

## 6. Architecture

Kotlin, a single app, with three layers:

```
app         menus, rules screens, gallery, settings
games       one package per game: state, rules, drawing
core        board snapping, handover, masking, storage
  ink       InkSurface interface
    onyx    Onyx Pen SDK implementation
    basic   MotionEvent fallback for emulator and other devices
```

Game rules are plain Kotlin with no Android or Onyx imports, so they run in fast unit tests.

```kotlin
interface InkSurface {
    fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener)
    fun setInputEnabled(enabled: Boolean)
    fun setInkVisible(visible: Boolean)
    fun refresh(full: Boolean, region: Rect? = null)
    fun close()
}

interface Game<S, M> {
    fun start(options: GameOptions): S
    fun readMove(state: S, strokes: List<Stroke>): MoveResult<M>
    fun play(state: S, move: M): S
    fun outcome(state: S): Outcome?
}
```

Drawing games such as Squiggle use `InkSurface` and the handover flow directly, and do not need `readMove`.

**Shared parts**

| Part | Used by |
|---|---|
| Handover screen ("Pass the tablet to B") | Squiggle, Folded Monster, most co-op games |
| Snapping to cell, edge or node | All grid games |
| Masking with a visible strip | Folded Monster, Two Halves |
| Gallery with PNG export | All drawing games |

**Storage:** strokes and game state as versioned JSON in app storage. Autosave after every committed move.

## 7. Onyx SDK notes

**Dependency:** start with `com.onyx.android.sdk:onyxsdk-pen:1.5.4.4`, published in September 2026 [1]. One project already uses 1.5.5 [2]. The official documentation page still shows 1.4.11 [3], so treat its version numbers as outdated. Pin the version.

**How drawing works [3]**

```kotlin
touchHelper = TouchHelper.create(view, callback)
    .setStrokeWidth(3.0f)
    .setLimitRect(limit, exclude)
    .openRawDrawing()
touchHelper.setRawDrawingEnabled(true)
```

| Need | SDK call |
|---|---|
| Fast live ink | `setRawDrawingEnabled(true)` |
| Show app changes, menus or handover | `setRawDrawingEnabled(false)`, redraw, then enable again |
| Blind Portrait | `setRawDrawingRenderEnabled(false)`, called after enabling raw drawing [4] |
| Keep buttons usable | Pass their areas as `exclude` in `setLimitRect` |
| Finished stroke | `onRawDrawingTouchPointListReceived` |
| Eraser button | `onRawErasing...` callbacks |
| Leaving the screen | `closeRawDrawing()` |

**Known traps**

- **The screen freezes during raw drawing.** While it is enabled the screen does not refresh [3]. Every move must therefore pause, redraw the app's own copy of the ink, refresh, and resume — keep that pause as short as can be.
- **Refresh budget.** A full GC refresh only on game start, game end, handover, reveal and about every 15 moves; every other update is a partial (GU) refresh of the changed area only (the stroke plus whatever the move changed: a claimed box, the moved ball) and the status line. Session saves happen after the frame is on screen, off the UI thread, in order, and are flushed in onStop. The one animation (the bridge test) refreshes only the changed board region in the fast black-and-white animation waveform at 4 to 6 frames per second, with the pen off, and ends with one clean full refresh.
- **Feel.** Buttons are still: no ripples, shadows or screen transitions. Test (debug) builds show the last pen lift to pen ready time as a small line on the screen and log it too; the target is under 300 ms.
- **Hidden API block.** On newer Android versions the pen can draw nothing unless the app exempts the hidden APIs the SDK uses [5]. Existing projects use `hiddenapibypass` 4.3 [6].
- **Awkward Maven repository.** Onyx publishes through `http://repo.boox.com` [6], and another project reports weak encryption on the secure address [7]. Limit that repository to the Onyx packages and verify checksums, or keep pinned AAR files in the repo.
- **Unstable brushes.** A comparable app disables three Onyx brushes because they can crash [8]. Use only the basic fountain or pencil style.
- **System gestures.** A three-finger swipe can trigger a screenshot [8].

**Platform:** minimum Android 10 (SDK 29), matching a comparable Boox app [8]. Kotlin with a plain `View` or `SurfaceView` for the game area.

## 8. Quality targets

- Live ink feels like the built-in Boox notes app.
- A committed move is redrawn within about half a second; in test builds the logged pen lift to pen ready time is under 300 ms.
- Handover does a full refresh, so nothing shows through.
- A game survives sleep, app switching and restart.
- Palm touches never count as moves.
- All controls are at least 12 mm wide.

The numbers are starting targets to verify on a device, not measurements.

## 9. Milestones

| Step | Result | Continue if |
|---|---|---|
| M0 Pen test | One screen: draw, pause, redraw, resume | Ink is fast and the switch is not annoying |
| M1 Squiggle | Handover, gallery, PNG export | Two people play it without explanation |
| M2 Tic Tac Toe | Snapping and rules engine | Moves are rarely misread |
| M3 Rest of P0 | Folded Monster, Dots and Boxes, Paper Soccer | All rule tests pass |
| M4 Public release | APK on GitHub, README, contributor guide | - |
| M5 Bridge Builders | Paper test, then prototype | It is fun with fake physics |

**Test on:** at least one black-and-white and one colour Boox, with the emulator using the basic pen fallback.

## 10. Open source

- **Licence:** Apache-2.0 suggested, to make reuse easy.
- **SDK terms:** Maven Repository lists `onyxsdk-pen` as BSD-3-Clause [1]. Confirm this in the package before bundling AAR files.
- **Contributions:** a new game must work on one shared tablet and should need only one package, one rules picture and its tests.
- **Names and art:** use original names and drawings, and describe rules in your own words.

## 11. Open questions

1. Which Boox models can be tested on?
2. Should finished drawings be stored only in the app, or also exported to a folder?
3. What should it be called?

## Sources

1. [onyxsdk-pen on Maven Repository](https://mvnrepository.com/artifact/com.onyx.android.sdk/onyxsdk-pen)
2. [zetteldraw, Boox pen proof of concept](https://github.com/GreatTA1998/zetteldraw)
3. [Onyx Pen SDK documentation](https://github.com/onyx-intl/OnyxAndroidDemo/blob/master/doc/Onyx-Pen-SDK.md)
4. [SadPaint, notes on SDK 1.5.4.4](https://github.com/mpdairy/sadpaint)
5. [Readest pull request 8818](https://github.com/readest/readest/pull/8818)
6. [math-tutor pull request 72](https://github.com/scottmttmn/math-tutor/pull/72)
7. [Hachure](https://github.com/noiseweaver/Hachure)
8. [Notable](https://github.com/Ethran/notable)
