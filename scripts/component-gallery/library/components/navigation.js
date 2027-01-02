// Navigation. Recipe: ../README.md
(() => {
  const { define, esc, parts, components, focus: { controls } } = window.DSLibrary;
  const { uid, optional, frame, rove, meet, foldTitle } = parts;

  /** The colour role behind the words of a bar's `fill`, and what turns `primary` as the ink of its selected item into one that can be read. */
  const BAR_FILL = { surface: "surface", bg: "bg", bgSubtle: "bgSubtle", fade: "bgSubtle" };
  const barInk = (ctx, s) => ctx.primaryInk(s.selectedColor, 4.5, [BAR_FILL[s.fill]], { neutral: s.indicator === "pill" });

  /** An action with a look that the style has is drawn as that look and its own emphasis say, and not as the bar's actions are. */
  const ownLook = (ctx, a) => !!a.look && ctx.hasLook("iconButton", a.look);
  const iconButton = (ctx, a, emphasis = "tertiary", more = {}) => ctx.render("iconButton", { ...more, emphasis: a.emphasis ?? emphasis, size: ctx.settings("topBar").actionFill === "own" && more.bar ? "regular" : "compact", glyph: a.glyph, accessibilityLabel: a.label, look: a.look, badge: a.badge === true ? { kind: "dot" } : a.badge, badgePlace: a.badgePlace ?? "top", state: a.state ?? (a.disabled ? "disabled" : "enabled") });
  /** A bar action: a button, with `badge` as Badge props or `true` for a dot, or ready HTML. */
  const barAction = (ctx, a) => (typeof a === "string" ? a : iconButton(ctx, a, ctx.settings("topBar").actionFill === "own" ? "secondary" : "tertiary", { bar: true }));
  /** The actions of a bar. Joined, every icon button that is not `primary` shares one capsule, where the first of them stood; a single one stays a circle. */
  const barActions = (ctx, actions, joined) => {
    const shares = (a) => (typeof a === "string" ? a.includes("ds-iconButton") && !a.includes('data-emphasis="primary"') && !a.includes(" data-look=") : a.emphasis !== "primary" && !ownLook(ctx, a));
    const shared = joined ? actions.filter(shares) : [];
    if (shared.length < 2) return actions.map((a) => barAction(ctx, a)).join("");
    const capsule = `<div class="ds-topBar-group">${shared.map((a) => barAction(ctx, a)).join("")}</div>`;
    return actions.map((a) => (a === shared[0] ? capsule : shared.includes(a) ? "" : barAction(ctx, a))).join("");
  };
  /** Icon Buttons drawn as the actions of a Top Bar of the style, for the head of a sheet. Never glass. A `close` one closes what it is in. */
  parts.headActions = (ctx, actions, place) => {
    const s = ctx.settings("topBar"), html = barActions(ctx, actions, s.actionFill === "tonal" && s.actionGroup === "joined");
    return `<div class="ds-topBar ds-topBar-loose" data-place="${place}" data-set-action-fill="${s.actionFill}" data-set-action-glyph="${s.actionGlyph}" data-set-action-group="${s.actionGroup}"><div class="ds-topBar-side"${place === "end" ? " data-end" : ""}>${html}</div></div>`;
  };
  /** Which item is current, and what the specimen's state does: it shows on the second item. */
  const itemState = (p, i) => ({ current: (p.selected ?? (p.state === "selected" ? 1 : 0)) === i, state: i === 1 && ["pressed", "disabled"].includes(p.state) ? p.state : "enabled" });
  /** The container itself is never pressed or disabled; its items are. */
  const container = (p) => ({ ...p, state: "enabled" });
  const itemAttrs = (state) => ` data-state="${state}"${state === "disabled" ? ' aria-disabled="true"' : ""}`;

  /** Whether the selection may move to `item`. A page that shows the same place whatever is tapped cancels it. */
  const asked = (item) => item.dispatchEvent(new CustomEvent("ds-select", { bubbles: true, cancelable: true }));

  /* ---------- Top Bar ---------- */
  /** How much of a collapsed large title must be readable for it to show at all. */
  const READABLE = 12;
  /** The width a Search Field in the bar needs before a Button may keep its label. */
  const SEARCHABLE = 160;
  /** The least width of a small title: all of it, or its start and the ellipsis. */
  const readableWidth = (title) => {
    const probe = title.cloneNode(), letters = [...title.textContent];
    probe.removeAttribute("role");
    probe.style.cssText = "position:absolute;visibility:hidden;inline-size:max-content;overflow:visible";
    title.after(probe);
    const width = (words) => { probe.textContent = words; return probe.getBoundingClientRect().width; };
    const needed = Math.min(width(letters.join("")), width(`${letters.slice(0, READABLE).join("")}…`));
    probe.remove();
    return needed;
  };
  /** Whether the small title of `bar` shows whole, or cut short with enough of it left. */
  const readable = (bar) => {
    const title = bar.querySelector(".ds-topBar-small > [role=heading]");
    return !title || Boolean(title.querySelector(".ds-topBar-status")) || readableWidth(title) <= title.getBoundingClientRect().width + 0.5;
  };
  /** Drops the labels of `bar`'s Buttons, from the end and `primary` last, until its buttons fit on one line, with a readable title between them at the regular size, or a usable Search Field. */
  const fitButtons = (bar) => {
    const row = bar.querySelector(".ds-topBar-row"), sides = [...row.querySelectorAll(":scope > .ds-topBar-side")], buttons = [...row.querySelectorAll(".ds-button")];
    const width = (side) => { const { marginInlineStart, marginInlineEnd } = getComputedStyle(side); return side.childElementCount ? side.offsetWidth + (Math.max(0, parseFloat(marginInlineStart) || 0) + Math.max(0, parseFloat(marginInlineEnd) || 0)) : 0; };
    const step = parseFloat(getComputedStyle(bar).getPropertyValue("--ds-space-sm")), box = row.querySelector(".ds-topBar-title"), title = bar.dataset.size === "regular" && box.querySelector(":scope > [role=heading]"), search = box.matches(".ds-topBar-search");
    const dot = title && title.querySelector(".ds-topBar-status > i") ? step * 2 : 0, { paddingInlineStart, paddingInlineEnd } = getComputedStyle(box);
    const room = title || search ? Math.ceil((search ? SEARCHABLE : readableWidth(title) + dot) + parseFloat(paddingInlineStart) + parseFloat(paddingInlineEnd)) : 0;
    const fits = () => { const [a, b] = sides.map(width); return a + (room || (a && b ? step : 0)) + b <= row.clientWidth; };
    for (const x of buttons) x.removeAttribute("data-no-label");
    bar.toggleAttribute("data-measuring", true);
    const givesWay = buttons.filter((x) => x.querySelector(".ds-glyph")).reverse().sort((a, b) => (a.dataset.emphasis === "primary") - (b.dataset.emphasis === "primary"));
    for (const x of givesWay) { if (fits()) break; x.toggleAttribute("data-no-label", true); }
    bar.removeAttribute("data-measuring");
    // A Button that still has its label goes on a line of its own before the title gets less than that. Beside circles only, the title takes what is left.
    box.style.setProperty("--readable", buttons.every((x) => x.hasAttribute("data-no-label")) ? "0px" : `${room}px`);
  };
  const LEADING = { back: ["arrowLeft", "Back"], close: ["close", "Close"], menu: ["menu", "Menu"] };
  define({
    id: "topBar",
    sample: { title: "Weekend trip", actions: [{ glyph: "search", label: "Search" }, { glyph: "more", label: "More" }] },
    wide: (p) => !p.live,
    extra: [
      { title: "below", items: [
        { label: "Chips under a search field", make: (ctx) => ({ leading: "back", actions: [], search: { state: "empty" }, below: ctx.render("chips", { layout: "scroll", accessibilityLabel: "Kinds of place", items: ["Harbours", "Lighthouses", "Beaches", "Markets", "Viewpoints", "Gardens"].map((label) => ({ label })) }) }) },
        { label: "large", make: (ctx) => ({ size: "large", below: ctx.render("text", { role: "caption", tone: "muted", text: "Saved on this phone" }) }) },
      ] },
      { title: "subtitle", items: [{ label: "with a back button", props: { subtitle: "Three stops", leading: "back" } }, { label: "a long title", props: { title: "A very long title that cannot fit on one line of a phone", leading: "close" } }] },
      { title: "titleAction, and slots in the subtitle's line", items: [
        { label: "titleAction", props: { leading: "back", titleAction: true, subtitle: "Three stops" } },
        ...["shown", "hidden"].map((divider) => ({ label: `divider: ${divider}`, props: { leading: "back", state: "scrolled", divider } })),
        ...[["both slots", "Three stops"], ["a long subtitle", "Three stops along the northern coast and one more on the way home"], ["no subtitle", ""]].map(([label, subtitle]) => ({ label, make: (ctx) => ({ leading: "back", subtitle, accessibilityLabel: "Weekend trip, Three stops, Ready", subtitleLeading: ctx.icon("pin", "small"), subtitleTrailing: ctx.render("statusLabel", { tone: "success", label: "Ready" }) }) })),
        { label: "no button before the title", props: { titleAction: true } },
        ...[false, true].map((titleOpen) => ({ label: `titleOpen: ${titleOpen}`, props: { titleAction: true, titleOpen } })),
      ] },
      { title: "titleContent", items: [
        { label: "a picture beside a name", make: (ctx) => ({ leading: "back", titleContent: ctx.stack([ctx.render("avatar", { initials: "WT", size: "small" }), ctx.render("text", { role: "label", text: "Weekend trip" })], { axis: "row", gap: "sm" }) }) },
        { label: "no button before it", make: (ctx) => ({ titleContent: ctx.render("text", { role: "label", text: "Weekend trip" }) }) },
      ] },
      { title: "the subtitle above, small and centred", items: [{ label: "", props: { title: "Rainy Kitchen", subtitle: "Side two", leading: "back" }, settings: { subtitlePlace: "above", titleAlign: "center", titleText: "label", subtitleText: "labelSmall" } }] },
      { title: "one action with a look", items: [{ label: "onPicture, where the style has it", props: { leading: "back", actions: [{ glyph: "search", label: "Search" }, { glyph: "share", label: "Share" }, { glyph: "more", label: "More", emphasis: "secondary", look: "onPicture" }] }, settings: { actionFill: "tonal" } }] },
      { title: "status", items: ["neutral", "success", "warning", "danger", "working"].map((status) => ({ label: status, props: { status, title: { neutral: "Paused", success: "Ready", warning: "Needs input", danger: "Failed", working: "Working" }[status] } })) },
      { title: "labelled Buttons", items: [
        { label: "both ends", make: (ctx) => ({ title: "", leadingContent: ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "gift", label: "Give" }), actions: [ctx.render("button", { size: "compact", leadingIcon: "plus", label: "New" }), { glyph: "more", label: "More" }] }) },
        { label: "a long title", make: (ctx) => ({ title: "Walks along the northern coast", leading: "back", actions: [ctx.render("button", { size: "compact", leadingIcon: "plus", label: "New" }), ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "share", label: "Share" })] }) },
        { label: "large", make: (ctx) => ({ size: "large", title: "People", leadingContent: ctx.render("avatar", { initials: "MO", badge: { kind: "dot" } }), actions: [ctx.render("button", { size: "compact", label: "Say hello" })] }) },
        { label: "large, scrolled, no room for the title", make: (ctx) => ({ size: "large", state: "scrolled", title: "Neighbourhood walks", leadingContent: ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "gift", label: "Give" }), actions: [ctx.render("button", { size: "compact", leadingIcon: "plus", label: "New" }), ctx.render("button", { size: "compact", emphasis: "secondary", label: "Scan" })] }) },
      ] },
      { title: "search", items: [
        { label: "search", props: { leading: "back", actions: [], search: { state: "empty" } } },
        { label: "search, quiet, no icon, with a value", props: { leading: "back", actions: [], search: { tone: "quiet", icon: "none", state: "filled" } } },
        { label: "search with an action", make: (ctx) => ({ leading: "back", search: { state: "empty" }, actions: [ctx.render("button", { size: "compact", emphasis: "secondary", leadingIcon: "filter", label: "Filter" })] }) },
      ] },
      { title: "scroll it", items: [{ label: "regular", props: { live: true, leading: "back" } }, { label: "large", props: { live: true, size: "large", subtitle: "Three stops" } }] },
    ],
    compare: [{ leading: "back", state: "scrolled" }, { size: "large", leading: "menu", subtitle: "Three stops" }],
    settings: [{ key: "ruleReach", alike: "iOS only" }, { key: "windowControls", alike: "iPadOS only" }, { key: "ruleColor", props: { state: "scrolled" }, with: { rule: "hairline" } }, 
      { key: "actionFill", props: { leading: "back", actions: [{ glyph: "bell", label: "Alerts", badge: true }, { glyph: "plus", label: "Add", emphasis: "primary" }] } },
      ...["separate", "joined"].map((actionGroup) => ({ key: "actionStroke", note: actionGroup === "joined" ? "joined" : "", values: ["none", "hairline", "thick"], props: { leading: "back" }, with: { actionFill: "tonal", actionGroup } })),
      { key: "actionSize", values: ["controlSm", "controlMd", "touch"], props: { leading: "back" }, with: { actionFill: "tonal", actionGroup: "separate" } },
      { key: "actionSize", note: "joined", values: ["controlSm", "controlMd", "touch"], props: { leading: "back" }, with: { actionFill: "tonal", actionGroup: "joined" } },
      { key: "actionGlyph", props: { leading: "back" }, with: { actionFill: "tonal" } },
      { key: "actionGlyph", note: "ghost", props: { leading: "back" }, with: { actionFill: "ghost" } },
      { key: "actionGroup", props: { leading: "back" }, with: { actionFill: "tonal" } },
      { key: "actionGroup", note: "with a primary action", props: { leading: "back", actions: [{ glyph: "bell", label: "Alerts", badge: true }, { glyph: "more", label: "More" }, { glyph: "plus", label: "Add", emphasis: "primary" }] }, with: { actionFill: "tonal" } },
      { key: "actionGroup", note: "one action", values: ["joined"], props: { leading: "back", actions: [{ glyph: "more", label: "More" }] }, with: { actionFill: "tonal" } },
      ...["pressed", "focused"].map((state) => ({ key: "actionGroup", note: state, values: ["joined"], props: { leading: "back", actions: [{ glyph: "plus", label: "Add", state }, { glyph: "more", label: "More" }] }, with: { actionFill: "tonal" } })),
      { key: "actionMaterial", props: { leading: "back" }, with: { actionFill: "tonal", actionGroup: "separate" } },
      { key: "actionMaterial", note: "joined", props: { leading: "back" }, with: { actionFill: "tonal", actionGroup: "joined" } },
      { key: "searchFill", props: { leading: "back", actions: [], search: { state: "empty" } } },
      { key: "backGlyph", props: { leading: "back" } },
      { key: "subtitlePlace", props: { leading: "back", subtitle: "Three stops" } },
      { key: "subtitleText", values: ["caption", "labelSmall", "body"], props: { leading: "back", subtitle: "Three stops" } },
      { key: "textGap", values: ["none", "xs", "sm"], props: { leading: "back", subtitle: "Three stops" } },
      { key: "subtitleColor", props: { leading: "back", subtitle: "Three stops" } },
      { key: "actionGap", props: { leading: "back" } },
      { key: "leadingGap", props: { leading: "back" } },
      { key: "topGap", values: ["none", "sm", "lg"], props: { leading: "back" } },
      { key: "belowFoot", values: ["none", "sm", "lg"], make: (ctx) => ({ leading: "back", below: ctx.render("tabs", { items: [{ label: "Today" }, { label: "Later" }] }) }) },
      { key: "actionPress", props: { leading: "back" }, with: { actionFill: "own", actionMaterial: "glass" } },
      { key: "titleTarget", props: { leading: "back", titleAction: true } },
      { key: "titlePress", props: { leading: "back", titleAction: true } },
      { key: "subtitleKeeps", make: (ctx) => ({ leading: "back", subtitle: "Three stops along the northern coast", subtitleTrailing: ctx.render("statusLabel", { tone: "warning", label: "Waiting for a reply" }) }) },
      { key: "rowHeight", props: { leading: "back", subtitle: "Three stops" } },
      { key: "overflow", make: (ctx) => ({ title: "Walks along the northern coast", leading: "back", actions: [ctx.render("button", { size: "compact", leadingIcon: "plus", label: "New walk" }), ctx.render("button", { size: "compact", emphasis: "secondary", label: "Share" })] }) },
      { key: "ruleAbove", props: { leading: "back" }, with: { rule: "hairline", ruleAlways: "true" } },
    ],
    // actions: [{ glyph, label, badge, emphasis, look, state }] or HTML. `leadingAction` changes the button of the `leading` variant, with the same fields.
    // `leadingContent` is an HTML slot that replaces the button of the `leading` variant.
    // `search` is the props of a Search Field that stands in the title's place. `below` is HTML of one part under the row, such as Chips.
    // `titleAction` makes the title a button with a mark after it. `subtitleLeading` and `subtitleTrailing` are HTML slots in the subtitle's line. `divider` is `style`, `shown` or `hidden`.
    // `titleOpen` says that what `titleAction` opens is open: the mark turns. `titleContent` is an HTML slot in the place of the title and all that goes with it, at the regular size.
    // `accessibilityLabel` is what is heard in place of the title and its line.
    // `status` is a tone of Status Label, shown as its dot before the title and in the title's colour.
    render(p, ctx) {
      const s = ctx.settings("topBar"), large = p.size === "large", lead = LEADING[p.leading];
      const leading = p.leadingContent ?? (lead ? barAction(ctx, { glyph: p.leading === "back" && s.backGlyph === "chevron" ? "chevronLeft" : lead[0], label: lead[1], ...p.leadingAction }) : "");
      // Without a title the bar holds only its buttons; the page has a heading of its own.
      const dot = p.status && ctx.settings("statusLabel").marker !== "none" ? "<i></i>" : "";
      const words = p.status ? `<span class="ds-topBar-status" data-tone="${esc(p.status)}">${dot}<span>${esc(p.title)}</span></span>` : esc(p.title);
      const said = p.accessibilityLabel ? ` aria-label="${esc(p.accessibilityLabel)}"` : "", quiet = said ? ' aria-hidden="true"' : "";
      const pressed = p.titleAction ? `<button type="button" ${ctx.look({ class: "ds-topBar-titleAction", press: true })}${said}${p.titleOpen === undefined ? "" : ` aria-expanded="${Boolean(p.titleOpen)}"`}><span>${words}</span>${ctx.icon("chevronDown", "small")}</button>` : words;
      const slots = p.subtitleLeading || p.subtitleTrailing, sub = p.subtitle ? `<span ${ctx.look({ class: "ds-topBar-subtitle", text: s.subtitleText })}${quiet}>${esc(p.subtitle)}</span>` : "";
      const line = slots ? `<div class="ds-topBar-line"${quiet}>${p.subtitle && p.subtitleLeading ? `<span class="ds-topBar-slot">${p.subtitleLeading}</span>` : ""}${sub}${p.subtitleTrailing ? `<span class="ds-topBar-slot" data-end>${p.subtitleTrailing}</span>` : ""}</div>` : sub;
      const title = (role, name) => (!p.title ? `<div class="ds-topBar-title ${name}"></div>` : `<div class="ds-topBar-title ${name}"><span ${ctx.look({ text: role })} role="heading" aria-level="1"${p.titleAction ? "" : said}>${pressed}</span>${line}</div>`);
      const row = `<div class="ds-topBar-row"><div class="ds-topBar-side">${leading}</div>${p.search ? `<div class="ds-topBar-title ds-topBar-search">${ctx.render("searchField", p.search)}</div>` : p.titleContent && !large ? `<div class="ds-topBar-title ds-topBar-small ds-topBar-content">${p.titleContent}</div>` : title(s.titleText, "ds-topBar-small")}<div class="ds-topBar-side" data-end>${barActions(ctx, p.actions ?? [], s.actionFill === "tonal" && s.actionGroup === "joined")}</div></div>`;
      const below = p.below ? `<div class="ds-topBar-below">${p.below}</div>` : "";
      const bar = `<header ${ctx.attrs("topBar", p, { class: ctx.glass("topBar", { key: "actionMaterial" }) ? "ds-topBar-glass" : "" })}${p.search ? " data-search" : ""}${p.divider && p.divider !== "style" ? ` data-divider="${esc(p.divider)}"` : ""}>${row}${large && !p.search ? title(s.largeTitleText, "ds-topBar-large") : ""}${below}</header>`;
      if (!p.live) return bar;
      const lines = ["Pack the small tent.", "Buy two train tickets.", "Ask about the ferry.", "Charge the lamp.", "Print the map.", "Find the good flask.", "Water the plants.", "Leave a spare key.", "Check the tide times.", "Book a table for four."];
      return `<div class="ds-frame" data-crop="top"><div class="ds-frame-screen ds-topBar-live">${bar}<div class="ds-topBar-scroller" tabindex="0" role="region" aria-label="Scrolling content"><div class="ds-frame-rows">${[...lines, ...lines].map((text) => ctx.render("text", { role: "body", text })).join("")}</div></div></div></div>`;
    },
    attach(el) {
      const labels = el.querySelectorAll(".ds-topBar-side > .ds-button > .ds-button-content > span");
      if (labels.length && el.dataset.setOverflow !== "cut") {
        fitButtons(el);
        const watch = new ResizeObserver(() => fitButtons(el));
        for (const x of [el, ...labels]) watch.observe(x);
      }
      meet(el);
      if (el.dataset.size === "large" && el.querySelector(".ds-topBar-small")) {
        const measure = () => el.toggleAttribute("data-no-room", !readable(el));
        measure();
        new ResizeObserver(measure).observe(el.querySelector(".ds-topBar-small"));
      }
      const scroller = el.parentElement.querySelector(":scope > .ds-topBar-scroller");
      scroller?.addEventListener("scroll", () => foldTitle(el, scroller));
    },
  });

  /* ---------- Tab Bar ---------- */
  /** How a count stays in its bar: `room` is from the bar's line to the count's lower edge, `least` its height at 100% text. Under that it moves down instead. */
  const countFit = (room, height, least) => { const scale = Math.min(1, Math.max(room, least) / height); return { scale, down: Math.max(0, height * scale - room) }; };
  window.DSLibrary.countFit = countFit;
  const PLACES = [{ glyph: "home", label: "Home" }, { glyph: "inbox", label: "Inbox", badge: 3 }, { glyph: "calendar", label: "Plans" }, { glyph: "user", label: "Profile" }];
  define({
    id: "tabBar",
    sample: { items: PLACES },
    wide: true,
    compare: [{}, { labels: "selected", selected: 2 }, { labels: "none" }],
    settings: [{ key: "material", with: { fill: "surface" } }, { key: "material", note: "docked", with: { fill: "surface", container: "docked" } }, { key: "fill", with: { container: "docked" } }, { key: "selectedGlyph" }, { key: "height", values: ["controlLg", "row"] }, { key: "glyphSize" }, { key: "restColor" }, { key: "restWeight" }, { key: "selectedGlyphColor", with: { selectedColor: "text", indicator: "none" } }, { key: "itemPlace" }, { key: "restText", values: ["same", "caption", "micro"], with: { text: "label" } }, { key: "badgeTone" }],
    extra: [{ title: "badge", items: [{ label: "a count and a dot", props: { items: PLACES.map((x, i) => (i === 2 ? { ...x, badge: true } : x)) } }] }],
    // items: [{ glyph, label, badge }]. A badge is a count, or `true` for a dot. `selected` is an index. A `ds-select` event asks before the selection moves; cancel it to keep it.
    render(p, ctx) {
      const s = ctx.settings("tabBar"), floating = s.container === "floating", fades = s.fill === "fade" && !floating;
      const badge = (count) => optional(ctx, "badge", { tone: s.badgeTone, ...(count === true ? { kind: "dot" } : { kind: "count", count }) }, () => `<span ${ctx.look({ class: "ds-tabBar-count", fill: "solid", tone: s.badgeTone, radius: "full", text: "labelSmall" })}>${esc(count)}</span>`);
      const items = p.items.map((item, i) => {
        const { current, state } = itemState(p, i);
        return `<button type="button" ${ctx.look({ class: "ds-tabBar-item", press: true })}${itemAttrs(state)}${current ? ' aria-current="page"' : ""} aria-label="${esc(item.label)}${item.badge ? `, ${item.badge === true ? "" : `${esc(item.badge)} `}new` : ""}"><span class="ds-tabBar-icon">${ctx.icon(item.glyph, s.glyphSize === "iconLg" ? "large" : "medium", s.indicator === "none" && s.selectedGlyph === "outline" ? "onGlass" : s.selectedGlyph)}${item.badge ? `<span class="ds-tabBar-badge">${badge(item.badge)}</span>` : ""}</span><span ${ctx.look({ class: "ds-tabBar-label", text: current || s.restText === "same" ? s.text : s.restText })}${s.restWeight === "regular" ? ` data-words="${esc(item.label)}"` : ""}>${esc(item.label)}</span></button>`;
      });
      return `<nav ${ctx.attrs("tabBar", container(p), { fill: s.fill === "surface" ? "surface" : "bg", stroke: fades ? "none" : s.stroke, radius: floating ? s.radius : "none", elevation: fades ? "none" : s.elevation, glass: ctx.glass("tabBar") })}${barInk(ctx, s)}${ctx.primaryInk(s.selectedGlyphColor, 3, [BAR_FILL[s.fill]], { name: "glyph" })} aria-label="Main">${items.join("")}</nav>`;
    },
    attach(el) {
      el.querySelectorAll(".ds-tabBar-item").forEach((item, i) => item.addEventListener("click", () => { if (asked(item)) this.keep.write(el, i); }));
      el.fit = () => {
        el.toggleAttribute("data-tight", false);
        el.toggleAttribute("data-tight", [...el.querySelectorAll(".ds-tabBar-label")].some((x) => x.scrollWidth > x.clientWidth));
        const bar = el.getBoundingClientRect(), shown = bar.height / el.offsetHeight; // A preview may be drawn smaller than it is.
        if (!shown) return;
        for (const place of el.querySelectorAll(".ds-tabBar-badge")) {
          const count = place.firstElementChild, height = count.offsetHeight, pad = parseFloat(getComputedStyle(count).paddingTop) * 2;
          if (count.dataset.kind === "dot") continue;
          const { scale, down } = countFit((place.getBoundingClientRect().bottom - bar.top) / shown - el.clientTop, height, (height - pad) / window.DSLibrary.textScale(el) + pad);
          count.style.scale = scale < 1 ? scale : "";
          count.style.translate = down ? `0 ${down}px` : "";
        }
      };
      let size;
      new ResizeObserver(() => { const now = `${el.offsetWidth} ${el.offsetHeight}`; if (now !== size) { size = now; el.fit(); } }).observe(el);
      document.fonts.ready.then(el.fit);
    },
    keep: {
      read: (el) => [...el.querySelectorAll(".ds-tabBar-item")].findIndex((x) => x.hasAttribute("aria-current")),
      write: (el, at) => el.querySelectorAll(".ds-tabBar-item").forEach((x, i) => {
        if (i === at) x.setAttribute("aria-current", "page"); else x.removeAttribute("aria-current");
      }) ?? el.fit?.(),
    },
  });

  /* ---------- Navigation Rail and Navigation Drawer ---------- */
  /** The items of a Rail or a Drawer. Both draw with the Rail's settings. A badge is on the glyph while the Rail is compact and at the end of the item otherwise. */
  const railItems = (ctx, items, p, from = 0) => {
    const s = ctx.settings("navigationRail"), role = p.width === "compact" ? "labelSmall" : s.text;
    return items.map((item, n) => {
      const { current, state } = itemState(p, from + n), badge = (place) => (item.badge ? `<span class="ds-rail-${place}">${ctx.render("badge", { tone: s.badgeTone, ...(item.badge === true ? { kind: "dot" } : { kind: "count", count: item.badge }) })}</span>` : "");
      return `<button type="button" ${ctx.look({ class: "ds-rail-item", press: true })}${itemAttrs(state)}${current ? ' aria-current="page"' : ""} aria-label="${esc(item.label)}${item.badge ? `, ${item.badge === true ? "" : `${esc(item.badge)} `}new` : ""}"><span class="ds-rail-icon">${ctx.icon(item.glyph, "medium", s.selectedGlyph)}${badge("dot")}</span><span class="ds-rail-label" data-ds-text="${role}" data-role="${s.text}">${esc(item.label)}</span>${badge("end")}</button>`;
    }).join("");
  };
  /** The words the CSS of an item reads. */
  const railData = (ctx) => { const s = ctx.settings("navigationRail"); return ["indicator", "barColor", "restColor", "selectedColor"].map((key) => ` data-rail-${key.toLowerCase()}="${s[key]}"`).join("") + barInk(ctx, s); };
  const choose = (el, item) => el.querySelectorAll(".ds-rail-item").forEach((x) => { if (x === item) x.setAttribute("aria-current", "page"); else x.removeAttribute("aria-current"); });
  /** In units. An item's words get more room as the text grows, up to a point. */
  const RAIL = "--compact:clamp(80px, 5rem * var(--ds-text-scale, 1), 128px);--expanded:clamp(280px, 17.5rem * var(--ds-text-scale, 1), 360px)";
  const railHead = (ctx) => ctx.render("iconButton", { emphasis: "tertiary", glyph: "menu", accessibilityLabel: "Open menu" });
  define({
    id: "navigationRail",
    sample: { items: PLACES },
    wide: (p) => p.width === "expanded",
    compare: [{ width: "expanded", selected: 2 }],
    settings: [{ key: "fill" }, { key: "restColor" }, { key: "selectedGlyph" }, { key: "barColor", with: { indicator: "bar" } }].map((x) => ({ ...x, props: { width: "expanded" } })),
    extra: [
      { title: "badge", items: ["compact", "expanded"].map((width) => ({ label: `${width}, a count and a dot`, props: { width, items: PLACES.map((x, i) => (i === 2 ? { ...x, badge: true } : x)) } })) },
      { title: "header, footer and toggle", items: ["compact", "expanded"].map((width) => ({ label: width, make: (ctx) => ({ width, toggle: true, header: railHead(ctx), footer: ctx.render("iconButton", { emphasis: "tertiary", glyph: "settings", accessibilityLabel: "Settings" }) }) })) },
      { title: "a long label", items: ["compact", "expanded"].map((width) => ({ label: width, props: { width, items: [PLACES[0], { glyph: "bookmark", label: "Everything saved for the summer holidays" }] } })) },
    ],
    // items: [{ glyph, label, badge }]. `header` and `footer` are HTML. `toggle` adds the button that switches between the two widths.
    render(p, ctx) {
      const s = ctx.settings("navigationRail"), open = p.width === "expanded";
      const toggle = p.toggle ? `<span class="ds-rail-toggle">${ctx.render("iconButton", { emphasis: "tertiary", glyph: "sidebar", accessibilityLabel: open ? "Show less of the sidebar" : "Show all of the sidebar" })}</span>` : "";
      const part = (name, html) => (html ? `<div class="ds-navigationRail-${name}">${html}</div>` : "");
      return `<nav ${ctx.attrs("navigationRail", container(p))} style="${RAIL}" data-wish="${p.width}"${railData(ctx)} aria-label="Main">${part("header", p.header)}<div class="ds-rail-list">${railItems(ctx, p.items, p)}</div>${part("footer", (p.footer ?? "") + toggle)}</nav>`;
    },
    attach(el) {
      el.querySelectorAll(".ds-rail-item").forEach((item) => item.addEventListener("click", () => { if (asked(item)) choose(el, item); }));
      // A badge has room above the glyph, and one much larger than it covers none of it. It stays inside its item.
      const lift = () => {
        for (const icon of el.querySelectorAll(".ds-rail-icon")) {
          const badge = icon.querySelector(".ds-badge"), item = icon.parentElement;
          if (!badge?.offsetHeight) continue;
          const large = badge.offsetHeight > icon.offsetHeight * 1.5, at = large ? icon.offsetWidth + parseFloat(getComputedStyle(el).getPropertyValue("--ds-space-xxs")) : icon.offsetWidth * 0.75;
          icon.style.setProperty("--badge-at", `${Math.min(at, (item.offsetWidth + icon.offsetWidth) / 2 - badge.offsetWidth)}px`);
          icon.style.setProperty("--badge-over", `${Math.max(0, badge.offsetHeight - icon.offsetHeight * 0.6 - parseFloat(getComputedStyle(item).paddingBlockStart))}px`);
        }
      };
      lift();
      new ResizeObserver(lift).observe(el);
      el.querySelector(".ds-rail-toggle > button")?.addEventListener("click", () => { el.dataset.moves = ""; el.dataset.wish = el.dataset.width === "compact" ? "expanded" : "compact"; this.fit(el); });
      this.fit(el);
    },
    /** Draws the width that is wished for, or compact while the window is `narrow`. */
    fit(el, narrow = el.hasAttribute("data-narrow")) {
      el.toggleAttribute("data-narrow", narrow);
      const width = narrow ? "compact" : el.dataset.wish, button = el.querySelector(".ds-rail-toggle > button");
      if (narrow && button && button === document.activeElement) (el.querySelector("[aria-current]") ?? el.querySelector(".ds-rail-item")).focus(); // A narrow window has no toggle.
      el.dataset.width = width;
      for (const label of el.querySelectorAll(".ds-rail-label")) label.dataset.dsText = width === "compact" ? "labelSmall" : label.dataset.role;
      button?.setAttribute("aria-expanded", width === "expanded");
      button?.setAttribute("aria-label", width === "expanded" ? "Show less of the sidebar" : "Show all of the sidebar");
    },
    keep: {
      read: (el) => ({ at: [...el.querySelectorAll(".ds-rail-item")].findIndex((x) => x.hasAttribute("aria-current")), wish: el.dataset.wish }),
      write(el, { at, wish }) { choose(el, el.querySelectorAll(".ds-rail-item")[at]); el.dataset.wish = wish; components.get("navigationRail").fit(el); },
    },
  });

  const DRAWER = [{ items: PLACES }, { title: "Collections", items: [{ glyph: "folder", label: "Weekend trips" }, { glyph: "folder", label: "With the children" }, { glyph: "folder", label: "Rainy days" }] }];
  define({
    id: "navigationDrawer",
    sample: { sections: DRAWER },
    compare: [{ state: "open" }, { state: "open", framed: false }],
    extra: [{ title: "header and footer", items: [{ label: "", make: (ctx) => ({ state: "open", header: ctx.render("listItem", { title: "Sam Rivera", subtitle: "sam@example.com", lines: "two", leadingSlot: ctx.render("avatar", { initials: "SR", accessibilityLabel: "" }) }), footer: ctx.render("button", { emphasis: "secondary", size: "compact", leadingIcon: "settings", label: "Settings" }) }) }] }],
    // sections: [{ title, items: [{ glyph, label, badge }] }]. `selected` counts through all of them. `header` and `footer` are HTML.
    render(p, ctx) {
      const s = ctx.settings("navigationDrawer");
      let from = 0;
      const sections = p.sections.map(({ title, items }) => {
        const html = railItems(ctx, items, { ...p, width: "expanded", state: "enabled", selected: p.selected ?? 0 }, from);
        from += items.length;
        return `<div role="group"${title ? ` aria-label="${esc(title)}"` : ""}>${title ? `<div class="ds-navigationDrawer-title" aria-hidden="true">${ctx.render("text", { role: "labelSmall", tone: "muted", text: title })}</div>` : ""}${html}</div>`;
      }).join("");
      const label = esc(p.accessibilityLabel ?? "Menu"), part = (name, html) => (html ? `<div class="ds-navigationDrawer-${name}">${html}</div>` : "");
      const panel = `<div ${ctx.look({ class: "ds-navigationDrawer-panel", fill: "raised", stroke: s.stroke, radius: s.radius, elevation: s.elevation })}${railData(ctx)} aria-label="${label}">${part("header", p.header)}<nav class="ds-rail-list" data-width="expanded" aria-label="${label}">${sections}</nav>${part("footer", p.footer)}</div>`;
      return parts.modal("navigationDrawer", { ...p, title: p.accessibilityLabel ?? "Menu" }, ctx, "Open menu", panel);
    },
    // A drag towards the edge it came from takes the panel along; past a quarter of its width it closes.
    attach(el) {
      const dialog = parts.attachModal(el, { light: true, focus: "[aria-current]" }), panel = el.querySelector(".ds-navigationDrawer-panel"), list = panel.querySelector(":scope > .ds-rail-list");
      // README.md, "Keyboard focus" 5: with too little room left for the places, the header and the footer scroll with them.
      const roll = () => {
        if (!panel.offsetHeight) return;
        const top = panel.scrollTop, at = list.scrollTop;
        panel.removeAttribute("data-rolls");
        panel.toggleAttribute("data-rolls", list.scrollHeight > list.clientHeight + 1 && list.clientHeight < 2 * parseFloat(getComputedStyle(list).getPropertyValue("--ds-size-touch")));
        if (panel.hasAttribute("data-rolls")) panel.scrollTop = top; else list.scrollTop = at;
      };
      roll();
      const watch = new ResizeObserver(roll);
      for (const x of [el, ...panel.children]) watch.observe(x);
      if (!dialog && el.dataset.state === "dragging") return;
      const close = () => (dialog ? dialog.close() : el.dispatchEvent(new CustomEvent("ds-close")));
      el.querySelectorAll(".ds-rail-item").forEach((item) => item.addEventListener("click", () => { if (dialog) { choose(el, item); close(); } else if (item.hasAttribute("aria-current")) close(); }));
      const SLOP = 10, away = () => (getComputedStyle(el).direction === "rtl" ? 1 : -1);
      let from, moved = 0, dragged = false;
      panel.addEventListener("pointerdown", (e) => { dragged = false; moved = 0; if (e.button === 0) from = [e.clientX, e.clientY]; });
      panel.addEventListener("pointermove", (e) => {
        if (!from) return;
        const x = (e.clientX - from[0]) * away(), y = Math.abs(e.clientY - from[1]);
        if (!dragged && (x < SLOP || x < y)) { if (y > SLOP) from = undefined; return; }
        if (!dragged) { dragged = true; panel.setPointerCapture(e.pointerId); panel.dataset.dragged = ""; }
        moved = Math.max(0, x / (panel.getBoundingClientRect().width / panel.offsetWidth || 1));
        panel.style.translate = `${moved * away()}px 0`;
      });
      const end = (on) => { from = undefined; if (!dragged) return; delete panel.dataset.dragged; const far = on && moved > panel.offsetWidth / 4; if (!far || dialog) panel.style.translate = ""; if (far) close(); };
      panel.addEventListener("pointerup", () => end(true));
      panel.addEventListener("pointercancel", () => end(false));
      panel.addEventListener("click", (e) => { if (dragged) { e.preventDefault(); e.stopPropagation(); dragged = false; } }, { capture: true }); // Letting go is not a tap.
    },
  });

  /* ---------- Split Pane ---------- */
  /** In units: the least width of each pane, the width the first one starts with, and how far a key moves the divider. */
  const PANE = { primary: 280, secondary: 320, start: 360, step: 24, page: 96 };
  /** What the panes show in the specimens. */
  const paneSample = (ctx, state) => {
    const places = [["Harbour walk", "Two hours, mostly flat"], ["Lighthouse", "Open until six"], ["Market hall", "Closed on Mondays"], ["Old mill", "Bring good shoes"]];
    return {
      primary: `<div class="ds-splitPane-list">${places.map(([title, subtitle], i) => ctx.render("listItem", { title, subtitle, lines: "two", state: i || state === "stacked" ? "enabled" : "selected" })).join("")}</div>`,
      secondary: `<div class="ds-splitPane-list">${ctx.render("text", { role: "title", text: places[0][0] })}${ctx.render("text", { role: "body", text: "The path follows the shore for an hour, then climbs to a flat rock where the whole bay opens up." })}</div>`,
    };
  };
  define({
    id: "splitPane",
    wide: true,
    extra: [{ title: "a divider in a fold", items: [{ label: "dividerRoom, locked", props: { dividerRoom: 32, locked: true } }] }],
    settings: [{ key: "handle" }, { key: "handlePress", alike: "shows only while a finger rests on the handle" }, { key: "activeColor", props: { state: "dragging" } }, { key: "activeOn", props: { state: "dragging" } }, { key: "handleColor" }, { key: "closedHandle", props: { state: "collapsed" } }],
    // `primary` and `secondary` are HTML. `label` names the divider, `hint` says more, and `showing` is the pane a narrow window shows.
    // `width` and `collapsed` are how it starts; `ds-pane` says both when the person changes them. `stacked` true or false is the caller's own word on whether both fit.
    render(p, ctx) {
      const own = p.primary !== undefined, { primary, secondary } = own ? p : paneSample(ctx, p.state), id = uid();
      const s = ctx.settings("splitPane");
      const heard = s.heardAs === "button" ? 'role="button"' : 'role="separator"';
      const html = `<div ${ctx.attrs("splitPane", p)}${p.overflow === "shown" ? " data-spills" : ""} data-showing="${p.showing ?? "primary"}"${p.collapsed ? " data-shut" : ""}${p.stacked === undefined ? "" : ` data-stack="${p.stacked ? "on" : "off"}"`}${s.tap === "toggles" ? " data-toggles" : ""}${p.locked ? " data-locked" : ""}${p.dividerRoom ? " data-room" : ""} style="--at:${p.width ?? PANE.start}px${p.dividerRoom ? `;--room:${p.dividerRoom}px` : ""}"><div class="ds-splitPane-primary" id="${id}">${primary}</div><div class="ds-splitPane-divider" ${heard} tabindex="${s.handleKeys === "off" || p.locked ? -1 : 0}" ${s.heardAs === "button" ? "" : 'aria-orientation="vertical" '}aria-label="${esc(p.label ?? "Width of the list")}"${p.hint ? ` aria-description="${esc(p.hint)}"` : ""} aria-controls="${id}"><i></i></div><div class="ds-splitPane-secondary">${secondary}</div></div>`;
      return own ? html : `<div class="ds-splitPane-sample" data-of="${p.state}"><div inert>${html}</div></div>`;
    },
    attach(el) {
      const sample = el.closest(".ds-splitPane-sample");
      if (sample && sample.dataset.of !== "stacked") { // Two panes do not fit in a specimen, so it is drawn smaller.
        const shrink = () => { sample.firstElementChild.style.zoom = Math.min(1, sample.clientWidth / sample.firstElementChild.offsetWidth); };
        new ResizeObserver(shrink).observe(sample);
        shrink();
      }
      const [primary, divider, secondary] = el.children, rtl = () => (getComputedStyle(el).direction === "rtl" ? -1 : 1);
      const pane = { width: parseFloat(el.style.getPropertyValue("--at")), closed: el.dataset.state === "collapsed" || el.hasAttribute("data-shut"), opener: undefined };
      const size = (key, usual) => { const v = parseFloat(getComputedStyle(el).getPropertyValue(`--ds-splitPane-${key}`)); return Number.isNaN(v) ? usual : v; };
      const LEAST = size("least", PANE.primary), MOST = size("most", Infinity), SECOND = size("leastSecond", PANE.secondary), CLOSE = size("closeAt", LEAST / 2);
      const set = (key) => el.getAttribute(`data-set-${key}`), late = set("closes") === "release", gone = set("closed-handle") === "none";
      const most = () => Math.min(MOST, el.clientWidth - SECOND), held = () => Math.max(LEAST, Math.min(pane.width, most()));
      const tell = () => el.dispatchEvent(new CustomEvent("ds-pane", { bubbles: true, detail: { width: pane.width, collapsed: pane.closed } }));
      /** Focus for when its pane or the divider went: the chosen row, or the first control of the pane that shows. */
      const goOn = () => { const shown = primary.checkVisibility() && !primary.inert ? primary : secondary; (shown.querySelector("[data-chosen]") ?? shown.querySelector("[aria-current], [aria-selected=true]") ?? controls(shown).find((x) => !x.matches('[role="region"]')) ?? controls(shown)[0])?.focus({ preventScroll: true }); };
      el.addEventListener("ds-gone", (e) => { if (e.target.closest(".ds-splitPane") !== el) return; e.preventDefault(); goOn(); });
      const draw = () => {
        if (!el.clientWidth) return;
        const stacked = el.dataset.stack ? el.dataset.stack === "on" : el.clientWidth - Math.max(SECOND, PANE.secondary) < LEAST, // `leastSecond` under 320 is for the drag alone.
           was = el.hasAttribute("data-stacked"), at = held(), had = el.contains(document.activeElement) && document.activeElement;
        el.toggleAttribute("data-stacked", stacked);
        el.toggleAttribute("data-closed", pane.closed && !stacked);
        el.style.setProperty("--at", `${at}px`);
        if (pane.closed && !stacked && had && primary.contains(had) && !gone) divider.focus(); // Its handle is what brings the pane back.
        primary.inert = pane.closed && !stacked;
        if (pane.closed && !stacked && gone && had && (primary.contains(had) || had === divider)) goOn();
        if (had && stacked !== was && !had.checkVisibility()) goOn();
        const share = (x) => Math.round((x / el.clientWidth) * 100);
        if (divider.getAttribute("role") === "separator") for (const [key, value] of Object.entries({ valuemin: 0, valuemax: share(most()), valuenow: pane.closed ? 0 : share(at), valuetext: pane.closed ? "Closed" : `${share(at)} percent` })) divider.setAttribute(`aria-${key}`, value);
        if (stacked !== was) el.dispatchEvent(new CustomEvent("ds-stacked", { bubbles: true }));
      };
      const move = (width) => { pane.closed = false; pane.width = Math.max(LEAST, Math.min(width, most())); draw(); };
      const toggle = () => { el.setAttribute("data-moving", ""); pane.closed = !pane.closed; draw(); tell(); };
      el.pane = {
        pane, draw,
        /** Which pane a narrow window shows. Focus goes to the way back, and later returns to what opened it. */
        show: (which, opener) => {
          if (opener) pane.opener = opener;
          const change = el.dataset.showing !== which;
          el.dataset.showing = which;
          if (!change || !el.hasAttribute("data-stacked")) return;
          const shown = which === "primary" ? primary : secondary;
          if (!matchMedia("(prefers-reduced-motion: reduce)").matches) shown.animate([{ translate: `${(which === "primary" ? -25 : 100) * rtl()}% 0` }, {}], { duration: parseFloat(getComputedStyle(el).getPropertyValue("--ds-motion-standard")), easing: "ease-out" });
          (which === "secondary" ? shown.querySelector(".ds-topBar button") : pane.opener?.isConnected && pane.opener)?.focus?.({ preventScroll: true });
        },
      };
      new ResizeObserver(() => { el.removeAttribute("data-moving"); draw(); }).observe(el);
      draw();
      el.addEventListener("click", (e) => {
        const back = e.target.closest('.ds-splitPane-secondary .ds-topBar[data-leading="back"] .ds-topBar-side:not([data-end]) button');
        if (!back || !el.hasAttribute("data-stacked")) return;
        e.stopPropagation(); // This is not the way out of the screen.
        el.pane.show("primary");
      });
      divider.addEventListener("keydown", (e) => {
        const on = rtl(), step = { ArrowRight: PANE.step * on, ArrowLeft: -PANE.step * on, PageUp: PANE.page, PageDown: -PANE.page }[e.key];
        if (set("handle-keys") === "off" || el.hasAttribute("data-locked")) return;
        if (step) move(pane.closed ? LEAST : held() + step);
        else if (e.key === "Home") move(LEAST);
        else if (e.key === "End") move(most());
        else if (e.key === "Enter" || e.key === " ") { toggle(); e.preventDefault(); return; }
        else return;
        tell();
        e.preventDefault();
      });
      let from;
      divider.addEventListener("pointerdown", (e) => { if (e.button !== 0 || el.hasAttribute("data-locked")) return; el.removeAttribute("data-moving"); from = { x: e.clientX, width: pane.closed ? 0 : held(), moved: false }; divider.setPointerCapture(e.pointerId); });
      divider.addEventListener("pointermove", (e) => {
        if (!from) return;
        const by = ((e.clientX - from.x) * rtl()) / (el.getBoundingClientRect().width / el.offsetWidth || 1);
        if (!from.moved && Math.abs(by) < 3) return;
        from.moved = true;
        el.dataset.state = "dragging";
        const to = from.width + by;
        if (late) { // The pane follows the finger past its least width, where its content is cut and not squeezed.
          from.to = Math.max(0, Math.min(to, most()));
          el.style.setProperty("--at", `${Math.max(LEAST, from.to)}px`);
          el.style.setProperty("--cut", `${Math.max(0, LEAST - from.to)}px`);
        } else if (to < CLOSE) { pane.closed = true; draw(); } else move(to);
      });
      const end = (tap) => { if (!from) return; const { moved, to } = from; from = undefined; el.dataset.state = "resting";
        if (moved && late) { // A drag that was taken away changes nothing.
          el.setAttribute("data-moving", "");
          el.style.removeProperty("--cut");
          if (tap && to < CLOSE) pane.closed = true; else if (tap) pane.width = Math.max(LEAST, to);
          draw();
        }
        if (moved) tell(); else if (tap && (pane.closed || el.hasAttribute("data-toggles"))) toggle(); };
      divider.addEventListener("pointerup", () => end(true));
      divider.addEventListener("pointercancel", () => end(false));
    },
    keep: {
      read: (el) => ({ width: el.pane.pane.width, closed: el.pane.pane.closed, showing: el.dataset.showing }),
      write(el, { width, closed, showing }) { Object.assign(el.pane.pane, { width, closed }); el.dataset.showing = showing; el.pane.draw(); },
    },
  });

  /* ---------- Tabs ---------- */
  const VIEWS = ["Overview", "Route", "Packing", "Budget", "Photos", "Notes"].map((label) => ({ label }));
  define({
    id: "tabs",
    sample: { accessibilityLabel: "Trip" },
    wide: true,
    extra: [{ title: "trailingIcon", items: [{ label: "", props: { selected: 0, items: [{ label: "Planned", trailingIcon: "filter" }, { label: "Walked" }, { label: "Wished for" }] } }] }, { title: "with panels", items: [{ label: "", props: { width: "fill", items: [{ label: "Route", panel: "Harbour, lighthouse, mill." }, { label: "Packing", panel: "Tent, lamp, two flasks." }, { label: "Budget", panel: "Forty for food, twenty for the ferry." }] } }] }],
    settings: [{ key: "indicatorWidth", with: { indicator: "underline" } }, { key: "edge", props: { width: "scroll" }, with: { indicator: "underline" } }, { key: "itemHeight" }, { key: "pillFill", with: { indicator: "pill", selectedColor: "text" } }, { key: "pillRadius", with: { indicator: "pill" } }],
    compare: [{ width: "fill" }, { width: "scroll", selected: 1 }],
    // items: [{ label, trailingIcon, panel }]. `panel` is optional text shown while its tab is selected.
    render(p, ctx) {
      const s = ctx.settings("tabs"), items = p.items ?? (p.width === "fill" ? VIEWS.slice(0, 3) : VIEWS), id = uid();
      const tabs = items.map((item, i) => {
        const { current, state } = itemState(p, i);
        return `<button type="button" role="tab" id="${id}-tab-${i}" ${ctx.look({ class: "ds-tabs-item", text: s.text, press: true })}${itemAttrs(state)} aria-selected="${current}" tabindex="${current ? 0 : -1}"${item.panel ? ` aria-controls="${id}-panel-${i}"` : ""}><span>${esc(item.label)}</span>${item.trailingIcon ? `<span class="ds-tabs-mark">${ctx.icon(item.trailingIcon, "small")}</span>` : ""}</button>`;
      });
      const panels = items.map((item, i) => (item.panel ? `<div role="tabpanel" id="${id}-panel-${i}" aria-labelledby="${id}-tab-${i}" tabindex="0"${itemState(p, i).current ? "" : " hidden"}>${ctx.render("text", { role: "body", text: item.panel })}</div>` : ""));
      return `<div ${ctx.attrs("tabs", container(p))}${ctx.primaryInk(ctx.settings("tabs").selectedColor, 4.5, undefined, { neutral: ctx.settings("tabs").indicator === "pill" })}><div class="ds-tabs-list" role="tablist" aria-label="${esc(p.accessibilityLabel)}">${tabs.join("")}</div>${panels.join("")}</div>`;
    },
    attach(el) {
      const tabs = [...el.querySelectorAll('[role="tab"]')];
      const select = (tab) => { if (asked(tab)) this.keep.write(el, tabs.indexOf(tab)); tab.scrollIntoView({ block: "nearest", inline: "nearest" }); };
      tabs.forEach((tab) => tab.addEventListener("click", () => select(tab)));
      rove(el.querySelector(".ds-tabs-list"), '[role="tab"]', { start: (x) => x.getAttribute("aria-selected") === "true", onMove: select });
      const hold = () => window.DSLibrary.parts.holdChosen(el.querySelector(".ds-tabs-list"), () => tabs.filter((x) => x.getAttribute("aria-selected") === "true"));
      if (el.dataset.width !== "fill") return hold();
      // README, "Tabs": where a label does not fit its share of the width, the row scrolls instead of cutting it.
      const list = el.querySelector(".ds-tabs-list"), fit = () => {
        const was = el.hasAttribute("data-tight"), left = list.scrollLeft;
        el.dataset.width = "fill";
        el.removeAttribute("data-tight");
        if (!tabs.some((x) => x.firstElementChild.scrollWidth > x.firstElementChild.clientWidth)) return;
        el.dataset.width = "scroll";
        el.setAttribute("data-tight", "");
        if (was) { list.scrollLeft = left; return; }
        const at = tabs.find((x) => x.getAttribute("aria-selected") === "true")?.getBoundingClientRect(), box = list.getBoundingClientRect(), pad = parseFloat(getComputedStyle(list).paddingInlineEnd);
        if (at) list.scrollLeft += Math.max(0, at.right - box.right + pad) + Math.min(0, at.left - box.left - pad);
      };
      const watch = new ResizeObserver(fit);
      for (const x of [el, ...tabs.map((tab) => tab.firstElementChild)]) watch.observe(x);
      hold();
      document.fonts.ready.then(fit);
    },
    keep: {
      read: (el) => [...el.querySelectorAll('[role="tab"]')].findIndex((x) => x.getAttribute("aria-selected") === "true"),
      write: (el, at) => el.querySelectorAll('[role="tab"]').forEach((x, i) => {
        x.setAttribute("aria-selected", i === at);
        x.tabIndex = i === at ? 0 : -1;
        const panel = x.hasAttribute("aria-controls") && document.getElementById(x.getAttribute("aria-controls"));
        if (panel) panel.hidden = i !== at;
      }),
    },
  });

  /* ---------- Page Header ---------- */
  const EYEBROW = { textSubtle: "subtle", textMuted: "muted", accent: "accent" };
  define({
    id: "pageHeader",
    sample: { eyebrow: "R-12", glyph: "pin", glyphTone: "accent", title: "Harbour and back", subtitle: "Three stops along the river." },
    wide: true,
    compare: [{ icon: "beside", subtitle: "" }, { size: "large", eyebrow: "" }],
    settings: [{ key: "eyebrowColor" }, { key: "iconSize" }, { key: "gap", values: ["xs", "sm", "md"] }],
    extra: [
      { title: "title only", items: [{ label: "", props: { eyebrow: "", glyph: "", subtitle: "" } }] },
      { title: "long title", items: ["above", "beside"].map((icon) => ({ label: icon, props: { icon, title: "The long way round the lighthouse and home by the canal" } })) },
      { title: "content", items: [{ label: "", make: (ctx) => ({ eyebrow: "", glyph: "", subtitle: "", content: ctx.render("statusLabel", { tone: "success", label: "Open now" }) }) }] },
    ],
    // `content` is HTML under the words. Everything but the title may be empty.
    render(p, ctx) {
      const s = ctx.settings("pageHeader"), title = p.size === "large" ? s.largeTitleText : s.titleText;
      const line = (role, tone, words) => (words ? ctx.render("text", { role, tone, text: words }) : "");
      const icon = p.glyph ? `<span ${ctx.look({ class: "ds-pageHeader-icon", text: title })} aria-hidden="true">${ctx.render("icon", { glyph: p.glyph, tone: p.glyphTone, size: s.iconSize === "iconMd" ? "medium" : "large" })}</span>` : "";
      return `<div ${ctx.attrs("pageHeader", p)}>${line(s.eyebrowText, EYEBROW[s.eyebrowColor], p.eyebrow)}<div class="ds-pageHeader-name">${icon}<span ${ctx.look({ class: "ds-pageHeader-title", text: title })} role="heading" aria-level="1">${esc(p.title)}</span></div>${line(s.subtitleText, "muted", p.subtitle)}${p.content ?? ""}</div>`;
    },
  });

  /* ---------- Mini Player ---------- */
  /** The width its words need before an action may stay, except the last one. */
  const PLAYER_WORDS = 96;
  define({
    id: "miniPlayer",
    sample: { source: "sample:6", title: "Night Ferry", subtitle: "Low Tide Club", progress: 0.3, actions: [{ glyph: "devices", label: "Devices" }, { glyph: "plusCircle", label: "Add" }, { glyph: "play", glyphFill: "solid", label: "Play" }] },
    wide: true,
    compare: [{}, { progress: undefined }],
    settings: [{ key: "material", with: { fill: "raised" } }, { key: "fill" }, { key: "pictureSize", values: ["controlSm", "controlMd", "controlLg"] }, { key: "progress" }, { key: "progressTrack" }, { key: "progressColor" }],
    extra: [
      { title: "progress", items: [{ label: "0", props: { progress: 0 } }, { label: "1", props: { progress: 1 } }, { label: "none", props: { progress: undefined } }] },
      { title: "actions", items: [{ label: "one", props: { actions: [{ glyph: "pause", glyphFill: "solid", label: "Pause" }] } }, { label: "two", props: { actions: [{ glyph: "plusCircle", label: "Add" }, { glyph: "pause", glyphFill: "solid", label: "Pause" }] } }] },
      { title: "an action in the accent tone", items: ["", "#476B67"].map((tint) => ({ label: tint ? "tint" : "", props: { tint, actions: [{ glyph: "devices", label: "Devices" }, { glyph: "bookmark", glyphFill: "solid", label: "Saved", tone: "accent" }, { glyph: "play", glyphFill: "solid", label: "Play" }] } })) },
      { title: "tint", items: [{ label: "", props: { tint: "#476B67" } }] },
      { title: "long words", items: [{ label: "", props: { title: "The long way round the lighthouse", subtitle: "Slow Radio from the Northern Islands" } }] },
    ],
    // The strip is pressed through a button that lies under its actions. actions: one to three { glyph, glyphFill, label, tone }. The last is the main one. `tone: "accent"` marks one that is on. `tint` is a colour taken from the picture. `progress` is a fraction from 0 to 1, left out for none.
    render(p, ctx) {
      const s = ctx.settings("miniPlayer"), lit = (a) => a.tone === "accent", tint = p.tint && ctx.tinted(p.tint, [["text", 0.8], ...(p.actions.some(lit) ? [["accentText", 1, 3]] : [])]), glass = !tint && ctx.glass("miniPlayer"), own = ctx.on(glass);
      const actions = p.actions.map((a) => { const button = own.render("iconButton", { emphasis: "tertiary", glyph: a.glyph, glyphFill: a.glyphFill, accessibilityLabel: a.label }); return lit(a) && !glass && (tint || s.fill !== "inverse") ? button.replace("<button ", "<button data-tone=\"accent\" ") : button; });
      const line = (part, role, words) => (words ? `<span ${ctx.look({ class: `ds-miniPlayer-${part}`, text: role })}>${esc(words)}</span>` : "");
      const bar = p.progress === undefined ? "" : `<div class="ds-miniPlayer-progress">${own.withSettings("progressBar", { color: s.progressColor }).render("progressBar", { value: p.progress, accessibilityLabel: p.title })}</div>`;
      return `<div ${ctx.attrs("miniPlayer", p, { fill: tint ? "raised" : s.fill, stroke: s.stroke, radius: s.radius, elevation: s.elevation, press: true, glass, ...(tint ? { vars: { "--tint": tint } } : {}) })}${tint ? " data-tinted" : ""}><button type="button" class="ds-miniPlayer-hit" aria-label="${esc(p.accessibilityLabel ?? [p.title, p.subtitle].filter(Boolean).join(", "))}"></button><img class="ds-miniPlayer-picture" src="${esc(window.DSLibrary.pictureUrl(p.source))}" alt="" draggable="false">`
        + `<div class="ds-miniPlayer-words" aria-hidden="true">${line("title", s.titleText, p.title)}${line("subtitle", s.subtitleText, p.subtitle)}</div><div class="ds-miniPlayer-actions">${actions.join("")}</div>${bar}</div>`;
    },
    // Gives the words their room: actions go from the end, except the last, and so does the subtitle when the two lines are taller than the strip.
    attach(el) {
      const words = el.querySelector(".ds-miniPlayer-words"), [title, subtitle] = words.children;
      const fit = () => {
        const actions = [...el.querySelectorAll(".ds-miniPlayer-actions > button")], main = actions.pop(), focused = actions.find((x) => x === document.activeElement);
        for (const x of actions) x.hidden = false;
        while (actions.length && words.clientWidth < PLAYER_WORDS) actions.pop().hidden = true;
        if (focused?.hidden) main.focus();
        else focused?.focus();
        subtitle?.toggleAttribute("data-unseen", title.offsetHeight + subtitle.offsetHeight > el.clientHeight);
      };
      fit();
      const watch = new ResizeObserver(fit);
      for (const x of [el, title]) watch.observe(x);
    },
  });

  /* ---------- Bars of actions ---------- */
  const EDIT = [{ glyph: "share", label: "Share" }, { glyph: "edit", label: "Edit" }, { glyph: "copy", label: "Copy" }, { glyph: "bookmark", label: "Save", disabled: true }, { glyph: "trash", label: "Delete" }];
  const actionBar = { attach: (el) => { rove(el, "button"); meet(el); } };
  define({
    ...actionBar,
    id: "toolbar",
    sample: { actions: EDIT, accessibilityLabel: "Page actions" },
    wide: (p) => p.placement !== "inline",
    compare: [{}, { placement: "inline", actions: EDIT.slice(0, 4) }],
    settings: [{ key: "material" }],
    // actions: [{ glyph, label, emphasis, disabled }], or `content` as HTML, such as a Button Group. Inline has the corners of a Surface.
    render(p, ctx) {
      const s = ctx.settings("toolbar"), inline = p.placement === "inline";
      const glass = ctx.glass("toolbar", { fits: !inline }), own = ctx.on(glass);
      const look = { glass, fill: s.fill, stroke: s.stroke, radius: inline ? ctx.settings("surface").radius : "none", elevation: s.elevation };
      return `<div ${ctx.attrs("toolbar", p, look)} role="toolbar" aria-label="${esc(p.accessibilityLabel)}">${p.content ?? p.actions.map((a) => iconButton(own, a)).join("")}</div>`;
    },
  });

  define({
    ...actionBar,
    id: "floatingDock",
    sample: { actions: [{ glyph: "list", label: "List" }, { glyph: "search", label: "Search" }, { glyph: "plus", label: "Add", emphasis: "primary" }, { glyph: "bell", label: "Alerts" }], accessibilityLabel: "Quick actions" },
    extra: [{ title: "over a screen", items: [{ label: "", props: { framed: true } }] }],
    compare: [{}],
    settings: [{ key: "material", with: { fill: "surface" } }, { key: "labels" }, { key: "width" }],
    render(p, ctx) {
      const s = ctx.settings("floatingDock"), glass = ctx.glass("floatingDock"), on = ctx.on(glass), below = s.labels === "below", own = below ? on.withSettings("iconButton", { labelText: "labelSmall" }) : on, fill = s.fill === "primary" ? { fill: "solid", tone: "primary" } : { fill: s.fill };
      const dock = `<div ${ctx.attrs("floatingDock", p, { ...fill, stroke: s.stroke, radius: ctx.corner("floatingDock"), elevation: s.elevation, glass })} role="toolbar" aria-label="${esc(p.accessibilityLabel)}">${p.actions.map((a) => (below ? iconButton(own, { ...a, emphasis: "tertiary" }, undefined, { label: "below" }) : iconButton(own, a))).join("")}</div>`;
      return p.framed ? frame(ctx, `<div class="ds-floatingDock-place">${dock}</div>`, { crop: "bottom" }) : dock;
    },
    attach(el) {
      actionBar.attach(el);
      const labels = [...el.querySelectorAll(".ds-iconButton-label")];
      if (!labels.length) return;
      // README, "Floating Dock": words break between words only, on two lines at most, or all the labels go.
      const fit = () => { el.removeAttribute("data-tight"); el.toggleAttribute("data-tight", labels.some((x) => x.scrollWidth > x.clientWidth || x.offsetHeight > parseFloat(getComputedStyle(x).lineHeight) * 2.5)); };
      const watch = new ResizeObserver(fit);
      // Without its labels a dock no longer has the width of its room, so what gives the room is watched too.
      for (const x of [el, el.parentElement, el.closest(".ds-screenScaffold, .ds-root"), ...labels]) watch.observe(x);
      document.fonts.ready.then(fit);
    },
  });

  /* ---------- Breadcrumbs ---------- */
  define({
    id: "breadcrumbs",
    wide: true,
    sample: { items: ["Trips", "Northern coast", "Harbour towns", "Old harbour"], accessibilityLabel: "Where you are", moreLabel: "Show the places between" },
    compare: [{}, { state: "collapsed" }],
    extra: [{ title: "items", items: [{ label: "two", props: { items: ["Trips", "Old harbour"] } }, { label: "a long current place", props: { items: ["Trips", "Everything we saw on the way from the harbour to the lighthouse"] } }] }],
    // `items` are the names from the top down; the last is where the person is. The state `collapsed` draws the short form whatever the width.
    render(p, ctx) {
      const s = ctx.settings("breadcrumbs"), menu = ctx.settings("menu"), last = p.items.length - 1, id = uid();
      const between = `<span class="ds-breadcrumbs-between" aria-hidden="true">${{ chevron: ctx.icon("chevronRight", "small"), slash: "/", dot: "·" }[s.separator]}</span>`;
      const step = (name, i) => (i === last ? `<span class="ds-breadcrumbs-here" aria-current="page">${esc(name)}</span>` : `<button type="button" ${ctx.look({ class: "ds-breadcrumbs-step", press: true, radius: "xs" })}${i === 0 && p.state === "pressed" ? ' data-state="pressed"' : ""}><span>${esc(name)}</span></button>`);
      const hidden = p.items.slice(1, -1), rows = hidden.map((name) => `<button type="button" role="menuitem" ${ctx.look({ class: "ds-menu-item", text: menu.text, press: true })}><span>${esc(name)}</span></button>`).join("");
      const more = hidden.length ? `<li class="ds-breadcrumbs-more"${p.state === "collapsed" ? "" : " hidden"}><button type="button" ${ctx.look({ class: "ds-breadcrumbs-step", press: true })} data-own aria-haspopup="menu" aria-expanded="false" aria-controls="${id}" aria-label="${esc(p.moreLabel)}">${ctx.icon("more", "small")}</button>${between}<div ${ctx.look({ class: "ds-breadcrumbs-menu ds-menu-panel", fill: "raised", stroke: menu.stroke, radius: menu.radius, elevation: menu.elevation })} role="menu" id="${id}" aria-label="${esc(p.moreLabel)}" hidden><div class="ds-menu-items">${rows}</div></div></li>` : "";
      return `<nav ${ctx.attrs("breadcrumbs", p, { text: s.text })} aria-label="${esc(p.accessibilityLabel)}"><ol>${p.items.map((name, i) => `${i === 1 ? more : ""}<li${i && i < last ? ` data-middle${p.state === "collapsed" ? " hidden" : ""}` : ""}>${step(name, i)}${i < last ? between : ""}</li>`).join("")}</ol></nav>`;
    },
    // All of the middle goes at once, into a menu, when the path does not fit on one line.
    attach(el) {
      const list = el.querySelector("ol"), more = el.querySelector(".ds-breadcrumbs-more"), forced = el.dataset.state === "collapsed";
      if (!more) return;
      const middle = [...el.querySelectorAll("[data-middle]")], button = more.querySelector("button"), menu = more.querySelector(".ds-breadcrumbs-menu");
      const toggle = (open) => { menu.hidden = !open; button.setAttribute("aria-expanded", open); if (open) menu.querySelector("button").focus(); };
      const short = (on) => { middle.forEach((x) => { x.hidden = on; }); more.hidden = !on; };
      const fit = () => { if (forced) return; const focused = el.contains(document.activeElement) ? document.activeElement : undefined; short(false); list.toggleAttribute("data-measure", true); const on = list.scrollWidth > list.clientWidth + 1; list.removeAttribute("data-measure"); short(on); if (!on) toggle(false); if (focused && !focused.getClientRects().length) (on ? button : middle[0].querySelector("button")).focus(); };
      fit();
      const watch = new ResizeObserver(fit);
      watch.observe(el);
      watch.observe(el.querySelector(".ds-breadcrumbs-here"));
      rove(menu, ".ds-menu-item", { vertical: true });
      button.addEventListener("click", () => toggle(menu.hidden));
      more.addEventListener("keydown", (e) => { if (e.key === "Escape" && !menu.hidden) { e.preventDefault(); toggle(false); button.focus(); } });
      more.addEventListener("focusout", (e) => { if (!more.contains(e.relatedTarget)) toggle(false); });
      menu.addEventListener("click", () => { toggle(false); button.focus(); });
    },
  });

  /* ---------- Media Header ---------- */
  /** The tallest a `regular` one gets, how tall it is in a medium or expanded window, and the width from which that is. */
  const MEDIA = { regular: 400, wide: 320, from: 600 };
  define({
    id: "mediaHeader",
    wide: true,
    sample: { leading: "back", title: "Walks by the sea", subtitle: "Twelve routes, most of them flat" },
    extra: [
      { title: "scroll it", items: [
        { label: "over", props: { live: true } },
        { label: "under, with an Avatar", props: { live: true, titlePlace: "under", height: "short", avatar: { initials: "WS", size: "large", accessibilityLabel: "Walks by the sea" } } },
        { label: "tall, with an Avatar", props: { live: true, height: "tall", avatar: { initials: "WS", size: "large", accessibilityLabel: "Walks by the sea" } } },
      ] },
      { title: "tint, where the picture runs out into the page", items: [{ label: "", props: { live: true, tint: "#501F19" }, settings: { foot: "page", pageRadius: "none" } }] },
      { title: "a long title", items: [{ label: "moves out when it takes too much", props: { height: "short", title: "The long way round the lighthouse and home by the old canal" } }] },
    ],
    settings: [{ key: "pageRadius", values: ["none", "lg", "xl"], props: { live: true } }, { key: "titleText", values: ["title", "display"] }, { key: "subtitleText", values: ["caption", "body"] }, { key: "titleAlign", props: { avatar: { initials: "WS", size: "large", accessibilityLabel: "Walks by the sea" } } }, { key: "subtitlePlace" }, { key: "foot", props: { live: true } }, { key: "actionGlyph" }],
    // `picture` is HTML, usually an Image. `leading` is "back", "close", "menu", a bar action or HTML; `actions` is a list as in Top Bar and `avatar` Avatar props.
    // It is the first thing in the content of a Screen Scaffold without a Top Bar. `live` draws it in one, for specimens.
    render(p, ctx) {
      if (p.live) {
        const lines = ["Pack the small tent.", "Buy two train tickets.", "Ask about the ferry.", "Charge the lamp.", "Print the map.", "Find the good flask.", "Water the plants.", "Leave a spare key.", "Check the tide times.", "Book a table for four."];
        const content = ctx.stack([components.get("mediaHeader").render({ ...p, live: false }, ctx), ...[...lines, ...lines].map((text) => ctx.render("text", { role: "body", text }))], { gap: "lg" });
        return `<div class="ds-frame"><div class="ds-frame-screen">${ctx.render("screenScaffold", { content })}</div></div>`;
      }
      const s = ctx.settings("mediaHeader"), bare = ctx.withSettings("image", { radius: "none", stroke: "none" }), { onPicture } = components.get("pictureOverlay").parts;
      const picture = p.picture ?? bare.render("image", { source: "sample:3", ratio: "free", accessibilityLabel: "A bay between two hills" });
      const lead = LEADING[p.leading], back = p.leading === "back" && ctx.settings("topBar").backGlyph === "chevron" ? "chevronLeft" : lead?.[0], leading = lead ? { glyph: back, label: lead[1] } : p.leading, actions = p.actions ?? (p.picture ? [] : [{ glyph: "bookmark", label: "Save" }, { glyph: "share", label: "Share" }]);
      const glyph = s.actionGlyph;
      const disc = (a) => (typeof a === "string" ? a : ctx.render("iconButton", { emphasis: "secondary", look: "onPicture", size: "compact", glyph: a.glyph, glyphFill: a.glyphFill, accessibilityLabel: a.label }));
      const side = (list, end = "") => `<div class="ds-onPicture-corner ds-mediaHeader-side"${end}${glyph === "auto" ? "" : ` data-glyph="${glyph}"`}>${list.filter(Boolean).map(disc).join("")}</div>`;
      // Two bars in one place: buttons on the picture, and the style's Top Bar once the picture has gone. The page's own title is the heading.
      const top = ctx.render("topBar", { state: "scrolled", leading: "none", leadingContent: leading ? (typeof leading === "string" ? leading : iconButton(ctx, leading)) : "", actions, title: p.title, subtitle: "" }).replace('role="heading" aria-level="1"', 'aria-hidden="true"');
      const bar = `<div class="ds-mediaHeader-bar" data-state="${p.state}">${onPicture(ctx, "ds-mediaHeader-over", side([leading]) + side(actions, " data-end"))}<div class="ds-mediaHeader-top">${top}</div></div>`;
      const avatar = p.avatar ? ctx.render("avatar", { size: "large", ...p.avatar }) : "", over = p.titlePlace === "over";
      const words = p.title || p.subtitle || avatar ? `<div class="ds-onPicture-words">${avatar}${p.title ? `<span ${ctx.look({ class: "ds-onPicture-title", text: s.titleText })} role="heading" aria-level="1">${esc(p.title)}</span>` : ""}${p.subtitle ? `<span ${ctx.look({ class: "ds-onPicture-caption", text: s.subtitleText })}>${esc(p.subtitle)}</span>` : ""}</div>` : "";
      const fades = s.foot === "page" && s.pageRadius === "none"; // A page that rises over the picture with round corners has an edge of its own.
      const page = s.pageRadius === "none" ? (fades ? `<i class="ds-mediaHeader-foot"${over && words ? " data-words" : ""} aria-hidden="true"></i>` : "") : '<i class="ds-mediaHeader-page" aria-hidden="true"></i>';
      const frame = `<div class="ds-mediaHeader-frame" style="--tallest:${MEDIA.regular}px;--wide:${MEDIA.wide}px">${picture}${over && words ? onPicture(ctx, "ds-mediaHeader-on", `${words}<i class="ds-onPicture-shade" aria-hidden="true"></i>`, fades ? "theme" : undefined) : ""}${page}</div>`;
      const tint = fades && p.tint && ctx.tinted(p.tint, [["text", 1], ["textMuted", 1]], [["text", 1]]);
      return `<div ${ctx.attrs("mediaHeader", p, tint ? { vars: { "--tint": tint } } : {})}${tint ? " data-tinted" : ""} data-set-shade="fade"${avatar ? " data-avatar" : ""}>${bar}${frame}${over ? "" : words}</div>`;
    },
    attach(el) {
      const frame = el.querySelector(":scope > .ds-mediaHeader-frame"), bar = el.querySelector(":scope > .ds-mediaHeader-bar"), content = el.closest(".ds-screenScaffold-content"), scaffold = content?.closest(".ds-screenScaffold");
      for (const side of bar.querySelectorAll(".ds-mediaHeader-side")) meet(side);
      const size = () => {
        const wide = (scaffold ?? el).clientWidth >= MEDIA.from;
        el.toggleAttribute("data-wide", wide);
        if (scaffold) el.style.setProperty("--window", `${scaffold.clientHeight}px`);
      };
      size();
      components.get("pictureOverlay").parts.settleWords(el, frame);
      // Words that moved out under the picture stand on the tint too, which starts at the picture's edge.
      if (el.hasAttribute("data-tinted")) new ResizeObserver(() => el.style.setProperty("--under", `${el.offsetHeight - frame.offsetHeight}px`)).observe(el);
      const [over, top] = bar.children;
      /** The bar changes with focus on the same button. */
      const show = (state) => {
        const from = state === "scrolled" ? over : top, to = state === "scrolled" ? top : over, at = [...from.querySelectorAll("button")].indexOf(document.activeElement);
        bar.dataset.state = state;
        el.dataset.state = state;
        to.inert = false;
        if (at >= 0) to.querySelectorAll("button")[at]?.focus({ preventScroll: true });
        from.inert = true;
      };
      show(bar.dataset.state);
      if (!content) return;
      // It stays while the page scrolls, so it goes over the page and before it in reading order.
      const middle = content.parentElement;
      middle.querySelectorAll(":scope > .ds-mediaHeader-bar").forEach((x) => x.remove());
      middle.prepend(bar);
      const turn = () => { const state = frame.getBoundingClientRect().bottom <= bar.getBoundingClientRect().bottom + 0.5 ? "scrolled" : "resting"; if (state !== bar.dataset.state) show(state); };
      const measure = () => { size(); content.style.setProperty("--ds-pinned-top", `${bar.offsetHeight}px`); turn(); };
      measure();
      content.addEventListener("scroll", turn, { passive: true });
      const watch = new ResizeObserver(measure);
      watch.observe(scaffold);
      watch.observe(bar);
    },
  });
})();
