// The sample screens' groups. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { test } from "node:test";
import { groupsOf, screenErrors } from "./screens.mjs";

const text = (path) => readFileSync(new URL(`../../shared/design-system/${path}`, import.meta.url), "utf8");
const { screens } = JSON.parse(text("screens.json")), words = text("screens.md");
const styles = JSON.parse(text("styles/manifest.json")).styles.map((id) => JSON.parse(text(`styles/${id}.json`)));

test("the screens as data say what screens.md says", () => assert.deepEqual(screenErrors(screens, words, styles), []));

test("a screen that is wrong or missing is named", () => {
  const changed = (id, change) => screenErrors(screens.map((s) => (s.id === id ? { ...s, ...change } : s)), words, styles);
  assert.deepEqual(changed("refWise", { group: "linear" }), ["screens.json: refWise has the group linear, and screens.md says wise"]);
  assert.match(changed("home", { group: "trail" })[0], /neither generic nor a style/);
  assert.match(changed("refZalandoItem", { webOnly: undefined })[0], /webOnly nothing, and screens.md says true/);
  assert.match(changed("refHex", { theme: "night" })[0], /does not have/);
  assert.deepEqual(screenErrors(screens.filter((s) => s.id !== "stats"), words, styles), ["screens.md: stats is not in screens.json"]);
});

test("groups stand in order, Generic first, and one without a screen is not there", () => {
  const made = groupsOf([["a", "wise"], ["b", "generic"], ["c", "hex"], ["d", "wise"]].map(([id, group]) => ({ id, group })), styles);
  assert.deepEqual(made.map((g) => [g.name, ...g.screens.map((s) => s.id)].join(" ")), ["Generic b", "Hex c", "Wise a d"]);
  const groups = groupsOf(screens, styles);
  assert.equal(groups.reduce((sum, g) => sum + g.screens.length, 0), screens.length);
});

test("no sample screen puts words in the faintest tone", () => assert.doesNotMatch(words, /\bText \w+ subtle\b/));

test("both apps draw every screen that is not marked webOnly", () => {
  const root = new URL("../../", import.meta.url), files = (dir, end) => readdirSync(new URL(dir, root), { recursive: true }).filter((f) => f.endsWith(end)).map((f) => readFileSync(new URL(`${dir}/${f}`.replaceAll(" ", "%20"), root), "utf8")).join("\n");
  const found = (text, pattern) => [...text.matchAll(pattern)].map((m) => m[1]);
  const android = new Set(found(files("android/design-system-playground/src/main/java", ".kt"), /\bSampleScreen\(\s*(?:id = )?"(\w+)"/g));
  const listed = files("ios/DesignSystemKit/Sources/PlaygroundCore", "SampleScreens.swift").match(/enum SampleScreen\b[^{]*\{([\s\S]*?)\n\s*public var/)[1];
  const ios = new Set([...found(files("ios/OpenCode Mobile/Design System Playground/Screens", ".swift"), /\bDrawnScreen\(\s*"(\w+)"/g), ...found(listed, /[ ,](\w+)(?=,|\n|$)/g)]);
  const drawn = screens.filter((s) => !s.webOnly).map((s) => s.id);
  assert.deepEqual({ android: drawn.filter((id) => !android.has(id)), ios: drawn.filter((id) => !ios.has(id)) }, { android: [], ios: [] });
});
