# Design system library spec

The source every renderer reads. Android (`android/design-system`), iOS
(`ios/DesignSystemKit`) and the web gallery load these files and draw from
them. When a renderer and this folder disagree, this folder is right and the
renderer has a bug.

| File | Holds |
| --- | --- |
| `catalog.json` | Every component: its variants, states, content, and the style settings it reads with their defaults. `defaults` names the value of a variant that a caller leaves out, the same on every platform: an Icon is `medium`. Where it names none, say the value: the platforms may differ |
| `glass.json` | Where glass is refused because it could not be read. `sync` calculates it; nobody edits it |
| `icons.json` | The glyph set as stroke paths on a 24 unit grid, generated from Lucide by `scripts/design-system/icons.mjs`, which draws four itself: `circle`, `priority`, `triangleDown` and `seal`. A glyph keeps its drawing when Lucide changes its own, and a new one that the app has too takes the app's |
| `renderers.md` | How each custom renderer a style names is drawn |
| `screens.md` | The sample screens every playground builds, with their exact content |
| `screens.json` | The same screens as data: title, group, the mode to judge each in, and which are drawn on the web only |
| `playground.md` | What the three playgrounds share: areas, controls, the Components, Screens and Compare pages |
| `samples/` | The texts Rendered Markdown is shown with, and what they parse to. `numbers.json`: what counts as a number, with cases to test against. `actionRow.json`, `topBar.json` and `menu.json`: sizes and places, as cases |
| `styles/manifest.json` | The styles that ship, in display order, and the default |
| `styles/<id>.json` | One style: colour themes, typography, shape, spacing, size, stroke, elevation, motion, press and focus behaviour, per-component settings |

`node scripts/design-system/tool.mjs sync` copies the JSON files into the Android
and iOS library bundles. `node scripts/design-system/tool.mjs check` validates
every style against the catalogue, checks its contrast and fails when a platform
copy is stale.

## Three layers

1. **Core.** What a component is: `catalog.json`. A Button has `primary`,
   `secondary`, `tertiary` and `danger` emphasis and a `loading` state. The
   core never names a colour, a font or a number.
2. **Style.** How it looks: one `styles/<id>.json`. Swappable at runtime.
3. **Theme.** A colour set inside a style, each with `light` and `dark`.
   A style has one or more.

App code calls the component with catalogue names only, for example
`DSButton(emphasis = primary)`. It never passes colours, radii, fonts or
paddings, and no component accepts them.

## Style file

Lengths are density-independent units: dp on Android, pt on iOS, px on the
web. Text sizes follow the user's text size setting (sp, Dynamic Type scaling,
rem), unless the app says how large text is: "Text size" below. Colours are `#RRGGBB` or `#RRGGBBAA`.

| Field | Meaning |
| --- | --- |
| `themes[].light` / `.dark` | One value for every colour role in `settingTypes.color`. A role named in the catalogue's `colorFallback` may be left out, and is then the role given there. "Roles a style may leave out" below |
| `typography.<role>` | `family` (`sans`, `serif`, `mono`, `rounded`), `size`, `weight` (100 to 900), `lineHeight` (absolute), `tracking` (em), `case` (`none`, `upper`) |
| `platforms.<id>` | What differs on one platform, and may be left out. "Where an app differs between its platforms" below |
| `shape` | Corner radius per step, `none` to `full`. `full` is a pill unless the style sets it lower |
| `spacing` | Gaps and paddings per step. `screen` is the page edge |
| `size` | Control heights, the smallest touch target, the row height, icon sizes |
| `stroke` | Border widths per step |
| `icon.strokeWidth` | Line weight of every glyph, on the 24 unit grid |
| `elevation.<level>` | A shadow: `x`, `y`, `blur`, `opacity`. Colour is the theme's `shadow`. `blur: 0` is a hard copy of the shape, offset |
| `motion` | `quick`, `standard`, `slow` in ms, `easing` as a cubic bezier, `pressScale` |
| `state` | `press`, `pressForm` (`platform` or `flat`; left out it is `platform`), `pressedOverlay`, `disabledOpacity`, `focusWidth`, `focusOffset`, `solidBorder` (`fill` or `border`) |
| `alpha` | The exact strength of a colour role, and may be left out. "A share in percent" below |
| `components.<id>` | Overrides of that component's settings, and an optional `renderer` |
| `looks.<id>.<name>` | A named look of that component: the settings it changes. "Named looks" below |

Font families map to the platform: `sans` is the system font, `serif` and
`mono` the system serif and monospace, `rounded` the system rounded face
where one exists (iOS, web `ui-rounded`) and `sans` elsewhere. Text with
`case: upper` is upper-cased by the component when it draws, with the current
locale. Callers always pass normal text.

A `weight` between two hundreds, such as 580, is drawn as it is where the
platform's font has it. Where the font has steps only, it is the nearest step
it has, and of two equally near the heavier: 580 is drawn as 600 and not as 500.

### Text size

How large text is drawn is the app's to say and not a style's, because it has to be the same for the library's text and the app's own beside it.
The theme host takes a `textSize`:

- **`system`**, what it is when the app says nothing. Text follows the person's setting as the platform scales it, without a limit.
  On Android that is the density the host stands in, so an app that provides a density of its own for a part of a screen has said it already.
- **`given(scale)`**. Every size, line height and tracking is multiplied by `scale`, a number above 0, and the person's setting is not looked at again.
  It is for an app that keeps some text at a fixed size, or stops at a largest one: it passes the number it draws its own text with, 1 for text that does not grow.

A host inside a host may give another. The innermost counts, and the two are not multiplied. What opens over the page, such as a menu, takes that of the place
that opened it. Whatever else goes by the text size, a glyph that grows with its words or a row that stacks above a limit, goes by the scale that is drawn and
never by the person's setting on its own.

**Icons.** An icon beside words follows its platform. On iOS it grows with the text, up to twice its size, unless the caller says `dsKeepsIconSize()`.
On Android and the web it keeps its size, unless a reading says that it grows with its words.

### Where an app differs between its platforms

A style looks the same on every platform. `platforms.<android|ios|web>` in a style is the exception, for a style that follows a shipped app which differs between its own
platforms, and what it says holds on that platform only. OpenCode is the one style with it, and it can say eleven things:

- `lines`, how tall the lines of all text are. Left out, every line is the role's `lineHeight` tall, the first and the last too, with the role's `tracking`.
  - `font`: the lines keep the height and the tracking the font has by itself there, and a role gives only its family, size, weight and case.
  - `trimmed`: from one line to the next it is the role's `lineHeight`, with the role's `tracking`. Above the first line and below the last there is only the font's own
    height, with nothing added, so a text of one line is as tall as the font makes it. Compose draws text like this when it is told nothing.
    `tracking` is given in `sp`, not in `em`: the same at the usual text size, and with large text, which Android enlarges less than small text, the room between the letters grows as an app's own does.

  Neither changes a padding, a least height or a target. What stands level with a line, such as a glyph beside the first one, goes by the line as it is drawn. OpenCode has `font` on iOS and `trimmed` on Android.
- `typography`, on Android only, a value of its own for the role `supporting`, which may add `lines: whole`: every line of that role is as tall as its `lineHeight`, the first and the last too, with the words in the middle,
  also where the platform's `lines` is `trimmed`. Its `tracking` is given in `sp` as with `trimmed`. No style of the library has one.
- `haptics`, which controls tick there: "Haptics" below.
- `state`, how a press looks there: `press`, `pressedOverlay` and `focusOffset` in the place of the style's own `state`, and `pressScale` in that of `motion`. `pressPlace`, on Android `hoverOverlay`, `focusOverlay` and `pointer`, and on iOS `pressLeast` and `holdHaptic`, are said only here: "Press, hover and haptics". OpenCode says
  `press: scale` and 0.97 for iOS.
- `components`, a few settings of a few components. They are read before the style's own `components`, and after a named look.
  - Switch, `onColor` and `thumbColor`. The app's switch that is on is its ink on Android and its accent with a white thumb on iOS.
  - Button, `labelAlign` and `disabledMix`; Button Group, `pressPlace`; Split Button, `corners`; Section Header, `trackingGrows`; Text Input, `strokePlace` and `areaPlaceholder`; Search Field, `strokePlace`, `clear`, `markColor`, `clearColor`, `clearCross` and `clearFocus`; Form Field, `countDigits`; Snackbar, `actionOverflow`, `hold`, `tap`, `announce`, `travel` and `shadowForm`; Dialog, `travel`, `shadowForm` and `actionSize`; Bottom Sheet, `footRoom`; Focus Ring, `place`; Feature Item, `titleText` and `titleWeight`; Stat Tile and Meter, `unitOrder`; Slider, `thumbShadow` and `defaultMarkColor`; Segmented Control, `thumbShadow` and `trackCut`; Inline Notice, `ground` and `actionOverflow`; Split Pane, `activeColor`, `handleColor`, `handleHover`, `handlePress` and `closing`; Card, `strokePlace`; Menu, `headingText`, `headingWeight`, `width`, `press`, `runs`, `noRoom`, `countDigits`, `trackingGrows` and `separatorStroke`; Top Bar, `fill`, `actionMaterial`, `actionPress`, `titleTarget`, `titlePress`, `subtitleKeeps`, `rowHeight`, `ruleReach` and `windowControls`; Tag, `text`, `textSmall`, `neutralColor` and `labelCut`; Key Value Row, `stackedText`, `gap` and `inlineOverflow`; List Group, `strokePlace` and `separatorStroke`; Empty State, `titleText`; Charts, `range`, `gapWidth`, `baseline` and `highColor`; Segmented Control, Chips, Tree Row and Selectable Card, `press`; Section Header, `actionPress`; Stat Tile, `gap`, `labelText` and `detailText`; Button, `press`, `disabledLine` and `labelCut`; Tree Row, `subtitleColor` and `chevronColor`; Feature Item, `bodyColor`; Action Tile, `disabledColor`; Slider, `trackColor`, `thumbFill`, `tickPassed` and `defaultMark`; Meter, `trackColor` and `rowSplit`. The app's two sides differ there in the size and the colour of a few words, and in where a hairline lies and how thick it is. Their charts were drawn apart from each other.
- `corners`, on iOS only. Left out it is `arcs`: where a corner takes up most of a side, as at the ends of a pill, it is an arc of a circle. `system` is the platform's own continuous
  corner at every radius, as SwiftUI draws a `Capsule`, and what is round and square stays a circle. Android and the web have arcs in any case.
- `pixels`, on iOS only. It is about an edge or a line of text that lies between two pixels. Left out it is `auto`: the library rounds it as it draws. `system` rounds it as the platform's own views do: the library
  adds no clip, scale or layer that changes nothing, and a fill ends exactly where its content does. It is for an app whose own views stood there before, and moves an edge by a pixel at most.
- `glass`, on iOS only. Left out it is `auto`: "Glass" below, with the see-through fill and `text` for every word. `system` leaves what stands on glass in the colours it has on the solid surface.
  It is for an app that shipped so. "What is guaranteed" does not hold there, so no other style may have it, and a neutral surface inside is still a wash. The fallback is the same as ever.
- `glassRefused`, on iOS only. It is about a person who has asked for less transparency or more contrast. Left out it is `solid`: the fallback of "Glass" below. `system` keeps the system's glass, which the system itself then draws denser.
- `looks`, a few settings of a few looks the style defines, in the place of what the look itself says: `strokePlace`, `material` and `shadowForm` of Surface; `titleText`, `titleWeight`, `tagGap` and `press` of Selectable Card; `text`, `weight` and `press` of Link; `secondaryFill` of Icon Button; `fill`, `text`, `padY` and `letterFace` of Chips; `subtitleText`, `subtitleWeight`, `captionText`, `statusText`, `staleColor`, `captionDigits`, `footerStroke`, `disabledPart`, `pressPlace`, `strokePlace`, `measures`, `subtitleColor` and `disabledSubtitle` of List Item; `text`, `weight`, `reveal`, `labelFit` and `press` of Swipe Actions; `surfaceFill`, `surfaceLine`, `shadowForm`, `material` and `press` of Floating Action Button.
- `between`, sizes between two steps, of Selectable Card, Surface, Top Bar, Menu, List Item, Swipe Actions, Chips, Button, Icon Button, Split Button, Floating Action Button, Section Header, Charts, Card, Stat Tile, Segmented Control, Tree Row, Slider, Meter, Snackbar, Dialog, Modal, Bottom Sheet and Search Field only. Each one takes the place of the same size in the style's own `between`.
  OpenCode has clear glass for its dock and its message box on iOS, `surface.glassGround` 0, and there a file with its folder under it is 40 tall.

- `moves`, how something moves there: "How something moves" below. Each one takes the place of the same one in the style's own `moves`.

`check` refuses any other component or setting there. A second use is a decision of its own, and not a way round a rule of this file.

### Roles a style may leave out

These are for styles whose app has a size or a colour that the others do not. A style that leaves one out draws it as the role beside it,
so a screen may ask for any of them in every style. `check` holds each like the role it stands for.

| Role | Without it | For |
| --- | --- | --- |
| `displayLarge` | `display` | The one very large title of a page, about 50 units |
| `figure` | `title` | An amount that is the subject of the page |
| `bodyTight` | `body` | Dense reading text with little room between its lines, such as replies, or a second and smaller body |
| `micro` | `labelSmall` | The smallest words: under a number, under the glyph of a bar, small print |
| `supporting` | `caption` | The small line under a title, and the few words beside it that say when or how much |
| `selection`, `onSelection` | `accent`, `onAccent` | The `solid` fill of what is chosen, where the app does not use its accent there: Chips, and a Select shaped as one |
| `textSoft` | `text` | Long reading text a little softer than a title. Text with `tone: soft`. It is read anywhere `text` is |
| `textStrong` | `text` | Titles, in an app whose titles are stronger than its text. "Strong titles" below |
| `textFaint` | `textMuted` | Marks beside something stronger. "The faintest words" below |
| `glyphMuted` | `textMuted` | A glyph at rest, in an app that draws its glyphs in a colour no words have: `chevronColor` and `glyphColor` of Tree Row. `check` holds it at 3 : 1 |
| `surfacePressed` | `surfaceSunken` | The fill of a tile while it is pressed, in an app that changes the ground and lays no tint over it: `press: ground` of Action Tile. `check` holds `text` on it |
| `surfaceFloating` | `surfaceRaised` | The fill of a small button that floats over a page, in an app that lifts it off a dark page: `surfaceFill: floating` of Floating Action Button. `check` holds `text` on it |
| `glyphFaint` | `borderStrong` | The ring of a choice that is not chosen, in an app that draws it fainter than the line of a field: `ringColor` of Selectable Card, and `chevronColor` of Tree Row. `check` holds it at 3 : 1 as it does `borderControl`, so it needs an accepted exception |
| `sliderMark`, `sliderMarkPassed` | `border` | The dots of a stepped Slider with `tick: dot`, on the empty and on the filled part of its track, in a theme whose `border` is lost on its track. As with the track itself, `check` holds them to nothing |
| `surfaceQuiet` | `surface` | A block that lies as flat as its page and is known by its line: `fill: quiet` of List Group, Picker, Card, Dialog and Modal |
| `borderSoft` | `border` | A second, quieter hairline inside a block or round a field: `separatorColor` of List Group and Picker, `ruleColor` of Top Bar, `lineColor` of Text Input and Search Field, `color` of Divider |
| `link` | `accentText` | Words that lead somewhere, in an app whose accent is no colour. Text and List Item with `tone: link` |
| `bgDeep` | `bgSubtle` | A ground darker than the page: a band between posts, a field in a dark bar |

### The faintest words

`textFaint` is for what is not content. `check` holds it at **3 : 1**, not 4.5, on every ground a page or a card can have, so a style takes the
nearest colour to its app's that reaches that. It may be used for:

- the glyph of a row that has no value yet and invites one, such as "Add a date": List Item with `tone: faint`. Its words are `textMuted`;
- the handle of a Split Pane, `handleColor`, which has a name of its own for a screen reader;
- a unit or a mark beside a value that is itself in `text`: Text and Icon with `tone: faint`;
- `highText` of a `bar` in Charts, `highColor`, whose values a screen reader hears one by one. It is words, so it holds 4.5 : 1 and needs an accepted exception;
- `subtitle` of a Tree Row, `subtitleColor`, under the same two conditions;
- a `status` of a List Item in the tone `stale`, `staleColor`, under the same two conditions;
- a glyph that repeats what words beside it say: `leadingColor` and `chevronColor` of List Item, `tertiaryColor` of Icon Button.

It may not be used for a placeholder, a caption, a heading, the label of a tab, a subtitle, or any words that say something found nowhere else: those are
`textMuted`. A placeholder is often the only name or instruction a field shows, as in a Search Field or the field of a chat, and a field cannot know whether it is. `check` refuses a setting that offers it anywhere but in the places named here and on a placeholder, where `placeholderColor: textFaint` fails in every style but one with an accepted exception. A `tone` is the caller's, and no check sees what its words say.

### Strong titles

With a `textStrong` the roles `displayLarge`, `display`, `figure`, `title` and `heading` draw in it where they would draw in `text`: Text with the default tone, and
the title of a bar, a panel or a card. Text with `tone: strong` draws in it in any role. On a fill, on glass and in a button a title keeps the colour of what it stands on.
A Card that is pressed as a whole is still a card and not a button: its title draws in `textStrong` whether or not it can be pressed.

### A dot of its own colour

`leadingDot` of a Button and of a chip is a colour, `#RRGGBB`: a disc of 10 units in place of the `leadingIcon`, for a label that has a colour of its own.
It is content. The words beside it say the same, so it is held to nothing.

### A tint from a picture

A Mini Player and a Media Header take a `tint`: one colour, `#RRGGBB`, that the caller takes from the picture they show. It is content and not
a setting, and the caller gives one for the mode the page is in. The component never draws words it cannot vouch for on it: the tint is laid over
`bg` at 100%, 90%, 80% and so on, and the first of these on which the words reach 4.5 : 1 is the ground. Those words are, on a Mini Player,
`text` at 80%; on a Media Header `text` and `textMuted` on the tint itself, and `text` on 80% of it over opaque white and opaque black. When none does, the ground is `bg`.

## Component settings

Each component lists its settings under `style` in the catalogue. A setting
has a `type` (its value is a step of that token scale) or `options` (its value
is one of those words), and a `default`. `needs` names other settings of the
component and the values with which this one works; with any other value it
counts as its default.

A renderer resolves a setting in this order and uses the first hit:

1. `style.looks[<id>][<name>][<key>]`, when the instance names a look, then the same of `<parent>`
2. `style.platforms[<platform>].components[<id>][<key>]`, on that platform
3. `style.components[<id>][<key>]`
4. `style.components[<parent>][<key>]`, when the catalogue entry has `extends`
5. the catalogue default for `<id>`
6. the catalogue default for `<parent>`

A component with `extends` reads its parent's settings as well as its own.

### Named looks

A style draws a component in one way, its default. Where its app draws the same part in a second way, a grey button beside
the outlined one, a white disc on pictures and a grey one in rows, the style gives that second way a name:

```json
"looks": { "iconButton": { "onPicture": { "secondaryFill": "surface" } } }
```

An instance picks it with `look`: `DSIconButton(emphasis: .secondary, look: .onPicture)`. **A look sets settings the component
already has, to values they already allow, and nothing else**: no colour, no number, no renderer. What it leaves out is as the style
has it, `needs` is looked at with the look's values in place, and variants, states and content stay the caller's.

- **Without a name, and with a name the style does not define, the default is drawn.** So a screen written for one style reads in every other
  one. That is not a mistake and is not reported. A screen must therefore not need a look to be understood or used.
- **Which components.** Those with `looks` in the catalogue: Surface, Card, Divider, Image, Button, Icon Button, Button Group, Text Input, Chips, List Item, List
  Group, Tag, Top Bar, Tabs, Screen Scaffold, Bottom Sheet, Modal, Chat Message, Media Header and Page Section, and what extends one of them.
- **Common names** stand in the catalogue and say what a look is for, not what it draws. A style may define any of them and need define none:

| Name | For |
| --- | --- |
| `quiet`, `strong` | Less, or more, weight than the default |
| `joined` | Button Group: its Buttons as one shape with a line between them, whatever the others do |
| `accent` | Words or glyphs in the accent colour, where the default has them in the text colour |
| `onPicture` | What stands on a picture or on a tinted page |
| `plain` | Without the ground, the line or the container that the default has |
| `disc` | List Item: the leading glyph in a filled shape |
| `ruled` | With lines, where the default has none |
| `tight`, `roomy` | Less, or more, room: a row, a container, the edge of a page |
| `small`, `large` | A smaller title, a smaller or larger picture |
| `square` | Image: without round corners |
| `action` | Chips that do something, beside chips that choose |
| `title` | Tabs that are the title of the page |

- **A style may add names of its own**, with its id in front: `traderepublic.foot`. Only a screen of that style's own group asks for one. A second
  style that wants the same is the reason to make it a common name.
- **A look is for one instance.** It does not go on to what is inside: a List Group with a look says nothing about its rows, and a Bottom
  Sheet nothing about its buttons. A component that reads another one's settings, as a Select reads Menu's, reads them without a look.
- **`onPicture` brings no colours.** What lies on a picture does not follow the mode, but a look cannot say that, and this one is for tinted
  pages too, whose words do follow it. The dark colours and the fill under a see-through button come from what holds the picture: Picture
  Overlay, Media Header or a Carousel. So a button without a fill of its own, such as a `tertiary` one, goes on a picture only through one
  of them, and a sample of the look is drawn as on a Picture Overlay.
- **Beside another cue.** Two looks that differ in colour only do not tell two kinds of thing apart.
- `check` holds every look to all the style itself is held to: the setting and the value exist, contrast, lines, and glass with everything it needs.
  It fails a name that is neither common nor the style's own. The web draws the look in the same HTML; the apps take a small type with one constant for each
  common name of the component and `own("traderepublic.foot")` for the others.

**In a bar, on a notice, on glass.** Where a reading says that the surroundings colour a part (a `tertiary` glyph in a Toolbar, a button on a solid
Inline Notice), they still do. The one exception is a Top Bar: "Top Bar" below. On glass a look is what the default would be there.

### A share in percent

Two digits of a colour hold its strength in 255 steps, so 8% is written as `14`, which is 7.84%. Where an app mixes an exact share, a style says it in
`alpha`, next to `state`: `"alpha": { "surfaceSunken": 0.08 }`. It takes the place of the last two digits of that role in every theme, light and dark. The
digits stay, and `check` wants the nearest ones, so a renderer that does not know `alpha` is off by less than one of the 255 steps. Compose holds a colour of its own in the same 255
steps, so on Android the two are one colour and there is nothing to read.

### Sizes between two steps

A scale has few steps, and now and then an app has one control whose size lies
between two of them. A style says so in `between`, next to `components`:

```json
"between": { "button": { "textMini": 14.5, "reddit.filter": { "heightCompact": 36 } } }
```

A size under the name of a look counts only where an instance names that look,
and the style has to define it. The catalogue names the controls that take such a size, under `between` of the
component, each with the two ends it has to lie between. An end is a step or a
number of units. `check` refuses a size at or past an end, except a 0 where the lower end is 0, and any name that is
not in the catalogue. No other size can be set this way, and a screen cannot
set one.

| Name | What it is | Without it |
|---|---|---|
| `surface.radius` | The corners of a Surface with a look, unless `corner` names a step | the setting of that name |
| `surface.edge` | How much `text` is mixed into `surfaceRaised` for its line, from 0 to 1, on glass too, where it takes the place of the rim | the line is `border`, and on glass the rim |
| `surface.ground` | How strong the fill of a Surface with a look is, from 0 to 1. What is behind it shows a little, so it floats over the page and never stands in it | 1 |
| `surface.shadow`, `surface.shadowY`, `surface.shadowStrength` | The blur, the offset and the strength of the shadow of a `raised` Surface with a look | those of its `elevation` |
| `surface.glassGround`, `fab.glassGround` | On glass, how strong the see-through fill of one with a look is, from 0 to 1. 0 leaves the glass clear. Under the strength "Glass" gives, what is guaranteed there does not hold. Where glass goes to its fallback it does not count | that strength |
| `topBar.padX`, `topBar.padY`, `topBar.least` | The padding at the sides, that above and below the row, and the least height of the row between them | the page's `padX`, `xs` and `controlLg` |
| `topBar.leastBare` | What `topBar.least` is for a bar without a title | `topBar.least` |
| `topBar.titleInset`, `topBar.leading` | Where the title starts, from the bar's edge with nothing before it, and from the button before it | `padX`, and as "Component readings" say |
| `topBar.titleMark`, `topBar.subtitleGap`, `topBar.subtitleWidth` | The mark of `titleAction`, the room between the subtitle and its slots, and the most a subtitle takes beside `subtitleTrailing` | `iconSm`, `xs` and no limit |
| `topBar.actionGlassGround`, `topBar.actionDisabled` | On glass, how strong the see-through fill of the round buttons is, and how strong a disabled one is, each from 0 to 1 | those of "Glass" |
| `splitPane.least`, `splitPane.most`, `splitPane.leastSecond` | The least and the most width of the first pane, and the least of the second | 280, no limit and 320 |
| `splitPane.closeAt` | The width under which a dragged pane closes | half of the least |
| `splitPane.grip`, `splitPane.gripHeight`, `splitPane.targetWidth`, `splitPane.targetHeight` | The handle, and the area around it that takes a finger | `xs`, `controlSm`, `touch` and one and a half `touch` |
| `menu.padX`, `menu.padY`, `menu.subtitlePadY`, `menu.textGap` | The padding of an item at the sides, above and below, what one with a subtitle has there besides, and the room between label and subtitle | `lg`, `xs`, 0 and 0 |
| `menu.leastWidth`, `menu.labelWidth` | The least width of the menu, and the most the words of an item take: a longer label goes on to a second line inside it, or is cut with `labelCut: end` | 198 and no limit |
| `menu.offset`, `menu.barInset`, `menu.windowInset` | How far the menu stands from what opened it, from the end of a bar with `placement: barEnd`, and from the sides of the window at least | `xs`, 0, and `screen` for a Menu, `xs` for a Context Menu |
| `menu.tallestShare` | With `tallest: share`, the part of the window's whole height the menu grows to before it scrolls, its line with it. A Context Menu has that of Menu | 0.6 |
| `menu.endInset` | How far the menu stays from the safe edge it grows towards, with either word of `tallest`. A Context Menu has that of Menu | `xs` |
| `menu.trailingGap` | The least room before a shortcut or a count in a menu that keeps a column for its glyphs. One without such a column has `lg` | `lg` |
| `menu.itemInset` | On iOS, how far the shape of `itemRadius` stays inside the menu at both sides | 0 |
| `menu.disabled`, `menu.headingTracking` | How strong a disabled item with `disabledLook: faint` is, from 0 to 1, and the tracking of a heading with `headingWeight: semibold`, in units | that of the style, and that of the role |
| `button.heightCompact` | The least height of `size: compact` | the setting of that name |
| `button.padX`, `button.padY` | The padding at the sides, and above and below, of every size but `mini` | the setting of that name, and `xs` |
| `button.pillPadX`, `button.pillWidth` | The padding at the sides of a `pill`, and the least it is wide | the setting `padX`, and nothing |
| `button.wash`, `button.accentOff` | How strong `secondaryFill: wash` is, and the size a disabled `accent` button with `disabledLook: plain` shrinks to, each from 0 to 1 | 0.08 and 1 |
| `button.pressFade`, `button.pressScale` | How strong a filled button with `press: fade` is while pressed, and the size it shrinks to | 0.92 and 0.98 |
| `button.hold` | How long until a long press, in milliseconds, where the system has no time of its own | 500 |
| `buttonGroup.lineInset` | How far the lines of `join: one` end from the edge of the pill | `sm` |
| `buttonGroup.glyph` | The glyph of a Button with `join: one` | `iconMd` |
| `splitButton.halfGap`, `splitButton.innerRadius`, `splitButton.menuWidth` | The room between two halves that are `apart`, their corners there, and the width of the second | `xxs`, `xs` and `controlSm` |
| `actionRow.padStep`, `actionRow.padLeast` | The side room of the buttons when the row does not fit with their own: first the one, then the other, which has to be the smaller | 12 and 10 |
| `actionRow.menuLeast` | The second half of a Split Button when the row does not fit with `padLeast` either | 36 |
| `fab.sizeSmall`, `fab.padX`, `fab.gap`, `fab.glyph` | The least height and width of a `small` button, and of an `extended` one with a look the padding at its sides, the room after the glyph, and the glyph | `controlMd`, `lg`, `sm` and `iconMd` |
| `fab.shadow`, `fab.shadowY`, `fab.shadowStrength` | The blur, the offset and the strength of the shadow of a button with a look | those of its `elevation` |
| `fab.disabled` | How strong a disabled button with `disabledLook: plain` is, from 0 to 1 | 1 |
| `fab.glassGroundDisabled` | What `fab.glassGround` is for a disabled button | `fab.glassGround` |
| `listItem.wordsEnd` | Room that stays free after the words of a row, besides the room between two parts | none |
| `listItem.minHeight`, `listItem.textGap` | The least height, and the room between the title and the subtitle | the setting of that name |
| `listItem.subtitleWords` | The words of the subtitle, the detail and a `status: text`, of a row with a look | their own settings |
| `listItem.leadingGlyph`, `listItem.chevron` | The glyph of `leading: icon` without a container, and the chevron, of a row with a look | the settings `leadingGlyph` and `chevronSize` |
| `listItem.selectedX`, `listItem.selectedY` | How far `selected: inset` and `press: ground` stay inside the row | 0 |
| `listItem.captionMark`, `listItem.captionEnd` | The glyph of `captionMark`, and how far a caption with `captionPlace: end` stays from the end of its column | `iconSm` and 0 |
| `listItem.statusX`, `listItem.statusY` | The padding of `status: pill` | `sm` and `xxs` |
| `listItem.quietWash`, `listItem.staleWash`, `listItem.highlight`, `listItem.pressStrength`, `listItem.disabled` | Strengths from 0 to 1: README, "Component settings", List Item | 0.1, 0.08, 0.2, 1 and 1 |
| `listItem.highlightDisabled` | What `listItem.highlight` is in a disabled row | `listItem.highlight` |
| `listItem.popStrength` | On iOS, how strong the ground of `press: ground` is while a held row grows and goes back | 0 |
| `listItem.footerInset`, `listItem.footerPadX`, `listItem.footerPadY` | How far the line over a `footer` stays inside the row, and the room round the footer. 0 is for a footer that brings its own room | `lg`, and 0 in a card; `lg` and `md` |
| `listItem.pressScale`, `listItem.pop`, `listItem.hold` | The size a pressed row shrinks to, the one it grows to when it was held, and how long until then in milliseconds | `motion.pressScale`, no growth, and 500 |
| `swipeActions.actionWidth`, `swipeActions.actionPad` | The least width of an action with `shape: card`, and the padding at its sides | one and a half times `touch`, and `md` |
| `swipeActions.actionGap`, `swipeActions.actionInset`, `swipeActions.actionRadius` | The room beside it, the room above and below it, and its corners | `sm`, `xs` and `sm` |
| `swipeActions.resist` | On iOS and Android, how much of a drag past the last action the row still follows | an eighth |
| `swipeActions.flingAt` | With `letGo: projected`, the part of the actions' room the row would have to come to rest past | 0.5 |
| `swipeActions.dragStart`, `swipeActions.dragSlope` | On iOS, how far a finger moves before the row follows, and how many times further sideways than up or down | "Where a drag begins", and 1 |
| `iconButton.glyph` | The glyph of a `regular` and of a `match` button | `iconMd` |
| `iconButton.letters` | `letters`. Weight and family are those of `bodyStrong` | the setting `lettersText` |
| `button.textMini` | The words of `size: mini`. Line height and tracking lie as far between the two roles, weight and family are those of the smaller one, and the glyph grows with the words, from 12 units | `labelSmall` |
| `actionTile.radius`, `codeSnippet.radius`, `dialog.radius`, `floatingDock.radius`, `segmentedControl.radius` | The corner. The thumb of a Segmented Control stays concentric with its track | the setting of that name |
| `tag.padX`, `tag.padY`, `tag.padXSmall`, `tag.padYSmall` | The padding at the sides, and above and below, of each `size` | `sm`, `xxs`, `xs` and `none` |
| `keyValueRow.stackedGap` | The room between the key and the value of `stacked` | `xxs` |
| `segmentedControl.inset` | Between the track and its thumb. The thumb's corner stays concentric | `xxs` |
| `segmentedControl.slide` | How long the thumb moves, in milliseconds | `standard` |
| `segmentedControl.shadow` | The blur of the shadow under a `raised` thumb. Its offset and strength stay those of `low`. With `thumbShadow: system` it counts for nothing: a platform's own shadow has the blur of its height | the blur of `low` |
| `segmentedControl.disabled` | How strong the control is when disabled, from 0 to 1 | `disabledOpacity` |
| `snackbar.time` | How long a message stays, in milliseconds. A person who has asked the system for more time gets it on top | 5000 |
| `snackbar.padX`, `padY`, `padEnd`, `gap`, `height` | The room inside at the sides, above and below, and after the action when there is one; between the words and the action; the least height | `lg`, `sm`, that of `padX`, `md`, `controlLg` |
| `snackbar.shadow`, `shadowY`, `shadowStrength`; the same three of `dialog` | The blur, the offset and the strength of the shadow. A style gives all three, and only the first with `shadowForm: system` | those of `elevation` |
| `snackbar.inset` | From the bar to the sides of its place | `screen` |
| `snackbar.textGap`, `snackbar.actionPadX` | Between the message and `detail`, and at both sides of the words of the action, inside its target | 0, `sm` |
| `dialog.width`, `inset`, `pad` | The greatest width, the least room to the edges of the screen, and the room inside | 8 times `touch`, `screen`, `xl` |
| `dialog.partGap`, `buttonGap` | Between the text and `content`, and between either and the actions; between two actions | `md`, and `md` and `sm`; `md` |
| `dialog.scrim` | How strong the theme's `scrim` is behind a Dialog and a Modal of `kind: centered`, from 0 to 1 | that of the theme |
| `dialog.rise`, `dialog.riseOut` | With `travel: rise`: how far under its place it comes from, and where it goes when it leaves. Below zero is over its place | `md`, `dialog.rise` |
| `modal.width`, `cardRadius`, `pad`, `padTop`, `corner` | With `kind: centered`: the greatest width, the corner, the room inside, that above the content, and from the close button to its corner. Its room to the edges is that of a Dialog | 8 times `touch`, `radius`, `xl`, `touch` and `sm`, `sm` |
| `bottomSheet.cardWidth`, `wideInset` | The greatest width, and with `wide: card` how far the panel stays from every edge | 12 times `touch`, `xl` |
| `bottomSheet.compactMost`, `halfPlus` | The most a sheet of `detent: compact` takes for what `compactOf` counts, and what `half` is taller by | 9 times `touch`, 0 |
| `bottomSheet.headTop`, `headBottom`, `headGap` | Above and below the head, and between the title and what stands beside it | `lg`, `md`, `xs` |
| `bottomSheet.bodyTop`, `bodyBottom`, `footTop`, `under` | Above and below the content, above `foot` or `actions`, and under the last of them | `xs`, `lg`, `sm`, `xl` |
| `bottomSheet.bodyFoot` | `bodyBottom` where a `foot` or `actions` follow the content; `footTop` comes after it | `bodyBottom` |
| `bottomSheet.topGap` | The room that stays free under the status bar | `xl` |
| `bottomSheet.headHeight`, `bottomSheet.footLeast` | The least height of a head with buttons, without its padding, and the least corner of `footRadius: display` | `touch`, `lg` |
| `listItem.leadingPlace` | The width of the place a leading icon stands in the middle of | that of the icon |
| `listItem.selectedCorner` | The corner of `selected: inset` and `press: ground`, of a row with a look | the setting `selectedRadius` |
| `listItem.pressSpring`, `listItem.pressDamping` | `spring` and `damping` of the press of a row with a look. A look gives both | `moves.listItem.press` |
| `textInput.disabled`, `searchField.disabled` | How strong a disabled field is, from 0 to 1. Text Area has that of Text Input | `disabledOpacity` |
| `textInput.areaPadY` | Above and below the words of a Text Area | what makes one line as tall as a Text Input |
| `searchField.clearGap`, `searchField.spinner` | Between the text and the clear button, and the size of a busy field's Spinner and of the place it stands in | `sm`; a small Spinner in `clearPlace` |
| `formField.disabled` | How strong a disabled Form Field is, from 0 to 1, with its field, its error and its count as one | `disabledOpacity` |
| `searchField.mark` | The search icon | `iconMd` |
| `searchField.clearGlyph`, `clearDisc`, `clearPlace` | The cross of the clear button, the disc of `clear: filled`, and the width of the place both stand in the middle of, which ends at the field's padding. A busy field's Spinner stands there too | those of `clear`, `iconLg` for the place |
| `formField.gap` | Between the label, the field, the text under it and the count | the setting `gap` |
| `sectionHeader.words` | The title. Line height and tracking lie as far between the two roles, weight, family and case are those of `overline` | the setting `text` |
| `sectionHeader.tracking` | The room added between the letters of that title, in units, also where the lines are the font's own | the tracking of the role |
| `sectionHeader.padTop` | The room above the title | `xs` |
| `sectionHeader.ringRadius` | The corners of a `pressable` title, which its focus ring and its tint follow | `sm` |
| `chips.padStart`, `chips.padEnd`, `chips.padMenu` | The padding before the content of a `regular` chip, after it, and after it with `trailing: menu`, the line included | `md` and the line |
| `chips.glyph`, `chips.letter`, `chips.letterText` | The glyphs of a `regular` chip with `glyphSize: iconSm`, the ground of `leadingLetter`, and the letter on it | `iconSm`, `iconMd` and 10 |
| `chips.emojiText` | The size of a `leadingLetter` that is an emoji | `chips.letterText` |
| `chips.labelWidth` | How wide the label of a chip with a look may be before it is cut with an ellipsis. It counts as well in a row that scrolls | no end |
| `chips.wash`, `chips.selectedWash`, `chips.selectedLine`, `chips.disabled` | The strength of `fill: wash`, of `selectedFill: wash` and its line, and of `disabledLook: faint`, each from 0 to 1 | 0.08, 0.12, 0.3 and 1 |
| `chips.radius` | The corner of a chip | the setting of that name |
| `statusLabel.dot` | The dot of `marker: dot` | `sm` |
| `spinner.strokeXl` | The line of a Spinner of `size: xl` | the setting `stroke` |
| `progressBar.fill` | How long the bar takes to a new value, in milliseconds | `standard` |
| `pageIndicator.dot`, `pageIndicator.gap`, `pageIndicator.wide` | A dot, the room between two, and the width of the current one, with `shape: pill` | `sm`, `sm` and `xl` |
| `card.padX`, `card.padY`, `card.slotGap` | The padding at the sides, and above and below, and the room between the words and `content` | `pad`, `pad` and twice `xs` |
| `codeSnippet.padX`, `codeSnippet.padY` | The padding of a `block` | `lg` and `md` |
| `statTile.padX`, `statTile.padY` | The padding at the sides, and above and below | `pad` |
| `selectableCard.radius`, `selectableCard.minHeight`, `selectableCard.previewGap` | The corner, the least height, and the room above a preview that stands below | the setting `radius`, `touch` and `md` |
| `selectableCard.check`, `selectableCard.disabled` | The check mark of `mark: check`, and how strong a disabled card is, from 0 to 1 | `iconMd` and `disabledOpacity` |
| `treeRow.height`, `treeRow.heightTwo` | The least height of a row, and of one with a subtitle | the setting `minHeight` and no less than `touch`; `treeRow.height` |
| `treeRow.radius`, `treeRow.gap`, `treeRow.chevronGap`, `treeRow.icon` | The corner, the room between glyph and title, the room after a chevron at the start, and the glyph | the settings `radius` and `gap`, `xs` and `iconMd` |
| `treeRow.padStart`, `treeRow.padEnd`, `treeRow.padY` | The padding of a row, which is also how far its selected shape reaches past the content on that side | `sm` |
| `treeRow.wordsGap` | The room between title and subtitle | 0 |
| `treeRow.spinner`, `treeRow.dimmed` | The spinner of a row that is loading, where it is not the platform's own, and how strong a dimmed row is, from 0 to 1 | `iconSm` and `disabledOpacity` |
| `featureItem.box`, `featureItem.gap` | The box round the icon, and the room between it and the words | `controlLg` and `lg` |
| `actionTile.padX`, `actionTile.padTop`, `actionTile.padBottom`, `actionTile.minHeight` | The padding of a `stacked` tile and its least height | `md`, and twice `row` |
| `actionTile.disabled`, `actionTile.pressScale` | How strong what stands on a disabled tile is with `disabledLook: quiet`, and the size a tile shrinks to with `press: ground` | 1, and `motion.pressScale` |
| `selectableCard.pressScale` | The size a card shrinks to while pressed, on top of what `press` does. With `press: system` it counts for nothing | what `press` does |
| `grid.gap` | The room between columns and between rows | the setting `gap` |
| `slider.track`, `slider.tick`, `slider.tickDefault` | How thick the track is, and how wide the dots of `tick: dot` are, the one of `defaultStep` with `defaultMark: large` apart | the setting `track`, `sm` and `md` |
| `slider.shadow`, `slider.shadowStrength` | The blur and the strength of the shadow under a thumb with a `thumbFill` of its own | the blur of `low`, and 0.12 |
| `meter.track`, `meter.gap`, `meter.labelWidth`, `meter.least` | How thick the track is, and in `layout: row` the room between the parts and the width of the label; and the least a value above 0 fills | the setting `track`, `md`, twice `row`, and 0 |
| `progressRing.inset`, `progressRing.fill` | The room round the ring inside its own size, and how long it takes to a new value, in milliseconds | 0 and `standard` |
| `charts.stroke`, `charts.dot`, `charts.inset`, `charts.fade` | A sparkline's line, its dot, the room above and below it, and how strong `area: fade` is at the top, from 0 to 1 | the setting `stroke`, `sm`, `xs` and 0.14 |
| `charts.barCorner`, `charts.stripCorner` | The corner of a bar of `barWidth: share`, and of a part of a strip | the setting `radius`, and `xxs` |
| `charts.highSize` | The size of the words of `highText` | that of `labelText` |
| `segmentedControl.height` | The height of one line. A target is still `touch` tall | the setting of that name |
| `fab.size` | The side of a `regular` button that does not fill the width | `controlLg` and `sm` |
| `slider.thumb` | The thumb, whatever `thumbSize` says. Under the 14 units of `small` it has no gap in `bg` round it: the gap would be nearly as large as the thumb, and would show on a page of another colour | `thumbSize` |
| `mediaHeader.height` | The tallest a `regular` picture gets. It is still no taller than the page is wide, nor than 60% of the window | 400 |

