import SwiftUI

/// One button of a `DSButtonGroup`, with the content and states of `DSButton`.
public struct DSButtonGroupItem {
    let label: String
    let emphasis: DSButton.Emphasis
    let leadingIcon: DSGlyph?
    let trailingIcon: DSGlyph?
    let leadingDot: Color?
    let words: DSButton.Words
    let look: DSButtonLook?
    let isLoading: Bool
    let isEnabled: Bool
    let isActive: Bool
    let identifier: String?
    let spoken: String?
    let action: () -> Void

    /// `isActive` says that what the button stands for is on now.
    public init(
        _ label: String,
        emphasis: DSButton.Emphasis = .primary,
        words: DSButton.Words = .shown,
        leadingIcon: DSGlyph? = nil,
        trailingIcon: DSGlyph? = nil,
        leadingDot: Color? = nil,
        look: DSButtonLook? = nil,
        isLoading: Bool = false,
        isEnabled: Bool = true,
        isActive: Bool = false,
        accessibilityIdentifier: String? = nil,
        accessibilityLabel: String? = nil,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.emphasis = emphasis
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.leadingDot = leadingDot
        self.words = words
        self.look = look
        self.isLoading = isLoading
        self.isEnabled = isEnabled
        self.isActive = isActive
        identifier = accessibilityIdentifier
        spoken = accessibilityLabel
        self.action = action
    }
}

/// Buttons that belong together. A style may join them into one shape.
public struct DSButtonGroup: View {
    public enum Axis: String, CaseIterable, Sendable { case row, stack }
    public enum Distribution: String, CaseIterable, Sendable { case hug, fill }
    /// `scroll` keeps a row on one line of compact buttons that scrolls sideways, whatever their distribution and size.
    /// Inside a scrolling Edge to Edge the line runs to both edges of the screen.
    public enum Layout: String, CaseIterable, Sendable { case wrap, scroll }
    private enum Join: String, CaseIterable { case separate, attached, one }

    private let buttons: [DSButtonGroupItem]
    private let axis: Axis
    private let distribution: Distribution
    private let layout: Layout
    private let size: DSButton.Size
    private let look: DSButtonGroupLook?
    private let label: String?
    @Environment(\.dsTheme) private var theme

    /// `look` is for a group that differs from the others, such as `joined` for a number with a button beside it.
    public init(
        _ buttons: [DSButtonGroupItem],
        axis: Axis = .row,
        distribution: Distribution = .hug,
        layout: Layout = .wrap,
        size: DSButton.Size = .regular,
        look: DSButtonGroupLook? = nil,
        accessibilityLabel: String? = nil
    ) {
        self.buttons = buttons
        self.axis = axis
        self.distribution = distribution
        self.layout = layout
        self.size = size
        self.look = look
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("buttonGroup", look: look)
        let join = style.option("join", as: Join.self), isAttached = join == .attached
        // Joined buttons share one border.
        let gap = isAttached ? -theme.component("button").stroke("stroke") : style.space("gap")
        Group {
            if join == .one, axis == .row, !scrolls {
                pill(style)
            } else if scrolls {
                line(gap: gap, height: style.size("scrollHeight"), isAttached: isAttached)
            } else if axis == .stack {
                DSButtonStack(gap: gap, fills: distribution == .fill) { content(isAttached: isAttached, stretches: true) }
            } else if isAttached || distribution == .fill {
                // The room of buttons that share a line is for their words, and not for larger glyphs.
                DSButtonRow(gap: gap, fills: distribution == .fill, stacksToFit: !isAttached) { content(isAttached: isAttached, stretches: true) }
                    .transformEnvironment(\.dsHoldsIconSize) { if distribution == .fill { $0 = true } }
            } else {
                DSFlow(gap: gap) { content(isAttached: false, stretches: false) }
            }
        }
        .dsTouchGap(horizontal: axis == .row ? gap : .infinity, vertical: !scrolls && (axis == .stack || !isAttached) ? gap : .infinity)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label ?? "")
        .layoutValue(key: DSScrollsSideways.self, value: scrolls)
    }

    /// `join: one`: one shape that holds its buttons, which have none of their own.
    private func pill(_ style: DSComponentStyle) -> some View {
        let height = theme.component("button").size("heightMedium"), line = theme.stroke.thin, shape = dsShape(theme.shape.full).like(theme)
        return HStack(spacing: 0) {
            ForEach(buttons.indices, id: \.self) { index in
                if index > 0 {
                    Rectangle().fill(theme.colors[.borderSoft]).frame(width: line).padding(.vertical, style.between("lineInset") ?? 0).accessibilityHidden(true)
                }
                DSJoinedButton(item: buttons[index], height: height, style: style)
            }
        }
        // Only the line is between them.
        .dsTouchGap(horizontal: line, vertical: style.space("gap"))
        .frame(height: height)
        .background { shape.fill(theme.colors.surface) }
        .overlay { shape.strokeBorder(theme.colors[.borderSoft], lineWidth: line) }
        .clipShape(shape)
        .fixedSize()
    }

    private var scrolls: Bool { layout == .scroll && axis == .row }

    private func line(gap: CGFloat, height: CGFloat, isAttached: Bool) -> some View {
        // Room for the focus ring and the touch area, which the scroll view would cut off.
        let room = max(theme.state.focusWidth + theme.state.focusOffset, (theme.size.touch - height) / 2)
        return DSSideways { reach in ScrollView(.horizontal, showsIndicators: false) {
            DSButtonRow(gap: gap, fills: false) { content(isAttached: isAttached, stretches: true) }
                .environment(\.dsBarButtonHeight, height)
                .padding(room)
                .padding(.leading, reach.leading)
                .padding(.trailing, reach.trailing)
        }
        .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
        .padding(-room) }
    }

    private func content(isAttached: Bool, stretches: Bool) -> some View {
        ForEach(buttons.indices, id: \.self) { index in
            button(buttons[index], squareEdges: isAttached ? squareEdges(index) : [], stretches: stretches)
                .disabled(!buttons[index].isEnabled)
        }
    }

    private func button(_ item: DSButtonGroupItem, squareEdges: Edge.Set, stretches: Bool) -> DSButton {
        var button = DSButton(
            item.label,
            emphasis: item.emphasis,
            size: scrolls ? .compact : size,
            width: stretches ? .fill : .hug,
            words: item.words,
            leadingIcon: item.leadingIcon,
            trailingIcon: item.trailingIcon,
            leadingDot: item.leadingDot,
            look: item.look,
            isLoading: item.isLoading,
            action: item.action
        )
        button.squareEdges = squareEdges
        button.fillsHeight = stretches
        return button
    }

    /// Only the group's outer corners stay round.
    private func squareEdges(_ index: Int) -> Edge.Set {
        var edges: Edge.Set = []
        if index > 0 { edges.insert(axis == .row ? .leading : .top) }
        if index < buttons.count - 1 { edges.insert(axis == .row ? .trailing : .bottom) }
        return edges
    }
}

