#!/usr/bin/env node
// Writes shared/design-system/icons.json: every library glyph as stroke path data on a 24 unit grid, from Lucide.
// Android, iOS and the web draw from that one file, so a glyph looks the same everywhere and a style can set the
// stroke weight. Run after changing GLYPHS: node scripts/design-system/icons.mjs
import { readFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join } from "node:path";
import { parseSvg } from "../lib/android-generator.mjs";
import { REPO_ROOT } from "../lib/utils.mjs";

// Library glyph id: Lucide icon name. `mirror` flips the glyph in right-to-left layouts.
const GLYPHS = {
  chevronRight: "chevron-right", chevronLeft: "chevron-left", chevronDown: "chevron-down", chevronUp: "chevron-up",
  arrowLeft: "arrow-left", arrowRight: "arrow-right", check: "check", close: "x", plus: "plus", minus: "minus",
  search: "search", settings: "settings", user: "user", home: "house", star: "star", heart: "heart", bell: "bell",
  trash: "trash-2", edit: "pencil", more: "ellipsis", moreVertical: "ellipsis-vertical", info: "info",
  warning: "triangle-alert", error: "circle-alert", success: "circle-check", failed: "circle-x", menu: "menu",
  calendar: "calendar", clock: "clock", copy: "copy", eye: "eye", eyeOff: "eye-off", lock: "lock", mail: "mail",
  image: "image", download: "download", share: "share", sliders: "sliders-horizontal", filter: "filter",
  grip: "grip-vertical", externalLink: "external-link", folder: "folder", file: "file-text", bookmark: "bookmark",
  send: "send", refresh: "refresh-cw", grid: "layout-grid", list: "list", sun: "sun", moon: "moon",
  palette: "palette", card: "credit-card", pin: "map-pin", phone: "phone", camera: "camera", mic: "mic",
  play: "play", pause: "pause", bolt: "zap", shield: "shield-check", chart: "chart-column", inbox: "inbox",
  logOut: "log-out", globe: "globe", target: "target", paperclip: "paperclip", stop: "square",
  library: "library", devices: "monitor-speaker", plusCircle: "circle-plus", verified: "badge-check", music: "music",
  pullRequest: "git-pull-request", pullRequestDraft: "git-pull-request-draft", compose: "square-pen", focus: "focus",
  chevronsUpDown: "chevrons-up-down", note: "sticky-note", priority: "chart-no-axes-column-increasing", circle: "circle", circleDashed: "circle-dashed",
  gift: "gift", users: "users", transfer: "arrow-left-right", bank: "landmark", zoomIn: "zoom-in", zoomOut: "zoom-out", map: "map", sidebar: "panel-left",
};
const MIRRORED = new Set(["chevronRight", "chevronLeft", "arrowLeft", "arrowRight", "externalLink", "send", "logOut", "list", "sidebar"]);

// Glyphs that still read when filled: an Icon with `fill: solid` fills these and leaves every other glyph an outline.
// `filled` lists the paths to fill, by index. The others are only stroked: a lock's shackle, a microphone's stand.
const SOLID = new Set(["play", "pause", "home", "star", "heart", "bell", "user", "bookmark", "folder", "bolt", "pin", "send", "lock", "shield", "mic", "moon", "stop", "users"]);
const FILLED = { lock: [0], mic: [2], shield: [0], send: [0], users: [0, 3] };

const require = createRequire(import.meta.url);
const lucide = dirname(require.resolve("lucide-static/package.json"));
const glyphs = Object.entries(GLYPHS).map(([id, name]) => {
  const { paths } = parseSvg(readFileSync(join(lucide, "icons", `${name}.svg`), "utf8"));
  return { id, lucide: name, mirror: MIRRORED.has(id), solid: SOLID.has(id), ...(SOLID.has(id) ? { filled: FILLED[id] ?? paths.map((_, i) => i) } : {}), paths };
});
const out = join(REPO_ROOT, "shared", "design-system", "icons.json");
writeFileSync(out, `${JSON.stringify({ viewBox: 24, source: "Lucide (ISC)", glyphs }, null, 1)}\n`);
console.log(`wrote ${glyphs.length} glyphs to ${out}`);
