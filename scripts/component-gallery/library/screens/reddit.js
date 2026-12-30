(() => {
  const { defineScreen, defineGlyph, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, wide, scrolling, split, rows, quick } = screenParts;
  // Glyphs of this app that the library has in another shape or not at all.
  defineGlyph("app.repost", { paths: ["M20 12.5A8 8 0 0 0 12 4H9.5", "m12.6 7.2L9.4 4l3.2-3.2", "M4 11.5a8 8 0 0 0 8 8.5h2.5", "m11.4 16.8 3.2 3.2-3.2 3.2"] });
  defineGlyph("app.forward", { mirror: true, paths: ["M13 4.5 21.5 12 13 19.5v-4.3c-4.8 0-7.8 1.2-10.3 4.6.6-6 4-10.4 10.3-11z"] });
  defineGlyph("app.answer", { mirror: true, paths: ["m10 3.5-6.5 6.5 6.5 6.5", "M3.5 10H14a6.5 6.5 0 0 1 6.5 6.5v4"] });
  defineGlyph("app.medal", { paths: ["M5 9a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "m6.6 13.6-3.4 5 3.5.3 1.7 2.8 3-5.6", "m17.4 13.6 3.4 5-3.5.3-1.7 2.8-3-5.6"] });
  defineGlyph("app.tune", { paths: ["M2.5 7H14", "M14 7a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0", "M3.2 17a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0", "M10 17h11.5"] });

  const pill = (ctx, label, leadingIcon, look) => ctx.render("button", { size: "compact", emphasis: "secondary", look, label, leadingIcon });
  /** A small bare button, with one of the looks of a style. */
  const small = (ctx, glyph, accessibilityLabel, look, more = {}) => ctx.render("iconButton", { size: "compact", emphasis: "tertiary", look, glyph, accessibilityLabel, ...more });
  /** Who posted, where and when, over a post or a comment. `look` is an Avatar's content; `end` stands before the last button. */
  const byline = (ctx, name, when, look, more = {}) => `<div class="screen-reddit-byline">${split(ctx, [ctx.render("avatar", { size: more.size ?? "tiny", accessibilityLabel: "", ...look }), row(ctx, [text(ctx, "label", name), ...(more.tag ? [ctx.render("tag", { look: "plain", tone: "info", label: more.tag })] : []), text(ctx, "caption", `· ${when}`, "muted")], "xs")], [...(more.end ?? []), small(ctx, more.glyph ?? "moreVertical", `${more.does ?? "More"} for ${name}`, more.glyphLook)], { glyphEdge: more.inset ? "none" : "end" })}</div>`;
  /** A small button with a faint line, as wide as what is in it. */
  const count = { size: "compact", emphasis: "secondary", look: "reddit.count" }, bare = (leadingIcon, label) => ({ ...count, words: "hidden", leadingIcon, label });
  /** The votes with both arrows in one shape, the replies, and two buttons at the end. */
  const postActions = (ctx, votes, replies, voted) => split(ctx, [ctx.render("buttonGroup", { look: "joined", accessibilityLabel: "Votes", buttons: [{ ...count, ...(voted ? { look: "reddit.voted" } : {}), leadingIcon: "blockUp", label: votes }, bare("blockDown", "Vote down")] }), pill(ctx, replies, "comment", "reddit.count")], [ctx.render("button", bare("app.repost", "Post again")), ctx.render("button", bare("app.forward", "Share"))]);
  const photo = (source) => ({ content: "image", source, initials: "" });
  const forumTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["plus", "Write"], ["bell", "News"], ["user", "Me"]].map(([glyph, label]) => ({ glyph, label })) });
  const post = (ctx, { name, when, look, title, body = [], votes, voted, replies, end }) => group(ctx, [group(ctx, [byline(ctx, name, when, look, { end }), text(ctx, "bodyStrong", title)], "none"), ...body, postActions(ctx, votes, replies, voted)]);
  const pageCount = (ctx, at, count) => `<span data-count="${count}">${ctx.render("tag", { label: `${at} / ${count}` })}</span>`;
  /** Pictures to turn, with the page's number and the dots on them. live.js keeps the number up to date. */
  const gallery = (ctx, accessibilityLabel, ratio, pictures) => ctx.render("pictureOverlay", { picture: ctx.render("carousel", { kind: "paged", indicator: "over", accessibilityLabel, pages: pictures.map(([source, label]) => ctx.render("image", { source, ratio, accessibilityLabel: label })) }), topEnd: pageCount(ctx, 1, pictures.length) });
  /** Posts with a line from edge to edge between them. */
  const feed = (ctx, posts) => group(ctx, posts.flatMap((html, i) => (i ? [wide(ctx, ctx.render("divider")), html] : [html])));
  defineScreen({
    id: "refRedditFeed",
    title: "Discussion feed",
    summary: "Made for Reddit, dark. Posts with pictures, words, a link and a poll, each with votes and replies.",
    render(ctx) {
      const poll = [["Under the stairs", 0.46], ["On the balcony", 0.31], ["In the hall, sorry", 0.23]].map(([label, value]) => ctx.render("meter", { kind: "bar", label, value }));
      return screen(ctx, {
        topBar: ctx.render("topBar", { look: "reddit.feed", leading: "menu", leadingAction: { badge: { kind: "dot", tone: "accent", accessibilityLabel: "Something new" } }, title: "", search: { state: "empty", placeholder: "Find a topic" }, actions: [], below: ctx.render("tabs", { look: "reddit.feed", width: "scroll", selected: 0, accessibilityLabel: "Feeds", items: [{ label: "This morning" }, { label: "Nearby" }] }) }),
        bottomBar: forumTabs(ctx, 0),
        content: feed(ctx, [
          post(ctx, { name: "g/hillwalking", when: "4h", look: photo("sample:1"), end: [ctx.render("button", { size: "mini", label: "Add" })], title: "First clear morning in three weeks", body: [gallery(ctx, "The morning", "tall", [["sample:1", "Hills under a low sun"], ["sample:3", "The bay behind them"]])], votes: "214", replies: "81" }),
          post(ctx, { name: "g/slowbread", when: "2h", look: { initials: "SB" }, title: "Is it normal for a starter to smell of apples?", body: [text(ctx, "body", "Day nine. It doubles by lunch and then sinks again. My neighbour says to throw it out, my grandmother says to bake.", "muted")], votes: "78", replies: "42" }),
          post(ctx, { name: "g/nighttrains", when: "6h", look: photo("sample:2"), title: "Four windows, one trip north", body: [gallery(ctx, "Four windows", "wide", ["sample:2", "sample:4", "sample:3", "sample:6"].map((source, i) => [source, `Window ${i + 1}`]))], votes: "1.2k", replies: "96" }),
          post(ctx, { name: "g/smallharbours", when: "9h", look: photo("sample:3"), title: "The old ferry runs again from May", body: [ctx.render("listGroup", { header: "", footer: "", rows: [{ title: "Timetable and fares for the summer", subtitle: "harbour.example.com", lines: "two", pressable: true, leadingSlot: ctx.render("image", { source: "sample:3", ratio: "square", accessibilityLabel: "" }), trailingSlot: ctx.render("icon", { glyph: "externalLink", size: "small", tone: "muted" }) }] })], votes: "163", replies: "17" }),
          post(ctx, { name: "g/cyclecommute", when: "11h", look: { initials: "CC" }, title: "Where does your bike sleep?", body: [group(ctx, poll), text(ctx, "caption", "1,204 votes · 2 days left", "muted")], votes: "55", replies: "130" }),
        ]),
      });
    },
  });

  const REPLIES = [
    { name: "quietgravel", when: "18h", look: photo("sample:4"), votes: "75", words: "The best part is that somebody called this in the second thread and everyone told them to calm down.", replies: [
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
    group(ctx, [byline(ctx, c.name, c.when, c.look, { size: "small", tag: c.tag, glyph: "translate", glyphLook: "reddit.link", does: "Translation", inset: true }), text(ctx, "bodyTight", c.words, "soft")], "xxs"),
    split(ctx, [], [small(ctx, "moreVertical", `More for ${c.name}`, "quiet"), first ? ctx.render("button", { size: "compact", emphasis: "tertiary", look: "reddit.quiet", leadingIcon: "app.answer", label: "Answer" }) : small(ctx, "app.answer", `Answer ${c.name}`, "quiet"), small(ctx, "app.medal", "Give an award", "quiet"), row(ctx, [small(ctx, "blockUp", "Vote up", c.voted ? "accent" : "quiet", { glyphFill: c.voted ? "solid" : "outline" }), text(ctx, "labelSmall", c.votes, c.voted ? "accent" : "muted"), small(ctx, "blockDown", "Vote down", "quiet")], "none")]),
    ...(c.replies?.length ? [`<div class="screen-thread">${ctx.render("divider", { axis: "vertical" })}${group(ctx, [...c.replies.map((r) => comment(ctx, r, false)), ...(c.more ? [row(ctx, [ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "plusCircle", label: c.more })])] : [])])}</div>`] : []),
  ]);
  defineScreen({
    id: "refRedditThread",
    title: "Post and replies",
    summary: "Made for Reddit, dark. A paid post over replies four levels deep, with a field to join in.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { look: "small", leading: "close", title: "g/lamps", actions: [{ glyph: "search", label: "Search in replies" }, { glyph: "app.tune", label: "Sort" }, { glyph: "moreVertical", label: "More" }, ctx.render("avatar", { size: "small", ...photo("sample:5"), accessibilityLabel: "Your profile" })] }),
      bottomBar: ctx.render("toolbar", { accessibilityLabel: "Reply", content: ctx.render("textInput", { look: "quiet", state: "empty", placeholder: "Say something kind", accessibilityLabel: "Your reply", adornment: "leadingIcon", leadingIcon: "plus" }) }),
      floating: ctx.render("fab", { size: "small", glyph: "chevronDown", accessibilityLabel: "Next reply" }),
      content: group(ctx, [
        byline(ctx, "paperharbour", "Paid post", photo("sample:3"), { inset: true }),
        `<div class="screen-reddit-ad">${text(ctx, "bodyTight", "The night boat has new blankets. They are grey, heavy and smell faintly of soap. Bring your own cup.", "soft")}${ctx.render("image", { look: "small", source: "sample:4", ratio: "square", accessibilityLabel: "The harbour at dusk" })}</div>`,
        rows(ctx, [{ look: "reddit.app", title: "Paper Harbour Boats", subtitle: "Timetable, tides and soup", lines: "two", leadingSlot: `<div class="screen-reddit-app">${ctx.render("image", { look: "small", source: "sample:3", ratio: "square", accessibilityLabel: "" })}</div>`, trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: "secondary", look: "reddit.fill", label: "Look inside" }) }]),
        wide(ctx, ctx.render("divider", { look: "reddit.band" })),
        ...REPLIES.map((c) => comment(ctx, c)),
      ]),
    }),
  });

  /** One number of a person's page over what it counts. */
  const figure = (ctx, value, label) => ctx.stack([text(ctx, "bodyStrong", value), text(ctx, "micro", label, "muted")], { gap: "none" });
  defineScreen({
    id: "refRedditProfile",
    title: "Your page",
    summary: "Made for Reddit, dark. A person, four numbers, four tabs and what they wrote.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leadingContent: ctx.render("button", { size: "compact", emphasis: "tertiary", label: "robin_oakes", trailingIcon: "chevronDown" }), actions: [{ glyph: "search", label: "Search your page" }, { glyph: "settings", label: "Settings" }, { glyph: "moreVertical", label: "More" }] }),
      bottomBar: forumTabs(ctx, 3),
      content: group(ctx, [
        split(ctx, [ctx.render("avatar", { size: "xxl", ...photo("sample:5"), accessibilityLabel: "Your picture" })], [ctx.render("button", { look: "reddit.snug", size: "medium", emphasis: "secondary", label: "Edit" }), ctx.render("button", { look: "reddit.snug", size: "medium", label: "Invite" })], { align: "top" }),
        ctx.stack([
          text(ctx, "title", "Robin of the Quay"),
          text(ctx, "caption", "On the north quay since spring", "muted"),
          row(ctx, ["Opening hours", "Lamp list"].map((label) => ctx.render("button", { look: "reddit.lead", size: "compact", emphasis: "tertiary", label, trailingIcon: "chevronRight" })), "lg"),
          `<div class="screen-reddit-figures">${[["212", "Lamps"], ["14", "Quays"], ["38", "Walks"], ["3", "Boats"]].map(([value, label]) => figure(ctx, value, label)).join(ctx.render("divider", { axis: "vertical" }))}</div>`,
        ], { gap: "none" }),
        wide(ctx, ctx.render("tabs", { look: "reddit.page", width: "fill", selected: 0, accessibilityLabel: "Your page", items: ["Diary", "Maps", "Songs", "Notes"].map((label) => ({ label })) })),
        column(ctx, [
          row(ctx, [pill(ctx, "Only with pictures", "app.tune", "reddit.filter")]),
          ctx.render("surface", { look: "reddit.row", level: "raised", pressable: true, content: split(ctx, [row(ctx, [ctx.render("icon", { glyph: "eye", size: "small" }), text(ctx, "body", "Guests can read this page from May")], "md")], [ctx.render("icon", { glyph: "chevronRight", size: "small" })]) }),
        ]),
        wide(ctx, ctx.render("divider")),
        feed(ctx, [
          post(ctx, { name: "g/smallharbours", when: "5w", look: photo("sample:3"), title: "I counted the lamps on the north quay so that you do not have to", body: [ctx.render("image", { source: "sample:6", ratio: "wide", accessibilityLabel: "Lit windows at night" })], votes: "88", voted: true, replies: "31" }),
          post(ctx, { name: "g/slowbread", when: "3mo", look: { initials: "SB" }, title: "The apple starter: an update", body: [text(ctx, "body", "My grandmother was right.", "muted")], votes: "140", replies: "26" }),
        ]),
      ]),
    }),
  });

  const band = (ctx, ground, content, look) => ctx.render("pageSection", { look, ground, content });
  const news = (ctx, items) => band(ctx, "raised", rows(ctx, items.map(([title, words, look, source]) => ({ look: "reddit.news", title, subtitle: words.split(" · ")[0], meta: words.split(" · ")[1], pressable: true, lines: "three", leadingSlot: ctx.render("avatar", { size: "small", accessibilityLabel: "", ...look }), ...(source ? { trailingSlot: ctx.render("image", { look: "small", source, ratio: "square", accessibilityLabel: "" }) } : {}) }))), "reddit.list");
  const foldButton = (ctx, folded) => ctx.render("iconButton", { emphasis: "tertiary", glyph: folded ? "chevronDown" : "chevronUp", accessibilityLabel: folded ? "Show what is further away" : "Hide what is further away" });
  const MORE_NEWS = [["g/nighttrains", "Which window seat has the heater? · 6d", photo("sample:2"), "sample:4"], ["g/cyclecommute", "Someone knitted a cover for the bell · 2w", { initials: "CC" }, "sample:5"]];
  const fold = (screen, button) => {
    screen.state.folded = !screen.state.folded;
    screen.el.querySelector(".screen-reddit-folds").hidden = screen.state.folded;
    screen.swap(button, foldButton(screen.ctx, screen.state.folded));
  };
  const dropPrompt = (screen) => { screen.state.answered = true; screen.el.querySelector(".screen-reddit-prompt").remove(); screen.refocus(); };
  defineScreen({
    id: "refRedditActivity",
    on: { "Leave it": dropPrompt, "Put this away": dropPrompt, "Hide what is further away": fold, "Show what is further away": fold },
    title: "News",
    summary: "Made for Reddit, dark. A question on a band of its own, news with pictures and a section that folds.",
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "menu", leadingAction: { badge: { kind: "dot", tone: "accent", accessibilityLabel: "Something new" } }, title: "News", actions: [{ glyph: "moreVertical", label: "More" }, { glyph: "mailOpen", label: "Mark all as read" }], below: ctx.render("tabs", { look: "reddit.news", width: "scroll", selected: 0, accessibilityLabel: "News", items: [{ label: "Unread" }, { label: "Everything" }] }) }),
      bottomBar: forumTabs(ctx, 2),
      content: ctx.stack([
        ...(state.answered ? [] : [`<div class="screen-reddit-prompt">${band(ctx, "sunken", ctx.render("card", { look: "quiet", title: "", body: "", content: column(ctx, [
          group(ctx, [split(ctx, [text(ctx, "labelSmall", "Quiet after ten?")], [quick(ctx, "close", "Put this away")], { glyphEdge: "end" }), text(ctx, "caption", "What comes in at night can wait in a pile and be there with your morning coffee.", "muted")]),
          split(ctx, [], [ctx.render("button", { look: "reddit.count", size: "compact", emphasis: "tertiary", label: "Leave it" }), ctx.render("button", { look: "reddit.count", size: "compact", label: "Hold it" })]),
        ]), actions: [] }))}</div>`]),
        news(ctx, [
          ["g/smallharbours", "The harbour master has read your list of lamps and has questions · 40m", photo("sample:3"), "sample:6"],
          ["Your loaf in g/slowbread", "Somebody baked it again with rye and it came out better. They are sorry · 5h", { initials: "SB" }, "sample:1"],
          ["g/hillwalking", "Fog again. Bring a whistle · 4d", photo("sample:1"), "sample:2"],
          ["Lamp of the month", "Yours came second. The winner is a bicycle light in a jam jar · 3w", { content: "icon", glyph: "star" }],
        ]),
        split(ctx, [text(ctx, "bodyStrong", "From further away")], [foldButton(ctx, state.folded)], { glyphEdge: "end" }),
        `<div class="screen-reddit-folds"${state.folded ? " hidden" : ""}>${news(ctx, MORE_NEWS)}</div>`,
      ], { gap: "none" }),
    }),
  });

  const SAYING = "- **Taste and keeping:** most people say it stays good for longer. [“Day four and still soft.”](https://bread.example.com)\n- **Time:** many warn that the first month is slow and a little sticky.";
  defineScreen({
    id: "refRedditSearch",
    title: "Search a discussion app",
    summary: "Made for Reddit, light. A summary with its sources, posts and groups to join.",
    render(ctx) {
      const found = (name, when, look, title, counts) => group(ctx, [byline(ctx, name, when, look), text(ctx, "label", title), text(ctx, "caption", counts, "muted")]);
      const place = (title, subtitle, look, joined) => ({ title, subtitle, pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "medium", accessibilityLabel: "", ...look }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: joined ? "secondary" : "primary", label: joined ? "Added" : "Add" }) });
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", search: { tone: "quiet", state: "filled", icon: "none", value: "slow bread", trailing: ctx.render("button", { size: "compact", emphasis: "tertiary", leadingIcon: "sparkles", label: "Sum up" }) }, actions: [] }),
        bottomBar: forumTabs(ctx, 0),
        content: column(ctx, [
          scrolling(ctx, "tabs", { width: "scroll", selected: 0, accessibilityLabel: "Kinds of result", items: ["Everything", "This week", "With pictures", "Answered"].map((label) => ({ label })) }),
          group(ctx, [
            row(ctx, [ctx.render("icon", { glyph: "sparkles", size: "medium" }), text(ctx, "heading", "What people say")]),
            row(ctx, [ctx.render("avatarGroup", { size: "small", avatars: [{ initials: "SB", name: "g/slowbread" }, { ...photo("sample:5"), name: "g/homeovens" }, { ...photo("sample:2"), name: "g/thrift" }] }), text(ctx, "body", "From g/slowbread and 7 more", "muted")]),
            ctx.render("renderedMarkdown", { document: window.DSLibrary.markdown(SAYING), imageLabel: "Image" }),
            ctx.render("button", { emphasis: "secondary", look: "strong", width: "fill", label: "Read the rest" }),
          ]),
          wide(ctx, ctx.render("divider")),
          section(ctx, "Written about it", [feed(ctx, [
            found("g/slowbread", "1mo", { initials: "SB" }, "Is slow bread worth the switch, or is it all in the crust?", "38 votes · 15 replies"),
            found("g/homeovens", "24d", photo("sample:5"), "Which flour made the most difference for the money?", "144 votes · 146 replies"),
          ])], "See all"),
          wide(ctx, ctx.render("divider")),
          section(ctx, "Good places to ask", [rows(ctx, [
            place("g/slowbread", "210k bakers · Flour, water, patience", { initials: "SB" }, false),
            place("g/homeovens", "84k ovens · Heat and how to keep it", photo("sample:5"), true),
          ])]),
        ]),
      });
    },
  });
})();
