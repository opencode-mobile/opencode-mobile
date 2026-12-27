// The library's pages: style controls, navigation, foundations, component pages, screens and compare. shared/design-system/playground.md
// says what they hold and how they behave; the native playgrounds follow the same.
// The whole page is one style scope, so its own chrome restyles too. Selection lives in the URL hash.
(() => {
  const { catalog, icons, manifest, styles, components, screens, renderers, createContext, resolveSettings, settingRows, rendererKey, esc, SCALES, live, keep, focus, mix, contrast, ratioText, findComponents, firstPair, choosePair, pageKey, carryOver, PAIR, parts } = window.DSLibrary;
  const root = document.getElementById("library"), systemDark = matchMedia("(prefers-color-scheme: dark)");
  const entry = (id) => catalog.components.find((c) => c.id === id);
  const MODES = ["light", "dark", "system"];
  const AREAS = [["foundations", "Foundations"], ["components", "Components"], ["screens", "Screens"], ["compare", "Compare"]];

  /* ---------- State ---------- */
  /** Window widths at which the pages change: the phone gets a column of controls beside it, Compare gets a column for every style. */
  const BESIDE = 900, COLUMNS = 700;
  /** The forms of a screen: a phone, and a window that has room for a side and two panes. */
  const PHONE_ONLY = ["phone"], sizesOf = (id) => screens.get(id)?.sizes ?? PHONE_ONLY;
  const TEXT_SIZES = ["100", "130", "160", "200"];
  const validPage = (p) => p === "screens-compare" || AREAS.some(([id]) => id === p) || !!entry(p) || (p?.startsWith("screen:") && screens.has(p.slice(7)));
  /** The hash is untrusted: anything that is not a known choice falls back. `bare` hides the chrome, for captures. */
  function readHash() {
    const h = new URLSearchParams(location.hash.slice(1)), pick = (key, ok, fallback) => (ok(h.get(key)) ? h.get(key) : fallback);
    const screen = pick("page", (p) => p?.startsWith("screen:"), "").slice(7) || pick("screen", (s) => screens.has(s), [...screens.keys()][0]);
    const style = styles.find((s) => s.id === h.get("style")) ?? styles.find((s) => s.id === manifest.default) ?? styles[0];
    const known = (id) => styles.some((s) => s.id === id), first = firstPair(styles.map((s) => s.id), style.id), a = pick("a", known, first.a);
    const size = pick("size", (x) => sizesOf(screen).includes(x), sizesOf(screen)[0]);
    return {
      size, a, b: pick("b", (id) => known(id) && id !== a, firstPair(styles.map((s) => s.id), a).b), side: pick("side", (x) => x === "b", "a"),
      page: pick("page", validPage, "components"), style: style.id,
      theme: pick("theme", (t) => style.themes.some((x) => x.id === t), style.themes[0].id),
      mode: pick("mode", (m) => MODES.includes(m), "system"),
      only: pick("only", (c) => components.has(c), ""), bare: h.get("bare") === "1",
      screen, view: pick("view", (v) => screens.get(screen)?.views?.includes(v) || Boolean(screens.get(screen)?.overlays?.[v]), ""),
      dir: pick("dir", (d) => d === "rtl", "ltr"), text: pick("text", (t) => TEXT_SIZES.includes(t), "100"), full: h.get("full") === "1",
    };
  }
  let state = readHash();
  const hash = (change = {}) => { const s = { ...state, ...change }, h = { page: s.page, style: s.style, theme: s.theme, mode: s.mode }; if (s.only) h.only = s.only; if (s.bare) h.bare = "1"; if (s.page === "screens-compare") h.screen = s.screen; if (s.page === "compare" || s.page === "screens-compare") Object.assign(h, { a: s.a, b: s.b, side: s.side }); if (s.view) h.view = s.view; if (s.page.startsWith("screen") && s.size !== sizesOf(s.page === "screens-compare" ? s.screen : s.page.slice(7))[0]) h.size = s.size; if (s.dir === "rtl") h.dir = "rtl"; if (s.text !== "100") h.text = s.text; if (s.full) h.full = "1"; return "#" + new URLSearchParams(h); };
  const link = (page, html, name = "") => `<a class="${name}" href="${esc(hash({ page, only: "", view: "" }))}"${state.page === page ? ' aria-current="page"' : ""}>${html}</a>`;
  const resolvedMode = () => (state.mode === "system" ? (systemDark.matches ? "dark" : "light") : state.mode);

  /* ---------- What cannot be drawn ---------- */
  /** Says in place of one specimen, screen or page why it is not there. Everything round it is still drawn. */
  const broken = (what, error) => { console.error(`${what} could not be drawn`, error); return `<div class="lib-broken" role="alert"><b data-ds-text="bodyStrong">${esc(what)} could not be drawn</b><p data-ds-text="caption">${esc(error.message)}</p></div>`; };
  const guarded = (what, draw) => { try { return draw(); } catch (error) { return broken(what, error); } };

  /* ---------- Shared page parts ---------- */
  /** A page heading takes focus when the page opens. At a compact width it is smaller, so large text does not break it inside a word. */
  const h1 = (title) => `<h1 tabindex="-1" data-ds-text="${innerWidth < BESIDE ? "title" : "display"}">${esc(title)}</h1>`;
  const head = (title, summary, over = "") => `<header class="lib-head">${over ? `<span data-ds-text="overline">${esc(over)}</span>` : ""}${h1(title)}<p>${esc(summary)}</p></header>`;
  /** Whether this page is a phone with its controls beside it. */
  const beside = () => !state.bare && state.page.startsWith("screen:") && innerWidth >= BESIDE && !wide();
  /** Whether the screen on this page is drawn in its wide form. A window under BESIDE has no room for it and shows the phone form. */
  const wide = (id = state.page === "screens-compare" ? state.screen : state.page.slice(7)) => (state.page === "screens" ? sizesOf(id)[0] : state.size) === "wide" && (state.bare || innerWidth >= BESIDE);
  const block = (title, html, hint = "") => `<section class="lib-block">${title ? `<h2 data-ds-text="heading">${esc(title)}</h2>` : ""}${hint ? `<p class="lib-hint" data-ds-text="caption">${esc(hint)}</p>` : ""}${html}</section>`;
  const table = (headings, rows) => `<div class="lib-scroll"><table class="lib-table"><thead><tr>${headings.map((h) => `<th data-ds-text="labelSmall">${h}</th>`).join("")}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join("")}</tr>`).join("")}</tbody></table></div>`;
  const code = (s) => `<code data-ds-text="code">${esc(s)}</code>`;

  /* ---------- Specimens ---------- */
  /** A component's Variants: a block per axis, then its extra examples. Then its States, on the default variant. */
  function specimensOf(id) {
    const c = entry(id), axes = Object.entries(c.variants).map(([axis, values]) => ({ title: axis, items: values.map((v) => ({ label: v, props: { [axis]: v } })) }));
    return {
      variants: [...(axes.length ? axes : [{ title: "", items: [{ label: "default", props: {} }] }]), ...(components.get(id).extra ?? [])],
      states: [{ title: "", items: c.states.map((state) => ({ label: state, props: { state } })) }],
    };
  }
  /** One specimen with its caption, drawn with other `settings` than the style's when it has them. Inverse tones get the inverse surface they are meant for. */
  const specimen = (ctx, id, item) => { try { return drawSpecimen(ctx, id, item); } catch (error) { return `<figure class="lib-specimen" data-wide>${broken([entry(id).title, item.label].filter(Boolean).join(", "), error)}</figure>`; } };
  /** States that last only as long as a movement. A specimen of one is a picture: nothing in it takes focus or taps. */
  const FROZEN = ["dragging", "lifted", "pulling", "armed", "committed", "entering", "leaving"];
  function drawSpecimen(ctx, id, { label, make, props = make?.(ctx), settings }) {
    const def = components.get(id), full = window.DSLibrary.withSample(def, props);
    const own = settings && ctx.withSettings(id, settings);
    const wide = typeof def.wide === "function" ? def.wide(full) : def.wide;
    return `<figure class="lib-specimen" ${wide ? "data-wide" : ""}><div class="lib-specimen-body" ${FROZEN.includes(full.state) ? "inert " : ""}${full.tone === "inverse" ? "data-inverse" : ""}>${own ? own.scope(own.render(id, props)) : ctx.render(id, props)}</div>${label ? `<figcaption data-ds-text="caption">${esc(label)}</figcaption>` : ""}</figure>`;
  }
  const specimenRow = (ctx, id, items) => `<div class="lib-specimens">${items.map((i) => specimen(ctx, id, i)).join("")}</div>`;

  /* ---------- Component page ---------- */
  function tokenValue(ctx, { value, spec }) {
    if (!spec.type) return "";
    if (spec.type === "color") return `<i class="lib-dot" style="background:${ctx.colors[value]}"></i> ${ctx.colors[value]}`;
    if (spec.type === "text") { const t = ctx.style.typography[value]; return `${t.family} ${t.size}/${t.lineHeight}, ${t.weight}`; }
    if (spec.type === "elevation") { const e = ctx.style.elevation[value]; return e.opacity ? `${e.x} ${e.y} blur ${e.blur}, ${e.opacity}` : "no shadow"; }
    return `${ctx.style[SCALES[spec.type]][value]}`;
  }
  function settingsTable(ctx, id) {
    const rows = Object.entries(resolveSettings(ctx.style, id)).map(([key, s]) => [code(key), `<b>${esc(s.value)}</b>`, tokenValue(ctx, s), esc(s.from), esc(s.spec.type ? `${s.spec.type} step` : s.spec.options.join(", ")) + (s.spec.note ? `<br>${esc(s.spec.note)}` : "")]);
    const renderer = rendererKey(ctx.style, id);
    if (renderer) rows.push([code("renderer"), `<b>${esc(renderer)}</b>`, "", "style", renderers.has(renderer) ? "custom drawing" : "not on the web yet, default drawing used"]);
    return rows.length ? table(["Setting", "Value", "Resolves to", "From", "Accepts"], rows) : "<p>This component reads no settings of its own.</p>";
  }
  /** The three sections, a jump button for each and the way to Compare. */
  const PARTS = [["variants", "Variants"], ["states", "States"], ["settings", "Settings"]];
  const part = (id, title, html) => `<section class="lib-section" id="part-${id}"><h2 tabindex="-1" data-ds-text="title">${title}</h2>${html}</section>`;
  function componentPage(ctx, id) {
    const c = entry(id), title = head(c.title, c.summary, catalog.groups.find((g) => g.id === c.group).title);
    if (!components.has(id)) {
      const list = (items) => (items.length ? items.map(code).join(" ") : "None");
      return title + `<div class="lib-planned"><b data-ds-text="heading">Planned</b><p>Not drawn yet. This is what it will take.</p></div>`
        + table(["Takes", "Values"], [...Object.entries(c.variants).map(([k, v]) => [code(k), list(v)]), ["States", list(c.states)], ["Content", list(c.content)]]);
    }
    const jumps = state.bare ? "" : `<div class="lib-jumps"><nav aria-label="On this page">${PARTS.map(([p, l]) => `<button type="button" class="lib-chip" data-jump="${p}">${l}</button>`).join("")}</nav><a class="lib-chip" href="${esc(hash({ page: "compare", only: id }))}">Compare</a></div>`;
    const { variants, states } = specimensOf(id), rows = (list) => list.map((r) => block(r.title, specimenRow(ctx, id, r.items))).join("");
    return title + jumps + part("variants", "Variants", rows(variants)) + part("states", "States", rows(states))
      + part("settings", "Settings", settingsTable(ctx, id) + `<div class="lib-values">${rows(settingRows(id))}</div>`);
  }
  const built = (group) => catalog.components.filter((c) => c.group === group && components.has(c.id));
  const card = (c) => link(c.id, `<b data-ds-text="bodyStrong">${esc(c.title)}</b><span data-ds-text="caption">${esc(c.summary)}</span>`, "lib-card");
  function componentIndex(ctx) {
    const planned = catalog.components.filter((c) => !components.has(c.id));
    return head("Components", `${components.size} built on the web.`)
      + `<div class="lib-find">${ctx.render("searchField", { state: "empty", placeholder: "Search components", accessibilityLabel: "Search components" })}</div>`
      + catalog.groups.filter((g) => built(g.id).length).map((g) => block(g.title, `<div class="lib-cards">${built(g.id).map(card).join("")}</div>`)).join("")
      + `<p class="lib-none" role="status" hidden>No components match</p>`
      + (planned.length ? `<details class="lib-plans"><summary data-ds-text="heading">Planned (${planned.length})</summary><div class="lib-cards">${planned.map(card).join("")}</div></details>` : "");
  }
  /** Shows the cards that match, and hides groups that have none. */
  function filterIndex(query) {
    const found = new Set(findComponents(query));
    for (const group of root.querySelectorAll(".lib-block")) {
      for (const a of group.querySelectorAll(".lib-card")) a.hidden = !found.has(new URLSearchParams(a.hash.slice(1)).get("page"));
      group.hidden = !group.querySelector(".lib-card:not([hidden])");
    }
    root.querySelector(".lib-none").hidden = found.size > 0;
    const plans = root.querySelector(".lib-plans");
    if (plans) plans.hidden = !!query.trim();
  }

  /* ---------- Foundations ---------- */
  const TEXT_ROLES = ["text", "textMuted", "textSubtle", "accentText"];
  function foundations(ctx) {
    const { style, colors } = ctx, steps = (type) => catalog.settingTypes[type];
    const tile = (demo, name, value) => `<div class="lib-token">${demo}<b data-ds-text="labelSmall">${esc(name)}</b><small data-ds-text="caption">${esc(value)}</small></div>`;
    const tiles = (html) => `<div class="lib-tokens">${html.join("")}</div>`;
    const e = style.motion;
    return head("Foundations", style.blurb, `${style.name} / ${ctx.theme.name} / ${ctx.mode}`)
      + block("Colour", tiles(steps("color").map((r) => tile(`<i class="lib-swatch" style="background:var(--ds-color-${r})"></i>`, r, colors[r].toUpperCase() + (TEXT_ROLES.includes(r) ? `\n${ratioText(contrast(colors[r], colors.bg))} on bg` : "")))), "Text roles show their contrast against the page, bg.")
      + block("Typography", `<div class="lib-types">${steps("text").map((r) => { const t = style.typography[r]; return `<div>${ctx.render("text", { role: r, text: "Pack light, leave early" })}<small data-ds-text="caption">${r} · ${t.family} ${t.size}/${t.lineHeight} · ${t.weight}${t.case === "upper" ? " · upper" : ""}</small></div>`; }).join("")}</div>`)
      + block("Shape", tiles(steps("radius").map((s) => tile(`<i class="lib-shape" style="border-radius:var(--ds-radius-${s})"></i>`, s, style.shape[s]))))
      + block("Elevation", tiles(steps("elevation").map((s) => { const l = style.elevation[s]; return tile(`<i class="lib-raise" style="box-shadow:var(--ds-elevation-${s})"></i>`, s, `${l.x} ${l.y} blur ${l.blur}`); })))
      + block("Stroke", tiles(steps("stroke").map((s) => tile(`<i class="lib-line" style="border-top-width:var(--ds-stroke-${s})"></i>`, s, style.stroke[s]))))
      + block("Spacing", `<div class="lib-bars">${steps("space").map((s) => `<div><b data-ds-text="labelSmall">${s}</b><i style="width:var(--ds-space-${s})"></i><small data-ds-text="caption">${style.spacing[s]}</small></div>`).join("")}</div>`)
      + block("Size", `<div class="lib-bars">${steps("size").map((s) => `<div><b data-ds-text="labelSmall">${s}</b><i style="width:var(--ds-size-${s})"></i><small data-ds-text="caption">${style.size[s]}</small></div>`).join("")}</div>`)
      + block("Icons", tiles(icons.glyphs.map((g) => `<div class="lib-token lib-glyph">${ctx.icon(g.id, "large")}<small data-ds-text="caption">${esc(g.id)}</small></div>`)), `${icons.glyphs.length} glyphs, stroke ${style.icon.strokeWidth}`)
      + block("Motion", `<div class="lib-motion">${["quick", "standard", "slow"].map((s) => `<div><b data-ds-text="labelSmall">${s} · ${e[s]} ms</b><span><i style="transition-duration:var(--ds-motion-${s})"></i></span></div>`).join("")}</div>`, `Easing ${e.easing.join(", ")}. Hover over a track to play it.`)
      + block("Press", specimenRow(ctx, "button", [{ label: "try it", props: { label: "Press me" } }, { label: "held", props: { label: "Press me", state: "pressed" } }, { label: "try it", props: { label: "Press me", emphasis: "secondary" } }, { label: "focus", props: { label: "Press me", emphasis: "secondary", state: "focused" } }]), `${style.state.press}, overlay ${style.state.pressedOverlay}, scale ${e.pressScale}`);
  }

  /* ---------- Compare ---------- */
  /** The ten parts of Overview, the same on every platform. */
  const overview = (ctx) => [
    ctx.stack([ctx.render("button", { label: "Continue" }), ctx.render("button", { label: "Cancel", emphasis: "secondary" })], { axis: "row", gap: "sm" }),
    ctx.render("formField", { label: "Email", helper: "", input: ctx.render("textInput", { kind: "email", state: "filled", value: "robin@example.com" }) }),
    ctx.render("searchField", { state: "empty", placeholder: "Search routes" }),
    ctx.stack([ctx.render("switch", { state: "on" }), ctx.render("checkbox", { state: "checked", label: "", accessibilityLabel: "Checkbox" }), ctx.render("radioGroup", { state: "selected", options: [""], accessibilityLabel: "Radio" })], { axis: "row", gap: "lg" }),
    ctx.render("chips", { selection: "single", layout: "wrap", selected: [0], items: ["All", "Nearby", "Saved"].map((label) => ({ label })) }),
    ctx.render("segmentedControl", { width: "fill", selected: 1, segments: ["Day", "Week", "Month"].map((label) => ({ label })) }),
    ctx.render("listGroup", { header: "", footer: "", rows: [{ title: "Harbour and back", subtitle: "4.2 km · 52 min", lines: "two", trailing: "chevron" }, { title: "Notifications", trailing: "control", trailingContent: ctx.render("switch", { state: "on", accessibilityLabel: "Notifications" }) }] }),
    ctx.render("card", { title: "Morning loop", body: "A flat walk along the river.", actions: [{ label: "Start" }] }),
    ctx.stack([["neutral", "Draft"], ["success", "Done"], ["danger", "Late"]].map(([tone, label]) => ctx.render("tag", { tone, label })), { axis: "row", gap: "xs" }),
    ctx.render("snackbar", { tone: "neutral", message: "Route saved", action: "button", actionLabel: "Undo" }),
  ];
  /** What a column shows, one HTML string per row. Columns share the rows, so the same part is at the same height in every style. */
  function comparedParts(ctx) {
    if (!state.only) return overview(ctx).map((html) => `<div class="lib-part">${html}</div>`);
    const { variants, states } = specimensOf(state.only), heading = (t) => `<h3 data-ds-text="heading">${t}</h3>`;
    const rows = (list) => list.map((r) => `<div class="lib-part">${r.title ? `<span class="lib-over" data-ds-text="caption">${esc(r.title)}</span>` : ""}${specimenRow(ctx, state.only, r.items)}</div>`);
    return [heading("Variants"), ...rows(variants), heading("States"), ...rows(states)];
  }
  const options = (list, chosen) => list.map(([value, label]) => `<option value="${esc(value)}" ${value === chosen ? "selected" : ""}>${esc(label)}</option>`).join("");
  const segments = (key, list, chosen, label = key) => `<div class="lib-seg" role="group" aria-label="${esc(label)}">${list.map(([v, l]) => `<button type="button" data-control="${key}" data-value="${v}" aria-pressed="${chosen === v}">${esc(l)}</button>`).join("")}</div>`;
  /** Whether a comparison shows one of two styles, A and B, in place of all of them side by side. */
  const paired = () => (state.page === "compare" && innerWidth < COLUMNS) || (state.page === "screens-compare" && innerWidth < BESIDE);
  /** The style a comparison is read in: the side shown, or the current style's column. */
  const shownStyle = () => (paired() ? state[state.side] : state.style);
  const compareHead = (picker) => `<header class="lib-head lib-compare-head"><h1 tabindex="-1" data-ds-text="title">Compare</h1>${picker}</header>`;
  /** The row that chooses A and B and which of them is drawn. */
  function pairRow() {
    const names = styles.map((s) => [s.id, s.name]), name = (id) => styles.find((s) => s.id === id).name;
    return state.bare ? "" : `<div class="lib-pair"><label>A <select data-control="a">${options(names, state.a)}</select></label><label>B <select data-control="b">${options(names, state.b)}</select></label>${segments("side", [["a", name(state.a)], ["b", name(state.b)]], state.side, "Style shown")}</div>`;
  }
  /** Marks what holds a style's own state, so keep.js can carry it from one layout to another. */
  const slot = (html, name) => html.replace("<div ", `<div data-slot="${name}" `);
  /** Another style draws in its first theme; the current one keeps the theme that is chosen. */
  const contextOf = (ctx, id) => (id === ctx.style.id ? ctx : createContext({ style: id, mode: ctx.mode }));
  function comparePage(ctx) {
    const picker = state.bare ? "" : `<label class="lib-pick">Show <select data-control="only"><option value="">Overview</option>${[...components.keys()].sort((x, y) => catalog.components.indexOf(entry(x)) - catalog.components.indexOf(entry(y))).map((id) => `<option value="${id}" ${id === state.only ? "selected" : ""}>${esc(entry(id).title)}</option>`).join("")}</select></label>`;
    if (paired()) {
      const c = contextOf(ctx, shownStyle());
      return compareHead(picker) + pairRow() + slot(c.scope(comparedParts(c).join(""), "lib-one"), c.style.id);
    }
    const columns = styles.map((s) => { const c = contextOf(ctx, s.id), parts = comparedParts(c); return { rows: parts.length, html: slot(c.scope(`<div class="lib-column-name"><b data-ds-text="heading">${esc(s.name)}</b><span data-ds-text="caption">${esc(c.theme.name)}</span></div>${parts.join("")}`, "lib-column"), s.id) }; });
    return compareHead(picker) + `<div class="lib-columns" tabindex="0" role="region" aria-label="Styles side by side" style="--rows:${columns[0].rows + 1}">${columns.map((c) => c.html).join("")}</div>`;
  }

  /* ---------- Screens ---------- */
  // `full` grows a screen to its whole length, for captures. A screen with an overlay stays one phone high.
  // The phone's own status bar, part of this gallery's frame and not of the library. It lies on the scaffold, under any overlay.
  const STATUS_BAR = '<div class="lib-status" aria-hidden="true"><span>9:41</span><svg viewBox="0 0 72 13"><path d="M0 8.5h3V12H0zM5 6h3v6H5zM10 3.5h3V12h-3zM15 1h3v11h-3z"/><path d="M32.5 12l-2.2-2.7a3.4 3.4 0 0 1 4.4 0zM28.7 7.4a6 6 0 0 1 7.6 0l1.3-1.6a8 8 0 0 0-10.2 0zM26.1 4.2a10.1 10.1 0 0 1 12.8 0l1.3-1.6a12.2 12.2 0 0 0-15.4 0z"/><rect x="46.5" y=".5" width="22" height="12" rx="3.5" class="lib-status-case"/><rect x="48.5" y="2.5" width="18" height="8" rx="1.8"/><path d="M70 4.5v4a2.2 2.2 0 0 0 0-4z"/></svg></div>';
  /** The screens on this page in drawing order, so paint() can bring each to life with its own context. */
  let frames = [];
  /** What people did on those screens beyond their controls: by style in a comparison, otherwise by screen. It outlives a repaint of the same page. */
  let memories = new Map();
  const drawScreen = (ctx, s) => {
    const name = state.page === "screens-compare" ? (paired() ? PAIR : ctx.style.id) : s.id;
    if (!memories.has(name)) memories.set(name, { state: {}, overlay: s.overlays?.[state.view] && state.view }); // A link may name an overlay that a tap would open.
    const memory = memories.get(name);
    try {
      const html = s.render(ctx, state.view, memory.state);
      frames.push({ ctx, memory, on: s.on, overlays: s.overlays, held: s.held, resume: s.resume });
      return html;
    } catch (error) { return broken(s.title, error); } // It has no `.screen`, so live() has nothing to bring to life.
  };
  const phone = (ctx, s, attrs = "") => `<div class="lib-phone"${wide(s.id) ? " data-wide" : ""}${attrs}${state.full && !s.fixed ? " data-full" : ""}>${drawScreen(ctx, s)}</div>`;
  /** The switch between the forms of a screen that has two, or why there is none here. */
  const sizePicker = (s) => (state.bare || !s.sizes ? "" : innerWidth < BESIDE ? '<p class="lib-hint" data-ds-text="caption">This is its phone form. The wide one needs a window at least 900 units wide.</p>' : `<div class="lib-control"><span>Size</span>${chips("size", [["phone", "Phone"], ["wide", "Wide"]], state.size, "Size")}</div>`);
  // Buttons, so choosing the overlay that was closed opens it again.
  const viewPicker = (s) => (s.views && !state.bare ? `<div class="lib-control"><span>Overlay</span>${chips("view", s.views.map((v) => [v, entry(v).title]), state.view || s.views[0])}</div>` : "");
  /** One screen in every style, or on a narrow window in A or B. The selected style keeps its theme; the others show their first. */
  function screensCompare(ctx) {
    const s = screens.get(state.screen);
    const choose = state.bare ? "" : `<label class="lib-pick">Screen <select data-control="screen">${SCREEN_GROUPS.map(([id, title]) => `<optgroup label="${title}">${options(grouped(id).map((x) => [x.id, x.title]), s.id)}</optgroup>`).join("")}</select></label>`;
    if (paired()) {
      const c = contextOf(ctx, shownStyle());
      return compareHead(choose) + viewPicker(s) + pairRow() + slot(c.scope(phone(c, s), "lib-one"), c.style.id);
    }
    const picker = choose && `<div class="lib-picks">${choose}${sizePicker(s)}${viewPicker(s)}</div>`;
    return head(`Compare: ${s.title}`, `${s.summary} The same code in every style.`, "Screens") + picker
      + `<div class="lib-phone-row">${styles.map((x) => { const c = contextOf(ctx, x.id); return slot(c.scope(`<h2 data-ds-text="title">${esc(x.name)}</h2>${phone(c, s)}`, "lib-phone-column"), x.id); }).join("")}</div>`;
  }
  const SCREEN_GROUPS = [["", "Sample screens", "One invented app, for judging a style on whole pages."], ["reference", "Reference screens", "Each follows the layout of a real app's screen, with sample text of our own."]];
  const grouped = (group) => [...screens.values()].filter((s) => (s.group ?? "") === group);
  const screensPage = (ctx) => head("Screens", "Composed only from library components.") + SCREEN_GROUPS.map(([id, title, hint]) => block(title, phones(ctx, grouped(id)), hint)).join("");
  /** Pictures of the screens: nothing in them takes focus or taps, and a tap on one opens its screen. */
  const phones = (ctx, list) => `<div class="lib-phones">${list.map((s) => `<figure>${phone(ctx, s, " inert")}<figcaption>${link(`screen:${s.id}`, esc(s.title))} <a href="${esc(hash({ page: "screens-compare", screen: s.id, view: "" }))}">Compare styles</a></figcaption></figure>`).join("")}</div>`;
  const compareLink = (s) => `<a class="lib-chip" href="${esc(hash({ page: "screens-compare", screen: s.id }))}">Compare styles</a>`;
  function screenPage(ctx, s) {
    if (state.bare) return drawScreen(ctx, s);
    if (!beside()) return `<header class="lib-head">${h1(s.title)}</header>` + (wide() ? `<div class="lib-picks">${sizePicker(s)}${viewPicker(s)}</div>` : sizePicker(s) + viewPicker(s)) + phone(ctx, s, ' data-slot="page"'); // The rest is in the Settings panel, so the phone starts high.
    return `<div class="lib-aside">${head(s.title, s.summary, "Screen")}${sizePicker(s)}${viewPicker(s)}${controls(ctx)}<div class="lib-picks">${resetButton(ctx)}${compareLink(s)}</div></div>${phone(ctx, s, ' data-slot="page"')}`;
  }

  /* ---------- Frame ---------- */
  function pageOf(ctx) {
    const p = state.page;
    if (p === "foundations") return foundations(ctx);
    if (p === "components") return componentIndex(ctx);
    if (p === "compare") return comparePage(ctx);
    if (p === "screens") return screensPage(ctx);
    if (p === "screens-compare") return screensCompare(ctx);
    if (p.startsWith("screen:")) return screenPage(ctx, screens.get(p.slice(7)));
    return componentPage(ctx, p);
  }
  const pageName = () => entry(state.page)?.title ?? screens.get(state.page.slice(7))?.title ?? "This page";
  const chips = (key, list, chosen, label = key) => `<div class="lib-chips" role="group" aria-label="${esc(label)}">${list.map(([v, l]) => `<button type="button" class="lib-chip" data-control="${key}" data-value="${v}" aria-pressed="${chosen === v}">${esc(l)}</button>`).join("")}</div>`;
  /** Style, theme and mode by name, then what only the web has: text size and direction. */
  function controls(ctx, more = "") {
    const control = (label, html) => `<div class="lib-control"><span>${label}</span>${html}</div>`, other = ctx.mode === "dark" ? "light" : "dark", name = ctx.mode === "dark" ? "Dark" : "Light";
    return `<div class="lib-controls" id="lib-controls">${control("Style", chips("style", styles.map((s) => [s.id, s.name]), state.style))}`
      + (ctx.style.themes.length > 1 ? control("Theme", `<select data-control="theme" aria-label="Theme">${options(ctx.style.themes.map((t) => [t.id, t.name]), state.theme)}</select>`) : "")
      + control("Mode", `<button type="button" class="lib-chip" data-control="mode" data-value="${other}" aria-label="Mode: ${name}. Switch to ${other}">${ctx.icon(ctx.mode === "dark" ? "moon" : "sun", "small")}${name}</button>`)
      + control("Text", `<select data-control="text" aria-label="Text size">${options(TEXT_SIZES.map((t) => [t, `${t}%`]), state.text)}</select><button type="button" class="lib-chip" data-control="dir" data-value="${state.dir === "rtl" ? "ltr" : "rtl"}" aria-pressed="${state.dir === "rtl"}" aria-label="Right to left">RTL</button>`) + (more ? `<div class="lib-control">${more}</div>` : "") + "</div>";
  }
  const resetButton = (ctx) => `<button type="button" class="lib-chip" data-control="reset">${ctx.icon("refresh", "small")}Reset</button>`;
  /** What stays at the top: the areas, and the controls or, where they do not fit on a line, the button that opens them. */
  function topOf(ctx) {
    const area = entry(state.page) ? "components" : state.page.startsWith("screen") ? "screens" : state.page;
    const nav = `<header class="lib-bar"><nav aria-label="Areas">${AREAS.map(([id, l]) => `<a href="${esc(hash({ page: id, only: "", view: "" }))}" ${id === area ? 'aria-current="page"' : ""}>${l}</a>`).join("")}<a href="../index.html">App gallery</a></nav></header>`;
    const onScreens = state.page !== "screens" && state.page.startsWith("screen"), one = screens.get(state.page.slice(7));
    if (beside()) return `<div class="lib-top">${nav}</div>`;
    return `<div class="lib-top">${nav}<div class="lib-tools"><button type="button" class="lib-chip lib-opener" data-panel aria-expanded="${panelOpen}" aria-controls="lib-controls">${ctx.icon("sliders", "small")}Settings</button><span class="lib-now" aria-hidden="true">${esc(ctx.style.name)} · ${ctx.mode === "dark" ? "Dark" : "Light"}</span>${controls(ctx, onScreens ? resetButton(ctx) + (one ? compareLink(one) : "") : "")}</div></div>`;
  }
  const sidebar = () => `<aside class="lib-side"><nav aria-label="Components">${catalog.groups.filter((g) => built(g.id).length).map((g) => `<h2 data-ds-text="labelSmall">${esc(g.title)}</h2>${built(g.id).map((c) => link(c.id, esc(c.title))).join("")}`).join("")}</nav></aside>`;

  /* ---------- Fitting the window ---------- */
  let panelOpen = false;
  const openPanel = (on) => { panelOpen = on; root.firstElementChild.classList.toggle("lib-open", on); root.querySelector("[data-panel]")?.setAttribute("aria-expanded", on); };
  const stuck = () => (root.firstElementChild?.classList.contains("lib-tight") ? root.querySelector(".lib-tools") : root.querySelector(".lib-top"))?.offsetHeight ?? 0;
  /** Everything at the top of the window that the page scrolls under. */
  const line = () => stuck() + (root.querySelector(".lib-jumps, .lib-pair")?.offsetHeight ?? 0);
  function fit() {
    const lib = root.firstElementChild, row = lib.querySelector(".lib-tools > .lib-controls");
    if (state.bare) return;
    lib.classList.remove("lib-tight", "lib-wrapped");
    lib.classList.toggle("lib-tight", !!row && (innerWidth < BESIDE || row.scrollWidth > row.clientWidth + 1));
    // The controls did not fit beside the areas and went on a line of their own.
    const tools = lib.querySelector(".lib-tools"), areas = lib.querySelector(".lib-bar");
    lib.classList.toggle("lib-wrapped", !lib.classList.contains("lib-tight") && !!tools && !!areas && tools.offsetTop >= areas.offsetTop + areas.offsetHeight - 1);
    if (!lib.classList.contains("lib-tight")) panelOpen = false;
    openPanel(panelOpen);
    const bar = stuck(), room = innerHeight - bar, tight = innerWidth < BESIDE;
    lib.style.setProperty("--bar", `${bar}px`);
    lib.style.setProperty("--ds-pinned-top", `${line()}px`);
    const columns = lib.querySelector(".lib-columns");
    columns?.style.setProperty("--ds-pinned-top", `${columns.querySelector(".lib-column-name").offsetHeight}px`);
    lib.style.setProperty("--jumps", `${root.querySelector(".lib-jumps")?.offsetHeight ?? 0}px`);
    // The whole phone fits under the bar: drawn smaller on a wide window, less tall on a phone.
    const PHONE = 874, FRAME = 16, around = beside() ? 32 : 72;
    lib.style.setProperty("--fit", tight ? 1 : Math.min(1, Math.max(0.4, (room - around) / (PHONE + FRAME))).toFixed(4));
    // A wide screen fits the window both ways, under its title.
    const WIDE = 1194, LOW = 834, side = lib.querySelector(".lib-page"), above = side.querySelector(":scope > .lib-head")?.offsetHeight ?? 0, picks = side.querySelector(":scope > .lib-picks")?.offsetHeight ?? 0;
    lib.style.setProperty("--fit-wide", Math.max(0.5, Math.min(1, (document.documentElement.clientWidth - 48) / (WIDE + FRAME), (room - above - picks - 56) / (LOW + FRAME))).toFixed(4));
    lib.style.setProperty("--phone", `${tight ? Math.max(420, Math.min(PHONE, room - FRAME - 16)) : PHONE}px`);
  }
  /** Marks the jump button of the section at the top of the page. */
  function markJump() {
    const buttons = [...root.querySelectorAll("[data-jump]")];
    if (!buttons.length) return;
    const from = line() + 24, atEnd = scrollY > 0 && scrollY + innerHeight >= document.documentElement.scrollHeight - 2;
    const now = atEnd ? buttons.at(-1) : buttons.findLast((b) => document.getElementById(`part-${b.dataset.jump}`).getBoundingClientRect().top <= from) ?? buttons[0];
    for (const b of buttons) b.toggleAttribute("aria-current", b === now);
  }
  /** The status strip over a wash shows the same wash, so the content scrolls away under it, and its text stays readable. */
  function washStatus(scaffold, strip, { colors }) {
    const wash = scaffold.querySelector(":scope > .ds-screenScaffold-wash");
    if (!wash) return;
    const content = scaffold.querySelector(".ds-screenScaffold-content"), colour = wash.style.getPropertyValue("--wash"), height = parseFloat(wash.style.height);
    const draw = () => {
      const top = content.scrollTop, under = mix(colour, colors.bg, Math.max(0, 1 - (top + 27) / height));
      strip.style.background = `linear-gradient(${colour}, transparent) 0 ${-top}px / 100% ${height}px no-repeat, ${colors.bg}`;
      strip.style.color = contrast(colors.text, under) >= contrast(colors.textInverse, under) ? colors.text : colors.textInverse;
    };
    draw();
    content.addEventListener("scroll", draw);
  }

  /** Runs each component's own behaviour in `el`, itself included. */
  const attachAll = (el) => { for (const [id, def] of components) if (def.attach) [...(el.matches(`[data-ds="${id}"]`) ? [el] : []), ...el.querySelectorAll(`[data-ds="${id}"]`)].forEach((x) => { try { def.attach(x); } catch (error) { reportError(error); } }); }; // One that fails leaves the others alive, and still counts as an error.

  /** What was done in each slot of the page, by its name. Two paints with the same key show the same page, so it stays, in any layout. */
  let kept = new Map();
  let painted, pair;
  const slots = () => { const main = root.querySelector(".lib-page"), own = [...root.querySelectorAll("[data-slot]")]; return (own.length ? own : [main]).map((el) => [el.dataset.slot ?? "page", el]); };
  /** What scrolls the page, the part of it that is read (the slot `name`, if there is one) and the line under what stays at the top. In columns the style names stay. */
  function reading(name) {
    const columns = root.querySelector(".lib-columns"), names = columns?.querySelector(".lib-column-name");
    const at = root.querySelector(`[data-slot="${name}"]`) ?? root.querySelector(".lib-page");
    return columns ? { scroller: columns, root: at, line: names.getBoundingClientRect().bottom } : { scroller: document.scrollingElement, root: at, line: line() };
  }
  const sideways = () => root.querySelector(".lib-columns, .lib-phone-row");
  /** Where the reader last scrolled the page to, as keep.js reads it. */
  let place, width = innerWidth, height = innerHeight;
  const readIn = () => pair ?? state.style;
  document.addEventListener("scroll", ({ target }) => { if (focus.settled() && innerWidth === width && innerHeight === height && (target === document || target.matches(".lib-columns"))) place = keep.readPage(reading(readIn())); }, { capture: true, passive: true });
  const paint = (how) => window.DSLibrary.focus.redrawing(() => draw(how));
  function draw({ fresh = false } = {}) {
    const ctx = createContext({ style: state.style, theme: state.theme, mode: resolvedMode() }), key = pageKey(state), same = !fresh && painted === key;
    const wasPair = same ? pair : undefined, nowPair = paired() ? shownStyle() : undefined;
    // The old page is still there, in its old layout. The style it was read in, or the one that is read next, says where the reader is.
    place = same ? place ?? keep.readPage(reading(wasPair ?? nowPair ?? state.style)) : undefined;
    focus.settle();
    const left = sideways()?.scrollLeft;
    if (same) {
      for (const was of kept.values()) was.focus = -1; // Focus is in one place, and not in a style that was put away.
      for (const [name, el] of slots()) kept.set(wasPair ? PAIR : name, keep.read(el));
      carryOver([kept, memories], wasPair, nowPair);
    } else { kept = new Map(); memories = new Map(); }
    if (painted !== key) panelOpen = panelOpen && painted?.split("|")[0] === state.page;
    painted = key;
    const side = root.querySelector(".lib-side")?.scrollTop ?? 0, tools = root.querySelector(".lib-tools > .lib-controls")?.scrollTop ?? 0;
    const active = document.activeElement?.dataset ?? {}, { control } = active, value = active.value, onOpener = "panel" in active;
    root.dir = state.dir;
    document.documentElement.style.background = ctx.colors.bg; // The canvas past the page's end, in place of white.
    document.documentElement.style.fontSize = `${state.text}%`; // Type is in rem, so this is the user's text size.
    frames = [];
    const phoneAlone = state.page.startsWith("screen:") && state.bare, kind = phoneAlone ? `lib-bare-screen${wide() ? " lib-bare-wide" : ""}` : state.page.startsWith("screen:") && wide() ? "lib-wide" : beside() ? "lib-beside" : state.page === "compare" || paired() ? "lib-compare" : "";
    root.innerHTML = ctx.scope(`${state.bare ? "" : topOf(ctx)}<div class="lib-body">${!state.bare && entry(state.page) ? sidebar() : ""}<main class="lib-page ${kind}"${phoneAlone && state.full && !screens.get(state.page.slice(7)).fixed ? " data-full" : ""}>${guarded(pageName(), () => pageOf(ctx))}</main></div>`, `lib ${state.bare ? "lib-bare" : ""}`);
    root.querySelectorAll(".screen > .ds-screenScaffold").forEach((el, i) => { el.insertAdjacentHTML("afterend", STATUS_BAR); washStatus(el, el.nextElementSibling, frames[i].ctx); });
    if (root.querySelector(".lib-side")) root.querySelector(".lib-side").scrollTop = side;
    fit();
    if (root.querySelector(".lib-tools > .lib-controls")) root.querySelector(".lib-tools > .lib-controls").scrollTop = tools;
    // Behaviour a component needs after its HTML is in the page.
    attachAll(root);
    root.querySelectorAll(".screen").forEach((el, i) => state.page === "screens" || live(el, { ...frames[i], alone: frames.length === 1, attach: attachAll, leave: () => { location.hash = hash({ page: "screens", view: "" }); } }));
    if (same) {
      for (const [name, el] of slots()) { const was = kept.get(nowPair ? PAIR : name); if (was) keep.write(el, was); }
      keep.writePage(reading(nowPair ?? wasPair ?? state.style), place);
      const row = sideways(), shown = row?.querySelector(`[data-slot="${wasPair}"]`);
      if (shown) row.scrollLeft += shown.getBoundingClientRect().left - row.getBoundingClientRect().left; // From one style to columns: its own column first.
      else if (row) row.scrollLeft = left ?? 0;
    }
    pair = nowPair;
    // Repainting replaces the control the user is on, so give focus back. The mode button now holds the other value.
    if (control) (root.querySelector(`[data-control="${control}"][data-value="${value}"]`) ?? root.querySelector(`[data-control="${control}"]`))?.focus({ preventScroll: true });
    if (onOpener) root.querySelector("[data-panel]")?.focus({ preventScroll: true });
    markJump();
    window.DSLibraryPage = state.page; // capture-web.mjs checks it got the page it asked for
    document.title = `${entry(state.page)?.title ?? (screens.get(state.page.slice(7)) ?? {}).title ?? AREAS.find(([id]) => id === state.page)?.[1] ?? "Compare"} · Design system library`;
  }
  /** Change style, theme, mode or what is compared in place, without a history entry. */
  function set(key, value) {
    if (key === "reset" || (key === "view" && value === (state.view || value))) { paint({ fresh: true }); if (key === "reset") return; }
    const pair = key === "a" || key === "b" ? choosePair(state, key, value) : key === "style" ? choosePair(state, "a", value) : {};
    state = { ...state, ...pair, [key]: value };
    history.replaceState(null, "", hash());
    state = readHash();
    history.replaceState(null, "", hash());
    paint();
  }
  root.addEventListener("click", (e) => {
    const b = e.target.closest("button[data-control], [data-panel], [data-jump]");
    if (panelOpen && !e.target.closest(".lib-tools")) openPanel(false);
    if (!b) return;
    if (b.matches("[data-panel]")) openPanel(!panelOpen);
    else if (b.dataset.jump) {
      const section = document.getElementById(`part-${b.dataset.jump}`);
      section.scrollIntoView({ block: "start" });
      section.querySelector("h2").focus({ preventScroll: true }); // The next Tab goes on from there.
    }
    else if (b.dataset.control === "reset" && panelOpen) { openPanel(false); set("reset"); root.querySelector("[data-panel]").focus({ preventScroll: true }); } // Shows what it did.
    else set(b.dataset.control, b.dataset.value);
  });
  // The open panel is on top of everything, so it hears keys first: Tab goes round it and its button, Escape closes it.
  document.addEventListener("keydown", (e) => {
    if (!panelOpen) return;
    if (e.key === "Tab") parts.trap(root.querySelector(".lib-tools"), e);
    if (e.key === "Escape") { e.preventDefault(); openPanel(false); root.querySelector("[data-panel]").focus({ preventScroll: true }); }
  }, { capture: true });
  root.addEventListener("focusin", (e) => { if (panelOpen && !e.target.closest(".lib-tools")) openPanel(false); });
  root.addEventListener("change", (e) => { if (e.target.matches("select[data-control]")) set(e.target.dataset.control, e.target.value); });
  root.addEventListener("input", (e) => { if (e.target.closest(".lib-find")) filterIndex(e.target.value); });
  addEventListener("scroll", markJump, { passive: true });
  addEventListener("hashchange", () => { const before = painted; state = readHash(); paint(); if (painted === before) return; scrollTo(0, 0); root.querySelector("h1")?.focus({ preventScroll: true }); });
  // Crossing a width changes what a page is made of; anything else only changes how it fits.
  const shapeNow = () => [innerWidth >= BESIDE, innerWidth < COLUMNS].join();
  let shape = shapeNow();
  addEventListener("resize", () => {
    const now = shapeNow(), bars = innerWidth === width && matchMedia("(pointer: coarse)").matches; // A phone's browser shows or hides its own bars while the reader scrolls.
    [width, height] = [innerWidth, innerHeight];
    if (now !== shape) { shape = now; paint(); return; }
    if (!bars) focus.settle();
    fit();
    if (bars) return;
    keep.restore(root);
    if (place) keep.writePage(reading(readIn()), place);
  });
  // A press shows on the innermost thing that has a pressed look, for at least SEEN ms so a quick tap is seen. The tap itself does not wait.
  // A scroll takes it off at once. The value tells presses apart, so an earlier one does not end a later one.
  const SEEN = 200;
  let presses = 0;
  document.addEventListener("pointerdown", (e) => {
    const el = e.button === 0 && (e.target.closest(".ds-hold, .ds-slider") ?? e.target.closest(".ds-press"));
    if (!el) return;
    const press = String(++presses), off = new AbortController();
    const shown = new Promise(requestAnimationFrame).then(() => performance.now());
    const end = (least) => {
      off.abort();
      shown.then((start) => setTimeout(() => { if (el.dataset.touched === press) el.removeAttribute("data-touched"); }, Math.max(0, start + least - performance.now())));
    };
    el.dataset.touched = press;
    document.addEventListener("pointerup", () => end(SEEN), { signal: off.signal });
    document.addEventListener("pointercancel", () => end(0), { signal: off.signal });
  });
  systemDark.addEventListener("change", () => { if (state.mode === "system") paint(); });
  document.fonts?.ready.then(() => fit());
  paint();
})();
