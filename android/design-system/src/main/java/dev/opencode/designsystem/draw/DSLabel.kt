package dev.opencode.designsystem.draw

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.LocalDSContentColor
import java.util.Locale

/** Text inside a component: the role's font and case, by default in the container's content colour. */
@Composable
internal fun DSLabel(
    text: String,
    type: DSTypeRole,
    modifier: Modifier = Modifier,
    color: Color = LocalDSContentColor.current,
    underline: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified,
) {
    BasicText(
        text = type.cased(text),
        modifier = modifier,
        style =
            type.text.merge(
                TextStyle(
                    color = color,
                    textAlign = align,
                    textDecoration = if (underline) TextDecoration.Underline else null,
                ),
            ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * For a row whose label has a weight so it can shorten: in a scrolling parent, which offers endless width, the row
 * takes its natural width instead. Without it the label would get no width at all there.
 */
internal fun Modifier.dsNaturalWidth(): Modifier =
    layout { measurable, constraints ->
        val bounded =
            if (constraints.hasBoundedWidth) {
                constraints
            } else {
                constraints.copy(maxWidth = maxOf(constraints.minWidth, measurable.maxIntrinsicWidth(constraints.maxHeight)))
            }
        val row = measurable.measure(bounded)
        layout(row.width, row.height) { row.place(0, 0) }
    }

/** [text] as the role draws it: upper case in the current locale when the role says so. */
@Composable
internal fun DSTypeRole.cased(text: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return cased(text, locale)
}

internal fun DSTypeRole.cased(
    text: String,
    locale: Locale,
): String = if (uppercase) text.uppercase(locale) else text

/** The height of one line, which grows with the system text size. */
@Composable
internal fun DSTypeRole.lineHeight(): Dp = with(LocalDensity.current) { text.lineHeight.toDp() }
