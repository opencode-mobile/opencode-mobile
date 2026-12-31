// Lists and rows. Recipe: ../README.md
(() => {
  const { define, esc, cutTo, keepLines } = window.DSLibrary;

  let serial = 0;
  /** A page-unique name, for native radio-like groups. */
  const unique = (name) => `ds-${name}-${++serial}`;

  /* ---------- List Item ---------- */
  /** The glyph sizes a style names by its steps, as `ctx.icon` calls them. */
  const GLYPH = { iconSm: "small", iconMd: "medium", iconLg: "large", iconXl: "large" };
  const leadingSlot = {
    none: () => "",
    icon: (p, ctx) => { const s = ctx.settings("listItem"), glyph = ctx.icon(p.leadingContent ?? "star", GLYPH[s.leadingGlyph], "onGlass"); return s.iconContainer === "none" ? glyph : `<span class="ds-listItem-disc">${glyph}</span>`; },
    avatar: (p, ctx) => ctx.render("avatar", { size: { regular: "medium", large: "xl", wide: "large" }[p.leadingSize], content: "initials", initials: p.leadingContent ?? "AB" }),
    control: (p, ctx) => p.leadingContent ?? ctx.render("checkbox", { label: "", accessibilityLabel: p.title, state: p.state === "disabled" ? "disabled" : p.state === "selected" ? "checked" : "unchecked" }),
  };
  const trailingSlot = {
    none: () => "",
    chevron: (p, ctx) => ctx.icon("chevronRight", GLYPH[ctx.settings("listItem").chevronSize]),
    value: (p, ctx) => `<span ${ctx.look({ text: ctx.settings("listItem").subtitleText })}>${esc(p.trailingContent ?? "Daily")}</span>`,
    control: (p, ctx) => p.trailingContent ?? ctx.render("switch", { accessibilityLabel: p.title, state: p.state === "disabled" ? "disabled" : "on" }),
    badge: (p, ctx) => ctx.render("badge", { kind: "count", count: p.trailingContent ?? 3 }),
  };

  /* What an app says about a row beside its title and subtitle. README, "Component settings", List Item. */
  /** `runs` are { text, tone, color, glyph, struck }, one after the other on one line. */
  const runs = (ctx, list) => list.map((r) => `<span class="ds-listItem-run"${r.tone ? ` data-tone="${r.tone}"` : ""}${r.struck ? " data-struck" : ""}${r.color ? ` style="color:${esc(r.color)}"` : ""}>${r.glyph ? ctx.icon(r.glyph, "mini") : ""}${esc(r.text)}</span>`).join("");
  /** The title with the part `highlight` names, [from, to] in characters, on a tint. */
  const found = (title, at) => (at && at[0] < at[1] && at[0] >= 0 && at[1] <= title.length ? `${esc(title.slice(0, at[0]))}<mark class="ds-listItem-found">${esc(title.slice(...at))}</mark>${esc(title.slice(at[1]))}` : esc(title));
  /** `caption` with its mark. Both are one thing to hear: what the mark means, then the caption. */
  const captionOf = (p, ctx, s) => {
    if (!p.caption && !p.captionMark) return "";
    const mark = p.captionMark, spoken = mark ? ` role="img" aria-label="${esc([mark.accessibilityLabel, p.caption].filter(Boolean).join(", "))}"` : "";
    return `<span ${ctx.look({ class: "ds-listItem-caption", text: s.captionText })}${spoken}>${mark ? ctx.icon(mark.glyph, "small") : ""}${p.caption ? `<span>${esc(p.caption)}</span>` : ""}</span>`;
  };
  const statusOf = (p, ctx, s) => (p.status ? `<span ${ctx.look({ class: "ds-listItem-status", text: s.statusText, vars: { "--usual": `var(--ds-text-${s.statusText}-font)` } })} data-tone="${p.status.tone ?? "neutral"}">${esc(p.status.label)}</span>` : "");

  /**
   * README.md, "A title beside a control": what stands round `words` gives way before a word in it breaks. A Button with a label wraps
   * below by itself, at the width this sets; then `data-up` puts what is before the words above them, and `data-down` what is after them below.
   */
  function giveWay(row, { before, words, after, least = 0 }) {
    const [lead, text, end] = [before, words, after].map((x) => row.querySelector(x)), labelled = !!end?.querySelector(":scope > .ds-button:not([data-no-label])");
    let seen;
    const measure = () => {
      const key = `${row.clientWidth}|${row.textContent}`;
      if (!row.clientWidth || key === seen) return;
      seen = key;
      for (const name of ["data-up", "data-down"]) row.removeAttribute(name);
      row.setAttribute("data-measure", "");
      const css = getComputedStyle(row), gap = parseFloat(css.columnGap), all = row.clientWidth - parseFloat(css.paddingInlineStart) - parseFloat(css.paddingInlineEnd);
      const wide = (x) => (x ? Math.ceil(x.getBoundingClientRect().width / (row.getBoundingClientRect().width / row.offsetWidth || 1)) : 0), word = wide(text), taken = (x) => (x ? wide(x) + gap : 0);
      const need = labelled ? Math.max(word, wide(end)) : word + taken(end);
      row.removeAttribute("data-measure");
      if (labelled) text.parentElement.style.setProperty("--words", `${Math.max(least, word)}px`);
      row.toggleAttribute("data-up", !!lead && all - taken(lead) < need);
      row.toggleAttribute("data-down", !!end && !labelled && all - (row.hasAttribute("data-up") ? 0 : taken(lead)) < need);
    };
    measure();
    const watch = new ResizeObserver(measure);
    for (const x of [row, end]) if (x) watch.observe(x);
    new MutationObserver(measure).observe(row, { subtree: true, childList: true, characterData: true });
  }
  window.DSLibrary.giveWay = giveWay;

  /** An address may break after these marks, where it is shown in full. */
  const soft = (words) => esc(words).replace(/([@./_])(?=\p{L})/gu, "$1<wbr>");

  /**
   * `trailingAlign: title`: what stands after the text is a line of the title high and hangs over it at both ends. Below the text that does not
   * count, and beside it neither the shape nor its touch target leaves the row.
   */
  function onTitle(row) {
    const [text, end] = [".ds-listItem-text", ".ds-listItem-trailing"].map((x) => row.querySelector(x)), shape = end?.firstElementChild;
    if (!shape) return;
    const measure = () => {
      if (!row.clientWidth) return;
      end.style.removeProperty("margin-block-start");
      const scale = row.getBoundingClientRect().height / row.offsetHeight || 1, under = end.getBoundingClientRect().top >= text.getBoundingClientRect().bottom - 1;
      row.toggleAttribute("data-under", under);
      const above = (shape.getBoundingClientRect().top - row.getBoundingClientRect().top) / scale;
      if (!under && above < 0) end.style.marginBlockStart = `${-above}px`;
      if (shape.matches(".ds-press")) shape.style.setProperty("--reach-top", `${Math.max(0, above)}px`);
    };
    const watch = new ResizeObserver(measure);
    for (const x of [row, text, shape]) watch.observe(x);
  }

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
    ] }, { title: "caption, status and detail", items: [
      { label: "a status, and a caption with a mark", props: { lines: "two", title: "Harbour walk", subtitle: "Along the water", caption: "9:41", captionMark: { glyph: "pin", accessibilityLabel: "Kept" }, status: { label: "Under way", tone: "accent" }, pressable: true } },
      ...["success", "warning", "danger", "neutral", "stale"].map((tone) => ({ label: tone, props: { title: "Harbour walk", status: { label: "Two left", tone } } })),
      { label: "runs, a part found, a tag", make: (ctx) => ({ title: "Harbour walk", highlight: [0, 7], titleContent: ctx.render("tag", { label: "New", size: "small", tone: "accent" }), subtitleRuns: [{ text: "3 stops", glyph: "pin" }, { text: " · " }, { text: "one gone", tone: "faint", struck: true }], detailRuns: [{ text: "+12 min", tone: "success" }, { text: " −4 min", tone: "danger" }] }) },
      { label: "wrap", props: { wrap: true, lines: "two", title: "Everything the harbour choir sang between spring and autumn", subtitle: "Along the river and back over the old bridge, before the shops open" } },
      { label: "titleMaxLines, subtitleMaxLines", props: { titleMaxLines: 2, subtitleMaxLines: 1, trailing: "chevron", lines: "two", title: "Everything the harbour choir sang between spring and autumn", subtitle: "Along the river and back over the old bridge, before the shops open" } },
      { label: "a long press, and a footer", make: (ctx) => ({ longPress: true, lines: "two", title: "Harbour walk", subtitle: "Along the water", footer: ctx.render("text", { role: "caption", text: "Bring a coat" }) }) },
    ] }, { title: "own leading and trailing content", items: [
      { label: "leadingSlot: Image, trailing icon button", make: (ctx) => ({ lines: "two", title: "Harbour at dawn", subtitle: "Twelve photos", leadingSlot: ctx.render("image", { ratio: "square" }), trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "more", accessibilityLabel: "More" }) }) },
      { label: "pressable, with a button of its own", make: (ctx) => ({ pressable: true, title: "Morning walk", trailing: "control", trailingContent: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph: "more", accessibilityLabel: "More" }) }) },
      { label: "trailingSlot: Tag", make: (ctx) => ({ leading: "icon", leadingContent: "home", title: "Cabin", trailingSlot: ctx.render("tag", { tone: "success", label: "", leadingIcon: "check", accessibilityLabel: "Booked" }) }) },
      { label: "titleIcon, trailing compact Button", make: (ctx) => ({ pressable: true, lines: "two", title: "Harbour choir", titleIcon: "verified", titleIconLabel: "Checked", subtitle: "Sings on Thursdays", leadingSlot: ctx.render("avatar", { size: "large", initials: "HC" }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Join" }) }) },
      { label: "a longer Button, below the text when there is no room", make: (ctx) => ({ pressable: true, lines: "two", title: "Harbour choir", subtitle: "Sings on Thursdays", leadingSlot: ctx.render("avatar", { size: "large", initials: "HC" }), trailing: "control", trailingContent: ctx.render("button", { size: "compact", emphasis: "secondary", label: "Ask for the programme" }) }) },
      { label: "meta, a line of its own", make: (ctx) => ({ lines: "three", title: "Harbour choir", subtitle: "Somebody has asked whether the lamps on the pier can stay lit until the last boat is in.", meta: "40 minutes ago", leadingSlot: ctx.render("avatar", { initials: "HC" }), trailingSlot: ctx.render("image", { look: "small", source: "sample:3", ratio: "square", accessibilityLabel: "" }) }) },
      { label: "titleIcon, a long title", props: { title: "Everything the harbour choir sang between spring and autumn", titleIcon: "star", titleIconLabel: "Favourite", trailing: "chevron" } },
      { label: "trailingPicture: an Image at the end", settings: { trailingPicture: "controlMd" }, make: (ctx) => ({ lines: "two", title: "Harbour at dawn", subtitle: "Twelve photos", trailingSlot: ctx.render("image", { source: "sample:3", ratio: "square", accessibilityLabel: "" }) }) },
      { label: "leadingSlot: two Icons", make: (ctx) => ({ title: "Book the ferry", leadingSlot: ctx.render("icon", { glyph: "priority", size: "small", tone: "muted" }) + ctx.render("icon", { glyph: "circle", size: "small" }), trailing: "value", trailingContent: "2d" }) },
    ] },
    ...["regular", "large", "wide"].map((leadingSize) => ({ title: `leadingSize: ${leadingSize}`, items: [["Harbour at dawn", "Twelve photos", "sample:1"], ["Rowing boat", "On the upper lake", "sample:3", "contain"]].map(([title, subtitle, source, fit = "cover"]) => ({ label: fit, make: (ctx) => ({ lines: "two", leadingSize, title, subtitle, leadingSlot: ctx.render("image", { source, fit, ratio: "square", accessibilityLabel: "" }) }) })).concat({ label: "avatar", props: { lines: "two", leadingSize, leading: "avatar", leadingContent: "HC", title: "Harbour choir", subtitle: "Sings on Thursdays" } }) })),
    ...["title", "row", "whole"].map((toneOf) => ({ title: `tone, toneOf: ${toneOf}`, items: [["muted", "calendar", "No day picked yet", "Not set"], ["accent", "phone", "Ask the harbour desk", "Open"], ["danger", "trash", "Remove the last walk", "1"]].map(([tone, leadingContent, title, trailingContent]) => ({ label: tone, props: { tone, toneOf, leading: "icon", leadingContent, title, trailing: "value", trailingContent } })).concat({ label: "danger, chevron", props: { tone: "danger", toneOf, title: "Last pairs, half price", trailing: "chevron" } }) }))],
    compare: [
      { leading: "icon", leadingContent: "bell", trailing: "chevron", title: "Reminders" },
      { lines: "two", leading: "avatar", trailing: "badge", title: "Book club", subtitle: "Chapter nine is up" },
      { leading: "icon", leadingContent: "moon", trailing: "control", title: "Quiet hours" },
      { leading: "icon", leadingContent: "calendar", trailing: "value", title: "Repeat", state: "selected" },
      { leading: "icon", trailing: "chevron", tone: "danger", toneOf: "row", title: "Remove it", state: "selected" },
      { leading: "icon", trailing: "chevron", tone: "muted", toneOf: "row", title: "No day yet", state: "disabled" },
      { lines: "two", title: "Harbour walk", subtitle: "Along the water", caption: "9:41", status: { label: "Under way", tone: "accent" } },
    ],
    settings: [
      { key: "titleWeight" }, { key: "subtitleWeight", props: { lines: "two", title: "Harbour walk", subtitle: "Along the water" } }, { key: "container" }, { key: "containerRadius", with: { container: "card" }, values: ["none", "sm", "lg"] },
      ...["captionPlace", "captionText", "captionColor", "status", "statusText", "captionMarkColor", "captionDigits"].map((key) => ({ key, props: { lines: "two", title: "Harbour walk", subtitle: "Along the water", caption: "9:41", status: { label: "Under way", tone: "accent" } }, ...({ captionText: { values: ["caption", "labelSmall"] }, statusText: { values: ["caption", "labelSmall"] }, captionColor: { values: ["textMuted"] }, captionMarkColor: { props: { title: "Harbour walk", caption: "9:41", captionMark: { glyph: "pin", accessibilityLabel: "Kept" } }, values: ["auto"] }, captionDigits: { props: { title: "Harbour walk", caption: "11:11" } } })[key] })),
      { key: "staleColor", props: { status: { label: "Two left", tone: "stale" } } },
      { key: "press", props: { state: "pressed" } }, { key: "footerStroke", make: (ctx) => ({ lines: "two", title: "Harbour walk", subtitle: "Along the water", footer: ctx.render("text", { role: "caption", text: "Bring a coat" }) }) }, { key: "disabledLook", props: { state: "disabled" } },
      { key: "disabledPart", with: { disabledLook: "faint", container: "card" }, vars: { "--ds-listItem-disabled": 0.7 }, props: { state: "disabled", leading: "icon" } }, { key: "strokePlace", with: { container: "card" } }, { key: "pressPlace", alike: "the web has the tint under the words" }, { key: "measures", alike: "iOS only" },
      { key: "valueColor", props: { trailing: "value" } },
      { key: "selected", props: { state: "selected", leading: "icon", trailing: "value", lines: "two", subtitle: "Along the river" } },
      { key: "selectedFill", props: { state: "selected", leading: "icon" }, with: { selected: "inset" } }, { key: "subtitleColor", props: { lines: "two", subtitle: "Along the river" } }, { key: "disabledSubtitle", props: { state: "disabled", lines: "two", subtitle: "Along the river" }, with: { disabledLook: "faint" } },
      { key: "selectedRadius", props: { state: "selected", leading: "icon" }, values: ["none", "sm", "lg", "full"] },
      { key: "selectedRadius", note: "pressed", props: { state: "pressed", leading: "icon" }, values: ["lg"] },
      { key: "iconContainer", props: { leading: "icon", trailing: "chevron", lines: "two", subtitle: "Along the river" } },
      { key: "iconContainer", note: "selected", props: { leading: "icon", state: "selected" }, values: ["tonal", "outline", "solid"] },
      ...["tonal", "solid"].map((iconContainer) => ({ key: "iconRadius", note: iconContainer, props: { leading: "icon", trailing: "chevron" }, values: ["none", "sm", "full"], with: { iconContainer } })),
      { key: "leadingGlyph", props: { leading: "icon", trailing: "chevron" }, with: { iconContainer: "none" } },
      { key: "leadingGlyph", note: "in a container", props: { leading: "icon", trailing: "chevron" }, with: { iconContainer: "tonal" } },
      { key: "leadingColor", props: { leading: "icon", trailing: "chevron" }, with: { iconContainer: "none" } },
      { key: "leadingColumn", props: { leading: "icon", trailing: "chevron" }, with: { iconContainer: "none" } },
      ...["value", "chevron"].map((trailing) => ({ key: "trailingAlign", note: trailing, props: { lines: "three", trailing } })),
      { key: "chevronSize", props: { trailing: "chevron" } },
      { key: "chevronColor", props: { trailing: "chevron" } },
      { key: "padX", props: { leading: "icon", trailing: "chevron", state: "selected" }, values: ["none", "xs", "lg"] },
    ],
    // `leadingContent` is a glyph id, initials or, for a control, HTML. `trailingContent` is a value, a count or, for a control, HTML.
    // `leadingSlot` and `trailingSlot` are HTML that only shows something, such as an Image, an Icon or a Tag, in place of what the variant draws.
    // `meta` is one short line under the subtitle, such as a time or an age.
    // `titleIcon` is a glyph after the title and `titleIconLabel` says what it means.
    // A row that holds a control is not a button itself: pressing it presses the control. With `pressable` it is one as well, for a
    // row that opens something next to, say, a More button: the title becomes a button that covers the row, under the control.
    // README, "Component settings", List Item, has the rest: `emphasized`, `wrap`, `highlight`, `titleContent`, `subtitleRuns`, `subtitleContent`, `detailRuns`, `caption`, `captionMark`, `status`, `longPress` and `footer`.
    render(p, ctx) {
      const s = ctx.settings("listItem"), holdsControl = p.leading === "control" || p.trailing === "control";
      const tag = holdsControl ? "div" : "button", off = p.state === "disabled" && !holdsControl;
      const slot = (side, html) => (html ? `<span class="ds-listItem-${side}">${html}</span>` : "");
      const cut = p.titleMaxLines || p.subtitleMaxLines, line = (html, own = "") => `<span class="ds-listItem-subtitle${own}"><span ${ctx.look({ class: "ds-listItem-clamp", text: s.subtitleText, vars: { "--usual": `var(--ds-text-${s.subtitleText}-font)`, ...(cut ? { "--lines": p.subtitleMaxLines || 1 } : {}) } })}>${html}</span></span>`;
      const second = p.subtitleContent ? `<span class="ds-listItem-subtitle">${p.subtitleContent}</span>` : p.subtitleRuns ? line(runs(ctx, p.subtitleRuns), " ds-listItem-runs") : p.lines !== "one" && p.subtitle ? line(soft(p.subtitle)) : "";
      const inLine = s.captionPlace === "title", caption = captionOf(p, ctx, s), status = statusOf(p, ctx, s), row = (html, end) => (inLine && end ? `<span class="ds-listItem-row">${html || "<span></span>"}${end}</span>` : html);
      const subtitle = row(second, status) + (p.detailRuns ? line(runs(ctx, p.detailRuns), " ds-listItem-runs") : "");
      const side = !inLine && (caption || status) ? `<span class="ds-listItem-side">${caption}${status}</span>` : "", words = found(p.title, p.highlight);
      const meta = p.meta ? `<span ${ctx.look({ class: "ds-listItem-meta", text: s.subtitleText })}>${esc(p.meta)}</span>` : "";
      const hit = p.pressable && holdsControl, title = ctx.look({ class: `ds-listItem-title${hit ? " ds-listItem-hit" : ""}`, text: s.titleText }) + (cut ? cutTo(p.titleMaxLines || 1) : ""), current = p.role === "radio" ? ` role="radio" aria-checked="${p.state === "selected"}"` : p.state === "selected" ? ' aria-current="true"' : "";
      const own = `${p.longPress ? " data-long-press" : ""}${p.emphasized ? " data-emphasized" : ""}${p.wrap ? " data-wrap" : ""}${p.footer ? " data-bare" : ""}${cut ? " data-cut" : ""}`;
      const named = (html) => (p.titleContent ? `<span class="ds-listItem-named ds-listItem-tagged">${html}${p.titleContent}</span>` : p.titleIcon ? `<span class="ds-listItem-named">${html}<span class="ds-listItem-mark"${p.titleIconLabel ? ` role="img" aria-label="${esc(p.titleIconLabel)}"` : ""}>${ctx.icon(p.titleIcon, "small", "solid")}</span></span>` : html);
      const last = p.trailingSlot ?? trailingSlot[p.trailing](p, ctx), level = s.trailingAlign === "title", beside = /class="ds-button /.test(last);
      const trailing = last ? `<span ${ctx.look({ class: "ds-listItem-trailing", text: level ? s.titleText : undefined })}>${last}</span>` : "", wrapped = beside || (level && last);
      const html = `<${tag}${holdsControl ? "" : ' type="button"'} ${ctx.attrs("listItem", p, { press: s.press === "auto" })}${own}${off ? " disabled" : ""}${holdsControl ? "" : current}>`
        + slot("leading", p.leadingSlot ?? leadingSlot[p.leading](p, ctx))
        + (wrapped ? `<span class="ds-listItem-${beside ? "beside" : "line"}"${beside ? ` style="--words:${WORDS}px"` : ""}>` : "") + `<span class="ds-listItem-text">${row(named(hit ? `<button type="button" ${title}${current}${p.state === "disabled" ? " disabled" : ""}>${words}</button>` : `<span ${title}>${words}</span>`), caption)}${subtitle}${meta}</span>${side}`
        + trailing + (wrapped ? "</span>" : "") + `</${tag}>`;
      if (!p.footer) return html;
      const card = s.container === "card"; // With a footer the card is round both.
      return `<div ${ctx.look({ class: "ds-listItem-whole", vars: ctx.sizes("listItem"), ...(card ? { fill: "quiet", stroke: "thin", radius: s.containerRadius, line: "borderSoft" } : {}) })}${card ? " data-card" : ""}>${html}<div class="ds-listItem-footer">${p.footer}</div></div>`;
    },
    attach(element) {
      const row = element.matches(".ds-listItem-whole") ? element.querySelector(":scope > .ds-listItem") : element;
      if (row.matches("[data-long-press]") && row.dataset.state !== "disabled") window.DSLibrary.parts.hold(row, () => row, () => {
        const pop = parseFloat(getComputedStyle(row).getPropertyValue("--ds-listItem-pop"));
        if (pop > 1 && !matchMedia("(prefers-reduced-motion: reduce)").matches) row.animate([{ scale: 1 }, { scale: pop, offset: 0.35 }, { scale: 1 }], { duration: 260, easing: "ease-out" });
        row.dispatchEvent(new CustomEvent("ds-long-press", { bubbles: true }));
      }, parseFloat(getComputedStyle(row).getPropertyValue("--ds-listItem-hold")) || undefined);
      if (row !== element) return;
      const whole = !element.matches("[data-cut]") && window.DSLibrary.textScale(element) > window.DSLibrary.CUT_UP_TO;
      element.toggleAttribute("data-whole", whole);
      if (whole) giveWay(element, { before: ":scope > .ds-listItem-leading", words: ".ds-listItem-text", after: ".ds-listItem-trailing", least: WORDS });
      if (element.dataset.setTrailingAlign === "title") onTitle(element);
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
    settings: [{ key: "container", props: { footer: "" } }, { key: "fill", props: { footer: "" }, with: { container: "card" } }, { key: "separatorColor", props: { footer: "" }, with: { separator: "divider" } }],
    // `rows` holds List Item props, Key Value Row props (they have a `key`) or HTML. `id` is the identity of a row.
    render(p, ctx) {
      const s = ctx.settings("listGroup"), apart = s.separator === "gap", ids = p.rows.map((r) => r.id).filter((id) => id !== undefined);
      if (new Set(ids).size < ids.length) throw new Error("listGroup: two rows have the same id");
      const box = { card: { fill: s.fill, stroke: s.stroke, radius: s.radius, elevation: s.elevation }, inset: { fill: "sunken", stroke: s.stroke, radius: s.radius }, plain: {} }[s.container];
      const row = (r) => (typeof r === "string" ? r : ctx.render("key" in r ? "keyValueRow" : "listItem", r));
      // With a gap, every row is a shape of its own; otherwise the rows share one.
      const line = s.separator === "divider" ? `<div class="ds-listGroup-line" aria-hidden="true">${ctx.render("divider")}</div>` : "";
      const rows = p.rows.map((r) => `<div role="listitem"${r.id === undefined ? "" : ` data-key="${esc(r.id)}"`} ${ctx.look({ class: "ds-listGroup-row", ...(apart ? box : {}), ground: true })}>${row(r)}</div>`).join(line);
      return `<div ${ctx.attrs("listGroup", p)} role="group"${p.header ? ` aria-label="${esc(p.header)}"` : ""}>${p.header ? ctx.render("sectionHeader", { title: p.header }) : ""}`
        + `<div role="list" ${ctx.look({ class: "ds-listGroup-rows", ...(apart ? {} : box), ground: true })}>${rows}</div>`
        + `${p.footer ? `<span ${ctx.look({ class: "ds-listGroup-footer", text: "caption" })}>${esc(p.footer)}</span>` : ""}</div>`;
    },
  });

  /* ---------- Section Header ---------- */
  define({
    id: "sectionHeader",
    sample: { title: "This week", actionContent: "See all" },
    wide: true,
    compare: [{ action: "link" }],
    extra: [
      { title: "detail, value, pressable", items: [{ label: "detail", props: { detail: "12", accessibilityLabel: "This week, 12 walks" } }, { label: "detail, link", props: { detail: "12", action: "link" } }, { label: "value", props: { title: "Sorted by", value: "Distance", pressable: true, accessibilityLabel: "Sorted by distance" } }, { label: "pressable", props: { pressable: true } }] },
      { title: "one line, a long title", items: ["end", "middle", "start"].map((titleCut) => ({ label: titleCut, props: { emphasis: "quiet", title: "Everything the harbour choir sang between spring and autumn, in order of the evening", maxLines: 1, titleCut } })) },
    ],
    settings: [{ key: "trackingGrows", alike: "iOS only" }, { key: "band", props: { action: "link" } }, { key: "quietText", props: { emphasis: "quiet" } }, { key: "detailColor", props: { detail: "12" } }, { key: "actionText", props: { action: "link" } }, { key: "actionPress", props: { action: "link", actionState: "pressed" } }, { key: "gap", props: { title: "Everything the harbour choir sang between spring and autumn", action: "link" }, values: ["none", "md", "xxl"] }],
    // `actionState` is the state of the link, for specimens.
    render(p, ctx) {
      const s = ctx.settings("sectionHeader");
      const action = p.action === "link" ? ctx.render("link", { label: p.actionContent, placement: "standalone", ...(p.actionState ? { state: p.actionState } : {}) }) : "";
      const quiet = p.emphasis === "quiet", role = quiet ? s.quietText : s.text, name = cutLine(p.title, p.maxLines, p.titleCut), heard = p.accessibilityLabel ? ` aria-label="${esc(p.accessibilityLabel)}"` : "";
      const words = p.value ? `<span${cutTo(p.maxLines)}>${esc(p.title)} \u00b7 <span class="ds-sectionHeader-value">${esc(p.value)}</span></span>` : p.maxLines ? `<span${name.attributes}>${name.inside}</span>` : esc(p.title);
      const look = { class: "ds-sectionHeader-title", text: role, vars: quiet ? {} : { "--usual": `var(--ds-text-${role}-font)`, "--track": `var(--ds-text-${role}-tracking)` } };
      const detail = p.detail ? `<span ${ctx.look({ class: "ds-sectionHeader-detail", text: s.quietText })}${heard ? ' aria-hidden="true"' : ""}>${esc(p.detail)}</span>` : "";
      return `<div ${ctx.attrs("sectionHeader", p, { ...(s.band === "sunken" ? { fill: "sunken", ground: true } : {}), vars: { "--quiet": `var(--ds-text-${s.quietText}-font)` } })}><span role="heading" aria-level="3"${p.maxLines ? " data-lines" : ""}${p.pressable ? "" : heard} ${ctx.look(look)}>${p.pressable ? `<button type="button" ${ctx.look({ class: "ds-sectionHeader-press", press: true })}${heard}>${words}</button>` : words}</span>${detail}${action}</div>`;
    },
  });

  /* ---------- Key Value Row ---------- */
  /** README, "Key Value Row": the most the key gets in a row of `room`, where the longest words of the two are `key` and `value` wide. Undefined where the value goes under it. */
  const shareOfKey = (room, gap, key, value) => (key + gap + value > room ? undefined : Math.min(Math.max(room / 2, key), room - gap - value));
  /** The same for `inlineOverflow: halves`, where both are asked for their whole line: the shorter one has it, up to half, and the other the rest. */
  const keyOfHalves = (room, key, value) => (key <= value ? Math.min(key, Math.max(room / 2, room - value)) : room - Math.min(value, Math.max(room / 2, room - key)));
  function fitKey(row) {
    const [key, value] = row.children, css = getComputedStyle(row), scale = row.getBoundingClientRect().width / row.offsetWidth;
    if (row.dataset.layout === "stacked" || !scale) return;
    const room = row.clientWidth - parseFloat(css.paddingInlineStart) - parseFloat(css.paddingInlineEnd), gap = parseFloat(css.columnGap);
    const says = row.dataset.setInlineOverflow;
    if (says === "squeeze") return;
    if (says === "halves") {
      row.dataset.measure = "whole";
      const [k, v] = [key, value].map((part) => Math.ceil(part.getBoundingClientRect().width / scale));
      row.removeAttribute("data-measure");
      row.style.setProperty("--key", `${keyOfHalves(room - gap, k, v)}px`);
      return;
    }
    row.dataset.measure = "words";
    const words = [key, value].map((part) => part.getBoundingClientRect().width);
    row.dataset.measure = "numbers";
    const [k, v] = [key, value].map((part, i) => Math.ceil(Math.max(words[i], ...widthsOfNumbers(part)) / scale));
    row.removeAttribute("data-measure");
    const share = shareOfKey(room, gap, k, v);
    row.toggleAttribute("data-under", share === undefined && says !== "wrap");
    if (share === undefined || share === room / 2) row.style.removeProperty("--key"); else row.style.setProperty("--key", `${share}px`);
  }
  /** A number counts with its unit, also where a space stands between them. */
  function widthsOfNumbers(part) {
    const text = part.textContent, range = document.createRange(), walk = document.createTreeWalker(part, NodeFilter.SHOW_TEXT), nodes = [];
    while (walk.nextNode()) nodes.push(walk.currentNode);
    const at = (i) => { let n = 0; while (n < nodes.length - 1 && i > nodes[n].length) i -= nodes[n++].length; return [nodes[n], i]; };
    return window.DSLibrary.numbersIn(text).map(({ from, to }) => { range.setStart(...at(from)); range.setEnd(...at(to)); return range.getBoundingClientRect().width; });
  }
  Object.assign(window.DSLibrary, { fitKey, shareOfKey, keyOfHalves });

  define({
    id: "keyValueRow",
    sample: { key: "Departure", value: "Friday 9:40" },
    wide: true,
    extra: [{ title: "long value", items: ["inline", "stacked"].map((layout) => ({ label: layout, props: { layout, key: "Notes", value: "Bring the small tent, two mugs and the map with the pencil marks" } })) }, { title: "at most two lines, down to 85% first", items: [{ label: "", props: { layout: "stacked", key: "Notes", value: "Bring the small tent, two mugs, the map with the pencil marks and the blue rope from the shed behind the house", keyMaxLines: 1, valueMaxLines: 2, minScale: 0.85 } }] }],
    settings: [{ key: "stackedText", props: { layout: "stacked" } }, { key: "inlineOverflow", props: { key: "Accommodation", value: "Lighthouse-keepers' accommodation" } }],
    compare: [{}, { layout: "stacked", key: "Platform", value: "Four, by the clock" }],
    render(p, ctx) {
      const s = ctx.settings("keyValueRow");
      return `<dl ${ctx.attrs("keyValueRow", p)}${p.ownPadding ? " data-own-padding" : ""}><dt ${ctx.look({ text: s.keyText })}${cutTo(p.keyMaxLines)}>${esc(p.key)}</dt><dd ${ctx.look({ text: p.layout === "stacked" && s.stackedText !== "auto" ? s.stackedText : s.valueText })}${cutTo(p.valueMaxLines, p.minScale)}>${esc(p.value)}</dd></dl>`;
    },
    attach(el) {
      fitKey(el);
      new ResizeObserver(() => fitKey(el)).observe(el);
      keepLines(el);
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
    settings: [{ key: "titleWeight", with: { titleText: "body" } }, { key: "bodyColor" }, { key: "outlineColor", with: { iconContainer: "outline" } }, { key: "lone", props: { body: "" } }],
    sample: { glyph: "bell", title: "Gentle reminders", body: "A nudge the evening before, and nothing after that." },
    wide: true,
    compare: [{}, { layout: "stacked", glyph: "globe", title: "Works offline", body: "Maps and tickets stay on your phone." }],
    render(p, ctx) {
      const s = ctx.settings("featureItem"), bare = s.iconContainer === "none";
      const box = bare ? {} : { fill: s.iconContainer === "surface" && p.tone === "success" ? "tint" : s.iconContainer, tone: p.tone, tinted: "featureItem", radius: s.radius, ...(s.iconContainer === "outline" && s.outlineColor === "faint" ? { line: "border" } : {}) };
      return `<div ${ctx.attrs("featureItem", p)}><span ${ctx.look({ class: "ds-featureItem-icon", ...box })}>${ctx.icon(p.glyph, bare ? "large" : "medium")}</span>`
        + `<span class="ds-featureItem-text"${p.textDirection === "content" ? ' dir="auto"' : ""}><span ${ctx.look({ class: "ds-featureItem-title", text: s.titleText })}>${esc(p.title)}</span><span ${ctx.look({ class: "ds-featureItem-body", text: s.bodyText })}>${esc(p.body)}</span></span></div>`;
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

  /* ---------- Table ---------- */
  /** The nearest ancestor that scrolls up and down, or the page. */
  const scrollerOf = (el) => { for (let x = el.parentElement; x && x !== document.body; x = x.parentElement) if (/auto|scroll/.test(getComputedStyle(x).overflowY)) return x; return document.scrollingElement; };
  const scaleOf = (el) => el.getBoundingClientRect().height / el.offsetHeight || 1;
  const PARTS = [["Ferry steps", "0.6 km", "8 min", "4 m"], ["Harbour light", "0.9 km", "12 min", "9 m"], ["Fish market", "1.4 km", "15 min", "6 m"]];
  const PART_COLUMNS = [{ label: "Part" }, { label: "Distance", align: "number" }, { label: "Time", align: "number" }, { label: "Climb", align: "number" }];
  define({
    id: "table",
    wide: true,
    sample: { columns: PART_COLUMNS, rows: PARTS, accessibilityLabel: "Parts of the walk" },
    extra: [{ title: "more columns than fit", items: [{ label: "", props: { columns: [...PART_COLUMNS, { label: "Surface" }, { label: "What to know" }], rows: PARTS.map((r, i) => [...r, ["Paved", "Stone, uneven", "Paved"][i], ["Steps at both ends", "Under water at a spring tide", "Closed on Mondays"][i]]) } }] }],
    compare: [{ state: "sorted" }],
    settings: [{ key: "container" }, { key: "radius", values: ["none", "md", "xl"], with: { container: "card" } }, { key: "stripes" }, { key: "headerFill" }, { key: "stroke", values: ["none", "hairline", "thick"] }],
    // `columns` are { label, align: "number", sortable }, `rows` lists of cells. A cell or a header may be { content }, HTML, in place of a string.
    // `sort` is { column, direction: "ascending" | "descending" }. A tap on a sortable header sends `ds-sort` with the one it asks for; the caller sorts.
    render(p, ctx) {
      const s = ctx.settings("table"), sorted = p.sort ?? (p.state === "sorted" ? { column: 1, direction: "ascending" } : undefined), columns = p.state === "sorted" && !p.sort ? p.columns.map((c) => ({ ...c, sortable: true })) : p.columns;
      const inside = (c) => (typeof c === "string" ? esc(c) : c?.content ?? esc(c?.label ?? "")), number = (i) => (columns[i]?.align === "number" ? " data-number" : "");
      const head = columns.map((c, i) => {
        const on = sorted?.column === i ? sorted.direction : undefined, glyph = c.sortable ? ctx.icon(on ? (on === "ascending" ? "chevronUp" : "chevronDown") : "chevronsUpDown", "small") : "";
        return `<th scope="col"${number(i)}${c.sortable ? ` aria-sort="${on || "none"}"` : ""}>${c.sortable ? `<button type="button" ${ctx.look({ class: "ds-table-sort", press: true })} data-column="${i}">${inside(c)}${glyph}</button>` : inside(c)}</th>`;
      }).join("");
      const row = (cells) => `<tr>${columns.map((_, i) => (i ? `<td${number(i)}>${inside(cells[i] ?? "")}</td>` : `<th scope="row"${number(i)}>${inside(cells[i] ?? "")}</th>`)).join("")}</tr>`;
      return `<div ${ctx.attrs("table", p, s.container === "card" ? { fill: "surface", stroke: s.stroke, radius: s.radius } : {})}><div class="ds-table-scroll" role="region" aria-label="${esc(p.accessibilityLabel ?? "")}">`
        + `<table aria-label="${esc(p.accessibilityLabel ?? "")}"><thead data-ds-text="${s.headerText}"><tr>${head}</tr></thead><tbody data-ds-text="${s.text}">${p.rows.map(row).join("")}</tbody></table></div></div>`;
    },
    attach(el) {
      const box = el.firstElementChild, table = box.firstElementChild, heads = [...table.tHead.rows[0].cells];
      /** Words in a column get at least this many times the text size, or their longest line when that is less. A word is never broken for it. */
      const LEAST = 6, ROOMY = 10, FIRST = 0.45, BESIDE = 8;
      const measure = () => {
        if (!el.clientWidth) return;
        el.setAttribute("data-measure", "");
        const natural = heads.map((h) => h.offsetWidth + 1), pad = heads.map((h) => { const c = getComputedStyle(h); return parseFloat(c.paddingInlineStart) + parseFloat(c.paddingInlineEnd); }), size = parseFloat(getComputedStyle(table.tBodies[0]).fontSize);
        el.removeAttribute("data-measure");
        const least = (most) => heads.forEach((h, i) => { h.style.minInlineSize = h.dataset.number === undefined ? `${Math.min(natural[i], size * (i ? most : LEAST) + pad[i])}px` : ""; });
        least(LEAST);
        el.style.setProperty("--first", "none");
        el.removeAttribute("data-over");
        el.removeAttribute("data-loose");
        const over = table.offsetWidth > box.clientWidth + 1;
        el.toggleAttribute("data-over", over);
        if (over) { least(ROOMY); el.style.setProperty("--first", `${Math.round(box.clientWidth * FIRST)}px`); } // It scrolls anyway, so words get more room.
        // The first column stays while it leaves at least BESIDE times the text size for the others.
        if (over && box.clientWidth - heads[0].offsetWidth < size * BESIDE) { el.setAttribute("data-loose", ""); el.style.setProperty("--first", `${box.clientWidth}px`); }
        if (over) box.tabIndex = 0; else box.removeAttribute("tabindex");
        follow();
      };
      // A box that scrolls sideways is a scroller of its own, so the header cannot stick to the page. It is moved along instead.
      const outer = scrollerOf(el), page = outer === document.scrollingElement;
      const follow = () => {
        const covered = (parseFloat(getComputedStyle(el).getPropertyValue("--ds-pinned-top")) || 0) * (page ? 1 : scaleOf(outer)), top = (page ? 0 : outer.getBoundingClientRect().top) + covered, gone = (top - table.getBoundingClientRect().top) / scaleOf(el), most = table.offsetHeight - table.tHead.offsetHeight - (table.tBodies[0].lastElementChild?.offsetHeight ?? 0);
        el.style.setProperty("--pull", `${el.hasAttribute("data-over") ? Math.max(0, Math.min(gone, most)) : 0}px`);
      };
      measure();
      new ResizeObserver(measure).observe(el);
      (page ? document : outer).addEventListener("scroll", follow, { passive: true });
      box.addEventListener("scroll", () => el.toggleAttribute("data-moved", Math.abs(box.scrollLeft) > 0), { passive: true });
      el.addEventListener("click", (e) => {
        const button = e.target.closest(".ds-table-sort");
        if (button) el.dispatchEvent(new CustomEvent("ds-sort", { bubbles: true, detail: { column: +button.dataset.column, direction: button.parentElement.ariaSort === "ascending" ? "descending" : "ascending" } }));
      });
    },
  });

  /* ---------- Tree Row ---------- */
  /** One line cut in its middle keeps the end of the name, and one cut at its start the end of the path. README, Tree Row. */
  const cutLine = (words, lines, cut) => {
    if (lines !== 1 || !["middle", "start"].includes(cut)) return { attributes: cutTo(lines), inside: esc(words) };
    if (cut === "start") return { attributes: ' data-cut="start"', inside: `<bdi>${esc(words)}</bdi>` };
    const letters = [...words], tail = Math.min(10, Math.floor(letters.length / 2));
    return { attributes: ' data-cut="middle"', inside: `<span>${esc(letters.slice(0, -tail || undefined).join(""))}</span><span>${esc(tail ? letters.slice(-tail).join("") : "")}</span>` };
  };
  const shelf = [{ glyph: "folder", title: "Weekend walks", open: true, items: [{ glyph: "pin", title: "Harbour and back" }, { glyph: "folder", title: "With the dog", open: true, items: [{ glyph: "pin", title: "Canal at dusk" }, { glyph: "pin", title: "Lake shore" }] }] }, { glyph: "folder", title: "Rainy days", items: [{ glyph: "pin", title: "Old town loop" }] }];
  define({
    id: "treeRow",
    wide: true,
    sample: { glyph: "folder", title: "Weekend walks", depth: 0 },
    compare: [{}, { kind: "leaf", glyph: "pin", title: "Harbour and back", subtitle: "Three of them near the water" }],
    extra: [
      { title: "a tree", items: [{ label: "try it", props: { rows: shelf, accessibilityLabel: "Collections" } }] },
      { title: "depth", items: [0, 1, 2, 6].map((depth) => ({ label: String(depth), props: { kind: "leaf", glyph: "pin", title: "Harbour and back", depth } })) },
      { title: "subtitle, tag, dimmed", items: [{ label: "subtitle", props: { kind: "leaf", glyph: "pin", title: "Harbour and back", subtitle: "Weekend walks / With the dog / Before the rain", subtitleMaxLines: 1, subtitleCut: "start" } }, { label: "dimmed, tag", props: { title: "Closed for winter", dimmed: true, tag: "closed" } }, { label: "titleCut: middle", props: { kind: "leaf", glyph: "pin", title: "Everything we want to walk before the autumn storms, part two", titleMaxLines: 1, titleCut: "middle" } }] },
      { title: "trailing, long title", items: [{ label: "", make: (ctx) => ({ title: "Everything we want to walk before the autumn storms", trailing: ctx.render("badge", { kind: "count", count: 3, tone: "neutral" }) }) }] },
    ],
    settings: ["subtitleText", "subtitleColor"].map((key) => ({ key, props: { subtitle: "Three of them near the water" }, ...(key === "subtitleColor" ? { values: ["textMuted"] } : {}) })).concat([{ key: "chevronColor" }, { key: "glyphColor" }, { key: "indentLimit", props: { title: "Harbour", depth: 14 } }], ["indicator", "indent", "guide"].map((key) => ({ key, props: { rows: shelf } })), [{ key: "selected", props: { kind: "leaf", state: "selected" } }, { key: "radius", props: { kind: "leaf", state: "selected" }, values: ["none", "md", "full"] }, { key: "press", props: { kind: "leaf", state: "pressed" } }]),
    // One row, or with `rows` a whole tree of { glyph, tone, title, trailing, items, open, selected }. `trailing` is HTML that only shows something.
    // A tap on a branch opens or closes it; a tap on a leaf is the caller's.
    render(p, ctx) {
      const s = ctx.settings("treeRow"), chevron = `<span class="ds-tree-chevron">${ctx.icon("chevronRight", "small")}</span>`;
      const node = (n, depth, at, of) => {
        const branch = n.branch ?? !!n.items, state = n.pressed ? "pressed" : n.selected ? "selected" : "";
        const open = branch && !!n.open;
        const name = cutLine(n.title, n.titleMaxLines, n.titleCut), under = cutLine(n.subtitle ?? "", n.subtitleMaxLines, n.subtitleCut), title = `<span class="ds-tree-title"${name.attributes}>${name.inside}</span>`;
        const busy = n.loading ? `<span class="ds-tree-busy" aria-hidden="true">${ctx.render("spinner", { size: "small", tone: "muted" })}</span>` : "";
        return `<button type="button" role="treeitem" tabindex="-1" ${ctx.look({ class: "ds-tree-row", text: s.text, press: true })} style="--depth:${depth}" aria-level="${depth + 1}" aria-posinset="${at}" aria-setsize="${of}"${branch ? ` aria-expanded="${open}"` : ""}${state ? ` data-state="${state}"` : ""}${n.selected ? ' aria-selected="true"' : ""}${n.dimmed ? " data-dimmed" : ""}${n.subtitle ? " data-two" : ""}${n.accessibilityLabel ? ` aria-label="${esc(n.accessibilityLabel)}"` : ""}${n.loadingLabel && n.loading ? ` aria-description="${esc(n.loadingLabel)}"` : ""}>`
          + (s.indicator === "start" ? (branch ? chevron : '<span class="ds-tree-chevron"></span>') : "") + (n.leading ? `<span class="ds-tree-leading">${n.leading}</span>` : n.glyph ? `<span class="ds-tree-glyph"${n.tone ? ` data-tone="${n.tone}"` : ""}>${ctx.icon(n.glyph, "medium", n.tone ? "solid" : "onGlass")}</span>` : "")
          + `${n.subtitle ? `<span class="ds-tree-words">${title}<span ${ctx.look({ class: "ds-tree-subtitle", text: s.subtitleText })}${under.attributes}>${under.inside}</span></span>` : title}${n.tagContent ?? (n.tag ? ctx.render("tag", { label: n.tag, size: "small" }) : "")}${n.trailing ? `<span class="ds-tree-trailing">${n.trailing}</span>` : ""}${busy}${s.indicator === "end" && branch ? chevron : ""}</button>`
          + (n.items ? `<div class="ds-tree-under" role="none" style="--depth:${depth}"><div role="none">${n.items.map((x, i) => node(x, depth + 1, i + 1, n.items.length)).join("")}</div></div>` : "");
      };
      const rows = p.rows ?? [{ ...p, branch: p.kind === "branch", open: p.state === "expanded", selected: p.state === "selected", pressed: p.state === "pressed", loading: p.state === "loading" }];
      return `<div ${ctx.attrs("treeRow", { ...p, state: undefined })} role="tree"${p.rows && p.accessibilityLabel ? ` aria-label="${esc(p.accessibilityLabel)}"` : ""}>${rows.map((n, i) => node(n, p.rows ? 0 : p.depth, i + 1, rows.length)).join("")}</div>`;
    },
    attach(tree) {
      const all = [...tree.querySelectorAll(".ds-tree-row")], seen = () => all.filter((x) => !x.closest(".ds-tree-row[aria-expanded=false] + .ds-tree-under"));
      const stop = (row) => all.forEach((x) => { x.tabIndex = x === row ? 0 : -1; });
      const open = (row, on) => {
        row.ariaExpanded = String(on);
        const under = row.nextElementSibling;
        if (!on && under?.contains(document.activeElement)) row.focus(); // What had focus is gone.
        if (!seen().includes(all.find((x) => x.tabIndex === 0))) stop(row);
      };
      stop(all.find((x) => x.ariaSelected === "true" && seen().includes(x)) ?? all[0]);
      tree.addEventListener("focusin", (e) => { const row = e.target.closest(".ds-tree-row"); if (row) stop(row); });
      tree.addEventListener("click", (e) => { const row = e.target.closest(".ds-tree-row[aria-expanded]"); if (row) open(row, row.ariaExpanded !== "true"); });
      let typed = "", typing;
      tree.addEventListener("keydown", (e) => {
        const row = e.target.closest(".ds-tree-row"), list = seen(), at = list.indexOf(row), flip = getComputedStyle(tree).direction === "rtl";
        if (!row || e.metaKey || e.ctrlKey || e.altKey) return;
        const inward = flip ? "ArrowLeft" : "ArrowRight", outward = flip ? "ArrowRight" : "ArrowLeft", parent = row.parentElement.closest(".ds-tree-under")?.previousElementSibling;
        let to;
        if (e.key === "ArrowDown") to = list[at + 1]; else if (e.key === "ArrowUp") to = list[at - 1]; else if (e.key === "Home") to = list[0]; else if (e.key === "End") to = list.at(-1);
        else if (e.key === inward) { if (row.ariaExpanded === "false") open(row, true); else if (row.ariaExpanded === "true") to = row.nextElementSibling?.querySelector(".ds-tree-row"); }
        else if (e.key === outward) { if (row.ariaExpanded === "true") open(row, false); else to = parent; }
        else if (e.key.length === 1 && e.key !== " ") {
          clearTimeout(typing);
          typing = setTimeout(() => { typed = ""; }, 700);
          typed += e.key.toLowerCase();
          to = [...list.slice(typed.length > 1 ? at : at + 1), ...list].find((x) => x.querySelector(".ds-tree-title").textContent.toLowerCase().startsWith(typed));
        } else return;
        e.preventDefault();
        to?.focus();
      });
    },
    keep: { read: (el) => [...el.querySelectorAll(".ds-tree-row")].map((x) => x.ariaExpanded), write: (el, was) => el.querySelectorAll(".ds-tree-row").forEach((x, i) => { if (was[i]) x.ariaExpanded = was[i]; }) },
  });

  /* ---------- Reorderable List ---------- */
  const STOPS = ["Ferry steps", "Harbour light", "Fish market", "Corner bakery"].map((title) => ({ title }));
  /** How near an edge of the scroll area the list begins to scroll by itself, and how fast at the edge, in units and units a second. */
  const NEAR = 64, FAST = 720, HOLD = 500, SLIP = 10;
  /** What a screen reader is told. A caller passes its own words. */
  const SAY = { handle: "Move {name}", lifted: "{name} picked up, {at} of {of}", moved: "{at} of {of}", dropped: "{name} is now {at} of {of}", cancelled: "{name} is back at {at} of {of}" };
  define({
    id: "reorderableList",
    wide: true,
    sample: { rows: STOPS, accessibilityLabel: "Stops" },
    settings: [{ key: "handle" }, { key: "separator" }, ...["liftFill", "place"].map((key) => ({ key, props: { state: "lifted" } })), { key: "liftElevation", props: { state: "lifted" }, values: ["none", "low", "high"] }, { key: "liftStroke", props: { state: "lifted" }, values: ["none", "thin", "thick"] }, { key: "liftRadius", props: { state: "lifted" }, values: ["none", "md", "xl"] }],
    extra: [{ title: "rows of two lines, with a leading icon", items: [{ label: "", props: { rows: [["Ferry steps", "Start here"], ["Harbour light", "Ring the bell"], ["Fish market", "Closed on Mondays"]].map(([title, subtitle]) => ({ title, subtitle, lines: "two", leading: "icon", leadingContent: "pin" })) } }] }],
    // `rows` are List Item props. A new order sends `ds-reorder` with { from, to }. `say` replaces the words a screen reader hears.
    render(p, ctx) {
      const s = ctx.settings("reorderableList"), say = { ...SAY, ...p.say }, held = p.state === "lifted" ? 1 : -1;
      const row = (r, i) => `<div class="ds-reorder-item" role="listitem" data-i="${i}" data-name="${esc(r.title)}"${i === held ? " data-lifted" : ""}><div ${ctx.look({ class: "ds-reorder-face", fill: s.liftFill === "tonal" ? "soft" : "raised", stroke: s.liftStroke, radius: s.liftRadius, elevation: s.liftElevation })}><div class="ds-reorder-row">${ctx.render("listItem", r)}</div>`
        + `<button type="button" ${ctx.look({ class: "ds-reorder-handle", press: true })} aria-label="${esc(say.handle.replace("{name}", r.title))}" aria-pressed="false">${ctx.icon(s.handle === "bars" ? "menu" : "grip")}</button></div></div>`;
      return `<div ${ctx.attrs("reorderableList", p)} role="list" aria-label="${esc(p.accessibilityLabel ?? "")}" data-say="${esc(JSON.stringify(say))}"><div class="ds-reorder-place" role="none"${held < 0 ? " hidden" : ""}></div>${p.rows.map(row).join("")}<span class="ds-reorder-live" role="status"></span></div>`;
    },
    attach(el) {
      const words = JSON.parse(el.dataset.say), live = el.querySelector(".ds-reorder-live"), place = el.querySelector(".ds-reorder-place"), still = window.DSLibrary.parts.still;
      const items = () => [...el.querySelectorAll(":scope > .ds-reorder-item")], faceOf = (x) => x.firstElementChild;
      const tell = (what, item) => { live.textContent = words[what].replace("{name}", item.dataset.name).replace("{at}", items().indexOf(item) + 1).replace("{of}", items().length); };
      const done = (item, from) => { const to = items().indexOf(item); if (to !== from) el.dispatchEvent(new CustomEvent("ds-reorder", { bubbles: true, detail: { from, to } })); };
      /** Puts `item` at `to` by moving the others, so that it keeps focus. */
      const put = (item, to) => { const list = items(), at = list.indexOf(item); if (to > at) list.slice(at + 1, to + 1).forEach((x) => item.before(x)); else list.slice(to, at).reverse().forEach((x) => item.after(x)); };
      const showPlace = (top, height) => { place.hidden = false; place.style.insetBlockStart = `${top}px`; place.style.blockSize = `${height}px`; };
      const drawn = items().find((x) => x.hasAttribute("data-lifted"));
      if (drawn) new ResizeObserver(() => showPlace(drawn.offsetTop, drawn.offsetHeight)).observe(el);

      /* By pointer: at once on the handle, after a long press anywhere else on a row. */
      let drag, wait;
      const lift = (item, e) => {
        const list = items(), outer = scrollerOf(el), page = outer === document.scrollingElement;
        drag = { item, id: e.pointerId, list, from: list.indexOf(item), to: list.indexOf(item), tops: list.map((x) => x.offsetTop), tall: list.map((x) => x.offsetHeight), y: e.clientY, startY: e.clientY, outer, page, startScroll: outer.scrollTop, k: scaleOf(el), time: performance.now() };
        item.dataset.lifted = "";
        el.dataset.state = "lifted";
        try { el.setPointerCapture(e.pointerId); } catch { /* The finger is already up. */ }
        tell("lifted", item);
        follow();
        drag.frame = requestAnimationFrame(tick);
      };
      const follow = () => {
        const { from, tops, tall, list } = drag, last = list.length - 1, own = tops[from];
        const by = Math.max(tops[0] - own, Math.min(tops[last] + tall[last] - own - tall[from], (drag.y - drag.startY) / drag.k + drag.outer.scrollTop - drag.startScroll));
        // It takes the place of a row once it covers more than half of it.
        let to = from;
        while (to < last && own + by + tall[from] > tops[to + 1] + tall[to + 1] / 2) to++;
        while (to > 0 && to <= from && own + by < tops[to - 1] + tall[to - 1] / 2) to--;
        faceOf(drag.item).style.translate = `0 ${by}px`;
        list.forEach((x, i) => { if (i !== from) faceOf(x).style.translate = i > from && i <= to ? `0 ${-tall[from]}px` : i < from && i >= to ? `0 ${tall[from]}px` : ""; });
        if (to !== drag.to) { drag.to = to; live.textContent = words.moved.replace("{at}", to + 1).replace("{of}", list.length); }
        drag.at = to > from ? tops[to] + tall[to] - tall[from] : tops[to];
        showPlace(drag.at, tall[from]);
      };
      const tick = (now) => {
        if (!drag) return;
        const box = drag.page ? { top: 0, bottom: innerHeight } : drag.outer.getBoundingClientRect(), k = drag.k, room = Math.min(NEAR * k, (box.bottom - box.top) / 4), foot = box.bottom - (parseFloat(getComputedStyle(drag.outer).scrollPaddingBlockEnd) || 0) * k;
        const near = drag.y < box.top + room ? -(box.top + room - drag.y) / room : drag.y > foot - room ? (drag.y - foot + room) / room : 0;
        if (near) { drag.outer.scrollTop += Math.max(-1, Math.min(1, near)) * FAST * Math.min(50, now - drag.time) / 1000; follow(); }
        drag.time = now;
        drag.frame = requestAnimationFrame(tick);
      };
      const drop = (cancelled) => {
        const { item, from, list, at, tops, frame } = drag, to = cancelled ? from : drag.to, face = faceOf(item), was = face.style.translate;
        cancelAnimationFrame(frame);
        drag = undefined;
        place.hidden = true;
        const settle = () => {
          list.forEach((x) => { faceOf(x).style.translate = ""; });
          delete item.dataset.lifted;
          el.dataset.state = "resting";
          put(item, to);
          tell(cancelled ? "cancelled" : "dropped", item);
          if (!cancelled) done(item, from);
        };
        if (still()) { settle(); return; }
        if (cancelled) list.forEach((x, i) => { if (i !== from) faceOf(x).style.translate = ""; });
        const time = parseFloat(getComputedStyle(el).getPropertyValue("--ds-motion-standard"));
        el.inert = true;
        face.animate([{ translate: was }, { translate: `0 ${(cancelled ? tops[from] : at) - tops[from]}px` }], { duration: time, easing: "ease-out", fill: "forwards" }).finished.then((a) => { el.toggleAttribute("data-settled", true); settle(); a.cancel(); el.inert = false; faceOf(item).lastElementChild.focus({ preventScroll: true }); requestAnimationFrame(() => el.removeAttribute("data-settled")); });
      };
      let swallow = false, from;
      el.addEventListener("pointerdown", (e) => {
        const item = e.target.closest(".ds-reorder-item");
        swallow = false;
        if (!item || e.button || drag || el.querySelector("[data-carried]")) return;
        if (e.target.closest(".ds-reorder-handle")) { e.preventDefault(); e.target.closest(".ds-reorder-handle").focus({ preventScroll: true }); lift(item, e); return; }
        if (e.isSpent) return;
        from = [e.clientX, e.clientY];
        wait = setTimeout(() => { swallow = true; lift(item, e); }, HOLD);
      });
      el.addEventListener("pointermove", (e) => {
        if (drag?.id === e.pointerId) { drag.y = e.clientY; follow(); return; }
        if (from && Math.hypot(e.clientX - from[0], e.clientY - from[1]) > SLIP) clearTimeout(wait);
      });
      for (const type of ["pointerup", "pointercancel"]) el.addEventListener(type, (e) => { clearTimeout(wait); if (drag?.id === e.pointerId) drop(type === "pointercancel"); });
      el.addEventListener("touchmove", (e) => { if (drag) e.preventDefault(); }, { passive: false });
      el.addEventListener("contextmenu", (e) => { if (drag) e.preventDefault(); });
      el.addEventListener("click", (e) => { if (swallow) { e.preventDefault(); e.stopPropagation(); } swallow = false; }, { capture: true });

      /* By keyboard, on the handle: Space or Return picks the row up and puts it down, the arrows move it, Escape puts it back. */
      let carried;
      const release = (cancelled) => {
        const { item, start, handle } = carried;
        carried = undefined;
        if (cancelled) put(item, start);
        delete item.dataset.lifted;
        delete item.dataset.carried;
        handle.ariaPressed = "false";
        el.dataset.state = "resting";
        tell(cancelled ? "cancelled" : "dropped", item);
        if (!cancelled) done(item, start);
      };
      el.addEventListener("keydown", (e) => {
        if (drag && e.key === "Escape") { e.preventDefault(); e.stopPropagation(); drop(true); return; }
        const handle = e.target.closest(".ds-reorder-handle"), item = handle?.closest(".ds-reorder-item");
        if (!handle) return;
        if (e.key === " " || e.key === "Enter") {
          e.preventDefault();
          if (carried) { release(false); return; }
          carried = { item, handle, start: items().indexOf(item) };
          item.dataset.lifted = item.dataset.carried = "";
          handle.ariaPressed = "true";
          el.dataset.state = "lifted";
          tell("lifted", item);
        } else if (carried && e.key === "Escape") { e.preventDefault(); e.stopPropagation(); release(true); } else if (carried) {
          const list = items(), at = list.indexOf(item), to = { ArrowUp: at - 1, ArrowDown: at + 1, Home: 0, End: list.length - 1 }[e.key];
          if (to === undefined) return;
          e.preventDefault();
          if (!list[to] || to === at) return;
          put(item, to);
          window.DSLibrary.focus.reveal();
          tell("moved", item);
        }
      });
      el.addEventListener("focusout", (e) => { if (carried && !carried.item.contains(e.relatedTarget)) release(false); });
      el.order = { read: () => items().map((x) => x.dataset.i), write: (was) => { const by = new Map(items().map((x) => [x.dataset.i, x])); was.forEach((i) => live.before(by.get(i))); } };
    },
    keep: { read: (el) => el.order?.read(), write: (el, was) => { if (was?.length === el.order?.read().length) el.order.write(was); } },
  });
})();
