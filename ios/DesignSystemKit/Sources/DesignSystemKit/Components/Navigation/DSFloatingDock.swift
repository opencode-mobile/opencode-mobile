import SwiftUI

/// A pill of actions floating above the content.
public struct DSFloatingDock: View {
    enum Fill: String, CaseIterable { case surface, inverse, primary }
    private enum Labels: String, CaseIterable { case none, below }
    private enum Width: String, CaseIterable { case hug, fill }

    private let actions: [DSBarAction]
    private let label: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPageMargin) private var pageMargin
    @Environment(\.dsIsInFloatingSlot) private var floats
    @DSGlassReader private var glassRoom

    public init(_ actions: [DSBarAction], accessibilityLabel: String? = nil) {
        self.actions = actions
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("floatingDock")
        let word = style.option("fill", as: Fill.self)
        let stroke = style.stroke("stroke"), radius = style.radius("radius")
        let fill = switch word {
        case .surface: theme.grounds.fill(.surface, stroke: stroke)
        case .inverse: theme.grounds.fill(.inverse, stroke: stroke)
        case .primary: theme.grounds.fill(.solid, tone: .primary, stroke: stroke)
        }
        let isBelow = style.option("labels", as: Labels.self) == .below, fills = style.option("width", as: Width.self) == .fill
        Group {
            if isBelow {
                // All of the labels, or none when one of them would break inside a word or take a third line.
                DSOfAllWidth {
                    ViewThatFits(in: .horizontal) {
                        row(fill, radius, fills: fills, hasLabels: true)
                        row(fill, radius, fills: fills, hasLabels: false)
                    }
                }
            } else {
                HStack(spacing: theme.space.sm) {
                    ForEach(actions.indices, id: \.self) { DSDockButton(action: actions[$0], dock: fill, on: word, fills: fills) }
                }
            }
        }
        .dsTouchGap(horizontal: theme.space.sm)
        .padding(.horizontal, theme.space.sm + stroke)
        .padding(.vertical, (isBelow ? theme.space.xs : theme.space.sm) + stroke)
        .dsBox(DSBox(fill, radius: radius, elevation: style.elevation("elevation")).glass(style.isGlass("material", in: glassRoom), holds: .glyphs))
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label ?? "")
        // In a Screen Scaffold it stands in from the screen twice as far as the page.
        .padding(.horizontal, fills && floats ? pageMargin ?? theme.component("screenScaffold").space("padX") : 0)
    }
}

private extension DSFloatingDock {
    func row(_ fill: DSFillStyle, _ radius: CGFloat, fills: Bool, hasLabels: Bool) -> some View {
        DSDockRow(gap: theme.space.sm, fills: fills, least: hasLabels ? 0 : theme.size.touch) {
            ForEach(actions.indices, id: \.self) { DSDockLabelledButton(action: actions[$0], dock: fill, radius: radius, hasLabel: hasLabels) }
            if hasLabels {
                DSTwoLineRoom(labels: actions.map(\.label), style: theme.type.labelSmall)
                    .padding(.horizontal, theme.space.xs).layoutValue(key: DSDockRow.IsRoom.self, value: true)
            }
        }
    }
}

/// Where the room is not known, as when it is asked how wide it would like to be, there is enough of it.
private struct DSOfAllWidth: Layout {
    private func wide(_ proposal: ProposedViewSize) -> ProposedViewSize { ProposedViewSize(width: proposal.width ?? .infinity, height: proposal.height) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        subviews.first?.sizeThatFits(wide(proposal)) ?? .zero
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
    }
}

/// The actions of a dock with labels, all as wide as the widest, or as its room lets them.
struct DSDockRow: Layout {
    let gap: CGFloat
    let fills: Bool
    /// The least width of an action.
    var least: CGFloat = 0

    /// Marks what is as wide as an action has to be for its label. Without a width the row asks for that, so that it fits
    /// where all of its labels do.
    struct IsRoom: LayoutValueKey { static let defaultValue = false }

    static func share(natural: [CGFloat], room: CGFloat?, gap: CGFloat, fills: Bool) -> CGFloat {
        let widest = natural.max() ?? 0
        guard let room, room.isFinite, !natural.isEmpty else { return widest }
        let share = max(0, room - gap * CGFloat(natural.count - 1)) / CGFloat(natural.count)
        return fills ? share : min(widest, share)
    }

    private func actions(_ subviews: Subviews) -> [LayoutSubview] { subviews.filter { !$0[IsRoom.self] } }

    private func share(_ subviews: Subviews, _ width: CGFloat?) -> CGFloat {
        if width == nil, let room = subviews.first(where: { $0[IsRoom.self] }) { return room.sizeThatFits(.unspecified).width.rounded(.up) }
        return Self.share(natural: actions(subviews).map { max(least, $0.sizeThatFits(.unspecified).width.rounded(.up)) }, room: width, gap: gap, fills: fills)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let share = share(subviews, proposal.width), subviews = actions(subviews)
        let height = subviews.map { $0.sizeThatFits(ProposedViewSize(width: share, height: nil)).height }.max() ?? 0
        return CGSize(width: share * CGFloat(subviews.count) + gap * CGFloat(max(0, subviews.count - 1)), height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let share = share(subviews, bounds.width)
        for room in subviews where room[IsRoom.self] { room.place(at: bounds.origin, proposal: .unspecified) }
        for (index, subview) in actions(subviews).enumerated() {
            subview.place(at: CGPoint(x: bounds.minX + CGFloat(index) * (share + gap), y: bounds.minY), proposal: ProposedViewSize(width: share, height: bounds.height))
        }
    }
}

/// A glyph over its word, both in the colour of the dock's content. The press and the focus are on both.
private struct DSDockLabelledButton: View {
    let action: DSBarAction
    let dock: DSFillStyle
    let radius: CGFloat
    let hasLabel: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Button(action: action.action) {
            VStack(spacing: theme.space.xxs) {
                DSIcon(action.glyph)
                if hasLabel { DSWords(action.label, theme.type.labelSmall).multilineTextAlignment(.center) }
            }
            .padding(.horizontal, theme.space.xs)
            .frame(maxWidth: .infinity, minHeight: theme.size.touch, maxHeight: .infinity)
        }
        .buttonStyle(.dsPressable(DSBox(.plain(dock.content), radius: radius)))
        .disabled(!action.isEnabled)
        .accessibilityLabel(action.label)
    }
}

/// Icon Button's compact shape, lying flat on the dock and readable on its fill, which may be inverse.
private struct DSDockButton: View {
    let action: DSBarAction
    let dock: DSFillStyle
    let on: DSFloatingDock.Fill
    let fills: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("iconButton")
        let side = style.size("sizeCompact")
        Button(action: action.action) {
            DSIcon(action.glyph, size: .small).dsIconFrame(side).frame(maxWidth: fills ? .infinity : nil)
        }
        .buttonStyle(.dsPressable(DSBox(fill(style), radius: style.radius("radius"))))
        .disabled(!action.isEnabled)
        .accessibilityLabel(action.label)
    }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        let stroke = style.stroke("stroke")
        return switch action.emphasis {
        case .accent: theme.fill(.solid, tone: .accent)
        case .tertiary: .plain(dock.content)
        case .danger: .plain(theme.content(.dangerText, .glyph))
        // The inverse fill is the primary colour in most styles, so the two swap.
        case .primary where on == .inverse: theme.fill(.surface, stroke: stroke)
        case .primary where on == .primary: DSFillStyle(background: theme.colors.onPrimary, content: theme.colors.primary, border: nil, borderWidth: 0)
        case .primary: theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke)
        }
    }
}
