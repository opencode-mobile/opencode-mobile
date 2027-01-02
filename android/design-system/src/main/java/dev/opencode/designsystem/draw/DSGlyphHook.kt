package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.spec.DSGlyph

/**
 * For an app that has its own pictures of the library's glyphs: they are drawn in place of the library's lines, whose edges are
 * softened a little differently. The picture takes the library's colour, and turns round by itself from right to left.
 */
fun interface DSGlyphHook {
    /** Null for a glyph the app has no picture of, which the library then draws. */
    @Composable
    fun picture(
        glyph: DSGlyph,
        size: Dp,
    ): Painter?
}

/** Read by every glyph that is not solid. */
val LocalDSGlyphHook = staticCompositionLocalOf<DSGlyphHook?> { null }
