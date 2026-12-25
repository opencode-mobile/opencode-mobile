// Feedback and status. Recipe: ../README.md
(() => {
  const { define, defineRenderer, esc } = window.DSLibrary;

  define({
    id: "spinner",
    sample: { accessibilityLabel: "Loading" },
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", tone: "accent" }],
    render(p, ctx) {
      const parts = { ring: 1, dots: 3, bars: 3 }[ctx.settings("spinner").kind];
      return `<span ${ctx.attrs("spinner", p)} role="progressbar" aria-label="${esc(p.accessibilityLabel)}">${ctx.draw("spinner", p, () => `<span class="ds-spinner-default">${"<i></i>".repeat(parts)}</span>`)}</span>`;
    },
  });

  // Four square blocks on a 2x2 grid, lit one after another.
  defineRenderer("slab.spinner", () => `<span class="ds-spinner-slab">${"<i></i>".repeat(4)}</span>`);
})();
