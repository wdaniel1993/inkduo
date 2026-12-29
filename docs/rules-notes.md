# Rule notes

Decisions taken where the spec left room, so a reviewer can check them and a contributor can
change them deliberately.

## Snapping

- **Tic Tac Toe** — the stroke length inside each cell is measured exactly (segments clipped to
  the cell rectangle), summed over all strokes of the move, and the winning cell has to hold at
  least 60% of the drawn length (spec 4.2).
- **Dots and Boxes** — the stroke's first and last point snap to the nearest dot within 45% of
  the dot spacing; they must be direct neighbours and the edge must still be free.
- **Paper Soccer** — the stroke has to start within 45% of the spacing of the ball and end within
  that distance of one of its eight neighbouring points. "Moving along the border" means a move
  along one of the four outer edges (both points on the same boundary line); a diagonal across a
  corner square, for example (0,1) to (1,0), is legal and bounces like any other arrival on a
  border point.
- A grid game keeps the hand-drawn stroke as it was drawn (design rule 2); the logical move is
  what the rules see.

## Paper Soccer

- Pitch: 8 × 10 squares (9 × 11 points). Goals are the two-square mouths centred on the short
  ends, so the goal points are the three boundary points x = 3, 4, 5 on the top and bottom edges.
- Player 0 (A) attacks the bottom goal, player 1 (B) attacks the top goal. A ball in a goal scores
  for the player attacking that goal, whoever drew the line (own goals count).
- A bounce is decided by the board before the new line: the destination point already has a line
  (the pitch outline counts for border points). After a bounce the same player moves again.
- A player with no legal move from the ball loses; a ball on a goal point ends the game at once.

## Board placement

- Dots and Boxes and Paper Soccer inset their board from the view edges (32 dp) so every outer dot
  or point is fully visible and easy to reach with the pen; the remaining area keeps its aspect
  (1:1 for Dots and Boxes, 8:10 for Paper Soccer) so the squares stay square and one snap tolerance
  fits both axes.

## Dots and Boxes

- 6 × 6 dots gives 25 boxes and 4 × 4 dots gives 9 boxes; both are odd, so there is no tie.
- A line that closes one or two boxes claims them for the player and keeps the turn.
- A claimed box is shown with a pattern — diagonal hatch for A, a dot pattern for B.

## Drawing games

- **Squiggle** — A's opening squiggle must be at least 12% of the board's shorter side long,
  otherwise it is refused with "Go a bit wilder". It is one continuous stroke; the first pen lift
  ends A's turn. The squiggle stays in a heavier line than the partner's additions.
- **Folded Monster** — the page is three equal zones (head 0..1/3, body 1/3..2/3, legs 2/3..1)
  with folds at 1/3 and 2/3 (`MonsterGeometry`, `MaskGeometry.foldRow/foldStrip`). While a part is
  drawn, only the band of about 5% of the page height centred on the fold **above** that part is
  visible (fold 1 for the body, fold 2 for the legs; the head has no fold above it and is unmasked).
  Ink must stay inside the zone plus the visible strip's own pixel rows at the folds it touches
  (`MonsterGeometry.band` takes its overlap edges from `MaskGeometry.foldStrip`, so allowed ink
  never reaches past what is shown) — `FoldedMonster.readStroke` refuses anything else and
  `commitPart` enforces the same rule. The zone being drawn is outlined and labelled. Round two
  starts with B.

## Lift to play (design rule 5)

- Tic Tac Toe, Dots and Boxes and Paper Soccer have no Done button: the pen lifting plays the
  stroke. One Undo button takes back the last move; New game is shown only when the game is over.
  A refused stroke is removed from the page and its reason shows in the status line — no dialog.
- Squiggle and Folded Monster keep Done (and Redraw) because a turn there is several strokes.
- Tic Tac Toe: the first valid stroke claims a cell; more strokes in that cell belong to the same
  mark until the other player plays in a free cell (`TicTacToeState.open`). A win or draw shows
  after one second (`resultDelayMs`); meanwhile strokes in the cell claimed last are still
  accepted (`TicTacToe.readMove`/`play` allow the open cell on a finished board).
