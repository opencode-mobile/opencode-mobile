package dev.opencode.designsystem.components.data

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSOnSolid
import dev.opencode.designsystem.draw.SelectableWords
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSChatMessageLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.ceil
import kotlin.math.floor

enum class DSChatMessageKind { sent, received, reply }

/** Where a message stands among those of one sender after each other. */
enum class DSChatMessageGroup { single, first, middle, last }

enum class DSChatMessageState { enabled, sending, failed, working }

/** What Rendered Markdown needs beside a message's `document`: the words that it speaks or shows, and where a link goes. */
class DSChatMessageMarkdown(
    val imageLabel: String,
    val copyLabel: String,
    val copiedLabel: String,
    val tableLabel: String,
    val onLink: (destination: String) -> Unit,
)

/** Something to do with a message: an icon button with a [glyph], or a small Button with only its [label], such as a quick answer. */
class DSChatMessageAction(
    val label: String,
    val glyph: DSGlyph? = null,
    val enabled: Boolean = true,
    val look: DSLook? = null,
    val onClick: () -> Unit,
)

/**
 * One message of a conversation: a bubble at the end side that the person `sent`, one at the start side that somebody else wrote,
 * or a long `reply` over the whole width, without a bubble. Its words are [text], which keeps its line breaks, or a [document],
 * drawn as [markdown] says. [attachments] stand before the words and [content] after them.
 *
 * The words read in their own direction, that of the first letter of the [text] or of the [document], whatever the app's is. All
 * else goes by the app's: the side of the bubble, the avatar, the [sender], the line under it and the [actions].
 *
 * A `DSChatThread` says the [group], which for a `reply` is always `single`. [sender] and [avatar], a small one, show on the first
 * message of it and [time] and [status] on the last, or where the message has failed. [status] says in words what a state
 * means: "Sending", "Not sent", "Reading three files".
 *
 * A screen reader hears a message of plain words as one: who, the words, the time and the status, or [accessibilityLabel] in their
 * place. A document is read element by element, under a group with that name.
 */
@Composable
fun DSChatMessage(
    modifier: Modifier = Modifier,
    text: String? = null,
    document: DSMarkdownDocument? = null,
    markdown: DSChatMessageMarkdown? = null,
    kind: DSChatMessageKind = DSChatMessageKind.sent,
    group: DSChatMessageGroup = DSChatMessageGroup.single,
    state: DSChatMessageState = DSChatMessageState.enabled,
    sender: String? = null,
    avatar: (@Composable () -> Unit)? = null,
    time: String? = null,
    status: String? = null,
    actions: List<DSChatMessageAction> = emptyList(),
    accessibilityLabel: String? = null,
    look: DSChatMessageLook? = null,
    attachments: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val working = state == DSChatMessageState.working

    // Only an answer is waited for.
    @Suppress("NAME_SHADOWING")
    val kind = if (working) DSChatMessageKind.reply else kind

    // A reply is alone, whatever it is told: it shows who wrote it and when.
    @Suppress("NAME_SHADOWING")
    val group = if (kind == DSChatMessageKind.reply) DSChatMessageGroup.single else group

    @Suppress("NAME_SHADOWING")
    val avatar = avatar ?: LocalDSGroupAvatar.current
    val style = DSTheme.component("chatMessage", look)
    val space = DSTheme.space
    val opens = group == DSChatMessageGroup.first || group == DSChatMessageGroup.single
    val closes = group == DSChatMessageGroup.last || group == DSChatMessageGroup.single
    val sent = kind == DSChatMessageKind.sent
    val isPlain = document == null && attachments == null && content == null
    val spoken =
        accessibilityLabel
            ?: listOfNotNull(sender, text.takeIf { isPlain }, time, status.takeUnless { working })
                .filter { it.isNotEmpty() }
                .joinToString(", ")
    val name =
        when {
            spoken.isEmpty() -> Modifier
            isPlain -> Modifier.clearAndSetSemantics { contentDescription = spoken }
            else -> Modifier.semantics { contentDescription = spoken }
        }
    val hasWords = text != null || document != null || attachments != null || content != null

    MessageRow(
        kind = kind,
        fills = document?.isWide == true,
        hasAvatar = !sent && avatar != null,
        firstLine =
            if (kind ==
                DSChatMessageKind.reply
            ) {
                style.text("text").lineHeight()
            } else {
                style.text("text").lineHeight() + style.space("padY") * 2
            },
        modifier = modifier.semantics { isTraversalGroup = true },
        avatar = { if (opens && !sent) avatar?.invoke() },
    ) {
        if (hasWords) {
            Bubble(kind, group, style, name) {
                // A long word is measured here, so the part that hugs its words comes right inside.
                val across = if (kind == DSChatMessageKind.reply) Modifier.fillMaxWidth() else Modifier
                Column(across, verticalArrangement = Arrangement.spacedBy(space.sm)) {
                    if (opens) {
                        sender?.let { DSLabel(it, style.text("metaText"), color = LocalDSOnBubble.current ?: DSTheme.colors.textMuted) }
                    }
                    attachments?.invoke()
                    val interfaceDirection = LocalLayoutDirection.current
                    val own = document?.let { it.direction?.layout } ?: text?.takeIf { document == null }?.let(::wordsDirection)
                    // Where something else makes the bubble wider, the words stand at the side that they start from.
                    val side = if (own == null || own == interfaceDirection) Alignment.Start else Alignment.End
                    Box(Modifier.align(side)) {
                        CompositionLocalProvider(LocalLayoutDirection provides (own ?: interfaceDirection)) {
                            Words(text, document, markdown, style.text("text"), hugs = kind != DSChatMessageKind.reply)
                        }
                    }
                    content?.invoke()
                }
            }
        }
        // The line under the bubble and the glyphs stand on the edge of the words, buttons with a label on the bubble's.
        val edge = if (kind == DSChatMessageKind.reply) space.none else style.space("padX")
        val shows = closes || state == DSChatMessageState.failed
        Foot(
            state = state,
            time = time.takeIf { shows },
            status = status.takeIf { shows || working },
            type = style.text("metaText"),
            name = spoken,
            // Words that are read with the message are not read twice.
            isRead = isPlain && hasWords,
            modifier =
                Modifier.padding(
                    start = edge,
                    end = edge,
                    top =
                        if (!hasWords) {
                            space.none
                        } else if (working) {
                            space.sm
                        } else {
                            space.xs
                        },
                ),
        )
        if (actions.isNotEmpty()) Actions(actions, atEnd = sent, edge = edge, modifier = Modifier.padding(top = space.sm))
    }
}

