(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, text, scrolling, wide, split, rows } = screenParts;

  defineScreen({
    id: "refLinear",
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

  defineScreen({
    id: "refLinearHome",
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
})();
