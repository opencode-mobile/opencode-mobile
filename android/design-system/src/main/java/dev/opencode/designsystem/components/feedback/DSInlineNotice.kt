package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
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
import dev.opencode.designsystem.draw.LocalDSOnSolid
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSInlineNoticeTone { info, success, warning, danger, neutral }

enum class DSInlineNoticeAction { none, link, button, dismiss }

enum class DSInlineNoticeEmphasis { soft, solid }

/**
 * A message inside the page about the content near it. [actionLabel] is the text of the link or button, or what a screen
 * reader says for the dismiss button. The caller removes the notice when [onAction] reports a dismissal.
 *
 * With [dismissible] the notice has the close button beside any other [action]: [dismissLabel] is what a screen reader says
 * for it, and [onDismiss] reports it. [media] is a picture in place of the icon. A `solid` [emphasis] fills the notice
 * with the tone's own colour.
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
) {
    val style = DSTheme.component("inlineNotice")
    val space = DSTheme.space
    val type = DSTheme.type
    val messageTone = DSTone.of(tone.name)
    val solid = emphasis == DSInlineNoticeEmphasis.solid
    val fill = style.noticeFill(messageTone, solid)
    val ink = if (solid) fill.content else DSTheme.colors.tone(messageTone).ink
    val accent = style.option("accent")
    val closes = dismissible || action == DSInlineNoticeAction.dismiss
    val closeLabel = if (dismissible) dismissLabel else actionLabel
    val inStack = LocalDSDismissFocus.current
    val focus = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    val onClose = {
        // The focus goes on to what comes next before the button goes. A stack hands it to its next notice.
        if (closes && hasFocus && inStack?.handsOn != true) focus.moveFocus(FocusDirection.Next)
        if (dismissible) onDismiss() else onAction()
    }
    val closeSide = DSTheme.component("iconButton").size("sizeCompact")
    val barWidth = DSTheme.stroke.thick * 2
    val barred = accent == "bar"
    val bar =
        if (barred) {
            Modifier.drawBehind {
                val width = barWidth.toPx()
                val edge = fill.borderWidth.toPx()
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width - edge else edge
                drawRect(ink, Offset(left, 0f), Size(width, size.height))
            }
        } else {
            Modifier
        }

    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            modifier.fillMaxWidth().semantics {
                announce(messageTone)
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
                            start = space.lg + if (barred) barWidth + fill.borderWidth else space.none,
                            end = if (closes) space.lg + closeSide - space.sm + space.md else space.lg,
                        ).padding(vertical = space.md),
                mark = { NoticeMark(media, (glyph ?: messageTone.messageGlyph()).takeIf { accent == "icon" }, ink) },
                words = {
                    title?.let { DSLabel(it, type.bodyStrong) }
                    body?.let { DSLabel(it, type.caption, color = if (solid) fill.content else DSTheme.colors.text) }
                },
                action = {
                    when (action) {
                        DSInlineNoticeAction.link -> Box(Modifier.padding(top = space.xs)) { DSLink(actionLabel, onAction) }
                        DSInlineNoticeAction.button ->
                            Box(Modifier.padding(top = space.sm - space.xxs)) {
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
                            .then(inStack?.let { Modifier.focusRequester(it.close) } ?: Modifier)
                            .onFocusChanged { hasFocus = it.hasFocus }
                            .padding(
                                top = if (circled) space.sm else space.md - space.sm,
                                end = if (circled) space.sm else space.lg - space.sm,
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
    return dsFill(word, if (word == "surface") DSTone.neutral else tone, stroke("stroke"))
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

@Composable
private fun NoticeMark(
    media: Painter?,
    glyph: DSGlyph?,
    ink: Color,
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
        // The icon sits on the first line of the title.
        Box(Modifier.heightIn(min = DSTheme.type.bodyStrong.lineHeight()), contentAlignment = Alignment.Center) {
            DSGlyphMark(glyph, DSTheme.size.iconMd, color = ink)
        }
    }
}

/**
 * The [mark] with the text beside it, or above the text when the longest word of the [action] would not fit beside it. The
 * parent's end padding already leaves the close button's room.
 */
@Composable
private fun NoticeLayout(
    modifier: Modifier,
    mark: @Composable () -> Unit,
    words: @Composable () -> Unit,
    action: @Composable () -> Unit,
) {
    val space = DSTheme.space
    Layout(contents = listOf(mark, words, action), modifier = modifier) { (marks, lines, actions), constraints ->
        val pic = marks.firstOrNull()?.measure(Constraints())
        val least = actions.firstOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0
        val aside = if (pic == null) 0 else pic.width + space.md.roundToPx()
        val above = pic != null && aside + least > constraints.maxWidth
        val startX = if (above) 0 else aside
        val startY = if (above && pic != null) pic.height + space.sm.roundToPx() else 0
        val room = Constraints(maxWidth = (constraints.maxWidth - startX).coerceAtLeast(0))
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

/** The circle of the close button on a solid notice, over the notice's own colour. */
private const val CIRCLE_ON_SOLID = 0.12f

/** The `wide` ratio of an Image. */
private const val MEDIA_RATIO = 16f / 9f
