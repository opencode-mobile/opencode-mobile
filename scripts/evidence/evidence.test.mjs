// Tests for the parts of scripts/evidence.sh that need no build or device.
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { decodePng, encodePng } from "./png.mjs";
import { checkScreen, combine, isBlank } from "./report.mjs";
import { loadScreens, planFor, selectScreens } from "./screens.mjs";

const image = (width, height, color) => ({
  width,
  height,
  data: Buffer.from(Array.from({ length: width * height }, (_, index) => color(index % width, Math.floor(index / width))).flat()),
});
const flat = image(40, 100, () => [250, 250, 250]);
const busy = image(40, 100, (x, y) => [x * 6, y * 2, 40]);

test("every committed screen has a plan on both platforms and ends by waiting for its ready text", () => {
  const screens = loadScreens();
  for (const platform of ["ios", "android"]) {
    for (const screen of planFor(platform, screens, ["all"], "http://127.0.0.1:1").screens) {
      assert.equal(screen.steps.at(-1).action, "wait");
      assert.ok(screens[screen.name].about);
    }
  }
});

test("a step can name a different text per platform", () => {
  const screens = { a: { about: "A", steps: [{ tap: { ios: "Edit", android: "Change" } }], ready: "Done" } };
  assert.equal(planFor("ios", screens, ["a"], "").screens[0].steps[0].target, "Edit");
  assert.equal(planFor("android", screens, ["a"], "").screens[0].steps[0].target, "Change");
  screens.a.steps = [{ tap: { ios: "Edit" } }];
  assert.throws(() => planFor("android", screens, ["a"], ""), /a step 1: no text for android/);
  screens.a.steps = [{ press: "Edit" }];
  assert.throws(() => planFor("ios", screens, ["a"], ""), /one of tap, scroll, scrollUp, wait/);
});

test("an unknown screen fails with the available ones, before any build", () => {
  assert.throws(() => selectScreens(loadScreens(), ["nope"]), /unknown screen: nope[^]*settings/);
  const run = spawnSync(join(import.meta.dirname, "..", "evidence.sh"), ["nope", "ios"], { encoding: "utf8", timeout: 20_000 });
  assert.equal(run.status, 2);
  assert.match(run.stderr, /unknown screen: nope[^]*settings/);
});

test("PNGs survive a round trip", () => {
  assert.deepEqual(decodePng(encodePng(busy)), busy);
  assert.throws(() => decodePng(Buffer.from("not an image")), /not a PNG/);
});

test("only an image without content counts as blank", () => {
  assert.equal(isBlank(flat), true);
  assert.equal(isBlank(busy), false);
  // A status bar alone is still a blank screen.
  assert.equal(isBlank(image(40, 100, (x, y) => (y < 5 ? [x, 0, 0] : [250, 250, 250]))), true);
});

test("images are combined side by side", () => {
  const sheet = combine([busy, flat]);
  assert.equal(sheet.width, 40 * 2 + 24 * 3);
  assert.equal(sheet.height, 100 + 24 * 2);
  assert.deepEqual([...sheet.data.subarray((24 * sheet.width + 24 + 40 + 24) * 3).subarray(0, 3)], [250, 250, 250]);
});

test("a missing, blank, unswitched or failed capture is a problem", () => {
  const out = mkdtempSync(join(tmpdir(), "evidence-test-"));
  let dark = flat;
  const check = () => checkScreen(out, "home", ["ios"], (file) => (file.includes("dark") ? dark : flat)).problems.join("\n");
  assert.match(check(), /missing .*ios-home-light\.png\nmissing .*ios-home-dark\.png/);
  writeFileSync(join(out, "ios-home-light.png"), "same");
  writeFileSync(join(out, "ios-home-dark.png"), "same");
  writeFileSync(join(out, "ios-home.error.txt"), "tap \"Settings\" timed out");
  assert.match(check(), /tap "Settings" timed out/);
  assert.match(check(), /blank .*ios-home-light\.png/);
  assert.match(check(), /the dark image is not darker/);
  dark = busy;
  assert.doesNotMatch(check(), /not darker/);
});
