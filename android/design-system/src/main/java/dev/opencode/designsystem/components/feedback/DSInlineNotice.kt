package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSCutsAtHeight
import dev.opencode.designsystem.draw.LocalDSOnSolid
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.toneFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSInlineNoticeTone { info, success, warning, danger, neutral }

enum class DSInlineNoticeAction { none, link, button, dismiss }

enum class DSInlineNoticeEmphasis { soft, solid, plain }

/**
 * A message inside the page about the content near it. [actionLabel] is the text of the link or button, or what a screen
 * reader says for the dismiss button. The caller removes the notice when [onAction] reports a dismissal.
 *
 * With [dismissible] the notice has the close button beside any other [action]: [dismissLabel] is what a screen reader says
 * for it, and [onDismiss] reports it. [media] is a picture in place of the icon. A `solid` [emphasis] fills the notice
 * with the tone's own colour, and a `plain` one has no ground, no side room and no bar: it stands on what the notice stands on.
 *
 * [actionContent] is a control of the caller's own where the link or the button would be.
 */
@Composable
fun DSInlineNotice(
    title: String?,
    modifier: Modifier = Modifier,
    body: String? = null,
    tone: DSInlineNoticeTone = DSInlineNoticeTone.info,
    glyph: DSGlyph? = null,
    action: DSInlineNoticeAction = DSInlineNoticeAction.none,
    actionLabel: String = "",
    onAction: () -> Unit = {},
    dismissible: Boolean = false,
    dismissLabel: String = "",
    onDismiss: () -> Unit = {},
    media: Painter? = null,
    emphasis: DSInlineNoticeEmphasis = DSInlineNoticeEmphasis.soft,
    actionContent: (@Composable () -> Unit)? = null,
) {
    val style = DSTheme.component("inlineNotice")
    val space = DSTheme.space
    val type = DSTheme.type
    val messageTone = DSTone.of(tone.name)
    val solid = emphasis == DSInlineNoticeEmphasis.solid
    val plain = emphasis == DSInlineNoticeEmphasis.plain
    val fill = style.noticeFill(messageTone, solid).let { if (plain) DSFill(Color.Transparent, it.content) else it }
    val ink = if (solid) fill.content else DSTheme.colors.tone(messageTone).ink
    val line = if (solid) fill.content else DSTheme.colors.tone(messageTone).line
    val accent = style.option("accent")
    val pictured = accent == "icon" || accent == "iconUnlessNeutral" && (glyph != null || messageTone != DSTone.neutral)
    val said = if (style.option("announce") == "none") null else messageTone
    val beside = style.option("actionPlace") == "end"
    val padX = if (plain) space.none else style.space("padX")
    val padY = if (plain) space.none else space.md
    val bodyInk =
        when {
            solid -> fill.content
            style.option("bodyColor") == "text" -> DSTheme.colors.text
            messageTone == DSTone.neutral -> DSTheme.colors.textMuted
            else -> fill.content
        }
    val closes = dismissible || action == DSInlineNoticeAction.dismiss
    val closeLabel = if (dismissible) dismissLabel else actionLabel
    val inStack = LocalDSDismissFocus.current
    val onClose = if (dismissible) onDismiss else onAction
    val closeSide = DSTheme.component("iconButton").size("sizeCompact")
    val barWidth = DSTheme.stroke.thick * 2
    val barred = accent == "bar" && !plain
    val bar =
        if (barred) {
            Modifier.drawBehind {
                val width = barWidth.toPx()
                val edge = fill.borderWidth.toPx()
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width - edge else edge
                drawRect(line, Offset(left, 0f), Size(width, size.height))
            }
        } else {
            Modifier
        }

    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            modifier.fillMaxWidth().semantics {
                said?.let { announce(it) }
                if (closes) {
                    dismiss {
                        onClose()
                        true
                    }
                }
            },
        clipContent = barred,
    ) {
        CompositionLocalProvider(LocalDSOnSolid provides fill.content.takeIf { solid }) {
            NoticeLayout(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(bar)
                        .heightIn(min = if (closes) closeSide + space.sm * 2 else space.none)
                        .padding(
                            start = padX + if (barred) barWidth + fill.borderWidth else space.none,
                            end = if (closes) padX + closeSide - space.sm + space.md else padX,
                        ).padding(vertical = padY),
                beside = beside,
                keepsBeside = beside && style.option("actionOverflow") == "squeeze",
                mark = {
                    val alone = type.caption.takeIf { title == null && body != null }
                    NoticeMark(media, (glyph ?: messageTone.messageGlyph()).takeIf { pictured }, ink, alone)
                },
                words = {
                    title?.let { DSLabel(it, type.bodyStrong) }
                    body?.let { DSLabel(it, type.caption, color = bodyInk) }
                },
                action = {
                    // The layout keeps `xxs` between the lines already.
                    val aboveLink = if (beside) space.none else space.xs
                    val aboveButton = if (beside) space.none else space.sm - space.xxs
                    when {
                        actionContent != null ->
                            Box(Modifier.padding(top = if (action == DSInlineNoticeAction.link) aboveLink else aboveButton)) {
                                actionContent()
                            }
                        action == DSInlineNoticeAction.link ->
                            Box(Modifier.padding(top = aboveLink)) { DSLink(actionLabel, onAction) }
                        action == DSInlineNoticeAction.button ->
                            Box(Modifier.padding(top = aboveButton)) {
                                if (solid) {
                                    val button = DSFill(background = fill.content, content = fill.background)
                                    MessageButton(
                                        actionLabel,
                                        onAction,
                                        button,
                                        DSTheme.component("button").space("padX"),
                                    )
                                } else {
                                    MessageAction(actionLabel, onAction)
                                }
                            }
                        else -> Unit
                    }
                },
            )
            if (closes) {
                val circled = DSTheme.component("iconButton").option("secondaryFill") == "tonal"
                DismissButton(
                    accessibilityLabel = closeLabel,
                    onClick = onClose,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .then(inStack?.let { Modifier.focusRequester(it) } ?: Modifier)
                            .padding(
                                top = if (circled) space.sm else space.md - space.sm,
                                end = if (circled) space.sm else (padX - space.sm).coerceAtLeast(space.none),
                            ),
                    fill = closeFill(circled, solid, fill.content),
                )
            }
        }
    }
}

