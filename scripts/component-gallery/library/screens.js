// Sample screens composed from components. render(ctx) returns the HTML of one phone screen.
(() => {
  const { defineScreen } = window.DSLibrary;

  defineScreen({
    id: "sample",
    title: "Sample",
    summary: "Placeholder that shows how a screen is composed. Replace it with real sample screens.",
    render(ctx) {
      const { render, stack } = ctx;
      const text = (role, value, tone = "default") => render("text", { role, tone, text: value });
      return `<div class="screen">${stack([
        text("overline", "Sample screen", "muted"),
        text("display", "Trip to the coast"),
        text("body", "Three days, two trains and one very small tent.", "muted"),
        render("surface", { level: "raised", content: stack([
          text("heading", "Next train"),
          text("body", "Platform 4 at 9:40. Seats 21 and 22."),
          render("divider"),
          stack([render("spinner", { size: "small" }), text("caption", "Checking for delays", "muted")], { axis: "row", gap: "sm" }),
        ]) }),
        render("button", { label: "Open tickets", width: "fill" }),
        render("button", { label: "Change plans", emphasis: "secondary", width: "fill" }),
      ], { gap: "lg" })}</div>`;
    },
  });
})();
