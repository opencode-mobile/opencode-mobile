#!/usr/bin/env bash
# Build or unit-test an iOS app the way agents should: in this checkout's one
# build folder, in turn with other builds, and holding the simulator only while
# tests run.
#
# Usage: scripts/ios.sh build [--app hexcode|playground]
#        scripts/ios.sh test [--app hexcode|playground] [<Suite>[/<test>] ...]
#
# Reusing the build folder matters: a clean build takes close to 2 minutes, a
# one-file change well under half a minute. The app is signed, so the same build
# works for the scenario harness. The app path is printed at the end.
set -euo pipefail

usage() {
  sed -n 's/^# \{0,1\}//; 6,7p' "${BASH_SOURCE[0]}" >&2
  exit 2
}

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
action="${1:-}"
[[ "${action}" == "build" || "${action}" == "test" ]] || usage
shift
scheme="OpenCode Mobile"
derived_data="${repo_root}/build/ios"
if [[ "${1:-}" == "--app" ]]; then
  case "${2:-}" in
    hexcode) scheme="Hex Code" ;;
    playground) scheme="Design System Playground" ;;
    *) usage ;;
  esac
  derived_data="${repo_root}/build/ios-$2"
  shift 2
fi
if [[ "${action}" == "build" && $# -gt 0 ]]; then usage; fi

logs="${repo_root}/build/logs/$(basename "${derived_data}")"
mkdir -p "${logs}"
cd "${repo_root}/ios/OpenCode Mobile"

common=(
  -project "${scheme}.xcodeproj"
  -scheme "${scheme}"
  -configuration Debug
  -derivedDataPath "${derived_data}"
  -skipPackageUpdates
  -onlyUsePackageVersionsFromResolvedFile
  -enableCodeCoverage NO
)

# run_logged <log> <error pattern> <command...>
run_logged() {
  local log="$1" pattern="$2" status=0
  shift 2
  : > "${log}"
  # shellcheck disable=SC2094 # Both append; nothing reads the log here.
  "$@" >> "${log}" 2> >(tee -a "${log}" | grep -E '^(build-slot|with-device):' >&2) || status=$?
  if [[ "${status}" -ne 0 ]]; then
    grep -E "${pattern}" "${log}" | sort -u | head -40 >&2 || tail -40 "${log}" >&2
    echo "ios.sh: failed with status ${status}, full log: ${log}" >&2
    exit "${status}"
  fi
}

# The playground has no tests of its own: test the library it shows, on the Mac, without a simulator.
if [[ "${action}" == "test" && "${scheme}" == "Design System Playground" ]]; then
  filters=()
  for filter in "$@"; do filters+=(--filter "${filter}"); done
  exec "${repo_root}/scripts/build-slot.sh" xcode -- swift test --package-path "${repo_root}/ios/DesignSystemKit" \
    --scratch-path "${repo_root}/build/design-system-kit" ${filters[@]+"${filters[@]}"}
fi

started="${SECONDS}"
run_logged "${logs}/ios-build.log" 'error:|BUILD FAILED|TEST BUILD FAILED' \
  "${repo_root}/scripts/build-slot.sh" xcode -- \
  xcodebuild build-for-testing "${common[@]}" \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64
echo "ios.sh: built in $((SECONDS - started))s: ${derived_data}/Build/Products/Debug-iphonesimulator/${scheme}.app"
[[ "${action}" == "test" ]] || exit 0

filters=()
for filter in "$@"; do
  case "${filter}" in
    "${scheme}Tests" | "${scheme}Tests/"*) filters+=("-only-testing:${filter}") ;;
    *) filters+=("-only-testing:${scheme}Tests/${filter}") ;;
  esac
done
if [[ "${#filters[@]}" -eq 0 ]]; then filters=("-only-testing:${scheme}Tests"); fi

started="${SECONDS}"
# The CI script adds a watchdog for hangs before the first and after the last test.
# shellcheck disable=SC2016 # SIMULATOR_UDID is set by with-device.sh.
run_logged "${logs}/ios-test.log" 'error:|✘|failed|FAILED|run-ios-unit-tests:' \
  "${repo_root}/scripts/with-device.sh" ios -- bash -c '
    script="$1"; shift
    exec bash "$script" "$SIMULATOR_UDID" 15 -destination "$DEVICE_DESTINATION" "$@"' _ \
  "${repo_root}/.github/scripts/run-ios-unit-tests.sh" \
  "${common[@]}" "${filters[@]}" \
  -parallel-testing-enabled YES -parallel-testing-worker-count 1
grep -E 'Test run with|Executed [1-9][0-9]* test' "${logs}/ios-test.log" | tail -2 || true
# xcodebuild succeeds when a filter matches nothing.
if ! grep -qE 'Test run with [1-9]|Executed [1-9][0-9]* test' "${logs}/ios-test.log"; then
  echo "ios.sh: no test ran, check the filter: ${*:-all}" >&2
  exit 1
fi
echo "ios.sh: tests passed in $((SECONDS - started))s"
