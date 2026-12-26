package dev.opencode.designsystem.components.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.feedback.StatusDot
import dev.opencode.designsystem.components.feedback.ink
import dev.opencode.designsystem.components.layout.LocalDSWashed
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSTopBarSize { regular, large }

enum class DSTopBarLeading { none, back, close, menu }

/**
 * The bar at the top of a screen. Pass [scrolled] while the content below is off its top: the rule shows and a large
 * title folds into the row. The fill reaches under the status bar.
 *
 * [leadingContent] replaces the button of [leading]. Always pass a [leadingLabel] with that button: it is what a screen
 * reader says for it. [actionsContent] replaces [actions], for something other than icon buttons. Without a [title] the
 * bar holds only its buttons; give the page a heading of its own. [status] is the state of what the page is about: its dot
 * stands before the title, which takes its colour and, in the row, a second line before it is cut short.
 */
@Composable
fun DSTopBar(
    title: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    status: DSStatusLabelTone? = null,
    size: DSTopBarSize = DSTopBarSize.regular,
    leading: DSTopBarLeading = DSTopBarLeading.none,
    onLeading: () -> Unit = {},
    leadingLabel: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    actions: List<DSBarAction> = emptyList(),
    actionsContent: (@Composable () -> Unit)? = null,
    scrolled: Boolean = false,
) {
    val style = DSTheme.component("topBar")
    val centered = style.option("titleAlign") == "center"
    val rule = style.stroke("rule")
    val large = size == DSTopBarSize.large && title != null
    val colors = DSTheme.colors
    val background =
        when {
            // The wash of the scaffold around shows through until the page scrolls.
            LocalDSWashed.current && !scrolled -> Color.Transparent
            style.option("fill") == "surface" -> colors.surface
            style.option("fill") == "transparent" -> Color.Transparent
            else -> colors.bg
        }
    val buttons = style.barButtonLook()
    val circled = buttons.circled
    val ruled = scrolled || style.flag("ruleAlways")
    val ruleColor by animateColorAsState(
        if (ruled) colors.border else colors.border.copy(alpha = 0f),
        DSTheme.motion.quickSpec(),
        label = "rule",
    )
    // A large title stands in for the one in the row until the content scrolls.
    val rowTitle by animateFloatAsState(if (large && !scrolled) 0f else 1f, DSTheme.motion.quickSpec(), label = "title")
    val glyph =
        when (leading) {
            DSTopBarLeading.none -> null
            DSTopBarLeading.back -> style.backGlyph()
            DSTopBarLeading.close -> DSGlyph.close
            DSTopBarLeading.menu -> DSGlyph.menu
        }

    DSContainer(
        DSFill(background, colors.text),
        dsShape(DSTheme.shape.none),
        modifier.fillMaxWidth().edgeRule(rule, top = false) {
            ruleColor
        },
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(vertical = DSTheme.space.xs)
                .padding(bottom = rule),
        ) {
            TopBarRow(
                centered = centered,
                minHeight = DSTheme.size.controlLg,
                leading = {
                    val hang = buttonHang(buttons)
                    when {
                        leadingContent != null ->
                            Box(
                                Modifier.padding(start = DSTheme.space.screen, end = DSTheme.space.xs),
                            ) { leadingContent() }
                        glyph != null ->
                            Box(Modifier.padding(start = hang, end = if (circled) DSTheme.space.sm else DSTheme.space.xs)) {
                                BarActionButton(DSBarAction(glyph, leadingLabel.orEmpty(), onClick = onLeading), buttons)
                            }
                        else -> Box(Modifier.padding(start = DSTheme.space.screen))
                    }
                },
                title = {
                    val hidden = if (large && !scrolled) Modifier.clearAndSetSemantics {} else Modifier
                    BarTitle(
                        title = title,
                        subtitle = subtitle,
                        status = status,
                        type = style.text("titleText"),
                        centered = centered,
                        // One nobody sees must not make the row taller.
                        maxLines = if (status == null || (large && !scrolled)) 1 else 2,
                        subtitleLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = rowTitle.coerceIn(0f, 1f) }.then(hidden),
                    )
                },
                actions = {
                    if (actionsContent != null) {
                        Box(Modifier.padding(start = DSTheme.space.sm, end = DSTheme.space.screen)) { actionsContent() }
                    } else if (actions.isEmpty()) {
                        Box(Modifier.padding(end = DSTheme.space.screen))
                    } else {
                        BarActions(actions, buttons, Modifier.padding(start = DSTheme.space.sm, end = buttonHang(buttons)))
                    }
                },
            )
            if (large) {
                val motion = DSTheme.motion
                AnimatedVisibility(
                    visible = !scrolled,
                    enter = expandVertically(motion.standardSpec()) + fadeIn(motion.standardSpec()),
                    exit = shrinkVertically(motion.standardSpec()) + fadeOut(motion.standardSpec()),
                ) {
                    BarTitle(
                        title = title,
                        subtitle = subtitle,
                        status = status,
                        type = style.text("largeTitleText"),
                        centered = centered,
                        maxLines = Int.MAX_VALUE,
                        subtitleLines = Int.MAX_VALUE,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DSTheme.space.screen)
                                .padding(top = DSTheme.space.xs, bottom = DSTheme.space.md),
                    )
                }
            }
        }
    }
}

