import Foundation

/// The relay's FCM data field `envelope`: JSON text `{"v": 2, "ref": "<uuid>", "box": "<base64>"}`
/// (contract §3).
public nonisolated struct PushEnvelope: Equatable, Sendable {
    public static let payloadKey = "envelope"
    static let supportedVersion = 2

    public let ref: String
    public let box: String

    public init(ref: String, box: String) {
        self.ref = ref
        self.box = box
    }

    /// Reads the envelope out of a push's `userInfo`.
    public static func from(payload: [AnyHashable: Any]) -> PushEnvelope? {
        (payload[payloadKey] as? String).flatMap(parse)
    }

    public static func parse(_ text: String) -> PushEnvelope? {
        guard let json = LenientJSON(text: text),
              json.integer("v") == supportedVersion,
              let ref = json.string("ref"), PushCrypto.isValidRef(ref),
              let box = json.string("box"), !box.isEmpty
        else { return nil }
        return PushEnvelope(ref: ref, box: box)
    }
}

/// What the server put in a box: one message of opencode's push format (`specs/v2/push.md`).
///
/// The spec only ever adds keys and asks clients to treat everything but `v` and `type` as
/// optional, so a key with an unexpected type reads as absent and unknown keys are skipped.
public nonisolated struct PushMessage: Equatable, Sendable {
    /// The message format this app reads (`v`).
    public static let readableVersion = 1

    public var version: Int
    public var type: String
    public var id: String?
    public var time: Int64
    public var sessionID: String?
    public var directory: String?
    public var needsAttention: Bool
    public var title: String?
    public var body: String?
    public var content: Content

    public enum Content: Equatable, Sendable {
        case permission(PushPermissionRequest)
        case form(PushFormRequest)
        case turn(PushTurnResult)
        case clear(ids: [String])
        /// A `type` or `v` this app doesn't read, or a request without the ids its reply needs.
        /// Shown with `title` and `body` only.
        case other
    }

    public init(
        version: Int = PushMessage.readableVersion,
        type: String,
        id: String? = nil,
        time: Int64 = 0,
        sessionID: String? = nil,
        directory: String? = nil,
        needsAttention: Bool = false,
        title: String? = nil,
        body: String? = nil,
        content: Content = .other
    ) {
        self.version = version
        self.type = type
        self.id = id
        self.time = time
        self.sessionID = sessionID
        self.directory = directory
        self.needsAttention = needsAttention
        self.title = title
        self.body = body
        self.content = content
    }

    /// Nil when `text` is not a JSON object with a numeric `v` and a string `type`.
    public static func parse(_ text: String) -> PushMessage? {
        guard let json = LenientJSON(text: text),
              let version = json.integer("v"),
              let type = json.string("type")
        else { return nil }
        var message = PushMessage(
            version: version,
            type: type,
            id: json.string("id"),
            time: json.integer64("time") ?? 0,
            sessionID: json.string("sessionID").flatMap(PushPathID.checked),
            directory: json.string("directory"),
            needsAttention: json.flag("attention"),
            title: json.string("title"),
            body: json.string("body")
        )
        guard version == readableVersion else { return message }
        let data = json.object("data") ?? LenientJSON()
        switch type {
        case "permission":
            message.content = PushPermissionRequest(data).map(Content.permission) ?? .other
        case "form":
            message.content = PushFormRequest(data).map(Content.form) ?? .other
        case "turn":
            message.content = .turn(PushTurnResult(data))
        case "clear":
            message.content = .clear(ids: json.strings("ids"))
        default:
            break
        }
        return message
    }
}

/// `type: "permission"`: an approval the agent waits for.
public nonisolated struct PushPermissionRequest: Equatable, Sendable {
    public var requestID: String
    /// The session that asked (a subagent's own), which the reply goes to.
    public var replySessionID: String
    public var resources: [String]
    /// How many resources there are when the server left them out to fit.
    public var resourceCount: Int?
    /// The replies the server allows, in its order; values this app doesn't know are dropped.
    public var decisions: [PushPermissionDecision]
    /// Something was cut: never approve from the notification.
    public var truncated: Bool

    public init(
        requestID: String,
        replySessionID: String,
        resources: [String] = [],
        resourceCount: Int? = nil,
        decisions: [PushPermissionDecision] = [],
        truncated: Bool = false
    ) {
        self.requestID = requestID
        self.replySessionID = replySessionID
        self.resources = resources
        self.resourceCount = resourceCount
        self.decisions = decisions
        self.truncated = truncated
    }

    /// The decisions a notification offers: Allow once and Deny. "Always allow" stays in the app,
    /// where the user sees what it would allow from then on. The spec: don't approve a cut request
    /// without reading the full one first, so a truncated request can only be refused.
    public var offeredDecisions: [PushPermissionDecision] {
        let offered = decisions.filter(PushPermissionDecision.notificationDecisions.contains)
        return truncated ? offered.filter { $0 == .reject } : offered
    }

    init?(_ data: LenientJSON) {
        guard let requestID = data.string("requestID").flatMap(PushPathID.checked),
              let replySessionID = data.string("replySessionID").flatMap(PushPathID.checked)
        else { return nil }
        self.init(
            requestID: requestID,
            replySessionID: replySessionID,
            resources: data.strings("resources"),
            resourceCount: data.integer("resourceCount"),
            decisions: data.strings("decisions").compactMap(PushPermissionDecision.init(rawValue:)),
            truncated: data.flag("truncated")
        )
    }
}

