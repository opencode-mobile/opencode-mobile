// Layout. Recipe: ../README.md
(() => {
  const { define, esc } = window.DSLibrary;

  // Stand-ins for the specimens. A real screen passes its own components.
  const text = (ctx, role, value, tone = "default") => ctx.render("text", { role, tone, text: value });
  const cell = (ctx, value) => ctx.render("surface", { content: text(ctx, "label", value) });
  const NOTES = ["Pack the small tent", "Book the early train", "Charge the camera", "Fill two bottles", "Check the tide table", "Bring a paper map", "Call the campsite", "Leave the key next door"];
  const notes = (ctx) => ctx.stack(NOTES.map((n) => cell(ctx, n)), { gap: "sm" });

  /** How far down a wash reaches. */
  const WASH = { regular: "320px", short: "240px", page: "100%" };
  /** The widths from which a screen has a side, and from which that may be expanded. */
  const WINDOW = { medium: 600, expanded: 840 };

  /** The places along the bottom edge beside the end corner, in reading order. */
  const FLOATS = ["floatingStart", "floatingCenter", "floating", "floatingBar"];
  /** The width a field in a floating row needs before a Button beside it may keep its label. */
  const FIELD = 160;
  /** Drops the labels of the Buttons in a floating row, from the end, until its field has room. One without a glyph keeps its label. */
  const fitRow = (row) => {
    const field = row.querySelector(":scope > :is(.ds-field, .ds-searchField)"), buttons = [...row.querySelectorAll(":scope > .ds-button")];
    for (const x of buttons) x.removeAttribute("data-no-label");
    if (field) for (const x of buttons.filter((x) => x.querySelector(".ds-glyph")).reverse()) { if (field.offsetWidth >= FIELD) break; x.toggleAttribute("data-no-label", true); }
  };
  /** The middle place goes above the corners when the three do not fit on one line. */
  const fitLine = (floats) => {
    const css = getComputedStyle(floats), step = parseFloat(css.getPropertyValue("--ds-space-sm")), [start, center, end] = ["Start", "Center", ""].map((x) => floats.querySelector(`:scope > .ds-screenScaffold-floating${x}`));
    const wide = (x) => (x && !x.querySelector(":scope > :is(.ds-miniPlayer, .ds-snackbar)") ? Math.max(0, ...[...x.children].map((y) => y.offsetWidth)) + step : 0);
    floats.toggleAttribute("data-center-above", !!center && wide(start) + wide(center) + wide(end) - step > floats.clientWidth - 2 * parseFloat(css.getPropertyValue("--ds-screenScaffold-padX")));
  };
  const round = (ctx, glyph, labelContent) => ctx.render("fab", { label: "icon", size: "small", glyph, labelContent });
  const finder = (ctx) => ctx.render("searchField", { state: "empty", placeholder: "Find a thing", accessibilityLabel: "Find a thing" });
  const FLOATING = [
    ["floatingStart", (ctx) => ({ floatingStart: round(ctx, "compose", "Ask a friend") })],
    ["floatingCenter", (ctx) => ({ floatingCenter: ctx.render("fab", { size: "small", label: "extended", glyph: "grid", labelContent: "Tie a bundle" }) })],
    ["floatingBar, a field between two round buttons", (ctx) => ({ floatingBar: round(ctx, "filter", "Filter") + finder(ctx) + round(ctx, "plus", "Add item") })],
    ["floatingBar, a field and a Button", (ctx) => ({ floatingBar: finder(ctx) + ctx.render("button", { emphasis: "secondary", leadingIcon: "filter", label: "Only what is missing" }) })],
    ["floatingTop", (ctx) => ({ floatingTop: ctx.render("surface", { level: "raised", content: text(ctx, "label", "Two days to go") }) })],
    ["all together", (ctx) => ({ floatingTop: finder(ctx), floatingStart: round(ctx, "compose", "Ask a friend"), floatingCenter: round(ctx, "grid", "Tie a bundle"), floating: round(ctx, "plus", "Add item"), floatingBar: ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: "List", buttons: [{ label: "Share" }, { label: "Print", emphasis: "secondary" }] }) })],
    ["start place: side", (ctx) => ({ startPlace: "side", floatingStart: round(ctx, "compose", "Ask a friend") })],
    ["attached, both corners", (ctx) => ({ floatingEdge: "attached", floatingStart: round(ctx, "compose", "Ask a friend"), floating: round(ctx, "plus", "Add item") })],
  ];
  define({
    id: "screenScaffold",
    wide: true,
    extra: [{ title: "wash", items: ["regular", "short", "page"].map((washReach) => ({ label: washReach, props: { wash: "#2B2D5B", washReach } })) }, { title: "floating places", items: FLOATING.map(([label, make]) => ({ label, make: (ctx) => ({ floating: "", ...make(ctx) }) })) }],
    // Slots are HTML. The top and bottom bars run edge to edge and bring their own padding; content gets padX.
    // `foot` is the content's last part, which `placement: spread` puts at the bottom edge.
    // `wash` is a colour that fades down from the top edge, behind everything, and scrolls away with the content.
    // `floating` is the end corner of the bottom edge, `floatingStart` the start corner and `floatingCenter` its middle. `floatingBar` is a row over it,
    // `floatingTop` one under the top bar. They draw nothing themselves.
    // With no `content` it draws a sample screen. The specimen's phone shape comes from layout.css, not from the component.
    render(p, ctx) {
      const fill = p.placement === "fill";
      const slots = p.content !== undefined ? p : {
        topBar: `<div class="ds-screenScaffold-sampleBar">${text(ctx, "title", "Packing list")}${ctx.render("iconButton", { glyph: "search", accessibilityLabel: "Search", emphasis: "tertiary" })}</div>`,
        content: p.placement === "top" || fill ? notes(ctx) : cell(ctx, NOTES[0]),
        foot: p.placement === "spread" ? cell(ctx, NOTES[7]) : "",
        bottomBar: `<div class="ds-screenScaffold-sampleBar">${ctx.render("button", { label: "Share list", width: "fill" })}</div>`,
        floating: p.placement === "top" ? ctx.render("fab", { labelContent: "Add item" }) : "",
        ...Object.fromEntries(Object.entries(p).filter(([, v]) => v !== undefined)),
      };
      const placed = (p.placement === "top" || p.placement === "fill") && !slots.foot ? slots.content : `<div class="ds-screenScaffold-place"><div>${slots.content}</div>${slots.foot ? `<div>${slots.foot}</div>` : ""}</div>`;
      const slot = (name) => (slots[name] ? `<div class="ds-screenScaffold-${name}">${slots[name]}</div>` : "");
      // The end corner alone stands as it always did. With another place filled, all of them are laid out together.
      const side = p.startPlace === "side" && slots.floatingStart ? slot("floatingStart") : "", places = FLOATS.filter((name) => !side || name !== "floatingStart");
      const floats = side + (places.some((name) => name !== "floating" && slots[name]) ? `<div class="ds-screenScaffold-floats">${places.map(slot).join("")}</div>` : slot("floating"));
      const wash = p.wash ? `<div class="ds-screenScaffold-wash" style="--wash:${esc(p.wash)};height:${WASH[p.washReach]}" aria-hidden="true"></div>` : "";
      return `<div ${ctx.attrs("screenScaffold", p)}>${wash}${slot("side")}${slot("topBar")}<div class="ds-screenScaffold-middle">${slot("floatingTop")}<div class="ds-screenScaffold-content" ${fill ? 'tabindex="-1"' : `tabindex="0" role="region" aria-label="${esc(p.accessibilityLabel ?? "Content")}"`}>${placed}</div>${floats}</div>${slot("bottomBar")}</div>`;
    },
    // Tells the top bar when content is under it, and the content how much of it a floating bottom bar and what floats above it cover.
    // With a `side` it also says how wide it is, which decides between the side and the Tab Bar.
    attach(el) {
      const side = el.querySelector(":scope > .ds-screenScaffold-side");
      if (side) {
        const rail = side.querySelector(".ds-navigationRail"), tabs = el.querySelector(":scope > .ds-screenScaffold-bottomBar > .ds-tabBar"), sort = () => {
          const width = el.clientWidth;
          const had = [side, tabs].find((x) => x?.contains(document.activeElement));
          el.dataset.window = width < WINDOW.medium ? "compact" : width < WINDOW.expanded ? "medium" : "expanded";
          if (had && !had.checkVisibility()) (had === side ? tabs : side)?.querySelector("[aria-current]")?.focus(); // The Rail and the Tab Bar take each other's place, and focus with it.
          if (rail) window.DSLibrary.components.get("navigationRail").fit(rail, width < WINDOW.expanded);
          el.style.setProperty("--ds-scaffold-side", `${side.offsetWidth}px`);
        };
        el.addEventListener("ds-gone", (e) => { const to = side.contains(e.target) ? tabs : tabs?.contains(e.target) ? side : undefined, item = to?.checkVisibility() && to.querySelector("[aria-current]"); if (item) { e.preventDefault(); item.focus({ preventScroll: true }); } });
        sort();
        const watch = new ResizeObserver(sort);
        watch.observe(el);
        watch.observe(side);
      }
      const content = el.querySelector(":scope > .ds-screenScaffold-middle > .ds-screenScaffold-content"), bar = el.querySelector(":scope > .ds-screenScaffold-topBar > .ds-topBar"), bottom = el.querySelector(":scope > .ds-screenScaffold-bottomBar");
      if (bar) content.addEventListener("scroll", () => {
        window.DSLibrary.parts.foldTitle(bar, content);
      });
      const wash = el.querySelector(":scope > .ds-screenScaffold-wash");
      if (wash) content.addEventListener("scroll", () => { wash.style.translate = `0 ${-content.scrollTop}px`; });
      const floating = el.querySelector(":scope > .ds-screenScaffold-middle > :is(.ds-screenScaffold-floating, .ds-screenScaffold-floats)"), top = el.querySelector(":scope > .ds-screenScaffold-middle > .ds-screenScaffold-floatingTop");
      for (const row of [top, floating?.querySelector(":scope > .ds-screenScaffold-floatingBar")]) if (row) { fitRow(row); new ResizeObserver(() => fitRow(row)).observe(row); }
      if (floating?.matches(".ds-screenScaffold-floats")) { fitLine(floating); const watch = new ResizeObserver(() => fitLine(floating)); for (const x of [floating, ...floating.querySelectorAll(":scope > * > *")]) watch.observe(x); }
      for (const [part, name] of [[bottom, "bar"], [floating, "floating"], [top, "top"]]) {
        if (!part) continue;
        const measure = () => el.style.setProperty(`--ds-scaffold-${name}`, `${part.offsetHeight}px`);
        measure(); // The observer first reports a frame later, after the page was already laid out with a guess.
        new ResizeObserver(measure).observe(part);
      }
    },
  });

  define({
    id: "readableColumn",
    wide: true,
    compare: [{ width: "narrow" }],
    render: (p, ctx) => `<div ${ctx.attrs("readableColumn", p, p.maxWidth ? { vars: { "max-inline-size": `${+p.maxWidth}px` } } : {})}>${p.content ?? text(ctx, "body", "The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay opens up. Stop there. The light is best just before six, and the last bus waits at the bottom of the hill until half past seven.")}</div>`,
  });

  define({
    id: "flowLayout",
    wide: true,
    compare: [{}],
    // `items` is a list of HTML strings.
    attach: (el) => window.DSLibrary.parts.meet(el),
    render(p, ctx) {
      const items = p.items ?? ["Beach", "Mountains", "Quiet", "Near a station", "Dogs welcome", "Open all year", "Showers"].map((label) => ctx.render("button", { label, emphasis: "secondary", size: "compact" }));
      const room = (value) => (typeof value === "number" ? `${value}px` : `var(--ds-space-${value})`), own = p.gap ?? p.lineGap;
      return `<div ${ctx.attrs("flowLayout", p, own === undefined ? {} : { vars: { gap: `${room(p.lineGap ?? p.gap)} ${room(p.gap ?? ctx.settings("flowLayout").gap)}` } })}>${items.join("")}</div>`;
    },
  });

  // Scripts that put no spaces between words may end a line anywhere, so their words are not counted.
  const WORD = /(?:(?![\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Thai}\p{Script=Lao}\p{Script=Khmer}\p{Script=Myanmar}])[\p{L}\p{M}'’])+/gu;
  /** Whether a part that says its least width itself, as an Action Row does, has less. */
  const tooNarrow = (el) => [el, ...el.querySelectorAll("[data-least]")].some((x) => +x.dataset.least > x.clientWidth + 0.5);
  /** Whether a word or a number in `el` is on more than one line. Nearly every text may break inside a word, so it would never be too wide. */
  function breaksWord(el) {
    const walk = document.createTreeWalker(el, NodeFilter.SHOW_TEXT), range = document.createRange();
    const lines = () => new Set([...range.getClientRects()].filter((r) => r.width).map((r) => Math.round(r.top))).size;
    while (walk.nextNode()) {
      const { currentNode: node } = walk;
      if (!node.data.trim()) continue;
      range.selectNodeContents(node);
      if (lines() < 2 || !node.parentElement.checkVisibility({ visibilityProperty: true })) continue;
      const parts = [...[...node.data.matchAll(WORD)].map((m) => [m.index, m.index + m[0].length]), ...window.DSLibrary.numbersIn(node.data).map((x) => x.digits)];
      if (parts.some(([from, to]) => { range.setStart(node, from); range.setEnd(node, to); return lines() > 1; })) return true;
    }
    return false;
  }

  define({
    id: "grid",
    wide: true,
    compare: [{ columns: "two" }, { columns: "three" }],
    extra: [{ title: "adaptive, minItemWidth: 100, 2 to 3 columns", items: [{ label: "", props: { columns: "adaptive", minItemWidth: 100, minColumns: 2, maxColumns: 3 } }] }],
    // `items` is a list of HTML strings. `minItemWidth`, in units, `minColumns` and `maxColumns` are for `adaptive`.
    render: (p, ctx) => `<div ${ctx.attrs("grid", p, { vars: Object.fromEntries([["--item", p.minItemWidth && `${+p.minItemWidth}px`], ["--fewest", p.minColumns], ["--most", p.maxColumns]].filter(([, value]) => value)) })}>${(p.items ?? ["1", "2", "3", "4", "5", "6"].map((n) => cell(ctx, n))).join("")}</div>`,
    // A column goes when an item has a word, or a number, that is wider than it.
    attach(el) {
      const most = { two: 2, three: 3 }[el.dataset.columns];
      let width;
      const fit = () => {
        if (!most || el.clientWidth === width) return;
        width = el.clientWidth;
        el.removeAttribute("data-fit");
        // Numbers are measured at their own size, and a Grid in this one as narrow as it gets.
        const inner = [...el.querySelectorAll(".ds-grid")].map((x) => [x, x.dataset.fit]);
        for (const [x] of inner) x.dataset.fit = 1;
        el.toggleAttribute("data-measure", true);
        const rows = el.querySelectorAll(".ds-keyValueRow"), settle = () => rows.forEach(window.DSLibrary.fitKey); // A value may go under its key before a column goes.
        settle();
        for (let n = most - 1; width && n > 0 && [...el.children].some((x) => x.scrollWidth > x.clientWidth + 1 || tooNarrow(x) || breaksWord(x)); n--) { el.dataset.fit = n; settle(); }
        el.removeAttribute("data-measure");
        for (const [x, was] of inner) if (was) x.dataset.fit = was; else x.removeAttribute("data-fit");
      };
      fit();
      new ResizeObserver(fit).observe(el);
      // An item that says how narrow it gets may know that only now.
      el.addEventListener("ds-least", () => { width = undefined; fit(); });
    },
  });

  /* Icon Buttons at an edge of the row, for the specimens. */
  const plain = (ctx, list, size = "regular") => list.map(([glyph, accessibilityLabel]) => ctx.render("iconButton", { emphasis: "tertiary", size, glyph, accessibilityLabel }));
  define({
    id: "splitRow",
    wide: true,
    compare: [{}],
    settings: [{ key: "gap", values: ["xs", "sm", "lg"] }, { key: "lineGap", values: ["none", "sm", "lg"], props: { long: true } }],
    extra: [
      { title: "Buttons", items: [{ label: "", make: (ctx) => ({ start: [ctx.render("button", { size: "compact", emphasis: "danger", label: "Decline" })], end: [ctx.render("button", { size: "compact", emphasis: "secondary", label: "Later" }), ctx.render("button", { size: "compact", label: "Accept" })] }) }] },
      { title: "glyphEdge, compact", items: [{ label: "", make: (ctx) => ({ glyphEdge: "both", startGap: "none", endGap: "none", start: plain(ctx, [["download", "Download"], ["share", "Share"]], "compact"), end: plain(ctx, [["bookmark", "Save"], ["more", "More"]], "compact") }) }] },
      { title: "too long for one line", items: [{ label: "", props: { long: true } }] },
    ],
    // `start` and `end` are lists of HTML strings. `long` is a sample whose groups do not fit side by side.
    render(p, ctx) {
      const edge = p.glyphEdge !== "none"; // What a gap of `none` and `glyphEdge` are for.
      const start = p.start ?? (edge || p.startGap === "none" ? plain(ctx, [["download", "Download"], ["share", "Share"]]) : [ctx.render("avatar", { initials: "MW", accessibilityLabel: "" }), text(ctx, "label", p.long ? "Everyone has arrived at the hut" : "Morning walk")]);
      const end = p.end ?? (edge || p.endGap === "none" ? plain(ctx, [["bookmark", "Save"], ["more", "More"]]) : [ctx.render("icon", { glyph: "clock", size: "small", tone: "muted" }), text(ctx, "caption", p.long ? "Updated a minute ago" : "now", "muted")]);
      return `<div ${ctx.attrs("splitRow", p)}><div class="ds-splitRow-start">${start.join("")}</div><div class="ds-splitRow-end">${end.join("")}</div></div>`;
    },
    attach: (el) => { for (const group of el.children) window.DSLibrary.parts.meet(group); },
  });

  define({
    id: "edgeToEdge",
    wide: true,
    compare: [{ flush: "top" }, { kind: "scroll" }],
    // `content` is one component's HTML. Without it, a sample of a page's top.
    render(p, ctx) {
      const part = (content) => `<div ${ctx.attrs("edgeToEdge", p)}>${content}</div>`;
      if (p.content !== undefined) return part(p.content);
      const sample = part(p.kind === "scroll" ? ctx.render("chips", { layout: "scroll", accessibilityLabel: "Sample" }) : ctx.render("banner", { tone: "info", message: "The path by the river is closed." }));
      return `<div class="ds-edgeToEdge-sample">${ctx.stack(p.flush === "top" ? [sample, cell(ctx, NOTES[0])] : [cell(ctx, NOTES[0]), sample, cell(ctx, NOTES[1])], { gap: "lg" })}</div>`;
    },
  });

  define({
    id: "bottomFade",
    wide: true,
    compare: [{ over: true }, { over: true, strength: "part", height: 96 }],
    extra: [{ title: "over scrolling content", items: [{ label: "", props: { over: true } }] }],
    // Lies on the bottom edge of its nearest positioned parent. `over` puts it on a sample list, for specimens.
    render(p, ctx) {
      const fade = `<div ${ctx.attrs("bottomFade", p, p.height === undefined ? {} : { vars: { "block-size": `${Math.max(0, +p.height)}px` } })} aria-hidden="true"></div>`;
      return p.over ? `<div class="ds-bottomFade-sample"><div tabindex="0" role="region" aria-label="Sample list">${notes(ctx)}</div>${fade}</div>` : fade;
    },
  });

  define({
    id: "pageSection",
    wide: true,
    extra: [
      { title: "between two parts of a page", items: ["sunken", "surface", "subtle", "raised"].map((ground) => ({ label: ground, props: { ground, page: true } })) },
      { title: "two after each other", items: [{ label: "", props: { page: true, two: true } }] },
      { title: "a header as a band", items: [{ label: "", make: (ctx) => ({ page: true, ground: "surface", header: ctx.withSettings("sectionHeader", { band: "sunken" }).render("sectionHeader", { title: "Opening hours" }) }) }] },
    ],
    settings: [{ key: "padY", values: ["none", "sm", "lg", "xxl"], props: { page: true } }, { key: "radius", values: ["none", "md", "xl"], props: { page: true } }, { key: "stroke", props: { page: true, ground: "raised" } }],
    // `content` is HTML and `header` is Section Header props or HTML. Without `content` it draws sample rows; `page` puts it on a sample of a page.
    render(p, ctx) {
      const s = ctx.settings("pageSection"), fill = { sunken: "sunken", surface: "surface", subtle: "bg", raised: "raised" }[p.ground], sample = p.content === undefined, header = p.header ?? (sample ? { title: "Opening hours" } : "");
      const rows = () => ctx.stack([["Market hall", "8:00 to 14:00"], ["Museum", "10:00 to 18:00"]].map(([key, value]) => ctx.render("keyValueRow", { key, value })), { gap: "xs" });
      const head = typeof header === "string" ? header : ctx.render("sectionHeader", header), name = typeof header === "string" ? /ds-sectionHeader-title[^>]*>([^<]*)</.exec(header)?.[1] : esc(header.title);
      const section = (look = p) => `<div ${ctx.attrs("pageSection", look, { fill, stroke: s.stroke, radius: s.radius, ground: true })}${name ? ` role="group" aria-label="${name}"` : ""}>${head}${sample ? rows() : p.content}</div>`;
      return p.page ? `<div class="ds-edgeToEdge-sample">${ctx.stack([cell(ctx, NOTES[0]), section(), ...(p.two ? [section()] : []), cell(ctx, NOTES[1])], { gap: "lg" })}</div>` : section();
    },
  });
})();
