import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct PushOpenSequenceTests {
    static func request(profileID: String, sessionID: String? = "ses_b", directory: String? = "/Users/example/project") -> PushOpenRequest {
        PushOpenRequest(profileID: profileID, sessionID: sessionID, directory: directory, title: "Title")
    }

    @Test func aTapForAnotherServer_opensItsSessionOnceThatServerIsActive() {
        let sequence = PushOpenSequence()
        let request = Self.request(profileID: "other")

        #expect(sequence.start(request, activeProfileID: "active", savedProfileIDs: ["active", "other"]) == .switched)
        // Home still shows the previous server, or loads it first on a cold launch.
        #expect(sequence.activeServerChanged(to: "active") == nil)
        #expect(sequence.activeServerChanged(to: nil) == nil)

        #expect(sequence.activeServerChanged(to: "other") == request)
        // Opens once: a later switch back to that server is not another tap.
        #expect(sequence.activeServerChanged(to: "other") == nil)

        let session = PushOpenSequence.session(for: request, openSessionIDs: [])
        #expect(session?.id == "ses_b")
        #expect(session?.directory == "/Users/example/project")
    }

    @Test func aTapForTheActiveServer_opensWithoutWaiting() {
        let sequence = PushOpenSequence()

        #expect(sequence.start(Self.request(profileID: "active"), activeProfileID: "active", savedProfileIDs: ["active"]) == .active)
        #expect(sequence.awaitingSwitch == nil)
    }

    @Test func aTapForARemovedServer_waitsForNothing() {
        let sequence = PushOpenSequence()

        #expect(sequence.start(Self.request(profileID: "gone"), activeProfileID: "active", savedProfileIDs: ["active"]) == .missing)
        #expect(sequence.awaitingSwitch == nil)
    }

    @Test func noSessionOpens_withoutASessionOrFolder_orWhenItIsAlreadyOpen() {
        #expect(PushOpenSequence.session(for: Self.request(profileID: "a", sessionID: nil), openSessionIDs: []) == nil)
        #expect(PushOpenSequence.session(for: Self.request(profileID: "a", directory: ""), openSessionIDs: []) == nil)
        #expect(PushOpenSequence.session(for: Self.request(profileID: "a"), openSessionIDs: ["ses_b"]) == nil)
    }
}
