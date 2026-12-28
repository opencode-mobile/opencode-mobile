# Sample screens

The playgrounds show these screens so a style can be judged on whole pages,
not single components. Every renderer builds the same screens with the same
text, from library components only, top to bottom as listed. The app is
invented: Trail, for planning walks. The reference screens at the end have
invented content of their own. Nothing here is real data.

Ids are used in links and captures as `screen:<id>`.

**Groups.** `screens.json`, beside this file, lists every screen as data: its `id`, `title` and `group`. A group is
`generic`, the screens of the invented app, or the id of the style whose app the screen follows. Nothing reads
the group off the id. A screen of a style's group also has the `mode` to judge it in, and `theme` where the screen names one. `wide: true` marks a screen with two forms, and `webOnly: true` one that only the web draws. The
order in the file is the order within a group. "Screens" in `playground.md` says how the groups are shown.
`tool.mjs check` fails when this file and `screens.json` disagree on a title, a style, a mode, a theme or on what is drawn on the web only.

| Group | Screens |
| --- | --- |
| Generic | `signIn`, `home`, `route`, `stats`, `guide`, `walks`, `plan`, `settings`, `offline`, `photos`, `verify`, `saved`, `overlays` |
| Hex | `refHex` |
| Linear | `refLinear`, `refLinearReviews`, `refLinearIssues`, `refLinearInbox`, `refLinearHome`; web only: `refLinearIssue`, `refLinearProperties`, `refLinearChat` |
| Spotify | `refSpotify`, `refSpotifySearch`, `refSpotifyHome`; `refSpotifyMix`, `refSpotifyPlaying`, `refSpotifyLiked`, `refSpotifyCreate` (web only) |
| Wise | `refWise`, `refWiseRecipients`, `refWiseHome`, `refWiseCurrency`, `refWiseInterest`; `refWisePayments`, `refWiseConsent`, `refWiseIntro`, `refWiseGuide`, `refWiseAccount` (web only) |
| Reddit | `refRedditFeed`, `refRedditThread`, `refRedditSearch`, `refRedditProfile`, `refRedditActivity` (web only) |
| Bolt | `refBoltHome`, `refBoltChoose`, `refBoltRide`, `refBoltActivity`, `refBoltAccount`, `refBoltRoute` (web only) |
| Trade Republic | `refTradeRepublicHome`, `refTradeRepublicItem`, `refTradeRepublicLog`, `refTradeRepublicBrowse`, `refTradeRepublicProfile`, `refTradeRepublicPin` (web only) |
| Zalando | `refZalandoHome`, `refZalandoFind`, `refZalandoList`, `refZalandoBoards`, `refZalandoAccount`, `refZalandoItem`, `refZalandoGrid` (web only) |

## `signIn`: Sign in

Screen Scaffold, no top bar, content centred in a Readable Column, `narrow`.

1. Page Header, `large`, icon `above`: `pin`, title "Trail", subtitle "Plan a walk, bring a friend."
2. Inline Notice, tone `danger`, title "That password is not right", body "Try again or reset it."
3. Form Field "Email" with Text Input (kind `email`, leading icon `mail`), value "sam@example.com".
4. Form Field "Password", requirement `required`, helper "At least 10 characters", with Text Input (kind `secure`, leading icon `lock`), state `error`.
5. Checkbox, checked, "Keep me signed in".
6. Button primary, width `fill`, "Sign in". Button secondary, width `fill`, leading icon `globe`, "Continue with a passkey".
7. Link standalone "Forgot your password?"

## `home`: Routes

Screen Scaffold with Top Bar (size `large`, title "Routes", action Icon Button `bell` with a Badge dot) and Tab Bar (Routes `pin` selected, Saved `bookmark`, Stats `chart` with Badge count 3, Profile `user`). Floating Action Button `plus`, extended, "New route".

1. Search Field, placeholder "Search routes".
2. Edge to Edge, `scroll`: Chips, single selection, scrolling: "All" selected, "Nearby", "Under 1 hour", "Dog friendly", "Step free".
3. Section Header "This week" with action link "See all".
4. Card, media on top (Image, ratio `wide`), title "Morning walk", body "Three stops along the river, about forty minutes at an easy pace.", then a row of Tags: "Easy" success, "4.2 km" neutral, "New" accent. Actions: Button compact secondary "Save", Button compact primary "Start".
5. Card, emphasis `raised`, no media, title "Old town loop", body "Cobbled lanes and two viewpoints.", Tags "Steady" warning, "6.8 km" neutral; a row, `sm` apart, of an Avatar Group, small, initials "AL", "MK", "JO", names "Alma", "Mika", "Jo", and Text caption "3 friends walked this".
6. Section Header "Saved".
7. List Group with three List Items, two lines each, leading icon `pin`, trailing chevron: "Harbour and back" / "2.9 km, 35 min"; "Hill path" / "5.1 km, 1 h 20 min"; "Canal at dusk" / "3.6 km, 45 min". Each has the Context Menu `saved`: "Start walk" `play`, "Share" `share`; "Remove" `trash`, danger.

The overlay `newRoute` is a Modal, leading `close`, title "New route", foot action "Create route". Its content, `lg` apart:

1. Form Field "Name" with an empty Text Input, placeholder "Sunday loop".
2. Form Field "Friends", requirement `optional`, with Input Chips: "Alma", "Mika", placeholder "Add a friend".
3. Section Header "Pace". Picker, kind `list`, accessibility label "Pace": "Easy" / "Plenty of stops"; "Steady" / "About four kilometres an hour", selected; "Brisk" / "Few stops".
4. Section Header "Length". Picker, kind `wheel`, accessibility label "Length": "30 min", "45 min", "1 hour" selected, "1 h 30 min", "2 hours", "3 hours", "Half a day".

## `route`: Route detail

Screen Scaffold with Top Bar (leading `back`, title "Morning walk", actions Icon Button `share`, Icon Button `more`) and a bottom Toolbar holding a Button Group, distribution `fill`: Button secondary "Save for later", Button primary with leading icon `play` "Start walk".

1. Image, ratio `wide`.
2. Page Header, title "Morning walk", its content a Status Label success "Open now" and, `sm` under it, Tags "Easy" success, "Dog friendly" info.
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

1. Edge to Edge, `plain`, `flush` `top`: Banner, tone `info`, message "You are 3 walks from your monthly goal.", action button "View goal".
2. Segmented Control, width `fill`: "Week" selected, "Month", "Year".
3. Grid of four Stat Tiles: "18.4 km" / "Distance", trend `up`, delta "+12%"; "5" / "Walks"; "3 h 40 min" / "Moving time"; "212 m" / "Climb", trend `down`, delta "-8%".
4. Card "Distance by day": Charts, kind `bar`, `showValue`, summary "18.4 km in five walks, most of it on Monday": "Mon" 5.1, "Tue" 2.9, "Wed" 0, "Thu" 3.6, "Fri" 2.6, "Sat" 4.2 chosen, "Sun" without a value; each in words as "5.1 km".
5. Card "Climb by week": Charts, kind `sparkline`, summary "212 m this week, 8% less than last week": 148, 176, 160, 205, 190, 221, 230, 212; labels "7 weeks ago" to "2 weeks ago", "Last week" and "This week"; in words "148 m".
6. Card "Speed by day": Charts, kind `band`, high text "5.9", low text "3.2", summary "Between 3.2 and 5.9 km/h": "Mon" 3.8 to 5.2, "Tue" 4.1 to 5.6, "Wed" without a value, "Thu" 3.2 to 4.9, "Fri" 3.9 to 5.1, "Sat" 4.3 to 5.9 chosen, "Sun" without a value; in words "3.8 to 5.2 km/h".
7. Card "What you walked on": Charts, kind `proportion`, summary "Half of it on paths": "Path" 9.2, "Street" 5.1, "Forest" 2.8, "Beach" 1.3; in words "9.2 km".
8. Card: Text heading "Monthly goal", Progress Bar determinate value 0.75, Text caption "9 of 12 walks".
9. Card: a Split Row. Start: one item, a row, `lg` apart, with Progress Ring medium value 0.4 label "40%", and Text heading "Weekly streak" over Text caption "2 of 5 days". End: Icon Button tertiary compact `info` "About the streak".
10. Section Header "Recent".
11. List Group of three List Items, two lines, trailing value: "Morning walk" / "Today" / "4.2 km"; "Hill path" / "Monday" / "5.1 km"; "Canal at dusk" / "Last week" / "3.6 km".
12. Empty State, kind `empty`, icon `inbox`, title "No shared walks yet", body "Invite a friend to see their walks here.", action "Invite".

The overlay `streak` is a Popover on "About the streak", edge `below`, align `end`, with the same label: Text bodyStrong "Weekly streak", Text caption muted "Walk on five days of a week to keep it going. A day counts from one kilometre.", Link standalone "Change the goal", `sm` apart.

The charts have the label of their Card.

**Items 3 to 7 follow the period.** Above is the week, the first state. Under
"Month" and "Year" the tiles, the titles, the summaries and the points are the
ones below; everything else in those items, and all other items, stay as they
are. Today is Saturday 14 June 2025, so later weeks and months are points
without a value. The weeks of June are named by their days, "1", "2–8", "9–15",
"16–22", "23–29" and "30"; the months are "Jan" to "Dec".

| Item | Month | Year |
| --- | --- | --- |
| 3 | "42 km" / "Distance", trend `down`, delta "-20%"; "9" / "Walks"; "8 h 25 min" / "Moving time"; "538 m" / "Climb", trend `down`, delta "-12%" | "209.5 km" / "Distance"; "47" / "Walks"; "41 h 50 min" / "Moving time"; "2744 m" / "Climb"; no trends |
| 4 | "Distance by week", summary "42 km in nine walks, most of it this week": 7.2, 16.4, 18.4 chosen, then three without a value | "Distance by month", summary "209.5 km in 47 walks, most of it in May": 21.5, 24.8, 30.6, 38.2, 52.4, 42 chosen, then six without a value |
| 5 | "Climb by month", summary "538 m this month, 12% less than last month": 318, 262, 290, 355, 402, 548, 611, 538; labels "7 months ago" to "2 months ago", "Last month" and "This month" | "Climb by year", summary "2744 m so far this year, 4120 m in all of last year": 2860, 3240, 3610, 4120, 2744; labels "4 years ago" to "2 years ago", "Last year" and "This year" |
| 6 | "Speed by week", high text "5.9", low text "3.2", summary "Between 3.2 and 5.9 km/h": 3.6 to 5.2, 3.4 to 5.7, 3.2 to 5.9 chosen, then three without a value | "Speed by month", high text "6.1", low text "3.1", summary "Between 3.1 and 6.1 km/h": 3.4 to 5.3, 3.5 to 5.4, 3.3 to 5.6, 3.3 to 5.8, 3.1 to 6.1, 3.2 to 5.9 chosen, then six without a value |
| 7 | "What you walked on", summary "Nearly half of it on paths": 19.6, 12.3, 6.9, 3.2 | "What you walked on", summary "Two fifths of it on paths": 88.4, 55.6, 44.2, 21.3 |

## `guide`: Guide

Screen Scaffold with Top Bar (leading `back`, title "Guide", action Icon Button `share` "Share"). Its content is one Rendered Markdown, image label "Image", with the document `guide` of `samples/markdown.json`. It holds every block and inline there is.

