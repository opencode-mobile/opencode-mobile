// What only a drawing shows: the colours a browser gives each glyph and word, against what is really behind it. Run: npm run gallery:test
// `tool.mjs check` compares the colour roles that belong together. It cannot see a part that takes the wrong one, such as an Icon in a slot.
// Needs Google Chrome (or CHROME_PATH) and puppeteer-core; without them the test says that it was skipped, and fails in CI.
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { GLYPHS, HELD_WHERE_SET } from "../../design-system/contrast.mjs";
import { scripts, sheets } from "./sources.mjs";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url)), root = join(here, "../../..");
const chrome = process.env.CHROME_PATH ?? ["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/usr/bin/google-chrome"].find(existsSync);
const puppeteer = (() => { try { return createRequire(join(root, "package.json"))("puppeteer-core"); } catch { return undefined; } })();
if (process.env.CI && (!chrome || !puppeteer)) throw new Error("CI has to draw: no Chrome or no puppeteer-core here");
const skip = !chrome || !puppeteer ? "no Chrome or no puppeteer-core here" : false;

/** A mouse, whatever the machine has: one without any, such as CI, says `hover: none`. Blink's HoverType 2 is hover, PointerType 4 is fine. */
const MOUSE = "--blink-settings=primaryHoverType=2,availableHoverTypes=2,primaryPointerType=4,availablePointerTypes=4";
/** README, "Accepted exceptions": what is too faint and not in a colour that is accepted as ink in that theme and mode. A drawing stands on more grounds than `check` names, so the colour is what counts. */
const [ACCEPTS, RECORDS] = Object.entries(JSON.parse(readFileSync(join(root, "shared/design-system/accepted.json"), "utf8")))[0], { themes: THEMES } = JSON.parse(readFileSync(join(root, `shared/design-system/styles/${ACCEPTS}.json`), "utf8"));
/** The gallery shows every value of a setting in every style. A faint one in a style that does not set it is only an example: `check` holds these settings in each style that does. */
const example = (line) => { const [, id, component, key] = line.match(/^(\S+) \S+ \S+ (\w+), (\w+) (?:textSubtle|textFaint|glyphFaint): /) ?? []; return id !== undefined && HELD_WHERE_SET.includes(`${component}.${key}`); };
const unaccepted = (found) => found.filter((line) => {
  if (example(line)) return false;
  const [id, theme, mode] = line.split(" "), ink = line.match(/ (?:in )?(#[0-9a-f]{6})(?= on #|$)/)?.[1], colors = THEMES.find((t) => t.id === theme)?.[mode];
  return id !== ACCEPTS || !RECORDS.some(({ pair, at }) => { const role = pair.split(" on ")[0].split(" ").at(-1); return at[`${theme} ${mode}`] && (colors[role] ?? { dangerText: colors.danger }[role])?.toLowerCase() === ink; });
});
/** In the page: gives one style sizes or movements of its own, over those in its file. */
const say = (page, id, part, values) => page.evaluate((id, part, values) => {
  const style = window.DSLibrary.styles.find((x) => x.id === id);
  for (const [component, own] of Object.entries(values)) style[part] = { ...style[part], [component]: { ...style[part]?.[component], ...own } };
}, id, part, values);
/** Runs `work` in a page that has the library and nothing drawn yet. */
async function inPage(work) {
  const browser = await puppeteer.launch({ headless: "new", executablePath: chrome, args: [MOUSE, ...(process.env.CI ? ["--no-sandbox"] : [])] });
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
      if (row.props?.state === "disabled") continue; // As above: what is disabled is held to nothing.
      const { spec } = resolveSettings(ctx.style, c.id)[row.key] ?? {};
      if (spec?.options) for (const value of row.values ?? spec.options) draw(`${row.key} ${value}`, row.make?.(ctx) ?? row.props ?? {}, { ...row.with, [row.key]: value });
    }
  }
  holder.remove();
  return { found: [...found.values()], onPictures };
}

