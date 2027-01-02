// The style runtime: registry, setting resolution, CSS variables and the helpers every component draws with.
// Components never read the spec themselves; they get a ctx bound to one style, theme and mode.
(() => {
  if (!window.DS_SPEC) { const page = window.document?.getElementById("library"); if (page) page.textContent = "The design system did not load. Is shared/design-system readable, and is its JSON valid?"; throw new Error("No DS_SPEC: assets/design-system.js did not load"); }
  const { catalog, icons, manifest, styles, samples, glass: { refused } } = window.DS_SPEC;
  // A role a theme leaves out is the one the catalogue names for it.
  for (const { themes } of styles) for (const theme of themes) for (const mode of ["light", "dark"]) for (const [role, other] of Object.entries(catalog.colorFallback)) theme[mode][role] ??= theme[mode][other];
  for (const { typography } of styles) for (const [role, other] of Object.entries(catalog.textFallback)) typography[role] ??= typography[other];
  const byId = new Map(catalog.components.map((c) => [c.id, c]));
  const glyphs = new Map(icons.glyphs.map((g) => [g.id, g]));
  const SCALES = { radius: "shape", space: "spacing", size: "size", stroke: "stroke" };
  const FAMILIES = {
    sans: "system-ui, sans-serif",
    serif: "ui-serif, Georgia, serif",
    mono: "ui-monospace, SFMono-Regular, Menlo, Consolas, monospace",
    // Chrome has no ui-rounded. Arial Rounded comes before Hiragino because it has the bold weight rounded roles use.
    rounded: 'ui-rounded, "SF Pro Rounded", "Arial Rounded MT Bold", "Hiragino Maru Gothic ProN", system-ui, sans-serif',
  };
  const TRACKS = { slim: 4, regular: 8, chunky: 14 };
  /** Sizes that are the library's own, the same in every style. README, "Words that mean the same everywhere". `--ds-units-<n>` in CSS. */
  const UNITS = [6, 10, 12, 14, 16, 20, 24, 32, 64, 80, 88];
  const SMALL_THUMB = 14, HALO = 8, RING_TURN = 1100, DISPLAY_CORNER = 55; // The last one is for a display whose corners nothing tells.
  /** README, "Words on a picture". */
  const SHADE = 0.8;
  const FLAT_SINK_OVERLAY = 0.12;
  /** How much of its own fill a glass surface keeps, and how far it blurs what is behind it. */
  const GLASS_FILL = 0.84, GLASS_BLUR = 20;
  /** The washes on glass: a neutral fill, what is selected or pressed, and what that adds where there is a neutral one already, so that the two come to the stronger. README, "Washes do not add up". */
  const WASH = 0.06, WASH_MOST = 0.12, WASH_REST = 1 - (1 - WASH_MOST) / (1 - WASH);

  const esc = (s) => String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const kebab = (s) => s.replace(/[A-Z]/g, (c) => "-" + c.toLowerCase());
  // Values go inside a double-quoted style attribute, so font names use single quotes.
  const css = (vars) => Object.entries(vars).map(([k, v]) => `${k}:${String(v).replaceAll('"', "'")}`).join(";");
  /** The paths a solid glyph fills, as one shape. Each starts from the origin, so a relative first move stays its own. */
  const solidPath = (glyph) => glyph.filled.map((i) => glyph.paths[i]).map((d) => (d.startsWith("m") ? `M0 0${d}` : d)).join("");
  const color = (role) => `var(--ds-color-${role})`;
  /** The roles that colour words and glyphs and give way to `text` on glass. A component names them as --ds-ink-*, and what it paints as --ds-color-*. */
  const INKS = ["textSoft", "textMuted", "textSubtle", "textFaint", "glyphMuted", "glyphFaint", "link", "accentText", "dangerText", "success", "warning", "info", "primary"];
  const ink = (role) => `var(--ds-ink-${role})`;
  /** README, "What is drawn on glass": the role that a "word", a "glyph" or a "glyphWithWord", one of an action beside its word, has there for `role`. */
  const onGlass = (role, kind) => (kind === "glyphWithWord" && role === "dangerText" ? "dangerText" : "text");
  /** A #RRGGBB or #RRGGBBAA colour with its alpha multiplied by `opacity`. */
  const fade = (hex, opacity) => {
    const [r, g, b, a = 255] = hex.slice(1).match(/../g).map((x) => parseInt(x, 16));
    return `rgba(${r}, ${g}, ${b}, ${+((a / 255) * opacity).toFixed(4)})`;
  };
  /** `hex` laid over the opaque `under`, as #RRGGBB. */
  const over = (hex, under) => {
    const [t, u] = [hex, under].map((x) => x.slice(1).match(/../g).map((v) => parseInt(v, 16))), a = (t[3] ?? 255) / 255;
    return `#${[0, 1, 2].map((i) => Math.round(t[i] * a + u[i] * (1 - a)).toString(16).padStart(2, "0")).join("")}`;
  };

  /** A sample document of samples/markdown.json. Only what draws it fails when it is not there. */
  const sampleDocument = (name) => { const found = samples?.[name]?.document; if (!found) throw new Error(`The spec that was served has no sample "${name}". The server may be older than these pages: restart it, or build again.`); return found; };

  /** `props`, and from the component's sample what they leave out. That is read only where it is used, since one that is missing throws. */
  const withSample = (def, props = {}) => ({ ...Object.fromEntries(Object.keys(def.sample ?? {}).filter((key) => !(key in props)).map((key) => [key, def.sample[key]])), ...props });

  /* ---------- Registry ---------- */
  const components = new Map(), renderers = new Map(), screens = new Map();
  /** Register a component. `id` is a catalogue id. Fields: README.md, "Add a component". */
  function define(def) {
    if (!byId.has(def.id)) throw new Error(`Not in the catalogue: ${def.id}`);
    if (components.has(def.id)) throw new Error(`Defined twice: ${def.id}`);
    for (const { key } of def.settings ?? []) if (!byId.get(def.id).style[key]) throw new Error(`${def.id} has no setting ${key}`);
    components.set(def.id, def);
  }
  /** Register custom drawing for a style's `renderer` key: draw({ props, settings, ctx }) returns HTML. */
  const defineRenderer = (key, draw) => { renderers.set(key, draw); };
  /** Register a sample screen: { id, title, summary, render(ctx) }. */
  const defineScreen = (def) => {
    if (screens.has(def.id)) throw new Error(`The screen ${def.id} is defined twice`);
    screens.set(def.id, def);
  };

  /** Register a glyph of the app's own, before anything is drawn: README, "A glyph of the app's own". `glyph` has what icons.json holds for one, and `shape: true` when its paths are areas to fill. */
  const defineGlyph = (id, glyph) => {
    if (!/^app\.[a-z]\w*$/.test(id)) throw new Error(`An app's own glyph is called app.<name>, not ${id}`);
    if (!glyph?.paths?.length) throw new Error(`The glyph ${id} has no paths`);
    if (glyph.solid && !glyph.filled?.length) throw new Error(`The glyph ${id} is solid but does not say in \`filled\` which paths are`);
    glyphs.set(id, { id, ...glyph });
  };

  /* ---------- Settings ---------- */
  const lineage = (id) => { const c = byId.get(id); return c.extends ? [c, ...lineage(c.extends)] : [c]; };
  /** The looks a style defines for a component, its parent's included, as [name, { key: value }]: the common ones in the catalogue's order, then the style's own. README, "Named looks". */
  const looksOf = (style, id) => {
    const line = lineage(id), found = new Map();
    for (const c of line.toReversed()) for (const [name, values] of Object.entries(style.looks?.[c.id] ?? {})) found.set(name, { ...found.get(name), ...values });
    const common = commonLooks(id), at = (name) => (common.includes(name) ? common.indexOf(name) : common.length);
    return [...found].sort(([a], [b]) => at(a) - at(b));
  };
  /** The common names of a component's looks. Empty when it takes none. */
  const commonLooks = (id) => lineage(id).find((c) => c.looks)?.looks ?? [];
  /** Every setting of a component, its parent's included: { key: { value, from, spec } }, with the values of the look `named`. Order: README, "Component settings". */
  function resolveSettings(style, id, named) {
    const line = lineage(id), out = {}, worn = named ? new Map(looksOf(style, id)).get(named) : undefined;
    for (const key of new Set(line.flatMap((c) => Object.keys(c.style)))) {
      const styled = line.find((c) => style.components[c.id]?.[key] !== undefined);
      const owner = line.find((c) => c.style[key]);
      out[key] = {
        value: styled ? style.components[styled.id][key] : owner.style[key].default,
        from: styled ? (styled.id === id ? "style" : `style, ${styled.id}`) : owner.id === id ? "default" : `default, ${owner.id}`,
        spec: owner.style[key],
        ...(worn && key in worn ? { value: worn[key], from: `look, ${named}` } : {}),
      };
    }
    return out;
  }
  const rendererKey = (style, id) => lineage(id).map((c) => style.components[c.id]?.renderer).find(Boolean);

  /* ---------- Glass ---------- */
  /** Whether every setting that `spec.needs` names has one of the values it works with. `values` are a component's settings, as words. */
  const works = (spec, values) => Object.entries(spec.needs ?? {}).every(([key, allowed]) => allowed.includes(values[key]));
  /**
   * README, "When it is drawn": whether a surface is glass or its fallback. `material` is the setting's value, `fits` says that the other settings
   * and the placement allow it, `inside` that it stands in another glass surface, `refused` that it could not be read in this theme, `less` that
   * the person asked for less transparency or more contrast, `able` that this browser can draw it.
   */
  const drawsGlass = ({ material, fits, inside, refused, less, able }) => material === "glass" && fits && !inside && !refused && !less && able;
  const LESS = ["(prefers-reduced-transparency: reduce)", "(prefers-contrast: more)", "(forced-colors: active)"].join(", ");
  /** The query a page listens to, to draw again when the person's wish changes. Without a page, as in the checks, there is none. */
  const lessGlass = window.matchMedia?.(LESS);
  const canBlur = () => !window.CSS?.supports || CSS.supports("backdrop-filter", "blur(1px)");

  /** Specimen rows for a component's `settings`: an item for each value, whatever the style picks. `with` sets others it depends on. `note` tells two rows of one setting apart. */
  const settingRows = (id) => (components.get(id).settings ?? []).map(({ key, note, values, props = {}, make, with: others }) => ({
    title: `setting: ${key}${note ? `, ${note}` : ""}`,
    items: (values ?? byId.get(id).style[key].options ?? catalog.settingTypes[byId.get(id).style[key].type]).map((value) => ({ label: value, ...(make ? { make } : { props }), settings: { ...others, [key]: value } })),
  }));

  /** What the settings table says a resolved setting comes to, as HTML, and which values it takes. A word, such as `glass`, has nothing behind it. */
  function tokenValue(ctx, { value, spec }) {
    if (spec.type === "color") return `<i class="lib-dot" style="background:${ctx.colors[value]}"></i> ${ctx.colors[value]}`;
    if (spec.type === "text") { const t = ctx.style.typography[value]; return `${t.family} ${t.size}/${t.lineHeight}, ${t.weight}`; }
    if (spec.type === "elevation") { const e = ctx.style.elevation[value]; return e.opacity ? `${e.x} ${e.y} blur ${e.blur}, ${e.opacity}` : "no shadow"; }
    return SCALES[spec.type] ? `${ctx.style[SCALES[spec.type]][value]}` : "";
  }
  const accepts = ({ spec }) => (spec.type && spec.type !== "material" ? `${spec.type} step` : (spec.options ?? catalog.settingTypes.material).join(", "));

  /* ---------- CSS variables ---------- */
  /** README, "Sizes between two steps": the variables of one component's sizes. Words take their line and tracking from between the same two roles. A look's sizes stand under its name and are skipped here. */
  function betweenVars(style, id, sizes = {}) {
    const v = sizes.pressSpring ? { [`--ds-move-${id}-press`]: moveCSS({ spring: sizes.pressSpring, damping: sizes.pressDamping }) } : {}, at = (n) => `calc(${n / 16}rem * var(--ds-text-scale, 1))`;
    for (const [key, units] of Object.entries(sizes)) {
      if (typeof units === "object") continue;
      const [from, to] = byId.get(id).between[key].map((end) => style.typography[end]);
      if (!from) { v[`--ds-${id}-${key}`] = ["slide", "fill", "hold", "time"].includes(key) ? `${units}ms` : ["wash", "accentOff", "pressFade", "disabled", "fade", "dimmed", "pressScale", "shadowStrength", "selectedWash", "selectedLine", "quietWash", "staleWash", "highlight", "highlightDisabled", "popStrength", "resist", "flingAt", "dragSlope", "glassGroundDisabled", "scrim", "pressSpring", "pressDamping", "pressStrength", "pop", "edge", "ground", "glassGround", "actionGlassGround", "actionDisabled", "tallestShare"].includes(key) ? units : `${units}px`; if (id === "slider" && key === "thumb" && units < SMALL_THUMB) v["--ds-slider-gap"] = "0px"; continue; }
      const part = (units - from.size) / (to.size - from.size), mix = (name) => +(from[name] + (to[name] - from[name]) * part).toFixed(4);
      Object.assign(v, { [`--ds-${id}-${key}`]: `${from.weight} ${at(units)}/${at(mix("lineHeight"))} ${FAMILIES[from.family]}`, [`--ds-${id}-${key}-tracking`]: `${mix("tracking")}em`, [`--ds-${id}-${key}-glyph`]: `${Math.round(12 * units / from.size)}px` });
    }
    return v;
  }
  const CURVES = { out: "cubic-bezier(0, 0, 0.58, 1)", inOut: "cubic-bezier(0.42, 0, 0.58, 1)", standard: "cubic-bezier(0.4, 0, 0.2, 1)", accelerate: "cubic-bezier(0.4, 0, 1, 1)" };
  /** One of a style's `moves` as a time and a curve in CSS. A spring is followed until it stays within a thousandth of its end. */
  function moveCSS({ ms, curve, spring, damping, after = 0 }) {
    const wait = after ? ` ${after}ms` : "";
    if (!spring) return ms ? `${ms}ms ${CURVES[curve]}${wait}` : "0s";
    const key = `${spring} ${damping}`;
    if (!springs.has(key)) springs.set(key, springCSS(spring, damping));
    return springs.get(key) + wait;
  }
  const springs = new Map();
  function springCSS(spring, damping) {
    const { PI, sqrt, exp, cos, sin, abs, round } = Math;
    const turn = (2 * PI) / spring, swing = turn * sqrt(1 - damping ** 2);
    const at = (t) => 1 - exp(-damping * turn * t) * (swing ? cos(swing * t) + ((damping * turn) / swing) * sin(swing * t) : 1 + turn * t);
    let end = spring * 6;
    while (end > 10 && abs(1 - at(end - 10)) < 0.001) end -= 10;
    return `${round(end)}ms linear(${Array.from({ length: 33 }, (_, i) => (i === 32 ? 1 : +at((end * i) / 32).toFixed(4))).join(", ")})`;
  }
  function styleVars(style, colors) {
    const v = { "--ds-font-mono": FAMILIES.mono };
    for (const [role, value] of Object.entries(colors)) v[`--ds-color-${role}`] = style.alpha?.[role] ? `rgb(${[1, 3, 5].map((at) => parseInt(value.slice(at, at + 2), 16)).join(" ")} / ${style.alpha[role]})` : value;
    // What a glass surface with this fill is filled with. A fill that is see-through itself is laid over the page first.
    for (const role of ["bg", "bgSubtle", "surface", "surfaceQuiet", "surfaceRaised", "surfaceSunken"]) {
      v[`--ds-glass-${role}`] = fade(over(colors[role], colors.bg), GLASS_FILL);
      v[`--ds-solid-${role}`] = colors[role]; // The colour roles turn into washes on glass, and what opens over it needs its own again.
      v[`--ds-opaque-${role}`] = over(colors[role], colors.bg); // A ground lets nothing through, nor does a field on glass.
      v[`--ds-ground-${role}`] = `var(--ds-opaque-${role})`; // What a ground is filled with: README, "A see-through ground". On glass it is a wash too.
    }
    for (const role of INKS) { v[`--ds-ink-${role}`] = color(role); v[`--ds-glass-ink-${role}`] = color(onGlass(role, "word")); }
    if (colors.textStrong !== colors.text) v["--ds-ink-textStrong"] = color("textStrong");
    v["--ds-glass-blur"] = `blur(${GLASS_BLUR}px) saturate(160%)`;
    for (const [name, wash] of [["plain", WASH], ["most", WASH_MOST], ["rest", WASH_REST]]) v[`--ds-wash-${name}`] = `color-mix(in srgb, var(--ds-color-text) ${+(wash * 100).toFixed(3)}%, transparent)`;
    v["--ds-glass-rim"] = "color-mix(in srgb, var(--ds-color-text) 10%, transparent)";
    for (const [type, scale] of Object.entries(SCALES)) for (const step of catalog.settingTypes[type]) v[`--ds-${type}-${step}`] = `${style[scale][step]}px`;
    for (const [step, units] of Object.entries(TRACKS)) v[`--ds-track-${step}`] = `${units}px`;
    for (const units of UNITS) v[`--ds-units-${units}`] = `${units}px`;
    v["--ds-even-round"] = "1400ms"; // README, Progress Bar: `travel: even`.
    // A count on a corner grows with the text only so far: base.css, "A badge on a corner".
    for (const part of ["badge", "tag"]) { const t = style.typography[resolveSettings(style, part).text.value]; Object.assign(v, { [`--ds-${part}-line`]: `${t.lineHeight}px`, [`--ds-${part}-line-now`]: `calc(${t.lineHeight / 16}rem * var(--ds-text-scale, 1))`, [`--ds-${part}-em`]: t.size / t.lineHeight }); }
    v["--ds-thumb-light"] = "#FFFFFF"; // README, Switch: the one colour that is no role.
    v["--ds-thumb-small"] = `${SMALL_THUMB}px`;
    v["--ds-halo"] = `${HALO}px`;
    v["--ds-display-corner"] = `${DISPLAY_CORNER}px`;
    v["--ds-ring-turn"] = `${RING_TURN}ms`;
    for (const [level, e] of Object.entries(style.elevation)) {
      v[`--ds-elevation-${level}`] = e.opacity ? `${e.x}px ${e.y}px ${e.blur}px ${fade(colors.shadow, e.opacity)}` : "none";
      v[`--ds-elevation-${level}-blur`] = `${e.blur}px`;
      v[`--ds-elevation-${level}-color`] = fade(colors.shadow, e.opacity);
      v[`--ds-elevation-${level}-x`] = `${e.x}px`;
      v[`--ds-elevation-${level}-y`] = `${e.y}px`;
    }
    for (const [role, t] of Object.entries(style.typography)) {
      const at = (units) => `calc(${units / 16}rem * var(--ds-text-scale, 1))`; // The person's text size, times the one a preview is shown in.
      v[`--ds-text-${role}-font`] = `${t.weight} ${at(t.size)}/${at(t.lineHeight)} ${FAMILIES[t.family]}`;
      v[`--ds-text-${role}-line`] = at(t.lineHeight);
      v[`--ds-text-${role}-tracking`] = `${t.tracking}em`;
      v[`--ds-text-${role}-case`] = t.case === "upper" ? "uppercase" : "none";
    }
    for (const step of ["quick", "standard", "slow"]) v[`--ds-motion-${step}`] = `${style.motion[step]}ms`;
    v["--ds-motion-easing"] = `cubic-bezier(${style.motion.easing.join(", ")})`;
    v["--ds-press-scale"] = style.motion.pressScale;
    // currentColor resolves on the pressed element, so the tint is always its own content colour.
    const tint = (opacity) => `color-mix(in srgb, currentColor ${+(opacity * 100).toFixed(2)}%, transparent)`;
    v["--ds-press-tint"] = tint(style.state.pressedOverlay);
    v["--ds-press-tint-flat"] = tint(FLAT_SINK_OVERLAY);
    v["--ds-press-overlay"] = "var(--ds-press-tint)"; // On glass a press is a wash instead.
    v["--ds-press-overlay-flat"] = "var(--ds-press-tint-flat)";
    v["--ds-disabled-opacity"] = style.state.disabledOpacity;
    v["--ds-focus-width"] = `${style.state.focusWidth}px`;
    v["--ds-focus-offset"] = `${style.state.focusOffset}px`;
    if (resolveSettings(style, "focusRing").place.value === "inside") { v["--ds-focus-offset"] = `${-style.state.focusWidth}px`; v["--ds-focus-inside"] = 1; }
    v["--ds-icon-stroke"] = style.icon.strokeWidth;
    // Settings that name a token step. Word settings become data-set-* attributes instead; typography uses `text` in look().
    for (const { id } of catalog.components) for (const [key, { value, spec }] of Object.entries(resolveSettings(style, id))) {
      if (spec.type && !["text", "material"].includes(spec.type)) v[`--ds-${id}-${key}`] = `var(--ds-${spec.type}-${value})`;
      else if (key === "track" && TRACKS[value]) v[`--ds-${id}-track`] = `var(--ds-track-${value})`;
    }
    for (const id of Object.keys(style.between ?? {})) Object.assign(v, betweenVars(style, id, style.between[id]));
    for (const [id, moves] of Object.entries(style.moves ?? {})) for (const [move, how] of Object.entries(moves)) v[`--ds-move-${id}-${move}`] = moveCSS(how);
    return v;
  }

  /* ---------- Fills ---------- */
  const STATUS = ["success", "warning", "danger", "info"];
  /** README, "A tint of the tone". contrast.mjs has the same number. */
  const TINT = 0.12;
  /** The colour role of the fills that become a wash on glass, and that glass can be made of. */
  const GROUNDS = { bg: "bg", subtle: "bgSubtle", surface: "surface", quiet: "surfaceQuiet", raised: "surfaceRaised", floating: "surfaceFloating", sunken: "surfaceSunken" };
  /** The components that other components or words of any role stand on. Their fill is opaque, however deep they stand. A part that is a ground says so in look(). */
  const GROUND_COMPONENTS = new Set(["surface", "card", "selectableCard", "statTile", "accordion", "inlineNotice", "banner", "snackbar", "codeSnippet", "miniPlayer", "toolbar", "floatingDock", "tabBar"]);
  /** README, "Words that mean the same everywhere". Returns { bg, fg, line, stroke, underline } as CSS values and a stroke step. */
  function resolveFill(style, fill, tone = "neutral", stroke = "none", tinted) {
    const none = "transparent", on = (t) => color("on" + t[0].toUpperCase() + t.slice(1));
    // `accent` is a fill colour; accentText is the one that stays readable on a background.
    // Words in the danger tone have a red of their own; its line is painted.
    const word = { accent: "accentText", selection: "accentText", danger: "dangerText" }[tone] ?? tone, own = tone === "neutral" ? null : ink(word), line = tone === "neutral" ? null : color(["accent", "selection"].includes(tone) ? "accentText" : tone);
    const box = (bg, fg) => ({ bg, fg, line: color("border"), stroke, underline: false });
    switch (fill) {
      case "solid": { const t = tone === "neutral" ? "primary" : tone; // A transparent border shows the fill under it, press tint included.
        return { ...box(color(t), on(t)), line: style.state.solidBorder === "border" ? color("borderStrong") : none }; }
      case "tonal":
        if (tone === "accent") return box(color("accentSoft"), color("onAccentSoft"));
        return STATUS.includes(tone) ? box(color(tone + "Soft"), own) : box(color("surfaceSunken"), color("text"));
      case "tint":
        if (tone === "neutral") return box(color("surfaceRaised"), color("text"));
        return box(`color-mix(in srgb, ${color(tone)} ${+((style.tint?.[tinted]?.[tone] ?? TINT) * 100).toFixed(2)}%, transparent)`, tone === "accent" ? color("onAccentSoft") : own);
      case "wash": return { ...box(`color-mix(in srgb, ${color("text")} ${+((style.between?.button?.wash ?? 0.08) * 100).toFixed(2)}%, transparent)`, color("text")), stroke: "none" };
      case "neutral": return box(color("surfaceSunken"), own ?? color("text"));
      case "soft": return box(color("accentSoft"), color("onAccentSoft"));
      case "muted": return box(color("borderStrong"), color("text"));
      case "link": return box(color("link"), color("bg"));
      case "outline": return { bg: none, fg: own ?? color("text"), line: line ?? color("borderStrong"), stroke: style.stroke[stroke] < style.stroke.thin ? "thin" : stroke, underline: false };
      case "bg": return box(color("bg"), color("text"));
      case "subtle": return box(color("bgSubtle"), color("text"));
      case "surface": return box(color("surface"), color("text"));
      case "quiet": return box(color("surfaceQuiet"), color("text"));
      case "floating": return box(color("surfaceFloating"), color("text"));
      case "raised": return box(color("surfaceRaised"), color("text"));
      case "sunken": return box(color("surfaceSunken"), color("text"));
      case "inverse": return box(color("surfaceInverse"), color("textInverse"));
      case "ghost": return { ...box(none, own ?? color("text")), stroke: "none" };
      case "underline": return { ...box(none, color("text")), stroke: "none", underline: true };
      default: throw new Error(`Unknown fill: ${fill}`);
    }
  }

  /* ---------- Context ---------- */
  /** Everything a component needs, bound to one style, theme and resolved mode ("light" or "dark"). `overrides` lies over the style's `components`.
   * `worn` is { id, name }: the look of the one instance that is drawn with this ctx. What that instance draws inside itself is drawn without it. */
  function createContext({ style: styleId, theme: themeId, mode = "light", overrides = {}, inside = false, worn } = {}) {
    const base = styles.find((s) => s.id === styleId) ?? styles.find((s) => s.id === manifest.default) ?? styles[0];
    const style = { ...base, components: { ...base.components, ...Object.fromEntries(Object.entries(overrides).map(([id, values]) => [id, { ...base.components[id], ...values }])) } };
    // A step that is asked for here takes the place of a size between two.
    if (base.between) style.between = Object.fromEntries(Object.entries(base.between).map(([id, sizes]) => [id, Object.fromEntries(Object.entries(sizes).filter(([key]) => !(key in (overrides[id] ?? {}))))]));
    const theme = style.themes.find((t) => t.id === themeId) ?? style.themes[0];
    const colors = theme[mode], cache = new Map(), same = { style: style.id, theme: theme.id, mode, overrides, inside, worn };
    const resolved = (id) => resolveSettings(style, id, worn?.id === id ? worn.name : undefined);
    /** Whether this style defines the look `name` of a component. One it does not define draws the default. */
    const hasLook = (id, name) => Boolean(name) && looksOf(style, id).some(([known]) => known === name);

    /** Resolved settings of a component as { key: word }. */
    const settings = (id) => {
      if (!cache.has(id)) cache.set(id, Object.fromEntries(Object.entries(resolved(id)).map(([k, s]) => [k, s.value])));
      return cache.get(id);
    };

    /** What a component is asked to be made of. A value whose `needs` are not met counts as the default. */
    const materialOf = (id, key = "material") => { const { value, spec } = resolved(id)[key] ?? {}; return spec && (works(spec, settings(id)) ? value : spec.default); };
    /** The corners of a component for look(): its step, or the variable of a size between two. README, "Sizes between two steps". */
    const corner = (id) => ((worn?.id === id ? style.between?.[id]?.[worn.name]?.radius : undefined) === undefined && style.between?.[id]?.radius === undefined ? settings(id).radius : `var(--ds-${id}-radius)`);
    /** Whether that is drawn as glass, here and now. `fits: false` is for a placement that is always solid. */
    const refusesGlass = (id) => Boolean(refused[style.id]?.[theme.id]?.[mode]?.[id]?.includes("web"));
    const glass = (id, { key, fits = true } = {}) => drawsGlass({ material: materialOf(id, key), fits, inside, refused: refusesGlass(id), less: Boolean(lessGlass?.matches), able: canBlur() });
    /** The ctx for what a component draws on its own surface: when that is `glass`, nothing on it is glass as well. HTML it is given was drawn before, and base.css sees to that. */
    const on = (glass) => (glass ? createContext({ ...same, inside: true }) : ctx);

    /** class, data and style attributes for one element. All values are catalogue words, never CSS. */
    function look({ class: name = "", fill, tone, stroke = "none", radius = "none", elevation = "none", text, press = false, glass = false, ground = false, line, tinted, vars: own } = {}) {
      const classes = [name], vars = { ...own }, data = {};
      if (fill) {
        const f = resolveFill(style, fill, tone, stroke, tinted), role = GROUNDS[fill] ?? ((tone ?? "neutral") === "neutral" ? { tonal: "surfaceSunken", tint: "surfaceRaised" }[fill] : undefined);
        if (line) f.line = color(line);
        if (ground && role) f.bg = `var(--ds-ground-${role})`;
        classes.push("ds-box");
        if (f.underline) classes.push("ds-underline");
        if (role) classes.push("ds-ground");
        else if (f.bg !== "transparent") classes.push("ds-filled");
        else if (f.stroke === "none") classes.push("ds-bare"); // Neither a fill nor a line: its words and glyphs line up, not its box.
        if (glass) { classes.push("ds-glass"); vars["--ds-box-glass"] = `var(--ds-glass-${GROUNDS[fill]})`; }
        Object.assign(vars, {
          "--ds-box-bg": f.bg, "--ds-box-fg": f.fg, "--ds-box-line": f.line, "--ds-box-stroke": `var(--ds-stroke-${f.stroke})`,
          "--ds-box-radius": radius.startsWith("var(") ? radius : `var(--ds-radius-${radius})`, "--ds-box-shadow": `var(--ds-elevation-${elevation})`,
          "--ds-box-x": `var(--ds-elevation-${elevation}-x)`, "--ds-box-y": `var(--ds-elevation-${elevation}-y)`,
        });
      }
      if (press) { classes.push("ds-press"); data["data-ds-press"] = style.state.press === "sink" && !style.elevation[elevation].opacity ? "flat" : style.state.press; }
      if (text) data["data-ds-text"] = text;
      return [`class="${classes.filter(Boolean).join(" ")}"`, ...Object.entries(data).map(([k, v]) => `${k}="${v}"`), Object.keys(vars).length ? `style="${css(vars)}"` : ""].filter(Boolean).join(" ");
    }

    /** The sizes between two steps that the look worn gives `id`, for an element beside the component's own. attrs() has them already. */
    const sizes = (id) => (worn?.id === id ? betweenVars(style, id, style.between?.[id]?.[worn.name]) : {});

    /** look() for a component's outer element, plus its id, variants, state and word settings as data attributes. */
    function attrs(id, props, options = {}) {
      const c = byId.get(id), data = { "data-ds": id };
      for (const key of Object.keys(c.variants)) data[`data-${kebab(key)}`] = props[key];
      if (props.state) data["data-state"] = props.state;
      if (worn?.id === id) data["data-look"] = worn.name;
      const settings = resolved(id), vars = { ...options.vars };
      // The steps a look may change are on the element itself, on each one of a component that has such looks, so that none passes to one inside another.
      for (const key of new Set(looksOf(style, id).flatMap(([, values]) => Object.keys(values)))) { const { value, spec } = settings[key]; if (spec.type && !["text", "material"].includes(spec.type)) vars[`--ds-${id}-${key}`] = `var(--ds-${spec.type}-${value})`; }
      if (worn?.id === id) Object.assign(vars, betweenVars(style, id, style.between?.[id]?.[worn.name]));
      for (const [key, { value, spec }] of Object.entries(settings)) {
        if (spec.options) data[`data-set-${kebab(key)}`] = value;
        else if (spec.type === "material") data[`data-set-${kebab(key)}`] = materialOf(id, key); // Says what is asked for. Whether it is drawn is on the surface itself, as ds-glass.
      }
      if (props.state === "disabled") data["aria-disabled"] = "true";
      return `${look({ ground: GROUND_COMPONENTS.has(id), tinted: id, ...options, vars, class: `ds-${id} ${options.class ?? ""}`.trim() })} ${Object.entries(data).map(([k, v]) => `${k}="${esc(v)}"`).join(" ")}`;
    }

    const EVERY_GROUND = ["bg", "bgSubtle", "bgDeep", "surface", "surfaceQuiet", "surfaceRaised", "surfaceSunken"];
    /**
     * The attribute that turns `primary` as ink into accentText where it cannot be read at `least`: README, "Contrast". `fills` are the colour roles it
     * stands on, every ground unless given, laid over `bg`, with `neutral` also a neutral fill on each. Nothing when a setting asks for another colour.
     */
    const primaryInk = (asked, least, fills = EVERY_GROUND, { neutral = false, name = "ink" } = {}) => {
      if (asked !== "primary") return "";
      const grounds = fills.map((role) => over(colors[role], colors.bg)), all = neutral ? [...grounds, ...grounds.map((ground) => over(colors.surfaceSunken, ground))] : grounds;
      return reads("primary", least, all) ? "" : ` data-primary-${name}="accent"`;
    };
    /** Whether the colour `role` reaches `least` on every one of `grounds`, which are opaque. */
    const reads = (role, least, grounds) => grounds.every((ground) => window.DSLibrary.contrast(over(colors[role], ground), ground) >= least);
    /** The colour `role` at `share`, and the track a part may have under it, over each ground a control stands on. A sunken surface is none of them. */
    const raisedOn = (role, share, track) => ["bg", "bgSubtle", "bgDeep", "surface", "surfaceRaised"].map((name) => over(colors[name], colors.bg)).map((ground) => (track ? over(colors[track], ground) : ground)).map((ground) => window.DSLibrary.mix(colors[role], ground, share));

    /** A bare glyph in the current text colour. `size` is mini, small, medium or large. `fill: "solid"` fills a glyph that can be solid, and `"onGlass"` one that is so only where glass takes the ink from a selected item. */
    function icon(id, size = "medium", fill = "outline") {
      const g = glyphs.get(id);
      if (!g) throw new Error(id?.startsWith?.("app.") ? `The app has not registered the glyph ${id}` : `Unknown glyph: ${id}`);
      if (g.shape) return `<svg class="ds-glyph${g.mirror ? " ds-mirror" : ""}" data-size="${size}" viewBox="0 0 ${icons.viewBox} ${icons.viewBox}" aria-hidden="true"><path class="ds-glyph-fill" d="${solidPath({ ...g, filled: g.paths.map((_, i) => i) })}"/></svg>`;
      return `<svg class="ds-glyph${g.mirror ? " ds-mirror" : ""}" data-size="${size}" viewBox="0 0 ${icons.viewBox} ${icons.viewBox}" aria-hidden="true">${fill !== "outline" && g.solid ? `<path class="ds-glyph-${fill === "onGlass" ? "onGlass" : "fill"}" d="${solidPath(g)}"/>` : ""}${g.paths.map((d) => `<path d="${d}"/>`).join("")}</svg>`;
    }

    /** Draw a component's inside: the style's custom renderer when this page knows its key, otherwise `fallback()`. */
    function draw(id, props, fallback) {
      const custom = renderers.get(rendererKey(style, id));
      return custom ? custom({ props, settings: settings(id), ctx }) : fallback();
    }

    /** Render a component by catalogue id. `look` names one of the style's looks of it. Missing props come from the catalogue's defaults or the first variant values, first state and the component's sample. */
    function render(id, props = {}) {
      const def = components.get(id), c = byId.get(id);
      if (!def) throw new Error(`Not built yet: ${id}`);
      const defaults = Object.fromEntries(Object.entries(c.variants).map(([k, values]) => [k, c.defaults?.[k] ?? values[0]]));
      const { look, ...given } = withSample(def, props), all = { ...defaults, state: c.states[0], ...given };
      return hasLook(id, look) ? createContext({ ...same, worn: { id, name: look } }).drawSelf(def, all) : plain().render === render ? def.render(all, ctx) : plain().render(id, all);
    }

    /** README, "A tint from a picture": `tint` as a ground here, taken towards `bg` in steps of a tenth until every one of `inks`, as [role, opacity], can be read on it, and those of `shaded` at the strength of a shade over any picture. */
    function tinted(tint, inks = [["text", 1]], shaded = []) {
      const { mix, contrast } = window.DSLibrary, page = mix(colors.bg, "#FFFFFF");
      for (let left = 10; left > 0; left--) {
        const ground = mix(tint, page, left / 10), read = (under) => ([role, opacity, least = 4.5]) => contrast(mix(colors[role], under, opacity), under) >= least;
        if (inks.every(read(ground)) && ["#FFFFFF", "#000000"].every((behind) => shaded.every(read(mix(ground, behind, SHADE))))) return ground;
      }
      return page;
    }

    /** A mark in a colour of the content, such as a label's: README, "A dot of its own colour". */
    const dot = (hex) => `<i class="ds-dot" style="background:${esc(hex)}" aria-hidden="true"></i>`;

    /** Lay out HTML strings in a column or a wrapping row, with a spacing step between them. */
    const stack = (items, { axis = "column", gap = "md" } = {}) => `<div class="ds-stack" data-axis="${axis}" style="--ds-stack-gap:var(--ds-space-${gap})">${items.join("")}</div>`;

    /** Wrap HTML in an element that carries this style's variables. Scopes can sit side by side or nest. */
    const scope = (html, name = "") => `<div ${scopeAttrs(name)}>${html}</div>`;
    const scopeAttrs = (name = "") => `class="${`ds-root ${name}`.trim()}" data-style="${style.id}" data-theme="${theme.id}" data-mode="${mode}" style="${css(ctx.vars)}"`;

    /** The same style with some settings of one component changed. Draw with it inside its own `scope`. */
    const withSettings = (id, values) => createContext({ ...same, overrides: { ...overrides, [id]: { ...overrides[id], ...values } } });

    /** The same style in light or dark, whatever the page is in. Draw with it inside its own `scope`. */
    const inMode = (mode) => createContext({ ...same, mode });

    /** The same without a look, for what stands inside the instance that has one. */
    let bare;
    const plain = () => (worn ? (bare ??= createContext({ ...same, worn: undefined })) : ctx);

    let vars;
    const ctx = { style, theme, mode, colors, get vars() { return (vars ??= styleVars(style, colors)); }, hasLook, drawSelf: (def, props) => def.render(props, ctx), settings, materialOf, refusesGlass, glass, on, corner, look, attrs, sizes, icon, draw, render, tinted, dot, stack, scope, withSettings, inMode, primaryInk, reads, raisedOn };
    return ctx;
  }

  /**
   * Call when the look of a press or of a pointer has just gone from `el`: its tint keeps a picture to fade in until it has really gone, however often the
   * pointer goes out and in meanwhile. After a `press` what lies in it on glass keeps its own wash back for as long, and a pointer that leaves
   * does not end that; core/base.css, "Washes do not add up".
   */
  let fades = 0;
  const fading = new WeakMap();
  const fadeOut = (el, after = "press") => {
    const mine = ++fades;
    fading.set(el, mine);
    if (el.dataset.leaving !== "press") el.dataset.leaving = after;
    const isFading = () => el.getAnimations({ subtree: true }).some((a) => a.transitionProperty === "--ds-tint-on" && (a.effect.target === el || a.effect.target.parentElement === el));
    const look = () => {
      if (fading.get(el) !== mine) return;
      if (isFading()) requestAnimationFrame(look); else el.removeAttribute("data-leaving");
    };
    requestAnimationFrame(look);
  };

  window.DSLibrary = {
    fadeOut,
    /** How much larger than usual text is drawn in `el`. */
    textScale: (el) => (parseFloat(getComputedStyle(document.documentElement).fontSize) / 16) * (parseFloat(getComputedStyle(el).getPropertyValue("--ds-text-scale")) || 1),
    /** README, "Text size": what `--ds-text-scale` has to be on a host for `textSize: given(scale)`, whatever text size the person has set. */
    givenTextScale: (scale) => { if (!(scale > 0)) throw new Error(`A text scale is a number above 0, not ${scale}`); return scale / (parseFloat(getComputedStyle(document.documentElement).fontSize) / 16); },
    CUT_UP_TO: 1.3, // Above this text size the words of a Media Tile and a List Item are shown in full.
    catalog, icons, manifest, styles, components, screens, renderers,
    define, defineGlyph, defineRenderer, defineScreen, createContext, looksOf, commonLooks, resolveSettings, settingRows, tokenValue, accepts, INKS, onGlass, drawsGlass, lessGlass, resolveFill, rendererKey, solidPath, esc, SCALES, sampleDocument, withSample,
  };
})();
