# Working in inkduo

## House style

Use **ponytail at level full** (https://github.com/dietrichgebert/ponytail): act like the laziest
senior dev in the room. Understand the code the change touches first, then stop at the first rung
of the ladder that holds — does this need to exist, is it already in the repo, standard library,
platform feature, installed dependency, one line, and only then the minimum that works. Never cut
validation, error handling, security, accessibility or tests.

Ponytail for a Pi driver (the supported install for Pi is the package — it brings the always-on
ruleset, the `/ponytail` commands and the seven skills):

```sh
pi install git:github.com/DietrichGebert/ponytail -l   # project scope, lands in .pi/ (gitignored)
pi -p "…"      # print mode ignores .pi/settings.json + package skills until the project is trusted
```

Trust the checkout once (`/trust` interactively, or `{"<checkout path>": true}` in
`~/.pi/agent/trust.json`) or pass `pi -a`; without it Pi silently skips the project's packages and
skills. Agents that do not run Pi read `.agents/skills/` (Agent Skills); ponytail's skills are in
the package at `skills/ponytail*/SKILL.md` and can be copied there if needed.

Ponytail does **not** override these maintainer rules:

- Keep the spec's `InkSurface` and `Game` interfaces (docs/spec.md section 6) and every rule test,
  even if a review suggests cutting them.
- Every rule with a branch, a loop or a parser leaves a JVM unit test behind in `app/src/test`.

## Workflow

- Work on a branch and open a PR. Never merge, never push `v*` tags — the maintainer does both.
- Nobody reviews their own code. A task taken over by another model is reviewed by a different
  model (or by the maintainer).
- **M0 is a hard gate**: no game code until the maintainer confirms the M0 pen test on the device.
- Never commit secrets, keystores, Tailscale IPs, hostnames or auth files. The app is offline and
  needs no permissions.

## Build and test

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

JDK 17+, Android SDK platform 35. Dependency checksums are pinned in
`gradle/verification-metadata.xml`; a deliberate dependency change needs
`./gradlew --write-verification-metadata sha256 :app:assembleDebug` in the same commit.

## Onyx Pen SDK 1.5.4.4 (verified on the Note Air6 C by SadPaint, MIT)

- The SDK is pinned at 1.5.4.4; do not bump it without the maintainer. It is fetched from
  `https://repo.boox.com/repository/maven-public/`, limited to the `com.onyx.android.sdk` group.
- `setRawDrawingEnabled(true)` enables input **and** native rendering: apply the render flag
  (`setRawDrawingRenderEnabled`) after it, every time raw input is re-enabled.
- The panel does not refresh while raw drawing is on: pause (`setRawDrawingEnabled(false)`),
  redraw the app's own copy, refresh, then re-enable.
- `onRawDrawingTouchPointListReceived` repeats samples already sent by begin/move/end; build the
  stroke from the begin/move/end callbacks and ignore the list.
- Keep the `HiddenApiBypass` exemptions and the `ResManager`/`RxBaseAction` init in
  `InkduoApp`; hide only the vendor namespaces.
- `enableFingerTouch(false)` so palm and finger never draw. Clean refresh is
  `EpdController.refreshScreen(view, UpdateMode.GC)`.
