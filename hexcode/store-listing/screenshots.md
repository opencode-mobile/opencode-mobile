# Hex Code store screenshots

Every screen comes from the app's sample sessions (`TodaySessionDemo`), so no
real session, project or computer shows up. The two stores have different
strips:

- **App Store:** ten frames, six app screens and four graphics.
- **Google Play:** eight frames, four app screens each followed by a graphic.

App Review rejected an eight-frame App Store strip under guideline 2.3.3
because only half the frames showed the app in use, and the four screens
looked alike at thumbnail size. Keep most App Store frames as real screens,
each one visibly different, and put a real screen first.

## The App Store strip

In store order. The first three show in search results.

| # | Kind | What it shows | Caption |
|---|---|---|---|
| 1 | Screen | A locked take, the words appearing as text | Hold to talk, let go to send |
| 2 | Graphic | The request as you say it, over the talk button ("Listening…") and loud voice bars | None: the quote is the headline |
| 3 | Screen | Home, OpenCode working: status card, to-do progress | Know what it's working on |
| 4 | Screen | The Details sheet: a queued message, a subagent and a shell command running, the to-do list | See its queue, subagents and to-dos |
| 5 | Graphic | The goal's target icon, and an example goal in the goal box, "active · round 7 of 50" | Give it a goal, and it keeps going |
| 6 | Screen | The permission sheet for two commands, with Deny, Always and Allow once | Approve commands from your phone |
| 7 | Screen | Idle card with a bulleted summary of the last reply | One short summary instead of a long chat |
| 8 | Graphic | A long chat receding into the distance behind the one summary card | No chat to scroll back through |
| 9 | Screen | The sample artifact open in the artifact viewer | Open its reports right on your phone |
| 10 | Graphic | Four of the app's artifact tiles, big, in a straight column | Charts, mock‑ups and reports, one tap away |

The phone is larger here than on Play (84 % of the width, from a third of the
way down), so the UI can be read in search results.

## The Google Play strip

| # | Kind | What it shows | Caption |
|---|---|---|---|
| 1 | Screen | Holding the talk button, the words appearing as text | Tell OpenCode what you want |
| 2 | Graphic | Voice, as on the App Store | None: the quote is the headline |
| 3 | Screen | Idle card with a bulleted summary of the last reply | One short summary instead of a long chat |
| 4 | Graphic | No chat, as on the App Store | No chat to scroll back through |
| 5 | Screen | Idle card with the report it made attached under the summary | Its charts and reports come attached |
| 6 | Graphic | Artifacts, as on the App Store | Charts, mock‑ups and reports, one tap away |
| 7 | Screen | Home, OpenCode working: status card, to-do progress | Know what it's working on |
| 8 | Graphic | Goal, as on the App Store | Give it a goal, and it keeps going |

## The look

The graphics use only the app's own look: its dark colour tokens, white
Inter Tight, and the artifact tile and goal box as the app draws them. They
stay in white and greys, with no accent colour, so the four read as one
set. The goal is in quotes inside the goal box, so it reads as an example of
what you might say, not as a promise about the app.

Captions are plain sentences, set the same way:

- One sentence, no full stop, in sentence case.
- All white (`text1`, `#f7f8f8`), Inter Tight semibold, letter spacing
  −0.025 em, centred, balanced across one or two lines.

The screens sit on the app's near-black (`#08090a`) with one row of rounded
voice bars behind them, and each phone shows its whole screen in a dark
frame.

Onboarding (Welcome, Scan) stays out: Apple doesn't count splash or sign-in
screens as the app in use.

## Sizes

| Store | Device | Size (portrait) | Count |
|---|---|---|---|
| App Store | iPhone with Dynamic Island, large display (6.9″) | 1320 × 2868 | 10 (the most allowed) |
| App Store | iPhone with Dynamic Island, medium display (6.3″) | 1206 × 2622, the 6.9″ files scaled | 10 |
| Google Play | Phone | 1080 × 2160 (2:1, the longest Play allows) | 8 (the most allowed) |

Upload both App Store sizes. The 6.9″ slot is under "View All Sizes in
Media Manager" in App Store Connect, and App Review checks it as well as the
6.3″ slot. Make the 6.3″ files with
`magick <file> -resize '1206x2622!' -quality 92 <out>`.

No iPad or tablet screenshots: Hex Code has no tablet layout yet. On
Google Play, leave the tablet slots empty.

## Other graphics

| Asset | Size | Source |
|---|---|---|
| App Store icon | 1024 × 1024, no transparency | Hex Code's app icon in its asset catalog |
| Google Play icon | 512 × 512 PNG | Exported from the same source |
| Google Play feature graphic | 1024 × 500 | Made with `npm run graphics:editor`, with the Hex Code mark and the line "Voice remote for OpenCode" |

## How they're made

The final images are in `screenshots/ios/` (1320 × 2868, `01-talk.jpg` to
`10-artifacts.jpg`) and `screenshots/android/` (1080 × 2160, `1-talk.jpg` to
`8-goal.jpg`), named in store order. The raw captures the screens are framed
from are in `screenshots/raw/`.

