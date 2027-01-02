#!/usr/bin/env node
// Writes shared/design-system/icons.json: every library glyph as stroke path data on a 24 unit grid, from Lucide.
// Android, iOS and the web draw from that one file, so a glyph looks the same everywhere and a style can set the
// stroke weight. Run after changing GLYPHS: node scripts/design-system/icons.mjs
// A glyph that is there already keeps its paths, so that a new version of Lucide redraws none of them in any style. A new one that
// the app has too (icons/manifest.yaml) is taken from the app's own file, which may be of an older Lucide: the app is the reference.
// To draw one anew, delete its entry from icons.json first.
import { readFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join } from "node:path";
import { parseSvg } from "../lib/android-generator.mjs";
import { REPO_ROOT, loadManifest } from "../lib/utils.mjs";

// Library glyph id: Lucide icon name. `mirror` flips the glyph in right-to-left layouts.
const GLYPHS = {
  chevronRight: "chevron-right", chevronLeft: "chevron-left", chevronDown: "chevron-down", chevronUp: "chevron-up",
  arrowLeft: "arrow-left", arrowRight: "arrow-right", check: "check", close: "x", plus: "plus", minus: "minus",
  search: "search", settings: "settings", user: "user", home: "house", star: "star", heart: "heart", bell: "bell",
  trash: "trash-2", edit: "pencil", more: "ellipsis", moreVertical: "ellipsis-vertical", info: "info",
  warning: "triangle-alert", error: "circle-alert", success: "circle-check", failed: "circle-x", menu: "menu",
  calendar: "calendar", clock: "clock", copy: "copy", eye: "eye", eyeOff: "eye-off", lock: "lock", mail: "mail",
  image: "image", download: "download", share: "share", sliders: "sliders-horizontal", filter: "list-filter",
  grip: "grip-vertical", externalLink: "external-link", folder: "folder", file: "file-text", bookmark: "bookmark",
  send: "send", refresh: "refresh-cw", grid: "layout-grid", list: "list", sun: "sun", moon: "moon",
  palette: "palette", card: "credit-card", pin: "map-pin", phone: "phone", camera: "camera", mic: "mic",
  play: "play", pause: "pause", bolt: "zap", shield: "shield-check", chart: "chart-column", inbox: "inbox",
  logOut: "log-out", globe: "globe", target: "target", paperclip: "paperclip", stop: "square",
  library: "library", devices: "monitor-speaker", plusCircle: "circle-plus", verified: "badge-check", music: "music",
  pullRequest: "git-pull-request", pullRequestDraft: "git-pull-request-draft", compose: "square-pen", focus: "focus",
  chevronsUpDown: "chevrons-up-down", note: "sticky-note", priority: "chart-no-axes-column-increasing", circle: "circle", circleDashed: "circle-dashed",
  gift: "gift", users: "users", transfer: "arrow-left-right", bank: "landmark", zoomIn: "zoom-in", zoomOut: "zoom-out", map: "map", sidebar: "panel-left",
  arrowUp: "arrow-up", arrowDown: "arrow-down", blockUp: "arrow-big-up", blockDown: "arrow-big-down", triangleUp: "triangle", triangleDown: "triangle",
  comment: "message-circle", reply: "reply", shareArrow: "forward", returnArrow: "undo-2", thumbsUp: "thumbs-up", thumbsDown: "thumbs-down",
  award: "award", sparkles: "sparkles", translate: "languages", help: "circle-question-mark", history: "history", mailOpen: "mail-open",
  shuffle: "shuffle", loop: "repeat", previousTrack: "skip-back", nextTrack: "skip-forward", queue: "list-music", downloadCircle: "circle-arrow-down",
  bag: "shopping-bag", tag: "tag", ticket: "ticket", receipt: "receipt", percent: "badge-percent", parcel: "package", ruler: "ruler", shirt: "shirt",
  banknote: "banknote", coins: "coins", lockOpen: "lock-open", calendarClock: "calendar-clock", plane: "plane", bus: "bus", bike: "bike", glass: "wine",
  mobile: "smartphone", cursor: "mouse-pointer-2", swap: "arrow-up-down", seal: "badge-check",
  arrowUpRight: "arrow-up-right", cornerDownRight: "corner-down-right", redoArrow: "redo-2", restart: "rotate-ccw", expand: "maximize-2", collapse: "minimize-2",
  foldVertical: "fold-vertical", link: "link", at: "at-sign", code: "code", slash: "square-slash", terminal: "square-terminal", keyboard: "keyboard", textSelect: "text-select",
  paste: "clipboard-paste", folderPlus: "folder-plus", folderCheck: "folder-check", archive: "archive", unarchive: "archive-restore", branch: "git-branch", fork: "git-fork",
  message: "message-square", review: "message-square-heart", brain: "brain", component: "component", cloud: "cloud", plug: "plug", wrench: "wrench", qrCode: "qr-code",
  stopCircle: "circle-stop", circleDot: "circle-dot", circleOutline: "circle",
};
const MIRRORED = new Set(["chevronRight", "chevronLeft", "arrowLeft", "arrowRight", "externalLink", "send", "logOut", "list", "sidebar", "reply", "shareArrow", "returnArrow", "queue", "arrowUpRight", "cornerDownRight", "redoArrow", "textSelect", "message", "review"]);

