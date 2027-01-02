#!/usr/bin/env node
// Design system library spec: copy it into the platform bundles and validate it.
//   node scripts/design-system/tool.mjs sync    copy shared/design-system into the Android and iOS libraries
//   node scripts/design-system/tool.mjs check   validate every style against the catalogue, check colour contrast, fail on a stale copy
import { cpSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { screenErrors } from "./screens.mjs";
import { FAINTEST, FAINT_PLACEHOLDER, FAINT_WORDS, FALLBACK, GLASS, TEXT_FALLBACK, accept, contrast, edgelessButton, faintLines, faintPlaceholders, faintWords, refusedGlass, shown, unreadableGlass } from "./contrast.mjs";

const root = join(dirname(fileURLToPath(import.meta.url)), "..", "..");
const source = join(root, "shared", "design-system");
const targets = [
  join(root, "android", "design-system", "src", "main", "assets", "design-system"),
  join(root, "ios", "DesignSystemKit", "Sources", "DesignSystemKit", "Resources", "design-system"),
];

const read = (path) => JSON.parse(readFileSync(path, "utf8"));
const SAMPLES = join("samples", "markdown.json");
/** Every text in samples/markdown with the document it parses to, so a renderer needs no parser to show them. */
function samples() {
  const window = { DSLibrary: {} };
  vm.runInNewContext(readFileSync(join(root, "scripts/component-gallery/library/core/markdown.js"), "utf8"), { window });
  const files = readdirSync(join(source, "samples", "markdown")).filter((f) => f.endsWith(".md")).sort();
  return `${JSON.stringify(Object.fromEntries(files.map((f) => { const markdown = readFileSync(join(source, "samples", "markdown", f), "utf8"); return [f.slice(0, -3), { markdown, document: window.DSLibrary.markdown(markdown) }]; })), null, 1)}\n`;
}

/** What counts as a number in a text, with cases that every platform tests its own code against. */
const NUMBERS = join("samples", "numbers.json");
/** How wide the actions of an Action Row are, with cases that every platform tests its own code against. */
const ACTION_ROW = join("samples", "actionRow.json");
/** Where the content in the place of a Top Bar's title stands, with cases that every platform tests its own code against. */
const TOP_BAR = join("samples", "topBar.json");
/** How tall a Menu gets and on which side it opens, with cases that every platform tests its own code against. */
const MENU = join("samples", "menu.json");
/** The steps an Action Row takes without a word of the style: README, "Sizes between two steps". */
const ROW_STEPS = { padStep: 12, padLeast: 10 };
const REFUSED = "glass.json";
/** The colours that are too faint and stay, because the shipped app draws them. It is read here only, no renderer loads it. */
const ACCEPTED = "accepted.json";
/** Where glass is refused, for every renderer to read: contrast.mjs calculates it. */
function refused() {
  const { styles } = read(join(source, "styles", "manifest.json"));
  return `${JSON.stringify({ refused: refusedGlass(styles.map((id) => read(join(source, "styles", `${id}.json`))), read(join(source, "catalog.json"))) }, null, 2)}\n`;
}

/** The files a renderer loads, relative to the spec folder. */
function bundle() {
  const styles = readdirSync(join(source, "styles")).filter((f) => f.endsWith(".json")).sort();
  return ["catalog.json", "icons.json", "screens.json", REFUSED, SAMPLES, NUMBERS, ACTION_ROW, TOP_BAR, MENU, ...styles.map((f) => join("styles", f))];
}

function sync() {
  writeFileSync(join(source, SAMPLES), samples());
  writeFileSync(join(source, REFUSED), refused());
  for (const target of targets) {
    if (!existsSync(dirname(dirname(target)))) {
      console.log(`skip ${target} (library not there yet)`);
      continue;
    }
    rmSync(target, { recursive: true, force: true });
    for (const file of bundle()) {
      mkdirSync(dirname(join(target, file)), { recursive: true });
      cpSync(join(source, file), join(target, file));
    }
    console.log(`synced ${target}`);
  }
}

const TONES = ["x", "y", "blur", "opacity"];
const TYPE_KEYS = ["family", "size", "weight", "lineHeight", "tracking", "case"];
const FAMILIES = ["sans", "serif", "mono", "rounded"];
const MOTION = ["quick", "standard", "slow", "easing", "pressScale"];
const STATE = ["press", "pressedOverlay", "disabledOpacity", "focusWidth", "focusOffset"];
const PRESS = ["overlay", "scale", "sink"];
/** How a press comes, where a platform has a form of its own: README, "Press, hover and haptics". Left out it is the first. */
const PRESS_FORM = ["platform", "flat"];
/** How a platform may draw lines of text other than by the role: README, the same place. */
const LINES_OF = ["font", "trimmed"];
/** The settings a style may set for one platform: README, "Where an app differs between its platforms". */
const PER_PLATFORM = ["snackbar.shadowForm", "dialog.shadowForm", "dialog.actionSize", "bottomSheet.footRoom", "searchField.clearFocus", "textInput.areaPlaceholder", "formField.countDigits", "menu.separatorStroke", "menu.noRoom", "menu.countDigits", "menu.trackingGrows", "topBar.ruleReach", "topBar.windowControls", "splitPane.handlePress", "button.disabledMix", "buttonGroup.pressPlace", "splitButton.corners", "sectionHeader.trackingGrows", "button.labelAlign", "featureItem.titleText", "featureItem.titleWeight", "textInput.strokePlace", "searchField.strokePlace", "searchField.clear", "searchField.markColor", "searchField.clearColor", "searchField.clearCross", "snackbar.actionOverflow", "snackbar.hold", "snackbar.tap", "snackbar.announce", "snackbar.travel", "dialog.travel", "statTile.unitOrder", "meter.unitOrder", "focusRing.place", "slider.thumbShadow", "slider.defaultMarkColor", "inlineNotice.actionOverflow", "inlineNotice.ground", "segmentedControl.thumbShadow", "segmentedControl.trackCut", "tag.labelCut", "keyValueRow.inlineOverflow", "splitPane.activeColor", "splitPane.handleColor", "splitPane.handleHover", "splitPane.closing", "card.strokePlace", "menu.headingText", "menu.headingWeight", "menu.width", "menu.press", "menu.runs", "topBar.fill", "topBar.actionMaterial", "topBar.actionPress", "topBar.titleTarget", "topBar.titlePress", "topBar.subtitleKeeps", "topBar.rowHeight", "switch.onColor", "switch.thumbColor", "tag.text", "tag.textSmall", "tag.neutralColor", "keyValueRow.stackedText", "keyValueRow.gap", "listGroup.strokePlace", "listGroup.separatorStroke", "emptyState.titleText", "treeRow.press", "button.press", "button.disabledLine", "button.labelCut", "selectableCard.press", "sectionHeader.actionPress", "charts.range", "charts.gapWidth", "charts.baseline", "charts.highColor", "segmentedControl.press", "chips.press", "statTile.gap", "statTile.labelText", "statTile.detailText", "treeRow.subtitleColor", "treeRow.chevronColor", "featureItem.bodyColor", "actionTile.disabledColor", "slider.trackColor", "slider.thumbFill", "slider.tickPassed", "slider.defaultMark", "meter.trackColor", "meter.rowSplit"];
/** The type roles a style may give a value of their own on Android: README, the same place. */
const TYPE_ON_ANDROID = ["supporting"];
/** The settings of a look a style may set for one platform. */
const LOOK_PER_PLATFORM = ["listItem.subtitleColor", "listItem.disabledSubtitle", "surface.shadowForm", "listItem.disabledPart", "listItem.pressPlace", "listItem.strokePlace", "listItem.measures", "chips.letterFace", "swipeActions.labelFit", "swipeActions.press", "iconButton.secondaryFill", "chips.padY", "fab.shadowForm", "listItem.footerStroke", "surface.strokePlace", "surface.material", "selectableCard.titleText", "selectableCard.titleWeight", "selectableCard.tagGap", "selectableCard.press", "link.text", "link.weight", "link.press", "fab.surfaceFill", "fab.surfaceLine", "fab.material", "fab.press", "chips.fill", "chips.text", "listItem.subtitleText", "listItem.subtitleWeight", "listItem.captionText", "listItem.statusText", "listItem.staleColor", "listItem.captionDigits", "swipeActions.text", "swipeActions.weight", "swipeActions.reveal"];
/** The curves a `moves` of a style may name. README, "How something moves". */
const CURVES = ["out", "inOut", "standard", "accelerate"];
/** The sizes between two steps a style may set for one platform. */
const BETWEEN_PER_PLATFORM = ["formField", "selectableCard", "searchField", "snackbar", "dialog", "modal", "bottomSheet", "menu", "topBar", "surface", "swipeActions", "listItem", "chips", "splitButton", "fab", "button", "iconButton", "sectionHeader", "charts", "card", "statTile", "segmentedControl", "treeRow", "slider", "meter"];
/** The controls whose change of value may tick: README, "Haptics". */
const TICKS = ["switch", "checkbox", "chips", "selectableCard", "radioGroup", "segmentedControl", "dateTimePicker", "stepper", "slider", "picker"];
/** The name of a look, without the style's id in front of one of its own. */
const LOOK = /^[a-z][a-zA-Z]*$/;
const COLOR = /^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/;

/** An `inverse` switch thumb must differ at least this much from each track it sits on. */
const THUMB_FAIL = 1.5;

function check() {
  const errors = [], accepted = read(join(source, ACCEPTED)), taken = [];
  const catalog = read(join(source, "catalog.json"));
  const types = catalog.settingTypes;
  const groups = new Set(catalog.groups.map((g) => g.id));
  if (JSON.stringify(catalog.colorFallback) !== JSON.stringify(FALLBACK)) errors.push("catalog: colorFallback is not FALLBACK in contrast.mjs");
  for (const c of catalog.components) for (const [key, spec] of Object.entries(c.style)) if (spec.options?.includes("textFaint") && ![...FAINTEST, ...FAINT_PLACEHOLDER, ...FAINT_WORDS].includes(`${c.id}.${key}`)) errors.push(`catalog: ${c.id}.${key} cannot offer textFaint, which is not for words: README, "The faintest words"`);
  if (JSON.stringify(catalog.textFallback) !== JSON.stringify(TEXT_FALLBACK)) errors.push("catalog: textFallback is not TEXT_FALLBACK in contrast.mjs");
  const byId = new Map();
  for (const c of catalog.components) {
    if (byId.has(c.id)) errors.push(`catalog: ${c.id} listed twice`);
    byId.set(c.id, c);
    if (!groups.has(c.group)) errors.push(`catalog: ${c.id} has unknown group ${c.group}`);
    for (const [key, value] of Object.entries(c.defaults ?? {})) if (!c.variants[key]?.includes(value)) errors.push(`catalog: ${c.id} has the default ${key} ${value}, which is not one of its variants`);
    if (![1, 2, 3].includes(c.wave)) errors.push(`catalog: ${c.id} has no wave`);
    for (const [key, setting] of Object.entries(c.style ?? {})) {
      const allowed = setting.type ? types[setting.type] : setting.options;
      if (!allowed) errors.push(`catalog: ${c.id}.${key} has neither a known type nor options`);
      else if (!allowed.includes(setting.default)) errors.push(`catalog: ${c.id}.${key} default ${setting.default} is not allowed`);
      if (key === "look" || key === "looks") errors.push(`catalog: ${c.id}.${key} is the name of a named look`);
      if (setting.type === "material" && !GLASS[c.id]) errors.push(`catalog: ${c.id}.${key} may be glass, and tool.mjs does not know what is read on it (GLASS in contrast.mjs)`);
      for (const [other, values] of Object.entries(setting.needs ?? {})) {
        const known = c.style[other] && (c.style[other].type ? types[c.style[other].type] : c.style[other].options);
        for (const value of known ? values : [undefined]) if (!known?.includes(value)) errors.push(`catalog: ${c.id}.${key} needs ${other} ${value ?? ""}, which is not there`);
      }
    }
  }
  for (const c of catalog.components) if (c.looks) {
    for (const name of c.looks) if (!LOOK.test(name)) errors.push(`catalog: ${c.id} has a look with the name ${name}`);
    if (new Set(c.looks).size < c.looks.length) errors.push(`catalog: ${c.id} lists a look twice`);
    if (!Object.keys(c.style).length || c.variants.look || c.content.includes("look")) errors.push(`catalog: ${c.id} cannot take looks: it has no settings, or a variant or content called look`);
  }
  for (const c of catalog.components) for (const [key, ends] of Object.entries(c.between ?? {})) {
    if (ends.length !== 2 || !ends.every((end) => typeof end === "number" || types.size.includes(end) || types.radius.includes(end) || types.text.includes(end))) errors.push(`catalog: ${c.id}.between.${key} needs two steps or numbers`);
  }
  for (const c of catalog.components) if (c.extends && !byId.has(c.extends)) errors.push(`catalog: ${c.id} extends unknown ${c.extends}`);

  /** A component's settings, its parent's included. */
  const settingsOf = (id) => {
    const c = byId.get(id);
    return { ...(c.extends ? settingsOf(c.extends) : {}), ...(c.style ?? {}) };
  };

  /** The common names of a component's looks, its parent's included, or nothing when it takes none. */
  const looksOf = (id) => { const c = byId.get(id); return c.looks ?? (c.extends ? looksOf(c.extends) : undefined); };

  if (!existsSync(join(source, SAMPLES)) || readFileSync(join(source, SAMPLES), "utf8") !== samples()) errors.push(`${SAMPLES} is stale. Run: node scripts/design-system/tool.mjs sync`);
  const manifest = read(join(source, "styles", "manifest.json"));
  if (!manifest.styles.includes(manifest.default)) errors.push(`manifest: default ${manifest.default} is not listed`);
  for (const id of manifest.styles) {
    const path = join(source, "styles", `${id}.json`);
    if (!existsSync(path)) {
      errors.push(`manifest: styles/${id}.json is missing`);
      continue;
    }
    const style = read(path);
    const at = (message) => errors.push(`${id}: ${message}`);
    if (style.id !== id) at(`id is ${style.id}`);
    for (const key of ["name", "blurb"]) if (!style[key]) at(`${key} is missing`);
    if (!style.themes?.length) at("has no themes");
    for (const theme of style.themes ?? []) {
      for (const mode of ["light", "dark"]) {
        for (const role of types.color) {
          const value = theme[mode]?.[role];
          if (!value && role in catalog.colorFallback) continue;
          if (!value) at(`theme ${theme.id} ${mode} lacks ${role}`);
          else if (!COLOR.test(value)) at(`theme ${theme.id} ${mode} ${role} is not a colour: ${value}`);
        }
        for (const role of Object.keys(theme[mode] ?? {})) if (!types.color.includes(role)) at(`theme ${theme.id} ${mode} has unknown role ${role}`);
      }
    }
    for (const role of types.text) {
      const t = style.typography?.[role];
      if (!t && role in catalog.textFallback) continue;
      if (!t) at(`typography lacks ${role}`);
      else {
        for (const key of TYPE_KEYS) if (t[key] === undefined) at(`typography ${role} lacks ${key}`);
        if (!FAMILIES.includes(t.family)) at(`typography ${role} family ${t.family}`);
      }
    }
    for (const [scale, type] of [["shape", "radius"], ["spacing", "space"], ["size", "size"], ["stroke", "stroke"]]) {
      for (const step of types[type]) if (typeof style[scale]?.[step] !== "number") at(`${scale} lacks ${step}`);
    }
    for (const level of types.elevation) for (const key of TONES) if (typeof style.elevation?.[level]?.[key] !== "number") at(`elevation ${level} lacks ${key}`);
    for (const key of MOTION) if (style.motion?.[key] === undefined) at(`motion lacks ${key}`);
    for (const key of STATE) if (style.state?.[key] === undefined) at(`state lacks ${key}`);
    if (!PRESS.includes(style.state?.press)) at(`state.press ${style.state?.press}`);
    if (!PRESS_FORM.includes(style.state?.pressForm ?? "platform")) at(`state.pressForm ${style.state.pressForm}`);
    for (const [where, list] of [["state", style.state], ...Object.entries(style.platforms ?? {})].map(([where, own]) => [where, own?.haptics])) if (list !== undefined) {
      if (!Array.isArray(list)) at(`${where}.haptics is not a list`);
      else for (const name of list) if (!TICKS.includes(name)) at(`${where}.haptics has ${name}, whose value does not tick`);
    }
    for (const [platform, own] of Object.entries(style.platforms ?? {})) {
      if (!["android", "ios", "web"].includes(platform)) at(`platforms has unknown ${platform}`);
      for (const [key, value] of Object.entries(own)) if (!(key === "components" || (key === "lines" && LINES_OF.includes(value)) || key === "haptics" || key === "state" || key === "between" || key === "looks" || key === "moves" || (key === "typography" && platform === "android") || (key === "corners" && platform === "ios" && ["arcs", "system"].includes(value)) || (["pixels", "glass"].includes(key) && platform === "ios" && ["auto", "system"].includes(value)) || (key === "glassRefused" && platform === "ios" && ["solid", "system"].includes(value)))) at(`platforms.${platform}.${key} cannot be ${value}`);
      for (const [role, { lines, ...t }] of Object.entries(own.typography ?? {})) {
        if (!TYPE_ON_ANDROID.includes(role)) at(`platforms.${platform}.typography: ${role} cannot differ between platforms`);
        if (Object.keys(t).sort().join() !== [...TYPE_KEYS].sort().join() || !FAMILIES.includes(t.family)) at(`platforms.${platform}.typography ${role} needs ${TYPE_KEYS.join(", ")}`);
        if (lines !== undefined && lines !== "whole") at(`platforms.${platform}.typography ${role}: lines cannot be ${lines}`);
      }
      for (const [key, value] of Object.entries(own.state ?? {})) {
        const fits = { press: () => PRESS.includes(value), pressedOverlay: () => value > 0 && value < 1, pressScale: () => value > 0 && value <= 1, pressPlace: () => platform !== "web" && ["under", "over"].includes(value), ...(platform === "android" ? { hoverOverlay: () => value > 0 && value < 1, focusOverlay: () => value > 0 && value < 1, pointer: () => ["arrow", "hand"].includes(value) } : {}), ...(platform === "ios" ? { pressLeast: () => value >= 0 && value <= 200, holdHaptic: () => ["medium", "soft"].includes(value) } : {}), focusOffset: () => value >= 0 }[key];
        if (!fits) at(`platforms.${platform}.state: ${key} cannot differ between platforms`);
        else if (!fits()) at(`platforms.${platform}.state.${key} cannot be ${value}`);
      }
      for (const [component, values] of Object.entries(own.components ?? {})) for (const [key, value] of Object.entries(values)) {
        if (!PER_PLATFORM.includes(`${component}.${key}`)) at(`platforms.${platform}: ${component}.${key} cannot differ between platforms`);
        else if (!(byId.get(component).style[key].options ?? types[byId.get(component).style[key].type]).includes(value)) at(`platforms.${platform}: ${component}.${key} cannot be ${value}`);
      }
    }
    if (typeof style.icon?.strokeWidth !== "number") at("icon.strokeWidth is missing");
    if (!["fill", "border"].includes(style.state?.solidBorder)) at(`state.solidBorder ${style.state?.solidBorder}`);
    for (const [component, overrides] of Object.entries(style.components ?? {})) {
      if (!byId.has(component)) {
        at(`components has unknown ${component}`);
        continue;
      }
      const settings = settingsOf(component);
      for (const [key, value] of Object.entries(overrides)) {
        if (key === "renderer") continue;
        const setting = settings[key];
        if (!setting && value === "glass") at(`${component}.${key} cannot be glass: ${component} does not float over the page`);
        else if (!setting) at(`${component}.${key} is not a setting of that component`);
        else if (!(setting.type ? types[setting.type] : setting.options).includes(value)) at(`${component}.${key} cannot be ${value}`);
      }
    }
    // README, "A share in percent": the two digits of the palette are what a renderer without it draws, so they have to be the nearest to it.
    for (const [role, share] of Object.entries(style.alpha ?? {})) {
      if (!(typeof share === "number" && share > 0 && share < 1)) at(`alpha ${role} is ${share}, and has to lie between 0 and 1`);
      else for (const theme of style.themes ?? []) for (const mode of ["light", "dark"]) if (parseInt((theme[mode]?.[role] ?? "").slice(7) || "0", 16) !== Math.round(share * 255)) at(`alpha ${role} is ${share}, and theme ${theme.id} ${mode} has ${theme[mode]?.[role]}`);
    }
    // README, "A tint of the tone": how strong, for a component whose `fill` may be one.
    for (const [component, tones] of Object.entries(style.tint ?? {})) for (const [tone, strength] of Object.entries(tones)) {
      const c = byId.get(component);
      if (!(c?.style.fill?.options?.includes("tint") || c?.style.iconContainer?.options.includes("surface"))) at(`tint has ${component}, which takes no fill tint`);
      else if (tone === "neutral" || !c.variants.tone.includes(tone)) at(`tint ${component} has the tone ${tone}, which has no tint`);
      else if (!(typeof strength === "number" && strength > 0 && strength < 1)) at(`tint ${component}.${tone} is ${strength}, and has to lie between 0 and 1`);
    }
    // How something moves: README, "How something moves".
    for (const [from, own] of [["", style], ...Object.entries(style.platforms ?? {}).map(([name, x]) => [`platforms.${name}.`, x])]) for (const [component, moves] of Object.entries(own.moves ?? {})) for (const [move, how] of Object.entries(moves)) {
      const here = `${from}moves ${component}.${move}`, { after = 0, ...rest } = how, keys = Object.keys(rest).sort().join(), within = (x, least, most) => typeof x === "number" && x >= least && x <= most;
      if (!byId.get(component)?.moves?.includes(move)) at(`${here} is not in the catalogue`);
      else if (!((keys === "ms" && rest.ms === 0) || (keys === "curve,ms" && within(rest.ms, 1, 1000) && CURVES.includes(rest.curve)) || (keys === "damping,spring" && within(rest.spring, 50, 1000) && within(rest.damping, 0.3, 1))) || !within(after, 0, 1000)) at(`${here} cannot be ${JSON.stringify(how)}`);
      const time = own.between?.[component]?.[{ thumb: "slide", fill: "fill" }[move]];
      if (time !== undefined && time !== how.ms) at(`${here} takes ${how.ms} ms, and between says ${time}`);
    }
    // Sizes between two steps: README, "Sizes between two steps".
    for (const [platform, own] of Object.entries(style.platforms ?? {})) for (const [component, looks] of Object.entries(own.looks ?? {})) for (const [name, values] of Object.entries(looks)) for (const [key, value] of Object.entries(values)) {
      const here = `platforms.${platform}.looks: ${component} ${name}`, spec = LOOK_PER_PLATFORM.includes(`${component}.${key}`) && byId.get(component)?.style[key];
      if (!style.looks?.[component]?.[name]) at(`${here} is not a look of the style`);
      else if (!spec) at(`${here}: ${key} cannot differ between platforms`);
      else if (!(spec.options ?? types[spec.type]).includes(value)) at(`${here}: ${key} cannot be ${value}`);
    }
    for (const [platform, own] of Object.entries(style.platforms ?? {})) for (const component of Object.keys(own.between ?? {})) if (!BETWEEN_PER_PLATFORM.includes(component)) at(`platforms.${platform}.between has ${component}, whose sizes cannot differ between platforms`);
    for (const [component, sizes] of [style, ...Object.values(style.platforms ?? {})].flatMap((from) => Object.entries(from.between ?? {}))) {
      for (const [key, units, name] of Object.entries(sizes).flatMap(([key, value]) => (typeof value === "object" ? Object.entries(value).map((size) => [...size, key]) : [[key, value]]))) {
        if (name && !style.looks?.[component]?.[name]) at(`between has ${component} look ${name}, which the style does not define`);
        const ends = byId.get(component)?.between?.[key];
        if (!ends) { at(`between has ${component}.${key}, which the catalogue does not name`); continue; }
        const [from, to] = ends.map((end) => (typeof end === "number" ? end : style.size?.[end] ?? style.shape?.[end] ?? style.typography?.[end]?.size));
        if (typeof units !== "number" || !((units > from || (units === 0 && from === 0)) && units < to)) at(`between ${component}.${key} is ${units}, and has to lie between ${from} and ${to} (${ends.join(", ")})`);
      }
    }
    const steps = { ...ROW_STEPS, ...style.between?.actionRow };
    if (!(steps.padLeast < steps.padStep)) at(`between actionRow.padLeast is ${steps.padLeast}, and has to lie under padStep, ${steps.padStep}`);
    // Named looks: README, "Named looks". Each sets only what the component's settings allow.
    const looks = [];
    for (const [component, named] of Object.entries(style.looks ?? {})) {
      const common = byId.has(component) ? looksOf(component) : undefined;
      if (!common) { at(`looks has ${component}, which ${byId.has(component) ? "takes no looks" : "is not a component"}`); continue; }
      const settings = settingsOf(component);
      for (const [name, values] of Object.entries(named)) {
        const own = name.startsWith(`${id}.`) && LOOK.test(name.slice(id.length + 1));
        if (!common.includes(name) && !own) at(`${component} look ${name} is not a common one (${common.join(", ")}); a look of the style's own is called ${id}.<name>`);
        if (!Object.keys(values).length) at(`${component} look ${name} sets nothing`);
        let sound = true;
        for (const [key, value] of Object.entries(values)) {
          const setting = settings[key];
          if (setting && (setting.type ? types[setting.type] : setting.options).includes(value)) continue;
          sound = false;
          at(setting ? `${component} look ${name}: ${key} cannot be ${value}` : `${component} look ${name}: ${key} is not a setting of that component`);
        }
        if (sound) looks.push({ component, name, values });
      }
    }
    /** A setting of the style, looked up through `extends`, or its default. */
    const styled = (id, key) => {
      for (let c = byId.get(id); c; c = byId.get(c.extends)) if (style.components?.[c.id]?.[key] !== undefined) return style.components[c.id][key];
      return settingsOf(id)[key].default;
    };
    const faint = new Set([...faintWords(style, styled), ...faintLines(style, styled), ...faintPlaceholders(style, styled)]);
    const held = accept(id, [...faint], accepted);
    held.left.forEach(at);
    errors.push(...held.errors);
    taken.push(...held.taken.map((t) => ({ id, ...t })));
    edgelessButton(style, styled).forEach(at);
    // Glass. The settings it depends on must allow it, and it must be readable over anything on every platform.
    const glassErrors = (component, value) => Object.entries(settingsOf(component)).flatMap(([key, setting]) => {
      if (setting.type !== "material" || value(component, key) !== "glass") return [];
      const unmet = Object.entries(setting.needs ?? {}).filter(([other, values]) => !values.includes(value(component, other)));
      return [...unmet.map(([other, values]) => `${component}.${key} cannot be glass with ${other} ${value(component, other)}, only with ${values.join(" or ")}`), ...unreadableGlass(style, component, settingsOf(component)).map(({ message }) => message)];
    });
    for (const { id: component } of catalog.components) glassErrors(component, styled).forEach(at);
    // A look is held to all that the style itself is, as if the style set its values.
    for (const { component, name, values } of looks) {
      const inLook = (other, key) => (other === component && key in values ? values[key] : styled(other, key));
      for (const message of [...faintWords(style, inLook), ...faintLines(style, inLook), ...faintPlaceholders(style, inLook)]) if (!faint.has(message)) at(`${component} look ${name}: ${message}`);
      for (const message of glassErrors(component, inLook)) at(`${component} look ${name}: ${message}`);
    }
    // An `inverse` switch thumb is `surfaceInverse` on and off, so it has to stand out from both tracks.
    if (style.components?.switch?.thumbColor === "inverse") {
      const on = style.components.switch.onColor ?? settingsOf("switch").onColor.default;
      for (const theme of style.themes ?? []) {
        for (const mode of ["light", "dark"]) {
          for (const track of [on, "textSubtle"]) {
            if (!["surfaceInverse", track, "bg"].every((role) => COLOR.test(theme[mode]?.[role] ?? ""))) continue;
            const ratio = contrast(theme[mode], "surfaceInverse", track);
            if (ratio < THUMB_FAIL) at(`theme ${theme.id} ${mode} switch thumb (surfaceInverse) on its ${track} track is ${shown(ratio)}:1, under ${THUMB_FAIL}:1; use another onColor or thumbColor`);
          }
        }
      }
    }
  }

  if (!errors.length && (!existsSync(join(source, REFUSED)) || readFileSync(join(source, REFUSED), "utf8") !== refused())) errors.push(`${REFUSED} is stale. Run: node scripts/design-system/tool.mjs sync`);
  const listed = manifest.styles.filter((id) => existsSync(join(source, "styles", `${id}.json`))).map((id) => read(join(source, "styles", `${id}.json`)));
  errors.push(...screenErrors(read(join(source, "screens.json")).screens, readFileSync(join(source, "screens.md"), "utf8"), listed));

  for (const target of targets) {
    if (!existsSync(target)) continue;
    for (const file of bundle()) {
      const copy = join(target, file);
      if (!existsSync(copy) || readFileSync(copy, "utf8") !== readFileSync(join(source, file), "utf8")) {
        errors.push(`stale copy: ${copy.slice(root.length + 1)} (run node scripts/design-system/tool.mjs sync)`);
      }
    }
  }

  if (errors.length) {
    console.error(errors.join("\n"));
    process.exit(1);
  }
  if (taken.length) {
    console.log(`accepted exceptions to the contrast rules, ${taken.length}:`);
    for (const { id, message, why } of taken) console.log(`  ${id}: ${message} (${why})`);
  }
  const waves = [1, 2, 3].map((w) => catalog.components.filter((c) => c.wave === w).length);
  console.log(`design system ok: ${catalog.components.length} components (waves ${waves.join(", ")}), ${manifest.styles.length} styles`);
}

const command = process.argv[2];
if (command === "sync") sync();
else if (command === "check") check();
else {
  console.error("usage: tool.mjs sync | check");
  process.exit(2);
}
