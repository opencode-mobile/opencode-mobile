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
    render(p, ctx) {
      const s = ctx.settings("iconButton"), size = p.size === "compact" ? "small" : "medium";
      const fill = { primary: "solid", secondary: s.secondaryFill, tertiary: "ghost" }[p.emphasis];
      const look = { fill, stroke: s.stroke, radius: s.radius, elevation: p.emphasis === "tertiary" ? "none" : s.elevation, press: true };
      const inside = p.state === "loading" ? ctx.render("spinner", { size }) : ctx.icon(p.glyph, size);
      return `<button type="button" ${ctx.attrs("iconButton", p, look)} aria-label="${esc(p.accessibilityLabel)}"${off(p)}${busy(p)}>${inside}</button>`;
    },
  });
})();
