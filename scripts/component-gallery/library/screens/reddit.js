(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, wide, scrolling, split, rows, quick } = screenParts;

  const pill = (ctx, label, leadingIcon) => ctx.render("button", { size: "compact", emphasis: "secondary", label, leadingIcon });
  /** Who posted, where and when, over a post or a comment. `look` is an Avatar's content; `end` stands before the last button. */
  const byline = (ctx, name, when, look, more = {}) => split(ctx, [ctx.render("avatar", { size: more.size ?? "tiny", accessibilityLabel: "", ...look }), text(ctx, "labelSmall", name), ...(more.tag ? [ctx.render("tag", { label: more.tag })] : []), text(ctx, "caption", when, "muted")], [...(more.end ?? []), quick(ctx, more.glyph ?? "moreVertical", `${more.does ?? "More"} for ${name}`)], { glyphEdge: "end" });
  /** The nearest to one pill with an up vote, the count and a down vote: a Button and an Icon Button, close together. */
  const postActions = (ctx, votes, replies) => split(ctx, [row(ctx, [pill(ctx, votes, "chevronUp"), quick(ctx, "chevronDown", "Vote down", "secondary")], "xs"), pill(ctx, replies, "note")], [quick(ctx, "refresh", "Post again", "secondary"), quick(ctx, "share", "Share", "secondary")]);
  const photo = (source) => ({ content: "image", source, initials: "" });
  const forumTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["plus", "Create"], ["bell", "Inbox"], ["user", "You"]].map(([glyph, label]) => ({ glyph, label })) });
  const post = (ctx, { name, when, look, title, body = [], votes, replies, end }) => group(ctx, [byline(ctx, name, when, look, { end }), text(ctx, "bodyStrong", title), ...body, postActions(ctx, votes, replies)]);
  /** Posts with a line from edge to edge between them. */
  const feed = (ctx, posts) => group(ctx, posts.flatMap((html, i) => (i ? [wide(ctx, ctx.render("divider")), html] : [html])));
  defineScreen({
    id: "refRedditFeed",
    title: "Discussion feed",
    summary: "Made for Reddit, dark. Posts with pictures, words, a link and a poll, each with votes and replies.",
    render(ctx) {
      const poll = [["Under the stairs", 0.46], ["On the balcony", 0.31], ["In the hall, sorry", 0.23]].map(([label, value]) => ctx.render("meter", { kind: "bar", label, value }));
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "menu", title: "", search: { state: "empty", placeholder: "Find a topic" }, actions: [], below: ctx.render("tabs", { width: "scroll", selected: 0, accessibilityLabel: "Feeds", items: [{ label: "Picked" }, { label: "Joined" }] }) }),
        bottomBar: forumTabs(ctx, 0),
        content: feed(ctx, [
          post(ctx, { name: "g/hillwalking", when: "4h", look: photo("sample:1"), end: [ctx.render("button", { size: "compact", label: "Join" })], title: "First clear morning in three weeks", body: [ctx.render("carousel", { kind: "paged", accessibilityLabel: "The morning", pages: [["sample:1", "Hills under a low sun"], ["sample:3", "The bay behind them"]].map(([source, accessibilityLabel]) => ctx.render("image", { source, ratio: "tall", accessibilityLabel })) })], votes: "214", replies: "81" }),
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
  /** A comment with its replies under it, each level beside a line of its own. The first of a thread has the word on its reply button. */
  const comment = (ctx, c, first = true) => group(ctx, [
    byline(ctx, c.name, c.when, c.look, { size: "small", tag: c.tag, glyph: "globe", does: "Translation" }),
    text(ctx, "body", c.words),
    split(ctx, [], [quick(ctx, "moreVertical", `More for ${c.name}`), first ? ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "compose", label: "Answer" }) : quick(ctx, "compose", `Reply to ${c.name}`), quick(ctx, "gift", "Give an award"), quick(ctx, "chevronUp", "Vote up"), text(ctx, "labelSmall", c.votes, c.voted ? "accent" : "muted"), quick(ctx, "chevronDown", "Vote down")], { endGap: "none", glyphEdge: "end" }),
    ...(c.replies?.length ? [`<div class="screen-thread">${ctx.render("divider", { axis: "vertical" })}${group(ctx, [...c.replies.map((r) => comment(ctx, r, false)), ...(c.more ? [row(ctx, [ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "plusCircle", label: c.more })])] : [])])}</div>`] : []),
  ]);
  defineScreen({
    id: "refRedditThread",
    title: "Post and replies",
    summary: "Made for Reddit, dark. A paid post over replies four levels deep, with a field to join in.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "close", title: "g/lighthousetv", actions: [{ glyph: "search", label: "Search in replies" }, { glyph: "sliders", label: "Sort" }, { glyph: "moreVertical", label: "More" }, ctx.render("avatar", { size: "small", ...photo("sample:5"), accessibilityLabel: "Your profile" })] }),
      bottomBar: ctx.render("toolbar", { accessibilityLabel: "Reply", content: ctx.render("textInput", { state: "empty", placeholder: "Say something kind", accessibilityLabel: "Your reply", adornment: "leadingIcon", leadingIcon: "plus" }) }),
      floating: ctx.render("fab", { size: "small", glyph: "chevronDown", labelContent: "Next reply" }),
      content: group(ctx, [
        byline(ctx, "paperharbour_boats", "Paid post", { initials: "PH" }),
        ctx.render("grid", { columns: "two", items: [text(ctx, "body", "A seat on the last boat, booked before you leave the house. One price, also in the rain.", "muted"), ctx.render("image", { source: "sample:4", ratio: "square", accessibilityLabel: "The harbour at dusk" })] }),
        rows(ctx, [{ title: "Paper Harbour Boats", subtitle: "Travel · 4.7 · 90k downloads", lines: "two", leadingSlot: ctx.render("image", { source: "sample:3", ratio: "square", accessibilityLabel: "" }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Get the app" }) }]),
        wide(ctx, ctx.render("divider")),
        ...REPLIES.map((c) => comment(ctx, c)),
      ]),
    }),
  });

  /** One number of a person's page over what it counts. */
  const figure = (ctx, value, label) => ctx.stack([text(ctx, "bodyStrong", value), text(ctx, "caption", label, "muted")], { gap: "none" });
  defineScreen({
    id: "refRedditProfile",
    title: "Your page",
    summary: "Made for Reddit, dark. A person, four numbers, four tabs and what they posted.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leadingContent: ctx.render("button", { size: "compact", emphasis: "tertiary", label: "robin_oakes", trailingIcon: "chevronDown" }), actions: [{ glyph: "search", label: "Search your page" }, { glyph: "settings", label: "Settings" }, { glyph: "moreVertical", label: "More" }] }),
      bottomBar: forumTabs(ctx, 3),
      content: group(ctx, [
        split(ctx, [`<div class="screen-reddit-portrait">${ctx.render("mediaTile", { shape: "circle", source: "sample:5", title: "", caption: "", accessibilityLabel: "Your picture" })}</div>`], [ctx.render("button", { size: "compact", emphasis: "secondary", label: "Change" }), ctx.render("button", { size: "compact", label: "Write" })], { align: "top" }),
        ctx.stack([text(ctx, "title", "Robin of the Quay"), text(ctx, "caption", "p/robin_oakes · 12 readers", "muted")], { gap: "xxs" }),
        row(ctx, [ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "Add your website", trailingIcon: "chevronRight" }), ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "9 ribbons", trailingIcon: "chevronRight" })], "lg"),
        `<div class="screen-reddit-figures">${[["3.1k", "Thanks"], ["58", "Posts"], ["6y", "Here for"], ["5", "Groups"]].map(([value, label]) => figure(ctx, value, label)).join(ctx.render("divider", { axis: "vertical" }))}</div>`,
        wide(ctx, ctx.render("tabs", { width: "fill", selected: 0, accessibilityLabel: "Your page", items: ["Posts", "Replies", "Kept", "About"].map((label) => ({ label })) })),
        row(ctx, [pill(ctx, "Sort and filter", "sliders")]),
        ctx.render("actionTile", { layout: "inline", glyph: "eye", label: "Everyone sees every post", caption: "" }),
        wide(ctx, ctx.render("divider")),
        feed(ctx, [
          post(ctx, { name: "g/smallharbours", when: "3w", look: photo("sample:3"), title: "I counted the lamps on the north quay so that you do not have to", body: [ctx.render("image", { source: "sample:6", ratio: "wide", accessibilityLabel: "Lit windows at night" })], votes: "88", replies: "31" }),
          post(ctx, { name: "g/slowbread", when: "2mo", look: { initials: "SB" }, title: "The apple starter: an update", body: [text(ctx, "body", "My grandmother was right.", "muted")], votes: "140", replies: "26" }),
        ]),
      ]),
    }),
  });

  const SAYING = "- **Taste and keeping:** most people say it stays good for longer. [“Day four and still soft.”](https://bread.example.com)\n- **Time:** many warn that the first month is slow and a little sticky.";
  defineScreen({
    id: "refRedditSearch",
    title: "Search a discussion app",
    summary: "Made for Reddit, light. A summary with its sources, posts and groups to join.",
    render(ctx) {
      const found = (name, when, look, title, counts) => group(ctx, [byline(ctx, name, when, look), text(ctx, "label", title), text(ctx, "caption", counts, "muted")]);
      const place = (title, subtitle, look, joined) => ({ title, subtitle, pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "medium", accessibilityLabel: "", ...look }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: joined ? "secondary" : "primary", label: joined ? "Joined" : "Join" }) });
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", search: { tone: "quiet", state: "filled", icon: "none", value: "is slow bread better?" }, actions: [ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "bolt", label: "Ask" })] }),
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
})();
