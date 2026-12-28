// The parts of the library that need no page. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { PENDING } from "./pending.mjs";
import { webCoverage } from "./coverage.mjs";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const sandbox = { console };
sandbox.window = sandbox;
sandbox.structuredClone = structuredClone;
vm.createContext(sandbox);
vm.runInContext(specScript(join(here, "../../..")), sandbox);
const FILES = ["core/runtime.js", "core/logic.js", "core/markdown.js", "core/focus.js", ...["primitives", "actions", "inputs", "lists", "data", "feedback", "navigation", "overlays", "layout"].map((x) => `components/${x}.js`), "screens.js"];
for (const file of FILES) vm.runInContext(readFileSync(join(here, file), "utf8"), sandbox, { filename: file });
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
  for (const file of FILES) vm.runInContext(readFileSync(join(here, file), "utf8"), old, { filename: file });
  const { components, screens, catalog, createContext, withSample } = old.DSLibrary, c = createContext({ style: "wise" });
  assert.equal(components.size, catalog.components.length);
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
});

test("A and B on a narrow window share a copy, which goes back to the style shown last", () => {
  const columns = () => new Map([["a1", { state: { n: 1 } }], ["b1", { state: { n: 2 } }]]), done = (m) => plain(Object.fromEntries([...m].map(([k, v]) => [k, v.state.n])));
  const shut = (m, last, edit) => { lib.carryOver([m], undefined, "a1"); lib.carryOver([m], "a1", "b1"); if (edit) m.get(lib.PAIR).state.n = edit; if (last === "a1") lib.carryOver([m], "b1", "a1"); lib.carryOver([m], last, undefined); return done(m); };
  assert.deepEqual(shut(columns(), "a1"), { a1: 1, b1: 2 });
  assert.deepEqual(shut(columns(), "b1"), { a1: 1, b1: 2 }); // Nothing was done, so nothing is written.
  assert.deepEqual(shut(columns(), "a1", 9), { a1: 9, b1: 2 });
  assert.deepEqual(shut(columns(), "b1", 9), { a1: 1, b1: 9 });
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
const GLASS = { material: "glass", fits: true, inside: false, less: false, able: true };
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
  for (const file of FILES) vm.runInContext(readFileSync(join(here, file), "utf8"), other, { filename: file });
  return other.DSLibrary.createContext({ style: "opencode" });
};
test("glass, line 4: not for a person who asked for less transparency or more contrast", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, less: true }), false);
  const asked = (wish) => libraryWith({ matchMedia: (query) => ({ matches: query.split(", ").includes(wish), addEventListener() {} }) });
  for (const wish of ["(prefers-reduced-transparency: reduce)", "(prefers-contrast: more)", "(forced-colors: active)"]) assert.ok(!isGlass(asked(wish).render("floatingDock")), wish);
  const none = asked("nothing").render("floatingDock"), fallback = asked("(prefers-contrast: more)").render("floatingDock");
  assert.ok(isGlass(none));
  const solid = (html) => html.replace(/ data-set-material="\w+"/, "");
  assert.equal(solid(fallback), solid(drawnWith("floatingDock", { material: "solid" })), "the fallback is the component as with solid");
  assert.match(fallback, /data-set-material="glass"/, "and keeps the place it has as glass");
});
test("glass, line 5: only in a browser that can blur what is behind", () => {
  assert.equal(lib.drawsGlass({ ...GLASS, able: false }), false);
  assert.ok(!isGlass(libraryWith({ CSS: { supports: () => false } }).render("floatingDock")));
  assert.ok(isGlass(libraryWith({ CSS: { supports: () => true } }).render("floatingDock")));
});
test("the see-through fill is the component's own, laid over the page and then at 84%", () => {
  const { vars } = lib.createContext({ style: "linear", mode: "dark" }); // surfaceSunken is white at 8% over #0D0D0D there.
  assert.equal(vars["--ds-glass-surface"], "rgba(25, 25, 25, 0.84)");
  assert.equal(vars["--ds-glass-surfaceSunken"], "rgba(32, 32, 32, 0.84)");
});
test("small text on glass over the tool's backdrop stays about as readable as when it was measured", () => {
  // The middle of a disc of the backdrop, blurred together with the lines round it, under the see-through fill. Within 0.15 of the pixels a browser draws, whose worst was 4.2.
  const FLOOR = 4;
  const parse = (v) => (v[0] === "#" ? [...v.slice(1).match(/../g).map((x) => parseInt(x, 16)), 255].slice(0, 4).map((x, i) => (i === 3 ? x / 255 : x)) : v.match(/[\d.]+/g).map(Number));
  const over = ([r, g, b, a], under) => [r, g, b].map((x, i) => x * a + under[i] * (1 - a));
  const mix = (one, other, share) => one.map((x, i) => x * share + other[i] * (1 - share));
  const saturate = (c, by) => { const grey = c[0] * 0.213 + c[1] * 0.715 + c[2] * 0.072; return c.map((x) => Math.min(255, Math.max(0, grey + (x - grey) * by))); };
  const light = (c) => c.map((x) => x / 255).map((x) => (x <= 0.04045 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4)).reduce((sum, x, i) => sum + x * [0.2126, 0.7152, 0.0722][i], 0);
  const ratio = (one, other) => { const [low, high] = [light(one), light(other)].sort((a, b) => a - b); return (high + 0.05) / (low + 0.05); };
  for (const style of ["opencode", "linear"]) for (const mode of ["light", "dark"]) {
    const { colors, vars, style: { size, spacing } } = lib.createContext({ style, mode }), page = parse(colors.bg);
    const [, blur, saturation] = vars["--ds-glass-blur"].match(/blur\((\d+)px\) saturate\((\d+)%\)/).map(Number);
    const lines = mix(over(parse(colors.textSubtle), page), page, spacing.sm / (spacing.sm + spacing.md));
    const disc = 1 - Math.exp(-((size.controlLg / 2) ** 2) / (2 * blur ** 2)); // How much of the blurred middle is the disc's.
    for (const [fill, text] of [["surfaceRaised", "textMuted"], ["surface", "textMuted"], ["surface", "accentText"]]) for (const colour of ["accent", "warning"]) {
      const seen = over(parse(vars[`--ds-glass-${fill}`]), saturate(mix(over(parse(colors[colour]), page), lines, disc), saturation / 100));
      const got = ratio(over(parse(colors[text]), seen), seen);
      assert.ok(got >= FLOOR, `${style} ${mode}: ${text} on glass of ${fill} over ${colour} is ${got.toFixed(2)}`);
    }
  }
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
});
test("what is below a Top Bar's row comes after it, and there is nothing without it", () => {
  const html = ctx().render("topBar", { size: "large", below: "<b>here</b>" });
  assert.ok(html.indexOf("ds-topBar-row") < html.indexOf('<div class="ds-topBar-below"><b>here</b></div>'));
  assert.doesNotMatch(ctx().render("topBar"), /ds-topBar-below/);
});

