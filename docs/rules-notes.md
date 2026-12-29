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
  player starts every bridge; Skip lets the rope player pass. One piece per turn, shared ink. A
  piece with both ends on anchors of the same cliff is refused.
- **Physics:** frame solver with pinned, bending-free rope bars; rope-only points get 1e-6·EA
  stiffness in x/y; ropes under pressure switch off and slack ropes reactivate; 16 rounds; a
  non-converged result is never a pass.
- **Space:** bridge 2 towers only (tower tops the only anchors above, road ends anchors, no dots
  below; bridge 3 no towers, dots above and a boat below; bridge 4 rock above, 4 cells, no cliff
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
  bridge (`BridgeSolutions.allStar`). B1: on foot 24 → bicycle 40; B2: on foot 24 → bicycle 40;
  B3: loaded cart 78 → bus 160; B4: loaded cart 78 → bus 160; B5: loaded cart 78 → bus 160;
  B6: loaded cart 78 → bus 160; B7: loaded cart 78 → bus 160.
- **Bridges (7 of 10 so far):** 1 cells 5, ink 850, target 120, on foot, bonus bicycle; 2 cells 6
  towers, ink 1000, target 80, on foot, bonus bicycle; 3 cells 4, boat below, ink 650, target 60,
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
- **Bridge 3 tuning:** cart 78, ink 650, target 60. Smallest known winning design 8 pieces
  (`BridgeSolutions.smallest(2)`, main only; pinned 9-piece all-star leaves 61.6 ink); wood-only
  designs may hold (24) but never reach the ink star (best wood-only leaves 58.6 of 650). 217 of
  5910 seeded bridges hold (3.7%), 206/217 fail the bus bonus; 46 ink-star winners.
- **Bridge 4 tuning (Round 5):** 4 cells, no cliff anchors, cart 78, ink 650, target 60, bus 160.
  Smallest known design 7 pieces, pinned (`BridgeSolutions.smallest(3)`, main + ink, leaves 96.8;
  every single piece is essential). 17 of 4070 seeded bridges hold (0.4%), 10/17 fail the bus
  bonus; wood-only holds 1 seeded design (11 pieces, leaves 35.0) and never reaches the ink star
  (exhaustive wood-only <=7 with cost <= 590: 0 wins). Pinned 12-piece all-star leaves 88.0 ink,
  no loose ropes; removing all ropes fails it. The old 5-cell diagonal wood trick is pinned in
  `BridgeProofTest` and can no longer be built on the 4-cell bridge 4.
- **Bridge 5 tuning (Round 6):** 5 cells, depth 1 row, no sky, anchors on the left cliff only
  (right cliff has the road anchor only), cart 78, ink 1000, target 130, bus 160. Smallest known
  design 8 pieces, pinned (`BridgeSolutions.smallest(4)`, main only, leaves 403.1 ink; every
  piece essential). 214 of 8135 seeded bridges hold (2.6%), 180/214 fail the bus bonus; 35
  ink-star winners; 144 unstable (rope rounds did not settle) and never counted as a pass;
  wood-only holds 2 seeded (cheapest 873.9, leaves 126.1 — never the ink star) and never gets all
  three stars; no recipe wins. Pinned 15-piece all-star costs 832.3, leaves 167.7 ink, no loose
  rope in its last picture (main or bus; a mid-walk picture may have one slack rope);
  removing all ropes fails it. Bridge 5 is as found and accepted by Daniel (Round 6).
- **Bridge 6 tuning (Round 6):** 5 cells, depth 2, one row of sky, boat in the middle (block
  75..175 below the road), anchors on both cliffs, cart 78, ink 1000, target 130, bus 160.
  Smallest known design 8 pieces, pinned (`BridgeSolutions.smallest(5)`, main only, 2 ropes, cost
  573.8, leaves 426.2 ink; every piece essential; it fails the bus). 369 of 16240 seeded bridges
  hold (2.3%), 324/369 fail the bus bonus; 130 ink-star winners; 1345 unstable (rope rounds did
  not settle) and never counted as a pass; wood-only holds 234 seeded but only 4 reach the ink
  star and none gets all three stars (exhaustive wood-only <=7 with cost <= 870: 1,086,662
  designs, 0 all-three-star wins); no recipe wins. Pinned 14-piece all-star costs 840.0, leaves
  160.0 ink, no loose rope in its last picture (main or bus); removing all ropes fails it. The
  smallest seeded design has 13 pieces; shrink
  swaps found the 8-piece design below the seed's reach (attainability, not minimality).
- **Bridge 7 tuning (Round 6):** 6 cells, depth 1, two rows of sky beside the rock, rock hanging
  over the middle two cells (block 100..200 above the road), anchors on both cliffs, cart 78,
  ink 1400, target 90, bus 160. Smallest known design 8 pieces, pinned (`BridgeSolutions.
  smallest(6)`, main only, 2 ropes, cost 649.5, leaves 750.5 ink; every piece essential; reaches
  the ink star and fails the bus). 95 of 15188 seeded bridges hold (0.6%), 80 of 95 fail the bus
  bonus; 81 ink-star winners; 732 unstable (rope rounds did not settle) and never counted as a
  pass; wood-only holds 2 seeded designs (19 and 21 pieces: one reaches the ink star, neither
  all three stars); no recipe wins. Pinned 19-piece all-star costs 1061.6, leaves 338.4 ink, no
  loose rope in its last picture (main or bus; mid-walk pictures may have one slack rope);
  removing all ropes fails it. The smallest seeded design has 13 pieces (4 ropes);
  shrink swaps found the 8-piece design below the seed's reach (attainability, not minimality).
- **Softened rules for bridges 5–10 (Daniel, Round 6):** wood alone may reach the ink star but
  no wood-only design may get all three stars (bridges 2–4 keep: wood never ink star); "no shared
  winners" counts only for the pinned designs (no pinned design of one bridge wins another).
  Bridge 5's pinned designs carry ropes, so they cannot be replayed on the wood-only bridge 1.
  `BridgeProofTest` encodes the softer rules for bridges 5-10 (seeded wood-only and the
  exhaustive wood-only walk test all three stars; the cross-bridge test uses the pinned designs
  only, and pins the replays it actually exercises: 50 bridge 1 winners replayed on bridge 5 and
  1 on bridge 6 — every other pair has no legal, road-complete replay because the grid points,
  materials, blocks or bridge length differ) and keeps the stricter rules for bridges 1-4.

- **Proofs/tests:** `BridgeProofTest` exhausts all designs for bridges 1 and 2 (3 / 42 designs,
  0 wins); every bridge from 2 on also exhausts ALL wood-only designs up to 7 pieces costing at
  most ink - target (bridge 2: 4,715 designs; bridge 3: 504,303; bridge 4: cap 590, 504,303;
  bridge 5: cap 870, 151,933; bridge 6: cap 870, 1,086,662; bridge 7: cap 1310, 1,767,342) and
  the tried counts are pinned in `BridgeProofTest`, so a broken connected walk cannot pass by
  trying fewer designs; it finds no wood-only ink star on 2-4 and no wood-only all three stars on
  5+. Bridges 3-7 pin smallest-known designs (8 / 7 / 8 / 8 / 8 pieces); every piece of a pinned
  smallest design is essential and every pinned smallest from bridge 3 on fails the bonus
  vehicle; every pinned all-star from bridge 2 on has no slack rope in its last picture (main
  and bonus vehicle) and fails when all ropes are removed. The 7-piece gap on bridge 3, the
  6-piece gap on bridge 4 and any gap below bridge
  5's, bridge 6's and bridge 7's pinned 8 are NOT excluded exhaustively; offline probes found no
  smaller design, and those probes are not checked in.
  Table: B1 266 solutions, 5.5%, 4 pieces/0 ropes; B2 886, 10.9%, 5/2; B3 217, 3.7%, seed min
  10 (pinned 8)/0, wood-only holds + never ink star, recipe wooden frame above; B4 17, 0.4%, seed
  min 8 (pinned 7)/2, wood-only holds but never ink star, no recipe; B5 214, 2.6%, seed min 12
  (pinned 8)/4, wood-only holds 2 seeded (no ink star, no all three stars), no recipe, 144
  unstable designs; B6 369, 2.3%, seed min 13 (pinned 8)/1, wood-only holds 234 seeded (4 ink
  star, no all three stars), no recipe, 1345 unstable designs; B7 95, 0.6%, seed min 13 (pinned
  8)/4, wood-only holds 2 seeded (1 ink star, no all three stars), no recipe, 732 unstable
  designs. The seeded search draws its materials in canonical Material order (WOOD, ROPE), so its
  counts do not depend on the order materialsForLevel lists them. No seeded winner of bridges 1-4
  wins another bridge; from bridge 5 on no pinned design wins another bridge; same-cliff refused;
  storage `bridgeBuilders2`.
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
