import SwiftUI

/// One place of Breadcrumbs. The last one is where the person is; its action never runs.
public struct DSBreadcrumb {
    let label: String
    let action: () -> Void

    public init(_ label: String, action: @escaping () -> Void = {}) {
        self.label = label
        self.action = action
    }
}

/// The path to the current place on one line, each place but the last a button. When it does not fit, the places between
/// the first and the last go into a menu behind a "more" button.
public struct DSBreadcrumbs: View {
    private enum Separator: String, CaseIterable { case chevron, slash, dot }

    private let items: [DSBreadcrumb]
    private let isCollapsed: Bool
    private let label: String
    private let moreLabel: String
    private let dismissLabel: String?
    @State private var isOpen = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    /// `isCollapsed` draws the short form at any width. `moreLabel` is what VoiceOver reads for the "more" button and
    /// `dismissLabel` for the area outside its menu.
    public init(_ items: [DSBreadcrumb], isCollapsed: Bool = false, accessibilityLabel: String, moreLabel: String, dismissLabel: String? = nil) {
        self.items = items
        self.isCollapsed = isCollapsed
        label = accessibilityLabel
        self.moreLabel = moreLabel
        self.dismissLabel = dismissLabel
    }

    public var body: some View {
        let style = theme.component("breadcrumbs")
        Group {
            if isCollapsed, items.count > 2 {
                short(style)
            } else {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 0) {
                        ForEach(items.indices, id: \.self) { index in
                            if index > 0 { separator(style) }
                            place(index, style)
                        }
                    }
                    .fixedSize()
                    short(style)
                }
            }
        }
        .dsTextStyle(style.text("text"))
        .frame(maxWidth: .infinity, minHeight: theme.size.controlSm, alignment: .leading)
        // Targets of places beside each other meet in the middle of the separator.
        .dsTouchGap(horizontal: style.space("gap") * 2 + theme.space.xs)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    @ViewBuilder private func short(_ style: DSComponentStyle) -> some View {
        DSBreadcrumbLine {
            if items.count > 1 {
                place(0, style)
                separator(style)
            }
            if items.count > 2 {
                more(style)
                separator(style)
            }
            if !items.isEmpty { place(items.count - 1, style) }
        }
    }

    @ViewBuilder private func place(_ index: Int, _ style: DSComponentStyle) -> some View {
        let words = Text(items[index].label).lineLimit(1)
        if index == items.count - 1 {
            words
                .foregroundStyle(theme.colors.text)
                .accessibilityAddTraits(.isSelected)
                .layoutValue(key: DSBreadcrumbPart.self, value: .here)
        } else {
            Button(action: items[index].action) { words }
                .buttonStyle(.dsPressable(DSBox(.plain(style.color("color")), radius: theme.shape.xs)))
                // A state shown in the playground belongs to the first place.
                .dsPreviewState(index == 0 ? previewState : nil)
                .accessibilityLabel(items[index].label)
                .layoutValue(key: DSBreadcrumbPart.self, value: .first)
        }
    }

    private func more(_ style: DSComponentStyle) -> some View {
        Button { isOpen = true } label: { DSIcon(.more, size: .small) }
            .buttonStyle(.dsPressable(DSBox(.plain(style.color("color")), radius: theme.shape.xs)))
            .dsPreviewState(nil)
            .accessibilityLabel(moreLabel)
            .dsMenu(
                isPresented: $isOpen, sections: [items.dropFirst().dropLast().map { item in .plain(item.label, action: item.action) }],
                dismissLabel: dismissLabel
            )
    }

    private func separator(_ style: DSComponentStyle) -> some View {
        Group {
            switch style.option("separator", as: Separator.self) {
            case .chevron: DSIcon(.chevronRight, size: .small)
            case .slash: Text(verbatim: "/")
            case .dot: Text(verbatim: "\u{B7}")
            }
        }
        .environment(\.dsContentColor, theme.colors.textSubtle)
        .foregroundStyle(theme.colors.textSubtle)
        .fixedSize()
        .padding(.horizontal, style.space("gap"))
        .accessibilityHidden(true)
    }
}

private struct DSBreadcrumbPart: LayoutValueKey {
    enum Part { case first, here, other }
    static let defaultValue = Part.other
}

/// The short form. The first place takes 45% of the width at most, and the last one what is left.
private struct DSBreadcrumbLine: Layout {
    private static let firstShare: CGFloat = 0.45

    private func sizes(_ subviews: Subviews, width: CGFloat?) -> [CGSize] {
        var sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        guard let width, sizes.map(\.width).reduce(0, +) > width else { return sizes }
        func cut(_ part: DSBreadcrumbPart.Part, to room: CGFloat) {
            guard let index = subviews.firstIndex(where: { $0[DSBreadcrumbPart.self] == part }), sizes[index].width > room else { return }
            sizes[index] = CGSize(width: max(0, room), height: subviews[index].sizeThatFits(ProposedViewSize(width: max(0, room), height: nil)).height)
        }
        cut(.first, to: width * Self.firstShare)
        let others = zip(subviews, sizes).filter { $0.0[DSBreadcrumbPart.self] != .here }.map(\.1.width).reduce(0, +)
        cut(.here, to: width - others)
        return sizes
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let sizes = sizes(subviews, width: proposal.width)
        return CGSize(width: sizes.map(\.width).reduce(0, +), height: sizes.map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (view, size) in zip(subviews, sizes(subviews, width: proposal.width ?? bounds.width)) {
            view.place(at: CGPoint(x: x, y: bounds.midY), anchor: .leading, proposal: ProposedViewSize(size))
            x += size.width
        }
    }
}
