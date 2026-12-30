#!/usr/bin/env bash
# Screenshot pages of the iOS design system playground, one file per page, style and mode:
# <dir>/ios-<page>-<style>-<mode>.png. Build first: scripts/ios.sh build --app playground
#
# Usage: scripts/design-system/capture-ios.sh --out <dir> [--styles a,b] [--modes light,dark] [--size phone|wide] [--no-glass] <page>...
#
# A page is a catalogue id, foundations, components, screens, screens:<group>, compare, compare:<id>, compare:overview:b
# or screen:<id>. The ids and groups are in shared/design-system/screens.json; a screen that is webOnly there is drawn on
# the web only, and the group of such a page still opens. With an overlay open at the start:
# screen:overlays:<bottomSheet|dialog|menu|snackbar|tooltip>, screen:refHex:bottomSheet, screen:home:newRoute,
# screen:home:saved, screen:stats:streak, screen:offline:map, screen:photos:viewer,
# screen:refLinearInbox:newIssue or screen:saved:menu. Add @N to start N screenfuls down a long page (button@1). A screen starts at
# its end with @1. In file names ":" becomes "-".
# Default styles: all in the manifest. Default modes: light.
# --size wide draws a page on an 11-inch iPad on its side: a screen with a wide form, a list of screens or Compare. The
# file name has "-wide" after the page's name. That simulator is created when it is missing. Default size: phone.
# --no-glass draws every glass surface as its fallback, as iOS before 26 does, with "-fallback" after the page's name in
# the file name.
set -euo pipefail

usage() {
  sed -n 's/^# \{0,1\}//; 5,18p' "${BASH_SOURCE[0]}" >&2
  exit 2
}

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
bundle_id="dev.opencode.designsystem.playground"
app="${repo_root}/build/ios-playground/Build/Products/Debug-iphonesimulator/Design System Playground.app"

# simctl cannot turn a simulator, so the app asks for landscape. An iPad allows that only to an app that needs the full
# screen, while iPadOS shows full screen apps. The app's own window can be resized, so a copy of it gets that key.
prepare_wide() {
  local key changed=""
  for key in SBChamoisWindowingEnabled SBMedusaMultitaskingEnabled; do
    if [[ "$(xcrun simctl spawn "${SIMULATOR_UDID}" defaults read com.apple.springboard "${key}" 2>/dev/null)" != "0" ]]; then
      xcrun simctl spawn "${SIMULATOR_UDID}" defaults write com.apple.springboard "${key}" -bool false
      changed=1
    fi
  done
  if [[ -n "${changed}" ]]; then
    xcrun simctl shutdown "${SIMULATOR_UDID}"
    xcrun simctl bootstatus "${SIMULATOR_UDID}" -b >/dev/null
  fi
  cp -R "${app}" "${work}/"
  app="${work}/$(basename "${app}")"
  /usr/libexec/PlistBuddy -c "Add :UIRequiresFullScreen bool true" "${app}/Info.plist"
  codesign --force --sign - "${app}" 2>/dev/null
}

