package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonWords
import dev.opencode.designsystem.components.actions.LocalDSOnBar
import dev.opencode.designsystem.components.navigation.BarActionButton
import dev.opencode.designsystem.components.navigation.BarActions
import dev.opencode.designsystem.components.navigation.BarButtonLook
import dev.opencode.designsystem.components.navigation.BesideCircles
import dev.opencode.designsystem.components.navigation.DSApartFromBar
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.components.navigation.DSBarPart
import dev.opencode.designsystem.components.navigation.barButtonLook
import dev.opencode.designsystem.components.navigation.buttonHang
import dev.opencode.designsystem.components.navigation.widths
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import dev.opencode.designsystem.theme.dsShape

/**
 * The grabber and the title of a [sheet], with a button before it and up to three after it. [ways] are what a screen reader can do with the
 * sheet, on its title.
 */
@Composable
internal fun SheetHead(
    style: DSComponentStyle,
    sheet: Sheet,
    held: Boolean,
    modifier: Modifier,
    ways: List<CustomAccessibilityAction> = emptyList(),
) {
    val space = DSTheme.space
    val colors = DSTheme.colors
    val padX = style.space("padX")
    val grabber = style.option("grabber") == "bar"
    val hasButtons = sheet.headStart != null || sheet.headEnd.isNotEmpty()
    val top = style.sizeBetween("headTop") ?: if (grabber) space.sm else space.lg
    Column(
        modifier = modifier.fillMaxWidth().padding(top = top, bottom = style.sizeBetween("headBottom") ?: space.md),
        verticalArrangement = Arrangement.spacedBy(if (hasButtons) space.sm else space.md),
    ) {
        if (grabber) {
            DSContainer(
                fill = DSFill(if (held) colors.textMuted else colors.borderStrong, colors.text),
                shape = dsShape(DSTheme.shape.full),
                modifier = Modifier.align(Alignment.CenterHorizontally).size(DSTheme.size.controlSm, space.xs),
            ) {}
        }
        if (hasButtons) {
            HeadRow(style, sheet, ways, padX)
        } else {
            HeadTitle(sheet, style.text("titleText"), Modifier.padding(horizontal = padX), ways)
        }
    }
}

/** The title, or what the caller draws for it. It is one element with its [ways] for a screen reader, and none without words. */
@Composable
private fun HeadTitle(
    sheet: Sheet,
    type: DSTypeRole,
    modifier: Modifier,
    ways: List<CustomAccessibilityAction>,
) {
    val words =
        modifier.semantics {
            heading()
            if (ways.isNotEmpty()) customActions = ways
        }
    if (sheet.titleContent != null) {
        Box(words) { DSApartFromBar(sheet.titleContent) }
    } else if (sheet.title.isNotEmpty()) {
        DSLabel(sheet.title, type, words, maxLines = sheet.titleMaxLines ?: Int.MAX_VALUE)
    }
}

