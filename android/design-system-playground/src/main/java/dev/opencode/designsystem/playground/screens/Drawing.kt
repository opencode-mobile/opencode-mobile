package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp

/**
 * A picture of our own, [width] by [height] units, from the same words as on the web: `<path>`, `<rect>`, `<circle>`, `<ellipse>` and `<g>`
 * with a `translate`. [left] and [top] are where the picture starts, to show a part of a drawing.
 */
internal fun drawing(
    width: Int,
    height: Int,
    body: String,
    left: Int = 0,
    top: Int = 0,
): ImageVector {
    val vector = ImageVector.Builder("drawing", width.dp, height.dp, width.toFloat(), height.toFloat())
    vector.addGroup(translationX = -left.toFloat(), translationY = -top.toFloat())
    TAG.findAll(body).forEach { tag ->
        val (close, name, words) = tag.destructured
        val said = ATTRIBUTE.findAll(words).associate { it.groupValues[1] to it.groupValues[2] }
        when {
            close.isNotEmpty() -> vector.clearGroup()
            name == "g" -> {
                val by = said["transform"]?.let { MOVE.find(it) }?.destructured
                vector.addGroup(translationX = by?.component1()?.toFloat() ?: 0f, translationY = by?.component2()?.toFloat() ?: 0f)
            }
            else -> vector.draw(outline(name, said), said)
        }
    }
    vector.clearGroup()
    return vector.build()
}

@Composable
internal fun ImageVector.painter(): Painter = rememberVectorPainter(this)

private fun ImageVector.Builder.draw(
    path: String,
    said: Map<String, String>,
) {
    val seen = said["opacity"]?.toFloat() ?: 1f
    addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        fill = paint(said["fill"] ?: "#000"),
        fillAlpha = seen,
        stroke = paint(said["stroke"]),
        strokeAlpha = seen,
        strokeLineWidth = said["stroke-width"]?.toFloat() ?: 1f,
        strokeLineCap = if (said["stroke-linecap"] == "round") StrokeCap.Round else StrokeCap.Butt,
        strokeLineJoin = if (said["stroke-linejoin"] == "round") StrokeJoin.Round else StrokeJoin.Miter,
    )
}

/** The outline of a shape as a path. */
private fun outline(
    name: String,
    said: Map<String, String>,
): String {
    fun at(key: String) = said[key]?.toFloat() ?: 0f

    fun oval(
        rx: Float,
        ry: Float,
    ) = "M${at("cx") - rx} ${at("cy")}a$rx $ry 0 1 0 ${2 * rx} 0a$rx $ry 0 1 0 ${-2 * rx} 0z"
    return when (name) {
        "path" -> said.getValue("d")
        "circle" -> oval(at("r"), at("r"))
        "ellipse" -> oval(at("rx"), at("ry"))
        "rect" -> {
            val r = at("rx")
            val wide = at("width") - 2 * r
            val high = at("height") - 2 * r
            "M${at(
                "x",
            ) + r} ${at(
                "y",
            )}h${wide}a$r $r 0 0 1 $r ${r}v${high}a$r $r 0 0 1 ${-r} ${r}h${-wide}a$r $r 0 0 1 ${-r} ${-r}v${-high}a$r $r 0 0 1 $r ${-r}z"
        }
        else -> error("A drawing has no <$name>")
    }
}

/** `#rgb` or `#rrggbb`; null for no paint. */
private fun paint(value: String?): SolidColor? {
    if (value == null || value == "none") return null
    val digits = value.removePrefix("#").let { if (it.length == 3) it.map { one -> "$one$one" }.joinToString("") else it }
    return SolidColor(Color(digits.toLong(HEX) or OPAQUE))
}

private val TAG = Regex("""<(/?)(\w+)([^>]*)>""")
private val ATTRIBUTE = Regex("""([\w-]+)="([^"]*)"""")
private val MOVE = Regex("""translate\((-?[\d.]+)[ ,]+(-?[\d.]+)\)""")
private const val HEX = 16
private const val OPAQUE = 0xFF000000L
