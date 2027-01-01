package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.SizedLink
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.overflow
import dev.opencode.designsystem.draw.readable
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.tightLines
import dev.opencode.designsystem.spec.DSCut
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSectionHeaderAction { none, link }

/** `quiet` is for a name such as that of a folder: small, and in its own case. */
enum class DSSectionHeaderEmphasis { default, quiet }

/** `none` is for a header whose place has the margin already. */
enum class DSSectionHeaderInset { page, none }

/**
 * The title above a section. With the `link` [action] it ends in [actionContent], which calls [onAction]. A [value] stands after the
 * title, for what the section shows now, and a [pressable] title calls [onPress], which changes that. [detail] is a short text at the
 * end, such as a count. With [maxLines] the title and the value are cut, one line where [titleCut] says. A screen reader hears
 * [accessibilityLabel] in the place of the title, the [value] and the [detail].
 */
@Composable
fun DSSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: DSSectionHeaderAction = DSSectionHeaderAction.none,
    actionContent: String? = null,
    onAction: () -> Unit = {},
    emphasis: DSSectionHeaderEmphasis = DSSectionHeaderEmphasis.default,
    inset: DSSectionHeaderInset = DSSectionHeaderInset.page,
    value: String? = null,
    pressable: Boolean = false,
    onPress: () -> Unit = {},
    detail: String? = null,
    maxLines: Int = Int.MAX_VALUE,
    titleCut: DSCut = DSCut.end,
    accessibilityLabel: String? = null,
    /** Whether a screen reader hears the title as a heading. */
    titleIsHeading: Boolean = true,
    /** Whether [accessibilityLabel] stands for the title and the [value] alone, and the [detail] is heard after it. */
    detailIsHeard: Boolean = false,
) {
    val style = DSTheme.component("sectionHeader")
    val rule = style.option("rule")
    val linked = action == DSSectionHeaderAction.link && actionContent != null
    val band = style.option("band") == "sunken"
    // The words of a band stay where they are without it.
    val margin = if (band) LocalDSToEdge.current else 0.dp
    val ground = dsFill(if (band) "sunken" else "ghost").asGround()
    // With nothing to press all of the row is one thing to hear.
    val whole = accessibilityLabel.takeIf { !linked && !pressable && !detailIsHeard }
    val heard =
        if (whole == null) {
            Modifier
        } else {
            Modifier.clearAndSetSemantics {
                if (titleIsHeading) heading()
                contentDescription = whole
            }
        }
    Column(modifier.fillMaxWidth().outset(start = margin, end = margin).background(ground.background).then(heard)) {
        if (rule == "above") Rule()
        val room =
            Modifier
                .dsNaturalWidth()
                .fillMaxWidth()
                .padding(horizontal = margin + if (inset == DSSectionHeaderInset.none) 0.dp else style.space("padX"))
                .padding(
                    top = style.sizeBetween("padTop") ?: if (rule == "above" || band) DSTheme.space.sm else DSTheme.space.xs,
                    bottom = if (rule == "below" || band) DSTheme.space.sm else DSTheme.space.xs,
                )
        val head: @Composable () -> Unit = {
            Title(style, title, emphasis, value, onPress.takeIf { pressable }, maxLines, titleCut, accessibilityLabel, titleIsHeading)
        }
        val gap = style.space("gap")
        val silent = accessibilityLabel != null && !detailIsHeard
        if (maxLines == Int.MAX_VALUE) {
            TitleRow(
                modifier = room,
                leastBesideButton = { 0.dp },
                besideGap = gap,
                end = {
                    if (detail != null && linked) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                            Detail(style, detail, silent)
                            Action(style, actionContent.orEmpty(), onAction)
                        }
                    } else {
                        detail?.let { Detail(style, it, silent) }
                        if (linked) Action(style, actionContent.orEmpty(), onAction)
                    }
                },
                text = head,
            )
        } else {
            // A title that is cut takes what is left, and nothing gives way to it.
            Row(room, Arrangement.spacedBy(gap), Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { head() }
                detail?.let { Detail(style, it, silent) }
                if (linked) Action(style, actionContent.orEmpty(), onAction)
            }
        }
        if (rule == "below") Rule()
    }
}

