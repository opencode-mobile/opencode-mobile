# Playgrounds

What the three playgrounds (the web gallery's Library section, the Android app
and the iOS app) share, so a person who knows one finds the same things in the
others. The playground itself has one look, the same in every style: "The tool's
own look" below. Where this page names a control of the playground (a
Select, a Search Field, a Segmented Control, Tabs, a Tag), it says what kind of control
it is and how it works. It is drawn in the tool's look and is never the library's
own component.

## Areas

Foundations, Components, Screens, Compare, in that order.

## The tool's own look

The tool is everything that is not being shown: the bars, the controls and
their panel, the component list and its search, page titles, descriptions,
headings, captions, the settings table and Compare's names. **It looks the same
in every style and theme.** Only what is shown changes with them: specimens,
sample screens, the values on Foundations, Compare's A and B.

- **It has no colour.** The tool is neutral: near black in dark mode, white in
  light mode, so every colour on a page belongs to the style. The only colour it
  owns is its focus ring. What is selected has a quiet fill and full-strength
  text, never an accent.
- **Quiet and compact.** Text is 13, and 500 in weight where something is
  selected. A button or a menu has nothing round it until it is pointed at. Only
  a field (the search, a Select on a page) has a line round it.
- **Mode:** the tool follows the selected mode, so a dark specimen never lies in
  a white page. "system" follows the system. Its dark colours are its own, not
  the style's.
- **A stage** is the only place where a style shows: a panel in the style's own
  `bg` with the tool's `edge` round it, corners 10 and 24 of padding. All
  specimens of one group (one option, such as `size`) lie on one stage with their
  captions, 32 apart in a row and 24 between rows. On a window under 700 units it
  runs from side to side, with 16 at its sides and the edge above and below only.
  In Compare each of A and B is one stage under its bar.
- **Behind glass there is something to see.** A specimen whose `material` is `glass`
  in the selected style lies on a backdrop, which reaches 24 past it on every
  side: bars like lines of text, `sm` thick, `md` apart, in `textSubtle`, by turns 100, 80
  and 60% of its width from the start edge, and over them two discs as wide as `controlLg`, one in
  `accent` near the start and one in `warning` near the end. It is drawn from the style's
  own values, without a picture or a word, a screen reader skips it, and it takes no taps.
  A Settings row that draws `glass` has it too. An overlay that is drawn
  over a sample page has that page behind it instead, and a Top Bar, whose shapes
  lie on the bar, has none. The backdrop stays when glass falls back. A sample screen's
  frame is its stage.
- The edge is seen on every theme, at 1.3 : 1 or more against the page and against
  the stage, also where the two are the same colour.
- A caption under a specimen is the tool's: `caption` in `muted`. That reads on
  the `bg` of every theme, at 4.5 : 1 or more, and a new theme has to allow it.
- The tool draws its own controls. None of them is a component of the library,
  and none reads a value of the selected style. The library's glyphs are used,
  at 16 units with a line of 1.5; the chevron of a menu is 12.
- "Keyboard focus" in README.md holds for the tool as for the library. With a
  mouse a control is 28 tall. For a finger its target is at least 44, whatever it
  looks like.

| Colour | Light | Dark | For |
| --- | --- | --- | --- |
| `page` | `#FFFFFF` | `#0C0C0D` | The page and the bars |
| `side` | `#FAFAFA` | `#0C0C0D` | The component list beside a page |
| `raised` | `#FFFFFF` | `#38383D` | The chosen pill on a track |
| `text` | `#111113` | `#EDEDEF` | Titles, what is selected |
| `muted` | `#52525B` | `#A1A1AA` | Descriptions, captions, what is not selected |
| `faint` | `#6B6B74` | `#85858F` | Group labels, names of options, placeholders |
| `line` | `#00000014` | `#FFFFFF14` | Lines between parts of the tool |
| `edge` | `#00000024` | `#FFFFFF2E` | Round a stage and a field |
| `hover` | `#0000000A` | `#FFFFFF0D` | Under the mouse |
| `fill` | `#00000012` | `#FFFFFF17` | What is selected or pressed, and a track |
| `focus` | `#7C3AED` | `#A78BFA` | The focus ring |
| `danger` | `#B42318` | `#FF9B93` | What could not be drawn |

The last two digits of a value with eight are its opacity.

