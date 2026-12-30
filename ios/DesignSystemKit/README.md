# DesignSystemKit

The design system library for iOS. The spec in `shared/design-system/` says what each component is
and how each style looks; this package draws it in SwiftUI. It depends on no other code here.

`node scripts/design-system/tool.mjs sync` copies the spec into `Resources/design-system/`. Run it
after every spec change and never edit the copy.

## Folders in `Sources/DesignSystemKit`

| Folder | Holds |
| --- | --- |
| `Model/` | Token names, `DSStyle`, `DSCatalog`, `DSLibrary` |
| `Theme/` | `DSTheme`, `.dsTheme(...)`, `DSComponentStyle` (the settings resolver) |
| `Drawing/` | Fills, boxes, shadows, press, focus, disabled, text styles |
| `Icons/` | `DSGlyph`, one case per icon, added by hand after `icons.mjs`, and the path parser |
| `Renderers/` | The renderer registry, and one file per custom drawing. No shipped style names one today |
| `Components/<Group>/` | One file per component: `Primitives`, `Actions`, `Inputs`, `Lists`, `Data`, `Feedback`, `Navigation`, `Overlays`, `Layout` |

`Sources/PlaygroundCore` is a second target: what the playground app decides without drawing, and `Tool/`, the
playground's own colours, text and controls, so the package's tests cover both. The playground draws itself with those
(`.tool(_:_:)`, `ToolColor`) and never with a `DS` component or a value of the theme. Only what is on a `Stage` is in the style.

## Using it

```swift
ContentView().dsTheme(style: DSLibrary.shared.style("hex")!, themeID: "indigo", dark: nil) // nil follows the system
DSButton("Save", emphasis: .secondary, leadingIcon: .check) { save() }
```

## Adding a component

1. Create `Components/<Group>/DS<Title>.swift`. Xcode and SwiftPM find it by themselves.
2. Name variant enums and cases as in `catalog.json`. No parameter takes a colour, radius, font or padding.
3. Read the settings with `theme.component("<catalogue id>")`.
4. Add its page to the playground: `ios/OpenCode Mobile/Design System Playground/Components/Groups/<Group>Pages.swift`,
   one entry in `pages` with the catalogue id as key. The specimens of each variant and state, the settings
   table and Compare come from the catalogue; `extra` holds the web's extra examples. If a component follows a
   finger sideways without scrolling, put `.dsTakesSideDrags(_:)` where it does, or the drag turns the page.
5. Add its variant enums to the group's test that compares them with the catalogue, or write one: see
   `variantsMatchTheCatalogue` in `DataComponentTests`.

```swift
import SwiftUI

/// A short label that names a category or state.
public struct DSTag: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, accent, success, warning, danger, info }

    private let label: String
    private let tone: Tone
    @Environment(\.dsTheme) private var theme

    public init(_ label: String, tone: Tone = .neutral) {
        self.label = label
        self.tone = tone
    }

    public var body: some View {
        let style = theme.component("tag")
        let fill = theme.fill(style.fill("fill"), tone: DSTone(rawValue: tone.rawValue) ?? .neutral, stroke: style.stroke("stroke"))
        Text(label)
            .dsTextStyle(style.text("text"))
            .padding(.horizontal, theme.space.sm)
            .padding(.vertical, theme.space.xxs)
            .dsBox(DSBox(fill, radius: style.radius("radius")))
    }
}
```

### Settings

| Getter | For | Gives |
| --- | --- | --- |
| `radius`, `stroke`, `space`, `size` | that `type` | `CGFloat` |
| `elevation` | `type: elevation` | `DSElevation` |
| `text` | `type: text` | `DSTextStyle` |
| `color` | `type: color`, or options that name a colour role | `Color` (`accent` becomes `accentText` when `text` is also an option) |
| `fill` | options that name a fill | `DSFill` |
| `tone` | options that name a fill's colour (`accent`, `primary`, `success`) | `DSTone` |
| `track` | `slim`, `regular`, `chunky` | `CGFloat` |
| `option(_:as:)` | any other options | your enum, `RawRepresentable & CaseIterable` |

A key the component does not have stops a debug build.

