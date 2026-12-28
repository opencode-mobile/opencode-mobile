#!/usr/bin/env node
// Design system library spec: copy it into the platform bundles and validate it.
//   node scripts/design-system/tool.mjs sync    copy shared/design-system into the Android and iOS libraries
//   node scripts/design-system/tool.mjs check   validate every style against the catalogue, check colour contrast, fail on a stale copy
import { cpSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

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

/** The files a renderer loads, relative to the spec folder. */
function bundle() {
  const styles = readdirSync(join(source, "styles")).filter((f) => f.endsWith(".json")).sort();
  return ["catalog.json", "icons.json", SAMPLES, ...styles.map((f) => join("styles", f))];
}

function sync() {
  writeFileSync(join(source, SAMPLES), samples());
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
const COLOR = /^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/;

/** Text on background pairs the components draw. */
const CONTRAST_PAIRS = [
  ["text", "bg"], ["text", "surface"], ["text", "surfaceSunken"],
  ["textMuted", "bg"], ["textMuted", "surface"], ["textInverse", "surfaceInverse"],
  ["onPrimary", "primary"], ["onAccent", "accent"], ["onAccentSoft", "accentSoft"], ["accentText", "bg"], ["accentText", "surface"],
  ...["success", "warning", "danger", "info"].flatMap((tone) => [
    [`on${tone[0].toUpperCase()}${tone.slice(1)}`, tone],
    [tone, `${tone}Soft`],
  ]),
];
/** What a field's `field` setting fills it with. The placeholder on it is `textMuted`, or on `inverse` a faded `textInverse`. */
const FIELD_FILL = { outlined: "surface", filled: "surfaceSunken", underlined: "bg", inverse: "surfaceInverse" };
const FIELDS = ["textInput", "textArea", "searchField", "select"];
const INVERSE_PLACEHOLDER = 0.7;
const PLACEHOLDER_FAIL = 4.5;
const CONTRAST_FAIL = 3;
const CONTRAST_WARN = 4.5;
/** An `inverse` switch thumb must differ at least this much from each track it sits on. */
const THUMB_FAIL = 1.5;

/** The colour role each word of a `fill` or `color` setting stands for, on the components that may be glass. */
const FILL_ROLE = { bg: "bg", surface: "surface", raised: "surfaceRaised", sunken: "surfaceSunken" };
/** What a glass component is filled with where glass is not drawn, and what is read on it. `styled(key)` looks a setting up. */
const GLASS = {
  tabBar: (styled) => [FILL_ROLE[styled("fill")], [styled("restColor"), { accent: "accentText" }[styled("selectedColor")] ?? styled("selectedColor")]],
  fab: () => ["surfaceRaised", ["text"]],
  topBar: () => ["surfaceSunken", ["text"]],
  miniPlayer: (styled) => [FILL_ROLE[styled("fill")], ["text", "textMuted"]],
  snackbar: () => ["surface", ["text", "accentText"]],
  floatingDock: () => ["surface", ["text"]],
  toolbar: (styled) => [FILL_ROLE[styled("fill")], ["text"]],
  bottomSheet: () => ["surfaceRaised", ["text", "textMuted"]],
  menu: () => ["surfaceRaised", ["text", "textMuted", "danger"]],
  popover: () => ["surfaceRaised", ["text", "textMuted", "accentText"]],
};
GLASS.contextMenu = GLASS.menu;
/** What has to reach 4.5 : 1 on the fallback of glass. */
const GLASS_TEXT = ["text", "textMuted", "accentText"];
/** How much of its own fill a see-through surface keeps where nothing is blurred: README, "Glass". */
const SEE_THROUGH = 0.92;

/** `#RRGGBB` or `#RRGGBBAA` as red, green, blue (0 to 255) and alpha (0 to 1). */
function parseColor(hex) {
  const at = (i) => parseInt(hex.slice(i, i + 2), 16);
  return [at(1), at(3), at(5), hex.length === 9 ? at(7) / 255 : 1];
}

/** `top` drawn over the opaque `under`. */
const composite = (top, under) => [0, 1, 2].map((i) => top[i] * top[3] + under[i] * (1 - top[3])).concat(1);

function luminance(color) {
  const [r, g, b] = color.slice(0, 3).map((c) => {
    const v = c / 255;
    return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

const ratioOf = (one, other) => {
  const a = luminance(one), b = luminance(other);
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
};

/** The least contrast of `foreground` on a see-through `fill`: over the page, and over content in the colour of text. */
function contrastSeenThrough(colors, foreground, fill) {
  const page = composite(parseColor(colors.bg), [255, 255, 255, 1]), [r, g, b] = composite(parseColor(colors[fill]), page);
  return Math.min(...[page, composite(parseColor(colors.text), page)].map((under) => {
    const seen = composite([r, g, b, SEE_THROUGH], under);
    return ratioOf(composite(parseColor(colors[foreground]), seen), seen);
  }));
}

/** WCAG contrast of two roles of one mode, alpha composited over `bg`. `opacity` fades the foreground. */
function contrast(colors, foreground, background, opacity = 1) {
  const base = composite(parseColor(colors.bg), [255, 255, 255, 1]);
  const under = composite(parseColor(colors[background]), base);
  const [r, g, b0, alpha] = parseColor(colors[foreground]);
  return ratioOf(composite([r, g, b0, alpha * opacity], under), under);
}

function check() {
  const errors = [];
  const warnings = [];
  const catalog = read(join(source, "catalog.json"));
  const types = catalog.settingTypes;
  const groups = new Set(catalog.groups.map((g) => g.id));
  const byId = new Map();
  for (const c of catalog.components) {
    if (byId.has(c.id)) errors.push(`catalog: ${c.id} listed twice`);
    byId.set(c.id, c);
    if (!groups.has(c.group)) errors.push(`catalog: ${c.id} has unknown group ${c.group}`);
    if (![1, 2, 3].includes(c.wave)) errors.push(`catalog: ${c.id} has no wave`);
    for (const [key, setting] of Object.entries(c.style ?? {})) {
      const allowed = setting.type ? types[setting.type] : setting.options;
      if (!allowed) errors.push(`catalog: ${c.id}.${key} has neither a known type nor options`);
      else if (!allowed.includes(setting.default)) errors.push(`catalog: ${c.id}.${key} default ${setting.default} is not allowed`);
      if (setting.type === "material" && !GLASS[c.id]) errors.push(`catalog: ${c.id}.${key} may be glass, and tool.mjs does not know what is read on it (GLASS)`);
      for (const [other, values] of Object.entries(setting.needs ?? {})) {
        const known = c.style[other] && (c.style[other].type ? types[c.style[other].type] : c.style[other].options);
        for (const value of known ? values : [undefined]) if (!known?.includes(value)) errors.push(`catalog: ${c.id}.${key} needs ${other} ${value ?? ""}, which is not there`);
      }
    }
  }
  for (const c of catalog.components) if (c.extends && !byId.has(c.extends)) errors.push(`catalog: ${c.id} extends unknown ${c.extends}`);

  /** A component's settings, its parent's included. */
  const settingsOf = (id) => {
    const c = byId.get(id);
    return { ...(c.extends ? settingsOf(c.extends) : {}), ...(c.style ?? {}) };
  };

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
          if (!value) at(`theme ${theme.id} ${mode} lacks ${role}`);
          else if (!COLOR.test(value)) at(`theme ${theme.id} ${mode} ${role} is not a colour: ${value}`);
        }
        for (const role of Object.keys(theme[mode] ?? {})) if (!types.color.includes(role)) at(`theme ${theme.id} ${mode} has unknown role ${role}`);
        for (const [foreground, background] of CONTRAST_PAIRS) {
          if (![foreground, background, "bg"].every((role) => COLOR.test(theme[mode]?.[role] ?? ""))) continue;
          const ratio = contrast(theme[mode], foreground, background);
          // Rounded down, so a ratio just under a limit never prints as the limit.
          const message = `theme ${theme.id} ${mode} ${foreground} on ${background} is ${(Math.floor(ratio * 100) / 100).toFixed(2)}:1`;
          if (ratio < CONTRAST_FAIL) at(`${message}, under ${CONTRAST_FAIL}:1`);
          else if (ratio < CONTRAST_WARN) warnings.push(`${id}: ${message}, under ${CONTRAST_WARN}:1`);
        }
      }
    }
    for (const role of types.text) {
      const t = style.typography?.[role];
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
    // A placeholder has to be read on the fill its own field draws on.
    /** A setting of the style, looked up through `extends`, or its default. */
    const styled = (id, key) => {
      for (let c = byId.get(id); c; c = byId.get(c.extends)) if (style.components?.[c.id]?.[key] !== undefined) return style.components[c.id][key];
      return settingsOf(id)[key].default;
    };
    // Glass. The settings it depends on must allow it, and its fallback is where text is sure to be read, so there it needs the full contrast.
    for (const { id: component } of catalog.components) {
      for (const [key, setting] of Object.entries(settingsOf(component))) {
        if (setting.type !== "material" || styled(component, key) !== "glass") continue;
        for (const [other, values] of Object.entries(setting.needs ?? {})) {
          if (!values.includes(styled(component, other))) at(`${component}.${key} cannot be glass with ${other} ${styled(component, other)}, only with ${values.join(" or ")}`);
        }
        const [fill, roles] = GLASS[component]((name) => styled(component, name));
        for (const theme of style.themes ?? []) for (const mode of ["light", "dark"]) for (const role of new Set(roles)) {
          if (![role, fill, "bg", "text"].every((r) => COLOR.test(theme[mode]?.[r] ?? ""))) continue;
          for (const [ratio, where, least] of [[contrast(theme[mode], role, fill), "its fallback", GLASS_TEXT.includes(role) ? CONTRAST_WARN : CONTRAST_FAIL], [contrastSeenThrough(theme[mode], role, fill), "its see-through fill", CONTRAST_FAIL]]) {
            const message = `theme ${theme.id} ${mode} ${component} is glass, and ${role} on ${where} (${fill}) is ${(Math.floor(ratio * 100) / 100).toFixed(2)}:1`;
            if (ratio < least) at(`${message}, under ${least}:1`);
            else if (ratio < CONTRAST_WARN) warnings.push(`${id}: ${message}, under ${CONTRAST_WARN}:1`);
          }
        }
      }
    }
    // The settings that may take the faintest text colour. It is not in CONTRAST_PAIRS, because a style that never reads it as text may set it lower.
    for (const [component, key, on] of [["sectionHeader", "color", "bg"], ["listItem", "valueColor", "bg"], ["tabBar", "restColor", { ...FILL_ROLE, fade: "bgSubtle" }[styled("tabBar", "fill")]]]) {
      if (styled(component, key) !== "textSubtle") continue;
      for (const theme of style.themes ?? []) for (const mode of ["light", "dark"]) {
        if (!["textSubtle", on, "bg"].every((r) => COLOR.test(theme[mode]?.[r] ?? ""))) continue;
        const ratio = contrast(theme[mode], "textSubtle", on);
        if (ratio < CONTRAST_FAIL) at(`theme ${theme.id} ${mode} ${component}.${key} textSubtle on ${on} is ${(Math.floor(ratio * 100) / 100).toFixed(2)}:1, under ${CONTRAST_FAIL}:1`);
      }
    }
    for (const theme of style.themes ?? []) {
      for (const mode of ["light", "dark"]) {
        const failed = new Map();
        for (const field of FIELDS) {
          const kind = styled(field, "field"), fill = FIELD_FILL[kind], [role, opacity] = kind === "inverse" ? ["textInverse", INVERSE_PLACEHOLDER] : ["textMuted", 1];
          if (![role, fill, "bg"].every((r) => COLOR.test(theme[mode]?.[r] ?? ""))) continue;
          const ratio = contrast(theme[mode], role, fill, opacity);
          if (ratio < PLACEHOLDER_FAIL) {
            const what = `${role}${opacity < 1 ? ` at ${opacity}` : ""} on ${fill} is ${(Math.floor(ratio * 100) / 100).toFixed(2)}:1`;
            failed.set(what, [...(failed.get(what) ?? []), field]);
          }
        }
        for (const [what, fields] of failed) at(`theme ${theme.id} ${mode} placeholder ${what} in ${fields.join(", ")}, under ${PLACEHOLDER_FAIL}:1`);
      }
    }
    // An `inverse` switch thumb is `surfaceInverse` on and off, so it has to stand out from both tracks.
    if (style.components?.switch?.thumbColor === "inverse") {
      const on = style.components.switch.onColor ?? settingsOf("switch").onColor.default;
      for (const theme of style.themes ?? []) {
        for (const mode of ["light", "dark"]) {
          for (const track of [on, "textSubtle"]) {
            if (!["surfaceInverse", track, "bg"].every((role) => COLOR.test(theme[mode]?.[role] ?? ""))) continue;
            const ratio = contrast(theme[mode], "surfaceInverse", track);
            if (ratio < THUMB_FAIL) at(`theme ${theme.id} ${mode} switch thumb (surfaceInverse) on its ${track} track is ${(Math.floor(ratio * 100) / 100).toFixed(2)}:1, under ${THUMB_FAIL}:1; use another onColor or thumbColor`);
          }
        }
      }
    }
  }

  for (const target of targets) {
    if (!existsSync(target)) continue;
    for (const file of bundle()) {
      const copy = join(target, file);
      if (!existsSync(copy) || readFileSync(copy, "utf8") !== readFileSync(join(source, file), "utf8")) {
        errors.push(`stale copy: ${copy.slice(root.length + 1)} (run node scripts/design-system/tool.mjs sync)`);
      }
    }
  }

  if (warnings.length) console.warn(warnings.map((w) => `warning: ${w}`).join("\n"));
  if (errors.length) {
    console.error(errors.join("\n"));
    process.exit(1);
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
