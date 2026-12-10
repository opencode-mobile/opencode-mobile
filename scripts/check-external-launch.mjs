#!/usr/bin/env node
// Fails when app code hands something to the system (a link, a settings screen, a share sheet, a picker) without going
// through the guarded launcher (#1229). A device with no app for the hand-off (no browser, a restricted
// profile) otherwise crashes the app on Android, or does nothing at all on iOS.
//
// What to use instead:
//   Android (OpenCode Mobile)  LocalExternalOpener.current.open(ExternalTarget.…)
//                              rememberGuardedLauncher(contract) { … } for a picker, a save dialog, a permission prompt
//   Android (Hex Code)         LocalHexExternalOpener.current.open(ExternalTarget.…)
//                              rememberHexGuardedLauncher(contract) { … }
//   iOS (both apps)            @Environment(\.externalOpener) and request(.web(url)), .appSettings or .notificationSettings;
//                              `openURL(url)` from the environment also goes through the opener
//
// Each language has its own rules and its own short list of files that may break them (the launcher itself).
// Comments are not checked. Tests are not checked: they throw these exceptions on purpose.
//
// Usage: node scripts/check-external-launch.mjs

import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import { dirname, join, relative } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

// No dependencies, so the check runs in a checkout with nothing installed.
const REPO_ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");

const KOTLIN_LAUNCHER = "android/opencode-kit/src/main/java/dev/opencode/mobile/platform/ExternalLauncher.kt";
const KOTLIN_OPENER = "android/app/src/main/java/dev/opencode/mobile/platform/ExternalOpener.kt";
const KOTLIN_GUARDED_LAUNCHER = "android/app/src/main/java/dev/opencode/mobile/platform/GuardedLauncher.kt";
const HEX_GUARDED_LAUNCHER = "android/hexcode/src/main/java/dev/opencode/hexcode/app/HexGuardedLauncher.kt";
const SWIFT_OPENER_HOST = "ios/OpenCode Mobile/OpenCode Mobile/UI/Shared/ExternalOpenerHost.swift";
const HEX_SWIFT_OPENER = "ios/OpenCode Mobile/Hex Code/App/HexExternalOpener.swift";
const SWIFT_MARKDOWN = "ios/OpenCode Mobile/OpenCode Mobile/Components/Chat/OpenCodeRenderedMarkdown.swift";
const HEX_CHUNK = "ios/OpenCode Mobile/Hex Code/DesignSystem/Components/HexChunk.swift";

/**
 * Per language: where its sources are, what is not allowed, and which files may do it anyway.
 * `allow` maps a repository path to the rule ids that file may break, with the reason next to it.
 */
