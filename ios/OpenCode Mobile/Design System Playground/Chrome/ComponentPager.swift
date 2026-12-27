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

    override func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
        guard recognizer === panGestureRecognizer else { return super.gestureRecognizerShouldBegin(recognizer) }
        // A strip that is still on its way is caught by the finger.
        if isDecelerating { return true }
        let moved = panGestureRecognizer.translation(in: self), speed = panGestureRecognizer.velocity(in: self)
        guard abs(speed.x) > abs(speed.y), abs(moved.x) >= abs(moved.y) else { return false }
        let now = panGestureRecognizer.location(in: self)
        return !SideDrags.areKept(at: CGPoint(x: now.x - moved.x, y: now.y - moved.y), in: self) && super.gestureRecognizerShouldBegin(recognizer)
    }
}

/// The parts of a page that use a sideways drag themselves.
@MainActor private enum SideDrags {
    static let marks = NSHashTable<Mark>.weakObjects()

    final class Mark: UIView {
        /// A bar over the page. What lies under it does not count.
        var isBar = false

        override func didMoveToWindow() {
            super.didMoveToWindow()
            if window == nil { SideDrags.marks.remove(self) } else { SideDrags.marks.add(self) }
        }
    }

    static func areKept(at point: CGPoint, in strip: UIView) -> Bool {
        func covers(_ view: UIView) -> Bool { view.window === strip.window && view.convert(view.bounds, to: strip).contains(point) }
        let here = marks.allObjects.filter { $0.isDescendant(of: strip) && covers($0) }
        if here.contains(where: \.isBar) { return false }
        // One that has room for all it holds has nothing to do with the drag.
        return !here.isEmpty || strip.subviews.flatMap(\.scrollViews).contains { scroll in
            scroll.isScrollEnabled && scroll.contentSize.width + scroll.adjustedContentInset.left + scroll.adjustedContentInset.right > scroll.bounds.width + 1 && covers(scroll)
        }
    }
}

extension View {
    /// A sideways drag that starts here is never one that turns the page.
    @ViewBuilder func keepsSideDrags(_ isKept: Bool = true) -> some View {
        if isKept { background { SideDragMark(isBar: false).accessibilityHidden(true) } } else { self }
    }

    /// A bar over the page: a drag on it turns the page, whatever lies under it.
    func turnsPageOverContent() -> some View { background { SideDragMark(isBar: true).accessibilityHidden(true) } }
}

private struct SideDragMark: UIViewRepresentable {
    let isBar: Bool

    func makeUIView(context _: Context) -> SideDrags.Mark {
        let mark = SideDrags.Mark()
        mark.isUserInteractionEnabled = false
        mark.isBar = isBar
        return mark
    }

    func updateUIView(_: SideDrags.Mark, context _: Context) {}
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
