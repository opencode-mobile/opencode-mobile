# Custom renderers

The drawings that styles name with `renderer`. Every platform draws a key the
same way; a platform that lacks one falls back to the default drawing. Sizes
here are the renderer's own geometry in units. Colours, strokes, shadows and
durations still come from the style.

## `slab.spinner`

Four square blocks in a 2 by 2 grid with a small gap. One block at a time is
solid in the spinner's colour and the others are faint; the solid one steps
round the grid clockwise, one step per quarter turn, with no easing.

## `slab.switch`

A square two-cell toggle with a `thick` border in `borderStrong`: two equal
cells side by side. The active cell is filled solid, `accent` when on and
`surfaceInverse` when off, and holds a short mono label, "ON" or "OFF", that is
hidden from accessibility. The `low` hard shadow sits under it, and pressing
sinks it. It must not read as a pill switch.

## `pebble.switch`

A borderless pill, 56 by 34. The track is `borderStrong` when off and
`accent` when on. The thumb is a 26 circle inset 4, in `surface`, with the
`low` shadow. While pressed it stretches to 32 wide, anchored to its resting
edge. It slides over `standard` with the style's easing. When on, the thumb
shows a small check in `accentText`.

## `ledger.switch`

A 44 wide `thin` horizontal rule in `borderStrong`, with no track box, and a
16 circle centred on it. Off: the circle is at the start, filled `bg`, with a
`thin` `borderStrong` outline. On: the circle is at the end, solid `primary`,
and the rule behind it is `thick` in `primary`. It slides over `standard`.

## `ledger.slider`

A `hairline` rule in `borderStrong` with 11 evenly spaced ticks below it, 6
tall, and 10 tall at the ends and the middle. The stepped kind draws one tick
per step. The part up to the value is a `thick` rule in `primary`. The thumb
is a 2 by 22 needle in `primary`, 4 wide while dragging.