/// `type: "form"`: a question the agent waits on.
public nonisolated struct PushFormRequest: Equatable, Sendable {
    public var formID: String
    public var replySessionID: String
    /// How many fields the form has; `fields` may hold fewer.
    public var fieldCount: Int?
    public var inlineReply: Bool
    public var fields: [PushFormField]

    public init(formID: String, replySessionID: String, fieldCount: Int? = nil, inlineReply: Bool = false, fields: [PushFormField] = []) {
        self.formID = formID
        self.replySessionID = replySessionID
        self.fieldCount = fieldCount
        self.inlineReply = inlineReply
        self.fields = fields
    }

    init?(_ data: LenientJSON) {
        guard let formID = data.string("formID").flatMap(PushPathID.checked),
              let replySessionID = data.string("replySessionID").flatMap(PushPathID.checked)
        else { return nil }
        self.init(
            formID: formID,
            replySessionID: replySessionID,
            fieldCount: data.integer("fieldCount"),
            inlineReply: data.flag("inlineReply"),
            fields: data.objects("fields").compactMap(PushFormField.init)
        )
    }

    /// The field a notification can answer by itself. The spec allows a reply from the message
    /// only with `inlineReply`, every field present, and field types the app knows; this app
    /// answers a single `string` or `multiselect` field.
    public var replyField: PushFormField? {
        guard inlineReply, let fieldCount, fieldCount == 1, fields.count == 1,
              let field = fields.first, field.kind != nil
        else { return nil }
        return field
    }
}

public nonisolated struct PushFormField: Equatable, Sendable {
    public enum Kind: String, Sendable {
        case string
        case multiselect
    }

    public var key: String
    /// The raw `type`; `kind` is nil for types the notification can't answer.
    public var type: String
    public var title: String?
    /// `custom`: a typed answer is accepted.
    public var acceptsTypedAnswer: Bool
    public var choices: [PushFormChoice]

    public var kind: Kind? { Kind(rawValue: type) }

    public init(key: String, type: String, title: String? = nil, acceptsTypedAnswer: Bool = false, choices: [PushFormChoice] = []) {
        self.key = key
        self.type = type
        self.title = title
        self.acceptsTypedAnswer = acceptsTypedAnswer
        self.choices = choices
    }

    init?(_ json: LenientJSON) {
        guard let key = json.string("key"), let type = json.string("type") else { return nil }
        self.init(
            key: key,
            type: type,
            title: json.string("title"),
            acceptsTypedAnswer: json.flag("custom"),
            choices: json.objects("options").compactMap(PushFormChoice.init)
        )
    }
}

public nonisolated struct PushFormChoice: Equatable, Sendable {
    public var label: String
    /// Sent only when it differs from the label.
    public var value: String?

    /// What the reply carries for this choice.
    public var replyValue: String { value ?? label }

    public init(label: String, value: String? = nil) {
        self.label = label
        self.value = value
    }

    init?(_ json: LenientJSON) {
        guard let label = json.string("label") else { return nil }
        self.init(label: label, value: json.string("value"))
    }
}

/// `type: "turn"`: a top-level session finished or failed.
public nonisolated struct PushTurnResult: Equatable, Sendable {
    public var outcome: String?
    /// An excerpt of the answer, for display only.
    public var text: String?

    public init(outcome: String? = nil, text: String? = nil) {
        self.outcome = outcome
        self.text = text
    }

    init(_ data: LenientJSON) {
        self.init(outcome: data.string("outcome"), text: data.string("text"))
    }
}

/// A permission reply the server may list in `decisions`.
public nonisolated enum PushPermissionDecision: String, CaseIterable, Codable, Sendable, Equatable {
    case once
    case always
    case reject

    /// The decisions a notification button can send.
    public static let notificationDecisions: [PushPermissionDecision] = [.once, .reject]
}

/// Ids from a message that the app puts into a request path. Only letters, digits, `_` and `-`
/// (up to 128) pass, so a crafted id can't add path segments, a query or encoded characters.
public nonisolated enum PushPathID {
    public static func checked(_ value: String) -> String? {
        guard !value.isEmpty, value.unicodeScalars.count <= 128,
              value.unicodeScalars.allSatisfy({ scalar in
                  scalar.isASCII && (CharacterSet.alphanumerics.contains(scalar) || scalar == "_" || scalar == "-")
              })
        else { return nil }
        return value
    }
}

/// Typed reads of a JSON object where a value of the wrong type counts as missing.
nonisolated struct LenientJSON {
    private let values: [String: Any]

    init(_ values: [String: Any] = [:]) {
        self.values = values
    }

    init?(text: String) {
        guard let data = text.data(using: .utf8),
              let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        else { return nil }
        values = object
    }

    func string(_ key: String) -> String? {
        values[key] as? String
    }

    /// Whole JSON numbers only; booleans and fractions are not integers.
    func integer64(_ key: String) -> Int64? {
        guard let number = values[key] as? NSNumber, !Self.isBoolean(number) else { return nil }
        let double = number.doubleValue
        guard double.isFinite, double == double.rounded(.towardZero), abs(double) <= 9_007_199_254_740_991 else { return nil }
        return number.int64Value
    }

    func integer(_ key: String) -> Int? {
        integer64(key).flatMap { Int(exactly: $0) }
    }

    /// True only for a JSON `true`.
    func flag(_ key: String) -> Bool {
        guard let number = values[key] as? NSNumber, Self.isBoolean(number) else { return false }
        return number.boolValue
    }

    func strings(_ key: String) -> [String] {
        (values[key] as? [Any])?.compactMap { $0 as? String } ?? []
    }

    func object(_ key: String) -> LenientJSON? {
        (values[key] as? [String: Any]).map(LenientJSON.init)
    }

    func objects(_ key: String) -> [LenientJSON] {
        (values[key] as? [Any])?.compactMap { ($0 as? [String: Any]).map(LenientJSON.init) } ?? []
    }

    private static func isBoolean(_ number: NSNumber) -> Bool {
        CFGetTypeID(number) == CFBooleanGetTypeID()
    }
}
