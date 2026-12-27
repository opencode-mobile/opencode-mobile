package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSImageViewer
import dev.opencode.designsystem.components.overlays.DSImageViewerLabels
import dev.opencode.designsystem.components.overlays.DSViewerPicture
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.spec.DSGlyph

/** The number of each sample picture and what it shows, in the order of the walk. */
private val photos =
    listOf(
        1 to "Hills from the old bridge",
        3 to "The shore at first light",
        5 to "Lit windows by the market",
        2 to "Hills on the way back",
        4 to "Low tide at the boathouse",
        6 to "The last street before home",
    )

private val viewerLabels =
    DSImageViewerLabels("Close", "Zoom in", "Zoom out", "Previous", "Next") { number, count -> "$number of $count" }

/** Pictures of one walk, which open over the whole screen. */
@Composable
internal fun PhotosScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var open by sample("viewer") { place.overlay == "viewer" }
    var current by sample("photo") { 1 }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Photos",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
        notices = notices,
    ) {
        val show = { number: Int ->
            current = number
            open = true
        }
        ScreenColumn {
            Part("On the way out") { PhotoGrid(1..3, show) }
            Part("On the way back") { PhotoGrid(4..6, show) }
        }
    }
    Covers("viewer".takeIf { open })
    ScreenPanels(place) {
        DSImageViewer(
            open = open,
            onDismiss = { open = false },
            pictures = photos.map { (sample, label) -> DSViewerPicture(DSSamplePicture.all[sample - 1], label) },
            current = current,
            onCurrentChange = { current = it },
            title = "Photos",
            labels = viewerLabels,
            actions =
                listOf(
                    DSBarAction(DSGlyph.share, "Share") {
                        open = false
                        notices.demo("Share")
                    },
                ),
        )
    }
}

@Composable
private fun PhotoGrid(
    numbers: IntRange,
    onOpen: (Int) -> Unit,
) = DSGrid(columns = DSGridColumns.three) {
    numbers.forEach { number ->
        val (sample, label) = photos[number - 1]
        DSMediaTile(DSSamplePicture.all[sample - 1], { onOpen(number) }, accessibilityLabel = label)
    }
}
