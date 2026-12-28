(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, scrolling, split, rows, inset, tile, carousel } = screenParts;

  const playButton = (ctx, state) => ctx.render("iconButton", { emphasis: "primary", glyphFill: "solid", ...(state.playing ? { glyph: "pause", accessibilityLabel: "Pause" } : { glyph: "play", accessibilityLabel: "Play" }) });
  const play = (screen, button) => { screen.state.playing = !screen.state.playing; screen.swap(button, playButton(screen.ctx, screen.state)); };
  const chooseTrack = ({ el, state }, hit) => {
    el.querySelectorAll(".ds-listItem-hit").forEach((x, i) => {
      x.closest(".ds-listItem").dataset.state = x === hit ? "selected" : "enabled";
      if (x === hit) { x.setAttribute("aria-current", "true"); state.track = i; } else x.removeAttribute("aria-current");
    });
  };

  defineScreen({
    id: "refSpotify",
    on: { row: chooseTrack, Play: play, Pause: play },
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

  /* Two screens of a music app, with a mini player over the Tab Bar. */
  const cover = (ctx, source, accessibilityLabel) => ctx.render("image", { source, ratio: "square", accessibilityLabel });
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
})();