/** A solid notice is the tone's own colour with nothing around it, whatever the style's `fill` and `stroke` say. */
@Composable
internal fun DSComponentStyle.noticeFill(
    tone: DSTone,
    solid: Boolean,
): DSFill {
    if (solid) return if (tone == DSTone.neutral) dsFill("inverse") else dsFill("solid", tone)
    val word = option("fill")
    val fill = toneFill(word, if (word == "surface") DSTone.neutral else tone, stroke("stroke"))
    return if (option("ground") == "seeThrough") fill else fill.asGround()
}

/** The close button's fill: a circle in a style whose secondary icon buttons are, and see-through in the others. */
@Composable
private fun closeFill(
    circled: Boolean,
    solid: Boolean,
    content: Color,
): DSFill =
    when {
        !circled -> dsFill("ghost").copy(content = content)
        solid -> DSFill(content.copy(alpha = CIRCLE_ON_SOLID), content)
        else -> dsFill("tonal", DSTone.neutral, DSTheme.component("iconButton").stroke("stroke"))
    }

/** [alone] is the type of the words where no title stands over them. */
@Composable
private fun NoticeMark(
    media: Painter?,
    glyph: DSGlyph?,
    ink: Color,
    alone: DSTypeRole?,
) {
    if (media != null) {
        Image(
            painter = media,
            contentDescription = null,
            modifier =
                Modifier
                    .width(DSTheme.size.controlLg + DSTheme.space.sm)
                    .aspectRatio(MEDIA_RATIO)
                    .clip(dsShape(DSTheme.shape.xs)),
            contentScale = ContentScale.Crop,
        )
    } else if (glyph != null) {
        // The icon sits on the first line: that of the title, or of the words. Words alone can have a line lower than the icon,
        // which then reaches past it above and below, and the notice is as tall as its words.
        val line =
            if (alone == null) {
                Modifier.heightIn(min = DSTheme.type.bodyStrong.lineHeight())
            } else {
                Modifier.height(alone.lineHeight()).wrapContentHeight(unbounded = true)
            }
        Box(line, contentAlignment = Alignment.Center) {
            DSGlyphMark(glyph, DSTheme.size.iconMd, color = ink)
        }
    }
}