private struct DSJoinedButton: View {
    let item: DSButtonGroupItem
    let height: CGFloat
    let style: DSComponentStyle
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let button = theme.component("button"), text = button.text("text"), glyph = item.leadingIcon ?? item.trailingIcon
        Button(action: tap) {
            HStack(spacing: theme.space.sm) {
                if let glyph { DSIcon(glyph).sized(style.between("glyph")) }
                if item.words == .shown || glyph == nil { DSWords(item.label, item.isActive ? text.weighing(600) : text).lineLimit(1) }
            }
            .opacity(item.isLoading ? 0 : 1)
            .overlay { if item.isLoading { DSSpinner() } }
            .padding(.horizontal, item.words == .hidden && glyph != nil ? 0 : button.between("padX") ?? button.space("padX"))
            .frame(width: item.words == .hidden && glyph != nil ? height : nil)
            .frame(maxHeight: .infinity)
        }
        .buttonStyle(DSJoinedStyle(
            color: !item.isEnabled ? theme.colors[.textSubtle] : item.isActive ? theme.colors.onAccentSoft : theme.colors.text, isActive: item.isActive,
            press: style.animation("press", or: theme.motion.animation(.quick)), change: style.animation("state", or: theme.motion.animation(.standard)), radius: height / 2,
            isUnder: style.option("pressPlace") == "under"
        ))
        .transformEnvironment(\.dsPreviewState) { if !item.isEnabled { $0 = nil } }
        .dsLoading(item.isLoading)
        .disabled(!item.isEnabled)
        .accessibilityLabel(item.spoken ?? item.label)
        .accessibilityAddTraits(item.isActive ? .isSelected : [])
        .dsHooksFocus(radius: height / 2, activate: tap)
        .modifier(DSIdentifier(identifier: item.identifier))
    }

    private func tap() { if !item.isLoading { item.action() } }
}

private struct DSIdentifier: ViewModifier {
    let identifier: String?

    func body(content: Content) -> some View { if let identifier { content.accessibilityIdentifier(identifier) } else { content } }
}

private struct DSJoinedStyle: ButtonStyle {
    let color: Color
    let isActive: Bool
    let press, change: Animation?
    let radius: CGFloat
    /// The tint stays under the words, whatever `state.pressPlace` says.
    let isUnder: Bool

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSJoinedBody(style: self, label: configuration.label, isPressed: $0) }
    }
}

private struct DSJoinedBody<Label: View>: View {
    let style: DSJoinedStyle
    let label: Label
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    var body: some View {
        let isOver = theme.state.pressPlace == .over && !style.isUnder && !theme.isOnGlass, tint = theme.colors.text.opacity(isPressed ? theme.pressStrength : 0)
        label
            .foregroundStyle(style.color)
            .environment(\.dsContentColor, style.color)
            .background(isOver ? .clear : tint)
            .overlay { if isOver { tint.allowsHitTesting(false).accessibilityHidden(true) } }
            // Inside, since the pill cuts what stands out.
            .environment(\.dsRingIsInside, true)
            .dsFocusRing(radius: style.radius, isFocused: isFocused)
            .environment(\.dsRingIsInside, false)
            .animation(reducesMotion ? nil : style.press, value: isPressed)
            .animation(reducesMotion ? nil : style.change, value: style.isActive)
            .dsTouchTarget()
            .focusEffectDisabled()
    }
}

