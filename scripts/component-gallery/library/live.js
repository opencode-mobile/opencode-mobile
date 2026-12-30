// Makes the sample screens react, as the "Interaction" part of shared/design-system/screens.md says. Gallery code: a real app has its own.
// Controls keep their own state in the library. Here is what every other tap does: the tap notice, or what the screen's `on` names.
// What a tap changes beyond a control goes into the screen's `memory`, so the screen can be drawn again in another style as it was left.
(() => {
  /** Components whose taps change only themselves. */
  const OWN_STATE = ["switch", "checkbox", "radioGroup", "segmentedControl", "slider", "stepper", "select", "accordion", "textInput", "textArea", "searchField", "codeSnippet", "inputChips", "picker"].map((id) => `[data-ds="${id}"]`).join() + ', [data-ds="chips"]:not([data-selection="none"]), .ds-statusStack-more, .ds-statusStack .ds-dismiss, .ds-rail-toggle, .ds-tree-row[aria-expanded], .ds-reorder-handle, .ds-table-sort, [data-ds="dateTimePicker"], [data-own]';
  const NOTICE_TIME = 2500, ACTION_TIME = 5000;

  const { trap, hold, barUnder, firstPastHead } = window.DSLibrary.parts, { reveal: showFocus } = window.DSLibrary.focus;

  /** Open overlays of every live screen, the last one on top. A page drawn again leaves its old ones behind, which are no longer connected. */
  let opened = [];
  const within = (o) => o.host.contains(document.activeElement) || !!o.bar?.contains(document.activeElement);
  const top = () => (opened = opened.filter((o) => o.host.isConnected)).findLast((o) => !(o.passive || o.host.closest("[data-echo]")) || within(o));
  // Escape closes from wherever focus is, and Tab stays inside once focus is there. A passive overlay is only on show, as one of several
  // screens on a page: Escape closes it from inside, and Tab passes through.
  document.addEventListener("keydown", (e) => {
    const over = top();
    if (!over || e.defaultPrevented || document.querySelector("dialog[open], :popover-open")) return;
    if (e.key === "Escape") { e.preventDefault(); over.close(); return; }
    const inside = opened.find(within);
    if (inside && !inside.passive) trap(inside.host, e, inside.bar);
  });

  /** The words on something, or its accessibility label when it shows none. */
  const nameOf = (el) => (el.querySelector(".ds-listItem-title, .ds-tabBar-label, .ds-rail-label, .ds-mediaTile-title, .ds-tree-title") ?? el).textContent.trim() || el.getAttribute("aria-label");

  /**
   * `el` is one drawn screen, `on` maps the name of something tappable to what tapping it does, `attach` runs the components'
   * own behaviour on new HTML and `leave` goes back. `memory` is `{ state, overlay }`: what the screen's render() draws from and the
   * name of the open one of `overlays`. `told(said)` hears of a Snackbar that comes, as what `say` takes, or goes. It gives `{ say, hush }` for the other side of a comparison. `held` maps the name of a row to the overlay that a long press on it opens. Every frame has its own, so several can be live side by side; `alone` says this is the only one.
   */
  function live(el, { ctx, on = {}, overlays = {}, held = {}, resume, memory, attach, leave, told = () => {}, alone = true }) {
    const scaffold = el.querySelector(":scope > .ds-screenScaffold"), under = [scaffold, ...el.querySelectorAll(":scope > .lib-status")];
    const step = (name) => parseFloat(getComputedStyle(el).getPropertyValue(name)) || 0;
    /** Whether this is the side of a comparison that follows the other one. */
    const echo = () => !!el.closest("[data-echo]");
    const still = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
    let dock, timer, overlay, before;

    const html = (markup) => { const t = document.createElement("template"); t.innerHTML = markup; return t.content.firstElementChild; };
    /** Draws `part` again in place, and keeps focus on it. */
    const swap = (part, markup) => {
      const next = html(markup), focused = part === document.activeElement;
      part.replaceWith(next);
      attach(next);
      if (focused) next.focus({ preventScroll: true });
      const press = part.dataset.touched;
      if (press) { // The press goes on showing on the new part until it ends on the old one.
        next.dataset.touched = press;
        const watch = new MutationObserver(() => { watch.disconnect(); if (next.dataset.touched === press) next.removeAttribute("data-touched"); });
        watch.observe(part, { attributeFilter: ["data-touched"] });
      }
      return next;
    };

    /* ---------- Snackbar ---------- */
    /** This frame may be drawn smaller than it is, and a rectangle is in the window's units. */
    const scale = () => el.getBoundingClientRect().height / el.offsetHeight || 1;
    const hush = (quiet) => {
      clearTimeout(timer);
      if (dock && !quiet) told();
      const had = dock?.contains(document.activeElement);
      dock?.remove();
      dock = undefined;
      el.classList.remove("live-saying");
      if (had) refocus(before?.isConnected && before.checkVisibility() && !before.closest("[inert]") ? before : undefined); // Its action was used, so focus goes back to where it was.
    };
    /** The tap notice: the gallery speaking, not the app. */
    const demo = (name) => say(`${name} · demo`);
    /** One Snackbar at a time, above whatever is at the bottom of the screen. */
    const say = (message, { tone = "neutral", action } = {}, quiet = false) => {
      hush(true);
      if (!quiet) told([message, { tone, action }]);
      const inWay = [...el.querySelectorAll(".ds-screenScaffold-bottomBar, .ds-screenScaffold-floating > :is(.ds-fab, .ds-miniPlayer), .ds-screenScaffold-floats > * > *, .ds-bottomSheet-panel")].filter((x) => !x.closest("[inert]")).filter((x) => x.offsetParent !== null).map((x) => x.getBoundingClientRect().top); // An overlay on its way out is inert, and a wide window has no bar.
      const bottom = el.getBoundingClientRect().bottom, gap = inWay.length ? (bottom - Math.min(...inWay)) / scale() : step("--ds-safe-bottom");
      const below = (bottom - innerHeight) / scale(); // A phone taller than the window ends out of sight.
      dock = html(`<div class="live-dock" style="--above:${Math.round(Math.max(gap, below))}px">${ctx.render("snackbar", { tone, message, ...(action ? { action: "button", actionLabel: action } : {}) })}</div>`);
      const bar = dock.firstElementChild, wait = () => { clearTimeout(timer); timer = setTimeout(function end() { if (echo()) timer = setTimeout(end, 250); else hush(); }, action ? ACTION_TIME : NOTICE_TIME); }; // The side a person is on says when it goes.
      before = document.activeElement === document.body ? undefined : document.activeElement;
      bar.dataset.state = "entering";
      el.append(dock);
      el.classList.add("live-saying"); // Hides a Snackbar the screen was drawn with.
      bar.getBoundingClientRect(); // Starts the movement from here.
      bar.dataset.state = "shown";
      for (const type of ["pointerenter", "focusin"]) bar.addEventListener(type, () => clearTimeout(timer));
      for (const type of ["pointerleave", "focusout"]) bar.addEventListener(type, wait);
      wait();
    };

    /* ---------- Overlays ---------- */
    const move = (from, reverse) => {
      const parts = [[".ds-scrim", { opacity: 0 }, "standard"], [".ds-navigationDrawer-panel", { translate: `${getComputedStyle(el).direction === "rtl" ? 100 : -100}% 0` }, "slow"], [".ds-bottomSheet-panel", { translate: "0 100%" }, "slow"], [".ds-modal-panel", { translate: "0 100%" }, "slow"], [".ds-dialog-panel, .ds-imageViewer-panel", { opacity: 0 }, "standard"], [".ds-popover-panel, .ds-contextMenu-lift", { opacity: 0 }, "quick"], [".ds-menu-panel", { opacity: 0 }, "quick"]];
      return Promise.all(still() ? [] : parts.flatMap(([selector, away, motion]) => [...from.querySelectorAll(selector)].map((x) => x.animate([x.closest('.ds-bottomSheet:is([data-edge="floating"], [data-edge="aboveBar"])') ? { translate: "0 130%" } : away, {}], { duration: step(`--ds-motion-${motion}`), easing: "ease-out", direction: reverse ? "reverse" : "normal", fill: "backwards" }).finished.catch(() => {}))));
    };
    const PANELS = ".ds-navigationDrawer-panel, .ds-bottomSheet-panel, .ds-dialog-panel, .ds-menu-panel, .ds-modal-panel, .ds-popover-panel, .ds-imageViewer-panel";
    /** Where focus goes in an overlay: to the safe answer, the first field of a form, or the first thing there is. */
    const first = (panel) => panel.querySelector('.ds-dialog-actions .ds-button[data-emphasis="secondary"]') ?? panel.querySelector(".ds-popover-body[tabindex]") ?? panel.querySelector(".ds-modal-body .ds-field-control") ?? panel.querySelector(".ds-rail-item[aria-current]") ?? (panel.querySelector(".ds-topBar-loose") ? firstPastHead(panel) : panel.querySelector("button.ds-listItem, button, a")) ?? panel;
    /** What an overlay stands next to, by the name of its button. */
    const find = (name) => [...scaffold.querySelectorAll("button")].find((b) => nameOf(b) === name);
    /** What opened an overlay, by its place on the page and its name, for when the page is drawn again. */
    const openers = () => [...scaffold.querySelectorAll('button, a, [tabindex="0"]')];
    const placeOf = (opener) => { const at = openers().indexOf(opener); return at < 0 ? undefined : { at, name: nameOf(opener) }; };
    const atPlace = (place) => { if (!place) return undefined; const x = openers()[place.at]; return x && nameOf(x) === place.name ? x : openers().find((y) => nameOf(y) === place.name); };
    /** Closes the open overlay. Focus returns to what opened it unless another one opens. */
    const close = (refocus = true) => {
      if (!overlay) return;
      const { host, opener, drawn, anchor, dimmed } = overlay;
      if (anchor?.hasAttribute("data-held")) { anchor.removeAttribute("data-held"); window.DSLibrary.fadeOut(anchor); }
      opened = opened.filter((o) => o !== overlay);
      overlay = undefined;
      memory.overlay = undefined;
      if (drawn) memory.state.closed = true;
      host.inert = true;
      move(host, true).then(() => host.remove());
      for (const x of dimmed) x.inert = false;
      if (refocus) (opener?.isConnected && opener.checkVisibility() ? opener : el.querySelector(".ds-screenScaffold-content"))?.focus({ preventScroll: true });
    };
    /** Makes `host` the open overlay: what is under it is out of reach, and its title names it. */
    const show = (host, rest) => {
      const panel = host.querySelector(PANELS), title = panel.matches(".ds-navigationDrawer-panel") ? panel.getAttribute("aria-label") : panel.querySelector('[role="heading"]')?.textContent;
      // A sheet over the Tab Bar leaves that in use. The rest of the screen is out of reach as under any other.
      const bar = barUnder(host), dimmed = bar ? [...under.slice(1), ...[...scaffold.children].filter((x) => x !== bar)] : under;
      overlay = { host, close, on: {}, bar, dimmed, ...rest };
      opened.push(overlay);
      host.tabIndex = -1; // A tap on its bare parts, or on the scrim, keeps focus inside.
      if (title) { host.setAttribute("role", panel.matches(".ds-dialog-panel") ? "alertdialog" : "dialog"); if (!bar) host.setAttribute("aria-modal", "true"); host.setAttribute("aria-label", title); }
      for (const x of dimmed) x.inert = true;
      return panel;
    };
    /** Scrolls the page just enough to show `panel`, on a phone that does not fit in the window. */
    const reveal = (panel) => {
      const { top, bottom } = panel.getBoundingClientRect(), over = top - step("--bar"), under = bottom - innerHeight;
      if (under > 0) scrollBy({ top: Math.max(0, Math.min(under, over)), behavior: "instant" });
      else if (over < 0) scrollBy({ top: Math.max(over, under), behavior: "instant" });
    };
    /**
     * Opens one of the screen's `overlays`: `draw(ctx)` is its HTML and `light` lets a tap outside close it. Its `on` works as the screen's own;
     * what that does not name closes the overlay and then shows the tap notice. One with `by` stands next to an element: `anchor`, or the button of that name.
     * `again` puts it back after the screen was drawn anew.
     */
    const open = (name, again = false, anchor = undefined) => {
      const { draw, on: named = {}, light = false, by } = overlays[name];
      if (by) anchor ??= find((again && memory.anchor) || by);
      const fresh = again && !memory.anchor; // Opened by a link, which may be to something further down.
      const opener = overlay?.opener ?? (again ? atPlace(memory.opener) : undefined) ?? anchor ?? (again ? undefined : document.activeElement);
      close(false);
      hush();
      const host = html(draw(ctx, memory.state));
      under.at(-1).after(host);
      const panel = show(host, { opener, anchor, on: named });
      memory.overlay = name;
      memory.anchor = anchor && nameOf(anchor);
      memory.opener = opener && placeOf(opener);
      attach(host);
      // The strip belongs to the phone, so it also shows over what covers the whole screen.
      if (panel.matches("[data-covers]")) { const strip = el.querySelector(":scope > .lib-status")?.cloneNode(true); if (strip) { strip.removeAttribute("style"); panel.append(strip); } }
      if (anchor) { // It stays by its element, also when the page is put back to where it was scrolled.
        const settle = () => (host.isConnected && overlay?.host === host ? window.DSLibrary.components.get(host.dataset.ds).settle(host, anchor, el) : scaffold.removeEventListener("scroll", settle, true));
        scaffold.addEventListener("scroll", settle, true);
        const watch = new ResizeObserver(() => { if (!host.isConnected) { watch.disconnect(); return; } settle(); showFocus(); });
        watch.observe(el);
        if (fresh) anchor.scrollIntoView({ block: "center" });
        settle();
      }
      host.addEventListener("ds-close", () => close());
      if (host.matches(".ds-popover")) host.addEventListener("wheel", (e) => { if (!panel.contains(e.target)) close(); }, { passive: true });
      host.addEventListener("click", (e) => { if (light && !panel.contains(e.target)) close(); });
      if (again) return;
      reveal(panel);
      first(panel).focus({ preventScroll: true });
      move(host, false);
    };

    /* ---------- Taps ---------- */
    /** What the open overlay stands next to, by name, and focus for a part that took the place of one that went. */
    const about = () => overlay?.anchor && nameOf(overlay.anchor), refocus = (part) => (part ?? el.querySelector(".ds-screenScaffold-content"))?.focus({ preventScroll: true });
    const screen = { ctx, el, state: memory.state, say, swap, open, close, leave, about, refocus };
    // A long press, a secondary click or the menu key on a row.
    const row = (target) => { const b = target.closest(".ds-screenScaffold .ds-listItem")?.closest("button, .ds-listItem"), hit = b?.matches("button") ? b : b?.querySelector(".ds-listItem-hit"); return hit && held[nameOf(hit)] ? hit : undefined; };
    if (Object.keys(held).length) {
      hold(el, row, (hit) => open(held[nameOf(hit)], false, hit));
      scaffold.querySelectorAll("button").forEach((b) => { if (row(b) === b) { b.setAttribute("aria-haspopup", "menu"); b.setAttribute("aria-keyshortcuts", "Shift+F10"); } });
    }
    // The app has nowhere to go, so a tab says what it is and the selection stays.
    el.addEventListener("ds-select", (e) => e.preventDefault());
    // The number of the page on a gallery's picture.
    el.addEventListener("ds-page", (e) => { const tag = e.target.closest(".ds-pictureOverlay")?.querySelector("[data-count]"); if (tag) tag.innerHTML = ctx.render("tag", { label: `${e.detail + 1} / ${tag.dataset.count}` }); });
    el.addEventListener("click", (e) => {
      const target = e.target.closest("button, a");
      // On the bar under a sheet: it closes, and the item goes where it goes. The one that opened the sheet, and the current one, only close it.
      if (target && overlay?.bar?.contains(target)) { close(false); if (on[nameOf(target)]) return; }
      if (!target || !el.contains(target) || (target.closest(OWN_STATE) && !target.closest(".ds-field-trailing")) || target.closest('[aria-disabled="true"], [aria-busy="true"], .ds-tabBar-item[aria-current], .ds-rail-item[aria-current], .ds-tabs-item[aria-selected="true"]')) return;
      const name = nameOf(target), inOverlay = overlay?.host.contains(target);
      if (!inOverlay && target.closest(".ds-topBar-side:not([data-end]), .ds-mediaHeader-side:not([data-end])") && name === "Back") return leave();
      const does = (inOverlay ? overlay.on : on)[name] ?? (!inOverlay && target.closest(".ds-listItem-hit") ? on.row : undefined);
      if (does) return does(screen, target);
      if (inOverlay && !overlay.drawn) close();
      demo(name);
    });

    // An overlay the screen was drawn with. The page's own control opens it, so taps in it only show the notice.
    const drawn = el.querySelector(":scope > :is(.ds-bottomSheet, .ds-dialog, .ds-menu, .ds-modal)");
    if (drawn) { show(drawn, { drawn: true, passive: !alone }); drawn.addEventListener("ds-close", () => close()); }
    if (memory.overlay) open(memory.overlay, true);
    resume?.(screen);
    return { say, hush };
  }

  window.DSLibrary.live = live;
})();
