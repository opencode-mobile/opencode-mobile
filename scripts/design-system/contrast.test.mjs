// What contrast.mjs calculates for `tool.mjs check`. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { HELD_WHERE_SET, accept, GLASS, STRENGTH, WASH, contrast, contrastOnGlass, edgelessButton, faintLines, faintPlaceholders, faintWords, refusedGlass, stackOf, unreadableGlass, washOver, wordOnStack, recordsOf } from "./contrast.mjs";

const read = (path) => JSON.parse(readFileSync(new URL(`../../shared/design-system/${path}`, import.meta.url), "utf8"));
const catalog = read("catalog.json"), byId = new Map(catalog.components.map((c) => [c.id, c]));
const styles = read("styles/manifest.json").styles.map((id) => read(`styles/${id}.json`));
const settingsOf = (id) => ({ ...(byId.get(id).extends ? settingsOf(byId.get(id).extends) : {}), ...byId.get(id).style });
/** What check still says of a style after its accepted exceptions. */
const left = (style, messages) => accept(style.id, messages, read("accepted.json")).left;
/** A dark theme with a light raised surface, the hardest one for words on glass: a page, a text and a raised surface of its own, no style has them. */
const HARD = { bg: "#101210", text: "#E8EDE8", surfaceRaised: "#313831" };
/** Looks a setting up as check does. `changes` is `{ component: { key: value } }`. */
const lookup = (style, changes = {}) => (id, key) => {
  for (let c = byId.get(id); c; c = byId.get(c.extends)) for (const from of [changes, style.components]) if (from[c.id]?.[key] !== undefined) return from[c.id][key];
  return settingsOf(id)[key].default;
};
const styleOf = (id) => structuredClone(styles.find((s) => s.id === id));
const FILLS = { bg: "bg", surface: "surface", raised: "surfaceRaised", sunken: "surfaceSunken" };
const near = (got, wanted) => assert.ok(Math.abs(got - wanted) < 0.01, `${got} is not ${wanted}`);

test("contrast is WCAG's, with what is see-through laid over the page", () => {
  const colors = { bg: "#FFFFFF", text: "#000000", half: "#00000080", grey: "#777777" };
  near(contrast(colors, "text", "bg"), 21);
  near(contrast(colors, "grey", "bg"), 4.48);
  near(contrast(colors, "text", "half"), 5.24); // Black on #7F7F7F.
  near(contrast(colors, "text", "bg", 0), 1);
});

test("on glass the worse of white and black behind counts, with nothing for a blur", () => {
  const dark = { bg: "#000000", surface: "#000000", text: "#FFFFFF" };
  near(contrastOnGlass(dark, "surface", 1), 21);
  near(contrastOnGlass(dark, "surface", 0), 1);
  near(contrastOnGlass(dark, "surface", 0.5), 3.98); // White on the middle grey, from white behind.
  assert.ok(contrastOnGlass(dark, "surface", 0.8, 0.12) < contrastOnGlass(dark, "surface", 0.8, 0.06));
  const light = { bg: "#FFFFFF", surface: "#FFFFFF", text: "#000000" };
  near(contrastOnGlass(light, "surface", 0.5), 5.28); // Black on the middle grey, from black behind.
});

test("a component that may be glass is known here, and nothing else is", () => {
  const may = catalog.components.filter((c) => Object.values(settingsOf(c.id)).some((s) => s.type === "material")).map((c) => c.id);
  assert.deepEqual(Object.keys(GLASS).sort(), may.sort());
});

test("glass is refused in Wise's Green alone, and glass.json says where", () => {
  const refused = refusedGlass(styles, catalog), all = ["ios", "web", "android"];
  assert.deepEqual(read("glass.json").refused, refused);
  assert.deepEqual(Object.keys(refused), ["wise"]);
  assert.deepEqual(Object.keys(refused.wise), ["green"]);
  assert.deepEqual(refused.wise.green.light, { topBar: ["ios"], miniPlayer: ["ios", "web"] }); // The Mini Player could be `sunken`.
  assert.deepEqual(refused.wise.green.dark, {
    tabBar: all, surface: all, fab: all, topBar: ["ios"], miniPlayer: all, snackbar: all, floatingDock: ["ios"], toolbar: all, bottomSheet: all, menu: all, contextMenu: all, popover: all,
  });
});