### 1. Capture the screens

Debug builds, dark appearance, with a clean status bar.

**iOS:** use the iPhone 16 Pro Max simulator, whose screen is natively
1320 × 2868. Set the status bar with
`xcrun simctl status_bar <udid> override --time 9:41 --batteryState discharging --batteryLevel 100 --wifiBars 3 --cellularBars 4`.
Then launch with these arguments and wait about 8 s, so the launch
animation's Dynamic Island has gone. Wait until the speech model has
finished downloading too, or its progress row shows above the talk button.

| Raw capture | Launch arguments | Then |
|---|---|---|
| `1-talk` | `-HexCodeDemoSetup YES -HexCodeDemoSession artifact -HexCodeDemoTake locked` | |
| `2-summary` | `-HexCodeDemoSetup YES -HexCodeDemoSession bullets` | |
| `3-artifact` | `-HexCodeDemoSetup YES -HexCodeDemoSession artifact` | |
| `4-progress` | `-HexCodeDemoSetup YES -HexCodeDemoSession card` | |
| `5-approve` | `-HexCodeDemoSetup YES -HexCodeDemoSession approval` | Tap the "Approval needed" row |
| `6-details` | `-HexCodeDemoSetup YES -HexCodeDemoSession card` | Tap "Details ›" |
| `7-viewer` | `-HexCodeDemoSetup YES -HexCodeDemoSession artifact -HexCodeDemoOpenArtifact YES` | |

**Android:** use the `store_phone` emulator (1080 × 2424). Turn on System
UI demo mode: clock `0941`, battery 100 and not plugged in, notifications
hidden. Snooze the Safety Center "screen lock" notification if it shows.
Then launch with `adb shell am start -S -n dev.opencode.hexcode/.MainActivity`
and these extras:

| Raw capture | Extras |
|---|---|
| `1-talk` | `--ez HexCodeDemoSetup true --es HexCodeSampleSession artifact --es HexCodeDemoTake locked` |
| `2-summary` | `--ez HexCodeDemoSetup true --es HexCodeSampleSession bullets` |
| `3-artifact` | `--ez HexCodeDemoSetup true --es HexCodeSampleSession artifact` |
| `4-progress` | `--ez HexCodeDemoSetup true --es HexCodeSampleSession card` |

Save the captures as `raw/<ios|android>/<name>.png`. (`raw/android/5-approve.png`,
the permission sheet, is kept but isn't in the Play strip.)

### 2. Frame the screens and draw the graphics

Two pages draw one frame each, at the store size, with headless Chrome:

- [The screen framer, `render.html`](screenshots/render.html), draws the
  wave, the caption and the phone. Pass it `?p=ios|android&i=<raw capture
  number>`; on iOS also pass `w=<store slot>`, which sets the wave. Run it
  from a folder that has `raw/` next to it.
- [The graphics page, `graphics.html`](screenshots/graphics.html), draws a
  graphic. Pass it `?p=ios|android&f=voice|chat|artifacts|goal`.

For example:

```bash
chrome --headless=new --hide-scrollbars --force-device-scale-factor=1 \
  --virtual-time-budget=6000 --window-size=1320,2868 \
  --screenshot=ios_1.png "file://$PWD/render.html?p=ios&i=1&w=1"
```

Use `--window-size=1080,2160` for Android. Save the results as JPEG, at
quality 92 with no alpha, under these names.

App Store, in `screenshots/ios/`:

| Frame | Page and parameters | File |
|---|---|---|
| 1 | `render.html`, `i=1&w=1` | `01-talk.jpg` |
| 2 | `graphics.html`, `f=voice` | `02-voice.jpg` |
| 3 | `render.html`, `i=4&w=3` | `03-progress.jpg` |
| 4 | `render.html`, `i=6&w=4` | `04-details.jpg` |
| 5 | `graphics.html`, `f=goal` | `05-goal.jpg` |
| 6 | `render.html`, `i=5&w=6` | `06-approval.jpg` |
| 7 | `render.html`, `i=2&w=7` | `07-summary.jpg` |
| 8 | `graphics.html`, `f=chat` | `08-no-chat.jpg` |
| 9 | `render.html`, `i=7&w=9` | `09-artifact.jpg` |
| 10 | `graphics.html`, `f=artifacts` | `10-artifacts.jpg` |

Google Play, in `screenshots/android/`:

| Frame | Page and parameter | File |
|---|---|---|
| 1 | `render.html`, `i=1` | `1-talk.jpg` |
| 2 | `graphics.html`, `f=voice` | `2-voice.jpg` |
| 3 | `render.html`, `i=2` | `3-summary.jpg` |
| 4 | `graphics.html`, `f=chat` | `4-no-chat.jpg` |
| 5 | `render.html`, `i=3` | `5-attached.jpg` |
| 6 | `graphics.html`, `f=artifacts` | `6-artifacts.jpg` |
| 7 | `render.html`, `i=4` | `7-progress.jpg` |
| 8 | `graphics.html`, `f=goal` | `8-goal.jpg` |
