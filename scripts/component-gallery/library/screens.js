// The sample screens of shared/design-system/screens.md, composed only from components.
// render(ctx, view) returns one screen that fills its positioned, sized parent. `views` are the overlays a screen can show.
// `on` maps the name of something tappable to what it does in the live gallery, in place of the tap notice: (screen, target) => void, with
// the `screen` helpers of live.js. `on.row` is for rows that hold a button of their own.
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
  /** Runs edge to edge inside the scaffold's page padding. */
  const bleed = (html) => `<div class="screen-bleed">${html}</div>`;
  const tags = (ctx, list) => row(ctx, list.map(([label, tone]) => ctx.render("tag", { label, tone })), "xs");
  const rows = (ctx, items) => ctx.render("listGroup", { header: "", footer: "", rows: items });
  const stats = (ctx, items) => ctx.render("grid", { columns: "two", items: items.map(([value, label, trend = "none", delta = ""]) => ctx.render("statTile", { value, label, trend, delta })) });
  const tabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [{ glyph: "pin", label: "Routes" }, { glyph: "bookmark", label: "Saved" }, { glyph: "chart", label: "Stats", badge: 3 }, { glyph: "user", label: "Profile" }] });
  const picture = (ctx) => ctx.render("image", { ratio: "wide", accessibilityLabel: "Hills under a low sun" });

  /* ---------- What taps do ---------- */
  const signIn = (screen, button) => {
    const loading = screen.swap(button, screen.ctx.render("button", { label: "Sign in", width: "fill", state: "loading" }));
    setTimeout(() => {
      if (!loading.isConnected) return;
      screen.swap(loading, screen.ctx.render("button", { label: "Sign in", width: "fill" }));
      screen.say("Signed in", { tone: "success" });
    }, 1500);
  };
  const save = (label, leadingIcon) => (screen, button) => screen.swap(button, screen.ctx.render("button", { size: "compact", emphasis: "secondary", label, leadingIcon }));
  const play = (glyph, accessibilityLabel) => (screen, button) => screen.swap(button, screen.ctx.render("iconButton", { emphasis: "primary", glyph, accessibilityLabel }));
  const units = (_, row) => { const value = row.querySelector(".ds-listItem-trailing > span"); value.textContent = value.textContent === "Miles" ? "Kilometres" : "Miles"; };
  const chooseTrack = ({ el }, hit) => {
    for (const x of el.querySelectorAll(".ds-listItem-hit")) {
      x.closest(".ds-listItem").dataset.state = x === hit ? "selected" : "enabled";
      if (x === hit) x.setAttribute("aria-current", "true"); else x.removeAttribute("aria-current");
    }
  };
  const shutOnly = (screen) => screen.close();
  /** A destructive Dialog. Only its buttons and Escape close it. */
  const confirmDelete = (title, body) => (ctx) => ctx.render("dialog", { state: "open", framed: false, kind: "destructive", title, body, actions: [{ label: "Cancel", emphasis: "secondary" }, { label: "Delete", emphasis: "danger" }] });
  const deleteRoute = confirmDelete("Delete this route?", "Your notes and photos for it are deleted too."), deleteAccount = confirmDelete("Delete your account?", "This cannot be undone.");
  const shareSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Share route", content: [["copy", "Copy link"], ["send", "Send to a friend"], ["download", "Save offline"]].map(([leadingContent, title]) => ctx.render("listItem", { leading: "icon", leadingContent, title })).join(""), actions: [{ label: "Done" }] });
  const routeMenu = (ctx) => ctx.render("menu", { state: "open", framed: false, item: "danger", sections: [[{ label: "Rename", glyph: "edit" }, { label: "Duplicate", glyph: "copy" }, { label: "Share", glyph: "share" }], [{ label: "Delete", glyph: "trash", danger: true }]] });
  const onRoute = {
    Share: (screen) => screen.open(shareSheet(screen.ctx), { light: true, on: { Done: shutOnly } }),
    More: (screen) => screen.open(routeMenu(screen.ctx), { light: true, on: {
      Delete: () => screen.open(deleteRoute(screen.ctx), { on: { Cancel: shutOnly, Delete: () => { screen.close(); screen.say("Route deleted", { action: "Undo" }); } } }),
    } }),
    "Save for later": (screen) => screen.say("Route saved", { tone: "success", action: "Undo" }),
  };

  /* ---------- Sign in ---------- */
  defineScreen({
    id: "signIn",
    on: { "Sign in": signIn },
    title: "Sign in",
    summary: "A form with an error, a notice and two ways in.",
    render: (ctx) => screen(ctx, {
      content: ctx.render("readableColumn", { width: "narrow", content: column(ctx, [
        group(ctx, [ctx.render("icon", { glyph: "pin", size: "large", tone: "accent" }), text(ctx, "display", "Trail"), text(ctx, "body", "Plan a walk, bring a friend.", "muted")]),
        ctx.render("inlineNotice", { tone: "danger", title: "That password is not right", body: "Try again or reset it." }),
        ctx.render("formField", { label: "Email", helper: "", input: ctx.render("textInput", { kind: "email", adornment: "leadingIcon", leadingIcon: "mail", state: "filled", value: "sam@example.com" }) }),
        ctx.render("formField", { label: "Password", requirement: "required", helper: "At least 10 characters", input: ctx.render("textInput", { kind: "secure", adornment: "leadingIcon", leadingIcon: "lock", state: "error" }) }),
        ctx.render("checkbox", { state: "checked", label: "Keep me signed in" }),
        ctx.render("buttonGroup", { axis: "stack", distribution: "fill", accessibilityLabel: "Sign in", buttons: [{ label: "Sign in" }, { label: "Continue with a passkey", emphasis: "secondary", leadingIcon: "globe" }] }),
        ctx.render("link", { placement: "standalone", label: "Forgot your password?" }),
      ]) }),
    }),
  });

  /* ---------- Routes ---------- */
  defineScreen({
    id: "home",
    on: { Save: save("Saved", "check"), Saved: save("Save") },
    title: "Routes",
    summary: "The first tab: search, filters, cards and a list.",
    render(ctx) {
      const walk = (title, subtitle) => ({ title, subtitle, lines: "two", leading: "icon", leadingContent: "pin", trailing: "chevron" });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Routes", actions: [{ glyph: "bell", label: "Alerts", badge: true }] }),
        bottomBar: tabs(ctx, 0),
        floating: ctx.render("fab", { label: "extended", glyph: "plus", labelContent: "New route" }),
        content: column(ctx, [
          ctx.render("searchField", { state: "empty", placeholder: "Search routes" }),
          bleed(ctx.render("chips", { selection: "single", layout: "scroll", selected: [0], items: ["All", "Nearby", "Under 1 hour", "Dog friendly", "Step free"].map((label) => ({ label })) })),
          section(ctx, "This week", [group(ctx, [
            ctx.render("card", { emphasis: "plain", media: "top", mediaContent: picture(ctx), title: "Morning walk", body: "Three stops along the river, about forty minutes at an easy pace.", content: tags(ctx, [["Easy", "success"], ["4.2 km", "neutral"], ["New", "accent"]]), actions: [{ label: "Save", emphasis: "secondary" }, { label: "Start" }] }),
            ctx.render("card", { emphasis: "raised", title: "Old town loop", body: "Cobbled lanes and two viewpoints.", content: group(ctx, [
              tags(ctx, [["Steady", "warning"], ["6.8 km", "neutral"]]),
              row(ctx, [row(ctx, ["AL", "MK", "JO"].map((initials) => ctx.render("avatar", { size: "small", initials, accessibilityLabel: initials })), "xs"), text(ctx, "caption", "3 friends walked this", "muted")]),
            ], "md") }),
          ], "lg")], "See all"),
          section(ctx, "Saved", [rows(ctx, [walk("Harbour and back", "2.9 km, 35 min"), walk("Hill path", "5.1 km, 1 h 20 min"), walk("Canal at dusk", "3.6 km, 45 min")])]),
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
      group(ctx, [text(ctx, "title", "Morning walk"), ctx.render("statusLabel", { tone: "success", label: "Open now" }), tags(ctx, [["Easy", "success"], ["Dog friendly", "info"]])]),
      stats(ctx, [["4.2 km", "Distance"], ["42 min", "Time", "up", "3 min faster"]]),
      ctx.render("meter", { kind: "segments", label: "Shade", value: 0.6 }),
      section(ctx, "Stops", [ctx.render("stepList", { axis: "vertical", steps: [{ title: "Old bridge", state: "done" }, { title: "Market square", state: "current" }, { title: "Boathouse", state: "upcoming" }] })]),
      section(ctx, "Details", [rows(ctx, [{ key: "Surface", value: "Paved" }, { key: "Climb", value: "38 m" }, { key: "Best light", value: "Before nine" }])]),
      ctx.render("accordion", { state: "expanded", group: "multiple", items: [{ title: "Getting there", content: "Tram 4 stops at the bridge. Bike racks are on the north side." }, { title: "Accessibility", content: "Level paths and two benches." }] }),
      ctx.render("codeSnippet", { kind: "block", code: "trail://route/morning-walk" }),
    ]),
  });
  defineScreen({ id: "route", on: onRoute, title: "Route detail", summary: "One walk: a picture, numbers, stops and details.", render: (ctx) => screen(ctx, route(ctx)) });

  /* ---------- Stats ---------- */
  defineScreen({
    id: "stats",
    title: "Stats",
    summary: "Numbers, progress and an empty part.",
    render(ctx) {
      const walk = (title, subtitle, trailingContent) => ({ title, subtitle, lines: "two", trailing: "value", trailingContent });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Stats", actions: [] }),
        bottomBar: tabs(ctx, 2),
        content: column(ctx, [
          bleed(ctx.render("banner", { tone: "info", message: "You are 2 walks from your monthly goal.", action: "button", actionLabel: "View goal" })),
          ctx.render("segmentedControl", { width: "fill", selected: 0, segments: ["Week", "Month", "Year"].map((label) => ({ label })), accessibilityLabel: "Period" }),
          stats(ctx, [["18.4 km", "Distance", "up", "+12%"], ["5", "Walks"], ["3 h 40 min", "Moving time"], ["212 m", "Climb", "down", "-8%"]]),
          ctx.render("card", { emphasis: "plain", title: "Monthly goal", body: "", content: group(ctx, [ctx.render("progressBar", { value: 0.75, accessibilityLabel: "Monthly goal" }), text(ctx, "caption", "9 of 12 walks", "muted")]) }),
          ctx.render("card", { emphasis: "plain", title: "", body: "", content: row(ctx, [ctx.render("progressRing", { size: "medium", value: 0.4, label: "40%" }), group(ctx, [text(ctx, "heading", "Weekly streak"), text(ctx, "caption", "2 of 5 days", "muted")], "xxs")], "lg") }),
          section(ctx, "Recent", [rows(ctx, [walk("Morning walk", "Today", "4.2 km"), walk("Hill path", "Monday", "5.1 km"), walk("Canal at dusk", "Last week", "3.6 km")])]),
          ctx.render("emptyState", { kind: "empty", glyph: "inbox", title: "No shared walks yet", body: "Invite a friend to see their walks here.", actionLabel: "Invite" }),
        ]),
      });
    },
  });

  /* ---------- Settings ---------- */
  defineScreen({
    id: "settings",
    on: { Units: units, "Delete account": (screen) => screen.open(deleteAccount(screen.ctx), { on: { Cancel: shutOnly } }) },
    title: "Settings",
    summary: "Every kind of control on one page.",
    render(ctx) {
      const toggle = (title, state) => ({ title, trailing: "control", trailingContent: ctx.render("switch", { state, accessibilityLabel: title }) });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Settings", leading: "back", actions: [] }),
        content: column(ctx, [
          rows(ctx, [{ title: "Sam Rivera", subtitle: "sam@example.com", lines: "two", leading: "avatar", leadingContent: "SR", trailing: "chevron" }]),
          section(ctx, "Walking", [rows(ctx, [{ title: "Units", trailing: "value", trailingContent: "Kilometres" }, toggle("Voice guidance", "on"), toggle("Pause at crossings", "off")])]),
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
    render: (ctx, view) => (OVERLAYS[view] ?? OVERLAYS.bottomSheet)(ctx),
  });

  /* ---------- Reference screens ---------- */
  // Each follows the layout of a real app's screen, to test how close a style gets. The text is ours.
  const center = (html) => `<div class="screen-center">${html}</div>`;
  const split = (a, b) => `<div class="screen-split">${a}${b}</div>`;
  const inset = (part, html) => `<div class="screen-inset" style="--part:${part}">${html}</div>`;

  defineScreen({
    id: "refLinear",
    group: "reference",
    title: "Project page",
    summary: "Made for Linear, dark. Dense plain rows under pill tabs.",
    render(ctx) {
      const icon = (glyph, tone) => ctx.render("icon", { glyph, tone, size: "medium" });
      const MARKS = { on: ["success", "check", "On track"], risk: ["warning", "clock", "At risk"], off: ["danger", "chevronDown", "Off track"] };
      const project = ([glyph, tone, title, mark]) => { const [markTone, leadingIcon, accessibilityLabel] = MARKS[mark]; return { title, leadingSlot: icon(glyph, tone), trailingSlot: ctx.render("tag", { tone: markTone, leadingIcon, label: "", accessibilityLabel }) }; };
      const projects = (title, list) => group(ctx, [ctx.render("sectionHeader", { title }), rows(ctx, list.map(project))], "none"); // Dense: the header sits right on its rows.
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "plus", label: "Add" }, { glyph: "more", label: "More" }] }),
        bottomBar: ctx.render("tabBar", { labels: "none", selected: 3, items: [{ glyph: "inbox", label: "Inbox" }, { glyph: "search", label: "Search" }, { glyph: "bolt", label: "Pulse" }, { glyph: "send", label: "Projects" }] }) + ctx.render("fab", { label: "icon", glyph: "edit", labelContent: "New issue" }),
        content: column(ctx, [
          group(ctx, [text(ctx, "caption", "P-18", "subtle"), row(ctx, [ctx.render("icon", { glyph: "globe", size: "large", tone: "accent" }), text(ctx, "title", "Open the harbour routes")])]),
          bleed(ctx.render("tabs", { width: "scroll", selected: 2, accessibilityLabel: "Project", items: ["Overview", "Activity", "Projects", "Top Priority"].map((label) => ({ label })) })),
          projects("In Progress", [["bolt", "accent", "Low-battery route saving", "on"], ["phone", "default", "Offline maps - Coast pilot", "on"], ["pin", "accent", "Live Walk Sharing with Friends", "on"], ["card", "default", "Regional ticket prices", "off"], ["send", "accent", "Island launch", "on"], ["calendar", "danger", "Planned Group Walks", "risk"]]),
          projects("Discovery", [["globe", "accent", "Clearer turn-by-turn view", "on"]]),
          projects("Idea", [["chart", "muted", "Yearly summary for guides and their groups", "on"]]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refSpotify",
    on: { row: chooseTrack, Play: play("pause", "Pause"), Pause: play("play", "Play") },
    group: "reference",
    title: "Playlist",
    summary: "Made for Spotify, dark. A cover, round actions, chips and tracks.",
    render(ctx) {
      const button = (glyph, accessibilityLabel, emphasis = "tertiary", size = "regular") => ctx.render("iconButton", { glyph, accessibilityLabel, emphasis, size });
      const track = ([title, subtitle], i) => ({ title, subtitle, pressable: true, lines: "two", state: i === 0 ? "selected" : "enabled", leadingSlot: ctx.render("image", { ratio: "square", accessibilityLabel: "Cover" }), trailing: "control", trailingContent: button("more", `More for ${title}`, "tertiary", "compact") });
      return screen(ctx, {
        content: column(ctx, [
          inset("73%", ctx.render("image", { ratio: "square", accessibilityLabel: "Playlist cover" })),
          group(ctx, [text(ctx, "title", "Slow Trains"), row(ctx, [ctx.render("avatar", { size: "small", initials: "RO", accessibilityLabel: "Robin" }), text(ctx, "bodyStrong", "Robin")]), row(ctx, [ctx.render("icon", { glyph: "globe", tone: "muted" }), text(ctx, "body", "1h 52m", "muted")])]),
          split(row(ctx, [button("download", "Download"), button("user", "Invite"), button("more", "More")], "none"), row(ctx, [button("refresh", "Shuffle"), button("play", "Play", "primary")])),
          bleed(ctx.render("chips", { selection: "none", layout: "scroll", accessibilityLabel: "Playlist tools", items: [["Add", "plus"], ["Mix", "sliders"], ["Edit", "list"], ["Sort", "filter"], ["Name", "edit"]].map(([label, leadingIcon]) => ({ label, leadingIcon })) })),
          rows(ctx, [["Platform Nine", "THE LAST BUS"], ["Window", "Paper Harbour"], ["Night Ferry", "Low Tide Club"], ["Two Stops Early", "Fern and Fox"]].map(track)),
        ]),
      });
    },
  });

  defineScreen({
    id: "refWise",
    group: "reference",
    title: "Cards",
    summary: "Made for Wise, light. One card, three actions and a floating bar.",
    render(ctx) {
      const action = ([glyph, label]) => center(group(ctx, [center(ctx.render("iconButton", { emphasis: "primary", glyph, accessibilityLabel: label })), text(ctx, "labelSmall", label, "accent")]));
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Cards", actions: [ctx.render("fab", { size: "small", label: "extended", glyph: "", labelContent: "Order a card" })] }),
        bottomBar: ctx.render("tabBar", { selected: 0, items: [["home", "Home"], ["card", "Card"], ["user", "Recipients"], ["send", "Payments"]].map(([glyph, label]) => ({ glyph, label })) }),
        content: ctx.stack([
          inset("85%", ctx.render("surface", { level: "inverse", content: split(ctx.render("icon", { glyph: "card", size: "large", tone: "inverse" }), text(ctx, "heading", "Trail", "inverse")) })),
          center(row(ctx, [text(ctx, "bodyStrong", "Physical card"), text(ctx, "bodyStrong", "•••• 2718")], "lg")),
          inset("90%", ctx.render("grid", { columns: "three", items: [["grid", "Show PIN"], ["card", "Card details"], ["lock", "Freeze card"]].map(action) })),
          section(ctx, "Manage card", [rows(ctx, [{ title: "Manage payment methods", leading: "icon", leadingContent: "settings", trailing: "chevron" }])]),
        ], { gap: "xxl" }),
      });
    },
  });
})();
