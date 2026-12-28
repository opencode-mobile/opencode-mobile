// What `tool.mjs check` calculates about reading: words on the grounds they can stand on, and words and glyphs on glass.
// README, "Contrast" and "Glass", says the same in words. contrast.test.mjs beside this file tries it.

/** What a small word has to reach, and what large text and a glyph have to. */
export const WORDS = 4.5, GLYPHS = 3;
/** Text this large, or this large and bold, is large text: 18 and 14 points. */
const LARGE = 24, LARGE_BOLD = 18.66, BOLD = 700;

/** How much of its own fill a glass surface keeps on each platform: README, the table in "Glass". */
export const STRENGTH = {
  ios: { glyphs: 0.65, words: 0.84 },
  web: { glyphs: 0.84, words: 0.84 },
  android: { glyphs: 0.92, words: 0.92 },
};
/** What can stand on a glass surface: `text` on it as it is, on the wash, and on the wash of what is selected. */
const WASH = { "the plain surface": 0, "the wash": 0.06, "what is selected": 0.12 };

/** The colour role behind each word of a `fill` or `color` setting, on the components that may be glass. */
const FILL_ROLE = { bg: "bg", surface: "surface", raised: "surfaceRaised", sunken: "surfaceSunken" };
/** What a component that may be glass is filled with, and whether it holds words, glyphs, or now one and now the other. `styled(key)` looks a setting up. `plain`: nothing with a fill of its own stands on it. */
export const GLASS = {
  tabBar: { fill: (styled) => FILL_ROLE[styled("fill")], holds: ["glyphs", "words"] },
  fab: { fill: () => "surfaceRaised", holds: ["glyphs", "words"], plain: true },
  topBar: { fill: () => "surfaceSunken", holds: ["glyphs"] },
  miniPlayer: { fill: (styled) => FILL_ROLE[styled("fill")], holds: ["words"] },
  snackbar: { fill: () => "surface", holds: ["words"] },
  floatingDock: { fill: () => "surface", holds: ["glyphs"] },
  toolbar: { fill: (styled) => FILL_ROLE[styled("fill")], holds: ["glyphs", "words"] },
  bottomSheet: { fill: () => "surfaceRaised", holds: ["words"] },
  menu: { fill: () => "surfaceRaised", holds: ["words"] },
  contextMenu: { fill: () => "surfaceRaised", holds: ["words"] },
  popover: { fill: () => "surfaceRaised", holds: ["words"] },
};

/** Text on background pairs the components draw in every style, small. */
const PAIRS = [
  ["textInverse", "surfaceInverse"],
  ["onPrimary", "primary"], ["onAccent", "accent"], ["onAccentSoft", "accentSoft"],
  ...["success", "warning", "danger", "info"].flatMap((tone) => [[`on${tone[0].toUpperCase()}${tone.slice(1)}`, tone], [tone === "danger" ? "dangerText" : tone, `${tone}Soft`]]),
];
/** What a page, a card or a panel can be filled with, and so what a component can stand on. */
const GROUNDS = ["bg", "bgSubtle", "surface", "surfaceRaised", "surfaceSunken"];
/** Words in one of these are drawn wherever a component stands: a caption, a link, a destructive label. */
const ANYWHERE = ["text", "textMuted", "accentText", "dangerText"];
/** The settings that may put a fainter role on words, and the setting that says how large those are. */
const FAINT = [["sectionHeader", "color", "text"], ["listItem", "valueColor", null], ["pageHeader", "eyebrowColor", "eyebrowText"]];

