#!/usr/bin/env bash
# Run already-built iOS unit tests with a hang watchdog. Run from the directory
# that holds the Xcode project, after `xcodebuild build-for-testing`.
#
# Usage: run-ios-unit-tests.sh <udid> <attempt-minutes> <xcodebuild args...>
#
# Runs `xcodebuild test-without-building <xcodebuild args>`. Test failures fail
# at once. When one attempt runs past <attempt-minutes>, the run counts as hung:
# the script stops xcodebuild, erases and reboots the simulator, and tries once
# more. CI saw the test step wait 40 minutes before the first test on a
# simulator left in a bad state, with no output to diagnose.
#
# XCTest cases also get an execution time allowance, so one stuck test fails by
# itself instead of holding the whole run. Swift Testing tests are not covered by
# it; the watchdog covers them.
set -uo pipefail

udid="${1:?usage: run-ios-unit-tests.sh <udid> <attempt-minutes> <xcodebuild args...>}"
attempt_minutes="${2:?usage: run-ios-unit-tests.sh <udid> <attempt-minutes> <xcodebuild args...>}"
shift 2

attempts=2
timeout_status=124

log() { echo "run-ios-unit-tests: $*"; }

# Stop a process and its children: xcodebuild leaves helpers behind when only
# the parent is killed.
kill_tree() {
  local pid="$1" signal="$2" child
  for child in $(pgrep -P "${pid}" 2>/dev/null); do
    kill_tree "${child}" "${signal}"
  done
  kill "-${signal}" "${pid}" 2>/dev/null || true
}

describe_hang() {
  log "simulator state:"
  xcrun simctl list devices | grep "${udid}" || true
  log "test processes still running:"
  ps -axo pid,etime,comm | grep -E '/(xcodebuild|xctest|testmanagerd|[^/]*XCTRunner)$' || true
}

reset_simulator() {
  log "erasing and rebooting simulator ${udid}"
  xcrun simctl shutdown "${udid}" >/dev/null 2>&1 || true
  xcrun simctl erase "${udid}" || true
  xcrun simctl boot "${udid}" || true
  xcrun simctl bootstatus "${udid}" -b || true
}

run_once() {
  local status watchdog marker
  marker="$(mktemp)"
  rm -f "${marker}"
  xcodebuild test-without-building \
    -test-timeouts-enabled YES \
    -default-test-execution-time-allowance 300 \
    -maximum-test-execution-time-allowance 600 \
    "$@" &
  local xcodebuild_pid=$!
  (
    sleep $((attempt_minutes * 60))
    touch "${marker}"
    log "no result after ${attempt_minutes} minutes; stopping xcodebuild"
    describe_hang
    kill_tree "${xcodebuild_pid}" TERM
    sleep 20
    kill_tree "${xcodebuild_pid}" KILL
  ) &
  watchdog=$!
  wait "${xcodebuild_pid}"
  status=$?
  kill_tree "${watchdog}" TERM
  wait "${watchdog}" 2>/dev/null || true
  if [[ -e "${marker}" ]]; then
    rm -f "${marker}"
    return "${timeout_status}"
  fi
  return "${status}"
}

for attempt in $(seq 1 "${attempts}"); do
  # Make sure the simulator is up before xcodebuild starts its clock.
  xcrun simctl bootstatus "${udid}" -b >/dev/null || true
  run_once "$@"
  status=$?
  if [[ "${status}" -ne "${timeout_status}" ]]; then
    exit "${status}"
  fi
  echo "::warning title=iOS unit tests hung::Attempt ${attempt} of ${attempts} ran past ${attempt_minutes} minutes and was stopped."
  if [[ "${attempt}" -lt "${attempts}" ]]; then
    reset_simulator
  fi
done

echo "::error title=iOS unit tests hung::Every attempt ran past ${attempt_minutes} minutes."
exit "${timeout_status}"
