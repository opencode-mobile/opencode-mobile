// Inputs and selection. Recipe: ../README.md
// Every control wraps a native input where HTML has one, so typing, arrow keys and checked state need no script.
(() => {
  const { define, resolveFill, esc, icons } = window.DSLibrary;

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
    return `--ds-on-bg:${f.bg};--ds-on-fg:${f.fg};--ds-on-line:${f.line};--ds-on-stroke:var(--ds-stroke-${f.stroke});--ds-on-ink:var(--ds-color-${{ accent: "accentText", neutral: "text" }[tone] ?? tone})`;
  }

  /** Chips' settings as a look and as --ds-on-*. Select's chip shape uses them too. `ghost` and `neutral` have no edge, but keep its room, so choosing a chip moves nothing. */
  const chipLook = (ctx, options) => { const s = ctx.settings("chips"); return ctx.look({ class: `ds-chip ${s.fill === "ghost" ? "ds-chip-ghost" : ""} ${options.class ?? ""}`.trim(), fill: s.fill, stroke: s.stroke, radius: s.radius, press: true, text: options.text }); };
  const chipOnVars = (ctx) => { const s = ctx.settings("chips"); return s.selectedFill === "neutral" ? `${onVars(ctx, "neutral", "sunken", s.stroke)};--ds-on-line:transparent` : onVars(ctx, "accent", s.selectedFill, s.stroke); };

  /* ---------- Fields: Text Input, Text Area, Search Field, Select ---------- */
  const SAMPLES = {
    plain: { value: "Weekend trip", placeholder: "Name this list", icon: "edit", type: "text" },
    secure: { value: "paper-lantern", placeholder: "Password", icon: "lock", type: "password" },
    number: { value: "24", placeholder: "Amount", icon: "card", type: "text", mode: "decimal" },
    email: { value: "hello@example.com", placeholder: "Email address", icon: "mail", type: "email" },
  };
  const fieldVars = (id, extra = "") => ["radius", "stroke", "height"].map((k) => `--ds-field-${k}:var(--ds-${id}-${k})`).join(";") + extra;
  const inputVars = (id) => fieldVars(id, `;--ds-field-focus:var(--ds-${id}-focusStroke);--ds-field-pad:var(--ds-${id}-padX)`);
  /** A disc with the cross cut out of it, so whatever the field is filled with shows through. */
  const clearDisc = () => { const id = uid("cut"); return `<svg class="ds-field-disc" viewBox="0 0 ${icons.viewBox} ${icons.viewBox}" aria-hidden="true"><mask id="${id}"><rect width="100%" height="100%" fill="#fff"/><g class="ds-field-cross" stroke="#000">${icons.glyphs.find((g) => g.id === "close").paths.map((d) => `<path d="${d}"/>`).join("")}</g></mask><circle cx="50%" cy="50%" r="50%" fill="currentColor" mask="url(#${id})"/></svg>`; };
  const clearButton = (ctx, filled = false) => `<button type="button" ${ctx.look({ class: "ds-field-clear", press: true })} aria-label="Clear">${filled ? clearDisc() : ctx.icon("close", "small")}</button>`;
  /** A click on the field's padding or icon lands in the input, and Clear empties it. */
  function attachField(el) {
    const input = el.querySelector(".ds-field-control");
    el.addEventListener("pointerdown", (e) => { if (e.target !== input && !e.target.closest("button")) { e.preventDefault(); input.focus(); } });
    el.querySelector(".ds-field-clear")?.addEventListener("click", () => { input.value = ""; input.dispatchEvent(new Event("input", { bubbles: true })); input.focus(); });
  }

  define({
    id: "textInput",
    wide: true,
    sample: { accessibilityLabel: "Text" },
    compare: [{ state: "empty", adornment: "leadingIcon", kind: "email" }, { state: "filled", adornment: "clear" }, { state: "focused" }, { state: "error", kind: "email", value: "hello@example" }],
    render(p, ctx) {
      const s = ctx.settings("textInput"), kind = SAMPLES[p.kind];
      const value = p.state === "empty" && p.adornment !== "clear" ? "" : p.value ?? kind.value;
      const lead = p.adornment === "leadingIcon" ? ctx.icon(p.leadingIcon ?? kind.icon) : "";
      const trail = p.adornment === "trailingIcon" ? ctx.icon(p.trailingIcon ?? kind.icon) : p.adornment === "clear" ? clearButton(ctx) : "";
      const off = flags({ disabled: p.state === "disabled", readonly: p.state === "readOnly" });
      return `<div ${withVars(ctx.attrs("textInput", p, { class: "ds-field" }), inputVars("textInput"))}>${lead}<input class="ds-field-control" data-ds-text="${s.text}" type="${kind.type}"${kind.mode ? ` inputmode="${kind.mode}"` : ""} value="${esc(value)}" placeholder="${esc(p.placeholder ?? kind.placeholder)}" aria-label="${esc(p.accessibilityLabel)}" autocomplete="off"${p.state === "error" ? ' aria-invalid="true"' : ""}${off}>${trail}</div>`;
    },
    attach: attachField,
  });

  define({
    id: "textArea",
    wide: true,
    sample: { value: "Pack the small tent, two lamps and the blue rope.", placeholder: "Add a note", limit: 120, accessibilityLabel: "Note" },
    extra: [{ title: "growth: auto, long text", items: [{ label: "grows with the content", props: { growth: "auto", state: "filled", limit: 200, value: "Pack the small tent, two lamps and the blue rope.\nCheck the weather the night before.\nLeave by eight and stop for bread on the way." } }] }],
    compare: [{ state: "empty" }, { state: "filled", growth: "auto" }],
    // `limit` draws a live counter. `counter` is fixed text in its place.
    render(p, ctx) {
      const s = ctx.settings("textArea"), value = p.state === "empty" ? "" : p.value;
      const counter = p.counter ?? (p.limit ? `${value.length} / ${p.limit}` : "");
      return `<div ${withVars(ctx.attrs("textArea", p, { class: "ds-field" }), inputVars("textArea"))}><textarea class="ds-field-control" data-ds-text="${s.text}" rows="3" placeholder="${esc(p.placeholder)}" aria-label="${esc(p.accessibilityLabel)}"${p.limit ? ` maxlength="${p.limit}"` : ""}${p.state === "error" ? ' aria-invalid="true"' : ""}${flags({ disabled: p.state === "disabled" })}>${esc(value)}</textarea>${counter ? `<span class="ds-textArea-counter" data-ds-text="caption"${p.counter ? "" : " data-live"}>${esc(counter)}</span>` : ""}</div>`;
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
    wide: true,
    sample: { value: "harbour", placeholder: "Search places", accessibilityLabel: "Search" },
    compare: [{ state: "empty" }, { state: "filled" }],
    settings: [{ key: "field", props: { state: "empty" } }, { key: "field", note: "filled", props: { state: "filled" }, values: ["inverse"] }, { key: "field", note: "focused", props: { state: "focused" }, values: ["inverse"] }, { key: "clear", props: { state: "filled" } }, { key: "clear", note: "quiet", props: { state: "filled", tone: "quiet" }, values: ["filled"] }, { key: "quietHeight", props: { state: "filled", tone: "quiet" }, values: ["controlSm", "controlMd", "controlLg"] }],
    extra: [{ title: "icon: none", items: [{ label: "empty", props: { icon: "none", state: "empty" } }, { label: "quiet, with a value", props: { icon: "none", tone: "quiet", state: "filled" } }] }],
    // The quiet tone is the filled field, whatever the style draws otherwise.
    render: (p, ctx) => `<div ${withVars((p.tone === "quiet" ? ctx.withSettings("searchField", { field: "filled" }) : ctx).attrs("searchField", p, { class: "ds-field" }), fieldVars("searchField") + (p.tone === "quiet" ? ";--ds-field-radius:var(--ds-searchField-quietRadius);--ds-field-height:var(--ds-searchField-quietHeight)" : ""))} role="search">${p.icon === "none" ? "" : ctx.icon("search")}<input class="ds-field-control" data-ds-text="body" type="search" enterkeyhint="search" value="${p.state === "empty" ? "" : esc(p.value)}" placeholder="${esc(p.placeholder)}" aria-label="${esc(p.accessibilityLabel)}" autocomplete="off"${flags({ disabled: p.state === "disabled" })}>${clearButton(ctx, ctx.settings("searchField").clear === "filled")}</div>`,
    attach: attachField,
  });

  define({
    id: "select",
    wide: (p) => p.shape !== "chip",
    sample: { value: "Balcony", placeholder: "Choose a room", options: ["Kitchen", "Balcony", "Studio"], accessibilityLabel: "Room" },
    compare: [{ state: "filled" }, { state: "empty", shape: "chip" }, { state: "filled", shape: "chip" }],
    render(p, ctx) {
      const s = ctx.settings("select"), chips = ctx.settings("chips"), menu = ctx.settings("menu"), chip = p.shape === "chip";
      const id = uid("select"), value = p.state === "empty" || p.state === "error" ? "" : p.value, open = p.state === "open";
      const mark = { chevron: ctx.icon("chevronDown", "small"), caret: '<i class="ds-select-caret"></i>', arrows: `${ctx.icon("chevronUp", "small")}${ctx.icon("chevronDown", "small")}` }[s.indicator];
      const text = chip ? chips.text : s.text;
      const trigger = chip
        ? withVars(chipLook(ctx, { class: "ds-select-trigger" }), chipOnVars(ctx))
        : withVars(ctx.look({ class: "ds-select-trigger ds-field", press: true }), inputVars("select"));
      const items = p.options.map((o, i) => `<div role="option" id="${id}-${i}" aria-selected="${o === value}" data-value="${esc(o)}" ${ctx.look({ class: "ds-menu-item", text: menu.text, press: true })}><span>${esc(o)}</span><span class="ds-menu-check">${ctx.icon("check")}</span></div>`).join("");
      return `<div ${ctx.attrs("select", p)} data-filled="${!!value}"><button type="button" role="combobox" ${trigger} data-set-field="${s.field}" aria-haspopup="listbox" aria-expanded="${open}" aria-controls="${id}" aria-label="${esc(p.accessibilityLabel)}"${p.state === "error" ? ' aria-invalid="true"' : ""}${flags({ disabled: p.state === "disabled" })}><span class="ds-select-value" data-ds-text="${text}">${esc(value || p.placeholder)}</span><span class="ds-select-indicator" aria-hidden="true">${mark}</span></button><div ${ctx.look({ class: "ds-select-menu ds-menu-panel", fill: "raised", stroke: menu.stroke, radius: menu.radius, elevation: menu.elevation })} role="listbox" id="${id}" aria-label="${esc(p.accessibilityLabel)}"${flags({ hidden: !open })}><div class="ds-menu-items" role="presentation">${items}</div></div></div>`;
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
    ] }],
    compare: [{ requirement: "required" }, { state: "error" }, { label: "Note", requirement: "optional", helper: "Shown to everyone.", control: "textArea" }],
    // `input` is HTML. Without it the field draws the library component named by `control`.
    render(p, ctx) {
      const s = ctx.settings("formField"), id = uid("form"), bad = p.state === "error";
      const inputState = { error: "error", disabled: "disabled", enabled: "filled" }[p.state], control = p.control ?? "textInput";
      const input = p.input ?? ctx.render(control, { state: inputState, ...(control === "textInput" ? { kind: "email", ...(bad ? { value: "hello@example" } : {}) } : {}) });
      const mark = p.requirement === "required" ? `<span class="ds-formField-required" aria-hidden="true" data-ds-text="${s.labelText}">*</span>` : p.requirement === "optional" ? `<span class="ds-formField-optional" data-ds-text="${s.helperText}">Optional</span>` : "";
      const note = bad ? `${ctx.icon("error", "small")}<span>${esc(p.error)}</span>` : p.helper ? `<span>${esc(p.helper)}</span>` : "";
      return `<div ${ctx.attrs("formField", p)} data-id="${id}"><div class="ds-formField-head"><label data-ds-text="${s.labelText}">${esc(p.label)}</label>${mark}</div><div class="ds-formField-input">${input}</div>${note ? `<div class="ds-formField-note" id="${id}-note" data-ds-text="${s.helperText}">${note}</div>` : ""}</div>`;
    },
    // Ties the label and the note to whichever control is in the slot.
    attach(el) {
      const control = el.querySelector(".ds-formField-input :is(input, textarea, select, button)"), note = el.querySelector(".ds-formField-note");
      if (!control) return;
      control.id ||= `${el.dataset.id}-input`;
      control.removeAttribute("aria-label");
      el.querySelector("label").htmlFor = control.id;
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
  define({
    id: "segmentedControl",
    wide: (p) => p.width === "fill",
    sample: { segments: [{ label: "Day", glyph: "sun" }, { label: "Week", glyph: "list" }, { label: "Month", glyph: "calendar" }], accessibilityLabel: "Range" },
    compare: [{ width: "fill" }, { content: "icon", state: "selected" }],
    // `selected` is an index. The pressed state holds the second segment, which is not selected.
    render(p, ctx) {
      const s = ctx.settings("segmentedControl"), name = uid("segment"), selected = p.selected ?? (p.state === "selected" ? 1 : 0);
      const fill = { raised: "raised", solid: "solid", outline: "outline", underline: "ghost" }[s.indicator];
      const segment = (g, i) => `<label ${ctx.look({ class: "ds-segment", press: true, text: s.text })}${p.state === "pressed" && i === 1 ? ' data-state="pressed"' : ""}><input class="ds-native" type="radio" name="${name}"${p.content === "icon" ? ` aria-label="${esc(g.label)}"` : ""}${flags({ checked: i === selected, disabled: p.state === "disabled" })}>${p.content === "icon" ? ctx.icon(g.glyph) : `<span>${esc(g.label)}</span>`}</label>`;
      return `<div ${withVars(ctx.attrs("segmentedControl", p), onVars(ctx, "primary", fill, s.stroke))} role="radiogroup" aria-label="${esc(p.accessibilityLabel)}">${p.segments.map(segment).join("")}</div>`;
    },
  });

  define({
    id: "chips",
    wide: true,
    sample: { items: [{ label: "Quiet", leadingIcon: "moon" }, { label: "Near water" }, { label: "Garden", leadingIcon: "sun" }, { label: "Workshop" }, { label: "Late" }], accessibilityLabel: "Filters" },
    compare: [{ selection: "multiple", layout: "wrap" }],
    settings: [{ key: "fill" }, { key: "selectedFill" }, { key: "leadingGap", values: ["xs", "md", "xl"], props: { leading: true } }],
    extra: [{ title: "leading", items: [{ label: "scroll", props: { leading: true } }, { label: "wrap", props: { layout: "wrap", leading: true } }] }],
    // `items` are { label, leadingIcon }, `selected` their indexes. `leading` is HTML that stands before the first chip; `true` draws a sample. The state belongs to the first chip.
    render(p, ctx) {
      const s = ctx.settings("chips"), name = uid("chips");
      const usual = { single: p.state === "selected" ? [0] : [1], multiple: p.state === "selected" ? [0, 1, 2] : [1, 2], none: [] }[p.selection], selected = p.selected ?? usual;
      const chip = (c, i) => {
        const look = chipLook(ctx, { text: s.text }) + (i === 0 && p.state === "pressed" ? ' data-state="pressed"' : "");
        const inside = `${c.leadingIcon ? ctx.icon(c.leadingIcon, "small") : ""}<span>${esc(c.label)}</span>`, off = p.state === "disabled";
        if (p.selection === "none") return `<button type="button" ${look}${flags({ disabled: off })}>${inside}</button>`;
        return `<label ${look}><input class="ds-native" type="${p.selection === "single" ? "radio" : "checkbox"}" name="${name}"${flags({ checked: selected.includes(i), disabled: off })}>${inside}</label>`;
      };
      const group = `role="${p.selection === "single" ? "radiogroup" : "group"}" aria-label="${esc(p.accessibilityLabel)}"`, all = p.items.map(chip).join("");
      if (!p.leading) return `<div ${withVars(ctx.attrs("chips", p), chipOnVars(ctx))} ${group}>${all}</div>`;
      const leading = p.leading === true ? ctx.render("avatar", { size: "small", content: "image", source: "sample:5", accessibilityLabel: "Robin" }) : p.leading;
      return `<div ${withVars(ctx.attrs("chips", p), chipOnVars(ctx))}><div class="ds-chips-leading">${leading}</div><div class="ds-chips-items" ${group}>${all}</div></div>`; // The leading part is not one of the choices.
    },
    attach: (el) => window.DSLibrary.parts.meet(el),
  });

  /* ---------- Slider, Stepper ---------- */
  define({
    id: "slider",
    wide: true,
    sample: { value: 60, range: [0, 100], steps: 5, accessibilityLabel: "Volume" },
    compare: [{}, { kind: "stepped" }],
    settings: [{ key: "thumbSize" }, { key: "trackColor" }],
    extra: [{ title: "thumbSize: small, every thumb", items: ["round", "square", "bar"].map((thumb) => ({ label: thumb, props: { kind: "stepped" }, settings: { thumbSize: "small", thumb } })) }],
    // `steps` counts the positions of the stepped kind, both ends included.
    render(p, ctx) {
      const s = ctx.settings("slider"), [min, max] = p.range, stepped = p.kind === "stepped";
      const step = stepped ? (max - min) / (p.steps - 1) : (max - min) / 100;
      const value = min + Math.round((p.value - min) / step) * step, at = (value - min) / (max - min);
      const ticks = (n) => Array.from({ length: n }, (_, i) => `<i class="ds-slider-tick" style="--ds-at:${+(i / (n - 1)).toFixed(4)}"></i>`).join("");
      const drawing = ctx.draw("slider", p, () => `<span class="ds-slider-default"${s.stroke === "none" ? "" : " data-lined"}><span class="ds-slider-track"><span class="ds-slider-fill"></span></span>${stepped ? ticks(p.steps) : ""}<span class="ds-slider-halo"></span><span class="ds-slider-thumb ds-slider-ring"></span></span>`);
      return `<div ${withVars(ctx.attrs("slider", p), `${onVars(ctx, s.color)};--ds-at:${+at.toFixed(4)}`)}><input class="ds-slider-native" type="range" min="${min}" max="${max}" step="${step}" value="${value}" aria-label="${esc(p.accessibilityLabel)}"${flags({ disabled: p.state === "disabled" })}>${drawing}</div>`;
    },
    attach(el) {
      const input = el.querySelector("input");
      input.addEventListener("input", () => el.style.setProperty("--ds-at", (input.value - input.min) / (input.max - input.min)));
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
})();
