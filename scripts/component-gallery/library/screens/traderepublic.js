(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, group, row, text, section, wide, split, rows, drawing } = screenParts;

  /* ---------- Trade Republic ---------- */
  // Three screens of an investing app: what one owns, one thing one can own, and what came in and went out.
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
  const holding = (ctx, [title, subtitle, source, up, value]) => ({ lines: "two", pressable: true, title, subtitle, leadingSlot: ctx.render("avatar", { size: "small", content: "image", source, initials: "", accessibilityLabel: "" }), trailingSlot: change(ctx, up, value) });

  defineScreen({
    id: "refTradeRepublicHome",
    title: "What you own",
    summary: "Made for Trade Republic, light. A total with its change, a line over a time range, and a list of things owned.",
    on: followRange("Everything you own", 11),
    render: (ctx, view, state = {}) => screen(ctx, {
      content: group(ctx, [
        split(ctx, [text(ctx, "title", "Shelf"), text(ctx, "title", "Purse", "muted")], [ctx.render("avatar", { size: "small", initials: "O", accessibilityLabel: "Your profile" })]),
        ctx.render("statTile", { label: "All shelves", value: "€ 8,412.07", trend: "up", delta: "2.14%" }),
        rangeTabs(ctx, state),
        priceLine(ctx, "Everything you own", 11, state),
        split(ctx, [text(ctx, "bodyStrong", "On the shelf")], [ctx.render("select", { shape: "chip", state: "filled", options: ["This year", "Today"], value: "This year", accessibilityLabel: "Show the change since" })]),
        rows(ctx, [["Kestrel Kites", "€ 2,310.40", KITE, true, "6.02%"], ["Oddfellow Bakeries", "€ 1,874.15", LOAF, false, "1.37%"], ["Tidewater Ferries", "€ 1,102.90", WAVE, true, "0.48%"], ["Hundred Small Shops", "€ 3,124.62", TILE, true, "3.75%"]].map((x) => holding(ctx, x))),
      ], "xl"),
      floating: pairOver(ctx, "What to do", [{ label: "Look around", trailingIcon: "search" }, { label: "Move", trailingIcon: "chevronsUpDown" }]),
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
})();
