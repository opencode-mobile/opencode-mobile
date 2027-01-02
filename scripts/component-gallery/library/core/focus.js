// What has keyboard focus can be seen: README.md, "Keyboard focus is always in view". One listener does it for every component and for
// the gallery's own bars. What the CSS pins is found by itself; a component only says what else lies over a scroll area (`cover`) and,
// where it is not the element itself, what shape shows its focus. One that takes a part away calls `leave` first.
(() => {
  /** Where the thing with focus is a small or unseen part of what is drawn as focused. */
  const SHAPES = [[".ds-listItem-hit", ".ds-listItem"], [".ds-actionTile-hit", ".ds-actionTile"], [".ds-card-hit", ".ds-card"], [".ds-miniPlayer-hit", ".ds-miniPlayer"], [".ds-table-sort", "th"], [".ds-reorder-handle", ".ds-reorder-item"], [".ds-native", "label, [data-ds]"], [".ds-slider-native", ".ds-slider"], [".ds-field-control", ".ds-field"], [".ds-codeInput-native", ".ds-codeInput"]];
  /** These bring whole pages or items to rest themselves. */
  const OWN_WAY = ".ds-carousel-row, .ds-imageViewer-pages, .ds-picker-wheel";
  /** What can take focus. The one list of it: the order of controls, what comes after one that goes, and Tab inside an overlay all read it. */
  const FOCUSABLE = 'button, a[href], input, textarea, select, details > summary:first-of-type, [tabindex="0"]';
  const covers = [];
  /** Says that `selector` lies over what scrolls without being pinned by its CSS: `y` for a bar or a button, `x` for a column. */
  const cover = (selector, axis = "y") => { covers.push({ selector, axis }); };
  cover(".ds-screenScaffold-floating > *");
  cover(".ds-screenScaffold-floats > :not(.ds-screenScaffold-floating) > *");
  cover(".ds-screenScaffold-floatingTop > *");
  cover(".ds-screenScaffold-bottomBar > *");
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

  let pinners;
  /** The selectors of every rule that pins something, so a new bar cannot be forgotten. */
  function findPinners() {
    const walk = (rules) => [...rules].flatMap((r) => [...(/^(sticky|fixed)$/.test(r.style?.position) && r.selectorText ? [r.selectorText] : []), ...(r.cssRules ? walk(r.cssRules) : [])]);
    return [...document.styleSheets].flatMap((sheet) => { try { return walk(sheet.cssRules); } catch (error) { console.warn("A stylesheet cannot be read, so what it pins may cover what has focus", error); return []; } });
  }
  /** What moves `x` along when it scrolls. */
  const scrollerOf = (x) => { for (let y = x.parentElement; y && y !== document.body; y = y.parentElement) if (/auto|scroll|hidden/.test(getComputedStyle(y).overflowY)) return y; return document.scrollingElement; };
  /** What the CSS keeps in place over `el`. A bar that comes after it on the page goes back below it when the page scrolls to it. */
  function pinnedOver(el) {
    pinners ??= findPinners();
    return pinners.length ? [...document.querySelectorAll(pinners.join())].flatMap((x) => {
      const { position, top, bottom, left, right } = getComputedStyle(x);
      if (position === "fixed") return [{ x, axis: "y" }];
      if (position !== "sticky") return [];
      const after = !!(el.compareDocumentPosition(x) & Node.DOCUMENT_POSITION_FOLLOWING), scroller = scrollerOf(x);
      return [...((top !== "auto" && !after) || (bottom !== "auto" && after) ? ["y"] : []), ...(left !== "auto" || right !== "auto" ? ["x"] : [])].map((axis) => ({ x, axis, scroller }));
    }) : [];
  }

  /** How far `from`..`to` has to move to be inside `low`..`high`. One that does not fit starts at the near end. With `keep` it stays as it is while it fills the room. */
  const missing = (from, to, low, high, keep) => (to - from > high - low ? (!keep || from > low || to < high ? from - low : 0) : from < low ? from - low : to > high ? to - high : 0);

  /**
   * Scrolls every scroller round `el` just enough to show all of its shape, clear of what lies over them. The bars of an outer scroller
   * are left to that one at first, since scrolling it clears them; what it had no room for is made up by the inner ones.
   */
  function show(el, keep) { for (const all of [false, true]) pass(el, keep, all); }
  /** Whether `el` is where `show` would put it. With `ring`, its ring too. */
  const clear = (el, ring = false) => !pass(el, true, true, ring ? "look" : "bare");
  /** Whether `box` is under a large title that has folded, which its start would unfold. */
  const folded = (box) => !!box.closest(".ds-screenScaffold")?.querySelector(':scope > .ds-screenScaffold-topBar > .ds-topBar[data-size="large"][data-state="scrolled"]:not([data-stays])');
  /** With `look` nothing scrolls. It says whether anything would. */
  function pass(el, keep, all, look) {
    const [, whole] = SHAPES.find(([part]) => el.matches(part)) ?? [], shape = (whole && el.closest(whole)) ?? el;
    const layer = el.closest(TOP_LAYER), css = getComputedStyle(el), ring = look === "bare" ? 0 : (parseFloat(css.getPropertyValue("--ds-focus-width")) || 0) + (parseFloat(css.getPropertyValue("--ds-focus-offset")) || 0);
    const over = [...covers.flatMap(({ selector, axis }) => [...(layer ?? document).querySelectorAll(selector)].map((x) => ({ x, axis }))), ...pinnedOver(el)].filter(({ x }) => !x.contains(el) && !x.closest("[inert]") && x.closest(TOP_LAYER) === layer && x.getClientRects().length);
    const boxes = scrollersOf(el);
    for (const [i, { box, x, y }] of boxes.entries()) {
      const page = box === document.scrollingElement, at = page ? { left: 0, top: 0, right: innerWidth, bottom: innerHeight } : box.getBoundingClientRect(), k = page ? 1 : at.width / box.offsetWidth || 1, pad = getComputedStyle(box);
      const own = (side) => (parseFloat(pad[`scrollPadding${side}`]) || 0) * k;
      const free = { left: at.left + own("Left"), right: at.right - own("Right"), top: at.top + own("Top"), bottom: at.bottom - own("Bottom") };
      let { left, right, top, bottom } = shape.getBoundingClientRect();
      for (const c of over) {
        const r = c.x.getBoundingClientRect(), pinned = box.contains(c.x);
        if (c.scroller && c.scroller !== box && box.contains(c.scroller)) continue; // It moves along with this one.
        if (page && c.x.closest(".ds-screenScaffold")?.contains(shape) && !c.scroller) continue; // So does a screen's own bar.
        if (!all && c.scroller && boxes.slice(i + 1).some((o) => o.box === c.scroller)) continue;
        if (c.axis === "y" && el.closest("thead")?.contains(c.x)) continue; // The header itself.
        if (c.axis === "x" ? !(pinned && x && c.x.closest("table") === el.closest("table")) : !(y && r.left < right && r.right > left && (!c.x.closest("table") || c.x.closest("table") === el.closest("table")))) continue;
        if (r.bottom <= free.top || r.top >= free.bottom || r.right <= free.left || r.left >= free.right) continue;
        const [low, high] = c.axis === "x" ? ["left", "right"] : ["top", "bottom"], first = r[low] + r[high] < at[low] + at[high];
        if (first) free[low] = Math.max(free[low], r[high]); else free[high] = Math.min(free[high], r[low]);
      }
      const heart = bottom - top > free.bottom - free.top && el.matches(".ds-picker-wheel") && (el.parentElement.dataset.rows === "all" ? el.querySelector('[aria-selected="true"]') : el.previousElementSibling); // Of a wheel that is too tall, the choice.
      if (heart) ({ top, bottom } = heart.getBoundingClientRect());
      // Room for the ring as well, where there is any.
      const by = (low, high, from, to) => { const room = Math.max(0, Math.min(ring * k, (free[high] - free[low] - (to - from)) / 2)); return missing(from - room, to + room, free[low], free[high], keep) / k; };
      const dx = x ? by("left", "right", left, right) : 0, back = y ? by("top", "bottom", top, bottom) : 0;
      // For the room of the ring alone a page does not go back to its start: that would unfold the title, which takes far more room.
      const dy = back < 0 && !page && top >= free.top - 0.5 && box.scrollTop + back < 1 && folded(box) ? 0 : back;
      if (Math.abs(dx) <= 0.5 && Math.abs(dy) <= 0.5) continue;
      if (look) return true;
      box.scrollBy({ left: dx, top: dy, behavior: "instant" });
    }
  }

  /** The element that keyboard focus shows on. A pointer already points at what it presses, so nothing moves for it. */
  const focused = () => { const el = document.activeElement; return el && el !== document.body && el.matches(":focus-visible") ? el : undefined; };
  /**
   * Whether what has focus is kept in view. It is from the moment it gets focus, whatever opens, closes, moves or changes size round it.
   * Only the reader ends that, by a scroll that leaves it out of view or cut off, and begins it again by one that shows all of it.
   */
  let held = false;
  let quiet = false, pointed = false;
  /** Shows what has focus now, and once more when sticky parts and the browser's own scrolling have settled. */
  function reveal(event) {
    const el = focused(), keep = event?.type !== "focusin" || pointed; // Only for focus that a key just moved does something tall go back to its start.
    if (!el || quiet) return;
    held = true;
    show(el, keep);
    stood = standing(el);
    requestAnimationFrame(() => { if (held && focused() === el) { show(el, keep); stood = standing(el); } });
  }
  /** Says that what moves in the next frames is a new layout and not the person: its scroll events, and what is measured again after it. */
  let settling = 0;
  function settle() {
    settling++;
    let frames = 4;
    const next = () => { if (--frames) requestAnimationFrame(next); else if (!--settling) stand(); };
    requestAnimationFrame(next);
  }
  const settled = () => !settling;
  /** Where `el` is: how far everything round it is scrolled, and its place in what they scroll, which a scroll alone does not change. */
  let stood;
  function standing(el) {
    const r = el.getBoundingClientRect(), at = { x: r.left, y: r.top }, scrolled = [];
    for (const { box } of scrollersOf(el)) {
      const k = box === document.scrollingElement ? 1 : box.getBoundingClientRect().width / box.offsetWidth || 1;
      at.x += box.scrollLeft * k; at.y += box.scrollTop * k;
      scrolled.push(box.scrollLeft, box.scrollTop);
    }
    return { el, ...at, scrolled: scrolled.join() };
  }
  const stand = () => { const el = focused(); stood = el && standing(el); };
  /** Something that ends by itself is moving: a part that opens or closes, a bar or a page that comes in. */
  const movements = () => document.getAnimations().filter((a) => a.playState === "running" && Number.isFinite(a.effect?.getComputedTiming().endTime)), moving = () => movements().length > 0;
  /** The reader scrolled while something was moving. Where that leaves what has focus is seen when the movement is over. */
  let adrift = false;
  /** When the reader last scrolled by wheel, finger or key. What runs on after it, as a flick does, is still theirs. */
  let hand = -Infinity;
  const HAND = 250;
  const byHand = () => { hand = performance.now(); };
  /**
   * Something scrolled. It was the reader when what has focus moved with it and is still at its place in the page. While something
   * opens that place changes by itself, sometimes before the scroll is heard, and then the reader's hand says it.
   */
  function scrolled() {
    const el = focused();
    if (!el || quiet || !settled()) return;
    const was = stood, now = stood = standing(el);
    if (was?.el !== el || was.scrolled === now.scrolled) return;
    const alone = Math.abs(was.x - now.x) <= 2 && Math.abs(was.y - now.y) <= 2, theirs = performance.now() - hand < HAND;
    if (!alone && !theirs) return;
    if (theirs) byHand();
    adrift = moving();
    held = !adrift && clear(el);
    if (adrift) Promise.allSettled(movements().map((a) => a.finished)).then(land); // Nothing else may change then, so nothing else would call.
  }
  /** The movement in which the reader scrolled is over. In a layout that is only just changing nothing can be said, and the reader's place counts. */
  function land() {
    const el = focused();
    if (!adrift || moving()) return;
    adrift = false;
    held = !!el && settled() && clear(el);
  }
  /** What is round it changed, or is still moving. What is kept in view goes back into it, unless that was just tried and there is no room. */
  let tried, waiting = 0;
  /** Leaves what has focus where it is until the function that this returns is called: a new width is not laid out in one go. */
  const wait = () => { waiting++; return () => { if (!--waiting) follow(); }; };
  function follow() {
    const el = focused();
    if (!el || quiet || waiting) return;
    land();
    if (held && !clear(el, true)) {
      const place = () => { const { x, y, scrolled: at } = standing(el); return [Math.round(x), Math.round(y), at, innerWidth, innerHeight].join(); };
      if (tried?.el !== el || tried.place !== place()) { show(el, true); tried = { el, place: place() }; }
    }
    if (settled()) stand();
  }
  /** Runs `redraw`, which puts focus and the scrollers back as they were, without moving anything by itself. What has focus is brought into view after it only when it was kept in view before. */
  function redrawing(redraw) {
    const was = held;
    quiet = true;
    try { redraw(); } finally { quiet = false; }
    held = was;
    if (was) reveal();
  }

  /* ---------- What goes away ---------- */
  const usable = (x) => !x.disabled && !x.closest("[inert]") && x.checkVisibility({ visibilityProperty: true });
  /** The screen, the overlay or the page that `el` is on: focus does not leave it. */
  const homeOf = (el) => { let at = el.closest(TOP_LAYER); for (let x = el; !at && x; x = x.parentElement?.closest(".ds-screenScaffold")) if (x.matches(".ds-screenScaffold") && !x.parentElement?.closest(".ds-screenScaffold")) at = x.parentElement; return at ?? document.body; };
  /** The control that comes after `part` in reading order, or the one before when there is none, or else what scrolls round it. */
  function beside(part) {
    const all = controls(homeOf(part)).filter((x) => !part.contains(x) && !x.contains(part)), where = (x) => part.compareDocumentPosition(x);
    return all.find((x) => where(x) & Node.DOCUMENT_POSITION_FOLLOWING) ?? all.findLast((x) => where(x) & Node.DOCUMENT_POSITION_PRECEDING) ?? part.parentElement?.closest("[tabindex]");
  }
  /** Call this before `part` goes away: focus that is in it moves to what comes after it. */
  function leave(part) { if (part.contains(document.activeElement)) beside(part)?.focus({ preventScroll: true }); }
  /**
   * `el` had focus and is not drawn any more. A component that knows a better place than the next control handles the `ds-gone` event:
   * it moves focus and prevents the default. `order` is what took focus round it, for one that is no longer on the page.
   */
  function gone(el, order = []) {
    if (el.isConnected) { if (el.dispatchEvent(new CustomEvent("ds-gone", { bubbles: true, cancelable: true }))) beside(el)?.focus({ preventScroll: true }); return; }
    const at = order.indexOf(el), left = (x) => x.isConnected && x.tabIndex >= 0 && usable(x);
    (order.slice(at + 1).find(left) ?? order.slice(0, Math.max(0, at)).findLast(left) ?? document.querySelector("h1[tabindex]"))?.focus({ preventScroll: true });
  }

  /** What in `root` takes focus and can be seen, in order. */
  const controls = (root) => [...root.querySelectorAll(FOCUSABLE)].filter((x) => !x.disabled && x.tabIndex >= 0 && (x.getAttribute("aria-disabled") !== "true" || x.ariaBusy === "true") && !x.closest("[inert]") && x.checkVisibility({ visibilityProperty: true }));
  /** The least room, in touch targets, for the part of an overlay that scrolls. With less, all of the overlay scrolls. */
  const LEAST = 2;
  /**
   * The part of an overlay that scrolls becomes a stop of its own, and the first one, while its first control is out of sight at its
   * top or it has none: otherwise the words before that could not be reached with a keyboard. The arrows scroll it.
   */
  function scrolls(body, label) {
    const panel = body.parentElement, fixed = !!panel.querySelector(":scope > :is(.ds-overlay-actions, .ds-overlay-foot)"), more = (x) => x.scrollHeight > x.clientHeight + 1;
    const free = (x) => { if (x !== document.activeElement) for (const name of ["tabindex", "role", "aria-label"]) x.removeAttribute(name); };
    const measure = () => {
      if (!body.offsetWidth || body.closest('[data-set-too-tall="cut"]')) return;
      const top = panel.scrollTop, had = [body, panel].find((x) => x === document.activeElement);
      panel.removeAttribute("data-rolls");
      if (fixed && more(body) && body.clientHeight < LEAST * parseFloat(getComputedStyle(body).getPropertyValue("--ds-size-touch"))) {
        const pinned = panel.matches(".ds-dialog-panel") && panel.querySelector(":scope > .ds-overlay-actions"), least = parseFloat(getComputedStyle(body).getPropertyValue("--ds-size-touch"));
        // A Dialog keeps its buttons in view while there is room for one target over them.
        panel.setAttribute("data-rolls", pinned && panel.clientHeight - pinned.offsetHeight >= least ? "over" : "");
      }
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
    for (const type of ["pointerdown", "keydown"]) document.addEventListener(type, () => { pointed = type === "pointerdown"; }, { capture: true, passive: true });
    // The net under all of this: whatever takes the focused control away, by a script, a style or a change of size, focus goes on from there.
    let last, waiting = false;
    document.addEventListener("focusin", ({ target }) => { last = { el: target, order: [...homeOf(target).querySelectorAll(FOCUSABLE)] }; });
    document.addEventListener("focusout", ({ target }) => queueMicrotask(() => { if (last?.el === target && document.activeElement === document.body && target.isConnected && usable(target)) last = undefined; })); // The person pressed on nothing.
    const check = () => {
      waiting = false;
      const now = document.activeElement;
      if (!last || (now !== document.body && now !== last.el)) return;
      if (last.el.isConnected && usable(last.el)) { // It is still there. What grows or shrinks round it may push it out of sight, on every frame until that comes to rest.
        follow();
        if (moving()) soon();
        return;
      }
      const { el, order } = last;
      last = undefined;
      gone(el, order);
    };
    const soon = () => { if (last && !waiting) { waiting = true; requestAnimationFrame(check); } };
    new MutationObserver(soon).observe(document, { subtree: true, childList: true, attributes: true });
    document.addEventListener("transitionrun", soon); // One that a pointer or a media query starts changes nothing in the document.
    addEventListener("resize", soon);
    for (const type of ["wheel", "touchmove"]) document.addEventListener(type, byHand, { capture: true, passive: true });
    document.addEventListener("keydown", (e) => { if (/^(Arrow(Up|Down|Left|Right)|Page(Up|Down)|Home|End)$/.test(e.key)) byHand(); }, { capture: true, passive: true });
    document.addEventListener("scroll", scrolled, { capture: true, passive: true });
    addEventListener("resize", () => { settle(); if (held) requestAnimationFrame(() => { if (held) reveal(); }); });
  }
  window.DSLibrary.focus = { FOCUSABLE, cover, reveal, redrawing, controls, scrolls, leave, gone, settle, settled, wait };
})();
