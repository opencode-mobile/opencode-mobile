import Foundation

/// Named single-writer reducer facade. MessageSync owns transport/recovery;
/// this type owns apply/revision and live-frame splicing.
nonisolated final class SessionMessageEngine: @unchecked Sendable {
    private let store: InMemoryMessageStore

    init(store: InMemoryMessageStore) {
        self.store = store
    }

    func apply(sessionID: String, patch: MessagePatch) -> MessageStoreApplyResult {
        store.apply(sessionID: sessionID, patch: patch)
    }

    func replaceAll(sessionID: String, messages: [Message]) {
        store.replaceAll(sessionID: sessionID, messages: messages)
    }

    func replaceAllIfRevision(
        sessionID: String,
        messages: [Message],
        expectedRevision: UInt64
    ) -> Bool {
        store.replaceAllIfRevision(
            sessionID: sessionID,
            messages: messages,
            expectedRevision: expectedRevision
        )
    }

    func mergeAuthoritativeIfRevision(
        sessionID: String,
        messages: [Message],
        expectedRevision: UInt64
    ) -> Bool {
        store.mergeAuthoritativeIfRevision(
            sessionID: sessionID,
            messages: messages,
            expectedRevision: expectedRevision
        )
    }

    func mergeAuthoritativeIfRevision(
        sessionID: String,
        messages: [Message],
        expectedRevision: UInt64,
        preserving edits: MessageLiveEdits
    ) -> LiveMergeOutcome {
        store.mergeAuthoritativeIfRevision(
            sessionID: sessionID,
            messages: messages,
            expectedRevision: expectedRevision,
            preserving: edits
        )
    }

    func prependOlderIfRevision(
        sessionID: String,
        older: [Message],
        expectedRevision: UInt64
    ) -> Bool {
        store.prependOlderIfRevision(
            sessionID: sessionID,
            older: older,
            expectedRevision: expectedRevision
        )
    }

    func hydrateMedia(sessionID: String, from messages: [Message]) -> Bool {
        store.hydrateMedia(sessionID: sessionID, from: messages)
    }

    func messages(sessionID: String) -> [Message] {
        store.messages(sessionID: sessionID)
    }

    func message(sessionID: String, messageID: String) -> Message? {
        store.message(sessionID: sessionID, messageID: messageID)
    }

    func revision(sessionID: String) -> UInt64 {
        store.revision(sessionID: sessionID)
    }

    func isRestSeededMessage(sessionID: String, messageID: String) -> Bool {
        store.isRestSeededMessage(sessionID: sessionID, messageID: messageID)
    }

    func hasStreamingText(sessionID: String) -> Bool {
        store.hasStreamingText(sessionID: sessionID)
    }

    func finishStreamingText(sessionID: String) {
        store.finishStreamingText(sessionID: sessionID)
    }

    func clear() {
        store.clear()
    }

    /// Drops every message, part and raw info held for one session.
    func release(sessionID: String) {
        store.release(sessionID: sessionID)
    }

    func retains(sessionID: String) -> Bool {
        store.retains(sessionID: sessionID)
    }

    /// Live SSE publishability without scanning the full message list.
    func shouldPublishLive(_ changeSet: SessionChangeSet) -> Bool {
        !changeSet.changedPartIDsByMessage.isEmpty
            || !changeSet.removedMessageIDs.isEmpty
            || !changeSet.streamingStateChangedIDs.isEmpty
            || !changeSet.pickupStateChangedIDs.isEmpty
            || !changeSet.failureChangedIDs.isEmpty
    }

    /// Build the next published frame by splicing changed message IDs into
    /// `previous`, or fully rebuilding on structural inserts/removals.
    func frameAfterChange(
        sessionID: String,
        changeSet: SessionChangeSet,
        previous: [Message]?
    ) -> [Message] {
        if previous == nil
            || changeSet.structuralChange
            || !changeSet.insertedMessageIDs.isEmpty
            || !changeSet.removedMessageIDs.isEmpty
        {
            return store.messages(sessionID: sessionID)
        }
        var indexByID: [String: Int] = [:]
        indexByID.reserveCapacity(previous!.count)
        for (index, message) in previous!.enumerated() {
            indexByID[message.id] = index
        }
        if changeSet.changedMessageIDs.contains(where: { indexByID[$0] == nil }) {
            return store.messages(sessionID: sessionID)
        }
        var next = previous!
        for id in changeSet.changedMessageIDs {
            guard let updated = store.message(sessionID: sessionID, messageID: id) else { continue }
            if let index = indexByID[id] {
                next[index] = updated
            }
        }
        return next
    }
}
