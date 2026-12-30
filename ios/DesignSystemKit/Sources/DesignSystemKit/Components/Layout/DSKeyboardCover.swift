import SwiftUI

/// Tells a page how much of its end the on-screen keyboard covers, and lays it out as if there were none. The page
/// then says itself what stays under the keyboard and what rises with it.
struct DSKeyboardReader<Content: View>: View {
    /// `covered` is the height the keyboard takes from the page, and 0 without one.
    @ViewBuilder let content: (_ covered: CGFloat) -> Content

    var body: some View {
        #if os(iOS)
            // What is left above the keyboard, and in it all there would be without one. The difference is the keyboard, and
            // moves with it.
            GeometryReader { clear in
                GeometryReader { full in
                    let covered = max(0, full.size.height - clear.size.height)
                    content(covered)
                        .frame(width: full.size.width, height: full.size.height)
                        .environment(\.dsKeyboardTop, covered > 0 ? full.frame(in: .global).maxY - covered : nil)
                }
                .ignoresSafeArea(.keyboard, edges: .bottom)
            }
        #else
            content(0)
        #endif
    }
}

/// The parts at the end of a page, from the back to the front: what floats above the bars, the strip and the bottom bar.
/// Their own height is the room they and the keyboard take from the page.
struct DSBottomParts: Layout {
    /// How much of the end the keyboard covers.
    let covered: CGFloat
    /// Whether the bottom bar stands on the keyboard. Its height then has the keyboard in it.
    let isBarRaised: Bool
    /// Between the strip and the bar.
    let gap: CGFloat
    /// Between what floats and the bars.
    let floatingGap: CGFloat
    /// How far above the bar the page starts to fade out.
    var fade: CGFloat = 0

    /// The room for a bar and a strip of these heights. The keyboard covers them where they stand; one that still shows
    /// for more than half keeps its room.
    static func room(bar: CGFloat, strip: CGFloat, gap: CGFloat, covered: CGFloat, isBarRaised: Bool, fade: CGFloat = 0) -> CGFloat {
        // What stands in the fade already keeps the page clear of it.
        let all = bar + max(gap + strip, fade)
        guard covered > 0 else { return all }
        if isBarRaised { return bar }
        if strip > 0, bar + gap + strip / 2 > covered { return all }
        return bar / 2 > covered ? max(bar + fade, covered) : covered
    }

    private func heights(_ subviews: Subviews, _ width: CGFloat?) -> (strip: CGFloat, bar: CGFloat) {
        let size = ProposedViewSize(width: width, height: nil)
        return (subviews[1].sizeThatFits(size).height, subviews[2].sizeThatFits(size).height)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let heights = heights(subviews, proposal.width)
        let width = proposal.width ?? subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        return CGSize(width: width, height: Self.room(bar: heights.bar, strip: heights.strip, gap: gap, covered: covered, isBarRaised: isBarRaised, fade: fade))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let heights = heights(subviews, bounds.width), size = ProposedViewSize(width: bounds.width, height: nil)
        subviews[2].place(at: CGPoint(x: bounds.midX, y: bounds.maxY), anchor: .bottom, proposal: size)
        // Where they are without a keyboard.
        let barTop = bounds.maxY - (heights.bar - (isBarRaised ? covered : 0))
        subviews[1].place(at: CGPoint(x: bounds.midX, y: barTop - gap), anchor: .bottom, proposal: size)
        subviews[0].place(at: CGPoint(x: bounds.midX, y: barTop - gap - heights.strip - floatingGap), anchor: .bottom, proposal: size)
    }
}

/// Set by a bar that stays where it is when the on-screen keyboard comes, such as a Tab Bar.
struct DSStaysUnderKeyboard: PreferenceKey {
    static var defaultValue: Bool { false }
    static func reduce(value: inout Bool, nextValue: () -> Bool) { value = value || nextValue() }
}

extension View {
    /// Takes no input and no focus while the on-screen keyboard of the Screen Scaffold around covers this.
    /// It is covered when the keyboard hides its middle, or that of its `lowest` part of this height.
    func dsUnderKeyboard(_ canBeCovered: Bool = true, lowest: CGFloat = .infinity) -> some View {
        modifier(DSUnderKeyboard(canBeCovered: canBeCovered, lowest: lowest))
    }

    /// Keeps something that is only there for a moment above the on-screen keyboard, `gap` away from it.
    func dsAboveKeyboard(gap: CGFloat) -> some View { modifier(DSAboveKeyboard(gap: gap)) }
}

private struct DSUnderKeyboard: ViewModifier {
    let canBeCovered: Bool
    let lowest: CGFloat
    @Environment(\.dsKeyboardTop) private var top
    @State private var middle: CGFloat = 0

    func body(content: Content) -> some View {
        let isCovered = canBeCovered && top.map { middle >= $0 } ?? false
        content
            .dsBusy(isCovered)
            .dsHidesContent(isCovered)
            .onGeometryChange(for: CGFloat.self) { [lowest] area in
                area.frame(in: .global).maxY - min(area.size.height, lowest) / 2
            } action: { middle = $0 }
    }
}

private struct DSAboveKeyboard: ViewModifier {
    let gap: CGFloat
    @Environment(\.dsPageEnd) private var end

    func body(content: Content) -> some View {
        content.visualEffect { [end, gap] content, area in
            content.offset(y: end.map { min(0, $0 - gap - area.frame(in: .global).maxY) } ?? 0)
        }
    }
}

extension EnvironmentValues {
    /// Where the on-screen keyboard starts, down the window. Nil without one, and outside a Screen Scaffold.
    @Entry var dsKeyboardTop: CGFloat?
    /// Where the page ends while there is a keyboard: at its top, or at the bar that stands on it.
    @Entry var dsPageEnd: CGFloat?
}