test("every glyph and word that is drawn can be told from what is behind it", { skip }, async () => {
  await inPage(async (page) => {
    const themes = await page.evaluate(() => window.DSLibrary.styles.flatMap((s) => s.themes.map((t) => [s.id, t.id])));
    const found = [];
    for (const [style, theme] of themes) for (const mode of ["light", "dark"]) {
      const seen = await page.evaluate(unseen, style, theme, mode, GLYPHS);
      assert.ok(seen.onPictures > 0, `${style} ${theme} ${mode}: something on a picture was measured`);
      found.push(...seen.found);
    }
    assert.deepEqual(unaccepted(found), []);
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

test("a Split Pane is stacked on a phone in every style, also where a drag may make the second pane narrower", { skip }, async () => {
  await inPage(async (page) => {
    const seen = await page.evaluate(() => window.DSLibrary.styles.map(({ id }) => [402, 599, 601].map((width) => {
      const ctx = window.DSLibrary.createContext({ style: id }), box = document.createElement("div");
      box.style.cssText = `width:${width}px;height:300px`;
      box.innerHTML = ctx.scope(ctx.render("splitPane", { primary: "<p>list</p>", secondary: "<p>page</p>" }));
      document.body.append(box);
      const el = box.querySelector('[data-ds="splitPane"]');
      el.style.width = `${width}px`;
      window.DSLibrary.components.get("splitPane").attach(el);
      return new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(() => { const stacked = el.hasAttribute("data-stacked"); box.remove(); done(stacked); })));
    })).reduce(async (all, some) => [...(await all), await Promise.all(some)], []));
    for (const one of seen) assert.deepEqual(one, [true, true, false]);
  });
});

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

/** Runs `measure(holder, lib, frames)` in the page on `html`, drawn in `style` in a box `width` wide, `dir` way round, with the text at `text` percent. */
const placed = (page, { style, width = 370, dir = "ltr", text = 100 }, html, measure) => page.evaluate(async (style, width, dir, text, html, measure) => {
  const lib = window.DSLibrary, ctx = lib.createContext({ style, mode: "light" }), holder = document.createElement("div");
  holder.dir = dir;
  holder.style.cssText = `inline-size:${width}px;--ds-text-scale:${text / 100}`;
  holder.innerHTML = ctx.scope(new Function("ctx", `return ${html}`)(ctx));
  document.body.append(holder);
  const frames = () => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
  for (const [name, def] of lib.components) if (def.attach) holder.querySelectorAll(`[data-ds="${name}"]`).forEach((el) => def.attach(el));
  lib.keepNumbers(holder);
  await frames();
  try { return await new Function("holder", "frames", `return (${measure})(holder, frames)`)(holder, frames); } finally { holder.remove(); }
}, style, width, dir, text, html, String(measure));

test("right-to-left, a number stands before its unit and a placeholder that is cut keeps its start", { skip }, async () => {
  await inPage(async (page) => {
    const order = (html) => placed(page, { style: "opencode", dir: "rtl" }, html, (holder) => {
      const walk = document.createTreeWalker(holder, NodeFilter.SHOW_TEXT), at = (node, i) => { const range = document.createRange(); range.setStart(node, i); range.setEnd(node, i + 1); return range.getBoundingClientRect().left; };
      for (let node; (node = walk.nextNode());) { const i = node.data.search(/2\.8/), unit = node.data.search(/km|كم/); if (i >= 0 && unit >= 0) return at(node, i) < at(node, unit) ? "number, unit" : "unit, number"; }
      return `not drawn: ${holder.textContent}`;
    });
    const chart = (unit) => `ctx.render("charts", { kind: "proportion", points: [{ label: "Path", value: 2.8, text: "2.8 ${unit}" }, { label: "Street", value: 5, text: "5 ${unit}" }] })`;
    assert.equal(await order(chart("km")), "number, unit");
    assert.equal(await order(chart("كم")), "unit, number", "a unit in Arabic letters stands at the left of its number");
    assert.equal(await order('ctx.render("keyValueRow", { key: "Path", value: "2.8 km" })'), "number, unit");
    const cut = (dir, placeholder, width) => placed(page, { style: "opencode", dir, width, text: 200 }, `ctx.render("searchField", { state: "empty", value: "", placeholder: "${placeholder}" })`, (holder) => holder.querySelector(".ds-field-control").hasAttribute("data-cut"));
    assert.equal(await cut("rtl", "Search places", 200), true);
    assert.equal(await cut("rtl", "Search places", 700), false, "one that fits stands as the interface reads");
    assert.equal(await cut("rtl", "ابحث عن الأماكن القريبة", 200), false);
    assert.equal(await cut("ltr", "ابحث عن الأماكن القريبة", 200), true);
  });
});

test("the corners of a pill do not reach the words of a second line, and one line keeps its pill", { skip }, async () => {
  await inPage(async (page) => {
    for (const text of [100, 200]) for (const [id, make] of [["button", (label) => `ctx.withSettings("button", { radius: "full" }).render("button", { label: "${label}", width: "fill" })`],
      ["segmentedControl", (label) => `ctx.withSettings("segmentedControl", { radius: "full" }).render("segmentedControl", { width: "fill", segments: [{ label: "${label}" }, { label: "Year" }] })`]]) {
      const measure = (holder) => { const el = holder.querySelector(".ds-button, .ds-segment"), css = getComputedStyle(el); return { tall: el.offsetHeight, round: parseFloat(css.borderTopLeftRadius) }; };
      const draw = (label, width) => placed(page, { style: "wise", text, width }, `ctx.scope(${make(label)})`, measure);
      const one = await draw("Six", 370), more = await draw("Six long and rainy months", 150);
      assert.ok(one.round >= one.tall / 2 - 0.5, `${id} ${text}: one line, ${JSON.stringify(one)}`);
      assert.ok(more.tall > one.tall && more.round <= one.tall / 2 + 0.5, `${id} ${text}: several lines, ${JSON.stringify([one, more])}`);
    }
  });
});

test("a chosen item of a row that scrolls is still in view after the width changes, unless it was scrolled away", { skip }, async () => {
  await inPage(async (page) => {
    const labels = '["Quiet", "Near water", "Garden", "Workshop", "Late", "Under trees"].map((label) => ({ label }))';
    const rows = [["chips", `ctx.render("chips", { layout: "scroll", selection: "single", selected: [2], items: ${labels} })`, ".ds-chips", ".ds-chip:has(:checked)"], ["tabs", `ctx.render("tabs", { width: "scroll", selected: 2, items: ${labels} })`, ".ds-tabs-list", '[aria-selected="true"]']];
    for (const [id, html, row, chosen] of rows) for (const dir of ["ltr", "rtl"]) {
      const seen = await placed(page, { style: "opencode", dir }, html, `async (holder, frames) => {
        const row = holder.querySelector('${row}'), item = holder.querySelector('${chosen}');
        const inView = () => { const a = row.getBoundingClientRect(), b = item.getBoundingClientRect(); return b.left > a.left - 1 && b.right < a.right + 1; }, wide = async (to) => { holder.style.inlineSize = to; await frames(); };
        const first = [inView(), row.scrollLeft];
        await wide("170px");
        const narrow = inView();
        row.scrollLeft = ${dir === "rtl" ? -9999 : 9999};
        await frames();
        await wide("200px");
        return { first, narrow, away: inView() };
      }`);
      assert.deepEqual(seen, { first: [true, 0], narrow: true, away: false }, `${id} ${dir}`);
    }
  });
});

test("a press beside an open swipe row closes it and does nothing more, and one outside the page leaves it open", { skip }, async () => {
  await inPage(async (page) => {
    await page.evaluate(() => {
      const lib = window.DSLibrary, ctx = lib.createContext({ style: "opencode", mode: "light" }), holder = document.createElement("div"), tool = document.createElement("button");
      holder.innerHTML = ctx.scope(ctx.render("button", { label: "Add" }) + ctx.render("swipeActions", { state: "revealed" }));
      tool.textContent = "Tool";
      tool.id = "tool";
      document.body.append(holder, tool);
      for (const [name, def] of lib.components) if (def.attach) holder.querySelectorAll(`[data-ds="${name}"]`).forEach((el) => def.attach(el));
      window.presses = 0;
      for (const x of [holder.querySelector('[data-ds="button"]'), tool]) x.addEventListener("click", () => { window.presses++; });
    });
    const seen = () => page.evaluate(() => [document.querySelectorAll(".ds-swipeActions[data-open]").length, window.presses, document.activeElement === document.body]);
    const reopen = () => page.evaluate(() => document.querySelector(".ds-swipeActions").swipe.write("trailing"));
    if ((await seen())[0] === 0) await reopen();
    assert.deepEqual(await seen(), [1, 0, true]);
    await page.click('[data-ds="button"]');
    assert.deepEqual(await seen(), [0, 0, true], "the press only closes the row");
    await page.click('[data-ds="button"]');
    assert.equal((await seen())[1], 1, "the next one is the button's");
    await reopen();
    const rows = await page.evaluate(() => {
      const lib = window.DSLibrary, ctx = lib.createContext({ style: "opencode", mode: "light" }), group = document.querySelector('[data-ds="swipeActions"]').parentElement;
      group.insertAdjacentHTML("beforeend", ctx.render("swipeActions", {}));
      const second = group.lastElementChild, box = (lib.components.get("swipeActions").attach(second), second.getBoundingClientRect());
      return [box.right - 20, box.top + box.height / 2];
    });
    await page.mouse.move(...rows);
    await page.mouse.down();
    await page.mouse.move(rows[0] - 110, rows[1], { steps: 8 }); // Not so far that letting go does the action.
    await page.mouse.up();
    assert.deepEqual(await page.evaluate(() => [...document.querySelectorAll(".ds-swipeActions")].map((x) => "open" in x.dataset)), [false, true], "a swipe on another row closes the first and opens that one");
    await page.click("#tool");
    assert.deepEqual((await seen()).slice(0, 2), [1, 2], "what is not part of the page gets its press and leaves the row open");
  });
});

test("large text: a Tag on a picture, the only label of a Tab Bar, and a row that is reordered", { skip }, async () => {
  await inPage(async (page) => {
    for (const style of await page.evaluate(() => window.DSLibrary.styles.map((s) => s.id))) {
      for (const high of ["controlLg", "auto"]) {
        const tile = `ctx.withSettings("mediaTile", { pictureHeight: "${high}" }).render("mediaTile", { shape: "wide", source: "sample:3", badge: { label: "New", tone: "accent" }, badgePlace: "topStart" })`;
        const tall = async (text) => placed(page, { style, text }, `ctx.scope(${tile})`, (holder) => [".ds-tag", ".ds-mediaTile-picture"].map((x) => holder.querySelector(x).offsetHeight));
        const [[usual], [large, picture]] = [await tall(100), await tall(200)];
        assert.ok(large <= Math.max(usual, picture / 2 + 1), `${style} ${high}: a Tag is ${large} tall on a picture of ${picture}, and ${usual} at 100%`);
        if (picture > usual * 4) assert.ok(large > usual * 1.5, `${style} ${high}: a Tag grows where it has the room, ${usual} to ${large} on ${picture}`);
      }
      for (const state of ["resting", "lifted"]) {
        const rows = await placed(page, { style }, `ctx.render("reorderableList", { state: "${state}", rows: [{ title: "Hill" }, { title: "Bay" }] })`, (holder) => [...holder.querySelectorAll(".ds-reorder-face")].map((x) => [x.offsetHeight, x.querySelector(".ds-listItem").offsetHeight]));
        for (const [row, item] of rows) assert.equal(row, item, `${style}, ${state}: a row is as tall as its List Item`);
      }
    }
    const bar = await placed(page, { style: "linear", width: 240, text: 200 }, 'ctx.render("tabBar", {})', (holder) => {
      const el = holder.querySelector("[aria-current]"), css = getComputedStyle(el), most = parseFloat(css.getPropertyValue("--ds-tabBar-height")) || holder.querySelector(".ds-tabBar-item").offsetHeight;
      return { tight: !!holder.querySelector("[data-tight]"), round: parseFloat(css.borderTopLeftRadius), half: el.offsetHeight / 2, most };
    });
    assert.ok(bar.tight && bar.round < bar.half - 4, JSON.stringify(bar));
  });
});

test("a Chat Thread that scrolls cuts no focus ring at its sides", { skip }, async () => {
  await inPage(async (page) => {
    for (const style of await page.evaluate(() => window.DSLibrary.styles.map((s) => s.id))) for (const dir of ["ltr", "rtl"]) {
      const past = await placed(page, { style, dir, width: 320 }, 'ctx.render("chatThread", { start: "bottom" })', (holder) => {
        const list = holder.querySelector(".ds-chatThread-list").getBoundingClientRect(), buttons = [...holder.querySelectorAll(".ds-chatMessage-actions button")];
        const css = getComputedStyle(buttons[0]), ring = parseFloat(css.getPropertyValue("--ds-focus-width")) + parseFloat(css.getPropertyValue("--ds-focus-offset"));
        return Math.max(...buttons.map((x) => { const r = x.getBoundingClientRect(); return Math.max(list.left - r.left, r.right - list.right) + ring; }));
      });
      assert.ok(past <= 1, `${style} ${dir}: a ring reaches ${past} past the list`);
    }
  });
});

// README holds the edge of an Avatar to no contrast, since its letters or its glyph say what it is. But its disc must be there.
test("on the sample screens an Avatar can be told from what it lies on", { skip }, async () => {
  await inPage(async (page) => {
    const found = await page.evaluate(() => {
      const lib = window.DSLibrary, faint = [];
      const rgba = (value) => { const n = value.match(/[\d.]+/g).map(Number); return [n[0], n[1], n[2], n[3] ?? 1]; };
      const over = (top, under) => [0, 1, 2].map((i) => top[i] * top[3] + under[i] * (1 - top[3])).concat(1), hex = (c) => `#${c.slice(0, 3).map((x) => Math.round(x).toString(16).padStart(2, "0")).join("")}`;
      for (const [id, screen] of lib.screens) for (const mode of ["light", "dark"]) {
        const own = lib.styles.find((s) => id.toLowerCase().startsWith(`ref${s.id}`)), ctx = lib.createContext({ style: own?.id ?? "opencode", mode }), holder = document.createElement("div");
        holder.innerHTML = ctx.scope(screen.render(ctx, { size: "phone" }));
        document.body.append(holder);
        for (const el of holder.querySelectorAll('.ds-avatar:not(:has(img))')) {
          const fills = [];
          let picture = false;
          for (let at = el; at !== holder; at = at.parentElement) { const css = getComputedStyle(at); fills.push(rgba(css.backgroundColor)); picture ||= at !== el && css.backgroundImage !== "none"; }
          if (picture || parseFloat(getComputedStyle(el).borderTopWidth) > 0) continue;
          const [fill, ground] = [fills, fills.slice(1)].map((layers) => hex(layers.toReversed().reduce((under, top) => over(top, under), [255, 255, 255, 1])));
          if (lib.contrast(fill, ground) < 1.05) faint.push(`${id} ${mode}: ${fill} on ${ground}`);
        }
        holder.remove();
      }
      return [...new Set(faint)];
    });
    assert.deepEqual(found, []);
  });
});

test("the press that closes a swipe row does not move a Slider beside it, and the next one does", { skip }, async () => {
  await inPage(async (page) => {
    const at = await page.evaluate(() => {
      const lib = window.DSLibrary, ctx = lib.createContext({ style: "opencode", mode: "light" }), holder = document.createElement("div");
      holder.innerHTML = ctx.scope(ctx.render("slider", { value: 30, accessibilityLabel: "Volume" }) + ctx.render("swipeActions", { state: "revealed" }));
      document.body.append(holder);
      for (const [name, def] of lib.components) if (def.attach) holder.querySelectorAll(`[data-ds="${name}"]`).forEach((el) => def.attach(el));
      document.querySelector(".ds-swipeActions").swipe.write("trailing");
      const r = holder.querySelector("input[type=range]").getBoundingClientRect();
      return [r.left + r.width * 0.32, r.top + r.height / 2, r.width];
    });
    const drag = async () => {
      await page.mouse.move(at[0], at[1]);
      await page.mouse.down();
      await page.mouse.move(at[0] + at[2] * 0.4, at[1], { steps: 6 });
      await page.mouse.up();
      return page.evaluate(() => [document.querySelectorAll(".ds-swipeActions[data-open]").length, Number(document.querySelector("input[type=range]").value)]);
    };
    assert.deepEqual(await drag(), [0, 30], "the press only closes the row");
    assert.ok((await drag())[1] > 50, "the next one is the slider's");
  });
});

/** In the page: colours as [r, g, b, a], one laid over another, and what lies under `el` up to `top`, on white. */
const COLOURS = `
  const rgba = (value) => { const n = value.match(/[\\d.]+/g).map(Number), k = value.startsWith("color(srgb") ? 255 : 1; return [n[0] * k, n[1] * k, n[2] * k, n[3] ?? 1]; };
  const over = (top, under) => [0, 1, 2].map((i) => top[i] * top[3] + under[i] * (1 - top[3])).concat(1), hex = (c) => "#" + c.slice(0, 3).map((x) => Math.round(x).toString(16).padStart(2, "0")).join("");
  const under = (el, from = [255, 255, 255, 1]) => { const fills = []; for (let at = el; at && at !== document.body; at = at.parentElement) fills.push(rgba(getComputedStyle(at).backgroundColor)); return fills.reduceRight((ground, fill) => over(fill, ground), from); };
  const ratio = (ink, ground) => window.DSLibrary.contrast(hex(over(rgba(ink), ground)), hex(ground));`;

test("a placeholder can be read on the fill its field has, on every ground and in every look", { skip }, async () => {
  await inPage(async (page) => {
    const seen = await page.evaluate(new Function(`${COLOURS}
      const lib = window.DSLibrary, faint = [], holder = document.createElement("div"); let drawn = 0;
      document.body.append(holder);
      for (const style of lib.styles) for (const theme of style.themes) for (const mode of ["light", "dark"]) {
        const ctx = lib.createContext({ style: style.id, theme: theme.id, mode }), plain = { state: "empty", value: "", placeholder: "Write here" };
        const fields = { fieldGroup: ctx.render("fieldGroup", { fields: [plain, plain] }), "searchField quiet": ctx.render("searchField", { ...plain, tone: "quiet" }), select: ctx.render("select", { ...plain, options: ["One"] }), inputChips: ctx.render("inputChips", { ...plain, tokens: [] }) };
        for (const id of ["textInput", "textArea", "searchField"]) for (const look of [undefined, ...lib.looksOf(ctx.style, id).map(([name]) => name)]) fields[id + " " + (look ?? "")] = ctx.render(id, { ...plain, look });
        for (const ground of ["bg", "bgSubtle", "bgDeep", "surface", "surfaceRaised", "surfaceSunken"]) for (const [name, html] of Object.entries(fields)) {
          holder.innerHTML = ctx.scope('<div style="background:var(--ds-color-bg)"><div style="background:var(--ds-color-' + ground + ')">' + html + "</div></div>");
          const inputs = [...holder.querySelectorAll("input, textarea")].filter((x) => x.placeholder && !x.value), words = [...holder.querySelectorAll(".ds-select-value")];
          for (const [el, ink] of [...inputs.map((x) => [x, getComputedStyle(x, "::placeholder").color]), ...words.map((x) => [x, getComputedStyle(x).color])]) {
            drawn++;
            const reads = ratio(ink, under(el));
            if (reads < 4.5) faint.push([style.id, theme.id, mode, name, "on", ground, reads.toFixed(2), "in", hex(over(rgba(ink), under(el)))].join(" "));
          }
          if (!inputs.length && !words.length) faint.push(name + " shows no placeholder");
        }
      }
      holder.remove();
      return { faint: [...new Set(faint)], drawn };`));
    assert.deepEqual(unaccepted(seen.faint), []);
    assert.ok(seen.drawn > 1000, `${seen.drawn} placeholders were measured`);
  });
});

test("the ink of a calendar can be read: today, chosen or not, in a range, and the line round it", { skip }, async () => {
  await inPage(async (page) => {
    const faint = await page.evaluate(new Function(`${COLOURS}
      const lib = window.DSLibrary, faint = [], holder = document.createElement("div");
      document.body.append(holder);
      const cases = { "not chosen": { value: "2025-06-20" }, chosen: { value: "2025-06-14" }, "in a range": { kind: "range", value: "2025-06-10", end: "2025-06-20" } };
      for (const style of lib.styles) for (const theme of style.themes) for (const mode of ["light", "dark"]) for (const color of ["accent", "primary"]) for (const today of ["text", "outline"]) for (const rangeFill of ["accentSoft", "sunken"]) for (const [name, props] of Object.entries(cases)) {
        if (rangeFill === "sunken" && name !== "in a range") continue;
        const ctx = lib.createContext({ style: style.id, theme: theme.id, mode }).withSettings("dateTimePicker", { color, today, rangeFill });
        for (const ground of ["surfaceRaised", "surfaceSunken"]) {
          holder.innerHTML = ctx.scope('<div style="background:var(--ds-color-bg)"><div style="background:var(--ds-color-' + ground + ')">' + ctx.render("dateTimePicker", { kind: "date", today: "2025-06-14", ...props }) + "</div></div>");
          const cell = holder.querySelector(".ds-date-day[aria-current]"), shape = cell.firstElementChild, css = getComputedStyle(shape), band = getComputedStyle(cell, "::after"), said = [style.id, theme.id, mode, color, today, name, rangeFill, ground].join(" ");
          if ("chosen" in cell.dataset !== (name === "chosen") || (cell.dataset.range === "in") !== (name === "in a range")) { faint.push(said + ": not drawn so"); continue; }
          const beside = cell.dataset.range ? over(rgba(band.backgroundColor), under(cell)) : under(cell), ground2 = over(rgba(css.backgroundColor), beside);
          if (ratio(css.color, ground2) < 4.5) faint.push(said + ": the number is " + ratio(css.color, ground2).toFixed(2) + " in " + hex(over(rgba(css.color), ground2)));
          if (parseFloat(css.borderTopWidth) && ratio(css.borderTopColor, beside) < 3) faint.push(said + ": the line is " + ratio(css.borderTopColor, beside).toFixed(2) + " in " + hex(over(rgba(css.borderTopColor), beside)));
        }
      }
      holder.remove();
      return [...new Set(faint)];`));
    assert.deepEqual(unaccepted(faint), []);
  });
});

test("on glass a line shows the current item of a Tab Bar that has neither a label nor a solid glyph", { skip }, async () => {
  await inPage(async (page) => {
    const seen = await page.evaluate(new Function(`${COLOURS}
      const lib = window.DSLibrary, out = [], holder = document.createElement("div");
      document.body.append(holder);
      const plain = lib.icons.glyphs.find?.((g) => !g.solid)?.id ?? Object.entries(lib.icons.glyphs).find(([, g]) => !g.solid)[0];
      const items = [{ glyph: plain, label: "One" }, { glyph: "home", label: "Two" }];
      for (const style of lib.styles) for (const mode of ["light", "dark"]) for (const indicator of ["none", "pill", "bar", "block"]) for (const labels of ["none", "always"]) for (const selected of [0, 1]) for (const material of ["glass", "solid"]) for (const selectedGlyph of ["outline", "solid"]) {
        const ctx = lib.createContext({ style: style.id, mode }).withSettings("tabBar", { indicator, material, fill: "surface", selectedColor: "text", selectedGlyph });
        holder.innerHTML = ctx.scope(ctx.render("tabBar", { items, labels, selected }));
        const bar = holder.querySelector(".ds-tabBar"), item = bar.querySelector("[aria-current]"), icon = item.querySelector(".ds-tabBar-icon"), line = getComputedStyle(icon, "::after"), has = line.content !== "none", glass = bar.matches(".ds-glass");
        const solid = selected === 1 && (indicator === "none" || selectedGlyph === "solid"), wants = glass && labels === "none" && ["none", "pill"].includes(indicator) && !solid;
        const said = [style.id, mode, indicator, labels, material, selectedGlyph, selected].join(" ");
        if (has !== wants) out.push(said + (has ? ": a line too many" : ": no line"));
        if (has) { out.drawn = (out.drawn ?? 0) + 1; for (const behind of [[255, 255, 255, 1], [0, 0, 0, 1]]) for (const el of [item, bar]) { const reads = ratio(line.backgroundColor, under(el, behind)); if (reads < 3) out.push(said + ": " + reads.toFixed(2)); }
          const at = icon.getBoundingClientRect(), box = item.getBoundingClientRect(); if (at.bottom + parseFloat(line.top) - at.height + parseFloat(line.height) > box.bottom + 0.5) out.push(said + ": the line leaves the item"); }
      }
      holder.remove();
      return { out: [...out], drawn: out.drawn };`));
    assert.deepEqual(seen.out, []);
    assert.ok(seen.drawn > 20, `${seen.drawn} lines were drawn`);
  });
});

/** A thread in the page that is drawn again the way the gallery does it: the old one is read, the new one is attached and written. `window.heard` holds each thing that was said. */
const threadPage = (page) => page.evaluate(() => {
  const lib = window.DSLibrary, holder = document.createElement("div");
  document.body.append(holder);
  window.heard = [];
  window.frames = () => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
  window.thread = (items, { start = "bottom", text = 100, height = 400, ...props } = {}) => {
    const was = holder.firstElementChild ? lib.keep.read(holder) : undefined, ctx = lib.createContext({ style: "opencode", mode: "light" });
    holder.style.cssText = `inline-size:360px;block-size:${height}px;--ds-text-scale:${text / 100}`;
    holder.innerHTML = ctx.scope(`<div style="block-size:${height}px">${ctx.render("chatThread", { start, items, accessibilityLabel: "Talk", newLabel: "New", ...props })}</div>`);
    for (const [name, def] of lib.components) if (def.attach) holder.querySelectorAll(`[data-ds="${name}"]`).forEach((el) => def.attach(el));
    new MutationObserver(() => { const words = [...holder.querySelector(".ds-chatThread-said").children].map((x) => x.textContent); if (words.length) window.heard.push(words); }).observe(holder.querySelector(".ds-chatThread-said"), { childList: true });
    if (was) lib.keep.write(holder, was);
  };
  window.message = (id, text = id, more) => ({ id, kind: "received", text, ...more });
  window.off = (id) => holder.querySelector(`[data-key="${id}"]`).getBoundingClientRect().top - holder.querySelector(".ds-chatThread-list").getBoundingClientRect().top;
  window.scroll = (top) => { holder.querySelector(".ds-chatThread-list").scrollTop = top; };
});

test("a Chat Thread says every new message once, when it is whole, and no history", { skip }, async () => {
  await inPage(async (page) => {
    await page.addScriptTag({ content: readFileSync(join(here, "keep.js"), "utf8") });
    await threadPage(page);
    for (const start of ["bottom", "top"]) {
      const heard = (steps) => page.evaluate(async (start, steps) => {
        document.body.lastElementChild.replaceChildren(); // Another thread, not the next state of this one.
        window.heard.length = 0;
        const make = ([id, state]) => window.message(id, `words of ${id}`, state === "sent" ? { kind: "sent" } : state ? { kind: "reply", state, status: "Reading" } : id === "today" ? { kind: undefined, date: "Today" } : {});
        for (const { ids, props, soon } of steps) { window.thread(ids.map((x) => make([].concat(x))), { start, ...props }); if (!soon) await window.frames(); }
        return window.heard.map((x) => x.map((words) => words.replace("words of ", "")));
      }, start, steps);
      const w = (id) => [id, "working"];
      assert.deepEqual(await heard([{ ids: ["a", "b"] }]), [], `${start}: what it opens with`);
      assert.deepEqual(await heard([{ ids: [] }, { ids: ["a"] }]), [["a"]], `${start}: the first of an empty thread`);
      assert.deepEqual(await heard([{ ids: [], props: { state: "loadingEarlier" } }, { ids: ["a", "b"] }]), [], `${start}: history that fills an empty thread`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", "b", "c"] }]), [["b", "c"]], `${start}: two in one update`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", "b", w("c")] }, { ids: ["a", "b", "c"] }]), [["b"], ["c"]], `${start}: one whole and one working`);
      assert.deepEqual(await heard([{ ids: ["a", w("b"), w("c")] }, { ids: ["a", w("b"), "c"] }, { ids: ["a", "b", "c"] }]), [["c"], ["b"]], `${start}: two answers at once`);
      assert.deepEqual(await heard([{ ids: ["c", "d"] }, { ids: ["a", "b", "c", "d"] }, { ids: ["a", "b", "c", "d", "today", "e"] }]), [["e"]], `${start}: earlier ones above, then a new one`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", "b"], soon: true }, { ids: ["a", "b", "c"] }]), [["b", "c"]], `${start}: two updates before the first is said`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", "b"] }, { ids: ["a", "b"] }]), [["b"]], `${start}: drawn again`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", "b"] }, { ids: ["a"] }, { ids: ["a", "b"] }]), [["b"]], `${start}: gone and back`);
      assert.deepEqual(await heard([{ ids: ["a", "b"] }, { ids: [] }, { ids: ["a", "b"] }, { ids: ["a", "b", "c"] }]), [["c"]], `${start}: emptied and filled again, then a new one`);
      assert.deepEqual(await heard([{ ids: ["a", "c"] }, { ids: ["a", "b", "c"] }]), [], `${start}: one that is put in before the last`);
      assert.deepEqual(await heard([{ ids: ["a", w("b")] }, { ids: ["a"] }, { ids: ["a", "b"] }, { ids: ["a", w("b")] }, { ids: ["a", "b"] }]), [["b"]], `${start}: done while it was away, and done a second time`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", "b"] }, { ids: ["x", "y"] }, { ids: ["x", "y", "b"] }]), [["b"], ["b"]], `${start}: another conversation starts afresh`);
      assert.deepEqual(await heard([{ ids: ["a"] }, { ids: ["a", ["mine", "sent"]] }]), [["mine"]], `${start}: one the person sent`);
    }
  });
});

