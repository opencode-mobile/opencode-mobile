// What only a drawing shows: the colours a browser gives each glyph and word, against what is really behind it. Run: npm run gallery:test
// `tool.mjs check` compares the colour roles that belong together. It cannot see a part that takes the wrong one, such as an Icon in a slot.
// Needs Google Chrome (or CHROME_PATH) and puppeteer-core; without them the test says that it was skipped.
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { GLYPHS } from "../../design-system/contrast.mjs";
import { scripts, sheets } from "./sources.mjs";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url)), root = join(here, "../../..");
const chrome = process.env.CHROME_PATH ?? ["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/usr/bin/google-chrome"].find(existsSync);
const puppeteer = (() => { try { return createRequire(join(root, "package.json"))("puppeteer-core"); } catch { return undefined; } })();
const skip = !chrome || !puppeteer ? "no Chrome or no puppeteer-core here" : false;

/** Runs `work` in a page that has the library and nothing drawn yet. */
async function inPage(work) {
  const browser = await puppeteer.launch({ headless: "new", executablePath: chrome, args: process.env.CI ? ["--no-sandbox"] : [] });
  try {
    const page = await browser.newPage(), text = (file) => readFileSync(join(here, file), "utf8");
    await page.setViewport({ width: 402, height: 874 });
    await page.setContent(`<!doctype html><style>${sheets.map(text).join("\n")}</style><body></body>`);
    for (const content of [specScript(root), ...scripts.map(text)]) await page.addScriptTag({ content });
    await work(page);
  } finally { await browser.close(); }
}