The size is only what is drawn. What can be touched is still at least `touch`,
and words still grow with the person's text size. A renderer that does not know `between`
draws the last column.

### How something moves

Everything that moves takes one of the three times in `motion` and its one `easing`. A style that follows a shipped app may have movements of its own. It says so in `moves`, next to `between`:

```json
"moves": { "segmentedControl": { "thumb": { "ms": 180, "curve": "out" } }, "actionTile": { "press": { "spring": 260, "damping": 0.62 } } }
```

The catalogue names what moves, under `moves` of the component, and `check` refuses any other name. A movement is one of three:

- **A time and a curve.** `ms` is from 1 to 1000. `curve` is `out`, (0, 0, 0.58, 1), `inOut`, (0.42, 0, 0.58, 1), `standard`, (0.4, 0, 0.2, 1), or `accelerate`, (0.4, 0, 1, 1), for what leaves the screen. The first two are SwiftUI's `easeOut` and `easeInOut`, the last two Compose's `FastOutSlowInEasing` and `FastOutLinearInEasing`.
- **A spring.** `spring` is how long one swing takes without damping, in milliseconds, and `damping` from 0.3 to 1, where 1 does not swing past the end. SwiftUI takes the two as `response`, in seconds, and `dampingFraction`. Compose
  takes the `damping` and, as stiffness, the square of 2π divided by the seconds of `spring`: 162 is its `StiffnessMedium` and 314 its `StiffnessMediumLow`, and `spring()` with nothing said is 162 with 1.
- **At once:** `{ "ms": 0 }`.

`after` is how many milliseconds a movement waits, counted from the start of the one before it. Without it, it starts when that one has ended.

| What | It is | Without `moves` |
|---|---|---|
| `segmentedControl.thumb` | The thumb with `thumbMotion: slide`, and the colour of the labels with it | `standard`, or `between` |
| `snackbar.enter`, `snackbar.leave` | A message that comes and goes, by `travel` | `standard` |
| `dialog.enter`, `dialog.leave` | A Dialog and its scrim | `standard` |
| `modal.enter`, `modal.leave` | A Modal and its scrim | `slow`, the scrim `standard`; `standard` for both with `kind: centered` |
| `bottomSheet.enter`, `bottomSheet.leave` | A sheet and its scrim, coming in and going out | `slow`, the scrim `standard` |
| `bottomSheet.settle` | A sheet that comes to rest at a stop after a drag | `standard` |
| `bottomSheet.resize` | A resting sheet whose content becomes taller or shorter | at once |
| `textInput.focus` | The line of a field that gets or loses the focus, of a Text Area and a Search Field too | `quick`, and at once on Android |
| `pageIndicator.mark` | The two dots that change their width | `standard` |
| `progressBar.fill`, `progressRing.fill`, `meter.fill` | The way to a new value | `standard`, or `between` |
| `splitPane.pane` | The first pane as it closes and opens | `standard` |
| `menu.enter`, `menu.leave` | A Menu and a Context Menu that open and close | `quick` |
| `treeRow.chevron` | The chevron of a branch, not what opens under it | `standard` |
| `slider.thumb` | The thumb on its way to a step | the platform's |
| `swipeActions.open` | The row when it is let go, or opened and closed by the caller | `standard` |
| `press` of Button, Icon Button, Button Group, Floating Action Button, Action Tile, Selectable Card and List Item | What a press does to a control, on the way in as well as on the way back. Not a ripple, which is the platform's | in at once, back over `quick` |
| `button.enable` | An `accent` button that begins or ceases to be disabled: its colours, and its size from and to `button.accentOff` | at once |
| `iconButton.enable` | The same of an Icon Button | that of `button.enable` |
| `chips.press`, `sectionHeader.press` | The press of a chip, and of a `pressable` title | `quick` |
| `buttonGroup.state` | A part that becomes the active one, or ceases to be | at once |
| `listItem.pop`, `listItem.settle` | A row that was held: up to `listItem.pop` in size, and back | as the renderer does it |

With reduced motion each of them is at once, whatever the style says. Only the way in and out of a Bottom Sheet becomes a fade: "Component settings", Bottom Sheet. The web draws a control anew when its state changes and has the platform's own slider, so it leaves out `button.enable`, `iconButton.enable`, `buttonGroup.state`, `bottomSheet.resize`, `textInput.focus`, `slider.thumb`, `listItem.pop` and `listItem.settle`. The parts of its Button Group are buttons and take `button.press`, not `buttonGroup.press`.
The times `slide` and `fill` in `between` are older; `check` holds them equal to `ms`, and they go once every renderer reads `moves`.

### Words that mean the same everywhere

Fills:

| Word | Background | Content | Border |
| --- | --- | --- | --- |
| `solid` | the emphasis colour (`primary`, `accent`, `danger`, a status colour; `primary` for neutral) | its `on…` colour | the component's `stroke`, when not `none`, in the colour `state.solidBorder` names: `fill` (the fill itself, so the size matches an outlined sibling) or `border` (`borderStrong`) |
| `tonal` | the soft colour (`accentSoft`, `successSoft`, …; `surfaceSunken` for neutral) | `onAccentSoft` for accent, the status colour for a status (`dangerText` for danger), `text` for neutral | the component's `stroke` in `border`, when not `none` |
| `soft` | `accentSoft`, whatever the tone | `onAccentSoft` | the component's `stroke` in `border`, when not `none` |
| `neutral` | `surfaceSunken`, whatever the tone | the tone's colour (`accentText` for accent, `dangerText` for danger), `text` for neutral | the component's `stroke` in `border`, when not `none` |
| `outline` | none | `text`, or the tone's colour (`accentText` for accent, `dangerText` for danger) | the component's `stroke`, at least `thin`, in `borderStrong` or the tone's colour |
| `surface` | `surface` | `text` | the component's `stroke` in `border` |
| `raised` | `surfaceRaised` | `text` | the component's `stroke` in `border` |
| `ghost` | none | `text`, or the tone's colour (`accentText` for accent, `dangerText` for danger) | none |
| `underline` | none | `text`, underlined | none |
| `sunken` | `surfaceSunken` | `text` | the component's `stroke` in `border` |
| `inverse` | `surfaceInverse` | `textInverse` | as `solid` |

**A tint of the tone.** `fill: tint` is for a style that follows an app which mixes the colour of a state with what is under it. In the tone `neutral` it is `surfaceRaised` with `text`; in another it is the
tone's own colour, see-through, with the words `tonal` has there: `onAccentSoft` for accent, the status colour for a status. It is 12% strong, or as strong as the style says for that component and tone in `tint`, next to `components`:
`"tint": { "tag": { "success": 0.14 } }`. Tag and Inline Notice take it, and the box of a Feature Item with `iconContainer: surface` in the tone `success`, where it holds a glyph and no words. `check` holds the words on it over `bg`, as it holds those on a soft colour.
A notice is a ground, so its tint is laid over `bg` first. With `ground: seeThrough` it lets through the sheet or the card it stands on, and `check` holds its words over `surface`, `surfaceQuiet` and `surfaceRaised` as well.

**A see-through ground.** A style may give `surfaceSunken`, or another surface role, some
transparency. What it comes to then depends on what draws it:

- **A ground**, which other components or words of any role stand on, is opaque, but for an Inline Notice with `ground: seeThrough`: the role laid over `bg`,
  wherever the ground stands and however deep. A sunken Surface in a raised one has the colour it has on the
  page. Grounds are Surface, Card, Selectable Card, Stat Tile, Page Section, a `band` of a Section Header, the bubble of a Chat Message, List Group, Accordion, Table with its header and stripes, Inline
  Notice, Banner, Snackbar, Code Snippet, a block quote, Mini Player, Input Chips as a field, and every bar, sheet and panel.
- **A control's or a mark's own fill** stays see-through, so that a neutral Button is told from a sheet and from a
  sunken Surface: Button, Icon Button, Chip, Tag, Avatar, Action Tile, Stepper, the track of a Segmented Control, the pill of
  Tabs, a field for text, the place of an Image, inline code, a disc behind a glyph. Only the component's own label stands on it, in
  `text`, `textMuted` or `accentText`; never in `textSubtle` or `dangerText`. It lies on a ground, not on another such fill.

`check` holds both ("Contrast" below), so no other nesting of see-through fills may be drawn.

`accent` is a fill colour. Text and icons in the accent tone that sit on `bg`
or a surface (links, accent text, a selected tab's label, an outline in the
accent tone) use `accentText`, which every theme keeps readable there. A
setting whose options are `accent` and `text` follows the same rule.

Tracks (`slim`, `regular`, `chunky`) are 4, 8 and 14 units thick.

Four sizes are the library's own and the same in every style, since no step of a style's `size` is near them: 16 for a `mini` Avatar, 64 for an
`xl` Avatar, a `large` Icon Button and the `large` picture of a List Item, 80 for its `wide` one, and 88 for an `xxl` Avatar. They do not grow with the text size. Where a
`regular` Icon Button grows with it, a `large` one is never smaller than that, and its glyph never smaller than that one's.

### Press, hover and haptics

**The form of a press belongs to the platform. Its colour, the strength it is asked for at and how far a control shrinks or sinks belong to the style.** The same is true of hover and of haptics.
Nothing of it shows at rest.

Press (`state.press`), applied by every pressable component:

| Value | While pressed |
| --- | --- |
| `overlay` | The fill's content colour at `pressedOverlay` opacity is drawn over the fill (the theme's `overlay` colour when the component has no content colour) |
| `scale` | As `overlay`, and the control scales to `motion.pressScale` |
| `sink` | The control moves by its elevation's `x` and `y` and its shadow is not drawn. With no elevation it behaves as `overlay` at 0.12 |

**The tint** is that colour at that strength, in the control's own shape, the reach past the content of a List Item or a Picker row included. How it comes is
the platform's:

| Platform | How the tint comes | Hover with a pointer |
| --- | --- | --- |
| Android | The system's own ripple, through Compose Material, clipped by that shape. On glass see below | Material's hover layer, at the strength of the hover tint |
| iOS | Flat, at once, as a filled system button does | The system's `highlight` hover effect, in the control's shape. The system owns how strong it is. On glass the hover tint instead |
| Web | Flat, at once | The hover tint |

- **The ripple** is the system's ripple in the tint's colour, asked for at the tint's strength. It starts at the place of the touch, or in the middle from a keyboard or a screen reader. Its motion, its sparkle and how it goes are the platform's and differ between Android
  versions, so it is not promised to settle to the flat tint. It lies where the flat tint would, on the fill and under what the control holds. Its layer for focus is off, since the focus ring is the style's. Where there is no tint, as with a `sink` that has an elevation to sink into, there is no ripple.
- **`state.pressForm: flat`** gives a style the flat tint on Android too, for an app that wants neither ripple nor wash that grows. It changes nothing on the other platforms. `check` knows both words. No component has a switch of its own.
- **`pressPlace: over`**, for one platform only, lays the tint over everything the control holds, its words and pictures too, and not under it. Its colour is that of the control's own words, as under them, so a press and a pointer show on a filled control too. A control
  without a fill has the colour of what it stands in: `text` on the page, a card and a sheet, and the content colour of a surface that has another. It is for an app that shipped so. Left out it is `under`. Shape, form, strength and how it leaves stay as they are, and on glass the wash stays under what the control holds. The web has none.
- **`hoverOverlay` and `focusOverlay`**, for Android only, are the strength of the ripple's own layers while a pointer rests on the control and while it has the keyboard's focus. Left out, hover is half of `pressedOverlay` and there is no layer for focus. The focus ring is drawn in any case.
- **`pointer: hand`**, for Android only, turns a mouse pointer over a control that can be used into a hand. Left out it is `arrow`, as the platform has it. The web has a hand in any case.
- **`pressLeast`**, for iOS only, is how many milliseconds a press shows at least, in the place of the 200 below. **`holdHaptic: soft`**, for iOS only, gives a long press the soft impact at nine tenths of its strength. Left out it is `medium`. Both are for an app that shipped so.
- **It is seen.** The flat tint shows at full strength for at least 200 ms, so that a quick tap is seen even inside a scrolling page, where a platform may hold the touch back to tell a tap
  from a scroll. The system's ripple runs to its end after a quick tap by itself; `scale` and `sink` beside it keep the 200 ms. A press that turns into a scroll goes at once. The action itself is never delayed.
- **Letting go** is the same on every platform: the tint, `scale` and `sink` leave together over `quick` with the style's `easing`. The system's ripple goes as the system lets it go.
- **`press: system`** of Segmented Control, Chips, Tree Row, Link and Selectable Card, and `actionPress: system` of Section Header, is the platform's own plain button in place of `state.press`. On iOS that is SwiftUI's `.plain`, which fades what it holds while it is pressed, and fades it
  when it is disabled on top of what the component does there; how much is the system's. On Android the ripple is the system's already, so nothing changes. The web has none and fades to half while pressed.
- **`press: fade`** of Button, which Icon Button and Split Button follow, is for a style whose filled buttons grow fainter. A `primary`, `danger` or `accent` one with a fill goes to `button.pressFade` of its strength and `button.pressScale` of its size, over `quick`, and has no tint. A
  `secondary` one with `secondaryFill: surface` keeps `state.press` and has its ground in `surfacePressed` and its line in `border` as well. The others are as with `auto`.
- **Hover** is the same tint at half its strength, half of `pressedOverlay`, or 6% with `sink`; nothing shrinks or moves. It comes and goes over `quick`. It is only for a pointer that can rest over a thing, never after a
  touch. A press takes its place and is not added to it, except that Material keeps its hover layer under a ripple. A Link with `underline: pressed` has its line then too. A field for text has no hover. On the web what can be pressed has the hand as its cursor, and what is disabled or loading the usual arrow.
- **On glass** the press is the 12% wash and hover is half way from the wash that is there to that: 6% on the plain surface, 9% on a wash, nothing on what is selected. No form, no part of it and no moment of it is stronger than 12%, press and hover together, which is what `check` proves.
  **On Android** the system's ripple would be used on glass only on a version where a measurement has shown that no frame of it passes that, and so far there is none. On every version the library draws the wash itself: it grows from the place of the touch
  until it fills the shape and settles at the 12%. On the solid fallback it is the system's ripple again. Measured is Android 17 (API 37, emulator, all nine styles): in dark mode the ripple's white sparkle passes the wash in every style and takes a word from
  8.19 : 1 on the wash to 4.42 (OpenCode dark over white), and in light mode it passes the wash once a mouse rests on the control. API 24 to 36 are not measured and have the library's wash for that reason.
- **Less motion.** When a person asked for less motion or turned animations off, the tint comes and goes at once, flat on Android too.
- **What is disabled, loading or busy** has no press, no hover and no haptic. A thing that is held while its Context Menu is open keeps the settled tint.
- Focus rings, what is selected, a spinner, a drag and a swipe are not press feedback and are not changed by this.

**Which controls tick.** `state.haptics` is a list of components: `switch`, `checkbox`, `chips`, `selectableCard`, `radioGroup`, `segmentedControl`, `dateTimePicker`, `stepper`, `slider`, `picker`. Only those named in it give the haptic of a changed
value, the first four rows of the table below. An empty list is none, and without one all of them do. `platforms.<id>.haptics` takes its place on that platform. It says nothing about a long press, a pull, a swipe or a Code Input.

**Haptics** are the platform's own, asked for through its own API, so that the person's settings count. One is given when the person changes a value, once for each change, and never when the app changes it or when nothing changes, such
as on an option that is chosen already or a Stepper at its end.

| When | Android (`HapticFeedbackType`) | iOS (`sensoryFeedback`) |
| --- | --- | --- |
| Something is turned on or off: Switch, Checkbox, a chip or a Selectable Card of several | `ToggleOn`, `ToggleOff` | `selection` |
| One of a set is chosen: Radio Group, Segmented Control, a chip or a Selectable Card of one, a day of a month the library draws | `SegmentTick` | `selection` |
| A value goes on by a step: Stepper | `SegmentTick` | `selection` |
| A value passes a step under the finger: Slider with steps, the wheel of a Picker | `SegmentFrequentTick` | `selection` |
| A long press or a lift: Context Menu, Reorderable List | `LongPress` | `impact`, as they have it |
| A pull or a swipe passes the point where letting go acts: Pull to Refresh, Swipe Actions | `GestureThresholdActivate` | `impact`, light |
| A Code Input turns to `error` | `Reject` | `error` |

A Button, a Link, a row, a tab, a place in a Tab Bar and the choice in a Menu or a Select have none, since neither platform gives one there. A Code Input that is full has none either: only the app
knows whether the code is right. What the system draws itself, such as its date picker, brings its own. The web has no haptics.

Disabled components draw at `disabledOpacity` and take no input. The focus
ring is `focusWidth` thick in the `focus` colour, `focusOffset` outside the
component's own shape, and shows for keyboard focus only.

Focus Ring's `place: inside` is one word for every ring of a style: it lies inside the control's own edge and follows its
shape, `focusOffset` counts for nothing, and a line of `thin` in `surfaceQuiet` runs along its inner side, so that the ring
can be told from a control as dark as it is. A ring that lies inside in every style, such as that of a row, gets that line
too. What has a mark of its own for focus, such as a field, keeps it. Nothing keeps room round a control for the ring then.
Where a host draws the ring (`dsFocusHook`), the host decides.

## Decisions that apply to every renderer

- The label of a Button, Split Button or Floating Action Button breaks between words only, wherever it stands. What is beside it gives way instead, as the readings below say. Only a single word wider than the whole line it could have breaks inside, since that is better than cutting it.
- **No word of a title breaks while the row could hold it.** The words keep their size, the padding stays and no hyphen is added: what stands round them gives way, one step at a time, until the longest word of the title, and of the text under it, fits. First a Button with a label, or a link, goes below the text, at its start edge. Then what stands before the text, such as an icon, a picture or an Avatar, goes above it, at the start edge. Last, whatever else stands after the text, such as a chevron, a value, a Badge, a switch or a check mark, goes below it, at the end edge. Each is `sm` from the text. The order for a screen reader and for focus does not change. Only a word wider than the whole row breaks inside, at any letter. An address in the text under a title counts as several words: it may break after `@`, `.`, `/` or `_`, so that it does not move an Avatar out of line with the rows round it. It is measured again when the width, the text size or the words change. This holds for every title that shows in full beside something: List Item, Accordion, Section Header, Selectable Card. Inline Notice, Banner and Snackbar say below what is their own. A title that is cut with an ellipsis, as on the regular Top Bar and on List Item up to 130% text, never breaks, so nothing moves for it
- **A number never breaks in the middle.** Wherever a word that is wider than its line breaks at any letter, a number in it does not. The text it stands in is drawn smaller instead, just enough for the number to fit on one line, and never smaller than at 100% text.
  - *What a number is.* Digits, with single marks between them (`.` `,` `'` `:` `/` `-` and their typographic forms), or in groups of three with a space between; a sign; and a currency or a unit. Written against the digits, a unit is up to 5 letters or `%`, `°`, `/`. After a space it is a currency sign, three capitals or one of a fixed list, such as km, kg, GB, %; before the digits, with or without a space, a currency sign or three capitals. A word that holds digits in any other way, such as R-12 or an address, is a word. `samples/numbers.json` has the exact pattern and cases, and every platform tests against them: `whole` is the number with its unit, `digits` the number alone.
  - *What is kept together.* First `whole`, so that "312.50 EUR" stays on one line. When `whole` does not fit even at the size of 100% text, the space before or after the unit may be a new line, and `digits` is kept. When `digits` does not fit either, that number breaks at any character like a long word, and the text does not get smaller for its sake.
  - *What gets smaller.* All the words that wrap together, such as one Text, one title, one label or one block of Rendered Markdown, with their line height; not the number alone, and not the texts beside it. The size is the largest at which every kept number of that text fits. Measure at the size that is drawn: a system font is not equally wide at every size, so a width does not follow from another one. At 100% text or less nothing gets smaller.
  - *In which order.* What stands round a title gives way first ("No word of a title breaks"), measured with the text at the person's own size and `whole` as one word. Only then the text gets smaller. It is measured again when the width, the text size or the words change.
  - It does not count where words never break inside, since they have a reading of their own: Stat Tile, a Table's columns, a text that is cut with an ellipsis. A screen reader hears the text as it was written.
  - *Whose words.* The rule holds for every text a component is given as words, such as a title, a `value` or a label, and for Text. In a slot a screen puts parts of the library, a Text for words, and the rule holds in them; what it draws there with the platform's own text is not covered.
  - *Two texts on a line.* A number and the words beside it go under each other before either gets smaller: the size changes only when a number does not fit a line of its own.
- **`maxLines` cuts words, and only when the caller asks.** It is content, a whole number from 1, on a component whose entry in the catalogue lists it, and holds for the label or title there. Left out, the words wrap or are cut as the component's own readings say.
  - With it the words wrap up to that many lines, and the last one ends in an ellipsis. Where the style says `labelCut: clip`, for Button and for Tag, it ends with the last word that fits and no mark, and one word that is too long by itself is cut between two letters, without a mark as well; a pill Button keeps the ellipsis. It is a limit, not a height: fewer words take fewer lines.
  - It holds at every text size, since the caller chose it. It comes before the rules above on breaking a word and on making a number smaller: a text with `maxLines` keeps its size, unless `minScale` says otherwise.
  - A screen reader hears all of the words.
  - `minScale`, a number under 1 beside it, lets the words get smaller first, all of them together and only as far as they need, down to that share of their size. Only after that are they cut. Left out, they keep their size.
  - A component with two texts has one for each, named after it, such as `keyMaxLines` and `valueMaxLines`.
- **A part inside a component can be the caller's own.** A component that holds another one a person can press, such as the action of an Inline Notice, takes it either as words, and draws the style's own part from them, or as a slot. The slot is content named
  after the part with `Content` behind it, `actionContent` for an `action`, and holds one component the caller draws. It stands where the library's part would, at its own size, with the same room round it, and its colour, state, label and press are its own.
  With both given the slot wins. The words stay the default.
- A loading button keeps its width and shows a spinner in place of its label. It keeps keyboard focus too, takes no press and no key until it is done, and a screen reader hears that it is busy.
- Shadows apply to filled emphases only. A `ghost` or `underline` control never has one.
- When a content name equals a variant name (`leading` on List Item and Top
  Bar), the content parameter is named `<name>Content`.
