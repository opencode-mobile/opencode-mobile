// The parts of the library that need no page. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { PENDING } from "./pending.mjs";
import { webCoverage } from "./coverage.mjs";
import { scripts } from "./sources.mjs";
import { specScript } from "./spec.mjs";
import { STRENGTH, WASH, washOver } from "../../design-system/contrast.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const sandbox = { console };
sandbox.window = sandbox;
sandbox.structuredClone = structuredClone;
vm.createContext(sandbox);
vm.runInContext(specScript(join(here, "../../..")), sandbox);
for (const file of scripts) vm.runInContext(readFileSync(join(here, file), "utf8"), sandbox, { filename: file });
const lib = sandbox.DSLibrary, plain = (x) => JSON.parse(JSON.stringify(x));
const ctx = (style = "linear") => lib.createContext({ style });
/** OpenCode with `changes`, a piece of a style file, laid over it: for what no shipped style says. */
const over = (changes) => {
  const own = { console, structuredClone }, lay = (base, more) => { for (const [key, x] of Object.entries(more)) base[key] = x && typeof x === "object" ? lay(base[key] && typeof base[key] === "object" ? base[key] : {}, x) : x; return base; };
  own.window = own;
  vm.createContext(own);
  vm.runInContext(specScript(join(here, "../../..")), own);
  lay([own.DS_SPEC.styles].flatMap((x) => (Array.isArray(x) ? x : Object.values(x))).find((s) => s.id === "opencode"), changes);
  for (const file of scripts) vm.runInContext(readFileSync(join(here, file), "utf8"), own, { filename: file });
  return own.DSLibrary.createContext({ style: "opencode" });
};
/** The same for sizes between two steps: `{ fab: { quiet: { sizeSmall: 36 } } }`. */
const sized = (between) => over({ between });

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
  assert.match(ctx("spotify").render("tabBar"), /ds-glyph-fill/);
  assert.doesNotMatch(ctx("wise").render("tabBar"), /ds-glyph-fill/);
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

test("a spec without its samples takes down the specimens that need them, and nothing else", () => {
  const old = { console: { ...console, error() {} }, structuredClone };
  old.window = old;
  vm.createContext(old);
  vm.runInContext(`${specScript(join(here, "../../.."))}delete DS_SPEC.samples;`, old);
  for (const file of scripts) vm.runInContext(readFileSync(join(here, file), "utf8"), old, { filename: file });
  const { components, screens, catalog, createContext, withSample } = old.DSLibrary, c = createContext({ style: "wise" });
  assert.equal(components.size, catalog.components.length - PENDING.components.length);
  assert.equal(screens.size, lib.screens.size);
  const missing = /no sample "\w+"/;
  assert.throws(() => c.render("renderedMarkdown"), missing);
  for (const { items } of components.get("renderedMarkdown").extra) assert.throws(() => withSample(components.get("renderedMarkdown"), items[0].props) && c.render("renderedMarkdown", items[0].props), missing);
  for (const [id, screen] of screens) if (id === "guide") assert.throws(() => screen.render(c), missing); else assert.match(screen.render(c), /ds-screenScaffold/, id);
  assert.match(c.render("renderedMarkdown", { document: lib.markdown("Still **drawn**.") }), /<strong>drawn<\/strong>/); // One that brings its own needs no sample.
});

test("a loading button can keep focus and is not disabled", () => {
  for (const id of ["button", "iconButton"]) { const html = ctx().render(id, { state: "loading" }); assert.match(html, /aria-busy="true"/); assert.match(html, /aria-disabled="true"/); assert.doesNotMatch(html, / disabled/); }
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
  assert.notEqual(lib.pageKey({ ...page, page: "screens", group: "wise" }), lib.pageKey({ ...page, page: "screens", group: "hex" }));
  assert.equal(lib.pageKey({ ...page, group: "wise" }), lib.pageKey({ ...page, group: "hex" }));
});

test("the step buttons go round the styles and pass over the one the other side has", () => {
  const ids = ["a1", "b1", "c1", "d1"], pair = { a: "a1", b: "b1" };
  assert.equal(lib.stepStyle(ids, pair, "a", 1), "c1");
  assert.equal(lib.stepStyle(ids, pair, "a", -1), "d1");
  assert.equal(lib.stepStyle(ids, pair, "b", -1), "d1");
  assert.equal(lib.stepStyle(ids, { a: "d1", b: "a1" }, "a", 1), "b1");
  const seen = [];
  for (let a = "a1"; !seen.includes(a); a = lib.stepStyle(ids, { a, b: "b1" }, "a", 1)) seen.push(a);
  assert.deepEqual(seen, ["a1", "c1", "d1"]);
});

