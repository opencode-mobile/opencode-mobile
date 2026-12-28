#!/usr/bin/env node
// Captures library pages in a headless browser, one PNG per page, style and mode.
//   node scripts/design-system/capture-web.mjs --out <dir> [--styles a,b] [--modes light,dark] [--pair a,b] [--width <px>] [--only <id>] [--view <overlay>] [--full] [--rtl] [--text <percent>] [--size phone|wide] [--chrome] [--url <gallery>] <page>...
// A page is a catalogue id, foundations, components, compare, screens, screens:<group>, screen:<id> or screens-compare:<id>.
// --width sets the page width (default: a phone); compare and screens-compare default to one that has A and B side by side. Compare under 700 wide and screens-compare under 900 show A only, or B with --side b.
// Each style of --styles is A once, with the next one of the list as B. --pair names both, for one image of these two.
// --chrome keeps the gallery's own bars, which captures leave out.
// --only narrows compare to one component: every variant and state of it, in both styles, in one image.
// --view picks the overlay of the overlays screen, or opens one that a tap opens on another screen ("newRoute" on screen:home). --full draws a screen at its whole length instead of one phone height.
// --rtl mirrors the page. --text sets the text size: 130, 160 or 200.
// --size wide draws the wide form of a screen that has one, 1194 by 834, or as wide as --width says; --size phone its phone form. Default: phone.
// Starts its own gallery server on a free port unless --url names a running one. Needs Google Chrome (or CHROME_PATH).
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { createServer } from "node:net";
import { createRequire } from "node:module";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { parseArgs } from "node:util";
import { crc32, deflateSync, inflateSync } from "node:zlib";

const root = join(dirname(fileURLToPath(import.meta.url)), "..", "..");
const PHONE = { width: 402, height: 874 }, WIDE = { width: 1194, height: 834 }, HALF = { compare: 402, phone: 450, wide: 1250 };
const { values, positionals: pages } = parseArgs({ allowPositionals: true, options: { out: { type: "string" }, styles: { type: "string" }, modes: { type: "string", default: "light,dark" }, url: { type: "string" }, width: { type: "string" }, only: { type: "string" }, view: { type: "string" }, full: { type: "boolean" }, rtl: { type: "boolean" }, text: { type: "string" }, side: { type: "string" }, pair: { type: "string" }, chrome: { type: "boolean" }, size: { type: "string", default: "phone" } } });
const fail = (message) => { console.error(message); process.exit(2); };
if (!values.out || !pages.length) fail("usage: capture-web.mjs --out <dir> [--styles a,b] [--modes light,dark] [--pair a,b] [--width <px>] [--only <id>] [--view <overlay>] [--full] [--rtl] [--text <percent>] [--size phone|wide] [--url <gallery>] <page>...");
const { styles: known } = JSON.parse(readFileSync(join(root, "shared/design-system/styles/manifest.json"), "utf8"));
const pair = values.pair?.split(","), styles = pair ? pair.slice(0, 1) : values.styles?.split(",") ?? known, modes = values.modes.split(",");
for (const s of [...styles, ...(pair ?? [])]) if (!known.includes(s)) fail(`Unknown style: ${s}. Known: ${known.join(", ")}`);
const groups = new Set(JSON.parse(readFileSync(join(root, "shared/design-system/screens.json"), "utf8")).screens.map((s) => s.group));
for (const p of pages) if (p.startsWith("screens:") && !groups.has(p.slice(8))) fail(`No such group of screens: ${p.slice(8)}. Known: ${[...groups].join(", ")}`);
for (const m of modes) if (!["light", "dark"].includes(m)) fail(`Unknown mode: ${m}`);
if (values.width && !(/^\d+$/.test(values.width) && +values.width > 0)) fail(`--width takes a number of pixels, got ${values.width}`);
if (pair && (pair.length !== 2 || pair[0] === pair[1] || values.styles || !pages.every((p) => p.startsWith("compare") || p.startsWith("screens-compare")))) fail("--pair takes two different styles, for compare and screens-compare, without --styles");
if (values.only && !pages.includes("compare")) fail("--only works with the compare page");
if (values.text && !["130", "160", "200"].includes(values.text)) fail(`--text takes 130, 160 or 200, got ${values.text}`);
if (!["phone", "wide"].includes(values.size)) fail(`--size takes phone or wide, got ${values.size}`);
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

