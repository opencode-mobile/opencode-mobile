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
    extra: [{ title: "leading icon", items: [{ label: "success", props: { tone: "success", label: "Paid", leadingIcon: "check" } }, { label: "danger", props: { tone: "danger", label: "Late", leadingIcon: "clock" } }] }, { title: "icon only", items: ["success", "warning", "danger"].map((tone, i) => ({ label: tone, props: { tone, label: "", leadingIcon: ["check", "clock", "close"][i], accessibilityLabel: ["On track", "At risk", "Off track"][i] } })) }],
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
    sample: { count: 3 },
    extra: [
      { title: "counts", items: [1, 24, 128].map((count) => ({ label: String(count), props: { kind: "count", count } })) },
      { title: "count tones", items: ["danger", "accent", "neutral"].map((tone) => ({ label: tone, props: { kind: "count", tone } })) },
    ],
    compare: [{ kind: "dot" }, { kind: "count" }, { kind: "count", count: 128, tone: "accent" }, { kind: "count", count: 12, tone: "neutral" }],
    render(p, ctx) {
      const s = ctx.settings("badge"), dot = p.kind === "dot";
      return `<span ${ctx.attrs("badge", p, { fill: "solid", tone: p.tone, stroke: s.stroke, radius: s.radius, text: s.text })}${dot ? ` role="img" aria-label="${esc(p.accessibilityLabel ?? "New")}"` : ""}>${dot ? "" : p.count > MOST ? `${MOST}+` : esc(p.count)}</span>`;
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
  });

  /* ---------- Stat Tile ---------- */
  define({
    id: "statTile",
    sample: { label: "Distance", value: "42 km", delta: "12%" },
    compare: [{ trend: "up" }, { label: "Stops", value: "7", trend: "down", delta: "2" }],
    render(p, ctx) {
      const s = ctx.settings("statTile"), up = p.trend === "up";
      const delta = p.trend === "none" || !p.delta ? "" : `<span role="img" aria-label="${up ? "Up" : "Down"} ${esc(p.delta)}" ${ctx.look({ class: "ds-statTile-delta", text: "labelSmall" })}>${ctx.icon(up ? "chevronUp" : "chevronDown", "small")}${esc(p.delta)}</span>`;
      return `<div ${ctx.attrs("statTile", p, { fill: "surface", stroke: s.stroke, radius: s.radius, elevation: s.elevation })}><span ${ctx.look({ class: "ds-statTile-label", text: s.labelText })}>${esc(p.label)}</span>`
        + `<span class="ds-statTile-line"><span ${ctx.look({ text: s.valueText })}>${esc(p.value)}</span>${delta}</span></div>`;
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
        row.scrollTo({ left: getComputedStyle(row).direction === "rtl" ? -to : to, behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "instant" : "smooth" });
      });
    },
  });

  /* ---------- Media Tile ---------- */
  /** Above this text size a tile's words are shown in full. */
  const CUT_UP_TO = 1.3;
  define({
    id: "mediaTile",
    sample: { source: "sample:1", title: "Hill walks", caption: "Six easy routes" },
    settings: [{ key: "pictureRadius", values: ["none", "sm", "lg"] }, { key: "titleLines", props: { title: "Every walk that ends at a harbour" } }],
    compare: [{}, { shape: "circle", align: "center", source: "sample:4", title: "Robin", caption: "" }],
    extra: [
      { title: "words", items: [{ label: "title", props: { caption: "" } }, { label: "caption", props: { title: "", caption: "Quiet routes for a rainy week, chosen for you" } }, { label: "none", props: { title: "", caption: "", accessibilityLabel: "Hills under a low sun" } }] },
      { title: "long words", items: [{ label: "", props: { source: "sample:3", title: "Every walk that ends at a harbour with a late ferry home", caption: "From places you follow, plus a few picks for you and your friends" } }] },
      { title: "circle, center", items: [{ label: "", props: { shape: "circle", align: "center", source: "sample:4", title: "Robin", caption: "Guide" } }] },
      { title: "picture failed", items: [{ label: "", props: { source: "data:,", title: "Lost photo" } }] },
    ],
    render(p, ctx) {
      const s = ctx.settings("mediaTile"), name = p.accessibilityLabel ?? [p.title, p.caption].filter(Boolean).join(", ");
      const picture = `<span class="ds-mediaTile-picture" aria-hidden="true">${ctx.render("image", { source: p.source, ratio: p.shape === "wide" ? "wide" : "square", accessibilityLabel: "" })}</span>`;
      const line = (part, role, words) => (words ? `<span ${ctx.look({ class: `ds-mediaTile-${part}`, text: role })}>${esc(words)}</span>` : "");
      const words = line("title", s.titleText, p.title) + line("caption", s.captionText, p.caption);
      return `<button type="button" ${ctx.attrs("mediaTile", p, { press: true })}${s.pictureRadius === "full" ? " data-full" : ""} aria-label="${esc(name)}"${p.state === "disabled" ? " disabled" : ""}>${picture}${words ? `<span class="ds-mediaTile-words">${words}</span>` : ""}</button>`;
    },
    attach: (el) => el.toggleAttribute("data-whole", parseFloat(getComputedStyle(document.documentElement).fontSize) / 16 > CUT_UP_TO),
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
    extra: [{ title: "several lines", items: [{ label: "block", props: { kind: "block", code: "git switch -c new-idea\ngit commit --message \"Try a different order for the opening chapter\"\ngit push" } }] }],
    compare: [{ kind: "inline" }, { kind: "block", code: "npm install\nnpm run build" }],
    // Inline code copies when pressed; a block has a copy button. Both show the copied state for a moment.
    render(p, ctx) {
      const s = ctx.settings("codeSnippet"), look = { fill: s.fill, stroke: s.stroke, radius: s.radius };
      const status = `<span class="ds-codeSnippet-copied" data-ds-text="labelSmall">${ctx.icon("check", "small")}<span>Copied</span></span>`;
      if (p.kind === "inline") return `<button type="button" ${ctx.attrs("codeSnippet", p, { ...look, text: "code", press: true })} aria-label="Copy ${esc(p.code)}"><code dir="ltr">${esc(p.code)}</code><span class="ds-codeSnippet-copied">${ctx.icon("check", "small")}</span></button>`;
      return `<div ${ctx.attrs("codeSnippet", p, look)}><pre tabindex="0" dir="ltr" data-ds-text="code"><code>${esc(p.code)}</code></pre>`
        + `<button type="button" ${ctx.look({ class: "ds-codeSnippet-copy", press: true })} aria-label="${p.state === "copied" ? "Copied" : "Copy"}"><span class="ds-codeSnippet-idle">${ctx.icon("copy", "small")}</span>${status}</button></div>`;
    },
    attach(element) {
      const button = element.matches("button") ? element : element.querySelector("button"), label = button.getAttribute("aria-label");
      button.addEventListener("click", async () => {
        try { await navigator.clipboard.writeText(element.querySelector("code").textContent); } catch { return; } // Without clipboard access nothing was copied, so say nothing.
        element.dataset.state = "copied";
        button.setAttribute("aria-label", "Copied");
        const hold = parseFloat(getComputedStyle(element).getPropertyValue("--ds-motion-slow")) * 6;
        clearTimeout(element.copiedTimer);
        element.copiedTimer = setTimeout(() => { element.dataset.state = "enabled"; button.setAttribute("aria-label", label === "Copied" ? "Copy" : label); }, hold);
      });
    },
  });
})();
