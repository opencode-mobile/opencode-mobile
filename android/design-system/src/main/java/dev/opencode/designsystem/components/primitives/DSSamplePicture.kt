package dev.opencode.designsystem.components.primitives

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser

/**
 * The spec's invented pictures, which need no file and no network: three drawings in two colourings each, the even ones
 * mirrored. Give one to a `DSImage` or a `DSAvatar`, and its [sky] to a Screen Scaffold's `wash`.
 */
class DSSamplePicture private constructor(
    val number: Int,
    val sky: Color,
    private val light: Color,
    private val far: Color,
    private val near: Color,
) : Painter() {
    /** The name the spec gives it, such as `sample:1`. */
    val source: String = PREFIX + number
    internal val mirrored: Boolean = number % 2 == 0
    internal val drawing: SampleDrawing = SampleDrawing.entries[(number - 1) / 2]

    override val intrinsicSize = Size(400f, 300f)

    private val parts by lazy { drawing.parts.map { (role, path) -> color(role) to PathParser().parsePathString(path).toPath() } }

    private fun color(role: SampleRole): Color =
        when (role) {
            SampleRole.Light -> light
            SampleRole.Far -> far
            SampleRole.Near -> near
        }

    override fun DrawScope.onDraw() {
        scale(size.width / intrinsicSize.width, size.height / intrinsicSize.height, Offset.Zero) {
            scale(scaleX = if (mirrored) -1f else 1f, scaleY = 1f, pivot = Offset(intrinsicSize.width / 2, 0f)) {
                drawRect(sky, size = intrinsicSize)
                parts.forEach { (color, path) -> drawPath(path, color) }
            }
        }
    }

    companion object {
        private const val PREFIX = "sample:"

        /** All six, in order. */
        val all: List<DSSamplePicture> =
            listOf(
                DSSamplePicture(1, Color(0xFF9CC4D9), Color(0xFFF8DC8C), Color(0xFF6B9A9A), Color(0xFF3F6B62)),
                DSSamplePicture(2, Color(0xFF2B2D5B), Color(0xFFF2A65A), Color(0xFF5B4B8A), Color(0xFF1F1D3D)),
                DSSamplePicture(3, Color(0xFFF4B183), Color(0xFFFFF1C1), Color(0xFFC8553D), Color(0xFF6B2D2A)),
                DSSamplePicture(4, Color(0xFFD9D9D6), Color(0xFFFFFFFF), Color(0xFF9AA5A8), Color(0xFF55626A)),
                DSSamplePicture(5, Color(0xFFF3E9C6), Color(0xFFF08A4B), Color(0xFF8FB36B), Color(0xFF2F6B4F)),
                DSSamplePicture(6, Color(0xFF101A33), Color(0xFFE8ECF5), Color(0xFF24345C), Color(0xFF0A1022)),
            )

        /** The picture a source names, or null when it names none. */
        fun named(source: String): DSSamplePicture? = all.firstOrNull { it.source == source }
    }
}

internal enum class SampleRole { Light, Far, Near }

/** What the pictures show, on a grid of 400 by 300: the [parts] over the sky, from back to front. */
internal enum class SampleDrawing(
    vararg val parts: Pair<SampleRole, String>,
) {
    /** Hills under a sun. */
    Hills(
        SampleRole.Light to "M256 80a34 34 0 1 0 68 0a34 34 0 1 0-68 0z",
        SampleRole.Far to "M0 190 120 80l100 100 60-50 120 100v70H0z",
        SampleRole.Near to "M0 240q100-60 200-10t200-20v90H0z",
    ),

    /** A shore under a crescent moon. */
    Shore(
        SampleRole.Light to "M250 45a50 50 0 1 0 50 50a40 40 0 1 1-50-50z",
        SampleRole.Far to "M0 205h400v95H0z",
        SampleRole.Near to "M0 270q110-45 230-20t170-40v90H0z",
    ),

    /** Rows of blocks. Their lit windows are on top of the near ones. */
    Blocks(
        SampleRole.Far to "M0 150h70v-50h80v70h60V80h90v60h100v160H0z",
        SampleRole.Near to "M0 220h50v-60h90v90h70v-70h80v40h50v-70h60v150H0z",
        SampleRole.Light to "M70 180h18v18H70zM102 180h18v18h-18zM70 212h18v18H70z",
        SampleRole.Light to "M230 200h18v18h-18zM252 232h18v18h-18zM361 172h18v18h-18z",
    ),
}
