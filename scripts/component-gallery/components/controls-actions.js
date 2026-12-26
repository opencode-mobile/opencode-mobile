// Component group: controls-actions. Compose other groups with Kit.use(id, props).
(() => {
  const { esc, I, sel, text, bool, ACCENTS, DOTS, dotRadius } = Kit;
  const ACCENT_NAMES = Object.keys(ACCENTS);
  const cx = (...a) => a.filter(Boolean).join(" ");
  const isAndroid = (ctx) => (ctx ?? Kit.ctx).platform === "android";
  const iosOnly = () => `<span class="c-na">iOS only</span>`;
  const once = (root, q, fn) => root.querySelectorAll(q).forEach((el) => { if (el.dataset.caBound) return; el.dataset.caBound = "1"; fn(el); });

  /** Width a full-width component gets: the capture tile's content, or the stage inside 16 px margins. */
  const hostWidth = () => { const tile = document.getElementById("tile"); return (tile ?? document.getElementById("stage") ?? document.body).clientWidth - 32; };

  /* ---------- Shared popup, standing in for the anchored overflow menu ---------- */
  let openMenu = null;
  const closeMenu = () => { openMenu?.remove(); openMenu = null; };
  document.addEventListener("pointerdown", (e) => { if (openMenu && !openMenu.contains(e.target)) closeMenu(); }, true);
  const popMenu = (anchor, entries) => {
    closeMenu();
    const m = document.createElement("div");
    m.className = "c-pop float";
    m.innerHTML = entries.map((x, i) => `<button class="c-pop-i press" data-i="${i}">${x.icon ? I(x.icon, 18) : `<span class="c-pop-sp"></span>`}<span class="c-pop-t"><b>${esc(x.title)}</b>${x.subtitle ? `<small>${esc(x.subtitle)}</small>` : ""}</span></button>`).join("");
    document.body.append(m);
    const r = anchor.getBoundingClientRect(), w = m.offsetWidth, h = m.offsetHeight;
    m.style.left = Math.max(8, Math.min(innerWidth - w - 8, r.left)) + "px";
    m.style.top = (r.bottom + h + 6 > innerHeight ? Math.max(8, r.top - h - 6) : r.bottom + 6) + "px";
    m.addEventListener("click", (e) => { const b = e.target.closest("[data-i]"); if (!b) return; entries[+b.dataset.i].pick?.(); closeMenu(); });
    openMenu = m;
  };

  /* ---------- Button ---------- */
  // A pill's label shrinks to 70% before it truncates; `room` is the width it may take.
  const pillScale = (title, room) => {
    if (!room) return 1;
    const c = document.createElement("canvas").getContext("2d");
    c.font = `500 14px ${getComputedStyle(document.documentElement).getPropertyValue("--font") || "sans-serif"}`;
    return Math.min(1, Math.max(0.7, Math.floor(((room - 36) / c.measureText(title).width) * 100) / 100));
  };
  const button = (p, ctx = Kit.ctx) => {
    if (p.contrast === "subtle" && isAndroid(ctx)) return iosOnly();
    const v = p.variant, dis = p.disabled ? " disabled" : "";
    if (v === "link") return `<button class="${cx("c-link", isAndroid(ctx) && "press", p.pressed && "is-pressed")}"${dis}>${esc(p.title)}</button>`;
    const square = v === "iconSquare", circle = v === "iconCircle" || v === "iconCircleText", pill = v === "pillText";
    const cls = cx("btn press", p.contrast, p.size === "large" && "large", v === "fullWidthText" && "full", pill && "pill", pill && p.fillsWidth && "fills", square && "square", circle && "circle", p.pressed && "is-pressed", p.focused && "is-focused", p.segment === "leading" && "seg-l", p.segment === "trailing" && "seg-r");
    const inner = square ? I(p.icon, p.segment === "trailing" ? 16 : 18) : v === "iconCircle" ? I(p.icon, 18) : v === "iconCircleText" ? `<span class="c-glyph">${esc(p.glyph ?? "/")}</span>` : `<span class="c-btn-t">${esc(p.title)}</span>`;
    const style = pill && p.room ? ` style="max-width:${p.room}px;--ls:${pillScale(p.title, p.room)}"` : "";
    return `<button class="${cls}"${style}${dis}>${inner}</button>`;
  };
  /** Round buttons plus one pill that fills the rest, as in the dictation review. */
  const pillRow = (p, ctx) => `<div class="c-pill-row">${["close", "mic"].map((icon) => button({ variant: "iconCircle", icon, size: "large", contrast: "low" }, ctx)).join("")}${button({ ...p, variant: "pillText", size: "large", fillsWidth: true, room: hostWidth() - 112 }, ctx)}</div>`;

  /* ---------- Button group ---------- */
  const GROUPS = { normal: [{ t: "Edit" }, { i: "close", l: "Close" }], active: [{ t: "Done", s: "active" }, { i: "close", l: "Close" }], disabled: [{ t: "Edit", s: "disabled" }, { i: "close", l: "Close" }], icons: [{ i: "chevron_left", l: "Previous" }, { i: "chevron_right", l: "Next" }] };
  const buttonGroup = (p, ctx = Kit.ctx) => {
    const items = GROUPS[p.state] ?? GROUPS.normal;
    const group = `<span class="c-grp" data-group="${p.state}">${items.map((x, i) => `<button class="${cx("c-grp-i", isAndroid(ctx) && "press", x.i && "icon", x.s)}"${x.s === "disabled" ? " disabled" : ""}${x.l ? ` aria-label="${x.l}"` : ""}${i ? ' data-last="1"' : ""}>${x.i ? I(x.i, 18) : `<span>${esc((i === 0 && p.title) || x.t)}</span>`}</button>`).join("")}</span>`;
    return p.demo === "header" ? `<div class="c-grp-head"><span class="t-heading">Filter by project</span>${group}</div>` : group;
  };

  const split = (p, ctx = Kit.ctx) => {
    const base = { contrast: p.contrast, disabled: p.disabled, size: "medium" };
    return `<span class="c-split" data-split>${button({ ...base, variant: "compactText", title: p.title, segment: "leading", pressed: p.pressed === "label" }, ctx)}${button({ ...base, variant: "iconSquare", icon: "keyboard_arrow_down", segment: "trailing", pressed: p.pressed === "menu" }, ctx)}</span>`;
  };

  /* ---------- Floating pill chrome ---------- */
  const hex = (s) => { const m = /^#([0-9a-f]{6})/i.exec(s ?? ""); return m ? [0, 2, 4].map((i) => parseInt(m[1].slice(i, i + 2), 16) / 255) : null; };
  const lum = (c) => { const l = c.map((v) => (v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4)); return 0.2126 * l[0] + 0.7152 * l[1] + 0.0722 * l[2]; };
  // OpenCodeFloatingPillStyle.liftedFill: lift toward white only when that separates the pill from the page.
  const pillFill = (ctx = Kit.ctx) => {
    const raised = hex(ctx.tokens?.["surface-raised-base"]), page = hex(ctx.tokens?.["background-base"]);
    if (!raised || !page) return "var(--surface-raised-base)";
    const lift = ctx.dark ? 0.1 : 1, lifted = raised.map((v) => v + (1 - v) * lift);
    return Math.abs(lum(lifted) - lum(page)) >= Math.abs(lum(raised) - lum(page)) ? `color-mix(in oklab, var(--surface-raised-base), white ${lift * 100}%)` : "var(--surface-raised-base)";
  };
  const chromeStyle = (ctx) => `style="--fp-fill:${pillFill(ctx)}"`;

  const actionPill = (p, ctx = Kit.ctx) => `<button class="${cx("apill float c-fp-chrome press", p.pressed && "is-pressed")}" ${chromeStyle(ctx)}${p.disabled ? " disabled" : ""}>${I("arrow_downward", 16)}<span>Scroll to end</span></button>`;

  const expandPill = (p, ctx = Kit.ctx) => `<button class="${cx("c-expand", isAndroid(ctx) && "press", p.expanded && "open")}" data-expand aria-expanded="${!!p.expanded}"${p.disabled ? " disabled" : ""}><span>${esc(p.title)}</span>${I("keyboard_arrow_down", isAndroid(ctx) ? 16 : 14)}</button>`;
  // Both native capture suites file these under Action Pill.
  const EXPAND_CAPTURES = [["Expand, collapsed", {}], ["Expand, open", { expanded: true }], ["Expand, disabled", { disabled: true }]];

  /* ---------- Action tile ---------- */
  const tileBadge = (p) => {
    if (!p.badge || p.badge === "none") return "";
    const n = p.count === "" || p.count == null ? null : +p.count;
    return n == null ? `<span class="c-tile-dot ${p.badge}"></span>` : `<span class="c-tile-count ${p.badge}">${n > 99 ? "99+" : n}</span>`;
  };
  const tile = (p) => `<button class="${cx("c-tile press", p.pressed && "is-pressed")}"${p.disabled ? " disabled" : ""}><span class="c-tile-b">${I(p.icon, 24)}<span class="c-tile-l">${esc(p.label)}</span></span>${tileBadge(p)}</button>`;
  const actionTile = (p) => (p.grid ? `<div class="c-tile-grid" style="--cols:${p.grid.length}">${p.grid.map((x) => tile({ ...p, grid: null, ...x })).join("")}</div>` : `<div class="c-tile-one">${tile(p)}</div>`);

  /* ---------- Floating pill ---------- */
  const FP = {
    iconLabel: { label: "+128 −14", icon: "call_split" },
    iconOnly: { label: "Scroll to end", icon: "arrow_downward", round: true },
    counter: { label: "1 subagent · 2 shells", counter: true },
    counterWaiting: { label: "general needs input · 2 running", counter: true, waiting: true },
    closable: { label: "Request failed", close: true },
    label: { label: "+3" },
    summary: { label: "Activity", round: true, summary: true },
    progress: { ios: ["Speech model 26%", 0.26], android: ["Speech model 42%", 0.42] },
    progressOpen: { ios: ["Setting up…", null] },
  };
  /* The working indicator, OpenCodeBinaryIndicator: two swells orbit a round field of 21 dots every 3.2 s. Each dot is
     drawn at its still-frame size (0.71 s, also the Reduce Motion frame) and scaled from there. */
  const dotName = ([x, y]) => `c-bin-${x + 2}${y + 2}`;
  // Radii repeat every half turn, so 1.6 s of keyframes cover the loop.
  document.head.append(Object.assign(document.createElement("style"), { textContent: DOTS.map((d) => `@keyframes ${dotName(d)}{${Array.from({ length: 17 }, (_, i) => `${i * 6.25}%{transform:scale(${(dotRadius(d, 0.71 + i / 10) / dotRadius(d, 0.71)).toFixed(3)})}`).join("")}}`).join("") }));
  const binary = (size = 16) => `<svg class="c-bin" viewBox="0 0 16 16" style="width:${size}px;height:${size}px" aria-hidden="true">${DOTS.map((d) => `<circle cx="${8 + d[0] * 3}" cy="${8 + d[1] * 3}" r="${dotRadius(d, 0.71).toFixed(3)}" style="animation-name:${dotName(d)}"/>`).join("")}</svg>`;
  const binaryCheck = (size = 16) => `<svg class="c-bin-check" viewBox="0 0 16 16" style="width:${size}px;height:${size}px" aria-hidden="true"><path d="M2.4 8.3 6.25 11.8 13.6 3.8"/></svg>`;
  const spinner = binary();
  const markHtml = (m) => {
    if (!m) return "";
    if (m.t === "icon") return I(m.n, 16);
    if (m.t === "spinner") return spinner;
    if (m.t === "pulse") return `<span class="c-fp-dotbox"><span class="c-fp-dot pulse"></span></span>`;
    if (m.t === "glyph") return `<span class="c-fp-glyph">${esc(m.v)}</span>`;
    if (m.t === "check") return I("check", 16);
    if (m.t === "ring") return Kit.use("progress-bar", { kind: "ring", percent: m.v == null ? "" : String(m.v * 100), ringSize: "16", inherit: true });
    return `<span class="c-fp-dotbox"><span class="c-fp-dot"></span></span>`;
  };
  const leading = (l, state, pending) => {
    if (state === "done") return { t: "check" };
    if (l.summary) return { needsAttention: { t: "icon", n: "arrow_upward" }, error: { t: "glyph", v: "!" }, ready: pending ? { t: "glyph", v: "⋯" } : { t: "icon", n: "check" }, live: { t: "spinner" } }[state];
    if (l.icon) return { t: "icon", n: l.icon };
    if (l.ring) return { t: "ring", v: l.fraction };
    if (l.counter) { if (state === "live") return { t: "spinner" }; if (state === "needsAttention") return l.waiting ? { t: "pulse" } : { t: "spinner" }; }
    return null;
  };
  const TONE = { live: "t-base", ready: "t-strong", done: "t-strong", needsAttention: "t-warn", error: "t-err" };
  const pillShell = ({ cls, ctx, action, inner, close, badge, ring }) => {
    const body = action ? `<button class="c-fp-b press">${inner}</button>` : `<span class="c-fp-b">${inner}</span>`;
    return `<span class="${cx("c-fp float c-fp-chrome", cls, ring && "ring")}" ${chromeStyle(ctx)} data-fp>${body}${close ? `<button class="c-fp-x" aria-label="Dismiss">${I("close", 16)}</button>` : ""}${badge ?? ""}</span>`;
  };
  const fpBadge = (n, hidden) => (n > 1 ? `<span class="${cx("c-fp-badge", hidden && "fold-only")}">${n}</span>` : "");

  const pill = (p, ctx = Kit.ctx) => {
    const android = isAndroid(ctx), base = FP[p.layout], sample = base[android ? "android" : "ios"];
    if (android && (base.summary || (base.ios && !sample))) return iosOnly();
    const l = sample ? { label: sample[0], ring: true, fraction: sample[1] } : p.icon ? { ...base, icon: p.icon } : base;
    const state = p.state, compact = !!p.compact, count = +p.count || 0, label = p.label || l.label;
    const full = leading(l, state, p.pending);
    // iOS draws a stack's summary mark when compact. Android keeps the pill's own mark.
    const compactMark = !android && count > 1 && !l.summary ? leading(FP.summary, state, p.pending) : full ?? { t: "dot" };
    const badge = l.summary || compact || android ? count : 0;
    const tone = TONE[state], ring = state === "needsAttention", action = p.action !== false;
    if (l.round) return pillShell({ cls: cx("round", tone), ctx, action, ring, inner: `<span class="c-fp-m">${markHtml(full)}</span>`, badge: fpBadge(badge) });
    const slot = compact ? compactMark : full ?? compactMark;
    const inner = `<span class="${cx("c-fp-m", !full && "no-full")}">${markHtml(slot)}</span><span class="c-fp-l"><span class="${cx("c-fp-lt", full && "gap")}">${esc(label)}</span></span>`;
    return pillShell({ cls: cx(tone, compact && "is-compact"), ctx, action, ring, inner, close: l.close && p.closeAction !== false, badge: fpBadge(badge) });
  };

  const PHASE = { working: "Working", attentionUp: "Review permission", attentionDot: "Waiting for you", failed: "Request failed", done: "Done" };
  const turn = (p, ctx = Kit.ctx) => {
    const android = isAndroid(ctx), ph = p.phase ?? "working", folds = ph === "working" || ph === "done";
    // iOS forces compact off for attention and failed. Android honours the argument.
    const compact = !!p.compact && (android || folds);
    const label = p.label || PHASE[ph];
    const mark = ph === "done" ? binaryCheck() : ph === "working" ? spinner : ph === "attentionUp" ? I("arrow_upward", 16) : ph === "attentionDot" ? `<span class="c-fp-dotbox"><span class="c-fp-dot pulse"></span></span>` : compact ? spinner : "";
    const tone = { working: "t-base", done: "t-strong", failed: "t-err" }[ph] ?? "t-warn";
    const inner = `<span class="${cx("c-fp-m", ph === "failed" && !compact && "no-full")}">${mark}</span><span class="c-fp-l"><span class="${cx("c-fp-lt", ph !== "failed" && "gap")}">${esc(label)}</span></span>`;
    return pillShell({ cls: cx(tone, compact && "is-compact"), ctx, action: p.action !== false && ph !== "working" && ph !== "done", ring: ph.startsWith("attention"), inner, close: ph === "failed" });
  };

  const turnDemo = (ctx) => {
    const one = (compact) => `<span class="${cx("c-fp float c-fp-chrome t-base c-turn", compact && "is-compact")}" ${chromeStyle(ctx)} data-fp><span class="c-fp-b"><span class="c-fp-m c-turn-m"><span class="c-turn-sp">${spinner}</span><span class="c-turn-ck">${binaryCheck()}</span></span><span class="c-fp-l"><span class="c-fp-lt gap c-turn-ls"><span class="c-turn-a">Working</span><span class="c-turn-b">Done</span></span></span></span></span>`;
    const large = isAndroid(ctx) ? "" : `<div class="c-demo-r c-turn-large"><span class="c-turn-m c-turn"><span class="c-turn-sp">${binary(48)}</span><span class="c-turn-ck">${binaryCheck(48)}</span></span></div>`;
    return `<div class="c-demo" data-turn-demo>${large}<div class="c-demo-r">${one(false)}${one(true)}</div>${Kit.use("choice-badge", { label: "Finish turn", selected: false }, ctx)}</div>`;
  };
  const foldDemo = (ctx) => `<div class="c-demo" data-fold-demo><div class="c-demo-r">${pill({ layout: "closable", state: "error", count: 3, action: true }, ctx).replace('data-fp>', 'data-fp data-fold-badge="3">')}${pill({ layout: "counter", state: "live", label: "Syncing", action: false }, ctx)}</div>${Kit.use("choice-badge", { label: "Compact", selected: false }, ctx)}</div>`;

  const floatingPill = (p, ctx = Kit.ctx) => {
    if (p.demo === "turn") return turnDemo(ctx);
    if (p.demo === "fold") return foldDemo(ctx);
    return p.layout === "turn" ? turn(p, ctx) : pill(p, ctx);
  };

  /* ---------- Menu chip ---------- */
  const menuChip = (p, ctx = Kit.ctx) => {
    const size = isAndroid(ctx) ? 16 : 14;
    const glyph = p.glyph || (/[\p{L}\p{N}]/u.test(p.title.trim()[0] ?? "") ? p.title.trim()[0].toUpperCase() : "?");
    const lead = p.leading === "icon" ? I(p.icon, size) : p.leading === "letter" ? Kit.badge({ glyph, accent: p.accent, size: "chip" }, ctx) : "";
    return `<button class="${cx("c-chip press", p.chip, p.selected && "sel", p.pressed && "is-pressed")}" data-chip="${p.chip}"${p.disabled ? " disabled" : ""}>${lead}<span class="c-chip-t">${esc(p.title)}</span>${p.chip === "menu" ? I("keyboard_arrow_down", size) : ""}</button>`;
  };

  /* ---------- Chip rows ---------- */
  const CHIP_ROWS = {
    ios: { many: ["opencode-mobile", "api-client", "playground", "docs-site", "design-tokens", "cli", "website", "billing", "auth-service"].map((t, i) => [t, ACCENT_NAMES[(i + 1) % 8]]), short: [["cli", "amber"], ["website", "lime"]] },
    android: { many: [["acme-invoices", "cyan"], ["billing-service", "violet"], ["docs", "amber"], ["mobile-app", "blue"], ["infra", "green"], ["design-tokens", "rose"], ["search-indexer-with-a-long-name", "lime"], ["api", "red"], ["website", "violet"]], short: [["docs", "amber"], ["infra", "green"]] },
  };
  const rowWidth = (w) => w.reduce((a, b) => a + b, 0) + 8 * (w.length - 1);
  // OpenCodeChipRowsSplit: one row while it fits, else the two-row split whose wider row is narrowest, longer first row on ties.
  const splitChips = (w, room) => {
    if (w.length < 2 || rowWidth(w) <= room) return [[0, w.length]];
    let cut = 1, best = Infinity;
    for (let i = w.length - 1; i > 0; i--) { const wide = Math.max(rowWidth(w.slice(0, i)), rowWidth(w.slice(i))); if (wide < best) { best = wide; cut = i; } }
    return [[0, cut], [cut, w.length]];
  };
  const chipRows = (p, ctx = Kit.ctx) => {
    const set = CHIP_ROWS[isAndroid(ctx) ? "android" : "ios"], items = p.count === "3" ? set.short : set.many.slice(0, +p.count - 1), at = Math.min(+p.selected, items.length);
    const chips = [["All", null], ...items].map(([title, accent], i) => menuChip({ chip: "choice", title, leading: accent ? "letter" : "icon", icon: "widgets", accent, selected: i === at }, ctx));
    const probe = Object.assign(document.createElement("div"), { className: "c-crows-probe", innerHTML: chips.join("") });
    document.body.append(probe);
    const widths = [...probe.children].map((x) => x.getBoundingClientRect().width);
    probe.remove();
    // The rows bring their own 16 px edge, so in a padded tile they bleed out to its edges.
    const view = hostWidth() + 32, bleed = document.getElementById("tile") ? ` style="margin-inline:-16px;width:${view}px"` : "", rows = splitChips(widths, view - 32);
    const [from, to] = rows.find(([a, b]) => at >= a && at < b), center = 16 + (at > from ? rowWidth(widths.slice(from, at)) + 8 : 0) + widths[at] / 2;
    const full = Math.max(...rows.map(([a, b]) => rowWidth(widths.slice(a, b)))) + 32, shift = Math.max(0, Math.min(center - view / 2, full - view));
    return `<div class="c-crows" data-crows="${shift}"${bleed}><div class="c-crows-in" style="margin-left:${-shift}px">${rows.map(([a, b]) => `<div>${chips.slice(a, b).join("")}</div>`).join("")}</div></div>`;
  };

  /* ---------- Choice badge ---------- */
  const badge = (p) => `<button class="${cx("badge press", p.variant === "glass" && "glass", p.selected && "sel", p.pressed && "is-pressed", p.error && "err")}"${p.disabled ? " disabled" : ""}>${p.error ? `<i class="badge-dot"></i>` : ""}${esc(p.label)}</button>`;

  /* ---------- Tag ---------- */
  const tag = (p, ctx = Kit.ctx) => ((p.tone === "warning" || p.tone === "success") && isAndroid(ctx) ? iosOnly() : `<span class="c-tag ${p.size} ${p.tone}">${esc(p.title)}</span>`);

  /* ---------- Segmented control ---------- */
  const MODES = [["system", "System", "Follows the phone's light or dark setting."], ["light", "Light", "Always light, whatever the phone is set to."], ["dark", "Dark", "Always dark, whatever the phone is set to."]];
  const COUNTED = [["running", "Running"], ["done", "Done"]];
  /** `options` ([id, title] pairs) replaces the samples when another component composes this one. */
  const segmented = (p) => {
    const counted = p.sample === "counts", list = p.options ?? (counted ? COUNTED : MODES), i = Math.max(0, list.findIndex(([id]) => id === p.selection));
    const extra = (id) => (counted ? `<b>${id === "done" ? 12 : 2}</b>${id === "done" && p.unseen ? `<span class="c-unseen"></span>` : ""}` : "");
    const note = p.note && !counted && !p.options && !p.disabled;
    return `<div class="c-segctl-wrap" data-segctl><div class="${cx("c-segctl", p.disabled && "off")}" style="--n:${list.length};--i:${i}"><span class="c-segctl-th"></span>${list.map(([id, t], x) => `<button class="${cx("c-segctl-i", x === i && "sel")}" data-i="${x}" data-mode="${id}"${p.disabled ? " disabled" : ""}><span>${esc(t)}</span>${extra(id)}</button>`).join("")}</div>${note ? `<div class="c-segctl-n">${list[i][2]}</div>` : ""}</div>`;
  };


  /* ---------- Registry ---------- */
  const LONG_PILL = "Insert every recording into the message";
  const CONTRAST = ["high", "low", "subtle", "text", "accent", "destructive"];
  const CONTRASTS = [["High", { contrast: "high" }], ["Low", { contrast: "low" }], ["Subtle", { contrast: "subtle" }], ["Text", { contrast: "text" }], ["Accent", { contrast: "accent" }], ["Destr.", { contrast: "destructive" }]];
  const STATES = [["Live", "live"], ["Ready", "ready"], ["Attention", "needsAttention"], ["Error", "error"], ["Done", "done"]];
  const stateCols = STATES.map(([n, state]) => [n, { state }]);
  const stateRows = (base) => ({ kind: "rows", base, items: STATES.map(([n, state]) => [n, { state }]) });

  Kit.define([
    { id: "button", doc: "button", align: "center",
      params: [sel("variant", ["compactText", "fullWidthText", "pillText", "link", "iconSquare", "iconCircle", "iconCircleText"]), sel("contrast", CONTRAST), sel("size", ["medium", "large"]), text("title", "Build"), text("glyph", "/"), sel("icon", ["arrow_upward", "add", "search", "edit", "delete", "settings"]), bool("disabled"), bool("pressed"), bool("focused", false, "keyboard focus")],
      states: [["High", { contrast: "high" }], ["Low", { contrast: "low" }], ["Subtle", { contrast: "subtle" }], ["Text", { contrast: "text", title: "Close" }], ["Accent", { contrast: "accent" }], ["Destructive", { contrast: "destructive", title: "Delete" }], ["Pressed", { pressed: true }], ["Focused", { focused: true }], ["Disabled", { disabled: true }], ["Accent disabled", { contrast: "accent", disabled: true }], ["Text disabled", { contrast: "text", title: "Close", disabled: true }], ["Full width", { variant: "fullWidthText", title: "Run" }], ["Pill", { variant: "pillText", title: "Insert" }], ["Pill, long label", { variant: "pillText", title: LONG_PILL, room: 200 }], ["Large", { size: "large" }], ["Link", { variant: "link", title: "Need the server first?" }], ["Icon circle", { variant: "iconCircle", contrast: "accent" }], ["Icon square", { variant: "iconSquare", contrast: "low" }], ["Glyph", { variant: "iconCircleText", contrast: "low" }]],
      sheet: [
        { title: "Contrast × state", kind: "matrix", base: { title: "Build" }, rows: CONTRASTS, cols: [["Enabled", {}], ["Pressed", { pressed: true }], ["Focused", { focused: true }], ["Disabled", { disabled: true }]] },
        { title: "Shape × size", kind: "matrix", base: { title: "Build", icon: "arrow_upward", contrast: "low" }, rows: [["M · 40", { size: "medium" }], ["L · 48", { size: "large" }]], cols: [["Text", { variant: "compactText" }], ["Square", { variant: "iconSquare" }], ["Circle", { variant: "iconCircle" }], ["Glyph", { variant: "iconCircleText" }]] },
        { title: "Icon circle × contrast", kind: "matrix", base: { variant: "iconCircle", icon: "arrow_upward" }, rows: [["Enabled", {}], ["Pressed", { pressed: true }], ["Disabled", { disabled: true }]], cols: CONTRASTS },
        { title: "Link", kind: "rows", base: { variant: "link", title: "Need the server first?" }, items: [["Enabled", {}], ["Disabled", { disabled: true }]] },
        { title: "Pill", kind: "rows", base: { variant: "pillText", title: "Insert" }, items: [["High", {}], ["Low, large", { contrast: "low", size: "large" }], ["Disabled", { disabled: true }], ["200 wide: shrinks, then cuts", { title: LONG_PILL, room: 200 }]] },
        { title: "Pill in an action row", kind: "stack", inset: true, base: { demo: "pillRow" }, items: [["Short", { title: "Insert" }], ["Longer", { title: "Alles einfügen" }], ["Shrinks to 70%, then truncates; never wraps", { title: "Вставить всё в черновик сообщения сейчас" }]] },
        { title: "Full width", kind: "stack", inset: true, base: { variant: "fullWidthText", title: "Run" }, items: [["High", { contrast: "high" }], ["Low", { contrast: "low" }], ["Subtle", { contrast: "subtle" }], ["Text", { contrast: "text", title: "Close" }], ["Accent", { contrast: "accent" }], ["Destructive", { contrast: "destructive" }], ["Disabled", { disabled: true }], ["Large", { size: "large" }]] },
      ],
      tokens: [["button.cornerRadius", 8], ["button.minHeight.medium", 40], ["button.minHeight.large", 48], ["button.paddingHorizontal.text", 14], ["button.paddingVertical.text", 10], ["button.icon.size", "40 / 48 box, 18 glyph"], ["pill.minWidth", 96], ["pill.paddingHorizontal", 18], ["pill.minimumLabelScale", 0.7], ["text.color", "text-base, disabled text-weak; no fill or border"], ["button.borderWidth", 1], ["press.scale", "0.98, quiet 0.97 (iOS)"], ["press.opacity", "0.92, quiet 1 (iOS)"], ["press.wash", "text-strong 0.14 (iOS quiet)"], ["subtle.fill", "text-strong 0.06, disabled 0.03 (iOS)"], ["accent.disabled", "interactive 0.10 on surface-raised-base, scale 0.96"], ["type", "type.button"]],
      source: { ios: "Components/Input/OpenCodeButton.swift", android: "ui/components/input/OpenCodeButton.kt" }, render: (p, ctx = Kit.ctx) => (p.demo === "pillRow" ? pillRow(p, ctx) : button(p, ctx)) },

    { id: "split-button", align: "center",
      params: [sel("contrast", ["low", "high", "accent", "destructive"]), text("title", "Deny"), bool("disabled"), sel("pressed", ["none", "label", "menu"])],
      states: [["Low", {}], ["High", { contrast: "high", title: "Run" }], ["Disabled", { disabled: true }], ["High disabled", { contrast: "high", title: "Run", disabled: true }], ["Label pressed", { pressed: "label" }], ["Menu pressed", { pressed: "menu" }]],
      sheet: [
        { title: "Contrast × state", kind: "matrix", rows: CONTRASTS.filter(([, x]) => x.contrast !== "text" && x.contrast !== "subtle"), cols: [["Enabled", {}], ["Disabled", { disabled: true }]] },
        { title: "Pressed half", kind: "rows", items: [["Label", { pressed: "label" }], ["Menu", { pressed: "menu" }]] },
        { title: "Beside compact buttons, as in the permission prompt", kind: "stack", inset: true, items: [["Tap ▾, long-press, or right-click to open the menu", { demo: "prompt" }]] },
      ],
      tokens: [["splitButton.gap", 2], ["splitButton.outerRadius", 8], ["splitButton.innerRadius", 3], ["splitButton.minHeight", 40], ["splitButton.menuWidth", "iOS 32, Android 30"], ["splitButton.menuIcon", 16], ["splitButton.longPress", "400 ms (iOS)"], ["type", "type.button"]],
      spec: "## Intent\nA compact text button joined to a narrow menu half, for a primary action with related alternatives, such as Deny and Deny with a note.\n\n## Public API\n- `title`, menu accessibility label, `enabled`, `contrast`, `action`, `menuAction`.\n\n## Behavior\n- The label half runs the action.\n- The ▾ half, a long-press, or a right-click on the label half opens the menu.\n- Screen readers get two buttons, and the label half exposes the menu as an action.",
      source: { ios: "Components/Input/OpenCodeSplitButton.swift", android: "ui/components/input/OpenCodeSplitButton.kt" }, 
      render: (p, ctx = Kit.ctx) => (p.demo === "prompt" ? `<div class="c-prompt">${split({ ...p, contrast: "low", title: "Deny" }, ctx)}<span class="c-prompt-sp"></span>${button({ variant: "compactText", title: "Always", contrast: "low", size: "medium" }, ctx)}${button({ variant: "compactText", title: "Allow once", contrast: "high", size: "medium" }, ctx)}</div>` : split(p, ctx)),
      mount: (stage) => once(stage, "[data-split]", (el) => {
        const [main, menu] = el.querySelectorAll("button");
        if (!main || !menu || main.disabled) return;
        const open = () => popMenu(menu, [{ title: "Deny", icon: "close" }, { title: "Deny with a note…", subtitle: "Tell the agent what to do instead", icon: "edit" }]);
        let timer = 0;
        menu.addEventListener("click", open);
        main.addEventListener("contextmenu", (e) => { e.preventDefault(); open(); });
        main.addEventListener("pointerdown", () => { timer = window.setTimeout(open, 400); });
        for (const ev of ["pointerup", "pointerleave", "pointercancel"]) main.addEventListener(ev, () => clearTimeout(timer));
      }) },

    { id: "button-group", align: "center",
      params: [sel("state", Object.keys(GROUPS)), text("title", "", "first title")],
      states: [["Normal", {}], ["Active", { state: "active" }], ["Disabled", { state: "disabled" }], ["Icons", { state: "icons" }]],
      sheet: [
        { title: "In a sheet header, tap Edit", kind: "stack", inset: true, items: [["Title, then the group", { demo: "header" }]] },
        { title: "States", kind: "rows", items: [["Normal", {}], ["Active", { state: "active" }], ["Disabled", { state: "disabled" }], ["Icons", { state: "icons" }]] },
      ],
      tokens: [["buttonGroup.height", 40], ["buttonGroup.radius", "capsule"], ["buttonGroup.iconSegmentWidth", 40], ["buttonGroup.textPaddingHorizontal", 14], ["buttonGroup.dividerInset", 10], ["buttonGroup.icon", 18], ["buttonGroup.fill", "surface-raised-base"], ["buttonGroup.border, divider", "1 border-weaker-base"], ["segment.active", "text-interactive-base, semibold"], ["segment.disabled", "text-weak"], ["segment.press", "iOS text-strong 0.14, Android ripple"], ["type", "type.button"]],
      spec: "## Intent\nTwo or more related low-contrast actions joined in one capsule, such as a sheet header's Edit and Close.\n\n## Public API\n- `items`: each a short word or a catalog icon with an accessibility label.\n- Item `state`: normal, active (the mode it toggles is on), disabled.\n\n## Behavior\n- Each segment is its own button for taps, keyboard focus and screen readers.\n- Active tints the label and reads as selected.\n- Disabled stays visible at reduced emphasis and ignores taps.",
      source: { ios: "Components/Input/OpenCodeButtonGroup.swift", android: "ui/components/input/OpenCodeButtonGroup.kt" }, render: buttonGroup,
      mount: (stage) => once(stage, ".c-grp-head .c-grp", (el) => { const b = el.firstElementChild; b.addEventListener("click", () => { b.firstElementChild.textContent = b.classList.toggle("active") ? "Done" : "Edit"; }); }) },

    { id: "action-pill", doc: "action-pill", align: "center",
      params: [bool("disabled"), bool("pressed")],
      states: [["Enabled", {}], ["Pressed", { pressed: true }], ["Disabled", { disabled: true }]],
      sheet: [
        { title: "Scroll to end", kind: "rows", items: [["Enabled", {}], ["Pressed", { pressed: true }], ["Disabled", { disabled: true }]] },
      ],
      tokens: [["actionPill.minHeight", 36], ["actionPill.paddingHorizontal", 14], ["actionPill.paddingVertical", 8], ["actionPill.iconSize", 16], ["actionPill.iconSpacing", 6], ["actionPill.shadowElevation", "4, Android"], ["actionPill.disabled", "iOS 0.72 opacity, Android fill 0.7"], ["type", "type.button"]],
      source: { ios: "Components/Input/OpenCodeActionPill.swift", android: "ui/components/input/OpenCodeActionPill.kt" }, render: actionPill },

    { id: "expand-pill", align: "center",
      params: [text("title", "3 worktrees"), bool("expanded"), bool("disabled")],
      states: [["Collapsed", {}], ["Expanded", { expanded: true }], ["Disabled", { disabled: true }]],
      nativeStates: { ios: EXPAND_CAPTURES, android: EXPAND_CAPTURES },
      sheet: [{ title: "States, tap to expand", kind: "rows", items: [["Collapsed", {}], ["Expanded", { expanded: true }], ["Disabled", { disabled: true }]] }],
      tokens: [["padding", "iOS 10 × 4 · Android 10 start, 6 end, 4 vertical"], ["minHeight", "Android 28"], ["icon", "iOS 14, gap 4 · Android 16, gap 2"], ["fill", "text-strong, iOS 0.10, disabled 0.05 · Android 0.08, disabled 0.04"], ["text", "iOS text-strong, disabled text-weaker · Android text-base, disabled text-weak"], ["type", "13, iOS semibold · Android medium"], ["press", "Android ripple"]],
      spec: "## Intent\nA small capsule on a row that shows or hides the rows nested under it, such as a project's worktrees.\n\n## Public API\n- `title`, expanded, enabled, accessibility label, action.\n- iOS has it as a design-system component. Android builds the same pill inside the session list, as `SessionListWorktreesPill`.\n\n## Behavior\n- It is its own tap target inside the row.\n- The chevron turns over while expanded.\n- Disabled keeps it visible and ignores taps.",
      source: { ios: "Components/Input/OpenCodeExpandPill.swift", android: "ui/components/chrome/OpenCodeSessionListDock.kt" }, render: expandPill,
      mount: (stage) => once(stage, "[data-expand]:not([disabled])", (el) => el.addEventListener("click", () => { const o = el.classList.toggle("open"); el.setAttribute("aria-expanded", o); })) },

    { id: "action-tile", doc: "action-tile", align: "stretch", pad: true,
      params: [sel("icon", ["add", "terminal", "plug", "widgets", "settings"]), text("label", "New"), sel("badge", ["none", "success", "warning", "error", "neutral"]), sel("count", ["", "2", "12", "120"], "", "count"), bool("disabled"), bool("pressed")],
      states: [["Enabled", {}], ["Pressed", { pressed: true }], ["Disabled", { disabled: true }], ["Success dot", { icon: "plug", label: "MCP servers", badge: "success" }], ["Warning dot", { icon: "plug", label: "MCP servers", badge: "warning" }], ["Error count", { icon: "plug", label: "MCP servers", badge: "error", count: "2" }], ["Neutral count, capped", { icon: "plug", label: "MCP servers", badge: "neutral", count: "120" }]],
      sheet: [
        { title: "Two-column palette", kind: "stack", inset: true, items: [["Enabled", { grid: [{ icon: "add", label: "New" }, { icon: "terminal", label: "Terminal" }] }], ["Pressed", { grid: [{ icon: "add", label: "New", pressed: true }, { icon: "terminal", label: "Terminal" }] }], ["Disabled", { grid: [{ icon: "add", label: "New", disabled: true }, { icon: "terminal", label: "Terminal", disabled: true }] }]] },
        { title: "Corner badge", kind: "stack", inset: true, base: { icon: "plug", label: "MCP servers" }, items: [["Dot × tone", { grid: [{ badge: "success" }, { badge: "warning" }] }], ["", { grid: [{ badge: "error" }, { badge: "neutral" }] }], ["Count × tone", { grid: [{ badge: "error", count: "2" }, { badge: "warning", count: "12" }] }], ["Capped at 99+", { grid: [{ badge: "neutral", count: "120" }, { badge: "success", count: "99" }] }], ["Disabled", { grid: [{ badge: "error", count: "2", disabled: true }, { badge: "success", disabled: true }] }]] },
      ],
      tokens: [["actionTile.cornerRadius", 14], ["actionTile.minHeight", 88], ["actionTile.paddingTop", 18], ["actionTile.paddingHorizontal", 14], ["actionTile.paddingBottom", 16], ["actionTile.iconSize", 24], ["actionTile.contentGap", 12], ["actionTile.badgeInset", 12], ["actionTile.badge.dot", 10], ["actionTile.badge.countHeight", 18], ["actionTile.press", "scale 0.97, surface-raised-base-hover"], ["actionTile.disabledContent", 0.7], ["type", "type.body"]],
      source: { ios: "Components/Input/OpenCodeActionTile.swift", android: "ui/components/input/OpenCodeActionTile.kt" }, render: actionTile },

    { id: "floating-pill", doc: "floating-pill-chrome", align: "center",
      params: [sel("layout", ["iconLabel", "iconOnly", "counter", "counterWaiting", "closable", "label", "summary", "progress", "progressOpen", "turn"]), sel("state", ["live", "ready", "needsAttention", "error", "done"]), sel("phase", ["working", "attentionUp", "attentionDot", "failed", "done"], "working", "turn phase"), text("label", ""), bool("compact"), sel("count", ["1", "3"], "1", "stack count"), bool("pending")],
      states: [...STATES.map(([n, state]) => [n, { state }]), ["Compact", { compact: true }], ["Closable", { layout: "closable", state: "error" }], ["Summary", { layout: "summary", count: "3", state: "needsAttention" }], ["Progress", { layout: "progress" }], ["Progress, no known end", { layout: "progressOpen" }], ["Turn, working", { layout: "turn", phase: "working" }], ["Turn, done", { layout: "turn", phase: "done" }]],
      sheet: [
        { title: "Icon + label", ...stateRows({ layout: "iconLabel" }) },
        { title: "Icon only", kind: "matrix", base: { layout: "iconOnly" }, rows: [["", {}]], cols: stateCols },
        { title: "Live counter", ...stateRows({ layout: "counter" }) },
        { title: "Live counter, waiting item", kind: "stack", inset: true, base: { layout: "counterWaiting" }, items: STATES.map(([n, state]) => [n, { state }]) },
        { title: "Label + close", ...stateRows({ layout: "closable" }) },
        { title: "Label only", ...stateRows({ layout: "label" }) },
        { title: "Summary, round with count", kind: "matrix", base: { layout: "summary" }, rows: [["1", { count: "1" }], ["3", { count: "3" }], ["Pending", { count: "3", pending: true }]], cols: stateCols },
        { title: "Progress ring", ...stateRows({ layout: "progress" }) },
        { title: "Progress ring, no known end", kind: "rows", base: { layout: "progressOpen" }, items: [["Live", {}], ["Compact", { compact: true }]] },
        { title: "Compact (keyboard up)", kind: "matrix", base: { compact: true }, rows: [["Icon", { layout: "iconLabel" }], ["Counter", { layout: "counter" }], ["Waiting", { layout: "counterWaiting" }], ["Close", { layout: "closable" }], ["Label", { layout: "label" }], ["Progress", { layout: "progress" }]], cols: stateCols },
        { title: "Turn status", kind: "stack", inset: true, base: { layout: "turn" }, items: [["The dots fade into the check", { demo: "turn" }], ["Working", { phase: "working" }], ["Compacting", { phase: "working", label: "Compacting…" }], ["Sending", { phase: "working", label: "Sending 40%" }], ["Retrying", { phase: "working", label: "Retrying" }], ["Review permission", { phase: "attentionUp" }], ["Answer question", { phase: "attentionUp", label: "Answer question" }], ["Waiting", { phase: "attentionDot" }], ["Child needs input", { phase: "attentionDot", label: "general needs input" }], ["Failed", { phase: "failed" }], ["Done", { phase: "done" }]] },
        { title: "Fold to compact", kind: "stack", inset: true, items: [["The width folds, nothing cross-fades", { demo: "fold" }]] },
      ],
      tokens: [["floatingPill.minHeight", 36], ["floatingPill.paddingHorizontal", 14], ["floatingPill.paddingHorizontal.compact", 10], ["floatingPill.paddingVertical", 8], ["floatingPill.iconSize", 16], ["floatingPill.iconSpacing", 6], ["floatingPill.dotSize", 8], ["floatingPill.ringWidth", 1], ["floatingPill.badgeSize", "16, offset 4 / −4"], ["floatingPill.closeTouchTarget", "iOS 44, Android 48"], ["floatingPill.foldDuration", "260 ms"], ["floatingPill.pulse", "800 ms, 1 → 0.35"], ["working indicator", "21 dots, r 0.48 to 1.78, 3.2 s orbit"], ["done check", "stroke 1.85, 380 ms fade"], ["progress ring", "r 6, stroke 2, track 0.25; iOS spins a 28% arc in 1.1 s"], ["turnPill.widthDuration", "420 ms"], ["type", "type.button"]],
      spec: "## Intent\nThe shared Session Chat floating pill: one look across its layouts and five states.\n\n## Public API\n- `layout`: icon + label, icon only, counter, closable, label, progress (a ring and a label), and on iOS summary.\n- `state`: live, ready, needs attention, error, done.\n- `compact`, an optional action, an optional close action, and a custom accessibility label.\n\n## Behavior\n- Without an action, the pill is a status rather than a button.\n- Compact folds to the round mark and hides the label and ✕, while still speaking the full label.\n- Needs attention adds an amber ring, and a waiting counter pulses a dot.\n- The working indicator is a round field of dots; on Done the dots fade into the check while the label rolls.\n- A progress ring fills to its fraction. On iOS a missing fraction spins part of the ring.",
      source: { ios: "Components/Chrome/OpenCodeFloatingPill.swift", android: "ui/components/chrome/OpenCodeFloatingPill.kt" }, render: floatingPill,
      mount: (stage) => {
        once(stage, ".c-fp-x", (x) => x.addEventListener("click", (e) => { e.stopPropagation(); const f = x.closest("[data-fp]"); f.classList.add("c-dismissed"); window.setTimeout(() => f.classList.remove("c-dismissed"), 1100); }));
        once(stage, "[data-fold-demo]", (d) => {
          const t = d.querySelector(".badge"), pills = d.querySelectorAll("[data-fp]");
          const lead = pills[0], b = Object.assign(document.createElement("span"), { className: "c-fp-badge fold-only", textContent: lead.dataset.foldBadge ?? "3" });
          lead.querySelector(".c-fp-badge")?.remove(); lead.append(b);
          t.addEventListener("click", () => { const on = t.classList.toggle("sel"); pills.forEach((p) => p.classList.toggle("is-compact", on)); });
        });
        once(stage, "[data-turn-demo]", (d) => {
          const t = d.querySelector(".badge"), pills = [...d.querySelectorAll(".c-turn")];
          const fit = () => pills.forEach((p) => { const ls = p.querySelector(".c-turn-ls"), on = p.classList.contains("is-done"); if (!ls) return; const w = ls.querySelector(on ? ".c-turn-b" : ".c-turn-a").offsetWidth; ls.style.width = w + "px"; });
          fit();
          t.addEventListener("click", () => { const on = t.classList.toggle("sel"); pills.forEach((p) => { p.classList.toggle("is-done", on); p.classList.toggle("t-base", !on); p.classList.toggle("t-strong", on); }); t.textContent = on ? "Back to Working" : "Finish turn"; fit(); });
        });
      } },

    { id: "menu-chip", align: "center",
      params: [sel("chip", ["menu", "toggle", "choice"], "menu", "variant"), text("title", "All projects"), sel("leading", ["icon", "letter", "none"]), sel("icon", ["widgets", "archive"]), text("glyph", "", "letter or emoji"), sel("accent", ACCENT_NAMES, "cyan"), bool("selected"), bool("disabled"), bool("pressed")],
      states: [["Default", {}], ["Selected choice", { title: "acme-invoices", leading: "letter", selected: true }], ["Emoji badge", { title: "acme-invoices", leading: "letter", glyph: "🚀", accent: "amber" }], ["No leading", { title: "No leading", leading: "none" }], ["Disabled", { title: "Disabled", disabled: true }], ["Toggle off", { chip: "toggle", title: "Include archived · 3", icon: "archive" }], ["Toggle on", { chip: "toggle", title: "Include archived · 3", icon: "archive", selected: true }], ["Choice", { chip: "choice", title: "acme-invoices", leading: "letter" }], ["Choice chosen", { chip: "choice", title: "All", selected: true }]],
      sheet: [
        { title: "Menu", kind: "rows", items: [["Icon", {}], ["Letter", { title: "acme-invoices", leading: "letter" }], ["Emoji", { title: "acme-invoices", leading: "letter", glyph: "🚀", accent: "amber" }], ["Selected", { title: "acme-invoices", leading: "letter", selected: true }], ["No leading", { title: "No leading", leading: "none" }], ["Pressed", { pressed: true }], ["Disabled", { title: "Disabled", disabled: true }], ["Sel., disabled", { title: "acme-invoices", leading: "letter", selected: true, disabled: true }]] },
        { title: "Toggle", kind: "rows", base: { chip: "toggle", title: "Include archived · 3", icon: "archive" }, items: [["Off", {}], ["On", { selected: true }], ["Disabled", { disabled: true }]] },
        { title: "Choice, one of a set", kind: "flow", base: { chip: "choice", leading: "letter" }, items: [["", { title: "All", leading: "icon", selected: true }], ["", { title: "acme-invoices" }], ["", { title: "billing-service", accent: "violet" }]] },
        { title: "Badge accents", kind: "flow", base: { leading: "letter", title: "acme" }, items: ACCENT_NAMES.map((accent) => ["", { accent }]) },
      ],
      tokens: [["menuChip.minHeight", 32], ["menuChip.radius", "capsule"], ["menuChip.padding", "iOS 12 / 12, Android 10 / 8 (no chevron 10 / 12)"], ["menuChip.spacing", 6], ["menuChip.iconSize", "iOS 14, Android 16"], ["menuChip.badgeSize", "18, letter 10, emoji 12.5"], ["menuChip.fill", "iOS text-strong 0.08, Android surface-raised-base"], ["menuChip.selected", "interactive 0.14, border iOS 0.30, Android 0.32"], ["menuChip.titleMaxWidth", "240, Android"], ["type", "iOS 13 semibold, Android 14 semibold"]],
      spec: "## Intent\nA capsule in a filter row that shows the current choice and opens a menu, turns one option on and off, or is one option of a single choice.\n\n## Public API\n- `variant`: menu, toggle, or choice.\n- `title`, `leading` (none, icon, or a letter or emoji badge), `selected`, `enabled`, and an accessibility label.\n\n## Behavior\n- Menu ends with a chevron, and `selected` marks a choice other than the default.\n- Toggle has no chevron, and `selected` means on.\n- Choice has no chevron, and `selected` is the chosen one of its row.\n- All draw `selected` with the interactive tint.",
      source: { ios: "Components/Input/OpenCodeMenuChip.swift", android: "ui/components/input/OpenCodeMenuChip.kt" }, render: menuChip,
      mount: (stage, ctx) => once(stage, "[data-chip]:not([disabled])", (el) => el.addEventListener("click", () => {
        if (el.dataset.chip === "toggle") { el.classList.toggle("sel"); return; }
        if (el.dataset.chip === "choice") { (el.closest(".fl, .c-crows-in") ?? el.parentElement).querySelectorAll(".c-chip.choice").forEach((x) => x.classList.toggle("sel", x === el)); return; }
        const title = el.querySelector(".c-chip-t"), opts = ["All projects", "acme-invoices", "billing-service"];
        popMenu(el, opts.map((o, i) => ({ title: o, icon: o === title.textContent ? "check" : null, pick: () => {
          const next = document.createElement("span");
          next.innerHTML = i ? Kit.badge({ glyph: o[0].toUpperCase(), accent: i === 1 ? "cyan" : "violet", size: "chip" }, ctx) : I("widgets", isAndroid(ctx) ? 16 : 14);
          if (el.firstElementChild !== title) el.firstElementChild.replaceWith(next.firstElementChild);
          title.textContent = o; el.classList.toggle("sel", i !== 0);
        } })));
      })) },

    { id: "chip-rows", align: "stretch",
      params: [sel("count", ["10", "4", "3"], "10", "chips"), sel("selected", ["0", "1", "2", "5", "8"], "0", "selected index")],
      states: [["Two rows", {}], ["Selected chip centered", { selected: "8" }], ["Four chips", { count: "4" }], ["One row", { count: "3" }]],
      sheet: [{ title: "Swipe sideways, tap to choose", kind: "stack", items: [["Ten chips, two rows of about equal width", {}], ["The selected chip scrolls into view", { selected: "8" }], ["Four chips", { count: "4" }], ["One row while it fits", { count: "3" }]] }],
      tokens: [["chipRows.rows", "up to 2"], ["chipRows.spacing", 8], ["chipRows.rowSpacing", 8], ["chipRows.contentPadding", 16], ["chipRows.reveal", "iOS easeInOut 250 ms, centered"], ["chip", "Menu Chip, choice"]],
      spec: "## Intent\nChoice chips, such as a project filter, in up to two rows that scroll sideways together.\n\n## Public API\n- `rows` (2 by default), the selected chip, and the chips as content.\n\n## Behavior\n- One row while it fits the width, more only when it does not.\n- Chips keep their order and split into runs of about equal width; on a tie the first row is longer.\n- The selected chip scrolls to the center when the rows appear and when the selection changes.",
      source: { ios: "Components/Chrome/OpenCodeChipRows.swift", android: "ui/components/input/OpenCodeChipRows.kt" }, render: chipRows,
      mount: (stage) => once(stage, "[data-crows]", (el) => { el.firstElementChild.style.marginLeft = ""; el.scrollLeft = +el.dataset.crows; el.addEventListener("click", (e) => { const c = e.target.closest(".c-chip"); if (!c) return; const v = el.getBoundingClientRect(), r = c.getBoundingClientRect(); el.scrollBy({ left: r.left + r.width / 2 - v.left - v.width / 2, behavior: "smooth" }); }); }) },

    { id: "choice-badge", doc: "choice-badge", align: "center",
      params: [sel("variant", ["standard", "glass"]), text("label", "Build"), bool("selected", true), bool("disabled"), bool("pressed"), bool("error", false, "what it names cannot be used as it is")],
      states: [["Standard", { selected: false }], ["Standard selected", { selected: true }], ["Standard disabled", { selected: false, disabled: true }], ["Standard error", { selected: false, error: true }], ["Glass", { variant: "glass", selected: false }], ["Glass selected", { variant: "glass", selected: true }], ["Glass pressed", { variant: "glass", selected: false, pressed: true }], ["Glass disabled", { variant: "glass", selected: false, disabled: true }], ["Glass error", { variant: "glass", selected: false, error: true }]],
      sheet: [
        { title: "Variant × state", kind: "matrix", base: { label: "Plan" }, rows: [["Standard", { variant: "standard" }], ["Glass", { variant: "glass" }]], cols: [["Off", { selected: false }], ["On", { selected: true }], ["Off, dis.", { selected: false, disabled: true }], ["On, dis.", { selected: true, disabled: true }]] },
        { title: "In a row, standard", kind: "flow", items: [["", { label: "Opus 5.5", selected: true }], ["", { label: "Sonnet 5.5", selected: false }], ["", { label: "Haiku 5.5", selected: false }]] },
        { title: "In a row, glass", kind: "flow", base: { variant: "glass" }, items: [["", { label: "Build", selected: true }], ["", { label: "Plan", selected: false }], ["", { label: "High", selected: false }]] },
        { title: "Error: the model is out of usage", kind: "flow", base: { variant: "glass", selected: false }, items: [["", { label: "Opus 5.5", error: true }], ["", { label: "Build" }], ["", { label: "High" }]] },
      ],
      tokens: [["choiceBadge.cornerRadius", 16], ["choiceBadge.error", "error outline 1, dot 6, gap 6"], ["choiceBadge.minHeight", "32, iOS"], ["choiceBadge.paddingHorizontal", 12], ["choiceBadge.paddingVertical", 8], ["choiceBadge.borderWidth", 1], ["choiceBadge.glass.cornerRadius", "capsule"], ["choiceBadge.glass.minHeight", 36], ["choiceBadge.glass.fill", "iOS 0.06 / 0.12, Android 0.08 / 0.14"], ["choiceBadge.glass.disabled", "iOS opacity 0.5"], ["type", "type.button"]],
      source: { ios: "Components/List/OpenCodeChoiceBadge.swift", android: "ui/components/list/OpenCodeChoiceBadge.kt" }, render: badge },

    { id: "tag", align: "center",
      params: [sel("size", ["regular", "small"]), sel("tone", ["neutral", "accent", "warning", "success"]), text("title", "Unofficial")],
      states: [["Regular", {}], ["Small", { size: "small", title: "git" }], ["Accent", { tone: "accent", title: "Recommended" }], ["Small accent", { size: "small", tone: "accent", title: "Recommended" }], ["Paused", { size: "small", tone: "warning", title: "Paused" }], ["Met", { size: "small", tone: "success", title: "Met" }]],
      sheet: [
        { title: "Tone × size", kind: "matrix", base: { title: "Beta" }, rows: [["Regular", { size: "regular" }], ["Small", { size: "small" }]], cols: [["Neutral", { tone: "neutral" }], ["Accent", { tone: "accent" }], ["Warning", { tone: "warning" }], ["Success", { tone: "success" }]] },
        { title: "Sample labels", kind: "rows", items: [["Standalone", { title: "Unofficial" }], ["Inline", { size: "small", title: "git" }], ["Choice", { tone: "accent", title: "Recommended" }], ["Paused goal", { size: "small", tone: "warning", title: "Paused" }], ["Met goal", { size: "small", tone: "success", title: "Met" }]] },
      ],
      tokens: [["tag.radius", "capsule"], ["tag.regular.padding", "10 × 5"], ["tag.small.padding", "6 × 1"], ["tag.fill.neutral", "surface-raised-base"], ["tag.fill.accent", "interactive 0.12"], ["tag.fill.warning", "warning 0.14, iOS"], ["tag.fill.success", "success 0.14, iOS"], ["type.regular", "iOS caption bold, Android labelSmall bold"], ["type.small", "iOS caption semibold, Android labelSmall semibold"]],
      spec: "## Intent\nA static capsule label for short metadata, such as Unofficial, git, or Recommended.\n\n## Public API\n- `title`, which must not be blank.\n- `size`: regular or small.\n- `tone`: neutral and accent on both platforms, plus warning and success on iOS.\n\n## Behavior\nTags are not interactive. The small size stays on one line beside a title.",
      source: { ios: "Components/Feedback/OpenCodeTag.swift", android: "ui/components/feedback/OpenCodeTag.kt" }, render: tag },

    { id: "segmented-control", align: "stretch", pad: true,
      params: [sel("sample", ["modes", "counts"]), sel("selection", ["system", "light", "dark", "running", "done"]), bool("unseen", true), bool("note", true), bool("disabled")],
      states: [["System", { selection: "system" }], ["Light", { selection: "light" }], ["Dark", { selection: "dark" }], ["With counts", { sample: "counts", selection: "running" }], ["Counts, second selected", { sample: "counts", selection: "done", unseen: false }], ["Disabled", { disabled: true }]],
      sheet: [
        { title: "Selection, tap to move", kind: "stack", inset: true, items: [["System", { selection: "system" }], ["Light", { selection: "light" }], ["Dark", { selection: "dark" }]] },
        { title: "Counts and an unseen mark", kind: "stack", inset: true, base: { sample: "counts" }, items: [["Running selected, Done has news", { selection: "running" }], ["Done selected", { selection: "done", unseen: false }]] },
        { title: "Disabled", kind: "stack", inset: true, base: { disabled: true }, items: [["Half opacity, ignores taps", {}]] },
      ],
      tokens: [["segmentedControl.height", 36], ["segmentedControl.inset", 3], ["segmentedControl.cornerRadius", 10], ["segmentedControl.thumbRadius", 7], ["segmentedControl.track", "text-strong 0.08"], ["segmentedControl.thumb", "background-base"], ["segmentedControl.shadow", "iOS black 0.08, radius 2, y 1; Android elevation 1"], ["segmentedControl.contentSpacing", 6], ["segmentedControl.count", "text-weak"], ["segmentedControl.unseenDot", "6, interactive"], ["segmentedControl.disabled", "opacity 0.5"], ["segmentedControl.animation", "180 ms"], ["type", "type.button, shrinks to 80%"]],
      spec: "## Intent\nA short exclusive choice drawn as equal-width segments in one track, such as the Appearance mode or Running and Done.\n\n## Public API\n- `options` (id, title, optional `count`, `unseen`), `selection`, `onSelect`, `enabled`.\n\n## Behavior\n- The raised thumb slides to the selected segment over 180 ms.\n- Tapping the selected segment does nothing.\n- `unseen` adds a dot after the count and reads as new.\n- A disabled control dims and ignores taps.",
      source: { ios: "Components/Input/OpenCodeSegmentedControl.swift", android: "ui/components/input/OpenCodeSegmentedControl.kt" }, render: segmented,
      mount: (stage) => once(stage, "[data-segctl]", (w) => {
        const track = w.querySelector(".c-segctl"), note = w.querySelector(".c-segctl-n");
        track.addEventListener("click", (e) => { const b = e.target.closest("[data-i]"); if (!b || b.classList.contains("sel")) return; track.querySelectorAll("[data-i]").forEach((x) => x.classList.toggle("sel", x === b)); track.style.setProperty("--i", b.dataset.i); if (note) note.textContent = MODES[+b.dataset.i][2]; b.querySelector(".c-unseen")?.remove(); });
      }) },
  ]);
})();
