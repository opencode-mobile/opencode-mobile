import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite struct ServerHealthClassificationTests {
    private func body(_ json: String) -> Data { Data(json.utf8) }

    @Test func healthyCheckDecodesPidAndVersion() {
        let outcome = ServerHealthPingClassifier.classify(
            statusCode: 200,
            body: body(#"{"healthy":true,"version":"1.4.0","pid":4821}"#),
            latencyMs: 23
        )
        #expect(outcome == .success(latencyMs: 23, pid: 4821, version: "1.4.0"))
    }

    @Test func v2InfoBodyWithoutHealthyFlagIsHealthy() {
        let outcome = ServerHealthPingClassifier.classify(
            statusCode: 200,
            body: body(#"{"version":"2.1.0","pid":77,"paths":{"tmp":"/tmp/example"}}"#),
            latencyMs: 12
        )
        #expect(outcome == .success(latencyMs: 12, pid: 77, version: "2.1.0"))
    }

    private func category(_ outcome: ServerHealthPingOutcome?) -> ServerHealthFailureCategory? {
        guard case let .failure(category, _) = outcome else { return nil }
        return category
    }

    private func detail(_ outcome: ServerHealthPingOutcome?) -> ServerHealthFailureDetail? {
        guard case let .failure(_, detail) = outcome else { return nil }
        return detail
    }

    @Test func checkFailuresByStatusAndBody() {
        let ok = body(#"{"healthy":true}"#)
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 401, body: ok, latencyMs: 5)) == .auth)
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 403, body: ok, latencyMs: 5)) == .auth)
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 500, body: ok, latencyMs: 5)) == .server)
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 503, body: ok, latencyMs: 5)) == .server)
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 404, body: ok, latencyMs: 5)) == .other)
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 302, body: ok, latencyMs: 5)) == .other)
        #expect(
            category(ServerHealthPingClassifier.classify(statusCode: 200, body: body(#"{"healthy":false}"#), latencyMs: 5)) == .server
        )
        #expect(category(ServerHealthPingClassifier.classify(statusCode: 200, body: body("<html>"), latencyMs: 5)) == .other)
    }

    @Test func checkTransportErrors() {
        #expect(category(ServerHealthPingClassifier.classify(error: URLError(.timedOut))) == .timeout)
        #expect(category(ServerHealthPingClassifier.classify(error: URLError(.notConnectedToInternet))) == .network)
        #expect(category(ServerHealthPingClassifier.classify(error: URLError(.cannotConnectToHost))) == .network)
        #expect(ServerHealthPingClassifier.classify(error: URLError(.cancelled)) == nil)
        #expect(ServerHealthPingClassifier.classify(error: CancellationError()) == nil)
    }

    @Test func failedChecksKeepTheRequestStatusAndErrorText() {
        let ok = body(#"{"healthy":true}"#)
        #expect(
            detail(ServerHealthPingClassifier.classify(statusCode: 503, body: ok, latencyMs: 5, path: "api/info"))
                == ServerHealthFailureDetail(request: "GET /api/info", httpStatus: 503)
        )
        #expect(
            detail(ServerHealthPingClassifier.classify(statusCode: 200, body: body(#"{"healthy":false}"#), latencyMs: 5, path: "global/health"))
                == ServerHealthFailureDetail(request: "GET /global/health", httpStatus: 200, error: "healthy: false")
        )
        let timedOut = detail(ServerHealthPingClassifier.classify(error: URLError(.timedOut), path: "api/info"))
        #expect(timedOut?.request == "GET /api/info")
        #expect(timedOut?.httpStatus == nil)
        #expect(timedOut?.error?.hasPrefix("NSURLErrorDomain:-1001: ") == true)
    }

    @Test func streamFailuresKeepTheRequestStatusAndErrorText() {
        #expect(
            ServerHealthStreamFailure.outcome(.http(401), path: "api/event")
                == ServerHealthStreamFailure(.auth, detail: ServerHealthFailureDetail(request: "GET /api/event", httpStatus: 401))
        )
        #expect(
            ServerHealthStreamFailure.outcome(.ended, path: "global/event")
                == ServerHealthStreamFailure(.server, detail: ServerHealthFailureDetail(request: "GET /global/event"))
        )
        let lost = ServerHealthStreamFailure.outcome(.transport(URLError(.networkConnectionLost)), path: "/event")
        #expect(lost?.category == .network)
        #expect(lost?.detail?.request == "GET /event")
        #expect(lost?.detail?.error?.hasPrefix("NSURLErrorDomain:-1005: ") == true)
        #expect(ServerHealthStreamFailure.outcome(.transport(CancellationError()), path: "event") == nil)
        #expect(ServerHealthStreamFailure.heartbeat(path: "api/event").detail?.request == "GET /api/event")
    }

    @Test func errorTextIsEnglishWhateverTheDeviceLanguage() {
        func german(_ domain: String, _ code: Int, underlying: Error? = nil) -> NSError {
            var info: [String: Any] = [NSLocalizedDescriptionKey: "Zeitüberschreitung bei der Anforderung."]
            info[NSUnderlyingErrorKey] = underlying
            return NSError(domain: domain, code: code, userInfo: info)
        }
        #expect(ServerHealthFailureDetail.errorText(german(NSURLErrorDomain, -1001)) == "NSURLErrorDomain:-1001: The request timed out.")
        // A code without a text of its own keeps the domain and the code.
        #expect(ServerHealthFailureDetail.errorText(german(NSURLErrorDomain, -3000)) == "NSURLErrorDomain:-3000")
        #expect(ServerHealthFailureDetail.errorText(german(NSPOSIXErrorDomain, 61)) == "NSPOSIXErrorDomain:61: Connection refused")
        #expect(ServerHealthFailureDetail.errorText(german("Example", 7)) == "Example:7")
        // The category reads a wrapped URL error, so the text names it too.
        #expect(
            ServerHealthFailureDetail.errorText(german("Example", 7, underlying: german(NSURLErrorDomain, -1005)))
                == "NSURLErrorDomain:-1005: The network connection was lost."
        )
    }

    @Test func storedDetailDropsURLQueriesAndRequestQueries() {
        let detail = ServerHealthFailureDetail(
            error: "timed out for http://192.168.1.2:4096/event?directory=%2FUsers%2Fexample%2Fproject, giving up"
        )
        // The query runs to the next space, so its trailing comma goes with it.
        #expect(detail.error == "timed out for http://192.168.1.2:4096/event giving up")
        #expect(ServerHealthFailureDetail(error: "see https://example.com/a#frag").error == "see https://example.com/a")
        #expect(ServerHealthFailureDetail.request(path: "/event?directory=/Users/example/project") == "GET /event")
    }

    @Test func failureDetailRoundTripsAsJSONAndDropsSecrets() {
        let detail = ServerHealthFailureDetail(request: "GET /api/info", httpStatus: 503, error: "line one\n  Authorization: Basic abc123==")
        #expect(detail.error == "line one Authorization: [REDACTED]")
        #expect(detail.encoded == #"{"error":"line one Authorization: [REDACTED]","request":"GET /api/info","status":503}"#)
        #expect(ServerHealthFailureDetail.decode(detail.encoded) == detail)
        #expect(ServerHealthFailureDetail().encoded == nil)
        #expect(ServerHealthFailureDetail.decode(nil) == nil)
        // A restart event keeps the previous version in the same column.
        #expect(ServerHealthFailureDetail.decode("2.2.4") == nil)
        #expect(ServerHealthFailureDetail(error: String(repeating: "x", count: 900)).error?.utf16.count == ServerHealthFailureDetail.maxErrorLength)
    }

    @Test func streamOutcomes() {
        #expect(ServerHealthFailureCategory.streamOutcome(.ended) == .server)
        #expect(ServerHealthFailureCategory.streamOutcome(.http(401)) == .auth)
        #expect(ServerHealthFailureCategory.streamOutcome(.http(403)) == .auth)
        #expect(ServerHealthFailureCategory.streamOutcome(.http(502)) == .server)
        #expect(ServerHealthFailureCategory.streamOutcome(.http(404)) == .other)
        #expect(ServerHealthFailureCategory.streamOutcome(.transport(SseHandshakeError(reason: .timeout))) == .timeout)
        #expect(ServerHealthFailureCategory.streamOutcome(.transport(SseConnectBudgetExceeded())) == .timeout)
        #expect(ServerHealthFailureCategory.streamOutcome(.transport(URLError(.timedOut))) == .timeout)
        #expect(ServerHealthFailureCategory.streamOutcome(.transport(URLError(.networkConnectionLost))) == .network)
        #expect(ServerHealthFailureCategory.streamOutcome(.transport(nil)) == .network)
        #expect(ServerHealthFailureCategory.streamOutcome(.transport(CancellationError())) == nil)
    }

    @Test func attemptReportClaimsOnce() {
        let report = ServerHealthAttemptReport()
        #expect(report.claim())
        #expect(!report.claim())
    }

    @Test func pingPathFollowsTheProtocol() {
        let connection = ServerConnection(baseURL: URL(string: "http://192.0.2.10:4096")!, password: "test-password")
        #expect(ServerHealthPingTarget(profileID: "p", connection: connection, serverProtocol: .v1).path == "global/health")
        #expect(ServerHealthPingTarget(profileID: "p", connection: connection, serverProtocol: .v2).path == "api/info")
    }

    @Test func connectionStatesMapFromTheEventStream() {
        #expect(ServerHealthConnectionState(.idle) == .stopped)
        #expect(ServerHealthConnectionState(.connecting) == .connecting)
        #expect(ServerHealthConnectionState(.connected) == .live)
        #expect(ServerHealthConnectionState(.disconnected) == .offline)
        #expect(ServerHealthConnectionState(.reconnecting) == .reconnecting)
        #expect(ServerHealthConnectionState(.authFailed) == .authFailed)
        #expect(ServerHealthConnectionState.authFailed.rawValue == "authFailed")
    }
}