test("what is read in a Chat Thread keeps its place when earlier messages come, also under a date", { skip }, async () => {
  await inPage(async (page) => {
    await page.addScriptTag({ content: readFileSync(join(here, "keep.js"), "utf8") });
    await threadPage(page);
    for (const text of [100, 200]) for (const loading of [false, true]) {
      const [before, after, date] = await page.evaluate(async (text, loading) => {
        document.body.lastElementChild.replaceChildren();
        const many = (name, n) => Array.from({ length: n }, (_, i) => window.message(`${name}${i}`, `Number ${i}, with words enough for more than a single line of it`)), today = { id: "day", date: "Today" };
        window.thread([today, ...many("late", 12)], { text, ...(loading ? { state: "loadingEarlier" } : { earlier: "Show earlier messages" }) });
        await window.frames();
        window.scroll(window.off("day") + document.querySelector(".ds-chatThread-list").scrollTop + 4); // The date is cut by the top edge.
        await window.frames();
        const before = window.off("late0"), date = window.off("day");
        window.thread([today, ...many("early", 5), ...many("late", 12)], { text });
        await window.frames();
        return [before, window.off("late0"), date];
      }, text, loading);
      assert.ok(date < 0 && before > 0, `the date is at the top edge: ${date}, ${before}`);
      assert.ok(Math.abs(before - after) < 1, `${text}%, ${loading ? "loading" : "a button"}: from ${before} to ${after}`);
    }
  });
});

/** Runs `work(page, address)` with the gallery itself served, where `address` is that of its page. */
async function inGallery(work) {
  const port = String(7600 + (process.pid % 300)), server = spawn(process.execPath, [join(here, "../serve.mjs")], { env: { ...process.env, PORT: port, GALLERY_STATIC: "1" }, stdio: ["ignore", "pipe", "inherit"] });
  try {
    await new Promise((ready, fail) => { server.stdout.once("data", ready); server.once("exit", () => fail(new Error("the gallery's server ended"))); });
    await inPage((page) => work(page, `http://127.0.0.1:${port}/library/index.html`));
  } finally { server.kill(); }
}

test("the settings table of a component page fits a phone 320 wide", { skip }, async () => {
  await inGallery(async (page, address) => {
    await page.setViewport({ width: 320, height: 640 });
    const styles = await page.evaluate(() => window.DSLibrary.styles.map((s) => s.id));
    for (const style of styles) for (const id of ["iconButton", "tabBar", "topBar", "button"]) {
      await page.goto(`${address}?${style}${id}#page=${id}&style=${style}&mode=light`);
      const past = await page.waitForSelector(".lib-table").then(() => page.evaluate(() => Math.max(...[...document.querySelectorAll(".lib-scroll")].map((x) => x.scrollWidth - x.clientWidth))));
      assert.equal(past, 0, `${style} ${id}: the table reaches ${past} past the page`);
    }
  });
});

test("the panel over the map of refBoltRide: at 320 with text at 200% the keyboard shows every control and a press reaches it", { skip }, async () => {
  await inGallery(async (page, address) => {
    for (const height of [568, 640]) {
      await page.setViewport({ width: 320, height });
      await page.goto(`${address}?${height}#page=screen:refBoltRide&style=bolt&mode=light&text=200&bare=1`);
      await page.waitForSelector(".screen-bolt-ride");
      const frames = () => page.evaluate(() => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))));
      await frames();
      const wanted = await page.evaluate(() => {
        const controls = [...document.querySelectorAll("button")].filter((x) => x.getClientRects().length);
        controls.forEach((x, i) => { x.dataset.nth = i; x.addEventListener("click", () => { window.pressed = i; }, true); });
        return controls.map((x) => (x.getAttribute("aria-label") ?? x.textContent).trim());
      });
      assert.deepEqual(wanted.length, 7, wanted.join(", "));
      /** The control in focus, and whether its middle and both its ends in height show with nothing over them. */
      const focused = () => page.evaluate(() => {
        const el = document.activeElement, r = el.getBoundingClientRect(), x = r.left + r.width / 2;
        if (el.dataset.nth === undefined) return undefined;
        return { nth: Number(el.dataset.nth), shows: [r.top + 3, r.top + r.height / 2, r.bottom - 3].every((y) => el.contains(document.elementFromPoint(x, y))), at: [x, r.top + r.height / 2] };
      });
      for (const back of [false, true]) {
        const seen = new Set();
        await page.evaluate(() => document.activeElement.blur());
        for (let step = 0; step < 24 && seen.size < wanted.length; step++) {
          if (back) await page.keyboard.down("Shift");
          await page.keyboard.press("Tab");
          if (back) await page.keyboard.up("Shift");
          await frames();
          const at = await focused();
          if (!at) continue;
          assert.ok(at.shows, `${height}, ${back ? "backwards" : "forwards"}: "${wanted[at.nth]}" has focus and does not show`);
          await page.evaluate(() => { window.pressed = undefined; });
          await page.mouse.click(...at.at);
          assert.equal(await page.evaluate(() => window.pressed), at.nth, `${height}: a press on "${wanted[at.nth]}"`);
          seen.add(at.nth);
        }
        assert.equal(seen.size, wanted.length, `${height}, ${back ? "backwards" : "forwards"}: ${[...seen].map((i) => wanted[i]).join(", ")}`);
      }
    }
  });
});

/** In the page: `tintOf(el)` is how strong the tint on it is, and `put(html)` shows only that. */
const pressTools = () => {
  window.tintOf = (el, part) => { const look = getComputedStyle(el, part); if (part && look.content === "none") return 0; const c = (part ? look.backgroundColor : look.backgroundImage).match(/(?:rgba?|color)\([^()]*\)/)?.[0]; if (!c) return 0; const n = c.replace("srgb", "").match(/[\d.e-]+/g).map(Number); return n[3] ?? 1; };
  window.put = (html) => { document.querySelector("#at")?.remove(); const at = document.createElement("div"); at.id = "at"; at.style.cssText = "padding:24px;width:354px"; at.innerHTML = html; document.body.append(at); const parts = window.DSLibrary.components; for (const el of at.querySelectorAll("[data-ds]")) (parts.get?.(el.dataset.ds) ?? parts[el.dataset.ds])?.attach?.(el); };
};
/** Rests the mouse on the middle of the first `selector`, and gives what each of `parts` shows once it has settled. */
async function rest(page, selector, parts) {
  await page.mouse.move(1, 1);
  const { x, y } = await page.evaluate((s) => { const r = document.querySelector(s).getBoundingClientRect(); return { x: r.x + r.width / 2, y: r.y + r.height / 2 }; }, selector);
  await page.mouse.move(x, y);
  return page.evaluate(async (all) => { await Promise.all(document.getAnimations().filter((a) => a instanceof CSSTransition).map((a) => a.finished.catch(() => {}))); return all.map((p) => { const [s, pseudo] = p.split("::"); return window.tintOf(document.querySelector(s), pseudo && `::${pseudo}`); }); }, parts);
}
const near = (a, b, what) => assert.ok(Math.abs(a - b) < 0.0021, `${what}: ${a}, not ${b}`);

test("under a pointer what can be pressed has half of its press, on its own shape, and never after a touch", { skip }, async () => {
  await inPage(async (page) => {
    await page.evaluate(pressTools);
    for (const style of ["opencode", "hex", "linear", "bolt"]) {
      const full = await page.evaluate((id) => window.DSLibrary.createContext({ style: id }).style.state, style), half = (full.press === "sink" ? 0.12 : full.pressedOverlay) / 2;
      const draw = (id, props, mode) => page.evaluate((s, i, p) => { const ctx = window.DSLibrary.createContext({ style: s, mode: "light" }); window.put(ctx.scope(ctx.render(i, p))); }, style, id, props, mode);
      for (const [id, props, on, shows] of [
        ["button", { label: "Go" }, ".ds-button", ".ds-button"],
        ["listItem", { title: "Row" }, ".ds-listItem", ".ds-listItem"],
        ["checkbox", { label: "Agree" }, ".ds-checkbox", ".ds-checkbox-box"],
        ["mediaTile", { title: "Album" }, ".ds-mediaTile", ".ds-mediaTile-picture::after"],
        ["dateTimePicker", { kind: "date" }, ".ds-date-day", ".ds-date-day > span"],
      ]) {
        await draw(id, props);
        near((await rest(page, on, [shows]))[0], half, `${style} ${id}`);
        await page.evaluate(() => document.documentElement.setAttribute("data-ds-touch", ""));
        near((await rest(page, on, [shows]))[0], 0, `${style} ${id} after a touch`);
        await page.evaluate(() => document.documentElement.removeAttribute("data-ds-touch"));
        await page.mouse.move(1, 1);
      }
      await draw("button", { label: "Go", state: "pressed" });
      near((await rest(page, ".ds-button", [".ds-button"]))[0], full.press === "sink" ? 0 : full.pressedOverlay, `${style}: a press is not added to`);
      for (const state of ["disabled", "loading"]) {
        await draw("button", { label: "Go", state });
        near((await rest(page, ".ds-button", [".ds-button"]))[0], 0, `${style} ${state}`);
        assert.equal(await page.evaluate(() => { const r = document.querySelector(".ds-button").getBoundingClientRect(); return getComputedStyle(document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2)).cursor; }), "auto", `${style} ${state}: no hand`);
      }
    }
    // It comes over quick, also where the tint has a part of its own that is not there at rest.
    for (const [id, props, on, part] of [["button", { label: "Go" }, ".ds-button", undefined], ["mediaTile", { title: "Album" }, ".ds-mediaTile", "::after"]]) {
      await page.mouse.move(1, 1);
      await page.evaluate((i, p) => { const ctx = window.DSLibrary.createContext({ style: "opencode" }); window.put(ctx.scope(ctx.render(i, p))); window.came = []; document.addEventListener("transitionrun", (e) => { if (e.propertyName === "--ds-tint-on") window.came.push(e.pseudoElement); }); }, id, props);
      await rest(page, on, []);
      assert.ok((await page.evaluate(() => window.came)).includes(part ?? ""), `${id} fades in`);
    }
    // The innermost thing only: a row under its own Switch shows nothing.
    await page.evaluate(() => { const ctx = window.DSLibrary.createContext({ style: "opencode" }); window.put(ctx.scope(`<div class="ds-press" data-ds-press="overlay" id="row" style="padding:20px">${ctx.render("switch", { state: "off" })}</div>`)); });
    const [row, track] = await rest(page, ".ds-switch", ["#row", ".ds-switch-track"]);
    near(row, 0, "the row round a Switch"); assert.ok(track > 0, "the Switch itself");
  });
});

test("a press is there at once and leaves over quick with the style's easing, or at once with less motion", { skip }, async () => {
  await inPage(async (page) => {
    await page.evaluate(pressTools);
    const run = (style, id, props, hold, part) => page.evaluate((s, i, p, h, w) => {
      const ctx = window.DSLibrary.createContext({ style: s, mode: "light" }); window.put(ctx.scope(ctx.render(i, p)));
      const held = document.querySelector(h), [sel, pseudo] = w.split("::"), el = document.querySelector(sel), tint = () => window.tintOf(el, pseudo && `::${pseudo}`);
      const before = tint(), unpainted = pseudo ? getComputedStyle(el, `::${pseudo}`).content === "none" : getComputedStyle(el).backgroundImage === "none"; held.dataset.touched = "1"; const down = tint();
      held.dataset.leaving = "press"; held.removeAttribute("data-touched"); tint();
      const fades = document.getAnimations().filter((a) => a.transitionProperty === "--ds-tint-on" && a.effect.target === el), all = document.getAnimations().filter((a) => ["--ds-tint-on", "scale"].includes(a.transitionProperty)).map((a) => a.effect.getTiming());
      const half = fades.map((a) => { a.pause(); a.currentTime = ctx.style.motion.quick / 3; return tint(); })[0];
      for (const a of document.getAnimations()) if (a instanceof CSSTransition) a.finish();
      held.removeAttribute("data-leaving");
      return { before, unpainted, down, half, after: tint(), quick: ctx.style.motion.quick, easing: `cubic-bezier(${ctx.style.motion.easing.join(", ")})`, times: all.map((t) => [t.duration, t.easing]), full: ctx.style.state.pressedOverlay };
    }, style, id, props, hold, part);
    const cases = [["button", { label: "Go" }, ".ds-button", ".ds-button"], ["switch", { state: "off" }, ".ds-switch", ".ds-switch-track"], ["checkbox", { label: "Agree" }, ".ds-checkbox", ".ds-checkbox-box"], ["mediaTile", { title: "Album" }, ".ds-mediaTile", ".ds-mediaTile-picture::after"], ["dateTimePicker", { kind: "date" }, ".ds-date-day", ".ds-date-day > span"]];
    for (const style of ["opencode", "hex", "linear"]) for (const [id, ...rest] of cases) {
      const r = await run(style, id, ...rest), at = `${style} ${id}`;
      near(r.before, 0, `${at} at rest`); assert.ok(r.unpainted, `${at} at rest has no picture to draw`); near(r.down, r.full, `${at} pressed`); near(r.after, 0, `${at} after`);
      assert.ok(r.half > 0 && r.half < r.full, `${at} fades: ${r.half}`);
      for (const [duration, easing] of r.times) assert.deepEqual([duration, easing], [r.quick, r.easing], at);
    }
    await page.emulateMediaFeatures([{ name: "prefers-reduced-motion", value: "reduce" }]);
    for (const [id, ...rest] of cases) { const r = await run("opencode", id, ...rest); near(r.down, r.full, `${id} pressed, less motion`); assert.equal(r.times.length, 0, `${id} moves with less motion`); }
  });
});

