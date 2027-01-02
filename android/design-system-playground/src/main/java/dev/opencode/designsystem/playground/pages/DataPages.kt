package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCardMedia
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselHeights
import dev.opencode.designsystem.components.data.DSCarouselIndicator
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSCodeColors
import dev.opencode.designsystem.components.data.DSCodeRun
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetCopy
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSCodeSnippetLines
import dev.opencode.designsystem.components.data.DSCodeSnippetTone
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.data.DSMediaTileAlign
import dev.opencode.designsystem.components.data.DSMediaTileBadgePlace
import dev.opencode.designsystem.components.data.DSMediaTileShape
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.data.DSMeterLayout
import dev.opencode.designsystem.components.data.DSMeterTone
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSCarouselLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private val wide: (SpecimenProps) -> Boolean = { true }

val DataPages: PageMap =
    mapOf(
        "card" to
            ComponentSample(wide, extra = { Cards() }, settings = { CardSettings() }) {
                val media = it.variant<DSCardMedia>("media")
                DSCard(
                    title = "Cabin by the lake",
                    body = CARD_BODY,
                    emphasis = it.variant("emphasis"),
                    media = media,
                    mediaContent =
                        if (media ==
                            DSCardMedia.top
                        ) {
                            ({ DSImage(DSSamplePicture.all[0], null, ratio = DSImageRatio.wide) })
                        } else {
                            null
                        },
                    // Only a card that is a button can be pressed or disabled.
                    onClick = if (it.state == "enabled") null else ({}),
                    enabled = it.enabled,
                )
            },
        "selectableCard" to
            ComponentSample(wide, extra = {
                PickOne()
                PicturedCards()
            }, settings = { ChoiceSettings() }) {
                var selected by rememberSaveable { mutableStateOf(it.state == "selected") }
                DSSelectableCard(
                    title = "Cabin",
                    selected = selected,
                    onClick = { selected = !selected },
                    body = "Quiet, by the water",
                    glyph = DSGlyph.home,
                    enabled = it.enabled,
                )
            },
        "tag" to
            ComponentSample(extra = { Tags() }, settings = { TagFills() }) {
                DSTag("Draft", tone = it.variant("tone"), size = it.variant("size"))
            },
        "badge" to
            ComponentSample(extra = { Badges() }) {
                DSBadge(kind = it.variant("kind"), tone = it.variant("tone"), count = 3, accessibilityLabel = "3 new")
            },
        "statTile" to
            ComponentSample(extra = { StatDetails() }, settings = { StatSettings() }) {
                val trend = it.variant<DSStatTileTrend>("trend")
                DSStatTile("42 km", "Distance", trend = trend, delta = "12%".takeIf { trend != DSStatTileTrend.none })
            },
        "meter" to
            ComponentSample(wide, extra = {
                SegmentTones()
                MeterRows()
            }, settings = { MeterSettings() }) {
                DSMeter(0.62f, "Storage", kind = it.variant("kind"), layout = it.variant("layout"), tone = it.variant("tone"))
            },
        "mediaTile" to
            ComponentSample(extra = {
                MediaTiles()
                MediaTileBadges()
            }, settings = { MediaTileSettings() }) {
                WalkTile(
                    shape = it.variant("shape"),
                    align = it.variant("align"),
                    enabled = it.enabled,
                    badge = it.badge,
                    badgePlace = it.variant("badgePlace"),
                )
            },
        "carousel" to
            ComponentSample(wide, extra = { CarouselWidths() }) {
                val indicator = it.variant<DSCarouselIndicator>("indicator")
                if (indicator == DSCarouselIndicator.over) {
                    PictureCarousel()
                } else {
                    SampleCarousel(it.variant("kind"), DSCarouselWidth.Fixed(160.dp), heights = it.variant("heights"))
                }
            },
        "pageIndicator" to
            ComponentSample(extra = { Positions() }) { DSPageIndicator(count = 5, current = 2, accessibilityLabel = "Page 2 of 5") },
        "codeSnippet" to
            ComponentSample({ it["kind"] == "block" }, extra = { SeveralLines() }) {
                Snippet("npm run build", it.variant("kind"), copied = it.state == "copied")
            },
    )

@Composable
private fun WalkTile(
    title: String? = "Hill walks",
    caption: String? = "Six easy routes",
    picture: Int = 1,
    shape: DSMediaTileShape = DSMediaTileShape.square,
    align: DSMediaTileAlign = DSMediaTileAlign.start,
    enabled: Boolean = true,
    label: String? = null,
    state: DSImageState = DSImageState.loaded,
    badge: (@Composable () -> Unit)? = null,
    badgePlace: DSMediaTileBadgePlace = DSMediaTileBadgePlace.top,
) = DSMediaTile(
    source = DSSamplePicture.all[picture - 1],
    onClick = {},
    modifier = Modifier.width(DSTheme.size.row * 2.5f),
    title = title,
    caption = caption,
    accessibilityLabel = label,
    shape = shape,
    align = align,
    enabled = enabled,
    state = state,
    badge = badge,
    badgePlace = badgePlace,
)

