# v0.6.0 bots checklist

Bridge job 89ede9f7a4a4 always goes first. This worktree/branch only uses the bots lock (`~/.hermes/state/inkduo-bots.lock`) and `~/dev/inkduo-bots`. No pull request, no merge, no tag.

## PART 2 — Daniel, 2026-12-28 (authoritative, top to bottom)
- [x] P1. BUG: BotRunner returns null after 1000 ms and the same turn restarts with the same seed; on a slow device Owl never moves and the game hangs. Every bot must respect a deadline and return its best move so far. The limit covers the whole turn (bounces and extra boxes). Last resort: a quick legal move. Owl must ALWAYS move. Test with a very slow bot and a deadline of 1 ms in all five games.
- [x] P2. Stop the old calculation after leave, restart and undo, not only its answer (cancel/interrupt the worker, not just the generation token).
- [ ] P3. Benchmark again with 300 ms per turn instead of 1000 (the tablets are much slower than the Mac mini).
- [x] P4. Game menu gets "Change opponent" / "Gegner wechseln"; opens the choice page; both games, two players and Owl, stay saved separately.
- [ ] P5. "Play again" starts directly with the same opponent and level, without the choice page.
- [ ] P6. Save the level together with the running game, not only as last choice.
- [ ] P7. contentDescription must be real text for screen readers, not modeTwo. Use tags for tests.

## A. Setup
- [x] A1. Own git worktree ~/dev/inkduo-bots, branch v060/bots from main.
- [x] A2. Own lock: INKDUO_LOCK_FILE ~/.hermes/state/inkduo-bots.lock, INKDUO_REPO ~/dev/inkduo-bots; own /tmp log names.
- [x] A3. Only push the branch; NO pull request yet; tests and lint locally.
- [x] A4. Only one full Gradle run at a time on the Mac mini; wait if the bridge job runs one.
- [x] A5. This list in docs/v060-checklist.md on the branch; tick here; delete before PR.
- [x] A6. Scheduled job every 30 minutes shifted 15 minutes against the bridge job (created 7ebcf7395c99, 19,49 * * * *).
- [x] A7. Night approvals: skip, go on, list in the morning.

## B. The bots (plain Kotlin, no network, no AI service, no library)
- [x] B1. One interface for all: state and level in, one legal move out, using only existing game rules; seeded, so tests repeat.
- [x] B2. Tic Tac Toe: Hard never loses, proven against every possible game.
- [x] B3. Sim: exact search as soon as few enough lines are left, good moves before that.
- [x] B4. Dots and Boxes, both sizes: takes safe boxes, avoids the third side, counts chains and gives two boxes away to keep control; exact at end.
- [x] B5. Paper Soccer: plans the whole turn including bounces, sees traps, goes for the goal.
- [x] B6. Ultimate Tic Tac Toe: search with a time limit.
- [x] B7. Levels: Easy makes real mistakes, never looks random; Medium fair; Hard as well as it can. Tests per game over at least 200 games, sides swapped: Medium beats Easy and Hard beats Medium clearly, at least 65% of decided games (Tic Tac Toe Hard only never loses). Send table.
- [x] B8. At most one second per turn on device, background thread, never blocking the pen; leaving/restarting/undo throws old answer away.

## C. Playing
- [x] C1. Before a new duel, one page: "Two players" or "Against Owl", and for Owl Easy/Medium/Hard; last choice preselected, one tap on Start; running game continues directly. DE: "Zu zweit" / "Gegen Eule", "Leicht", "Mittel", "Schwer".
- [x] C2. Human always Fox, bot always Owl, also if second player has own name in Settings; who starts alternates as today.
- [x] C3. Bot waits about half a second, then draws its whole turn dashed with one refresh; last move stays marked until player draws; "Owl is thinking…" only if longer. (Last-move dot in the cell corner / on the edge midpoint, cleared on the player's next accepted stroke and its area refreshed; thinking label timed by test, no label during the pause, cleared when the answer lands; MarkMoveTest + DuelOwlTest.)
- [x] C4. Undo takes back own move and Owl's answer together.
- [x] C5. Own saved game and own score for games against Owl; two-player games and scores from 0.4.0 untouched.
- [x] C6. English and German, all sizes, rule cards unchanged. (New strings only added EN/DE, rule texts untouched; duel screenshots at 992/750/600/360/376 EN + DE in docs/design/screens*; GermanDuelTest family; full suite 548 tests + lint green; Muse Ember review next.)

Order: B with tests, game by game, then C, screenshots, Muse Ember review. Bridge Builders alone comes later after v0.5.0.
