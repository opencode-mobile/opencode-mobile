# Design system, Android

`:design-system` draws the spec in `shared/design-system` (read its README
first; it is normative). `:design-system-playground` shows every component in
every style. Neither depends on the apps in this repository.

## Layout

Everything is under `src/main/java/dev/opencode/designsystem/`.

| Package | Holds |
| --- | --- |
| `spec` | The model of the JSON files. `DSLibrary.load(context)` returns the catalogue and styles; `DSGlyph` has one entry per icon |
| `theme` | `DSTheme(style, themeId, dark) { }`, the `DSTheme.<scale>` accessors, and `DSComponentStyle`, one component's resolved settings |
| `draw` | Helpers every component draws with: fills, shadows, press, focus, text, glyphs, custom renderers |
| `components/<group>` | One file per component, in its catalogue group's folder, and the group's `<Group>Renderers.kt` |

`src/main/assets/design-system` is a copy. Edit `shared/design-system`, then
run `node scripts/design-system/tool.mjs sync` from the repository root.

## Tokens and settings

| Call | Returns |
| --- | --- |
| `DSTheme.colors.accent` | `Color` |
| `DSTheme.type.body` | `DSTypeRole`; draw it with `DSLabel` |
| `DSTheme.shape.md`, `.space.md`, `.size.touch`, `.stroke.thin` | `Dp`. `dsShape(radius)` makes a radius a Shape |
| `DSTheme.elevation.low`, `DSTheme.state` | `DSElevation`, `DSStateStyle` |
| `DSTheme.motion.quickSpec()`, `.standardSpec()`, `.slowSpec()` | An animation spec with the style's duration and easing |

`val style = DSTheme.component("tag")` reads that component's settings. Use the
getter for the setting's `type` in the catalogue, with the setting's key:
`radius`, `shape` (the radius as a Shape), `stroke`, `elevation`, `space`,
`size`, `text`, `color`. Use `option(key)` for a setting with `options`,
`flag(key)` when they are `true` and `false`, and `color(key)` when they are
colour roles. A key the catalogue lacks throws in debug builds.

## Helpers

| Helper | Use it for |
| --- | --- |
| `dsFill(word, tone, stroke): DSFill` | A fill word from the spec, in a `DSTone` |
| `DSContainer(fill, shape, modifier, elevation) { }` | A filled shape. Draws its shadow and border and sets the content colour |
| `DSPressable(onClick, fill, shape, modifier, elevation, press, role) { }` | The same, pressable: touch size, press behaviour, focus ring, disabled look |
| `rememberDSPress(enabled, busy)` | The `press` of a control that can be disabled, or `busy` (no input, not dimmed) |
| `DSLabel(text, type, modifier, color, underline, maxLines, align)` | All text. Applies the role's font and upper case |
| `Modifier.dsNaturalWidth()` | First on a row whose label has `weight(1f, fill = false)`, so it also works in a horizontally scrolling parent |
| `DSGlyphMark(glyph, size, modifier, color)` | An icon inside a component |
| `Modifier.dsPressable`, `.dsContainer`, `.dsShadow`, `.dsFocusRing`, `.dsDisabled`, `.dsTouchTarget`, `.dsPressMotion` | The parts of the two containers, for a control whose pressable area and fill are different nodes |

`DSLabel`, `DSGlyphMark` and `DSSpinner` draw in the container's content colour
unless told otherwise. For a selected or checked control, add
`Modifier.semantics { selected = … }` or `toggleableState` to the modifier you
pass to `DSPressable`, and give it the matching `role`.

## Add a component

1. `components/<group>/DS<Title>.kt`: the variant enums, with the catalogue's
   names (`DSTagTone.neutral`), and the composable. No parameter takes a colour,
   radius, font or padding, and no number appears that a token has.
2. `DSLibraryTest`: one `assertVariant` line per variant enum.
3. Playground, `pages/<Group>Pages.kt`: add `"<catalogue id>" to { … }` with a
   `Section` per variant and state. The page header, the settings table and the
   comparison of all styles are generated.

```kotlin
package dev.opencode.designsystem.components.data

enum class DSTagTone { neutral, accent, success, warning, danger, info }

@Composable
fun DSTag(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
) {
    val style = DSTheme.component("tag")
    DSContainer(
        fill = dsFill(style.option("fill"), DSTone.of(tone.name), style.stroke("stroke")),
        shape = style.shape("radius"),
        modifier = modifier,
    ) {
        DSLabel(
            text = label,
            type = style.text("text"),
            modifier = Modifier.padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xxs),
            maxLines = 1,
        )
    }
}
```

For a pressed or focused specimen, wrap the component in
`DSForcedState(DSInteractionState.pressed) { … }`.

## Custom drawing

A component a style may draw its own way builds a configuration object and hands
it to `DSRendered` with its default drawing:

```kotlin
DSRendered(style, DSSwitchConfig(on, thumb), modifier) { config, drawn -> DefaultSwitch(config, drawn) }
```

Register the custom drawing in the group's `<Group>Renderers.kt`, under the key
the style file names:

```kotlin
DSRenderers.register<DSSwitchConfig>("slab.switch") { config, modifier -> SlabSwitch(config, modifier) }
```

A key with no registration, or one registered for another configuration type,
draws the default. Input and semantics stay in the component, outside
`DSRendered`. `DSSpinner` and `SlabSpinner` are the working example.

## Build and look

From `android/`:

```sh
../scripts/build-slot.sh gradle -- ./gradlew :design-system:testDebugUnitTest :design-system-playground:assembleDebug
```

From the repository root, after building:

```sh
scripts/design-system/capture-android.sh --out build/ds --styles opencode,slab --modes light,dark button compare
```

The playground opens anywhere with string extras: `page` (as above, or
`compare:<id>`, `screen:<id>`, `foundations`), `style`, `theme` and `mode`.
