---
name: design-system-playground
description: "Design system playground: use to run the library's playground on Android, iOS or the web gallery, to capture components and sample screens in each style, or to add or change a sample screen."
---

# Design system playground

Three places show the library in every style, theme and mode. They read the
same spec, so run `npm run design-system:sync` after changing
anything in `shared/design-system/`. `playground.md` there says what the three
share; change it first when a playground should behave differently.

| Where | Build or serve | Capture |
| --- | --- | --- |
| Web | `npm run gallery`, then open `/library/` | `node scripts/design-system/capture-web.mjs --out <dir> <page>...` |
| Android | `scripts/build-slot.sh gradle -- ./gradlew :design-system-playground:assembleDebug` from `android/` | `scripts/design-system/capture-android.sh --out <dir> <page>...` |
| iOS | `scripts/ios.sh build --app playground` | `scripts/design-system/capture-ios.sh --out <dir> <page>...` |

All three capture scripts take `--styles a,b` (default: every style) and
`--modes light,dark` (default: light, and both on the web), and write
`<platform>-<page>-<style>-<mode>.png`. A page is a catalogue id, `foundations`,
`components`, `screens`, `compare` or `screen:<id>` (ids in
`shared/design-system/screens.md`). Each script's opening comment lists its
other pages and options, such as right to left or a long page. The native
scripts take the shared emulator or simulator themselves, so build first and
never build inside `scripts/with-device.sh`.

Look at what you capture. Check each style on the sample screens in light and
dark before calling a change done: clipped text, weak contrast, a missing
border or shadow, or two styles that look alike are bugs.

## Add a sample screen

1. **Write it in `shared/design-system/screens.md`**: the bars, then the parts
   top to bottom, each with its component, variants, glyphs and exact text. All
   text is invented. A screen modelled on a real app goes under "Reference
   screens" and names the style and mode to view it in; what may be taken from a
   screenshot is in the `design-system-style` skill.
2. **Give it an Interaction row** there when a tap does more than show the tap
   notice.
3. **Build it on all three** from library components only: `screens/<group>.js` on
   the web, `screens/` and its list in `Screens.kt` on Android, `Screens/` and the
   `SampleScreen` enum on iOS. When a component cannot do what the screen needs,
   change the component (`design-system-library` skill).
   - A part that takes more than a sentence to describe, several components
     arranged with sizes or gaps of its own, is a missing component or option.
     Add it to the catalogue with its settings. A part built by hand cannot be
     tuned by a style, has no playground page, and each platform reads its
     description differently.
   - Leave a part as a composition only when one screen uses it and no style
     would draw it differently.
4. **Keep what a person does on it** when the style, theme or mode changes, and
   clear it on "Reset". The recipes are in each renderer's README.
5. **Name its id** in the opening comments of `capture-android.sh` and
   `capture-ios.sh`, which are also their usage text: each prints a fixed range
   of lines, so move the range when the comment grows. `capture-web.mjs` takes
   any id.
6. **Look at it** in every style, light and dark, at a large text size and right
   to left, and scroll to its end: nothing may be cut off or covered by a bar.
