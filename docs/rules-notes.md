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

- **Materials:** free building for both players together: no hands, turns or Skip. Wood is stiff,
  pushes and pulls and is the only road; rope only pulls, goes slack under pressure, costs half
  ink, may be longer (170 vs 112) and connects only at its ends. Overlapping wooden pieces are
  refused everywhere (tryAdd, search, codec). One long wood stroke lays the road as 50-unit
  pieces; one stroke is one undo step. Bridge 1 has wood only; later bridges offer wood and rope.
- **Physics:** frame solver with pinned, bending-free rope bars; rope-only points get 1e-9·EA
  stiffness in x/y (solver pivot tolerance 1e-12·scale) so ropes in thin air cannot carry load;
  ropes under pressure switch off and slack ropes reactivate; 16 rounds; a non-converged result
  is never a pass. Drawing exaggerates bending 4x, capped at 15 units, as a smooth curve between
  dots; wheels and faces follow the curve, results are unchanged.
- **Space:** bridge 2 towers only, two rows high (tower tops the only anchors above, road ends
  anchors, no dots below; bridge 3 no towers, dots above and a boat below; bridge 4 rock above, 4 cells, no cliff
  anchors below (only the road ends are anchors), dots below; bridge 5 anchors on the left cliff
  only (below-road anchors on the left cliff, road ends at both cliffs), one row below, no dots
  above; bridge 6 a boat in the middle of a 5-cell gap (block 75..175 below the road: below dots
  only near the cliffs, at x 50 and 200, rows 50 and 100; anchors on both cliffs below the road;
  one row of sky dots above); bridge 7 a rock hanging over the middle of a 6-cell gap (block
  100..200 above the road: no sky dots at x 150, rows -50 and -100; sky dots beside the rock and
  one row of dots below the road across the gap; anchors on both cliffs below the road). Blocked
  space has no dots and nothing crosses it.
- **Vehicles (one value each):** on foot 24 (12 + 12 over Fox and Owl), bicycle 40, loaded cart
  78, bus 160, elephant 200. Two axles; five still pictures. **Bonus rule:** bonus heavier than
  required and at least half of winning designs fail with it; one pinned all-three-star design per
  bridge (`BridgeSolutions.allStar`). B1: on foot 24 → bicycle 40; B2: bicycle 40 → loaded cart 78;
  B3: loaded cart 78 → bus 160; B4: loaded cart 78 → bus 160; B5: loaded cart 78 → bus 160;
  B6: loaded cart 78 → bus 160; B7: loaded cart 78 → bus 160.
- **Bridges (7 of 10 so far):** 1 cells 5, ink 850, target 120, on foot, bonus bicycle; 2 cells 6,
  towers 2 rows high, ink 850, target 80, bicycle, bonus loaded cart; 3 cells 4, boat below, ink 650, target 60,
  loaded cart 78, bonus bus; 4 cells 4, rock above, no cliff anchors, ink 650, target 60, loaded
  cart 78, bonus bus; 5 cells 5, one row below, anchors on the left cliff only, ink 1000, target
  130, loaded cart 78, bonus bus; 6 cells 5, boat in the middle, depth 2, one row of sky, ink
  1000, target 130, loaded cart 78, bonus bus; 7 cells 6, rock over the middle, depth 1, two
  rows of sky beside the rock, ink 1400, target 90, loaded cart 78, bonus bus.
- **Goals visible before building:** the ink bar has a tick where the ink-star threshold ends
  (`BridgeInkBar.update(..., target)`); a centered "Bonus: Bus" line names the bonus vehicle.
  Start page: two-column sketch cards (gap, towers, boat, rock, anchors) with a single-line
  number + stars and a larger boat; the sketch draws the cliff anchors below the road, so bridge
  5 (left cliff only) differs from bridge 1, bridge 6's boat floats in the middle of the gap,
  and bridge 7's rock hangs over the middle of the gap;
  rows are weighted to fit ten cards without scrolling
  (pinned by `BridgeStartLayoutTest` at 600 × 800 dp) and an odd card count keeps the last card
  half width. After "Bicycle crossed too!" the
  bonus vehicle is drawn on the right cliff (last bonus picture), not Fox and Owl on the left.
  Texts: EN "Send the bicycle, too?" (small letter); DE per-vehicle articles ("Das Fahrrad auch
  hinüberschicken?", "Der Bus ist auch drüben!"), plural "Fuchs und Eule sollen hinüber".
- **Round 8 re-tune and proofs:** bridge 2 now has 6 cells, towers 2 rows high, ink 850,
  ink target 80, bicycle required, loaded cart bonus. Road (three 100-unit pieces) plus
  R(0,-100)-(100,0) and R(200,0)-(300,-100) carries the bicycle at 0.758; the 11-piece
  all-star adds six pieces and costs 759.1 (ink left 90.9); wood-only has no all-star design.
  Rope-only points use 1e-9·EA (pivot tolerance 1e-12·scale, slack threshold 1e-12) so ropes
  tied to free dots change the road strain by <1%. Overlapping wood is refused in tryAdd,
  search, exhaustive walk and codec; bridge 4's pinned smallest design is the legal 10-piece
  design. A rope now needs wood or an anchor/tower at BOTH ends (wood may still end at a free
  dot for a post); erasing wood removes any rope that loses its hold in the same undo step, and
  the hint offers wood before the rope it supports. Saved files replay wood before ropes and
  refuse unsupported ropes. The rule for every bridge with a rope is now: wood alone may hold
  and reach the ink star, but never all three stars (checked across seeded winners and every
  wood-only design up to 7 pieces; no counterexample known). Seeded table after the rope-hold rule: B1 376/4635 (8.1%, 4 pieces, 0 ropes, all-star 52);
  B2 1261/7840 (16.1%, 5/2, ink-star 685, bonus fails 1232, unstable 1143, all-star 3);
  B3 219/4682 (4.7%, 10/0, wood holds 24, bonus fails 198, unstable 184, ink-star 38, all-star
  2); B4 26/3419 (0.8%, 7/2, wood holds 0, ink-star 4, bonus fails 20, unstable 112, all-star
  0, pinned 12-piece all-star still all three); B5 194/7540 (2.6%, 11/4, wood holds 13/4 ink
  star, bonus fails 154, unstable 86, all-star 2); B6 545/15266 (3.6%, 12/1, wood holds 297/9
  ink star, bonus fails 454, unstable 1247, all-star 16); B7 159/14025 (1.1%, 13/4, wood
  holds 1/1 ink star, bonus fails 147, unstable 574, all-star 4).
  Pinned all-star designs all still pass main, ink and bonus;
  pinned smallest designs are essential and fail the bonus.
- **Proofs/tests:** `BridgeProofTest` exhausts all designs for bridges 1 and 2 (3 / 32
  designs, 0 wins); every bridge from 2 on also exhausts ALL wood-only designs up to 7 pieces
  costing at most ink - target (bridge 2: 33,748 designs; bridge 3: 247,739; bridge 4: cap
  590, 247,739; bridge 5: cap 870, 63,677; bridge 6: cap 870, 645,585; bridge 7: cap 1310,
  1,142,436) and the tried counts are pinned in `BridgeProofTest`, so a broken connected walk
  cannot pass by trying fewer designs; it finds no wood-only all-three-star design on bridges
  2-7. Bridges 3-7 pin smallest-known designs (8 / 7 / 8 / 8 / 8 pieces); every piece of a
  pinned smallest design is essential and every pinned smallest from bridge 3 on fails the
  bonus vehicle; every pinned all-star from bridge 2 on has no slack rope in its last picture
  (main and bonus vehicle) and fails when all ropes are removed. Gaps below/around the pinned
  smallest designs are not excluded exhaustively; offline probes found no smaller design and
  are not checked in. The seeded table is in the Round 8 bullet above. The seeded search draws
  its materials in canonical Material order (WOOD, ROPE), so its counts do not depend on how
  materialsForLevel lists them. No pinned design of any bridge wins another bridge (pinned
  count 0 legal road-complete replays); same-cliff anchors are refused; storage
  `bridgeBuilders2`.
- **Keep building (v0.5.0 follow-up):** after a pass the tools, Eraser and Undo stay active
  (only the drive locks them); once the first star exists both "Test" and "Test: <bonus>" stay
  visible, plus a separate Next bridge button; stars only grow and survive edits/reopen; a
  bonus break marks its beam, shows the bridge standing again and keeps all stars; the hint
  appears after three failed bonus tests too; bonus break text says "The bridge can't carry the
  loaded cart. You keep your stars." / "Die Brücke hält den beladenen Karren nicht. Deine
  Sterne bleiben." (right article per vehicle).
- **Pictures:** tower posts slim with top anchors; boat fits the valley floor at every size; rock
  hangs 62 dp above road; imposter preview shrinks onto the cliff; ropes 3.2 dp vs wood 6 dp; rule
  card shows wood/rope, no watercolour.
- **Test animation (v0.5.0):** Test starts ONE slow drive (5 s, `BridgeDrive.DURATION_MS`), no Next
  button. Hold/break is decided only by the five known pictures (`BridgeRules.test`); between them
  `BridgeDrive.interpolate` blends displacement, utilisation and axle positions. The whole plan is
  computed on a background thread before the first frame. A beam at or above `STRAIN_UTIL` 0.80 of
  its limit (1.0 = break) is drawn thicker and orange (E0 7A 1E) with two black pips, so e-ink
  shows the strain without colour. Break: the beam snaps (a gap at its middle), a 250 ms pause,
  then bridge and vehicle fall into the water (1000 ms), then the splash box shows for 250 ms —
  1.5 s in all — and the bridge stands straight again for bracing. Pass: the vehicle stops on the
  right cliff, the stars appear one after another (350 ms apart), then the result. A tap anywhere
  skips to the end (tap catcher over the screen); leaving the screen (`onStop`) cancels the drive
  cleanly; with system animations off only the start picture (120 ms) and the result show. Normal
  screens draw at 40 ms per frame; on Onyx 200 ms (5 fps) with `OnyxRefresh.animation`
  (ANIMATION_MONO on the changed board region only, DU fallback) requested after the frame
  commits, then one clean full GC refresh at the end. The pen is paused for the drive and back on
  when a break or wobble returns to building. The bonus vehicle uses the same drive.
- **Bridge rule card (v0.5.0):** EN "Build a bridge together: wood holds and pushes, rope only
  pulls. Pick your material, draw from dot to dot and close the road. Then test it and see if
  everyone gets across." / DE "Baut zusammen eine Brücke: Holz trägt und stützt, Seil zieht nur.
  Wählt das Material, zeichnet von Punkt zu Punkt und schließt die Straße. Dann testet, ob alle
  hinüberkommen." A rope on bridge 1 says there is no rope on this bridge.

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

## Duels against Owl (v0.5.0)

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

## Racetrack (v0.6.0)

- The grid is fixed at 20 x 26 cells (dots at x 0..20, y 0..26) on every device, never scaled by
  the screen: square cells, centred in the board area. Both cars start side by side on the start
  line, Fox to move.
- A move is the last move repeated, changed by at most one dot sideways and one up or down; a car
  still standing still starts from zero. The allowed dots are shown, the one reached by repeating
  the move unchanged is marked "same again" (`RacetrackMove.sameAgain`). Off the grid, off the
  road, a line that leaves the road and the other car's dot are not offered; the car can pass
  over the other car's dot on the way, it may only not land on it.
- The road is the track's centreline grown by `ROAD_HALF` (2 cells, so about four cells wide).
  The whole line must lie on the road, checked every `LINE_STEP` (0.05 cells) so a sliver between
  two legs of a pen-drawn track cannot be stepped over.
- A player with no allowed dot left crashes: the car stays where it is, its speed becomes zero and
  the turn passes (`Racetrack.settle`; the other player is settled the same way if the crash
  leaves them stuck too). After a finish, a crash of the last-chance player ends the race.
- One lap: one forward crossing of the start line (`LAP = 1`); a crossing backwards counts -1, so
  the shortcut does not pay. Standing on the line counts as past it. A crossing only counts when
  its point lies on the road next to the start (`Track.startZone`, the centreline within
  `CROSSING_REACH` = 4 cells of the start) — the line's extension crosses the far side of the
  loop too, and a pen-drawn hairpin may pass close to the start. If Fox finishes first, Owl gets
  one last move; if both finish, the car further past the line wins (`TIE` = 0.01 cells), else it
  is a draw.
- Three ready tracks (Oval, Circuit, Kidney), 16 to 22 moves for a perfect lap, and "Draw your
  own": one closed loop in one stroke, resampled every 0.5 cells and smoothed (circular moving
  average, radius 2, two passes). Refused with a clear reason when it is not closed (the pen's
  ends further apart than `CLOSE_TOLERANCE` = 2.5 cells), shorter than `MIN_TRACK_LENGTH` = 40
  cells, leaves the page (the centreline closer than `ROAD_HALF` to a board edge), crosses itself,
  or two parts that are far apart along the loop come so close that their road edges touch.
- A drawn track is saved with the game (`racetrack` key, own `racetrack-owl` for Owl); the ready
  tracks are saved by name. The bot builds its distances-to-finish table for every position and
  speed in the background at race start (cached per track, ~185 ms for the three ready tracks);
  Hard uses the table, Medium looks a few moves ahead, Easy brakes too late now and then. All
  levels answer within the 300 ms turn limit.
- Direction: the lap runs the way the centreline runs, and a filled ink arrow with a shaft
  (`Racetrack.directionArrow`) shows it on the race board and in every preview. The arrow sits
  beside the road inside the loop next to the start line, pointing along the start line's
  normal, clear of the road edge by 0.75 cells so it never covers a car (its ring reaches 0.6
  cells past the dot) or a marked dot; where the infield has no room for it, it goes on the road
  just behind the line, from 5.2 to 2.4 cells before the start, following the centreline
  (`Racetrack.pointAlong`). A move backwards over the line says
  "Wrong way" / "Falsche Richtung", a too-fast crash says "Too fast! <name> crashes and misses a
  turn" / "Zu schnell! <name> hat einen Unfall und setzt aus", a crash caused only by the other
  car blocking the way keeps "Crash! <name> stops and misses a turn" / "Unfall! <name> bleibt
  stehen und setzt aus" (`Racetrack.crashTooFast`), and the lap that gives the other player one
  last move says "<name> is across. <other> has one last move" / "<name> ist im Ziel. <other> hat
  noch einen Zug" (`Racetrack.notice` classifies into `RacetrackNotice.Kind` CRASH / LAST_MOVE /
  WRONG_WAY with the player it is about; the note stays until the next move is played).
