import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite
struct WorldSignalsTests {
    @Test func profileSwitched_marksStale() {
        #expect(WorldSignal.profileSwitched.marksStale)
        #expect(WorldSignal.backgroundStop.marksStale)
        #expect(WorldSignal.pathLost.marksStale)
        #expect(!WorldSignal.foreground.marksStale)
        #expect(!WorldSignal.background.marksStale)
    }

    /// #1263: REST never waits for SSE liveness. It only needs the app not stopped, a network
    /// path, and credentials the stream has not seen rejected. Grace counts.
    @Test func canAttemptRest_ignoresLeaseLiveness() {
        let connected = LiveConnectionSnapshot(
            connectionState: .connected,
            requiredTargets: ["api/event"],
            liveTargets: ["api/event"]
        )
        let connecting = LiveConnectionSnapshot(
            connectionState: .connecting,
            requiredTargets: ["api/event"],
            liveTargets: []
        )
        let reconnecting = LiveConnectionSnapshot(
            connectionState: .reconnecting,
            requiredTargets: ["api/event"],
            liveTargets: []
        )
        let connectedWithoutLeases = LiveConnectionSnapshot(connectionState: .connected)
        let partialV1 = LiveConnectionSnapshot(
            connectionState: .connected,
            requiredTargets: ["global/event", "event:/repo"],
            liveTargets: ["global/event"]
        )
        let fullyLiveV1 = LiveConnectionSnapshot(
            connectionState: .connected,
            requiredTargets: ["global/event", "event:/repo"],
            liveTargets: ["global/event", "event:/repo"]
        )

        let authFailed = LiveConnectionSnapshot(connectionState: .authFailed, requiredTargets: ["api/event"])

        #expect(!canAttemptRest(occupancy: .stopped, snapshot: connected))
        #expect(canAttemptRest(occupancy: .grace, snapshot: connected))
        #expect(canAttemptRest(occupancy: .active, snapshot: connecting))
        #expect(canAttemptRest(occupancy: .active, snapshot: reconnecting))
        #expect(canAttemptRest(occupancy: .active, snapshot: connectedWithoutLeases))
        #expect(canAttemptRest(occupancy: .active, snapshot: partialV1))
        #expect(!canAttemptRest(occupancy: .active, snapshot: connected, pathReady: false))
        #expect(!canAttemptRest(occupancy: .active, snapshot: authFailed))
        #expect(!partialV1.isFullyLive)
        #expect(connected.isFullyLive)
        #expect(fullyLiveV1.isFullyLive)
        // Coverage is per directory: a v1 project stream covers its own directory only.
        #expect(partialV1.isCoveredLive(directory: "/other"))
        #expect(!partialV1.isCoveredLive(directory: "/repo"))
        #expect(fullyLiveV1.isCoveredLive(directory: "/repo"))
        #expect(connected.isCoveredLive(directory: "/repo"))
    }
}