// Glyphs that still read when filled: an Icon with `fill: solid` fills these and leaves every other glyph an outline.
// `filled` lists the paths to fill, by index. The others are only stroked: a lock's shackle, a microphone's stand.
const SOLID = new Set(["play", "pause", "home", "star", "heart", "bell", "user", "bookmark", "folder", "bolt", "pin", "send", "lock", "shield", "mic", "moon", "stop", "users", "blockUp", "blockDown", "triangleUp", "triangleDown", "comment", "thumbsUp", "thumbsDown", "previousTrack", "nextTrack", "cursor", "seal"]);
const FILLED = { lock: [0], mic: [2], shield: [0], send: [0], users: [0, 3] };

// Glyphs drawn here instead, because the outline's line is too thin for them: a ring 3 units wide, and bars 4.4 wide.
// Each is several lines side by side that touch at every stroke width a style may set from 1.5 up.
const ring = (r) => `M ${+(12 - r).toFixed(1)} 12 a ${r} ${r} 0 1 0 ${2 * r} 0 a ${r} ${r} 0 1 0 ${-2 * r} 0`;
const bar = (x, height) => `M${x} 19.6v-${height}h2.4v${height}ZM${+(x + 1.2).toFixed(1)} 19.6v-${height}`;
// The triangle turned over, and a badge whose check is an outline, so that the solid badge has a hole in the shape of a check.
const SEAL = "M3.85 8.62a4 4 0 0 1 4.78-4.77 4 4 0 0 1 6.74 0 4 4 0 0 1 4.78 4.78 4 4 0 0 1 0 6.74 4 4 0 0 1-4.77 4.78 4 4 0 0 1-6.75 0 4 4 0 0 1-4.78-4.77 4 4 0 0 1 0-6.76Z";
const OWN = {
  circle: [ring(9.6), ring(8.6)], priority: [bar(3.6, 7.4), bar(10.8, 11.3), bar(18, 15.2)],
  triangleDown: ["M13.73 20a2 2 0 0 1-3.46 0l-8-14A2 2 0 0 1 4 3h16a2 2 0 0 1 1.73 3Z"],
  seal: [SEAL, "M9.24 10.76 10.5 12.03 14.76 7.76 17.24 10.24 10.5 16.97 6.76 13.24Z"],
};

const require = createRequire(import.meta.url);
const lucide = dirname(require.resolve("lucide-static/package.json"));
const out = join(REPO_ROOT, "shared", "design-system", "icons.json");
const drawn = new Map(JSON.parse(readFileSync(out, "utf8")).glyphs.map((g) => [g.id, g]));
const manifest = loadManifest(), appIcons = new Map((manifest.icons ?? manifest).map((icon) => [icon.lucide, icon.name]));
const fileOf = (name) => (appIcons.has(name) ? join(REPO_ROOT, "ios/OpenCode Mobile/OpenCode Mobile/LucideIcons.xcassets", `lucide_${appIcons.get(name)}.imageset`, "icon.svg") : join(lucide, "icons", `${name}.svg`));
const glyphs = Object.entries(GLYPHS).map(([id, name]) => {
  const paths = OWN[id] ?? (drawn.get(id)?.lucide === name ? drawn.get(id).paths : undefined) ?? parseSvg(readFileSync(fileOf(name), "utf8")).paths;
  return { id, lucide: name, mirror: MIRRORED.has(id), solid: SOLID.has(id), ...(SOLID.has(id) ? { filled: FILLED[id] ?? paths.map((_, i) => i) } : {}), paths };
});
writeFileSync(out, `${JSON.stringify({ viewBox: 24, source: "Lucide (ISC)", glyphs }, null, 1)}\n`);
console.log(`wrote ${glyphs.length} glyphs to ${out}`);
