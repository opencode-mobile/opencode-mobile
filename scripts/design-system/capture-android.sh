#!/usr/bin/env bash
# Screenshots of DS Playground pages, one per style and mode.
#
# Usage: scripts/design-system/capture-android.sh --out <dir> [--styles a,b] [--modes light,dark] [--tall <dp>] [--width <dp>]
#          [--size phone|wide] [--rtl] [--contrast] [--controls] [--keyboard] <page>...
#
# A page is a catalogue id (button), foundations, components, screens, compare, compare:<catalogue id>,
# screen:<id>, screen:<id>:<overlay> or compare:screen:<id>. The screens are home, route, stats, guide, walks, plan, settings,
# offline, photos, verify, saved, signIn, overlays, and the reference screens refLinear, refLinearReviews, refLinearIssues, refLinearInbox, refSpotify,
# refSpotifySearch, refSpotifyHome, refWise, refWiseRecipients, refWiseHome, refWiseCurrency, refWiseInterest, refLinearHome
# and refHex. The overlays are
# home:newRoute, home:saved, stats:streak, offline:map, photos:viewer, saved:menu, refLinearInbox:newIssue and those of the screen overlays.
#
# Styles default to all in styles/manifest.json, modes to light. Files are named <dir>/android-<page>-<style>-<mode>.png, with
# ":" in a page written as "-". Compare pages are taken on a wide screen so every style fits; one style is enough for them.
# --width takes them as wide as a phone or tablet of that many dp instead.
#
# A sample screen is taken alone. With --controls the playground's own bar is above it, as in the app. The keyboard that opens
# with a form is put away first; --keyboard leaves it there.
#
# --size wide takes the wide form of a sample screen that has one, in a window of 1194 by 834 dp, and adds -wide to the file's
# name after the page. It fails for any other page. --size phone is the default.
#
# --tall makes the screen that many dp high, so a long page fits in one picture. <page>@<dp> does it for one page.
# The device's own screen size comes back afterwards. Pages read left to right, or right to left with --rtl.
#
# --contrast turns the system's contrast up, which draws glass solid (Android 14 and later), and adds -contrast to the file's name
# after the page.
#
# The status bar shows 09:41, full signal and a full battery, and nothing else (System UI demo mode).
#
# Build the debug APK first, from android/:
#   ../scripts/build-slot.sh gradle -- ./gradlew :design-system-playground:assembleDebug
# The script takes the shared emulator itself and shuts it down afterwards.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
apk="${root}/android/design-system-playground/build/outputs/apk/debug/design-system-playground-debug.apk"
app="dev.opencode.designsystem.playground"

usage() {
  sed -n '4,28s/^# \{0,1\}//p' "${BASH_SOURCE[0]}" >&2
  exit 2
}

