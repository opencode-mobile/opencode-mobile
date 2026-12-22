package dev.opencode.mobile.domain.event

import dev.opencode.mobile.domain.connection.ServerProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldSignalsTest {
    @Test
    fun profileSwitched_marksStale() {
        assertTrue(WorldSignal.ProfileSwitched.marksStale())
        assertTrue(WorldSignal.BackgroundStop.marksStale())
        assertTrue(WorldSignal.PathLost.marksStale())
        assertFalse(WorldSignal.Foreground.marksStale())
        assertFalse(WorldSignal.Background.marksStale())
    }

    @Test
    fun canAttemptRest_neverWaitsForLeases_butStopsWhenStoppedPathLostOrAuthFailed() {
        val connecting =
            LiveConnectionSnapshot(
                connectionState = EventStreamConnectionState.Connecting,
                requiredTargets = listOf("api/event"),
                liveTargets = emptyList(),
            )
        val partialV1 =
            LiveConnectionSnapshot(
                connectionState = EventStreamConnectionState.Connecting,
                requiredTargets = listOf("global/event", "event:/repo"),
                liveTargets = listOf("global/event"),
            )
        val authFailed = LiveConnectionSnapshot(connectionState = EventStreamConnectionState.AuthFailed)

        assertTrue(canAttemptRest(StreamOccupancy.Active, connecting))
        assertTrue(canAttemptRest(StreamOccupancy.Active, partialV1))
        assertTrue(canAttemptRest(StreamOccupancy.Grace, connecting))
        assertTrue(canAttemptRest(StreamOccupancy.Active, LiveConnectionSnapshot()))
        assertFalse(canAttemptRest(StreamOccupancy.Stopped, connecting))
        assertFalse(canAttemptRest(StreamOccupancy.Active, connecting, pathReady = false))
        assertFalse(canAttemptRest(StreamOccupancy.Active, authFailed))
        assertFalse(partialV1.isFullyLive())
    }

    @Test
    fun coveringTarget_v1UsesTheDirectoryLeaseAndFallsBackToGlobal() {
        val v1 =
            LiveConnectionSnapshot(
                config =
                    LiveConnectionConfig(
                        profileId = "p",
                        connectionIdentity = "c",
                        protocol = ServerProtocol.V1,
                        directories = listOf("/repo", "/other/"),
                    ),
                requiredTargets = listOf("global/event", "event:/repo", "event:/other/"),
                liveTargets = listOf("global/event", "event:/other/"),
            )
        assertEquals("event:/repo", v1.coveringTarget("/repo"))
        assertEquals("event:/other/", v1.coveringTarget("/other"))
        assertEquals("global/event", v1.coveringTarget("/repo/.worktrees/feature"))
        assertFalse(v1.isCovered("/repo"))
        assertTrue(v1.isCovered("/other"))
        assertTrue(v1.isCovered("/elsewhere"))
    }

    @Test
    fun coveringTarget_v2IsTheOneStream() {
        val v2 =
            LiveConnectionSnapshot(
                config =
                    LiveConnectionConfig(
                        profileId = "p",
                        connectionIdentity = "c",
                        protocol = ServerProtocol.V2,
                        directories = listOf("/repo"),
                    ),
                requiredTargets = listOf("api/event"),
                liveTargets = listOf("api/event"),
            )
        assertEquals("api/event", v2.coveringTarget("/repo"))
        assertEquals("api/event", v2.coveringTarget("/anything"))
        assertTrue(v2.isCovered("/anything"))
        // Without a config the required targets stand in for it.
        assertEquals("api/event", LiveConnectionSnapshot(requiredTargets = listOf("api/event")).coveringTarget("/x"))
        assertNull(LiveConnectionSnapshot().coveringTarget("/x"))
    }
}
