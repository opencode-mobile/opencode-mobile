# Design system library, web renderer

Draws `shared/design-system` in the browser. That folder is the spec; nothing
here copies a value from it. The older gallery next to this folder documents
the current app components and is separate.

| File | Holds |
| --- | --- |
| `core/runtime.js` | `window.DSLibrary`: registry, setting resolution, CSS variables, `ctx` helpers |
| `core/logic.js` | Decisions that need no page: contrast, component search, the groups of screens, the A and B styles of Compare and their steps |
| `core/numbers.js` | Finds the numbers in a text, and keeps each on one line at large text |
| `core/markdown.js` | Reads the Markdown of `shared/markdown-core` into the same blocks, for the gallery and for `samples/markdown.json` |
| `core/focus.js` | Keeps what has keyboard focus in view: what the CSS pins is found by itself, `cover()` is for another part that lies over a scroll area, `leave()` moves focus on before a part goes away, `settle()` says that what moves next is a new layout and not the reader, `scrolls()` for the content of an overlay, `controls()` for what takes focus |
| `core/base.css` | Typography, fill, press, focus, disabled and glyph rules every component shares |
| `components/<group>.js`, `.css` | The components of one catalogue group, and any custom renderers for them |
| `screens/<group>.js`, `.css` | The sample screens of one group of `screens.json`, registered with `defineScreen` |
| `screens/shared.js`, `.css` | What several groups use; its first lines say how to add a screen |
| `live.js` | What taps on the sample screens do: the tap notice, overlays, the back button |
| `keep.js` | Carries typed text, changed controls, focus and scroll place over a repaint |
| `pair.js` | Holds A and B of Compare together: what is done in one is done in the other, except what belongs to a hand |
| `shell.js`, `shell.css` | The pages and controls: the tool. It has its own look, the `--tool-*` values, and reads nothing of a style; what is shown lies on a `ground()`, the only place where a style's variables exist. Adding a component does not touch these |
| `sources.mjs` | Which files make up the library, read from `index.html`, the only list |
| `spec.mjs`, `check.mjs` | Bundle the spec into one script; render everything and lint component CSS |
| `library.test.mjs` | Unit tests, run without a browser |

## Add a component

Work in the two files of its group. No other file changes: the page, its
specimens, the settings table and the "Planned" label come from the catalogue
and the registry.

1. Call `define` in `components/<group>.js`.
2. Add its layout CSS to `components/<group>.css`.
3. Add `extra` rows for what no variant or state shows.
4. Run `npm run gallery:check`, capture it, and look at every style.

```js
define({
  id: "tag",                          // catalogue id
  sample: { label: "Draft" },         // default content
  render(p, ctx) {                    // p: variants, state and content, defaults filled in
    const s = ctx.settings("tag");    // resolved settings, as catalogue words
    const look = { fill: s.fill, tone: p.tone, stroke: s.stroke, radius: s.radius, text: s.text };
    return `<span ${ctx.attrs("tag", p, look)}>${p.leadingIcon ? ctx.icon(p.leadingIcon, "small") : ""}${esc(p.label)}</span>`;
  },
});
```

```css
.ds-tag { display: inline-flex; align-items: center; gap: var(--ds-space-xs); padding: var(--ds-space-xxs) var(--ds-space-sm); }
```

Optional `define` fields:

- `extra`: more specimen rows under Variants, `[{ title, items: [{ label, props, settings }] }]`.
  `settings` draws that item with other values than the style's.
  Use `make: (ctx) => props` instead of `props` when they hold a rendered
  component.
- `axes`: `{ variant: props }`, what the row of a variant needs for the variant to show, such as a badge for `badgePlace`.
- `settings`: a specimen row per style setting, `[{ key, props, values, with, note }]`,
  with one item for each of `values`. `with` holds other settings it depends on. Default: every option in the catalogue.
  Add one for each setting a style may change, so its page shows them all.
  `note` tells two rows for the same setting apart.
- `compare`: more props for `gallery:check` to render, for combinations no
  specimen shows. It draws nothing on a page.
- `wide`: `true` or `(props) => boolean`. The specimen takes the full width.
- `attach(element)`: runs after each paint for every element of this
  component, for behaviour HTML cannot do. Prefer native elements.
- `keep`: `{ read(element), write(element, value) }`, for a component whose
  state is not in a native input, such as Tabs. See "State over a repaint".

## Helpers on `ctx`

