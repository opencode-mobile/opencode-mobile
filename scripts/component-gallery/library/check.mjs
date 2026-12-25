// Renders every built component in every variant, state and style, and fails on an error, an unknown catalogue
// id or a raw value in component CSS. Run by npm run gallery:check.
import { readFileSync, readdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const read = (file) => readFileSync(join(here, file), "utf8");

export function checkLibrary() {
  const errors = [], sandbox = { console };
  sandbox.window = sandbox;
  vm.createContext(sandbox);
  const index = read("index.html"), group = readdirSync(join(here, "components")).filter((f) => f.endsWith(".js")).map((f) => `components/${f}`);
  vm.runInContext(specScript(join(here, "../../..")), sandbox);
  for (const file of ["core/runtime.js", ...group, "screens.js"]) {
    if (!index.includes(`src="${file}"`)) errors.push(`${file} is not in library/index.html`);
    vm.runInContext(read(file), sandbox, { filename: file });
  }
  for (const file of [...group.map((f) => f.replace(".js", ".css")), "core/base.css", "screens.css"]) {
    read(file).replace(/\/\*[\s\S]*?\*\//g, (c) => c.replace(/[^\n]/g, "")).split("\n").forEach((line, i) => {
      const raw = line.match(/#[0-9a-fA-F]{3,8}\b(?!\s*[,{.[:])|\b(rgba?|hsla?|oklch)\(|(?<![\w-])(?!0px)[\d.]+(px|r?em|m?s)\b/);
      if (raw) errors.push(`library/${file}:${i + 1} has a raw value: ${raw[0]}`);
    });
  }
  const { catalog, styles, components, screens, createContext } = sandbox.DSLibrary;
  const attempt = (name, run) => { try { const html = run(); if (/\bundefined\b|\[object Object\]/.test(html)) errors.push(`${name}: undefined or object in the HTML`); } catch (e) { errors.push(`${name}: ${e.message}`); } };
  for (const style of styles) for (const theme of style.themes) for (const mode of ["light", "dark"]) {
    const ctx = createContext({ style: style.id, theme: theme.id, mode }), at = `${style.id}/${theme.id}/${mode}`;
    for (const [id, def] of components) {
      const c = catalog.components.find((x) => x.id === id);
      const variants = Object.entries(c.variants).reduce((all, [k, values]) => all.flatMap((p) => values.map((v) => ({ ...p, [k]: v }))), [{}]);
      for (const p of variants) for (const state of c.states.length ? c.states : [undefined]) attempt(`${id} ${JSON.stringify({ ...p, state })} in ${at}`, () => ctx.render(id, state ? { ...p, state } : p));
      for (const props of [...(def.compare ?? []), ...(def.extra ?? []).flatMap((r) => r.items.map((i) => i.props))]) attempt(`${id} ${JSON.stringify(props)} in ${at}`, () => ctx.render(id, props));
    }
    for (const [id, screen] of screens) for (const view of screen.views ?? [undefined]) attempt(`screen ${id} ${view ?? ""} in ${at}`, () => screen.render(ctx, view));
  }
  return { errors: [...new Set(errors)], summary: `Library OK: ${components.size} of ${catalog.components.length} components, ${styles.length} styles.` };
}
