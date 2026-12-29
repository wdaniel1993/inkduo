# inkduo design guide

Black ink first, watercolour as the reward. The files in `targets/` show the target look: the PNG
files are the reference, the HTML files hold exact sizes, paths and colours drawn at 930 x 1240
units for a 3:4 portrait screen. `screens/` holds screenshots of what the app actually draws.

**No watercolour under an area where players still draw.** A playable pitch, board or canvas
stays white paper (black ink, dots and lines only). Colour is fine for finished cells, the menu,
rule cards, result and reveal pages, and the goal boxes outside the pitch.

## Principles

1. **Ink carries the meaning.** Every screen must work in pure black and white.
2. **Colour is a reward.** While playing, ink stays black. Colour appears when a box is claimed, a
   game is won or a picture is revealed.
3. **One solid black element per area.** It marks what matters now: whose turn it is, or the main
   button.
4. **Still images only.** No animation, shadows, gradients in controls, or grey text — the bridge
   test drive is the one allowed animation, and the small build stamp at the bottom of the menu
   in test builds (never in a real release) is the one grey text.

## Players

- Player A is **Fox**: orange (`#F07A2E`), solid lines, hatching. In Tic Tac Toe and Ultimate Tic
  Tac Toe Fox is always X.
- Player B is **Owl**: blue (`#2F8FC9`), dashed lines, dots. In Tic Tac Toe Owl is always O.
- Use the names and faces everywhere instead of A and B. Never rely on colour alone.

## Tokens

| Token | Value | In the app (`Design.kt`) |
|---|---|---|
| Ink | `#111111` | `Design.INK` |
| Paper | `#FFFFFF` | `Design.PAPER` |
| Fox | `#F07A2E` | `Design.FOX`, wash `wash_fox_1..3` |
| Owl | `#2F8FC9` | `Design.OWL`, wash `wash_owl_1..3` |
| Sun (neutral wash) | `#F4B63F` | `Design.SUN`, wash `wash_sun_1..3` |
| Leaf (co-op, pitch) | `#4FA66A` | `Design.LEAF`, wash `wash_leaf_1..3` |
| Border | 3 units, solid; dashed for Gallery | `Design.BORDER_DP` (2 dp), dashed `Design.rounded(..., dashed = true)` |
| Card radius | 32 units | `Design.RADIUS_DP` (16 dp) |
| Screen margin | 48 units | `Design.MARGIN_DP` (20 dp), plus the system bar insets (`ScreenInsets.kt`) |
| Gap between cards | 24 units | `Design.GAP_DP` (12 dp) |
| Smallest text | 21 units | 11.5 sp |
| Font | Outfit 500, 600, 700 | `res/font/outfit_500/600/700.ttf`, licence `licences/Outfit-OFL.txt` |

Sizes are the design's units divided by two into dp: the tablet is about 715 dp wide and the
design is 930 units wide, so the layout lands at the same proportions.

## Watercolour

- The washes (`wash_*_1..3.png`) and the two player tokens (`token_fox.png`, `token_owl.png`) are
  **pre-rendered PNGs** in `res/drawable-nodpi`, made once from the design's SVG filters and the
  `#fox` / `#owl` symbols. The SVG filters never run on the device. Three variants per colour are
  used by index so neighbouring boxes do not look copied.
- Black outlines sit on top of the wash. Thin lines and text stay black.
- Washes are drawn from cached bitmaps (`Design.Art`); nothing is rendered at draw time.

## Screens

- **Menu:** no scrolling. Two large tabs, **Duel** and **Together**, each with its five games plus
  the Gallery card (six cards in three rows of two). "Keep playing" shows only when a game is
  saved.
- **Duels:** back, title and help at the top, two player cards, the board, then Undo. The active
  player's card is black and says what to do ("Your turn: draw an X").
- **Together games:** a handover page, then the drawing page, then a reveal with a wash.
- **Handover:** a full-page picture of the next player on a wash, one line saying what to draw,
  one large black button ("I'm ready").
- **Win:** the result line in bold, a wash behind the winning line or boxes, Play again / New game.
- **Reveal:** the drawing in a frame with its name and a sun wash behind the title.
- **Rule cards:** same card style, one picture, at most three sentences; they open by themselves
  the first time a game is opened and the "?" button brings them back.

## Guidance

- The active player's card is black and says what to do, one short instruction per turn.
- A dotted example move is drawn on the board until the first valid move.
- A refusal shows its reason in the status line; a special effect says so ("Box! Go again",
  "Bounce! Go again").

## Speed

- Look must not cost speed. The pen-lift target from the snappiness work still applies.
- When a box is claimed, refresh only that box and the score card.
- Washes are cached bitmaps; the board and cards redraw in the same partial refreshes as before.
