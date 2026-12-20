import ObjectiveC
import SwiftUI
import UIKit

enum InteractivePopBeginDecision: Equatable {
    case consumeOverlay
    case allowNavigationPop
    case deny
}

enum InteractivePopBeginPolicy {
    static func decision(
        overlayConsumerOnTopViewController: Bool,
        navigationControllerCount: Int,
        isTransitioning: Bool
    ) -> InteractivePopBeginDecision {
        if isTransitioning {
            return .deny
        }
        if overlayConsumerOnTopViewController {
            return .consumeOverlay
        }
        if navigationControllerCount > 1 {
            return .allowNavigationPop
        }
        return .deny
    }
}

/// A content-area pan only counts as a back swipe when it moves mostly
/// horizontally toward the trailing side. Edge swipes need no such check.
enum ContentPopDirectionPolicy {
    static func isBackSwipe(velocity: CGPoint, isRightToLeft: Bool) -> Bool {
        let towardTrailing = isRightToLeft ? -velocity.x : velocity.x
        return towardTrailing > 0 && towardTrailing > abs(velocity.y)
    }
}

/// Restores UIKit's native interactive-pop gesture while SwiftUI hides the
/// system navigation bar in favor of `OpenCodeTopBar`.
///
/// When `onConsume` is set, a leading-edge swipe invokes that action instead of
/// popping the navigation stack. Use this for overlay pages that look like
/// destinations but must not dismiss the screen underneath.
struct OpenCodeInteractivePopGestureBridge: UIViewRepresentable {
    var onConsume: (() -> Void)? = nil

    func makeUIView(context: Context) -> InteractivePopGestureReaderView {
        let view = InteractivePopGestureReaderView()
        view.onConsume = onConsume
        return view
    }

    func updateUIView(_ uiView: InteractivePopGestureReaderView, context: Context) {
        uiView.onConsume = onConsume
        uiView.installIfPossible()
    }

    static func dismantleUIView(_ uiView: InteractivePopGestureReaderView, coordinator: ()) {
        uiView.uninstall()
    }
}

final class InteractivePopGestureReaderView: UIView {
    var onConsume: (() -> Void)?
    private weak var coordinator: InteractivePopGestureCoordinator?

    override func didMoveToWindow() {
        super.didMoveToWindow()

        guard window != nil else {
            uninstall()
            return
        }

        // SwiftUI may add the representable before its hosting controller is in
        // the responder chain. Retry once after the current layout transaction.
        DispatchQueue.main.async { [weak self] in
            self?.installIfPossible()
        }
    }

    func installIfPossible() {
        guard window != nil, let navigationController = owningNavigationController else { return }

        let coordinator = navigationController.openCodeInteractivePopGestureCoordinator
        if self.coordinator === coordinator {
            coordinator.installAfterCurrentTransition()
            return
        }

        uninstall()
        self.coordinator = coordinator
        coordinator.register(self)
    }

    func uninstall() {
        coordinator?.unregister(self)
        coordinator = nil
    }

    var owningViewController: UIViewController? {
        var responder: UIResponder? = self
        while let current = responder {
            if let viewController = current as? UIViewController {
                return viewController
            }
            responder = current.next
        }
        return nil
    }

    private var owningNavigationController: UINavigationController? {
        owningViewController?.navigationController
    }

    func isOwnedByTopViewController(
        _ topViewController: UIViewController,
        in navigationController: UINavigationController
    ) -> Bool {
        navigationDestinationViewController(in: navigationController) === topViewController
    }

    func navigationDestinationViewController(
        in navigationController: UINavigationController
    ) -> UIViewController? {
        var current: UIViewController? = owningViewController
        while let viewController = current {
            if navigationController.viewControllers.contains(where: { $0 === viewController }) {
                return viewController
            }
            current = viewController.parent
        }
        return nil
    }
}

