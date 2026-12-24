import Foundation

protocol MessageRemote: Sendable {
    func listMessages(sessionID: String, directory: String?) async throws -> [Message]
    func listMessagePage(sessionID: String, directory: String?, query: MessageHistoryQuery) async throws -> MessageHistoryPage
    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws
    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory: String?) async throws
    /// One message, mapped like a message of the list (v1 `GET /session/{id}/message/{messageID}`,
    /// v2 `GET /api/session/{id}/message/{messageID}`).
    func getMessage(sessionID: String, messageID: String, directory: String?) async throws -> Message
}

nonisolated enum MessageRemoteError: Error, Equatable {
    case messageNotFound
}

extension MessageRemote {
    func getMessage(sessionID _: String, messageID _: String, directory _: String?) async throws -> Message {
        throw MessageRemoteError.messageNotFound
    }

    func listMessagePage(
        sessionID _: String,
        directory _: String?,
        query _: MessageHistoryQuery
    ) async throws -> MessageHistoryPage {
        throw MessageHistoryPagingError.pageRequestNotImplemented
    }
}

struct V1MessageRemote: MessageRemote, Sendable {
    private let api: any MessagesAPI
    private let adapter: MessageDomainAdapter

    init(api: any MessagesAPI, adapter: MessageDomainAdapter) {
        self.api = api
        self.adapter = adapter
    }

    func listMessages(sessionID: String, directory: String?) async throws -> [Message] {
        try await api.listMessages(sessionID: sessionID, directory: directory).map(adapter.message)
    }

    func listMessagePage(
        sessionID: String,
        directory: String?,
        query: MessageHistoryQuery
    ) async throws -> MessageHistoryPage {
        let (dtos, nextCursor) = try await api.listMessagesPage(
            sessionID: sessionID,
            directory: directory,
            limit: query.limit,
            before: query.olderCursor
        )
        return MessageHistoryPage(
            messages: dtos.map(adapter.message),
            olderCursor: nextCursor,
            hasOlder: nextCursor != nil
        )
    }

    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws {
        try await api.sendPromptAsync(
            sessionID: sessionID,
            body: adapter.sendRequest(options: options),
            attachments: options.inlineAttachments,
            directory: directory
        )
    }

    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory: String?) async throws {
        try await api.runShell(sessionID: sessionID, body: adapter.v1ShellRequest(options: options), directory: directory)
    }

    func getMessage(sessionID: String, messageID: String, directory: String?) async throws -> Message {
        adapter.message(from: try await api.getMessage(sessionID: sessionID, messageID: messageID, directory: directory))
    }
}

struct V2MessageRemote: MessageRemote, Sendable {
    private let api: any MessagesAPI
    private let adapter: MessageDomainAdapter
    /// The inbox read with a two-step open's first frame, reused once by its authoritative tail.
    private let firstFrameInbox: FirstFrameInbox

    init(api: any MessagesAPI, adapter: MessageDomainAdapter, firstFrameInbox: FirstFrameInbox = FirstFrameInbox()) {
        self.api = api
        self.adapter = adapter
        self.firstFrameInbox = firstFrameInbox
    }

    func listMessages(sessionID: String, directory: String?) async throws -> [Message] {
        let messages = adapter.messages(fromV2: try await api.listMessagesV2(sessionID: sessionID, directory: directory))
        return merge(messages, inbox: await inboxOrNil(sessionID: sessionID))
    }

    func listMessagePage(
        sessionID: String,
        directory: String?,
        query: MessageHistoryQuery
    ) async throws -> MessageHistoryPage {
        let order: String?
        let cursor: String?
        switch query {
        case .newest:
            order = "desc"
            cursor = nil
        case .older(let olderCursor, _):
            order = nil
            cursor = olderCursor
        }
        // The tail's inbox read runs next to the page read, not after it. A two-step open reads
        // the inbox with its first frame only; the full tail right after reuses that answer.
        let isFirstFrame = query == .newest(limit: MessageHistoryPaging.firstFrameLimit)
        let reused = query.isTail && !isFirstFrame ? firstFrameInbox.take(sessionID: sessionID) : nil
        async let inbox = query.isTail && reused == nil ? inboxOrNil(sessionID: sessionID) : reused
        let (dtos, nextCursor) = try await api.listMessagesV2Page(
            sessionID: sessionID,
            directory: directory,
            limit: query.limit,
            order: order,
            cursor: cursor
        )
        let messages = adapter.messages(fromV2: Array(dtos.reversed()))
        let pending = await inbox
        if isFirstFrame, let pending {
            firstFrameInbox.store(pending, sessionID: sessionID)
        }
        return MessageHistoryPage(
            // desc / cursor-desc pages are newest-first. Reverse exactly once.
            messages: query.isTail ? merge(messages, inbox: pending) : messages,
            olderCursor: nextCursor,
            hasOlder: nextCursor != nil
        )
    }