| Helper | Gives |
| --- | --- |
| `settings(id)` | `{ key: word }`, resolved in the spec's order |
| `attrs(id, props, look?)` | Attributes for the outer element: class `ds-<id>`, `data-<variant>`, `data-state`, `data-set-<setting>` for word settings, `aria-disabled`, and `look` |
| `look({ class, fill, tone, stroke, radius, elevation, text, press, glass })` | Attributes for an inner part with its own fill or press behaviour. `glass` draws the fill as glass |
| `glass(id, { key, fits })` | Whether a component's surface is glass or its fallback, here and now. `key` is the setting, `material` if left out; `fits: false` is for a placement that is always solid |
| `on(glass)` | The `ctx` to draw a surface's content with. On glass nothing is glass again |
| `materialOf(id, key?)` | What the setting asks for, whatever is drawn. A value whose `needs` are not met counts as the default |
| `icon(glyph, size?, fill?)` | An inline glyph in the current text colour: `small`, `medium`, `large`. `solid` fills a glyph that has a solid form |
| `render(id, props?)` | Another component |
| `stack(items, { axis, gap })` | A column or a wrapping `row` |
| `draw(id, props, fallback)` | The style's custom drawing, or `fallback()` |
| `withSettings(id, values)` | A `ctx` for the same style with some of one component's settings changed. Wrap what it draws in its own `scope` |
| `colors`, `style`, `theme`, `mode` | Raw values, for pages that document them |

`fill` takes the spec's fill words plus `raised` (`surfaceRaised`). `tone` is
`neutral`, `primary`, `accent`, `success`, `warning`, `danger` or `info`.

## Rules

- Escape text content with `esc`. Slots such as Surface `content` take HTML.
- CSS reads variables and data attributes only: `--ds-color-<role>`,
  `--ds-radius-`, `--ds-space-`, `--ds-size-`, `--ds-stroke-`, `--ds-elevation-`,
  `--ds-track-<step>`, `--ds-motion-<step>`, `--ds-motion-easing`. A setting that names a step is also
  `--ds-<id>-<setting>`, for example `--ds-button-padX`. The check fails on a
  raw colour, length or duration.
- Accent-coloured text, icons and lines on a background use
  `--ds-color-accentText`; `accent` is for fills.
- `ctx.render(id, { look: "quiet", ... })` draws the instance with a named look of the style, or the default when the style has none of that name
  (`ctx.hasLook(id, name)` says which). `ctx.settings`, `ctx.attrs`, `ctx.glass` and `var(--ds-<id>-<key>)` then have the look's values, in that
  instance and not in what it draws inside itself. Read a component's settings by its own id, or its looks do nothing.
- `defineGlyph("app.scooter", { paths, mirror, solid, filled, shape })` adds an app's own glyph. Sizes that are the library's own are `--ds-units-<n>`.
- Typography comes from `look({ text: role })`, never from CSS.
- Multi-word names are kebab-case in attributes (`data-set-primary-fill`) and
  camelCase in variables and classes, as in the catalogue.
- Use `min-height`, so larger text grows the control, and logical properties
  (`inline`, `block`), so right-to-left works.
- A surface that may be glass is drawn with `const glass = ctx.glass(id)`,
  `ctx.attrs(id, props, { ..., glass })` and `ctx.on(glass)` for its content.
  `core/base.css` has the blur, the rim and the washes; a component adds nothing.
  `shell.js` draws again when the person asks for less transparency or more
  contrast, so no media query repeats the decision. It also puts the backdrop of
  `playground.md` behind a specimen whose setting is `glass`.
- `press: true` adds the touch target, the press behaviour and its held look
  for `state: "pressed"`. Focus and disabled need nothing extra.
- When a content name equals a variant name, the content needs another prop
  name, for example `leadingContent`.

Custom drawing goes in the group file of the component it draws. The component
calls `ctx.draw` (Spinner, Switch and Slider do); the renderer returns HTML.
A key nobody registered falls back to the default drawing. No style names a
renderer today, so `check.mjs` tests both cases with one of its own:

```js
defineRenderer("acme.spinner", ({ props, settings, ctx }) => `<span class="ds-spinner-acme">…</span>`);
```

## Rows and their fill

A selected or pressed fill clears its content by at least `sm`. When
`listItem.padX` is smaller, the row grows outward by `--bleed` and its content
stays on the page's edge. In a card or inset List Group there is no room
outside, so the content moves in. A plain Accordion header does the same.
Anything that holds rows and clips needs `sm` of padding at its sides.

## Screens

`screens/` builds the screens of `shared/design-system/screens.md` with
`defineScreen({ id, title, summary, render(ctx, view, state) })`. The group a
screen is shown in comes from `shared/design-system/screens.json`, and a test
keeps the two lists the same. A screen is made of
`ctx.render(...)` calls; the CSS beside it only places them. When a component cannot
express what a screen needs, extend the component. `fixed: true` keeps a screen
one phone high, for screens with an overlay. `overlays` shows one overlay at a
time, picked by `view`: `bottomSheet` (default), `dialog`, `menu`, `snackbar` or
`tooltip`.

`sizes: ["wide", "phone"]` gives a screen a wide form too, the first one being how
it opens. The Screen Scaffold's `side` and `fill`, the Navigation Rail and the
Split Pane do the rest: they read their own width.

The screens are live. A tap on a control changes that control; a tap on anything
else, a Tab Bar item or a tab included, shows the tap notice, a Snackbar with its
name and " · demo". `on` in `defineScreen` maps such a name to something else to
do, with the helpers of `live.js`; `overlays` names the overlays it may open,
`held` maps a row to the Context Menu a long press opens on it, and
`resume` runs each time the screen is drawn, for what has to go on or listen.
A sample screen in Compare has one `state` for both sides, and `pair.js` draws
the other side again when it changes.

