package dev.opencode.mobile.ui.components

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenCodeTextDirectionTest {
    @Test
    fun `the first strong letter decides, skipping digits and punctuation`() {
        assertEquals(LayoutDirection.Ltr, firstStrongLayoutDirection("12. Start a session as a draft."))
        assertEquals(LayoutDirection.Rtl, firstStrongLayoutDirection("«ابدأ» جلسة"))
        assertEquals(LayoutDirection.Rtl, firstStrongLayoutDirection("שלום world"))
    }

    @Test
    fun `later texts decide when earlier ones have no letter`() {
        assertEquals(LayoutDirection.Rtl, firstStrongLayoutDirection("2.0", null, "إصلاح"))
        assertEquals(LayoutDirection.Ltr, firstStrongLayoutDirection("Fix", "إصلاح"))
    }

    @Test
    fun `no letter has no direction`() {
        assertNull(firstStrongLayoutDirection("…", "42", null))
        assertNull(firstStrongLayoutDirection())
    }
}