test("on glass a pointer adds half way to the strongest wash, and no moment is stronger than that", { skip }, async () => {
  await inPage(async (page) => {
    await page.evaluate(pressTools);
    // Everything the text colour lays over the glass at one place, from the surface down to `el`.
    await page.evaluate(() => { window.stacked = (el) => { let clear = 1; for (let at = el; at && !at.matches(".ds-root"); at = at.parentElement) { const bg = getComputedStyle(at).backgroundColor, n = bg.replace("srgb", "").match(/[\d.e-]+/g)?.map(Number) ?? []; if (!at.matches(".ds-glass")) clear *= 1 - (bg.startsWith("rgb(") ? 1 : n[3] ?? 1); if (at.matches(".ds-press")) clear *= 1 - window.tintOf(at); } return 1 - clear; }; });
    const glass = (id, props, more = "") => page.evaluate((i, p, m) => { const ctx = window.DSLibrary.createContext({ style: "opencode", mode: "dark" }).withSettings(i, { material: "glass", ...m.settings }); const inside = m.row ? ctx.on(true).render("listItem", { title: "Row", trailing: ctx.on(true).render("tag", { label: "New", tone: "neutral" }) }) : undefined; window.put(ctx.scope(ctx.render(i, { ...p, ...(inside ? { content: inside } : {}) }))); }, id, props, more || {});
    await glass("tabBar", { selected: 0, items: ["home", "search", "bell"].map((g) => ({ glyph: g, label: g })) }, { settings: { indicator: "pill", selectedColor: "text" } });
    assert.ok(await page.evaluate(() => !!document.querySelector(".ds-glass")), "a Tab Bar on glass");
    near((await rest(page, ".ds-tabBar-item:nth-of-type(2)", [".ds-tabBar-item:nth-of-type(2)"]))[0], 0.06, "an item on the plain surface");
    near((await rest(page, ".ds-tabBar-item[aria-current]", [".ds-tabBar-item[aria-current]"]))[0], 0, "the current item");
    await page.evaluate(() => {
      const ctx = window.DSLibrary.createContext({ style: "opencode", mode: "dark" }).withSettings("surface", { material: "glass" }), on = ctx.on(true);
      window.put(ctx.scope(`<div ${ctx.look({ class: "ds-surface", fill: "surface", glass: true, ground: true })}>${on.render("button", { label: "Wash", emphasis: "secondary" })}<div id="holds" ${on.look({ press: true })} style="padding:16px"><span id="own" ${on.look({ fill: "surface", ground: true })}>own wash</span></div></div>`));
    });
    const most = () => page.evaluate(() => Math.max(...[...document.querySelectorAll("#at .ds-glass *")].map(window.stacked)));
    await rest(page, ".ds-button", []);
    const wash = await page.evaluate(() => { const b = document.querySelector(".ds-button"); return window.stacked(b); });
    assert.ok(wash > 0.03 && wash <= 0.121, `a wash under a pointer: ${wash}`);
    await rest(page, "#own", []);
    assert.ok((await most()) <= 0.121, "a wash in what a pointer is on");
    await page.mouse.move(1, 1);
    // Letting go: the wash inside waits until the press has gone. DSLibrary.fadeOut says data-leaving for that long.
    const strongest = await page.evaluate(() => {
      const holds = document.querySelector("#holds"), own = document.querySelector("#own");
      holds.dataset.touched = "1"; const down = window.stacked(own); holds.removeAttribute("data-touched"); holds.dataset.leaving = "press";
      window.stacked(own); let most = down;
      for (const a of document.getAnimations().filter((x) => x.transitionProperty === "--ds-tint-on")) { a.pause(); const end = a.effect.getTiming().duration; for (let t = 0; t <= end; t += end / 20) { a.currentTime = t; most = Math.max(most, window.stacked(own)); } a.finish(); }
      holds.removeAttribute("data-leaving"); return [down, most, window.stacked(own)];
    });
    near(strongest[0], 0.12, "pressed"); assert.ok(strongest[1] <= 0.121, `while it leaves: ${strongest[1]}`); assert.ok(strongest[2] > 0.05, `its own wash is back: ${strongest[2]}`);
  });
});

test("on glass a press and what lies in it never pass the strongest wash together, whatever the pointer does while the press leaves", { skip }, async () => {
  await inGallery(async (page, address) => {
    await page.goto(`${address}#page=button&style=opencode&mode=dark`);
    await page.waitForSelector(".lib-specimen");
    await page.evaluate(() => {
      const ctx = window.DSLibrary.createContext({ style: "opencode", mode: "dark" }).withSettings("surface", { material: "glass" }), on = ctx.on(true), at = document.createElement("div");
      at.style.cssText = "position:fixed;inset:0;z-index:99;padding:40px";
      // Slower than the style's, for more frames of it.
      at.innerHTML = ctx.scope(`<div ${ctx.look({ class: "ds-surface", fill: "surface", glass: true, ground: true })}><div id="holds" ${on.look({ press: true })}><span id="neutral" ${on.look({ fill: "surface", ground: true })}>neutral</span><span id="selected" style="background-color:var(--ds-wash-selected)">selected</span></div></div>`);
      document.body.append(at);
      const holds = document.querySelector("#holds");
      holds.style.cssText += ";padding:30px;--ds-motion-quick:300ms";
      const alpha = (c) => { const n = c?.replace("srgb", "").match(/[\d.e-]+/g)?.map(Number); return n ? n[3] ?? 1 : 0; };
      const tint = () => { const image = getComputedStyle(holds).backgroundImage; return image === "none" ? 0 : alpha(image.match(/(?:rgba?|color)\([^()]*\)/)[0]); };
      window.sums = () => { const under = 1 - tint(); return { tint: 1 - under, leaving: holds.dataset.leaving, ...Object.fromEntries(["neutral", "selected"].map((id) => [id, 1 - under * (1 - alpha(getComputedStyle(document.querySelector(`#${id}`)).backgroundColor))])) }; };
      window.watch = () => { window.frames = []; const mine = (window.turn = (window.turn ?? 0) + 1), look = () => { if (window.turn !== mine) return; window.frames.push(window.sums()); requestAnimationFrame(look); }; look(); };
      /** Waits for a frame in which the press has begun to leave and is not gone. */
      window.leaves = () => new Promise((done) => { const look = () => { const { tint, leaving } = window.sums(); if (leaving === "press" && tint < 0.115 && tint > 0.02) done(); else requestAnimationFrame(look); }; look(); });
      window.rests = () => new Promise((done) => { let still = 0; const look = () => { still = window.sums().tint === 0 && !holds.dataset.leaving && !holds.dataset.touched ? still + 1 : 0; if (still > 3) done(); else requestAnimationFrame(look); }; look(); });
    });
    const rest = await page.evaluate(() => window.sums()), { x, y } = await page.evaluate(() => { const r = document.querySelector("#holds").getBoundingClientRect(); return { x: r.x + 10, y: r.y + 10 }; });
    assert.ok(rest.tint === 0 && rest.neutral > 0.05 && rest.selected > 0.11, JSON.stringify(rest));
    const touch = await page.createCDPSession(), finger = (type) => touch.send("Input.dispatchTouchEvent", { type, touchPoints: type === "touchStart" ? [{ x, y }] : [] });
    const leaves = () => page.evaluate(() => window.leaves()), into = () => page.mouse.move(x, y), out = () => page.mouse.move(2, 2), click = async () => { await page.mouse.down(); await page.mouse.up(); };
    for (const [name, act] of [
      ["let go, then out", async () => { await into(); await click(); await leaves(); await out(); }],
      ["out, in and out again", async () => { await into(); await click(); await leaves(); await out(); await into(); await out(); }],
      ["let go outside", async () => { await into(); await page.mouse.down(); await out(); await page.mouse.up(); }],
      ["let go and stay, then out", async () => { await into(); await click(); await page.waitForFunction(() => window.sums().leaving === "press"); await page.waitForFunction(() => !window.sums().leaving); await out(); }],
      ["only over it", async () => { await into(); await page.waitForFunction(() => window.sums().tint > 0.05); await out(); }],
      ["a finger", async () => { await finger("touchStart"); await finger("touchEnd"); }],
      ["a finger that is cancelled", async () => { await finger("touchStart"); await finger("touchCancel"); }],
    ]) {
      await page.evaluate(() => window.watch());
      await act();
      await page.evaluate(() => window.rests());
      const seen = await page.evaluate(() => window.frames), most = (id) => Math.max(...seen.map((f) => f[id])), partly = seen.filter((f) => f.tint > 0.005 && f.tint < 0.115).length;
      assert.ok(partly >= 3, `${name}: ${partly} frames of the fade`);
      for (const id of ["neutral", "selected"]) assert.ok(most(id) <= 0.1215, `${name}, ${id}: ${most(id).toFixed(4)}`);
      assert.deepEqual(await page.evaluate(() => window.sums()), rest, `${name}: as before`);
    }
  });
});

test("what moves takes the style's own time, and with reduced motion nothing does", { skip }, async () => {
  await inPage(async (page) => {
    await page.evaluate(pressTools);
    /** The time of every transition a component has at rest and pressed, by property. The parts a script makes are named by hand. */
    const times = (style) => page.evaluate((id) => {
      const ctx = window.DSLibrary.createContext({ style: id }), found = {};
      for (const part of ["segmentedControl", "pageIndicator", "progressBar", "progressRing", "treeRow", "actionTile", "selectableCard", "button", "iconButton", "fab", "listItem", "swipeActions"]) for (const state of ["default", "pressed"]) {
        window.put(ctx.scope(ctx.render(part, { state }) + (part === "segmentedControl" ? `<div class="ds-segmentedControl" data-set-thumb-motion="slide"><i class="ds-segment-thumb"></i></div>` : "")));
        for (const el of document.querySelectorAll("#at *")) {
          const css = getComputedStyle(el), long = css.transitionDuration.split(", ");
          css.transitionProperty.split(", ").forEach((property, i) => { const ms = parseFloat(long[i % long.length]) * 1000; if (ms) found[`${part} ${state} ${property}`] = Math.round(ms); });
        }
      }
      return found;
    }, style);
    await say(page, "opencode", "moves", { segmentedControl: { thumb: { ms: 180, curve: "out" } }, pageIndicator: { mark: { ms: 200, curve: "inOut" } }, progressBar: { fill: { ms: 250, curve: "out" } }, actionTile: { press: { spring: 260, damping: 0.62 } } });
    const own = await times("opencode"), other = await times("linear");
    assert.equal(own["segmentedControl default left"], 180);
    assert.equal(own["pageIndicator default width"], 200);
    assert.equal(own["progressBar default inline-size"], 250);
    assert.equal(own["treeRow default rotate"], 200);
    assert.ok(own["actionTile pressed scale"] > 260, "a spring lasts until it rests");
    assert.deepEqual(Object.keys({ ...own, ...other }).filter((x) => / pressed --ds-tint-on$/.test(x) && !/segmentedControl|swipeActions/.test(x)), [], "a press has its full colour at once");
    assert.deepEqual(Object.keys(other).filter((x) => / pressed scale$/.test(x) && !/segmentedControl|swipeActions|pageIndicator|progress/.test(x)), [], "and its size, where the style says nothing");
    await page.emulateMediaFeatures([{ name: "prefers-reduced-motion", value: "reduce" }]);
    for (const style of await page.evaluate(() => window.DSLibrary.styles.map((x) => x.id))) assert.deepEqual(await times(style), {}, style);
  });
});

test("a menu runs its item before or after it closes, stands where it is told, and a context menu opens at the pointer", { skip }, async () => {
  await inPage(async (page) => {
    const open = (settings, props) => page.evaluate((s, p) => {
      const ctx = window.DSLibrary.createContext({ style: "linear" }).withSettings("menu", s);
      document.body.innerHTML = `<div style="padding:200px 90px">${ctx.scope(ctx.render("menu", p))}</div>`;
      const el = document.querySelector('[data-ds="menu"]'), menu = el.querySelector(".ds-menu-panel"), said = [];
      window.DSLibrary.components.get("menu").attach(el);
      menu.showPopover();
      return new Promise((done) => setTimeout(() => {
        const [a, m] = [el.querySelector(":scope > .ds-button"), menu].map((x) => x.getBoundingClientRect());
        menu.addEventListener("ds-run", () => said.push(menu.matches(":popover-open") ? "open" : "closed"));
        menu.querySelector(".ds-menu-item").click();
        done({ said, start: Math.round(m.left - a.left), end: Math.round(m.right - a.right), under: Math.round(m.top - a.bottom), over: Math.round(a.top - m.bottom), before: Math.round(a.left - m.right), tops: Math.round(m.top - a.top) });
      }, 60));
    }, settings, props);
    const below = await open({}, {}), first = await open({ runs: "beforeClose" }, { placement: "belowEnd" }), above = await open({}, { placement: "above" });
    assert.deepEqual([below.said, first.said], [["closed"], ["open"]]);
    assert.deepEqual([below.start, below.under], [0, 4]);
    assert.ok(first.under === 4 && above.over === 4 && above.start === 0, JSON.stringify([first, above]));
    const at = await page.evaluate(() => {
      const ctx = window.DSLibrary.createContext({ style: "linear" });
      document.body.innerHTML = `<div style="padding:200px 20px">${ctx.scope(ctx.render("contextMenu", { at: "pointer" }))}</div>`;
      const el = document.querySelector('[data-ds="contextMenu"]');
      window.DSLibrary.components.get("contextMenu").attach(el);
      const r = el.querySelector("button").getBoundingClientRect();
      return { x: Math.round(r.left + 40), y: Math.round(r.top + 10) };
    });
    await page.mouse.click(at.x, at.y, { button: "right" });
    await new Promise((r) => setTimeout(r, 80));
    const corner = await page.evaluate(() => { const r = document.querySelector(".ds-menu-panel:popover-open").getBoundingClientRect(); return { x: Math.round(r.left), y: Math.round(r.top) }; });
    assert.deepEqual(corner, at);
  });
});

test("a Card's line takes no room over or on its edge, and a deep Tree Row moves in as far as the style lets it", { skip }, async () => {
  await inPage(async (page) => {
    const [cards, rows] = await page.evaluate(() => {
      const draw = (id, settings, props, part) => {
        const ctx = window.DSLibrary.createContext({ style: "opencode" }).withSettings(id === "statTile" ? "card" : id, settings);
        document.body.innerHTML = `<div style="width:320px">${ctx.scope(ctx.render(id, props))}</div>`;
        const el = document.querySelector(`[data-ds="${id}"]`), box = el.getBoundingClientRect(), at = el.querySelector(part).getBoundingClientRect(), line = getComputedStyle(el, "::after");
        return [at.left - box.left, box.height, line.content === "none" ? null : parseFloat(line.left)];
      };
      const places = ["beside", "over", "edge"];
      return [["card", "statTile"].map((id) => places.map((strokePlace) => draw(id, { strokePlace, stroke: "thick" }, {}, id === "card" ? ".ds-card-body" : ".ds-statTile-label"))),
        ["share", "none"].map((indentLimit) => draw("treeRow", { indentLimit }, { title: "Mill", depth: 14 }, ".ds-tree-title")[0])];
    });
    for (const [beside, over, edge] of cards) {
      assert.deepEqual([beside[0] - over[0], beside[1] - over[1]], [2, 4]);
      assert.deepEqual([over[0], over[1]], [edge[0], edge[1]]);
      assert.deepEqual([beside[2], over[2], edge[2]], [null, 0, -1]);
    }
    assert.ok(rows[1] - rows[0] > 90, `${rows}`);
  });
});

