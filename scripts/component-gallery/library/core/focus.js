// What has keyboard focus can be seen: README.md, "Keyboard focus is always in view". One listener does it for every component, so a
// component only says what lies over a scroll area (`cover`) and, where it is not the element itself, what shape shows its focus.
(() => {
  /** Where the thing with focus is a small or unseen part of what is drawn as focused. */
  const SHAPES = [[".ds-listItem-hit", ".ds-listItem"], [".ds-card-hit", ".ds-card"], [".ds-miniPlayer-hit", ".ds-miniPlayer"], [".ds-table-sort", "th"], [".ds-reorder-handle", ".ds-reorder-item"], [".ds-native", "label, [data-ds]"], [".ds-slider-native", ".ds-slider"], [".ds-field-control", ".ds-field"], [".ds-codeInput-native", ".ds-codeInput"]];
  /** These bring whole pages or items to rest themselves. */
  const OWN_WAY = ".ds-carousel-row, .ds-imageViewer-pages, .ds-picker-wheel";
  const covers = [];
  /** Says that `selector` stays in place while what is under it scrolls: `y` for a bar or a button, `x` for a column. */
  const cover = (selector, axis = "y") => { covers.push({ selector, axis }); };
  cover(".ds-screenScaffold-floating > *");
  cover(".ds-screenScaffold-bottomBar > *");
  cover(".ds-table[data-over]:not([data-loose]) tr > :first-child", "x");
  cover(".ds-table thead th");

  const TOP_LAYER = "dialog[open], :popover-open";
  /** Everything round `el` that scrolls, from the inside out. What is in the browser's top layer does not move with the page. */
  function scrollersOf(el) {
    const found = [], layer = el.closest(TOP_LAYER);
    for (let x = el.parentElement; x && x !== document.body; x = x.parentElement) {
      const { overflowX, overflowY } = getComputedStyle(x), rolls = (way) => way === "auto" || way === "scroll";
      const on = { x: rolls(overflowX) && x.scrollWidth > x.clientWidth, y: rolls(overflowY) && x.scrollHeight > x.clientHeight };
      if ((on.x || on.y) && !x.matches(OWN_WAY)) found.push({ box: x, ...on });
      if (x === layer) return found;
    }
    return [...found, { box: document.scrollingElement, x: false, y: true }];
  }

  /** How far `from`..`to` has to move to be inside `low`..`high`. One that does not fit moves until it fills the room, and starts with its near end. */
  const missing = (from, to, low, high) => (to - from > high - low ? (from > low ? from - low : to < high ? to - high : 0) : from < low ? from - low : to > high ? to - high : 0);

  /** Scrolls every scroller round `el` just enough to show all of its shape, clear of what lies over them. */
  function show(el) {
    const [, whole] = SHAPES.find(([part]) => el.matches(part)) ?? [], shape = (whole && el.closest(whole)) ?? el;
    const layer = el.closest(TOP_LAYER), css = getComputedStyle(el), ring = (parseFloat(css.getPropertyValue("--ds-focus-width")) || 0) + (parseFloat(css.getPropertyValue("--ds-focus-offset")) || 0);
    const over = covers.flatMap(({ selector, axis }) => [...(layer ?? document).querySelectorAll(selector)].filter((x) => !x.contains(el) && !x.closest("[inert]") && x.closest(TOP_LAYER) === layer && x.getClientRects().length).map((x) => ({ x, axis })));
    for (const { box, x, y } of scrollersOf(el)) {
      const page = box === document.scrollingElement, at = page ? { left: 0, top: 0, right: innerWidth, bottom: innerHeight } : box.getBoundingClientRect(), k = page ? 1 : at.width / box.offsetWidth || 1, pad = getComputedStyle(box);
      const own = (side) => (parseFloat(pad[`scrollPadding${side}`]) || 0) * k;
      const free = { left: at.left + own("Left"), right: at.right - own("Right"), top: at.top + own("Top"), bottom: at.bottom - own("Bottom") };
      let { left, right, top, bottom } = shape.getBoundingClientRect();
      for (const c of over) {
        const r = c.x.getBoundingClientRect(), pinned = box.contains(c.x);
        if (c.axis === "y" && pinned && el.closest("thead")) continue; // The header itself.
        if (c.axis === "x" ? !(pinned && x && c.x.closest("table") === el.closest("table")) : !(y && r.left < right && r.right > left && (!pinned || c.x.closest("table") === el.closest("table")))) continue;
        if (r.bottom <= free.top || r.top >= free.bottom || r.right <= free.left || r.left >= free.right) continue;
        const [low, high] = c.axis === "x" ? ["left", "right"] : ["top", "bottom"], first = r[low] + r[high] < at[low] + at[high];
        if (first) free[low] = Math.max(free[low], r[high]); else free[high] = Math.min(free[high], r[low]);
      }
      const heart = bottom - top > free.bottom - free.top && el.matches(".ds-picker-wheel") && el.previousElementSibling; // Of a wheel that is too tall, the band with the choice.
      if (heart) ({ top, bottom } = heart.getBoundingClientRect());
      // Room for the ring as well, where there is any.
      const by = (low, high, from, to) => { const room = Math.max(0, Math.min(ring * k, (free[high] - free[low] - (to - from)) / 2)); return missing(from - room, to + room, free[low], free[high]) / k; };
      const dx = x ? by("left", "right", left, right) : 0, dy = y ? by("top", "bottom", top, bottom) : 0;
      if (Math.abs(dx) > 0.5 || Math.abs(dy) > 0.5) box.scrollBy({ left: dx, top: dy, behavior: "instant" });
    }
  }

  /** The element that keyboard focus shows on. A pointer already points at what it presses, so nothing moves for it. */
  const focused = () => { const el = document.activeElement; return el && el !== document.body && el.matches(":focus-visible") ? el : undefined; };
  /** Shows what has focus now, and once more when sticky parts and the browser's own scrolling have settled. */
  function reveal() {
    const el = focused();
    if (!el) return;
    show(el);
    requestAnimationFrame(() => { if (focused() === el) { show(el); note(); } });
  }
  let inView = false;
  /** Whether what has focus is in the window at all. When the person has scrolled away from it, a change of size does not pull them back. */
  const note = () => { const r = focused()?.getBoundingClientRect(); inView = !!r && r.bottom > 0 && r.top < innerHeight; };

  /** What in `root` takes focus and can be seen, in order. */
  const controls = (root) => [...root.querySelectorAll('button, a[href], input, textarea, select, [tabindex="0"]')].filter((x) => !x.disabled && x.tabIndex >= 0 && (x.getAttribute("aria-disabled") !== "true" || x.ariaBusy === "true") && !x.closest("[inert]") && x.checkVisibility({ visibilityProperty: true }));
  /** The least room, in touch targets, for the part of an overlay that scrolls. With less, all of the overlay scrolls. */
  const LEAST = 2;
  /**
   * The part of an overlay that scrolls becomes a stop of its own, and the first one, while its first control is out of sight at its
   * top or it has none: otherwise the words before that could not be reached with a keyboard. The arrows scroll it.
   */
  function scrolls(body, label) {
    const panel = body.parentElement, fixed = !!panel.querySelector(":scope > .ds-overlay-actions"), more = (x) => x.scrollHeight > x.clientHeight + 1;
    const free = (x) => { if (x !== document.activeElement) for (const name of ["tabindex", "role", "aria-label"]) x.removeAttribute(name); };
    const measure = () => {
      if (!body.offsetWidth) return;
      const top = panel.scrollTop, had = [body, panel].find((x) => x === document.activeElement);
      panel.removeAttribute("data-rolls");
      if (fixed && more(body) && body.clientHeight < LEAST * parseFloat(getComputedStyle(body).getPropertyValue("--ds-size-touch"))) panel.setAttribute("data-rolls", "");
      const rolls = panel.hasAttribute("data-rolls"), box = rolls ? panel : body;
      if (rolls) { panel.scrollTop = top; free(body); } else if (fixed) free(panel);
      if (!more(box)) { free(box); return; }
      const at = box.getBoundingClientRect(), k = at.height / box.offsetHeight || 1, next = controls(box).find((x) => x !== box);
      if (!next || next.getBoundingClientRect().bottom - at.top + box.scrollTop * k > at.height + 1) { box.tabIndex = 0; box.setAttribute("role", "region"); if (label) box.setAttribute("aria-label", label); } else free(box);
      if (had && had !== box) (box.hasAttribute("tabindex") ? box : next)?.focus({ preventScroll: true }); // The other one scrolls now.
    };
    body.measure = measure;
    measure();
    const watch = new ResizeObserver(measure);
    for (const x of [panel.parentElement, body, ...body.children]) watch.observe(x);
  }

  if (window.document) {
    document.addEventListener("focusin", reveal);
    document.addEventListener("scroll", () => requestAnimationFrame(note), { capture: true, passive: true });
    addEventListener("resize", () => { if (inView) requestAnimationFrame(reveal); });
  }
  window.DSLibrary.focus = { cover, reveal, controls, scrolls };
})();
