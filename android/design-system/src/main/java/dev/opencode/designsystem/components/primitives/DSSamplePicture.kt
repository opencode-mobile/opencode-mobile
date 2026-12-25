package dev.opencode.designsystem.components.primitives

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser

/**
 * The spec's invented pictures, which need no file and no network: hills under a low sun in six colourings, the even ones
 * mirrored. Give one to a `DSImage` or a `DSAvatar`, and its [sky] to a Screen Scaffold's `wash`.
 */
class DSSamplePicture private constructor(
    val number: Int,
    val sky: Color,
    private val sun: Color,
    private val farHills: Color,
    private val nearHills: Color,
) : Painter() {
    /** The name the spec gives it, such as `sample:1`. */
    val source: String = PREFIX + number
    internal val mirrored: Boolean = number % 2 == 0

    override val intrinsicSize = Size(400f, 300f)

    private val far by lazy { PathParser().parsePathString("M0 190 120 80l100 100 60-50 120 100v70H0z").toPath() }
    private val near by lazy { PathParser().parsePathString("M0 240q100-60 200-10t200-20v90H0z").toPath() }

    override fun DrawScope.onDraw() {
        scale(size.width / intrinsicSize.width, size.height / intrinsicSize.height, Offset.Zero) {
            scale(scaleX = if (mirrored) -1f else 1f, scaleY = 1f, pivot = Offset(intrinsicSize.width / 2, 0f)) {
                drawRect(sky, size = intrinsicSize)
                drawCircle(sun, radius = 34f, center = Offset(290f, 80f))
                drawPath(far, farHills)
                drawPath(near, nearHills)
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
