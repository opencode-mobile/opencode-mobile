// What `tool.mjs check` calculates about reading: words on the grounds they can stand on, and words and glyphs on glass.
// README, "Contrast" and "Glass", says the same in words. contrast.test.mjs beside this file tries it.

/** What a small word has to reach, what large text and a glyph have to, and what the line of a control has to. */
export const WORDS = 4.5, GLYPHS = 3, LINES = 3, EDGE = 1.1;
/** Text this large, or this large and bold, is large text: 18 and 14 points. */
const LARGE = 24, LARGE_BOLD = 18.66, BOLD = 700;

/** How much of its own fill a glass surface keeps on each platform: README, the table in "Glass". */
export const STRENGTH = {
  ios: { glyphs: 0.65, words: 0.84, raisedGlyphs: 0.7 },
  web: { glyphs: 0.84, words: 0.84, raisedGlyphs: 0.84 },
  android: { glyphs: 0.92, words: 0.92, raisedGlyphs: 0.92 },
};
/** What can stand on a glass surface: `text` on it as it is, on the wash, and on the wash of what is selected or pressed. Washes in each other come to the strongest of them: `washOver`. */
export const WASH = { "the plain surface": 0, "the wash": 0.06, "what is selected, or pressed": 0.12 };
/** What has to be drawn where there is a wash of `under` already, so that the two come to `wash`. Nothing, when there is as much. */
export const washOver = (under, wash) => Math.max(0, 1 - (1 - wash) / (1 - under));

/** The colour role behind each word of a `fill` or `color` setting, on the components that may be glass. */
const FILL_ROLE = { bg: "bg", surface: "surface", raised: "surfaceRaised", sunken: "surfaceSunken" };
/** What a component that may be glass is filled with, and whether it holds words, glyphs, or now one and now the other: a key of STRENGTH. `fill` is a role, or the name of the setting that picks one. */
export const GLASS = {
  tabBar: { fill: { setting: "fill" }, holds: ["glyphs", "words"] },
  surface: { fill: "surfaceRaised", holds: ["words"] },
  fab: { fill: "surfaceRaised", holds: ["raisedGlyphs", "words"] },
  topBar: { fill: "surfaceSunken", holds: ["glyphs"] },
  miniPlayer: { fill: { setting: "fill" }, holds: ["words"] },
  snackbar: { fill: "surface", holds: ["words"] },
  floatingDock: { fill: "surface", holds: ["glyphs"] },
  toolbar: { fill: { setting: "fill" }, holds: ["glyphs", "words"] },
  bottomSheet: { fill: "surfaceRaised", holds: ["words"] },
  menu: { fill: "surfaceRaised", holds: ["words"] },
  contextMenu: { fill: "surfaceRaised", holds: ["words"] },
  popover: { fill: "surfaceRaised", holds: ["words"] },
};

