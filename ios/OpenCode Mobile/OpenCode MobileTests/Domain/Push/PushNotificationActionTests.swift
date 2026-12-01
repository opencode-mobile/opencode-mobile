import Foundation
import Testing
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
}
