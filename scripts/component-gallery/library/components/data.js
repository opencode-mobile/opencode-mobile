// Cards and data display. Recipe: ../README.md
(() => {
  const { define, esc } = window.DSLibrary;

  let serial = 0;

  /* ---------- Card ---------- */
  define({
    id: "card",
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
      const look = { fill: { plain: "surface", raised: "raised", tonal: "tonal" }[p.emphasis], stroke: s.stroke, radius: s.radius, elevation: raised ? s.elevation : "none", press: p.pressable || p.state === "pressed" };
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
    extra: [{ title: "leading icon", items: [{ label: "success", props: { tone: "success", label: "Paid", leadingIcon: "check" } }, { label: "danger", props: { tone: "danger", label: "Late", leadingIcon: "clock" } }] }, { title: "icon only", items: ["success", "warning", "danger"].map((tone, i) => ({ label: tone, props: { tone, label: "", leadingIcon: ["check", "clock", "close"][i], accessibilityLabel: ["On time", "Running late", "Cancelled"][i] } })) }],
    compare: [{}, { tone: "accent", label: "New" }, { tone: "success", label: "Paid", leadingIcon: "check" }, { tone: "danger", label: "Late" }],
    // With an empty `label` the tag is a round or square mark, named by `accessibilityLabel`.
    render(p, ctx) {
      const s = ctx.settings("tag"), bare = !p.label;
      return `<span ${ctx.attrs("tag", p, { fill: s.fill, tone: p.tone, stroke: s.stroke, radius: s.radius, text: s.text })}${bare ? ` data-bare role="img" aria-label="${esc(p.accessibilityLabel)}"` : ""}>${p.leadingIcon ? ctx.icon(p.leadingIcon, "small") : ""}${bare ? "" : `<span>${esc(p.label)}</span>`}</span>`;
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

  /* ---------- Selectable Card ---------- */
  define({
    id: "selectableCard",
    sample: { glyph: "home", title: "Cabin", body: "Quiet, by the water" },
    wide: true,
    extra: [{ title: "pick one", items: [
      { label: "", props: { name: "stay", state: "selected" } },
      { label: "", props: { name: "stay", glyph: "globe", title: "Hostel", body: "In the middle of town" } },
      { label: "", props: { name: "stay", glyph: "moon", title: "Tent", body: "Under the pines" } },
    ] }],
    compare: [{ name: "compare", state: "selected" }, { name: "compare", glyph: "moon", title: "Tent", body: "Under the pines" }],
    // A native radio button inside a label. Cards with the same `name` are one set of choices.
    render(p, ctx) {
      const s = ctx.settings("selectableCard"), name = p.name ? `ds-${p.name}-${ctx.style.id}` : `ds-choice-${++serial}`;
      const look = { fill: "surface", stroke: s.stroke, radius: s.radius, elevation: s.elevation, press: true };
      return `<label ${ctx.attrs("selectableCard", p, look)}><input type="radio" name="${esc(name)}"${p.state === "selected" ? " checked" : ""}${p.state === "disabled" ? " disabled" : ""}>`
        + `${p.glyph ? ctx.icon(p.glyph) : ""}<span class="ds-selectableCard-text"><span ${ctx.look({ text: "heading" })}>${esc(p.title)}</span>${p.body ? `<span ${ctx.look({ class: "ds-selectableCard-body", text: "body" })}>${esc(p.body)}</span>` : ""}</span>`
        + `${s.selected === "check" ? `<span class="ds-selectableCard-check">${ctx.icon("check", "small")}</span>` : ""}</label>`;
    },
    attach: (el) => window.DSLibrary.giveWay(el, { before: ":scope > .ds-glyph", words: ".ds-selectableCard-text", after: ".ds-selectableCard-check" }),
  });

  /* ---------- Stat Tile ---------- */
  define({
    id: "statTile",
    sample: { label: "Distance", value: "42 km", delta: "12%" },
    compare: [{ trend: "up" }, { label: "Stops", value: "7", trend: "down", delta: "2" }],
    render(p, ctx) {
      const s = ctx.settings("statTile"), up = p.trend === "up";
      const delta = p.trend === "none" || !p.delta ? "" : `<span role="img" aria-label="${up ? "Up" : "Down"} ${esc(p.delta)}" ${ctx.look({ class: "ds-statTile-delta", text: "labelSmall" })}>${ctx.icon(up ? "chevronUp" : "chevronDown", "small")}<span dir="auto">${esc(p.delta)}</span></span>`;
      return `<div ${ctx.attrs("statTile", p, { fill: "surface", stroke: s.stroke, radius: s.radius, elevation: s.elevation })}><span ${ctx.look({ class: "ds-statTile-label", text: s.labelText })}>${esc(p.label)}</span>`
        + `<span class="ds-statTile-line"><span ${ctx.look({ class: "ds-statTile-value", text: s.valueText })}>${esc(p.value)}</span>${delta}</span></div>`;
    },
  });

  /* ---------- Meter ---------- */
  define({
    id: "meter",
    sample: { value: 0.62, label: "Storage" },
    wide: true,
    extra: [{ title: "segment tones", items: ["success", "warning", "danger"].map((tone, i) => ({ label: tone, props: { kind: "segments", tone, value: [0.25, 0.75, 1][i] } })) }, { title: "segments: 4", items: [{ label: "valueText", props: { kind: "segments", segments: 4, value: 0.75, label: "Checklist", valueText: "3 of 4" } }, { label: "no value", props: { kind: "segments", segments: 4, value: 0.5, label: "2 of 4 · Pack the tent", valueText: "" } }] }],
    compare: [{}, { kind: "segments", value: 0.38, label: "Battery" }, { tone: "danger", value: 0.92, label: "Data" }],
    // `value` is a fraction from 0 to 1, as in Progress Bar. `segments` is how many dashes; `valueText` stands in for the percentage, "" for none.
    render(p, ctx) {
      const count = Math.max(1, Math.round(p.segments ?? 8)), s = ctx.settings("meter"), tone = p.tone === "accent" ? s.color : p.tone, value = Math.round(Math.min(1, Math.max(0, p.value)) * 100);
      const track = { fill: "sunken", stroke: s.stroke, radius: s.radius }, lit = Math.round(Math.min(1, Math.max(0, p.value)) * count);
      const bar = p.kind === "bar"
        ? `<span ${ctx.look({ class: "ds-meter-track", ...track })}><span class="ds-meter-fill" data-fill="${tone}" style="--value:${value}%"></span></span>`
        : `<span class="ds-meter-segments">${Array.from({ length: count }, (_, i) => `<span ${ctx.look({ class: "ds-meter-track", ...track })}>${i < lit ? `<span class="ds-meter-fill" data-fill="${tone}" style="--value:100%"></span>` : ""}</span>`).join("")}</span>`;
      return `<div ${ctx.attrs("meter", p)} role="meter" aria-label="${esc(p.label)}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${value}"${p.valueText ? ` aria-valuetext="${esc(p.valueText)}"` : ""}><span class="ds-meter-head" aria-hidden="true"><span ${ctx.look({ text: "label" })}>${esc(p.label)}</span><span ${ctx.look({ class: "ds-meter-value", text: "caption" })}>${esc(p.valueText ?? `${value}%`)}</span></span>${bar}</div>`;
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
    extra: [{ title: "a button in each item", items: [{ label: "paged", make: (ctx) => ({ kind: "paged", pages: placesToOpen(ctx, "wide") }) }, { label: "peek, 88%", make: (ctx) => ({ kind: "peek", itemWidth: "88%", pages: placesToOpen(ctx, "square") }) }] }, { title: "itemWidth, peek", items: [{ label: "120 units", props: { kind: "peek", itemWidth: 120 } }, { label: "88%", props: { kind: "peek", itemWidth: "88%" } }] }],
    compare: [{ kind: "peek" }, { kind: "paged" }],
    // `pages` is a list of HTML strings. `itemWidth` is a number of units or a share of the content width, such as "88%".
    // A `ds-page` event says which item is first, counted from 0, whenever that changes.
    render(p, ctx) {
      const pages = p.pages ?? PLACES.map((x) => place(ctx, x, p.kind === "paged" ? "wide" : "square"));
      const width = p.kind === "paged" ? "100%" : typeof p.itemWidth === "number" ? `${p.itemWidth}px` : p.itemWidth;
      return `<div ${ctx.attrs("carousel", p)}><div class="ds-carousel-row" tabindex="0" role="region" aria-label="${esc(p.accessibilityLabel)}" style="--item:${esc(width)}">${pages.map((html) => `<div class="ds-carousel-item">${html}</div>`).join("")}</div>${p.kind === "paged" ? ctx.render("pageIndicator", { count: pages.length, current: 1 }) : ""}</div>`;
    },
    attach(el) {
      const row = el.querySelector(".ds-carousel-row"), items = [...row.children], dots = el.querySelector(":scope > .ds-pageIndicator");
      let at = 0;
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
    settings: [{ key: "pictureRadius", values: ["none", "sm", "lg"] }, { key: "titleLines", props: { title: "Every walk that ends at a harbour" } }],
    compare: [{}, { shape: "circle", align: "center", source: "sample:4", title: "Robin", caption: "" }],
    extra: [
      { title: "words", items: [{ label: "title", props: { caption: "" } }, { label: "caption", props: { title: "", caption: "Quiet routes for a rainy week, chosen for you" } }, { label: "none", props: { title: "", caption: "", accessibilityLabel: "Hills under a low sun" } }] },
      { title: "long words", items: [{ label: "", props: { source: "sample:3", title: "Every walk that ends at a harbour with a late ferry home", caption: "From places you follow, plus a few picks for you and your friends" } }] },
      { title: "circle, center", items: [{ label: "", props: { shape: "circle", align: "center", source: "sample:4", title: "Robin", caption: "Guide" } }] },
      { title: "badge", items: ["top", "bottom"].flatMap((badgePlace) => ["square", "wide", "circle"].map((shape) => ({ label: `${shape}, ${badgePlace}`, props: { shape, badgePlace, title: "", caption: "", accessibilityLabel: "Hills", badge: { kind: "count", count: 3, accessibilityLabel: "3 new" } } }))) },
      { title: "badge, others", items: [["dot", { kind: "dot" }], ["glyph", { kind: "glyph", glyph: "check", tone: "accent" }], ["Tag", { label: "New", tone: "accent" }], ["Tag, bottom", { label: "Last day", tone: "danger" }]].map(([label, badge]) => ({ label, props: { title: "", caption: "", accessibilityLabel: "Hills", badge, badgePlace: label.endsWith("bottom") ? "bottom" : "top" } })) },
      { title: "picture failed", items: [{ label: "", props: { source: "data:,", title: "Lost photo" } }] },
    ],
    // `badge` is Badge props, or Tag props, which have a `label`.
    render(p, ctx) {
      const s = ctx.settings("mediaTile"), tag = p.badge?.label !== undefined, name = [p.accessibilityLabel ?? [p.title, p.caption].filter(Boolean).join(", "), p.badge && (p.badge.accessibilityLabel ?? p.badge.label)].filter(Boolean).join(", ");
      const badge = p.badge ? `<span class="${tag ? "" : "ds-corner "}ds-mediaTile-badge" data-place="${p.badgePlace}">${ctx.render(tag ? "tag" : "badge", p.badge)}</span>` : "";
      const picture = `<span class="ds-mediaTile-picture" aria-hidden="true">${ctx.render("image", { source: p.source, ratio: p.shape === "wide" ? "wide" : "square", accessibilityLabel: "" })}${badge}</span>`;
      const line = (part, role, words) => (words ? `<span ${ctx.look({ class: `ds-mediaTile-${part}`, text: role })}>${esc(words)}</span>` : "");
      const words = line("title", s.titleText, p.title) + line("caption", s.captionText, p.caption);
      return `<button type="button" ${ctx.attrs("mediaTile", p, { press: true })}${s.pictureRadius === "full" ? " data-full" : ""} aria-label="${esc(name)}"${p.state === "disabled" ? " disabled" : ""}>${picture}${words ? `<span class="ds-mediaTile-words">${words}</span>` : ""}</button>`;
    },
    attach: (el) => el.toggleAttribute("data-whole", window.DSLibrary.textScale(el) > window.DSLibrary.CUT_UP_TO),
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
    extra: [{ title: "tones", items: [{ label: "", props: { kind: "block", code: "stops:\n-  Fish market\n+  Corner bakery\n   Harbour light", tones: ["muted", "danger", "success"] } }] }, { title: "several lines", items: [{ label: "block", props: { kind: "block", code: "git switch -c new-idea\ngit commit --message \"Try a different order for the opening chapter\"\ngit push" } }] }],
    compare: [{ kind: "inline" }, { kind: "block", code: "npm install\nnpm run build" }],
    // `tones` colours the lines of a block, by place: "success", "danger", "muted" or nothing.
    // Inline code copies when pressed; a block has a copy button. Both show the copied state for a moment.
    render(p, ctx) {
      const s = ctx.settings("codeSnippet"), look = { fill: s.fill, stroke: s.stroke, radius: s.radius };
      const status = `<span class="ds-codeSnippet-copied" data-ds-text="labelSmall">${ctx.icon("check", "small")}<span>Copied</span></span>`;
      if (p.kind === "inline") return `<button type="button" ${ctx.attrs("codeSnippet", p, { ...look, text: "code", press: true })} aria-label="Copy ${esc(p.code)}"><code dir="ltr">${esc(p.code)}</code><span class="ds-codeSnippet-copied">${ctx.icon("check", "small")}</span></button>`;
      return `<div ${ctx.attrs("codeSnippet", p, look)}><pre tabindex="0" dir="ltr" data-ds-text="code"><code>${p.tones ? p.code.split("\n").map((line, i) => `<span class="ds-codeSnippet-line"${p.tones[i] ? ` data-tone="${p.tones[i]}"` : ""}>${esc(line)}\n</span>`).join("") : esc(p.code)}</code></pre>`
        + `<button type="button" ${ctx.look({ class: "ds-codeSnippet-copy", press: true })} aria-label="${p.state === "copied" ? "Copied" : "Copy"}"><span class="ds-codeSnippet-idle">${ctx.icon("copy", "small")}</span>${status}</button></div>`;
    },
    attach(element) {
      const button = element.matches("button") ? element : element.querySelector("button"), label = button.getAttribute("aria-label");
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
    proportion: { points: [["Path", 9.2], ["Street", 5.1], ["Forest", 2.8], ["Beach", 1.3]].map(([label, value]) => ({ label, value, text: `${value} km` })), accessibilityLabel: "Ground" },
  };
  /** How many parts have a colour of their own. After these they begin again. */
  const COLOURS = 5;
  const TALL = { sparkline: 40, bar: 120, band: 120 };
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
      { title: "empty", items: ["sparkline", "bar", "band", "proportion"].map((kind) => ({ label: kind, props: { kind, state: "empty" } })) },
    ],
    settings: [
      ...["sparkline", "bar", "band"].map((kind) => ({ key: "color", note: kind, props: { kind } })), { key: "restColor", props: { kind: "bar" } },
      { key: "radius", props: { kind: "bar" }, values: ["none", "xs", "full"] }, { key: "barEnds", props: { kind: "bar" }, with: { radius: "sm" } }, { key: "gap", props: { kind: "bar" }, values: ["xxs", "sm", "lg"] },
      { key: "stroke", props: { kind: "sparkline" }, values: ["thin", "thick"] }, { key: "line", props: { kind: "sparkline" } }, { key: "area", props: { kind: "sparkline" } },
      { key: "track", props: { kind: "proportion" } }, { key: "parts", props: { kind: "proportion" } },
    ],
    // `points` are { label, value, text }, with { low, high } in place of a value for a band; one without a value is a gap. `text` is the value in
    // words. `chosen` is an index, -1 for none, and the last point of a sparkline when left out. `height` is that of the drawing, in units.
    render(p, ctx) {
      const s = ctx.settings("charts"), own = CHART_SAMPLES[p.kind], points = p.state === "empty" ? [] : p.points ?? own.points, chosen = p.chosen ?? (p.points ? -1 : own.chosen ?? -1);
      const known = points.filter((x) => (x.value ?? x.low) !== undefined && (x.value ?? x.low) !== null), name = p.accessibilityLabel ?? own.accessibilityLabel, high = p.highText ?? (p.points ? "" : own.highText), low = p.lowText ?? (p.points ? "" : own.lowText);
      const outer = `${ctx.attrs("charts", { ...p, state: known.length ? p.state : "empty" })} role="group" aria-label="${esc([name, known.length ? p.summary : p.emptyText].filter(Boolean).join(", "))}"`, tall = `--tall:${p.height ?? TALL[p.kind] ?? 0}px`;
      if (!known.length) return `<div ${outer}><div class="ds-charts-none" style="${tall}" aria-hidden="true"><span ${ctx.look({ text: s.labelText })}>${esc(p.emptyText)}</span></div></div>`;
      const spoken = `<ul class="ds-charts-values">${known.map((x) => `<li>${esc([x.label, x.text || (x.value ?? `${x.low} – ${x.high}`)].filter((y) => y !== "").join(", "))}</li>`).join("")}</ul>`;
      if (p.kind === "proportion") {
        const total = known.reduce((n, x) => n + x.value, 0) || 1;
        return `<div ${outer}><div class="ds-charts-parts" aria-hidden="true">${known.map((x, i) => (x.value > 0 ? `<i data-part="${i % COLOURS}" style="flex-grow:${x.value / total}"></i>` : "")).join("")}</div>`
          + `<ul class="ds-charts-key" data-ds-text="${s.labelText}">${known.map((x, i) => `<li><i data-part="${i % COLOURS}" aria-hidden="true"></i><span>${esc(x.label)}</span> <b>${esc(x.text || x.value)}</b></li>`).join("")}</ul></div>`;
      }
      if (p.kind === "sparkline") {
        const values = known.map((x) => x.value), least = Math.min(...values), most = Math.max(...values), at = Math.min(known.length - 1, p.chosen >= 0 ? p.chosen : known.length - 1);
        const dots = values.map((v, i) => [+(known.length > 1 ? (i / (known.length - 1)) * 100 : 50).toFixed(2), +(most > least ? 100 - ((v - least) / (most - least)) * 100 : 50).toFixed(2)]), line = linePath(dots, s.line === "smooth");
        return `<div ${outer}><div class="ds-charts-line" style="${tall}" aria-hidden="true"><div class="ds-charts-ink"><svg viewBox="0 0 100 100" preserveAspectRatio="none">${s.area === "fill" ? `<path class="ds-charts-area" d="${line}L${dots.at(-1)[0]} 100L${dots[0][0]} 100z"/>` : ""}<path d="${line}"/></svg><i style="inset-inline-start:${dots[at][0]}%;inset-block-start:${dots[at][1]}%"></i></div></div>${spoken}</div>`;
      }
      const band = p.kind === "band", most = Math.max(...known.map((x) => x.high ?? x.value)), least = band ? Math.min(...known.map((x) => x.low)) : 0, part = (v) => (most > least ? (v - least) / (most - least) : 1);
      const columns = points.map((x, i) => {
        const on = i === chosen, none = !known.includes(x);
        const bar = none ? "" : band ? `<i class="ds-charts-band" style="inset-block:${share(1 - part(x.high))} ${share(part(x.low))}"></i>` : `<i class="ds-charts-bar"${x.value > 0 ? "" : " data-zero"} style="block-size:${share(part(x.value))}"></i>`;
        return `<div class="ds-charts-column"${on ? " data-chosen" : ""}><div class="ds-charts-slot">${on && p.showValue && !band && x.text ? `<span class="ds-charts-value" style="inset-block-end:${share(part(x.value))}">${esc(x.text)}</span>` : ""}${bar}</div><span class="ds-charts-label">${esc(x.label)}</span></div>`;
      }).join("");
      return `<div ${outer}${chosen < 0 ? " data-all" : ""}${p.showValue ? " data-values" : ""}><div class="ds-charts-plot" style="${tall}" data-ds-text="${s.labelText}" aria-hidden="true"><div class="ds-charts-columns" style="--count:${points.length}">${columns}</div>${band && (high || low) ? `<div class="ds-charts-ends"><span>${esc(high)}</span><span>${esc(low)}</span></div>` : ""}</div>${spoken}</div>`;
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
})();
