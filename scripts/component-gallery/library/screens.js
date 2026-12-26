// The sample screens of shared/design-system/screens.md, composed only from components.
// render(ctx, view, state) returns one screen that fills its positioned, sized parent. `views` are the overlays a screen can show.
// `on` maps the name of something tappable to what it does in the live gallery, in place of the tap notice: (screen, target) => void, with
// the `screen` helpers of live.js. `on.row` is for rows that hold a button of their own. A tap that changes the screen writes it to
// `screen.state` as well, which render() draws from, so another style shows the same. `overlays` are the ones a tap can open.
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
  const signInButton = (ctx, state) => ({ label: "Sign in", ...(state.busyUntil ? { state: "loading" } : {}) });
  /** Waits out the rest of the loading time, also after the screen was drawn again. */
  const finishSignIn = ({ el, ctx, state, swap, say }) => {
    if (!state.busyUntil) return;
    setTimeout(() => {
      if (!el.isConnected) return;
      delete state.busyUntil;
      swap(el.querySelector('.ds-button[aria-busy="true"]'), ctx.render("button", { width: "fill", ...signInButton(ctx, state) }));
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

  /* ---------- Sign in ---------- */
  defineScreen({
    id: "signIn",
    on: { "Sign in": signIn },
    resume: finishSignIn,
    title: "Sign in",
    summary: "A form with an error, a notice and two ways in.",
    render: (ctx, view, state = {}) => screen(ctx, {
      content: ctx.render("readableColumn", { width: "narrow", content: column(ctx, [
        group(ctx, [ctx.render("icon", { glyph: "pin", size: "large", tone: "accent" }), text(ctx, "display", "Trail"), text(ctx, "body", "Plan a walk, bring a friend.", "muted")]),
        ctx.render("inlineNotice", { tone: "danger", title: "That password is not right", body: "Try again or reset it." }),
        ctx.render("formField", { label: "Email", helper: "", input: ctx.render("textInput", { kind: "email", adornment: "leadingIcon", leadingIcon: "mail", state: "filled", value: "sam@example.com" }) }),
        ctx.render("formField", { label: "Password", requirement: "required", helper: "At least 10 characters", input: ctx.render("textInput", { kind: "secure", adornment: "leadingIcon", leadingIcon: "lock", state: "error" }) }),
        ctx.render("checkbox", { state: "checked", label: "Keep me signed in" }),
        ctx.render("buttonGroup", { axis: "stack", distribution: "fill", accessibilityLabel: "Sign in", buttons: [signInButton(ctx, state), { label: "Continue with a passkey", emphasis: "secondary", leadingIcon: "globe" }] }),
        ctx.render("link", { placement: "standalone", label: "Forgot your password?" }),
      ]) }),
    }),
  });

  /* ---------- Routes ---------- */
  defineScreen({
    id: "home",
    on: { Save: save, Saved: save },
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
          bleed(ctx.render("chips", { selection: "single", layout: "scroll", selected: [0], items: ["All", "Nearby", "Under 1 hour", "Dog friendly", "Step free"].map((label) => ({ label })) })),
          section(ctx, "This week", [group(ctx, [
            ctx.render("card", { emphasis: "plain", media: "top", mediaContent: picture(ctx), title: "Morning walk", body: "Three stops along the river, about forty minutes at an easy pace.", content: tags(ctx, [["Easy", "success"], ["4.2 km", "neutral"], ["New", "accent"]]), actions: [saveButton(state), { label: "Start" }] }),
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
  defineScreen({ id: "route", on: onRoute, overlays: routeOverlays, title: "Route detail", summary: "One walk: a picture, numbers, stops and details.", render: (ctx) => screen(ctx, route(ctx)) });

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
  const split = (a, b) => `<div class="screen-split">${a}${b}</div>`;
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
          group(ctx, [text(ctx, "caption", "P-18", "subtle"), row(ctx, [ctx.render("icon", { glyph: "globe", size: "large", tone: "accent" }), text(ctx, "title", "Open the harbour routes")])]),
          bleed(ctx.render("tabs", { width: "scroll", selected: 2, accessibilityLabel: "Project", items: ["Overview", "Activity", "Projects", "Top Priority"].map((label) => ({ label })) })),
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
          group(ctx, [text(ctx, "title", "Slow Trains"), row(ctx, [ctx.render("avatar", { size: "small", content: "image", source: "sample:5", initials: "RO", accessibilityLabel: "Robin" }), text(ctx, "bodyStrong", "Robin")]), row(ctx, [ctx.render("icon", { glyph: "globe", tone: "muted" }), text(ctx, "body", "1h 52m", "muted")])]),
          split(row(ctx, [button("download", "Download"), button("user", "Invite"), button("more", "More")], "none"), row(ctx, [button("refresh", "Shuffle"), playButton(ctx, state)])),
          bleed(ctx.render("chips", { selection: "none", layout: "scroll", accessibilityLabel: "Playlist tools", items: [["Add", "plus"], ["Mix", "sliders"], ["Edit", "list"], ["Sort", "filter"], ["Name", "edit"]].map(([label, leadingIcon]) => ({ label, leadingIcon })) })),
          rows(ctx, [["Platform Nine", "THE LAST BUS", "sample:3"], ["Window", "Paper Harbour", "sample:4"], ["Night Ferry", "Low Tide Club", "sample:6"], ["Two Stops Early", "Fern and Fox", "sample:1"]].map(track)),
        ]),
      });
    },
  });

  /** The face of an invented payment card: its mark and name, the chip, the holder. */
  const payCard = (ctx) => `<div class="screen-payCard">${split(ctx.render("icon", { glyph: "card", size: "large", tone: "inverse" }), text(ctx, "heading", "Trail", "inverse"))}<div class="screen-chip">${ctx.render("surface", { level: "raised", corner: "xs", content: "" })}</div>${text(ctx, "label", "ROBIN OAKES", "inverse")}</div>`;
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
          inset("85%", ctx.render("surface", { level: "inverse", corner: "md", content: payCard(ctx) })),
          center(row(ctx, [text(ctx, "bodyStrong", "Physical card"), text(ctx, "bodyStrong", "•••• 2718")], "lg")),
          inset("90%", ctx.render("grid", { columns: "three", items: [["grid", "Show PIN"], ["card", "Card details"], ["lock", "Freeze card"]].map(action) })),
          section(ctx, "Manage card", [rows(ctx, [{ title: "Manage payment methods", leading: "icon", leadingContent: "settings", trailing: "chevron" }])]),
        ], { gap: "xxl" }),
      });
    },
  });

  const permissionSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Permission requested", actions: [], content: group(ctx, [
    text(ctx, "body", "Run a command", "muted"),
    ctx.render("codeSnippet", { kind: "block", code: "bun run db:reset\nbun test auth" }),
    text(ctx, "caption", "Always allows bun * in this project, from now on.", "subtle"),
    ctx.render("actionTile", { layout: "inline", glyph: "mic", label: "Say what to do instead", caption: "" }),
    `<div class="screen-answers">${split(ctx.render("button", { size: "compact", emphasis: "danger", label: "Deny" }), ctx.render("buttonGroup", { accessibilityLabel: "Allow", buttons: [{ size: "compact", emphasis: "secondary", label: "Always" }, { size: "compact", label: "Allow once" }] }))}</div>`,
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
        content: `<div class="screen-middle">${ctx.stack([
          column(ctx, [text(ctx, "caption", "Waiting for you · Login screen rewrite", "subtle"), text(ctx, "display", "The auth tests need a clean database. Waiting for your approval."), text(ctx, "body", "Next: Then run the auth tests.", "muted")]),
          ctx.render("meter", { kind: "segments", segments: 4, label: "4 of 4 · Auth tests", value: 0.75, valueText: "" }),
          split(row(ctx, [ctx.render("statusLabel", { tone: "success", label: "1 running" }), ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "Details", trailingIcon: "chevronRight" })], "md"), row(ctx, [ctx.render("icon", { glyph: "refresh", size: "small", tone: "muted" }), text(ctx, "code", "now", "subtle")], "xs")),
          ctx.render("inlineNotice", { tone: "warning", title: "Approval needed", body: "bun run db:reset, bun test auth", action: "link", actionLabel: "Review" }),
        ], { gap: "xl" })}</div>`,
      });
    },
  });

  /* Two screens of a music app, with a mini player over the Tab Bar. */
  const line = (items) => bleed(`<div class="screen-line">${items.join("")}</div>`);
  const cover = (ctx, source, accessibilityLabel, ratio = "square") => ctx.render("image", { source, ratio, accessibilityLabel });
  const carousel = (ctx, itemWidth, accessibilityLabel, pages) => bleed(ctx.render("carousel", { kind: "peek", itemWidth, accessibilityLabel, pages }));
  const musicTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["search", "Search"], ["library", "Your Library"], ["plus", "Create"]].map(([glyph, label]) => ({ glyph, label })) });
  const playerButton = (ctx, state) => ctx.render("iconButton", { emphasis: "tertiary", glyphFill: "solid", ...(state.playing ? { glyph: "pause", accessibilityLabel: "Pause" } : { glyph: "play", accessibilityLabel: "Play" }) });
  const playPlayer = (screen, button) => { screen.state.playing = !screen.state.playing; screen.swap(button, playerButton(screen.ctx, screen.state)); };
  const player = (ctx, state) => {
    const button = (glyph, accessibilityLabel) => ctx.render("iconButton", { emphasis: "tertiary", glyph, accessibilityLabel });
    return `<div class="screen-player">${ctx.render("surface", { level: "raised", corner: "sm", content: "" })}<div class="screen-player-line">${cover(ctx, "sample:6", "Cover")}${group(ctx, [text(ctx, "label", "Night Ferry"), text(ctx, "caption", "Low Tide Club", "muted")], "none")}<div class="screen-player-buttons">${button("devices", "Devices")}${button("plusCircle", "Add")}${playerButton(ctx, state)}</div></div>${ctx.render("progressBar", { value: 0.3, accessibilityLabel: "Night Ferry" })}</div>`;
  };
  const PLAYER_WORDS = 96;
  /** Gives the player's labels their room: buttons go from the end, except the last, and the second label when the two are taller than the strip. */
  const fitPlayer = ({ el }) => {
    const strip = el.querySelector(".screen-player-line"), words = strip.querySelector(".ds-stack"), [name, artist] = words.children;
    const fit = () => {
      const buttons = [...strip.querySelectorAll(".screen-player-buttons > button")], play = buttons.pop(), focused = buttons.find((x) => x === document.activeElement);
      for (const x of buttons) x.hidden = false;
      while (buttons.length && words.clientWidth < PLAYER_WORDS) buttons.pop().hidden = true;
      if (focused?.hidden) play.focus();
      else focused?.focus();
      artist.toggleAttribute("data-unseen", name.offsetHeight + artist.offsetHeight > strip.clientHeight);
    };
    fit();
    const watch = new ResizeObserver(fit);
    for (const x of [strip, name]) watch.observe(x);
  };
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
    on: { Back: (screen) => screen.leave(), Follow: follow, Following: follow, Play: playPlayer, Pause: playPlayer },
    resume: fitPlayer,
    title: "Search results",
    summary: "Made for Spotify, dark. A quiet search field, artists to follow and rows that scroll sideways.",
    render(ctx, view, state = {}) {
      const artist = (title, avatar) => ({ title, titleIcon: "verified", titleIconLabel: "Verified", subtitle: "Artist", pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", accessibilityLabel: title, ...avatar }), trailing: "control", trailingContent: ctx.render("button", followButton(state, title)) });
      const picture = (source) => ({ content: "image", source });
      return screen(ctx, {
        bottomBar: musicTabs(ctx, 1),
        floating: player(ctx, state),
        content: blocks(ctx, [
          column(ctx, [
            `<div class="screen-fill">${ctx.render("iconButton", { emphasis: "tertiary", glyph: "arrowLeft", accessibilityLabel: "Back" })}${ctx.render("searchField", { tone: "quiet", state: "filled", value: "l", placeholder: "Search" })}</div>`,
            bleed(ctx.render("chips", { selection: "none", layout: "scroll", accessibilityLabel: "Kinds of result", items: ["Artists", "Playlists", "Genres & Moods", "Songs", "Albums"].map((label) => ({ label })) })),
            rows(ctx, [artist("Low Tide Club", picture("sample:6"))]),
          ]),
          section(ctx, "Featuring Low Tide Club", [carousel(ctx, 122, "Featuring Low Tide Club", [["sample:3", "Harbour Hours"], ["sample:5", "Low Tide Club Radio"], ["sample:2", "Slow Trains"]].map(([source, name]) => group(ctx, [cover(ctx, source, name), text(ctx, "label", name)])))]),
          rows(ctx, [
            artist("Lanterns", { initials: "L" }), artist("Lark", picture("sample:4")),
            { title: "Weekly Finds", subtitle: "Playlist · Made for you", pressable: true, lines: "two", leadingSlot: cover(ctx, "sample:1", "Cover"), trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "plusCircle", accessibilityLabel: "Add" }) },
            { title: "Long winter?", subtitle: "Genre", lines: "two", leadingSlot: cover(ctx, "sample:6", "Cover") },
          ]),
          section(ctx, "Music videos", [carousel(ctx, 280, "Music videos", ["sample:2", "sample:3"].map((source) => cover(ctx, source, "Music video", "wide")))]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refSpotifyHome",
    group: "reference",
    on: { Play: playPlayer, Pause: playPlayer },
    resume: fitPlayer,
    title: "Music home",
    summary: "Made for Spotify, dark. Picture tiles, one large invitation and a mini player.",
    render(ctx, view, state = {}) {
      const tile = ([label, source]) => ctx.render("actionTile", { layout: "inline", label, caption: "", ...(source ? { source } : { glyph: "heart", glyphFill: "solid" }) });
      return screen(ctx, {
        bottomBar: musicTabs(ctx, 0),
        floating: player(ctx, state),
        content: blocks(ctx, [
          column(ctx, [
            line([ctx.render("avatar", { size: "small", content: "image", source: "sample:5", initials: "RO", accessibilityLabel: "Robin" }), ctx.render("chips", { selection: "single", layout: "scroll", selected: [0], accessibilityLabel: "Show", items: ["All", "Music", "Podcasts", "Audiobooks"].map((label) => ({ label })) })]),
            ctx.render("grid", { columns: "two", items: [["Night Ferry Radio", "sample:6"], ["Weekly Finds", "sample:1"], ["Slow Trains", "sample:2"], ["Low Tide Club", "sample:3"], ["Liked Songs"], ["Fern and Fox Mix", "sample:4"], ["Paper Harbour", "sample:5"], ["Two Stops Early Radio", "sample:1"]].map(tile) }),
          ]),
          ctx.render("surface", { level: "sunken", corner: "lg", content: `<div class="screen-breath" style="--tall:220px">${group(ctx, [text(ctx, "display", "Your year in sound", "accent"), text(ctx, "body", "See which songs you and your friends share.", "accent"), ctx.render("button", { size: "compact", label: "Let's go" })])}</div>` }),
          section(ctx, "Fresh this Friday", [carousel(ctx, 164, "Fresh this Friday", [["sample:3", "New songs from Fern and Fox and Lark"], ["sample:4", "From artists you follow, plus picks for you"], ["sample:2", "The week's quiet releases"]].map(([source, words]) => group(ctx, [cover(ctx, source, "Cover"), text(ctx, "caption", words, "muted")])))]),
        ]),
      });
    },
  });

  /* Two list pages of a planning app, with the bottom bar of `refLinear`. */
  const planBars = (ctx, title, selected) => ({
    topBar: ctx.render("topBar", { title, actions: [{ glyph: "compose", label: "New issue" }, { glyph: "more", label: "More" }] }),
    bottomBar: ctx.render("tabBar", { labels: "none", selected, items: [{ glyph: "inbox", label: "Inbox", badge: true }, { glyph: "pullRequest", label: "Reviews" }, { glyph: "focus", label: "My issues" }, { glyph: "chevronsUpDown", label: "Teams" }] }) + ctx.render("fab", { label: "icon", glyph: "note", labelContent: "New note" }),
  });
  const planTabs = (ctx, accessibilityLabel, items) => bleed(ctx.render("tabs", { width: "scroll", selected: 0, accessibilityLabel, items }));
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
          bleed(ctx.render("divider")),
          part("Backlog", "circleDashed", "muted", ["Count failed syncs by their cause"]),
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
        content: `<div class="screen-foot">${column(ctx, [
          `<div class="screen-end">${small(ctx, "Search", "secondary", { leadingIcon: "search" })}</div>`,
          section(ctx, "All accounts", [rows(ctx, [["Mara Pryce", "Card ending in 4410", "MP"], ["Robin Oakes", "robin@example.com", "RO"], ["Tomas Faris", "Card ending in 2087", "TF"], ["Olive Marsh", "Harbour Bank · 5521", "OM"], ["Hugo Varga", "Northern Savings · 3306", "HV"]].map(person))]),
        ])}${ctx.render("inlineNotice", { tone: "neutral", dismissible: true, media: "sample:5", title: "", body: "Find the friends who already walk with Trail.", action: "link", actionLabel: "Open your contacts" })}</div>`,
      });
    },
  });

  const HIDDEN = "••••", ACCOUNTS = [["Main account", "€128.40"], ["Savings", "€0.00"]];
  const balance = (ctx, state) => text(ctx, "title", state.hidden ? HIDDEN : "128.40 EUR");
  const balanceButton = (ctx, state) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", ...(state.hidden ? { glyph: "eye", accessibilityLabel: "Show balance" } : { glyph: "eyeOff", accessibilityLabel: "Hide balance" }) });
  const hideBalance = ({ ctx, el, state, swap }, button) => {
    state.hidden = !state.hidden;
    swap(button.parentElement.querySelector(".ds-text"), balance(ctx, state));
    el.querySelectorAll(".screen-wallet").forEach((card, i) => { card.querySelectorAll(".ds-listItem-title")[1].textContent = state.hidden ? HIDDEN : ACCOUNTS[i][1]; });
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
      const account = ([name, amount]) => ctx.render("card", { emphasis: "plain", title: "", body: "", content: `<div class="screen-wallet">${rows(ctx, [{ title: name, trailing: "chevron" }, { title: state.hidden ? HIDDEN : amount, leading: "icon", leadingSlot: ctx.render("icon", { glyph: "globe" }), trailing: "chevron" }])}${small(ctx, "Account details", "secondary", { leadingIcon: "bank" })}</div>` });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "", leadingContent: ctx.render("avatar", { size: "medium", initials: "RO", accessibilityLabel: "Robin Oakes", badge: { kind: "dot", tone: "danger" } }), actions: [small(ctx, "Invite friends", "primary"), small(ctx, "Do more", "secondary", { trailingIcon: "plus" })] }),
        bottomBar: moneyTabs(ctx, 0),
        content: column(ctx, [
          ctx.render("inlineNotice", { tone: "danger", emphasis: "solid", title: "Your Trail account is paused.", body: "One detail about you is still open.", action: "button", actionLabel: "Finish setting up" }),
          group(ctx, [text(ctx, "body", "Total balance", "muted"), row(ctx, [balance(ctx, state), balanceButton(ctx, state), ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "chart", accessibilityLabel: "Insights" })])], "xs"),
          line([small(ctx, "Send", "primary"), small(ctx, "Add money"), small(ctx, "Request"), small(ctx, "Upload", "secondary", { leadingIcon: "focus" })]),
          carousel(ctx, "88%", "Accounts", ACCOUNTS.map(account)),
          center(ctx.render("pageIndicator", { count: 2, current: 1 })),
          ctx.render("inlineNotice", { tone: "info", dismissible: true, glyph: "card", title: "Order a Trail card", body: "Pay with the money you keep here." }),
        ]),
      });
    },
  });
})();
