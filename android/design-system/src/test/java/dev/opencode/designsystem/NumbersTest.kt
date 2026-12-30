package dev.opencode.designsystem

import dev.opencode.designsystem.draw.JOINER
import dev.opencode.designsystem.draw.NUMBER_PATTERN
import dev.opencode.designsystem.draw.NumberFit
import dev.opencode.designsystem.draw.NumberKeep
import dev.opencode.designsystem.draw.NumberWidths
import dev.opencode.designsystem.draw.ROOM_AFTER
import dev.opencode.designsystem.draw.ROOM_BEFORE
import dev.opencode.designsystem.draw.fitNumbers
import dev.opencode.designsystem.draw.joined
import dev.opencode.designsystem.draw.numbersIn
import dev.opencode.designsystem.draw.numbersInJoined
import dev.opencode.designsystem.draw.numbersInOrder
import dev.opencode.designsystem.draw.withoutMarks
import dev.opencode.designsystem.draw.writtenIn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** "A number never breaks in the middle". */
class NumbersTest {
    private val samples = Json.parseToJsonElement(File("src/main/assets/design-system/samples/numbers.json").readText()).jsonObject

    @Test
    fun `the pattern is the shared one`() {
        assertEquals(samples.getValue("pattern").jsonPrimitive.content, NUMBER_PATTERN)
    }

    @Test
    fun `what counts as a number is what the samples say`() {
        val cases = samples.getValue("cases").jsonArray.map { it.jsonObject }
        assertEquals(30, cases.size)
        cases.forEach { case ->
            val text = case.getValue("text").jsonPrimitive.content
            val expected =
                case.getValue("numbers").jsonArray.map {
                    it.jsonObject
                        .getValue("whole")
                        .jsonPrimitive.content to
                        it.jsonObject
                            .getValue("digits")
                            .jsonPrimitive.content
                }
            assertEquals(text, expected, numbersIn(text).map { text.substring(it.whole) to text.substring(it.digits) })
            // Held together or not, it is the same number and the same words.
            val whole = joined(text) { NumberKeep.whole }
            val found =
                numbersInJoined(whole).map {
                    whole.substring(it.whole).withoutMarks() to
                        whole.substring(it.digits).withoutMarks()
                }
            assertEquals(text, expected, found)
            assertEquals(text, whole.withoutMarks())
        }
    }

    @Test
    fun `a number is held together as far as it is kept`() {
        fun shown(
            text: String,
            keep: NumberKeep,
        ) = joined(text) { keep }.replace(JOINER, '|')
        assertEquals("You paid 312.50 |EUR, on 3 May.", shown("You paid 312.50 EUR, on 3 May.", NumberKeep.whole))
        assertEquals("1 |234 |567 |EUR", shown("1 234 567 EUR", NumberKeep.whole))
        assertEquals("1 |234 |567 EUR", shown("1 234 567 EUR", NumberKeep.digits))
        assertEquals("EUR 1 234", shown("EUR 1 234", NumberKeep.none))
        assertTrue(JOINER !in joined("R-12 and a 3-day trip") { NumberKeep.whole })
    }

    @Test
    fun `a number with a sign or a unit is set apart from the words round it`() {
        fun shown(text: String) = numbersInOrder(text).replace('\u2068', '<').replace('\u2069', '>').replace(JOINER, '|')
        assertEquals("<2.8 km>", shown("2.8 km"))
        assertEquals("<+6.02%>, <-128.40 EUR>.", shown("+6.02%, -128.40 EUR."))
        // Digits alone need nothing.
        assertEquals("12 of 40, at 9:30", shown("12 of 40, at 9:30"))
        val joined = numbersInOrder(joined("You paid 312.50 EUR.") { NumberKeep.whole })
        assertEquals("You paid 312.50 EUR.", joined.withoutMarks())
        assertEquals(listOf("312.50 EUR."), numbersInJoined(joined).map { writtenIn(joined, it.whole) })
        // Code in a message is set apart by marks of its own, which stay.
        assertEquals("\u2066x 2.8 km\u2069", numbersInOrder("\u2066x 2.8 km\u2069").withoutMarks())
    }

    @Test
    fun `the room of code is no part of the words, and a narrow space of theirs is`() {
        val text = "from $ROOM_BEFORE\u202Fx 5\u202Fkm$ROOM_AFTER${ROOM_BEFORE}312.50 EUR$ROOM_AFTER on"
        assertEquals("from \u202Fx 5\u202Fkm312.50 EUR on", text.withoutMarks())
        val number = "$ROOM_BEFORE${joined("312.50 EUR") { NumberKeep.whole }}$ROOM_AFTER"
        assertEquals(listOf("312.50 EUR"), numbersInJoined(number).map { writtenIn(number, it.whole) })
    }

    /** As wide as [letters] at a size, and a little wider than its share at a small one, as a font can be. */
    private fun width(letters: Int): (Float) -> Float = { size -> letters * size + if (size < 40f) 6f else 0f }

    private fun number(
        text: String,
        digits: Int,
    ) = NumberWidths(text, width(text.length), width(digits))

    @Test
    fun `a text gets smaller only as far as its number needs`() {
        val price = number("312.50 EUR", 6)
        assertEquals(NumberFit(40f), fitNumbers(listOf(price), own = 40f, least = 20f, room = 400f))
        val fit = fitNumbers(listOf(price), own = 40f, least = 20f, room = 300f)
        assertEquals(emptyMap<String, NumberKeep>(), fit.parted)
        // It fits as it is drawn, and hardly any larger would.
        assertTrue(price.whole(fit.size) <= 300f)
        assertTrue(price.whole(fit.size + 0.5f) > 300f)
    }

    @Test
    fun `a unit goes to the next line where the whole number does not fit at the least size`() {
        val fit = fitNumbers(listOf(number("312.50 EUR", 6)), own = 40f, least = 20f, room = 190f)
        assertEquals(mapOf("312.50 EUR" to NumberKeep.digits), fit.parted)
        assertTrue(width(6)(fit.size) <= 190f && fit.size > 20f)
    }

    @Test
    fun `a number too long for its line breaks and makes nothing smaller`() {
        val long = number("4242424242424242", 16)
        val fit = fitNumbers(listOf(long), own = 40f, least = 20f, room = 200f)
        assertEquals(NumberFit(40f, mapOf(long.text to NumberKeep.none)), fit)
        // Another number of the text still counts.
        val both = fitNumbers(listOf(long, number("128 GB", 3)), own = 40f, least = 20f, room = 200f)
        assertTrue(both.size < 40f && width(6)(both.size) <= 200f)
    }

    @Test
    fun `nothing gets smaller at the least size or under it`() {
        val price = number("312.50 EUR", 6)
        assertEquals(20f, fitNumbers(listOf(price), own = 20f, least = 20f, room = 150f).size)
        assertEquals(16f, fitNumbers(listOf(price), own = 16f, least = 20f, room = 60f).size)
    }
}
