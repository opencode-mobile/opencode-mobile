// Feedback and status. Recipe: ../README.md
(() => {
  const { define, components, esc } = window.DSLibrary;

  /* ---------- Parts shared by the feedback, navigation and overlay groups ---------- */
  let ids = 0;
  const uid = () => `ds-part-${++ids}`;
  /** `ctx.render` when that component is built, otherwise a private stand-in. */
  const optional = (ctx, id, props, standIn) => (components.has(id) ? ctx.render(id, props) : standIn());
  /** A phone-sized specimen: a neutral page with `over` drawn on top. `crop` is full, top, bottom or strip. */
  const frame = (ctx, over, { crop = "full", page } = {}) => {
    const line = (title, body) => ctx.stack([ctx.render("text", { role: "bodyStrong", text: title }), ctx.render("text", { role: "caption", tone: "muted", text: body })], { gap: "xxs" });
    const rows = [["Harbour walk", "Two hours, mostly flat"], ["Lighthouse", "Open until six"], ["Market hall", "Closed on Mondays"], ["Old mill", "Bring good shoes"], ["Rose garden", "Best in June"], ["Ferry pier", "Every forty minutes"]];
    const content = page ?? ctx.render("topBar", { title: "Places", actions: [{ glyph: "more", label: "More" }] }) + `<div class="ds-frame-rows">${rows.map(([a, b]) => line(a, b)).join("")}</div>`;
    return `<div class="ds-frame" data-crop="${crop}"><div class="ds-frame-screen"><div class="ds-frame-page" inert aria-hidden="true">${content}</div>${over}</div></div>`;
  };
  /** One tab stop for a group; arrow keys, Home and End move inside it. */
  const rove = (group, selector, { vertical = false, start, onMove } = {}) => {
    const items = () => [...group.querySelectorAll(selector)].filter((el) => !el.disabled && el.getAttribute("aria-disabled") !== "true");
    const stop = (el) => group.querySelectorAll(selector).forEach((x) => { x.tabIndex = x === el ? 0 : -1; });
    stop(items().find((el) => start?.(el)) ?? items()[0]);
    group.addEventListener("focusin", (e) => { const el = e.target.closest(selector); if (el) stop(el); });
    group.addEventListener("keydown", (e) => {
      const list = items(), at = list.indexOf(e.target.closest(selector)), flip = getComputedStyle(group).direction === "rtl" ? -1 : 1;
      const step = vertical ? { ArrowDown: 1, ArrowUp: -1 }[e.key] : { ArrowRight: flip, ArrowLeft: -flip }[e.key];
      const next = e.key === "Home" ? list[0] : e.key === "End" ? list.at(-1) : step && at >= 0 ? list[(at + step + list.length) % list.length] : null;
      if (!next) return;
      e.preventDefault();
      next.focus();
      onMove?.(next);
    });
  };
  /** Keeps Tab inside an open modal: it goes round the controls of `host`, which in a menu are its items. */
  const trap = (host, e) => {
    if (e.key !== "Tab") return;
    const items = [...host.querySelectorAll('button, a[href], input, textarea, select, [tabindex="0"]')].filter((x) => !x.disabled && x.getAttribute("aria-disabled") !== "true" && (x.tabIndex >= 0 || x.closest('[role="menu"]')) && x.getClientRects().length);
    const at = items.indexOf(document.activeElement), next = items[(at + (e.shiftKey ? (at < 0 ? 0 : -1) : 1) + items.length) % items.length];
    e.preventDefault();
    next?.focus();
  };
  /** Lets the touch targets of the buttons in `group` meet half way where they would overlap, whatever row each has wrapped to. */
  const meet = (group) => {
    const measure = () => {
      const scale = group.getBoundingClientRect().width / group.offsetWidth || 1, rtl = getComputedStyle(group).direction === "rtl";
      const items = [...group.querySelectorAll('.ds-press:not([aria-disabled="true"], :disabled)')].map((el) => ({ el, at: el.getBoundingClientRect(), near: {} })).filter(({ at }) => at.width);
      const limit = (x, side, gap) => { x.near[side] = Math.min(x.near[side] ?? Infinity, Math.max(0, gap / scale / 2)); };
      for (const x of items) for (const y of items) {
        if (x === y) continue;
        if (x.at.top < y.at.bottom && y.at.top < x.at.bottom) { if (x.at.left < y.at.left) { limit(x, rtl ? "start" : "end", y.at.left - x.at.right); limit(y, rtl ? "end" : "start", y.at.left - x.at.right); } } else if (x.at.left < y.at.right && y.at.left < x.at.right && x.at.top < y.at.top) { limit(x, "bottom", y.at.top - x.at.bottom); limit(y, "top", y.at.top - x.at.bottom); }
      }
      for (const { el, near } of items) for (const side of ["top", "bottom", "start", "end"]) if (near[side] === undefined) el.style.removeProperty(`--reach-${side}`); else el.style.setProperty(`--reach-${side}`, `${near[side]}px`);
    };
    new ResizeObserver(measure).observe(group);
  };
  window.DSLibrary.parts = { uid, optional, frame, rove, trap, meet };

  /* ---------- Progress ---------- */
  define({
    id: "spinner",
    sample: { accessibilityLabel: "Loading" },
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", tone: "accent" }],
    render(p, ctx) {
      const parts = { ring: 1, dots: 3, bars: 3 }[ctx.settings("spinner").kind];
      return `<span ${ctx.attrs("spinner", p)} role="progressbar" aria-label="${esc(p.accessibilityLabel)}">${ctx.draw("spinner", p, () => `<span class="ds-spinner-default">${"<i></i>".repeat(parts)}</span>`)}</span>`;
    },
  });

  /** `value` is a fraction from 0 to 1. A complete task is always full. */
  const percent = (p) => (p.state === "complete" ? 100 : Math.round(Math.min(1, Math.max(0, Number(p.value) || 0)) * 100));

  define({
    id: "progressBar",
    sample: { value: 0.64, accessibilityLabel: "Upload" },
    wide: true,
    extra: [{ title: "value", items: [0, 0.08, 0.5, 1].map((value) => ({ label: `${value * 100}%`, props: { value } })) }],
    compare: [{ value: 0.64 }, { tone: "success", value: 0.4 }, { kind: "indeterminate" }, { tone: "danger", value: 0.85 }],
    render(p, ctx) {
      const s = ctx.settings("progressBar"), moving = p.kind === "indeterminate" && p.state !== "complete", n = percent(p);
      return `<div ${ctx.attrs("progressBar", p, { fill: "sunken", stroke: s.stroke, radius: s.radius })} role="progressbar" aria-label="${esc(p.accessibilityLabel)}"${moving ? "" : ` aria-valuemin="0" aria-valuemax="100" aria-valuenow="${n}"`}><i${moving ? "" : ` style="inline-size:${n}%"${n === 0 || n === 100 ? " data-end" : ""}`}></i></div>`;
    },
  });

  define({
    id: "progressRing",
    sample: { value: 0.64, label: "Synced" },
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", state: "complete" }],
    // The small ring has no room for text, so its label is for assistive technology only. A label that only repeats the value is not drawn twice.
    render(p, ctx) {
      const n = percent(p), done = p.state === "complete", small = p.size === "small";
      const inside = done ? ctx.icon("check", small ? "small" : p.size) : small ? "" : `<span ${ctx.look({ text: p.size === "large" ? "heading" : "labelSmall" })}>${n}%</span>`;
      return `<span ${ctx.attrs("progressRing", p)} role="progressbar" aria-label="${esc(p.label)}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${n}"><span class="ds-progressRing-dial"><svg aria-hidden="true"><circle/>${n ? `<circle pathLength="100" stroke-dasharray="${n} 100"/>` : ""}</svg>${inside}</span>${small || p.label === `${n}%` ? "" : `<span ${ctx.look({ class: "ds-progressRing-label", text: "caption" })}>${esc(p.label)}</span>`}</span>`;
    },
  });

  /* ---------- Messages ---------- */
  /** The action of a message. `soft` would clash with the message's own colour. */
  const actionButton = (ctx, label) => (ctx.settings("button").secondaryFill === "soft" ? ctx.withSettings("button", { secondaryFill: "tonal" }) : ctx).render("button", { emphasis: "secondary", size: "compact", label });
  const TONE_GLYPH = { info: "info", success: "success", warning: "warning", danger: "error", neutral: "bell" };
  const dismiss = (ctx, emphasis = "tertiary") => `<span class="ds-dismiss">${ctx.render("iconButton", { emphasis, size: "compact", glyph: "close", accessibilityLabel: "Dismiss" })}</span>`;
  /** The dismiss button takes the message away. */
  /** A dismissed message stays away when its page is drawn again. */
  const keepDismissed = { read: (el) => el.hidden, write: (el, hidden) => { el.hidden = hidden; } };
  const dismissable = (el) => el.querySelector(".ds-dismiss button")?.addEventListener("click", () => { el.hidden = true; });
  const urgency = (tone) => `role="${tone === "danger" ? "alert" : "status"}"`;

  define({
    id: "inlineNotice",
    sample: { title: "Backup finished", body: "Twelve photos were added to the album.", actionLabel: "Show album" },
    wide: true,
    keep: keepDismissed,
    extra: [{ title: "emphasis: solid", items: [{ label: "with a button", props: { emphasis: "solid", tone: "danger", title: "Upload failed", body: "Check the connection and try again.", action: "button", actionLabel: "Try again", dismissible: true } }, { label: "with a link", props: { emphasis: "solid", tone: "neutral", action: "link" } }] }, { title: "dismissible", items: [{ label: "with a link", props: { action: "link", dismissible: true } }, { label: "with a button", props: { tone: "warning", title: "Storage is almost full", body: "Remove old files to keep saving.", action: "button", actionLabel: "Clean up", dismissible: true } }] }, { title: "media", items: [{ label: "", props: { tone: "neutral", media: "sample:5", title: "", body: "See which friends are already here.", action: "link", actionLabel: "Look them up", dismissible: true } }] }],
    compare: [{ tone: "info", action: "link" }, { tone: "warning", title: "Storage is almost full", body: "Remove old files to keep saving.", action: "dismiss" }, { tone: "danger", title: "Upload failed", body: "Check the connection and try again." }, { tone: "neutral", title: "Quiet hours are on", body: "Alerts start again at eight." }],
    attach: dismissable,
    // `media` is a picture in place of the icon. `dismissible` adds the close button to any `action`.
    render(p, ctx) {
      const s = ctx.settings("inlineNotice"), mark = p.media ? `<span class="ds-inlineNotice-media" aria-hidden="true">${ctx.render("image", { source: p.media, ratio: "wide", accessibilityLabel: "" })}</span>` : s.accent === "icon" ? `<span ${ctx.look({ class: "ds-tone", text: "bodyStrong" })}>${ctx.icon(p.glyph ?? TONE_GLYPH[p.tone])}</span>` : "";
      const link = () => optional(ctx, "link", { label: p.actionLabel, placement: "standalone" }, () => `<button type="button" ${ctx.look({ class: "ds-notice-link", text: "label", press: true })}>${esc(p.actionLabel)}</button>`);
      const text = `<div class="ds-inlineNotice-text">${p.title ? `<span ${ctx.look({ class: "ds-inlineNotice-title", text: "bodyStrong" })}>${esc(p.title)}</span>` : ""}${p.body ? `<span ${ctx.look({ class: "ds-inlineNotice-body", text: "caption" })}>${esc(p.body)}</span>` : ""}${p.action === "link" ? `<span class="ds-inlineNotice-link">${link()}</span>` : p.action === "button" ? `<span class="ds-inlineNotice-button">${actionButton(ctx, p.actionLabel)}</span>` : ""}</div>`;
      return `<div ${ctx.attrs("inlineNotice", p, { ...(p.emphasis === "solid" ? { fill: p.tone === "neutral" ? "inverse" : "solid", tone: p.tone } : { fill: s.fill, tone: s.fill === "surface" ? "neutral" : p.tone, stroke: s.stroke }), radius: s.radius })} ${urgency(p.tone)}>${mark}${text}${p.action === "dismiss" || p.dismissible ? dismiss(ctx, ctx.settings("iconButton").secondaryFill === "tonal" ? "secondary" : "tertiary") : ""}</div>`;
    },
  });

  define({
    id: "banner",
    sample: { message: "A new version is ready to install.", actionLabel: "Update" },
    wide: true,
    keep: keepDismissed,
    compare: [{ tone: "info", action: "button" }, { tone: "danger", message: "You are offline. Changes are saved on this device.", action: "dismiss" }, { tone: "success", message: "Back online." }],
    attach: dismissable,
    render(p, ctx) {
      const s = ctx.settings("banner");
      const action = { none: "", dismiss: dismiss(ctx), button: actionButton(ctx, p.actionLabel) }[p.action];
      return `<div ${ctx.attrs("banner", p, { fill: s.fill, tone: s.fill === "surface" ? "neutral" : p.tone, stroke: s.stroke })} ${urgency(p.tone)}><span class="ds-tone">${ctx.icon(p.glyph ?? TONE_GLYPH[p.tone])}</span><span ${ctx.look({ class: "ds-banner-message", text: "caption" })}>${esc(p.message)}</span>${action}</div>`;
    },
  });

  const READING_TIME = 5000;
  define({
    id: "snackbar",
    // Shown is what a screen draws; entering and leaving are the two ends of its movement.
    sample: { state: "shown", message: "Moved to the archive", actionLabel: "Undo" },
    extra: [
      { title: "over a screen", items: [{ label: "shown", props: { framed: true, action: "button" } }] },
      { title: "open it", items: [{ label: "neutral", props: { trigger: true, action: "button" } }, { label: "success", props: { trigger: true, tone: "success", message: "Link copied" } }, { label: "danger", props: { trigger: true, tone: "danger", message: "Could not save", actionLabel: "Retry", action: "button" } }] },
    ],
    compare: [{ action: "button" }, { tone: "success", message: "Link copied" }, { tone: "danger", message: "Could not save", action: "button", actionLabel: "Retry" }],
    render(p, ctx) {
      const s = ctx.settings("snackbar");
      const chip = p.tone === "neutral" ? "" : `<span ${ctx.look({ class: "ds-snackbar-chip", fill: "solid", tone: p.tone, radius: "full" })}>${ctx.icon(p.tone === "success" ? "check" : "close", "small")}</span>`;
      const action = p.action === "button" ? `<span class="ds-snackbar-action">${ctx.render("button", { emphasis: "tertiary", size: "compact", label: p.actionLabel })}</span>` : "";
      const bar = `<div ${ctx.attrs("snackbar", p, { fill: s.fill, stroke: s.stroke, radius: s.radius, elevation: s.elevation })} ${urgency(p.tone)}>${chip}<span ${ctx.look({ class: "ds-snackbar-message", text: "body" })}>${esc(p.message)}</span>${action}</div>`;
      if (p.trigger) return `<div class="ds-snackbar-live">${ctx.render("button", { emphasis: "secondary", label: "Show message" })}<div class="ds-snackbar-float" popover="manual">${bar}</div></div>`;
      return p.framed || p.state !== "shown" ? frame(ctx, `<div class="ds-snackbar-dock">${bar}</div>`, { crop: "bottom" }) : bar;
    },
    // A live one goes away by itself, but not while the pointer or focus is on it.
    attach(el) {
      const live = el.closest(".ds-snackbar-live");
      if (!live) return;
      const float = live.querySelector(".ds-snackbar-float");
      let timer;
      const hide = () => { clearTimeout(timer); if (float.isConnected && float.matches(":popover-open")) float.hidePopover(); };
      const wait = () => { clearTimeout(timer); timer = setTimeout(hide, READING_TIME); };
      live.querySelector("button").addEventListener("click", () => { document.querySelectorAll(".ds-snackbar-float:popover-open").forEach((x) => x.hidePopover()); float.showPopover(); wait(); });
      el.querySelector(".ds-snackbar-action button")?.addEventListener("click", hide);
      for (const type of ["pointerenter", "focusin"]) el.addEventListener(type, () => clearTimeout(timer));
      for (const type of ["pointerleave", "focusout"]) el.addEventListener(type, wait);
    },
  });

  const EMPTY = {
    empty: { glyph: "inbox", title: "Nothing here yet", body: "Trips you save show up in this list.", actionLabel: "Add a trip", emphasis: "primary" },
    error: { glyph: "warning", title: "Could not load trips", body: "The list did not arrive. Check the connection and try again.", actionLabel: "Try again", emphasis: "secondary" },
    noResults: { glyph: "search", title: "No matches", body: "Try a shorter word or remove a filter.", actionLabel: "Clear search", emphasis: "tertiary" },
  };
  define({
    id: "emptyState",
    wide: true,
    compare: [{}, { kind: "error" }],
    // Every kind has its own default content. Pass actionLabel: "" for no action.
    render(p, ctx) {
      const s = ctx.settings("emptyState"), c = { ...EMPTY[p.kind], ...p }, tone = p.kind === "error" ? "danger" : "neutral";
      const glyph = s.iconContainer === "none" ? ctx.icon(c.glyph, "large") : `<span ${ctx.look({ class: "ds-emptyState-box", fill: s.iconContainer, tone, radius: ctx.settings("surface").radius })}>${ctx.icon(c.glyph, "large")}</span>`;
      return `<div ${ctx.attrs("emptyState", p)}><span class="ds-emptyState-glyph">${glyph}</span><span ${ctx.look({ text: s.titleText })}>${esc(c.title)}</span><span ${ctx.look({ class: "ds-emptyState-body", text: "body" })}>${esc(c.body)}</span>${c.actionLabel ? `<span class="ds-emptyState-action">${ctx.render("button", { label: c.actionLabel, emphasis: c.emphasis })}</span>` : ""}</div>`;
    },
  });

  const STATUS_LABEL = { neutral: "Paused", success: "Connected", warning: "Slow connection", danger: "Offline", working: "Connecting" };
  define({
    id: "statusLabel",
    compare: [{ tone: "success" }, { tone: "working" }, { tone: "danger" }, { tone: "neutral" }],
    render(p, ctx) {
      const s = ctx.settings("statusLabel"), pill = s.marker === "pill";
      const look = { text: s.text, ...(pill ? { fill: "tonal", tone: p.tone === "working" ? "accent" : p.tone, radius: "full" } : {}) };
      const dot = s.marker === "dot" || (pill && p.tone === "working") ? "<i></i>" : "";
      return `<span ${ctx.attrs("statusLabel", p, look)}>${dot}<span>${esc(p.label ?? STATUS_LABEL[p.tone])}</span></span>`;
    },
  });
})();
