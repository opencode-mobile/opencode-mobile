package dev.opencode.designsystem

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.BubbleCorners
import dev.opencode.designsystem.components.data.DSChatMessageGroup
import dev.opencode.designsystem.components.data.DSChatMessageGroup.first
import dev.opencode.designsystem.components.data.DSChatMessageGroup.last
import dev.opencode.designsystem.components.data.DSChatMessageGroup.middle
import dev.opencode.designsystem.components.data.DSChatMessageGroup.single
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatMessageKind.received
import dev.opencode.designsystem.components.data.DSChatMessageKind.reply
import dev.opencode.designsystem.components.data.DSChatMessageKind.sent
import dev.opencode.designsystem.components.data.DSChatMessageState
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.components.data.avatarGoesAbove
import dev.opencode.designsystem.components.data.bubbleCorners
import dev.opencode.designsystem.components.data.bubbleWidth
import dev.opencode.designsystem.components.data.chatGroups
import dev.opencode.designsystem.components.data.heldRow
import dev.opencode.designsystem.components.data.joins
import dev.opencode.designsystem.components.data.wordsDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTest {
    private var count = 0

    private fun message(
        kind: DSChatMessageKind,
        sender: String? = null,
        minute: Int? = null,
        group: DSChatMessageGroup? = null,
    ) = DSChatThreadItem.Message("${count++}", kind, sender, minute?.let { it * 60_000L }, group) {}

    private fun groups(vararg items: DSChatThreadItem) = chatGroups(items.toList())

    @Test
    fun `words read in the direction of their first letter`() {
        assertEquals(LayoutDirection.Ltr, wordsDirection("On my way"))
        assertEquals(LayoutDirection.Rtl, wordsDirection("«12» \u0627\u0644\u0645\u064a\u0646\u0627\u0621 ferry"))
        for (letter in listOf("\u05d0", "\u0627", "\u0710", "\u0780", "\u07ca")) assertEquals(LayoutDirection.Rtl, wordsDirection(letter))
        assertEquals("one for all lines", LayoutDirection.Ltr, wordsDirection("Ferry\n\u0627\u0644\u0645"))
        for (none in listOf("", "123 456?", "\ud83d\ude42")) assertEquals(null, wordsDirection(none))
    }

    @Test
    fun `the states are the catalogue's`() {
        assertEquals(bundledLibrary().catalog.component("chatMessage")?.states, DSChatMessageState.entries.map { it.name })
    }

    @Test
    fun `messages of one sender after each other are a group`() {
        assertEquals(listOf(first, middle, last, single), groups(message(sent), message(sent), message(sent), message(received, "Robin")))
        assertEquals(
            listOf(first, last, single),
            groups(message(received, "Robin"), message(received, "Robin"), message(received, "Alma")),
        )
    }

    @Test
    fun `a date line or other content ends a group`() {
        assertEquals(listOf(single, null, single), groups(message(sent), DSChatThreadItem.Date("d", "Today"), message(sent)))
        assertEquals(listOf(single, null, single), groups(message(sent), DSChatThreadItem.Content("c") {}, message(sent)))
    }

    @Test
    fun `more than five minutes end a group, and messages without a time are close`() {
        assertEquals(listOf(first, last, single), groups(message(sent, minute = 0), message(sent, minute = 5), message(sent, minute = 11)))
        assertEquals(listOf(first, last), groups(message(sent, minute = 0), message(sent)))
    }

    @Test
    fun `a reply is always alone`() = assertEquals(listOf(single, single), groups(message(reply), message(reply)))

    @Test
    fun `a group that the caller sets is right`() {
        val groups = groups(message(reply, group = first), message(reply, group = last), message(sent))
        assertEquals(listOf(first, last, single), groups)
        assertEquals(listOf(false, true, false), groups.indices.map { joins(groups, it) })
    }

    @Test
    fun `the corners that face another bubble are joined`() {
        fun corners(
            group: DSChatMessageGroup,
            tail: Int? = null,
        ) = bubbleCorners(group, round = 16.dp, joined = 6.dp, tail = tail?.dp, most = 20.dp)
        assertEquals(BubbleCorners(top = 16.dp, bottom = 16.dp, round = 16.dp), corners(single))
        assertEquals(BubbleCorners(top = 16.dp, bottom = 6.dp, round = 16.dp), corners(first))
        assertEquals(BubbleCorners(top = 6.dp, bottom = 6.dp, round = 16.dp), corners(middle))
        assertEquals(BubbleCorners(top = 6.dp, bottom = 16.dp, round = 16.dp), corners(last))
        // The tail is on the last bubble only.
        assertEquals(listOf(4.dp, 6.dp, 6.dp, 4.dp), listOf(single, first, middle, last).map { corners(it, tail = 4).bottom })
    }

    @Test
    fun `no corner is more than half a line high`() {
        val corners = bubbleCorners(first, round = 999.dp, joined = 999.dp, tail = null, most = 20.dp)
        assertEquals(BubbleCorners(top = 20.dp, bottom = 20.dp, round = 20.dp), corners)
    }

    @Test
    fun `a bubble leaves room at the other side, less with large text`() {
        assertEquals(288, bubbleWidth(360, fontScale = 1f, most = 576))
        assertEquals(288, bubbleWidth(360, fontScale = 1.3f, most = 576))
        assertEquals(306, bubbleWidth(360, fontScale = 2f, most = 576))
        assertEquals(576, bubbleWidth(1200, fontScale = 1f, most = 576))
    }

    @Test
    fun `an avatar goes above words that do not fit beside it`() {
        assertFalse(avatarGoesAbove(room = 300, taken = 40, word = 260))
        assertTrue(avatarGoesAbove(room = 300, taken = 40, word = 261))
        assertFalse(avatarGoesAbove(room = 300, taken = 0, word = 400))
    }

    @Test
    fun `a thread keeps its place by a message and not by a date`() {
        val before = DSChatThreadItem.Message("earlier", DSChatMessageKind.received) {}
        val read = DSChatThreadItem.Message("read", DSChatMessageKind.received) {}
        val items = listOf(DSChatThreadItem.Date("today", "Today"), before, read)
        assertEquals(2, items.heldRow(listOf("the button", "today", "read")))
        assertEquals(null, items.heldRow(listOf("the button", "today")))
    }
}
