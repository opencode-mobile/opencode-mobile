package dev.opencode.mobile.domain.serverhealth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerHealthActivityBuilderTest {
    private val start = 1_700_000_000_000L
    private val second = 1_000L
    private val end = start + 3_600_000L

    private fun state(
        value: ServerHealthConnectionState,
        at: Long,
    ) = ServerHealthEvent.state("p1", start + at * second, value)

    private fun failure(
        category: ServerHealthFailureCategory,
        at: Long,
        status: Int? = null,
    ) = ServerHealthEvent.failure(
        "p1",
        start + at * second,
        category,
        ServerHealthFailureDetail(request = "GET /api/event", httpStatus = status),
    )

    private fun failedCheck(
        category: ServerHealthFailureCategory,
        at: Long,
        status: Int? = null,
    ) = ServerHealthPing(
        profileId = "p1",
        atMs = start + at * second,
        latencyMs = null,
        failure = category,
        detail = ServerHealthFailureDetail(request = "GET /api/info", httpStatus = status),
    )

    private fun build(
        pings: List<ServerHealthPing> = emptyList(),
        events: List<ServerHealthEvent> = emptyList(),
    ) = ServerHealthActivityBuilder.build(pings, events, start, end)

    @Test
    fun consecutiveFailedChecksOfOneKindShareALine() {
        val entries =
            build(
                pings =
                    listOf(
                        failedCheck(ServerHealthFailureCategory.Timeout, 0),
                        failedCheck(ServerHealthFailureCategory.Timeout, 30),
                        failedCheck(ServerHealthFailureCategory.Timeout, 60),
                        ServerHealthPing("p1", start + 90 * second, 20, null),
                        failedCheck(ServerHealthFailureCategory.Timeout, 120),
                    ),
            )
        assertEquals(listOf(1, 3), entries.map { it.count })
        assertEquals(start, entries.last().firstAtMs)
        assertEquals(start + 60 * second, entries.last().lastAtMs)
        assertTrue(entries.all { it.kind == ServerHealthActivityKind.Check && it.category == ServerHealthFailureCategory.Timeout })
    }

    @Test
    fun aRunBreaksOnAnotherCategoryStatusOrALongGap() {
        val entries =
            build(
                pings =
                    listOf(
                        failedCheck(ServerHealthFailureCategory.Server, 0, 503),
                        failedCheck(ServerHealthFailureCategory.Server, 30, 503),
                        failedCheck(ServerHealthFailureCategory.Server, 60, 500),
                        failedCheck(ServerHealthFailureCategory.Auth, 90, 401),
                        failedCheck(ServerHealthFailureCategory.Auth, 300, 401),
                    ),
            )
        assertEquals(listOf(1, 1, 1, 2), entries.map { it.count })
        assertEquals(
            listOf(401, 401, 500, 503).map { ServerHealthActivityResult.Http(it) },
            entries.map { it.result },
        )
    }

    @Test
    fun repeatedStreamFailuresShareALineUntilLiveComesBack() {
        val entries =
            build(
                events =
                    listOf(
                        state(ServerHealthConnectionState.Live, 0),
                        failure(ServerHealthFailureCategory.Network, 100),
                        state(ServerHealthConnectionState.Reconnecting, 100),
                        failure(ServerHealthFailureCategory.Network, 110),
                        failure(ServerHealthFailureCategory.Network, 130),
                        state(ServerHealthConnectionState.Live, 140),
                        failure(ServerHealthFailureCategory.Network, 200),
                        state(ServerHealthConnectionState.Reconnecting, 201),
                    ),
            ).filter { it.kind == ServerHealthActivityKind.Stream }
        assertEquals(listOf(1, 3), entries.map { it.count })
        assertEquals(listOf(start + 200 * second, start + 100 * second), entries.map { it.firstAtMs })
        assertTrue(
            entries.all {
                it.fromState == ServerHealthConnectionState.Live && it.toState == ServerHealthConnectionState.Reconnecting
            },
        )
    }

    /** Same stored text as on iOS. */
    @Test
    fun aRowOfRepeatsCountsEveryAttemptFromTheFirst() {
        val detail = ServerHealthFailureDetail(request = "GET /api/event", httpStatus = 503)
        val row =
            ServerHealthEvent.failure(
                profileId = "p1",
                atMs = start + 30 * second,
                category = ServerHealthFailureCategory.Server,
                detail = detail,
                count = 4,
                firstAtMs = start + 8 * second,
            )
        assertEquals("""{"count":4,"first":${start + 8 * second},"request":"GET /api/event","status":503}""", row.detail)
        assertEquals(detail, row.failureDetail)
        val alone = build(events = listOf(row)).single()
        assertEquals(listOf(4L, start + 8 * second, start + 30 * second), listOf(alone.count.toLong(), alone.firstAtMs, alone.lastAtMs))
        val joined = build(events = listOf(failure(ServerHealthFailureCategory.Server, 1, 503), row)).single()
        assertEquals(listOf(5L, start + second, start + 30 * second), listOf(joined.count.toLong(), joined.firstAtMs, joined.lastAtMs))
    }

    @Test
    fun aStreamFailureOfAnotherKindStartsItsOwnLine() {
        val entries =
            build(
                events =
                    listOf(
                        state(ServerHealthConnectionState.Live, 0),
                        failure(ServerHealthFailureCategory.Heartbeat, 100),
                        state(ServerHealthConnectionState.Reconnecting, 100),
                        failure(ServerHealthFailureCategory.Auth, 105, 401),
                        state(ServerHealthConnectionState.AuthFailed, 105),
                    ),
            ).filter { it.kind == ServerHealthActivityKind.Stream }
        assertEquals(listOf(ServerHealthFailureCategory.Auth, ServerHealthFailureCategory.Heartbeat), entries.map { it.category })
        assertEquals(
            listOf(ServerHealthConnectionState.AuthFailed, ServerHealthConnectionState.Reconnecting),
            entries.map { it.toState },
        )
        assertEquals(
            listOf(ServerHealthActivityResult.Http(401), ServerHealthActivityResult.HeartbeatStall),
            entries.map { it.result },
        )
    }

    @Test
    fun aFailureTakesTheDropNotALaterStateChange() {
        val entries =
            build(
                events =
                    listOf(
                        state(ServerHealthConnectionState.Live, 0),
                        state(ServerHealthConnectionState.Reconnecting, 100),
                        ServerHealthEvent.state("p1", start + 100_500, ServerHealthConnectionState.Offline),
                        ServerHealthEvent.failure("p1", start + 100_600, ServerHealthFailureCategory.Network),
                    ),
            ).filter { it.kind == ServerHealthActivityKind.Stream }
        assertEquals(1, entries.size)
        assertEquals(ServerHealthConnectionState.Live, entries.single().fromState)
        assertEquals(ServerHealthConnectionState.Reconnecting, entries.single().toState)
    }

    @Test
    fun aDropWithoutAFailedAttemptStillGetsALine() {
        val entries = build(events = listOf(state(ServerHealthConnectionState.Live, 0), state(ServerHealthConnectionState.Offline, 50)))
        assertEquals(listOf(ServerHealthActivityKind.Stream, ServerHealthActivityKind.Live), entries.map { it.kind })
        assertNull(entries.first().category)
        assertFalse(entries.first().isFailure)
        assertEquals(ServerHealthConnectionState.Live, entries.first().fromState)
        assertEquals(ServerHealthConnectionState.Offline, entries.first().toState)
    }

    @Test
    fun liveLinesSayHowLongADropLasted() {
        val entries =
            build(
                events =
                    listOf(
                        state(ServerHealthConnectionState.Connecting, 0),
                        state(ServerHealthConnectionState.Live, 5),
                        state(ServerHealthConnectionState.Reconnecting, 100),
                        state(ServerHealthConnectionState.Offline, 110),
                        state(ServerHealthConnectionState.Live, 137),
                        state(ServerHealthConnectionState.Stopped, 200),
                        state(ServerHealthConnectionState.Connecting, 300),
                        state(ServerHealthConnectionState.Live, 301),
                    ),
            ).filter { it.kind == ServerHealthActivityKind.Live }
        assertEquals(listOf(null, 37 * second, null), entries.map { it.recoveryMs })
        assertEquals(
            listOf(ServerHealthConnectionState.Connecting, ServerHealthConnectionState.Offline, ServerHealthConnectionState.Connecting),
            entries.map { it.fromState },
        )
    }

    @Test
    fun stateBeforeTheRangeSetsWhereItStarts() {
        val entries =
            build(
                events =
                    listOf(
                        ServerHealthEvent.state("p1", start - 60 * second, ServerHealthConnectionState.Live),
                        state(ServerHealthConnectionState.Reconnecting, 10),
                        state(ServerHealthConnectionState.Live, 20),
                    ),
            )
        assertEquals(listOf(ServerHealthActivityKind.Live, ServerHealthActivityKind.Stream), entries.map { it.kind })
        assertEquals(10 * second, entries.first().recoveryMs)
    }

    @Test
    fun aDropFromBeforeTheRangeStillHasItsFullLength() {
        val entries =
            build(
                events =
                    listOf(
                        ServerHealthEvent.state("p1", start - 900 * second, ServerHealthConnectionState.Live),
                        ServerHealthEvent.state("p1", start - 600 * second, ServerHealthConnectionState.Reconnecting),
                        state(ServerHealthConnectionState.Live, 60),
                    ),
            )
        // Only the recovery is in the range: the drop itself gets no line here.
        assertEquals(listOf(ServerHealthActivityKind.Live), entries.map { it.kind })
        assertEquals(660 * second, entries.single().recoveryMs)
    }

    @Test
    fun anUnknownStartBeforeTheRangeGivesNoLength() {
        val closedBetween =
            build(
                events =
                    listOf(
                        ServerHealthEvent.state("p1", start - 900 * second, ServerHealthConnectionState.Live),
                        ServerHealthEvent.state("p1", start - 600 * second, ServerHealthConnectionState.Reconnecting),
                        ServerHealthEvent.state("p1", start - 500 * second, ServerHealthConnectionState.Stopped),
                        state(ServerHealthConnectionState.Live, 60),
                    ),
            )
        assertNull(closedBetween.single().recoveryMs)
        // The record starts during the outage: when live updates dropped is not known.
        val cutRecord =
            build(
                events =
                    listOf(
                        ServerHealthEvent.state("p1", start - 600 * second, ServerHealthConnectionState.Offline),
                        state(ServerHealthConnectionState.Live, 60),
                    ),
            )
        assertNull(cutRecord.single().recoveryMs)
    }

    @Test
    fun restartsCarryBothVersions() {
        val entries = build(events = listOf(ServerHealthEvent.restart("p1", start + 10, "2.2.5", "2.2.4")))
        assertEquals(
            listOf(
                ServerHealthActivityEntry(
                    kind = ServerHealthActivityKind.Restart,
                    firstAtMs = start + 10,
                    version = "2.2.5",
                    previousVersion = "2.2.4",
                    id = "restart-${start + 10}",
                ),
            ),
            entries,
        )
    }

    @Test
    fun linesAreNewestFirstWithUniqueIdsAndOutsideTheRangeDropped() {
        val entries =
            build(
                pings =
                    listOf(
                        failedCheck(ServerHealthFailureCategory.Timeout, 40),
                        failedCheck(ServerHealthFailureCategory.Network, -10),
                        failedCheck(ServerHealthFailureCategory.Network, 4_000),
                    ),
                events =
                    listOf(
                        state(ServerHealthConnectionState.Live, 0),
                        failure(ServerHealthFailureCategory.Server, 30),
                        failure(ServerHealthFailureCategory.Auth, 30, 401),
                        state(ServerHealthConnectionState.Reconnecting, 30),
                        ServerHealthEvent.restart("p1", start + 50 * second, "2", "1"),
                        state(ServerHealthConnectionState.Live, 50),
                    ),
            )
        assertEquals(
            listOf(
                ServerHealthActivityKind.Live,
                ServerHealthActivityKind.Restart,
                ServerHealthActivityKind.Check,
                ServerHealthActivityKind.Stream,
                ServerHealthActivityKind.Stream,
                ServerHealthActivityKind.Live,
            ),
            entries.map { it.kind },
        )
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        assertEquals(entries.map { it.firstAtMs }.sortedDescending(), entries.map { it.firstAtMs })
    }

    @Test
    fun filtersPickTheirLines() {
        val live = ServerHealthActivityEntry(ServerHealthActivityKind.Live, 1)
        val check = ServerHealthActivityEntry(ServerHealthActivityKind.Check, 2, category = ServerHealthFailureCategory.Timeout)
        val stream = ServerHealthActivityEntry(ServerHealthActivityKind.Stream, 3, category = ServerHealthFailureCategory.Network)
        val drop = ServerHealthActivityEntry(ServerHealthActivityKind.Stream, 4)
        val restart = ServerHealthActivityEntry(ServerHealthActivityKind.Restart, 5)
        val all = listOf(live, check, stream, drop, restart)
        assertEquals(all, all.filter(ServerHealthActivityFilter.All::matches))
        assertEquals(listOf(check, stream), all.filter(ServerHealthActivityFilter.Errors::matches))
        assertEquals(listOf(live, stream, drop), all.filter(ServerHealthActivityFilter.Connection::matches))
        assertEquals(listOf(restart), all.filter(ServerHealthActivityFilter.Restarts::matches))
    }

    @Test
    fun resultsFollowTheStatusThenTheCategory() {
        fun result(
            kind: ServerHealthActivityKind,
            category: ServerHealthFailureCategory,
            status: Int? = null,
        ) = ServerHealthActivityEntry(kind, 0, category = category, detail = ServerHealthFailureDetail(httpStatus = status)).result
        assertEquals(ServerHealthActivityResult.Http(503), result(ServerHealthActivityKind.Check, ServerHealthFailureCategory.Server, 503))
        assertEquals(ServerHealthActivityResult.Unhealthy, result(ServerHealthActivityKind.Check, ServerHealthFailureCategory.Server, 200))
        assertEquals(ServerHealthActivityResult.NoResponse, result(ServerHealthActivityKind.Check, ServerHealthFailureCategory.Timeout))
        assertEquals(ServerHealthActivityResult.NoConnection, result(ServerHealthActivityKind.Check, ServerHealthFailureCategory.Network))
        assertEquals(
            ServerHealthActivityResult.UnexpectedResponse,
            result(ServerHealthActivityKind.Check, ServerHealthFailureCategory.Other, 200),
        )
        assertEquals(ServerHealthActivityResult.StreamEnded, result(ServerHealthActivityKind.Stream, ServerHealthFailureCategory.Server))
        assertEquals(ServerHealthActivityResult.HeartbeatStall, result(ServerHealthActivityKind.Stream, ServerHealthFailureCategory.Heartbeat))
        assertNull(ServerHealthActivityEntry(ServerHealthActivityKind.Live, 0).result)
    }

    @Test
    fun summaryIsEmptyWhenTheRecordDisagreesWithTheStatus() {
        val events = listOf(state(ServerHealthConnectionState.Live, 0))
        assertEquals(
            ServerHealthSummary.None,
            ServerHealthSummary.build(ServerHealthConnectionState.Offline, emptyList(), events, emptyList()),
        )
        assertEquals(
            ServerHealthSummary(sinceMs = start),
            ServerHealthSummary.build(ServerHealthConnectionState.Live, emptyList(), events, emptyList()),
        )
    }

    @Test
    fun summaryNamesTheFailureBehindATroubledStatus() {
        val events =
            listOf(
                state(ServerHealthConnectionState.Live, 0),
                failure(ServerHealthFailureCategory.Auth, 100, 401),
                state(ServerHealthConnectionState.AuthFailed, 100),
            )
        val pings = listOf(failedCheck(ServerHealthFailureCategory.Auth, 90, 401), failedCheck(ServerHealthFailureCategory.Auth, 120, 401))
        val summary = ServerHealthSummary.build(ServerHealthConnectionState.AuthFailed, pings, events, build(pings, events))
        assertEquals(start + 100 * second, summary.sinceMs)
        assertEquals(ServerHealthFailureCategory.Auth, summary.cause?.category)
        assertEquals(1, summary.failedChecksSince)
    }
}
