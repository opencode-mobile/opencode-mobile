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
5. **Custom drawing, last.** When no setting can express a look, add a
   setting to the catalogue first: every style can then use it. Name a
   `renderer` (`<style>.<component>`) only for a drawing no other style could
   want, and build it on Android, iOS and the web. A platform that lacks the
   key falls back to the default drawing, so record a missing one as a gap on
   the issue. No shipped style names one today.
6. **List it** in `styles/manifest.json`.
7. **Check.** `npm run design-system:sync`, then `npm run design-system:check`. It
   validates every value and fails on contrast under 3:1, on a field's
   placeholder under 4.5:1 on that field's own fill, and on an `inverse` switch
   thumb too close to its track. Fix the colour, or pick another `field` or
   `thumbColor`. Then `npm run gallery:check`, which draws every component in
   every style.
8. **Look.** Capture the Compare page, the sample screens and a few component
   pages on all three renderers (`design-system-playground` skill) in light
   and dark. A style is done when it looks like a different product from the
   others on every sample screen, and nothing is clipped or unreadable.
9. **Describe it** in the "Shipped styles" table of
   `shared/design-system/README.md`.

Changing an existing style follows steps 2 to 9 for the part that changed. A
token moves every component that reads it, so capture the screens made for that
style again.

## A style modelled on an existing product

Linear, Spotify and Wise are styles of this kind.

- Take values only: colours, sizes, weights, radii, spacing. Never copy a
  logo, icon, image, illustration or font file. Approximate the product's
  typeface with the platform families, tuned by weight and tracking.
- Use the product's published tokens and stylesheets, its store screenshots, and
  screenshots of the running app that the user gives you. Keep a note of the
  source of each value while you work.
- Say what is real and what is derived in the "Shipped styles" table of
  `shared/design-system/README.md`. End the `blurb` with "Modelled on the
  <product> mobile app."
- A screenshot of a running app can show private data: names, addresses, account
  numbers, messages. Take only layout and values from it. Never copy anyone's
  data into a file, a file name, a commit or a report, and keep the screenshot,
  and any picture that shows it, out of the repository.
- Test it with a reference screen: pick one real screen, rebuild its layout
  from library components with invented text ("Add a sample screen" in the
  `design-system-playground` skill), and put the capture next to the real one.
  List what differs and whether a style value, a missing setting or uncopied
  content causes it.