test("a Split Pane follows the finger and closes when it lifts, at a tap and by key, and leaves no handle where the style says so", { skip }, async () => {
  await inPage(async (page) => {
    await page.setViewport({ width: 1000, height: 500 });
    await say(page, "opencode", "between", { splitPane: { most: 480, leastSecond: 0, closeAt: 220 } });
    const ITS = { grab: "handle", tap: "toggles" };
    const put = (style, settings, props) => page.evaluate((id, s, p) => {
      const ctx = window.DSLibrary.createContext({ style: id }).withSettings("splitPane", s);
      document.body.innerHTML = `<div style="position:fixed;inset:0">${ctx.scope(`<div style="height:400px">${ctx.render("splitPane", { primary: "<div>list</div>", secondary: "<button>open</button>", hint: "Drag", ...p })}</div>`)}</div>`;
      const el = document.querySelector(".ds-splitPane");
      window.told = [];
      el.addEventListener("ds-pane", (e) => window.told.push([e.detail.width, e.detail.collapsed]));
      window.DSLibrary.components.get("splitPane").attach(el);
    }, style, settings, props);
    const read = () => page.evaluate(() => {
      const el = document.querySelector(".ds-splitPane"), [first, divider, second] = [...el.children].map((x) => x.getBoundingClientRect());
      const grip = el.querySelector(".ds-splitPane-divider > i").getBoundingClientRect();
      return { left: Math.round(el.getBoundingClientRect().left), width: Math.round(first.width), first: Math.round(first.right - el.getBoundingClientRect().left), line: Math.round(divider.width), second: Math.round(second.left - el.getBoundingClientRect().left), closed: el.hasAttribute("data-closed"), x: grip.left + grip.width / 2, y: grip.top + grip.height / 2, told: window.told, focus: document.activeElement.textContent, inner: Math.round(el.children[0].firstElementChild.getBoundingClientRect().width) };
    });
    const rest = () => new Promise((r) => setTimeout(r, 450));
    for (const closing of ["slide", "cover"]) {
      const drag = async (by, up = true) => { const { x, y } = await read(); await page.mouse.move(x, y); await page.mouse.down(); await page.mouse.move(x + by, y, { steps: 4 }); if (up) { await page.mouse.up(); await rest(); } };
      await put("opencode", { ...ITS, closing }, {});
      assert.equal((await read()).first, 360, closing);
      await drag(60);
      assert.deepEqual((await read()).told, [[420, false]], closing);
      await drag(400);
      assert.equal((await read()).first, 480, `${closing}: no wider than its most`);
      await drag(-240, false);
      const held = await read();
      assert.deepEqual([held.first, held.closed, held.inner], [240, false, 280], `${closing}: cut and not squeezed`);
      await page.mouse.up();
      await rest();
      assert.equal((await read()).first, 280, `${closing}: over closeAt it goes to its least`);
      await drag(-100);
      const shut = await read();
      assert.deepEqual([shut.closed, shut.line, shut.second], [true, 0, 0], closing);
    }
    await put("opencode", ITS, { width: 300 });
    const { x, y } = await read();
    await page.mouse.click(x, y);
    await rest();
    assert.deepEqual([(await read()).closed, (await read()).told], [true, [[300, true]]], "a tap closes it");
    await put("opencode", ITS, {});
    await page.focus(".ds-splitPane-divider");
    await page.keyboard.press("ArrowRight");
    assert.deepEqual((await read()).told, [[384, false]]);
    await page.keyboard.press("Enter");
    await rest();
    assert.equal((await read()).focus, "open", "focus does not stay on a divider that is gone");
    await put("linear", {}, {});
    const other = await read();
    await page.mouse.click(other.x, 200);
    assert.equal((await read()).closed, false, "elsewhere a tap closes nothing");
    await put("opencode", ITS, { collapsed: true });
    assert.deepEqual([(await read()).closed, (await read()).focus.length > 0], [true, true], "it may start closed, with the focus elsewhere");
    await put("opencode", ITS, { dividerRoom: 32, locked: true });
    assert.equal((await read()).line, 32);
  });
});

test("a clipped label ends with a whole word, and a Key Value Row shares its room as the style says", { skip }, async () => {
  await inPage(async (page) => {
    const read = (inlineOverflow) => page.evaluate((said) => {
      const ctx = window.DSLibrary.createContext({ style: "opencode" }).withSettings("keyValueRow", { inlineOverflow: said });
      document.body.innerHTML = `<div style="width:320px">${ctx.scope(ctx.render("keyValueRow", { key: "Address of the harbour", value: "https://harbour.example.com/walks/along/the/shore/in/spring" }))}</div>`;
      const row = document.querySelector(".ds-keyValueRow");
      window.DSLibrary.components.get("keyValueRow").attach(row);
      const [r, k, v] = [row, ...row.children].map((x) => x.getBoundingClientRect()), css = getComputedStyle(row);
      return { key: Math.round(k.width), oneLine: k.height < 30, half: (row.clientWidth - parseFloat(css.columnGap)) / 2, inside: v.right <= r.right + 1 && v.left >= k.right, beside: Math.abs(v.top - k.top) < 4 };
    }, inlineOverflow);
    const squeeze = await read("squeeze"), halves = await read("halves");
    for (const x of [squeeze, halves]) assert.ok(x.inside && x.beside, JSON.stringify(x));
    assert.ok(squeeze.oneLine && halves.key <= halves.half + 1, JSON.stringify([squeeze, halves]));
    const tags = await page.evaluate(() => ["ellipsis", "clip"].map((labelCut) => {
      const ctx = window.DSLibrary.createContext({ style: "opencode" }).withSettings("tag", { labelCut });
      document.body.innerHTML = `<div style="width:90px">${ctx.scope(ctx.render("tag", { size: "small", label: "Waiting for everybody", maxLines: 1 }))}</div>`;
      const words = document.querySelector(".ds-tag > span"), css = getComputedStyle(words);
      return [words.clientHeight <= parseFloat(css.lineHeight) + 1, css.whiteSpace, css.textOverflow];
    }));
    assert.deepEqual(tags, [[true, "nowrap", "ellipsis"], [true, "normal", "clip"]]);
  });
});

test("the tint of an Inline Notice is laid over the page, or lets its place through", { skip }, async () => {
  await inPage(async (page) => {
    const [opaque, open] = await page.evaluate(() => ["opaque", "seeThrough"].map((ground) => {
      const ctx = window.DSLibrary.createContext({ style: "opencode" }).withSettings("inlineNotice", { fill: "tint", ground });
      document.body.innerHTML = ctx.scope(ctx.render("inlineNotice", { tone: "danger", title: "Late" }));
      const css = getComputedStyle(document.querySelector(".ds-inlineNotice"));
      return { alpha: /\/ 0?\.\d+\)|rgba\(.*0?\.\d+\)/.test(css.backgroundColor), layer: css.backgroundImage !== "none" };
    }));
    assert.deepEqual([opaque, open], [{ alpha: false, layer: true }, { alpha: true, layer: false }]);
  });
});

test("the action of an Inline Notice stays beside the words where the style says so", { skip }, async () => {
  await inPage(async (page) => {
    const read = (actionOverflow) => page.evaluate((said) => {
      const ctx = window.DSLibrary.createContext({ style: "opencode" }).withSettings("inlineNotice", { actionPlace: "end", actionOverflow: said });
      document.body.innerHTML = `<div style="width:260px">${ctx.scope(ctx.render("inlineNotice", { emphasis: "plain", title: "", body: "Thunderstorms-are-likely today", action: "button", actionLabel: "Weather and tide tables" }))}</div>`;
      const [notice, words, action] = [".ds-inlineNotice", ".ds-inlineNotice-text", ".ds-inlineNotice-button"].map((x) => document.querySelector(x).getBoundingClientRect());
      return { beside: action.left >= words.right && action.top < words.bottom, inside: action.right <= notice.right + 1, action: Math.round(action.width), row: Math.round(notice.width) };
    }, actionOverflow);
    const under = await read("under"), squeeze = await read("squeeze"), halves = await read("halves");
    assert.deepEqual([under.beside, squeeze.beside, halves.beside], [false, true, true], JSON.stringify([under, squeeze, halves]));
    assert.ok(squeeze.inside && halves.inside && squeeze.action > halves.action && halves.action <= (halves.row - 12) / 2 + 1, JSON.stringify([squeeze, halves]));
  });
});

test("`trackCut: all` cuts the shadow of a segment at the track, not its focus ring, and the segments still stack", { skip }, async () => {
  await inPage(async (page) => {
    const draw = (settings, props = {}) => page.evaluate((s, p) => {
      const ctx = window.DSLibrary.createContext({ style: "linear" }).withSettings("segmentedControl", { track: "sunken", indicator: "raised", ...s });
      document.body.innerHTML = ctx.scope(`<div style="width:240px">${ctx.render("segmentedControl", { width: "fill", ...p })}</div>`);
      const el = document.querySelector('[data-ds="segmentedControl"]');
      window.DSLibrary.components.get("segmentedControl").attach(el);
      return new Promise((done) => setTimeout(() => done([getComputedStyle(el).overflowX, el.hasAttribute("data-stacked")]), 60));
    }, settings, props);
    const long = { segments: ["Everything", "Unanswered", "Finished"].map((label) => ({ label: label.repeat(2) })) };
    assert.deepEqual(await draw({}), ["visible", false]);
    assert.deepEqual(await draw({ trackCut: "all", track: "none" }), ["visible", false]);
    assert.deepEqual(await draw({ trackCut: "all" }, long), ["clip", true]);
    assert.deepEqual(await draw({ trackCut: "all" }), ["clip", false]);
    await page.keyboard.press("Tab");
    assert.equal(await page.evaluate(() => getComputedStyle(document.querySelector('[data-ds="segmentedControl"]')).overflowX), "visible");
  });
});

/** Overlays that work, for the tests on what closes them. `html` is source that makes HTML from `ctx`; every component in it is attached, inside out. */
const overlays = (page) => {
  const rest = () => new Promise((done) => setTimeout(done, 80)); // Long enough with reduced motion, which the tests ask for.
  const middle = (selector) => page.evaluate((q) => { const r = document.querySelector(q).getBoundingClientRect(); return [r.left + r.width / 2, r.top + r.height / 2]; }, selector);
  return {
    put: async (style, html) => {
      await page.emulateMediaFeatures([{ name: "prefers-reduced-motion", value: "reduce" }]);
      await page.evaluate((id, make) => {
      const l = window.DSLibrary, ctx = l.createContext({ style: id });
      document.querySelectorAll("dialog[open]").forEach((x) => x.close());
      document.body.innerHTML = ctx.scope(`<div style="padding:260px 60px 0"><button id="before">Before</button>${new Function("ctx", `return ${make}`)(ctx)}<button id="after">After</button></div>`);
      window.taps = 0;
      document.querySelector("#before").addEventListener("click", () => { window.taps += 1; });
      document.querySelectorAll("[data-ds]").forEach((el) => l.components.get(el.dataset.ds)?.attach?.(el));
      }, style, html);
    },
    click: async (selector, button = "left") => { await page.mouse.click(...await middle(selector), { button }); await rest(); },
    tap: async (x, y) => { await page.mouse.click(x, y); await rest(); },
    press: async (key, shift) => { if (shift) await page.keyboard.down("Shift"); await page.keyboard.press(key); if (shift) await page.keyboard.up("Shift"); },
    rest,
    /** What is open, the lowest first, then what has focus: `in` the overlay it is in, or `at` the component whose opener it is. */
    now: () => page.evaluate(() => {
      const id = (x) => x.closest("[data-ds]:not(.ds-button, .ds-iconButton, .ds-listItem)")?.dataset.ds, at = document.activeElement, on = at.closest("dialog[open], [popover]:popover-open");
      return [...[...document.querySelectorAll("dialog[open], [popover]:popover-open")].map(id), at === document.body ? "nothing" : on ? `in ${id(on)}` : `at ${id(at) ?? at.id}`].join(" ");
    }),
  };
};
const OPENS = { contextMenu: ".ds-contextMenu-target button", popover: '[data-ds="popover"] > button' }, opens = (id) => OPENS[id] ?? `[data-ds="${id}"] > .ds-button`;

test("an overlay takes focus, keeps Tab, and gives focus back however it closes", { skip }, async () => {
  // Whether a tap outside closes it.
  const ALL = [["bottomSheet", {}, true], ["dialog", { kind: "alert" }, false], ["dialog", { kind: "confirm" }, true], ["dialog", { kind: "destructive" }, false], ["modal", {}, false], ["navigationDrawer", {}, true], ["imageViewer", {}, false], ["menu", {}, true], ["popover", {}, true], ["contextMenu", {}, true]];
  await inPage(async (page) => {
    const { put, click, tap, press, rest, now } = overlays(page), found = [];
    for (const [id, props, closes] of ALL) {
      const open = async () => { await put("opencode", `ctx.render(${JSON.stringify(id)}, ${JSON.stringify(props)})`); await click(opens(id), id === "contextMenu" ? "right" : "left"); };
      const is = async (want, when) => { const got = await now(); if (got !== want) found.push(`${id} ${props.kind ?? ""} ${when}: ${got}, not ${want}`); };
      const inside = `${id} in ${id}`, gone = `at ${id}`;
      await open();
      await is(inside, "open");
      for (const back of [false, true]) for (let i = 0; i < 12; i++) { await press("Tab", back); await is(inside, `${back ? "Shift+" : ""}Tab ${i + 1}`); }
      await press("Escape");
      await rest();
      await is(gone, "Escape");
      await open();
      await tap(395, 5);
      await is(closes ? gone : inside, "a tap outside");
    }
    assert.deepEqual(found, []);
  });
});

test("Escape and a tap outside close the overlay on top and nothing under it", { skip }, async () => {
  await inPage(async (page) => {
    const { put, click, tap, press, rest, now } = overlays(page), found = [];
    for (const under of ["bottomSheet", "modal"]) for (const [over, props] of [["dialog", { kind: "confirm" }], ["menu", {}], ["popover", {}], ["bottomSheet", { title: "On top" }], ["modal", { title: "On top" }]]) {
      const both = async () => {
        await put("opencode", `ctx.render("${under}", { content: '<div class="nest">' + ctx.render("${over}", ${JSON.stringify(props)}) + "</div>", actions: [] })`);
        await click(opens(under));
        await click(`.nest ${opens(over)}`);
      };
      const is = async (want, when) => { const got = await now(); if (got !== want) found.push(`${over} on ${under}, ${when}: ${got}, not ${want}`); };
      const two = `${under} ${over} in ${over}`, one = `${under} in ${under}`, back = () => page.evaluate((q) => document.activeElement === document.querySelector(q), `.nest ${opens(over)}`);
      await both();
      await is(two, "open");
      for (let i = 0; i < 6; i++) { await press("Tab"); await is(two, `Tab ${i + 1}`); }
      await press("Escape");
      await rest();
      await is(one, "Escape");
      if (!await back()) found.push(`${over} on ${under}, Escape: focus is not at its opener`);
      await press("Escape");
      await rest();
      await is(`at ${under}`, "Escape twice");
      await both();
      await tap(395, 5);
      await is(over === "modal" ? two : one, "a tap outside");
      if (over !== "modal" && !await back()) found.push(`${over} on ${under}, a tap outside: focus is not at its opener`);
      // Its own button closes it alone as well.
      if (over !== "dialog" && over !== "modal") continue;
      await both();
      await click(`.nest .ds-${over}-panel ${over === "dialog" ? ".ds-overlay-actions button" : ".ds-modal-bar button"}`);
      await is(one, "its own button");
    }
    assert.deepEqual(found, []);
  });
});