/** Text on background pairs the components draw in every style, small. */
const PAIRS = [
  ["textInverse", "surfaceInverse"],
  ["onPrimary", "primary"], ["onAccent", "accent"], ["onAccentSoft", "accentSoft"], ["onSelection", "selection"],
  ...["success", "warning", "danger", "info"].flatMap((tone) => [[`on${tone[0].toUpperCase()}${tone.slice(1)}`, tone], [tone === "danger" ? "dangerText" : tone, `${tone}Soft`]]),
];
/** What a page, a card or a panel can be filled with, and so what a component can stand on. */
const GROUNDS = ["bg", "bgSubtle", "bgDeep", "surface", "surfaceQuiet", "surfaceRaised", "surfaceSunken"];
/** The soft fills of a notice and of what is selected. A control on one has its label in `text`. */
const SOFT = ["accentSoft", "successSoft", "warningSoft", "dangerSoft", "infoSoft"];
/** What may stand on a control's own `surfaceSunken`, which stays see-through: README, "A see-through ground". */
const ON_CONTROL = ["text", "textMuted", "accentText"];
/** Words in one of these are drawn wherever a component stands: a caption, a link, a destructive label. */
const ANYWHERE = ["text", "textSoft", "textStrong", "textMuted", "accentText", "link", "dangerText"];
/** The settings that may ask for `textFaint`: glyphs, and nothing a person has to read. README, "The faintest words". */
export const FAINTEST = ["listItem.leadingColor", "listItem.chevronColor", "iconButton.tertiaryColor", "splitPane.handleColor", "slider.defaultMarkColor", "searchField.clearColor"];
/** And the two that put it on a placeholder, which passes only where it is accepted: `faintPlaceholders` measures it. */
export const FAINT_PLACEHOLDER = ["textInput.placeholderColor", "searchField.placeholderColor"];
/** Words that are held at 4.5, as others are, and can be this faint only where that is accepted. */
export const FAINT_WORDS = ["charts.highColor", "treeRow.subtitleColor", "listItem.staleColor"];
/** The strength of the shade under words on a picture: the fill it fades to is the mode's own `bg`. README, "Words on a picture". */
export const SHADE = 0.8;
/** What is left of a `secondary` Icon Button's fill with `secondaryStrength: half`, over any picture. Its glyph is held as a glyph. */
export const HALF = 0.5;
/** The words of a Tag in each tone, for the fills that leave them on the neutral fill or on the ground itself. */
const TAG_TONES = ["accentText", "success", "warning", "dangerText", "info"];
/** README, "A tint of the tone": how strong a tint is where the style does not say. runtime.js has the same number. */
export const TINT = 0.12;
/** The components whose `fill` may be `tint`, and the word each tone draws on it. */
/** A Feature Item has a glyph on its tint and no words, and is held as a glyph. */
const TINTED = ["tag", "inlineNotice"], TINT_WORDS = { accent: "onAccentSoft", success: "success", warning: "warning", danger: "dangerText", info: "info" };
/** The settings that may put a fainter role on words, the setting that says how large those are, and the grounds they can stand on where that is not every one. */
const FAINT = [["sectionHeader", "color", "text"], ["sectionHeader", "detailColor", "quietText"], ["listItem", "valueColor", null], ["pageHeader", "eyebrowColor", "eyebrowText"], ["menu", "subtitleColor", "subtitleText", ["surfaceRaised"]]];

/** Settings that may ask for a colour fainter than `textMuted`, with the grounds the part stands on and what it has to reach. Held for every value a style gives them: for itself, for a platform and in a look. */
const FAINT_BY_SETTING = [
  ["formField", "countColor", ["bg", "surface", "surfaceQuiet"], WORDS], ["featureItem", "bodyColor", ["bg", "surface"], WORDS],
  ...["captionColor", "staleColor"].map((key) => ["listItem", key, ["bg", "surface"], WORDS]), ["listItem", "subtitleColor", ["bg", "surface", "accentSoft"], WORDS],
  ["treeRow", "subtitleColor", ["bg", "surface"], WORDS], ["statTile", "labelColor", ["bg", "surface", "surfaceQuiet"], WORDS], ["selectableCard", "bodyColor", ["surface", "accentSoft"], WORDS],
  ["listItem", "captionMarkColor", ["bg", "surface"], GLYPHS], ["splitPane", "handleColor", ["bg"], GLYPHS],
  ...["markColor", "clearColor"].map((key) => ["searchField", key, "field", GLYPHS]),
  ["treeRow", "chevronColor", ["bg", "surface"], GLYPHS], ["selectableCard", "ringColor", ["bg", "surface"], LINES],
];
/** All values a style gives a setting. */
const valuesOf = (style, styled, component, key) => new Set([styled(component, key), ...Object.values(style.platforms ?? {}).map((own) => own.components?.[component]?.[key]), ...[style, ...Object.values(style.platforms ?? {})].flatMap((own) => Object.values(own.looks?.[component] ?? {}).map((look) => look[key]))]);
/** Every setting `faintWords` holds wherever a style sets it. A drawing of one of their faint values in a style that does not set it says nothing about that style. */
export const HELD_WHERE_SET = [...FAINT_BY_SETTING.map(([component, key]) => `${component}.${key}`), "menu.subtitleColor", "segmentedControl.countColor", "tag.neutralColorSmall", "charts.highColor"];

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

/** The opaque colour of `grounds` in each other, the outermost first: each is laid over `bg`, so the last one is what shows. A `control`'s own fill is laid over that as it is. */
export function stackOf(colors, grounds, control) {
  const page = composite(parseColor(colors.bg), WHITE), ground = composite(parseColor(colors[grounds.at(-1) ?? "bg"]), page);
  return control ? composite(parseColor(colors[control]), ground) : ground;
}
/** WCAG contrast of `role` on what stackOf comes to. */
export const wordOnStack = (colors, role, grounds, control) => { const under = stackOf(colors, grounds, control); return ratioOf(composite(parseColor(colors[role]), under), under); };

