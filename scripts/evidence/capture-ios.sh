#!/usr/bin/env bash
# Runs ScreenEvidenceUITests from the build scripts/ios.sh made. scripts/evidence.sh
# calls it inside scripts/with-device.sh, which sets SIMULATOR_UDID.
#
# Usage: capture-ios.sh <plan.json> <output folder>
set -euo pipefail

plan="$1"
out="$2"
repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

set_reduce_motion() {
  xcrun simctl spawn "${SIMULATOR_UDID}" defaults write com.apple.Accessibility ReduceMotionEnabled -bool "$1"
}

# The test cannot switch the appearance itself, so it asks through a file.
request="${out}/appearance.request"
serve_appearance() {
  while true; do
    if [[ -f "${request}" ]]; then
      xcrun simctl ui "${SIMULATOR_UDID}" appearance "$(cat "${request}")"
      rm -f "${request}"
    fi
    sleep 0.1
  done
}

appearance_server=""
restore() {
  if [[ -n "${appearance_server}" ]]; then kill "${appearance_server}" 2>/dev/null || true; fi
  rm -f "${request}"
  set_reduce_motion false || true
  xcrun simctl status_bar "${SIMULATOR_UDID}" clear || true
  xcrun simctl ui "${SIMULATOR_UDID}" appearance light || true
  # The seeded server must not reach the unit tests that use this simulator next.
  xcrun simctl uninstall "${SIMULATOR_UDID}" dev.opencode.mobile || true
}
trap restore EXIT

xcrun simctl status_bar "${SIMULATOR_UDID}" override --time 9:41 \
  --dataNetwork wifi --wifiMode active --wifiBars 3 --cellularMode active --cellularBars 4 \
  --batteryState charged --batteryLevel 100

# A pulsing dot keeps XCUITest waiting for the app to idle and makes every image different.
set_reduce_motion true
serve_appearance &
appearance_server=$!

# Testing from the .xctestrun file instead of the project skips about 12 s of
# package resolution.
products="${repo_root}/build/ios/Build/Products"
xctestrun="$(find "${products}" -maxdepth 1 -name 'OpenCode Mobile_*.xctestrun' -exec stat -f '%m %N' {} + | sort -rn | head -1 | cut -d' ' -f2-)"
TEST_RUNNER_EVIDENCE_PLAN="${plan}" TEST_RUNNER_EVIDENCE_OUT="${out}" \
  xcodebuild test-without-building \
  -xctestrun "${xctestrun}" \
  -derivedDataPath "${repo_root}/build/ios" \
  -destination "${DEVICE_DESTINATION}" \
  -only-testing:"OpenCode MobileUITests/ScreenEvidenceUITests" \
  -parallel-testing-enabled NO