test("the screens are the ones of screens.json, in groups that count them all", () => {
  const listed = sandbox.DS_SPEC.screens, groups = lib.groupsOf(listed, lib.styles);
  assert.deepEqual([...lib.screens.keys()].sort(), plain(listed).map((s) => s.id).sort());
  for (const s of listed) { assert.equal(lib.screens.get(s.id).title, s.title, s.id); assert.equal(!!lib.screens.get(s.id).sizes, !!s.wide, s.id); }
  assert.equal(groups[0].id, "generic");
  assert.equal(groups.reduce((n, g) => n + g.screens.length, 0), listed.length);
  const order = lib.styles.map((s) => s.id).filter((id) => groups.some((g) => g.id === id));
  assert.deepEqual(plain(groups.slice(1).map((g) => g.id)), plain(order));
  assert.ok(!groups.some((g) => g.id === "opencode")); // A style without screens has no group.
  assert.equal(lib.countOf({ screens: [1] }), "1 screen");
  assert.equal(lib.countOf({ screens: [1, 2, 3] }), "3 screens");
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

test("an Inline Notice carries its action and a close button together", () => {
  const notice = (props) => ctx().render("inlineNotice", { title: "Full", body: "Remove files.", actionLabel: "Clean up", ...props }), close = /aria-label="Dismiss"/;
  assert.match(notice({ action: "button", dismissible: true }), /ds-button[\s\S]*Clean up[\s\S]*aria-label="Dismiss"/);
  assert.match(notice({ action: "link", dismissible: true }), close);
  assert.match(notice({ action: "dismiss" }), close);
  assert.doesNotMatch(notice({ action: "button" }), close);
});

test("a paged Carousel has a Page Indicator and full-width items; a peek one has neither", () => {
  const row = (props) => ctx().render("carousel", { itemWidth: 150, pages: ["a", "b"], ...props });
  assert.match(row({ kind: "paged" }), /--item:100%[\s\S]*ds-pageIndicator/);
  assert.match(row({ kind: "peek" }), /--item:150px/);
  assert.doesNotMatch(row({ kind: "peek" }), /ds-pageIndicator/);
});

test("a quiet Search Field is filled in every style, and an Action Tile takes a picture only inline", () => {
  assert.match(ctx("spotify").render("searchField", { tone: "quiet" }), /data-set-field="filled"/);
  assert.match(ctx("spotify").render("searchField", {}), /data-set-field="inverse"/);
  const tile = (layout) => ctx().render("actionTile", { layout, source: "sample:1", label: "Walk" });
  assert.match(tile("inline"), /ds-actionTile-picture/);
  assert.doesNotMatch(tile("stacked"), /ds-actionTile-picture/);
});

test("what stands at the end of a field or a tile is a part of its own, and nothing is there without it", () => {
  const c = ctx(), button = c.render("iconButton", { glyph: "camera", accessibilityLabel: "Photo" });
  for (const id of ["textInput", "searchField"]) {
    const html = c.render(id, { trailing: button, state: "disabled" });
    assert.doesNotMatch(c.render(id), /ds-field-trailing/);
    assert.doesNotMatch(html, /aria-disabled/, "a disabled field disables no more than itself");
    assert.match(html, /<input[^>]* disabled/);
    if (id === "searchField") assert.ok(html.indexOf("ds-field-clear") < html.indexOf("ds-field-trailing"), "clear comes first");
    assert.match(c.render(id, { state: "disabled" }), /aria-disabled="true"/);
  }
  const tile = (props) => c.render("actionTile", { layout: "inline", label: "Pier", caption: "North", ...props });
  assert.match(tile({ trailing: c.render("icon", { glyph: "chevronRight" }) }), /^<button/);
  assert.match(tile({ trailing: button }), /^<div.*<button [^>]*ds-actionTile-hit[^>]*aria-label="Pier, North"/);
  assert.doesNotMatch(tile({ layout: "stacked", trailing: button }), /ds-actionTile-trailing/);
});

test("a List Item without the new settings has nothing of them, and a title's line holds what is after the text", () => {
  for (const { id } of lib.styles) assert.doesNotMatch(ctx(id).render("listItem", { trailing: "value", leading: "icon" }), /ds-listItem-line/, id);
  const level = ctx().withSettings("listItem", { trailingAlign: "title", chevronSize: "iconLg", leadingGlyph: "iconSm" });
  const html = level.render("listItem", { lines: "three", leading: "icon", trailing: "chevron", tone: "danger", toneOf: "row" });
  assert.match(html, /ds-listItem-line/);
  assert.match(html, /data-tone="danger" data-tone-of="row"/);
  assert.deepEqual([...html.matchAll(/data-size="(\w+)"/g)].map((m) => m[1]), ["small", "large"]);
});

test("a labelled Icon Button is one button that shows its accessibility label", () => {
  const button = (props) => ctx().render("iconButton", { accessibilityLabel: "Show PIN", ...props });
  assert.match(button({ label: "below" }), /^<button[^>]*aria-label="Show PIN"[\s\S]*ds-iconButton-label[^>]*>Show PIN</);
  assert.equal(button({ label: "below" }).match(/<button/g).length, 1);
  assert.doesNotMatch(button({}), />Show PIN</);
});

test("a Media Tile is named by its words, and by its accessibility label without any", () => {
  const tile = (props) => ctx().render("mediaTile", props);
  assert.match(tile({ title: "Slow Trains", caption: "Playlist" }), /aria-label="Slow Trains, Playlist"/);
  assert.match(tile({ title: "", caption: "Quiet releases" }), /aria-label="Quiet releases"/);
  const bare = tile({ title: "", caption: "", accessibilityLabel: "Harbour at night" });
  assert.match(bare, /aria-label="Harbour at night"/);
  assert.doesNotMatch(bare, /ds-mediaTile-words/);
});

test("a Mini Player draws a bar for a progress of 0 and none without one", () => {
  const strip = (props) => ctx().render("miniPlayer", props);
  assert.match(strip({ progress: 0 }), /role="progressbar"[^>]*aria-valuenow="0"/);
  assert.doesNotMatch(strip({ progress: undefined }), /progressbar/);
});

test("Buttons in a scrolling Button Group are compact and share no width; a stack ignores the layout", () => {
  const group = (props) => ctx().render("buttonGroup", { layout: "scroll", distribution: "fill", ...props });
  assert.match(group({}), /ds-button [^>]*data-size="compact" data-width="hug"/);
  assert.match(group({ axis: "stack" }), /ds-button [^>]*data-size="regular" data-width="fill"/);
});

test("a Mini Player is pressed through one button, named by its words or its accessibility label", () => {
  const strip = (props) => ctx().render("miniPlayer", { title: "Night Ferry", subtitle: "Low Tide Club", ...props });
  assert.match(strip({}), /ds-miniPlayer-hit" aria-label="Night Ferry, Low Tide Club"/);
  assert.match(strip({ accessibilityLabel: "Now playing, Night Ferry" }), /ds-miniPlayer-hit" aria-label="Now playing, Night Ferry"/);
});

test("an Avatar Group draws four at most and names them all", () => {
  const people = (n) => Array.from({ length: n }, (_, i) => ({ initials: "AB", name: `P${i + 1}` }));
  const group = (n) => ctx().render("avatarGroup", { avatars: people(n) });
  assert.equal(group(4).match(/data-ds="avatar"/g).length, 4);
  assert.equal(group(5).match(/data-ds="avatar"/g).length, 4);
  assert.match(group(5), />\+2</);
  assert.match(group(200), />\+99</);
  assert.match(group(5), /aria-label="P1, P2, P3, P4, P5"/);
});

test("what leads the Chips is not one of the choices", () => {
  const html = ctx().render("chips", { leading: "<i>first</i>" });
  assert.ok(html.indexOf("<i>first</i>") < html.indexOf('role="radiogroup"'));
});

test("a leading action starts a row of actions and ends a stack", () => {
  const labels = (style) => [...ctx(style).render("dialog", { state: "open", leadingAction: { label: "Discard" }, actions: [{ label: "Stay" }, { label: "Save" }] }).split("ds-dialog-actions")[1].matchAll(/>(Discard|Stay|Save)</g)].map((m) => m[1]);
  assert.deepEqual(labels("linear"), ["Discard", "Stay", "Save"]);
  assert.deepEqual(labels("wise"), ["Save", "Stay", "Discard"]);
});

test("a Status Stack puts the most urgent notice first and keeps the order of equal ones", () => {
  const notice = (tone, title) => ({ tone, title, body: "" }), html = ctx("opencode").render("statusStack", { visible: 2, notices: [notice("info", "One"), notice("danger", "Two"), notice("info", "Three"), notice("danger", "Four")] });
  assert.deepEqual([...html.matchAll(/>(One|Two|Three|Four)</g)].map((m) => m[1]), ["Two", "Four", "One", "Three"]);
  assert.equal(html.match(/role="listitem" hidden/g).length, 2);
  assert.match(html, />2 more</);
});

test("the chips of an Input Chips always have a shape, also where the style's Chips have none", () => {
  const { withSettings } = ctx("linear"), html = withSettings("inputChips", { fill: "ghost" }).render("inputChips", { state: "filled", tokens: ["<b>"] });
  assert.doesNotMatch(html, /ds-token"[^>]*ghost/);
  assert.match(html, /aria-label="Remove &lt;b&gt;"/);
});

test("a Code Input is one field, and draws no digit of a secure code", () => {
  const html = ctx().render("codeInput", { state: "filled", length: "four", kind: "secure", value: "246813" });
  assert.equal(html.match(/<input/g).length, 1);
  assert.equal(html.match(/>•</g).length, 4);
  assert.doesNotMatch(html, />2</);
});

test("Breadcrumbs mark where the person is, and have nothing to hide between two places", () => {
  const html = ctx().render("breadcrumbs", { items: ["Trips", "Old harbour"] });
  assert.match(html, /aria-current="page">Old harbour/);
  assert.doesNotMatch(html, /ds-breadcrumbs-more/);
});

test("an Image Viewer is dark in light mode only where the style says so", () => {
  const { colors } = lib.createContext({ style: "hex", mode: "dark" }), draw = (mode) => lib.createContext({ style: "hex", mode: "light" }).withSettings("imageViewer", { mode }).render("imageViewer", { state: "open", framed: false });
  assert.ok(draw("dark").includes(`--ds-color-bg:${colors.bg}`));
  assert.ok(!draw("theme").includes(`--ds-color-bg:${colors.bg}`));
});

test("a map that was removed stays off the list, and every overlay of a screen draws", () => {
  const { screens } = lib, offline = screens.get("offline");
  assert.doesNotMatch(offline.render(ctx(), "", { gone: ["Lake shore"] }), /Lake shore/);
  for (const [id, def] of screens) for (const [name, { draw }] of Object.entries(def.overlays ?? {})) assert.match(draw(ctx(), {}), /data-ds=/, `${id} ${name}`);
  for (const [id, def] of screens) for (const name of Object.values(def.held ?? {})) assert.ok(def.overlays[name], `${id} holds ${name}`);
});

test("a scaffold has a side only when it is given one, so phone screens stay as they are", () => {
  const withSide = [...lib.screens].filter(([, def]) => /ds-screenScaffold-side/.test(def.render(ctx(), "", {}))).map(([id]) => id).sort();
  assert.deepEqual(withSide, ["refLinearInbox", "saved"]);
  assert.deepEqual([...lib.screens].filter(([, def]) => def.sizes).map(([id]) => id).sort(), withSide);
  assert.match(lib.screens.get("saved").render(ctx(), "", {}), /ds-screenScaffold-side[\s\S]*ds-tabBar/);
});

test("the choice in a Navigation Drawer counts through its sections, and its items read the Rail's settings", () => {
  const html = ctx("spotify").render("navigationDrawer", { state: "open", framed: false, selected: 2, sections: [{ items: [{ glyph: "home", label: "One" }, { glyph: "home", label: "Two" }] }, { title: "More", items: [{ glyph: "home", label: "Three" }] }] });
  assert.equal(html.match(/aria-current/g).length, 1);
  assert.match(html, /aria-current="page" aria-label="Three"/);
  assert.match(html, /data-rail-indicator="bar"/);
});

test("the divider of a Split Pane is a named separator between the panes", () => {
  const html = ctx().render("splitPane", { primary: "<i>a</i>", secondary: "<i>b</i>", label: "Width of the <list>" });
  assert.match(html, /<i>a<\/i>[\s\S]*role="separator" tabindex="0"[^>]*aria-label="Width of the &lt;list&gt;"[\s\S]*<i>b<\/i>/);
});

test("marked gaps without one value are drawn and not empty, and an unknown bar keeps its value", () => {
  const draw = (more) => ctx("opencode").render("charts", { accessibilityLabel: "Climb", emptyText: "Nothing yet", summary: "Down", ...more });
  const gaps = [null, null, null].map((value, i) => ({ label: `${i}`, value })), down = draw({ kind: "sparkline", gaps: "mark", points: gaps });
  assert.equal(down.match(/ds-charts-gap/g).length, 3);
  assert.match(down, /aria-label="Climb, Down"/);
  assert.doesNotMatch(down, /NaN|Infinity|ds-charts-none/);
  for (const more of [{ gaps: "break", points: gaps }, { gaps: "mark", points: [] }]) assert.match(draw({ kind: "sparkline", ...more }), /ds-charts-none/);
  assert.match(draw({ kind: "bar", points: [{ label: "a", value: 3, unknown: true }, { label: "b", value: 6 }] }), /ds-charts-unknown"><\/i><i class="ds-charts-bar"/);
});

test("the divider of a Split Pane is heard as a button with a hint where the style says so, and is no stop without its keys", () => {
  const draw = (settings, props) => ctx("opencode").withSettings("splitPane", { heardAs: "button", ...settings }).render("splitPane", { primary: "a", secondary: "b", label: "Resize", hint: "Drag", ...props });
  assert.match(draw({}), /role="button" tabindex="0" aria-label="Resize" aria-description="Drag"/);
  assert.doesNotMatch(draw({}), /role="separator"|aria-value/);
  assert.match(draw({ handleKeys: "off" }), /role="button" tabindex="-1"/);
  assert.match(draw({}, { locked: true }), /data-locked[\s\S]*tabindex="-1"/);
});

test("with `halves` the shorter of key and value has its line up to half of the room, and the other the rest", () => {
  const at = (room, key, value) => lib.keyOfHalves(room, key, value);
  assert.deepEqual([at(288, 45, 388), at(288, 91, 388), at(288, 267, 388), at(148, 91, 388)], [45, 91, 144, 74]);
  assert.deepEqual([at(288, 388, 45), at(288, 388, 267)], [243, 144]);
  assert.equal(at(288, 100, 120), 100, "both fit");
  assert.equal(at(288, 150, 120), 168, "both fit, and the key has what it asks for");
});

test("Rendered Markdown draws every block, drops nothing it does not know, and never names a picture's address", () => {
  const { samples } = sandbox.DS_SPEC, draw = (name) => ctx().render("renderedMarkdown", { document: samples[name].document, imageLabel: "Image" }), guide = draw("guide");
  assert.deepEqual([...guide.matchAll(/aria-level="(\d)"/g)].map((m) => m[1]).join(""), "12324");
  for (const part of ["<blockquote", "<ul", "<ol", 'data-ds="table"', 'data-ds="codeSnippet"', 'data-ds="divider"']) assert.ok(guide.includes(part), part);
  assert.doesNotMatch(guide, /<img|light\.jpg/);
  assert.match(guide, /&lt;b&gt;raw HTML&lt;\/b&gt; or ~~struck out~~/);
  assert.match(draw("plain"), /\[ \] So does the box/);
});

test("the parsed samples are what the parser makes of their texts", () => {
  for (const [name, { markdown, document }] of Object.entries(sandbox.DS_SPEC.samples)) assert.deepEqual(plain(lib.markdown(markdown)), plain(document), name);
});

test("a Table marks the column that sorts, and only a sortable header is a button", () => {
  const html = ctx().render("table", { columns: [{ label: "Walk" }, { label: "Distance", align: "number", sortable: true }], rows: [["<i>Hill</i>", "5.1 km"]], sort: { column: 1, direction: "ascending" } });
  assert.equal(html.match(/<button/g).length, 1);
  assert.match(html, /<th scope="col" data-number aria-sort="ascending">/);
  assert.match(html, /<th scope="row">&lt;i&gt;Hill/);
});

test("a chart is read as its label, its summary and its values, without the gaps", () => {
  const draw = (props) => ctx().render("charts", { accessibilityLabel: "Distance", summary: "Mostly Monday", ...props }), points = [{ label: "Mon", value: 5, text: "5 km" }, { label: "Tue", value: null, text: "" }, { label: "Wed", value: 0, text: "0 km" }];
  const html = draw({ kind: "bar", points });
  assert.match(html, /role="group" aria-label="Distance, Mostly Monday"/);
  assert.deepEqual([...html.matchAll(/<li>([^<]*)</g)].map((m) => m[1]), ["Mon, 5 km", "Wed, 0 km"]);
  for (const kind of ["bar", "band", "sparkline", "proportion"]) assert.match(draw({ kind, points: [], emptyText: "Nothing yet" }), /data-state="empty"[\s\S]*Nothing yet/, kind);
  for (const kind of ["sparkline", "proportion"]) assert.doesNotMatch(draw({ kind, points: [points[2]] }), /NaN|Infinity/, kind);
});

test("the sixth part of a proportion has the colour of the first", () => {
  const html = ctx().render("charts", { kind: "proportion", points: Array.from({ length: 6 }, (_, i) => ({ label: `${i}`, value: 1, text: "1" })) });
  assert.deepEqual([...html.matchAll(/data-part="(\d)" style/g)].map((m) => m[1]).join(""), "012340");
});

test("the month and the time come from the locale, and days outside min and max are disabled", () => {
  const draw = (props) => ctx().render("dateTimePicker", { value: "2024-02-29", today: "2024-02-01", ...props }), first = (html) => html.match(/columnheader" aria-label="(\w+)/)[1];
  assert.equal(first(draw({ locale: "en-GB" })), "Monday");
  assert.equal(first(draw({ locale: "en-US" })), "Sunday");
  assert.match(draw({ locale: "de-DE" }), /Februar 2024/);
  assert.equal(draw({ locale: "en-GB" }).match(/data-day=/g).length, 29);
  assert.equal(draw({ locale: "en-US", kind: "time" }).match(/role="listbox"/g).length, 3);
  assert.equal(draw({ locale: "en-GB", kind: "time" }).match(/role="listbox"/g).length, 2);
  assert.equal(draw({ locale: "en-GB", min: "2024-02-10", max: "2024-02-20" }).match(/data-day="[^"]*"[^>]*aria-disabled="true"/g).length, 18);
});

test("a tree says how deep a row is and how many are beside it", () => {
  const html = ctx().render("treeRow", { rows: [{ title: "One", open: true, items: [{ title: "Two" }, { title: "Three" }] }, { title: "Four" }] });
  assert.match(html, /aria-level="2" aria-posinset="2" aria-setsize="2"[^>]*>[\s\S]*Three/);
  assert.equal(html.match(/aria-expanded/g).length, 1);
});

test("each row of a Reorderable List has a handle named after it", () => {
  const html = ctx().render("reorderableList", { rows: [{ title: "Boathouse" }, { title: "<b>" }], say: { handle: "Verschiebe {name}" } });
  assert.match(html, /aria-label="Verschiebe Boathouse"/);
  assert.match(html, /aria-label="Verschiebe &lt;b&gt;"/);
});

test("the Badges of a Navigation Rail take the style's tone", () => {
  const tone = (style) => ctx(style).render("navigationRail", { items: [{ glyph: "home", label: "Home", badge: 2 }] }).match(/ds-badge[^>]*data-tone="(\w+)"/)?.[1];
  assert.equal(tone("linear"), "accent");
  assert.equal(tone("wise"), "danger");
});

test("the settings table can say what every setting comes to and takes, in every style", () => {
  for (const { id: style } of lib.styles) for (const { id } of lib.catalog.components) for (const [key, setting] of Object.entries(lib.resolveSettings(ctx(style).style, id))) {
    const where = `${style} ${id}.${key}`, { type } = setting.spec;
    assert.equal(lib.tokenValue(ctx(style), setting) !== "", Boolean(type) && type !== "material", where);
    assert.doesNotMatch(lib.tokenValue(ctx(style), setting) + lib.accepts(setting), /undefined/, where);
  }
  assert.equal(lib.accepts(lib.resolveSettings(ctx("linear").style, "tabBar").material), "solid, glass");
});

/* README, "When it is drawn": a test for each line. */
const GLASS = { material: "glass", fits: true, inside: false, refused: false, less: false, able: true };
/** The outer element of a component in OpenCode, with `values` for its settings. */
const drawnWith = (id, values, props) => lib.createContext({ style: "opencode" }).withSettings(id, values).render(id, props);
const isGlass = (html) => /\bds-glass\b/.test(html);
test("glass is drawn when nothing speaks against it", () => {
  assert.equal(lib.drawsGlass(GLASS), true);
  assert.ok(isGlass(drawnWith("fab", { material: "glass", color: "surface" })));
});
test("glass, line 1: only where the setting asks for it", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, material: "solid" }), false);
  assert.ok(!isGlass(drawnWith("fab", { material: "solid", color: "surface" })));
});
test("glass, line 2: only with the settings it needs, and in a Toolbar at the bottom", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, fits: false }), false);
  for (const [id, values] of [["fab", { color: "accent" }], ["fab", { color: "primary" }], ["snackbar", { fill: "inverse" }], ["floatingDock", { fill: "inverse" }], ["miniPlayer", { fill: "inverse" }], ["tabBar", { fill: "fade" }]]) {
    const html = drawnWith(id, { ...values, material: "glass" });
    assert.ok(!isGlass(html), id);
    assert.match(html, /data-set-material="solid"/, `${id} counts as its default`);
  }
  assert.doesNotMatch(drawnWith("topBar", { actionMaterial: "glass", actionFill: "ghost" }), /ds-topBar-glass/);
  assert.match(drawnWith("topBar", { actionMaterial: "glass", actionFill: "tonal" }), /ds-topBar-glass/);
  assert.ok(isGlass(drawnWith("toolbar", { material: "glass" }, { placement: "bottom" })));
  assert.ok(!isGlass(drawnWith("toolbar", { material: "glass" }, { placement: "inline" })));
});
test("glass, line 3: not inside another glass surface", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, inside: true }), false);
  const c = lib.createContext({ style: "opencode" }).withSettings("fab", { material: "glass", color: "surface" });
  assert.ok(isGlass(c.on(false).render("fab")));
  assert.ok(!isGlass(c.on(true).render("fab")));
  assert.ok(!isGlass(c.on(true).withSettings("menu", { material: "glass" }).inMode("dark").render("menu", { state: "open", framed: false })), "it stays inside through a change of settings or mode");
});
/** The library in a window of its own, whose person or browser is as `make` says. */
const libraryWith = (make) => {
  const other = { console, structuredClone, ...make };
  other.window = other;
  vm.createContext(other);
  vm.runInContext(specScript(join(here, "../../..")), other);
  for (const file of scripts) vm.runInContext(readFileSync(join(here, file), "utf8"), other, { filename: file });
  return other.DSLibrary.createContext({ style: "opencode" });
};
const sheet = (file) => readFileSync(join(here, file), "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
test("glass, line 2: what is presented over the page by itself starts afresh, also when it was opened from glass", () => {
  const c = lib.createContext({ style: "opencode" }), limits = [...sheet("core/base.css").matchAll(/@scope \(\.ds-glass\) to \(:scope :is\(([^)]*)\)\)/g)].map((m) => m[1]);
  assert.deepEqual([...new Set(limits)], [limits[0], `${limits[0]}, .ds-field, .ds-filled`], "the washes also end at what has a fill of its own");
  assert.ok(sheet("components/navigation.css").includes(limits[0]), "a bar's own rule ends at the same places");
  assert.ok(sheet("core/base.css").includes(`.ds-glass :is(${limits[0]}):not(.ds-glass)`), "and there the colours are the page's again");
  // The layer of every overlay is one of them, whether it is opened, or drawn open.
  const layers = limits[0].split(", ").map((x) => (x.startsWith(".") ? new RegExp(`class="[^"]*(?<![\\w-])${x.slice(1)}(?![\\w-])`) : / popover="/));
  for (const [id, states] of [["bottomSheet", ["closed", "open"]], ["dialog", ["closed", "open"]], ["modal", ["closed", "open"]], ["menu", ["closed"]], ["contextMenu", ["closed", "open"]], ["popover", ["closed", "open"]], ["snackbar", ["shown"]], ["tooltip", ["hidden"]], ["select", ["open"]]]) for (const state of states) {
    const html = c.render(id, { state, framed: false });
    assert.ok(layers.some((x) => x.test(html)), `${id}, ${state}`);
  }
});
test("glass, line 3b: a round button over a docked glass bar is a wash on it", () => {
  const rules = sheet("components/layout.css"), on = '.ds-tabBar[data-set-container="docked"].ds-glass + .ds-fab.ds-ground';
  assert.match(rules, new RegExp(`${on.replace(/[.[\]()+]/g, "\\$&")} \\{ background-color: var\\(--ds-wash-plain\\); --ds-press-overlay: var\\(--ds-wash-rest\\);[^}]*backdrop-filter: none`));
  assert.match(drawnWith("fab", { material: "glass", color: "surface" }), /ds-ground ds-glass/);
});
test("an empty Checkbox and Radio keep their own fill inside glass, as a field does", () => {
  assert.ok(sheet("core/base.css").includes(":scope :is(.ds-checkbox-box, .ds-radioGroup-ring) { --ds-choice-empty: var(--ds-opaque-surface); }"));
  assert.match(sheet("components/inputs.css"), /\.ds-checkbox-box, \.ds-radioGroup-ring \{[^}]*background-color: var\(--ds-choice-empty, var\(--ds-color-surface\)\);/);
  for (const style of lib.styles) for (const theme of style.themes) for (const mode of ["light", "dark"]) {
    const c = lib.createContext({ style: style.id, theme: theme.id, mode });
    assert.equal(c.vars["--ds-opaque-surface"].toLowerCase(), lib.mix(c.colors.surface, c.colors.bg).toLowerCase(), `${style.id} ${theme.id} ${mode}`);
  }
});
test("glass, line 4: not where the theme cannot be read on it, and the playground says so", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, refused: true }), false);
  const wise = (mode, theme = "green") => lib.createContext({ style: "wise", theme, mode }).withSettings("menu", { material: "glass" });
  assert.ok(wise("dark").refusesGlass("menu"));
  assert.ok(!isGlass(wise("dark").render("menu", { state: "open", framed: false })));
  assert.ok(isGlass(wise("light").render("menu", { state: "open", framed: false })), "the other mode is another theme");
  assert.ok(!wise("light").refusesGlass("topBar"), "what only iOS refuses is drawn here");
  assert.ok(!wise("dark").inMode("light").refusesGlass("menu"), "it is the mode the surface is drawn in");
});
test("on glass every word and glyph is `text`, and only the glyph of a destructive action beside its word is `dangerText`", () => {
  for (const role of lib.INKS) assert.equal(lib.onGlass(role, "word"), "text", role);
  for (const role of lib.INKS) {
    assert.equal(lib.onGlass(role, "glyph"), "text", role);
    assert.equal(lib.onGlass(role, "glyphWithWord"), role === "dangerText" ? "dangerText" : "text", role);
  }
  const { vars } = lib.createContext({ style: "linear" }), glass = sheet("core/base.css").match(/\n\.ds-glass, \.ds-topBar-glass [^{]*\{([^}]*)\}/)[1]; // The shapes round a Top Bar's buttons are glass too.
  for (const role of lib.INKS) {
    assert.equal(vars[`--ds-ink-${role}`], `var(--ds-color-${role})`);
    assert.equal(vars[`--ds-glass-ink-${role}`], "var(--ds-color-text)");
    assert.ok(glass.includes(`--ds-ink-${role}: var(--ds-glass-ink-${role});`), role);
  }
});
test("a component colours its words and glyphs with an ink, which glass can change", () => {
  // These stand on a fill of their own.
  const OWN = /-soft\)|successSoft|dangerSoft/i;
  // The glyph of a destructive action, with its word beside it.
  // And the word itself where a style asks for it, not on glass: `check` holds it on a menu's own ground.
  const PLAIN = '.ds-root .ds-menu-panel[data-set-danger-color="danger"]:not(.ds-glass) .ds-menu-item[data-danger]:not([aria-disabled="true"])';
  const WITH_WORD = [PLAIN, `${PLAIN} > .ds-glyph`, '.ds-menu-item[data-danger] > .ds-glyph', '.ds-root .ds-iconButton[data-emphasis="danger"] > .ds-iconButton-shape'];
  for (const file of readdirSync(join(here, "components")).filter((x) => x.endsWith(".css"))) for (const [, selector, body] of sheet(`components/${file}`).matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
    const found = body.match(new RegExp(`(?<![\\w-])color: var\\(--ds-color-(${[...lib.INKS, "danger"].join("|")})\\)`));
    if (found && !WITH_WORD.includes(selector.trim())) assert.match(body, OWN, `${file}: ${selector.trim()}`);
  }
});
test("a danger Icon, Text and Icon Button take the ink that glass turns into `text`", () => {
  const primitives = sheet("components/primitives.css"), actions = sheet("components/actions.css");
  for (const part of ["text", "icon"]) assert.ok(primitives.includes(`.ds-${part}[data-tone="danger"] { color: var(--ds-ink-dangerText); }`), part);
  assert.ok(actions.includes('.ds-root .ds-iconButton[data-emphasis="danger"] { color: var(--ds-ink-dangerText); }'));
});
test("words in the danger tone are `dangerText`, and what is painted is `danger`", () => {
  const { style } = lib.createContext({ style: "opencode" });
  for (const fill of ["outline", "tonal"]) assert.equal(lib.resolveFill(style, fill, "danger").fg, "var(--ds-ink-dangerText)");
  assert.equal(lib.resolveFill(style, "outline", "danger").line, "var(--ds-color-danger)");
  assert.deepEqual([lib.resolveFill(style, "solid", "danger").bg, lib.resolveFill(style, "solid", "danger").fg], ["var(--ds-color-danger)", "var(--ds-color-onDanger)"]);
  for (const { themes } of lib.styles) for (const theme of themes) for (const mode of ["light", "dark"]) assert.ok(theme[mode].dangerText);
});
const dock = (made) => made.withSettings("floatingDock", { material: "glass" }).render("floatingDock");
test("glass, line 5: not for a person who asked for less transparency or more contrast", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, less: true }), false);
  const asked = (wish) => libraryWith({ matchMedia: (query) => ({ matches: query.split(", ").includes(wish), addEventListener() {} }) });
  for (const wish of ["(prefers-reduced-transparency: reduce)", "(prefers-contrast: more)", "(forced-colors: active)"]) assert.ok(!isGlass(dock(asked(wish))), wish);
  const none = dock(asked("nothing")), fallback = dock(asked("(prefers-contrast: more)"));
  assert.ok(isGlass(none));
  const solid = (html) => html.replace(/ data-set-material="\w+"/, "");
  assert.equal(solid(fallback), solid(drawnWith("floatingDock", { material: "solid" })), "the fallback is the component as with solid");
  assert.match(fallback, /data-set-material="glass"/, "and keeps the place it has as glass");
});
test("glass, line 5b: only in a browser that can blur what is behind", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, able: false }), false);
  assert.ok(!isGlass(dock(libraryWith({ CSS: { supports: () => false } }))));
  assert.ok(isGlass(dock(libraryWith({ CSS: { supports: () => true } }))));
});
test("the see-through fill is the component's own, laid over the page and then at 84%", () => {
  const { vars } = lib.createContext({ style: "linear", mode: "dark" }); // surfaceSunken is white at 8% over #0D0D0D there.
  assert.equal(vars["--ds-glass-surface"], "rgba(25, 25, 25, 0.84)");
  assert.equal(vars["--ds-glass-surfaceSunken"], "rgba(32, 32, 32, 0.84)");
});
test("the web draws every screen of screens.json, under the same title, and no other", () => {
  const byId = (one, other) => one.id.localeCompare(other.id), named = (list) => [...list].map(({ id, title }) => ({ id, title })).sort(byId);
  assert.deepEqual(plain(named(lib.screens.values())), plain(named(sandbox.DS_SPEC.screens)));
});

