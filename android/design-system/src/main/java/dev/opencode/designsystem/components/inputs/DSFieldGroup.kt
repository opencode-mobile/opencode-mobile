package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

/** `marks` joins the rows by a line with a round mark for each, as the stops of a trip. */
enum class DSFieldGroupRail { none, marks }

/**
 * One row of a [DSFieldGroup]. The [content] is a `DSTextInput`, or a `DSSelect` of the `field` shape, with an `accessibilityLabel` of its
 * own. An [error] stands in words under the box and is read with this field.
 */
@Immutable
class DSGroupField(
    val error: String? = null,
    val content: @Composable () -> Unit,
)

/**
 * Two or more [fields] that are filled in together, joined in one box: from and to, a first and a last day. The box has the ground, the
 * corners and the line, and one line goes round all of it while any of them is in use. [accessibilityLabel] names the group and is not
 * needed inside a `DSFormField`.
 */
@Composable
fun DSFieldGroup(
    fields: List<DSGroupField>,
    modifier: Modifier = Modifier,
    rail: DSFieldGroupRail = DSFieldGroupRail.none,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("fieldGroup")
    val look = style.inputLook(fills = true).joined()
    val form = LocalFormField.current
    val outset = style.space("outset")
    val uses = remember { mutableMapOf<Int, FieldUse>() }
    val shown = fields.indices.map { index -> uses.getOrPut(index) { FieldUse() } }
    val wrong = form?.error != null || fields.any { it.error != null } || shown.any { it.isWrong }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .outset(outset, outset)
                .inputLabel(accessibilityLabel)
                .semantics { isTraversalGroup = true }
                .dsDisabled(!enabled),
        verticalArrangement = Arrangement.spacedBy(DSTheme.component("formField").space("gap")),
    ) {
        Column(Modifier.fillMaxWidth().fieldFrame(look, focused = shown.any { it.isInUse }, isError = wrong)) {
            fields.forEachIndexed { index, field ->
                key(index) {
                    val place = RowPlace(isFirst = index == 0, isLast = index == fields.lastIndex, hasRail = rail == DSFieldGroupRail.marks)
                    val info = FormFieldInfo(null, field.error ?: form?.error, enabled && form?.enabled != false)
                    CompositionLocalProvider(
                        LocalFieldRow provides FieldRow(style, look, place, shown[index]),
                        LocalFormField provides info,
                    ) {
                        Box(Modifier.fillMaxWidth().rowMarks(style, look, place)) { field.content() }
                    }
                }
            }
        }
        fields.forEach { field -> field.error?.let { FieldNote(it, isError = true, Modifier.padding(horizontal = outset)) } }
    }
}

/** Where a row stands in its group. */
@Immutable
internal data class RowPlace(
    val isFirst: Boolean,
    val isLast: Boolean,
    val hasRail: Boolean,
)

/** What the box has to know of the field in a row, which the field tells it. */
@Stable
internal class FieldUse {
    var isInUse by mutableStateOf(false)
    var isWrong by mutableStateOf(false)
}

/** What a Field Group tells the field in a row: it has the [style] and the [look] of the group, and no frame of its own. */
@Immutable
internal class FieldRow(
    val style: DSComponentStyle,
    val look: FieldLook,
    val place: RowPlace,
    val use: FieldUse,
)

/** Null for a field that stands by itself. */
internal val LocalFieldRow = staticCompositionLocalOf<FieldRow?> { null }

/** Tells the box whether the field [isInUse], as one with the caret or an open menu is, and whether something [isWrong] with it. */
@Composable
internal fun FieldRow.Tells(
    isInUse: Boolean,
    isWrong: Boolean,
) {
    SideEffect {
        use.isInUse = isInUse
        use.isWrong = isWrong
    }
    DisposableEffect(use) {
        onDispose {
            use.isInUse = false
            use.isWrong = false
        }
    }
}

