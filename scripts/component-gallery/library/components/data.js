// Cards and data display. Recipe: ../README.md
(() => {
  const { define, esc, components, cutTo } = window.DSLibrary;

  let serial = 0;
  const withStyle = (attributes, css) => (!css ? attributes : attributes.includes('style="') ? attributes.replace('style="', `style="${css};`) : `${attributes} style="${css}"`);

  /* ---------- Card ---------- */
  define({
    id: "card",
    settings: [{ key: "fill" }, { key: "line" }, { key: "outset", values: ["none", "sm", "lg"] }, { key: "strokePlace", with: { stroke: "thick" } }],
    sample: { title: "Cabin by the lake", body: "Sleeps four, with a stove and a small boat." },
    wide: true,
    extra: [
      { title: "actions", items: [{ label: "with buttons", props: { emphasis: "raised", actions: [{ label: "Book" }, { label: "Save", emphasis: "secondary" }] } }] },
      { title: "pressable", items: [{ label: "try it", props: { emphasis: "raised", pressable: true, body: "Press anywhere on this card." } }] },
    ],
    compare: [{ emphasis: "raised", media: "top", actions: [{ label: "Book" }, { label: "Save", emphasis: "secondary" }] }, { emphasis: "plain", title: "Plain" }, { emphasis: "tonal", title: "Tonal" }],
    // `mediaContent` and `content` are HTML; `content` sits between the body and the actions. `actions` is HTML or a list of Button props. `pressable` turns the title into a button that covers the
    // card, so buttons inside stay buttons of their own.
    render(p, ctx) {
      const s = ctx.settings("card"), raised = p.emphasis === "raised", off = p.state === "disabled";
      const look = { fill: { plain: s.fill, raised: "raised", tonal: "tonal" }[p.emphasis], stroke: s.stroke, radius: s.radius, elevation: raised ? s.elevation : "none", press: p.pressable || p.state === "pressed" };
      const media = p.media === "top" ? `<div class="ds-card-media">${p.mediaContent ?? `<span class="ds-card-placeholder">${ctx.icon("image", "large")}</span>`}</div>` : "";
      const title = !p.title ? "" : p.pressable ? `<button type="button" ${ctx.look({ class: "ds-card-hit", text: "heading" })}${off ? " disabled" : ""}>${esc(p.title)}</button>` : `<span ${ctx.look({ text: "heading" })}>${esc(p.title)}</span>`;
      const buttons = Array.isArray(p.actions) ? p.actions.map((a) => ctx.render("button", { size: "compact", ...a })).join("") : p.actions;
      return `<div ${ctx.attrs("card", p, look)}>${media}<div class="ds-card-content">${title}${p.body ? `<span ${ctx.look({ class: "ds-card-body", text: "body" })}>${esc(p.body)}</span>` : ""}`
        + `${p.content ? `<div class="ds-card-slot">${p.content}</div>` : ""}${buttons ? `<div class="ds-card-actions"${off ? " inert" : ""}>${buttons}</div>` : ""}</div></div>`;
    },
  });

  /* ---------- Tag ---------- */
  define({
    id: "tag",
    sample: { label: "Draft" },
    settings: [{ key: "fill", props: { tone: "success" } }, { key: "weight" }, { key: "weightSmall", props: { size: "small" } }, { key: "neutralColor" }, { key: "neutralColorSmall", values: ["text", "textMuted"], props: { size: "small" } }, { key: "labelCut", props: { label: "Everything the harbour choir sang between spring and autumn", maxLines: 1 } }],
    extra: [{ title: "size: small", items: ["neutral", "accent", "success", "warning", "danger", "info"].map((tone) => ({ label: tone, props: { tone, size: "small" } })) }, { title: "maxLines: 1", items: [{ label: "", props: { label: "Everything the harbour choir sang between spring and autumn", maxLines: 1 } }] }, { title: "leading icon", items: [{ label: "success", props: { tone: "success", label: "Paid", leadingIcon: "check" } }, { label: "danger", props: { tone: "danger", label: "Late", leadingIcon: "clock" } }] }, { title: "icon only", items: ["success", "warning", "danger"].map((tone, i) => ({ label: tone, props: { tone, label: "", leadingIcon: ["check", "clock", "close"][i], accessibilityLabel: ["On time", "Running late", "Cancelled"][i] } })) }],
    compare: [{}, { tone: "accent", label: "New" }, { tone: "success", label: "Paid", leadingIcon: "check" }, { tone: "danger", label: "Late" }],
    // With an empty `label` the tag is a round or square mark, named by `accessibilityLabel`.
    render(p, ctx) {
      const s = ctx.settings("tag"), bare = !p.label, small = p.size === "small", weight = small ? s.weightSmall : s.weight, quiet = p.tone === "neutral" && s.fill !== "solid" ? (small ? s.neutralColorSmall : s.neutralColor) : "text";
      return `<span ${ctx.attrs("tag", p, { fill: s.fill, tone: p.tone, stroke: s.stroke, radius: s.radius, text: small ? s.textSmall : s.text })}${weight === "auto" ? "" : ` data-weight="${weight}"`}${quiet === "text" ? "" : ` data-ink="${quiet}"`}${bare ? ` data-bare role="img" aria-label="${esc(p.accessibilityLabel)}"` : ""}>${p.leadingIcon ? ctx.icon(p.leadingIcon, "small") : ""}${bare ? "" : `<span${cutTo(p.maxLines)}>${esc(p.label)}</span>`}</span>`;
    },
  });

  /* ---------- Badge ---------- */
  const MOST = 99;
  define({
    id: "badge",
    sample: { count: 3, glyph: "check" },
    extra: [
      { title: "counts", items: [1, 24, 128].map((count) => ({ label: String(count), props: { kind: "count", count } })) },
      { title: "glyph tones", items: ["danger", "accent", "neutral", "info"].map((tone, i) => ({ label: tone, props: { kind: "glyph", tone, glyph: ["close", "check", "pin", "plus"][i] } })) },
      { title: "count tones", items: ["danger", "accent", "neutral", "info"].map((tone) => ({ label: tone, props: { kind: "count", tone } })) },
    ],
    compare: [{ kind: "dot" }, { kind: "count" }, { kind: "count", count: 128, tone: "accent" }, { kind: "count", count: 12, tone: "neutral" }, { kind: "glyph", glyph: "plus", tone: "accent" }],
    render(p, ctx) {
      const s = ctx.settings("badge"), dot = p.kind === "dot", glyph = p.kind === "glyph", name = p.accessibilityLabel ?? (dot ? "New" : "");
      return `<span ${ctx.attrs("badge", p, { fill: "solid", tone: p.tone, stroke: glyph ? "none" : s.stroke, radius: glyph ? "full" : s.radius, text: s.text })}${dot || glyph ? (name ? ` role="img" aria-label="${esc(name)}"` : ' aria-hidden="true"') : ""}>${dot ? "" : glyph ? ctx.icon(p.glyph, "mini") : `<span dir="ltr">${p.count > MOST ? `${MOST}+` : esc(p.count)}</span>`}</span>`;
    },
  });

  const PREVIEW = '<span style="display:block;block-size:56px;inline-size:100%;border-radius:10px;background:var(--ds-color-surfaceSunken)"></span>';
  /* ---------- Selectable Card ---------- */
  define({
    id: "selectableCard",
    sample: { glyph: "home", title: "Cabin", body: "Quiet, by the water" },
    wide: true,
    compare: [{ name: "compare", state: "selected" }, { name: "compare", glyph: "moon", title: "Tent", body: "Under the pines" }],
    settings: [{ key: "mark", props: { state: "selected" } }, { key: "titleWeight", with: { titleText: "body" } }, { key: "press", props: { state: "pressed" } }, { key: "bodyColor", values: ["textMuted"] }, { key: "ringColor", values: ["borderControl"], with: { mark: "radio" } }, { key: "previewPlace", props: { preview: PREVIEW } }, { key: "tagGap", props: { tag: "Free this weekend", title: "Cabin beside the northern lake" } }],
    extra: [{ title: "pick one", items: [
      { label: "", props: { name: "stay", state: "selected" } },
      { label: "", props: { name: "stay", glyph: "globe", title: "Hostel", body: "In the middle of town" } },
      { label: "", props: { name: "stay", glyph: "moon", title: "Tent", body: "Under the pines" } },
    ] }, { title: "preview and tag", items: [{ label: "", props: { state: "selected", preview: PREVIEW, tag: "New" } }] }],
    // `preview` is HTML of the caller's, and `tagContent` HTML in place of the small Tag that `tag` draws.
    // A native radio button inside a label. Cards with the same `name` are one set of choices.
    render(p, ctx) {
      const s = ctx.settings("selectableCard"), name = p.name ? `ds-${p.name}-${ctx.style.id}` : `ds-choice-${++serial}`;
      const look = { fill: s.fill, stroke: s.stroke, radius: ctx.corner("selectableCard"), elevation: s.elevation, press: s.press === "auto" };
      const tag = p.tagContent ?? (p.tag ? ctx.render("tag", { label: p.tag, tone: p.tagTone ?? "neutral", size: "small" }) : ""), title = `<span ${ctx.look({ class: "ds-selectableCard-title", text: s.titleText })}${cutTo(p.titleMaxLines)}>${esc(p.title)}</span>`;
      return `<label ${ctx.attrs("selectableCard", p, look)}><input type="radio" name="${esc(name)}"${p.accessibilityLabel ? ` aria-label="${esc(p.accessibilityLabel)}"` : ""}${p.state === "selected" ? " checked" : ""}${p.state === "disabled" ? " disabled" : ""}>`
        + `${s.mark === "radio" ? '<span class="ds-selectableCard-ring"></span>' : ""}${p.glyph ? ctx.icon(p.glyph) : ""}<span class="ds-selectableCard-text">${tag ? `<span class="ds-selectableCard-line">${title}${tag}</span>` : title}${p.body ? `<span ${ctx.look({ class: "ds-selectableCard-body", text: s.bodyText })}${cutTo(p.bodyMaxLines)}>${esc(p.body)}</span>` : ""}</span>`
        + `${s.mark === "check" ? `<span class="ds-selectableCard-chosen">${ctx.icon("check")}</span>` : s.mark === "auto" && s.selected === "check" ? `<span class="ds-selectableCard-check">${ctx.icon("check", "small")}</span>` : ""}${p.preview ? `<span class="ds-selectableCard-preview">${p.preview}</span>` : ""}</label>`;
    },
    attach: (el) => !el.querySelector(".ds-selectableCard-preview") && window.DSLibrary.giveWay(el, { before: ":scope > .ds-glyph", words: ".ds-selectableCard-text", after: ".ds-selectableCard-check" }),
  });

  /* ---------- Stat Tile ---------- */
  define({
    id: "statTile",
    sample: { label: "Distance", value: "42 km", delta: "12%" },
    compare: [{ trend: "up" }, { label: "Stops", value: "7", trend: "down", delta: "2" }, { detail: "Two more than last week" }],
    settings: [{ key: "labelColor", values: ["textMuted"] }, { key: "detailText", props: { detail: "Two more than last week" } }, { key: "unitOrder" }],
    extra: [{ title: "detail", items: [{ label: "", props: { detail: "Two more than last week" } }] }],
    render(p, ctx) {
      const s = ctx.settings("statTile"), up = p.trend === "up";
      const delta = p.trend === "none" || !p.delta ? "" : `<span role="img" aria-label="${up ? "Up" : "Down"} ${esc(p.delta)}" ${ctx.look({ class: "ds-statTile-delta", text: "labelSmall" })}>${ctx.icon(up ? "chevronUp" : "chevronDown", "small")}<span dir="auto">${esc(p.delta)}</span></span>`;
      return `<div ${ctx.attrs("statTile", p, { fill: s.fill, stroke: s.stroke, radius: s.radius, elevation: s.elevation })}><span ${ctx.look({ class: "ds-statTile-label", text: s.labelText })}${cutTo(p.labelMaxLines)}>${esc(p.label)}</span>`
        + `<span class="ds-statTile-line"><span ${ctx.look({ class: "ds-statTile-value", text: s.valueText })}${cutTo(p.valueMaxLines, p.minScale)}>${esc(p.value)}</span>${delta}</span>${p.detail ? `<span ${ctx.look({ class: "ds-statTile-detail", text: s.detailText })}${cutTo(p.detailMaxLines)}>${esc(p.detail)}</span>` : ""}</div>`;
    },
  });

  /* ---------- Meter ---------- */
  define({
    id: "meter",
    sample: { value: 0.62, label: "Storage" },
    wide: true,
    extra: [{ title: "segment tones", items: ["success", "warning", "danger"].map((tone, i) => ({ label: tone, props: { kind: "segments", tone, value: [0.25, 0.75, 1][i] } })) }, { title: "segments: 4", items: [{ label: "valueText", props: { kind: "segments", segments: 4, value: 0.75, label: "Checklist", valueText: "3 of 4" } }, { label: "no value", props: { kind: "segments", segments: 4, value: 0.5, label: "2 of 4 · Pack the tent", valueText: "" } }] }],
    settings: ["rowText", "rowSplit", "unitOrder"].map((key) => ({ key, props: { layout: "row", valueText: key === "unitOrder" ? "12 m" : "12" } })),
    compare: [{}, { kind: "segments", value: 0.38, label: "Battery" }, { tone: "danger", value: 0.92, label: "Data" }],
    // `value` is a fraction from 0 to 1, as in Progress Bar. `segments` is how many dashes; `valueText` stands in for the percentage, "" for none.
    render(p, ctx) {
      const count = Math.max(1, Math.round(p.segments ?? 8)), s = ctx.settings("meter"), tone = p.tone === "accent" ? s.color : p.tone, value = Math.round(Math.min(1, Math.max(0, p.value)) * 100);
      const track = { fill: "sunken", stroke: s.stroke, radius: s.radius }, lit = Math.round(Math.min(1, Math.max(0, p.value)) * count);
      const bar = p.kind === "bar"
        ? `<span ${ctx.look({ class: "ds-meter-track", ...track })}><span class="ds-meter-fill" data-fill="${tone}"${p.value > 0 ? "" : " data-none"} style="--value:${value}%"></span></span>`
        : `<span class="ds-meter-segments">${Array.from({ length: count }, (_, i) => `<span ${ctx.look({ class: "ds-meter-track", ...track })}>${i < lit ? `<span class="ds-meter-fill" data-fill="${tone}" style="--value:100%"></span>` : ""}</span>`).join("")}</span>`;
      const amount = `<span ${ctx.look({ class: "ds-meter-value", text: "caption" })}${p.layout === "row" ? ' aria-hidden="true"' : ""}>${esc(p.valueText ?? `${value}%`)}</span>`;
      return `<div ${ctx.attrs("meter", p)} role="meter" aria-label="${esc(p.label)}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${value}"${p.valueText ? ` aria-valuetext="${esc(p.valueText)}"` : ""}><span class="ds-meter-head" aria-hidden="true"><span ${ctx.look({ class: "ds-meter-label", text: p.layout === "row" ? s.rowText : "label" })}>${esc(p.label)}</span>${p.layout === "row" ? "" : amount}</span>${bar}${p.layout === "row" ? amount : ""}</div>`;
    },
  });

  /* ---------- Carousel ---------- */
  const PLACES = [["sample:1", "Hill hut"], ["sample:3", "Harbour room"], ["sample:5", "Old town loft"], ["sample:2", "Lake house"]];
  const place = (ctx, [source, name], ratio, more = []) => ctx.stack([ctx.render("image", { source, ratio, accessibilityLabel: name }), ctx.render("text", { role: "bodyStrong", text: name }), ...more], { gap: "sm" });
  const placesToOpen = (ctx, ratio) => PLACES.map((x) => place(ctx, x, ratio, [ctx.stack([ctx.render("button", { emphasis: "secondary", label: `See ${x[1].toLowerCase()}` })], { axis: "row" })]));
  define({
    id: "carousel",
    sample: { itemWidth: 160, accessibilityLabel: "Places to stay" },
    wide: true,
    extra: [{ title: "paged, indicator: over", items: [{ label: "", make: (ctx) => ({ kind: "paged", indicator: "over", pages: [1, 4, 5].map((n, i) => ctx.render("image", { source: `sample:${n}`, ratio: "wide", accessibilityLabel: ["Hills under a low sun", "A bay at night", "An old town at dusk"][i] })) }) }] }, { title: "a button in each item", items: [{ label: "paged", make: (ctx) => ({ kind: "paged", pages: placesToOpen(ctx, "wide") }) }, { label: "peek, 88%", make: (ctx) => ({ kind: "peek", itemWidth: "88%", pages: placesToOpen(ctx, "square") }) }] }, { title: "heights: equal", items: [{ label: "", make: (ctx) => ({ kind: "peek", heights: "equal", itemWidth: 160, itemHeight: 140, pages: [["Rain", "From noon"], ["Wind", "Light in the morning, strong by the time the last boat leaves"], ["Tide", "High at six"]].map(([title, body]) => ctx.render("card", { emphasis: "tonal", title, body, actions: [] })) }) }] }, { title: "itemWidth, peek", items: [{ label: "120 units", props: { kind: "peek", itemWidth: 120 } }, { label: "88%", props: { kind: "peek", itemWidth: "88%" } }] }],
    compare: [{ kind: "peek" }, { kind: "paged" }],
    // `pages` is a list of HTML strings. `itemWidth` is a number of units or a share of the content width, such as "88%".
    // A `ds-page` event says which item is first, counted from 0, whenever that changes.
    render(p, ctx) {
      const pages = p.pages ?? PLACES.map((x) => place(ctx, x, p.kind === "paged" ? "wide" : "square"));
      const width = p.kind === "paged" ? "100%" : typeof p.itemWidth === "number" ? `${p.itemWidth}px` : p.itemWidth;
      return `<div ${ctx.attrs("carousel", p)}><div class="ds-carousel-row" tabindex="0" role="region" aria-label="${esc(p.accessibilityLabel)}" style="--item:${esc(width)}${p.heights === "equal" && p.itemHeight ? `;--tall:${Number(p.itemHeight)}px` : ""}">${pages.map((html) => `<div class="ds-carousel-item">${html}</div>`).join("")}</div>${p.kind !== "paged" ? "" : p.indicator === "over" ? dotsOnPicture(ctx, { count: pages.length, current: 1 }) : ctx.render("pageIndicator", { count: pages.length, current: 1 })}</div>`;
    },
    attach(el) {
      const row = el.querySelector(".ds-carousel-row"), items = [...row.children], dots = el.querySelector(":scope > .ds-pageIndicator, :scope > .ds-onPicture-pill > .ds-pageIndicator");
      let at = 0;
      // Dots over the pages stand on the picture, also where a page has words under it.
      const pill = dots?.closest(".ds-onPicture-pill"), picture = pill && items[0]?.querySelector(".ds-image");
      if (picture) new ResizeObserver(() => { const k = row.getBoundingClientRect().width / row.offsetWidth || 1; pill.style.setProperty("--under", `${Math.max(0, (el.getBoundingClientRect().bottom - picture.getBoundingClientRect().bottom) / k)}px`); }).observe(picture);
      const start = (x) => { const r = x.getBoundingClientRect(); return getComputedStyle(row).direction === "rtl" ? -r.right : r.left; };
      row.addEventListener("scroll", () => {
        const gone = Math.abs(row.scrollLeft), room = row.scrollWidth - row.clientWidth, edge = start(row) + (parseFloat(getComputedStyle(row).paddingInlineStart) || 0);
        const now = gone > 0 && gone >= room - 2 ? items.length - 1 : items.reduce((best, x, i) => (Math.abs(start(x) - edge) < Math.abs(start(items[best]) - edge) ? i : best), 0);
        if (now === at) return;
        at = now;
        if (dots) showPage(dots, at + 1);
        el.dispatchEvent(new CustomEvent("ds-page", { bubbles: true, detail: at }));
      }, { passive: true });
      // Keyboard focus inside an item brings all of the item into view, at the nearest place where a swipe would stop.
      row.addEventListener("focusin", ({ target }) => {
        const item = items.find((x) => x.contains(target));
        if (!item || !target.matches(":focus-visible")) return;
        const view = row.clientWidth, most = row.scrollWidth - view, gone = Math.abs(row.scrollLeft), edge = parseFloat(getComputedStyle(row).scrollPaddingInlineStart) || 0;
        const from = start(row), place = (x) => start(x) - from + gone; // Measured along the reading direction, from the row's own start.
        const shows = (at) => place(item) - at >= -1 && place(item) - at + item.offsetWidth <= view + 1;
        if (shows(gone)) return;
        const stops = [...items.map((x) => Math.min(most, Math.max(0, place(x) - edge))), most].filter(shows).sort((a, b) => Math.abs(a - gone) - Math.abs(b - gone));
        const to = stops[0] ?? Math.min(most, place(item) - edge);
        row.scrollTo({ left: getComputedStyle(row).direction === "rtl" ? -to : to, behavior: "instant" }); // Only a finger moves it with an animation.
      });
    },
  });

  /* ---------- Media Tile ---------- */
  define({
    id: "mediaTile",
    axes: { badgePlace: { badge: { kind: "count", count: 3 } } },
    sample: { source: "sample:1", title: "Hill walks", caption: "Six easy routes" },
    settings: [{ key: "pictureHeight", props: { shape: "wide" } }, { key: "pictureRadius", values: ["none", "sm", "lg"] }, { key: "titleLines", props: { title: "Every walk that ends at a harbour" } }],
    compare: [{}, { shape: "circle", align: "center", source: "sample:4", title: "Robin", caption: "" }],
    extra: [
      { title: "words", items: [{ label: "title", props: { caption: "" } }, { label: "caption", props: { title: "", caption: "Quiet routes for a rainy week, chosen for you" } }, { label: "none", props: { title: "", caption: "", accessibilityLabel: "Hills under a low sun" } }] },
      { title: "long words", items: [{ label: "", props: { source: "sample:3", title: "Every walk that ends at a harbour with a late ferry home", caption: "From places you follow, plus a few picks for you and your friends" } }] },
      { title: "circle, center", items: [{ label: "", props: { shape: "circle", align: "center", source: "sample:4", title: "Robin", caption: "Guide" } }] },
      { title: "badge", items: ["top", "bottom", "topStart"].flatMap((badgePlace) => ["square", "wide", "circle"].map((shape) => ({ label: `${shape}, ${badgePlace}`, props: { shape, badgePlace, title: "", caption: "", accessibilityLabel: "Hills", badge: { kind: "count", count: 3, accessibilityLabel: "3 new" } } }))) },
      { title: "badge, others", items: [["dot", { kind: "dot" }], ["glyph", { kind: "glyph", glyph: "check", tone: "accent" }], ["Tag", { label: "New", tone: "accent" }], ["Tag, bottom", { label: "Last day", tone: "danger" }]].map(([label, badge]) => ({ label, props: { title: "", caption: "", accessibilityLabel: "Hills", badge, badgePlace: label.endsWith("bottom") ? "bottom" : "top" } })) },
      { title: "picture failed", items: [{ label: "", props: { source: "data:,", title: "Lost photo" } }] },
    ],
    // `badge` is Badge props, or Tag props, which have a `label`.
    render(p, ctx) {
      const s = ctx.settings("mediaTile"), tag = p.badge?.label !== undefined, name = [p.accessibilityLabel ?? [p.title, p.caption].filter(Boolean).join(", "), p.badge && (p.badge.accessibilityLabel ?? p.badge.label)].filter(Boolean).join(", ");
      const badge = p.badge ? `<span class="${tag ? "" : "ds-corner "}ds-mediaTile-badge" data-place="${p.badgePlace}">${ctx.render(tag ? "tag" : "badge", p.badge)}</span>` : "";
      const picture = `<span class="ds-mediaTile-picture" aria-hidden="true">${ctx.render("image", { source: p.source, ratio: p.shape === "wide" ? "wide" : "square", ...(p.shape === "wide" && s.pictureHeight !== "auto" ? { fit: "contain" } : {}), accessibilityLabel: "" })}${badge}</span>`;
      const line = (part, role, words) => (words ? `<span ${ctx.look({ class: `ds-mediaTile-${part}`, text: role })}>${esc(words)}</span>` : "");
      const words = line("title", s.titleText, p.title) + line("caption", s.captionText, p.caption);
      return `<button type="button" ${ctx.attrs("mediaTile", p, { press: true })}${s.pictureRadius === "full" ? " data-full" : ""} aria-label="${esc(name)}"${p.state === "disabled" ? " disabled" : ""}>${picture}${words ? `<span class="ds-mediaTile-words">${words}</span>` : ""}</button>`;
    },
    attach(el) {
      el.toggleAttribute("data-whole", window.DSLibrary.textScale(el) > window.DSLibrary.CUT_UP_TO);
      const badge = el.querySelector(".ds-mediaTile-badge"), picture = badge?.parentElement;
      if (badge) new ResizeObserver(() => { if (picture.offsetHeight) badge.style.setProperty("--part", `${picture.offsetHeight}px`); }).observe(picture); // It is no taller than half of the picture.
    },
  });

  /* ---------- Page Indicator ---------- */
  /** Moves a drawn Page Indicator to page `n`, counted from 1. */
  const showPage = (el, n) => {
    el.setAttribute("aria-label", el.getAttribute("aria-label").replace(/\d+/, n));
    if (el.querySelector("b")) el.querySelector("b").textContent = n;
    el.querySelectorAll("i").forEach((x, i) => x.toggleAttribute("data-current", i + 1 === n));
  };
  define({
    id: "pageIndicator",
    show: showPage,
    sample: { count: 5, current: 2 },
    extra: [{ title: "position", items: [1, 3, 5].map((current) => ({ label: `${current} of 5`, props: { current } })) }],
    compare: [{}],
    // `current` counts from 1.
    render(p, ctx) {
      const inside = ctx.settings("pageIndicator").shape === "number"
        ? `<span ${ctx.look({ text: "label" })}><b>${esc(p.current)}</b> / ${esc(p.count)}</span>`
        : Array.from({ length: p.count }, (_, i) => `<i${i + 1 === p.current ? " data-current" : ""}></i>`).join("");
      return `<span ${ctx.attrs("pageIndicator", p)} role="img" aria-label="Page ${esc(p.current)} of ${esc(p.count)}">${inside}</span>`;
    },
  });

  /* ---------- Code Snippet ---------- */
  define({
    id: "codeSnippet",
    sample: { code: "npm run build" },
    wide: (p) => p.kind === "block",
    extra: [{ title: "tones", items: [{ label: "", props: { kind: "block", code: "stops:\n-  Fish market\n+  Corner bakery\n   Harbour light", tones: ["muted", "danger", "success"] } }] }, { title: "several lines", items: [{ label: "block", props: { kind: "block", code: "git switch -c new-idea\ngit commit --message \"Try a different order for the opening chapter\"\ngit push" } }] }, { title: "lines: wrap, copy: none", items: [{ label: "runs", props: { kind: "block", copy: "none", lines: "wrap", code: "", runs: [{ text: "plan", color: "#8250DF" }, { text: " --route harbour " }, { text: "\"with a long way round by the old mill\"", color: "#0A3069" }], codeColors: { ground: "#F6F8FA", text: "#1F2328" } } }] }],
    // `runs` is code in pieces, { text, color }, in place of `code`, and `codeColors` is { ground, text }: the colours of a syntax theme, which are the caller's.
    compare: [{ kind: "inline" }, { kind: "block", code: "npm install\nnpm run build" }],
    // `tones` colours the lines of a block, by place: "success", "danger", "muted" or nothing.
    // Inline code copies when pressed; a block has a copy button. Both show the copied state for a moment.
    render(p, ctx) {
      const s = ctx.settings("codeSnippet"), look = { fill: s.fill, stroke: s.stroke, radius: ctx.corner("codeSnippet") }, words = p.runs ? p.runs.map((r) => r.text).join("") : p.code, own = p.codeColors ?? {};
      const inside = p.runs ? p.runs.map((r) => (r.color ? `<span style="color:${esc(r.color)}">${esc(r.text)}</span>` : esc(r.text))).join("") : null, dyed = [own.ground && `background-color:${esc(own.ground)}`, own.text && `color:${esc(own.text)}`].filter(Boolean).join(";");
      const status = `<span class="ds-codeSnippet-copied" data-ds-text="labelSmall">${ctx.icon("check", "small")}<span>Copied</span></span>`;
      if (p.kind === "inline") return `<button type="button" ${ctx.attrs("codeSnippet", p, { ...look, text: "code", press: true })} aria-label="Copy ${esc(words)}"><code dir="ltr">${inside ?? esc(p.code)}</code><span class="ds-codeSnippet-copied">${ctx.icon("check", "small")}</span></button>`;
      return `<div ${withStyle(ctx.attrs("codeSnippet", p, look), dyed)}><pre${p.lines === "wrap" ? "" : ' tabindex="0"'} dir="ltr" data-ds-text="code"><code>${inside ?? (p.tones ? p.code.split("\n").map((line, i) => `<span class="ds-codeSnippet-line"${p.tones[i] ? ` data-tone="${p.tones[i]}"` : ""}>${esc(line)}\n</span>`).join("") : esc(p.code))}</code></pre>`
        + (p.copy === "none" ? "</div>" : `<button type="button" ${ctx.look({ class: "ds-codeSnippet-copy", press: true })} aria-label="${p.state === "copied" ? "Copied" : "Copy"}"><span class="ds-codeSnippet-idle">${ctx.icon("copy", "small")}</span>${status}</button></div>`);
    },
    attach(element) {
      const button = element.matches("button") ? element : element.querySelector("button");
      if (!button) return;
      const label = button.getAttribute("aria-label");
      button.addEventListener("click", async () => {
        try { await navigator.clipboard.writeText(element.querySelector("code").textContent.replace(/\n$/, "")); } catch { return; } // Without clipboard access nothing was copied, so say nothing.
        element.dataset.state = "copied";
        button.setAttribute("aria-label", "Copied");
        const hold = parseFloat(getComputedStyle(element).getPropertyValue("--ds-motion-slow")) * 6;
        clearTimeout(element.copiedTimer);
        element.copiedTimer = setTimeout(() => { element.dataset.state = "enabled"; button.setAttribute("aria-label", label === "Copied" ? "Copy" : label); }, hold);
      });
    },
  });

  /* ---------- Charts ---------- */
  const DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
  const CHART_SAMPLES = {
    sparkline: { points: [38, 52, 44, 61, 58, 74, 69, 88].map((value, i) => ({ label: `Week ${i + 1}`, value, text: `${value} m` })), accessibilityLabel: "Climb" },
    bar: { points: [5.1, 2.9, 0, 3.6, 2.6, 4.2, null].map((value, i) => ({ label: DAYS[i], value, text: value === null ? "" : `${value} km` })), chosen: 5, accessibilityLabel: "Distance by day" },
    band: { points: [[3.8, 5.2], [4.1, 5.6], null, [3.2, 4.9], [3.9, 5.1], [4.3, 5.9], null].map((x, i) => ({ label: DAYS[i], ...(x ? { low: x[0], high: x[1], text: `${x[0]} to ${x[1]} km/h` } : {}) })), chosen: 5, highText: "5.9", lowText: "3.2", accessibilityLabel: "Speed by day" },
    strip: { points: ["success", "success", "warning", "success", "danger", "success", "success", null, null, "success", "success", "success"].map((tone, i) => ({ label: `${i + 8}:00`, ...(tone ? { value: 1, tone, text: { success: "calm", warning: "windy", danger: "storm" }[tone] } : { unknown: true, text: "not measured" }) })), accessibilityLabel: "Weather by hour" },
    proportion: { points: [["Path", 9.2], ["Street", 5.1], ["Forest", 2.8], ["Beach", 1.3]].map(([label, value]) => ({ label, value, text: `${value} km` })), accessibilityLabel: "Ground" },
  };
  /** How many parts have a colour of their own. After these they begin again. */
  const COLOURS = 5;
  const TALL = { sparkline: 40, bar: 120, band: 120, strip: 14 };
  /** From this many on, the parts of a strip stand closer. */
  const MANY = 70;
  /** What the height of a sparkline stands for: README, Charts. */
  const RANGE = {
    full: (low, high) => [low, high],
    padded: (low, high) => { const pad = Math.max((high - low) * 0.15, 1); return [Math.max(0, low - pad), high + pad]; },
    lifted: (low, high) => (high > low ? [Math.max(0, low - (high - low) * 0.25), high + (high - low) * 0.15] : [0, Math.max(high * 1.25, 1)]),
  };
  const share = (x) => `${+(x * 100).toFixed(2)}%`;
  /** A line through points in a square of 100 by 100. `smooth` rounds it without going past any of them. */
  function linePath(dots, smooth) {
    if (!smooth) return dots.map(([x, y], i) => `${i ? "L" : "M"}${x} ${y}`).join("");
    const slope = dots.map((_, i) => { const a = dots[i - 1], b = dots[i], c = dots[i + 1]; if (!a || !c) return 0; const l = (b[1] - a[1]) / (b[0] - a[0]), r = (c[1] - b[1]) / (c[0] - b[0]); return l * r <= 0 ? 0 : (2 * l * r) / (l + r); });
    return dots.map(([x, y], i) => { if (!i) return `M${x} ${y}`; const [px, py] = dots[i - 1], d = (x - px) / 3; return `C${[px + d, py + slope[i - 1] * d, x - d, y - slope[i] * d, x, y].map((n) => +n.toFixed(2)).join(" ")}`; }).join("");
  }
  define({
    id: "charts",
    wide: true,
    sample: { emptyText: "No walks yet" },
    extra: [
      { title: "bar, none chosen", items: [{ label: "", props: { kind: "bar", chosen: -1 } }] },
      { title: "bar, its value shown", items: [{ label: "", props: { kind: "bar", showValue: true } }] },
      { title: "bar, many", items: [{ label: "", props: { kind: "bar", chosen: 29, points: Array.from({ length: 30 }, (_, i) => ({ label: `${i + 1}`, value: [3, 0, 5, 2, 4, 1, 6][(i * 3) % 7], text: "" })) } }] },
      { title: "proportion, more parts than colours", items: [{ label: "", props: { kind: "proportion", points: ["Path", "Street", "Forest", "Beach", "Bridge", "Steps"].map((label, i) => ({ label, value: 6 - i, text: `${6 - i} km` })) } }] },
      { title: "tone", items: ["success", "warning", "danger"].map((tone) => ({ label: tone, props: { tone } })) },
      { title: "gaps", items: ["skip", "break", "mark"].map((gaps) => ({ label: gaps, props: { gaps, points: [24, 22, 28, 31, null, null, 40, null, 33, 29, 27].map((value, i) => ({ label: `${i}`, value, text: value === null ? "" : `${value} m` })) } })) },
      { title: "bar, with hours not measured", items: [{ label: "highText", props: { kind: "bar", tone: "warning", highText: "3", chosen: -1, points: [0, 1, 0, null, null, 3, 0, 2, 0, 1].map((value, i) => ({ label: `${i + 8}`, value, unknown: value === null, text: value === null ? "" : `${value}` })) } }] },
      { title: "strip, many", items: [{ label: "", props: { kind: "strip", accessibilityLabel: "", points: Array.from({ length: 96 }, (_, i) => ({ label: "", ...(i % 23 > 9 && i % 23 < 14 ? { unknown: true } : { value: 1, tone: i % 23 === 0 ? "danger" : i % 23 < 3 ? "warning" : "success" }) })) } }] },
      { title: "empty", items: ["sparkline", "bar", "band", "proportion"].map((kind) => ({ label: kind, props: { kind, state: "empty" } })) },
    ],
    settings: [
      ...["sparkline", "bar", "band"].map((kind) => ({ key: "color", note: kind, props: { kind } })), { key: "restColor", props: { kind: "bar" } },
      { key: "radius", props: { kind: "bar" }, values: ["none", "xs", "full"] }, { key: "barEnds", props: { kind: "bar" }, with: { radius: "sm" } }, { key: "gap", props: { kind: "bar" }, values: ["xxs", "sm", "lg"] },
      { key: "stroke", props: { kind: "sparkline" }, values: ["thin", "thick"] }, { key: "line", props: { kind: "sparkline" } }, { key: "area", props: { kind: "sparkline" } }, { key: "range", props: { kind: "sparkline" } }, { key: "gapWidth", props: { kind: "sparkline", gaps: "mark", points: [24, 22, null, 31, 28].map((value, i) => ({ label: `${i}`, value, text: `${value}` })) } },
      { key: "barWidth", props: { kind: "bar" } }, { key: "labelRoom", alike: "the web never keeps room for labels no point has", props: { kind: "bar", points: [2, 5, 3].map((value) => ({ value })) } }, { key: "baseline", props: { kind: "bar" } }, { key: "zero", props: { kind: "bar" } }, { key: "highColor", values: ["textMuted"], props: { kind: "bar", highText: "5.1" } },
      { key: "track", props: { kind: "proportion" } }, { key: "parts", props: { kind: "proportion" } },
    ],
    // `points` are { label, value, text }, with { low, high } in place of a value for a band; one without a value is a gap. `text` is the value in
    // words. `tone` gives a bar or a part of a strip a colour of its own, and `unknown` says that its value was not measured. `gaps` is what a line does at a point
    // without a value. With an empty `accessibilityLabel` the chart is hidden from a screen reader, and what it says stands beside it. `height: "fill"` takes that of its place.
    // `chosen` is an index, -1 for none, and the last point of a sparkline when left out. `height` is that of the drawing, in units.
    render(p, ctx) {
      const s = ctx.settings("charts"), own = CHART_SAMPLES[p.kind], points = p.state === "empty" ? [] : p.points ?? own.points, chosen = p.chosen ?? (p.points ? -1 : own.chosen ?? -1);
      const known = points.filter((x) => (x.value ?? x.low) !== undefined && (x.value ?? x.low) !== null), drawn = p.kind === "bar" || p.kind === "strip" ? points.filter((x) => x.unknown || known.includes(x)) : p.kind === "sparkline" && p.gaps === "mark" ? points : known, name = p.accessibilityLabel ?? own.accessibilityLabel, high = p.highText ?? (p.points ? "" : own.highText), low = p.lowText ?? (p.points ? "" : own.lowText);
      const outer = `${ctx.attrs("charts", { ...p, state: drawn.length ? p.state : "empty" })}${name ? ` role="group" aria-label="${esc([name, drawn.length ? p.summary : p.emptyText].filter(Boolean).join(", "))}"` : ' aria-hidden="true"'}${p.height === "fill" ? " data-fill-height" : ""}`, tall = `--tall:${p.height === "fill" ? "100%" : `${p.height ?? TALL[p.kind] ?? 0}px`}`;
      if (!drawn.length) return `<div ${outer}><div class="ds-charts-none" style="${tall}" aria-hidden="true"><span ${ctx.look({ text: s.labelText })}>${esc(p.emptyText)}</span></div></div>`;
      const spoken = !name ? "" : `<ul class="ds-charts-values">${drawn.filter((x) => known.includes(x) || x.text).map((x) => `<li>${esc([x.label, x.text || (x.value ?? `${x.low} – ${x.high}`)].filter((y) => y !== "").join(", "))}</li>`).join("")}</ul>`;
      if (p.kind === "proportion") {
        const total = known.reduce((n, x) => n + x.value, 0) || 1;
        return `<div ${outer}><div class="ds-charts-parts" aria-hidden="true">${known.map((x, i) => (x.value > 0 ? `<i data-part="${i % COLOURS}" style="flex-grow:${x.value / total}"></i>` : "")).join("")}</div>`
          + `<ul class="ds-charts-key" data-ds-text="${s.labelText}">${known.map((x, i) => `<li><i data-part="${i % COLOURS}" aria-hidden="true"></i><span>${esc(x.label)}</span> <b>${esc(x.text || x.value)}</b></li>`).join("")}</ul></div>`;
      }
      if (p.kind === "sparkline") {
        // With `gaps: skip` the known points share the width; otherwise each keeps its place, and the line begins again after a gap.
        const kept = p.gaps === "break" || p.gaps === "mark" ? points : known, values = known.map((x) => x.value), [least, most] = RANGE[s.range](Math.min(...values), Math.max(...values)), at = p.chosen >= 0 ? Math.min(kept.length - 1, p.chosen) : kept.length - 1;
        const across = (i) => +(kept.length > 1 ? (i / (kept.length - 1)) * 100 : 50).toFixed(2), dots = kept.map((x, i) => (known.includes(x) ? [across(i), +(most > least ? 100 - ((x.value - least) / (most - least)) * 100 : 50).toFixed(2)] : null));
        const runs = [[]]; for (const dot of dots) if (dot) runs.at(-1).push(dot); else if (runs.at(-1).length) runs.push([]);
        const lines = runs.filter((run) => run.length > 1), line = lines.map((run) => linePath(run, s.line === "smooth")).join(""), alone = runs.filter((run) => run.length === 1 && run[0] !== dots[at]);
        const area = lines.map((run) => `${linePath(run, s.line === "smooth")}L${run.at(-1)[0]} FOOTL${run[0][0]} FOOTz`).join(""), svg = (inside) => `<svg viewBox="0 0 100 100" preserveAspectRatio="none">${inside}</svg>`;
        const mark = (i) => `<i class="ds-charts-gap" style="--at:${across(i)}%;--step:${+(100 / Math.max(1, kept.length - 1)).toFixed(2)}%;--slot:${+(100 / kept.length).toFixed(2)}%"></i>`;
        return `<div ${outer}><div class="ds-charts-line" style="${tall}" aria-hidden="true">${p.gaps === "mark" ? kept.map((x, i) => (dots[i] ? "" : mark(i))).join("") : ""}${s.area === "fade" && area ? `<div class="ds-charts-fade">${svg(`<path class="ds-charts-area" d="${area.replaceAll("FOOT", "300")}"/>`)}</div>` : ""}<div class="ds-charts-ink">${svg(`${s.area === "fill" && area ? `<path class="ds-charts-area" d="${area.replaceAll("FOOT", "100")}"/>` : ""}<path d="${line}"/>`)}${alone.map(([[x, y]]) => `<b style="inset-inline-start:${x}%;inset-block-start:${y}%"></b>`).join("")}${dots[at] ? `<i style="inset-inline-start:${dots[at][0]}%;inset-block-start:${dots[at][1]}%"></i>` : ""}</div></div>${spoken}</div>`;
      }
      if (p.kind === "strip") return `<div ${outer}><div class="ds-charts-strip" style="${tall}" aria-hidden="true"${points.length > MANY ? " data-many" : ""}>${points.map((x) => (x.unknown ? '<i data-unknown></i>' : known.includes(x) ? `<i${x.tone ? ` data-tone="${x.tone}"` : ""}></i>` : "<i data-none></i>")).join("")}</div>${spoken}</div>`;
      const band = p.kind === "band", most = Math.max(...known.map((x) => x.high ?? x.value), ...(known.length ? [] : [0])), least = band ? Math.min(...known.map((x) => x.low)) : 0, part = (v) => (most > least ? (v - least) / (most - least) : band ? 1 : 0);
      const columns = points.map((x, i) => {
        const on = i === chosen, none = !known.includes(x);
        const bar = (x.unknown ? '<i class="ds-charts-unknown"></i>' : "") + (none ? "" : band ? `<i class="ds-charts-band" style="inset-block:${share(1 - part(x.high))} ${share(part(x.low))}"></i>` : `<i class="ds-charts-bar"${x.value > 0 ? "" : " data-zero"}${x.tone ? ` data-tone="${x.tone}"` : ""} style="block-size:${share(part(x.value))}"></i>`);
        return `<div class="ds-charts-column"${on ? " data-chosen" : ""}><div class="ds-charts-slot">${on && p.showValue && !band && x.text ? `<span class="ds-charts-value" style="inset-block-end:${share(part(x.value))}">${esc(x.text)}</span>` : ""}${bar}</div><span class="ds-charts-label">${esc(x.label)}</span></div>`;
      }).join("");
      return `<div ${outer}${chosen < 0 ? " data-all" : ""}${p.showValue ? " data-values" : ""}${high && !band ? " data-high" : ""}${points.some((x) => x.label) ? "" : " data-unlabelled"}><div class="ds-charts-plot" style="${tall}" data-ds-text="${s.labelText}" aria-hidden="true"><div class="ds-charts-columns" style="--count:${points.length}">${columns}</div>${high && !band ? `<span class="ds-charts-high">${esc(high)}</span>` : ""}${band && (high || low) ? `<div class="ds-charts-ends"><span>${esc(high)}</span><span>${esc(low)}</span></div>` : ""}</div>${spoken}</div>`;
    },
    // Labels that do not fit under their column are left out evenly, counted from the chosen one or the last.
    attach(el) {
      const labels = [...el.querySelectorAll(".ds-charts-label")];
      if (!labels.length) return;
      const fit = () => {
        const slot = labels[0].parentElement.offsetWidth, pitch = labels[1] ? Math.abs(labels[1].parentElement.offsetLeft - labels[0].parentElement.offsetLeft) : slot, from = Math.max(0, labels.findIndex((x) => x.parentElement.matches("[data-chosen]"))) || labels.length - 1;
        if (!slot) return;
        const widest = Math.max(...labels.map((x) => x.scrollWidth)), row = labels[0].closest(".ds-charts-columns"), apart = parseFloat(getComputedStyle(el).getPropertyValue("--ds-space-xs")), step = Math.max(1, Math.ceil((widest + apart) / pitch));
        const shown = labels.map((x, i) => {
          const middle = x.parentElement.offsetLeft + slot / 2, half = x.scrollWidth / 2, moved = Math.max(0, half - middle) - Math.max(0, middle + half - row.offsetWidth);
          x.toggleAttribute("data-out", (i - from) % step !== 0);
          x.style.translate = `${moved}px`; // The outer ones stay inside.
          return { x, i, middle: middle + moved, half };
        }).filter(({ i }) => (i - from) % step === 0);
        // Moved in, an outer one may touch the next. The chosen one stays, else the inner one.
        for (const [outer, inner] of [[shown[0], shown[1]], [shown.at(-1), shown.at(-2)]]) if (inner && Math.abs(outer.middle - inner.middle) < outer.half + inner.half + apart / 2) (outer.i === from ? inner : outer).x.toggleAttribute("data-out", true);
        const value = el.querySelector(".ds-charts-value");
        if (!value) return;
        const middle = value.closest(".ds-charts-column").offsetLeft + slot / 2, half = value.offsetWidth / 2, moved = Math.max(0, half - middle) - Math.max(0, middle + half - row.offsetWidth);
        value.style.marginInlineStart = `${(getComputedStyle(el).direction === "rtl" ? -1 : 1) * moved * 2}px`;
        // Above every bar it reaches over, so that it lies on none.
        const under = [...el.querySelectorAll(".ds-charts-bar")].filter((bar) => Math.abs(bar.closest(".ds-charts-column").offsetLeft + slot / 2 - middle - moved) < half + bar.offsetWidth / 2);
        value.style.insetBlockEnd = `${Math.max(...under.map((bar) => bar.offsetHeight))}px`;
      };
      fit();
      new ResizeObserver(fit).observe(el);
    },
  });

  /* ---------- Rendered Markdown ---------- */
  /** Read when it is drawn, so that a missing sample takes down its own specimen only. */
  const sampled = (name) => ({ get document() { return window.DSLibrary.sampleDocument(name); } }), DIFF_TONES = { Added: "success", Deleted: "danger", Header: "muted" };
  define({
    id: "renderedMarkdown",
    wide: true,
    sample: Object.assign(sampled("default"), { imageLabel: "Image" }),
    extra: ["headings", "lists", "quote", "code", "table", "links", "plain"].map((title) => ({ title, items: [{ label: "", props: sampled(title) }] })),
    compare: [sampled("guide")],
    settings: [
      ...["gap", "headingGap", "itemGap"].map((key) => ({ key, values: ["none", "sm", "xl"], props: sampled("headings") })).map((x) => (x.key === "itemGap" ? { ...x, props: sampled("lists") } : x)),
      { key: "indent", values: ["lg", "xxl"], props: sampled("lists") },
      { key: "marker", props: sampled("lists") }, { key: "markerColor", props: sampled("lists") },
      { key: "quote", props: sampled("quote") }, { key: "quoteColor", props: sampled("quote") },
      { key: "inlineCode", props: sampled("code") },
    ],
    // `document` is what core/markdown.js, or shared/markdown-core, makes of a text. A tap on a link sends `ds-link` with its
    // address and opens nothing. A picture is its words with a mark, since the address of one is not even in the document.
    render(p, ctx) {
      const s = ctx.settings("renderedMarkdown"), type = ctx.style.typography, body = type[s.text];
      const words = (list) => list.map((x) => ({
        text: () => esc(x.text), softBreak: () => " ", hardBreak: () => "<br>",
        emphasis: () => `<em>${words(x.children)}</em>`, strong: () => `<strong>${words(x.children)}</strong>`,
        code: () => `<code class="ds-markdown-code" dir="ltr">${esc(x.code)}</code>`,
        link: () => ctx.render("link", { content: words(x.children) || esc(x.destination) }).replace("<a ", `<a data-destination="${esc(x.destination)}" `),
        imageAlt: () => `<span class="ds-markdown-image" role="img" aria-label="${esc([p.imageLabel, x.alt].filter(Boolean).join(": "))}">${ctx.icon("image", "small")}<span>${esc(x.alt || p.imageLabel)}</span></span>`,
      }[x.type]?.() ?? "")).join("");
      const items = (tag, list, mark, more = "") => `<${tag} class="ds-markdown-list"${more} role="list">${list.map((x, i) => `<li>${mark(i)}<span>${words(x.inlines)}</span></li>`).join("")}</${tag}>`;
      const block = (b) => ({
        paragraph: () => `<p>${words(b.inlines)}</p>`,
        heading: () => `<div role="heading" aria-level="${b.level}" ${ctx.look({ class: "ds-markdown-heading", text: s[`h${Math.min(3, b.level)}Text`] })}>${words(b.inlines)}</div>`,
        blockquote: () => `<blockquote ${s.quote === "block" ? ctx.look({ fill: "sunken", radius: "sm", ground: true }) : ""}>${words(b.inlines)}</blockquote>`,
        bulletList: () => items("ul", b.items, () => `<span class="ds-markdown-marker" aria-hidden="true">${s.marker === "dash" ? "–" : "<i></i>"}</span>`),
        orderedList: () => items("ol", b.items, (i) => `<span class="ds-markdown-marker">${b.start + i}.</span>`, b.start === 1 ? "" : ` start="${b.start}"`),
        codeBlock: () => ctx.render("codeSnippet", { kind: "block", code: b.code }),
        diffBlock: () => ctx.render("codeSnippet", { kind: "block", code: b.lines.map((x) => x.text).join("\n"), tones: b.lines.map((x) => DIFF_TONES[x.kind]) }),
        table: () => ctx.render("table", { columns: b.header.cells.map((c) => ({ content: words(c.inlines) })), rows: b.rows.map((r) => r.cells.map((c) => ({ content: words(c.inlines) }))) }),
        thematicBreak: () => ctx.render("divider"),
      }[b.type]?.() ?? "");
      const vars = `--strong:${Math.max(type.bodyStrong.weight, body.weight)};--code-size:${(type.code.size / body.size).toFixed(3)}`;
      return `<div ${ctx.attrs("renderedMarkdown", p, { text: s.text })} style="${vars}"${p.document.direction ? ` dir="${p.document.direction}"` : ""}>${p.document.blocks.map(block).join("")}</div>`;
    },
    attach: (el) => el.addEventListener("click", (e) => { const a = e.target.closest("[data-destination]"); if (a) a.dispatchEvent(new CustomEvent("ds-link", { bubbles: true, detail: a.dataset.destination })); }),
  });

  /* ---------- Chat Message ---------- */
  /** Messages after each other are one group up to this many milliseconds apart. */
  const GROUP_TIME = 5 * 60 * 1000;
  const HELLO = { text: "The ferry leaves at ten, so let's meet at the pier.", time: "9:41" };
  const ANSWER = "## Two ways to the lighthouse\n\nBoth start at the **pier**, and only the first is open in winter.\n\n- Along the shore, flat and an hour long\n- Over the hill, with a view of the bay\n\nThis prints the way for each of them, with its length and the time of the last bus:\n\n```\nroutes = load(\"lighthouse\", season=\"winter\", include=[\"shore\", \"hill\"], with_last_bus=True)\nfor route in routes:\n    print(route.name)\n```";
  const UNDER = [{ glyph: "copy", label: "Copy" }, { glyph: "thumbsUp", label: "Good answer" }, { glyph: "refresh", label: "Answer again" }];
  const three = (kind, more = {}) => ["Are you there yet?", "The bakery by the pier is open.", "I'll get us something for the walk along the shore, and coffee if the queue is short."].map((text, i) => ({ kind, text, time: `9:4${i + 1}`, ...more }));
  define({
    id: "chatMessage",
    wide: true,
    extra: [
      { title: "a group of three", items: [
        { label: "sent", props: { samples: three("sent", { status: "Delivered" }) } },
        { label: "received", props: { samples: three("received", { sender: "Mira Oak", avatar: { initials: "MO", accessibilityLabel: "" } }) } },
        { label: "reply", props: { samples: three("reply") } },
      ] },
      { title: "document and actions", items: [{ label: "reply", make: () => ({ kind: "reply", document: window.DSLibrary.markdown(ANSWER), actions: UNDER }) }, { label: "sent", make: () => ({ kind: "sent", document: window.DSLibrary.markdown("Can you shorten `routes.py`? It should **only** print the open ones, see [the list](https://example.com).\n\n```\nprint(route.name)\n```"), time: "9:41" }) }] },
      { title: "attachments and content", items: [
        { label: "sent", make: (ctx) => ({ kind: "sent", text: "The view from the hill", attachments: [ctx.render("image", { source: "sample:1", ratio: "wide", accessibilityLabel: "Hills under a low sun" })], time: "9:41" }) },
        { label: "received", make: (ctx) => ({ kind: "received", text: "This one is free on Friday.", content: ctx.render("card", { title: "Cabin by the lake", body: "Sleeps four, with a stove." }), time: "9:41" }) },
      ] },
      { title: "quick answers", items: [{ label: "", props: { kind: "reply", text: "Which way shall we take?", actions: [{ label: "Along the shore" }, { label: "Over the hill" }, { label: "Whichever is shorter" }] } }] },
      { title: "failed", items: [{ label: "", props: { kind: "sent", text: "On my way", state: "failed", status: "Not sent", actions: [{ glyph: "refresh", label: "Send again" }] } }] },
      { title: "working", items: [{ label: "no words yet", props: { kind: "reply", state: "working", status: "Reading three files" } }, { label: "with words", props: { kind: "reply", state: "working", text: "The first two are about the ferry.", status: "Reading the last file" } }] },
      { title: "long words", items: [{ label: "", props: { kind: "received", sender: "Mira Oak", avatar: { initials: "MO", accessibilityLabel: "" }, text: "It is at https://example.com/harbour/walks/along-the-shore/and-back-by-the-lighthouse" } }] },
    ],
    settings: ["sentFill", "tail"].map((key) => ({ key, props: { kind: "sent" } })).concat(
      { key: "sentFill", note: "document", props: { kind: "sent", get document() { return window.DSLibrary.markdown("Only the `open` ones, see [the list](https://example.com).\n\n```\nprint(route.name)\n```"); } } },
      { key: "receivedFill", props: { kind: "received" } }, { key: "stroke", props: { kind: "received" } },
      { key: "radius", values: ["none", "sm", "lg", "full"], props: { kind: "sent" } }, { key: "joinedRadius", values: ["none", "xs", "lg"], props: { samples: three("sent") } },
      { key: "padX", values: ["md", "lg", "xl"], props: { kind: "sent" } }, { key: "padY", values: ["xs", "sm", "md"], props: { kind: "sent" } },
    ),
    // One of `text` and `document`; a document is what core/markdown.js makes. `content` is HTML and `attachments` a list of it, `avatar` is Avatar props.
    // `actions` are { glyph, label, look } for an Icon Button or { label } for a Button. `samples` draws several messages as a thread, for specimens.
    render(p, ctx) {
      if (p.samples) return ctx.render("chatThread", { start: "top", accessibilityLabel: "Sample", items: p.samples });
      if (p.state === "working" && p.kind !== "reply") return components.get("chatMessage").render({ ...p, kind: "reply" }, ctx); // Only an answer is waited for.
      const s = ctx.settings("chatMessage"), reply = p.kind === "reply", failed = p.state === "failed", working = p.state === "working";
      const m = [p.text, p.document, p.content, p.attachments?.length, p.status, p.sender].some(Boolean) ? p : { ...p, ...HELLO, status: { sending: "Sending", failed: "Not sent", working: "Reading three files" }[p.state] };
      const single = reply || p.group === "single", starts = single || p.group === "first", ends = single || p.group === "last" || failed; // An answer is always single.
      const fill = reply ? undefined : p.kind === "sent" ? s.sentFill : s.receivedFill, solid = { accent: "accent", primary: "neutral" }[fill];
      const part = (name, html, look = {}) => (html ? `<div ${ctx.look({ class: `ds-chatMessage-${name}`, ...look })}>${html}</div>` : "");
      const said = m.document ? ctx.withSettings("renderedMarkdown", { text: s.text }).render("renderedMarkdown", { document: m.document }) : part("text", esc(m.text)).replace("<div", /\p{L}/u.test(m.text) ? '<div dir="auto"' : "<div"); // Without a letter it has no direction of its own.
      const sender = starts ? part("sender", esc(m.sender), { text: s.metaText }) : "";
      const inside = sender + part("attachments", m.attachments?.join("")) + said + part("content", m.content);
      const bubble = !inside ? "" : reply ? `<div class="ds-chatMessage-bubble">${inside}</div>` : `<div ${ctx.look({ class: "ds-chatMessage-bubble", fill: solid ? "solid" : fill, tone: solid, stroke: s.stroke, radius: s.radius, text: s.text, ground: true })}>${inside}</div>`;
      const note = (x) => (x ? `<span dir="auto">${esc(x)}</span>` : ""), status = working ? "" : note(m.status);
      const notes = note(m.time) + (failed ? `<span class="ds-chatMessage-failed">${ctx.icon("error", "small")}${status}</span>` : status); // The mark stays with the words that say what went wrong.
      const meta = ends && notes ? part("meta", notes, { text: s.metaText }) : "";
      const wait = working ? `<div ${ctx.look({ class: "ds-chatMessage-working", text: s.metaText })} role="status"><span class="ds-chatMessage-spinner">${ctx.render("spinner", { size: "small", accessibilityLabel: m.status || "Working" })}</span><span dir="auto">${esc(m.status)}</span></div>` : "";
      // A message of plain words is one element for a screen reader. Any other is a group with that name.
      const name = m.accessibilityLabel ?? [m.sender, m.document ? "" : m.text, m.time, working ? "" : m.status].filter(Boolean).join(", "), plain = m.text && !m.document && !m.content && !m.attachments?.length;
      const words = plain ? `<div class="ds-chatMessage-one"><span class="ds-chatMessage-heard">${esc(name)}</span><div aria-hidden="true">${bubble}${meta}</div></div>` : bubble + meta;
      const glyphs = m.actions?.every((a) => a.glyph), actions = m.actions?.length ? `<div class="ds-chatMessage-actions"${glyphs ? " data-glyphs" : ""}>${m.actions.map((a) => (a.glyph ? ctx.render("iconButton", { emphasis: "tertiary", size: "compact", look: a.look, glyph: a.glyph, accessibilityLabel: a.label }) : ctx.render("button", { emphasis: a.emphasis ?? "secondary", size: "compact", label: a.label }))).join("")}</div>` : "";
      const avatar = m.avatar && p.kind !== "sent" ? `<div class="ds-chatMessage-avatar">${starts ? ctx.render("avatar", { ...m.avatar, size: "small" }) : ""}</div>` : "";
      return `<div ${ctx.attrs("chatMessage", p, { text: s.text })}${!plain && name ? ` role="group" aria-label="${esc(name)}"` : ""}>${avatar}<div class="ds-chatMessage-body"${sender ? ` data-ds-text="${s.metaText}"` : ""}><div class="ds-chatMessage-inside" data-ds-text="${s.text}">${words}${wait}${actions}</div></div></div>`;
    },
    attach(el) {
      const actions = el.querySelector(".ds-chatMessage-actions"), avatar = el.querySelector(":scope > .ds-chatMessage-avatar"), bubble = el.querySelector(".ds-chatMessage-bubble");
      if (actions) window.DSLibrary.parts.meet(actions);
      // At large text a bubble may be wider, and an avatar goes above the words when the longest of them does not fit beside it.
      const fit = () => {
        el.toggleAttribute("data-large", window.DSLibrary.textScale(el) > window.DSLibrary.CUT_UP_TO);
        if (!avatar || !bubble) return;
        el.removeAttribute("data-above");
        el.toggleAttribute("data-measure", true);
        const over = window.DSLibrary.textScale(el) > 1 && [...bubble.querySelectorAll(".ds-chatMessage-text, .ds-renderedMarkdown")].some((x) => x.scrollWidth > x.clientWidth + 1);
        el.removeAttribute("data-measure");
        el.toggleAttribute("data-above", over);
      };
      fit();
      let width = el.clientWidth;
      new ResizeObserver(() => { if (el.clientWidth !== width) { width = el.clientWidth; fit(); } }).observe(el);
    },
  });

  /* ---------- Chat Thread ---------- */
  /** The items of a thread with the place each message has in its group. `at` is when it was written, in milliseconds. */
  const chatGroups = (given) => {
    const items = given.map((x) => (x.kind && x.state === "working" ? { ...x, kind: "reply" } : x)); // It is drawn as one.
    const joins = (a, b) => Boolean(a?.kind && b?.kind) && a.kind === b.kind && a.kind !== "reply" && (a.sender ?? "") === (b.sender ?? "") && !(Math.abs(b.at - a.at) > GROUP_TIME);
    let avatar;
    return items.map((x, i) => {
      if (!x.kind) return x;
      const before = joins(items[i - 1], x), after = joins(x, items[i + 1]), group = x.kind === "reply" ? "single" : x.group ?? (before ? (after ? "middle" : "last") : after ? "first" : "single");
      avatar = x.avatar ?? (before ? avatar : undefined);
      return { ...x, avatar, group };
    });
  };
  const known = (items) => items.map((x, i) => ({ id: `message-${i}`, ...x }));
  const TALK = () => [
    { date: "Yesterday" },
    { kind: "sent", text: "Which walks are open in winter?", time: "18:02" },
    { kind: "reply", document: window.DSLibrary.markdown(ANSWER), actions: UNDER },
    { date: "Today" },
    ...three("received", { sender: "Mira Oak", avatar: { initials: "MO", accessibilityLabel: "" } }),
    { kind: "sent", text: "Is the shore path dry?", time: "9:44" },
    { kind: "reply", state: "working", status: "Reading the tide table" },
  ];
  define({
    id: "chatThread",
    groups: chatGroups,
    wide: true,
    sample: { newLabel: "New messages", accessibilityLabel: "Conversation" },
    extra: [
      { title: "newBelow", items: [{ label: "", props: { state: "newBelow", boxed: true } }] },
      { title: "few messages", items: [{ label: "bottom", props: { boxed: true, items: [{ date: "Today" }, { kind: "sent", text: "Is anyone up?", time: "6:12" }] } }] },
      { title: "earlier", items: [{ label: "a button", props: { start: "top", earlier: "Show earlier messages", items: known(three("sent")) } }, { label: "loading", props: { start: "top", state: "loadingEarlier", items: known(three("sent")) } }] },
    ],
    settings: [{ key: "dateLine", props: { start: "top" } }, { key: "gap", values: ["md", "xl"], props: { start: "top" } }, { key: "groupGap", values: ["xxs", "sm"], props: { start: "top", items: three("sent") } }],
    // `items` are Chat Message props, { date } for a date line or { content } for other HTML. An `id` keeps the reader's place when messages come above, and tells those from new ones: a thread that can change needs them.
    // `start: "bottom"` fills its parent and scrolls by itself. `earlier` is the label of the button that asks for more. `boxed` is the specimen's room.
    render(p, ctx) {
      const s = ctx.settings("chatThread"), items = chatGroups(p.items ?? TALK());
      const rule = s.dateLine === "rule" ? ctx.render("divider") : "";
      const date = (words) => `<div class="ds-chatThread-date">${rule}<span role="heading" aria-level="2" ${ctx.look({ class: "ds-chatThread-day", text: s.dateText, ...(s.dateLine === "pill" ? { fill: "neutral", radius: "full" } : {}) })}>${esc(words)}</span>${rule}</div>`;
      const item = (x, i) => `<div class="ds-chatThread-item" role="listitem" data-key="${esc(x.id ?? i)}"${x.id === undefined ? "" : " data-known"}${x.date ? " data-date" : ""}${["middle", "last"].includes(x.group) && items[i - 1]?.kind ? " data-joined" : ""}>${x.date ? date(x.date) : x.kind ? ctx.render("chatMessage", x) : x.content}</div>`;
      const more = p.state === "loadingEarlier" ? ctx.render("spinner", { size: "medium", accessibilityLabel: "Loading earlier messages" }) : p.earlier ? ctx.render("button", { emphasis: "tertiary", size: "compact", label: p.earlier }) : "";
      const list = `<div class="ds-chatThread-list" role="list" aria-label="${esc(p.accessibilityLabel)}"${p.start === "bottom" ? ' tabindex="0"' : ""}>${more ? `<div class="ds-chatThread-more" role="listitem">${more}</div>` : ""}${items.map(item).join("")}</div>`;
      const below = p.start === "bottom" ? `<div class="ds-chatThread-below">${ctx.render("fab", { size: "small", glyph: "arrowDown", labelContent: p.newLabel })}</div>` : "";
      const thread = `<div ${ctx.attrs("chatThread", p)}>${list}${below}<span class="ds-chatThread-said" role="status"></span></div>`;
      return p.boxed || (p.start === "bottom" && !p.items) ? `<div class="ds-chatThread-box">${thread}</div>` : thread;
    },
    attach(el) {
      const list = el.querySelector(":scope > .ds-chatThread-list"), status = el.querySelector(":scope > .ds-chatThread-said");
      const rows = () => [...list.children].filter((x) => x.dataset.key && !("date" in x.dataset)), isWorking = (x) => !!x.querySelector(".ds-chatMessage-working"), keys = (items) => items.map((x) => x.dataset.key);

      /*
       * What is announced: README, "New messages are announced politely". `said` holds the ids that were there whole or were announced, and `due` the ones
       * that were still working, both for as long as the conversation lives, so that a message that goes and comes back is not said again. A message
       * without an id is known by its number, and only from one state to the next.
       */
      let waiting = [], known, isLoading = el.dataset.state === "loadingEarlier";
      const hasId = (x) => "known" in x.dataset, isDue = (was, x) => (hasId(x) ? was.due : was.working).includes(x.dataset.key), isSaid = (was, x) => hasId(x) && was.said.includes(x.dataset.key);
      const wasThere = (was, x) => (hasId(x) ? isSaid(was, x) || isDue(was, x) : was.keys.includes(x.dataset.key));
      /** With nothing left of what was there it is another conversation. One that is only empty for now is still the same. */
      const isOther = (was, all) => was.keys.length > 0 && all.length > 0 && !all.some((x) => wasThere(was, x));
      const now = (was) => {
        const all = rows(), before = !was || isOther(was, all) ? { said: [], due: [] } : was, ids = all.filter(hasId);
        const said = [...new Set([...before.said, ...keys(ids.filter((x) => !isWorking(x)))])];
        return { keys: keys(all), working: keys(all.filter(isWorking)), said, due: [...new Set([...before.due, ...keys(ids.filter(isWorking))])].filter((key) => !said.includes(key)), isLoading };
      };
      /** The rows that came after the last one that was there. */
      const fresh = (was, all) => {
        if (isOther(was, all) || (!was.keys.length && was.isLoading)) return [];
        return all.slice(all.findLastIndex((x) => wasThere(was, x)) + 1);
      };
      const speak = () => requestAnimationFrame(() => {
        if (!waiting.length || !el.isConnected) return;
        status.replaceChildren(...waiting.flatMap((words) => [Object.assign(document.createElement("span"), { textContent: words }), " "]));
        waiting = [];
      });
      /** Says what is whole now and was not in `was`, in the thread's order. */
      const tell = (was) => {
        const all = rows(), isNew = new Set(fresh(was, all));
        const whole = all.filter((x) => (isNew.has(x) || isDue(was, x)) && !isSaid(was, x) && !isWorking(x));
        known = now(was);
        waiting.push(...whole.map((x) => (x.querySelector(".ds-chatMessage-heard, .ds-renderedMarkdown") ?? x).textContent.trim()));
        if (waiting.length) speak();
      };
      known = now();
      new MutationObserver(() => tell(known)).observe(list, { childList: true, subtree: true });

      const place = el.dataset.start === "bottom" ? this.follow(el, list) : undefined;
      el.thread = {
        read: () => ({ ...known, waiting, count: rows().length, ...place?.read(rows()) }),
        write: (was) => {
          place?.write(was, rows(), fresh(was, rows()).length > 0);
          waiting = [...was.waiting];
          tell(was);
        },
      };
    },
    /** Of a thread that scrolls by itself: it stays at its end while the person is there, and else keeps what they read in its place. */
    follow(el, list) {
      const button = el.querySelector(":scope > .ds-chatThread-below > button"), reach = parseFloat(getComputedStyle(el).getPropertyValue("--ds-size-touch"));
      const left = () => list.scrollHeight - list.clientHeight - list.scrollTop, end = (behavior = "instant") => list.scrollTo({ top: list.scrollHeight, behavior });
      let near = el.dataset.state !== "newBelow";
      const news = (on) => {
        if (on === (el.dataset.state === "newBelow")) return;
        if (!on && button === document.activeElement) list.focus({ preventScroll: true });
        el.dataset.state = on ? "newBelow" : "enabled";
      };
      /** Stays at the end while words come, for as long as the person is there. */
      const settle = () => { if (near) end(); };
      settle();
      list.addEventListener("scroll", () => { near = left() <= reach; if (near) news(false); }, { passive: true });
      button.addEventListener("click", (e) => { end(e.detail && !window.DSLibrary.parts.still() ? "smooth" : "instant"); list.focus({ preventScroll: true }); });
      const sizes = new ResizeObserver(settle);
      for (const x of [list, ...list.children]) sizes.observe(x);
      new MutationObserver((changes) => {
        const added = changes.flatMap((c) => [...c.addedNodes]).filter((x) => x.nodeType === 1);
        for (const x of added) sizes.observe(x);
        if (added.includes(list.lastElementChild)) { if (near) end(); else news(true); }
      }).observe(list, { childList: true });
      const under = (x) => x.getBoundingClientRect().top - list.getBoundingClientRect().top;
      return {
        // Where each row stood that shows, the first one first: that one may be gone.
        read: (rows) => ({ near, news: el.dataset.state === "newBelow", spots: rows.filter((x) => under(x) < list.clientHeight && under(x) + x.offsetHeight > 0).map((x) => ({ key: x.dataset.key, isKnown: "known" in x.dataset, by: under(x) })) }),
        write: (was, rows, hasNew) => {
          near = was.near;
          // Without an id a number says which message it is only while there are as many.
          const spot = was.spots.find((s) => (s.isKnown || rows.length === was.count) && rows.some((x) => x.dataset.key === s.key));
          if (near) end(); else if (spot) list.scrollTop += under(rows.find((x) => x.dataset.key === spot.key)) - spot.by;
          news(!near && (was.news || hasNew));
        },
      };
    },
    keep: { read: (el) => el.thread?.read(), write: (el, was) => { if (was) el.thread?.write(was); } },
  });

  /* ---------- Picture Overlay ---------- */
  /** `html` in a part of its own that stands on a picture, in the dark colours unless `mode` is "theme". */
  const onPicture = (ctx, name, html, mode = "dark") => {
    const v = mode === "dark" ? ctx.inMode("dark") : ctx;
    return v.mode === ctx.mode ? `<div class="ds-onPicture ${name}">${html}</div>` : v.scope(html, `ds-onPicture ${name}`);
  };
  /** `html`, such as a button, as it is drawn on a picture: in the dark colours, with a fill that nothing shows through. */
  const partOnPicture = (ctx, html) => onPicture(ctx, "", `<div class="ds-onPicture-corner">${html}</div>`);
  /** How much of a picture words may take before they move out from it. */
  const WORDS_MOST = 0.6;
  /** Keeps the words of `el` on its picture while they fit, and puts them under it when they take too much of it. `turned` hears which. */
  const settleWords = (el, frame, turned = () => {}) => {
    const words = el.querySelector(".ds-onPicture-words");
    if (!words) return;
    const home = words.parentElement, after = words.nextSibling;
    let width, height, tall;
    const settle = () => {
      if (frame.clientWidth === width && frame.clientHeight === height && words.offsetHeight === tall) return;
      ({ clientWidth: width, clientHeight: height } = frame);
      home.insertBefore(words, after);
      el.removeAttribute("data-out");
      const on = words.parentElement, out = words.offsetHeight > height * WORDS_MOST || on.scrollHeight > on.clientHeight + 1; // Or when they and the corners do not fit together.
      if (out) frame.after(words);
      el.toggleAttribute("data-out", out);
      tall = words.offsetHeight;
      turned(out);
    };
    settle();
    // The words get taller too, with the text size or a new title.
    const watch = new ResizeObserver(settle);
    watch.observe(frame);
    watch.observe(words);
  };
  /** The Page Indicator on a pill, where no words give it a ground. */
  const dotsOnPicture = (ctx, props, mode) => onPicture(ctx, "ds-onPicture-pill", ctx.render("pageIndicator", props), mode);
  const heart = (ctx) => ctx.render("iconButton", { emphasis: "secondary", size: "compact", look: "onPicture", glyph: "heart", accessibilityLabel: "Save" });
  define({
    id: "pictureOverlay",
    parts: { onPicture, partOnPicture, settleWords },
    wide: true,
    sample: { accessibilityLabel: "" },
    extra: [
      { title: "a gallery", items: [{ label: "", make: (ctx) => ({ picture: ctx.render("image", { source: "sample:3", ratio: "square", accessibilityLabel: "A bay between two hills" }), topEnd: ctx.render("tag", { label: "2 of 5" }), indicator: { count: 5, current: 2 } }) }] },
      { title: "a teaser", items: ["bottom", "top"].map((wordsPlace) => ({ label: wordsPlace, make: (ctx) => ({ wordsPlace, picture: ctx.render("image", { source: "sample:5", ratio: "square", accessibilityLabel: "An old town at dusk" }), topStart: ctx.render("tag", { label: "New", tone: "accent" }), bottomEnd: ctx.render("button", { size: "compact", emphasis: "secondary", look: "onPicture", label: "Plan a visit" }), title: "The old town", caption: "Ten minutes from the station" }) })) },
      { title: "pressable", items: [{ label: "try it", make: (ctx) => ({ pressable: true, picture: ctx.render("image", { source: "sample:2", ratio: "wide", accessibilityLabel: "Hills at night" }), accessibilityLabel: "Hills at night", topEnd: heart(ctx), title: "A night on the hill" }) }] },
      { title: "160 units", items: [{ label: "", make: (ctx) => ({ small: true, picture: ctx.render("image", { source: "sample:1", ratio: "square", accessibilityLabel: "Hills under a low sun" }), topStart: ctx.render("tag", { label: "Open late" }), topEnd: heart(ctx), title: "Hill hut" }) }] },
    ],
    settings: [{ key: "pad", values: ["sm", "md", "lg"] }, { key: "shade" }, { key: "shade", note: "at the top", props: { wordsPlace: "top" } }],
    // `picture` is HTML, usually an Image, and gives the size and the corners. The four corners take HTML or a list of it, `indicator` Page Indicator props.
    // `pressable` makes the picture and its words one button, named by `accessibilityLabel` and the words. `small` is the specimen's width.
    render(p, ctx) {
      const s = ctx.settings("pictureOverlay"), m = p.picture !== undefined ? p : { ...p, picture: ctx.render("image", { source: "sample:1", ratio: "square", accessibilityLabel: "Hills under a low sun" }), topStart: ctx.render("tag", { label: "New" }), topEnd: heart(ctx), title: "The long way up", caption: "Four hours, best in May" };
      const corner = (name) => { const html = [m[name]].flat().filter(Boolean).join(""); return html ? `<div class="ds-onPicture-corner" data-at="${name}">${html}</div>` : ""; };
      const line = (name, role, words) => (words ? `<span ${ctx.look({ class: `ds-onPicture-${name}`, text: role })}>${esc(words)}</span>` : "");
      const words = m.title || m.caption, row = (at, html) => (html ? `<div class="ds-onPicture-row" data-at="${at}">${html}</div>` : "");
      const dots = m.indicator ? (words ? `<div class="ds-onPicture-dots">${ctx.render("pageIndicator", m.indicator)}</div>` : dotsOnPicture(ctx, m.indicator, p.mode)) : "";
      const on = (words ? `<div class="ds-onPicture-words">${line("title", s.titleText, m.title)}${line("caption", s.captionText, m.caption)}</div><i class="ds-onPicture-shade" aria-hidden="true"></i>` : "")
        + row("top", corner("topStart") + corner("topEnd")) + row("bottom", corner("bottomStart") + dots + corner("bottomEnd"));
      const hit = p.pressable ? `<button type="button" ${ctx.look({ class: "ds-pictureOverlay-hit", press: true })} aria-label="${esc([p.accessibilityLabel, m.title, m.caption].filter(Boolean).join(", "))}"></button>` : "";
      return `<div ${ctx.attrs("pictureOverlay", p)}${words ? " data-words" : ""}${p.small ? " data-small" : ""}><div class="ds-pictureOverlay-frame">${p.pressable ? `<div aria-hidden="true">${m.picture}</div>` : m.picture}${hit}${onPicture(ctx, "ds-pictureOverlay-on", on, p.mode)}</div></div>`;
    },
    attach(el) {
      const frame = el.querySelector(":scope > .ds-pictureOverlay-frame"), picture = frame.querySelector(".ds-image, .ds-carousel, img"), rows = [...frame.querySelectorAll(":scope > .ds-pictureOverlay-on > .ds-onPicture-row")];
      if (picture) frame.style.borderRadius = getComputedStyle(picture).borderRadius;
      for (const row of rows) window.DSLibrary.parts.meet(row);
      // Corners that would touch keep apart and wrap: one that fits in its half stays whole, and the other has the rest.
      const share = () => { for (const row of rows) {
        row.removeAttribute("data-tight");
        row.toggleAttribute("data-measure", true);
        const gap = parseFloat(getComputedStyle(row).columnGap), widths = [...row.children].map((x) => x.offsetWidth), over = widths.reduce((sum, x) => sum + x, 0) + gap * (widths.length - 1) > row.clientWidth;
        row.removeAttribute("data-measure");
        [...row.children].forEach((x, i) => x.toggleAttribute("data-fits", over && widths[i] <= (row.clientWidth - gap) / 2));
        row.toggleAttribute("data-tight", over);
      } };
      share();
      new ResizeObserver(share).observe(frame);
      settleWords(el, frame);
    },
  });

  /* ---------- Clamped Content ---------- */
  /** What moves `el` along when it scrolls. */
  const scrollerOf = (el) => { for (let x = el.parentElement; x && x !== document.body; x = x.parentElement) if (/auto|scroll/.test(getComputedStyle(x).overflowY)) return x; return document.scrollingElement; };
  /** The heights in touch targets, and by how much more content may be taller and still show whole. */
  const CLAMP = { short: 2, regular: 4, tall: 8 }, SPARE = 0.5;
  const READING = "The path starts behind the boat house and keeps close to the water for the first hour. It is flat, and wide enough for two.\n\nAfter the second bridge it turns inland and climbs through the pines. The ground is soft here, so take shoes that may get wet.\n\n- Water at the start and at the hut\n- A bench at every bridge\n- No shade on the last part\n\nThe top is a flat rock with room for a few people. On a clear day the whole bay can be seen from it, and the lighthouse on the far side.\n\nGo back the same way, or follow the [road](https://example.com) down to the village. The last bus leaves at half past seven.";
  const reading = (ctx, text = READING) => ctx.render("renderedMarkdown", { document: window.DSLibrary.markdown(text) });
  define({
    id: "clampedContent",
    wide: true,
    sample: { moreLabel: "Show more", lessLabel: "Show less" },
    extra: [
      { title: "short enough", items: [{ label: "", make: (ctx) => ({ content: reading(ctx, "Open every day until six.") }) }] },
      { title: "on a sunken Surface", items: [{ label: "", make: (ctx) => ({ surface: true }) }] },
      { title: "stays open", items: [{ label: "", props: { height: "short", lessLabel: "" } }] },
    ],
    settings: [{ key: "cut" }, { key: "align" }],
    // `content` is HTML. Without `lessLabel` the button goes once the content is open. `surface` puts a specimen on a Surface.
    render(p, ctx) {
      const open = p.state === "expanded", label = open ? p.lessLabel : p.moreLabel;
      const button = ctx.render("button", { emphasis: "tertiary", size: "compact", label: label || p.moreLabel }).replace("<button ", `<button aria-expanded="${open}" data-more="${esc(p.moreLabel)}" data-less="${esc(p.lessLabel)}"${open && !p.lessLabel ? " hidden" : ""} `);
      const html = `<div ${ctx.attrs("clampedContent", p)} style="--clamp:calc(var(--ds-size-touch) * ${CLAMP[p.height]} * var(--ds-text-scale, 1))"><div class="ds-clampedContent-window"><div class="ds-clampedContent-inside">${p.content ?? reading(ctx)}</div></div><div class="ds-clampedContent-foot">${button}</div></div>`;
      return p.surface ? ctx.render("surface", { level: "sunken", content: html }) : html;
    },
    attach(el) {
      const box = el.querySelector(":scope > .ds-clampedContent-window"), inside = box.firstElementChild, foot = el.querySelector(":scope > .ds-clampedContent-foot"), button = foot.firstElementChild, word = button.querySelector(".ds-button-content > span");
      const touch = parseFloat(getComputedStyle(el).getPropertyValue("--ds-size-touch")), still = window.DSLibrary.parts.still, findable = "onbeforematch" in document.body;
      const CONTROLS = window.DSLibrary.focus.FOCUSABLE;
      let away = [];
      const isOpen = () => el.dataset.state === "expanded";
      const back = () => { for (const [x, was] of away) { x.hidden = false; x.inert = was; } away = []; };
      /** The bottom of the last whole line of text above `y`. */
      const lastLine = (y) => {
        const walk = document.createTreeWalker(inside, NodeFilter.SHOW_TEXT), range = document.createRange();
        let best = 0;
        while (walk.nextNode()) { range.selectNodeContents(walk.currentNode); for (const r of range.getClientRects()) if (r.height && r.bottom <= y + 0.5) best = Math.max(best, r.bottom); }
        return best;
      };
      /** Takes what lies under `y` away from focus, taps and a screen reader. A search on the page still finds it where the browser can. */
      const hide = (parent, y) => {
        for (const x of parent.children) {
          const r = x.getBoundingClientRect();
          if (!r.height || r.bottom <= y + 1) continue;
          const css = getComputedStyle(x), control = x.matches(CONTROLS);
          if (r.top < y - 1 && !control) { hide(x, y); continue; }
          away.push([x, x.inert]);
          if (findable && !control && /^(block|flex|grid|list-item|flow-root)$/.test(css.display)) x.hidden = "until-found"; else x.inert = true;
        }
      };
      let seen;
      const settle = () => {
        back();
        const scale = window.DSLibrary.textScale(el), most = touch * CLAMP[el.dataset.height] * scale, tall = inside.offsetHeight, whole = tall <= most + touch * SPARE;
        el.toggleAttribute("data-whole", whole);
        foot.hidden = whole || (isOpen() && !button.dataset.less);
        if (whole || isOpen()) { box.style.removeProperty("block-size"); seen = [el.clientWidth, inside.offsetHeight, scale].join(); return; }
        const at = box.getBoundingClientRect(), zoom = at.width / box.offsetWidth || 1;
        let height = most;
        if (el.dataset.setCut === "plain") { const line = lastLine(at.top + most * zoom); if (line > at.top) height = (line - at.top) / zoom; }
        box.style.blockSize = `${height}px`;
        hide(inside, at.top + height * zoom);
        seen = [el.clientWidth, inside.offsetHeight, scale].join();
      };
      const turn = (open, { moveFocus = true } = {}) => {
        const from = box.offsetHeight, first = away[0]?.[0], top = foot.getBoundingClientRect().top;
        el.dataset.state = open ? "expanded" : "collapsed";
        button.setAttribute("aria-expanded", open);
        word.textContent = open && button.dataset.less ? button.dataset.less : button.dataset.more;
        settle();
        // Closing keeps the button where it was on the screen.
        if (!open) { const scroller = scrollerOf(el), page = scroller === document.scrollingElement, k = page ? 1 : scroller.getBoundingClientRect().height / scroller.offsetHeight || 1; scroller.scrollBy({ top: (foot.getBoundingClientRect().top - top) / k, behavior: "instant" }); }
        else if (!still()) box.animate([{ blockSize: `${from}px`, overflow: "clip" }, { blockSize: `${box.offsetHeight}px`, overflow: "clip" }], { duration: parseFloat(getComputedStyle(el).getPropertyValue("--ds-motion-standard")), easing: getComputedStyle(el).getPropertyValue("--ds-motion-easing") });
        if (open && foot.hidden && moveFocus && first) { const to = first.matches(CONTROLS) ? first : first.querySelector(CONTROLS) ?? first; if (!to.matches(CONTROLS)) to.tabIndex = -1; to.focus({ preventScroll: true }); }
      };
      settle();
      button.addEventListener("click", () => turn(!isOpen()));
      inside.addEventListener("beforematch", () => { if (!isOpen()) turn(true, { moveFocus: false }); });
      const watch = new ResizeObserver(() => { if ([el.clientWidth, inside.offsetHeight, window.DSLibrary.textScale(el)].join() !== seen) settle(); });
      watch.observe(el);
      watch.observe(inside);
      el.clamp = { open: isOpen, turn };
    },
    keep: { first: true, read: (el) => el.clamp?.open(), write: (el, open) => { if (el.clamp && open !== undefined && open !== el.clamp.open()) el.clamp.turn(open, { moveFocus: false }); } },
  });
})();
