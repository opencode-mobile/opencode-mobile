package dev.opencode.mobile.domain.serverhealth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset

class ServerHealthReportTextTest {
    /** 2026-03-02 09:41:00 UTC. */
    private val now = 1_772_444_460_000L
    private val second = 1_000L

    private fun context(
        masks: Boolean = true,
        zone: ZoneId = ZoneOffset.UTC,
    ) = ServerHealthReportText.Context(
        appVersion = "1.6.1",
        address = "studio.example.com:4096",
        protocolLabel = "API v2",
        serverVersion = "2.2.5",
        zone = zone,
        masksAddress = masks,
        redact = { it.replace("studio.example.com:4096", "[REDACTED-HOST]") },
    )

    private val stopped = ServerHealthReportText.Live(ServerHealthConnectionState.Stopped, null, null, null)

    @Test
    fun aFailedCheckRunIsOneLine() {
        val entry =
            ServerHealthActivityEntry(
                kind = ServerHealthActivityKind.Check,
                firstAtMs = now - 120 * second,
                lastAtMs = now - 60 * second,
                count = 3,
                category = ServerHealthFailureCategory.Timeout,
                detail = ServerHealthFailureDetail(request = "GET /api/info", error = "SocketTimeoutException: timeout"),
            )
        assertEquals(
            "2026-03-02 09:39:00  check   timeout   GET /api/info  no response  SocketTimeoutException: timeout" +
                "  x3 (to 2026-03-02 09:40:00)",
            ServerHealthReportText.line(entry, context()),
        )
    }

    @Test
    fun linesForEveryKind() {
        val stream =
            ServerHealthActivityEntry(
                kind = ServerHealthActivityKind.Stream,
                firstAtMs = now,
                category = ServerHealthFailureCategory.Auth,
                detail = ServerHealthFailureDetail(request = "GET /api/event", httpStatus = 401),
                fromState = ServerHealthConnectionState.Live,
                toState = ServerHealthConnectionState.AuthFailed,
            )
        assertEquals(
            "2026-03-02 09:41:00  stream  auth      GET /api/event  HTTP 401  state live → auth failed",
            ServerHealthReportText.line(stream, context()),
        )
        val drop =
            ServerHealthActivityEntry(
                kind = ServerHealthActivityKind.Stream,
                firstAtMs = now,
                fromState = ServerHealthConnectionState.Live,
                toState = ServerHealthConnectionState.Offline,
            )
        assertEquals(
            "2026-03-02 09:41:00  stream  -         live updates dropped  state live → offline",
            ServerHealthReportText.line(drop, context()),
        )
        val live =
            ServerHealthActivityEntry(
                kind = ServerHealthActivityKind.Live,
                firstAtMs = now,
                fromState = ServerHealthConnectionState.Reconnecting,
                toState = ServerHealthConnectionState.Live,
                recoveryMs = 37_000,
            )
        assertEquals(
            "2026-03-02 09:41:00  state   -         live again, back in 37 s  state reconnecting → live",
            ServerHealthReportText.line(live, context()),
        )
        val restart =
            ServerHealthActivityEntry(ServerHealthActivityKind.Restart, now, version = "2.2.5", previousVersion = "2.2.4")
        assertEquals(
            "2026-03-02 09:41:00  restart -         opencode 2.2.4 → 2.2.5",
            ServerHealthReportText.line(restart, context()),
        )
        val old = ServerHealthActivityEntry(ServerHealthActivityKind.Check, now, category = ServerHealthFailureCategory.Network)
        assertEquals(
            "2026-03-02 09:41:00  check   network   health check  no connection",
            ServerHealthReportText.line(old, context()),
        )
    }

    @Test
    fun aRestartLineShowsAnArrowOnlyWhenTheVersionMayHaveChanged() {
        fun line(
            previous: String?,
            version: String?,
        ) = ServerHealthReportText.line(
            ServerHealthActivityEntry(ServerHealthActivityKind.Restart, now, version = version, previousVersion = previous),
            context(),
        )

        val prefix = "2026-03-02 09:41:00  restart -         opencode"
        assertEquals("$prefix 2.2.5", line(previous = "2.2.5", version = "2.2.5"))
        assertEquals("$prefix ? → 2.2.5", line(previous = null, version = "2.2.5"))
        assertEquals("$prefix 2.2.4 → ?", line(previous = "2.2.4", version = null))
        assertEquals("$prefix ? → ?", line(previous = null, version = null))
    }

