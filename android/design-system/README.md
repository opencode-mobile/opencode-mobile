# Design system, Android

`:design-system` draws the spec in `shared/design-system` (read its README
first; it is normative). `:design-system-playground` shows every component in
every style. Neither depends on the apps in this repository.

## Layout

Everything is under `src/main/java/dev/opencode/designsystem/`.

| Package | Holds |
| --- | --- |
| `spec` | The model of the JSON files. `DSLibrary.load(context)` returns the catalogue and styles; `DSGlyph` has one entry per icon, added by hand after `icons.mjs` |
| `theme` | `DSTheme(style, themeId, dark) { }`, the `DSTheme.<scale>` accessors, and `DSComponentStyle`, one component's resolved settings |
| `draw` | Helpers every component draws with: fills, shadows, press, focus, text, glyphs, custom renderers |
| `components/<group>` | One file per component, in its catalogue group's folder, and the group's `<Group>Renderers.kt` |

`src/main/assets/design-system` is a copy. Edit `shared/design-system`, then
run `node scripts/design-system/tool.mjs sync` from the repository root.

## Tokens and settings

| Call | Returns |
| --- | --- |
| `DSTheme.colors.accent` | `Color` |
| `DSTheme.type.body` | `DSTypeRole`; draw it with `DSLabel` |
| `DSTheme.shape.md`, `.space.md`, `.size.touch`, `.stroke.thin` | `Dp`. `dsShape(radius)` makes a radius a Shape |
| `DSTheme.elevation.low`, `DSTheme.state` | `DSElevation`, `DSStateStyle` |
| `DSTheme.motion.quickSpec()`, `.standardSpec()`, `.slowSpec()` | An animation spec with the style's duration and easing |

`val style = DSTheme.component("tag")` reads that component's settings. Use the
getter for the setting's `type` in the catalogue, with the setting's key:
`radius`, `shape` (the radius as a Shape), `stroke`, `elevation`, `space`,
`size`, `text`, `color`. Use `option(key)` for a setting with `options`,
`flag(key)` when they are `true` and `false`, and `color(key)` when they are
colour roles. A key the catalogue lacks throws in debug builds.

## Helpers

| Helper | Use it for |
| --- | --- |
| `dsFill(word, tone, stroke): DSFill` | A fill word from the spec, in a `DSTone` |
| `DSContainer(fill, shape, modifier, elevation) { }` | A filled shape. Draws its shadow and border and sets the content colour |
| `DSPressable(onClick, fill, shape, modifier, elevation, press, role) { }` | The same, pressable: press behaviour, focus ring, disabled look |
| `rememberDSPress(enabled, busy, loading)` | The `press` of a control that can be disabled, `busy` (no input, not dimmed) or `loading` (keeps the focus, takes no press) |
| `Modifier.showsFocus(scroll)` | Right after a scroll modifier: what gets keyboard focus inside is in view at once |
| `Modifier.focusShape(ring)` | Outside the `clickable` of a control that is not a `DSPressable`: all of its shape comes into view with the focus |
| `Modifier.passesFocusOn()` | Round a screen or an overlay, as `DSScreenScaffold` and the overlays have it: when a control with the focus goes, the next one gets it, or the one before the last |
| `claimFocus()` | Before `requestFocus()` in a component that sends the focus of what goes to a place of its own choice |
| `Modifier.readable(words)` | On text that `DSLabel` does not draw: a page keeps it in place through a change of size |
| `DSHostedPart(side) { }`, `Modifier.dsPageScroll(scroll)`, `.dsFocusShape(ring)`, `.dsReadable(words)`, `DSPlainGlyph` | Public. For an app's page that is not a `DSScreenScaffold` and shows components: the ground they stand on, and the focus rules for what the app draws itself |
| `TitleRow(before, end) { }` | A title that shows in full beside something. What stands round it gives way before a word of it breaks |
| `Modifier.verticalScroll(rememberScrollStop())` | The scrolling part of an overlay. The keyboard can stop at it and scroll it when it starts with words |
| `DSLabel(text, type, modifier, color, underline, maxLines, align)` | All text. Applies the role's font and upper case |
| `Modifier.dsNaturalWidth()` | First on a row whose label has `weight(1f, fill = false)`, so it also works in a horizontally scrolling parent |
| `DSGlyphMark(glyph, size, modifier, color)` | An icon inside a component |
| `DSTypeRole.lineHeight()` | One line of a role at the user's text size, to centre an icon on it |
| `DSComponentStyle.trackThickness()`, `.trackFill()` | The `track` and `trackColor` settings of Meter, Progress Bar and Slider |
| `rowInset()` | The sides of a List Item and of what lines up with it, so a selected or pressed fill never touches the text |
| `Modifier.outset(start, end, vertical, top)` | Reaches over the parent's padding, as a negative margin would |
| `Modifier.dsPressable`, `.dsContainer`, `.dsShadow`, `.dsFocusRing`, `.dsInsetFocusRing`, `.dsDisabled`, `.dsPressMotion` | The parts of the two containers, for a control whose pressable area and fill are different nodes |

