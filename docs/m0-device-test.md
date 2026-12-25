# M0 device test (Boox Note Air6 C)

Install the M0 APK, open **Inkduo**, and answer each check pass or fail in the PR comment.
A fail names what was seen (timing, doubled ink, ghosts, missed samples).

1. **Live ink is as fast as Boox Notes.** Draw fast circles and slow diagonals. Ink should keep
   up with the stylus, no visible lag or dropped tails.
2. **Status line says `BOOX pen`.** If it says `Android fallback`, the tablet was not detected.
3. **Done keeps the ink.** Draw two or three strokes. After each pen-up the app redraws its own
   copy; tap **Done** and check: the strokes stay, are not doubled, and a new stroke still draws.
   Strokes redrawn should appear within about half a second.
4. **Stroke fidelity.** Each stroke looks like what was drawn (shape, joins, no gaps, no offset).
5. **Finger and palm do nothing.** Rest the hand on the screen while drawing; a finger tap on the
   canvas must not draw. Buttons must still respond to a finger tap.
6. **Masking hides without ghosts.** Draw a few strokes across the middle. Tap **Hide**: the whole
   canvas should turn white except a strip about 5% of the height at the fold, after one full
   refresh. The status line adds `masked, pen paused` — the pen must not draw anything while
   masked (try it across the whole canvas). Look for any remnant of the hidden ink — especially
   near the strip edges and next to where lines cross the strip.
7. **Reveal is clean.** Tap **Reveal**: the picture returns exactly as drawn, no grey ghosts of the
   mask edges, and the pen draws again.
8. **Refresh works.** After several cycles, tap **Refresh**: the screen goes clean.
9. **Survives what it should.** Press Home and return; lock and unlock; the app must reopen with
   the pen still working and the ink redrawn.
10. **Rotation.** Rotate the tablet with a few strokes on screen: the ink stays and the pen still
    draws over the whole canvas (the pen area is re-registered for the new size).

## Questions to answer in the PR comment

- Does the **Done** cycle feel instant or does the flash/refresh feel annoying?
- Does **Hide** leave a visible ghost of the hidden ink anywhere?
- Do palm touches ever register as ink?