## `walks`: Walk log

Screen Scaffold with Top Bar (leading `back`, title "Walk log", action Icon Button `filter` "Filter").

1. Text caption muted "16 walks, 77.0 km".
2. Table, accessibility label "Walks", every column sortable, sorted by Date, `descending`. Columns: "Walk", "Date", then as numbers "Distance", "Time", "Climb", "Speed". A row is the name, day, kilometres, minutes and metres below; the speed is worked out from them. Shown as "14 Jun", "4.2 km", "52 min" or "1 h 20 min", "38 m", "4.8 km/h". Sorting goes by the numbers and the day, not the words.

| Walk | Day | km | min | m |
| --- | --- | --- | --- | --- |
| Morning walk | 2025-06-14 | 4.2 | 52 | 38 |
| Bakery and back | 2025-06-13 | 2.6 | 31 | 12 |
| River bend | 2025-06-12 | 3.6 | 43 | 25 |
| Canal at dusk | 2025-06-10 | 2.9 | 36 | 9 |
| Hill path | 2025-06-09 | 5.1 | 80 | 128 |
| Old town loop | 2025-06-07 | 6.8 | 110 | 74 |
| Harbour and back | 2025-06-05 | 2.9 | 35 | 8 |
| Lake shore | 2025-06-03 | 4.4 | 55 | 21 |
| Lighthouse road | 2025-06-01 | 7.2 | 120 | 96 |
| Pine ridge | 2025-05-31 | 8.3 | 151 | 240 |
| Market round | 2025-05-29 | 1.9 | 26 | 6 |
| Two bridges | 2025-05-27 | 3.8 | 47 | 18 |
| Orchard lane | 2025-05-25 | 5.6 | 71 | 63 |
| Long way home | 2025-05-24 | 9.4 | 136 | 87 |
| Mill pond | 2025-05-22 | 2.2 | 29 | 11 |
| North beach | 2025-05-20 | 6.1 | 88 | 15 |

## `plan`: Plan a walk

Screen Scaffold with Top Bar (leading `back`, title "Plan a walk") and a bottom Toolbar, label "Plan", holding a Button Group, distribution `fill`, of one Button primary, "Save plan".

1. List Group of Key Value Rows: "Start" / "Sat 14 June, 09:30"; "From" / the first stop; "To" / the last one.
2. Section Header "When". Date and Time Picker, kind `dateTime`, label "Day of the walk", value 14 June 2025, 09:30, today 12 June 2025, from 12 June to 30 September 2025, minutes by 5, locale en-GB.
3. Section Header "Stops". Reorderable List, label "Stops", of eight List Items, two lines: "Ferry steps" / "Meet by the ticket office"; "Harbour light" / "Ring the bell"; "Fish market" / "Closed on Mondays"; "Corner bakery" / "Coffee, 20 minutes"; "Old bridge" / "Best view of the river"; "Boathouse" / "Benches in the shade"; "Rose garden" / "Open until six"; "Tram stop" / "Line 4 goes back to town".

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

## `offline`: Offline maps

Screen Scaffold with Top Bar (leading `back`, title "Offline maps"). The whole content is in a Pull to Refresh, labels "Refresh" and "Refreshing".

1. Breadcrumbs: "Routes", "Northern coast", "Day trips", "Offline maps". Label "Where you are", its `more` button "Show the places between".
2. Status Stack, `visible` 2, of three dismissible Inline Notices, given in this order: `info` "Maps update on Wi-Fi only" / "You can change this in Settings."; `danger` "Old town did not download" / "Check the connection.", action link "Try again"; `warning` "Storage is almost full" / "Remove maps you no longer need."
3. Section Header "Downloaded". List Group of six Swipe Actions, `fullSwipe`, leading "Update" `refresh` accent, trailing "Share" `share` neutral and "Remove" `trash` danger. Each holds a List Item, two lines, leading icon `map`, trailing value: "Harbour towns" / "Updated today" / "84 MB"; "Old town" / "Updated last week" / "31 MB"; "Hill country" / "Updated in May" / "212 MB"; "Lake shore" / "Updated in April" / "96 MB"; "River valley" / "Updated in March" / "58 MB"; "Forest edge" / "Updated in March" / "47 MB". Each row has the Context Menu `map`: "Open" `map`, "Update" `refresh`, "Share" `share`; "Remove" `trash`, danger.
4. Text caption muted "Checked this morning".

## `photos`: Photos

Screen Scaffold with Top Bar (leading `back`, title "Photos").

1. Section Header "On the way out". Grid of three Media Tiles, `square`, without words, each named by its accessibility label: `sample:1` "Hills from the old bridge"; `sample:3` "The shore at first light"; `sample:5` "Lit windows by the market".
2. Section Header "On the way back". The same with `sample:2` "Hills on the way back"; `sample:4` "Low tide at the boathouse"; `sample:6` "The last street before home".

The overlay `viewer` is an Image Viewer, title "Photos", with all six in this order, each captioned by its label, and one more action, `share` "Share". It opens at the first unless a tap says otherwise.

## `verify`: Enter a code

Screen Scaffold with Top Bar (leading `back`, no title), content in a Readable Column, `narrow`.

1. Page Header, `large`, icon `above`: `mail`, title "Check your email", subtitle "Enter the six digits sent to sam@example.com."
2. Form Field "Code", helper "It is valid for ten minutes.", with Code Input, length `six`, kind `digits`, empty.
3. Button primary, width `fill`, "Continue".
4. Link standalone "Send a new code".

## `saved`: Saved

A screen with two forms (see "Wide screens" in `playground.md`); it opens in the wide one. It shows a Navigation Rail, a Split Pane and a Navigation Drawer together.

Screen Scaffold, placement `fill`, with the Tab Bar of `home`, Saved selected, and as its `side` a Navigation Rail, `compact`, with the same four items, Saved selected, header Icon Button tertiary `menu` "Open menu", footer Icon Button tertiary `settings` "Settings". Its content is a Split Pane, label "Width of the list".

The first pane is a Screen Scaffold with Top Bar (leading `menu`, title "Saved", action Icon Button `filter` "Filter"):

1. Search Field, placeholder "Search saved routes".
2. List Group of six List Items, two lines each, leading icon `pin`, the first one selected: "Harbour and back" / "2.9 km, 35 min"; "Hill path" / "5.1 km, 1 h 20 min"; "Canal at dusk" / "3.6 km, 45 min"; "Old town loop" / "6.8 km, 1 h 50 min"; "Lake shore" / "4.4 km, 55 min"; "Lighthouse road" / "7.2 km, 2 h".

The second is a Screen Scaffold with Top Bar (leading `back`, no title, actions Icon Button `share` "Share", Icon Button `more` "More"), content in a Readable Column, `narrow`:

1. Image, ratio `wide`, the route's picture.
2. Page Header, no icon, with the row's title and subtitle.
3. A row of Tags, `xs` apart.
4. Text body.
5. A row, `sm` apart: Button primary, leading icon `play`, "Start walk"; Button secondary "Edit".
6. Grid, two columns, of Stat Tiles: "Distance", "Walking time", "Climb", "Times walked".
7. Section Header "Stops". List Group of List Items, one line, leading icon `target`.

| Route | Picture | Tags | Text | Stats | Stops |
| --- | --- | --- | --- | --- | --- |
| Harbour and back | `sample:1` | "Easy" success, "Step free" neutral | Out along the harbour wall to the light, and back past the fish market. Flat all the way. | 2.9 km, 35 min, 12 m, 4 | Ferry steps, Harbour light, Fish market |
| Hill path | `sample:3` | "Steady" warning | Up through the pines to the flat rock where the whole bay opens up. Good shoes, and water. | 5.1 km, 1 h 20, 240 m, 2 | Mill gate, Pine steps, Flat rock |
| Canal at dusk | `sample:5` | "Easy" success, "Dog friendly" neutral | The towpath as the lamps come on, under six bridges to the old lock. | 3.6 km, 45 min, 5 m, 7 | Boat yard, Six bridges, Old lock |
| Old town loop | `sample:2` | "Steady" warning | Cobbled lanes, two viewpoints and a bakery halfway round. | 6.8 km, 1 h 50, 95 m, 1 | Clock gate, Upper terrace, Corner bakery |
| Lake shore | `sample:4` | "Easy" success | Reeds on one side and orchards on the other, with a bench wherever you want one. | 4.4 km, 55 min, 18 m, 3 | Reed pier, Orchard bench, Boat house |
| Lighthouse road | `sample:6` | "Long" danger | The long way out over the headland. The wind is part of it. | 7.2 km, 2 h, 130 m, 0 | Last bus stop, Headland, Lighthouse |

The overlay `menu` is a Navigation Drawer, label "Menu", Saved selected. Header: List Item, two lines, leading Avatar large, initials "SR", "Sam Rivera" / "sam@example.com". Sections: the four items of the Tab Bar; "Collections" with `folder` "Weekend walks", "With the dog", "Rainy days". Footer: Button compact secondary, leading icon `settings`, "Settings".

## `overlays`: Overlays

The `route` screen dimmed by the scrim, with these shown open. Each renderer may offer one overlay at a time through a control; captures use the bottom sheet.

- Bottom Sheet, detent `content`, title "Share route": Menu-style rows as List Items with leading icons: `copy` "Copy link", `send` "Send to a friend", `download` "Save offline"; then Button primary fill "Done".
- Dialog, kind `destructive`, title "Delete this route?", body "Your notes and photos for it are deleted too.", actions "Cancel" and "Delete".
- Menu: "Rename" `edit`, "Duplicate" `copy`, "Share" `share`, then a section break and "Delete" `trash` as a danger item.
- Snackbar, tone `success`, message "Route saved", action "Undo".
- Tooltip on the share button: "Share route".

## Interaction

The screens are live in every playground, so a style can also be judged by how
it reacts to touch. The lists above describe the first state, which is what
captures show. From there:

1. **Controls keep their own state.** Switch, Checkbox, Radio Group, Segmented
   Control, Slider, Stepper, Select, Accordion and Chips with single selection
   all change when used. Text Input, Text Area
   and Search Field can be typed in, and the Search Field's clear button works.
   A Carousel is swiped, and an Inline Notice's close button removes it. Names
   are added to and removed from Input Chips, a Code Input takes digits, a Picker
   changes its choice, a Status Stack opens and closes, the `more` button of
   Breadcrumbs opens its menu, and a row in Swipe Actions is swiped open.
   Nothing else on the screen changes with them.
2. **Everything else that looks tappable is tappable.** Buttons, Icon Buttons,
   Top Bar actions, a Floating Action Button, Links, the places in Breadcrumbs,
   Swipe Actions, Section Header actions,
   Chips without selection, the items of a Tab Bar and of Tabs other than the
   selected one (the selection stays where it is, since the screen has nowhere
   to go), Media Tiles, the Mini Player, and every List Item (unless its only job is to hold
   a control, where the row toggles that control) show their pressed state and
   then the tap notice below. Text, Tags, Stat Tiles, Meters, Key Value Rows,
   Images and plain Cards are not tappable.
