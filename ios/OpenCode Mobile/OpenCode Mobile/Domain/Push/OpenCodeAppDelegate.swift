import FactoryKit
import UIKit
import UserNotifications

/// The UIKit callbacks push needs (#1171): the APNs token, silent pushes, and the notification
/// center delegate, which must be in place before launch finishes so a tapped action reaches it.
final class OpenCodeAppDelegate: NSObject, UIApplicationDelegate {
    private let notificationDelegate = PushNotificationCenterDelegate()

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions _: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        guard !UnitTestHost.isActive else { return true }
        UNUserNotificationCenter.current().delegate = notificationDelegate
        Container.shared.pushNotificationService().start(application: application)
        return true
    }

    func application(_: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Container.shared.pushNotificationService().didRegister(deviceToken: deviceToken)
    }

    func application(_: UIApplication, didFailToRegisterForRemoteNotificationsWithError _: Error) {
        DiagnosticLog.warning(.connection, "push apns registration failed")
    }

    func application(
        _: UIApplication,
        didReceiveRemoteNotification userInfo: [AnyHashable: Any],
        fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void
    ) {
        guard let envelope = PushEnvelope.from(payload: userInfo) else {
            completionHandler(.noData)
            return
        }
        Task {
            completionHandler(await Container.shared.pushNotificationService().handleRemoteNotification(envelope))
        }
    }
}

/// Forwards notification center callbacks to `PushNotificationService` on the main actor.
nonisolated final class PushNotificationCenterDelegate: NSObject, UNUserNotificationCenterDelegate, @unchecked Sendable {
    func userNotificationCenter(
        _: UNUserNotificationCenter,
        willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        nonisolated(unsafe) let notification = notification
        return await MainActor.run {
            Container.shared.pushNotificationService()
        }.presentationOptions(for: notification)
    }

    func userNotificationCenter(
        _: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse
    ) async {
        nonisolated(unsafe) let response = response
        let service = await MainActor.run { Container.shared.pushNotificationService() }
        await service.handle(response: response)
    }
}