    @Test
    fun theAddressIsMaskedInTheServerLineAndInErrorText() {
        val entry =
            ServerHealthActivityEntry(
                kind = ServerHealthActivityKind.Stream,
                firstAtMs = now,
                category = ServerHealthFailureCategory.Network,
                detail = ServerHealthFailureDetail(request = "GET /api/event", error = "Failed to connect to studio.example.com:4096"),
            )
        assertEquals(
            listOf(
                "OpenCode Mobile 1.6.1 · server health event",
                "Server: [REDACTED-HOST] · API v2 · opencode 2.2.5",
                "2026-03-02 09:41:00  stream  network   GET /api/event  no connection  Failed to connect to [REDACTED-HOST]",
            ).joinToString("\n"),
            ServerHealthReportText.event(entry, context()),
        )
        val open = ServerHealthReportText.event(entry, context(masks = false))
        assertTrue(open.contains("Server: studio.example.com:4096 · API v2"))
        assertTrue(open.contains("Failed to connect to studio.example.com:4096"))
    }

    @Test
    fun errorTextIsLeftOutWhileTheValuesToHideAreUnknown() {
        val entry =
            ServerHealthActivityEntry(
                kind = ServerHealthActivityKind.Check,
                firstAtMs = now,
                category = ServerHealthFailureCategory.Network,
                detail = ServerHealthFailureDetail(request = "GET /api/info", error = "Unable to resolve host \"studio.example.com\""),
            )
        val unknown = context().copy(redact = null)
        assertEquals(
            "2026-03-02 09:41:00  check   network   GET /api/info  no connection  [error text withheld]",
            ServerHealthReportText.line(entry, unknown),
        )
        // Not masking is the only way to get the text as stored.
        assertTrue(ServerHealthReportText.line(entry, unknown.copy(masksAddress = false)).contains("studio.example.com"))
    }

    @Test
    fun aHostCutByTheLengthLimitDoesNotSurviveInPart() {
        val long = "Failed to connect: " + "retry ".repeat(45) + "studio.example.com:4096"
        val stored = ServerHealthFailureDetail.of(error = long).error!!
        assertEquals(ServerHealthFailureDetail.MAX_ERROR_LENGTH, stored.length)
        assertTrue(stored.endsWith(" studio.exa…"))

        val copied = ServerHealthReportText.errorText(stored, context())
        assertFalse(copied.contains("studio"))
        assertTrue(copied.endsWith("retry …"))
        // Text under the limit is whole and keeps its last word.
        assertEquals("lost [REDACTED-HOST]", ServerHealthReportText.errorText("lost studio.example.com:4096", context()))
        assertEquals("…", ServerHealthReportText.errorText("x".repeat(300), context()))
    }

    /** Same texts and lengths as on iOS. */
    @Test
    fun aCutNeverSplitsAnEmojiAndStaysUnderTheLimit() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"

