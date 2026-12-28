// Bundles shared/design-system into one classic script, so the library also works from a static copy or file://.
// serve.mjs answers assets/design-system.js with this on every request; build.mjs writes it to disk.
import { readFileSync } from "node:fs";
import { join } from "node:path";

export const SPEC_PATH = "assets/design-system.js";

export function specScript(root) {
  const read = (path) => JSON.parse(readFileSync(join(root, "shared/design-system", path), "utf8"));
  const manifest = read("styles/manifest.json");
  const styles = manifest.styles.flatMap((id) => {
    // A style being edited must not take the others down. tool.mjs check is what fails on a broken one.
    try { return [read(`styles/${id}.json`)]; } catch (error) { console.warn(`style ${id} skipped: ${error.message}`); return []; }
  });
  return `window.DS_SPEC=${JSON.stringify({ catalog: read("catalog.json"), glass: read("glass.json"), icons: read("icons.json"), screens: read("screens.json").screens, samples: read("samples/markdown.json"), manifest, styles })};\n`;
}
