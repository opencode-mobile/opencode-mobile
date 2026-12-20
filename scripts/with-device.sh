#!/usr/bin/env bash
# Run a command against the shared agent device, then shut the device down.
#
# Usage: scripts/with-device.sh ios|android [--keep] -- <command...>
#
# The macOS runner is also where agents build and run the apps. Every booted
# simulator or emulator costs it hundreds of processes and GBs of memory and
# disk, and devices left running starved CI before. So agents share one named
# device per platform instead of creating their own, take turns through a
# lock, run at background priority so CI wins the CPU, and shut the device
# down when the command ends, even when it fails.
#
# ios:     the simulator named $OPENCODE_AGENT_SIMULATOR (default "OpenCode
#          Mobile Agent"), created on the newest iOS runtime when missing. The
#          command gets SIMULATOR_UDID, IOS_SIMULATOR_NAME (run-ios.sh reads it)
#          and DEVICE_DESTINATION ("platform=iOS Simulator,id=...").
# android: the AVD $OPENCODE_AGENT_AVD (default: the first `emulator
#          -list-avds` entry), headless. The command gets ANDROID_SERIAL.
#
# --keep leaves the device running afterwards (for an interactive check); shut
# it down yourself when done. The lock is released either way.
set -euo pipefail

platform="${1:-}"
shift || true
keep=0
if [[ "${1:-}" == "--keep" ]]; then
  keep=1
  shift
fi
if [[ "${1:-}" == "--" ]]; then
  shift
fi
if [[ "${platform}" != "ios" && "${platform}" != "android" ]] || [[ $# -eq 0 ]]; then
  echo "usage: scripts/with-device.sh ios|android [--keep] -- <command...>" >&2
  exit 2
fi

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
lock_root="${OPENCODE_DEVICE_LOCK_DIR:-${HOME}/Library/Caches/opencode-mobile/locks}"
lock="${lock_root}/${platform}-device"
mkdir -p "${lock_root}"

log() { echo "with-device: $*" >&2; }

# One agent device per platform at a time. A lock whose holder died is taken over.
acquire_lock() {
  local waited=0 holder
  until mkdir "${lock}" 2>/dev/null; do
    holder="$(cat "${lock}/pid" 2>/dev/null || true)"
    if [[ -n "${holder}" ]] && ! kill -0 "${holder}" 2>/dev/null; then
      rm -rf "${lock}"
      continue
    fi
    if ((waited % 60 == 0)); then
      log "waiting for the ${platform} device (held by pid ${holder:-?})"
    fi
    sleep 5
    waited=$((waited + 5))
  done
  echo $$ > "${lock}/pid"
}

# Run at background priority where macOS offers it, so CI jobs win the CPU.
background() {
  if command -v taskpolicy >/dev/null 2>&1; then
    taskpolicy -b "$@"
  else
    nice -n 10 "$@"
  fi
}

started_android=""
cleanup() {
  local status=$?
  if [[ "${keep}" -eq 0 ]]; then
    if [[ "${platform}" == "ios" && -n "${SIMULATOR_UDID:-}" ]]; then
      xcrun simctl shutdown "${SIMULATOR_UDID}" >/dev/null 2>&1 || true
      log "shut down the simulator"
    elif [[ "${platform}" == "android" && -n "${started_android}" ]]; then
      adb -s "${started_android}" emu kill >/dev/null 2>&1 || true
      log "shut down the emulator"
    fi
  else
    log "left the ${platform} device running (--keep): shut it down when done"
  fi
  rm -rf "${lock}"
  exit "${status}"
}

acquire_lock
trap cleanup EXIT INT TERM

if [[ "${platform}" == "ios" ]]; then
  name="${OPENCODE_AGENT_SIMULATOR:-OpenCode Mobile Agent}"
  # The CI selection script reports through a GitHub Actions output file.
  outputs="$(mktemp)"
  GITHUB_OUTPUT="${outputs}" bash "${repo_root}/.github/scripts/select-ios-simulator.sh" "${name}" >/dev/null
  udid="$(sed -n 's/^udid=//p' "${outputs}" | tail -1)"
  rm -f "${outputs}"
  if [[ -z "${udid}" ]]; then
    log "could not select or create the simulator \"${name}\""
    exit 1
  fi
  SIMULATOR_UDID="${udid}"
  xcrun simctl boot "${udid}" >/dev/null 2>&1 || true
  xcrun simctl bootstatus "${udid}" -b >/dev/null
  export SIMULATOR_UDID IOS_SIMULATOR_NAME="${name}" DEVICE_DESTINATION="platform=iOS Simulator,id=${udid}"
  log "using simulator \"${name}\" (${udid})"
else
  sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-${HOME}/Library/Android/sdk}}"
  export PATH="${sdk}/platform-tools:${sdk}/emulator:${PATH}"
  avd="${OPENCODE_AGENT_AVD:-$(emulator -list-avds 2>/dev/null | head -1)}"
  if [[ -z "${avd}" ]]; then
    log "no AVD found; create one or set OPENCODE_AGENT_AVD"
    exit 1
  fi
  serial="$(adb devices | awk '/^emulator-[0-9]+\tdevice$/ {print $1; exit}')"
  if [[ -z "${serial}" ]]; then
    emulator -avd "${avd}" -no-window -no-audio -no-boot-anim -no-snapshot-save >/dev/null 2>&1 &
    adb wait-for-device
    serial="$(adb devices | awk '/^emulator-[0-9]+\tdevice$/ {print $1; exit}')"
    started_android="${serial}"
    until [[ "$(adb -s "${serial}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; do
      sleep 2
    done
    log "booted AVD ${avd} (${serial})"
  else
    log "using the running emulator ${serial}"
  fi
  export ANDROID_SERIAL="${serial}"
fi

background "$@"
