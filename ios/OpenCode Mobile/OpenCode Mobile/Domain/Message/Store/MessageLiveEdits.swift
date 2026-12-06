import Foundation

/// What a session's own live events changed while a REST page for it was in flight.
///
/// The server reads the page at some unknown moment inside that window. A part the stream
/// did not touch can only be stale locally, so the page wins for it. A part the stream did
/// touch keeps its live copy: the ordered stream delivers every later change on top of it,
/// while the page's copy may already contain deltas that are still on their way and would
/// then be applied twice (#1203).
nonisolated struct MessageLiveEdits: Sendable {
    /// Messages whose info or parts the stream changed, in no particular order.
    private(set) var messageIDs: Set<String> = []
    /// The infos the stream delivered, in order. Live infos are partial projections (a v2 step
    /// info has no times or model), so the page stays the info authority and these are applied
    /// onto it again in the same locked commit, the way the live path merges any info.
    private(set) var infoUpdates: [[String: AnySendable]] = []
    private(set) var partIDsByMessage: [String: Set<String>] = [:]
    private(set) var removedMessageIDs: Set<String> = []
    private(set) var removedPartIDsByMessage: [String: Set<String>] = [:]
    /// Each touched text or reasoning part's shown text before the window first edited it.
    private var baseTextByPart: [String: String] = [:]
    /// A revert cannot be placed against a page read at an unknown moment; reload instead.
    private(set) var requiresReload = false

    var isEmpty: Bool {
        messageIDs.isEmpty && removedMessageIDs.isEmpty && removedPartIDsByMessage.isEmpty && !requiresReload
    }

    // Edits are noted from the event before it reaches the store, so a commit never runs on a
    // store that already holds an edit these do not name. Naming one that changed nothing only
    // keeps that part's live copy, which is safe.

    mutating func noteInfo(messageID: String, info: [String: AnySendable]) {
        infoUpdates.append(info)
        messageIDs.insert(messageID)
        removedMessageIDs.remove(messageID)
    }

    /// `baseText` is the part's shown text before this edit; only the first edit's is kept.
    mutating func notePart(messageID: String, partID: String, baseText: String?) {
        if isNewPart(messageID: messageID, partID: partID) {
            baseTextByPart[Self.key(messageID, partID)] = baseText ?? ""
        }
        messageIDs.insert(messageID)
        partIDsByMessage[messageID, default: []].insert(partID)
        removedPartIDsByMessage[messageID]?.remove(partID)
    }

    func touchesAnyPart(messageID: String) -> Bool {
        partIDsByMessage[messageID]?.isEmpty == false
    }

    func isNewPart(messageID: String, partID: String) -> Bool {
        partIDsByMessage[messageID]?.contains(partID) != true
    }

    func baseText(messageID: String, partID: String) -> String {
        baseTextByPart[Self.key(messageID, partID)] ?? ""
    }

    /// Whether a touched text or reasoning part keeps its live copy over the page's text.
    ///
    /// Text grows by appending. A live copy that extends the page is at least as new (taking the
    /// page could replay deltas still on their way). Otherwise, a page that extends the part's
    /// text from before the window is the same stream further on, so the live copy missed
    /// deltas and the page wins. A page that does not is stale, and the live copy wins.
    static func keepsLiveText(shown: String, page: String, base: String) -> Bool {
        if shown.hasPrefix(page) { return true }
        return !page.hasPrefix(base)
    }

    private static func key(_ messageID: String, _ partID: String) -> String {
        "\(messageID)\u{0000}\(partID)"
    }

    mutating func noteRemovedMessage(_ messageID: String) {
        removedMessageIDs.insert(messageID)
        messageIDs.remove(messageID)
        infoUpdates.removeAll { $0["id"]?.stringValue == messageID }
        partIDsByMessage.removeValue(forKey: messageID)
        removedPartIDsByMessage.removeValue(forKey: messageID)
    }

    mutating func noteRemovedPart(messageID: String, partID: String) {
        removedPartIDsByMessage[messageID, default: []].insert(partID)
        partIDsByMessage[messageID]?.remove(partID)
    }

    mutating func noteRevert() {
        requiresReload = true
    }

    func touchesPart(messageID: String, partID: String) -> Bool {
        partIDsByMessage[messageID]?.contains(partID) == true
    }

    func removedPart(messageID: String, partID: String) -> Bool {
        removedPartIDsByMessage[messageID]?.contains(partID) == true
    }
}

/// How a page commit under live edits went (#1203).
nonisolated enum LiveMergeOutcome: Sendable, Equatable {
    /// The store changed since the revision the merge was computed for; nothing was written.
    case revisionChanged
    case merged
    /// Merged, but a touched text part took the page over a live copy that is neither a prefix
    /// nor an extension of it, so a live delta may be lost: a follow-up reload must settle it.
    case mergedLosingLiveText
}

/// Test-only seam for `MessageSync`: a hook runs at each commit attempt (after the revision was
/// read, before the compare-and-set), right after a successful merge, and on both sides of every
/// publish of the frame (a page or older history, and a live frame). It never runs while a lock
/// is held, so a test can wait in it for a signal from the other side. Production passes no hook.
nonisolated enum LiveCommitStage: Sendable, Equatable {
    case attempt(Int)
    case merged
    /// About to read the store and publish it (a page, older history, backfill, a seed).
    case publishing
    /// That publish is done and the publish lock released.
    case published
    /// The event loop applied a live change and is about to build its frame.
    case liveFraming
    /// That live frame is published and the publish lock released.
    case livePublished
}