A control smaller than the `touch` size takes only its own size in the layout,
as on the web. Compose accepts touches in the 48 dp around it, and the nearest
control wins where two of those areas meet, so do not add room for touch.

A control that touches its neighbours, such as a segment or a joined button,
puts its focus ring inside its shape: pass `joined = true` to `DSPressable`, or
use `dsInsetFocusRing`.

`DSLabel`, `DSGlyphMark` and `DSSpinner` draw in the container's content colour
unless told otherwise. For a selected or checked control, add
`Modifier.semantics { selected = … }` or `toggleableState` to the modifier you
pass to `DSPressable`, and give it the matching `role`.

The library holds no text. A word that is shown or spoken, such as "Clear" or
"Back", is a parameter the caller fills in its own language.

## Build a screen

`DSScreenScaffold` is the frame. It needs an edge-to-edge window.

- `DSTopBar`, `DSTabBar` and `DSToolbar` keep clear of the system bars
  themselves, so their fill reaches the screen's edge. A bar of your own has to
  do the same.
- Pass a `scroll` state and give the Top Bar `scrolled = scroll.value > 0`
  (through `derivedStateOf`).
- A style may float the Tab Bar. The content then scrolls under it, with room
  after the last item.
- `DSEdgeToEdge { }` runs a part over the page margin to both edges of the screen;
  `flush = DSEdgeToEdgeFlush.top` also joins a Banner to the Top Bar. Put Chips,
  Tabs, a Carousel or a Button Group that scrolls in one with
  `kind = DSEdgeToEdgeKind.scroll`: the first item then starts on the text edge.
- `placement` centres content shorter than the page, or puts its `foot` at the
  bottom edge.
- `DSPageHeader` names what the page is about, at the top of the content.
- A `DSBottomSheet`'s or `DSDialog`'s `leadingAction` stands apart from the other
  actions, at the start of their row.
- `floating` holds a Floating Action Button, and `message` a `DSSnackbarHost`,
  which stands above the bars and that button.
- `strip` holds a bar just above the Tab Bar, such as a `DSMiniPlayer`, which sets
  its own distance from the screen's sides there. The page can scroll clear of it.
- `DSSplitRow` puts something at each end of a line, and its end group below when
  the two do not fit.
- A `DSTopBar`'s `actions` are `DSBarAction` icon buttons and `DSBarButton`
  labels. When they do not fit beside the title, those with a glyph drop their
  label, the primary one last. Then the actions go on a line of their own.
- `search` puts a `DSSearchField` in the row of a `DSTopBar`, in place of the title.
- The on-screen keyboard covers a `DSTabBar`, the `strip`, `besideBar` and
  `floating`, which are then not there for the focus either. Any other bottom bar,
  such as a `DSToolbar`, stands on the keyboard. The page ends at whichever is
  higher, so its `foot` moves up.
- What gets keyboard focus scrolls clear of the floating bars, the strip and the
  button in the corner. For a control inside a `DSListItem` the whole row does.
- The focus goes back to where it was after the button of a `message`, and to the
  chosen place when a resize swaps the Rail and the Tab Bar.
