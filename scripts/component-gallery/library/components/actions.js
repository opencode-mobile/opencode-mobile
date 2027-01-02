// Actions. Recipe: ../README.md
(() => {
  const { define, esc, cutTo, keepLines, actionRow, focus: { controls } } = window.DSLibrary;

  const busy = (p) => (p.state === "loading" ? ' aria-busy="true"' : "");
  /** One that is loading keeps keyboard focus, so it only refuses presses. */
  const off = (p) => (p.state === "disabled" ? " disabled" : p.state === "loading" ? ' aria-disabled="true"' : "");
  if (window.document) document.addEventListener("click", (e) => { if (e.target.closest?.(':is(.ds-button, .ds-iconButton, .ds-splitButton-main)[aria-busy="true"]')) { e.preventDefault(); e.stopImmediatePropagation(); } }, { capture: true });

  const LONG = "Everything the harbour choir sang between spring and autumn";
  /** README, "Decisions that apply to every renderer", `outlineColor`: the role of the line round an outlined button. */
  const outlineRole = (s) => ({ faint: "border", control: "borderControl", label: { accent: "accentText" }[s.secondaryColor] ?? s.secondaryColor })[s.outlineColor];
  /** What a Button, an Icon Button and a Split Button have in common of Button's settings: README, "Press" and "Component settings". */
  const manner = (p, s, ctx) => {
    const own = [], { disabledLine, disabledMix } = s;
    if (s.press === "fade") own.push('data-press="fade"');
    if (p.state === "disabled" && s.disabledLook === "plain") own.push(`data-off="plain" data-off-line="${disabledLine}"${disabledMix === "oklab" ? ' data-off-mix="oklab"' : ""}`);
    if (p.longPress) own.push("data-long-press");
    return own.length ? ` ${own.join(" ")}` : "";
  };
  const surfaceLine = (s, fill) => (fill === "surface" && s.lineColor !== "auto" ? { line: s.lineColor } : {});
  /** A long press, a secondary click and the menu key ask for the same: the page hears `ds-long-press`, and the button is not pressed. */
  const settle = (el) => {
    keepLines(el);
    if (el.matches("[data-long-press]") && !el.disabled) window.DSLibrary.parts.hold(el, () => el, () => el.dispatchEvent(new CustomEvent("ds-long-press", { bubbles: true })), parseFloat(getComputedStyle(el).getPropertyValue("--ds-button-hold")) || undefined);
  };
  define({
    id: "button",
    axes: { words: { leadingIcon: "send", emphasis: "secondary" } },
    sample: { label: "Continue" },
    wide: (p) => p.width === "fill",
    settings: ["secondaryColor", "tertiaryColor"].map((key) => ({ key, props: { emphasis: key.replace("Color", ""), leadingIcon: "plus" } })).concat({ key: "labelAlign", props: { width: "fill", label: "Ask the harbour desk whether the night boat still has a free cabin for two" } }, { key: "outlineColor", props: { emphasis: "secondary" }, with: { secondaryFill: "outline" } }, ["heightMini", "heightMedium"].map((key) => ({ key, props: { size: key.slice(6).toLowerCase() } })), [{ key: "press", props: { state: "pressed" } }, { key: "disabledLook", props: { state: "disabled" } }, { key: "disabledLine", props: { state: "disabled", emphasis: "accent" }, with: { disabledLook: "plain" } }, { key: "disabledMix", props: { state: "disabled", emphasis: "accent" }, with: { disabledLook: "plain" } }, { key: "lineColor", props: { emphasis: "secondary" }, with: { secondaryFill: "surface" } }, { key: "labelCut", props: { label: LONG, maxLines: 1 } }]),
    extra: [{ title: "shape: pill", items: [{ label: "", props: { shape: "pill" } }, { label: "minScale, then cut", props: { shape: "pill", label: LONG, maxLines: 1, minScale: 0.7 } }] }, { title: "disabled", items: ["primary", "secondary", "tertiary", "danger", "accent"].map((emphasis) => ({ label: emphasis, props: { emphasis, state: "disabled" } })) }, { title: "size, with a glyph", items: ["regular", "medium", "compact", "mini"].map((size) => ({ label: size, props: { size, leadingIcon: "plus" } })).concat({ label: "mini, loading", props: { size: "mini", state: "loading" } }) }, { title: "leadingDot", items: ["#B588FF", "#71D98C", "#439CFF"].map((leadingDot, i) => ({ label: leadingDot, props: { leadingDot, emphasis: "secondary", size: "compact", label: ["Coast", "Harbour", "River"][i] } })) }, { title: "icons", items: [{ label: "leadingIcon", props: { leadingIcon: "plus" } }, { label: "trailingIcon", props: { trailingIcon: "arrowRight", emphasis: "secondary" } }] }],
    compare: [{ emphasis: "primary" }, { emphasis: "secondary" }, { emphasis: "tertiary" }, { emphasis: "danger", label: "Delete" }, { state: "disabled" }, { state: "loading" }],
    // `longPress` is on or off: what it opens is the page's, which hears `ds-long-press`.
    render(p, ctx) {
      const s = ctx.settings("button"), mini = p.size === "mini", size = { compact: "small", mini: "mini" }[p.size] ?? "medium";
      const [fill, tone] = {
        primary: [s.primaryFill, s.primaryColor], secondary: [s.secondaryFill, "neutral"],
        tertiary: [s.tertiaryFill, "neutral"], danger: [s.dangerFill, "danger"], accent: ["solid", "accent"],
      }[p.emphasis];
      const look = { fill, tone, stroke: s.stroke, radius: p.shape === "pill" ? "full" : s.radius, ...surfaceLine(s, fill), elevation: p.emphasis === "tertiary" ? "none" : s.elevation, text: mini ? "labelSmall" : s.text, press: true, ...(p.emphasis === "secondary" && s.secondaryFill === "outline" ? { line: outlineRole(s) } : {}), ...(mini ? { vars: { "--usual": `var(--ds-text-${s.text}-font)` } } : {}) };
      const glyph = (id) => (id ? ctx.icon(id, size) : ""), dot = p.leadingDot ? ctx.dot(p.leadingDot) : "";
      const spinner = p.state === "loading" ? ctx.render("spinner", { size: mini ? "small" : size }) : "";
      return `<button type="button" ${ctx.attrs("button", p, look)}${manner(p, s)}${off(p)}${busy(p)}><span class="ds-button-content">${dot || glyph(p.leadingIcon)}<span${cutTo(p.maxLines, p.minScale)}>${esc(p.label)}</span>${glyph(p.trailingIcon)}</span>${spinner}</button>`;
    },
    attach: settle,
  });

  define({
    id: "iconButton",
    axes: { badgePlace: { badge: { kind: "count", count: 3 } } },
    sample: { glyph: "plus", accessibilityLabel: "Add" },
    compare: [{ emphasis: "primary" }, { emphasis: "secondary" }, { emphasis: "tertiary" }, { state: "loading" }, { letters: "ab", accessibilityLabel: "Two letters" }],
    settings: [{ key: "labelTone", props: { label: "below", emphasis: "secondary" } }, { key: "secondaryColor", props: { emphasis: "secondary" } }, { key: "tertiaryColor", props: { emphasis: "tertiary" } }, { key: "sizeMini", props: { size: "mini" } }, { key: "squareRadius", props: { shape: "square" } }, { key: "lettersText", props: { letters: "ab" } }, { key: "dangerFill", props: { emphasis: "danger" } }, { key: "secondaryStrength", props: { emphasis: "secondary" } }, { key: "outlineColor", props: { emphasis: "secondary" }, with: { secondaryFill: "outline" } }],
    extra: [{ title: "letters", items: ["circle", "square"].map((shape) => ({ label: shape, props: { shape, letters: "ab", accessibilityLabel: "Two letters" } })) }, { title: "size, beside a Button", items: [{ label: "", make: (ctx) => ({ row: ["large", "match", "regular", "compact", "mini"].map((size) => ({ size })) }) }] }, { title: "badge", items: ["top", "bottom"].flatMap((badgePlace) => ["secondary", "tertiary"].flatMap((emphasis) => [["dot", { kind: "dot" }], ["count", { kind: "count", count: 128 }], ["glyph", { kind: "glyph", glyph: "check", tone: "accent" }]].map(([label, badge]) => ({ label: `${label}, ${badgePlace}`, props: { emphasis, glyph: "bell", accessibilityLabel: "Alerts", badge: { ...badge, accessibilityLabel: "new" }, badgePlace } })))) }, { title: "label: below", items: ["primary", "secondary", "tertiary", "danger"].map((emphasis) => ({ label: emphasis, props: { label: "below", emphasis } })).concat({ label: "compact", props: { label: "below", size: "compact", emphasis: "secondary" } }, { label: "pressed", props: { label: "below", emphasis: "secondary", state: "pressed" } }, { label: "loading", props: { label: "below", state: "loading" } }, { label: "focused", props: { label: "below", emphasis: "secondary", state: "focused" } }) }, { title: "label: below, in a Grid", items: [{ label: "", props: { grid: ["Scan", "Send to a friend", "Notifications"] } }] }, { title: "glyphFill: solid", items: ["play", "bookmark"].map((glyph, i) => ({ label: glyph, props: { glyph, glyphFill: "solid", emphasis: i ? "tertiary" : "primary", accessibilityLabel: glyph } })) }],
    wide: (p) => Boolean(p.grid ?? p.row),
    // With `label: "below"` the accessibility label is drawn under the shape, and the button holds both. `grid` draws three of them in a Grid and `row` some beside a Button, for specimens.
    // `badge` is Badge props. It is part of the button's name when it has an `accessibilityLabel`, and not read otherwise.
    render(p, ctx) {
      if (p.grid) return ctx.render("grid", { columns: "three", items: p.grid.map((accessibilityLabel, i) => ctx.render("iconButton", { label: "below", emphasis: "secondary", glyph: ["camera", "send", "bell"][i], accessibilityLabel })) });
      if (p.row) return ctx.stack([ctx.render("button", { label: "Follow" }), ...p.row.map((x) => ctx.render("iconButton", { glyph: "heart", accessibilityLabel: x.size, ...x }))], { axis: "row" });
      const s = ctx.settings("iconButton"), shared = ctx.settings("button"), size = { compact: "small", mini: "mini", large: "large" }[p.size] ?? "medium";
      const fill = { primary: "solid", secondary: s.secondaryFill, tertiary: "ghost", danger: s.dangerFill, accent: "solid" }[p.emphasis];
      const tone = p.emphasis === "primary" ? s.primaryColor : p.emphasis === "accent" ? "accent" : p.emphasis === "danger" && s.dangerFill === "solid" ? "danger" : "neutral", radius = { circle: "full", square: s.squareRadius }[p.shape] ?? s.radius;
      const look = { fill, tone, stroke: s.stroke, radius, ...surfaceLine(shared, fill), elevation: fill === "ghost" ? "none" : s.elevation, press: true, ...(p.emphasis === "secondary" && s.secondaryFill === "outline" ? { line: outlineRole(s) } : {}) };
      const badge = p.badge ? `<span class="ds-corner ds-iconButton-badge" data-on="${fill === "ghost" ? "glyph" : "shape"}" data-place="${p.badgePlace}" aria-hidden="true">${ctx.render("badge", p.badge)}</span>` : "";
      const inside = (p.state === "loading" ? ctx.render("spinner", { size: size === "mini" ? "small" : size }) : p.letters ? `<span ${ctx.look({ class: "ds-iconButton-letters", text: s.lettersText, vars: { "--usual": `var(--ds-text-${s.lettersText}-font)` } })}>${esc(p.letters)}</span>` : ctx.icon(p.glyph, size, p.glyphFill)) + badge;
      const button = (attributes, html) => `<button type="button" ${attributes} aria-label="${esc([p.accessibilityLabel, p.badge?.accessibilityLabel].filter(Boolean).join(", "))}"${manner(p, shared)}${off(p)}${busy(p)}>${html}</button>`;
      if (p.label !== "below") return button(ctx.attrs("iconButton", p, look), inside);
      return button(ctx.attrs("iconButton", p, { press: true, elevation: look.elevation }), `<span ${ctx.look({ ...look, press: false, class: "ds-iconButton-shape" })}>${inside}</span><span ${ctx.look({ class: "ds-iconButton-label", text: s.labelText })}>${esc(p.accessibilityLabel)}</span>`);
    },
    attach: settle,
  });

  define({
    id: "buttonGroup",
    settings: [{ key: "pressPlace", alike: "the web has the tint under the words" }],
    // `buttons` is a list of Button props. In one that has `active` something is on now.
    sample: { buttons: [{ label: "Save" }, { label: "Discard", emphasis: "secondary" }], accessibilityLabel: "Sample actions" },
    wide: (p) => p.distribution === "fill" || p.layout === "scroll",
    compare: [{}, { axis: "stack", distribution: "fill" }],
    extra: [
      { title: "scroll, more than fit", items: [{ label: "", props: { layout: "scroll", buttons: [{ label: "Set off" }, ...["Add a stop", "Ask Mika", "Pick a day"].map((label) => ({ label, emphasis: "secondary" })), { label: "Scan", emphasis: "secondary", leadingIcon: "focus" }] } }] },
      { title: "a number, and one without words", items: [{ label: "", props: { look: "joined", accessibilityLabel: "Votes", buttons: [{ label: "214", leadingIcon: "chevronUp" }, { label: "Vote down", words: "hidden", leadingIcon: "chevronDown" }].map((x) => ({ emphasis: "secondary", size: "compact", ...x })) } }] },
      { title: "join: one", items: [{ label: "", settings: { join: "one" }, props: { accessibilityLabel: "Map", buttons: [{ label: "Walks", active: true }, { label: "Boats" }, { label: "Find me", words: "hidden", leadingIcon: "pin" }, { label: "Snow", state: "disabled" }] } }] },
      { title: "three buttons", items: [{ label: "", props: { buttons: ["Day", "Week", "Month"].map((label) => ({ label, emphasis: "secondary", size: "compact" })) } }] },
      { title: "stack, fill", items: [{ label: "", props: { axis: "stack", distribution: "fill" } }] },
      { title: "fill, words that do not fit side by side", items: [{ label: "", props: { distribution: "fill", buttons: [{ label: "Accommodation" }, { label: "Transportation", emphasis: "secondary" }, { label: "Recommendations", emphasis: "secondary" }] } }] },
    ],
    render(p, ctx) {
      const scrolls = p.layout === "scroll" && p.axis === "row"; // It has no width to share, and one size for all.
      const one = ctx.settings("buttonGroup").join === "one" && !scrolls && p.axis === "row", same = one ? { emphasis: "tertiary", size: "medium", shape: "auto", maxLines: 1 } : scrolls ? { size: "compact" } : p.distribution === "fill" ? { width: "fill" } : {};
      return `<div ${ctx.attrs("buttonGroup", p)} ${one ? "data-one " : ""}role="group" aria-label="${esc(p.accessibilityLabel)}">${p.buttons.map((b) => ctx.render("button", { ...b, ...same }).replace("<button ", b.active === undefined ? "<button " : `<button aria-pressed="${Boolean(b.active)}" `)).join(one ? '<span class="ds-buttonGroup-line" aria-hidden="true"></span>' : "")}</div>`;
    },
    attach(el) {
      if (!el.matches('[data-axis="row"][data-distribution="fill"]:not([data-layout="scroll"], [data-set-join="attached"])')) return;
      const buttons = [...el.children];
      const settle = () => {
        el.removeAttribute("data-under");
        el.toggleAttribute("data-measure", true);
        const need = buttons.reduce((sum, b) => sum + b.offsetWidth, parseFloat(getComputedStyle(el).columnGap) * (buttons.length - 1));
        el.removeAttribute("data-measure");
        el.toggleAttribute("data-under", need > el.clientWidth + 1);
      };
      settle();
      const watch = new ResizeObserver(settle);
      for (const part of [el, ...buttons]) watch.observe(part);
    },
  });

  define({
    id: "splitButton",
    sample: { label: "Merge", menuGlyph: "chevronDown", menuLabel: "More ways to merge" },
    compare: [{ emphasis: "primary" }, { emphasis: "secondary" }, { state: "loading" }],
    settings: [{ key: "halves", props: { size: "medium" } }, { key: "corners", alike: "the web has only round corners" }],
    // One shape that holds two buttons. Its settings are Button's, so the two match side by side.
    render(p, ctx) {
      const s = ctx.settings("splitButton"), loading = p.state === "loading", open = `aria-haspopup="menu" aria-expanded="${Boolean(p.menuOpen)}"`, longPress = p.longPress && !loading;
      if (s.halves === "apart") {
        const same = { emphasis: p.emphasis, state: p.state === "disabled" || loading ? "disabled" : "enabled" }, tall = p.size === "medium" ? "medium" : "regular";
        const main = ctx.render("button", { ...same, state: p.state, size: tall, label: p.label, longPress, maxLines: p.maxLines ?? 1 });
        const menu = ctx.render("iconButton", { ...same, shape: "square", size: tall === "medium" ? "regular" : "match", glyph: p.menuGlyph, accessibilityLabel: p.menuLabel }).replace("<button ", `<button ${open} `);
        return `<div ${ctx.attrs("splitButton", p)}${p.maxLines ? "" : " data-cut-auto"} role="group" aria-label="${esc(p.label)}">${main}${menu}</div>`;
      }
      const [fill, tone] = p.emphasis === "accent" ? ["solid", "accent"] : p.emphasis === "primary" ? [s.primaryFill, s.primaryColor] : [s.secondaryFill, "neutral"];
      const look = { fill, tone, stroke: s.stroke, radius: s.radius, ...surfaceLine(s, fill), elevation: s.elevation, text: s.text, press: true, ...(p.emphasis === "secondary" && fill === "outline" ? { line: outlineRole(s) } : {}), class: fill === "solid" && ctx.style.state.solidBorder === "fill" ? "ds-splitButton-plain" : "" };
      return `<div ${ctx.attrs("splitButton", p, look)}${manner({ ...p, longPress }, s)} role="group" aria-label="${esc(p.label)}"><button type="button" class="ds-splitButton-main"${off(p)}${busy(p)}>${p.maxLines || loading ? `<span${cutTo(p.maxLines)}>${esc(p.label)}</span>` : esc(p.label)}${loading ? ctx.render("spinner", { size: "medium" }) : ""}</button><button type="button" class="ds-splitButton-menu" aria-label="${esc(p.menuLabel)}" ${open}${loading ? " disabled" : off(p)}>${ctx.icon(p.menuGlyph)}</button></div>`;
    },
    // The menu itself belongs to the caller. This keeps the open state, which turns the glyph.
    attach(el) {
      const menu = el.querySelector("[aria-haspopup]"), main = el.querySelector(".ds-splitButton-main");
      if (main) settle(el);
      const open = (on) => menu.setAttribute("aria-expanded", String(on));
      el.pop = { read: () => menu.getAttribute("aria-expanded") === "true", write: open };
      menu.addEventListener("click", () => open(menu.getAttribute("aria-expanded") !== "true"));
      menu.addEventListener("keydown", (e) => { if (e.key === "Escape") open(false); });
      menu.addEventListener("blur", () => open(false));
    },
  });

  /** The answers of the samples. The first has more ways to say it. */
  const answers = (ctx, [first, ...others], props = {}) => [ctx.render("splitButton", { emphasis: "secondary", label: first, menuLabel: `More ways to answer ${first}`, ...props }), ...others.map((label, i) => ctx.render("button", { label, emphasis: i === others.length - 1 ? "primary" : "secondary" }))];
  const LONG_ANSWERS = ["Not this weekend", "Only on Saturday morning", "Every weekend"];
  define({
    id: "actionRow",
    wide: true,
    compare: [{}],
    settings: [{ key: "gap", values: ["xs", "sm", "lg"] }, { key: "fit", props: { room: 280 } }, { key: "overflow", props: { room: 200 } }],
    extra: [
      { title: "buttons alone", items: [{ label: "", make: (ctx) => ({ actions: [ctx.render("button", { label: "Skip", emphasis: "tertiary" }), ctx.render("button", { label: "Later", emphasis: "secondary" }), ctx.render("button", { label: "Accept" })] }) }] },
      { title: "the first is loading", items: [{ label: "", make: (ctx) => ({ actions: answers(ctx, ["Decline", "Once", "Always"], { state: "loading" }) }) }] },
      { title: "too long for one line", items: [{ label: "", props: { long: true } }] },
      { title: "two, too long for one line", items: [{ label: "", make: (ctx) => ({ actions: answers(ctx, [LONG_ANSWERS[1], "Whenever the others can come too"]) }) }] },
    ],
    // `actions` is a list of HTML strings, each a Button or a Split Button, or one of them inside what the page puts round it. `long` is a sample that needs two lines, and `room` one that is no wider than this.
    render(p, ctx) {
      const actions = p.actions ?? answers(ctx, p.long ? LONG_ANSWERS : ["Decline", "Once", "Always"]);
      return `<div ${ctx.attrs("actionRow", p, p.room ? { vars: { "--room": `${+p.room}px` } } : {})} role="group"${p.accessibilityLabel ? ` aria-label="${esc(p.accessibilityLabel)}"` : ""}>${actions.join("")}</div>`;
    },
    /** Only widths change, so an open menu, the focus and a press live through a new width. */
    attach(el) {
      const SHAPE = ".ds-splitButton, .ds-button", items = [...el.children].map((item) => ({ item, shape: item.matches(SHAPE) ? item : item.querySelector(SHAPE) })).filter((x) => x.shape);
      const num = (style, key) => parseFloat(style[key]) || 0;
      const settle = () => {
        const own = getComputedStyle(el), size = (name) => parseFloat(own.getPropertyValue(`--ds-actionRow-${name}`)) || undefined, gap = num(own, "columnGap"), touch = parseFloat(own.getPropertyValue("--ds-size-touch"));
        for (const name of ["data-settled", "data-under"]) el.removeAttribute(name);
        el.toggleAttribute("data-measure", true);
        let padX = 0;
        const actions = items.map(({ shape }) => {
          const split = shape.matches(".ds-splitButton"), main = split ? shape.firstElementChild : shape, menu = split ? shape.lastElementChild : undefined, box = getComputedStyle(main), round = getComputedStyle(shape), side = num(box, "paddingInlineStart");
          padX = Math.max(padX, side);
          const line = (s) => num(s, "borderInlineStartWidth") + num(s, "borderInlineEndWidth"), edge = line(box);
          return { word: num(box, "width") - 2 * side - edge, extra: edge + (split ? line(round) : 0), ...(split ? { halfGap: num(round, "columnGap"), menu: num(getComputedStyle(menu), "width"), least: shape.dataset.setHalves === "apart" ? 0 : touch } : {}) };
        });
        const room = num(own, "width"), lines = actionRow({ room, gap, padX, padStep: size("padStep"), padLeast: size("padLeast"), menuLeast: size("menuLeast"), fit: el.dataset.setFit, overflow: el.dataset.setOverflow, pixel: Math.min(1, 1 / devicePixelRatio), actions });
        // A room that is part of a pixel short counts as whole. What is short comes off the side room of the action that has most of it, never off a label.
        for (const line of lines) {
          const short = line.reduce((sum, x) => sum + x.width, gap * (line.length - 1)) - room, most = line.reduce((a, b) => (b.side > a.side ? b : a));
          if (short > 0) { most.width -= short; most.side -= short / 2; }
        }
        el.removeAttribute("data-measure");
        const free = lines.length > 1 ? gap : room - lines[0].reduce((sum, x) => sum + x.width, gap * (lines[0].length - 2));
        let i = 0;
        for (const line of lines) for (const [at, { width, side, menu }] of line.entries()) {
          const { item, shape } = items[i], whole = line.length === 1 && lines.length > 1, after = at === line.length - 1 ? 0 : i === 0 ? free : gap;
          // A hair less than its part, so that the parts of a line never add up to more than the line.
          item.style.setProperty("--wide", whole ? "100%" : `${width - (lines.length > 1 ? 0.02 : 0)}px`);
          shape.style.setProperty("--side", `${side}px`);
          shape.style.setProperty("--menu", `${menu}px`);
          shape.style.setProperty("--reach", `${Math.max(0, Math.min(touch - menu, after / 2))}px`);
          shape.toggleAttribute("data-wraps", whole && 2 * side + actions[i].word + actions[i].extra + (actions[i].halfGap ?? 0) + menu > width + 0.05);
          i += 1;
        }
        // What a Grid asks an item: below this a label would leave its button.
        if (+el.dataset.least !== lines.least) { el.dataset.least = lines.least; el.dispatchEvent(new CustomEvent("ds-least", { bubbles: true })); }
        el.toggleAttribute("data-under", lines.length > 1);
        el.toggleAttribute("data-settled", true);
      };
      settle();
      const watch = new ResizeObserver(settle);
      for (const part of [el, ...items.map((x) => x.shape)]) watch.observe(part);
    },
  });

  define({
    id: "fab",
    sample: { glyph: "plus", labelContent: "New note" },
    wide: (p) => p.width === "fill",
    compare: [{ label: "icon" }, { size: "small" }, { label: "extended" }],
    settings: [{ key: "shadowForm" }, { key: "surfaceStroke", with: { color: "surface", material: "solid" } }, { key: "surfaceFill", with: { color: "surface", material: "solid" } }, { key: "surfaceLine", with: { color: "surface", material: "solid" } }, { key: "press", props: { state: "pressed" } }, { key: "disabledLook", props: { state: "disabled" } }, { key: "color", props: { label: "extended" } }, { key: "color", note: "pressed", values: ["surface"], props: { state: "pressed" } }, { key: "material", with: { color: "surface" } }, { key: "material", note: "extended", with: { color: "surface" }, props: { label: "extended" } }],
    extra: [{ title: "small, extended", items: [{ label: "", props: { size: "small", label: "extended" } }, { label: "no glyph", props: { size: "small", label: "extended", glyph: "" } }] }, { title: "extended, fill", items: ["regular", "small"].map((size) => ({ label: size, props: { size, label: "extended", width: "fill" } })) }],
    // An extended button may leave out its glyph. `label` is the variant, so the text is `labelContent`. It is the accessible name when only the icon shows.
    render(p, ctx) {
      const s = ctx.settings("fab"), extended = p.label === "extended";
      const fill = s.color === "surface" ? { fill: s.surfaceFill === "floating" ? "floating" : "raised", stroke: s.surfaceStroke, ...(s.surfaceLine === "border" ? {} : { line: s.surfaceLine }) } : { fill: "solid", tone: s.color, stroke: s.stroke };
      const look = { ...fill, radius: s.radius, elevation: s.elevation, text: "label", press: s.press === "auto", glass: ctx.glass("fab") };
      return `<button type="button" ${ctx.attrs("fab", p, look)}${extended ? "" : ` aria-label="${esc(p.labelContent)}"`}${off(p)}>${p.glyph || !extended ? ctx.icon(p.glyph, p.size === "small" || p.width === "fill" ? "medium" : "large") : ""}${extended ? `<span>${esc(p.labelContent)}</span>` : ""}</button>`;
    },
  });

  define({
    id: "link",
    sample: { label: "Read the guide" },
    settings: [{ key: "weight", with: { text: "body" }, props: { placement: "standalone" } }, { key: "press", props: { placement: "standalone", state: "pressed" } }, { key: "disabledLook", props: { state: "disabled" } }],
    compare: [{ placement: "standalone" }, { placement: "standalone", trailingIcon: "arrowRight" }, { before: "Packing light? ", label: "Read the guide", after: " before you leave." }],
    extra: [
      { title: "in a sentence", items: [{ label: "", props: { before: "Trains fill up early in summer. ", label: "Check the timetable", after: " a day ahead and keep a seat by the window." } }, { label: "sentenceRole: caption, sentenceTone: muted", props: { before: "Not your ticket? ", label: "Pick another", sentenceRole: "caption", sentenceTone: "muted" } }] },
      { title: "trailingIcon", items: [{ label: "", props: { placement: "standalone", trailingIcon: "externalLink" } }] },
      { title: "quiet, standalone", items: [{ label: "", props: { emphasis: "quiet", placement: "standalone", label: "Details", trailingIcon: "chevronRight" } }] },
    ],
    // `content` is HTML in place of the label, for words with marks of their own.
    // Inline keeps the size of the sentence and takes only the weight of its text role. `before` and `after` are that sentence: a Text in `sentenceRole` and `sentenceTone` when
    // either is given, and otherwise like the text it stands in.
    render(p, ctx) {
      const s = ctx.settings("link"), inline = p.placement === "inline", disabled = p.state === "disabled", quiet = p.emphasis === "quiet";
      const look = { text: inline ? undefined : quiet ? "caption" : s.text, press: true };
      const weight = inline && !quiet ? ` style="--ds-link-weight:${ctx.style.typography[s.text].weight}"` : "";
      const link = `<a ${ctx.attrs("link", p, look)}${weight}${disabled ? ' role="link"' : ` href="${esc(p.href ?? "#")}"`}><span>${p.content ?? esc(p.label)}</span>${p.trailingIcon ? ctx.icon(p.trailingIcon, "small") : ""}</a>`;
      if (!p.before && !p.after) return link;
      const own = p.sentenceRole || p.sentenceTone, role = p.sentenceRole ?? "body";
      return `<span ${own ? ctx.attrs("text", { role, tone: p.sentenceTone ?? "default" }, { text: role }) : 'class="ds-link-sentence"'}>${esc(p.before)}${link}${esc(p.after)}</span>`;
    },
    // A link without an address goes nowhere. "#" would reset the page.
    attach: (el) => el.addEventListener("click", (e) => { if (el.getAttribute("href") === "#") e.preventDefault(); }),
  });

  define({
    id: "actionTile",
    sample: { glyph: "camera", label: "Scan a page", caption: "Uses the camera" },
    compare: [{}, { state: "selected", glyph: "bookmark", label: "Saved", caption: "12 places" }, { layout: "inline", glyph: "folder", label: "Open folder", caption: "Recent files" }],
    extra: [
      { title: "source, inline", items: [{ label: "", props: { layout: "inline", source: "sample:1", label: "Morning walk", caption: "" } }, { label: "a long label", props: { layout: "inline", source: "sample:6", label: "Every ferry timetable for the islands this summer", caption: "" } }] },
      { title: "trailing, inline", items: [
        { label: "an Icon", make: (ctx) => ({ layout: "inline", glyph: "eye", label: "Who can read this", caption: "", trailing: ctx.render("icon", { glyph: "chevronRight", size: "small" }) }) },
        { label: "a compact Button", make: (ctx) => ({ layout: "inline", glyph: "pin", label: "Pier", caption: "", trailing: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Go" }) }) },
        { label: "no room beside the words", make: (ctx) => ({ layout: "inline", glyph: "pin", label: "Which pier do we leave from?", caption: "Any will do", trailing: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Leave later" }) }) },
      ] },
      { title: "badge", items: [{ label: "a count", make: (ctx) => ({ glyph: "bell", label: "Reminders", caption: "", badge: ctx.render("badge", { kind: "count", count: 3 }), accessibilityLabel: "Reminders, 3 new" }) }] },
      { title: "glyphFill: solid", items: [{ label: "", props: { layout: "inline", glyph: "heart", glyphFill: "solid", label: "Favourites", caption: "" } }] },
    ],
    settings: [{ key: "press", props: { state: "pressed" } }, { key: "disabledLook", props: { state: "disabled" } }, { key: "disabledColor", props: { state: "disabled" }, with: { disabledLook: "quiet" } }],
    // `badge` is HTML for the corner of a stacked tile, such as a Badge.
    // `source` is a picture that takes the glyph's place in the inline layout. `trailing` is HTML at its end: an Icon, or a button that does
    // something else. Then the tile is a box round two buttons, and its own covers it under the other one, as in a List Item.
    render(p, ctx) {
      const picture = p.source && p.layout === "inline" ? `<img class="ds-actionTile-picture" src="${esc(window.DSLibrary.pictureUrl(p.source))}" alt="" draggable="false">` : "";
      const s = ctx.settings("actionTile"), selected = p.state === "selected";
      const look = { fill: selected ? "tonal" : s.fill, tone: selected ? "accent" : "neutral", stroke: s.stroke, radius: ctx.corner("actionTile"), elevation: s.elevation, press: s.press === "auto" };
      const trailing = p.layout === "inline" && p.trailing ? `<span class="ds-actionTile-trailing">${p.trailing}</span>` : "", two = /<(button|a) /.test(trailing);
      const pressed = selected ? ' aria-pressed="true"' : "", hit = ` type="button" aria-label="${esc(p.accessibilityLabel ?? [p.label, p.caption].filter(Boolean).join(", "))}"${pressed}${off(p)}`;
      const words = `<span class="ds-actionTile-words"><${two ? "button" : "span"} ${ctx.look({ class: `ds-actionTile-label${two ? " ds-actionTile-hit" : ""}`, text: s.labelText })}${cutTo(p.labelMaxLines)}${two ? hit : ""}>${esc(p.label)}</${two ? "button" : "span"}>${p.caption ? `<span ${ctx.look({ class: "ds-actionTile-caption", text: "caption" })}>${esc(p.caption)}</span>` : ""}</span>`;
      return `<${two ? "div" : 'button type="button"'} ${ctx.attrs("actionTile", p, look)}${two ? "" : `${p.accessibilityLabel ? ` aria-label="${esc(p.accessibilityLabel)}"` : ""}${pressed}${off(p)}`}${picture ? " data-picture" : ""}>${picture || ctx.icon(p.glyph, "large", p.glyphFill)}${words}${selected ? `<span class="ds-actionTile-check">${ctx.icon("check", "small")}</span>` : p.badge && p.layout !== "inline" ? `<span class="ds-actionTile-badge">${p.badge}</span>` : ""}${trailing}</${two ? "div" : "button"}>`;
    },
    /** What stands at the end goes below the words before they get less than LEAST, or a word of them breaks. */
    attach(el) {
      const LEAST = 96, words = el.querySelector(".ds-actionTile-words"), end = el.querySelector(".ds-actionTile-trailing");
      if (!end) return;
      const measure = () => {
        if (!el.clientWidth) return;
        el.removeAttribute("data-under");
        const room = words.clientWidth;
        el.setAttribute("data-measure", "");
        const need = Math.max(LEAST, words.offsetWidth);
        el.removeAttribute("data-measure");
        el.toggleAttribute("data-under", room < need);
      };
      const watch = new ResizeObserver(measure);
      for (const x of [el, end]) watch.observe(x);
      window.DSLibrary.parts.meet(end);
    },
  });

  /* ---------- Swipe Actions ---------- */
  const REMOVE = { glyph: "trash", label: "Delete", tone: "danger" }, KEEP = { glyph: "bookmark", label: "Keep", tone: "accent" };
  const NEAR = 10; // A finger moves this far before it is a swipe.
  let shuts = false;
  define({
    id: "swipeActions",
    wide: true,
    sample: { state: "revealed", label: "Keep", fullSwipe: true },
    compare: [{ edge: "trailing", tone: "danger", label: "Delete" }, { edge: "leading", tone: "accent" }],
    settings: [{ key: "fill", props: { tone: "accent" } }, { key: "label" }, { key: "weight" }, { key: "shape", props: { tone: "danger" } }, { key: "reveal", values: ["under"] }, { key: "labelColor", values: ["auto"], props: { tone: "danger" } }, { key: "radius", values: ["none", "md", "xl"], props: { edge: "leading", tone: "accent" } }, { key: "letGo", alike: "shows only while a row is let go" }, { key: "labelFit", alike: "iOS only: the action grows on the web" }, { key: "press", values: ["auto"] }],
    extra: [{ title: "words alone, as a card", items: [{ label: "", settings: { shape: "card" }, props: { state: "revealed", trailing: [{ label: "Remove", tone: "danger", accessibilityLabel: "Remove Harbour walk" }] } }] }, { title: "two actions", items: [{ label: "", props: { trailing: [{ glyph: "share", label: "Share" }, REMOVE] } }] }, { title: "try it", items: [{ label: "both edges", props: { state: "resting", leading: [KEEP], trailing: [{ glyph: "share", label: "Share" }, REMOVE] } }] }],
    // `row` is the HTML of a List Item. `leading` and `trailing` are { glyph, label, tone, accessibilityLabel }, without `glyph` words alone, the outermost last at the trailing edge and first at the leading one. `fullSwipe` lets a long swipe do the outermost.
    // `open` is the edge that is open, "" for none; the page hears `ds-open-change` with the edge when the person opens or closes the row.
    // `edge`, `tone` and `label` make one action for a specimen that names none.
    render(p, ctx) {
      const s = ctx.settings("swipeActions"), one = !p.leading && !p.trailing, own = (edge) => p[edge] ?? (one && p.edge === edge ? [{ glyph: { danger: "trash", success: "check", warning: "clock", accent: "bookmark" }[p.tone] ?? "more", label: p.label, tone: p.tone }] : []);
      const look = (tone = "neutral") => (tone === "neutral" ? { fill: "sunken" } : { fill: s.fill, tone });
      const button = (a) => `<button type="button" ${ctx.look({ class: "ds-swipeActions-action", text: s.text, press: true, ...look(a.tone) })} aria-label="${esc(a.accessibilityLabel ?? a.label)}"${a.glyph ? "" : " data-plain"}>${a.glyph ? ctx.icon(a.glyph) : ""}<span class="ds-swipeActions-label">${esc(a.label)}</span></button>`;
      const side = (edge, list) => (list.length ? `<div class="ds-swipeActions-side" data-edge="${edge}">${list.map(button).join("")}</div>` : "");
      const row = p.row ?? ctx.render("listItem", { title: "Harbour walk", subtitle: "Two hours, mostly flat", lines: "two", leading: "icon", leadingContent: "pin" });
      if (p.open !== undefined) p = { ...p, state: p.open ? "revealed" : "resting", ...(p.open ? { edge: p.open } : {}) };
      return `<div ${ctx.attrs("swipeActions", p)}${p.fullSwipe ? " data-full" : ""}${p.staysOpen ? " data-stays" : ""}><div class="ds-swipeActions-row">${row}</div>${side("leading", own("leading"))}${side("trailing", own("trailing"))}</div>`;
    },
    attach(el) {
      const row = el.querySelector(".ds-swipeActions-row"), sides = Object.fromEntries([...el.querySelectorAll(":scope > .ds-swipeActions-side")].map((x) => [x.dataset.edge, x]));
      const rtl = () => getComputedStyle(el).direction === "rtl", scale = () => el.getBoundingClientRect().width / el.offsetWidth || 1;
      let open, from, x = 0, swallow = false;
      const width = (edge) => { const list = [...sides[edge].children]; sides[edge].removeAttribute("data-bare"); const wide = () => list.reduce((sum, b) => sum + Math.max(b.scrollWidth, parseFloat(getComputedStyle(b).minInlineSize) || 0), 0); sides[edge].toggleAttribute("data-measure", true); const words = [...sides[edge].querySelectorAll("[data-plain] > .ds-swipeActions-label")]; for (const x of words) x.style.minInlineSize = `${Math.ceil(x.getBoundingClientRect().width / scale())}px`; let w = sides[edge].scrollWidth; if (w > el.offsetWidth * 0.7) { sides[edge].toggleAttribute("data-bare", true); w = Math.min(sides[edge].scrollWidth, el.offsetWidth * 0.7); } sides[edge].removeAttribute("data-measure"); for (const x of words) x.style.minInlineSize = ""; return (sides[edge].wide = w); };
      /** Puts the row `to` units along the reading direction: over 0 shows the leading actions. */
      const put = (to) => {
        x = to;
        const edge = to > 0 ? "leading" : to < 0 ? "trailing" : "";
        if (edge) el.dataset.open = edge; else delete el.dataset.open;
        for (const [name, side] of Object.entries(sides)) side.inert = name !== edge; // What is under the row takes no focus, no tap and no key.
        el.style.setProperty("--out", `${Math.abs(to)}px`);
        if (el.dataset.setReveal === "fade") el.style.setProperty("--shown", edge && sides[edge] ? Math.min(1, Math.abs(to) / Math.max(1, sides[edge].wide ?? width(edge))) : 0);
        row.style.translate = to ? `${to * (rtl() ? -1 : 1)}px` : "";
      };
      const show = (edge) => {
        if (edge) document.querySelectorAll(".ds-swipeActions[data-open]").forEach((o) => { if (o !== el && o.parentElement?.closest(".ds-listGroup, .lib-specimen") === el.parentElement?.closest(".ds-listGroup, .lib-specimen")) o.swipe?.write(); });
        const was = open;
        open = edge;
        if (was !== edge && el.isConnected) el.dispatchEvent(new CustomEvent("ds-open-change", { bubbles: true, detail: edge ?? "" }));
        el.dataset.state = edge ? "revealed" : "resting";
        put(edge ? width(edge) * (edge === "leading" ? 1 : -1) : 0);
      };
      /** As `show`, without the slide: only a finger moves the row with an animation. */
      const showNow = (edge) => { el.toggleAttribute("data-moving", true); show(edge); el.getBoundingClientRect(); el.removeAttribute("data-moving"); };
      const outermost = (edge) => (edge === "leading" ? sides[edge].firstElementChild : sides[edge].lastElementChild);
      const commit = (edge) => { el.dataset.state = "committed"; put(el.offsetWidth * (edge === "leading" ? 1 : -1)); outermost(edge).click(); };
      const isStill = el.dataset.state === "committed";
      if (isStill) { const edge = sides.leading ? "leading" : "trailing"; new ResizeObserver(() => { if (el.dataset.state === "committed") put(el.offsetWidth * (edge === "leading" ? 1 : -1)); }).observe(el); }
      else if (el.dataset.state === "revealed") open = sides[el.dataset.edge] ? el.dataset.edge : Object.keys(sides)[0];
      new ResizeObserver(() => { if (open && !from) show(open); }).observe(el);
      put(0);

      // A drag is the row's wherever on it it starts, on its actions too.
      el.addEventListener("pointerdown", (e) => { if (e.button || isStill) return; swallow = false; from = { x: e.clientX, y: e.clientY, at: x, on: false, id: e.pointerId, time: e.timeStamp }; });
      el.addEventListener("pointermove", (e) => {
        if (!from || e.pointerId !== from.id || !e.buttons) return;
        const dx = (e.clientX - from.x) / scale() * (rtl() ? -1 : 1), dy = (e.clientY - from.y) / scale();
        if (!from.on) { if (Math.abs(dy) > NEAR && Math.abs(dy) > Math.abs(dx)) { from = undefined; return; } if (Math.abs(dx) < NEAR || Math.abs(dx) < Math.abs(dy)) return; from.on = true; swallow = true; el.setPointerCapture(e.pointerId); el.toggleAttribute("data-moving", true); el.querySelectorAll("[data-touched]").forEach((t) => t.removeAttribute("data-touched")); }
        let to = from.at + dx;
        const edge = to > 0 ? "leading" : "trailing";
        if (!sides[edge]) to = to / 8; else if (!el.hasAttribute("data-full")) { const w = width(edge); if (Math.abs(to) > w) to = Math.sign(to) * (w + (Math.abs(to) - w) / 8); }
        put(sides[edge] ? to : 0);
        if (sides[edge]) { width(edge); el.dataset.state = el.hasAttribute("data-full") && Math.abs(to) > el.offsetWidth * 0.6 ? "committed" : "revealed"; }
      });
      const end = (e) => {
        if (!from || e.pointerId !== from.id) return;
        const was = from, edge = x > 0 ? "leading" : "trailing", fast = Math.abs(e.clientX - was.x) / Math.max(1, e.timeStamp - was.time) > 0.5, further = x * was.at < 0 || Math.abs(x) > Math.abs(was.at); // Through closed to the other side is further, not back.
        from = undefined;
        el.removeAttribute("data-moving");
        if (!was.on) return;
        if (e.type === "pointercancel") swallow = false; // No click comes after it.
        if (e.type === "pointercancel") return show(open);
        if (!x || !sides[edge]) { toRow(); return show(); } // Dragged shut, or towards a side without actions.
        if (el.dataset.state === "committed") return commit(edge);
        const w = width(edge);
        const stays = further ? Math.abs(x) > w / 2 || fast : Math.abs(x) > w / 2 && !fast;
        if (!stays) toRow();
        show(stays ? edge : undefined);
      };
      el.addEventListener("pointerup", end);
      el.addEventListener("pointercancel", end);
      // The end of a swipe is not a tap, and a tap on an open row only closes it.
      el.addEventListener("click", (e) => { const swiped = swallow && e.detail > 0, shuts = open && row.contains(e.target); swallow = false; if (!swiped && !shuts) return; e.preventDefault(); e.stopPropagation(); if (!swiped) show(); }, { capture: true });
      /** Focus goes back to the row before its actions are gone. */
      const toRow = () => { if (Object.values(sides).some((x) => x.contains(document.activeElement))) controls(row)[0]?.focus(); };
      for (const side of Object.values(sides)) side.addEventListener("click", ({ detail }) => { if (isStill || el.hasAttribute("data-stays")) return; toRow(); setTimeout(() => { if (el.isConnected) (detail ? show : showNow)(); }); });
      // With the keyboard the actions come after the row. Tab opens the side that the next one is on and goes to it; leaving, or Escape, puts the row back.
      el.addEventListener("keydown", (e) => {
        if (e.key !== "Tab" || isStill || e.defaultPrevented) return;
        const actions = Object.values(sides).flatMap((x) => [...x.children]), at = actions.indexOf(e.target.closest(".ds-swipeActions-action")), last = controls(row).at(-1);
        const to = at >= 0 ? actions[at + (e.shiftKey ? -1 : 1)] : !e.shiftKey && e.target === last ? actions[0] : undefined, edge = to?.parentElement.dataset.edge;
        if (!to || edge === open) return;
        e.preventDefault();
        e.stopPropagation();
        showNow(edge);
        to.focus();
      });
      if (isStill) row.inert = true; // A picture of the end of a swipe: the row is out of sight.
      row.addEventListener("focusin", (e) => { if (open && e.target.matches(":focus-visible")) showNow(); }); // All of a row that has focus shows.
      el.addEventListener("focusout", (e) => { if (open && !from && e.target.closest(".ds-swipeActions-side") && e.relatedTarget && !e.relatedTarget.closest(".ds-swipeActions-action")) showNow(); });
      el.addEventListener("keydown", (e) => { if (e.key === "Escape" && open) { e.preventDefault(); toRow(); showNow(); } });
      el.swipe = { read: () => (isStill ? undefined : (open ?? "")), write: (edge) => show(sides[edge] ? edge : undefined) };
      // A press anywhere else, or a scroll, closes an open row.
      if (!shuts) {
        shuts = true;
        const opened = (e) => [...document.querySelectorAll(".ds-swipeActions[data-open]")].filter((o) => !o.contains(e.target) && !o.closest(".lib-specimen") && !(e.target === null && o.contains(document.activeElement))); // Focus on an action keeps its row open while the page scrolls to it.
        const shut = (e) => opened(e).forEach((o) => o.swipe?.write());
        /** The outermost box in the style: the page a row is on. What lies outside it, such as the gallery's own bar, is not part of the page. */
        const pageOf = (el) => { let page = el.closest(".ds-root"); while (page?.parentElement?.closest(".ds-root")) page = page.parentElement.closest(".ds-root"); return page; };
        // The press that closes a row on its own page does nothing more: no pressed look, no focus, no held menu and no click for what is under it. A drag goes on, so a swipe on another row opens that one.
        let spent = false;
        const end = (e) => { if (!spent || !e.isTrusted) return; e.preventDefault(); e.stopPropagation(); if (e.type === "click") spent = false; };
        const press = (e) => {
          const own = opened(e).filter((o) => pageOf(o)?.contains(e.target)); // A press on what is not part of the page leaves its row open.
          spent = e.isTrusted && !e.button && own.length > 0;
          own.forEach((o) => o.swipe?.write());
          if (spent) { e.preventDefault(); e.isSpent = true; }
        };
        document.addEventListener("pointerdown", press, true);
        document.addEventListener("keydown", () => { spent = false; }, true);
        for (const type of ["mousedown", "click"]) document.addEventListener(type, end, true);
        document.addEventListener("scroll", (e) => { if (e.target !== document && e.target.contains?.(document.querySelector(".ds-swipeActions[data-open]"))) shut({ target: null }); }, { capture: true, passive: true });
      }
    },
    keep: { read: (el) => el.swipe?.read(), write: (el, edge) => { if (edge !== undefined) el.swipe?.write(edge); } },
  });
})();
