// Lists and rows. Recipe: ../README.md
(() => {
  const { define, esc } = window.DSLibrary;

  let serial = 0;
  /** A page-unique name, for native radio-like groups. */
  const unique = (name) => `ds-${name}-${++serial}`;

  /* ---------- List Item ---------- */
  const leadingSlot = {
    none: () => "",
    icon: (p, ctx) => { const glyph = ctx.icon(p.leadingContent ?? "star"); return ctx.settings("listItem").iconContainer === "none" ? glyph : `<span class="ds-listItem-disc">${glyph}</span>`; },
    avatar: (p, ctx) => ctx.render("avatar", { size: "medium", content: "initials", initials: p.leadingContent ?? "AB" }),
    control: (p, ctx) => p.leadingContent ?? ctx.render("checkbox", { label: "", accessibilityLabel: p.title, state: p.state === "disabled" ? "disabled" : p.state === "selected" ? "checked" : "unchecked" }),
  };
  const trailingSlot = {
    none: () => "",
    chevron: (p, ctx) => ctx.icon("chevronRight", "small"),
    value: (p, ctx) => `<span ${ctx.look({ text: ctx.settings("listItem").subtitleText })}>${esc(p.trailingContent ?? "Daily")}</span>`,
    control: (p, ctx) => p.trailingContent ?? ctx.render("switch", { accessibilityLabel: p.title, state: p.state === "disabled" ? "disabled" : "on" }),
    badge: (p, ctx) => ctx.render("badge", { kind: "count", count: p.trailingContent ?? 3 }),
  };

  /** The least width of a row's text beside a labelled Button. */
  const WORDS = 96;
  define({
    id: "listItem",
    sample: { title: "Morning walk", subtitle: "Along the river and back over the old bridge, before the shops open and the paths fill up." },
    wide: true,
    extra: [{ title: "together", items: [
      { label: "icon and chevron", props: { lines: "two", leading: "icon", leadingContent: "bell", trailing: "chevron", title: "Reminders", subtitle: "Two set for today" } },
      { label: "avatar and badge", props: { lines: "two", leading: "avatar", trailing: "badge", title: "Book club", subtitle: "Chapter nine is up" } },
      { label: "icon and control", props: { leading: "icon", leadingContent: "moon", trailing: "control", title: "Quiet hours" } },
    ] }, { title: "own leading and trailing content", items: [
      { label: "leadingSlot: Image, trailing icon button", make: (ctx) => ({ lines: "two", title: "Harbour at dawn", subtitle: "Twelve photos", leadingSlot: ctx.render("image", { ratio: "square" }), trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "more", accessibilityLabel: "More" }) }) },
      { label: "pressable, with a button of its own", make: (ctx) => ({ pressable: true, title: "Morning walk", trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "more", accessibilityLabel: "More" }) }) },
      { label: "trailingSlot: Tag", make: (ctx) => ({ leading: "icon", leadingContent: "home", title: "Cabin", trailingSlot: ctx.render("tag", { tone: "success", label: "", leadingIcon: "check", accessibilityLabel: "Booked" }) }) },
      { label: "titleIcon, trailing compact Button", make: (ctx) => ({ pressable: true, lines: "two", title: "Harbour choir", titleIcon: "verified", titleIconLabel: "Checked", subtitle: "Sings on Thursdays", leadingSlot: ctx.render("avatar", { size: "large", initials: "HC" }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Join" }) }) },
      { label: "a longer Button, below the text when there is no room", make: (ctx) => ({ pressable: true, lines: "two", title: "Harbour choir", subtitle: "Sings on Thursdays", leadingSlot: ctx.render("avatar", { size: "large", initials: "HC" }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Ask for the programme" }) }) },
      { label: "titleIcon, a long title", props: { title: "Everything the harbour choir sang between spring and autumn", titleIcon: "star", titleIconLabel: "Favourite", trailing: "chevron" } },
      { label: "leadingSlot: two Icons", make: (ctx) => ({ title: "Book the ferry", leadingSlot: ctx.render("icon", { glyph: "priority", tone: "muted" }) + ctx.render("icon", { glyph: "circle" }), trailing: "value", trailingContent: "2d" }) },
    ] }],
    compare: [
      { leading: "icon", leadingContent: "bell", trailing: "chevron", title: "Reminders" },
      { lines: "two", leading: "avatar", trailing: "badge", title: "Book club", subtitle: "Chapter nine is up" },
      { leading: "icon", leadingContent: "moon", trailing: "control", title: "Quiet hours" },
      { leading: "icon", leadingContent: "calendar", trailing: "value", title: "Repeat", state: "selected" },
    ],
    settings: [
      { key: "selected", props: { state: "selected", leading: "icon", trailing: "value", lines: "two", subtitle: "Along the river" } },
      { key: "selectedRadius", props: { state: "selected", leading: "icon" }, values: ["none", "sm", "lg", "full"] },
      { key: "selectedRadius", note: "pressed", props: { state: "pressed", leading: "icon" }, values: ["lg"] },
      { key: "iconContainer", props: { leading: "icon", trailing: "chevron", lines: "two", subtitle: "Along the river" } },
      { key: "iconContainer", note: "selected", props: { leading: "icon", state: "selected" }, values: ["tonal", "outline"] },
      { key: "padX", props: { leading: "icon", trailing: "chevron", state: "selected" }, values: ["none", "xs", "lg"] },
    ],
    // `leadingContent` is a glyph id, initials or, for a control, HTML. `trailingContent` is a value, a count or, for a control, HTML.
    // `leadingSlot` and `trailingSlot` are HTML that only shows something, such as an Image, an Icon or a Tag, in place of what the variant draws.
    // `titleIcon` is a glyph after the title and `titleIconLabel` says what it means.
    // A row that holds a control is not a button itself: pressing it presses the control. With `pressable` it is one as well, for a
    // row that opens something next to, say, a More button: the title becomes a button that covers the row, under the control.
    render(p, ctx) {
      const s = ctx.settings("listItem"), holdsControl = p.leading === "control" || p.trailing === "control";
      const tag = holdsControl ? "div" : "button", off = p.state === "disabled" && !holdsControl;
      const slot = (side, html) => (html ? `<span class="ds-listItem-${side}">${html}</span>` : "");
      const subtitle = p.lines !== "one" && p.subtitle ? `<span class="ds-listItem-subtitle"><span ${ctx.look({ class: "ds-listItem-clamp", text: s.subtitleText })}>${esc(p.subtitle)}</span></span>` : "";
      const hit = p.pressable && holdsControl, title = ctx.look({ class: `ds-listItem-title${hit ? " ds-listItem-hit" : ""}`, text: s.titleText }), current = p.state === "selected" ? ' aria-current="true"' : "";
      const named = (html) => (p.titleIcon ? `<span class="ds-listItem-named">${html}<span class="ds-listItem-mark"${p.titleIconLabel ? ` role="img" aria-label="${esc(p.titleIconLabel)}"` : ""}>${ctx.icon(p.titleIcon, "small", "solid")}</span></span>` : html);
      const trailing = slot("trailing", p.trailingSlot ?? trailingSlot[p.trailing](p, ctx)), beside = /class="ds-button /.test(trailing);
      return `<${tag}${holdsControl ? "" : ' type="button"'} ${ctx.attrs("listItem", p, { press: true })}${off ? " disabled" : ""}${holdsControl ? "" : current}>`
        + slot("leading", p.leadingSlot ?? leadingSlot[p.leading](p, ctx))
        + (beside ? `<span class="ds-listItem-beside" style="--words:${WORDS}px">` : "") + `<span class="ds-listItem-text">${named(hit ? `<button type="button" ${title}${current}${p.state === "disabled" ? " disabled" : ""}>${esc(p.title)}</button>` : `<span ${title}>${esc(p.title)}</span>`)}${subtitle}</span>`
        + trailing + (beside ? "</span>" : "") + `</${tag}>`;
    },
    attach(element) {
      if (element.tagName !== "DIV" || element.querySelector(".ds-listItem-hit")) return;
      const control = element.querySelector(':is([data-leading="control"] > .ds-listItem-leading, [data-trailing="control"] .ds-listItem-trailing) :is(input, button)');
      if (!control) return;
      // A checkbox without a label of its own is named by the row.
      if (!control.hasAttribute("aria-label")) control.setAttribute("aria-label", element.querySelector(".ds-listItem-title").textContent);
      element.addEventListener("click", (e) => { if (!e.target.closest(".ds-listItem-leading, .ds-listItem-trailing")) control.click(); });
    },
  });

  /* ---------- List Group ---------- */
  define({
    id: "listGroup",
    sample: {
      header: "Weekend trip",
      rows: [
        { title: "Tickets", leading: "icon", leadingContent: "file", trailing: "value", trailingContent: "2 booked" },
        { title: "Places to stay", lines: "two", subtitle: "One cabin saved", leading: "icon", leadingContent: "home", trailing: "chevron", state: "selected" },
        { title: "Alerts", leading: "icon", leadingContent: "bell", trailing: "control" },
      ],
      footer: "Changes are shared with everyone on the trip.",
    },
    wide: true,
    extra: [{ title: "rows of values", items: [{ label: "Key Value Row", props: { header: "Booking", footer: "", rows: [{ key: "Leaves", value: "Friday 9:40" }, { key: "Seats", value: "21 and 22" }, { key: "Price", value: "48.00" }] } }] }],
    compare: [{}],
    settings: [{ key: "container", props: { footer: "" } }],
    // `rows` holds List Item props, Key Value Row props (they have a `key`) or HTML.
    render(p, ctx) {
      const s = ctx.settings("listGroup"), apart = s.separator === "gap";
      const box = { card: { fill: "surface", stroke: s.stroke, radius: s.radius, elevation: s.elevation }, inset: { fill: "sunken", stroke: s.stroke, radius: s.radius }, plain: {} }[s.container];
      const row = (r) => (typeof r === "string" ? r : ctx.render("key" in r ? "keyValueRow" : "listItem", r));
      // With a gap, every row is a shape of its own; otherwise the rows share one.
      const line = s.separator === "divider" ? `<div class="ds-listGroup-line" aria-hidden="true">${ctx.render("divider")}</div>` : "";
      const rows = p.rows.map((r) => `<div role="listitem" ${ctx.look({ class: "ds-listGroup-row", ...(apart ? box : {}) })}>${row(r)}</div>`).join(line);
      return `<div ${ctx.attrs("listGroup", p)} role="group"${p.header ? ` aria-label="${esc(p.header)}"` : ""}>${p.header ? ctx.render("sectionHeader", { title: p.header }) : ""}`
        + `<div role="list" ${ctx.look({ class: "ds-listGroup-rows", ...(apart ? {} : box) })}>${rows}</div>`
        + `${p.footer ? `<span ${ctx.look({ class: "ds-listGroup-footer", text: "caption" })}>${esc(p.footer)}</span>` : ""}</div>`;
    },
  });

  /* ---------- Section Header ---------- */
  define({
    id: "sectionHeader",
    sample: { title: "This week", actionContent: "See all" },
    wide: true,
    compare: [{ action: "link" }],
    render(p, ctx) {
      const s = ctx.settings("sectionHeader");
      const action = p.action === "link" ? ctx.render("link", { label: p.actionContent, placement: "standalone" }) : "";
      return `<div ${ctx.attrs("sectionHeader", p)}><span role="heading" aria-level="3" ${ctx.look({ class: "ds-sectionHeader-title", text: s.text })}>${esc(p.title)}</span>${action}</div>`;
    },
  });

  /* ---------- Key Value Row ---------- */
  define({
    id: "keyValueRow",
    sample: { key: "Departure", value: "Friday 9:40" },
    wide: true,
    extra: [{ title: "long value", items: ["inline", "stacked"].map((layout) => ({ label: layout, props: { layout, key: "Notes", value: "Bring the small tent, two mugs and the map with the pencil marks" } })) }],
    compare: [{}, { layout: "stacked", key: "Platform", value: "Four, by the clock" }],
    render(p, ctx) {
      const s = ctx.settings("keyValueRow");
      return `<dl ${ctx.attrs("keyValueRow", p)}><dt ${ctx.look({ text: s.keyText })}>${esc(p.key)}</dt><dd ${ctx.look({ text: s.valueText })}>${esc(p.value)}</dd></dl>`;
    },
  });

  /* ---------- Accordion ---------- */
  const questions = [
    { title: "What should I pack?", content: "A warm layer, a rain jacket and shoes you can walk in all day." },
    { title: "Can I change the date?", content: "Yes, up to the evening before. The new date starts from the same station." },
    { title: "Is breakfast included?", content: "Bread, fruit and coffee are set out from seven." },
  ];
  define({
    id: "accordion",
    sample: { items: questions },
    wide: true,
    extra: [{ title: "several open", items: [{ label: "multiple", props: { group: "multiple", items: questions.map((q, i) => ({ ...q, open: i < 2 })) } }] }],
    compare: [{ state: "expanded" }],
    // One header from `title` and `content`, or a set from `items`. The state belongs to the first. `single` closes the others.
    render(p, ctx) {
      const s = ctx.settings("accordion"), name = p.group === "single" ? ` name="${unique("accordion")}"` : "";
      const box = s.container === "card" ? { fill: "surface", stroke: s.stroke, radius: s.radius } : {};
      const indicator = s.indicator === "plus" ? ctx.icon("plus") + ctx.icon("minus") : ctx.icon("chevronDown");
      const items = (p.title ? [{ title: p.title, content: p.content }] : p.items).map((item, i) => {
        const state = i === 0 ? p.state : "collapsed";
        const flags = state === "disabled" ? ' aria-disabled="true" tabindex="-1"' : state === "pressed" ? ' data-state="pressed"' : "";
        return `<details${name} ${ctx.look({ class: "ds-accordion-item", ...box })}${item.open || state === "expanded" ? " open" : ""}>`
          + `<summary ${ctx.look({ class: "ds-accordion-header", text: "bodyStrong", press: true })}${flags}><span>${esc(item.title)}</span><span class="ds-accordion-indicator">${indicator}</span></summary>`
          + `<div ${ctx.look({ class: "ds-accordion-content", text: "body" })}>${esc(item.content)}</div></details>`;
      });
      return `<div ${ctx.attrs("accordion", { ...p, state: undefined })}>${items.join("")}</div>`;
    },
  });

  /* ---------- Feature Item ---------- */
  define({
    id: "featureItem",
    sample: { glyph: "bell", title: "Gentle reminders", body: "A nudge the evening before, and nothing after that." },
    wide: true,
    compare: [{}, { layout: "stacked", glyph: "globe", title: "Works offline", body: "Maps and tickets stay on your phone." }],
    render(p, ctx) {
      const s = ctx.settings("featureItem"), bare = s.iconContainer === "none";
      const box = bare ? {} : { fill: s.iconContainer, radius: s.radius };
      return `<div ${ctx.attrs("featureItem", p)}><span ${ctx.look({ class: "ds-featureItem-icon", ...box })}>${ctx.icon(p.glyph, bare ? "large" : "medium")}</span>`
        + `<span class="ds-featureItem-text"><span ${ctx.look({ text: "heading" })}>${esc(p.title)}</span><span ${ctx.look({ class: "ds-featureItem-body", text: "body" })}>${esc(p.body)}</span></span></div>`;
    },
  });

  /* ---------- Step List ---------- */
  const STEP_LABEL = { done: "done", current: "current step", upcoming: "to do", failed: "failed" };
  const stepIcon = { done: "check", failed: "close" };
  define({
    id: "stepList",
    sample: { steps: [{ title: "Choose", body: "Pick a date and a place" }, { title: "Book", body: "Two seats by the window" }, { title: "Pack", body: "Tent, mugs and a map" }, { title: "Leave", body: "Platform four at 9:40" }] },
    wide: true,
    compare: [{ state: "current" }, { axis: "horizontal", state: "failed" }],
    // Steps carry their own `state`. Those without one take it from their place around the second step, which has the state `p.state`.
    render(p, ctx) {
      const s = ctx.settings("stepList");
      const place = (i) => (i < 1 ? "done" : i === 1 ? p.state : i === 2 && p.state === "done" ? "current" : "upcoming");
      const steps = p.steps.map((step, i) => {
        const state = step.state ?? place(i);
        // Done is inverse, not primary: a theme may use one colour for primary and accent.
        const look = { done: { fill: "inverse" }, current: { fill: "solid", tone: "accent" }, upcoming: { fill: "outline" }, failed: { fill: "solid", tone: "danger" } }[state];
        const inside = s.marker === "number" ? i + 1 : s.marker === "icon" ? (stepIcon[state] ? ctx.icon(stepIcon[state], "small") : "<i></i>") : "";
        return `<li class="ds-stepList-step" data-step="${state}"${state === "current" ? ' aria-current="step"' : ""}>`
          + `<span class="ds-stepList-rail"><span role="img" aria-label="${i + 1}, ${STEP_LABEL[state]}" ${ctx.look({ class: "ds-stepList-marker", ...look, stroke: s.stroke, radius: "full", text: "labelSmall" })}>${inside}</span></span>`
          + `<span class="ds-stepList-text"><span ${ctx.look({ text: p.axis === "horizontal" ? "label" : "bodyStrong" })}>${esc(step.title)}</span>${step.body && p.axis === "vertical" ? `<span ${ctx.look({ class: "ds-stepList-body", text: "caption" })}>${esc(step.body)}</span>` : ""}</span></li>`;
      });
      return `<ol ${ctx.attrs("stepList", p)}>${steps.join("")}</ol>`;
    },
  });
})();