test("the words of a menu are no wider than its style says: a longer name takes a second line, or is cut", { skip }, async () => {
  await inPage(async (page) => {
    const words = (width, labelCut) => page.evaluate((width, labelCut) => {
      const own = window.DSLibrary.styles.find((x) => x.id === "opencode"), { labelWidth, ...rest } = own.between.menu;
      own.between = { ...own.between, menu: width ? { ...rest, labelWidth: width } : rest };
      const ctx = window.DSLibrary.createContext({ style: "opencode" });
      document.body.innerHTML = `<div style="width:402px">${ctx.scope(ctx.withSettings("menu", { labelCut }).render("menu", { state: "open", sections: [[{ label: "Move the whole walk to another weekend", glyph: "calendar" }, { label: "Share", glyph: "share", subtitle: "With everyone who came along on the last one" }]] }))}</div>`;
      return [...document.querySelectorAll(".ds-menu-item > span:not(.ds-menu-end)")].map((e) => [e.getBoundingClientRect().width, Math.round(e.getBoundingClientRect().height / parseFloat(getComputedStyle(e).lineHeight))]);
    }, width, labelCut);
    const [name, two] = await words(240, "wrap"), [free] = await words(0, "wrap"), [cut] = await words(240, "end");
    assert.ok(name[0] <= 240 && name[1] === 2 && two[0] <= 240, JSON.stringify([name, two]));
    assert.ok(free[0] > 240, JSON.stringify(free));
    assert.ok(cut[0] <= 240 && cut[1] === 1, JSON.stringify(cut));
  });
});

test("the tap that closes a menu or a popover does nothing else", { skip }, async () => {
  await inPage(async (page) => {
    const { put, click, now } = overlays(page);
    for (const id of ["menu", "popover", "contextMenu"]) {
      await put("opencode", `ctx.render("${id}", {})`);
      await click(opens(id), id === "contextMenu" ? "right" : "left");
      await click("#before");
      assert.deepEqual([id, await now(), await page.evaluate(() => window.taps)], [id, `at ${id}`, 0]);
      await click("#before");
      assert.equal(await page.evaluate(() => window.taps), 1, `${id}: the next tap works`);
    }
  });
});

test("a Snackbar takes no focus, stays at Escape and lies under a sheet that opens later", { skip }, async () => {
  await inPage(async (page) => {
    const { put, click, press, rest } = overlays(page);
    await put("opencode", 'ctx.render("snackbar", { trigger: true, action: "button" }) + ctx.render("bottomSheet", {})');
    const read = () => page.evaluate(() => { const bar = document.querySelector(".ds-snackbar-float"), r = bar.querySelector(".ds-snackbar").getBoundingClientRect(), hit = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2); return { open: bar.matches(":popover-open"), top: !!hit?.closest(".ds-snackbar"), focus: !!document.activeElement.closest(".ds-snackbar") }; });
    await click(".ds-snackbar-live > button");
    await press("Escape");
    await rest();
    assert.deepEqual(await read(), { open: true, top: true, focus: false });
    await click(opens("bottomSheet"));
    assert.deepEqual(await read(), { open: true, top: false, focus: false });
  });
});

test("a style's focus ring lies inside the control with a line of the ground, and fields keep their own mark", { skip }, async () => {
  await inPage(async (page) => {
    const seen = await page.evaluate(() => {
      const l = window.DSLibrary, out = [];
      for (const place of ["outside", "inside"]) {
        const ctx = l.createContext({ style: "linear" }).withSettings("focusRing", { place });
        document.body.innerHTML = ctx.scope(ctx.render("button", { label: "Go" }) + ctx.render("actionTile", { label: "Go", glyph: "map" }) + ctx.render("textInput", { state: "empty" }));
        for (const el of document.querySelectorAll("button, input")) { el.focus(); const css = getComputedStyle(el); out.push([place, el.tagName, css.outlineStyle === "none" ? "none" : parseFloat(css.outlineOffset), css.boxShadow.includes("inset")]); }
      }
      return out;
    });
    const buttons = seen.filter(([, tag]) => tag === "BUTTON"), fields = seen.filter(([, tag]) => tag === "INPUT");
    for (const [place, , offset, line] of buttons) assert.deepEqual([offset < 0, line], [place === "inside", place === "inside"]);
    assert.ok(buttons.length >= 4 && fields.length === 2 && fields.every(([, , ring, line]) => ring === "none" && !line));
  });
});

test("unitOrder: reading puts a unit left of its number in right-to-left, and nowhere else", { skip }, async () => {
  await inPage(async (page) => {
    const sides = await page.evaluate(() => {
      const l = window.DSLibrary, out = [];
      for (const dir of ["ltr", "rtl"]) for (const unitOrder of ["written", "reading"]) {
        const ctx = l.createContext({ style: "linear" }).withSettings("statTile", { unitOrder });
        document.body.innerHTML = ctx.scope(`<div dir="${dir}">${ctx.render("statTile", { value: "12 m", label: "Up" })}</div>`);
        const value = document.querySelector(".ds-statTile-value");
        l.keepNumbers(document.body);
        const at = (letter) => { const walk = document.createTreeWalker(value, 4); for (let n; (n = walk.nextNode());) { const i = n.data.indexOf(letter); if (i >= 0) { const r = document.createRange(); r.setStart(n, i); r.setEnd(n, i + 1); return r.getBoundingClientRect().left; } } };
        out.push([dir, unitOrder, at("1") < at("m")]);
      }
      return out;
    });
    assert.deepEqual(sides, [["ltr", "written", true], ["ltr", "reading", true], ["rtl", "written", true], ["rtl", "reading", false]]);
  });
});

test("a List Item with a number of lines keeps its shape at large text, and one without shows every word", { skip }, async () => {
  await inPage(async (page) => {
    const got = await page.evaluate(() => {
      const l = window.DSLibrary, ctx = l.createContext({ style: "linear" }), out = {};
      const draw = (scale, props) => {
        document.body.innerHTML = `<div style="width:340px;--ds-text-scale:${scale}">${ctx.scope(ctx.render("listItem", { lines: "two", trailing: "chevron", title: "Everything the harbour choir sang between spring and autumn", subtitle: "Along the river and back over the old bridge, before the shops open", ...props }))}</div>`;
        const row = document.querySelector(".ds-listItem"); l.components.get("listItem").attach(row);
        const count = (part) => { const x = row.querySelector(part); return Math.round(x.clientHeight / parseFloat(getComputedStyle(x).lineHeight)); };
        const text = row.querySelector(".ds-listItem-text").getBoundingClientRect(), end = row.querySelector(".ds-listItem-trailing").getBoundingClientRect();
        return [count(".ds-listItem-title"), count(".ds-listItem-clamp"), end.left >= text.right];
      };
      out.one = draw(2, { titleMaxLines: 1 }); out.two = draw(2, { titleMaxLines: 2, subtitleMaxLines: 1 }); out.wrap = draw(2, { titleMaxLines: 2, wrap: true });
      out.all = draw(1, { titleMaxLines: 99, subtitleMaxLines: 99 }).slice(0, 2).every((n) => n > 1);
      out.usual = draw(1, {}); out.large = draw(2, {}).slice(0, 2).every((n) => n > 2);
      return out;
    });
    assert.deepEqual(got, { one: [1, 1, true], two: [2, 1, true], wrap: [2, 1, true], all: true, usual: [1, 1, true], large: true });
  });
});

test("what a caller and a style say of closing: dismissOutside, firstFocus, and a centered Modal", { skip }, async () => {
  await inPage(async (page) => {
    const { put, click, tap, now } = overlays(page);
    for (const [html, id, closes] of [['ctx.render("dialog", { kind: "destructive", dismissOutside: true })', "dialog", true], ['ctx.render("dialog", { kind: "confirm", dismissOutside: false })', "dialog", false], ['ctx.render("modal", { kind: "centered" })', "modal", true], ['ctx.render("modal", { kind: "centered", dismissOutside: false })', "modal", false]]) {
      await put("linear", html);
      await click(opens(id));
      assert.equal(await now(), `${id} in ${id}`, html);
      await tap(395, 5);
      assert.equal(await now(), closes ? `at ${id}` : `${id} in ${id}`, html);
    }
    for (const [how, at] of [["auto", "Cancel"], ["none", "panel"]]) {
      await put("linear", `ctx.withSettings("dialog", { firstFocus: "${how}" }).render("dialog", { kind: "destructive" })`);
      await click(opens("dialog"));
      assert.equal(await page.evaluate(() => (document.activeElement.matches(".ds-dialog-panel") ? "panel" : document.activeElement.textContent.trim())), at);
    }
  });
});

test("a Dialog too tall for the screen keeps its buttons in view, or is cut", { skip }, async () => {
  await inPage(async (page) => {
    const { put, rest } = overlays(page);
    const read = async (tooTall, height, title) => {
      await page.setViewport({ width: 402, height });
      await put("linear", `ctx.withSettings("dialog", { tooTall: "${tooTall}" }).render("dialog", { kind: "confirm", title: "${title}", body: "${"The trip is not saved yet. ".repeat(40)}" })`);
      await page.evaluate(() => document.querySelector(".ds-dialog > .ds-button").click()); // It may be under the fold.
      await rest();
      return page.evaluate(() => { const p = document.querySelector(".ds-dialog-panel"), a = p.querySelector(".ds-dialog-actions").getBoundingClientRect(), r = p.getBoundingClientRect(); return { rolls: p.getAttribute("data-rolls"), seen: a.top >= r.top && a.bottom <= r.bottom + 1 }; });
    };
    assert.deepEqual(await read("scroll", 600, "Leave?"), { rolls: null, seen: true });
    assert.deepEqual(await read("scroll", 260, "Leave this trip and all of its places without saving any of them now?"), { rolls: "over", seen: true });
    assert.equal((await read("scroll", 110, "Leave this trip without saving?")).rolls, "");
    assert.deepEqual(await read("cut", 330, "Leave?"), { rolls: null, seen: false });
  });
});

test("Snackbars wait or replace each other, go after their time, and a tap closes one that says so", { skip }, async () => {
  await inPage(async (page) => {
    const run = (settings, time) => page.evaluate((s, ms) => {
      const l = window.DSLibrary, ctx = l.createContext({ style: "linear" }).withSettings("snackbar", s);
      document.querySelectorAll(".ds-snackbar-float:popover-open").forEach((x) => x.hide());
      document.body.innerHTML = ctx.scope(`<div style="--ds-snackbar-time:${ms}ms">${ctx.render("snackbar", { trigger: true, message: "One" })}${ctx.render("snackbar", { trigger: true, message: "Two" })}</div>`);
      document.querySelectorAll('[data-ds="snackbar"]').forEach((el) => l.components.get("snackbar").attach(el));
      const up = () => [...document.querySelectorAll(".ds-snackbar-float:popover-open .ds-snackbar-message")].map((x) => x.textContent).join(), said = [], heights = [];
      document.body.addEventListener("ds-height", (e) => heights.push(e.detail > 0));
      const [one, two] = document.querySelectorAll(".ds-snackbar-live > button"), bars = document.querySelectorAll(".ds-snackbar");
      one.click(); said.push(up()); two.click(); said.push(up()); bars[0].click(); said.push(up());
      return new Promise((done) => setTimeout(() => { said.push(up()); done([said, heights]); }, ms * 3 + 200));
    }, settings, time);
    assert.deepEqual(await run({}, 150), [["One", "One", "One", ""], [true, false, true, false]]);
    assert.deepEqual(await run({ queue: "replace" }, 150), [["One", "Two", "Two", ""], [true, false, true, false]]);
    assert.deepEqual((await run({ tap: "dismiss" }, 150))[0], ["One", "One", "Two", ""]);
    const held = (hold) => page.evaluate((h) => {
      const l = window.DSLibrary, ctx = l.createContext({ style: "linear" }).withSettings("snackbar", { hold: h });
      document.body.innerHTML = ctx.scope(`<div style="--ds-snackbar-time:100ms">${ctx.render("snackbar", { trigger: true, action: "button" })}</div>`);
      const el = document.querySelector('[data-ds="snackbar"]'), float = document.querySelector(".ds-snackbar-float");
      l.components.get("snackbar").attach(el);
      document.querySelector(".ds-snackbar-live > button").click();
      el.querySelector("button").focus();
      return new Promise((done) => setTimeout(() => { const still = float.matches(":popover-open"); float.hide(); done(still); }, 300));
    }, hold);
    assert.deepEqual([await held("auto"), await held("none")], [true, false]);
  });
});

test("a menu grows to the share of the window its style says, six tenths without one, and to less where its side has less room", { skip }, async () => {
  await inPage(async (page) => {
    const { put, click, press } = overlays(page), many = JSON.stringify([Array.from({ length: 60 }, (_, i) => ({ label: `Item ${i}` }))]);
    const menu = async (id, share, pad, tallest = "share", kind = "menu") => {
      await page.evaluate((style, value) => {
        const own = window.DSLibrary.styles.find((x) => x.id === style), { tallestShare, ...rest } = own.between?.menu ?? {};
        own.between = { ...own.between, menu: value === null ? rest : { ...rest, tallestShare: value } };
      }, id, share);
      await put(id, `ctx.withSettings("${kind}", { tallest: "${tallest}" }).render("${kind}", { state: "closed", sections: ${many} })`);
      await page.evaluate((top) => { document.querySelector("#before").parentElement.style.paddingTop = `${top}px`; }, pad);
      // A menu closes when the page scrolls, and a page that got another height may still tell of it.
      await page.evaluate(() => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))));
      if (kind === "menu") await click(opens("menu")); else await page.evaluate(() => document.querySelector(".ds-menu-panel").showPopover());
      await page.waitForFunction(() => document.querySelector(".ds-menu-panel:popover-open")?.style.top, { timeout: 30000 });
      const seen = await page.evaluate((from) => {
        const items = document.querySelector(".ds-menu-panel:popover-open > .ds-menu-items"), r = items.parentElement.getBoundingClientRect(), b = document.querySelector(from).getBoundingClientRect();
        return { share: r.height / innerHeight, scrolls: items.scrollHeight > items.clientHeight, inside: r.top >= 0 && r.bottom <= innerHeight, clear: r.top >= b.bottom || r.bottom <= b.top, foot: innerHeight - r.bottom };
      }, opens(kind));
      await press("Escape");
      await page.waitForFunction(() => !document.querySelector(":popover-open"), { timeout: 30000 });
      return seen;
    };
    for (const id of ["opencode", "hex"]) {
      const usual = await menu(id, null, 0), large = await menu(id, 0.8, 0), low = await menu(id, 0.8, 400);
      assert.deepEqual([usual.share, large.share].map((x) => +x.toFixed(2)), [0.6, 0.8], id);
      assert.ok(low.share < 0.55, `${id}: ${low.share} in the middle of the page`);
      const room = await menu(id, 0.4, 0, "room"), held = await menu(id, null, 0, "share", "contextMenu");
      assert.ok(Math.abs(room.foot - 4) < 0.6, `${id}: all the room ends ${room.foot} before the edge`);
      assert.equal(+held.share.toFixed(2), 0.6, `${id}: a Context Menu has Menu's share`);
      for (const x of [usual, large, low, room, held]) assert.ok(x.scrolls && x.inside && x.clear, `${id}: ${JSON.stringify(x)}`);
    }
  });
});

