package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.navigation.DSSplitPane
import dev.opencode.designsystem.components.navigation.DSSplitPaneLimits
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/**
 * Handed to the trailing pane so its top bar can show the sidebar toggle in the leading slot.
 */
data class OpenCodeSplitPaneDetailControl(
    val isCollapsed: Boolean,
    val toggle: () -> Unit,
)

/**
 * Top bar leading affordance for a screen that can be the trailing pane of [OpenCodeSplitPane]:
 * the sidebar toggle when [control] is present, otherwise the regular back button.
 */
@Composable
fun openCodeDetailLeading(
    control: OpenCodeSplitPaneDetailControl?,
    onBack: () -> Unit,
): OpenCodeTopBarLeading =
    if (control != null) {
        OpenCodeTopBarLeading.CustomIcon(
            imageVector = OpenCodeIcons.Sidebar,
            contentDescription =
                stringResource(
                    if (control.isCollapsed) R.string.component_split_pane_show_sidebar else R.string.component_split_pane_hide_sidebar,
                ),
            onClick = control.toggle,
        )
    } else {
        OpenCodeTopBarLeading.Back(onClick = onBack)
    }

/**
 * Leading list plus trailing detail for wide windows. Width and collapsed state persist per
 * [screen] in [SplitPanePreferences].
 */
@Composable
fun OpenCodeSplitPane(
    screen: OpenCodeSplitPaneScreen,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
    trailing: @Composable (OpenCodeSplitPaneDetailControl) -> Unit,
) {
    val analyticsScreenId =
        when (screen) {
            OpenCodeSplitPaneScreen.Home -> ProductAnalytics.Screen.HOME
            OpenCodeSplitPaneScreen.Settings -> ProductAnalytics.Screen.SETTINGS
            OpenCodeSplitPaneScreen.Changes -> ProductAnalytics.Screen.CHANGES
            OpenCodeSplitPaneScreen.Terminals -> ProductAnalytics.Screen.TERMINALS_CATALOG
            OpenCodeSplitPaneScreen.Files -> ProductAnalytics.Screen.FILES
        }
    val ancestorNesting = LocalOpenCodeSplitNesting.current
    val ownedNesting = remember { OpenCodeSplitNesting() }
    val bounds = OpenCodeSplitPaneLayout.sidebarBounds
    val forcedCollapsed = !screen.collapsesAncestorSidebar && ownedNesting.isContentSplitVisible
    if (screen.collapsesAncestorSidebar) {
        DisposableEffect(ancestorNesting) {
            ancestorNesting?.enter()
            onDispose { ancestorNesting?.leave() }
        }
    }
    CompositionLocalProvider(
        LocalOpenCodeSplitNesting provides if (screen.collapsesAncestorSidebar) ancestorNesting else ownedNesting,
    ) {
        OpenCodeSplitPane(
            state = SplitPanePreferences.state(screen),
            onStateChange = { next ->
                if (next.isCollapsed != SplitPanePreferences.state(screen).isCollapsed) {
                    ProductAnalytics.logUserAction(
                        screenId = analyticsScreenId,
                        actionId = ProductAnalytics.Action.SPLIT_PANE_TOGGLE_SIDEBAR,
                    )
                }
                SplitPanePreferences.update(screen, next)
            },
            modifier = modifier,
            bounds = bounds,
            forcedCollapsed = forcedCollapsed,
            leading = leading,
            trailing = trailing,
        )
    }
}

/**
 * State-hoisted [OpenCodeSplitPane] for previews and the Component Gallery. The library draws the panes, the line and the handle, and
 * keeps the drag within [bounds]; what is stored, nesting and Back are the app's.
 */
@Composable
fun OpenCodeSplitPane(
    state: OpenCodeSplitPaneState,
    onStateChange: (OpenCodeSplitPaneState) -> Unit,
    modifier: Modifier = Modifier,
    bounds: OpenCodeSplitPaneBounds = OpenCodeSplitPaneLayout.sidebarBounds,
    forcedCollapsed: Boolean = false,
    leading: @Composable () -> Unit,
    trailing: @Composable (OpenCodeSplitPaneDetailControl) -> Unit,
) {
    val displayedCollapsed = OpenCodeSplitPaneLayout.displayedCollapsed(state.isCollapsed, forcedCollapsed)
    val toggle = {
        if (!forcedCollapsed) onStateChange(OpenCodeSplitPaneLayout.toggled(state, bounds))
    }
    val currentToggle by rememberUpdatedState(toggle)
    val control = OpenCodeSplitPaneDetailControl(isCollapsed = displayedCollapsed, toggle = { currentToggle() })
    DSSplitPane(
        label = stringResource(R.string.component_split_pane_resize_sidebar),
        modifier = modifier,
        hint = stringResource(R.string.component_split_pane_hide_sidebar),
        width = state.leadingWidth,
        collapsed = displayedCollapsed,
        onChange = { width, collapsed ->
            if (!forcedCollapsed) onStateChange(OpenCodeSplitPaneState(leadingWidth = width, isCollapsed = collapsed))
        },
        limits = bounds.takeIf { it != OpenCodeSplitPaneLayout.sidebarBounds }?.libraryLimits(),
        // A screen asks for a split only where there is room for one.
        stacked = false,
        hostKeepsPanes = true,
        primary = { leading() },
        secondary = { trailing(control) },
    )
}

/** The style says [OpenCodeSplitPaneLayout.sidebarBounds]. The second pane is never held back. */
private fun OpenCodeSplitPaneBounds.libraryLimits(): DSSplitPaneLimits =
    DSSplitPaneLimits(least = minLeading, most = maxLeading, leastSecond = 0.dp, closeAt = collapseThreshold)
