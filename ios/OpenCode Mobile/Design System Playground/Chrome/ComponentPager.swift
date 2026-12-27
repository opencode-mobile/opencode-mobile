import DesignSystemKit
import PlaygroundCore
import SwiftUI
import UIKit

/// The component pages side by side, one to a window. A sideways drag turns to the next, with the page under the finger.
///
/// Only the open page and its neighbours exist. The neighbours are hidden while nothing moves, so neither a keyboard nor
/// VoiceOver finds them.
struct ComponentPager: UIViewControllerRepresentable {
    let current: String
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.toolMargin) private var margin
    @Environment(\.toolTitle) private var title
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.layoutDirection) private var direction

    func makeUIViewController(context _: Context) -> PagerController { PagerController(order: model.order, current: current) }

    func updateUIViewController(_ pager: PagerController, context _: Context) {
        pager.onTurn = { model.turn(to: $0) }
        pager.makePage = { [model, margin, title, isEnabled] id in
            AnyView(PagerPage(id: id).environment(model).environment(\.toolMargin, margin).environment(\.toolTitle, title).disabled(!isEnabled))
        }
        pager.update(current: current, isRightToLeft: direction == .rightToLeft)
    }
}

/// A page has a hosting controller of its own, so it gets the style again.
private struct PagerPage: View {
    let id: String
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ComponentPage(id: id).tint(ToolColor.text).dsTheme(style: model.style, themeID: model.themeID, dark: model.isDark)
    }
}

final class PagerController: UIViewController, UIScrollViewDelegate {
    private let order: ComponentOrder
    private let strip = PagerStrip()
    private let back = BackSwipe()
    private var current: String
    private var pages: [String: UIHostingController<AnyView>] = [:]
    private var isRightToLeft = false
    private var width: CGFloat = 0
    /// Whether the strip is being moved by this, and not by a finger.
    private var isPlacing = false
    var makePage: (String) -> AnyView = { _ in AnyView(EmptyView()) }
    var onTurn: (String) -> Void = { _ in }

    init(order: ComponentOrder, current: String) {
        self.order = order
        self.current = current
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable) required init?(coder _: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func loadView() {
        strip.isPagingEnabled = true
        strip.showsHorizontalScrollIndicator = false
        strip.showsVerticalScrollIndicator = false
        strip.contentInsetAdjustmentBehavior = .never
        strip.scrollsToTop = false
        // Arrow keys belong to what has focus.
        strip.allowsKeyboardScrolling = false
        // This places the pages itself, and the system must not mirror it again.
        strip.semanticContentAttribute = .forceLeftToRight
        strip.delegate = self
        view = strip
    }

    override func viewIsAppearing(_ animated: Bool) {
        super.viewIsAppearing(animated)
        back.attach(to: navigationController, before: strip.panGestureRecognizer)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        guard strip.bounds.width > 0 else { return }
        if strip.bounds.width != width || strip.contentSize.height != strip.bounds.height { place() }
    }

    func update(current: String, isRightToLeft: Bool) {
        for (id, page) in pages { page.rootView = makePage(id) }
        let isMirrored = self.isRightToLeft != isRightToLeft
        self.isRightToLeft = isRightToLeft
        guard current != self.current || isMirrored || pages.isEmpty else { return }
        self.current = current
        if width > 0 { place() }
    }

    // MARK: Pages

    /// Puts the open page in the window without a movement, at the start and after a new size.
    private func place() {
        isPlacing = true
        defer { isPlacing = false }
        width = strip.bounds.width
        strip.contentSize = CGSize(width: width * CGFloat(order.ids.count), height: strip.bounds.height)
        strip.contentOffset = CGPoint(x: start(of: current), y: 0)
        keep(around: current)
        for (id, page) in pages { page.view.frame = frame(of: id) }
        rest()
    }

    private func start(of id: String) -> CGFloat {
        order.place(of: id).map { order.start(of: $0, width: width, isRightToLeft: isRightToLeft) } ?? 0
    }

    private func frame(of id: String) -> CGRect { CGRect(x: start(of: id), y: 0, width: width, height: strip.bounds.height) }

    private func keep(around id: String) {
        let kept = order.kept(around: id)
        for (id, page) in pages where !kept.contains(id) {
            page.willMove(toParent: nil)
            page.view.removeFromSuperview()
            page.removeFromParent()
            pages[id] = nil
        }
        for id in kept where pages[id] == nil {
            let page = UIHostingController(rootView: makePage(id))
            // The bars round the strip keep clear of the window's edges, and the margin knows its sides.
            page.safeAreaRegions = .keyboard
            page.view.backgroundColor = .clear
            page.view.frame = frame(of: id)
            page.view.isHidden = id != current && !strip.isMoving
            addChild(page)
            strip.addSubview(page.view)
            page.didMove(toParent: self)
            pages[id] = page
        }
    }

    /// Nothing moves any more: only the open page shows, and the others are at their top for the next time.
    private func rest() {
        for (id, page) in pages where id != current {
            page.view.isHidden = true
            for scroll in page.view.scrollViews where scroll.contentSize.height > scroll.bounds.height && scroll.contentOffset.y != -scroll.adjustedContentInset.top {
                scroll.setContentOffset(CGPoint(x: scroll.contentOffset.x, y: -scroll.adjustedContentInset.top), animated: false)
            }
        }
        pages[current]?.view.isHidden = false
    }

    // MARK: Turning

    func scrollViewWillBeginDragging(_: UIScrollView) {
        view.window?.endEditing(true)
        for page in pages.values { page.view.isHidden = false }
    }

    func scrollViewDidScroll(_: UIScrollView) {
        guard !isPlacing, let id = order.id(at: strip.contentOffset.x, width: width, isRightToLeft: isRightToLeft), id != current else { return }
        current = id
        keep(around: id)
    }

    func scrollViewDidEndDragging(_: UIScrollView, willDecelerate: Bool) { if !willDecelerate { settle() } }
    func scrollViewDidEndDecelerating(_: UIScrollView) { settle() }

    private func settle() {
        rest()
        onTurn(current)
        UIAccessibility.post(notification: .screenChanged, argument: pages[current]?.view)
    }
}

private extension UIView {
    var scrollViews: [UIScrollView] { ((self as? UIScrollView).map { [$0] } ?? []) + subviews.flatMap(\.scrollViews) }
}

/// Decides where a drag starts who gets it, to its end.
private final class PagerStrip: UIScrollView {
    var isMoving: Bool { isDragging || isDecelerating }
    /// Where the first finger came down. The pan's own translation leaves out the distance it waits for, which is enough to
    /// place a drag from the edge of a part outside of it.
    private var start = CGPoint.zero

