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
///
/// Uses the completion-handler variants rather than the `async` ones: the Swift `@objc` thunk for an
/// `async` delegate method runs off the main thread and calls UIKit's completion handler there,
/// which crashes on a notification tap ("Call must be made on main thread"). The completion handlers
/// here are always called from the main actor.
@MainActor
final class PushNotificationCenterDelegate: NSObject, UNUserNotificationCenterDelegate {
    func userNotificationCenter(
        _: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        let service = Container.shared.pushNotificationService()
        Task { @MainActor in
            completionHandler(await service.presentationOptions(for: notification))
        }
    }

    func userNotificationCenter(
        _: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let service = Container.shared.pushNotificationService()
        Task { @MainActor in
            await service.handle(response: response)
            completionHandler()
        }
    }
}
