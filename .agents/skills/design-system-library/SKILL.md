---
name: design-system-library
description: "Design system library: use to add or change a component, a style setting, a token or an icon in the shared library that Android, iOS and the web gallery draw from shared/design-system."
---

# Design system library

One library, three renderers: `android/design-system`, `ios/DesignSystemKit`,
`scripts/component-gallery/library`. `shared/design-system/` is the contract;
a renderer that disagrees with it has a bug. The library is separate from
OpenCode Mobile's and Hex Code's own components (`design-system-component`
skill covers those).

1. **Change the contract first.** In `shared/design-system/`:
   - Component: its `catalog.json` entry with group, wave, summary, variants,
     states, content, and each style setting with a `type` or `options` and a
     default. Names are final once a renderer uses them.
   - A look that a setting cannot name yet: add the setting, with a default
     that keeps every existing style unchanged.
   - Anything the catalogue leaves open (a size, which colour role): add a row
     to the shared readings table in the README, so all renderers match.
   - Icon: add it to `GLYPHS` in `scripts/design-system/icons.mjs`, never to
     `icons.json` by hand. Add it to `MIRRORED` when it points along the reading
     direction, and to `SOLID` when it still reads filled in, with the paths to
     fill in `FILLED` when that is not all of them. A mark inside a filled shape
     disappears; such a glyph stays an outline. Run
     `npm run design-system:icons`, then add the id to `DSGlyph` on Android and
     iOS. A test on each fails until the two match.
2. **Sync and check.** `npm run design-system:sync`, then `npm run design-system:check`.
3. **Build it on the web first.** It is the quickest to see in every style and
   is the visual reference for the native ones. Recipe:
   `scripts/component-gallery/library/README.md`.
4. **Build it on Android and iOS.** Recipes: `android/design-system/README.md`
   and `ios/DesignSystemKit/README.md`. Public name `DS` + title, variant and
   state names from the catalogue, every setting read through the resolver,
   shared helpers for fill, shadow, press, focus and text. No parameter takes
   a colour, radius, font or padding.
5. **Playground pages** on all three. Register the component's sample; its
   Variants, States and Settings sections then come from the catalogue. Add the
   same extra examples everywhere, with the same captions, for what no variant
   or state shows: a slot, a long text, two things together. The rules are in
   `shared/design-system/playground.md`.
6. **Set it in each style** where the default is wrong for that look
   (`design-system-style` skill).
7. **Look and reconcile.** Capture the component in every style on all three
   renderers and compare. Each difference between renderers is fixed or
   recorded on the issue as a gap.
8. **Check** `npm run gallery:check` and `npm run gallery:test`, the Android unit
   tests and lint for both modules, the iOS package tests, and both playground
   builds.

A component that only one app needs stays in that app, built from library
components.