    override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
        if event?.type == .touches, panGestureRecognizer.numberOfTouches == 0 { start = point }
        return super.hitTest(point, with: event)
    }

    override func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
        guard recognizer === panGestureRecognizer else { return super.gestureRecognizerShouldBegin(recognizer) }
        let moved = panGestureRecognizer.translation(in: self), speed = panGestureRecognizer.velocity(in: self)
        guard abs(speed.x) > abs(speed.y), abs(moved.x) >= abs(moved.y) else { return false }
        return !SideDrags.areTaken(at: start, in: self) && super.gestureRecognizerShouldBegin(recognizer)
    }
}

/// The parts of a page that use a sideways drag themselves, there and then.
@MainActor private enum SideDrags {
    static let bars = NSHashTable<Bar>.weakObjects()

    /// Behind a bar over the page. What lies under it does not count.
    final class Bar: UIView {
        override func didMoveToWindow() {
            super.didMoveToWindow()
            if window == nil { SideDrags.bars.remove(self) } else { SideDrags.bars.add(self) }
        }
    }

    static func areTaken(at point: CGPoint, in strip: UIView) -> Bool {
        func covers(_ view: UIView) -> Bool { view.window === strip.window && view.convert(view.bounds, to: strip).contains(point) }
        // Under a bar nothing counts, only what scrolls in the bar itself.
        let bar = bars.allObjects.first { $0.isDescendant(of: strip) && covers($0) }
        // One that has room for all it holds has nothing to do with the drag.
        return bar == nil && DSSideDrags.areTaken(at: point, in: strip) || strip.subviews.flatMap(\.scrollViews).contains { scroll in
            (bar.map { $0.convert($0.bounds, to: strip).contains(scroll.convert(scroll.bounds, to: strip)) } ?? true) && scroll.isScrollEnabled && scroll.contentSize.width + scroll.adjustedContentInset.left + scroll.adjustedContentInset.right > scroll.bounds.width + 1 && covers(scroll)
        }
    }
}

extension View {
    /// A bar over the page: a drag on it turns the page, whatever lies under it.
    func turnsPageOverContent() -> some View { background { PageBarMark().accessibilityHidden(true) } }
}

private struct PageBarMark: UIViewRepresentable {
    func makeUIView(context _: Context) -> SideDrags.Bar {
        let bar = SideDrags.Bar()
        bar.isUserInteractionEnabled = false
        return bar
    }

    func updateUIView(_: SideDrags.Bar, context _: Context) {}
}

/// Keeps the system's swipe back, which it turns off with its navigation bar.
@MainActor private final class BackSwipe: NSObject, UIGestureRecognizerDelegate {
    private weak var stack: UINavigationController?

    /// How far from the edge the swipe over the content still leads back. Further in it turns the page.
    private static let edge: CGFloat = 20

    func attach(to stack: UINavigationController?, before pan: UIPanGestureRecognizer) {
        self.stack = stack
        var swipes = [stack?.interactivePopGestureRecognizer]
        if #available(iOS 26, *) { swipes.append(stack?.interactiveContentPopGestureRecognizer) }
        for swipe in swipes.compactMap(\.self) {
            swipe.delegate = self
            swipe.isEnabled = true
            pan.require(toFail: swipe)
        }
    }

    /// Over the content only a touch at the edge counts. The swipe itself sees to it that the finger goes the right way.
    func gestureRecognizer(_ swipe: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
        guard let stack, let view = swipe.view, swipe !== stack.interactivePopGestureRecognizer else { return true }
        let x = touch.location(in: view).x
        return (view.effectiveUserInterfaceLayoutDirection == .rightToLeft ? view.bounds.width - x : x) <= Self.edge
    }

    func gestureRecognizerShouldBegin(_: UIGestureRecognizer) -> Bool {
        (stack?.viewControllers.count ?? 0) > 1 && stack?.transitionCoordinator == nil
    }

    /// At the edge it comes before whatever scrolls there.
    func gestureRecognizer(_: UIGestureRecognizer, shouldBeRequiredToFailBy _: UIGestureRecognizer) -> Bool { true }
}
