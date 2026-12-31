// Renders every built component in every variant, state and style, and fails on an error, an unknown catalogue
// id or a raw value in component CSS. Run by npm run gallery:check.
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { PENDING } from "./pending.mjs";
import { scripts, sheets as listedSheets, unlisted } from "./sources.mjs";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const read = (file) => readFileSync(join(here, file), "utf8");

export function checkLibrary() {
  const errors = [], sandbox = { console };
  sandbox.window = sandbox;
  vm.createContext(sandbox);
  for (const file of unlisted) errors.push(`${file} is not in library/index.html`);
  vm.runInContext(specScript(join(here, "../../..")), sandbox);
  for (const file of scripts) {
    const before = new Map(sandbox.DSLibrary?.screens);
    vm.runInContext(read(file), sandbox, { filename: file });
    if (file.startsWith("screens/")) errors.push(...misplaced(file, before));
  }
  let sheets = "";
  const styledBy = new Map();
  for (const file of listedSheets) {
    const sheet = read(file).replace(/\/\*[\s\S]*?\*\//g, (c) => c.replace(/[^\n]/g, ""));
    sheets += sheet;
    if (file.startsWith("screens/")) for (const [name] of sheet.matchAll(/(?<=\.)(?:screen|live)(?:-[\w-]+)?/g)) {
      if ((styledBy.get(name) ?? file) !== file) errors.push(`.${name} is styled in ${styledBy.get(name)} and in ${file}`);
      styledBy.set(name, file);
    }
    sheet.split("\n").forEach((line, i) => {
      const raw = line.match(/#[0-9a-fA-F]{3,8}\b(?!\s*[,{.[:])|\b(rgba?|hsla?|oklch)\(|(?<![\w-])(?!0px)[\d.]+(px|r?em|m?s)\b/);
      if (raw) errors.push(`library/${file}:${i + 1} has a raw value: ${raw[0]}`);
    });
  }
  const { catalog, styles, components, screens, createContext, looksOf, settingRows, defineRenderer } = sandbox.DSLibrary;
  const attempt = (name, run) => { try { const html = run(); if (/\bundefined\b|\[object Object\]/.test(html)) errors.push(`${name}: undefined or object in the HTML`); } catch (e) { errors.push(`${name}: ${e.message}`); } };
  for (const style of styles) for (const theme of style.themes) for (const mode of ["light", "dark"]) {
    const ctx = createContext({ style: style.id, theme: theme.id, mode }), at = `${style.id}/${theme.id}/${mode}`;
    for (const [id, def] of components) {
      const c = catalog.components.find((x) => x.id === id);
      const variants = Object.entries(c.variants).reduce((all, [k, values]) => all.flatMap((p) => values.map((v) => ({ ...p, [k]: v }))), [{}]);
      for (const p of variants) for (const state of c.states.length ? c.states : [undefined]) attempt(`${id} ${JSON.stringify({ ...p, state })} in ${at}`, () => ctx.render(id, state ? { ...p, state } : p));
      for (const props of [...(def.compare ?? []), ...(def.extra ?? []).flatMap((r) => r.items.filter((i) => !i.settings).map((i) => i.make?.(ctx) ?? i.props))]) attempt(`${id} ${JSON.stringify(props)} in ${at}`, () => ctx.render(id, props));
      for (const { props, settings } of [...(def.extra ?? []), ...settingRows(id)].flatMap((r) => r.items).filter((i) => i.settings)) attempt(`${id} ${JSON.stringify({ ...props, settings })} in ${at}`, () => ctx.withSettings(id, settings).render(id, props));
    }
    for (const id of components.keys()) for (const [look] of looksOf(ctx.style, id)) for (const props of components.get(id).compare ?? [{}]) attempt(`${id} look ${look} in ${at}`, () => ctx.render(id, { ...props, look }));
    for (const [id, screen] of screens) for (const view of screen.views ?? [undefined]) attempt(`screen ${id} ${view ?? ""} in ${at}`, () => screen.render(ctx, view));
  }
  errors.push(...unreadSettings(), ...customDrawing());
  return { errors: [...new Set(errors)], summary: `Library OK: ${components.size} of ${catalog.components.length} components, ${styles.length} styles.` };

  /** Screens a file adds that belong in the file of another group. */
  function misplaced(file, before) {
    const { screens } = sandbox.DSLibrary, groups = new Map(sandbox.DS_SPEC.screens.map((s) => [s.id, s.group]));
    return [...screens.keys()].filter((id) => !before.has(id) && file !== `screens/${groups.get(id)}.js`).map((id) => `${id} is in ${file}, but its group in screens.json is ${groups.get(id)}`);
  }
  /** Every value of every setting changes the drawing: its HTML, or a CSS rule or variable made for it. */
  function unreadSettings() {
    const found = [], alike = new Set(), selectors = [...sheets.matchAll(/([^{}]+)\{/g)].map((m) => m[1]);
    for (const [id, def] of components) {
      const c = catalog.components.find((x) => x.id === id);
      const looks = [{}, ...Object.entries(c.variants).flatMap(([k, values]) => values.map((v) => ({ [k]: v }))), ...c.states.map((state) => ({ state })), ...(def.compare ?? [])];
      for (const [key, spec] of Object.entries(c.style)) {
        const attribute = `data-set-${key.replace(/[A-Z]/g, (x) => "-" + x.toLowerCase())}`;
        // Left out of the comparison: the attribute that only names the setting, and ids counted up per render.
        // A setting that only works with another one is drawn with it, as on its specimens.
        const shown = (def.settings ?? []).find((s) => s.key === key), others = shown?.with;
        const draw = (value) => { const ctx = createContext({ overrides: { [id]: { ...others, [key]: value } } }); return looks.map((p) => ctx.render(id, p)).join("").replace(new RegExp(` ${attribute}="\\w+"`, "g"), "").replace(/ds-\w+-\d+/g, ""); };
        const usual = draw(spec.default), classes = new Set(usual.match(/\bds-[\w-]+/g)), byVariable = (sheets + usual).includes(`var(--ds-${id}-${key})`);
        const ruled = (value) => selectors.some((s) => s.includes(`${attribute}="${value}"`) && s.match(/(?<=\.)ds-[\w-]+/g)?.some((name) => classes.has(name)));
        // One value may be the plain look that needs no rule. A second one without a rule cannot differ from it.
        const plain = (spec.options ?? catalog.settingTypes[spec.type]).filter((value) => !byVariable && !ruled(value) && draw(value) === usual);
        if (plain.length > 1) alike.add(`${id}.${key}`);
        // `alike` says why a setting that a native platform needs has nothing to change on the web.
        if (shown?.alike && plain.length < 2) found.push(`${id}: setting ${key} is drawn now: take off its alike`);
        if (plain.length > 1 && !shown?.alike && !PENDING.settings.includes(`${id}.${key}`)) found.push(`${id}: setting ${key} draws the same for ${plain.join(", ")}`);
      }
    }
    for (const name of PENDING.settings) if (!alike.has(name)) found.push(`${name} is drawn now: take it off library/pending.mjs`);
    return found;
  }
  /** A style's `renderer` replaces the drawing when the page knows its key, and changes nothing when it does not. */
  function customDrawing() {
    defineRenderer("check.known", ({ settings }) => `<b>${settings.onColor}</b>`);
    const draw = (values) => createContext({ overrides: { switch: values } }).render("switch");
    return [
      ...(draw({ renderer: "check.known", onColor: "success" }).includes("<b>success</b>") ? [] : ["A known renderer key is not drawn"]),
      ...(draw({ renderer: "check.unknown" }) === draw({}) ? [] : ["An unknown renderer key does not fall back to the default drawing"]),
    ];
  }
}
