---
name: design-system-style
description: "Design system styles: use to add or change a style (a whole look) or a colour theme of the design system library, or to give a style its own drawing of a component."
---

# Design system style

A style is one JSON file in `shared/design-system/styles/`. Android, iOS and the
web gallery read the same file, so a new look needs no platform code unless it
names a custom renderer. Read `shared/design-system/README.md` first; it is
the contract and wins over any renderer.

1. **Start from the nearest style.** Copy it to `styles/<id>.json` and set
   `id`, `name` and `blurb`. Pick the one closest in structure, not colour.
2. **Themes.** Each theme needs every colour role in `light` and `dark`.
   `accent` is a fill; `accentText` must read on `bg` and `surface`.
3. **Token scales.** Typography, shape, spacing, size, stroke, icon stroke,
   elevation, motion, state. Move these before touching components: most of a
   look comes from here.
4. **Component settings.** Go through every component in `catalog.json` and
   override a setting only where the default gives the wrong look. Use only
   the values the catalogue allows. A setting you want that does not exist is
   a catalogue change (`design-system-library` skill), not a private key.
5. **Custom drawing, rarely.** When no setting can express it, name a
   `renderer` (`<style>.<component>`) and build that drawing on Android, iOS
   and the web. A platform that lacks the key falls back to the default
   drawing, so record a missing one as a gap on the issue.
6. **List it** in `styles/manifest.json`.
7. **Check.** `npm run design-system:sync`, then `npm run design-system:check`. It
   validates every value and fails on contrast under 3:1.
8. **Look.** Capture the Compare page, the sample screens and a few component
   pages on all three renderers (`design-system-playground` skill) in light
   and dark. A style is done when it looks like a different product from the
   others on every sample screen, and nothing is clipped or unreadable.

Changing an existing style follows steps 2 to 8 for the part that changed.
