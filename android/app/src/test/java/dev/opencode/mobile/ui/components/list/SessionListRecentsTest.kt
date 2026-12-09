package dev.opencode.mobile.ui.components

import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.theme.LetterAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** The Recents style's end row, header link and empty state (#1217). */
class SessionListRecentsTest {
    private val now = 1_785_967_200_000L
    private val hour = TimeUnit.HOURS.toMillis(1)

    @Test
    fun overflow_linkOnlyWhenTheRowEndsBehindTheDock() {
        // 1000 px list, 200 px dock: rows ending at or above 800 stay clear of it.
        assertFalse(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 600, viewportHeight = 1000, dockHeight = 200))
        assertFalse(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 800, viewportHeight = 1000, dockHeight = 200))
        assertTrue(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 801, viewportHeight = 1000, dockHeight = 200))
        assertTrue(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 2400, viewportHeight = 1000, dockHeight = 200))
    }

    @Test
    fun overflow_aRowNotLaidOutIsFarDown() {
        assertTrue(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = null, viewportHeight = 1000, dockHeight = 200))
    }

    @Test
    fun overflow_noLinkBeforeTheListIsMeasured() {
        assertFalse(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = null, viewportHeight = 0, dockHeight = 200))
        assertFalse(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 900, viewportHeight = 0, dockHeight = 0))
    }

    @Test
    fun overflow_noDockLeavesTheWholeViewport() {
        assertFalse(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 1000, viewportHeight = 1000, dockHeight = 0))
        assertTrue(SessionListRecentsOverflow.headerShowsAllSessions(rowBottom = 1001, viewportHeight = 1000, dockHeight = 0))
    }

    @Test
    fun earlierRows_newestOldSessionsOutsideTheWindow() {
        val rows =
            listOf(
                session("in-window", hoursAgo = 2),
                session("old-a", hoursAgo = 30),
                session("old-b", hoursAgo = 50),
                session("old-running", hoursAgo = 40, status = SessionListStatus.Running),
                session("old-c", hoursAgo = 70),
                session("old-d", hoursAgo = 90),
            )

        assertEquals(listOf("old-a", "old-b", "old-c"), recentsEarlierRows(rows, windowHours = 24, clockEpochMs = now).map { it.id })
    }

    @Test
    fun earlierIndices_startAfterTheRecentHeaderPlaceholderAndEarlierHeader() {
        val earlier = listOf(session("a", 30), session("b", 40))

        // 0 Recent header, 1 placeholder, 2 Earlier header, 3 a, 4 b, 5 All sessions.
        assertEquals(listOf("a", "b"), recentsEarlierAtItemIndices(earlier, listOf(5, 4, 3, 2, 1, 0)).map { it.id })
        assertEquals(emptyList<SessionListSession>(), recentsEarlierAtItemIndices(emptyList(), listOf(0, 1, 2)))
    }

    private fun session(
        id: String,
        hoursAgo: Long,
        status: SessionListStatus = SessionListStatus.Idle,
    ) = SessionListSession(
        id = id,
        title = id,
        worktree = "/Users/example/project",
        letter = 'P',
        letterAccent = LetterAccent.Teal,
        subtitle = "/Users/example/project",
        status = status,
        caption = UiText.verbatim(""),
        updatedAtEpochMs = now - hoursAgo * hour,
    )
}
