# M0 device test (Boox Note Air6 C)

The checklist runs on the normal game build: install the APK, open **Inkduo**, and answer each
check pass or fail in a comment (what was seen: timing, doubled ink, ghosts, missed samples).
Every check names the screen it is done on. Pen and snapping are done in **Tic Tac Toe**, masking
and handover in **Folded Monster**, the board edges in **Paper Soccer**, the gallery in **Squiggle**.

## Pen and ink

1. **Live ink is as fast as Boox Notes.** *Tic Tac Toe* — draw fast circles and slow diagonals in a
   cell. Ink should keep up with the stylus, no visible lag or dropped tails.
2. **Stroke fidelity.** An X in a cell looks like what was drawn: shape, joins, no gaps, no offset,
   no doubled strokes. After each pen-up the app redraws its own copy; a committed move should
   appear within about half a second.
3. **Finger and palm do nothing.** Rest the hand on the board while drawing an X; a finger tap on
   the board must not draw. Buttons and the **Undo** row must still respond to a finger.
4. **Lift to play, undo if wrong.** *Tic Tac Toe* — draw one leg of an X in a free cell and lift
   the pen: the stroke stays at once and the line says B to play (there is no Done button). Draw
   a stroke in a cell that is already taken (not the one just claimed): it vanishes and the line
   says "That cell is taken" — no dialog. Tap **Undo**: the last move is gone, including the
   winning mark of a finished game.
5. **Controls are 12 mm or more.** Every button (*Undo*, *New game* once the game is over, *Ticks
   on / off*, menu, rule card, **Start**) is easy to hit with a finger.

## Masking and handover (Folded Monster)

6. **Three zones and the fold strip.** *Folded Monster* — the page shows two faint fold lines at
   1/3 and 2/3 of the board, the head zone is outlined and labelled **head**, and the pen draws in
   it. **Done** shows the white "Pass the tablet to B. Draw the body." sheet; after **Ready** only a
   strip about 5% of the page height at the **first** fold (between head and body) shows any head
   ink — nothing above or below it, and no ghosting of the hidden part.
7. **Ink outside the zone is refused.** While drawing the body, draw a stroke in the middle of the
   head zone: the app says "Stay inside your part of the page" and the ink is gone. A stroke in the
   strip (the overlap at the fold) that stays in the zone is kept.
8. **Legs see the second fold.** After the body, the sheet passes to A for the legs: only the strip
   at the second fold (2/3) is visible, and the legs zone is outlined and labelled **legs**.
9. **Reveal is clean.** After the legs the whole monster is shown at once, no grey ghosts of the
   fold strips or the hidden zones; the pen does not draw while the name dialog is open.
10. **Handover survives a restart.** Put the tablet to sleep or close the app while a
    "Pass the tablet to …" sheet is up; reopening the game shows the same sheet, not the board.

## Paper Soccer and the gallery

11. **The board is reachable.** *Paper Soccer* — every outer point, including the four corners, is
    inside the page with a margin and can be drawn to without fighting the bezel; the squares are
    square; the ball ring and the legal-move ticks show; **Ticks on / off** hides the ticks and the
    board redraws correctly.
12. **Gallery and PNG.** *Squiggle* — finish two pictures; both are shown side by side, and both
    are in **Gallery**. Open one, tap **Share PNG**: the share sheet opens with the picture, and the
    PNG appears in `Pictures/Inkduo` and looks like the page (heavy squiggle, light additions).

## Lifecycle

13. **Survives what it should.** Press Home and return; lock and unlock; the game is where it was,
    the ink is redrawn, the pen still draws.
14. **Restart.** Force-close the app and reopen the game: the board, the score line and every
    committed stroke are back (and a pending handover sheet is up, see 10).
15. **Rotation.** The games are portrait only (locked in the manifest); rotating the tablet keeps
    the screen upright and the pen still draws over the whole board.

## New game and the two Dots boards

16. **New game appears at the end.** While a game runs there is no **New game** button, only
    **Undo**. Finish a game of *Tic Tac Toe* (the result shows after about a second) and **New
    game** appears: tap it, a dialog asks; Cancel (or Back) keeps the result, OK starts a fresh
    game with the other player starting, and the pen draws again afterwards.
17. **Dots and Boxes keeps two saves.** Start the 6 x 6 *Dots and Boxes*, close a box, go Back and
    open the quick 4 x 4 game from the menu: it is its own fresh board, not the 6 x 6 save. Play a
    line there, force-close the app, reopen both modes: the 6 x 6 has its box and the 4 x 4 has its
    line.

## Snappiness

18. **Tic Tac Toe marks.** Draw the first leg of an X in a free cell and keep the pen moving: the
    pen does not switch off between strokes and the mark redraws once the pen rests (about half a
    second). The line then says B to play. Draw the second leg inside that same cell: it stays as
    the same mark and B is still to play. Now let B draw in a free cell: a stroke in the old cell
    is refused. Win the game: the pen stays on for about a second; drawing the last leg of the
    winning mark in that second is accepted and the wait starts again; then the result appears
    with a clean full refresh.
19. **Undo in all three games.** *Dots and Boxes* — draw a line that closes a box: the box gets
    its pattern and the same player plays again; tap **Undo**: the box and its pattern are gone and
    the turn is back. *Paper Soccer* — draw a move that bounces: tap **Undo**: the ball is back at
    the start point, the line is gone, the turn is back. *Paper Soccer* goal: **Undo** brings the
    ball back. After every undo the pen draws again.
20. **Refresh budget.** Play ten or so moves: each move appears quickly with a partial update of
    only the changed area (the mark or line, a box, the ball, the status line) and no full-screen
    flash or blink. A clean full refresh happens at game start, when a game ends, and roughly every
    15 moves; after a game ends there must be no grey ghosts of old ink or boxes.
21. **Pen timing on screen (test build).** A small line under the buttons shows how long the pen
    was off for the last frame: `pen lift → ready: N ms` (the resting wait before a redraw is not
    counted). Draw ten moves and read it after each: every value should be under 300 ms; note the
    typical and worst number. (With adb attached the same value is logged at tag `inkduo`, with the
    refresh mode: `partial` or `GC`.)
22. **Still controls.** Buttons show no ripple and no shadow, and opening a game or a rule card
    happens without a visible transition or flash.

## Questions to answer

- Does the pen-up redraw feel instant, or is the refresh flash annoying? What does the log say
  (`pen lift to ready`)?
- Do any of the fold-strip checks leave a visible ghost of hidden ink?
- Do palm touches ever register as ink?
- Is any outer dot or point (Dots and Boxes, Paper Soccer) still awkward to reach?

## On the pen-test build (main before the games)

The same checks run on the single M0 screen: 1–3 on the canvas, 3 also on **Clear** / **Refresh**,
6–9 with **Hide** (strip + pen paused) and **Reveal**, 13–15 as written. The pen-test build also
prints the pen source in the status line: it must say `BOOX pen`, not `Android fallback`.
