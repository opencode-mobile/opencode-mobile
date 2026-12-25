// Layout. Recipe: ../README.md
(() => {
  const { define, esc } = window.DSLibrary;

  // Stand-ins for the specimens. A real screen passes its own components.
  const text = (ctx, role, value, tone = "default") => ctx.render("text", { role, tone, text: value });
  const cell = (ctx, value) => ctx.render("surface", { content: text(ctx, "label", value) });
  const NOTES = ["Pack the small tent", "Book the early train", "Charge the camera", "Fill two bottles", "Check the tide table", "Bring a paper map", "Call the campsite", "Leave the key next door"];
  const notes = (ctx) => ctx.stack(NOTES.map((n) => cell(ctx, n)), { gap: "sm" });

  define({
    id: "screenScaffold",
    wide: true,
    // Slots are HTML. The top and bottom bars run edge to edge and bring their own padding; content gets padX.
    // With no `content` it draws a sample screen. The specimen's phone shape comes from layout.css, not from the component.
    render(p, ctx) {
      const slots = p.content !== undefined ? p : {
        topBar: `<div class="ds-screenScaffold-sampleBar">${text(ctx, "title", "Packing list")}${ctx.render("iconButton", { glyph: "search", accessibilityLabel: "Search", emphasis: "tertiary" })}</div>`,
        content: notes(ctx),
        bottomBar: `<div class="ds-screenScaffold-sampleBar">${ctx.render("button", { label: "Share list", width: "fill" })}</div>`,
        floating: ctx.render("fab", { labelContent: "Add item" }),
        ...Object.fromEntries(Object.entries(p).filter(([, v]) => v !== undefined)),
      };
      const slot = (name) => (slots[name] ? `<div class="ds-screenScaffold-${name}">${slots[name]}</div>` : "");
      return `<div ${ctx.attrs("screenScaffold", p)}>${slot("topBar")}<div class="ds-screenScaffold-middle"><div class="ds-screenScaffold-content" tabindex="0" role="region" aria-label="${esc(p.accessibilityLabel ?? "Content")}">${slots.content}</div>${slot("floating")}</div>${slot("bottomBar")}</div>`;
    },
  });

  define({
    id: "readableColumn",
    wide: true,
    stateAxis: null,
    compare: [{ width: "narrow" }],
    render: (p, ctx) => `<div ${ctx.attrs("readableColumn", p)}>${p.content ?? text(ctx, "body", "The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay opens up. Stop there. The light is best just before six, and the last bus waits at the bottom of the hill until half past seven.")}</div>`,
  });

  define({
    id: "flowLayout",
    wide: true,
    compare: [{}],
    // `items` is a list of HTML strings.
    render(p, ctx) {
      const items = p.items ?? ["Beach", "Mountains", "Quiet", "Near a station", "Dogs welcome", "Open all year", "Showers"].map((label) => ctx.render("button", { label, emphasis: "secondary", size: "compact" }));
      return `<div ${ctx.attrs("flowLayout", p)}>${items.join("")}</div>`;
    },
  });

  define({
    id: "grid",
    wide: true,
    stateAxis: null,
    compare: [{ columns: "two" }, { columns: "three" }],
    // `items` is a list of HTML strings.
    render: (p, ctx) => `<div ${ctx.attrs("grid", p)}>${(p.items ?? ["1", "2", "3", "4", "5", "6"].map((n) => cell(ctx, n))).join("")}</div>`,
  });

  define({
    id: "bottomFade",
    wide: true,
    compare: [{ over: true }],
    extra: [{ title: "over scrolling content", items: [{ label: "", props: { over: true } }] }],
    // Lies on the bottom edge of its nearest positioned parent. `over` puts it on a sample list, for specimens.
    render(p, ctx) {
      const fade = `<div ${ctx.attrs("bottomFade", p)} aria-hidden="true"></div>`;
      return p.over ? `<div class="ds-bottomFade-sample"><div tabindex="0" role="region" aria-label="Sample list">${notes(ctx)}</div>${fade}</div>` : fade;
    },
  });
})();