/** WCAG contrast of two roles of one mode, alpha composited over `bg`. `opacity` fades the foreground. */
export function contrast(colors, foreground, background, opacity = 1) {
  const under = composite(parseColor(colors[background]), composite(parseColor(colors.bg), WHITE));
  return ratioOf(composite(faded(parseColor(colors[foreground]), opacity), under), under);
}

/** The least contrast of `role` on a glass `fill` that keeps `strength` of itself, with `wash` of `text` over it, whatever is behind: opaque white or opaque black, with no credit for a blur. */
export function contrastOnGlass(colors, fill, strength, wash = 0, role = "text") {
  const own = composite(parseColor(colors[fill]), composite(parseColor(colors.bg), WHITE));
  const [light, dark] = [WHITE, BLACK].map((behind) => {
    const surface = composite(faded(own, strength), behind), ground = composite(faded(parseColor(colors.text), wash), surface), ink = composite(parseColor(colors[role]), ground);
    return { ratio: ratioOf(ink, ground), lighter: luminance(ink) > luminance(ground) };
  });
  return light.lighter === dark.lighter ? Math.min(light.ratio, dark.ratio) : 1; // Lighter than one and darker than the other: something between them is just as light.
}

/** A role a theme may leave out, and the one it then is: `colorFallback` in the catalogue. */
export const FALLBACK = { surfaceQuiet: "surface", borderSoft: "border", borderControl: "borderStrong", dangerText: "danger", bgDeep: "bgSubtle", textSoft: "text", textStrong: "text", textFaint: "textMuted", glyphMuted: "textMuted", surfacePressed: "surfaceSunken", surfaceFloating: "surfaceRaised", glyphFaint: "borderStrong", sliderMark: "border", sliderMarkPassed: "border", link: "accentText", selection: "accent", onSelection: "onAccent" };
/** The same for a typography role: `textFallback` in the catalogue. */
export const TEXT_FALLBACK = { displayLarge: "display", figure: "title", bodyTight: "body", micro: "labelSmall", supporting: "caption" };
/** The roles that only a style with the need for one sets. Left out, one is held as the role it stands for, and not twice. */
const OWN = ["surfaceQuiet", "borderSoft", "bgDeep", "textSoft", "textStrong", "textFaint", "glyphMuted", "surfacePressed", "surfaceFloating", "glyphFaint", "sliderMark", "sliderMarkPassed", "link", "selection", "onSelection"];
const eachMode = function* (style) {
  for (const theme of style.themes ?? []) for (const mode of ["light", "dark"]) {
    const own = theme[mode] ?? {}, colors = { ...Object.fromEntries(Object.entries(FALLBACK).filter(([role]) => !OWN.includes(role)).map(([role, other]) => [role, own[other]])), ...own };
    if (["bg", "surface", "surfaceRaised"].some((other) => colors[other] === colors.surfaceQuiet)) delete colors.surfaceQuiet; // The same ground is not held twice.
    yield [colors, `theme ${theme.id} ${mode}`, { theme: theme.id, mode }];
  }
};
const known = (colors, ...roles) => roles.every((role) => /^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/.test(colors[role] ?? ""));

