// Checks the captured images and writes one combined image per screen plus comment.md.
// Exits 1 when an image is missing, blank, or the same in light and dark.
//
// Usage: node scripts/evidence/report.mjs <output folder> <ios,android> <screen|all>...
import { execFileSync } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, relative } from "node:path";
import { decodePng, encodePng } from "./png.mjs";
import { loadScreens, selectScreens } from "./screens.mjs";

const APPEARANCES = ["light", "dark"];
const PLATFORM_NAMES = { ios: "iOS", android: "Android" };
const TILE_HEIGHT = 1000;
const GAP = 24;
const GAP_COLOR = 0x80;

/** True when almost every pixel between the status bar and the home indicator has one color. */
export function isBlank({ width, height, data }) {
  const counts = new Map();
  const first = Math.round(height * 0.08) * width;
  const last = Math.round(height * 0.95) * width;
  let most = 0;
  for (let pixel = first; pixel < last; pixel += 1) {
    const color = data.readUIntBE(pixel * 3, 3);
    const count = (counts.get(color) ?? 0) + 1;
    counts.set(color, count);
    if (count > most) most = count;
  }
  return most / (last - first) > 0.995;
}

/** Mean of all channels, 0 to 255. */
export function brightness({ data }) {
  let sum = 0;
  for (const value of data) sum += value;
  return sum / data.length;
}

/** The images side by side on gray. */
export function combine(tiles) {
  const width = tiles.reduce((sum, tile) => sum + tile.width + GAP, GAP);
  const height = Math.max(...tiles.map((tile) => tile.height)) + GAP * 2;
  const data = Buffer.alloc(width * height * 3, GAP_COLOR);
  let left = GAP;
  for (const tile of tiles) {
    for (let y = 0; y < tile.height; y += 1) {
      tile.data.copy(data, ((y + GAP) * width + left) * 3, y * tile.width * 3, (y + 1) * tile.width * 3);
    }
    left += tile.width + GAP;
  }
  return { width, height, data };
}

function readTile(file, scratch) {
  const small = join(scratch, "tile.png");
  execFileSync("sips", ["--resampleHeight", String(TILE_HEIGHT), file, "--out", small], { stdio: "ignore" });
  return decodePng(readFileSync(small));
}

/** Checks one screen's images; returns the readable ones as tiles and what is wrong with the rest. */
export function checkScreen(out, name, platforms, read) {
  const tiles = [];
  const problems = [];
  for (const platform of platforms) {
    const files = APPEARANCES.map((appearance) => join(out, `${platform}-${name}-${appearance}.png`));
    const shown = [];
    const errorFile = join(out, `${platform}-${name}.error.txt`);
    if (existsSync(errorFile)) problems.push(`${platform} ${name}: ${readFileSync(errorFile, "utf8")}`);
    for (const file of files) {
      if (!existsSync(file)) {
        problems.push(`missing ${file}`);
        continue;
      }
      const tile = read(file);
      if (isBlank(tile)) problems.push(`blank ${file}`);
      tiles.push(tile);
      shown.push(tile);
    }
    // Not a byte comparison: a moving part makes two light images differ.
    if (shown.length === 2 && brightness(shown[0]) - brightness(shown[1]) < 20) {
      problems.push(`${platform} ${name}: the dark image is not darker than the light one`);
    }
  }
  return { tiles, problems };
}

function report(out, platforms, names) {
  const screens = loadScreens();
  const scratch = mkdtempSync(join(tmpdir(), "evidence-"));
  const problems = [];
  const columns = platforms.map((platform) => `${PLATFORM_NAMES[platform]} light, ${PLATFORM_NAMES[platform]} dark`).join(", ");
  const comment = [`Left to right: ${columns}. Sample data from the store screenshot fixture server, v2 protocol.`];
  const attach = [];
  try {
    for (const name of selectScreens(screens, names)) {
      const checked = checkScreen(out, name, platforms, (file) => readTile(file, scratch));
      problems.push(...checked.problems);
      if (checked.problems.length > 0) continue;
      writeFileSync(join(out, `${name}.png`), encodePng(combine(checked.tiles)));
      comment.push(`**${screens[name].about}**`, `![${screens[name].about}](./${name}.png)`);
      attach.push(`--attach ./${name}.png`);
      console.log(relative(process.cwd(), join(out, `${name}.png`)));
    }
  } finally {
    rmSync(scratch, { recursive: true, force: true });
  }
  if (attach.length > 0) {
    writeFileSync(join(out, "comment.md"), `${comment.join("\n\n")}\n`);
    console.log(`Look at every image, then attach from ${relative(process.cwd(), out)}:`);
    console.log(`  gh pr comment <pr> --body-file comment.md ${attach.join(" ")}`);
  }
  return problems;
}

if (process.argv[1] === import.meta.filename) {
  const [out, platforms, ...names] = process.argv.slice(2);
  const problems = report(out, platforms.split(","), names);
  for (const problem of problems) console.error(`evidence: ${problem}`);
  if (problems.length > 0) process.exit(1);
}