/** The avatar of the group in a thread, for its first message to draw and for the others to keep the room of. */
internal val LocalDSGroupAvatar = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** Whether the thread itself says that the message is whole. */
internal val LocalDSSaidByThread = compositionLocalOf { false }

/** The colour of everything in a bubble with a colour of its own. Null in a neutral one, on what has a ground of its own there, and outside. */
internal val LocalDSOnBubble = staticCompositionLocalOf<Color?> { null }

/** For what keeps a ground of its own in a coloured bubble: what stands on it is drawn as on the page. */
@Composable
internal fun OutOfBubble(content: @Composable () -> Unit) {
    if (LocalDSOnBubble.current == null) return content()
    CompositionLocalProvider(LocalDSOnBubble provides null, LocalDSOnSolid provides null, content = content)
}

/** A block of code and a Table scroll by themselves and take all the width that a message may have. */
private val DSMarkdownDocument.isWide: Boolean
    get() = blocks.any { it is DSMarkdownBlock.CodeBlock || it is DSMarkdownBlock.DiffBlock || it is DSMarkdownBlock.Table }

@Composable
private fun DSComponentStyle.bubbleFill(kind: DSChatMessageKind): DSFill {
    val stroke = stroke("stroke")
    return when (val word = option(if (kind == DSChatMessageKind.sent) "sentFill" else "receivedFill")) {
        "accent", "primary" -> dsFill("solid", DSTone.of(word), stroke)
        else -> dsFill(word, stroke = stroke)
    }.asGround()
}

/** The fill words of a bubble that has a colour of its own. */
private val coloured = setOf("soft", "accent", "primary")