- Pen and redraw timing is one pure state machine, `GridFlow` (core/game, no Android): events in
  `Start`, `PenDown`, `PenUp(stroke)`, `RedrawDue`, `ResultDue`, `FrameShown`, `Undo`,
  `DialogOpened`, `DialogClosed`, `Stop`; effects out `SetPen`, `Redraw(full, region)`,
  `StartTimer`, `CancelTimer`, `Save`, `ShowResult`, `ShowReason`. The screen forwards events and
  carries out effects; it keeps no timing state. One rule in every state: while the pen is down,
  the pen is never switched off, nothing is redrawn and a result is never shown. Pen-down cancels
  both timers; pen-up starts them again (also after a refused stroke). A refused stroke's reason
  stays in the flow's state (`reason`) until the next accepted stroke, Undo, a new game or a
  restart, and the UI refresh reads it, so the reason is still in the status line after the
  redraw has been shown. Tic Tac Toe's 400 ms
  resting wait (`redrawDelayMs`) and 1 s result wait live in the flow, so a second stroke that
  begins inside a wait never loses the pen. `GridFlowTest` runs event sequences on a fake clock.
- Undo is `UndoHistory` (core/game): the state and committed ink count before every move, so a
  continuation stroke is undone with the move that claimed the cell, and a closed box or a bounce
  is undone whole.

## Refresh and saving

- Full GC refresh only on game start, game end, handover, reveal and every 15 strokes
  (`BoardGameActivity.fullEveryMoves`, `FULL_EVERY` in Squiggle/Monster); every other frame is a
  GU partial refresh of the changed region (`OnyxRefresh.partial`, view pixels), the region being
  the stroke bounds plus the painter's `changedArea` (a cell, claimed boxes, the old and new
  ball), plus the small chrome views (`PenSession.chrome`: the status line, the timing label).
  A region clamped to nothing refreshes nothing; an explicit null means the whole view.
- Sessions are saved after the frame is on screen by `SessionSaver` (one worker thread, in order,
  coalescing to the newest snapshot; `post` queues gallery writes in the same order); a save still
  waiting for its frame is written in `onStop` before `flush()`. Grid-game sessions carry their
  undo steps so Undo works across a restart.
- Test (debug) builds log `pen lift to ready: N ms (GC|partial)` at tag `inkduo` and show the last
  value as a small line under the buttons (`Ui.debugLabel`, `PenSession.onTiming`). The number is
  the time the pen was off (from the pause for the frame to pen ready) — a deliberate wait before
  the redraw is left out. Target under 300 ms.
- Still buttons (no ripple, no shadow, no screen or dialog transitions) in `Ui.button` and the
  `InkduoTheme` style.

## Turns and handovers (UI)

- Tic Tac Toe, Dots and Boxes and Paper Soccer alternate turns on one screen with both players
  seated together; no handover screen.
- Squiggle and Folded Monster show a full-page "Pass the tablet to …" screen (a white sheet, pen
  paused) between turns, and the handover is part of the saved state (`HANDOVER` phase), so a
  restart at that moment shows the sheet again instead of skipping to the next player.
- The player to move is always written in the status line; A's ink is solid, B's is dashed.

## Storage

- Sessions are versioned JSON in app storage (`files/inkduo/session-<sessionKey>.json`) — the
  logical state plus the committed ink, saved after every committed move and on every refusal.
  `sessionKey` is the game id, except Dots and Boxes, which keys by board size (`dotsAndBoxes-6`,
  `dotsAndBoxes-4`), so the 6 x 6 and the quick 4 x 4 game keep separate saves.
- Session format version is 2; a version 1 session is refused (its saved board area predates the
  board inset), so an old save starts a fresh game instead of landing on the old board.
- A restored board is only accepted when its saved area still matches the current board
  (`Area.isCloseTo`, 2 px), so a resized screen cannot shift the grid, dots or fold strips.
- The gallery is `gallery.json` in the same place, format version 1 (unchanged, so existing
  galleries keep loading); a corrupt or foreign file is ignored, not a crash.

## What Is It? / "Was ist das?" (v0.4.0)

- Four pictures, two drawn by each player, eight turns: Fox draws 1, Owl guesses 1 and draws 2,
  Fox guesses 2 and draws 3, Owl guesses 3 and draws 4, Fox guesses 4, then the end
  (`WhatIsItRules.TURN_PLAYER/PICTURE/KIND`). A handover page only when the tablet changes hands,
  four times (turns 1, 3, 5, 7); between guessing and drawing the same player simply goes on.
