package dev.opencode.designsystem.playground.foundations

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ContrastTest {
    @Test
    fun `contrast reads as in the spec`() {
        assertEquals("21.0 : 1", contrastText(Color.Black, Color.White))
        assertEquals("1.0 : 1", contrastText(Color.White, Color.White))
    }

    @Test
    fun `contrast is cut off, so a colour just under a limit does not reach it`() {
        // 4.48 on white.
        assertEquals("4.4 : 1", contrastText(Color(0xFF777777), Color.White))
        // 4.54 on white.
        assertEquals("4.5 : 1", contrastText(Color(0xFF767676), Color.White))
    }

    @Test
    fun `a see-through colour is measured as it is drawn`() {
        assertEquals("1.0 : 1", contrastText(Color.Black.copy(alpha = 0f), Color.White))
    }

    @Test
    fun `hex adds the opacity only when there is some to add`() {
        assertEquals("#0A7F42", hexOf(Color(0xFF0A7F42)))
        assertEquals("#00000080", hexOf(Color(0x80000000)))
    }
}