/** A box is as round as one of its rows can be. Without a ground its text starts at its edge. */
internal fun FieldLook.joined(): FieldLook =
    FieldLook(field, minOf(radius, height / 2), stroke, focusStroke, height, if (underlined) 0.dp else padX, fill, focusColor)

/** In place of the frame a field has by itself: the overlay of a [press], and the keyboard's [ring] inside for one without a caret. */
@Composable
internal fun Modifier.rowFrame(
    row: FieldRow,
    ring: Boolean,
    press: DSPress? = null,
): Modifier {
    val tint = DSTheme.colors.text
    val overlay = DSTheme.state.overlayOpacity(DSTheme.elevation.none)
    val shape = row.place.shape(row.look.radius)
    return drawBehind {
        val pressed = overlay * (press?.fraction ?: 0f)
        if (pressed <= 0f) return@drawBehind
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, tint, alpha = pressed)
    }.dsInsetFocusRing(ring, row.place.shape(row.look.radius, inner = DSTheme.shape.xs))
}

/** The corners of the box that a row's field reaches, and [inner] ones where it reaches none. */
internal fun RowPlace.shape(
    radius: Dp,
    inner: Dp = 0.dp,
): Shape {
    val none = CornerSize(inner)
    val round = CornerSize(radius)
    return RoundedCornerShape(
        topStart = if (isFirst && !hasRail) round else none,
        topEnd = if (isFirst) round else none,
        bottomEnd = if (isLast) round else none,
        bottomStart = if (isLast && !hasRail) round else none,
    )
}

/** From the start of the box to a row's field: the rail's mark on the padding. A field without padding of its own stands `sm` from it. */
@Composable
internal fun RowPlace.fieldStart(padX: Dp): Dp {
    if (!hasRail) return 0.dp
    return padX + DSTheme.size.iconSm + if (padX > 0.dp) 0.dp else DSTheme.space.sm
}

/** Where the line over a row starts and ends, from the edges of the box, or null for none. */
internal fun dividerInsets(
    divider: String,
    place: RowPlace,
    fieldStart: Dp,
    padX: Dp,
): Pair<Dp, Dp>? =
    when {
        place.isFirst || divider == "none" -> null
        divider == "full" -> 0.dp to 0.dp
        else -> fieldStart + padX to padX
    }

/** The colour of the first mark of the rail. */
@Composable
internal fun DSComponentStyle.startMark(): Color = if (option("startMark") == "accent") DSTheme.colors.accentText else DSTheme.colors.text

/** The line over a row and its part of the rail, which are drawings, and the room for the mark. */
@Composable
private fun Modifier.rowMarks(
    style: DSComponentStyle,
    look: FieldLook,
    place: RowPlace,
): Modifier {
    val start = place.fieldStart(look.padX)
    val insets = dividerInsets(style.option("divider"), place, start, look.padX)
    val hairline = DSTheme.stroke.hairline
    val thin = DSTheme.stroke.thin
    val side = DSTheme.size.iconSm
    val border = DSTheme.colors.border
    val line = DSTheme.colors.text
    val mark = if (place.isFirst) style.startMark() else line
    return drawBehind {
        fun across(x: Float) = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
        insets?.let { (from, to) ->
            val y = hairline.toPx() / 2
            drawLine(border, Offset(across(from.toPx()), y), Offset(across(size.width - to.toPx()), y), hairline.toPx())
        }
        if (!place.hasRail) return@drawBehind
        val centre = Offset(across((look.padX + side / 2).toPx()), size.height / 2)
        val half = side.toPx() / 2
        val ring = side.toPx() * MARK_LINE
        if (!place.isFirst) drawLine(line, Offset(centre.x, 0f), Offset(centre.x, centre.y - half), thin.toPx())
        if (!place.isLast) drawLine(line, Offset(centre.x, centre.y + half), Offset(centre.x, size.height), thin.toPx())
        drawCircle(mark, half - ring / 2, centre, style = Stroke(ring))
    }.padding(start = start)
}

/** How thick the ring of a mark is, as a share of its width. */
private const val MARK_LINE = 0.34f