/** The title between buttons drawn as those of a Top Bar, or on a line under them when it would break inside a word there. */
@Composable
private fun HeadRow(
    style: DSComponentStyle,
    sheet: Sheet,
    ways: List<CustomAccessibilityAction>,
    padX: Dp,
) = WithSettings("topBar", style.headButtons()) {
    val headStart = sheet.headStart
    val headEnd = sheet.headEnd
    val type = style.text("titleText")
    val look = DSTheme.component("topBar").barButtonLook()
    val labels = remember { BarLabels() }
    val gap = style.sizeBetween("headGap") ?: DSTheme.space.sm
    val lineGap = DSTheme.space.sm
    val least = style.sizeBetween("headHeight") ?: DSTheme.size.touch
    // A title that is cut, and one of the caller's, has all the room beside the buttons.
    val staysBeside = sheet.titleMaxLines != null || sheet.titleContent != null
    val widthOf = widths(type)
    val parts = type.cased(sheet.title).split(SPACES)
    // A drag that starts on a button stays with the button.
    val holds = Modifier.draggable(rememberDraggableState {}, Orientation.Vertical)
    CompositionLocalProvider(LocalDSOnBar provides true) {
        Layout(
            contents =
                listOf(
                    { HeadTitle(sheet, type, Modifier.semantics { traversalIndex = -1f }, ways) },
                    {
                        headStart?.let {
                            Box(
                                holds.padding(start = buttonHang(look, it, padX)),
                            ) { BesideCircles(look, labels) { StartButton(it, look) } }
                        }
                    },
                    {
                        if (headEnd.isNotEmpty()) {
                            BesideCircles(look, labels) {
                                val place = holds.padding(end = buttonHang(look, headEnd.last(), padX))
                                if (style.option("headGroup") == "joined" && look.own && headEnd.isOneGroup()) {
                                    DSButtonGroup(headEnd.mapNotNull { it.inGroup() }, place, look = DSButtonGroupLook.joined)
                                } else {
                                    BarActions(headEnd, look, place)
                                }
                            }
                        }
                    },
                ),
            modifier = Modifier.semantics { isTraversalGroup = true },
        ) { (titles, starts, ends), constraints ->
            val width = constraints.maxWidth
            val loose = Constraints(maxWidth = width)
            val first = starts.firstOrNull()?.measure(loose)
            val last = ends.firstOrNull()?.measure(loose.copy(maxWidth = width - (first?.width ?: 0)))
            val places =
                headPlaces(
                    width = width,
                    start = first?.width ?: 0,
                    end = last?.width ?: 0,
                    // A line may not end at a hyphen, so only spaces part the words.
                    word = if (staysBeside) 0 else parts.maxOf { widthOf(it) },
                    edge = padX.roundToPx(),
                    gap = gap.roundToPx(),
                )
            val leastWidth = if (staysBeside) places.width else 0
            val words = titles.firstOrNull()?.measure(Constraints(minWidth = leastWidth, maxWidth = places.width))
            val buttons = maxOf(first?.height ?: 0, last?.height ?: 0)
            val row = maxOf(least.roundToPx(), buttons, if (places.isUnder) 0 else words?.height ?: 0)
            layout(width, if (places.isUnder) row + lineGap.roundToPx() + (words?.height ?: 0) else row) {
                // The order of placing is the order of focus.
                words?.placeRelative(places.left, if (places.isUnder) row + lineGap.roundToPx() else (row - words.height) / 2)
                first?.placeRelative(0, (row - first.height) / 2)
                last?.placeRelative(width - last.width, (row - last.height) / 2)
            }
        }
    }
}

/** What the head has in place of the Top Bar's own settings. */
private fun DSComponentStyle.headButtons(): Map<String, String> =
    mapOf("actionMaterial" to "solid") + if (option("headGroup") == "joined") mapOf("actionGroup" to "joined") else emptyMap()

@Composable
private fun StartButton(
    item: DSBarItem,
    look: BarButtonLook,
) = if (item is DSBarAction) BarActionButton(item, look) else BarActions(listOf(item), look)

/** Whether these can stand in one Button Group, which a part of the caller's cannot. */
private fun List<DSBarItem>.isOneGroup(): Boolean = size > 1 && none { it is DSBarPart }

private fun DSBarItem.inGroup(): DSButtonGroupItem? =
    when (this) {
        is DSBarAction -> DSButtonGroupItem(label, onClick, leadingIcon = glyph, enabled = enabled, words = DSButtonWords.hidden)
        is DSBarButton -> DSButtonGroupItem(label, onClick, leadingIcon = leadingIcon, trailingIcon = trailingIcon, enabled = enabled)
        is DSBarPart -> null
    }

private val SPACES = Regex("\\s+")

/** Where the title of a head starts and how wide it may be, beside the buttons or [isUnder] them. */
internal data class HeadPlaces(
    val left: Int,
    val width: Int,
    val isUnder: Boolean,
)

/** The [start] and [end] widths have the room to the [edge] in them. [word] is the widest word of the title. */
internal fun headPlaces(
    width: Int,
    start: Int,
    end: Int,
    word: Int,
    edge: Int,
    gap: Int,
): HeadPlaces {
    val left = if (start > 0) start + gap else edge
    val right = if (end > 0) end + gap else edge
    val room = width - left - right
    if (word <= room) return HeadPlaces(left, room, isUnder = false)
    return HeadPlaces(edge, (width - 2 * edge).coerceAtLeast(0), isUnder = true)
}
