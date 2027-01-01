#!/usr/bin/env bash
# Run a command against the shared agent device, then shut the device down.
#
# Usage: scripts/with-device.sh ios|android [--keep] -- <command...>
#
# Every booted simulator or emulator costs the Mac hundreds of processes and GBs
# of memory and disk, and devices left running starved CI before. So agents share
# a few named devices instead of creating their own, take turns through a lock,
# and shut the device down when the command ends, even when it fails.
# The command runs at low priority; while a CI job runs on the machine, at background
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
# The lock is released either way. Later calls from the same checkout go back to
# that device, and others take it only as a last choice.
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

# The device in each slot, and which checkout left it running with --keep.
device_name() {
  if [[ "${platform}" == "ios" ]]; then
    echo "${OPENCODE_AGENT_SIMULATOR:-OpenCode Mobile Agent}$( (($1 == 1)) || echo " $1")"
  else
    echo "${OPENCODE_AGENT_AVD:-OpenCode_Mobile_Agent}$( (($1 == 1)) || echo "_$1")"
  fi
}
# Ports away from 5554, where other emulators start. adb finds them up to 5584.
device_port() { echo $((5564 + 2 * $1)); }
# Not "adb devices": it still lists an emulator for a moment after it stopped.
device_running() {
  if [[ "${platform}" == "ios" ]]; then
    xcrun simctl list devices booted | grep -qF "    $(device_name "$1") ("
  else
    pgrep -f "qemu-system.*-avd $(device_name "$1") -port $(device_port "$1") " >/dev/null
  fi
}
kept_file() { echo "${machine_lock_root}/${platform}-device-$1.kept"; }
kept_by() {
  if [[ -f "$(kept_file "$1")" ]] && device_running "$1"; then head -1 "$(kept_file "$1")"; fi
}

device_id=""
emulator_pid=""

# Leave the device on, with a detached watcher that shuts it down later. The file
# is written before the lock is released, so the next call and the watcher of an
# earlier --keep already see it.
keep_device() {
  local token minutes="${OPENCODE_KEEP_MINUTES:-60}"
  token="$$-$(date +%s)"
  printf '%s\n%s\n' "${repo_root}" "${token}" > "$(kept_file "${lock_slot}")"
  perl -MPOSIX=setsid -e 'fork and exit; setsid(); exec @ARGV' \
    "${repo_root}/scripts/lib/stop-kept-device.sh" "${platform}" "${device_id}" "${avd:--}" \
    "${machine_lock_root}/${platform}-device-${lock_slot}" "${token}" "${minutes}" </dev/null >/dev/null 2>&1 9>&-
  log "left the ${platform} device running (--keep) for ${minutes} minutes: shut it down when done"
}

cleanup() {
  local status=$?
  stop_limited
  if [[ "${keep}" -eq 0 ]]; then
    if [[ "${platform}" == "ios" && -n "${device_id}" ]]; then
      xcrun simctl shutdown "${device_id}" >/dev/null 2>&1 || true
      log "shut down the simulator"
    elif [[ "${platform}" == "android" && -n "${emulator_pid}" ]]; then
      kill "${emulator_pid}" 2>/dev/null || true
      wait "${emulator_pid}" 2>/dev/null || true
      log "shut down the emulator"
    fi
  elif [[ -n "${device_id}" ]]; then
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
slots="$(slots_up_to "${devices}")"
free="" kept=""
for slot in ${slots}; do
  if [[ -z "$(kept_by "${slot}")" ]]; then free+=" ${slot}"; else kept+=" ${slot}"; fi
done
slots="${free}${kept}"
for slot in $(slots_up_to 9); do
  if [[ "$(kept_by "${slot}")" == "${repo_root}" ]]; then slots="${slot}"; fi
done
# shellcheck disable=SC2086 # One word per slot.
take_lock "${platform}-device" ${slots}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

if [[ "${platform}" == "ios" ]]; then
  name="$(device_name "${lock_slot}")"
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
  device_id="${udid}"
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
  avd="$(device_name "${lock_slot}")"
  port="$(device_port "${lock_slot}")"
  serial="emulator-${port}"
  if ! emulator -list-avds 2>/dev/null | grep -qxF "${avd}"; then
    # This machine's architecture, and not the *_atd images: they take black screenshots.
    abi="x86_64"
    if [[ "$(uname -m)" == "arm64" ]]; then abi="arm64-v8a"; fi
    image="$(cd "${sdk}" && find system-images -mindepth 3 -maxdepth 3 -type d -name "${abi}" -not -path '*_atd/*' 2>/dev/null | sort -V | tail -1 | tr / ';' || true)"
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
  if ! device_running "${lock_slot}"; then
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
  device_id="${serial}"
  export ANDROID_SERIAL="${serial}"
fi

run_limited "$(limit_seconds "${OPENCODE_DEVICE_LIMIT_MINUTES:-45}")" "$@"
