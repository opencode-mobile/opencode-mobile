// Primitives. Recipe: ../README.md
(() => {
  const { define, defineGlyph, esc } = window.DSLibrary;

  define({
    id: "text",
    sample: { text: "The quick brown fox" },
    compare: [{ role: "display", text: "Display" }, { role: "title", text: "Title" }, { role: "body", text: "Body text" }, { role: "caption", text: "Caption", tone: "muted" }, { role: "overline", text: "Overline" }],
    render: (p, ctx) => `<span ${ctx.attrs("text", p, { text: p.role })}>${esc(p.text)}</span>`,
  });

  // The two glyphs the specimens show as an app's own. playground.md has their paths, for the native playgrounds.
  defineGlyph("app.scooter", { paths: ["M3 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0", "M16 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0", "M8 17.5h5a5.5 5.5 0 0 1 4.8-5.4", "M13.5 4.5H16l2.2 10.5"], mirror: true, solid: true, filled: [0, 1] });
  defineGlyph("app.compass", { shape: true, paths: ["M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20z", "M16.5 7.5l-3 6l-6 3l3-6z"] });
  const OWN = (props) => ["mini", "small", "medium", "large"].map((size) => ({ label: size, props: { ...props, size } }));

  define({
    id: "icon",
    axes: { tone: { size: "small" }, fill: { size: "small" }, state: { size: "small" } },
    sample: { glyph: "check" },
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", tone: "muted" }],
    extra: [{ title: "fill: solid", items: ["home", "bell", "pin", "lock", "play"].map((glyph) => ({ label: glyph, props: { glyph, size: "large", fill: "solid" } })) }, { title: "a glyph of the app's own", items: [...["small", "medium", "large"].flatMap((size) => ["app.scooter", "settings"].map((glyph) => ({ label: size, props: { glyph, size } }))), { label: "solid, accent", props: { glyph: "app.scooter", size: "large", fill: "solid", tone: "accent" } }, { label: "filled areas", props: { glyph: "app.compass", size: "large" } }, { label: "muted", props: { glyph: "app.compass", size: "large", tone: "muted" } }] }],
    render: (p, ctx) => `<span ${ctx.attrs("icon", p)}>${ctx.icon(p.glyph, p.size, p.fill)}</span>`,
  });

  define({
    id: "surface",
    settings: [{ key: "fill" }, { key: "outset", values: ["none", "sm", "lg"] }, { key: "strokePlace", with: { stroke: "thick" } }, { key: "shadowForm", props: { level: "raised" }, with: { elevation: "mid" } }, { key: "material", props: { level: "raised" } }],
    sample: { content: "Content" },
    compare: [{ level: "base" }, { level: "raised" }, { level: "sunken" }, { level: "inverse" }],
    // `content` is HTML. `pressable` makes the whole surface a button.
    render(p, ctx) {
      const s = ctx.settings("surface"), press = p.pressable || p.state === "pressed";
      const fill = { base: s.fill, raised: "raised", sunken: "sunken", inverse: "inverse" }[p.level];
      const raised = p.level === "raised";
      const look = { fill, stroke: s.stroke, radius: p.corner === "style" ? ctx.corner("surface") : p.corner, elevation: raised ? s.elevation : "none", press, glass: ctx.glass("surface", { fits: raised }) };
      return `<div ${ctx.attrs("surface", p, look)}${p.content ? "" : " data-empty"}${press ? ' role="button" tabindex="0"' : ""}>${p.content}</div>`;
    },
  });

  define({
    id: "divider",
    settings: [{ key: "thickness" }],
    wide: (p) => p.axis !== "vertical",
    compare: [{}],
    render: (p, ctx) => `<div ${ctx.attrs("divider", p)} role="separator" aria-orientation="${p.axis}"></div>`,
  });

  /* Three invented drawings, 4 by 3, in two colourings each, so the samples need no file and no network. shared/design-system/README.md, "Sample pictures".
     A drawing is its parts from back to front over the sky; each part is a path in one of the picture's colours: sky, light, far, near. */
  const DRAWINGS = [
    [["light", "M256 80a34 34 0 1 0 68 0a34 34 0 1 0-68 0z"], ["far", "M0 190 120 80l100 100 60-50 120 100v70H0z"], ["near", "M0 240q100-60 200-10t200-20v90H0z"]],
    [["light", "M250 45a50 50 0 1 0 50 50a40 40 0 1 1-50-50z"], ["far", "M0 205h400v95H0z"], ["near", "M0 270q110-45 230-20t170-40v90H0z"]],
    [["far", "M0 150h70v-50h80v70h60V80h90v60h100v160H0z"], ["near", "M0 220h50v-60h90v90h70v-70h80v40h50v-70h60v150H0z"], ["light", "M70 180h18v18H70zM102 180h18v18h-18zM70 212h18v18H70zM230 200h18v18h-18zM252 232h18v18h-18zM361 172h18v18h-18z"]],
  ];
  const PICTURES = [["#9CC4D9", "#F8DC8C", "#6B9A9A", "#3F6B62"], ["#2B2D5B", "#F2A65A", "#5B4B8A", "#1F1D3D"], ["#F4B183", "#FFF1C1", "#C8553D", "#6B2D2A"], ["#D9D9D6", "#FFFFFF", "#9AA5A8", "#55626A"], ["#F3E9C6", "#F08A4B", "#8FB36B", "#2F6B4F"], ["#101A33", "#E8ECF5", "#24345C", "#0A1022"]];
  /** An address the browser can load: a data URL for `sample:1` to `sample:6`, anything else as it is. */
  function pictureUrl(source) {
    const n = /^sample:([1-6])$/.exec(source)?.[1];
    if (!n) return source;
    const [sky, light, far, near] = PICTURES[n - 1], colour = { light, far, near };
    const parts = DRAWINGS[Math.ceil(n / 2) - 1].map(([role, d]) => `<path fill="${colour[role]}" d="${d}"/>`).join("");
    return `data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" width="400" height="300" viewBox="0 0 400 300"><g${n % 2 ? "" : ' transform="matrix(-1 0 0 1 400 0)"'}><path fill="${sky}" d="M0 0h400v300H0z"/>${parts}</g></svg>`)}`;
  }
  window.DSLibrary.pictureUrl = pictureUrl;

  define({
    id: "image",
    sample: { source: "sample:1", accessibilityLabel: "Hills under a low sun", state: "loaded" },
    compare: [{ ratio: "wide" }, { state: "loading" }, { state: "failed" }],
    extra: [{ title: "ratio, contain", items: ["square", "wide", "tall", "free"].map((ratio) => ({ label: ratio, props: { ratio, fit: "contain" } })) }],
    // `placeholder` is a glyph. A loaded image that is still arriving, or fails, changes state in attach().
    render(p, ctx) {
      const s = ctx.settings("image"), failed = p.state === "failed";
      const mark = (glyph, name = "") => `<span class="ds-image-mark${name}">${ctx.icon(glyph, "large")}</span>`;
      const marks = (failed ? "" : mark(p.placeholder ?? "image")) + (p.state === "loading" ? "" : mark("warning", " ds-image-failed")); // A picture may still fail to arrive.
      const picture = p.state === "loaded" ? `<img src="${esc(pictureUrl(p.source))}" alt="" draggable="false">` : "";
      return `<div ${ctx.attrs("image", p, { fill: "sunken", stroke: s.stroke, radius: s.radius })} role="img" aria-label="${esc(p.accessibilityLabel)}"${p.state === "loading" ? ' aria-busy="true"' : ""}>${marks}${picture}</div>`;
    },
    attach(el) {
      const img = el.querySelector("img");
      if (!img) return;
      const show = (state) => { el.dataset.state = state; el.toggleAttribute("aria-busy", state === "loading"); };
      img.addEventListener("load", () => show("loaded"));
      img.addEventListener("error", () => show("failed"));
      if (!img.complete) show("loading"); else if (!img.naturalWidth) show("failed");
    },
  });

  define({
    id: "avatar",
    axes: { badgePlace: { badge: { kind: "count", count: 3 } } },
    settings: [{ key: "sizeTiny", props: { size: "tiny" } }, { key: "outlineColor", with: { fill: "outline", stroke: "thin" } }],
    sample: { initials: "MO", glyph: "user", source: "sample:1", accessibilityLabel: "Sample person" },
    compare: [{ size: "tiny" }, { size: "small" }, { size: "medium" }, { size: "large" }, { size: "large", content: "icon" }, { size: "large", content: "image" }],
    extra: ["icon", "image"].map((content) => ({ title: `size, ${content}`, items: ["small", "medium", "large", "tiny", "mini", "xl", "xxl"].map((size) => ({ label: size, props: { size, content } })) })).concat({ title: "badge, by kind and place", items: ["top", "bottom"].flatMap((badgePlace) => [["dot", { kind: "dot" }], ["3", { kind: "count", count: 3 }], ["99+", { kind: "count", count: 128 }], ["glyph", { kind: "glyph", glyph: "plus", tone: "accent" }]].map(([label, badge]) => ({ label: `${label}, ${badgePlace}`, props: { size: "large", badge, badgePlace } }))) }, { title: "badge", items: [{ label: "dot", props: { badge: { kind: "dot" } } }, { label: "count", props: { size: "large", badge: { kind: "count", count: 3 } } }, { label: "picture", props: { size: "large", content: "image", badge: { kind: "dot", tone: "accent" } } }] }),
    // `badge` is Badge props. What it means is read after the avatar when it has an `accessibilityLabel`.
    // A picture sits over the initials, so they show while it loads and when it fails.
    render(p, ctx) {
      const s = ctx.settings("avatar");
      const tiny = p.size === "tiny", mini = p.size === "mini", glyphSize = { tiny: "small", xl: "large", xxl: "large" }[p.size] ?? p.size, role = { tiny: "labelSmall", xl: "title", xxl: "display" }[p.size] ?? s.text, initials = tiny ? firstCharacter(p.initials) : p.initials;
      const inside = p.content === "icon" || mini ? ctx.icon(p.content === "icon" ? p.glyph : "user", glyphSize) : `<span dir="auto" ${ctx.look({ text: role })}><span class="ds-avatar-initials" style="--fit:${[0.6, 0.45, 0.36][letters(initials).length - 1] ?? 0.3}">${esc(initials)}</span></span>`;
      const badge = tiny || mini ? undefined : p.badge;
      const picture = p.content === "image" ? `<img src="${esc(pictureUrl(p.source))}" alt="" draggable="false">` : "";
      const avatar = `<span ${ctx.attrs("avatar", p, { fill: s.fill, stroke: s.stroke, radius: s.radius, ...(s.fill === "outline" && s.outlineColor === "faint" ? { line: "border" } : {}) })} role="img" aria-label="${esc([p.accessibilityLabel, badge?.accessibilityLabel].filter(Boolean).join(", "))}">${inside}${picture}</span>`;
      return badge ? `<span class="ds-avatar-badged" data-size="${p.size}" data-place="${p.badgePlace}">${avatar}<span class="ds-corner ds-avatar-badge" aria-hidden="true">${ctx.render("badge", badge)}</span></span>` : avatar;
    },
    attach(el) {
      const img = el.querySelector("img");
      if (!img) return;
      img.addEventListener("error", () => img.remove());
      if (img.complete && !img.naturalWidth) img.remove();
    },
  });

  /** The characters as a person sees them: a letter with its accents, a flag, a joined emoji. */
  const letters = (words) => [...new Intl.Segmenter(undefined, { granularity: "grapheme" }).segment(String(words ?? ""))].map((x) => x.segment);
  const firstCharacter = (words) => letters(words)[0] ?? "";
  /** More avatars than this end in a count of the rest, which takes the last place. */
  const AVATARS = 4;
  define({
    id: "avatarGroup",
    sample: { avatars: ["MO", "TK", "LB"].map((initials, i) => ({ initials, name: ["Mona", "Teo", "Liv"][i] })) },
    compare: [{ size: "small" }, { size: "medium" }, { size: "large" }],
    settings: [{ key: "gap" }, { key: "overlap", values: ["none", "xs", "sm"] }],
    extra: [
      { title: "pictures", items: [{ label: "", props: { avatars: ["sample:1", "sample:5", "sample:6"].map((source) => ({ content: "image", source, initials: "", name: "Sample person" })), accessibilityLabel: "Three sample people" } }] },
      { title: "how many", items: [1, 4, 5, 12].map((n) => ({ label: `${n}`, props: { avatars: Array.from({ length: n }, (_, i) => ({ initials: "MOTKLBAR".slice((i * 2) % 8, (i * 2) % 8 + 2), name: `Person ${i + 1}` })) } })) },
    ],
    // avatars: [{ content, initials, glyph, source, name }].
    render(p, ctx) {
      const over = p.avatars.length > AVATARS, shown = over ? p.avatars.slice(0, AVATARS - 1) : p.avatars, rest = Math.min(99, p.avatars.length - shown.length);
      const avatars = shown.map(({ name, ...a }) => ({ ...a })).concat(over ? [p.size === "tiny" ? { content: "icon", glyph: "more" } : { initials: `+${rest}` }] : []);
      return `<span ${ctx.attrs("avatarGroup", p)}${ctx.settings("avatarGroup").overlap === "none" ? "" : ` data-over="${ctx.settings("avatar").radius === "full" ? "round" : "square"}"`} role="img" aria-label="${esc(p.accessibilityLabel ?? p.avatars.map((a) => a.name).filter(Boolean).join(", "))}">${avatars.map((a) => ctx.render("avatar", { content: "initials", ...a, size: p.size, accessibilityLabel: "" })).join("")}</span>`;
    },
  });

  define({
    id: "skeleton",
    compare: [{ shape: "circle" }, { shape: "line" }, { shape: "block" }],
    // Decorative: the region that loads says so with aria-busy.
    render: (p, ctx) => `<span ${ctx.attrs("skeleton", p)} aria-hidden="true"></span>`,
  });

  define({
    id: "focusRing",
    sample: { on: "button" },
    compare: [{ on: "button" }, { on: "iconButton" }, { on: "surface" }],
    settings: [{ key: "place" }],
    extra: [
      { title: "follows the shape of", items: [{ on: "button" }, { on: "iconButton" }, { on: "link" }, { on: "surface" }].map((props) => ({ label: props.on, props })) },
      { title: "live: press Tab", items: [{ on: "button", with: { label: "First" } }, { on: "button", with: { label: "Second", emphasis: "secondary" } }, { on: "iconButton" }].map((props) => ({ label: "", props: { ...props, live: true } })) },
    ],
    // core/base.css draws the ring on whatever has focus. This shows it: `on` is a component id, `live` leaves it to the keyboard.
    render: (p, ctx) => `<span ${ctx.attrs("focusRing", {})}>${ctx.render(p.on, { ...(p.on === "surface" ? { pressable: true, content: "Pressable surface" } : {}), ...p.with, ...(p.live ? {} : { state: p.state }) })}</span>`,
  });
})();
