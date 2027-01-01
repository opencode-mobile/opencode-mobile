package dev.opencode.designsystem

import dev.opencode.designsystem.components.actions.ActionRowRule
import dev.opencode.designsystem.components.actions.ActionWidths
import dev.opencode.designsystem.components.actions.wholeWidth
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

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
            )
        }

    @Test
    fun `every case of the samples has its lines, widths and second halves`() {
        assertEquals(34, cases.size)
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

    @Test
    fun `a row without an end stays on one line at its own widths`() {
        val rule = defaults.rule()
        assertEquals(
            listOf(listOf(128.0, 68.0)),
            rule.lines(Double.POSITIVE_INFINITY, listOf(ActionWidths(52.0, 44.0), ActionWidths(36.0))).map { line -> line.map { it.width } },
        )
    }
}