test("red words are held, red fills are not, and a theme without a red for words uses its danger", () => {
  const style = styleOf("zalando"), dark = style.themes[0].dark;
  assert.deepEqual(faintWords(style, lookup(style)), []);
  delete dark.dangerText;
  assert.ok(faintWords(style, lookup(style)).some((m) => /^theme standard dark dangerText on \w+ is \d\.\d\d:1, under 4\.5:1$/.test(m)));
});

test("the strengths are the lowest that pass", () => {
  const shipped = styles.flatMap((style) => Object.keys(GLASS).filter((id) => Object.entries(settingsOf(id)).some(([key, s]) => s.type === "material" && lookup(style)(id, key) === "glass")).map((id) => [style, id]));
  assert.ok(shipped.length >= 5);
  const worst = (pairs, strength) => Math.min(...pairs.flatMap(([style, id]) => style.themes.flatMap((t) => [t.light, t.dark].map((colors) => contrastOnGlass(colors, GLASS[id].fill.setting ? FILLS[lookup(style)(id, "fill")] : GLASS[id].fill, strength, 0.12)))));
  const hardest = { themes: [{ light: HARD, dark: HARD }] }, floating = [...styles.map((s) => [s, "fab"]).filter(([s]) => s.id !== "wise"), [hardest, "fab"]];
  assert.ok(worst(floating, STRENGTH.ios.raisedGlyphs) >= 3 && worst(floating, STRENGTH.ios.raisedGlyphs - 0.05) < 3);
  assert.ok(worst(shipped, STRENGTH.ios.glyphs) >= 3 && worst(shipped, STRENGTH.ios.glyphs - 0.05) < 3);
  const panels = [[hardest, "popover"]];
  assert.ok(worst(panels, STRENGTH.ios.words) >= 4.5 && worst(panels, STRENGTH.ios.words - 0.04) < 4.5);
});

test("glass that cannot be read is named: component, role, state, mode and platform", () => {
  const messages = unreadableGlass(styleOf("wise"), "menu", settingsOf("menu")).map((f) => f.message);
  assert.ok(messages.includes("theme green dark menu cannot be glass on android: words in text on what is selected, or pressed (surfaceRaised at 92%) can be 3.82:1, under 4.5:1"), messages.join("\n"));
});

const GLYPH_SETTINGS = ["splitPane.handleColor", "searchField.clearColor", "treeRow.chevronColor", "selectableCard.ringColor"];
test("a faint colour that the gallery only shows as an example is refused as soon as a style sets it: for itself, for a platform or in a look", () => {
  for (const name of HELD_WHERE_SET) {
    const [component, key] = name.split("."), options = settingsOf(component)[key].options, faint = ["glyphFaint", "textFaint", "textSubtle"].find((role) => options.includes(role));
    const own = { [component]: { [key]: faint } }, ways = [{ components: own }, { platforms: { android: { components: own } } }, ...(name === "charts.highColor" ? [] : [{ looks: { [component]: { one: { [key]: faint } } } }])];
    for (const way of ways) {
      // Far too faint, so that only what is held is found.
      const style = { ...styleOf("bolt"), ...way };
      style.themes = style.themes.map((t) => ({ ...t, light: { ...t.light, textSubtle: "#EEEEEE", textFaint: "#EEEEEE", glyphFaint: "#EEEEEE" } }));
      const plainly = lookup(style), found = faintWords(style, (c, k) => (way.components?.[c]?.[k] ?? plainly(c, k)));
      // A glyph in a role the theme names itself is held for the role, on every ground.
      const glyphs = { textFaint: found, glyphFaint: faintLines(style, plainly) }[faint];
      assert.ok(found.some((m) => m.includes(`${name} ${faint} on `)) || (GLYPH_SETTINGS.includes(name) && glyphs?.some((m) => m.includes(` ${faint} on `))), `${name} ${Object.keys(way)}`);
    }
  }
});

