import Foundation
import Testing
@testable import OpenCode_Mobile

struct PushMessageTests {
    static let ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"

    // MARK: Envelope

    @Test func envelope_needsVersion2AValidRefAndABox() {
        let good = #"{"v":2,"ref":"\#(Self.ref)","box":"AAAA"}"#
        #expect(PushEnvelope.parse(good) == PushEnvelope(ref: Self.ref, box: "AAAA"))
        #expect(PushEnvelope.from(payload: ["envelope": good, "aps": ["mutable-content": 1]]) != nil)
        #expect(PushEnvelope.parse(#"{"v":1,"ref":"\#(Self.ref)","box":"AAAA"}"#) == nil)
        #expect(PushEnvelope.parse(#"{"v":"2","ref":"\#(Self.ref)","box":"AAAA"}"#) == nil)
        #expect(PushEnvelope.parse(#"{"v":2,"ref":"not-a-ref","box":"AAAA"}"#) == nil)
        #expect(PushEnvelope.parse(#"{"v":2,"ref":"\#(Self.ref)"}"#) == nil)
        #expect(PushEnvelope.from(payload: ["aps": [:]]) == nil)
    }

    // MARK: Parser

    @Test func permission_parsesTheSpecExample() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"permission","id":"per_1","time":1795644290720,"sessionID":"ses_parent",
         "directory":"/Users/example/project","attention":true,"title":"Fix the login bug",
         "body":"Needs permission: shell","unknown":{"x":1},
         "data":{"requestID":"per_1","replySessionID":"ses_child","action":"shell",
           "resources":["git add .","git push origin main"],"save":["git add *"],
           "decisions":["once","always","reject","later"],
           "source":{"type":"tool","messageID":"msg_1","id":"call_1"}}}
        """))
        #expect(message.id == "per_1")
        #expect(message.time == 1_795_644_290_720)
        #expect(message.sessionID == "ses_parent")
        #expect(message.needsAttention)
        guard case let .permission(permission) = message.content else {
            Issue.record("expected a permission")
            return
        }
        #expect(permission.requestID == "per_1")
        #expect(permission.replySessionID == "ses_child")
        #expect(permission.resources == ["git add .", "git push origin main"])
        // Unknown decisions are left out.
        #expect(permission.decisions == [.once, .always, .reject])
        #expect(!permission.truncated)
    }

    @Test func form_parsesFieldsAndOptions() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"form","id":"frm_1","time":5,"sessionID":"ses_parent","title":"T","body":"Which database?",
         "data":{"formID":"frm_1","replySessionID":"ses_child","kind":"question","fieldCount":1,"inlineReply":true,
           "fields":[{"key":"q0","type":"string","custom":true,"options":[
             {"label":"Postgres","description":"Best for production"},{"label":"SQLite","value":"sqlite"},{"value":"no label"}]}]}}
        """))
        guard case let .form(form) = message.content else {
            Issue.record("expected a form")
            return
        }
        #expect(form.formID == "frm_1")
        #expect(form.fieldCount == 1)
        let field = try #require(form.replyField)
        #expect(field.choices.map(\.label) == ["Postgres", "SQLite"])
        #expect(field.choices.map(\.replyValue) == ["Postgres", "sqlite"])
        #expect(field.acceptsTypedAnswer)
    }

    @Test func form_withoutEveryFieldHasNoReplyField() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"form","id":"frm_1","time":5,"body":"b",
         "data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":2,"inlineReply":true,
           "fields":[{"key":"q0","type":"string"}]}}
        """))
        guard case let .form(form) = message.content else {
            Issue.record("expected a form")
            return
        }
        #expect(form.replyField == nil)
    }

    @Test func idsThatCouldLeaveThePathAreRefused() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"permission","id":"per_1","time":1,"sessionID":"../ses","body":"b",
         "data":{"requestID":"per/1","replySessionID":"ses_child","decisions":["once"]}}
        """))
        #expect(message.sessionID == nil)
        // Without what a reply needs it is shown as an unknown message.
        #expect(message.content == .other)
    }

    @Test func wrongTypesAreTreatedAsMissing() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"turn","id":5,"time":"1","attention":"yes","title":7,"body":"Finished","data":{"text":["x"]}}
        """))
        #expect(message.id == nil)
        #expect(message.time == 0)
        #expect(!message.needsAttention)
        #expect(message.title == nil)
        #expect(message.content == .turn(PushTurnResult(outcome: nil, text: nil)))
    }

    @Test func notAMessage() {
        #expect(PushMessage.parse("[]") == nil)
        #expect(PushMessage.parse(#"{"type":"turn"}"#) == nil)
        #expect(PushMessage.parse(#"{"v":1}"#) == nil)
        #expect(PushMessage.parse("not json") == nil)
    }

    @Test func unknownVersionOrTypeIsUnknown() throws {
        #expect(try #require(PushMessage.parse(#"{"v":2,"type":"turn","id":"a","body":"b"}"#)).content == .other)
        #expect(try #require(PushMessage.parse(#"{"v":1,"type":"party","id":"a","body":"b"}"#)).content == .other)
        #expect(try #require(PushMessage.parse(#"{"v":1,"type":"clear","ids":["a",3,"b"],"time":4}"#)).content == .clear(ids: ["a", "b"]))
    }

    // MARK: Plan

    @Test func permissionPlan_offersExactlyTheListedDecisions() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"permission","id":"per_1","time":1,"sessionID":"ses_parent","directory":"/Users/example/project",
         "title":"Fix it","body":"Needs permission: shell",
         "data":{"requestID":"per_1","replySessionID":"ses_child","resources":["git push"],"decisions":["reject","once"]}}
        """))
        let plan = try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        #expect(plan.title == "Fix it")
        #expect(plan.body == "Needs permission: shell\ngit push")
        #expect(plan.categoryIdentifier == "opencode.permission.once.reject")
        #expect(plan.threadIdentifier == "\(Self.ref):ses_parent")
        #expect(plan.target.key == "\(Self.ref):per_1")
        #expect(plan.target.requestID == "per_1")
        #expect(plan.target.replySessionID == "ses_child")
        #expect(plan.target.directory == "/Users/example/project")
    }

    @Test func truncatedPermission_neverOffersAllow() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"permission","id":"per_1","time":1,"sessionID":"ses_parent","body":"Needs permission: shell",
         "data":{"requestID":"per_1","replySessionID":"ses_child","resourceCount":3,"decisions":["once","always","reject"],"truncated":true}}
        """))
        let plan = try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        // Deny is the one reply a cut request allows.
        #expect(plan.categoryIdentifier == PushCategory.permission([.reject]))
        #expect(plan.categoryIdentifier == "opencode.permission.reject")
        #expect(plan.body == "Needs permission: shell\n(3)")
        #expect(plan.target.requestID == "per_1")

        let withoutReject = try #require(PushMessage.parse("""
        {"v":1,"type":"permission","id":"per_1","time":1,"sessionID":"ses_parent","body":"Needs permission: shell",
         "data":{"requestID":"per_1","replySessionID":"ses_child","decisions":["once","always"],"truncated":true}}
        """))
        #expect(try #require(PushNotificationPlan.make(message: withoutReject, ref: Self.ref)).categoryIdentifier == nil)
    }

    @Test func formPlan_optionsBecomeButtonsWithTextWhenCustom() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"form","id":"frm_1","time":5,"sessionID":"ses_parent","body":"Which database?",
         "data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":1,"inlineReply":true,
           "fields":[{"key":"q0","type":"string","custom":true,"options":[{"label":"A"},{"label":"B","value":"b"}]}]}}
        """))
        let plan = try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        #expect(plan.optionLabels == ["A", "B"])
        #expect(plan.optionsAllowText)
        #expect(plan.categoryIdentifier == PushCategory.formOptions(labels: ["A", "B"], allowsText: true))
        #expect(plan.categoryIdentifier?.hasPrefix(PushCategory.formOptionsPrefix) == true)
        #expect(plan.target.optionAnswers == ["A", "b"])
        #expect(plan.target.fieldKey == "q0")
        #expect(plan.target.fieldType == "string")
    }

    @Test func formPlan_multiselectHasNoOptionButtons() throws {
        func plan(custom: Bool) throws -> PushNotificationPlan {
            let message = try #require(PushMessage.parse("""
            {"v":1,"type":"form","id":"frm_1","time":5,"sessionID":"ses_parent","body":"Which databases?",
             "data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":1,"inlineReply":true,
               "fields":[{"key":"q0","type":"multiselect","custom":\(custom),"options":[{"label":"A"},{"label":"B","value":"b"}]}]}}
            """))
            return try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        }
        // One button can't say several choices: a typed answer, or the session.
        let typed = try plan(custom: true)
        #expect(typed.categoryIdentifier == PushCategory.formReply)
        #expect(typed.optionLabels.isEmpty)
        #expect(typed.target.optionAnswers.isEmpty)
        #expect(typed.target.fieldType == "multiselect")
        #expect(try plan(custom: false).categoryIdentifier == nil)
    }

    @Test func formCategories_keepTheOnesDeliveredNotificationsUse() {
        let prefix = PushCategory.formOptionsPrefix
        let existing = Set((1...6).map { "\(prefix)\($0)" } + [PushCategory.turn, PushCategory.formReply])
        // 1 and 2 sort first, so identifier order alone would evict them.
        let kept = PushCategory.formCategoriesToKeep(
            existing: existing,
            inUse: ["\(prefix)1", "\(prefix)2", PushCategory.turn],
            adding: "\(prefix)new",
            limit: 4
        )
        #expect(kept == ["\(prefix)1", "\(prefix)2", "\(prefix)6", "\(prefix)new"])

        // Every category in use stays, even past the limit; no unused one does then.
        let allUsed = PushCategory.formCategoriesToKeep(
            existing: existing,
            inUse: existing,
            adding: "\(prefix)new",
            limit: 4
        )
        #expect(allUsed == Set((1...6).map { "\(prefix)\($0)" } + ["\(prefix)new"]))

        // Below the limit nothing is dropped, and adding one that exists doesn't count it twice.
        let roomy = PushCategory.formCategoriesToKeep(existing: existing, inUse: [], adding: "\(prefix)3")
        #expect(roomy == Set((1...6).map { "\(prefix)\($0)" }))
    }

    @Test func formPlan_manyOptionsFallBackToTextOrOpen() throws {
        let options = (1...5).map { #"{"label":"o\#($0)"}"# }.joined(separator: ",")
        func plan(custom: Bool) throws -> PushNotificationPlan {
            let message = try #require(PushMessage.parse("""
            {"v":1,"type":"form","id":"frm_1","time":5,"body":"Q",
             "data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":1,"inlineReply":true,
               "fields":[{"key":"q0","type":"string","custom":\(custom),"options":[\(options)]}]}}
            """))
            return try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        }
        #expect(try plan(custom: true).categoryIdentifier == PushCategory.formReply)
        #expect(try plan(custom: false).categoryIdentifier == nil)
    }

    /// The same rule as Android: at most three actions, one of them the typed answer when the
    /// question takes one, and every option or none.
    @Test func formPlan_optionButtonsFitThreeActionsTheTypedAnswerIncluded() throws {
        func plan(options count: Int, custom: Bool) throws -> PushNotificationPlan {
            let options = (1...count).map { #"{"label":"o\#($0)"}"# }.joined(separator: ",")
            let message = try #require(PushMessage.parse("""
            {"v":1,"type":"form","id":"frm_1","time":5,"body":"Q",
             "data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":1,"inlineReply":true,
               "fields":[{"key":"q0","type":"string","custom":\(custom),"options":[\(options)]}]}}
            """))
            return try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        }
        #expect(PushCategory.maximumActions == 3)
        #expect(try plan(options: 3, custom: false).optionLabels == ["o1", "o2", "o3"])
        #expect(try plan(options: 4, custom: false).categoryIdentifier == nil)
        #expect(try plan(options: 2, custom: true).optionLabels == ["o1", "o2"])
        let three = try plan(options: 3, custom: true)
        #expect(three.optionLabels.isEmpty)
        #expect(three.categoryIdentifier == PushCategory.formReply)
    }

    @Test func formPlan_withoutInlineReplyOpensTheSession() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"form","id":"frm_1","time":5,"body":"Q",
         "data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":1,
           "fields":[{"key":"q0","type":"string","custom":true,"options":[{"label":"A"}]}]}}
        """))
        #expect(try #require(PushNotificationPlan.make(message: message, ref: Self.ref)).categoryIdentifier == nil)
    }

    @Test func turnPlan_usesTextAndOffersReply() throws {
        let message = try #require(PushMessage.parse("""
        {"v":1,"type":"turn","id":"ses_parent","time":5,"sessionID":"ses_parent","title":"Fix","body":"Finished",
         "data":{"outcome":"succeeded","text":"All tests pass."}}
        """))
        let plan = try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        #expect(plan.body == "All tests pass.")
        #expect(plan.categoryIdentifier == PushCategory.turn)
    }

    @Test func unknownPlan_showsTitleAndBodyWithoutActions() throws {
        let message = try #require(PushMessage.parse(#"{"v":9,"type":"permission","id":"x","body":"Hello"}"#))
        let plan = try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        #expect(plan.title == "OpenCode")
        #expect(plan.body == "Hello")
        #expect(plan.categoryIdentifier == nil)
        #expect(plan.threadIdentifier == Self.ref)
    }

    @Test func noBody_showsNothing() throws {
        let message = try #require(PushMessage.parse(#"{"v":1,"type":"turn","id":"x"}"#))
        #expect(PushNotificationPlan.make(message: message, ref: Self.ref) == nil)
    }

    @Test func target_roundTripsThroughUserInfo() {
        let target = PushNotificationTarget(
            ref: Self.ref, key: "\(Self.ref):frm_1", type: "form", time: 5,
            sessionID: "ses_parent", formID: "frm_1", fieldKey: "q0", optionAnswers: ["a", "b"]
        )
        #expect(PushNotificationTarget.from(userInfo: [PushNotificationTarget.userInfoKey: target.userInfoValue]) == target)
        #expect(PushNotificationTarget.from(userInfo: [:]) == nil)
    }

    @Test func permissionCategories_coverEveryNotificationDecisionSet() {
        let identifiers = PushCategory.allPermissionCategories.map(\.identifier)
        #expect(Set(identifiers) == ["opencode.permission.once", "opencode.permission.reject", "opencode.permission.once.reject"])
        #expect(PushCategory.permission([]) == nil)
        // "Always allow" is answered in the app, never from a notification (#1176).
        #expect(PushCategory.permission([.always]) == nil)
        #expect(PushCategory.permission([.always, .once]) == "opencode.permission.once")
    }

    @Test func permissionPlan_neverOffersAlwaysAllow() throws {
        func plan(_ decisions: String) throws -> PushNotificationPlan {
            let message = try #require(PushMessage.parse("""
            {"v":1,"type":"permission","id":"per_1","time":1,"sessionID":"ses_parent","body":"Needs permission: shell",
             "data":{"requestID":"per_1","replySessionID":"ses_child","decisions":[\(decisions)]}}
            """))
            return try #require(PushNotificationPlan.make(message: message, ref: Self.ref))
        }
        #expect(try plan(#""once","always","reject""#).categoryIdentifier == "opencode.permission.once.reject")
        #expect(try plan(#""always""#).categoryIdentifier == nil)
    }
}
