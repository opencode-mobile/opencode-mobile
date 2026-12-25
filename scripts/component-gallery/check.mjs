#!/usr/bin/env node
// Fails when a native gallery entry has no page, a page has no HTML component or no place in groups.js, or an HTML component has no page.
import { execFileSync } from "node:child_process";
import { readFileSync, readdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { checkLibrary } from "./library/check.mjs";

const here = dirname(fileURLToPath(import.meta.url));
execFileSync(process.execPath, [join(here, "build.mjs")], { stdio: "ignore" });
// Components only need the DOM once rendered, so anything touched at load is a stub here.
const dom = new Proxy(() => {}, { get: () => dom, apply: () => dom });
const sandbox = { document: dom, addEventListener: dom, getComputedStyle: dom };
sandbox.window = sandbox;
vm.createContext(sandbox);
const files = ["data.js", "groups.js", "kit.js", ...readdirSync(join(here, "components")).filter((f) => f.endsWith(".js")).sort().map((f) => `components/${f}`)];
for (const file of files) vm.runInContext(readFileSync(join(here, file), "utf8"), sandbox, { filename: file });
const { entries, nativeEntries } = sandbox.DS, pages = entries.map((e) => e.id), html = Object.keys(sandbox.COMPONENTS);
const missing = pages.filter((id) => !html.includes(id)), extra = html.filter((id) => !pages.includes(id));
const uncovered = nativeEntries.flatMap((n) => n.platforms.filter((os) => !entries.some((e) => e.native[os] === n.id)).map((os) => `${n.id} (${os})`));
if (missing.length) console.error(`No HTML version: ${missing.join(", ")}`);
if (extra.length) console.error(`No page for this HTML component: ${extra.join(", ")}`);
if (uncovered.length) console.error(`Native gallery entry without a page: ${uncovered.join(", ")}`);
const grouped = sandbox.GROUPS.flatMap((s) => s.groups.flatMap((g) => g.pages));
const ungrouped = pages.filter((id) => !grouped.includes(id)), stale = grouped.filter((id) => !pages.includes(id)), twice = grouped.filter((id, i) => grouped.indexOf(id) !== i);
if (ungrouped.length) console.error(`Not in groups.js: ${ungrouped.join(", ")}`);
if (stale.length) console.error(`In groups.js but not a page: ${stale.join(", ")}`);
if (twice.length) console.error(`Twice in groups.js: ${twice.join(", ")}`);
if (missing.length || extra.length || uncovered.length || ungrouped.length || stale.length || twice.length) process.exit(1);
console.log(`Gallery coverage OK: ${html.length} pages cover ${nativeEntries.length} native gallery entries.`);

const library = checkLibrary();
if (library.errors.length) { console.error(library.errors.join("\n")); process.exit(1); }
console.log(library.summary);
