package dev.opencode.mobile.ui.main

import dev.opencode.mobile.domain.home.HomeProjectGrouping
import dev.opencode.mobile.domain.home.HomeSessionLadderKind
import dev.opencode.mobile.domain.session.SessionBusyStatus
import dev.opencode.mobile.domain.session.SessionIdleOutcome
import dev.opencode.mobile.domain.session.SessionSummary
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.OpenCodeListItemStatusTone
import dev.opencode.mobile.ui.components.RECENTS_SECTION_ID
import dev.opencode.mobile.ui.components.SessionListStatus
import dev.opencode.mobile.ui.components.recentsFacts
import dev.opencode.mobile.ui.components.recentsSections
import dev.opencode.mobile.ui.components.toListItemStatus
import dev.opencode.mobile.ui.text.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Needs input and Recents on Home rows (#1217). */
class RecentsHomeRowsTest {
    private val now = 1_785_967_200_000L

    @Test
    fun needsInput_outranksRunningReadyAndUnread() {
        listOf(
            SessionSummary(id = "s", title = "t", busyStatus = SessionBusyStatus.Running),
            SessionSummary(id = "s", title = "t", busyStatus = SessionBusyStatus.Retrying(1)),
            SessionSummary(id = "s", title = "t", isReady = true),
            SessionSummary(id = "s", title = "t", unreadOutcome = SessionIdleOutcome.Succeeded),
            SessionSummary(id = "s", title = "t"),
        ).forEach { summary ->
            assertEquals(SessionListStatus.NeedsInput, summary.toSessionListStatus(hasPendingPermission = true))
        }
        assertEquals(
            SessionListStatus.Running,
            SessionSummary(id = "s", title = "t", busyStatus = SessionBusyStatus.Running).toSessionListStatus(),
        )
    }

    @Test
    fun needsInput_isAttentionAndReadsNeedsInput() {
        assertTrue(SessionListStatus.NeedsInput.needsAttention)
        assertFalse(SessionListStatus.NeedsInput.isUnreadFinish)
        val status = SessionListStatus.NeedsInput.toListItemStatus(text = EnglishStrings)
        assertEquals("Needs input", status.text)
        assertEquals(OpenCodeListItemStatusTone.Warning, status.tone)
    }

    @Test
    fun homeRows_markNeedsInputAndKeepTheRunUnderneath() {
        val sections =
            listOf(
                section(
                    "/repo",
                    SessionSummary(id = "busy", title = "Busy", updatedAtEpochMs = now, busyStatus = SessionBusyStatus.Running),
                    SessionSummary(id = "idle", title = "Idle", updatedAtEpochMs = now - 1, idleAtEpochMs = now - 5, isReady = true),
                ),
            )
        val rows =
            homeSessionListSessions(
                HomeProjectGrouping.group(sections.map { it.worktree }, emptyMap()),
                sections,
                needsInputIds = setOf("busy"),
                removedFromRecentsIds = setOf("idle"),
            ).associateBy { it.id }

        val busy = rows.getValue("busy")
        assertEquals(SessionListStatus.NeedsInput, busy.status)
        assertTrue(busy.isBusy)
        assertTrue(busy.recentsFacts().needsInput)
        assertTrue(busy.recentsFacts().isRunning)

        val idle = rows.getValue("idle")
        assertEquals(SessionListStatus.Ready, idle.status)
        assertTrue(idle.isUnseenFinish)
        assertEquals(now - 5, idle.finishedAtEpochMs)
        assertTrue(idle.removedFromRecents)
        assertFalse(busy.removedFromRecents)
    }

    @Test
    fun recentsSections_oneRecentSectionWithoutRemovedRows() {
        val sections =
            listOf(
                section(
                    "/repo",
                    SessionSummary(id = "a", title = "A", updatedAtEpochMs = now - 1_000),
                    SessionSummary(id = "b", title = "B", updatedAtEpochMs = now - 2_000),
                ),
            )
        val rows = homeSessionListSessions(HomeProjectGrouping.group(listOf("/repo"), emptyMap()), sections)

        val recent = recentsSections(rows, windowHours = 24, clockEpochMs = now, removedIds = setOf("b"))

        assertEquals(1, recent.size)
        assertEquals(RECENTS_SECTION_ID, recent.single().id)
        assertEquals(HomeSessionLadderKind.Recent, recent.single().kind)
        assertEquals("Recent", recent.single().title.resolve(EnglishStrings))
        assertEquals(listOf("a"), recent.single().items.map { it.id })
        assertTrue(recentsSections(rows, 24, now, removedIds = setOf("a", "b")).isEmpty())
    }

    private fun section(
        worktree: String,
        vararg sessions: SessionSummary,
    ) = ProjectSectionUi(
        worktree = worktree,
        displayName = worktree,
        pathSubtitle = worktree,
        letter = 'P',
        letterAccent = LetterAccent.Violet,
        allSessions = sessions.toList(),
    )
}
