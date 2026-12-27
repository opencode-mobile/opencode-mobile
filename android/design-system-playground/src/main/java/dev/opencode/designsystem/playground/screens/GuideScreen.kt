package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.opencode.designsystem.components.data.DSMarkdownSamples
import dev.opencode.designsystem.components.data.DSRenderedMarkdown
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.spec.DSGlyph

/** One long text with everything a text can hold. */
@Composable
internal fun GuideScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val guide = remember(context) { DSMarkdownSamples.load(context).getValue("guide") }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Guide",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                actions = listOf(DSBarAction(DSGlyph.share, "Share", onClick = tapNotice("Share"))),
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
    ) {
        val notices = LocalTapNotices.current
        DSRenderedMarkdown(guide, "Image", "Copy", "Copied", "Table", onLink = notices::demo)
    }
}
