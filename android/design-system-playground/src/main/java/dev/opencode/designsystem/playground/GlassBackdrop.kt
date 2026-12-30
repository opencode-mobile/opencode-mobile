package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.theme.DSTheme

/** The components that have nothing behind them on a stage. The others that can be glass are drawn over a sample page. */
private val alone = setOf("tabBar", "toolbar", "miniPlayer", "floatingDock", "fab", "snackbar")

/** The component whose specimens are drawn here, for [Specimen] to put a backdrop behind. */
private val LocalShown = compositionLocalOf<String?> { null }

/** Says that the specimens in [content] show [component]. */
@Composable
internal fun Shows(
    component: String?,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalShown provides component, content = content)

/** [content] with something behind it to see through [component] where the style draws that as glass, or would without more contrast. */
@Composable
internal fun OnBackdrop(
    component: String? = LocalShown.current,
    content: @Composable () -> Unit,
) {
    if (component !in alone || !DSTheme.component(component.orEmpty()).asksForGlass("material")) {
        content()
        return
    }
    Box(Modifier.glassBackdrop().padding(REACH)) { content() }
}

/** The backdrop by itself, as the page behind a glass overlay. */
@Composable
internal fun BackdropPage() = Spacer(Modifier.fillMaxSize().glassBackdrop())

/** Bars like lines of text and a disc near each end, in the style's own colours. */
@Composable
private fun Modifier.glassBackdrop(): Modifier {
    val colors = DSTheme.colors
    val thick = DSTheme.space.sm
    val gap = DSTheme.space.md
    val side = DSTheme.space.lg
    val disc = DSTheme.size.controlLg
    return clipToBounds().drawBehind {
        val rtl = layoutDirection == LayoutDirection.Rtl
        val step = (thick + gap).toPx()
        repeat((size.height / step).toInt() + 1) { line ->
            val wide = size.width * SHARES[line % SHARES.size]
            drawRect(colors.textSubtle, Offset(if (rtl) size.width - wide else 0f, line * step), Size(wide, thick.toPx()))
        }
        val radius = disc.toPx() / 2
        val inset = side.toPx() + radius
        val ends = listOf(inset, size.width - inset).let { if (rtl) it.reversed() else it }
        listOf(colors.accent, colors.warning).zip(ends).forEach { (color, x) -> drawCircle(color, radius, Offset(x, size.height / 2)) }
    }
}

/** How far the backdrop reaches past what lies on it. */
private val REACH = 24.dp
private val SHARES = listOf(1f, 0.8f, 0.6f)
