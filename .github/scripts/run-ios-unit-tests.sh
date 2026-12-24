#!/usr/bin/env bash
# Run already-built iOS unit tests with a hang watchdog. Run from the directory
# that holds the Xcode project, after `xcodebuild build-for-testing`.
#
# Usage: run-ios-unit-tests.sh <udid> <attempt-minutes> <xcodebuild args...>
#
# Runs `xcodebuild test-without-building <xcodebuild args>`. Test failures fail
# at once. CI has seen xcodebuild hang in two places, so the watchdog covers
# both without waiting out the whole attempt:
#
# - Before the first test: the simulator or test host never comes up. When no
#   test has started after START_MINUTES (default 5), the attempt counts as
#   hung: the script stops xcodebuild, erases and reboots the simulator, and
#   tries once more.
# - After the last test: XCTest and Swift Testing have both printed their
#   result, but xcodebuild does not exit. Once both results are in, xcodebuild
#   gets EXIT_GRACE_SECONDS (default 60) to exit; after that the script stops
#   it and exits with the result the tests printed, instead of running the
#   whole suite again.
#
# Any attempt still running after <attempt-minutes> is stopped and retried the
# same way as a start hang.
#
# XCTest cases also get an execution time allowance, so one stuck test fails by
# itself instead of holding the whole run. Swift Testing tests are not covered by
# it; the attempt limit covers them.
set -uo pipefail

udid="${1:?usage: run-ios-unit-tests.sh <udid> <attempt-minutes> <xcodebuild args...>}"
attempt_minutes="${2:?usage: run-ios-unit-tests.sh <udid> <attempt-minutes> <xcodebuild args...>}"
shift 2

start_minutes="${START_MINUTES:-5}"
exit_grace_seconds="${EXIT_GRACE_SECONDS:-60}"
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

stop_tree() {
  kill_tree "$1" TERM
  for _ in $(seq 1 20); do
    kill -0 "$1" 2>/dev/null || return 0
    sleep 1
  done
  kill_tree "$1" KILL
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

# Lines xcodebuild prints for the two test frameworks.
xctest_started_pattern="^Test Suite '.*' started at "
xctest_finished_pattern="^Test Suite '(All tests|Selected tests)' (passed|failed) at "
swift_started_pattern="◇ Test run started\."
swift_finished_pattern="Test run with [0-9]+ tests? .*(passed|failed) after "

# xcodebuild relaunches the app after a crash and runs only the tests that are left, so
# the last printed result says nothing about the launch that crashed.
relaunched_pattern="^Restarting after unexpected exit, crash, or test timeout"

# Exit status the printed results stand for: 0 when neither framework failed and the
# test app never had to be relaunched.
printed_status() {
  local output="$1"
  if grep -Eq "${relaunched_pattern}" "${output}" ||
    grep -Eq "^Test Suite '(All tests|Selected tests)' failed at " "${output}" ||
    grep -Eq "Test run with [0-9]+ tests? .*failed after " "${output}"; then
    echo 65
  else
    echo 0
  fi
}

# Stop the process that copies xcodebuild's output to the log.
stop_tail() {
  kill "$1" 2>/dev/null
  wait "$1" 2>/dev/null
}

run_once() {
  local output xcodebuild_pid tail_pid status started_at elapsed=0 started=0 finished_at=""
  output="$(mktemp)"
  xcodebuild test-without-building \
    -test-timeouts-enabled YES \
    -default-test-execution-time-allowance 300 \
    -maximum-test-execution-time-allowance 600 \
    "$@" >"${output}" 2>&1 &
  xcodebuild_pid=$!
  started_at="${SECONDS}"
  tail -n +1 -f "${output}" &
  tail_pid=$!

  while kill -0 "${xcodebuild_pid}" 2>/dev/null; do
    sleep 5
    elapsed=$((SECONDS - started_at))

    if [[ "${started}" -eq 0 ]] &&
      grep -Eq "${xctest_started_pattern}|${swift_started_pattern}" "${output}"; then
      started=1
    fi

    if [[ -z "${finished_at}" ]] &&
      grep -Eq "${xctest_finished_pattern}" "${output}" &&
      grep -Eq "${swift_finished_pattern}" "${output}"; then
      finished_at="${elapsed}"
    fi

    if [[ -n "${finished_at}" ]] && ((elapsed - finished_at >= exit_grace_seconds)); then
      log "every test reported its result, but xcodebuild did not exit within ${exit_grace_seconds} seconds; stopping it"
      describe_hang
      stop_tree "${xcodebuild_pid}"
      wait "${xcodebuild_pid}" 2>/dev/null
      status="$(printed_status "${output}")"
      if grep -Eq "${relaunched_pattern}" "${output}"; then
        echo "::error title=Test app crashed::The test app crashed or timed out and was relaunched, so its results are incomplete."
      fi
      echo "::warning title=xcodebuild did not exit::Every test reported its result; using that result (exit ${status}) instead of rerunning the suite."
      stop_tail "${tail_pid}"
      rm -f "${output}"
      return "${status}"
    fi

    if [[ "${started}" -eq 0 ]] && ((elapsed >= start_minutes * 60)); then
      log "no test started after ${start_minutes} minutes; stopping xcodebuild"
      describe_hang
      stop_tree "${xcodebuild_pid}"
      wait "${xcodebuild_pid}" 2>/dev/null
      stop_tail "${tail_pid}"
      rm -f "${output}"
      return "${timeout_status}"
    fi

    if ((elapsed >= attempt_minutes * 60)); then
      log "no result after ${attempt_minutes} minutes; stopping xcodebuild"
      describe_hang
      stop_tree "${xcodebuild_pid}"
      wait "${xcodebuild_pid}" 2>/dev/null
      stop_tail "${tail_pid}"
      rm -f "${output}"
      return "${timeout_status}"
    fi
  done

  wait "${xcodebuild_pid}"
  status=$?
  # Let tail print the last lines before it stops.
  sleep 1
  stop_tail "${tail_pid}"
  rm -f "${output}"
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
  echo "::warning title=iOS unit tests hung::Attempt ${attempt} of ${attempts} hung and was stopped."
  if [[ "${attempt}" -lt "${attempts}" ]]; then
    reset_simulator
  fi
done

echo "::error title=iOS unit tests hung::Every attempt hung."
exit "${timeout_status}"