/** Where words of a style are too faint on something they can stand on, one message each. `styled(component, key)` looks a setting up. */
export function faintWords(style, styled) {
  const found = [];
  const large = (role) => { const t = style.typography?.[role] ?? style.typography?.[TEXT_FALLBACK[role]]; return t && (t.size >= LARGE || (t.size >= LARGE_BOLD && t.weight >= BOLD)); };
  for (const [colors, where] of eachMode(style)) {
    const hold = (what, role, ground, least = WORDS) => {
      if (!known(colors, role, ground, "bg")) return;
      const ratio = contrast(colors, role, ground);
      if (ratio < least) found.push(`${where} ${what}${role} on ${ground} is ${shown(ratio)}:1, under ${least}:1`);
    };
    for (const [role, ground] of PAIRS) hold("", role, ground);
    if (styled("menu", "dangerColor") === "danger") hold("menu.dangerColor ", "danger", "surfaceRaised");
    for (const role of ANYWHERE) for (const ground of GROUNDS) hold("", role, ground);
    for (const ground of GROUNDS) hold("", "textFaint", ground, GLYPHS);
    for (const ground of [...GROUNDS, ...SOFT]) for (const role of SOFT.includes(ground) ? ["text"] : ON_CONTROL) {
      if (!known(colors, role, ground, "surfaceSunken", "bg")) continue;
      const ratio = wordOnStack(colors, role, [ground], "surfaceSunken");
      if (ratio < WORDS) found.push(`${where} ${role} on a control's surfaceSunken on ${ground} is ${shown(ratio)}:1, under ${WORDS}:1`);
    }
    for (const [component, key, text, grounds = GROUNDS] of FAINT) for (const value of valuesOf(style, styled, component, key)) {
      const role = { accent: "accentText" }[value] ?? value;
      if (role === undefined || ANYWHERE.includes(role)) continue;
      for (const ground of grounds) hold(`${component}.${key} `, role, ground, text && large(styled(component, text)) ? GLYPHS : WORDS);
    }
    // A Tag without a soft fill of its tone: its word stands on the neutral fill, or on what the Tag stands on.
    const tag = styled("tag", "fill");
    if (["neutral", "ghost"].includes(tag)) for (const role of TAG_TONES) for (const ground of GROUNDS) {
      if (!known(colors, role, ground, "surfaceSunken", "bg")) continue;
      const ratio = wordOnStack(colors, role, [ground], tag === "neutral" ? "surfaceSunken" : undefined);
      if (ratio < WORDS) found.push(`${where} tag.fill ${tag}: ${role} on ${ground} is ${shown(ratio)}:1, under ${WORDS}:1`);
    }
    for (const component of TINTED) if (styled(component, "fill") === "tint") for (const [tone, role] of Object.entries(TINT_WORDS)) {
      if ((component === "inlineNotice" && tone === "accent") || !known(colors, role, tone, "bg")) continue;
      const strength = style.tint?.[component]?.[tone] ?? TINT;
      // One that is see-through has the colour of its place in it: README, "A tint of the tone".
      for (const place of component === "inlineNotice" && [styled(component, "ground"), ...Object.values(style.platforms ?? {}).map((own) => own.components?.inlineNotice?.ground)].includes("seeThrough") ? ["bg", "surface", "surfaceQuiet", "surfaceRaised"] : ["bg"]) {
        if (!known(colors, place, "bg")) continue;
        const page = composite(parseColor(colors[place]), stackOf(colors, [])), under = composite(faded(parseColor(colors[tone]), strength), page), ratio = ratioOf(composite(parseColor(colors[role]), under), under);
        if (ratio < WORDS) found.push(`${where} ${component}, ${role} on a tint of ${Math.round(strength * 100)}%${place === "bg" ? "" : ` over ${place}`} is ${shown(ratio)}:1, under ${WORDS}:1`);
      }
    }
    for (const role of new Set([styled("charts", "highColor"), ...Object.values(style.platforms ?? {}).map((own) => own.components?.charts?.highColor)])) if (role && role !== "textMuted") for (const ground of ["bg", "surfaceQuiet"]) hold("charts.highColor ", role, ground);
    for (const [component, key, grounds, least] of FAINT_BY_SETTING) for (const role of valuesOf(style, styled, component, key)) {
      // `textFaint` is held as a glyph on every ground above.
      const stands = role === "glyphFaint" && !colors.glyphFaint ? FALLBACK.glyphFaint : role; // One a theme names itself is held on every ground too.
      if (role !== "textSubtle" && stands === role && !(role === "textFaint" && least === WORDS)) continue;
      const field = styled("searchField", "field"), fill = { surface: "surface", bg: "bg", deep: "bgDeep" }[styled("searchField", "fieldFill")] ?? { outlined: "surface", filled: "surfaceSunken", underlined: "bg" }[field];
      for (const ground of grounds !== "field" ? grounds : fill ? [fill] : []) hold(`${component}.${key} `, stands, ground, least);
    }
    if (colors.surfacePressed) hold("", "text", "surfacePressed", ": a pressed tile");
    if (valuesOf(style, styled, "segmentedControl", "countColor").has("textSubtle")) for (const ground of ["surfaceSunken", ...(styled("segmentedControl", "thumbFill") === "bg" ? ["bg"] : where.endsWith(" light") ? ["surfaceRaised"] : [])]) hold("segmentedControl.countColor ", "textSubtle", ground);
    if (valuesOf(style, styled, "tag", "neutralColorSmall").has("textSubtle")) hold("tag.neutralColorSmall ", "textSubtle", styled("tag", "fill") === "tint" ? "surfaceRaised" : "surfaceSunken");
    // The initials of an Avatar with a fill that is made for another role.
    { const pair = { muted: ["text", "borderStrong"], link: ["bg", "link"] }[styled("avatar", "fill")]; if (pair) hold("avatar.fill ", ...pair); }
    // Words on a picture stand on a shade, whatever the picture is.
    if (known(colors, "text", "bg")) {
      const ratio = contrastOnGlass(colors, "bg", SHADE);
      if (ratio < WORDS) found.push(`${where} words on a picture (text on bg at ${SHADE * 100}%) can be ${shown(ratio)}:1, under ${WORDS}:1`);
    }
    if (styled("iconButton", "secondaryStrength") === "half") {
      const fill = { surface: "surface", subtle: "bgSubtle", tonal: "surfaceSunken", inverse: "surfaceInverse" }[styled("iconButton", "secondaryFill")], role = fill === "surfaceInverse" ? "textInverse" : styled("iconButton", "secondaryColor") === "accent" ? "accentText" : "text";
      if (!fill) found.push("iconButton.secondaryStrength cannot be half without a fill");
      else if (known(colors, role, fill, "bg")) { const ratio = contrastOnGlass(colors, fill, HALF, 0, role); if (ratio < GLYPHS) found.push(`${where} iconButton at half strength: ${role} on ${fill} can be ${shown(ratio)}:1, under ${GLYPHS}:1`); }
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
      // Its glyph may have a colour of its own, and a glyph needs less than a word.
      const glyph = component === "tabBar" ? { accent: "accentText", primary: "primary" }[styled(component, "selectedGlyphColor")] : undefined;
      if (glyph) hold("tabBar.selectedGlyphColor ", glyph, ground, GLYPHS);
      const label = `${component}, the selected label, `, indicator = styled(component, "indicator");
      // A neutral pill is `surfaceSunken`, which may be see-through.
      if (indicator === "pill" && soft[1] === "surfaceSunken") for (const under of component === "tabs" ? GROUNDS : [ground]) {
        if (!known(colors, soft[0], under, "surfaceSunken", "bg")) continue;
        const ratio = wordOnStack(colors, soft[0], [under], "surfaceSunken");
        if (ratio < WORDS) found.push(`${where} ${label}${soft[0]} on surfaceSunken on ${under} is ${shown(ratio)}:1, under ${WORDS}:1`);
      } else hold(label, ...({ pill: soft, block: solid }[indicator] ?? [plain, ground]));
    }
  }
  return found;
}

