#!/usr/bin/env bash
# Shut down a device that with-device.sh --keep left running, once its time is up.
# with-device.sh starts this detached; it is not meant to be run by hand.
#
# Usage: stop-kept-device.sh ios|android <udid|serial> <avd|-> <slot path> <token> <minutes>
#
# <slot path>.lock is the device's lock. The second line of <slot path>.kept is the
# token of the latest --keep: when it is another one, this watcher leaves the
# device alone.
set -euo pipefail

platform="$1" device="$2" avd="$3" slot_path="$4" token="$5" minutes="$6"
in_charge() { [[ "$(sed -n 2p "${slot_path}.kept" 2>/dev/null)" == "${token}" ]]; }

deadline=$(($(date +%s) + minutes * 60))
while (($(date +%s) < deadline)); do
  sleep "${OPENCODE_LOCK_POLL_SECONDS:-15}"
  in_charge || exit 0
done

# Wait for whoever uses the device now, and keep others off it while it stops.
exec 9>>"${slot_path}.lock"
perl -e 'use Fcntl ":flock"; open(my $f, ">&=", 9) or exit 2; exit(flock($f, LOCK_EX) ? 0 : 1)'
in_charge || exit 0
rm -f "${slot_path}.kept"
if [[ "${platform}" == "ios" ]]; then
  xcrun simctl shutdown "${device}" 9>&- || true
elif [[ "$(adb -s "${device}" emu avd name 9>&- 2>/dev/null | head -1 | tr -d '\r')" == "${avd}" ]]; then
  # Only the agents' own AVD: the serial may be a person's emulator by now.
  adb -s "${device}" emu kill 9>&- || true
fi