        fun stored(text: String) = ServerHealthFailureDetail.of(error = text).error!!
        assertEquals("a".repeat(298) + "…", stored("a".repeat(298) + "\uD83D\uDE00" + "b"))
        assertEquals("a".repeat(293) + "…", stored("a".repeat(293) + family + "b"))
        assertEquals("a".repeat(291) + family + "…", stored("a".repeat(291) + family + "bb"))
        // Exactly at the limit is whole.
        assertEquals("a".repeat(292) + family, stored("a".repeat(292) + family))
        // A cut before an emoji still loses its last word in a copied report.
        val cut = stored("lost studio " + "x".repeat(281) + family + "b")
        assertEquals(294, cut.length)
        assertEquals("lost studio …", ServerHealthReportText.errorText(cut, context()))
    }

    @Test
    fun aRangeReportListsTheNumbersThenTheEvents() {
        val hourStart = now - ServerHealthRange.Hour.durationMs
        val pings =
            listOf(
                ServerHealthPing("p1", hourStart + 60 * second, 40, null, pid = 1, version = "2.2.5"),
                ServerHealthPing("p1", hourStart + 90 * second, 60, null, pid = 1, version = "2.2.5"),
                ServerHealthPing(
                    "p1",
                    now - 60 * second,
                    null,
                    ServerHealthFailureCategory.Server,
                    detail = ServerHealthFailureDetail(request = "GET /api/info", httpStatus = 503),
                ),
            )
        val dropAt = now - 30 * 60 * second
        val events =
            listOf(
                ServerHealthEvent.state("p1", hourStart, ServerHealthConnectionState.Live),
                ServerHealthEvent.failure(
                    "p1",
                    dropAt,
                    ServerHealthFailureCategory.Heartbeat,
                    ServerHealthFailureDetail(request = "GET /api/event"),
                ),
                ServerHealthEvent.state("p1", dropAt, ServerHealthConnectionState.Reconnecting),
                ServerHealthEvent.state("p1", dropAt + 37 * second, ServerHealthConnectionState.Live),
            )
        val report = ServerHealthReportBuilder.build(pings, events, now, ServerHealthRange.Hour)
        val text =
            ServerHealthReportText.range(
                report = report,
                live = ServerHealthReportText.Live(ServerHealthConnectionState.Live, dropAt + 37 * second, 1, 1),
                context = context(zone = ZoneOffset.ofTotalSeconds(-12_600)),
            )
        assertEquals(
            listOf(
                "OpenCode Mobile 1.6.1 · server health report",
                "Server: [REDACTED-HOST] · API v2 · opencode 2.2.5",
                "Range: last 1 h, to 2026-03-02 06:11:00 -03:30",
                "State: live since 2026-03-02 05:41:37 · 1 of 1 event streams live",
                "Uptime 99.0% of 1 h 0 m measured · 1 reconnects · 1 of 3 checks failed",
                "Latency median 40 ms · p95 60 ms",
                "Failures: heartbeat 1, server 1",
                "Restarts: 0",
                "",
                "Events, newest first",
                "2026-03-02 06:10:00  check   server    GET /api/info  HTTP 503",
                "2026-03-02 05:41:37  state   -         live again, back in 37 s  state reconnecting → live",
                "2026-03-02 05:41:00  stream  heartbeat GET /api/event  no heartbeat or data for 45 s  state live → reconnecting",
                "2026-03-02 05:11:00  state   -         live  state not measuring → live",
            ).joinToString("\n"),
            text,
        )
    }

    @Test
    fun anEmptyRangeSaysSoAndACappedOneSaysHowMany() {
        val empty = ServerHealthReportBuilder.build(emptyList(), emptyList(), now, ServerHealthRange.Day)
        val text = ServerHealthReportText.range(empty, stopped, context())
        assertTrue(text.contains("State: not measuring\n"))
        assertTrue(text.contains("Uptime — of 0.0 s measured"))
        assertTrue(text.endsWith("Failures: none\nRestarts: 0\n\nEvents, newest first\n(none)"))

        val pings = (0 until 120).map { ServerHealthPing("p1", now - it * 120 * second, null, ServerHealthFailureCategory.Timeout) }
        val capped = ServerHealthReportBuilder.build(pings, emptyList(), now, ServerHealthRange.Day)
        assertTrue(
            ServerHealthReportText.range(capped, stopped, context()).contains("Events, newest first (latest 100 of 120)\n"),
        )
    }

    @Test
    fun durationsAndPercentsMatchTheScreenFormat() {
        assertEquals("4.2 s", ServerHealthReportText.duration(4_250))
        assertEquals("42 s", ServerHealthReportText.duration(42_900))
        assertEquals("12 m", ServerHealthReportText.duration(12 * 60_000L))
        assertEquals("2 h 18 m", ServerHealthReportText.duration(138 * 60_000L))
        assertEquals("3 d 4 h", ServerHealthReportText.duration(76 * 3_600_000L))
        assertEquals("99.97%", ServerHealthReportText.percent(99.97))
        assertEquals("100.0%", ServerHealthReportText.percent(100.0))
        assertEquals("+01:00", ServerHealthReportText.offset(now, ZoneId.of("Europe/Berlin")))
    }
}
