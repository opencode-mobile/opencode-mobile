package dev.opencode.designsystem

import androidx.compose.animation.core.snap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.actions.cardWidths
import dev.opencode.designsystem.components.actions.flingAt
import dev.opencode.designsystem.components.actions.follows
import dev.opencode.designsystem.components.actions.resisted
import dev.opencode.designsystem.components.actions.restsOpen
import dev.opencode.designsystem.components.actions.shownCards
import dev.opencode.designsystem.components.actions.shrinksLabel
import dev.opencode.designsystem.components.actions.stepped
import dev.opencode.designsystem.components.lists.RowLines
import dev.opencode.designsystem.components.lists.foundIn
import dev.opencode.designsystem.components.lists.foundStrength
import dev.opencode.designsystem.components.lists.groundCorners
import dev.opencode.designsystem.components.lists.pressMove
import dev.opencode.designsystem.components.lists.rowLines
import dev.opencode.designsystem.components.lists.strengthOf
import dev.opencode.designsystem.components.lists.subtitleWords
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSMove
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.spec.DSSwipeActionsLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListItemAndSwipeTest {
    private val library = bundledLibrary()

    /** OpenCode with these settings for every row. */
    private fun own(vararg said: Pair<String, String>) = library.style("opencode").withSettings(mapOf("listItem" to mapOf(*said)))

    /** What [style] says for a List Item in the look called [name]. */
    private fun <T> row(
        name: String? = null,
        style: DSStyle = library.style("opencode"),
        read: (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += read(DSTheme.component("listItem", name?.let { DSListItemLook.own(it) })) } }
        return results.single()
    }

    @Test
    fun `a row that is given its lines keeps them, and one where only the other has some`() {
        fun lines(
            title: Int?,
            subtitle: Int?,
            showsWhole: Boolean = false,
            tall: Boolean = false,
        ) = rowLines(title, subtitle, showsWhole, tall)
        assertEquals(RowLines(1, 1), lines(null, null))
        assertEquals("three lines", RowLines(1, 2), lines(null, null, tall = true))
        assertEquals("large text", RowLines(Int.MAX_VALUE, Int.MAX_VALUE, whole = true), lines(null, null, showsWhole = true))
        assertEquals(RowLines(2, 1, kept = true), lines(2, null))
        assertEquals(RowLines(1, 3, kept = true), lines(null, 3, tall = true))
        assertEquals("large text or wrap", RowLines(1, 1, kept = true), lines(1, 1, showsWhole = true, tall = true))
    }

    @Test
    fun `every row of the app has all of its ground when it is pressed`() {
        ROWS.forEach { look ->
            assertEquals(look, "ground", row(look) { it.option("press") })
            assertEquals(look, null, row(look) { it.sizeBetween("pressStrength") })
        }
    }

    @Test
    fun `no style asks for the system's line over a footer, and one can`() {
        library.styles.forEach { style -> assertEquals(style.id, "auto", row(style = style) { it.option("footerStroke") }) }
        ROWS.forEach { look -> assertEquals(look, "auto", row(look) { it.option("footerStroke") }) }
        assertEquals("system", row(style = own("footerStroke" to "system")) { it.option("footerStroke") })
    }

    @Test
    fun `the small lines of the app's rows are captions, as in every other row`() {
        val small = library.style("opencode").type.caption.text
        ROWS.forEach { look ->
            assertEquals(look, small, row(look) { it.subtitleWords().text })
            assertEquals(look, small, row(look) { it.text("captionText").text })
        }
    }

    @Test
    fun `no style keeps room after the words on Android`() {
        library.styles.forEach { style -> assertEquals(style.id, null, row(style = style) { it.sizeBetween("wordsEnd") }) }
        assertEquals(null, row("opencode.row") { it.sizeBetween("wordsEnd") })
    }

    @Test
    fun `only the part that the style names is weaker in a disabled row`() {
        fun strengths(
            name: String?,
            style: DSStyle = library.style("opencode"),
            faint: Boolean = true,
        ) = row(name, style) { row -> listOf("words", "leading", "row").map { row.strengthOf(it, faint) } }
        val leading =
            libraryWith(CATALOG, """{ "listItem": { "disabledPart": "leading" } }, "between": { "listItem": { "disabled": 0.7 } }""").defaultStyle
        assertEquals(listOf(1f, 0.7f, 1f), strengths(null, leading))
        assertEquals(listOf(1f, 1f, 1f), strengths(null, leading, faint = false))
        ROWS.forEach { look -> assertEquals(look, "fade", row(look) { it.option("disabledLook") }) }
        library.styles.forEach { assertEquals(it.id, listOf(1f, 1f, 1f), strengths(null, it)) }
    }

    @Test
    fun `the ripple lies where the platform has it, unless the style says so`() {
        ROWS.forEach { look -> assertEquals(look, "auto", row(look) { it.option("pressPlace") }) }
        assertEquals("under", row(style = own("pressPlace" to "under")) { it.option("pressPlace") })
    }

    @Test
    fun `the app's rows have the least height of every row, and their line lies over the edge`() {
        ROWS.forEach { look -> assertEquals(look, null, row(look) { it.sizeBetween("minHeight") }) }
        assertEquals("over", row("opencode.card") { it.option("strokePlace") })
    }

    @Test
    fun `a row of a sheet has its own corner, its own place for the icon and its own spring`() {
        val looks = listOf("opencode.entry", "opencode.entryTint")

        fun <T> entries(read: (DSComponentStyle) -> T) = looks.map { row(it, read = read) }.distinct()
        assertEquals(listOf(dsShape(10.dp)), entries { it.groundCorners(null) })
        assertEquals(listOf(listOf(48.dp, 20.dp, 24.dp)), entries { row -> ENTRY_SIZES.map { row.sizeBetween(it) } })
        assertEquals(listOf(DSMove(spring = 162, damping = 0.62f).spec<Float>()), entries { it.pressMove(snap()) })
        assertEquals("all rows take the usual one", snap<Float>(), row("opencode.row") { it.pressMove(snap()) })
    }

    @Test
    fun `a chosen row of a sheet has a check, or a tint 8 inside of it`() {
        fun chosen(look: String) = row(look) { listOf(it.option("selected"), it.option("selectedFill"), it.sizeBetween("selectedX")) }
        assertEquals(listOf("none", "surface", null), chosen("opencode.entry"))
        assertEquals(listOf("inset", "accentSoft", 8.dp), chosen("opencode.entryTint"))
    }

    @Test
    fun `other styles keep the corner, the fill and the subtitle that a row had`() {
        library.styles.forEach { style ->
            assertTrue(style.id, row(style = style) { it.groundCorners("inset") == it.shape("selectedRadius") })
            assertEquals(
                style.id,
                listOf("surface", "textMuted", "faint"),
                row(style = style) { row -> listOf("selectedFill", "subtitleColor", "disabledSubtitle").map { row.option(it) } },
            )
        }
    }

    @Test
    fun `what a search found is as strong in a disabled row unless the style says otherwise`() {
        assertEquals(listOf(0.2f, 0.2f), row("opencode.row") { listOf(it.foundStrength(true), it.foundStrength(false)) })
        val own = libraryWith(CATALOG, """{}, "between": { "listItem": { "highlight": 0.3, "highlightDisabled": 0.1 } }""").defaultStyle
        assertEquals(listOf(0.3f, 0.1f), row(style = own) { listOf(it.foundStrength(true), it.foundStrength(false)) })
    }

    @Test
    fun `a part of the title is marked only when all of it is there`() {
        assertEquals(0..2, foundIn("walk", 0..2))
        assertEquals("the last letter", 3..3, foundIn("walk", 3..3))
        listOf(null, IntRange.EMPTY, 2..1, -1..2, 2..4).forEach { assertEquals("$it", null, foundIn("walk", it)) }
    }

    @Test
    fun `cards are as wide as they need, and share what there is when that is too much`() {
        assertEquals(listOf(120), cardWidths(wanted = listOf(120), room = 384, most = 280, least = 72))
        assertEquals("one by itself is not less than its words", listOf(300), cardWidths(listOf(300), room = 384, most = 280, least = 72))
        assertEquals("and stays in the row", listOf(384), cardWidths(listOf(500), room = 384, most = 280, least = 72))
        assertEquals(listOf(100, 90), cardWidths(listOf(100, 90), room = 376, most = 280, least = 72))
        assertEquals(listOf(72, 72), cardWidths(listOf(200, 90), room = 376, most = 280, least = 72))
        assertEquals("no room at all", listOf(0), cardWidths(listOf(100), room = -8, most = 0, least = 72))
    }

    @Test
    fun `cards lie there, or grow with the room beside the row`() {
        fun shown(
            shift: Int,
            grows: Boolean,
            committed: Boolean = false,
        ) = shownCards(listOf(100, 50), shift, gap = 8, outer = 1, grows = grows, committed = committed)
        assertEquals(listOf(100, 50), shown(20, grows = false))
        assertEquals("less than the gaps", listOf(0, 0), shown(20, grows = true))
        assertEquals("half", listOf(50, 25), shown(99, grows = true))
        assertEquals("open", listOf(100, 50), shown(174, grows = true))
        assertEquals("the outermost is to be done", listOf(0, 284), shown(300, grows = false, committed = true))
    }

    @Test
    fun `an app's swipe gives less past the end and stops at rest`() {
        fun step(
            shift: Float,
            by: Float,
        ) = stepped(shift, by, leading = 0, trailing = 100, follows = 0.25f)
        assertEquals(-40f, step(-30f, -10f), 0f)
        assertEquals("only the part past the end", -105f, step(-90f, -30f), 0f)
        assertEquals("nothing on the other side", 0f, step(-10f, 30f), 0f)
        assertEquals(0f, step(0f, 30f), 0f)
        val through = stepped(-10f, 30f, leading = 80, trailing = 100, follows = 0.25f)
        assertEquals("with both sides it stops on its way through", 0f, through, 0f)
    }

    @Test
    fun `a slow swipe opens past half of the room, and a fast one by where it would come to rest`() {
        fun rests(
            travel: Float,
            velocity: Float = 0f,
            flingAt: Float = 0.5f,
        ) = restsOpen(travel, velocity, width = 200f, flingAt = flingAt)
        assertFalse(rests(90f))
        assertTrue(rests(110f))
        assertTrue("flung", rests(20f, velocity = 2_000f))
        assertFalse("not as far as the style asks for", rests(20f, velocity = 1_000f, flingAt = 1.5f))
        assertFalse("flung back from open", rests(200f, velocity = -3_000f))
        assertFalse("not measured yet", restsOpen(500f, 0f, width = 0f, flingAt = 0.5f))
    }

    @Test
    fun `the row follows as much of a drag past its actions as the style says`() {
        assertEquals("an eighth", -160f, resisted(-230f, 150), 0f)
        assertEquals(-170f, resisted(-230f, 150, follows = 0.25f), 0f)
    }

    @Test
    fun `the app's swipe lets go by where it comes to rest, and other styles by its speed`() {
        fun <T> swipe(
            style: DSStyle,
            look: DSSwipeActionsLook? = null,
            read: (DSComponentStyle) -> T,
        ): T {
            val results = mutableListOf<T>()
            compose { DSTheme(style, dark = false) { results += read(DSTheme.component("swipeActions", look)) } }
            return results.single()
        }
        val own = DSSwipeActionsLook.own("opencode.reveal")
        assertEquals("projected", swipe(library.style("opencode"), own) { it.option("letGo") })
        assertEquals(listOf(0.125f, 0.5f), swipe(library.style("opencode"), own) { listOf(it.follows(), it.flingAt()) })
        library.styles.forEach { style ->
            assertEquals(style.id, listOf(0.125f, null), swipe(style) { listOf(it.follows(), it.flingAt()) })
            assertFalse(style.id, swipe(style) { it.shrinksLabel })
        }
    }

    private companion object {
        val ROWS = listOf("opencode.row", "opencode.card", "opencode.compact")
        val ENTRY_SIZES = listOf("minHeight", "leadingGlyph", "leadingPlace")

        const val CATALOG =
            """{ "groups": [], "components": [ { "id": "listItem", "title": "List Item", "group": "g", "wave": 1, "summary": "",
            "style": { "disabledPart": { "options": ["words", "leading", "row"], "default": "words" } },
            "between": { "highlight": [0, 0.5], "highlightDisabled": [0, 0.5], "disabled": [0.3, 1] } } ] }"""
    }
}
