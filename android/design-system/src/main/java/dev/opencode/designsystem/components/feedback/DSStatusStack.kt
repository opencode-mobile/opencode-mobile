package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import dev.opencode.designsystem.theme.dsShape

/** One Inline Notice of a [DSStatusStack], known by its [id]. With a [dismissLabel] it has a close button, which calls [onDismiss]. */
class DSStatusNotice(
    val id: Any,
    val title: String?,
    val body: String? = null,
    val tone: DSInlineNoticeTone = DSInlineNoticeTone.info,
    val action: DSInlineNoticeAction = DSInlineNoticeAction.none,
    val actionLabel: String = "",
    val onAction: () -> Unit = {},
    val dismissLabel: String? = null,
    val onDismiss: () -> Unit = {},
)

/**
 * Several [notices], the most urgent first. Closed, it shows the first [visible] of them, or one with the edges of the next two
 * where the style piles them up, and a button with the [moreLabel] of how many more there are. The caller takes a dismissed notice
 * out of the list; without any the stack draws nothing.
 */
@Composable
fun DSStatusStack(
    notices: List<DSStatusNotice>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    accessibilityLabel: String,
    moreLabel: (Int) -> String,
    lessLabel: String,
    modifier: Modifier = Modifier,
    visible: Int = 2,
) {
    if (notices.isEmpty()) return
    val style = DSTheme.component("statusStack")
    val piled = style.option("collapsed") == "pile"
    val list = notices.byUrgency()
    val closed = if (piled) 1 else visible.coerceAtLeast(1)
    val shown = if (expanded) list else list.take(closed)
    val rest = list.size - closed
    val button = remember { FocusRequester() }
    val closes = remember { mutableMapOf<Any, FocusRequester>() }
    var left by remember { mutableStateOf<Int?>(null) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    // The next notice takes the place of the one that went, and the focus with it.
    LaunchedEffect(notices.size) {
        val from = left ?: return@LaunchedEffect
        left = null
        val next = (shown.drop(from) + shown.take(from).asReversed()).firstOrNull { it.dismissLabel != null }
        val spot = next?.let { closes[it.id] } ?: button.takeIf { rest > 0 }
        spot?.requestFocus()
    }
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.semantics {
                contentDescription = accessibilityLabel
                collectionInfo = CollectionInfo(rowCount = shown.size, columnCount = 1)
            },
            Arrangement.spacedBy(style.space("gap")),
        ) {
            shown.forEachIndexed { index, notice ->
                key(notice.id) {
                    Box(Modifier.semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }) {
                        val close = remember { closes.getOrPut(notice.id) { FocusRequester() } }
                        CompositionLocalProvider(LocalDSDismissFocus provides DismissFocus(close, keepsFocus(list, notice, closed))) {
                            StackedNotice(notice) {
                                if (keyboard) left = index
                                notice.onDismiss()
                            }
                        }
                    }
                }
            }
        }
        if (piled && !expanded) list.drop(1).take(EDGES).forEachIndexed { index, notice -> PileEdge(style, notice.tone, index + 1) }
        if (rest > 0) {
            val padding = DSTheme.component("button").space("padX")
            DSButton(
                label = if (expanded) lessLabel else moreLabel(rest),
                onClick = { onExpandedChange(!expanded) },
                modifier =
                    Modifier
                        .then(if (piled) Modifier.align(Alignment.CenterHorizontally) else Modifier.outset(start = padding))
                        .padding(top = DSTheme.space.xs)
                        .focusRequester(button)
                        .semantics {
                            if (expanded) {
                                collapse {
                                    onExpandedChange(false)
                                    true
                                }
                            } else {
                                expand {
                                    onExpandedChange(true)
                                    true
                                }
                            }
                        },
                emphasis = DSButtonEmphasis.tertiary,
                size = DSButtonSize.compact,
            )
        }
    }
}

/** Whether a stack still has a button for the focus once the [gone] one is dismissed: another close button, or its own. */
internal fun keepsFocus(
    list: List<DSStatusNotice>,
    gone: DSStatusNotice,
    closed: Int,
): Boolean = list.size - 1 > closed || list.any { it.id != gone.id && it.dismissLabel != null }

/** Takes the focus of the [close] button of an Inline Notice inside. When it goes, the stack [hands on][handsOn] the focus or not. */
internal data class DismissFocus(
    val close: FocusRequester,
    val handsOn: Boolean,
)

internal val LocalDSDismissFocus = staticCompositionLocalOf<DismissFocus?> { null }

private val urgency =
    listOf(
        DSInlineNoticeTone.danger,
        DSInlineNoticeTone.warning,
        DSInlineNoticeTone.info,
        DSInlineNoticeTone.success,
        DSInlineNoticeTone.neutral,
    )

/** The most urgent tone first. Those of one tone stay as they came. */
internal fun List<DSStatusNotice>.byUrgency(): List<DSStatusNotice> = sortedBy { urgency.indexOf(it.tone) }

@Composable
private fun StackedNotice(
    notice: DSStatusNotice,
    onDismiss: () -> Unit,
) {
    // What the stack does not set itself it has from Inline Notice.
    val settings =
        DSTheme.style
            .settings("statusStack")
            .filter { it.key in fromNotice }
            .associate { it.key to it.value }
    WithSettings("inlineNotice", settings) {
        DSInlineNotice(
            title = notice.title,
            body = notice.body,
            tone = notice.tone,
            action = notice.action,
            actionLabel = notice.actionLabel,
            onAction = notice.onAction,
            dismissible = notice.dismissLabel != null,
            dismissLabel = notice.dismissLabel.orEmpty(),
            onDismiss = onDismiss,
        )
    }
}

/** The lower edge of a notice under the first one, [depth] notices down. */
@Composable
private fun PileEdge(
    style: DSComponentStyle,
    tone: DSInlineNoticeTone,
    depth: Int,
) {
    val radius = style.radius("radius")
    val height = DSTheme.space.sm
    val flat = CornerSize(0.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = maxOf(radius, DSTheme.space.md) * depth)
            .height(height)
            .clipToBounds(),
    ) {
        // Its upper part is cut off, and the line there with it.
        DSContainer(
            fill = style.noticeFill(DSTone.of(tone.name), solid = false),
            shape = dsShape(minOf(radius, height)).copy(topStart = flat, topEnd = flat),
            modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true).height(height * 2),
        ) {}
    }
}

private val fromNotice = setOf("radius", "fill", "stroke", "accent")

/** How many notices a pile shows the edges of. */
private const val EDGES = 2
