// Decisions of the pages that need no page: tested by library.test.mjs. What they decide is in shared/design-system/playground.md.
(() => {
  const { catalog, components } = window.DSLibrary;

  /** `#RRGGBB` or `#RRGGBBAA` as red, green, blue (0 to 255) and alpha (0 to 1). */
  const parse = (hex) => { const [r, g, b, a = 255] = hex.slice(1).match(/../g).map((x) => parseInt(x, 16)); return [r, g, b, a / 255]; };
  /** `top` at `opacity` over the opaque `under`, as `#RRGGBB`. */
  function mix(top, under, opacity = 1) {
    const t = parse(top), u = parse(under), a = t[3] * opacity;
    return `#${[0, 1, 2].map((i) => Math.round(t[i] * a + u[i] * (1 - a)).toString(16).padStart(2, "0")).join("")}`;
  }
  const luminance = (hex) => { const [r, g, b] = parse(hex).slice(0, 3).map((c) => { const v = c / 255; return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; }); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
  /** WCAG contrast of `foreground` on the opaque `background`. */
  function contrast(foreground, background) {
    const a = luminance(mix(foreground, background)), b = luminance(background);
    return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
  }
  /** Rounded down, so a ratio just under a limit never reads as the limit. */
  const ratioText = (ratio) => `${(Math.floor(ratio * 10) / 10).toFixed(1)} : 1`;

  /** Ids of the built components whose title holds `query`. */
  const findComponents = (query) => { const q = query.trim().toLowerCase(); return catalog.components.filter((c) => components.has(c.id) && c.title.toLowerCase().includes(q)).map((c) => c.id); };

  /** The two styles a narrow Compare starts with: the current one and the next in the list. */
  const firstPair = (ids, current) => ({ a: current, b: ids[(ids.indexOf(current) + 1) % ids.length] });
  /** Puts `style` in `slot` (`a` or `b`). When the other slot has it, the two swap. */
  function choosePair(pair, slot, style) {
    const other = slot === "a" ? "b" : "a";
    return { [slot]: style, [other]: pair[other] === style ? pair[slot] : pair[other] };
  }

  /** Names what a page shows. What was done on a page lasts while its key is the same, so style, window size and layout are not in it. */
  const pageKey = ({ page, only, screen, view }) => [page, only, page === "screens-compare" ? screen : "", view].join("|");
  /** Where the narrow comparison keeps what is done in it, among the styles' own, and what it began with. */
  const PAIR = "pair", BEGAN = "pair, at first";
  const edits = (was) => JSON.stringify([was?.inputs, was?.open, was?.parts, was?.state, was?.overlay]);
  /**
   * Moves what was done between the two layouts of a comparison. Each of `maps` holds it by style id. In columns every style has its own.
   * On a narrow window A and B are one page with a copy of its own, so going from one to the other leaves the columns alone.
   * `was` and `now` are the style that was and will be shown there, undefined for columns. Back in columns, only the style that was
   * shown last gets the copy, and only when something was done in it.
   */
  function carryOver(maps, was, now) {
    if (!was && now) for (const m of maps) if (m.has(now)) { m.set(PAIR, structuredClone(m.get(now))); m.set(BEGAN, structuredClone(m.get(now))); }
    if (!was || now) return;
    const edited = maps.some((m) => m.has(PAIR) && (!m.has(BEGAN) || edits(m.get(PAIR)) !== edits(m.get(BEGAN))));
    for (const m of maps) {
      if (edited && m.has(PAIR)) m.set(was, m.get(PAIR));
      m.delete(PAIR); m.delete(BEGAN);
    }
  }

  Object.assign(window.DSLibrary, { pageKey, carryOver, PAIR, mix, contrast, ratioText, findComponents, firstPair, choosePair });
})();