@Composable
private fun Title(
    style: DSComponentStyle,
    title: String,
    emphasis: DSSectionHeaderEmphasis,
    value: String?,
    onPress: (() -> Unit)?,
    maxLines: Int,
    cut: DSCut,
    heardAs: String?,
    isHeading: Boolean,
) {
    val colors = DSTheme.colors
    val type = style.titleText(emphasis)
    val color =
        when (style.option("color")) {
            "accent" -> colors.accentText
            "text" -> colors.text
            "textSubtle" -> colors.textSubtle
            else -> colors.textMuted
        }
    val asHeading =
        Modifier.semantics {
            if (isHeading) heading()
            heardAs?.let { contentDescription = it }
        }
    val words: @Composable (Modifier) -> Unit = { modifier ->
        if (value == null) {
            DSLabel(title, type, modifier, color, maxLines = maxLines, cut = cut, direction = ownDirection(maxLines))
        } else {
            val both = titleWithValue(type.cased(title), value, inkOnGlass(colors.accentText, DSMark.word))
            TitleAndValue(both, type, modifier, color, maxLines, cut)
        }
    }
    if (onPress == null) {
        words(asHeading)
    } else {
        // The press covers the words and not the row.
        val place = Modifier.wrapContentWidth(Alignment.Start).then(asHeading)
        val shape = dsShape(style.sizeBetween("ringRadius") ?: DSTheme.shape.sm)
        val press = rememberDSPress(move = style.move("press", DSTheme.motion.quickSpec()))
        DSPressable(onPress, DSFill(Color.Transparent, color), shape, place, press = press) { words(Modifier) }
    }
}

/**
 * The direction of the layout for words that are cut, which so are drawn as they are; otherwise the label's own, which keeps a number
 * with its unit.
 */
@Composable
private fun ownDirection(maxLines: Int): TextDirection =
    if (maxLines == Int.MAX_VALUE) TextDirection.Unspecified else directionOfLayout()

@Composable
private fun TitleAndValue(
    words: AnnotatedString,
    type: DSTypeRole,
    modifier: Modifier,
    color: Color,
    maxLines: Int,
    cut: DSCut,
) = BasicText(
    text = words,
    modifier = modifier.readable(words.text, type.text).tightLines(type.text),
    style = type.text.copy(color = inkOnGlass(color, DSMark.word)),
    maxLines = maxLines,
    overflow = cut.overflow(maxLines),
)

/** The [title] as it is drawn, and the [value] behind a middle dot in its own case and in [ink]. */
internal fun titleWithValue(
    title: String,
    value: String,
    ink: Color,
): AnnotatedString =
    buildAnnotatedString {
        append(title)
        append(BETWEEN)
        withStyle(SpanStyle(color = ink)) { append(value) }
    }

/** The words of the title. */
internal fun DSComponentStyle.titleText(emphasis: DSSectionHeaderEmphasis): DSTypeRole {
    if (emphasis == DSSectionHeaderEmphasis.quiet) return text("quietText").let { DSTypeRole(it.text, it.family, uppercase = false) }
    val type = textBetween("words") ?: text("text")
    val tracking = sizeBetween("tracking") ?: return type
    return DSTypeRole(type.text.copy(letterSpacing = tracking.value.sp), type.family, type.uppercase, type.isTitle)
}

@Composable
private fun Detail(
    style: DSComponentStyle,
    detail: String,
    /** Whether a screen reader has heard it with the title. */
    silent: Boolean,
) = DSLabel(
    text = detail,
    type = style.text("quietText").tabular(),
    modifier = if (silent) Modifier.clearAndSetSemantics {} else Modifier,
    color = style.color("detailColor"),
    maxLines = 1,
    clips = true,
    direction = ownDirection(1),
)

@Composable
private fun Action(
    style: DSComponentStyle,
    label: String,
    onClick: () -> Unit,
) = if (style.option("actionText") == "quiet") {
    SizedLink(label, onClick, style.text("quietText").weighted("medium"))
} else {
    DSLink(label, onClick)
}

/** A line in Divider's stroke and colour. */
@Composable
private fun Rule() {
    val divider = DSTheme.component("divider")
    Spacer(Modifier.fillMaxWidth().height(divider.stroke("stroke")).background(divider.color("color")))
}

/** Between the title and the value. */
private const val BETWEEN = " \u00b7 "
