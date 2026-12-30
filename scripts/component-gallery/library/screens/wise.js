(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, scrolling, split, rows, periodControl, followPeriod, inset, carousel, wide, drawing } = screenParts;

  const center = (html) => `<div class="screen-center">${html}</div>`;

  /** The face of an invented payment card: its mark and name, the chip, the holder. */
  const payCard = (ctx) => `<div class="screen-payCard">${split(ctx, [ctx.render("icon", { glyph: "card", size: "large", tone: "inverse" })], [text(ctx, "heading", "Trail", "inverse")])}<div class="screen-chip">${ctx.render("surface", { level: "raised", corner: "xs", content: "" })}</div>${text(ctx, "label", "ROBIN OAKES", "inverse")}</div>`;
  defineScreen({
    id: "refWise",
    title: "Wallet",
    summary: "Made for Wise, light. One card, three actions and a Tab Bar.",
    render(ctx) {
      const action = ([glyph, accessibilityLabel]) => ctx.render("iconButton", { emphasis: "primary", label: "below", glyph, accessibilityLabel });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Wallet", actions: [ctx.render("fab", { size: "small", label: "extended", glyph: "", labelContent: "Add a card" })] }),
        bottomBar: ctx.render("tabBar", { selected: 0, items: [["home", "Today"], ["card", "Wallet"], ["user", "People"], ["send", "In & out"]].map(([glyph, label]) => ({ glyph, label })) }),
        content: ctx.stack([
          inset("85%", ctx.render("surface", { level: "inverse", corner: "md", content: payCard(ctx) })),
          center(row(ctx, [text(ctx, "bodyStrong", "Plastic card"), text(ctx, "bodyStrong", "•••• 2718")], "lg")),
          inset("90%", ctx.render("grid", { columns: "three", items: [["grid", "See code"], ["card", "Card number"], ["lock", "Pause"]].map(action) })),
          section(ctx, "Look after it", [rows(ctx, [{ title: "Where it may be used", leading: "icon", leadingContent: "settings", trailing: "chevron" }])]),
        ], { gap: "xxl" }),
      });
    },
  });

  /* Two tabs of a money app. */
  const moneyTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Today"], ["card", "Wallet"], ["users", "People"], ["transfer", "In & out"]].map(([glyph, label]) => ({ glyph, label })) });
  const small = (ctx, label, emphasis = "secondary", icons = {}) => ctx.render("button", { size: "compact", label, emphasis, ...icons });
  /** The notice removes itself. */
  const dismissed = { Dismiss: () => {} };

  defineScreen({
    id: "refWiseRecipients",
    on: dismissed,
    title: "People",
    summary: "Made for Wise, dark. Labelled buttons in the bar, people, and a notice at the foot.",
    render(ctx) {
      const person = ([title, subtitle, initials]) => ({ title, subtitle, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", initials, accessibilityLabel: title }), trailing: "chevron" });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "People", leadingContent: small(ctx, "Gifts", "secondary", { leadingIcon: "gift" }), actions: [small(ctx, "New", "primary", { leadingIcon: "plus" }), small(ctx, "Scan in", "secondary", { leadingIcon: "focus" })] }),
        bottomBar: moneyTabs(ctx, 2),
        placement: "spread",
        content: column(ctx, [
          `<div class="screen-end">${small(ctx, "Search", "secondary", { leadingIcon: "search" })}</div>`,
          section(ctx, "Everyone here", [rows(ctx, [["Mara Pryce", "Blue card, no. 4410", "MP"], ["Robin Oakes", "robin@example.com", "RO"], ["Tomas Faris", "Blue card, no. 2087", "TF"], ["Olive Marsh", "Harbour Bank · 5521", "OM"], ["Hugo Varga", "Northern Savings · 3306", "HV"]].map(person))]),
        ]),
        foot: ctx.render("inlineNotice", { tone: "neutral", dismissible: true, media: "sample:5", title: "", body: "Find the friends who already walk with Trail.", action: "link", actionLabel: "Open your contacts" }),
      });
    },
  });

  const HIDDEN = "••••", ACCOUNTS = [["Trip money", "€128.40"], ["Savings", "€9.50"]];
  const balance = (ctx, state) => text(ctx, "heading", state.hidden ? HIDDEN : "128.40 EUR");
  const balanceButton = (ctx, state) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", ...(state.hidden ? { glyph: "eye", accessibilityLabel: "Show the sum" } : { glyph: "eyeOff", accessibilityLabel: "Hide the sum" }) });
  const hideBalance = ({ ctx, el, state, swap }, button) => {
    state.hidden = !state.hidden;
    swap(button.parentElement.querySelector(".ds-text"), balance(ctx, state));
    el.querySelectorAll(".screen-wallet").forEach((card, i) => { card.querySelector(".ds-listItem-title").textContent = state.hidden ? HIDDEN : ACCOUNTS[i][1]; });
    swap(button, balanceButton(ctx, state));
  };
  defineScreen({
    id: "refWiseHome",
    on: { ...dismissed, "Hide the sum": hideBalance, "Show the sum": hideBalance },
    resume: ({ el }) => el.addEventListener("ds-page", (e) => window.DSLibrary.components.get("pageIndicator").show(el.querySelector(".ds-pageIndicator"), e.detail + 1)),
    title: "Money home",
    summary: "Made for Wise, dark. A warning, a balance, account cards and an offer.",
    render(ctx, view, state = {}) {
      const account = ([name, amount]) => ctx.render("card", { emphasis: "plain", title: "", body: "", content: `<div class="screen-wallet">${split(ctx, [text(ctx, "heading", name)], [ctx.render("icon", { glyph: "chevronRight", size: "small", tone: "muted" })])}${rows(ctx, [{ title: state.hidden ? HIDDEN : amount, leading: "icon", leadingSlot: ctx.render("icon", { glyph: "globe", size: "small" }), trailing: "chevron" }])}${small(ctx, "Bank numbers", "secondary", { leadingIcon: "bank" })}</div>` });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "", leadingContent: ctx.render("avatar", { size: "medium", initials: "RO", accessibilityLabel: "Robin Oakes", badge: { kind: "dot", tone: "danger" } }), actions: [small(ctx, "Invite friends", "primary"), small(ctx, "New", "secondary", { trailingIcon: "plus" })] }),
        bottomBar: moneyTabs(ctx, 0),
        content: column(ctx, [
          ctx.render("inlineNotice", { tone: "danger", emphasis: "solid", title: "Your Trail account is paused.", body: "One detail about you is still open.", action: "button", actionLabel: "Finish setting up" }),
          group(ctx, [text(ctx, "body", "All together", "muted"), row(ctx, [balance(ctx, state), balanceButton(ctx, state), ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "chart", accessibilityLabel: "Trends" })])], "xs"),
          scrolling(ctx, "buttonGroup", { layout: "scroll", accessibilityLabel: "Move money", buttons: [{ label: "Pay" }, ...["Top it up", "Collect"].map((label) => ({ label, emphasis: "secondary" })), { label: "Scan in", emphasis: "secondary", leadingIcon: "focus" }].map((b) => ({ size: "compact", ...b })) }),
          carousel(ctx, "88%", "Accounts", ACCOUNTS.map(account)),
          center(ctx.render("pageIndicator", { count: 2, current: 1 })),
          ctx.render("inlineNotice", { tone: "info", dismissible: true, glyph: "card", title: "Carry a Trail card", body: "Pay with the money you keep here." }),
        ]),
      });
    },
  });

  const CURRENCIES = [["Ones you carry", [["€", "EUR"], ["£", "GBP"], ["$", "USD"], ["kr", "SEK"]]], ["All the others", [["Fr", "CHF"], ["Kč", "CZK"], ["¥", "JPY"], ["zł", "PLN"]]]];
  defineScreen({
    id: "refWiseCurrency",
    title: "Pick your money",
    summary: "Made for Wise, light. A large title, a search field and one choice from a long list.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { size: "large", title: "Pick your money", leading: "back", actions: [] }),
      content: column(ctx, [
        ctx.render("searchField", { state: "empty", placeholder: "Search" }),
        ctx.render("picker", { accessibilityLabel: "Kind of money", value: -1, sections: CURRENCIES.map(([title, list]) => ({ title, options: list.map(([initials, label]) => ({ label, leading: ctx.render("avatar", { size: "large", initials, accessibilityLabel: "" }) })) })) }),
      ]),
    }),
  });

  const INTEREST = { "6 months": [["Jan", 2.1], ["Feb", 1.8], ["Mar", 2.64], ["Apr", 2.9], ["May", 3.12], ["Jun", 3.42]], Year: [["Jul", 0.9], ["Aug", 1.05], ["Sep", 1.2], ["Oct", 1.1], ["Nov", 1.46], ["Dec", 1.7], ["Jan", 2.1], ["Feb", 1.8], ["Mar", 2.64], ["Apr", 2.9], ["May", 3.12], ["Jun", 3.42]] };
  const interest = (ctx, state) => {
    const list = INTEREST[state.period ?? "6 months"], total = list.reduce((n, [, v]) => n + v, 0).toFixed(2);
    return ctx.render("charts", { kind: "bar", height: 160, chosen: list.length - 1, accessibilityLabel: "Growth by month", summary: `${total} EUR in ${list.length} months`, points: list.map(([label, value]) => ({ label, value, text: `${value.toFixed(2)} EUR` })) });
  };
  defineScreen({
    id: "refWiseInterest",
    title: "Growth",
    summary: "Made for Wise, light. An amount over a chart of six months.",
    resume: followPeriod(Object.keys(INTEREST), ({ el, ctx, state, swap }) => swap(el.querySelector(".ds-charts"), interest(ctx, state))),
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leading: "back", actions: [{ glyph: "info", label: "About growth" }] }),
      placement: "spread",
      content: column(ctx, [
        group(ctx, [text(ctx, "body", "Growth in June", "muted"), text(ctx, "figure", "3.42 EUR"), text(ctx, "body", "0.30 EUR more than in May", "muted")], "xs"),
        interest(ctx, state),
        periodControl(ctx, state, Object.keys(INTEREST)),
        rows(ctx, [["Rate today", "2.14%"], ["Paid out", "Every month"]].map(([key, value]) => ({ key, value }))),
      ]),
      foot: ctx.render("button", { width: "fill", label: "Top it up" }),
    }),
  });

  /* ---------- Five more pages of the money app ---------- */
  /** Centred, with what a stack in it holds. */
  const middle = (html) => `<div class="screen-wise-middle">${html}</div>`;
  const features = (ctx, list) => ctx.stack(list.map(([glyph, title, body = ""]) => ctx.render("featureItem", { glyph, title, body })), { gap: "xl" });
  const answer = (ctx, title, items) => ctx.stack([ctx.render("sectionHeader", { title }), ...items], { gap: "xl" });
  /** A row in a dashed card of its own. */
  const offer = (ctx) => ([glyph, title, subtitle]) => ctx.render("card", { look: "quiet", emphasis: "plain", title: "", body: "", content: ctx.render("listItem", { look: "wise.offer", lines: "three", title, subtitle, trailing: "chevron", leadingSlot: ctx.withSettings("avatar", { fill: "outline" }).render("avatar", { size: "large", content: "icon", glyph, accessibilityLabel: "", badge: { kind: "glyph", glyph: "plus", tone: "accent", accessibilityLabel: "Not joined" }, badgePlace: "bottom" }) }) });
  /** Words and buttons over a picture take the dark colours, whatever the mode. */
  /** The page itself as a panel with round corners, over the end of what is before it. Bottom Sheet always covers a whole screen. */
  const rising = (ctx, content) => `<div class="screen-wise-rise">${content}</div>`;

  defineScreen({
    id: "refWisePayments",
    title: "Chip in",
    summary: "Made for Wise, dark. A large title, three chips and a card for each thing to set up.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { size: "large", title: "Chip in", actions: [] }),
      bottomBar: moneyTabs(ctx, 3),
      content: column(ctx, [
        `<div class="screen-wise-higher">${ctx.render("chips", { look: "wise.ways", selection: "single", layout: "wrap", selected: [0], accessibilityLabel: "How often", items: ["Weekly", "Now and then", "Once"].map((label) => ({ label })) })}</div>`,
        ...[["users", "Picnic pot", "Everyone who walked puts in the same for bread and cheese."], ["coins", "Saturday coins", "A little something for the children, every week."], ["music", "Choir box", "Five euros aside after each rehearsal."], ["banknote", "Mooring", "Settle with the harbour when the boat is in."], ["sun", "Lantern club", "Stay a member from one autumn to the next."], ["gift", "Surprises", "Hidden from the others until the day."]].map(offer(ctx)),
      ]),
    }),
  });

  defineScreen({
    id: "refWiseConsent",
    title: "Ask before counting",
    summary: "Made for Wise, dark. A question, what each answer means, and two answers.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", actions: [] }),
      content: ctx.stack([ctx.stack([
        ctx.render("pageHeader", { eyebrow: "", glyph: "", title: "May we count your steps on the coast path from now on, day and night?", subtitle: "Steps tell us which stretch wears out first. We add them up once a week and never look at who walked, or at what hour they did." }),
        ctx.stack([
          answer(ctx, "With your steps", [features(ctx, [["map", "Holes are filled sooner", "The crew goes where most feet have been, often before the rain does. You can stop counting on any day."]])]),
          answer(ctx, "Without them", [features(ctx, [["calendar", "We look twice a year", "Someone walks the whole path in spring and in autumn, with a notebook, and may miss a hole or two."]])]),
        ], { gap: "xl" }),
      ], { gap: "lg" }), ctx.stack([
        `<div class="screen-wise-note">${middle(ctx.render("link", { before: "The long answer is in the ", label: "path notes", after: "." }))}</div>`,
        ctx.stack([ctx.render("button", { width: "fill", label: "Count mine" }), ctx.render("button", { width: "fill", label: "Rather not", emphasis: "tertiary", look: "accent" })], { gap: "lg" }),
      ], { gap: "xl" })], { gap: "xl" }),
    }),
  });

  /** Three paper lanterns over the water. */
  const LANTERNS = drawing(200, 150, '<path d="M38 128q15.5-10 31 0t31 0 31 0 31 0v12H38z" fill="#4b7fa6"/><path d="M48 138q13-7 26 0t26 0 26 0 26 0v8H48z" fill="#2f5f86"/><g><path d="M92 8h16l3 8H89z" fill="#8c4a1f"/><path d="M88 16h24l5 14-5 14H88l-5-14z" fill="#f2a65a"/><path d="M96 16h8v28h-8z" fill="#ffd89a"/></g><g><path d="M54 40h20l3 9H51z" fill="#5b2f66"/><path d="M50 49h28l6 17-6 17H50l-6-17z" fill="#b56ac4"/><path d="M59 49h10v34H59z" fill="#e3b4ea"/></g><g><path d="M108 58h30l4 12h-38z" fill="#8c2f39"/><path d="M103 70h40l9 25-9 25h-40l-9-25z" fill="#ec6a52"/><path d="M116 70h14v50h-14z" fill="#ffc2a8"/></g>');
  defineScreen({
    id: "refWiseIntro",
    title: "Before the first lantern",
    summary: "Made for Wise, dark. A drawing, a loud title, four steps and one button that stays in place.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leading: "back", leadingAction: { emphasis: "secondary", look: "accent" }, actions: [] }),
      bottomBar: ctx.withSettings("toolbar", { fill: "surface" }).render("toolbar", { accessibilityLabel: "Begin", content: ctx.render("buttonGroup", { distribution: "fill", accessibilityLabel: "Begin", buttons: [{ label: "Fold one" }] }) }),
      content: ctx.stack([
        `<div class="screen-wise-drawing" data-small>${ctx.render("image", { source: LANTERNS, ratio: "wide", fit: "contain", accessibilityLabel: "Three paper lanterns over the water" })}</div>`,
        ctx.stack([middle(text(ctx, "display", "Light up the old quay tonight")),
        features(ctx, [["palette", "Pick a colour that your whole street can agree on"], ["edit", "Write a wish inside with a soft pencil, in any language, as long as it fits on two short lines"], ["pin", "Hang it by the water before eight"], ["camera", "Find it again the next day in the pictures of the morning"]])], { gap: "xxl" }),
      ], { gap: "xl" }),
    }),
  });

  defineScreen({
    id: "refWiseGuide",
    on: { Back: (screen) => screen.leave() },
    title: "Three days away",
    summary: "Made for Wise, dark. A picture with a title on it, and the page rising over its foot with an amount, three actions and advice.",
    render(ctx) {
      const action = ([glyph, accessibilityLabel, emphasis = "secondary"]) => ctx.render("iconButton", { emphasis, look: emphasis === "secondary" ? "wise.soft" : "", label: "below", glyph, accessibilityLabel });
      return screen(ctx, {
        content: ctx.stack([
          ctx.stack([ctx.render("mediaHeader", { leading: "back", title: "Heron Isle", subtitle: "Three days on", avatar: { size: "xl", content: "image", source: "sample:5", initials: "", accessibilityLabel: "" }, picture: ctx.render("image", { source: "sample:2", ratio: "free", accessibilityLabel: "The island at dusk" }) }), middle(group(ctx, [
            ctx.render("select", { shape: "chip", state: "filled", value: "Walking money", leading: ctx.render("avatar", { content: "image", source: "sample:4", initials: "", accessibilityLabel: "" }), options: ["Walking money", "Boat fund"], accessibilityLabel: "Pay from" }),
            middle(group(ctx, [
              row(ctx, [text(ctx, "body", "Left for the trip", "muted"), ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "help", accessibilityLabel: "About this amount" })], "none"),
              text(ctx, "figure", "64 EUR"),
            ], "xs")),
          ]))], { gap: "none" }),
          ctx.stack([ctx.render("grid", { columns: "three", items: [["pin", "Huts near by"], ["plus", "Put some in", "primary"], ["users", "Share a bill"]].map(action) }), ctx.render("divider", { look: "strong" })], { gap: "xl" }),
          ctx.stack([features(ctx, [["moon", "Pack a torch", "The north path has no lamps, and it is dark by six."]]),
          group(ctx, [...[features(ctx, [["clock", "The last boat leaves at nine, from the pier by the old lighthouse", "It does not wait. Whoever misses it gets soup and a bunk from the harbour master."]])], ctx.render("link", { placement: "standalone", label: "See every sailing" })])], { gap: "xl" }),
        ], { gap: "xxl" }),
      });
    },
  });

  /** A small sail, for the coins that go towards it. */
  const SAIL = drawing(60, 60, '<path d="M29 8v36H10z" fill="#f2a65a"/><path d="M33 14v30h16z" fill="#ec6a52"/><path d="M8 47h44q-4 8-12 8H20q-8 0-12-8z" fill="#b56ac4"/>');
  defineScreen({
    id: "refWiseAccount",
    title: "Boat fund",
    summary: "Made for Wise, dark. A card tucked behind the page, one large amount, cards under it and a dock of four actions.",
    render(ctx) {
      const box = (title, items, gap = "lg", look = "") => ctx.render("card", { look, emphasis: "plain", title: "", body: "", content: group(ctx, [text(ctx, "overline", title, "muted"), ...items], gap) });
      const disc = (glyph) => ctx.render("avatar", { size: "small", content: "icon", glyph, accessibilityLabel: "" });
      const habit = ([leadingContent, title, subtitle]) => ctx.render("listItem", { look: "wise.habit", lines: "three", leadingSlot: disc(leadingContent), title, subtitle, trailing: "chevron" });
      const behind = ctx.mode === "dark" ? "raised" : "sunken"; // In light the raised and the base surface can be the page's own white, and the card would not be seen.
      return screen(ctx, {
        wash: ctx.colors.surfaceRaised,
        topBar: ctx.render("topBar", { title: "", leading: "back", leadingAction: { emphasis: "secondary", look: "accent" }, actions: [small(ctx, "Pocket", "primary", { trailingIcon: "plus" })] }),
        floatingCenter: ctx.render("floatingDock", { accessibilityLabel: "Boat fund", actions: [["plus", "Put in"], ["lock", "Lock up"], ["users", "Split it"], ["chart", "Look back"]].map(([glyph, label]) => ({ glyph, label })) }),
        content: wide(ctx, `<div class="screen-wise-behind">${ctx.render("surface", { level: behind, pressable: true, content: middle(row(ctx, [text(ctx, "overline", "Share the key"), ctx.render("icon", { glyph: "plusCircle", size: "small" })])) })}</div>${rising(ctx, column(ctx, [
          middle(group(ctx, [group(ctx, [
            row(ctx, [ctx.render("avatar", { size: "tiny", initials: "B", accessibilityLabel: "" }), text(ctx, "overline", "Boat fund")], "xs"),
            text(ctx, "displayLarge", "312.50 EUR"),
          ]), small(ctx, "Three savers", "secondary", { look: "wise.fine", leadingIcon: "users" })], "lg")),
          group(ctx, [ctx.render("card", { look: "wise.tip", emphasis: "plain", title: "", body: "", content: ctx.render("listItem", { look: "wise.offer", lines: "three", title: "A sail from small change", subtitle: "Round up every coffee and keep the rest here.", leadingSlot: `<div class="screen-wise-drawing">${ctx.render("image", { source: SAIL, ratio: "square", fit: "contain", accessibilityLabel: "" })}</div>` }) }),
          text(ctx, "micro", "Nothing is rounded up on Sundays, or while the boat is out. Stop whenever you like.", "muted")]),
          box("This month", [row(ctx, [disc("clock"), text(ctx, "bodyStrong", "The boat is still ashore")], "lg")], "xl", "quiet"),
          box("Habits", [group(ctx, [["calendarClock", "Friday five", "Five euros come here at the end of every week."], ["moon", "Winter rest", "No saving while the boat is out of the water."], ["target", "New mast", "Tells you when half of it is paid."]].map(habit), "none")]),
        ]))}`),
      });
    },
  });
})();