3. **The tap notice** is a Snackbar, tone `neutral`, with no action, whose
   message is the label of what was tapped (its accessibility label when it
   has no visible one) followed by " · demo", so it reads as the playground
   speaking and not the app: "Start walk · demo", "See all · demo". A new
   notice replaces the one showing. It sits above a Tab Bar, Toolbar or
   Floating Action Button, never over them.
4. A `back` button, in a Top Bar or on its own, leaves the screen as the playground's own navigation does.
5. A tap notice shows for 2.5 seconds; a Snackbar with an action shows for 5.
   Only the action takes taps: a tap on the rest of either goes to what is under it.
   "Undo" shows the tap notice "Undo · demo" and restores nothing.
6. A Bottom Sheet, a Menu, a Popover and a Context Menu close on a tap outside
   them; a Dialog and a Modal do not. The leading button of a Modal and of an
   Image Viewer only closes it.
   Menu rows other than those named below close the Menu and show the tap
   notice. "Done" and "Cancel" only close what they are in.
7. A List Item that holds a button of its own (a track's "More") is two
   targets: the row and the button each show their own pressed state.
8. Everything a person did on a screen survives a change of style, theme or
   mode: text typed, controls changed, the selected track, an open overlay, what
   opened it, keyboard focus and the scroll position. The playground's "Reset" button, or leaving the
   screen, puts it back in the first state.
9. On `overlays` the modal overlays keep keyboard focus inside and close with
   Escape or the system's back, as everywhere. "Reset", or picking an overlay in
   the screen's control, opens it again.
10. A long press, a secondary click, Shift+F10 or the menu key on a row with a
    Context Menu opens it. Its rows work as a Menu's.
11. The overlays with an id of their own above (`newRoute`, `saved`, `streak`,
    `map`, `viewer`, `newIssue`) are opened by a tap or a long press. For
    captures a playground can also start a screen with one of them open:
    `view=<id>` on the web. `saved` and `map` then stand at the first row,
    scrolled into view.

These screens do more than the tap notice; one that is not listed does not:

| Screen | What happens |
| --- | --- |
| `signIn` | "Sign in" shows its `loading` state for 1.5 seconds, then a Snackbar, tone `success`, "Signed in". The Inline Notice goes then, the password field is `filled` in place of `error` with what was typed still in it, and keyboard focus stays on "Sign in" throughout |
| `home` | "Save" on the first Card becomes "Saved" with a leading `check`, and back again. "New route" opens the Modal `newRoute`; its "Create route" closes it and shows a Snackbar, tone `success`, "Route created". The rows under "Saved" have the Context Menu `saved` |
| `stats` | "Week", "Month" and "Year" change the tiles and the charts, and keyboard focus stays on the control. "About the streak" opens the Popover `streak`; its link closes it and shows the tap notice |
| `walks` | A tap on a header sorts by it, ascending first and then the other way. The table keeps its place across |
| `plan` | A new day or time changes "Start", and a new order "From" and "To". "Save plan" shows a Snackbar, tone `success`, "Plan saved" |
| `offline` | Pulling down, or "Refresh", works for 1.5 seconds and then changes the last line to "Checked just now". "Update", swiped or in the menu, shows a Snackbar "Updating Harbour towns" with the name of the row. "Remove" takes the row off the list, shows a Snackbar "Harbour towns removed" with the action "Undo", and moves focus to the next row. "Share" and "Open" show the tap notice. A swipe all the way does "Update" or "Remove" |
| `photos` | A picture opens the Image Viewer at itself. "Share" closes it and shows the tap notice |
| `verify` | Six digits show a Snackbar, tone `success`, "Signed in", as does "Continue" after them; with fewer, "Continue" moves focus to the field. The digits 000000 put the Form Field and the Code Input in `error`, "That code is not right. Try again.", with the digits still there; the next change clears it |
| `saved` | A row shows its route in the second pane, and in a narrow window opens it there; `back` returns to the list. The divider is dragged, moved with the arrow keys, closed and opened. "Open menu" on the Rail, or "Menu" in the Top Bar, opens the drawer `menu`; an item in it closes it and shows the tap notice. "Share" and "More" do what they do on `route`. The Rail and the Tab Bar show the tap notice, as on every screen |
| `route` | The `share` action opens the Bottom Sheet "Share route" from `overlays`, and its rows and "Done" close it. The `more` action opens the Menu from `overlays`; "Delete" opens the Dialog, and its "Delete" closes it and shows a Snackbar "Route deleted" with the action "Undo". "Save for later" shows a Snackbar, tone `success`, "Route saved", action "Undo". The Code Snippet's copy button shows "Copied" |
| `settings` | "Units" changes its value between "Kilometres" and "Miles". "Delete account" opens a Dialog, kind `destructive`, title "Delete your account?", body "This cannot be undone.", actions "Cancel" and "Delete"; "Delete" closes it and shows the tap notice |
| `overlays` | One overlay at a time through the screen's control. Buttons inside the open overlay only show the tap notice; the control decides what is open |
| `refHex` | "Review" opens the Bottom Sheet "Permission requested". "Deny", "Always" and "Allow once" only close it, as does a tap outside. "Say what to do instead" closes it and shows the tap notice |
| `refLinearInbox` | The Rail's toggle switches its width. "New task" opens the Modal `newIssue`; "Add the task" closes it and shows a Snackbar, tone `success`, "Task added". "Unread" shows a Snackbar with the row's title and "is unread", and the row closes |
| `refSpotify` | Tapping a track makes it the selected one. The play button changes to `pause` and back |
| `refSpotifySearch` | "Listen" becomes "Listening" and back, and so does "Listening". The Mini Player's play button changes to `pause` and back; a tap on the strip itself shows the tap notice "Now playing · demo" |
| `refSpotifyHome` | The Mini Player's play button changes to `pause` and back; a tap on the strip itself shows the tap notice "Now playing · demo" |
| `refSpotifyMix`, `refSpotifyLiked` | The play buttons of the page and of the Mini Player change to `pause` and back together; a tap on the strip itself shows the tap notice "Now playing · demo". On `refSpotifyLiked`, "Close the moods" removes the row of chips over the list |
| `refSpotifyPlaying` | The play button changes to `pause` and back. "Saved" becomes "Save" and back |
| `refSpotifyCreate` | The sheet is open from the start and the Tab Bar stays in use. A tap beside it closes it, and so does a row or another tab, with the tap notice. "Make" in the Tab Bar opens it, or closes it when it is open |
| `refRedditActivity` | "Leave it" and "Put this away" remove the question. "Hide what is further away" folds the last section and becomes "Show what is further away", and back |
| `refLinearHome` | A row with rows under it opens and closes; any other shows the tap notice |
| `refLinearIssue` | "Note something else" opens the Bottom Sheet of `refLinearProperties`; a tap outside closes it, and a tap on anything in it closes it and shows the tap notice |
| `refTradeRepublicHome` | A range changes the line. "This year" becomes "Today" and back, and with it the changes in the list |
| `refTradeRepublicPin` | The keys type into the Code Input and take its last digit away; the fourth digit shows a Snackbar, tone `success`, "Unlocked" |
| `refWiseInterest` | "6 months" and "Year" change the chart |
| `refWiseRecipients` | The notice's close button removes it |
| `refWiseHome` | The Page Indicator follows the Carousel. The `info` notice's close button removes it. "Hide the sum" changes every amount on the page, the total and those in the account cards, to "••••" and itself to `eye` "Show the sum", and back |

## Reference screens

These screens test how close a style comes to the app it is modelled on. Each
follows the layout of one real app's screen, with invented content and no logo,
photo or artwork from the app. Nobody's name, number or messages are copied from
a screenshot. Judge each in the style and mode it names; it still has to render
in every style. Each belongs to the group of that style.

"Drawn on the web only" means that no app builds the screen or tests it. The screen and its
components are ordinary ones, so an app can take it up later: it draws the screen and `webOnly` goes from
`screens.json`.

### `refLinear`: Journey page

View in `linear`, dark. Follows the layout of a page with its parts in the Linear mobile app.

Screen Scaffold with Top Bar (leading `back`, no title, actions Icon Button `plus` "Add", Icon Button `more` "More") and a bottom bar holding a Tab Bar, labels `none` (Letters `inbox`, Search `search`, Buzz `bolt`, Journeys `send` selected), with a Floating Action Button `edit`, icon only, "New task", beside it.

1. Page Header, icon `beside`: eyebrow "P-18", `globe`, title "Open the harbour routes".
2. Edge to Edge, `scroll`: Tabs, scrolling: "About", "Lately", "Journeys" selected, "Most urgent".
3. Section Header "Under way", with no gap to its rows. Plain List Group of List Items, one line, each with a leading Icon (medium, in the tone given, `solid` where the glyph can be) and a trailing Tag with an icon and no text: "Low-battery route saving" `bolt` warning, going well; "Offline maps - Coast pilot" `phone` default, going well; "Live Walk Sharing with Friends" `pin` accent, going well; "Regional ticket prices" `card` info, stalled; "Island launch" `send` accent, going well; "Planned Group Walks" `calendar` danger, running late.
4. Section Header "Finding out", same rows: "Clearer turn-by-turn view" `globe` success, going well.
5. Section Header "Hunch", same rows: "Yearly summary for guides and their groups" `chart` muted, going well. The title is cut to one line.

The status Tags are success `check` "Going well", warning `clock` "Running late" and danger `chevronDown` "Stalled"; the text is the accessibility label.

### `refSpotify`: Playlist

View in `spotify`, dark. Follows the layout of a playlist page in the Spotify mobile app.

Screen Scaffold, no top bar and no bottom bar, `wash` `#2B2D5B` (the cover's sky).

1. Image `sample:2`, ratio `square`, centred, 73% of the content width.
2. Text title "Slow Trains"; a row with Avatar tiny, picture `sample:5`, and Text label "Robin"; a row with Icon `globe` (small, muted) and Text caption muted "1h 52m".
3. Split Row, `startGap` `none`, `glyphEdge` `start`. Start: Icon Buttons tertiary `download` "Download", `user` "Invite", `more` "More". End: Icon Button tertiary `refresh` "Shuffle", Icon Button primary `play`, solid, "Play" (`pause`, solid, while playing).
4. Edge to Edge, `scroll`: Chips, selection `none`, scrolling, each with a leading icon: "Put in" `plus`, "Tune" `sliders`, "Cue" `list`, "Sift" `filter`, "Label" `edit`.
5. Plain List Group of List Items, two lines, each with a leading Image (ratio `square`, the picture given) and a trailing Icon Button tertiary compact `more`: "Platform Nine" / "THE LAST BUS" `sample:3`, selected; "Window" / "Paper Harbour" `sample:4`; "Night Ferry" / "Low Tide Club" `sample:6`; "Two Stops Early" / "Fern and Fox" `sample:1`.

### `refWise`: Wallet

View in `wise`, light. Follows the layout of a page about one card in the Wise mobile app.

Screen Scaffold with Top Bar (size `large`, title "Wallet", action Floating Action Button small, extended, no glyph, "Add a card") and Tab Bar (Today `home` selected, Wallet `card`, People `user`, "In & out" `send`). Parts are `xxl` apart.

1. Surface, level `inverse`, corner `md`, centred, 85% of the content width, in a bank card's proportions (1.586 to 1), drawn as an invented payment card. On its top line a Split Row: Icon `card` (large, inverse tone) and Text heading inverse "Trail". Half way down, at the start: a Surface, level `raised`, corner `xs`, 40 by 30 units, with no content (the chip; `sunken` is see-through in some styles and would not show). On its bottom line, at the start: Text label inverse "ROBIN OAKES".
2. A centred row, gap `lg`: Text bodyStrong "Plastic card" and Text bodyStrong "•••• 2718".
3. Grid of three, centred, 90% of the content width, of Icon Buttons primary, `label` `below`: `grid` "See code", `card` "Card number", `lock` "Pause".
4. Section Header "Look after it".
5. Plain List Group with one List Item: "Where it may be used", leading icon `settings`, trailing chevron.

### `refHex`: Talk

View in `hex`, theme Graphite, light. Follows the layout of Hex Code's home screen while it waits for an approval. The app is this repository's own, so the wording is the app's.

Screen Scaffold with Top Bar (title "Needs input", `status` `warning`, no leading button, actions Icon Button `target` "Goal", Icon Button `settings` "Settings") and a bottom Toolbar holding Icon Button tertiary `paperclip` "Attach", Floating Action Button extended, width `fill`, `mic`, "Hold to talk", and Icon Button danger `stop`, solid, "Stop"; `placement` `center`. The content is one column, parts 1 to 3 `lg` apart and the rest `xl`.

1. Text caption muted "Waiting for you · Login screen rewrite".
2. Text display "The auth tests need a clean database. Waiting for your approval."
3. Text body muted "Next: Then run the auth tests."
4. Meter, kind `segments`, label "4 of 4 · Auth tests", value 0.75, `segments` 4, `valueText` empty.
5. Split Row, `endGap` `tight`. Start: Status Label success "1 running", then Link standalone, `quiet`, "Details", trailing icon `chevronRight`. End: Icon `refresh` (small, muted) and Text code muted "now".
6. Inline Notice, tone `warning`, title "Approval needed", body "bun run db:reset, bun test auth", action link "Review".

The overlay is a Bottom Sheet, detent `content`, title "Permission requested", `leadingAction` "Deny" (danger), actions "Always" (secondary) and "Allow once" (primary). Its content, parts `sm` apart:

1. Text body muted "Run a command".
2. Code Snippet, block, two lines: `bun run db:reset` and `bun test auth`.
3. Text caption muted "Always allows bun * in this project, from now on."
4. Action Tile, layout `inline`, `mic`, "Say what to do instead", no caption.

### `refSpotifySearch`: Search results

View in `spotify`, dark. Follows the layout of search results in the Spotify mobile app.

Screen Scaffold with Top Bar (leading `back`, `search`: tone `quiet`, icon `none`, value "l", placeholder "Search", no actions, `below`: Chips, selection `none`, scrolling: "Nearby", "Acoustic", "Heard this week", "Duets", "On film"); Tab Bar (Home `home`, Find `search` selected, Shelf `library`, Make `plus`); in the floating slot the Mini Player described below. Parts are `lg` apart, a part that starts with a Section Header `md` after the one before it.

1. Plain List Group, one List Item, two lines: "Low Tide Club" with `titleIcon` `verified` / "Quintet", leading Avatar large, picture `sample:6`, trailing Button secondary compact "Listening".
2. Section Header "Around Low Tide Club".
3. Edge to Edge, `scroll`: Carousel, `peek`, items 122 units wide, Media Tiles with a title: `sample:3` "Harbour Hours"; `sample:5` "Low Tide Club Live"; `sample:2` "Slow Trains".
4. Plain List Group of List Items, two lines: "Lanterns" with `verified` / "Duet", leading Avatar large, initials "L", trailing Button secondary compact "Listen"; "Lark" with `verified` / "Soloist", leading Avatar large, picture `sample:4`, trailing Button secondary compact "Listen"; "Pocket Finds" / "Nine songs · By Robin", leading Image `sample:1`, trailing Icon Button tertiary compact `plusCircle` "Add"; "Wool jumpers" / "A mood for winter", leading Image `sample:6`.
5. Section Header "Seen on film".
6. Edge to Edge, `scroll`: Carousel, `peek`, items 280 units wide, Media Tiles, shape `wide`, without words, each named by its accessibility label: `sample:2` "Slow Trains, on film"; `sample:3` "Harbour Hours, on film".

A Section Header and the Carousel after it are `sm` apart. The accessibility label of `verified` is "Verified".

**Mini Player**, the same on both Spotify screens: picture `sample:6`, title "Night Ferry", subtitle "Low Tide Club", accessibility label "Now playing, Night Ferry, Low Tide Club", actions `devices` "Devices", `plusCircle` "Add", `play` (solid) "Play", progress 0.3.

### `refSpotifyHome`: Music home

View in `spotify`, dark. Follows the layout of the Home tab in the Spotify mobile app.

Screen Scaffold, no top bar; the same Tab Bar with Home selected; the same Mini Player. Parts are `lg` apart, parts 3 and 4 `xl` after the one before.

1. Edge to Edge, `scroll`: Chips, single selection, scrolling, with `leading` Avatar small, picture `sample:5`, accessibility label "Robin": "Now" (selected), "Quiet", "Outdoors", "With Robin".
2. Grid of two of Action Tiles, layout `inline`, no caption, each with a picture: "Night Ferry Demo" `sample:6`; "Pocket Finds" `sample:1`; "Slow Trains" `sample:2`; "Low Tide Club" `sample:3`; "Good Things" (no picture: glyph `heart`, solid); "Fern and Fox II" `sample:4`; "Paper Harbour" `sample:5`; "Two Stops Early Again" `sample:1`.
3. Surface, level `sunken`, corner `lg`, at least 220 units tall, its content centred both ways, `sm` apart, with at least `xxl` of space above and below it: Text display in the accent tone "One song, one lamp"; Text body in the accent tone "Put both in the window and see who waves."; `lg` further down, Button primary compact "Light it".
4. Section Header "Slow Sunday".
5. Edge to Edge, `scroll`: Carousel, `peek`, items 164 units wide, Media Tiles with a caption and no title: `sample:3` "Fern and Fox and Lark share a kettle"; `sample:4` "For peeling and for tea"; `sample:2` "Three quiet ones for naps".

### `refSpotifyMix`: Evening mix

View in `spotify`, dark. Drawn on the web only. Follows the layout of a list made for the listener in the Spotify mobile app. The layout follows a picture of the app; the rows under the Mini Player are our own.

Screen Scaffold, no top bar, a Tab Bar (Home `home` selected, Find `search`, Shelf, a glyph of the screen's own (two lines and a book), Make `plus`), and the Mini Player of `refSpotifySearch` with progress 0, but "Kettle Weather" / "The Slow Lamps", the drawing of `refSpotifyPlaying`, `tint` `#476B67`, in light mode `#C4DAD3`, and in place of "Add" a glyph of the screen's own (a check cut out of a disc), solid, tone `accent`, "Saved". Parts are `lg` apart.

1. Media Header, height `regular`, `titlePlace` `over`: a drawing of our own (paper lanterns at night), leading `back`, action `moreVertical` "More", title "Lamplight Mix", no subtitle, `tint` `#501F19`, in light mode `#F3D3CC`. The style's `foot` lets the picture run out into the tint, and that into the page.
2. `xs` under it: Text caption muted "Quiet songs for the walk home, one lamp after another. Bring a coat, the last mile has none."; then, `md` apart and `sm` under it, with 3: a row with Avatar tiny, icon `music`, and Text label muted "Picked for Robin"; Text caption muted "1h 47m".
3. Split Row, `endGap` `none`. Start: Image `sample:3`, ratio `tall`, 32 units wide, "Preview", and `md` after it, without a gap between them, Icon Buttons tertiary `plusCircle` "Add", `downloadCircle` "Download", a glyph of the screen's own (three joined dots) "Share". End: Icon Buttons tertiary, a glyph of the screen's own (two upright faders) "Sound", `shuffle` "Shuffle", and the play button of `refSpotify`.
4. Edge to Edge, `scroll`: Chips, look `action`, selection `none`, scrolling, each with a leading icon: "Longer" `plus`, "Softer" `sliders`, "Song words" `note`, "Stop at ten" `clock`, "Surprise me" `sparkles`.
5. `md` under 4, a plain List Group of List Items, two lines, each with a leading Image and a trailing Icon Button tertiary `moreVertical`: "Kettle Weather" / "The Slow Lamps", the drawing of `refSpotifyPlaying`; "Harbour Hours" / "Low Tide Club" `sample:3`; "Fog Signal" / "Paper Harbour" `sample:4`; "Window" / "Paper Harbour" `sample:1`; "Last Ferry But One" / "Fern and Fox" `sample:6`; "Wet Boots" / "Lanterns" `sample:2`.

### `refSpotifyPlaying`: Now playing

View in `spotify`, dark. Drawn on the web only. Follows the layout of the player in the Spotify mobile app. The layout follows a picture of the app, which shows only the head of the last card.

Screen Scaffold, look `roomy`, `wash` `#4F7D76`, in light mode `#C4DAD3`, `washReach` `page`, since words stand on it. Top Bar, look `small`, with the subtitle over the title: Icon Button compact, a wide chevron of the screen's own, "Close the player" in the leading place, title "Rainy Kitchen", subtitle "Side two, third song", action `moreVertical` "More". No bottom bar. Parts are `xl` apart, the lines of part 2 `sm`, with nothing between the times and the buttons under them and `lg` before the last line.

1. Image, look `large`, ratio `square`: a drawing of our own, a lighthouse before a low moon, with `xxl` and `lg` more room above it and `xxl` and `sm` below.
2. Four lines:
   - Split Row. Start: Text heading "Kettle Weather" and, right under it, Text body muted "The Slow Lamps". End: Icon Button primary compact `check` "Saved", or tertiary compact, look `strong`, `plusCircle` "Save".
   - Slider at 0 of 251, "Place in the song", with a Split Row right under it: Text caption muted "0:00" and "4:11".
   - Five Icon Buttons, look `strong`, spread over the width with the outer glyphs on the page edge: tertiary `shuffle` "Shuffle", a glyph of the screen's own (a sharp triangle and a line) "Previous", solid, primary `large` `play` "Play", solid, which turns into `pause` "Pause", tertiary its mirror image "Next", solid, a glyph of the screen's own (a frame that runs back into itself) "Repeat".
   - Split Row, `glyphEdge` `both`, `endGap` `none`, of Icon Buttons tertiary, look `strong`: `devices` "Devices"; the three joined dots of `refSpotifyMix` "Share", a glyph of the screen's own (a pill over two lines) "Queue".
3. Card, emphasis `plain`: Text bodyStrong "Recorded in a shed" and Text body muted "Four neighbours, one harmonium and a roof that joins in when it rains."

### `refSpotifyLiked`: Saved songs

View in `spotify`, dark. Drawn on the web only. Follows the layout of the page of saved songs in the Spotify mobile app. The layout follows a picture of the app.

Screen Scaffold, `wash` `#243683`, in light mode `#C9D1F7`, `washReach` `short`. Top Bar, size `large`, leading `back`, an Icon Button secondary with the look `onPicture`, title "Kept for Winter", subtitle "Six hours of music". The Tab Bar of `refSpotifyMix` with Shelf selected. In `floating` the Mini Player of `refSpotifySearch` with progress 0.94, but "Platform Nine" / "THE LAST BUS", `sample:3`, `tint` `#57100E`, in light mode `#F3D3CC`, and over it in `floatingBar`: Button primary compact, look `spotify.disc` (`primaryColor` `selection`, `padX` `sm`), `words` `hidden`, `close` "Close the moods" and a scrolling Button Group of Buttons primary compact, look `spotify.mood` (`primaryColor` `selection`), "Drizzle", "Slow", "Brass", "Trains", "Kitchen". They are Buttons and not Chips because the list would show through Chips. Parts are `lg` apart.

1. Split Row, `glyphEdge` `start`, `endGap` `none`: Icon Button tertiary `downloadCircle` "Download"; Icon Button tertiary `shuffle` "Shuffle" and the play button of `refSpotify`.
2. Edge to Edge, `scroll`: Chips, look `action`, selection `multiple`, scrolling, each with a leading icon: "Favourites" `star`, "By mood" with a glyph of the screen's own (two lines with a ring on each), selected, "Long ones" `clock`, "Played at home" `home`, "With words" `note`.
3. `md` under 2, rows as on `refSpotifyMix`: "Night Ferry" / "Low Tide Club" `sample:6`; "Kettle Weather" / "The Slow Lamps", the drawing of `refSpotifyPlaying`; "Platform Nine" / "THE LAST BUS" `sample:3`; "Two Stops Early" / "Fern and Fox" `sample:1`; "Fog Signal" / "Paper Harbour" `sample:4`; "Small Brass" / "Lanterns" `sample:5`; "Harbour Hours" / "Low Tide Club" `sample:2`; "Wet Boots" / "Lanterns" `sample:3`.

### `refSpotifyCreate`: Things to make

View in `spotify`, dark. Drawn on the web only. Follows the layout of the menu for making something, over the saved music, in the Spotify mobile app. The layout follows a picture of the app; the rows that the menu covers are our own.

Screen Scaffold, look `tight`, with Top Bar (look `spotify.shelf`: `titleText` `title`; Avatar small, picture `sample:5`, "Robin", in the leading place, title "On the Shelf", actions `downloadCircle` "Downloads", `search` "Search the shelf", `plus` "Add", `below`: Chips, selection `none`, "Evening", "With friends", "Long drives", "Unplayed") and the Tab Bar of `refSpotifyMix` with Shelf selected. Parts are `sm` apart.

1. Split Row, `glyphEdge` `end`: Button tertiary compact, look `spotify.order` (`padX` `sm`), a glyph of the screen's own (a line between two arrows), "My own order"; Icon Button tertiary compact `grid` "Show as a grid".
2. Plain List Group of nine List Items, two lines, with a leading Image, or an Avatar large for an artist: "Kept for Winter", "Lanterns", "Lamplight Mix", "Rainy Kitchen", "Harbour Hours", "Lark", "Slow Trains", "Paper Harbour", "Fog Signal".

Over it, open from the start, a Bottom Sheet, look `spotify.menu` (`grabber` `none`), `edge` `aboveBar`, detent `content`, without a title or actions, named "Make something". Its content is a plain List Group of List Items, look `strong`, two lines, each with a leading Avatar large with an icon: "Song diary" / "One song a day and a line about why" `note`; "Swap box" / "Leave a song, take a song" `gift`; "Road music" / "As long as the drive, to the minute" `clock`; "Letter in songs" / "Six songs that say it for you" `mail`; "Lullaby" / "Gets quieter until it stops" `music`.

### `refLinearReviews`: Checks

View in `linear`, dark. Follows the layout of a list page in the Linear mobile app.

Screen Scaffold with Top Bar (no leading button, title "Checks", actions Icon Button `compose` "New task", Icon Button `more` "More") and a bottom bar as on `refLinear`: Tab Bar, labels `none` (Letters `inbox` with a dot, Checks `pullRequest` selected, My share `focus`, Crews `chevronsUpDown`), with a Floating Action Button `note`, icon only, "New note", beside it.

1. Edge to Edge, `scroll`: Tabs, scrolling: "From me" selected, "To check".
2. Section Header "Ready to land", with no gap to its rows. Plain List Group of List Items, one line, the title cut to one line, each with a leading Icon `pullRequest` (medium, success tone) and a trailing value: "Offline map chip that never scrolls" "9d"; "Walk Lab: say which watch is paired" "9d"; "Watch: pair again on its own after a restart" "12d"; "Show the safety notes on every route page" "3w".
3. Section Header "Sketches", same rows with Icon `pullRequestDraft`, muted: "#218 Route sharing with a live position" "18h"; "Move the route catalogue to its own service" "3mo".
4. Section Header "Landed", same rows with Icon `pullRequest`, accent: "Stop the route timeline jumping to its end" "20h"; "#204 Keep the newest spoken words in view" "20h"; "Log route ids only, never place names" "1d"; "Open the last walk from the lock screen" "1d"; "Keep the map centred when it is turned" "2d"; "Let a saved walk finish uploading on its own" "2d".

### `refLinearIssues`: My share

View in `linear`, dark. Follows the layout of a list page in the Linear mobile app.

The same Top Bar with the title "My share", and the same bottom bar with My share selected.

1. Edge to Edge, `scroll`: Tabs, scrolling: "My turn" selected, with `trailingIcon` `filter`; "From me"; "Following".
2. Section Header "Next up", with no gap to its rows. Plain List Group of List Items, one line, the title cut to one line, each with two leading Icons, `xs` apart, `priority` (muted) and `circle` (default): "Route card while it loads and when it is empty"; "Pick a map from a preview with filters"; "Polish the pace and climb numbers on a walk".
3. Edge to Edge, `plain`: Divider.
4. Section Header "Someday", same rows with `priority` and `circleDashed` (muted): "Count failed syncs by their cause".

### `refWiseRecipients`: People

View in `wise`, dark. Follows the layout of the third tab in the Wise mobile app.

Screen Scaffold with Top Bar (size `large`, title "People", leading content Button secondary compact, leading icon `gift`, "Gifts"; actions Button primary compact, leading icon `plus`, "New" and Button secondary compact, leading icon `focus`, "Scan in") and Tab Bar (Today `home`, Wallet `card`, People `users` selected, "In & out" `transfer`); `placement` `spread`.

1. At the end of its line: Button secondary compact, leading icon `search`, "Search".
2. Section Header "Everyone here", with a plain List Group of List Items, two lines, each with a leading Avatar large (initials) and a trailing chevron: "Mara Pryce" / "Blue card, no. 4410", "MP"; "Robin Oakes" / "robin@example.com", "RO"; "Tomas Faris" / "Blue card, no. 2087", "TF"; "Olive Marsh" / "Harbour Bank · 5521", "OM"; "Hugo Varga" / "Northern Savings · 3306", "HV".
3. The scaffold's `foot`: Inline Notice, tone `neutral`, dismissible, media `sample:5`, no title, body "Find the friends who already walk with Trail.", action link "Open your contacts".

### `refWiseHome`: Money home

View in `wise`, dark. Follows the layout of the first tab in the Wise mobile app.

Screen Scaffold with Top Bar (no title; leading content Avatar medium, initials "RO", accessibility label "Robin Oakes", with a Badge dot in the danger tone; actions Button primary compact "Invite friends" and Button secondary compact, trailing icon `plus`, "New") and the same Tab Bar with Today selected.

1. Inline Notice, tone `danger`, emphasis `solid`: title "Your Trail account is paused.", body "One detail about you is still open.", action button "Finish setting up".
2. Text body muted "All together"; `xs` under it one line, `sm` apart: Text heading "128.40 EUR", then Icon Buttons secondary compact `eyeOff` "Hide the sum" and `chart` "Trends".
3. Edge to Edge, `scroll`: Button Group, layout `scroll`, accessibility label "Move money": Button primary compact "Pay", Buttons secondary compact "Top it up", "Collect" and, with leading icon `focus`, "Scan in".
4. Edge to Edge, `scroll`: Carousel, `peek`, items 88% of the content width, each a Card, emphasis `plain`, no title or body, with `xxl` of empty space above its content: a Split Row, start Text heading "Trip money", end Icon `chevronRight` (small, muted); `sm` further down a List Item, one line, "€128.40", leading Icon `globe` (small), trailing chevron; `sm` further down, Button secondary compact, leading icon `bank`, "Bank numbers". The second Card is the same with "Savings" and "€9.50".
5. Page Indicator, two pages, the first current, centred.
6. Inline Notice, tone `info`, dismissible, icon `card`: title "Carry a Trail card", body "Pay with the money you keep here."

### `refLinearInbox`: Letters

View in `linear`, dark. Follows the layout of the page of updates in the Linear mobile app, with one row swiped open as in its store pictures.

The Top Bar and the bottom bar of `refLinearReviews`, with the title "Letters" and Letters selected.

1. Edge to Edge, `scroll`: Tabs, scrolling: "Pressing" selected, "Can wait".
2. Plain List Group of Swipe Actions, `fullSwipe`, leading "Unread" `inbox` accent. Each holds a List Item, two lines, leading Avatar large, trailing value. The second starts `revealed`. "Quieter alerts on group walks" / "Trail bot is done: alerts now wait for a stop", initials "TR", "1h"; "Filter routes by surface and climb" / "Robin wrote your name in a reply", picture `sample:5`, "3h"; "Make the start page easier to scan" / "Fresh news on this from Robin", `sample:5`, "1d"; "Guide pictures on the route page" / "Alma says this one is done", `sample:2`, "2d"; "Map opens with a jump" / "Trail bot has to ask: keep the old zoom?", "TR", "4d"; "Autumn launch plans" / "Mika asks: What do you think?", `sample:4`, "1w"; "Saved filters" / "Jo wants you to look at it", `sample:6`, "1w".

It also has a wide form, which follows the same app on a tablet. The scaffold's `side` is a Navigation Rail, `expanded`, with a `toggle`. Header: a Split Row with a small Avatar "TR" and Text bodyStrong "Trail app", and at its end a compact tertiary Icon Button `sliders` "Change the sidebar". Items: `inbox` "Letters" selected, badge 1; `focus` "My share"; `pullRequest` "Checks"; `bolt` "Buzz"; `star` "Kept close"; `send` "Journeys"; `verified` "Launches"; `target` "Ambitions"; `grid` "Boards"; `users` "Crews"; `settings` "Settings"; `search` "Search". The Tab Bar gives way to it and "New note" goes to the corner; everything else is the same.

The overlay `newIssue` is a Modal, leading `close`, title "Trail app", action Icon Button primary `send` "Add the task", no foot actions. Its content, `lg` apart: an empty Text Input, placeholder and label "Short name"; an empty Text Area, placeholder "Describe it", label "More about it"; Edge to Edge, `scroll`, with Chips, selection `none`, scrolling, each with a leading icon: "Next up" `circle`, "Urgency" `priority`, "Caretaker" `user`, "Journey" `send`.

### `refWiseCurrency`: Pick your money

View in `wise`, light. Follows the layout of a long list to pick from in the Wise mobile app.

Screen Scaffold with Top Bar (size `large`, leading `back`, title "Pick your money").

1. Search Field, placeholder "Search".
2. Picker, kind `list`, accessibility label "Kind of money", nothing chosen, each option with a leading Avatar large with the sign as its initials. Section "Ones you carry": "€" "EUR"; "£" "GBP"; "$" "USD"; "kr" "SEK". Section "All the others": "Fr" "CHF"; "Kč" "CZK"; "¥" "JPY"; "zł" "PLN".

### `refLinearHome`: Crews

View in `linear`, dark. Follows the layout of the sidebar page in the Linear mobile app: short lists of places, and crews that open to show their own.

The Top Bar and the bottom bar of `refLinearReviews`, with the title "Crews" and Crews selected. Three parts, `lg` apart, each a Section Header with no gap to a tree of Tree Rows that has the same label:

1. "Trail": `send` "Journeys"; `grid` "Boards"; `target` "Ambitions".
2. "Kept close": `send` "Autumn launch"; `folder` "Watch", open, with `focus` "Pairing on its own" and `focus` "Pace on the wrist".
3. "Your crews": `folder` "Trail app", tone `accent`, open; `folder` "Maps", tone `success`, closed; `folder` "Trail watch", tone `warning`, closed. Each holds `focus` "Tasks", `refresh` "Rounds", `send` "Journeys" and `grid` "Boards"; "Trail app" also `folder` "Archive", closed, with `send` "Spring launch".

### `refLinearIssue`: One task

View in `linear`, dark. Drawn on the web only. Follows the layout of an issue in the Linear mobile app.

Screen Scaffold with Top Bar (leading `back`, no title, action Icon Button `more` "More"). In `floatingBar`: Floating Action Button `focus`, icon only; an empty Text Input, placeholder "Say it"; Floating Action Button `compose`, icon only. A Bottom Fade lies on the end of the page under them.

The first three parts touch.

1. Page Header: eyebrow "TR-84" and a title of two lines.
2. List Item, one line, muted: Text body muted "Part of" and an Icon `verified` accent before the title.
3. Surface, look `tight`, `sunken`, with Buttons, `mini`, secondary, each with a leading icon. Split Row: "Next up" `circle`, "Soon" `priority`; at the end an Icon Button `plus`, `mini`, secondary. Then a Flow Layout: "Odile" `user`, "Rain +2" `tag`, "Trail watch" `mobile`.
4. Rendered Markdown: two paragraphs with inline code, then two strong lines, each with a list under it.

### `refLinearProperties`: A task at a glance

View in `linear`, dark. Drawn on the web only. Follows the layout of the sheet over an issue in the Linear mobile app, where the sheet stands clear of every edge and has a close button.

`refLinearIssue` under an open Bottom Sheet, `edge` `floating`, detent `content`, title "At a glance", `headEnd` an Icon Button `close` "Close", no actions. Its content, `lg` apart:

1. A plain List Group of four List Items, look `roomy` as all rows of the sheet, one line, with a leading Icon: "Next up" `circle`, "Soon" `priority`, "Odile" with a tiny Avatar, "No day picked yet" `calendar`, `faint` with its glyph.
2. Section Header "What it touches", `sm` over a Flow Layout of four Buttons, compact, secondary, each with a `leadingDot` in its own colour ("Rain", "Ferries", "Bells", "Wrist"), and an Icon Button `plus`, compact, secondary.
3. Section Header "Where it belongs" with no gap to its rows: "Trail watch" `mobile` accent, look `tight`, with an Icon Button `chevronRight`, compact, secondary, at the end; "Not in a season yet" `circleDashed`, `faint`.
4. Section Header "Goes with", same rows: "Tie it to another page" `plus`, `faint`.
5. Section Header "Close to this", same rows: "Umbrella count at the start" and "Dry places on the map", `circle`.

### `refLinearChat`: Ask the assistant

View in `linear`, dark. Drawn on the web only. Follows the layout of the assistant in the Linear mobile app, which is a card over the page with a field of glass.

`refLinearIssue` under an open Modal, look `linear.talk`, leading `close`, title "Rain", `headEnd` Icon Button `history` "Earlier talks" and Icon Button `plus` "New talk", no actions. In its `foot` an empty Text Input, look `quiet`, placeholder "And then?".

Chat Thread, `start` `top`, label "Rain", with two Chat Messages:

1. `sent`, "Will we stay dry?"
2. `reply`, "Until about two. After that the hut by the weir is the closest roof.", with the actions `thumbsUp` "Good answer", `thumbsDown` "Bad answer" and `copy` "Copy the answer", look `quiet`.

### `refWiseInterest`: Growth

View in `wise`, light. Follows the layout of a balance chart in the Wise mobile app's store pictures.

Screen Scaffold with Top Bar (leading `back`, no title, action Icon Button `info` "About growth"); `placement` `spread`.

1. `xs` apart: Text body muted "Growth in June"; Text figure "3.42 EUR"; Text body muted "0.30 EUR more than in May".
2. Charts, kind `bar`, height 160, label "Growth by month", summary "15.98 EUR in 6 months", the last one chosen: "Jan" 2.10, "Feb" 1.80, "Mar" 2.64, "Apr" 2.90, "May" 3.12, "Jun" 3.42; in words "2.10 EUR". For "Year" these come first: "Jul" 0.90, "Aug" 1.05, "Sep" 1.20, "Oct" 1.10, "Nov" 1.46, "Dec" 1.70, and the summary is "23.39 EUR in 12 months".
3. Segmented Control, width `fill`, label "Period": "6 months" selected, "Year".
4. List Group of Key Value Rows: "Rate today" / "2.14%"; "Paid out" / "Every month".
5. The scaffold's `foot`: Button primary, width `fill`, "Top it up".

### `refWisePayments`: Chip in

View in `wise`, dark. Follows the layout of a tab in the Wise mobile app. Drawn on the web only.

1. Top Bar, `large`, without buttons, `sm` lower than the scaffold puts it.
2. Chips, `single`, look `wise.ways`, three, the first chosen, `md` closer to the bar than a page starts.
3. Six Cards, `plain`, each around one List Item, look `wise.offer`, of three lines with a chevron. Its leading Avatar, large, with an outline, holds a glyph and, `bottom`, an accent Badge with a `plus`. The Cards have the look `quiet`: dashed, without a fill.

The Tab Bar of `refWiseRecipients`, "In & out" selected.

### `refWiseConsent`: Ask before counting

View in `wise`, dark. Follows the layout of a consent question in the Wise mobile app. Drawn on the web only.

1. Page Header with a title and a subtitle, under an empty Top Bar.
2. Twice a Section Header and, `xl` below it, a Feature Item.
3. Right after them, not at the foot of the screen: a sentence with an inline Link, centred, and, `xl` and `sm` below it, a primary and a tertiary Button, look `accent`, both `fill` and `lg` apart.

### `refWiseIntro`: Before the first lantern

View in `wise`, dark. Follows the layout of a page in the Wise mobile app that introduces something new. Drawn on the web only.

1. Top Bar with `back`, secondary with the look `accent`, and no title.
2. A drawing on nothing, `wide`, 288 wide; Text display, centred.
3. `xxl` below it, four Feature Items without a body, `xl` apart.
4. Toolbar, its `fill` set to `surface` for this screen, with a Button Group, `fill`, of one primary Button.

### `refWiseGuide`: Three days away

View in `wise`, dark. Follows the layout of a travel page in the Wise mobile app. Drawn on the web only. The end of the page is cut off in the picture and unverified.

1. Media Header, height `regular`, `titlePlace` `over`: `sample:2`, leading `back`, an Avatar, `xl`, with a picture, title "Heron Isle", subtitle "Three days on". The style puts the three in the middle, the subtitle over the title, and its `pageRadius` rounds the page over the foot of the picture.
2. The page itself: a Select, `chip`, with an Avatar as its `leading`; a muted line with a `help` button and, `xs` below it, Text figure with the amount; a Grid of three Icon Buttons with labels, the middle one primary, the others with the look `wise.soft`; a Divider, look `strong`; two Feature Items and a Link. `xxl` stands before the Grid and after the Divider.

`back` leaves the screen.

### `refWiseAccount`: Boat fund

View in `wise`, dark. Follows the layout of a page about one pot of money in the Wise mobile app. Drawn on the web only. What is under the dock is cut off in the picture and unverified.

1. Top Bar with `back`, secondary with the look `accent`, and a primary compact Button with a trailing `plus`, on a `wash`.
2. A pressable Surface, `raised`, with a label and `plusCircle`, tucked behind the page, which has round top corners, laid out by the screen.
3. Centred: an Avatar, tiny, with the name of the account; Text displayLarge with the amount; `lg` below it, a secondary compact Button, look `wise.fine`.
4. Card, look `wise.tip`, with a List Item, look `wise.offer`, and a drawing; `sm` below it, Text micro; Card, look `quiet`, with a heading and one line; Card with a heading and three List Items, look `wise.habit`, each with a small Avatar that holds a glyph and a chevron.
5. In `floatingCenter` a Floating Dock with four actions. The style names them, fills the dock in its green and lets it take the width.

### `refRedditFeed`: Discussion feed

View in `reddit`, dark. Drawn on the web only. Follows the layout of the home feed of the Reddit mobile app. The bars, the byline, the first post and the actions follow a picture of the app; the posts of words, a link and a poll are our own and unverified.

Screen Scaffold with Top Bar (look `reddit.feed`: `fill` `surface`, `rule` `none`; leading `menu` with an accent dot, `search` with placeholder "Find a topic", no actions, `below`: Tabs, look `reddit.feed`: `rule` `none`, `itemHeight` `controlSm`, width `scroll`, "This morning" selected, "Nearby"); Tab Bar (Home `home` selected, Write `plus`, News `bell`, Me `user`).

Five posts, `sm` apart with an Edge to Edge Divider between them. Each post, `sm` apart: a byline (Split Row, `glyphEdge` `end`: Avatar tiny, Text label with the group, Text caption muted with a dot and the age; at the end a compact Icon Button tertiary `moreVertical`, which keeps its place at large text while the age goes under the name) with, right under it, Text bodyStrong with the title, what the post holds, and the actions (Split Row: a Button Group, look `joined`, "Votes", of two Buttons secondary compact, look `reddit.count` (`text` `labelSmall`, `padX` `md`, `outlineColor` `faint`), `blockUp` with the votes and `blockDown` "Vote down", `words` `hidden`; then such a Button `comment` with the replies; at the end two more with `words` `hidden`, glyphs of the screen's own: two arrows in a round "Post again" and an outlined arrow "Share").

What the posts hold: a gallery of two Images, ratio `tall`, with a Button primary `mini` "Add" in the byline before `moreVertical`; Text body muted; a gallery of four Images, ratio `wide`; a plain List Group with one List Item for a link; three Meters and a Text caption for a poll. A gallery is a Picture Overlay around a `paged` Carousel, `indicator` `over`, with a Tag at `topEnd` that says the page, "1 / 2", and changes with it.

### `refRedditThread`: Post and replies

View in `reddit`, dark. Drawn on the web only. Follows the layout of a post page in the Reddit mobile app, scrolled past the post itself. The bars, the paid post and the replies follow a picture of the app; the Tag, the voted count, the fourth level and "4 more replies" are unverified.

Screen Scaffold with Top Bar (look `small`, leading `close`, title "g/lamps", actions `search`, a glyph of the screen's own (two lines with a ring at one end),  `moreVertical` and Avatar small, picture `sample:5`), a Toolbar holding an empty Text Input, look `quiet`, placeholder "Say something kind", leading icon `plus`, and in `floating` a Floating Action Button small, icon only, `chevronDown` "Next reply". Parts are `sm` apart.

1. A paid post: a byline, "paperharbour" / "Paid post"; Text bodyTight, tone `soft`, beside Image `sample:4`, look `small`, ratio `square`, 35% of the width, `xl` apart; a plain List Group of one List Item, look `reddit.app` (`titleText` `labelSmall`), "Paper Harbour Boats" / "Timetable, tides and soup", with a leading Image `sample:3`, look `small`, 36 wide, and a trailing Button secondary compact, look `reddit.fill` (tonal, no line, `labelSmall`, `padX` `md`), "Look inside". An Edge to Edge Divider, look `reddit.band` (`thickness` `band`, `color` `bgDeep`).
2. The replies, four levels deep. A reply is a byline with an Avatar small and, at its end, Icon Button tertiary compact, look `reddit.link` (`tertiaryColor` `link`), `translate` "Translation" (a Tag, look `plain`, info, "Author" where it applies), `xxs` under it Text bodyTight, tone `soft`, and a Split Row with, at its end, Icon Buttons tertiary compact, look `quiet`, `moreVertical`, an answer and a medal in glyphs of the screen's own, `blockUp` (solid and look `accent` when voted), the votes as Text labelSmall (accent when voted, else muted) and `blockDown`. On a reply to the post itself the answer is a Button tertiary compact, look `reddit.quiet`, with the word "Answer". The replies to it stand under it beside a vertical Divider, `lg` from it. "4 more replies" is a Button tertiary compact, `plusCircle`.

### `refRedditSearch`: Search a discussion app

View in `reddit`, light. Drawn on the web only. Follows the layout of the search results of the Reddit mobile app.

Screen Scaffold with Top Bar (leading `back`, `search`: tone `quiet`, with a value and icon `none`, action `sparkles` "Sum up") and the Tab Bar of `refRedditFeed`.

1. Edge to Edge, `scroll`: Tabs: "Everything" selected, "This week", "With pictures", "Answered".
2. Icon `sparkles` with Text heading; an Avatar Group with Text body muted; Rendered Markdown with two list items; Button secondary, look `strong`, `fill`, "Read the rest".
3. Section Header "Written about it", action "See all"; two results: a byline, Text label, Text caption muted.
4. Section Header "Good places to ask"; a plain List Group of two List Items with an Avatar and a compact Button, "Add" or "Added".

### `refRedditProfile`: Your page

View in `reddit`, dark. Drawn on the web only. Follows the layout of a person's own profile in the Reddit mobile app. The layout follows a picture of the app; the second post is our own.

Screen Scaffold with Top Bar (Button tertiary compact "robin_oakes", trailing icon `chevronDown`, in the leading place, no title, actions `search`, `settings`, `moreVertical`) and the Tab Bar of `refRedditFeed` with Me selected. Parts are `sm` apart.

1. Split Row, align `top`. Start: Avatar `xxl`, picture `sample:5`. End: Button secondary `medium` "Edit", Button primary `medium` "Invite", both look `reddit.snug` (`padX` `md`).
2. Without a gap: Text title "Robin of the Quay"; Text caption muted "On the north quay since spring"; the rows of 3 and 4.
3. A row, `lg` apart, of Buttons tertiary compact, look `reddit.lead` (`text` `caption`, `padX` `none`), trailing icon `chevronRight`: "Opening hours", "Lamp list".
4. Four numbers spread over the width with vertical Dividers between them, each Text bodyStrong over Text micro muted: "212" / "Lamps"; "14" / "Quays"; "38" / "Walks"; "3" / "Boats". They wrap when they do not fit.
5. Edge to Edge: Tabs, look `reddit.page` (`text` `bodyStrong`), width `fill`: "Diary" selected, "Maps", "Songs", "Notes".
6. Button secondary compact, look `reddit.filter` (`secondaryColor` `textMuted`, `outlineColor` `strong`, 36 high), the glyph of `refRedditThread` with two lines and rings, "Only with pictures".
7. `lg` under it, a pressable Surface, `raised`, look `reddit.row` (`radius` `md`, `pad` `md`, no elevation), with a Split Row: Icon `eye` and Text body "Guests can read this page from May"; Icon small `chevronRight`. An Edge to Edge Divider.
8. Two posts as on `refRedditFeed`, the votes of the first in the look `reddit.voted` (accent), one with an Image, ratio `wide`, and one with Text body muted.

### `refRedditActivity`: News

View in `reddit`, dark. Drawn on the web only. Follows the layout of the page of notices in the Reddit mobile app. The layout follows a picture of the app.

Screen Scaffold with Top Bar (leading `menu` with an accent dot, title "News", actions `moreVertical` "More", `mailOpen` "Mark all as read", `below`: Tabs, look `reddit.news` (`text` `bodyStrong`, `itemHeight` `controlSm`), width `scroll`, "Unread" selected, "Everything") and the Tab Bar of `refRedditFeed` with News selected. The parts stand against each other without a gap. A band is a Page Section.

1. A band, ground `sunken`, with a Card, look `quiet`: Text labelSmall "Quiet after ten?" with Icon Button `close` "Put this away" at its end, Text caption muted "What comes in at night can wait in a pile and be there with your morning coffee.", and at the end of a Split Row Button tertiary "Leave it" and Button primary "Hold it", compact, look `reddit.count`.
2. A band, ground `raised`, look `reddit.list` (`padY` `none`), with a plain List Group of four List Items, three lines, each with a leading Avatar small and all but the last with a trailing Image, look `small`, ratio `square`, 40 units wide. The age is the `meta` line under the second text.
3. Split Row, `glyphEdge` `end`: Text bodyStrong "From further away"; Icon Button tertiary compact `chevronUp` "Hide what is further away".
4. A band as in 2, with two rows. The button of 3 hides it.

### `refBoltHome`: Travel home

View in `bolt`, light. Drawn on the web only. Follows a picture of the home screen of the Bolt mobile app.

Screen Scaffold with the Tab Bar (Start `home` selected, Trips `receipt`, Me `user`) and no Top Bar.

1. Edge to Edge, `scroll`: Carousel, `peek`, items 347 wide, of two Inline Notices, info, `bell` and `gift`, each with a dismiss button.
2. Text title "Out before the rain?".
3. Grid of two: four sunken Surfaces, corner `sm`, each round a Media Tile, `wide`, `center`, with a drawn vehicle; the last has a Tag "New", accent, on its picture.
4. Surface, sunken, corner `sm`, look `bolt.field`, round a Split Row: a Button, look `bolt.search`, `medium`, tertiary, `search`, "Which pier?"; at its end a Button, look `bolt.later`, compact, `calendarClock`, "At dusk".
5. A plain List Group of three List Items, look `disc`, two lines, with leading icons.

### `refBoltChoose`: Choose a car

View in `bolt`, light. Drawn on the web only. Follows the layout of the ride choice of the Bolt mobile app.

A drawn map fills a Screen Scaffold, placement `fill`. Over it an open Bottom Sheet, detent `content`, title "Four cars close by", in its `foot` a List Item with how to pay and, at its end, an Icon Button primary `match` `calendarClock`, and one action "Ask for a Wren".

Its content: four List Items, three lines: a square Image of a drawn vehicle, title, subtitle, Text heading with the price at the end. The first is selected. Dividers, inset `start`, between the others.

### `refBoltRide`: Car on its way

View in `bolt`, light. Drawn on the web only. Follows the parts of the ride in progress of the Bolt mobile app; no picture of it was seen.

The map of `refBoltChoose`. In `floatingTop` a raised Surface with a Split Row: Status Label, Icon `arrowRight`, Text caption; at the end an Icon Button `plus`. At its bottom a raised Surface with a grabber, drawn by the screen, that stays over the map without a scrim. It scrolls over the map and under the Surface at the top, in a region named "The trip, over the map", when it does not fit:

1. Split Row: Text display "Here in 4 min" over Text caption; at the end a wide Image of the car.
2. List Item with the driver: Avatar large, title icon `star`, subtitle, Tag with the plate.
3. Grid of three Icon Buttons, secondary, label `below`: `phone`, `send`, `shield`.
4. Step List with two stops, the first current. Then how to pay with the price, and Button secondary, `fill`, "Cancel the car". Edge to Edge Dividers between the parts.

### `refBoltActivity`: Trips so far

View in `bolt`, light. Drawn on the web only. Follows a picture of the list of past trips of the Bolt mobile app.

Screen Scaffold, look `roomy`, with a large Top Bar, "Trips", action `sliders`, and the Tab Bar of `refBoltHome` with Trips selected.

1. Card, look `tight`, plain, media `top`: the map of `refBoltChoose`; under it a square Image of a drawn vehicle, and beside it Text body and Text caption muted, with Text body muted for the price at the end, and below these words one Button, look `bolt.small`, compact, secondary, "Row again".
2. A List Group, look `ruled`, of four List Items of the same kind, look `bolt.past`.

### `refBoltAccount`: Me

View in `bolt`, light. Drawn on the web only. Follows a picture of the page about the person in the Bolt mobile app; the rows after the ninth were not seen.

Screen Scaffold, look `roomy`, with a large Top Bar, "Me", without actions, and the Tab Bar of `refBoltHome` with Me selected.

1. Split Row: Text heading over a row with an Icon `star`, solid, accent, Text label and an Icon `info`; at the end a large Avatar `camera`.
2. A List Group, look `ruled`, of six List Items, look `plain`, one line, with a leading icon and a chevron: `user`, `card`, `note`, `shield`, `pin`, `settings`.
3. A band from edge to edge, `sm` high, drawn by the screen, with the round corners, `lg`, of the part before it and the part after it.
4. A List Group of the same kind with three List Items, look `bolt.place`, two lines, `heart`, `bag`, `ticket`; the second has a Badge, count 2, accent, before its chevron.

### `refBoltRoute`: Crossing

View in `bolt`, light. Drawn on the web only. Follows a picture of the route entry of the Bolt mobile app.

Screen Scaffold, look `roomy`, with a Top Bar, leading `close`, a button with the look `bolt.bare`, "Crossing".

1. A Field Group, rail `marks`, "The trip", of two Text Inputs, the first filled, the second focused and empty with an Icon Button `map`, compact, secondary, at its end; beside it, one level with each row, an Icon Button, tertiary: `plus` "Add a stop", `swap` "Turn the trip around".
2. A List Group, look `ruled`, of seven List Items, look `bolt.place`, two lines, with a leading icon and a trailing value that says how far it is.

### `refTradeRepublicHome`: What you own

View in `traderepublic`, dark. Drawn on the web only. Follows a picture of the first page of the Trade Republic mobile app, from the top to the first rows of the list.

Screen Scaffold without bars. In `floatingBar` a Button Group, `fill`: "Find a shop" `search`, "Swap jars" `swap`. The parts are `xl` apart.

1. In the middle a Button, compact, secondary, look `quiet`, `gift`, with a piece of news.
2. Split Row: Tabs, look `title`, "Shelf" selected and "Purse"; at the end a small Avatar, look `quiet`. On `refTradeRepublicProfile`, where neither is chosen, the Avatar has no look.
3. Text bodyStrong muted over Text title with the total and its change, a solid Icon `triangleUp` and Text bodyStrong. Tabs with five ranges, "Week" to "Ever", "Year" selected. Charts `sparkline`, 144 tall, which follows the chosen range.
4. Edge to Edge, `scroll`: Carousel, `peek`, items 184 wide: Text caption muted over a mini Avatar, Text caption and a change.
5. Carousel, `peek`, items as wide as the page, of three Cards, `tonal`: Text bodyStrong with an Icon `chevronRight`, small, over a Page Indicator that says which of the three it is; at the end an Icon Button `close`, compact, tertiary.
6. Split Row: Text bodyStrong; at the end a Button, look `quiet`, compact, tertiary, "This year" with `chevronDown`.
7. A plain List Group of four List Items, look `tight`, two lines, with a mini Avatar and, at the end, a Charts `sparkline`, 20 tall and `controlMd` wide, and a change: a solid Icon `triangleUp` or `triangleDown` and a Status Label in the colour of the sign.

### `refTradeRepublicItem`: One company

View in `traderepublic`, light. Drawn on the web only. The part down to the chart, and the two buttons, follow a picture; what is between them is unverified.

1. Split Row: small Avatar; at the end an Icon Button `plus`, secondary, compact.
2. Stat Tile, trend `up`, then Tabs and Charts as on `refTradeRepublicHome`.
3. Sections: "Yours" with Key Value Rows; "In numbers" with a Grid of two of Stat Tiles; "Who they are" with Text body muted.
4. In `floatingBar` a Button Group, `fill`: "Buy", "Sell".

### `refTradeRepublicLog`: In and out

View in `traderepublic`, light. Drawn on the web only. Follows the layout of an interest page with its transactions.

1. Page Header with a title and a subtitle.
2. A plain List Group: a List Item with a Status Label, success, and three Key Value Rows.
3. Section Header "Drops", action "All"; List Items, two lines, with a large Icon and Text bodyStrong with the amount, muted while it is still to come.

### `refTradeRepublicBrowse`: Round the harbour

View in `traderepublic`, dark. Drawn on the web only. Follows a picture of the page for finding things in the Trade Republic mobile app; what the last cards hold is partly covered there and unverified.

Screen Scaffold without bars. In `floatingBar` a Search Field, "Try soup", and an Icon Button `filter`, look `traderepublic.filter`, secondary, over a Bottom Fade.

1. A grabber drawn by the screen, since the app shows this page as one that was pulled up. Page Header with a title only. Edge to Edge, `scroll`: Chips, single selection, scrolling: "Harbour" selected, "Hills", "Odd ones".
2. Edge to Edge, `scroll`: Carousel, `peek`, items 140 wide: Text caption muted over Text caption and a change.
3. Section "Heard on the pier": a Carousel, `peek`, items 108 wide, of Cards, look `quiet`, plain, each with a mini Avatar, a small Charts `sparkline`, Text labelSmall and a change.
4. Section "Workshops and boats": an illustration, drawn by the screen: nine blocks sized by worth and coloured by their change, each with an arrow up or down. Its label counts the blocks that are up and down and names the largest. After it, for a screen reader, a list with the nine names and signed changes; under it Text caption muted.
5. Section "Odd ones": a Carousel, `peek`, items 264 wide, of Cards, `tonal`, with two Split Rows.

### `refTradeRepublicProfile`: Odile at home

View in `traderepublic`, dark. Drawn on the web only. Follows a picture of the page about the person in the Trade Republic mobile app.

The scaffold, the buttons and items 1 and 2 of `refTradeRepublicHome`, with neither page chosen.

1. Page Header: eyebrow "Just you", title "Odile Marsh".
2. Edge to Edge, `scroll`: Carousel, `peek`, items 128 wide and all 103 tall, of three Cards, look `quiet`, plain: Text bodyStrong muted over a tiny Avatar Group, its second Avatar with the look `traderepublic.more`, Text bodyStrong, or a tiny Avatar `mail`, look `quiet`.
3. Section "In the back room": a plain List Group of four List Items, look `traderepublic.entry`, two lines, with a leading tiny Avatar: `phone`, `file`, `folder`, `settings`. The first has the tone `link` as a whole, and its Avatar the look `traderepublic.help`.

### `refTradeRepublicPin`: Unlock with a code

View in `traderepublic`, dark. Drawn on the web only. Follows a picture of the code entry of the Trade Republic mobile app.

Screen Scaffold without bars, placement `spread`.

1. Page Header with a title only. About half way between it and the keys, in the middle, a Code Input, `four`, `secure`, two digits filled, and a Link, standalone, quiet, "Answer the riddle" `chevronRight`.
2. At the bottom edge, `lg` apart: Text caption muted with an inline Link "Pick another"; Edge to Edge, four Grids of three, `xl` apart, with ten Buttons, look `traderepublic.key`, tertiary, `fill`, and an Icon Button `arrowLeft`, `large`, tertiary, "Take back the last digit"; an Icon Button `chevronLeft`, look `traderepublic.foot`, secondary, "Back".

### `refZalandoHome`: Shop feed

View in `zalando`, light. Follows the layout of the first tab in the Zalando mobile app. Drawn on the web only. Parts 1 and 2 follow a picture of the page as it is; the two columns follow an older public picture, and their place here is unverified.

1. `sm` apart: a Split Row with Text title, a secondary `mini` Button `star` and a `bell` button; a muted overline with an `info` glyph; a Surface, `inverse`, with two lines of Text heading and, in the other mode, a row of Links that is cut off at its end. The app draws it in two shades of its orange.
2. A maker with a tertiary Button, look `zalando.link`, a muted overline, an Image 25 to 12, a Carousel, `peek`, 105 wide, look `tight`, that ends at the page's edge, of Picture Overlays, mode `theme`, each an Image 5 to 7 with a compact heart Icon Button, look `onPicture`, at `topEnd`, and a Split Row with two Texts and a `more` button.
3. A Surface, `sunken`, with three tall Images held like cards, the middle one in front, laid out by the screen.
4. Two columns of uneven height, laid out by the screen: Images with an Avatar and a caption or a Text label under them, and a tonal Card that holds an Image.

Screen Scaffold, look `tight`, `floatingEdge` `attached`, `startPlace` `side`; the page starts `md` higher than the scaffold puts it. In `floatingStart` a Floating Action Button, `sparkles`. Tab Bar without labels: `home`, `search`, `heart` with a count, `bag`, `user`.

### `refZalandoFind`: Where to look

View in `zalando`, light. Follows the layout of the second tab in the Zalando mobile app. Drawn on the web only.

Screen Scaffold, look `tight`.

1. Top Bar with a Search Field and a secondary `sparkles` button, `match`; `below` it Tabs, `fill`, with three places to dress for, the second selected.
2. Edge to Edge, flush `top`: a plain List Group of thirteen rows with a chevron, the tenth in `danger`.

### `refZalandoList`: Kept things

View in `zalando`, light. Follows the layout of a list under the third tab in the Zalando mobile app. Drawn on the web only.

1. Top Bar, look `ruled`, with `back` and a title.
2. Chips, `single`, three, the first chosen.
3. Edge to Edge, a plain List Group of two things, each laid out by the screen, with a Divider under the last: an Image as high as the row, Texts for maker, name and price, then the old price and the size or two lines about earlier prices, a Tag, look `plain`, with the delivery, and at the end Icon Buttons `more`, `bell`, secondary with look `quiet`, and, primary, `bag`, the last two `match` and touching.
4. Inline Notice, `neutral`, dismissible, with a picture and a link.
5. Two more things. Of the first there is none left: a Tag, look `quiet`, `danger`, and no `bag` button.

Screen Scaffold, look `zalando.white`.

### `refZalandoBoards`: Kept and sorted

View in `zalando`, light. Follows the layout of the third tab in the Zalando mobile app. Drawn on the web only. The end of the last part is cut off in the picture and unverified.

1. Split Row with Text title, a muted caption and a `chevronRight` button; under it one large Image and four small ones, laid out by the screen.
2. Section Header; Grid of two with one bundle: a Surface, `sunken`, look `tight`, around one large Image and three small ones, laid out by the screen, with Text labelSmall and overline under it.
3. Page Section, ground `subtle`: Text title, Text caption, and a Carousel, `peek`, 160 wide, look `roomy`, of three bundles.

Screen Scaffold, look `roomy`; the page starts `md` higher than the scaffold puts it. In `floatingCenter` a primary `medium` Button, look `zalando.block`, `grid`. The same Tab Bar, `heart` selected.

### `refZalandoAccount`: What hangs here

View in `zalando`, light. Follows the layout of the last tab in the Zalando mobile app. Drawn on the web only.

1. Tonal Card, look `zalando.level`, `md` nearer to both edges than the page, with a line of Text and a Tag, look `plain`, Text heading, Text caption, and a `chevronRight` button. The app fills this card with a gradient of its orange.
2. Text display.
3. In one line, laid out by the screen: Chips, `single`, three, the second chosen; a vertical Divider, look `zalando.between`; a secondary Button, look `zalando.plain`.
4. A Section Header with `band` `sunken`, and a plain List Group of seven rows with a glyph and a chevron, one with a Tag, look `quiet`.

Screen Scaffold, look `roomy`; the page starts `sm` higher than the scaffold puts it. The same Tab Bar, `user` selected.

### `refZalandoItem`: One coat

View in `zalando`, light. Drawn on the web only. No picture except of the size field; the rest is unverified.

1. Edge to Edge, `flush: top`, a Picture Overlay, mode `theme`, around a paged Carousel, `indicator` `over`, of three square Images, with a `zoomIn` button, look `onPicture`, at `topEnd`, which opens the Image Viewer.
2. Maker with a Tag, name, price and old price, a star with a sentence.
3. Four small tall Images to choose a colour by, laid out by the screen.
4. Inline Notice, neutral; Select, `field`, empty; a List Item about delivery; Accordion, `multiple`, with three parts; a Carousel of things that go with it.
5. Toolbar with Button `fill` "Add to bag" and an Icon Button `heart`.

Overlay `sizes`: a Bottom Sheet with a `close` button in its head and a Picker, `list`, in which the sizes of which none are left are disabled.

### `refZalandoGrid`: Things to buy

View in `zalando`, light. Drawn on the web only. No picture; unverified.

1. Top Bar with `back`, a title, a subtitle, `sliders`, which opens the filters, and `search`.
2. Scrolling Chips, `multiple`.
3. Grid of two with six things for sale, as in the last Carousel of `refZalandoItem`: each a Picture Overlay, mode `theme`, around a tall Image on nothing, with a compact heart Icon Button, secondary, look `onPicture`, at `topEnd` and, when it is reduced, a Tag, `danger`, at `bottomStart`; under it Text label with the maker, Text caption with the name and the price, with what it was when it is reduced.

Overlay `filters`: a full Bottom Sheet with a `close` button in its head, Chips for order, size and colour, a Slider for the highest price, a Switch, and two actions.
