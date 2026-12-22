import Foundation

/// From a received envelope to a decision: look up the ref's shared key, open the box, read the
/// message and check it against the ledger. The Notification Service Extension uses it for alert
/// pushes and the app for silent ones.
public nonisolated enum PushReceiver {
    public enum Decision: Equatable, Sendable {
        /// Show this, replacing whatever is shown under the same key.
        case show(PushNotificationPlan)
        /// Remove the notifications under these keys.
        case clear(keys: [String])
        /// The ledger says it's out of date.
        case outdated
        /// Nothing to show: no `id` or `body`.
        case empty
        /// No key for the ref, or the box doesn't open. The relay's generic text stays.
        case unreadable
        /// A push for a ref this phone forgot (turned off, or its profile removed) that the server
        /// couldn't be told about yet. Nothing is shown.
        case forgotten
    }

    public static func message(in envelope: PushEnvelope, keys: any PushKeyStore) -> PushMessage? {
        guard let sharedKey = keys.sharedKey(ref: envelope.ref),
              let text = try? PushCrypto.open(box: envelope.box, ref: envelope.ref, sharedKey: sharedKey)
        else { return nil }
        return PushMessage.parse(text)
    }

    public static func receive(
        _ envelope: PushEnvelope,
        keys: any PushKeyStore,
        ledger: any PushLedgerStore,
        tombstones: (any PushTombstoneStore)? = nil,
        nowMs: Int64
    ) -> Decision {
        guard let message = message(in: envelope, keys: keys) else {
            // Only a ref without a readable message is checked: a key that is there wins.
            if tombstones?.read().contains(ref: envelope.ref, now: nowMs) == true {
                DiagnosticLog.info(.connection, "push for a forgotten ref")
                return .forgotten
            }
            DiagnosticLog.info(.connection, "push unreadable")
            return .unreadable
        }
        return decide(message, ref: envelope.ref, ledger: ledger, nowMs: nowMs)
    }

    public static func decide(_ message: PushMessage, ref: String, ledger: any PushLedgerStore, nowMs: Int64) -> Decision {
        if case let .clear(ids) = message.content {
            let removable: [String] = ledger.update { ledger in
                ids.map { PushLedger.key(ref: ref, id: $0) }
                    .filter { ledger.shouldRemove(key: $0, clearTime: message.time, now: nowMs) }
            }
            DiagnosticLog.info(.connection, "push clear named=\(ids.count) removable=\(removable.count)")
            return .clear(keys: removable)
        }
        guard let plan = PushNotificationPlan.make(message: message, ref: ref) else { return .empty }
        let fresh = ledger.update { $0.shouldShow(key: plan.target.key, time: message.time, now: nowMs) }
        guard fresh else {
            DiagnosticLog.info(.connection, "push outdated type=\(message.type)")
            return .outdated
        }
        return .show(plan)
    }
}