@Composable
private fun MediaTiles() {
    Block("words") {
        SpecimenRow {
            Specimen("title") { WalkTile(caption = null) }
            Specimen("caption") { WalkTile(title = null, caption = "Quiet routes for a rainy week, chosen for you") }
            Specimen("none") { WalkTile(title = null, caption = null, label = "Hills under a low sun") }
        }
    }
    Block("long words") {
        WalkTile(
            title = "Every walk that ends at a harbour with a late ferry home",
            caption = "From places you follow, plus a few picks for you and your friends",
            picture = 3,
        )
    }
    Block("circle, center") {
        WalkTile("Robin", "Guide", picture = 4, shape = DSMediaTileShape.circle, align = DSMediaTileAlign.center)
    }
    Block("picture failed") { WalkTile("Lost photo", state = DSImageState.failed) }
}

@Composable
private fun MediaTileSettings() {
    SettingSection("mediaTile", "pictureRadius", values = listOf("none", "sm", "lg")) { WalkTile() }
    SettingSection("mediaTile", "pictureHeight") { WalkTile(shape = DSMediaTileShape.wide) }
    SettingSection("mediaTile", "titleLines") { WalkTile("Every walk that ends at a harbour") }
}

private val stays = listOf("Hill hut" to 1, "Harbour room" to 3, "Old town loft" to 5, "Lake house" to 2)

@Composable
private fun SampleCarousel(
    kind: DSCarouselKind,
    width: DSCarouselWidth,
    button: Boolean = false,
    heights: DSCarouselHeights = DSCarouselHeights.own,
) = DSCarousel(
    pages =
        stays.map { (name, picture) ->
            {
                Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                    val ratio = if (kind == DSCarouselKind.paged) DSImageRatio.wide else DSImageRatio.square
                    DSImage(DSSamplePicture.all[picture - 1], name, ratio = ratio)
                    DSText(name, role = DSTextRole.bodyStrong)
                    if (button) DSButton("See ${name.lowercase()}", {}, emphasis = DSButtonEmphasis.secondary)
                }
            }
        },
    kind = kind,
    itemWidth = width,
    heights = heights,
    accessibilityLabel = "Places to stay",
    positionLabel = { "Page $it of ${stays.size}" },
)

@Composable
private fun PictureCarousel() =
    DSCarousel(
        pages = stays.map { (name, picture) -> { DSImage(DSSamplePicture.all[picture - 1], name, ratio = DSImageRatio.wide) } },
        accessibilityLabel = "Places to stay",
        positionLabel = { "Page $it of ${stays.size}" },
        indicator = DSCarouselIndicator.over,
    )

@Composable
private fun CarouselWidths() {
    Block("a button in each item") {
        WideSpecimen("paged") { SampleCarousel(DSCarouselKind.paged, DSCarouselWidth.Share(1f), button = true) }
        WideSpecimen("peek, 88%") { SampleCarousel(DSCarouselKind.peek, DSCarouselWidth.Share(0.88f), button = true) }
    }
    Block("itemWidth, peek") {
        WideSpecimen("120 units") { SampleCarousel(DSCarouselKind.peek, DSCarouselWidth.Fixed(120.dp)) }
        WideSpecimen("88%") { SampleCarousel(DSCarouselKind.peek, DSCarouselWidth.Share(0.88f)) }
    }
    Block("heights, with cards") {
        DSCarouselHeights.entries.forEach { heights -> WideSpecimen(heights.name) { CardCarousel(heights) } }
        WideSpecimen("equal, at least 200 units") { CardCarousel(DSCarouselHeights.equal, 200.dp) }
    }
}

@Composable
internal fun CardCarousel(
    heights: DSCarouselHeights = DSCarouselHeights.equal,
    itemHeight: Dp? = null,
    look: DSCarouselLook? = null,
) = DSCarousel(
    pages =
        listOf(
            { DSCard("Hill hut", body = "Two beds") },
            { DSCard("Harbour room", body = "Over the water, with a stove, a desk and a small boat to take out") },
            { DSSurface { DSText("Old town loft") } },
        ),
    kind = DSCarouselKind.peek,
    itemWidth = DSCarouselWidth.Fixed(160.dp),
    accessibilityLabel = "Places to stay",
    heights = heights,
    itemHeight = itemHeight,
    look = look,
)

@Composable
private fun CardSettings() {
    listOf("fill", "line", "strokePlace").forEach { key -> SettingSection("card", key) { DSCard("Cabin by the lake", body = CARD_BODY) } }
    SettingSection("card", "outset", values = listOf("none", "sm", "lg")) { DSCard("Cabin by the lake", body = CARD_BODY) }
}

