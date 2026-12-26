// Overlays. Recipe: ../README.md
// `closed` (or `hidden`) draws the trigger, which opens the real overlay in the browser's top layer. Every other
// state draws the open overlay in a phone-sized frame, or bare inside its positioned parent with framed: false.
(() => {
  const { define, esc, parts } = window.DSLibrary;
  const { uid, frame, rove, trap, meet } = parts;

  const trigger = (ctx, label) => ctx.render("button", { emphasis: "secondary", label });
  /** A modal: the same scrim and panel in a frame, bare, or in a native <dialog> behind a trigger. */
  function modal(id, p, ctx, label, panel) {
    const inside = `<div class="ds-scrim"></div>${panel}`;
    if (p.state === "closed") return `<div ${ctx.attrs(id, p)}>${trigger(ctx, label)}<dialog class="ds-overlay" aria-label="${esc(p.title)}">${inside}</dialog></div>`;
    const open = `<div ${ctx.attrs(id, p, { class: "ds-overlay-still" })}>${inside}</div>`;
    return p.framed === false ? open : frame(ctx, open);
  }
  /** The actions in one row when there is a leading one: it at the start, the others at the end, or on a line below. */
  const split = (ctx, leading, actions) => {
    const button = (a, emphasis) => ctx.render("button", { size: "compact", label: a.label, emphasis: a.emphasis ?? emphasis });
    return ctx.render("splitRow", { start: [button(leading, "secondary")], end: actions.map((a) => button(a, "primary")) });
  };
  /** Buttons inside `.ds-overlay-actions` close; Escape and the return of focus come with <dialog>. */
  function attachModal(el, { light, focus }) {
    const dialog = el.querySelector(":scope > dialog");
    if (!dialog) return;
    el.querySelector(":scope > .ds-button").addEventListener("click", () => { dialog.showModal(); if (focus) dialog.querySelector(focus)?.focus(); });
    dialog.addEventListener("click", (e) => { if (e.target.closest(".ds-overlay-actions button") || (light && e.target.matches(".ds-scrim"))) dialog.close(); });
    dialog.addEventListener("keydown", (e) => trap(dialog, e));
    return dialog;
  }
  /** Put a popover next to its anchor, on the other side when there is no room, inside the window. */
  function place(anchor, pop, { edge, align }) {
    const a = anchor.getBoundingClientRect(), w = pop.offsetWidth, h = pop.offsetHeight, gap = parseFloat(getComputedStyle(pop).marginTop), rtl = getComputedStyle(anchor).direction === "rtl";
    const above = a.top - h - gap * 2, below = a.bottom, fits = { above: above >= 0, below: below + h + gap * 2 <= innerHeight };
    const side = !fits[edge] && fits[edge === "above" ? "below" : "above"] ? (edge === "above" ? "below" : "above") : edge;
    const x = align === "center" ? a.left + (a.width - w) / 2 : rtl ? a.right - w : a.left;
    pop.style.top = `${side === "above" ? above : below}px`;
    pop.style.left = `${Math.max(gap, Math.min(x, innerWidth - w - gap))}px`;
  }

  /* ---------- Bottom Sheet ---------- */
  const RESET = { leadingAction: { label: "Reset", emphasis: "danger" }, actions: [{ label: "Cancel", emphasis: "secondary" }, { label: "Apply" }] };
  define({
    id: "bottomSheet",
    sample: { title: "Sort places", actions: [{ label: "Done" }] },
    compare: [{ state: "open" }],
    extra: [{ title: "leadingAction", items: [{ label: "", props: { state: "open", ...RESET } }] }],
    // `content` is HTML. actions: [{ label, emphasis }]. `leadingAction` is one more of them, for the start of their row.
    render(p, ctx) {
      const s = ctx.settings("bottomSheet");
      const content = p.content ?? ctx.stack([["Nearest first", "By walking time"], ["Newest first", "By the day you saved it"], ["By name", "A to Z"]].flatMap(([a, b], i) => [i ? ctx.render("divider") : "", ctx.stack([ctx.render("text", { role: "body", text: a }), ctx.render("text", { role: "caption", tone: "muted", text: b })], { gap: "xxs" })]).filter(Boolean), { gap: "md" });
      const actions = p.leadingAction ? split(ctx, p.leadingAction, p.actions ?? []) : (p.actions ?? []).map((a) => ctx.render("button", { width: "fill", label: a.label, emphasis: a.emphasis ?? "primary" })).join("");
      const panel = `<div ${ctx.look({ class: "ds-bottomSheet-panel", fill: "raised", stroke: s.stroke, radius: s.radius, elevation: s.elevation })}><div class="ds-bottomSheet-head">${s.grabber === "bar" ? '<i class="ds-bottomSheet-grabber"></i>' : ""}<span ${ctx.look({ text: s.titleText })} role="heading" aria-level="2">${esc(p.title)}</span></div><div class="ds-bottomSheet-body">${content}</div>${actions ? `<div class="ds-overlay-actions ds-bottomSheet-actions">${actions}</div>` : ""}</div>`;
      return modal("bottomSheet", p, ctx, "Open sheet", panel);
    },
    // The head drags the sheet; past a quarter of its height it closes.
    attach(el) {
      const dialog = attachModal(el, { light: true });
      if (!dialog) return;
      const panel = dialog.querySelector(".ds-bottomSheet-panel"), head = dialog.querySelector(".ds-bottomSheet-head");
      let from = null, moved = 0;
      const drag = (y) => { moved = Math.max(0, y); panel.style.translate = `0 ${moved}px`; };
      const end = (close) => { if (from === null) return; from = null; el.dataset.state = "closed"; panel.style.translate = ""; if (close && moved > panel.offsetHeight / 4) dialog.close(); };
      head.addEventListener("pointerdown", (e) => { from = e.clientY; moved = 0; head.setPointerCapture(e.pointerId); el.dataset.state = "dragging"; });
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
    settings: [{ key: "actions", props: { state: "open", ...DISCARD } }],
    extra: [{ title: "leadingAction", items: [{ label: "", props: { state: "open", ...DISCARD } }, { label: "too long for one line", props: { state: "open", ...DISCARD, leadingAction: { label: "Throw the changes away", emphasis: "danger" } } }] }],
    // actions: [{ label, emphasis }], the main one last. A stack shows it first, and `leadingAction` after all of them.
    render(p, ctx) {
      const s = ctx.settings("dialog"), c = { ...DIALOG[p.kind], ...p }, stacked = s.actions === "stack", leading = c.leadingAction, title = uid(), body = uid();
      const actions = leading && !stacked ? split(ctx, leading, c.actions) : (stacked ? [...c.actions].reverse().concat(leading ? { emphasis: "secondary", ...leading } : []) : c.actions).map((a) => ctx.render("button", { label: a.label, emphasis: a.emphasis ?? "primary", size: stacked ? "regular" : "compact", width: stacked || s.align === "center" ? "fill" : "hug" })).join("");
      const panel = `<div ${ctx.look({ class: "ds-dialog-panel", fill: "raised", stroke: s.stroke, radius: s.radius, elevation: s.elevation })} role="${p.kind === "confirm" ? "group" : "alert"}" aria-labelledby="${title}" aria-describedby="${body}"><span ${ctx.look({ text: s.titleText })} id="${title}" role="heading" aria-level="2">${esc(c.title)}</span><div class="ds-dialog-body" id="${body}">${esc(c.body)}</div><div class="ds-overlay-actions ds-dialog-actions">${actions}</div></div>`;
      return modal("dialog", { ...p, title: c.title }, ctx, c.open, panel);
    },
    // An alert has to be answered, so only a confirm closes from the scrim. A destructive one starts on Cancel.
    attach: (el) => { attachModal(el, { light: el.dataset.kind === "confirm", focus: el.dataset.kind === "destructive" ? '.ds-button[data-emphasis="secondary"]' : undefined }); },
  });

  /* ---------- Menu ---------- */
  const SECTIONS = {
    plain: [[{ label: "Rename" }, { label: "Duplicate" }, { label: "Move to folder" }], [{ label: "Print" }]],
    icon: [[{ label: "Rename", glyph: "edit" }, { label: "Duplicate", glyph: "copy" }, { label: "Move to folder", glyph: "folder" }], [{ label: "Share", glyph: "share" }]],
    checked: [[{ label: "Nearest first", checked: true }, { label: "Newest first", checked: false }, { label: "By name", checked: false }]],
    danger: [[{ label: "Rename", glyph: "edit" }, { label: "Share", glyph: "share" }], [{ label: "Delete", glyph: "trash", danger: true }]],
  };
  define({
    id: "menu",
    extra: [{ title: "open, by item", items: ["plain", "icon", "checked", "danger"].map((item) => ({ label: item, props: { item, state: "open" } })) }],
    compare: [{ item: "danger", state: "open" }, { item: "checked", state: "open" }],
    // sections: [[{ label, glyph, checked, danger, disabled }]], or `items` for one section without dividers.
    render(p, ctx) {
      const s = ctx.settings("menu"), sections = p.sections ?? (p.items ? [p.items] : SECTIONS[p.item]), shown = p.state === "closed" ? "closed" : "open";
      let n = -1;
      const row = (item) => {
        const state = ++n === 1 && ["pressed", "disabled"].includes(p.state) ? p.state : item.disabled ? "disabled" : "enabled", radio = item.checked !== undefined;
        return `<button type="button" role="${radio ? "menuitemradio" : "menuitem"}"${radio ? ` aria-checked="${item.checked}"` : ""} ${ctx.look({ class: "ds-menu-item", text: s.text, press: true })} data-state="${state}"${state === "disabled" ? ' aria-disabled="true"' : ""}${item.danger ? " data-danger" : ""}>${item.glyph ? ctx.icon(item.glyph) : ""}<span>${esc(item.label)}</span>${radio ? `<span class="ds-menu-check">${ctx.icon("check")}</span>` : ""}</button>`;
      };
      const body = sections.map((items) => `<div role="group">${items.map(row).join("")}</div>`).join(`<div class="ds-menu-divider">${ctx.render("divider")}</div>`);
      const panel = (extra) => `<div ${ctx.look({ class: "ds-menu-panel", fill: "raised", stroke: s.stroke, radius: s.radius, elevation: s.elevation })} role="menu" aria-label="${esc(p.accessibilityLabel ?? "Actions")}"${extra}><div class="ds-menu-items">${body}</div></div>`;
      const outer = ctx.attrs("menu", { ...p, state: shown }, shown === "open" ? { class: "ds-menu-still" } : {});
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
        if (open) { place(button, menu, { edge: "below", align: "start" }); (menu.querySelector('[aria-checked="true"]') ?? menu.querySelector('.ds-menu-item:not([aria-disabled="true"])'))?.focus(); addEventListener("scroll", close, { once: true }); } else removeEventListener("scroll", close);
      });
      button.addEventListener("keydown", (e) => { if (e.key === "ArrowDown") { e.preventDefault(); menu.showPopover(); } });
      menu.addEventListener("keydown", (e) => trap(menu, e));
      menu.addEventListener("click", (e) => { const item = e.target.closest(".ds-menu-item"); if (item) { pick(item); close(); button.focus(); } });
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
})();
