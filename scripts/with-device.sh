#!/usr/bin/env bash
# Run a command against the shared agent device, then shut the device down.
#
# Usage: scripts/with-device.sh ios|android [--keep] -- <command...>
#
# Every booted simulator or emulator costs the Mac hundreds of processes and GBs
# of memory and disk, and devices left running starved CI before. So agents share
# a few named devices instead of creating their own, take turns through a lock,
# and shut the device down when the command ends, even when it fails.
# The command runs at low priority; on a machine with a CI runner, at background
# priority, so CI wins the CPU. Build before taking the device (scripts/ios.sh
# does), so other agents do not wait for your compile.
#
# A command past OPENCODE_DEVICE_LIMIT_MINUTES (default 45, four times that at
# background priority) is stopped and exits 124. It cannot read the terminal.
#
# ios:     the simulator named $OPENCODE_AGENT_SIMULATOR (default "OpenCode
#          Mobile Agent"), created on the newest iOS runtime when missing. The
#          command gets SIMULATOR_UDID, IOS_SIMULATOR_NAME (run-ios.sh reads it)
#          and DEVICE_DESTINATION ("platform=iOS Simulator,id=...").
# android: the AVD $OPENCODE_AGENT_AVD (default "OpenCode_Mobile_Agent", created
#          from an installed system image when missing), headless. The command
#          gets ANDROID_SERIAL. Other emulators are left alone: a person's own AVD
#          can refuse adb until someone accepts a dialog, which a headless one
#          never shows. It draws on the Mac's GPU: the headless default is
#          software rendering, which took ten times the CPU.
#          OPENCODE_EMULATOR_GPU overrides the mode.
#
# A Mac with 16 GB that runs no CI has a second device of each kind ("<name> 2",
# "<name>_2") for when the first is taken. The second emulator is only used while
# macOS reports normal memory pressure: two of each fit, but builds then swap.
# OPENCODE_IOS_DEVICES and OPENCODE_ANDROID_DEVICES override the counts.
#
# --keep leaves the device running afterwards (for an interactive check). Shut
# it down when done; otherwise it stops after OPENCODE_KEEP_MINUTES (default 60).
# The lock is released either way.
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

log() { echo "with-device: $*" >&2; }
# shellcheck source=scripts/lib/machine-lock.sh
source "${repo_root}/scripts/lib/machine-lock.sh"

emulator_pid=""

# Leave the device on, with a detached watcher that shuts it down later.
keep_device() {
  local device="${SIMULATOR_UDID:-${ANDROID_SERIAL:-}}" minutes="${OPENCODE_KEEP_MINUTES:-60}"
  [[ -n "${device}" ]] || return 0
  perl -MPOSIX=setsid -e 'fork and exit; setsid(); exec @ARGV' \
    "${repo_root}/scripts/lib/stop-kept-device.sh" "${platform}" "${device}" "${avd:--}" \
    "${machine_lock_root}/${platform}-device-${lock_slot}.lock" "${minutes}" </dev/null >/dev/null 2>&1 9>&-
  log "left the ${platform} device running (--keep) for ${minutes} minutes: shut it down when done"
}

cleanup() {
  local status=$?
  stop_limited
  if [[ "${keep}" -eq 0 ]]; then
    if [[ "${platform}" == "ios" && -n "${SIMULATOR_UDID:-}" ]]; then
      xcrun simctl shutdown "${SIMULATOR_UDID}" >/dev/null 2>&1 || true
      log "shut down the simulator"
    elif [[ "${platform}" == "android" && -n "${emulator_pid}" ]]; then
      kill "${emulator_pid}" 2>/dev/null || true
      wait "${emulator_pid}" 2>/dev/null || true
      log "shut down the emulator"
    fi
  else
    keep_device
  fi
  exit "${status}"
}

devices=1
if [[ "${agent_priority}" == "nice" && "$(sysctl -n hw.memsize 2>/dev/null || echo 0)" -ge 17179869184 ]]; then devices=2; fi
if [[ "${platform}" == "ios" ]]; then
  devices="${OPENCODE_IOS_DEVICES:-${devices}}"