private final class InteractivePopGestureCoordinator: NSObject, UIGestureRecognizerDelegate {
    private weak var navigationController: UINavigationController?
    private weak var previousDelegate: (any UIGestureRecognizerDelegate)?
    private var previousIsEnabled: Bool?
    private let owners = NSHashTable<InteractivePopGestureReaderView>.weakObjects()
    private var contentDelegate: ContentPopGestureDelegate?

    init(navigationController: UINavigationController) {
        self.navigationController = navigationController
    }

    func register(_ owner: InteractivePopGestureReaderView) {
        owners.add(owner)
        installAfterCurrentTransition()
    }

    func installAfterCurrentTransition() {
        guard !owners.allObjects.isEmpty else { return }

        if let transitionCoordinator = navigationController?.transitionCoordinator {
            transitionCoordinator.animate(alongsideTransition: nil) { [weak self] _ in
                self?.installRecognizer()
            }
        } else {
            installRecognizer()
        }
    }

    private func installRecognizer() {
        guard !owners.allObjects.isEmpty else { return }
        installContentRecognizer()

        guard
            let recognizer = navigationController?.interactivePopGestureRecognizer,
            recognizer.delegate !== self
        else { return }

        if previousIsEnabled == nil {
            previousDelegate = recognizer.delegate
            previousIsEnabled = recognizer.isEnabled
        }
        recognizer.delegate = self
        recognizer.isEnabled = true
    }

    /// iOS 26+ content-area pop, limited to the leading half of the screen.
    /// Behind `FeatureFlag.wideBackSwipe` while we try how it feels.
    private func installContentRecognizer() {
        guard #available(iOS 26.0, *) else { return }
        guard FeatureFlags.shared.isEnabled(.wideBackSwipe) else {
            // Flag turned off while installed: hand the recognizer back to UIKit.
            restoreContentRecognizer()
            return
        }
        guard
            let navigationController,
            let recognizer = navigationController.interactiveContentPopGestureRecognizer,
            recognizer.delegate !== contentDelegate
        else { return }

        let delegate = ContentPopGestureDelegate(
            previous: recognizer.delegate,
            previousIsEnabled: recognizer.isEnabled
        ) { [weak self] recognizer, touch in
            self?.contentPopShouldReceive(recognizer, touch: touch) ?? false
        } shouldBegin: { [weak self] recognizer in
            // Check direction first: the begin policy may close an overlay.
            guard
                let self,
                let pan = recognizer as? UIPanGestureRecognizer,
                let view = self.navigationController?.view,
                ContentPopDirectionPolicy.isBackSwipe(
                    velocity: pan.velocity(in: view),
                    isRightToLeft: view.effectiveUserInterfaceLayoutDirection == .rightToLeft
                )
            else { return false }
            return self.gestureRecognizerShouldBegin(recognizer)
        }
        contentDelegate = delegate
        recognizer.delegate = delegate
        recognizer.isEnabled = true
    }

    private func contentPopShouldReceive(_ recognizer: UIGestureRecognizer, touch: UITouch) -> Bool {
        guard
            FeatureFlags.shared.isEnabled(.wideBackSwipe),
            let view = navigationController?.view
        else { return false }
        let x = touch.location(in: view).x
        let half = view.bounds.width * Self.wideBackSwipeFraction
        return view.effectiveUserInterfaceLayoutDirection == .rightToLeft
            ? x > view.bounds.width - half
            : x < half
    }

    private static let wideBackSwipeFraction: CGFloat = 0.5

    func unregister(_ owner: InteractivePopGestureReaderView) {
        owners.remove(owner)
        guard owners.allObjects.isEmpty else { return }
        restoreRecognizer()
        restoreContentRecognizer()
    }

    private func restoreContentRecognizer() {
        guard #available(iOS 26.0, *) else { return }
        guard
            let contentDelegate,
            let recognizer = navigationController?.interactiveContentPopGestureRecognizer,
            recognizer.delegate === contentDelegate
        else { return }
        recognizer.delegate = contentDelegate.previous
        recognizer.isEnabled = contentDelegate.previousIsEnabled
        self.contentDelegate = nil
    }

    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let navigationController else { return false }