/** Inside glass, up to what is presented by itself or has a fill of its own. */
const washes = sheet("core/base.css").match(/\.ds-field, \.ds-filled\)\) \{([\s\S]*?)\n\}/)[1].trim().split("\n").map((x) => x.trim()).filter(Boolean);
test("the washes on glass are the ones that are checked, and do not add up", () => {
  const { vars } = lib.createContext({ style: "opencode" }), at = (name) => Number(vars[`--ds-wash-${name}`].match(/([\d.]+)%/)[1]) / 100;
  assert.equal(at("plain"), WASH["the wash"]);
  assert.equal(at("most"), WASH["what is selected, or pressed"]);
  assert.ok(Math.abs(at("rest") - washOver(at("plain"), at("most"))) < 1e-4);
  const [inNeutral, press] = washes, inMost = washes.find((x) => x.includes("--ds-wash-selected: transparent")), fills = ["surface", "surfaceRaised", "surfaceSunken"].flatMap((r) => [`--ds-color-${r}: transparent;`, `--ds-ground-${r}: transparent;`]);
  for (const fill of [...fills, "--ds-wash: transparent;"]) for (const rule of [inNeutral, inMost]) assert.ok(rule.includes(fill), fill);
  assert.match(inNeutral, /\.ds-ground, .*\) \* \{.*--ds-wash-selected: var\(--ds-wash-rest\)/);
  assert.match(press, /--ds-press-overlay: var\(--ds-wash-rest\)/);
  assert.match(inMost, /--ds-wash-selected: transparent; --ds-press-overlay: transparent/, "nothing in what is selected or pressed draws any");
});
test("a danger action in a Top Bar on glass has the colour glass gives a glyph without its word, single and joined", () => {
  const shapes = '.ds-topBar-glass .ds-topBar-side :is(.ds-iconButton:not([data-emphasis="primary"], [data-look], .ds-topBar-group *), .ds-topBar-group)';
  assert.ok(sheet("core/base.css").includes(`.ds-glass, ${shapes} { `), "the circle, or the capsule and the cells in it, take the inks of glass");
  assert.ok(sheet("components/navigation.css").includes(`.ds-root .ds-topBar${shapes} { position: relative; background-color: var(--ds-glass-surfaceSunken);`), "and win over the fill of a solid circle");
  const bar = (material, actionGroup) => drawnWith("topBar", { actionMaterial: material, actionFill: "tonal", actionGroup }, { title: "Trip", actions: [{ glyph: "trash", label: "Delete", emphasis: "danger" }, { glyph: "more", label: "More" }] });
  for (const group of ["separate", "joined"]) {
    assert.match(bar("glass", group), /class="[^"]*ds-topBar-glass/);
    assert.doesNotMatch(bar("solid", group), /ds-topBar-glass/, "solid stays red");
    assert.match(bar("glass", group), /ds-iconButton[^>]*data-emphasis="danger"/);
  }
});
test("on glass a selected item is told by a shape, also where the style changes only its ink", () => {
  const selected = washes.find((x) => x.includes("background-color: var(--ds-wash-selected)"));
  for (const part of ['.ds-tabBar[data-set-indicator="none"] > [aria-current]', '.ds-listItem[data-set-selected="text"][data-state="selected"]', '.ds-treeRow[data-set-selected="text"] .ds-tree-row[data-state="selected"]']) assert.ok(selected.includes(part), part);
  const bar = (labels) => drawnWith("tabBar", { indicator: "none", selectedGlyph: "outline", material: "glass", fill: "surface" }, { labels, items: [{ glyph: "home", label: "Home" }, { glyph: "menu", label: "More" }] });
  for (const labels of ["always", "none"]) {
    assert.equal(bar(labels).match(/ds-glyph-onGlass/g).length, 1, "a home can be solid, three lines cannot and have the wash alone");
    assert.equal(bar(labels).match(/aria-current="page"/g).length, 1);
  }
  assert.ok(washes.some((x) => x.endsWith(".ds-glyph-onGlass { display: inline; }")) && sheet("core/base.css").includes("\n.ds-glyph-onGlass { display: none; }"), "and it is an outline everywhere else");
});
test("a link on glass is underlined, whatever its style says", () => {
  assert.match(drawnWith("link", { underline: "none" }), /data-set-underline="none"/);
  assert.ok(washes.includes(":scope .ds-link.ds-link.ds-link { text-decoration-line: underline; }"));
});
test("a ground is opaque and a control's own fill is as the style has it", () => {
  const c = lib.createContext({ style: "linear", mode: "dark" }), filled = (html) => html.match(/--ds-box-bg:([^;]*);/)[1];
  assert.equal(c.colors.surfaceSunken, "#FFFFFF14");
  assert.equal(c.vars["--ds-ground-surfaceSunken"], "var(--ds-opaque-surfaceSunken)");
  assert.equal(c.vars["--ds-opaque-surfaceSunken"], "#202020");
  assert.equal(filled(c.render("surface", { level: "sunken", content: "" })), "var(--ds-ground-surfaceSunken)");
  assert.equal(filled(c.withSettings("inlineNotice", { fill: "tonal" }).render("inlineNotice", { tone: "neutral", title: "Saved" })), "var(--ds-ground-surfaceSunken)");
  assert.equal(filled(c.withSettings("button", { secondaryFill: "tonal" }).render("button", { emphasis: "secondary", label: "Copy" })), "var(--ds-color-surfaceSunken)");
});
test("the line of an empty control is borderControl, and a card keeps borderStrong", () => {
  assert.match(sheet("components/inputs.css"), /\.ds-checkbox-box, \.ds-radioGroup-ring \{[^}]*solid var\(--ds-color-borderControl\)/);
  assert.match(sheet("components/inputs.css"), /\n\.ds-field \{[^}]*--line: var\(--ds-color-borderControl\)/);
  assert.match(sheet("components/data.css"), /\.ds-selectableCard-check \{[^}]*solid var\(--ds-color-borderControl\)/);
  const { colors } = lib.createContext({ style: "zalando" });
  assert.equal(colors.borderControl, colors.borderStrong, "a theme without one has the other");
});