### Helpers

- `theme.fill(_:tone:stroke:)` gives the background, content and border colours of a fill word.
- `.dsBox(DSBox(fill, radius:elevation:clipsContent:))` draws fill, border and shadow. A box without a
  background has no shadow. Set `clipsContent` when rows or pictures touch the edge.
- `Button { ... } label: { ... }.buttonStyle(.dsPressable(box))` is the box plus press, disabled, focus
  ring and touch target. Use it for everything pressable.
- `.dsFocusRing(radius:isFocused:)` and `.dsDimsWhenDisabled()` do the same for controls that are not
  buttons, such as fields. Apply `.dsDimsWhenDisabled()` once around the control; nested ones do nothing.
- `.dsBusy(_:)` blocks input without dimming.
- `.dsTextStyle(_:)` sets font, line height, tracking and upper case, with Dynamic Type.
- `DSText` and `DSIcon` with the default tone take the content colour of the box they are in. Plain
  views can read it from `\.dsContentColor`.
- `theme.motion.animation(.quick)` for animations, `DSPhase(period:)` for loops.
- `.dsPreviewState(.pressed)` and `.focused` show a state in the playground.

**Known platform limits.** With Full Keyboard Access, SwiftUI does not tell a button that it has keyboard focus.
The user sees the system's own focus highlight instead of the style's focus ring. It goes by place on the screen, so the
leading actions of a row in `DSSwipeActions` come before the row. No key reaches a closed row that could open it, so its
actions can have focus while it is closed: the row opens for the focus, and Return on a closed one only opens it. It keeps Up and Down on a wheel of `DSPicker` for itself:
Page Up and Page Down then go one option at a time, and Home, End and letters work as ever. `DSFullKeyboardAccess.isOn`
tells whether it is on. On the handle of a `DSReorderableList` Page Up, Page Down and the side arrows move the lifted
row for the same reason, and the system's highlight stays where the row was until focus moves. In a `DSTable`, a
`DSTreeRow`, a list of `DSPicker` and a range month each header, row and day is then a stop of its own, and a table scrolls to the header with
focus, clear of the first column. The system passes no arrow keys on to a view, so a table that scrolls sideways also has
places a step apart along its rows: the arrows move focus over them and the table follows. An overlay has such places over
the words before its first control when that is out of sight.

A plain keyboard on an iPad takes all that is in one scroll view for one stop: Tab goes to the next scroll view, and the
arrow keys go on to the next control where the control with focus does not use them. It lets nothing take focus from a
text field, so when the pane of a `DSSplitPane` closes round one, the next arrow key goes to the divider.

`DSDateAndTimePicker` is the system's own control for a day and a time. It draws the chosen day as a circle in the text's
colour with the number in the opposite one, and today, while it is not chosen, with its number in the tint on a pale
circle of it. When the chosen day is today, the circle is the tint and the number white. Its shape and its text have no
setting. The month of a range is drawn here and follows every setting.
- `theme.overriding("<id>", ["<setting>": "<word>"])` with `.environment(\.dsTheme, ...)` shows an option the
  current style does not use.

- `.dsIconFrame(_:)` is a square that grows with the icon in it; `@DSIconScale` is that scale as a number.
- `style.trackFill(_:)` and `style.trackColor` draw the unfilled part of a meter or progress bar.
- `DSAnchoredLayout` places a view next to a rectangle, as Menu and Tooltip do. `DSAnchoredRoomLayout` also makes it
  shorter when neither side has room, as Popover does.
- `.dsKeyboardFocus { ... }` tells whether keyboard focus is on a view, by its place, and `.dsKeys(_:)` runs an action
  for a key. Both work with Full Keyboard Access. Do not use `.focused` on a button: it hides the button from it.
- `.dsKeyStop(_:action:)` makes a control with buttons in it one stop for a plain keyboard, and `.dsShowsItself(_:)`
  scrolls the page to the part the keys have moved to.
