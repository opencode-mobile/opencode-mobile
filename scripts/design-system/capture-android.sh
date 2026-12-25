#!/usr/bin/env bash
# Screenshots of DS Playground pages, one per style and mode.
#
# Usage: scripts/design-system/capture-android.sh --out <dir> [--styles a,b] [--modes light,dark] [--tall <dp>] [--rtl] <page>...
#
# A page is a catalogue id (button), foundations, components, screens, compare, compare:<catalogue id>,
# screen:<id>, screen:overlays:<overlay> or compare:screen:<id>. The screens are home, route, stats, settings, signIn,
# overlays, and the reference screens refLinear, refSpotify and refWise. Styles default to all in styles/manifest.json, modes
# to light. Files are named <dir>/android-<page>-<style>-<mode>.png, with ":" in a page written as "-". Compare pages
# are taken on a wide screen so every style fits, the chosen one first; one style is enough for them.
#
# --tall makes the screen that many dp high, so a long page fits in one picture. <page>@<dp> does it for one page.
# The device's own screen size comes back afterwards. Pages read left to right, or right to left with --rtl.
#
# Build the debug APK first, from android/:
#   ../scripts/build-slot.sh gradle -- ./gradlew :design-system-playground:assembleDebug
# The script takes the shared emulator itself and shuts it down afterwards.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
apk="${root}/android/design-system-playground/build/outputs/apk/debug/design-system-playground-debug.apk"
app="dev.opencode.designsystem.playground"

usage() {
  sed -n '4,14s/^# \{0,1\}//p' "${BASH_SOURCE[0]}" >&2
  exit 2
}

out="" styles="" modes="light" tall=0 direction=ltr on_device=0
pages=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --out | --styles | --modes | --tall)
      [[ $# -ge 2 ]] || usage
      case "$1" in
        --out) out="$2" ;;
        --styles) styles="$2" ;;
        --modes) modes="$2" ;;
        --tall) tall="$2" ;;
      esac
      shift 2
      ;;
    --rtl)
      direction=rtl
      shift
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
[[ -n "${out}" && ${#pages[@]} -gt 0 && "${tall}" =~ ^[0-9]+$ ]] || usage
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
  extra=()
  [[ "${direction}" == ltr ]] || extra+=(--rtl)
  exec "${root}/scripts/with-device.sh" android -- "${BASH_SOURCE[0]}" --on-device ${extra[@]+"${extra[@]}"} \
    --out "$(cd "${out}" && pwd)" --styles "${styles}" --modes "${modes}" --tall "${tall}" "${pages[@]}"
fi

# with-device.sh names the shared emulator here, and every adb call below obeys it. Without it adb could pick a phone.
if [[ "${ANDROID_SERIAL:-}" != emulator-* ]]; then
  echo "capture-android: not on the shared emulator (ANDROID_SERIAL is \"${ANDROID_SERIAL:-}\")" >&2
  exit 1
fi

on() { adb shell "$@" </dev/null; }

# A device that has just booted can refuse the first install or launch.
for attempt in 1 2 3; do
  if adb install -r -t "${apk}" >/dev/null 2>&1; then break; fi
  [[ "${attempt}" -lt 3 ]] || { echo "capture-android: the APK did not install" >&2; exit 1; }
  sleep 5
done
# The device setting "Force RTL layout direction" outlives the run that set it, and would mirror every picture.
device_direction() { on am get-config | grep -oE 'ld(ltr|rtl)' | head -1; }
store_direction() {
  local rtl=0
  [[ "$1" != rtl ]] || rtl=1
  [[ "$(on settings get global debug.force_rtl | tr -d '\r')" != "${rtl}" ]] || return 0
  on "settings put global debug.force_rtl ${rtl}; setprop debug.force_rtl ${rtl}"
  # Android writes settings to disk a moment later; a shutdown before that would lose this one.
  sleep 4
  on sync
}
set_direction() {
  store_direction "$1"
  if [[ "$(device_direction)" != "ld$1" ]]; then
    # The running system keeps the direction it started with.
    adb reboot
    sleep 5
    adb wait-for-device
    until [[ "$(on getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do sleep 2; done
    sleep 5
  fi
}
cleanup() {
  on "wm size reset; wm density reset"
  # The next run boots left to right again.
  store_direction ltr
}
trap cleanup EXIT
set_direction "${direction}"
if [[ "$(device_direction)" != "ld${direction}" ]]; then
  echo "capture-android: the device reads $(device_direction), not ld${direction}" >&2
  exit 1
fi
locale="$(on "getprop persist.sys.locale; getprop ro.product.locale" | tr -d '\r' | grep -m1 . || true)"
if [[ "${locale}" != en-US ]]; then
  echo "capture-android: the device's language is ${locale:-unknown}, not en-US" >&2
  exit 1
fi

on input keyevent KEYCODE_WAKEUP
on wm dismiss-keyguard >/dev/null

screen=""
# Changes the display only when it differs from the last page's.
set_screen() {
  [[ "${screen}" != "$1" ]] || return 0
  screen="$1"
  on "$1"
  sleep 1
}
phone_screen() { set_screen "wm size reset; wm density reset"; }
# 320 dpi is two pixels per dp.
sized_screen() { set_screen "wm size $(($1 * 2))x$(($2 * 2)); wm density 320"; }
columns="$(node -p 'JSON.parse(require("fs").readFileSync(process.argv[1], "utf8")).styles.length' \
  "${root}/shared/design-system/styles/manifest.json")"

# -S starts afresh, -W waits for the first frame.
launch() {
  local attempt result=""
  for attempt in 1 2 3; do
    result="$(on am start -S -W -n "${app}/.MainActivity" --es page "$1" --es style "$2" --es mode "$3" || true)"
    if [[ "${result}" == *"Status: ok"* ]]; then return 0; fi
    sleep 3
  done
  echo "capture-android: $1 in $2 did not open: ${result}" >&2
  return 1
}

for entry in "${pages[@]}"; do
  page="${entry%@*}"
  height="${tall}"
  [[ "${entry}" != *@* ]] || height="${entry##*@}"
  case "${page}" in
    compare:screen:*) sized_screen $((columns * 392)) 1010 ;; # ScreenCompare's column width.
    compare*) sized_screen $((columns * 300)) "$((height > 0 ? height : 1100))" ;; # ComparePage's column width.
    *) if [[ "${height}" -gt 0 ]]; then sized_screen 412 "${height}"; else phone_screen; fi ;;
  esac
  for style in ${styles//,/ }; do
    for mode in ${modes//,/ }; do
      launch "${page}" "${style}" "${mode}"
      # The launch animation runs past the first frame.
      sleep 1.5
      if ! on pidof "${app}" >/dev/null; then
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
