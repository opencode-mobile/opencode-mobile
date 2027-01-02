#!/usr/bin/env bash
# Shared by with-device.sh and build-slot.sh: machine-wide locks, CPU priority
# and a time limit. Source it; it needs the caller's log() function.

if ! command -v perl >/dev/null 2>&1; then
  log "perl is needed for machine locks"
  exit 1
fi

# Not in a cache folder: cleaning one would delete a held lock file, and the next
# caller would lock a new file of the same name.
machine_lock_root="${OPENCODE_DEVICE_LOCK_DIR:-${HOME}/.local/state/opencode-mobile/locks}"

# slots_up_to <count>: the slot numbers 1 to <count>.
slots_up_to() {
  if [[ ! "$1" =~ ^[1-9]$ ]]; then
    log "the number of slots must be 1 to 9, not \"$1\""
    return 1
  fi
  local slot
  for ((slot = 1; slot <= $1; slot++)); do echo "${slot}"; done
}

# take_lock <name> <slot...>: wait for one of these slots, first choice first, and
# hold it on file descriptor 9, with its number in lock_slot. The kernel drops the
# lock when this process ends, however it ends, so there are no stale locks to
# clean up. Children must not inherit the descriptor (start them with 9>&-): a
# daemon would keep the lock forever.
# Only a holder killed with SIGKILL can leave its command running without the lock.
lock_slot=""
take_lock() {
  local name="$1" waited=0 slot file
  shift
  mkdir -p "${machine_lock_root}"
  while true; do
    for slot in "$@"; do
      file="${machine_lock_root}/${name}-${slot}.lock"
      exec 9>>"${file}"
      if perl -e 'use Fcntl ":flock"; open(my $f, ">&=", 9) or exit 2; exit(flock($f, LOCK_EX | LOCK_NB) ? 0 : 1)'; then
        echo "pid $$ in $(basename "${PWD}")" > "${file}"
        # shellcheck disable=SC2034 # Read by with-device.sh.
        lock_slot="${slot}"
        return 0
      fi
      exec 9>&-
    done
    if ((waited % 60 == 0)); then
      log "waiting for ${name} (held by $(cat "${machine_lock_root}/${name}"-*.lock 2>/dev/null | paste -s -d ',' -))"
    fi
    sleep "${OPENCODE_LOCK_POLL_SECONDS:-5}"
    waited=$((waited + 5))
  done
}

# Background priority slows a clean iOS build from under 2 minutes to about 12
# on an idle Mac, so it is only used while a CI job runs: Runner.Worker lives as
# long as a job, Runner.Listener as long as the runner is installed. Otherwise
# `nice` yields to other work and costs nothing when there is none.
# OPENCODE_AGENT_PRIORITY=background|nice overrides the detection.
agent_priority="${OPENCODE_AGENT_PRIORITY:-}"
if [[ -z "${agent_priority}" ]]; then
  agent_priority="nice"
  if pgrep -x Runner.Worker >/dev/null 2>&1; then agent_priority="background"; fi
fi

# limit_seconds <minutes>: a healthy build is several times slower at background
# priority, so it gets four times as long before it counts as hung.
limit_seconds() {
  if [[ "${agent_priority}" == "background" ]]; then echo $((10#$1 * 240)); else echo $((10#$1 * 60)); fi
}

with_agent_priority() {
  if [[ "${agent_priority}" == "background" ]] && command -v taskpolicy >/dev/null 2>&1; then
    exec taskpolicy -b "$@"
  fi
  exec nice -n 10 "$@"
}

limited_pid=""

stop_limited() {
  [[ -n "${limited_pid}" ]] || return 0
  kill -TERM -- "-${limited_pid}" 2>/dev/null || return 0
  local tries=0
  while kill -0 -- "-${limited_pid}" 2>/dev/null; do
    if ((tries >= 20)); then
      kill -KILL -- "-${limited_pid}" 2>/dev/null || true
      return 0
    fi
    sleep 0.5
    tries=$((tries + 1))
  done
}

# run_limited <seconds> <command...>: run the command in its own process group
# at agent priority. Past the limit the whole group is stopped and the status is
# 124, so a hung build cannot hold its lock for hours. Outside the terminal's
# foreground group a read from the terminal would stop the command for good, so
# it gets an empty stdin instead; piped input is passed on.
run_limited() {
  local limit="$1" started="${SECONDS}" status=0
  shift
  set -m
  if [[ -t 0 ]]; then
    (with_agent_priority "$@") </dev/null 9>&- &
  else
    (with_agent_priority "$@") 9>&- &
  fi
  limited_pid=$!
  set +m
  while kill -0 "${limited_pid}" 2>/dev/null; do
    if ((SECONDS - started >= limit)); then
      log "stopped after ${limit}s: $1"
      stop_limited
      wait "${limited_pid}" 2>/dev/null || true
      limited_pid=""
      return 124
    fi
    sleep 0.5
  done
  wait "${limited_pid}" || status=$?
  limited_pid=""
  return "${status}"
}
