package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListGroupScope
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageFit
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListGroupLook
import dev.opencode.designsystem.theme.DSTheme

// What the screens after Bolt share.

/** The words of small drawings, 64 by 40 units, on nothing. */
internal object RideDrawings {
    /** A small vehicle, seen from the side. */
    fun car(paint: String) =
        SHADOW +
            """<path d="M4 30v-6q0-5 6-6l7-1 7-6q2-2 6-2h9q4 0 7 3l6 6q8 1 8 7v5z" fill="$paint"/>""" +
            """<path d="M22 17l5-4q1-1 4-1h1v5zM35 12h4q3 0 5 2l4 3H35z" fill="#26302c"/>""" + WHEELS

    fun van(paint: String) =
        SHADOW +
            """<path d="M6 30V14q0-6 6-6h28q5 0 8 4l6 8q5 1 5 6v4z" fill="$paint"/>""" +
            """<path d="M12 12h12v7H12zM27 12h12q3 0 5 3l3 4H27z" fill="#26302c"/>""" + WHEELS

    const val ROWBOAT =
        """<path d="M4 20h56q-3 13-13 13H17Q7 33 4 20z" fill="#b9763a"/>""" +
            """<path d="M12 24h40" stroke="#8b5426" stroke-width="2" fill="none"/>""" +
            """<path d="M20 8l26 22M46 8L20 30" stroke="#5e6462" stroke-width="2.5" stroke-linecap="round" fill="none"/>"""

    const val SLEDGE =
        """<path d="M8 16h40M16 16v12M40 16v12" stroke="#8b5426" stroke-width="4" stroke-linecap="round" fill="none"/>""" +
            """<path d="M6 30h44q8 0 8-10" fill="none" stroke="#5966f3" stroke-width="3.5" stroke-linecap="round"/>"""

    const val BALLOON =
        """<path d="M20 14a12 12 0 0 1 24 0q0 7-8 14h-8q-8-7-8-14z" fill="#2b8659"/>""" +
            """<path d="M28 28q-5-7-4-20 3-5 8-6 5 1 8 6 1 13-4 20z" fill="#dfe4e2"/>""" +
            """<path d="M29 28l1 4M35 28l-1 4" stroke="#26302c" stroke-width="1" fill="none"/>""" +
            """<rect x="28" y="32" width="8" height="6" rx="1.5" fill="#8b5426"/>"""

    /** With room round it, as the small pictures of past trips have. */
    fun roomy(body: String): ImageVector = drawing(112, 112, """<g transform="translate(24 36)">$body</g>""")

    private const val SHADOW = """<ellipse cx="32" cy="33" rx="27" ry="3" fill="#7f8a86" opacity=".35"/>"""
    private const val WHEELS =
        """<circle cx="17" cy="31" r="5" fill="#26302c"/><circle cx="47" cy="31" r="5" fill="#26302c"/>""" +
            """<circle cx="17" cy="31" r="2" fill="#c9d1ce"/><circle cx="47" cy="31" r="2" fill="#c9d1ce"/>"""
}

/** The bar at the bottom of the main pages. */
@Composable
internal fun RidePlaces(selected: Int) {
    val items =
        listOf(DSTabBarItem(DSGlyph.home, "Start"), DSTabBarItem(DSGlyph.receipt, "Trips"), DSTabBarItem(DSGlyph.user, "Me"))
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected))
}

/** Rows with a line between them, which the rows on the home page do not have. */
@Composable
internal fun LinedRows(rows: DSListGroupScope.() -> Unit) = DSListGroup(look = DSListGroupLook.own("ruled"), rows = rows)

@Composable
internal fun RidePicture(source: ImageVector) = DSImage(source.painter(), "", fit = DSImageFit.contain)

/** Streets and a route, drawn in the colours of the style. The library has no map. It fills its place from the top, in the middle. */
@Composable
internal fun RideMap(
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = DSTheme.colors
    val map = remember { MapPaths() }
    Canvas(modifier.background(colors.surfaceSunken).clipToBounds().semantics { contentDescription = label }) {
        val by = maxOf(size.width / MAP_WIDTH, size.height / MAP_HEIGHT)
        translate(left = (size.width - MAP_WIDTH * by) / 2) {
            scale(by, pivot = Offset.Zero) {
                drawPath(map.water, colors.infoSoft)
                drawPath(map.park, colors.accentSoft)
                drawPath(map.streets, colors.bg, style = Stroke(6f, join = StrokeJoin.Round))
                drawPath(map.route, colors.text, style = Stroke(3f, join = StrokeJoin.Round))
                drawCircle(colors.accent, 5f, map.start)
                drawCircle(colors.bg, 5f, map.start, style = Stroke(2f))
                val corner = CornerRadius(2f)
                drawRoundRect(colors.text, Offset(265f, 89f), Size(10f, 10f), corner)
                drawRoundRect(colors.bg, Offset(265f, 89f), Size(10f, 10f), corner, Stroke(2f))
            }
        }
    }
}

private const val MAP_WIDTH = 400f
private const val MAP_HEIGHT = 480f

private class MapPaths {
    val water = path("M-10 330q90-70 180-30t240-60v260H-10z")
    val park = path("M205 100l62 4-4 36-60 2z")
    val streets = path("M-10 78l420 24M112-10l16 330M200-10l-10 330M276-10l-20 330M-10 150l420-14M-10 30l420-24M-10 214l420 10")
    val route = path("M119 146l-3-61 154 9")
    val start = Offset(119f, 146f)

    private fun path(words: String): Path = PathParser().parsePathString(words).toPath()
}