| Text | Size / line | Weight | For |
| --- | --- | --- | --- |
| `display` | 24 / 32 | 600 | A page's title on a window at least 900 units wide |
| `title` | 20 / 28 | 600 | A page's title on a narrower one |
| `heading` | 16 / 24 | 600 | A section, a group of the list |
| `body` | 14 / 20 | 400 | The description under a title |
| `ui` | 13 / 20 | 400 | Controls, areas, list rows, tables |
| `strong` | 13 / 20 | 500 | What is selected, a name in a list or over a column |
| `caption` | 12 / 16 | 400 | Captions, hints |
| `label` | 12 / 16 | 500 | Group labels, names of values, table headings |
| `code` | 12 / 16 | 400 | Names of options and settings, in the system's monospaced font |

Text is the system's sans font, without capitals. Corners: 6 for a control and a
row, 8 for a track, 10 for a stage. Space: 4, 8, 12, 16, 24, 32 and 64, with 40 at
the sides of a page and 16 on a narrow one. Lines are 1 wide; the mark under the
current area or section is 2. The focus ring is 2 wide, 2 clear of the shape. The
bar at the top is 48 tall. Only the chosen pill, the open panel and, in the apps, the bubble have a shadow.

### In the apps

- The navigation bar, the tab bar with the four areas, the style strip, the
  component list with its group labels and search field, the Screens list and its groups, page
  headers, the section tabs, option names, captions and the settings table are
  the tool. They take the colours, the text and the corners above.
- They may be the platform's own controls (a system bar, a list, a menu, a text
  field), coloured with these values: `page` behind everything, `line` under a bar
  and between rows, `text` as the tint, which also marks the selected tab. They
  are never `DS` components, and the app's own tint or theme does not follow the
  selected style.
- Every group of specimens lies on one stage that runs from side to side.
- A sample screen fills the whole window, the status bar area included, and all
  of that is a stage. The tool has no bar there: its controls are in a bubble
  over the screen, "The bubble on a sample screen" below. Every other page keeps
  its bar. The web keeps its bar on a sample screen too, and `bare=1` hides it.
- An overlay that a specimen opens is what is shown, not the tool. It is in the
  selected style, also where it covers the tool.
- The system's bars follow the selected mode, not the style.

### The bubble on a sample screen

In the apps only.

- **Closed** it is one round button, 48 wide at every text size, in `page` with a hairline in
  `line`, with the glyph `sliders` in `text`, 20 wide. It follows the mode, as the
  system's bars do. It takes no room, moves nothing on the screen, and takes no
  touch outside its circle. Its shadow, and its panel's, is black at 18%, 8 soft and 2 down, in both modes.
- **Where.** It starts at the trailing edge, its middle at two thirds of the window's
  height. It keeps 16 from the side of the safe area, 8 from its top and bottom, and 8
  above the keyboard: it moves up when that opens and back when it closes.
- **Moved.** It follows the finger. Let go, it goes to the nearer side in 250 ms, at the
  height it was dropped at; from the very middle it goes to the trailing one. A drag
  shorter than the platform's own threshold is a tap. Its place is kept as
  a side, leading or trailing, and a share of the window's height: across screens, when the phone
  turns or the window changes, and across restarts. Only a person's move changes
  what is kept; being pushed by a keyboard does not.
- **Quiet.** Four seconds after the last touch, or after the screen opens, it
  fades to 55% over 250 ms. A touch brings it back at once. It stays whole while its
  panel is open or a keyboard's focus is on it.
- **Open.** A tap opens a panel, 320 wide or as wide as the safe area less 16 at
  both sides, in `page` with a line in `line`, the corners of a stage and 12 of padding. It
  opens above the bubble, 8 from it; where that has no room, below it; then beside it; and where it fits nowhere it
  scrolls on the side with more room. It grows out of the bubble over 180 ms. The bubble stays in sight.
- **In the panel**, a row each, at least 44 high on iOS and 48 on Android: the
  screen's name as a `heading` on one line, cut with an ellipsis; "Screens", read as "Back to the
  playground"; the style with its theme; the mode; "Reset". On iOS the Overlays screen has one more
  before Reset, "Overlay", with its menu. A choice of
  style, theme or mode, and Reset, change the screen at once and keep the panel open.
- **Closing it.** A press outside, a drag too, when it is let go; the bubble; dragging the
  bubble, as the drag starts; the system's back on Android; and Escape, on Android when
  the key is let go, so that an overlay under the panel does not hear it too. The screen
  gets nothing of any of them.
