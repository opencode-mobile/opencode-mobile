// The style runtime: registry, setting resolution, CSS variables and the helpers every component draws with.
// Components never read the spec themselves; they get a ctx bound to one style, theme and mode.
(() => {
  if (!window.DS_SPEC) { const page = window.document?.getElementById("library"); if (page) page.textContent = "The design system did not load. Is shared/design-system readable, and is its JSON valid?"; throw new Error("No DS_SPEC: assets/design-system.js did not load"); }
  const { catalog, icons, manifest, styles, samples } = window.DS_SPEC;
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
  const SMALL_THUMB = 14, HALO = 8;
  const FLAT_SINK_OVERLAY = 0.12;

  const esc = (s) => String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const kebab = (s) => s.replace(/[A-Z]/g, (c) => "-" + c.toLowerCase());
  // Values go inside a double-quoted style attribute, so font names use single quotes.
  const css = (vars) => Object.entries(vars).map(([k, v]) => `${k}:${String(v).replaceAll('"', "'")}`).join(";");
  /** The paths a solid glyph fills, as one shape. Each starts from the origin, so a relative first move stays its own. */
  const solidPath = (glyph) => glyph.filled.map((i) => glyph.paths[i]).map((d) => (d.startsWith("m") ? `M0 0${d}` : d)).join("");
  const color = (role) => `var(--ds-color-${role})`;
  /** A #RRGGBB or #RRGGBBAA colour with its alpha multiplied by `opacity`. */
  const fade = (hex, opacity) => {
    const [r, g, b, a = 255] = hex.slice(1).match(/../g).map((x) => parseInt(x, 16));
    return `rgba(${r}, ${g}, ${b}, ${+((a / 255) * opacity).toFixed(4)})`;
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
  const defineScreen = (def) => { screens.set(def.id, def); };

  /* ---------- Settings ---------- */
  const lineage = (id) => { const c = byId.get(id); return c.extends ? [c, ...lineage(c.extends)] : [c]; };
  /** Every setting of a component, its parent's included: { key: { value, from, spec } }. Order: README, "Component settings". */
  function resolveSettings(style, id) {
    const line = lineage(id), out = {};
    for (const key of new Set(line.flatMap((c) => Object.keys(c.style)))) {
      const styled = line.find((c) => style.components[c.id]?.[key] !== undefined);
      const owner = line.find((c) => c.style[key]);
      out[key] = {
        value: styled ? style.components[styled.id][key] : owner.style[key].default,
        from: styled ? (styled.id === id ? "style" : `style, ${styled.id}`) : owner.id === id ? "default" : `default, ${owner.id}`,
        spec: owner.style[key],
      };
    }
    return out;
  }
  const rendererKey = (style, id) => lineage(id).map((c) => style.components[c.id]?.renderer).find(Boolean);

  /** Specimen rows for a component's `settings`: an item for each value, whatever the style picks. `with` sets others it depends on. `note` tells two rows of one setting apart. */
  const settingRows = (id) => (components.get(id).settings ?? []).map(({ key, note, values, props = {}, with: others }) => ({
    title: `setting: ${key}${note ? `, ${note}` : ""}`,
    items: (values ?? byId.get(id).style[key].options).map((value) => ({ label: value, props, settings: { ...others, [key]: value } })),
  }));

  /* ---------- CSS variables ---------- */
  function styleVars(style, colors) {
    const v = {};
    for (const [role, value] of Object.entries(colors)) v[`--ds-color-${role}`] = value;
    for (const [type, scale] of Object.entries(SCALES)) for (const step of catalog.settingTypes[type]) v[`--ds-${type}-${step}`] = `${style[scale][step]}px`;
    for (const [step, units] of Object.entries(TRACKS)) v[`--ds-track-${step}`] = `${units}px`;
    v["--ds-thumb-small"] = `${SMALL_THUMB}px`;
    v["--ds-halo"] = `${HALO}px`;
    for (const [level, e] of Object.entries(style.elevation)) {
      v[`--ds-elevation-${level}`] = e.opacity ? `${e.x}px ${e.y}px ${e.blur}px ${fade(colors.shadow, e.opacity)}` : "none";
      v[`--ds-elevation-${level}-x`] = `${e.x}px`;
      v[`--ds-elevation-${level}-y`] = `${e.y}px`;
    }
    for (const [role, t] of Object.entries(style.typography)) {
      const at = (units) => `calc(${units / 16}rem * var(--ds-text-scale, 1))`; // The person's text size, times the one a preview is shown in.
      v[`--ds-text-${role}-font`] = `${t.weight} ${at(t.size)}/${at(t.lineHeight)} ${FAMILIES[t.family]}`;
      v[`--ds-text-${role}-tracking`] = `${t.tracking}em`;
      v[`--ds-text-${role}-case`] = t.case === "upper" ? "uppercase" : "none";
    }
    for (const step of ["quick", "standard", "slow"]) v[`--ds-motion-${step}`] = `${style.motion[step]}ms`;
    v["--ds-motion-easing"] = `cubic-bezier(${style.motion.easing.join(", ")})`;
    v["--ds-press-scale"] = style.motion.pressScale;
    // currentColor resolves on the pressed element, so the tint is always its own content colour.
    const tint = (opacity) => `color-mix(in srgb, currentColor ${+(opacity * 100).toFixed(2)}%, transparent)`;
    v["--ds-press-overlay"] = tint(style.state.pressedOverlay);
    v["--ds-press-overlay-flat"] = tint(FLAT_SINK_OVERLAY);
    v["--ds-disabled-opacity"] = style.state.disabledOpacity;
    v["--ds-focus-width"] = `${style.state.focusWidth}px`;
    v["--ds-focus-offset"] = `${style.state.focusOffset}px`;
    v["--ds-icon-stroke"] = style.icon.strokeWidth;
    // Settings that name a token step. Word settings become data-set-* attributes instead; typography uses `text` in look().
    for (const { id } of catalog.components) for (const [key, { value, spec }] of Object.entries(resolveSettings(style, id))) {
      if (spec.type && spec.type !== "text") v[`--ds-${id}-${key}`] = `var(--ds-${spec.type}-${value})`;
      else if (key === "track" && TRACKS[value]) v[`--ds-${id}-track`] = `var(--ds-track-${value})`;
    }
    return v;
  }

  /* ---------- Fills ---------- */
  const STATUS = ["success", "warning", "danger", "info"];
  /** README, "Words that mean the same everywhere". Returns { bg, fg, line, stroke, underline } as CSS values and a stroke step. */
  function resolveFill(style, word, tone = "neutral", stroke = "none") {
    const none = "transparent", on = (t) => color("on" + t[0].toUpperCase() + t.slice(1));
    // `accent` is a fill colour; accentText is the one that stays readable on a background.
    const own = tone === "neutral" ? null : color(tone === "accent" ? "accentText" : tone);
    const box = (bg, fg) => ({ bg, fg, line: color("border"), stroke, underline: false });
    switch (word) {
      case "solid": { const t = tone === "neutral" ? "primary" : tone; // A transparent border shows the fill under it, press tint included.
        return { ...box(color(t), on(t)), line: style.state.solidBorder === "border" ? color("borderStrong") : none }; }
      case "tonal":
        if (tone === "accent") return box(color("accentSoft"), color("onAccentSoft"));
        return STATUS.includes(tone) ? box(color(tone + "Soft"), color(tone)) : box(color("surfaceSunken"), color("text"));
      case "soft": return box(color("accentSoft"), color("onAccentSoft"));
      case "outline": return { bg: none, fg: own ?? color("text"), line: own ?? color("borderStrong"), stroke: style.stroke[stroke] < style.stroke.thin ? "thin" : stroke, underline: false };
      case "surface": return box(color("surface"), color("text"));
      case "raised": return box(color("surfaceRaised"), color("text"));
      case "sunken": return box(color("surfaceSunken"), color("text"));
      case "inverse": return box(color("surfaceInverse"), color("textInverse"));
      case "ghost": return { ...box(none, tone === "accent" ? own : color("text")), stroke: "none" };
      case "underline": return { ...box(none, color("text")), stroke: "none", underline: true };
      default: throw new Error(`Unknown fill: ${word}`);
    }
  }

  /* ---------- Context ---------- */
  /** Everything a component needs, bound to one style, theme and resolved mode ("light" or "dark"). `overrides` lies over the style's `components`. */
  function createContext({ style: styleId, theme: themeId, mode = "light", overrides = {} } = {}) {
    const base = styles.find((s) => s.id === styleId) ?? styles.find((s) => s.id === manifest.default) ?? styles[0];
    const style = { ...base, components: { ...base.components, ...Object.fromEntries(Object.entries(overrides).map(([id, values]) => [id, { ...base.components[id], ...values }])) } };
    const theme = style.themes.find((t) => t.id === themeId) ?? style.themes[0];
    const colors = theme[mode], cache = new Map();

    /** Resolved settings of a component as { key: word }. */
    const settings = (id) => {
      if (!cache.has(id)) cache.set(id, Object.fromEntries(Object.entries(resolveSettings(style, id)).map(([k, s]) => [k, s.value])));
      return cache.get(id);
    };

    /** class, data and style attributes for one element. All values are catalogue words, never CSS. */
    function look({ class: name = "", fill, tone, stroke = "none", radius = "none", elevation = "none", text, press = false } = {}) {
      const classes = [name], vars = {}, data = {};
      if (fill) {
        const f = resolveFill(style, fill, tone, stroke);
        classes.push("ds-box");
        if (f.underline) classes.push("ds-underline");
        Object.assign(vars, {
          "--ds-box-bg": f.bg, "--ds-box-fg": f.fg, "--ds-box-line": f.line, "--ds-box-stroke": `var(--ds-stroke-${f.stroke})`,
          "--ds-box-radius": `var(--ds-radius-${radius})`, "--ds-box-shadow": `var(--ds-elevation-${elevation})`,
          "--ds-box-x": `var(--ds-elevation-${elevation}-x)`, "--ds-box-y": `var(--ds-elevation-${elevation}-y)`,
        });
      }
      if (press) { classes.push("ds-press"); data["data-ds-press"] = style.state.press === "sink" && !style.elevation[elevation].opacity ? "flat" : style.state.press; }
      if (text) data["data-ds-text"] = text;
      return [`class="${classes.filter(Boolean).join(" ")}"`, ...Object.entries(data).map(([k, v]) => `${k}="${v}"`), fill ? `style="${css(vars)}"` : ""].filter(Boolean).join(" ");
    }

    /** look() for a component's outer element, plus its id, variants, state and word settings as data attributes. */
    function attrs(id, props, options = {}) {
      const c = byId.get(id), data = { "data-ds": id };
      for (const key of Object.keys(c.variants)) data[`data-${kebab(key)}`] = props[key];
      if (props.state) data["data-state"] = props.state;
      for (const [key, { value, spec }] of Object.entries(resolveSettings(style, id))) if (spec.options) data[`data-set-${kebab(key)}`] = value;
      if (props.state === "disabled") data["aria-disabled"] = "true";
      return `${look({ ...options, class: `ds-${id} ${options.class ?? ""}`.trim() })} ${Object.entries(data).map(([k, v]) => `${k}="${esc(v)}"`).join(" ")}`;
    }

    /** A bare glyph in the current text colour. `size` is small, medium or large. `fill: "solid"` fills a glyph that can be solid. */
    function icon(id, size = "medium", fill = "outline") {
      const g = glyphs.get(id);
      if (!g) throw new Error(`Unknown glyph: ${id}`);
      return `<svg class="ds-glyph${g.mirror ? " ds-mirror" : ""}" data-size="${size}" viewBox="0 0 ${icons.viewBox} ${icons.viewBox}" aria-hidden="true">${fill === "solid" && g.solid ? `<path class="ds-glyph-fill" d="${solidPath(g)}"/>` : ""}${g.paths.map((d) => `<path d="${d}"/>`).join("")}</svg>`;
    }

    /** Draw a component's inside: the style's custom renderer when this page knows its key, otherwise `fallback()`. */
    function draw(id, props, fallback) {
      const custom = renderers.get(rendererKey(style, id));
      return custom ? custom({ props, settings: settings(id), ctx }) : fallback();
    }

    /** Render a component by catalogue id. Missing props come from the first variant values, first state and the component's sample. */
    function render(id, props = {}) {
      const def = components.get(id), c = byId.get(id);
      if (!def) throw new Error(`Not built yet: ${id}`);
      const defaults = Object.fromEntries(Object.entries(c.variants).map(([k, values]) => [k, values[0]]));
      return def.render({ ...defaults, state: c.states[0], ...withSample(def, props) }, ctx);
    }

    /** Lay out HTML strings in a column or a wrapping row, with a spacing step between them. */
    const stack = (items, { axis = "column", gap = "md" } = {}) => `<div class="ds-stack" data-axis="${axis}" style="--ds-stack-gap:var(--ds-space-${gap})">${items.join("")}</div>`;

    /** Wrap HTML in an element that carries this style's variables. Scopes can sit side by side or nest. */
    const scope = (html, name = "") => `<div ${scopeAttrs(name)}>${html}</div>`;
    const scopeAttrs = (name = "") => `class="${`ds-root ${name}`.trim()}" data-style="${style.id}" data-theme="${theme.id}" data-mode="${mode}" style="${css(ctx.vars)}"`;

    /** The same style with some settings of one component changed. Draw with it inside its own `scope`. */
    const withSettings = (id, values) => createContext({ style: style.id, theme: theme.id, mode, overrides: { ...overrides, [id]: { ...overrides[id], ...values } } });

    /** The same style in light or dark, whatever the page is in. Draw with it inside its own `scope`. */
    const inMode = (mode) => createContext({ style: style.id, theme: theme.id, mode, overrides });

    const ctx = { style, theme, mode, colors, vars: styleVars(style, colors), settings, look, attrs, icon, draw, render, stack, scope, withSettings, inMode };
    return ctx;
  }

  window.DSLibrary = {
    /** How much larger than usual text is drawn in `el`. */
    textScale: (el) => (parseFloat(getComputedStyle(document.documentElement).fontSize) / 16) * (parseFloat(getComputedStyle(el).getPropertyValue("--ds-text-scale")) || 1),
    CUT_UP_TO: 1.3, // Above this text size the words of a Media Tile and a List Item are shown in full.
    CUT_UP_TO: 1.3, // Above this text size the words of a Media Tile and a List Item are shown in full.
    catalog, icons, manifest, styles, components, screens, renderers,
    define, defineRenderer, defineScreen, createContext, resolveSettings, settingRows, resolveFill, rendererKey, solidPath, esc, SCALES, sampleDocument, withSample,
  };
})();