private const val CARD_BODY = "Sleeps four, with a stove and a small boat."

@Composable
private fun Cards() {
    Block("actions") {
        WideSpecimen("with buttons") {
            DSCard("Cabin by the lake", body = CARD_BODY, emphasis = DSCardEmphasis.raised, actions = { CardButtons() })
        }
    }
    Block("pressable") {
        WideSpecimen("try it") {
            DSCard("Cabin by the lake", body = "Press anywhere on this card.", emphasis = DSCardEmphasis.raised, onClick = {})
        }
    }
}

@Composable
private fun PickOne() =
    Block("pick one") {
        var picked by rememberSaveable { mutableIntStateOf(0) }
        val stays =
            listOf(
                Triple(DSGlyph.home, "Cabin", "Quiet, by the water"),
                Triple(DSGlyph.globe, "Hostel", "In the middle of town"),
                Triple(DSGlyph.moon, "Tent", "Under the pines"),
            )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            stays.forEachIndexed { index, (glyph, title, body) ->
                DSSelectableCard(title, selected = index == picked, onClick = { picked = index }, body = body, glyph = glyph)
            }
        }
    }

@Composable
private fun PicturedCards() {
    Block("preview, tag") { Pictured() }
    Block("titleMaxLines: 1, bodyMaxLines: 1") {
        DSSelectableCard(
            title = "Cabin beside the northern lake, with a stove and a boat",
            selected = false,
            onClick = {},
            body = "Quiet, by the water, an hour from the nearest road and two from a shop",
            titleMaxLines = 1,
            bodyMaxLines = 1,
        )
    }
}

@Composable
private fun Pictured(selected: Boolean = true) =
    DSSelectableCard(
        title = "Cabin beside the northern lake",
        selected = selected,
        onClick = {},
        body = "Quiet, by the water",
        tag = "Free this weekend",
        tagTone = DSTagTone.accent,
    ) { DSImage(DSSamplePicture.all[0], null, Modifier.width(DSTheme.size.row * 1.5f)) }

@Composable
private fun ChoiceSettings() {
    listOf("selected", "mark", "bodyColor", "previewPlace", "titleWeight").forEach { key -> SettingSection("selectableCard", key) { Pictured() } }
    SettingSection("selectableCard", "ringColor", with = mapOf("mark" to "radio")) { Pictured(selected = false) }
    val gaps = listOf("xxs", "sm", "lg")
    SettingSection("selectableCard", "gap", values = gaps, with = mapOf("mark" to "check")) { Pictured() }
    SettingSection("selectableCard", "tagGap", values = gaps) { Pictured() }
    listOf("titleText", "bodyText").forEach { key ->
        SettingSection("selectableCard", key, values = listOf("body", "bodyStrong", "caption")) { Pictured() }
    }
}

@Composable
private fun Tags() {
    Block("leading icon") {
        SpecimenRow {
            Specimen("success") { DSTag("Paid", tone = DSTagTone.success, leadingIcon = DSGlyph.check) }
            Specimen("danger") { DSTag("Late", tone = DSTagTone.danger, leadingIcon = DSGlyph.clock) }
        }
    }
    Block("icon only") {
        SpecimenRow {
            Specimen("success") { DSTag(DSGlyph.check, "On time", tone = DSTagTone.success) }
            Specimen("warning") { DSTag(DSGlyph.clock, "Running late", tone = DSTagTone.warning) }
            Specimen("danger") { DSTag(DSGlyph.close, "Cancelled", tone = DSTagTone.danger) }
        }
    }
}

@Composable
private fun Badges() {
    Block("counts") {
        SpecimenRow {
            listOf(1, 24, 128).forEach { count -> Specimen(count.toString()) { DSBadge(kind = DSBadgeKind.count, count = count) } }
        }
    }
    Block("count tones") {
        SpecimenRow {
            DSBadgeTone.entries.forEach { tone ->
                Specimen(tone.name) { DSBadge(kind = DSBadgeKind.count, tone = tone, count = 3) }
            }
        }
    }
}

@Composable
private fun SegmentTones() {
    Block("segment tones") {
        listOf(DSMeterTone.success to 0.25f, DSMeterTone.warning to 0.75f, DSMeterTone.danger to 1f).forEach { (tone, value) ->
            WideSpecimen(tone.name) { DSMeter(value, "Storage", kind = DSMeterKind.segments, tone = tone) }
        }
    }
    Block("segments: 4") {
        WideSpecimen("valueText") { DSMeter(0.75f, "Checklist", kind = DSMeterKind.segments, segments = 4, valueText = "3 of 4") }
        WideSpecimen("no value") {
            DSMeter(0.5f, "2 of 4 · Pack the tent", kind = DSMeterKind.segments, segments = 4, valueText = "")
        }
    }
}