- It lies over everything a screen opens, such as a sheet, a menu or an image
  viewer, so the style can be changed while that is open.
- **Leaving without it.** With the panel closed, the system's own way back leaves the
  screen, unless the screen handles it itself, as with an open sheet.
- **Without sight or touch.** It is a button named "Playground controls", collapsed
  or expanded, and first on the page for a screen reader and for a keyboard. It has an
  action "Move to the other side", so nothing needs a drag. Focus stays with the bubble and its open
  panel, and goes back to the bubble when it closes. With large text the panel
  scrolls. With reduced motion it goes, grows and fades at once.
- On a wide window it lies in the window and not in the phone's column, and
  starts at the window's trailing edge.
- **It is not part of the screen**: a tap on it works at once and leaves an open row of
  Swipe Actions open.
- **Before Android 13** the window of the closed bubble is a little larger than its
  circle and takes touches there too.
- **A capture has no bubble.**

## Style and theme

- A theme is one set of colours **inside a style**, so choosing one is part of
  choosing the style and never a control beside it. The styles are one Segmented
  Control: one track, the chosen style a raised pill. The pill carries that
  style's theme by name with a small chevron, "Hex · Graphite", and opens the
  themes of that style only.
- Where the styles do not fit on one line, the track wraps onto more lines, and in the apps, where it is a
  strip, it scrolls sideways with the chosen style in view. No style is ever out of reach.
- Where the track fills the width of a phone, the theme is a second row on the
  same track, under the styles: "Hex theme" at the start, "Graphite" with the
  chevron at the end. It is never above the styles, and never outside the track.
- A style with one theme shows its name only. There is no disabled menu.
- Each style remembers the theme it was last shown in: from Hex in Indigo to
  Linear and back is Hex in Indigo again. A style starts in the first theme of
  its file. The web remembers for as long as the tab is open.
- In an address, `theme` belongs to `style`. A theme that the style does not have
  gives the style's first; an address without one gives the last one used.
- Foundations lists the themes of the selected style under "Hex themes", each on
  its own `bg`, to choose from. A style with one theme has no such list.

## The preview

- Mode, text size and direction say how things are shown and hold for every
  style. They are a group of their own, "Preview", apart from the styles by a
  line, or on a phone by a heading.
- Mode is one button that switches light and dark (`sun` and `moon`).
- **Text size and direction change only what is on a stage**: specimens, sample
  screens, Compare's A and B and Foundations' samples. The tool keeps its own
  size and stays left to right, because its words are English. Captions are the
  tool's and keep their size. On a right-to-left stage they stand under their
  specimens, from the right.
- The person's own text size (the browser's, or its zoom) makes both larger, the
  tool and what is shown, and the tool holds up at 200%.
- What is wider than its stage scrolls sideways inside the stage. The page never
  does.
- **In the apps** the text size is the system's setting and makes everything
  larger, so the playground has no control for it. One that does have such a
  control changes only what is on a stage, and the same goes for the direction.
- Changing the style, the theme or the preview keeps the page, its scroll position
  and everything the person did on it: text typed, controls changed, the overlay
  that is open.
- What was done on a page never depends on the window: resizing it or turning
  the phone keeps all of it too.
- A sample screen has a "Reset" button (`refresh`) with these controls: on the web
  beside them, in the apps last in the bubble's panel. It puts the screen back in
  its first state. Leaving the screen does the same.

## Foundations

The title is "Foundations" with the style's name over it. Each block (colour,
typography, shape and so on) is one stage. Every colour swatch shows its role name
and its value (`#RRGGBB`) and has the tool's edge round it, so a swatch close to
the style's `bg` is still seen. A text role (`text`, `textMuted`, `textSubtle`, `accentText`) also shows its contrast
against `bg`, as "4.6 : 1". The Press block names the style's `press`, its `pressForm` (`platform` where the style says nothing) and its `pressedOverlay`.

## Components

- The list shows built components only, in their groups, under a Search Field
  ("Search components") that filters by title as it is typed in and shows
  "No components match" when nothing does. Planned components sit in one
  group, "Planned", at the end, closed until opened. Without any, the group is
  not there.
- The search looks at built components only, by title, ignoring case and spaces
  at the ends. While something is typed, groups without a match and the
  "Planned" group are not shown.