- The road border is `Racetrack.roadEdges`: the centreline offset exactly `ROAD_HALF` each way,
  with `trimLoops` dropping the ear an offset makes on the inside of a corner tighter than the
  road (at each crossing the shorter arc goes and the crossing point takes its place). The
  kidney's plain offset crossed itself on both sides; the trimmed border is a simple loop.
- The rule card text (EN/DE) is the ending v0.6.0 wording: the car keeps its momentum (last move
  give or take one dot in each direction), speed up on straights and brake for corners, too fast
  crashes and restarts from standstill, one lap in the arrow's direction, the other player gets
  one last move after a finish. Everyone who saw the old card sees this one once
  (`RacetrackActivity.KEY_RULES_MOMENTUM_DONE` resets `rules_seen_racetrack` once).
- The phone pad buttons draw the real move each makes as an arrow from a dot (`PadOption`,
  `Racetrack.padOptions`), same cell scale on all nine (shrunk together when the longest does not
  fit), middle "same again" thick-framed and empty from standstill, disallowed moves visible in
  grey and disabled, each with a content description like "3 right, 1 up" / "3 rechts, 1 nach
  oben". Touching a button previews its line and marked target dot on the track; sliding off
  cancels, lifting on the button plays.
- The momentum guide (`Racetrack.momentum`) is a thin grey dashed line from the car whose turn it
  is to its "same again" dot, distinct from Owl's ink; off the road it stops at the road edge
  with a small cross, and it is absent from standstill.
