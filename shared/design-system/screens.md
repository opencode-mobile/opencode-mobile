# Sample screens

The playgrounds show these screens so a style can be judged on whole pages,
not single components. Every renderer builds the same screens with the same
text, from library components only, top to bottom as listed. The app is
invented: Trail, for planning walks. Nothing here is real data.

Ids are used in links and captures as `screen:<id>`.

## `signIn`: Sign in

Screen Scaffold, no top bar, content centred in a Readable Column.

1. Icon `pin` (large, accent tone), then Text display "Trail", Text body muted "Plan a walk, bring a friend."
2. Inline Notice, tone `danger`, title "That password is not right", body "Try again or reset it."
3. Form Field "Email" with Text Input (kind `email`, leading icon `mail`), value "sam@example.com".
4. Form Field "Password", requirement `required`, helper "At least 10 characters", with Text Input (kind `secure`, leading icon `lock`), state `error`.
5. Checkbox, checked, "Keep me signed in".
6. Button primary, width `fill`, "Sign in". Button secondary, width `fill`, leading icon `globe`, "Continue with a passkey".
7. Link standalone "Forgot your password?"

## `home`: Routes

Screen Scaffold with Top Bar (size `large`, title "Routes", action Icon Button `bell` with a Badge dot) and Tab Bar (Routes `pin` selected, Saved `bookmark`, Stats `chart` with Badge count 3, Profile `user`). Floating Action Button `plus`, extended, "New route".

1. Search Field, placeholder "Search routes".
2. Chips, single selection, scrolling: "All" selected, "Nearby", "Under 1 hour", "Dog friendly", "Step free".
3. Section Header "This week" with action link "See all".
4. Card, media on top (Image, ratio `wide`), title "Morning walk", body "Three stops along the river, about forty minutes at an easy pace.", then a row of Tags: "Easy" success, "4.2 km" neutral, "New" accent. Actions: Button compact secondary "Save", Button compact primary "Start".
5. Card, emphasis `raised`, no media, title "Old town loop", body "Cobbled lanes and two viewpoints.", Tags "Steady" warning, "6.8 km" neutral; an Avatar row of three initials "AL", "MK", "JO" and Text caption "3 friends walked this".
6. Section Header "Saved".
7. List Group with three List Items, two lines each, leading icon `pin`, trailing chevron: "Harbour and back" / "2.9 km, 35 min"; "Hill path" / "5.1 km, 1 h 20 min"; "Canal at dusk" / "3.6 km, 45 min".

## `route`: Route detail

Screen Scaffold with Top Bar (leading `back`, title "Morning walk", actions Icon Button `share`, Icon Button `more`) and a bottom Toolbar holding a Button Group, distribution `fill`: Button secondary "Save for later", Button primary with leading icon `play` "Start walk".

1. Image, ratio `wide`.
2. Text title "Morning walk"; Status Label success "Open now"; Tags "Easy" success, "Dog friendly" info.
3. Grid of two Stat Tiles: "4.2 km" / "Distance"; "42 min" / "Time", trend `up`, delta "3 min faster".
4. Meter, kind `segments`, label "Shade", value 0.6.
5. Section Header "Stops".
6. Step List, vertical: "Old bridge" done, "Market square" current, "Boathouse" upcoming.
7. Section Header "Details".
8. List Group of Key Value Rows: "Surface" / "Paved"; "Climb" / "38 m"; "Best light" / "Before nine".
9. Accordion, two items: "Getting there" (expanded, body "Tram 4 stops at the bridge. Bike racks are on the north side."), "Accessibility" (collapsed, body "Level paths and two benches.").
10. Code Snippet, block: `trail://route/morning-walk`.

## `stats`: Stats

Screen Scaffold with Top Bar (title "Stats") and the same Tab Bar as `home`, Stats selected.

1. Banner, tone `info`, message "You are 2 walks from your monthly goal.", action button "View goal".
2. Segmented Control, width `fill`: "Week" selected, "Month", "Year".
3. Grid of four Stat Tiles: "18.4 km" / "Distance", trend `up`, delta "+12%"; "5" / "Walks"; "3 h 40 min" / "Moving time"; "212 m" / "Climb", trend `down`, delta "-8%".
4. Card: Text heading "Monthly goal", Progress Bar determinate value 0.75, Text caption "9 of 12 walks".
5. Card: a row with Progress Ring medium value 0.4 label "40%", and Text heading "Weekly streak" over Text caption "2 of 5 days".
6. Section Header "Recent".
7. List Group of three List Items, two lines, trailing value: "Morning walk" / "Today" / "4.2 km"; "Hill path" / "Monday" / "5.1 km"; "Canal at dusk" / "Last week" / "3.6 km".
8. Empty State, kind `empty`, icon `inbox`, title "No shared walks yet", body "Invite a friend to see their walks here.", action "Invite".

## `settings`: Settings

Screen Scaffold with Top Bar (leading `back`, title "Settings").

1. List Item, two lines, leading Avatar initials "SR", title "Sam Rivera", subtitle "sam@example.com", trailing chevron.
2. Section Header "Walking". List Group: List Item "Units" trailing value "Kilometres"; List Item "Voice guidance" trailing Switch on; List Item "Pause at crossings" trailing Switch off.
3. Section Header "Pace". Slider, stepped, 5 steps, value at step 3. Stepper, value 4, with Text caption "Rest stops".
4. Section Header "Map style". Radio Group, stack: "Standard" selected, "Satellite", "Terrain".
5. Section Header "Notifications". Checkbox checked "Weekly summary"; Checkbox unchecked "Friend activity"; Checkbox indeterminate "Route updates".
6. Form Field "Home area" with Select, value "Riverside". Form Field "About you", requirement `optional`, with Text Area, placeholder "Tell friends what you like to walk".
7. Inline Notice, tone `warning`, title "Location is off", body "Turn it on to record walks.", action link "Open settings".
8. Button Group, stack, fill: Button secondary "Sign out", Button danger "Delete account".

## `overlays`: Overlays

The `route` screen dimmed by the scrim, with these shown open. Each renderer may offer one overlay at a time through a control; captures use the bottom sheet.

- Bottom Sheet, detent `content`, title "Share route": Menu-style rows as List Items with leading icons: `copy` "Copy link", `send` "Send to a friend", `download` "Save offline"; then Button primary fill "Done".
- Dialog, kind `destructive`, title "Delete this route?", body "Your notes and photos for it are deleted too.", actions "Cancel" and "Delete".
- Menu: "Rename" `edit`, "Duplicate" `copy`, "Share" `share`, then a section break and "Delete" `trash` as a danger item.
- Snackbar, tone `success`, message "Route saved", action "Undo".
- Tooltip on the share button: "Share route".
