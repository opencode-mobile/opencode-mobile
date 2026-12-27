// Keeps what a person did on a page while the page is drawn again in another style, theme, mode or text size: text typed, controls
// changed, what is open, focus and the place in every scroller. A style changes how a page is drawn but not what is on it, so the
// nth control before is the nth control after. What a sample screen changes beyond its controls is in live.js.
(() => {
  const { components } = window.DSLibrary;
  const SCROLLERS = '[role="region"][tabindex], .ds-chips, .ds-tabs-list, .ds-buttonGroup[data-layout="scroll"], .ds-bottomSheet-body, textarea';
  const PAGE_PARTS = ".lib-specimen, .lib-block, .lib-token, .lib-part, .lib-phone, .lib-card";
  const FOCUSABLE = "button, a, input, textarea, summary, [tabindex]";
  const all = (root, selector) => [...root.querySelectorAll(selector)];

  /** Where a scroller is: at an end, or by the part at its top edge, because parts differ in height between styles. */
  function readPlace({ scrollLeft: left, scrollTop: top, scrollHeight, clientHeight }, parts, line) {
    const at = parts.findIndex((x) => x.getBoundingClientRect().bottom > line);
    return { left, top, end: top > 0 && top + clientHeight >= scrollHeight - 2, at, offset: at < 0 ? 0 : parts[at].getBoundingClientRect().top - line };
  }
  function writePlace(el, parts, line, was) {
    el.scrollLeft = was.left;
    if (!was.top) return;
    if (was.end) { el.scrollTop = el.scrollHeight; return; }
    el.scrollTop = was.top;
    const part = parts[was.at];
    if (part) el.scrollTop += part.getBoundingClientRect().top - line - was.offset;
  }

  /** What was done in `root`, which holds the same things in the same order whenever its page is drawn. */
  const read = (root) => ({
    inputs: all(root, "input, textarea").map((x) => ({ value: x.value, checked: x.checked, mixed: x.indeterminate })),
    open: all(root, "details").map((x) => x.open),
    parts: [...components].filter(([, def]) => def.keep).map(([id, def]) => [id, all(root, `[data-ds="${id}"]`).map((el) => def.keep.read(el))]),
    scrollers: all(root, SCROLLERS).map((el) => (el.scrollTop || el.scrollLeft ? readPlace(el, all(el, "[data-ds]"), el.getBoundingClientRect().top) : undefined)),
    focus: all(root, FOCUSABLE).indexOf(document.activeElement),
    caret: root.contains(document.activeElement) && typeof document.activeElement.selectionStart === "number" ? [document.activeElement.selectionStart, document.activeElement.selectionEnd] : undefined,
  });

  /** Puts back what read() found, after the components of `root` have their behaviour. */
  function write(root, was) {
    all(root, "input, textarea").forEach((x, i) => {
      const old = was.inputs[i];
      if (!old || (x.value === old.value && x.checked === old.checked && x.indeterminate === old.mixed)) return;
      x.value = old.value; x.checked = old.checked; x.indeterminate = old.mixed;
      x.dispatchEvent(new Event("input", { bubbles: true })); // A slider moves its thumb, a text area counts, the list filters.
    });
    all(root, "details").forEach((x, i) => { if (was.open[i] !== undefined) x.open = was.open[i]; });
    // One that opens parts of its own goes first, because those are counted too.
    const parts = was.parts.toSorted(([a], [b]) => !!components.get(b).keep.first - !!components.get(a).keep.first);
    for (const [id, values] of parts) all(root, `[data-ds="${id}"]`).forEach((el, i) => { if (i < values.length) components.get(id).keep.write(el, values[i]); });
    if (was.focus >= 0) {
      const el = all(root, FOCUSABLE)[was.focus];
      el?.focus({ preventScroll: true });
      if (el && document.activeElement !== el) window.DSLibrary.focus.gone(el); // The new layout does not show it.
      else if (was.caret) el?.setSelectionRange?.(...was.caret);
    }
    all(root, SCROLLERS).forEach((el, i) => { if (was.scrollers[i]) writePlace(el, all(el, "[data-ds]"), el.getBoundingClientRect().top, was.scrollers[i]); });
  }

  /** Where the reader is on the page: `scroller` moves it, `root` holds its parts and `line` is where in the window they start to show. */
  const readPage = ({ scroller, root, line }) => readPlace(scroller, all(root, PAGE_PARTS), line);
  const writePage = ({ scroller, root, line }, was) => writePlace(scroller, all(root, PAGE_PARTS), line, was);

  window.DSLibrary.keep = { read, write, readPage, writePage };
})();