    /// The session's inbox, or nil when it could not be read (the transcript still shows).
    private func inboxOrNil(sessionID: String) async -> [V2InboxItemDTO]? {
        do {
            return try await api.listInboxV2(sessionID: sessionID)
        } catch {
            DiagnosticLog.warning(.chat, "inbox merge failed session=\(sessionID) \(DiagnosticLogCause.summarize(error))")
            return nil
        }
    }

    private func merge(_ messages: [Message], inbox: [V2InboxItemDTO]?) -> [Message] {
        guard let inbox else { return messages }
        return adapter.mergeInbox(messages: messages, inbox: inbox)
    }

    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws {
        try await V2SessionSelectionApplier(api: api).apply(
            sessionID: sessionID,
            agent: options.mode,
            model: adapter.v2SwitchModelRequest(options: options),
            directory: directory
        )
        try await api.sendPromptV2(
            sessionID: sessionID,
            body: adapter.v2PromptRequest(options: options),
            attachments: options.inlineAttachments,
            directory: directory
        )
    }

    /// Like the TUI, a shell command leaves the session's agent and model alone: v2 runs it
    /// outside the agent loop.
    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory _: String?) async throws {
        try await api.runShellV2(sessionID: sessionID, body: adapter.v2ShellRequest(options: options))
    }

    func getMessage(sessionID: String, messageID: String, directory _: String?) async throws -> Message {
        let dto = try await api.getMessageV2(sessionID: sessionID, messageID: messageID)
        let messages = adapter.messages(fromV2: [dto])
        guard let message = messages.first(where: { $0.id == messageID }) ?? messages.first else {
            throw MessageRemoteError.messageNotFound
        }
        return message
    }
}

struct ProtocolSelectedMessageRemote: MessageRemote, Sendable {
    private let v1: V1MessageRemote
    private let v2: V2MessageRemote
    private let activeConnectionManager: ActiveConnectionManager?

    init(
        api: any MessagesAPI,
        adapter: MessageDomainAdapter,
        activeConnectionManager: ActiveConnectionManager? = nil
    ) {
        self.v1 = V1MessageRemote(api: api, adapter: adapter)
        self.v2 = V2MessageRemote(api: api, adapter: adapter)
        self.activeConnectionManager = activeConnectionManager
    }

    private func selected() async -> any MessageRemote {
        if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
            return v2
        }
        return v1
    }

    func listMessages(sessionID: String, directory: String?) async throws -> [Message] {
        try await selected().listMessages(sessionID: sessionID, directory: directory)
    }

    func listMessagePage(
        sessionID: String,
        directory: String?,
        query: MessageHistoryQuery
    ) async throws -> MessageHistoryPage {
        try await selected().listMessagePage(sessionID: sessionID, directory: directory, query: query)
    }

    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws {
        try await selected().sendPromptAsync(sessionID: sessionID, options: options, directory: directory)
    }

    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory: String?) async throws {
        try await selected().runShellCommand(sessionID: sessionID, options: options, directory: directory)
    }

    func getMessage(sessionID: String, messageID: String, directory: String?) async throws -> Message {
        try await selected().getMessage(sessionID: sessionID, messageID: messageID, directory: directory)
    }
}

/// One-shot hand-off of a session's inbox from a two-step open's first frame to the full tail
/// read right after it (#1263), so an uncached v2 open reads the inbox once. Unused for longer
/// than ``maxAgeMs`` it is dropped; ``invalidate(sessionID:)`` drops it at once. Inbox events
/// during the open still apply live on top of the tail.
nonisolated final class FirstFrameInbox: @unchecked Sendable {
    static let maxAgeMs: Int64 = 5_000

    private let lock = NSLock()
    private let nowMs: @Sendable () -> Int64
    private var stored: [String: (items: [V2InboxItemDTO], atMs: Int64)] = [:]

    init(nowMs: @escaping @Sendable () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1_000) }) {
        self.nowMs = nowMs
    }

    func store(_ items: [V2InboxItemDTO], sessionID: String) {
        let now = nowMs()
        lock.withLock {
            stored = stored.filter { now - $0.value.atMs < Self.maxAgeMs }
            stored[sessionID] = (items, now)
        }
    }

    func take(sessionID: String) -> [V2InboxItemDTO]? {
        let now = nowMs()
        return lock.withLock {
            guard let entry = stored.removeValue(forKey: sessionID), now - entry.atMs < Self.maxAgeMs else { return nil }
            return entry.items
        }
    }

    func invalidate(sessionID: String) {
        lock.withLock { _ = stored.removeValue(forKey: sessionID) }
    }
}
