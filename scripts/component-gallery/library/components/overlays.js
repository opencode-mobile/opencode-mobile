// Overlays. Recipe: ../README.md
// `closed` (or `hidden`) draws the trigger, which opens the real overlay in the browser's top layer. Every other
// state draws the open overlay in a phone-sized frame, or bare inside its positioned parent with framed: false.
(() => {
  const { define, esc, fadeOut, parts, focus: { scrolls } } = window.DSLibrary;
  const { uid, frame, rove, trap, meet, hold, still } = parts, { controls } = window.DSLibrary.focus;
  /** Moves focus into what just opened, but not on the side of a comparison that only follows the other one. */
  const enter = (el) => { if (!el?.closest("[data-echo], [data-quiet]")) el?.focus(); };
  /** Two sides of a comparison are both open, and a modal dialog would put the other one out of reach. The one that follows opens without taking focus. */
  const openDialog = (dialog) => { if (!dialog.closest(".lib-half")) dialog.showModal(); else if (dialog.closest("[data-echo]")) dialog.setAttribute("open", ""); else dialog.show(); };
  /** The part of each overlay that scrolls when there is not room for all of it. */
  const BODY = ".ds-bottomSheet-body, .ds-dialog-body, .ds-modal-body, .ds-popover-body";
  const measureBody = (host) => host.querySelector(BODY)?.measure?.();

  const trigger = (ctx, label) => ctx.render("button", { emphasis: "secondary", label });
  /** A modal: the same scrim and panel in a frame, bare, or in a native <dialog> behind a trigger. */
  function modal(id, p, ctx, label, panel) {
    const inside = `<div class="ds-scrim"></div>${panel}`;
    if (p.state === "closed") return `<div ${ctx.attrs(id, p)}>${trigger(ctx, label)}<dialog class="ds-overlay" aria-label="${esc(p.title || p.accessibilityLabel)}">${inside}</dialog></div>`;
    const open = `<div ${ctx.attrs(id, p, { class: "ds-overlay-still" })}>${inside}</div>`;
    return p.framed === false ? open : frame(ctx, open);
  }
  parts.modal = modal;
  /** Writes down what the caller says of a tap outside. */
  const outside = (html, p) => (p.dismissOutside === undefined ? html : html.replace(/data-ds="(dialog|modal)"/, `$& data-outside="${Boolean(p.dismissOutside)}"`));
  parts.attachModal = attachModal;
  /** The actions in one row when there is a leading one: it at the start, the others at the end, or on a line below. */
  const split = (ctx, leading, actions) => {
    const button = (a, emphasis) => ctx.render("button", { size: "compact", label: a.label, emphasis: a.emphasis ?? emphasis });
    return ctx.render("splitRow", { start: [button(leading, "secondary")], end: actions.map((a) => button(a, "primary")) });
  };
  /** What has a place of its own in the head or the foot of a sheet. `actions` are { glyph, label, emphasis, look }, or one { label } for a Button. One that shows `close` closes. */
  const headed = (ctx, actions, place) => {
    if (!actions?.length) return "";
    const joined = place === "end" && actions.length > 1 && ctx.settings("bottomSheet").headGroup === "joined";
    const drawn = parts.headActions(joined ? ctx.withSettings("topBar", { actionFill: "tonal", actionGroup: "joined" }) : ctx, actions.map((a) => (a.glyph || typeof a === "string" ? a : ctx.render("button", { size: "compact", label: a.label, emphasis: a.emphasis ?? "secondary" }))), place);
    let n = -1;
    return drawn.replaceAll("<button", () => (actions[++n]?.glyph === "close" ? "<button data-closes data-own" : "<button"));
  };
  const footed = (id, foot, actions) => (foot ? `<div class="ds-overlay-foot ds-${id}-foot"${actions ? "" : " data-last"}>${foot}</div>` : "");
  /** Where focus starts in a sheet with buttons in its head: past them, unless there is nothing else. */
  parts.firstPastHead = (panel) => { const all = controls(panel); return all.find((x) => !x.closest(".ds-topBar-loose")) ?? all[0]; };
  /** Buttons inside `.ds-overlay-actions` close, and so does a `ds-close` event; Escape and the return of focus come with <dialog>. */
  function attachModal(el, { light, focus }) {
    if (el.dataset.outside) light = el.dataset.outside === "true"; // The caller says so.
    const body = el.querySelector(BODY);
    if (body) scrolls(body, el.querySelector('[role="heading"]')?.textContent);
    for (const x of el.querySelectorAll("[data-closes]")) x.addEventListener("click", () => x.dispatchEvent(new CustomEvent("ds-close", { bubbles: true })));
    const dialog = el.querySelector(":scope > dialog");
    if (!dialog) return;
    el.querySelector(":scope > .ds-button").addEventListener("click", () => { openDialog(dialog); measureBody(dialog); if (focus) enter(dialog.querySelector(focus)); else if (dialog.querySelector(".ds-topBar-loose")) enter(parts.firstPastHead(dialog)); });
    // One that lies on top of this one is inside it in the page, and what happens there is not for this one.
    const mine = (e) => e.target.closest("dialog") === dialog;
    dialog.addEventListener("click", (e) => { if (mine(e) && (e.target.closest(".ds-overlay-actions button:not([data-stays])") || (light && e.target.matches(".ds-scrim")))) dialog.close(); });
    dialog.addEventListener("ds-close", (e) => { if (mine(e)) dialog.close(); });
    dialog.addEventListener("keydown", (e) => { if (!e.defaultPrevented) trap(dialog, e); });
    return dialog;
  }
  /**
   * Put a popover next to its anchor, on the other side when there is no room, inside the window or inside `within`, a positioned
   * element that may be drawn smaller than it is. When it fits on neither side it takes the larger one and scrolls. Returns its side.
   */
  function place(anchor, pop, { edge, align, within, margin, inset = 0, beside = false, at, limit }) {
    const box = within?.getBoundingClientRect() ?? { left: 0, top: 0 }, k = within ? box.height / within.offsetHeight || 1 : 1, rect = anchor.getBoundingClientRect(), css = getComputedStyle(within ?? pop);
    const a = { left: (rect.left - box.left) / k, right: (rect.right - box.left) / k, top: (rect.top - box.top) / k, bottom: (rect.bottom - box.top) / k, width: rect.width / k };
    const safe = (side) => (within ? parseFloat(css.getPropertyValue(`--ds-safe-${side}`)) || 0 : 0), lane = within ? undefined : anchor.closest(".lib-half")?.getBoundingClientRect(), from = lane?.left ?? 0, W = within?.offsetWidth ?? lane?.right ?? innerWidth, H = (within?.offsetHeight ?? innerHeight) - safe("bottom");
    pop.style.maxBlockSize = "";
    const w = pop.offsetWidth, gap = parseFloat(getComputedStyle(pop).marginTop), side = margin ?? gap, rtl = getComputedStyle(anchor).direction === "rtl", other = edge === "above" ? "below" : "above";
    const room = { above: a.top - safe("top") - gap * 2, below: H - a.bottom - gap * 2 };
    let h = pop.offsetHeight, on;
    if (limit) { // A menu: README, "Menu, Context Menu".
      pop.style.maxBlockSize = "none";
      const want = pop.offsetHeight, whole = H + safe("bottom");
      if (at || beside) { // It belongs to no side: all the window has for it.
        h = Math.max(Math.min(want, limit.tallest === "room" ? Infinity : whole * (limit.share ?? 0.6), H - safe("top") - limit.end * 2), Math.min(want, limit.least));
        on = "below";
      } else ({ side: on, height: h } = window.DSLibrary.menuPlace({ window: whole, safeTop: safe("top"), safeBottom: safe("bottom"), top: a.top, bottom: a.bottom, want, gap, edge, ...limit }));
      pop.style.maxBlockSize = h < want ? `${h}px` : "none";
    } else {
      on = h <= room[edge] ? edge : h <= room[other] ? other : room[edge] >= room[other] ? edge : other;
      if (h > room[on]) { h = Math.max(0, room[on]); pop.style.maxBlockSize = `${h}px`; }
    }
    const foot = limit?.end ?? 0;
    if (at) { // A corner at a pointer, and wholly in the window.
      const [px, py] = [(at.x - box.left) / k, (at.y - box.top) / k];
      Object.assign(pop.style, { left: `${Math.max(from, Math.min(rtl ? px - w : px, W - w))}px`, top: `${Math.max(safe("top") + foot, Math.min(py, H - foot - pop.offsetHeight)) - gap}px` });
      return "below";
    }
    if (beside) { Object.assign(pop.style, { left: `${rtl ? a.right + gap : a.left - gap - w}px`, top: `${Math.max(safe("top"), Math.min(a.top, H - foot - pop.offsetHeight)) - gap}px` }); return "below"; }
    const start = rtl ? a.right - w : a.left, end = rtl ? a.left + inset : a.right - w - inset, x = Math.max(from + side, Math.min({ center: a.left + (a.width - w) / 2, start, end }[align], W - w - side));
    pop.style.top = `${on === "above" ? a.top - h - gap * 2 : a.bottom}px`;
    pop.style.left = `${x}px`;
    pop.style.setProperty("--at", `${a.left + a.width / 2 - x}px`); // Where an arrow points at the middle of the anchor.
    pop.dataset.side = on;
    return on;
  }
  /**
   * The tap outside that closes `pop` does nothing else, and focus goes back to `button`. The browser closes it, and would hand the tap on to
   * what it hits, such as the scrim of a sheet under it. A tap on `button` is as it was, and so
   * is one on something that is not the library's, but for focus that would be on nothing.
   */
  function closesOnly(button, pop) {
    const down = (e) => {
      if (pop.contains(e.target) || button.contains(e.target)) return;
      if (!e.target.closest(".ds-root")) {
        if (pop.contains(document.activeElement)) pop.addEventListener("toggle", () => { if (document.activeElement === document.body) button.focus({ preventScroll: true }); }, { once: true });
        return;
      }
      const over = new AbortController(), how = { capture: true, signal: over.signal };
      const stop = (x) => { x.preventDefault(); x.stopImmediatePropagation(); };
      addEventListener("mousedown", stop, how);
      addEventListener("click", (x) => { stop(x); over.abort(); button.focus({ preventScroll: true }); }, how);
      // A press that became a scroll or a drag has no click.
      for (const type of ["pointerdown", "keydown"]) addEventListener(type, () => over.abort(), how);
    };
    pop.addEventListener("toggle", (e) => { if (e.newState === "open") addEventListener("pointerdown", down, true); else removeEventListener("pointerdown", down, true); });
  }
  /** A native popover that opens from `button`. `open` runs once it is placed. The page scrolling away closes it. */
  function attachPopover(button, pop, { how, open: opened, menu }) {
    const close = () => pop.hidePopover();
    button.setAttribute("aria-haspopup", menu ? "menu" : "dialog");
    button.setAttribute("aria-expanded", "false");
    pop.addEventListener("toggle", (e) => {
      const open = e.newState === "open";
      button.setAttribute("aria-expanded", open);
      if (open) { place(button, pop, how); opened(); addEventListener("scroll", close, { once: true }); } else removeEventListener("scroll", close);
    });
    pop.addEventListener("keydown", (e) => trap(pop, e));
    closesOnly(button, pop);
    return close;
  }

  /* ---------- Bottom Sheet ---------- */
  const CLOSE = { glyph: "close", label: "Close" };
  const choice = (ctx) => ctx.render("listItem", { title: "Also what is closed today", trailing: "control", trailingContent: ctx.render("switch", { accessibilityLabel: "Also what is closed today" }) });
  /** The title goes on a line of its own, under the buttons, when a word of it would break beside them. */
  function fitTitle(el) {
    const row = el.querySelector(".ds-bottomSheet-titleRow"), title = row?.querySelector("[role=heading]");
    if (!title) return;
    const measure = () => {
      if (!row.offsetWidth) return;
      row.removeAttribute("data-under");
      title.style.overflowWrap = "normal";
      row.toggleAttribute("data-under", title.scrollWidth > title.clientWidth + 1);
      title.style.overflowWrap = "";
    };
    measure();
    new ResizeObserver(measure).observe(row);
  }
  /** The bar of the screen that an `aboveBar` sheet lies on, while it is there. */
  parts.barUnder = (el) => { const bar = el.dataset.edge === "aboveBar" ? el.parentElement?.querySelector(":scope > .ds-screenScaffold > .ds-screenScaffold-bottomBar") : undefined; return bar?.querySelector(":scope > .ds-tabBar")?.checkVisibility() ? bar : undefined; };
  /** Puts an `aboveBar` sheet over that bar and says which kind it is: a docked bar ends the scrim, a floating one stands on it. */
  function overBar(el) {
    const host = el.parentElement;
    if (el.dataset.edge !== "aboveBar" || !host) return;
    const measure = () => {
      if (!el.isConnected) { watch.disconnect(); if (!host.querySelector(':scope > .ds-bottomSheet[data-edge="aboveBar"]')) host.classList.remove("ds-bottomSheet-host"); return; }
      const bar = parts.barUnder(el), tabs = bar?.querySelector(":scope > .ds-tabBar"), scale = host.getBoundingClientRect().height / host.offsetHeight || 1;
      host.classList.toggle("ds-bottomSheet-host", !!bar);
      if (!bar) { delete el.dataset.bar; return; }
      el.dataset.bar = tabs.dataset.setContainer;
      const top = Math.min(...[...bar.children].map((x) => x.getBoundingClientRect().top));
      el.style.setProperty("--bar-height", `${(host.getBoundingClientRect().bottom - top) / scale}px`);
    };
    const watch = new ResizeObserver(measure), bar = host.querySelector(":scope > .ds-screenScaffold > .ds-screenScaffold-bottomBar");
    measure();
    for (const x of [host, el, bar]) if (x) watch.observe(x);
    // On the component's page there is no screen that opens and closes it.
    if (!host.matches(".ds-bottomSheet-stage")) return;
    const show = (open) => { el.hidden = !open; };
    el.addEventListener("ds-close", () => { show(false); host.querySelector(".ds-screenScaffold-content button").focus(); });
    el.querySelector(".ds-scrim").addEventListener("click", () => show(false));
    bar.addEventListener("click", (e) => { if (e.target.closest("button")) show(false); });
    host.querySelector(".ds-screenScaffold-content button").addEventListener("click", () => { show(true); enter(parts.firstPastHead(el)); });
  }
  /** `letGo: near`: how fast a drag is a flick, in units a second, and under which share of the lowest stop a slow one closes. README, Bottom Sheet. */
  const FLICK = 900, LEAVES = 0.6, WIDE = 600;
  /** The stops of a sheet: a `compact` one that is taller than its most rests at half, and one that grows goes from its lowest to full. */
  function sheetStops(el) {
    const panel = el.querySelector(".ds-bottomSheet-panel"), layer = panel.parentElement, body = panel.querySelector(".ds-bottomSheet-body"), button = panel.querySelector(".ds-bottomSheet-grow button");
    const at = (name) => { const had = panel.dataset.stop; panel.dataset.stop = name; panel.style.transition = "none"; const size = panel.offsetHeight; if (had) panel.dataset.stop = had; else delete panel.dataset.stop; panel.offsetHeight; panel.style.transition = ""; return size; };
    const measure = () => {
      if (!layer.offsetWidth) return;
      el.toggleAttribute("data-wide", layer.offsetWidth >= WIDE);
      if (el.dataset.detent !== "compact") return;
      const css = getComputedStyle(panel), most = parseFloat(css.getPropertyValue("--ds-bottomSheet-compactMost")) || parseFloat(css.getPropertyValue("--ds-size-touch")) * 9, whole = el.dataset.setCompactOf === "card" ? panel.offsetHeight - body.offsetHeight + body.scrollHeight : body.scrollHeight;
      el.toggleAttribute("data-half", whole > most + 1);
    };
    const to = (name) => {
      if ((panel.dataset.stop ?? "low") === name) return;
      panel.dataset.stop = name;
      if (button) button.querySelector(".ds-button-label, span")?.replaceChildren(name === "full" ? panel.dataset.shrink : panel.dataset.grow);
      el.dispatchEvent(new CustomEvent("ds-stop", { bubbles: true, detail: name }));
    };
    button?.addEventListener("click", () => to(panel.dataset.stop === "full" ? "low" : "full"));
    measure();
    if (window.ResizeObserver) { const watch = new ResizeObserver(measure); for (const x of [layer, ...body.children]) watch.observe(x); }
    return { low: () => at("low"), full: () => at("full"), to };
  }
  const RESET = { leadingAction: { label: "Reset", emphasis: "danger" }, actions: [{ label: "Cancel", emphasis: "secondary" }, { label: "Apply" }] };
  define({
    id: "bottomSheet",
    sample: { title: "Sort places", actions: [{ label: "Done" }] },
    compare: [{ state: "open" }, { state: "open", actions: [], headEnd: [{ glyph: "search", label: "Search" }, CLOSE] }],
    settings: [{ key: "material", props: { state: "open" } }, { key: "fill", props: { state: "open" } }, { key: "foot", props: { state: "open", edge: "floating" } }, { key: "footRadius", props: { state: "open", edge: "floating" }, with: { foot: "window" } }, { key: "headGroup", props: { state: "open", headEnd: [{ glyph: "search", label: "Search" }, CLOSE], actions: [] } }, { key: "footRoom", props: { state: "open", edge: "floating" }, with: { foot: "window" } }, { key: "compactOf", props: { state: "open", detent: "compact" } }, { key: "travel" }, { key: "letGo", props: { grows: "full", detent: "half" } }, { key: "wide", props: { edge: "floating" } }],
    extra: [
      { title: "leadingAction", items: [{ label: "", props: { state: "open", ...RESET } }] },
      { title: "grows and top", items: [
        { label: "try it, from half to full", make: (ctx) => ({ detent: "half", grows: "full", headEnd: [CLOSE], top: ctx.render("searchField", { state: "empty", placeholder: "Search places", accessibilityLabel: "Search places" }), growLabel: "Expand", shrinkLabel: "Collapse", actions: [] }) },
        { label: "title on one line", props: { state: "open", title: "Everything within walking distance of the lighthouse", titleMaxLines: 1, actions: [], headEnd: [CLOSE] } },
      ] },
      { title: "head and foot", items: [
        { label: "a close button", props: { state: "open", actions: [], headEnd: [CLOSE] } },
        { label: "both ends", props: { state: "open", headStart: [{ glyph: "arrowLeft", label: "Back" }], headEnd: [{ glyph: "search", label: "Search" }, CLOSE] } },
        { label: "a long title", props: { state: "open", title: "Everything within walking distance of the lighthouse", actions: [], headEnd: [CLOSE] } },
        { label: "a row over the actions", make: (ctx) => ({ state: "open", foot: choice(ctx) }) },
        { label: "try it", make: (ctx) => ({ headEnd: [CLOSE], foot: choice(ctx) }) },
      ] },
      { title: "edge, with a bar that works", items: [{ label: "aboveBar", props: { edge: "aboveBar", state: "open", actions: [], headEnd: [CLOSE] } }] },
    ],
    // `content` is HTML. actions: [{ label, emphasis }]. `leadingAction` is one more of them, for the start of their row.
    // `headStart` and `headEnd` are lists of actions as a Top Bar takes them, `foot` HTML that stays in view under the content, `top` over it.
    // `titleContent` is HTML that is drawn for the title, which still names the sheet. The element sends `ds-stop`, `low` or `full`.
    // `keyboard` changes nothing here: the browser moves the page itself.
    render(p, ctx) {
      const s = ctx.settings("bottomSheet");
      const content = p.content ?? ctx.stack([["Nearest first", "By walking time"], ["Newest first", "By the day you saved it"], ["By name", "A to Z"]].flatMap(([a, b], i) => [i ? ctx.render("divider") : "", ctx.stack([ctx.render("text", { role: "body", text: a }), ctx.render("text", { role: "caption", tone: "muted", text: b })], { gap: "xxs" })]).filter(Boolean), { gap: "md" });
      const actions = p.leadingAction ? split(ctx, p.leadingAction, p.actions ?? []) : (p.actions ?? []).map((a) => ctx.render("button", { width: "fill", label: a.label, emphasis: a.emphasis ?? "primary" })).join("");
      const title = p.title ? `<span ${ctx.look({ text: s.titleText })} role="heading" aria-level="2"${p.titleContent ? ` aria-label="${esc(p.title)}"` : ""}${p.titleMaxLines ? ` data-lines style="--lines:${Number(p.titleMaxLines)}"` : ""}>${p.titleContent ?? esc(p.title)}</span>` : "", sides = headed(ctx, p.headStart, "start") + headed(ctx, p.headEnd, "end");
      // Without a title the panel is named by `accessibilityLabel`, and without anything in it there is no head.
      const bar = s.grabber === "bar" ? '<i class="ds-bottomSheet-grabber"></i>' : "", head = title || sides || bar ? `<div class="ds-bottomSheet-head">${bar}${sides ? `<div class="ds-bottomSheet-titleRow">${title}${sides}</div>` : title}</div>` : "", name = p.title || !p.accessibilityLabel || p.state === "closed" ? "" : ` role="dialog" aria-label="${esc(p.accessibilityLabel)}"`;
      const grow = p.grows === "full" && p.growLabel ? `<span class="ds-bottomSheet-grow">${ctx.render("button", { emphasis: "secondary", size: "compact", label: p.growLabel })}</span>` : "";
      const panel = `<div ${ctx.look({ class: "ds-bottomSheet-panel", ground: true, fill: s.fill, stroke: s.stroke, radius: s.radius, elevation: s.elevation, glass: ctx.glass("bottomSheet") })}${name}${s.letGo === "near" ? " data-flicks" : ""}${grow ? ` data-grow="${esc(p.growLabel)}" data-shrink="${esc(p.shrinkLabel ?? p.growLabel)}"` : ""}>${head}${p.top ? `<div class="ds-bottomSheet-top">${p.top}</div>` : ""}<div class="ds-bottomSheet-body"${head ? "" : " data-first"}>${content}</div>${footed("bottomSheet", p.foot, actions)}${actions ? `<div class="ds-overlay-actions ds-bottomSheet-actions">${actions}</div>` : ""}${grow}</div>`;
      if (p.edge !== "aboveBar" || p.framed === false || p.state === "closed") return modal("bottomSheet", p, ctx, "Open sheet", panel);
      const page = ctx.render("screenScaffold", { topBar: ctx.render("topBar", { title: "Places", actions: [] }), content: trigger(ctx, "Open sheet"), bottomBar: ctx.render("tabBar") });
      return `<div class="ds-frame"><div class="ds-frame-screen ds-bottomSheet-stage">${page}${modal("bottomSheet", { ...p, framed: false }, ctx, "", panel)}</div></div>`;
    },
    // The head drags the sheet; past a quarter of its height it closes.
    attach(el) {
      const dialog = attachModal(el, { light: true });
      fitTitle(el);
      const stops = sheetStops(el);
      if (!dialog) {
        overBar(el);
        // The page it lies on in its own frame: only the bar there still works.
        if (el.parentElement.matches(".ds-bottomSheet-stage")) for (const part of el.parentElement.querySelectorAll(":scope > .ds-screenScaffold > :is(.ds-screenScaffold-topBar, .ds-screenScaffold-middle)")) part.inert = true;
        return;
      }
      const panel = dialog.querySelector(".ds-bottomSheet-panel"), head = dialog.querySelector(".ds-bottomSheet-head");
      const near = panel.hasAttribute("data-flicks"), grows = el.dataset.grows === "full";
      let from = null, moved = 0, high = 0, low = 0, full = 0, speed = 0, last;
      dialog.addEventListener("close", () => stops.to("low"));
      // Down it moves, and up it gets taller, as far as it may grow.
      const drag = (y) => {
        const now = performance.now();
        if (last && now > last.at) speed = (y - last.y) / (now - last.at) * 1000;
        last = { y, at: now };
        moved = y;
        const tall = Math.min(grows ? full : high, high - y);
        panel.style.blockSize = grows && tall > low ? `${tall}px` : grows ? `${low}px` : "";
        panel.style.translate = `0 ${Math.max(0, grows ? low - tall : y)}px`;
      };
      const end = (done) => {
        if (from === null) return;
        const tall = high - moved;
        from = null;
        el.dataset.state = "closed";
        panel.style.translate = panel.style.blockSize = "";
        if (!done) return;
        if (!near) { if (tall < low * 3 / 4) return dialog.close(); return stops.to(grows && tall > (low + full) / 2 ? "full" : "low"); }
        if (Math.abs(speed) > FLICK && performance.now() - last.at < 100) { if (speed < 0) stops.to(grows ? "full" : "low"); else if (high > low + 1) stops.to("low"); else dialog.close(); return; }
        if (tall < low * LEAVES) dialog.close(); else stops.to(grows && tall > (low + full) / 2 ? "full" : "low");
      };
      if (!head) return;
      head.addEventListener("pointerdown", (e) => { if (e.target.closest("button")) return; from = e.clientY; moved = speed = 0; last = undefined; high = panel.offsetHeight; low = stops.low(); full = stops.full(); head.setPointerCapture(e.pointerId); el.dataset.state = "dragging"; });
      head.addEventListener("pointermove", (e) => { if (from !== null) drag(e.clientY - from); });
      head.addEventListener("pointerup", () => end(true));
      head.addEventListener("pointercancel", () => end(false));
    },
  });

  /* ---------- Dialog ---------- */
  const DIALOG = {
    alert: { title: "Ferry cancelled", body: "The evening ferry does not run today. The next one leaves at seven tomorrow.", actions: [{ label: "OK" }], open: "Show alert" },
    confirm: { title: "Leave without saving?", body: "The changes to this trip are not saved yet.", actions: [{ label: "Stay", emphasis: "secondary" }, { label: "Leave" }], open: "Ask to confirm" },
    destructive: { title: "Delete this trip?", body: "Its route, notes and photos go with it. This cannot be undone.", actions: [{ label: "Cancel", emphasis: "secondary" }, { label: "Delete", emphasis: "danger" }], open: "Delete trip" },
  };
  const DISCARD = { kind: "confirm", leadingAction: { label: "Discard", emphasis: "danger" }, actions: [{ label: "Stay", emphasis: "secondary" }, { label: "Save" }] };
  define({
    id: "dialog",
    compare: [{ kind: "destructive", state: "open" }],
    settings: [{ key: "actions", props: { state: "open", ...DISCARD } }, { key: "fill", props: { state: "open" } }, { key: "bodyText", values: ["body", "bodyTight", "caption"], props: { state: "open" } }, { key: "actionsWidth", props: { state: "open", kind: "confirm" } }, { key: "tooTall", props: { state: "open", kind: "confirm", body: Array(12).fill("The changes to this trip are not saved yet.").join(" ") } }, { key: "travel" }, { key: "firstFocus" }, { key: "shadowForm", props: { state: "open" }, with: { elevation: "mid" } }, { key: "actionSize", props: { state: "open", kind: "confirm" } }],
    extra: [{ title: "content", items: [{ label: "a field, and an action that waits for it", make: (ctx) => ({ state: "open", kind: "confirm", title: "Rename trip", body: "", content: ctx.render("textInput", { state: "empty", placeholder: "Name", accessibilityLabel: "Name" }), actions: [{ label: "Cancel", emphasis: "secondary", cancels: true }, { label: "Rename", enabled: false }] }) }] },
      { title: "leadingAction", items: [{ label: "", props: { state: "open", ...DISCARD } }, { label: "too long for one line", props: { state: "open", ...DISCARD, leadingAction: { label: "Throw the changes away", emphasis: "danger" } } }] }],
    // `content` is HTML under the text. `dismissOutside` says whether a tap outside closes it, whatever its kind.
    // actions: [{ label, emphasis, enabled, cancels, closes }], the main one last. A stack shows it first, and `leadingAction` after all of them.
    render(p, ctx) {
      const s = ctx.settings("dialog"), c = { ...DIALOG[p.kind], ...p }, stacked = s.actions === "stack", leading = c.leadingAction, title = uid(), body = uid();
      const actions = leading && !stacked ? split(ctx, leading, c.actions) : (stacked ? [...c.actions].reverse().concat(leading ? { emphasis: "secondary", ...leading } : []) : c.actions).map((a) => ctx.render("button", { label: a.label, emphasis: a.emphasis ?? "primary", size: stacked ? "regular" : s.actionSize, width: stacked || s.align === "center" || s.actionsWidth === "equal" ? "fill" : "hug", ...(a.enabled === false ? { state: "disabled" } : {}) }).replace("<button", a.closes === false ? "<button data-stays" : "<button")).join("");
      const panel = `<div ${ctx.look({ class: "ds-dialog-panel", ground: true, fill: s.fill, stroke: s.stroke, radius: ctx.corner("dialog"), elevation: s.elevation })}${s.firstFocus === "none" ? ' tabindex="-1"' : ""} role="${p.kind === "confirm" ? "group" : "alert"}" aria-labelledby="${title}" aria-describedby="${body}"><span ${ctx.look({ text: s.titleText })} id="${title}" role="heading" aria-level="2">${esc(c.title)}</span><div ${ctx.look({ class: "ds-dialog-body", text: s.bodyText })} id="${body}">${esc(c.body)}${c.content ? `<div class="ds-dialog-content">${c.content}</div>` : ""}</div><div class="ds-overlay-actions ds-dialog-actions">${actions}</div></div>`;
      return outside(modal("dialog", { ...p, title: c.title }, ctx, c.open, panel), p);
    },
    // An alert has to be answered, so only a confirm closes from the scrim. A destructive one starts on Cancel.
    attach: (el) => { attachModal(el, { light: el.dataset.kind === "confirm", focus: el.dataset.setFirstFocus === "none" ? ".ds-dialog-panel" : el.dataset.kind === "destructive" ? '.ds-button[data-emphasis="secondary"]' : undefined }); },
  });

  /* ---------- Menu ---------- */
  const SECTIONS = {
    plain: [[{ label: "Rename" }, { label: "Duplicate" }, { label: "Move to folder" }], [{ label: "Print" }]],
    icon: [[{ label: "Rename", glyph: "edit" }, { label: "Duplicate", glyph: "copy" }, { label: "Move to folder", glyph: "folder" }], [{ label: "Share", glyph: "share" }]],
    checked: [[{ label: "Nearest first", checked: true }, { label: "Newest first", checked: false }, { label: "By name", checked: false }]],
    danger: [[{ label: "Rename", glyph: "edit" }, { label: "Share", glyph: "share" }], [{ label: "Delete", glyph: "trash", danger: true }]],
  };
  /** The panel of a Menu or a Context Menu, with the settings of `id`. */
  function menuPanel(ctx, id, p, extra = "") {
    const s = ctx.settings(id), sections = p.sections ?? (p.items ? [p.items] : SECTIONS[p.item]);
    const all = sections.flatMap((x) => x.items ?? x), column = s.glyphColumn === "menu" && all.some((x) => x.glyph);
    let n = -1;
    const row = (item) => {
      const state = ++n === 1 && ["pressed", "disabled"].includes(p.state) ? p.state : item.disabled ? "disabled" : "enabled", radio = item.checked !== undefined;
      return `<button type="button" role="${radio ? "menuitemradio" : "menuitem"}"${radio ? ` aria-checked="${item.checked}"` : ""} ${ctx.look({ class: "ds-menu-item", text: s.text, press: true })} data-state="${state}"${state === "disabled" ? ' aria-disabled="true"' : ""}${item.danger ? " data-danger" : ""}${item.subtitle ? " data-two" : ""}${item.id ? ` id="${esc(item.id)}"` : ""}${item.accessibilityLabel ? ` aria-label="${esc(item.accessibilityLabel)}"` : ""}>${item.glyph ? ctx.icon(item.glyph) : column ? '<i class="ds-menu-space"></i>' : ""}<span>${item.subtitle ? `<span>${esc(item.label)}</span><span ${ctx.look({ class: "ds-menu-subtitle", text: s.subtitleText })}>${esc(item.subtitle)}</span>` : esc(item.label)}</span>${item.shortcut ? `<span ${ctx.look({ class: "ds-menu-end ds-menu-shortcut", text: "caption" })} aria-hidden="true">${esc(item.shortcut)}</span>` : item.count !== undefined ? `<span ${ctx.look({ class: "ds-menu-end", text: "caption" })}${item.countLabel ? ` aria-label="${esc(item.countLabel)}" role="img"` : ""}>${esc(item.count)}</span>` : ""}${radio ? `<span class="ds-menu-check">${ctx.icon("check")}</span>` : ""}</button>`;
    };
    // A section is a list of items, or { heading, items, divider }. `divider: false` leaves out the line before it.
    const divider = `<div class="ds-menu-divider">${ctx.render("divider")}</div>`, set = ["headingWeight", "headingCase", "labelCut", "width", "glyphColumn", "dangerColor", "disabledLook", "press", "subtitleColor", "tallest", "strokePlace", "countDigits", "separatorStroke"].map((key) => ` data-set-${key.replace(/[A-Z]/g, (x) => `-${x.toLowerCase()}`)}="${s[key]}"`).join("") + (s.runs === "beforeClose" ? " data-runs-first" : "");
    const body = sections.map((x, i) => {
      const items = x.items ?? x, name = x.heading ? uid() : "", line = i > 0 && x.divider !== false;
      return `${line ? divider : ""}<div role="group"${name ? ` aria-labelledby="${name}"` : ""}>${name ? `<div ${ctx.look({ class: "ds-menu-heading", text: s.headingText })} id="${name}"${i === 0 || line ? " data-first" : ""}>${esc(x.heading)}</div>` : ""}${items.map(row).join("")}</div>`;
    }).join("");
    return `<div ${ctx.look({ class: `ds-menu-panel${id === "menu" ? "" : ` ds-${id}-panel`}`, fill: "raised", stroke: s.stroke, radius: s.radius, elevation: s.elevation, glass: ctx.glass(id) })} role="menu" aria-label="${esc(p.accessibilityLabel ?? "Actions")}"${set}${extra}><div class="ds-menu-items">${body}</div></div>`;
  }
  /** What an item does, `ds-run` on it, before the menu closes or after: README, "Component readings". */
  const onPick = (menu, close) => menu.addEventListener("click", (e) => {
    const item = e.target.closest(".ds-menu-item"), run = () => item.dispatchEvent(new CustomEvent("ds-run", { bubbles: true }));
    if (!item) return;
    if (menu.hasAttribute("data-runs-first")) { run(); close(item); } else { close(item); run(); }
  });
  /** How tall a menu may get, for `place`. A Context Menu has Menu's share and its room at the edge. */
  const limitOf = (menu) => {
    const css = getComputedStyle(menu), px = (name) => parseFloat(css.getPropertyValue(name)), end = px("--ds-menu-endInset"), share = px("--ds-menu-tallestShare");
    return { tallest: menu.dataset.setTallest, share: Number.isNaN(share) ? undefined : share, end: Number.isNaN(end) ? px("--ds-space-xs") : end, least: menu.querySelector(".ds-menu-item")?.offsetHeight ?? 0 };
  };
  /** Where a menu stands to what opened it, from its `placement`. */
  const PLACED = { below: { edge: "below", align: "start" }, belowEnd: { edge: "below", align: "end" }, above: { edge: "above", align: "start" }, barEnd: { edge: "below", align: "end" }, beside: { edge: "below", align: "start", beside: true } };
  const spot = (el, menu) => {
    const px = (name) => { const v = getComputedStyle(menu).getPropertyValue(name); return v ? parseFloat(v) : undefined; };
    return { ...PLACED[el.dataset.placement ?? "below"], limit: limitOf(menu), margin: px("--ds-menu-windowInset"), inset: el.dataset.placement === "barEnd" ? px("--ds-menu-barInset") ?? 0 : 0 };
  };
  const FULL = [
    { heading: "This walk", items: [{ label: "Rename", glyph: "edit", shortcut: "R" }, { label: "Photos", glyph: "share", count: 12, countLabel: "12 photos" }] },
    { heading: "With others", divider: false, items: [{ label: "Share", subtitle: "Anyone with the link can see it" }] },
    { heading: "Away with it", items: [{ label: "Move", glyph: "folder", subtitle: "Offline just now", disabled: true }, { label: "Delete", glyph: "trash", danger: true }] },
  ];
  define({
    id: "menu",
    extra: [
      { title: "open, by item", items: ["plain", "icon", "checked", "danger"].map((item) => ({ label: item, props: { item, state: "open" } })) },
      { title: "more on an item", items: [{ label: "headings, subtitles, a shortcut and a count", props: { state: "open", sections: FULL } }] },
      { title: "placement", items: ["below", "belowEnd", "above", "barEnd", "beside"].map((placement) => ({ label: placement, props: { placement } })) },
    ],
    compare: [{ item: "danger", state: "open" }, { item: "checked", state: "open" }, { state: "open", sections: FULL }],
    settings: [{ key: "material", props: { state: "open", item: "danger" } }, ...["subtitleText", "subtitleColor", "headingText", "headingWeight", "headingCase", "labelCut", "width", "glyphColumn", "dangerColor", "disabledLook", "strokePlace", "countDigits", "separatorStroke"].map((key) => ({ key, ...(key.endsWith("Text") ? { values: ["caption", "overline", "labelSmall"] } : {}), props: { state: "open", sections: FULL } })), { key: "press", props: { state: "pressed" } }, { key: "runs", values: ["afterClose", "beforeClose"], alike: "`auto` is `afterClose` on the web, and neither changes a drawing" }, { key: "tallest", values: ["share"] }, { key: "itemRadius", values: ["none"] }, { key: "noRoom", alike: "iOS only: the web changes sides" }, { key: "trackingGrows", alike: "iOS only" }, { key: "separatorStroke", alike: "the web has no divider of its own: README, List Group" }],
    // sections: [[{ label, glyph, checked, danger, disabled, subtitle, shortcut, count, countLabel, accessibilityLabel, id }]], or `items` for one section without dividers.
    // `placement`: below, belowEnd, above, barEnd (what opened it is a bar) or beside.
    render(p, ctx) {
      const shown = p.state === "closed" ? "closed" : "open", panel = (extra) => menuPanel(ctx, "menu", p, extra);
      const outer = `${ctx.attrs("menu", { ...p, state: shown }, shown === "open" ? { class: "ds-menu-still" } : {})}${p.placement ? ` data-placement="${esc(p.placement)}"` : ""}`;
      if (shown === "closed") return `<div ${outer}>${trigger(ctx, p.item === "checked" ? "Sort" : "Actions")}${panel(` popover="auto"`)}</div>`;
      const open = `<div ${outer}>${panel("")}</div>`;
      return p.framed === false ? open : frame(ctx, open, { crop: "top" });
    },
    attach(el) {
      const menu = el.querySelector(".ds-menu-panel");
      rove(menu, ".ds-menu-item", { vertical: true });
      meet(menu);
      const pick = (item) => { if (item.hasAttribute("aria-checked")) menu.querySelectorAll("[aria-checked]").forEach((x) => x.setAttribute("aria-checked", x === item)); };
      if (!menu.popover) { menu.addEventListener("click", (e) => { const item = e.target.closest(".ds-menu-item"); if (item) pick(item); }); return; }
      const button = el.querySelector(":scope > .ds-button"), close = () => menu.hidePopover();
      button.popoverTargetElement = menu;
      button.setAttribute("aria-haspopup", "menu");
      button.setAttribute("aria-expanded", "false");
      menu.addEventListener("toggle", (e) => {
        const open = e.newState === "open";
        button.setAttribute("aria-expanded", open);
        if (open) { place(button, menu, spot(el, menu)); enter(menu.querySelector('[aria-checked="true"]') ?? menu.querySelector('.ds-menu-item:not([aria-disabled="true"])')); addEventListener("scroll", close, { once: true }); } else removeEventListener("scroll", close);
      });
      button.addEventListener("keydown", (e) => { if (e.key === "ArrowDown") { e.preventDefault(); menu.showPopover(); } });
      menu.addEventListener("keydown", (e) => trap(menu, e));
      closesOnly(button, menu);
      onPick(menu, (item) => { pick(item); close(); button.focus(); });
    },
    keep: {
      read: (el) => [...el.querySelectorAll("[aria-checked]")].findIndex((x) => x.getAttribute("aria-checked") === "true"),
      write: (el, at) => el.querySelectorAll("[aria-checked]").forEach((x, i) => x.setAttribute("aria-checked", i === at)),
    },
  });

  /* ---------- Tooltip ---------- */
  define({
    id: "tooltip",
    sample: { text: "Mark as favourite" },
    compare: [{ state: "shown", framed: false }],
    // `anchor` is the HTML of the element the hint is about.
    render(p, ctx) {
      const s = ctx.settings("tooltip"), id = uid(), shown = p.state === "shown";
      const anchor = p.anchor ?? ctx.render("iconButton", { emphasis: "secondary", glyph: "star", accessibilityLabel: "Favourite" });
      const tip = `<span ${ctx.look({ class: "ds-tooltip-tip", fill: s.fill, stroke: s.stroke, radius: s.radius, text: s.text })} role="tooltip" id="${id}"${shown ? "" : ' popover="manual"'}>${esc(p.text)}</span>`;
      const both = `<span ${ctx.attrs("tooltip", p)}>${shown && p.edge === "above" ? tip + anchor : anchor + tip}</span>`;
      return shown && p.framed !== false ? frame(ctx, "", { crop: "strip", page: `<div class="ds-tooltip-stage">${both}</div>` }) : both;
    },
    attach(el) {
      const tip = el.querySelector(".ds-tooltip-tip"), anchor = el.querySelector("button, a, [tabindex]") ?? el;
      anchor.setAttribute("aria-describedby", tip.id);
      if (!tip.popover) return;
      const show = () => { if (!tip.matches(":popover-open")) { tip.showPopover(); place(anchor, tip, { edge: el.dataset.edge, align: "center" }); } };
      const hide = () => { if (tip.isConnected && tip.matches(":popover-open")) tip.hidePopover(); };
      el.addEventListener("pointerenter", show);
      el.addEventListener("pointerleave", hide);
      el.addEventListener("focusin", show);
      el.addEventListener("focusout", hide);
      el.addEventListener("keydown", (e) => { if (e.key === "Escape") hide(); });
    },
  });

  /* ---------- Modal ---------- */
  const tripForm = (ctx) => ctx.stack([
    ctx.render("formField", { label: "Name", helper: "", input: ctx.render("textInput", { state: "empty", placeholder: "Weekend at the lake" }) }),
    ctx.render("formField", { label: "Note", requirement: "optional", helper: "", input: ctx.render("textArea", { state: "empty", limit: 0 }) }),
  ], { gap: "lg" });
  define({
    id: "modal",
    sample: { title: "New trip", actions: [{ label: "Create trip" }] },
    compare: [{ state: "open" }],
    settings: [{ key: "cover", props: { state: "open" } }, { key: "fill", props: { state: "open" } }, { key: "titleText", props: { state: "open" }, alike: "the title of the default style's Top Bar is `heading` itself" }, { key: "titleAlign", props: { state: "open", action: { label: "Save" }, actions: [] } }],
    extra: [{ title: "kind: centered", items: [{ label: "", make: (ctx) => ({ state: "open", ...welcome(ctx) }) }, { label: "try it", make: (ctx) => welcome(ctx) }] }, { title: "action", items: [{ label: "a Button", props: { state: "open", action: { label: "Save" }, actions: [] } }, { label: "an Icon Button", props: { state: "open", action: { glyph: "send", label: "Send" }, actions: [] } }] }, { title: "head and foot", items: [
      { label: "two actions in the head", props: { state: "open", headEnd: [{ glyph: "clock", label: "Earlier trips" }, { glyph: "plus", label: "Another trip" }], actions: [] } },
      { label: "a field at the foot", make: (ctx) => ({ state: "open", content: ctx.render("text", { role: "body", text: "Who is coming along?" }), foot: ctx.render("textInput", { state: "empty", placeholder: "Write a name", accessibilityLabel: "Name" }), actions: [] }) },
      { label: "a row over the actions", make: (ctx) => ({ state: "open", foot: choice(ctx) }) },
    ] }],
    // `content` is HTML. `action` is one { label, emphasis } or { glyph, label } at the end of the bar. `actions` stand at the foot, as a Bottom Sheet's.
    // `headEnd`, up to three of them, takes the place of `action`, and `foot` is HTML that stays in view under the content.
    // `kind: centered` is a card in the middle with nothing but its close button and `content`; the title names it and is not drawn.
    render(p, ctx) {
      if (p.kind === "centered") {
        const d = ctx.settings("dialog"), card = `<div ${ctx.look({ class: "ds-modal-panel ds-modal-centered", ground: true, fill: ctx.settings("modal").fill, elevation: d.elevation })} data-travel="${d.travel}"${d.shadowForm === "system" ? ' data-shadow="system"' : ""}><div class="ds-modal-corner">${headed(ctx, [CLOSE], "end")}</div><div class="ds-modal-body">${p.content ?? welcome(ctx).content}</div></div>`;
        return outside(modal("modal", { ...p, title: p.accessibilityLabel ?? p.title }, ctx, "Show welcome", card), p);
      }
      const s = ctx.settings("modal"), many = p.headEnd?.length, bar = ctx.withSettings("topBar", { titleAlign: s.titleAlign, fill: "transparent", ...(s.titleText === "auto" ? {} : { titleText: s.titleText }), ...(many ? { actionMaterial: "solid" } : {}) }), a = p.action;
      const action = a && (a.glyph ? { emphasis: "secondary", ...a } : ctx.render("button", { size: "compact", label: a.label, emphasis: a.emphasis ?? "primary" }));
      const actions = (p.actions ?? []).map((x) => ctx.render("button", { width: "fill", label: x.label, emphasis: x.emphasis ?? "primary" })).join("");
      const panel = `<div class="ds-modal-panel"${s.cover === "full" ? " data-covers" : ""}><div class="ds-modal-bar">${bar.render("topBar", { leading: p.leading, title: p.title, actions: many ? p.headEnd.map((x) => (x.glyph || typeof x === "string" ? x : ctx.render("button", { size: "compact", label: x.label, emphasis: x.emphasis ?? "secondary" }))) : action ? [action] : [] })}</div><div class="ds-modal-body">${p.content ?? tripForm(ctx)}</div>${footed("modal", p.foot, actions)}${actions ? `<div class="ds-overlay-actions ds-modal-actions">${actions}</div>` : ""}</div>`;
      return outside(modal("modal", p, ctx, "New trip", panel), p);
    },
    attach(el) {
      if (el.dataset.kind === "centered") return void attachModal(el, { light: true, focus: ":is(.ds-modal-body .ds-field-control, .ds-modal-panel:not(:has(.ds-modal-body .ds-field-control)) .ds-modal-corner button)" });
      const leave = el.querySelector(".ds-modal-bar .ds-topBar-side:not([data-end]) button");
      leave.dataset.own = "";
      leave.addEventListener("click", () => leave.dispatchEvent(new CustomEvent("ds-close", { bubbles: true })));
      attachModal(el, { focus: FIRST });
    },
  });
  const welcome = (ctx) => ({ kind: "centered", title: "Welcome", content: ctx.stack([ctx.render("text", { role: "title", text: "Plan your first trip" }), ctx.render("text", { role: "body", tone: "muted", text: "Save places as you find them, then put them in order on the map." }), ctx.render("button", { label: "Get started", width: "fill" })], { gap: "md" }) });
  /** Where focus goes in a Modal: its first field, or else the first button. */
  const FIRST = ":is(.ds-modal-body .ds-field-control, .ds-modal-body .ds-codeInput-native), .ds-modal-panel:not(:has(.ds-modal-body :is(.ds-field-control, .ds-codeInput-native))) .ds-topBar button";

  /* ---------- Popover ---------- */
  define({
    id: "popover",
    sample: { label: "About the streak" },
    compare: [{ state: "open" }, { state: "open", edge: "above" }],
    settings: [{ key: "material", props: { state: "open" } }, { key: "material", note: "with an arrow", props: { state: "open" }, with: { arrow: "true" } }, { key: "arrow", props: { state: "open" } }, { key: "arrow", note: "above, end", props: { state: "open", edge: "above", align: "end" }, values: ["true"] }],
    // `anchor` is the HTML of the button that opens it, `content` HTML too, and `label` names the panel for assistive technology.
    render(p, ctx) {
      const s = ctx.settings("popover"), open = p.state === "open";
      const content = p.content ?? ctx.stack([ctx.render("text", { role: "bodyStrong", text: "Weekly streak" }), ctx.render("text", { role: "caption", tone: "muted", text: "Walk on five days of a week to keep it going." }), ctx.render("link", { placement: "standalone", label: "How it is counted" })], { gap: "xs" });
      const panel = (extra) => `<div ${ctx.look({ class: "ds-popover-panel", ground: true, fill: "raised", stroke: s.stroke, radius: s.radius, elevation: s.elevation, glass: ctx.glass("popover") })} role="dialog" aria-label="${esc(p.label)}" tabindex="-1" data-side="${p.edge}"${extra}>${s.arrow === "true" ? '<i class="ds-popover-arrow"></i>' : ""}<div class="ds-popover-body">${content}</div></div>`;
      if (p.framed === false) return `<div ${ctx.attrs("popover", p, { class: "ds-anchored" })}>${panel("")}</div>`;
      const anchor = p.anchor ?? ctx.render("iconButton", { emphasis: "secondary", glyph: "info", accessibilityLabel: p.label });
      const both = `<span ${ctx.attrs("popover", p)}>${open && p.edge === "above" ? panel("") + anchor : anchor + panel(open ? "" : ' popover="auto"')}</span>`;
      return open ? frame(ctx, "", { crop: "strip", page: `<div class="ds-popover-stage">${both}</div>` }) : both;
    },
    attach(el) {
      scrolls(el.querySelector(".ds-popover-body"), el.querySelector(".ds-popover-panel").getAttribute("aria-label"));
      const pop = el.querySelector(":scope > .ds-popover-panel[popover]"), button = el.querySelector(":scope > button");
      if (!pop || !button) return;
      button.popoverTargetElement = pop;
      attachPopover(button, pop, { how: { ...el.dataset, margin: SCREEN(pop) }, open: () => { measureBody(pop); enter(pop.querySelector('button, a, input, [tabindex="0"]') ?? pop); } });
    },
    settle: (el, anchor, within) => { place(anchor, el.querySelector(".ds-popover-panel"), { ...el.dataset, within, margin: SCREEN(el) }); measureBody(el); },
  });
  const SCREEN = (el) => parseFloat(getComputedStyle(el).getPropertyValue("--ds-space-screen"));

  /* ---------- Context Menu ---------- */
  const WALK = [[{ label: "Share", glyph: "share" }], [{ label: "Remove", glyph: "trash", danger: true }]];
  const held = (ctx) => ctx.render("listItem", { title: "Harbour walk", subtitle: "Two hours, mostly flat", lines: "two", leading: "icon", leadingContent: "pin" });
  define({
    id: "contextMenu",
    wide: (p) => p.state === "closed",
    compare: [{ state: "open" }],
    settings: [{ key: "lift", props: { state: "open" } }, { key: "held", alike: "the web draws the thing at rest while its menu is open" }],
    extra: [{ title: "at", items: [{ label: "pointer, with a secondary click", props: { at: "pointer" } }] }, { title: "setting: material", items: ["solid", "glass"].map((material) => ({ label: material, props: { state: "open" }, settings: { material } })) }],
    // `target` is the HTML of the thing it belongs to. sections and items: as Menu's.
    render(p, ctx) {
      const s = ctx.settings("contextMenu"), props = { ...p, item: "danger", sections: p.sections ?? (p.items ? undefined : WALK) }, lifted = s.lift === "raised";
      const over = (target) => `${lifted ? '<div class="ds-scrim"></div>' : ""}<div ${ctx.look({ class: "ds-contextMenu-lift", ...(lifted ? { fill: "raised", radius: s.radius, elevation: s.elevation } : {}) })} inert aria-hidden="true">${target}</div>${menuPanel(ctx, "contextMenu", props)}`;
      if (p.framed === false) return `<div ${ctx.attrs("contextMenu", p, { class: "ds-anchored" })}>${over("")}</div>`;
      const target = p.target ?? held(ctx);
      if (p.state === "closed") return `<div ${ctx.attrs("contextMenu", p)}${p.at ? ` data-at="${esc(p.at)}"` : ""}><div class="ds-contextMenu-target"${p.opens === "secondary" ? " data-secondary" : ' aria-keyshortcuts="Shift+F10"'}>${target}</div>${menuPanel(ctx, "contextMenu", props, ' popover="auto"')}</div>`;
      return frame(ctx, `<div ${ctx.attrs("contextMenu", p, { class: "ds-anchored ds-contextMenu-sample" })}>${over(target)}</div>`, { crop: "top" });
    },
    attach(el) {
      const menu = el.querySelector(".ds-menu-panel"), target = el.querySelector(":scope > .ds-contextMenu-target");
      rove(menu, ".ds-menu-item", { vertical: true });
      meet(menu);
      if (!target) return;
      const button = target.querySelector("button"), close = attachPopover(button, menu, { menu: true, how: { edge: "below", align: "start", get at() { return at; }, get limit() { return limitOf(menu); } }, open: () => enter(menu.querySelector(".ds-menu-item")) });
      // With `at: pointer` a secondary click opens it where the pointer is. A long press and a key open it under the thing in any case.
      let at;
      if (el.dataset.at === "pointer") target.addEventListener("contextmenu", (e) => { at = e.pointerType === "mouse" || (e.button === 2 && !e.pointerType) ? { x: e.clientX, y: e.clientY } : undefined; }, { capture: true });
      // With `opens: secondary` only the pointer's other button does.
      if (target.hasAttribute("data-secondary")) target.addEventListener("contextmenu", (e) => { if (e.button !== 2 || e.pointerType === "touch") return; e.preventDefault(); menu.showPopover(); });
      else hold(target, (x) => x.closest("button"), () => menu.showPopover());
      menu.addEventListener("toggle", (e) => { if (!button.toggleAttribute("data-held", e.newState === "open")) fadeOut(button); });
      menu.addEventListener("toggle", (e) => { if (e.newState === "closed") at = undefined; });
      onPick(menu, () => { close(); button.focus(); });
    },
    /** Lays the pressed thing above the scrim, where it is on the page, and the menu next to it. */
    settle(el, anchor, within) {
      const lift = el.querySelector(".ds-contextMenu-lift"), box = within.getBoundingClientRect(), a = anchor.getBoundingClientRect(), k = box.height / within.offsetHeight || 1;
      if (el.dataset.setLift === "raised") {
        const copy = anchor.cloneNode(true);
        copy.removeAttribute("data-touched");
        lift.replaceChildren(copy);
        Object.assign(lift.style, { left: `${(a.left - box.left) / k}px`, top: `${(a.top - box.top) / k}px`, width: `${a.width / k}px`, height: `${a.height / k}px` });
      } else anchor.setAttribute("data-held", "");
      const menu = el.querySelector(".ds-menu-panel");
      place(anchor, menu, { edge: "below", align: "start", within, limit: limitOf(menu) });
    },
  });

  /* ---------- Image Viewer ---------- */
  const PICTURES = [["sample:1", "Hills under a low sun"], ["sample:3", "The shore at dusk"], ["sample:5", "Lit windows in town"]].map(([source, label]) => ({ source, label }));
  const MOST = 4, TWICE = 2.5;
  define({
    id: "imageViewer",
    sample: { pictures: PICTURES, current: 1, title: "Photos" },
    compare: [{ state: "open" }],
    settings: [{ key: "mode", props: { state: "open" } }, { key: "position", props: { state: "open" } }],
    // pictures: [{ source, label, caption }], `current` counts from 1. `actions` are more Icon Buttons for the bar: { glyph, label }.
    render(p, ctx) {
      const s = ctx.settings("imageViewer"), v = s.mode === "dark" ? ctx.inMode("dark") : ctx, many = p.pictures.length > 1, zoomed = p.state === "zoomed";
      const image = (x) => v.withSettings("image", { radius: "none", stroke: "none" }).render("image", { source: x.source, fit: "contain", ratio: "free", accessibilityLabel: x.label });
      const pages = p.pictures.map((x, i) => `<div class="ds-imageViewer-page" data-caption="${esc(x.caption ?? x.label)}"${zoomed && i === p.current - 1 ? ` style="--zoom:${TWICE}"` : ""}>${image(x)}</div>`).join("");
      const count = many && s.position === "count" ? `<span class="ds-imageViewer-count" dir="ltr">${esc(p.current)} / ${p.pictures.length}</span>` : "";
      const bar = v.withSettings("topBar", { fill: "transparent" }).render("topBar", { leading: "close", title: "", actions: [{ glyph: "zoomIn", label: "Zoom in" }, { glyph: "zoomOut", label: "Zoom out" }, ...(p.actions ?? [])] });
      const turn = (glyph, label, name) => v.render("iconButton", { emphasis: "secondary", glyph, accessibilityLabel: label }).replace("ds-iconButton", `ds-imageViewer-turn ds-imageViewer-${name} ds-iconButton`);
      const panel = v.scope(`<div class="ds-imageViewer-bar">${bar}</div><div class="ds-imageViewer-pages" tabindex="0" role="region" aria-label="${esc(p.title)}">${pages}</div>${many ? turn("chevronLeft", "Previous", "previous") + turn("chevronRight", "Next", "next") : ""}<div class="ds-imageViewer-foot"><span ${v.look({ class: "ds-imageViewer-caption", text: "caption" })} role="status"></span>${count ? `<span ${v.look({ text: "labelSmall" })}>${count}</span>` : ""}${many && s.position === "indicator" ? v.render("pageIndicator", { count: p.pictures.length, current: p.current }) : ""}</div>`, "ds-imageViewer-panel").replace("<div ", `<div data-covers data-at="${p.current - 1}" `);
      return modal("imageViewer", p, ctx, "Show photos", panel);
    },
    attach(el) {
      const panel = el.querySelector(".ds-imageViewer-panel"), pages = panel.querySelector(".ds-imageViewer-pages"), list = [...pages.children], show = window.DSLibrary.components.get("pageIndicator").show;
      const get = (name) => panel.querySelector(name), [bigger, smaller] = panel.querySelectorAll(".ds-topBar-side[data-end] button"), dialog = attachModal(el, { focus: ".ds-topBar button" });
      for (const b of panel.querySelectorAll(".ds-topBar-side:not([data-end]) button, .ds-imageViewer-turn")) b.dataset.own = "";
      bigger.dataset.own = smaller.dataset.own = "";
      let at = Number(panel.dataset.at), zoom = 1, x = 0, y = 0;
      const rtl = () => getComputedStyle(pages).direction === "rtl", page = () => list[at], scale = () => panel.getBoundingClientRect().width / panel.offsetWidth || 1;
      const look = () => {
        el.dataset.state = zoom > 1 ? "zoomed" : "open";
        page().style.setProperty("--zoom", zoom);
        page().style.setProperty("--x", `${x}px`);
        page().style.setProperty("--y", `${y}px`);
        // A pressed button that goes hands focus to the other one.
        const had = document.activeElement === (zoom > 1 ? bigger : smaller);
        bigger.hidden = zoom > 1;
        smaller.hidden = zoom === 1;
        if (had) (zoom > 1 ? smaller : bigger).focus();
        if (zoom > 1 && document.activeElement?.matches(".ds-imageViewer-turn")) pages.focus(); // The arrows go while a picture is zoomed.
      };
      /** Zooms on a point of the page, measured from its middle, and keeps the picture over it. */
      const zoomTo = (to, px = 0, py = 0) => {
        const next = Math.max(1, Math.min(MOST, to)), W = panel.offsetWidth, H = panel.offsetHeight, by = next / zoom, img = page().querySelector("img"), fit = Math.min(W / (img?.naturalWidth || W), H / (img?.naturalHeight || H));
        // How far each edge of the picture is past the screen's. A side that is not stays in the middle.
        const w = Math.max(0, (img?.naturalWidth || W) * fit * next - W) / 2, h = Math.max(0, (img?.naturalHeight || H) * fit * next - H) / 2;
        x = Math.max(-w, Math.min(w, px - (px - x) * by));
        y = Math.max(-h, Math.min(h, py - (py - y) * by));
        zoom = next;
        look();
      };
      const say = () => {
        get(".ds-imageViewer-caption").textContent = page().dataset.caption;
        const count = get(".ds-imageViewer-count"), dots = get(".ds-pageIndicator");
        if (count) count.textContent = `${at + 1} / ${list.length}`;
        if (dots) show(dots, at + 1);
        list.forEach((p, i) => { p.inert = i !== at; });
        for (const [name, end] of [["previous", 0], ["next", list.length - 1]]) { const b = get(`.ds-imageViewer-${name}`); if (!b) continue; if (at === end && b === document.activeElement) pages.focus(); b.style.visibility = at === end ? "hidden" : ""; }
      };
      const turn = (to, how) => { if (to < 0 || to >= list.length) return; pages.scrollTo({ left: (rtl() ? -1 : 1) * to * pages.clientWidth, behavior: how ?? (still() ? "instant" : "smooth") }); };
      const settle = () => turn(at, "instant");
      pages.addEventListener("scroll", () => {
        const now = Math.round(Math.abs(pages.scrollLeft) / (pages.clientWidth || 1));
        if (now === at || !list[now]) return;
        zoomTo(1);
        at = now;
        panel.dataset.at = at;
        say();
        look();
      }, { passive: true });
      new ResizeObserver(settle).observe(pages);
      if (el.dataset.state === "zoomed") zoom = TWICE;
      say();
      if (el.dataset.state !== "closed") look(); else { smaller.hidden = true; el.querySelector(":scope > .ds-button").addEventListener("click", () => { el.dataset.state = "open"; settle(); }); dialog.addEventListener("close", () => { zoomTo(1); el.dataset.state = "closed"; }); }

      // One finger drags a zoomed picture, or pulls a whole one down to close it. Two zoom. A tap shows or hides the bars, two quick ones zoom.
      const touches = new Map();
      let start, last, tap = 0, timer;
      const middle = ([a, b = a]) => { const r = panel.getBoundingClientRect(), k = scale(); return [((a.x + b.x) / 2 - r.left - r.width / 2) / k, ((a.y + b.y) / 2 - r.top - r.height / 2) / k, Math.hypot(a.x - b.x, a.y - b.y)]; };
      pages.addEventListener("pointerdown", (e) => { if (e.button) return; touches.set(e.pointerId, { x: e.clientX, y: e.clientY }); last = middle([...touches.values()]); start ??= { at: last, moved: false, pull: 0 }; });
      const move = (e) => {
        if (!touches.has(e.pointerId) || !start) return;
        touches.set(e.pointerId, { x: e.clientX, y: e.clientY });
        const now = middle([...touches.values()]), dx = now[0] - start.at[0], dy = now[1] - start.at[1];
        if (Math.hypot(dx, dy) > 10) start.moved = true;
        if (touches.size > 1) { start.moved = true; x += now[0] - last[0]; y += now[1] - last[1]; zoomTo(zoom * (now[2] / (last[2] || 1)), now[0], now[1]); }
        else if (zoom > 1) { x += now[0] - last[0]; y += now[1] - last[1]; zoomTo(zoom); }
        else if (e.pointerType === "mouse" && Math.abs(dx) > Math.abs(dy) && !start.pull) { pages.style.scrollSnapType = "none"; pages.scrollLeft -= now[0] - last[0]; }
        else if (dy > 10 && Math.abs(dy) > Math.abs(dx) || start.pull) { start.pull = Math.max(0, dy); page().style.setProperty("--y", `${start.pull}px`); }
        last = now;
      };
      const up = (e) => {
        if (!touches.delete(e.pointerId) || touches.size) { if (touches.size) last = middle([...touches.values()]); return; }
        const was = start;
        start = undefined;
        if (!was) return;
        if (pages.style.scrollSnapType) { pages.style.scrollSnapType = ""; const by = (rtl() ? -1 : 1) * (last[0] - was.at[0]); turn(at + (Math.abs(by) > pages.clientWidth / 5 ? -Math.sign(by) : 0)); }
        if (was.pull > panel.offsetHeight / 4) { pages.dispatchEvent(new CustomEvent("ds-close", { bubbles: true })); return; }
        if (was.pull) look();
        if (was.moved || e.type === "pointercancel") return;
        clearTimeout(timer);
        if (Date.now() - tap < 300) { tap = 0; zoomTo(zoom > 1 ? 1 : TWICE, last[0], last[1]); }
        else { tap = Date.now(); timer = setTimeout(() => bare(!panel.hasAttribute("data-bare")), 300); }
      };
      pages.addEventListener("pointermove", move);
      for (const type of ["pointerup", "pointercancel"]) document.addEventListener(type, function end(e) { if (!pages.isConnected) return document.removeEventListener(type, end); up(e); });
      pages.addEventListener("wheel", (e) => { if (!e.ctrlKey) return; e.preventDefault(); zoomTo(zoom * (e.deltaY < 0 ? 1.1 : 1 / 1.1), ...middle([{ x: e.clientX, y: e.clientY }])); }, { passive: false });

      bigger.addEventListener("click", () => zoomTo(TWICE));
      smaller.addEventListener("click", () => zoomTo(1));
      const byKey = (e) => (e.detail ? undefined : "instant"); // A key moves nothing with an animation.
      get(".ds-imageViewer-previous")?.addEventListener("click", (e) => turn(at - 1, byKey(e)));
      get(".ds-imageViewer-next")?.addEventListener("click", (e) => turn(at + 1, byKey(e)));
      get(".ds-topBar-side:not([data-end]) button").addEventListener("click", (e) => e.currentTarget.dispatchEvent(new CustomEvent("ds-close", { bubbles: true })));
      /** Without its bars the picture has focus, and nothing that is not drawn takes a key. Tab brings them back. */
      const bare = (on) => { if (on) pages.focus(); panel.toggleAttribute("data-bare", on); panel.querySelectorAll(".ds-imageViewer-bar, .ds-imageViewer-foot, .ds-imageViewer-turn").forEach((x) => { x.inert = on; }); };
      panel.addEventListener("keydown", (e) => { if (e.key === "Tab") bare(false); }, { capture: true });
      panel.addEventListener("keydown", (e) => {
        const by = { ArrowRight: 1, ArrowLeft: -1 }[e.key], flat = { ArrowRight: [-1, 0], ArrowLeft: [1, 0], ArrowUp: [0, 1], ArrowDown: [0, -1] }[e.key];
        if (zoom > 1 && flat) { x += flat[0] * panel.offsetWidth / 4; y += flat[1] * panel.offsetHeight / 4; zoomTo(zoom); }
        else if (by) turn(at + (rtl() ? -by : by), "instant");
        else if (e.key === "Home" || e.key === "End") turn(e.key === "Home" ? 0 : list.length - 1, "instant");
        else if (e.key === "+" || e.key === "=") zoomTo(zoom === 1 ? TWICE : zoom * 1.5);
        else if (e.key === "-" || e.key === "0") zoomTo(1);
        else return;
        e.preventDefault();
      });
      el.viewer = { read: () => ({ at, zoom, x, y }), write: (was) => { at = was.at; panel.dataset.at = at; settle(); say(); ({ zoom, x, y } = was); if (el.dataset.state !== "closed") look(); } };
    },
    keep: { read: (el) => el.viewer?.read(), write: (el, was) => { if (was) el.viewer?.write(was); } },
  });
})();