test("a raised segment is lighter than its track in dark, without a shadow, and its count is as clear as its label", { skip }, async () => {
  await inPage(async (page) => {
    for (const thumbMotion of ["none", "slide"]) for (const mode of ["dark", "light"]) {
      const seen = await page.evaluate((mode, thumbMotion) => {
        const l = window.DSLibrary, rgba = (value) => { const n = value.match(/[\d.]+/g).map(Number), k = value.startsWith("color(srgb") ? 255 : 1; return [n[0] * k, n[1] * k, n[2] * k, n[3] ?? 1]; };
        const over = (t, u) => [0, 1, 2].map((i) => t[i] * t[3] + u[i] * (1 - t[3])).concat(1), hex = (c) => `#${c.slice(0, 3).map((x) => Math.round(x).toString(16).padStart(2, "0")).join("")}`;
        return l.styles.flatMap((style) => style.themes.map((theme) => {
          const ctx = l.createContext({ style: style.id, theme: theme.id, mode });
          if (ctx.settings("segmentedControl").indicator !== "raised") return null;
          document.body.innerHTML = ctx.scope(ctx.withSettings("segmentedControl", { thumbMotion }).render("segmentedControl", { segments: [{ label: "All", count: 12, unseen: true }, { label: "Mine", count: 3 }] }));
          const el = document.querySelector(".ds-segmentedControl"), on = el.querySelector(".ds-segment:has(:checked)"), css = (x) => getComputedStyle(x), track = over(rgba(css(el).backgroundColor), rgba(theme[mode].bg ? `rgb(${[1, 3, 5].map((i) => parseInt(theme[mode].bg.slice(i, i + 2), 16))})` : "")), plate = over(rgba(css(on).backgroundColor), track), ink = (x, key) => l.contrast(hex(over(rgba(css(x)[key]), plate)), hex(plate));
          const sum = (c) => c[0] + c[1] + c[2];
          return { name: `${style.id} ${theme.id}`, lighter: sum(plate) > sum(track), step: l.contrast(hex(plate), hex(track)), shadow: css(on).boxShadow, count: ink(on.querySelector(".ds-segment-count"), "color"), dot: ink(on.querySelector(".ds-segment-unseen"), "backgroundColor") };
        }).filter(Boolean));
      }, mode, thumbMotion);
      assert.ok(seen.length >= 12, `${seen.length}`);
      if (mode === "dark") for (const x of seen) assert.ok(x.lighter && x.step >= 1.29 && x.shadow === "none" && x.count >= 4.5 && x.dot >= 3, `${thumbMotion}: ${JSON.stringify(x)}`);
      else assert.ok(seen.some((x) => x.shadow !== "none"), "light keeps its shadow");
    }
  });
});

test("an Action Row tightens before it breaks, keeps every word whole, and keeps its buttons while its width changes", { skip }, async () => {
  await inPage(async (page) => {
    const draw = (id, { settings = {}, halves = "joined", labels = ["Decline", "Once", "Always"], state, dir = "ltr" } = {}) => page.evaluate((id, settings, halves, labels, state, dir) => {
      const { createContext, components } = window.DSLibrary, ctx = createContext({ style: id, mode: "light" }), split = ctx.withSettings("splitButton", { halves }), row = ctx.withSettings("actionRow", settings);
      const actions = labels.map((label, i) => (i ? ctx.render("button", { label, emphasis: "secondary", state: state?.[i] }) : `<span class="host">${split.render("splitButton", { label, emphasis: "secondary", menuLabel: "More", state: state?.[0] })}</span>`));
      document.body.innerHTML = `<div id="room" dir="${dir}" style="width:900px">${ctx.scope(row.render("actionRow", { actions }))}</div>`;
      for (const el of document.querySelectorAll("[data-ds]")) components.get(el.dataset.ds)?.attach?.(el);
    }, id, settings, halves, labels, state, dir);
    const at = async (width) => {
      await page.evaluate((w) => { document.querySelector("#room").style.width = `${w}px`; }, width);
      await page.evaluate(() => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))));
      return page.evaluate(() => {
        const row = document.querySelector(".ds-actionRow"), edge = row.getBoundingClientRect(), one = (e) => { const r = e.getBoundingClientRect(); return { x: r.x - edge.x, y: r.y - edge.y, w: r.width, h: r.height }; };
        const shapes = [...row.querySelectorAll(".host > *, .ds-actionRow > .ds-button")], split = row.querySelector(".ds-splitButton"), words = (e) => { const range = document.createRange(); range.selectNodeContents(e); return range.getBoundingClientRect(); };
        const mains = [...row.querySelectorAll(".ds-splitButton > :first-child, .ds-actionRow > .ds-button")].map((e) => { const text = [...e.querySelectorAll("span")].at(-1) ?? e, w = words(text), r = e.getBoundingClientRect(); return { side: Math.min(w.left - r.left, r.right - w.right), lines: Math.round(w.height / parseFloat(getComputedStyle(text).lineHeight)) }; });
        return { room: edge.width, shapes: shapes.map(one), menu: one(split.lastElementChild).w, mains, lines: new Set(shapes.map((e) => Math.round(one(e).y))).size, over: row.scrollWidth - row.clientWidth };
      });
    };
    for (const id of ["opencode", "hex", "wise"]) for (const halves of ["joined", "apart"]) {
      await draw(id, { halves });
      const wide = await at(900), name = `${id}, ${halves}`, sum = (x) => x.shapes.reduce((n, s) => n + s.w, 0), gap = wide.shapes[2].x - wide.shapes[1].x - wide.shapes[1].w, need = Math.round(sum(wide) + 2 * gap);
      assert.ok(wide.lines === 1 && Math.abs(wide.shapes[0].x) < 0.1 && Math.abs(wide.shapes[2].x + wide.shapes[2].w - 900) < 0.1, `${name}: from edge to edge`);
      const seen = [];
      let broke;
      for (let width = need; !broke && width > 100; width -= 1) {
        const now = await at(width);
        assert.ok(now.mains.every((x) => x.lines === 1 && x.side > 5) && now.over <= 0, `${name} at ${width}: ${JSON.stringify(now)}`);
        if (now.lines > 1) broke = now; else seen.push([width, Math.round(need - sum(now) - 2 * gap), Math.round(now.menu)]);
      }
      // One line gives up what the steps say and nothing in between: 3 buttons with 2 sides each, and then the second half.
      const padX = await page.evaluate(() => { const e = document.querySelector(".ds-actionRow > .ds-button"), row = document.querySelector(".ds-actionRow"); row.removeAttribute("data-settled"); const side = parseFloat(getComputedStyle(e).paddingInlineStart); row.setAttribute("data-settled", ""); return side; });
      const sides = [12, 10].filter((x) => x < padX).map((x) => 6 * (padX - x)), last = sides.at(-1) ?? 0, menu = Math.round(wide.menu), given = [...new Set(seen.map((x) => x[1]))];
      assert.deepEqual(given, [0, ...sides, ...(menu > 36 ? [last + menu - 36] : [])].map(Math.round), name);
      assert.equal(seen.at(-1)[2], Math.min(menu, 36), name);
      for (const [width, less] of seen) assert.ok(need - less <= width, `${name} at ${width}`);
      // Two lines: the last one is the last action alone, and the line above is full.
      assert.ok(broke.lines === 2 && Math.abs(broke.shapes[2].w - broke.room) < 0.1 && Math.abs(broke.shapes[1].x + broke.shapes[1].w - broke.room) < 0.1, `${name}: ${JSON.stringify(broke)}`);
    }
    // Less than half a pixel short is none: the same look, no word cut and nothing over the edge. A little more is a step.
    for (const halves of ["joined", "apart"]) {
      await draw("hex", { halves });
      const wide = await at(900), need = Math.round(wide.shapes.reduce((n, s) => n + s.w, 2 * (wide.shapes[2].x - wide.shapes[1].x - wide.shapes[1].w))), sum = (x) => x.shapes.reduce((n, s) => n + s.w, 0), half = await page.evaluate(() => Math.min(1, 1 / devicePixelRatio) / 2);
      const hair = await at(need - half + 0.1), more = await at(need - half - 0.1), last = hair.shapes[2];
      assert.ok(hair.lines === 1 && sum(wide) - sum(hair) < half && last.x + last.w <= hair.room + 0.05 && hair.mains.every((x) => x.lines === 1), `${halves}: ${JSON.stringify(hair)}`);
      assert.ok(sum(wide) - sum(more) > 2, `${halves}: ${JSON.stringify(more)}`);
    }
    // A short word: the first half of a joined Split Button keeps a touch for as long as the row is one line.
    await draw("hex", { labels: ["A", "Once", "Always"] });
    for (let width = 400, seen = 0; ; width -= 1) {
      const now = await at(width);
      if (now.lines > 1) { assert.ok(seen > 100, `${seen}`); break; }
      assert.ok(now.shapes[0].w - now.menu >= 43.9, `${width}: ${JSON.stringify(now)}`);
      seen += 1;
    }
    // Loading keeps every frame, and right to left is the same row mirrored.
    for (const halves of ["joined", "apart"]) for (const width of [900, 250, 180]) {
      await draw("opencode", { halves });
      const usual = await at(width);
      for (const i of [0, 1, 2]) { await draw("opencode", { halves, state: [0, 1, 2].map((k) => (k === i ? "loading" : "enabled")) }); assert.deepEqual((await at(width)).shapes, usual.shapes, `${halves} ${width}: loading ${i}`); }
      await draw("opencode", { halves, dir: "rtl" });
      const mirrored = await at(width);
      for (const [i, s] of mirrored.shapes.entries()) assert.ok(Math.abs(s.x + s.w + usual.shapes[i].x - usual.room) < 0.1 && Math.abs(s.w - usual.shapes[i].w) < 0.1, `${halves} ${width}: right to left ${i}`);
    }
    // `wrap` and `stack`.
    await draw("opencode");
    const need = (await at(900)).shapes.reduce((n, s) => n + s.w, 16);
    await draw("opencode", { settings: { fit: "wrap" } });
    assert.deepEqual([(await at(need)).lines, (await at(need - 1)).lines], [1, 2]);
    await draw("opencode", { settings: { overflow: "stack" } });
    assert.deepEqual([(await at(need - 1)).lines, (await at(180)).lines], [1, 3]);
    // Too long even alone: between words, and never cut.
    for (const halves of ["joined", "apart"]) {
      await draw("opencode", { halves, labels: ["Everything the harbour choir sang between spring and autumn", "Once", "Always"] });
      const long = await at(260);
      assert.ok(long.lines === 3 && long.mains[0].lines > 1 && long.mains[0].side >= 9.9 && long.over <= 0, `${halves}: ${JSON.stringify(long)}`);
      assert.equal(await page.evaluate(() => { const e = document.querySelector(".ds-splitButton > :first-child"); return [e, ...e.querySelectorAll("*")].every((x) => x.scrollWidth <= x.clientWidth + 1 || getComputedStyle(x).overflow === "visible"); }), true, halves);
    }
    // The same elements, focus and open state after a new width, and the narrow half answers in the gap.
    await draw("opencode");
    await at(900);
    await page.evaluate(() => { const e = document.querySelector(".ds-splitButton").lastElementChild; window.was = e; e.focus(); e.click(); });
    const broken = await at(180);
    assert.equal(broken.lines > 1 && await page.evaluate(() => window.was.isConnected && document.activeElement === window.was && window.was.getAttribute("aria-expanded") === "true"), true);
    for (let width = Math.ceil(need); ; width -= 1) if (Math.round((await at(width)).menu) === 36) break;
    assert.deepEqual(await page.evaluate(() => {
      const menu = document.querySelector(".ds-splitButton").lastElementChild, next = document.querySelector(".ds-actionRow > .ds-button"), m = menu.getBoundingClientRect(), n = next.getBoundingClientRect(), y = m.top + m.height / 2;
      return [document.elementFromPoint(m.right + 2, y) === menu, Boolean(document.elementFromPoint(n.left + 2, y).closest(".ds-button") === next)];
    }), [true, true]);
  });
});

test("an Action Row in a Grid takes a column away before a label leaves its button, and its samples show what each setting does", { skip }, async () => {
  await inPage(async (page) => {
    const frames = () => page.evaluate(async () => { for (let i = 0; i < 3; i += 1) await new Promise(requestAnimationFrame); });
    for (const style of ["opencode", "hex"]) {
      const labels = ["Decline", "Once", "Permanently"], seen = new Set();
      await page.evaluate((style, labels) => {
        const { createContext, components } = window.DSLibrary, ctx = createContext({ style, mode: "light" }), row = () => ctx.render("actionRow", { actions: labels.map((label, i) => ctx.render(i ? "button" : "splitButton", { label, menuLabel: "More" })) });
        document.body.innerHTML = `<div id="room">${ctx.scope(ctx.render("grid", { columns: "two", items: [row(), row()] }))}</div>`;
        for (const el of document.querySelectorAll("[data-ds]")) components.get(el.dataset.ds)?.attach?.(el);
      }, style, labels);
      for (let width = 320; width >= 130; width -= 5) {
        await page.evaluate((w) => { document.querySelector("#room").style.width = `${w}px`; }, width);
        await frames();
        const now = await page.evaluate((labels) => {
          const past = [...document.querySelectorAll(".ds-actionRow .ds-button, .ds-actionRow .ds-splitButton-main")].map((b) => { const text = [...b.querySelectorAll("span")].find((x) => labels.includes(x.textContent)) ?? b, range = document.createRange(); range.selectNodeContents(text); const r = range.getBoundingClientRect(), e = b.getBoundingClientRect(); return Math.max(e.left - r.left, r.right - e.right); });
          return { columns: getComputedStyle(document.querySelector(".ds-grid")).gridTemplateColumns.split(" ").length, past: Math.max(...past) };
        }, labels);
        seen.add(now.columns);
        assert.ok(now.past <= 0, `${style} at ${width}: ${JSON.stringify(now)}`);
      }
      assert.deepEqual([...seen], [2, 1], style);
    }
    // At the width of a phone each value of `fit` and of `overflow` has a drawing of its own, in every style.
    const same = await page.evaluate(async () => {
      const { createContext, components, styles } = window.DSLibrary, found = [], { settings } = components.get("actionRow");
      for (const style of styles) for (const { key, props } of settings.filter((x) => x.key !== "gap")) {
        const drawn = [];
        for (const value of { fit: ["tighten", "wrap"], overflow: ["share", "stack"] }[key]) {
          const ctx = createContext({ style: style.id, mode: "light" }).withSettings("actionRow", { [key]: value });
          document.body.innerHTML = `<div style="width:288px">${ctx.scope(ctx.render("actionRow", props))}</div>`;
          components.get("actionRow").attach(document.querySelector(".ds-actionRow"));
          drawn.push(new Set([...document.querySelectorAll(".ds-actionRow > *")].map((x) => Math.round(x.getBoundingClientRect().top))).size);
        }
        if (drawn[0] === drawn[1]) found.push(`${style.id} ${key}: ${drawn[0]} lines`);
      }
      return found;
    });
    assert.deepEqual(same, []);
  });
});

