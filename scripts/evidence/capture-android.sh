#!/usr/bin/env bash
# Runs ScreenEvidenceTest from the APKs Gradle built. scripts/evidence.sh calls it
# inside scripts/with-device.sh, which sets ANDROID_SERIAL and puts adb on PATH.
#
# Usage: capture-android.sh <plan.json> <output folder>
set -euo pipefail

plan="$1"
out="$2"
apks="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/android/app/build/outputs/apk"
app="dev.opencode.mobile"

demo() { adb shell am broadcast -a com.android.systemui.demo "$@" >/dev/null; }

restore() {
  demo -e command exit || true
  adb shell settings delete global animator_duration_scale >/dev/null || true
  adb shell settings delete global hide_error_dialogs >/dev/null || true
  adb shell cmd uimode night no >/dev/null || true
  # Leave nothing seeded behind; a fresh install also skips the What's new sheet.
  adb uninstall "${app}.test" >/dev/null || true
  adb uninstall "${app}" >/dev/null || true
}
trap restore EXIT

adb uninstall "${app}" >/dev/null 2>&1 || true
adb install -t "${apks}/debug/app-debug.apk"
adb install -r -t "${apks}/androidTest/debug/app-debug-androidTest.apk"

# The same quiet status bar as on iOS.
adb shell settings put global sysui_demo_allowed 1
demo -e command enter
demo -e command clock -e hhmm 0941
demo -e command notifications -e visible false
demo -e command battery -e level 100 -e plugged false
demo -e command network -e wifi show -e level 4 -e fully true

# On a busy Mac a slow System UI puts "isn't responding" over the app.
adb shell settings put global hide_error_dialogs 1

# Pulsing dots would make every image different.
adb shell settings put global animator_duration_scale 0

# am instrument exits 0 when a test fails; missing images are caught by report.mjs.
adb shell am instrument -w \
  -e class dev.opencode.mobile.evidence.ScreenEvidenceTest \
  -e evidencePlan "$(base64 < "${plan}" | tr -d '\n')" \
  "${app}.test/androidx.test.runner.AndroidJUnitRunner"
adb pull "/sdcard/Android/data/${app}/files/evidence/." "${out}/"