# Runs inside with-device.sh, which sets SIMULATOR_UDID.
capture() {
  local out="$1" styles="$2" modes="$3" size="$4" glass="$5" container ready token file name page style mode
  shift 5
  work="$(mktemp -d)"
  trap 'rm -rf "${work}"; xcrun simctl status_bar "${SIMULATOR_UDID}" clear >/dev/null 2>&1 || true' EXIT
  if [[ "${size}" == "wide" ]]; then prepare_wide; fi
  xcrun simctl install "${SIMULATOR_UDID}" "${app}"
  # As in store screenshots. A battery that counts as charging is green.
  xcrun simctl status_bar "${SIMULATOR_UDID}" override --time 9:41 --batteryState discharging --batteryLevel 100 \
    --cellularMode active --cellularBars 4 --dataNetwork wifi --wifiMode active --wifiBars 3
  container="$(xcrun simctl get_app_container "${SIMULATOR_UDID}" "${bundle_id}" data)"
  ready="${container}/Documents/capture-ready"
  for page in "$@"; do
    for style in ${styles//,/ }; do
      for mode in ${modes//,/ }; do
        token="${page}-${style}-${mode}-${RANDOM}"
        name="${page//:/-}"
        if [[ "${size}" == "wide" ]]; then name="$(sed -E 's/^(screens?-[A-Za-z]+|screens|compare(-[A-Za-z]+)?)/\1-wide/' <<<"${name}")"; fi
        if [[ "${glass}" == "off" ]]; then name="${name}-fallback"; fi
        file="${out}/ios-${name}-${style}-${mode}.png"
        xcrun simctl launch --terminate-running-process "${SIMULATOR_UDID}" "${bundle_id}" \
          -dsPage "${page}" -dsStyle "${style}" -dsMode "${mode}" -dsSize "${size}" -dsGlass "${glass}" -dsCaptureToken "${token}" >/dev/null
        for _ in $(seq 150); do
          [[ "$(cat "${ready}" 2>/dev/null || true)" == "${token}" ]] && break
          sleep 0.2
        done
        if [[ "$(cat "${ready}" 2>/dev/null || true)" != "${token}" ]]; then
          echo "capture-ios: ${page} in ${style} ${mode} did not draw within 30 seconds" >&2
          exit 1
        fi
        # The system's launch animation ends after the first frame, and late on a busy machine: wait until two pictures are the
        # same. Something on the page may never stand still, so not for ever.
        sleep 0.7
        for _ in $(seq 10); do
          xcrun simctl io "${SIMULATOR_UDID}" screenshot "${file}" >/dev/null 2>&1
          cmp -s "${file}" "${work}/before.png" && break
          cp "${file}" "${work}/before.png"
          sleep 0.3
        done
        rm -f "${work}/before.png"
        if [[ "${size}" == "wide" ]] && ! sips -g pixelWidth -g pixelHeight "${file}" |
          awk '/pixelWidth/ { w = $2 } /pixelHeight/ { h = $2 } END { exit !(w > h) }'; then
          echo "capture-ios: the iPad did not turn on its side for ${page}" >&2
          exit 1
        fi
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

out="" styles="" modes="light" size="phone" glass="on"
while [[ "${1:-}" == --* ]]; do
  if [[ "$1" == "--no-glass" ]]; then
    glass="off"
    shift
    continue
  fi
  [[ $# -ge 2 ]] || usage
  case "$1" in
    --out) out="$2" ;;
    --styles) styles="$2" ;;
    --modes) modes="$2" ;;
    --size) size="$2" ;;
    *) usage ;;
  esac
  shift 2
done
[[ -n "${out}" && $# -gt 0 ]] || usage
for page in "$@"; do
  [[ "${page}" == screen:* ]] || continue
  node -e '
    const [file, page] = process.argv.slice(1), id = page.split(/[:@]/)[1];
    const screen = JSON.parse(require("fs").readFileSync(file)).screens.find((s) => s.id === id);
    const problem = !screen ? "is not in screens.json" : screen.webOnly ? "is drawn on the web only" : null;
    if (problem) { console.error(`capture-ios: ${id} ${problem}`); process.exit(1); }' \
    "${repo_root}/shared/design-system/screens.json" "${page}"
done
case "${size}" in
  phone) ;;
  wide)
    for page in "$@"; do
      if [[ ! "${page}" =~ ^(screen:(saved|refLinearInbox)|screens|compare)([:@]|$) ]]; then
        echo "capture-ios: ${page} has no wide form" >&2
        exit 1
      fi
    done
    ;;
  *) usage ;;
esac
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
if [[ "${size}" == "wide" ]]; then
  # with-device.sh finds it by its name. A missing one it would create as a phone.
  export OPENCODE_AGENT_SIMULATOR="OpenCode Mobile Agent iPad" OPENCODE_IOS_DEVICES=1
  if ! xcrun simctl list devices available | grep -qF "    ${OPENCODE_AGENT_SIMULATOR} ("; then
    runtime="$(xcrun simctl list runtimes available -j | node -e '
      const version = (r) => r.version.split(".").map(Number);
      const { runtimes } = JSON.parse(require("fs").readFileSync(0));
      const [newest] = runtimes.filter((r) => r.platform === "iOS").sort((a, b) => version(b)[0] - version(a)[0] || (version(b)[1] ?? 0) - (version(a)[1] ?? 0));
      const ipad = newest?.supportedDeviceTypes.find((t) => /^iPad Air 11-inch/.test(t.name)) ?? newest?.supportedDeviceTypes.find((t) => /^iPad .*11-inch/.test(t.name));
      if (ipad) console.log(ipad.identifier, newest.identifier);')"
    if [[ -z "${runtime}" ]]; then
      echo "capture-ios: no iOS runtime with an 11-inch iPad" >&2
      exit 1
    fi
    # shellcheck disable=SC2086 # A device type and a runtime.
    xcrun simctl create "${OPENCODE_AGENT_SIMULATOR}" ${runtime} >/dev/null
  fi
fi
exec "${repo_root}/scripts/with-device.sh" ios -- "${BASH_SOURCE[0]}" --on-device "${out}" "${styles}" "${modes}" "${size}" "${glass}" "$@"