export const LANGUAGES = {
  kotlin: {
    extension: ".kt",
    roots: ["android/app/src", "android/hexcode/src", "android/opencode-kit/src"],
    skipDirs: ["build", "test", "androidTest"],
    rules: [
      { id: "startActivity", pattern: /\bstartActivit(?:y|ies|yForResult)\s*\(/, hint: "open it with the external opener" },
      { id: "createChooser", pattern: /\bIntent\s*\.\s*createChooser\s*\(/, hint: "open ExternalTarget.Share with the external opener" },
      { id: "LocalUriHandler", pattern: /\bLocalUriHandler\b/, hint: "open ExternalTarget.Web with the external opener" },
      { id: "openUri", pattern: /\.\s*openUri\s*\(/, hint: "open ExternalTarget.Web with the external opener" },
      {
        id: "rememberLauncherForActivityResult",
        pattern: /\brememberLauncherForActivityResult\b/,
        hint: "use rememberGuardedLauncher (rememberHexGuardedLauncher in Hex Code), also for a permission prompt",
      },
      {
        id: "ActivityNotFoundException",
        pattern: /\bActivityNotFoundException\b/,
        hint: "the launcher catches it and returns a result; use the result",
      },
    ],
    allow: {
      [KOTLIN_LAUNCHER]: ["startActivity", "createChooser", "ActivityNotFoundException"], // the launcher itself
      [KOTLIN_OPENER]: ["LocalUriHandler"], // routes Compose's link taps to the opener
      [KOTLIN_GUARDED_LAUNCHER]: ["rememberLauncherForActivityResult"], // the guarded launcher wraps it
      [HEX_GUARDED_LAUNCHER]: ["rememberLauncherForActivityResult"], // Hex Code's guarded launcher wraps it
    },
  },
  swift: {
    extension: ".swift",
    roots: [
      "ios/OpenCode Mobile/OpenCode Mobile",
      "ios/OpenCode Mobile/OpenCode Mobile Notifications",
      "ios/OpenCode Mobile/Hex Code",
      "ios/OpenCodeKit/Sources",
    ],
    skipDirs: ["build", ".build"],
    rules: [
      {
        id: "UIApplicationOpen",
        pattern: /\bUIApplication\s*\.\s*shared\s*\.\s*open\s*\(/,
        hint: "use @Environment(\\.externalOpener) and request(.web(url)), .appSettings or .notificationSettings",
      },
      {
        id: "OpenURLAction",
        pattern: /\bOpenURLAction\s*(?:\{|\(\s*handler\s*:)/,
        hint: "the root .externalOpener(_:) already routes \\.openURL through the opener; use @Environment(\\.externalOpener)",
      },
    ],
    allow: {
      [SWIFT_OPENER_HOST]: ["UIApplicationOpen", "OpenURLAction"], // the app's opener and its \.openURL override
      [HEX_SWIFT_OPENER]: ["UIApplicationOpen", "OpenURLAction"], // Hex Code's opener, the same two
      [SWIFT_MARKDOWN]: ["OpenURLAction"], // keeps markdown links to web pages, then hands them to the opener
      [HEX_CHUNK]: ["OpenURLAction"], // a chunk's own link becomes a tap; any other link goes on to the opener
    },
  },
};

/**
 * The source with every comment blanked out, line breaks kept, so a rule never matches prose and line numbers stay
 * right. Strings are left alone: a `//` inside one (a URL) is not a comment.
 */
export function withoutComments(source) {
  let out = "";
  let i = 0;
  while (i < source.length) {
    const two = source.slice(i, i + 2);
    const char = source[i];
    if (char === '"') {
      const triple = source.startsWith('"""', i);
      const quote = triple ? '"""' : '"';
      let end = i + quote.length;
      while (end < source.length && !source.startsWith(quote, end)) {
        if (!triple && source[end] === "\\") end += 1;
        if (!triple && source[end] === "\n") break;
        end += 1;
      }
      end = Math.min(source.length, end + quote.length);
      out += source.slice(i, end);
      i = end;
    } else if (two === "//") {
      let end = source.indexOf("\n", i);
      if (end === -1) end = source.length;
      out += " ".repeat(end - i);
      i = end;
    } else if (two === "/*") {
      // Kotlin and Swift block comments nest.
      let depth = 1;
      let end = i + 2;
      while (end < source.length && depth > 0) {
        if (source.startsWith("/*", end)) {
          depth += 1;
          end += 2;
        } else if (source.startsWith("*/", end)) {
          depth -= 1;
          end += 2;
        } else {
          end += 1;
        }
      }
      out += source.slice(i, end).replace(/[^\n]/g, " ");
      i = end;
    } else {
      out += char;
      i += 1;
    }
  }
  return out;
}

/** The problems in one file: `{ path, line, rule, hint }` for each line that breaks a rule the file is not allowed. */
export function problemsIn(path, source, language) {
  const allowed = new Set(language.allow[path] ?? []);
  const rules = language.rules.filter((rule) => !allowed.has(rule.id));
  if (rules.length === 0) return [];
  const problems = [];
  withoutComments(source)
    .split("\n")
    .forEach((text, index) => {
      for (const rule of rules) {
        if (rule.pattern.test(text)) problems.push({ path, line: index + 1, rule: rule.id, hint: rule.hint });
      }
    });
  return problems;
}

/** Allowlist entries that no longer do what they are allowed to: `{ path, rule }`. A stale entry hides the next mistake. */
export function staleAllowances(sources, language) {
  const stale = [];
  for (const [path, ids] of Object.entries(language.allow)) {
    const source = sources.get(path);
    const text = source === undefined ? "" : withoutComments(source);
    for (const id of ids) {
      const rule = language.rules.find((candidate) => candidate.id === id);
      if (!rule || !rule.pattern.test(text)) stale.push({ path, rule: id });
    }
  }
  return stale;
}

function files(dir, language) {
  if (!existsSync(dir)) return [];
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) return language.skipDirs.includes(name) ? [] : files(path, language);
    return name.endsWith(language.extension) ? [path] : [];
  });
}

function main() {
  const lines = [];
  let checked = 0;
  for (const [name, language] of Object.entries(LANGUAGES)) {
    if (language.rules.length === 0) continue;
    const sources = new Map();
    for (const root of language.roots) {
      for (const file of files(join(REPO_ROOT, root), language)) {
        sources.set(relative(REPO_ROOT, file).split("\\").join("/"), readFileSync(file, "utf8"));
      }
    }
    checked += sources.size;
    for (const [path, source] of sources) {
      for (const p of problemsIn(path, source, language)) lines.push(`${p.path}:${p.line} ${p.rule}: ${p.hint}`);
    }
    for (const s of staleAllowances(sources, language)) {
      lines.push(`${s.path} is allowed ${s.rule} (${name}) but no longer uses it; remove the entry from scripts/check-external-launch.mjs`);
    }
  }
  if (lines.length > 0) {
    console.error(`External launch check failed (${lines.length}):`);
    for (const line of lines) console.error(`  - ${line}`);
    console.error("Every hand-off to the system goes through the guarded launcher; see the top of scripts/check-external-launch.mjs.");
    process.exit(1);
  }
  console.log(`External launch check passed: ${checked} files, no unguarded hand-off to the system.`);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) main();