- A component page has the same three sections in the same order everywhere. A
  specimen is one drawing of the component with a caption under it; everything
  its caption does not name is the default: the first value of each variant, the
  first state, the component's sample content (the web's `sample`). Code Input's
  variants and settings are drawn `filled` and not in its first state, because
  empty cells look the same for `digits` and `secure`.
  1. **Variants**: one block per variant axis, in the catalogue's order, headed
     with the axis's name as the catalogue writes it (`emphasis`), one specimen
     per value, in order, captioned with the value. Then the component's extra
     examples, the web's `extra` rows, under the same headings; a platform
     leaves out an example that shows something only a browser does. A component
     without variants shows one specimen, "default".
  2. **States**: one block without a heading, one specimen per state, in the
     catalogue's order, captioned with the state, on the default variant only. A
     component with a single state shows that one. "pressed" is the settled press:
     the flat tint, or the wash on glass, on every platform, with no ripple, no
     hover and no haptic, so that a capture is the same each time.
  3. **Settings**: one row per setting, in the catalogue's order: its name, the
     current style's value, what a token step comes to (`md`, "12") and whether
     the style sets it or it is the default. The web then draws every value of
     each setting; the other two need not. Where `glass.json` refuses glass for this component in the theme, mode and
     platform that is shown, the `material` row (`actionMaterial` on Top Bar) has one more line, `caption` in `muted`: "Glass is not readable enough in
     this theme, so it is drawn solid." It stands there whatever the setting is, and a specimen drawn with `glass` is its fallback. The line is not there for a
     fallback that the person's own system setting brings.
- **Named looks.** A component with `looks` in the catalogue has one more row, `look`, first in Settings. It names the looks the current style defines, the common ones in
  the catalogue's order and then the style's own, with the settings each changes ("onPicture: secondaryFill surface"), and under them in `muted` the common names it does
  not define: "Not in this style: quiet, strong". All three platforms draw it: the default first, then a specimen for each look that is defined, with its name as the caption, in
  the variant its settings show in (a `secondary` button for `secondaryFill`). A look `onPicture` is drawn as on a Picture Overlay with `sample:2`. A style without any says "No looks in this style" and draws none.
  Compare draws the default only.
- **What the additions of a component show**, as extra examples under Variants, the same on all three:

The app's own glyphs in the examples are `app.scooter` (`mirror`, `solid`, `filled: [0, 1]`) and `app.compass` (`shape: true`), with these paths:

```
app.scooter  M3 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0 | M16 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0 | M8 17.5h5a5.5 5.5 0 0 1 4.8-5.4 | M13.5 4.5H16l2.2 10.5
app.compass  M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20z | M16.5 7.5l-3 6l-6 3l3-6z
```

| Component | Examples |
| --- | --- |
| Icon | A glyph of the app's own beside a library one: each size, muted and accent, outline and solid, and one made of filled areas |
| Avatar | Every size with initials, a glyph and a picture; a dot, a count of 3, "99+" and a glyph `plus`, each `top` and `bottom` |
| Icon Button, Media Tile | `badge` as a dot, a count and a glyph, `top` and `bottom`; on a Media Tile a Tag too, on each shape |
| Button, Icon Button, Chips | All sizes on one line, with a glyph and a label; `match` beside a regular Button; two lines of `mini` Chips |
| Text Input, Search Field | `trailing` as an Icon Button, a `mini` Button and an Icon, empty and filled; one in 200 units, where the label goes |
| Action Tile | `inline` with a chevron, and with a compact Button |
| List Item | Three rows for each `leadingSize`; each `tone` with `title` and with `row`; `three` lines with each `trailingAlign`; an Image at the end |
| Top Bar | One action with a look among tonal ones; a `badge` on the leading button; the subtitle above |
| Bottom Sheet, Modal | A close button in the head; a foot with a row over the actions; the three values of `edge`, `aboveBar` over a Tab Bar that works |
| Screen Scaffold | Each floating place alone, all together, and a `floatingBar` with a field between two round buttons |
| Carousel | `paged` with `indicator: over` |
| Chat Message | Each kind in a group of three; a `reply` with a heading, a list, a wide code block and actions; `failed` with its action; `working` with and without words |
| Chat Thread | Two days: a question, a working row, an answer with code, three short messages of one person; `newBelow` in a box 6 times `touch` tall |
| Clamped Content | Rendered Markdown at each height; one short enough to have no button; on a sunken Surface |
| Picture Overlay | A gallery with a count and dots; a teaser with a flag, a button and words at the bottom, and at the top; one in 160 units |
| Media Header | In a frame that scrolls: `over` and `under`, with an Avatar, each `height` |
| Page Section | Each `ground` with rows between two parts of a page; one with a `band` header |

