// The files that define the library, in the order the page loads them. library/index.html is the one list: a file added there is
// drawn, checked and tested.
import { readFileSync, readdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const index = readFileSync(join(here, "index.html"), "utf8");
const listed = (pattern) => [...index.matchAll(pattern)].map((m) => m[1]);

export const scripts = listed(/<script src="((?:core|components|screens)\/[^"]+)"/g);
export const sheets = listed(/<link rel="stylesheet" href="((?:core|components|screens)\/[^"]+)"/g);
/** Files of these folders that the page does not load. */
export const unlisted = ["core", "components", "screens"].flatMap((folder) => readdirSync(join(here, folder)).map((f) => `${folder}/${f}`))
  .filter((f) => /\.(js|css)$/.test(f) && !scripts.includes(f) && !sheets.includes(f));
