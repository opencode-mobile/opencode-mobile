(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, text, scrolling, wide, split, rows, quick } = screenParts;

  defineScreen({
    id: "refLinear",
    title: "Journey page",
    summary: "Made for Linear, dark. Dense plain rows under pill tabs.",
    render(ctx) {
      const icon = (glyph, tone) => ctx.render("icon", { glyph, tone, size: "medium", fill: "solid" });
      const MARKS = { on: ["success", "check", "Going well"], risk: ["warning", "clock", "Running late"], off: ["danger", "chevronDown", "Stalled"] };
      const project = ([glyph, tone, title, mark]) => { const [markTone, leadingIcon, accessibilityLabel] = MARKS[mark]; return { title, leadingSlot: icon(glyph, tone), trailingSlot: ctx.render("tag", { tone: markTone, leadingIcon, label: "", accessibilityLabel }) }; };
      const projects = (title, list) => group(ctx, [ctx.render("sectionHeader", { title }), rows(ctx, list.map(project))], "none"); // Dense: the header sits right on its rows.
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "plus", label: "Add" }, { glyph: "more", label: "More" }] }),
        bottomBar: ctx.render("tabBar", { labels: "none", selected: 3, items: [{ glyph: "inbox", label: "Letters" }, { glyph: "search", label: "Search" }, { glyph: "bolt", label: "Buzz" }, { glyph: "send", label: "Journeys" }] }) + ctx.render("fab", { label: "icon", glyph: "edit", labelContent: "New task" }),
        content: column(ctx, [
          ctx.render("pageHeader", { icon: "beside", eyebrow: "P-18", glyph: "globe", title: "Open the harbour routes", subtitle: "" }),
          scrolling(ctx, "tabs", { width: "scroll", selected: 2, accessibilityLabel: "Journey", items: ["About", "Lately", "Journeys", "Most urgent"].map((label) => ({ label })) }),
          projects("Under way", [["bolt", "warning", "Low-battery route saving", "on"], ["phone", "default", "Offline maps - Coast pilot", "on"], ["pin", "accent", "Live Walk Sharing with Friends", "on"], ["card", "info", "Regional ticket prices", "off"], ["send", "accent", "Island launch", "on"], ["calendar", "danger", "Planned Group Walks", "risk"]]),
          projects("Finding out", [["globe", "success", "Clearer turn-by-turn view", "on"]]),
          projects("Hunch", [["chart", "muted", "Yearly summary for guides and their groups", "on"]]),
        ]),
      });
    },
  });

  /* Two list pages of a planning app, with the bottom bar of `refLinear`. */
  const planBars = (ctx, title, selected) => ({
    topBar: ctx.render("topBar", { title, actions: [{ glyph: "compose", label: "New task" }, { glyph: "more", label: "More" }] }),
    bottomBar: ctx.render("tabBar", { labels: "none", selected, items: [{ glyph: "inbox", label: "Letters", badge: true }, { glyph: "pullRequest", label: "Checks" }, { glyph: "focus", label: "My share" }, { glyph: "chevronsUpDown", label: "Crews" }] }) + ctx.render("fab", { label: "icon", glyph: "note", labelContent: "New note" }),
  });
  const planTabs = (ctx, accessibilityLabel, items) => scrolling(ctx, "tabs", { width: "scroll", selected: 0, accessibilityLabel, items });
  const mark = (ctx, glyph, tone) => ctx.render("icon", { glyph, tone, size: "medium" });
  const dense = (ctx, title, items) => group(ctx, [ctx.render("sectionHeader", { title }), rows(ctx, items)], "none");

  defineScreen({
    id: "refLinearReviews",
    title: "Checks",
    summary: "Made for Linear, dark. Three groups of one-line rows with their age.",
    render(ctx) {
      const part = (title, glyph, tone, list) => dense(ctx, title, list.map(([title, age]) => ({ title, leadingSlot: mark(ctx, glyph, tone), trailing: "value", trailingContent: age })));
      return screen(ctx, {
        ...planBars(ctx, "Checks", 1),
        content: column(ctx, [
          planTabs(ctx, "Checks", [{ label: "From me" }, { label: "To check" }]),
          part("Ready to land", "pullRequest", "success", [["Offline map chip that never scrolls", "9d"], ["Walk Lab: say which watch is paired", "9d"], ["Watch: pair again on its own after a restart", "12d"], ["Show the safety notes on every route page", "3w"]]),
          part("Sketches", "pullRequestDraft", "muted", [["#218 Route sharing with a live position", "18h"], ["Move the route catalogue to its own service", "3mo"]]),
          part("Landed", "pullRequest", "accent", [["Stop the route timeline jumping to its end", "20h"], ["#204 Keep the newest spoken words in view", "20h"], ["Log route ids only, never place names", "1d"], ["Open the last walk from the lock screen", "1d"], ["Keep the map centred when it is turned", "2d"], ["Let a saved walk finish uploading on its own", "2d"]]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refLinearIssues",
    title: "My share",
    summary: "Made for Linear, dark. Two short groups under a tab with a filter.",
    render(ctx) {
      const part = (title, glyph, tone, list) => dense(ctx, title, list.map((title) => ({ title, leadingSlot: mark(ctx, "priority", "muted") + mark(ctx, glyph, tone) })));
      return screen(ctx, {
        ...planBars(ctx, "My share", 2),
        content: column(ctx, [
          planTabs(ctx, "My share", [{ label: "My turn", trailingIcon: "filter" }, { label: "From me" }, { label: "Following" }]),
          part("Next up", "circle", "default", ["Route card while it loads and when it is empty", "Pick a map from a preview with filters", "Polish the pace and climb numbers on a walk"]),
          wide(ctx, ctx.render("divider")),
          part("Someday", "circleDashed", "muted", ["Count failed syncs by their cause"]),
        ]),
      });
    },
  });

  const newIssue = (ctx) => ctx.render("modal", { state: "open", framed: false, title: "Trail app", action: { glyph: "send", label: "Add the task", emphasis: "primary" }, actions: [], content: column(ctx, [
    ctx.render("textInput", { state: "empty", placeholder: "Short name", accessibilityLabel: "Short name" }),
    ctx.render("textArea", { state: "empty", placeholder: "Describe it", accessibilityLabel: "More about it", limit: 0 }),
    scrolling(ctx, "chips", { selection: "none", layout: "scroll", accessibilityLabel: "Details", items: [["Next up", "circle"], ["Urgency", "priority"], ["Caretaker", "user"], ["Journey", "send"]].map(([label, leadingIcon]) => ({ label, leadingIcon })) }),
  ]) });
  /** The sidebar of the same app on a wide window. */
  const planSide = (ctx) => ctx.render("navigationRail", {
    width: "expanded", selected: 0, toggle: true,
    header: split(ctx, [ctx.render("avatar", { size: "small", initials: "TR", accessibilityLabel: "" }), text(ctx, "bodyStrong", "Trail app")], [ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "sliders", accessibilityLabel: "Change the sidebar" })]),
    items: [["inbox", "Letters", 1], ["focus", "My share"], ["pullRequest", "Checks"], ["bolt", "Buzz"], ["star", "Kept close"], ["send", "Journeys"], ["verified", "Launches"], ["target", "Ambitions"], ["grid", "Boards"], ["users", "Crews"], ["settings", "Settings"], ["search", "Search"]].map(([glyph, label, badge]) => ({ glyph, label, badge })),
  });
  defineScreen({
    id: "refLinearInbox",
    sizes: ["phone", "wide"],
    title: "Letters",
    summary: "Made for Linear, dark. Updates in two lines, one of them swiped open.",
    on: { "New task": (screen) => screen.open("newIssue"), Unread: (screen, button) => screen.say(`${button.closest(".ds-swipeActions").querySelector(".ds-listItem-title").textContent} is unread`) },
    overlays: { newIssue: { draw: newIssue, on: { "Add the task": (screen) => { screen.close(); screen.say("Task added", { tone: "success" }); } } } },
    render(ctx) {
      const update = ([source, initials, title, subtitle, age], i) => ctx.render("swipeActions", { state: i === 1 ? "revealed" : "resting", edge: "leading", fullSwipe: true, leading: [{ glyph: "inbox", label: "Unread", tone: "accent" }], row: ctx.render("listItem", { title, subtitle, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", content: source ? "image" : "initials", source, initials, accessibilityLabel: "" }), trailing: "value", trailingContent: age }) });
      return screen(ctx, {
        side: planSide(ctx),
        ...planBars(ctx, "Letters", 0),
        content: column(ctx, [
          planTabs(ctx, "Letters", [{ label: "Pressing" }, { label: "Can wait" }]),
          rows(ctx, [["", "TR", "Quieter alerts on group walks", "Trail bot is done: alerts now wait for a stop", "1h"], ["sample:5", "RO", "Filter routes by surface and climb", "Robin wrote your name in a reply", "3h"], ["sample:5", "RO", "Make the start page easier to scan", "Fresh news on this from Robin", "1d"], ["sample:2", "AL", "Guide pictures on the route page", "Alma says this one is done", "2d"], ["", "TR", "Map opens with a jump", "Trail bot has to ask: keep the old zoom?", "4d"], ["sample:4", "MK", "Autumn launch plans", "Mika asks: What do you think?", "1w"], ["sample:6", "JO", "Saved filters", "Jo wants you to look at it", "1w"]].map(update)),
        ]),
      });
    },
  });

  defineScreen({
    id: "refLinearHome",
    title: "Crews",
    summary: "Made for Linear, dark. The places of a crew as a tree that opens and closes.",
    render(ctx) {
      const place = (glyph, title, more = {}) => ({ glyph, title, ...more }), team = (title, tone, more) => place("folder", title, { tone, ...more });
      const parts = (...more) => [place("focus", "Tasks"), place("refresh", "Rounds"), place("send", "Journeys"), place("grid", "Boards"), ...more];
      const bars = planBars(ctx, "Crews", 3), tree = (label, list) => group(ctx, [ctx.render("sectionHeader", { title: label }), ctx.render("treeRow", { accessibilityLabel: label, rows: list })], "none");
      return screen(ctx, {
        ...bars,
        content: column(ctx, [
          tree("Trail", [place("send", "Journeys"), place("grid", "Boards"), place("target", "Ambitions")]),
          tree("Kept close", [place("send", "Autumn launch"), place("folder", "Watch", { open: true, items: [place("focus", "Pairing on its own"), place("focus", "Pace on the wrist")] })]),
          tree("Your crews", [team("Trail app", "accent", { open: true, items: parts(place("folder", "Archive", { items: [place("send", "Spring launch")] })) }), team("Maps", "success", { items: parts() }), team("Trail watch", "warning", { items: parts() })]),
        ]),
      });
    },
  });

  /* One issue, the sheet with its facts, and a talk with the assistant. */
  const pill = (ctx, label, leadingIcon) => ctx.render("button", { size: "compact", emphasis: "secondary", label, leadingIcon });
  const ISSUE = window.DSLibrary.markdown([
    "A shower that passes in ten minutes should not buzz five phones. One person in the group gets the alert, and the others see it on the map.",
    "Today `RainWatch` and `GroupWalk` both send one, and `AlertQueue` keeps them apart only by their time. `StormWatch` stays as it is.",
    "**Done when:**",
    "- `GroupWalk` asks `AlertQueue` before it sends anything\n- The map shows a small cloud over the next stop\n- A storm still reaches everyone, with a sound\n- The guide can turn the shared alert off for one walk",
    "**Later:**",
    "- Say how long the rain will last\n- Offer a dry place to wait on the way",
  ].join("\n\n"));
  /** The small pills on the page itself; the ones in the sheet are larger. */
  const fact = (ctx, label, leadingIcon) => ctx.render("button", { size: "mini", emphasis: "secondary", label, leadingIcon });
  /** The page of one issue. The bar over its end is a field between two buttons. */
  const issuePage = (ctx, over = "") => screen(ctx, {
    topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "more", label: "More" }] }),
    content: column(ctx, [
      group(ctx, [ctx.render("pageHeader", { eyebrow: "TR-84", glyph: "", title: "One rain alert for a whole group of walkers", subtitle: "" }),
      ctx.render("listItem", { look: "tight", title: "Weather on the way, autumn round", tone: "muted", leadingSlot: text(ctx, "body", "Part of", "muted") + ctx.render("icon", { glyph: "verified", size: "small", tone: "accent" }) }),
      ctx.render("surface", { look: "tight", level: "sunken", content: group(ctx, [
        split(ctx, [fact(ctx, "Next up", "circle"), fact(ctx, "Soon", "priority")], [ctx.render("iconButton", { size: "mini", emphasis: "secondary", glyph: "plus", accessibilityLabel: "Note something else" })]),
        ctx.render("flowLayout", { items: [fact(ctx, "Odile", "user"), fact(ctx, "Rain +2", "tag"), fact(ctx, "Trail watch", "mobile")] }),
      ]) })], "none"),
      ctx.render("renderedMarkdown", { document: ISSUE }),
    ]) + ctx.render("bottomFade"),
    floatingBar: ctx.render("fab", { label: "icon", glyph: "focus", labelContent: "Ask about this alert" }) + ctx.render("textInput", { look: "quiet", state: "empty", placeholder: "Say it", accessibilityLabel: "Your comment" }) + ctx.render("fab", { label: "icon", glyph: "compose", labelContent: "Rewrite this page" }),
  }, over);
  const properties = (ctx) => {
    const line = (glyph, title, tone = "default") => ({ look: "roomy", title, leadingSlot: mark(ctx, glyph, tone) }), empty = (leadingContent, title) => ({ look: "roomy", title, tone: "faint", toneOf: "row", leading: "icon", leadingContent });
    return ctx.render("bottomSheet", { state: "open", framed: false, edge: "floating", title: "At a glance", headEnd: [{ glyph: "close", label: "Close" }], actions: [], content: column(ctx, [
      rows(ctx, [line("circle", "Next up"), line("priority", "Soon"), { look: "roomy", title: "Odile", leadingSlot: ctx.render("avatar", { size: "tiny", content: "image", source: "sample:5", initials: "O", accessibilityLabel: "" }) }, empty("calendar", "No day picked yet")]),
      group(ctx, [ctx.render("sectionHeader", { title: "What it touches" }), ctx.render("flowLayout", { items: [...[["Rain", "#B588FF"], ["Ferries", "#6CE894"], ["Bells", "#439CFF"], ["Wrist", "#B588FF"]].map(([label, leadingDot]) => ctx.render("button", { size: "compact", emphasis: "secondary", label, leadingDot })), quick(ctx, "plus", "Name one more", "secondary")] })]),
      dense(ctx, "Where it belongs", [{ ...line("mobile", "Trail watch", "accent"), look: "tight", pressable: true, trailing: "control", trailingContent: quick(ctx, "chevronRight", "Open Trail watch", "secondary") }, empty("circleDashed", "Not in a season yet")]),
      dense(ctx, "Goes with", [empty("plus", "Tie it to another page")]),
      dense(ctx, "Close to this", [line("circle", "Umbrella count at the start"), line("circle", "Dry places on the map")]),
    ]) });
  };
  defineScreen({
    id: "refLinearIssue",
    title: "One task",
    summary: "Made for Linear, dark. A title, short facts as pills, formatted text, and a glass bar to answer that floats over the end.",
    on: { "Note something else": (screen) => screen.open("properties") },
    overlays: { properties: { draw: properties, light: true } },
    render: (ctx) => issuePage(ctx),
  });
  defineScreen({
    id: "refLinearProperties",
    title: "A task at a glance",
    summary: "Made for Linear, dark. A sheet that floats over a task, with a close button: rows with icons, short words as pills, and what is still empty in grey.",
    fixed: true, // The sheet stands over one phone height of the page.
    render: (ctx) => issuePage(ctx, properties(ctx)),
  });
  defineScreen({
    id: "refLinearChat",
    title: "Ask the assistant",
    summary: "Made for Linear, dark. A page over the task: a question, a plain answer with three small actions, and a field at its foot to go on.",
    fixed: true, // The page stands over one phone height of the task.
    render: (ctx) => issuePage(ctx, ctx.render("modal", {
      look: "linear.talk", state: "open", framed: false, leading: "close", title: "Rain", headEnd: [{ glyph: "history", label: "Earlier talks" }, { glyph: "plus", label: "New talk" }], actions: [],
      content: ctx.render("chatThread", { start: "top", accessibilityLabel: "Rain", items: [
        { kind: "sent", text: "Will we stay dry?" },
        { kind: "reply", text: "Until about two. After that the hut by the weir is the closest roof.", actions: [["thumbsUp", "Good answer"], ["thumbsDown", "Bad answer"], ["copy", "Copy the answer"]].map(([glyph, label]) => ({ glyph, label, look: "quiet" })) },
      ] }),
      foot: ctx.render("textInput", { look: "quiet", state: "empty", placeholder: "And then?", accessibilityLabel: "Your next question" }),
    })),
  });
})();