/** Splits a PNG into its header and raw scanlines. Each line is a filter byte plus pixels. */
function readPng(png) {
  const data = [];
  let header;
  for (let at = 8; at < png.length;) {
    const size = png.readUInt32BE(at), type = png.toString("latin1", at + 4, at + 8), body = png.subarray(at + 8, at + 8 + size);
    if (type === "IHDR") header = body; else if (type === "IDAT") data.push(body);
    at += size + 12;
  }
  const channels = { 2: 3, 6: 4 }[header[9]];
  if (!channels || header[8] !== 8 || header[12]) throw new Error("Unexpected PNG format from Chrome");
  return { header, channels, stride: header.readUInt32BE(0) * channels + 1, lines: inflateSync(Buffer.concat(data)) };
}
/** Stacks equally wide PNGs and keeps the first `height` lines. */
function stitch(slices, height) {
  const parts = slices.map(readPng), [{ header, channels, stride }] = parts;
  for (const { header: h, lines } of parts) {
    if (h.readUInt32BE(0) !== header.readUInt32BE(0) || h[9] !== header[9]) throw new Error("Slices differ in width or colour type");
    // A slice's first line was filtered against nothing. Store it unfiltered, since it now follows another slice.
    // With no line above, Up (2) is a no-op, Paeth (4) equals Sub (1), and Average (3) uses half the left pixel.
    const filter = lines[0];
    if (filter === 1 || filter === 3 || filter === 4) for (let i = 1 + channels; i < stride; i++) lines[i] += filter === 3 ? lines[i - channels] >> 1 : lines[i - channels];
    lines[0] = 0;
  }
  const lines = Buffer.concat(parts.map((p) => p.lines)).subarray(0, height * stride);
  if (lines.length !== height * stride) throw new Error("Slices do not cover the page");
  const size = Buffer.from(header);
  size.writeUInt32BE(height, 4);
  const chunk = (type, body) => { const b = Buffer.alloc(body.length + 12); b.writeUInt32BE(body.length, 0); b.write(type, 4, "latin1"); body.copy(b, 8); b.writeUInt32BE(crc32(b.subarray(4, -4)), body.length + 8); return b; };
  return Buffer.concat([Buffer.from("89504e470d0a1a0a", "hex"), chunk("IHDR", size), chunk("IDAT", deflateSync(lines)), chunk("IEND", Buffer.alloc(0))]);
}
/** The whole page at any height. Chrome drops regions from one very tall screenshot, so scroll through it a viewport at a time. */
async function capture(page) {
  await page.addStyleTag({ content: ".lib-side-bar { position: static !important; } .ds-table thead th { inset-block-start: auto !important; translate: none !important; }" }); // Or every slice shows it again, over the content.
  const height = await page.evaluate(async () => {
    await document.fonts.ready;
    await Promise.allSettled([...document.images].map((i) => i.decode()));
    // Observers that size one part after another report on the next frame. Measure once they are done.
    await new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
    // Hold loops on one frame, so slices match at the seams and captures repeat.
    for (const a of document.getAnimations()) { if (a.effect?.getComputedTiming().endTime === Infinity) { a.pause(); a.currentTime = 400; } else a.finish(); }
    const { scrollHeight } = document.documentElement;
    // Room to scroll the last slice to the top; stitch() cuts it off again.
    document.documentElement.style.paddingBottom = "100vh";
    return scrollHeight;
  });
  const { height: step, deviceScaleFactor: scale } = page.viewport(), slices = [];
  for (let y = 0; y < height; y += step) {
    const at = await page.evaluate((y) => new Promise((done) => { scrollTo({ top: y, behavior: "instant" }); requestAnimationFrame(() => requestAnimationFrame(() => done(scrollY))); }), y);
    if (at !== y) throw new Error(`Could not scroll to ${y}, stopped at ${at}`);
    slices.push(Buffer.from(await page.screenshot({ captureBeyondViewport: false })));
  }
  return stitch(slices, height * scale);
}

