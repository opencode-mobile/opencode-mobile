import SwiftUI

/// Places of a Navigation Drawer that belong together, under a title when they have one.
public struct DSNavigationDrawerSection<ID: Hashable> {
    let title: String?
    let items: [DSTabBarItem<ID>]

    public init(_ title: String? = nil, items: [DSTabBarItem<ID>]) {
        self.title = title
        self.items = items
    }
}

/// All the places of an app, in a panel that slides in from the side over the screen. This is the open drawer with its
/// scrim; it fills the view it is in, which has to clip it. Screens open one with `dsNavigationDrawer(isPresented:)`.
///
/// The sidebar that stays open in a wide window is a Navigation Rail, `expanded`.
public struct DSNavigationDrawer<ID: Hashable, Header: View, Footer: View>: View {
    public typealias Section = DSNavigationDrawerSection<ID>

    private let sections: [Section]
    @Binding private var selection: ID
    private let label: String
    private let dismissLabel: String?
    private let onDismiss: () -> Void
    private let header: Header
    private let footer: Footer
    /// How far the finger has moved the panel towards its edge, nil when it is not dragged.
    @State private var drag: CGFloat?
    /// The height there is for the header, the sections and the footer.
    @State private var room: CGFloat = 0
    @AccessibilityFocusState private var isOnCurrent: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsOverlayPhase) private var phase
    @Environment(\.layoutDirection) private var layoutDirection

    /// - Parameters:
    ///   - accessibilityLabel: What VoiceOver reads for the panel, such as "Menu".
    ///   - dismissLabel: What VoiceOver reads for the area beside the panel, which closes it.
    public init(
        _ sections: [Section],
        selection: Binding<ID>,
        accessibilityLabel: String,
        dismissLabel: String? = nil,
        onDismiss: @escaping () -> Void = {},
        @ViewBuilder header: () -> Header = { EmptyView() },
        @ViewBuilder footer: () -> Footer = { EmptyView() }
    ) {
        self.sections = sections
        _selection = selection
        label = accessibilityLabel
        self.dismissLabel = dismissLabel
        self.onDismiss = onDismiss
        self.header = header()
        self.footer = footer()
    }

    public var body: some View {
        GeometryReader { area in
            let width = max(0, min(320, area.size.width - theme.size.touch))
            // Clear of the edge with the part of its fill that lies under a notch at the side.
            let past = area.safeAreaInsets.leading
            DSOverlayLayer(
                scrim: theme.colors.scrim, alignment: .leading,
                transition: .move(edge: .leading).combined(with: .offset(x: layoutDirection == .rightToLeft ? past : -past)),
                onTapOutside: onDismiss, onEscape: onDismiss, dismissLabel: dismissLabel, isInstantWhenReduced: true, scrimSpeed: .standard
            ) {
                panel
                    .frame(width: width)
                    .background { box }
                    .offset(x: layoutDirection == .rightToLeft ? shift : -shift)
                    .modifier(DSSwipeGesture(
                        onMove: { drag = max(0, -$0) },
                        // Past a quarter of its width it closes.
                        onEnd: { distance, _ in if -distance > width / 4 { onDismiss() } else { settle() } },
                        onCancel: settle
                    ))
                    .allowsHitTesting(phase != .still)
            }
        }
        .onChange(of: phase, initial: true) { if phase == .shown { isOnCurrent = true } }
    }

    /// Only the edge towards the page has corners and a line.
    private var box: some View {
        let style = theme.component("navigationDrawer")
        let stroke = style.stroke("stroke")
        var box = DSBox(theme.grounds.fill(.raised, stroke: stroke), radius: style.radius("radius"), elevation: style.elevation("elevation"))
        box.squareEdges = .leading
        return Color.clear.dsBox(box)
            .padding([.vertical, .leading], -stroke)
            .ignoresSafeArea()
    }

    private var panel: some View {
        DSOverlayColumn(room: room, label: label, hugs: false) {
            if Header.self != EmptyView.self { end { header } }
        } content: {
            VStack(alignment: .leading, spacing: theme.space.lg) {
                ForEach(sections.indices, id: \.self) { section(sections[$0]) }
            }
            .padding(.vertical, theme.space.sm)
            .padding(.horizontal, theme.space.md)
        } foot: {
            if Footer.self != EmptyView.self { end { footer } }
        }
        .frame(maxHeight: .infinity, alignment: .top)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { room = $0 }
        .padding(.vertical, theme.space.sm)
        .dsClearOfWindowControls(.top)
        .environment(\.dsPreviewState, nil)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private func end(@ViewBuilder _ content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 0) { content() }
            .frame(maxWidth: .infinity, alignment: .leading)
            .environment(\.dsSheetMargin, theme.space.lg)
            .padding(.vertical, theme.space.sm)
            .padding(.horizontal, theme.space.lg + theme.space.xs)
            .fixedSize(horizontal: false, vertical: true)
    }

    private func section(_ section: Section) -> some View {
        let gap = theme.component("navigationRail").space("gap")
        return VStack(alignment: .leading, spacing: gap) {
            if let title = section.title {
                DSText(title, role: .labelSmall, tone: .muted)
                    .padding(.vertical, theme.space.xs)
                    .padding(.horizontal, theme.space.md)
                    .accessibilityAddTraits(.isHeader)
            }
            ForEach(section.items) { item in
                let isCurrent = item.id == selection
                DSNavigationItem(item: item, isSelected: isCurrent, isCompact: false, side: theme.space.md) {
                    onDismiss()
                    if !isCurrent { selection = item.id }
                }
                .background { if isCurrent { DSFirstFocus() } }
                .modifier(DSSpokenFirst(isFirst: isCurrent, isFocused: $isOnCurrent))
            }
        }
        .dsTouchGap(vertical: gap)
    }

    // MARK: Dragging

    private var shift: CGFloat { drag ?? (previewState == .pressed ? theme.size.touch : 0) }

    private func settle() { withAnimation(theme.motion.animation(.standard)) { drag = nil } }
}

private struct DSSpokenFirst: ViewModifier {
    let isFirst: Bool
    let isFocused: AccessibilityFocusState<Bool>.Binding

    func body(content: Content) -> some View {
        if isFirst { content.accessibilityFocused(isFocused) } else { content }
    }
}

public extension View {
    /// Opens a Navigation Drawer over the window. A choice closes it and then sets `selection`; Escape, a tap beside the
    /// panel and a drag towards its edge only close it.
    func dsNavigationDrawer<ID: Hashable>(
        isPresented: Binding<Bool>,
        sections: [DSNavigationDrawerSection<ID>],
        selection: Binding<ID>,
        accessibilityLabel: String,
        dismissLabel: String? = nil,
        @ViewBuilder header: @escaping () -> some View = { EmptyView() },
        @ViewBuilder footer: @escaping () -> some View = { EmptyView() }
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .slow, isInstantWhenReduced: true) {
            DSNavigationDrawer(
                sections, selection: selection, accessibilityLabel: accessibilityLabel, dismissLabel: dismissLabel,
                onDismiss: { isPresented.wrappedValue = false }, header: header, footer: footer
            )
        })
    }
}
