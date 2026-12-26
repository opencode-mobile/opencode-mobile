#!/usr/bin/env bash
# Screenshot pages of the iOS design system playground, one file per page, style and mode:
# <dir>/ios-<page>-<style>-<mode>.png. Build first: scripts/ios.sh build --app playground
#
# Usage: scripts/design-system/capture-ios.sh --out <dir> [--styles a,b] [--modes light,dark] <page>...
#
# A page is a catalogue id, foundations, components, screens, compare, compare:<id>, compare:overview:b or
# screen:<id>, where a screen is signIn, home, route, stats, settings, overlays, offline, photos, verify,
# refLinear, refSpotify, refWise, refHex, refSpotifySearch, refSpotifyHome, refLinearReviews, refLinearIssues,
# refWiseRecipients, refWiseHome, refLinearInbox or refWiseCurrency. With an overlay open at the start:
# screen:overlays:<bottomSheet|dialog|menu|snackbar|tooltip>, screen:refHex:bottomSheet, screen:home:newRoute,
# screen:home:saved, screen:stats:streak, screen:offline:map, screen:photos:viewer or
# screen:refLinearInbox:newIssue. Add @N to start N screenfuls down a long page (button@1). A screen starts at
# its end with @1. In file names ":" becomes "-".
# Default styles: all in the manifest. Default modes: light.
set -euo pipefail

usage() {
  sed -n 's/^# \{0,1\}//; 5,15p' "${BASH_SOURCE[0]}" >&2
  exit 2
}

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
bundle_id="dev.opencode.designsystem.playground"
app="${repo_root}/build/ios-playground/Build/Products/Debug-iphonesimulator/Design System Playground.app"

# Runs inside with-device.sh, which sets SIMULATOR_UDID.
capture() {
  local out="$1" styles="$2" modes="$3" container ready token file page style mode
  shift 3
  xcrun simctl install "${SIMULATOR_UDID}" "${app}"
  # As in store screenshots. A battery that counts as charging is green.
  trap 'xcrun simctl status_bar "${SIMULATOR_UDID}" clear >/dev/null 2>&1 || true' EXIT
  xcrun simctl status_bar "${SIMULATOR_UDID}" override --time 9:41 --batteryState discharging --batteryLevel 100 \
    --cellularMode active --cellularBars 4 --dataNetwork wifi --wifiMode active --wifiBars 3
  container="$(xcrun simctl get_app_container "${SIMULATOR_UDID}" "${bundle_id}" data)"
  ready="${container}/Documents/capture-ready"
  for page in "$@"; do
    for style in ${styles//,/ }; do
      for mode in ${modes//,/ }; do
        token="${page}-${style}-${mode}-${RANDOM}"
        file="${out}/ios-${page//:/-}-${style}-${mode}.png"
        xcrun simctl launch --terminate-running-process "${SIMULATOR_UDID}" "${bundle_id}" \
          -dsPage "${page}" -dsStyle "${style}" -dsMode "${mode}" -dsCaptureToken "${token}" >/dev/null
        for _ in $(seq 150); do
          [[ "$(cat "${ready}" 2>/dev/null || true)" == "${token}" ]] && break
          sleep 0.2
        done
        if [[ "$(cat "${ready}" 2>/dev/null || true)" != "${token}" ]]; then
          echo "capture-ios: ${page} in ${style} ${mode} did not draw within 30 seconds" >&2
          exit 1
        fi
        # The system's launch animation ends a little after the first frame.
        sleep 0.7
        xcrun simctl io "${SIMULATOR_UDID}" screenshot "${file}" >/dev/null 2>&1
        echo "${file}"
      done
    done
  done
}

if [[ "${1:-}" == "--on-device" ]]; then
  shift
  capture "$@"
  exit 0
fi

out="" styles="" modes="light"
while [[ "${1:-}" == --* ]]; do
  [[ $# -ge 2 ]] || usage
  case "$1" in
    --out) out="$2" ;;
    --styles) styles="$2" ;;
    --modes) modes="$2" ;;
    *) usage ;;
  esac
  shift 2
done
[[ -n "${out}" && $# -gt 0 ]] || usage
if [[ ! -d "${app}" ]]; then
  echo "capture-ios: no build, run scripts/ios.sh build --app playground first" >&2
  exit 1
fi
if [[ -z "${styles}" ]]; then
  styles="$(node -p 'JSON.parse(require("fs").readFileSync(process.argv[1])).styles.join()' \
    "${repo_root}/shared/design-system/styles/manifest.json")"
fi
mkdir -p "${out}"
out="$(cd "${out}" && pwd)"
exec "${repo_root}/scripts/with-device.sh" ios -- "${BASH_SOURCE[0]}" --on-device "${out}" "${styles}" "${modes}" "$@"
