// Inputs and selection. Recipe: ../README.md
// Every control wraps a native input where HTML has one, so typing, arrow keys and checked state need no script.
(() => {
  const { define, resolveFill, esc, icons, cutTo, keepLines } = window.DSLibrary;

  /* ---------- Private helpers ---------- */
  let serial = 0;
  const uid = (name) => `ds-${name}-${++serial}`;
  /** Boolean attributes: flags({ disabled: true }) gives " disabled". */
  const flags = (map) => Object.entries(map).filter(([, on]) => on).map(([k]) => ` ${k}`).join("");
  /** Add CSS variables to an attribute string from ctx.attrs or ctx.look. */
  const withVars = (attributes, vars) => (attributes.includes('style="') ? attributes.replace('style="', `style="${vars};`) : `${attributes} style="${vars}"`);
  /** Colours of a control's "on" look as --ds-on-*, so CSS can switch to them when the native input is checked. */
  function onVars(ctx, tone, fill = "solid", stroke = "none") {
    const f = resolveFill(ctx.style, fill, tone, stroke);
    return `--ds-on-bg:${f.bg};--ds-on-fg:${f.fg};--ds-on-line:${f.line};--ds-on-stroke:var(--ds-stroke-${f.stroke});--ds-on-ink:var(--ds-color-${{ accent: "accentText", selection: "accentText", neutral: "text" }[tone] ?? tone})`;
  }

  /** Chips' settings as a look and as --ds-on-*. Select's chip shape uses them too. `ghost` and `neutral` have no edge, but keep its room, so choosing a chip moves nothing. */
  const chipLook = (ctx, options) => { const s = ctx.settings("chips"); return ctx.look({ class: `ds-chip ${s.fill === "ghost" ? "ds-chip-ghost" : s.fill === "wash" ? "ds-chip-wash" : ""} ${options.class ?? ""}`.trim(), fill: s.fill, stroke: s.stroke, radius: ctx.corner("chips"), press: true, text: options.text, ...(s.lineColor === "auto" ? {} : { line: s.lineColor }) }); };
  const share = (role, name, usual) => `color-mix(in srgb, var(--ds-color-${role}) calc(var(--ds-chips-${name}, ${usual}) * 100%), transparent)`;
  const chipOnVars = (ctx) => { const s = ctx.settings("chips"); return s.selectedFill === "wash" ? `--ds-on-bg:${share("accent", "selectedWash", 0.12)};--ds-on-fg:var(--ds-ink-accentText);--ds-on-line:${share("accent", "selectedLine", 0.3)};--ds-on-stroke:var(--ds-stroke-thin);--ds-on-ink:var(--ds-color-accentText)` : s.selectedFill === "neutral" ? `${onVars(ctx, "neutral", "sunken", s.stroke)};--ds-on-line:transparent` : onVars(ctx, s.selectedFill === "solid" ? "selection" : "accent", s.selectedFill, s.stroke); };

  /* ---------- Fields: Text Input, Text Area, Search Field, Select ---------- */
  const SAMPLES = {
    plain: { value: "Weekend trip", placeholder: "Name this list", icon: "edit", type: "text" },
    secure: { value: "paper-lantern", placeholder: "Password", icon: "lock", type: "password" },
    number: { value: "24", placeholder: "Amount", icon: "card", type: "text", mode: "decimal" },
    email: { value: "hello@example.com", placeholder: "Email address", icon: "mail", type: "email" },
    url: { value: "example.com/trips", placeholder: "Web address", icon: "globe", type: "url", plain: true },
    username: { value: "harbour.walker", placeholder: "User name", icon: "user", type: "text", plain: true, fills: "username" },
    filter: { value: "tent", placeholder: "Filter", icon: "filter", type: "text", plain: true },
  };
  const fieldVars = (id, extra = "") => ["radius", "stroke", "height"].map((k) => `--ds-field-${k}:var(--ds-${id}-${k})`).join(";") + extra;
  const inputVars = (id) => fieldVars(id, `;--ds-field-focus:var(--ds-${id}-focusStroke);--ds-field-error:var(--ds-${id}-errorStroke);--ds-field-pad:var(--ds-${id}-padX)`);
  /** A disc with the cross cut out of it, so whatever the field is filled with shows through. */
  const clearDisc = () => { const id = uid("cut"); return `<svg class="ds-field-disc" viewBox="0 0 ${icons.viewBox} ${icons.viewBox}" aria-hidden="true"><mask id="${id}"><rect width="100%" height="100%" fill="#fff"/><g class="ds-field-cross" stroke="#000">${icons.glyphs.find((g) => g.id === "close").paths.map((d) => `<path d="${d}"/>`).join("")}</g></mask><circle cx="50%" cy="50%" r="50%" fill="currentColor" mask="url(#${id})"/></svg>`; };
  const clearButton = (ctx, filled = false) => `<button type="button" ${ctx.look({ class: "ds-field-clear", press: true })} aria-label="Clear">${filled ? clearDisc() : ctx.icon("close", "small")}</button>`;
  /** README, "Text Input, Search Field": `trailing` is HTML, one Icon Button, Button or Icon inside the field. The field's own state does not touch it. */
  const trailingPart = (html) => (html ? `<span class="ds-field-trailing">${html}</span>` : "");
  /** A field that is disabled only by itself: the input says so, and the box round it and `trailing` does not. */
  const ownState = (attributes, p) => (p.trailing && p.state === "disabled" ? attributes.replace(' aria-disabled="true"', "") : attributes);
  /** The least room the text keeps. A Button in the field drops its label for it, and one without a glyph goes on a line of its own. */
  const TYPED = 96;
  function fitTrailing(el) {
    const input = el.querySelector(".ds-field-control"), part = el.querySelector(":scope > .ds-field-trailing"), button = part?.querySelector(":scope > .ds-button");
    if (part) window.DSLibrary.parts.meet(el);
    if (!button) return;
    const measure = () => {
      if (!el.clientWidth) return;
      button.removeAttribute("data-no-label");
      el.removeAttribute("data-under");
      if (input.clientWidth >= TYPED) return;
      if (button.querySelector(".ds-button-content > .ds-glyph")) button.setAttribute("data-no-label", ""); else el.setAttribute("data-under", "");
    };
    const watch = new ResizeObserver(measure);
    for (const x of [el, button]) watch.observe(x);
  }
  /** README, "Text Input": a placeholder stands as the interface reads, unless it is too long for its field and reads the other way. Then its own start shows. */
  function fitPlaceholder(input) {
    const words = input.placeholder, letter = words?.match(/\p{L}/u)?.[0];
    if (!letter) return;
    const own = /[\u0590-\u08FF\uFB1D-\uFDFF\uFE70-\uFEFC]/.test(letter) ? "rtl" : "ltr", pen = document.createElement("canvas").getContext("2d");
    const measure = () => {
      const css = getComputedStyle(input);
      if (css.direction === own) return input.removeAttribute("data-cut");
      pen.font = css.font;
      pen.letterSpacing = css.letterSpacing;
      input.toggleAttribute("data-cut", pen.measureText(words).width > input.clientWidth);
    };
    new ResizeObserver(measure).observe(input);
    document.fonts.ready.then(measure);
  }
  /** A click on the field's padding or icon lands in the input, and Clear empties it. */
  function attachField(el) {
    fitTrailing(el);
    const input = el.querySelector(".ds-field-control");
    fitPlaceholder(input);
    el.addEventListener("pointerdown", (e) => { if (!e.isSpent && e.target !== input && !e.target.closest("button")) { e.preventDefault(); input.focus(); } });
    el.querySelector(".ds-field-clear")?.addEventListener("click", () => { input.value = ""; input.dispatchEvent(new Event("input", { bubbles: true })); if (el.dataset.setClearFocus !== "keep") input.focus(); });
  }

  /** Specimens of `trailing`: an Icon Button bare and with a shape, a Button and an Icon, empty and filled, and one in 200 units, where the label goes. */
  const trailingRows = (placeholder, icon, button) => [
    ...["empty", "filled"].map((state) => ({ title: `trailing, ${state}`, items: [
      { label: "Icon Button, tertiary", make: (ctx) => ({ state, placeholder, trailing: ctx.render("iconButton", { emphasis: "tertiary", size: "compact", ...icon }) }) },
      { label: "Icon Button, secondary", make: (ctx) => ({ state, placeholder, trailing: ctx.render("iconButton", { emphasis: "secondary", size: "compact", ...icon }) }) },
      { label: "Button, mini", make: (ctx) => ({ state, placeholder, trailing: ctx.render("button", { size: "mini", emphasis: "secondary", ...button }) }) },
      { label: "Icon", make: (ctx) => ({ state, placeholder, trailing: ctx.render("icon", { glyph: "lock", size: "small", tone: "muted" }) }) },
    ] })),
    { title: "trailing, with little room", items: [["the label goes", button], ["no glyph: a line of its own", { label: button.label }]].map(([label, props]) => ({ label, make: (ctx) => ({ narrow: true, state: "empty", placeholder, trailing: ctx.render("button", { size: "compact", emphasis: "secondary", ...props }) }) })) },
    { title: "trailing, the field is disabled and the button is not", items: [{ label: "", make: (ctx) => ({ state: "disabled", placeholder, trailing: ctx.render("iconButton", { emphasis: "secondary", size: "compact", ...icon }) }) }] },
  ];

  define({
    id: "textInput",
    wide: (p) => !p.narrow,
    sample: { accessibilityLabel: "Text" },
    compare: [{ state: "empty", adornment: "leadingIcon", kind: "email" }, { state: "filled", adornment: "clear" }, { state: "focused" }, { state: "error", kind: "email", value: "hello@example" }],
    extra: trailingRows("Name this list", { glyph: "camera", accessibilityLabel: "Read it from a photo" }, { label: "Suggest", leadingIcon: "bolt" }),
    settings: [{ key: "focusColor", props: { state: "focused" } }, { key: "fieldFill" }, { key: "lineColor", with: { field: "filled" } }, { key: "strokePlace", props: { state: "focused" } }, { key: "errorStroke", props: { state: "error" } }, { key: "placeholderColor", props: { state: "empty", value: "" } }, { key: "trailingRule", make: (ctx) => ({ state: "empty", trailing: ctx.render("button", { size: "compact", emphasis: "tertiary", label: "Suggest" }) }) }, { key: "caretColor", props: { state: "focused" }, values: ["auto"] }],
    render(p, ctx) {
      const s = ctx.settings("textInput"), kind = SAMPLES[p.kind];
      const value = p.state === "empty" && p.adornment !== "clear" ? "" : p.value ?? kind.value;
      const lead = p.adornment === "leadingIcon" ? ctx.icon(p.leadingIcon ?? kind.icon) : "";
      const trail = p.adornment === "trailingIcon" ? ctx.icon(p.trailingIcon ?? kind.icon) : p.adornment === "clear" ? clearButton(ctx) : "";
      const off = flags({ disabled: p.state === "disabled", readonly: p.state === "readOnly" });
      return `<div ${withVars(ownState(ctx.attrs("textInput", p, { class: "ds-field" }), p), `${inputVars("textInput")};--ds-field-rule:var(--ds-textInput-trailingRule)`)}>${lead}<input class="ds-field-control" data-ds-text="${s.text}" type="${kind.type}"${kind.mode ? ` inputmode="${kind.mode}"` : ""} value="${esc(value)}" placeholder="${esc(p.placeholder ?? kind.placeholder)}" aria-label="${esc(p.accessibilityLabel)}" autocomplete="${kind.fills ?? "off"}"${kind.plain ? ' autocapitalize="none" autocorrect="off" spellcheck="false"' : ""}${p.submit && p.submit !== "auto" ? ` enterkeyhint="${p.submit}"` : ""}${p.maxLength ? ` maxlength="${Number(p.maxLength)}"` : ""}${p.state === "error" ? ' aria-invalid="true"' : ""}${off}>${trail}${trailingPart(p.trailing)}</div>`;
    },
    attach: attachField,
  });

  define({
    id: "textArea",
    wide: true,
    sample: { value: "Pack the small tent, two lamps and the blue rope.", placeholder: "Add a note", limit: 120, accessibilityLabel: "Note" },
    extra: [{ title: "growth: auto, long text", items: [{ label: "grows with the content", props: { growth: "auto", state: "filled", limit: 200, value: "Pack the small tent, two lamps and the blue rope.\nCheck the weather the night before.\nLeave by eight and stop for bread on the way." } }] }],
    compare: [{ state: "empty" }, { state: "filled", growth: "auto" }, { state: "filled", growth: "auto", limit: 0, minLines: 1, maxLines: 2, value: "One\nTwo\nThree" }],
    // `limit` draws a live counter. `counter` is fixed text in its place.
    render(p, ctx) {
      const s = ctx.settings("textArea"), value = p.state === "empty" ? "" : p.value, most = p.maxLength ?? p.limit;
      const lines = p.minLines || p.maxLines ? `;--lines:${Number(p.minLines ?? 1)};--most-lines:${Number(p.maxLines ?? 1000)}` : "";
      const counter = p.counter ?? (p.limit ? `${value.length} / ${p.limit}` : "");
      return `<div ${withVars(ctx.attrs("textArea", p, { class: "ds-field" }), inputVars("textArea") + lines)}${lines ? " data-lines" : ""}><textarea class="ds-field-control" data-ds-text="${s.text}" rows="3" placeholder="${esc(p.placeholder)}" aria-label="${esc(p.accessibilityLabel)}"${most ? ` maxlength="${most}"` : ""}${p.state === "error" ? ' aria-invalid="true"' : ""}${flags({ disabled: p.state === "disabled" })}>${esc(value)}</textarea>${counter ? `<span class="ds-textArea-counter" data-ds-text="caption"${p.counter ? "" : " data-live"}>${esc(counter)}</span>` : ""}</div>`;
    },
    attach(el) {
      attachField(el);
      const input = el.querySelector("textarea"), counter = el.querySelector("[data-live]");
      const update = () => {
        if (counter) counter.textContent = `${input.value.length} / ${input.maxLength}`;
        // Browsers without field-sizing need the height set.
        if (el.dataset.growth === "auto" && !CSS.supports("field-sizing", "content")) { input.style.height = "auto"; input.style.height = `${input.scrollHeight}px`; }
      };
      input.addEventListener("input", update);
      update();
    },
  });

  define({
    id: "searchField",
    wide: (p) => !p.narrow,
    sample: { value: "harbour", placeholder: "Search places", accessibilityLabel: "Search" },
    compare: [{ state: "empty" }, { state: "filled" }],
    settings: [{ key: "clearRoom", props: { state: "empty" }, values: ["keep"] }, { key: "clearFocus", alike: "shows only once the button was used" }, { key: "align", props: { state: "empty" } }, { key: "fieldFill", with: { field: "filled" } }, { key: "lineColor", with: { field: "filled" } }, { key: "placeholderColor", props: { state: "empty", value: "" }, with: { field: "filled" } }, { key: "field", props: { state: "empty" } }, { key: "field", note: "filled", props: { state: "filled" }, values: ["inverse"] }, { key: "field", note: "focused", props: { state: "focused" }, values: ["inverse"] }, { key: "clear", props: { state: "filled" } }, { key: "strokePlace", props: { state: "focused" } }, { key: "markColor", props: { state: "filled" } }, { key: "clearColor", props: { state: "filled" } }, { key: "clearCross", props: { state: "filled" }, with: { clear: "filled" } }, { key: "clear", note: "quiet", props: { state: "filled", tone: "quiet" }, values: ["filled"] }, { key: "quietHeight", props: { state: "filled", tone: "quiet" }, values: ["controlSm", "controlMd", "controlLg"] }, { key: "trailingRule", make: (ctx) => ({ state: "empty", trailing: ctx.render("button", { size: "compact", emphasis: "tertiary", label: "Near me" }) }) }],
    extra: [...trailingRows("Search places", { glyph: "camera", accessibilityLabel: "Search with a photo" }, { label: "Near me", leadingIcon: "pin" }), { title: "busy", items: [{ label: "", props: { state: "filled", busy: true, busyLabel: "Searching" } }] }, { title: "icon: none", items: [{ label: "empty", props: { icon: "none", state: "empty" } }, { label: "quiet, with a value", props: { icon: "none", tone: "quiet", state: "filled" } }] }],
    // The quiet tone is the filled field, whatever the style draws otherwise.
    render: (p, ctx) => `<div ${withVars(ownState((p.tone === "quiet" ? ctx.withSettings("searchField", { field: "filled" }) : ctx).attrs("searchField", p, { class: "ds-field" }), p), `${fieldVars("searchField")};--ds-field-rule:var(--ds-searchField-trailingRule)` + (p.tone === "quiet" ? ";--ds-field-radius:var(--ds-searchField-quietRadius);--ds-field-height:var(--ds-searchField-quietHeight)" : ""))} data-set-caret-color="${ctx.settings("textInput").caretColor}" role="search">${p.icon === "none" ? "" : ctx.icon("search")}<input class="ds-field-control" data-ds-text="body" type="search" enterkeyhint="${p.submit && p.submit !== "auto" ? p.submit : "search"}" value="${p.state === "empty" ? "" : esc(p.value)}" placeholder="${esc(p.placeholder)}" aria-label="${esc(p.accessibilityLabel)}" autocomplete="off"${flags({ disabled: p.state === "disabled" })}>${p.busy ? `<span class="ds-field-busy"${p.busyLabel ? "" : ' aria-hidden="true"'}>${ctx.render("spinner", { size: "small", tone: "muted", accessibilityLabel: p.busyLabel ?? "" })}</span>` : clearButton(ctx, ctx.settings("searchField").clear === "filled")}${trailingPart(p.trailing)}</div>`,
    attach: attachField,
  });

  /* ---------- Field Group ---------- */
  const SIGN_IN = [{ kind: "email", state: "filled", accessibilityLabel: "Email" }, { kind: "secure", state: "empty", accessibilityLabel: "Password" }];
  define({
    id: "fieldGroup",
    wide: true,
    sample: { fields: [{ state: "filled", value: "Mill Lane 4", accessibilityLabel: "From" }, { state: "empty", placeholder: "Where to?", accessibilityLabel: "To" }], accessibilityLabel: "Trip", problem: "Choose where the trip ends." },
    settings: [{ key: "startMark", props: { rail: "marks" } }],
    compare: [{ rail: "marks" }, { state: "error" }],
    extra: [
      { title: "in use", items: [{ label: "the second row, with a part at its end", make: (ctx) => ({ rail: "marks", fields: [{ state: "filled", value: "Mill Lane 4", accessibilityLabel: "From" }, { state: "focused", value: "", placeholder: "Where to?", accessibilityLabel: "To", trailing: ctx.render("iconButton", { emphasis: "secondary", size: "compact", glyph: "map", accessibilityLabel: "Choose it on the map" }) }] }) }] },
      { title: "other pairs", items: [{ label: "sign in", props: { fields: SIGN_IN, accessibilityLabel: "Sign in" } }, { label: "two Selects", props: { accessibilityLabel: "Dates", fields: [{ control: "select", state: "filled", value: "Friday 3 May", options: ["Friday 3 May", "Saturday 4 May"], accessibilityLabel: "First day" }, { control: "select", state: "empty", placeholder: "Last day", options: ["Sunday 5 May", "Monday 6 May"], accessibilityLabel: "Last day" }] } }] },
      { title: "three stops", items: [{ label: "", props: { rail: "marks", fields: [{ state: "filled", value: "Mill Lane 4", accessibilityLabel: "From" }, { state: "filled", value: "Harbour bandstand", accessibilityLabel: "Stop" }, { state: "filled", value: "Upper lock", accessibilityLabel: "To" }] } }] },
    ],
    // `fields` are the props of a Text Input, or with `control: "select"` of a Select. One with an `error` says so in words under the box.
    // In the state `error` the last field that has none of its own takes `problem`.
    render(p, ctx) {
      const s = ctx.settings("fieldGroup"), id = uid("group"), caption = ctx.settings("formField").helperText;
      const row = { height: s.height, padX: s.padX, text: s.text, trailingRule: s.trailingRule }, inside = ctx.withSettings("textInput", row).withSettings("select", row);
      const fields = p.fields.map((f, i) => (p.state === "disabled" ? { ...f, state: "disabled", value: f.state === "empty" ? "" : f.value } : p.state === "error" && i === p.fields.length - 1 && !f.error ? { ...f, error: p.problem } : f));
      const rows = fields.map(({ control = "textInput", error, ...f }, i) => `<div class="ds-fieldGroup-row"${error ? ` data-wrong="${id}-${i}"` : ""}>`
        + (p.rail === "marks" ? '<span class="ds-fieldGroup-rail" aria-hidden="true"><i></i></span>' : "")
        + `${inside.render(control, error && control === "textInput" ? { ...f, state: "error", value: f.value ?? "" } : f)}</div>`).join("");
      const notes = fields.map(({ error }, i) => (error ? `<div class="ds-fieldGroup-note" id="${id}-${i}" data-ds-text="${caption}">${ctx.icon("error", "small")}<span>${esc(error)}</span></div>` : "")).join("");
      return `<div ${withVars(ctx.attrs("fieldGroup", p), inputVars("fieldGroup"))} role="group" aria-label="${esc(p.accessibilityLabel)}"><div class="ds-fieldGroup-box">${rows}</div>${notes}</div>`;
    },
    // Each field is tied to its own error.
    attach(el) {
      for (const row of el.querySelectorAll(".ds-fieldGroup-row[data-wrong]")) {
        const control = row.querySelector(".ds-field-control, [role=combobox]");
        control.setAttribute("aria-describedby", row.dataset.wrong);
        control.setAttribute("aria-invalid", "true");
      }
    },
  });

  define({
    id: "select",
    wide: (p) => p.shape !== "chip",
    sample: { value: "Balcony", placeholder: "Choose a room", options: ["Kitchen", "Balcony", "Studio"], accessibilityLabel: "Room" },
    compare: [{ state: "filled" }, { state: "empty", shape: "chip" }, { state: "filled", shape: "chip" }],
    extra: [{ title: "leading", items: [["a picture, in a chip", "chip", (ctx) => ctx.render("avatar", { content: "image", source: "sample:5", initials: "", accessibilityLabel: "" })], ["a glyph, in a chip", "chip", (ctx) => ctx.render("icon", { glyph: "home", size: "small" })], ["a picture, in a field", "field", (ctx) => ctx.render("avatar", { content: "image", source: "sample:5", initials: "", accessibilityLabel: "" })]].map(([label, shape, leading]) => ({ label, make: (ctx) => ({ shape, state: "filled", leading: leading(ctx) }) })) }],
    // `leading` is HTML: one Avatar, Image or Icon that shows what is chosen. The value says the same in words, so it has no label.
    render(p, ctx) {
      const s = ctx.settings("select"), chips = ctx.settings("chips"), menu = ctx.settings("menu"), chip = p.shape === "chip";
      const id = uid("select"), value = p.state === "empty" || p.state === "error" ? "" : p.value, open = p.state === "open";
      const mark = { chevron: ctx.icon("chevronDown", "small"), caret: '<i class="ds-select-caret"></i>', arrows: `${ctx.icon("chevronUp", "small")}${ctx.icon("chevronDown", "small")}` }[s.indicator];
      const text = chip ? chips.text : s.text;
      const trigger = chip
        ? withVars(chipLook(ctx, { class: "ds-select-trigger" }), chipOnVars(ctx))
        : withVars(ctx.look({ class: "ds-select-trigger ds-field", press: true }), inputVars("select"));
      const items = p.options.map((o, i) => `<div role="option" id="${id}-${i}" aria-selected="${o === value}" data-value="${esc(o)}" ${ctx.look({ class: "ds-menu-item", text: menu.text, press: true })}><span>${esc(o)}</span><span class="ds-menu-check">${ctx.icon("check")}</span></div>`).join("");
      return `<div ${ctx.attrs("select", p)} data-filled="${!!value}"><button type="button" role="combobox" ${trigger} data-set-field="${s.field}" aria-haspopup="listbox" aria-expanded="${open}" aria-controls="${id}" aria-label="${esc(p.accessibilityLabel)}"${p.state === "error" ? ' aria-invalid="true"' : ""}${flags({ disabled: p.state === "disabled" })}>${p.leading ? `<span class="ds-select-leading" aria-hidden="true">${p.leading}</span>` : ""}<span class="ds-select-value" data-ds-text="${text}">${esc(value || p.placeholder)}</span><span class="ds-select-indicator" aria-hidden="true">${mark}</span></button><div ${ctx.look({ class: "ds-select-menu ds-menu-panel", fill: "raised", stroke: menu.stroke, radius: menu.radius, elevation: menu.elevation })} role="listbox" id="${id}" aria-label="${esc(p.accessibilityLabel)}"${flags({ hidden: !open })}><div class="ds-menu-items" role="presentation">${items}</div></div></div>`;
    },
    attach(el) {
      const button = el.querySelector("[role=combobox]"), list = el.querySelector("[role=listbox]"), options = [...list.querySelectorAll("[role=option]")];
      window.DSLibrary.parts.meet(list);
      let active = -1;
      // Only the keyboard shows which option is active, as in Menu.
      const activate = (i, keys) => {
        active = Math.max(0, Math.min(options.length - 1, i));
        options.forEach((o, n) => o.toggleAttribute("data-active", !!keys && n === active));
        button.setAttribute("aria-activedescendant", options[active].id);
        options[active].scrollIntoView({ block: "nearest" });
      };
      const toggle = (open, keys) => {
        list.hidden = !open;
        button.setAttribute("aria-expanded", open);
        if (open) activate(Math.max(0, options.findIndex((o) => o.ariaSelected === "true")), keys);
        else button.removeAttribute("aria-activedescendant");
      };
      el.pop = { read: () => !list.hidden, write: toggle };
      const pick = (option) => { this.keep.write(el, option.dataset.value); toggle(false); };
      button.addEventListener("click", (e) => toggle(list.hidden, e.detail === 0));
      button.addEventListener("blur", () => toggle(false));
      button.addEventListener("keydown", (e) => {
        const step = { ArrowDown: active + 1, ArrowUp: active - 1, Home: 0, End: options.length - 1 }[e.key];
        if (step !== undefined) { e.preventDefault(); if (list.hidden) toggle(true, true); else activate(step, true); }
        else if (e.key === "Escape" && !list.hidden) { e.preventDefault(); toggle(false); }
        else if ((e.key === "Enter" || e.key === " ") && !list.hidden) { e.preventDefault(); pick(options[active]); }
        else if (e.key.length === 1 && e.key !== " ") {
          const found = options.findIndex((o) => o.dataset.value.toLowerCase().startsWith(e.key.toLowerCase()));
          if (found >= 0) { if (list.hidden) toggle(true, true); activate(found, true); }
        }
      });
      list.addEventListener("pointerdown", (e) => e.preventDefault()); // keeps focus on the button
      list.addEventListener("click", (e) => { const o = e.target.closest("[role=option]"); if (o) pick(o); });
      list.addEventListener("pointermove", (e) => { const i = options.indexOf(e.target.closest("[role=option]")); if (i >= 0 && i !== active) activate(i); });
    },
    keep: {
      read: (el) => el.querySelector('[role="option"][aria-selected="true"]')?.dataset.value,
      write(el, value) {
        if (value === undefined) return;
        el.querySelectorAll('[role="option"]').forEach((o) => { o.ariaSelected = String(o.dataset.value === value); });
        el.querySelector(".ds-select-value").textContent = value;
        el.dataset.filled = "true";
      },
    },
  });

  define({
    id: "formField",
    wide: true,
    sample: { label: "Email", helper: "We only write when a trip changes.", error: "Enter a full address, like name@example.com." },
    extra: [{ title: "other inputs", items: [
      { label: "textArea", props: { label: "Note", helper: "Shown to everyone on the trip.", requirement: "optional", control: "textArea" } },
      { label: "select", props: { label: "Room", helper: "You can change it later.", control: "select" } },
      { label: "fieldGroup, an error of both fields", make: (ctx) => ({ label: "Dates", state: "error", error: "The last day is before the first.", input: ctx.render("fieldGroup", { accessibilityLabel: "Dates", fields: [["First day", "Friday 3 May"], ["Last day", "Monday 29 April"]].map(([accessibilityLabel, value]) => ({ state: "filled", accessibilityLabel, value })) }) }) },
    ] }],
    settings: [{ key: "errorMark", props: { state: "error" } }, { key: "countColor", props: { count: "58/60" } }, { key: "countDigits", props: { count: "11/60" } }],
    compare: [{ requirement: "required" }, { state: "error" }, { label: "", helper: "", count: "58/60" }, { label: "Note", requirement: "optional", helper: "Shown to everyone.", control: "textArea" }],
    // `input` is HTML. Without it the field draws the library component named by `control`.
    render(p, ctx) {
      const s = ctx.settings("formField"), id = uid("form"), bad = p.state === "error";
      const inputState = { error: "error", disabled: "disabled", enabled: "filled" }[p.state], control = p.control ?? "textInput";
      const input = p.input ?? ctx.render(control, { state: inputState, ...(control === "textInput" ? { kind: "email", ...(bad ? { value: "hello@example" } : {}) } : {}) });
      const mark = p.requirement === "required" ? `<span class="ds-formField-required" aria-hidden="true" data-ds-text="${s.labelText}">*</span>` : p.requirement === "optional" ? `<span class="ds-formField-optional" data-ds-text="${s.helperText}">Optional</span>` : "";
      const note = bad ? `${s.errorMark === "none" ? "" : ctx.icon("error", "small")}<span>${esc(p.error)}</span>` : p.helper ? `<span>${esc(p.helper)}</span>` : "";
      return `<div ${ctx.attrs("formField", p)} data-id="${id}">${p.label || mark ? `<div class="ds-formField-head"><label data-ds-text="${s.labelText}">${esc(p.label)}</label>${mark}</div>` : ""}<div class="ds-formField-input">${input}</div>${note ? `<div class="ds-formField-note" id="${id}-note" data-ds-text="${s.helperText}">${note}</div>` : ""}${p.count ? `<div class="ds-formField-count" data-ds-text="${s.helperText}">${esc(p.count)}</div>` : ""}</div>`;
    },
    // Ties the label and the note to whichever control is in the slot.
    attach(el) {
      // Joined fields have labels of their own. This one is the group's.
      const joined = el.querySelector(".ds-formField-input > .ds-fieldGroup"), about = el.querySelector(".ds-formField-note"), label = el.querySelector(".ds-formField-head label");
      if (joined) {
        if (label) {
          label.id = `${el.dataset.id}-label`;
          joined.removeAttribute("aria-label");
          joined.setAttribute("aria-labelledby", label.id);
        }
        // An error is read with each field that has none of its own, a helper once with the group.
        if (about && el.dataset.state !== "error") joined.setAttribute("aria-describedby", about.id);
        else if (about) for (const field of joined.querySelectorAll(".ds-fieldGroup-row:not([data-wrong]) :is(.ds-field-control, [role=combobox])")) {
          field.setAttribute("aria-describedby", about.id);
          field.setAttribute("aria-invalid", "true");
        }
        return;
      }
      const control = el.querySelector(".ds-formField-input .ds-field-control") ?? el.querySelector(".ds-formField-input :is(input, textarea, select, button)"), note = el.querySelector(".ds-formField-note");
      if (!control) return;
      control.id ||= `${el.dataset.id}-input`;
      if (label) { control.removeAttribute("aria-label"); label.htmlFor = control.id; }
      if (note) control.setAttribute("aria-describedby", note.id);
      if (el.dataset.requirement === "required") control.setAttribute("aria-required", "true");
      if (el.dataset.state === "error") control.setAttribute("aria-invalid", "true");
    },
  });

  /* ---------- Switch, Checkbox, Radio Group ---------- */
  /** The part of a labelled control that shows press and focus for the whole control. */
  const part = (ctx, name, state, options = {}) => ctx.look({ class: `ds-hold-part ds-ring ${name}`, press: true, ...options }) + (state === "pressed" ? ' data-held="true"' : "");

  define({
    id: "switch",
    sample: { accessibilityLabel: "Notifications" },
    extra: [{ title: "on", items: [{ label: "pressed", props: { state: "pressed", on: true } }, { label: "focused", props: { state: "focused", on: true } }, { label: "disabled", props: { state: "disabled", on: true } }] }],
    compare: [{ state: "off" }, { state: "on" }, { state: "pressed", on: true }, { state: "disabled", on: true }],
    settings: [{ key: "thumbColor", note: "on", props: { on: true } }, { key: "thumbColor", note: "off", props: { on: false } }],
    // `on` sets the value for the states that do not name one.
    render(p, ctx) {
      const s = ctx.settings("switch"), on = p.on ?? p.state === "on";
      const drawing = ctx.draw("switch", p, () => `<span ${part(ctx, "ds-switch-track", p.state)}><i class="ds-switch-thumb"></i></span>`);
      return `<span ${withVars(ctx.attrs("switch", p, { class: "ds-hold" }), onVars(ctx, s.onColor))}><input class="ds-native" type="checkbox" role="switch" aria-label="${esc(p.accessibilityLabel)}"${flags({ checked: on, disabled: p.state === "disabled" })}>${drawing}</span>`;
    },
  });

  define({
    id: "checkbox",
    sample: { label: "Send me the plan" },
    extra: [{ title: "checked", items: [{ label: "pressed", props: { state: "pressed", checked: true } }, { label: "focused", props: { state: "focused", checked: true } }, { label: "disabled", props: { state: "disabled", checked: true } }] }],
    compare: [{ state: "unchecked", label: "Tent" }, { state: "checked", label: "Lamps" }, { state: "indeterminate", label: "Food" }],
    render(p, ctx) {
      const s = ctx.settings("checkbox"), glyph = { check: ctx.icon("check"), cross: ctx.icon("close"), fill: "<i></i>" }[s.mark];
      return `<label ${withVars(ctx.attrs("checkbox", p, { class: "ds-hold ds-choice" }), onVars(ctx, s.onColor))}><input class="ds-native" type="checkbox"${flags({ checked: p.checked ?? p.state === "checked", disabled: p.state === "disabled" })}><span ${part(ctx, "ds-checkbox-box", p.state)}><span class="ds-checkbox-mark">${glyph}</span><span class="ds-checkbox-mixed"></span></span>${p.label ? `<span>${esc(p.label)}</span>` : ""}</label>`;
    },
    attach(el) { el.querySelector("input").indeterminate = el.dataset.state === "indeterminate"; },
  });

  define({
    id: "radioGroup",
    sample: { options: ["Train", "Ferry", "Bicycle"], accessibilityLabel: "Travel by" },
    compare: [{ state: "selected" }],
    // The state belongs to the first option. `selected` is an index, or -1 for none.
    render(p, ctx) {
      const s = ctx.settings("radioGroup"), name = uid("radio"), selected = p.selected ?? { unselected: -1, selected: 0 }[p.state] ?? 1;
      const option = (label, i) => { const state = i ? undefined : p.state; return `<label class="ds-hold ds-choice"${state ? ` data-state="${state}"` : ""}><input class="ds-native" type="radio" name="${name}"${flags({ checked: i === selected, disabled: p.state === "disabled" })}><span ${part(ctx, "ds-radioGroup-ring", state)}><i></i></span><span>${esc(label)}</span></label>`; };
      return `<div ${withVars(ctx.attrs("radioGroup", p), onVars(ctx, s.onColor))} role="radiogroup" aria-label="${esc(p.accessibilityLabel)}">${p.options.map(option).join("")}</div>`;
    },
  });

  /* ---------- Segmented Control, Chips ---------- */
  /** README, "`maxLines` cuts words": how small a label gets before it is cut. */
  const SHRINK = 0.8;
  /** The thumb goes from the segment that was chosen to the one that is. It is there only while it moves; at rest the segment draws it. */
  function slide(el) {
    const chosen = () => el.querySelector(".ds-segment:has(:checked)");
    let was = chosen();
    el.addEventListener("change", () => {
      const from = was, to = was = chosen();
      if (!from || !to || from === to || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
      const css = getComputedStyle(to), thumb = document.createElement("i");
      thumb.className = "ds-segment-thumb";
      thumb.style.cssText = `background:${css.backgroundColor};box-shadow:${css.boxShadow};border-radius:${css.borderRadius}`;
      el.querySelector(".ds-segment-thumb")?.remove();
      el.prepend(thumb);
      el.setAttribute("data-sliding", "");
      const at = (x) => ({ left: `${x.offsetLeft}px`, top: `${x.offsetTop}px`, width: `${x.offsetWidth}px`, height: `${x.offsetHeight}px` });
      const { transitionDuration: duration, transitionTimingFunction: easing } = getComputedStyle(thumb);
      thumb.animate([at(from), at(to)], { duration: parseFloat(duration) * 1000, easing, fill: "forwards" }).finished.then(() => { if (thumb.isConnected) { thumb.remove(); el.removeAttribute("data-sliding"); } }, () => {});
    });
  }

  define({
    id: "segmentedControl",
    wide: (p) => p.width === "fill",
    settings: [{ key: "thumbFill", with: { indicator: "raised" } }, { key: "overflow", props: { width: "fill", segments: ["Everything", "Needs an answer", "Finished yesterday"].map((label) => ({ label })) } }, { key: "countColor", props: { segments: [{ label: "All", count: 12 }, { label: "Mine", count: 3 }] } }],
    extra: [{ title: "count and unseen", items: [{ label: "", props: { width: "fill", segments: [{ label: "All", count: 12 }, { label: "Saved", count: 3, unseen: true }, { label: "Shared", unseen: true }], unseenLabel: "new" } }] }],
    sample: { segments: [{ label: "Day", glyph: "sun" }, { label: "Week", glyph: "list" }, { label: "Month", glyph: "calendar" }], accessibilityLabel: "Range" },
    compare: [{ width: "fill" }, { content: "icon", state: "selected" }],
    // A segment is { label, glyph, count, unseen, accessibilityLabel }; `unseenLabel` is the word a screen reader hears for the dot.
    // `selected` is an index. The pressed state holds the second segment, which is not selected.
    render(p, ctx) {
      const s = ctx.settings("segmentedControl"), name = uid("segment"), selected = p.selected ?? (p.state === "selected" ? 1 : 0);
      const fill = { raised: s.thumbFill, solid: "solid", outline: "outline", underline: "ghost" }[s.indicator];
      const label = (g) => `<span class="ds-segment-label"${s.overflow === "shrink" ? cutTo(1, SHRINK) : ""}>${esc(g.label)}</span>`;
      const spoken = (g) => g.accessibilityLabel ?? (p.content === "icon" ? g.label : g.count !== undefined || g.unseen ? [g.label, g.count, g.unseen ? p.unseenLabel : undefined].filter((x) => x !== undefined).join(", ") : "");
      const segment = (g, i) => `<label ${ctx.look({ class: "ds-segment", press: true, text: s.text })}${p.state === "pressed" && i === 1 ? ' data-state="pressed"' : ""}><input class="ds-native" type="radio" name="${name}"${spoken(g) ? ` aria-label="${esc(spoken(g))}"` : ""}${flags({ checked: i === selected, disabled: p.state === "disabled" })}>${p.content === "icon" ? ctx.icon(g.glyph) : g.count === undefined && !g.unseen ? label(g) : `<span class="ds-segment-parts">${label(g)}${g.count === undefined ? "" : `<span class="ds-segment-count">${esc(g.count)}</span>`}${g.unseen ? '<i class="ds-segment-unseen"></i>' : ""}</span>`}</label>`;
      // README, Segmented Control, "In dark": the dot is the label's colour where it cannot be seen on the lifted segment.
      const dot = ctx.mode === "dark" && s.indicator === "raised" && s.thumbFill === "raised" && !ctx.reads("accent", 3, ctx.raisedOn("text", 0.12, s.track === "sunken" && "surfaceSunken")) ? ' data-dot="text"' : "";
      return `<div${dot} ${withVars(ctx.attrs("segmentedControl", p), `${onVars(ctx, "primary", fill, s.stroke)};--one:var(--ds-text-${s.text}-line)`)} role="radiogroup" aria-label="${esc(p.accessibilityLabel)}">${p.segments.map(segment).join("")}</div>`;
    },
    attach(el) {
      if (el.dataset.setThumbMotion === "slide" && el.dataset.setIndicator === "raised") slide(el);
      if (el.dataset.setOverflow === "shrink") return keepLines(el);
      const fit = () => { el.removeAttribute("data-stacked"); el.toggleAttribute("data-stacked", el.scrollWidth > el.clientWidth + 1); };
      new ResizeObserver(fit).observe(el);
      fit();
    },
  });

  define({
    id: "chips",
    wide: true,
    sample: { items: [{ label: "Quiet", leadingIcon: "moon" }, { label: "Near water" }, { label: "Garden", leadingIcon: "sun" }, { label: "Workshop" }, { label: "Late" }], accessibilityLabel: "Filters" },
    compare: [{ selection: "multiple", layout: "wrap" }],
    settings: [{ key: "fill" }, { key: "selectedFill" }, { key: "lineColor", with: { fill: "surface" } }, { key: "disabledLook", props: { state: "disabled" } }, { key: "weight" }, { key: "labelColor" }, { key: "selectedStroke", with: { selectedFill: "outline" } }, { key: "heightMini", props: { size: "mini" } }, { key: "leadingGap", values: ["xs", "md", "xl"], props: { leading: true } }, { key: "glyphSize" }, { key: "glyphGap", values: ["xs", "sm", "md"] }, { key: "letterWeight", props: { selection: "none", items: [{ label: "Harbour", leadingLetter: { text: "H", fill: "#D6F0F5", color: "#0B5566" } }] } }, { key: "letterFace", alike: "the round face is the system's on iOS" }],
    extra: [{ title: "a menu, a letter, and one that is on or off", items: [{ label: "", props: { layout: "wrap", selection: "none", accessibilityLabel: "Show", items: [{ label: "All places", leadingIcon: "pin", trailing: "menu" }, { label: "Harbour", leadingLetter: { text: "H", fill: "#D6F0F5", color: "#0B5566" }, trailing: "menu", menuOpen: true, accessibilityLabel: "Place, Harbour" }], selected: [1] } }, { label: "", props: { layout: "wrap", selection: "multiple", accessibilityLabel: "Also show", selected: [0], items: [{ label: "Past ones", leadingIcon: "clock", role: "switch" }] } }] }, { title: "mini, two lines", items: [{ label: "", props: { size: "mini", layout: "wrap", selection: "multiple", items: ["Quiet", "Near water", "Garden", "Workshop", "Late", "With a boat", "Under trees", "For four", "By the station", "Old stones"].map((label, i) => ({ label, ...(i % 3 ? {} : { leadingIcon: "check" }) })) } }] }, { title: "leading", items: [{ label: "scroll", props: { leading: true } }, { label: "wrap", props: { layout: "wrap", leading: true } }] }],
    // `items` are { label, leadingIcon, leadingLetter: { text, fill, color }, trailing: "menu", menuOpen, accessibilityLabel, role: "switch" }, `selected` their indexes. `leading` is HTML that stands before the first chip; `true` draws a sample. The state belongs to the first chip.
    render(p, ctx) {
      const s = ctx.settings("chips"), name = uid("chips"), mini = p.size === "mini";
      const usual = { single: p.state === "selected" ? [0] : [1], multiple: p.state === "selected" ? [0, 1, 2] : [1, 2], none: [] }[p.selection], selected = p.selected ?? usual;
      const chip = (c, i) => {
        const look = chipLook(ctx, { text: mini ? "labelSmall" : s.text }) + (i === 0 && p.state === "pressed" ? ' data-state="pressed"' : "");
        const inside = `${c.leadingDot ? ctx.dot(c.leadingDot) : c.leadingLetter ? `<span class="ds-chip-letter"${/\p{Extended_Pictographic}/u.test(c.leadingLetter.text) ? " data-emoji" : ""} style="background-color:${esc(c.leadingLetter.fill)};color:${esc(c.leadingLetter.color)}" aria-hidden="true">${esc(c.leadingLetter.text)}</span>` : c.leadingIcon ? ctx.icon(c.leadingIcon, mini ? "mini" : "small", "onGlass") : ""}<span class="ds-chip-label">${esc(c.label)}</span>${c.trailing === "menu" ? ctx.icon("chevronDown", mini ? "mini" : "small", "onGlass") : ""}`, off = p.state === "disabled", named = c.accessibilityLabel ? ` aria-label="${esc(c.accessibilityLabel)}"` : "", menu = c.trailing === "menu" ? ` data-menu aria-haspopup="menu" aria-expanded="${Boolean(c.menuOpen)}"` : "";
        if (p.selection === "none") return `<button type="button" ${look}${menu}${named}${p.selected?.includes(i) ? " data-chosen" : ""}${flags({ disabled: off })}>${inside}</button>`;
        return `<label ${look}><input class="ds-native" type="${p.selection === "single" ? "radio" : "checkbox"}" name="${name}"${c.role === "switch" ? ' role="switch"' : ""}${named}${flags({ checked: selected.includes(i), disabled: off })}>${inside}</label>`;
      };
      const group = `role="${p.selection === "single" ? "radiogroup" : "group"}" aria-label="${esc(p.accessibilityLabel)}"`, all = p.items.map(chip).join("");
      if (!p.leading) return `<div ${withVars(ctx.attrs("chips", p), chipOnVars(ctx))} ${group}>${all}</div>`;
      const leading = p.leading === true ? ctx.render("avatar", { size: "small", content: "image", source: "sample:5", accessibilityLabel: "Robin" }) : p.leading;
      return `<div ${withVars(ctx.attrs("chips", p), chipOnVars(ctx))}><div class="ds-chips-leading">${leading}</div><div class="ds-chips-items" ${group}>${all}</div></div>`; // The leading part is not one of the choices.
    },
    attach(el) {
      window.DSLibrary.parts.meet(el);
      if (el.dataset.layout === "scroll" && el.dataset.selection !== "none") window.DSLibrary.parts.holdChosen(el, () => [...el.querySelectorAll(".ds-chip")].filter((x) => x.querySelector(":checked")));
    },
  });

  /* ---------- Slider, Stepper ---------- */
  define({
    id: "slider",
    wide: true,
    sample: { value: 60, range: [0, 100], steps: 5, accessibilityLabel: "Volume" },
    compare: [{}, { kind: "stepped" }],
    settings: [{ key: "thumbSize" }, { key: "trackColor" }, { key: "trackEnds", props: { value: 0 } }, { key: "thumbFill" }, { key: "tick", props: { kind: "stepped" } }, ...["tickPassed", "defaultMark"].map((key) => ({ key, props: { kind: "stepped", defaultStep: 1 }, with: { tick: "dot" } })), { key: "defaultMarkColor", props: { kind: "stepped", defaultStep: 3 }, with: { tick: "dot", defaultMark: "faint" } }, { key: "thumbShadow", with: { thumbFill: "bg" } }, { key: "disabledLook", props: { state: "disabled" } }],
    extra: [{ title: "thumbSize: small, every thumb", items: ["round", "square", "bar"].map((thumb) => ({ label: thumb, props: { kind: "stepped" }, settings: { thumbSize: "small", thumb } })) }],
    // `steps` counts the positions of the stepped kind, both ends included. `stepLabels` has a name for each, for a screen reader, and `defaultStep` counts from 0.
    render(p, ctx) {
      const s = ctx.settings("slider"), [min, max] = p.range, stepped = p.kind === "stepped";
      const step = stepped ? (max - min) / (p.steps - 1) : (max - min) / 100;
      const value = min + Math.round((p.value - min) / step) * step, at = (value - min) / (max - min);
      const ticks = (n) => Array.from({ length: n }, (_, i) => `<i class="ds-slider-tick"${i / (n - 1) <= at + 0.001 ? " data-passed" : ""}${i === p.defaultStep ? " data-default" : ""} style="--ds-at:${+(i / (n - 1)).toFixed(4)}"></i>`).join("");
      const drawing = ctx.draw("slider", p, () => `<span class="ds-slider-default"${s.stroke === "none" ? "" : " data-lined"}><span class="ds-slider-track"><span class="ds-slider-fill"></span></span>${stepped ? ticks(p.steps) : ""}<span class="ds-slider-halo"></span><span class="ds-slider-thumb ds-slider-ring"></span></span>`);
      return `<div ${withVars(ctx.attrs("slider", p), `${onVars(ctx, s.color === "text" ? "neutral" : s.color)}${s.color === "text" ? ";--ds-on-bg:var(--ds-color-text)" : ""}${s.thumbFill === "color" ? "" : `;--face:var(--ds-color-${ctx.mode === "dark" ? "text" : s.thumbFill})`};--ds-at:${+at.toFixed(4)}`)}><input class="ds-slider-native" type="range" min="${min}" max="${max}" step="${step}" value="${value}" aria-label="${esc(p.accessibilityLabel)}"${stepped && p.stepLabels ? ` aria-valuetext="${esc(p.stepLabels[Math.round(at * (p.steps - 1))])}" data-labels="${esc(JSON.stringify(p.stepLabels))}"` : ""}${flags({ disabled: p.state === "disabled" })}>${drawing}</div>`;
    },
    attach(el) {
      const input = el.querySelector("input");
      const names = input.dataset.labels && JSON.parse(input.dataset.labels), ticks = el.querySelectorAll(".ds-slider-default > .ds-slider-tick");
      input.addEventListener("input", () => {
        const at = (input.value - input.min) / (input.max - input.min);
        el.style.setProperty("--ds-at", at);
        ticks.forEach((tick, i) => tick.toggleAttribute("data-passed", i / (ticks.length - 1) <= at + 0.001));
        if (names) input.ariaValueText = names[Math.round(at * (names.length - 1))];
      });
    },
  });

  define({
    id: "stepper",
    sample: { value: 2, range: [1, 9], accessibilityLabel: "Guests" },
    compare: [{}, { state: "atMinimum" }],
    render(p, ctx) {
      const s = ctx.settings("stepper"), [min, max] = p.range, off = p.state === "disabled";
      const value = p.state === "atMinimum" ? min : p.state === "atMaximum" ? max : p.value;
      const button = (glyph, label, by, end) => `<button type="button" ${ctx.look({ class: "ds-stepper-button", press: true })} data-by="${by}" aria-label="${label}"${end && !off ? ' aria-disabled="true"' : ""}${flags({ disabled: off || end })}>${ctx.icon(glyph)}</button>`;
      return `<div ${ctx.attrs("stepper", p, { fill: s.fill, stroke: s.stroke, radius: s.radius })} role="group" aria-label="${esc(p.accessibilityLabel)}" data-min="${min}" data-max="${max}">${button("minus", "Decrease", -1, value <= min)}<output data-ds-text="bodyStrong">${value}</output>${button("plus", "Increase", 1, value >= max)}</div>`;
    },
    attach(el) {
      const output = el.querySelector("output"), buttons = [...el.querySelectorAll("button")];
      el.addEventListener("click", (e) => {
        const by = Number(e.target.closest("button")?.dataset.by);
        if (!by) return;
        const value = Math.max(+el.dataset.min, Math.min(+el.dataset.max, Number(output.textContent) + by));
        const focused = document.activeElement;
        this.keep.write(el, value);
        // A disabled button cannot keep focus, so the other one takes it.
        if (focused.disabled && el.contains(focused)) buttons.find((b) => !b.disabled)?.focus();
      });
    },
    keep: {
      read: (el) => Number(el.querySelector("output").textContent),
      write(el, value) {
        el.querySelector("output").textContent = value;
        if (el.dataset.state === "disabled") return;
        for (const b of el.querySelectorAll("button")) {
          b.disabled = value === Number(b.dataset.by < 0 ? el.dataset.min : el.dataset.max);
          if (b.disabled) b.setAttribute("aria-disabled", "true"); else b.removeAttribute("aria-disabled");
        }
      },
    },
  });

  /* ---------- Input Chips ---------- */
  const NAME = "\uE000"; // Holds the place of a name in the chip that new ones are made from.
  define({
    id: "inputChips",
    wide: true,
    sample: { tokens: ["Alma", "Mika"], placeholder: "Add a friend", accessibilityLabel: "Friends", removeLabel: (name) => `Remove ${name}` },
    compare: [{ state: "empty" }, { state: "filled" }],
    settings: [{ key: "fill", props: { state: "filled" } }],
    extra: [{ title: "tokens", items: [{ label: "several lines", props: { state: "filled", tokens: ["Alma", "Mika", "Jo", "Everyone from the Thursday walk", "Robin"] } }, { label: "with an icon", props: { state: "filled", tokens: [{ label: "Harbour", leadingIcon: "pin" }, { label: "Old town", leadingIcon: "pin" }], placeholder: "Add a place" } }] }],
    // `tokens` are names or { label, leadingIcon }. `removeLabel` is what a chip's close button says. A `ds-tokens` event tells the names after every change.
    render(p, ctx) {
      const s = ctx.settings("inputChips"), field = ctx.settings("textInput"), off = p.state === "disabled", fill = s.fill === "ghost" ? "tonal" : s.fill; // Chips' own `ghost` has no shape to close.
      const token = ({ label, leadingIcon }) => `<span role="listitem" ${ctx.look({ class: "ds-token", fill, stroke: s.stroke, radius: s.radius, text: s.text })}>${leadingIcon ? ctx.icon(leadingIcon, "small") : ""}<span class="ds-token-name">${esc(label)}</span><button type="button" ${ctx.look({ class: "ds-token-remove", press: true })} aria-label="${esc(p.removeLabel(label))}"${flags({ disabled: off })}>${ctx.icon("close", "small")}</button></span>`;
      const tokens = (p.state === "empty" ? [] : p.tokens).map((t) => (typeof t === "string" ? { label: t } : t));
      return `<div ${withVars(ctx.attrs("inputChips", p, { class: "ds-field" }), inputVars("textInput"))} data-set-field="${field.field}" data-set-line-color="${field.lineColor}" data-set-placeholder-color="${field.placeholderColor}"><span class="ds-inputChips-list" role="list" aria-label="${esc(p.accessibilityLabel)}">${tokens.map(token).join("")}</span><input class="ds-field-control" data-ds-text="${field.text}" type="text" enterkeyhint="done" value="${esc(p.value ?? "")}" placeholder="${esc(p.placeholder)}" aria-label="${esc(p.accessibilityLabel)}" autocomplete="off"${p.state === "error" ? ' aria-invalid="true"' : ""}${flags({ disabled: off })}><template>${token({ label: NAME })}</template></div>`;
    },
    attach(el) {
      attachField(el);
      const list = el.querySelector(".ds-inputChips-list"), input = el.querySelector(".ds-field-control"), blank = el.querySelector("template");
      const names = () => [...list.querySelectorAll(".ds-token-name")].map((x) => x.textContent), closes = () => [...list.querySelectorAll(".ds-token-remove")];
      const tell = () => el.dispatchEvent(new CustomEvent("ds-tokens", { bubbles: true, detail: names() }));
      const make = (name) => { const t = document.createElement("template"); t.innerHTML = blank.innerHTML.replaceAll(NAME, esc(name)); return t.content.firstElementChild; };
      const add = (typed) => {
        const found = typed.split(",").map((x) => x.trim()).filter((x, i, all) => x && all.indexOf(x) === i && !names().some((n) => n.toLowerCase() === x.toLowerCase()));
        list.append(...found.map(make));
        input.value = "";
        if (found.length) tell();
      };
      const remove = (button) => { const all = closes(), next = all[all.indexOf(button) + 1] ?? input; button.closest(".ds-token").remove(); next.focus(); tell(); };
      window.DSLibrary.parts.meet(el);
      input.addEventListener("keydown", (e) => {
        if (e.isComposing) return;
        const back = getComputedStyle(el).direction === "rtl" ? "ArrowRight" : "ArrowLeft", atStart = input.selectionStart === 0 && input.selectionEnd === 0;
        if (e.key === "Enter" && input.value.trim()) { e.preventDefault(); add(input.value); }
        else if (atStart && (e.key === "Backspace" || e.key === back)) { const last = closes().at(-1); if (last) { e.preventDefault(); last.focus(); } }
      });
      input.addEventListener("input", () => { if (input.value.includes(",")) add(input.value); });
      input.addEventListener("blur", () => { if (input.value.trim() && el.isConnected) add(input.value); });
      list.addEventListener("keydown", (e) => {
        const all = closes(), at = all.indexOf(e.target), flip = getComputedStyle(el).direction === "rtl" ? -1 : 1, by = { ArrowRight: flip, ArrowLeft: -flip }[e.key];
        if (at < 0) return;
        if (e.key === "Backspace" || e.key === "Delete") { e.preventDefault(); remove(e.target); }
        else if (by) { e.preventDefault(); (all[at + by] ?? (by > 0 ? input : e.target)).focus(); }
        else if (e.key.length === 1 && e.key !== " " && !e.ctrlKey && !e.metaKey && !e.altKey) input.focus(); // What is typed goes into the field.
      });
      list.addEventListener("click", (e) => { const button = e.target.closest(".ds-token-remove"); if (button) remove(button); });
      el.tokens = { read: names, write: (all) => { if (all.join() !== names().join()) list.replaceChildren(...all.map((name) => [...list.children].find((x) => x.querySelector(".ds-token-name").textContent === name) ?? make(name))); } };
    },
    keep: { read: (el) => el.tokens?.read(), write: (el, all) => { if (all) el.tokens?.write(all); } },
  });

  /* ---------- Code Input ---------- */
  const DOT = "•";
  define({
    id: "codeInput",
    sample: { state: "filled", value: "246813", accessibilityLabel: "Code" },
    wide: true,
    compare: [{ state: "filled" }, { state: "empty", length: "four" }],
    settings: [{ key: "field", props: { value: "246", kind: "secure" } }, { key: "dotColor", props: { value: "246", kind: "secure" }, with: { field: "dots" } }, { key: "split" }, { key: "gap", values: ["xs", "sm", "md"] }],
    extra: [{ title: "partly filled", items: [{ label: "focused, three of six", props: { state: "focused", value: "246" } }] }],
    // One field for the browser, a screen reader, a pasted code and one sent by message; the cells only draw it. `ds-complete` tells the code when a person fills the last cell.
    render(p, ctx) {
      const s = ctx.settings("codeInput"), n = { four: 4, six: 6 }[p.length], value = p.state === "empty" ? "" : String(p.value).slice(0, n), off = p.state === "disabled";
      const cells = Array.from({ length: n }, (_, i) => `<span class="ds-field ds-codeInput-cell" data-set-field="${s.field}"${i === n / 2 ? " data-middle" : ""}${p.state === "error" ? ' data-state="error"' : p.state === "focused" && i === Math.min(value.length, n - 1) ? ' data-state="focused"' : ""} data-ds-text="${s.text}">${value[i] ? (p.kind === "secure" ? DOT : esc(value[i])) : ""}</span>`).join("");
      return `<div ${withVars(ctx.attrs("codeInput", p), `${fieldVars("codeInput")};--ds-field-focus:var(--ds-codeInput-focusStroke)`)}><input class="ds-codeInput-native" type="${p.kind === "secure" ? "password" : "text"}" inputmode="numeric" autocomplete="one-time-code" maxlength="${n}" value="${esc(value)}" aria-label="${esc(p.accessibilityLabel)}"${p.state === "error" ? ' aria-invalid="true"' : ""}${flags({ disabled: off })}><span class="ds-codeInput-cells" aria-hidden="true" dir="ltr">${cells}</span></div>`;
    },
    attach(el) {
      const input = el.querySelector("input"), cells = [...el.querySelectorAll(".ds-codeInput-cell")];
      const draw = () => {
        const here = document.activeElement === input ? Math.min(input.value.length, cells.length - 1) : -1;
        cells.forEach((c, i) => {
          const char = input.value[i] ?? "";
          c.textContent = char && el.dataset.kind === "secure" ? DOT : char;
          c.toggleAttribute("data-caret", i === here && !char);
          if (el.dataset.state === "error") c.dataset.state = "error"; else if (i === here) c.dataset.state = "focused"; else delete c.dataset.state;
        });
      };
      input.addEventListener("input", (e) => {
        input.value = input.value.replace(/\D/g, "");
        if (el.dataset.state !== "disabled") { el.dataset.state = input.value ? "filled" : "empty"; input.removeAttribute("aria-invalid"); }
        draw();
        if (e.isTrusted && input.value.length === cells.length) el.dispatchEvent(new CustomEvent("ds-complete", { bubbles: true, detail: input.value }));
      });
      // The next digit always goes at the end, wherever the tap was.
      const toEnd = () => input.setSelectionRange(input.value.length, input.value.length);
      for (const type of ["focus", "click", "keyup"]) input.addEventListener(type, () => { toEnd(); draw(); });
      input.addEventListener("blur", draw);
      el.fail = () => { el.dataset.state = "error"; input.setAttribute("aria-invalid", "true"); draw(); };
    },
  });

  /* ---------- Picker ---------- */
  /** How many rows a wheel shows where `fit` of them have room, or "all" for a list. */
  const wheelRows = (fit, several) => (fit >= 5 ? 5 : fit >= 3 ? 3 : several ? 1 : "all");
  window.DSLibrary.wheelRows = wheelRows;
  const PACES = [{ label: "Easy", detail: "Plenty of stops" }, { label: "Steady", detail: "About four kilometres an hour" }, { label: "Brisk", detail: "Few stops" }];
  const LENGTHS = ["30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day"].map((label) => ({ label }));
  define({
    id: "picker",
    wide: true,
    sample: { accessibilityLabel: "Pace" },
    compare: [{}, { kind: "wheel" }],
    settings: [{ key: "selection" }, { key: "selection", note: "wheel", props: { kind: "wheel" } }, { key: "container" }, { key: "separator" }, { key: "fill", with: { container: "card" } }, { key: "separatorColor", with: { separator: "divider" } }],
    extra: [
      { title: "sections, with leading content", items: [{ label: "", make: (ctx) => ({ sections: [["Used before", [["AL", "Alma"], ["MK", "Mika"]]], ["Everyone", [["JO", "Jo"], ["RO", "Robin"]]]].map(([title, people]) => ({ title, options: people.map(([initials, label]) => ({ label, leading: ctx.render("avatar", { initials, accessibilityLabel: "" }) })) })) }) }] },
      { title: "one option disabled", items: [{ label: "", props: { options: [...PACES.slice(0, 2), { ...PACES[2], disabled: true }] } }] },
    ],
    // `options` are { label, detail, leading, disabled }, `leading` HTML that only shows something; `sections` are { title, options }. `value` is an index over all of them, -1 for none.
    render(p, ctx) {
      const s = ctx.settings("picker"), wheel = p.kind === "wheel", name = uid("picker"), off = p.state === "disabled";
      const sections = p.sections ?? [{ options: p.options ?? (wheel ? LENGTHS : PACES) }], all = sections.flatMap((x) => x.options), value = p.value ?? (wheel ? Math.min(3, all.length - 1) : ["selected", "pressed"].includes(p.state) ? 0 : 1);
      const outer = (more = "") => ctx.attrs("picker", p) + more;
      if (wheel) {
        const row = (o, i) => `<div role="option" id="${name}-${i}" class="ds-picker-turn" aria-selected="${i === value}"${o.disabled ? ' aria-disabled="true"' : ""}><span>${esc(o.label)}</span></div>`;
        return `<div ${outer()}><span class="ds-picker-band"${p.state === "pressed" ? " data-pressed" : ""}></span><div class="ds-picker-wheel" data-ds-text="${s.titleText}" role="listbox" tabindex="${off ? -1 : 0}" aria-label="${esc(p.accessibilityLabel)}" aria-activedescendant="${name}-${value}">${all.map(row).join("")}</div></div>`;
      }
      let n = -1;
      const row = (o) => {
        const i = ++n, dim = off || o.disabled;
        return `<label ${ctx.look({ class: "ds-picker-row", press: true })}${i === 0 && p.state === "pressed" ? ' data-state="pressed"' : ""}${dim && !off ? ' aria-disabled="true"' : ""}><input class="ds-native" type="radio" name="${name}"${flags({ checked: i === value, disabled: dim })}>${o.leading ? `<span class="ds-picker-leading" aria-hidden="true">${o.leading}</span>` : ""}<span class="ds-picker-words"><span class="ds-picker-text"><span data-ds-text="${s.titleText}">${esc(o.label)}</span>${o.detail ? `<span class="ds-picker-detail" data-ds-text="caption">${esc(o.detail)}</span>` : ""}</span>${s.selection === "check" ? `<span class="ds-picker-check">${ctx.icon("check")}</span>` : ""}</span></label>`;
      };
      const card = s.container === "card" ? ctx.look({ class: "ds-picker-rows", fill: s.fill, ground: true, stroke: ctx.settings("listGroup").stroke, radius: s.radius }) : 'class="ds-picker-rows"';
      const line = s.separator === "divider" ? ctx.render("divider") : "";
      return `<div ${outer(` role="radiogroup" aria-label="${esc(p.accessibilityLabel)}"`)}>${sections.map((x) => `<div class="ds-picker-section"${x.title ? ` role="group" aria-label="${esc(x.title)}"` : ""}>${x.title ? ctx.render("sectionHeader", { title: x.title }) : ""}<div ${card}>${x.options.map(row).join(line)}</div></div>`).join("")}</div>`;
    },
    attach(el) {
      const wheel = el.querySelector(".ds-picker-wheel");
      if (!wheel) return;
      const rows = [...wheel.children], free = (i) => rows[i] && rows[i].ariaDisabled !== "true", still = window.DSLibrary.parts.still;
      let at = rows.findIndex((x) => x.ariaSelected === "true"), wait, typed = "", typing;
      /** `quiet` when it is put back after a repaint, which is no choice of anyone. */
      const mark = (i, quiet) => { if (i === at && rows[i].ariaSelected === "true") return; at = i; rows.forEach((x, n) => { x.ariaSelected = String(n === i); }); wheel.setAttribute("aria-activedescendant", rows[i].id); if (!quiet) el.dispatchEvent(new CustomEvent("ds-pick", { bubbles: true, detail: i })); };
      const flat = () => el.dataset.rows === "all";
      const go = (i, how = still() ? "instant" : "smooth") => !flat() && wheel.scrollTo({ top: i * rows[0].offsetHeight, behavior: how });
      const pick = (i, how) => { if (free(i)) { mark(i); go(i, how); } };
      /** The nearest option that can be chosen, looking on in the direction of `by` first. */
      const next = (i, by) => { for (let n = i; rows[n]; n += by) if (free(n)) return n; return at; };
      wheel.addEventListener("scroll", () => { clearTimeout(wait); wait = setTimeout(() => { const i = Math.max(0, Math.min(rows.length - 1, Math.round(wheel.scrollTop / rows[0].offsetHeight))); if (free(i)) mark(i); else { const n = next(i, i >= at ? 1 : -1); mark(n); go(n); } }, 80); }, { passive: true });
      wheel.addEventListener("click", (e) => { const i = rows.indexOf(e.target.closest("[role=option]")); if (i >= 0) pick(i); });
      wheel.addEventListener("keydown", (e) => {
        const to = { ArrowDown: () => next(at + 1, 1), ArrowUp: () => next(at - 1, -1), PageDown: () => next(Math.min(rows.length - 1, at + 3), -1), PageUp: () => next(Math.max(0, at - 3), 1), Home: () => next(0, 1), End: () => next(rows.length - 1, -1) }[e.key];
        if (to) { e.preventDefault(); pick(to(), "instant"); seen(); return; }
        if (e.key.length !== 1 || e.metaKey || e.ctrlKey) return;
        clearTimeout(typing);
        typing = setTimeout(() => { typed = ""; }, 700);
        typed += e.key.toLowerCase();
        const found = rows.findIndex((x, i) => free(i) && x.textContent.trim().toLowerCase().startsWith(typed));
        if (found >= 0) { e.preventDefault(); pick(found, "instant"); seen(); }
      });
      const seen = () => { if (flat()) rows[at].scrollIntoView({ block: "nearest", behavior: "instant" }); };
      /** What the wheel scrolls away in. On a page that is the window. */
      const room = (() => { for (let x = el.parentElement; x && x !== document.body; x = x.parentElement) if (/auto|scroll/.test(getComputedStyle(x).overflowY)) return x; })();
      const several = el.closest(".ds-date-time, .ds-date-wheels"); // Wheels side by side stay wheels, down to one row.
      /** Measured with all five rows, as what is round the wheel may be only as tall as its content. */
      const fit = () => {
        const row = rows[0].offsetHeight, was = room?.scrollTop;
        if (!row) return;
        el.style.removeProperty("--rows");
        delete el.dataset.rows;
        const n = wheelRows((room ? room.clientHeight : innerHeight) / row, several);
        if (n !== 5) el.dataset.rows = n;
        if (n < 5) el.style.setProperty("--rows", n);
        if (room) room.scrollTop = was;
      };
      // Rows change height with the text, and a wheel in a closed overlay has none.
      const sizes = new ResizeObserver(() => { clearTimeout(wait); fit(); go(at, "instant"); });
      for (const x of [rows[0], room ?? document.documentElement]) sizes.observe(x);
      el.turn = { read: () => at, write: (i) => { if (rows[i]) { mark(i, true); go(i, "instant"); } } };
    },
    keep: { read: (el) => el.turn?.read(), write: (el, i) => { if (i !== undefined) el.turn?.write(i); } },
  });

  /* ---------- Date and Time Picker ---------- */
  // Days are "2025-06-14" and times "09:30", without a time zone, so a day is the same day everywhere.
  const dayOf = (iso) => new Date(`${iso}T00:00:00Z`), isoOf = (date) => date.toISOString().slice(0, 10), shift = (iso, days) => { const d = dayOf(iso); d.setUTCDate(d.getUTCDate() + days); return isoOf(d); };
  /** The same day `by` months on, or the last one of a shorter month. */
  const shiftMonth = (iso, by) => { const d = dayOf(iso), day = d.getUTCDate(); d.setUTCDate(1); d.setUTCMonth(d.getUTCMonth() + by); const last = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate(); d.setUTCDate(Math.min(day, last)); return isoOf(d); };
  const written = (locale, options, iso) => new Intl.DateTimeFormat(locale, { calendar: "gregory", ...options, timeZone: "UTC" }).format(dayOf(iso)); // The month is a Gregorian one, also where the locale has another calendar.
  /** The first day of the week, from 1 for Monday to 7 for Sunday. */
  const firstDay = (locale) => { const l = new Intl.Locale(locale); return (l.getWeekInfo?.() ?? l.weekInfo ?? { firstDay: 1 }).firstDay; };
  const half = (locale) => /^h1[12]$/.test(new Intl.DateTimeFormat(locale, { hour: "numeric" }).resolvedOptions().hourCycle);
  const WEEKS = 6;
  /** Whether a day can be chosen, and what it is in `st`: { kind, value, end, month, min, max, today, locale, focus, off }. */
  const allowed = (st, iso) => (!st.min || iso >= st.min) && (!st.max || iso <= st.max);
  function monthRows(st, look) {
    const first = `${st.month.slice(0, 7)}-01`, lead = (dayOf(first).getUTCDay() + 7 - (firstDay(st.locale) % 7)) % 7, from = shift(first, -lead), digits = new Intl.NumberFormat(st.locale, { useGrouping: false });
    const names = Array.from({ length: 7 }, (_, i) => shift(from, i)).map((d) => `<span role="columnheader" aria-label="${esc(written(st.locale, { weekday: "long" }, d))}">${esc(written(st.locale, { weekday: "narrow" }, d))}</span>`).join("");
    const day = (iso) => {
      if (iso.slice(0, 7) !== first.slice(0, 7)) return '<span role="gridcell"></span>';
      const range = st.kind === "range" && st.end && iso >= st.value && iso <= st.end ? (st.value === st.end ? "" : iso === st.value ? "start" : iso === st.end ? "end" : "in") : "", chosen = iso === st.value || iso === st.end;
      return `<button type="button" role="gridcell" ${look} data-day="${iso}" tabindex="${iso === st.focus && !st.off ? 0 : -1}" aria-label="${esc(written(st.locale, { weekday: "long", day: "numeric", month: "long", year: "numeric" }, iso))}" aria-selected="${chosen || !!range}"${iso === st.today ? ' aria-current="date"' : ""}${allowed(st, iso) ? "" : ' aria-disabled="true"'}${range ? ` data-range="${range}"` : ""}${chosen ? " data-chosen" : ""}><span>${digits.format(+iso.slice(8))}</span></button>`;
    };
    return `<div role="row" class="ds-date-names" data-ds-text="labelSmall">${names}</div>` + Array.from({ length: WEEKS }, (_, w) => `<div role="row">${Array.from({ length: 7 }, (_, i) => day(shift(from, w * 7 + i))).join("")}</div>`).join("");
  }
  const monthTitle = (st) => written(st.locale, { month: "long", year: "numeric" }, st.month);
  /** Where keyboard focus starts: on the chosen day, or today, or the first day that can be chosen in the month. */
  const focusDay = (st) => { const inside = (d) => d && d.slice(0, 7) === st.month.slice(0, 7) && allowed(st, d); if (inside(st.focus)) return st.focus; if (inside(st.value)) return st.value; if (inside(st.today)) return st.today; for (let d = `${st.month.slice(0, 7)}-01`; d.slice(0, 7) === st.month.slice(0, 7); d = shift(d, 1)) if (allowed(st, d)) return d; return `${st.month.slice(0, 7)}-01`; };
  const HOURS = { morning: "AM", evening: "PM" };
  /** The years to choose from: those between `min` and `max`, or without them a hundred back and fifty on, and always the one of the value. */
  const yearsOf = (p) => { const of = (iso) => +iso.slice(0, 4), now = of(p.today ?? p.value), value = of(p.value ?? p.today), first = Math.min(value, p.min ? of(p.min) : now - 100), last = Math.max(value, p.max ? of(p.max) : now + 50); return Array.from({ length: last - first + 1 }, (_, i) => first + i); };
  const yearFirst = (locale) => { const parts = new Intl.DateTimeFormat(locale, { calendar: "gregory", month: "long", year: "numeric" }).formatToParts().map((x) => x.type); return parts.indexOf("year") < parts.indexOf("month"); };
  define({
    id: "dateTimePicker",
    wide: true,
    sample: { value: "2025-06-14", time: "09:30", today: "2025-06-12", locale: "en-GB", minuteStep: 5, accessibilityLabel: "Day", say: {} },
    compare: [{ kind: "range", end: "2025-06-19" }],
    extra: [
      { title: "min and max", items: [{ label: "", props: { min: "2025-06-10", max: "2025-06-26" } }] },
      { title: "range, over two months", items: [{ label: "", props: { kind: "range", value: "2025-06-27", end: "2025-07-03" } }] },
      { title: "locale", items: [["en-US", "date"], ["de-DE", "date"], ["en-US", "time"]].map(([locale, kind]) => ({ label: `${locale}, ${kind}`, props: { locale, kind } })) },
    ],
    settings: [...["selection", "color", "today"].map((key) => ({ key })), { key: "radius", values: ["none", "sm", "full"] }, { key: "rangeFill", props: { kind: "range", end: "2025-06-19" } }],
    // `value` and `end` are days, `time` a time, `min` and `max` the days between which one can be chosen. `say` holds the words for the
    // buttons and wheels. A choice sends `ds-change` with { value, end, time }.
    render(p, ctx) {
      const s = ctx.settings("dateTimePicker"), say = { previous: "Previous month", next: "Next month", month: "Month", year: "Year", hours: "Hours", minutes: "Minutes", half: "Morning or afternoon", ...p.say }, off = p.state === "disabled";
      const end = p.kind === "range" ? p.end ?? shift(p.value, 5) : undefined, st = { kind: p.kind, value: p.value, end, month: p.value ?? p.today, min: p.min, max: p.max, today: p.today, locale: p.locale, off };
      st.focus = focusDay(st);
      const look = ctx.look({ class: "ds-date-day", press: true }), arrow = (glyph, accessibilityLabel, by) => `<span data-by="${by}">${ctx.render("iconButton", { emphasis: "tertiary", size: "compact", glyph, accessibilityLabel, state: off ? "disabled" : "enabled" })}</span>`;
      const [hour, minute] = p.time.split(":").map(Number), twelve = half(p.locale), two = (n) => String(n).padStart(2, "0");
      const wheel = (part, accessibilityLabel, labels, value) => `<div data-part="${part}">${ctx.render("picker", { kind: "wheel", accessibilityLabel, value, options: labels.map((label) => ({ label })), state: off ? "disabled" : "enabled" })}</div>`;
      const years = yearsOf(p), choices = [
        wheel("month", say.month, Array.from({ length: 12 }, (_, i) => written(p.locale, { month: "long" }, `2025-${two(i + 1)}-01`)), +st.month.slice(5, 7) - 1),
        wheel("year", say.year, years.map((year) => written(p.locale, { year: "numeric" }, `${String(year).padStart(4, "0")}-01-01`)), years.indexOf(+st.month.slice(0, 4))),
      ];
      const title = `<button type="button" ${ctx.look({ class: "ds-date-choose", text: s.titleText, press: true })} aria-expanded="false"${flags({ disabled: off })}><span class="ds-date-title">${esc(monthTitle(st))}</span><span class="ds-date-chevron">${ctx.icon("chevronDown", "small")}</span></button>`;
      const calendar = p.kind === "time" ? "" : `<div class="ds-date-calendar"><div class="ds-date-head">${title}<span class="ds-date-said" aria-live="polite"></span>${arrow("chevronLeft", say.previous, -1)}${arrow("chevronRight", say.next, 1)}</div>`
        + `<div class="ds-date-body"><div class="ds-date-grid" role="grid" aria-label="${esc(p.accessibilityLabel)}"${p.kind === "range" ? ' aria-multiselectable="true"' : ""} data-ds-text="body">${monthRows(st, look)}</div>`
        + `<template><div class="ds-date-wheels">${(yearFirst(p.locale) ? choices.reverse() : choices).join("")}</div></template></div></div>`;
      const steps = Array.from({ length: Math.floor(60 / p.minuteStep) }, (_, i) => two(i * p.minuteStep));
      const time = ["time", "dateTime"].includes(p.kind) ? `<div class="ds-date-time" dir="ltr">${wheel("hour", say.hours, Array.from({ length: twelve ? 12 : 24 }, (_, i) => (twelve ? String(i || 12) : two(i))), twelve ? hour % 12 : hour)}${wheel("minute", say.minutes, steps, Math.min(steps.length - 1, Math.round(minute / p.minuteStep)))}${twelve ? wheel("half", say.half, [HOURS.morning, HOURS.evening], hour < 12 ? 0 : 1) : ""}</div>` : "";
      return `<div ${ctx.attrs("dateTimePicker", p)}${ctx.primaryInk(ctx.settings("dateTimePicker").color, 4.5, undefined, { neutral: true })} data-now="${esc(JSON.stringify({ ...st, step: p.minuteStep, look, firstYear: yearsOf(p)[0] }))}">${calendar}${time}</div>`;
    },
    attach(el) {
      const st = JSON.parse(el.dataset.now), grid = el.querySelector(".ds-date-grid"), title = el.querySelector(".ds-date-title"), said = el.querySelector(".ds-date-said"), opener = el.querySelector(".ds-date-choose");
      let wheels;
      const time = () => {
        const at = (part) => el.querySelector(`[data-part="${part}"] > .ds-picker`)?.turn?.read() ?? 0, late = el.querySelector('[data-part="half"]') ? at("half") * 12 : 0;
        return el.querySelector(".ds-date-time") ? `${String(at("hour") + late).padStart(2, "0")}:${String(at("minute") * st.step).padStart(2, "0")}` : undefined;
      };
      const changed = () => el.dispatchEvent(new CustomEvent("ds-change", { bubbles: true, detail: { value: st.value, end: st.end, time: time() } }));
      el.addEventListener("ds-pick", (e) => { e.stopPropagation(); changed(); });
      if (!grid) return;
      /** The numbers grow with the text until the widest one, with `xs` at both sides, fills its column. */
      const fit = () => {
        const day = grid.querySelector("[data-day]"), cell = day?.clientWidth;
        if (!cell) return;
        grid.style.removeProperty("--fit");
        const words = document.createRange(), scale = day.getBoundingClientRect().width / day.offsetWidth || 1, most = Math.max(...[...grid.querySelectorAll("[data-day] > span")].map((x) => { words.selectNodeContents(x); return words.getBoundingClientRect().width / scale; }));
        const room = cell - 2 * parseFloat(getComputedStyle(grid).getPropertyValue("--ds-space-xs"));
        if (most > room) grid.style.setProperty("--fit", (room / most).toFixed(4));
      };
      const paint = (refocus) => {
        st.focus = focusDay(st);
        grid.innerHTML = monthRows(st, st.look);
        fit();
        if (title.textContent !== monthTitle(st)) { title.textContent = monthTitle(st); if (!wheels) said.textContent = monthTitle(st); }
        const first = `${st.month.slice(0, 7)}-01`, edge = { "-1": st.min && shift(first, -1) < st.min, 1: st.max && shiftMonth(first, 1) > st.max };
        for (const by of [-1, 1]) { const b = el.querySelector(`[data-by="${by}"] > button`); if (!st.off) { if (edge[by] && b === document.activeElement) opener.focus(); b.toggleAttribute("disabled", !!edge[by]); if (edge[by]) b.ariaDisabled = "true"; else b.removeAttribute("aria-disabled"); } }
        if (refocus) grid.querySelector('[tabindex="0"]')?.focus();
      };
      const go = (iso) => { st.focus = st.min && iso < st.min ? st.min : st.max && iso > st.max ? st.max : iso; st.month = st.focus; paint(true); };
      const choose = (iso) => {
        if (!allowed(st, iso)) return;
        if (st.kind !== "range") st.value = iso;
        else if (!st.value || st.end || iso < st.value) { st.value = iso; st.end = undefined; } else st.end = iso;
        st.focus = iso;
        paint(true);
        changed();
      };
      const month = () => +st.month.slice(5, 7) - 1, year = () => +st.month.slice(0, 4), turn = (part, i) => wheels.querySelector(`[data-part="${part}"] > .ds-picker`).turn.write(i);
      /** The month's name shows two wheels in place of the days, to go to any month at once. They change what is shown and not the value. */
      const choosing = (on) => {
        if (on === !!wheels || st.off) return;
        opener.ariaExpanded = String(on);
        grid.inert = on;
        el.toggleAttribute("data-choosing", on);
        if (!on) { wheels.remove(); wheels = undefined; return; }
        wheels = el.querySelector(".ds-date-body > template").content.firstElementChild.cloneNode(true);
        grid.after(wheels);
        wheels.querySelectorAll(".ds-picker").forEach((x) => window.DSLibrary.components.get("picker").attach(x));
        const show = () => { turn("month", month()); turn("year", year() - st.firstYear); };
        show();
        wheels.addEventListener("ds-pick", (e) => {
          e.stopPropagation();
          const [y, m] = e.target.parentElement.dataset.part === "year" ? [st.firstYear + e.detail, month()] : [year(), e.detail];
          const first = `${String(y).padStart(4, "0")}-${String(m + 1).padStart(2, "0")}-01`, held = st.min && first.slice(0, 7) < st.min.slice(0, 7) ? st.min : st.max && first > st.max ? st.max : first;
          st.month = held;
          st.focus = undefined;
          paint(false);
          if (held !== first) show(); // Nothing to choose there, so the wheels turn back to the nearest month that has something.
        });
      };
      opener.addEventListener("click", () => choosing(!wheels));
      el.querySelector(".ds-date-calendar").addEventListener("keydown", (e) => {
        if (!wheels || !(e.key === "Escape" || (e.key === "Enter" && wheels.contains(e.target)))) return;
        e.preventDefault();
        e.stopPropagation();
        choosing(false);
        if (e.key === "Enter") grid.querySelector('[tabindex="0"]')?.focus(); else opener.focus();
      });
      paint(false);
      new ResizeObserver(fit).observe(grid);
      el.querySelectorAll("[data-by]").forEach((x) => x.addEventListener("click", () => { st.month = shiftMonth(`${st.month.slice(0, 7)}-01`, +x.dataset.by); st.focus = undefined; paint(false); }));
      grid.addEventListener("click", (e) => { const day = e.target.closest("[data-day]"); if (day) choose(day.dataset.day); });
      grid.addEventListener("keydown", (e) => {
        const iso = e.target.closest("[data-day]")?.dataset.day;
        if (!iso || e.metaKey || e.ctrlKey || e.altKey) return;
        const flip = getComputedStyle(grid).direction === "rtl" ? -1 : 1, week = (dayOf(iso).getUTCDay() + 7 - (firstDay(st.locale) % 7)) % 7;
        const to = { ArrowRight: () => shift(iso, flip), ArrowLeft: () => shift(iso, -flip), ArrowDown: () => shift(iso, 7), ArrowUp: () => shift(iso, -7), Home: () => shift(iso, -week), End: () => shift(iso, 6 - week), PageUp: () => shiftMonth(iso, e.shiftKey ? -12 : -1), PageDown: () => shiftMonth(iso, e.shiftKey ? 12 : 1) }[e.key];
        if (!to) return;
        e.preventDefault();
        go(to());
      });
      el.calendar = { read: () => ({ value: st.value, end: st.end, month: st.month, choosing: !!wheels }), write: ({ choosing: open, ...was }) => { choosing(false); Object.assign(st, { end: undefined }, was); st.focus = undefined; paint(false); said.textContent = ""; choosing(!!open); } };
    },
    keep: { first: true, read: (el) => el.calendar?.read(), write: (el, was) => { if (was) el.calendar?.write(was); } },
  });
})();
