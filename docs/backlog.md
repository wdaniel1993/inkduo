# inkduo backlog

The only list of planned work. The maintainer decides what goes in
and in which order.

## v0.3.0 (in progress)

- [ ] Tidy lines in the duels: straight lines, clean X and O.
      On by default, original strokes are kept
- [ ] Samsung Galaxy Tab S6: pen button and eraser tip erase
- [ ] Finger drawing: on by default only without a pen
- [ ] Layout from 750 dp, flexible enough for phones later
- [ ] Settings: player names, tidy lines, finger drawing, scribble
      to erase, show rules again, version, licences, problem
      report
- [ ] Scribble to erase: off by default, only in Squiggle, Folded
      Monster and Two Halves
- [ ] Running score in the duels
- [ ] Backup: export and import all pictures
- [ ] German translation
- [ ] Language setting (System, English, Deutsch)
- [ ] README: updates with Obtainium
- [ ] Tests for the dialog look, screenshots of the restart and
      naming dialogs
- [ ] Phones, from 360 dp. First Tic Tac Toe, Dots and Boxes, Sim
      and Paper Soccer. Try Ultimate and the drawing games

## v0.4.0

- [ ] Bridge Builders: build a bridge together with limited ink
- [ ] Picture Telephone: draw, describe, draw again

## Later

- [ ] Two devices on the local network, as an experiment. One
      hosts, the other finds it and joins. No server. Needs a
      shared page format, network permission and reconnecting
- [ ] Games with secrets for two devices, such as Battleship
- [ ] Growing Map
- [ ] Racetrack
- [ ] Sprouts
- [ ] Check the orientation lock on large screens before raising
      targetSdk (Android 16 / targetSdk 36)

## Ideas, not decided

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