const out = resolve(values.out);
mkdirSync(out, { recursive: true });
let browser;
try {
  browser = await puppeteer.launch({ headless: "new", executablePath: chrome });
  for (const name of pages) for (const style of styles) for (const mode of modes) {
    const page = await browser.newPage(), errors = [], compare = name === "compare", only = compare && values.only;
    const [area, id] = name.split(":"), phones = area === "screens-compare", group = area === "screens" ? id : undefined, isScreen = phones || area === "screen";
    const isWide = isScreen && values.size === "wide";
    const extra = { ...(isScreen ? { size: values.size } : {}), ...(phones ? { screen: id ?? "" } : {}), ...(group ? { group } : {}), ...(pair ? { a: pair[0], b: pair[1] } : {}), ...(only ? { only } : {}), ...(isScreen && values.view ? { view: values.view } : {}), ...(isScreen && values.full ? { full: "1" } : {}), ...(values.rtl ? { dir: "rtl" } : {}), ...(values.text ? { text: values.text } : {}) };
    page.on("pageerror", (e) => errors.push(e.message));
    // Compare needs room for both sides; everything else is a phone unless --width says otherwise.
    await page.setViewport({ ...(isWide && !phones ? WIDE : PHONE), width: +(values.width ?? (compare ? HALF.compare * 2 : phones ? (isWide ? HALF.wide : HALF.phone) * 2 : isWide ? WIDE.width : PHONE.width)), deviceScaleFactor: 2 });
    await page.goto(`${base}/library/index.html#${new URLSearchParams({ page: phones || group ? area : name, style, mode, ...(values.chrome ? {} : { bare: "1" }), ...((compare || phones) && values.side ? { side: values.side } : {}), ...extra })}`, { waitUntil: "load" });
    // The page is shot in slices, and what stays at the top of the window would repeat in each.
    if (values.chrome) await page.addStyleTag({ content: ".lib :is(.lib-top, .lib-tools, .lib-jumps, .lib-pair, .lib-side-bar, .lib-side) { position: relative; top: 0; }" });
    const shown = await page.evaluate((screen, view) => { const p = new URLSearchParams(location.hash.slice(1)), { screens } = window.DSLibrary; return p.get("page") === window.DSLibraryPage && (!screen || screens.has(screen)) && (!view || !!screens.get(screen)?.views?.includes(view) || !!screens.get(screen)?.overlays?.[view]); }, isScreen ? id ?? "" : "", isScreen && values.view);
    if (isWide && !(await page.evaluate((id) => window.DSLibrary.screens.get(id)?.sizes?.includes("wide"), id ?? ""))) throw new Error(`${name} has no wide form`);
    if (errors.length || !shown) throw new Error(`${name} in ${style}: ${errors.join("; ") || "no such page or view"}`);
    if (only && !(await page.evaluate((id) => window.DSLibrary.components.has(id), only))) throw new Error(`--only ${only}: no such component on the web`);
    const label = [name.replace(/[^\w-]/g, "-"), only, (compare || phones) && values.side, pair && `with-${pair[1]}`, values.chrome && "chrome", values.width && `w${values.width}`, isWide && "wide", isScreen && values.view, isScreen && values.full && "full", values.rtl && "rtl", values.text && `text${values.text}`].filter(Boolean).join("-");
    const file = join(out, `web-${label}-${style}-${mode}.png`);
    writeFileSync(file, await capture(page));
    console.log(file);
    await page.close();
  }
} finally {
  // Chrome does not always confirm that it closed, which kept this process alive long after the last image.
  await Promise.race([browser?.close(), new Promise((ok) => setTimeout(ok, 3000))]);
  browser?.process()?.kill("SIGKILL");
  server?.kill();
}
process.exit(0);