- Specimens that hug their content flow in rows on the stage of their group; one
  that fills its width takes a line of its own. A specimen in an `inverse` tone
  sits on `surfaceInverse`, inside the stage. The page has nothing else: what a component accepts is read
  off the captions. A planned component's page shows its variants, states and
  content as words.
- Under the title sits a row of Tabs, "Variants", "States", "Settings", of one
  family with the areas at the top, that stays in view while the page scrolls and
  marks the section being read, and a quiet "Compare" button that opens
  Compare on this component.
- The last specimen can scroll clear of anything that floats over the page.

### Turning the page in the apps

- On Android and iOS a sideways swipe on a component page goes to the next or the
  previous component, in the order of the component list, group by group,
  whatever is typed in its search. The page follows the finger. It stops at the
  first and at the last component.
- A specimen that scrolls or drags sideways keeps a drag that starts on it, to
  the end of that drag. Nothing of it is handed on to the page, also not when the
  specimen is already at its end. A drag that starts anywhere else turns the page.
- On iOS a drag from the leading edge stays the system's way back.
- The style, the theme and the mode are kept. Every page starts at its top. Back
  goes to the list, which shows the component that was seen last.
- In right-to-left the swipe is mirrored. Sample screens do not turn like this.
- The swipe is the only way to turn the page: no buttons, no names of the
  neighbours, no "12 of 91", no keys. The playground is an internal tool, and for
  whoever cannot swipe the component list is the way to any page. The web has no
  such thing.

## Screens

- The screens come in groups, one at a time: **Generic**, the invented app's own screens, and
  one group for each style that has screens of its own, named as the style. `screens.json` says which
  group a screen is in. Generic is first, then the styles in the manifest's order. A style without
  screens has no group.
- **The control.** On a window at least 900 units wide on the web, or 840 in the apps, the groups are a list
  beside the page, drawn as the component list is, with the number of screens at the end of
  each row in `faint`. On a narrower one they are one Select, "Screens of", over the page. Its
  field and each of its choices show the name and the number, "Spotify · 3". A number counts every
  screen of the group, web-only ones too. A screen reader hears "Spotify, 3 screens".
- **Choosing a style's group also chooses that style**, in the theme it was last shown in, so its
  screens open looking like the app they follow. The Style control shows the new style at once, and a
  screen reader hears both: "Spotify, 3 screens, shown in Spotify". On a window where the Style control is behind a button,
  the style's name beside that button changes. Mode stays, as it belongs to the preview. Each
  screen's description names the mode it was made for.
- Choosing the chosen group again does nothing in a Select. When the style is not the group's own, a button beside the Select, "Show in Spotify",
  brings it back, and focus then goes to the Select. Generic has no such button.
- The Style control still changes the style afterwards, and that does not change the group: Spotify's
  screens in Wise are one choice away. Choosing a group of the list again, the chosen one too, brings its style back.
  Choosing Generic leaves the style alone.
- Only choosing does this. A link, an address, Back or a restart shows the group and the style they name.
  An address that names a group and no style opens in the style of the group.
- The group is kept: on the web in the address as `group`, by its id, and in the apps across restarts, like the
  style. With nothing kept it is Generic. Opening a screen by its address makes its group the one the Screens
  area shows next, and leaves the style alone.
- A screen that has a layout or a drawing of its own, next to the library's components, says so under its picture and on its page:
  "Part of its layout or drawing is its own, not a library component." Its notes in `screens.md` say which part.
- A page of the group shows its screens in the file's order, as before: pictures on the web, a list in the apps.
- **Web-only screens** (`webOnly` in `screens.json`). The apps show such a group like any other, with its number, and
  choosing it chooses its style. In place of the screens stands one line, `body` in `muted`:
  "These screens are drawn on the web only." In a group that has both, the line stands under the screens and says "1 more screen is drawn
  on the web only", or "2 more screens are". An app asked for such a screen by its id opens the group with that line, and its capture script stops with
  "`<id>` is drawn on the web only". The mark is there until both apps draw the screen; an app that draws it before the other lists it like any other. `screens.test.mjs` holds that both apps draw every screen without the mark.

