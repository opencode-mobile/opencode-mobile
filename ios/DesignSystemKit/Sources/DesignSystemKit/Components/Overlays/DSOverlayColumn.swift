import SwiftUI

/// The title, the content and the actions of an overlay. The content scrolls and the others stay, unless they leave too
/// little of it to read: then all of it scrolls.
struct DSOverlayColumn<Head: View, Content: View, Foot: View>: View {
    /// The height there is for all of it. 0 while that is not known.
    let room: CGFloat
    /// What a screen reader and a keyboard call the part that scrolls.
    let label: String
    /// Whether it is only as tall as what is in it.
    let hugs: Bool
    @ViewBuilder let head: Head
    @ViewBuilder let content: Content
    @ViewBuilder let foot: Foot
    @State private var fixed: [Part: CGFloat] = [:]
    @State private var height: CGFloat = 0
    @Environment(\.dsTheme) private var theme

    private enum Part { case head, foot }

    var body: some View {
        let rolls = DSOverlayRoom.rolls(room: room, fixed: fixed.values.reduce(0, +), content: height, touch: theme.size.touch)
        // The content stays the same view, so what is typed in it stays too.
        VStack(alignment: .leading, spacing: 0) {
            if !rolls { part(.head).layoutPriority(1) }
            Group {
                if hugs { DSHug(fillsWidth: true) { scroller(rolls) } } else { scroller(rolls) }
            }
            if !rolls { part(.foot).layoutPriority(1) }
        }
    }

    /// How tall the part that scrolls may be, whatever is in it.
    private func body(_ rolls: Bool) -> CGFloat? { room > 0 ? max(0, room - (rolls ? 0 : fixed.values.reduce(0, +))) : nil }

    private func scroller(_ rolls: Bool) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                if rolls { part(.head) }
                content.onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
                if rolls { part(.foot) }
            }
            .dsReadsFromTop(label)
            .environment(\.dsScrollRoom, body(rolls))
        }
        .scrollBounceBehavior(.basedOnSize)
    }

    private func part(_ part: Part) -> some View {
        Group {
            switch part {
            case .head: head
            case .foot: foot
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { fixed[part] = $0 }
    }
}

enum DSOverlayRoom {
    /// Whether the parts that stay leave less than two touch targets for content that needs more.
    static func rolls(room: CGFloat, fixed: CGFloat, content: CGFloat, touch: CGFloat) -> Bool {
        room > 0 && fixed + content > room && room - fixed < touch * 2
    }

    /// How much of what scrolls comes before the first control, when that is out of sight at the top. `first` is where the
    /// control starts and ends, nil when there is none.
    static func words(before first: ClosedRange<CGFloat>?, content: CGFloat, room: CGFloat) -> CGFloat {
        guard content > room + 1 else { return 0 }
        guard let first else { return content }
        return first.upperBound > room + 1 ? first.lowerBound : 0
    }
}

extension View {
    /// For what scrolls in an overlay. While its first control is out of sight at the top, or there is none, the words
    /// before it are stops for Full Keyboard Access, so they can be read first. A plain keyboard scrolls with the arrows
    /// without this, and VoiceOver reads them anyway.
    @ViewBuilder func dsReadsFromTop(_ label: String) -> some View {
        #if os(iOS)
            modifier(DSReadsFromTop(label: label))
        #else
            self
        #endif
    }
}

#if os(iOS)
    private struct DSReadsFromTop: ViewModifier {
        let label: String
        /// How far down the words go, and how much of them is in sight at once.
        @State private var words: CGFloat = 0
        @State private var room: CGFloat = 0
        @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver

        func body(content: Content) -> some View {
            content
                .background(alignment: .top) {
                    if let step, !hasVoiceOver {
                        VStack(spacing: 0) {
                            ForEach(0 ..< Int((words / step).rounded()), id: \.self) { _ in
                                Color.clear
                                    .accessibilityElement()
                                    .accessibilityLabel(label)
                                    .accessibilityRespondsToUserInteraction(true)
                                    .frame(height: step)
                            }
                        }
                    }
                }
                .background {
                    DSFirstControl(step: step) { (words, room) = ($0, $1) }.accessibilityHidden(true)
                }
        }

        /// The height of a stop: less than what is in sight, so no line is passed over.
        private var step: CGFloat? { words > 0 && room > 0 ? words / max(1, (words / (room * 0.8)).rounded(.up)) : nil }
    }

    /// Looks for the first control of what scrolls around it.
    private struct DSFirstControl: UIViewRepresentable {
        /// The height of the stops there are now, which are no controls.
        let step: CGFloat?
        let onChange: (_ words: CGFloat, _ room: CGFloat) -> Void

        func makeUIView(context _: Context) -> Finder { Finder() }

        func updateUIView(_ view: Finder, context _: Context) {
            view.onChange = onChange
            view.step = step
            view.look()
        }

        final class Finder: UIView {
            var onChange: (CGFloat, CGFloat) -> Void = { _, _ in }
            var step: CGFloat?
            private var last = CGSize.zero
            private var looking: Task<Void, Never>?

            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                look()
            }

            override func layoutSubviews() {
                super.layoutSubviews()
                look()
            }

            /// Once the controls have their places.
            func look() {
                looking?.cancel()
                guard window != nil, DSFullKeyboardAccess.isOn else { return }
                looking = Task { [weak self] in
                    // Nothing in an overlay can have focus until it has faded in, so it looks again later.
                    for wait in [50, 300, 600] {
                        do { try await Task.sleep(for: .milliseconds(wait)) } catch { return }
                        self?.find()
                    }
                }
            }

            private func find() {
                guard let scroll = sequence(first: superview, next: { $0?.superview }).lazy.compactMap({ $0 as? UIScrollView }).first else { return }
                let room = scroll.bounds.inset(by: scroll.adjustedContentInset).height
                let first = controls(in: scroll, of: scroll).map { $0.minY ... max($0.minY, $0.maxY) }.min { $0.lowerBound < $1.lowerBound }
                let found = CGSize(width: DSOverlayRoom.words(before: first, content: scroll.contentSize.height, room: room), height: room)
                guard found != last else { return }
                last = found
                onChange(found.width, found.height)
            }

            /// The places of what can have focus, in what `scroll` scrolls.
            private func controls(in environment: any UIFocusEnvironment, of scroll: UIScrollView) -> [CGRect] {
                guard let container = environment.focusItemContainer else { return [] }
                let all = scroll.convert(CGRect(origin: .zero, size: scroll.contentSize), to: container.coordinateSpace)
                return container.focusItems(in: all).flatMap { item in
                    let place = container.coordinateSpace.convert(item.frame, to: scroll)
                    let isStop = step.map { abs(place.height - $0) < 1 && abs(place.width - scroll.contentSize.width) < 1 } ?? false
                    let own = item.canBecomeFocused && !isStop && item !== scroll ? [place] : []
                    return own + controls(in: item, of: scroll)
                }
            }
        }
    }
#endif
