package dev.opencode.mobile.domain.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class HomeNeedsInputTest {
    @Test
    fun roots_rollAChildRequestUpToItsRoot() {
        val parents = mapOf("child" to "root", "root" to "root", "other" to "other")

        val roots = HomeNeedsInput.roots(listOf("child", "other", "child"), parents::get)

        assertEquals(setOf("root", "other"), roots.rootIds)
        assertEquals(emptyList<String>(), roots.unresolvedIds)
    }

    @Test
    fun roots_unknownIdCountsAsItsOwnRootAndIsReported() {
        val roots = HomeNeedsInput.roots(listOf("unknown"), rootOf = { null })

        assertEquals(setOf("unknown"), roots.rootIds)
        assertEquals(listOf("unknown"), roots.unresolvedIds)
    }

    @Test
    fun watchedDirectories_onlyThoseWithRunningRecentOrWaitingSessions() {
        val now = 1_785_967_200_000L
        val hour = TimeUnit.HOURS.toMillis(1)

        data class Row(
            val directory: String,
            val facts: RecentsRowFacts,
        )

        val rows =
            listOf(
                Row("/recent", RecentsRowFacts("a", updatedAtEpochMs = now - hour)),
                Row("/running", RecentsRowFacts("b", updatedAtEpochMs = now - 100 * hour, isRunning = true)),
                Row("/waiting", RecentsRowFacts("c", updatedAtEpochMs = now - 100 * hour, needsInput = true)),
                Row("/old", RecentsRowFacts("d", updatedAtEpochMs = now - 100 * hour, isUnseenFinish = true)),
            )

        val watched =
            HomeNeedsInput.watchedDirectories(rows, { it.directory }, { "" }, { it.facts }, windowHours = 24, nowEpochMs = now)

        assertEquals(setOf("/recent", "/running", "/waiting"), watched)
    }

    @Test
    fun watchedDirectories_rowWithoutDirectoryUsesItsProjectFolder() {
        val now = 1_785_967_200_000L

        data class Row(
            val directory: String?,
            val projectFolder: String,
        )

        val rows = listOf(Row(null, "/repo"), Row("  ", "/other"), Row("", ""))

        val watched =
            HomeNeedsInput.watchedDirectories(
                rows,
                { it.directory },
                { it.projectFolder },
                { RecentsRowFacts("a", updatedAtEpochMs = now) },
                windowHours = 24,
                nowEpochMs = now,
            )

        assertEquals(setOf("/repo", "/other"), watched)
    }

    @Test
    fun watchedDirectories_pathsThatDifferOnlyInFormAreWatchedOnce() {
        val now = 1_785_967_200_000L

        val watched =
            HomeNeedsInput.watchedDirectories(
                listOf("/repo/", "/repo", "/repo/./src/..", "/repo/src"),
                { it },
                { "" },
                { RecentsRowFacts("a", updatedAtEpochMs = now) },
                windowHours = 24,
                nowEpochMs = now,
            )

        assertEquals(setOf("/repo/", "/repo/src"), watched)
    }
}
