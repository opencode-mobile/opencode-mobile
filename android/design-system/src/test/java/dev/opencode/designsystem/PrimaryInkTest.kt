package dev.opencode.designsystem

import dev.opencode.designsystem.draw.contrast
import dev.opencode.designsystem.draw.pageGrounds
import dev.opencode.designsystem.draw.primaryInk
import dev.opencode.designsystem.draw.withNeutral
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** `primary` is ink only where it can be read: "Contrast" in the spec's README. */
class PrimaryInkTest {
    private val library = bundledLibrary()

    @Test
    fun `primary is ink where it can be read and accentText elsewhere`() {
        val changed = mutableListOf<String>()
        for (style in library.styles.filter {
            it
                .settings("dateTimePicker")
                .first { setting ->
                    setting.key == "color"
                }.value == "primary"
        }) {
            for (theme in style.themes) {
                for ((mode, colors) in listOf("light" to theme.light, "dark" to theme.dark)) {
                    val grounds = colors.pageGrounds().let { it + it.withNeutral(colors) }
                    val ink = colors.primaryInk(grounds)
                    if (ink != colors.primary) changed += "${style.id} ${theme.id} $mode"
                    assertTrue("${style.id} ${theme.id} $mode", grounds.all { contrast(ink, it) >= 4.5f })
                }
            }
        }
        val expected = listOf("bolt moss dark", "bolt moss light", "hex indigo dark", "wise everyday light")
        assertEquals(expected, changed.sorted())
    }
}
