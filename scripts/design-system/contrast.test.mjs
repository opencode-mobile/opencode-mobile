// What contrast.mjs calculates for `tool.mjs check`. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { GLASS, STRENGTH, contrast, contrastOnGlass, faintWords, refusedGlass, unreadableGlass } from "./contrast.mjs";

const read = (path) => JSON.parse(readFileSync(new URL(`../../shared/design-system/${path}`, import.meta.url), "utf8"));
const catalog = read("catalog.json"), byId = new Map(catalog.components.map((c) => [c.id, c]));
const styles = read("styles/manifest.json").styles.map((id) => read(`styles/${id}.json`));
const settingsOf = (id) => ({ ...(byId.get(id).extends ? settingsOf(byId.get(id).extends) : {}), ...byId.get(id).style });
/** Looks a setting up as check does. `changes` is `{ component: { key: value } }`. */
const lookup = (style, changes = {}) => (id, key) => {
  for (let c = byId.get(id); c; c = byId.get(c.extends)) for (const from of [changes, style.components]) if (from[c.id]?.[key] !== undefined) return from[c.id][key];
  return settingsOf(id)[key].default;
};
const styleOf = (id) => structuredClone(styles.find((s) => s.id === id));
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
  assert.deepEqual(refused.wise.green.light, { topBar: ["ios"] });
  assert.deepEqual(refused.wise.green.dark, {
    tabBar: all, fab: ["ios", "web"], topBar: ["ios"], miniPlayer: all, snackbar: all, floatingDock: ["ios"], toolbar: ["ios", "web"], bottomSheet: all, menu: all, contextMenu: all, popover: all,
  });
});

test("red words are held, red fills are not, and a theme without a red for words uses its danger", () => {
  const style = styleOf("opencode"), dark = style.themes.find((t) => t.id === "phosphor").dark;
  assert.deepEqual(faintWords(style, lookup(style)), []);
  delete dark.dangerText;
  assert.ok(faintWords(style, lookup(style)).includes("theme phosphor dark dangerText on surfaceRaised is 3.40:1, under 4.5:1"));
});

test("the strengths are the lowest that pass", () => {
  const shipped = styles.flatMap((style) => Object.keys(GLASS).filter((id) => Object.entries(settingsOf(id)).some(([key, s]) => s.type === "material" && lookup(style)(id, key) === "glass")).map((id) => [style, id]));
  assert.ok(shipped.length >= 5);
  const worst = (pairs, strength) => Math.min(...pairs.flatMap(([style, id]) => style.themes.flatMap((t) => [t.light, t.dark].map((colors) => contrastOnGlass(colors, GLASS[id].fill((key) => lookup(style)(id, key)), strength, GLASS[id].plain ? 0 : 0.12)))));
  assert.ok(worst(shipped, STRENGTH.ios.glyphs) >= 3 && worst(shipped, STRENGTH.ios.glyphs - 0.05) < 3);
  const panels = styles.filter((s) => s.id === "opencode").map((s) => [s, "popover"]);
  assert.ok(worst(panels, STRENGTH.ios.words) >= 4.5 && worst(panels, STRENGTH.ios.words - 0.04) < 4.5);
});

test("glass that cannot be read is named: component, role, state, mode and platform", () => {
  const messages = unreadableGlass(styleOf("wise"), "menu", lookup(styleOf("wise"))).map((f) => f.message);
  assert.ok(messages.includes("theme green dark menu cannot be glass on android: words in text on what is selected (surfaceRaised at 92%) can be 3.78:1, under 4.5:1"), messages.join("\n"));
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
  assert.match(found("block")[0], /selected label, onPrimary on primary/);
});
