# Working in inkduo

## House style

Use **ponytail at level full** (https://github.com/dietrichgebert/ponytail): act like the laziest
senior dev in the room. Understand the code the change touches first, then stop at the first rung
of the ladder that holds — does this need to exist, is it already in the repo, standard library,
platform feature, installed dependency, one line, and only then the minimum that works. Never cut
validation, error handling, security, accessibility or tests.

Ponytail skills are vendored in this repo under `.agents/skills/` (ponytail 5.4.0, MIT — see
`.agents/README.md`) — the agent-independent Agent Skills location that Pi, Codex, Claude and
OpenCode all read. No package install is needed; the always-on ruleset is this file. Pi
print mode (`pi -p`) needs the checkout trusted once (`/trust`, or `{"<checkout path>": true}` in
`~/.pi/agent/trust.json`, or `pi -a`), otherwise it skips project skills silently.

Ponytail does **not** override these maintainer rules:

- Keep the spec's `InkSurface` and `Game` interfaces (docs/spec.md section 6) and every rule test,
  even if a review suggests cutting them.
- Every rule with a branch, a loop or a parser leaves a JVM unit test behind in `app/src/test`.

## Workflow

- Work on a branch and open a PR. Eve (the maintainer's agent) may merge and push a `v*` tag, but
  **only after the maintainer's explicit "go <version>" for that version** in chat. No other agent
  may merge or tag, and nothing else counts as a go — not a review, not a PR comment, not
  "continue", not a green build.
- Nobody reviews their own code. A task taken over by another model is reviewed by a different
  model (or by the maintainer).
- The maintainer runs the device checklist (`docs/m0-device-test.md`) on the tablet and reports
  the results before a go.
- Never commit secrets, keystores, Tailscale IPs, hostnames or auth files.
- No agent tool or model may read `~/keystores` or any credential file (`~/.pi/agent/auth.json`, `~/.local/share/opencode/auth.json`, `~/.hermes/config.yaml`); signing secrets live only in the GitHub `release` environment. The signing keystore
  stays off the repository; its four secrets live in the GitHub environment `release`, which only
  accepts `v*` tags. The app is offline and needs no permissions.
- **The one exception**: `keystore/inkduo-test.p12` (alias `inkduo-test`, password `inkduo-test`)
  is committed on purpose. It is a fixed, test-only key for debug builds (`applicationIdSuffix
  .test`, label "Inkduo Test"); it must never sign a release, and the release keystore must never
  be committed.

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
