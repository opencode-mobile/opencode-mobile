package dev.opencode.mobile.ui.sessionchat.region

import dev.opencode.mobile.domain.command.ClientSlashAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionChatOverflowMenuTest {
    @Test
    fun sections_withArchive_groupsSessionInspectSupportLifecycle() {
        val sections = SessionChatOverflowMenu.sections(supportsArchive = true)

        assertEquals(
            listOf(
                SessionOverflowGroup.Session,
                SessionOverflowGroup.Inspect,
                SessionOverflowGroup.Support,
                SessionOverflowGroup.Lifecycle,
            ),
            sections.map { it.group },
        )
        assertEquals(
            listOf(
                SessionOverflowItem.NewSession,
                SessionOverflowItem.ForkSession,
                SessionOverflowItem.RenameSession,
                SessionOverflowItem.MoveToWorktree,
                SessionOverflowItem.ReviewChanges,
                SessionOverflowItem.SessionContext,
                SessionOverflowItem.CopySessionId,
                SessionOverflowItem.ViewOptions,
                SessionOverflowItem.ReportProblem,
                SessionOverflowItem.Archive,
                SessionOverflowItem.Delete,
            ),
            sections.flatMap { it.items },
        )
    }

    @Test
    fun sections_withoutArchive_leavesDeleteAlone() {
        val lifecycle = SessionChatOverflowMenu.sections(supportsArchive = false).last()

        assertEquals(SessionOverflowGroup.Lifecycle, lifecycle.group)
        assertEquals(listOf(SessionOverflowItem.Delete), lifecycle.items)
    }

    @Test
    fun shortcut_showsTypedCommandOnlyWhileItIsAvailable() {
        val emptySession = listOf(ClientSlashAction.New, ClientSlashAction.Terminal, ClientSlashAction.Files, ClientSlashAction.Mcp)
        val withMessages = emptySession + ClientSlashAction.Fork

        assertEquals("/new", SessionChatOverflowMenu.shortcut(SessionOverflowItem.NewSession, emptySession))
        assertNull(SessionChatOverflowMenu.shortcut(SessionOverflowItem.ForkSession, emptySession))
        assertEquals("/fork", SessionChatOverflowMenu.shortcut(SessionOverflowItem.ForkSession, withMessages))
        assertNull(SessionChatOverflowMenu.shortcut(SessionOverflowItem.RenameSession, withMessages))
    }
}
