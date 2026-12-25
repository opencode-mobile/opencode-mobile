// Primitives. Recipe: ../README.md
(() => {
  const { define, esc } = window.DSLibrary;

  define({
    id: "text",
    sample: { text: "The quick brown fox" },
    stateAxis: null,
    compare: [{ role: "display", text: "Display" }, { role: "title", text: "Title" }, { role: "body", text: "Body text" }, { role: "caption", text: "Caption", tone: "muted" }, { role: "overline", text: "Overline" }],
    render: (p, ctx) => `<span ${ctx.attrs("text", p, { text: p.role })}>${esc(p.text)}</span>`,
  });

  define({
    id: "icon",
    sample: { glyph: "check" },
    stateAxis: "tone",
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", tone: "muted" }],
    render: (p, ctx) => `<span ${ctx.attrs("icon", p)}>${ctx.icon(p.glyph, p.size)}</span>`,
  });

  define({
    id: "surface",
    sample: { content: "Content" },
    compare: [{ level: "base" }, { level: "raised" }, { level: "sunken" }, { level: "inverse" }],
    // `content` is HTML. `pressable` makes the whole surface a button.
    render(p, ctx) {
      const s = ctx.settings("surface"), press = p.pressable || p.state === "pressed";
      const fill = { base: "surface", raised: "raised", sunken: "sunken", inverse: "inverse" }[p.level];
      const look = { fill, stroke: s.stroke, radius: s.radius, elevation: p.level === "raised" ? s.elevation : "none", press };
      return `<div ${ctx.attrs("surface", p, look)}${press ? ' role="button" tabindex="0"' : ""}>${p.content}</div>`;
    },
  });

  define({
    id: "divider",
    wide: (p) => p.axis !== "vertical",
    compare: [{}],
    render: (p, ctx) => `<div ${ctx.attrs("divider", p)} role="separator" aria-orientation="${p.axis}"></div>`,
  });
})();
