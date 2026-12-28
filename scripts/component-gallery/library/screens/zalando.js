(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, scrolling, wide, split, rows, shutOnly, drawing } = screenParts;

  /* ---------- Zalando ---------- */
  // Seven screens of a fashion shop: a feed, where to look, what was kept as bundles and as a list, the account, one thing and a grid of things. The garments are drawn, on nothing.
  const garment = (body) => drawing(60, 80, body);
  const coat = (a, b) => garment(`<path d="M22 14l8 5 8-5 11 7 5 30-7 2-4-17 1 34H16l1-34-4 17-7-2 5-30z" fill="${a}"/><path d="M22 14l8 5 8-5-3 14-5 6-5-6z" fill="${b}"/><path d="M30 34v36" stroke="${b}" stroke-width="1.2"/><circle cx="33" cy="42" r="1.2" fill="${b}"/><circle cx="33" cy="51" r="1.2" fill="${b}"/>`);
  const jumper = (a, b) => garment(`<path d="M22 20q8 5 16 0l11 6 6 28-7 2-5-15v23H17V41l-5 15-7-2 6-28z" fill="${a}"/><path d="M17 44h26v5H17zM17 54h26v3H17z" fill="${b}"/><path d="M22 20q8 5 16 0" fill="none" stroke="${b}" stroke-width="2"/>`);
  const trousers = (a, b) => garment(`<path d="M19 10h22l5 60H33l-3-40-3 40H14z" fill="${a}"/><path d="M19 10h22l.4 5H18.6z" fill="${b}"/>`);
  const boot = (a, b) => garment(`<path d="M20 18h17v27q0 5 9 8 6 2 6 9H18z" fill="${a}"/><path d="M17 62h36v5H29l-1 3H17z" fill="${b}"/><path d="M37 24v16" stroke="${b}" stroke-width="2"/>`);
  const satchel = (a, b) => garment(`<path d="M18 38q0-22 12-22t12 22" fill="none" stroke="${b}" stroke-width="2.5"/><rect x="10" y="36" width="40" height="28" rx="4" fill="${a}"/><path d="M10 40q20 16 40 0" fill="none" stroke="${b}" stroke-width="1.6"/><circle cx="30" cy="48" r="2" fill="${b}"/>`);
  /** A clothes rail in a room, for the large pictures. */
  const rail = (wall, floor, a, b, c, w = 160, h = 90) => drawing(w, h, `<rect width="${w}" height="${h}" fill="${wall}"/><rect y="${h * 0.8}" width="${w}" height="${h * 0.2}" fill="${floor}"/><g transform="translate(${w / 2 - 60} ${h * 0.86 - 72})"><path d="M12 72V6h96v66" fill="none" stroke="#2b2b2b" stroke-width="2"/><path d="M26 8l-9 8v34h20V16l-9-8z" fill="${a}"/><path d="M56 8l-11 9 2 44h20l2-44-11-9z" fill="${b}"/><path d="M90 8l-9 8v28h20V16l-9-8z" fill="${c}"/></g>`);
  const heart = (ctx, name, kept) => ctx.render("iconButton", { emphasis: "secondary", look: "onPicture", size: "compact", glyph: "heart", glyphFill: kept ? "solid" : "outline", accessibilityLabel: `${kept ? "Forget" : "Keep"} ${name}` });
  const drawn = (ctx, source, accessibilityLabel = "", ratio = "tall") => ctx.render("image", { source, ratio, fit: "contain", accessibilityLabel });
  /** A picture with a round button in its corner and a flag at its foot. */
  const pictured = (ctx, picture, topEnd = "", bottomStart = "") => ctx.render("pictureOverlay", { mode: "theme", picture, topEnd, bottomStart });
  const price = (ctx, now, was, role = "label") => (was ? row(ctx, [text(ctx, role, now, "danger"), `<s class="screen-was">${text(ctx, "overline", was, "muted")}</s>`], "xs") : text(ctx, role, now));
  /** One thing for sale. The library has no such card: this is Image, Icon Button, Tag and four Texts. */
  const wares = (ctx, { maker, name, now, was, off, art, kept }) => group(ctx, [pictured(ctx, drawn(ctx, art, name), heart(ctx, name, kept), off ? ctx.render("tag", { tone: "danger", label: off }) : ""), group(ctx, [text(ctx, "label", maker), text(ctx, "caption", name), price(ctx, now, was)], "none")], "xs");
  const WARES = [
    { maker: "Otter & Oak", name: "Long coat with horn buttons", now: "€ 129.00", was: "€ 184.00", off: "-30%", art: coat("#7a4b2c", "#4c2c18"), kept: true },
    { maker: "Tuesday Mill", name: "Striped boat jumper", now: "€ 58.50", art: jumper("#2f4a6d", "#e9e2d2") },
    { maker: "Pell", name: "Rain boots, low heel", now: "€ 74.00", art: boot("#3f5d45", "#22301f") },
    { maker: "Otter & Oak", name: "Wide canvas trousers", now: "€ 41.00", was: "€ 82.00", off: "-50%", art: trousers("#b98a3c", "#7d5a20") },
    { maker: "Lindqvist Bags", name: "Half moon satchel", now: "€ 96.00", art: satchel("#8c2f39", "#4f161d"), kept: true },
    { maker: "Tuesday Mill", name: "Garden jacket in wax cotton", now: "€ 110.00", art: coat("#56663f", "#333f24") },
  ];
  /** Without a Top Bar the app starts its page nearer to the status bar. */
  const higher = (html, by = "md") => `<div class="screen-zalando-higher" data-by="${by}">${html}</div>`;
  const shopTabs = (ctx, selected) => ctx.render("tabBar", { labels: "none", selected, items: [["home", "Today"], ["search", "Look"], ["heart", "Kept"], ["bag", "Bag"], ["user", "You"]].map(([glyph, label]) => ({ glyph, label, ...(glyph === "heart" ? { badge: 14 } : {}) })) });
  const quiet = (ctx, glyph, accessibilityLabel, size = "regular") => ctx.render("iconButton", { emphasis: "tertiary", size, glyph, accessibilityLabel });
  /** Small words with an info glyph, before them or after. */
  const noted = (ctx, words, after = false) => { const parts = [ctx.render("icon", { glyph: "info", size: "small", tone: "muted" }), text(ctx, "overline", words, "muted")]; return row(ctx, after ? parts.reverse() : parts); };

  /** A Carousel with its own room between the pages. The new scope has to be told the page's padding again. */
  const spaced = (ctx, gap, padX, draw) => { const own = ctx.withSettings("carousel", { gap }).withSettings("screenScaffold", { padX }); return own.scope(draw(own)); };

  /** An offer in the inverse colours, with links along its foot. */
  const offer = (ctx) => {
    const other = ctx.inMode(ctx.mode === "dark" ? "light" : "dark"), links = ["Jumpers", "Coats", "Scarves", "Socks", "Blankets", "Gloves"].map((label) => other.withSettings("link", { underline: "none" }).render("link", { placement: "standalone", label })).join("");
    return ctx.render("surface", { level: "inverse", content: group(ctx, [group(ctx, [text(ctx, "heading", "Wool week, a third less", "inverse"), text(ctx, "heading", "Until the first snow", "inverse")], "none"), other.scope(links, "screen-zalando-links")], "xs") });
  };

  defineScreen({
    id: "refZalandoHome",
    title: "Shop feed",
    summary: "Made for Zalando, light. An offer with links in it, a maker with a wide picture and a row of things, a fan of three things, and pictures of uneven height in two columns.",
    render(ctx) {
      const story = (ratio, source, label) => ctx.render("image", { source, ratio, accessibilityLabel: label });
      const boxed = (title, ratio, source, label) => ctx.render("card", { emphasis: "tonal", title, body: "", content: story(ratio, source, label) });
      const small = ({ name, art, kept }) => pictured(ctx, `<div class="screen-zalando-tall">${drawn(ctx, art, name, "free")}</div>`, heart(ctx, name, kept));
      return screen(ctx, {
        look: "tight",
        bottomBar: shopTabs(ctx, 0),
        floatingEdge: "attached",
        startPlace: "side",
        floatingStart: ctx.render("fab", { size: "small", glyph: "sparkles", labelContent: "Ask for advice" }),
        content: higher(ctx.stack([
          group(ctx, [
            split(ctx, [text(ctx, "title", "Fresh off the rail")], [ctx.render("button", { size: "mini", emphasis: "secondary", leadingIcon: "star", label: "Regular" }), quiet(ctx, "bell", "News")], { glyphEdge: "end" }),
            noted(ctx, "Why you see these"),
            offer(ctx),
          ]),
          group(ctx, [
            group(ctx, [row(ctx, [text(ctx, "caption", "Lindqvist Bags"), ctx.render("button", { size: "compact", emphasis: "tertiary", look: "zalando.link", leadingIcon: "plus", label: "Get news" })], "none"), noted(ctx, "Paid for by the maker", true)], "none"),
            group(ctx, [`<div class="screen-zalando-wide">${story("free", rail("#e4dcd0", "#b9a88f", "#7a4b2c", "#e9e2d2", "#a8641c"), "Three brown coats on a rail")}</div>`,
            ctx.render("carousel", { look: "tight", kind: "peek", itemWidth: 105, accessibilityLabel: "From Lindqvist Bags", pages: [WARES[4], WARES[2], WARES[1], WARES[5], WARES[3]].map(small) })], "xs"),
            split(ctx, [group(ctx, [text(ctx, "body", "Lindqvist Bags"), text(ctx, "bodyStrong", "Carry less, further")], "none")], [quiet(ctx, "more", "More about this")], { glyphEdge: "end" }),
          ]),
          ctx.render("surface", { level: "sunken", content: `<div class="screen-zalando-fan">${[WARES[2], WARES[1], WARES[4]].map(({ art, name }, i) => (i === 1 ? pictured(ctx, drawn(ctx, art, name), heart(ctx, name, true)) : drawn(ctx, art, name))).join("")}</div>` }),
          `<div class="screen-feed"><div>${group(ctx, [story("tall", rail("#c9c4b8", "#8f8a7e", "#23262d", "#3c4a3a", "#6b2f2f", 90, 120), "Dark coats on a rail"), row(ctx, [ctx.render("avatar", { size: "tiny", initials: "V", accessibilityLabel: "" }), text(ctx, "caption", "verabastes")])], "sm")}</div><div>${group(ctx, [story("square", rail("#cdd8c6", "#8ea183", "#56663f", "#b98a3c", "#7a4b2c", 120, 120), "Green and ochre on a rail"), text(ctx, "label", "Seven ways with moss")], "xs")}${boxed("Slow reads", "square", rail("#b8c4cf", "#6d7c89", "#2f4a6d", "#8c2f39", "#e9e2d2", 120, 120), "Blue and red on a rail")}</div></div>`,
        ], { gap: "lg" })),
      });
    },
  });

  defineScreen({
    id: "refZalandoFind",
    title: "Where to look",
    summary: "Made for Zalando, light. A search field, three places to dress for and a long list of kinds of clothes.",
    render: (ctx) => screen(ctx, {
      look: "tight",
      topBar: ctx.render("topBar", { title: "", search: { state: "empty", placeholder: "Find a coat", trailing: ctx.render("iconButton", { look: "quiet", emphasis: "secondary", size: "match", glyph: "sparkles", accessibilityLabel: "Ask for advice" }) }, actions: [], below: ctx.render("tabs", { width: "fill", selected: 1, accessibilityLabel: "Where you will wear it", items: ["Town", "Hills", "Sea"].map((label) => ({ label })) }) }),
      bottomBar: shopTabs(ctx, 1),
      content: wide(ctx, `<div class="screen-zalando-index">${rows(ctx, ["Coats", "Jumpers", "Rainwear", "Walking trousers", "Boots", "Thick socks", "Hats and scarves", "Gloves", "Rucksacks", "Last pairs, half price", "Second layers", "Nightwear", "Mending kits"].map((title) => ({ look: "zalando.way", title, pressable: true, trailing: "chevron", ...(title.startsWith("Last") ? { tone: "danger", toneOf: "row" } : {}) })))}</div>`, { flush: "top" }),
    }),
  });

  /** One large picture beside a few small ones. The library has no such part. */
  const mosaic = (ctx, [first, ...others], kind) => `<div class="screen-zalando-mosaic" data-kind="${kind}">${[first, ...others].map(({ art, name }) => ctx.withSettings("image", { radius: "xs" }).render("image", { source: art, ratio: "free", fit: "contain", accessibilityLabel: name })).join("")}</div>`;
  const board = (ctx, list, title, caption) => group(ctx, [ctx.render("surface", { level: "sunken", look: "tight", content: mosaic(ctx, list, "board") }), group(ctx, [text(ctx, "labelSmall", title), text(ctx, "overline", caption)], "none")], "xs");
  defineScreen({
    id: "refZalandoBoards",
    title: "Kept and sorted",
    summary: "Made for Zalando, light. What was kept as one large picture and four small ones, a bundle, and bundles by neighbours on a grey ground.",
    render: (ctx) => screen(ctx, {
      look: "roomy",
      bottomBar: shopTabs(ctx, 2),
      floatingCenter: ctx.render("button", { size: "medium", look: "zalando.block", leadingIcon: "grid", label: "Tie a bundle" }),
      content: higher(ctx.stack([
        column(ctx, [group(ctx, [split(ctx, [group(ctx, [text(ctx, "title", "Kept"), text(ctx, "caption", "14 things", "muted")], "none")], [quiet(ctx, "chevronRight", "All that you kept")], { glyphEdge: "end" }), mosaic(ctx, [WARES[0], WARES[1], WARES[2], WARES[4], WARES[3]], "kept")]),
        section(ctx, "Your bundles", [ctx.render("grid", { columns: "two", items: [board(ctx, [WARES[3], WARES[2], WARES[4], WARES[1]], "For the ferry", "9 things")] })])]),
        ctx.render("pageSection", { ground: "subtle", content: column(ctx, [group(ctx, [text(ctx, "title", "Bundles by neighbours"), text(ctx, "caption", "Borrow an idea for the weekend")]), spaced(ctx, "lg", "xl", (own) => scrolling(own, "carousel", { kind: "peek", itemWidth: 160, accessibilityLabel: "Bundles by neighbours", pages: [[[WARES[5], WARES[2], WARES[1], WARES[4]], "Mushroom season", "21 things"], [[WARES[4], WARES[0], WARES[3], WARES[2]], "Opera, back row", "6 things"], [[WARES[1], WARES[3], WARES[2], WARES[0]], "First boat out", "12 things"]].map((x) => board(ctx, ...x)) }))]) }),
      ], { gap: "xxl" })),
    }),
  });

  /** One kept thing. List Item takes neither a large picture nor several lines and buttons, so the screen lays it out. */
  const was = (ctx, words, value, off) => row(ctx, [text(ctx, "overline", words, "muted"), `<s class="screen-was">${text(ctx, "overline", value, "muted")}</s>`, text(ctx, "overline", off, "danger")], "xs");
  const keptRow = (ctx, { maker, name, now, was: before, off, lowest, art, size, gone }) => `<div class="screen-zalando-kept">${ctx.withSettings("image", { radius: "xs" }).render("image", { source: art, ratio: "free", fit: "contain", accessibilityLabel: name })}<div>${group(ctx, [
    group(ctx, [text(ctx, "label", maker), text(ctx, "caption", name)], "none"),
    lowest ? group(ctx, [text(ctx, "body", now, "danger"), was(ctx, "Before:", before, off), was(ctx, "Lowest this month:", ...lowest)], "none")
      : before ? row(ctx, [text(ctx, "bodyStrong", now, "danger"), `<s class="screen-was">${text(ctx, "body", before, "muted")}</s>`]) : text(ctx, "bodyStrong", now),
    ...(lowest ? [] : [text(ctx, "caption", size, "muted")]),
    gone ? `<div>${ctx.render("tag", { look: "quiet", tone: "danger", label: "All gone" })}</div>` : row(ctx, [ctx.render("tag", { look: "plain", label: "Regular" }), text(ctx, "caption", "With you by Friday")], "xs"),
  ], "xs")}</div><div class="end">${quiet(ctx, "more", `More about ${name}`)}<div>${ctx.render("iconButton", { emphasis: "secondary", look: "quiet", size: "match", glyph: "bell", accessibilityLabel: `Tell me when ${name} gets cheaper` })}${gone ? "" : ctx.render("iconButton", { emphasis: "primary", size: "match", glyph: "bag", accessibilityLabel: `Put ${name} in the bag` })}</div></div></div>`;
  defineScreen({
    id: "refZalandoList",
    title: "Kept things",
    summary: "Made for Zalando, light. Rows with a tall picture, a price with what it was and buttons at the end, and a tip between them.",
    on: { Dismiss: () => {} },
    render(ctx) {
      const list = (items) => wide(ctx, ctx.stack([rows(ctx, items.map((x) => keptRow(ctx, x))), ctx.render("divider")], { gap: "none" }));
      return screen(ctx, {
        look: "roomy",
        topBar: ctx.render("topBar", { look: "ruled", leading: "back", title: "Kept", actions: [] }),
        content: column(ctx, [
          ctx.render("chips", { selection: "single", layout: "wrap", selected: [0], accessibilityLabel: "When", items: ["This winter", "For spring", "Someday"].map((label) => ({ label })) }),
          list([{ ...WARES[0], size: "Kept in size 38", lowest: ["€ 141.00", "-9%"] }, { ...WARES[3], size: "Kept in size 40" }]),
          ctx.render("inlineNotice", { tone: "neutral", dismissible: true, media: "sample:5", title: "", body: "A coat, its boots and a bag make a good bundle.", action: "link", actionLabel: "Tie a bundle" }),
          list([{ ...WARES[4], size: "Fits every shoulder", gone: true }, { ...WARES[1], size: "Kept in size M" }]),
        ]),
      });
    },
  });

  defineScreen({
    id: "refZalandoAccount",
    title: "What hangs here",
    summary: "Made for Zalando, light. A card with a level, a loud title, three chips beside a button, and rows under a grey band.",
    render(ctx) {
      const tagged = (label) => ctx.render("tag", { look: "quiet", label }) + ctx.render("icon", { glyph: "chevronRight", size: "large" });
      return screen(ctx, {
        look: "roomy",
        bottomBar: shopTabs(ctx, 4),
        content: higher(ctx.stack([
          ctx.render("card", { look: "zalando.level", emphasis: "tonal", title: "", body: "", content: split(ctx, [group(ctx, [row(ctx, [text(ctx, "bodyStrong", "You are a"), ctx.render("tag", { look: "plain", leadingIcon: "star", label: "Regular" })]), text(ctx, "heading", "Three coats mended"), group(ctx, [text(ctx, "caption", "Two more and the next one is on us."), text(ctx, "caption", "Bring them before the first frost.")], "none")], "lg")], [quiet(ctx, "chevronRight", "What a regular gets")], { glyphEdge: "end" }) }),
          column(ctx, [text(ctx, "display", "What hangs here"),
          `<div class="screen-zalando-choice">${ctx.render("chips", { selection: "single", layout: "wrap", selected: [1], accessibilityLabel: "Which one", items: ["Town", "Cabin", "Boat"].map((label) => ({ label })) })}${ctx.render("divider", { axis: "vertical", look: "zalando.between" })}${ctx.render("button", { emphasis: "secondary", look: "zalando.plain", label: "Pack" })}</div>`]),
          group(ctx, [ctx.withSettings("sectionHeader", { band: "sunken" }).render("sectionHeader", { title: "Your clothes" }), rows(ctx, [["palette", "Colours that suit you"], ["ruler", "Measurements"], ["refresh", "At the tailor", "Two there"], ["calendar", "Airing days"], ["users", "Who may borrow"], ["map", "Shops near by"], ["edit", "Washing notes"]].map(([leadingContent, title, label]) => ({ look: "zalando.way", leading: "icon", leadingContent, title, ...(label ? { trailingSlot: tagged(label) } : { trailing: "chevron" }) })))], "none"),
        ], { gap: "xl" }), "sm"),
      });
    },
  });

  const SIZES = [["34", "None left"], ["36", ""], ["38", "Your usual size"], ["40", "Two left"], ["42", "None left"], ["44", ""]];
  const LOOKS = [["Chestnut", "#7a4b2c", "#4c2c18"], ["Moss", "#56663f", "#333f24"], ["Night", "#2f3440", "#171a21"], ["Brick", "#a23b2a", "#6d2419"]];
  const sizeSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Pick a size", headEnd: [{ glyph: "close", label: "Close" }], content: ctx.render("picker", { accessibilityLabel: "Size", value: 2, options: SIZES.map(([label, detail]) => ({ label, detail, disabled: detail === "None left" })) }), actions: [{ label: "Take 38" }] });
  const pictureViewer = (ctx) => ctx.render("imageViewer", { state: "open", framed: false, title: "Long coat", current: 1, pictures: LOOKS.slice(0, 3).map(([name, a, b]) => ({ source: coat(a, b), label: `Long coat, ${name}` })) });
  defineScreen({
    id: "refZalandoItem",
    title: "One coat",
    summary: "Made for Zalando, light. Pictures to turn, the price with what it was, colours, sizes, details to open, and one button that stays in place.",
    on: { "Add to bag": (screen) => screen.open("sizes"), "See it larger": (screen) => screen.open("viewer") },
    overlays: { sizes: { draw: sizeSheet, on: { "Take 38": (screen) => { screen.close(); screen.say("In your bag"); } } }, viewer: { draw: pictureViewer } },
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "share", label: "Share" }, { glyph: "bag", label: "Bag" }] }),
      bottomBar: ctx.render("toolbar", { accessibilityLabel: "Buy", content: `<div class="screen-buy">${ctx.render("button", { width: "fill", label: "Add to bag" })}${ctx.render("iconButton", { emphasis: "tertiary", glyph: "heart", accessibilityLabel: "Keep Long coat" })}</div>` }),
      content: column(ctx, [
        wide(ctx, pictured(ctx, ctx.withSettings("image", { radius: "none" }).render("carousel", { kind: "paged", indicator: "over", accessibilityLabel: "Pictures of the coat", pages: LOOKS.slice(0, 3).map(([name, a, b]) => ctx.withSettings("image", { radius: "none" }).render("image", { source: coat(a, b), ratio: "square", fit: "contain", accessibilityLabel: `Long coat, ${name}` })) }), ctx.render("iconButton", { emphasis: "secondary", look: "onPicture", glyph: "zoomIn", accessibilityLabel: "See it larger" })), { flush: "top" }),
        group(ctx, [split(ctx, [text(ctx, "bodyStrong", "Otter & Oak")], [ctx.render("tag", { tone: "danger", label: "-30%" })]), text(ctx, "body", "Long coat with horn buttons"), price(ctx, "€ 129.00", "€ 184.00", "heading"), row(ctx, [ctx.render("icon", { glyph: "star", size: "small", fill: "solid" }), text(ctx, "caption", "4.6 of 5, from 212 people")], "xs")], "xs"),
        group(ctx, [row(ctx, [text(ctx, "caption", "Colour", "muted"), text(ctx, "caption", "Chestnut")], "xs"), `<div class="screen-looks">${LOOKS.map(([name, a, b], i) => `<span${i ? "" : " data-chosen"}>${ctx.withSettings("image", { radius: "xs" }).render("image", { source: coat(a, b), ratio: "tall", fit: "contain", accessibilityLabel: name })}</span>`).join("")}</div>`]),
        ctx.render("inlineNotice", { tone: "neutral", glyph: "ruler", title: "This coat runs wide", body: "Most people went one size down." }),
        ctx.render("select", { state: "empty", placeholder: "Pick a size", options: SIZES.map(([label, note]) => (note ? `${label}, ${note.toLowerCase()}` : label)), accessibilityLabel: "Size" }),
        rows(ctx, [{ lines: "two", leading: "icon", leadingContent: "parcel", title: "At your door by Friday", subtitle: "Free above € 40, and free to send back" }]),
        ctx.render("accordion", { group: "multiple", state: "expanded", items: [{ title: "Cloth and care", content: "Four parts wool, one part nettle. Brush it, air it, and wash it cold once a year." }, { title: "Cut and length", content: "Straight, down to the knee, with room for a jumper." }, { title: "Who made it", content: "Sewn in Porto by a workshop of eleven." }] }),
        section(ctx, "Goes well with", [scrolling(ctx, "carousel", { kind: "peek", itemWidth: 160, accessibilityLabel: "Goes well with", pages: [WARES[3], WARES[1], WARES[4]].map((x) => wares(ctx, x)) })]),
      ]),
    }),
  });

  const goods = (ctx, list) => ctx.render("grid", { columns: "two", items: list.map((x) => wares(ctx, x)) });
  const filterSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, detent: "full", title: "Narrow it down", headEnd: [{ glyph: "close", label: "Close" }], actions: [{ label: "Show 48 things" }, { label: "Start over", emphasis: "tertiary" }], content: column(ctx, [
    group(ctx, [text(ctx, "bodyStrong", "Order"), ctx.render("chips", { selection: "single", layout: "wrap", selected: [0], accessibilityLabel: "Order", items: ["Most loved", "Newest", "Low price first"].map((label) => ({ label })) })]),
    group(ctx, [text(ctx, "bodyStrong", "Size"), ctx.render("chips", { selection: "multiple", layout: "wrap", selected: [1, 2], accessibilityLabel: "Size", items: SIZES.map(([label]) => ({ label })) })]),
    group(ctx, [text(ctx, "bodyStrong", "Colour"), ctx.render("chips", { selection: "multiple", layout: "wrap", selected: [0], accessibilityLabel: "Colour", items: ["Brown", "Green", "Blue", "Red", "Ochre"].map((label) => ({ label })) })]),
    group(ctx, [split(ctx, [text(ctx, "bodyStrong", "Price")], [text(ctx, "caption", "Up to € 130")]), ctx.render("slider", { value: 65, range: [0, 200], accessibilityLabel: "Highest price" })]),
    rows(ctx, [{ title: "Only what is reduced", trailing: "control", trailingContent: ctx.render("switch", { state: "on", accessibilityLabel: "Only what is reduced" }) }]),
  ]) });
  defineScreen({
    id: "refZalandoGrid",
    title: "Things to buy",
    summary: "Made for Zalando, light. Two columns of things with a price and a heart, under a row of filters. The filters open a sheet.",
    on: { "All filters": (screen) => screen.open("filters") },
    overlays: { filters: { draw: filterSheet, on: { "Show 48 things": shutOnly, "Start over": shutOnly } } },
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "Layers", subtitle: "312 things", actions: [{ glyph: "sliders", label: "All filters" }, { glyph: "search", label: "Search" }] }),
      bottomBar: shopTabs(ctx, 1),
      content: column(ctx, [
        scrolling(ctx, "chips", { selection: "multiple", layout: "scroll", selected: [0], accessibilityLabel: "Filters", items: ["Reduced", "Size", "Colour", "Maker", "Price"].map((label) => ({ label })) }),
        goods(ctx, WARES),
      ]),
    }),
  });
})();
