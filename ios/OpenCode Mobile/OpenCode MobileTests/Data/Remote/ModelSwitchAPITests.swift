import Foundation
import Testing
@testable import OpenCode_Mobile

/// The v2 session switches carry the chat's directory, as Android sends them, and the agent
/// default save sends the config patch the server declares (#1278).
@MainActor @Suite(.serialized)
struct ModelSwitchAPITests {
    private let connection = ServerConnection(baseURL: URL(string: "https://example.test")!, username: "opencode", password: "test-password")

    private func session() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [SwitchCaptureURLProtocol.self]
        return URLSession(configuration: configuration)
    }

    private func directory(_ request: URLRequest?) -> String? {
        request?.url.flatMap { URLComponents(url: $0, resolvingAgainstBaseURL: false)?.queryItems?.first { $0.name == "directory" }?.value }
    }

    @Test func switchAgentAndModel_sendTheDirectory() async throws {
        let connection = self.connection
        let client = MessagesAPIClient(connectionProvider: { connection }, urlSession: session())

        SwitchCaptureURLProtocol.reset()
        try await client.switchSessionAgent(sessionID: "ses1", agent: "plan", directory: "/Users/example/project")
        #expect(SwitchCaptureURLProtocol.lastRequest?.url?.path == "/api/session/ses1/agent")
        #expect(directory(SwitchCaptureURLProtocol.lastRequest) == "/Users/example/project")

        SwitchCaptureURLProtocol.reset()
        try await client.switchSessionModel(
            sessionID: "ses1",
            body: V2SwitchModelRequestDTO(model: V2PromptModelRefDTO(id: "gpt-5.5-fast", providerID: "openai", variant: nil)),
            directory: "/Users/example/project"
        )
        #expect(SwitchCaptureURLProtocol.lastRequest?.url?.path == "/api/session/ses1/model")
        #expect(directory(SwitchCaptureURLProtocol.lastRequest) == "/Users/example/project")
        // The speed variant's own wire id goes out unchanged.
        let body = try #require(SwitchCaptureURLProtocol.lastBody)
        #expect(String(decoding: body, as: UTF8.self).contains(#""id":"gpt-5.5-fast""#))
    }

    @Test func setAgentModel_patchesTheGlobalConfig() async throws {
        let connection = self.connection
        let client = AgentsAPIClient(connectionProvider: { connection }, urlSession: session())

        SwitchCaptureURLProtocol.reset()
        try await client.setAgentModelV2(agentID: "build", model: "anthropic/claude-sonnet")
        #expect(SwitchCaptureURLProtocol.lastRequest?.httpMethod == "PATCH")
        #expect(SwitchCaptureURLProtocol.lastRequest?.url?.path == "/api/experimental/config")
        let set = try JSONSerialization.jsonObject(with: try #require(SwitchCaptureURLProtocol.lastBody)) as? [String: Any]
        #expect(((set?["agents"] as? [String: Any])?["build"] as? [String: Any])?["model"] as? String == "anthropic/claude-sonnet")

        SwitchCaptureURLProtocol.reset()
        try await client.setAgentModelV2(agentID: "build", model: nil)
        let cleared = try #require(SwitchCaptureURLProtocol.lastBody)
        #expect(String(decoding: cleared, as: UTF8.self) == #"{"agents":{"build":{"model":null}}}"#)
    }
}

private final class SwitchCaptureURLProtocol: URLProtocol, @unchecked Sendable {
    private static let lock = NSLock()
    nonisolated(unsafe) private static var _lastRequest: URLRequest?
    nonisolated(unsafe) private static var _lastBody: Data?

    static var lastRequest: URLRequest? {
        lock.lock()
        defer { lock.unlock() }
        return _lastRequest
    }

    static var lastBody: Data? {
        lock.lock()
        defer { lock.unlock() }
        return _lastBody
    }

    static func reset() {
        lock.lock()
        _lastRequest = nil
        _lastBody = nil
        lock.unlock()
    }

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let body = request.httpBody ?? request.httpBodyStream.map(Self.read)
        Self.lock.lock()
        Self._lastRequest = request
        Self._lastBody = body
        Self.lock.unlock()
        client?.urlProtocol(self, didReceive: HTTPURLResponse(url: request.url!, statusCode: 204, httpVersion: nil, headerFields: nil)!, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data())
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}

    private static func read(_ stream: InputStream) -> Data {
        stream.open()
        defer { stream.close() }
        var data = Data()
        var buffer = [UInt8](repeating: 0, count: 4096)
        while stream.hasBytesAvailable {
            let count = stream.read(&buffer, maxLength: buffer.count)
            guard count > 0 else { break }
            data.append(buffer, count: count)
        }
        return data
    }
}
