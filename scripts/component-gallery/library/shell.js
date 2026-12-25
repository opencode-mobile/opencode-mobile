// The library's pages: style controls, navigation, foundations, component pages, compare and screens.
// The whole page is one style scope, so its own chrome restyles too. Selection lives in the URL hash.
(() => {
  const { catalog, icons, manifest, styles, components, screens, renderers, createContext, resolveSettings, settingRows, rendererKey, esc, SCALES, live } = window.DSLibrary;
  const root = document.getElementById("library"), systemDark = matchMedia("(prefers-color-scheme: dark)");
  const entry = (id) => catalog.components.find((c) => c.id === id);
  const MODES = ["light", "dark", "system"];
  const AREAS = [["foundations", "Foundations"], ["components", "Components"], ["compare", "Compare"], ["screens", "Screens"]];

  /* ---------- State ---------- */
  const TEXT_SIZES = ["100", "130", "160", "200"];
  const validPage = (p) => p === "screens-compare" || AREAS.some(([id]) => id === p) || !!entry(p) || (p?.startsWith("screen:") && screens.has(p.slice(7)));
  /** The hash is untrusted: anything that is not a known choice falls back. `bare` hides the chrome, for captures. */
  function readHash() {
    const h = new URLSearchParams(location.hash.slice(1)), pick = (key, ok, fallback) => (ok(h.get(key)) ? h.get(key) : fallback);
    const screen = pick("page", (p) => p?.startsWith("screen:"), "").slice(7) || pick("screen", (s) => screens.has(s), [...screens.keys()][0]);
    const style = styles.find((s) => s.id === h.get("style")) ?? styles.find((s) => s.id === manifest.default) ?? styles[0];
    return {
      page: pick("page", validPage, "components"), style: style.id,
      theme: pick("theme", (t) => style.themes.some((x) => x.id === t), style.themes[0].id),
      mode: pick("mode", (m) => MODES.includes(m), "system"),
      only: pick("only", (c) => components.has(c), ""), bare: h.get("bare") === "1",
      screen, view: pick("view", (v) => screens.get(screen)?.views?.includes(v), ""),
      dir: pick("dir", (d) => d === "rtl", "ltr"), text: pick("text", (t) => TEXT_SIZES.includes(t), "100"), full: h.get("full") === "1",
    };
  }
  let state = readHash();
  const hash = (change = {}) => { const s = { ...state, ...change }, h = { page: s.page, style: s.style, theme: s.theme, mode: s.mode }; if (s.only) h.only = s.only; if (s.bare) h.bare = "1"; if (s.page === "screens-compare") h.screen = s.screen; if (s.view) h.view = s.view; if (s.dir === "rtl") h.dir = "rtl"; if (s.text !== "100") h.text = s.text; if (s.full) h.full = "1"; return "#" + new URLSearchParams(h); };
  const link = (page, html, name = "") => `<a class="${name}" href="${esc(hash({ page, only: "", view: "" }))}"${state.page === page ? ' aria-current="page"' : ""}>${html}</a>`;
  const resolvedMode = () => (state.mode === "system" ? (systemDark.matches ? "dark" : "light") : state.mode);

  /* ---------- Shared page parts ---------- */
  const head = (title, summary, over = "") => `<header class="lib-head">${over ? `<span data-ds-text="overline">${esc(over)}</span>` : ""}<h1 data-ds-text="display">${esc(title)}</h1><p>${esc(summary)}</p></header>`;
  const block = (title, html, hint = "") => `<section class="lib-block"><h2 data-ds-text="heading">${esc(title)}</h2>${hint ? `<p class="lib-hint" data-ds-text="caption">${esc(hint)}</p>` : ""}${html}</section>`;
  const table = (headings, rows) => `<div class="lib-scroll"><table class="lib-table"><thead><tr>${headings.map((h) => `<th data-ds-text="labelSmall">${h}</th>`).join("")}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join("")}</tr>`).join("")}</tbody></table></div>`;
  const code = (s) => `<code data-ds-text="code">${esc(s)}</code>`;

  /* ---------- Specimens ---------- */
  /** Rows of specimens from the catalogue: one per variant axis, then one per state across `stateAxis`. */
  function specimensOf(id) {
    const c = entry(id), def = components.get(id), axes = Object.entries(c.variants);
    const rows = axes.map(([axis, values]) => ({ title: axis, items: values.map((v) => ({ label: v, props: { [axis]: v } })) }));
    const axis = def.stateAxis === undefined ? axes[0]?.[0] : def.stateAxis;
    const across = axis ? c.variants[axis].map((v) => ({ label: v, props: { [axis]: v } })) : [{ label: "", props: {} }];
    const states = c.states.length > 1 || !axes.length ? c.states : [];
    return [...rows, ...(def.extra ?? []), ...settingRows(id), ...states.map((s) => ({ title: `state: ${s}`, items: across.map((a) => ({ label: a.label || s, props: { ...a.props, state: s } })) }))];
  }
  /** One specimen with its caption, drawn with other `settings` than the style's when it has them. Inverse tones get the inverse surface they are meant for. */
  function specimen(ctx, id, { label, make, props = make?.(ctx), settings }) {
    const def = components.get(id), full = { ...def.sample, ...props };
    const own = settings && ctx.withSettings(id, settings);
    const wide = typeof def.wide === "function" ? def.wide(full) : def.wide;
    return `<figure class="lib-specimen" ${wide ? "data-wide" : ""}><div class="lib-specimen-body" ${full.tone === "inverse" ? "data-inverse" : ""}>${own ? own.scope(own.render(id, props)) : ctx.render(id, props)}</div>${label ? `<figcaption data-ds-text="caption">${esc(label)}</figcaption>` : ""}</figure>`;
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
  function componentPage(ctx, id) {
    const c = entry(id), group = catalog.groups.find((g) => g.id === c.group), built = components.has(id);
    const list = (items) => (items.length ? items.map(code).join(" ") : "None");
    const facts = table(["Contract", "Values"], [...Object.entries(c.variants).map(([k, v]) => [code(k), list(v)]), ["States", list(c.states)], ["Content", list(c.content)], ...(c.extends ? [["Extends", link(c.extends, esc(entry(c.extends).title))]] : [])]);
    const live = built
      ? specimensOf(id).map((r) => block(r.title, specimenRow(ctx, id, r.items))).join("")
      : `<div class="lib-planned"><b data-ds-text="heading">Planned</b><p>Wave ${c.wave}. The contract below is final; the web drawing is not built yet.</p></div>`;
    return head(c.title, c.summary, `${group.title} / wave ${c.wave}`) + live + block("Variants and states", facts) + block("Settings", settingsTable(ctx, id), `Resolved for ${ctx.style.name}`);
  }
  const componentIndex = () => head("Components", `${components.size} of ${catalog.components.length} built on the web.`) + catalog.groups.map((g) => block(g.title, `<div class="lib-cards">${catalog.components.filter((c) => c.group === g.id).map((c) => link(c.id, `<b data-ds-text="bodyStrong">${esc(c.title)}</b><span data-ds-text="caption">${esc(c.summary)}</span><small data-ds-text="labelSmall">Wave ${c.wave}${components.has(c.id) ? "" : " · Planned"}</small>`, "lib-card")).join("")}</div>`, g.hint)).join("");

  /* ---------- Foundations ---------- */
  function foundations(ctx) {
    const { style, colors } = ctx, steps = (type) => catalog.settingTypes[type];
    const tile = (demo, name, value) => `<div class="lib-token">${demo}<b data-ds-text="labelSmall">${esc(name)}</b><small data-ds-text="caption">${esc(value)}</small></div>`;
    const tiles = (html) => `<div class="lib-tokens">${html.join("")}</div>`;
    const e = style.motion;
    return head("Foundations", style.blurb, `${style.name} / ${ctx.theme.name} / ${ctx.mode}`)
      + block("Colour", tiles(steps("color").map((r) => tile(`<i class="lib-swatch" style="background:var(--ds-color-${r})"></i>`, r, colors[r]))))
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
  /** Every built component's `compare` items, or all specimens of one component. */
  function compareBlock(ctx) {
    const title = (id) => `<span class="lib-over" data-ds-text="caption">${esc(entry(id).title)}</span>`;
    if (state.only) return specimensOf(state.only).map((r) => `<span class="lib-over" data-ds-text="caption">${esc(r.title)}</span>${specimenRow(ctx, state.only, r.items)}`).join("");
    return catalog.components.filter((c) => components.get(c.id)?.compare).map((c) => title(c.id) + specimenRow(ctx, c.id, components.get(c.id).compare.map((props) => ({ label: "", props })))).join("");
  }
  /** How many children a compare column has: its name, its blurb, then a title and a row per block. Columns share these rows. */
  const comparedRows = () => 2 + 2 * (state.only ? specimensOf(state.only).length : catalog.components.filter((c) => components.get(c.id)?.compare).length);
  function comparePage(ctx) {
    const picker = `<label class="lib-pick">Show <select data-control="only"><option value="">Everything</option>${[...components.keys()].map((id) => `<option value="${id}" ${id === state.only ? "selected" : ""}>${esc(entry(id).title)}</option>`).join("")}</select></label>`;
    // The selected style keeps its selected theme; the others show their first.
    const columns = styles.map((s) => { const c = s.id === ctx.style.id ? ctx : createContext({ style: s.id, mode: ctx.mode }); return c.scope(`<h2 data-ds-text="title">${esc(s.name)}</h2><p data-ds-text="caption">${esc(s.blurb)}</p>${compareBlock(c)}`, "lib-column"); });
    return head("Compare", "The same components and the same code in every style.") + (state.bare ? "" : picker) + `<div class="lib-columns" style="--rows:${comparedRows()}">${columns.join("")}</div>`;
  }

  /* ---------- Screens ---------- */
  // `full` grows a screen to its whole length, for captures. A screen with an overlay stays one phone high.
  // The phone's own status bar, part of this gallery's frame and not of the library. It lies on the scaffold, under any overlay.
  const STATUS_BAR = '<div class="lib-status" aria-hidden="true"><span>9:41</span><svg viewBox="0 0 72 13"><path d="M0 8.5h3V12H0zM5 6h3v6H5zM10 3.5h3V12h-3zM15 1h3v11h-3z"/><path d="M32.5 12l-2.2-2.7a3.4 3.4 0 0 1 4.4 0zM28.7 7.4a6 6 0 0 1 7.6 0l1.3-1.6a8 8 0 0 0-10.2 0zM26.1 4.2a10.1 10.1 0 0 1 12.8 0l1.3-1.6a12.2 12.2 0 0 0-15.4 0z"/><rect x="46.5" y=".5" width="22" height="12" rx="3.5" class="lib-status-case"/><rect x="48.5" y="2.5" width="18" height="8" rx="1.8"/><path d="M70 4.5v4a2.2 2.2 0 0 0 0-4z"/></svg></div>';
  /** The screens on this page in drawing order, so paint() can bring each to life with its own context. */
  let frames = [];
  const drawScreen = (ctx, s) => { frames.push({ ctx, on: s.fixed ? {} : s.on }); return s.render(ctx, state.view); };
  const phone = (ctx, s) => `<div class="lib-phone"${state.full && !s.fixed ? " data-full" : ""}>${drawScreen(ctx, s)}</div>`;
  const options = (list, chosen) => list.map(([value, label]) => `<option value="${esc(value)}" ${value === chosen ? "selected" : ""}>${esc(label)}</option>`).join("");
  const viewPicker = (s) => (s.views && !state.bare ? `<label class="lib-pick">Overlay <select data-control="view">${options(s.views.map((v) => [v, entry(v).title]), state.view || s.views[0])}</select></label>` : "");
  /** One screen in every style. The selected style keeps its theme; the others show their first. */
  function screensCompare(ctx) {
    const s = screens.get(state.screen);
    const picker = state.bare ? "" : `<div class="lib-picks"><label class="lib-pick">Screen <select data-control="screen">${SCREEN_GROUPS.map(([id, title]) => `<optgroup label="${title}">${options(grouped(id).map((x) => [x.id, x.title]), s.id)}</optgroup>`).join("")}</select></label>${viewPicker(s)}</div>`;
    return head(`Compare: ${s.title}`, `${s.summary} The same code in every style.`, "Screens") + picker
      + `<div class="lib-phone-row">${styles.map((x) => { const c = x.id === ctx.style.id ? ctx : createContext({ style: x.id, mode: ctx.mode }); return c.scope(`<h2 data-ds-text="title">${esc(x.name)}</h2>${phone(c, s)}`, "lib-phone-column"); }).join("")}</div>`;
  }
  const SCREEN_GROUPS = [["", "Sample screens", "One invented app, for judging a style on whole pages."], ["reference", "Reference screens", "Each follows the layout of a real app's screen, with sample text of our own."]];
  const grouped = (group) => [...screens.values()].filter((s) => (s.group ?? "") === group);
  const screensPage = (ctx) => head("Screens", "Composed only from library components.") + SCREEN_GROUPS.map(([id, title, hint]) => block(title, phones(ctx, grouped(id)), hint)).join("");
  const phones = (ctx, list) => `<div class="lib-phones">${list.map((s) => `<figure>${phone(ctx, s)}<figcaption>${link(`screen:${s.id}`, esc(s.title))} <a href="${esc(hash({ page: "screens-compare", screen: s.id, view: "" }))}">Compare styles</a></figcaption></figure>`).join("")}</div>`;
  const screenPage = (ctx, s) => (state.bare ? drawScreen(ctx, s) : head(s.title, s.summary, "Screen") + `<div class="lib-picks">${viewPicker(s)}<a href="${esc(hash({ page: "screens-compare", screen: s.id }))}">Compare styles</a></div>` + phone(ctx, s));

  /* ---------- Frame ---------- */
  function page(ctx) {
    const p = state.page;
    if (p === "foundations") return foundations(ctx);
    if (p === "components") return componentIndex();
    if (p === "compare") return comparePage(ctx);
    if (p === "screens") return screensPage(ctx);
    if (p === "screens-compare") return screensCompare(ctx);
    if (p.startsWith("screen:")) return screenPage(ctx, screens.get(p.slice(7)));
    return componentPage(ctx, p);
  }
  function controls(ctx) {
    const seg = (key, options) => `<div class="lib-seg" role="group" aria-label="${key}">${options.map(([v, l]) => `<button type="button" data-control="${key}" data-value="${v}" aria-pressed="${state[key] === v}">${esc(l)}</button>`).join("")}</div>`;
    const area = entry(state.page) ? "components" : state.page.startsWith("screen") ? "screens" : state.page;
    return `<header class="lib-bar"><nav aria-label="Areas"><a href="../index.html">← Gallery</a>${AREAS.map(([id, l]) => `<a href="${esc(hash({ page: id, only: "", view: "" }))}" ${id === area ? 'aria-current="page"' : ""}>${l}</a>`).join("")}</nav><div class="lib-controls">${seg("style", styles.map((s) => [s.id, s.name]))}<select data-control="theme" aria-label="Colour theme">${ctx.style.themes.map((t) => `<option value="${t.id}" ${t.id === state.theme ? "selected" : ""}>${esc(t.name)}</option>`).join("")}</select>${seg("mode", [["light", "Light"], ["dark", "Dark"], ["system", "System"]])}<select data-control="text" aria-label="Text size">${options(TEXT_SIZES.map((t) => [t, `Text ${t}%`]), state.text)}</select>${seg("dir", [["ltr", "LTR"], ["rtl", "RTL"]])}</div></header>`;
  }
  const sidebar = () => `<aside class="lib-side"><nav aria-label="Components">${catalog.groups.map((g) => `<h2 data-ds-text="labelSmall">${esc(g.title)}</h2>${catalog.components.filter((c) => c.group === g.id).map((c) => link(c.id, `${esc(c.title)}<small title="Wave ${c.wave}">${components.has(c.id) ? "" : "Planned "}${c.wave}</small>`, components.has(c.id) ? "" : "planned")).join("")}`).join("")}</nav></aside>`;

  /** Runs each component's own behaviour in `el`, itself included. */
  const attachAll = (el) => { for (const [id, def] of components) if (def.attach) [...(el.matches(`[data-ds="${id}"]`) ? [el] : []), ...el.querySelectorAll(`[data-ds="${id}"]`)].forEach((x) => def.attach(x)); };

  function paint() {
    const ctx = createContext({ style: state.style, theme: state.theme, mode: resolvedMode() });
    const withSide = !state.bare && (state.page === "components" || entry(state.page));
    const side = root.querySelector(".lib-side")?.scrollTop ?? 0, control = document.activeElement?.dataset?.control, value = document.activeElement?.dataset?.value;
    root.dir = state.dir;
    document.documentElement.style.background = ctx.colors.bg; // The canvas past the page's end, in place of white.
    document.documentElement.style.fontSize = `${state.text}%`; // Type is in rem, so this is the user's text size.
    frames = [];
    root.innerHTML = ctx.scope(`${state.bare ? "" : controls(ctx)}<div class="lib-body">${withSide ? sidebar() : ""}<main ${state.page.startsWith("screen:") && state.bare ? `class="lib-bare-screen"${state.full && !screens.get(state.page.slice(7)).fixed ? " data-full" : ""}` : ""}>${page(ctx)}</main></div>`, `lib ${state.bare ? "lib-bare" : ""}`);
    root.querySelectorAll(".screen > .ds-screenScaffold").forEach((el) => el.insertAdjacentHTML("afterend", STATUS_BAR));
    if (root.querySelector(".lib-side")) root.querySelector(".lib-side").scrollTop = side;
    // Repainting replaces the control the user is on, so give focus back.
    if (control) root.querySelector(`[data-control="${control}"]${value ? `[data-value="${value}"]` : ""}`)?.focus();
    // Behaviour a component needs after its HTML is in the page.
    attachAll(root);
    root.querySelectorAll(".screen").forEach((el, i) => live(el, { ...frames[i], attach: attachAll, leave: () => { location.hash = hash({ page: "screens", view: "" }); } }));
    window.DSLibraryPage = state.page; // capture-web.mjs checks it got the page it asked for
    document.title = `${entry(state.page)?.title ?? state.page} · Design system library`;
  }
  /** Change style, theme, mode or the compare filter in place, without a history entry. */
  function set(key, value) {
    state = { ...state, [key]: value };
    history.replaceState(null, "", hash());
    state = readHash();
    history.replaceState(null, "", hash());
    paint();
  }
  root.addEventListener("click", (e) => { const b = e.target.closest("button[data-control]"); if (b) set(b.dataset.control, b.dataset.value); });
  root.addEventListener("change", (e) => { if (e.target.matches("select[data-control]")) set(e.target.dataset.control, e.target.value); });
  addEventListener("hashchange", () => { const before = state.page; state = readHash(); paint(); if (state.page !== before) scrollTo(0, 0); });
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
  paint();
})();
