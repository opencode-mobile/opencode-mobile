#!/usr/bin/env node
// Captures library pages in a headless browser, one PNG per page, style and mode.
//   node scripts/design-system/capture-web.mjs --out <dir> [--styles a,b] [--modes light,dark] [--url <gallery>] <page>...
// A page is a catalogue id, foundations, components, compare, screens or screen:<id>.
// Starts its own gallery server on a free port unless --url names a running one. Needs Google Chrome (or CHROME_PATH).
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, readFileSync } from "node:fs";
import { createServer } from "node:net";
import { createRequire } from "node:module";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { parseArgs } from "node:util";

const root = join(dirname(fileURLToPath(import.meta.url)), "..", "..");
const PHONE = { width: 402, height: 874 }, COLUMN = 340;
const { values, positionals: pages } = parseArgs({ allowPositionals: true, options: { out: { type: "string" }, styles: { type: "string" }, modes: { type: "string", default: "light,dark" }, url: { type: "string" } } });
const fail = (message) => { console.error(message); process.exit(2); };
if (!values.out || !pages.length) fail("usage: capture-web.mjs --out <dir> [--styles a,b] [--modes light,dark] [--url <gallery>] <page>...");
const { styles: known } = JSON.parse(readFileSync(join(root, "shared/design-system/styles/manifest.json"), "utf8"));
const styles = values.styles?.split(",") ?? known, modes = values.modes.split(",");
for (const s of styles) if (!known.includes(s)) fail(`Unknown style: ${s}. Known: ${known.join(", ")}`);
for (const m of modes) if (!["light", "dark"].includes(m)) fail(`Unknown mode: ${m}`);
const chrome = process.env.CHROME_PATH ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";
if (!existsSync(chrome)) fail(`Chrome not found at ${chrome}. Set CHROME_PATH.`);
const puppeteer = createRequire(join(root, "package.json"))("puppeteer-core");

let server, base = values.url?.replace(/\/$/, "");
if (!base) {
  const port = await new Promise((ok) => { const s = createServer().listen(0, "127.0.0.1", () => { const { port } = s.address(); s.close(() => ok(port)); }); });
  server = spawn(process.execPath, [join(root, "scripts/component-gallery/serve.mjs")], { env: { ...process.env, PORT: String(port), GALLERY_STATIC: "1" }, stdio: ["ignore", "pipe", "inherit"] });
  await new Promise((ok, no) => { server.stdout.once("data", ok); server.once("exit", (code) => no(new Error(`gallery server exited with ${code}`))); });
  base = `http://127.0.0.1:${port}`;
}
const out = resolve(values.out);
mkdirSync(out, { recursive: true });
let browser;
try {
  browser = await puppeteer.launch({ headless: "new", executablePath: chrome });
  for (const name of pages) for (const style of styles) for (const mode of modes) {
    const page = await browser.newPage(), errors = [];
    page.on("pageerror", (e) => errors.push(e.message));
    // Compare needs its columns side by side; everything else is a phone.
    await page.setViewport({ ...PHONE, width: name === "compare" ? known.length * COLUMN : PHONE.width, deviceScaleFactor: 2 });
    await page.goto(`${base}/library/index.html#${new URLSearchParams({ page: name, style, mode, bare: "1" })}`, { waitUntil: "load" });
    const shown = await page.evaluate(() => new URLSearchParams(location.hash.slice(1)).get("page") === window.DSLibraryPage);
    if (errors.length || !shown) throw new Error(`${name} in ${style}: ${errors.join("; ") || "no such page"}`);
    await page.evaluate(() => document.fonts.ready);
    const file = join(out, `web-${name.replace(/[^\w-]/g, "-")}-${style}-${mode}.png`);
    await page.screenshot({ path: file, fullPage: true });
    console.log(file);
    await page.close();
  }
} finally {
  await browser?.close();
  server?.kill();
}
