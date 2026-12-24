import Foundation
import Testing
@testable import OpenCode_Mobile

/// #1374: a cause names what failed, never the message, response body, path or host in it.
struct DiagnosticLogCauseTests {
    private static let serverText = "fatal: /Users/example/project on example.com"

    private static func systemError(_ domain: String, _ code: Int, underlying: NSError? = nil) -> NSError {
        var userInfo: [String: Any] = [NSLocalizedDescriptionKey: serverText]
        userInfo[NSUnderlyingErrorKey] = underlying
        return NSError(domain: domain, code: code, userInfo: userInfo)
    }

    @Test func summarizeUsesDomainAndCodeOfASystemError() {
        let refused = Self.systemError(NSURLErrorDomain, NSURLErrorCannotConnectToHost)
        #expect(DiagnosticLogCause.summarize(refused) == "cause=NSURLErrorDomain:-1004")
        #expect(DiagnosticLogCause.summarize(URLError(.timedOut)) == "cause=NSURLErrorDomain:-1001")
        #expect(DiagnosticLogCause.summarize(CocoaError(.fileNoSuchFile)) == "cause=NSCocoaErrorDomain:4")
    }

    @Test func summarizeWalksUnderlyingError() {
        let root = Self.systemError(NSURLErrorDomain, NSURLErrorNetworkConnectionLost)
        let wrapper = Self.systemError("OpenCodeTests", 1, underlying: root)
        #expect(DiagnosticLogCause.summarize(wrapper) == "cause=OpenCodeTests:1 <- NSURLErrorDomain:-1005")
    }

    @Test func summarizeNamesTheCaseAndLeavesItsTextOut() {
        let decoding: Error = CommandError.decoding(Self.serverText)
        let plain: Error = ProjectFilesError.notFound
        #expect(DiagnosticLogCause.summarize(decoding) == "cause=CommandError.decoding")
        #expect(DiagnosticLogCause.summarize(plain) == "cause=ProjectFilesError.notFound")
        #expect(DiagnosticLogCause.summarize(CancellationError()) == "cause=CancellationError")
        #expect(DiagnosticLogCause.summarize(DescribedError.failed) == "cause=DescribedError")
    }

    @Test func summarizeKeepsTheHTTPStatusWithoutTheServerText() {
        let cases: [(any Error, String)] = [
            (MessageError.http(statusCode: 503, message: Self.serverText), "MessageError.http: HTTP 503"),
            (CommandError.http(statusCode: 404, message: nil), "CommandError.http: HTTP 404"),
            (SessionsAPIError.httpStatus(400, Self.serverText), "SessionsAPIError.httpStatus: HTTP 400"),
            (EventsAPIError.httpStatus(401), "EventsAPIError.httpStatus: HTTP 401"),
            (ProjectFilesError.server(statusCode: 500), "ProjectFilesError.server: HTTP 500"),
        ]
        for (error, cause) in cases {
            #expect(DiagnosticLogCause.summarize(error) == "cause=\(cause)")
        }
    }

    @Test func summarizeUsesTheReasonAnErrorNamesItself() {
        #expect(
            DiagnosticLogCause.summarize(WorktreeCreateError(message: Self.serverText, cause: "HTTP 409"))
                == "cause=WorktreeCreateError: HTTP 409"
        )
        #expect(DiagnosticLogCause.summarize(WorktreeCreateError(message: Self.serverText)) == "cause=WorktreeCreateError")
    }

    @Test func summarizeKeepsURLErrorCodeAfterDomainMapping() {
        let direct = Self.systemError(NSURLErrorDomain, NSURLErrorCannotConnectToHost)
        let wrapped = Self.systemError("OpenCode", 1, underlying: direct)
        for error in [direct, wrapped] {
            let message: Error = MessageDomainAdapter().mapError(error)
            let command: Error = CommandDomainAdapter().mapError(error)
            #expect(DiagnosticLogCause.summarize(message) == "cause=MessageError.transport <- NSURLErrorDomain:-1004")
            #expect(DiagnosticLogCause.summarize(command) == "cause=CommandError.transport <- NSURLErrorDomain:-1004")
        }
    }

    @Test func appendToLeavesMessageAloneWithoutError() {
        #expect(DiagnosticLogCause.appendTo("sendPrompt failed", error: nil) == "sendPrompt failed")
    }

    @Test func appendToAddsCauseSuffixOnce() {
        let error = Self.systemError("OpenCodeTests", 4)
        let once = DiagnosticLogCause.appendTo("sendPrompt failed", error: error)
        #expect(once == "sendPrompt failed cause=OpenCodeTests:4")
        #expect(DiagnosticLogCause.appendTo(once, error: error) == once)
    }

    @Test func aFailedRequestLogsItsRouteAndCodeOnly() throws {
        let route = "/route-\(UUID().uuidString)"
        let url = try #require(URL(string: "https://example.com\(route)?directory=/Users/example/project"))
        let error = URLError(.timedOut, userInfo: [NSURLErrorFailingURLErrorKey: url])

        OpenCodeAPITrace.failure(URLRequest(url: url), error: error, startedAt: Date())

        let line = try #require(DiagnosticLogBuffer.shared.snapshot().entries.last { $0.message.contains(route) }?.message)
        #expect(line.hasPrefix("API failure GET \(route) durationMs="))
        #expect(line.hasSuffix(" cause=NSURLErrorDomain:-1001"))
        #expect(!line.contains("example"))
    }

    private enum DescribedError: Error, CustomStringConvertible {
        case failed
        var description: String { "fatal: /Users/example/project" }
    }
}
