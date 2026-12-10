import Foundation
import OpenCodeKit
import Testing

@Suite(.serialized)
struct DefaultModelRepositoryTests {
    private let connection = ServerConnection(
        baseURL: URL(string: "https://example.test")!,
        username: "opencode",
        password: "test-password"
    )

    private static let providersBody =
        #"{"providers":[{"id":"anthropic","name":"Anthropic","models":{"claude-sonnet":{"id":"claude-sonnet","name":"Claude Sonnet"}}}],"default":{}}"#

    @Test func stalledCatalogRequest_isRetriedOnce() async throws {
        ScriptedCatalogURLProtocol.reset(script: [.timeout, .ok(Self.providersBody)])

        let catalog = try await repository().listModelOptions(directory: "/repo")

        #expect(ScriptedCatalogURLProtocol.requests == 2)
        #expect(catalog.options.map(\.modelID) == ["claude-sonnet"])
    }

    @Test func secondStall_failsAsTransportError() async {
        ScriptedCatalogURLProtocol.reset(script: [.timeout, .timeout])

        await #expect(throws: ModelSelectionError.self) {
            _ = try await repository().listModelOptions(directory: "/repo")
        }
        #expect(ScriptedCatalogURLProtocol.requests == 2)
    }

    @Test func httpError_isNotRetried() async {
        ScriptedCatalogURLProtocol.reset(script: [.status(500)])

        await #expect(throws: ModelSelectionError.self) {
            _ = try await repository().listModelOptions(directory: "/repo")
        }
        #expect(ScriptedCatalogURLProtocol.requests == 1)
    }

    private func repository() -> DefaultModelRepository {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [ScriptedCatalogURLProtocol.self]
        let connection = connection
        let api = ModelsAPIClient(connectionProvider: { connection }, urlSession: URLSession(configuration: configuration))
        return DefaultModelRepository(api: api, adapter: ModelDomainAdapter())
    }
}

/// Answers each request with the next scripted step.
private final class ScriptedCatalogURLProtocol: URLProtocol, @unchecked Sendable {
    enum Step {
        case ok(String)
        case status(Int)
        case timeout
    }

    private static let lock = NSLock()
    nonisolated(unsafe) private static var script: [Step] = []
    nonisolated(unsafe) private static var _requests = 0

    static var requests: Int {
        lock.lock()
        defer { lock.unlock() }
        return _requests
    }

    static func reset(script: [Step]) {
        lock.lock()
        self.script = script
        _requests = 0
        lock.unlock()
    }

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        Self.lock.lock()
        Self._requests += 1
        let step = Self.script.isEmpty ? .status(500) : Self.script.removeFirst()
        Self.lock.unlock()
        switch step {
        case .timeout:
            client?.urlProtocol(self, didFailWithError: URLError(.timedOut))
        case let .ok(body):
            respond(status: 200, body: body)
        case let .status(code):
            respond(status: code, body: "")
        }
    }

    override func stopLoading() {}

    private func respond(status: Int, body: String) {
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data(body.utf8))
        client?.urlProtocolDidFinishLoading(self)
    }
}
