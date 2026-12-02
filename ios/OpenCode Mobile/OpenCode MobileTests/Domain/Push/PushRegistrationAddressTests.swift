import Foundation
import Testing
@testable import OpenCode_Mobile

/// Registration tries every saved address of the Connection Profile (#1176).
struct PushRegistrationAddressTests {
    static let lan = "http://192.168.1.2:4096/"
    static let tailscale = "http://100.64.0.3:4096/"

    static func profile(serverURLs: [String], serverProtocol: ServerProtocol? = .v2) -> ConnectionProfile {
        var profile = ConnectionProfile(baseURL: lan, serverURLs: serverURLs, username: "opencode", password: "test-password")
        profile.serverProtocol = serverProtocol
        profile.id = "profile-1"
        return profile
    }

    @Test func registersAtTheOtherSavedAddressWhenTheStoredOneIsUnreachable() async throws {
        let probing = RegistrationAddressProbe(silentHosts: ["192.168.1.2"], answers: .v2)
        let connection = try #require(await PushRegistrationAddress.connection(
            for: Self.profile(serverURLs: [Self.lan, Self.tailscale], serverProtocol: nil),
            probing: probing
        ))
        #expect(connection.baseURL.absoluteString == Self.tailscale)
        #expect(connection.profileID == "profile-1")
        #expect(connection.password == "test-password")
        #expect(connection.serverProtocol == .v2)
        #expect(probing.authenticated == [Self.tailscale])
    }

    @Test func theProtocolDetectedAtTheOtherAddressIsKept() async throws {
        // A v1 server there is reported as v1, so the setting says it needs v2.
        let probing = RegistrationAddressProbe(silentHosts: ["192.168.1.2"], answers: .v1)
        let connection = try #require(await PushRegistrationAddress.connection(
            for: Self.profile(serverURLs: [Self.lan, Self.tailscale]),
            probing: probing
        ))
        #expect(connection.serverProtocol == .v1)
    }

    @Test func theStoredAddressStaysWhenNoOtherAnswers() async throws {
        let probing = RegistrationAddressProbe(silentHosts: ["192.168.1.2", "100.64.0.3"], answers: .v2)
        let connection = try #require(await PushRegistrationAddress.connection(
            for: Self.profile(serverURLs: [Self.lan, Self.tailscale]),
            probing: probing
        ))
        #expect(connection.baseURL.absoluteString == Self.lan)
        #expect(connection.serverProtocol == .v2)
        #expect(probing.authenticated.isEmpty)
    }

    @Test func oneSavedAddressIsNotSweptAndItsProtocolIsDetectedOnce() async throws {
        let probing = RegistrationAddressProbe(answers: .v2)
        let known = try #require(await PushRegistrationAddress.connection(for: Self.profile(serverURLs: [Self.lan]), probing: probing))
        #expect(known.serverProtocol == .v2)
        #expect(probing.authenticated.isEmpty)
        #expect(probing.unauthenticated.isEmpty)

        let unknown = try #require(await PushRegistrationAddress.connection(
            for: Self.profile(serverURLs: [], serverProtocol: nil),
            probing: probing
        ))
        #expect(unknown.baseURL.absoluteString == Self.lan)
        #expect(unknown.serverProtocol == .v2)
        #expect(probing.authenticated == [Self.lan])
    }
}

/// Answers `401` without a password and `answers` with one; `silentHosts` don't answer at all.
private final class RegistrationAddressProbe: ConnectionProbing, @unchecked Sendable {
    private let lock = NSLock()
    private var unauthenticatedURLs: [String] = []
    private var authenticatedURLs: [String] = []
    private let silentHosts: Set<String>
    private let answers: ServerProtocol

    var unauthenticated: [String] { lock.withLock { unauthenticatedURLs } }
    var authenticated: [String] { lock.withLock { authenticatedURLs } }

    init(silentHosts: Set<String> = [], answers: ServerProtocol) {
        self.silentHosts = silentHosts
        self.answers = answers
    }

    func probe(connection: ServerConnection) async throws -> ServerProtocol {
        let url = connection.baseURL.absoluteString
        let hasPassword = !(connection.password ?? "").isEmpty
        lock.withLock {
            if hasPassword {
                authenticatedURLs.append(url)
            } else {
                unauthenticatedURLs.append(url)
            }
        }
        if silentHosts.contains(where: { url.contains($0) }) {
            throw ServerProbeError.transport("down")
        }
        guard hasPassword else { throw ServerProbeError.http(statusCode: 401, message: "Unauthorized") }
        return answers
    }
}