test("the picture of an Inline Notice stands on the middle of its first line, with a title and without one", { skip }, async () => {
  await inPage(async (page) => {
    const off = await page.evaluate(() => {
      const { createContext, styles } = window.DSLibrary, found = [];
      for (const style of styles) for (const emphasis of ["soft", "solid", "plain"]) for (const title of ["Late", ""]) for (const body of ["The ferry leaves later today.", "The ferry leaves later today, and the last one back may be full by the time it does."]) {
        const ctx = createContext({ style: style.id, mode: "light" }).withSettings("inlineNotice", { accent: "icon" });
        document.body.innerHTML = `<div style="width:260px">${ctx.scope(ctx.render("inlineNotice", { emphasis, tone: "danger", title, body, action: "none" }))}</div>`;
        const notice = document.querySelector(".ds-inlineNotice"), words = notice.querySelector(title ? ".ds-inlineNotice-title" : ".ds-inlineNotice-body"), icon = notice.querySelector(".ds-tone > *").getBoundingClientRect();
        const line = words.getBoundingClientRect().top + parseFloat(getComputedStyle(words).lineHeight) / 2, away = icon.top + icon.height / 2 - line;
        const text = notice.querySelector(".ds-inlineNotice-text").getBoundingClientRect(), css = getComputedStyle(notice), grown = notice.clientHeight - parseFloat(css.paddingTop) - parseFloat(css.paddingBottom) - text.height;
        if (Math.abs(away) > 0.51 || Math.abs(grown) > 0.51) found.push(`${style.id} ${emphasis} ${title ? "title" : "words"}: ${away.toFixed(2)} off, ${grown.toFixed(2)} taller`);
      }
      return [...new Set(found)];
    });
    assert.deepEqual(off, []);
  });
});

test("a Bottom Sheet grows, shrinks and closes by where and how fast it is let go", { skip }, async () => {
  await inPage(async (page) => {
    const { put, click, press, rest } = overlays(page), stops = () => page.evaluate(() => { const p = document.querySelector(".ds-bottomSheet-panel"); return p.closest("dialog").open ? p.dataset.stop ?? "low" : "closed"; });
    const open = async (extra = "") => {
      await put("opencode", `ctx.withSettings("bottomSheet", { letGo: "near", compactOf: "card" }).render("bottomSheet", { edge: "floating", detent: "half", grows: "full", growLabel: "Expand", shrinkLabel: "Collapse"${extra} })`);
      await click(opens("bottomSheet"));
      await rest();
    };
    /** Drags the head by `by`, and holds it `still` before letting go. The page is told the time, so a flick is as fast on a busy machine. */
    const drag = async (by, still) => {
      const [x, y] = await page.evaluate(() => { const r = document.querySelector(".ds-bottomSheet-head").getBoundingClientRect(); return [r.left + 30, r.top + 20]; });
      await page.mouse.move(x, y);
      const pass = (ms) => page.evaluate((more) => { const at = performance.now() + more; performance.now = () => at; }, ms);
      await page.mouse.down();
      for (let i = 1; i <= 4; i++) { await pass(10); await page.mouse.move(x, y + (by * i) / 4); }
      if (still) await pass(still);
      await page.mouse.up();
      await page.evaluate(() => { delete performance.now; });
      await rest();
      return stops();
    };
    await open();
    assert.equal(await drag(-60, 200), "low", "a little up, slowly");
    assert.equal(await drag(-300, 200), "full", "most of the way up");
    assert.equal(await drag(60, 200), "full");
    assert.equal(await drag(300, 200), "low");
    assert.equal(await drag(60, 200), "low", "over six tenths of the lowest stop");
    assert.equal(await drag(300, 200), "closed");
    await open();
    assert.equal(await drag(-80), "full", "a flick up");
    assert.equal(await drag(80), "low", "a flick down goes to the next stop");
    assert.equal(await drag(80), "closed", "and closes from the lowest");
    await open();
    await page.evaluate(() => document.querySelector(".ds-bottomSheet-grow button").focus());
    await press("Enter");
    assert.deepEqual([await stops(), await page.evaluate(() => document.activeElement.textContent.trim())], ["full", "Collapse"], "a keyboard does it too");
    // `compact` rests at half once its content is taller than its most.
    for (const [lines, half] of [[2, false], [60, true]]) {
      await put("opencode", `ctx.render("bottomSheet", { edge: "floating", detent: "compact", actions: [], content: "<p>Line</p>".repeat(${lines}) })`);
      await click(opens("bottomSheet"));
      await rest();
      assert.equal(await page.evaluate(() => document.querySelector(".ds-bottomSheet").hasAttribute("data-half")), half);
    }
  });
});

test("with reduced motion a Bottom Sheet fades where it stands, both ways", { skip }, async () => {
  await inPage(async (page) => {
    const { put } = overlays(page);
    await put("linear", 'ctx.render("bottomSheet", {})');
    const seen = await page.evaluate(async () => {
      const dialog = document.querySelector("dialog"), panel = dialog.querySelector(".ds-bottomSheet-panel"), after = (ms) => new Promise((done) => setTimeout(done, ms));
      const middle = () => { const { opacity, translate } = getComputedStyle(panel); return [opacity > 0 && opacity < 1, translate, getComputedStyle(dialog).display !== "none"]; };
      const jump = () => { for (const a of panel.getAnimations()) { a.pause(); a.currentTime = 100; } };
      document.querySelector(".ds-bottomSheet > .ds-button").click(); await after(20); jump();
      const come = middle(); for (const a of panel.getAnimations()) a.finish();
      await after(20); dialog.close(); await after(20); jump();
      return [come, middle()];
    });
    assert.deepEqual(seen, [[true, "none", true], [true, "none", true]]);
  });
});

test("a field says what it takes, and a Text Area keeps to its lines", { skip }, async () => {
  await inPage(async (page) => {
    const got = await page.evaluate(() => {
      const l = window.DSLibrary, ctx = l.createContext({ style: "linear" }), draw = (html) => { document.body.innerHTML = ctx.scope(html); return document.querySelector("input, textarea"); };
      const field = (props) => { const x = draw(ctx.render("textInput", props)); return ["type", "autocapitalize", "autocomplete", "enterkeyhint", "maxlength"].map((k) => x.getAttribute(k)); };
      const lines = (value) => { const x = draw(ctx.render("textArea", { state: "filled", limit: 0, minLines: 2, maxLines: 4, value })); return Math.round(x.offsetHeight / parseFloat(getComputedStyle(x).lineHeight)); };
      return { plain: field({}), url: field({ kind: "url", submit: "go" }), username: field({ kind: "username", submit: "next", maxLength: 20 }), lines: ["a", "a\nb\nc", "a\nb\nc\nd\ne\nf"].map(lines) };
    });
    assert.deepEqual(got, { plain: ["text", null, "off", null, null], url: ["url", "none", "off", "go", null], username: ["text", "none", "username", "next", "20"], lines: [2, 3, 4] });
  });
});

test("a busy Search Field has a named Spinner in the clear button's place, and a line on the edge does not move the field", { skip }, async () => {
  await inPage(async (page) => {
    const got = await page.evaluate(() => {
      const l = window.DSLibrary, base = l.createContext({ style: "opencode" }), out = {};
      const draw = (ctx, props) => { document.body.innerHTML = ctx.scope(ctx.render("searchField", { state: "filled", ...props })); return document.querySelector(".ds-searchField"); };
      let el = draw(base, {}); const clear = el.querySelector(".ds-field-clear").getBoundingClientRect(), input = el.querySelector("input").offsetWidth;
      el = draw(base, { busy: true, busyLabel: "Searching" }); const busy = el.querySelector(".ds-field-busy").getBoundingClientRect();
      out.same = [Math.round(busy.left - clear.left), Math.round(busy.right - clear.right), el.querySelector("input").offsetWidth - input];
      out.named = el.querySelector("[role=progressbar]").getAttribute("aria-label");
      out.silent = !!draw(base, { busy: true }).querySelector(".ds-field-busy[aria-hidden]");
      const size = (strokePlace) => { const x = draw(base.withSettings("searchField", { stroke: "thin", strokePlace }), {}); return [x.offsetWidth, x.offsetHeight, parseFloat(getComputedStyle(x, "::after").insetBlockStart)]; };
      const [over, edge] = [size("over"), size("edge")]; out.edge = [edge[0] - over[0], edge[1] - over[1], over[2], edge[2] < 0];
      return out;
    });
    assert.deepEqual(got, { same: [0, 0, 0], named: "Searching", silent: true, edge: [0, 0, 0, true] });
  });
});

test("the content in the place of a Top Bar's title starts where a title does, and has the height it asks for", { skip }, async () => {
  const { defaults, cases } = JSON.parse(readFileSync(new URL("../../../shared/design-system/samples/topBar.json", import.meta.url), "utf8"));
  await inPage(async (page) => {
    const seen = await page.evaluate((cases) => cases.map(({ width, start, end, least, sides, align, fixed, content, dir }) => {
      const ctx = window.DSLibrary.createContext({ style: "linear", mode: "light" }).withSettings("topBar", { titleAlign: align, rowHeight: fixed ? "fixed" : "grows" });
      const mine = `<div id="mine" style="box-sizing:border-box;inline-size:${content.width}px;max-inline-size:100%;block-size:${content.height}px"></div>`;
      document.body.innerHTML = `<div dir="${dir}">${ctx.scope(ctx.render("topBar", { leading: "none", actions: [], titleContent: mine }))}</div>`;
      const row = document.querySelector(".ds-topBar-row"), box = row.querySelector(".ds-topBar-content"), [a, b] = row.querySelectorAll(".ds-topBar-side");
      Object.assign(row.style, { inlineSize: `${width}px`, minBlockSize: `${least}px` });
      box.style.padding = "0";
      for (const [side, w] of [[a, start], [b, end]]) { side.style.margin = "0"; if (w) side.innerHTML = `<i style="display:block;inline-size:${w}px;block-size:${sides}px"></i>`; }
      const r = row.getBoundingClientRect(), m = document.querySelector("#mine").getBoundingClientRect(), x = dir === "rtl" ? r.right - m.right : m.left - r.left;
      document.querySelector("#mine").style.inlineSize = "2000px";
      return { x, width: m.width, height: m.height, room: document.querySelector("#mine").getBoundingClientRect().width, row: r.height, middle: m.top + m.height / 2 - r.top - r.height / 2 };
    }), ["ltr", "rtl"].flatMap((dir) => cases.map((c) => ({ ...defaults, ...c, dir }))));
    [...cases, ...cases].forEach((c, i) => assert.deepEqual(seen[i], { x: c.x, width: Math.min(c.content.width, c.room), height: c.content.height, room: c.room, row: c.row, middle: 0 }, `${c.name} ${i < cases.length ? "ltr" : "rtl"}`));
    // In every style, with and without a button before it.
    const off = await page.evaluate(() => {
      const l = window.DSLibrary, off = [];
      for (const { id } of l.styles) for (const leading of ["none", "back"]) for (const dir of ["ltr", "rtl"]) {
        const ctx = l.createContext({ style: id, mode: "light" }), at = (props) => {
          document.body.innerHTML = `<div dir="${dir}" style="width:390px">${ctx.scope(ctx.render("topBar", { leading, actions: [], title: "Trip", ...props }))}</div>`;
          const text = document.querySelector(".ds-topBar-small > *"), range = document.createRange(); range.selectNodeContents(text);
          const r = range.getBoundingClientRect(), bar = document.querySelector(".ds-topBar").getBoundingClientRect();
          return [dir === "rtl" ? r.right : r.left, bar.height];
        };
        const title = at({}), mine = at({ titleContent: ctx.render("text", { role: ctx.settings("topBar").titleText, text: "Trip" }) });
        if (title.some((x, i) => Math.abs(x - mine[i]) > 0.1)) off.push(`${id} ${leading} ${dir}: ${title} against ${mine}`);
      }
      return off;
    });
    assert.deepEqual(off, []);
  });
});

test("the mark of a Top Bar's title turns while what it opens is open, and at once with less motion", { skip }, async () => {
  await inPage(async (page) => {
    const mark = (titleOpen) => page.evaluate((open) => {
      const l = window.DSLibrary, style = l.styles.find((x) => x.id === "opencode"), ctx = l.createContext({ style: "opencode", mode: "light" });
      document.body.innerHTML = ctx.scope(ctx.render("topBar", { title: "Trip", titleAction: true, titleOpen: open }));
      const s = getComputedStyle(document.querySelector(".ds-topBar-titleAction > .ds-glyph"));
      return { rotate: s.rotate, time: parseFloat(s.transitionDuration) * 1000, standard: style.motion.standard };
    }, titleOpen);
    const open = await mark(true), closed = await mark(false);
    assert.deepEqual([open.rotate, closed.rotate], ["180deg", "none"]);
    assert.equal(open.time, open.standard);
    await page.emulateMediaFeatures([{ name: "prefers-reduced-motion", value: "reduce" }]);
    assert.equal((await mark(true)).time, 0);
    await page.emulateMediaFeatures([]);
  });
});

test("the fill on the glass of a Surface is as strong as its look says, and as `Glass` says without a word", { skip }, async () => {
  await inPage(async (page) => {
    const alpha = (glassGround) => page.evaluate((strength) => {
      const l = window.DSLibrary, style = l.styles.find((x) => x.id === "opencode"), kept = style.between;
      const { glassGround: _, ...dock } = kept.surface["opencode.dock"];
      style.between = { ...kept, surface: { ...kept.surface, "opencode.dock": strength === null ? dock : { ...dock, glassGround: strength } } };
      const ctx = l.createContext({ style: "opencode", mode: "light" }).withSettings("surface", { material: "glass" });
      document.body.innerHTML = ctx.scope(ctx.render("surface", { level: "raised", look: "opencode.dock", content: "x" }));
      style.between = kept;
      const el = document.querySelector(".ds-surface"), color = getComputedStyle(el).backgroundColor;
      return [el.classList.contains("ds-glass"), +(color === "rgba(0, 0, 0, 0)" ? 0 : color.match(/\/ ([\d.]+)\)|rgba\(.*, ([\d.]+)\)/)?.slice(1).find(Boolean) ?? 1)];
    }, glassGround);
    assert.deepEqual([await alpha(0), await alpha(0.5), await alpha(null)], [[true, 0], [true, 0.5], [true, 0.84]]);
  });
});

test("the dots of a Slider are the border of their theme, and only Signal has colours of its own for them", { skip }, async () => {
  await inPage(async (page) => {
    const found = await page.evaluate(() => {
      const l = window.DSLibrary, out = [];
      for (const { id: theme } of l.styles.find((x) => x.id === "opencode").themes) for (const mode of ["light", "dark"]) {
        const ctx = l.createContext({ style: "opencode", theme, mode });
        document.body.innerHTML = ctx.scope(`${ctx.render("slider", { kind: "stepped" })}<b style="color: var(--ds-color-border)"></b>`);
        const dots = [...document.querySelectorAll(".ds-slider-default > .ds-slider-tick")], colors = (passed) => [...new Set(dots.filter((x) => x.hasAttribute("data-passed") === passed).map((x) => getComputedStyle(x).backgroundColor))];
        out.push([theme, mode, getComputedStyle(document.querySelector("b")).color, colors(true), colors(false)]);
      }
      return out;
    });
    assert.equal(found.length, 10);
    const black = "rgb(0, 0, 0)", signal = { light: [[black], ["rgb(255, 255, 255)"]], dark: [[black], [black]] };
    for (const [theme, mode, border, passed, ahead] of found) assert.deepEqual([passed, ahead], theme === "signal" ? signal[mode] : [[border], [border]], `${theme} ${mode}`);
  });
});