/** What a field with this `field` is filled with, and with this `fieldFill` in place of `auto`. An `underlined` one has no fill. */
const FIELD_FILL = { outlined: "surface", filled: "surfaceSunken", inverse: "surfaceInverse" }, OTHER_FILL = { surface: "surface", bg: "bg", deep: "bgDeep" };
/** How strong the placeholder of an `inverse` field is, in `textInverse`. */
const INVERSE_PLACEHOLDER = 0.7;
/** The fields that show a placeholder, or a value nobody has chosen yet, and the variant of one that is filled whatever its `field` is. */
const FIELDS = [["textInput"], ["textArea"], ["fieldGroup"], ["select"], ["inputChips", "textInput"], ["searchField"], ["searchField, quiet", "searchField", "filled"]];

/** Where a placeholder is too faint on the fill its field really has, over a ground the field can stand on, one message each: README, "Contrast". */
export function faintPlaceholders(style, styled) {
  const found = new Map();
  for (const [own, where] of eachMode(style)) {
    const colors = { bgDeep: own.bgSubtle, textFaint: own.textMuted, ...own };
    for (const [name, id = name, as] of FIELDS) {
      const field = as ?? styled(id, "field"), fill = (!["underlined", "inverse"].includes(field) && OTHER_FILL[styled(name === "inputChips" ? name : id, "fieldFill")]) || FIELD_FILL[field], role = field === "inverse" ? "textInverse" : styled(id, "placeholderColor");
      // Through an opaque fill no ground shows, so one says it for all.
      const opaque = fill && known(colors, fill) && parseColor(colors[fill])[3] === 1;
      for (const ground of opaque ? ["bg"] : GROUNDS) {
        if (!known(colors, role, fill ?? "bg", ground, "bg")) continue;
        const under = stackOf(colors, [ground], fill), ratio = ratioOf(composite(faded(parseColor(colors[role]), field === "inverse" ? INVERSE_PLACEHOLDER : 1), under), under);
        if (ratio >= WORDS) continue;
        const what = `${where} placeholder ${role} ${fill ? `on ${fill} ` : ""}${opaque ? "" : `on ${ground} `}is ${shown(ratio)}:1, under ${WORDS}:1, in `;
        found.set(what, [...(found.get(what) ?? []), name]);
      }
    }
  }
  return [...found].map(([what, names]) => what + names.join(" and "));
}

