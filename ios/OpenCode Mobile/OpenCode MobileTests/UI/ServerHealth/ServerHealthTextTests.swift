import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite struct ServerHealthTextTests {
    @Test @MainActor func quickViewCountsReconnectsOnceSomethingWasMeasured() {
        func label(_ reconnects: Int?) -> String? {
            ServerHealthQuickView(state: .live, currentPingMs: 20, reconnects: reconnects).reconnectsLabel?.resolved
        }
        #expect(label(1) == "1 reconnect in 24 h")
        #expect(label(28) == "28 reconnects in 24 h")
        #expect(label(nil) == nil)
    }

    @Test func reconnectsSummaryPluralises() {
        let one = 1
        let three = 3
        #expect(String(localized: "server_health.reconnects_summary", defaultValue: "\(one) reconnects") == "1 reconnect")
        #expect(String(localized: "server_health.reconnects_summary", defaultValue: "\(three) reconnects") == "3 reconnects")
    }

    @Test @MainActor func statusCopyAndProtocolLabels() {
        #expect(ServerHealthText.status(.live).resolved == "Live")
        #expect(ServerHealthText.status(.authFailed).resolved == "Auth failed")
        #expect(ServerHealthText.status(.stopped).resolved == "Not measuring")
        #expect(ServerHealthText.protocolLabel(.v1) == "API v1")
        #expect(ServerHealthText.protocolLabel(.v2) == "API v2")
        #expect(ServerHealthText.protocolLabel(nil) == nil)
        #expect(ServerHealthText.milliseconds(23) == "23 ms")
        #expect(ServerHealthText.milliseconds(nil) == "—")
    }

    @Test(arguments: [
        ("2.2.5", "2.2.5", "2.2.5"),
        ("2.2.4", "2.2.5", "2.2.4 → 2.2.5"),
        (nil, "2.2.5", "— → 2.2.5"),
        ("2.2.4", nil, "2.2.4 → —"),
        (nil, nil, nil)
    ] as [(String?, String?, String?)])
    @MainActor func aRestartShowsAnArrowOnlyWhenTheVersionMayHaveChanged(previous: String?, version: String?, expected: String?) {
        let entry = ServerHealthActivityEntry(kind: .restart, firstAtMs: 0, version: version, previousVersion: previous)
        #expect(ServerHealthActivityText.versionChange(entry) == expected)
        #expect(ServerHealthActivityText.title(entry) == "Server restarted")
        #expect(ServerHealthActivityText.subtitle(entry) == expected ?? "Health check")
    }
}
