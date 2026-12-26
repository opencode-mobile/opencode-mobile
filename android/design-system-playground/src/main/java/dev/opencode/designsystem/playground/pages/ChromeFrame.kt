package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** A small screen with sample content under [over], for components that lie over one and for whole screens. */
@Composable
internal fun ChromeFrame(
    modifier: Modifier = Modifier,
    height: Dp = 420.dp,
    page: @Composable () -> Unit = { SamplePage() },
    over: @Composable BoxScope.() -> Unit,
) {
    val shape = dsShape(DSTheme.shape.xl)
    Box(
        modifier
            .widthIn(max = 352.dp)
            .fillMaxWidth()
            .height(height)
            // The real system bars are not at this screen's edges.
            .consumeWindowInsets(WindowInsets.safeDrawing)
            .clip(shape)
            .background(DSTheme.colors.bg)
            .border(DSTheme.stroke.thin, DSTheme.colors.borderStrong, shape),
    ) {
        Box(Modifier.fillMaxSize().clearAndSetSemantics {}) { page() }
        over()
    }
}

@Composable
private fun SamplePage() {
    Column {
        DSTopBar("Places", actions = listOf(DSBarAction(DSGlyph.more, "More") {}))
        SampleRows()
    }
}

@Composable
internal fun SampleRows() {
    val rows =
        listOf(
            "Old harbour" to "Twenty minutes on foot",
            "Lighthouse" to "Open until six",
            "Paper mill" to "Closed on Mondays",
            "North beach" to "Best at low tide",
            "Hill garden" to "Free on Sundays",
        )
    Column(
        Modifier.padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.lg),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
    ) {
        rows.forEach { (title, detail) ->
            Column {
                DSText(title, role = DSTextRole.bodyStrong)
                DSText(detail, role = DSTextRole.caption, tone = DSTextTone.muted)
            }
        }
    }
}
