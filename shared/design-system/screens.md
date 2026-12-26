# Sample screens

The playgrounds show these screens so a style can be judged on whole pages,
not single components. Every renderer builds the same screens with the same
text, from library components only, top to bottom as listed. The app is
invented: Trail, for planning walks. The reference screens at the end have
invented content of their own. Nothing here is real data.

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

## Interaction

The screens are live in every playground, so a style can also be judged by how
it reacts to touch. The lists above describe the first state, which is what
captures show. From there:

1. **Controls keep their own state.** Switch, Checkbox, Radio Group, Segmented
   Control, Slider, Stepper, Select, Accordion and Chips with single selection
   all change when used. Text Input, Text Area
   and Search Field can be typed in, and the Search Field's clear button works.
   A Carousel is swiped, and an Inline Notice's close button removes it.
   Nothing else on the screen changes with them.
2. **Everything else that looks tappable is tappable.** Buttons, Icon Buttons,
   Top Bar actions, a Floating Action Button, Links, Section Header actions,
   Chips without selection, the items of a Tab Bar and of Tabs other than the
   selected one (the selection stays where it is, since the screen has nowhere
   to go), and every List Item (unless its only job is to hold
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
6. A Bottom Sheet and a Menu close on a tap outside them; a Dialog does not.
   Menu rows other than the one named below close the Menu and show the tap
   notice. "Done" and "Cancel" only close what they are in.
7. A List Item that holds a button of its own (a track's "More") is two
   targets: the row and the button each show their own pressed state.
8. Everything a person did on a screen survives a change of style, theme or
   mode: text typed, controls changed, the selected track, an open overlay and
   the scroll position. The playground's "Reset" button, or leaving the
   screen, puts it back in the first state.
9. On `overlays` the modal overlays keep keyboard focus inside and close with
   Escape or the system's back, as everywhere. "Reset", or picking an overlay in
   the screen's control, opens it again.

These screens do more than the tap notice; one that is not listed does not:

| Screen | What happens |
| --- | --- |
| `signIn` | "Sign in" shows its `loading` state for 1.5 seconds, then a Snackbar, tone `success`, "Signed in" |
| `home` | "Save" on the first Card becomes "Saved" with a leading `check`, and back again |
| `route` | The `share` action opens the Bottom Sheet "Share route" from `overlays`, and its rows and "Done" close it. The `more` action opens the Menu from `overlays`; "Delete" opens the Dialog, and its "Delete" closes it and shows a Snackbar "Route deleted" with the action "Undo". "Save for later" shows a Snackbar, tone `success`, "Route saved", action "Undo". The Code Snippet's copy button shows "Copied" |
| `settings` | "Units" changes its value between "Kilometres" and "Miles". "Delete account" opens a Dialog, kind `destructive`, title "Delete your account?", body "This cannot be undone.", actions "Cancel" and "Delete"; "Delete" closes it and shows the tap notice |
| `overlays` | One overlay at a time through the screen's control. Buttons inside the open overlay only show the tap notice; the control decides what is open |
| `refHex` | "Review" opens the Bottom Sheet "Permission requested". "Deny", "Always" and "Allow once" only close it, as does a tap outside. "Say what to do instead" closes it and shows the tap notice |
| `refSpotify` | Tapping a track makes it the selected one. The play button changes to `pause` and back |
| `refSpotifySearch` | "Follow" becomes "Following" and back, and so does "Following". The mini player's play button changes to `pause` and back |
| `refSpotifyHome` | The mini player's play button changes to `pause` and back |
| `refWiseRecipients` | The notice's close button removes it |
| `refWiseHome` | The Page Indicator follows the Carousel. The `info` notice's close button removes it. "Hide balance" changes every amount on the page, the total and those in the account cards, to "••••" and itself to `eye` "Show balance", and back |

## Reference screens

These screens test how close a style comes to the app it is modelled on. Each
follows the layout of one real app's screen, with invented content and no logo,
photo or artwork from the app. Nobody's name, number or messages are copied from
a screenshot. Judge each in the style and mode it names; it still has to render
in every style. Galleries show them in their own group.

### `refLinear`: Project page

View in `linear`, dark. Follows the layout of a project page in the Linear mobile app.

Screen Scaffold with Top Bar (leading `back`, no title, actions Icon Button `plus` "Add", Icon Button `more` "More") and a bottom bar holding a Tab Bar, labels `none` (Inbox `inbox`, Search `search`, Pulse `bolt`, Projects `send` selected), with a Floating Action Button `edit`, icon only, "New issue", beside it.

1. Text caption subtle "P-18"; below it a row with Icon `globe` (large, accent tone) and Text title "Open the harbour routes".
2. Tabs, scrolling to the screen's edges: "Overview", "Activity", "Projects" selected, "Top Priority".
3. Section Header "In Progress", with no gap to its rows. Plain List Group of List Items, one line, each with a leading Icon (medium, in the tone given, `solid` where the glyph can be) and a trailing Tag with an icon and no text: "Low-battery route saving" `bolt` warning, on track; "Offline maps - Coast pilot" `phone` default, on track; "Live Walk Sharing with Friends" `pin` accent, on track; "Regional ticket prices" `card` info, off track; "Island launch" `send` accent, on track; "Planned Group Walks" `calendar` danger, at risk.
4. Section Header "Discovery", same rows: "Clearer turn-by-turn view" `globe` success, on track.
5. Section Header "Idea", same rows: "Yearly summary for guides and their groups" `chart` muted, on track. The title is cut to one line.

The status Tags are success `check` "On track", warning `clock` "At risk" and danger `chevronDown` "Off track"; the text is the accessibility label.

### `refSpotify`: Playlist

View in `spotify`, dark. Follows the layout of a playlist page in the Spotify mobile app.

Screen Scaffold, no top bar and no bottom bar, `wash` `#2B2D5B` (the cover's sky).

1. Image `sample:2`, ratio `square`, centred, 73% of the content width.
2. Text title "Slow Trains"; a row with Avatar small, picture `sample:5`, and Text bodyStrong "Robin"; a row with Icon `globe` (small, muted) and Text body muted "1h 52m".
3. One line with two ends. Start: Icon Buttons tertiary `download` "Download", `user` "Invite", `more` "More", the first glyph on the page's edge. End: Icon Button tertiary `refresh` "Shuffle", Icon Button primary `play`, solid, "Play" (`pause`, solid, while playing).
4. Chips, selection `none`, scrolling to the screen's edges, each with a leading icon: "Add" `plus`, "Mix" `sliders`, "Edit" `list`, "Sort" `filter`, "Name" `edit`.
5. Plain List Group of List Items, two lines, each with a leading Image (ratio `square`, the picture given) and a trailing Icon Button tertiary compact `more`: "Platform Nine" / "THE LAST BUS" `sample:3`, selected; "Window" / "Paper Harbour" `sample:4`; "Night Ferry" / "Low Tide Club" `sample:6`; "Two Stops Early" / "Fern and Fox" `sample:1`.

### `refWise`: Cards

View in `wise`, light. Follows the layout of the Cards page in the Wise mobile app.

Screen Scaffold with Top Bar (size `large`, title "Cards", action Floating Action Button small, extended, no glyph, "Order a card") and Tab Bar (Home `home` selected, Card `card`, Recipients `user`, Payments `send`). Parts are `xxl` apart.

1. Surface, level `inverse`, corner `md`, centred, 85% of the content width, in a bank card's proportions (1.586 to 1), drawn as an invented payment card. On its top line, at the two ends: Icon `card` (large, inverse tone) and Text heading inverse "Trail". Half way down, at the start: a Surface, level `raised`, corner `xs`, 40 by 30 units, with no content (the chip; `sunken` is see-through in some styles and would not show). On its bottom line, at the start: Text label inverse "ROBIN OAKES".
2. A centred row, gap `lg`: Text bodyStrong "Physical card" and Text bodyStrong "•••• 2718".
3. Grid of three, centred, 90% of the content width. Each cell is an Icon Button primary over a centred Text labelSmall in the accent tone: `grid` "Show PIN", `card` "Card details", `lock` "Freeze card".
4. Section Header "Manage card".
5. Plain List Group with one List Item: "Manage payment methods", leading icon `settings`, trailing chevron.

### `refHex`: Talk

View in `hex`, theme Graphite, light. Follows the layout of Hex Code's home screen while it waits for an approval. The app is this repository's own, so the wording is the app's.

Screen Scaffold with Top Bar (title "Needs input", `status` `warning`, no leading button, actions Icon Button `target` "Goal", Icon Button `settings` "Settings") and a bottom Toolbar holding Icon Button tertiary `paperclip` "Attach", Floating Action Button extended, width `fill`, `mic`, "Hold to talk", and Icon Button danger `stop`, solid, "Stop". The content is one column, parts 1 to 3 `lg` apart and the rest `xl`, centred between the two bars; the space above and below it stays empty. When it is taller than that space it starts at the top and scrolls.

1. Text caption subtle "Waiting for you · Login screen rewrite".
2. Text display "The auth tests need a clean database. Waiting for your approval."
3. Text body muted "Next: Then run the auth tests."
4. Meter, kind `segments`, label "4 of 4 · Auth tests", value 0.75, `segments` 4, `valueText` empty.
5. One line with two ends. Start: Status Label success "1 running", then Link standalone, `quiet`, "Details", trailing icon `chevronRight`, `md` apart. End: Icon `refresh` (small, muted) and Text code subtle "now", `xs` apart.
6. Inline Notice, tone `warning`, title "Approval needed", body "bun run db:reset, bun test auth", action link "Review".

The overlay is a Bottom Sheet, detent `content`, title "Permission requested", no actions of its own, parts `sm` apart:

1. Text body muted "Run a command".
2. Code Snippet, block, two lines: `bun run db:reset` and `bun test auth`.
3. Text caption subtle "Always allows bun * in this project, from now on."
4. Action Tile, layout `inline`, `mic`, "Say what to do instead", no caption.
5. One line with two ends, `sm` further down. Start: Button danger compact "Deny". End: Button Group, row, hug: Button secondary compact "Always", Button primary compact "Allow once".

### `refSpotifySearch`: Search results

View in `spotify`, dark. Follows the layout of search results in the Spotify mobile app.

Screen Scaffold, no top bar; Tab Bar (Home `home`, Search `search` selected, Your Library `library`, Create `plus`); in the floating slot the mini player described below. Parts are `lg` apart, a part that starts with a Section Header `xl` after the one before it.

1. One line, `sm` apart: Icon Button tertiary `arrowLeft` "Back", its glyph on the page's edge, then a Search Field, tone `quiet`, value "l", filling the rest.
2. Chips, selection `none`, scrolling to the screen's edges: "Artists", "Playlists", "Genres & Moods", "Songs", "Albums".
3. Plain List Group, one List Item, two lines: "Low Tide Club" with `titleIcon` `verified` / "Artist", leading Avatar large, picture `sample:6`, trailing Button secondary compact "Following".
4. Section Header "Featuring Low Tide Club".
5. Carousel, `peek`, items 122 units wide, each an Image (ratio `square`) over a Text label, `sm` apart: `sample:3` "Harbour Hours"; `sample:5` "Low Tide Club Radio"; `sample:2` "Slow Trains".
6. Plain List Group of List Items, two lines: "Lanterns" with `verified` / "Artist", leading Avatar large, initials "L", trailing Button secondary compact "Follow"; "Lark" with `verified` / "Artist", leading Avatar large, picture `sample:4`, trailing Button secondary compact "Follow"; "Weekly Finds" / "Playlist · Made for you", leading Image `sample:1`, trailing Icon Button tertiary compact `plusCircle` "Add"; "Long winter?" / "Genre", leading Image `sample:6`.
7. Section Header "Music videos".
8. Carousel, `peek`, items 280 units wide, Images ratio `wide`: `sample:2`, `sample:3`.

A Section Header and the Carousel after it are `sm` apart. The accessibility label of `verified` is "Verified".

**Mini player**, the same on both Spotify screens: a Surface, level `raised`, corner `sm`, as wide as the content, with no content of its own so that it has no padding. Over it lies one line, `sm` in from every edge and `sm` between its parts: Image `sample:6` (ratio `square`, 40 units, corners as in a List Item), a column of Text label "Night Ferry" over Text caption muted "Low Tide Club" that takes the room that is left, then Icon Buttons tertiary, their touch areas side by side: `devices` "Devices", `plusCircle` "Add", `play` (solid) "Play". The picture sets the height: the buttons, and the labels at a large text size, reach into the room above and below it. What gives way when the line is short of room is in the README's mini player reading. A Progress Bar, value 0.3, lies along the Surface's bottom edge, `sm` in from both sides.

### `refSpotifyHome`: Home

View in `spotify`, dark. Follows the layout of the Home tab in the Spotify mobile app.

Screen Scaffold, no top bar; the same Tab Bar with Home selected; the same mini player. Parts are `lg` apart, parts 3 and 4 `xl` after the one before.

1. One line scrolling to the screen's edges as a whole, `sm` apart: Avatar small, picture `sample:5`, accessibility label "Robin", then Chips, single selection: "All" (selected), "Music", "Podcasts", "Audiobooks".
2. Grid of two of Action Tiles, layout `inline`, no caption, each with a picture: "Night Ferry Radio" `sample:6`; "Weekly Finds" `sample:1`; "Slow Trains" `sample:2`; "Low Tide Club" `sample:3`; "Liked Songs" (no picture: glyph `heart`, solid); "Fern and Fox Mix" `sample:4`; "Paper Harbour" `sample:5`; "Two Stops Early Radio" `sample:1`.
3. Surface, level `sunken`, corner `lg`, at least 220 units tall, its content centred both ways, `sm` apart, with at least `xxl` of space above and below it: Text display in the accent tone "Your year in sound"; Text body in the accent tone "See which songs you and your friends share."; `lg` further down, Button primary compact "Let's go".
4. Section Header "Fresh this Friday".
5. Carousel, `peek`, items 164 units wide, each an Image (ratio `square`) over a Text caption muted, `sm` apart: `sample:3` "New songs from Fern and Fox and Lark"; `sample:4` "From artists you follow, plus picks for you"; `sample:2` "The week's quiet releases".

### `refLinearReviews`: Reviews

View in `linear`, dark. Follows the layout of the Reviews page in the Linear mobile app.

Screen Scaffold with Top Bar (no leading button, title "Reviews", actions Icon Button `compose` "New issue", Icon Button `more` "More") and a bottom bar as on `refLinear`: Tab Bar, labels `none` (Inbox `inbox` with a dot, Reviews `pullRequest` selected, My issues `focus`, Teams `chevronsUpDown`), with a Floating Action Button `note`, icon only, "New note", beside it.

1. Tabs, scrolling to the screen's edges: "Created" selected, "To review".
2. Section Header "Ready to merge", with no gap to its rows. Plain List Group of List Items, one line, the title cut to one line, each with a leading Icon `pullRequest` (medium, success tone) and a trailing value: "Offline map chip that never scrolls" "9d"; "Walk Lab: say which watch is paired" "9d"; "Watch: pair again on its own after a restart" "12d"; "Show the safety notes on every route page" "3w".
3. Section Header "Draft", same rows with Icon `pullRequestDraft`, muted: "#218 Route sharing with a live position" "18h"; "Move the route catalogue to its own service" "3mo".
4. Section Header "Merged", same rows with Icon `pullRequest`, accent: "Stop the route timeline jumping to its end" "20h"; "#204 Keep the newest spoken words in view" "20h"; "Log route ids only, never place names" "1d"; "Open the last walk from the lock screen" "1d"; "Keep the map centred when it is turned" "2d"; "Let a saved walk finish uploading on its own" "2d".

### `refLinearIssues`: My issues

View in `linear`, dark. Follows the layout of the My issues page in the Linear mobile app.

The same Top Bar with the title "My issues", and the same bottom bar with My issues selected.

1. Tabs, scrolling to the screen's edges: "Assigned" selected, with `trailingIcon` `filter`; "Created"; "Subscribed".
2. Section Header "Todo", with no gap to its rows. Plain List Group of List Items, one line, the title cut to one line, each with two leading Icons, `xs` apart, `priority` (muted) and `circle` (default): "Route card while it loads and when it is empty"; "Pick a map from a preview with filters"; "Polish the pace and climb numbers on a walk".
3. Divider, reaching the screen's edges.
4. Section Header "Backlog", same rows with `priority` and `circleDashed` (muted): "Count failed syncs by their cause".

### `refWiseRecipients`: Recipients

View in `wise`, dark. Follows the layout of the Recipients tab in the Wise mobile app.

Screen Scaffold with Top Bar (size `large`, title "Recipients", leading content Button secondary compact, leading icon `gift`, "Invite"; actions Button primary compact, leading icon `plus`, "Add" and Button secondary compact, leading icon `focus`, "Upload") and Tab Bar (Home `home`, Cards `card`, Recipients `users` selected, Payments `transfer`).

1. At the end of its line: Button secondary compact, leading icon `search`, "Search".
2. Section Header "All accounts", with a plain List Group of List Items, two lines, each with a leading Avatar large (initials) and a trailing chevron: "Mara Pryce" / "Card ending in 4410", "MP"; "Robin Oakes" / "robin@example.com", "RO"; "Tomas Faris" / "Card ending in 2087", "TF"; "Olive Marsh" / "Harbour Bank · 5521", "OM"; "Hugo Varga" / "Northern Savings · 3306", "HV".
3. At the foot of the content, against its bottom edge when there is room: Inline Notice, tone `neutral`, dismissible, media `sample:5`, no title, body "Find the friends who already walk with Trail.", action link "Open your contacts".

### `refWiseHome`: Home

View in `wise`, dark. Follows the layout of the Home tab in the Wise mobile app.

Screen Scaffold with Top Bar (no title; leading content Avatar medium, initials "RO", accessibility label "Robin Oakes", with a Badge dot in the danger tone; actions Button primary compact "Invite friends" and Button secondary compact, trailing icon `plus`, "Do more") and the same Tab Bar with Home selected.

1. Inline Notice, tone `danger`, emphasis `solid`: title "Your Trail account is paused.", body "One detail about you is still open.", action button "Finish setting up".
2. Text body muted "Total balance"; `xs` under it one line, `sm` apart: Text title "128.40 EUR", then Icon Buttons secondary compact `eyeOff` "Hide balance" and `chart` "Insights".
3. One line scrolling to the screen's edges, `sm` apart: Button primary compact "Send", Buttons secondary compact "Add money", "Request" and, with leading icon `focus`, "Upload".
4. Carousel, `peek`, items 88% of the content width, each a Card, emphasis `plain`, no title or body, with `xxl` of empty space above its content: a List Item, one line, "Main account", trailing chevron; a List Item, one line, "€128.40", leading Icon `globe` (small), trailing chevron; `sm` further down, Button secondary compact, leading icon `bank`, "Account details". The second Card is the same with "Savings" and "€0.00".
5. Page Indicator, two pages, the first current, centred.
6. Inline Notice, tone `info`, dismissible, icon `card`: title "Order a Trail card", body "Pay with the money you keep here."
