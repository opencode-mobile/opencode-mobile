import CryptoKit
import Foundation
@testable import VoiceEngineKit

/// Hugging Face for the engine's tests: serves file bytes by URL path and can hold a request open until released.
/// Every test uses its own repo, so tests running side by side never share a path.
final class HuggingFaceStub: URLProtocol {
    private final class Hub: @unchecked Sendable {
        let lock = NSLock()
        var bodies: [String: Data] = [:]
        var holding: Set<String> = []
        var started: [String: Int] = [:]
        var stopped: [String: Int] = [:]
        var held: [String: [HuggingFaceStub]] = [:]
    }

    private static let hub = Hub()
    private var isStopped = false

    /// A session whose requests, and the file streams the engine opens from it, go to this stub.
    static func session() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [HuggingFaceStub.self]
        return URLSession(configuration: configuration)
    }

    static func path(repo: String, revision: String, file: String) -> String {
        HuggingFaceAPI.fileURL(repo: repo, revision: revision, path: file).path
    }

    static func serve(_ body: Data, at path: String, hold: Bool = false) {
        hub.lock.withLock {
            hub.bodies[path] = body
            if hold { hub.holding.insert(path) } else { hub.holding.remove(path) }
        }
    }

    static func started(_ path: String) -> Int { hub.lock.withLock { hub.started[path] ?? 0 } }
    static func stopped(_ path: String) -> Int { hub.lock.withLock { hub.stopped[path] ?? 0 } }

    /// Answers the held requests for `path` that are still open, and stops holding it.
    static func release(_ path: String) {
        let waiting = hub.lock.withLock { () -> [HuggingFaceStub] in
            hub.holding.remove(path)
            defer { hub.held[path] = nil }
            return hub.held[path] ?? []
        }
        waiting.forEach { $0.answer() }
    }

    override class func canInit(with request: URLRequest) -> Bool { request.url?.host == HuggingFaceAPI.host.host }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let path = request.url?.path ?? ""
        let hold = Self.hub.lock.withLock { () -> Bool in
            Self.hub.started[path, default: 0] += 1
            guard Self.hub.holding.contains(path) else { return false }
            Self.hub.held[path, default: []].append(self)
            return true
        }
        if !hold { answer() }
    }

    override func stopLoading() {
        let path = request.url?.path ?? ""
        Self.hub.lock.withLock {
            isStopped = true
            Self.hub.stopped[path, default: 0] += 1
        }
    }

    private func answer() {
        let path = request.url?.path ?? ""
        let (body, stopped) = Self.hub.lock.withLock { (Self.hub.bodies[path], isStopped) }
        guard !stopped, let url = request.url else { return }
        let status = body == nil ? 404 : 200
        let response = HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: nil)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        if let body { client?.urlProtocol(self, didLoad: body) }
        client?.urlProtocolDidFinishLoading(self)
    }
}

/// A network that never charges for data.
struct FreeNetwork: NetworkCostWatching {
    var isExpensive: Bool { false }
    func waitUntilNotExpensive() async {}
}

/// The git blob id Hugging Face lists for a file kept in git.
func gitBlobID(_ data: Data) -> String {
    var hash = Insecure.SHA1()
    hash.update(data: Data("blob \(data.count)\0".utf8))
    hash.update(data: data)
    return hash.finalize().map { String(format: "%02x", $0) }.joined()
}

/// A fresh folder under the test's temporary directory.
func temporaryFolder() -> URL {
    FileManager.default.temporaryDirectory.appending(path: "voice-engine-\(UUID().uuidString)", directoryHint: .isDirectory)
}