- The rules picture (`RulesView.drawRacetrack`) shows a straight and one corner: the solid car
  moves 1, 2, 3 dots then shorter steps round the corner; the dashed car moves 1, 2, 3, 4, 5 dots
  and leaves the road, marked with a cross; the direction arrow stays. The menu drawing
  (`MenuActivity.racetrackArt`) shows the arrow inside the loop and both cars driving its way.

## Sprouts (v0.6.0)

- 3, 4 or 5 dots on the tablet, 3 or 4 on a phone; default 3, the choice is stored and a restored
  game keeps its own count. The starter swaps after every game.
- A turn is one line from a dot to another, or back to the same dot (a loop). It may not cross or
  touch a line, itself or another dot. Every line gets a new dot on it, near the middle where
  there is the most room. A dot takes `ENDS_PER_DOT` = 3 line ends; a new dot already has 2, a
  loop uses 2. Full dots turn solid black. The rules screen tells a real crossing or touch
  ("The line crosses or touches a line" / "The line crosses itself" / "The line crosses or
  touches a dot") apart from a mere gap violation ("Too close to another line" / "The line is
  too close to itself" / "Too close to a dot"): a dot is touched when the route comes within
  the dot's own circle (`Sprouts.dotTouch`, 1.1 % of the board's short side), a line or the
  route itself is touched when two of its segments actually meet (`segmentsCrossOrTouch`,
  ignoring meetings at the route's own dots). The gap rule itself is unchanged. The rules picture (`RulesView.drawSprouts`) and the
  menu drawing (`MenuActivity.sproutsArt`) follow the same rule: the only black dot is one with
  three ends (a line plus a loop), every other dot is an open ring.
- The gap rule (`Sprouts.GAP_FRACTION` = 0.03 of the board's short side) is one shared rule: the
  stroke check and the free-space search (`SproutsSearch`, a fine raster of 240 cells along the
  board's longer side, flooded into components) use the same distance, so the game never ends
  while a line can still be drawn and never goes on when none can. A stroke's ends snap to dots
  within `SNAP_FRACTION` = 0.045; the line is drawn lightly smoothed but the route never changes
  (tidy lines show the stored route).
- The search runs in the background from `stateShown` and never blocks the pen; the game ends
  over the result through `UndoHistory.settle`, without an undo step, so Undo still takes back
  the last line. `anyMove` falls back to a doubled raster before it ends a game.
- "Show a move" in the menu marks two dots that still connect with grey dashed rings; a new
  position or Undo takes the hint away.
- Bot: two levels, Easy and Medium. Hard is not offered — three plies against Medium measured
  57.5% and 47.5% of decided games in two 40-game runs, so it is not clearly better; `BotLevel.HARD`
  plays Medium's move there. Every move is a real `SproutsSearch.line` that passed the gap rule,
  read from the same `links` the search uses to decide whether a line is left. Sprouts is parity:
  n dots with room to spare lasts 3n - 1 moves, so the winner follows from the dot count and the
  starter. Tournament (200 games, 3/4/5 dots rotating, sides swapped, both starters, 300 ms per
  turn): Medium 149 - 51 Easy, 74.5% of decided, 0 unfinished, slowest move 287 ms (before the
  open-space routes: 156 - 44, 78.0%); random full
  games last at least 2n moves (0% end under 2n on the tested boards).
- Owl's lines (`SproutsSearch.line(..., wide = true)`, used for every line the bot plays — the
  quick line, the root's candidates and Easy's lines; the tree's own answer lines keep the cheap
  shortest path) prefer open space: `FreeGrid.clearance` is a chamfer distance from every free
  cell to the blocked cells, and `openPath` takes the shortest route through open cells (about
  two gaps clear of every line and dot) except within `attach + 2 gaps` of its own two dots,
  falling back to the shortest path where the board has no room. They are drawn as soft curves:
  `Sprouts.soft` rounds the corners of the simplified route (moving average, radius 3, 3 passes)
  and the candidates fall back to the lighter smoothing, plain and direct routes if that breaks
  the gap rule. `SproutsBotTest` pins both: a line keeps ≥ 1.8 gaps from the existing line away
  from its own dots, and the worst turn between consecutive points stays under 15°. The space
  test (`wideLine`) keeps its own routes, so its numbers are unchanged.
- Space test with lines as a real hand draws them (`SproutsWideProofTest`, `SproutsSearch.wideLine`):
  48 short, direct random games say little about real players, so 300 games per dot count are
  played with wide detours (the shortest route blocked, the detour taken, up to three routes, the
  longest accepted one kept) and big loops (the widest exit pair across the dot, then round its
  own cells): **3 dots 300 games 6..8 moves (mean 7.7), 0 under 6 (0.0%); 4 dots 7..11 (mean 10.2),
  1 under 8 (0.3%); 5 dots 10..14 (mean 12.5), 0 under 10 (0.0%)** — far under the 5% limit, no
  gap or board change. Nothing goes past 3n - 1 and no game stops with a line still left. The
  300-game run takes about four minutes, so the class runs in `:app:bridgeProofs` (CI runs it when
  the Sprouts sources or the proof test change), not in the normal unit tests.

## Landscape windows and targetSdk 36 (v0.7.0)

- **targetSdk stays 35.** Android 16 ignores the manifest portrait lock on large screens from
  targetSdk 36 on, so the lock is kept on 35 (`PhoneRotationTest` pins that every registered
  activity still declares `screenOrientation="portrait"`). The app must stay usable anyway
  whenever a window is wider than tall: split screen, a resizable or desktop window, or an
  Android 16+ large screen where the lock is ignored.
- **The portrait page:** in a window wider than tall `InkActivity` lays the app out as its 600 x
  800 dp phone page, centred. The density is `windowHeightPx / 800` so the page is exactly 800 dp
  tall, the page width is 600 dp (`round(600 * density)` px), `resources.displayMetrics` and
  `resources.configuration` report the page (600 x 800 dp) instead of the window, and the content
  frame (`android.R.id.content`) is a centred column of that width, the rest of the window is
  paper. Every narrow-layout rule reads the pinned width, so the same screens that fit at 600 x
  800 dp fit here, nothing is cut off.
- **The pen:** finger/MotionEvent touches are dispatched through the view hierarchy, so the
  board's offset inside the centred page is applied by the framework; `LandscapeWindowTest`
  strokes a Tic Tac Toe cell in window coordinates through the decor and the move plays. The
  Onyx raw-drawing path is not covered by a test: `TouchHelper.create(view)` is given the board
  view, so the SDK should map through the view's window position — **unverified on the tablet**.
  `PenSession` reopens the surface when the board moves as well as when it resizes (a centred
  page or an inset shift), so the SDK sees the new position.
- **Live resizes:** the manifest keeps `configChanges` (orientation, screenSize, screenLayout),
  so the platform does not rebuild a screen on a turn or resize. `InkActivity.onConfigurationChanged`
  calls `recreate()` when the orientation flips between portrait and landscape, because the page,
  density and pinned resources are decided at attach time.
- **Tests:** `LandscapeWindowTest` at 1280 x 800 dp and 992 x 750 dp (both at 1x), German at
  992 x 750 dp and xhdpi at 1280 x 800 dp: the centred column and paper strips; `LayoutAudit` on
  every screen (all 22 activities, plus a Racetrack race with its pad) in each of those
  configurations; the pen-mapping test; a live flip to portrait rebuilds the screen.
  `PhoneRotationTest` and `TabletLandscapeTest` were updated: a landscape window of any size,
  phone or tablet, shows the centred page rather than the old smallest-width scaling.
  `LayoutAudit`'s 88 dp button limit is compared in px (`(88 * density).toInt()`) because `Ui.dp`
  truncates to whole px (at density 0.9375 an 88 dp button is 82 px).
- **Still open for targetSdk 36:**
  - Nothing has been run on an Android 16 device; the lock is only kept by staying on 35.
  - A tablet landscape window shows the 600 dp phone page, not a tablet-width landscape layout;
    there is no wide landscape layout (the tablet's own 992 dp portrait layout is not used in
    landscape).
  - Dialogs are their own windows and are centred by the system at their own width: they are
    narrow-styled but not clamped to the 600 dp page.
  - The Onyx raw-drawing pen position with a shifted board view has not been checked on the BOOX
    (the live surface, live ink vs committed ink, and `refreshScreenRegion` in a centred page).
  - Landscape screenshots are not part of `docs/design`; insets/cutout on the short side in
    landscape are untested on a device.
  - The live resize starts a fresh game: the saved board `Area` no longer matches the new board,
    so the session is dropped after a rotation (the pre-existing resize policy, now reachable by
    an orientation flip).

## Growing Map / "Wachsende Karte" (v0.7.0)

- One shared map, nothing secret: no handover page, only the active player card. Fox draws the
  coast with one closed line (a second coast stroke is refused with a message; Undo takes the
  line back). Done also refuses a coast whose two ends are further apart than 4 % of the shorter
  board side (`GrowingMapRules.coastClosed`, `COAST_CLOSE_SHARE`). After the coast the first
  place comes from a prompt (44 EN / 45 DE prompts in `GrowingMapPrompts`).
- Every turn has two steps (`MapStep.PLACE`, `MapStep.RUMOUR`). The place is drawn anywhere on
  the board with Undo, Redo and Eraser for this step's lines only — every step starts a fresh
  `LineTools` turn, so no Undo or Eraser reaches an earlier step's lines. The rumour is one
  handwritten line on the ruled strip at the bottom of the board (rules at 0.78 and 0.94 of the
  board height). Done without a line is refused in the status line.
- The next player sees the previous rumour fitted into the banner at the top of the screen and
  draws a place that answers it; the place has no prompt. "Give me an idea" sets a prompt for
  the place being drawn from the prompts not yet used in this map.
- A place gets its small number (0.06 x the shorter board side, 600 weight) as soon as it has
  lines; the place still being drawn has none. `GrowingMapNumbers.spots` is computed from the
  committed map only (never per frame, never per stroke lift — a place still being drawn adds
  no ink, so the numbers never jump while the pen is down) and `pick` walks rings of growing
  gaps, eight positions per ring, taking the first spot that is inside the board and touches no
  ink (a box outside the board costs a million, every stroke it touches one). The ink test pads
  the square spot by 0.3 x size on every side, which also covers the wider glyph of a two-digit
  number (about 0.56 x size per digit; a test pins that a walled-in place takes a wider ring and
  that the nearest-ring spot really is on the wall). The search runs over flat segment arrays
  with bounding boxes (`InkIndex`), allocation-free. The number is drawn in
  `InkBoardView.overlay` with a cached `Paint` and never touches a stroke; a pixel test asserts
  the number is inked while the next place is being drawn.
- Eight places per map (`FIRST_ROUND`), then the map is named (dialog, pre-filled "Our map") and
  saved in the gallery as one picture: the map in the upper 56 % with its numbers, the rumours
  as a numbered list below, the numbers as `PictureNote`s (drawn in the app font, in the PNG
  and in the backup; the map itself travels in the picture's `map` field). After the eighth
  rumour the naming step needs no more drawing.
- From the gallery a map has "Keep growing": four more places, target 12 then 16
  (`GrowingMapRules.grow`); the picture is replaced (same id) only when the new round's last
  rumour is written, and a growing round keeps the old name (no naming dialog). At sixteen
  places the button is gone. The picture being grown travels in the map (`growId`, `growTitle`),
  so a round left and reopened from Keep playing (no grow intent) still replaces its picture;
  a recreate with the grow intent keeps the in-progress session instead of regrowing. At finish
  the title is re-read from the gallery (a rename while the round was open wins); a picture
  deleted meanwhile stays deleted and the finished round becomes a new picture (new date). A
  restore or a grow in a board of another size is scaled into that board
  (`GrowingMapRules.rescale`, centred, uniform; the lines of the step being played come back as
  that step's strokes via `stepLines`) — an old pixel coordinate is never reused in another
  board, and a gallery map from another device still grows. A layout listener on the board runs
  the size check on every layout, not only the first start.
- A session saved during the last place of a round (places.size == target, step PLACE or
  RUMOUR) is valid. The codec requires one coast line before any place (`coast.size == 1` past
  COAST, at most 1), every place before the one being drawn complete (lines and rumour), a
  drawing in the RUMOUR step, and every place drawn and rumoured at NAMING. Storage key
  `growingMap`.
- Backup: note sizes are written `decimal4` and rounded with `r4`, map width/height with `r2`,
  so `Backup.rounded` equals what export writes and importing a map back into the gallery that
  holds it adds nothing (`BackupTest`/`GrowingMapFlowTest`).
- The reveal page hides the playing column (`INVISIBLE`), so no game chrome stays behind it;
  the lines are solid (the map is in `DRAWING_GAMES`) and the board stays white while drawing
  (no watercolour under the map).

## Sink the Fleet / "Schiffe versenken" (v0.7.0)

- 8 x 8 sea per player (`SinkFleetGeometry.GRID = 8`), ships of 4, 3, 3 and 2 cells
  (`SHIP_SIZES`). A ship is placed by one straight line through its cells (a lift is the
  placement, no Done): a line that leaves its row or column by more than 0.8 cells is refused as
  not straight, a ship that touches another one (corners included, `touchesAny`) is refused, and
  only a length still missing from the placer's fleet is accepted. "Place them for me"
  (`SinkFleet.autoPlace`) fills the remaining ships at random and keeps the ships already laid;
  ships can be moved (Undo) until Ready. Ready needs the whole fleet (`fleetComplete`). The
  first placer is Fox; the second player places at once after Ready; the starter shoots first and
  the starter swaps on every rematch (`SinkFleet.rematch`).
- A turn is three shots (`SHOTS_PER_TURN = 3`): a cross drawn in one cell (every point of the
  stroke must land in the same cell — otherwise "Draw a cross in one cell") or, with fewer than
  three cells left on the target sea, as many as are left (`shotsThisTurn`). Nothing is shown
  while the shots are pending: after the third all three results appear together — a miss cross,
  a hit cross with a black dot, a sunk ship outlined round its cells (`SinkFleetPainter` draws
  both seas from the state alone, the board carries no ink: `showsInk = false`). The results stay
  until Done; the pen is off and Undo is gone while they show.
- The big sea on top is the other player's sea with your shots; your own small sea is below
  (0.42 of the big one's side, 0.05 gap) with your fleet and their shots. The seas keep
  `EDGE_PAD` = 2 % of the board height free at the top and bottom, so they never rest on the
  board edge where the Undo row sits (they did at 600 x 800 dp: the small sea touched the Undo
  button). Cell side in real dp (seas 8 cells wide): 360 dp 42.7, 376 dp 44.5, 600 dp 44.3,
  750 dp 53.3, 992 dp 63.5 — at least 40 dp everywhere, both seas on the page without
  scrolling, so the "own sea on tap" fallback is not needed. At narrow widths the player cards
  and the score line are dropped (`showDuelHeader = false`, margin 16 dp) and the turn lives in
  the status line.
- Both players get the same number of turns: when the starter sinks the other fleet first, the
  other player still gets one last turn; if that last turn sinks the starter's fleet too the
  game is a draw (`SinkFleet.done`); when the second player sinks first the game ends at once.
- Two players on one device: a handover page before each placement and before each turn, with
  the players' own names; the page covers the board (nothing of either sea is visible behind it),
  leaving the app (`onPause`) puts the page up too, and the window carries `FLAG_SECURE` so no
  system screenshot or app-switcher picture shows a fleet. Undo ends at every turn boundary
  (results shown, start of a shooting turn, handover, game over): `dropUndoAtBoundary` resets the
  undo history then, never across a handover. The Keep playing banner names the game and whose
  turn it is, nothing of the fleets (`MenuGalleryTest`). Reopening a saved game asks "Who is
  playing?" and then shows the handover page before the seas.
- Against Owl there is no handover page; Owl places its fleet unseen (random) at Fox's Ready and
  shoots without a page. The bot is only ever given a `SinkFleetPlayerView` (own fleet, shots
  received, shots fired, pending, hits, sunk ships) — never the hidden fleet: two games that
  differ only in the hidden ships give the same shots (`SinkFleetBotTest`). Hard shoots where the
  most possible ships still fit, Medium follows up hits, Easy follows up only about a quarter of
  the time. Tournament (200 games per pair, sides swapped, 300 ms per turn): Hard 137-37-26 vs
  Medium and 182-10-8 vs Easy, Medium 125-52-23 vs Easy; every game ends within 64 shots (at
  most 63 shots by one side).
- Screens: `SinkFleetScreensTest` and its size/language subclasses shoot "Who is playing?" (two
  players and Owl), the handover page, placing, shooting with pending crosses, the results of a
  turn (a sunk two-cell ship, hit dots, a miss) and the rule card at 992/750/600/376/360 dp in
  EN and DE; it audits every shot with `LayoutAudit`, asserts the cell is at least 40 dp in real
  dp at 360 dp and the seas stay inside the board with the edge pad, and checks the rule picture
  has room and is inked (the German rule text was shortened so the picture still shows at 600 x
  800 dp). The rules picture (`RulesView.drawSinkFleet`) shows the big other sea with a sunk
  two-cell Owl ship (dashed outline, Fox's solid crosses and hit dots, one miss) above the small
  own sea with Fox's ships and Owl's dashed crosses. Storage key `sinkFleet` (two players) and
  `sinkFleet-owl`, own score keys, same as the other duels.

## Saved games do not depend on the window size (step C)

- One shared board fit, `BoardFit` (`core/game/BoardFit.kt`): a board saved on one rectangle is
  fitted into the rectangle of the board it is opened on — one uniform scale for both axes (never
  stretched), centred. `BoardFrame` maps points, strokes and areas with the same scale and offset.
- Every save carries its board rectangle and is fitted on restore, never ignored and overwritten
  by a fresh game: the duels (`BoardGameActivity`: `stateArea` + `fitState`, the fitted state,
  the session ink and every undo snapshot take the same frame; the grid games only change their
  area, Sprouts moves its dots and routes too, Racetrack keeps its track in grid units),
  Squiggle, Folded Monster (state parts and the saved ink), Growing Map (it stores a `frame`
  rectangle in the save — its own board's shape, never the last window), Two Halves, One Line
  Each, Blind Portrait and What Is It? (their snapshots now carry an `area`; saves from before
  have none and are restored as they were). Bridge Builders needs nothing: its state is in world
  units and only the geometry maps it to the screen.
- The fitted rectangle keeps the saved board's own shape, so fitting to another window and back
  derives the same rectangle from the target size every time: twenty window changes move no point
  by more than float rounding (< 1 px, pinned in `BoardFitTest` and `BoardRescaleTest`).
- The Together drawing screens restore once the board has its laid-out size (a layout listener),
  the same way Squiggle and Folded Monster already did.
- Old 0.3.0 Paper Soccer saves are now fitted into the current pitch rectangle instead of kept
  at their old pixels (same 8 : 10 shape, one uniform scale): the points follow the pitch the
  painter draws (`PaperSoccerUpdateTest`).
- Known limit: on a letterboxed Growing Map the number circles are still sized from the board's
  short side (`sizeFor(state.width, state.height)`), not the map's frame.
