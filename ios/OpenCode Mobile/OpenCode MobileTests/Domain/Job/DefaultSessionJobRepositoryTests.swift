import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite(.serialized)
@MainActor
struct DefaultSessionJobRepositoryTests {
    private let events = FakeForegroundEventStream()

    @Test func listsRunningJobsOfTheSessionAndItsDescendants() async throws {
        JobStubURLProtocol.reset([(200, #"{"data":[\#(job())]}"#)])
        var updates = makeUpdates()

        #expect(await updates.next()??.jobs.map(\.id) == ["job_1"])
        let url = try #require(JobStubURLProtocol.requests.first?.url)
        #expect(url.path == "/api/experimental/job")
        let query = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
        #expect(query == [
            URLQueryItem(name: "sessionID", value: "ses_root"),
            URLQueryItem(name: "descendants", value: "true"),
            URLQueryItem(name: "status", value: "running"),
        ])
    }

    @Test func eventsAddAndRemoveJobs() async throws {
        JobStubURLProtocol.reset([(200, #"{"data":[]}"#)])
        var updates = makeUpdates()
        #expect(await updates.next()??.jobs == [])

        events.emit(try event(job()))
        #expect(await updates.next()??.jobs.map(\.id) == ["job_1"])
        events.emit(try event(job(status: "completed")))
        #expect(await updates.next()??.jobs == [])
    }

    @Test func reconnectReadsTheListAgainAndAFailureDropsTheJobs() async throws {
        JobStubURLProtocol.reset([(200, #"{"data":[\#(job())]}"#), (500, "")])
        var updates = makeUpdates()
        #expect(await updates.next()??.jobs.count == 1)

        events.emit(OpencodeEvent(type: "stream.reconnected", sessionID: nil))

        let afterFailure = try #require(await updates.next())
        #expect(afterFailure == nil)
        #expect(JobStubURLProtocol.requests.count == 2)
    }

    @Test(arguments: [(404, "{}"), (200, "{}"), (200, #"{"data":[{"id":"job_1"}]}"#)])
    func aMissingRouteOrAnUnreadableAnswerIsNoJobData(status: Int, body: String) async throws {
        JobStubURLProtocol.reset([(status, body)])
        var updates = makeUpdates()

        let first = try #require(await updates.next())
        #expect(first == nil)
    }

    @Test func v1IsNeverAsked() async throws {
        JobStubURLProtocol.reset([])
        var updates = makeUpdates(isV2: false)

        let first = try #require(await updates.next())
        #expect(first == nil)
        #expect(JobStubURLProtocol.requests.isEmpty)
    }

    private func makeUpdates(isV2: Bool = true) -> AsyncStream<SessionRunningJobs?>.Iterator {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [JobStubURLProtocol.self]
        let connection = ServerConnection(
            baseURL: URL(string: "https://example.com")!,
            username: "opencode",
            password: "test-password",
            serverProtocol: .v2
        )
        let api = JobAPIClient(connectionProvider: { connection }, urlSession: URLSession(configuration: configuration))
        return DefaultSessionJobRepository(api: api, eventStream: events, isV2: { isV2 })
            .runningJobs(sessionID: "ses_root")
            .makeAsyncIterator()
    }

    private func job(status: String = "running") -> String {
        #"{"kind":"shell","id":"job_1","sessionID":"ses_child","status":"\#(status)","shellID":"sh_1","command":"sleep 60","time":{"started":1793548739990}}"#
    }

    private func event(_ info: String) throws -> OpencodeEvent {
        try #require(EventDomainAdapter().parseEvent(
            dataLine: #"{"id":"evt_1","created":1793548740025,"type":"experimental.job.updated","data":{"info":\#(info)}}"#
        ))
    }
}

private final class JobStubURLProtocol: URLProtocol, @unchecked Sendable {
    private static let lock = NSLock()
    nonisolated(unsafe) private static var _requests: [URLRequest] = []
    nonisolated(unsafe) private static var responses: [(Int, String)] = []

    static var requests: [URLRequest] { lock.withLock { _requests } }

    static func reset(_ responses: [(Int, String)]) {
        lock.withLock {
            _requests = []
            self.responses = responses
        }
    }

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let (status, body) = Self.lock.withLock {
            Self._requests.append(request)
            return Self.responses.isEmpty ? (404, "{}") : Self.responses.removeFirst()
        }
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data(body.utf8))
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}
}
