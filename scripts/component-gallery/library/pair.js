// Compare shows one page in two styles, A and B, and it has one state: what a person does in one side is done in the other at once.
// shared/design-system/playground.md, "Compare". What belongs to a hand stays with the side the hand is on: focus, a press, a drag until
// it ends and how far something inside is scrolled. The other side is marked `data-echo`, and nothing in it takes focus by itself.
(() => {
  const { keep } = window.DSLibrary;
  const all = (root, selector) => [...root.querySelectorAll(selector)], same = (a, b) => JSON.stringify(a) === JSON.stringify(b);

  /* ---------- What is open ---------- */
  // An overlay of a specimen is the browser's own dialog or popover, or a list of its component (`el.pop`). A hint follows the pointer, so it is not one.
  const layersOf = (root) => all(root, "dialog.ds-overlay, [popover]:not([role=tooltip])"), popsOf = (root) => all(root, "[data-ds]").filter((x) => x.pop);
  const isOpen = (x) => (x.matches("dialog") ? x.open : x.matches(":popover-open"));
  const setOpen = (x, on) => { if (x.matches("dialog")) { if (on) x.parentElement.querySelector(":scope > .ds-button").click(); else x.close(); } else if (on) x.showPopover(); else x.hidePopover(); };
  const openIn = (root) => ({ layers: layersOf(root).map(isOpen), pops: popsOf(root).map((x) => x.pop.read()) });
  /** Of two sides both can be open, but the browser keeps one automatic popover open at a time. So theirs are not automatic, and pairUp() does what the browser would. */
  const tame = (root) => { if (root.closest(".lib-half")) for (const x of layersOf(root)) if (x.popover === "auto") x.popover = "manual"; };
  /** Opens and closes in `root` what is not as `was` says. What opens this way does not take focus. */
  function openAs(root, was) {
    tame(root);
    const now = openIn(root);
    layersOf(root).forEach((x, i) => {
      if (was.layers[i] === undefined || now.layers[i] === was.layers[i]) return;
      const had = document.activeElement;
      x.dataset.quiet = "";
      setOpen(x, was.layers[i]);
      setTimeout(() => x.removeAttribute("data-quiet"), 100); // A popover says that it opened a moment later.
      if (document.activeElement !== had && had?.isConnected) had.focus({ preventScroll: true });
    });
    popsOf(root).forEach((x, i) => { if (was.pops[i] !== undefined && now.pops[i] !== was.pops[i]) x.pop.write(was.pops[i]); });
  }

  /**
   * `sides` are two of `{ name, el, frame }`: the element that shows a style, and on a sample screen its frame, with what live.js gave as
   * `live`. `redraw(side)` draws a screen again from its memory, which both frames share. `hand` is the name of the side the person was on,
   * and `took(name)` hears of the other one.
   */
  function pairUp(sides, { redraw, hand: first, took }) {
    const off = new AbortController(), listen = (type, does) => document.addEventListener(type, does, { capture: true, signal: off.signal });
    let hand = sides.find((s) => s.name === first) ?? sides[0], pressed = false, writing = false, last;
    const echo = () => sides.find((s) => s !== hand), sideOf = (x) => sides.find((s) => s.el.contains(x));
    const mark = () => { for (const s of sides) s.el.toggleAttribute("data-echo", s !== hand); };
    const stateOf = ({ el, frame }) => { const { inputs, open, parts } = keep.read(el); return JSON.stringify([inputs, open, parts, openIn(el), frame?.memory]); };

    /** Makes the other side as this one is, without moving focus. */
    function follow() {
      const to = echo(), was = keep.read(hand.el), had = document.activeElement, memory = JSON.stringify(hand.frame?.memory);
      writing = true;
      try {
        if (to.frame && to.drew !== memory) {
          redraw(to);
          tame(to.el);
          if (hand.said) to.frame.live?.say(...hand.said, true);
        }
        for (const s of sides) s.drew = memory;
        for (let tries = 0; tries < 2 && !same(shared(keep.read(to.el)), shared(was)); tries++) keep.follow(to.el, was); // Once more when that opened a part with controls of its own.
        openAs(to.el, openIn(hand.el));
      } finally {
        writing = false;
        if (document.activeElement !== had && had?.isConnected) had.focus({ preventScroll: true });
      }
    }
    const shared = ({ inputs, open, parts }) => [inputs, open, parts];
    function sync() {
      if (pressed || writing) return;
      const now = stateOf(hand);
      if (now === last) return;
      follow();
      last = now;
    }
    const take = (side) => { if (!side || side === hand || writing) return; sync(); hand = side; last = stateOf(hand); mark(); took(hand.name); };

    const watch = new MutationObserver((records) => { if (records.some((r) => hand.el.contains(r.target))) sync(); });
    for (const { el } of sides) watch.observe(el, { subtree: true, childList: true, attributes: true, characterData: true });
    // The value of an input is not in the document, so no mutation tells of it.
    for (const type of ["input", "change", "toggle", "close"]) listen(type, (e) => { if (hand.el.contains(e.target)) queueMicrotask(sync); });
    listen("pointerdown", (e) => { const side = sideOf(e.target); take(side); pressed = !!side; if (side) dismiss(e.target); }); // The tool's own controls close nothing, so what is open can be seen in the next style.
    for (const type of ["pointerup", "pointercancel"]) listen(type, () => { if (!pressed) return; setTimeout(() => { pressed = false; sync(); }); }); // After what the release itself does.
    listen("keydown", (e) => {
      take(sideOf(e.target));
      const dialog = e.key === "Tab" && document.activeElement?.closest("dialog[open]");
      if (dialog && hand.el.contains(dialog)) window.DSLibrary.parts.trap(dialog, e); // As the browser does for a modal one.
      if (e.key !== "Escape" || e.defaultPrevented) return;
      const top = layersOf(hand.el).filter(isOpen).at(-1);
      if (!top) return;
      e.preventDefault();
      const inside = top.contains(document.activeElement);
      setOpen(top, false);
      if (inside || document.activeElement === document.body) (openerOf(top) ?? top.parentElement.querySelector("button"))?.focus({ preventScroll: true });
    });
    listen("focusin", (e) => { if (!writing) take(sideOf(e.target)); });

    const openerOf = (x) => all(hand.el, "button").find((b) => b.popoverTargetElement === x);
    for (const { el } of sides) tame(el);
    /** A press outside of an open popover closes it. A Snackbar goes by itself. */
    const dismiss = (target) => { for (const x of layersOf(hand.el)) if (x.popover && isOpen(x) && !x.matches(".ds-snackbar-float") && !x.contains(target) && !openerOf(x)?.contains(target)) x.hidePopover(); };

    mark();
    for (const s of sides) s.drew = JSON.stringify(s.frame?.memory);
    last = stateOf(hand);
    return {
      sync,
      /** A Snackbar came or went on `frame`. */
      told(frame, said) {
        for (const s of sides) s.said = said;
        const to = sides.find((s) => s.frame !== frame).frame;
        if (writing || !to.live) return;
        if (said) to.live.say(...said, true); else to.live.hush(true);
      },
      stop() { off.abort(); watch.disconnect(); for (const { el } of sides) el.removeAttribute("data-echo"); },
    };
  }

  Object.assign(window.DSLibrary, { pairUp, layers: { read: openIn, write: openAs } });
})();
