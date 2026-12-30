package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSClampedContent
import dev.opencode.designsystem.components.data.DSClampedContentHeight
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.data.DSPictureOverlay
import dev.opencode.designsystem.components.data.DSPictureOverlayMode
import dev.opencode.designsystem.components.data.DSPictureOverlayWordsPlace
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SampleMarkdown
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private val wide: (SpecimenProps) -> Boolean = { true }

/** Pictures with things on them, and content that is cut. */
val PicturePages: PageMap =
    mapOf(
        "pictureOverlay" to
            ComponentSample(wide, extra = { Overlays() }, settings = { OverlaySettings() }) {
                Teaser(it.variant("mode"), it.variant("wordsPlace"))
            },
        "clampedContent" to
            ComponentSample(wide, extra = { Clamps() }, settings = { ClampSettings() }) {
                ClampedDocument(it.variant("height"), startsOpen = it.state == "expanded")
            },
    )

@Composable
private fun Teaser(
    mode: DSPictureOverlayMode = DSPictureOverlayMode.dark,
    place: DSPictureOverlayWordsPlace = DSPictureOverlayWordsPlace.bottom,
    modifier: Modifier = Modifier,
) = DSPictureOverlay(
    picture = { DSImage(DSSamplePicture.all[1], "Hills under a low sun", ratio = DSImageRatio.square) },
    modifier = modifier,
    mode = mode,
    wordsPlace = place,
    topStart = { DSTag("New", tone = DSTagTone.success) },
    topEnd = { DSIconButton(DSGlyph.heart, "Save", {}, size = DSIconButtonSize.compact) },
    title = "Hill walks",
    caption = "Six easy routes",
)

@Composable
private fun Overlays() {
    Block("a gallery") {
        DSPictureOverlay(
            picture = { DSImage(DSSamplePicture.all[2], "A harbour in the evening", ratio = DSImageRatio.wide) },
            topEnd = { DSTag("3 of 5") },
            indicator = { DSPageIndicator(5, 3, accessibilityLabel = "Picture 3 of 5") },
        )
    }
    Block("a teaser with a button") {
        listOf(DSPictureOverlayWordsPlace.bottom, DSPictureOverlayWordsPlace.top).forEach { place ->
            WideSpecimen("words at the ${place.name}, the picture opens it") {
                DSPictureOverlay(
                    picture = { DSImage(DSSamplePicture.all[4], null, ratio = DSImageRatio.square) },
                    wordsPlace = place,
                    topStart = { DSTag("Until Sunday", tone = DSTagTone.accent) },
                    bottomEnd = { DSButton("Book", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact) },
                    title = "Old town loft",
                    caption = "Two rooms over the market",
                    accessibilityLabel = "Roofs in the evening",
                    onClick = {},
                )
            }
        }
    }
    Block("160 units wide") { Teaser(modifier = Modifier.width(160.dp)) }
    Block("more words than fit") {
        DSPictureOverlay(
            picture = { DSImage(DSSamplePicture.all[3], "A lake", ratio = DSImageRatio.wide) },
            modifier = Modifier.width(200.dp),
            title = "Every walk that ends at a lake with a late ferry home",
            caption = "From places you follow, plus a few picks for you",
        )
    }
}

@Composable
private fun OverlaySettings() {
    SettingSection("pictureOverlay", "shade") { Teaser() }
    SettingSection("pictureOverlay", "pad", values = listOf("sm", "xl")) { Teaser() }
}

@Composable
private fun ClampedDocument(
    height: DSClampedContentHeight = DSClampedContentHeight.regular,
    startsOpen: Boolean = false,
    less: String? = "Show less",
    sample: String = "headings",
) {
    var open by rememberSaveable { mutableStateOf(startsOpen) }
    DSClampedContent("Show all", open, { open = it }, height = height, lessLabel = less) { SampleMarkdown(sample) {} }
}

@Composable
private fun Clamps() {
    Block("without a way back") { ClampedDocument(DSClampedContentHeight.short, less = null, sample = "links") }
    Block("short enough to show whole") {
        DSClampedContent("Show all") { DSText("The path is flat and dry, and dogs are welcome.") }
    }
    Block("on a sunken Surface") {
        DSSurface(Modifier.fillMaxWidth(), level = DSSurfaceLevel.sunken) {
            Box(Modifier.padding(DSTheme.space.lg)) { ClampedDocument(DSClampedContentHeight.short) }
        }
    }
}

@Composable
private fun ClampSettings() = listOf("cut", "align").forEach { SettingSection("clampedContent", it) { ClampedDocument() } }