test("faint words are found on every ground, and a role nothing puts on words is left alone", () => {
  const style = styleOf("linear");
  assert.deepEqual(faintWords(style, lookup(style)), []);
  style.themes[0].dark.textSubtle = "#5F5F5F";
  const found = faintWords(style, lookup(style));
  assert.ok(found.includes("theme standard dark listItem.valueColor textSubtle on surfaceRaised is 2.66:1, under 4.5:1"), found.join("\n"));
  assert.equal(found.length, 10); // Two settings on five grounds.
  const other = { listItem: { valueColor: "textMuted" }, sectionHeader: { color: "text" } };
  assert.deepEqual(faintWords(style, lookup(style, other)), []);
  assert.equal(faintWords(style, lookup(style, { ...other, pageHeader: { eyebrowColor: "textSubtle" } })).length, 5);
  assert.ok(faintWords(style, lookup(style, { ...other, pageHeader: { eyebrowColor: "textSubtle", eyebrowText: "display" } })).length < 5, "large words need 3");
});

test("a selected label is held on its own indicator", () => {
  const style = styleOf("linear");
  style.themes[0].light.primary = "#FF4C00";
  const found = (indicator) => faintWords(style, lookup(style, { tabBar: { selectedColor: "primary", indicator } })).filter((m) => m.includes("tabBar"));
  assert.match(found("none")[0], /selected label, primary on surface is 3\.\d\d:1/);
  assert.match(found("pill")[0], /selected label, primary on surfaceSunken/);
  // The pill is see-through in dark, and Tabs may stand on any ground.
  style.themes[0].dark.primary = "#8A8A8A";
  const tabs = faintWords(style, lookup(style, { tabs: { selectedColor: "primary", indicator: "pill" } }));
  assert.ok(tabs.some((m) => /dark tabs, the selected label, primary on surfaceSunken on surfaceRaised is 3\.\d\d:1/.test(m)), tabs.join("\n"));
  assert.match(found("block")[0], /selected label, onPrimary on primary/);
});

const colorsOf = (style, theme, mode) => { const own = styles.find((s) => s.id === style).themes.find((t) => t.id === theme)[mode]; return { ...own, dangerText: own.dangerText ?? own.danger }; };

test("a see-through ground is the colour it makes over the page, however deep it stands", () => {
  // A sunken Surface in a raised one, or in a panel's fallback: a Section Header and a destructive item in it.
  for (const [style, theme, role] of [["linear", "standard", "textSubtle"], ["linear", "standard", "dangerText"], ["wise", "green", "dangerText"]]) {
    const colors = colorsOf(style, theme, "dark");
    for (const grounds of [["surfaceRaised", "surfaceSunken"], ["surface", "surfaceSunken"], ["surfaceSunken", "surfaceSunken"], ["surfaceRaised", "surfaceSunken", "surfaceSunken"]]) {
      const ratio = wordOnStack(colors, role, grounds);
      assert.ok(ratio >= 4.5, `${style} ${theme} ${role} on ${grounds}: ${ratio}`);
      near(ratio, contrast(colors, role, "surfaceSunken"));
    }
  }
});

test("a control's own fill stays see-through, and is held on every ground for what stands on it", () => {
  const colors = colorsOf("linear", "standard", "dark");
  // In a sheet the two are told apart, which they would not be if the fill were opaque.
  assert.notDeepEqual(stackOf(colors, ["surfaceRaised"], "surfaceSunken"), stackOf(colors, ["surfaceSunken"]));
  for (const ground of ["bg", "surface", "surfaceRaised", "surfaceSunken"]) for (const role of ["text", "textMuted", "accentText"]) assert.ok(wordOnStack(colors, role, [ground], "surfaceSunken") >= 4.5, `${role} on ${ground}`);
  const style = styleOf("linear");
  style.themes[0].dark.textMuted = "#949494";
  assert.ok(faintWords(style, lookup(style)).some((m) => m.includes("textMuted on a control's surfaceSunken on surfaceSunken is 4.")), faintWords(style, lookup(style)).join("\n"));
});

