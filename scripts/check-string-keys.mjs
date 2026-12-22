#!/usr/bin/env node
// Checks that Android and iOS app text use the same structured keys.
//
// Sources:
//   Android  android/app/src/main/res/values/strings.xml   (<string> and <plurals> names)
//   iOS      ios/OpenCode Mobile/OpenCode Mobile/Localizable.xcstrings   (catalog keys)
//
// Key rule:
//   An iOS structured key is lowercase dot-separated segments, for example
//   `servers.remove_dialog.title`. It must match
//     /^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$/
//   Its Android name is the same key with every `.` replaced by `_`:
//     servers.remove_dialog.title  <=>  servers_remove_dialog_title
//   Catalog keys that are not structured (English text that Xcode extracted from
//   `Text("…")`) are ignored.
//
// Checks (any failure exits 1):
//   - every Android name has an iOS structured key, unless it is in ANDROID_ONLY
//   - every iOS structured key has an Android name, unless it is in IOS_ONLY
//   - no two iOS keys map to the same Android name
//   - a key is a plural on both platforms or on neither
//   - both English values have the same number of placeholders
//     (Android %s %d %1$s …; iOS %@ %lld %d %1$@ …; %% is not a placeholder)
//   - every iOS structured key has an English value, so the UI never shows the raw key
//   - every key OpenCodeKit (ios/OpenCodeKit, shared with Hex Code) writes in code with
//     String(localized: "key", defaultValue: …) or LocalizedStringResource("key", …) is in
//     OpenCode Mobile's catalog: the package looks its text up in the app's main bundle
//
// Hex Code (reported, not failing, while its keys settle):
//   Android  android/hexcode/src/main/res/values/strings.xml
//   iOS      ios/OpenCode Mobile/Hex Code/**/*.swift   (LocalizedStringResource("key", defaultValue: …) and
//            String(localized: "key", defaultValue: …); Hex Code keeps its text in code)
//            ios/OpenCode Mobile/Hex Code/Localizable.xcstrings
//   Hex Code has its own UI and strings; it shares none with OpenCode Mobile.
//   `--strict-hexcode` makes a Hex Code mismatch fail too.
//
// Usage: node scripts/check-string-keys.mjs [--strict-hexcode]

import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const REPO_ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
const ANDROID_STRINGS = [join(REPO_ROOT, "android/app/src/main/res/values/strings.xml")];
const IOS_CATALOG = join(REPO_ROOT, "ios/OpenCode Mobile/OpenCode Mobile/Localizable.xcstrings");
const HEX_ANDROID_STRINGS = [join(REPO_ROOT, "android/hexcode/src/main/res/values/strings.xml")];
const HEX_IOS_SOURCES = join(REPO_ROOT, "ios/OpenCode Mobile/Hex Code");
const HEX_IOS_CATALOG = join(HEX_IOS_SOURCES, "Localizable.xcstrings");
const KIT_IOS_SOURCES = join(REPO_ROOT, "ios/OpenCodeKit/Sources");

/** Hex Code's Android-only resources. */
const HEX_ANDROID_ONLY = new Set([
  "app_name", // launcher label; iOS uses CFBundleDisplayName
]);

const STRUCTURED_KEY = /^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$/;

/** Android-only resources: platform plumbing with no iOS screen text. */
const ANDROID_ONLY = new Set([
  "app_name", // launcher label; iOS uses CFBundleDisplayName
  "file_viewer_save_to_device", // Android saves through the system document picker; iOS names the Files app (file_viewer.save_to_files)
  "file_viewer_save_failed", // Android writes the picked document itself; the iOS Files picker writes and reports its own errors
  "session_chat_copy_too_long", // Android caps a clip below its ~1 MB Binder limit (#1223); iOS copies any length
  "session_chat_send_timed_out", // Android times out a queued send; iOS refuses it while offline (session_chat.send_failed_offline)
  "dictation_microphone_failed", // Android SpeechRecognizer error; iOS shows the system error
  "dictation_busy", // Android SpeechRecognizer error; iOS shows the system error
  "push_channel_needs_you", // Android notification channel name (#1171); iOS has no channels
  "push_channel_needs_you_description", // Android notification channel description (#1171)
  "push_channel_finished", // Android notification channel name (#1171)
  "push_channel_finished_description", // Android notification channel description (#1171)
  "push_public_needs_you", // Android lock-screen public version of a notification (#1171); iOS hides previews itself
  "push_public_activity", // Android lock-screen public version of a notification (#1171)
  "external_open_no_app_action", // Android share sheets and pickers can find no app (#1229); the iOS share sheet and pickers are part of the system
  "external_open_link_blocked", // Android reports a launch the system refused (#1229); iOS only knows whether a link opened
  "session_chat_image_share_chooser_title", // Android share sheets take a title (#1229); the iOS share sheet has none
]);