/** `#RRGGBB` or `#RRGGBBAA` as red, green, blue (0 to 255) and alpha (0 to 1). */
export function parseColor(hex) {
  const at = (i) => parseInt(hex.slice(i, i + 2), 16);
  return [at(1), at(3), at(5), hex.length === 9 ? at(7) / 255 : 1];
}
/** `top` drawn over the opaque `under`. */
export const composite = (top, under) => [0, 1, 2].map((i) => top[i] * top[3] + under[i] * (1 - top[3])).concat(1);
function luminance(color) {
  const [r, g, b] = color.slice(0, 3).map((c) => {
    const v = c / 255;
    return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}
export const ratioOf = (one, other) => {
  const a = luminance(one), b = luminance(other);
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
};
/** Rounded down, so a ratio just under a limit never prints as the limit. */
export const shown = (ratio) => (Math.floor(ratio * 100) / 100).toFixed(2);

const WHITE = [255, 255, 255, 1], BLACK = [0, 0, 0, 1];
const faded = (color, opacity) => [color[0], color[1], color[2], color[3] * opacity];

/** WCAG contrast of two roles of one mode, alpha composited over `bg`. `opacity` fades the foreground. */
export function contrast(colors, foreground, background, opacity = 1) {
  const under = composite(parseColor(colors[background]), composite(parseColor(colors.bg), WHITE));
  return ratioOf(composite(faded(parseColor(colors[foreground]), opacity), under), under);
}

/** The least contrast of `role` on a glass `fill` that keeps `strength` of itself, with `wash` of `text` over it, whatever is behind: opaque white or opaque black, with no credit for a blur. */
export function contrastOnGlass(colors, fill, strength, wash = 0, role = "text") {
  const own = composite(parseColor(colors[fill]), composite(parseColor(colors.bg), WHITE));
  return Math.min(...[WHITE, BLACK].map((behind) => {
    const surface = composite(faded(own, strength), behind), ground = composite(faded(parseColor(colors.text), wash), surface);
    return ratioOf(composite(parseColor(colors[role]), ground), ground);
  }));
}

/** A role a theme may leave out, and the one it then is: `colorFallback` in the catalogue. */
export const FALLBACK = { dangerText: "danger" };
const eachMode = function* (style) {
  for (const theme of style.themes ?? []) for (const mode of ["light", "dark"]) {
    const own = theme[mode] ?? {}, colors = { ...Object.fromEntries(Object.entries(FALLBACK).map(([role, other]) => [role, own[other]])), ...own };
    yield [colors, `theme ${theme.id} ${mode}`, { theme: theme.id, mode }];
  }
};
const known = (colors, ...roles) => roles.every((role) => /^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/.test(colors[role] ?? ""));

/** Where words of a style are too faint on something they can stand on, one message each. `styled(component, key)` looks a setting up. */
export function faintWords(style, styled) {
  const found = [];
  const large = (role) => { const t = style.typography?.[role]; return t && (t.size >= LARGE || (t.size >= LARGE_BOLD && t.weight >= BOLD)); };
  for (const [colors, where] of eachMode(style)) {
    const hold = (what, role, ground, least = WORDS) => {
      if (!known(colors, role, ground, "bg")) return;
      const ratio = contrast(colors, role, ground);
      if (ratio < least) found.push(`${where} ${what}${role} on ${ground} is ${shown(ratio)}:1, under ${least}:1`);
    };
    for (const [role, ground] of PAIRS) hold("", role, ground);
    for (const role of ANYWHERE) for (const ground of GROUNDS) hold("", role, ground);
    for (const [component, key, text] of FAINT) {
      const role = { accent: "accentText" }[styled(component, key)] ?? styled(component, key);
      if (ANYWHERE.includes(role)) continue;
      for (const ground of GROUNDS) hold(`${component}.${key} `, role, ground, text && large(styled(component, text)) ? GLYPHS : WORDS);
    }
    // What is selected stands on its indicator. A Tab Bar and a Navigation Rail bring their own ground, Tabs stand on the page.
    for (const component of ["tabBar", "navigationRail", "tabs"]) {
      const ground = component === "tabs" ? "bg" : { ...FILL_ROLE, bgSubtle: "bgSubtle", fade: "bgSubtle" }[styled(component, "fill")];
      if (component !== "tabs") hold(`${component}.restColor `, styled(component, "restColor"), ground);
      const [plain, soft, solid] = {
        accent: ["accentText", ["onAccentSoft", "accentSoft"], ["onAccent", "accent"]],
        primary: ["primary", ["primary", "surfaceSunken"], ["onPrimary", "primary"]],
        text: ["text", ["text", "surfaceSunken"], ["textInverse", "surfaceInverse"]],
      }[styled(component, "selectedColor")];
      hold(`${component}, the selected label, `, ...({ pill: soft, block: solid }[styled(component, "indicator")] ?? [plain, ground]));
    }
  }
  return found;
}

/** Where `component` could not be read as glass, on one platform or more: one entry each. */
export function unreadableGlass(style, component, styled) {
  const found = [], { fill, holds, plain } = GLASS[component], role = fill((key) => styled(component, key));
  for (const [colors, where, at] of eachMode(style)) {
    if (!role || !known(colors, "text", role, "bg")) continue;
    for (const [platform, strength] of Object.entries(STRENGTH)) for (const what of holds) for (const [on, wash] of Object.entries(WASH)) {
      if (plain && wash) continue;
      const least = what === "words" ? WORDS : GLYPHS, ratio = contrastOnGlass(colors, role, strength[what], wash);
      if (ratio < least) found.push({ ...at, platform, where, message: `${where} ${component} cannot be glass on ${platform}: ${what} in text on ${on} (${role} at ${Math.round(strength[what] * 100)}%) can be ${shown(ratio)}:1, under ${least}:1` });
    }
  }
  return found;
}

/**
 * Where glass is refused, because `text` on it could be too faint: `{ style: { theme: { mode: { component: [platforms] } } } }`, with only what is refused.
 * Every component that may be glass is tried as if the style set it, with the style's own settings, or the first `needs` allows where they do not fit.
 */
export function refusedGlass(styles, catalog) {
  const byId = new Map(catalog.components.map((c) => [c.id, c])), refused = {};
  const settingsOf = (id) => ({ ...(byId.get(id).extends ? settingsOf(byId.get(id).extends) : {}), ...byId.get(id).style });
  for (const style of styles) for (const component of Object.keys(GLASS)) {
    const needs = Object.values(settingsOf(component)).find((s) => s.type === "material").needs ?? {};
    const styled = (id, key) => {
      let value;
      for (let c = byId.get(id); c && value === undefined; c = byId.get(c.extends)) value = style.components?.[c.id]?.[key];
      value ??= settingsOf(id)[key].default;
      return !needs[key] || needs[key].includes(value) ? value : needs[key][0];
    };
    for (const { theme, mode, platform } of unreadableGlass(style, component, styled)) {
      const list = (((refused[style.id] ??= {})[theme] ??= {})[mode] ??= {})[component] ??= [];
      if (!list.includes(platform)) list.push(platform);
    }
  }
  return refused;
}