/** Why a `surface` Floating Action Button would have no edge against the page, one message each: README, "Floating Action Button". */
export function edgelessButton(style, styled) {
  if (styled("fab", "surfaceStroke") === "none") return styled("fab", "elevation") === "none" ? ["fab.surfaceStroke cannot be none with elevation none: a `surface` button would have no edge on the page"] : [];
  return [...eachMode(style)].filter(([colors]) => known(colors, "border", "surfaceRaised", "bg")).flatMap(([colors, where]) => {
    const page = stackOf(colors, []), ratio = ratioOf(composite(parseColor(colors.border), stackOf(colors, ["surfaceRaised"])), page);
    return ratio < EDGE ? [`${where} fab, the edge of a surface button, border on bg is ${shown(ratio)}:1, under ${EDGE}:1`] : [];
  });
}

/** Where the line, or the shape, that alone shows a control or its state is too faint, one message each: README, "Lines and shapes". */
export function faintLines(style, styled) {
  const found = [];
  for (const [colors, where] of eachMode(style)) {
    const hold = (what, role, ground, why = "") => {
      if (!known(colors, role, ground, "surface", "bg")) return;
      const under = stackOf(colors, [ground]), ratio = ratioOf(composite(parseColor(colors[role]), stackOf(colors, ["surface"])), under);
      if (ratio < LINES) found.push(`${where} ${what}${role} on ${ground} is ${shown(ratio)}:1, under ${LINES}:1${why}`);
    };
    for (const ground of GROUNDS) {
      hold("", "borderControl", ground, ": the line of an empty control");
      if (colors.glyphMuted) hold("", "glyphMuted", ground, ": a glyph at rest");
      if (colors.glyphFaint) hold("", "glyphFaint", ground, ": the ring of a choice that is not chosen, a chevron");
      // With a check mark in it a box says so by the mark, which is held on its fill.
      const ink = (id) => ({ accent: "accentText" }[styled(id, "onColor")] ?? styled(id, "onColor"));
      if (styled("checkbox", "mark") === "fill") hold("checkbox, checked, ", ink("checkbox"), ground);
      hold("radioGroup, chosen, ", styled("radioGroup", "mark") === "fill" ? styled("radioGroup", "onColor") : ink("radioGroup"), ground);
      for (const id of ["textInput", "textArea", "select", "fieldGroup"]) if (styled(id, "focusColor") === "accent") { hold("the line of a field in use, ", "accent", ground); break; }
      // A digit typed is told from one that is not by the disc alone.
      if (styled("codeInput", "field") === "dots") hold("codeInput, a dot that is filled, ", styled("codeInput", "dotColor"), ground);
    }
    if (styled("switch", "thumbColor") !== "inverse" && known(colors, "bg", "textSubtle")) {
      const ratio = contrast(colors, "bg", "textSubtle");
      if (ratio < LINES) found.push(`${where} switch, off, its thumb (bg) on textSubtle is ${shown(ratio)}:1, under ${LINES}:1`);
    }
  }
  return found;
}

