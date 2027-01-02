import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

public enum DSClampedContentHeight: String, CaseIterable, Sendable {
    case short, regular, tall

    var touches: CGFloat {
        switch self {
        case .short: 2
        case .regular: 4
        case .tall: 8
        }
    }
}

/// Content cut at a height, with a button under it that shows the rest. What is only a little taller shows whole, without a
/// button. A control that needs all of itself, such as a map, does not belong in it.
///
/// What is cut off takes no taps and no keyboard focus. VoiceOver passes over the texts that are cut off, and over each part
/// that the builder gets by itself.
public struct DSClampedContent<Content: View>: View {
    public typealias Height = DSClampedContentHeight
    private enum Cut: String, CaseIterable { case fade, plain }
    private enum Align: String, CaseIterable { case start, center }

    private let height: Height
    private let moreLabel: String
    private let lessLabel: String?
    private let expandedValue, collapsedValue: String
    private let outerExpanded: Binding<Bool>?
    private let content: Content
    @State private var ownExpanded = false
    /// The height of all of the content, and where its lines of text end.
    @State private var full: CGFloat = 0
    @State private var lines: [CGFloat] = []
    @State private var button = DSClampAnchor()
    @DSScaledMetric(relativeTo: .body) private var scale: CGFloat = 1
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// - Parameters:
    ///   - lessLabel: Without it the button goes once the content is open.
    ///   - expandedValue: What VoiceOver reads after the label of the button once the content is open, such as "Expanded".
    ///   - collapsedValue: What it reads while the content is cut.
    ///   - isExpanded: For a search on the page or a link into the hidden part, which opens it. By itself it starts closed.
    public init(height: Height = .short, moreLabel: String, lessLabel: String? = nil, expandedValue: String = "", collapsedValue: String = "", isExpanded: Binding<Bool>? = nil, @ViewBuilder content: () -> Content) {
        self.height = height
        self.moreLabel = moreLabel
        self.lessLabel = lessLabel
        self.expandedValue = expandedValue
        self.collapsedValue = collapsedValue
        outerExpanded = isExpanded
        self.content = content()
    }

    public var body: some View {
        let style = theme.component("clampedContent"), most = height.touches * theme.size.touch * scale
        let fades = style.option("cut", as: Cut.self) == .fade
        let shown = fades ? most : DSClamp.end(of: lines, most: most)
        DSClampRoom(most: most + theme.size.touch * scale / 2) {
            ViewThatFits(in: .vertical) {
                VStack(alignment: .leading, spacing: 0) { content }.frame(maxWidth: .infinity, alignment: .leading)
                VStack(alignment: style.option("align", as: Align.self) == .center ? .center : .leading, spacing: theme.space.xs) {
                    DSClampWindow(shown: shown, openness: isExpanded ? 1 : 0) { all(shown: isExpanded ? .infinity : shown) }
                        .mask { DSClampMask(fade: fades && !isExpanded ? theme.space.xxl : 0) }
                        // Under the cut nothing takes taps or focus.
                        .contentShape(Rectangle())
                        // Read before the button under it.
                        .accessibilityElement(children: .contain)
                        .accessibilitySortPriority(1)
                    if !isExpanded || lessLabel != nil { toggle(isCentered: style.option("align", as: Align.self) == .center, shown: shown) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .accessibilityElement(children: .contain)
    }

    private var isExpanded: Bool { outerExpanded?.wrappedValue ?? ownExpanded }

    private func all(shown: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 0) { content.modifier(DSCutPart(cut: shown)) }
            .frame(maxWidth: .infinity, alignment: .leading)
            .environment(\.dsCutLine, shown)
            .coordinateSpace(.dsClamp)
            .onPreferenceChange(DSCutLines.self) { found in
                Task { @MainActor in if found != lines { lines = found } }
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { full = $0 }
            .overlay(alignment: .bottom) {
                Color.clear.frame(height: max(0, full - shown)).dsFocusMark(.actions(isClosed: true)).allowsHitTesting(false)
            }
    }

    private func toggle(isCentered: Bool, shown: CGFloat) -> some View {
        DSButton(isExpanded ? lessLabel ?? "" : moreLabel, emphasis: .tertiary, size: .compact) {
            let isClosing = isExpanded, seconds = reducesMotion ? 0 : theme.motion.seconds(.standard)
            withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) {
                if let outerExpanded { outerExpanded.wrappedValue = !isClosing } else { ownExpanded = !isClosing }
            }
            // The content over the button gets shorter, so the page moves by as much.
            if isClosing { button.scroll(by: shown - full, over: seconds) }
        }
        .accessibilityValue(isExpanded ? expandedValue : collapsedValue)
        // Its label stands on the text edge.
        .padding(.leading, isCentered ? 0 : -theme.component("button").space("padX"))
        .background { DSClampProbe(anchor: button).accessibilityHidden(true) }
    }
}

enum DSClamp {
    /// Where the last whole line ends that fits in `most`, or `most` when no line does.
    static func end(of lines: [CGFloat], most: CGFloat) -> CGFloat { lines.filter { $0 <= most + 0.5 }.max() ?? most }
}

/// Offers its content no more than `most`, whatever it is offered itself, and is as large as the content then is.
private struct DSClampRoom: Layout {
    let most: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        subviews.first?.sizeThatFits(ProposedViewSize(width: proposal.width, height: most)) ?? .zero
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(width: bounds.width, height: most))
    }
}

/// The upper part of its content, or all of it when `openness` is 1.
private struct DSClampWindow: Layout {
    let shown: CGFloat
    var openness: CGFloat

