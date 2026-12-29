package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

// What the shop screens share.

@Composable
internal fun ShopTabs(selected: Int) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Today"),
            DSTabBarItem(DSGlyph.search, "Look"),
            DSTabBarItem(DSGlyph.heart, "Kept", badge = 14),
            DSTabBarItem(DSGlyph.bag, "Bag"),
            DSTabBarItem(DSGlyph.user, "You"),
        )
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected), labels = DSTabBarLabels.none)
}

/** A bare button of the regular size. */
@Composable
internal fun BareButton(
    glyph: DSGlyph,
    label: String,
    onClick: () -> Unit = tapNotice(label),
) = DSIconButton(glyph, label, onClick, emphasis = DSIconButtonEmphasis.tertiary)

@Composable
internal fun Heart(
    name: String,
    kept: Boolean,
) {
    val label = if (kept) "Forget $name" else "Keep $name"
    DSIconButton(
        glyph = DSGlyph.heart,
        accessibilityLabel = label,
        onClick = tapNotice(label),
        emphasis = DSIconButtonEmphasis.secondary,
        size = DSIconButtonSize.compact,
        glyphFill = if (kept) DSIconFill.solid else DSIconFill.outline,
        look = DSIconButtonLook.onPicture,
    )
}

/** A garment shown whole, on the ground of an Image. That one keeps its own ratio; this fills the place that [modifier] gives it. */
@Composable
internal fun Garment(
    ware: Ware,
    modifier: Modifier = Modifier,
    corner: Dp = DSTheme.shape.sm,
    ground: Color = DSTheme.colors.surfaceSunken,
    cut: Boolean = false,
) = Drawn(ware.art, ware.name, modifier.clip(RoundedCornerShape(corner)).background(ground), cut)

/** A price that no longer holds. */
@Composable
internal fun Was(
    price: String,
    role: DSTextRole = DSTextRole.overline,
) {
    val ink = DSTheme.colors.textMuted
    val line = DSTheme.stroke.hairline
    val across =
        Modifier.drawWithContent {
            drawContent()
            val middle = size.height * STRUCK_AT
            drawLine(ink, Offset(0f, middle), Offset(size.width, middle), line.toPx())
        }
    DSText(price, across, role = role, tone = DSTextTone.muted)
}

/** The middle of the figures, as a part of the height of their line. */
private const val STRUCK_AT = 0.52f

/** Small things in a line that goes on below when it is full. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Flowing(
    gap: Dp = DSTheme.space.xs,
    content: @Composable () -> Unit,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(gap),
    verticalArrangement = Arrangement.spacedBy(gap),
    itemVerticalAlignment = Alignment.CenterVertically,
) { content() }

internal enum class MosaicKind(
    val firstShare: Float,
    val columns: Int,
    val rows: Int,
    val ratio: Float,
) {
    /** What was kept: one large picture and four small ones. */
    Kept(firstShare = 2.3f, columns = 2, rows = 2, ratio = 5f / 3),

    /** A bundle: one large picture and three small ones. */
    Bundle(firstShare = 4f, columns = 1, rows = 3, ratio = 9f / 10),
}

/** One large picture beside a few small ones. */
@Composable
internal fun Mosaic(
    wares: List<Ware>,
    kind: MosaicKind,
) {
    val gap = DSTheme.space.xs
    val pictures: @Composable () -> Unit = {
        wares.forEach { ware ->
            val ground = if (kind == MosaicKind.Bundle) DSTheme.colors.bg else DSTheme.colors.surfaceSunken
            Garment(ware, corner = DSTheme.shape.xs, ground = ground, cut = kind == MosaicKind.Kept)
        }
    }
    Layout(pictures, Modifier.fillMaxWidth()) { parts, constraints ->
        // A Grid asks how high it would be without saying how wide it is.
        if (!constraints.hasBoundedWidth) return@Layout layout(0, 0) {}
        val space = gap.roundToPx()
        val width = constraints.maxWidth
        val height = (width / kind.ratio).roundToInt()
        val small = ((width - space * kind.columns) / (kind.firstShare + kind.columns)).toInt()
        val large = width - (small + space) * kind.columns
        val low = (height - space * (kind.rows - 1)) / kind.rows
        val first = parts.first().measure(Constraints.fixed(large, height))
        val others = parts.drop(1).map { it.measure(Constraints.fixed(small, low)) }
        layout(width, height) {
            first.placeRelative(0, 0)
            others.forEachIndexed { index, it ->
                it.placeRelative(large + space + index % kind.columns * (small + space), index / kind.columns * (low + space))
            }
        }
    }
}
