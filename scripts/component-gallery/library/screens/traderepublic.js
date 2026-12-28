(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, group, row, text, section, wide, split, rows, drawing, scrolling, carousel, quick } = screenParts;

  /* ---------- Trade Republic ---------- */
  // An investing app: what one owns, one thing one can own, what came in and went out, a page to look around, the person, and a short code.
  const RANGES = ["Week", "Month", "Season", "Year", "Ever"];
  /** A made-up run of values, the same every time. `seed` picks the run, `lift` how far it ends above its start. */
  const wander = (seed, lift, count = 72) => {
    let n = seed, at = 0;
    const steps = Array.from({ length: count }, () => { n = (n * 1103515245 + 12345) % 2147483648; at += n / 2147483648 - 0.5; return at; });
    return steps.map((v, i) => 100 + (v - (steps.at(-1) * i) / (count - 1)) * 4 + (lift * i) / (count - 1));
  };
  /** The library has no long line chart: this is its sparkline, made tall. */
  const priceLine = (ctx, name, seed, state) => {
    const range = RANGES.indexOf(state.range ?? "Year"), points = wander(seed + range * 7, 6 + range * 2);
    return ctx.render("charts", { kind: "sparkline", height: 144, accessibilityLabel: `${name}, ${RANGES[range]}`, summary: "Higher at the end than at the start", points: points.map((value, i) => ({ label: `Point ${i + 1}`, value, text: value.toFixed(2) })) });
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
  const change = (ctx, up, value) => row(ctx, [ctx.render("icon", { glyph: up ? "triangleUp" : "triangleDown", fill: "solid", size: "small", tone: up ? "success" : "danger" }), ctx.render("statusLabel", { tone: up ? "success" : "danger", label: `${up ? "+" : "-"}${value}` })], "xs");
  const drawnLogo = (paint, body) => drawing(48, 48, `<rect width="48" height="48" fill="${paint}"/>${body}`);
  const KITE = drawnLogo("#1f5f8b", '<path d="M24 8l12 16-12 16-12-16z" fill="#fff"/>'), LOAF = drawnLogo("#a8641c", '<path d="M10 32V22q0-8 14-8t14 8v10z" fill="#ffe9c7"/>'), WAVE = drawnLogo("#0c7c73", '<path d="M6 28q9-14 18 0t18 0" fill="none" stroke="#fff" stroke-width="5"/>'), TILE = drawnLogo("#3b3b42", '<path d="M12 12h10v10H12zM26 26h10v10H26z" fill="#fff"/>');
  /** The width of a carousel item that holds words. It grows with the text size, up to the width of the page. */
  const grown = (units) => `min(100%, calc(${units / 16}rem * var(--ds-text-scale, 1)))`;
  /** Two large buttons that stay over the page. */
  const pairOver = (ctx, name, buttons) => ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: name, buttons });
  const figures = (ctx, list) => rows(ctx, list.map(([key, value]) => ({ key, value })));
  /** A line beside or over a few words. It says nothing the words do not. */
  const smallLine = (ctx, seed, up) => `<div class="screen-traderepublic-line" aria-hidden="true">${ctx.render("charts", { kind: "sparkline", height: 20, accessibilityLabel: "", points: wander(seed, up ? 5 : -5, 24).map((value) => ({ label: "", value, text: "" })) })}</div>`;
  const logo = (ctx, source, size = "tiny") => ctx.render("avatar", { size, content: "image", source, initials: "", accessibilityLabel: "" });
  const holding = (ctx, [title, subtitle, source, up, value], i) => ({ look: "tight", lines: "two", pressable: true, title, subtitle, leadingSlot: logo(ctx, source, "mini"), trailingSlot: smallLine(ctx, 31 + i, up) + change(ctx, up, value) });
  const NEWS = "Lantern week: no fees until Sunday";
  const notice = (ctx) => `<div class="screen-traderepublic-news">${ctx.render("button", { size: "compact", emphasis: "secondary", look: "quiet", leadingIcon: "gift", label: NEWS })}</div>`;
  /** The names of the two pages. On the page about the person neither is chosen. */
  const pages = (ctx, first) => split(ctx, [ctx.render("tabs", { look: "title", width: "scroll", selected: first ? 0 : -1, accessibilityLabel: "Pages", items: [{ label: "Shelf" }, { label: "Purse" }] })], [ctx.render("avatar", { ...(first ? { look: "quiet" } : {}), size: "small", initials: "O", accessibilityLabel: "Odile" })]);
  const lookAndMove = (ctx) => pairOver(ctx, "What to do", [{ label: "Find a shop", trailingIcon: "search" }, { label: "Swap jars", trailingIcon: "swap" }]);
  const SHELF = [["Kestrel Kites", "€ 2,310.40", KITE, true, "6.02%", "0.31%"], ["Oddfellow Bakeries", "€ 1,874.15", LOAF, false, "1.37%", "0.22%"], ["Tidewater Ferries", "€ 1,102.90", WAVE, true, "0.48%", "1.05%"], ["Hundred Shops", "€ 3,124.62", TILE, true, "3.75%", "0.09%"]];
  const shelf = (ctx, state) => rows(ctx, SHELF.map(([title, worth, source, up, year, day], i) => holding(ctx, [title, worth, source, up, state.today ? day : year], i)));
  const since = (ctx, state) => ctx.render("button", { look: "quiet", size: "compact", emphasis: "tertiary", trailingIcon: "chevronDown", label: state.today ? "Today" : "This year" });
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
        group(ctx, [text(ctx, "bodyStrong", "All shelves", "muted"), row(ctx, [text(ctx, "title", "€ 8,412.07"), row(ctx, [ctx.render("icon", { glyph: "triangleUp", fill: "solid", size: "small" }), text(ctx, "bodyStrong", "+€ 176.25")], "xs")], "md")], "xs"),
        rangeTabs(ctx, state),
        priceLine(ctx, "Everything you own", 11, state),
        carousel(ctx, grown(184), "In short", [["Since breakfast", "Kestrel Kites", KITE, true, "6.02%"], ["On the quay", "Tidewater", WAVE, true, "0.48%"], ["After the rain", "Oddfellow", LOAF, false, "1.37%"]].map(([label, name, source, up, value]) => group(ctx, [text(ctx, "caption", label, "muted"), row(ctx, [logo(ctx, source, "mini"), text(ctx, "caption", name), change(ctx, up, value)], "xs")], "xs"))),
        ctx.render("carousel", { kind: "peek", itemWidth: "100%", accessibilityLabel: "News", pages: ["Lanterns are lit all week", "A jar for each umbrella", "Slips for last year"].map((title, i, all) => ctx.render("card", { emphasis: "tonal", title: "", body: "", content: split(ctx, [group(ctx, [row(ctx, [text(ctx, "bodyStrong", title), ctx.render("icon", { glyph: "chevronRight", size: "small" })], "xs"), ctx.render("pageIndicator", { count: all.length, current: i + 1 })], "xxs")], [quick(ctx, "close", `Put away: ${title}`)], { glyphEdge: "end" }) })) }),
        split(ctx, [text(ctx, "bodyStrong", "On the shelf")], [since(ctx, state)]),
        shelf(ctx, state),
      ], "xl"),
      floatingBar: lookAndMove(ctx),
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
      floatingBar: pairOver(ctx, "Kestrel Kites", [{ label: "Buy", trailingIcon: "plus" }, { label: "Sell", trailingIcon: "minus" }]),
    }),
  });

  const paid = (ctx, glyph, tone, title, subtitle, amount, waiting) => ({ look: "traderepublic.entry", lines: "two", pressable: true, title, subtitle, leadingSlot: ctx.render("icon", { glyph, tone, size: "large", fill: "solid" }), trailingSlot: text(ctx, "bodyStrong", amount, waiting ? "muted" : "default") });
  defineScreen({
    id: "refTradeRepublicLog",
    title: "In and out",
    summary: "Made for Trade Republic, light. A few facts, then a list of what came in and went out, with what is still to come in grey.",
    render: (ctx) => screen(ctx, {
      content: group(ctx, [
        ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Rainy day jar", subtitle: "For leaks and lost umbrellas" }),
        rows(ctx, [{ title: "Lid", trailingSlot: ctx.render("statusLabel", { tone: "success", label: "Open" }) }, { key: "Kept by", value: "Odile and Sam" }, { key: "Full at", value: "€ 640.00" }, { key: "Drops since May", value: "14" }]),
        section(ctx, "Drops", [rows(ctx, [
          paid(ctx, "seal", "info", "Bottle returns", "Waits for Monday", "+ € 3.75", true),
          paid(ctx, "seal", "info", "Choir evening", "30 April", "+ € 28.50"),
          paid(ctx, "home", "default", "Roof repair", "22 April", "- € 180.00"),
          paid(ctx, "user", "default", "From Aunt Vera", "14 April", "+ € 50.00"),
          paid(ctx, "seal", "info", "Flea market", "31 March", "+ € 41.20"),
        ])], "All"),
      ], "xl"),
    }),
  });

  /* ---------- Look around ---------- */
  /** Nine workshops, sized by worth and coloured by their change, with an arrow that says the same as the colour. A drawing in place of a
      heat map, which the library does not have. The list after it says every name and change to a reader who does not see it. */
  const BLOCKS = [[0, 0, 130, 84, "Kite", 0.4], [132, 0, 124, 84, "Ferry", 0.7], [258, 0, 80, 84, "Wool", 1.6], [0, 86, 130, 84, "Lamp", 0.2], [132, 86, 70, 84, "Oats", -0.9], [204, 86, 68, 36, "Reed", 0.5], [274, 86, 64, 36, "Salt", -2.1], [204, 124, 66, 46, "Bell", -0.3], [272, 124, 66, 46, "Pear", -1.2]];
  const signed = (by) => `${by < 0 ? "-" : "+"}${Math.abs(by)}%`;
  const blocks = (ctx, name) => {
    const up = BLOCKS.filter(([, , , , , by]) => by > 0).length, size = ([, , w, h]) => w * h, most = Math.max(...BLOCKS.map(size)), largest = BLOCKS.filter((x) => size(x) === most).map((x) => x[4]);
    const arrow = (x, y, by) => `<path d="M${x} ${y + (by < 0 ? 0 : 6)}h7l-3.5 ${by < 0 ? 6 : -6}z"/>`;
    const block = ([x, y, w, h, short, by]) => `<g class="${by < 0 ? "down" : "up"}"><rect x="${x}" y="${y}" width="${w}" height="${h}" rx="4"/>${h > 60 ? arrow(x + 6, y + h - 14, by) : arrow(x + w - 12, y + 6, by)}<text x="${x + 6}" y="${y + h - 8}"${h > 60 ? ' dy="-1.3em"' : ""}>${short}</text>${h > 60 ? `<text x="${x + 15}" y="${y + h - 8}">${signed(by)}</text>` : ""}</g>`;
    return `<div class="screen-traderepublic-map"><svg class="screen-traderepublic-blocks" viewBox="0 0 338 170" role="img" aria-label="${name}, a drawing of ${BLOCKS.length} blocks: ${up} up, ${BLOCKS.length - up} down. ${largest.join(" and ")} are the largest. The list after it has every change."><g aria-hidden="true">${BLOCKS.map(block).join("")}</g></svg>`
      + `<ul class="screen-traderepublic-values" aria-label="${name}, changes">${BLOCKS.map(([, , , , short, by]) => `<li>${short}, ${signed(by)}</li>`).join("")}</ul>${text(ctx, "caption", "Drawn by worth. The arrow is the change.", "muted")}</div>`;
  };
  defineScreen({
    id: "refTradeRepublicBrowse",
    title: "Round the harbour",
    summary: "Made for Trade Republic, dark. Three choices, a few indexes, small cards with a line each, a map of blocks, and a search field over the end.",
    render: (ctx) => screen(ctx, {
      content: group(ctx, [
        `<div><i class="screen-traderepublic-grabber" aria-hidden="true"></i>${group(ctx, [ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "Round the harbour", subtitle: "" }), scrolling(ctx, "chips", { selection: "single", selected: [0], layout: "scroll", accessibilityLabel: "What to see", items: ["Harbour", "Hills", "Odd ones"].map((label) => ({ label })) })], "xl")}</div>`,
        carousel(ctx, grown(140), "Indexes", [["Harbour 30", "4,118.20", true, "0.26%"], ["Upland 60", "912.75", false, "0.41%"], ["Isles 12", "2,046.10", true, "0.08%"]].map(([name, value, up, by]) => group(ctx, [text(ctx, "caption", name, "muted"), row(ctx, [text(ctx, "caption", value), change(ctx, up, by)], "xs")], "xs"))),
        section(ctx, "Heard on the pier", [carousel(ctx, grown(108), "Heard on the pier", [["Kestrel", KITE, true, "6.02%"], ["Oddfellow", LOAF, false, "1.37%"], ["Tidewater", WAVE, true, "0.48%"], ["Old Tile", TILE, true, "2.90%"]].map(([name, source, up, by], i) => ctx.render("card", { look: "quiet", emphasis: "plain", title: "", body: "", content: group(ctx, [logo(ctx, source, "mini"), smallLine(ctx, 51 + i, up), text(ctx, "labelSmall", name), change(ctx, up, by)], "none") })))]),
        section(ctx, "Workshops and boats", [blocks(ctx, "Workshops and boats")]),
        section(ctx, "Odd ones", [carousel(ctx, grown(264), "Odd ones", [["Kestrel Kites", KITE, true, "64%", "36%"], ["Oddfellow Bakeries", LOAF, false, "28%", "72%"]].map(([name, source, up, more, less], i) => ctx.render("card", { emphasis: "tonal", title: "", body: "", content: group(ctx, [split(ctx, [logo(ctx, source), text(ctx, "bodyStrong", name)], [smallLine(ctx, 71 + i, up)]), split(ctx, [text(ctx, "caption", "Rain", "muted"), text(ctx, "caption", less)], [text(ctx, "caption", more), text(ctx, "caption", "Sun", "muted")])], "lg") })))]),
      ], "xxl") + ctx.render("bottomFade"),
      floatingBar: ctx.render("searchField", { state: "empty", placeholder: "Try soup", accessibilityLabel: "Search" }) + ctx.render("iconButton", { look: "traderepublic.filter", emphasis: "secondary", glyph: "filter", accessibilityLabel: "Filter" }),
    }),
  });

  /* ---------- The person ---------- */
  defineScreen({
    id: "refTradeRepublicProfile",
    title: "Odile at home",
    summary: "Made for Trade Republic, dark. A name, three small cards in a row, and a short list of odds and ends.",
    render: (ctx) => {
      const small = (label, content) => ctx.render("card", { look: "quiet", emphasis: "plain", title: "", body: "", content: group(ctx, [text(ctx, "bodyStrong", label, "muted"), content], "xs") });
      const service = (glyph, title, subtitle, tone = "default") => ({ look: "traderepublic.entry", lines: "two", tone, toneOf: "whole", title, subtitle, leadingSlot: ctx.render("avatar", { ...(tone === "link" ? { look: "traderepublic.help" } : {}), size: "tiny", content: "icon", glyph, accessibilityLabel: "" }) });
      return screen(ctx, {
        content: group(ctx, [
          notice(ctx),
          pages(ctx, false),
          ctx.render("pageHeader", { eyebrow: "Just you", glyph: "", title: "Odile Marsh", subtitle: "" }),
          carousel(ctx, grown(128), "Yours", [
            small("Rowing with", ctx.render("avatarGroup", { size: "tiny", avatars: [{ initials: "O", name: "Odile" }, { look: "traderepublic.more", content: "icon", glyph: "plus", name: "Add someone" }] })),
            small("Next supper", text(ctx, "bodyStrong", "Pea soup")),
            small("Postcards", ctx.render("avatar", { look: "quiet", size: "tiny", content: "icon", glyph: "mail", accessibilityLabel: "" })),
          ], { heights: "equal", itemHeight: 103 }),
          section(ctx, "In the back room", [rows(ctx, [service("phone", "Harbour desk", "Odd questions welcome", "link"), service("file", "Recipes", "Soup, bread and one cake"), service("folder", "Old maps", "Drawn before the bridge"), service("settings", "Workshop", "Clamps, glue and string")])]),
        ], "xl"),
        floatingBar: lookAndMove(ctx),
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
      const pin = state.pin ?? "27", key = (label) => ctx.render("button", { look: "traderepublic.key", emphasis: "tertiary", width: "fill", label });
      return screen(ctx, {
        placement: "spread",
        content: group(ctx, [
          ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "What opens the jar?", subtitle: "" }),
        ]),
        foot: group(ctx, [
          `<div class="screen-traderepublic-code">${ctx.render("codeInput", { length: "four", kind: "secure", state: pin ? "filled" : "empty", value: pin, accessibilityLabel: "Four digits" })}${ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "Answer the riddle", trailingIcon: "chevronRight" })}</div>`,
          text(ctx, "caption", "", "muted").replace("></span>", `>${ctx.render("link", { before: "Not your jar? ", label: "Pick another" })}</span>`),
          wide(ctx, group(ctx, [DIGITS.slice(0, 3).map(key), DIGITS.slice(3, 6).map(key), DIGITS.slice(6).map(key), ["<span></span>", key("0"), `<div class="screen-traderepublic-back">${ctx.render("iconButton", { emphasis: "tertiary", size: "large", glyph: "arrowLeft", accessibilityLabel: "Take back the last digit" })}</div>`]].map((items) => ctx.render("grid", { columns: "three", items })), "xl")),
          `<div>${ctx.render("iconButton", { look: "traderepublic.foot", emphasis: "secondary", glyph: "chevronLeft", accessibilityLabel: "Back" })}</div>`,
        ], "lg"),
      });
    },
  });
})();
