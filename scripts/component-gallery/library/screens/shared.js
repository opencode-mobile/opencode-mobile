// What the sample screens share. One pair of files here per group of shared/design-system/screens.json: a screen of the group "linear"
// goes at the end of linear.js, and the little CSS it needs in linear.css. Screens show in the order of screens.json.
// - Names: every file is a function of its own, so a name in one cannot reach or replace a name in another. A group file takes what it
//   needs from `screenParts`, listed at the end of this file; add a name to that line of the group file when a screen needs one more.
// - A helper that only one group uses stays in that group's file. Move it here, and into `screenParts`, once a second group needs it.
// - CSS has one scope for the page. Name a new class `screen-<group>-<part>`. gallery:check fails when two files style the same class,
//   on an id used twice and on a screen in another group's file. Use the variables of the style, no raw sizes or colours.
// - A new group: add its two files to library/index.html, the only list of files.
// - Must pass: tool.mjs sync and check (scripts/design-system), npm run gallery:check, gallery:test and gallery:build.
//
// The ref screens each follow the layout of a real app's screen, to test how close a style gets. Their text is ours.
//
// The sample screens of shared/design-system/screens.md, composed only from components.
// render(ctx, view, state) returns one screen that fills its positioned, sized parent. `views` are the overlays a screen can show.
// `on` maps the name of something tappable to what it does in the live gallery, in place of the tap notice: (screen, target) => void, with
// the `screen` helpers of live.js. `on.row` is for rows that hold a button of their own. A tap that changes the screen writes it to
// `screen.state` as well, which render() draws from, so another style shows the same. `overlays` are the ones a tap can open, `held` names
// the rows where a long press opens one. `sizes` are the forms it has, "phone" and "wide", the one it opens in first; without it, a phone.
(() => {
  /* ---------- Composition ---------- */
  const screen = (ctx, slots, over = "") => `<div class="screen">${ctx.render("screenScaffold", slots)}${over}</div>`;
  const column = (ctx, items) => ctx.stack(items, { gap: "lg" });
  const group = (ctx, items, gap = "sm") => ctx.stack(items, { gap });
  const row = (ctx, items, gap = "sm") => ctx.stack(items, { axis: "row", gap });
  const text = (ctx, role, value, tone = "default") => ctx.render("text", { role, tone, text: value });
  /** A section header with what belongs to it close below. */
  const section = (ctx, title, items, action) => group(ctx, [ctx.render("sectionHeader", { title, ...(action ? { action: "link", actionContent: action } : {}) }), ...items]);
  /** A part that runs to both edges of the screen. A row that scrolls keeps its first item on the text edge. */
  const wide = (ctx, content, look = {}) => ctx.render("edgeToEdge", { ...look, content }), scrolling = (ctx, id, props) => wide(ctx, ctx.render(id, props), { kind: "scroll" });
  const split = (ctx, start, end, look = {}) => ctx.render("splitRow", { ...look, start, end });
  const rows = (ctx, items) => ctx.render("listGroup", { header: "", footer: "", rows: items });
  const shutOnly = (screen) => screen.close();
  const periodControl = (ctx, state, periods) => ctx.render("segmentedControl", { width: "fill", selected: Math.max(0, periods.indexOf(state.period)), segments: periods.map((label) => ({ label })), accessibilityLabel: "Period" });
  /** Remember the period a tap on the Segmented Control chose, then draw what follows it. */
  const followPeriod = (periods, draw) => (screen) => screen.el.addEventListener("change", (e) => {
    if (!e.target.closest(".ds-segmentedControl")) return;
    screen.state.period = periods[[...screen.el.querySelectorAll(".ds-segmentedControl input")].indexOf(e.target)];
    draw(screen);
  });
  const inset = (part, html) => `<div class="screen-inset" style="--part:${part}">${html}</div>`;
  const tile = (ctx, props) => ctx.render("mediaTile", { title: "", caption: "", ...props });
  const carousel = (ctx, itemWidth, accessibilityLabel, pages) => scrolling(ctx, "carousel", { kind: "peek", itemWidth, accessibilityLabel, pages });

  /* ---------- Reddit ---------- */
  // Three screens of a discussion app: a feed of mixed posts, a post with nested replies, and search results.
  const quick = (ctx, glyph, accessibilityLabel, emphasis = "tertiary") => ctx.render("iconButton", { size: "compact", emphasis, glyph, accessibilityLabel });

  /* ---------- Bolt ---------- */
  const drawing = (w, h, body) => `data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}">${body}</svg>`)}`;

  /* ---------- Zalando, Wise ---------- */
  /** Words and buttons over a picture take the dark colours, whatever the mode. */
  const onPicture = (ctx, draw) => { const night = ctx.inMode("dark"); return night.scope(draw(night)); };

  window.DSLibrary.screenParts = Object.freeze({ screen, column, group, row, text, section, wide, scrolling, split, rows, shutOnly, periodControl, followPeriod, inset, tile, carousel, quick, drawing, onPicture });
})();