test("washes on glass do not add up: together they are the strongest of them", () => {
  const drawn = (...washes) => washes.reduce((under, wash) => 1 - (1 - under) * (1 - washOver(under, wash)), 0);
  const plain = WASH["the wash"], most = WASH["what is selected, or pressed"], hard = HARD;
  const words = (wash) => contrastOnGlass(hard, "surfaceRaised", STRENGTH.web.words, wash);
  near(1 - (1 - plain) * (1 - most), 0.1728); // What the two were when they were laid on each other: under 4.5.
  assert.ok(words(0.1728) < 4.5);
  for (const [name, stack, wanted] of [
    ["Tabs with a neutral pill in a neutral Surface in a Popover", [plain, most], most],
    ["three neutral fills in each other", [plain, plain, plain], plain],
    ["a pressed Menu item", [most], most],
    ["a selected item that is pressed, in a Surface", [plain, most, most], most],
    ["a neutral Button in a pressed card", [most, plain], most],
  ]) {
    assert.ok(Math.abs(drawn(...stack) - wanted) < 1e-9, `${name}: ${drawn(...stack)}`);
    assert.ok(words(drawn(...stack)) >= 4.5, `${name}: ${words(drawn(...stack))}`);
  }
});

test("glass is refused for the worst fill a component may have, not for the one its style picked", () => {
  const wise = styleOf("wise");
  wise.components.toolbar.fill = "bg"; // An author may put `surface` there.
  const messages = unreadableGlass(wise, "toolbar", settingsOf("toolbar")).map((f) => f.message);
  assert.ok(messages.some((m) => m.startsWith("theme green dark toolbar cannot be glass on android") && m.includes("(surface at 92%) can be 4.33:1")), messages.join("\n"));
  assert.ok(refusedGlass(styles, catalog).wise.green.dark.toolbar.includes("android"));
});

test("ink that lies between the lightest and the darkest ground has no contrast to promise", () => {
  const colors = { bg: "#808080", surface: "#808080", text: "#858585" };
  near(contrastOnGlass(colors, "surface", 0.5), 1);
});

test("the line of an empty control is seen on everything it can stand on", () => {
  for (const style of styles) assert.deepEqual(left(style, faintLines(style, lookup(style))), [], style.id);
  const style = styleOf("linear");
  delete style.themes[0].dark.borderControl; // It is then borderStrong, the line of a card.
  assert.ok(faintLines(style, lookup(style)).includes("theme standard dark borderControl on surface is 1.76:1, under 3:1: the line of an empty control"), faintLines(style, lookup(style)).join("\n"));
});

test("a mark that is only a line, and a Switch that is off, are seen", () => {
  const style = styleOf("linear");
  style.themes[0].light.primary = "#C8C8C8";
  const ring = { radioGroup: { onColor: "primary", mark: "dot" } };
  assert.ok(faintLines(style, lookup(style, ring)).some((m) => /radioGroup, chosen, primary on bg is 1\.\d\d:1/.test(m)));
  assert.deepEqual(faintLines(style, lookup(style, { checkbox: { onColor: "primary", mark: "check" } })), []);
  style.themes[0].light.textSubtle = "#B0B0B0";
  assert.ok(faintLines(style, lookup(style)).some((m) => m.includes("switch, off, its thumb (bg) on textSubtle")));
});

test("the faintest words are held at 3 : 1, and a style without the role is not held twice", () => {
  const style = styleOf("linear"), dark = style.themes[0].dark;
  dark.textFaint = "#5A5A5A";
  assert.ok(faintWords(style, lookup(style)).some((m) => m.includes("textFaint on surface is") && m.includes("under 3:1")));
  delete dark.textFaint;
  assert.ok(!faintWords(style, lookup(style)).some((m) => m.includes("textFaint")));
});