@Composable
private fun MeterRows() =
    Block("layout: row") {
        WideSpecimen("under each other") {
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                DSMeter(0.6f, "Harbour path", layout = DSMeterLayout.row, tone = DSMeterTone.warning, valueText = "6")
                DSMeter(0.3f, "Old town", layout = DSMeterLayout.row, tone = DSMeterTone.danger, valueText = "3")
                val long = "A path with a name too long for its place"
                DSMeter(0.1f, long, layout = DSMeterLayout.row, tone = DSMeterTone.info, valueText = "1")
            }
        }
    }

@Composable
private fun MeterSettings() {
    SettingSection("meter", "trackColor") { DSMeter(0.62f, "Storage") }
    SettingSection("meter", "rowText", values = listOf("caption", "label", "body")) {
        DSMeter(0.62f, "Storage", layout = DSMeterLayout.row)
    }
    SettingSection("meter", "rowSplit") { DSMeter(0.62f, "Storage", layout = DSMeterLayout.row) }
    SettingSection("meter", "unitOrder", hint = "right-to-left") {
        FromTheRight { DSMeter(0.62f, "First 12 km", layout = DSMeterLayout.row, valueText = "8 km") }
    }
}

@Composable
private fun FromTheRight(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)

@Composable
private fun StatDetails() =
    Block("detail") {
        SpecimenRow {
            Specimen("a line under it") { DSStatTile("99.4%", "Ferries on time", detail = "of 312 this month") }
            Specimen("cut to its lines") {
                DSStatTile(
                    value = "1 hour 48 minutes",
                    label = "The longest walk of this summer so far",
                    detail = "from the harbour over the hill to the lighthouse and back along the beach",
                    labelMaxLines = 1,
                    valueMaxLines = 1,
                    detailMaxLines = 2,
                    minScale = 0.7f,
                )
            }
        }
    }

@Composable
private fun StatSettings() {
    SettingSection("statTile", "gap", values = listOf("xxs", "xs", "sm")) { DSStatTile("42 km", "Distance", detail = "in June") }
    SettingSection("statTile", "unitOrder", hint = "right-to-left") {
        FromTheRight { DSStatTile("42 km", "Distance", detail = "12 km in June") }
    }
    SettingSection("statTile", "labelColor") { DSStatTile("42 km", "Distance") }
    SettingSection("statTile", "detailText", values = listOf("labelSmall", "caption")) {
        DSStatTile("42 km", "Distance", detail = "in June")
    }
}

@Composable
private fun Positions() =
    Block("position") {
        SpecimenRow {
            listOf(1, 3, 5).forEach { page ->
                Specimen("$page of 5") { DSPageIndicator(count = 5, current = page, accessibilityLabel = "Page $page of 5") }
            }
        }
    }

@Composable
private fun SeveralLines() {
    Block("tones") {
        Snippet(
            "stops:\n-  Fish market\n+  Corner bakery\n   Harbour light",
            DSCodeSnippetKind.block,
            tones = listOf(DSCodeSnippetTone.muted, DSCodeSnippetTone.danger, DSCodeSnippetTone.success),
        )
    }
    Block("several lines") {
        WideSpecimen("block") {
            Snippet(
                "git switch -c new-idea\ngit commit --message \"Try a different order for the opening chapter\"\ngit push",
                DSCodeSnippetKind.block,
            )
        }
    }
    Block("lines: wrap, copy: none") {
        val code = "git commit --message \"Try a different order for the opening chapter\""
        DSCodeSnippet(code, kind = DSCodeSnippetKind.block, copy = DSCodeSnippetCopy.none, lines = DSCodeSnippetLines.wrap)
    }
    Block("runs, codeColors") {
        // The colours of a syntax theme are the caller's, so any do here.
        val colors = DSTheme.colors
        DSCodeSnippet(
            code = "",
            kind = DSCodeSnippetKind.block,
            copy = DSCodeSnippetCopy.none,
            lines = DSCodeSnippetLines.wrap,
            runs =
                listOf(
                    DSCodeRun("plan", colors.accent),
                    DSCodeRun(" --route harbour "),
                    DSCodeRun("\"with a long way round by the old mill\"", colors.success),
                ),
            codeColors = DSCodeColors(ground = colors.surfaceInverse, text = colors.textInverse),
        )
    }
}

@Composable
private fun CardButtons() {
    DSButton("Book", {}, size = DSButtonSize.compact)
    DSButton("Save", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
}

@Composable
private fun Snippet(
    code: String,
    kind: DSCodeSnippetKind,
    copied: Boolean = false,
    tones: List<DSCodeSnippetTone?> = emptyList(),
) {
    DSCodeSnippet(code, copyLabel = "Copy", copiedLabel = "Copied", kind = kind, copied = copied, tones = tones)
}