    var animatableData: CGFloat {
        get { openness }
        set { openness = newValue }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let size = subviews.first?.sizeThatFits(ProposedViewSize(width: proposal.width, height: nil)) ?? .zero, cut = min(shown, size.height)
        return CGSize(width: size.width, height: cut + (size.height - cut) * openness)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(width: bounds.width, height: nil))
    }
}

/// Lets the end of the content run out, so it needs no colour and is right on any ground.
private struct DSClampMask: View {
    let fade: CGFloat

    var body: some View {
        VStack(spacing: 0) {
            Rectangle()
            LinearGradient(colors: [.black, .black.opacity(0)], startPoint: .top, endPoint: .bottom).frame(height: max(0, fade))
        }
        // A focus ring at the sides is not cut off.
        .padding(.horizontal, -8)
        .padding(.top, -8)
    }
}

// MARK: What is cut off

extension EnvironmentValues {
    /// How far down the content of a Clamped Content shows. Nil elsewhere.
    @Entry var dsCutLine: CGFloat?
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var dsClamp: NamedCoordinateSpace { .named("dsClamp") }
}

/// Where the lines of text in a Clamped Content end.
private struct DSCutLines: PreferenceKey {
    static var defaultValue: [CGFloat] { [] }
    static func reduce(value: inout [CGFloat], nextValue: () -> [CGFloat]) { value += nextValue() }
}

/// Every text: it tells where its lines end, and VoiceOver passes over it once it starts below the cut. Nothing elsewhere.
struct DSCutText: ViewModifier {
    let cut: CGFloat?
    /// The height of one line.
    let line: CGFloat

    @ViewBuilder func body(content: Content) -> some View {
        if let cut {
            content
                .modifier(DSCutPart(cut: cut))
                .background {
                    GeometryReader { area in
                        let place = area.frame(in: .dsClamp), count = max(1, Int((place.height / line).rounded()))
                        Color.clear.preference(key: DSCutLines.self, value: (1 ... count).map { place.minY + place.height * CGFloat($0) / CGFloat(count) })
                    }
                    .accessibilityHidden(true)
                }
        } else {
            content
        }
    }
}

private struct DSCutPart: ViewModifier {
    let cut: CGFloat
    @State private var top: CGFloat = 0

    func body(content: Content) -> some View {
        content
            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .dsClamp).minY } action: { top = $0 }
            .dsHidesContent(top >= cut - 1)
    }
}

// MARK: The page

/// Moves the page that the button is on.
@MainActor private final class DSClampAnchor {
    #if canImport(UIKit)
        weak var view: UIView?
    #endif

    func scroll(by distance: CGFloat, over seconds: Double) {
        #if canImport(UIKit)
            guard let scroll = sequence(first: view as UIView?, next: { $0?.superview }).lazy.compactMap({ $0 as? UIScrollView }).first else { return }
            let to = max(-scroll.adjustedContentInset.top, scroll.contentOffset.y + distance)
            guard to < scroll.contentOffset.y else { return }
            UIView.animate(withDuration: seconds) { scroll.contentOffset.y = to }
        #endif
    }
}

#if canImport(UIKit)
    private struct DSClampProbe: UIViewRepresentable {
        let anchor: DSClampAnchor

        func makeUIView(context _: Context) -> UIView {
            let view = UIView()
            view.isUserInteractionEnabled = false
            return view
        }

        func updateUIView(_ view: UIView, context _: Context) { anchor.view = view }
    }
#else
    private struct DSClampProbe: View {
        let anchor: DSClampAnchor
        var body: some View { Color.clear }
    }
#endif
