// The sample screens' groups. Run: npm run gallery:test
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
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
  assert.match(changed("refBoltHome", { webOnly: undefined })[0], /webOnly nothing, and screens.md says true/);
  assert.match(changed("refHex", { theme: "night" })[0], /does not have/);
  assert.deepEqual(screenErrors(screens.filter((s) => s.id !== "stats"), words, styles), ["screens.md: stats is not in screens.json"]);
});

test("groups stand in order, Generic first, and one without a screen is not there", () => {
  const groups = groupsOf(screens, styles);
  assert.deepEqual(groups.map((g) => `${g.name} ${g.screens.length}`), ["Generic 13", "Hex 1", "Linear 5", "Spotify 3", "Wise 5", "Reddit 3", "Bolt 3", "Trade Republic 3", "Zalando 4"]);
  assert.equal(groups.reduce((sum, g) => sum + g.screens.length, 0), screens.length);
  assert.deepEqual(groups.filter((g) => g.screens.some((s) => s.webOnly)).map((g) => g.id), ["reddit", "bolt", "traderepublic", "zalando"]);
});

test("no sample screen puts words in the faintest tone", () => assert.doesNotMatch(words, /\bText \w+ subtle\b/));
