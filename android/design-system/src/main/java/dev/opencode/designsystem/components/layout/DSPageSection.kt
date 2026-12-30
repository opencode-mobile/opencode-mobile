package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.LocalDSRowGround
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSPageSectionLook
import dev.opencode.designsystem.theme.DSTheme

enum class DSPageSectionGround { sunken, surface, subtle, raised }

/** How far a part that stands directly on a page can reach out to its edges. 0 in a Card or on anything else with an edge of its own. */
internal val LocalDSToEdge = staticCompositionLocalOf { 0.dp }

/**
 * A part of a page on a [ground] of its own, which reaches both edges of the screen while [content] stays on the page's text edge.
 * [header] is a `DSSectionHeader`. It stands directly on the page of a `DSScreenScaffold`, not in a Card or a sheet.
 */
@Composable
fun DSPageSection(
    modifier: Modifier = Modifier,
    ground: DSPageSectionGround = DSPageSectionGround.sunken,
    header: (@Composable () -> Unit)? = null,
    look: DSPageSectionLook? = null,
    content: @Composable () -> Unit,
) {
    val style = DSTheme.component("pageSection", look)
    val colors = DSTheme.colors
    val margin = pageMargin()
    val background =
        when (ground) {
            DSPageSectionGround.sunken -> colors.surfaceSunken
            DSPageSectionGround.surface -> colors.surface
            DSPageSectionGround.subtle -> colors.bgSubtle
            DSPageSectionGround.raised -> colors.surfaceRaised
        }
    val fill = DSFill(background, colors.text).asGround()
    val line = style.stroke("stroke")
    val border = colors.border
    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            modifier.fillMaxWidth().outset(start = margin, end = margin).semantics { isTraversalGroup = header != null },
        // For the lines, which follow the corners.
        clipContent = line > 0.dp,
    ) {
        Box(
            Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                val thick = line.toPx()
                if (thick > 0f) {
                    drawRect(border, size = Size(size.width, thick))
                    drawRect(border, topLeft = Offset(0f, size.height - thick), size = Size(size.width, thick))
                }
            },
        ) {
            CompositionLocalProvider(LocalDSToEdge provides margin, LocalDSRowGround provides fill.background) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = margin, vertical = style.space("padY")),
                    Arrangement.spacedBy(DSTheme.space.sm),
                ) {
                    header?.invoke()
                    content()
                }
            }
        }
    }
}

/** The margin of the page here: the one that the scaffold or the sheet around has, or the style's own. */
@Composable
internal fun pageMargin(): Dp = LocalDSPageMargin.current ?: DSTheme.component("screenScaffold").space("padX")
