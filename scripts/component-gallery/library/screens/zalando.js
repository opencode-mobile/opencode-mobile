(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, scrolling, wide, split, rows, shutOnly, drawing } = screenParts;

  /* ---------- Zalando ---------- */
  // Four screens of a fashion shop: a feed, where to look, a grid of things and one thing. The garments are drawn, on nothing.
  const garment = (body) => drawing(60, 80, body);
  const coat = (a, b) => garment(`<path d="M22 14l8 5 8-5 11 7 5 30-7 2-4-17 1 34H16l1-34-4 17-7-2 5-30z" fill="${a}"/><path d="M22 14l8 5 8-5-3 14-5 6-5-6z" fill="${b}"/><path d="M30 34v36" stroke="${b}" stroke-width="1.2"/><circle cx="33" cy="42" r="1.2" fill="${b}"/><circle cx="33" cy="51" r="1.2" fill="${b}"/>`);
  const jumper = (a, b) => garment(`<path d="M22 20q8 5 16 0l11 6 6 28-7 2-5-15v23H17V41l-5 15-7-2 6-28z" fill="${a}"/><path d="M17 44h26v5H17zM17 54h26v3H17z" fill="${b}"/><path d="M22 20q8 5 16 0" fill="none" stroke="${b}" stroke-width="2"/>`);
  const trousers = (a, b) => garment(`<path d="M19 10h22l5 60H33l-3-40-3 40H14z" fill="${a}"/><path d="M19 10h22l.4 5H18.6z" fill="${b}"/>`);
  const boot = (a, b) => garment(`<path d="M20 18h17v27q0 5 9 8 6 2 6 9H18z" fill="${a}"/><path d="M17 62h36v5H29l-1 3H17z" fill="${b}"/><path d="M37 24v16" stroke="${b}" stroke-width="2"/>`);
  const satchel = (a, b) => garment(`<path d="M18 38q0-22 12-22t12 22" fill="none" stroke="${b}" stroke-width="2.5"/><rect x="10" y="36" width="40" height="28" rx="4" fill="${a}"/><path d="M10 40q20 16 40 0" fill="none" stroke="${b}" stroke-width="1.6"/><circle cx="30" cy="48" r="2" fill="${b}"/>`);
  /** A clothes rail in a room, for the large pictures. */
  const rail = (wall, floor, a, b, c, w = 160, h = 90) => drawing(w, h, `<rect width="${w}" height="${h}" fill="${wall}"/><rect y="${h * 0.8}" width="${w}" height="${h * 0.2}" fill="${floor}"/><g transform="translate(${w / 2 - 60} ${h * 0.86 - 72})"><path d="M12 72V6h96v66" fill="none" stroke="#2b2b2b" stroke-width="2"/><path d="M26 8l-9 8v34h20V16l-9-8z" fill="${a}"/><path d="M56 8l-11 9 2 44h20l2-44-11-9z" fill="${b}"/><path d="M90 8l-9 8v28h20V16l-9-8z" fill="${c}"/></g>`);
  const heart = (ctx, name, kept) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "heart", glyphFill: kept ? "solid" : "outline", accessibilityLabel: `${kept ? "Forget" : "Keep"} ${name}` });
  const drawn = (ctx, source, accessibilityLabel = "", ratio = "tall") => ctx.render("image", { source, ratio, fit: "contain", accessibilityLabel });
  /** A picture with a round button in its corner and a flag at its foot. */
  const pictured = (image, corner = "", flag = "") => `<div class="screen-over">${image}${corner ? `<span class="on-end">${corner}</span>` : ""}${flag ? `<span class="on-foot">${flag}</span>` : ""}</div>`;
  /** Words and buttons over a picture take the dark colours, whatever the mode. */
  const onPicture = (ctx, draw) => { const night = ctx.inMode("dark"); return night.scope(draw(night)); };
  const price = (ctx, now, was, role = "label") => (was ? row(ctx, [text(ctx, role, now, "danger"), `<s class="screen-was">${text(ctx, "overline", was, "muted")}</s>`], "xs") : text(ctx, role, now));
  /** One thing for sale. The library has no such card: this is Image, Icon Button, Tag and four Texts. */
  const wares = (ctx, { maker, name, now, was, off, art, kept }) => group(ctx, [pictured(drawn(ctx, art, name), heart(ctx, name, kept), off ? ctx.render("tag", { tone: "danger", label: off }) : ""), group(ctx, [text(ctx, "label", maker), text(ctx, "caption", name), price(ctx, now, was)], "none")], "xs");
  const WARES = [
    { maker: "Otter & Oak", name: "Long coat with horn buttons", now: "€ 129.00", was: "€ 184.00", off: "-30%", art: coat("#7a4b2c", "#4c2c18"), kept: true },
    { maker: "Tuesday Mill", name: "Striped boat jumper", now: "€ 58.50", art: jumper("#2f4a6d", "#e9e2d2") },
    { maker: "Pell", name: "Rain boots, low heel", now: "€ 74.00", art: boot("#3f5d45", "#22301f") },
    { maker: "Otter & Oak", name: "Wide canvas trousers", now: "€ 41.00", was: "€ 82.00", off: "-50%", art: trousers("#b98a3c", "#7d5a20") },
    { maker: "Lindqvist Bags", name: "Half moon satchel", now: "€ 96.00", art: satchel("#8c2f39", "#4f161d"), kept: true },
    { maker: "Tuesday Mill", name: "Garden jacket in wax cotton", now: "€ 110.00", art: coat("#56663f", "#333f24") },
  ];
  const shopTabs = (ctx, selected) => ctx.render("tabBar", { labels: "none", selected, items: [["home", "Today"], ["search", "Look"], ["heart", "Kept"], ["inbox", "Bag"], ["user", "You"]].map(([glyph, label]) => ({ glyph, label, ...(glyph === "inbox" ? { badge: 2 } : {}) })) });
  const goods = (ctx, list) => ctx.render("grid", { columns: "two", items: list.map((x) => wares(ctx, x)) });

  defineScreen({
    id: "refZalandoHome",
    title: "Shop feed",
    summary: "Made for Zalando, light. Pictures of uneven height in two columns, a row of things to buy and one large picture with words on it.",
    render(ctx) {
      const story = (ratio, source, label) => ctx.render("image", { source, ratio, accessibilityLabel: label });
      const boxed = (title, ratio, source, label) => ctx.render("card", { emphasis: "tonal", title, body: "", content: story(ratio, source, label) });
      return screen(ctx, {
        bottomBar: shopTabs(ctx, 0),
        content: column(ctx, [
          split(ctx, [text(ctx, "title", "Fresh off the rail")], [ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "star", label: "Regular" })]),
          `<div class="screen-feed"><div>${group(ctx, [story("tall", rail("#c9c4b8", "#8f8a7e", "#23262d", "#3c4a3a", "#6b2f2f", 90, 120), "Dark coats on a rail"), row(ctx, [ctx.render("avatar", { size: "small", initials: "VB", accessibilityLabel: "" }), text(ctx, "caption", "verabastes")])], "sm")}${boxed("Picked with you in mind", "tall", coat("#56663f", "#333f24"), "A green jacket")}</div><div>${group(ctx, [story("square", rail("#e4dcd0", "#b9a88f", "#7a4b2c", "#e9e2d2", "#a8641c", 120, 120), "Three brown coats"), text(ctx, "label", "Seven ways with brown")], "xs")}${boxed("Slow reads", "tall", rail("#b8c4cf", "#6d7c89", "#2f4a6d", "#8c2f39", "#e9e2d2", 90, 120), "Blue and red on a rail")}</div></div>`,
          section(ctx, "Worth a second look", [scrolling(ctx, "carousel", { kind: "peek", itemWidth: 160, accessibilityLabel: "Worth a second look", pages: WARES.slice(0, 4).map((x) => wares(ctx, x)) })], "All"),
          wide(ctx, `<div class="screen-over">${ctx.withSettings("image", { radius: "none" }).render("image", { source: rail("#a23b2a", "#6d2419", "#e9e2d2", "#d99a2b", "#2b2b2b", 120, 160), ratio: "tall", accessibilityLabel: "A rail against a red wall" })}<div class="on-banner">${onPicture(ctx, (night) => group(night, [text(night, "display", "Red walls, warm wool"), row(night, [night.render("button", { size: "compact", leadingIcon: "plus", label: "Follow this" })])]))}</div></div>`),
        ]),
      });
    },
  });

  defineScreen({
    id: "refZalandoFind",
    title: "Where to look",
    summary: "Made for Zalando, light. A search field, three departments, a short list and four large shortcuts with pictures.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", search: { state: "empty", placeholder: "Name it, or describe it" }, actions: [{ glyph: "camera", label: "Search with a picture" }] }),
      bottomBar: shopTabs(ctx, 1),
      content: column(ctx, [
        wide(ctx, ctx.render("tabs", { width: "fill", selected: 0, accessibilityLabel: "Department", items: ["Grown-ups", "Teens", "Babies"].map((label) => ({ label })) })),
        rows(ctx, [["Coats and layers"], ["Things for feet"], ["Makers A to Z"]].map(([title]) => ({ title, pressable: true, trailing: "chevron" })).concat({ title: "Last chances", pressable: true, trailing: "chevron" })),
        ctx.render("grid", { columns: "two", items: [["Evening", rail("#2f3440", "#1d2028", "#8c2f39", "#d9b36a", "#5b6478")], ["Hiking", rail("#cdd8c6", "#8ea183", "#56663f", "#b98a3c", "#7a4b2c")], ["Small things", rail("#e8d3cc", "#c79c90", "#8c2f39", "#e9e2d2", "#a8641c")], ["Rainy days", rail("#c3d0d8", "#82929d", "#3f5d45", "#d99a2b", "#2f4a6d")]].map(([title, source]) => ctx.render("mediaTile", { shape: "wide", title, caption: "", source })) }),
      ]),
    }),
  });

  const SIZES = [["34", "Sold out"], ["36", ""], ["38", "Your usual size"], ["40", "Two left"], ["42", "Sold out"], ["44", ""]];
  const filterSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, detent: "full", title: "Narrow it down", actions: [{ label: "Show 48 things" }, { label: "Start over", emphasis: "tertiary" }], content: column(ctx, [
    group(ctx, [text(ctx, "bodyStrong", "Order"), ctx.render("chips", { selection: "single", layout: "wrap", selected: [0], accessibilityLabel: "Order", items: ["Most loved", "Newest", "Low price first"].map((label) => ({ label })) })]),
    group(ctx, [text(ctx, "bodyStrong", "Size"), ctx.render("chips", { selection: "multiple", layout: "wrap", selected: [1, 2], accessibilityLabel: "Size", items: SIZES.map(([label]) => ({ label })) })]),
    group(ctx, [text(ctx, "bodyStrong", "Colour"), ctx.render("chips", { selection: "multiple", layout: "wrap", selected: [0], accessibilityLabel: "Colour", items: ["Brown", "Green", "Blue", "Red", "Ochre"].map((label) => ({ label })) })]),
    group(ctx, [split(ctx, [text(ctx, "bodyStrong", "Price")], [text(ctx, "caption", "Up to € 130")]), ctx.render("slider", { value: 65, range: [0, 200], accessibilityLabel: "Highest price" })]),
    rows(ctx, [{ title: "Only what is reduced", trailing: "control", trailingContent: ctx.render("switch", { state: "on", accessibilityLabel: "Only what is reduced" }) }]),
  ]) });
  defineScreen({
    id: "refZalandoList",
    title: "Things to buy",
    summary: "Made for Zalando, light. Two columns of things with a price and a heart, under a row of filters. The filters open a sheet.",
    on: { "All filters": (screen) => screen.open("filters") },
    overlays: { filters: { draw: filterSheet, on: { "Show 48 things": shutOnly, "Start over": shutOnly } } },
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "Coats and layers", subtitle: "312 things", actions: [{ glyph: "sliders", label: "All filters" }, { glyph: "search", label: "Search" }] }),
      bottomBar: shopTabs(ctx, 1),
      content: column(ctx, [
        scrolling(ctx, "chips", { selection: "multiple", layout: "scroll", selected: [0], accessibilityLabel: "Filters", items: ["Reduced", "Size", "Colour", "Maker", "Price"].map((label) => ({ label })) }),
        goods(ctx, WARES),
      ]),
    }),
  });

  const LOOKS = [["Chestnut", "#7a4b2c", "#4c2c18"], ["Moss", "#56663f", "#333f24"], ["Night", "#2f3440", "#171a21"], ["Brick", "#a23b2a", "#6d2419"]];
  const sizeSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Pick a size", content: ctx.render("picker", { accessibilityLabel: "Size", value: 2, options: SIZES.map(([label, detail]) => ({ label, detail, disabled: detail === "Sold out" })) }), actions: [{ label: "Take 38" }] });
  const pictureViewer = (ctx) => ctx.render("imageViewer", { state: "open", framed: false, title: "Long coat", current: 1, pictures: LOOKS.slice(0, 3).map(([name, a, b]) => ({ source: coat(a, b), label: `Long coat, ${name}` })) });
  defineScreen({
    id: "refZalandoItem",
    title: "One coat",
    summary: "Made for Zalando, light. Pictures to turn, the price with what it was, colours, sizes, details to open, and one button that stays in place.",
    on: { "Add to bag": (screen) => screen.open("sizes"), "See it larger": (screen) => screen.open("viewer") },
    overlays: { sizes: { draw: sizeSheet, on: { "Take 38": (screen) => { screen.close(); screen.say("In your bag"); } } }, viewer: { draw: pictureViewer } },
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { leading: "back", title: "", actions: [{ glyph: "share", label: "Share" }, { glyph: "inbox", label: "Bag", badge: true }] }),
      bottomBar: ctx.render("toolbar", { accessibilityLabel: "Buy", content: `<div class="screen-buy">${ctx.render("button", { width: "fill", label: "Add to bag" })}${ctx.render("iconButton", { emphasis: "tertiary", glyph: "heart", accessibilityLabel: "Keep Long coat" })}</div>` }),
      content: column(ctx, [
        wide(ctx, pictured(ctx.withSettings("image", { radius: "none" }).render("carousel", { kind: "paged", accessibilityLabel: "Pictures of the coat", pages: LOOKS.slice(0, 3).map(([name, a, b]) => ctx.withSettings("image", { radius: "none" }).render("image", { source: coat(a, b), ratio: "square", fit: "contain", accessibilityLabel: `Long coat, ${name}` })) }), ctx.render("iconButton", { emphasis: "secondary", glyph: "zoomIn", accessibilityLabel: "See it larger" })), { flush: "top" }),
        group(ctx, [split(ctx, [text(ctx, "bodyStrong", "Otter & Oak")], [ctx.render("tag", { tone: "danger", label: "-30%" })]), text(ctx, "body", "Long coat with horn buttons"), price(ctx, "€ 129.00", "€ 184.00", "heading"), row(ctx, [ctx.render("icon", { glyph: "star", size: "small", fill: "solid" }), text(ctx, "caption", "4.6 of 5, from 212 people")], "xs")], "xs"),
        group(ctx, [row(ctx, [text(ctx, "caption", "Colour", "muted"), text(ctx, "caption", "Chestnut")], "xs"), `<div class="screen-looks">${LOOKS.map(([name, a, b], i) => `<span${i ? "" : " data-chosen"}>${ctx.withSettings("image", { radius: "xs" }).render("image", { source: coat(a, b), ratio: "tall", fit: "contain", accessibilityLabel: name })}</span>`).join("")}</div>`]),
        ctx.render("inlineNotice", { tone: "neutral", glyph: "info", title: "This coat runs wide", body: "Most people went one size down." }),
        ctx.render("select", { state: "empty", placeholder: "Pick a size", options: SIZES.map(([label, note]) => (note ? `${label}, ${note.toLowerCase()}` : label)), accessibilityLabel: "Size" }),
        rows(ctx, [{ lines: "two", leading: "icon", leadingContent: "gift", title: "At your door by Friday", subtitle: "Free above € 40, and free to send back" }]),
        ctx.render("accordion", { group: "multiple", state: "expanded", items: [{ title: "Cloth and care", content: "Four parts wool, one part nettle. Brush it, air it, and wash it cold once a year." }, { title: "Cut and length", content: "Straight, down to the knee, with room for a jumper." }, { title: "Who made it", content: "Sewn in Porto by a workshop of eleven." }] }),
        section(ctx, "Goes well with", [scrolling(ctx, "carousel", { kind: "peek", itemWidth: 160, accessibilityLabel: "Goes well with", pages: [WARES[3], WARES[1], WARES[4]].map((x) => wares(ctx, x)) })]),
      ]),
    }),
  });
})();
