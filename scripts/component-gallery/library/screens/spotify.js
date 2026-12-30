(() => {
  const { defineScreen, defineGlyph, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, wide, scrolling, split, rows, inset, tile, carousel, drawing } = screenParts;
  // Glyphs of this app that the library has in another shape or not at all.
  defineGlyph("app.nodes", { paths: ["M15.5 5a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0", "M2.9 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0", "M15.5 19a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0", "m8.2 10.6 7.6-4.2", "m8.2 13.4 7.6 4.2"] });
  defineGlyph("app.mixer", { paths: ["M7 3v9", "M7 19v2", "M3.5 15.5h7", "M17 3v2", "M17 12v9", "M13.5 8.5h7"] });
  defineGlyph("app.order", { paths: ["M3 12h18", "m8 7 4-4 4 4", "m8 17 4 4 4-4"] });
  defineGlyph("app.down", { paths: ["m3 8 9 8 9-8"] });
  defineGlyph("app.shelf", { solid: true, filled: [2], paths: ["M4 3.5v17", "M10 3.5v17", "M15.5 3.8 21 7v13.5h-5.5z"] });
  defineGlyph("app.saved", { solid: true, shape: true, filled: [0, 1], paths: ["M12 1.5a10.5 10.5 0 1 0 0 21a10.5 10.5 0 1 0 0-21z", "M6.9 12.3 10.7 16.1 17.4 9.4 15.8 7.8 10.7 12.9 8.5 10.7z"] });
  defineGlyph("app.filter", { paths: ["M2.5 7H5", "M5 7a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M11 7h10.5", "M2.5 17H13", "M13 17a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M19 17h2.5"] });
  defineGlyph("app.previous", { solid: true, filled: [0, 1], paths: ["M21 3v18L7 12.6v-1.2z", "M3.6 3v18"] });
  defineGlyph("app.next", { solid: true, filled: [0, 1], paths: ["M3 3v18l14-8.4v-1.2z", "M20.4 3v18"] });
  defineGlyph("app.again", { paths: ["M8.5 18.5H6a3.5 3.5 0 0 1-3.5-3.5V7A3.5 3.5 0 0 1 6 3.5h12A3.5 3.5 0 0 1 21.5 7v8a3.5 3.5 0 0 1-3.5 3.5h-5.5", "m15.5 15.2-3.3 3.3 3.3 3.3"] });
  defineGlyph("app.upNext", { paths: ["M5.8 3.5h12.4a2.5 2.5 0 0 1 0 5H5.8a2.5 2.5 0 0 1 0-5z", "M3.3 14.5h17.4", "M3.3 20.5h17.4"] });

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
          scrolling(ctx, "chips", { selection: "none", layout: "scroll", accessibilityLabel: "Playlist tools", items: [["Put in", "plus"], ["Tune", "sliders"], ["Cue", "list"], ["Sift", "filter"], ["Label", "edit"]].map(([label, leadingIcon]) => ({ label, leadingIcon })) }),
          rows(ctx, [["Platform Nine", "THE LAST BUS", "sample:3"], ["Window", "Paper Harbour", "sample:4"], ["Night Ferry", "Low Tide Club", "sample:6"], ["Two Stops Early", "Fern and Fox", "sample:1"]].map(track)),
        ]),
      });
    },
  });

  /* Two screens of a music app, with a mini player over the Tab Bar. */
  const cover = (ctx, source, accessibilityLabel) => ctx.render("image", { source, ratio: "square", accessibilityLabel });
  const musicTabs = (ctx, selected, shelf = "library") => ctx.render("tabBar", { selected, items: [["home", "Home"], ["search", "Find"], [shelf, "Shelf"], ["plus", "Make"]].map(([glyph, label]) => ({ glyph, label })) });
  const playerAction = (state) => ({ glyphFill: "solid", ...(state.playing ? { glyph: "pause", label: "Pause" } : { glyph: "play", label: "Play" }) });
  const playPlayer = (screen, button) => { screen.state.playing = !screen.state.playing; const { label, ...action } = playerAction(screen.state); screen.swap(button, screen.ctx.render("iconButton", { emphasis: "tertiary", accessibilityLabel: label, ...action })); };
  const playing = ({ title, subtitle }) => `Now playing, ${title}, ${subtitle}`, NIGHT_FERRY = { source: "sample:6", title: "Night Ferry", subtitle: "Low Tide Club" };
  const opens = (track) => ({ [playing(track)]: (screen) => screen.say("Now playing · demo") }), openPlayer = opens(NIGHT_FERRY);
  const player = (ctx, state, progress = 0.3, { kept, ...track } = NIGHT_FERRY) => ctx.render("miniPlayer", { ...track, accessibilityLabel: playing(track), progress, actions: [{ glyph: "devices", label: "Devices" }, kept ? { glyph: "app.saved", glyphFill: "solid", label: "Saved", tone: "accent" } : { glyph: "plusCircle", label: "Add" }, playerAction(state)] });
  /** Parts `lg` apart, the later ones in blocks `xl` apart. */
  const blocks = (ctx, items) => ctx.stack(items, { gap: "xl" });

  const FOLLOWED = { "Low Tide Club": true };
  const followButton = (state, name) => ({ size: "compact", emphasis: "secondary", label: (state.follows?.[name] ?? FOLLOWED[name]) ? "Listening" : "Listen" });
  const follow = (screen, button) => {
    const name = button.closest(".ds-listItem").querySelector(".ds-listItem-title").textContent, { state } = screen;
    state.follows = { ...state.follows, [name]: button.textContent.trim() === "Listen" };
    screen.swap(button, screen.ctx.render("button", followButton(state, name)));
  };
  defineScreen({
    id: "refSpotifySearch",
    on: { Listen: follow, Listening: follow, Play: playPlayer, Pause: playPlayer, ...openPlayer },
    title: "Search results",
    summary: "Made for Spotify, dark. A quiet search field, people to listen to and rows that scroll sideways.",
    render(ctx, view, state = {}) {
      const artist = (title, subtitle, avatar) => ({ title, titleIcon: "verified", titleIconLabel: "Verified", subtitle, pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", accessibilityLabel: title, ...avatar }), trailing: "control", trailingContent: ctx.render("button", followButton(state, title)) });
      const picture = (source) => ({ content: "image", source });
      return screen(ctx, {
        topBar: ctx.render("topBar", { leading: "back", title: "", actions: [], search: { tone: "quiet", icon: "none", state: "filled", value: "l", placeholder: "Search" }, below: ctx.render("chips", { selection: "none", layout: "scroll", accessibilityLabel: "Narrow the results", items: ["Nearby", "Acoustic", "Heard this week", "Duets", "On film"].map((label) => ({ label })) }) }),
        bottomBar: musicTabs(ctx, 1),
        floating: player(ctx, state),
        // What starts with a Section Header stands closer to what is before it.
        content: group(ctx, [
          rows(ctx, [artist("Low Tide Club", "Quintet", picture("sample:6"))]),
          column(ctx, [section(ctx, "Around Low Tide Club", [carousel(ctx, 122, "Around Low Tide Club", [["sample:3", "Harbour Hours"], ["sample:5", "Low Tide Club Live"], ["sample:2", "Slow Trains"]].map(([source, title]) => tile(ctx, { source, title })))]),
          rows(ctx, [
            artist("Lanterns", "Duet", { initials: "L" }), artist("Lark", "Soloist", picture("sample:4")),
            { title: "Pocket Finds", subtitle: "Nine songs · By Robin", pressable: true, lines: "two", leadingSlot: cover(ctx, "sample:1", "Cover"), trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "plusCircle", accessibilityLabel: "Add" }) },
            { title: "Wool jumpers", subtitle: "A mood for winter", lines: "two", leadingSlot: cover(ctx, "sample:6", "Cover") },
          ])]),
          section(ctx, "Seen on film", [carousel(ctx, 280, "Seen on film", [["sample:2", "Slow Trains, on film"], ["sample:3", "Harbour Hours, on film"]].map(([source, accessibilityLabel]) => tile(ctx, { source, shape: "wide", accessibilityLabel })))]),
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
            scrolling(ctx, "chips", { selection: "single", layout: "scroll", leading: ctx.render("avatar", { size: "small", content: "image", source: "sample:5", initials: "RO", accessibilityLabel: "Robin" }), selected: [0], accessibilityLabel: "Show", items: ["Now", "Quiet", "Outdoors", "With Robin"].map((label) => ({ label })) }),
            ctx.render("grid", { columns: "two", items: [["Night Ferry Demo", "sample:6"], ["Pocket Finds", "sample:1"], ["Slow Trains", "sample:2"], ["Low Tide Club", "sample:3"], ["Good Things"], ["Fern and Fox II", "sample:4"], ["Paper Harbour", "sample:5"], ["Two Stops Early Again", "sample:1"]].map(shortcut) }),
          ]),
          ctx.render("surface", { level: "sunken", corner: "lg", content: `<div class="screen-breath" style="--tall:220px">${group(ctx, [text(ctx, "display", "One song, one lamp", "accent"), text(ctx, "body", "Put both in the window and see who waves.", "accent"), ctx.render("button", { size: "compact", label: "Light it" })])}</div>` }),
          section(ctx, "Slow Sunday", [carousel(ctx, 164, "Slow Sunday", [["sample:3", "Fern and Fox and Lark share a kettle"], ["sample:4", "For peeling and for tea"], ["sample:2", "Three quiet ones for naps"]].map(([source, caption]) => tile(ctx, { source, caption })))]),
        ]),
      });
    },
  });

  /* Four screens after the owner's pictures of the app, on the web only. */
  /** The page and the Mini Player play the same thing, so their buttons change together. */
  const playBoth = (screen) => {
    const { ctx, el, state } = screen, { label, ...action } = playerAction({ playing: !state.playing });
    state.playing = !state.playing;
    for (const button of el.querySelectorAll('[aria-label="Play"], [aria-label="Pause"]')) screen.swap(button, button.closest(".ds-miniPlayer") ? ctx.render("iconButton", { emphasis: "tertiary", accessibilityLabel: label, ...action }) : playButton(ctx, state));
  };
  /** A wash is one colour in both modes, and words stand on this one, so light mode gets a paler one. */
  const tint = (ctx, dark, light) => (ctx.mode === "dark" ? dark : light);
  /** What plays on two of them. The strip takes a colour out of its cover, a paler one in light mode. */
  const KETTLE = { title: "Kettle Weather", subtitle: "The Slow Lamps" }, PLATFORM = { source: "sample:3", title: "Platform Nine", subtitle: "THE LAST BUS" };
  const plain = (ctx, glyph, accessibilityLabel, size = "regular", look) => ctx.render("iconButton", { emphasis: "tertiary", size, look, glyph, accessibilityLabel });
  /** The same in the colour of the words, for a page with a colour of its own. */
  const clear = (ctx, glyph, accessibilityLabel, glyphFill = "outline") => ctx.render("iconButton", { emphasis: "tertiary", look: "strong", glyph, glyphFill, accessibilityLabel });
  /** The one main button of the player: larger, and in the colour of the words. */
  const bigPlay = (ctx, state) => ctx.render("iconButton", { emphasis: "primary", size: "large", look: "strong", glyphFill: "solid", ...(state.playing ? { glyph: "pause", accessibilityLabel: "Pause" } : { glyph: "play", accessibilityLabel: "Play" }) });
  const playBig = (screen, button) => { screen.state.playing = !screen.state.playing; screen.swap(button, bigPlay(screen.ctx, screen.state)); };
  const song = (ctx) => ([title, subtitle, source]) => ({ title, subtitle, pressable: true, lines: "two", leadingSlot: cover(ctx, source, "Cover"), trailing: "control", trailingContent: plain(ctx, "moreVertical", `More for ${title}`, "regular") });
  const tools = (ctx, accessibilityLabel, items, look = {}) => scrolling(ctx, "chips", { selection: "none", layout: "scroll", accessibilityLabel, items: items.map(([label, leadingIcon]) => ({ label, leadingIcon })), ...look });

  /** A picture of our own: paper lanterns on lines, with nothing bright where the buttons stand. */
  const LANTERNS_PICTURE = drawing(80, 80, `<path fill="#2B2D5B" d="M0 0h80v80H0z"/><path fill="none" stroke="#5B4B8A" stroke-width=".8" d="M-2 14q42 16 84-4M-2 40q36 14 84-2"/>${[[12, 27, 5, "#E4572E"], [30, 31, 6, "#F2A65A"], [49, 28, 5, "#C44E8A"], [66, 26, 6, "#F2A65A"], [8, 54, 6, "#F2A65A"], [25, 57, 5, "#C44E8A"], [44, 58, 7, "#E4572E"], [64, 55, 5, "#F2A65A"]].map(([x, y, r, paint]) => `<path stroke="#5B4B8A" stroke-width=".8" d="M${x} ${y - r - 6}v6"/><ellipse cx="${x}" cy="${y}" rx="${r}" ry="${r * 1.2}" fill="${paint}"/><path stroke="#1F1D3D" stroke-width=".5" opacity=".5" d="M${x} ${y - r * 1.2}v${r * 2.4}"/>`).join("")}`);
  defineScreen({
    id: "refSpotifyMix",
    on: { Back: (screen) => screen.leave(), Play: playBoth, Pause: playBoth, ...opens(KETTLE) },
    title: "Evening mix",
    summary: "Made for Spotify, dark. A large title on a picture that reaches the top of the screen, tools and tracks.",
    render(ctx, view, state = {}) {
      return screen(ctx, {
        bottomBar: musicTabs(ctx, 0, "app.shelf"),
        floating: player(ctx, state, 0, { ...KETTLE, kept: true, source: LIGHTHOUSE_COVER, tint: tint(ctx, "#476B67", "#C4DAD3") }),
        content: column(ctx, [
          group(ctx, [ctx.render("mediaHeader", { tint: tint(ctx, "#501F19", "#F3D3CC"), leading: "back", title: "Lamplight Mix", subtitle: "", picture: ctx.render("image", { source: LANTERNS_PICTURE, ratio: "free", accessibilityLabel: "Paper lanterns at night" }), actions: [{ glyph: "moreVertical", label: "More" }] }),
          group(ctx, [
            text(ctx, "caption", "Quiet songs for the walk home, one lamp after another. Bring a coat, the last mile has none.", "muted"),
            group(ctx, [
              row(ctx, [ctx.render("avatar", { size: "tiny", content: "icon", glyph: "music", accessibilityLabel: "" }), text(ctx, "label", "Picked for Robin", "muted")]),
              text(ctx, "caption", "1h 47m", "muted"),
              split(ctx, [row(ctx, [inset("32px", ctx.render("image", { source: "sample:3", ratio: "tall", accessibilityLabel: "Preview" })), row(ctx, [plain(ctx, "plusCircle", "Add"), plain(ctx, "downloadCircle", "Download"), plain(ctx, "app.nodes", "Share")], "none")], "md")], [plain(ctx, "app.mixer", "Sound"), plain(ctx, "shuffle", "Shuffle"), playButton(ctx, state)], { endGap: "none" }),
            ], "md"),
          ])], "xs"),
          group(ctx, [
            tools(ctx, "Tools", [["Longer", "plus"], ["Softer", "sliders"], ["Song words", "note"], ["Stop at ten", "clock"], ["Surprise me", "sparkles"]], { look: "action" }),
            rows(ctx, [["Kettle Weather", "The Slow Lamps", LIGHTHOUSE_COVER], ["Harbour Hours", "Low Tide Club", "sample:3"], ["Fog Signal", "Paper Harbour", "sample:4"], ["Window", "Paper Harbour", "sample:1"], ["Last Ferry But One", "Fern and Fox", "sample:6"], ["Wet Boots", "Lanterns", "sample:2"]].map(song(ctx))),
          ], "md"),
        ]),
      });
    },
  });

  /** A cover of our own: a lighthouse on a hill, in the colours the page takes over. */
  const LIGHTHOUSE_COVER = drawing(64, 64, `<path fill="#547F75" d="M0 0h64v64H0z"/><circle cx="32" cy="21" r="16" fill="#F3E3B5"/><path fill="#E4572E" d="M28 21h8l3 28H25z"/><path fill="#fff" d="M27.2 29h9.6l.8 7H26.4z"/><path fill="#22312D" d="M27 16h10v5H27zM32 11l6 5H26z"/><path fill="#2F4A43" d="M0 50q18-10 34-3t30-4v21H0z"/>`);
  const saveButton = (ctx, saved) => ctx.render("iconButton", saved ? { emphasis: "primary", size: "compact", glyph: "check", accessibilityLabel: "Saved" } : { emphasis: "tertiary", look: "strong", size: "compact", glyph: "plusCircle", accessibilityLabel: "Save" });
  const save = (screen, button) => { screen.state.unsaved = !screen.state.unsaved; screen.swap(button, saveButton(screen.ctx, !screen.state.unsaved)); };
  defineScreen({
    id: "refSpotifyPlaying",
    on: { Play: playBig, Pause: playBig, Save: save, Saved: save },
    title: "Now playing",
    summary: "Made for Spotify, dark. One large cover, how far the song is and the buttons to play it.",
    render: (ctx, view, state = {}) => screen(ctx, {
      look: "roomy",
      wash: tint(ctx, "#4F7D76", "#C4DAD3"),
      washReach: "page",
      topBar: ctx.render("topBar", { look: "small", leadingContent: plain(ctx, "app.down", "Close the player", "compact"), title: "Rainy Kitchen", subtitle: "Side two, third song", actions: [{ glyph: "moreVertical", label: "More" }] }),
      content: blocks(ctx, [
        `<div class="screen-spotify-cover">${ctx.render("image", { look: "large", source: LIGHTHOUSE_COVER, ratio: "square", accessibilityLabel: "Cover" })}</div>`,
        ctx.stack([
          group(ctx, [
            split(ctx, [ctx.stack([text(ctx, "heading", "Kettle Weather"), text(ctx, "body", "The Slow Lamps", "muted")], { gap: "none" })], [saveButton(ctx, !state.unsaved)]),
            ctx.stack([
              ctx.render("slider", { value: 0, range: [0, 251], accessibilityLabel: "Place in the song" }),
              split(ctx, [text(ctx, "caption", "0:00", "muted")], [text(ctx, "caption", "4:11", "muted")]),
              `<div class="screen-spotify-transport">${clear(ctx, "shuffle", "Shuffle")}${clear(ctx, "app.previous", "Previous", "solid")}${bigPlay(ctx, state)}${clear(ctx, "app.next", "Next", "solid")}${clear(ctx, "app.again", "Repeat")}</div>`,
            ], { gap: "none" }),
          ]),
          split(ctx, [clear(ctx, "devices", "Devices")], [clear(ctx, "app.nodes", "Share"), clear(ctx, "app.upNext", "Queue")], { glyphEdge: "both", endGap: "none" }),
        ], { gap: "lg" }),
        ctx.render("card", { emphasis: "plain", title: "", body: "", content: group(ctx, [text(ctx, "bodyStrong", "Recorded in a shed"), text(ctx, "body", "Four neighbours, one harmonium and a roof that joins in when it rains.", "muted")]), actions: [] }),
      ]),
    }),
  });

  const MOODS = ["Drizzle", "Slow", "Brass", "Trains", "Kitchen"];
  const closeMoods = (screen) => { screen.state.moods = false; screen.el.querySelector(".ds-screenScaffold-floatingBar").remove(); screen.refocus(); };
  defineScreen({
    id: "refSpotifyLiked",
    on: { Play: playBoth, Pause: playBoth, "Close the moods": closeMoods, ...opens(PLATFORM) },
    title: "Saved songs",
    summary: "Made for Spotify, dark. A tinted top, tracks, and a row of moods that floats over the list.",
    render(ctx, view, state = {}) {
      const mood = { emphasis: "primary", look: "spotify.mood", size: "compact" }; // Buttons and not Chips: the list would show through Chips.
      const moods = ctx.render("button", { ...mood, look: "spotify.disc", words: "hidden", leadingIcon: "close", label: "Close the moods" }) + ctx.render("buttonGroup", { layout: "scroll", accessibilityLabel: "Moods", buttons: MOODS.map((label) => ({ ...mood, label })) });
      return screen(ctx, {
        wash: tint(ctx, "#243683", "#C9D1F7"),
        washReach: "short",
        topBar: ctx.render("topBar", { size: "large", leading: "back", leadingAction: { emphasis: "secondary", look: "onPicture" }, title: "Kept for Winter", subtitle: "Six hours of music", actions: [] }),
        bottomBar: musicTabs(ctx, 2, "app.shelf"),
        floating: player(ctx, state, 0.94, { ...PLATFORM, tint: tint(ctx, "#57100E", "#F3D3CC") }),
        floatingBar: state.moods === false ? "" : moods,
        content: column(ctx, [
          split(ctx, [plain(ctx, "downloadCircle", "Download")], [plain(ctx, "shuffle", "Shuffle"), playButton(ctx, state)], { glyphEdge: "start", endGap: "none" }),
          group(ctx, [
            tools(ctx, "Show", [["Favourites", "star"], ["By mood", "app.filter"], ["Long ones", "clock"], ["Played at home", "home"], ["With words", "note"]], { selection: "multiple", selected: [1], look: "action" }),
            rows(ctx, [["Night Ferry", "Low Tide Club", "sample:6"], ["Kettle Weather", "The Slow Lamps", LIGHTHOUSE_COVER], ["Platform Nine", "THE LAST BUS", "sample:3"], ["Two Stops Early", "Fern and Fox", "sample:1"], ["Fog Signal", "Paper Harbour", "sample:4"], ["Small Brass", "Lanterns", "sample:5"], ["Harbour Hours", "Low Tide Club", "sample:2"], ["Wet Boots", "Lanterns", "sample:3"]].map(song(ctx))),
          ], "md"),
        ]),
      });
    },
  });

  /** A jar of buttons, for what is kept. */
  const JAR_COVER = drawing(64, 64, '<path fill="#E9C46A" d="M0 0h64v64H0z"/><path fill="#FFF6DD" d="M20 22h24q4 4 4 10v16q0 6-6 6H22q-6 0-6-6V32q0-6 4-10z"/><path fill="#7A4B2A" d="M19 14h26v7H19z"/><circle cx="25" cy="46" r="5" fill="#E4572E"/><circle cx="37" cy="47" r="5" fill="#2F6F62"/><circle cx="31" cy="38" r="5" fill="#5B4B8A"/>');
  const createSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, edge: "aboveBar", look: "spotify.menu", title: "", accessibilityLabel: "Make something", actions: [], content: rows(ctx, [["Song diary", "One song a day and a line about why", "note"], ["Swap box", "Leave a song, take a song", "gift"], ["Road music", "As long as the drive, to the minute", "clock"], ["Letter in songs", "Six songs that say it for you", "mail"], ["Lullaby", "Gets quieter until it stops", "music"]].map(([title, subtitle, glyph]) => ({ look: "strong", title, subtitle, pressable: true, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", content: "icon", glyph, accessibilityLabel: "" }) }))) });
  defineScreen({
    id: "refSpotifyCreate",
    on: { Make: (screen) => screen.open("create") },
    overlays: { create: { draw: createSheet, light: true } },
    // The sheet is open from the start. live.js leaves such a one open whatever is tapped, so a tap beside it or on a row closes it here.
    resume: (screen) => { const sheet = screen.state.closed ? null : screen.el.querySelector(":scope > .ds-bottomSheet"); sheet?.addEventListener("click", (e) => { if (!e.target.closest(".ds-bottomSheet-head")) screen.close(); }); },
    title: "Things to make",
    summary: "Made for Spotify, dark. Five things to make, in a panel over the shelf that leaves the bar in use.",
    render(ctx, view, state = {}) {
      const kept = ([title, subtitle, look]) => ({ title, subtitle, pressable: true, lines: "two", leadingSize: "large", leadingSlot: look.initials ? ctx.render("avatar", { size: "xl", accessibilityLabel: "", ...look }) : cover(ctx, look.source, "Cover") });
      return screen(ctx, {
        look: "tight",
        topBar: ctx.render("topBar", { look: "spotify.shelf", title: "On the Shelf", leadingContent: ctx.render("avatar", { size: "small", content: "image", source: "sample:5", initials: "RO", accessibilityLabel: "Robin" }), actions: [{ glyph: "downloadCircle", label: "Downloads" }, { glyph: "search", label: "Search the shelf" }, { glyph: "plus", label: "Add" }], below: ctx.render("chips", { selection: "none", layout: "scroll", accessibilityLabel: "Show", items: ["Evening", "With friends", "Long drives", "Unplayed"].map((label) => ({ label })) }) }),
        bottomBar: musicTabs(ctx, 2, "app.shelf"),
        content: group(ctx, [
          split(ctx, [ctx.render("button", { look: "spotify.order", size: "compact", emphasis: "tertiary", leadingIcon: "app.order", label: "My own order" })], [plain(ctx, "grid", "Show as a grid", "compact")], { glyphEdge: "end" }),
          rows(ctx, [["Kept for Winter", "Six hours · Robin", { source: JAR_COVER }], ["Lanterns", "Four records", { initials: "L" }], ["Lamplight Mix", "Two hours · Quiet", { source: LANTERNS_PICTURE }], ["Rainy Kitchen", "One hour · Robin", { source: "sample:4" }], ["Harbour Hours", "Nine songs · Low Tide Club", { source: "sample:3" }], ["Lark", "Two records", { content: "image", source: "sample:1", initials: "L" }], ["Slow Trains", "Two hours · Robin", { source: "sample:6" }], ["Paper Harbour", "One record", { content: "image", source: "sample:5", initials: "PH" }], ["Fog Signal", "One song · Paper Harbour", { source: "sample:4" }]].map(kept)),
        ]),
      }, state.closed ? "" : createSheet(ctx));
    },
  });
})();
