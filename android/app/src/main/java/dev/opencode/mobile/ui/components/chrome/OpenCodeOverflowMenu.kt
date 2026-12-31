package dev.opencode.mobile.ui.components

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.overlays.DSContextMenu
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuHook
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSMenuPlacement
import dev.opencode.designsystem.components.overlays.DSMenuSection
import dev.opencode.designsystem.components.overlays.LocalDSMenuHook
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph
import kotlinx.coroutines.launch
import java.util.Locale

private val OverflowMenuHeadingTracking = 0.5.sp

/** Quiet content on the trailing edge of an overflow menu entry. */
sealed interface OpenCodeOverflowMenuEntryTrailing {
    /** The typed command that does the same, such as `/new`; visual only, kept as written. */
    data class Shortcut(
        val text: String,
    ) : OpenCodeOverflowMenuEntryTrailing

    /** A count for what the entry opens, read after the title as [accessibilityLabel]. */
    data class Count(
        val value: Int,
        val accessibilityLabel: String,
    ) : OpenCodeOverflowMenuEntryTrailing
}

data class OpenCodeOverflowMenuEntry(
    val title: String,
    val icon: ImageVector?,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val contentDescription: String? = null,
    val accessibilityLabel: String? = null,
    /** Secondary line under the title, such as why the entry is disabled. */
    val subtitle: String? = null,
    val testTag: String? = null,
    /** Draws a divider above the entry, starting a new group. */
    val dividerAbove: Boolean = false,
    /** Short label above the entry, naming the group it starts (drawn after [dividerAbove]). */
    val heading: String? = null,
    val trailing: OpenCodeOverflowMenuEntryTrailing? = null,
)

/**
 * The overflow menu of a whole [topBar]: it opens under the bar, at its end, and scrolls when there is no room for every entry
 * above the window's safe bottom edge. The Design System library draws it.
 */
@Composable
fun OpenCodeTopBarOverflowHost(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    entries: List<OpenCodeOverflowMenuEntry>,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit,
) = OverflowMenuLook {
    DSMenu(
        open = expanded,
        onDismiss = onDismissRequest,
        sections = if (expanded) entries.menuSections() else emptyList(),
        accessibilityLabel = "",
        modifier = modifier.fillMaxWidth(),
        placement = DSMenuPlacement.barEnd,
    ) { Box { topBar() } }
}

/** Where an anchored overflow menu opens relative to its anchor. */
enum class OpenCodeAnchoredOverflowPlacement {
    /** Above the anchor, start-aligned, or below it when there is no room above (a + button low on screen). */
    Above,

    /** Below the anchor, start-aligned, or above it when there is no room below (a chip under a search field). */
    Below,

    /** Below the anchor with the end edges aligned, for a More button at the end of a header; flips like [Below]. */
    BelowEnd,
}

/**
 * The overflow menu opened from a control inside the content, such as a + button: the panel
 * sits above [anchor], start-aligned, or below it when there is no room above. [placement]
 * opens it on another side. The Design System library draws it.
 */
@Composable
fun OpenCodeAnchoredOverflowHost(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    entries: List<OpenCodeOverflowMenuEntry>,
    modifier: Modifier = Modifier,
    placement: OpenCodeAnchoredOverflowPlacement = OpenCodeAnchoredOverflowPlacement.Above,
    anchor: @Composable () -> Unit,
) = OverflowMenuLook {
    DSMenu(
        open = expanded,
        onDismiss = onDismissRequest,
        sections = if (expanded) entries.menuSections() else emptyList(),
        accessibilityLabel = "",
        modifier = modifier,
        placement =
            when (placement) {
                OpenCodeAnchoredOverflowPlacement.Above -> DSMenuPlacement.above
                OpenCodeAnchoredOverflowPlacement.Below -> DSMenuPlacement.below
                OpenCodeAnchoredOverflowPlacement.BelowEnd -> DSMenuPlacement.belowEnd
            },
    ) { Box { anchor() } }
}

/**
 * The overflow menu at a pointer position, for a secondary click: the panel's top-start corner
 * sits at [position], the physical pointer position in the parent's coordinates (not mirrored in
 * a right-to-left layout). Shows while [position] is not null. The Design System library draws it.
 */
