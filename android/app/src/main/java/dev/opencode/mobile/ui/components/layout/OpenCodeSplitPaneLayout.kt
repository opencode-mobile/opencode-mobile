package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Screens that render as a leading list plus trailing detail on wide windows. */
enum class OpenCodeSplitPaneScreen {
    Home,
    Settings,
    Changes,
    Terminals,
    Files,
    ;

    /**
     * Changes, Terminals, and Files are content splits: opening one inside Home collapses that sidebar
     * for the visit. Leading-pane resize matches Home on every screen.
     */
    val collapsesAncestorSidebar: Boolean
        get() =
            when (this) {
                Home, Settings -> false
                Changes, Terminals, Files -> true
            }
}

/** Persisted leading-pane geometry for one [OpenCodeSplitPaneScreen]. */
data class OpenCodeSplitPaneState(
    val leadingWidth: Dp = OpenCodeSplitPaneLayout.DefaultLeadingWidth,
    val isCollapsed: Boolean = false,
)

/**
 * When a window splits, and the width [OpenCodeSplitPane] stores. The library draws the divider, follows the finger, and says how wide a
 * pane may get and when it closes.
 */
object OpenCodeSplitPaneLayout {
    val MinLeadingWidth = 280.dp
    val DefaultLeadingWidth = 360.dp

    /** Window container width at which a tablet switches to the split layout. */
    val SplitMinWindowWidth = 720.dp

    /**
     * Smallest screen width that marks a tablet-class display. Phones stay stacked even when a
     * landscape window is wider than [SplitMinWindowWidth]; unfolded foldables qualify.
     */
    val SplitMinSmallestScreenWidth = 600.dp

    /**
     * Split only on tablet-class displays ([smallestScreenWidth], from
     * `Configuration.smallestScreenWidthDp`) whose window is at least [SplitMinWindowWidth] wide.
     */
    fun usesSplitLayout(
        windowWidth: Dp,
        smallestScreenWidth: Dp,
    ): Boolean = smallestScreenWidth >= SplitMinSmallestScreenWidth && windowWidth >= SplitMinWindowWidth

    /**
     * Home's persisted collapsed flag, overlaid while a nested content split is showing.
     * The overlay is not written back to preferences.
     */
    fun displayedCollapsed(
        persisted: Boolean,
        nestedContentSplitVisible: Boolean,
    ): Boolean = persisted || nestedContentSplitVisible

    /** No greatest width: the library keeps room for the second pane. */
    fun clamp(width: Dp): Dp = width.coerceAtLeast(MinLeadingWidth)

    fun toggled(state: OpenCodeSplitPaneState): OpenCodeSplitPaneState =
        state.copy(leadingWidth = clamp(state.leadingWidth), isCollapsed = !state.isCollapsed)
}

@Composable
fun currentOpenCodeWindowWidth(): Dp {
    val containerSize = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { containerSize.width.toDp() }
}

@Composable
fun currentOpenCodeUsesSplitLayout(): Boolean =
    OpenCodeSplitPaneLayout.usesSplitLayout(
        windowWidth = currentOpenCodeWindowWidth(),
        smallestScreenWidth = LocalConfiguration.current.smallestScreenWidthDp.dp,
    )
