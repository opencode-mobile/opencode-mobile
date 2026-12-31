package dev.opencode.designsystem

import dev.opencode.designsystem.components.overlays.DSBottomSheetKeyboard
import dev.opencode.designsystem.components.overlays.KeyboardReach
import dev.opencode.designsystem.components.overlays.LastShown
import dev.opencode.designsystem.components.overlays.SheetRoom
import dev.opencode.designsystem.components.overlays.sheetRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How high a Bottom Sheet is over the keyboard, by its policy, and what it shows on its way out. */
class SheetRoomTest {
    private val up = KeyboardReach(300, 300)

    private fun room(
        keyboard: DSBottomSheetKeyboard,
        rest: Int?,
        reach: KeyboardReach = up,
        rested: Int? = null,
        onEdge: Boolean = false,
        gap: Int = 0,
    ) = sheetRoom(PLACE, rest, rested, reach, keyboard, onEdge, gap)

    @Test
    fun `without a keyboard every policy rests`() {
        for (keyboard in DSBottomSheetKeyboard.entries) {
            assertEquals(SheetRoom(500, 500), room(keyboard, 500, KeyboardReach(0, 300)))
            assertEquals("as high as its content", SheetRoom(0, PLACE), room(keyboard, null, KeyboardReach(0, 0)))
        }
    }

    @Test
    fun `dismiss makes no room for one`() {
        assertEquals(SheetRoom(500, 500), room(DSBottomSheetKeyboard.dismiss, 500))
        assertEquals(SheetRoom(0, PLACE), room(DSBottomSheetKeyboard.dismiss, null))
    }

    @Test
    fun `keep stands over it with the same height, or what there is room for`() {
        assertEquals(SheetRoom(500, 500, lift = 300), room(DSBottomSheetKeyboard.keep, 500))
        assertEquals(SheetRoom(700, 700, lift = 300), room(DSBottomSheetKeyboard.keep, PLACE))
        assertEquals(SheetRoom(0, 700, lift = 300), room(DSBottomSheetKeyboard.keep, null))
    }

    @Test
    fun `expand grows with the keyboard into all the room over it`() {
        assertEquals(SheetRoom(700, 700, lift = 300), room(DSBottomSheetKeyboard.expand, 500))
        assertEquals("half the way", SheetRoom(600, 600, lift = 150), room(DSBottomSheetKeyboard.expand, 500, KeyboardReach(150, 300)))
        val fromContent = room(DSBottomSheetKeyboard.expand, null, KeyboardReach(150, 300), rested = 200)
        assertEquals("from the height of its content", 450, fromContent.most)
        assertEquals("which may not be known", 700, room(DSBottomSheetKeyboard.expand, null).most)
        assertEquals("a full one gets lower", SheetRoom(700, 700, lift = 300), room(DSBottomSheetKeyboard.expand, PLACE))
        assertEquals("clear of the top", 690, room(DSBottomSheetKeyboard.expand, 500, gap = 10).most)
    }

    @Test
    fun `a panel on the edge goes on behind the keyboard`() {
        assertEquals(SheetRoom(800, 800), room(DSBottomSheetKeyboard.keep, 500, onEdge = true))
        assertEquals(SheetRoom(0, PLACE), room(DSBottomSheetKeyboard.keep, null, onEdge = true))
        assertEquals(SheetRoom(PLACE, PLACE), room(DSBottomSheetKeyboard.expand, 500, onEdge = true))
    }

    @Test
    fun `no panel is higher than its place or lower than nothing`() {
        val rests = listOf(null, 0, 500, PLACE)
        val policies = DSBottomSheetKeyboard.entries
        for (keyboard in policies) for (rest in rests) for (onEdge in listOf(true, false)) for (over in 0..1200 step 50) {
            val it = room(keyboard, rest, KeyboardReach(over, 1200), rested = 400, onEdge = onEdge, gap = 24)
            // With more keyboard than place there is nothing left to stand on.
            if (over <= PLACE) assertTrue("$keyboard $rest $onEdge $over: $it", it.most + it.lift <= PLACE)
            assertTrue("$keyboard $rest $onEdge $over: $it", it.least in 0..it.most)
        }
    }

    @Test
    fun `on its way out it shows what it last was`() {
        val shown = LastShown<String?>()
        assertEquals("closed from the start", "a", shown.of(false, "a"))
        assertEquals("b", shown.of(true, "b"))
        assertEquals("b", shown.of(false, null))
        assertEquals("open with nothing is nothing", null, shown.of(true, null))
        assertEquals(null, shown.of(false, "c"))
    }

    private companion object {
        const val PLACE = 1000
    }
}
