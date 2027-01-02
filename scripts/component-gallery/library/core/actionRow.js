// README, "Action Row". Widths in, widths out: samples/actionRow.json has the cases every platform is tested against.
(() => {
  /** Widths are compared in whole units, and a hundredth from measuring is none. */
  const up = (x) => Math.ceil(x - 0.05), down = (x) => Math.floor(x + 0.05), total = (list) => list.reduce((sum, x) => sum + x, 0);
  /**
   * How the actions of a row share `room`. Each is `{ word, extra, halfGap, menu }`: its label on one line, what else has a fixed
   * width, and of a Split Button the gap between its halves and its second half. Returns the lines, each a list of
   * `{ width, side, menu }`: how wide the action is, and the side room and the second half that go with that width.
   */
  function actionRow({ room, gap, padX, padStep = 12, padLeast = 10, menuLeast = 36, fit = "tighten", overflow = "share", actions }) {
    const all = actions.map((a) => ({ fixed: up(a.word) + up(a.extra ?? 0) + up(a.halfGap ?? 0), menu: a.menu ?? 0 })), wide = down(room);
    // A step that is not smaller than what the button has is none.
    const sides = [padX];
    if (fit === "tighten") for (const side of [padStep, padLeast]) if (side < sides.at(-1)) sides.push(side);
    const least = sides.at(-1), menuOf = (a) => (fit === "tighten" ? Math.min(a.menu, menuLeast) : a.menu);
    const steps = sides.map((side) => (a) => a.fixed + 2 * side + a.menu);
    if (all.some((a) => menuOf(a) < a.menu)) steps.push((a) => a.fixed + 2 * least + menuOf(a));
    /** The side room gives way first, then the second half: one width means one look. */
    const look = (a, width) => {
      const menu = Math.max(menuOf(a), Math.min(a.menu, width - a.fixed - 2 * least));
      return { width, side: Math.max(least, (width - a.fixed - menu) / 2), menu };
    };
    const fitting = (list) => { for (const step of steps) { const needs = list.map(step); if (total(needs) + gap * (list.length - 1) <= wide) return needs; } };
    const one = fitting(all);
    if (one) return [all.map((a, i) => look(a, one[i]))];
    const before = all.slice(0, -1), needs = overflow === "share" && before.length > 1 ? fitting(before) : undefined;
    if (!needs) return all.map((a) => [look(a, wide)]);
    // Equal parts. One that is too long for its part takes what it needs, and the others divide the rest.
    const widths = [...needs];
    let open = needs.map((_, i) => i), rest = wide - gap * (before.length - 1);
    for (;;) {
      const part = rest / open.length, over = open.filter((i) => needs[i] > part + 1e-6);
      if (!over.length) { for (const i of open) widths[i] = part; break; }
      rest -= total(over.map((i) => needs[i]));
      open = open.filter((i) => !over.includes(i));
    }
    return [before.map((a, i) => look(a, widths[i])), [look(all.at(-1), wide)]];
  }
  Object.assign(window.DSLibrary, { actionRow });
})();
