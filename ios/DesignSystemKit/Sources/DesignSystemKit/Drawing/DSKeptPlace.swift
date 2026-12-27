import SwiftUI

/// Where a page is to be in a layout of another size.
struct DSKeptPlace: Equatable {
    /// How far the page had moved, and how large it was then.
    var offset: CGFloat
    var size: CGSize

    /// How far it is to move now, no further than from `least` to `most`. `moved` is where what was at the top is now, if that is
    /// known. Without it the page is as far along as it was.
    func offset(in now: CGSize, moved: CGFloat?, least: CGFloat, most: CGFloat) -> CGFloat {
        let to = if now == size {
            offset
        } else if let moved {
            moved
        } else {
            offset * now.height / max(1, size.height)
        }
        return min(max(to, least), max(least, most))
    }
}

extension View {
    /// Keeps the place in the page this is the content of when its width changes, as in a window that is resized or a phone
    /// that is turned. A layout too short for the place stops at its end, and the first one shows it again.
    /// What has keyboard focus is brought into view after that, by `DSFocusInView`.
    func dsKeepsPlace() -> some View {
        #if os(iOS)
            background(DSPlaceKeeper().accessibilityHidden(true))
        #else
            self
        #endif
    }
}

#if os(iOS)
    private struct DSPlaceKeeper: UIViewRepresentable {
        func makeUIView(context _: Context) -> Keeper { Keeper() }
        func updateUIView(_: Keeper, context _: Context) {}

        final class Keeper: UIView {
            /// The page moves by itself for this long after a new width.
            private static let settles = Duration.milliseconds(600)
            private weak var scroll: UIScrollView?
            private var moves: NSKeyValueObservation?
            private var place: DSKeptPlace?
            /// The first thing below the top that can take focus, and how far below it is.
            private weak var first: (any UIFocusItem)?
            private var gap: CGFloat = 0
            /// The width of the page and of its content, which change one after the other.
            private var widths: [CGFloat] = []
            private var changed: ContinuousClock.Instant?
            private var looking: Task<Void, Never>?
            private var returning: Task<Void, Never>?

            override init(frame: CGRect) {
                super.init(frame: frame)
                isUserInteractionEnabled = false
            }

            @available(*, unavailable) required init?(coder _: NSCoder) { fatalError("init(coder:) has not been implemented") }

            override func didMoveToWindow() {
                super.didMoveToWindow()
                moves = nil
                looking?.cancel()
                returning?.cancel()
                guard window != nil else { return }
                scroll = sequence(first: self as UIView, next: \.superview).lazy.compactMap { $0 as? UIScrollView }.first
                widths = scroll.map(Self.widths) ?? []
                moves = scroll?.observe(\.contentOffset, options: [.old, .new]) { [weak self] _, change in
                    guard change.oldValue?.y != change.newValue?.y else { return }
                    MainActor.assumeIsolated { self?.moved() }
                }
            }

            override func layoutSubviews() {
                super.layoutSubviews()
                resized()
            }

            private static func widths(of scroll: UIScrollView) -> [CGFloat] { [scroll.bounds.width, scroll.contentSize.width] }

            private func resized() {
                guard let scroll, Self.widths(of: scroll) != widths else { return }
                widths = Self.widths(of: scroll)
                changed = .now
                looking?.cancel()
                returning?.cancel()
                returning = Task { [weak self] in
                    for wait in [50, 350] {
                        do { try await Task.sleep(for: .milliseconds(wait)) } catch { return }
                        self?.goBack()
                    }
                }
            }

            private func moved() {
                resized()
                guard let scroll, scroll.isTracking || changed.map({ $0.duration(to: .now) > Self.settles }) ?? true else { return }
                returning?.cancel()
                place = DSKeptPlace(offset: scroll.contentOffset.y, size: scroll.contentSize)
                first = nil
                looking?.cancel()
                looking = Task { [weak self] in
                    do { try await Task.sleep(for: .milliseconds(150)) } catch { return }
                    self?.look()
                }
            }

            private func top(of scroll: UIScrollView) -> CGFloat {
                scroll.convert(scroll.bounds.inset(by: scroll.adjustedContentInset), to: nil).minY
            }

            private func look() {
                guard let scroll, let window else { return }
                let top = top(of: scroll)
                let found = DSFocusItems.all(in: scroll, of: window).filter { $0.place.minY >= top - 1 }.min { $0.place.minY < $1.place.minY }
                first = found?.item
                gap = (found?.place.minY ?? top) - top
            }

            private func goBack() {
                guard let scroll, let window, let place, !scroll.isTracking else { return }
                let inset = scroll.adjustedContentInset
                let moved = first.flatMap { item in
                    DSFocusItems.all(in: scroll, of: window, reach: scroll.contentSize.height).first { $0.item === item }
                        .map { scroll.contentOffset.y + $0.place.minY - gap - top(of: scroll) }
                }
                let to = place.offset(in: scroll.contentSize, moved: moved, least: -inset.top, most: scroll.contentSize.height + inset.bottom - scroll.bounds.height)
                if abs(to - scroll.contentOffset.y) > 0.5 { scroll.setContentOffset(CGPoint(x: scroll.contentOffset.x, y: to), animated: false) }
            }
        }
    }
#endif
