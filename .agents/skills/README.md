# Agent skills (vendored)

The `ponytail*` skills in this directory are copied verbatim from
[DietrichGebert/ponytail](https://github.com/DietrichGebert/ponytail) (MIT, see
[`ponytail/LICENSE`](ponytail/LICENSE)) at commit `c018488` (v5.4.0).

They live here — the agent-independent Agent Skills location — so that any agent that reads
`.agents/skills/` (Pi, Codex, Claude, OpenCode, …) gets the same working style from a plain clone,
without a package install. The always-on ruleset is this repo's `AGENTS.md`; the skills are the
on-demand extras (`/skill:ponytail`, `-review`, `-audit`, `-debt`, `-gain`, `-help`,
`-task-to-pr`).

Pi note: `.agents/skills` in the working directory is a project-trust resource. Trust the
checkout once (`/trust`, or `{"<checkout path>": true}` in `~/.pi/agent/trust.json`) or pass
`pi -a`, otherwise print mode skips the skills silently.

## Updating

Copy `skills/*/SKILL.md` and `LICENSE` from the new ponytail release into this directory and
refresh the commit hash above.
