// The parts of the library that need no page. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const sandbox = { console };
sandbox.window = sandbox;
sandbox.structuredClone = structuredClone;
vm.createContext(sandbox);
vm.runInContext(specScript(join(here, "../../..")), sandbox);
for (const file of ["core/runtime.js", "core/logic.js", ...["primitives", "actions", "inputs", "lists", "data", "feedback", "navigation", "overlays", "layout"].map((x) => `components/${x}.js`), "screens.js"]) vm.runInContext(readFileSync(join(here, file), "utf8"), sandbox, { filename: file });
const lib = sandbox.DSLibrary, plain = (x) => JSON.parse(JSON.stringify(x));
const ctx = (style = "linear") => lib.createContext({ style });

test("only a glyph marked solid is filled, and only its listed paths", () => {
  const c = ctx(), filled = /ds-glyph-fill/;
  assert.match(c.icon("lock", "medium", "solid"), filled);
  assert.doesNotMatch(c.icon("lock", "medium", "outline"), filled);
  assert.doesNotMatch(c.icon("search", "medium", "solid"), filled);
  for (const g of lib.icons.glyphs) {
    assert.equal(!!g.filled, g.solid, g.id);
    for (const i of g.filled ?? []) assert.ok(g.paths[i], `${g.id} has no path ${i}`);
  }
  const lock = lib.icons.glyphs.find((g) => g.id === "lock");
  assert.equal(lib.solidPath(lock), lock.paths[0]);
  assert.equal(lib.solidPath({ paths: ["M1 1z", "m2 2z"], filled: [0, 1] }), "M1 1zM0 0m2 2z");
});

test("a tab bar's selected glyph is solid only in styles that ask for it", () => {
  assert.match(ctx("wise").render("tabBar"), /ds-glyph-fill/);
  assert.doesNotMatch(ctx("hex").render("tabBar"), /ds-glyph-fill/);
});