@Composable
fun OpenCodeContextMenu(
    position: IntOffset?,
    entries: List<OpenCodeOverflowMenuEntry>,
    onDismissRequest: () -> Unit,
) {
    if (position == null) return
    OverflowMenuLook { DSContextMenu(position, onDismissRequest, entries.menuSections(), accessibilityLabel = "") }
}

/**
 * The entries as the library's sections. One starts at each divider and each heading. The library draws no divider before the first
 * section, so an empty one goes before an entry that has a divider at the very top.
 */
internal fun List<OpenCodeOverflowMenuEntry>.menuSections(): List<DSMenuSection> {
    val starts = indices.filter { it == 0 || this[it].dividerAbove || this[it].heading != null }
    val sections =
        starts.mapIndexed { place, start ->
            val end = starts.getOrElse(place + 1) { size }
            DSMenuSection(subList(start, end).map { it.menuItem() }, heading = this[start].heading, divider = this[start].dividerAbove)
        }
    return if (firstOrNull()?.dividerAbove == true) listOf(DSMenuSection(emptyList())) + sections else sections
}

private fun OpenCodeOverflowMenuEntry.menuItem(): DSMenuItem {
    val count = trailing as? OpenCodeOverflowMenuEntryTrailing.Count
    return DSMenuItem(
        label = title,
        item =
            when {
                destructive -> DSMenuItemKind.danger
                icon != null -> DSMenuItemKind.icon
                else -> DSMenuItemKind.plain
            },
        glyph = icon?.requiredGlyph,
        enabled = enabled,
        subtitle = subtitle,
        shortcut = (trailing as? OpenCodeOverflowMenuEntryTrailing.Shortcut)?.text,
        count = count?.value,
        countLabel = count?.accessibilityLabel,
        accessibilityLabel = accessibilityLabel,
        glyphLabel = contentDescription,
        id = testTag,
        onClick = onClick,
    )
}

/** What the app's menus have and no style can say: their window, no ripple on an entry, and the same capitals in every language. */
@Composable
private fun OverflowMenuLook(content: @Composable () -> Unit) {
    // Material 3's hover state-layer opacity, as the ripple on other controls uses.
    val hoverAlpha = (LocalRippleConfiguration.current?.rippleAlpha ?: RippleDefaults.RippleAlpha).hoveredAlpha
    val hover = openCodeColor("text-strong").copy(alpha = hoverAlpha)
    val hook =
        remember(hover) {
            DSMenuHook(
                press =
                    DSPressHook(
                        indication = HoverIndication(hover, OpenCodeSmallShape),
                        before = { _, enabled -> Modifier.openCodeControl(enabled) },
                    ),
                itemRadius = OpenCodeRadius.small,
                capitals = Locale.ROOT,
                headingTracking = OverflowMenuHeadingTracking,
            )
        }
    CompositionLocalProvider(LocalDSMenuHook provides hook, content = content)
}

/** [openCodeHoverLayer] for a control of the library: it shows a mouse and draws no press. */
private data class HoverIndication(
    val color: Color,
    val shape: Shape,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = HoverNode(interactionSource, color, shape)
}