/** In the page: every glyph and word of every specimen of the style that cannot be told from its ground, once for each pair of colours. */
function unseen(styleId, themeId, mode, least) {
  const { catalog, components, contrast, createContext, resolveSettings, looksOf } = window.DSLibrary, found = new Map();
  let onPictures = 0;
  const rgba = (value) => { const n = value.match(/[\d.]+/g)?.map(Number) ?? [0, 0, 0, 0]; const k = value.startsWith("color(srgb") ? 255 : 1; return [n[0] * k, n[1] * k, n[2] * k, n[3] ?? 1]; };
  const over = (top, under) => [0, 1, 2].map((i) => top[i] * top[3] + under[i] * (1 - top[3])).concat(1);
  const hex = (c) => `#${c.slice(0, 3).map((x) => Math.round(x).toString(16).padStart(2, "0")).join("")}`;
  const ctx = createContext({ style: styleId, theme: themeId, mode });
  const holder = document.createElement("div");
  document.body.append(holder);
  const WHITE = [255, 255, 255, 1], BLACK = [0, 0, 0, 1];
  /**
   * What is painted behind `el`: the fills of what it stands in, on the white page. On a picture that is two grounds, since a picture may be
   * white or black there; README, "Words on a picture". Undefined when something on the way is faded or is a picture itself.
   */
  const behind = (el) => {
    const layers = [], picture = el.closest(".ds-onPicture");
    for (let at = el; at && at !== holder; at = at.parentElement) {
      const look = getComputedStyle(at);
      if (look.opacity !== "1" || look.visibility === "hidden" || look.display === "none" || look.clipPath !== "none") return undefined;
      if (look.backgroundImage !== "none" || at.querySelector(":scope > img, :scope > .ds-image")) return undefined;
      layers.push(rgba(look.backgroundColor));
      // The shade lies beside the words it is for.
      const shade = at.matches(".ds-onPicture-words, .ds-onPicture-dots") && picture?.querySelector(".ds-onPicture-shade");
      if (shade) layers.push(rgba(getComputedStyle(shade).backgroundColor));
      for (const part of ["::before", "::after"]) { const drawn = getComputedStyle(at, part); if (drawn.content !== "none" && rgba(drawn.backgroundColor)[3] > 0) return undefined; }
      if (at === picture) break;
    }
    return (picture ? [WHITE, BLACK] : [WHITE]).map((page) => layers.toReversed().reduce((under, top) => over(top, under), page));
  };
  const look = (id, what) => {
    for (const el of holder.querySelectorAll("*")) {
      const glyph = el.matches("svg.ds-glyph"), words = !glyph && [...el.childNodes].some((x) => x.nodeType === 3 && x.data.trim());
      // A hidden digit is a disc of its own.
      if ((!glyph && !words) || !el.getClientRects().length || el.closest(".ds-codeInput")) continue;
      for (const ground of behind(el) ?? []) {
        if (el.closest(".ds-onPicture")) onPictures++;
        const ink = over(rgba(getComputedStyle(el).color), ground), ratio = contrast(hex(ink), hex(ground));
        if (ratio < least) found.set(`${id} ${hex(ink)} ${hex(ground)}`, `${styleId} ${themeId} ${mode} ${id}, ${what}: ${glyph ? "a glyph" : `"${el.textContent.trim().slice(0, 24)}"`} ${hex(ink)} on ${hex(ground)} is ${ratio.toFixed(2)}:1`);
      }
    }
  };
  for (const c of catalog.components) {
    const def = components.get(c.id), draw = (what, props, settings) => {
      const own = settings ? ctx.withSettings(c.id, settings) : ctx, html = own.render(c.id, props);
      holder.innerHTML = own.scope(props.look === "onPicture" ? components.get("pictureOverlay").parts.partOnPicture(own, html) : html);
      if (props.tone === "inverse") holder.firstElementChild.style.background = "var(--ds-color-surfaceInverse)";
      look(c.id, what);
    };
    for (const [axis, values] of Object.entries(c.variants)) for (const value of values) draw(`${axis} ${value}`, { ...def.axes?.[axis], [axis]: value });
    for (const state of c.states) if (state !== "disabled") draw(state, { state });
    for (const { title, items } of def.extra ?? []) for (const { label, make, props = make?.(ctx), settings } of items) draw(`${title}, ${label}`, props, settings);
    for (const [name] of looksOf(ctx.style, c.id)) for (const props of [{}, ...Object.entries(c.variants).flatMap(([axis, values]) => values.map((value) => ({ ...def.axes?.[axis], [axis]: value })))]) draw(`look ${name} ${JSON.stringify(props)}`, { ...props, look: name });
    for (const row of def.settings ?? []) {
      const { spec } = resolveSettings(ctx.style, c.id)[row.key] ?? {};
      if (spec?.options) for (const value of row.values ?? spec.options) draw(`${row.key} ${value}`, row.make?.(ctx) ?? row.props ?? {}, { ...row.with, [row.key]: value });
    }
  }
  holder.remove();
  return { found: [...found.values()], onPictures };
}

/** Samples of a setting in a value that the style does not choose. If it did, it would be drawn so everywhere and fail here. */
const NOT_CHOSEN = [/^wise everyday light dateTimePicker, today text: /, /^wise everyday light tabBar, selectedGlyphColor primary: /];

test("every glyph and word that is drawn can be told from what is behind it", { skip }, async () => {
  await inPage(async (page) => {
    const themes = await page.evaluate(() => window.DSLibrary.styles.flatMap((s) => s.themes.map((t) => [s.id, t.id])));
    const found = [];
    for (const [style, theme] of themes) for (const mode of ["light", "dark"]) {
      const seen = await page.evaluate(unseen, style, theme, mode, GLYPHS);
      assert.ok(seen.onPictures > 0, `${style} ${theme} ${mode}: something on a picture was measured`);
      found.push(...seen.found);
    }
    assert.deepEqual(found.filter((x) => !NOT_CHOSEN.some((known) => known.test(x))), []);
  });
});

