package dev.opencode.designsystem

import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.navigation.DSMediaHeaderHeight
import dev.opencode.designsystem.components.navigation.on
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaHeaderTest {
    @Test
    fun `the height follows the width of the page`() {
        assertEquals(360.dp, DSMediaHeaderHeight.regular.on(360.dp, 900.dp))
        assertEquals(400.dp, DSMediaHeaderHeight.regular.on(500.dp, 900.dp))
        assertEquals(224f, DSMediaHeaderHeight.short.on(400.dp, 900.dp).value, 0.1f)
        assertEquals(450.dp, DSMediaHeaderHeight.tall.on(360.dp, 900.dp))
    }

    @Test
    fun `it takes no more than 60 percent of the window`() {
        assertEquals(300f, DSMediaHeaderHeight.tall.on(360.dp, 500.dp).value, 0.1f)
    }

    @Test
    fun `on a wide window every one is 320 tall`() {
        DSMediaHeaderHeight.entries.forEach { assertEquals(320.dp, it.on(700.dp, 900.dp)) }
    }
}