## Compare

- Compare shows two styles, **A and B**, and never more. A starts as the current style, B as the next
  in the list. Choosing the style the other one has swaps the two. Choosing A or B does not change
  the current style. Changing the current style with the Style control makes it A.
- **On a window at least 700 units wide** they stand side by side, each half of the width. Over each stays a bar with its
  Select, its own choice of theme where the style has several, and the two step buttons. The two lie in one page and scroll
  together, and the same specimen starts at the same height in both.
- **On a narrower window** one of them is drawn, full width. One row holds two Selects that choose A and B, and a
  Segmented Control with the two style names picks which one is drawn, with the theme of the style shown in its pill, or on a second row of
  the track where the pill has no room for it. Where that does not fit on one line, as on a phone, the switch
  moves to a line of its own below, across the full width, and the Select for
  what is compared may join the other two on the line above it. Switching keeps
  the scroll position, so the same specimen stays under the thumb.
- **The step buttons**, `chevronLeft` "Previous style" and `chevronRight` "Next style", go through the styles in
  the manifest's order, round the end, and pass over the style the other side has. Side by side each side
  has its own pair, right after its Select. On a narrow window there is one pair, at both ends of the switch, and it changes the style
  that is drawn. In right-to-left nothing changes, since the tool stays left to right. Focus stays on the button, and a screen reader hears
  the new name.
- What is compared is chosen with a Select: "Overview" or any built component.
  A component shows its page's Variants and States, in the same blocks and with
  the same captions.
- Every style draws in the theme it was last shown in. Choosing a theme for A or B
  does not change the current style. Mode, text size and direction are shared.
- **A and B are one page seen in two styles**, at every width. There is one state: a switch turned on in A is on in B, text typed
  in one stands in the other, and an overlay that is opened is open in both. Side by side the other one follows at once,
  without a movement of its own. What belongs to a hand stays where the hand is: focus, a press, the pointer, a drag until it ends, and how far something inside
  a specimen is scrolled. Changing A, B, or the width of the window keeps the state. Leaving Compare, or
  choosing something else to compare, ends it.
- On the web `a` and `b` are in the address, by the styles' ids.
- Overview is the same list everywhere, top to bottom: Buttons primary
  "Continue" and secondary "Cancel" in a row; Text Input, label "Email", value
  "robin@example.com"; Search Field, placeholder "Search routes"; a row of
  Switch on, Checkbox checked and Radio selected; Chips "All" (selected),
  "Nearby", "Saved"; Segmented Control "Day", "Week" (selected), "Month"; a
  List Group of two List Items, "Harbour and back" / "4.2 km · 52 min" with a
  chevron and "Notifications" with a Switch; a Card, title "Morning loop",
  body "A flat walk along the river.", Button "Start"; Tags neutral "Draft",
  success "Done", danger "Late"; Snackbar "Route saved", action "Undo".
- Overview has no captions or headings. Its ten parts are 24 apart, 16 in from
  the edges of the stage, and each takes the full width except the two Buttons, the row
  of controls, the Chips and the Tags. In full: the Buttons are regular size,
  `sm` apart; the Text Input sits in a Form Field "Email" with no helper, state
  `filled`, kind `email`, no icon; the Search Field is `empty`; the Checkbox and
  the Radio have no label, and the three controls are `lg` apart; the Chips are
  single selection, layout `wrap`, without icons; the Segmented Control has
  width `fill` and text only; the List Items are one or two lines as given,
  without leading icons, the Switch on; the Card is the default emphasis,
  without media, its Button primary; the Tags are `xs` apart, without icons; the
  Snackbar is tone `neutral` and drawn in place. The controls work; nothing here
  shows a tap notice.

## Wide screens

- A sample screen has one or two forms, `phone` and `wide`. `screens.md` says
  which screens have two and in which one they open; every other screen is a
  phone. They are one screen, not two: it is drawn from the same components,
  and the window's width decides, as the readings of Screen Scaffold, Navigation
  Rail and Split Pane say. What was done in one form is still there in the other.
- The wide form is judged at 1194 by 834 units, a tablet of 11 inches on its
  side. Any window from 1100 by 750 shows the same.