/** iOS-only catalog keys, by iOS key. */
const IOS_ONLY = new Set([
  "file_viewer.save_to_files", // iOS names the Files app; Android says Save to device (file_viewer_save_to_device)
  "server_health.error_log_date_time", // iOS joins date and time itself; Android's DateUtils formats both
  "attachment.error.invalid_data", // iOS validates a loaded data: URL against its type; Android builds its own
  "session_chat.send_stalled", // iOS-only stalled-upload snackbar with Retry (#1002); Android has no stall watch yet
  "session_chat.send_failed_offline", // iOS refuses a send while the connection is not live; Android times the send out instead
  "session_chat.server_changed", // iOS pins a send to its server; Android has no pinned-connection check
  "language.relaunch_notice", // iOS applies an app's language at launch; Android switches the running app
  "speech_models.setting_up", // Core ML compiles a speech model on first load (#1347); Android's models load at once
  "speech_models.note.first_setup", // Note on the iPhone-only Parakeet Redux model (#1347)
  "speech_models.download_failed_named", // iOS announces a failed speech model download (#1347); Android's card notice is announced already
]);

const ANDROID_PLACEHOLDER = /%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfxXoeEgGc]/g;
const IOS_PLACEHOLDER = /%(?:\d+\$)?[-#+ 0]*\d*(?:\.\d+)?(?:@|lld|llu|ld|lu|d|i|u|f|e|g|x|X|c|s)/g;

function placeholderCount(value, pattern) {
  return (value.replaceAll("%%", "").match(pattern) ?? []).length;
}

function decodeXml(text) {
  return text
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replaceAll("&lt;", "<")
    .replaceAll("&gt;", ">")
    .replaceAll("&quot;", '"')
    .replaceAll("&apos;", "'")
    .replaceAll("&amp;", "&");
}

function readAndroid(files = ANDROID_STRINGS) {
  const xml = files
    .map((file) => readFileSync(file, "utf8"))
    .join("\n")
    .replace(/<!--[\s\S]*?-->/g, "");
  const entries = new Map();
  for (const m of xml.matchAll(/<string\s+[^>]*name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) {
    entries.set(m[1], { plural: false, values: [decodeXml(m[2])] });
  }
  for (const m of xml.matchAll(/<plurals\s+[^>]*name="([^"]+)"[^>]*>([\s\S]*?)<\/plurals>/g)) {
    const values = [...m[2].matchAll(/<item\s+quantity="[^"]+"\s*>([\s\S]*?)<\/item>/g)].map((i) => decodeXml(i[1]));
    entries.set(m[1], { plural: true, values });
  }
  return entries;
}

function readIos(path = IOS_CATALOG) {
  const catalog = JSON.parse(readFileSync(path, "utf8"));
  const sourceLanguage = catalog.sourceLanguage ?? "en";
  const entries = new Map();
  for (const [key, entry] of Object.entries(catalog.strings ?? {})) {
    if (!STRUCTURED_KEY.test(key)) continue;
    const english = entry.localizations?.[sourceLanguage];
    const plural = english?.variations?.plural;
    if (plural) {
      const values = Object.values(plural)
        .map((v) => v.stringUnit?.value)
        .filter((v) => typeof v === "string");
      entries.set(key, { plural: true, values });
    } else {
      const value = english?.stringUnit?.value;
      entries.set(key, { plural: false, values: typeof value === "string" ? [value] : [] });
    }
  }
  return entries;
}

function main() {
  const android = readAndroid();
  const ios = readIos();
  const errors = [];

  const iosByAndroidName = new Map();
  for (const key of ios.keys()) {
    const name = key.replaceAll(".", "_");
    if (iosByAndroidName.has(name)) {
      errors.push(`iOS keys "${iosByAndroidName.get(name)}" and "${key}" both map to Android "${name}"`);
    }
    iosByAndroidName.set(name, key);
  }

  for (const key of readIosSourceKeys(KIT_IOS_SOURCES).keys()) {
    if (!ios.has(key)) errors.push(`OpenCodeKit uses "${key}", which OpenCode Mobile's Localizable.xcstrings lacks`);
  }

  for (const name of android.keys()) {
    if (ANDROID_ONLY.has(name)) continue;
    if (!iosByAndroidName.has(name)) {
      errors.push(`Android "${name}" has no iOS key (expected a dotted form such as "${name.replace("_", ".")}")`);
    }
  }

  for (const [key, entry] of ios) {
    if (entry.values.length === 0) {
      errors.push(`iOS "${key}" has no English value`);
    }
    if (IOS_ONLY.has(key)) continue;
    const name = key.replaceAll(".", "_");
    const other = android.get(name);
    if (!other) {
      errors.push(`iOS "${key}" has no Android resource "${name}"`);
      continue;
    }
    if (entry.plural !== other.plural) {
      errors.push(`"${key}" is a plural on ${entry.plural ? "iOS" : "Android"} only`);
    }
    const iosCounts = new Set(entry.values.map((v) => placeholderCount(v, IOS_PLACEHOLDER)));
    const androidCounts = new Set(other.values.map((v) => placeholderCount(v, ANDROID_PLACEHOLDER)));
    const iosMax = Math.max(0, ...iosCounts);
    const androidMax = Math.max(0, ...androidCounts);
    if (iosMax !== androidMax) {
      errors.push(`"${key}" has ${iosMax} placeholder(s) on iOS and ${androidMax} on Android`);
    }
  }

  const shared = [...ios.keys()].filter((k) => android.has(k.replaceAll(".", "_"))).length;
  if (errors.length > 0) {
    console.error(`String key parity failed (${errors.length}):`);
    for (const e of errors) console.error(`  - ${e}`);
    console.error("\nAdd the key on both platforms (iOS `area.name`, Android `area_name`),");
    console.error("or list a platform-only key in ANDROID_ONLY / IOS_ONLY in scripts/check-string-keys.mjs.");
    process.exit(1);
  }
  console.log(`String keys match: ${shared} shared, ${android.size} Android, ${ios.size} iOS structured.`);
}

/** Swift sources under [dir]. */
function swiftFiles(dir) {
  if (!existsSync(dir)) return [];
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) return swiftFiles(path);
    return name.endsWith(".swift") ? [path] : [];
  });
}

