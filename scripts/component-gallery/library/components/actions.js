// Actions. Recipe: ../README.md
(() => {
  const { define, esc } = window.DSLibrary;

  const busy = (p) => (p.state === "loading" ? ' aria-busy="true"' : "");
  const off = (p) => (p.state === "disabled" || p.state === "loading" ? " disabled" : "");

  define({
    id: "button",
    sample: { label: "Continue" },
    wide: (p) => p.width === "fill",
    extra: [{ title: "icons", items: [{ label: "leadingIcon", props: { leadingIcon: "plus" } }, { label: "trailingIcon", props: { trailingIcon: "arrowRight", emphasis: "secondary" } }] }],
    compare: [{ emphasis: "primary" }, { emphasis: "secondary" }, { emphasis: "tertiary" }, { emphasis: "danger", label: "Delete" }, { state: "disabled" }, { state: "loading" }],
    render(p, ctx) {
      const s = ctx.settings("button"), size = p.size === "compact" ? "small" : "medium";
      const [fill, tone] = {
        primary: [s.primaryFill, s.primaryColor], secondary: [s.secondaryFill, "neutral"],
        tertiary: [s.tertiaryFill, "neutral"], danger: [s.dangerFill, "danger"],
      }[p.emphasis];
      const look = { fill, tone, stroke: s.stroke, radius: s.radius, elevation: p.emphasis === "tertiary" ? "none" : s.elevation, text: s.text, press: true };
      const glyph = (id) => (id ? ctx.icon(id, size) : "");
      const spinner = p.state === "loading" ? ctx.render("spinner", { size }) : "";
      return `<button type="button" ${ctx.attrs("button", p, look)}${off(p)}${busy(p)}><span class="ds-button-content">${glyph(p.leadingIcon)}<span>${esc(p.label)}</span>${glyph(p.trailingIcon)}</span>${spinner}</button>`;
    },
  });

  define({
    id: "iconButton",
    sample: { glyph: "plus", accessibilityLabel: "Add" },
    compare: [{ emphasis: "primary" }, { emphasis: "secondary" }, { emphasis: "tertiary" }, { state: "loading" }],
    settings: [{ key: "labelTone", props: { label: "below", emphasis: "secondary" } }],
    extra: [{ title: "label: below", items: ["primary", "secondary", "tertiary", "danger"].map((emphasis) => ({ label: emphasis, props: { label: "below", emphasis } })).concat({ label: "compact", props: { label: "below", size: "compact", emphasis: "secondary" } }, { label: "pressed", props: { label: "below", emphasis: "secondary", state: "pressed" } }, { label: "loading", props: { label: "below", state: "loading" } }, { label: "focused", props: { label: "below", emphasis: "secondary", state: "focused" } }) }, { title: "label: below, in a Grid", items: [{ label: "", props: { grid: ["Scan", "Send to a friend", "Notifications"] } }] }, { title: "glyphFill: solid", items: ["play", "bookmark"].map((glyph, i) => ({ label: glyph, props: { glyph, glyphFill: "solid", emphasis: i ? "tertiary" : "primary", accessibilityLabel: glyph } })) }],
    wide: (p) => Boolean(p.grid),
    // With `label: "below"` the accessibility label is drawn under the shape, and the button holds both. `grid` draws three of them in a Grid, for specimens.
    render(p, ctx) {
      if (p.grid) return ctx.render("grid", { columns: "three", items: p.grid.map((accessibilityLabel, i) => ctx.render("iconButton", { label: "below", emphasis: "secondary", glyph: ["camera", "send", "bell"][i], accessibilityLabel })) });
      const s = ctx.settings("iconButton"), size = p.size === "compact" ? "small" : "medium";
      const fill = { primary: "solid", secondary: s.secondaryFill, tertiary: "ghost", danger: "ghost" }[p.emphasis];
      const tone = p.emphasis === "primary" ? s.primaryColor : "neutral";
      const look = { fill, tone, stroke: s.stroke, radius: s.radius, elevation: fill === "ghost" ? "none" : s.elevation, press: true };
      const inside = p.state === "loading" ? ctx.render("spinner", { size }) : ctx.icon(p.glyph, size, p.glyphFill);
      const button = (attributes, html) => `<button type="button" ${attributes} aria-label="${esc(p.accessibilityLabel)}"${off(p)}${busy(p)}>${html}</button>`;
      if (p.label !== "below") return button(ctx.attrs("iconButton", p, look), inside);
      return button(ctx.attrs("iconButton", p, { press: true, elevation: look.elevation }), `<span ${ctx.look({ ...look, press: false, class: "ds-iconButton-shape" })}>${inside}</span><span ${ctx.look({ class: "ds-iconButton-label", text: s.labelText })}>${esc(p.accessibilityLabel)}</span>`);
    },
  });

  define({
    id: "buttonGroup",
    // `buttons` is a list of Button props.
    sample: { buttons: [{ label: "Save" }, { label: "Discard", emphasis: "secondary" }], accessibilityLabel: "Sample actions" },
    wide: (p) => p.distribution === "fill" || p.layout === "scroll",
    compare: [{}, { axis: "stack", distribution: "fill" }],
    extra: [
      { title: "scroll, more than fit", items: [{ label: "", props: { layout: "scroll", buttons: [{ label: "Send" }, ...["Add money", "Request", "Schedule"].map((label) => ({ label, emphasis: "secondary" })), { label: "Upload", emphasis: "secondary", leadingIcon: "focus" }] } }] },
      { title: "three buttons", items: [{ label: "", props: { buttons: ["Day", "Week", "Month"].map((label) => ({ label, emphasis: "secondary", size: "compact" })) } }] },
      { title: "stack, fill", items: [{ label: "", props: { axis: "stack", distribution: "fill" } }] },
    ],
    render(p, ctx) {
      const scrolls = p.layout === "scroll" && p.axis === "row"; // It has no width to share, and one size for all.
      const same = scrolls ? { size: "compact" } : p.distribution === "fill" ? { width: "fill" } : {};
      return `<div ${ctx.attrs("buttonGroup", p)} role="group" aria-label="${esc(p.accessibilityLabel)}">${p.buttons.map((b) => ctx.render("button", { ...b, ...same })).join("")}</div>`;
    },
    // A Button at the edge that gets keyboard focus comes all the way in. A browser leaves one that shows in part where it is.
    attach: (el) => { if (el.dataset.layout === "scroll") el.addEventListener("focusin", ({ target }) => { if (target.matches(":focus-visible")) target.scrollIntoView({ block: "nearest", inline: "nearest" }); }); },
  });

  define({
    id: "splitButton",
    sample: { label: "Merge", menuGlyph: "chevronDown", menuLabel: "More ways to merge" },
    compare: [{ emphasis: "primary" }, { emphasis: "secondary" }],
    // One shape that holds two buttons. It reads Button's settings, so the two match side by side.
    render(p, ctx) {
      const s = ctx.settings("button");
      const [fill, tone] = p.emphasis === "primary" ? [s.primaryFill, s.primaryColor] : [s.secondaryFill, "neutral"];
      const look = { fill, tone, stroke: s.stroke, radius: s.radius, elevation: s.elevation, text: s.text, press: true, class: fill === "solid" && ctx.style.state.solidBorder === "fill" ? "ds-splitButton-plain" : "" };
      return `<div ${ctx.attrs("splitButton", p, look)} role="group" aria-label="${esc(p.label)}"><button type="button" class="ds-splitButton-main"${off(p)}>${esc(p.label)}</button><button type="button" class="ds-splitButton-menu" aria-label="${esc(p.menuLabel)}" aria-haspopup="menu" aria-expanded="false"${off(p)}>${ctx.icon(p.menuGlyph)}</button></div>`;
    },
    // The menu itself belongs to the caller. This keeps the open state, which turns the glyph.
    attach(el) {
      const menu = el.querySelector(".ds-splitButton-menu");
      const open = (on) => menu.setAttribute("aria-expanded", String(on));
      menu.addEventListener("click", () => open(menu.getAttribute("aria-expanded") !== "true"));
      menu.addEventListener("keydown", (e) => { if (e.key === "Escape") open(false); });
      menu.addEventListener("blur", () => open(false));
    },
  });

  define({
    id: "fab",
    sample: { glyph: "plus", labelContent: "New note" },
    wide: (p) => p.width === "fill",
    compare: [{ label: "icon" }, { size: "small" }, { label: "extended" }],
    settings: [{ key: "color", props: { label: "extended" } }, { key: "color", note: "pressed", values: ["surface"], props: { state: "pressed" } }],
    extra: [{ title: "small, extended", items: [{ label: "", props: { size: "small", label: "extended" } }, { label: "no glyph", props: { size: "small", label: "extended", glyph: "" } }] }, { title: "extended, fill", items: ["regular", "small"].map((size) => ({ label: size, props: { size, label: "extended", width: "fill" } })) }],
    // An extended button may leave out its glyph. `label` is the variant, so the text is `labelContent`. It is the accessible name when only the icon shows.
    render(p, ctx) {
      const s = ctx.settings("fab"), extended = p.label === "extended";
      const fill = s.color === "surface" ? { fill: "raised", stroke: "hairline" } : { fill: "solid", tone: s.color, stroke: s.stroke };
      const look = { ...fill, radius: s.radius, elevation: s.elevation, text: "label", press: true };
      return `<button type="button" ${ctx.attrs("fab", p, look)}${extended ? "" : ` aria-label="${esc(p.labelContent)}"`}${off(p)}>${p.glyph || !extended ? ctx.icon(p.glyph, p.size === "small" || p.width === "fill" ? "medium" : "large") : ""}${extended ? `<span>${esc(p.labelContent)}</span>` : ""}</button>`;
    },
  });

  define({
    id: "link",
    sample: { label: "Read the guide" },
    compare: [{ placement: "standalone" }, { placement: "standalone", trailingIcon: "arrowRight" }, { before: "Packing light? ", label: "Read the guide", after: " before you leave." }],
    extra: [
      { title: "in a sentence", items: [{ label: "", props: { before: "Trains fill up early in summer. ", label: "Check the timetable", after: " a day ahead and keep a seat by the window." } }] },
      { title: "trailingIcon", items: [{ label: "", props: { placement: "standalone", trailingIcon: "externalLink" } }] },
      { title: "quiet, standalone", items: [{ label: "", props: { emphasis: "quiet", placement: "standalone", label: "Details", trailingIcon: "chevronRight" } }] },
    ],
    // Inline keeps the size of the sentence and takes only the weight of its text role. `before` and `after` are that sentence, for specimens.
    render(p, ctx) {
      const s = ctx.settings("link"), inline = p.placement === "inline", disabled = p.state === "disabled", quiet = p.emphasis === "quiet";
      const look = { text: inline ? undefined : quiet ? "caption" : s.text, press: true };
      const weight = inline && !quiet ? ` style="--ds-link-weight:${ctx.style.typography[s.text].weight}"` : "";
      const link = `<a ${ctx.attrs("link", p, look)}${weight}${disabled ? ' role="link"' : ` href="${esc(p.href ?? "#")}"`}><span>${esc(p.label)}</span>${p.trailingIcon ? ctx.icon(p.trailingIcon, "small") : ""}</a>`;
      return p.before || p.after ? `<span class="ds-link-sentence">${esc(p.before)}${link}${esc(p.after)}</span>` : link;
    },
    // A link without an address goes nowhere. "#" would reset the page.
    attach: (el) => el.addEventListener("click", (e) => { if (el.getAttribute("href") === "#") e.preventDefault(); }),
  });

  define({
    id: "actionTile",
    sample: { glyph: "camera", label: "Scan a page", caption: "Uses the camera" },
    compare: [{}, { state: "selected", glyph: "bookmark", label: "Saved", caption: "12 places" }, { layout: "inline", glyph: "folder", label: "Open folder", caption: "Recent files" }],
    extra: [
      { title: "source, inline", items: [{ label: "", props: { layout: "inline", source: "sample:1", label: "Morning walk", caption: "" } }, { label: "a long label", props: { layout: "inline", source: "sample:6", label: "Every ferry timetable for the islands this summer", caption: "" } }] },
      { title: "glyphFill: solid", items: [{ label: "", props: { layout: "inline", glyph: "heart", glyphFill: "solid", label: "Favourites", caption: "" } }] },
    ],
    // `source` is a picture that takes the glyph's place in the inline layout.
    render(p, ctx) {
      const picture = p.source && p.layout === "inline" ? `<img class="ds-actionTile-picture" src="${esc(window.DSLibrary.pictureUrl(p.source))}" alt="" draggable="false">` : "";
      const s = ctx.settings("actionTile"), selected = p.state === "selected";
      const look = { fill: selected ? "tonal" : s.fill, tone: selected ? "accent" : "neutral", stroke: s.stroke, radius: s.radius, elevation: s.elevation, press: true };
      const words = `<span class="ds-actionTile-words"><span ${ctx.look({ class: "ds-actionTile-label", text: "label" })}>${esc(p.label)}</span>${p.caption ? `<span ${ctx.look({ class: "ds-actionTile-caption", text: "caption" })}>${esc(p.caption)}</span>` : ""}</span>`;
      return `<button type="button" ${ctx.attrs("actionTile", p, look)}${selected ? ' aria-pressed="true"' : ""}${picture ? " data-picture" : ""}${off(p)}>${picture || ctx.icon(p.glyph, "large", p.glyphFill)}${words}${selected ? `<span class="ds-actionTile-check">${ctx.icon("check", "small")}</span>` : ""}</button>`;
    },
  });
})();
