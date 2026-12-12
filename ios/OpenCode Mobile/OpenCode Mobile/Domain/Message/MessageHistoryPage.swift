import Foundation

nonisolated enum MessageHistoryPaging {
    static let tailLimit = 20
    static let olderPageLimit = 200
    static let splitTurnPageLimit = 20
    static let maxSplitTurnBackfillPages = 3
    /// `FIRST_FRAME_LIMIT`: an open with nothing cached first asks for this many, paints, then
    /// reads the authoritative tail of ``tailLimit``.
    static let firstFrameLimit = 12
    /// `PREFETCH_COUNT`: transcripts warmed from Home, one at a time, at P3.
    static let prefetchCount = 3
    /// Tail size a prefetch writes to the Session Cache.
    static let prefetchLimit = 12
}

nonisolated enum MessageHistoryPagingError: Error, Equatable, Sendable {
    case pageRequestNotImplemented
}

nonisolated enum MessageHistoryQuery: Equatable, Sendable {
    case newest(limit: Int)
    case older(cursor: String, limit: Int)

    var limit: Int {
        switch self {
        case .newest(let limit), .older(_, let limit):
            limit
        }
    }

    var olderCursor: String? {
        switch self {
        case .newest:
            nil
        case .older(let cursor, _):
            cursor
        }
    }

    var isTail: Bool {
        switch self {
        case .newest:
            true
        case .older:
            false
        }
    }
}

nonisolated struct MessageHistoryPage: Equatable, Sendable {
    var messages: [Message]
    var olderCursor: String?
    var hasOlder: Bool

    init(messages: [Message], olderCursor: String?, hasOlder: Bool) {
        self.messages = messages
        self.olderCursor = olderCursor.flatMap { $0.isEmpty ? nil : $0 }
        self.hasOlder = hasOlder && self.olderCursor != nil
    }

    static func complete(_ messages: [Message]) -> MessageHistoryPage {
        MessageHistoryPage(messages: messages, olderCursor: nil, hasOlder: false)
    }
}

typealias MessagePageFetcher = @Sendable (String, String?, MessageHistoryQuery) async throws -> MessageHistoryPage
