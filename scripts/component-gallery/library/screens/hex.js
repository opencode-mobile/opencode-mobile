(() => {
  const { defineScreen, screenParts } = window.DSLibrary;
  const { screen, column, group, text, split, shutOnly } = screenParts;

  const permissionSheet = (ctx) => ctx.render("bottomSheet", { state: "open", framed: false, title: "Permission requested", leadingAction: { label: "Deny", emphasis: "danger" }, actions: [{ label: "Always", emphasis: "secondary" }, { label: "Allow once" }], content: group(ctx, [
    text(ctx, "body", "Run a command", "muted"),
    ctx.render("codeSnippet", { kind: "block", code: "bun run db:reset\nbun test auth" }),
    text(ctx, "caption", "Always allows bun * in this project, from now on.", "muted"),
    ctx.render("actionTile", { layout: "inline", glyph: "mic", label: "Say what to do instead", caption: "" }),
  ]) });
  defineScreen({
    id: "refHex",
    on: { Review: (screen) => screen.open("permission") },
    overlays: { permission: { draw: permissionSheet, light: true, on: { Deny: shutOnly, Always: shutOnly, "Allow once": shutOnly } } },
    title: "Talk",
    summary: "Made for Hex, light. One large sentence between two quiet bars.",
    render(ctx) {
      const button = (glyph, accessibilityLabel, emphasis, glyphFill) => ctx.render("iconButton", { glyph, accessibilityLabel, emphasis, glyphFill });
      return screen(ctx, {
        topBar: ctx.render("topBar", { title: "Needs input", status: "warning", actions: [{ glyph: "target", label: "Goal" }, { glyph: "settings", label: "Settings" }] }),
        bottomBar: ctx.render("toolbar", { accessibilityLabel: "Talk", content: button("paperclip", "Attach", "tertiary") + ctx.render("fab", { label: "extended", width: "fill", glyph: "mic", labelContent: "Hold to talk" }) + button("stop", "Stop", "danger", "solid") }),
        placement: "center",
        content: ctx.stack([
          column(ctx, [text(ctx, "caption", "Waiting for you · Login screen rewrite", "muted"), text(ctx, "display", "The auth tests need a clean database. Waiting for your approval."), text(ctx, "body", "Next: Then run the auth tests.", "muted")]),
          ctx.render("meter", { kind: "segments", segments: 4, label: "4 of 4 · Auth tests", value: 0.75, valueText: "" }),
          split(ctx, [ctx.render("statusLabel", { tone: "success", label: "1 running" }), ctx.render("link", { placement: "standalone", emphasis: "quiet", label: "Details", trailingIcon: "chevronRight" })], [ctx.render("icon", { glyph: "refresh", size: "small", tone: "muted" }), text(ctx, "code", "now", "muted")], { endGap: "tight" }),
          ctx.render("inlineNotice", { tone: "warning", title: "Approval needed", body: "bun run db:reset, bun test auth", action: "link", actionLabel: "Review" }),
        ], { gap: "xl" }),
      });
    },
  });
})();