/** Draws `id` in a phone's width, brings it to life, and measures it there. */
const drawn = (page, style, id, props, settings, measure) => page.evaluate(async (style, id, props, settings, measure) => {
  const lib = window.DSLibrary, ctx = lib.createContext({ style, mode: "light" }), own = settings ? ctx.withSettings(id, settings) : ctx;
  const value = (v) => (v?.component ? ctx.render(v.component, v.props) : v), given = Object.fromEntries(Object.entries(props).map(([k, v]) => [k, value(v)]));
  const holder = document.createElement("div");
  holder.innerHTML = own.scope(own.render(id, given));
  document.body.append(holder);
  for (const [name, def] of lib.components) if (def.attach) holder.querySelectorAll(`[data-ds="${name}"]`).forEach((el) => def.attach(el));
  await new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
  const words = (el) => { const range = document.createRange(); range.selectNodeContents(el); return range.getBoundingClientRect(); };
  try { return new Function("el", "words", "look", `return ${measure}`)(holder.querySelector(`[data-ds="${id}"]`), words, getComputedStyle); } finally { holder.remove(); }
}, style, id, props, settings, measure);

test("what a drawing has to keep to in every style, once its script has run", { skip }, async () => {
  await inPage(async (page) => {
    const styles = await page.evaluate(() => window.DSLibrary.styles.map((s) => s.id)), cancel = { component: "button", props: { size: "compact", emphasis: "tertiary", label: "Cancel" } };
    for (const style of styles) {
      const at = (...of) => drawn(page, style, ...of);
      assert.equal(await at("inputChips", { state: "focused" }, null, "look(el).outlineStyle"), "none", `${style}: one line round a focused Input Chips`);
      const heads = await at("table", { columns: [{ label: "Walk", sortable: true }, { label: "Length", sortable: true }], rows: [["Hill", "5"]], sort: { column: 1, direction: "ascending" } }, null, '[...el.querySelectorAll("thead th")].map((x) => look(x).color)');
      assert.notEqual(heads[0], heads[1], `${style}: only the header that sorts is in the text colour`);
      assert.equal(await at("floatingDock", {}, { labels: "below", width: "hug" }, 'el.hasAttribute("data-tight")'), false, `${style}: a dock keeps labels it has room for`);
      const steps = await at("breadcrumbs", { items: ["Home", "Trips", "Boat"] }, { text: "overline" }, '[...el.querySelectorAll(".ds-breadcrumbs-step > span, .ds-breadcrumbs-here")].map((x) => look(x).textTransform)');
      assert.equal(new Set(steps).size, 1, `${style}: all places of Breadcrumbs are written alike`);
      const [line, step] = await at("tabs", { items: [{ label: "Active", trailingIcon: "filter" }, { label: "Done" }] }, { indicator: "pill" }, '[el.querySelector(".ds-tabs-mark").offsetHeight, parseFloat(look(el).getPropertyValue("--ds-size-iconMd"))]');
      assert.equal(line, step, `${style}: the line before a tab's glyph is iconMd tall`);
      const lifted = await at("reorderableList", { state: "lifted", rows: ["Hill", "Bay"].map((title) => ({ title, subtitle: "Two hours", lines: "two", leading: "icon", leadingContent: "pin" })) }, { liftFill: "tonal" }, '[...el.querySelectorAll("[data-lifted] :is(.ds-listItem-title, .ds-listItem-subtitle, .ds-listItem-leading, .ds-reorder-handle)")].map((x) => look(x).color).concat(look(el.querySelector("[data-lifted] > .ds-reorder-face")).color)');
      assert.deepEqual([lifted.length, new Set(lifted).size], [5, 1], `${style}: all of a row on a tonal lift is in the colour of its fill`);
      const arrow = await at("pullToRefresh", { state: "pulling" }, { indicator: "arrow", color: "accent" }, '[look(el.querySelector(".ds-pullToRefresh-arrow")).color, look(el.querySelector(".ds-pullToRefresh-spot")).color]');
      assert.equal(arrow[0], arrow[1], `${style}: the arrow is in the accent`);
      const [room, pad] = await at("searchField", { state: "filled", value: "Boots", trailing: cancel }, { trailingRule: "hairline" }, '[el.getBoundingClientRect().right - words(el.querySelector(".ds-field-trailing .ds-button-content span")).right, parseFloat(look(el).paddingInlineEnd)]');
      assert.ok(Math.abs(room - pad) < 1, `${style}: a bare Button ends ${room} from the field's end and not ${pad}`);
    }
  });
});
