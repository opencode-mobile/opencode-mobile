(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, scrolling, wide, split, rows, shutOnly, periodControl, followPeriod, tile } = screenParts;

  const tags = (ctx, list) => row(ctx, list.map(([label, tone]) => ctx.render("tag", { label, tone })), "xs");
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
  const unit = (state) => (state.miles ? "Miles" : "Kilometres");
  const units = ({ state }, row) => { state.miles = !state.miles; row.querySelector(".ds-listItem-trailing > span").textContent = unit(state); };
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
})();