@Composable
private fun Bubble(
    kind: DSChatMessageKind,
    group: DSChatMessageGroup,
    style: DSComponentStyle,
    name: Modifier,
    content: @Composable () -> Unit,
) {
    if (kind == DSChatMessageKind.reply) {
        Box(name) { content() }
        return
    }
    val fill = style.bubbleFill(kind)
    val own = fill.content.takeIf { style.option(if (kind == DSChatMessageKind.sent) "sentFill" else "receivedFill") in coloured }
    val line = style.text("text").lineHeight() + style.space("padY") * 2
    val corners =
        bubbleCorners(
            group = group,
            round = style.radius("radius"),
            joined = style.radius("joinedRadius"),
            tail = DSTheme.shape.xs.takeIf { style.option("tail") == "corner" },
            most = line / 2,
        )
    DSContainer(
        fill = fill,
        shape =
            if (kind == DSChatMessageKind.sent) {
                RoundedCornerShape(topStart = corners.round, topEnd = corners.top, bottomEnd = corners.bottom, bottomStart = corners.round)
            } else {
                RoundedCornerShape(topStart = corners.top, topEnd = corners.round, bottomEnd = corners.round, bottomStart = corners.bottom)
            },
        modifier = name,
    ) {
        CompositionLocalProvider(LocalDSOnBubble provides own, LocalDSOnSolid provides (own ?: LocalDSOnSolid.current)) {
            Box(Modifier.padding(horizontal = style.space("padX"), vertical = style.space("padY"))) { content() }
        }
    }
}

/** The corners of a bubble: [top] and [bottom] at the sender's side, and [round] for the two others. */
internal data class BubbleCorners(
    val top: Dp,
    val bottom: Dp,
    val round: Dp,
)

/** The corners in a [group], where those that face another bubble are [joined] and the last one may have a [tail]. None is more than [most]. */
internal fun bubbleCorners(
    group: DSChatMessageGroup,
    round: Dp,
    joined: Dp,
    tail: Dp?,
    most: Dp,
): BubbleCorners {
    val whole = minOf(round, most)
    val facing = minOf(joined, most)
    val followsOne = group == DSChatMessageGroup.middle || group == DSChatMessageGroup.last
    val leadsOne = group == DSChatMessageGroup.first || group == DSChatMessageGroup.middle
    return BubbleCorners(
        top = if (followsOne) facing else whole,
        bottom = if (leadsOne) facing else minOf(tail ?: whole, most),
        round = whole,
    )
}

@Composable
private fun Words(
    text: String?,
    document: DSMarkdownDocument?,
    markdown: DSChatMessageMarkdown?,
    type: DSTypeRole,
    hugs: Boolean,
) {
    if (document != null) {
        DSRenderedMarkdown(
            document = document,
            imageLabel = markdown?.imageLabel.orEmpty(),
            copyLabel = markdown?.copyLabel.orEmpty(),
            copiedLabel = markdown?.copiedLabel.orEmpty(),
            tableLabel = markdown?.tableLabel.orEmpty(),
            onLink = { markdown?.onLink?.invoke(it) },
            modifier = if (hugs && !document.isWide) Modifier.hugsWords() else Modifier,
        )
    } else if (text != null) {
        // Selecting takes the focus, which on a keyboard is for the controls only.
        val inputs = LocalInputModeManager.current
        SelectableWords(Modifier.focusProperties { canFocus = inputs.inputMode == InputMode.Touch }) {
            val lines = remember { Lines() }
            DSLabel(text, type, if (hugs) Modifier.hugsLines(lines) else Modifier, onTextLayout = { lines.layout = it })
        }
    }
}

private val DSMarkdownDirection.layout: LayoutDirection
    get() = if (this == DSMarkdownDirection.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

/** The direction of the first letter of [text], for all of it. Null without a letter. */
internal fun wordsDirection(text: String): LayoutDirection? {
    val letter = text.codePoints().filter(Character::isLetter).findFirst()
    if (!letter.isPresent) return null
    return when (Character.getDirectionality(letter.asInt)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> LayoutDirection.Rtl
        else -> LayoutDirection.Ltr
    }
}

/** The lines of a text, known once it is measured. */
private class Lines {
    var layout: TextLayoutResult? = null
}

/** As wide as the longest of the [lines], where a text that wraps would take all the width it was given. */
private fun Modifier.hugsLines(lines: Lines): Modifier =
    layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        // Only asked how wide it wants to be: the lines are still those of the words before.
        if (!constraints.hasBoundedWidth) return@layout layout(content.width, content.height) { content.place(0, 0) }
        val all = lines.layout?.let { text -> (0 until text.lineCount).map { text.getLineLeft(it) to text.getLineRight(it) } }.orEmpty()
        val left = floor(all.minOfOrNull { it.first } ?: 0f).toInt().coerceIn(0, content.width)
        val right = ceil(all.maxOfOrNull { it.second } ?: content.width.toFloat()).toInt().coerceIn(left, content.width)
        val width = constraints.constrainWidth(right - left)
        layout(width, content.height) { content.place(-left, 0) }
    }