## State over a repaint

A change of style, theme, mode, text size or direction draws the page again.
`keep.js` reads the old page and writes to the new one by order, so the third
switch stays the third switch; a scroller returns to the part that was at its
top. What a screen changes beyond its controls (Saved, Miles, an open sheet)
lives in its `state`, which `render(ctx, view, state)` draws from. Leaving the
page or pressing Reset clears both.

In Compare the state read is that of the side used last, and both sides get it.
While both are drawn `pair.js` watches that side and writes to the other, which
is marked `data-echo`: nothing in it may take focus by itself. A component whose
open list is neither a `dialog` nor a `popover` says so with
`el.pop = { read, write }`.

## Touch targets

`press: true` extends the target to `touch` around the shape. Where neighbours
sit closer than that, `--reach-<side>` stops each half way: a row Stack sets it
in CSS, and a component whose items wrap calls `parts.meet(element)` in `attach`.

Slots the screens rely on, all HTML:

- Card `content` sits under the body. The title is optional.
- Top Bar `actions` takes `{ glyph, label, badge }` or ready HTML, such as a
  compact Button. `leadingContent` is ready HTML too.
- Top Bar without a `title` holds only its buttons.
- List Item `leadingSlot` and `trailingSlot` replace what its variants draw, for
  example with an Image or a Tag. They only show something; a button goes in
  `trailingContent` with `trailing: "control"`. Add `pressable` when the row
  itself can be pressed as well.
- Tag with an empty `label` is an icon-only mark and needs an
  `accessibilityLabel`. An extended Floating Action Button may have no `glyph`.
- Screen Scaffold `bottomBar` may hold an icon-only Floating Action Button after
  the Tab Bar.
- Toolbar `content` replaces its buttons, for example with a Button Group.
- Screen Scaffold has slots for the bars, the content and one floating item or
  strip.
  Only the content scrolls. The phone frame sets `--ds-safe-top` and
  `--ds-safe-bottom`.

The status bar over each screen (9:41, signal, Wi-Fi, battery) belongs to the
gallery's phone frame, not to the library: `shell.js` adds it after painting and
`shell.css` draws it, 54 units tall in the Top Bar's fill, or the page's without
one. Components only leave `--ds-safe-top` free. Component pages have none.

## Check

`npm run gallery:check` renders every component in every variant, state, style
and mode, and fails on an error, a raw value in CSS, or a setting with two
values that nothing draws differently: the HTML must change, or a CSS rule for
`data-set-<setting>="<value>"` or `--ds-<id>-<setting>` must exist.
`npm run gallery:test` runs the unit tests. One of them, in `coverage.mjs`, draws
everything and watches what the drawing reads, and names each variant option,
content field and setting of the catalogue that nothing reads, and each variant
option read or used that the catalogue does not have. A name the web spells
another way goes in `NAMED_DIFFERENTLY` in `library.test.mjs`, with the reason.

## Run

```sh
npm run gallery                # http://127.0.0.1:4600/library/ (PORT changes it)
npm run gallery:build          # static files; writes assets/design-system.js
npm run gallery:check
node scripts/design-system/capture-web.mjs --out <dir> --styles opencode,linear button compare screen:home screens-compare:home
```

Pages the capture script takes: a catalogue id, `foundations`, `components`,
`compare`, `screens` (the Generic group), `screens:<group>`, `screen:<id>` and
`screens-compare:<id>` (one screen in A and B). On the two compare pages each
style of `--styles` is A once, with the next one as B.

| Option | Does |
| --- | --- |
| `--only <id>` | Narrows `compare` to one component, with every variant and state |
| `--pair <a,b>` | The two styles of a compare page, for one image of these two |
| `--size <phone or wide>` | The wide form of a screen that has one, 1194 by 834. Default: phone |
| `--width <px>` | Page width. Default: a phone, or both sides on the compare pages. `compare` under 700 and `screens-compare` under 900 show A only |
| `--side b` | Shows B there |
| `--chrome` | Keeps the gallery's own bars |
| `--view <overlay>` | The overlay the `overlays` screen shows, or an overlay of another screen that starts open, such as `newRoute` on `home` |
| `--full` | Draws a screen at its whole length instead of one phone height |
| `--rtl` | Mirrors the page |
| `--text <percent>` | Text size: `130`, `160` or `200` |
| `--styles`, `--modes` | Comma-separated. Default: all |

Every view is a link: `library/#page=button&style=wise&theme=green&mode=dark`.
Compare screens are `#page=screens-compare&screen=home`. `only=<id>` narrows
Compare to one component; `group=wise` picks the group of screens, and without a
`style` its style too; `a` and `b` are the two styles of Compare and `side` the one
a narrow window shows; `bare=1` hides the controls; `view`, `full=1`, `dir=rtl`
and `text=160` do what the capture options above do.