/** Keys Swift code under [dir] writes in code, with their default English text; `\(…)` interpolations count as placeholders. */
function readIosSourceKeys(dir) {
  const entries = new Map();
  const pattern =
    /(?:LocalizedStringResource\(|String\(\s*localized:)\s*"([a-z][a-z0-9_.]*)"\s*,\s*defaultValue:\s*"((?:[^"\\]|\\\([^)]*\)|\\.)*)"/g;
  for (const file of swiftFiles(dir)) {
    for (const m of readFileSync(file, "utf8").matchAll(pattern)) {
      if (!STRUCTURED_KEY.test(m[1])) continue;
      const interpolations = (m[2].match(/\\\(/g) ?? []).length;
      entries.set(m[1], { plural: false, values: [m[2]], interpolations });
    }
  }
  return entries;
}

/** Hex Code's pair: Android hexcode resources against the keys Hex Code iOS uses. Reports; fails only when strict. */
function checkHexCode(strict) {
  if (!existsSync(HEX_ANDROID_STRINGS[0])) return;
  const android = readAndroid(HEX_ANDROID_STRINGS);
  const ios = readIosSourceKeys(HEX_IOS_SOURCES);
  if (existsSync(HEX_IOS_CATALOG)) {
    for (const [key, entry] of readIos(HEX_IOS_CATALOG)) if (!ios.has(key)) ios.set(key, entry);
  }
  const problems = [];
  for (const name of android.keys()) {
    if (HEX_ANDROID_ONLY.has(name)) continue;
    const key = [...ios.keys()].find((k) => k.replaceAll(".", "_") === name);
    if (!key) problems.push(`Android "${name}" has no Hex Code iOS key`);
  }
  for (const [key, entry] of ios) {
    const name = key.replaceAll(".", "_");
    const other = android.get(name);
    if (!other) {
      problems.push(`iOS "${key}" has no Android resource "${name}"`);
      continue;
    }
    const iosCount = entry.interpolations ?? Math.max(0, ...entry.values.map((v) => placeholderCount(v, IOS_PLACEHOLDER)));
    const androidCount = Math.max(0, ...other.values.map((v) => placeholderCount(v, ANDROID_PLACEHOLDER)));
    if (iosCount !== androidCount) {
      problems.push(`"${key}" has ${iosCount} placeholder(s) on iOS and ${androidCount} on Android`);
    }
  }
  if (problems.length === 0) {
    console.log(`Hex Code string keys match: ${android.size} Android, ${ios.size} iOS.`);
    return;
  }
  const report = strict ? console.error : console.warn;
  report(`Hex Code string key differences (${problems.length}):`);
  for (const p of problems.sort()) report(`  - ${p}`);
  if (strict) process.exit(1);
}

main();
checkHexCode(process.argv.includes("--strict-hexcode"));