- Drawing: secret prompt, at most ten lines, counter, eraser, undo. Guessing: the drawing on top,
  two ruled lines below, handwritten guess (eraser and undo work as before). Nobody sees a prompt
  that is not theirs before the end; four different prompts per game (`WhatIsItPrompts.four`).
- The end: one page per picture with the real prompt as title, the drawing and the handwritten
  guess, captions "Fox drew" / "Owl guessed" taken from the turn list. Every picture is saved in
  the gallery as one picture (two bands), PNG and backup included.
- Storage key `whatIsIt`; unfinished games from the older Picture Telephone test builds are
  ignored (old key `pictureTelephone`), saved gallery pictures stay visible (the renderer still
  draws three-band pictures).

## Bridge Builders (v0.4.0)

- One bridge is built together with a shared ink budget (`BridgeLevels.all`: gap 150 with 400 ink,
  gap 200 with 460 ink, gap 250 with 560 ink; 100 deep valley, light 50 grid, max beam length 112,
  snap radius 34). State is `BridgeState(level, beams, turn)` under the new session key
  "bridgeBuilders" (`BridgeCodec`); a beam is stored only between two snap targets and never twice.
- A pen stroke becomes one beam between its snapped first and last point (`BridgeRules.snap`,
  `BridgeRules.tryAdd`): refusals for a point off the grid, the same point, a duplicate, a beam
  longer than 112 or more ink than is left. The eraser swipe removes crossed beams and gives their
  ink back, Undo restores it, the eraser is free for both players.
- **Turns**: `BridgeState.turn` is the player to place the next beam; every accepted beam flips it
  (`BridgeRules.toggleTurn`), Undo restores the previous turn with the previous state, erasing
  does not change the turn, and after a failed test the other player starts. The two cards show
  whose turn it is ("Your turn: Draw a beam").
- **Physics** (plain Kotlin, `Physics.kt` `Frame`): a 2D rigid frame, three values per joint
  (x, y, rotation), solved with the stiffness method (EA/L axial, 12EI/L³ shear, 6EI/L² and 4EI/L
  bending; Gaussian elimination with partial pivoting). Anchors on the cliff walls are **pinned**
  (position fixed, rotation free). EA = 800 000 and EI = 400 000 (scaled by 200 from the first
  tuning so forces stay the same and the sag is small: a holding bridge sags at most 15 units;
  `SAG_LIMIT`; the drawings clamp displacements to it so nothing leaves the board).
- **Connections**: every beam is split at every anchor or grid point it ends on or passes over
  (`subdivide`), and the pieces meet there as rigid joints — a support under the middle of a long
  road beam holds.
- **Test**: the load walks. Five pictures (start, quarter, half, three quarters, across) are
  solved with Fox and Owl standing at that position (two point loads of 12 each, 20 apart; both on
  the left cliff at the start and on the right cliff across), plus each bar's dead weight of 0.06
  per unit. A bar breaks when `axial / 512 + bending / 768 > 1` (axial force plus the largest
  internal bending moment from exact statics: sampled at both ends, the midpoint and under every
  point load, including the uniform dead-weight term `-wy x^2 / 2`). The walk
  stops at the first picture where a beam breaks; a fully floating piece of frame makes the
  stiffness singular and is reported as unstable ("It wobbles").
- **Tuning** (`BridgeTest.theEnumerationFindsEnoughWinningBridgesAndMostFailuresAreBrokenBeams`):
  the seeded enumeration of road partitions with one or two braces per interior joint finds:
  level 1 (150, ink 400): 154 complete roads, 116 winners, 38 broken, 0 collapsed;
  level 2 (200, ink 460): 467 complete, 160 winners, 307 broken, 0 collapsed;
  level 3 (250, ink 560): 1493 complete, 167 winners, 1326 broken, 0 collapsed
  (numbers after the correct uniform-load bending term `-wy x^2 / 2` of the final review fix).
  A plain road fails on all three levels (a broken beam, not a collapse); level 1 winners need at
  least 3 beams. Hand-calculated tests: a beam with a load in the middle (PL³/48EI, P/2
  reactions, pins carry no moment), a single beam with a midspan point load (end slopes PL²/16EI),
  a cantilever (PL³/3EI tip, root moment PL), a floating frame is unstable, mirrored bridges give
  the same utilisation.
