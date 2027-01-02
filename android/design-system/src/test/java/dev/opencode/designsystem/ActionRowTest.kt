package dev.opencode.designsystem

import dev.opencode.designsystem.components.actions.ActionRowRule
import dev.opencode.designsystem.components.actions.ActionWidths
import dev.opencode.designsystem.components.actions.wholeRoom
import dev.opencode.designsystem.components.actions.wholeWidth
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

class ActionRowTest {
    private val samples = Json.parseToJsonElement(File("src/main/assets/design-system/samples/actionRow.json").readText()).jsonObject
    private val defaults = samples.getValue("defaults").jsonObject
    private val cases = samples.getValue("cases").jsonArray.map { it.jsonObject }

    private fun JsonObject.number(name: String) = this[name]?.jsonPrimitive?.double

    private fun JsonObject.rule(): ActionRowRule {
        fun size(name: String) = number(name) ?: defaults.getValue(name).jsonPrimitive.double

        fun word(name: String) = (this[name] ?: defaults.getValue(name)).jsonPrimitive.content
        return ActionRowRule(
            gap = size("gap"),
            padX = size("padX"),
            padStep = size("padStep"),
            padLeast = size("padLeast"),
            menuLeast = size("menuLeast"),
            tightens = word("fit") == "tighten",
            shares = word("overflow") == "share",
        )
    }

    private fun JsonObject.actions() =
        getValue("actions").jsonArray.map { it.jsonObject }.map { action ->
            ActionWidths(
                fixed = listOf("word", "extra", "halfGap").sumOf { wholeWidth(action.number(it) ?: 0.0) },
                menu = action.number("menu") ?: 0.0,
                least = if (action.number("menu") == null) 0.0 else TOUCH + wholeWidth(action.number("halfGap") ?: 0.0),
            )
        }

    @Test
    fun `every case of the samples has its lines, widths and second halves`() {
        assertEquals(36, cases.size)
        cases.forEach { case ->
            val name = case.getValue("name").jsonPrimitive.content
            val drawn = case.rule().lines(case.number("room")!!, case.actions())
            val lines = case.getValue("lines").jsonArray.map { line -> line.jsonArray.map { it.jsonPrimitive.double } }
            assertEquals(name, lines, drawn.map { line -> line.map { it.width } })
            val menus = case.getValue("menus").jsonArray.map { it.jsonPrimitive.double }
            assertEquals(name, menus, drawn.flatten().map { it.menu }.filter { it > 0.0 })
        }
    }

    /** What is drawn adds up: the label, the side room and the second half are never wider than the action, unless the label has to wrap. */
    @Test
    fun `the parts of an action fill its width`() {
        cases.forEach { case ->
            val drawn = case.rule().lines(case.number("room")!!, case.actions()).flatten()
            drawn.zip(case.actions()).forEach { (look, action) ->
                val parts = action.fixed + 2 * look.side + look.menu
                if (action.fixed + 2 * look.side + look.menu <= look.width + 0.001) assertEquals(look.width, parts, 0.001)
            }
        }
    }

    /** Proposed as the next two shared cases. Without the rule the first half would be 36 wide at the least side room. */
    @Test
    fun `the first half of a Split Button with a short label stays a touch wide at every step`() {
        val rule = defaults.rule()
        val actions = listOf(ActionWidths(16.0, 44.0, least = TOUCH), ActionWidths(36.0), ActionWidths(48.0))

        fun line(room: Double) = rule.lines(room, actions).first()
        listOf(256.0 to listOf(92.0, 68.0, 80.0), 236.0 to listOf(88.0, 60.0, 72.0), 228.0 to listOf(88.0, 56.0, 68.0)).forEach { (room, widths) ->
            assertEquals("in $room", widths, line(room).map { it.width })
            assertEquals("in $room", 44.0, line(room).first().menu, 0.0)
        }
        assertEquals(listOf(80.0, 56.0, 68.0), line(220.0).map { it.width })
        assertEquals(36.0, line(220.0).first().menu, 0.0)
        assertEquals(2, rule.lines(219.0, actions).size)
    }

    @Test
    fun `a row without an end stays on one line at its own widths`() {
        val rule = defaults.rule()
        assertEquals(
            listOf(listOf(128.0, 68.0)),
            rule.lines(Double.POSITIVE_INFINITY, listOf(ActionWidths(52.0, 44.0), ActionWidths(36.0))).map { line -> line.map { it.width } },
        )
    }

    @Test
    fun `the least room is the widest action on a line of its own, and a unit less breaks a label`() {
        var checked = 0
        cases.forEach { case ->
            val name = case.getValue("name").jsonPrimitive.content
            val rule = case.rule()
            val actions = case.actions()
            val least = rule.narrowest(actions)

            fun isWhole(room: Double) = rule.lines(room, actions).flatten().zip(actions).all { (look, action) -> action.fixed + 2 * look.side + look.menu <= look.width + 0.001 }
            assertTrue(name, isWhole(least))
            // Where a short label stands in a half that is as wide as a touch, it has room left over.
            if (rule.narrowest(actions.map { it.copy(least = 0.0) }) == least) {
                assertFalse(name, isWhole(least - 1))
                checked++
            }
        }
        assertTrue("$checked cases", checked > 30)
        assertEquals(0.0, defaults.rule().narrowest(emptyList()), 0.0)
    }

    /** A parent that is so many units wide gives a row as many, whatever rounding to a pixel took or added. */
    @Test
    fun `a width in whole units is the same room at every density`() {
        listOf(1.5f, 2f, 2.625f, 2.75f, 2.8125f, 3f, 3.375f, 3.5f, 4f).forEach { density ->
            (100..900).forEach { units ->
                assertEquals("$units at $density", units.toDouble(), roomIn((units * density).roundToInt(), density), 0.0)
            }
        }
    }

    @Test
    fun `a room more than half a pixel short is the unit below`() {
        // 184.76, which is 0.24 short where half a pixel is 0.19.
        assertEquals(184.0, roomIn(485, 2.625f), 0.0)
        assertEquals(291.0, wholeRoom(291.4, pixel = 1.0), 0.0)
        assertEquals(292.0, wholeRoom(291.5, pixel = 1.0), 0.0)
        assertEquals("a hundredth from measuring", 292.0, wholeRoom(291.96, pixel = 0.05), 0.0)
    }

    private fun roomIn(
        pixels: Int,
        density: Float,
    ) = wholeRoom(pixels / density.toDouble(), 1 / density.toDouble())

    private companion object {
        /** The least width of a target that is touched. */
        const val TOUCH = 44.0
    }
}