/** No wider than the content would be on lines without an end, for content that fills what it is given. */
private fun Modifier.hugsWords(): Modifier =
    layout { measurable, constraints ->
        val most = measurable.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(constraints.maxWidth)
        val content = measurable.measure(constraints.copy(minWidth = 0, maxWidth = maxOf(most, constraints.minWidth)))
        layout(content.width, content.height) { content.place(0, 0) }
    }

/** The line under a message: its [time] and [status], what went wrong, or that it is still being worked on, which a screen reader says once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Foot(
    state: DSChatMessageState,
    time: String?,
    status: String?,
    type: DSTypeRole,
    name: String,
    isRead: Boolean,
    modifier: Modifier,
) {
    val space = DSTheme.space
    val colors = DSTheme.colors
    val working = state == DSChatMessageState.working
    var worked by remember { mutableStateOf(working) }
    SideEffect { if (working) worked = true }
    if (!working && time == null && status == null && !worked) return
    // The same element before and after, so that the end of the work is a change of it and is said too.
    val semantics =
        when {
            working -> Modifier.clearAndSetSemantics { say(status.orEmpty()) }
            worked && !LocalDSSaidByThread.current -> Modifier.clearAndSetSemantics { say(name) }
            isRead -> Modifier.clearAndSetSemantics {}
            else -> Modifier
        }
    FlowRow(
        modifier = modifier.then(semantics).defaultMinSize(minHeight = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(space.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (working) {
            Row(horizontalArrangement = Arrangement.spacedBy(space.sm)) {
                Box(Modifier.defaultMinSize(minHeight = type.lineHeight()), contentAlignment = Alignment.Center) {
                    DSSpinner(size = DSSpinnerSize.small)
                }
                status?.let { DSLabel(it, type, color = colors.textMuted) }
            }
            return@FlowRow
        }
        time?.let { DSLabel(it, type, color = colors.textMuted) }
        if (state == DSChatMessageState.failed) {
            Row(horizontalArrangement = Arrangement.spacedBy(space.xs)) {
                Box(Modifier.defaultMinSize(minHeight = type.lineHeight()), contentAlignment = Alignment.Center) {
                    DSGlyphMark(DSGlyph.error, DSTheme.size.iconSm, color = colors.dangerText)
                }
                status?.let { DSLabel(it, type, color = colors.dangerText) }
            }
        } else {
            status?.let { DSLabel(it, type, color = colors.textMuted) }
        }
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.say(words: String) {
    liveRegion = LiveRegionMode.Polite
    contentDescription = words
}

/** Always drawn. The first glyph, or the last one of a message at the end side, stands on the edge of the words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(
    actions: List<DSChatMessageAction>,
    atEnd: Boolean,
    edge: Dp,
    modifier: Modifier,
) {
    val space = DSTheme.space
    val glyphs = actions.filter { it.glyph != null }
    val labelled = actions.filter { it.glyph == null }
    val side = DSTheme.component("iconButton").size("sizeCompact")
    val hang = (side - DSTheme.size.iconSm) / 2 - edge
    val align = if (atEnd) Alignment.End else Alignment.Start
    Column(modifier.focusGroup(), Arrangement.spacedBy(space.sm), align) {
        if (glyphs.isNotEmpty()) {
            val room = if (hang < 0.dp) -hang else 0.dp
            val over = if (hang > 0.dp) hang else 0.dp
            Row(
                if (atEnd) {
                    Modifier.padding(end = room).outset(end = over)
                } else {
                    Modifier.padding(start = room).outset(start = over)
                },
            ) {
                glyphs.forEach { action ->
                    DSIconButton(
                        glyph = requireNotNull(action.glyph),
                        accessibilityLabel = action.label,
                        onClick = action.onClick,
                        emphasis = DSIconButtonEmphasis.tertiary,
                        size = DSIconButtonSize.compact,
                        enabled = action.enabled,
                        look = action.look?.let { DSIconButtonLook.own(it.name) },
                    )
                }
            }
        }
        if (labelled.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(space.sm, align),
                verticalArrangement = Arrangement.spacedBy(space.sm),
            ) {
                labelled.forEach {
                    DSButton(
                        it.label,
                        it.onClick,
                        emphasis = DSButtonEmphasis.secondary,
                        size = DSButtonSize.compact,
                        enabled = it.enabled,
                        look = it.look?.let { look -> DSButtonLook.own(look.name) },
                    )
                }
            }
        }
    }
}

/** How wide a bubble may be in a thread this [wide]: 80% of it, 85% at a text size of more than 130%, and at most [most]. */
internal fun bubbleWidth(
    wide: Int,
    fontScale: Float,
    most: Int,
): Int = minOf((wide * if (fontScale > LARGE_TEXT) WIDER else WIDE).toInt(), most)