- A page keeps what the reader sees at its top through a change of size, and comes
  back to it in the first size. Only their own scrolling makes a new place.
- `wash` takes a colour that fades out from the top of the screen, such as a
  `DSSamplePicture`'s `sky`. The Top Bar over it has no fill until the page
  scrolls.
- `DSToolbar { }` is a row. A Floating Action Button with
  `width = DSFloatingActionButtonWidth.fill` between two icon buttons takes
  `Modifier.weight(1f)`.
- `DSBarAction(anchor = { button -> DSMenu(…) { button() } })` hangs a menu or a
  tooltip on a bar's button.

A wide window gives a screen more than a longer line:

- `side` takes the `DSNavigationRail` that stands in for the Tab Bar from 600
  units. The scaffold picks between the two by the window's width, and draws the
  Rail compact below 840. The caller keeps the Rail's `width`, so a person's
  choice survives a resize.
- `DSNavigationDrawer` holds the places that do not fit in a Tab Bar. The `menu`
  button of a Top Bar opens it, and is not drawn beside a `side`.
- `DSSplitPane` shows a list and what is chosen in it side by side, or one at a
  time in a narrow window. Its `primary` is told whether both show. A Top Bar in
  the second pane hides its Back while the first is beside it.

Overlays open in a window of their own. `DSInlineOverlays` draws them in their
parent instead, for a gallery.

- A `DSModal` is a page for one task. Its first text field has the focus when it
  opens. A touch outside does not close it, since a form could be lost.
- `DSPopover` and `DSContextMenu` are drawn round what they belong to: the
  `anchor` or the `target` is the button, row or card itself.
- `DSSwipeActions` goes round a row, outside a `DSContextMenu`. The scaffold keeps
  at most one row of a screen open. Give the row back its focus when an action
  removes the one that had it, as the `offline` screen does.
- A row that is swiped or held has those actions for a screen reader too. Do not
  make a gesture the only way to one.
- An overlay with a head, a foot or both puts them in an `OverlayColumn`. They stay
  while the middle scrolls, and all of it scrolls when the window is too low.
- `DSOverlaysWithin(area)` keeps overlays inside a part of the window, for a gallery
  that shows controls over them or a phone screen in a wide window.
- `DSPullToRefresh` goes round all that the page's `scroll` moves.

Records and long text:

- `DSRenderedMarkdown` draws a `DSMarkdownDocument`, a parsed text. An app maps
  its parser's blocks to the `DSMarkdown…` types, whose names are the same; what it
  has no type for goes in `Other`. `DSMarkdownSamples` reads the spec's samples.
- `DSTable` sorts nothing. `onSort` asks for an order, and the caller gives new
  `rows` and `sort`. The header stays at the top of any page that scrolls it.
- `DSTreeRow(items, …)` is a whole tree that keeps its open branches itself.
  `DSTreeRow(title, …)` is one row.
- A screen reader hears every value of a `DSTable` with its row and its column, as
  "Hill path, Distance, 5.1 km". For a cell with content of its own, give the same
  words to `DSTableCell.of(words) { }`; links in it stay stops of their own.
- `DSReorderableList` calls `onReorder` once, when a row is put down. The caller
  then gives the `rows` in the new order. All its spoken words are in
  `DSReorderableListWords`.
- `DSDateAndTimePicker` is Material 3's own picker, the only use of
  `androidx.compose.material3` here; nothing of it is in the public API. The spec's
  README lists the settings it cannot honour. A `DSDay` has no time zone. The
  clock's dial needs a place 288 wide at up to 130% text, 332 at 150% and 443 at
  200%; at most a tenth less at normal text. With less room the time is typed.

## Add a component

1. `components/<group>/DS<Title>.kt`: the variant enums, with the catalogue's
   names (`DSTagTone.neutral`), and the composable. No parameter takes a colour,
   radius, font or padding, and no number appears that a token has.
2. `CatalogCoverageTest` fails until the component has every variant option,
   content field and setting the catalogue lists, and names what is missing. Name
   the enum `DS<Title><Variant>`; list a name that has to differ there, with why.
   Test its logic in the `*VariantsTest` of its group.
