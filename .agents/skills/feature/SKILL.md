---
name: feature
description: "Feature: use to resolve anchors, start ticket-backed work, handle requested docs, audit merge readiness, or publish."
---

# Feature

A feature is its GitHub issue, git branch, and pull request. Keep those three
pointing at each other. Do only what the user asked: resolving anchors never
changes state, and committing, pushing, or opening a pull request happens only
on an explicit request.

Issue mutations go through `github-issue-tracking`; implementation through
`synced-native-feature` and `design-system-component`. After another skill
mutates state, read the result back and verify the link.

## Resolve the issue and branch

Start from the strongest anchor the user gave: `#<number>`, legacy
`OPE-<number>`, the current branch, a pull request, or a feature name.

- A branch yields a key from the first `ope[-_/]<number>` match, else the first
  number in `feature/<number>-` or `fix/<number>-`. Fall back to `#<number>` or
  titles in recent commits.
- `OPE-<number>` is a title prefix on imported issues; resolve it with
  `gh issue list --state all --search "OPE-<number> in:title"`. `OPE-5` and
  `#5` are different tickets, and `gh issue view` on a pull request number is
  not the ticket.
- If evidence yields several candidates or none, ask before any ticket-linked
  mutation.

When starting work, prefer an existing local or remote issue branch. Otherwise
create one with `scripts/wt.sh new <issue>`, named per `AGENTS.md` **Issues,
Branches, Documentation**. Leave unrelated worktree changes untouched.

## Docs

Only when the user asked for documentation: change the requested document and
nothing else. Feature state stays on the issue, behavior in code and tests.

## Merge readiness

Check what applies and report pass, fail, or not applicable for each:

- branch name contains the issue key
- diff contains only the intended scope
- issue plan, status, and remaining work match the branch (when ticket state
  is in scope)
- relevant automated checks have a recorded pass, fail, or explicit skip
- the pull-request summary states scope, checks, and remaining risks
- a pull request that finishes the issue says `Fixes #<number>`, and
  `gh pr view <pr> --json closingIssuesReferences` lists the issue; otherwise
  the open work is named under Risks / Follow-ups
- new user actions, gates, and failures log per the `diagnostic-logging`
  review checklist, on both platforms
- evidence posted or explicitly not needed: user-visible or live-server
  changes have an evidence comment on the pull request per **Evidence**
  below, or Checks says "No UI change" or why none applies

Repair issue state only when asked; otherwise report the mismatch.

## Publish

1. Review branch, status, and diff. Stage only the feature's files.
2. Commit with the issue number and concise scope, e.g.
   `#367 Add theme token previews`.
3. Push the current branch.
4. Open a draft pull request unless a ready one was requested. Body:

```markdown
## Summary
- ...

## Checks
- ...

## Evidence
<!-- Per the Evidence section of this skill: "Screenshots in the evidence
     comment", or one line saying why none applies. -->

## Issue
Fixes #<number>
<!-- "Fixes #<number>" when this pull request finishes the issue; a bare
     #<number> while work on it stays open. See below. -->

## Risks / Follow-ups
- ...
```

5. Post the evidence comment when the change needs one (see **Evidence**).
   With nothing visible, skip it and keep "No UI change" under Checks.

Name the issue as `#<number>`. Write `Fixes #<number>` whenever the pull
request completes the issue's work, so merging closes it. Decide from the work
actually done, not from the Remaining checkboxes: tick them as you go, but a
box can be missed, so neither a stale unticked box nor a ticked one settles it.
Use a bare `#<number>` when real work on the issue is still open, and say so
under Risks / Follow-ups. Re-decide whenever you push more work or mark the
pull request ready: a pull request opened with a bare `#<number>` for an early
stage switches to `Fixes #<number>` (`gh pr edit <pr> --body-file`) once it
finishes the issue. A bare number in a list, under a heading, or in the title
does not close anything. Add an issue comment only when asked, via
`github-issue-tracking`. Report the commit, remote branch, pull-request URL,
and evidence comment URL.

## Evidence

Show a change working when the diff and tests alone do not let a reviewer
judge it. Skip evidence for refactors, test-only, CI, and tooling changes, and
say so under Checks.

Match the evidence to the change:

- How a screen or component looks: `scripts/evidence.sh <screen>...` (see
  `publish-ui-snapshots`). It writes one combined image per screen and the
  comment, so steps 1 to 3 below are done.
- Behavior, flows, or anything that touches the server API or live events: the
  real app against a real server through `scenario-harness`, shown as
  screenshots, a short GIF, or a request/event trace.

Cover both platforms. Name what was not checked under Risks / Follow-ups.
Capture only harness or mock data.

1. Save each verification screenshot as `ios-NN-<step>.png` /
   `android-NN-<step>.png` in the session scratchpad's `evidence/` as you go.
   When publishing, reuse those and capture only the steps that are missing.
2. Resize each PNG to at most 1000 px with `sips -Z 1000`.
3. Write `<scratchpad>/evidence/comment.md`: one line naming the platforms,
   protocol, and data source (harness or mocks), then a Markdown table that
   references the files as `![alt](./ios-NN-<step>.png)`. Keep captions short;
   an empty platform cell is a gap to name under Risks / Follow-ups.
4. Attach with `gh` 2.102 or newer. The `gh` first on `PATH` can be older;
   call `$(brew --prefix)/bin/gh` and check that `gh pr comment --help` lists
   `--attach`. Pass every file with its own `--attach`; a reference in the
   body alone posts the literal `./` path as a broken image:

   ```bash
   cd <scratchpad>/evidence
   "$(brew --prefix)/bin/gh" pr comment <pr> --body-file comment.md \
     --attach ./ios-01-<step>.png --attach ./android-01-<step>.png
   ```

   Use `gh issue comment` when there is no pull request yet.
5. `gh` uploads each file and rewrites its reference to a GitHub
   `user-attachments` URL. Check that the posted comment shows those URLs; fix
   a broken one with `gh pr comment <pr> --edit-last --body-file comment.md
   --attach …`.

Never push an `evidence/` branch, commit evidence to a feature branch, or link
images from a branch. If the upload fails, say so in the pull request instead.