test("the web draws glass at the strength that is checked", () => {
  for (const holds of ["words", "glyphs"]) assert.match(lib.createContext({ style: "linear", mode: "dark" }).vars["--ds-glass-surface"], new RegExp(`, ${STRENGTH.web[holds]}\\)$`));
});

test("a Tab Bar's Badges take its badgeTone, and only a regular resting label keeps room for the bolder one", () => {
  const items = [{ glyph: "home", label: "Home" }, { glyph: "inbox", label: "Inbox", badge: true }];
  assert.match(drawnWith("tabBar", { badgeTone: "info" }, { items }), /ds-badge[^>]*data-tone="info"/);
  assert.match(drawnWith("tabBar", { restWeight: "regular" }, { items }), /data-words="Inbox"/);
  assert.doesNotMatch(drawnWith("tabBar", { restWeight: "same" }, { items }), /data-words/);
});
test("a tiny Avatar shows one initial and no badge", () => {
  const html = ctx().render("avatar", { size: "tiny", initials: "RO", badge: { kind: "dot" } });
  assert.match(html, />R<\/span>/);
  assert.doesNotMatch(html, /ds-badge/);
  for (const [initials, first] of [["E\u0301A", "E\u0301"], ["\u{1F469}\u200D\u{1F33E}\u{1F600}", "\u{1F469}\u200D\u{1F33E}"], ["", ""]]) assert.ok(ctx().render("avatar", { size: "tiny", initials }).includes(`>${first}</span>`), initials);
});
test("a docked fade has no line at its top, whatever the style's stroke is", () => {
  const rule = sheet("components/navigation.css").match(/\.ds-root \.ds-tabBar\[data-set-container="docked"\]\[data-set-fill="fade"\] \{([^}]*)\}/)[1];
  assert.match(rule, /border-block-start-width: 0;/);
  const box = (stroke) => drawnWith("tabBar", { container: "docked", fill: "fade", stroke }).match(/--ds-box-stroke:[^;]*/)[0];
  assert.equal(box("thick"), box("none"));
});
test("behind a floating Tab Bar that asks for it the page fades into the scaffold's own fill, and its end comes clear of the fade", () => {
  assert.match(lib.createContext({ style: "linear" }).render("tabBar"), /data-set-behind="fade"/);
  assert.match(drawnWith("tabBar", {}), /data-set-behind="page"/);
  const rules = sheet("components/layout.css"), fade = rules.match(/\[data-set-behind="fade"\]\)::before \{([^}]*)\}/)[1];
  assert.match(fade, /linear-gradient\(transparent, color-mix\(in srgb, var\(--ds-fade-color\) 90%, transparent\) var\(--faded\), var\(--ds-fade-color\)\); pointer-events: none/);
  assert.match(rules, /scroll-padding-block-end: calc\(var\(--covered, 0px\) \+ var\(--faded, 0px\)/);
  assert.doesNotMatch(rules.match(/\.ds-screenScaffold-floating \{([^}]*)\}/)[1], /--faded/, "what floats keeps its place over the bar");
});
test("the end corner of a scaffold stands alone as before, and other floating places share one layer in reading order", () => {
  const ctx = lib.createContext({ style: "opencode" }), draw = (slots) => ctx.render("screenScaffold", { content: "<p>Page</p>", ...slots });
  assert.doesNotMatch(draw({ floating: "<b>end</b>" }), /ds-screenScaffold-floats/);
  assert.doesNotMatch(draw({}), /ds-screenScaffold-float/);
  const all = draw({ floatingBar: "<b>row</b>", floating: "<b>end</b>", floatingCenter: "<b>middle</b>", floatingStart: "<b>start</b>", floatingTop: "<b>top</b>" });
  assert.deepEqual(all.match(/<b>\w+<\/b>|<p>/g), ["<b>top</b>", "<p>", "<b>start</b>", "<b>middle</b>", "<b>end</b>", "<b>row</b>"]);
});

test("a sheet's title is read before the buttons in its head, which are drawn as a Top Bar's and never of glass", () => {
  const props = { state: "open", framed: false, actions: [{ label: "Done" }] };
  const plain = lib.createContext({ style: "linear" }).render("bottomSheet", props);
  assert.doesNotMatch(plain, /ds-topBar|ds-overlay-foot|titleRow/);
  const html = lib.createContext({ style: "linear" }).render("bottomSheet", { ...props, headStart: [{ glyph: "arrowLeft", label: "Back" }], headEnd: [{ glyph: "close", label: "Close" }], foot: "<p>Foot</p>" });
  const order = ['role="heading"', 'aria-label="Back"', 'aria-label="Close"', "ds-bottomSheet-body", "<p>Foot</p>", "ds-bottomSheet-actions"].map((x) => html.indexOf(x));
  assert.ok(order.every((at, i) => at > (order[i - 1] ?? 0)), order.join());
  assert.doesNotMatch(html, /ds-topBar-glass/);
  assert.equal(html.match(/data-closes/g).length, 1, "only the cross closes");
});

test("a Modal's headEnd takes the place of its action", () => {
  const html = lib.createContext({ style: "linear" }).render("modal", { state: "open", framed: false, action: { label: "Save" }, headEnd: [{ glyph: "clock", label: "Earlier" }, { glyph: "plus", label: "New" }], foot: "<p>Foot</p>", actions: [] });
  assert.doesNotMatch(html, />Save</);
  assert.match(html, /aria-label="Earlier"[\s\S]*aria-label="New"[\s\S]*ds-modal-foot" data-last><p>Foot/);
  assert.doesNotMatch(html, /ds-topBar-glass/);
});

test("one action of a Top Bar has a look only where the style defines it, and then stands outside the capsule", () => {
  const bar = (style, look) => lib.createContext({ style }).render("topBar", { title: "Trip", actions: [{ glyph: "search", label: "Search" }, { glyph: "share", label: "Share" }, { glyph: "more", label: "More", look }] });
  assert.match(bar("spotify", "onPicture"), /data-look[^>]*aria-label="More"|aria-label="More"[^>]*data-look/);
  assert.doesNotMatch(bar("spotify", "nobody"), /data-look/);
  assert.equal(bar("opencode", "onPicture"), bar("opencode", undefined));
});

test("what is below a Top Bar's row comes after it, and there is nothing without it", () => {
  const html = ctx().render("topBar", { size: "large", below: "<b>here</b>" });
  assert.ok(html.indexOf("ds-topBar-row") < html.indexOf('<div class="ds-topBar-below"><b>here</b></div>'));
  assert.doesNotMatch(ctx().render("topBar"), /ds-topBar-below/);
});

/** What the web calls something else than the catalogue, or has no need to read, and why. An exception that is no longer needed fails too. */
const NAMED_DIFFERENTLY = {
  "emptyState.action": "The web takes the words alone, as `actionLabel`, and picks the Button's emphasis from the kind.",
  "textInput.submit: next, done, go": "Drawn as `enterkeyhint`, which only repeats the name of the option, so the check cannot see it.",
  "bottomSheet.keyboard: dismiss, expand": "The browser decides about the on-screen keyboard.",
  "textInput.onSubmit": "A page hears it from the field itself, with the browser's own event.",
  "textInput.onFocusChange": "A page hears it from the field itself, with the browser's own event.",
  "textInput.onEscape": "A page hears it from the field itself, with the browser's own event.",
  "textArea.onFocusChange": "A page hears it from the field itself, with the browser's own event.",
  "textArea.onReturn": "A page hears it from the field itself, with the browser's own event.",
  "textArea.onEscape": "A page hears it from the field itself, with the browser's own event.",
  "searchField.onSubmit": "A page hears it from the field itself, with the browser's own event.",
  "searchField.onFocusChange": "A page hears it from the field itself, with the browser's own event.",
  "searchField.onEscape": "A page hears it from the field itself, with the browser's own event.",
  "snackbar.onHeightChange": "A page measures the element.",
  "bottomSheet.onStopChange": "The element sends `ds-stop` with the same two words.",
};

test("the web reads every variant option, content field and setting of the catalogue, and no option beyond it", () => {
  const pending = [...PENDING.options, ...PENDING.content, ...PENDING.settings];
  const { missing, unknown, unbuilt } = plain(webCoverage()), named = [...missing.options, ...missing.content, ...missing.settings];
  assert.deepEqual(named.filter((name) => !NAMED_DIFFERENTLY[name] && !pending.includes(name)), [], "In the catalogue, not read by the web renderer");
  assert.deepEqual(pending.filter((name) => !named.includes(name)), [], "On pending.mjs, but drawn");
  assert.deepEqual(Object.keys(NAMED_DIFFERENTLY).filter((name) => !named.includes(name)), [], "Known exceptions that are no longer needed");
  assert.deepEqual(unknown, [], "Read by the web renderer, not in the catalogue");
  assert.deepEqual(unbuilt.sort(), [...PENDING.components].sort(), "In the catalogue and not built on the web, against pending.mjs");
});

test("the coverage check names what is missing on either side", () => {
  const { missing, unknown } = plain(webCoverage((catalog) => {
    const entry = (id) => catalog.components.find((c) => c.id === id);
    entry("card").variants.mood = ["calm", "loud"];
    entry("divider").variants.axis.push("diagonal", "curved");
    entry("listItem").content.push("ribbon");
    entry("dialog").content.push("picture");
    entry("table").style.shine = { options: ["dull", "bright"], default: "dull" };
    entry("treeRow").style.shadow = { type: "radius", default: "md" };
    entry("surface").variants.level = ["base", "raised", "sunken"];
    entry("dialog").variants.kind = entry("dialog").variants.kind.filter((kind) => kind !== "destructive");
  }));
  assert.deepEqual(missing.options.filter((name) => !NAMED_DIFFERENTLY[name] && !PENDING.options.includes(name)).sort(), ["card.mood: calm, loud", "divider.axis: diagonal, curved"]);
  assert.deepEqual(missing.content.filter((name) => !NAMED_DIFFERENTLY[name] && !PENDING.content.includes(name)).sort(), ["dialog.picture", "listItem.ribbon"]);
  assert.deepEqual(missing.settings.filter((name) => !PENDING.settings.includes(name) && !NAMED_DIFFERENTLY[name]).sort(), ["table.shine", "treeRow.shadow"]);
  assert.ok(unknown.includes("surface.level: inverse") && unknown.includes("dialog.kind: destructive"), unknown.join());
});

test("the tool draws in the values playground.md lists, and in nothing of a style", () => {
  const css = readFileSync(join(here, "shell.css"), "utf8"), doc = readFileSync(join(here, "../../../shared/design-system/playground.md"), "utf8");
  const [light, dark] = [/\n\.lib \{([^}]*)\}/, /\n\.lib\[data-mode="dark"\] \{([^}]*)\}/].map((rule) => new Map([...css.match(rule)[1].matchAll(/--tool-(\w+): ([^;]+);/g)].map((m) => [m[1], m[2]])));
  const colours = [...doc.matchAll(/^\| `(\w+)` \| `(#\w{6,8})` \| `(#\w{6,8})` \|/gm)], roles = [...doc.matchAll(/^\| `(\w+)` \| (\d+) \/ (\d+) \| (\d+) \|/gm)];
  assert.deepEqual([colours.length, roles.length], [12, 9]);
  for (const [, name, day, night] of colours) { assert.equal(light.get(name), day.toLowerCase(), name); assert.equal(dark.get(name), night.toLowerCase(), name); }
  for (const [, role, size, line, weight] of roles) assert.ok(light.get(role).startsWith(`${weight} ${size / 16}rem/${line / 16}rem`), role);
  for (const [mode, sheet] of [["light", light], ["dark", dark]]) {
    const reads = (name, under, least = 4.5) => assert.ok(lib.contrast(sheet.get(name), under) >= least, `${mode} ${name} on ${under}: ${lib.contrast(sheet.get(name), under)}`);
    for (const under of ["page", "side"]) { for (const name of ["text", "muted", "faint", "danger"]) reads(name, sheet.get(under)); reads("focus", sheet.get(under), 3); }
    for (const name of ["text", "muted"]) reads(name, sheet.get("raised"));
    // The edge shows on both of its sides, also where a stage has the page's own colour.
    const over = (top, under) => `#${[1, 3, 5].map((i) => { const [t, u] = [top, under].map((x) => parseInt(x.slice(i, i + 2), 16)), a = parseInt(top.slice(7), 16) / 255; return Math.round(u + (t - u) * a).toString(16).padStart(2, "0"); }).join("")}`;
    for (const style of lib.styles) for (const theme of style.themes) { const edge = over(sheet.get("edge"), theme[mode].bg); for (const side of [sheet.get("page"), theme[mode].bg]) assert.ok(lib.contrast(edge, side) >= 1.3, `${style.id} ${theme.id} ${mode} edge ${lib.contrast(edge, side)}`); }
    // Captions and headings lie on the stage of any theme.
    for (const style of lib.styles) for (const theme of style.themes) for (const name of ["text", "muted"]) reads(name, theme[mode].bg);
  }
});

