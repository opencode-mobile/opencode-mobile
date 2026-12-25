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
  group, "Planned", at the end, closed until opened.
- A component page has the same sections in the same order everywhere:
  **Variants** (one block per variant axis, in the catalogue's order),
  **States** (the catalogue's states, in its order, on the default variant),
  **Settings** (what the current style sets for this component). The web's
  specimens inside a section are the reference for the other two.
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
  full width. Switching keeps the scroll position, so the same specimen stays
  under the thumb.
- What is compared is chosen with a Select: "Overview" or any built component.
  A component shows its page's Variants and States.
- Overview is the same list everywhere, top to bottom: Buttons primary
  "Continue" and secondary "Cancel" in a row; Text Input, label "Email", value
  "robin@example.com"; Search Field, placeholder "Search routes"; a row of
  Switch on, Checkbox checked and Radio selected; Chips "All" (selected),
  "Nearby", "Saved"; Segmented Control "Day", "Week" (selected), "Month"; a
  List Group of two List Items, "Harbour and back" / "4.2 km · 52 min" with a
  chevron and "Notifications" with a Switch; a Card, title "Morning loop",
  body "A flat walk along the river.", Button "Start"; Tags neutral "Draft",
  success "Done", danger "Late"; Snackbar "Route saved", action "Undo".

## Web only

- On a window at least 900 units wide the page title and the controls sit in
  a column beside the phone frame, and the frame is scaled down when needed so
  the whole phone, with anything a tap shows inside it, fits in the window
  without scrolling.
- On a narrower window, or when the controls would not fit on one line (large
  text), they collapse into one labelled "Settings" button that opens them as
  a panel. Nothing reaches past the window's edge at 390 units wide and 200%
  text, and the bar that stays in view takes at most a quarter of the height.
