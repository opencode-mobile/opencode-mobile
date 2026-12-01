import Foundation
import OpenCodeKit
import UserNotifications

/// Opens OpenCode Mobile's encrypted pushes (#1171). The relay sends an alert that reads "New
/// activity" with `mutable-content`; this extension finds the ref's shared key in the Keychain
/// group it shares with the app, opens the box, and replaces the text, category, thread and
/// target. When it can't open the box it leaves the generic text, unless the ref is one the app
/// forgot (notifications turned off, or the profile removed): then it shows nothing.
final class NotificationService: UNNotificationServiceExtension {
    private let delivery = Delivery()

    override func didReceive(
        _ request: UNNotificationRequest,
        withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void
    ) {
        let content = (request.content.mutableCopy() as? UNMutableNotificationContent) ?? UNMutableNotificationContent()
        delivery.start(handler: contentHandler, fallback: content)

        guard let envelope = PushEnvelope.from(payload: request.content.userInfo) else {
            delivery.finish(content)
            return
        }
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let decision = PushReceiver.receive(
            envelope,
            keys: KeychainPushKeyStore(),
            ledger: KeychainPushLedgerStore(),
            tombstones: KeychainPushTombstoneStore(),
            nowMs: nowMs
        )
        let center = UNUserNotificationCenter.current()
        switch decision {
        case let .show(plan):
            apply(plan, to: content)
            Task { [delivery] in
                if !plan.optionLabels.isEmpty, let category = plan.categoryIdentifier {
                    await NotificationCategories.ensureFormOptions(
                        identifier: category,
                        labels: plan.optionLabels,
                        allowsText: plan.optionsAllowText,
                        center: center
                    )
                }
                await NotificationCategories.removeDelivered(keys: [plan.target.key], center: center)
                delivery.finish(content)
            }
        case let .clear(keys):
            Task { [delivery] in
                await NotificationCategories.removeDelivered(keys: Set(keys), center: center)
                delivery.finish(Self.hidden())
            }
        case .outdated, .empty, .forgotten:
            delivery.finish(Self.hidden())
        case .unreadable:
            delivery.finish(content)
        }
    }

    override func serviceExtensionTimeWillExpire() {
        delivery.expire()
    }

    private func apply(_ plan: PushNotificationPlan, to content: UNMutableNotificationContent) {
        content.title = plan.title
        content.subtitle = ""
        content.body = plan.body
        content.threadIdentifier = plan.threadIdentifier
        content.categoryIdentifier = plan.categoryIdentifier ?? ""
        var userInfo = content.userInfo
        // The box has served its purpose; only the target stays with the notification.
        userInfo[PushEnvelope.payloadKey] = nil
        userInfo[PushNotificationTarget.userInfoKey] = plan.target.userInfoValue
        content.userInfo = userInfo
    }

    /// Content with no text, sound or badge. Without the filtering entitlement an extension can't
    /// drop a push outright; an alert with nothing to show is the closest it gets.
    private static func hidden() -> UNNotificationContent {
        UNMutableNotificationContent()
    }
}

/// Calls the content handler once, from whichever path gets there first.
private final class Delivery: @unchecked Sendable {
    private let lock = NSLock()
    private var handler: ((UNNotificationContent) -> Void)?
    private var fallback: UNNotificationContent?

    func start(handler: @escaping (UNNotificationContent) -> Void, fallback: UNNotificationContent) {
        lock.lock(); defer { lock.unlock() }
        self.handler = handler
        self.fallback = fallback
    }

    func finish(_ content: UNNotificationContent) {
        lock.lock()
        let handler = handler
        self.handler = nil
        lock.unlock()
        handler?(content)
    }

    /// Time is up: deliver what is ready (the decrypted text once applied, else the generic one).
    func expire() {
        lock.lock()
        let fallback = fallback
        lock.unlock()
        if let fallback { finish(fallback) }
    }
}

private enum NotificationCategories {
    /// Adds a category whose buttons are the question's options, with the app's localised text
    /// reply copied from its `opencode.form.reply` category when typed answers are allowed.
    static func ensureFormOptions(
        identifier: String,
        labels: [String],
        allowsText: Bool,
        center: UNUserNotificationCenter
    ) async {
        let existing = await center.notificationCategories()
        guard !existing.contains(where: { $0.identifier == identifier }) else { return }
        var actions: [UNNotificationAction] = labels.enumerated().map { index, label in
            UNNotificationAction(identifier: PushAction.formOption(index), title: label, options: [.authenticationRequired])
        }
        if allowsText,
           let reply = existing.first(where: { $0.identifier == PushCategory.formReply })?.actions
           .first(where: { $0.identifier == PushAction.reply }) {
            actions.append(reply)
        }
        let category = UNNotificationCategory(identifier: identifier, actions: actions, intentIdentifiers: [], options: [])
        // Categories of notifications still delivered keep their buttons; unused ones go first.
        let inUse = Set(await center.deliveredNotifications().map(\.request.content.categoryIdentifier))
        let kept = PushCategory.formCategoriesToKeep(
            existing: Set(existing.map(\.identifier)),
            inUse: inUse,
            adding: identifier
        )
        let remaining = existing.filter {
            !$0.identifier.hasPrefix(PushCategory.formOptionsPrefix) || kept.contains($0.identifier)
        }
        center.setNotificationCategories(remaining.union([category]))
        // The system applies new categories asynchronously; give it a moment before delivery.
        try? await Task.sleep(for: .milliseconds(150))
    }

    static func removeDelivered(keys: Set<String>, center: UNUserNotificationCenter) async {
        guard !keys.isEmpty else { return }
        let delivered = await center.deliveredNotifications()
        let identifiers = delivered.compactMap { notification -> String? in
            guard let target = PushNotificationTarget.from(userInfo: notification.request.content.userInfo),
                  keys.contains(target.key)
            else { return nil }
            return notification.request.identifier
        }
        if !identifiers.isEmpty {
            center.removeDeliveredNotifications(withIdentifiers: identifiers)
        }
    }
}
