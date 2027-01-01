// What the catalogue lists for a component against what the web renderer reads of it. library.test.mjs fails on what this names.
// It draws every component in every style, in all its variants, states and specimens, and all sample screens, and watches which props
// and settings the drawing asks for. So a name that only stands in the source does not count as read.
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { scripts, sheets as listedSheets } from "./sources.mjs";
import { specScript } from "./spec.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const read = (file) => readFileSync(join(here, file), "utf8");
const kebab = (s) => s.replace(/[A-Z]/g, (c) => "-" + c.toLowerCase());

/** `edit(catalog)` changes the catalogue first, for the test of this test. Returns names, such as "table.density: compact". */
export function webCoverage(edit = () => {}) {
  // A library of its own, since this watches it from inside.
  const sandbox = { console, structuredClone };
  sandbox.window = sandbox;
  vm.createContext(sandbox);
  vm.runInContext(specScript(join(here, "../../..")), sandbox);
  edit(sandbox.DS_SPEC.catalog);
  for (const file of scripts) vm.runInContext(read(file), sandbox, { filename: file });
  const sheets = listedSheets.filter((f) => !f.startsWith("screens/")).map(read).join("\n").replace(/\/\*[\s\S]*?\*\//g, "");
  const selectors = [...sheets.matchAll(/([^{}]+)\{/g)].map((m) => m[1]);
  const { catalog, components, screens, styles, createContext, settingRows } = sandbox.DSLibrary;
  const entries = new Map(catalog.components.map((c) => [c.id, c])), source = new Map();
  const unknown = new Set(), props = new Map(), copies = new Map(), settings = new Map();
  const note = (map, id, key) => map.set(id, (map.get(id) ?? new Set()).add(key));

  /* ---------- Watching ---------- */
  /** `{ ...p }` looks at each property before it takes it; asking for one by name does not. The items of a list are watched too. */
  const watched = (id, object, asked, copied) => {
    let taking;
    return new Proxy(object, {
      getOwnPropertyDescriptor: (o, key) => { taking = key; return Reflect.getOwnPropertyDescriptor(o, key); },
      get: (o, key) => {
        if (typeof key === "string") note(key === taking ? copied : asked, id, key);
        taking = undefined;
        const value = o[key];
        return value !== null && typeof value === "object" ? watched(id, value, asked, copied) : value;
      },
    });
  };
  const watch = (ctx) => {
    const { settings: own, withSettings, inMode, glass, on, corner } = ctx;
    ctx.settings = (id) => watched(id, own(id), settings, new Map());
    ctx.glass = (id, how = {}) => { note(settings, id, how.key ?? "material"); return glass(id, how); };
    ctx.corner = (id) => { note(settings, id, "radius"); return corner(id); };
    ctx.on = (yes) => (yes ? watch(on(yes)) : ctx);
    ctx.withSettings = (...a) => watch(withSettings(...a));
    ctx.inMode = (...a) => watch(inMode(...a));
    return ctx;
  };
  for (const [id, def] of components) {
    const draw = def.render, { variants } = entries.get(id);
    source.set(id, `${draw}\n${def.attach ?? ""}`);
    def.render = (p, ctx) => {
      for (const [key, options] of Object.entries(variants)) if (p[key] !== undefined && !options.includes(p[key])) unknown.add(`${id}.${key}: ${p[key]}`);
      return draw.call(def, watched(id, p, props, copies), ctx);
    };
  }

  /* ---------- Drawing ---------- */
  const contexts = styles.map(({ id: style }) => watch(createContext({ style })));
  for (const ctx of contexts) for (const [, def] of screens) {
    for (const view of def.views ?? [undefined]) def.render(ctx, view, {});
    for (const { draw } of Object.values(def.overlays ?? {})) draw(ctx, {});
  }
  const missing = { options: [], content: [], settings: [] };
  for (const [id, def] of components) {
    const c = entries.get(id), classes = new Set();
    const combinations = Object.entries(c.variants).reduce((all, [key, options]) => all.flatMap((p) => options.map((v) => ({ ...p, [key]: v }))), [{}]);
    const looks = combinations.flatMap((p) => (c.states.length ? c.states : [undefined]).map((state) => (state ? { ...p, state } : p)));
    const specimens = new Map(contexts.map((ctx) => [ctx, [...(def.compare ?? []), ...[...(def.extra ?? []), ...settingRows(id)].flatMap((r) => r.items).map((i) => i.make?.(ctx) ?? i.props ?? {})]]));
    const drawn = contexts.flatMap((ctx) => [...looks, ...specimens.get(ctx)].map((p) => ctx.render(id, p))).join("");
    // The gallery's row of a setting, drawn with what it sets, for a setting that is only read beside another.
    for (const { props = {}, make, settings: set } of settingRows(id).flatMap((r) => r.items)) contexts[0].withSettings(id, set).render(id, make?.(contexts[0]) ?? props);
    /** What an option draws, leaving out where its name is only repeated. A specimen may only fit its own option, such as an icon alone without a label. */
    const look = (key, value, from) => contexts.map((ctx) => from(ctx).map((p) => { try { return ctx.render(id, { ...p, [key]: value }); } catch { return ""; } }).join("").replace(new RegExp(` ([\\w-]+)="${value}"`, "g"), (all, name) => (name !== `data-${kebab(key)}` && sheets.includes(`[${name}="${value}"]`) ? all : "")).replace(/ds-[\w-]*-\d+/g, "")).join("");
    const alike = (key, options, from) => [...Map.groupBy(options, (value) => look(key, value, from)).values()].filter((same) => same.length > 1);
    for (const name of drawn.match(/\bds-[\w-]+/g)) classes.add(name);
    const ruled = (attribute) => selectors.some((s) => s.includes(attribute) && s.match(/(?<=\.)ds-[\w-]+/g)?.some((name) => classes.has(name)));
    for (const [key, options] of Object.entries(c.variants)) {
      // One option may be the plain look. Of several without a rule that draw the same, no more than one is read.
      const plain = options.filter((v) => !ruled(`[data-${kebab(key)}="${v}"]`));
      for (const same of alike(key, plain, () => looks).flatMap((some) => alike(key, some, (ctx) => specimens.get(ctx)))) missing.options.push(`${id}.${key}: ${same.join(", ")}`);
    }
    // A prop that is copied along counts once the drawing names it, such as `c.title` or `slot("title")`.
    for (const key of c.content) if (!props.get(id)?.has(key) && !(copies.get(id)?.has(key) && new RegExp(`[."]${key}\\b`).test(source.get(id)))) missing.content.push(`${id}.${key}`);
    // A setting with `alike` says why the web has nothing to change; check.mjs fails when it has after all.
    for (const key of Object.keys(c.style)) if (!def.settings?.some((s) => s.key === key && s.alike) && !settings.get(id)?.has(key) && !ruled(`[data-set-${kebab(key)}=`) && !(sheets + drawn).includes(`var(--ds-${id}-${key})`)) missing.settings.push(`${id}.${key}`);
    // Options the drawing asks about, or has a rule for.
    for (const [key, options] of Object.entries(c.variants)) {
      const asked = [...source.get(id).matchAll(new RegExp(`\\b(?:p|dataset)\\.${key}\\s*[!=]==\\s*"(\\w+)"`, "g"))].map((m) => m[1]);
      const mapped = [...source.get(id).matchAll(new RegExp(`\\{([^{}]*)\\}\\[p\\.${key}\\]`, "g"))].flatMap((m) => [...m[1].matchAll(/(?:^|,)\s*(\w+):/g)].map((x) => x[1]));
      const styled = selectors.flatMap((s) => [...s.matchAll(new RegExp(`\\.ds-${id}(?![\\w-])((?:\\[[^\\]]*\\]|:(?:not|is)\\((?:\\[[^\\]]*\\][,\\s]*)+\\))*)`, "g"))]).flatMap((m) => [...m[1].matchAll(new RegExp(`\\[data-${kebab(key)}="(\\w+)"\\]`, "g"))].map((x) => x[1]));
      for (const value of [...asked, ...mapped, ...styled]) if (!options.includes(value)) unknown.add(`${id}.${key}: ${value}`);
    }
  }
  return { missing, unknown: [...unknown], unbuilt: catalog.components.filter((c) => !components.has(c.id)).map((c) => c.id) };
}
