package dev.opencode.designsystem.playground.pages

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser

/** An invented picture, 4 by 3, so the specimens need no file and no network. The web gallery draws the same one. */
internal object SamplePicture : Painter() {
    override val intrinsicSize = Size(400f, 300f)

    private val hills by lazy { PathParser().parsePathString("M0 190 120 80l100 100 60-50 120 100v70H0z").toPath() }
    private val shore by lazy { PathParser().parsePathString("M0 240q100-60 200-10t200-20v90H0z").toPath() }

    override fun DrawScope.onDraw() {
        scale(size.width / intrinsicSize.width, size.height / intrinsicSize.height, Offset.Zero) {
            drawRect(Color(0xFF9CC4D9), size = intrinsicSize)
            drawCircle(Color(0xFFF8DC8C), radius = 34f, center = Offset(290f, 80f))
            drawPath(hills, Color(0xFF6B9A9A))
            drawPath(shore, Color(0xFF3F6B62))
        }
    }
}