test("sample:1 to sample:6 are three drawings in two colourings each, the even ones mirrored; anything else is left alone", () => {
  const urls = [1, 2, 3, 4, 5, 6].map((n) => decodeURIComponent(lib.pictureUrl(`sample:${n}`)));
  assert.equal(new Set(urls).size, 6);
  urls.forEach((url, i) => assert.equal(url.includes("matrix(-1"), i % 2 === 1));
  assert.match(urls[1], /#2B2D5B/);
  const shapes = urls.map((url) => [...url.matchAll(/ d="([^"]+)"/g)].map(([, d]) => d).join());
  assert.deepEqual(shapes.map((s) => shapes.indexOf(s)), [0, 0, 2, 2, 4, 4]);
  const readme = readFileSync(join(here, "../../../shared/design-system/README.md"), "utf8");
  for (const d of shapes.flatMap((s) => s.split(",").slice(1))) assert.ok(readme.includes(`\`${d}\``), `README.md lacks ${d}`);
  for (const other of ["sample:7", "sample:0", "https://example.com/a.png"]) assert.equal(lib.pictureUrl(other), other);
});

test("search finds built components by title", () => {
  assert.deepEqual(plain(lib.findComponents("  SEARCH ")), ["searchField"]);
  assert.equal(lib.findComponents("").length, lib.components.size);
  assert.deepEqual(plain(lib.findComponents("nothing like it")), []);
  const planned = lib.catalog.components.find((c) => !lib.components.has(c.id));
  if (planned) assert.ok(!lib.findComponents(planned.title).includes(planned.id));
});

test("Compare starts with the current style and the next, and never shows one twice", () => {
  const ids = ["a1", "b1", "c1"];
  assert.deepEqual(plain(lib.firstPair(ids, "a1")), { a: "a1", b: "b1" });
  assert.deepEqual(plain(lib.firstPair(ids, "c1")), { a: "c1", b: "a1" });
  assert.deepEqual(plain(lib.choosePair({ a: "a1", b: "b1" }, "a", "c1")), { a: "c1", b: "b1" });
  assert.deepEqual(plain(lib.choosePair({ a: "a1", b: "b1" }, "a", "b1")), { a: "b1", b: "a1" });
  assert.deepEqual(plain(lib.choosePair({ a: "a1", b: "b1" }, "b", "a1")), { a: "b1", b: "a1" });
});

test("what was done on a page depends on the page, not on its style or layout", () => {
  const page = { page: "screen:home", only: "", screen: "home", view: "", style: "wise", mode: "light", side: "a" };
  assert.equal(lib.pageKey(page), lib.pageKey({ ...page, style: "hex", mode: "dark", text: "200", side: "b", a: "hex" }));
  for (const other of [{ page: "screen:stats" }, { view: "menu" }, { only: "button" }]) assert.notEqual(lib.pageKey(page), lib.pageKey({ ...page, ...other }));
  assert.notEqual(lib.pageKey({ ...page, page: "screens-compare" }), lib.pageKey({ ...page, page: "screens-compare", screen: "stats" }));
});

test("A and B are one page, and columns keep their own", () => {
  const kept = (entries) => new Map(Object.entries(entries)), read = (map) => Object.fromEntries(map);
  const was = kept({ a1: { on: true }, b1: { on: false } });
  assert.deepEqual(plain(read(lib.carryOver(was, "a1", "b1"))), { a1: { on: true }, b1: { on: true } });
  assert.notEqual(was.get("a1"), was.get("b1")); // A copy, so columns can go their own way again.
  for (const [from, to] of [["a1", undefined], [undefined, "b1"], [undefined, undefined], ["a1", "a1"]]) assert.deepEqual(plain(read(lib.carryOver(kept({ a1: 1, b1: 2 }), from, to))), { a1: 1, b1: 2 });
});

test("contrast is WCAG's and rounds down", () => {
  assert.equal(Math.round(lib.contrast("#000000", "#FFFFFF")), 21);
  assert.equal(lib.ratioText(4.59), "4.5 : 1");
  assert.equal(lib.mix("#00000080", "#FFFFFF"), "#7f7f7f");
});

test("a screen draws from what was done on it, and its first state is the same without", () => {
  const draw = (id, state) => lib.screens.get(id).render(ctx("wise"), "", state).replace(/ds-[\w]+-\d+/g, "");
  for (const id of lib.screens.keys()) assert.equal(draw(id), draw(id, {}), id);
  assert.match(draw("home", { saved: true }), /Saved<\/span><\/span><\/button>/);
  assert.match(draw("settings", { miles: true }), /Miles/);
  assert.match(draw("refSpotify", { playing: true }), /aria-label="Pause"/);
  assert.match(draw("signIn", { busyUntil: 1 }), /aria-busy="true"/);
  assert.match(draw("refHex"), /ds-topBar-status" data-tone="warning"/);
  assert.doesNotMatch(draw("overlays", { closed: true }), /ds-bottomSheet/);
});

test("a Meter draws as many dashes as asked, and valueText stands in for the percentage", () => {
  const meter = (props) => ctx().render("meter", { kind: "segments", ...props }), dashes = (html) => html.match(/ds-meter-track/g).length, lit = (html) => html.match(/ds-meter-fill/g)?.length ?? 0;
  assert.deepEqual([dashes(meter({ value: 1 })), lit(meter({ value: 1 }))], [8, 8]);
  assert.deepEqual([dashes(meter({ segments: 4, value: 0.75 })), lit(meter({ segments: 4, value: 0.75 }))], [4, 3]);
  assert.match(meter({ value: 0.75 }), />75%</);
  assert.match(meter({ value: 0.75, valueText: "3 of 4" }), /aria-valuetext="3 of 4".*>3 of 4</);
  assert.doesNotMatch(meter({ value: 0.75, valueText: "" }), /75%/);
});

test("a Top Bar shows its status only when it has one, and no dot where Status Label has none", () => {
  const bar = (props, marker = "dot") => ctx().withSettings("statusLabel", { marker }).render("topBar", props);
  assert.doesNotMatch(bar({}), /ds-topBar-status/);
  assert.match(bar({ status: "danger" }), /data-tone="danger"><i><\/i>/);
  assert.match(bar({ status: "danger" }, "none"), /data-tone="danger"><span>/);
});

test("a quiet Link is a caption that ignores the style's own text role", () => {
  assert.match(ctx("hex").render("link", { placement: "standalone", emphasis: "quiet" }), /data-ds-text="caption"/);
  assert.match(ctx("hex").render("link", { placement: "standalone" }), /data-ds-text="body"/);
});
