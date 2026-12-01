import Foundation
import Testing
import UserNotifications
@testable import OpenCode_Mobile

struct PushNotificationActionTests {
    static let ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"

    static func target(_ type: String, fieldType: String? = "string") -> PushNotificationTarget {
        PushNotificationTarget(
            ref: ref,
            key: "\(ref):x",
            type: type,
            time: 1,
            sessionID: "ses_parent",
            requestID: type == "permission" ? "per_1" : nil,
            replySessionID: "ses_child",
            formID: type == "form" ? "frm_1" : nil,
            fieldKey: type == "form" ? "q0" : nil,
            fieldType: type == "form" ? fieldType : nil,
            optionAnswers: type == "form" ? ["pg", "sqlite"] : []
        )
    }

    @Test func permissionButtons_replyOnTheAskingSession() {
        #expect(PushNotificationAction(actionIdentifier: PushAction.allowOnce, text: nil, target: Self.target("permission"))
            == .permission(sessionID: "ses_child", requestID: "per_1", decision: .once))
        #expect(PushNotificationAction(actionIdentifier: PushAction.allowAlways, text: nil, target: Self.target("permission"))
            == .permission(sessionID: "ses_child", requestID: "per_1", decision: .always))
        #expect(PushNotificationAction(actionIdentifier: PushAction.deny, text: nil, target: Self.target("permission"))
            == .permission(sessionID: "ses_child", requestID: "per_1", decision: .reject))
        // A permission button on another kind of notification does nothing.
        #expect(PushNotificationAction(actionIdentifier: PushAction.allowOnce, text: nil, target: Self.target("turn")) == nil)
    }

    @Test func optionButtons_answerWithTheOptionsValue() {
        #expect(PushNotificationAction(actionIdentifier: PushAction.formOption(1), text: nil, target: Self.target("form"))
            == .form(sessionID: "ses_child", formID: "frm_1", key: "q0", answer: .text("sqlite")))
        #expect(PushNotificationAction(actionIdentifier: PushAction.formOption(0), text: nil, target: Self.target("form", fieldType: "multiselect"))
            == .form(sessionID: "ses_child", formID: "frm_1", key: "q0", answer: .choices(["pg"])))
        #expect(PushNotificationAction(actionIdentifier: PushAction.formOption(7), text: nil, target: Self.target("form")) == nil)
    }

    @Test func textReply_answersAFormOrPromptsTheTopSession() {
        #expect(PushNotificationAction(actionIdentifier: PushAction.reply, text: " Redis ", target: Self.target("form"))
            == .form(sessionID: "ses_child", formID: "frm_1", key: "q0", answer: .text("Redis")))
        #expect(PushNotificationAction(actionIdentifier: PushAction.reply, text: "Thanks", target: Self.target("turn"))
            == .prompt(sessionID: "ses_parent", text: "Thanks"))
        #expect(PushNotificationAction(actionIdentifier: PushAction.reply, text: "   ", target: Self.target("turn")) == nil)
    }

    @Test func settledRequestsRemoveTheNotification() {
        #expect(PushActionOutcome(error: SessionStateAPIError.httpStatus(404, nil)) == .settled)
        #expect(PushActionOutcome(error: SessionStateAPIError.httpStatus(409, "FormAlreadySettledError")) == .settled)
        #expect(PushActionOutcome(error: SessionStateAPIError.httpStatus(400, nil)) == .failed)
        #expect(PushActionOutcome(error: SessionStateAPIError.timedOut) == .failed)
        #expect(PushActionOutcome(error: URLError(.notConnectedToInternet)) == .failed)
    }

    @Test func foregroundPolicy_hidesOnlyTheSessionOnScreen() {
        #expect(PushForegroundPolicy.isOnScreen(profileID: "p", sessionID: "s", activeProfileID: "p", focusedSessionID: "s", appActive: true))
        #expect(!PushForegroundPolicy.isOnScreen(profileID: "p", sessionID: "s", activeProfileID: "p", focusedSessionID: "s", appActive: false))
        #expect(!PushForegroundPolicy.isOnScreen(profileID: "p", sessionID: "s", activeProfileID: "q", focusedSessionID: "s", appActive: true))
        #expect(!PushForegroundPolicy.isOnScreen(profileID: "p", sessionID: "s", activeProfileID: "p", focusedSessionID: "t", appActive: true))
    }

    // MARK: A failed action

    @Test func aFailedActionAlertsAgainAndKeepsItsButtonsAndTarget() throws {
        let original = UNMutableNotificationContent()
        original.title = "Fix the login bug"
        original.body = "Needs permission: shell\ngit push"
        original.categoryIdentifier = "opencode.permission.once.reject"
        original.threadIdentifier = "\(Self.ref):ses_parent"
        let target = Self.target("permission")

        let failed = PushFailureNotification.content(replacing: original, target: target, failureText: "Couldn't send that.")
        #expect(failed.body == "Couldn't send that.\nNeeds permission: shell\ngit push")
        #expect(failed.title == "Fix the login bug")
        #expect(failed.categoryIdentifier == "opencode.permission.once.reject")
        #expect(failed.threadIdentifier == "\(Self.ref):ses_parent")
        #expect(failed.sound != nil)
        // The buttons and reconcile find the request again.
        let kept = try #require(PushNotificationTarget.from(userInfo: failed.userInfo))
        #expect(kept == target)
        #expect(PushNotificationAction(actionIdentifier: PushAction.deny, text: nil, target: kept)
            == .permission(sessionID: "ses_child", requestID: "per_1", decision: .reject))

        // A second failure doesn't stack the text.
        let again = PushFailureNotification.content(replacing: failed, target: target, failureText: "Couldn't send that.")
        #expect(again.body == failed.body)
        #expect(again.categoryIdentifier == failed.categoryIdentifier)

        let empty = PushFailureNotification.content(replacing: UNMutableNotificationContent(), target: target, failureText: "Couldn't send that.")
        #expect(empty.body == "Couldn't send that.")
    }

    // MARK: Which address a reply goes to

    static let lan = "http://192.168.1.2:4096/"
    static let tailscale = "http://100.64.0.3:4096/"

    static func profile(serverURLs: [String], serverProtocol: ServerProtocol? = .v2) -> ConnectionProfile {
        var profile = ConnectionProfile(baseURL: lan, serverURLs: serverURLs, username: "opencode", password: "test-password")
        profile.serverProtocol = serverProtocol
        profile.id = "profile-1"
        return profile
    }

    @Test func aReplyGoesToTheOtherSavedAddressWhenTheStoredOneIsUnreachable() async throws {
        let probing = PushAddressProbe(silentHosts: ["192.168.1.2"])
        let connection = try #require(await PushReplyAddress.connection(
            for: Self.profile(serverURLs: [Self.lan, Self.tailscale]),
            probing: probing
        ))
        #expect(connection.baseURL.absoluteString == Self.tailscale)
        #expect(connection.password == "test-password")
        #expect(connection.profileID == "profile-1")
        #expect(connection.serverProtocol == .v2)
        // The password went to the address that answered, and only there.
        #expect(probing.authenticated == [Self.tailscale])
    }

    @Test func theStoredAddressStaysWhenNoOtherAnswers() async throws {
        let profile = Self.profile(serverURLs: [Self.lan, Self.tailscale])
        let onlyStored = try #require(await PushReplyAddress.connection(for: profile, probing: PushAddressProbe(silentHosts: ["100.64.0.3"])))
        #expect(onlyStored.baseURL.absoluteString == Self.lan)
        let nothing = PushAddressProbe(silentHosts: ["192.168.1.2", "100.64.0.3"])
        let stored = try #require(await PushReplyAddress.connection(for: profile, probing: nothing))
        #expect(stored.baseURL.absoluteString == Self.lan)
        #expect(nothing.authenticated.isEmpty)
    }

    @Test func aProfileWithOneAddressIsNotProbedAndRepliesOverV2() async throws {
        let probing = PushAddressProbe()
        for urls in [[], [Self.lan]] {
            let connection = try #require(await PushReplyAddress.connection(
                for: Self.profile(serverURLs: urls, serverProtocol: nil),
                probing: probing
            ))
            #expect(connection.baseURL.absoluteString == Self.lan)
            #expect(connection.serverProtocol == .v2)
        }
        #expect(probing.authenticated.isEmpty)
        #expect(probing.unauthenticated.isEmpty)
    }
}

/// Answers `401` without a password and v2 with one; `silentHosts` don't answer at all.
private final class PushAddressProbe: ConnectionProbing, @unchecked Sendable {
    private let lock = NSLock()
    private var unauthenticatedURLs: [String] = []
    private var authenticatedURLs: [String] = []
    private let silentHosts: Set<String>

    var unauthenticated: [String] { lock.withLock { unauthenticatedURLs } }
    var authenticated: [String] { lock.withLock { authenticatedURLs } }

    init(silentHosts: Set<String> = []) {
        self.silentHosts = silentHosts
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
        return .v2
    }
}
