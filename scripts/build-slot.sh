#!/usr/bin/env bash
# Run a heavy build when it is this build's turn on the machine.
#
# Usage: scripts/build-slot.sh xcode|gradle [--limit <minutes>] -- <command...>
#
# Agents in different worktrees share one Mac, and overlapping builds take about
# twice as long each. One build per toolchain runs at a time; set
# OPENCODE_BUILD_SLOTS to allow more. A build past the limit (default 30
# minutes, four times that at background priority) is stopped, exits 124 and frees the slot. A nested call for the same
# toolchain runs at once instead of waiting for itself.
set -euo pipefail

usage() {
  echo "usage: scripts/build-slot.sh xcode|gradle [--limit <minutes>] -- <command...>" >&2
  exit 2
}

kind="${1:-}"
[[ "${kind}" == "xcode" || "${kind}" == "gradle" ]] || usage
shift
limit=30
if [[ "${1:-}" == "--limit" ]]; then
  limit="${2:-}"
  [[ "${limit}" =~ ^[0-9]+$ ]] || usage
  shift 2
fi
if [[ "${1:-}" == "--" ]]; then shift; fi
[[ $# -gt 0 ]] || usage

log() { echo "build-slot: $*" >&2; }
# shellcheck source=scripts/lib/machine-lock.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib/machine-lock.sh"

held=",${OPENCODE_BUILD_SLOTS_HELD:-},"
if [[ "${held}" == *",${kind},"* ]]; then
  exec "$@"
fi

trap stop_limited EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
slots="$(slots_up_to "${OPENCODE_BUILD_SLOTS:-1}")"
# shellcheck disable=SC2086 # One word per slot.
take_lock "build-${kind}" ${slots}
export OPENCODE_BUILD_SLOTS_HELD="${OPENCODE_BUILD_SLOTS_HELD:-},${kind}"
run_limited "$(limit_seconds "${limit}")" "$@"
