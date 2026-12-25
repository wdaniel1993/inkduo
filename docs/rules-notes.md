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
  that distance of one of its eight neighbouring points. "Moving along the border" means an edge
  between two border points.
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

## Dots and Boxes

- 6 × 6 dots gives 25 boxes and 4 × 4 dots gives 9 boxes; both are odd, so there is no tie.
- A line that closes one or two boxes claims them for the player and keeps the turn.
- A claimed box is shown with a pattern — diagonal hatch for A, a dot pattern for B.

## Drawing games

- **Squiggle** — A's opening squiggle must be at least 12% of the board's shorter side long,
  otherwise it is refused with "Go a bit wilder". It is one continuous stroke; the first pen lift
  ends A's turn. The squiggle stays in a heavier line than the partner's additions.
- **Folded Monster** — the visible strip is the centred band of about 5% of the page height
  (`MaskGeometry`). The mask hides everything except that strip while handing over and while the
  next part is drawn; the part being drawn stays visible. Round two starts with B.

## Turns and handovers (UI)

- Tic Tac Toe, Dots and Boxes and Paper Soccer alternate turns on one screen with both players
  seated together; no handover screen.
- Squiggle and Folded Monster show a full-page "Pass the tablet to …" screen (a white sheet, pen
  paused) between turns, and the handover is part of the saved state (`HANDOVER` phase), so a
  restart at that moment shows the sheet again instead of skipping to the next player.
- The player to move is always written in the status line; A's ink is solid, B's is dashed.

## Storage

- Sessions are versioned JSON in app storage (`files/inkduo/session-<game>.json`) — the logical
  state plus the committed ink, saved after every committed move and on every refusal.
- The gallery is `gallery.json` in the same place; a corrupt or foreign file is ignored, not a
  crash.
