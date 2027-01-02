package dev.opencode.designsystem

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSMenuPlacement
import dev.opencode.designsystem.components.overlays.DSMenuSection
import dev.opencode.designsystem.components.overlays.itemInk
import dev.opencode.designsystem.components.overlays.menuEndInset
import dev.opencode.designsystem.components.overlays.menuPlace
import dev.opencode.designsystem.components.overlays.menuRoom
import dev.opencode.designsystem.components.overlays.pointerPlace
import dev.opencode.designsystem.components.overlays.tallestRows
import dev.opencode.designsystem.components.overlays.tallestShare
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

/** Where a Menu and a Context Menu open, and what the settings of a style make of their items. */
class MenuTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")
    private val linear = library.style("linear")

    /** An app's own menu: every size between two steps, its own lines, and work that waits for the menu to close. */
    private val appMenu =
        openCodeOver(
            """{ "between": { "menu": { "padX": 12, "padY": 12, "leastWidth": 200, "labelWidth": 240, "offset": 8, "barInset": 4,
                "windowInset": 0, "endInset": 8, "trailingGap": 40, "headingTracking": 0.5 } },
              "components": { "menu": { "tallest": "room", "strokePlace": "over", "itemRadius": "sm", "disabledLook": "faint", "runs": "afterClose", "press": "none" } } }""",
        )
    private val window = IntSize(1080, 2400)
    private val menu = IntSize(500, 300)
    private val moreButton = IntRect(left = 960, top = 500, right = 1040, bottom = 560)

    private fun <T> look(
        component: String,
        style: DSStyle = openCode,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += read(DSTheme.component(component)) } }
        return results.single()
    }

    private fun placed(
        placement: DSMenuPlacement,
        anchor: IntRect = moreButton,
        direction: LayoutDirection = LayoutDirection.Ltr,
        panel: IntSize = menu,
        margin: Int = 0,
        end: Int = margin,
    ) = menuPlace(placement, gap = 8, inset = 12, margin = margin, end = end).at(anchor, panel, window, direction)

    @Test
    fun `the menu of a bar opens at its end and stays on screen`() {
        val bar = IntRect(left = 0, top = 0, right = 1080, bottom = 200)

        fun x(
            direction: LayoutDirection,
            width: Int = 600,
        ) = placed(DSMenuPlacement.barEnd, bar, direction, IntSize(width, 300)).x
        assertEquals(IntOffset(1080 - 600 - 12, 208), placed(DSMenuPlacement.barEnd, bar, panel = IntSize(600, 300)))
        assertEquals(listOf(12, 0, 5), listOf(600, 1200, 1075).map { x(LayoutDirection.Rtl, it) })
        assertEquals(0, x(LayoutDirection.Ltr, 1200))
    }

    @Test
    fun `a menu above its anchor goes below when there is no room`() {
        val plus = IntRect(left = 40, top = 2000, right = 120, bottom = 2080)
        assertEquals(IntOffset(40, 2000 - 8 - 300), placed(DSMenuPlacement.above, plus))
        assertEquals(IntOffset(0, 2000 - 8 - 300), placed(DSMenuPlacement.above, plus, LayoutDirection.Rtl))
        assertEquals(IntOffset(40, 188), placed(DSMenuPlacement.above, IntRect(left = 40, top = 100, right = 120, bottom = 180)))
    }

    @Test
    fun `a menu below its anchor keeps to the edge it is asked for`() {
        assertEquals(IntOffset(1040 - 500, 568), placed(DSMenuPlacement.belowEnd))
        // From right to left the end is the left edge; the panel is then moved back on screen.
        assertEquals(IntOffset(580, 568), placed(DSMenuPlacement.belowEnd, direction = LayoutDirection.Rtl))
        assertEquals(IntOffset(580, 568), placed(DSMenuPlacement.below))
        assertEquals(IntOffset(560, 568), placed(DSMenuPlacement.below, margin = 20))
    }

    @Test
    fun `a menu below its anchor goes above only when it fits there`() {
        val low = IntRect(left = 960, top = 2200, right = 1040, bottom = 2260)
        assertEquals(IntOffset(540, 2200 - 8 - 300), placed(DSMenuPlacement.belowEnd, low))
        // Too tall for both sides, as one item can be, it goes where there is more room.
        assertEquals(2200 - 8 - 2300, placed(DSMenuPlacement.belowEnd, low, panel = IntSize(500, 2300)).y)
    }

    @Test
    fun `a menu beside its anchor stands before it, or after it without room`() {
        assertEquals(IntOffset(960 - 8 - 500, 500), placed(DSMenuPlacement.beside))
        val start = IntRect(left = 0, top = 500, right = 80, bottom = 560)
        assertEquals(IntOffset(88, 500), placed(DSMenuPlacement.beside, start))
        assertEquals(IntOffset(88, 500), placed(DSMenuPlacement.beside, start, LayoutDirection.Rtl))
    }

    @Test
    fun `a menu at the pointer opens toward the end and stays in the window`() {
        val row = IntRect(left = 40, top = 500, right = 1040, bottom = 640)

        fun at(
            x: Int,
            y: Int,
            direction: LayoutDirection = LayoutDirection.Ltr,
        ) = pointerPlace(IntOffset(x, y)).at(row, menu, window, direction)
        assertEquals(IntOffset(340, 560), at(300, 60))
        // From right to left its right corner is at the pointer itself, not at the mirrored place.
        assertEquals(IntOffset(940 - 500, 560), at(900, 60, LayoutDirection.Rtl))
        assertEquals(IntOffset(0, 560), at(300, 60, LayoutDirection.Rtl))
        assertEquals(IntOffset(1080 - 500, 2400 - 300), at(950, 1850))
    }

    @Test
    fun `a menu that takes all the room on its side stays clear of the edge there`() {
        fun room(placement: DSMenuPlacement?) = menuRoom(placement, moreButton, window.height, gap = 8, end = 20, least = 120)
        val under = 2400 - 560 - 8 - 20
        assertEquals(
            listOf(under, under, under, 2400 - 40, 2400 - 40),
            listOf(DSMenuPlacement.below, DSMenuPlacement.above, DSMenuPlacement.barEnd, DSMenuPlacement.beside, null).map(::room),
        )
        assertEquals("One item shows", 120, menuRoom(DSMenuPlacement.below, IntRect(0, 50, 80, 90), 140, gap = 8, end = 20, least = 120))
        assertEquals(568, placed(DSMenuPlacement.below, panel = IntSize(500, under), end = 20).y)
        // Over the button there is less room than it takes with the edge left clear.
        assertEquals(568, placed(DSMenuPlacement.above, panel = IntSize(500, 480), end = 20).y)
        assertEquals(500 - 8 - 480, placed(DSMenuPlacement.above, panel = IntSize(500, 480)).y)
        assertEquals(2400 - 1900 - 20, placed(DSMenuPlacement.beside, panel = IntSize(500, 1900), end = 20).y)
    }

    /** The cases every platform is tested with, in tenths. `noRoom: stay`, which Android's menus do not have, is left out. */
    @Test
    fun `how tall a menu gets and on which side it opens`() {
        val samples = Json.parseToJsonElement(File("src/main/assets/design-system/samples/menu.json").readText()).jsonObject
        val cases = samples.getValue("cases").jsonArray.map { JsonObject(samples.getValue("defaults").jsonObject + it.jsonObject) }
        val own = cases.filterNot { it.getValue("stays").jsonPrimitive.boolean }
        assertEquals(1, cases.size - own.size)
        own.forEach { case ->
            fun word(name: String) = case.getValue(name).jsonPrimitive.content

            fun tenths(name: String) = (word(name).toFloat() * 10).roundToInt()
            val safe = tenths("safeTop")
            val window = tenths("window")
            val page = window - safe - tenths("safeBottom")
            val anchor = IntRect(0, tenths("top") - safe, 440, tenths("bottom") - safe)
            val side = if (word("edge") == "above") DSMenuPlacement.above else DSMenuPlacement.below
            val line = 10
            val share = case.getValue("share").jsonPrimitive.floatOrNull ?: look("menu", linear) { tallestShare() }
            val most = if (word("tallest") == "share") tallestRows(window.dp, share, (2 * line).dp).value.roundToInt() else Int.MAX_VALUE
            val panel = minOf(tenths("want") - 2 * line, most) + 2 * line
            val height = minOf(panel, menuRoom(side, anchor, page, tenths("gap"), tenths("end"), tenths("least")))
            val place = menuPlace(side, tenths("gap"), inset = 0, margin = 0, end = tenths("end"))
            val y = place.at(anchor, IntSize(2000, height), IntSize(4000, page), LayoutDirection.Ltr).y
            val found = Triple(if (y < anchor.top) "above" else "below", y + safe, height)
            assertEquals(word("name"), Triple(word("side"), tenths("y"), tenths("height")), found)
        }
    }

    @Test
    fun `the menu of an app is as tall as its side, others take a share, and a style can have one there at once`() {
        fun words(
            component: String,
            style: DSStyle,
        ) = look(component, style) { menu ->
            listOf("tallest", "strokePlace", "separatorStroke").map(menu::option) to (menuEndInset() to menu.radius("itemRadius"))
        }

        val roomy = openCodeOver("""{ "between": { "menu": { "endInset": 8 } }, "components": { "menu": { "tallest": "room" } } }""")

        fun isAtOnce(style: DSStyle) =
            look("menu", style) { menu -> listOf("enter", "leave").map { menu.move(it, tween<Float>(120)) is SnapSpec<*> } }
        listOf("menu", "contextMenu").forEach {
            assertEquals(it, listOf("room", "over", "system") to (8.dp to 8.dp), words(it, appMenu))
            assertEquals(it, listOf("room", "beside", "system") to (8.dp to 0.dp), words(it, roomy))
            assertEquals(it, listOf("share", "beside", "auto") to (4.dp to 0.dp), words(it, linear))
        }
        // A style without a share of its own has the usual one.
        val share = """{ "between": { "menu": { "tallestShare": 0.8, "endInset": 8 } }, "components": { "menu": { "tallest": "share" } } }"""
        listOf("menu", "contextMenu").forEach { id ->
            assertEquals(id, 0.8f to 8.dp, look(id, openCodeOver(share)) { tallestShare() to menuEndInset() })
            assertEquals(id, 0.6f to 4.dp, look(id, linear) { tallestShare() to menuEndInset() })
        }
        val still = openCodeOver("""{ "moves": { "menu": { "enter": { "ms": 0 }, "leave": { "ms": 0 } } } }""")
        assertEquals(listOf(true, true), isAtOnce(still))
        assertEquals(listOf(false, false), isAtOnce(openCode))
        assertEquals(listOf(false, false), isAtOnce(linear))
        val unheld = openCodeOver("""{ "components": { "contextMenu": { "held": "none" } } }""")
        assertEquals("none" to "tint", look("contextMenu", unheld) { it.option("held") } to look("contextMenu", linear) { it.option("held") })
    }

    @Test
    fun `an item has the colours of its style`() {
        val gone = DSMenuItem("Delete", DSMenuItemKind.danger, enabled = false)
        val danger = DSMenuItem("Delete", DSMenuItemKind.danger)

        fun inks(style: DSStyle) = look("menu", style) { listOf(it.itemInk(danger, DSTheme.colors), it.itemInk(gone, DSTheme.colors)) }
        val own = openCode.themes.first().light
        val other = linear.themes.first().light
        assertEquals(listOf(own.danger, own.textSubtle), inks(appMenu))
        assertEquals(listOf(own.dangerText, own.dangerText), inks(openCode))
        assertEquals(listOf(other.dangerText, other.dangerText), inks(linear))
    }

    @Test
    fun `sizes between two steps reach only the style that has them`() {
        val places = listOf("offset", "barInset", "windowInset", "endInset")
        val names = listOf("padX", "padY", "leastWidth", "labelWidth") + places + listOf("trailingGap", "headingTracking")
        assertEquals(
            listOf(12.dp, 12.dp, 200.dp, 240.dp, 8.dp, 4.dp, 0.dp, 8.dp, 40.dp, 0.5.dp),
            look("menu", appMenu) { style -> names.map { style.sizeBetween(it) } },
        )
        look("menu", linear) { style -> names.map { style.sizeBetween(it) } }.forEach { assertNull(it) }
    }

    @Test
    fun `the app closes a menu before it runs an item`() {
        assertEquals("afterClose" to "none", look("menu", appMenu) { it.option("runs") to it.option("press") })
        assertEquals("afterClose", look("contextMenu", appMenu) { it.option("runs") })
        assertEquals("auto", look("menu") { it.option("runs") })
    }

    @Test
    fun `a section is the list of its items`() {
        val items = listOf(DSMenuItem("Rename"), DSMenuItem("Move"))
        assertEquals(items, DSMenuSection(items, heading = "Session", divider = false).toList())
    }
}
