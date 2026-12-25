---
name: design-system-playground
description: "Design system playground: use to run the library's playground on Android, iOS or the web gallery, or to capture components and sample screens in each style."
---

# Design system playground

Three places show the library in every style, theme and mode. They read the
same spec, so run `npm run design-system:sync` after changing
anything in `shared/design-system/`.

| Where | Build or serve | Capture |
| --- | --- | --- |
| Web | `npm run gallery`, then open `/library/` | `node scripts/design-system/capture-web.mjs --out <dir> <page>...` |
| Android | `scripts/build-slot.sh gradle -- ./gradlew :design-system-playground:assembleDebug` from `android/` | `scripts/design-system/capture-android.sh --out <dir> <page>...` |
| iOS | `scripts/ios.sh build --app playground` | `scripts/design-system/capture-ios.sh --out <dir> <page>...` |

All three capture scripts take `--styles a,b` (default: every style) and
`--modes light,dark` (default: light), and write
`<platform>-<page>-<style>-<mode>.png`. A page is a catalogue id,
`foundations`, `compare` or `screen:<id>` (ids in
`shared/design-system/screens.md`). The native scripts take the shared
emulator or simulator themselves, so build first and never build inside
`scripts/with-device.sh`.

Look at what you capture. Check each style on the sample screens in light and
dark before calling a change done: clipped text, weak contrast, a missing
border or shadow, or two styles that look alike are bugs.
