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

## Bridge Builders (v0.5.0)

- **Materials and turns:** wood is stiff, pushes and pulls and is the only road; rope only pulls,
  goes slack under pressure, costs half ink, may be longer (170 vs 112) and connects only at its
  ends. Bridge 1 is wood for both; later bridges swap wood and rope after every bridge. The wood
  player starts every bridge (bridge 3: Owl on wood, turn 1); Skip lets the rope player pass.
  One piece per turn, shared ink. A piece with both ends on anchors of the same cliff is refused.
- **Physics:** frame solver with pinned, bending-free rope bars; rope-only points get 1e-6·EA
  stiffness in x/y; each round switches off ropes under pressure and switches back slack ropes
  whose ends moved apart; 16 rounds; a non-converged result is never a pass.
- **Space:** bridge 2 towers only (tower tops three rows above the road are the only anchors above
  it; road ends remain anchors), no dots below; bridge 3 no towers, dots above the road and a boat
  below, wooden frame above with hanging ropes; bridge 4 overhanging rock 62 dp above the road
  (vehicle clearance) and no anchors below the road. Blocked space has no dots; nothing crosses it.
- **Vehicles (one value each):** on foot 24 (split 12+12 over Fox and Owl; one value only),
  bicycle 40, loaded cart 106, bus 160, elephant 200 (short, very heavy). Two axles; five still
  pictures. **Bonus rule:** the bonus is always heavier than the required vehicle, and at least
  half of the winning designs fail with the bonus. B1 on foot 24 → bonus bicycle 40; B2 on foot
  24 → bonus bicycle 40; B3 loaded cart 106 → bonus bus 160; B4 loaded cart 106 → bonus bus 160.
  Pinned `BridgeSolutions.allStar` design per bridge gets all three stars (main, ink target, bonus).
- **Four bridges:** 1 cells 5, ink 850, target 120, on foot, bonus bicycle; 2 cells 6 with towers,
  ink 1000, target 80, on foot, bonus bicycle; 3 cells 4, dots above, boat below, ink 635, target
  15, loaded cart, bonus bus; 4 cells 5, rock above, no lower anchors, ink 1100, target 60, loaded
  cart, bonus bus.
- **Proofs:** exhaustive test tries ALL road-complete designs with fewer pieces than the minimum
  (including subdivided wood nodes): 1 (<4, 3 tried), 2 (<5, 42), 3 (<6, 65,110), 4 (<7, 487,719)
  — none wins. In the seeded search every winner from bridge 2 on uses at least two ropes; wood
  alone never wins bridges 2–4. Table: 1: 266 solutions, 5.5% hold, smallest 4 pieces/0 ropes,
  recipe two diagonals below, wood-only holds+ink star (wood for both); 2: 886, 10.9%, 5/2, ropes
  from the towers; 3: 18, 0.3%, 11/2, no recipe; 4: 31, 0.3%, 11/4, no recipe. Bonus failures:
  190/266, 884/886, 13/18, 25/31. No seed-search winning design of one bridge wins another.
  Storage `bridgeBuilders2`; codec replays every piece through `tryAdd`, so old trick saves fail.
- **Stars, start page, hint:** best 3 stars saved per bridge (bit 1 vehicle, bit 2 ink target, bit 4
  bonus); start page lists all bridges with ★★☆ and locks the next until the previous has one star
  or three failed tests; "Show a hint" appears after three failed tests, marks two dots of a legal
  missing piece (pinned design route, otherwise a non-overlapping piece reinforcing the
  broken/weakest beam's ends), and costs no star.
- **Pictures:** tower posts slim with top anchor dots; boat floats fully visible above buttons at
  every supported size (shrinks to fit); rock hangs 62 dp above road; vehicle preview shrinks
  uniformly onto the cliff; ropes 3.2 dp vs wood 6 dp; rule card shows wood (thick) and rope (thin),
  no watercolour.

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
