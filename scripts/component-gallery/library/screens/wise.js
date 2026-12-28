(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, row, text, section, scrolling, split, rows, periodControl, followPeriod, inset, carousel } = screenParts;

  const center = (html) => `<div class="screen-center">${html}</div>`;

  /** The face of an invented payment card: its mark and name, the chip, the holder. */
  const payCard = (ctx) => `<div class="screen-payCard">${split(ctx, [ctx.render("icon", { glyph: "card", size: "large", tone: "inverse" })], [text(ctx, "heading", "Trail", "inverse")])}<div class="screen-chip">${ctx.render("surface", { level: "raised", corner: "xs", content: "" })}</div>${text(ctx, "label", "ROBIN OAKES", "inverse")}</div>`;
  defineScreen({
    id: "refWise",
    title: "Cards",
    summary: "Made for Wise, light. One card, three actions and a Tab Bar.",
    render(ctx) {
      const action = ([glyph, accessibilityLabel]) => ctx.render("iconButton", { emphasis: "primary", label: "below", glyph, accessibilityLabel });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Cards", actions: [ctx.render("fab", { size: "small", label: "extended", glyph: "", labelContent: "Order a card" })] }),
        bottomBar: ctx.render("tabBar", { selected: 0, items: [["home", "Home"], ["card", "Card"], ["user", "Recipients"], ["send", "Payments"]].map(([glyph, label]) => ({ glyph, label })) }),
        content: ctx.stack([
          inset("85%", ctx.render("surface", { level: "inverse", corner: "md", content: payCard(ctx) })),
          center(row(ctx, [text(ctx, "bodyStrong", "Physical card"), text(ctx, "bodyStrong", "•••• 2718")], "lg")),
          inset("90%", ctx.render("grid", { columns: "three", items: [["grid", "Show PIN"], ["card", "Card details"], ["lock", "Freeze card"]].map(action) })),
          section(ctx, "Manage card", [rows(ctx, [{ title: "Manage payment methods", leading: "icon", leadingContent: "settings", trailing: "chevron" }])]),
        ], { gap: "xxl" }),
      });
    },
  });

  /* Two tabs of a money app. */
  const moneyTabs = (ctx, selected) => ctx.render("tabBar", { selected, items: [["home", "Home"], ["card", "Cards"], ["users", "Recipients"], ["transfer", "Payments"]].map(([glyph, label]) => ({ glyph, label })) });
  const small = (ctx, label, emphasis = "secondary", icons = {}) => ctx.render("button", { size: "compact", label, emphasis, ...icons });
  /** The notice removes itself. */
  const dismissed = { Dismiss: () => {} };

  defineScreen({
    id: "refWiseRecipients",
    on: dismissed,
    title: "Recipients",
    summary: "Made for Wise, dark. Labelled buttons in the bar, people, and a notice at the foot.",
    render(ctx) {
      const person = ([title, subtitle, initials]) => ({ title, subtitle, lines: "two", leadingSlot: ctx.render("avatar", { size: "large", initials, accessibilityLabel: title }), trailing: "chevron" });
      return screen(ctx, {
        topBar: ctx.render("topBar", { size: "large", title: "Recipients", leadingContent: small(ctx, "Invite", "secondary", { leadingIcon: "gift" }), actions: [small(ctx, "Add", "primary", { leadingIcon: "plus" }), small(ctx, "Upload", "secondary", { leadingIcon: "focus" })] }),
        bottomBar: moneyTabs(ctx, 2),
        placement: "spread",
        content: column(ctx, [
          `<div class="screen-end">${small(ctx, "Search", "secondary", { leadingIcon: "search" })}</div>`,
          section(ctx, "All accounts", [rows(ctx, [["Mara Pryce", "Card ending in 4410", "MP"], ["Robin Oakes", "robin@example.com", "RO"], ["Tomas Faris", "Card ending in 2087", "TF"], ["Olive Marsh", "Harbour Bank · 5521", "OM"], ["Hugo Varga", "Northern Savings · 3306", "HV"]].map(person))]),
        ]),
        foot: ctx.render("inlineNotice", { tone: "neutral", dismissible: true, media: "sample:5", title: "", body: "Find the friends who already walk with Trail.", action: "link", actionLabel: "Open your contacts" }),
      });
    },
  });

  const HIDDEN = "••••", ACCOUNTS = [["Main account", "€128.40"], ["Savings", "€0.00"]];
  const balance = (ctx, state) => text(ctx, "heading", state.hidden ? HIDDEN : "128.40 EUR");
  const balanceButton = (ctx, state) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", ...(state.hidden ? { glyph: "eye", accessibilityLabel: "Show balance" } : { glyph: "eyeOff", accessibilityLabel: "Hide balance" }) });
  const hideBalance = ({ ctx, el, state, swap }, button) => {
    state.hidden = !state.hidden;
    swap(button.parentElement.querySelector(".ds-text"), balance(ctx, state));
    el.querySelectorAll(".screen-wallet").forEach((card, i) => { card.querySelector(".ds-listItem-title").textContent = state.hidden ? HIDDEN : ACCOUNTS[i][1]; });
    swap(button, balanceButton(ctx, state));
  };
  defineScreen({
    id: "refWiseHome",
    on: { ...dismissed, "Hide balance": hideBalance, "Show balance": hideBalance },
    resume: ({ el }) => el.addEventListener("ds-page", (e) => window.DSLibrary.components.get("pageIndicator").show(el.querySelector(".ds-pageIndicator"), e.detail + 1)),
    title: "Money home",
    summary: "Made for Wise, dark. A warning, a balance, account cards and an offer.",
    render(ctx, view, state = {}) {
      const account = ([name, amount]) => ctx.render("card", { emphasis: "plain", title: "", body: "", content: `<div class="screen-wallet">${split(ctx, [text(ctx, "heading", name)], [ctx.render("icon", { glyph: "chevronRight", size: "small", tone: "muted" })])}${rows(ctx, [{ title: state.hidden ? HIDDEN : amount, leading: "icon", leadingSlot: ctx.render("icon", { glyph: "globe" }), trailing: "chevron" }])}${small(ctx, "Account details", "secondary", { leadingIcon: "bank" })}</div>` });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "", leadingContent: ctx.render("avatar", { size: "medium", initials: "RO", accessibilityLabel: "Robin Oakes", badge: { kind: "dot", tone: "danger" } }), actions: [small(ctx, "Invite friends", "primary"), small(ctx, "Do more", "secondary", { trailingIcon: "plus" })] }),
        bottomBar: moneyTabs(ctx, 0),
        content: column(ctx, [
          ctx.render("inlineNotice", { tone: "danger", emphasis: "solid", title: "Your Trail account is paused.", body: "One detail about you is still open.", action: "button", actionLabel: "Finish setting up" }),
          group(ctx, [text(ctx, "body", "Total balance", "muted"), row(ctx, [balance(ctx, state), balanceButton(ctx, state), ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "chart", accessibilityLabel: "Insights" })])], "xs"),
          scrolling(ctx, "buttonGroup", { layout: "scroll", accessibilityLabel: "Money", buttons: [{ label: "Send" }, ...["Add money", "Request"].map((label) => ({ label, emphasis: "secondary" })), { label: "Upload", emphasis: "secondary", leadingIcon: "focus" }].map((b) => ({ size: "compact", ...b })) }),
          carousel(ctx, "88%", "Accounts", ACCOUNTS.map(account)),
          center(ctx.render("pageIndicator", { count: 2, current: 1 })),
          ctx.render("inlineNotice", { tone: "info", dismissible: true, glyph: "card", title: "Order a Trail card", body: "Pay with the money you keep here." }),
        ]),
      });
    },
  });

  const CURRENCIES = [["Your currencies", [["€", "EUR"], ["£", "GBP"], ["$", "USD"], ["kr", "SEK"]]], ["All currencies", [["Fr", "CHF"], ["Kč", "CZK"], ["¥", "JPY"], ["zł", "PLN"]]]];
  defineScreen({
    id: "refWiseCurrency",
    title: "Choose a currency",
    summary: "Made for Wise, light. A large title, a search field and one choice from a long list.",
    render: (ctx) => screen(ctx, {
      topBar: ctx.render("topBar", { size: "large", title: "Choose a currency", leading: "back", actions: [] }),
      content: column(ctx, [
        ctx.render("searchField", { state: "empty", placeholder: "Search" }),
        ctx.render("picker", { accessibilityLabel: "Currency", value: -1, sections: CURRENCIES.map(([title, list]) => ({ title, options: list.map(([initials, label]) => ({ label, leading: ctx.render("avatar", { size: "large", initials, accessibilityLabel: "" }) })) })) }),
      ]),
    }),
  });

  const INTEREST = { "6 months": [["Jan", 2.1], ["Feb", 1.8], ["Mar", 2.64], ["Apr", 2.9], ["May", 3.12], ["Jun", 3.42]], Year: [["Jul", 0.9], ["Aug", 1.05], ["Sep", 1.2], ["Oct", 1.1], ["Nov", 1.46], ["Dec", 1.7], ["Jan", 2.1], ["Feb", 1.8], ["Mar", 2.64], ["Apr", 2.9], ["May", 3.12], ["Jun", 3.42]] };
  const interest = (ctx, state) => {
    const list = INTEREST[state.period ?? "6 months"], total = list.reduce((n, [, v]) => n + v, 0).toFixed(2);
    return ctx.render("charts", { kind: "bar", height: 160, chosen: list.length - 1, accessibilityLabel: "Interest by month", summary: `${total} EUR in ${list.length} months`, points: list.map(([label, value]) => ({ label, value, text: `${value.toFixed(2)} EUR` })) });
  };
  defineScreen({
    id: "refWiseInterest",
    title: "Interest",
    summary: "Made for Wise, light. An amount over a chart of six months.",
    resume: followPeriod(Object.keys(INTEREST), ({ el, ctx, state, swap }) => swap(el.querySelector(".ds-charts"), interest(ctx, state))),
    render: (ctx, view, state = {}) => screen(ctx, {
      topBar: ctx.render("topBar", { title: "", leading: "back", actions: [{ glyph: "info", label: "About interest" }] }),
      placement: "spread",
      content: column(ctx, [
        group(ctx, [text(ctx, "body", "Interest in June", "muted"), text(ctx, "display", "3.42 EUR"), text(ctx, "body", "0.30 EUR more than in May", "muted")], "xs"),
        interest(ctx, state),
        periodControl(ctx, state, Object.keys(INTEREST)),
        rows(ctx, [["Rate today", "2.14%"], ["Paid out", "Every month"]].map(([key, value]) => ({ key, value }))),
      ]),
      foot: ctx.render("button", { width: "fill", label: "Add money" }),
    }),
  });
})();
