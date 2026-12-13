package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenCodeBottomSheetHeaderTextActionTest {
    private fun action(
        enabled: Boolean = true,
        active: Boolean = false,
    ) = OpenCodeBottomSheetHeaderTextAction(title = "Edit", onClick = {}, enabled = enabled, active = active)

    @Test
    fun `enabled and not active is a normal segment`() {
        assertEquals(OpenCodeButtonGroupItemState.Normal, action().buttonGroupState)
    }

    @Test
    fun `active marks the toggled mode as on`() {
        assertEquals(OpenCodeButtonGroupItemState.Active, action(active = true).buttonGroupState)
    }

    @Test
    fun `disabled wins over active`() {
        assertEquals(OpenCodeButtonGroupItemState.Disabled, action(enabled = false).buttonGroupState)
        assertEquals(OpenCodeButtonGroupItemState.Disabled, action(enabled = false, active = true).buttonGroupState)
    }
}
