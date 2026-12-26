# inkduo v0.2.0 — tablet checklist

After installing the v0.2.0 Test build on the Note Air6 C (Inkduo Test, installs next to v0.1.0).

## Look (design zip applied everywhere)
1. **Menu.** Two large tabs, Duel and Together. Each shows six cards in three rows of two (five games plus
   the Gallery card) with no scrolling. The active tab is black. The Gallery card is tagged "Your drawings".
   "Keep playing" appears only when a game is saved, and says whose turn it is ("Dots and Boxes, Fox to move").
2. **Cards and type sizes.** Compare the screen with `docs/design/targets/menu.png`: margin, card radius,
   gaps, the 72 sp wordmark, the 92 tokens, the 84 header buttons (back "←" and "?") and the 132-high player
   cards are the design's own units (1 unit ≈ 1 dp on this tablet). Text is not smaller than 21 sp.
3. **Font.** All text is Outfit (500/600/700).
4. **Watercolour.** Colour appears on claimed boxes, the winning Tic Tac Toe line, a won Ultimate board,
   the Sim losing triangle, the Paper Soccer pitch, the handover page, the win result and every reveal.
   In black and white (Developer options → simulate colour space: monochrome) every screen still reads:
   Fox is solid/hatched, Owl is dashed/dotted, marks are X/O.
5. **Still controls.** No ripples, shadows or transitions on buttons, tabs or cards.

## Guidance
6. **Turn cards.** The active player's card is always black and says what to do ("Your turn: draw an X").
7. **Tic Tac Toe symbols.** Fox's card shows X, Owl's card shows O, whoever starts. Any mark in a cell
   still counts.
8. **One instruction per turn.** Tic Tac Toe "draw an X / draw an O"; Dots and Boxes "Join two neighbouring
   dots"; Paper Soccer "Draw from the ball"; Ultimate "Play in the framed board" / "Choose any board";
   Sim "Join two dots"; the Together games say what to draw in the handover and prompt line.
9. **First open.** The first time a game is opened its rule card shows, then a small dotted example move
   sits on the board until the first valid move (it disappears with that move, with no ghost left).
   The "?" button brings the rules back. A second game (or New game) shows no example.
10. **Effect callouts.** Closing a box says "Box! Go again" (two boxes: "Two boxes! Go again"); a bounce in
    Paper Soccer says "Bounce! Go again"; the turn stays with the same player.
11. **Stable board.** The status line keeps its height: showing a refusal ("That cell is taken"), a callout
    or a result never resizes the board, moves the ink or reopens the pen.

## New games
12. **Ultimate Tic Tac Toe (Duel).** Your cell decides which board the opponent plays in next — that board
    is framed thick. A finished next board gives a free choice ("Choose any board"). Three won boards in a
    row win; a won board is washed and patterned. Undo takes back the last move.
13. **Sim (Duel).** Six dots in a circle; join two unjoined dots per move. Completing a triangle with your
    own lines loses at once: the triangle is washed, patterned and outlined, the result says who lost.
14. **Two Halves (Together).** Both get the same prompt. Fox draws the left half; Owl then draws the right
    half and sees only an 18 dp strip of Fox's half at the seam. A stroke across the seam is refused
    ("Draw in your half"). Done → handover → reveal of the complete picture; saved to the gallery.
15. **Blind Portrait (Together).** Fox draws Owl, Owl draws Fox; the ink stays hidden (each stroke wipes
    the page) and is redrawn hidden. Reveal shows both portraits side by side, saved to the gallery.
16. **One Line Each (Together).** Same prompt; twelve alternate single-line turns behind handover pages;
    then a name dialog, the reveal, and the picture in the gallery.
17. **Prompts.** The three Together games ask one of ~60 stored prompts; no network.
18. **Gallery.** Finished pictures from Squiggle, Folded Monster, Two Halves, Blind Portrait and One Line
    Each appear with title and time; tap to view and Share PNG.

## Speed (must not be slower than v0.1.0)
19. **Pen timing on screen (test build).** Draw ten moves in a Duel game: the small line under the buttons
    shows the time the pen was off (`pen lift → ready: N ms`). v0.1.0 measured 31–100 ms; every value
    should stay in that range.
20. **No new ghosting.** Partial refreshes still cover stroke + changed cells/boxes/ball and the status and
    player cards (turn changes show on the panel with the frame).
