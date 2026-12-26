import SwiftUI

/// One header of an Accordion and what it opens.
public struct DSAccordionItem: Identifiable {
    public let id: String
    let title: String
    let isDisabled: Bool
    let content: AnyView

    /// `id` is the title when it is nil. Give one when titles repeat.
    public init(_ title: String, id: String? = nil, isDisabled: Bool = false, @ViewBuilder content: () -> some View) {
        self.id = id ?? title
        self.title = title
        self.isDisabled = isDisabled
        self.content = AnyView(content())
    }

    public init(_ title: String, id: String? = nil, isDisabled: Bool = false, content: String) {
        self.init(title, id: id, isDisabled: isDisabled) { Text(content) }
    }
}

/// Headers that open and close the content below them. In a `single` group, opening one closes the others.
public struct DSAccordion: View {
    public enum Group: String, CaseIterable, Sendable {
        case single, multiple

        /// The open items after a press on `id`.
        func toggling(_ id: String, in expanded: Set<String>) -> Set<String> {
            if expanded.contains(id) { return expanded.subtracting([id]) }
            return self == .single ? [id] : expanded.union([id])
        }
    }

    private enum Container: String, CaseIterable { case plain, card }

    private let items: [DSAccordionItem]
    private let group: Group
    private let expandedLabel: String
    private let collapsedLabel: String
    private let binding: Binding<Set<String>>?
    @State private var ownExpanded: Set<String>
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// Keeps track of the open items itself. VoiceOver reads `expandedLabel` or `collapsedLabel` after a title.
    public init(
        _ items: [DSAccordionItem],
        group: Group = .single,
        expandedLabel: String,
        collapsedLabel: String,
        initiallyExpanded: Set<String> = []
    ) {
        self.items = items
        self.group = group
        self.expandedLabel = expandedLabel
        self.collapsedLabel = collapsedLabel
        binding = nil
        _ownExpanded = State(initialValue: initiallyExpanded)
    }

    /// `expanded` holds the ids of the open items.
    public init(
        _ items: [DSAccordionItem],
        group: Group = .single,
        expandedLabel: String,
        collapsedLabel: String,
        expanded: Binding<Set<String>>
    ) {
        self.items = items
        self.group = group
        self.expandedLabel = expandedLabel
        self.collapsedLabel = collapsedLabel
        binding = expanded
        _ownExpanded = State(initialValue: [])
    }

    public var body: some View {
        let style = theme.component("accordion")
        let stroke = style.stroke("stroke")
        switch style.option("container", as: Container.self) {
        case .card:
            let box = DSBox(theme.fill(.surface, stroke: stroke), radius: style.radius("radius"))
            VStack(spacing: theme.space.sm) {
                ForEach(items) { item in
                    section(item, style, insets: (theme.space.lg, 0), radius: max(0, box.radius - stroke))
                        .padding(stroke)
                        .dsBox(box)
                }
            }
        case .plain:
            // The text starts where a List Item's does.
            let insets = DSRowInsets(theme, hasEdges: false)
            VStack(spacing: 0) {
                line(stroke)
                ForEach(items) { item in
                    section(item, style, insets: (insets.content, insets.outset), radius: style.radius("radius"))
                    line(stroke)
                }
            }
        }
    }

    private var expanded: Set<String> { binding?.wrappedValue ?? ownExpanded }

    private func toggle(_ id: String) {
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) {
            let next = group.toggling(id, in: expanded)
            if let binding { binding.wrappedValue = next } else { ownExpanded = next }
        }
    }

    private func line(_ width: CGFloat) -> some View {
        Rectangle().fill(theme.colors.border).frame(height: width).accessibilityHidden(true)
    }

    /// `insets` are the room between the header's fill and its text, and how far the fill reaches past the item.
    private func section(
        _ item: DSAccordionItem, _ style: DSComponentStyle, insets: (content: CGFloat, outset: CGFloat), radius: CGFloat
    ) -> some View {
        let isExpanded = expanded.contains(item.id)
        return VStack(spacing: 0) {
            DSAccordionHeader(
                title: item.title,
                isExpanded: isExpanded,
                stateLabel: isExpanded ? expandedLabel : collapsedLabel,
                indicator: style.option("indicator", as: DSAccordionHeader.Indicator.self),
                padding: insets.content,
                radius: radius
            ) { toggle(item.id) }
                .disabled(item.isDisabled)
                .padding(.horizontal, -insets.outset)
            // The clipped stack grows and shrinks, so the content is uncovered instead of sliding over the next item.
            VStack(spacing: 0) {
                if isExpanded {
                    item.content
                        .dsTextStyle(theme.type.body)
                        .foregroundStyle(theme.colors.textMuted)
                        .environment(\.dsContentColor, theme.colors.textMuted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.top, theme.space.xs)
                        .padding(.horizontal, insets.content - insets.outset)
                        .padding(.bottom, theme.space.lg)
                        .transition(.opacity)
                }
            }
            .clipped()
        }
    }
}

private struct DSAccordionHeader: View {
    enum Indicator: String, CaseIterable { case chevron, plus }

    let title: String
    let isExpanded: Bool
    let stateLabel: String
    let indicator: Indicator
    let padding: CGFloat
    let radius: CGFloat
    let toggle: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Button(action: toggle) {
            HStack(spacing: theme.space.md) {
                Text(title)
                    .dsTextStyle(theme.type.bodyStrong)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                switch indicator {
                case .chevron: DSIcon(.chevronDown, tone: .muted).rotationEffect(.degrees(isExpanded ? 180 : 0))
                case .plus: DSIcon(isExpanded ? .minus : .plus, tone: .muted)
                }
            }
            .padding(.horizontal, padding)
            .padding(.vertical, theme.space.sm)
            .frame(minHeight: max(theme.size.row, theme.size.touch))
        }
        .buttonStyle(.dsPressable(DSBox(theme.fill(.ghost), radius: radius)))
        .accessibilityLabel(title)
        .accessibilityValue(stateLabel)
    }
}
