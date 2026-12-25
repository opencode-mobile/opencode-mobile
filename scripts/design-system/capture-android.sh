#!/usr/bin/env bash
# Screenshots of DS Playground pages, one per style and mode.
#
# Usage: scripts/design-system/capture-android.sh --out <dir> [--styles a,b] [--modes light,dark] <page>...
#
# A page is a catalogue id (button), foundations, components, screens, compare, compare:<catalogue id> or
# screen:<id>. Styles default to all in styles/manifest.json, modes to light. Files are named
# <dir>/android-<page>-<style>-<mode>.png, with ":" in a page written as "-". Compare pages are taken on a wide
# screen so every style fits, the chosen one first.
#
# Build the debug APK first, from android/:
#   ../scripts/build-slot.sh gradle -- ./gradlew :design-system-playground:assembleDebug
# The script takes the shared emulator itself and shuts it down afterwards.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
apk="${root}/android/design-system-playground/build/outputs/apk/debug/design-system-playground-debug.apk"
app="dev.opencode.designsystem.playground"

usage() {
  sed -n '4,9s/^# \{0,1\}//p' "${BASH_SOURCE[0]}" >&2
  exit 2
}

out="" styles="" modes="light" on_device=0
pages=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --out | --styles | --modes)
      [[ $# -ge 2 ]] || usage
      case "$1" in
        --out) out="$2" ;;
        --styles) styles="$2" ;;
        --modes) modes="$2" ;;
      esac
      shift 2
      ;;
    --on-device) # Internal: this script calling itself with the emulator taken.
      on_device=1
      shift
      ;;
    -*) usage ;;
    *)
      pages+=("$1")
      shift
      ;;
  esac
done
[[ -n "${out}" && ${#pages[@]} -gt 0 ]] || usage
if [[ -z "${styles}" ]]; then
  styles="$(node -p 'JSON.parse(require("fs").readFileSync(process.argv[1], "utf8")).styles.join(",")' \
    "${root}/shared/design-system/styles/manifest.json")"
fi

if [[ "${on_device}" -eq 0 ]]; then
  if [[ ! -f "${apk}" ]]; then
    echo "capture-android: no APK at ${apk#"${root}/"}. Build :design-system-playground:assembleDebug first." >&2
    exit 1
  fi
  mkdir -p "${out}"
  exec "${root}/scripts/with-device.sh" android -- "${BASH_SOURCE[0]}" --on-device \
    --out "$(cd "${out}" && pwd)" --styles "${styles}" --modes "${modes}" "${pages[@]}"
fi

adb install -r -t "${apk}" >/dev/null
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null

phone_screen() { adb shell "wm size reset; wm density reset" </dev/null; }
# 320 dpi is two pixels per dp; a compare column is 300 dp.
wide_screen() { adb shell "wm size $((columns * 600))x2200; wm density 320" </dev/null; }
columns="$(node -p 'JSON.parse(require("fs").readFileSync(process.argv[1], "utf8")).styles.length' \
  "${root}/shared/design-system/styles/manifest.json")"
trap phone_screen EXIT

for page in "${pages[@]}"; do
  if [[ "${page}" == compare* ]]; then wide_screen; else phone_screen; fi
  for style in ${styles//,/ }; do
    for mode in ${modes//,/ }; do
      # -S starts afresh, -W waits for the first frame.
      result="$(adb shell am start -S -W -n "${app}/.MainActivity" \
        --es page "${page}" --es style "${style}" --es mode "${mode}" </dev/null)"
      if [[ "${result}" != *"Status: ok"* ]]; then
        echo "capture-android: ${page} in ${style} did not open: ${result}" >&2
        exit 1
      fi
      # The launch animation runs past the first frame.
      sleep 1.5
      if ! adb shell pidof "${app}" >/dev/null </dev/null; then
        echo "capture-android: the app crashed on ${page} in ${style}:" >&2
        adb logcat -d -b crash -t 40 >&2 </dev/null
        exit 1
      fi
      file="${out}/android-${page//:/-}-${style}-${mode}.png"
      adb exec-out screencap -p >"${file}" </dev/null
      echo "${file}"
    done
  done
done