3. Playground, `pages/<Group>Pages.kt`: add
   `"<catalogue id>" to ComponentSample { DSTag("Draft", tone = it.variant("tone")) }`.
   The page and Compare draw it once for every value of each variant and once
   for every state in the catalogue, so a new value needs no change there. Its
   other parameters are `wide`, for a specimen that takes a line of its own,
   `extra`, for the web's extra examples under the same headings, and
   `settings`.

```kotlin
package dev.opencode.designsystem.components.data

enum class DSTagTone { neutral, accent, success, warning, danger, info }

@Composable
fun DSTag(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
) {
    val style = DSTheme.component("tag")
    DSContainer(
        fill = dsFill(style.option("fill"), DSTone.of(tone.name), style.stroke("stroke")),
        shape = style.shape("radius"),
        modifier = modifier,
    ) {
        DSLabel(
            text = label,
            type = style.text("text"),
            modifier = Modifier.padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xxs),
            maxLines = 1,
        )
    }
}
```

To show a setting whatever the current style picks, use
`SettingSection("chips", "fill") { … }`: one specimen per option. To test what a
setting changes, put the choice in a small function on `DSComponentStyle`, such
as `chipFill`, and read it in `SettingLooksTest`.

The page holds the `pressed` and `focused` states itself. Elsewhere, wrap the
component in `DSForcedState(DSInteractionState.pressed) { … }`.

## Custom drawing

A component a style may draw its own way builds a configuration object and hands
it to `DSRendered` with its default drawing:

```kotlin
DSRendered(style, DSSwitchConfig(on, thumb), modifier) { config, drawn -> DefaultSwitch(config, drawn) }
```

Register the custom drawing in the group's `<Group>Renderers.kt`, under the key
the style file names:

```kotlin
DSRenderers.register<DSSwitchConfig>("acme.switch") { config, modifier -> AcmeSwitch(config, modifier) }
```

A key with no registration, or one registered for another configuration type,
draws the default. Input and semantics stay in the component, outside
`DSRendered`. Spinner, Switch and Slider take a custom drawing. No shipped style
names one today, so nothing is registered; `DSRenderersTest` covers the
mechanism with a renderer of its own.

## Build and look

From `android/`:

```sh
../scripts/build-slot.sh gradle -- ./gradlew :design-system:testDebugUnitTest :design-system-playground:assembleDebug
```

From the repository root, after building:

```sh
scripts/design-system/capture-android.sh --out build/ds --styles opencode,hex --modes light,dark button compare
```

`--tall 2400`, or `button@2400` for one page, makes the screen that many dp high
so a long page fits in one picture. The script sets the emulator to left to
right first; `--rtl` captures right to left and sets it back. It takes the shared
emulator itself and never touches a connected phone. A sample screen is captured
alone; `--controls` keeps the playground's bar above it, and `--keyboard` the
keyboard that a form opens. `--size wide` takes the wide form of a screen that has
one. `--width 412` captures
Compare as a phone shows it, with two styles that take turns.

The playground opens anywhere with string extras: `page`, `style`, `theme`,
and `mode`. The boolean extra `bare` shows a sample screen without the
playground's own bar. Pages are a catalogue id,
`foundations`, `components`, `screens`, `compare`, `compare:<catalogue id>`,
`screen:<id>`, `compare:screen:<id>`, and `screen:<id>:<overlay>`, which opens an
overlay of that screen. The head of `capture-android.sh` lists them.

The sample screens of `shared/design-system/screens.md` are in the playground's
`screens` folder, listed in `Screens.kt`; what several share is in the
`…Parts.kt` files. The reference screens, whose ids start with `ref`, follow a
real app's layout and are in their own group there. They all use library
components only: when a screen needs something a component cannot do, change the
component.

What a person does on a sample screen survives a change of style, so its state
is `var query by sample("query") { "" }` instead of `remember`, named once per
screen. "Reset" clears it. A tap that has nowhere to go shows the tap notice,
from `TapNotices.kt`. A screen that opens an overlay calls `Covers(…)`, so the
playground's bar stays within reach over it.