- `DSFocusInView` brings all of what gets keyboard focus into view, in every scroll view round it. `dsTheme` starts it, so
  a component does nothing for that. `.dsFocusMark(_:)` tells it what a place alone does not say: `.cover` for what lies
  over a scroll view (`.dsCoversScroll()` for a bar of the app's own), `.whole` for a field round its text, `.heart` for the band of a wheel.
  `.places` and the panes and the divider of a Split Pane have a place of their own for focus when the control in them goes.
- The system says nothing when the control with focus is removed. `DSFocusInView` notices and moves focus on, so a
  component that dismisses itself does nothing for it.
- Do not put `.accessibilityElement(children: .contain)` directly round a text field: it hides the field from Full
  Keyboard Access.
- `DSOverlayColumn` holds the title, content and actions of an overlay. The content scrolls, and all of it does when the
  other two leave too little room. `.dsReadsFromTop(_:)` makes the words before the first control stops for the keyboard.
- `.dsLoading(_:)` on a button takes its press and keeps its focus, which `.disabled` would drop.
- `.dsHidesContent(_:)` hides a view that holds others. `.accessibilityHidden(false)` would bring out the Dividers in it,
  and Full Keyboard Access stops at each.
- `DSRowParts` lays out a title with something before and after it, such as in a List Item, an Accordion or a Section
  Header. Give it the text, a `DSLongestWord` of the same text and the rest, each with its `DSRowPart`: what stands round
  the text goes below or above it before a word breaks. `dsBreakingAddresses` lets an address break after its marks.
- `.dsKeepsPlace()` on the content of a scroll view keeps the place in it when its width changes. The Screen Scaffold does it.
- `dynamicTypeSize.dsShowsAllWords` is true over 130% text, where a List Item and a Media Tile cut no line short.
- `.dsHoldsWords(_:padding:)` keeps a view as wide as its longest word. A `DSGrid` sees that and drops a column.
  `.dsAsksForWords(_:)` only asks a Grid for that room: where the view is as wide as it can get, a longer word breaks.
- `DSScreenScaffold` lays its page out as if there were no on-screen keyboard and says how much is covered. A bar that
  stays under the keyboard, as a Tab Bar does, sets the preference `DSStaysUnderKeyboard`; any other `bottomBar` stands on
  the keyboard. `.dsUnderKeyboard()` takes input and focus from what is covered, `.dsAboveKeyboard(gap:)` keeps a message clear.
  All that is in `floating` is covered, whatever view it is. A `DSSnackbarHost` there only holds the place of its message,
  which the scaffold draws outside of what is covered.
- SwiftUI has no rows and columns for VoiceOver in a layout of our own. Each value of a `DSTable` and of a table in
  `DSRenderedMarkdown` therefore reads its row and its column before its words, and links in it stay elements of their own.
- `accessibilitySortPriority` counts within the nearest `.accessibilityElement(children: .contain)` around it, and
  beyond the component when it has none. Put the views in the order they are read where you can, and use `zIndex` for
  what lies on top.
- `.accessibilityHidden(false)` on a container brings out what is hidden inside it.
- `.dsSwipeStaysOpen()` keeps rows of `DSSwipeActions` open that are shown as samples.

Give controls a minimum height, not a fixed one, so large text fits.

The library holds no text of its own. A component takes every shown or spoken word from the caller, such
as `clearLabel`, `leadingLabel` or `dismissLabel`. The exception is a mark that is part of a custom drawing.

## Building a screen

```swift
DSScreenScaffold {
    DSEdgeToEdge(kind: .scroll) { DSChips(filters, selection: $filter, accessibilityLabel: "Filters") }
    DSListGroup { ForEach(walks) { DSListItem($0.title, trailing: .chevron) { open($0) } } }
} topBar: {
    DSTopBar("Routes", size: .large)
} bottomBar: {
    DSTabBar(items, selection: $tab)
} floating: {
    DSSnackbarHost(messages)
}
```

- The scaffold scrolls its content, collapses a large Top Bar and gives the content the page margin.
  `DSEdgeToEdge` takes one part out to the edges; `kind: .scroll` is for rows that scroll sideways, such as Chips,
  Tabs and `DSCarousel`. `.dsScreenInset()` puts the margin back in a page that scrolls by itself.
  `DSPlainGlyph` is a glyph that no style changes, for what stands beside the library.
- `placement` puts content that is shorter than the page in its middle, or its `foot` at the bottom edge.
- `placement: .fill` gives one part all the room, without margin or scrolling. It is for a `DSSplitPane`, whose panes
  are a scaffold each.
- `scrolls: false` is for content that scrolls by itself.
- `side` holds a `DSNavigationRail` with the places of the Tab Bar. From 600 units wide it is drawn instead of the Tab
  Bar, and the button of `besideTabBar` moves to the bottom end corner. The Rail is always compact under 840.
- `besideTabBar` holds one round button beside the Tab Bar, and `strip` a bar just above it, such as a mini
  player. The page can scroll clear of both.
- `wash` is a colour that fades out from the top of the screen.
- `DSTopBar` takes labelled compact Buttons in `leadingContent` and `actionsContent`; icon buttons go in `actions`.
- Every view in a `DSListGroup`, and every element of a `ForEach` in it, is one row.
- `.dsMenu`, `.dsBottomSheet`, `.dsDialog`, `.dsModal`, `.dsPopover`, `.dsContextMenu`, `.dsImageViewer`,
  `.dsNavigationDrawer` and `.dsTooltip` show an overlay from any view. Tooltips are drawn by the nearest scaffold or `dsTheme`, over
  everything in it.
- `DSPullToRefresh` goes round the content inside the scaffold, and `DSSwipeActions` round each `DSListItem` of a
  `DSListGroup`. Both keep the gesture's equivalents for the keyboard and VoiceOver to themselves.
- `DSReorderableList` says which row went where; the screen changes its order. `DSTable` asks for a sort the same way.
- `DSRenderedMarkdown` draws a parsed text and reads no Markdown itself. An app maps what `shared/markdown-core` gives
  it to `DSMarkdownDocument`, as `MarkdownSamples` does for the playground.
- Put `.dsFocusHost()` once round the app's root view, or `dsOverlayHost` round a screen, so that keyboard focus goes on
  when its control goes away: to the next control in reading order, or the one before at the end. Give the view its
  environment objects inside. UIKit moves focus for no one else.
- Keyboard focus follows a stacked `DSSplitPane` to the page that opens and back to the row inside a `dsOverlayHost`.
  In a window without one the system decides where it goes.

### Custom renderers

A component opts in by collecting what it draws in a public configuration struct:

```swift
DSRendered(renderer: style.renderer, configuration: configuration) { DefaultSwitch(configuration: $0) }
```

To add a drawing, write a view that takes that configuration in `Renderers/`, then add one line to
`BuiltInRenderers.swift`:

```swift
register("mystyle.switch", for: DSSwitchConfiguration.self) { MyStyleSwitch(configuration: $0) }
```

Labels, traits and gestures stay on the component, outside `DSRendered`. An unknown key, or one
registered for another configuration type, draws the default. `DSSpinner`, `DSSwitch` and `DSSlider` opt in;
`RendererTests` registers its own drawings to keep this working. An app can call `DSRenderers.register` too.

## Build, test, capture

```sh
scripts/ios.sh test --app playground   # the library's tests, no simulator
scripts/ios.sh build --app playground
scripts/design-system/capture-ios.sh --out <dir> --styles opencode,hex --modes light,dark button button@1 compare:button
scripts/design-system/capture-ios.sh --out <dir> --size wide screen:saved   # on an iPad simulator on its side
```

`button@1` starts one screenful down. The sample screens of `shared/design-system/screens.md` are
`screen:<id>`, listed in the `SampleScreen` enum in the playground's `Screens/ScreensPage.swift`;
`screen:home@1` starts at the end. A screen keeps what a person does in `@State`, which a change of style leaves
alone and "Reset" clears. Taps with nowhere to go show the tap notice through `ScreenNotices`.
`screen:overlays:<overlay>` opens `bottomSheet`, `dialog`, `menu`, `snackbar` or `tooltip`.
`compare:<id>` shows a component in two styles, or in all of them on a wide window. The playground also takes `-dsStyle`, `-dsTheme`, `-dsMode` and
`-dsPage` as launch arguments.
