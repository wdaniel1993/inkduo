# inkduo backlog

The only list of planned work. The maintainer decides what goes in
and in which order.

## v0.3.0

- [x] Tidy lines in the duels: straight lines, clean X and O.
      On by default, original strokes are kept
- [x] Samsung Galaxy Tab S6: pen button and eraser tip erase
- [x] Finger drawing: on by default only without a pen
- [x] Layout from 750 dp, flexible enough for phones later
- [x] Settings: player names, tidy lines, finger drawing, scribble
      to erase, show rules again, version, licences, problem
      report
- [x] Scribble to erase: off by default, only in Squiggle, Folded
      Monster and Two Halves
- [x] Running score in the duels
- [x] Backup: export and import all pictures
- [x] German translation
- [x] Language setting (System, English, Deutsch)
- [x] README: updates with Obtainium
- [x] Tests for the dialog look, screenshots of the restart and
      naming dialogs
- [x] Phones, from 360 dp. First Tic Tac Toe, Dots and Boxes, Sim
      and Paper Soccer. Try Ultimate and the drawing games

## v0.4.0

- [x] Bridge Builders: build a bridge together with limited ink
- [x] What Is It?: draw a secret prompt, the other guesses, four pictures

## v0.5.0

- [x] Bridge Builders, the real game: two materials (wood and rope), towers, blocked space (boat, overhanging rock), vehicles, stars, repairs, seven bridges (PR #13)
- [x] Play alone: a bot plays Owl in all five duels. Choice before
      the game: "Two players" or "Against Owl"
- [x] Three levels: easy makes real mistakes, medium, hard
- [x] Runs on the device, no network, no AI service. Thinking
      never blocks the pen
- [x] The bot draws its moves as dashed lines, one screen refresh
      per turn
- [x] Separate score for games against the bot

## v0.6.0

- [x] Racetrack
- [x] Sprouts
- [x] Bridge Builders: a passed bonus test also awards the ink star
      if enough ink is left.

## v0.6.1

- [ ] Racetrack pad: when a saved race opens at speed, the arrows
      are too small until the next move. stateShown runs before
      the buttons have a size and uses 88 x 88 dp. Work out the
      scale when drawing or after layout. Test: reopen a race at
      3 right, the arrows must be as large as after a move. Also
      retake the pad screenshots, they show the small arrows.

## v0.7.0

### Step 1

- [ ] Part 1: Small things
- [ ] Part 2: Growing Map (German: Wachsende Karte), Together
- [ ] Part 3: Sink the Fleet (German: Schiffe versenken), Duel

### Step 2

- [ ] Two devices on the local network, as an experiment. One
      hosts, the other finds it and joins. No server. Needs a
      shared page format, network permission and reconnecting
      (not started)

## Later

- [ ] Check the orientation lock on large screens before raising
      targetSdk (Android 16 / targetSdk 36)

## Ideas, not decided

- Endless random bridges
- More bridges, with the elephant. See wip/bridge-8. The elephant only fits a gap of four cells

- Picture Telephone for three or more players

- A full-body Fox for the handover page, to match Owl
- A finished Folded Monster as README picture

## Decisions

- One shared device is the main way to play
- Offline, no account, no tracking. No permissions until the
  two-device experiment
- Drawing games keep the player's own lines, always solid. Duels
  tidy them: Fox solid, Owl dashed
- Lift the pen to play in duels. Done only ends drawing turns
- Nothing may make the pen feel slower
- No merge or release tag without the maintainer's "go"
