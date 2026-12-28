(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, group, row, text, section, wide, split, rows, drawing, scrolling, carousel } = screenParts;

  /* ---------- Trade Republic ---------- */
  // An investing app: what one owns, one thing one can own, what came in and went out, a page to look around, the person, and a short code.
  const RANGES = ["Day", "Week", "Month", "Year", "All"];
  /** A made-up run of values, the same every time. `seed` picks the run, `lift` how far it ends above its start. */
  const wander = (seed, lift, count = 72) => {
    let n = seed, at = 0;
    const steps = Array.from({ length: count }, () => { n = (n * 1103515245 + 12345) % 2147483648; at += n / 2147483648 - 0.5; return at; });
    return steps.map((v, i) => 100 + (v - (steps.at(-1) * i) / (count - 1)) * 4 + (lift * i) / (count - 1));
  };
  /** The library has no long line chart: this is its sparkline, made tall. */
  const priceLine = (ctx, name, seed, state) => {
    const range = RANGES.indexOf(state.range ?? "Year"), points = wander(seed + range * 7, 6 + range * 2);
    return ctx.render("charts", { kind: "sparkline", height: 200, accessibilityLabel: `${name}, ${RANGES[range]}`, summary: "Higher at the end than at the start", points: points.map((value, i) => ({ label: `Point ${i + 1}`, value, text: value.toFixed(2) })) });
  };
  const rangeTabsOnly = (ctx, state) => ctx.render("tabs", { width: "scroll", selected: RANGES.indexOf(state.range ?? "Year"), items: RANGES.map((label) => ({ label })), accessibilityLabel: "Time range" }), rangeTabs = (ctx, state) => wide(ctx, rangeTabsOnly(ctx, state), { kind: "scroll" });
  /** A tap on a range chooses it and draws its line. Keyboard focus stays on the range. */
  const followRange = (name, seed) => Object.fromEntries(RANGES.map((range) => [range, (screen) => {
    screen.state.range = range;
    const next = screen.swap(screen.el.querySelector(".ds-tabs"), rangeTabsOnly(screen.ctx, screen.state));
    screen.swap(screen.el.querySelector(".ds-charts"), priceLine(screen.ctx, name, seed, screen.state));
    next.querySelector('[aria-selected="true"]').focus({ preventScroll: true });
  }]));
  /** A change with its direction, in the colour of its sign. */
  const change = (ctx, up, value) => row(ctx, [ctx.render("icon", { glyph: up ? "chevronUp" : "chevronDown", size: "small", tone: up ? "success" : "danger" }), ctx.render("statusLabel", { tone: up ? "success" : "danger", label: `${up ? "+" : "-"}${value}` })], "xs");
  const drawnLogo = (paint, body) => drawing(48, 48, `<rect width="48" height="48" fill="${paint}"/>${body}`);
  const KITE = drawnLogo("#1f5f8b", '<path d="M24 8l12 16-12 16-12-16z" fill="#fff"/>'), LOAF = drawnLogo("#a8641c", '<path d="M10 32V22q0-8 14-8t14 8v10z" fill="#ffe9c7"/>'), WAVE = drawnLogo("#0c7c73", '<path d="M6 28q9-14 18 0t18 0" fill="none" stroke="#fff" stroke-width="5"/>'), TILE = drawnLogo("#3b3b42", '<path d="M12 12h10v10H12zM26 26h10v10H26z" fill="#fff"/>');
  /** Two large buttons that stay over the page. */
  const pairOver = (ctx, name, buttons) => `<div class="screen-pair">${ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: name, buttons })}</div>`;
  const figures = (ctx, list) => rows(ctx, list.map(([key, value]) => ({ key, value })));
  /** A line beside or over a few words. It says nothing the words do not. */
  const smallLine = (ctx, seed, up) => `<div class="screen-traderepublic-line" aria-hidden="true">${ctx.render("charts", { kind: "sparkline", height: 20, accessibilityLabel: "", points: wander(seed, up ? 5 : -5, 24).map((value) => ({ label: "", value, text: "" })) })}</div>`;
  const logo = (ctx, source, size = "small") => ctx.render("avatar", { size, content: "image", source, initials: "", accessibilityLabel: "" });
  const holding = (ctx, [title, subtitle, source, up, value], i) => ({ lines: "two", pressable: true, title, subtitle, leadingSlot: logo(ctx, source), trailingSlot: smallLine(ctx, 31 + i, up) + change(ctx, up, value) });
  const NEWS = "Lantern week: no fees until Sunday";
  const notice = (ctx) => `<div class="screen-traderepublic-news">${ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "gift", label: NEWS })}</div>`;
  /** The names of the two pages. Tabs have one text size in a style, so these cannot be tapped. */
  const pages = (ctx, first) => split(ctx, [text(ctx, "title", "Shelf", first ? "default" : "muted"), text(ctx, "title", "Purse", "muted")], [ctx.render("avatar", { size: "small", initials: "O", accessibilityLabel: "Your profile" })]);
  const lookAndMove = (ctx) => pairOver(ctx, "What to do", [{ label: "Look around", trailingIcon: "search" }, { label: "Move", trailingIcon: "chevronsUpDown" }]);
  const SHELF = [["Kestrel Kites", "€ 2,310.40", KITE, true, "6.02%", "0.31%"], ["Oddfellow Bakeries", "€ 1,874.15", LOAF, false, "1.37%", "0.22%"], ["Tidewater Ferries", "€ 1,102.90", WAVE, true, "0.48%", "1.05%"], ["Hundred Small Shops", "€ 3,124.62", TILE, true, "3.75%", "0.09%"]];
  const shelf = (ctx, state) => rows(ctx, SHELF.map(([title, worth, source, up, year, day], i) => holding(ctx, [title, worth, source, up, state.today ? day : year], i)));
  const since = (ctx, state) => ctx.render("button", { size: "compact", emphasis: "tertiary", trailingIcon: "chevronDown", label: state.today ? "Today" : "This year" });
  const changeSince = (screen, button) => {
    screen.state.today = !screen.state.today;
    screen.swap(button, since(screen.ctx, screen.state));
    screen.swap(screen.el.querySelector(".ds-screenScaffold-content .ds-listGroup"), shelf(screen.ctx, screen.state));
  };

  defineScreen({
    id: "refTradeRepublicHome",
    title: "What you own",
    summary: "Made for Trade Republic, dark. A total with its change, a line over a time range, short news, and a list of things owned, each with a small line.",
    on: { ...followRange("Everything you own", 11), "This year": changeSince, Today: changeSince },
    render: (ctx, view, state = {}) => screen(ctx, {
      content: group(ctx, [
        notice(ctx),
        pages(ctx, true),
        ctx.render("statTile", { label: "All shelves", value: "€ 8,412.07", trend: "up", delta: "2.14%" }),
        rangeTabs(ctx, state),
        priceLine(ctx, "Everything you own", 11, state),
        carousel(ctx, 184, "In short", [["Most up", "Kestrel Kites", KITE, true, "6.02%"], ["Much read", "Tidewater", WAVE, true, "0.48%"], ["Most down", "Oddfellow", LOAF, false, "1.37%"]].map(([label, name, source, up, value]) => group(ctx, [text(ctx, "caption", label, "muted"), row(ctx, [logo(ctx, source, "tiny"), text(ctx, "caption", name), change(ctx, up, value)], "xs")], "xs"))),
        ctx.render("statusStack", { accessibilityLabel: "News", notices: [["Lanterns are lit", "Every order, every day"], ["A jar for each umbrella", "Save up under any name"], ["Slips for last year", "Ready to read and keep"]].map(([title, body]) => ({ tone: "neutral", glyph: "gift", title, body, dismissible: true })) }),
        split(ctx, [text(ctx, "bodyStrong", "On the shelf")], [since(ctx, state)]),
        shelf(ctx, state),
      ], "xl"),
      floating: lookAndMove(ctx),
    }),
  });

  defineScreen({
    id: "refTradeRepublicItem",
    title: "One company",
    summary: "Made for Trade Republic, light. A price with its change, a line over a time range, key figures, and two buttons that stay in place.",
    on: followRange("Kestrel Kites", 5),
    render: (ctx, view, state = {}) => screen(ctx, {
      content: group(ctx, [
        split(ctx, [ctx.render("avatar", { size: "small", content: "image", source: KITE, initials: "", accessibilityLabel: "" })], [ctx.render("iconButton", { size: "compact", emphasis: "secondary", glyph: "plus", accessibilityLabel: "Follow Kestrel Kites" })]),
        ctx.render("statTile", { label: "Kestrel Kites", value: "€ 64.28", trend: "up", delta: "6.02%" }),
        rangeTabs(ctx, state),
        priceLine(ctx, "Kestrel Kites", 5, state),
        section(ctx, "Yours", [figures(ctx, [["Pieces", "35.94"], ["Worth", "€ 2,310.40"], ["Paid for each", "€ 60.63"]])]),
        section(ctx, "In numbers", [ctx.render("grid", { columns: "two", items: [["€ 1.9bn", "Size"], ["17.2", "Price to profit"], ["1.4%", "Yearly payout"], ["€ 71.10", "Highest this year"]].map(([value, label]) => ctx.render("statTile", { value, label, trend: "none", delta: "" })) })]),
        section(ctx, "Who they are", [text(ctx, "body", "A family workshop by the dunes that grew into the largest maker of kites in the north.", "muted")]),
      ], "xl"),
      floating: pairOver(ctx, "Kestrel Kites", [{ label: "Buy", trailingIcon: "plus" }, { label: "Sell", trailingIcon: "minus" }]),
    }),
  });

  const paid = (ctx, glyph, tone, title, subtitle, amount, waiting) => ({ lines: "two", pressable: true, title, subtitle, leadingSlot: ctx.render("icon", { glyph, tone, size: "large", fill: "solid" }), trailingSlot: text(ctx, "bodyStrong", amount, waiting ? "muted" : "default") });
  defineScreen({
    id: "refTradeRepublicLog",
    title: "In and out",
    summary: "Made for Trade Republic, light. A few facts, then a list of what came in and went out, with what is still to come in grey.",
    render: (ctx) => screen(ctx, {
      content: group(ctx, [
        ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Rainy day jar", subtitle: "For leaks and lost umbrellas" }),
        rows(ctx, [{ title: "Lid", trailingSlot: ctx.render("statusLabel", { tone: "success", label: "Open" }) }, { key: "Kept by", value: "Odile and Sam" }, { key: "Full at", value: "€ 640.00" }, { key: "Drops since May", value: "14" }]),
        section(ctx, "Drops", [rows(ctx, [
          paid(ctx, "verified", "info", "Bottle returns", "Waits for Monday", "+ € 3.75", true),
          paid(ctx, "verified", "info", "Choir evening", "30 April", "+ € 28.50"),
          paid(ctx, "home", "default", "Roof repair", "22 April", "- € 180.00"),
          paid(ctx, "user", "default", "From Aunt Vera", "14 April", "+ € 50.00"),
          paid(ctx, "verified", "info", "Flea market", "31 March", "+ € 41.20"),
        ])], "All"),
      ], "xl"),
    }),
  });

  /* ---------- Look around ---------- */
  /** Nine blocks sized by worth and coloured by their change. A drawing in place of a heat map, which the library does not have. */
  const BLOCKS = [[0, 0, 130, 84, "KITE", 0.4], [132, 0, 124, 84, "FERRY", 0.7], [258, 0, 80, 84, "WOOL", 1.6], [0, 86, 130, 84, "LAMP", 0.2], [132, 86, 70, 84, "OATS", -0.9], [204, 86, 68, 36, "REED", 0.5], [274, 86, 64, 36, "SALT", -2.1], [204, 124, 66, 46, "BELL", -0.3], [272, 124, 66, 46, "PEAR", -1.2]];
  const blocks = (name) => `<svg class="screen-traderepublic-blocks" viewBox="0 0 338 170" role="img" aria-label="${name}: five up, four down, KITE the largest"><g aria-hidden="true">${BLOCKS.map(([x, y, w, h, short, by]) => `<g class="${by < 0 ? "down" : "up"}"><rect x="${x}" y="${y}" width="${w}" height="${h}" rx="4"/><text x="${x + 6}" y="${y + h - 8}"${h > 60 ? ' dy="-1.3em"' : ""}>${short}</text>${h > 60 ? `<text x="${x + 6}" y="${y + h - 8}">${by < 0 ? "-" : "+"}${Math.abs(by)}%</text>` : ""}</g>`).join("")}</g></svg>`;
  defineScreen({
    id: "refTradeRepublicBrowse",
    title: "Look around",
    summary: "Made for Trade Republic, dark. Three choices, a few indexes, small cards with a line each, a map of blocks, and a search field over the end.",
    render: (ctx) => screen(ctx, {
      content: group(ctx, [
        ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Look around", subtitle: "" }),
        scrolling(ctx, "chips", { selection: "single", selected: [0], layout: "scroll", accessibilityLabel: "What to see", items: ["Today", "Weather", "Bold"].map((label) => ({ label })) }),
        carousel(ctx, 140, "Indexes", [["Harbour 30", "4,118.20", true, "0.26%"], ["Upland 60", "912.75", false, "0.41%"], ["Isles 12", "2,046.10", true, "0.08%"]].map(([name, value, up, by]) => group(ctx, [text(ctx, "caption", name, "muted"), row(ctx, [text(ctx, "caption", value), change(ctx, up, by)], "xs")], "xs"))),
        section(ctx, "Much talked about", [carousel(ctx, 112, "Much talked about", [["Kestrel", KITE, true, "6.02%"], ["Oddfellow", LOAF, false, "1.37%"], ["Tidewater", WAVE, true, "0.48%"], ["Old Tile", TILE, true, "2.90%"]].map(([name, source, up, by], i) => ctx.render("card", { emphasis: "tonal", title: "", body: "", content: group(ctx, [logo(ctx, source, "tiny"), smallLine(ctx, 51 + i, up), text(ctx, "bodyStrong", name), change(ctx, up, by)], "xs") })))]),
        section(ctx, "Workshops and boats", [blocks("Workshops and boats")]),
        section(ctx, "Bold", [carousel(ctx, 264, "Bold", [["Kestrel Kites", KITE, true, "64%", "36%"], ["Oddfellow Bakeries", LOAF, false, "28%", "72%"]].map(([name, source, up, more, less], i) => ctx.render("card", { emphasis: "tonal", title: "", body: "", content: group(ctx, [split(ctx, [logo(ctx, source, "tiny"), text(ctx, "bodyStrong", name)], [smallLine(ctx, 71 + i, up)]), split(ctx, [text(ctx, "caption", "Down", "muted"), text(ctx, "caption", less)], [text(ctx, "caption", more), text(ctx, "caption", "Up", "muted")])], "lg") })))]),
      ], "xl") + ctx.render("bottomFade"),
      floating: `<div class="screen-pair screen-traderepublic-find">${ctx.render("searchField", { state: "empty", placeholder: "Shops, boats, jars", accessibilityLabel: "Search" })}${ctx.render("iconButton", { emphasis: "secondary", glyph: "filter", accessibilityLabel: "Filter" })}</div>`,
    }),
  });

  /* ---------- The person ---------- */
  defineScreen({
    id: "refTradeRepublicProfile",
    title: "You and your papers",
    summary: "Made for Trade Republic, dark. A name, three small cards in a row, and a short list of services.",
    render: (ctx) => {
      const small = (label, content) => ctx.render("card", { emphasis: "tonal", title: "", body: "", content: group(ctx, [text(ctx, "bodyStrong", label, "muted"), content], "xs") });
      const service = (glyph, title, subtitle, tone = "default") => ({ lines: "two", title, subtitle, leadingSlot: ctx.render("icon", { glyph, tone, size: "large", fill: "solid" }) });
      return screen(ctx, {
        content: group(ctx, [
          notice(ctx),
          pages(ctx, false),
          ctx.render("pageHeader", { eyebrow: "Just you", glyph: "", title: "Odile Marsh", subtitle: "" }),
          carousel(ctx, 132, "Yours", [
            small("Shared by", ctx.render("avatarGroup", { size: "small", avatars: [{ initials: "O", name: "Odile" }, { content: "icon", glyph: "plus", name: "Add someone" }] })),
            small("Bring a pal", text(ctx, "bodyStrong", "A free jar")),
            small("Letters", ctx.render("icon", { glyph: "mail", tone: "muted", size: "large" })),
          ]),
          section(ctx, "Papers and help", [rows(ctx, [service("phone", "Ask us", "Someone picks up, day or night", "info"), service("file", "Duties", "Numbers, forms and reliefs"), service("folder", "Yearly slips", "Shelf, purse and jars"), service("settings", "Preferences", "Alerts, locks and language")])]),
        ], "xl"),
        floating: lookAndMove(ctx),
      });
    },
  });

  /* ---------- A short code ---------- */
  const LONG = 4;
  /** Types a digit into the Code Input, or takes the last one away. */
  const press = (digit) => (screen) => {
    const input = screen.el.querySelector(".ds-codeInput-native");
    input.value = digit === undefined ? input.value.slice(0, -1) : (input.value + digit).slice(0, LONG);
    input.dispatchEvent(new Event("input", { bubbles: true }));
    if (digit !== undefined && input.value.length === LONG) screen.say("Unlocked", { tone: "success" });
  };
  const DIGITS = [1, 2, 3, 4, 5, 6, 7, 8, 9].map(String);
  defineScreen({
    id: "refTradeRepublicPin",
    title: "Unlock with a code",
    summary: "Made for Trade Republic, dark. Four hidden digits and a number pad.",
    on: { ...Object.fromEntries([...DIGITS, "0"].map((digit) => [digit, press(digit)])), "Take back the last digit": press(), Back: (screen) => screen.leave() },
    resume: ({ el, state }) => el.querySelector(".ds-codeInput").addEventListener("input", (e) => { state.pin = e.target.value; }),
    render: (ctx, view, state = {}) => {
      const pin = state.pin ?? "27", key = (label) => ctx.render("button", { emphasis: "tertiary", width: "fill", label });
      return screen(ctx, {
        placement: "spread",
        content: group(ctx, [
          ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Your four digits", subtitle: "" }),
          `<div class="screen-traderepublic-code">${ctx.render("codeInput", { length: "four", kind: "secure", state: pin ? "filled" : "empty", value: pin, accessibilityLabel: "Your four digits" })}${ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "Use your long password", trailingIcon: "chevronRight" })}</div>`,
        ], "xxl"),
        foot: group(ctx, [
          text(ctx, "caption", "", "muted").replace("></span>", `>${ctx.render("link", { before: "Locked out? Let us ", label: "help you in" })}</span>`),
          ctx.render("grid", { columns: "three", items: [...DIGITS.map(key), "<span></span>", key("0"), `<div class="screen-traderepublic-back">${ctx.render("iconButton", { emphasis: "tertiary", glyph: "arrowLeft", accessibilityLabel: "Take back the last digit" })}</div>`] }),
          `<div>${ctx.render("iconButton", { emphasis: "secondary", glyph: "chevronLeft", accessibilityLabel: "Back" })}</div>`,
        ], "lg"),
      });
    },
  });
})();
