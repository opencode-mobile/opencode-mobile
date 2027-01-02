// README, "Menu, Context Menu": how tall a menu gets and on which side it opens. samples/menu.json has the cases every platform is tested against.
(() => {
  /**
   * `window` is the whole height, with what the system covers at its top and its bottom. `top` and `bottom` are the edges of what the menu belongs to,
   * `want` the height of the whole menu, its line with it, and `least` that of one item. `gap` is the room towards what it belongs to, `end` that at the
   * edge it grows towards. Returns the side, where the menu starts, and its height: what is longer scrolls.
   */
  function menuPlace({ window, safeTop = 0, safeBottom = 0, top, bottom, want, gap, end, least, edge = "below", tallest = "share", share, stays = false }) {
    const other = edge === "above" ? "below" : "above", most = tallest === "room" ? Infinity : window * (share ?? 0.6), height = Math.min(want, most);
    const room = { above: top - safeTop - gap - end, below: window - safeBottom - bottom - gap - end };
    const side = stays || height <= room[edge] ? edge : height <= room[other] ? other : room[edge] >= room[other] ? edge : other;
    const tall = Math.max(Math.min(height, Math.max(0, room[side])), Math.min(want, least));
    return { side, y: side === "below" ? bottom + gap : top - gap - tall, height: tall };
  }
  Object.assign(window.DSLibrary, { menuPlace });
})();
