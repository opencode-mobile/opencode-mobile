// The library's pages: style controls, navigation, foundations, component pages, screens and compare. shared/design-system/playground.md
// says what they hold and how they behave; the native playgrounds follow the same.
// The page is the tool and has one look, shell.css. Only what is shown on a `ground` is in the selected style,
  // and only it takes the text size and the direction. Selection lives in the URL hash.
(() => {
  const { catalog, icons, manifest, styles, components, screens, renderers, createContext, fadeOut, looksOf, commonLooks, resolveSettings, settingRows, tokenValue, accepts, rendererKey, esc, SCALES, live, keep, focus, layers, mix, contrast, ratioText, findComponents, lessGlass, firstPair, choosePair, pageKey, groupsOf, countOf, stepStyle, pairUp, parts } = window.DSLibrary;
  const root = document.getElementById("library"), systemDark = matchMedia("(prefers-color-scheme: dark)");
  const entry = (id) => catalog.components.find((c) => c.id === id);
  const MODES = ["light", "dark", "system"];
  const AREAS = [["foundations", "Foundations"], ["components", "Components"], ["screens", "Screens"], ["compare", "Compare"]];
  const groups = groupsOf(window.DS_SPEC.screens, styles), groupOf = (screen) => groups.find((g) => g.screens.some((s) => s.id === screen)).id;

  /* ---------- State ---------- */
  /** Window widths at which the pages change: the phone gets a column of controls beside it, Compare gets both of its sides. */
  const BESIDE = 900, COLUMNS = 700;
  /** The forms of a screen: a phone, and a window that has room for a side and two panes. */
  const PHONE_ONLY = ["phone"], sizesOf = (id) => screens.get(id)?.sizes ?? PHONE_ONLY;
  const TEXT_SIZES = ["100", "130", "160", "200"];
  const validPage = (p) => p === "screens-compare" || AREAS.some(([id]) => id === p) || !!entry(p) || (p?.startsWith("screen:") && screens.has(p.slice(7)));
  /** The theme each style was last shown in, for as long as this tab is open. A style starts in its first. */
  const MEMORY = "ds-library-themes", themes = new Map();
  try { for (const [id, theme] of Object.entries(JSON.parse(sessionStorage.getItem(MEMORY)) ?? {})) themes.set(id, theme); } catch { /* No storage, or not ours: every style starts in its first theme. */ }
  const themeOf = (id) => { const own = styles.find((s) => s.id === id).themes; return (own.find((t) => t.id === themes.get(id)) ?? own[0]).id; };
  function remember(id, theme) { themes.set(id, theme); try { sessionStorage.setItem(MEMORY, JSON.stringify(Object.fromEntries(themes))); } catch { /* It lasts until the page is loaded again. */ } }
  /** The hash is untrusted: anything that is not a known choice falls back. `bare` hides the chrome, for captures. */
  function readHash() {
    const h = new URLSearchParams(location.hash.slice(1)), pick = (key, ok, fallback) => (ok(h.get(key)) ? h.get(key) : fallback);
    const screen = pick("page", (p) => p?.startsWith("screen:"), "").slice(7) || pick("screen", (s) => screens.has(s), [...screens.keys()][0]);
    // An address that names a group and no style opens in the style of the group.
    const style = styles.find((s) => s.id === h.get("style")) ?? styles.find((s) => s.id === h.get("group") && !h.has("style")) ?? styles.find((s) => s.id === manifest.default) ?? styles[0];
    const known = (id) => styles.some((s) => s.id === id), first = firstPair(styles.map((s) => s.id), style.id), a = pick("a", known, first.a);
    // An address without a theme means the style's last one; one with a theme the style does not have, its first.
    const theme = pick("theme", (t) => style.themes.some((x) => x.id === t), h.has("theme") ? style.themes[0].id : themeOf(style.id));
    remember(style.id, theme);
    const size = pick("size", (x) => sizesOf(screen).includes(x), sizesOf(screen)[0]);
    const page = pick("page", validPage, "components");
    return {
      group: page.startsWith("screen") && page !== "screens" ? groupOf(screen) : pick("group", (g) => groups.some((x) => x.id === g), "generic"),
      size, a, b: pick("b", (id) => known(id) && id !== a, firstPair(styles.map((s) => s.id), a).b), side: pick("side", (x) => x === "b", "a"),
      page, style: style.id,
      theme,
      mode: pick("mode", (m) => MODES.includes(m), "system"),
      only: pick("only", (c) => components.has(c), ""), bare: h.get("bare") === "1",
      screen, view: pick("view", (v) => screens.get(screen)?.views?.includes(v) || Boolean(screens.get(screen)?.overlays?.[v]), ""),
      dir: pick("dir", (d) => d === "rtl", "ltr"), text: pick("text", (t) => TEXT_SIZES.includes(t), "100"), full: h.get("full") === "1",
    };
  }
  let state = readHash();
  const hash = (change = {}) => { const s = { ...state, ...change }, h = { page: s.page, style: s.style, theme: s.theme, mode: s.mode }; if (s.group !== "generic") h.group = s.group; if (s.only) h.only = s.only; if (s.bare) h.bare = "1"; if (s.page === "screens-compare") h.screen = s.screen; if (s.page === "compare" || s.page === "screens-compare") Object.assign(h, { a: s.a, b: s.b, side: s.side }); if (s.view) h.view = s.view; if (s.page.startsWith("screen") && s.size !== sizesOf(s.page === "screens-compare" ? s.screen : s.page.slice(7))[0]) h.size = s.size; if (s.dir === "rtl") h.dir = "rtl"; if (s.text !== "100") h.text = s.text; if (s.full) h.full = "1"; return "#" + new URLSearchParams(h); };
  const link = (page, html, name = "") => `<a class="${name}" href="${esc(hash({ page, only: "", view: "" }))}"${state.page === page ? ' aria-current="page"' : ""}>${html}</a>`;
  const resolvedMode = () => (state.mode === "system" ? (systemDark.matches ? "dark" : "light") : state.mode);

  /* ---------- Grounds ---------- */
  // A page has a hundred of them, so the variables of a style, theme and mode are one rule each and not an attribute on every ground.
  const sheet = document.head.appendChild(document.createElement("style")), written = new Set();
  /** The attributes of a ground: an element in this style, with its own `bg`. Everything outside of one is the tool. */
  function ground(ctx, name = "") {
    const id = `${ctx.style.id}-${ctx.theme.id}-${ctx.mode}-${state.text}`;
    if (!written.has(id)) { written.add(id); sheet.append(`[data-ground="${id}"] { --ds-text-scale: ${state.text / 100}; ${Object.entries(ctx.vars).map(([key, value]) => `${key}: ${value}`).join("; ")} }\n`); }
    return `class="${`ds-root ${name}`.trim()}" data-ground="${id}" data-style="${ctx.style.id}" data-theme="${ctx.theme.id}" data-mode="${ctx.mode}" dir="${state.dir}"`;
  }
  /** The panel a group of specimens lies on. */
  const stage = (ctx, html, name = "") => `<div ${ground(ctx, `lib-stage ${name}`)}>${html}</div>`;

  /* ---------- What cannot be drawn ---------- */
  /** Says in place of one specimen, screen or page why it is not there. Everything round it is still drawn. */
  const broken = (what, error) => { console.error(`${what} could not be drawn`, error); return `<div class="lib-broken" role="alert"><b data-tool-text="strong">${esc(what)} could not be drawn</b><p data-tool-text="caption">${esc(error.message)}</p></div>`; };
  const guarded = (what, draw) => { try { return draw(); } catch (error) { return broken(what, error); } };

  /* ---------- Shared page parts ---------- */
  /** A page heading takes focus when the page opens. At a compact width it is smaller, so large text does not break it inside a word. */
  const h1 = (title) => `<h1 tabindex="-1" data-tool-text="${innerWidth < BESIDE ? "title" : "display"}">${esc(title)}</h1>`;
  const head = (title, summary, over = "") => `<header class="lib-head">${over ? `<span data-tool-text="label">${esc(over)}</span>` : ""}${h1(title)}<p>${esc(summary)}</p></header>`;
  /** Whether this page is a phone with its controls beside it. */
  const beside = () => !state.bare && state.page.startsWith("screen:") && innerWidth >= BESIDE && !wide();
  /** Whether the screen on this page is drawn in its wide form. A window under BESIDE has no room for it and shows the phone form. */
  const wide = (id = state.page === "screens-compare" ? state.screen : state.page.slice(7)) => (state.page === "screens" ? sizesOf(id)[0] : state.size) === "wide" && (state.bare || innerWidth >= BESIDE);
  const block = (title, html, hint = "", key = false) => `<section class="lib-block">${title ? `<h2 data-tool-text="${key ? "code" : "heading"}">${esc(title)}</h2>` : ""}${hint ? `<p class="lib-hint" data-tool-text="caption">${esc(hint)}</p>` : ""}${html}</section>`;
  const table = (headings, rows) => `<div class="lib-scroll"><table class="lib-table"><thead><tr>${headings.map((h) => `<th data-tool-text="label">${h}</th>`).join("")}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join("")}</tr>`).join("")}</tbody></table></div>`;
  const code = (s) => `<code data-tool-text="code">${esc(s)}</code>`;

  /* ---------- Specimens ---------- */
  /** A component's Variants: a block per axis, then its extra examples. Then its States, on the default variant. */
  function specimensOf(id) {
    const c = entry(id), shown = components.get(id).axes ?? {}, axes = Object.entries(c.variants).map(([axis, values]) => ({ title: axis, items: values.map((v) => ({ label: v, props: { ...shown[axis], [axis]: v } })) }));
    return {
      variants: [...(axes.length ? axes : [{ title: "", items: [{ label: "default", props: {} }] }]), ...(components.get(id).extra ?? [])],
      states: [{ title: "", items: c.states.map((state) => ({ label: state, props: { ...shown.state, state } })) }],
    };
  }
  /** One specimen with its caption, drawn with other `settings` than the style's when it has them. Inverse tones get the inverse surface they are meant for. */
  const specimen = (ctx, id, item) => { try { return drawSpecimen(ctx, id, item); } catch (error) { return `<figure class="lib-specimen" data-wide>${broken([entry(id).title, item.label].filter(Boolean).join(", "), error)}</figure>`; } };
  /** States that last only as long as a movement. A specimen of one is a picture: nothing in it takes focus or taps. */
  const FROZEN = ["dragging", "lifted", "pulling", "armed", "committed", "entering", "leaving"];
  function drawSpecimen(ctx, id, { label, make, props = make?.(ctx), settings, picture }) {
    const def = components.get(id), full = window.DSLibrary.withSample(def, props);
    const own = settings && ctx.withSettings(id, settings);
    const wide = typeof def.wide === "function" ? def.wide(full) : def.wide;
    const behind = overBackdrop(own ?? ctx, id, full), plain = own ? own.scope(own.render(id, props)) : ctx.render(id, props), drawn = picture ? components.get("pictureOverlay").parts.partOnPicture(ctx, plain) : plain;
    return `<figure class="lib-specimen" ${wide ? "data-wide" : ""}><div class="lib-specimen-body" ${behind ? "data-behind " : ""}${picture ? "data-picture " : ""}${FROZEN.includes(full.state) ? "inert " : ""}${full.tone === "inverse" ? "data-inverse" : ""}>${behind ? BEHIND : ""}${picture ? `<img class="lib-picture" src="${esc(window.DSLibrary.pictureUrl("sample:2"))}" alt="">` : ""}${(own ?? ctx).materialOf(id) === "glass" ? drawn.replace(EMPTY_PAGE, () => EMPTY_PAGE + BEHIND) : drawn}</div>${label ? `<figcaption data-tool-text="caption">${esc(label)}</figcaption>` : ""}</figure>`;
  }
  /** What lies behind a specimen that is asked to be glass. An overlay over a sample page has that page, and in a Top Bar the shapes lie on the bar. A Popover's page is empty, so it lies in there. */
  const BEHIND = `<div class="lib-behind" aria-hidden="true">${[100, 80, 60].map((width, i) => `<b style="inline-size:${width}%;margin-block-start:calc(var(--step) * ${i})"></b>`).join("")}<i></i><i></i></div>`;
  const EMPTY_PAGE = '<div class="ds-popover-stage">';
  const overBackdrop = (ctx, id, p) => ctx.materialOf(id) === "glass" && entry(id).group !== "overlays" && !p.framed && !p.trigger && p.placement !== "inline" && !FROZEN.includes(p.state);
  const specimenRow = (ctx, id, items) => `<div class="lib-specimens">${items.map((i) => specimen(ctx, id, i)).join("")}</div>`;

  /* ---------- Component page ---------- */
  /** What the row of a material says where this theme cannot have that glass, whatever the setting is. */
  const REFUSED = "Glass is not readable enough in this theme, so it is drawn solid.";
  const refusal = (ctx, id, key) => (["material", "actionMaterial"].includes(key) && ctx.refusesGlass(id) ? REFUSED : "");
  /** The looks this style defines, and the common ones it does not. playground.md, "Named looks". */
  function looksRow(ctx, id) {
    const common = commonLooks(id), looks = looksOf(ctx.style, id), missing = common.filter((name) => !looks.some(([known]) => known === name));
    if (!common.length) return [];
    const names = looks.map(([name, values]) => `<b>${esc(name)}</b>: ${esc(Object.entries(values).map(([key, value]) => `${key} ${value}`).join(", "))}`);
    return [[code("look"), names.join("<br>") || "No looks in this style", "", looks.length ? "style" : "", looks.length && missing.length ? `<small class="lib-refused" data-tool-text="caption">Not in this style: ${esc(missing.join(", "))}</small>` : ""]];
  }
  /** The default and then each look, in the variants its settings show in. */
  function lookRows(ctx, id) {
    const looks = looksOf(ctx.style, id), known = components.get(id).settings ?? [];
    const shows = (values) => {
      const emphases = new Set(Object.keys(values).map((key) => /^(primary|secondary|tertiary)(?=Fill|Color)/.exec(key)?.[1]).filter(Boolean));
      if (emphases.size) return [...emphases].map((emphasis) => ({ emphasis }));
      return [known.find((s) => s.key in values && s.props)?.props ?? {}];
    };
    const item = (look, props) => ({ label: [look ?? "default", props.emphasis].filter(Boolean).join(", "), props: { ...props, ...(look ? { look } : {}) }, picture: look === "onPicture" });
    const usual = new Map(looks.flatMap(([, values]) => shows(values)).map((props) => [JSON.stringify(props), item(undefined, props)]));
    return looks.length ? [{ title: "look", items: [...usual.values(), ...looks.flatMap(([look, values]) => shows(values).map((props) => item(look, props)))] }] : [];
  }
  function settingsTable(ctx, id) {
    const rows = looksRow(ctx, id).concat(Object.entries(resolveSettings(ctx.style, id)).map(([key, s]) => [code(key), `<b>${esc(s.value)}</b>`, typeof ctx.style.between?.[id]?.[key] === "number" ? `${ctx.style.between[id][key]}, between two steps` : tokenValue(ctx, s), esc(s.from), esc(accepts(s)) + (s.spec.note ? `<br>${esc(s.spec.note)}` : "") + (refusal(ctx, id, key) ? `<small class="lib-refused" data-tool-text="caption">${REFUSED}</small>` : "")]));
    const renderer = rendererKey(ctx.style, id);
    if (renderer) rows.push([code("renderer"), `<b>${esc(renderer)}</b>`, "", "style", renderers.has(renderer) ? "custom drawing" : "not on the web yet, default drawing used"]);
    return rows.length ? table(["Setting", "Value", "Resolves to", "From", "Accepts"], rows) : "<p>This component reads no settings of its own.</p>";
  }
  /** The three sections, a jump button for each and the way to Compare. */
  const PARTS = [["variants", "Variants"], ["states", "States"], ["settings", "Settings"]];
  const part = (id, title, html) => `<section class="lib-section" id="part-${id}"><h2 tabindex="-1" data-tool-text="heading">${title}</h2>${html}</section>`;
  function componentPage(ctx, id) {
    const c = entry(id), title = head(c.title, c.summary, catalog.groups.find((g) => g.id === c.group).title);
    if (!components.has(id)) {
      const list = (items) => (items.length ? items.map(code).join(" ") : "None");
      return title + `<div class="lib-planned"><b data-tool-text="heading">Planned</b><p>Not drawn yet. This is what it will take.</p></div>`
        + table(["Takes", "Values"], [...Object.entries(c.variants).map(([k, v]) => [code(k), list(v)]), ["States", list(c.states)], ["Content", list(c.content)]]);
    }
    const jumps = state.bare ? "" : `<div class="lib-jumps"><nav aria-label="On this page">${PARTS.map(([p, l]) => `<button type="button" class="lib-tab" data-jump="${p}">${l}</button>`).join("")}</nav><a class="lib-chip" href="${esc(hash({ page: "compare", only: id }))}">Compare</a></div>`;
    const { variants, states } = specimensOf(id), rows = (list) => list.map((r) => block(r.title, stage(ctx, specimenRow(ctx, id, r.items)), refusal(ctx, id, r.title.match(/^setting: (\w+)/)?.[1]), true)).join("");
    return title + jumps + part("variants", "Variants", rows(variants)) + part("states", "States", rows(states))
      + part("settings", "Settings", settingsTable(ctx, id) + `<div class="lib-values">${rows([...lookRows(ctx, id), ...settingRows(id)])}</div>`);
  }
  const built = (group) => catalog.components.filter((c) => c.group === group && components.has(c.id));
  const card = (c) => link(c.id, `<b data-tool-text="strong">${esc(c.title)}</b><span data-tool-text="caption">${esc(c.summary)}</span>`, "lib-card");
  function componentIndex(ctx) {
    const planned = catalog.components.filter((c) => !components.has(c.id));
    return head("Components", `${components.size} built on the web.`)
      + `<div class="lib-find">${ctx.icon("search", "small")}<input type="search" placeholder="Search components" aria-label="Search components" autocomplete="off" spellcheck="false"></div>`
      + catalog.groups.filter((g) => built(g.id).length).map((g) => block(g.title, `<div class="lib-cards">${built(g.id).map(card).join("")}</div>`)).join("")
      + `<p class="lib-none" role="status" hidden>No components match</p>`
      + (planned.length ? `<details class="lib-plans"><summary data-tool-text="heading">Planned (${planned.length})</summary><div class="lib-cards">${planned.map(card).join("")}</div></details>` : "");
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
  /** The themes of this style, each on its own `bg`, to choose from. A style with one has nothing to choose. */
  const themeBlock = (ctx) => (ctx.style.themes.length < 2 ? "" : block(`${ctx.style.name} themes`, `<div class="lib-themes" role="group" aria-label="${esc(ctx.style.name)} themes">${ctx.style.themes.map((t) => { const own = createContext({ style: ctx.style.id, theme: t.id, mode: ctx.mode }); return `<button type="button" data-control="theme" data-value="${t.id}" aria-pressed="${t.id === ctx.theme.id}"><span ${ground(own)}>${["text", "primary", "accent", "surfaceSunken"].map((r) => `<i style="background:${own.colors[r]}"></i>`).join("")}</span>${esc(t.name)}</button>`; }).join("")}</div>`));
  const TEXT_ROLES = ["text", "textMuted", "textSubtle", "accentText"];
  function foundations(ctx) {
    const { style, colors } = ctx, steps = (type) => catalog.settingTypes[type];
    const tile = (demo, name, value) => `<div class="lib-token">${demo}<b data-tool-text="label">${esc(name)}</b><small data-tool-text="caption">${esc(value)}</small></div>`;
    const tiles = (html) => stage(ctx, `<div class="lib-tokens">${html.join("")}</div>`), column = (name, html) => stage(ctx, `<div class="${name}">${html.join("")}</div>`);
    const e = style.motion;
    return head("Foundations", style.blurb, style.name) + themeBlock(ctx)
      + block("Colour", tiles(steps("color").map((r) => tile(`<i class="lib-swatch" style="background:linear-gradient(${colors[r]},${colors[r]}),${colors.bg}"></i>`, r, colors[r].toUpperCase() + (TEXT_ROLES.includes(r) ? `\n${ratioText(contrast(colors[r], colors.bg))} on bg` : "")))), "Text roles show their contrast against the page, bg.")
      + block("Typography", column("lib-types", steps("text").map((r) => { const t = style.typography[r]; return `<div>${ctx.render("text", { role: r, text: "Pack light, leave early" })}<small data-tool-text="caption">${r} · ${t.family} ${t.size}/${t.lineHeight} · ${t.weight}${t.case === "upper" ? " · upper" : ""}</small></div>`; })))
      + block("Shape", tiles(steps("radius").map((s) => tile(`<i class="lib-shape" style="border-radius:var(--ds-radius-${s})"></i>`, s, style.shape[s]))))
      + block("Elevation", tiles(steps("elevation").map((s) => { const l = style.elevation[s]; return tile(`<i class="lib-raise" style="box-shadow:var(--ds-elevation-${s})"></i>`, s, `${l.x} ${l.y} blur ${l.blur}`); })))
      + block("Stroke", tiles(steps("stroke").map((s) => tile(`<i class="lib-line" style="border-top-width:var(--ds-stroke-${s})"></i>`, s, style.stroke[s]))))
      + block("Spacing", column("lib-bars", steps("space").map((s) => `<div><b data-tool-text="label">${s}</b><i style="width:${style.spacing[s]}px"></i><small data-tool-text="caption">${style.spacing[s]}</small></div>`)))
      + block("Size", column("lib-bars", steps("size").map((s) => `<div><b data-tool-text="label">${s}</b><i style="width:${style.size[s]}px"></i><small data-tool-text="caption">${style.size[s]}</small></div>`)))
      + block("Icons", tiles(icons.glyphs.map((g) => `<div class="lib-token lib-glyph">${ctx.icon(g.id, "large")}<small data-tool-text="caption">${esc(g.id)}</small></div>`)), `${icons.glyphs.length} glyphs, stroke ${style.icon.strokeWidth}`)
      + block("Motion", column("lib-motion", ["quick", "standard", "slow"].map((s) => `<div><b data-tool-text="label">${s} · ${e[s]} ms</b><span><i style="transition-duration:var(--ds-motion-${s})"></i></span></div>`)), `Easing ${e.easing.join(", ")}. Hover over a track to play it.`)
      + block("Press", stage(ctx, specimenRow(ctx, "button", [{ label: "try it", props: { label: "Press me" } }, { label: "held", props: { label: "Press me", state: "pressed" } }, { label: "try it", props: { label: "Press me", emphasis: "secondary" } }, { label: "focus", props: { label: "Press me", emphasis: "secondary", state: "focused" } }])), `${style.state.press}, form ${style.state.pressForm ?? "platform"}, overlay ${style.state.pressedOverlay}, scale ${e.pressScale}`);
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
  /** What a side shows, one HTML string per row. The two share the rows, so the same part is at the same height in both. */
  function comparedParts(ctx) {
    if (!state.only) return overview(ctx).map((html) => `<div class="lib-part">${html}</div>`);
    const { variants, states } = specimensOf(state.only), heading = (t) => `<h3 data-tool-text="heading">${t}</h3>`;
    const rows = (list) => list.map((r) => `<div class="lib-part">${r.title ? `<span class="lib-over" data-tool-text="code">${esc(r.title)}</span>` : ""}${specimenRow(ctx, state.only, r.items)}</div>`);
    return [heading("Variants"), ...rows(variants), heading("States"), ...rows(states)];
  }
  const options = (list, chosen) => list.map(([value, label]) => `<option value="${esc(value)}" ${value === chosen ? "selected" : ""}>${esc(label)}</option>`).join("");
  /** A menu in the tool's look. `more` is what else the select needs to say. */
  const select = (key, inner, label = "", more = "", name = "") => `<span class="lib-select ${name}"><select data-control="${key}"${label ? ` aria-label="${esc(label)}"` : ""} ${more}>${inner}</select>${toolIcon("chevronDown")}</span>`;
  const plain = createContext({}), toolIcon = (id) => plain.icon(id, "small");
  const segments = (key, list, chosen, label = key, inside = "") => `<div class="lib-seg" role="group" aria-label="${esc(label)}">${list.map(([v, l]) => { const button = `<button type="button" data-control="${key}" data-value="${v}" aria-pressed="${chosen === v}">${esc(l)}</button>`; return chosen === v ? `<span class="lib-on">${button}${inside}</span>` : button; }).join("")}</div>`;
  /** The menu of a style's themes. It is only ever drawn on that style: in its pill, or over its side of a comparison. Nothing for a style with one. */
  const themeMenu = (style, key) => (style.themes.length < 2 ? "" : select(key, options(style.themes.map((t) => [t.id, t.name]), themeOf(style.id)), `${style.name} theme`, `data-of="${style.id}"`));
  const themeInPill = (style, key) => (style.themes.length < 2 ? "" : `<span class="lib-theme"><span aria-hidden="true">${esc(style.name)} theme</span>${themeMenu(style, key)}</span>`);
  /** Whether a comparison has room for one of A and B only, in place of both side by side. */
  const paired = () => (state.page === "compare" && innerWidth < COLUMNS) || (state.page === "screens-compare" && innerWidth < BESIDE);
  const comparing = () => state.page === "compare" || state.page === "screens-compare";
  /** The sides that are drawn. */
  const shown = () => (paired() ? [state.side] : ["a", "b"]);
  const styleOf = (id) => styles.find((s) => s.id === id), names = styles.map((s) => [s.id, s.name]);
  const compareHead = (picker) => (state.bare ? "" : `<header class="lib-head lib-compare-head"><h1 tabindex="-1" data-tool-text="title">Compare</h1>${picker}</header>`);
  const sideSelect = (side) => `<label>${side.toUpperCase()} ${select(side, options(names, state[side]), "", "", "lib-field")}</label>`;
  /** One of the two step buttons of a side. */
  const step = (side, by) => `<button type="button" class="lib-chip lib-step" data-control="step" data-value="${by}" data-of="${side}" aria-label="${by < 0 ? "Previous" : "Next"} style">${toolIcon(by < 0 ? "chevronLeft" : "chevronRight")}</button>`;
  /** The row of a narrow window: it chooses A and B, which of them is drawn, and steps that one. */
  const pairRow = () => (state.bare ? "" : `<div class="lib-pair">${sideSelect("a")}${sideSelect("b")}<div class="lib-switch">${step(state.side, -1)}${segments("side", [["a", styleOf(state.a).name], ["b", styleOf(state.b).name]], state.side, "Style shown", themeInPill(styleOf(state[state.side]), "themeOf"))}${step(state.side, 1)}</div></div>`);
  /** What stays over a side: its style, the steps and the themes. A capture has only the names. */
  function sideBar(side) {
    const style = styleOf(state[side]);
    if (state.bare) return `<div class="lib-side-bar"><b data-tool-text="strong">${esc(style.name)}</b>${style.themes.length > 1 ? `<span data-tool-text="caption">${esc(style.themes.find((t) => t.id === themeOf(style.id)).name)}</span>` : ""}</div>`;
    return `<div class="lib-side-bar" role="group" aria-label="${side.toUpperCase()}">${sideSelect(side)}<span class="lib-steps">${step(side, -1)}${step(side, 1)}</span>${themeMenu(style, "themeOf")}</div>`;
  }
  /** Every style draws in the theme it was last shown in. */
  const contextOf = (ctx, id) => (id === ctx.style.id ? ctx : createContext({ style: id, theme: themeOf(id), mode: ctx.mode }));
  /** A and B side by side. `draw(ctx, side)` gives the part of a side that shows its style, marked with `data-slot` for keep.js and pair.js. */
  const halves = (ctx, draw, name = "", more = "") => `<div class="lib-halves ${name}"${more}>${["a", "b"].map((side) => `<div class="lib-half">${sideBar(side)}${draw(contextOf(ctx, state[side]), side)}</div>`).join("")}</div>`;
  function comparePage(ctx) {
    const picker = `<label class="lib-pick">Show ${select("only", `<option value="">Overview</option>${[...components.keys()].sort((x, y) => catalog.components.indexOf(entry(x)) - catalog.components.indexOf(entry(y))).map((id) => `<option value="${id}" ${id === state.only ? "selected" : ""}>${esc(entry(id).title)}</option>`).join("")}`, "", "", "lib-field")}</label>`;
    const drawn = (c, side, name) => `<div data-slot="${side}" ${ground(c, name)}>${comparedParts(c).join("")}</div>`;
    if (paired()) return compareHead(picker) + pairRow() + drawn(contextOf(ctx, state[state.side]), state.side, "lib-one");
    return compareHead(picker) + halves(ctx, (c, side) => drawn(c, side, "lib-ground"), "", ` style="--rows:${comparedParts(ctx).length + 1}"`);
  }

  /* ---------- Screens ---------- */
  // `full` grows a screen to its whole length, for captures. A screen with an overlay stays one phone high.
  // The phone's own status bar, part of this gallery's frame and not of the library. It lies on the scaffold, under any overlay.
  const STATUS_BAR = '<div class="lib-status" aria-hidden="true"><span>9:41</span><svg viewBox="0 0 72 13"><path d="M0 8.5h3V12H0zM5 6h3v6H5zM10 3.5h3V12h-3zM15 1h3v11h-3z"/><path d="M32.5 12l-2.2-2.7a3.4 3.4 0 0 1 4.4 0zM28.7 7.4a6 6 0 0 1 7.6 0l1.3-1.6a8 8 0 0 0-10.2 0zM26.1 4.2a10.1 10.1 0 0 1 12.8 0l1.3-1.6a12.2 12.2 0 0 0-15.4 0z"/><rect x="46.5" y=".5" width="22" height="12" rx="3.5" class="lib-status-case"/><rect x="48.5" y="2.5" width="18" height="8" rx="1.8"/><path d="M70 4.5v4a2.2 2.2 0 0 0 0-4z"/></svg></div>';
  /** The screens on this page in drawing order, so paint() can bring each to life with its own context. */
  let frames = [];
  /** What people did on those screens beyond their controls, by screen. In a comparison both sides have the same one. It outlives a repaint of the same page. */
  let memories = new Map();
  const drawScreen = (ctx, s) => {
    const name = comparing() ? "both" : s.id;
    if (!memories.has(name)) memories.set(name, { state: {}, overlay: s.overlays?.[state.view] && state.view }); // A link may name an overlay that a tap would open.
    const memory = memories.get(name), draw = () => s.render(ctx, state.view, memory.state);
    try {
      const html = draw();
      frames.push({ ctx, memory, draw, on: s.on, overlays: s.overlays, held: s.held, resume: s.resume });
      return html;
    } catch (error) { return broken(s.title, error); } // It has no `.screen`, so live() has nothing to bring to life.
  };
  const phone = (ctx, s, attrs = "") => `<div ${ground(ctx, "lib-phone")}${wide(s.id) ? " data-wide" : ""}${attrs}${state.full && !s.fixed ? " data-full" : ""}>${drawScreen(ctx, s)}</div>`;
  /** The switch between the forms of a screen that has two, or why there is none here. */
  const sizePicker = (s) => (state.bare || !s.sizes ? "" : innerWidth < BESIDE ? '<p class="lib-hint" data-tool-text="caption">This is its phone form. The wide one needs a window at least 900 units wide.</p>' : `<div class="lib-control"><span>Size</span>${segments("size", [["phone", "Phone"], ["wide", "Wide"]], state.size, "Size")}</div>`);
  // Buttons, so choosing the overlay that was closed opens it again.
  const viewPicker = (s) => (s.views && !state.bare ? `<div class="lib-control"><span>Overlay</span>${chips("view", s.views.map((v) => [v, entry(v).title]), state.view || s.views[0])}</div>` : "");
  /** One screen in A and B. Two wide forms that have no room side by side stand one above the other: fit() decides. */
  function screensCompare(ctx) {
    const s = screens.get(state.screen);
    const choose = `<label class="lib-pick">Screen ${select("screen", groups.map((g) => `<optgroup label="${esc(g.name)}">${options(g.screens.map((x) => [x.id, x.title]), s.id)}</optgroup>`).join(""), "", "", "lib-field")}</label>`;
    if (paired()) return compareHead(choose) + viewPicker(s) + pairRow() + `<div class="lib-frame">${phone(contextOf(ctx, state[state.side]), s, ` data-slot="${state.side}"`)}</div>`;
    return compareHead(`<div class="lib-picks">${choose}${sizePicker(s)}${viewPicker(s)}${resetButton(ctx)}</div>`) + halves(ctx, (c, side) => phone(c, s, ` data-slot="${side}"`), "lib-framed");
  }
  /** What a group is, under its name. */
  const aboutGroup = ({ id }) => (id === "generic" ? "One invented app, for judging a style on whole pages." : "Each follows the layout of a real app's screen, with sample text of our own.");
  const groupHere = () => groups.find((g) => g.id === state.group);
  /** The groups beside the page. On a narrower window they are one Select over it. */
  const groupList = () => `<aside class="lib-side lib-groups"><nav aria-label="Groups of screens">${groups.map((g) => `<button type="button" data-control="group" data-value="${g.id}" aria-label="${esc(`${g.name}, ${countOf(g)}`)}"${g.id === state.group ? ' aria-current="true"' : ""}>${esc(g.name)}<span>${g.screens.length}</span></button>`).join("")}</nav></aside>`;
  const groupPick = () => (state.bare || innerWidth >= BESIDE ? "" : `<div class="lib-picks lib-group-pick"><label class="lib-pick">Screens of ${select("group", options(groups.map((g) => [g.id, `${g.name} · ${g.screens.length}`]), state.group), "", "", "lib-field")}</label>${styleOf(state.group) && state.style !== state.group ? `<button type="button" class="lib-chip lib-group-style" data-control="group" data-value="${state.group}">Show in ${esc(groupHere().name)}</button>` : ""}</div>`);
  const screensPage = (ctx) => head("Screens", "Made of library components. A screen that also has a layout or a drawing of its own says so.") + groupPick() + block(groupHere().name, phones(ctx, groupHere().screens.map((s) => screens.get(s.id))), aboutGroup(groupHere()));
  /** The classes the screens' own style sheets style. A screen that draws one is not made of components alone. */
  let ownClasses;
  const hasOwn = (html) => {
    ownClasses ??= new Set([...document.styleSheets].filter((x) => /\/screens\//.test(x.href)).flatMap((x) => [...x.cssRules].flatMap((r) => r.selectorText?.match(/(?<=\.)screen-[\w-]+/g) ?? [])));
    return [...html.matchAll(/class="([^"]*)"/g)].some((m) => m[1].split(" ").some((c) => ownClasses.has(c)));
  };
  const OWN = "Part of its layout or drawing is its own, not a library component.";
  /** Pictures of the screens: nothing in them takes focus or taps, and a tap on one opens its screen. */
  const phones = (ctx, list) => `<div class="lib-phones">${list.map((s) => { const drawn = phone(ctx, s, " inert"); return `<figure>${drawn}<figcaption>${link(`screen:${s.id}`, esc(s.title))} <a href="${esc(hash({ page: "screens-compare", screen: s.id, view: "" }))}">Compare styles</a>${hasOwn(drawn) ? `<small class="lib-own" data-tool-text="caption">${OWN}</small>` : ""}</figcaption></figure>`; }).join("")}</div>`;
  const compareLink = (s) => `<a class="lib-chip" href="${esc(hash({ page: "screens-compare", screen: s.id }))}">Compare styles</a>`;
  function screenPage(ctx, s) {
    if (state.bare) return drawScreen(ctx, s);
    const drawn = phone(ctx, s, ' data-slot="page"'), own = hasOwn(drawn) ? `<p class="lib-hint lib-own" data-tool-text="caption">${OWN}</p>` : "";
    if (!beside()) return `<header class="lib-head">${h1(s.title)}</header>` + (wide() ? `<div class="lib-picks">${sizePicker(s)}${viewPicker(s)}<span>${resetButton(ctx)}${compareLink(s)}</span></div>` : sizePicker(s) + viewPicker(s)) + drawn + own; // The rest is in the Settings panel, so the phone starts high.
    return `<div class="lib-aside">${head(s.title, s.summary, "Screen")}${sizePicker(s)}${viewPicker(s)}<div class="lib-picks">${resetButton(ctx)}${compareLink(s)}</div>${own}</div>${drawn}`;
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
  /** Two kinds of control, and they look like two: the style with its own themes, then how the preview is shown, whatever the style. */
  function controls(ctx, more = "") {
    const dark = ctx.mode === "dark", other = dark ? "light" : "dark", name = dark ? "Dark" : "Light";
    return `<div class="lib-controls" id="lib-controls"><div class="lib-control lib-of-style"><span class="lib-word">Style</span>${segments("style", styles.map((s) => [s.id, s.name]), state.style, "Style", themeInPill(ctx.style, "theme"))}</div>`
      + `<div class="lib-control lib-preview" role="group" aria-label="Preview"><span class="lib-word">Preview</span>`
      + `<button type="button" class="lib-chip" data-control="mode" data-value="${other}" aria-label="Mode: ${name}. Switch to ${other}">${ctx.icon(dark ? "moon" : "sun", "small")}${name}</button>`
      + select("text", options(TEXT_SIZES.map((t) => [t, `Text ${t}%`]), state.text), "Text size")
      + `<button type="button" class="lib-chip" data-control="dir" data-value="${state.dir === "rtl" ? "ltr" : "rtl"}" aria-pressed="${state.dir === "rtl"}" aria-label="Right to left">RTL</button></div>${more ? `<div class="lib-control">${more}</div>` : ""}</div>`;
  }
  const resetButton = (ctx) => `<button type="button" class="lib-chip" data-control="reset">${ctx.icon("refresh", "small")}Reset</button>`;
  const GALLERY = '<a href="../index.html">App gallery</a>';
  /** What stays at the top: the areas, and the controls or, where they do not fit on a line, the button that opens them. */
  function topOf(ctx) {
    const narrow = innerWidth < BESIDE;
    const area = entry(state.page) ? "components" : state.page.startsWith("screen") ? "screens" : state.page;
    const nav = `<header class="lib-bar"><nav aria-label="Areas">${AREAS.map(([id, l]) => `<a href="${esc(hash({ page: id, only: "", view: "" }))}" ${id === area ? 'aria-current="page"' : ""}>${l}</a>`).join("")}${narrow ? "" : GALLERY}</nav></header>`;
    const onScreens = state.page !== "screens" && state.page.startsWith("screen"), one = screens.get(state.page.slice(7));
    const more = narrow ? (onScreens ? resetButton(ctx) + (one ? compareLink(one) : "") : "") + GALLERY.replace("<a ", '<a class="lib-chip" ') : ""; // On a wider window these are on the page, and in the areas.
    return `<div class="lib-top">${nav}<div class="lib-tools"><button type="button" class="lib-chip lib-opener" data-panel aria-expanded="${panelOpen}" aria-controls="lib-controls">${ctx.icon("sliders", "small")}Settings</button><span class="lib-now" aria-hidden="true"><b>${esc(ctx.style.name)}</b><span>${ctx.style.themes.length > 1 ? ` · ${esc(ctx.theme.name)}` : ""} · ${ctx.mode === "dark" ? "Dark" : "Light"}</span></span>${controls(ctx, more)}</div></div>`;
  }
  const sidebar = () => `<aside class="lib-side"><nav aria-label="Components">${catalog.groups.filter((g) => built(g.id).length).map((g) => `<h2 data-tool-text="label">${esc(g.title)}</h2>${built(g.id).map((c) => link(c.id, esc(c.title))).join("")}`).join("")}</nav></aside>`;

  /* ---------- Fitting the window ---------- */
  let panelOpen = false;
  const openPanel = (on) => { panelOpen = on; root.firstElementChild.classList.toggle("lib-open", on); root.querySelector("[data-panel]")?.setAttribute("aria-expanded", on); };
  const stuck = () => (root.firstElementChild?.classList.contains("lib-tight") ? root.querySelector(".lib-tools") : root.querySelector(".lib-top"))?.offsetHeight ?? 0;
  /** Everything at the top of the window that the page scrolls under. */
  const line = () => stuck() + (root.querySelector(".lib-jumps, .lib-pair, .lib-side-bar")?.offsetHeight ?? 0);
  function fit() {
    const lib = root.firstElementChild, row = lib.querySelector(".lib-tools > .lib-controls");
    if (state.bare) return;
    lib.classList.remove("lib-tight", "lib-wrapped", "lib-short");
    lib.classList.toggle("lib-tight", !!row && (innerWidth < BESIDE || row.scrollWidth > row.clientWidth + 1));
    const now = lib.querySelector(".lib-now");
    lib.classList.toggle("lib-short", !!now && now.scrollWidth > now.clientWidth + 1); // No room for all of it: the style's name.
    // A pill of the pair with no room for its theme: the theme goes under the names, as in the panel.
    const pairs = lib.querySelector(".lib-pair"), pill = pairs?.querySelector(".lib-on");
    pairs?.classList.remove("lib-stacked");
    if (pill && pill.scrollWidth > pill.clientWidth + 1) pairs.classList.add("lib-stacked");
    // The controls did not fit beside the areas and went on a line of their own.
    const tools = lib.querySelector(".lib-tools"), areas = lib.querySelector(".lib-bar");
    lib.classList.toggle("lib-wrapped", !lib.classList.contains("lib-tight") && !!tools && !!areas && tools.offsetTop >= areas.offsetTop + areas.offsetHeight - 1);
    if (!lib.classList.contains("lib-tight")) panelOpen = false;
    openPanel(panelOpen);
    const bar = stuck(), room = innerHeight - bar, tight = innerWidth < BESIDE;
    lib.style.setProperty("--bar", `${bar}px`);
    lib.style.setProperty("--ds-pinned-top", `${line()}px`);
    lib.style.setProperty("--jumps", `${root.querySelector(".lib-jumps")?.offsetHeight ?? 0}px`);
    // The whole phone fits under the bar: drawn smaller on a wide window, less tall on a phone.
    const PHONE = 874, FRAME = 16, two = lib.querySelector(".lib-framed"), over = two ? two.previousElementSibling.offsetHeight + two.querySelector(".lib-side-bar").offsetHeight : 0, around = beside() || two ? 32 + over : 72;
    lib.style.setProperty("--fit", tight ? 1 : Math.min(1, Math.max(0.4, (room - around) / (PHONE + FRAME))).toFixed(4));
    // A wide screen fits the window both ways, under its title.
    const WIDE = 1194, LOW = 834, side = lib.querySelector(".lib-page"), above = side.querySelector(":scope > .lib-head")?.offsetHeight ?? 0, picks = side.querySelector(":scope > .lib-picks")?.offsetHeight ?? 0;
    const across = document.documentElement.clientWidth, besides = !!two && across / 2 - 32 >= (WIDE + FRAME) / 2;
    two?.classList.toggle("lib-over-under", wide() && !besides);
    lib.style.setProperty("--fit-wide", Math.max(0.5, Math.min(1, (besides ? across / 2 - 32 : across - 48) / (WIDE + FRAME), (room - above - picks - over - (two ? 32 : 56)) / (LOW + FRAME))).toFixed(4));
    lib.style.setProperty("--phone", `${tight ? Math.max(420, Math.min(PHONE, room - FRAME - 16)) : PHONE}px`);
  }
  /** What is too wide for its stage scrolls inside it, never the page. */
  function fitStages() {
    const stages = [...root.querySelectorAll(".lib-stage, .lib-part")];
    for (const x of stages) x.removeAttribute("data-scrolls");
    for (const x of stages.filter((x) => x.scrollWidth > x.clientWidth + 1)) x.setAttribute("data-scrolls", "");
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
    const content = scaffold.querySelector(".ds-screenScaffold-content"), colour = wash.style.getPropertyValue("--wash"), height = wash.offsetHeight || parseFloat(wash.style.height);
    const draw = () => {
      const top = content.scrollTop, under = mix(colour, colors.bg, Math.max(0, 1 - (top + 27) / height));
      strip.style.background = `linear-gradient(${colour}, transparent) 0 ${-top}px / 100% ${height}px no-repeat, ${colors.bg}`;
      strip.style.color = contrast(colors.text, under) >= contrast(colors.textInverse, under) ? colors.text : colors.textInverse;
    };
    draw();
    content.addEventListener("scroll", draw);
  }

  /** Puts the phone's status bar on a drawn screen. */
  const dress = (scaffold, { ctx }) => { scaffold.insertAdjacentHTML("afterend", STATUS_BAR); washStatus(scaffold, scaffold.nextElementSibling, ctx); };
  /** Makes a drawn screen react. */
  const enliven = (el, frame) => live(el, { ...frame, alone: frames.length === 1, attach: attachAll, leave: () => { location.hash = hash({ page: "screens", view: "" }); }, told: (said) => pairing?.told(frame, said) });
  /** Holds the two sides on the page together. */
  function join() {
    const screenIn = (el) => el.querySelector(":scope > .screen"), drawnTwice = frames.length === 2;
    const sides = slots().map(([name, el], i) => ({ name, el, frame: drawnTwice ? frames[i] : undefined }));
    pairing = pairUp(sides, {
      hand,
      took: (name) => { hand = name; },
      redraw({ el, frame }) {
        const { scrollers } = keep.read(el);
        el.innerHTML = frame.draw();
        dress(screenIn(el).querySelector(":scope > .ds-screenScaffold"), frame);
        attachAll(el);
        frame.live = enliven(screenIn(el), frame);
        keep.write(el, { inputs: [], open: [], parts: [], focus: -1, scrollers });
      },
    });
  }

  /** Runs each component's own behaviour in `el`, itself included. */
  const attachAll = (el) => { for (const [id, def] of components) if (def.attach) [...(el.matches(`[data-ds="${id}"]`) ? [el] : []), ...el.querySelectorAll(`[data-ds="${id}"]`)].forEach((x) => { try { def.attach(x); } catch (error) { reportError(error); } }); window.DSLibrary.keepNumbers(el); }; // One that fails leaves the others alive, and still counts as an error.

  /** What was done in each slot of the page, by its name: a side of a comparison, or the page. Two paints with the same key show the same page, so it stays, in any layout. */
  let kept = new Map();
  let painted;
  /** The side of a comparison a person was on last, and what holds the two together while both are drawn (pair.js). */
  let hand = "a", pairing;
  const slots = () => { const own = [...root.querySelectorAll("[data-slot]")]; return (own.length ? own : [root.querySelector(".lib-page")]).map((el) => [el.dataset.slot ?? "page", el]); };
  /** What scrolls the page, the part of it that is read and the line under what stays at the top. */
  const reading = () => ({ scroller: document.scrollingElement, root: root.querySelector(`[data-slot="${hand}"]`) ?? root.querySelector(".lib-page"), line: line() });
  /** Where the reader last scrolled the page to, as keep.js reads it. */
  let place, width = innerWidth, height = innerHeight;
  document.addEventListener("scroll", ({ target }) => { if (focus.settled() && innerWidth === width && innerHeight === height && target === document) place = keep.readPage(reading()); }, { capture: true, passive: true });
  const drawn = (x) => !!x?.checkVisibility({ visibilityProperty: true });
  /** The controls go into the panel when they do not fit, and come out of it when they do. Focus goes to what took their place, and the page stays where it is read. */
  const instead = () => [root.querySelector("[data-panel]"), root.querySelector('.lib-controls [aria-pressed="true"]')].find(drawn);
  /** Repainting replaces the control of the tool that the reader is on. This gives focus back to it, or to what took its place. The mode button then holds the other value. */
  function refocus(el) {
    const { control, value, of, jump } = el?.dataset ?? {}, href = el?.closest?.(".lib-bar, .lib-side") && el.getAttribute("href"), tool = control ?? jump ?? href ?? el?.dataset?.panel;
    if (tool === undefined || tool === null) return () => {};
    const all = (selector) => [...root.querySelectorAll(selector)].filter(drawn);
    return () => {
      const same = control ? all(`[data-control="${control}"]`) : jump ? all(`[data-jump="${jump}"]`) : href ? all(".lib-bar a, .lib-side a").filter((x) => x.getAttribute("href") === href && x.getBoundingClientRect().bottom > 0) : []; // On a narrow window the areas scroll away with the page.
      const next = same.find((x) => (x.dataset.value ?? value) === value && x.dataset.of === of) ?? (of ? undefined : same[0]) ?? instead();
      next?.focus({ preventScroll: true });
    };
  }
  root.addEventListener("ds-gone", (e) => { const next = e.target.closest(".lib-tools") && instead(); if (next) { e.preventDefault(); next.focus({ preventScroll: true }); } });
  const paint = (how) => window.DSLibrary.focus.redrawing(() => draw(how));
  function draw({ fresh = false } = {}) {
    const ctx = createContext({ style: state.style, theme: state.theme, mode: resolvedMode() }), key = pageKey(state), same = !fresh && painted === key;
    pairing?.sync();
    // The old page is still there, in its old layout, and says where the reader is.
    place = same ? place ?? keep.readPage(reading()) : undefined;
    focus.settle();
    let was;
    if (same) {
      if (slots().length === 1) kept.clear(); // A side that was put away has nothing of its own left.
      for (const [name, el] of slots()) kept.set(name, { ...keep.read(el), layers: layers.read(el) });
      was = comparing() && kept.get(hand);
    } else { kept = new Map(); memories = new Map(); hand = state.side; }
    pairing?.stop();
    pairing = undefined;
    if (paired()) hand = state.side;
    if (painted !== key) panelOpen = panelOpen && painted?.split("|")[0] === state.page;
    painted = key;
    const side = root.querySelector(".lib-side")?.scrollTop ?? 0, tools = root.querySelector(".lib-tools > .lib-controls")?.scrollTop ?? 0;
    const giveBack = refocus(document.activeElement);
    document.documentElement.style.background = state.bare && state.page.startsWith("screen:") ? ctx.colors.bg : ""; // Past the end of a screen on its own; for the tool, shell.css says it.
    document.documentElement.dataset.mode = ctx.mode;
    frames = [];
    const phoneAlone = state.page.startsWith("screen:") && state.bare, kind = phoneAlone ? `lib-bare-screen${wide() ? " lib-bare-wide" : ""}` : state.page.startsWith("screen:") && wide() ? "lib-wide" : beside() ? "lib-beside" : comparing() ? "lib-compare" : "";
    root.innerHTML = `<div class="lib${state.bare ? " lib-bare" : ""}" data-mode="${ctx.mode}">${state.bare ? "" : topOf(ctx)}<div class="lib-body">${state.bare ? "" : entry(state.page) ? sidebar() : state.page === "screens" && innerWidth >= BESIDE ? groupList() : ""}<main ${phoneAlone ? ground(ctx, `lib-page ${kind}`) : `class="lib-page ${kind}"`}${phoneAlone && state.full && !screens.get(state.page.slice(7)).fixed ? " data-full" : ""}>${guarded(pageName(), () => pageOf(ctx))}</main></div></div>`;
    root.querySelectorAll(".screen > .ds-screenScaffold").forEach((el, i) => dress(el, frames[i]));
    const list = root.querySelector(".lib-side"), here = list?.querySelector("[aria-current]");
    if (list) { list.scrollTop = side; const at = here?.getBoundingClientRect(), box = list.getBoundingClientRect(); if (at && (at.top < box.top || at.bottom > box.bottom)) list.scrollTop += at.top - box.top - box.height / 3; }
    fit();
    if (root.querySelector(".lib-tools > .lib-controls")) root.querySelector(".lib-tools > .lib-controls").scrollTop = tools;
    // Behaviour a component needs after its HTML is in the page.
    attachAll(root);
    fitStages();
    if (state.page !== "screens") root.querySelectorAll(".screen").forEach((el, i) => { frames[i].live = enliven(el, frames[i]); });
    if (same) {
      for (const [name, el] of slots()) {
        const own = was ? { ...was, focus: name === hand ? was.focus : -1, scrollers: (kept.get(name) ?? was).scrollers } : kept.get(name);
        if (!own) continue;
        layers.write(el, own.layers);
        keep.write(el, own);
      }
      keep.writePage(reading(), place);
    }
    if (comparing() && shown().length === 2) join();
    giveBack();
    markJump();
    window.DSLibraryPage = state.page; // capture-web.mjs checks it got the page it asked for
    document.title = `${entry(state.page)?.title ?? (screens.get(state.page.slice(7)) ?? {}).title ?? AREAS.find(([id]) => id === state.page)?.[1] ?? "Compare"} · Design system library`;
  }
  /** Tells a screen reader what a choice did beyond the control itself. It stays outside of what paint() replaces, or it would not be heard. */
  const heard = document.body.appendChild(Object.assign(document.createElement("div"), { className: "lib-heard", role: "status" }));
  const announce = (words) => { heard.textContent = ""; requestAnimationFrame(() => { heard.textContent = words; }); };
  /** Change style, theme, mode or what is compared in place, without a history entry. */
  function set(key, value, of) {
    if (key === "reset" || (key === "view" && value === (state.view || value))) { paint({ fresh: true }); if (key === "reset") return; }
    if (key === "themeOf") { remember(of, value); if (of !== state.style) { paint(); return; } key = "theme"; }
    if (key === "step") { set(of, stepStyle(styles.map((s) => s.id), state, of, +value)); announce(styleOf(state[of]).name); return; }
    const before = state, chosen = key === "style" || (key === "group" && styleOf(value)); // Choosing a style's group also chooses that style.
    const more = key === "a" || key === "b" ? choosePair(state, key, value) : chosen ? { ...choosePair(state, "a", value), style: value, theme: themeOf(value) } : {};
    state = { ...state, ...more, [key]: value };
    history.replaceState(null, "", hash());
    state = readHash();
    history.replaceState(null, "", hash());
    paint();
    if (key !== "group") return;
    if (before.group !== value) scrollTo({ top: 0, behavior: "instant" });
    announce(`${groupHere().name}, ${countOf(groupHere())}${chosen ? `, shown in ${styleOf(state.style).name}` : ""}`);
  }
  root.addEventListener("click", (e) => {
    const back = e.target.closest(".lib-group-style");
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
    else set(b.dataset.control, b.dataset.value, b.dataset.of);
    if (back) root.querySelector('select[data-control="group"]')?.focus({ preventScroll: true }); // The button is gone once it has done its work.
  });
  // The open panel is on top of everything, so it hears keys first: Tab goes round it and its button, Escape closes it.
  document.addEventListener("keydown", (e) => {
    if (!panelOpen) return;
    if (e.key === "Tab") parts.trap(root.querySelector(".lib-tools"), e);
    if (e.key === "Escape") { e.preventDefault(); openPanel(false); root.querySelector("[data-panel]").focus({ preventScroll: true }); }
  }, { capture: true });
  root.addEventListener("focusin", (e) => { if (panelOpen && !e.target.closest(".lib-tools")) openPanel(false); });
  root.addEventListener("change", (e) => { if (e.target.matches("select[data-control]")) set(e.target.dataset.control, e.target.value, e.target.dataset.of); });
  root.addEventListener("input", (e) => { if (e.target.closest(".lib-find")) filterIndex(e.target.value); });
  addEventListener("scroll", markJump, { passive: true });
  addEventListener("hashchange", () => { const before = painted; state = readHash(); paint(); if (painted === before) return; scrollTo(0, 0); root.querySelector("h1")?.focus({ preventScroll: true }); });
  // Crossing a width changes what a page is made of; anything else only changes how it fits.
  const shapeNow = () => [innerWidth >= BESIDE, innerWidth < COLUMNS].join();
  let shape = shapeNow();
  addEventListener("resize", () => {
    const now = shapeNow(), bars = innerWidth === width && matchMedia("(pointer: coarse)").matches; // A phone's browser shows or hides its own bars while the reader scrolls.
    [width, height] = [innerWidth, innerHeight];
    const back = () => { keep.restore(root); if (place) keep.writePage(reading(), place); };
    // Once more when parts that measure themselves, such as numbers, have fitted the new width. What has focus waits for that.
    const after = () => { const release = focus.wait(); requestAnimationFrame(() => requestAnimationFrame(() => { back(); release(); })); };
    if (now !== shape) { shape = now; paint(); after(); return; }
    if (!bars) focus.settle();
    fit();
    fitStages();
    if (bars) return;
    back();
    after();
  });
  // A press shows on the innermost thing that has a pressed look, for at least SEEN ms so a quick tap is seen. The tap itself does not wait.
  // A scroll takes it off at once. The value tells presses apart, so an earlier one does not end a later one.
  const SEEN = 200;
  let presses = 0;
  // A browser leaves :hover on what a finger touched last, so hover shows only while a mouse or a pen is what moves.
  const byHand = (e) => document.documentElement.toggleAttribute("data-ds-touch", e.pointerType === "touch");
  for (const type of ["pointerdown", "pointermove", "pointerover"]) document.addEventListener(type, byHand, { capture: true, passive: true });
  const PRESSED = ".ds-splitButton > button, .ds-hold, .ds-press";
  // Every pressable a mouse leaves, by going out of it or on to one inside it.
  document.addEventListener("pointerout", (e) => {
    if (e.pointerType === "touch") return;
    const inside = e.relatedTarget?.closest?.(PRESSED);
    for (let el = e.target.closest?.(PRESSED); el; el = el.parentElement?.closest(PRESSED)) if (el !== inside && !("touched" in el.dataset)) fadeOut(el, "pointer");
  });
  document.addEventListener("pointerdown", (e) => {
    const el = e.button === 0 && !e.isSpent && (e.target.closest(".ds-hold, .ds-slider") ?? e.target.closest(".ds-press"));
    if (!el) return;
    const press = String(++presses), off = new AbortController();
    const shown = new Promise(requestAnimationFrame).then(() => performance.now());
    const half = e.target.closest(".ds-splitButton > button"); // It has a tint of its own over the whole one's.
    const end = (least) => {
      off.abort();
      if (half) fadeOut(half);
      shown.then((start) => setTimeout(() => { if (el.dataset.touched === press) { el.removeAttribute("data-touched"); fadeOut(el); } }, Math.max(0, start + least - performance.now())));
    };
    el.dataset.touched = press;
    document.addEventListener("pointerup", () => end(SEEN), { signal: off.signal });
    document.addEventListener("pointercancel", () => end(0), { signal: off.signal });
  });
  lessGlass.addEventListener("change", () => paint());
  systemDark.addEventListener("change", () => { if (state.mode === "system") paint(); });
  document.fonts?.ready.then(() => fit());
  paint();
})();
