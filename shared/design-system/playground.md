# Playgrounds

What the three playgrounds (the web gallery's Library section, the Android app
and the iOS app) share, so a person who knows one finds the same things in the
others. The look of each playground's own bars is free; what follows is not.

## Areas

Foundations, Components, Screens, Compare, in that order.

## Style, theme and mode

- The style, the theme and the mode are each shown by name and each change
  with one tap: style as Chips, theme as a Select that is hidden when the
  style has one theme, mode as one button that switches light and dark
  (`sun` and `moon`). The web labels them "Style", "Theme" and "Mode".
- Changing any of them keeps the page, its scroll position and everything the
  person did on it: text typed, controls changed, the overlay that is open.
- What was done on a page never depends on the window: resizing it or turning
  the phone keeps all of it too.
- A sample screen has a "Reset" button (`refresh`) beside these controls. It
  puts the screen back in its first state. Leaving the screen does the same.

## Foundations

Every colour swatch shows its role name and its value (`#RRGGBB`) and has a
`border` hairline, so a swatch close to the page colour is still seen. A text
role (`text`, `textMuted`, `textSubtle`, `accentText`) also shows its contrast
against `bg`, as "4.6 : 1".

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
     component with a single state shows that one.
  3. **Settings**: one row per setting, in the catalogue's order: its name, the
     current style's value, what a token step comes to (`md`, "12") and whether
     the style sets it or it is the default. The web then draws every value of
     each setting; the other two need not.
- Specimens that hug their content flow in rows, `lg` apart; one that fills its
  width takes a line of its own. A specimen in an `inverse` tone sits on
  `surfaceInverse`. The page has nothing else: what a component accepts is read
  off the captions. A planned component's page shows its variants, states and
  content as words.
- Under the title sits a row of jump Chips, "Variants", "States", "Settings",
  that stays in view while the page scrolls, and a "Compare" button that opens
  Compare on this component.
- The last specimen can scroll clear of anything that floats over the page.

## Compare

- A window at least 700 units wide shows every style in columns, 300 units
  each, scrolling sideways, each column's style and theme name staying in view
  at its top.
- A narrower window shows two styles, A and B. One row holds two Selects that
  choose them (A starts as the current style, B as the next in the list) and a
  Segmented Control with the two style names that picks which one is drawn,
  full width. Where that does not fit on one line, as on a phone, the switch
  moves to a line of its own below, across the full width, and the Select for
  what is compared may join the other two on the line above it. Switching keeps
  the scroll position, so the same specimen stays under the thumb.
- What is compared is chosen with a Select: "Overview" or any built component.
  A component shows its page's Variants and States, in the same blocks and with
  the same captions.
- The current style draws in its current theme, every other style in its first.
  Mode is shared. Choosing A or B does not change the current style. Choosing
  the style the other one has swaps the two. Changing the current style with the
  Style control makes it A.
- In the columns every style keeps its own state. In the narrow window A and B
  are one page seen in two styles, so a switch turned on in A is on in B.
- The narrow window opens with what was done in the column of the style it
  shows, and works on a copy of it. Going back to columns, the style that was
  shown last gets that copy, if anything was done in it. Every other column is as
  it was left, however often A and B were switched.
- Overview is the same list everywhere, top to bottom: Buttons primary
  "Continue" and secondary "Cancel" in a row; Text Input, label "Email", value
  "robin@example.com"; Search Field, placeholder "Search routes"; a row of
  Switch on, Checkbox checked and Radio selected; Chips "All" (selected),
  "Nearby", "Saved"; Segmented Control "Day", "Week" (selected), "Month"; a
  List Group of two List Items, "Harbour and back" / "4.2 km · 52 min" with a
  chevron and "Notifications" with a Switch; a Card, title "Morning loop",
  body "A flat walk along the river.", Button "Start"; Tags neutral "Draft",
  success "Done", danger "Late"; Snackbar "Route saved", action "Undo".
- Overview has no captions or headings. Its ten parts are `xl` apart, `lg` in
  from the edges, and each takes the full width except the two Buttons, the row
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
  a column 402 units wide and at most 874 tall, centred, with a `border`
  hairline around it, so it is judged at the size it was made for. Its overlays
  stay inside the column.
- **On the web** a screen with two forms has a control "Size" with "Phone" and
  "Wide". The wide one is a frame of 1194 by 834 units with a status strip of 24,
  under the page's title and across the page, and the style controls go to the
  bar at the top. It is scaled down to fit the window in both directions, to half
  its size at the least. A window under 900 units has no "Size": it shows the
  phone form and says that the wide one needs a window at least 900 units wide.
  Compare styles draws the chosen form for every style, and the Screens page the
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

- On a window at least 900 units wide the page title and the controls sit in
  a column beside the phone frame, and the frame is scaled down when needed so
  the whole phone, with anything a tap shows inside it, fits in the window
  without scrolling.
- On a narrower window, or when the controls would not fit on one line (large
  text), they collapse into one labelled "Settings" button that opens them as
  a panel. On a sample screen the panel also holds "Reset", which closes it, and
  "Compare styles", and the page shows the screen's title, in the `title`
  role and without its description, so the phone frame starts high. While the
  panel is open Tab stays in it and its button, and Escape closes it and returns
  focus to the button.
- Nothing reaches past the window's edge at 390 units wide and 200% text, page
  titles use the `title` role under 900 units so they do not break inside a
  word, and the bar that stays in view takes at most a quarter of the height.
- Only the web has "Compare styles" on a sample screen. In the apps, switching
  the style on the screen itself shows the same; Android's Screens page also
  lists every screen side by side in all styles. On the web it shows the screen
  in every style side by side on a window at least 900 units wide. On a narrower
  one it has Compare's A and B, with the phone frame as wide as the window
  allows.
- Opening a page moves focus to its heading, and a jump Chip moves it to the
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
