(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, wide, scrolling, split, rows, quick } = screenParts;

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
})();
