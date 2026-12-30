// README, "A number never breaks in the middle". The pattern is the one in samples/numbers.json, which every platform tests against.
(() => {
  // No \s and no \d: they do not mean the same in every language's regular expressions.
  const SPACE = "\\u0020\\u00A0\\u2009\\u202F\\t\\n\\r", TIGHT = "[\\u00A0\\u2009\\u202F]?", SIGN = "[+\\-−±~≈<>≤≥]?", CLOSE = "[)\\]}\"'”’».,;:!?…]*";
  const UNITS = "\\p{Sc}|%|‰|[A-Z]{3}|°[CF]?|(?:mm|cm|km|m)[²³]?|km/h|m/s|mph|ft|yd|mi|ml|cl|dl|l|L|mg|kg|g|oz|lb|ms|sec|min|hrs?|h|s|kB|KB|MB|GB|TB|Mbit/s|Mbps|kWh|Wh|kW|MW|W|mAh|kHz|MHz|GHz|Hz|kcal|cal|kJ|bpm";
  const DIGITS = "(?:\\p{Nd}{1,3}(?:[\\u0020\\u00A0\\u2009\\u202F]\\p{Nd}{3})+(?!\\p{Nd})|\\p{Nd}+)(?:[.,'’:/\\-–−·٫٬]\\p{Nd}+)*";
  const CORE = `${SIGN}(?:(?:[A-Z]{0,3}\\p{Sc}|[A-Z]{3})${TIGHT})?${SIGN}${DIGITS}(?:${TIGHT}(?:\\p{Sc}|[\\p{L}°%‰′″²³/]{1,5}))?`;
  /** Group 1 is the number without the unit that a space parts from it. */
  const NUMBER = `(?<![^${SPACE}(\\[\\{"'“‘«„])(?:(?:[A-Z]{0,3}\\p{Sc}|[A-Z]{3})[\\u0020\\u00A0])?(${CORE})(?:[\\u0020\\u00A0](?:${UNITS})(?![\\p{L}\\p{N}])${CLOSE}|${CLOSE})(?![^${SPACE}])`;
  /** Where the numbers of `text` are: { from, to, digits: [from, to] }, `digits` without a unit that a space parts from the number. */
  const numbersIn = (text) => [...text.matchAll(new RegExp(NUMBER, "gu"))].map((m) => { const at = m.index + (m[0].startsWith(m[1]) ? 0 : m[0].search(/[  ]/) + 1); return { from: m.index, to: m.index + m[0].length, digits: [at, at + m[1].length] }; });

  /** The box whose lines the words of `node` are on. */
  const boxOf = (node) => { let el = node.parentElement; while (el && /^(inline|contents)$/.test(getComputedStyle(el).display)) el = el.parentElement; return el; };
  const breaks = (el) => { const css = getComputedStyle(el); return css.overflowWrap !== "normal" && !/^(nowrap|pre)$/.test(css.whiteSpace); };
  const wrap = (node, from, to, name) => { const part = document.createElement(name), range = document.createRange(); range.setStart(node, from); range.setEnd(node, to); range.surroundContents(part); return part; };

  /** Puts elements round the numbers of a text node, last one first. */
  function mark(node) {
    for (const { from, to, digits } of numbersIn(node.data).reverse()) {
      const whole = wrap(node, from, to, "ds-number");
      wrap(whole.firstChild, digits[0] - from, digits[1] - from, "ds-digits");
    }
  }
  const textsIn = (box) => {
    const walk = document.createTreeWalker(box, NodeFilter.SHOW_TEXT), found = [];
    while (walk.nextNode()) if (/\p{Nd}/u.test(walk.currentNode.data) && !walk.currentNode.parentElement.closest("script, style, svg, textarea, [contenteditable], ds-number")) found.push(walk.currentNode);
    return found;
  };

  let watching;
  const watch = (box) => (watching ??= new ResizeObserver((entries) => entries.forEach((entry) => fit(entry.target)))).observe(box);
  // A number that is kept on one line can hold its box open when the page gets narrower, so the box alone would not tell. What it stands in does.
  const round = new WeakSet();
  let watchingRound;
  const watchRound = (box) => {
    watchingRound ??= new ResizeObserver((entries) => new Set(entries.flatMap(({ target }) => [...target.querySelectorAll("ds-number")].map(boxOf))).forEach((x) => x && fit(x)));
    for (let el = box.parentElement; el?.closest(".ds-root"); el = el.parentElement) if (!round.has(el)) { round.add(el); watchingRound.observe(el); }
  };
  const seen = new WeakMap();
  function fit(box) {
    const css = getComputedStyle(box), scale = box.getBoundingClientRect().width / box.offsetWidth;
    if (!scale) return;
    box.removeAttribute("data-fit");
    const own = () => [...box.querySelectorAll("ds-number")].filter((x) => boxOf(x) === box);
    for (const x of own()) x.removeAttribute("data-keep");
    const size = parseFloat(css.fontSize), room = box.clientWidth - parseFloat(css.paddingInlineStart) - parseFloat(css.paddingInlineEnd), key = [room, size, box.textContent].join("|");
    const tall = parseFloat(css.lineHeight), draw = (share) => {
      box.toggleAttribute("data-fit", share < 1);
      box.style.setProperty("--fit", `${Math.floor(size * share * 100) / 100}px`);
      box.style.setProperty("--fit-line", `${tall * share}px`);
    };
    const again = seen.get(box);
    if (again?.key !== key) {
      if (!own().length) {
        const broken = (node) => numbersIn(node.data).some(({ from, to }) => { const range = document.createRange(); range.setStart(node, from); range.setEnd(node, to); return range.getClientRects().length > 1; });
        const texts = textsIn(box).filter((node) => boxOf(node) === box);
        if (!breaks(box) || !texts.some(broken)) return void seen.set(box, { key, keeps: [] });
        // In a flex or grid box bare words are an item of their own. They get an element that stands in its place, and that is the box.
        if (/flex|grid/.test(css.display)) { seen.set(box, { key, keeps: [] }); return texts.forEach((node) => watch(wrap(node, 0, node.length, "ds-words"))); }
        texts.forEach(mark);
      }
      // The least a text shrinks to is its size at 100% text. Widths are measured at each size: a system font is not equally wide at all of them.
      const least = Math.min(1, 1 / window.DSLibrary.textScale(box)), wide = (x) => x.getBoundingClientRect().width / scale, fits = (x) => wide(x) <= room + 0.01;
      const numbers = own();
      for (const x of numbers) x.dataset.keep = "whole";
      draw(least);
      const keeps = numbers.map((x) => (fits(x) ? "whole" : fits(x.querySelector("ds-digits")) ? "digits" : "none")), kept = numbers.map((x, i) => ({ whole: x, digits: x.querySelector("ds-digits") })[keeps[i]]).filter(Boolean);
      let share = 1;
      for (let i = 0; i < 6; i++) {
        draw(share);
        const most = Math.max(0, ...kept.map(wide));
        if (share === least || most <= room + 0.01) break;
        share = Math.max(least, share * room / most);
      }
      seen.set(box, { key, keeps, share });
    }
    const { keeps, share } = seen.get(box);
    own().forEach((x, i) => { x.dataset.keep = keeps[i]; });
    if (keeps.length) { draw(share); watchRound(box); }
  }
  /** README, "A number with its sign keeps its order": in right-to-left the parts of a number, such as its sign and its unit, are set apart from the text round them and read as the first letter does. */
  function keepOrder(el) {
    for (const node of textsIn(el)) {
      const parent = node.parentElement;
      if (getComputedStyle(parent).direction !== "rtl") continue;
      const parts = numbersIn(node.data).map(({ from, to }) => [from, from + node.data.slice(from, to).replace(/[)\]}"'”’».,;:!?…]+$/u, "").length]).filter(([from, to]) => /[^\p{Nd}.,:'’/]/u.test(node.data.slice(from, to)));
      if (!parts.length) continue;
      // In a flex or grid box each piece would be an item of its own.
      if (/flex|grid/.test(getComputedStyle(parent).display) && node.data.trim().length !== parts[0][1] - parts[0][0]) wrap(node, 0, node.length, "ds-words");
      for (const [from, to] of parts.reverse()) wrap(node, from, to, "ds-order");
    }
  }
  /** Keeps every number in `el` on one line for as long as it is on the page. */
  function keepNumbers(el) {
    keepOrder(el);
    for (const box of new Set(textsIn(el).map(boxOf).filter(Boolean))) watch(box);
  }
  /** README, "`maxLines` cuts words": the attributes of a text that is cut after `lines`, and may shrink to `least` of its size first. */
  const cutTo = (lines, least = 1) => (lines ? ` data-max-lines="${lines}" data-min-scale="${least}" style="--ds-max-lines:${lines}"` : "");
  /** Makes such a text just small enough to fit, down to its `least`. */
  function shrink(el) {
    const least = parseFloat(el.dataset.minScale);
    el.style.removeProperty("font-size"); el.style.removeProperty("line-height");
    if (!(least < 1) || !el.clientHeight) return;
    const css = getComputedStyle(el), size = parseFloat(css.fontSize), line = parseFloat(css.lineHeight);
    for (let share = 1; share > least && (el.scrollHeight > el.clientHeight + 1 || el.scrollWidth > el.clientWidth + 1);) {
      share = Math.max(least, share - 0.02);
      el.style.fontSize = `${size * share}px`; el.style.lineHeight = `${line * share}px`;
    }
  }
  /** Shrinks every such text in `root` now, and again when its box gets another width. */
  function keepLines(root) {
    for (const el of root.querySelectorAll("[data-max-lines]")) {
      let width;
      new ResizeObserver(() => { const now = el.parentElement.clientWidth; if (now !== width) { width = now; shrink(el); } }).observe(el.parentElement);
    }
  }
  Object.assign(window.DSLibrary, { NUMBER, numbersIn, keepNumbers, cutTo, keepLines });
})();
