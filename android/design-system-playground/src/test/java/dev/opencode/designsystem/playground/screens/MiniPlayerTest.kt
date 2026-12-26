package dev.opencode.designsystem.playground.screens

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class MiniPlayerTest {
    @Test
    fun `buttons give way until the words have 96 units, and play stays`() {
        // Three buttons of 48 take 144, two take 96 and one takes 48.
        assertEquals(listOf(3, 2, 2, 1, 1), listOf(240, 239, 192, 191, 20).map { playerButtons(it.dp, side = 48.dp, gap = 0.dp) })
        // Smaller buttons keep their touch areas apart.
        assertEquals(listOf(3, 2), listOf(224, 223).map { playerButtons(it.dp, side = 40.dp, gap = 4.dp) })
    }
}
