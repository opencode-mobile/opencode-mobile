// The sample screens of shared/design-system/screens.md, composed only from components.
// render(ctx, view, state) returns one screen that fills its positioned, sized parent. `views` are the overlays a screen can show.
// `on` maps the name of something tappable to what it does in the live gallery, in place of the tap notice: (screen, target) => void, with
// the `screen` helpers of live.js. `on.row` is for rows that hold a button of their own. A tap that changes the screen writes it to
// `screen.state` as well, which render() draws from, so another style shows the same. `overlays` are the ones a tap can open, `held` names
// the rows where a long press opens one. `sizes` are the forms it has, "phone" and "wide", the one it opens in first; without it, a phone.
(() => {
  const { defineScreen } = window.DSLibrary;

  /* ---------- Composition ---------- */
  const screen = (ctx, slots, over = "") => `<div class="screen">${ctx.render("screenScaffold", slots)}${over}</div>`;
  const column = (ctx, items) => ctx.stack(items, { gap: "lg" });
  const group = (ctx, items, gap = "sm") => ctx.stack(items, { gap });
  const row = (ctx, items, gap = "sm") => ctx.stack(items, { axis: "row", gap });
  const text = (ctx, role, value, tone = "default") => ctx.render("text", { role, tone, text: value });
  /** A section header with what belongs to it close below. */
  const section = (ctx, title, items, action) => group(ctx, [ctx.render("sectionHeader", { title, ...(action ? { action: "link", actionContent: action } : {}) }), ...items]);
  /** A part that runs to both edges of the screen. A row that scrolls keeps its first item on the text edge. */
  const wide = (ctx, content, look = {}) => ctx.render("edgeToEdge", { ...look, content }), scrolling = (ctx, id, props) => wide(ctx, ctx.render(id, props), { kind: "scroll" });
  const split = (ctx, start, end, look = {}) => ctx.render("splitRow", { ...look, start, end });
  const tags = (ctx, list) => row(ctx, list.map(([label, tone]) => ctx.render("tag", { label, tone })), "xs");
  const rows = (ctx, items) => ctx.render("listGroup", { header: "", footer: "", rows: items });
  const stats = (ctx, items) => ctx.render("grid", { columns: "two", items: items.map(([value, label, trend = "none", delta = ""]) => ctx.render("statTile", { value, label, trend, delta })) });
  const tabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [{ glyph: "pin", label: "Routes" }, { glyph: "bookmark", label: "Saved" }, { glyph: "chart", label: "Stats", badge: 3 }, { glyph: "user", label: "Profile" }] });
  const picture = (ctx) => ctx.render("image", { ratio: "wide", accessibilityLabel: "Hills under a low sun" });

  /* ---------- What taps do ---------- */
  const signInButton = (ctx, state) => ({ label: "Sign in", ...(state.busyUntil ? { state: "loading" } : {}) });
  const passwordField = (ctx, state) => ctx.render("formField", { label: "Password", requirement: "required", helper: "At least 10 characters", input: ctx.render("textInput", { kind: "secure", adornment: "leadingIcon", leadingIcon: "lock", state: state.signedIn ? "filled" : "error" }) });
  /** Waits out the rest of the loading time, also after the screen was drawn again. */
  const finishSignIn = ({ el, ctx, state, swap, say }) => {
    if (!state.busyUntil) return;
    setTimeout(() => {
      if (!el.isConnected) return;
      delete state.busyUntil;
      state.signedIn = true;
      swap(el.querySelector('.ds-button[aria-busy="true"]'), ctx.render("button", { width: "fill", ...signInButton(ctx, state) }));
      // The password was right this time, so what said otherwise goes. What was typed stays.
      const field = el.querySelector('.ds-formField:has([type="password"])'), typed = field.querySelector("input").value, had = field.contains(document.activeElement);
      const next = swap(field, passwordField(ctx, state)).querySelector("input");
      next.value = typed;
      if (had) next.focus({ preventScroll: true });
      el.querySelector(".ds-inlineNotice")?.remove();
      window.DSLibrary.focus.reveal();
      say("Signed in", { tone: "success" });
    }, Math.max(0, state.busyUntil - Date.now()));
  };
  const signIn = (screen, button) => {
    screen.state.busyUntil = Date.now() + 1500;
    screen.swap(button, screen.ctx.render("button", { width: "fill", ...signInButton(screen.ctx, screen.state) }));
    finishSignIn(screen);
  };
  const saveButton = (state) => ({ size: "compact", emphasis: "secondary", ...(state.saved ? { label: "Saved", leadingIcon: "check" } : { label: "Save" }) });
  const save = (screen, button) => { screen.state.saved = !screen.state.saved; screen.swap(button, screen.ctx.render("button", saveButton(screen.state))); };
  const playButton = (ctx, state) => ctx.render("iconButton", { emphasis: "primary", glyphFill: "solid", ...(state.playing ? { glyph: "pause", accessibilityLabel: "Pause" } : { glyph: "play", accessibilityLabel: "Play" }) });
  const play = (screen, button) => { screen.state.playing = !screen.state.playing; screen.swap(button, playButton(screen.ctx, screen.state)); };
  const unit = (state) => (state.miles ? "Miles" : "Kilometres");
  const units = ({ state }, row) => { state.miles = !state.miles; row.querySelector(".ds-listItem-trailing > span").textContent = unit(state); };
  const chooseTrack = ({ el, state }, hit) => {
    el.querySelectorAll(".ds-listItem-hit").forEach((x, i) => {
      x.closest(".ds-listItem").dataset.state = x === hit ? "selected" : "enabled";
      if (x === hit) { x.setAttribute("aria-current", "true"); state.track = i; } else x.removeAttribute("aria-current");
    });
  };
  const shutOnly = (screen) => screen.close();
  /** A destructive Dialog. Only its buttons and Escape close it. */
  const confirmDelete = (title, body) => (ctx) => ctx.render("dialog", { state: "open", framed: false, kind: "destructive", title, body, actions: [{ label: "Cancel", emphasis: "secondary" }, { label: "Delete", emphasis: "danger" }] });
  const deleteRoute = confirmDelete("Delete this route?", "Your notes and photos for it are deleted too."), deleteAccount = confirmDelete("Delete your account?", "This cannot be undone.");
  const shareSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Share route", content: [["copy", "Copy link"], ["send", "Send to a friend"], ["download", "Save offline"]].map(([leadingContent, title]) => ctx.render("listItem", { leading: "icon", leadingContent, title })).join(""), actions: [{ label: "Done" }] });
  const routeMenu = (ctx) => ctx.render("menu", { state: "open", framed: false, item: "danger", sections: [[{ label: "Rename", glyph: "edit" }, { label: "Duplicate", glyph: "copy" }, { label: "Share", glyph: "share" }], [{ label: "Delete", glyph: "trash", danger: true }]] });
  const onRoute = {
    Share: (screen) => screen.open("share"),
    More: (screen) => screen.open("more"),
    "Save for later": (screen) => screen.say("Route saved", { tone: "success", action: "Undo" }),
  };
  const routeOverlays = {
    share: { draw: shareSheet, light: true, on: { Done: shutOnly } },
    more: { draw: routeMenu, light: true, on: { Delete: (screen) => screen.open("delete") } },
    delete: { draw: deleteRoute, on: { Cancel: shutOnly, Delete: (screen) => { screen.close(); screen.say("Route deleted", { action: "Undo" }); } } },
  };

  /** The actions for one saved thing, next to its row. `rows` are the names of the rows, `name` the overlay. */
  const contextMenu = (sections, by, on) => ({ light: true, by, on, draw: (ctx) => ctx.render("contextMenu", { state: "open", framed: false, sections }) });
  const heldBy = (rows, name) => Object.fromEntries(rows.map((r) => [r, name]));

  /* ---------- Sign in ---------- */
  defineScreen({
    id: "signIn",
    on: { "Sign in": signIn },
    resume: finishSignIn,
    title: "Sign in",
    summary: "A form with an error, a notice and two ways in.",
    render: (ctx, view, state = {}) => screen(ctx, {
      content: ctx.render("readableColumn", { width: "narrow", content: column(ctx, [
        ctx.render("pageHeader", { size: "large", eyebrow: "", glyph: "pin", title: "Trail", subtitle: "Plan a walk, bring a friend." }),
        ...(state.signedIn ? [] : [ctx.render("inlineNotice", { tone: "danger", title: "That password is not right", body: "Try again or reset it." })]),
        ctx.render("formField", { label: "Email", helper: "", input: ctx.render("textInput", { kind: "email", adornment: "leadingIcon", leadingIcon: "mail", state: "filled", value: "sam@example.com" }) }),
        passwordField(ctx, state),
        ctx.render("checkbox", { state: "checked", label: "Keep me signed in" }),
        ctx.render("buttonGroup", { axis: "stack", distribution: "fill", accessibilityLabel: "Sign in", buttons: [signInButton(ctx, state), { label: "Continue with a passkey", emphasis: "secondary", leadingIcon: "globe" }] }),
        ctx.render("link", { placement: "standalone", label: "Forgot your password?" }),
      ]) }),
    }),
  });

  /* ---------- Routes ---------- */
  const input = (ctx, label, html, requirement = "none") => ctx.render("formField", { label, requirement, helper: "", input: html });
  const newRoute = (ctx) => ctx.render("modal", { state: "open", framed: false, title: "New route", actions: [{ label: "Create route" }], content: column(ctx, [
    input(ctx, "Name", ctx.render("textInput", { state: "empty", placeholder: "Sunday loop", accessibilityLabel: "Name" })),
    input(ctx, "Friends", ctx.render("inputChips", { state: "filled", tokens: ["Alma", "Mika"], placeholder: "Add a friend" }), "optional"),
    section(ctx, "Pace", [ctx.render("picker", { accessibilityLabel: "Pace", value: 1, options: [{ label: "Easy", detail: "Plenty of stops" }, { label: "Steady", detail: "About four kilometres an hour" }, { label: "Brisk", detail: "Few stops" }] })]),
    section(ctx, "Length", [ctx.render("picker", { kind: "wheel", accessibilityLabel: "Length", value: 2, options: ["30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day"].map((label) => ({ label })) })]),
  ]) });
  const SAVED = [["Harbour and back", "2.9 km, 35 min"], ["Hill path", "5.1 km, 1 h 20 min"], ["Canal at dusk", "3.6 km, 45 min"]];
  defineScreen({
    id: "home",
    on: { Save: save, Saved: save, "New route": (screen) => screen.open("newRoute") },
    overlays: {
      newRoute: { draw: newRoute, on: { "Create route": (screen) => { screen.close(); screen.say("Route created", { tone: "success" }); } } },
      saved: contextMenu([[{ label: "Start walk", glyph: "play" }, { label: "Share", glyph: "share" }], [{ label: "Remove", glyph: "trash", danger: true }]], SAVED[0][0]),
    },
    held: heldBy(SAVED.map(([title]) => title), "saved"),
    title: "Routes",
    summary: "The first tab: search, filters, cards and a list.",
    render(ctx, view, state = {}) {
      const walk = (title, subtitle) => ({ title, subtitle, lines: "two", leading: "icon", leadingContent: "pin", trailing: "chevron" });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Routes", actions: [{ glyph: "bell", label: "Alerts", badge: true }] }),
        bottomBar: tabs(ctx, 0),
        floating: ctx.render("fab", { label: "extended", glyph: "plus", labelContent: "New route" }),
        content: column(ctx, [
          ctx.render("searchField", { state: "empty", placeholder: "Search routes" }),
          scrolling(ctx, "chips", { selection: "single", layout: "scroll", selected: [0], items: ["All", "Nearby", "Under 1 hour", "Dog friendly", "Step free"].map((label) => ({ label })) }),
          section(ctx, "This week", [group(ctx, [
            ctx.render("card", { emphasis: "plain", media: "top", mediaContent: picture(ctx), title: "Morning walk", body: "Three stops along the river, about forty minutes at an easy pace.", content: tags(ctx, [["Easy", "success"], ["4.2 km", "neutral"], ["New", "accent"]]), actions: [saveButton(state), { label: "Start" }] }),
            ctx.render("card", { emphasis: "raised", title: "Old town loop", body: "Cobbled lanes and two viewpoints.", content: group(ctx, [
              tags(ctx, [["Steady", "warning"], ["6.8 km", "neutral"]]),
              row(ctx, [ctx.render("avatarGroup", { avatars: [["AL", "Alma"], ["MK", "Mika"], ["JO", "Jo"]].map(([initials, name]) => ({ initials, name })) }), text(ctx, "caption", "3 friends walked this", "muted")]),
            ], "md") }),
          ], "lg")], "See all"),
          section(ctx, "Saved", [rows(ctx, SAVED.map(([title, subtitle]) => walk(title, subtitle)))]),
        ]),
      });
    },
  });

  /* ---------- Route detail ---------- */
  /** `share` is the HTML of the share button, so a tooltip can hold it. */
  const route = (ctx, { share = { glyph: "share", label: "Share" }, floating } = {}) => ({
    topBar: ctx.render("topBar", { title: "Morning walk", leading: "back", actions: [share, { glyph: "more", label: "More" }] }),
    bottomBar: ctx.render("toolbar", { placement: "bottom", accessibilityLabel: "Route actions", content: ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: "Route actions", buttons: [{ label: "Save for later", emphasis: "secondary" }, { label: "Start walk", leadingIcon: "play" }] }) }),
    floating,
    content: column(ctx, [
      picture(ctx),
      ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Morning walk", subtitle: "", content: ctx.render("statusLabel", { tone: "success", label: "Open now" }) + tags(ctx, [["Easy", "success"], ["Dog friendly", "info"]]) }),
      stats(ctx, [["4.2 km", "Distance"], ["42 min", "Time", "up", "3 min faster"]]),
      ctx.render("meter", { kind: "segments", label: "Shade", value: 0.6 }),
      section(ctx, "Stops", [ctx.render("stepList", { axis: "vertical", steps: [{ title: "Old bridge", state: "done" }, { title: "Market square", state: "current" }, { title: "Boathouse", state: "upcoming" }] })]),
      section(ctx, "Details", [rows(ctx, [{ key: "Surface", value: "Paved" }, { key: "Climb", value: "38 m" }, { key: "Best light", value: "Before nine" }])]),
      ctx.render("accordion", { state: "expanded", group: "multiple", items: [{ title: "Getting there", content: "Tram 4 stops at the bridge. Bike racks are on the north side." }, { title: "Accessibility", content: "Level paths and two benches." }] }),
      ctx.render("codeSnippet", { kind: "block", code: "trail://route/morning-walk" }),
    ]),
  });
  defineScreen({ id: "route", on: onRoute, overlays: routeOverlays, title: "Route detail", summary: "One walk: a picture, numbers, stops and details.", render: (ctx) => screen(ctx, route(ctx)) });

  /* ---------- Stats ---------- */
  const ABOUT_STREAK = "About the streak";
  const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"], MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  /** Points in time order, up to today: `ago` names them from the last one back. */
  const since = (values, ago) => values.map((value, i, all) => ({ label: ago(all.length - 1 - i), value, text: `${value} m` }));
  const ago = (unit) => (n) => [`This ${unit}`, `Last ${unit}`][n] ?? `${n} ${unit}s ago`;
  const distance = (labels, values) => labels.map((label, i) => ({ label, value: values[i] ?? null, text: values[i] === undefined ? "" : `${values[i]} km` }));
  const speed = (labels, ranges) => labels.map((label, i) => ({ label, ...(ranges[i] ? { low: ranges[i][0], high: ranges[i][1], text: `${ranges[i][0]} to ${ranges[i][1]} km/h` } : {}) }));
  const surfaces = (...values) => ["Path", "Street", "Forest", "Beach"].map((label, i) => ({ label, value: values[i], text: `${values[i]} km` }));
  /**
   * Today is Saturday 14 June 2025, so later days, weeks and months have no value yet; Wednesday was a day without a walk.
   * The weeks of June begin on a Monday; the first of June was a Sunday. The numbers of a period add up to its tiles.
   */
  const JUNE = ["1", "2–8", "9–15", "16–22", "23–29", "30"];
  const PERIODS = {
    Week: {
      tiles: [["18.4 km", "Distance", "up", "+12%"], ["5", "Walks"], ["3 h 40 min", "Moving time"], ["212 m", "Climb", "down", "-8%"]],
      charts: [
        ["Distance by day", { kind: "bar", chosen: 5, showValue: true, summary: "18.4 km in five walks, most of it on Monday", points: distance(WEEKDAYS, [5.1, 2.9, 0, 3.6, 2.6, 4.2]) }],
        ["Climb by week", { kind: "sparkline", summary: "212 m this week, 8% less than last week", points: since([148, 176, 160, 205, 190, 221, 230, 212], ago("week")) }],
        ["Speed by day", { kind: "band", chosen: 5, highText: "5.9", lowText: "3.2", summary: "Between 3.2 and 5.9 km/h", points: speed(WEEKDAYS, [[3.8, 5.2], [4.1, 5.6], null, [3.2, 4.9], [3.9, 5.1], [4.3, 5.9]]) }],
        ["What you walked on", { kind: "proportion", summary: "Half of it on paths", points: surfaces(9.2, 5.1, 2.8, 1.3) }],
      ],
    },
    Month: {
      tiles: [["42 km", "Distance", "down", "-20%"], ["9", "Walks"], ["8 h 25 min", "Moving time"], ["538 m", "Climb", "down", "-12%"]],
      charts: [
        ["Distance by week", { kind: "bar", chosen: 2, showValue: true, summary: "42 km in nine walks, most of it this week", points: distance(JUNE, [7.2, 16.4, 18.4]) }],
        ["Climb by month", { kind: "sparkline", summary: "538 m this month, 12% less than last month", points: since([318, 262, 290, 355, 402, 548, 611, 538], ago("month")) }],
        ["Speed by week", { kind: "band", chosen: 2, highText: "5.9", lowText: "3.2", summary: "Between 3.2 and 5.9 km/h", points: speed(JUNE, [[3.6, 5.2], [3.4, 5.7], [3.2, 5.9]]) }],
        ["What you walked on", { kind: "proportion", summary: "Nearly half of it on paths", points: surfaces(19.6, 12.3, 6.9, 3.2) }],
      ],
    },
    Year: {
      tiles: [["209.5 km", "Distance"], ["47", "Walks"], ["41 h 50 min", "Moving time"], ["2744 m", "Climb"]],
      charts: [
        ["Distance by month", { kind: "bar", chosen: 5, showValue: true, summary: "209.5 km in 47 walks, most of it in May", points: distance(MONTHS, [21.5, 24.8, 30.6, 38.2, 52.4, 42]) }],
        ["Climb by year", { kind: "sparkline", summary: "2744 m so far this year, 4120 m in all of last year", points: since([2860, 3240, 3610, 4120, 2744], ago("year")) }],
        ["Speed by month", { kind: "band", chosen: 5, highText: "6.1", lowText: "3.1", summary: "Between 3.1 and 6.1 km/h", points: speed(MONTHS, [[3.4, 5.3], [3.5, 5.4], [3.3, 5.6], [3.3, 5.8], [3.1, 6.1], [3.2, 5.9]]) }],
        ["What you walked on", { kind: "proportion", summary: "Two fifths of it on paths", points: surfaces(88.4, 55.6, 44.2, 21.3) }],
      ],
    },
  };
  /** The parts of the screen that follow the Segmented Control, in order. */
  const periodParts = (ctx, state) => {
    const { tiles, charts } = PERIODS[state.period ?? "Week"];
    return [stats(ctx, tiles), ...charts.map(([title, chart]) => ctx.render("card", { emphasis: "plain", title, body: "", content: ctx.render("charts", { ...chart, accessibilityLabel: title }) }))];
  };
  const periodControl = (ctx, state, periods) => ctx.render("segmentedControl", { width: "fill", selected: Math.max(0, periods.indexOf(state.period)), segments: periods.map((label) => ({ label })), accessibilityLabel: "Period" });
  /** Remember the period a tap on the Segmented Control chose, then draw what follows it. */
  const followPeriod = (periods, draw) => (screen) => screen.el.addEventListener("change", (e) => {
    if (!e.target.closest(".ds-segmentedControl")) return;
    screen.state.period = periods[[...screen.el.querySelectorAll(".ds-segmentedControl input")].indexOf(e.target)];
    draw(screen);
  });
  const streakPopover = (ctx) => ctx.render("popover", { state: "open", framed: false, edge: "below", align: "end", label: ABOUT_STREAK, content: group(ctx, [text(ctx, "bodyStrong", "Weekly streak"), text(ctx, "caption", "Walk on five days of a week to keep it going. A day counts from one kilometre.", "muted"), ctx.render("link", { placement: "standalone", label: "Change the goal" })]) });
  defineScreen({
    id: "stats",
    on: { [ABOUT_STREAK]: (screen, button) => screen.open("streak", false, button) },
    overlays: { streak: { draw: streakPopover, light: true, by: ABOUT_STREAK } },
    title: "Stats",
    summary: "Numbers, small charts, progress and an empty part.",
    resume: followPeriod(Object.keys(PERIODS), ({ el, ctx, state, swap }) => {
      const old = [el.querySelector(".ds-grid"), ...[...el.querySelectorAll(".ds-charts")].map((chart) => chart.closest(".ds-card"))];
      periodParts(ctx, state).forEach((part, i) => swap(old[i], part));
    }),
    render(ctx, view, state = {}) {
      const walk = (title, subtitle, trailingContent) => ({ title, subtitle, lines: "two", trailing: "value", trailingContent });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Stats", actions: [] }),
        bottomBar: tabs(ctx, 2),
        content: column(ctx, [
          wide(ctx, ctx.render("banner", { tone: "info", message: "You are 3 walks from your monthly goal.", action: "button", actionLabel: "View goal" }), { flush: "top" }),
          periodControl(ctx, state, Object.keys(PERIODS)),
          ...periodParts(ctx, state),
          ctx.render("card", { emphasis: "plain", title: "Monthly goal", body: "", content: group(ctx, [ctx.render("progressBar", { value: 0.75, accessibilityLabel: "Monthly goal" }), text(ctx, "caption", "9 of 12 walks", "muted")]) }),
          ctx.render("card", { emphasis: "plain", title: "", body: "", content: split(ctx, [row(ctx, [ctx.render("progressRing", { size: "medium", value: 0.4, label: "40%" }), group(ctx, [text(ctx, "heading", "Weekly streak"), text(ctx, "caption", "2 of 5 days", "muted")], "xxs")], "lg")], [ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "info", accessibilityLabel: ABOUT_STREAK })]) }),
          section(ctx, "Recent", [rows(ctx, [walk("Morning walk", "Today", "4.2 km"), walk("Hill path", "Monday", "5.1 km"), walk("Canal at dusk", "Last week", "3.6 km")])]),
          ctx.render("emptyState", { kind: "empty", glyph: "inbox", title: "No shared walks yet", body: "Invite a friend to see their walks here.", actionLabel: "Invite" }),
        ]),
      });
    },
  });

  /* ---------- Guide ---------- */
  defineScreen({
    id: "guide",
    title: "Guide",
    summary: "One long text, written in Markdown, with everything a text can hold.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "Guide", leading: "back", actions: [{ glyph: "share", label: "Share" }] }),
      content: ctx.render("renderedMarkdown", { document: window.DSLibrary.sampleDocument("guide"), imageLabel: "Image" }),
    }),
  });

  /* ---------- Walk log ---------- */
  const WALKS = [["Morning walk", "2025-06-14", 4.2, 52, 38], ["Bakery and back", "2025-06-13", 2.6, 31, 12], ["River bend", "2025-06-12", 3.6, 43, 25], ["Canal at dusk", "2025-06-10", 2.9, 36, 9], ["Hill path", "2025-06-09", 5.1, 80, 128], ["Old town loop", "2025-06-07", 6.8, 110, 74], ["Harbour and back", "2025-06-05", 2.9, 35, 8], ["Lake shore", "2025-06-03", 4.4, 55, 21], ["Lighthouse road", "2025-06-01", 7.2, 120, 96], ["Pine ridge", "2025-05-31", 8.3, 151, 240], ["Market round", "2025-05-29", 1.9, 26, 6], ["Two bridges", "2025-05-27", 3.8, 47, 18], ["Orchard lane", "2025-05-25", 5.6, 71, 63], ["Long way home", "2025-05-24", 9.4, 136, 87], ["Mill pond", "2025-05-22", 2.2, 29, 11], ["North beach", "2025-05-20", 6.1, 88, 15]];
  const SORTS = [(w) => w[0], (w) => w[1], (w) => w[2], (w) => w[3], (w) => w[4], (w) => (w[2] / w[3]) * 60];
  const clock = (minutes) => (minutes < 60 ? `${minutes} min` : `${Math.floor(minutes / 60)} h${minutes % 60 ? ` ${minutes % 60} min` : ""}`);
  const walkTable = (ctx, state) => {
    const sort = state.sort ?? { column: 1, direction: "descending" }, of = SORTS[sort.column], way = sort.direction === "ascending" ? 1 : -1;
    const list = [...WALKS].sort((a, b) => (of(a) < of(b) ? -way : of(a) > of(b) ? way : 0));
    return ctx.render("table", {
      accessibilityLabel: "Walks", sort, columns: [["Walk"], ["Date"], ["Distance", "number"], ["Time", "number"], ["Climb", "number"], ["Speed", "number"]].map(([label, align]) => ({ label, align, sortable: true })),
      rows: list.map((w) => [w[0], `${+w[1].slice(8)} ${w[1].slice(5, 7) === "06" ? "Jun" : "May"}`, `${w[2].toFixed(1)} km`, clock(w[3]), `${w[4]} m`, `${SORTS[5](w).toFixed(1)} km/h`]),
    });
  };
  /** Sorts the table where it stands: the same place across, and focus on the same header. */
  const sortWalks = ({ el, ctx, state, swap }) => el.addEventListener("ds-sort", (e) => {
    const old = e.target, left = old.firstElementChild.scrollLeft, focused = old.contains(document.activeElement);
    state.sort = e.detail;
    const next = swap(old, walkTable(ctx, state));
    next.firstElementChild.scrollLeft = left;
    if (focused) next.querySelector(`[data-column="${e.detail.column}"]`).focus({ preventScroll: true });
  });
  defineScreen({
    id: "walks",
    title: "Walk log",
    summary: "A long table with more columns than fit. Tap a header to sort by it.",
    resume: sortWalks,
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "Walk log", leading: "back", actions: [{ glyph: "filter", label: "Filter" }] }),
      content: column(ctx, [text(ctx, "caption", `${WALKS.length} walks, ${WALKS.reduce((n, w) => n + w[2], 0).toFixed(1)} km`, "muted"), walkTable(ctx, state)]),
    }),
  });

  /* ---------- Plan a walk ---------- */
  const PLAN_STOPS = [["Ferry steps", "Meet by the ticket office"], ["Harbour light", "Ring the bell"], ["Fish market", "Closed on Mondays"], ["Corner bakery", "Coffee, 20 minutes"], ["Old bridge", "Best view of the river"], ["Boathouse", "Benches in the shade"], ["Rose garden", "Open until six"], ["Tram stop", "Line 4 goes back to town"]];
  const planFacts = (ctx, { day = "2025-06-14", time = "09:30", order = PLAN_STOPS.map((_, i) => i) }) => rows(ctx, [["Start", `${new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "long", timeZone: "UTC" }).format(new Date(`${day}T00:00:00Z`))}, ${time}`], ["From", PLAN_STOPS[order[0]][0]], ["To", PLAN_STOPS[order.at(-1)][0]]].map(([key, value]) => ({ key, value })));
  /** The lines at the top follow the picker and the list. */
  const followPlan = ({ el, ctx, state, swap }) => {
    const again = () => swap(el.querySelector(".ds-listGroup"), planFacts(ctx, state));
    el.addEventListener("ds-change", (e) => { state.day = e.detail.value; state.time = e.detail.time; again(); });
    el.addEventListener("ds-reorder", ({ detail: { from, to } }) => { const order = state.order ?? PLAN_STOPS.map((_, i) => i); order.splice(to, 0, ...order.splice(from, 1)); state.order = order; again(); });
  };
  defineScreen({
    id: "plan",
    title: "Plan a walk",
    summary: "A day, a time and stops to put in order.",
    on: { "Save plan": (screen) => screen.say("Plan saved", { tone: "success" }) },
    resume: followPlan,
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "Plan a walk", leading: "back", actions: [] }),
      bottomBar: ctx.render("toolbar", { placement: "bottom", accessibilityLabel: "Plan", content: ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: "Plan", buttons: [{ label: "Save plan" }] }) }),
      content: column(ctx, [
        planFacts(ctx, state),
        section(ctx, "When", [ctx.render("dateTimePicker", { kind: "dateTime", value: "2025-06-14", time: "09:30", min: "2025-06-12", max: "2025-09-30", accessibilityLabel: "Day of the walk" })]),
        section(ctx, "Stops", [ctx.render("reorderableList", { accessibilityLabel: "Stops", rows: PLAN_STOPS.map(([title, subtitle]) => ({ title, subtitle, lines: "two" })) })]),
      ]),
    }),
  });

  /* ---------- Settings ---------- */
  defineScreen({
    id: "settings",
    on: { Units: units, "Delete account": (screen) => screen.open("delete") },
    overlays: { delete: { draw: deleteAccount, on: { Cancel: shutOnly } } },
    title: "Settings",
    summary: "Every kind of control on one page.",
    render(ctx, view, state = {}) {
      const toggle = (title, state) => ({ title, trailing: "control", trailingContent: ctx.render("switch", { state, accessibilityLabel: title }) });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Settings", leading: "back", actions: [] }),
        content: column(ctx, [
          rows(ctx, [{ title: "Sam Rivera", subtitle: "sam@example.com", lines: "two", leading: "avatar", leadingContent: "SR", trailing: "chevron" }]),
          section(ctx, "Walking", [rows(ctx, [{ title: "Units", trailing: "value", trailingContent: unit(state) }, toggle("Voice guidance", "on"), toggle("Pause at crossings", "off")])]),
          section(ctx, "Pace", [ctx.render("slider", { kind: "stepped", steps: 5, range: [1, 5], value: 3, accessibilityLabel: "Pace" }), row(ctx, [ctx.render("stepper", { value: 4, accessibilityLabel: "Rest stops" }), text(ctx, "caption", "Rest stops", "muted")], "md")]),
          section(ctx, "Map style", [ctx.render("radioGroup", { state: "selected", options: ["Standard", "Satellite", "Terrain"], accessibilityLabel: "Map style" })]),
          section(ctx, "Notifications", [group(ctx, [["checked", "Weekly summary"], ["unchecked", "Friend activity"], ["indeterminate", "Route updates"]].map(([state, label]) => ctx.render("checkbox", { state, label })), "none")]),
          ctx.render("formField", { label: "Home area", helper: "", input: ctx.render("select", { state: "filled", value: "Riverside", options: ["Riverside", "Old town", "Hillside"] }) }),
          ctx.render("formField", { label: "About you", requirement: "optional", helper: "", input: ctx.render("textArea", { state: "empty", placeholder: "Tell friends what you like to walk", limit: 0 }) }),
          ctx.render("inlineNotice", { tone: "warning", title: "Location is off", body: "Turn it on to record walks.", action: "link", actionLabel: "Open settings" }),
          ctx.render("buttonGroup", { axis: "stack", distribution: "fill", accessibilityLabel: "Account", buttons: [{ label: "Sign out", emphasis: "secondary" }, { label: "Delete account", emphasis: "danger" }] }),
        ]),
      });
    },
  });

  /* ---------- Offline maps ---------- */
  const MAPS = [["Harbour towns", "Updated today", "84 MB"], ["Old town", "Updated last week", "31 MB"], ["Hill country", "Updated in May", "212 MB"], ["Lake shore", "Updated in April", "96 MB"], ["River valley", "Updated in March", "58 MB"], ["Forest edge", "Updated in March", "47 MB"]];
  const checked = (ctx, state) => text(ctx, "caption", state.checked ? "Checked just now" : "Checked this morning", "muted");
  /** Takes a map off the list. `row` is its row, or a row of the same name. */
  const removeMap = (screen, name) => {
    const { el, state } = screen, item = [...el.querySelectorAll(".ds-swipeActions")].find((x) => x.querySelector(".ds-listItem-title").textContent === name), all = [...el.querySelectorAll(".ds-swipeActions")], at = all.indexOf(item);
    state.gone = [...(state.gone ?? []), name];
    const line = item.closest(".ds-listGroup-row"), rule = line.previousElementSibling ?? line.nextElementSibling;
    if (rule?.matches(".ds-listGroup-line")) rule.remove();
    line.remove();
    screen.refocus((all[at + 1] ?? all[at - 1])?.querySelector(".ds-listItem"));
    screen.say(`${name} removed`, { action: "Undo" });
  };
  const mapOf = (target) => target.closest(".ds-swipeActions").querySelector(".ds-listItem-title").textContent;
  defineScreen({
    id: "offline",
    title: "Offline maps",
    summary: "A path back up, notices in order of urgency, and rows to swipe, hold and pull.",
    on: { Update: (screen, button) => screen.say(`Updating ${mapOf(button)}`), Remove: (screen, button) => removeMap(screen, mapOf(button)) },
    overlays: { map: contextMenu([[{ label: "Open", glyph: "map" }, { label: "Update", glyph: "refresh" }, { label: "Share", glyph: "share" }], [{ label: "Remove", glyph: "trash", danger: true }]], MAPS[0][0], {
      Update: (screen) => { const name = screen.about(); screen.close(); screen.say(`Updating ${name}`); },
      Remove: (screen) => { const name = screen.about(); screen.close(); removeMap(screen, name); },
    }) },
    held: heldBy(MAPS.map(([title]) => title), "map"),
    resume: (screen) => screen.el.addEventListener("ds-refresh", (e) => {
      e.preventDefault();
      setTimeout(() => {
        if (!e.target.isConnected) return;
        window.DSLibrary.components.get("pullToRefresh").done(e.target);
        screen.state.checked = true;
        const line = screen.el.querySelector(".ds-pullToRefresh-content > .ds-stack > .ds-text");
        if (line) screen.swap(line, checked(screen.ctx, screen.state));
      }, 1500);
    }),
    render(ctx, view, state = {}) {
      const map = ([title, subtitle, trailingContent]) => ctx.render("swipeActions", { state: "resting", fullSwipe: true, leading: [{ glyph: "refresh", label: "Update", tone: "accent" }], trailing: [{ glyph: "share", label: "Share" }, { glyph: "trash", label: "Remove", tone: "danger" }], row: ctx.render("listItem", { title, subtitle, lines: "two", leading: "icon", leadingContent: "map", trailing: "value", trailingContent }) });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Offline maps", leading: "back", actions: [] }),
        content: ctx.render("pullToRefresh", { state: "idle", content: column(ctx, [
          ctx.render("breadcrumbs", { items: ["Routes", "Northern coast", "Day trips", "Offline maps"] }),
          ctx.render("statusStack", { visible: 2, notices: [
            { tone: "info", dismissible: true, title: "Maps update on Wi-Fi only", body: "You can change this in Settings." },
            { tone: "danger", dismissible: true, title: "Old town did not download", body: "Check the connection.", action: "link", actionLabel: "Try again" },
            { tone: "warning", dismissible: true, title: "Storage is almost full", body: "Remove maps you no longer need." },
          ] }),
          section(ctx, "Downloaded", [rows(ctx, MAPS.filter(([title]) => !state.gone?.includes(title)).map(map))]),
          checked(ctx, state),
        ]) }),
      });
    },
  });

  /* ---------- Photos ---------- */
  const PHOTOS = [["sample:1", "Hills from the old bridge"], ["sample:3", "The shore at first light"], ["sample:5", "Lit windows by the market"], ["sample:2", "Hills on the way back"], ["sample:4", "Low tide at the boathouse"], ["sample:6", "The last street before home"]];
  const showPhoto = (i) => (screen) => { screen.state.photo = i; screen.open("viewer"); };
  defineScreen({
    id: "photos",
    title: "Photos",
    summary: "A grid of pictures that open one by one.",
    on: Object.fromEntries(PHOTOS.map(([, name], i) => [name, showPhoto(i)])),
    overlays: { viewer: { draw: (ctx, state) => ctx.render("imageViewer", { state: "open", framed: false, title: "Photos", current: (state.photo ?? 0) + 1, pictures: PHOTOS.map(([source, label]) => ({ source, label })), actions: [{ glyph: "share", label: "Share" }] }) } },
    render(ctx) {
      const part = (title, list) => section(ctx, title, [ctx.render("grid", { columns: "three", items: list.map(([source, accessibilityLabel]) => tile(ctx, { source, accessibilityLabel })) })]);
      return screen(ctx, { topBar: ctx.render("topBar", { title: "Photos", leading: "back", actions: [] }), content: column(ctx, [part("On the way out", PHOTOS.slice(0, 3)), part("On the way back", PHOTOS.slice(3))]) });
    },
  });

  /* ---------- Code ---------- */
  const WRONG = "000000";
  const codeField = (ctx, state) => ctx.render("formField", { label: "Code", helper: "It is valid for ten minutes.", state: state.wrong ? "error" : "enabled", error: "That code is not right. Try again.", input: ctx.render("codeInput", { state: state.wrong ? "error" : "empty", value: state.wrong ? WRONG : "" }) });
  defineScreen({
    id: "verify",
    title: "Enter a code",
    summary: "One field for a code sent by email.",
    // Any six digits are right but one, so both ends can be seen.
    resume: (screen) => {
      const { el, state, ctx, swap, say } = screen;
      el.addEventListener("ds-complete", (e) => {
        if (e.detail !== WRONG) { say("Signed in", { tone: "success" }); return; }
        state.wrong = true;
        swap(e.target.closest(".ds-formField"), codeField(ctx, state)).querySelector("input").focus();
      });
      // Typing again is a new try. The digit that filled the field ends here too, on the part that was just replaced.
      el.addEventListener("input", (e) => {
        const field = state.wrong && e.isTrusted && e.target.isConnected && e.target.closest(".ds-codeInput")?.closest(".ds-formField");
        if (!field) return;
        state.wrong = false;
        const { value } = e.target, input = swap(field, codeField(ctx, state)).querySelector("input");
        input.value = value;
        input.dispatchEvent(new Event("input", { bubbles: true }));
        input.focus();
      });
    },
    on: { Continue: (screen) => { const { el, say } = screen, input = el.querySelector(".ds-codeInput input"); if (input.value.length < 6) input.focus(); else if (!screen.state.wrong) say("Signed in", { tone: "success" }); } },
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leading: "back", actions: [] }),
      content: ctx.render("readableColumn", { width: "narrow", content: column(ctx, [
        ctx.render("pageHeader", { size: "large", eyebrow: "", glyph: "mail", title: "Check your email", subtitle: "Enter the six digits sent to sam@example.com." }),
        codeField(ctx, state),
        ctx.render("button", { width: "fill", label: "Continue" }),
        ctx.render("link", { placement: "standalone", label: "Send a new code" }),
      ]) }),
    }),
  });

  /* ---------- Saved, on any window ---------- */
  const PLACES = [
    { title: "Harbour and back", subtitle: "2.9 km, 35 min", tags: [["Easy", "success"], ["Step free", "neutral"]], body: "Out along the harbour wall to the light, and back past the fish market. Flat all the way.", stats: [["2.9 km", "Distance"], ["35 min", "Walking time"], ["12 m", "Climb"], ["4", "Times walked"]], stops: ["Ferry steps", "Harbour light", "Fish market"], source: "sample:1" },
    { title: "Hill path", subtitle: "5.1 km, 1 h 20 min", tags: [["Steady", "warning"]], body: "Up through the pines to the flat rock where the whole bay opens up. Good shoes, and water.", stats: [["5.1 km", "Distance"], ["1 h 20", "Walking time"], ["240 m", "Climb"], ["2", "Times walked"]], stops: ["Mill gate", "Pine steps", "Flat rock"], source: "sample:3" },
    { title: "Canal at dusk", subtitle: "3.6 km, 45 min", tags: [["Easy", "success"], ["Dog friendly", "neutral"]], body: "The towpath as the lamps come on, under six bridges to the old lock.", stats: [["3.6 km", "Distance"], ["45 min", "Walking time"], ["5 m", "Climb"], ["7", "Times walked"]], stops: ["Boat yard", "Six bridges", "Old lock"], source: "sample:5" },
    { title: "Old town loop", subtitle: "6.8 km, 1 h 50 min", tags: [["Steady", "warning"]], body: "Cobbled lanes, two viewpoints and a bakery halfway round.", stats: [["6.8 km", "Distance"], ["1 h 50", "Walking time"], ["95 m", "Climb"], ["1", "Times walked"]], stops: ["Clock gate", "Upper terrace", "Corner bakery"], source: "sample:2" },
    { title: "Lake shore", subtitle: "4.4 km, 55 min", tags: [["Easy", "success"]], body: "Reeds on one side and orchards on the other, with a bench wherever you want one.", stats: [["4.4 km", "Distance"], ["55 min", "Walking time"], ["18 m", "Climb"], ["3", "Times walked"]], stops: ["Reed pier", "Orchard bench", "Boat house"], source: "sample:4" },
    { title: "Lighthouse road", subtitle: "7.2 km, 2 h", tags: [["Long", "danger"]], body: "The long way out over the headland. The wind is part of it.", stats: [["7.2 km", "Distance"], ["2 h", "Walking time"], ["130 m", "Climb"], ["0", "Times walked"]], stops: ["Last bus stop", "Headland", "Lighthouse"], source: "sample:6" },
  ];
  const PLACE_TABS = [{ glyph: "pin", label: "Routes" }, { glyph: "bookmark", label: "Saved" }, { glyph: "chart", label: "Stats", badge: 3 }, { glyph: "user", label: "Profile" }];
  const placePage = (ctx, i) => {
    const p = PLACES[i];
    return ctx.render("screenScaffold", {
      accessibilityLabel: p.title,
      topBar: ctx.render("topBar", { title: "", leading: "back", actions: [{ glyph: "share", label: "Share" }, { glyph: "more", label: "More" }] }),
      content: ctx.render("readableColumn", { width: "narrow", content: column(ctx, [
        ctx.render("image", { ratio: "wide", source: p.source, accessibilityLabel: p.title }),
        ctx.render("pageHeader", { eyebrow: "", glyph: "", title: p.title, subtitle: p.subtitle }),
        tags(ctx, p.tags),
        text(ctx, "body", p.body),
        row(ctx, [ctx.render("button", { label: "Start walk", leadingIcon: "play" }), ctx.render("button", { emphasis: "secondary", label: "Edit" })]),
        ctx.render("grid", { columns: "two", items: p.stats.map(([value, label]) => ctx.render("statTile", { value, label, trend: "none", delta: "" })) }),
        section(ctx, "Stops", [rows(ctx, p.stops.map((title) => ({ title, leading: "icon", leadingContent: "target" })))]),
      ]) }),
    });
  };
  const paneOf = (el) => el.querySelector(".ds-splitPane");
  /** The chosen row shows as selected only while its page is beside it. */
  const markPlace = ({ el, state }) => el.querySelectorAll(".ds-splitPane-primary .ds-listGroup .ds-listItem").forEach((x, i) => {
    const chosen = i === (state.place ?? 0), on = chosen && !paneOf(el).hasAttribute("data-stacked"), hit = x.matches("button") ? x : x.querySelector(".ds-listItem-hit");
    hit?.toggleAttribute("data-chosen", chosen); // Where focus goes when the divider goes.
    x.dataset.state = on ? "selected" : "enabled";
    if (on) hit?.setAttribute("aria-current", "true"); else hit?.removeAttribute("aria-current");
  });
  const openPlace = (i) => (screen, target) => {
    const { el, ctx, state, swap } = screen;
    if (i !== (state.place ?? 0)) { state.place = i; swap(el.querySelector(".ds-splitPane-secondary > .ds-screenScaffold"), placePage(ctx, i)); }
    markPlace(screen);
    paneOf(el).pane.show("secondary", target);
  };
  const placesMenu = (ctx) => ctx.render("navigationDrawer", {
    state: "open", framed: false, selected: 1,
    header: ctx.render("listItem", { title: "Sam Rivera", subtitle: "sam@example.com", lines: "two", leadingSlot: ctx.render("avatar", { size: "large", initials: "SR", accessibilityLabel: "" }) }),
    sections: [{ items: PLACE_TABS }, { title: "Collections", items: ["Weekend walks", "With the dog", "Rainy days"].map((label) => ({ glyph: "folder", label })) }],
    footer: ctx.render("button", { emphasis: "secondary", size: "compact", leadingIcon: "settings", label: "Settings" }),
  });
  const openMenu = (screen) => screen.open("menu");
  defineScreen({
    id: "saved",
    sizes: ["wide", "phone"],
    fixed: true,
    title: "Saved",
    summary: "A list and its page side by side with a rail, or one at a time over a tab bar.",
    on: { ...onRoute, ...Object.fromEntries(PLACES.map(({ title }, i) => [title, openPlace(i)])), "Open menu": openMenu, Menu: openMenu },
    overlays: { menu: { draw: placesMenu, light: true }, ...routeOverlays },
    resume: (screen) => { markPlace(screen); paneOf(screen.el).addEventListener("ds-stacked", () => markPlace(screen)); },
    render(ctx, view, state = {}) {
      return screen(ctx, {
        placement: "fill",
        side: ctx.render("navigationRail", {
          items: PLACE_TABS, selected: 1,
          header: ctx.render("iconButton", { emphasis: "tertiary", glyph: "menu", accessibilityLabel: "Open menu" }),
          footer: ctx.render("iconButton", { emphasis: "tertiary", glyph: "settings", accessibilityLabel: "Settings" }),
        }),
        bottomBar: tabs(ctx, 1),
        content: ctx.render("splitPane", {
          label: "Width of the list",
          primary: ctx.render("screenScaffold", {
            accessibilityLabel: "Saved routes",
            topBar: ctx.render("topBar", { title: "Saved", leading: "menu", actions: [{ glyph: "filter", label: "Filter" }] }),
            content: column(ctx, [ctx.render("searchField", { state: "empty", placeholder: "Search saved routes" }), rows(ctx, PLACES.map((p, i) => ({ title: p.title, subtitle: p.subtitle, lines: "two", leading: "icon", leadingContent: "pin", ...(i === (state.place ?? 0) ? { state: "selected" } : {}) })))]),
          }),
          secondary: placePage(ctx, state.place ?? 0),
        }),
      });
    },
  });

  /* ---------- Overlays ---------- */
  const OVERLAYS = {
    bottomSheet: (ctx) => screen(ctx, route(ctx), shareSheet(ctx)),
    dialog: (ctx) => screen(ctx, route(ctx), deleteRoute(ctx)),
    menu: (ctx) => screen(ctx, route(ctx), routeMenu(ctx)),
    snackbar: (ctx) => screen(ctx, route(ctx, { floating: ctx.render("snackbar", { tone: "success", message: "Route saved", action: "button", actionLabel: "Undo" }) })),
    tooltip: (ctx) => screen(ctx, route(ctx, { share: ctx.render("tooltip", { edge: "below", state: "shown", framed: false, text: "Share route", anchor: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "share", accessibilityLabel: "Share" }) }) })),
  };
  defineScreen({
    id: "overlays",
    title: "Overlays",
    summary: "The route screen with one overlay open.",
    fixed: true, // An overlay lies on one phone height, so the whole-page capture does not apply.
    views: Object.keys(OVERLAYS),
    render: (ctx, view, state = {}) => (state.closed ? screen(ctx, route(ctx)) : (OVERLAYS[view] ?? OVERLAYS.bottomSheet)(ctx)),
  });

  /* ---------- Reference screens ---------- */
  // Each follows the layout of a real app's screen, to test how close a style gets. The text is ours.
  const center = (html) => `<div class="screen-center">${html}</div>`;
  const inset = (part, html) => `<div class="screen-inset" style="--part:${part}">${html}</div>`;

  defineScreen({
    id: "refLinear",
    group: "reference",
    title: "Project page",
    summary: "Made for Linear, dark. Dense plain rows under pill tabs.",
    render(ctx) {
      const icon = (glyph, tone) => ctx.render("icon", { glyph, tone, size: "medium", fill: "solid" });
      const MARKS = { on: ["success", "check", "On track"], risk: ["warning", "clock", "At risk"], off: ["danger", "chevronDown", "Off track"] };
      const project = ([glyph, tone, title, mark]) => { const [markTone, leadingIcon, accessibilityLabel] = MARKS[mark]; return { title, leadingSlot: icon(glyph, tone), trailingSlot: ctx.render("tag", { tone: markTone, leadingIcon, label: "", accessibilityLabel }) }; };
      const projects = (title, list) => group(ctx, [ctx.render("sectionHeader", { title }), rows(ctx, list.map(project))], "none"); // Dense: the header sits right on its rows.
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "plus", label: "Add" }, { glyph: "more", label: "More" }] }),
        bottomBar: ctx.render("tabBar", { labels: "none", selected: 3, items: [{ glyph: "inbox", label: "Inbox" }, { glyph: "search", label: "Search" }, { glyph: "bolt", label: "Pulse" }, { glyph: "send", label: "Projects" }] }) + ctx.render("fab", { label: "icon", glyph: "edit", labelContent: "New issue" }),
        content: column(ctx, [
          ctx.render("pageHeader", { icon: "beside", eyebrow: "P-18", glyph: "globe", title: "Open the harbour routes", subtitle: "" }),
          scrolling(ctx, "tabs", { width: "scroll", selected: 2, accessibilityLabel: "Project", items: ["Overview", "Activity", "Projects", "Top Priority"].map((label) => ({ label })) }),
          projects("In Progress", [["bolt", "warning", "Low-battery route saving", "on"], ["phone", "default", "Offline maps - Coast pilot", "on"], ["pin", "accent", "Live Walk Sharing with Friends", "on"], ["card", "info", "Regional ticket prices", "off"], ["send", "accent", "Island launch", "on"], ["calendar", "danger", "Planned Group Walks", "risk"]]),
          projects("Discovery", [["globe", "success", "Clearer turn-by-turn view", "on"]]),
          projects("Idea", [["chart", "muted", "Yearly summary for guides and their groups", "on"]]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refSpotify",
    on: { row: chooseTrack, Play: play, Pause: play },
    group: "reference",
    title: "Playlist",
    summary: "Made for Spotify, dark. A cover, round actions, chips and tracks.",
    render(ctx, view, state = {}) {
      const button = (glyph, accessibilityLabel, emphasis = "tertiary", size = "regular") => ctx.render("iconButton", { glyph, accessibilityLabel, emphasis, size });
      const track = ([title, subtitle, source], i) => ({ title, subtitle, pressable: true, lines: "two", state: i === (state.track ?? 0) ? "selected" : "enabled", leadingSlot: ctx.render("image", { source, ratio: "square", accessibilityLabel: "Cover" }), trailing: "control", trailingContent: button("more", `More for ${title}`, "tertiary", "compact") });
      return screen(ctx, {
        wash: "#2B2D5B", // The cover's sky.
        content: column(ctx, [
          inset("73%", ctx.render("image", { source: "sample:2", ratio: "square", accessibilityLabel: "Playlist cover" })),
          group(ctx, [text(ctx, "title", "Slow Trains"), row(ctx, [ctx.render("avatar", { size: "tiny", content: "image", source: "sample:5", initials: "RO", accessibilityLabel: "Robin" }), text(ctx, "label", "Robin")]), row(ctx, [ctx.render("icon", { glyph: "globe", size: "small", tone: "muted" }), text(ctx, "caption", "1h 52m", "muted")])]),
          split(ctx, [button("download", "Download"), button("user", "Invite"), button("more", "More")], [button("refresh", "Shuffle"), playButton(ctx, state)], { startGap: "none", glyphEdge: "start" }),
          scrolling(ctx, "chips", { selection: "none", layout: "scroll", accessibilityLabel: "Playlist tools", items: [["Add", "plus"], ["Mix", "sliders"], ["Edit", "list"], ["Sort", "filter"], ["Name", "edit"]].map(([label, leadingIcon]) => ({ label, leadingIcon })) }),
          rows(ctx, [["Platform Nine", "THE LAST BUS", "sample:3"], ["Window", "Paper Harbour", "sample:4"], ["Night Ferry", "Low Tide Club", "sample:6"], ["Two Stops Early", "Fern and Fox", "sample:1"]].map(track)),
        ]),
      });
    },
  });

  /** The face of an invented payment card: its mark and name, the chip, the holder. */
  const payCard = (ctx) => `<div class="screen-payCard">${split(ctx, [ctx.render("icon", { glyph: "card", size: "large", tone: "inverse" })], [text(ctx, "heading", "Trail", "inverse")])}<div class="screen-chip">${ctx.render("surface", { level: "raised", corner: "xs", content: "" })}</div>${text(ctx, "label", "ROBIN OAKES", "inverse")}</div>`;
  defineScreen({
    id: "refWise",
    group: "reference",
    title: "Cards",
    summary: "Made for Wise, light. One card, three actions and a Tab Bar.",
    render(ctx) {
      const action = ([glyph, accessibilityLabel]) => ctx.render("iconButton", { emphasis: "primary", label: "below", glyph, accessibilityLabel });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Cards", actions: [ctx.render("fab", { size: "small", label: "extended", glyph: "", labelContent: "Order a card" })] }),
        bottomBar: ctx.render("tabBar", { selected: 0, items: [["home", "Home"], ["card", "Card"], ["user", "Recipients"], ["send", "Payments"]].map(([glyph, label]) => ({ glyph, label })) }),
        content: ctx.stack([
          inset("85%", ctx.render("surface", { level: "inverse", corner: "md", content: payCard(ctx) })),
          center(row(ctx, [text(ctx, "bodyStrong", "Physical card"), text(ctx, "bodyStrong", "•••• 2718")], "lg")),
          inset("90%", ctx.render("grid", { columns: "three", items: [["grid", "Show PIN"], ["card", "Card details"], ["lock", "Freeze card"]].map(action) })),
          section(ctx, "Manage card", [rows(ctx, [{ title: "Manage payment methods", leading: "icon", leadingContent: "settings", trailing: "chevron" }])]),
        ], { gap: "xxl" }),
      });
    },
  });

  const permissionSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Permission requested", leadingAction: { label: "Deny", emphasis: "danger" }, actions: [{ label: "Always", emphasis: "secondary" }, { label: "Allow once" }], content: group(ctx, [
    text(ctx, "body", "Run a command", "muted"),
    ctx.render("codeSnippet", { kind: "block", code: "bun run db:reset\nbun test auth" }),
    text(ctx, "caption", "Always allows bun * in this project, from now on.", "subtle"),
    ctx.render("actionTile", { layout: "inline", glyph: "mic", label: "Say what to do instead", caption: "" }),
  ]) });
  defineScreen({
    id: "refHex",
    group: "reference",
    on: { Review: (screen) => screen.open("permission") },
    overlays: { permission: { draw: permissionSheet, light: true, on: { Deny: shutOnly, Always: shutOnly, "Allow once": shutOnly } } },
    title: "Talk",
    summary: "Made for Hex, light. One large sentence between two quiet bars.",
    render(ctx) {
      const button = (glyph, accessibilityLabel, emphasis, glyphFill) => ctx.render("iconButton", { glyph, accessibilityLabel, emphasis, glyphFill });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Needs input", status: "warning", actions: [{ glyph: "target", label: "Goal" }, { glyph: "settings", label: "Settings" }] }),
        bottomBar: ctx.render("toolbar", { accessibilityLabel: "Talk", content: button("paperclip", "Attach", "tertiary") + ctx.render("fab", { label: "extended", width: "fill", glyph: "mic", labelContent: "Hold to talk" }) + button("stop", "Stop", "danger", "solid") }),
        placement: "center",
        content: ctx.stack([
          column(ctx, [text(ctx, "caption", "Waiting for you · Login screen rewrite", "subtle"), text(ctx, "display", "The auth tests need a clean database. Waiting for your approval."), text(ctx, "body", "Next: Then run the auth tests.", "muted")]),
          ctx.render("meter", { kind: "segments", segments: 4, label: "4 of 4 · Auth tests", value: 0.75, valueText: "" }),
          split(ctx, [ctx.render("statusLabel", { tone: "success", label: "1 running" }), ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "Details", trailingIcon: "chevronRight" })], [ctx.render("icon", { glyph: "refresh", size: "small", tone: "muted" }), text(ctx, "code", "now", "subtle")], { endGap: "tight" }),
          ctx.render("inlineNotice", { tone: "warning", title: "Approval needed", body: "bun run db:reset, bun test auth", action: "link", actionLabel: "Review" }),
        ], { gap: "xl" }),
      });
    },
  });

  /* Two screens of a music app, with a mini player over the Tab Bar. */
  const cover = (ctx, source, accessibilityLabel) => ctx.render("image", { source, ratio: "square", accessibilityLabel });
  const tile = (ctx, props) => ctx.render("mediaTile", { title: "", caption: "", ...props });
  const carousel = (ctx, itemWidth, accessibilityLabel, pages) => scrolling(ctx, "carousel", { kind: "peek", itemWidth, accessibilityLabel, pages });
  const musicTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["search", "Search"], ["library", "Your Library"], ["plus", "Create"]].map(([glyph, label]) => ({ glyph, label })) });
  const playerAction = (state) => ({ glyphFill: "solid", ...(state.playing ? { glyph: "pause", label: "Pause" } : { glyph: "play", label: "Play" }) });
  const playPlayer = (screen, button) => { screen.state.playing = !screen.state.playing; const { label, ...action } = playerAction(screen.state); screen.swap(button, screen.ctx.render("iconButton", { emphasis: "tertiary", accessibilityLabel: label, ...action })); };
  const NOW_PLAYING = "Now playing, Night Ferry, Low Tide Club", openPlayer = { [NOW_PLAYING]: (screen) => screen.say("Now playing · demo") };
  const player = (ctx, state) => ctx.render("miniPlayer", { source: "sample:6", title: "Night Ferry", subtitle: "Low Tide Club", accessibilityLabel: NOW_PLAYING, progress: 0.3, actions: [{ glyph: "devices", label: "Devices" }, { glyph: "plusCircle", label: "Add" }, playerAction(state)] });
  /** Parts `lg` apart, the later ones in blocks `xl` apart. */
  const blocks = (ctx, items) => ctx.stack(items, { gap: "xl" });

  const FOLLOWED = { "Low Tide Club": true };
  const followButton = (state, name) => ({ size: "compact", emphasis: "secondary", label: (state.follows?.[name] ?? FOLLOWED[name]) ? "Following" : "Follow" });
  const follow = (screen, button) => {
    const name = button.closest(".ds-listItem").querySelector(".ds-listItem-title").textContent, { state } = screen;
    state.follows = { ...state.follows, [name]: button.textContent.trim() === "Follow" };
    screen.swap(button, screen.ctx.render("button", followButton(state, name)));
  };
  defineScreen({
    id: "refSpotifySearch",
    group: "reference",
    on: { Follow: follow, Following: follow, Play: playPlayer, Pause: playPlayer, ...openPlayer },
    title: "Search results",
    summary: "Made for Spotify, dark. A quiet search field, artists to follow and rows that scroll sideways.",
    render(ctx, view, state = {}) {
      const artist = (title, avatar) => ({ title, titleIcon: "verified", titleIconLabel: "Verified", subtitle: "Artist", pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", accessibilityLabel: title, ...avatar }), trailing: "control", trailingContent: ctx.render("button", followButton(state, title)) });
      const picture = (source) => ({ content: "image", source });
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", actions: [], search: { tone: "quiet", icon: "none", state: "filled", value: "l", placeholder: "Search" }, below: ctx.render("chips", { selection: "none", layout: "scroll", accessibilityLabel: "Kinds of result", items: ["Artists", "Playlists", "Genres & Moods", "Songs", "Albums"].map((label) => ({ label })) }) }),
        bottomBar: musicTabs(ctx, 1),
        floating: player(ctx, state),
        // What starts with a Section Header stands closer to what is before it.
        content: group(ctx, [
          rows(ctx, [artist("Low Tide Club", picture("sample:6"))]),
          column(ctx, [section(ctx, "Featuring Low Tide Club", [carousel(ctx, 122, "Featuring Low Tide Club", [["sample:3", "Harbour Hours"], ["sample:5", "Low Tide Club Radio"], ["sample:2", "Slow Trains"]].map(([source, title]) => tile(ctx, { source, title })))]),
          rows(ctx, [
            artist("Lanterns", { initials: "L" }), artist("Lark", picture("sample:4")),
            { title: "Weekly Finds", subtitle: "Playlist · Made for you", pressable: true, lines: "two", leadingSlot: cover(ctx, "sample:1", "Cover"), trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "plusCircle", accessibilityLabel: "Add" }) },
            { title: "Long winter?", subtitle: "Genre", lines: "two", leadingSlot: cover(ctx, "sample:6", "Cover") },
          ])]),
          section(ctx, "Music videos", [carousel(ctx, 280, "Music videos", [["sample:2", "Slow Trains, music video"], ["sample:3", "Harbour Hours, music video"]].map(([source, accessibilityLabel]) => tile(ctx, { source, shape: "wide", accessibilityLabel })))]),
        ], "md"),
      });
    },
  });

  defineScreen({
    id: "refSpotifyHome",
    group: "reference",
    on: { Play: playPlayer, Pause: playPlayer, ...openPlayer },
    title: "Music home",
    summary: "Made for Spotify, dark. Picture tiles, one large invitation and a mini player.",
    render(ctx, view, state = {}) {
      const shortcut = ([label, source]) => ctx.render("actionTile", { layout: "inline", label, caption: "", ...(source ? { source } : { glyph: "heart", glyphFill: "solid" }) });
      return screen(ctx, {
        bottomBar: musicTabs(ctx, 0),
        floating: player(ctx, state),
        content: blocks(ctx, [
          column(ctx, [
            scrolling(ctx, "chips", { selection: "single", layout: "scroll", leading: ctx.render("avatar", { size: "small", content: "image", source: "sample:5", initials: "RO", accessibilityLabel: "Robin" }), selected: [0], accessibilityLabel: "Show", items: ["All", "Music", "Podcasts", "Audiobooks"].map((label) => ({ label })) }),
            ctx.render("grid", { columns: "two", items: [["Night Ferry Radio", "sample:6"], ["Weekly Finds", "sample:1"], ["Slow Trains", "sample:2"], ["Low Tide Club", "sample:3"], ["Liked Songs"], ["Fern and Fox Mix", "sample:4"], ["Paper Harbour", "sample:5"], ["Two Stops Early Radio", "sample:1"]].map(shortcut) }),
          ]),
          ctx.render("surface", { level: "sunken", corner: "lg", content: `<div class="screen-breath" style="--tall:220px">${group(ctx, [text(ctx, "display", "Your year in sound", "accent"), text(ctx, "body", "See which songs you and your friends share.", "accent"), ctx.render("button", { size: "compact", label: "Let's go" })])}</div>` }),
          section(ctx, "Fresh this Friday", [carousel(ctx, 164, "Fresh this Friday", [["sample:3", "New songs from Fern and Fox and Lark"], ["sample:4", "From artists you follow, plus picks for you"], ["sample:2", "The week's quiet releases"]].map(([source, caption]) => tile(ctx, { source, caption })))]),
        ]),
      });
    },
  });

  /* Two list pages of a planning app, with the bottom bar of `refLinear`. */
  const planBars = (ctx, title, selected) => ({
    topBar: ctx.render("topBar", { title, actions: [{ glyph: "compose", label: "New issue" }, { glyph: "more", label: "More" }] }),
    bottomBar: ctx.render("tabBar", { labels: "none", selected, items: [{ glyph: "inbox", label: "Inbox", badge: true }, { glyph: "pullRequest", label: "Reviews" }, { glyph: "focus", label: "My issues" }, { glyph: "chevronsUpDown", label: "Teams" }] }) + ctx.render("fab", { label: "icon", glyph: "note", labelContent: "New note" }),
  });
  const planTabs = (ctx, accessibilityLabel, items) => scrolling(ctx, "tabs", { width: "scroll", selected: 0, accessibilityLabel, items });
  const mark = (ctx, glyph, tone) => ctx.render("icon", { glyph, tone, size: "medium" });
  const dense = (ctx, title, items) => group(ctx, [ctx.render("sectionHeader", { title }), rows(ctx, items)], "none");

  defineScreen({
    id: "refLinearReviews",
    group: "reference",
    title: "Reviews",
    summary: "Made for Linear, dark. Three groups of one-line rows with their age.",
    render(ctx) {
      const part = (title, glyph, tone, list) => dense(ctx, title, list.map(([title, age]) => ({ title, leadingSlot: mark(ctx, glyph, tone), trailing: "value", trailingContent: age })));
      return screen(ctx, {
        ...planBars(ctx, "Reviews", 1),
        content: column(ctx, [
          planTabs(ctx, "Reviews", [{ label: "Created" }, { label: "To review" }]),
          part("Ready to merge", "pullRequest", "success", [["Offline map chip that never scrolls", "9d"], ["Walk Lab: say which watch is paired", "9d"], ["Watch: pair again on its own after a restart", "12d"], ["Show the safety notes on every route page", "3w"]]),
          part("Draft", "pullRequestDraft", "muted", [["#218 Route sharing with a live position", "18h"], ["Move the route catalogue to its own service", "3mo"]]),
          part("Merged", "pullRequest", "accent", [["Stop the route timeline jumping to its end", "20h"], ["#204 Keep the newest spoken words in view", "20h"], ["Log route ids only, never place names", "1d"], ["Open the last walk from the lock screen", "1d"], ["Keep the map centred when it is turned", "2d"], ["Let a saved walk finish uploading on its own", "2d"]]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refLinearIssues",
    group: "reference",
    title: "My issues",
    summary: "Made for Linear, dark. Two short groups under a tab with a filter.",
    render(ctx) {
      const part = (title, glyph, tone, list) => dense(ctx, title, list.map((title) => ({ title, leadingSlot: mark(ctx, "priority", "muted") + mark(ctx, glyph, tone) })));
      return screen(ctx, {
        ...planBars(ctx, "My issues", 2),
        content: column(ctx, [
          planTabs(ctx, "My issues", [{ label: "Assigned", trailingIcon: "filter" }, { label: "Created" }, { label: "Subscribed" }]),
          part("Todo", "circle", "default", ["Route card while it loads and when it is empty", "Pick a map from a preview with filters", "Polish the pace and climb numbers on a walk"]),
          wide(ctx, ctx.render("divider")),
          part("Backlog", "circleDashed", "muted", ["Count failed syncs by their cause"]),
        ]),
      });
    },
  });

  const newIssue = (ctx) => ctx.render("modal", { state: "open", framed: false, title: "Trail app", action: { glyph: "send", label: "Create issue", emphasis: "primary" }, actions: [], content: column(ctx, [
    ctx.render("textInput", { state: "empty", placeholder: "Issue title", accessibilityLabel: "Issue title" }),
    ctx.render("textArea", { state: "empty", placeholder: "Describe it", accessibilityLabel: "Description", limit: 0 }),
    scrolling(ctx, "chips", { selection: "none", layout: "scroll", accessibilityLabel: "Properties", items: [["Todo", "circle"], ["Priority", "priority"], ["Assignee", "user"], ["Project", "send"]].map(([label, leadingIcon]) => ({ label, leadingIcon })) }),
  ]) });
  /** The sidebar of the same app on a wide window. */
  const planSide = (ctx) => ctx.render("navigationRail", {
    width: "expanded", selected: 0, toggle: true,
    header: split(ctx, [ctx.render("avatar", { size: "small", initials: "TR", accessibilityLabel: "" }), text(ctx, "bodyStrong", "Trail app")], [ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "sliders", accessibilityLabel: "Change the sidebar" })]),
    items: [["inbox", "Inbox", 1], ["focus", "My issues"], ["pullRequest", "Reviews"], ["bolt", "Pulse"], ["star", "Favourites"], ["send", "Projects"], ["verified", "Releases"], ["target", "Initiatives"], ["grid", "Views"], ["users", "Teams"], ["settings", "Settings"], ["search", "Search"]].map(([glyph, label, badge]) => ({ glyph, label, badge })),
  });
  defineScreen({
    id: "refLinearInbox",
    sizes: ["phone", "wide"],
    group: "reference",
    title: "Inbox",
    summary: "Made for Linear, dark. Updates in two lines, one of them swiped open.",
    on: { "New issue": (screen) => screen.open("newIssue"), Unread: (screen, button) => screen.say(`${button.closest(".ds-swipeActions").querySelector(".ds-listItem-title").textContent} is unread`) },
    overlays: { newIssue: { draw: newIssue, on: { "Create issue": (screen) => { screen.close(); screen.say("Issue created", { tone: "success" }); } } } },
    render(ctx) {
      const update = ([source, initials, title, subtitle, age], i) => ctx.render("swipeActions", { state: i === 1 ? "revealed" : "resting", edge: "leading", fullSwipe: true, leading: [{ glyph: "inbox", label: "Unread", tone: "accent" }], row: ctx.render("listItem", { title, subtitle, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", content: source ? "image" : "initials", source, initials, accessibilityLabel: "" }), trailing: "value", trailingContent: age }) });
      return screen(ctx, {
        side: planSide(ctx),
        ...planBars(ctx, "Inbox", 0),
        content: column(ctx, [
          planTabs(ctx, "Inbox", [{ label: "Priority" }, { label: "Other" }]),
          rows(ctx, [["", "TR", "Quieter alerts on group walks", "Trail bot finished: alerts now wait for a stop", "1h"], ["sample:5", "RO", "Filter routes by surface and climb", "Robin mentioned you in a comment", "3h"], ["sample:5", "RO", "Make the start page easier to scan", "New project update by Robin", "1d"], ["sample:2", "AL", "Guide pictures on the route page", "Marked as completed by Alma", "2d"], ["", "TR", "Map opens with a jump", "Trail bot needs input: keep the old zoom?", "4d"], ["sample:4", "MK", "Autumn launch plans", "Mika replied: What do you think?", "1w"], ["sample:6", "JO", "Saved filters", "Jo requested your review", "1w"]].map(update)),
        ]),
      });
    },
  });

  /* Two tabs of a money app. */
  const moneyTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["card", "Cards"], ["users", "Recipients"], ["transfer", "Payments"]].map(([glyph, label]) => ({ glyph, label })) });
  const small = (ctx, label, emphasis = "secondary", icons = {}) => ctx.render("button", { size: "compact", label, emphasis, ...icons });
  /** The notice removes itself. */
  const dismissed = { Dismiss: () => {} };

  defineScreen({
    id: "refWiseRecipients",
    group: "reference",
    on: dismissed,
    title: "Recipients",
    summary: "Made for Wise, dark. Labelled buttons in the bar, people, and a notice at the foot.",
    render(ctx) {
      const person = ([title, subtitle, initials]) => ({ title, subtitle, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", initials, accessibilityLabel: title }), trailing: "chevron" });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Recipients", leadingContent: small(ctx, "Invite", "secondary", { leadingIcon: "gift" }), actions: [small(ctx, "Add", "primary", { leadingIcon: "plus" }), small(ctx, "Upload", "secondary", { leadingIcon: "focus" })] }),
        bottomBar: moneyTabs(ctx, 2),
        placement: "spread",
        content: column(ctx, [
          `<div class="screen-end">${small(ctx, "Search", "secondary", { leadingIcon: "search" })}</div>`,
          section(ctx, "All accounts", [rows(ctx, [["Mara Pryce", "Card ending in 4410", "MP"], ["Robin Oakes", "robin@example.com", "RO"], ["Tomas Faris", "Card ending in 2087", "TF"], ["Olive Marsh", "Harbour Bank · 5521", "OM"], ["Hugo Varga", "Northern Savings · 3306", "HV"]].map(person))]),
        ]),
        foot: ctx.render("inlineNotice", { tone: "neutral", dismissible: true, media: "sample:5", title: "", body: "Find the friends who already walk with Trail.", action: "link", actionLabel: "Open your contacts" }),
      });
    },
  });

  const HIDDEN = "••••", ACCOUNTS = [["Main account", "€128.40"], ["Savings", "€0.00"]];
  const balance = (ctx, state) => text(ctx, "heading", state.hidden ? HIDDEN : "128.40 EUR");
  const balanceButton = (ctx, state) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", ...(state.hidden ? { glyph: "eye", accessibilityLabel: "Show balance" } : { glyph: "eyeOff", accessibilityLabel: "Hide balance" }) });
  const hideBalance = ({ ctx, el, state, swap }, button) => {
    state.hidden = !state.hidden;
    swap(button.parentElement.querySelector(".ds-text"), balance(ctx, state));
    el.querySelectorAll(".screen-wallet").forEach((card, i) => { card.querySelector(".ds-listItem-title").textContent = state.hidden ? HIDDEN : ACCOUNTS[i][1]; });
    swap(button, balanceButton(ctx, state));
  };
  defineScreen({
    id: "refWiseHome",
    group: "reference",
    on: { ...dismissed, "Hide balance": hideBalance, "Show balance": hideBalance },
    resume: ({ el }) => el.addEventListener("ds-page", (e) => window.DSLibrary.components.get("pageIndicator").show(el.querySelector(".ds-pageIndicator"), e.detail + 1)),
    title: "Money home",
    summary: "Made for Wise, dark. A warning, a balance, account cards and an offer.",
    render(ctx, view, state = {}) {
      const account = ([name, amount]) => ctx.render("card", { emphasis: "plain", title: "", body: "", content: `<div class="screen-wallet">${split(ctx, [text(ctx, "heading", name)], [ctx.render("icon", { glyph: "chevronRight", size: "small", tone: "muted" })])}${rows(ctx, [{ title: state.hidden ? HIDDEN : amount, leading: "icon", leadingSlot: ctx.render("icon", { glyph: "globe" }), trailing: "chevron" }])}${small(ctx, "Account details", "secondary", { leadingIcon: "bank" })}</div>` });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "", leadingContent: ctx.render("avatar", { size: "medium", initials: "RO", accessibilityLabel: "Robin Oakes", badge: { kind: "dot", tone: "danger" } }), actions: [small(ctx, "Invite friends", "primary"), small(ctx, "Do more", "secondary", { trailingIcon: "plus" })] }),
        bottomBar: moneyTabs(ctx, 0),
        content: column(ctx, [
          ctx.render("inlineNotice", { tone: "danger", emphasis: "solid", title: "Your Trail account is paused.", body: "One detail about you is still open.", action: "button", actionLabel: "Finish setting up" }),
          group(ctx, [text(ctx, "body", "Total balance", "muted"), row(ctx, [balance(ctx, state), balanceButton(ctx, state), ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "chart", accessibilityLabel: "Insights" })])], "xs"),
          scrolling(ctx, "buttonGroup", { layout: "scroll", accessibilityLabel: "Money", buttons: [{ label: "Send" }, ...["Add money", "Request"].map((label) => ({ label, emphasis: "secondary" })), { label: "Upload", emphasis: "secondary", leadingIcon: "focus" }].map((b) => ({ size: "compact", ...b })) }),
          carousel(ctx, "88%", "Accounts", ACCOUNTS.map(account)),
          center(ctx.render("pageIndicator", { count: 2, current: 1 })),
          ctx.render("inlineNotice", { tone: "info", dismissible: true, glyph: "card", title: "Order a Trail card", body: "Pay with the money you keep here." }),
        ]),
      });
    },
  });

  const CURRENCIES = [["Your currencies", [["€", "EUR"], ["£", "GBP"], ["$", "USD"], ["kr", "SEK"]]], ["All currencies", [["Fr", "CHF"], ["Kč", "CZK"], ["¥", "JPY"], ["zł", "PLN"]]]];
  defineScreen({
    id: "refWiseCurrency",
    group: "reference",
    title: "Choose a currency",
    summary: "Made for Wise, light. A large title, a search field and one choice from a long list.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { size: "large", title: "Choose a currency", leading: "back", actions: [] }),
      content: column(ctx, [
        ctx.render("searchField", { state: "empty", placeholder: "Search" }),
        ctx.render("picker", { accessibilityLabel: "Currency", value: -1, sections: CURRENCIES.map(([title, list]) => ({ title, options: list.map(([initials, label]) => ({ label, leading: ctx.render("avatar", { size: "large", initials, accessibilityLabel: "" }) })) })) }),
      ]),
    }),
  });

  defineScreen({
    id: "refLinearHome",
    group: "reference",
    title: "Teams",
    summary: "Made for Linear, dark. The places of a team as a tree that opens and closes.",
    render(ctx) {
      const place = (glyph, title, more = {}) => ({ glyph, title, ...more }), team = (title, tone, more) => place("folder", title, { tone, ...more });
      const parts = (...more) => [place("focus", "Issues"), place("refresh", "Cycles"), place("send", "Projects"), place("grid", "Views"), ...more];
      const bars = planBars(ctx, "Teams", 3), tree = (label, list) => group(ctx, [ctx.render("sectionHeader", { title: label }), ctx.render("treeRow", { accessibilityLabel: label, rows: list })], "none");
      return screen(ctx, {
        ...bars,
        content: column(ctx, [
          tree("Trail", [place("send", "Projects"), place("grid", "Views"), place("target", "Initiatives")]),
          tree("Favourites", [place("send", "Autumn launch"), place("folder", "Watch", { open: true, items: [place("focus", "Pairing on its own"), place("focus", "Pace on the wrist")] })]),
          tree("Your teams", [team("Trail app", "accent", { open: true, items: parts(place("folder", "Archive", { items: [place("send", "Spring launch")] })) }), team("Maps", "success", { items: parts() }), team("Trail watch", "warning", { items: parts() })]),
        ]),
      });
    },
  });

  const INTEREST = { "6 months": [["Jan", 2.1], ["Feb", 1.8], ["Mar", 2.64], ["Apr", 2.9], ["May", 3.12], ["Jun", 3.42]], Year: [["Jul", 0.9], ["Aug", 1.05], ["Sep", 1.2], ["Oct", 1.1], ["Nov", 1.46], ["Dec", 1.7], ["Jan", 2.1], ["Feb", 1.8], ["Mar", 2.64], ["Apr", 2.9], ["May", 3.12], ["Jun", 3.42]] };
  const interest = (ctx, state) => {
    const list = INTEREST[state.period ?? "6 months"], total = list.reduce((n, [, v]) => n + v, 0).toFixed(2);
    return ctx.render("charts", { kind: "bar", height: 160, chosen: list.length - 1, accessibilityLabel: "Interest by month", summary: `${total} EUR in ${list.length} months`, points: list.map(([label, value]) => ({ label, value, text: `${value.toFixed(2)} EUR` })) });
  };
  defineScreen({
    id: "refWiseInterest",
    group: "reference",
    title: "Interest",
    summary: "Made for Wise, light. An amount over a chart of six months.",
    resume: followPeriod(Object.keys(INTEREST), ({ el, ctx, state, swap }) => swap(el.querySelector(".ds-charts"), interest(ctx, state))),
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leading: "back", actions: [{ glyph: "info", label: "About interest" }] }),
      placement: "spread",
      content: column(ctx, [
        group(ctx, [text(ctx, "body", "Interest in June", "muted"), text(ctx, "display", "3.42 EUR"), text(ctx, "body", "0.30 EUR more than in May", "muted")], "xs"),
        interest(ctx, state),
        periodControl(ctx, state, Object.keys(INTEREST)),
        rows(ctx, [["Rate today", "2.14%"], ["Paid out", "Every month"]].map(([key, value]) => ({ key, value }))),
      ]),
      foot: ctx.render("button", { width: "fill", label: "Add money" }),
    }),
  });

  /* ---------- Reddit ---------- */
  // Three screens of a discussion app: a feed of mixed posts, a post with nested replies, and search results.
  const quick = (ctx, glyph, accessibilityLabel, emphasis = "tertiary") => ctx.render("iconButton", { size: "compact", emphasis, glyph, accessibilityLabel });
  const pill = (ctx, label, leadingIcon) => ctx.render("button", { size: "compact", emphasis: "secondary", label, leadingIcon });
  /** Who posted, where and when, over a post or a comment. `look` is an Avatar's content. */
  const byline = (ctx, name, when, look, more = {}) => split(ctx, [ctx.render("avatar", { size: "small", accessibilityLabel: "", ...look }), text(ctx, "labelSmall", name, more.quiet ? "muted" : "default"), ...(more.tag ? [ctx.render("tag", { label: more.tag })] : []), text(ctx, "caption", when, "muted")], more.quiet ? [] : [quick(ctx, "more", `More for ${name}`)], { glyphEdge: more.quiet ? "none" : "end" });
  /** The nearest to one pill with an up vote, the count and a down vote: a Button and an Icon Button, close together. */
  const postActions = (ctx, votes, replies) => split(ctx, [row(ctx, [pill(ctx, votes, "chevronUp"), quick(ctx, "chevronDown", "Vote down", "secondary")], "xs"), pill(ctx, replies, "note")], [quick(ctx, "gift", "Give an award", "secondary"), quick(ctx, "share", "Share", "secondary")]);
  const photo = (source) => ({ content: "image", source, initials: "" });
  const forumTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["users", "Groups"], ["plus", "Create"], ["bell", "Inbox"], ["user", "You"]].map(([glyph, label]) => ({ glyph, label, ...(glyph === "bell" ? { badge: 2 } : {}) })) });
  const post = (ctx, { name, when, look, title, body = [], votes, replies }) => group(ctx, [byline(ctx, name, when, look), text(ctx, "bodyStrong", title), ...body, postActions(ctx, votes, replies)]);
  /** Posts with a line from edge to edge between them. */
  const feed = (ctx, posts) => group(ctx, posts.flatMap((html, i) => (i ? [wide(ctx, ctx.render("divider")), html] : [html])));
  defineScreen({
    id: "refRedditFeed",
    group: "reference",
    title: "Discussion feed",
    summary: "Made for Reddit, light. Posts with a picture, words, a gallery, a link and a poll, each with votes and replies.",
    render(ctx) {
      const poll = [["Under the stairs", 0.46], ["On the balcony", 0.31], ["In the hall, sorry", 0.23]].map(([label, value]) => ctx.render("meter", { kind: "bar", label, value }));
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "menu", title: "", search: { state: "empty", placeholder: "Find a topic" }, actions: [ctx.render("avatar", { size: "small", ...photo("sample:5"), accessibilityLabel: "Your profile", badge: { kind: "dot", tone: "accent" } })] }),
        bottomBar: forumTabs(ctx, 0),
        content: feed(ctx, [
          post(ctx, { name: "g/hillwalking", when: "4h", look: photo("sample:1"), title: "First clear morning in three weeks", body: [ctx.render("image", { source: "sample:1", ratio: "wide", accessibilityLabel: "Hills under a low sun" })], votes: "214", replies: "81" }),
          post(ctx, { name: "g/slowbread", when: "2h", look: { initials: "SB" }, title: "Is it normal for a starter to smell of apples?", body: [text(ctx, "body", "Day nine. It doubles by lunch and then sinks again. My neighbour says to throw it out, my grandmother says to bake.", "muted")], votes: "78", replies: "42" }),
          post(ctx, { name: "g/nighttrains", when: "6h", look: photo("sample:2"), title: "Four windows, one trip north", body: [ctx.render("carousel", { kind: "paged", accessibilityLabel: "Four windows", pages: ["sample:2", "sample:4", "sample:3", "sample:6"].map((source, i) => ctx.render("image", { source, ratio: "wide", accessibilityLabel: `Window ${i + 1}` })) })], votes: "1.2k", replies: "96" }),
          post(ctx, { name: "g/smallharbours", when: "9h", look: photo("sample:3"), title: "The old ferry runs again from May", body: [ctx.render("listGroup", { header: "", footer: "", rows: [{ title: "Timetable and fares for the summer", subtitle: "harbour.example.com", lines: "two", pressable: true, leadingSlot: ctx.render("image", { source: "sample:3", ratio: "square", accessibilityLabel: "" }), trailingSlot: ctx.render("icon", { glyph: "externalLink", size: "small", tone: "muted" }) }] })], votes: "163", replies: "17" }),
          post(ctx, { name: "g/cyclecommute", when: "11h", look: { initials: "CC" }, title: "Where does your bike sleep?", body: [group(ctx, poll), text(ctx, "caption", "1,204 votes · 2 days left", "muted")], votes: "55", replies: "130" }),
        ]),
      });
    },
  });

  const REPLIES = [
    { name: "quietgravel", when: "16h", look: photo("sample:4"), votes: "75", words: "The best part is that somebody called this in the second thread and everyone told them to calm down.", replies: [
      { name: "teapotweather", when: "12h", look: { initials: "TW" }, votes: "62", voted: true, words: "I love finding those old guesses after the season ends.", replies: [
        { name: "mossandrope", when: "12h", look: photo("sample:6"), votes: "23", tag: "Author", words: "It is either a stroke of genius or the wildest idea anyone ever typed. No middle ground.", replies: [
          { name: "lanternfish", when: "9h", look: { initials: "LF" }, votes: "8", words: "Mine was the second kind." },
        ] },
      ], more: "4 more replies" },
    ] },
    { name: "northplatform", when: "14h", look: { initials: "NP" }, votes: "41", words: "I missed it twice and I was watching for it.", replies: [] },
  ];
  /** A comment with its replies under it, each level beside a line of its own. */
  const comment = (ctx, c) => group(ctx, [
    byline(ctx, c.name, c.when, c.look, { quiet: true, tag: c.tag }),
    text(ctx, "body", c.words),
    split(ctx, [], [quick(ctx, "more", `More for ${c.name}`), quick(ctx, "compose", `Reply to ${c.name}`), quick(ctx, "gift", "Give an award"), quick(ctx, "chevronUp", "Vote up"), text(ctx, "labelSmall", c.votes, c.voted ? "accent" : "muted"), quick(ctx, "chevronDown", "Vote down")], { endGap: "none", glyphEdge: "end" }),
    ...(c.replies?.length ? [`<div class="screen-thread">${ctx.render("divider", { axis: "vertical" })}${group(ctx, [...c.replies.map((r) => comment(ctx, r)), ...(c.more ? [row(ctx, [ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "plusCircle", label: c.more })])] : [])])}</div>`] : []),
  ]);
  defineScreen({
    id: "refRedditThread",
    group: "reference",
    title: "Post and replies",
    summary: "Made for Reddit, light. One post over replies four levels deep, with a field to join in.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "search", label: "Search in replies" }, { glyph: "sliders", label: "Sort" }, { glyph: "more", label: "More" }] }),
      bottomBar: ctx.render("toolbar", { accessibilityLabel: "Reply", content: ctx.render("textInput", { state: "empty", placeholder: "Add to the conversation", accessibilityLabel: "Your reply", adornment: "trailingIcon", trailingIcon: "image" }) }),
      content: group(ctx, [
        byline(ctx, "g/lighthousetv", "4h", photo("sample:3")),
        text(ctx, "heading", "The keeper was on the ferry all along"),
        postActions(ctx, "78", "42"),
        wide(ctx, ctx.render("divider")),
        ...REPLIES.map((c) => comment(ctx, c)),
      ]),
    }),
  });

  const SAYING = "- **Taste and keeping:** most people say it stays good for longer. [“Day four and still soft.”](https://bread.example.com)\n- **Time:** many warn that the first month is slow and a little sticky.";
  defineScreen({
    id: "refRedditSearch",
    group: "reference",
    title: "Search a discussion app",
    summary: "Made for Reddit, light. A summary with its sources, posts and groups to join.",
    render(ctx) {
      const found = (name, when, look, title, counts) => group(ctx, [byline(ctx, name, when, look), text(ctx, "label", title), text(ctx, "caption", counts, "muted")]);
      const place = (title, subtitle, look, joined) => ({ title, subtitle, pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "medium", accessibilityLabel: "", ...look }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: joined ? "secondary" : "primary", label: joined ? "Joined" : "Join" }) });
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", search: { state: "filled", icon: "none", value: "is slow bread better?" }, actions: [ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "bolt", label: "Ask" })] }),
        bottomBar: forumTabs(ctx, 0),
        content: column(ctx, [
          scrolling(ctx, "tabs", { width: "scroll", selected: 0, accessibilityLabel: "Kinds of result", items: ["All", "Posts", "Groups", "Comments", "Media"].map((label) => ({ label })) }),
          group(ctx, [
            row(ctx, [ctx.render("icon", { glyph: "bolt", size: "medium" }), text(ctx, "heading", "What people say")]),
            row(ctx, [ctx.render("avatarGroup", { size: "small", avatars: [{ initials: "SB", name: "g/slowbread" }, { ...photo("sample:5"), name: "g/homeovens" }, { ...photo("sample:2"), name: "g/thrift" }] }), text(ctx, "body", "From g/slowbread and 7 more", "muted")]),
            ctx.render("renderedMarkdown", { document: window.DSLibrary.markdown(SAYING), imageLabel: "Image" }),
            ctx.render("button", { emphasis: "secondary", width: "fill", label: "Show more" }),
          ]),
          wide(ctx, ctx.render("divider")),
          section(ctx, "Posts", [feed(ctx, [
            found("g/slowbread", "1mo", { initials: "SB" }, "Is slow bread worth the switch, or is it all in the crust?", "38 votes · 15 replies"),
            found("g/homeovens", "24d", photo("sample:5"), "Which flour made the most difference for the money?", "144 votes · 146 replies"),
          ])], "See all"),
          wide(ctx, ctx.render("divider")),
          section(ctx, "Groups", [rows(ctx, [
            place("g/slowbread", "210k members · Flour, water, patience", { initials: "SB" }, false),
            place("g/homeovens", "84k members · Heat and how to keep it", photo("sample:5"), true),
          ])]),
        ]),
      });
    },
  });

  /* ---------- Bolt ---------- */
  const drawing = (w, h, body) => `data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}">${body}</svg>`)}`;
  /** A small vehicle, seen from the side, on nothing. `tall` is a van. */
  const vehicle = (paint, tall = false) => drawing(64, 40, `<ellipse cx="32" cy="33" rx="27" ry="3" fill="#7f8a86" opacity=".35"/><path d="${tall ? "M6 30V14q0-6 6-6h28q5 0 8 4l6 8q5 1 5 6v4z" : "M4 30v-6q0-5 6-6l7-1 7-6q2-2 6-2h9q4 0 7 3l6 6q8 1 8 7v5z"}" fill="${paint}"/><path d="${tall ? "M12 12h12v7H12zM27 12h12q3 0 5 3l3 4H27z" : "M22 17l5-4q1-1 4-1h1v5zM35 12h4q3 0 5 2l4 3H35z"}" fill="#26302c"/><circle cx="17" cy="31" r="5" fill="#26302c"/><circle cx="47" cy="31" r="5" fill="#26302c"/><circle cx="17" cy="31" r="2" fill="#c9d1ce"/><circle cx="47" cy="31" r="2" fill="#c9d1ce"/>`);
  const ROWBOAT = drawing(64, 40, '<path d="M4 20h56q-3 13-13 13H17Q7 33 4 20z" fill="#b9763a"/><path d="M12 24h40" stroke="#8b5426" stroke-width="2"/><path d="M20 8l26 22M46 8L20 30" stroke="#5e6462" stroke-width="2.5" stroke-linecap="round"/>');
  const SLEDGE = drawing(64, 40, '<path d="M8 16h40M16 16v12M40 16v12" stroke="#8b5426" stroke-width="4" stroke-linecap="round"/><path d="M6 30h44q8 0 8-10" fill="none" stroke="#5966f3" stroke-width="3.5" stroke-linecap="round"/>');
  /** Streets, water and a route, drawn in the colours of the style. The library has no map. */
  const streets = (ctx, name) => `<div class="screen-map" role="img" aria-label="${name}"><svg viewBox="0 0 400 480" preserveAspectRatio="xMidYMin slice" aria-hidden="true"><path class="water" d="M-10 330q90-70 180-30t240-60v260H-10z"/><path class="park" d="M205 100l62 4-4 36-60 2z"/><path class="street" d="M-10 78l420 24M112-10l16 330M200-10l-10 330M276-10l-20 330M-10 150l420-14M-10 30l420-24M-10 214l420 10"/><path class="route" d="M119 146l-3-61 154 9"/><circle class="start" cx="119" cy="146" r="5"/><rect class="end" x="265" y="89" width="10" height="10" rx="2"/></svg></div>`;
  /** A panel at rest over a page that stays live. Bottom Sheet always covers the page with a scrim. */
  const restingSheet = (ctx, content) => `<div class="screen-resting">${ctx.render("surface", { level: "raised", corner: "lg", content: `<i class="screen-grabber"></i>${content}` })}</div>`;
  const placeRow = (glyph, title, subtitle) => ({ lines: "two", leading: "icon", leadingContent: glyph, title, subtitle });
  defineScreen({
    id: "refBoltHome",
    group: "reference",
    title: "Travel home",
    summary: "Made for Bolt, light. Three ways to travel, a place to type where to, and the last places.",
    render: (ctx) => screen(ctx, {
      bottomBar: ctx.render("tabBar", { selected: 0, items: [["home", "Start"], ["calendar", "Trips"], ["user", "Me"]].map(([glyph, label]) => ({ glyph, label })) }),
      content: column(ctx, [
        ctx.render("inlineNotice", { tone: "neutral", glyph: "bell", title: "The north quay is open again", body: "Boats leave from both sides", action: "dismiss" }),
        text(ctx, "title", "Out before the rain?"),
        ctx.render("grid", { columns: "three", items: [["Cars", "With a driver", vehicle("#dfe4e2")], ["Boats", "Row it yourself", ROWBOAT], ["Sledges", "From December", SLEDGE]].map(([title, caption, source]) => ctx.render("mediaTile", { shape: "wide", align: "center", title, caption, source })) }),
        ctx.render("actionTile", { layout: "inline", glyph: "search", label: "Pick a place to go", caption: "" }),
        rows(ctx, [placeRow("bookmark", "Lantern Museum", "4 Cooper Lane"), placeRow("clock", "Harbour baths", "Pier 9, east side"), placeRow("clock", "Aunt Vera", "Mill Hill 27")]),
      ]),
    }),
  });

  const CARS = [["Wren", "3 min · 4 seats · Small and quick to park", "€ 7.40", vehicle("#dfe4e2")], ["Heron", "5 min · 4 seats · Long doors, room for a cello", "€ 9.10", vehicle("#6b7773")], ["Goose", "8 min · 6 seats · Brings the whole choir", "€ 12.85", vehicle("#dfe4e2", true)], ["Kingfisher", "11 min · 4 seats · Polished every morning", "€ 18.20", vehicle("#c39a3f")]];
  defineScreen({
    id: "refBoltChoose",
    group: "reference",
    title: "Choose a car",
    summary: "Made for Bolt, light. A sheet over a map with four cars, each with its price, how to pay and one large button.",
    render: (ctx) => screen(ctx, { placement: "fill", content: streets(ctx, "Map of the way from Mill Hill to the museum") }, ctx.render("bottomSheet", {
      state: "open", framed: false, title: "Four cars close by",
      content: group(ctx, [
        ...CARS.flatMap(([title, subtitle, price, source], i) => [...(i > 1 ? [ctx.render("divider", { inset: "start" })] : []), ctx.render("listItem", { lines: "three", state: i ? "enabled" : "selected", title, subtitle, leadingSlot: ctx.render("image", { source, ratio: "square", fit: "contain", accessibilityLabel: "" }), trailingSlot: text(ctx, "heading", price) })]),
        wide(ctx, ctx.render("divider")),
        ctx.render("listItem", { lines: "two", leading: "icon", leadingContent: "card", title: "Blue card", subtitle: "For the choir", trailing: "control", pressable: true, trailingContent: ctx.render("iconButton", { emphasis: "primary", glyph: "calendar", accessibilityLabel: "Choose a time" }) }),
      ], "sm"),
      actions: [{ label: "Ask for a Wren" }],
    })),
  });

  defineScreen({
    id: "refBoltRide",
    group: "reference",
    title: "Car on its way",
    summary: "Made for Bolt, light. A map, and a panel over it with the car, the driver, what you can do and the stops.",
    render: (ctx) => screen(ctx, { placement: "fill", content: `${streets(ctx, "Map with the car two streets away")}<div class="screen-overMap">${ctx.render("surface", { level: "raised", content: split(ctx, [ctx.render("statusLabel", { tone: "success", label: "Mill Hill 27" }), ctx.render("icon", { glyph: "arrowRight", size: "small", tone: "muted" }), text(ctx, "caption", "Lantern Museum")], [quick(ctx, "plus", "Add a stop")], { glyphEdge: "end" }) })}</div>${restingSheet(ctx, column(ctx, [
      split(ctx, [group(ctx, [text(ctx, "display", "Here in 4 min"), text(ctx, "caption", "Wait by the green gate", "muted")], "xs")], [`<div class="screen-car">${ctx.render("image", { source: vehicle("#dfe4e2"), ratio: "wide", fit: "contain", accessibilityLabel: "A pale grey car" })}</div>`]),
      ctx.render("listItem", { lines: "two", title: "Odile", titleIcon: "star", titleIconLabel: "Well liked", subtitle: "Grey Wren, 4.9 of 5", leadingSlot: ctx.render("avatar", { size: "large", content: "image", source: "sample:5", initials: "", accessibilityLabel: "" }), trailingSlot: ctx.render("tag", { label: "FJ 204 K" }) }),
      ctx.render("grid", { columns: "three", items: [["phone", "Call"], ["send", "Write"], ["shield", "Safety"]].map(([glyph, accessibilityLabel]) => ctx.render("iconButton", { label: "below", emphasis: "secondary", glyph, accessibilityLabel })) }),
      wide(ctx, ctx.render("divider")),
      ctx.render("stepList", { steps: [{ title: "Mill Hill 27", body: "By the green gate", state: "current" }, { title: "Lantern Museum", body: "About 14 minutes later", state: "upcoming" }] }),
      wide(ctx, ctx.render("divider")),
      ctx.render("listItem", { lines: "two", leading: "icon", leadingContent: "card", title: "Blue card", subtitle: "For the choir", trailingSlot: text(ctx, "heading", "€ 7.40") }),
      ctx.render("button", { width: "fill", emphasis: "secondary", label: "Cancel the car" }),
    ]))}` }),
  });

  /* ---------- Trade Republic ---------- */
  // Three screens of an investing app: what one owns, one thing one can own, and what came in and went out.
  const RANGES = ["Day", "Week", "Month", "Year", "All"];
  /** A made-up run of values, the same every time. `seed` picks the run, `lift` how far it ends above its start. */
  const wander = (seed, lift, count = 72) => {
    let n = seed, at = 0;
    const steps = Array.from({ length: count }, () => { n = (n * 1103515245 + 12345) % 2147483648; at += n / 2147483648 - 0.5; return at; });
    return steps.map((v, i) => 100 + (v - (steps.at(-1) * i) / (count - 1)) * 4 + (lift * i) / (count - 1));
  };
  /** The library has no long line chart: this is its sparkline, made tall. */
  const priceLine = (ctx, name, seed, state) => {
    const range = RANGES.indexOf(state.range ?? "Year"), points = wander(seed + range * 7, 6 + range * 2);
    return ctx.render("charts", { kind: "sparkline", height: 200, accessibilityLabel: `${name}, ${RANGES[range]}`, summary: "Higher at the end than at the start", points: points.map((value, i) => ({ label: `Point ${i + 1}`, value, text: value.toFixed(2) })) });
  };
  const rangeTabsOnly = (ctx, state) => ctx.render("tabs", { width: "scroll", selected: RANGES.indexOf(state.range ?? "Year"), items: RANGES.map((label) => ({ label })), accessibilityLabel: "Time range" }), rangeTabs = (ctx, state) => wide(ctx, rangeTabsOnly(ctx, state), { kind: "scroll" });
  /** A tap on a range chooses it and draws its line. Keyboard focus stays on the range. */
  const followRange = (name, seed) => Object.fromEntries(RANGES.map((range) => [range, (screen) => {
    screen.state.range = range;
    const next = screen.swap(screen.el.querySelector(".ds-tabs"), rangeTabsOnly(screen.ctx, screen.state));
    screen.swap(screen.el.querySelector(".ds-charts"), priceLine(screen.ctx, name, seed, screen.state));
    next.querySelector('[aria-selected="true"]').focus({ preventScroll: true });
  }]));
  /** A change with its direction, in the colour of its sign. */
  const change = (ctx, up, value) => row(ctx, [ctx.render("icon", { glyph: up ? "chevronUp" : "chevronDown", size: "small", tone: up ? "success" : "danger" }), ctx.render("statusLabel", { tone: up ? "success" : "danger", label: `${up ? "+" : "-"}${value}` })], "xs");
  const drawnLogo = (paint, body) => drawing(48, 48, `<rect width="48" height="48" fill="${paint}"/>${body}`);
  const KITE = drawnLogo("#1f5f8b", '<path d="M24 8l12 16-12 16-12-16z" fill="#fff"/>'), LOAF = drawnLogo("#a8641c", '<path d="M10 32V22q0-8 14-8t14 8v10z" fill="#ffe9c7"/>'), WAVE = drawnLogo("#0c7c73", '<path d="M6 28q9-14 18 0t18 0" fill="none" stroke="#fff" stroke-width="5"/>'), TILE = drawnLogo("#3b3b42", '<path d="M12 12h10v10H12zM26 26h10v10H26z" fill="#fff"/>');
  /** Two large buttons that stay over the page. */
  const pairOver = (ctx, name, buttons) => `<div class="screen-pair">${ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: name, buttons })}</div>`;
  const figures = (ctx, list) => rows(ctx, list.map(([key, value]) => ({ key, value })));
  const holding = (ctx, [title, subtitle, source, up, value]) => ({ lines: "two", pressable: true, title, subtitle, leadingSlot: ctx.render("avatar", { size: "small", content: "image", source, initials: "", accessibilityLabel: "" }), trailingSlot: change(ctx, up, value) });

  defineScreen({
    id: "refTradeRepublicHome",
    group: "reference",
    title: "What you own",
    summary: "Made for Trade Republic, light. A total with its change, a line over a time range, and a list of things owned.",
    on: followRange("Everything you own", 11),
    render: (ctx, view, state = {}) => screen(ctx, {
      content: group(ctx, [
        split(ctx, [text(ctx, "title", "Shelf"), text(ctx, "title", "Purse", "muted")], [ctx.render("avatar", { size: "small", initials: "O", accessibilityLabel: "Your profile" })]),
        ctx.render("statTile", { label: "All shelves", value: "€ 8,412.07", trend: "up", delta: "2.14%" }),
        rangeTabs(ctx, state),
        priceLine(ctx, "Everything you own", 11, state),
        split(ctx, [text(ctx, "bodyStrong", "On the shelf")], [ctx.render("select", { shape: "chip", state: "filled", options: ["This year", "Today"], value: "This year", accessibilityLabel: "Show the change since" })]),
        rows(ctx, [["Kestrel Kites", "€ 2,310.40", KITE, true, "6.02%"], ["Oddfellow Bakeries", "€ 1,874.15", LOAF, false, "1.37%"], ["Tidewater Ferries", "€ 1,102.90", WAVE, true, "0.48%"], ["Hundred Small Shops", "€ 3,124.62", TILE, true, "3.75%"]].map((x) => holding(ctx, x))),
      ], "xl"),
      floating: pairOver(ctx, "What to do", [{ label: "Look around", trailingIcon: "search" }, { label: "Move", trailingIcon: "chevronsUpDown" }]),
    }),
  });

  defineScreen({
    id: "refTradeRepublicItem",
    group: "reference",
    title: "One company",
    summary: "Made for Trade Republic, light. A price with its change, a line over a time range, key figures, and two buttons that stay in place.",
    on: followRange("Kestrel Kites", 5),
    render: (ctx, view, state = {}) => screen(ctx, {
      content: group(ctx, [
        split(ctx, [ctx.render("avatar", { size: "small", content: "image", source: KITE, initials: "", accessibilityLabel: "" })], [ctx.render("iconButton", { size: "compact", emphasis: "secondary", glyph: "plus", accessibilityLabel: "Follow Kestrel Kites" })]),
        ctx.render("statTile", { label: "Kestrel Kites", value: "€ 64.28", trend: "up", delta: "6.02%" }),
        rangeTabs(ctx, state),
        priceLine(ctx, "Kestrel Kites", 5, state),
        section(ctx, "Yours", [figures(ctx, [["Pieces", "35.94"], ["Worth", "€ 2,310.40"], ["Paid for each", "€ 60.63"]])]),
        section(ctx, "In numbers", [ctx.render("grid", { columns: "two", items: [["€ 1.9bn", "Size"], ["17.2", "Price to profit"], ["1.4%", "Yearly payout"], ["€ 71.10", "Highest this year"]].map(([value, label]) => ctx.render("statTile", { value, label, trend: "none", delta: "" })) })]),
        section(ctx, "Who they are", [text(ctx, "body", "A family workshop by the dunes that grew into the largest maker of kites in the north.", "muted")]),
      ], "xl"),
      floating: pairOver(ctx, "Kestrel Kites", [{ label: "Buy", trailingIcon: "plus" }, { label: "Sell", trailingIcon: "minus" }]),
    }),
  });

  const paid = (ctx, glyph, tone, title, subtitle, amount, waiting) => ({ lines: "two", pressable: true, title, subtitle, leadingSlot: ctx.render("icon", { glyph, tone, size: "large", fill: "solid" }), trailingSlot: text(ctx, "bodyStrong", amount, waiting ? "muted" : "default") });
  defineScreen({
    id: "refTradeRepublicLog",
    group: "reference",
    title: "In and out",
    summary: "Made for Trade Republic, light. A few facts, then a list of what came in and went out, with what is still to come in grey.",
    render: (ctx) => screen(ctx, {
      content: group(ctx, [
        ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Rainy day jar", subtitle: "For leaks and lost umbrellas" }),
        rows(ctx, [{ title: "Lid", trailingSlot: ctx.render("statusLabel", { tone: "success", label: "Open" }) }, { key: "Kept by", value: "Odile and Sam" }, { key: "Full at", value: "€ 640.00" }, { key: "Drops since May", value: "14" }]),
        section(ctx, "Drops", [rows(ctx, [
          paid(ctx, "verified", "info", "Bottle returns", "Waits for Monday", "+ € 3.75", true),
          paid(ctx, "verified", "info", "Choir evening", "30 April", "+ € 28.50"),
          paid(ctx, "home", "default", "Roof repair", "22 April", "- € 180.00"),
          paid(ctx, "user", "default", "From Aunt Vera", "14 April", "+ € 50.00"),
          paid(ctx, "verified", "info", "Flea market", "31 March", "+ € 41.20"),
        ])], "All"),
      ], "xl"),
    }),
  });

  /* ---------- Zalando ---------- */
  // Four screens of a fashion shop: a feed, where to look, a grid of things and one thing. The garments are drawn, on nothing.
  const garment = (body) => drawing(60, 80, body);
  const coat = (a, b) => garment(`<path d="M22 14l8 5 8-5 11 7 5 30-7 2-4-17 1 34H16l1-34-4 17-7-2 5-30z" fill="${a}"/><path d="M22 14l8 5 8-5-3 14-5 6-5-6z" fill="${b}"/><path d="M30 34v36" stroke="${b}" stroke-width="1.2"/><circle cx="33" cy="42" r="1.2" fill="${b}"/><circle cx="33" cy="51" r="1.2" fill="${b}"/>`);
  const jumper = (a, b) => garment(`<path d="M22 20q8 5 16 0l11 6 6 28-7 2-5-15v23H17V41l-5 15-7-2 6-28z" fill="${a}"/><path d="M17 44h26v5H17zM17 54h26v3H17z" fill="${b}"/><path d="M22 20q8 5 16 0" fill="none" stroke="${b}" stroke-width="2"/>`);
  const trousers = (a, b) => garment(`<path d="M19 10h22l5 60H33l-3-40-3 40H14z" fill="${a}"/><path d="M19 10h22l.4 5H18.6z" fill="${b}"/>`);
  const boot = (a, b) => garment(`<path d="M20 18h17v27q0 5 9 8 6 2 6 9H18z" fill="${a}"/><path d="M17 62h36v5H29l-1 3H17z" fill="${b}"/><path d="M37 24v16" stroke="${b}" stroke-width="2"/>`);
  const satchel = (a, b) => garment(`<path d="M18 38q0-22 12-22t12 22" fill="none" stroke="${b}" stroke-width="2.5"/><rect x="10" y="36" width="40" height="28" rx="4" fill="${a}"/><path d="M10 40q20 16 40 0" fill="none" stroke="${b}" stroke-width="1.6"/><circle cx="30" cy="48" r="2" fill="${b}"/>`);
  /** A clothes rail in a room, for the large pictures. */
  const rail = (wall, floor, a, b, c, w = 160, h = 90) => drawing(w, h, `<rect width="${w}" height="${h}" fill="${wall}"/><rect y="${h * 0.8}" width="${w}" height="${h * 0.2}" fill="${floor}"/><g transform="translate(${w / 2 - 60} ${h * 0.86 - 72})"><path d="M12 72V6h96v66" fill="none" stroke="#2b2b2b" stroke-width="2"/><path d="M26 8l-9 8v34h20V16l-9-8z" fill="${a}"/><path d="M56 8l-11 9 2 44h20l2-44-11-9z" fill="${b}"/><path d="M90 8l-9 8v28h20V16l-9-8z" fill="${c}"/></g>`);
  const heart = (ctx, name, kept) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "heart", glyphFill: kept ? "solid" : "outline", accessibilityLabel: `${kept ? "Forget" : "Keep"} ${name}` });
  const drawn = (ctx, source, accessibilityLabel = "", ratio = "tall") => ctx.render("image", { source, ratio, fit: "contain", accessibilityLabel });
  /** A picture with a round button in its corner and a flag at its foot. */
  const pictured = (image, corner = "", flag = "") => `<div class="screen-over">${image}${corner ? `<span class="on-end">${corner}</span>` : ""}${flag ? `<span class="on-foot">${flag}</span>` : ""}</div>`;
  /** Words and buttons over a picture take the dark colours, whatever the mode. */
  const onPicture = (ctx, draw) => { const night = ctx.inMode("dark"); return night.scope(draw(night)); };
  const price = (ctx, now, was, role = "label") => (was ? row(ctx, [text(ctx, role, now, "danger"), `<s class="screen-was">${text(ctx, "overline", was, "muted")}</s>`], "xs") : text(ctx, role, now));
  /** One thing for sale. The library has no such card: this is Image, Icon Button, Tag and four Texts. */
  const wares = (ctx, { maker, name, now, was, off, art, kept }) => group(ctx, [pictured(drawn(ctx, art, name), heart(ctx, name, kept), off ? ctx.render("tag", { tone: "danger", label: off }) : ""), group(ctx, [text(ctx, "label", maker), text(ctx, "caption", name), price(ctx, now, was)], "none")], "xs");
  const WARES = [
    { maker: "Otter & Oak", name: "Long coat with horn buttons", now: "€ 129.00", was: "€ 184.00", off: "-30%", art: coat("#7a4b2c", "#4c2c18"), kept: true },
    { maker: "Tuesday Mill", name: "Striped boat jumper", now: "€ 58.50", art: jumper("#2f4a6d", "#e9e2d2") },
    { maker: "Pell", name: "Rain boots, low heel", now: "€ 74.00", art: boot("#3f5d45", "#22301f") },
    { maker: "Otter & Oak", name: "Wide canvas trousers", now: "€ 41.00", was: "€ 82.00", off: "-50%", art: trousers("#b98a3c", "#7d5a20") },
    { maker: "Lindqvist Bags", name: "Half moon satchel", now: "€ 96.00", art: satchel("#8c2f39", "#4f161d"), kept: true },
    { maker: "Tuesday Mill", name: "Garden jacket in wax cotton", now: "€ 110.00", art: coat("#56663f", "#333f24") },
  ];
  const shopTabs = (ctx, selected) => ctx.render("tabBar", { labels: "none", selected, items: [["home", "Today"], ["search", "Look"], ["heart", "Kept"], ["inbox", "Bag"], ["user", "You"]].map(([glyph, label]) => ({ glyph, label, ...(glyph === "inbox" ? { badge: 2 } : {}) })) });
  const goods = (ctx, list) => ctx.render("grid", { columns: "two", items: list.map((x) => wares(ctx, x)) });

  defineScreen({
    id: "refZalandoHome",
    group: "reference",
    title: "Shop feed",
    summary: "Made for Zalando, light. Pictures of uneven height in two columns, a row of things to buy and one large picture with words on it.",
    render(ctx) {
      const story = (ratio, source, label) => ctx.render("image", { source, ratio, accessibilityLabel: label });
      const boxed = (title, ratio, source, label) => ctx.render("card", { emphasis: "tonal", title, body: "", content: story(ratio, source, label) });
      return screen(ctx, {
        bottomBar: shopTabs(ctx, 0),
        content: column(ctx, [
          split(ctx, [text(ctx, "title", "Fresh off the rail")], [ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "star", label: "Regular" })]),
          `<div class="screen-feed"><div>${group(ctx, [story("tall", rail("#c9c4b8", "#8f8a7e", "#23262d", "#3c4a3a", "#6b2f2f", 90, 120), "Dark coats on a rail"), row(ctx, [ctx.render("avatar", { size: "small", initials: "VB", accessibilityLabel: "" }), text(ctx, "caption", "verabastes")])], "sm")}${boxed("Picked with you in mind", "tall", coat("#56663f", "#333f24"), "A green jacket")}</div><div>${group(ctx, [story("square", rail("#e4dcd0", "#b9a88f", "#7a4b2c", "#e9e2d2", "#a8641c", 120, 120), "Three brown coats"), text(ctx, "label", "Seven ways with brown")], "xs")}${boxed("Slow reads", "tall", rail("#b8c4cf", "#6d7c89", "#2f4a6d", "#8c2f39", "#e9e2d2", 90, 120), "Blue and red on a rail")}</div></div>`,
          section(ctx, "Worth a second look", [scrolling(ctx, "carousel", { kind: "peek", itemWidth: 160, accessibilityLabel: "Worth a second look", pages: WARES.slice(0, 4).map((x) => wares(ctx, x)) })], "All"),
          wide(ctx, `<div class="screen-over">${ctx.withSettings("image", { radius: "none" }).render("image", { source: rail("#a23b2a", "#6d2419", "#e9e2d2", "#d99a2b", "#2b2b2b", 120, 160), ratio: "tall", accessibilityLabel: "A rail against a red wall" })}<div class="on-banner">${onPicture(ctx, (night) => group(night, [text(night, "display", "Red walls, warm wool"), row(night, [night.render("button", { size: "compact", leadingIcon: "plus", label: "Follow this" })])]))}</div></div>`),
        ]),
      });
    },
  });

  defineScreen({
    id: "refZalandoFind",
    group: "reference",
    title: "Where to look",
    summary: "Made for Zalando, light. A search field, three departments, a short list and four large shortcuts with pictures.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", search: { state: "empty", placeholder: "Name it, or describe it" }, actions: [{ glyph: "camera", label: "Search with a picture" }] }),
      bottomBar: shopTabs(ctx, 1),
      content: column(ctx, [
        wide(ctx, ctx.render("tabs", { width: "fill", selected: 0, accessibilityLabel: "Department", items: ["Grown-ups", "Teens", "Babies"].map((label) => ({ label })) })),
        rows(ctx, [["Coats and layers"], ["Things for feet"], ["Makers A to Z"]].map(([title]) => ({ title, pressable: true, trailing: "chevron" })).concat({ title: "Last chances", pressable: true, trailing: "chevron" })),
        ctx.render("grid", { columns: "two", items: [["Evening", rail("#2f3440", "#1d2028", "#8c2f39", "#d9b36a", "#5b6478")], ["Hiking", rail("#cdd8c6", "#8ea183", "#56663f", "#b98a3c", "#7a4b2c")], ["Small things", rail("#e8d3cc", "#c79c90", "#8c2f39", "#e9e2d2", "#a8641c")], ["Rainy days", rail("#c3d0d8", "#82929d", "#3f5d45", "#d99a2b", "#2f4a6d")]].map(([title, source]) => ctx.render("mediaTile", { shape: "wide", title, caption: "", source })) }),
      ]),
    }),
  });

  const SIZES = [["34", "Sold out"], ["36", ""], ["38", "Your usual size"], ["40", "Two left"], ["42", "Sold out"], ["44", ""]];
  const filterSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, detent: "full", title: "Narrow it down", actions: [{ label: "Show 48 things" }, { label: "Start over", emphasis: "tertiary" }], content: column(ctx, [
    group(ctx, [text(ctx, "bodyStrong", "Order"), ctx.render("chips", { selection: "single", layout: "wrap", selected: [0], accessibilityLabel: "Order", items: ["Most loved", "Newest", "Low price first"].map((label) => ({ label })) })]),
    group(ctx, [text(ctx, "bodyStrong", "Size"), ctx.render("chips", { selection: "multiple", layout: "wrap", selected: [1, 2], accessibilityLabel: "Size", items: SIZES.map(([label]) => ({ label })) })]),
    group(ctx, [text(ctx, "bodyStrong", "Colour"), ctx.render("chips", { selection: "multiple", layout: "wrap", selected: [0], accessibilityLabel: "Colour", items: ["Brown", "Green", "Blue", "Red", "Ochre"].map((label) => ({ label })) })]),
    group(ctx, [split(ctx, [text(ctx, "bodyStrong", "Price")], [text(ctx, "caption", "Up to € 130")]), ctx.render("slider", { value: 65, range: [0, 200], accessibilityLabel: "Highest price" })]),
    rows(ctx, [{ title: "Only what is reduced", trailing: "control", trailingContent: ctx.render("switch", { state: "on", accessibilityLabel: "Only what is reduced" }) }]),
  ]) });
  defineScreen({
    id: "refZalandoList",
    group: "reference",
    title: "Things to buy",
    summary: "Made for Zalando, light. Two columns of things with a price and a heart, under a row of filters. The filters open a sheet.",
    on: { "All filters": (screen) => screen.open("filters") },
    overlays: { filters: { draw: filterSheet, on: { "Show 48 things": shutOnly, "Start over": shutOnly } } },
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "Coats and layers", subtitle: "312 things", actions: [{ glyph: "sliders", label: "All filters" }, { glyph: "search", label: "Search" }] }),
      bottomBar: shopTabs(ctx, 1),
      content: column(ctx, [
        scrolling(ctx, "chips", { selection: "multiple", layout: "scroll", selected: [0], accessibilityLabel: "Filters", items: ["Reduced", "Size", "Colour", "Maker", "Price"].map((label) => ({ label })) }),
        goods(ctx, WARES),
      ]),
    }),
  });

  const LOOKS = [["Chestnut", "#7a4b2c", "#4c2c18"], ["Moss", "#56663f", "#333f24"], ["Night", "#2f3440", "#171a21"], ["Brick", "#a23b2a", "#6d2419"]];
  const sizeSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Pick a size", content: ctx.render("picker", { accessibilityLabel: "Size", value: 2, options: SIZES.map(([label, detail]) => ({ label, detail, disabled: detail === "Sold out" })) }), actions: [{ label: "Take 38" }] });
  const pictureViewer = (ctx) => ctx.render("imageViewer", { state: "open", framed: false, title: "Long coat", current: 1, pictures: LOOKS.slice(0, 3).map(([name, a, b]) => ({ source: coat(a, b), label: `Long coat, ${name}` })) });
  defineScreen({
    id: "refZalandoItem",
    group: "reference",
    title: "One coat",
    summary: "Made for Zalando, light. Pictures to turn, the price with what it was, colours, sizes, details to open, and one button that stays in place.",
    on: { "Add to bag": (screen) => screen.open("sizes"), "See it larger": (screen) => screen.open("viewer") },
    overlays: { sizes: { draw: sizeSheet, on: { "Take 38": (screen) => { screen.close(); screen.say("In your bag"); } } }, viewer: { draw: pictureViewer } },
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "share", label: "Share" }, { glyph: "inbox", label: "Bag", badge: true }] }),
      bottomBar: ctx.render("toolbar", { accessibilityLabel: "Buy", content: `<div class="screen-buy">${ctx.render("button", { width: "fill", label: "Add to bag" })}${ctx.render("iconButton", { emphasis: "tertiary", glyph: "heart", accessibilityLabel: "Keep Long coat" })}</div>` }),
      content: column(ctx, [
        wide(ctx, pictured(ctx.withSettings("image", { radius: "none" }).render("carousel", { kind: "paged", accessibilityLabel: "Pictures of the coat", pages: LOOKS.slice(0, 3).map(([name, a, b]) => ctx.withSettings("image", { radius: "none" }).render("image", { source: coat(a, b), ratio: "square", fit: "contain", accessibilityLabel: `Long coat, ${name}` })) }), ctx.render("iconButton", { emphasis: "secondary", glyph: "zoomIn", accessibilityLabel: "See it larger" })), { flush: "top" }),
        group(ctx, [split(ctx, [text(ctx, "bodyStrong", "Otter & Oak")], [ctx.render("tag", { tone: "danger", label: "-30%" })]), text(ctx, "body", "Long coat with horn buttons"), price(ctx, "€ 129.00", "€ 184.00", "heading"), row(ctx, [ctx.render("icon", { glyph: "star", size: "small", fill: "solid" }), text(ctx, "caption", "4.6 of 5, from 212 people")], "xs")], "xs"),
        group(ctx, [row(ctx, [text(ctx, "caption", "Colour", "muted"), text(ctx, "caption", "Chestnut")], "xs"), `<div class="screen-looks">${LOOKS.map(([name, a, b], i) => `<span${i ? "" : " data-chosen"}>${ctx.withSettings("image", { radius: "xs" }).render("image", { source: coat(a, b), ratio: "tall", fit: "contain", accessibilityLabel: name })}</span>`).join("")}</div>`]),
        ctx.render("inlineNotice", { tone: "neutral", glyph: "info", title: "This coat runs wide", body: "Most people went one size down." }),
        ctx.render("select", { state: "empty", placeholder: "Pick a size", options: SIZES.map(([label, note]) => (note ? `${label}, ${note.toLowerCase()}` : label)), accessibilityLabel: "Size" }),
        rows(ctx, [{ lines: "two", leading: "icon", leadingContent: "gift", title: "At your door by Friday", subtitle: "Free above € 40, and free to send back" }]),
        ctx.render("accordion", { group: "multiple", state: "expanded", items: [{ title: "Cloth and care", content: "Four parts wool, one part nettle. Brush it, air it, and wash it cold once a year." }, { title: "Cut and length", content: "Straight, down to the knee, with room for a jumper." }, { title: "Who made it", content: "Sewn in Porto by a workshop of eleven." }] }),
        section(ctx, "Goes well with", [scrolling(ctx, "carousel", { kind: "peek", itemWidth: 160, accessibilityLabel: "Goes well with", pages: [WARES[3], WARES[1], WARES[4]].map((x) => wares(ctx, x)) })]),
      ]),
    }),
  });
})();
