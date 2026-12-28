#!/usr/bin/env bash
# Screenshots of app screens for a pull request: the real apps on iOS and Android,
# in light and dark, with the store screenshot fixture server's sample data.
#
# Usage: scripts/evidence.sh <screen>... [ios|android]   both platforms by default
#        scripts/evidence.sh all [ios|android]
#        scripts/evidence.sh --list
#
# One build and one device session per platform, however many screens. Results replace
# the last run's in .snapshot-evidence/screens/: <platform>-<screen>-<light|dark>.png,
# one combined <screen>.png per screen, and comment.md for the pull request.
#
# To add a screen, add its steps to scripts/evidence/screens.json: tap, scroll, scrollUp or wait
# for a text or accessibility label, then the text that shows it is ready. Write
# {"ios": "...", "android": "..."} where the two differ. Nothing goes into the apps.
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
tools="${repo_root}/scripts/evidence"
out="${repo_root}/.snapshot-evidence/screens"
logs="${repo_root}/build/logs"
log() { echo "evidence: $*" >&2; }

screens=()
platforms=()
for argument in "$@"; do
  case "${argument}" in
    ios | android)
      if [[ " ${platforms[*]-} " != *" ${argument} "* ]]; then platforms+=("${argument}"); fi
      ;;
    --list) exec node "${tools}/screens.mjs" list ;;
    -*) sed -n '5,7s/^# \{0,1\}//p' "${BASH_SOURCE[0]}" >&2; exit 2 ;;
    *) screens+=("${argument}") ;;
  esac
done
if [[ "${#platforms[@]}" -eq 0 ]]; then platforms=(ios android); fi

mkdir -p "${logs}"
work="$(mktemp -d)"
server=""
captures=()
# shellcheck disable=SC2329 # Called by the trap.
cleanup() {
  local status=$? pid
  trap - EXIT
  # Each capture is a process group; with-device.sh shuts its device down on TERM.
  for pid in ${captures[@]+"${captures[@]}"}; do kill -TERM -- "-${pid}" 2>/dev/null || true; done
  if [[ -n "${server}" ]]; then kill "${server}" 2>/dev/null || true; fi
  wait 2>/dev/null || true
  rm -rf "${work}"
  exit "${status}"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# Reject an unknown screen before spending a build on it.
for platform in "${platforms[@]}"; do
  node "${tools}/screens.mjs" plan "${platform}" http://127.0.0.1 ${screens[@]+"${screens[@]}"} >/dev/null
done

# An image left from an earlier run must never pass for this one's.
rm -rf "${out}"
mkdir -p "${out}"

node "${repo_root}/scripts/store-screenshots/fixture-server.mjs" --host 127.0.0.1 --port 0 > "${logs}/evidence-server.log" 2>&1 &
server=$!
until port="$(sed -n 's/^fixture-server listening on .*:\([0-9]*\)$/\1/p' "${logs}/evidence-server.log")" && [[ -n "${port}" ]]; do
  kill -0 "${server}" 2>/dev/null || { cat "${logs}/evidence-server.log" >&2; exit 1; }
  sleep 0.1
done

# run_logged <log> <pattern> <command...>: only stderr lines that match reach the terminal.
run_logged() {
  local file="$1" pattern="$2"
  shift 2
  : > "${file}"
  # shellcheck disable=SC2094 # Both append; nothing reads the log here.
  "$@" >> "${file}" 2> >(tee -a "${file}" | grep -E "${pattern}" >&2)
}

# shellcheck disable=SC2329 # Called through run_logged.
build() {
  if [[ "$1" == "ios" ]]; then
    "${repo_root}/scripts/ios.sh" build
  else
    cd "${repo_root}/android"
    ../scripts/build-slot.sh gradle -- ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
  fi
}

capture() {
  local platform="$1" host=127.0.0.1 started="${SECONDS}"
  local build_log="${logs}/evidence-${platform}-build.log" capture_log="${logs}/evidence-${platform}.log"
  if ! run_logged "${build_log}" '^build-slot:|error:|^e: ' build "${platform}"; then
    log "${platform} build failed: ${build_log}"
    return 1
  fi
  log "${platform} built in $((SECONDS - started))s"

  started="${SECONDS}"
  # The emulator reaches this Mac's loopback at 10.0.2.2.
  if [[ "${platform}" == "android" ]]; then host=10.0.2.2; fi
  node "${tools}/screens.mjs" plan "${platform}" "http://${host}:${port}" "${screens[@]}" > "${work}/${platform}.json"
  if ! run_logged "${capture_log}" '^with-device:' "${repo_root}/scripts/with-device.sh" "${platform}" -- \
    "${tools}/capture-${platform}.sh" "${work}/${platform}.json" "${out}"; then
    log "${platform} capture failed: ${capture_log}"
    return 1
  fi
  log "${platform} captured in $((SECONDS - started))s"
}

export OPENCODE_DEVICE_LIMIT_MINUTES="${OPENCODE_DEVICE_LIMIT_MINUTES:-15}"
status=0
set -m
for platform in "${platforms[@]}"; do
  capture "${platform}" </dev/null &
  captures+=($!)
done
set +m
for pid in "${captures[@]}"; do wait "${pid}" || status=1; done
captures=()

node "${tools}/report.mjs" "${out}" "$(IFS=,; echo "${platforms[*]}")" "${screens[@]}" || status=1
log "done in ${SECONDS}s"
exit "${status}"