- **UI**: the five pictures are stepped by tapping Test/Next (no animation); the bridge bends by
  the solved displacements with Fox's and Owl's faces on the road; a broken beam is drawn as two
  heavy halves with a gap, then the friendly splash appears and the bridge is kept with the
  weakest beam marked so players can erase and brace. Passing a level moves to the next (playing
  again after the third).

## Paper Soccer pitch (v0.4.0)

- The pitch is white paper: no wash under the playable area. Every grid point is a black dot; no
  grid lines, so every line on the pitch is a played move. The outline is 3.4 dp (goal mouths
  5.5 dp), the halfway line is dotted (2.6 dp), and move hints are light grey dotted ticks.
- Fox's lines are solid and Owl's dashed (the ink keeps the stylish `styleFor(owner)`); the played
  lines are drawn on top of the dots. The ball is drawn in an overlay after the ink: a filled
  black dot (0.17 x spacing) in a white ring (0.34 x spacing) with a thin black rim, so it stays
  visible on top of the lines.
- Both goals are boxes outside the pitch, above and below the goal mouths (BoardGameActivity's
  pitch area reserves `PaperSoccerActivity.GOAL_BOX_CELLS = 0.5` grid cells above and below — goals about half a cell deep). The
  top box is Owl's goal (player 1 attacks y == 0), the bottom box Fox's (player 0 attacks
  y == rows). Each box has that player's wash, face and the caption "Goal for <name>" / "Tor für
  <name>" with the players' own names; no game line can run over the colour because the boxes sit
  outside the pitch rectangle.
- Scoring, bounces, saved games and codecs are unchanged. A saved 0.3.0 soccer game keeps its
  old (smaller) pitch rectangle and hand-drawn ink: `validRestored` accepts any pitch of the
  right shape that fits the board, so the update does not discard a game in progress.

## Duels against Owl (v0.6.0)

- A new duel starts with a choice page: "Two players" / "Against Owl" and, for Owl, Easy / Medium /
  Hard. The last choice is preselected and one tap on Start begins; a running saved game resumes
  directly (newest of the two saves). The game menu offers "Change opponent" / "Gegner wechseln"
  to reopen the page, and "Play again" (New game after a result) starts a rematch with the same
  opponent and level without the page. The reopened page preselects the level the saved Owl game
  carries (not only the last choice), and a level tapped on the page wins over it on Start.
- Human is always Fox, the bot is always Owl (also with a custom second-player name); the starter
  alternates as before. Two-player and Owl games keep separate session and running-score keys
  (`<key>` and `<key>-owl`); an Owl session also stores its level, so a running game remembers
  the strength it was started with.
- Owl thinks on a background thread, at most 300 ms for the whole turn (bounces and extra boxes
  included): every bot honours that deadline at every level (Hard's searches and the easy/medium
  rankings alike) and returns its best move so far, else a quick legal move. The runner's safety
  net (1 s) also answers with a quick legal move, so Owl always moves; the runner's single worker
  thread runs the compute and that quick fallback one after the other (plus one lock per bot
  instance), so no calculation ever overlaps a cancelled one (the bots' search memos are plain
  hash maps). A fallback move that keeps Owl's turn (it takes a box) gets a fresh request, so Owl
  never stalls on its own turn; leaving, restarting or Undo interrupts the worker and throws the
  old answer away. The pen never comes on while it is Owl's turn, the choice page is up or a
  result is on the screen (the pen session's own gate, checked wherever the pen would switch on; a
  dialog asks that gate when it closes, so a menu opened while Owl answered hands the pen back on
  the human's turn). The 1 s result wait of Tic Tac Toe and Ultimate keeps the pen on, so the
  winning mark can still be extended in its open cell. Owl waits about half a second
  and then draws the whole turn dashed with one refresh; "Owl is thinking…" appears only when the
  answer takes longer. Owl's last move carries a small dot in its cell corner (or on the edge
  midpoint) until the player draws; the dot's area is part of the next partial refresh. Undo in
  Owl mode takes back the player's move and Owl's whole answer.
- The bot levels separate on every game (200 games per matchup, sides swapped, 300 ms per turn):
  Medium beats Easy and Hard beats Medium in at least 65% of decided games; Tic Tac Toe Hard
  never loses.