        let consumeAction = overlayConsumeActionOnTopViewController()
        switch InteractivePopBeginPolicy.decision(
            overlayConsumerOnTopViewController: consumeAction != nil,
            navigationControllerCount: navigationController.viewControllers.count,
            isTransitioning: navigationController.transitionCoordinator != nil
        ) {
        case .consumeOverlay:
            consumeAction?()
            return false
        case .allowNavigationPop:
            return true
        case .deny:
            return false
        }
    }

    private func overlayConsumeActionOnTopViewController() -> (() -> Void)? {
        guard
            let navigationController,
            let topViewController = navigationController.topViewController
        else { return nil }
        return owners.allObjects.first { owner in
            owner.window != nil
                && owner.onConsume != nil
                && owner.isOwnedByTopViewController(
                    topViewController,
                    in: navigationController
                )
        }?.onConsume
    }

    private func restoreRecognizer() {
        guard let recognizer = navigationController?.interactivePopGestureRecognizer else { return }
        guard recognizer.delegate === self else { return }

        recognizer.delegate = previousDelegate
        if let previousIsEnabled {
            recognizer.isEnabled = previousIsEnabled
        }
        previousDelegate = nil
        previousIsEnabled = nil
    }
}

/// Delegate for the content-area pop recognizer. Our own checks decide where
/// the swipe may start and whether it may begin; conflict handling with
/// scroll views and other recognizers stays with UIKit's original delegate.
private final class ContentPopGestureDelegate: NSObject, UIGestureRecognizerDelegate {
    weak var previous: (any UIGestureRecognizerDelegate)?
    let previousIsEnabled: Bool
    private let shouldReceive: (UIGestureRecognizer, UITouch) -> Bool
    private let shouldBegin: (UIGestureRecognizer) -> Bool

    init(
        previous: (any UIGestureRecognizerDelegate)?,
        previousIsEnabled: Bool,
        shouldReceive: @escaping (UIGestureRecognizer, UITouch) -> Bool,
        shouldBegin: @escaping (UIGestureRecognizer) -> Bool
    ) {
        self.previous = previous
        self.previousIsEnabled = previousIsEnabled
        self.shouldReceive = shouldReceive
        self.shouldBegin = shouldBegin
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
        guard shouldReceive(gestureRecognizer, touch) else { return false }
        return previous?.gestureRecognizer?(gestureRecognizer, shouldReceive: touch) ?? true
    }

    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        shouldBegin(gestureRecognizer)
    }

    func gestureRecognizer(
        _ gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer
    ) -> Bool {
        previous?.gestureRecognizer?(gestureRecognizer, shouldRecognizeSimultaneouslyWith: other) ?? false
    }

    func gestureRecognizer(
        _ gestureRecognizer: UIGestureRecognizer,
        shouldRequireFailureOf other: UIGestureRecognizer
    ) -> Bool {
        previous?.gestureRecognizer?(gestureRecognizer, shouldRequireFailureOf: other) ?? false
    }

    func gestureRecognizer(
        _ gestureRecognizer: UIGestureRecognizer,
        shouldBeRequiredToFailBy other: UIGestureRecognizer
    ) -> Bool {
        previous?.gestureRecognizer?(gestureRecognizer, shouldBeRequiredToFailBy: other) ?? false
    }
}

private var interactivePopGestureCoordinatorKey: UInt8 = 0

private extension UINavigationController {
    var openCodeInteractivePopGestureCoordinator: InteractivePopGestureCoordinator {
        if let coordinator = objc_getAssociatedObject(
            self,
            &interactivePopGestureCoordinatorKey
        ) as? InteractivePopGestureCoordinator {
            return coordinator
        }

        let coordinator = InteractivePopGestureCoordinator(navigationController: self)
        objc_setAssociatedObject(
            self,
            &interactivePopGestureCoordinatorKey,
            coordinator,
            .OBJC_ASSOCIATION_RETAIN_NONATOMIC
        )
        return coordinator
    }
}
