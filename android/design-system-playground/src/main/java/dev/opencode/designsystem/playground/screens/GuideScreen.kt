package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.playground.SampleMarkdown
import dev.opencode.designsystem.spec.DSGlyph

/** One long text with everything a text can hold. */
@Composable
internal fun GuideScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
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
        SampleMarkdown("guide", onLink = notices::demo)
    }
}