/** What the web calls something else than the catalogue, and why. An exception that is no longer needed fails too. */
const NAMED_DIFFERENTLY = {
  "emptyState.action": "The web takes the words alone, as `actionLabel`, and picks the Button's emphasis from the kind.",
};

test("the web reads every variant option, content field and setting of the catalogue, and no option beyond it", () => {
  const pending = [...PENDING.options, ...PENDING.content, ...PENDING.settings];
  const { missing, unknown, unbuilt } = plain(webCoverage()), named = [...missing.options, ...missing.content, ...missing.settings];
  assert.deepEqual(named.filter((name) => !NAMED_DIFFERENTLY[name] && !pending.includes(name)), [], "In the catalogue, not read by the web renderer");
  assert.deepEqual(pending.filter((name) => !named.includes(name)), [], "On pending.mjs, but drawn");
  assert.deepEqual(Object.keys(NAMED_DIFFERENTLY).filter((name) => !named.includes(name)), [], "Known exceptions that are no longer needed");
  assert.deepEqual(unknown, [], "Read by the web renderer, not in the catalogue");
  assert.deepEqual(unbuilt, [], "In the catalogue, not built on the web");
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
  assert.deepEqual(missing.options.filter((name) => !PENDING.options.includes(name)).sort(), ["card.mood: calm, loud", "divider.axis: diagonal, curved"]);
  assert.deepEqual(missing.content.filter((name) => !NAMED_DIFFERENTLY[name] && !PENDING.content.includes(name)).sort(), ["dialog.picture", "listItem.ribbon"]);
  assert.deepEqual(missing.settings.filter((name) => !PENDING.settings.includes(name)).sort(), ["table.shine", "treeRow.shadow"]);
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
