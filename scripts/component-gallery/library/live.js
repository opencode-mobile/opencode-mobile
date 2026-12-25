// Makes the sample screens react, as the "Interaction" part of shared/design-system/screens.md says. Gallery code: a real app has its own.
// Controls keep their own state in the library. Here is what every other tap does: the tap notice, or what the screen's `on` names.
(() => {
  /** Components whose taps change only themselves. */
  const OWN_STATE = ["switch", "checkbox", "radioGroup", "segmentedControl", "slider", "stepper", "select", "accordion", "tabs", "tabBar", "textInput", "textArea", "searchField", "codeSnippet"].map((id) => `[data-ds="${id}"]`).join() + ', [data-ds="chips"]:not([data-selection="none"])';
  const NOTICE_TIME = 2500, ACTION_TIME = 5000;

  /** The words on something, or its accessibility label when it shows none. */
  const nameOf = (el) => (el.querySelector(".ds-listItem-title") ?? el).textContent.trim() || el.getAttribute("aria-label");

  /**
   * `el` is one drawn screen, `on` maps the name of something tappable to what tapping it does, `attach` runs the components'
   * own behaviour on new HTML and `leave` goes back. Every frame has its own state, so several can be live side by side.
   */
  function live(el, { ctx, on = {}, attach, leave }) {
    const scaffold = el.querySelector(":scope > .ds-screenScaffold"), under = [scaffold, ...el.querySelectorAll(":scope > .lib-status")];
    const step = (name) => parseFloat(getComputedStyle(el).getPropertyValue(name)) || 0;
    const still = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
    let dock, timer, overlay;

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
    const hush = () => { clearTimeout(timer); dock?.remove(); dock = undefined; el.classList.remove("live-saying"); };
    /** One Snackbar at a time, above whatever is at the bottom of the screen. */
    const say = (message, { tone = "neutral", action } = {}) => {
      hush();
      const inWay = [...el.querySelectorAll(".ds-screenScaffold-bottomBar, .ds-screenScaffold-floating > .ds-fab, .ds-bottomSheet-panel")].filter((x) => !x.closest("[inert]")).map((x) => x.getBoundingClientRect().top); // An overlay on its way out is inert.
      const bottom = el.getBoundingClientRect().bottom, gap = inWay.length ? bottom - Math.min(...inWay) : step("--ds-safe-bottom");
      dock = html(`<div class="live-dock" style="--above:${Math.round(gap)}px">${ctx.render("snackbar", { tone, message, ...(action ? { action: "button", actionLabel: action } : {}) })}</div>`);
      const bar = dock.firstElementChild, wait = () => { clearTimeout(timer); timer = setTimeout(hush, action ? ACTION_TIME : NOTICE_TIME); };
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
      const parts = [[".ds-scrim", { opacity: 0 }, "standard"], [".ds-bottomSheet-panel", { translate: "0 100%" }, "slow"], [".ds-dialog-panel", { opacity: 0 }, "standard"], [".ds-menu-panel", { opacity: 0 }, "quick"]];
      return Promise.all(still() ? [] : parts.flatMap(([selector, away, motion]) => [...from.querySelectorAll(selector)].map((x) => x.animate([away, {}], { duration: step(`--ds-motion-${motion}`), easing: "ease-out", direction: reverse ? "reverse" : "normal", fill: "backwards" }).finished.catch(() => {}))));
    };
    /** Closes the open overlay. Focus returns to what opened it unless another one opens. */
    const close = (refocus = true) => {
      if (!overlay) return;
      const { host, opener } = overlay;
      overlay = undefined;
      host.inert = true;
      move(host, true).then(() => host.remove());
      for (const x of under) x.inert = false;
      if (refocus) opener?.focus({ preventScroll: true });
    };
    /** Opens overlay HTML over the screen. `on` works as the screen's own; what it does not name closes the overlay and then says its name. */
    const open = (markup, { on: named = {}, light = false } = {}) => {
      const opener = overlay?.opener ?? document.activeElement;
      close(false);
      hush();
      const host = html(markup), panel = host.querySelector(".ds-bottomSheet-panel, .ds-dialog-panel, .ds-menu-panel");
      overlay = { host, opener, named };
      const title = panel.querySelector('[role="heading"]')?.textContent;
      if (title) { host.setAttribute("role", panel.matches(".ds-dialog-panel") ? "alertdialog" : "dialog"); host.setAttribute("aria-label", title); }
      for (const x of under) x.inert = true;
      under.at(-1).after(host);
      attach(host);
      host.addEventListener("keydown", (e) => { if (e.key === "Escape") close(); });
      host.addEventListener("click", (e) => { if (light && !panel.contains(e.target)) close(); });
      (panel.querySelector('.ds-overlay-actions .ds-button[data-emphasis="secondary"]') ?? panel.querySelector(".ds-listItem, button"))?.focus({ preventScroll: true });
      move(host, false);
    };

    /* ---------- Taps ---------- */
    const screen = { ctx, el, say, hush, swap, open, close };
    el.addEventListener("click", (e) => {
      const target = e.target.closest("button, a");
      if (!target || !el.contains(target) || target.closest(OWN_STATE) || target.closest('[aria-disabled="true"], [aria-busy="true"]')) return;
      const name = nameOf(target), inOverlay = overlay?.host.contains(target);
      if (target.closest(".ds-topBar-side:not([data-end])") && name === "Back") return leave();
      const does = (inOverlay ? overlay.named : on)[name] ?? (!inOverlay && target.closest(".ds-listItem-hit") ? on.row : undefined);
      if (does) return does(screen, target);
      if (inOverlay) close();
      say(name);
    });
  }

  window.DSLibrary.live = live;
})();
