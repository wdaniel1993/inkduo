# Bridge 8 (index 7) tuning notes — 2026-12-29, unreleased candidates

Spec: "8 long bus, little ink" → vehicle BUS 160/46, bonus ELEPHANT 200/16 (only heavier
vehicle). Tuning harness: ~/.hermes/cache/scratch/inkduo-tune (build.sh + tune.sh).

## Dead ends (do not repeat)

1. **6 cells (G=300) with a bus** — seeded search finds ~0-4 solutions even at ink 1400-2000
   (6d2a2 1400/300: 1 solution; 2000/200: 4). Seeded all-star 0. Too hard.
2. **5 cells (G=250)** — elephant at picture 3 sits mid-deck (axles at 117/133, 17 from the
   nodes of beam 100-150) so it breaks every bus-winning seeded design. Ink 900-1500:
   sol 8-37, bonusFails 100%, seeded allStar 0; greedy `TUNE_SEARCH` stalls at utilisation
   ~1.0 (worst>1.0) after 30 steps / 33 pieces. Not shown impossible, but no all-star found
   in 20-40 restarts per config.
3. **4 cells with a below row (depth 1 or 2, above 1 or 2)** — a 7-piece **wood-only**
   all-star exists (cost 553.2, `W(0,0)-(100,0);W(150,0)-(200,0);W(150,0)-(200,50);
   W(0,50)-(100,0);W(0,50)-(50,0);W(0,0)-(50,0);W(100,0)-(200,0)`) and is found by the
   exhaustive wood-only walk (≤7 pieces, cap = ink - target when ink 750 / target 100) →
   violates "no wood-only design gets all three stars". Cheapest rope all-star found on
   that geometry is 632.8 (11 pieces), cheaper wood all-star 553.2: no threshold window.
4. **4 cells, depth 0, above 1, ink 740, target 80** (the near-miss that is currently
   reverted) — looked perfect on the numbers: sol 270/7293 (3.7%), inkStar 27,
   bonusFails 181/270 (67%), seeded allStar 1 (632.8, ink left 107.2), wood-only seeded
   28 holds / 0 ink star, exhaustive wood-only ≤7 cap 660: 44,079 designs, 0 wins.
   Pinned all-star = 11 pieces, 632.8 (cost, leaves 107.2), 2 ropes, no slack in last main
   picture, fails without ropes, main+bus+elephant pass; pinned smallest = 7 pieces,
   554.7 (leaves 185.3), every piece essential, main passes (max 0.956), **bonus fails**
   (1.049). BUT the geometry (road + sky row -50, anchors (0,0),(200,0)) is a **subset of
   bridge 3's snap targets** (4 cells, above 2, boat below) and bridge 3 has the same
   materials and ink 650 ≥ 632.8 → 23 cross-bridge replays: bridge-3 seeded winners win
   bridge 8 and bridge 8's pinned designs win bridge 3. `BridgeProofTest.noWinningDesignWins
   AnotherBridge` fails: "seed-search winning design of bridge 3 also wins bridge 8".
   Any 4-cell bridge whose dots are a subset of bridge 3 (above) or bridge 4 (below) will
   hit this; bridge 4 also lacks cliff anchors but its ink 650 still fits a 632.8 design.

## Constraints learned for the next attempt

- A 4-cell bridge 8 must **not** be a target-set subset of bridge 3 (row -50/-100 + road)
  or bridge 4 (row +50/+100 + road). The only 4-cell point sets not contained in 3 or 4
  would need a block cutting dots, or a different row mix — and bridge 3/4's seeded winners
  still replay on any subset.
- Bridge 7 (6 cells) is conflict-free because no other bridge is 6 cells wide. A 5-cell
  bridge 8 will overlap bridge 1 (rows 0/50/100, wood only → rope designs cannot replay
  there) and bridges 5/6 (bridge 6 has sky -50 + road + row 50/100 only at x 50/200).
  For a 5-cell bridge 8 (e.g. depth 1 + above 1): bridge 1 winners (wood, foot 24) must
  fail on it, and bridge 8's pinned designs must fail on bridge 6 (cart 78) — they will
  not if their points fit bridge 6, so the pinned designs should use row +50 at x 100/150
  which bridge 6 blocks (Block 75..175 below).
- `TUNE_CROSS=1` on a candidate prints the cross-bridge conflicts (seeded winners both
  ways) before wiring anything in.
- The elephant's axle spacing 16 lands mid-beam on odd gaps (G=250) and near nodes on
  G=200/300 — the gap width decides whether the elephant is feasible at all.


## Elephant finding (summary)

**The elephant only fits a gap of four cells.** Its axle spacing is 16 dp: on a 5-cell gap
(250 dp) picture 3 puts the axles mid-deck, 17 from the beam nodes of the 100–150 beam, so the
elephant breaks every bus-winning seeded design; 6-cell gaps also had no viable elephant all-star.
The gap width decides whether the elephant is feasible at all.

## Unfinished state saved on this branch

- `BridgeLevels` level index 7 candidate: 4 cells, depth 2 (boat), above 1 with a right-end rock
  overhang; BUS 160/46 crosses, ELEPHANT 200/16 bonus; tentative ink 760 / ink target 80.
- `BridgeSolutions` has a provisional pinned all-star and smallest design for bridge 8; the proof,
  star and level tests are updated for 8 levels with provisional numbers.
- Not tuned, not reviewed, not accepted. Next attempt must not reuse a target set that is a subset
  of bridge 3/4, and must keep no wood-only all-three-star design (see dead ends above).
