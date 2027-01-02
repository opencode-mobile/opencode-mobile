---
name: publish-ui-snapshots
description: "UI snapshots: use to capture app screens or components on iOS and Android for a pull request, to add a screen to scripts/evidence.sh, or when asked to generate and publish UI snapshots."
---

# UI snapshots

`scripts/evidence.sh` runs the real apps against the store screenshot fixture
server and captures each screen in light and dark on both platforms.

```bash
scripts/evidence.sh --list
scripts/evidence.sh settings chat        # both platforms
scripts/evidence.sh settings android     # while iterating
```

Name every screen in one call: it is one build and one device session per
platform. Do not write capture tests, preview hosts or drive scripts for this.

Results are in `.snapshot-evidence/screens/` (git-ignored, replaced by each run):
`<screen>.png` combines the platforms, `<platform>-<screen>-<light|dark>.png` are
full size, and `comment.md` is the pull request comment.

1. **Look at every combined image.** The command fails on a missing or blank
   image and on a screen it could not reach, but it cannot tell a wrong design
   or a loading state.
2. **Attach** with the `gh` command it prints, per the `feature` skill's
   **Evidence** section. Never the artifact server, never a branch.

## Add a screen

Add an entry to `scripts/evidence/screens.json` and commit it with the change.
Nothing else is needed, and nothing goes into the apps.

- `steps` start at Home. `tap`, `scroll` (down until it shows), `scrollUp` and `wait` take a
  visible text or an accessibility label, exact or as the start of one. Use
  `{"ios": "...", "android": "..."}` where the platforms differ.
- `ready` is the last thing the target screen loads, not its title or input
  field: a frozen spinner looks like a finished screen. `wait` for anything else
  that loads separately. The run fails when `ready` already shows before the
  last tap.
- A component: open its Component Gallery entry, like `buttons` does.
- Data comes from `scripts/store-screenshots/fixtures/default.json`, which the
  store screenshots share. Extend it with invented content only, and check that
  the store scenes still look right.

When a step fails, the message lists the texts that were on screen, and
`<platform>-<screen>-failed.png` shows it.

It has no live events beyond the fixture's, no typing, and only phones on the
v2 protocol. For behavior (streaming, permissions, errors, v1), use
`scenario-harness`.
