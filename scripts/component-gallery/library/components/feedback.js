// Feedback and status. Recipe: ../README.md
(() => {
  const { define, components, esc, cutTo, focus: { leave } } = window.DSLibrary;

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
  /** Keeps Tab inside an open modal: it goes round the controls of `host`, which in a menu are its items, and then those of `more`, such as a bar that stays in use. */
  const trap = (host, e, more) => {
    if (e.key !== "Tab") return;
    const items = [host, more].flatMap((part) => [...(part?.querySelectorAll(window.DSLibrary.focus.FOCUSABLE) ?? [])]).filter((x) => !x.disabled && (x.getAttribute("aria-disabled") !== "true" || x.ariaBusy === "true") && (x.tabIndex >= 0 || x.closest('[role="menu"]')) && !x.closest("[inert]") && x.checkVisibility({ visibilityProperty: true }));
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
  /**
   * README, "What is chosen stays in view": a chosen item of `row`, which scrolls sideways, is still in view after the row or its items change
   * their width. One that a person has scrolled away from stays away. `chosen()` are the chosen items.
   */
  const holdChosen = (row, chosen) => {
    let held;
    const pad = (side) => parseFloat(getComputedStyle(row)[`padding${side}`]) || 0;
    const past = (x) => { const box = row.getBoundingClientRect(), at = x.getBoundingClientRect(); return [at.left - box.left - pad("Left"), at.right - box.right + pad("Right")]; };
    const inView = (x) => { const [start, end] = past(x); return start > -1 && end < 1; };
    const note = () => { held = chosen().find(inView); };
    const back = () => {
      if (held?.isConnected && !inView(held)) { const [left, right] = past(held); row.scrollLeft += left < 0 || right - left > row.clientWidth ? left : right; }
      note();
    };
    row.addEventListener("scroll", note, { passive: true });
    for (const type of ["change", "click"]) row.addEventListener(type, () => requestAnimationFrame(note));
    const watch = new ResizeObserver(back);
    for (const x of [row, ...row.querySelectorAll(".ds-press")]) watch.observe(x);
  };
  /** Calls `fire(target)` when something in `el` that `match(element)` accepts is held for `wait` ms, or gets a secondary click, the menu key or Shift+F10. */
  const HOLD = 500, SLIP = 10;
  const hold = (el, match, fire, wait = HOLD) => {
    let timer, from, swallow = false;
    const stop = () => { clearTimeout(timer); from = undefined; };
    el.addEventListener("pointerdown", (e) => {
      stop();
      swallow = false;
      const target = e.button === 0 && !e.isSpent && match(e.target);
      if (!target) return;
      from = [e.clientX, e.clientY];
      timer = setTimeout(() => { stop(); swallow = true; fire(target); }, wait);
    });
    el.addEventListener("pointermove", (e) => { if (from && Math.hypot(e.clientX - from[0], e.clientY - from[1]) > SLIP) stop(); });
    for (const type of ["pointerup", "pointercancel"]) el.addEventListener(type, stop);
    el.addEventListener("contextmenu", (e) => { const target = match(e.target); if (!target) return; e.preventDefault(); if (swallow || keyed) return; stop(); fire(target); });
    // Not every system turns these keys into a `contextmenu` event.
    let keyed = false;
    el.addEventListener("keydown", (e) => { const target = (e.key === "ContextMenu" || (e.key === "F10" && e.shiftKey)) && match(e.target); if (!target) return; e.preventDefault(); keyed = true; setTimeout(() => { keyed = false; }, 100); fire(target); });
    // The press that opened the menu is not a tap as well.
    el.addEventListener("click", (e) => { if (swallow && e.detail) { e.preventDefault(); e.stopPropagation(); } swallow = false; }, { capture: true });
  };
  const still = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
  /**
   * Says that the page under a Top Bar is scrolled, and folds a large title. That gives the title's height to the page: where everything
   * would fit then, the page would go back to its start and unfold the title again, so on such a page the title stays.
   */
  function foldTitle(bar, scroller) {
    const large = bar.querySelector(".ds-topBar-large"), scrolled = scroller.scrollTop > 0, folded = bar.dataset.state === "scrolled" && !("stays" in bar.dataset);
    const least = parseFloat(getComputedStyle(bar).getPropertyValue("--ds-space-sm")) || 0;
    const stays = !!large && scrolled && !folded && scroller.scrollHeight - scroller.clientHeight - large.offsetHeight <= least;
    if (stays) bar.dataset.stays = ""; else delete bar.dataset.stays;
    bar.dataset.state = scrolled ? "scrolled" : "resting";
  }
  window.DSLibrary.parts = { uid, optional, frame, rove, trap, meet, hold, holdChosen, still, foldTitle };

  /* ---------- Progress ---------- */
  define({
    id: "spinner",
    sample: { accessibilityLabel: "Loading" },
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", tone: "accent" }],
    // The web has no indicator of its own, so `system` is drawn as `ring`.
    settings: [{ key: "kind", values: ["ring", "dots", "bars"] }, { key: "track" }],
    render(p, ctx) {
      const parts = { ring: 1, system: 1, dots: 3, bars: 3 }[ctx.settings("spinner").kind];
      return `<span ${ctx.attrs("spinner", p)} role="progressbar" aria-label="${esc(p.accessibilityLabel)}">${ctx.draw("spinner", p, () => `<span class="ds-spinner-default">${"<i></i>".repeat(parts)}</span>`)}</span>`;
    },
  });

  /** `value` is a fraction from 0 to 1. A complete task is always full. */
  const percent = (p) => (p.state === "complete" ? 100 : Math.round(Math.min(1, Math.max(0, Number(p.value) || 0)) * 100));

  define({
    id: "progressBar",
    sample: { value: 0.64, accessibilityLabel: "Upload" },
    wide: true,
    settings: [{ key: "segment", props: { kind: "indeterminate" } }],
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
    extra: [{ title: "diameter: 20, decorative", items: [{ label: "", props: { diameter: 20, decorative: true, tone: "text", value: 0.3 } }, { label: "indeterminate", props: { diameter: 20, decorative: true, tone: "text", kind: "indeterminate" } }] }],
    // `diameter`, in units, takes the place of `size`, and has no room for text either. `decorative` is a ring beside words that say the same.
    // The small ring has no room for text, so its label is for assistive technology only. A label that only repeats the value is not drawn twice.
    render(p, ctx) {
      const done = p.state === "complete", moving = p.kind === "indeterminate" && !done, n = moving ? 28 : percent(p), small = p.size === "small" || !!p.diameter || !!p.decorative;
      const inside = done ? ctx.icon("check", small ? "small" : p.size) : small || moving ? "" : `<span ${ctx.look({ class: "ds-progressRing-value", text: p.size === "large" ? "heading" : "labelSmall" })}>${n}%</span>`;
      return `<span ${ctx.attrs("progressRing", p, p.diameter ? { vars: { "--dial": `${+p.diameter}px` } } : {})} ${p.decorative ? 'aria-hidden="true"' : `role="progressbar" aria-label="${esc(p.label)}"${moving ? "" : ` aria-valuemin="0" aria-valuemax="100" aria-valuenow="${n}"`}`}><span class="ds-progressRing-dial"><svg aria-hidden="true"><circle/>${n ? `<circle pathLength="100" stroke-dasharray="${n} 100"/>` : ""}</svg>${inside}</span>${small || p.label === `${n}%` ? "" : `<span ${ctx.look({ class: "ds-progressRing-label", text: "caption" })}>${esc(p.label)}</span>`}</span>`;
    },
  });

  /* ---------- Messages ---------- */
  /** The action of a message. `soft` would clash with the message's own colour. */
  const actionButton = (ctx, label) => (ctx.settings("button").secondaryFill === "soft" ? ctx.withSettings("button", { secondaryFill: "tonal" }) : ctx).render("button", { emphasis: "secondary", size: "compact", label });
  const TONE_GLYPH = { info: "info", success: "success", warning: "warning", danger: "error", neutral: "bell" };
  const dismiss = (ctx, emphasis = "tertiary") => `<span class="ds-dismiss">${ctx.render("iconButton", { emphasis, size: "compact", glyph: "close", accessibilityLabel: "Dismiss" })}</span>`;
  /** A dismissed message stays away when its page is drawn again. */
  const keepDismissed = { read: (el) => el.hidden, write: (el, hidden) => { el.hidden = hidden; } };
  /** The dismiss button takes the message away. In a Status Stack that says where focus goes. */
  const dismissable = (el) => el.querySelector(".ds-dismiss button")?.addEventListener("click", () => { if (!el.closest(".ds-statusStack")) leave(el); el.hidden = true; });
  const urgency = (tone) => `role="${tone === "danger" ? "alert" : "status"}"`;

  define({
    id: "inlineNotice",
    sample: { title: "Backup finished", body: "Twelve photos were added to the album.", actionLabel: "Show album" },
    wide: true,
    keep: keepDismissed,
    extra: [{ title: "emphasis: plain", items: [{ label: "with a button", props: { emphasis: "plain", tone: "danger", title: "", body: "Could not refresh. You are offline.", action: "button", actionLabel: "Retry" } }, { label: "neutral", props: { emphasis: "plain", tone: "neutral", title: "", body: "The chosen route is closed today." } }] }, { title: "emphasis: solid", items: [{ label: "with a button", props: { emphasis: "solid", tone: "danger", title: "Upload failed", body: "Check the connection and try again.", action: "button", actionLabel: "Try again", dismissible: true } }, { label: "with a link", props: { emphasis: "solid", tone: "neutral", action: "link" } }] }, { title: "dismissible", items: [{ label: "with a link", props: { action: "link", dismissible: true } }, { label: "with a button", props: { tone: "warning", title: "Storage is almost full", body: "Remove old files to keep saving.", action: "button", actionLabel: "Clean up", dismissible: true } }] }, { title: "media", items: [{ label: "", props: { tone: "neutral", media: "sample:5", title: "", body: "See which friends are already here.", action: "link", actionLabel: "Look them up", dismissible: true } }] }],
    compare: [{ tone: "info", action: "link" }, { tone: "warning", title: "Storage is almost full", body: "Remove old files to keep saving.", action: "dismiss" }, { tone: "danger", title: "Upload failed", body: "Check the connection and try again." }, { tone: "neutral", title: "Quiet hours are on", body: "Alerts start again at eight." }],
    attach: dismissable,
    settings: [{ key: "fill", props: { tone: "danger" } }, { key: "actionPlace", props: { action: "button" } }, { key: "bodyColor", props: { tone: "danger", title: "" } }, { key: "ground", props: { tone: "danger" }, with: { fill: "tint" } }, { key: "actionOverflow", props: { action: "button", body: "Bring waterproofs, thunderstorms are likely.", actionLabel: "Weather and tide tables for this week" }, with: { actionPlace: "end" } }],
    // `actionContent` is HTML in place of the button or link that `action` draws. `media` is a picture in place of the icon. `dismissible` adds the close button to any `action`.
    render(p, ctx) {
      const s = ctx.settings("inlineNotice"), mark = p.media ? `<span class="ds-inlineNotice-media" aria-hidden="true">${ctx.render("image", { source: p.media, ratio: "wide", accessibilityLabel: "" })}</span>` : s.accent === "icon" || (s.accent === "iconUnlessNeutral" && (p.glyph || p.tone !== "neutral")) ? `<span ${ctx.look({ class: "ds-tone", text: p.title || !p.body ? "bodyStrong" : "caption" })}>${ctx.icon(p.glyph ?? TONE_GLYPH[p.tone])}</span>` : "";
      const link = () => optional(ctx, "link", { label: p.actionLabel, placement: "standalone" }, () => `<button type="button" ${ctx.look({ class: "ds-notice-link", text: "label", press: true })}>${esc(p.actionLabel)}</button>`);
      const action = p.actionContent ? `<span class="ds-inlineNotice-button">${p.actionContent}</span>` : p.action === "link" ? `<span class="ds-inlineNotice-link">${link()}</span>` : p.action === "button" ? `<span class="ds-inlineNotice-button">${actionButton(ctx, p.actionLabel)}</span>` : "";
      const text = `<div class="ds-inlineNotice-text">${p.title ? `<span ${ctx.look({ class: "ds-inlineNotice-title", text: "bodyStrong" })}>${esc(p.title)}</span>` : ""}${p.body ? `<span ${ctx.look({ class: "ds-inlineNotice-body", text: "caption" })}>${esc(p.body)}</span>` : ""}${s.actionPlace === "below" ? action : ""}</div>${s.actionPlace === "end" ? action : ""}`;
      return `<div ${ctx.attrs("inlineNotice", p, { ...(p.emphasis === "solid" ? { fill: p.tone === "neutral" ? "inverse" : "solid", tone: p.tone } : p.emphasis === "plain" ? {} : { fill: s.fill, tone: s.fill === "surface" ? "neutral" : p.tone, stroke: s.stroke }), radius: s.radius })}${s.announce === "none" ? "" : ` ${urgency(p.tone)}`}>${mark}${text}${p.action === "dismiss" || p.dismissible ? dismiss(ctx, ctx.settings("iconButton").secondaryFill === "tonal" ? "secondary" : "tertiary") : ""}</div>`;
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
      return `<div ${ctx.attrs("banner", p, { fill: s.fill, tone: s.fill === "surface" ? "neutral" : p.tone, stroke: s.stroke })} ${urgency(p.tone)}><span class="ds-tone">${ctx.icon(p.glyph ?? TONE_GLYPH[p.tone])}</span><span class="ds-banner-words"><span ${ctx.look({ class: "ds-banner-message", text: "caption" })}>${esc(p.message)}</span>${p.action === "button" ? action : ""}</span>${p.action === "button" ? "" : action}</div>`;
    },
  });

  const READING_TIME = 5000;
  /** The messages that wait for the one that is up to go. */
  const waiting = [];
  define({
    id: "snackbar",
    // Shown is what a screen draws; entering and leaving are the two ends of its movement.
    sample: { state: "shown", message: "Moved to the archive", actionLabel: "Undo" },
    extra: [
      { title: "over a screen", items: [{ label: "shown", props: { framed: true, action: "button" } }] },
      { title: "open it", items: [{ label: "neutral", props: { trigger: true, action: "button" } }, { label: "success", props: { trigger: true, tone: "success", message: "Link copied" } }, { label: "danger", props: { trigger: true, tone: "danger", message: "Could not save", actionLabel: "Retry", action: "button" } }] },
    ],
    settings: [{ key: "material", with: { fill: "surface" }, props: { action: "button" } }, { key: "fill", props: { action: "button" } }, { key: "toneShows", props: { tone: "danger", message: "Could not save", action: "button", actionLabel: "Retry" } }, { key: "width" },
      { key: "actionOverflow", props: { framed: true, action: "button", message: "The route was saved without its pictures", actionLabel: "Send the pictures again" } }, { key: "detailText", values: ["caption", "bodyTight"], props: { detail: "Harbour to the lighthouse" } },
      { key: "shadowForm", with: { elevation: "mid" } }, ...["queue", "hold", "tap", "travel"].map((key) => ({ key, props: { trigger: true } }))],
    compare: [{ action: "button" }, { detail: "Harbour to the lighthouse" }, { tone: "success", message: "Link copied" }, { tone: "danger", message: "Could not save", action: "button", actionLabel: "Retry" }],
    render(p, ctx) {
      // `detail` is a second line. `actionContent` is HTML in place of the Button. The element sends `ds-height`: how far it reaches above the foot of its place, 0 when it is gone.
      const s = ctx.settings("snackbar"), whole = s.toneShows === "bar" && p.tone !== "neutral";
      const chip = p.tone === "neutral" || whole ? "" : `<span ${ctx.look({ class: "ds-snackbar-chip", fill: "solid", tone: p.tone, radius: "full" })}>${ctx.icon(p.tone === "success" ? "check" : "close", "small")}</span>`;
      const action = p.actionContent || p.action === "button" ? `<span class="ds-snackbar-action">${p.actionContent ?? ctx.render("button", { emphasis: "tertiary", size: "compact", label: p.actionLabel })}</span>` : "";
      const message = `<span ${ctx.look({ class: p.detail ? "" : "ds-snackbar-message", text: s.text })}>${esc(p.message)}</span>`;
      const bar = `<div ${ctx.attrs("snackbar", p, { ...(whole ? { fill: "solid", tone: p.tone } : { fill: s.fill }), stroke: s.stroke, radius: s.radius, elevation: s.elevation, glass: !whole && ctx.glass("snackbar") })}${whole ? " data-whole" : ""}${action ? " data-acts" : ""} data-does="${s.queue} ${s.hold === "none" ? "leaves" : "stays"} ${s.tap === "dismiss" ? "taps" : ""}"${s.announce === "none" ? "" : ` ${urgency(s.announce === "polite" ? "neutral" : p.tone)}`}>${chip}<span class="ds-snackbar-words">${p.detail ? `<span class="ds-snackbar-message">${message}<span ${ctx.look({ class: "ds-snackbar-detail", text: s.detailText })}>${esc(p.detail)}</span></span>` : message}${action}</span></div>`;
      if (p.trigger) return `<div class="ds-snackbar-live">${ctx.render("button", { emphasis: "secondary", label: "Show message" })}<div class="ds-snackbar-float" popover="manual">${bar}</div></div>`;
      return p.framed || p.state !== "shown" ? frame(ctx, `<div class="ds-snackbar-dock">${bar}</div>`, { crop: "bottom" }) : bar;
    },
    // A live one goes away by itself, but not while the pointer or focus is on it.
    attach(el) {
      const live = el.closest(".ds-snackbar-live");
      if (!live) return;
      const float = live.querySelector(".ds-snackbar-float");
      const does = el.dataset.does.split(" "), time = parseFloat(getComputedStyle(el).getPropertyValue("--ds-snackbar-time")) || READING_TIME;
      let timer;
      let before;
      const tell = (height) => el.dispatchEvent(new CustomEvent("ds-height", { bubbles: true, detail: height }));
      const hide = () => {
        clearTimeout(timer);
        const at = waiting.indexOf(show);
        if (at >= 0) waiting.splice(at, 1);
        if (!float.isConnected || !float.matches(":popover-open")) return;
        if (float.contains(document.activeElement)) before?.focus({ preventScroll: true }); // Back to where it was.
        float.hidePopover();
        tell(0);
        waiting.shift()?.();
      };
      const wait = () => { clearTimeout(timer); timer = setTimeout(hide, time); };
      const show = () => { if (!float.isConnected) return waiting.shift()?.(); float.showPopover(); tell(float.offsetHeight); wait(); };
      float.hide = hide;
      live.querySelector("button").addEventListener("click", (e) => { before = e.currentTarget; 
        const up = [...document.querySelectorAll(".ds-snackbar-float:popover-open")];
        if (up.includes(float)) return wait(); // The same one again has its whole time again.
        if (up.length && does.includes("wait")) { if (!waiting.includes(show)) waiting.push(show); return; }
        waiting.length = 0;
        up.forEach((x) => x.hide());
        show();
      });
      if (does.includes("taps")) el.addEventListener("click", (e) => { if (!e.target.closest("button, a")) hide(); });
      el.querySelector(".ds-snackbar-action button")?.addEventListener("click", hide);
      if (does.includes("leaves")) return;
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
    settings: [{ key: "bodyWidth", props: { body: "Trips you save show up in this list, with the newest one at the top and the ones you have finished below it." } }, { key: "actionWidth" }],
    extra: [{ title: "two actions", items: [{ label: "", props: { secondaryAction: "Import trips" } }] }, { title: "glyph: none", items: [{ label: "", props: { glyph: "none" } }] }],
    // Every kind has its own default content. Pass actionLabel: "" for no action, and glyph: "none" for no glyph.
    // `actionContent` and `secondaryActionContent` are HTML in place of the Buttons.
    render(p, ctx) {
      const s = ctx.settings("emptyState"), c = { ...EMPTY[p.kind], ...p }, tone = p.kind === "error" ? "danger" : "neutral";
      const glyph = c.glyph === "none" ? "" : s.iconContainer === "none" ? ctx.icon(c.glyph, "large") : `<span ${ctx.look({ class: "ds-emptyState-box", fill: s.iconContainer, tone, radius: ctx.settings("surface").radius })}>${ctx.icon(c.glyph, "large")}</span>`;
      const first = p.actionContent ?? (c.actionLabel ? ctx.render("button", { label: c.actionLabel, emphasis: c.emphasis, width: s.actionWidth }) : ""), second = p.secondaryActionContent ?? (p.secondaryAction ? ctx.render("button", { label: p.secondaryAction, emphasis: "secondary", width: s.actionWidth }) : "");
      return `<div ${ctx.attrs("emptyState", p)}>${c.glyph === "none" ? "" : `<span class="ds-emptyState-glyph">${glyph}</span>`}<span ${ctx.look({ text: s.titleText })}>${esc(c.title)}</span><span ${ctx.look({ class: "ds-emptyState-body", text: s.bodyText })}>${esc(c.body)}</span>${first ? `<span class="ds-emptyState-action">${first}</span>` : ""}${second ? `<span class="ds-emptyState-action">${second}</span>` : ""}</div>`;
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
      return `<span ${ctx.attrs("statusLabel", p, look)}>${dot}<span${cutTo(p.maxLines)}>${esc(p.label ?? STATUS_LABEL[p.tone])}</span></span>`;
    },
  });

  /* ---------- Status Stack ---------- */
  const URGENCY = ["danger", "warning", "info", "success", "neutral"];
  const NOTICES = [{ tone: "info", title: "Maps update on Wi-Fi only", body: "You can change this in Settings." }, { tone: "danger", title: "Upload failed", body: "Check the connection and try again." }, { tone: "warning", title: "Storage is almost full", body: "Remove old files to keep saving." }, { tone: "neutral", title: "Quiet hours are on", body: "Alerts start again at eight." }].map((n) => ({ ...n, dismissible: true }));
  define({
    id: "statusStack",
    wide: true,
    sample: { notices: NOTICES, visible: 2, accessibilityLabel: "Notices", moreLabel: (n) => `${n} more`, lessLabel: "Show less" },
    settings: [{ key: "collapsed" }],
    // `notices` are Inline Notice props. `visible` is how many a closed `list` shows. `moreLabel(n)` and `lessLabel` are the words on the button.
    render(p, ctx) {
      const s = ctx.settings("statusStack"), open = p.state === "expanded", inner = ctx.withSettings("inlineNotice", Object.fromEntries(["radius", "fill", "stroke", "accent"].map((k) => [k, s[k]])));
      const list = [...p.notices].sort((a, b) => URGENCY.indexOf(a.tone) - URGENCY.indexOf(b.tone)), shown = s.collapsed === "pile" ? 1 : p.visible;
      const items = list.map((n, i) => `<div role="listitem"${!open && i >= shown ? " hidden" : ""}>${inner.render("inlineNotice", n)}</div>`).join("");
      const edges = s.collapsed === "pile" ? [1, 2].map((i) => `<i ${ctx.look({ class: "ds-statusStack-edge", fill: s.fill, tone: s.fill === "surface" ? "neutral" : (list[i]?.tone ?? "neutral"), stroke: s.stroke })}></i>`).join("") : "";
      const words = Array.from(list, (_, n) => p.moreLabel(n + 1)); // Every count it may have to say, since the page holds no words of its own.
      return `<div ${ctx.attrs("statusStack", p)} data-shown="${shown}"><div class="ds-statusStack-list" role="list" aria-label="${esc(p.accessibilityLabel)}">${items}</div>${edges}<span class="ds-statusStack-more" data-words="${esc(JSON.stringify(words))}" data-less="${esc(p.lessLabel)}">${ctx.render("button", { emphasis: "tertiary", size: "compact", label: open ? p.lessLabel : p.moreLabel(Math.max(1, list.length - shown)) })}</span></div>`;
    },
    attach(el) {
      const list = el.querySelector(".ds-statusStack-list"), items = [...list.children], more = el.querySelector(".ds-statusStack-more"), button = more.querySelector("button"), label = button.querySelector(".ds-button-content > span") ?? button, words = JSON.parse(more.dataset.words), shown = Number(el.dataset.shown);
      const left = () => items.filter((x) => !x.firstElementChild.hidden);
      const refresh = () => {
        const open = el.dataset.state === "expanded", all = left(), rest = all.length - shown;
        items.forEach((x) => { x.hidden = !all.includes(x) || (!open && all.indexOf(x) >= shown); });
        el.querySelectorAll(".ds-statusStack-edge").forEach((x, i) => { x.hidden = open || !all[i + 1]; });
        more.hidden = rest <= 0;
        el.hidden = !all.length;
        label.textContent = open ? more.dataset.less : words[Math.max(0, rest - 1)];
        button.setAttribute("aria-expanded", open);
      };
      button.addEventListener("click", () => { el.dataset.state = el.dataset.state === "expanded" ? "collapsed" : "expanded"; refresh(); });
      // The next notice takes the place of the one that went, and focus with it.
      list.addEventListener("click", (e) => {
        const item = e.target.closest(".ds-dismiss button") && items.find((x) => x.contains(e.target));
        if (!item) return;
        const at = items.indexOf(item);
        if (!left().length) leave(el);
        refresh();
        const next = [...items.slice(at), ...items.slice(0, at).reverse()].find((x) => !x.hidden);
        (next?.querySelector(".ds-dismiss button") ?? (more.hidden ? undefined : button))?.focus();
      });
      el.refresh = refresh;
      refresh();
    },
    keep: { read: (el) => el.dataset.state, write: (el, state) => { el.dataset.state = state; el.refresh?.(); } },
  });

  /* ---------- Pull to Refresh ---------- */
  const PULL = 72, FAR = 120; // How far a pull has to go, and how far it can.
  define({
    id: "pullToRefresh",
    sample: { refreshLabel: "Refresh", refreshingLabel: "Refreshing" },
    compare: [{ state: "pulling" }, { state: "refreshing" }],
    settings: [{ key: "placement", props: { state: "refreshing" } }, { key: "indicator", props: { state: "pulling" } }, { key: "color", props: { state: "refreshing" } }, { key: "elevation", values: ["none", "low", "high"], props: { state: "refreshing" }, with: { placement: "over" } }],
    // `content` is the HTML of the page that is pulled. A `ds-refresh` event asks for the work; `done(element)` ends it. When nothing handles the event, a specimen ends by itself.
    render(p, ctx) {
      const s = ctx.settings("pullToRefresh"), over = s.placement === "over", tone = s.color === "accent" ? "accent" : "default";
      const mark = `${s.indicator === "arrow" ? `<span class="ds-pullToRefresh-arrow">${ctx.icon("chevronDown")}</span>` : ""}<span class="ds-pullToRefresh-spinner">${ctx.render("spinner", { size: "medium", tone, accessibilityLabel: p.refreshingLabel })}</span>`;
      const disc = `<span ${ctx.look({ class: "ds-pullToRefresh-mark", ...(over ? { fill: "raised", radius: "full", elevation: s.elevation } : {}) })}>${mark}</span>`;
      const pull = { idle: 0, pulling: PULL * 0.6, armed: PULL, refreshing: PULL }[p.state], rows = ["Harbour walk", "Lighthouse", "Market hall", "Old mill", "Rose garden", "Ferry pier", "Boathouse", "Hill path"].map((text) => ctx.render("text", { role: "body", text })).join("");
      const part = `<div ${ctx.attrs("pullToRefresh", p)} style="--pull:${pull};--far:${PULL}"><span class="ds-pullToRefresh-button"><span class="ds-pullToRefresh-behind" style="border-radius:var(--ds-radius-${ctx.settings("button").radius})">${ctx.render("button", { size: "compact", emphasis: "secondary", label: p.refreshLabel })}</span></span><div class="ds-pullToRefresh-spot" role="status" aria-label="${p.state === "refreshing" ? esc(p.refreshingLabel) : ""}" data-label="${esc(p.refreshingLabel)}">${disc}</div><div class="ds-pullToRefresh-content">${p.content ?? `<div class="ds-frame-rows">${rows}</div>`}</div></div>`;
      return p.content !== undefined ? part : `<div class="ds-frame" data-crop="top"><div class="ds-frame-screen ds-topBar-live">${ctx.render("topBar", { title: "Places", actions: [] })}<div class="ds-topBar-scroller" tabindex="0" role="region" aria-label="Places">${part}</div></div></div>`;
    },
    attach(el) {
      let scroller = el.parentElement;
      while (scroller && !/auto|scroll/.test(getComputedStyle(scroller).overflowY)) scroller = scroller.parentElement;
      if (!scroller) return;
      scroller.style.overscrollBehaviorY = "contain";
      const spot = el.querySelector(".ds-pullToRefresh-spot"), scale = () => el.getBoundingClientRect().width / el.offsetWidth || 1;
      const set = (state, pull) => { el.dataset.state = state; el.style.setProperty("--pull", pull); spot.setAttribute("aria-label", state === "refreshing" ? spot.dataset.label : ""); };
      const refresh = () => { if (el.dataset.state === "refreshing") return; set("refreshing", PULL); if (el.dispatchEvent(new CustomEvent("ds-refresh", { bubbles: true, cancelable: true }))) setTimeout(() => done(el), 1500); };
      let from;
      const down = (y, target) => { from = scroller.scrollTop <= 0 && el.dataset.state !== "refreshing" && el.contains(target) ? y : undefined; };
      /** Returns whether the pull took the movement. It gets harder the further it goes. */
      const move = (y) => {
        if (from === undefined) return false;
        const gone = (y - from) / scale();
        if (gone <= 4 || scroller.scrollTop > 0) { if (el.dataset.state !== "idle") set("idle", 0); return false; }
        const pull = FAR * (1 - Math.exp(-gone / FAR));
        el.toggleAttribute("data-moving", true);
        set(pull >= PULL ? "armed" : "pulling", pull.toFixed(1));
        return true;
      };
      const up = (go) => { if (from === undefined) return; from = undefined; el.removeAttribute("data-moving"); if (go && el.dataset.state === "armed") refresh(); else if (el.dataset.state !== "refreshing") set("idle", 0); };
      scroller.addEventListener("touchstart", (e) => { if (e.touches.length === 1) down(e.touches[0].clientY, e.target); else up(false); }, { passive: true });
      scroller.addEventListener("touchmove", (e) => { if (move(e.touches[0].clientY)) e.preventDefault(); }, { passive: false });
      scroller.addEventListener("touchend", () => up(true));
      scroller.addEventListener("touchcancel", () => up(false));
      scroller.addEventListener("pointerdown", (e) => { if (e.pointerType === "mouse" && !e.button) down(e.clientY, e.target); });
      scroller.addEventListener("pointermove", (e) => { if (e.pointerType === "mouse" && e.buttons && move(e.clientY) && !scroller.hasPointerCapture(e.pointerId)) scroller.setPointerCapture(e.pointerId); });
      scroller.addEventListener("pointerup", (e) => { if (e.pointerType === "mouse") up(true); });
      scroller.addEventListener("pointercancel", () => up(false));
      el.querySelector(".ds-pullToRefresh-button button").addEventListener("click", (e) => { e.stopPropagation(); refresh(); });
    },
    done,
  });
  function done(el) { el.dataset.state = "idle"; el.style.setProperty("--pull", 0); el.querySelector(".ds-pullToRefresh-spot").setAttribute("aria-label", ""); }
})();