- The Spinner's accent tone draws in `accentText`.
- A placeholder, and the value of a Select with nothing chosen, draws in `placeholderColor`: `textMuted`, also in a theme with a `textFaint`. Text Input's holds for Text Area, Select, Field Group and Input Chips too, and Search Field has its own. It reaches 4.5 to 1 on the field's own fill over every ground the field may stand on, in every theme and every look (`tool.mjs check` fails otherwise). An `underlined` field has no fill, so there it is held on the grounds themselves. On an `inverse` Search Field `textMuted` belongs to the wrong surface; there the placeholder is `textInverse` at 0.7 opacity, held to the same 4.5.
- The touch target of everything tappable is at least `touch` in both directions, centred on the visible shape, which keeps its own size (a `controlSm` button, a field's clear button). Where two targets would overlap they meet halfway. The one exception is the second half of a Split Button in an Action Row: "Component readings".
- A modal overlay (Bottom Sheet, Dialog, Menu, Modal, Popover, Context Menu, Image Viewer, Navigation Drawer) keeps keyboard focus inside itself: Tab and Shift+Tab go round its own controls, Escape closes it from wherever focus is, and focus returns to what opened it.
- **Where a Bottom Sheet lies on Android.** In a window of its own, unless the app puts an overlay host round its root. With a host a sheet lies in the app's own window, above all page content, a Split Pane and a Tab Bar included. An app needs that when a sheet leaves the keyboard to a field behind it: a second window would take the focus from the field. A Dialog, a Modal, an Image Viewer and a Menu keep windows of their own either way, so a dialog lies over a sheet whichever opened last, and a menu over the sheet that opened it. iOS needs no such choice.
- **What an overlay host keeps.** One stack for each window, the newest on top. An overlay the library did not draw can register on it and leave it, ask whether it is on top, and is closed through it like the others. Hiding what is under the top one from a screen reader and keeping Tab inside are two things: the first always holds, the second not while the sheet leaves the keyboard to the page. That can change while the sheet is open. Escape, Back, a tap outside and an overlay's own buttons close the newest and nothing under it, and do nothing to one that is already leaving. A sheet stays on its layer until its way out has ended. Then focus goes to what opened it, unless another overlay has taken over, and never by itself to a field, which would open the keyboard. The host tells the app whether anything is open, and takes a wrapper for what the app provides to its content, since a layer of its own does not inherit all of it.
- **Keyboard focus is always in view.** "Keyboard focus" below says what that means for scroll areas, overlays and parts that are hidden.
- An Icon with `fill: solid` fills the paths that `icons.json` lists in the glyph's `filled` (indexes into `paths`) as one shape with the even-odd rule, so a home keeps its door and a pin its hole, and strokes every path as an outline icon does, all in the icon's colour. Each path starts from the origin, so a relative `m` at the start of one does not continue the path before it. Only glyphs marked `solid` can be solid; any other glyph stays an outline. `seal` is made to be solid, with its check cut out; `verified` is the outline.
- **A glyph of the app's own.** Wherever a component takes a glyph it takes one the library does not have, too. The app registers it once, before it draws,
  under a name with `app.` in front (`app.scooter`), with what `icons.json` holds for a glyph: `paths` on the 24 unit grid, and if they apply `mirror`, `solid` and
  `filled`. It is then drawn as every other: the size of its place, strokes of `icon.strokeWidth`, one colour, which the component picks, turned round in
  right-to-left with `mirror`, solid with `glyphFill: solid` when it can be. `shape: true` is for a drawing made of filled areas: `paths` are filled with the even-odd rule and
  never stroked, and `solid` changes nothing. No colours, no text, no picture file: that is an Image. A name nobody registered is a mistake of the caller: a debug build says so, a release leaves
  its place empty and keeps its size. The web has `defineGlyph(id, glyph)`, the apps `DSGlyph.own("app.scooter")`; every parameter that takes a library glyph takes it.
- **A host may supply the drawing of a glyph.** It gives a function that takes a glyph and a size and returns a view, or nothing, and then the library draws the glyph as always. It is for an app
  that moves its finished screens onto the library and has pictures of the same glyphs: a picture and a path soften their edges differently, and this way a comparison of before and after shows only what the move changed.
  The library still says where the glyph stands, how large it is, its colour, and that a screen reader does not hear it. The picture takes that colour and turns round by itself from right to left. A solid glyph stays the library's.
  It is not for another set of icons, and the look of a style must not depend on it: a style is judged, and the gallery and the playground draw, without it. iOS has it as the environment value `dsGlyphHook`,
  and Android as `LocalDSGlyphHook`, whose `DSGlyphHook` returns a `Painter`. A glyph with a line width of its own stays the library's too. The web has none, since no app draws its glyphs there.
- **A host may take over keyboard focus inside a component.** An app with a focus system of its own gives a function that takes one control, its corner radius and what a tap on it does, and returns the control wrapped.
  The host then takes the keyboard and draws the ring, and the library draws none on that control. The host keeps what the library promises: a ring that can be seen on every control, the order in which the controls stand, Return and Space doing what a tap does, and no stop on a disabled control.
  It is for an app that moves its finished screens onto the library. The look of a style must not depend on it: the gallery and the playground draw without it.
  iOS has it, as the environment value `dsFocusHook`, and four components hand their controls to it: Segmented Control, Chips, Slider, and a Tree Row by itself. A whole tree is one stop and does not. Set any higher it changes nothing for the others, which keep the library's ring.
  The web and Android have none: there the platform's own focus is the one the app uses.
- **A host may wrap what a person types in, on Android.** An app that guards what reaches the clipboard, or holds back a key, has to stand between the field and the system. It gives a function that takes the bare input of a Text Input, Text Area or Search Field and returns it wrapped, as `LocalDSInputWrap`.
  It changes nothing that is drawn: the frame, the placeholder and what stands beside the input are the library's, and so are its keyboard, its focus and what a screen reader hears. iOS and the web have none, since there the system's own field has this.
- **Three things a caller may say for everything inside a view, on iOS.** `dsKeepsIconSize()` holds icons, and the boxes made for one, at their usual size while the text beside them grows; without it they grow with the text.
  `dsFillsHeight()` makes tiles as tall as the place they are given, as they are in a Grid, for a row of tiles the app lays out itself.
  `dsTouchLimit(_:)` says how far a control inside may take touches outside what it draws, for a host whose own content lies close to it. `.zero` is exactly what is drawn, which may be smaller than `size.touch`, so it is the host that answers for a target large enough. None of them is a setting, and no style depends on them.
- **Words in less height than they need, on Android.** A text with no limit on its lines ends the last line that fits with "…". A host app whose words were cut off where the height ends sets `LocalDSCutsAtHeight` to true, once, around everything: then they are cut there without a mark, and in an Inline Notice the words and the button end where the notice does.
  iOS has no such value: there the system's own text ends with "…", in an app as in the library. It is no setting, and the other styles keep the "…".
- **These are the only things a host may take over inside a component.** iOS names them `dsGlyphHook` and `dsFocusHook`, Android `LocalDSGlyphHook` and `LocalDSInputWrap`, and another is a decision like a new setting.
- **Words are read as text.** What is neither a control nor a heading is plain text for a screen reader, also where a part reads several words as one
  element: Tag, Badge, Key Value Row, Stat Tile and each step of a Step List. On iOS that is the static text trait. One that can be pressed is a button instead.
- Icon Button takes `glyphFill` (`outline`, the default, or `solid`) as content and hands it to its glyph.
- Sample pictures are named `sample:1` to `sample:6` (see below); a source of that name needs no file and no network.
- Whatever a gesture does can be done without it, by keyboard and by screen reader. The readings of Swipe Actions, Pull to Refresh, Context Menu, Image Viewer, Navigation Drawer, Split Pane and Reorderable List say how.
- **Where a drag begins.** Where a reading gives a distance after which a drag
  takes a part along (10 units in Swipe Actions and Navigation Drawer), a
  platform that has a drag threshold of its own uses that instead: the touch slop
  on Android, the default of its pan gesture on iOS. So a part inside something
  that scrolls or turns pages claims its drag no later than what is round it. The
  web has none and keeps 10. How far a finger may slip before a long press is
  cancelled is not such a distance and stays as the readings give it.
  It says nothing of the divider of a Split Pane, which follows after 3 units on every platform; a handle with a drag of its own may differ.
- A window is `compact` under 600 units wide, `medium` from 600 and `expanded` from 840. The width is that of the Screen Scaffold itself, not of the device, so a split screen or a resized window counts as what it is.
- The library holds no translated text. A component takes any text it speaks or shows (a copy button's label, a badge's meaning) from the caller.
- **A pill round several lines.** A shape with the `full` radius is a pill round one line. When its words take more, no corner is rounder than
  half of what the shape is tall with one line, its padding included, so the corners never reach the words, as a Chat Message's bubble has it.
  That holds for Button, Split Button and Segmented Control, its track and its segments; for a Tag see "Open differences".
- **What is chosen stays in view.** In a row that scrolls sideways and has a chosen item, Tabs and Chips with `layout: scroll`, a chosen item
  that was in view still is after the row or its items change their width, as when the phone turns or the text grows: the row scrolls by
  the least that shows it, at once. With several chosen it is the first of those that were in view. One that a person has scrolled away from stays
  away. A Segmented Control never scrolls.
- A `renderer` is not inherited through `extends`.
- An `outline` fill casts no shadow.
- A number with its sign keeps its order in right-to-left: `+2` of an Avatar
  Group, `99+` of a Badge, `+12%` and `-8%` of a Stat Tile. It is set apart from
  the text round it as left to right; a `delta` with words takes the direction
  of its first letter. Where it stands follows the layout. A unit belongs to its
  number: `2.8 km` reads number, then unit, and a unit in Arabic or Hebrew
  letters stands at the left of its number. The first letter of the two decides.
  `unitOrder: reading`, of Stat Tile for its value and detail and of Meter for the label and value of `layout: row`,
  lays the text out as a line of the interface instead: from right to left `12 m` stands with the `m` at the left.
  In left-to-right the two are the same, a `delta` never changes, and a screen reader hears the text as written.
  It follows an app that shipped so; a new style keeps `written`.
- A shadow's `x` offset does not flip in right-to-left layouts. The light stays where it is.
- Spinner sizes are `iconSm`, `iconMd` and `iconLg`, and `xl` is 32 units in every style. One turn takes three times `motion.slow`.
- A Spinner's `kind: system` is the platform's own indicator with the size and the colour of the Spinner: the spokes on iOS, Material's `CircularProgressIndicator` on
  Android. How it moves is the platform's. `stroke` and `track` count only on Android, since the spokes have neither. The web has none of its own and draws `ring`.

Where the catalogue has no setting, every renderer uses the same reading. The
web renderer in `scripts/component-gallery/library/components/` was built
first and is the reference for anything not listed here.

**The web gallery is a tool for checking the other styles, not a preview of the OpenCode app.** It does not read `platforms`, so it shows
OpenCode without what the style says for Android or iOS alone. Some settings have one drawing on the web whatever their value is, each with its reason
beside it in the web renderer (`alike`). Most are about something the web does not have. Five it could draw and does one way:

| Setting | On the web |
| --- | --- |
| `buttonGroup.pressPlace`, `listItem.pressPlace` | The tint of a press lies under the words |
| `splitButton.corners` | Round corners only |
| `charts.labelRoom` | No room is kept for labels that no point has |
| `swipeActions.labelFit` | The action grows with its label |

For these too the web gallery does not preview the OpenCode style. How OpenCode looks is judged on iOS and Android.

| Component | Reading |
| --- | --- |
| Avatar | Sizes are `controlSm`, `controlMd`, `controlLg` |
| Avatar | Initials take the size of `text` as long as they fit, and get smaller where they would not: one em is at most 60% of the avatar's width for one character, 45% for two, 36% for three and 30% for more. The avatar does not grow with the text size |
| Avatar | `tiny` is `sizeTiny` wide, for a picture beside a line of small text. It shows one initial at most, in `labelSmall`, and has no badge |
| Avatar | `badge` is a Badge, a dot or a count, whose centre lies on the avatar's edge at 45 degrees towards the top end corner. It is drawn over the avatar and is not clipped by its shape |
| Avatar | `mini` is 16 wide, for a line of `caption`; `xl` is 64 and `xxl` 88, for the head of a page. `mini` shows a picture or a glyph of 12 units, never letters: with initials alone it shows `user`. The initials of `xl` take the size of `title` and those of `xxl` that of `display`, and get smaller by the same shares as above. The glyph of both is `iconLg`. Stroke and radius are the style's own at every size |
| Avatar | The style fills all Avatars alike. One that differs names a `look`: `quiet` is the one that stands back, such as a second person or a place to add one. An Avatar Group passes on the `look` of each of its avatars. `check` holds the initials to 4.5 : 1 on every such fill |
| Avatar, Media Tile, Icon Button | **A badge on a corner.** `badge` is a Badge: a dot, a count or a glyph. `badgePlace` is `top` (the default) or `bottom`, always at the end side, so it changes sides in right-to-left. On an Avatar, a `circle` Media Tile and an Icon Button with a shape at rest its centre lies on the edge at 45 degrees. An Avatar places it as on a round one whatever its radius, the centre 14.6% of the width in from both edges; an Icon Button goes by its own radius. On a bare Icon Button it lies on that corner of the glyph's box. On a `square` or `wide` Media Tile it stands wholly inside the picture, `xs` from both edges, and there it may be a Tag instead. It is drawn over the part, is not clipped by it, takes no taps and moves with it when it is pressed. `mini` and `tiny` Avatars have none |
| Avatar, Media Tile, Icon Button | At large text a count or a Tag grows only while it is no taller than half of the part, and is never smaller than at 100% text. So a count does not cover the initials of an Avatar. A count of a bare Icon Button never reaches past the button's own touch area at the end side: it moves in over the glyph. A screen reader hears the part, then what the caller says the badge means ("Robin Oakes, 3 new"); a badge without such words is skipped |
| Badge | `kind: glyph` is a disc `iconSm` plus two times `xxs` wide, filled with the tone's colour, with `glyph` in its `on` colour, 12 units wide, in the middle. It does not grow with the text. It always has the `full` radius |
| Image | `ratio: free` is as tall as the picture itself at the width it has. Where the caller gives the place a height too, such as a cell of a mosaic, the Image fills it, and `fit` says how the picture stands in it: `contain` shows all of it and `cover` fills the place, both centred |
| Image | While the picture loads, the Image is filled `surfaceSunken` with `placeholder` in its middle, a glyph (`image` when none is given) in `textMuted`, `iconLg` wide, which pulses unless the user has asked for less motion. When the picture fails, in the `failed` state or because it could not be loaded, the glyph is `warning` in `danger`, the same size and still, whatever `placeholder` is. The shape, the size and the accessibility label stay as they are in both |
| Avatar Group | The avatars stand on one line, `gap` apart, each an Avatar of the group's `size` in the style's own look, without a badge. Up to four are all drawn. With more than four the first three are drawn, and the fourth place is an Avatar with the number of the rest as its initials: `+2` for five, `+99` at most. It does not wrap and does not grow with the text size |
| Avatar Group | The group is one element for a screen reader, an image, which reads its `accessibilityLabel`, or without one the names of all its avatars in order, the counted ones too. Nothing in it is tappable |
| Avatar Group | With an `overlap` each avatar lies that far under the one before it, and `gap` counts for nothing. Round ones are cut out round the one on top, with `thin` between them. `tiny` is Avatar's own `tiny`: one initial at most, and with more than four the last place has the `more` glyph in place of the number |
| Skeleton | A 12% wash of `text`. Circles use `full`, blocks cap their radius at `lg` |
| Link | Visited draws in `textMuted`. An inline link keeps the sentence's font and size and takes only the weight from `text` |
| Link | An inline link can be given its sentence: `before` and `after` are the words round it, and all of it wraps as one text. `sentenceRole` and `sentenceTone` are the role and the tone of those words, as on Text, `body` and `default` unless said. The tone colours the words only; the link keeps the colour that `color`, `emphasis` and its state give it. A look for a sentence is not a setting of a style |
| Link | `emphasis: quiet` draws in `textMuted` and is never underlined, whatever `color` and `underline` say, pressed included. Standalone it takes the `caption` role in place of `text`; inline it keeps the sentence's font, size and weight |
| Link | The line under a link is `thin` and stands `xs` under the baseline on the web. iOS and Android draw the system's own underline, which has a place of its own and cannot be moved: a noted exception |
| Floating Action Button | Regular is `controlLg` plus `sm`, small is `controlMd` |
| Floating Action Button | `stroke` counts with `accent` and `primary`. A `surface` button is nearly the colour of the page, so it has an edge of its own, `surfaceStroke`, in `border`: a `hairline` unless the style says otherwise, whatever its `stroke` is. Only a style that sets `surfaceStroke: none` itself has none, and then `elevation` must not be `none`, since the shadow alone sets the button off from the page. `check` holds that, and holds the line of all others to 1.1 : 1 against `bg` in both modes |
| Floating Action Button | `width: fill` takes all the width its place offers; in a row or a Toolbar that is what the other items leave. A regular one is then `controlLg` tall, as a Button is, and its glyph is medium. Glyph and label stay together in the middle |
| Icon Button | `emphasis: danger` is the tertiary button with its glyph (and its spinner and pressed tint) in `dangerText`. In a Top Bar with `actionFill: tonal` it gets the circle like the others and keeps the colour |
| Icon Button | `secondaryColor` and `tertiaryColor` colour the glyph, its spinner and its pressed tint. `tertiaryColor` is for a button on the page or in a row. In a Top Bar, a Toolbar, a Floating Dock and a Mini Player a `tertiary` glyph keeps the content colour of the bar, and on an Inline Notice with `emphasis: solid` every glyph keeps the `on` colour |
| Icon Button | With `label: below` the `accessibilityLabel` is also drawn, as text centred `labelGap` under the shape. Shape and label are one button: one target, one element for a screen reader, one place for keyboard focus. Any tap on either presses it, and the target is at least `touch` in both directions. The pressed tint, the spinner and the focus ring are drawn on the shape only; with `press: scale` both shrink together, about their common centre |
| Icon Button | The shape is `sizeLabelled` wide with `label: below`, or `sizeCompact` when `size` is `compact`; its glyph is the size it has without a label. `labelTone` colours the label at every emphasis: `text`, `textMuted` or `accentText`. The button is as wide as the wider of the two, never wider than its place, and stands in the middle of a Grid cell with its top on the cell's top. A label that does not fit wraps between words, all of its lines shown |
| Button, Split Button | `secondaryFill: soft` is for secondary buttons on the page and on plain surfaces. The action of an Inline Notice or a Banner draws `tonal` in its place, since `accentSoft` would clash with the notice's own colour. Icon Button keeps its own `secondaryFill` |
| Button | `size` has two more steps. `medium` is `heightMedium` tall and otherwise the `regular` one. `mini` is `heightMini` tall, for a line of small text: `sm` at its sides, the label in `labelSmall`, a glyph of 12 units, `xs` between them, and no corner rounder than half its height. Both grow with the text: a `mini` one is at least as tall as its label and `xxs` above and below. Its target is `touch` all the same, so two `mini` buttons under each other want `lg` between them. A Bottom Sheet, a Dialog, a Top Bar and a Toolbar draw `mini` as `compact` |
| Button, Icon Button | The spinner of a loading button is as large as the glyph of a button of that `size`, whether it has a glyph or not: 12 units in a `mini` one (the glyph's size where the style sets `button.textMini`), `iconSm` in a `compact` one and in a `mini` one that a bar or a panel draws as `compact`, `iconMd` in the others and `iconLg` in a `large` Icon Button |
| Button | `words: hidden` draws the Button with its `leadingIcon` alone, as wide as that and `padX` at both sides, and the label is still its name for a screen reader. Without a `leadingIcon` it draws the label. It is for a Button that stands with others, such as the second half of a `joined` pair |
| Button, Split Button, Icon Button | `outlineColor` counts for `secondary` with `secondaryFill: outline`. `faint` draws the line in `border`, for an app where the glyph and the label say enough: no rule for contrast holds the line of a button that has either |
| Button, Split Button, Icon Button | `outlineColor: control` draws the line in `borderControl`, which `check` holds to 3 : 1, and `label` in the colour of the label and the glyph, which it holds as words. In a Split Button the line between its two parts takes the same colour |
| Button, Icon Button | `emphasis: accent` fills `accent` with the content in `onAccent`, for the one action that goes on, whatever `primaryColor` is. In a style whose `primary` is its accent the two look the same |
| Button, Icon Button, Split Button | `disabledLook: plain` draws a disabled button at full strength: `surface`, a line in `borderSoft` and the content in `textMuted`. A `tertiary` one has neither fill nor line and `textSubtle`; an `accent` one is 10% of `accent` over `surface`, line included, with `textSubtle`, and shrinks to `button.accentOff`, a change that moves over `standard`. With `disabledLine: over` its line is the accent at 10% once more over that fill. A `wash` is half as strong |
| Button | `shape: pill` has round ends, `button.pillPadX` at its sides and is at least `button.pillWidth` wide. `secondaryFill: wash` is `text` at `button.wash` of its strength, without a line |
| Button, Icon Button | `longPress` is a second thing a button does when it is held: after `button.hold` on iOS and the web, after the system's own time on Android, with the haptic of a long press, and the button is then not pressed. A secondary click and the menu key do the same. It is offered to a screen reader as an action under the words the caller gives |
| Icon Button | `shape` is for one button: a `circle`, or a `square` with the corner `squareRadius`. `letters` are one or two letters in place of a glyph, never read out: the `accessibilityLabel` is the name. `dangerFill: solid` is `danger` with the glyph in `onDanger` |
| Link | `look: strong` is for a link that stands alone as the second action of a page. `disabledLook: plain` draws a disabled link at full strength in `textMuted` |
| Button | `primaryColor: selection` fills with `selection`, for a Button that stands for something chosen |
| Button | `secondaryColor` and `tertiaryColor` colour the label, its glyphs, the spinner and the pressed tint. `secondaryColor` counts with `secondaryFill` `outline`, `tonal` and `surface`; `soft` has its own colour. The line of an `outline` stays `borderStrong`. `underline` takes the colour of its words. On a notice, on an `inverse` ground and on glass the surroundings decide, as before |
| Icon Button | `size` has three more steps. `mini` is `sizeMini` wide with a glyph of 12 units, `match` is as tall and wide as a `regular` Button of the style, with a medium glyph, to stand beside one, and `large` is 64 with a glyph of `iconLg`, for the one main action of a page such as Play. With `label: below` all three keep the label under them. A `mini` target is `touch` like any other |
| Icon Button | `tertiaryColor: accent` is `accentText` |
| Icon Button | `secondaryFill: wash` is `text` at `button.wash`, the strength of Button's, so the two are the same side by side |
| Button | `labelAlign: start` starts every line of a label at the start edge of the label, which itself stays in the middle of the button. A label of one line does not change |
| Button, Icon Button, Split Button | `disabledMix: oklab` mixes the 10% of `accent` in the Oklab space in place of the sRGB one, as a platform may that mixes colours so by itself. The two differ by a few levels of 255 |
| Icon Button | `secondaryStrength: half` draws the fill of a `secondary` button at 50%, so that a picture shows through. It is for a look, such as `onPicture`. The glyph is held at 3 : 1 on it over opaque white and opaque black. In a floating place of a Screen Scaffold, and on glass, the fill is whole |
| Icon Button | `secondaryFill: inverse` is `surfaceInverse` with the glyph in `textInverse`, whatever `secondaryColor` says. In `look: onPicture` it is a light button on a picture, since what stands on one is drawn in the dark colours |
| Icon, Icon Button | `link`, as a `tone` or a `tertiaryColor`, is the colour of what leads somewhere or explains something, such as a translation. Without a `link` in the theme it is `accentText`. A glyph is held to the 4.5 : 1 of the words in that role |
| Chips | `size: mini` is `heightMini` tall, with `sm` at the sides, the label in `labelSmall`, a glyph of 12 units and `xs` between the chips. One row has one size. In `wrap` the lines stand `sm` apart, and the targets of two lines meet halfway |
| Tag | `neutral` and `ghost` leave the word in the tone's colour: on the grey fill, and on nothing. `ghost` has no padding, so its word stands on the text edge. `check` holds the word of every tone there in a style that uses one |
| Button Group | `attached` ignores `gap` |
| Button Group | `join: one` is a pill in `surface` with a line in `borderSoft`, as tall as a `medium` Button, line included. Its Buttons are `medium` ones on one line without a fill, a line or corners of their own; one without words is as wide as the pill is tall. Lines in `borderSoft` stand between them, `buttonGroup.lineInset` short of its edges. The label is in `text`, that of a disabled one in `textSubtle` at full strength. A press tints the Button from edge to edge inside the pill and shrinks nothing. It counts for a `row` that does not scroll |
| Button Group | `active` on a Button means that what it stands for is on now: its label is semibold and its content in `onAccentSoft` with `join: one`, and a screen reader hears that it is selected. A Button that is one of a set of choices belongs in a Segmented Control |
| Button Group | `pressPlace: under` keeps the tint of a Button with `join: one` under its words on a platform whose `state.pressPlace` is `over` |
| Split Button | `halves: apart` draws a Button and a square Icon Button, `splitButton.halfGap` apart, equally tall, with the corner `splitButton.innerRadius` where they meet. Each is pressed by itself and has its own focus ring, and the glyph does not turn. `size: medium` is `heightMedium` tall |
| Split Button | `longPress` on the main half opens the same menu as the second half, as a secondary click does. `menuOpen` says that the menu is open now, and the caller changes it |
| Split Button | With `halves: apart` the first half has the padding of a Button, `button.padX` and `button.padY` too, and the chevron of the second is `iconSm`. `maxLines` is that of Button, for its label. `corners: round` keeps arcs of a circle at all its corners where the style's `corners` is `system` |
| Split Button | `loading` is that of Button: the spinner stands in place of the label, which keeps its room, so nothing moves. The second half is off meanwhile, and a long press opens nothing |
| Action Row | `actions` are the answers to one question, each a Button or a Split Button, or one of them inside what the caller puts round it. The first stands at the start and the others at the end. Their order never changes, for the eye, for focus or for a screen reader. For any other line with a group at each end take a Split Row, which never changes what it holds |
| Action Row | **On one line.** The first of these that fits: every button with its own side room; with `actionRow.padStep`; with `actionRow.padLeast`; and with that and the second half of a Split Button at `actionRow.menuLeast`. What is left over goes between the first action and the second, never less than `gap`. A step that is not smaller than what the button has is none, so a style with tight buttons never gets wider ones. The first half of a joined Split Button, its label and side room together, is never narrower than a touch target. The second half gets narrower only at the last step. `fit: wrap` has the first of them only |
| Action Row | **On more lines.** With `overflow: share` the last action fills the last line, and those before it share the line above in equal parts. One that is too long for its part takes what it needs, and the others divide the rest. That line tightens by the same steps. When it does not fit at the last of them either, and with `overflow: stack` at once, each action has a line of its own. Two actions have a line each |
| Action Row | **One width, one look.** A button in the row takes what it is offered. When that is less than it would have by itself, its side room gives way down to the least step, then the second half, and only then does its label wrap between words, its lines centred, as in any Button. This holds for the label of a Split Button with `halves: apart` too, unless the caller gives `maxLines`. Only widths change, so an open menu, the focus and a press live through a turned phone or a new text size |
| Action Row | The side room of a button is `button.padX`, as a setting or as a size between two steps, and of a `pill` `button.pillPadX`. All buttons of one row have the same: a pill and a usual one do not stand in one row. `button.pillWidth` does not count in it |
| Action Row | **What fits.** A label is as wide as on one line in its own font and text size, rounded up to a whole unit after 0.05 is taken off; a glyph, a line and the gap between two halves are rounded the same way. The room is rounded down to a whole unit. A room that is at most half a pixel of the screen short of a whole unit counts as that unit, since a parent is itself rounded to a pixel; 0.05 counts as well where half a pixel is less. What is short never comes off a label. What is exactly as wide as the room fits. Parts of a shared line are not rounded. `samples/actionRow.json` has the cases each platform is tested against. Fonts differ, so two platforms may break the same row at widths a unit or two apart. Asked for its least width, as a Grid asks an item, a row says that of its widest action on a line of its own, with the least side room and the least second half and its label on one line |
| Action Row | A second half at `menuLeast` is narrower than `touch`. Its target reaches into the gap after it, up to `touch` and no further than the middle of the gap, so with a gap of 8 it is 40 wide: the one target that may be narrower than `touch`. Where a platform widens small targets by itself, that counts, as long as a touch on the next button never opens the menu |
| Floating Action Button | `shadowForm: system` is the platform's own shadow of something raised, as high as half of `fab.shadow`, as `thumbShadow: system` of Slider. The web draws one like it |
| Floating Action Button | `look: quiet` is for something the page offers for a moment, such as the way back to its end, beside the main action other screens have. `press: fade` moves only what stands on the button. With `disabledLook: plain` the whole is `fab.disabled` strong |
| Button Group | **Side by side, or under each other.** In a `row` with `fill` the Buttons share the width equally. When a word of a label does not fit its share, that Button takes the width its longest word needs and the others share the rest. When the longest words of all, with their glyphs and padding, do not fit beside each other, all the Buttons go under each other, `gap` apart, in the same order, each as wide as the group. No Button drops its label or its glyph for it, and where glyphs grow with the text, those of Buttons side by side keep their usual size, since the room is for the words. A `hug` group puts what does not fit on a new line. `attached` Buttons stay one shape. Measured again when the width, the text size or the words change |
| Button Group | `layout: scroll` keeps the Buttons on one line, each as wide as its content with its label on one line, and scrolls sideways. As with scrolling Chips, the row runs to both edges of the screen while the first Button starts on the page's text edge, there is no scroll bar, and nothing snaps. Every Button is drawn as a `compact` one, whatever its own `size`, and is `scrollHeight` tall, or taller when large text needs it. A Button that gets keyboard focus scrolls into view, clear of the edges. It is for `axis: row`: a `stack` ignores `layout`, and `scroll` ignores `distribution`. `join: attached` works in both |
| Action Tile | `badge` is a slot in the top corner at the end of a `stacked` tile, `md` in from both edges, for a Badge. It says nothing by itself: the caller puts it into `accessibilityLabel`, which takes the place of label and caption. A selected tile shows its check mark there instead |
| Action Tile | `press: ground` draws the tile in `surfacePressed` while pressed and shrinks it, with no tint of `state.press`. Where the platform has a sign of its own for a touch, as Android's ripple, that runs over it. |
| Action Tile | A `stacked` tile that is taller than its content has the room between the glyph and the words. In a style that sets `actionTile.minHeight` the words follow the glyph, `md` under it, and the room is below them |
| Action Tile | `disabledLook: quiet` keeps the ground of a disabled tile as it is and draws only what stands on it weaker, in `disabledColor` |
| Action Tile | Selected is an `accentSoft` fill, an `accentText` border and a check mark |
| Action Tile | `source` is a picture, for the `inline` layout only (`stacked` keeps its glyph). It takes the glyph's place: `touch` wide and as tall as the tile, so a square until large text makes the tile taller, when it is cropped as `cover` does. It is flush with the tile's start, top and bottom and clipped by the tile's radius, with the words `sm` after it. The tile is then `touch` tall at least, and the label takes up to two lines. `glyphFill` works as on Icon Button |
| List Group, Picker | `fill` is the ground of a `card`, and of the shapes of `separator: gap`. An `inset` block stays `surfaceSunken`. `separatorColor` is the line between two rows; `auto` is the Divider's own `color`. The line round the block is `border` |
| List Group | `separatorStroke: system` is the platform's own divider in `separatorColor`, as thick as the platform draws it at the text size of the moment: one pixel on iOS at the usual sizes, more at the largest, and Material's divider of 1 unit on Android, whose last row of pixels is only partly covered where the unit is no whole number of them. Where a platform has none of its own, as on the web, it is `hairline`. The line round the block keeps `stroke` |
| List Group | `strokePlace` is where the line of a `card` lies. `beside`: round the rows, which begin inside it. `over`: on the outer edge of the rows, on top of what they draw. `edge`: on the edge of the block, half of the line outside it. With the last two a row begins at the edge of the block and the block is no taller than its rows. With `separator: gap` it counts for nothing |
| List Group | A row can carry an `id`. It says which row is the same one when rows are put in, taken out or moved, so that what the row holds stays with it, such as a swipe that is open or focus. Two rows with the same one are an error. Without ids a row is known by its place |
| List Group | `separator: gap` makes each row its own shape. `container: inset` is a sunken block with inner padding and no shadow. `plain` ignores radius, stroke and elevation |
| Key Value Row | Inside a List Group it uses List Item's padding. With `ownPadding` it has none there, for a row whose caller has put it into padding already |
| Key Value Row | `stackedText` is the role of the value in `stacked`; `auto` is `valueText`. `gap` is the least room between the two of `inline`. `inlineOverflow: wrap` never puts the value under the key, at any width or text size: the key has the room its words ask for on one line and the value the rest, each wraps between words, and the key gives way only where the longest word of the value would not fit |
| Key Value Row | Two more words of `inlineOverflow` never put the value under the key either, and break it inside a word where they have to. They follow apps that shipped so, and a new style has neither. `squeeze`: the key has its whole line first, up to the whole row, and the value what is left. `halves`: the one that asks for less has what it asks for, up to half of the room, and the other the rest |
| Key Value Row | A `stacked` row asks for no more width than its longer text, and fills what stretches it. Both texts begin at the start edge either way. The style may set the room between them in `between` |
| Tag | `size: small` is for a word beside a title: `xs` at the sides, nothing above and below, in `textSmall`. `medium` is the Tag as it was. The style may set the four paddings in `between`. `weight` and `weightSmall` take the place of the weight of the role: 500, 600 or 700 |
| Tag | `neutralColor` and `neutralColorSmall` colour the word and the glyph of a `neutral` Tag on every fill but `solid` |
| Key Value Row | `inline` draws the key and the value on one line, at least `lg` apart. The key has up to half of the row and wraps between words there. That half is a share, not a limit: the longest word of the key and the longest word or number of the value each get the room they need first, so the key may take more than half, or less. A number counts with its unit, "4 km" as one word. Only where the two do not fit beside each other does the value go under the key, as `stacked` draws it, before a word breaks or a number gets smaller. This is measured again when the width, the text size or the words change. iOS also draws it so at every accessibility text size, whatever the words |
| Section Header, List Item, Page Header, Tab Bar | `textSubtle` is a style's faintest readable text. Where `color`, `valueColor`, `eyebrowColor` or `restColor` asks for it, "Contrast" holds it to 4.5 : 1 |
| Section Header | Its rule uses Divider's stroke and colour |
| Section Header | `emphasis: quiet` draws the title in `quietText`, in its own case, for a name such as that of a folder. `inset: none` leaves `padX` out, for a header whose place has the margin already. `detail` is a short text at the end, such as a count, in `quietText` and `detailColor` with digits of one width; a link stands after it. `titleCut` cuts a title of one line as on a Tree Row |
| Section Header | `pressable` makes the title a button of its own, and `value` stands after it behind a middle dot in `accentText` and in its own case: what the section shows now, which the press changes. The press covers the title and the value and not the row. `accessibilityLabel` is what is heard in the place of the title, the `value` and the `detail`, which are then not heard one by one: "Fruit, 3 items". The title stays a heading in each case |
| Divider | `thickness: band` is a strip `sm` tall filled with `color`, for a break between two parts of a page. `stroke` and `line` do not count then, and a `vertical` Divider is always a line |
| Card | `content` is a free slot between the body and the actions; the title is optional. Card, Selectable Card, Stat Tile, Meter and a block Code Snippet fill the width they are given; Tag, Badge and Page Indicator fit their content. A Code Snippet's copied state lasts six times `motion.slow`. A Badge count above 99 shows "99+" |
| Card, Dialog, Modal | `fill: quiet` is `surfaceQuiet`. Everything on it draws as on the page |
| Card, Stat Tile | `strokePlace` is that of Surface: `beside`, the line lies round the padding, `over`, on the outer edge on top of it, or `edge`, half of it outside. A style sets it for `card` and a Stat Tile has the same. A Selectable Card does not read it, since its line says what is chosen |
| Card | `fill` is the ground of a `plain` Card. `raised` and `tonal` keep theirs |
| Card | `line: dashed` dashes the card's own line. It says that the card offers something, so it belongs in a look, and it is never what tells a chosen card from another |
| Surface, Card | `outset` widens it by that much at both sides, past the text edge of the page. Use it in a look that also has a small `pad`, and never more than the page's own `padX` |
| Surface | `fill` is the ground of the `base` level. The other levels keep theirs |
| Surface | `strokePlace` is that of List Group: `beside`, the line lies round the content and its padding, `over`, on the outer edge on top of them, or `edge`, half of it outside. With the last two the padding counts from the outer edge |
| Surface | A `raised` one with a look can be a dock: a ground at the foot of the page on which the caller puts what it likes. How far it stands from the screen's edges is the caller's |
| Stat Tile | `detail` is a line under the value, in `textMuted`, for what a trend cannot say. On Android and the web the value has digits of one width in every style; iOS draws the face's own digits unless the caller passes `valueDigits: tabular`, a parameter of the iOS view and not a setting ("Open differences"). A screen reader hears label, value and detail as one element, whole, however they are cut. `labelMaxLines`, `valueMaxLines` and `detailMaxLines` cut them, and `minScale` lets the value shrink first |
| Selectable Card | `preview` is a slot for a picture of what the choice looks like. `below` stands under the words over the whole width, `end` after them in the middle of the height, as wide as it is. A picture says nothing to a screen reader unless the caller gives it a label |
| Selectable Card | `mark: check` draws a check mark in `accentText` after the words, on the chosen card only. `mark: radio` draws a ring before the words, `iconMd` wide with a line of `thick`, on every card; the chosen one is `accentText` with a dot half as wide. With either, words and marks stand in the middle of the height. `selected: check` then draws no mark of its own |
| Selectable Card | `selected: wash` is `outline` on a ground of `accentSoft`, and the words keep their colours, where `fill` gives them `onAccentSoft` |
| Selectable Card | `tag` is a small Tag 6 units after the title, or under it when both do not fit: the title does not break to make room for it. A screen reader hears title, body and tag, or `accessibilityLabel`. On iOS `checkAccessibilityLabel` is read for the check mark as well, for an app that says more than that the card is selected |
| Selectable Card, Stat Tile | The card's `elevation` always applies. With `selected: check`, `selectedStroke` is the ring around the check mark |
| Stat Tile | Up draws in `success`, down in `dangerText`. The value breaks between its words and never inside a number |
| Stat Tile | It is a ground like the Card it extends, since words in `textMuted`, `success` and `dangerText` stand on it |
| Grid | `adaptive` has as many columns as fit at `minItemWidth`, 2.5 times `row` when left out. `minColumns` and `maxColumns` bound that; the lower one holds also where an item is then narrower. The last row keeps its columns, so an item alone in it is no wider than the others |
| Flow Layout | `gap` for one call takes the place of the style's, and `lineGap` is the room between lines, the same as `gap` when left out. Each is a space step, or a number of units for a layout of the app's that lies between two |
| Readable Column | `maxWidth`, in units, takes the place of the measure in characters that `width` stands for, for an app that has one width for all its pages |
| Grid | Where a word or a number in an item is wider than its column, as with large text on a narrow phone, `two` and `three` have a column less, down to one. Every text in an item counts with its words whole, also one that may break inside a word; scripts that put no spaces between words have none to count. This is measured again when the width or the text size changes. Any component can be an item, so each has to be able to say how narrow it gets, its longest word included, also one that arranges its parts by the width it is given, as an Action Tile does with `trailing` |
| Accordion | `container: card` makes each item its own card |
| Step List | Done markers fill with `surfaceInverse`. Markers use the `full` radius |
| Page Indicator | The pages that are not current draw in `textDisabled` |
| Page Indicator | `shape: pill` draws dots, and the current one as wide as `xl`. When the page changes, the widths of the old and the new one move over `standard`, or at once for a person who asked for less motion. The style may set the dot, the gap and the wide one in `between` |
| Feature Item | `tonal` is the neutral soft fill. `tone: success` colours the icon in `success`, and with `surface` its box too; the words stay as they are |
| Feature Item | `textDirection: content` sets title and body from the side their own first letter asks for, both the same, for a text that is not in the language of the app |
| Feature Item | `titleText` and `bodyText` are text roles. `lone: center` is for a title without a body: it stands level with the middle of the icon, and stays at the top beside a body |
| Feature Item, Selectable Card | `titleWeight` is that of List Item: the title keeps the size and the line height of `titleText` and has this weight |
| Avatar, Feature Item | `outlineColor` is the line of an `outline`: `strong` is `borderStrong`, `faint` is `border`. The line is decoration and is held to nothing |
| Text Input, Search Field | `outlined` is `surface` with a `borderControl` line of at least `thin`. `filled` is `surfaceSunken`, with its `stroke` in `border`. `underlined` is a bottom line in `borderControl` only and ignores `radius`. On focus the line becomes `focusStroke` in `focus`, in place of the outer ring. Read-only is a dashed line with no fill. Search Field uses `thick`, `md` and `body` for focus stroke, padding and text |
| Text Input | **Right-to-left.** What is in a field begins where the interface begins, whatever language it is in: the placeholder, the caret of an empty field and the typed text stand at the same side, so nothing moves on the first key. That is the right in right-to-left. Letters and digits keep the order of their own language, and a mark at the end of the text stands where the interface reads on, at the left of "Hello" in "Hello!". It holds for every `kind`, `email` and `number` too, and for Text Area, Search Field, Input Chips and the fields of a Field Group. Only a Code Input's digits always run from left to right, in cells that stand at the interface's start. A Chat Message is not a field: its words follow their own language. A placeholder too long for its field is cut at the end of its own words, whichever way they read: the start of "Search places" shows in right-to-left too. Before iOS 26 the system starts typed Latin letters at the left in right-to-left, and an app cannot change it: a noted exception |
| Text Input, Search Field | `fieldFill` goes on from Text Input to Text Area, Select and Field Group, unless the style sets their own; Input Chips and Search Field have their own. A read-only field still has no fill. `fieldFill` changes the ground of a `filled` or `outlined` field and not its line. `underlined` has no ground, and an `inverse` Search Field keeps its own. A `quiet` one takes it as well |
| Text Input, Search Field | `lineColor` is the line of a `filled` field at rest. In use and in error it has the colours every field has. An `outlined` field is known by its line, so that stays `borderControl` |
| Text Input, Search Field | `strokePlace: edge` draws the line half outside the field's edge, at rest, in use and in error, and a Text Area, Select and Field Group have that of Text Input. The field keeps its size. An `underlined` field and one without a line do not change |
| Text Input | **Kinds.** `plain` is text: sentences begin with a capital and the system corrects. `url`, `username` and `filter` are taken as they are typed, without capitals, correction or a spelling mark. `username` and `secure` offer what the system has saved, `url` the addresses it knows on iOS. On iOS `url` has the keyboard for addresses. Android has the one for Latin letters there, because with the one for addresses an empty field no longer offers to paste |
| Text Input, Search Field | **Return**, `submit`: `next` goes on to the next field, `done` leaves the field, `go` keeps focus, and each then calls `onSubmit`. On iOS only the caller moves focus. `auto` is as the platform has it, and Search Field always says search. In a Text Area Return is a new line, unless `onReturn` takes it from a keyboard of its own. Escape calls `onEscape` or else leaves the field, and Tab leaves a Text Area |
| Text Input, Text Area | `maxLength` cuts what is typed or pasted to what fits, from its start, and counts as the platform's own strings do. A word that is still being composed is not cut before it is done. Nothing says that there is a limit: the caller writes it, such as in the `count` of a Form Field |
| Text Input | `caretColor` is the cursor of a Text Input, a Text Area and a Search Field. The handles and the ground of selected text are the platform's. `areaPlaceholder: one` cuts the placeholder of a Text Area after its first line |
| Text Input, Text Area, Search Field | The placeholder names the field for a screen reader. `accessibilityLabel` is set only when the caller gives one, since on Android a second name hides Paste. A field keeps its selection when the same text comes back from the caller, and an update never takes its focus away |
| Form Field | `errorMark: none` leaves out the icon before the error. `count` is a short text such as `58/60` at the end of a line of its own under the rest, in `countColor` with the digits of `countDigits`. It can stand with an error. Without a `label` nothing stands above the field, and the field names itself |
| Text Input, Text Area, Select, Field Group | `errorStroke` is how thick the line of a field with an error is, at rest. In use it is `focusStroke` |
| Text Area | `minLines` and `maxLines` say how tall it is at least and at most; between the two it grows with its text, and above it scrolls. They come before `growth` |
| Text Input, Text Area, Select, Field Group | `focusColor` is the line of a field in use, in place of `focus`. `check` holds it at 3 : 1 on every ground. The ring that the keyboard draws round anything else stays in `focus` |
| Chips | `fill: soft` is `accentSoft` with the label in its own colour. `selectedStroke` is the least width of the line round a selected chip; the chip does not grow by it |
| List Item, Top Bar | A glyph of `iconXl` is a third larger than `iconLg`. It is for a chevron or a back arrow, whose drawing fills little of its box |
| Select | `leading` is one Avatar, Image or Icon before the value, in a field and in a chip. An Icon without a `tone` has the colour of the value, so that it can be read on a chosen chip's fill. A picture is `iconLg` wide. It shows what is chosen and the value says it, so a screen reader skips it. It is of the closed Select; the list keeps its rows. `indicatorColor` colours the chevron, the caret or the arrows |
| Field Group | It joins two or more fields that are filled in together: from and to, a first and a last day, a name and a password. Each row is a Text Input or a Select with its own content, state and `trailing`, drawn without its own ground, line and corners. The box takes these from the settings it has from Text Input. Every row is at least `height` tall and grows by itself with the text |
| Field Group | **Focus.** One line, `focusStroke` thick, goes round the whole box while any row is in use. The caret says which row. A row without a caret, a Select or a field that is read-only, has the keyboard's focus ring inside itself. A part at a row's end has its own ring and does not light the box. Focus goes from row to row, each with its `trailing` after it |
| Field Group | `rail: marks` puts a round mark, `iconSm` wide, at the start of each row, joined by a `thin` line that reaches from one to the next however tall the rows are. The mark is a ring whose line is 34% of `iconSm`, so the hole is about a third of the mark. It is a drawing: a screen reader skips it, and it changes sides in right-to-left. The words stand the row's `padX` from the marks; with `field: underlined`, whose rows have no padding, `sm`. A `divider` with `inset` starts where the words do there too |
| Field Group | A screen reader hears a group with its `accessibilityLabel`, or the label of the Form Field round it, then each field by its own label, never the placeholder in its place. A field's `error` stands in words under the box, one line each in the order of the rows, and is read with that field. The box then has the danger line |
| Field Group | **An error of the Form Field round it** belongs to all the fields together, such as a last day before the first. The whole box has the danger line, also while a row is in use. The words stand once, under the box and under the lines of the fields' own errors, and are read with every field that has no error of its own. The Form Field's helper is read once, with the group |
| Search Field | `align: center` puts the placeholder in the middle of the room for the text while the field is empty. What is typed starts at the start |
| Search Field | `tone: quiet` draws as a `filled` field whatever the style's `field` is, `quietHeight` tall with corners of `quietRadius` and the style's own stroke. A field shorter than `touch` still takes taps over that height |
| Search Field | `icon: none` leaves out the leading search icon and the gap after it, so the text starts at the field's padding |
| Search Field | `clear: filled` holds for both tones. The disc is `iconSm` wide, `textMuted`, and its edge is `sm` from the field's end (on it when `underlined`). The small cross is cut out of it, so the field's own fill shows through. On an `inverse` field the disc is `textInverse` at 0.7 opacity. The button takes the same taps as a `plain` one, and both are hidden while the field is empty |
| Search Field | `clearCross: bg` draws the cross on the disc in `bg` in place of cutting it out. `clearColor` is the disc, or the cross of `plain`. `markColor` is the search icon and the Spinner of a busy field. An `inverse` field keeps its own colours |
| Search Field | `clearRoom: give` lets the text of an empty field run to the field's end. `submit` is that of Text Input, for the words on the keyboard's Return key; left out it is the one for a search. What is typed is not corrected |
| Search Field | `busy` puts a small Spinner in the place of the clear button. `busyLabel` is its name for a screen reader; without one it is skipped |
| Text Input, Search Field, Action Tile | **`trailing`** is one part inside the field or the tile, at its end: an Icon Button, a compact or `mini` Button, or an Icon. A button there is never taller than the field less two times `xs`: a taller one is drawn at that height. One with a shape at rest stands `xs` from the field's end, a bare one with its glyph on the field's padding, and an Icon there too. In a field the order from the start is the leading icon, the text, `clear` or `trailingIcon`, the line, `trailing`, `sm` apart. An `underlined` field has it over its line, on the text edge. Text Area, Select and Input Chips have no such place |
| Text Input, Search Field | `trailingRule` is a line in `border`, `iconMd` tall, in the middle of the room between the text and `trailing`. Without `trailing` there is none |
| Text Input, Search Field | The text keeps at least 96 units. When a `trailing` Button with a label leaves less, it drops the label and shows its glyph, as in a Top Bar; one without a glyph moves to a line of its own inside the field, at the end, `xs` under the text, and the field grows. Measured again when the width or the text size changes. A disabled or read-only field disables no more than itself: what `trailing` does is the caller's to say |
| Text Input, Search Field, Action Tile | `trailing` that can be pressed is a target of its own: `touch` in both directions, clipped by the field, meeting the target of `clear` halfway. A tap on it does not focus the field or press the tile. Focus and a screen reader go to the field or tile, then `clear`, then `trailing`. Its focus ring is drawn inside the field's. On an `inverse` field a bare glyph and the words of an unfilled button are `textInverse`. A filled Button or Icon Button whose colour is `primary` is `textInverse` there, with its label and glyph in `surfaceInverse`, since `primary` can be the field's own fill. A see-through fill, such as a `tonal` one, is laid over `bg` there, as a ground is, and its glyph keeps its colour. On glass a field keeps its own fill, so what stands in it is drawn as on the page |
| Action Tile | `trailing` works in `inline` only. An Icon there is small and `textMuted`, and is skipped by a screen reader, since the tile is the button. When the words would get less than 96 units, or a word of the label would break, `trailing` goes below them, at the end edge |
| Text Area | `height` sets the vertical padding, so the first line sits where a one-line field puts it |
| Checkbox, Radio Group, Selectable Card | The line of an empty box or ring, that of `selected: check` included, is `borderControl` |
| Radio Group | A radio is always a circle, whatever the style's radii, so it never reads as a checkbox |
| Chips, Segmented Control | Selected chips use the accent tone. A `solid` segment uses `primary` |
| Segmented Control | A segment can have a `count`, a number after its label with digits of one width in `countColor`, and `unseen`, a dot of 6 units in `accent` after that. The three stand 6 units apart. A segment also takes an identifier for the app's tests. A screen reader hears the label, the count and `unseenLabel`, with commas between, or the segment's own `accessibilityLabel` |
| Segmented Control | `overflow: shrink` is one height at every text size, and one line in each segment: `sm` at the sides, and a label that does not fit gets smaller down to 80% and is cut after that. The count is never cut. `stack` is the reading below |
| Segmented Control | `thumbMotion: slide` moves the thumb of `indicator: raised` from the old choice to the new one over `standard`, or the time the style sets in `between`. It does not move when the control first shows, nor for a person who asked for less motion |
| Segmented Control | `thumbFill` is what the `raised` segment is filled with: `surfaceRaised`, or `bg` with `bg`. It keeps its shadow, but not in dark with `raised`: next row |
| Segmented Control | **In dark, a `raised` segment with `thumbFill: raised` is lighter than its track.** Many styles have a raised colour there that is as dark as the sunken one. So it is `text` at 12% over the track, or over what the control stands on with `track: none`, and has no shadow: `segmentedControl.shadow` and `thumbShadow` count in light only. On it a count has the colour of the label, whatever `countColor` says. The `unseen` dot stays in `accent` where that reaches 3 : 1 on the segment over `bg`, `bgSubtle`, `bgDeep`, `surface` and `surfaceRaised`, and else is `text`, so it has one colour in a theme. In a floating place without a track the 12% are mixed over `bg`, and the page does not show through. On glass nothing of this holds. In Wise's Green the label itself has less than 4.5 : 1 on a card |
| Segmented Control | `trackCut: all` cuts what lies in the track, the thumb and its shadow included, to the track's shape. The track's own fill and line, a focus ring and the room a segment can be pressed in are not cut. With `track: none` it does nothing. It follows an app that shipped so, and a new style leaves it at `none`, where the shadow of a thumb may go past the track. On the web the cut is not there while a segment has the focus ring, and a segment can be pressed no further than the track reaches |
| Chips | `leading` is one component before the first chip, such as a small Avatar or an Icon Button. It stands `leadingGap` before the first chip, in the middle of the line, and belongs to the row: with `layout: scroll` it scrolls away with the chips, and with `wrap` it is the first thing on the first line. It is not one of the choices, so a screen reader reads it before the group and not in it |
| Chips | `lineColor` is the line of a chip that is not chosen. `selectedFill: surface` is `surface` with the line in `border` and the label in `text`. `padY` counts for `size: regular`. `disabledLook: plain` does not fade the chips: each is `surface` with its line in `borderSoft` and its label in `textMuted` |
| Chips | `overflow: wrap` lets a label that is wider than its place go on to a second line, from the start edge, and the chip grows. It counts with `layout: wrap`; a row that scrolls has room for every label |
| Inline Notice | `announce: none` is for an app whose notices stand on a page as part of it, and do not report something that has just happened. The notice is read when a person comes to it, like any other text. `auto` says it when it appears: `danger` at once, the others politely where the platform has that. Banner, Snackbar and Status Stack report events and have no such setting |
| Chips | An item with `trailing: menu` has a chevron after its label and opens a menu of other values for what it shows, with `menuOpen` while that is open. It belongs to `selection: none`: a tap runs the caller's action, and the menu is the caller's too. An index in `selected` draws such a chip as a chosen one, when what it shows is not the usual |
| Chips | `leadingLetter` is one letter, or an emoji, on a round ground before the label. Both colours come from the caller, who has them from what the letter stands for, and who sees to it that they can be told apart. It is decoration, so a screen reader skips it |
| Chips | `role: menu`, for an item with `trailing: menu`, is heard as the platform's control for a list that opens: the `accessibilityLabel` is its name and the label its value. Where the platform has none it is a button |
| Chips | `letterWeight: bold` and `letterFace: rounded` are those of `leadingLetter`. An emoji has neither |
| Chips | An item's `accessibilityLabel` is read in the place of its label. `role: switch` is for a chip with `selection: multiple` that turns one thing on or off by itself, and is not one of a set: it is heard as a switch |
| Chips | `fill: wash` is `text` at `chips.wash` of its strength, without a line but with the room for one. `selectedFill: wash` is `accent` at `chips.selectedWash` with a line of it at `chips.selectedLine` and the content in `accentText`. `disabledLook: faint` keeps the chip and draws its content in `textFaint`, at `chips.disabled` of its strength |
| Chips | `glyphSize` and `glyphGap` are for `size: regular`; a `mini` chip keeps its own. A chosen chip with `selectedFill: solid` is `selection` with `onSelection` on it; the other fills stay in the accent |
| Switch | Off is a `textSubtle` track with a `bg` thumb. With `thumbColor: light` the thumb is white on and off, in light and dark, as the switch of iOS is. With `thumbColor: inverse` the thumb is `surfaceInverse` on and off, so the style's on colour and `textSubtle` must both differ from `surfaceInverse`; the check fails a style where either is under 1.5:1. The `bg` thumb is held to 3:1 on the off track |
| Slider | `stepLabels` has a name for each position of a `stepped` slider. A screen reader hears that name for the value, and nothing shows it: the caller writes it beside the slider where it is wanted. `defaultStep` marks one position, counted from 0, with `tick: dot` only |
| Slider | A `thumbFill` of `bg` or `surface` would be lost on a dark ground, so in dark the thumb is `text`. It has a line and a shadow and no halo, and stands on the track without a gap |
| Slider | `steps` counts positions, both ends included. A `square` thumb uses the `xs` radius. While dragging, a halo in the slider's colour at 0.16 opacity reaches 8 units past the thumb on every side, in the thumb's shape: a circle for `round`, otherwise a rectangle whose radius is the thumb's plus 8. It lies over the track and under the thumb. The thumb itself keeps its size |
| Slider | `thumbShadow: system`, with a `thumbFill` of its own, is the platform's own shadow at its own strength, as high as half of `slider.shadow`; `slider.shadowStrength` counts for nothing. `defaultMarkColor` is the dot of `defaultMark: faint`. `disabledLook: plain` leaves a disabled slider as it is: it takes no input, and a screen reader hears that it is off. It follows an app that shipped so; a new style keeps `fade` |
| Charts | `labelRoom: needed`: a `bar` or a `band` has room for the line of labels under it only when one of its points has a label |
| Surface | `corner` replaces the style's radius for one Surface; `style` (the default) keeps it. A Surface without content has no padding, and the caller sets its size |
| Surface | `pad` is the padding at all four sides. The Surface adds it itself on every platform, so what stands in one adds none of its own |
| Section Header | `band: sunken` draws the heading on `surfaceSunken`, a ground, from edge to edge of what it stands in: `sm` above and below the words, no corners. On the page it takes back `padX` as Edge to Edge does, and the words stay where they are without a band, the header's own `padX` included. `rule` still counts |
| Screen Scaffold | `wash` is a colour that fades from the top edge of the screen to nothing 320 units down, drawn over the fill and behind the Top Bar and the content, and scrolling with the content. It is linear, from the full colour at the very top (behind the status bar) to the same colour at 0 opacity, the same in light and dark. A Top Bar over a wash has no fill while the page is at its top and its own fill once it is scrolled |
| Screen Scaffold | `washReach` says how far down the wash goes: `regular` 320 units, `short` 240, `page` as far as the screen is tall. It scrolls away with the content at every one |
| Screen Scaffold | **A row that scrolls.** On the page, Chips, Tabs, a Button Group or a Carousel that scrolls sideways stands in an Edge to Edge with `scroll`. Straight in `floatingBar` or `floatingTop` a scrolling Chips or Button Group does the same by itself: it runs to the edge of the screen that nothing stands before, and its first and last items keep the text edge. Beside a round button it runs to the other edge only |
| Screen Scaffold | `statusFill: subtle` lays `bgSubtle` behind the status bar, over the page that scrolls under it. A `wash`, or a picture up to the top edge, takes that place, and there is none |
| Screen Scaffold | `startPlace: side` puts `floatingStart` at the side of the page, its middle three fifths of the way from the Top Bar to the bottom bar, or without a Top Bar from under the status bar, for a button that is always there and must not cover the first or the last rows. With `floatingEdge: attached` it touches the side of the screen there and keeps its own corners. The page does not scroll clear of it, so nothing that can only be reached there may lie under it |
| Screen Scaffold | A `wash` is the caller's colour, given for the mode the page is in, and is drawn as it is. `text` has to reach 4.5 : 1 on it at full strength. When a picture's own colour is too light or too dark for that, the caller takes the nearest one that is not. `textMuted` stands only where the wash has faded enough for it |
| Screen Scaffold | `pageRadius` rounds the top corners of the page under a Top Bar with `fill: surface`, whose colour shows in them. The page scrolls under those corners. Without such a bar, or with a `wash`, there is nothing to see it on, and the page stays square |
| Split Row | `start` and `end` are lists of items. On one line the start group begins at the row's start, the end group stops at its end, and at least `between` is left in the middle. Items are lined up at the middle of the line, or at its top with `align: top` |
| Split Row | When the two groups at their full width, with their text on one line, do not fit with `between`, the end group goes on a line of its own below: `lineGap` under the start group, still at the row's end. Nothing is cut or made smaller to avoid that. A group that is wider than the whole row wraps its own items, `lineGap` apart, the end group's lines at the end. The order for reading and for focus is start, then end, on one line or two. This is measured again when the width or the text size changes |
| Split Row | `startGap` and `endGap` set the room between the items of each group: `gap`, `gapTight` or nothing. `none` is for `tertiary` Icon Buttons, whose own size already holds their glyphs apart. `glyphEdge` moves the Icon Button at that end of the row outward, so that its glyph and not its shape stands on the row's edge: by half the difference between that button's own size and its own glyph, so a `compact` one moves by what `sizeCompact` and `iconSm` need |
| Edge to Edge | It wraps one part of a Screen Scaffold's content and takes back the page's `padX` at both sides, so the part reaches both edges of the screen, in either reading direction. It draws nothing itself and is not an element for a screen reader. It is for parts that stand directly on the page, not inside a Card, a Bottom Sheet or a Readable Column |
| Edge to Edge | `plain` gives the part the full width: a Banner, a Divider, a picture. `scroll` is for a row that scrolls sideways (Chips, Tabs, a Button Group with `layout: scroll`, a Carousel): its scroll area reaches both edges while `padX` moves inside it, so that the first item starts on the page's text edge, the last one ends on it, and items slide under the edges in between. Elsewhere the readings of these components say that they run to the edges of the screen; this is what does it |
| Edge to Edge | `flush: top` also takes back the `md` above the page's first part, so that a Banner touches the Top Bar. It is for the first part only |
| Tab Bar | With `selectedGlyph: solid` the selected item's Icon is `solid` |
| Select | The value of a closed Select stays on one line at every text size, in a field and in a chip, and is cut with an ellipsis. A screen reader hears all of it, and in the open list it wraps |
| Select | The `chip` shape reads Chips' settings. Its menu reads Menu's settings |
| Tabs | An item's `trailingIcon` is a small glyph after its label. In a `pill` indicator a `hairline` in `borderStrong`, `iconMd` tall and in the middle of the pill, stands between them, `sm` from each; the other indicators have no line and the glyph is `sm` from the label. It belongs to the tab and is not a target of its own |
| Tabs | `padX` is the space at both sides of an item when `width` is `scroll`; `fill` shares the width and keeps `xs`. `gap` stands between the items of a `pill` indicator only; the other indicators have no gap |
| Tabs | With `width: fill` a label is never cut. When one does not fit its share of the width, as with large text on a narrow phone, the whole row is laid out as with `scroll` until all of them fit again, with the selected tab in view. Its ends keep `padX`, whatever `edge` says, since such a row can reach the edges of the screen. Measured again when the width or the text size changes |
| Tabs | `indicatorWidth: label` draws the line as wide as the words, a `trailingIcon` left out. `edge: label` drops the `padX` before the first item and after the last, so that the words stand on the text edge; it does nothing for a `pill` or a `block`, whose shape stands there. `indicator: none` leaves the chosen words to `selectedColor` alone |
| Tabs | `itemHeight` is what a row takes up in the page. Its touch area stays `touch` tall and reaches over what is above and below. The `rule` lies at the foot of the item |
| Tabs | `pillFill` and `pillRadius` are of the chosen item with `indicator: pill`. `gap` also stands between the items of `indicator: none`, so that with `padX: none` the words are that far apart |
| Tab Bar | An item's `badge` is a count or a dot, as Badge draws them, in `badgeTone` |
| Tab Bar | **Where a badge stands**, on a Navigation Rail's `compact` item too. Its start edge is at 75% of the glyph's width, from the glyph's start. Its lower edge is above the glyph's: a count's by 40% of the glyph's height, a dot's by 65%, since a dot is much lower and would stand beside the corner. In right-to-left it is at the other side. A count that would reach over the bar's top edge gets smaller from that same corner, down to its size at 100% text, and only then moves down. A Navigation Rail does not make it smaller, as it says for itself |
| Tab Bar, Badge | **A count at large text.** A count Badge on a bar item's glyph grows with the text size only as long as it stays inside the bar; past that it keeps the largest size that fits. The bar does not grow for it, and the badge never crosses the bar's top edge or its line. It is never smaller than at 100% text: where that size has no room over the glyph's corner, it moves down over the glyph |
| Tab Bar | When a label that is drawn does not fit on its line, only the selected item keeps its label. The other items are then `touch` wide, half as much again with a count, and the selected one takes the rest; its label ends in an ellipsis only if it does not fit there either. A screen reader still hears every label. It is measured again when the width, the text size or the selection changes |
| Tab Bar | While only the selected item keeps its label, the corners of a `floating` bar's item, or of a `pill`, are no rounder than half of `height`: the item is taller then, and rounder corners would reach into the label |
| Tab Bar | `glyphSize` is the size of every item's Icon. `restColor` colours the glyph and the label of an item that is not selected, and `restWeight: regular` draws that label at weight 400. The item keeps the width of the bolder label, so nothing moves when it is selected |
| Tab Bar | `height` is the least height of an item, without the room of the home indicator |
| Tab Bar | `itemPlace: low` puts the glyph and the label at the foot of the item, `xs` over its edge. The bar is as tall as before, the whole item is still pressed, and the room of the home indicator stays. Where an item shows no label, all stand in the middle |
| Tab Bar | `restText` is the text role of the labels that are not selected. An item does not change its width or height when it is chosen |
| Tab Bar | `selectedGlyphColor` colours only the glyph of the selected item, with `indicator: none` or `bar`. Its label stays in `selectedColor`. So a brand colour that is too light for a word can still mark the place: the glyph is held at 3 : 1, the label at 4.5 : 1 |
| Tab Bar | `inset` and `besideGap` are for a `floating` bar on a Screen Scaffold: the bar, with its round button when there is one, stays `inset` from both sides of the screen, whatever `padX` is, with `besideGap` between the two. A `docked` bar ignores both |
| Tab Bar | `fill: fade` is for a `docked` bar, which then has no fill, line or shadow. The page scrolls under it, as under a floating one, and fades out above it into `bgSubtle`: from nothing 2 times `touch` above the bar's top edge, in a straight line to 100% at that edge. From there to the bottom of the screen, the home indicator's area too, it is opaque `bgSubtle`, so nothing of the page shows between or behind the icons and labels. The colour is `bgSubtle` in every style and mode, also when the page's own fill is `bg`. The fade is drawn over the page and under the bar's items and the floating slot. It takes no taps. A `floating` bar with `fade` counts as `bg` |
| Tab Bar | `behind: fade` is for a `floating` bar on a Screen Scaffold: the page fades out behind the bar, so no sharp piece of it stands in the gap beside the round button, at the sides or under the bar. The fade is as wide as the screen. It starts `xxl` above the bar's top edge at 0%, goes in a straight line to 90% at that edge, and in another straight line to 100% at the bottom of the screen, the home indicator's area included. The colour is the Screen Scaffold's own `fill`, `bg` or `bgSubtle`, at those opacities, so at 0% it is that colour and not black. It has straight edges and no blur, line or shadow. It is drawn over the page and under the bar, its round button and the floating slot. It takes no taps, a screen reader does not know it, and it is the same with `glass`, with its fallback and with `solid`. The end of the page and whatever has focus come clear of the fade, not only of the bar: the room under them is counted from `xxl` above the bar. The page does not jump when the keyboard hides the bar: bar and fade go together. A `docked` bar, and a bar outside a Screen Scaffold, ignore it |
| Tabs, Tab Bar | Selected `pill` fills with `accentSoft` for `accent` and `surfaceSunken` for `text` and `primary`. Selected `block` fills with `accent`, `surfaceInverse` and `primary`. The Tabs pill uses the `full` radius |
| Meter | `layout: row` puts label, bar and value on one line, each of them cut to it. The label is in `rowText`. A screen reader hears the label and the value, whole |
| Meter | `segments` is a whole number of dashes, 8 when left out; they share the width equally, `xs` apart, and the value lights the nearest whole number of them. `kind: bar` ignores it. `valueText` takes the place of the percentage, in the same style; an empty one shows nothing there, and a screen reader still hears the percentage |
| Progress Bar | With `kind: indeterminate` one piece runs along the track in the reading direction, from wholly outside one end to wholly outside the other. `segment` is how long it is and `travel` how it goes. For a person who asked for less motion it stands still in the middle, as long as `segment` says |
| Spinner | `track` is the whole circle behind the part that turns, as thick as that part. `tone: muted` is `textMuted` |
| Meter, Progress Bar, Progress Ring | The value is a fraction from 0 to 1. The ring draws in `accentText`; its small size shows no label |
| Modal | `titleText` sizes the title in the bar. `auto` is the Top Bar's own `titleText` |
| Snackbar | A tone shows as a small solid icon chip, since status colours are hard to read on the inverse fill |
| Snackbar | Its message breaks between words only. Beside its action it narrows to its longest word, or to 2 times `touch` when that is more and the message is that long. When the two do not fit, the action goes on a line below the message, its label on the message's start edge. The icon chip stays at the middle of the whole |
| Snackbar | `width: fill` is as wide as the place it has, with the action at the end. `fill: raised` is `surfaceRaised` with `text`. `toneShows: bar` draws no chip and fills the bar with the tone, its words and its action in the colour of words on that tone, or in `textInverse` for `danger`; `neutral` keeps `fill` |
| Snackbar | `detail` is a second line in `detailText` at 70%, on one line and cut at its end. A screen reader hears it after the message, as one element with it. `actionContent` takes the place of the Button. `actionOverflow` has the words of Inline Notice and means the same |
| Snackbar | **One at a time.** With `queue: wait` the next one comes when the one that is up has gone. With `replace` it takes its place at once, with all of its own time, and nothing waits. A message shown again while it is up only has its time again |
| Snackbar | **Its time.** It goes after `time`. `hold: auto` keeps it up while a pointer or keyboard focus is on it, and on iOS, with a screen reader on, one with an action until it is used or dismissed. `hold: none` does not wait for any of these. `announce: polite` lets an error wait for its turn like any other message. `tap: dismiss` lets a tap on the bar beside its action close it. Both, and `announce: none`, follow an app that shipped so; a new style leaves them, since a message that goes is easily missed |
| Snackbar | `travel` is how it comes and goes, always with a fade: `rise` by three fifths of its height, `slide` from under the edge, `scale` from four fifths of its size. With reduced motion there is only the fade. `onHeightChange` says how far it reaches above the foot of its place, its own room to it included, and 0 when it is gone, so that a list behind it can keep its last row clear |
| Inline Notice | `accent: none` shows no icon and no bar. `accent: iconUnlessNeutral` shows the icon only when a notice says more than its words: `info`, `success`, `warning` and `danger` have theirs, and `neutral` has none and leaves no room for it. A `glyph` from the caller is drawn in every tone |
| Inline Notice | The icon stands on the middle of the first line: that of the title, or of the words where there is no title. It may reach past a line that is lower than itself, and the notice does not grow for it |
| Inline Notice | `emphasis: plain` is the words, and the action, on what the notice stands on: no fill, line, bar or padding, whatever the style says. Its colours are those of `soft` |
| Inline Notice | `padX` is the padding at the sides. `actionPlace: end` puts the action beside the words, `md` from them and in the middle of the height, and the words have the rest of the line. It goes under them only where the longest word would not fit beside it, unless `actionOverflow` says otherwise. `bodyColor: tone` draws the body in the colour of the title, and in `textMuted` in the tone `neutral` |
| Inline Notice | Two words of `actionOverflow` keep the action beside the words at any width and text size, and break the message inside a word where they have to. They mean what they do for Key Value Row, and a new style has neither. `squeeze`: the action has its whole line first, up to the whole row, and the words what is left. `halves`: the action has what it asks for up to half of the room, and the words the rest. On iOS both use the system's own row, which rounds its parts to pixels, so the notice can be up to a third of a point wider than its room. An action that gets less than it asks for cuts or wraps its label as its own `maxLines` says |
| Inline Notice | `action: button` is a Button, secondary compact, where the link would be, `sm` under the text. `dismissible` adds the close button at the top end beside whatever `action` is, so a notice can have both; `action: dismiss` stays and is the same as `dismissible` with no other action. The close button is a compact Icon Button: `secondary` in a style whose Icon Button has `secondaryFill: tonal`, its circle `sm` from the notice's top and end edges and its glyph in `text`; `tertiary` in the other styles, with its glyph on the notice's padding. With either, the notice is at least as tall as the button plus `sm` above and below. A dismissed notice leaves no gap. A Banner's close button is always `tertiary` |
| Inline Notice | `media` is a picture drawn in place of the icon, whatever `accent` says: `controlLg` plus `sm` wide, ratio `wide`, corners `xs`, lined up with the top of the text. It is decoration, so a screen reader skips it |
| Inline Notice | `emphasis: solid` fills the notice with the tone's own colour and draws title, body, icon, bar and link in its `on` colour, whatever `fill` and `stroke` say; `neutral` is `surfaceInverse` with `textInverse`. Its action Button is filled with the `on` colour and has its label in the tone's colour. Its close button keeps the emphasis above, with the glyph in the `on` colour and the circle in the `on` colour at 12%. A focus ring inside it is the `on` colour. `soft` is the notice as the style's `fill` draws it |
| Inline Notice | The title, the body and the action break between words only. When the longest word does not fit beside the icon or picture and the close button, the icon or picture stands on a line of its own above the text, `sm` from it |
| Carousel | `itemWidth` is a number of units, or a share of the page's content width (88%); `peek` reads it, and `paged` always shows one item across the whole width. An item is never wider than the page's content: a wider one would come to rest with its end, and a button there, off the screen. Items keep their own height and stand at the top of the row, `gap` apart. The row scrolls sideways and comes to rest with an item's start on the page's text edge, or at its end. It runs to both edges of the screen, as scrolling Chips do, while the first item starts on the text edge. `paged` has a Page Indicator, centred, `md` under it; `peek` has none, and tells its caller which item is first so that one can be placed. The last item counts as first once the row is at its end. When keyboard focus lands on something inside an item, the Carousel shows that whole item at once, without animation, at the nearest place where a swipe would stop, and its Page Indicator follows. An item that is already fully visible does not move. Right-to-left mirrors it |
| Carousel | `heights: equal` makes every item as tall as the tallest one, also when the text grows. A Card or a Surface fills it, with its content at the top. `itemHeight` is a least height in units for that. `own` leaves each as tall as its content. To find the tallest, every item is measured whole: with `equal` none holds a list that scrolls by itself or makes its rows only as they come into view. Such a list has a height of its own and stands in a row with `own`. The `outset` of a Card or a Surface counts for nothing in a Carousel |
| Carousel | `indicator: over` puts the Page Indicator of `paged` on the picture: centred, `sm` above its lower edge, on a pill of `bg` at the shade of "Words on a picture" with `xs` and `sm` of padding, drawn in the dark colours. The room under the row goes. It takes no taps, as before. For `peek` it changes nothing |
| Media Tile | It is as wide as its place, such as a Carousel item or a Grid cell, and the picture fills that width: 1 to 1 for `square`, 16 to 9 for `wide`, a circle for `circle`. The picture is an Image without its radius, so it keeps Image's stroke, its placeholder and what it shows while loading or failed. A `pictureRadius` of `full` counts as `lg`, since it would make a circle of any tile; every other radius is drawn as it is |
| Media Tile | The title draws in `text`, the caption in `textMuted`, with nothing between them; `align` places both. The title takes as many lines as `titleLines` says and the caption two, each cut with an ellipsis after that. When the user's text size is over 130%, neither is cut and both take the lines they need. Either may be left out, and so may both. What is left out takes no room, and without any words there is no `gap` either |
| Media Tile | `pictureHeight` is for `wide`: a step shows the whole picture at that height, without a fill or a line behind it. `auto` keeps 16 to 9 and fills it. `badgePlace: topStart` is the start corner, where the badge stands `xs` out over both edges of the picture |
| Media Tile | The whole tile is one button and one element for a screen reader, which reads all of the title and then the caption, cut or not. `accessibilityLabel` replaces that; a tile without words needs one. The picture has no label of its own. The pressed tint covers the picture only, in `text`; `sink` works as `overlay`. The focus ring goes round the whole tile, with the picture's corners but no rounder than `sm`, so that it stays clear of the words; without words it has the picture's own shape |
| Status Label | `working` is the accent tone with a pulse |
| Status Label | `gap` and `color` are for `marker: dot`. With `none` the word has the tone's colour, as before |
| Dialog | Its actions in a row align to the end, or fill the width when the dialog is centred. A stack puts the main action first |
| Dialog | `content` is anything under the text: a field, a notice. An action can be disabled, and one is marked `cancels`. One that says `closes: false` does its work and leaves the dialog open, for a caller that closes it once the work is done. `actionsWidth: equal` gives the actions of a row equal parts of it, at every text size: long labels wrap, and the row never becomes a stack. `fill: quiet` is `surfaceQuiet` |
| Dialog | `dismissOutside`, per call, says whether a tap outside and Android's Back close it. Left out, `confirm` closes and `alert` and `destructive` do not. On the web and with a keyboard Escape closes all of them. `firstFocus: none` puts focus on the dialog itself, so that no button is chosen before a person moves; left out, a `destructive` one starts on the safe button |
| Dialog | **Taller than the screen.** With `tooTall: scroll` the text and `content` scroll. When that leaves them less than 2 times `touch`, the title scrolls with them and the actions stay in view. Only when the actions leave less than one `touch` does all of it scroll. `cut` does none of this and lets the dialog end where the screen does. It follows an app that shipped so, and can take the buttons away at large text: a new style never has it |
| Dialog | It fades over `standard` and moves up by `dialog.rise` with it. On its way out it goes down again, or to `dialog.riseOut`. `travel: fade` leaves out the move |
| Dialog | `actionSize` is that of the Buttons in a row. A stack has `regular` ones and a row with a `leadingAction` `compact` ones in any case |
| Snackbar, Dialog | `shadowForm: system` is that of a Floating Action Button |
| Bottom Sheet, Dialog | `leadingAction` is one more action, with a label and an emphasis (`secondary` when it names none), for what stands apart from the answer, such as "Deny" or "Discard". With one, the actions are a Split Row with that component's gaps: the leading action at the start, the `actions` in their order at the end, all of them `compact` and as wide as their content. When they do not fit on one line, `actions` go below, at the end edge. This replaces the full-width stack of a Bottom Sheet and the filled row of a centred Dialog. Without `actions` it stands alone at the start |
| Bottom Sheet, Dialog | In a Dialog whose `actions` setting is `stack`, the leading action is the last Button of the stack, full width like the others: the main action, the other actions, then the leading one. The reading and focus order is what is seen: leading first in a row, last in a stack. It closes the overlay as the other actions do. The actions keep their place at the bottom while the content above them scrolls |
| Bottom Sheet, Modal | **Head.** `headStart` is one Icon Button before the title, `headEnd` one to three Icon Buttons or one Button after it, such as a round close button. They are drawn as the actions of a Top Bar of the style, `actionFill`, `actionSize` and `actionGroup` included, but never glass. The head is then a row at least `touch` tall, under the grabber when there is one. A Bottom Sheet's title stays at the start and wraps between words beside them; when a word of it would break, the title goes on a line of its own under the buttons. A Modal has its leading button in place of `headStart`, and `headEnd` in place of `action`; with both, `headEnd` wins |
| Bottom Sheet, Modal | **Foot.** `foot` is any content that stays in view under the part that scrolls: a row with a choice, a field, a button beside another. It stands above `actions` when there are both, `sm` apart, as wide as the content, with the padding the actions have. It draws no fill or line. A field in it rises with the keyboard, and both stand on it. When head, foot and actions leave the content less than 2 times `touch`, all of it scrolls ("Keyboard focus", 5) |
| Bottom Sheet, Modal | Focus and a screen reader go to the title, `headStart`, `headEnd`, the content, `foot`, `actions`. Focus starts where it did: a close button in the head is not the first stop of a sheet unless the sheet has nothing else. A drag that starts on a button of the head does not move the sheet. `padX` is the side padding of head, content, foot and actions; rows and Edge to Edge inside follow it |
| Bottom Sheet | **Clear of the edges.** `edge: floating` keeps the panel `inset` from both sides and from the bottom of the safe area, round on all four corners by `radius`, with `stroke`, `elevation` and, on glass, the rim all round. Its height is that of `detent`, at most up to `xl` under the status bar. It is at most 12 times `touch` wide and in the middle. The grabber, the drag to close, the scrim, focus and Escape are as before; it slides in from below the screen |
| Bottom Sheet | `edge: aboveBar` is the same panel standing `inset` above the Tab Bar of its Screen Scaffold, which stays in use: the scrim ends at the bar's top edge, or for a `floating` bar leaves the bar and its round button above itself. A tap on an item closes the sheet and goes there. Focus goes round the sheet's controls and then the bar's; a screen reader hears the dialog and the bar and nothing else. Without a Tab Bar, or while the keyboard covers it, it is `floating` |
| Bottom Sheet | **With reduced motion** it does not slide. It fades in and out where it stands, for as long as the slide would take, and the scrim fades as it always does. A platform setting that asks for no animation at all, such as Android's "Remove animations", shows and hides both at once |
| Dialog | **A screen reader's own way out**, such as the escape gesture of VoiceOver, does what the dialog's cancel does and nothing else: it runs that action, the one marked `cancels`, as a tap on it would, so what the app does and logs is the same. While that action is disabled the gesture does nothing. Without such an action it does what a tap outside does, where that closes the dialog. A dialog with neither has to be answered and does not take the gesture |
| Bottom Sheet | **Without a title.** With an empty `title` no heading is drawn, and `accessibilityLabel` names the panel: a sheet has one or the other. When it has no grabber and no head buttons either, there is no head, and the content starts `sm` under the panel's edge. Such a sheet is not dragged shut. The scrim, Escape, the back gesture and a screen reader's own way out close it, as they do every sheet |
| Bottom Sheet | With `foot: clear` a `floating` panel ends where a floating bar at the foot of the page would begin, whether the page has one or not, so the sheets of an app all end at one height. Its greatest height is less by as much. `aboveBar` measures the real bar and does not read it |
| Bottom Sheet | `foot: window` puts a `floating` panel `inset` from the edge of the window and not of the safe area; the room of the home indicator is inside the panel, under what stands last. `footRadius: display` makes the two lower corners concentric with the display's: its corner less `inset`, at least `lg`. Where the system does not tell the corner of the display it counts as 55. `wide: card` stands `wideInset` from every edge from a window of 600 units on, with four equal corners |
| Bottom Sheet | With `foot: window` `half` is half of the window less `inset`, not of its safe area. On Android the window ends there at the top of a navigation bar with buttons. `footRoom: under` keeps only `bottomSheet.under` below what stands last, also where the home indicator then lies on the panel |
| Bottom Sheet | `headGroup: joined` with `actionFill: own` of the Top Bar is the capsule of a Button Group with `join: one`, line and divider included. One of the joined buttons may be a compact Button with a label |
| Bottom Sheet | `compactOf: card` counts the head, `top`, `foot`, `actions` and the room under them too |
| Bottom Sheet | **Stops.** `detent` is where it rests: `content`, `half`, `full`, or `compact`, which is as tall as its content up to `compactMost` and `half` when that is more. With `grows: full` it can also be drawn up to `full`, and stays there until it is drawn down. `onStopChange` hears `low` and `full`. `growLabel` and `shrinkLabel` name what does the same without a drag: an action of the title for a screen reader, and on the web a button that shows while it has focus |
| Bottom Sheet | **Letting go.** `letGo: quarter` closes it when it was drawn a quarter of its height down. `near` goes by speed first: faster than 900 units a second it goes to the next stop, or closes from the lowest. Slower, it closes under six tenths of the lowest stop and else goes to the nearer one. It moves there by `settle`. **On iOS and Android** a drag on the content counts too when the sheet `grows`: upwards the sheet grows before the content scrolls, downwards it shrinks once the content is at its top. The web drags by the head only |
| Bottom Sheet | `top` is content that stays in view under the head, such as a search field. `titleContent` is drawn for the title, which still names the sheet. `titleMaxLines` cuts the title and keeps it beside the buttons. `headGroup: joined` puts two or more buttons at the end of the head in one capsule. `fill: quiet` is `surfaceQuiet`. `travel: slideFade` fades it while it slides |
| Bottom Sheet | **The on-screen keyboard**, `keyboard`: `auto` is as before. `dismiss` puts the keyboard away when the sheet opens and does not move for it. `keep` leaves it up, and the sheet stands on it. `expand` fills the room between the top and the keyboard. On the web the browser decides, and the word does nothing |
| Bottom Sheet | It tells its caller that it was closed when the gesture ends, and goes when the caller takes it away, with the last content it had. Opened again on its way out it turns round where it is |
| Top Bar | `status` is one of Status Label's tones. Its dot, `sm` wide and pulsing for `working`, stands `sm` before the title, and the title draws in the tone's colour as Status Label's dot does: `textMuted` for `neutral`, `accentText` for `working`. A style whose Status Label has `marker: pill` gets the dot, since a title has no pill round it; `marker: none` gets the colour alone. The large title gets both as well; the subtitle does not change |
| Top Bar | A regular title with a `status` takes a second line when it does not fit on one, and is cut short with an ellipsis only after that. The bar grows with it, and the dot stays on the first line. A regular title without a `status` stays on one line, and so does the subtitle of the regular size; each is cut with an ellipsis |
| Top Bar | A `primary` or `secondary` Icon Button at the bar's end stands with its shape on the page's text edge. A `tertiary` or `danger` one has no shape at rest and stands there with its glyph, unless `actionFill: tonal` gives it the circle |
| Top Bar | `below` is one part under the bar's row, on the bar's own fill, such as Chips under a Search Field. It is as wide as the bar, `sm` under the row and `sm` above the bar's bottom edge, starts at the page's `padX`, and stands after the large title when the bar has one. A row that scrolls sideways runs to both edges: the caller puts it in an Edge to Edge with `scroll`, as in the page; the web also does it by itself for Chips, a Button Group and Tabs. It stays while the page scrolls. The reading and focus order is the row, then `below` |
| Top Bar | `topGap` is room over the row, on the bar's own fill, at both sizes and once scrolled. The buttons of a Media Header stand as much lower, so that they do not jump when its bar takes over. A Modal has it with `cover: full`, where its bar is under the status bar too, and not as a `card`; a sheet never. `belowFoot` is the room under `below`: with `none` Tabs end on the bar's bottom edge |
| Top Bar | `searchFill: raised` fills the bar, `below` and the status bar's area with `surfaceRaised` while it has a `search` |
| Top Bar | `actionStroke` lies inside the shape, so sizes stay the same, and only with `actionFill: tonal`: a `ghost` action has no shape to line. It goes round the leading button too, and not round a `primary` action |
| Top Bar | **The look of one action.** An Icon Button in the leading place or among the actions that names a `look` its style defines is drawn as its own `emphasis` and that look say, and not as `actionFill`, `actionStroke`, `actionMaterial` and `actionGroup` do: `tertiary` is bare, `secondary` has its disc, in the colour of its glyph. It keeps `actionSize`, `actionGlyph` and its place on the text edge, and stands outside a joined capsule as a `primary` one does. A look the style does not define changes nothing |
| Top Bar | `actionFill: own` draws each action, and the button before the title, as the Icon Button it is, at its regular size and with its own glyph size: `secondary` unless it says otherwise. `actionSize`, `actionStroke`, `actionGlyph` and `actionGroup` do not count then. With `actionMaterial: glass` they are circles of glass, and that Icon Button is the fallback |
| Top Bar | An action may be a view of the caller's, such as the platform's own paste control. It stands among the others and keeps its look |
| Top Bar | `titleAction` makes the title a button, with a `chevronDown` in `textMuted` after it, `xs` away. The title is still the heading. `titleTarget: words` lets a press reach the words, the mark and `xs` after it; `row` all the room between the buttons. |
| Top Bar | `titleOpen` says that what `titleAction` opens is open now, and the caller changes it. The mark turns by half a turn, over `standard`, and at once with less motion. Where the caller gives it, `true` or `false`, a screen reader hears open or closed, as far as the platform has words for it. Left out, the mark is as with `false` and nothing is said of it: such a title may lead to a page. It counts only with `titleAction` |
| Top Bar | `titleContent` is a view of the caller's in the place of `title`, `subtitle`, both slots, `status` and `titleAction`. It starts where a title starts, or stands in the middle with `titleAlign: center`, and has the title's room. The row is as tall as with a title and grows with the content, also with `rowHeight: fixed`. **It gets the height it asks for,** so one that asks for two lines while it shows one does not move when the second comes. The bar adds no tap, no look of a press, no label and no heading: all of that is the caller's. Buttons beside it keep their labels. `search` wins over it, and `size: large` does not draw it. `samples/topBar.json` has the cases |
| Top Bar | `subtitleLeading` and `subtitleTrailing` are slots before and after the subtitle, in the middle of its line, for a letter, a glyph or a Status Label. What stands between the words and the last one, such as a dot, is part of that slot. Without a `subtitle` the first is not drawn and the second stands alone. `subtitleKeeps` says which is cut last. They take the place of `status` where the state belongs to the subtitle |
| Top Bar | `accessibilityLabel` is one sentence of the caller's, heard in the place of the title, the subtitle and both slots |
| Top Bar | `divider` is for a page that knows better than the scroll position: `shown` draws the `rule`, `hidden` leaves it out and takes no room for it, `style`, the default, is as `rule` and `ruleAlways` say |
| Top Bar | `rowHeight: fixed` and `overflow: cut` follow an app that shipped so. With large text or long words the first cuts into the title's line and the second leaves less of the title, so a new style has neither |
| Top Bar | `subtitlePlace: above` puts the subtitle over the regular title. The title is still read first and is still the heading. `subtitleText` is its role at both sizes; the large title keeps it below. `ruleAbove` draws `rule` on the top edge of the row too, under the status bar, whenever the lower one shows |
| Top Bar | `textGap` stands between the title and the subtitle, at both sizes. `actionGap` is the room between the shapes of two actions that share no capsule, and `leadingGap` the room between what leads and the title; `auto` leaves both as the other readings say. The targets of two actions still meet halfway |
| Top Bar | An action or the leading button may have a `badge`, as Icon Button says. In a joined capsule it stays inside its own cell |
| Tabs | With `look: title` in a style that has it, the tabs are the title of the page: each is still a tab for a screen reader and no heading, and the page has a heading of its own for it, the chosen tab's name, which need not be drawn |
| Top Bar | The leading slot and the actions also take compact Buttons with a label. Such a Button keeps its own emphasis and fill: `actionFill`, `actionStroke` and `actionGroup` are for Icon Buttons only. With `actionFill: tonal` it is `actionSize` tall, so it stands level with the circles. Buttons are `sm` apart and lie on the page's text edge. When they do not all fit, as with large text, the trailing ones wrap to a line of their own |
| Top Bar | When the labelled Buttons and the other buttons of the bar do not fit on one line, Buttons that have a glyph drop their label one at a time until they do: from the end of the reading order, those with `emphasis: primary` last. At the regular size the title counts too: it needs all of its width, or that of its first 12 characters and the ellipsis when that is less (with its status dot), and stays `sm` clear of the buttons, before any Button keeps its label. At the large size it does not count, since the page shows it below the row; the reading on collapsing says when the row shows it. Such a Button shows as an Icon Button that keeps the Button's fill, colours and corners: as wide as it is tall, with its leading glyph, or else its trailing one, at the size the bar's icon buttons have. Its label becomes the accessibility label. A Button without a glyph keeps its label. If the line is still too long and a Button still has its label, the trailing ones wrap as above, and the title keeps that width. When only Icon Buttons and Buttons without their labels are left, all stay on one line and the title takes what is left, cut with an ellipsis. This is measured again when the width or the text size changes |
| Top Bar | The large size collapses to the regular title once scrolled, but only where the page would still be more than `sm` longer than its room after that: collapsing gives the title's height to the page, and one that then fits goes back to its start, unfolds the title and hides its own end. On such a page the large title stays where it is, the bar draws its `rule` as on any scrolled page, and the page scrolls to its end. A title that has collapsed stays so until the page is back at its start. It shows that title only when all of it, or at least its first 12 characters and the ellipsis, fits on one line between the leading slot and the actions, `sm` clear of each. Otherwise it shows neither the title nor its subtitle, the bar keeps its height, and a screen reader still reads both. This is measured again when the width or the text size changes. A title with a `status` always shows, on its two lines, and so does the title of the regular size, which has no other place |
| Top Bar | **Where buttons grow with the text,** the growth gives way before a regular title does. When the title, or its first 12 characters and the ellipsis, does not fit between the leading slot and the actions, the round buttons of the bar and their glyphs go back towards `actionSize`, all alike and as far as the title needs, and never below it. Only then the title is cut. The growth goes before any Button drops its label too, since a word says more than a larger glyph. In `floatingBar` and `floatingTop` a button beside a field does the same before the field gets less than 160 units |
| Top Bar | The large title wraps between words and is never cut. A single word wider than the bar breaks inside, at any letter and without a hyphen; the title does not shrink to avoid it, except for a number |
| Top Bar | `search` is a Search Field in the row, in place of the title, the subtitle and the `status`. It fills the room between the leading slot and the actions, `sm` clear of the nearest button's own shape on each side, and reaches the page's text edge where there is none. Its tone, icon, value, placeholder and state are the Search Field's own, and so is its look: the bar changes nothing about it. The row keeps its height, `controlLg`, with the field in its middle; it grows only when large text makes the field itself taller. At the `large` size the field stands in the row in the same way and there is no large title below, scrolled or not. Reading and focus order is leading, field, actions |
| Top Bar | Beside a `search` the labelled Buttons drop their labels as they do beside a title, with 160 units as the width the field needs. A Button that still has its label then wraps to a line of its own before the field gets less; beside Icon Buttons only, the field takes what is left |
| Floating Dock | Its buttons draw no shadow of their own |
| Floating Dock | `fill: primary` draws words and glyphs in `onPrimary`. `labels: below` puts each label under its glyph; the places are all as wide as the widest needs, or share what room there is; every action is then drawn alike, a `primary` one too, and the dock is always solid. `width: fill` makes it as wide as its place, and in a Screen Scaffold it stands twice the page's `padX` in from the screen |
| Floating Dock | With `labels: below` a label breaks between words only and takes two lines at most. When one of them does not fit so, as with large text on a narrow phone, none is drawn and the glyphs stand alone; a screen reader still hears every label. Measured again when the width or the text size changes |
| Accordion | In the `plain` container the header and body start at the same inset as a List Item, so they line up with list rows |
| Slider | The unfilled track draws in what `trackColor` names, with or without a `stroke`. With `thumbSize: small` a `bar` thumb becomes 14 tall and keeps its width |
| List Item | With `padX: none` on the page or in a plain group, the selected and pressed fill, the focus ring and the selection bar reach `sm` past the content on each side while the content stays on the page's text edge. Inside a card or inset group the content moves in by `sm` instead, and Key Value Rows in that group follow. A plain Accordion header follows the same rule. The clearance applies whenever `padX` is smaller than `sm`. `selectedRadius` rounds rows on the page and in a plain group; rows in a card or inset group keep the group's corners |
| Top Bar | With `actionGroup: joined` (and `actionFill: tonal`) the trailing actions that are not `primary` share one capsule: `actionSize` tall, `full` radius, filled `surfaceSunken`. Each action is a cell `actionSize` wide with its glyph centred; the cells touch, with no gap between them and no padding at the capsule's ends, so two actions make a capsule twice `actionSize` wide. All non-`primary` trailing actions join, in order, even when a `primary` one sits between them. A focus ring is drawn just inside its cell. `actionGlyph` also sizes the glyphs of `ghost` buttons. A pressed or focused action shows its state as a circle inside its own cell. One action alone is a plain circle, a `primary` action stays outside the capsule as its own circle, and the leading button never joins |
| Top Bar | With `actionFill: tonal` a `primary` action keeps its own colour and takes the same circle size, and a `secondary` action becomes a `surfaceSunken` circle like the rest; circles sit on the page margin; the gap between the back circle and the title is `sm` |
| Page Header | From top to bottom, `gap` apart and at the start edge: the eyebrow, the icon with `icon: above`, the title, the subtitle, and `content`, a slot for what belongs to the name, such as a Status Label or Tags. Everything but the title may be left out, and what is left out takes no gap. The title draws in `text`, as `titleText`, or `largeTitleText` at `size: large`; the subtitle in `textMuted`; the eyebrow in `eyebrowColor`, where `accent` is `accentText`. Its parts bring no padding: the page gives it |
| Page Header | With `icon: beside` the icon stands `gap` before the title, centred on the title's first line at every text size. A long title wraps beside the icon and never under it, and is never cut. The subtitle and the content start at the page's edge, under the icon. The icon is `iconSize`, does not grow with the text, and takes `glyphTone`, an Icon tone, `accent` by default |
| Page Header | The title is a heading of the first level for a screen reader. The icon is skipped. The order is eyebrow, title, subtitle, content, with `icon: above` too |
| Search Field | `inverse` has no border at rest. When active it shows the Focus Ring outside the field instead of a focus line, because `focus` can match the inverse fill. Selected text is highlighted with `textInverse` at 30% |
| List Item | A tappable row that holds a button of its own keeps the two apart: pressing the button does not press the row, and pressing the row does not press the button |
| List Item | `titleIcon` is a glyph `xs` after the title, small, in `accentText`, `solid` when it can be. A long title is cut short before it, so it always shows; over 130% text it keeps its room after the words. It takes an accessibility label, read after the title |
| List Item | `textGap` stands between the title and the subtitle. The row grows by it only when the two no longer fit in `minHeight` |
| List Item | `caption` is a few characters that say when or how much, and `captionMark` a glyph before it with an `accessibilityLabel`; the two are one thing for a screen reader, the mark first. `status` is a word or two with a `tone`, and never only a colour: `accent`, `success`, `warning`, `danger`, `neutral`, or `stale` for one that no longer moves. With `captionPlace: end` they stand under each other after the words, the caption on top. With `title` the caption ends the title's line and the status the subtitle's; the title and the subtitle give way, they never do |
| List Item | `status: pill` is the tone at 12% under the word. `neutral` is `text` at `listItem.quietWash`, with the word in `textMuted`, and `stale` at `listItem.staleWash`, with the word in `staleColor`. `text` has no ground |
| List Item | `subtitleRuns` and `detailRuns` are lines of short pieces, each with a `tone`, a `glyph`, or `struck` for what is gone. `color` is for a colour the caller owns. The detail is one line more under the subtitle. `subtitleContent` is a slot in the place of the subtitle, for a line only the app can lay out |
| List Item | `highlight` names the part of the title that a search found, from one character to another, on `accent` at `listItem.highlight`. A range that is not in the title draws nothing. A screen reader hears the title as before. `titleContent` takes Tags after the title. `emphasized` makes the title semibold. `wrap` shows all of the title and the subtitle, and puts what stands beside them at the top |
| List Item | `longPress` asks for more about the row, after `listItem.hold` on iOS and the web and after the system's own time on Android, with the haptic of a long press; the row is then not pressed. A secondary click and the menu key do the same, and a screen reader offers it as an action. The row then grows to `listItem.pop` for a moment, but not where the person wants less motion |
| List Item | `footer` is a slot under the row, `md` above and below it and `lg` at its sides, with a line in `borderSoft` above it, and not part of what is pressed. The line stays `lg` inside both sides, and runs from edge to edge in a card. With `container: card` the card is round both |
| List Item | `container: card` is a row that is a card by itself, in `surfaceQuiet` with a line in `borderSoft`. `selected: inset` is `surface` under the words, `listItem.selectedX` and `selectedY` inside the row, with `selectedRadius`, or the corners of the card. `press: ground` is the same shape at `listItem.pressStrength`, which at 0 leaves only the platform's own sign of a touch, and the row shrinks to `listItem.pressScale` over `quick`. `disabledLook: faint` draws every word in `textFaint`, at `listItem.disabled` of its strength |
| List Item | `selected: none` draws nothing, for a row that says it with a check at its end; it is still heard as selected. `selectedFill: accentSoft` fills `selected: inset` with that colour and leaves the words in theirs. With `disabledLook: faint` the glyph at the start and at the end is `textFaint` as the words are, unless `disabledPart: leading` leaves them their colour. `disabledSubtitle: keep` leaves the subtitle its own |
| List Item | `leadingGap` stands after the leading part, in place of the `md` between all parts |
| List Item | `meta` is one short line under the subtitle, or under the title without one: a time, an age, a place. It is in `subtitleText` and `textMuted`, and is cut short like the subtitle. It is for what must not get lost at the end of a long subtitle; a row that has it reads title, subtitle, `meta`. Over 130% text it is not cut |
| List Item | `leadingSlot` also takes two Icons, `xs` apart. `trailingSlot` also takes a compact Button or an Icon Button, which is a target of its own beside the row |
| List Item | The title is one line and the subtitle one, or two with `lines: three`, each cut with an ellipsis after that, also where there is no space to break at, as in an address. When the person's text size is over 130%, neither is cut and both take the lines they need, as on Media Tile: at that size an ellipsis would hide most of the words, and nothing else on the row says them. What stands beside them then gives way as "No word of a title breaks" says |
| List Item | `titleMaxLines` and `subtitleMaxLines` are for an app whose rows keep their shape at every text size. With either, the title and the subtitle have that many lines at most, one where only the other is given, also over 130% text and with `wrap`, and are cut with an ellipsis after that. Runs, the detail and `meta` have one. What stands beside the words stays there, a Button with a label too. A row that is to show everything and still keep its shape gives a number no text reaches. A screen reader hears all of it |
| List Item | `footerStroke: system` draws the line over `footer` as thick as `separatorStroke: system` of List Group |
| List Item | The word of a `status` is semibold. A caption and a status under each other stand `xs` apart, a `captionMark` `xs` before its caption, and the Tags of `titleContent` `xs` and `xxs` after the title |
| List Item | `disabledPart` says what `listItem.disabled` weakens with `disabledLook: faint`: `words` is everything in the row but not the card it stands on, `leading` what leads the row, with every word at full strength, and `row` the whole with its card and its line. The ground of a disabled `status: pill` is `surface` |
| List Item | `pressPlace: under` keeps the ripple of a row under its words on a platform whose `state.pressPlace` is `over`, in the shape of `press: ground`. `strokePlace: edge` draws the line of a card half outside its edge |
| List Item | `measures: text`, on iOS, lets the room inside a row grow with the text: `textGap`, the least height of `captionPlace: title`, the padding of a status, the `captionMark`, a glyph in a line of runs. The padding above and below the row only shrinks with a smaller text |
| List Item | `role: radio` is for a row that is one of a set where one is chosen: it is heard as such, and whether it is the chosen one |
| List Item | A trailing Button with a label keeps its label on one line, and the text beside it narrows down to 96 units, or, over 130% text, to its longest word when that is more. When the Button would leave it less, the Button moves below the text: `sm` under it, at the text's start edge, with the text taking the full width of its column. The leading content stays centred on the whole row. The reading and focus order does not change: the row, then its Button. Each row decides for itself, again whenever the width or the text size changes. Other trailing content stays at the end of the row, up to 130% text |
| List Item | `leadingSlot` and `trailingSlot` take an Image, an Icon or a Tag. A leading picture is `controlLg` wide with corners capped at `sm` |
| List Item | `leadingSize` is for an Image, a Media Tile without words or an Avatar in the leading place. `regular` is as before. `large` is 64 wide and tall. `wide` is 80 wide and `controlLg` tall, for a picture that is wider than it is high: the Image keeps its `fit`, and with `contain` it has no fill behind it. An Avatar stays round there: `controlLg`, at the start of the 80. Corners are Image's own, capped at `sm`. All rows of one list have the same one, or their words do not line up |
| List Item | `leadingColumn` is the least width of the leading part, so that the words of all rows start at one line though their glyphs and pictures differ. The part stands at the start of it. A wider part keeps its own width. An empty leading place still takes none |
| List Item | `iconContainer: solid` is a disc in `primary` with its glyph in `onPrimary`. `iconRadius` rounds the shape of every container that is not `none`. `leadingGlyph` sizes the glyph with and without a container, and never makes it larger than half of the container and `xs`. `leadingColor` colours it without a container; in one it has the colour of the fill |
| List Item | `trailingAlign` places what stands after the text: `title` puts its middle on the middle of the title's first line, `center` on that of the row, at every number of lines. Below the text ("No word of a title breaks") it does not count. The touch target stays inside the row |
| List Item | `trailingPicture` is the width of an Image in the trailing place, square, with corners capped at `sm` as at the start. `chevronSize` and `chevronColor` are of `trailing: chevron`. A chevron says that the row opens something and nothing a person must read, so it may be `textMuted` beside words in `text` |
| List Item | **`tone`** colours the title: `muted` is `textMuted`, for a row that waits for a value; `accent` is `accentText`; `danger` is `dangerText`. With `toneOf: row` the leading glyph without a tone of its own, a trailing value and the chevron take it as well. The subtitle stays `textMuted`, and an Avatar, a picture, a Badge, a control and a container with a fill keep their colours. The colour repeats what the words say, since a screen reader does not hear it: a `muted` row says that it is empty, by its value or its label, and a `danger` one what it removes |
| List Item | With `toneOf: whole` the subtitle and `meta` take the tone too, for a row that is one offer to act, such as asking for help. The disc of such a row is an Avatar with a look whose `fill` is `link` |
| List Item | A selected row with `selected: tonal` is `onAccentSoft` whatever its tone, and one with `text` has its title in `accentText`; with `bar` and `outline` the tone stays. Disabled is the tone at `disabledOpacity`. On glass every word is `text`, and only the leading glyph of a `danger` row stays `dangerText` |
| Tag, Floating Action Button, Top Bar, Screen Scaffold | A Tag can be icon only, with an accessibility label. An extended Floating Action Button can leave out its glyph. A Top Bar can have no title. A Screen Scaffold takes one round button beside its Tab Bar, floating or docked |
| Screen Scaffold | The floating slot also takes a strip, such as a mini player. It is as wide as the page's content, or as a Mini Player's `inset` says, and `sm` above the bottom bar, and the page can scroll its last part, and whatever has focus, clear of it. For a List Item or a Card that is the whole row or card, not only the button inside it |
| Screen Scaffold | **Floating places.** Beside `floating`, the end corner, there are four, each empty unless filled: `floatingStart` in the start corner, `floatingCenter` in the middle of the bottom edge, `floatingBar`, a row as wide as the page's content at the bottom, and `floatingTop`, the same under the Top Bar. A place draws nothing itself: no fill, line, shadow or fade. What stands in it is a Floating Action Button, an Icon Button, a Floating Dock, Chips, a field, a raised Surface, or several |
| Screen Scaffold | From the bottom edge up: the bottom bar, a Mini Player or other strip, `floatingBar`, then the two corners and the middle on one line, `sm` between each. The lowest is `lg` above the bottom bar, or above the home indicator's area where there is no bar; a strip stays `sm` above it, as before. `floatingTop` is `sm` under the Top Bar, or under the status bar without one. The sides are `padX`. When the corners and the middle do not fit on one line, `sm` apart, the middle one goes on a line of its own above them. A Snackbar stands above them all |
| Screen Scaffold | `floatingBar` and `floatingTop` lay their parts in a row, `sm` apart, in the middle of its height: a field, a `fill` button or a scrolling row takes the room the others leave. When a field would get less than 160 units the labelled Buttons drop their labels, as in a Top Bar. A scrolling row runs to the edges of the row and not of the screen |
| Screen Scaffold | The page scrolls under them, and its last part, and whatever has focus, comes clear of all that stands at the bottom; `floatingTop` is an edge at the top for rule 2 of "Keyboard focus". Between the parts a tap goes to the page. Reading and focus order is the Top Bar, `floatingTop`, the content, `floatingStart`, `floatingCenter`, `floating`, `floatingBar`, the bottom bar |
| Screen Scaffold | A `floatingBar` or `floatingTop` that holds a field acts on what is being typed: the bar rises and stands `sm` above the keyboard. Without a field the keyboard covers it, as it covers the other places |
| Screen Scaffold | `floatingEdge: attached` is for a Floating Action Button in a corner place: it touches the side of the screen, with square corners there and its own ones at the other side, and all of it stays on the screen. `inset` keeps `padX`. The middle and the two rows ignore it |
| Screen Scaffold | **Over the page.** The page never reads through what stands straight in a place, `floating` included: a part whose fill is see-through has it laid over `bg`, as a ground has, and a field, a Chip or a `secondary` button that has no fill, such as an `outline` or an `underlined` one, is filled with `bg`. A part that is glass keeps its glass. A `tertiary` button stays bare, so it stands in a raised Surface, a Toolbar or a Floating Dock there, and not straight in the place |
| Screen Scaffold | **On glass.** The parts are glass or not by their own `material`: a place adds none, and a field there is solid. Neighbours that are glass are one group |
| Screen Scaffold | A `look` that changes `padX` moves everything that stands on the page's edge with it: the Top Bar's row, Edge to Edge, the floating places. A Tab Bar and a Mini Player keep their own `inset` |
| Screen Scaffold | **The on-screen keyboard.** What moves between places or starts something new stays where it is, and the keyboard covers it: the Tab Bar, a Navigation Rail, the round button beside a floating bar and all that stands in the scaffold's `floating` slot, which is a strip such as a Mini Player (a slot of its own, `strip`, in the apps), a Floating Action Button or any other button. What acts on what is being typed rises with the keyboard: a Toolbar and an overlay's actions stand on top of it, and the page's room ends there, so the scaffold's `foot` moves up too. It is still content and scrolls with it. A Snackbar moves above the keyboard, and above what stands on it, because it reports on what was just done and must be seen. For rule 2 of "Keyboard focus" the keyboard lies over the scroll area like any other bar, together with what stands on it, so the field being typed in comes clear of both. What is covered takes no focus until the keyboard goes (rule 7). The web's phone frame has no on-screen keyboard and does nothing here |
| Screen Scaffold | `placement` says where content stands that is shorter than the page. The page's room is what is left inside its own padding, between the bars and clear of a floating Tab Bar. `top` starts at its top. `center` puts the content in its middle. `spread` keeps the content at its top and puts `foot` against its bottom edge, at least `lg` under the content. Content that is taller than the room starts at the top and scrolls in all three, with `foot` `lg` after it at the very end. On a page without a bottom bar `foot` ends `xl` above the bottom of the screen, or at the top of the area the system keeps there, such as that of the home indicator, when that is taller: the larger of the two, never both together. This is measured again when the content, the window or the text size changes |
| Screen Scaffold | `foot` is the last part of the content, not a bar: it scrolls with the page and comes last in the reading order. With `top` and `center` it simply follows the content. When it is empty, or its notice was dismissed, it takes no room and no gap |
| Mini Player | From start to end: the picture, the words, the actions. The strip is a shape of its own with `fill`, `radius`, `stroke` and `elevation`, as wide as its place; the Screen Scaffold keeps it `inset` from the sides of the screen. The picture is square, `pictureSize` wide, `padding` in from the start and cropped as `cover` does. The last action ends `padding` before the end. `gap` stands before and after the words. The title draws in the fill's content colour and the subtitle in `textMuted` (on `inverse`, the content colour at 0.7 opacity), one right under the other |
| Mini Player | The strip is as tall as its picture plus `padding` above and below, at every text size up to 200%. Each label is one line, cut with an ellipsis. The labels keep at least 96 units of width: when the actions would leave less, actions are dropped from the end of the reading order, except the last one, which always stays. So of Devices, Add and Play, Add goes first and then Devices. Focus on an action that is dropped moves to the last one. The labels may reach into the padding above and below, as the actions do. When the two lines together are taller than the strip, the subtitle is not drawn, the title stands in the middle, and a screen reader still reads both. This is measured again when the width or the text size changes |
| Mini Player | `actions` are one to three Icon Buttons, `tertiary` with a medium glyph, each with its `glyph`, `glyphFill` and label. Each is `actionSize` square whatever the style's own Icon Button sizes are, and they touch. Their targets are `touch` tall and meet where the actions meet |
| Mini Player | An action with `tone: accent` draws its glyph in `accentText`: one that is on, such as Saved. The glyph has a shape of its own for that too, and its label says it. On a `tint` the glyph is held to 3 : 1, which may let more of `bg` through. On `inverse` and on glass, where nothing vouches for the colour, it is drawn like the others |
| Mini Player | With a `tint` ("A tint from a picture") that is its fill in place of `fill`, and it is never glass. The title is `text`, the subtitle `text` at 80% |
| Mini Player | `progress` is a fraction from 0 to 1; without it no bar is drawn and nothing else moves. The bar is a Progress Bar with the style's `radius` and `trackColor`, over the strip's bottom edge, or its top one. With `bottom` and `top` the strip's corners cut it off and its own ends are square. It takes no taps, so an action under it still works |
| Mini Player | A screen reader skips the picture and reads the strip, the actions and then the progress, whose label is the title. The strip is one element, a button, that reads the title and then the subtitle, cut or hidden or not. `accessibilityLabel` replaces both, so it has to say what is playing too: "Now playing, Night Ferry, Low Tide Club" and not "Now playing" |
| Mini Player | The strip is pressable as a whole: a tap anywhere on it outside its actions' targets, on the picture, the words, the padding or the progress too, presses it. It shows the style's own press over the whole strip: the tint lies on the fill, under the picture, the words and the actions, and with `scale` and `sink` everything in the strip moves with it. The actions are targets of their own: pressing one does not press the strip, and pressing the strip does not press them. Keyboard focus goes to the strip first, with the ring round its whole shape, and then to each action that is shown |
| Select | Its `chip` shape reads Chips' settings, so it takes the `ghost` and `neutral` fills too |
| Toolbar | At the bottom, one that holds a Button Group or a `fill` Floating Action Button has `screen` padding at its sides and `sm` above and below, so its ends line up with the page. Items beside a `fill` button are `sm` apart |
| Empty State | `secondaryAction` stands `sm` under the action, a `secondary` Button unless its slot is used. `actionWidth: fill` makes both as wide as the block. `glyph: none` draws none, and nothing in its place |
| Empty State | `iconSize` is the glyph without an `iconContainer`. `iconGap`, `bodyGap` and `actionGap` are the room under the glyph, between title and body, and above the first action. `bodyWidth: fill` lets the body be as wide as the block |
| Toolbar, Empty State | The inline toolbar and the empty state's icon box use Surface's radius |
| Modal | `cover: full` covers the whole screen, the status bar's area too. `cover: card` starts under the status bar, rounds its two top corners by `radius`, and lets the page show above it, dimmed by the scrim. It has no handle and is not dragged. On a wide screen the content and a `card` are at most 14 times `touch` wide, centred |
| Modal | Its bar is a Top Bar of the regular size with no fill, and `titleAlign` takes the place of the Top Bar's own setting. The leading button is `close` or `back`; both close the Modal. `action` is one compact Button or one Icon Button at the bar's end. `actions` stand at the foot as in a Bottom Sheet, full width in a stack, and stay there while the content scrolls between bar and foot. A form uses one of the two, not both. At 320 wide and 200% text the bar follows the Top Bar's readings and the content scrolls |
| Modal | It slides up from the bottom edge over `slow` and down again when it closes; the scrim fades over `standard`. With reduced motion both are there at once. Focus goes to the first field of the content, or to the leading button when there is none, and returns to what opened it. Escape, the system's back and the leading button close it. A tap on the page above a `card` does not, since a form could be lost. A screen reader hears a dialog named by the title, and nothing under it. The keyboard on screen shortens the content and lifts the foot |
| Modal | `kind: centered` is a card in the middle for something short to read, over the scrim of a Dialog. It has that one's `elevation`, `shadowForm`, shadow, `dialog.scrim` and `travel`, and moves by `modal.enter` and `modal.leave`. Its close button is a `secondary` Icon Button. It has no bar, no title and no actions of its own: only `content` and a close button in its upper corner. `accessibilityLabel`, or else the title, names it. A tap outside closes it, unless `dismissOutside` says no |
| Popover | It is `raised`, as wide as its content up to 7 times `touch`, and never nearer to the side of the screen than `screen`. It stands `xs` from the element that opened it, or `md` with an `arrow`. `align` lines up its start, middle or end with the same part of that element, in the reading direction. When it does not fit on its `edge` it goes to the other one; when it fits on neither it takes the side with more room and its content scrolls. The arrow is a square of `md` turned by 45 degrees, its middle on the panel's edge nearest the element, so half of it shows. It points at the middle of the element, or as near to it as the panel's rounded corners allow, carries the panel's fill and, on its two outer sides, the panel's line. It shows in every style that sets `arrow: true`, on both edges |
| Popover | There is no scrim. It fades over `quick`, or appears at once with reduced motion. Focus goes to the first control in it, or to the panel when it has none, stays inside, and returns to the opener. When that control is out of sight until the content is scrolled, focus goes to the content first, at its top. Escape, a tap outside, a scroll of the page and the system's back close it; that tap does nothing else. A screen reader hears a dialog named by its label. It is for something short to read or change: a hint of a few words is a Tooltip, a list of actions is a Menu |
| Context Menu | It is a Menu, drawn with Menu's settings unless the style gives it its own, that belongs to one thing on the page, `target`, such as a List Item, a Card or a Media Tile. It stands `xs` under the thing, lined up with its start edge, or over it when there is no room below; when neither has room it takes the larger side and scrolls. It never opens at the finger, since a finger covers what it points at. With `at: pointer` a secondary click opens it with its start corner at the pointer, wholly in the window; a long press and a key open it under the thing all the same. With `lift: raised` the scrim dims the page and the thing is drawn over it where it stands, on a `raised` fill with the menu's radius and elevation. With `lift: none` there is no scrim and the thing keeps its pressed tint while the menu is open, and nothing else of the press: it stands in its own size and place |
| Menu, Context Menu | An item may have a `subtitle` under its label, a `shortcut`, which is the typed way to the same and is drawn in the mono family and not heard, or a `count` with words for it, and an `id`. Heard are the label, the count and the subtitle, or `accessibilityLabel` in the place of all three |
| Menu, Context Menu | A section may have a `heading`, in `headingText` and `textMuted`, and it is heard as one, in the case the caller wrote. `divider: false` leaves out the line before the section |
| Menu, Context Menu | A heading has `md` above it, or `sm` where it is the first thing or stands after a line, and `xs` under it. A `count` is `textMuted` whatever `subtitleColor` says, and on a disabled item with `disabledLook: faint` it is as faint as the label |
| Menu, Context Menu | **The most.** With `tallest: share` both grow to a share of the window's whole height, what the system covers with it: `menu.tallestShare`, 0.6 where a style gives none. The menu's own line counts in it. With `tallest: room` the share does not count |
| Menu, Context Menu | **The room.** With either word neither is taller than its side has room for, less `menu.endInset`. It opens on its own side where it fits, else on the other where it fits, else on the one with more room, its own where both have as much, and what does not fit scrolls inside it. It never lies over what it belongs to. A menu is never lower than one item, also where that leaves the room. A Context Menu at the pointer belongs to no side: it is moved into the window. `samples/menu.json` has the cases |
| Menu, Context Menu | `noRoom: stay` is about `below` and `beside`: such a menu keeps its side and scrolls. `above` and `belowEnd` take the other side in any case |
| Menu, Context Menu | `separatorStroke: system` is that of List Group, for the line between two sections |
| Menu, Context Menu | `strokePlace: over` draws the line over the edge of the items, so it takes no room of the width. `itemRadius` rounds what a pointer and the keyboard draw on an item. With `press: none` an item has no tint for focus either: the focus ring says it |
| Menu, Context Menu | `labelCut: end` keeps a label on one line and a subtitle on two, within `menu.labelWidth` where the style has one. `width: content` never narrows the menu, so a long label can leave the window: it follows an app that shipped so, and a new style does not have it |
| Menu, Context Menu | `runs` says when an item does its work. `auto` is as each platform has it: iOS and Android do the work and then close the menu, the web closes it first. `afterClose` closes the menu first on every platform, so that a page or a sheet the item opens is not under it. `beforeClose` does the work first on every platform. OpenCode follows its app: `afterClose` on Android, `beforeClose` on iOS |
| Menu, Context Menu | `dangerColor: danger` draws a destructive item in the colour of a red fill. "Contrast" holds it as words. On glass it is `text` like every other word there |
| Menu | `placement` is where it opens, from what opened it. `below`, the default, and `above` line up at the start, `belowEnd` at the end. `barEnd` is for a menu of a whole Top Bar: under it, `menu.barInset` in from its end. `beside` stands before it, the tops in one line, for a column of buttons at the end of the window. Without room it takes the other side |
| Context Menu | A press of 500 ms opens it, with the platform's own long-press feedback. Moving more than 10 units before that cancels it, so a scroll or a swipe never opens it, and letting go afterwards is not a tap. A secondary click opens it at once. The menu fades over `quick`, at once with reduced motion. Focus goes to the first action and returns to the thing. A tap outside, Escape and the system's back close it |
| Context Menu | `opens: secondary`, per call, is for a thing whose long press does something else already and whose actions a screen reader has already: only a secondary click opens the menu, and the library adds no long press, key, haptic or action. `held: none` leaves the thing at rest while its menu is open |
| Context Menu | **Without the gesture:** on a keyboard, Shift+F10 or the menu key on the focused thing opens it. For a screen reader every action of the menu is a custom action of the thing itself (`accessibilityActions`, `customActions`), so none of them needs the menu; the thing also says that it has one. The menu must not be the only way to an action: a page behind the thing, or a visible button, offers the same ones |
| Breadcrumbs | One line, at least `controlSm` tall. `gap` stands on both sides of each separator, which draws in `textSubtle`; a `chevron` turns round in right-to-left. Every place but the last is a button in `color`, with a target of `touch`; the last is where the person is, in `text`, and is not tappable |
| Breadcrumbs | When the line does not fit, all the places between the first and the last give way to one `more` button, which opens them as a Menu under it, in order. When that does not fit either, the first place is cut at 45% of the width and then the last one takes what is left, each with an ellipsis. It never wraps and never scrolls. This is measured again when the width or the text size changes; focus on a place that goes into the menu moves to the `more` button. The state `collapsed` draws the short form at any width |
| Breadcrumbs | A screen reader hears a navigation group with its label, then the places in order, the last as the current page. The separators are skipped. The `more` button has a label of its own, such as "Show the places between", and its menu takes focus, arrow keys and Escape as a Menu does |
| Input Chips | The field is a Text Input: it reads Text Input's settings, and so do its error, focus and disabled looks. Only the chips read this component's settings, with Chips as the parent; there an inherited `ghost` counts as `tonal`, since a chip that can be removed needs a shape. A style whose fields are `filled` has to choose a `fill` that shows on them. One line of chips is as tall as a Text Input. Chips and the text being typed share the lines and wrap, `xs` between lines; the text moves to a new line when less than 2.5 times `touch` is left. A name longer than the field is cut with an ellipsis |
| Input Chips | Return, a comma, or leaving the field makes a chip of what was typed, without the spaces round it. Pasted text with commas makes several. A name that is there already, in any case, adds nothing. The close button of a chip removes it and is `touch` tall and as wide as the chip allows; the chip itself does nothing. Nothing animates |
| Input Chips | On a keyboard, Backspace or the arrow towards the start, in an empty field or with the cursor at its beginning, chooses the last chip and removes nothing yet. Backspace or Delete then removes the chosen chip and chooses the one after it, or goes back to the field when it was the last. The arrows move the choice between chips, and past the last one back to the field. Typing a character goes back to the field and enters it there. On the web the choice is keyboard focus on the chip's close button, with the focus ring. iOS and Android leave the cursor in the field, so that the keyboard on screen stays, and draw the chosen chip with the focus ring. A screen reader reads the chips as a list named by the field's label, each with a button "Remove" and the name, and then the field |
| Code Input | It is one text field for the system, with the cells drawn in place of it, so a pasted code, a code offered by the keyboard from a message (`oneTimeCode`, `SmsRetriever` autofill) and a password manager all fill it at once. Digits only: anything else is left out. The digit that is typed next always goes at the end, wherever the tap was, and Backspace takes the last one |
| Code Input | The cells share the width, `gap` apart, each at most 1.2 times `height` wide, and stand at the start when there is room left, which is the right in right-to-left. `split: middle` adds `md` half way. They get narrower at 320, never wrap, and grow taller with the text; the gap stays. `field`, `radius`, `stroke` and `focusStroke` mean what they do on Text Input, one cell being one field. While it has focus the cell that takes the next digit has the focus line and a caret (still with reduced motion), and the last one once all are filled. `secure` draws dots. The digits, and the cells with them, run left to right in every language |
| Code Input | In `error` every cell has the danger line, the digits stay, and the first change clears it. It tells its caller once when a person fills the last cell; what happens then is the caller's. A screen reader hears one field with its label, its value and its error, and not the cells |
| Code Input | `field: dots` draws no cells and no digits: discs `iconSm` wide, `gap` apart in the middle of the width, an empty ring until its digit is typed and then filled in `dotColor`. In `error` they are in `danger`. It shows how many digits there are and never which, so it is for a PIN. A dot has no cell, ground or caret. The ring of an empty one is in `borderControl` and a filled one in `dotColor`, each held at 3 : 1 as a mark. Everything else is as with cells: one field, paste, a code offered by the keyboard, and what a screen reader hears |
| Picker | It is one choice, shown in place; a Select is the same choice behind a button, and a Radio Group is for a few short words. `list` draws an option per row, at least `rowHeight` tall with `padY` above and below: a leading slot, the label in `titleText`, a `detail` in `caption` and `textMuted` under it, and the mark. `selection: check` puts a check mark in `accentText` at the end and keeps its room when it is not there; `fill` fills the row with `accentSoft`; `outline` draws a `thick` line in `accentText` round it. Text wraps between words. When the longest word of the label or the detail does not fit beside the leading slot and the mark, the leading slot moves above the text, `sm` over it at the text's start edge, and the mark stays beside the text. Only a word longer than that whole line breaks inside. `sections` have a Section Header each and are `lg` apart |
| Picker | With `container: plain` the content is on the page's text edge and the fill, the pressed tint and the focus ring reach `sm` past it, with `radius`. With `card` each section is one `surface` with `radius`, List Group's stroke, and `lg` of padding at the sides. The whole row is the target. No option has to be chosen at first. For keyboard and screen reader the list is a radio group: one stop, the arrows move and choose, and each option reads its label, its detail and whether it is chosen. The leading slot is decoration |
| Picker | `wheel` shows five rows, each as tall as a line of text plus `sm` and at least `touch`, that fade out above and below. The middle one is the choice, on a band with `radius`: `surfaceSunken`, or `accentSoft` or the outline as `selection` says. The choice draws in `text`, the others in `textMuted`, on one line each. It comes to rest on a row, a tap on a row brings it to the middle, and an option that cannot be chosen is passed over. With reduced motion a chosen row is in place at once. `container`, `separator` and `padY` do not apply. iOS and Android draw this themselves and do not use the system's wheel, which takes no style |
| Picker | **Less room.** The room is the visible height of the nearest container round the wheel that scrolls up and down, such as the body of a sheet or a dialog. The bar and the actions of a sheet are outside its body and do not count; what stands beside the wheel in the body takes nothing off. Only when nothing round the wheel scrolls but the page itself is it the height of the window. In a short sheet on a tall screen it is therefore the sheet's body that counts. A container that is only as tall as its content is measured with five rows in it. When five rows do not fit in that room, the wheel shows three. When three do not fit either, it is no wheel any more: all options stand under each other with the selected one on the band's fill, and what they stand in scrolls. The keys stay the same and keep the choice in view. Wheels side by side, as in Date and Time Picker, go down to one row instead |
| Picker | The wheel is one stop. Up and Down choose the next option, Page Up and Page Down go three further, Home and End to the ends, and typed letters to the option that starts with them. A key puts the choice in place at once; a tap on a row turns the wheel to it. Where the system keeps Up and Down for moving the focus, as Full Keyboard Access on iOS does, Page Up and Page Down go one option at a time instead, so that every option can be reached. For a screen reader it is one adjustable element that reads its label and its choice; swiping up or down changes it |
| Swipe Actions | The actions lie under the row, which slides off them; they do not move. Each is as wide as its content needs, at least 1.5 times `touch`, and as tall as the row. The outermost is at the row's outer edge. `neutral` is `surfaceSunken`; the other tones take `fill`. `radius` rounds the outer corners of the actions and, while it is open, the row's own corners on that side; the action next to the row reaches under them. With `label: below` or `beside` the label is drawn; when the actions of one side would take more than 70% of the row, all of that side drop to their glyphs. `hidden` draws glyphs only. The row keeps the fill of what it stands on, so the actions never show through |
| Swipe Actions | A swipe has to move 10 units, or the platform's own drag threshold ("Where a drag begins" above), and more sideways than up or down, before it takes the row; until then the page can scroll. A drag that starts on the revealed actions is the row's too: it moves the row, towards closed or further open, and is never handed to what is round it. A tap on an action is still the action's. Letting go past half of the actions' width, or after a swipe that averaged more than 500 units a second, opens the row, otherwise it goes back. A drag that goes through closed to the other side counts towards that side. A row without actions on a side resists there. With `fullSwipe`, past 60% of the row the outermost action takes all the room, and letting go does it. `leading` is at the start in both reading directions. One row of a list is open at a time; a tap on the open row, a press anywhere else and a scroll close it, and none of them does anything more. An action closes the row. The row moves over `standard`, at once for a key and with reduced motion |
| Swipe Actions | An action without a glyph shows its label whatever `label` says, on one line, cut with an ellipsis when it does not fit. `accessibilityLabel` is what a screen reader calls the action, for a label that does not say what it acts on |
| Swipe Actions | `open` is the caller's: the edge that is open, or none. When the person opens or closes the row the caller hears of it, and a row that is drawn again while it is open comes back open without moving |
| Swipe Actions | `shape: card` is a button of its own under the row: `swipeActions.actionGap` before it, after it and between two, `actionInset` above and below, corners of `actionRadius`, and at least `actionWidth` wide. The row opens by all of that. `reveal` says how it comes while the row moves: `under` it lies there, with `fade` it is as strong as the part of its way the row has gone, with `grow` it is as wide as the room there is. With reduced motion it is there at once |
| Swipe Actions | `letGo: projected` opens the row when it has gone past half of the actions' room, or would have come to rest past `swipeActions.flingAt` of it by the platform's own way of slowing down. The web has `speed` |
| Swipe Actions | `labelFit: shrink` keeps an action with `shape: card` `actionWidth` wide: a longer label shrinks to three quarters of its size and is then cut. `staysOpen`, per call, leaves the row open when an action has run, for a caller that closes it |
| Swipe Actions | **What lies over a screen and is no part of it**, such as an app's own tool or debug controls, is not the screen: a press on it works at once and leaves the row open. On iOS the app marks it with `dsAboveScreen()`, and with `isFirstStop` keyboard focus begins there. On Android the app gives it a window of its own. On the web it is what stands outside the outermost box in the style. A sheet, a menu or a bar of the screen is part of it |
| Swipe Actions | **Without the gesture:** on a keyboard the actions stand next to their row in the focus order: after it, first `leading`, then `trailing`, or, where the system orders focus by position as Full Keyboard Access on iOS does, `leading` before the row and `trailing` after it. The actions of a closed row are not in the focus order: the key that moves focus on from the row opens the row on the side of the next action and goes to it. Return does the action and Escape closes the row; both put focus back on the row, so a second Return is the row's own. Moving on closes it too. The focus ring of the action next to the row goes round the part of it that shows. For a screen reader every action is a custom action of the row, by its label. An action that destroys something offers Undo or asks first, since a long swipe is easy to do by mistake |
| Pull to Refresh | It works on the page's own scroll area and only from its top. The content follows the finger less the further it goes and never more than 120 units. At 72 units it is `armed`, with a light tap of feedback, and letting go there starts the work; letting go earlier puts it back. While it works, `push` holds the content `row` further down with the indicator in the gap, and `over` leaves the content and lets a `raised` disc, `controlMd` wide, stand over it, `row` down from the top. The indicator fades and grows in with the pull: `spinner` is the style's Spinner, still until the work starts; `arrow` is a `chevronDown` that turns over when `armed` and gives way to the Spinner. It goes back over `standard`, at once with reduced motion, where the Spinner still turns |
| Pull to Refresh | **Without the gesture:** a compact secondary Button "Refresh" stands before the content in the focus order. It is not drawn, takes no room and shows, over the top of the content, only while it has keyboard focus. Behind it lies its own shape in `bg`, so that a style whose secondary Button has no fill, or a see-through one, can still be read over the content. For a screen reader it is there as a button; on iOS and Android a custom action "Refresh" on the scroll area does the same. The start of the work is announced with its label; the caller says what came of it. Android and iOS may use the system's own gesture (`PullToRefreshBox`, `refreshable`) when the indicator can be the style's |
| Status Stack | It holds Inline Notices and puts them in order: `danger`, `warning`, `info`, `success`, `neutral`, and those of one tone as they came. `radius`, `fill`, `stroke` and `accent` come from Inline Notice unless the style sets them here. Collapsed, `list` shows the first `visible` ones, `gap` apart, and `pile` shows one, with the lower edges of the next two under it, each `sm` tall and narrower by the radius or `md` on each side, in their own tone. A tertiary compact Button under them says how many more there are and shows them all, then "Show less"; it stands on the page's text edge under a `list` and in the middle under a `pile`. Without more there is no button |
| Status Stack | Dismissing a notice lets the next one take its place, and focus goes to that one's close button, or to the one before after the last, or to the Button. When the last is gone the stack takes no room, and focus goes on as "Keyboard focus" says. A new notice goes to its place in the order and is announced: at once for `danger`, politely for the others. A screen reader hears a list with its label; the edges of a `pile` are skipped, and the Button says whether the stack is open. Showing and hiding does not animate |
| Image Viewer | It covers the whole screen, the status bar's area too, with `bg`. `mode: dark` draws all of it, bars and glyphs too, in the theme's dark colours in light mode as well; `theme` follows the mode. A picture is shown whole, as `contain` does, without the Image's radius and stroke. The bars lie over it on `bg` at 72%: a Top Bar without a title, with `close`, then the zoom button and the caller's `actions`; at the foot the caption, centred, scrolling after five lines, and under it the `position`, as "2 / 6", which reads left to right in every language, or as a Page Indicator. One picture has no position |
| Image Viewer | A swipe turns one page, following the reading direction. Two fingers zoom from 1 to 4 times about the point between them; a double tap zooms to 2.5 times there, and back. A zoomed picture is dragged with one finger until its own edge, not that of the empty room round it, meets the edge of the screen. In a direction in which it is still smaller than the screen it stays in the middle. It does not turn the page. The same limits hold for the arrow keys and for zooming about a point. Turning resets the zoom. A tap shows or hides the bars. Dragging a whole picture down by more than a quarter of the screen closes it. It fades over `standard` and turns with a slide; with a key it turns at once, with reduced motion both happen at once, and pictures still follow the finger |
| Image Viewer | **Without the gestures:** the zoom button (`zoomIn`, and `zoomOut` once zoomed) is always there. On a keyboard the arrows turn the pages, or move a zoomed picture by a quarter of the screen, Home and End go to the ends, + zooms in, - and 0 zoom out, and Escape closes. For a pointer that hovers, `Previous` and `Next` buttons show at the sides. Focus goes to `close`, shows hidden bars, stays inside and returns to the opener. A screen reader hears a dialog with its title; the picture is one adjustable element that reads its label and "2 of 6", and swiping up or down turns the page. The other pages are not reachable |
| Banner | Its message breaks between words only. Beside a Button it narrows to its longest word, or to 96 units when that is more; when the two do not fit, the Button goes on a line below the words, at their start edge, `sm` under them, as on List Item. The icon stays at the middle of the whole |
| Segmented Control | A label breaks between words only. Segments are equally wide. When a label does not fit, first the padding at the sides of every segment gives way, from `md` to `xs`; then each segment is at least as wide as its own longest word; and when even that is wider than the line, the segments stand under each other in one column, each at least `touch` tall and as wide as the control, with the same track and indicator. In a column the outer radius is at most half of `height`. It is measured again when the width or the text size changes. The arrow keys work the same in both |
| Progress Ring | `kind: indeterminate` is an arc of 28% that turns once in 1.1 seconds, for a wait without a known length in a place where a ring will show one. With reduced motion it stands still. `complete` is the same in both kinds |
| Progress Ring | `diameter`, in units, takes the place of `size` and shows no words, as `small` does. `decorative` is for a ring beside words that say the same: it shows no words and a screen reader skips it. `tone` is the colour of the ring |
| Progress Ring | It fills clockwise from the top on every platform, also from right to left. On iOS the caller can pass `start: bottom`, and it fills clockwise from the bottom; and a `diameter` of `.infinity` is a ring as large as its place. Both are parameters of the iOS view and no settings |
| Progress Ring | The percentage stays on one line and clear of the ring. The dial keeps its size while the text has room, and grows with it otherwise: it is at least as wide as the text, plus the stroke and `xs` at each side |
| Navigation Rail | It stands at the start edge of a Screen Scaffold, in its `side` slot, from top to bottom, and pads itself by the insets of the status bar and the home indicator. From the top: `header`, the items, `footer`. The items scroll when they do not fit; header and footer stay. It has three to seven items while `compact`; a longer list wants `expanded` |
| Navigation Rail | `compact` is 80 units wide and draws the label (`labelSmall`, at most two lines, then an ellipsis) under the glyph. The rail does not get wider for a word: one that is wider than its item goes on inside the word on the second line. On iOS the label of a compact rail stops growing at the second accessibility size, since the rail stops widening at 128. `expanded` is 280 wide and draws rows: glyph, label, badge at the end; the label wraps between words and the row grows. Both widths grow with the text size, to at most 128 and 360. An expanded item is `md` in from the sides, a compact one `xs`. A compact item has its badge on the glyph's corner as on Tab Bar, but never above its own item: the glyph moves down to make room for a taller badge. A badge more than 1.5 times as tall as the glyph, as with large text, covers none of it and stands `xxs` past its end, as far as the item has room |
| Navigation Rail | `pill` and `block` fill the whole item in both widths with the colours Tab Bar has for them, in `radius`; a compact item's radius is never more than `lg`. `bar` stands on the rail's outer edge, `xs` wide and 60% of the item's height, in the selected colour or, with `barColor: accent`, in `accentText`. The press and the focus ring have the item's shape, the ring inside it |
| Navigation Rail | `toggle` adds an Icon Button `sidebar` at the end of the footer that switches the two widths. The width animates over `standard`, and changes at once with reduced motion. Its label says what it will do, and a screen reader hears whether it is expanded. In a `medium` window an `expanded` rail draws `compact` and has no toggle; what the person chose comes back with the room |
| Navigation Rail | A screen reader hears a navigation group, then the header, each item with its badge ("Stats, 3 new") and which one is the current page, then the footer, and after that the page. On a keyboard every item is a stop, Return and Space choose it. In right-to-left the rail stands at the right and the `sidebar` glyph turns round. A tap on the current item does nothing |
| Navigation Drawer | It is always modal. The sidebar that stays open on a wide window is a Navigation Rail, `expanded`: two components for one drawing would drift apart. The drawer is for the places that do not fit on a Tab Bar or a compact Rail, and opens from a `menu` button. The panel is `raised`, stands at the start edge from top to bottom, and is 320 units wide but always leaves `touch` of the page to see; `radius` rounds the two corners away from the edge |
| Navigation Drawer | Its items are those of an `expanded` Rail and read the Rail's settings. Sections are `lg` apart, each may have a title (`labelSmall`, muted). `header` and `footer` stay in place while the sections scroll. When they leave the sections less than 2 times `touch`, as with large text in a low window, all of the panel scrolls, as "Keyboard focus" says for every overlay |
| Navigation Drawer | It slides in from the start edge over `slow` while the scrim fades over `standard`, and out again; with reduced motion both are there at once. A drag towards the start edge that moves 10 units, or the platform's own drag threshold, and more sideways than up or down, takes the panel along; let go past a quarter of its width and it closes, otherwise it goes back. There is no swipe from the screen's edge that opens it, because the system uses that for back |
| Navigation Drawer | **Without the gesture:** Escape, the system's back, a tap on the scrim, and a choice close it. Focus goes to the current item, or the first one, stays inside, and returns to what opened it. A screen reader hears a dialog with the drawer's label, the sections by their titles, and nothing under it. A choice, also of the current item, closes it first and then goes there |
| Split Pane | `primary` is a list, `secondary` what is chosen in it. Each pane scrolls on its own and has its own Top Bar, usually a Screen Scaffold each. The first is 360 units wide until the person changes it, never under 280, and never so wide that the second gets under 320; a style can say other numbers (`splitPane.least`, `most`, `leastSecond`). What the person chose is kept in units: a wider window gives its room to the second pane, a narrower one takes from the first only when it must, and gives it back |
| Split Pane | A drag on the divider starts up to `md` to either side of the line, or on the `handle`, a bar `xs` wide and `controlSm` tall with a target of `touch`. The panes follow the finger without animation. While it is dragged or has keyboard focus the line is `thick` in `activeColor`, drawn over the panes so nothing moves. Let the first pane under half of its least width and it closes (`collapsed`) over `standard`; its handle, drawn also when `handle` is `none`, stays `xs` in from the edge, and a tap on it or a drag brings the pane back at its last width |
| Split Pane | **Without the gesture:** the divider is a stop between the two panes. The left and right arrows move it 24 units the way they point, in either reading direction; Page Up and Page Down make the first pane 96 wider or narrower; Home and End go to its least and most; Return or Space closes and opens it. A screen reader hears an adjustable divider with its label ("Width of the list") and the first pane's share of the width ("36 percent", or "Closed"); adjusting moves it 96 units (`accessibilityAdjustableAction`, `setProgress`), and activating it closes or opens the pane. A closed pane is out of the focus order, and focus that was in it goes to the divider. When the divider itself goes, because the window got too narrow for two panes, focus goes to the chosen row, or to the first control of the pane that shows when that is not the list |
| Split Pane | When there is no room for 280 and 320 side by side it is `stacked`: one pane at a time over the whole width, without a divider, starting with the first. Choosing something in the list shows the second pane, which slides in from the end edge over `standard`; the `back` button of its Top Bar and the system's back show the list again, which comes from the other side. With reduced motion they change at once. Focus goes to `back`, and returns to the row that was chosen. The second pane's `back` button is there only while stacked, and the list shows its choice as selected only while its page is beside it. A window that gets narrower or wider keeps the choice, what was typed, and the pane last shown |
| Split Pane | `width` and `collapsed` are how it starts, and the caller hears both when the person changes them, so it can keep them. `stacked` is the caller's own word on whether two panes fit, in the place of the measure above. A `splitPane.leastSecond` under 320 only lets a drag make the second pane that narrow: without `stacked` from the caller, two panes still need `least` and 320 |
| Split Pane | `handlePress: touch` colours the handle from the touch on. `overflow: shown`, per call, does not cut the panes at their outer sides, for a bar that stands beside a pane in the room of the notch. A `collapsed` or `width` that the caller changes moves as the caller animates it |
| Split Pane | `closes: release` lets the pane follow the finger down to nothing, with its content cut at the least width and not squeezed, and closes it when the finger lifts under `splitPane.closeAt`; over it the pane goes to its least width. A drag that is taken away changes nothing. `closing: cover` keeps the first pane where it is while the second covers it; `slide` moves it out |
| Split Pane | `closedHandle: none` leaves neither line nor handle by a closed pane, so the caller must have a button that opens it, usually in the second pane's Top Bar. Focus that was in the pane or on the divider goes to the first control of the second pane |
| Split Pane | `heardAs: button` is heard as a button with the `label` and the `hint`, without a share of the width, and activating it closes the pane. The keys above work on it all the same, unless `handleKeys` is `off` |
| Split Pane | On a window with a fold the caller gives `dividerRoom`, the width of the fold: the divider is that wide, with a line `md` shorter at each end. `locked` leaves out the handle, for a window that is half closed |
| Split Pane | It has no reading of its own for large text: a pane is never narrower than a phone, so what is in it follows its own readings. In right-to-left the first pane stands at the right |
| Screen Scaffold | `side` is a column beside everything else, from the top of the screen to its bottom, for a Navigation Rail. **Tab Bar or Rail:** a screen that has both draws the Tab Bar in a `compact` window and the Rail in a `medium` or `expanded` one, never both; they hold the same places with the same one selected. A round button that stood beside the Tab Bar goes to the bottom end corner, `lg` up and `padX` in. A Top Bar's leading `menu` button is not drawn while the side is there, since the side holds it. A screen without a `side` keeps its Tab Bar at every width |
| Screen Scaffold | `placement: fill` gives the content all the room between the bars, without padding or scrolling, for one part that brings its own, such as a Split Pane. The insets that no bar of this scaffold has taken go on to what is inside. A Tab Bar that floats over it covers the end of what is inside, which scrolls clear of it as usual |
| Navigation Rail | `badgeTone` is the tone of every Badge on its items, and of those in a Navigation Drawer. The Tab Bar has its own |
| Rendered Markdown | It takes `document`, the parsed blocks of `shared/markdown-core`, and draws them; it does not read Markdown itself. "Rendered Markdown" below lists every element. A document with a `direction` draws in it, whatever the page's own is; code is always left to right |
| Rendered Markdown | `gap` stands between blocks, `headingGap` above a heading and on both sides of a break, and `sm`, or `gap` when that is less, between a heading and what is under it. Words wrap, and a word wider than the line breaks inside. Only a code block and a Table scroll sideways, each on its own. At 200% text the room for a marker grows with the marker |
| Rendered Markdown | Inline code has `xs` of room at both sides, inside its fill or its line, on every line it wraps to. With `inlineCode: tonal` it has `xxs` above and below as well. The box never leaves the column of the text: where code starts a line, the box starts on the text's edge and the letters stand `xs` in from it. On iOS it has no room where a line breaks inside the code, since the system breaks it as text: a noted exception |
| Rendered Markdown | A tap on a link hands its address to the caller, who decides whether and how to open it; the library opens nothing. Nothing is ever fetched: a picture is an `image` glyph and its alternative text, muted, or `imageLabel` when it has none. Its address is not in the document |
| Rendered Markdown | A screen reader hears headings with their level, lists with their length, a quote as a quote, and a picture as `imageLabel` and its text. Its tables are read as the Table's reading says, every value with its row and its column, and links in a cell stay stops of their own. On a keyboard the stops are the links, the copy buttons, and a code block or a Table that scrolls. The text can be selected. Nothing animates |
| Code Snippet | A `block` with `lines: wrap` goes on to the next line where it is too long, inside a word when it has to, and does not scroll. `copy: none` has no copy button and no `copied` state, and is only text to a screen reader |
| Code Snippet | `runs` is the code in pieces, each with a colour of its own or none, in place of `code`, and `codeColors` gives the ground and the colour of the rest. They are for a syntax theme a person has chosen, which is the caller's and no part of the style, so `check` does not see them. Nothing else in the library takes a colour. `tones` count for nothing with `runs` |
| Code Snippet | `tones` gives lines of a block a tone by their place: `success` and `danger` draw the line in that colour (`dangerText` for `danger`) on its soft colour, across the whole block, and `muted` draws it at 0.7 opacity. The copy button copies the text alone |
| Table | **When the columns do not fit** the words wrap first: a column of words narrows to 6 times the text size, or to its longest line when that is less, and never breaks inside a word. A column with `align: number` never wraps. When that is still too wide the table scrolls sideways on its own, the first column stays at the start edge, at most 45% of the width, and the other columns of words get 10 times the text size. A hairline shows at the edge of the first column once something is under it. **The first column stays only while it leaves at least 8 times the text size beside it.** With less, as at 320 units and 200% text, it is as wide as its words need, at most the table's own width, and scrolls away with the others |
| Table | Nothing is hidden, folded into the row or made smaller to fit. At 320 units or 200% text it is the same table that scrolls further |
| Table | A `number` column stands at the end of its cell, with its header, and uses digits of one width. The unit stays with the number. Text columns stand at the start and at the top of their row |
| Table | The header stays at the top of the page's scroll area while its rows pass under it, and leaves with the last row. The cells have an opaque ground for this: `surface` in a `card` or inside a Card, else `bg`. In a `plain` table without stripes or a header fill, the first column stands on the page's text edge |
| Table | A column with `sortable` has a button for a header, `touch` tall, with `chevronsUpDown`, or `chevronUp` and `chevronDown` in the text colour on the one that sorts. The words of a header follow its chevron: the sorted one is in `text`, the others are `textMuted`. A tap asks the caller for that column, `ascending` first and then the other way; the caller sorts and gives the table its new `rows` and `sort`. The order changes at once, without animation, and the header keeps focus and the table its place across. Rows are not tappable |
| Table | **No value is read alone.** In a screen reader's normal reading path, not only in a table mode of its own, every value is heard with its row and its column: "Hill path, Distance, 5.1 km". The row is named by its first cell. A cell of the first column is heard with its column: "Walk, Hill path". A link in a cell stays a stop of its own. The header of a `sortable` column says how it is sorted: ascending, descending or not sorted. The table has its label. A platform with real table semantics uses them, and the reader's own settings then decide how headers are spoken; on any other the label of each cell carries the words. The web draws a real table: `th` with `scope="col"` and `scope="row"`, and `aria-sort` on every sortable header |
| Table | `density` changes the padding above and below a cell, `md` or `xs`. A table that scrolls is a stop on a keyboard, and the arrows scroll it. In right-to-left the first column stands at the right |
| Tree Row | A `branch` opens and closes; a `leaf` is the caller's. A tap anywhere on a branch, its title too, does only that, so a branch that is also a place has a leaf of its own for it. The caller gives the tree (`items` in `items`) and which branches start open |
| Tree Row | `glyph` moves each level in by a medium icon and `gap`, `tight` by `lg`. The indentation stops at 40% of the row, so a deep row keeps room for its title, which wraps. `indentLimit: none` lets it go on, for an app that shipped so: there a very deep title has no room left, so a new style leaves it out. `indicator` `start` keeps its room on a leaf too. The chevron points to the end and turns down when open. `guide` runs down from the middle of the chevron, or of the glyph when no chevron is before it |
| Tree Row | A glyph with a `tone` is solid where it can be, and keeps its colour. `trailing` only shows something, such as a Badge. The selected and the pressed shape reach `sm` past the row's content on both sides |
| Tree Row | What is under a branch opens and closes over `standard`, at once with reduced motion. Focus inside a branch that closes moves to the branch |
| Tree Row | `leading` is a slot for a picture of the caller's, such as one for each kind of file, in place of `glyph`. `subtitle` is a second line in `textMuted` |
| Tree Row | `titleMaxLines` and `subtitleMaxLines` cut the words. One line may be cut in its middle or at its start instead (`titleCut`, `subtitleCut`), so that the end of a name or of a path stays |
| Tree Row | `tag` is a small neutral Tag after the words, and `tagContent` a slot in its place. `dimmed` draws the picture and the words weaker, not the chevron and the tag. Whether the strength goes into the colour or the part is faded as a layer is each platform's, and shows by one level of colour at most. It is no `disabled`: the row can be tapped. Say in the tag why a row is dimmed, since nobody hears that it is |
| Tree Row | `loading` draws a small Spinner at the end while what is under a branch is on its way. A screen reader hears `loadingLabel`, in place of expanded or collapsed, and nothing more when the caller gives none. `accessibilityLabel` takes the place of title, subtitle and tag |
| Tree Row | A style that draws rows lower than `touch` (`treeRow.height`) does so in a list where one row touches the next. A tap goes to the row it is on, and a row alone keeps an area of `touch` |
| Tree Row | On a keyboard the whole tree is one stop. The up and down arrows move, the arrow towards the end opens a branch or goes to its first row, the one towards the start closes it or goes to the row it is in, Home and End go to the ends, Return and Space tap, and typing goes to the next title that starts so. In right-to-left the side arrows swap. A screen reader hears the title, the level, the place in its branch, and expanded or collapsed |
| Reorderable List | A row is dragged at once by its handle, which is `touch` in both directions, and after a press of 500 ms anywhere else on it, with the platform's long-press feedback; moving more than 10 units before that cancels it, so the page scrolls. It moves only up and down, and not past the first or the last place |
| Reorderable List | The lifted row takes `liftFill`, `liftElevation`, `liftStroke` and `liftRadius`, and reaches `sm` past the content on both sides. The others make way over `quick` once it covers half of one, and `place` marks where it will land. Let go, it settles over `standard`. With reduced motion nothing slides: the rows are at once where they belong. On a `tonal` lift the words and glyphs of the row and its handle take the colour that belongs to the fill, `onAccentSoft`, as in a List Item chosen with `tonal`; on `raised` they keep their own |
| Reorderable List | A row is as tall as the List Item in it, so one line is at least `row` tall. The line of a lifted row lies inside it and takes no room |
| Reorderable List | Within 64 units of the top or the bottom of the scroll area the page scrolls by itself, faster nearer the edge, up to 720 units a second, for as long as the row is held there. A bar over the page counts as its edge |
| Reorderable List | **Without the gesture:** on a keyboard each handle is a stop. Space or Return lifts its row, the up and down arrows, Home and End move it, Space or Return puts it down, and Escape puts it back, during a drag too. Leaving the handle puts it down. For a screen reader each row has the actions "Move up", "Move down", "Move to top" and "Move to bottom", without those that do nothing; on the web the handle is a button named "Move Boathouse" that works as on a keyboard |
| Reorderable List | A screen reader is told "Boathouse picked up, 2 of 4", then "3 of 4" for every place it passes, and "Boathouse is now 3 of 4", or "Boathouse is back at 2 of 4". The words are the caller's to translate. The caller hears of a new order once, when the row is put down |
| Charts | Five kinds and no more: no axis, grid, second series or zoom. A page that needs those needs a charting library. All five are drawn from shapes, without one. They take the width they are given; `height` is that of the drawing alone, 40 for a `sparkline`, 120 for `bar` and `band` and 14 for a `strip` when left out, and does not grow with the text. `fill` takes the height of the place it stands in |
| Charts | `tone` gives a chart a status colour in place of `color`. A point of a `bar` or a `strip` can have a `tone` of its own. Words have to say the same, in the chart's `summary`, its values or beside it: colour is never the only thing that does |
| Charts | `unknown` is a point that was not measured, which is not a gap and not a zero. A `bar` fills its whole share of the width with stripes, a `strip` its part: `text` at 5% with lines of 1 unit at 10% over it, 5 units apart along the foot, rising to the right. In right-to-left the picture is mirrored, stripes and all. Its `text` is read when it has one. A point of a `bar` may be `unknown` and have a value: its bar stands in front of the stripes |
| Charts | `strip`: one part for each point, in time order and all as wide and as tall as the others, so it shows how each went and no amounts. They stand 1 unit apart, or half of one when there are more than 70. The corner is `xxs`, or `stripCorner`, and never more than half of a part's width. It draws no labels |
| Charts | `gaps` is what a `sparkline` does at a point without a value. `skip` leaves it out and the others share the width. With `break` every point keeps its place and the line ends before the gap and begins again after it; a point alone between two gaps is a dot of twice the line. `mark` also fills the place of the gap with `danger` at 14%, over the whole height, no further than the chart's edge. When the last point is a gap there is no dot at the end. With `mark` and no value at all the marks are drawn over the whole width, since they say something: that chart is not `empty` |
| Charts | `range` is what the height of a `sparkline` stands for, from foot to top. `full`: the lowest value to the highest. `padded`: 15% of the spread more at both ends, and at least 1. `lifted`: 25% more below and 15% above, and with one value only from zero to a quarter above it, at least to 1. Neither goes below zero. With these two the line runs from edge to edge, `inset` from the top and the foot, so the dot at the end may reach past the edge. `full` keeps `xs` on all four sides |
| Charts | `area: fade` washes from the chart's top to nothing at its foot, down to the edge and not only to the lowest value. How strong it is at the top is `between`'s `fade`, or 0.14 |
| Charts | `highText` is the caller's words for the highest value: at the top end of a `band`, and of a `bar` over the drawing, `xxs` from the edge, where the bars leave 14 units free. A `bar` draws it whenever the caller passes it, in every style, and without it the bars have the whole height; `lowText` counts for nothing there. `highColor` is its colour in a `bar` |
| Charts | `barWidth: share` takes `barCorner` at all four corners, no more than half of the bar's width. `baseline` is a line of `hairline` in `border`. With `on` the bars end above it and are at least 1.5 units tall. With `under` they reach over it to the foot and are as tall as their value |
| Charts | `sparkline`: one line from the lowest value at the bottom to the highest at the top, so it shows a direction and no amounts. A dot marks the last point, or `chosen`. `smooth` rounds the line without going past a point. `area` washes it at 0.14 |
| Charts | `bar`: one series from zero. The chosen bar draws in `color`, the others in `restColor`; when none is chosen all draw in `color`. A value of zero is a line at the foot, and a point without a value is a gap. A bar is at most `controlLg` wide, and with many of them `gap` gives way, so that it is never wider than half of a bar and its gap together. `showValue` puts the chosen one's words above it, and above any bar beside it that they reach over, so they lie on none |
| Charts | `band`: a column from `low` to `high` for each point, `md` wide, with a line at its middle. The drawing runs from the lowest low to the highest high, not from zero, so `highText` and `lowText` name its two ends |
| Charts | `proportion`: parts of a whole, `xxs` apart, always with a key: a dot, the name and the words of each value. `mixed` uses `accent`, `warning`, `info`, `success` and `textSubtle`, in that order, and `tints` uses `color` at 100, 76, 56, 40 and 27% on `surface`. **After five parts the colours begin again**, so a caller joins the smallest ones into "Other". The key names every part, so colour is never the only thing that tells them apart |
| Charts | A label stands under every bar and band while they all fit on one line. When they do not, every second one stays, or every third, and so on, counted from the chosen one or else the last. An outer label moves in rather than out of the chart, and where it would then touch the next one it is left out; if it is the chosen one, the other is |
| Charts | For a screen reader the drawing is one group: its label, then the caller's `summary` ("18.4 km in five walks, most of it on Monday"), then the values in order, each with its label ("Mon, 5.1 km"). A gap is not read. With an empty `accessibilityLabel` a chart is hidden from a screen reader, for a place whose own words say what it shows. Charts take no taps and no focus, and do not animate. In right-to-left the first point is at the right. `empty` shows `emptyText` in the same height |
| Date and Time Picker | It stands in the page. In a form, a Select or a List Item opens it in a Bottom Sheet. **Days have no time zone**: a value is a year, month and day, and a time is an hour and a minute |
| Date and Time Picker | **From the locale and never from a setting or a caller:** the first day of the week, the names of days and months and their order, the digits, and whether the time has 12 or 24 hours. The month is always a Gregorian one, also where the locale has another calendar. Where the system has a setting of its own for the last, it wins |
| Date and Time Picker | The month is a grid of seven columns and always six weeks, so the page under it does not move from month to month. A day is `touch` tall and as wide as its column; its shape is `controlMd` or, with large text, as big as the digits need, but always `xxs` narrower than the column, so that the two ends of a range on neighbouring days stay two shapes. **The digits grow with the text until the widest number of the month, with `xs` at both sides, fills its column, and then no further**, so that no number touches the next one. The days of other months are not shown |
| Date and Time Picker | The time is two or three wheels of Picker: hours, minutes by `minuteStep`, and AM or PM. They stand in that order also in right-to-left. A wheel can be thrown, tapped and typed into, and is already the platform's own way on iOS |
| Date and Time Picker | `range` takes two taps: the first day, then the last. A tap before the first day, or once both are there, begins again. The days between are one band in `rangeFill`, which breaks at the end of a week |
| Date and Time Picker | A day before `min` or after `max` is disabled, and a month button that leads only to such days too. `today` marks today while it is not chosen; the `dot` stays under a chosen day |
| Date and Time Picker | **Ink.** `color` fills what is chosen, with its `on` colour on it. As ink, for the number of today with `today: text`, the line round a chosen day with `selection: outline` and the current year in a list of years, `accent` is `accentText`, and `primary` is as "Contrast" says: itself where it can be read as a word, and else `accentText`. The line of `today: outline` is `borderControl`, since it alone says which day is today; where the system draws that line it is in the ink. Within a range today's number and its line are in the ink of the band, `onAccentSoft` or `text` |
| Date and Time Picker | **To any month at once:** the month's name is a button with a small `chevronDown` after it. It puts two wheels of Picker, "Month" and "Year", in the place of the days, in the order the locale writes them, and the same button brings the days back. The size does not change, the chevron turns over, and the two month buttons are away meanwhile. The years are those from `min` to `max`; without them a hundred before today and fifty after, and always the year of the value. The wheels change the month that is shown and never the value; where a month has no day to choose they turn back to the nearest that has |
| Date and Time Picker | For a screen reader that button is the month's name, collapsed or expanded. Escape closes the wheels and goes back to the button; Return in a wheel closes them and goes to the days of that month. Digits typed in "Year" find the year |
| Date and Time Picker | On a keyboard the days are one stop: the arrows move by a day and a week, Home and End to the ends of the week, Page Up and Page Down by a month and, with Shift, a year, Return and Space choose. In right-to-left the side arrows swap. A screen reader hears the whole date, "Saturday, 14 June 2025", selected, today or dimmed, and the new month when a month button or a key changes it. The month changes at once, without animation |
| Date and Time Picker | **Android and iOS use the system's own picker**, where every person already knows the gestures, the voice and the languages, and honour what it lets them. "Date and Time Picker on each platform" below says which settings that is |
| Chat Message | `sent` is what the person wrote: a bubble at the end side. `received` is what another person wrote: a bubble at the start side. `reply` is a long answer, such as a machine's: no bubble, the whole width, on the ground it stands on. `sent` and `received` are as wide as their words and at most 80% of the thread's width, 85% over 130% text, and never wider than 12 times `touch`. In right-to-left the sides change |
| Chat Message | **Direction.** The words of a message follow their own language: the first letter of `text` gives the direction of all its lines and the side they start at, inside the bubble or across a `reply`. A `document` has a `direction` found in the same way. Without a letter, as in a number or an emoji, they follow the interface. Everything round the words follows the interface: the side the bubble stands on, its corners and tail, the avatar and its place, `sender`, `attachments`, the order and side of `time` and `status`, and the `actions`. So an English message in an Arabic app starts at the left inside a bubble that stands where any other does |
| Chat Message | **What it holds**, from top to bottom, `sm` apart, each only when given: `sender`, `attachments`, the words, `content`, then outside the bubble the line of `time` and `status`, and `actions`. The words are `text`, one plain run that keeps its line breaks, or `document`, a parsed one that Rendered Markdown draws, with its code, tables and lists. A message has one of the two. `content` is a free slot, such as a Card, and `attachments` are Images, Tags or a List Item each. Text can be selected |
| Chat Message | Inside a bubble words are `text` and Rendered Markdown is as on a ground, for `sunken`, `surface` and `raised`. On `soft` everything is `onAccentSoft`, on `accent` and `primary` the `on` colour, links underlined, inline code without a fill; a code block, a Table and a Card in it keep a ground of their own, `surface`. A code block or a Table scrolls sideways inside the message and never widens it; a message that has one takes the full width it may have |
| Chat Message | **Grouping.** Messages of one sender after each other are a group, `first`, `middle` and `last`; one alone is `single`. The corners at the sender's side that face another bubble of the group are `joinedRadius`; the rest are `radius`, never more than half the height of one line of the bubble. `sender` and `avatar` show on `first` and `single` only, `time` and `status` on `last` and `single`, unless the message has `failed`. An `avatar` is a small one before a `received` bubble or a `reply`, level with the first line; the rest of its group keeps its room |
| Chat Message | `time` and `status` are `metaText` in `textMuted`, on the side of the bubble, `xs` under it. **States:** `sending` draws the message at full strength with the caller's `status` ("Sending"); `failed` puts `error`, small, and `status` in `dangerText` there, the mark `xs` before the words it belongs to and after `time` ("9:41, mark, Not sent"), and the action to send again among the `actions`; `working` is a `reply` that is not there yet or not done: a small Spinner in the text colour and `status` ("Reading three files") in `metaText` and `textMuted` like any other, `sm` apart, one line that wraps, under what has already come. New words are added in place without an animation, and nothing above them moves |
| Chat Message | `actions` are one to five Icon Buttons, compact and tertiary, with no room between them, or compact Buttons `sm` apart that wrap, such as quick answers. The first glyph stands on the words' edge: at the start under a `reply` or a `received`, at the end under a `sent`. They are always drawn: nothing shows only on hover or after a long press. A Context Menu may repeat them |
| Chat Message | Outside the bubble, `sender`, `time`, `status` and glyphs stand on the edge of the words, `padX` in from the bubble's; Buttons with a label, such as quick answers, stand on the edge of the bubble. `sender` is `metaText` in `textMuted`. An action is an Icon Button or a Button and takes its `look` like any other. `working` with `sent` or `received` is drawn as a `reply`: only an answer is waited for |
| Chat Message | A screen reader hears one element for a message of plain words: who, the words, time and status ("You, On my way, 9:41, delivered"), from `accessibilityLabel` when given. A `document` is read element by element, under a group with that name. The actions follow as stops of their own. `working` is announced once, politely, and again when it is done; words that stream in are not read out one by one. At 200% text nothing is cut; the avatar goes above the words when the longest of them does not fit beside it |
| Chat Message | It is not a surface that floats and is never glass. In a sheet that is glass its bubble is a wash like any neutral fill, and a `soft`, `accent` or `primary` one keeps its colours |
| Chat Thread | The messages in the caller's order, the oldest first: `items` are Chat Messages, date lines (`date`, words such as "Today") and other content over the full width. `groupGap` stands within a group, `gap` between groups and round a date line. It finds the groups itself: messages after each other of the same `kind` and `sender`, with no date line, no `content` item and no more than five minutes between them when they have times. A caller that sets `group` is right. A `reply` is always `single`, whatever `group` a caller gives it, here and as a Chat Message alone, and so is any message that is `working`, since it is drawn as one |
| Chat Thread | `time` is words and is only drawn. For the five minutes a message may also give `at`, a moment in the form of its platform, which is not drawn. Between two messages of which one has no `at` the minutes do not count |
| Chat Thread | **New messages are announced politely, each once, when it is whole**, with `start: top` as with `bottom`. New is what comes after the last message that was there, and an answer that was `working` and is done, wherever it stands. When one update brings several, all are said in the order of the thread; one that is still `working` is left out and said when it is done. What a thread opens with, what is added above, and what fills an empty thread while it is `loadingEarlier` is history and is not announced. The first message of an empty thread is new. A message the person **sent** is announced like any other, since nothing else tells them by ear that it went. **What was there or was said once is never said again in that conversation**, also when it goes and comes back or the thread is emptied and filled again; this needs an `id`. Another conversation starts afresh, with what it opens with as history |
| Chat Thread | A thread that scrolls by itself cuts nothing at its sides: the buttons under a message, which stand with their glyph on the edge, show their whole shape and focus ring |
| Chat Thread | A date line is `dateText` in `textMuted`, centred. `rule` has a Divider at both sides, `md` from the words; `pill` a neutral fill with `xs` and `md` of padding. It is a heading of the second level for a screen reader, so a person can go from day to day. It scrolls with the page |
| Chat Thread | `start: bottom` is for a page of its own: few messages stand at the bottom of the room, it opens at its end, and **it stays there while new words come, as long as the person is within `touch` of the end**. Once they have scrolled up nothing moves under them; `newBelow` then shows one small Floating Action Button `arrowDown` with `newLabel` as its name, `sm` above the end of the room in the middle, which goes to the end over `standard`, at once with reduced motion. `start: top` starts at the top and leaves scrolling to the page |
| Chat Thread | `loadingEarlier` shows a Spinner at the top, or `earlier`, a compact tertiary Button that asks for more. What was read stays where it is when messages are added above: the first message on the screen, or other content in its row, keeps its place, never a date line or the row that loads, since those stand still while messages come in after them. **A thread whose messages can change gives each an `id`.** Without one a message is known by its number, and nothing can tell one that was added above from one that was there. Only what is near the screen need be drawn. A screen reader hears a list with its label. The field to write in is not part of it: it is a Text Input with `trailing` in the scaffold's `floatingBar`, or in a Toolbar |
| Bottom Fade | `height` for one call, in units, takes the place of the style's. `strength: part` is a veil for a page whose own bar lies over it: from nothing at the top to 70% of the page's colour half way down, and the same from there to its foot |
| Bottom Fade | It is as wide as the screen and `height` tall, from nothing to the page's own colour at its foot, takes no taps, and a screen reader skips it. On a Screen Scaffold it stays at the foot of the screen while the page scrolls beneath it, over the content and under the floating places. That needs no setting: it never scrolls away with the content. It is for a page without a bottom bar, since a Tab Bar has fades of its own (`fill: fade`, `behind: fade`) |
| Clamped Content | Any content, cut at a height with a tertiary compact Button under it. `short`, `regular` and `tall` are 2, 4 and 8 times `touch`, times the text size, so that about as many lines show at 200%. Content no taller than that and half of `touch` more shows whole, without a button, since a cut that hides one line is worse than none. Measured again when the content, the width or the text size changes |
| Clamped Content | `cut: fade` fades the content itself out over the last `xxl`, so it needs no colour and is right on every ground, on a picture and on glass; `plain` ends it at the last whole line of text that fits. The button stands `xs` under it with its label on the text edge, or in the middle, and says `moreLabel`, then `lessLabel`; without `lessLabel` it goes once the content is open. It opens and closes over `standard`, at once with reduced motion. Closing keeps the button where it was on the screen |
| Clamped Content | What is cut off takes no focus and no taps, and a screen reader does not read it. The reading order is the content that shows, then the button that opens it, collapsed or expanded. Android and the web get the words for that state from the system. iOS has none for it, so `expandedValue` and `collapsedValue` are names that only iOS has, for the words the app gives. After opening, focus stays on the button when it stays, and else goes to the first control or line that was hidden. A search on the page, or a link into the hidden part, opens it. A control that needs all of itself, such as a map or a video, does not belong in it |
| Picture Overlay | A picture, usually an Image, with named places on it. `picture` sets the size and the corners, and what stands on it is clipped by them; the four corners are `pad` from its edges. `topStart`, `topEnd`, `bottomStart` and `bottomEnd` each take a Tag, a Badge, an Icon Button, a compact Button or an Avatar, or a few of them `xs` apart. `title` and `caption` are words over the full width, at the bottom or, with `wordsPlace: top`, at the top. `indicator` is a Page Indicator, centred at the bottom under the words, or on a pill as in a Carousel when there are none |
| Picture Overlay | **The colours on it.** `mode: dark` draws all that stands on it in the theme's dark colours in light mode too, as Image Viewer does; `theme` follows the mode. Buttons on it are `secondary` with `look: onPicture`, and their fill is opaque: laid over `bg` when it is see-through, and an `outline` or `ghost` one is drawn as `surface`. A Tag that is not `solid` has a ground of `bg` under its fill. "Words on a picture" says what is under words |
| Picture Overlay | It is one picture for a screen reader, with the Image's label, then the words, then the buttons from top start to bottom end. When the whole can be pressed, the picture and its words are one button and the others are targets of their own over it. Corners that would touch each other keep to their own half and wrap. When the words take more than 60% of the picture, as at 200% text, they move out from it, under it, in the page's own colours, and nothing is cut. In right-to-left start and end change sides and the picture does not |
| Picture Overlay | The words stand between the corners and the middle: above the bottom corners, or with `wordsPlace: top` under the top ones, `sm` apart, and the shade runs on under those corners to the picture's edge. Of two corners that would touch, one that fits in its half stays whole on its line and the other takes the rest. The words also move out when they and the corners do not both fit. Then the caption is `textMuted` |
| Media Header | The first part of a page: a picture from side to side and up to the very top of the screen, behind the status bar, in place of a Top Bar. `regular` is as tall as the page is wide up to 400 units, `short` 56% of the width, `tall` 125%, each never more than 60% of the window's height. It scrolls with the page. On a `medium` or `expanded` window it is 320 tall |
| Media Header | `leading` and `actions` stand where a Top Bar has them, in the safe area, as Icon Buttons `secondary` with `look: onPicture`, `actionSize` wide. With `titlePlace: over`, `avatar`, `title` and `subtitle` stand at the bottom of the picture, `padX` and `lg` from its edges, `sm` apart, by the rules of Picture Overlay, words moving out under the picture included. With `under` they are the first thing on the page. An `avatar` with `under` stands half over the picture's edge. `pageRadius` rounds the upper corners of the page, which then covers the last bit of the picture |
| Media Header | `scrolled`: once the picture's lower edge reaches the bar's row, the bar is a Top Bar of the style with its own fill, the title on one line and the same buttons in the same places. Until then the status bar's glyphs are the light ones on a `dark` picture. The change is a fade over `quick`, at once with reduced motion. The title is the page's heading, once. Reading and focus order is `leading`, `actions`, the title, the subtitle, then the page. Its buttons may be glass only once `scrolled`, as `actionMaterial` says; on the picture they are solid |
| Media Header | `titleAlign: center` puts the avatar, the title and the subtitle in the middle, on the picture, under it and moved out alike; the buttons stay at the sides, and the bar once `scrolled` keeps the Top Bar's own `titleAlign`. `subtitlePlace: above` puts the subtitle between the avatar and the title, still `sm` apart. The title is still read first and is still the heading |
| Media Header | `foot: page` lets the picture run out into the page, with no edge where they meet: the ground of the page, its `fill`, goes from 0 to 100% over the last `xxl` of the picture, or, with words on it, over the `lg` under them, on top of their shade. The words and their shade are then in the page's own mode, so that a light page meets a light shade; the buttons at the top stay as they are. With a `pageRadius` other than `none` it does nothing, since the page has a round edge of its own there. It is not for a page with a `wash` |
| Media Header | With a `tint` and `foot: page` the picture runs out into the tint, the shade under the words is the tint at 80%, and the tint itself runs out into the page over 3 times `touch` below the picture, behind what stands there. With `foot: edge` a tint does nothing. `actionGlyph` sizes the glyph of the buttons on the picture; the bar once `scrolled` keeps the Top Bar's |
| Media Header | A word of the title or the subtitle that is wider than the page breaks inside, at any letter and without a hyphen, as on a Top Bar. When the words have moved out under the picture, a `tint` still starts at the picture's own bottom edge, so they stand on it too |
| Page Section | A part of a page from edge to edge on a ground of its own: `sunken` is `surfaceSunken`, `surface`, `subtle` is `bgSubtle`, `raised` is `surfaceRaised`, all opaque and without a shadow. It takes back the page's `padX` as Edge to Edge does, and what is in it stands on the page's text edge. `padY` is above and below. `header` is a Section Header, `sm` over the content. Two of them touch; the page keeps its own room between a section and anything else |
| Page Section | With a `radius` all four corners are round and the ground still reaches the edges. An Edge to Edge inside it works as on the page. It is a group with its header's name for a screen reader, or nothing at all without one. It is not for a sheet or a Card, and never glass. A ground whose role is the same colour as the page in a theme still shows by `stroke` or by its header, so it never says something that only the colour tells |

## Rendered Markdown

**Every renderer draws from what `shared/markdown-core` makes of a text, and
none reads Markdown itself.** The apps parse with it already, and a second and
third parser would disagree with it at the edges. The libraries stay free of
the module: each has its own small types for the blocks and inlines below, with
the same names, and an app maps the parser's output to them. The web has no
Kotlin, so its gallery reads the same subset in `core/markdown.js`.

`samples/markdown/*.md` are the texts the playgrounds show, and
`samples/markdown.json`, written by `tool.mjs sync` and copied into both apps,
holds each with its parsed document (`{ "<name>": { "markdown", "document" } }`).
A playground decodes that file and needs no parser.

| Block | Draws with |
| --- | --- |
| `heading` | `h1Text`, `h2Text`, and `h3Text` for levels 3 to 6. A strong part of it keeps the heading's weight |
| `paragraph` | `text` |
| `bulletList` | A marker, `dot` or `dash`, in `markerColor`, in a column `indent` wide, and the item beside it. Items are `itemGap` apart |
| `orderedList` | The same with the number and a full stop, counted from `start`. The column grows when a number is wider than `indent` |
| `blockquote` | `text` in `quoteColor`. `bar` has a line three times `thin` in `borderStrong` at the start and `md` of room; `block` stands on `surfaceSunken`, corner `sm` |
| `codeBlock` | Code Snippet, `block`: one colour, scrolls sideways, with its copy button. The highlighter's `spans` are not used |
| `diffBlock` | Code Snippet, `block`, with `tones`: `Added` is `success`, `Deleted` `danger`, `Header` `muted` |
| `table` | Table, its cells holding inlines. The parser drops the alignment of a column (`---:`), so every column is one of words |
| `thematicBreak` | Divider |

| Inline | Draws with |
| --- | --- |
| `text` | The role of its block |
| `emphasis` | Italic |
| `strong` | The weight of `bodyStrong`, or the block's own when that is heavier |
| `code` | The `code` role's font, at its size next to `body`; `tonal` on `surfaceSunken`, `outline` with a hairline, corner `xs`, or `plain` |
| `link` | Link, `inline`. Emphasis, strong and code inside it keep their looks. A bare address is a link too |
| `imageAlt` | A small `image` glyph and the alternative text, muted |
| `softBreak`, `hardBreak` | A space, a new line |

**Anything else is shown as it was typed, never dropped**: struck out text, the
box of a task, footnotes, HTML, reference links and backslash escapes. An inner
list joins the outer one as more of its items, and a quote holds words only, no
lists or blocks. A renderer that meets a block or inline it does not know draws
its text.

## Date and Time Picker on each platform

| | Web | iOS | Android |
| --- | --- | --- | --- |
| Drawn by | The library | `DatePicker`, `graphical` for a day where its one tint can be read, see below, and else the library's own month; `wheel` for a time | Material 3 `DatePicker`, `DateRangePicker` and `TimePicker` |
| `range` | Yes | The system has no range picker. The library draws the month itself, as the web does, for this kind only | Yes |
| To any month at once | The month's name opens two wheels | The system's own, also two wheels. The month the library draws for `range` does as the web does | The system's own, a list of years |
| `color` | Yes | As the tint. It colours the two arrows, the one beside the month's name and today. It does not colour the chosen day, except when that is today | Yes |
| `selection: fill` | Yes | A filled circle in the system's own black, with a white number, or in dark mode white with a black number. When the chosen day is today, the circle is in the tint and the number white. It takes no colour, shape or text setting from the style | Yes |
| `selection: outline` | Yes | No, filled | No, filled |
| `radius` | Yes | No, the system's circle | No, a circle |
| `today` | Yes | No. While it is not chosen, its number is in the tint, on a pale circle of the tint | No, always outlined, in the colour of the setting |
| `rangeFill` | Yes | Yes, as it is drawn here | Yes |
| `titleText` | Yes | Its font family only | Its role, through the theme |
| `min`, `max` | Yes | Yes | Yes, as the days that can be chosen |
| `minuteStep` | Yes | On the system's `UIDatePicker` | Yes, once the hand rests. It follows the finger over every minute, and after 350 ms goes to the nearest one of the step. The caller only ever gets a time on the step |
| `disabled` | Yes | Yes | Drawn at `disabledOpacity`, without input |

What the iOS column says of a day holds for `date` and `dateTime` where the system draws the month. The month of a
`range` is drawn by the library there and honours every setting.

**On iOS a single day is the system's calendar only in a theme and mode where one tint can be read in all its uses.** The system has one tint for the disc of
today when it is chosen, for today's number and for the arrows, and writes the number on that disc itself, black on a very light tint and else white. The tint is the picker's own `color` or `accentText`,
whichever has the better contrast in its worst use, and it has to reach 4.5 : 1 under the number on the disc and 4.5 : 1 as today's number, and with that 3 : 1 as an arrow, on every ground a calendar can stand on. Where neither does, the library
draws the month, as for a `range`. That is calculated and not a list. Today it is so in dark mode in OpenCode (all five themes), Linear and Spotify.

Four more things are Material's own on Android:

- The month has one size, 360 wide. In a narrower place all of it is drawn
  smaller, its text and its targets too.
- Its text grows with the text size up to 1.5 times, and then no further.
- On a keyboard every day is a stop of its own.
- The button for the previous month stays active before `min`. The days there
  cannot be chosen.

A platform's page shows a setting it cannot honour with the value the system
draws, and says so in the caption. Android's `:design-system` does not have
Material 3 today, so this is its first use there.

## Glass

`material` says what a surface is made of. `solid`, the default, is a fill with
an optional line and shadow. `glass` lets what is under the surface show through.
Only the drawing of that one surface changes: sizes, corners, content, behaviour
and what a screen reader hears stay the same.

**Where.** Only things that float over the page have the setting: Tab Bar, a `raised` Surface with a look for that,
Floating Dock, Toolbar, Mini Player, Floating Action Button, Snackbar, Menu,
Context Menu (from Menu), Popover and Bottom Sheet as `material`, and Top Bar as
`actionMaterial`. That one is for the shapes round its icon buttons. The bar itself is always
solid, because the page does not scroll under it: over its own fill the shapes
show their rim and little else, over a `wash` or with `fill: transparent` more.
`check` fails a style that sets glass on anything else.

None of the parts added since has a `material`: a Chat Message, a Clamped Content, a Picture Overlay, a Media Header and a Page Section are parts
of the page. What stands in a floating place of a Screen Scaffold is glass by its own setting, and a Bottom Sheet that is `floating` or `aboveBar` as any other. A button on a picture is
opaque and never glass.

**When it is drawn.** Every surface with the setting takes these steps in this
order. The first one only finds out what is asked for. The others say what is drawn, and of
these the first that applies decides:

1. **Resolve the request.** It is for `solid` or for `glass`, and for `glass` only
   if the settings its catalogue entry names under `needs` have one of the values given
   there, and a Toolbar has the placement `bottom`; otherwise it counts as `solid`.
   `needs` looks at the setting as the style writes it. A floating Tab Bar with
   `fill: fade` draws as `bg`, and is still not glass.
2. **Find what it stands in.** Something presented over the page by itself (a Menu,
   Context Menu, Popover, Bottom Sheet, Dialog, Modal, Snackbar) starts afresh, also when it
   was opened from a glass surface: it is not inside that surface and may be glass.
3. **Inside glass it is a wash**, whatever is asked for: a neutral surface that is `solid` becomes one as well.
   Everywhere else a request for `solid` is drawn solid, and the next two steps are for `glass`.
4. **Refused glass is the fallback.** `glass.json` names every style, theme, mode and component in
   which "What is guaranteed" below does not hold, and on which platforms: `refused[style][theme][mode][component]` is a
   list of `ios`, `web` and `android`. What is not in it is allowed. The mode is the one the surface is drawn in, and the whole component is
   refused, whatever it holds at the moment. The shapes round a Top Bar's buttons are `topBar`.
5. **Otherwise it is glass**, unless the person has asked for less transparency or more
   contrast, or the platform cannot draw it: then it is its fallback.

This is one function on each platform, with a test for each line.

**Solid** here names a material: a surface drawn with its own fill, line and shadow. It
does not say that every colour on it is opaque: `surfaceSunken` is see-through in Linear's and Spotify's dark modes
and in Wise, and "A see-through ground" above says where that shows.

**The fallback** is the component exactly as with `solid`: its own fill, `stroke`
and `elevation`, its own colours for text, and the contrast every solid surface has
("Contrast" below).

| | Glass | Goes to the fallback |
| --- | --- | --- |
| iOS 26 and later | The system's regular glass in the component's own shape, and the see-through fill between the glass and the content. No `stroke` or `elevation` of the component: glass brings its rim and its shadow. Docked glass runs on `lg` past the bottom of the screen, so its rim does not show there | Reduce Transparency, Increase Contrast |
| iOS before 26 | None | Always |
| Web | The see-through fill, over what is behind it blurred by 20 units and at 160% saturation; the rim; the component's `elevation`, which a browser draws outside the shape only | `prefers-reduced-transparency: reduce`, `prefers-contrast: more`, `forced-colors: active`, no `backdrop-filter` |
| Android | The see-through fill, without blur; the rim; no shadow, since it would show through the fill | The system's contrast setting (Android 14 and later) at medium or high |

**The see-through fill** is the component's own fill, first laid over `bg` when it is
see-through itself, and then drawn at a strength. What the surface holds decides the
strength, not which component it is:

| What it holds | Which surfaces | iOS | Web | Android |
| --- | --- | --- | --- | --- |
| Glyphs only | Tab Bar with labels `none`, Floating Dock, Toolbar with only Icon Buttons without a label, the shapes round a Top Bar's icon buttons | 65% | 84% | 92% |
| Glyphs only, on `surfaceRaised` | Floating Action Button with label `icon` | 70% | 84% | 92% |
| Words | Tab Bar with labels `always` or `selected`, Floating Action Button with label `extended`, a `raised` Surface, Toolbar with any word in it, Mini Player, Snackbar, Menu, Context Menu, Popover, Bottom Sheet | 84% | 84% | 92% |

A number, a time and a count beside a glyph are words. A Badge is not: it stands on its own
fill. Changing between the two, as when an action with a label joins a Toolbar, changes the
strength at once.

**What is drawn on glass**

- **Every word is `text`**, whatever role it has on the solid component: a caption that is
  `textMuted`, a value that is `textSubtle`, the action of a Snackbar, a destructive item of a Menu,
  a Link, the label, helper and error of a Form Field. An action keeps its weight, so it is still told from the message.
- **Every glyph is `text`** too, also an Icon in the danger tone and a danger Icon Button without a label. The one exception is the glyph of a destructive action
  that shows its word beside it, which is `dangerText`: a Menu or Context Menu item, a danger Button with `dangerFill: outline`, an Icon Button with its label `below`. The word says the same, so nobody depends on the colour, and it is held to nothing.
- **A Link is always underlined**, `thin`, whatever `underline` and `emphasis` say, inline and standalone: its colour is gone.
- **What is selected is told by more than its ink.** Where the style draws a shape for it, that is the cue: a pill, a bar, a block,
  a line round it, an underline, a check mark. Where it only changes ink or weight, the item gets the wash of what is selected behind it, in the shape its
  `pill` or its pressed fill has, and its glyph is the solid drawing when it has one. That is a Tab Bar with `indicator: none`, a
  List Item and a Tree Row with `selected: text`, and Chips with `selectedFill: outline`, whose line may be round every chip. It
  holds for the glass surface itself and for whatever stands inside one, with labels and without.
- **A wash is never the only cue of an item without a label.** Where a Tab Bar draws no labels, its current item has only the wash (`indicator: none`, or a `pill` that is one) and its glyph is not
  drawn solid, a line stands under the glyph: `text`, `iconSm` wide, `thick` tall with round ends, `xxs` below the glyph. It takes no room, so nothing moves, and a screen reader does not know it. It
  reaches 3 : 1 on the wash and on the bar beside it, over any content, as a glyph does. On the fallback it is gone.
- **What stands on a fill of its own keeps its own colours**: a `solid` or `soft` Button, a danger Button or an Icon Button on a `tonal` fill of its tone, a
  Badge, an Avatar, the dot of a Status Label, a Switch, a selected item on `accentSoft` or
  `accent`. Its contrast is that of its fill.
- **A field keeps its own solid fill**, its line and its colours, so a placeholder stays muted on its own
  ground: Text Input, Text Area, Search Field, Select as a field, Input Chips and the cells of a Code Input, in every state. The fill is the one its
  `field` names, first laid over `bg` when it is see-through, so no glass shows through it. An `underlined` or read-only field, which has none, is
  filled with `bg` inside glass. What stands in the field is not on glass. A Select as a `chip` is a button, and becomes a wash.
- **An empty Checkbox and an empty Radio are fields** in this: inside glass they keep their own line, `borderControl`, and solid fill, `surface`, first laid over `bg` when it is see-through.
- **Disabled** content is `text` at `disabledOpacity` and is not held to a contrast.
- **On the fallback every colour is the component's own again.**

This is one function on each platform, from a role and "word", "glyph" or "glyph beside its word" to the role that is
drawn on glass, with a test.

**What is guaranteed.** On glass, words and glyphs in `text` reach 4.5 : 1 and 3 : 1 over any content at
all, at rest, selected and pressed. `tool.mjs check` calculates it for every style, theme and mode, and for every platform:

1. the component's fill over `bg`, for each fill it may have as glass and not only the one the style
   picked, since an author can pick another;
2. that, at the strength of the table, over opaque white and over opaque black. Every other
   colour lies between them. A blur, a saturation and the system's glass get no credit, although they only help;
3. on it nothing, the 6% wash and the 12% wash of what is selected or pressed, and `text` on that.
   The worst of the six counts. More than that is never drawn: "Washes do not add up" below.

It says nothing of what an app draws there itself, of a picture, or of what is disabled.

`check` fails a style that sets glass where one of these is under its limit, and names the
component, the role, the state, the mode and the platform. The strengths are the lowest that pass, tried in steps of 5 and of 4:
at 60% the glyphs of a dark `surfaceSunken` fall to 2.80 on what is selected, at 65% the worst of the
styles that set glass is 3.17; on `surfaceRaised` 65% leaves 2.92 and 70% leaves 3.29; at 80% words on a dark `surfaceRaised` fall to 4.22, at 84% the worst is 4.68.

A theme in which this cannot hold at any strength worth the name cannot have glass, and `glass.json` refuses it
there. A playground that is asked for glass there draws the fallback and says why ("Components" in `playground.md`). Wise's
Green, dark, is the one here: its `text` is a green of middle lightness and has 5.99 : 1 on its solid
`surfaceRaised`, so already at 92% a selected word falls to 3.82. Wise's Green, light, falls short on
`surfaceSunken` only: a selected glyph in a Top Bar on iOS, at 2.86, and a selected word in a Mini Player that is
`sunken`, on iOS and the web, at 4.40. The style sets no glass. In every
other style and theme every component passes, with every fill it may have. A component is refused whole: a Mini Player that is `raised`
is its fallback there too.

**What is only measured.** How it looks: that the blur is calm, that the bar is told from the page, that
the rim shows. Over the playground's backdrop, at the worst pixel, contrast is higher
than the calculation says, since the backdrop is neither white nor black.

- **The rim** is a `hairline` in `text` at 10%, inside the shape, on the web and on Android. On
  iOS the system draws the highlights of its glass and owns them, so nothing is added and nothing here
  applies to them. The rim takes the place of the component's `stroke`, also when that is `none`.
  An edge that touches the screen's edge has none: a docked Tab Bar or Toolbar has its
  rim at the top only, and so does a Bottom Sheet as wide as the screen, sides included. A
  narrower one, as on a tablet, keeps it at its top and both sides.
- **No tint.** Glass has no colour setting, and on iOS the system's glass is not tinted:
  the see-through fill is a layer on it. A button that needs a colour is solid.
- **No glass on glass.** Whatever stands inside a glass surface is drawn on it as a
  wash. A `tonal`, `surface`, `raised` or `sunken` fill, the disc or capsule of a
  button and an own `material` become `text` at 6%, without a line or a shadow;
  what is selected, such as the `pill` of a Tab Bar, or pressed, `text` at 12%. `solid` and
  `soft` fills, `accentSoft`, status colours and pictures stay as they are. Inside a fallback everything
  has its usual fill.
- **Washes do not add up.** Under a word or a glyph on glass all washes together come to the strongest
  of them, so to 12% at most. Where there is a wash of `u` already, one of `w` is drawn at `1 - (1 - w) / (1 - u)`, and not at all
  when `u` is as much: a neutral fill in a neutral fill draws none, a selected or pressed item in one draws 6.4%, and
  in what is selected or pressed nothing draws any. A Button in a Surface on glass therefore shows only its label
  until it is pressed. What has a fill of its own is not a wash, and what
  stands on it, or in a field, is drawn as on the page.
- **Press on glass is that 12% wash**, in place of the style's overlay: on the glass surface itself, on a wash and on what has
  no fill, whatever `pressedOverlay` is and whatever form the press has. What is selected and pressed stays as it is. `scale` and `sink` still move the shape. A press on something with a
  fill of its own is the style's own. Focus is the style's own, round the whole shape. The system's interactive glass is not used: its light
  falls on the words as well as the fill, and in all 16 cases measured (iOS 27 simulator, four themes, light and dark, over opaque white and opaque black, the worst frame of a held press) words were harder to read than on the wash,
  at the lowest 5.28 : 1 against 5.70 (OpenCode dark over white) and at the widest gap 8.37 against 11.40 (Linear light over white). Only a style that asks for it and accepts the lower number would reopen this, and that is the owner's decision.
- **Disabled.** A disabled glass surface keeps its fill, blur, rim and shadow at full
  strength, and only what stands on it is drawn at `disabledOpacity`; otherwise the page would show through
  sharply. A disabled part inside a glass surface, and a disabled fallback, fade as a whole, as everywhere.
- **Neighbours are one group.** The Tab Bar and the round button beside it, and
  all the shapes on one line of a Top Bar, are drawn as one group, so that they
  blur the same picture and may flow together while they move. At rest each keeps
  its own shape and the gap between them. A joined capsule is one piece of glass
  with its actions in it. On iOS a group is one `GlassEffectContainer`, with a
  `spacing` that does not join shapes at rest. A container round one shape, or round none, is
  allowed when it changes nothing on screen. When only one of two neighbours is
  glass they are not drawn as a group. On the web and on Android a group needs nothing.
- **The page runs under it.** A glass bar at the bottom of a Screen Scaffold, a
  docked Tab Bar and a Toolbar too, lies over the page: the page scrolls under
  it, and can scroll its last part, and whatever has focus, clear of it, as with
  a floating Tab Bar. The bar still covers the home indicator's area when it is docked. The
  same holds for its fallback, so nothing moves when the person changes a system
  setting. The arrow of a Popover is part of its glass.

## Contrast

`tool.mjs check` holds every style, theme and mode to this, and fails what is under it.
There are no warnings: a pair is held to a limit or is not named here. Words are small unless they are at least
24 units, or 18.66 and at least 700 in weight.

- **Small words reach 4.5 : 1** on everything they can stand on.
  - `text`, `textMuted`, `accentText` and `dangerText` are words anywhere, as are `textSoft`, `textStrong` and `link` where a theme has them, so they are held on `bg`,
    `bgSubtle`, `surface`, `surfaceRaised` and `surfaceSunken`.
  - `textSubtle` is a style's faintest text. It is held on the same five grounds wherever a setting
    puts it on words: `color` of Section Header, `valueColor` of List Item, `eyebrowColor` of Page
    Header, and on the bar's own fill `restColor` of Tab Bar. A style whose `textSubtle` is under it uses
    another role there; the role is then for glyphs and marks only.
  - Text with `tone: subtle` draws `textSubtle` in every style, and is held to nothing. It is for words that repeat
    what stands beside them. No sample screen uses it; a caption that says something is `muted`.
  - A label on a fill is held against that fill: `onPrimary`, `onAccent`, `onAccentSoft`, `textInverse` on
    `surfaceInverse`, the `on` role of each status colour, and each status colour on its own soft fill (`dangerText` on `dangerSoft`).
  - The selected label of a Tab Bar, a Navigation Rail and Tabs is held on what its `indicator` draws.
  - On a control's own `surfaceSunken`, which may be see-through, `text`, `textMuted` and `accentText` are held over each of the five grounds, and
    `text` also over `accentSoft` and the soft fill of each status, for a Button in a notice.
  - A placeholder is held at 4.5 : 1 on the fill its field really has, the one of a look, of `tone: quiet` and of a Field Group included, laid over each of the grounds. Through an opaque fill no ground shows, so it is then measured once.
- **Red has two roles.** `dangerText` is for ink: every word and every glyph in the danger tone that does not stand on a
  `danger` fill. That is Text and Icon with `tone: danger`, a `danger` Icon Button, a `danger` Button whose `dangerFill` is not `solid`, a destructive item of a Menu, the error and the
  required mark of a Form Field, the words and the glyph of a danger Tag, Inline Notice, Banner, Status Label or Empty State
  on `dangerSoft` or on a surface, Stat Tile's fall, a failed step and a failed Image, and what has a danger tone in a list or a tree.
  `danger` is for what is painted: fills, the line of a field in error, a bar at the side of a notice, dots, tracks and the marks of a chart. `onDanger` stands on it, and `check` holds that pair.
  A theme sets `dangerText` only where its `danger` cannot be read as a word; otherwise the two are one.
- **A brand colour that is a fill is not changed to make a label readable.** The label takes another role or setting.
- **`primary` is a fill, and is ink only where it can be read.** Where a setting asks for it as the colour of words, a glyph or a line, that is drawn in `primary` when it reaches
  its limit on everything it stands on there, 4.5 : 1 for words and 3 : 1 for a glyph, and otherwise in `accentText`. For a Tab Bar and a Navigation Rail that is the bar's own
  fill, for Tabs and a Date and Time Picker each of the grounds; and a neutral fill on them too, where the item has a neutral `pill` and in the picker. A style that sets such a colour for a bar or for Tabs has to reach the limit with `primary` itself.
- **Large words, and glyphs that nothing else explains, reach 3 : 1.**
- **Lines and shapes: what alone shows a control, or its state, reaches 3 : 1** on each of the five grounds.
  - `borderControl` is the line of a control that is nothing but its line while it is off or empty: an empty Checkbox, an empty
    Radio, the empty ring of a Selectable Card with `selected: check`, an `outlined` or `underlined` field (Text Input, Text Area, Search Field, Select, Input Chips), and the
    cells of a Code Input. Its own fill, `surface`, is one of the grounds. A theme sets it where its `borderStrong` does not reach that, and
    otherwise leaves it out: it is then `borderStrong`, which stays the line of cards and dividers, of an outlined Button and of a mark, and is held to nothing.
  - An `outlined` field is known by its line, its label and its value or placeholder. A `filled` one is known by its label and its placeholder or value, which are
    held as words. Its fill is not held, and neither is a line it has in `border`, because a soft fill is what the style asks for.
  - The line of a chosen Radio or of a Checkbox with `mark: fill`, and a Radio that is one disc, are held in the colour their `onColor` draws. With a check
    mark in it a box is known by the mark. A line round what is selected is `accentText`, which is held as a word.
  - A Switch that is off is known by its thumb: `bg` on its `textSubtle` track.
  - An outlined Button or Chip, a Stepper, a Segmented Control and a Slider are known by their words, glyphs or thumb, and their lines and tracks are held to nothing.
- **Named looks are held to all of it**, one by one, as if the style set the look's values.
- A Tag with `fill` `neutral` or `ghost`, in the style or in a look, has the word of every tone held at 4.5 : 1 on the five grounds, through the grey fill for `neutral`. A style in which one tone falls short does not use that fill.
- **Words on a picture** stand on a shade: the `bg` of the mode they are drawn in at 80%, under all of the words and `sm` round them. `shade: fade` runs it out to nothing over the next `xxl`, away from the edge; `block` ends it there. The words are `text`, the
  caption too. `check` holds `text` on it at 4.5 : 1 over opaque white and opaque black, so over any picture, in every theme and both modes. 76% leaves 4.43 in Wise's Green, dark, and 80% leaves 5.05. A glyph, a dot or a count on a picture has a fill of its own.
- All of this holds at rest. On a solid surface the overlay of a press is not calculated. On glass it is.
- `textDisabled` and what is disabled are held to nothing, nor is a mark that repeats what words say.
- On glass "What is guaranteed" above holds instead.

### Accepted exceptions

The OpenCode style draws a shipped app, and where that app has words in a colour under these limits the style keeps the app's colour.
`accepted.json` lists each one: the pair, the limit, what the app draws there, and for every theme and mode the ratio it was accepted at.

- `check` passes with them and prints them all, so that nobody takes them for readable.
- An entry holds for that ratio only. When a colour changes, its entry is no longer met and `check` fails until someone has looked again.
- Only OpenCode may have entries. A style made after an app that cannot be read takes the nearest colour that can.
- A colour is held on every ground a component can stand on, so an entry may name a ground the app itself never puts it on. It follows from the same colour.
- They are for the app's own values. A colour the app does not have, such as `borderControl`, is chosen so that it passes.
- A setting that offers a colour fainter than `textMuted` is held for every value a style gives it, for itself, for a platform and in a look. The gallery shows such a value in every style, also where it is too faint: there it is an example, and `check` refuses it as soon as that style sets it.
- `textFaint` is the app's colour for a time, a caption or the number of a line. In OpenCode it may stand on those; "The faintest words" holds for every other style.

## Keyboard focus

This holds for every component, on every platform, whenever focus is moved
without a finger: by a hardware keyboard, a remote, switch access or a screen
reader. On a phone that is a Bluetooth keyboard, Full Keyboard Access or Switch
Control on iOS, and a keyboard, Switch Access or TalkBack on Android. A tap
moves no page: the finger is already on the thing.

1. **All of what has focus is in view**, its ring included, as soon as it gets
   focus, and for as long as it has it. Every scroll area round it, the inner
   ones first, moves just enough, at once and without animation. What is already in view does not move. The
   whole shape counts: a List Item and not the button in it, a chip, a field, a
   table header with its column. A Carousel, a Picker's wheel and the pages of an
   Image Viewer are in place at once too when a key moves them, Home and End
   included: nothing in between shows. Their animation is for a finger and a
   pointer.
2. **What lies over a scroll area counts as its edge**: a pinned first column, a
   header that stays, a floating Tab Bar, a Floating Action Button, a Mini
   Player, the on-screen keyboard with what stands on it. The end of a page has room for its last part to come clear of them. A
   Snackbar does not count, because it goes by itself. This holds backwards as
   well as forwards: going back, it is the bar at the top that is in the way.
3. What is larger than the room fills it, from its start. Of a Picker's wheel it
   is the band with the choice that shows.
4. The same holds after a change of size, of text size or of style, when what is
   round it grows or shrinks, as a list that opens above its button, and after
   focus returns from an overlay. When something round it opens, closes or
   changes size with an animation, what has focus is kept in view on every frame
   of it and once more when it has ended, also when focus came there while it
   was running. With reduced motion that is at once. Only the person's own
   scrolling ends this, by wheel, finger or key: once it has left what has focus
   out of view, or cut off, nothing pulls them back, whether something opens or
   the size changes, until they scroll all of it into view again or focus moves.
   A scroll made while something is still moving counts too. After a change of
   size this holds also when the page is laid out anew for it: what they were
   reading stays at the top, and focus stays where it was, out of view. When the new layout is too short for that it stops at its
   end, but the place is kept: back in the first size it is where it was. Only
   the person's own scrolling makes a new place.
5. **An overlay that cannot show all of its content scrolls.** Its title and its
   actions stay in place. When that leaves less than 2 times `touch` for the
   content, all of the overlay scrolls, title and actions too.
6. While the first control of that content is out of sight at its top, or there
   is none, the part that scrolls is a stop of its own, before the controls, and
   the arrows scroll it. So the words above a control can be read first. A
   screen reader reads them anyway and needs no such stop.
7. **What is not drawn cannot have focus**, and takes no key and no tap: an
   action under a closed row, a closed pane, the rows of a closed branch, a bar
   that is hidden or that the on-screen keyboard covers. Before a part that has focus goes, focus moves to what
   brought it or takes its place: the row, the divider, the branch, the button.
   When a Snackbar's action is used, focus goes back to where it was.
8. **Where nothing takes its place, focus goes to the next control after it in
   reading order, or to the one before it when there is none after.** It stays on
   the same screen or in the same overlay; without any control there it goes to
   the scroll area. This holds for everything that dismisses itself or is taken
   away: a Banner, an Inline Notice, the last notice of a Status Stack, a row or
   a card that is removed. It holds for a change of size too. Where a component
   has a better place, its own reading says which.

## What a host app can ask of a screen reader

What a component is to a screen reader is the library's: its role, whether a title is a heading, whether rows are counted, and which actions it offers. That is the same in every style, and a new screen leaves it as it is.
An app that moves finished screens onto the library may have been heard otherwise before. It can keep that reading through the parameters below. They are the caller's: no style sets them, they change nothing that is drawn, and left out, the library's own reading holds.

| Component | Parameter | What it asks for | Platform |
|---|---|---|---|
| Empty State | `titleIsHeading: false` | The title is plain text and no heading | iOS, Android |
| Tag | `isReadAsText: true` | A screen reader frames the words, and not the whole tag. What it says is the same | iOS |
| Selectable Card | `checkAccessibilityLabel` on iOS, `markLabel` on Android | Words for the check mark of `mark: check`, besides the card being selected | iOS, Android |
| Selectable Card | `role` | Another role than radio button, such as button. An option card of the app's is a Selectable Card too | Android |
| Action Tile | `role` | Another role than button, or none | Android |
| Tree Row | `offersExpand: false` | No actions of its own to expand and to collapse a branch. A tap still does it, and whether it is open is still said | Android |
| Segmented Control | `segmentRole` | Another role for each segment than radio button, or none | Android |
| Chips | `role: none` of a chip, `DSChipRole.none` | The chip has no role | Android |
| List Group | `countsRows: false` | Neither how many rows there are nor which one this is | Android |

## Sample pictures

Three invented drawings, 4 by 3, in two colourings each make six pictures.
Every picture has four colours: sky, light, far and near. The even ones are
mirrored left to right. A picture's sky is the colour to give a Screen
Scaffold's `wash` behind it. An Image or Avatar without a source of its own
shows `sample:1` in specimens. The picture fills its box as any picture does,
`cover` cropping from the centre.

The sky fills the whole 400 by 300 grid. The parts are drawn on it in the order
given, in SVG path syntax; all paths are filled and none has a stroke.

**Hills under a sun**, `sample:1` and `sample:2`:

1. Light, a circle of radius 34 at 290, 80:
   `M256 80a34 34 0 1 0 68 0a34 34 0 1 0-68 0z`
2. Far: `M0 190 120 80l100 100 60-50 120 100v70H0z`
3. Near: `M0 240q100-60 200-10t200-20v90H0z`

**A shore under a crescent moon**, `sample:3` and `sample:4`:

1. Light, the moon: `M250 45a50 50 0 1 0 50 50a40 40 0 1 1-50-50z`
2. Far, the sea: `M0 205h400v95H0z`
3. Near, the beach: `M0 270q110-45 230-20t170-40v90H0z`

**Rows of blocks with lit windows**, `sample:5` and `sample:6`. The light is
drawn last here, on top of the near blocks:

1. Far: `M0 150h70v-50h80v70h60V80h90v60h100v160H0z`
2. Near: `M0 220h50v-60h90v90h70v-70h80v40h50v-70h60v150H0z`
3. Light, six windows: `M70 180h18v18H70zM102 180h18v18h-18zM70 212h18v18H70zM230 200h18v18h-18zM252 232h18v18h-18zM361 172h18v18h-18z`

A mirrored picture mirrors every part about x = 200.

| Source | Sky | Light | Far | Near |
| --- | --- | --- | --- | --- |
| `sample:1` | `#9CC4D9` | `#F8DC8C` | `#6B9A9A` | `#3F6B62` |
| `sample:2` | `#2B2D5B` | `#F2A65A` | `#5B4B8A` | `#1F1D3D` |
| `sample:3` | `#F4B183` | `#FFF1C1` | `#C8553D` | `#6B2D2A` |
| `sample:4` | `#D9D9D6` | `#FFFFFF` | `#9AA5A8` | `#55626A` |
| `sample:5` | `#F3E9C6` | `#F08A4B` | `#8FB36B` | `#2F6B4F` |
| `sample:6` | `#101A33` | `#E8ECF5` | `#24345C` | `#0A1022` |

## Custom drawing

Settings cover most differences. When a style needs a component drawn in a
way no setting describes, it names a renderer:

```json
"slider": { "renderer": "acme.slider" }
```

Each platform keeps a registry from renderer key to drawing code. The
component passes the renderer its configuration (variant, state, content,
resolved settings) and the renderer draws it. `renderers.md` describes each one. A key the platform does not
know falls back to the default drawing, so a style file never breaks a
renderer that has not caught up. Behaviour, accessibility and the public
interface stay with the component; a renderer only draws.

## Waves

`wave` in the catalogue orders the work. Wave 1 and 2 components are built on
every renderer. A wave 3 component has its contract here and shows as
"Planned" in the playgrounds until someone builds it. There is none today.

## Rules for renderers

- Public names match the catalogue: `DS` + the title without spaces
  (`DSListItem`), variant and state names as written here.
- No raw colour, size, radius, font or duration in a component. Read the
  style. A number that has no token (an icon's internal geometry, a 1:1
  ratio) is fine.
- Layout uses start and end, never left and right, so right-to-left works.
- Every interactive component meets the `touch` size, has an accessibility
  label and role, and supports the system text size.
- Changing style, theme or light and dark at runtime redraws everything with
  no restart.

### Open differences

Where the renderers draw something differently and no rule above decides it. Each stays as it is until the owner decides,
since a decision changes how OpenCode or Hex looks on one side. A decided one leaves this list and becomes a rule.

| Component | What each renderer draws | Recommended |
| --- | --- | --- |
| Avatar, the initials of `xl` and `xxl` | The size is that of `title` and `display` everywhere. **Web:** their weight, tracking and case too; in Hex 600. **iOS and Android:** the weight, tracking and case of the setting `text`; in Hex 500 | As iOS and Android: a larger Avatar is the same Avatar |
| Charts, a `bar` or a `band` without any label, with `labelRoom: auto` | **Web and iOS:** no room for the line of labels. **Android:** the room stays, so the chart is one line of `labelText` and `xs` taller. OpenCode sets `needed` and is the same everywhere | As the web and iOS |
| Modal, `titleAlign: center` with a labelled Button as `action` | **Web:** in the middle of what the two sides leave, so beside the middle of the bar. **iOS and Android:** in the middle of the bar, moved only as far as the wider side pushes it. OpenCode and Hex start the title at the side and do not show it | As iOS and Android |
| Stat Tile, the digits of the value | **Android and web:** of one width, in every style. **iOS:** the face's own, so a number can be a little narrower and moves as it changes, unless the caller passes `valueDigits: tabular`. The app does, so OpenCode is the same everywhere | As Android and the web |
| Tag with the `full` radius and words on two lines, as in OpenCode at 200% text on a narrow phone | **Web:** a pill still, whose corners reach up to 1.1 units into the words. **iOS and Android:** not measured | "A pill round several lines" for a Tag too |

## Shipped styles

| Style | Basis | Notes |
| --- | --- | --- |
| OpenCode | OpenCode Mobile's own tokens | Five themes |
| Hex | Hex Code's own tokens, tuned against its screens | Two themes |
| Linear | The look of the Linear mobile app: colours from linear.app's stylesheet, sizes, shapes and the dark greys measured on screenshots of the Android app | Dark is the app's look. Light uses the site's light colours and is partly our estimate. In light `textSubtle` and `textMuted` are one tone (1.00 : 1 between them), because the fainter grey could not be read: size and weight tell them apart there. In dark they are two |
| Spotify | The look of the Spotify mobile app: colours, radii and type sizes from the web player's stylesheet, layout, some sizes, the small bold text and the fills on dark measured on screenshots of the Android app | The app is dark only. The light half is our own |
| Wise | The look of the Wise mobile app: colours, type and radii from Wise's published Neptune tokens and components, layout, the Tab Bar, the size of names and amounts, and the dark page and surface colours measured on screenshots of the Android app | Two themes, each light and dark |
| Reddit | The look of the Reddit mobile app: colours, type sizes, control sizes and most radii as that app defines them, layout and image corners from public pictures of it | One theme, light and dark. Motion and elevation are our own. In light the orange is a shade darker as words, to be read on the grey blocks |
| Bolt | The look of the Bolt mobile app: colours, type sizes, control heights and radii as that app defines them, layout from public pictures of it | One theme, light and dark. Motion, elevation and focus are our own; one red is a shade darker to be read on its soft fill |
| Trade Republic | The look of the Trade Republic mobile app: colours, type sizes, weights, spacing and page edge as that app defines them, button and row sizes measured on public pictures of it | One theme, light and dark; dark was not checked against a picture. Its pale greys, and green, orange and red as words, are darker here in light so that they can be read. Motion, elevation and focus are our own |
| Zalando | The look of the Zalando mobile app: colours for light and dark, type sizes, weights, spacing, radii and control heights as that app defines them, layout from public pictures of it | One theme, light and dark; dark was not checked against a picture. The accent is black and the primary is the orange. The orange is a fill only: as a small word it cannot be read on white, so the current place is black with a filled glyph where the app has it in orange. In dark, red words are lighter than the app's red. Status colours other than red, elevation, motion and focus are our own |

**Where OpenCode takes the library's own drawing.** OpenCode draws a shipped app, and what the style says is what that app shipped with. For these the owner decided that the app
follows the library instead, so the style says nothing about them and no value for them comes back:

- Split Button: `joined`, one shape with a line in it, and not two halves with a gap between them;
- Swipe Actions: a drag past the last action is followed by an eighth, on iOS and Android;
- List Item: the chevron of its rows is `iconSm`. Selectable Card: the check mark is `iconMd`;
- Tree Row: a dimmed row is as strong as what is disabled. Top Bar: on glass a disabled button is as "Glass" says;
- Modal, `kind: centered`: its width, the room inside it and the place of its close button;
- Menu: a destructive item is in `dangerText`.

Every style but OpenCode and Hex is here to show how far a style can move. They
carry values only: colours, sizes, weights, radii and spacing. No logo, icon,
image or font file comes from those apps, their typefaces are approximated
with the platform fonts, and this project is not affiliated with or endorsed
by them.

## Adding a style

1. Copy an existing `styles/<id>.json`, change `id`, `name` and `blurb`.
2. Fill every colour role for `light` and `dark` in each theme.
3. Set the token scales, then override component settings where the defaults
   do not give the look.
4. Add the id to `styles/manifest.json`. Screens that follow its app go into `screens.md` and `screens.json`, in a group of their own.
5. Run `node scripts/design-system/tool.mjs sync` and `check`.
6. Add it to "Shipped styles" above.

No native or web code changes unless the style names a new renderer.

## Adding a component

1. Add its entry to `catalog.json`: group, wave, summary, variants, states,
   content, settings with defaults, and `looks` when a style may want a second look of it. A new glyph goes through
   `scripts/design-system/icons.mjs`. What a platform does not draw yet goes on its list: `library/pending.mjs` on the web, `CatalogPending` in the tests of
   the apps. The coverage tests let a name on the list pass and fail one that is drawn after all, so whoever draws it takes it off.
2. Add a reading above for anything the catalogue leaves open.
3. Build it on Android, iOS and the web, reading only those settings.
4. Add its playground page on all three, with the same extra examples
   (`playground.md`, "Components").
5. Set its settings in each style where the default is wrong for that look.
6. Run `node scripts/design-system/tool.mjs sync` and `check`.