else
  if [[ "$(sysctl -n kern.memorystatus_vm_pressure_level 2>/dev/null || echo 1)" != "1" ]]; then devices=1; fi
  devices="${OPENCODE_ANDROID_DEVICES:-${devices}}"
fi
take_lock "${platform}-device" "${devices}"
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

if [[ "${platform}" == "ios" ]]; then
  name="${OPENCODE_AGENT_SIMULATOR:-OpenCode Mobile Agent}"
  if ((lock_slot > 1)); then name="${name} ${lock_slot}"; fi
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
  if ! run_limited "$(limit_seconds 5)" xcrun simctl bootstatus "${udid}" -b >/dev/null; then
    log "simulator \"${name}\" did not boot"
    exit 1
  fi
  export SIMULATOR_UDID IOS_SIMULATOR_NAME="${name}" DEVICE_DESTINATION="platform=iOS Simulator,id=${udid}"
  log "using simulator \"${name}\" (${udid})"
else
  sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-${HOME}/Library/Android/sdk}}"
  export PATH="${sdk}/platform-tools:${sdk}/emulator:${PATH}"
  avd="${OPENCODE_AGENT_AVD:-OpenCode_Mobile_Agent}"
  if ((lock_slot > 1)); then avd="${avd}_${lock_slot}"; fi
  # A port per device, away from 5554 where other emulators start.
  port=$((5580 + 2 * lock_slot))
  serial="emulator-${port}"
  if ! emulator -list-avds 2>/dev/null | grep -qxF "${avd}"; then
    # Not the *_atd images: they take black screenshots.
    image="$(cd "${sdk}" && find system-images -mindepth 3 -maxdepth 3 -type d -not -path '*_atd/*' 2>/dev/null | sort -V | tail -1 | tr / ';' || true)"
    avdmanager="${sdk}/cmdline-tools/latest/bin/avdmanager"
    if [[ -z "${image}" || ! -x "${avdmanager}" ]]; then
      log "no AVD \"${avd}\", and no system image or avdmanager to create it"
      exit 1
    fi
    log "creating AVD ${avd} from ${image}"
    echo no | "${avdmanager}" create avd -n "${avd}" -k "${image}" -d pixel_9a >/dev/null
  fi
  # Any adb call can start the adb server, which would inherit the lock's
  # descriptor and hold the lock.
  adb() { command adb "$@" 9>&-; }
  # Not "adb devices": it still lists an emulator for a moment after it stopped.
  if ! pgrep -f "qemu-system.*-avd ${avd} " >/dev/null; then
    gpu="auto"
    if [[ "$(uname)" == "Darwin" ]]; then gpu="host"; fi
    emulator -avd "${avd}" -port "${port}" -gpu "${OPENCODE_EMULATOR_GPU:-${gpu}}" -no-window -no-audio -no-boot-anim -no-snapshot-save >/dev/null 2>&1 9>&- &
    emulator_pid=$!
  fi
  # One left on by --keep may still be booting too: adb lists it long before that.
  boot_deadline=$((SECONDS + ${OPENCODE_EMULATOR_BOOT_SECONDS:-300}))
  until [[ "$(adb -s "${serial}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; do
    if ((SECONDS >= boot_deadline)) || { [[ -n "${emulator_pid}" ]] && ! kill -0 "${emulator_pid}" 2>/dev/null; }; then
      log "AVD ${avd} did not boot: $(adb devices | sed 1d | tr '\t\n' '  ')"
      exit 1
    fi
    sleep 2
  done
  if [[ -n "${emulator_pid}" ]]; then log "booted AVD ${avd} (${serial})"; else log "using the running AVD ${avd} (${serial})"; fi
  export ANDROID_SERIAL="${serial}"
fi

run_limited "$(limit_seconds "${OPENCODE_DEVICE_LIMIT_MINUTES:-45}")" "$@"