test("a length that grows with the text grows with the preview's text too", () => {
  for (const file of ["components", "core"].flatMap((dir) => readdirSync(join(here, dir)).map((name) => join(here, dir, name))).filter((name) => /\.(js|css)$/.test(name))) {
    for (const [use] of readFileSync(file, "utf8").matchAll(/[\d}]rem\b.{0,28}/g)) assert.match(use, /rem \* var\(--ds-text-scale, 1\)/, file);
  }
});

test("what can take focus is one list, with the headers of an accordion in it", () => {
  assert.match(lib.focus.FOCUSABLE, /details > summary:first-of-type/);
  assert.match(ctx("wise").render("accordion"), /<details[^>]*><summary/);
  const own = ["core", "components"].flatMap((dir) => readdirSync(join(here, dir)).filter((x) => x.endsWith(".js")).filter((x) => readFileSync(join(here, dir, x), "utf8").includes("a[href], input")));
  assert.deepEqual(own, ["focus.js"]);
});

test("a wheel shows five rows, or three, and is a list where not even three have room", () => {
  const { wheelRows } = lib;
  assert.deepEqual([9, 5, 4.9, 3, 2.9, 0.5].map((n) => wheelRows(n)), [5, 5, 3, 3, "all", "all"]);
  assert.deepEqual([5, 3, 2.9].map((n) => wheelRows(n, true)), [5, 3, 1], "wheels side by side stay wheels");
});

test("an avatar's initials are held to a part of its width, less for more characters", () => {
  const fit = (initials, more = {}) => ctx("opencode").render("avatar", { initials, ...more }).match(/--fit:([\d.]+)/)[1];
  assert.deepEqual(["M", "MO", "+99", "MOTK"].map((x) => fit(x)), ["0.6", "0.45", "0.36", "0.3"]);
  assert.equal(fit("\u{1F469}\u200D\u{1F33E}"), "0.6", "a joined emoji is one character");
  assert.equal(fit("MO", { size: "tiny" }), "0.6", "tiny shows one");
});

test("a narrow window can bring a chosen group's style back, and Generic has none to bring back", () => {
  const shell = readFileSync(join(here, "shell.js"), "utf8");
  assert.match(shell, /styleOf\(state\.group\) && state\.style !== state\.group \? `<button [^`]*data-control="group"/);
  assert.ok(!lib.styles.some((s) => s.id === "generic"));
  assert.ok(!shell.includes("Composed only"), "not every screen is made of components alone");
});

test("a count on a bar's glyph grows only as far as the bar has room, and never under its size at 100% text", () => {
  const fit = (...x) => plain(lib.countFit(...x));
  assert.deepEqual(fit(40, 36, 20), { scale: 1, down: 0 }, "there is room");
  assert.deepEqual(fit(27, 36, 20), { scale: 0.75, down: 0 }, "the largest that fits");
  assert.deepEqual(fit(16, 40, 20), { scale: 0.5, down: 4 }, "no smaller than at 100%, and down over the glyph");
  for (const room of [10, 16, 19, 28, 36, 50]) { const { scale, down } = fit(room, 36, 20); assert.ok(36 * scale - down <= room + 1e-9, `${room}: over the line`); }
  assert.doesNotMatch(readFileSync(join(here, "components/navigation.js"), "utf8"), /count\.style\.cssText/, "that would take the Badge's own colours away");
});

test("a Carousel's item is never wider than its row, where its end could not come to rest in view", () => {
  assert.match(readFileSync(join(here, "components/data.css"), "utf8"), /\.ds-carousel-item \{[^}]*max-inline-size: 100%/);
});

test("a look changes its own instance and nothing inside it; an unknown one draws the default", () => {
  const spotify = ctx("spotify"), draw = (props, c = spotify) => c.render("iconButton", { emphasis: "tertiary", ...props });
  assert.match(draw({ look: "strong" }), /data-look="strong"[^>]*data-set-tertiary-color="text"/);
  assert.match(draw({}), /data-set-tertiary-color="textMuted"/);
  assert.equal(draw({ look: "nothing" }), draw({}));
  assert.equal(draw({ look: "strong" }, ctx("opencode")), draw({}, ctx("opencode")));
  const linear = ctx("linear"), outer = linear.render("surface", { look: "tight", content: linear.render("surface", {}) });
  assert.deepEqual([...outer.matchAll(/--ds-surface-pad:var\(--ds-space-(\w+)\)/g)].map((m) => m[1]), ["sm", "lg"]);
});

test("every look of every style draws something else than the default", () => {
  const { styles, components, catalog, looksOf } = lib;
  for (const style of styles) for (const [id, def] of components) for (const [look, values] of looksOf(style, id)) {
    const usual = ctx(style.id).settings(id);
    if (Object.entries(values).every(([key, value]) => usual[key] === value)) continue; // Named for the screens of other styles: here it is the default already.
    const c = ctx(style.id), entry = catalog.components.find((x) => x.id === id);
    const variants = [{}, ...Object.entries(entry.variants).flatMap(([k, all]) => all.map((v) => ({ [k]: v }))), ...(def.settings ?? []).map((s) => s.props ?? {})];
    const plain = (html) => html.replace(/ data-look="[^"]*"/, "").replace(/ds-\w+-\d+/g, "");
    assert.ok(variants.some((p) => plain(c.render(id, { ...p, look })) !== plain(c.render(id, p))), `${style.id} ${id} ${look} ${JSON.stringify(values)}`);
  }
});