test("a placeholder is held at 4.5 : 1 on the fill its field has, over every ground", () => {
  const styles = catalog.styles ?? read("styles/manifest.json").styles;
  for (const id of styles) assert.deepEqual(left(styleOf(id), faintPlaceholders(styleOf(id), lookup(styleOf(id)))), [], id);
  const linear = () => styleOf("linear"), style = linear(), dark = style.themes[0].dark;
  dark.textMuted = dark.textFaint; // What it was drawn in: on a raised Surface that is 2.51.
  const found = faintPlaceholders(style, lookup(style));
  assert.ok(found.some((m) => m.startsWith("theme standard dark placeholder textMuted on surfaceSunken on surfaceRaised is 2.51:1") && m.includes("textInput") && m.includes("searchField, quiet")), found.join("\n"));
  const reddit = styleOf("reddit");
  reddit.themes[0].light.bgDeep = "#B0B8BC";
  assert.deepEqual(faintPlaceholders(reddit, lookup(reddit)).filter((m) => m.includes("on bgDeep on")), []);
  assert.ok(faintPlaceholders(reddit, lookup(reddit, { textInput: { fieldFill: "deep" } })).some((m) => m.includes("on bgDeep is") && m.includes("fieldGroup")), "the fill of a look");
  assert.ok(faintPlaceholders(linear(), (id, key) => (key === "placeholderColor" ? "textFaint" : lookup(linear())(id, key))).length > 0, "a style that may not have a faint one");
  const spotify = styleOf("spotify");
  spotify.themes[0].dark.textInverse = "#808080";
  assert.ok(faintPlaceholders(spotify, lookup(spotify)).some((m) => m.includes("textInverse on surfaceInverse")), "an inverse Search Field");
});

test("on glass the line under a glyph reaches 3 : 1 on the wash and beside it", () => {
  for (const id of read("styles/manifest.json").styles) {
    const style = styleOf(id), refused = refusedGlass([style], catalog);
    for (const theme of style.themes) for (const mode of ["light", "dark"]) for (const fill of ["surface", "bg"]) for (const [platform, strength] of Object.entries(STRENGTH)) {
      if (refused[id]?.[theme.id]?.[mode]?.tabBar?.includes(platform)) continue;
      for (const wash of [0, WASH["what is selected, or pressed"]]) { const ratio = contrastOnGlass(theme[mode], fill, strength.glyphs, wash); assert.ok(ratio >= 3, `${id} ${theme.id} ${mode} ${platform} ${fill} at ${wash}: ${ratio}`); }
    }
  }
});

test("a filled dot of a Code Input is held at 3 : 1 as a mark", () => {
  const style = styleOf("traderepublic");
  assert.deepEqual(faintLines(style, lookup(style)), []);
  for (const theme of style.themes) theme.dark.success = "#103018";
  assert.ok(faintLines(style, lookup(style)).some((m) => m.includes("codeInput, a dot that is filled, success on bg is")));
});

test("a surface Floating Action Button keeps an edge on the page: a line that is seen, or a shadow where the style wants no line", () => {
  for (const style of styles) assert.deepEqual(edgelessButton(style, lookup(style)), [], style.id);
  const hex = styleOf("hex"); // No shadow, so the line is all there is.
  assert.equal(edgelessButton(hex, lookup(hex, { fab: { surfaceStroke: "none" } })).length, 1);
  assert.deepEqual(edgelessButton(hex, lookup(hex, { fab: { surfaceStroke: "none", elevation: "mid" } })), []);
  hex.themes[0].light.border = "#00000004";
  assert.ok(edgelessButton(hex, lookup(hex)).some((m) => m.includes("light fab, the edge of a surface button")), edgelessButton(hex, lookup(hex)).join());
});

test("an exception is one pair at one ratio, for OpenCode only, and one that is not met any more is an error", () => {
  const faint = "theme a light textMuted on bg is 4.02:1, under 4.5:1", worse = "theme a dark textMuted on bg is 3.10:1, under 4.5:1", tailed = "theme a light borderControl on bg is 2.00:1, under 3:1: the line of an empty control";
  const records = { opencode: recordsOf([faint, tailed], () => "the app's") };
  assert.deepEqual(accept("opencode", [faint, tailed], records), { left: [], taken: [{ message: faint, why: "the app's" }, { message: tailed, why: "the app's" }], errors: [] });
  assert.deepEqual(accept("opencode", [faint, tailed, worse], records).left, [worse], "another mode is another exception");
  const moved = accept("opencode", [faint.replace("4.02", "4.01"), tailed], records);
  assert.equal(moved.left.length, 1);
  assert.match(moved.errors[0], /not so any more.*4\.02/);
  assert.deepEqual(accept("hex", [faint], records).left, [faint], "no other style takes OpenCode's");
  assert.match(accept("hex", [faint], { hex: records.opencode }).errors[0], /hex cannot have exceptions/);
  assert.match(accept("opencode", [faint], { opencode: [{ ...records.opencode[0], why: "" }] }).errors[0], /does not say why/);
});
