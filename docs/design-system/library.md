# Design system library

An experiment (issue #1386): one component library whose whole look is
swappable. It is separate from the components OpenCode Mobile and Hex Code
use today, which the rest of this folder describes.

| Part | Where |
| --- | --- |
| The contract: catalogue, styles, icons, sample screens, playground rules, custom renderers | [`shared/design-system/`](../../shared/design-system/README.md) |
| Android library and playground app | `android/design-system`, `android/design-system-playground` |
| iOS package and playground app | `ios/DesignSystemKit`, `ios/OpenCode Mobile/Design System Playground` |
| Web renderer, inside the component gallery | `scripts/component-gallery/library` (`npm run gallery`, then `/library/`) |

## How it fits together

- **Core.** `catalog.json` lists every component with its variants, states,
  content and the style settings it reads. It names no colour, font or size.
- **Style.** One JSON file per look: colour themes, type, shape, spacing,
  stroke, elevation, motion, press behaviour, and per-component settings. A
  style can also name a custom renderer when settings cannot express a
  component's drawing.
- **Renderers.** Android, iOS and the web each load the same files and draw
  from them. App code calls `DSButton(emphasis: primary)` and never passes a
  colour or a radius, so changing the style changes every screen.

The styles that ship are OpenCode (today's app look), Hex (the Hex Code look), and
Linear, Spotify and Wise, which are modelled on the look of those three apps
to show how far a style can move from the first. They carry values only
(colours, type sizes, shape, spacing). No logo, image, icon or font comes from
those apps, and the project is not affiliated with them.

The playgrounds also show sample screens that react to taps. Some of them, the
reference screens, follow the layout of a real app's screen with invented text,
to test how close a style comes to that app.

## Working on it

The skills `design-system-style`, `design-system-library` and
`design-system-playground` cover adding a look, adding a component or an icon,
and running or capturing the playgrounds and adding a sample screen.
`npm run design-system:check` validates every style, its contrast included, and
fails when a platform's copy of the spec is stale. `npm run gallery:check` and
`npm run gallery:test` check the web renderer.