/** The roles `component` may be filled with while it is glass. An author can pick another than the style did, so all of them count. `settings` are the component's, from the catalogue. */
function fillsOf(component, settings) {
  const { fill } = GLASS[component];
  if (typeof fill === "string") return [fill];
  const needs = Object.values(settings).find((s) => s.type === "material").needs ?? {};
  return settings[fill.setting].options.filter((value) => (needs[fill.setting] ?? [value]).includes(value)).map((value) => FILL_ROLE[value]);
}

/** Where `component` could not be read as glass with one of its fills, on one platform or more: one entry each. */
export function unreadableGlass(style, component, settings) {
  const found = [];
  for (const [colors, where, at] of eachMode(style)) for (const role of fillsOf(component, settings)) {
    if (!known(colors, "text", role, "bg")) continue;
    for (const [platform, strength] of Object.entries(STRENGTH)) for (const what of GLASS[component].holds) for (const [on, wash] of Object.entries(WASH)) {
      const least = what === "words" ? WORDS : GLYPHS, ratio = contrastOnGlass(colors, role, strength[what], wash);
      if (ratio < least) found.push({ ...at, platform, where, message: `${where} ${component} cannot be glass on ${platform}: ${what === "words" ? what : "glyphs"} in text on ${on} (${role} at ${Math.round(strength[what] * 100)}%) can be ${shown(ratio)}:1, under ${least}:1` });
    }
  }
  return found;
}

/**
 * Where glass is refused, because `text` on it could be too faint: `{ style: { theme: { mode: { component: [platforms] } } } }`, with only what is refused.
 * Every component that may be glass is tried as if the style set it, with each fill that glass allows it.
 */
export function refusedGlass(styles, catalog) {
  const byId = new Map(catalog.components.map((c) => [c.id, c])), refused = {};
  const settingsOf = (id) => ({ ...(byId.get(id).extends ? settingsOf(byId.get(id).extends) : {}), ...byId.get(id).style });
  for (const style of styles) for (const component of Object.keys(GLASS)) for (const { theme, mode, platform } of unreadableGlass(style, component, settingsOf(component))) {
    const list = (((refused[style.id] ??= {})[theme] ??= {})[mode] ??= {})[component] ??= [];
    if (!list.includes(platform)) list.push(platform);
  }
  return refused;
}

/** The one style that may keep a colour that is too faint, because a shipped app draws it: README, "Accepted exceptions". */
export const ACCEPTS = "opencode";
const AT = /^theme (\S+ \S+) (.+) is ([\d.]+):1, (under .+)$/;
/**
 * Holds the messages of a style against what `accepted.json` records for it: `{ left, taken, errors }`. An exception is one pair in one theme and mode with the
 * ratio it was accepted at. One that is not met any more is an error, so a colour that changes is looked at again.
 */
export function accept(id, messages, records = {}) {
  const errors = Object.keys(records).filter((other) => other !== ACCEPTS).map((other) => `accepted.json: ${other} cannot have exceptions, only ${ACCEPTS} can`);
  const open = new Map(), taken = [];
  for (const { pair, limit, why, at } of id === ACCEPTS ? records[id] ?? [] : []) {
    if (!why) errors.push(`accepted.json: ${pair} does not say why`);
    for (const [where, ratio] of Object.entries(at)) {
      const message = `theme ${where} ${pair} is ${ratio}:1, ${limit}`;
      if (open.has(message)) errors.push(`accepted.json: twice: ${message}`);
      open.set(message, why);
    }
  }
  const left = messages.filter((message) => {
    if (!open.has(message)) return true;
    taken.push({ message, why: open.get(message) });
    open.delete(message);
    return false;
  });
  errors.push(...[...open.keys()].map((message) => `accepted.json: not so any more, take it out or look at it again: ${message}`));
  return { left, taken, errors };
}
/** The records for `messages`, for whoever writes accepted.json: one for each pair and limit. `why(pair)` says why. */
export function recordsOf(messages, why) {
  const found = new Map();
  for (const message of messages) {
    const [, where, pair, ratio, limit] = message.match(AT) ?? [];
    if (!pair) throw new Error(`Cannot be accepted: ${message}`);
    const key = `${pair}|${limit}`;
    if (!found.has(key)) found.set(key, { pair, limit, why: why(pair), at: {} });
    found.get(key).at[where] = ratio;
  }
  return [...found.values()];
}