test("a glyph of the app's own is drawn like the others", () => {
  const { defineGlyph } = lib, icon = (props) => ctx().render("icon", props);
  assert.match(icon({ glyph: "app.scooter" }), /ds-glyph ds-mirror"/);
  assert.match(icon({ glyph: "app.compass" }), /<path class="ds-glyph-fill"/);
  assert.throws(() => icon({ glyph: "app.nobody" }), /not registered/);
  assert.throws(() => defineGlyph("scooter", { paths: ["M0 0"] }), /app\.<name>/);
});

test("a badge is part of the name of what it is on, when it says what it means", () => {
  const badge = { kind: "count", count: 3, accessibilityLabel: "3 new" };
  assert.match(ctx().render("avatar", { accessibilityLabel: "Robin", badge }), /aria-label="Robin, 3 new"/);
  assert.match(ctx().render("iconButton", { accessibilityLabel: "Alerts", badge }), /aria-label="Alerts, 3 new"/);
  assert.match(ctx().render("iconButton", { accessibilityLabel: "Alerts", badge: { kind: "dot" } }), /aria-label="Alerts"/);
  assert.match(ctx().render("mediaTile", { title: "Hills", caption: "", badge: { label: "New" } }), /aria-label="Hills, New"/);
  assert.doesNotMatch(ctx().render("avatar", { size: "mini", initials: "MO", badge }), /ds-badge|MO/);
});

test("a Chat Thread finds its groups by kind, sender, time and what stands between", () => {
  const { groups } = lib.components.get("chatThread"), of = (...items) => plain(groups(items)).map((x) => x.group), at = (minutes) => minutes * 60000;
  const sent = { kind: "sent" }, mira = { kind: "received", sender: "Mira" }, noor = { kind: "received", sender: "Noor" }, reply = { kind: "reply" };
  assert.deepEqual(of(sent, sent, sent, mira), ["first", "middle", "last", "single"]);
  assert.deepEqual(of(mira, noor, noor), ["single", "first", "last"]);
  assert.deepEqual(of(reply, reply), ["single", "single"]);
  assert.deepEqual(of(sent, { date: "Today" }, sent), ["single", undefined, "single"]);
  assert.deepEqual(of(sent, { content: "<hr>" }, sent), ["single", undefined, "single"]);
  assert.deepEqual(of({ ...sent, at: at(0) }, { ...sent, at: at(5) }, { ...sent, at: at(11) }), ["first", "last", "single"]);
  assert.deepEqual(of({ ...sent, group: "single" }, sent), ["single", "last"]); // A caller that sets it is right.
  assert.deepEqual(of(sent, { ...reply, group: "middle" }, { ...mira, state: "working", group: "middle" }, mira), ["single", "single", "single", "single"]); // Except for an answer.
});

test("an answer keeps its sender and its end line whatever group it is given", () => {
  const reply = { kind: "reply", sender: "Guide", text: "At ten.", time: "9:42", status: "Read" };
  for (const group of ["first", "middle", "last"]) for (const html of [ctx().render("chatMessage", { ...reply, group }), ctx().render("chatThread", { start: "top", items: [{ kind: "sent", text: "When?" }, { ...reply, group }] })]) {
    assert.match(html, /ds-chatMessage-sender[^>]*>Guide</, group);
    assert.match(html, /ds-chatMessage-meta[^>]*><span dir="auto">9:42<\/span><span dir="auto">Read</, group);
    assert.doesNotMatch(html, /data-joined/, group);
  }
});

test("one of the pictures of a coat is named as the one that is shown", () => {
  const c = ctx("zalando"), strip = lib.screens.get("refZalandoItem").render(c, { size: "phone" }).match(/<div class="screen-looks">[\s\S]*?<\/div><\/div>/)[0];
  const names = [...strip.matchAll(/<span( data-chosen)?>[\s\S]*?aria-label="([^"]*)"/g)].map(([, chosen, name]) => [!!chosen, name.includes("the colour shown")]);
  assert.equal(names.length, 4);
  assert.deepEqual(names.filter(([, said]) => said), [[true, true]]);
  assert.ok(names.every(([chosen, said]) => chosen === said));
});

test("a Chat Message shows its sender first and its time last, and is one element when it is plain words", () => {
  const draw = (props) => ctx().render("chatMessage", { kind: "received", sender: "Mira", text: "On <my> way", time: "9:41", status: "Seen", ...props });
  assert.match(draw({}), /ds-chatMessage-heard">Mira, On &lt;my&gt; way, 9:41, Seen<[\s\S]*aria-hidden="true"/);
  assert.doesNotMatch(draw({ group: "middle" }), /ds-chatMessage-(sender|meta)/);
  assert.match(draw({ group: "first" }), /ds-chatMessage-sender/);
  assert.match(draw({ group: "middle", state: "failed" }), /ds-chatMessage-meta/);
  assert.match(draw({ state: "failed", status: "Not sent" }), /ds-chatMessage-meta[^>]*><span dir="auto">9:41<\/span><span class="ds-chatMessage-failed"><svg[\s\S]*?<\/svg><span dir="auto">Not sent</);
  assert.match(draw({ document: lib.markdown("On my `way`"), text: undefined }), /role="group" aria-label="Mira, 9:41, Seen"/);
  assert.match(draw({ kind: "reply", state: "working", status: "Reading" }), /ds-chatMessage-working[^>]*role="status"[\s\S]*>Reading</);
  assert.doesNotMatch(draw({ kind: "reply" }), /ds-box/);
});

test("the words of a Chat Message have a direction of their own only when they have a letter", () => {
  const draw = (text) => ctx().render("chatMessage", { kind: "received", sender: "Mira", text, time: "9:41" });
  for (const text of ["On my way", "10 min", "أهلا"]) assert.match(draw(text), /<div dir="auto"[^>]*ds-chatMessage-text/);
  for (const text of ["123 456?", "👍"]) assert.match(draw(text), /<div class="ds-chatMessage-text/);
  assert.doesNotMatch(draw("On my way"), /dir="auto"[^>]*ds-chatMessage-sender/);
});

test("the key of a Key Value Row has half of the row, but a word of either side comes first", () => {
  const share = (key, value) => lib.shareOfKey(300, 20, key, value);
  assert.equal(share(100, 100), 150); // Both are whole in the halves.
  assert.equal(share(200, 60), 200); // The key's word needs more, and there is room.
  assert.equal(share(80, 170), 110); // The value's does.
  assert.equal(share(200, 80), 200);
  assert.equal(share(200, 81), undefined); // Not both: the value goes under the key.
});

test("a large title folds only where the page is still scrolled after it, and the end of any page is reached", () => {
  const height = 60, room = 500;
  for (const over of [10, 40, 60, 68, 69, 80, 160]) {
    // Folding gives the title's height to the page, and a browser keeps the scroll inside the page.
    const bar = { dataset: { state: "resting" }, querySelector: () => ({ get offsetHeight() { return folded() ? 0 : height; } }) }, folded = () => bar.dataset.state === "scrolled" && !("stays" in bar.dataset);
    let top = 0;
    const page = { scrollHeight: room + over, get clientHeight() { return room + (folded() ? height : 0); }, get scrollTop() { return top; } };
    sandbox.getComputedStyle = () => ({ getPropertyValue: () => "8px" });
    const scroll = (to) => { for (let i = 0; i < 6; i++) { top = Math.max(0, Math.min(to, page.scrollHeight - page.clientHeight)); lib.parts.foldTitle(bar, page); } };
    scroll(1);
    assert.equal(folded(), over > height + 8, `${over}`);
    assert.equal(bar.dataset.state, "scrolled", `${over}`);
    scroll(1000);
    assert.equal(page.scrollTop + page.clientHeight, page.scrollHeight, `${over}`);
    assert.equal(bar.dataset.state, "scrolled", `${over}`);
    scroll(0);
    assert.deepEqual(plain(bar.dataset), { state: "resting" });
  }
  delete sandbox.getComputedStyle;
});

test("what stands on a picture is drawn in the dark colours in light mode, unless it follows the theme", () => {
  const c = lib.createContext({ style: "wise", mode: "light" }), dark = lib.createContext({ style: "wise", mode: "dark" }).colors.bg;
  for (const [id, props] of [["pictureOverlay", {}], ["mediaHeader", {}], ["carousel", { kind: "paged", indicator: "over" }]]) assert.ok(c.render(id, props).includes(`--ds-color-bg:${dark}`), id);
  assert.ok(!c.render("pictureOverlay", { mode: "theme" }).includes(`--ds-color-bg:${dark}`));
  assert.doesNotMatch(c.render("carousel", { kind: "peek", indicator: "over" }), /ds-onPicture/);
});

test("a Media Header names the page once", () => {
  for (const titlePlace of ["over", "under"]) assert.equal(ctx().render("mediaHeader", { titlePlace }).match(/role="heading"/g).length, 1);
});

test("a Section Header is a band only where the style says so, and a Page Section is named by its header", () => {
  assert.doesNotMatch(ctx().render("sectionHeader"), /ds-box/);
  assert.match(ctx().withSettings("sectionHeader", { band: "sunken" }).render("sectionHeader"), /ds-box ds-ground/);
  assert.match(ctx().render("pageSection", { header: { title: "Hours & prices" }, content: "x" }), /role="group" aria-label="Hours &amp; prices"/);
  assert.doesNotMatch(ctx().render("pageSection", { content: "x" }), /role="group"/);
});

test("joined fields keep their own labels and errors, and one box", () => {
  const html = ctx("bolt").render("fieldGroup", { rail: "marks", accessibilityLabel: "Trip", fields: [{ state: "filled", value: "Mill Lane 4", accessibilityLabel: "From" }, { state: "empty", placeholder: "Where to?", accessibilityLabel: "To", error: "Choose <a> place." }] });
  assert.match(html, /role="group" aria-label="Trip"/);
  assert.deepEqual([...html.matchAll(/<input[^>]*aria-label="([^"]*)"/g)].map((m) => m[1]), ["From", "To"]);
  const wrong = html.match(/data-wrong="([^"]*)"/)[1];
  assert.ok(html.includes(`id="${wrong}"`) && html.includes("Choose &lt;a&gt; place."));
  assert.equal(html.match(/aria-invalid="true"/g).length, 1);
  assert.equal(html.match(/class="ds-fieldGroup-rail" aria-hidden="true"/g).length, 2);
  assert.ok(!ctx("bolt").render("fieldGroup", { state: "disabled" }).includes("Weekend trip"));
});

test("a surface Floating Action Button has its hairline in every style that does not say otherwise itself", () => {
  const edge = (id, values = {}) => lib.createContext({ style: id }).withSettings("fab", { color: "surface", material: "solid", ...values }).render("fab", {}).match(/--ds-box-stroke:([^;"]*)/)?.[1];
  const line = edge("linear", { surfaceStroke: "hairline" }), bare = edge("linear", { surfaceStroke: "none" });
  assert.notEqual(line, bare);
  for (const { id, components } of lib.styles) assert.equal(edge(id), components.fab?.surfaceStroke === "none" ? bare : line, id);
  assert.equal(lib.styles.filter((s) => s.components.fab?.surfaceStroke === "none").map((s) => s.id).join(), "reddit");
  assert.equal(edge("hex", { stroke: "none" }), line, "`stroke` is for the filled ones");
});

test("the spinner of a mini button has the size of its glyph", () => {
  const css = readFileSync(join(here, "components/actions.css"), "utf8");
  const rules = css.split("\n").filter((l) => /\.ds-button\[data-size="mini"\].*ds-glyph/.test(l) && /width:/.test(l));
  assert.ok(rules.length >= 2);
  for (const rule of rules) assert.match(rule, /:is\(\.ds-glyph, \.ds-spinner\)/);
});

test("the line of a Chat Message that is working is in metaText", () => {
  for (const metaText of ["caption", "label"]) assert.match(drawnWith("chatMessage", { metaText }, { state: "working", kind: "reply", status: "Reading three files" }), new RegExp(`<div class="ds-chatMessage-working[^>]*data-ds-text="${metaText}"`));
});

test("a size between two steps reaches the control it names, and a style without one has none", () => {
  const linear = ctx("linear").vars, plainStyle = ctx("opencode").vars;
  assert.equal(linear["--ds-fab-size"], "47px");
  assert.equal(ctx("spotify").vars["--ds-slider-thumb"], "9px");
  assert.equal(ctx("spotify").vars["--ds-slider-gap"], "0px");
  assert.equal(ctx("spotify").vars["--ds-mediaHeader-height"], "384px");
  assert.equal("--ds-slider-gap" in plainStyle, false);
  const own = sized({ segmentedControl: { height: 36, radius: 10 }, actionTile: { radius: 14 } });
  assert.equal(own.vars["--ds-segmentedControl-height"], "36px");
  assert.equal(own.vars["--ds-segmentedControl-radius"], "10px");
  assert.match(own.render("actionTile"), /--ds-box-radius:var\(--ds-actionTile-radius\)/);
  assert.match(own.withSettings("actionTile", { radius: "xl" }).render("actionTile"), /--ds-box-radius:var\(--ds-radius-xl\)/, "a step that is asked for wins");
  assert.match(ctx("hex").render("actionTile"), /--ds-box-radius:var\(--ds-radius-/);
  assert.match(ctx("reddit").render("button", { size: "compact", look: "reddit.filter" }), /--ds-button-heightCompact:36px/);
  assert.doesNotMatch(ctx("reddit").render("button", { size: "compact" }), /heightCompact:36px/);
  assert.match(linear["--ds-button-textMini"], /^500 calc\(0\.90625rem \* var\(--ds-text-scale, 1\)\)\/calc\(/);
  assert.equal(linear["--ds-button-textMini-glyph"], "15px");
  for (const name of ["--ds-fab-size", "--ds-slider-thumb", "--ds-button-textMini"]) assert.equal(name in plainStyle, false, name);
});

test("a Mini Player action in the accent tone is coloured where the colour can be vouched for", () => {
  const strip = (props, style = ctx("spotify")) => style.render("miniPlayer", { title: "Night Ferry", actions: [{ glyph: "bookmark", label: "Saved", tone: "accent" }, { glyph: "play", label: "Play" }], ...props });
  assert.equal(strip({}).match(/<button data-tone="accent"/g).length, 1);
  const c = lib.createContext({ style: "spotify", mode: "dark" }), ground = strip({ tint: "#476B67" }, c).match(/--tint:(#[0-9A-Fa-f]{6})/)[1];
  assert.ok(lib.contrast(c.colors.accentText, ground) >= 3);
  assert.doesNotMatch(lib.createContext({ style: "spotify", overrides: { miniPlayer: { fill: "inverse" } } }).render("miniPlayer", { actions: [{ glyph: "play", label: "Play", tone: "accent" }] }), /<button data-tone="accent"/);
});

test("a row in its tone as a whole colours the subtitle too, and an Avatar takes a fill by its look", () => {
  assert.match(ctx().render("listItem", { tone: "link", toneOf: "whole", title: "Harbour desk", subtitle: "Odd questions", lines: "two" }), /data-tone-of="whole"/);
  const avatar = (look) => ctx("traderepublic").render("avatar", { look, initials: "O" });
  assert.match(avatar("quiet"), /--ds-box-bg:var\(--ds-color-borderStrong\)/);
  assert.match(avatar("traderepublic.help"), /--ds-box-bg:var\(--ds-color-link\);--ds-box-fg:var\(--ds-color-bg\)/);
  assert.match(ctx("traderepublic").render("avatarGroup", { avatars: [{ initials: "O", name: "Odile" }, { look: "quiet", initials: "T", name: "Tomas" }] }), /data-look="quiet"/);
});

test("what counts as a number is what samples/numbers.json says", () => {
  const { pattern, cases } = JSON.parse(readFileSync(new URL("../../../shared/design-system/samples/numbers.json", import.meta.url), "utf8"));
  assert.equal(lib.NUMBER, pattern);
  for (const { text, numbers } of cases) assert.deepEqual(lib.numbersIn(text).map(({ from, to, digits }) => [text.slice(from, to), text.slice(...digits)]).join("|"), numbers.map((n) => [n.whole, n.digits]).join("|"), text);
});

test("on a raised segment in dark the unseen dot is the label's colour only where the accent cannot be seen", () => {
  const lifted = { indicator: "raised", thumbFill: "raised" }, segments = [{ label: "All", count: 2, unseen: true }, { label: "Mine" }], turned = [];
  for (const style of lib.styles) for (const theme of style.themes) for (const mode of ["light", "dark"]) {
    const own = lib.createContext({ style: style.id, theme: theme.id, mode }), html = own.render("segmentedControl", { segments });
    if (/data-dot="text"/.test(html)) turned.push(`${style.id} ${theme.id} ${mode}`);
    assert.doesNotMatch(own.withSettings("segmentedControl", { thumbFill: "bg" }).render("segmentedControl", { segments }), /data-dot/);
    if (mode === "light") assert.doesNotMatch(own.withSettings("segmentedControl", lifted).render("segmentedControl", { segments }), /data-dot/);
  }
  assert.deepEqual(turned.sort(), ["bolt moss dark", "hex indigo dark", "linear standard dark", "reddit coal dark"]);
});

test("a Menu is as tall as samples/menu.json says, and on the side it says", () => {
  const { defaults, cases } = JSON.parse(readFileSync(new URL("../../../shared/design-system/samples/menu.json", import.meta.url), "utf8"));
  assert.equal(cases.length, 18);
  for (const { name, side, y, height, ...given } of cases) {
    const got = plain(lib.menuPlace({ ...defaults, ...given })), all = { ...defaults, ...given };
    assert.deepEqual({ ...got, y: +got.y.toFixed(2), height: +got.height.toFixed(2) }, { side, y, height }, name);
    assert.ok(side === "below" ? y >= all.bottom : y + height <= all.top, `${name}: it lies over its button`);
  }
});

test("what a Menu reads on its panel is there", () => {
  for (const id of ["menu", "contextMenu"]) for (const [key, value] of [["tallest", "room"], ["strokePlace", "over"], ["countDigits", "tabular"], ["separatorStroke", "system"]])
    assert.match(ctx("linear").withSettings(id, { [key]: value }).render(id, { state: "open" }), new RegExp(`ds-menu-panel[^>]* data-set-${key.replace(/[A-Z]/g, (x) => `-${x.toLowerCase()}`)}="${value}"`), `${id} ${key}`);
});

test("an Action Row gives its actions the widths samples/actionRow.json says", () => {
  const { defaults: { touch, ...defaults }, cases } = JSON.parse(readFileSync(new URL("../../../shared/design-system/samples/actionRow.json", import.meta.url), "utf8")), round = (x) => +x.toFixed(2);
  // Only the first half of a joined Split Button has a least width.
  for (const row of cases) for (const a of row.actions) if (a.menu && !a.halfGap) a.least = touch;
  assert.equal(cases.length, 36);
  // The cases hold whether or not the size of a pixel is known.
  for (const pixel of [0, 1 / 4, 1 / 3, 1 / 2.625, 1 / 2, 1]) for (const { name, lines, menus, ...row } of cases) {
    const drawn = plain(lib.actionRow({ ...defaults, ...row, pixel }));
    assert.deepEqual(drawn.map((line) => line.map((x) => round(x.width))), lines, name);
    assert.deepEqual(drawn.flat().filter((x) => x.menu).map((x) => round(x.menu)), menus, name);
  }
  // Without a word of the style the steps are those of the cases.
  const { padStep, padLeast, menuLeast, ...without } = defaults;
  for (const { name, lines, menus, ...row } of cases.filter((x) => !("padStep" in x))) assert.deepEqual(plain(lib.actionRow({ ...without, ...row })).map((line) => line.map((x) => round(x.width))), lines, name);
  // Half a pixel that the room is short is none, and a little more is.
  const { lines, menus, name, ...row } = cases[0], first = (room, pixel) => plain(lib.actionRow({ ...defaults, ...row, room, pixel }))[0].map((x) => x.width);
  for (const pixel of [1 / 3, 1 / 2, 1]) {
    assert.deepEqual(first(292 - pixel / 2 + 0.001, pixel), lines[0], `${pixel}`);
    assert.deepEqual(first(292 - pixel / 2 - 0.001, pixel), [120, 60, 72], `${pixel}`);
  }
});

test("a notice with iconUnlessNeutral has the picture of its kind, and a neutral one only its own", () => {
  const draw = (accent, props) => ctx("hex").withSettings("inlineNotice", { accent }).render("inlineNotice", { title: "Late", ...props }), same = (html) => html.replace(/data-set-accent="\w+"/, "");
  for (const tone of ["info", "success", "warning", "danger"]) assert.equal(same(draw("iconUnlessNeutral", { tone })), same(draw("icon", { tone })), tone);
  assert.equal(same(draw("iconUnlessNeutral", { tone: "neutral" })), same(draw("none", { tone: "neutral" })));
  assert.equal(same(draw("iconUnlessNeutral", { tone: "neutral", glyph: "clock" })), same(draw("icon", { tone: "neutral", glyph: "clock" })));
  assert.match(draw("iconUnlessNeutral", { tone: "danger", emphasis: "plain" }), /ds-tone/);
});

test("a Split Button that is loading has its spinner and its label, and its second half is off", () => {
  for (const halves of ["joined", "apart"]) {
    const html = (state) => ctx("hex").withSettings("splitButton", { halves }).render("splitButton", { state, label: "Merge", longPress: true });
    assert.match(html("loading"), /aria-busy="true"[^]*>Merge<[^]*ds-spinner/, halves);
    assert.match(html("loading").slice(html("loading").lastIndexOf("<button")), / disabled/, halves);
    assert.doesNotMatch(html("loading"), /data-long-press/, halves);
    assert.doesNotMatch(html("enabled"), /ds-spinner|aria-busy| disabled/, halves);
  }
});

test("a variant that is left out has the value the catalogue names", () => {
  assert.match(ctx().render("icon", { glyph: "home" }), /data-size="medium"/);
  for (const c of lib.catalog.components) for (const [key, value] of Object.entries(c.defaults ?? {})) assert.ok(c.variants[key].includes(value), `${c.id} ${key} ${value}`);
});

test("Input Chips takes the line and the placeholder of the style's Text Input", () => {
  for (const [style, line, placeholder] of [[over({ components: { textInput: { lineColor: "borderSoft", placeholderColor: "textFaint" } } }), "borderSoft", "textFaint"], [ctx("hex"), "border", "textMuted"]]) {
    const html = style.render("inputChips", { state: "empty" });
    assert.match(html, new RegExp(`data-set-line-color="${line}"`));
    assert.match(html, new RegExp(`data-set-placeholder-color="${placeholder}"`));
  }
});

test("a tint is the tone at the strength the style names, 12% without one, and the raised ground in neutral", () => {
  const own = over({ tint: { tag: { success: 0.14 }, inlineNotice: { danger: 0.1 } }, components: { tag: { fill: "tint" }, inlineNotice: { fill: "tint" } } });
  const tag = (props) => own.render("tag", props), notice = (props) => own.render("inlineNotice", props);
  assert.match(tag({ tone: "success" }), /--ds-color-success\) 14%/);
  assert.match(tag({ tone: "accent" }), /--ds-color-accent\) 12%/);
  assert.match(tag({ tone: "neutral" }), /surfaceRaised/);
  assert.match(notice({ tone: "danger" }), /--ds-color-danger\) 10%/);
  assert.doesNotMatch(notice({ tone: "danger", emphasis: "plain" }), /ds-box-bg/);
});

test("a caller's own action takes the place of the library's, beside the words where the style says so", () => {
  const html = ctx("opencode").render("inlineNotice", { action: "button", actionLabel: "Retry", actionContent: "<b>own</b>" });
  assert.match(html, /<b>own<\/b>/);
  assert.doesNotMatch(html, /Retry/);
  const end = (actionPlace) => { const x = ctx("opencode").withSettings("inlineNotice", { actionPlace }).render("inlineNotice", { action: "button", actionContent: "<b>own</b>" }); return x.indexOf("</div>") < x.indexOf("<b>own"); };
  assert.equal(end("end"), true);
  assert.equal(end("below"), false);
});

test("rows of a List Group carry their identity, and two cannot share one", () => {
  const group = (...ids) => ctx("hex").render("listGroup", { rows: ids.map((id) => ({ title: "Row", id })) });
  assert.match(group("a", "b"), /data-key="a".*data-key="b"/s);
  assert.throws(() => group("a", "a"), /same id/);
});

test("a segment says its count and what is new, and shrinks only where the style asks for it", () => {
  const props = { segments: [{ label: "All", count: 12, unseen: true }, { label: "Mine" }], unseenLabel: "new" };
  const html = ctx("opencode").withSettings("segmentedControl", { overflow: "shrink" }).render("segmentedControl", props);
  assert.match(html, /aria-label="All, 12, new"/);
  assert.match(html, /data-max-lines="1" data-min-scale="0.8"/);
  assert.doesNotMatch(ctx("hex").render("segmentedControl", props), /data-max-lines/);
  assert.doesNotMatch(ctx("hex").render("segmentedControl", { segments: [{ label: "Mine" }] }), /aria-label="Mine"/);
});

test("an Empty State takes the caller's own actions, two of them, and no glyph", () => {
  const html = ctx("opencode").render("emptyState", { glyph: "none", actionContent: "<b>one</b>", secondaryActionContent: "<b>two</b>" });
  assert.match(html, /<b>one<\/b>.*<b>two<\/b>/s);
  assert.doesNotMatch(html, /ds-button|ds-emptyState-glyph/);
});

test("a look of Chips can have its corner between two steps", () => {
  const own = sized({ chips: { "opencode.menu": { radius: 16 } } });
  const chips = (look) => own.render("chips", { look, items: [{ label: "One" }], selected: [0] });
  assert.match(chips("opencode.menu"), /--ds-chips-radius:16px/);
  assert.match(chips("opencode.menu"), /--ds-box-radius:var\(--ds-chips-radius\)/);
  assert.doesNotMatch(chips(), /--ds-chips-radius:16px/);
});

test("OpenCode's Spinner is the platform's own, with a track where a look asks for one, and a style may say how thick it is and how fast a Progress Bar fills", () => {
  const own = over({ looks: { spinner: { "opencode.track": { track: "borderSoft" } } }, between: { spinner: { strokeXl: 2.5 }, progressBar: { fill: 250 } } });
  const spinner = (props) => own.render("spinner", { accessibilityLabel: "Loading", ...props });
  assert.match(spinner({ size: "xl", tone: "muted", look: "opencode.track" }), /data-set-kind="system"[^>]*data-set-track="borderSoft"|data-set-track="borderSoft"[^>]*data-set-kind="system"/);
  assert.match(spinner({}), /data-set-track="none"/);
  const vars = own.vars;
  assert.equal(vars["--ds-spinner-strokeXl"], "2.5px");
  assert.equal(vars["--ds-progressBar-fill"], "250ms");
});

test("a line breaks at a gap or marks it, and keeps every point in its place", () => {
  const points = [1, 2, null, 3, null, 4, 5].map((value, i) => ({ label: `${i}`, value })), draw = (gaps, more) => ctx("hex").render("charts", { accessibilityLabel: "Climb", points, gaps, ...more });
  const starts = (html) => html.match(/<path d="([^"]*)"\/>/)[1].split("M").length - 1;
  assert.equal(starts(draw("skip")), 1);
  assert.equal(starts(draw("break")), 2);
  assert.equal(draw("break").split("<b style").length - 1, 1, "a point alone is a dot");
  assert.equal(draw("mark").split("ds-charts-gap").length - 1, 2);
  assert.doesNotMatch(draw("break", { points: [...points, { label: "7", value: null }] }), /<i style/, "no dot at the end when the last one is a gap");
});

test("a strip draws every point, says what was not measured, and hides when its place says it", () => {
  const points = [{ label: "8", value: 1, tone: "success", text: "calm" }, { label: "9", unknown: true, text: "not measured" }, { label: "10", unknown: true }];
  const html = ctx("opencode").render("charts", { kind: "strip", points, accessibilityLabel: "Wind" });
  assert.equal(html.split("<i data-unknown>").length - 1, 2);
  assert.match(html, /<li>8, calm<\/li><li>9, not measured<\/li><\/ul>/);
  const quiet = ctx("opencode").render("charts", { kind: "strip", points, accessibilityLabel: "" });
  assert.match(quiet, /aria-hidden="true"/);
  assert.doesNotMatch(quiet, /<ul|role="group"/);
});

test("bars that are all zero stay on the ground", () => {
  const html = ctx("hex").render("charts", { kind: "bar", accessibilityLabel: "Rain", points: [{ label: "a", value: 0 }, { label: "b", value: 0 }] });
  assert.equal(html.split("data-zero style=\"block-size:0%\"").length - 1, 2);
});

test("a notice is announced, and not where a style says so", () => {
  const draw = (made) => made.render("inlineNotice", { tone: "danger", title: "", body: "Not on this phone" });
  assert.doesNotMatch(draw(ctx("opencode").withSettings("inlineNotice", { announce: "none" })), /role="(alert|status)"/);
  for (const style of ["opencode", "hex"]) assert.match(draw(ctx(style)), /role="alert"/);
});

test("a share in percent takes the place of the last two digits", () => {
  assert.equal(ctx("opencode").vars["--ds-color-surfaceSunken"], "rgb(23 23 23 / 0.08)");
});

test("code in pieces keeps the caller's colours, wraps and has no copy button when it is told so", () => {
  const html = ctx("opencode").render("codeSnippet", { kind: "block", copy: "none", lines: "wrap", runs: [{ text: "a < b", color: "#112233" }, { text: " c" }], codeColors: { ground: "#445566" } });
  assert.match(html, /<span style="color:#112233">a &lt; b<\/span> c/);
  assert.match(html, /background-color:#445566/);
  assert.doesNotMatch(html, /<button|tabindex/);
  assert.match(ctx("hex").render("codeSnippet", { kind: "block", code: "x" }), /<button/);
});

test("a Selectable Card draws its mark, its preview and its tag", () => {
  const option = over({ looks: { selectableCard: { "opencode.option": { selected: "wash" } } } }).render("selectableCard", { look: "opencode.option", title: "Quiet", body: "One line", tag: "New", preview: "<b>picture</b>", accessibilityLabel: "Quiet, One line, New" });
  assert.match(option, /ds-selectableCard-ring/);
  assert.match(option, /data-set-selected="wash"/);
  assert.match(option, /ds-selectableCard-line.*data-ds="tag"/s);
  assert.match(option, /aria-label="Quiet, One line, New"/);
  const plain = ctx("opencode").render("selectableCard", { title: "Quiet" });
  assert.match(plain, /ds-selectableCard-chosen/);
  assert.doesNotMatch(plain, /ds-selectableCard-(ring|preview|line|check")/);
});

test("the blur under the thumb of a Segmented Control may differ from the step's, on one platform", () => {
  const read = (file) => JSON.parse(readFileSync(new URL(`../../../shared/design-system/${file}`, import.meta.url)));
  assert.deepEqual(read("catalog.json").components.find((c) => c.id === "segmentedControl").between.shadow, [2, 8]);
  const style = read("styles/opencode.json");
  assert.deepEqual([style.platforms.ios.pixels, style.platforms.ios.glass, style.platforms.android.pixels, style.platforms.android.glass], ["system", "system", undefined, undefined]);
  assert.equal(over({ platforms: { ios: { between: { segmentedControl: { shadow: 4 } } } } }).vars["--ds-segmentedControl-shadow"], undefined, "the web reads no platform");
});

test("a Tree Row has a second line, a slot for its picture, a tag, and a state while it loads", () => {
  const row = ctx("opencode").render("treeRow", { kind: "branch", state: "loading", title: "Walks", subtitle: "a / b", subtitleMaxLines: 1, subtitleCut: "start", leading: "<b>pic</b>", tag: "closed", dimmed: true, accessibilityLabel: "Walks, closed", loadingLabel: "Loading" });
  assert.match(row, /ds-tree-leading"><b>pic<\/b>/);
  assert.match(row, /data-dimmed data-two aria-label="Walks, closed" aria-description="Loading"/);
  assert.match(row, /data-cut="start"><bdi>a \/ b<\/bdi>/);
  assert.match(row, /data-ds="tag".*data-ds="spinner"/s);
  assert.doesNotMatch(ctx("opencode").render("treeRow", { title: "Walks", state: "loading" }), /aria-description/);
  assert.match(ctx("hex").render("treeRow", { title: "abcdefghijklmnopqrstuvwxyz", titleMaxLines: 1, titleCut: "middle" }), /<span>abcdefghijklmnop<\/span><span>qrstuvwxyz<\/span>/);
});

test("the box of a Feature Item takes the tint of its tone", () => {
  const own = over({ tint: { featureItem: { success: 0.14 } }, components: { featureItem: { iconContainer: "surface" } } });
  assert.match(own.render("featureItem", { title: "Done", body: "", tone: "success" }), /14%, transparent/);
  assert.doesNotMatch(own.render("featureItem", { title: "Done", body: "" }), /14%/);
});

test("an Action Tile has a badge, a label of its own for a screen reader, and changes its ground where the style says so", () => {
  const tile = ctx("opencode").withSettings("actionTile", { press: "ground" }).render("actionTile", { label: "Bell", caption: "", labelMaxLines: 1, badge: "<b>3</b>", accessibilityLabel: "Bell, 3 new" });
  assert.match(tile, /aria-label="Bell, 3 new"/);
  assert.match(tile, /ds-actionTile-badge"><b>3<\/b>/);
  assert.doesNotMatch(tile, /ds-press/);
  assert.match(ctx("hex").render("actionTile", { label: "Bell" }), /ds-press/);
});

test("Grid, Flow Layout, Readable Column and Bottom Fade take a size for one call", () => {
  const draw = (id, props) => ctx("hex").render(id, props);
  assert.match(draw("grid", { columns: "adaptive", minItemWidth: 160, minColumns: 2, maxColumns: 4 }), /--item:160px;--fewest:2;--most:4/);
  assert.doesNotMatch(draw("grid", { columns: "adaptive" }), /--item|--most/);
  assert.match(draw("flowLayout", { gap: "md", lineGap: 6 }), /gap:6px var\(--ds-space-md\)/);
  assert.match(draw("readableColumn", { maxWidth: 720 }), /max-inline-size:720px/);
  assert.match(draw("bottomFade", { height: 96, strength: "part" }), /data-strength="part"[^>]*|block-size:96px/);
});

test("a Progress Ring turns without a value, and a decorative one is silent", () => {
  const ring = ctx("opencode").render("progressRing", { kind: "indeterminate", decorative: true, diameter: 20, label: "Loading" });
  assert.match(ring, /--dial:20px/);
  assert.match(ring, /stroke-dasharray="28 100"/);
  assert.match(ring, /aria-hidden="true"/);
  assert.doesNotMatch(ring, /role="progressbar"|aria-valuenow|Loading/);
  assert.doesNotMatch(ctx("hex").render("progressRing", { kind: "indeterminate" }), /aria-valuenow|%/);
});

test("a stepped Slider names its steps and marks the default one, and a Meter fits on one line", () => {
  const slider = ctx("opencode").render("slider", { kind: "stepped", steps: 3, value: 50, stepLabels: ["Small", "Middle", "Large"], defaultStep: 1, accessibilityLabel: "Size" });
  assert.match(slider, /aria-valuetext="Middle"/);
  assert.equal(slider.match(/data-passed/g).length, 2);
  assert.equal(slider.match(/data-default/g).length, 1);
  assert.doesNotMatch(ctx("opencode").render("meter", { value: 0.004 }), /data-none/, "a little is still something");
  assert.match(ctx("opencode").render("meter", { value: 0 }), /data-none/);
  assert.match(ctx("opencode").render("meter", { layout: "row", label: "Rain", valueText: "4", tone: "info" }), /ds-meter-label.*ds-meter-track.*ds-meter-value/s);
});

test("a Section Header has a detail, a value and a title that can be pressed, and stays a heading", () => {
  const draw = (props) => ctx("opencode").render("sectionHeader", { title: "Fruit", action: "none", ...props });
  const count = draw({ detail: "3", accessibilityLabel: "Fruit, 3 items" });
  assert.match(count, /role="heading" aria-level="3" aria-label="Fruit, 3 items"/);
  assert.match(count, /ds-sectionHeader-detail"[^>]* aria-hidden="true">3</);
  const press = draw({ value: "Newest", pressable: true, accessibilityLabel: "Fruit, newest first" });
  assert.match(press, /role="heading"[^>]*><button type="button"[^>]*aria-label="Fruit, newest first"><span>Fruit \u00b7 <span class="ds-sectionHeader-value">Newest/);
  assert.doesNotMatch(press, /aria-level="3" aria-label/);
  assert.doesNotMatch(draw({}), /<button|ds-sectionHeader-detail/);
  assert.match(draw({ emphasis: "quiet", maxLines: 1, titleCut: "middle" }), /data-cut="middle"/);
});

test("a Button keeps its strength when it is disabled, fades when it is pressed, and asks for more when it is held, where the style says so", () => {
  const draw = (style, props) => ctx(style).render("button", props);
  assert.match(ctx("opencode").withSettings("button", { disabledLook: "plain" }).render("button", { state: "disabled" }), /data-off="plain"/);
  assert.doesNotMatch(draw("hex", { state: "disabled" }), /data-off/);
  assert.match(ctx("opencode").withSettings("button", { press: "fade" }).render("iconButton", { emphasis: "accent" }), /data-press="fade"/);
  assert.match(draw("hex", { longPress: true }), /data-long-press/);
  assert.match(draw("hex", { shape: "pill", maxLines: 1, minScale: 0.7 }), /--ds-box-radius:var\(--ds-radius-full\).*data-min-scale="0.7"/s);
  assert.match(ctx("opencode").withSettings("iconButton", { dangerFill: "solid" }).render("iconButton", { emphasis: "danger" }), /--ds-box-fg:var\(--ds-color-onDanger\)/);
  assert.match(ctx("opencode").render("iconButton", { shape: "square" }), /--ds-box-radius:var\(--ds-radius-sm\)/);
  assert.match(ctx("opencode").render("iconButton", { letters: "ab", accessibilityLabel: "Two letters" }), /aria-label="Two letters".*ds-iconButton-letters"[^>]*>ab</s);
});

test("a joined Button Group is one pill with lines in it, and a Split Button may be two halves", () => {
  const group = ctx("opencode").render("buttonGroup", { look: "joined", accessibilityLabel: "Map", buttons: [{ label: "Walks", active: true }, { label: "Boats" }, { label: "Snow", state: "disabled" }] });
  assert.equal(group.match(/ds-buttonGroup-line/g).length, 2);
  assert.equal(group.match(/aria-pressed="true"/g).length, 1);
  assert.doesNotMatch(ctx("hex").render("buttonGroup", { buttons: [{ label: "Walks" }, { label: "Boats" }] }), /aria-pressed|ds-buttonGroup-line/);
  const split = ctx("opencode").withSettings("splitButton", { halves: "apart" }).render("splitButton", { size: "medium", longPress: true, menuOpen: true });
  assert.match(split, /ds-button [^>]*>.*ds-iconButton/s);
  assert.match(split, /aria-haspopup="menu" aria-expanded="true"/);
  assert.match(split, /data-long-press/);
  assert.match(ctx("hex").render("splitButton", {}), /ds-splitButton-menu/);
});

test("a quiet Floating Action Button is a pill, lower and on a fill of its own where the style has one", () => {
  const draw = (own = ctx("opencode")) => own.render("fab", { look: "quiet", size: "small", label: "extended", labelContent: "To the end" });
  assert.match(draw(), /--ds-box-radius:var\(--ds-radius-full\)/);
  assert.doesNotMatch(draw(), /--ds-fab-sizeSmall/);
  assert.match(draw(sized({ fab: { quiet: { sizeSmall: 36 } } })), /--ds-fab-sizeSmall:36px/);
  assert.match(ctx("opencode").withSettings("fab", { color: "surface", surfaceFill: "floating" }).render("fab"), /surfaceFloating/);
});

test("a chip may open a menu, begin with a letter, have a name of its own, and be on or off by itself", () => {
  const draw = (style, props) => ctx(style).render("chips", { accessibilityLabel: "Show", ...props });
  const menu = draw("opencode", { look: "opencode.menu", selection: "none", selected: [0], items: [{ label: "Harbour", leadingLetter: { text: "H", fill: "#D6F0F5", color: "#0B5566" }, trailing: "menu", menuOpen: true, accessibilityLabel: "Place, Harbour" }] });
  assert.match(menu, /data-menu aria-haspopup="menu" aria-expanded="true" aria-label="Place, Harbour" data-chosen/);
  assert.match(menu, /ds-chip-letter"[^>]*aria-hidden="true">H</);
  assert.match(draw("hex", { selection: "multiple", items: [{ label: "Past ones", role: "switch" }] }), /type="checkbox"[^>]*role="switch"/);
  assert.doesNotMatch(draw("hex", {}), /data-menu|data-chosen|role="switch"|ds-chip-letter/);
});

test("a List Item says a caption, a status and a detail, shows what was found, and asks for more when it is held", () => {
  const draw = (style, props) => ctx(style).render("listItem", { title: "Harbour walk", ...props });
  const row = draw("opencode", { look: "opencode.compact", lines: "two", subtitle: "Along the water", caption: "9:41", captionMark: { glyph: "pin", accessibilityLabel: "Kept" }, status: { label: "Under way", tone: "accent" }, highlight: [0, 7], longPress: true });
  assert.match(row, /role="img" aria-label="Kept, 9:41"/);
  assert.match(row, /<mark class="ds-listItem-found">Harbour<\/mark> walk/);
  assert.match(row, /data-long-press/);
  assert.equal(row.match(/ds-listItem-row/g).length, 2);
  assert.match(draw("hex", { status: { label: "Two left" } }), /ds-listItem-side/);
  assert.doesNotMatch(draw("hex", { highlight: [4, 90] }), /<mark/);
  assert.doesNotMatch(draw("hex", { lines: "two", subtitle: "Along the water" }), /ds-listItem-(row|side|status|caption|run)|data-(long-press|wrap|emphasized)/);
  assert.match(draw("opencode", { look: "opencode.card", footer: "<i>Bring a coat</i>" }), /ds-listItem-whole[^>]*data-card>.*ds-listItem-footer"><i>Bring a coat/s);
  const { "opencode.card": card, "opencode.row": plain } = JSON.parse(readFileSync(join(here, "../../../shared/design-system/styles/opencode.json"), "utf8")).platforms.android.between.listItem;
  assert.deepEqual([card.footerPadX, card.footerPadY, plain.footerPadX], [0, 0, 0]);
});

test("a swipe action may be words alone, on a card of its own, and the caller may say whether the row is open", () => {
  const draw = (style, props) => ctx(style).render("swipeActions", props), one = { trailing: [{ label: "Remove", tone: "danger", accessibilityLabel: "Remove Harbour walk" }] };
  const open = draw("opencode", { look: "opencode.reveal", open: "trailing", ...one });
  assert.match(open, /data-state="revealed"/);
  assert.match(open, /aria-label="Remove Harbour walk" data-plain><span class="ds-swipeActions-label">Remove</);
  assert.match(open, /data-set-shape="card"/);
  assert.match(draw("hex", { open: "", ...one }), /data-state="resting"/);
  assert.doesNotMatch(draw("hex", {}), /data-plain|data-set-shape="card"/);
});

test("a size between two steps counts only where a style gives it, and not for every look", () => {
  for (const file of readdirSync(join(here, "components")).filter((x) => x.endsWith(".css"))) {
    for (const [, selector, body] of sheet(join("components", file)).matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
      for (const [, id] of selector.matchAll(/\.ds-(\w+)\[data-look\]/g)) assert.ok(!body.includes(`var(--ds-${id}-`), `${file}: ${selector.trim()} reaches the looks of every style`);
    }
  }
});

test("the web moves as a style says, and leaves out only what the README names", () => {
  const css = ["core/base.css", ...readdirSync(join(here, "components")).filter((x) => x.endsWith(".css")).map((x) => join("components", x))].map(sheet).join("\n");
  const readme = readFileSync(join(here, "../../../shared/design-system/README.md"), "utf8"), without = new Set(["button.enable", "iconButton.enable", "buttonGroup.press", "buttonGroup.state", "slider.thumb", "listItem.pop", "listItem.settle", "bottomSheet.resize", "textInput.focus"]);
  const catalog = JSON.parse(readFileSync(join(here, "../../../shared/design-system/catalog.json"), "utf8"));
  for (const { id, moves = [] } of catalog.components) for (const move of moves) assert.equal(css.includes(`var(--ds-move-${id}-${move}`), !without.has(`${id}.${move}`), `${id}.${move}`);
  for (const name of without) assert.ok(readme.includes(`\`${name}\``), name);
  const { vars } = over({ moves: { segmentedControl: { thumb: { ms: 180, curve: "out" } }, actionTile: { press: { spring: 260, damping: 0.62 } } } }), hex = ctx("hex").vars;
  assert.equal(vars["--ds-move-segmentedControl-thumb"], "180ms cubic-bezier(0, 0, 0.58, 1)");
  const spring = vars["--ds-move-actionTile-press"].match(/^(\d+)ms linear\((.*)\)$/), way = spring[2].split(", ").map(Number);
  assert.ok(+spring[1] > 260 && +spring[1] < 800 && way[0] === 0 && way.at(-1) === 1, spring[1]);
  assert.ok(Math.max(...way) > 1.05 && Math.max(...way) < 1.12, "it swings past its end once, by about 8%");
  assert.ok(!Object.keys(hex).some((x) => x.startsWith("--ds-move-")));
});

test("a size between two steps that is a strength has no unit, and a floating Surface takes its look's", () => {
  const catalog = JSON.parse(readFileSync(join(here, "../../../shared/design-system/catalog.json"), "utf8")), { style, render, vars } = over({ between: { surface: { "opencode.dock": { radius: 26, edge: 0.12, ground: 0.95 } } }, looks: { surface: { "opencode.dock": { strokePlace: "over" } } } });
  const flat = (sizes) => Object.entries(sizes).flatMap(([key, x]) => (typeof x === "object" ? flat(x) : [[key, x]]));
  for (const [id, sizes] of Object.entries(plain(style.between))) for (const [key, value] of flat(sizes)) {
    const range = catalog.components.find((c) => c.id === id).between[key];
    if (value > 0 && value < 1) assert.ok(typeof range[1] === "number", `${id}.${key}`);
    const drawn = [vars[`--ds-${id}-${key}`], ...lib.looksOf(style, id).map(([look]) => render(id, { ...lib.components.get(id).compare?.[0], look }).match(new RegExp(`--ds-${id}-${key}:([^;"]*)`))?.[1])].filter(Boolean);
    if (range[1] <= 1 && key !== "tracking") for (const x of drawn) assert.doesNotMatch(String(x), /px$/, `${id}.${key} is ${x}`);
  }
  const dock = render("surface", { level: "raised", look: "opencode.dock", content: "x" });
  for (const x of ["--ds-surface-radius:26px", "--ds-surface-edge:0.12;", "--ds-surface-ground:0.95;", 'data-set-stroke-place="over"', 'data-set-material="solid"']) assert.ok(dock.includes(x), x);
  const glass = (props) => ctx("opencode").withSettings("surface", { material: "glass" }).render("surface", { content: "x", ...props });
  assert.match(glass({ level: "raised" }), /ds-glass/);
  assert.doesNotMatch(glass({ level: "base" }), /ds-glass/, "only the raised level floats");
});

test("a Top Bar's title may open something, its subtitle has two slots, and the caller may say the whole", () => {
  const bar = (p, style = "linear", settings = {}) => ctx(style).withSettings("topBar", settings).render("topBar", { title: "Trip", ...p });
  assert.match(bar({ titleAction: true }), /role="heading"[^>]*><button type="button"[^>]*><span>Trip<\/span><svg/);
  assert.doesNotMatch(bar({ titleAction: true }), /aria-expanded/, "nothing is said of a title that may lead to a page");
  for (const titleOpen of [true, false]) assert.match(bar({ titleAction: true, titleOpen }), new RegExp(`<button[^>]*aria-expanded="${titleOpen}"`));
  assert.doesNotMatch(bar({ titleOpen: true }), /aria-expanded/, "it counts only with titleAction");
  const mine = bar({ actions: [], titleContent: "<b>Mine</b>", subtitle: "Three", status: "success", titleAction: true, accessibilityLabel: "Said" });
  assert.match(mine, /ds-topBar-content"><b>Mine<\/b><\/div>/);
  assert.doesNotMatch(mine, /Trip|Three|Said|role="heading"|<button/, "nothing of the bar's own is on it");
  assert.doesNotMatch(bar({ titleContent: "<b>Mine</b>", search: { state: "empty" } }), /Mine/);
  assert.doesNotMatch(bar({ titleContent: "<b>Mine</b>", size: "large" }), /Mine/);
  const both = bar({ subtitle: "Three", subtitleLeading: "<b>A</b>", subtitleTrailing: "<b>Z</b>", accessibilityLabel: "Trip, three, ready" });
  assert.match(both, /<b>A<\/b>.*Three.*<b>Z<\/b>/s);
  assert.match(both, /role="heading" aria-level="1" aria-label="Trip, three, ready"/);
  assert.match(both, /class="ds-topBar-line" aria-hidden="true"/);
  const alone = bar({ subtitleLeading: "<b>A</b>", subtitleTrailing: "<b>Z</b>" });
  assert.ok(!alone.includes("<b>A</b>") && alone.includes("<b>Z</b>"), "a state may stand alone, a mark before nothing may not");
  assert.match(bar({ divider: "hidden" }), /data-divider="hidden"/);
  assert.doesNotMatch(bar({ divider: "style" }), /data-divider/);
  const own = bar({ actions: [{ glyph: "more", label: "More" }] }, "opencode", { actionFill: "own", actionMaterial: "solid" });
  assert.match(own, /ds-iconButton[^>]*data-emphasis="secondary" data-size="regular"/, "an action is drawn as it is");
  assert.doesNotMatch(own, /ds-topBar-glass/);
  assert.match(bar({ actions: [{ glyph: "more", label: "More" }] }, "opencode", { actionFill: "own", actionMaterial: "glass" }), /ds-topBar-glass/);
});