/** Whether an avatar has no room beside words in [room] pixels, of which it takes [taken], and so goes above them. */
internal fun avatarGoesAbove(
    room: Int,
    taken: Int,
    word: Int,
): Boolean = taken > 0 && room - taken < word

/**
 * The avatar and, beside it or under it, all the rest of a message, at the side of its [kind]. The messages of a group without their
 * own keep the room of one: a small avatar and the gap after it. [firstLine] is how high the first line stands with its padding.
 */
@Composable
private fun MessageRow(
    kind: DSChatMessageKind,
    fills: Boolean,
    hasAvatar: Boolean,
    firstLine: Dp,
    modifier: Modifier,
    avatar: @Composable () -> Unit,
    body: @Composable () -> Unit,
) {
    val gap = DSTheme.space.sm
    val small = DSTheme.size.controlSm
    val most = DSTheme.size.touch * MOST_TOUCHES
    val sent = kind == DSChatMessageKind.sent
    val besideWords: Density.(IntrinsicMeasurable?) -> Int = { picture ->
        if (hasAvatar) maxOf(picture?.maxIntrinsicWidth(Constraints.Infinity) ?: 0, small.roundToPx()) + gap.roundToPx() else 0
    }
    DSAskedLayout(
        contents = listOf(avatar, body),
        modifier = modifier,
        // The avatar goes above them, and a bubble leaves a part of the width free.
        narrowest = { (pictures, parts) ->
            val words = parts.maxOfOrNull { if (fills) 0 else it.minIntrinsicWidth(Constraints.Infinity) } ?: 0
            maxOf((words / WIDE).toInt(), besideWords(pictures.firstOrNull()), small.roundToPx())
        },
        widest = { (pictures, parts) ->
            val words = parts.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
            minOf((words / WIDE).toInt(), most.roundToPx()) + besideWords(pictures.firstOrNull())
        },
    ) { (pictures, parts), constraints, take ->
        val wide = constraints.maxWidth
        val density: Density = this
        val allowed = if (kind == DSChatMessageKind.reply) wide else bubbleWidth(wide, density.fontScale, most.roundToPx())
        val picture = pictures.firstOrNull()?.let { take(it, Constraints(maxWidth = wide)) }
        val taken = if (hasAvatar) maxOf(picture?.width ?: 0, small.roundToPx()) + gap.roundToPx() else 0
        // A word in something that scrolls sideways asks for nothing.
        val word = if (hasAvatar) parts.maxOfOrNull { if (fills) 0 else it.minIntrinsicWidth(Constraints.Infinity) } ?: 0 else 0
        val above = avatarGoesAbove(minOf(wide, allowed + taken), taken, minOf(word, allowed))
        val beside = if (above) 0 else taken
        val room = minOf(allowed, wide - beside).coerceAtLeast(0)
        val own =
            parts.mapIndexed { index, part ->
                val filled = kind == DSChatMessageKind.reply || fills && index == 0
                take(part, Constraints(minWidth = if (filled) room else 0, maxWidth = room))
            }
        val head = if (above && picture != null) picture.height + gap.roundToPx() else 0
        // Level with the first line; one that is taller than it starts at the top.
        val down = if (above || picture == null) 0 else ((firstLine.roundToPx() - picture.height) / 2).coerceAtLeast(0)
        val height = maxOf(head + own.sumOf { it.height }, if (above || picture == null) 0 else down + picture.height)
        layout(wide, height) {
            picture?.placeRelative(0, down)
            var y = head
            own.forEach {
                it.placeRelative(if (sent) wide - it.width else beside, y)
                y += it.height
            }
        }
    }
}

private const val WIDE = 0.8f
private const val WIDER = 0.85f
private const val LARGE_TEXT = 1.3f
private const val MOST_TOUCHES = 12
