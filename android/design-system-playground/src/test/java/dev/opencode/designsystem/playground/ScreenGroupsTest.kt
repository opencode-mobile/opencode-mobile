package dev.opencode.designsystem.playground

import dev.opencode.designsystem.playground.screens.SampleScreens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ScreenGroupsTest {
    private val library = bundledLibrary()
    private val file = ScreenFile.parse(File("../design-system/src/main/assets/design-system/screens.json").readText(), library)

    private fun start(
        left: Left = Left(),
        vararg extras: Pair<String, String>,
    ) = playgroundStart(library, file, left, bare = false, extras.toMap()::get)

    @Test
    fun `it draws every screen that is not for the web only, and no other`() {
        assertEquals(
            file.screens
                .filter { !it.webOnly }
                .map { it.id }
                .sorted(),
            SampleScreens.map { it.id }.sorted(),
        )
    }

    @Test
    fun `every screen is in one group, generic first and then as the styles are listed`() {
        assertEquals(
            file.screens.map { it.id }.sorted(),
            file.groups
                .flatMap { it.screens }
                .map { it.id }
                .sorted(),
        )
        val styles = library.styles.map { it.id }.filter { id -> file.screens.any { it.group == id } }
        assertEquals(listOf(GENERIC) + styles, file.groups.map { it.id })
    }

    @Test
    fun `a group says how many screens it has and how many are for the web only`() {
        fun group(vararg web: Boolean) =
            ScreenGroup("one", "One", web.mapIndexed { i, only -> ScreenSpec("$i", "$i", "one", webOnly = only) })
        assertEquals(listOf("One · 1", "One, 1 screen", null), group(false).run { listOf(label, spoken, note) })
        assertEquals(listOf("One · 2", "One, 2 screens"), group(false, true).run { listOf(label, spoken) })
        assertEquals("1 more screen is drawn on the web only", group(false, true).note)
        assertEquals("2 more screens are drawn on the web only", group(true, false, true).note)
        assertEquals("These screens are drawn on the web only.", group(true, true).note)
    }

    @Test
    fun `it starts with what it was left with`() {
        val left = Left("wise", ThemeMemory(mapOf("wise" to "green")), "spotify")
        val start = start(left)
        assertEquals(listOf("wise", "spotify", left.themes), start.run { listOf(styleId, group, themes) })
        assertEquals(GENERIC, start().group)
        assertEquals(GENERIC, start(Left(group = "gone")).group)
    }

    @Test
    fun `an address with a screen sets the group and leaves the style`() {
        val start = start(Left("wise", group = "wise"), "page" to "screen:refHex")
        assertEquals(listOf("wise", "hex", "screen:refHex"), start.run { listOf(styleId, group, page) })
    }

    @Test
    fun `an address with a group opens in the group's style unless it names one`() {
        assertEquals("spotify", start(Left("wise"), "page" to "screens:spotify").styleId)
        assertEquals("hex", start(Left("wise"), "page" to "screens:spotify", "style" to "hex").styleId)
        assertEquals("wise", start(Left("wise"), "page" to "screens:generic").styleId)
    }

    @Test
    fun `a screen for the web only opens its group`() {
        val file = ScreenFile(listOf(ScreenSpec("far", "Far", "bolt", webOnly = true)), library)
        val start = playgroundStart(library, file, Left("wise"), bare = false, mapOf("page" to "screen:far")::get)
        assertEquals(listOf("screens", "bolt", "wise"), start.run { listOf(page, group, styleId) })
    }

    @Test
    fun `a named style without a theme does not take the kept one`() {
        val left = Left("wise", ThemeMemory(mapOf("wise" to "green")))
        assertNull(start(left, "style" to "wise").themes.themes["wise"])
    }
}