private class HoverNode(
    private val interactions: InteractionSource,
    private val color: Color,
    private val shape: Shape,
) : Modifier.Node(),
    DrawModifierNode {
    private val mice = mutableSetOf<HoverInteraction.Enter>()

    override fun onAttach() {
        coroutineScope.launch {
            interactions.interactions.collect { interaction ->
                when (interaction) {
                    is HoverInteraction.Enter -> mice += interaction
                    is HoverInteraction.Exit -> mice -= interaction.enter
                    else -> return@collect
                }
                invalidateDraw()
            }
        }
    }

    override fun onDetach() = mice.clear()

    override fun ContentDrawScope.draw() {
        drawContent()
        if (mice.isNotEmpty()) drawOutline(shape.createOutline(size, layoutDirection, this), color)
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeOverflowMenuLightPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeTopBarOverflowHost(
            expanded = true,
            onDismissRequest = {},
            entries = previewOverflowMenuEntries(),
        ) {
            OpenCodeTopBar(
                title = "Session",
                leading = OpenCodeTopBarLeading.Back(onClick = {}),
                actions =
                    listOf(
                        OpenCodeTopBarAction.Icon(
                            imageVector = OpenCodeIcons.MoreVert,
                            contentDescription = "More options",
                            onClick = {},
                        ),
                    ),
                showDivider = true,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeOverflowMenuDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeTopBarOverflowHost(
            expanded = true,
            onDismissRequest = {},
            entries = previewOverflowMenuEntries(),
        ) {
            OpenCodeTopBar(
                title = "Session",
                leading = OpenCodeTopBarLeading.Back(onClick = {}),
                showDivider = true,
            )
        }
    }
}

/** Grouped entries with subtitles: the panel keeps its content width with a divider. */
@Preview(showBackground = true, widthDp = 411)
@Composable
private fun OpenCodeOverflowMenuGroupedPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeTopBarOverflowHost(
            expanded = true,
            onDismissRequest = {},
            entries = previewGroupedOverflowMenuEntries(),
        ) {
            OpenCodeTopBar(title = "Sessions", showDivider = true)
        }
    }
}

/** Headed groups with a typed-command hint and a count on the trailing edge. */
@Preview(showBackground = true, widthDp = 411)
@Composable
private fun OpenCodeOverflowMenuHeadedPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeTopBarOverflowHost(
            expanded = true,
            onDismissRequest = {},
            entries =
                listOf(
                    OpenCodeOverflowMenuEntry(
                        title = "Start a new session",
                        icon = OpenCodeIcons.Add,
                        heading = "Session",
                        trailing = OpenCodeOverflowMenuEntryTrailing.Shortcut("/new"),
                        onClick = {},
                    ),
                    OpenCodeOverflowMenuEntry(title = "Rename session", icon = OpenCodeIcons.Edit, onClick = {}),
                    OpenCodeOverflowMenuEntry(
                        title = "Review changes",
                        icon = OpenCodeIcons.Description,
                        heading = "Inspect",
                        trailing = OpenCodeOverflowMenuEntryTrailing.Count(3, "3 uncommitted files"),
                        onClick = {},
                    ),
                    OpenCodeOverflowMenuEntry(
                        title = "Delete",
                        icon = OpenCodeIcons.Close,
                        destructive = true,
                        dividerAbove = true,
                        onClick = {},
                    ),
                ),
        ) {
            OpenCodeTopBar(title = "Session", showDivider = true)
        }
    }
}

private fun previewGroupedOverflowMenuEntries(): List<OpenCodeOverflowMenuEntry> =
    listOf(
        OpenCodeOverflowMenuEntry(title = "Search sessions", icon = OpenCodeIcons.Search, onClick = {}),
        OpenCodeOverflowMenuEntry(
            title = "Archived sessions",
            icon = OpenCodeIcons.Archive,
            subtitle = "4 in All projects",
            onClick = {},
        ),
        OpenCodeOverflowMenuEntry(
            title = "Worktrees",
            icon = OpenCodeIcons.CallSplit,
            subtitle = "3 across 2 projects",
            onClick = {},
        ),
        OpenCodeOverflowMenuEntry(
            title = "Settings",
            icon = OpenCodeIcons.Settings,
            dividerAbove = true,
            onClick = {},
        ),
    )

private fun previewOverflowMenuEntries(): List<OpenCodeOverflowMenuEntry> =
    listOf(
        OpenCodeOverflowMenuEntry(
            title = "Working tree",
            icon = OpenCodeIcons.Check,
            accessibilityLabel = "Working tree, selected",
            onClick = {},
        ),
        OpenCodeOverflowMenuEntry(
            title = "Main branch",
            icon = null,
            onClick = {},
        ),
        OpenCodeOverflowMenuEntry(
            title = "Disabled action",
            icon = OpenCodeIcons.Settings,
            enabled = false,
            subtitle = "Needs an opencode v2 server",
            onClick = {},
        ),
        OpenCodeOverflowMenuEntry(
            title = "Delete",
            icon = OpenCodeIcons.Close,
            destructive = true,
            dividerAbove = true,
            onClick = {},
        ),
    )
