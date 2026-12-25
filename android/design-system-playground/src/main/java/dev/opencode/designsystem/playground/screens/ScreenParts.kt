package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.lists.DSSectionHeaderAction
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.playground.pages.SamplePicture
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

// What the sample screens share. The gaps between components are the style's own spacing.

@Composable
internal fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(DSTheme.space.lg), content = content)

/** Things that belong together. */
@Composable
internal fun Together(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(DSTheme.space.sm), content = content)

@Composable
internal fun Part(
    title: String,
    action: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Together {
    if (action == null) {
        DSSectionHeader(title)
    } else {
        DSSectionHeader(title, action = DSSectionHeaderAction.link, actionContent = action, onAction = tapNotice(action))
    }
    content()
}

/** Small things in a line, closer together than a Flow Layout puts them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CloseRow(content: @Composable () -> Unit) {
    val gap = Arrangement.spacedBy(DSTheme.space.xs)
    FlowRow(horizontalArrangement = gap, verticalArrangement = gap) { content() }
}

@Composable
internal fun Tags(vararg tags: Pair<String, DSTagTone>) = CloseRow { tags.forEach { (label, tone) -> DSTag(label, tone = tone) } }

@Composable
internal fun Picture() = DSImage(SamplePicture, "Hills under a low sun", ratio = DSImageRatio.wide)

/** Whether the page has left its top, for the Top Bar. */
@Composable
internal fun ScrollState.isScrolled(): Boolean {
    val scrolled by remember(this) { derivedStateOf { value > 0 } }
    return scrolled
}

/** The app's tabs, with the one at [first] open. Another one can be picked, and the page stays. */
@Composable
internal fun TrailTabs(first: Int) {
    var selected by remember { mutableIntStateOf(first) }
    DSTabBar(
        items =
            listOf(
                DSTabBarItem(DSGlyph.pin, "Routes"),
                DSTabBarItem(DSGlyph.bookmark, "Saved"),
                DSTabBarItem(DSGlyph.chart, "Stats", badge = 3, accessibilityLabel = "Stats, 3 new"),
                DSTabBarItem(DSGlyph.user, "Profile"),
            ),
        selected = selected,
        onSelect = { selected = it },
    )
}
