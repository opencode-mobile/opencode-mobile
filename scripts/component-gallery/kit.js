// Shared helpers and the component registry.
(() => {
  const esc = (s) => String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const slug = (s) => String(s).toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
  const I = (n, s) => `<span class="i"${s ? ` style="--s:${s}px"` : ""}>${window.DS.icons[n]?.svg ?? ""}</span>`;
  const sel = (key, options, def, label) => ({ key, label: label ?? key, type: "select", options, default: def ?? options[0] });
  const text = (key, def, label) => ({ key, label: label ?? key, type: "text", default: def });
  const bool = (key, def = false, label) => ({ key, label: label ?? key, type: "bool", default: def });
  // Light fill, light tint, dark fill, dark tint, in the shared automatic-color order (docs/design-system/tokens.md).
  const ACCENTS = { red: ["#fadbd5", "#a12a2a", "#4d2222", "#ff9b9b"], amber: ["#fbe5cc", "#9a5200", "#4d3218", "#ffb35c"], lime: ["#ebf3c4", "#5a6e00", "#3a4219", "#d8f07a"], green: ["#d3f0dc", "#1e7a3c", "#1d4029", "#8fe3a6"], cyan: ["#cdeef4", "#0e6e80", "#173c45", "#8adceb"], blue: ["#d6e2fb", "#2f55b0", "#1c2d52", "#9ec0ff"], violet: ["#e6dcf7", "#6b3fb5", "#36275a", "#d2bcf5"], rose: ["#f2d2ec", "#a3306a", "#4d2240", "#ffa8d0"] };
  // Badge size, letter size, emoji size (tokens.md, "Badge sizes and glyph sizes").
  const BADGES = { tile: [40, 17, 21], row: [32, 14, 17.5], chip: [18, 10, 12.5], topbar: [16, 9, 11] };
  const TONES = { none: "", interactive: "--interactive", success: "--success", warning: "--warning", error: "--error", info: "--info" };
  // The working indicator, OpenCodeBinaryIndicator: two swells orbit a round field of 21 dots every 3.2 s.
  const DOTS = [-2, -1, 0, 1, 2].flatMap((x) => [-2, -1, 0, 1, 2].filter((y) => x * x + y * y <= 5).map((y) => [x, y]));
  const dotRadius = ([x, y], seconds) => { const a = (2 * Math.PI * seconds) / 3.2, along = Math.abs(x * Math.cos(a) + y * Math.sin(a)) - 1.55, across = y * Math.cos(a) - x * Math.sin(a); return 0.48 + 1.3 * Math.exp(-0.65 * (along * along + across * across)); };
  const components = {};
  window.COMPONENTS = components;
  window.Kit = {
    esc, I, sel, text, bool, ACCENTS, TONES, DOTS, dotRadius, components,
    /** Accent [fill, tint] for the theme mode; unknown names fall back to violet. */
    accent: (name, ctx = window.Kit.ctx) => { const a = ACCENTS[name] ?? ACCENTS.violet; return ctx.dark ? [a[2], a[3]] : [a[0], a[1]]; },
    /** Round server or project badge: one letter in the accent's tint, or one emoji in its own colors. `edit` adds the pencil mark. */
    badge({ glyph = "O", accent = "violet", size = "row", edit = false, ring = "--background-base" } = {}, ctx = window.Kit.ctx) {
      const [box, letter, emoji] = BADGES[size], [fill, tint] = window.Kit.accent(accent, ctx), isEmoji = /\p{Extended_Pictographic}|\p{Regional_Indicator}/u.test(glyph);
      const font = isEmoji ? (size === "row" || ctx.platform === "ios" ? Math.round(emoji) : emoji) : letter;
      return `<span class="gbadge${isEmoji ? " emoji" : ""}" aria-hidden="true" style="--b:${box}px;--g:${font}px;background:${fill};color:${tint}">${esc(glyph)}${edit ? `<span class="gbadge-edit" style="--ring:var(${ring})">${I("edit", ctx.platform === "ios" ? 9 : 8)}</span>` : ""}</span>`;
    },
    /** Filled icon when the catalog has one, otherwise the outline icon. */
    IF: (n, s) => `<span class="i"${s ? ` style="--s:${s}px"` : ""}>${window.DS.icons[n]?.filled ?? window.DS.icons[n]?.svg ?? ""}</span>`, ctx: { dark: false, tokens: {}, platform: "ios" },
    /** Register components. Each needs id, params, render(props, ctx); optional states, sheet, tokens, doc. */
    define(list) { for (const c of list) { c.params ??= []; c.defaults = Object.fromEntries(c.params.map((x) => [x.key, x.default])); components[c.id] = c; } },
    /** Capture states of a component on one platform. `nativeStates` lists them when they differ from the page's own states. */
    nativeStates(id, os) { const c = components[id]; return (c?.nativeStates?.[os] ?? c?.states ?? [["Default", {}]]).map(([name, props]) => ({ id: slug(name), name, props: { ...c?.defaults, ...props } })); },
    /** Render another component with its defaults, for composition across groups. */
    use(id, props = {}, ctx = window.Kit.ctx) { const c = components[id]; if (!c) throw new Error("Unknown component: " + id); return c.render({ ...c.defaults, ...props }, ctx); },
  };
})();
