import Foundation

/// Notification category and action identifiers. The app registers the fixed categories at launch
/// with localised titles; the Notification Service Extension adds a category per question whose
/// options become buttons.
public nonisolated enum PushCategory {
    public static let prefix = "opencode."
    public static let turn = "opencode.turn"
    /// A question answered by typing.
    public static let formReply = "opencode.form.reply"
    /// Prefix of the per-question categories that carry option buttons.
    public static let formOptionsPrefix = "opencode.form.options."
    /// Most buttons a question's notification gets, its typed-answer button included. Android
    /// shows at most three actions; iOS uses the same limit so both offer the same buttons.
    public static let maximumActions = 3

    /// How many options can become buttons: the actions left once a typed answer takes its own.
    /// A question with more options gets none, and the tap opens the session.
    public static func optionButtonRoom(allowsText: Bool) -> Int {
        allowsText ? maximumActions - 1 : maximumActions
    }

    /// `opencode.permission.<decision>[.<decision>…]` in the order once, reject. Only the
    /// decisions a notification offers count.
    public static func permission(_ decisions: [PushPermissionDecision]) -> String? {
        let ordered = PushPermissionDecision.notificationDecisions.filter(decisions.contains)
        guard !ordered.isEmpty else { return nil }
        return "opencode.permission." + ordered.map(\.rawValue).joined(separator: ".")
    }

    /// Every permission category: one for each non-empty set of decisions a notification offers.
    public static var allPermissionCategories: [(identifier: String, decisions: [PushPermissionDecision])] {
        let all = PushPermissionDecision.notificationDecisions
        return (1..<(1 << all.count)).compactMap { mask in
            let decisions = all.enumerated().filter { mask & (1 << $0.offset) != 0 }.map(\.element)
            return permission(decisions).map { ($0, decisions) }
        }
    }

    /// A stable id for a question's option buttons (and text reply when `allowsText`).
    public static func formOptions(labels: [String], allowsText: Bool) -> String {
        var hash: UInt64 = 0xcbf2_9ce4_8422_2325
        for byte in (labels.joined(separator: "\u{1F}") + (allowsText ? "\u{1E}t" : "")).utf8 {
            hash ^= UInt64(byte)
            hash = hash &* 0x0000_0100_0000_01B3
        }
        return formOptionsPrefix + String(hash, radix: 16)
    }

    /// Most per-question categories kept that no delivered notification uses. Past it the
    /// unused ones are dropped.
    public static let keptUnusedFormCategories = 16

    /// Which per-question categories stay registered when `adding` joins `existing`.
    ///
    /// A category a delivered notification still uses (`inUse`) is always kept: without it that
    /// notification would lose its buttons. The unused ones fill what is left of `limit`, in
    /// identifier order so the choice is stable.
    public static func formCategoriesToKeep(
        existing: Set<String>,
        inUse: Set<String>,
        adding: String,
        limit: Int = keptUnusedFormCategories
    ) -> Set<String> {
        let forms = existing.filter { $0.hasPrefix(formOptionsPrefix) && $0 != adding }
        let used = forms.intersection(inUse)
        let room = max(0, limit - 1 - used.count)
        let unused = forms.subtracting(used).sorted().suffix(room)
        return used.union(unused).union([adding])
    }
}

public nonisolated enum PushAction {
    public static let allowOnce = "opencode.permission.once"
    public static let deny = "opencode.permission.reject"
    /// Text input: a form's typed answer, or a turn's new prompt.
    public static let reply = "opencode.reply"
    public static let formOptionPrefix = "opencode.form.option."

    /// Only Allow once and Deny have buttons; "Always allow" is answered in the app.
    public static func decision(_ identifier: String) -> PushPermissionDecision? {
        switch identifier {
        case allowOnce: .once
        case deny: .reject
        default: nil
        }
    }

    public static func formOption(_ index: Int) -> String {
        "\(formOptionPrefix)\(index)"
    }

    public static func formOptionIndex(_ identifier: String) -> Int? {
        guard identifier.hasPrefix(formOptionPrefix) else { return nil }
        return Int(identifier.dropFirst(formOptionPrefix.count))
    }
}