/**
 * The [mark] with the text beside it, or above the text when the longest word of the text or of the [action] would not fit beside it. The
 * parent's end padding already leaves the close button's room.
 *
 * With [beside] the action stands at the end, in the middle of the height, and the words have the rest. It goes under them only where
 * their longest word would not fit then, and with [keepsBeside] not even there.
 */
@Composable
private fun NoticeLayout(
    modifier: Modifier,
    beside: Boolean,
    keepsBeside: Boolean,
    mark: @Composable () -> Unit,
    words: @Composable () -> Unit,
    action: @Composable () -> Unit,
) {
    val space = DSTheme.space
    val cuts = LocalDSCutsAtHeight.current
    Layout(contents = listOf(mark, words, action), modifier = modifier) { (marks, lines, actions), constraints ->
        // How tall the words and the button may be: an app that cuts them has them end where the notice does.
        val most = if (cuts) constraints.maxHeight else Constraints.Infinity
        val pic = marks.firstOrNull()?.measure(Constraints())
        val last = actions.singleOrNull()
        if (beside && last != null) {
            val start = if (pic == null) 0 else pic.width + space.md.roundToPx()
            val rest = constraints.maxWidth - start - space.md.roundToPx() - last.maxIntrinsicWidth(Constraints.Infinity)
            val word = lines.maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0
            if (keepsBeside || !constraints.hasBoundedWidth || rest >= word) {
                return@Layout actionAtEnd(pic, start, lines, last, constraints, most, space.md.roundToPx(), space.xxs.roundToPx())
            }
        }
        val least = (lines + actions).maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0
        val aside = if (pic == null) 0 else pic.width + space.md.roundToPx()
        val above = pic != null && aside + least > constraints.maxWidth
        val startX = if (above) 0 else aside
        val startY = if (above) pic.height + space.sm.roundToPx() else 0
        val room = Constraints(maxWidth = (constraints.maxWidth - startX).coerceAtLeast(0), maxHeight = most)
        val text = (lines + actions).map { it.measure(room) }
        val gap = space.xxs.roundToPx()
        val textHeight = text.sumOf { it.height } + gap * (text.size - 1).coerceAtLeast(0)
        val height = maxOf(startY + textHeight, pic?.height ?: 0)
        val width = startX + (text.maxOfOrNull { it.width } ?: 0)
        layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            pic?.placeRelative(0, 0)
            var y = startY
            text.forEach {
                it.placeRelative(startX, y)
                y += it.height + gap
            }
        }
    }
}

/** The [pic] and the [lines] with [action] beside them, `between` away, all in the middle of the height. Without an end to the width it is as wide as they are. */
private fun MeasureScope.actionAtEnd(
    pic: Placeable?,
    start: Int,
    lines: List<Measurable>,
    action: Measurable,
    constraints: Constraints,
    most: Int,
    between: Int,
    gap: Int,
): MeasureResult {
    // A layout that only asks how tall this gets is told the width it offers, so the button is offered no more than its own.
    val own = action.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(constraints.maxWidth)
    val button = action.measure(Constraints(maxWidth = own, maxHeight = most))
    val aside = start + between + button.width
    val room = if (constraints.hasBoundedWidth) (constraints.maxWidth - aside).coerceAtLeast(0) else Constraints.Infinity
    val text = lines.map { it.measure(Constraints(maxWidth = room, maxHeight = most)) }
    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth else aside + (text.maxOfOrNull { it.width } ?: 0)
    val textHeight = text.sumOf { it.height } + gap * (text.size - 1).coerceAtLeast(0)
    val tall = maxOf(textHeight, pic?.height ?: 0)
    val height = constraints.constrainHeight(maxOf(tall, button.height))
    return layout(wide, height) {
        val top = Alignment.CenterVertically.align(tall, height)
        pic?.placeRelative(0, top)
        var y = top
        text.forEach {
            it.placeRelative(start, y)
            y += it.height + gap
        }
        button.placeRelative(wide - button.width, Alignment.CenterVertically.align(button.height, height))
    }
}

/** The circle of the close button on a solid notice, over the notice's own colour. */
private const val CIRCLE_ON_SOLID = 0.12f

/** The `wide` ratio of an Image. */
private const val MEDIA_RATIO = 16f / 9f
