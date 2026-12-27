# inkduo backlog

Open work and the games from [docs/spec.md](spec.md) that are not built yet.
Items planned for **v0.3.0** are marked **[v0.3.0]**.

## Planned for v0.3.0

- **[v0.3.0] Settings page** — opened from the main menu: names for the two players (Fox and Owl
  stay the default), show all rules again, version number, licences. The names appear everywhere
  and long names must not break the layout.
- **[v0.3.0] Duel running score** — a running score per duel game ("Fox 3 : 2 Owl") that survives
  closing the app. Undo after a win takes the point back; reset from the header menu with
  confirmation.
- **[v0.3.0] Bridge Builders** — first playable version. Rules are written into the spec first:
  take turns adding strokes from a shared ink budget to get a figure across a gap, shown as three
  to five still frames, never an animation. Undo, Redo, Eraser, saving, Restart and the rule card
  work like the other drawing games.
- **[v0.3.0] Test nits** — golden or pixel assertions over the dialog styling; screenshots for the
  restart-confirm dialog and the naming dialogs.

## Games from the spec not built yet

The spec lists fifteen games; ten are built (Tic Tac Toe, Ultimate Tic Tac Toe, Dots and Boxes,
Paper Soccer, Sim, Squiggle, Folded Monster, Two Halves, Blind Portrait, One Line Each).
Remaining:

| Game | Type | Effort | Spec priority | Notes |
|---|---|---|---|---|
| Bridge Builders | Co-op | L | P1 | **[v0.3.0]** — ink budget, simple physics; see above |
| Picture Telephone | Silly | M | P2 | draw, describe, redraw; best with a day between turns; needs saved games |
| Growing Map | Co-op | M | P2 | each turn adds one place and one rumour; no winner, the map is kept |
| Racetrack | Duel | L | P2 | draw a track, then race; each move changes the last move by one square per axis |
| Sprouts | Duel | L | P2 | join dots with curves, one new dot per curve, no crossings, max three lines per dot |

## Later

- Anything the maintainer reports from playing on the tablet.
- Ideas parked in the spec's open questions (for example export to a folder, or renaming beyond
  the app).