/// What a notification's buttons and tap need to find the server, the session and the request
/// again. Stored in the notification's `userInfo` under `userInfoKey`, as strings only.
public nonisolated struct PushNotificationTarget: Codable, Equatable, Sendable {
    public static let userInfoKey = "opencode.push"

    public var ref: String
    /// `<ref>:<id>`, the ledger key.
    public var key: String
    public var type: String
    public var time: Int64
    public var sessionID: String?
    public var directory: String?
    public var title: String?
    public var requestID: String?
    public var replySessionID: String?
    public var formID: String?
    public var fieldKey: String?
    public var fieldType: String?
    /// What each option button answers, by index.
    public var optionAnswers: [String]

    public init(
        ref: String,
        key: String,
        type: String,
        time: Int64,
        sessionID: String? = nil,
        directory: String? = nil,
        title: String? = nil,
        requestID: String? = nil,
        replySessionID: String? = nil,
        formID: String? = nil,
        fieldKey: String? = nil,
        fieldType: String? = nil,
        optionAnswers: [String] = []
    ) {
        self.ref = ref
        self.key = key
        self.type = type
        self.time = time
        self.sessionID = sessionID
        self.directory = directory
        self.title = title
        self.requestID = requestID
        self.replySessionID = replySessionID
        self.formID = formID
        self.fieldKey = fieldKey
        self.fieldType = fieldType
        self.optionAnswers = optionAnswers
    }

    /// The `userInfo` value: JSON text, so it survives the property-list round trip intact.
    public var userInfoValue: String {
        (try? String(data: JSONEncoder().encode(self), encoding: .utf8)) ?? "{}"
    }

    public static func from(userInfo: [AnyHashable: Any]) -> PushNotificationTarget? {
        guard let text = userInfo[userInfoKey] as? String, let data = text.data(using: .utf8) else { return nil }
        return try? JSONDecoder().decode(PushNotificationTarget.self, from: data)
    }
}

/// How one decrypted message is shown: text, category, thread and target. Pure, so the extension
/// and the app build the same notification and tests can check it.
public nonisolated struct PushNotificationPlan: Equatable, Sendable {
    public var title: String
    public var body: String
    /// Nil: no actions, the tap opens the session (or the app).
    public var categoryIdentifier: String?
    public var threadIdentifier: String
    public var target: PushNotificationTarget
    /// Labels of the option buttons when `categoryIdentifier` is a per-question category.
    public var optionLabels: [String]
    /// Whether that per-question category also takes a typed answer.
    public var optionsAllowText: Bool

    /// Nil for a message that shows nothing: a clear, or one without `body` or `id`.
    public static func make(message: PushMessage, ref: String, fallbackTitle: String = "OpenCode") -> PushNotificationPlan? {
        guard let id = message.id, let body = message.body, !body.isEmpty else { return nil }
        if case .clear = message.content { return nil }
        let title = message.title.flatMap { $0.isEmpty ? nil : $0 } ?? fallbackTitle
        var target = PushNotificationTarget(
            ref: ref,
            key: PushLedger.key(ref: ref, id: id),
            type: message.type,
            time: message.time,
            sessionID: message.sessionID,
            directory: message.directory,
            title: message.title
        )
        var plan = PushNotificationPlan(
            title: title,
            body: body,
            categoryIdentifier: nil,
            threadIdentifier: message.sessionID.map { "\(ref):\($0)" } ?? ref,
            target: target,
            optionLabels: [],
            optionsAllowText: false
        )
        switch message.content {
        case let .permission(request):
            plan.body = permissionBody(body: body, request: request)
            target.requestID = request.requestID
            target.replySessionID = request.replySessionID
            plan.categoryIdentifier = PushCategory.permission(request.offeredDecisions)
        case let .form(request):
            target.formID = request.formID
            target.replySessionID = request.replySessionID
            if let field = request.replyField {
                target.fieldKey = field.key
                target.fieldType = field.type
                // Every option or none: a subset would hide a choice. A multiselect answer can
                // hold several options, which one button can't say.
                let room = PushCategory.optionButtonRoom(allowsText: field.acceptsTypedAnswer)
                let fitsButtons = field.kind == .string && field.choices.count <= room
                let buttons = fitsButtons ? field.choices : []
                if !buttons.isEmpty {
                    target.optionAnswers = buttons.map(\.replyValue)
                    plan.optionLabels = buttons.map(\.label)
                    plan.optionsAllowText = field.acceptsTypedAnswer
                    plan.categoryIdentifier = PushCategory.formOptions(labels: plan.optionLabels, allowsText: field.acceptsTypedAnswer)
                } else if field.acceptsTypedAnswer {
                    plan.categoryIdentifier = PushCategory.formReply
                }
            }
        case let .turn(result):
            if let text = result.text?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty {
                plan.body = text
            }
            if message.sessionID != nil {
                plan.categoryIdentifier = PushCategory.turn
            }
        case .clear, .other:
            break
        }
        plan.target = target
        return plan
    }

    /// `body`, then each resource on its own line, or how many there are when they were left out.
    static func permissionBody(body: String, request: PushPermissionRequest) -> String {
        var lines = [body]
        lines.append(contentsOf: request.resources.filter { !$0.isEmpty })
        if request.resources.isEmpty, let count = request.resourceCount, count > 0 {
            lines.append("(\(count))")
        }
        return lines.joined(separator: "\n")
    }
}