- **In the apps** the window is the frame, and nothing is scaled. On a window
  at least 840 units wide a screen with a wide form fills the window and so
  shows it. On anything narrower, a phone included, it opens all the same and
  shows the form that fits. The Screens list gives such a screen a neutral Tag
  "Wide" and, on a window under 840, the line "Its wide form needs a window at
  least 840 units wide". There is no control to choose a form: turning the
  tablet or resizing the window does that.
- A screen with a phone form only is drawn on a window of 600 units or more in
  a column 402 units wide and at most 874 tall, centred, with the tool's
  edge around it, so it is judged at the size it was made for. Its overlays
  stay inside the column.
- **On the web** a screen with two forms has a control "Size" with "Phone" and
  "Wide". The wide one is a frame of 1194 by 834 units with a status strip of 24,
  under the page's title and across the page. It is scaled down to fit the window in both directions, to half
  its size at the least. A window under 900 units has no "Size": it shows the
  phone form and says that the wide one needs a window at least 900 units wide.
  Compare styles draws the chosen form for A and B, and the Screens page the
  one a screen opens in, the wide one at half its size.
- **Captures.** All three scripts take `--size phone|wide`, `phone` when it is
  left out. `wide` fails for a screen that has no wide form, and adds `-wide` to
  the file's name after the page. The web's window is then 1194 by 834. Android
  sets the shared emulator to 1194 by 834 dp (`wm size 2388x1668`, `wm density
  320`) and puts both back afterwards, so it needs no tablet emulator. iOS needs
  an iPad simulator whose window is 1194 by 834 or a little more on its side
  (11 inches) and starts the app with `-dsSize wide`, which asks its scene for
  the landscape orientation, because `simctl` cannot turn a simulator.

## Web only

- The bar at the top is the same on every page: the areas, the styles, the
  preview. On a window at least 900 units wide a sample screen's title, its
  overlays, "Reset" and "Compare styles" sit in a column beside the phone frame, and the frame is scaled down when needed so
  the whole phone, with anything a tap shows inside it, fits in the window
  without scrolling.
- On a narrower window, or when the controls would not fit on one line (large
  text in the browser), the styles and the preview collapse into one labelled "Settings" button that opens them as
  a panel. Beside it stand the style, the theme and
  the mode by name on one line, or the style alone where they do not fit. On a sample screen the panel also holds "Reset", which closes
  it, and "Compare styles", and the page shows the screen's title, in the tool's `title`
  and without its description, so the phone frame starts high. While the
  panel is open Tab stays in it and its button, and Escape closes it and returns
  focus to the button. When a change of size puts the controls behind that button,
  keyboard focus that was on one of them, or on a control of a Compare side
  that is no longer shown, goes to the button. When they come back, focus on the
  button goes to the chosen style. The page stays where it was read.
- Nothing reaches past the window's edge at 390 units wide, at 200% of the
  browser's text or of the preview's, page
  titles use the tool's `title` under 900 units so they do not break inside a
  word, and the bar that stays in view takes at most a quarter of the height.
- Only the web has "Compare styles" on a sample screen. It shows that screen in A and B by the rules of
  Compare: the same two, the same Selects and step buttons, one state, an overlay open in both. Side by side it needs a window at least
  900 units wide; on a narrower one it has the switch, with the phone frame as wide as the window
  allows. Each frame scrolls by itself. Two wide forms that do not fit side by side at half their size stand one above the other.
  The apps have no such page: switching the style on the screen itself shows the same, with its state kept, and
  neither app shows a screen in several styles at once.
- Opening a page moves focus to its heading, and a section's tab moves it to the
  heading of its section, so the next Tab goes on from there. The phones on the
  Screens page are pictures: nothing in them takes focus. An overlay keeps focus
  only when a person opened it or its screen is the only one on the page.
- An overlay that opens past the window's edge scrolls the page just enough to
  show it.
- A specimen of a state that lasts only as long as a movement is a picture:
  nothing in it takes focus or taps. Those are `dragging`, `lifted`, `pulling`,
  `armed`, `committed`, `entering` and `leaving`.
- The playground's own bars follow "Keyboard focus" in README.md too: what has
  focus comes clear of every bar that stays in place, going back as well as
  forwards. A change of size keeps the reader's place, also where it changes the
  layout.
- A specimen, a screen or a page that cannot be drawn says so in its own place,
  with the reason, and everything round it is still there. The local server
  builds the spec with the current code on every request.