out="" styles="" modes="light" tall=0 width=0 size=phone bare=true keyboard=false direction=ltr contrast=false on_device=0
pages=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --out | --styles | --modes | --tall | --width | --size)
      [[ $# -ge 2 ]] || usage
      case "$1" in
        --out) out="$2" ;;
        --styles) styles="$2" ;;
        --modes) modes="$2" ;;
        --tall) tall="$2" ;;
        --width) width="$2" ;;
        --size) size="$2" ;;
      esac
      shift 2
      ;;
    --rtl)
      direction=rtl
      shift
      ;;
    --contrast)
      contrast=true
      shift
      ;;
    --controls)
      bare=false
      shift
      ;;
    --keyboard)
      keyboard=true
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
[[ -n "${out}" && ${#pages[@]} -gt 0 && "${tall}" =~ ^[0-9]+$ && "${width}" =~ ^[0-9]+$ && "${size}" =~ ^(phone|wide)$ ]] || usage
if [[ "${size}" == wide ]]; then
  # The screens say themselves which of them have a wide form.
  screens="${root}/android/design-system-playground/src/main/java/dev/opencode/designsystem/playground/screens/Screens.kt"
  for page in "${pages[@]}"; do
    id="${page#screen:}"
    if ! node -e '
      const [file, page, id] = process.argv.slice(1), code = require("fs").readFileSync(file, "utf8");
      const own = code.split(/(?=SampleScreen\()/).find((x) => /^SampleScreen\(\s*"(\w+)"/.exec(x)?.[1] === id);
      process.exit(page.startsWith("screen:") && /wide = true/.test(own ?? "") ? 0 : 1);
    ' "${screens}" "${page%@*}" "${id%%[:@]*}"; then
      echo "capture-android: ${page} has no wide form" >&2
      exit 1
    fi
  done
fi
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
  [[ "${bare}" == true ]] || extra+=(--controls)
  [[ "${keyboard}" == false ]] || extra+=(--keyboard)
  [[ "${contrast}" == false ]] || extra+=(--contrast)
  exec "${root}/scripts/with-device.sh" android -- "${BASH_SOURCE[0]}" --on-device ${extra[@]+"${extra[@]}"} \
    --out "$(cd "${out}" && pwd)" --styles "${styles}" --modes "${modes}" --tall "${tall}" --width "${width}" --size "${size}" "${pages[@]}"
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
demo() { on am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
# The same status bar in every picture.
clean_status_bar() {
  on settings put global sysui_demo_allowed 1
  # Demo mode leaves the icons of real notifications, such as "Set a screen lock".
  on cmd statusbar send-disable-flag notification-icons
  demo enter
  demo clock -e hhmm 0941
  demo battery -e level 100 -e plugged false -e powersave false
  # Without "fully" the bars get an exclamation mark, and without a slot the signal shows 3G.
  demo network -e wifi show -e level 4 -e fully true
  demo network -e mobile show -e slot 0 -e level 4 -e fully true -e datatype not
  demo notifications -e visible false
  demo status -e volume hide -e zen hide -e mute hide -e alarm hide -e location hide -e bluetooth hide -e sync hide \
    -e tty hide -e eri hide -e speakerphone hide -e managed_profile hide -e cast hide -e hotspot hide
  # The icons that go fade out.
  sleep 2
}
cleanup() {
  # One step that fails must not keep the next from running.
  demo exit || true
  on settings delete global sysui_demo_allowed >/dev/null || true
  on cmd statusbar send-disable-flag none || true
  on settings delete global hide_error_dialogs >/dev/null || true
  on settings delete secure contrast_level >/dev/null || true
  on "wm size reset; wm density reset" || true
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
# The launcher can crash on a very long screen, and its dialog would dim the page.
on settings put global hide_error_dialogs 1
if [[ "${contrast}" == true ]]; then
  on settings put secure contrast_level 1.0
else
  on settings delete secure contrast_level >/dev/null
fi

screen=""
# Changes the display only when it differs from the last page's.
set_screen() {
  [[ "${screen}" != "$1" ]] || return 0
  screen="$1"
  # A new display size builds the status bar again. In demo mode it would then show every icon twice.
  demo exit
  sleep 1
  on "$1"
  sleep 4
  clean_status_bar
}
phone_screen() { set_screen "wm size reset; wm density reset"; }
# Android cuts a forced size off at three times the screen's own, without a word.
longest=$((3 * $(on wm size | tr -d '\r' | sed -n 's/^Physical size: [0-9]*x//p')))
# 320 dpi is two pixels per dp. A page too long for that gets fewer pixels.
sized_screen() {
  local dpi=$((longest * 160 / $2))
  [[ "${dpi}" -lt 320 ]] || dpi=320
  set_screen "wm size $(($1 * dpi / 160))x$(($2 * dpi / 160)); wm density ${dpi}"
}
# Back only puts the keyboard away while there is one.
hide_keyboard() {
  [[ "$(on dumpsys input_method)" == *"mInputShown=true"* ]] || return 0
  on input keyevent KEYCODE_BACK
  sleep 1
}
columns="$(node -p 'JSON.parse(require("fs").readFileSync(process.argv[1], "utf8")).styles.length' \
  "${root}/shared/design-system/styles/manifest.json")"

# Room for every style side by side.
wide_screen() {
  case "${page}" in
    compare:screen:*) sized_screen $((columns * 392)) 1010 ;; # ScreenCompare's column width.
    *) sized_screen $((columns * 300)) "$((height > 0 ? height : 1100))" ;; # ComparePage's column width.
  esac
}

# -S starts afresh, -W waits for the first frame.
launch() {
  local attempt result=""
  for attempt in 1 2 3; do
    result="$(on am start -S -W -n "${app}/.MainActivity" --es page "$1" --es style "$2" --es mode "$3" --ez bare "${bare}" || true)"
    if [[ "${result}" == *"Status: ok"* ]]; then return 0; fi
    sleep 3
  done
  echo "capture-android: $1 in $2 did not open: ${result}" >&2
  return 1
}

suffix=""
[[ "${size}" == phone ]] || suffix="-wide"
[[ "${contrast}" == false ]] || suffix+="-contrast"
for entry in "${pages[@]}"; do
  page="${entry%@*}"
  height="${tall}"
  [[ "${entry}" != *@* ]] || height="${entry##*@}"
  case "${page}" in
    compare*) if [[ "${width}" -gt 0 ]]; then sized_screen "${width}" "$((height > 0 ? height : 915))"; else wide_screen; fi ;;
    *) if [[ "${size}" == wide ]]; then sized_screen 1194 "$((height > 0 ? height : 834))"; elif [[ "${height}" -gt 0 ]]; then sized_screen 412 "${height}"; else phone_screen; fi ;;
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
      [[ "${keyboard}" == true ]] || hide_keyboard
      file="${out}/android-${page//:/-}${suffix}-${style}-${mode}.png"
      adb exec-out screencap -p >"${file}" </dev/null
      echo "${file}"
    done
  done
done
