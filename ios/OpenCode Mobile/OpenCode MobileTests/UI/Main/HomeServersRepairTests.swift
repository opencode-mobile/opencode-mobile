import Foundation
import Testing
@testable import OpenCode_Mobile

struct HomeServersRepairTests {
    private let active = ConnectionProfile(
        baseURL: "http://192.168.1.2:4096/",
        username: "opencode",
        password: "",
        id: "mini-id"
    )

    @Test func activeServerWhoseSignInFailed_offersRepair() {
        var state = HomeUiState()
        state.servers.active = active
        state.liveConnectionStatus = .authFailed
        #expect(state.activeServerSignInFailed)
    }

    @Test func otherLiveStates_doNotOfferRepair() {
        var state = HomeUiState()
        state.servers.active = active
        for status: SessionConnectionStatus in [.live, .connecting, .offline] {
            state.liveConnectionStatus = status
            #expect(state.activeServerSignInFailed == false, "\(status)")
        }
    }

    @Test func noActiveServer_doesNotOfferRepair() {
        var state = HomeUiState()
        state.liveConnectionStatus = .authFailed
        #expect(state.activeServerSignInFailed == false)
    }
}