/// One line of equally high buttons: equally wide when they fill the width, otherwise as wide as their
/// text, all shrinking in proportion when they do not fit. One whose longest word needs more takes it from the others.
struct DSButtonRow: Layout {
    let gap: CGFloat
    let fills: Bool
    /// Whether they go under each other, as wide as the row, when a word would break beside the others.
    var stacksToFit = false

    static func widths(natural: [CGFloat], least: [CGFloat], room: CGFloat?, fills: Bool) -> [CGFloat] {
        let widths = widths(natural: natural, room: room, fills: fills)
        guard let room, room.isFinite, least.reduce(0, +) <= room else { return widths }
        var kept: Set<Int> = []
        while true {
            let left = room - kept.map { least[$0] }.reduce(0, +)
            let others = widths.indices.filter { !kept.contains($0) }.map { widths[$0] }.reduce(0, +)
            let shared = widths.indices.map { kept.contains($0) ? least[$0] : widths[$0] * min(1, left / max(others, 1)) }
            let short = shared.indices.filter { shared[$0] < least[$0] - 0.01 }
            if short.isEmpty { return shared }
            kept.formUnion(short)
        }
    }

    static func widths(natural: [CGFloat], room: CGFloat?, fills: Bool) -> [CGFloat] {
        let total = natural.reduce(0, +)
        guard let room, room.isFinite else { return fills ? natural.map { _ in natural.max() ?? 0 } : natural }
        if fills { return natural.map { _ in max(0, room) / CGFloat(natural.count) } }
        return total > room ? natural.map { $0 * max(0, room) / total } : natural
    }

    private func isStack(_ subviews: Subviews, width: CGFloat?) -> Bool {
        guard stacksToFit, subviews.count > 1, let width, width.isFinite, width > 0 else { return false }
        return subviews.map { $0.sizeThatFits(ProposedViewSize(width: 0, height: nil)).width }.reduce(gaps(subviews), +) > width + 0.5
    }

    private var stack: DSButtonStack { DSButtonStack(gap: gap, fills: true) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        if proposal.asksForLeast {
            let least = subviews.map(\.leastWidth), width = stacksToFit ? least.max() ?? 0 : least.reduce(gaps(subviews), +)
            return sizeThatFits(proposal: ProposedViewSize(width: max(1, width), height: proposal.height), subviews: subviews, cache: &cache)
        }
        if isStack(subviews, width: proposal.width) { return stack.sizeThatFits(proposal: proposal, subviews: subviews, cache: &cache) }
        let widths = widths(subviews, width: proposal.width)
        return CGSize(width: widths.reduce(0, +) + gaps(subviews), height: height(subviews, widths))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        if isStack(subviews, width: bounds.width) { return stack.placeSubviews(in: bounds, proposal: proposal, subviews: subviews, cache: &cache) }
        var x = bounds.minX
        for (subview, width) in zip(subviews, widths(subviews, width: bounds.width)) {
            subview.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: width, height: bounds.height))
            x += width + gap
        }
    }

    private func gaps(_ subviews: Subviews) -> CGFloat { gap * CGFloat(max(0, subviews.count - 1)) }

    private func widths(_ subviews: Subviews, width: CGFloat?) -> [CGFloat] {
        let natural = subviews.map { $0.sizeThatFits(.unspecified).width }
        let least = subviews.map { $0.sizeThatFits(ProposedViewSize(width: 0, height: nil)).width }
        return Self.widths(natural: natural, least: least, room: width.map { $0 - gaps(subviews) }, fills: fills)
    }

    private func height(_ subviews: Subviews, _ widths: [CGFloat]) -> CGFloat {
        zip(subviews, widths).map { $0.sizeThatFits(ProposedViewSize(width: $1, height: nil)).height }.max() ?? 0
    }
}

/// Buttons under each other, all as wide as the widest, or as the parent when they fill it.
private struct DSButtonStack: Layout {
    let gap: CGFloat
    let fills: Bool

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let natural = subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        let room = proposal.asksForLeast ? subviews.leastWidth : proposal.room
        let width = room.map { fills ? $0 : min(natural, $0) } ?? natural
        let height = heights(subviews, width: width).reduce(0, +) + gap * CGFloat(max(0, subviews.count - 1))
        return CGSize(width: width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var y = bounds.minY
        for (subview, height) in zip(subviews, heights(subviews, width: bounds.width)) {
            subview.place(at: CGPoint(x: bounds.minX, y: y), proposal: ProposedViewSize(width: bounds.width, height: height))
            y += height + gap
        }
    }

    private func heights(_ subviews: Subviews, width: CGFloat) -> [CGFloat] {
        subviews.map { $0.sizeThatFits(ProposedViewSize(width: width, height: nil)).height }
    }
}
