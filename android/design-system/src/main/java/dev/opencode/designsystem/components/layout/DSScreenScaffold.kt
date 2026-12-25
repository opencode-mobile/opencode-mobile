package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

/** The background of the scaffold around, which a Bottom Fade fades to. Null outside a scaffold. */
internal val LocalDSScreenColor = staticCompositionLocalOf<Color?> { null }

/**
 * A screen's frame. The bars run edge to edge and bring their own padding; the content gets the page margin. System
 * bars, cutouts and the keyboard are kept clear, which needs an edge-to-edge window.
 *
 * The content scrolls. Set [scrolls] to false for content that scrolls by itself, such as a lazy list; it then gets the
 * space between the bars, with side margins only.
 */
@Composable
fun DSScreenScaffold(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    floating: (@Composable () -> Unit)? = null,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("screenScaffold")
    val color = style.color("fill")
    val padX = style.space("padX")
    val space = DSTheme.space
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    CompositionLocalProvider(
        LocalDSScreenColor provides color,
        LocalDSContentColor provides DSTheme.colors.text,
    ) {
        Column(
            modifier
                .fillMaxSize()
                .background(color)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            topBar?.let { Box(Modifier.fillMaxWidth().windowInsetsPadding(top)) { it() } }
            // Without a bottom bar the content runs under the navigation bar, but never under the keyboard.
            Box(Modifier.weight(1f).fillMaxWidth().then(if (bottomBar == null) Modifier.imePadding() else Modifier)) {
                val clear =
                    Modifier
                        .then(if (topBar == null) Modifier.windowInsetsPadding(top) else Modifier)
                        .then(if (bottomBar == null) Modifier.windowInsetsPadding(bottom) else Modifier)
                val margins =
                    if (scrolls) {
                        Modifier.verticalScroll(rememberScrollState()).then(clear).padding(
                            start = padX,
                            end = padX,
                            top = space.md,
                            // The last item can scroll clear of a floating control.
                            bottom = if (floating == null) space.xl else DSTheme.size.controlLg + space.xxl,
                        )
                    } else {
                        clear.padding(horizontal = padX)
                    }
                Column(Modifier.fillMaxSize().then(margins), content = content)
                floating?.let {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .then(if (bottomBar == null) Modifier.windowInsetsPadding(bottom) else Modifier)
                            .padding(end = padX, bottom = space.lg),
                    ) { it() }
                }
            }
            bottomBar?.let { Box(Modifier.fillMaxWidth().windowInsetsPadding(bottom)) { it() } }
        }
    }
}