internal fun DSComponentStyle.backGlyph(): DSGlyph = if (option("backGlyph") == "chevron") DSGlyph.chevronLeft else DSGlyph.arrowLeft

/** The outer padding that lines what an icon button shows, its glyph or its circle, up with the page edge. */
@Composable
private fun buttonHang(look: BarButtonLook): Dp {
    if (look.circled) return DSTheme.space.screen
    val aroundGlyph = (look.side - look.glyphSize) / 2
    return (DSTheme.space.screen - aroundGlyph).coerceAtLeast(0.dp)
}

@Composable
private fun BarTitle(
    title: String?,
    subtitle: String?,
    status: DSStatusLabelTone?,
    type: DSTypeRole,
    centered: Boolean,
    maxLines: Int,
    subtitleLines: Int,
    modifier: Modifier = Modifier,
) {
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(modifier, horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        title?.let {
            val heading = Modifier.semantics { heading() }
            if (status == null) {
                DSLabel(it, type, heading, maxLines = maxLines, align = align)
            } else {
                val ink = status.ink()
                Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                    if (DSTheme.component("statusLabel").option("marker") != "none") {
                        // In the middle of the first line.
                        Box(Modifier.height(type.lineHeight()), contentAlignment = Alignment.Center) { StatusDot(status, ink) }
                    }
                    DSLabel(it, type, heading, color = ink, maxLines = maxLines, align = align)
                }
            }
        }
        subtitle?.let { DSLabel(it, DSTheme.type.caption, color = DSTheme.colors.textMuted, maxLines = subtitleLines, align = align) }
    }
}

/** Sides at their natural width and the title between them: at the start, or in the middle of the bar where it fits. */
@Composable
private fun TopBarRow(
    centered: Boolean,
    minHeight: Dp,
    leading: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    Layout(contents = listOf(leading, title, actions)) { (leadingPart, titlePart, actionsPart), constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val start = leadingPart.first().measure(loose)
        val end = actionsPart.first().measure(loose)
        val sides = start.width + end.width
        val room = if (constraints.hasBoundedWidth) (constraints.maxWidth - sides).coerceAtLeast(0) else Constraints.Infinity
        val middle = titlePart.first().measure(Constraints(maxWidth = room))
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else sides + middle.width
        val height = maxOf(minHeight.roundToPx(), start.height, middle.height, end.height)
        layout(width, height) {
            start.placeRelative(0, (height - start.height) / 2)
            end.placeRelative(width - end.width, (height - end.height) / 2)
            val last = (width - end.width - middle.width).coerceAtLeast(start.width)
            val x = if (centered) ((width - middle.width) / 2).coerceIn(start.width, last) else start.width
            middle.placeRelative(x, (height - middle.height) / 2)
        }
    }
}
