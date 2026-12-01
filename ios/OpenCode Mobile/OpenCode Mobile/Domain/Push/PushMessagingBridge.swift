import Foundation

/// Where push needs Firebase (#1171): the FCM registration token, the APNs token hand-off, and an
/// App Check token for the relay. Like `OpenCodeReleaseObservability`, Debug builds are
/// Firebase-free and Release configures Firebase in this seam only; feature code never imports it.
protocol PushMessaging: AnyObject, Sendable {
    /// Firebase is configured and a relay origin is set: push can be offered.
    var isAvailable: Bool { get }
    /// The current FCM token, waiting a few seconds for the APNs token first.
    func token() async throws -> String?
    func appCheckToken() async throws -> String
    /// The APNs device token from `application(_:didRegisterForRemoteNotificationsWithDeviceToken:)`.
    func setAPNsToken(_ token: Data)
    /// Yields each time FCM hands out a new token.
    func tokenChanges() -> AsyncStream<Void>
}

/// Reads `OpenCodePushRelayURL` (the `PUSH_RELAY_URL` build setting) from the app's Info.plist.
enum PushBuildConfiguration {
    static let relayURLKey = "OpenCodePushRelayURL"

    /// The relay origin, or nil when the build has none (local and public builds).
    static func relayOrigin(_ bundle: Bundle = .main) -> String? {
        guard let value = bundle.object(forInfoDictionaryKey: relayURLKey) as? String else { return nil }
        return RelayClient.normalizedOrigin(value)
    }
}

enum PushMessagingFactory {
    static func make() -> any PushMessaging {
        #if DEBUG
        return UnavailablePushMessaging()
        #else
        return ReleasePushMessaging.make() ?? UnavailablePushMessaging()
        #endif
    }
}

/// Debug, Lab and builds without Firebase or a relay: never calls FCM or the relay.
final class UnavailablePushMessaging: PushMessaging, @unchecked Sendable {
    var isAvailable: Bool { false }
    func token() async throws -> String? { nil }
    func appCheckToken() async throws -> String { throw RelayClientError.appCheckUnavailable }
    func setAPNsToken(_: Data) {}
    func tokenChanges() -> AsyncStream<Void> { AsyncStream { $0.finish() } }
}

#if !DEBUG
import FirebaseAppCheck
import FirebaseCore
import FirebaseMessaging

/// FCM wired by hand (`FirebaseAppDelegateProxyEnabled` is off): the app delegate passes the APNs
/// token here, and this object is Messaging's delegate for token refreshes.
private final class ReleasePushMessaging: NSObject, PushMessaging, MessagingDelegate, @unchecked Sendable {
    private let lock = NSLock()
    private var apnsWaiters: [CheckedContinuation<Void, Never>] = []
    private var hasAPNsToken = false
    private var lastToken: String?
    private var continuations: [UUID: AsyncStream<Void>.Continuation] = [:]

    /// Nil unless Firebase is configured (Release with `GoogleService-Info.plist`) and the build
    /// has a relay origin.
    static func make() -> ReleasePushMessaging? {
        guard FirebaseApp.app() != nil, PushBuildConfiguration.relayOrigin() != nil else { return nil }
        let messaging = ReleasePushMessaging()
        Messaging.messaging().delegate = messaging
        return messaging
    }

    var isAvailable: Bool { true }

    func token() async throws -> String? {
        await waitForAPNsToken(seconds: 10)
        return try await Messaging.messaging().token()
    }

    func appCheckToken() async throws -> String {
        try await AppCheck.appCheck().token(forcingRefresh: false).token
    }

    func setAPNsToken(_ token: Data) {
        Messaging.messaging().apnsToken = token
        lock.lock()
        hasAPNsToken = true
        let waiters = apnsWaiters
        apnsWaiters = []
        lock.unlock()
        waiters.forEach { $0.resume() }
    }

    func tokenChanges() -> AsyncStream<Void> {
        let id = UUID()
        return AsyncStream { continuation in
            lock.lock()
            continuations[id] = continuation
            lock.unlock()
            continuation.onTermination = { [weak self] _ in
                guard let self else { return }
                self.lock.lock()
                self.continuations[id] = nil
                self.lock.unlock()
            }
        }
    }

    func messaging(_: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        lock.lock()
        let changed = fcmToken != nil && fcmToken != lastToken
        let hadToken = lastToken != nil
        lastToken = fcmToken
        let listeners = Array(continuations.values)
        lock.unlock()
        // The first token of a launch is not a change; registrations compare digests anyway.
        guard changed, hadToken else { return }
        DiagnosticLog.info(.connection, "push fcm token changed")
        listeners.forEach { $0.yield() }
    }

    /// Messaging can't mint an FCM token before APNs answered; give it a bounded wait. A timeout
    /// releases every waiter, and FCM then reports its own error.
    private func waitForAPNsToken(seconds: Int) async {
        lock.lock()
        let ready = hasAPNsToken
        lock.unlock()
        guard !ready else { return }
        let timeout = Task { [weak self] in
            try? await Task.sleep(for: .seconds(seconds))
            self?.releaseWaiters()
        }
        defer { timeout.cancel() }
        await withCheckedContinuation { continuation in
            lock.lock()
            if hasAPNsToken {
                lock.unlock()
                continuation.resume()
            } else {
                apnsWaiters.append(continuation)
                lock.unlock()
            }
        }
    }

    private func releaseWaiters() {
        lock.lock()
        let waiters = apnsWaiters
        apnsWaiters = []
        lock.unlock()
        waiters.forEach { $0.resume() }
    }
}
#endif
