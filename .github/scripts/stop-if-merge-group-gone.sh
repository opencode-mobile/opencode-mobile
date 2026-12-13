#!/usr/bin/env bash
# Stop a merge-queue job whose merge group has left the queue.
#
# When a pull request drops out of the merge queue (a check failed, it was
# removed, or a group ahead of it failed), GitHub deletes the group's
# gh-readonly-queue branch but lets jobs already queued for it run. On the one
# macOS runner those jobs then hold the machine for ~10 minutes each for a
# result nobody reads. Run this as the first step and again before long steps:
# outside merge_group events, or while the branch exists, it does nothing.
#
# Exits 1 when the branch is gone, so the job ends early. The group is already
# out of the queue, so the failure blocks nothing.
set -uo pipefail

if [[ "${GITHUB_EVENT_NAME:-}" != "merge_group" ]]; then
  exit 0
fi

ref="${GITHUB_REF:?GITHUB_REF is not set}"
url="${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:?GITHUB_REPOSITORY is not set}.git"

output="$(git ls-remote --exit-code "${url}" "${ref}" 2>&1)"
status=$?
# 0: the branch exists. 2: it does not. Anything else is a network or auth
# problem; keep going rather than fail a live group.
if [[ "${status}" -eq 2 ]]; then
  echo "::notice title=Merge group left the queue::${ref} no longer exists; stopping this job."
  exit 1
fi
if [[ "${status}" -ne 0 ]]; then
  echo "::warning title=Could not check the merge group::git ls-remote exited ${status}: ${output}"
fi
exit 0
