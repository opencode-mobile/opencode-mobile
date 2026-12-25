import SwiftUI

/// A short list of actions that opens from a button. This is the open list; it hugs its items.
/// Screens open one from a button with `dsMenu(isPresented:)`.
public struct DSMenu: View {
    public struct Item {
        public enum Variant: String, CaseIterable, Sendable { case plain, icon, checked, danger }

        let variant: Variant
        let label: String
        let glyph: DSGlyph?
        let isOn: Bool
        let isEnabled: Bool
        let action: () -> Void

        public static func plain(_ label: String, isEnabled: Bool = true, action: @escaping () -> Void) -> Item {
            Item(variant: .plain, label: label, glyph: nil, isOn: false, isEnabled: isEnabled, action: action)
        }

        public static func icon(_ label: String, _ glyph: DSGlyph, isEnabled: Bool = true, action: @escaping () -> Void) -> Item {
            Item(variant: .icon, label: label, glyph: glyph, isOn: false, isEnabled: isEnabled, action: action)
        }

        /// One of a set of choices, with a check mark while `isOn`.
        public static func checked(_ label: String, isOn: Bool, isEnabled: Bool = true, action: @escaping () -> Void) -> Item {
            Item(variant: .checked, label: label, glyph: nil, isOn: isOn, isEnabled: isEnabled, action: action)
        }

        public static func danger(_ label: String, glyph: DSGlyph? = nil, isEnabled: Bool = true, action: @escaping () -> Void) -> Item {
            Item(variant: .danger, label: label, glyph: glyph, isOn: false, isEnabled: isEnabled, action: action)
        }
    }

    private let sections: [[Item]]
    private let onDismiss: () -> Void
    /// As wide as its place, for a Select, and not as its items.
    var fillsWidth = false
    /// Section and place of the item with keyboard focus.
    @FocusState private var focused: IndexPath?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsOverlayPhase) private var phase

    /// Sections are divided by a line.
    public init(_ sections: [[Item]], onDismiss: @escaping () -> Void = {}) {
        self.sections = sections
        self.onDismiss = onDismiss
    }

    public var body: some View {
        let style = theme.component("menu")
        let stroke = style.stroke("stroke")
        let radius = style.radius("radius")
        let inset = min(theme.space.xs, radius)
        DSHug(minWidth: theme.size.touch * 4.5, fillsWidth: fillsWidth) {
            ScrollView {
                VStack(spacing: 0) {
                    ForEach(sections.indices, id: \.self) { section in
                        if section > 0 { DSDivider().padding(.vertical, inset) }
                        ForEach(sections[section].indices, id: \.self) { place in
                            row(sections[section][place], style)
                                .focused($focused, equals: IndexPath(indexes: [section, place]))
                                .dsPreviewState(previewState, onItem: section == 0 ? place : 0)
                        }
                    }
                }
                .dsTouchGap(vertical: 0)
                .padding(.vertical, inset)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .padding(stroke)
        .dsBox(DSBox(theme.fill(.raised, stroke: stroke), radius: radius, elevation: style.elevation("elevation"), clipsContent: true))
        .onKeyPress(.upArrow) { move(-1) }
        .onKeyPress(.downArrow) { move(1) }
        .onAppear { if phase != .still { focused = places.first { item($0).isOn } ?? places.first } }
        .accessibilityElement(children: .contain)
    }

    private func row(_ item: Item, _ style: DSComponentStyle) -> some View {
        Button {
            item.action()
            onDismiss()
        } label: {
            HStack(spacing: theme.space.md) {
                if let glyph = item.glyph { DSIcon(glyph) }
                Text(item.label)
                    .dsTextStyle(style.text("text"))
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if item.variant == .checked { DSIcon(.check, tone: .accent).opacity(item.isOn ? 1 : 0) }
            }
            .padding(.vertical, theme.space.xs)
            .padding(.horizontal, theme.space.lg)
            .frame(minHeight: style.size("itemHeight"))
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(
            .plain(item.variant == .danger ? theme.colors.danger : theme.colors.text),
            radius: theme.shape.none
        )))
        .disabled(!item.isEnabled)
        .accessibilityLabel(item.label)
        .accessibilityAddTraits(item.isOn ? .isSelected : [])
    }

    // MARK: Arrow keys

    private var places: [IndexPath] {
        sections.indices
            .flatMap { section in sections[section].indices.map { IndexPath(indexes: [section, $0]) } }
            .filter { item($0).isEnabled }
    }

    private func item(_ place: IndexPath) -> Item { sections[place[0]][place[1]] }

    private func move(_ step: Int) -> KeyPress.Result {
        let places = places
        guard let focused, let index = places.firstIndex(of: focused) else { return .ignored }
        self.focused = places[(index + step + places.count) % places.count]
        return .handled
    }
}

public extension View {
    /// Opens a Menu next to this view, usually its button. Picking an item, a tap outside and Escape close it.
    /// `dismissLabel` is what VoiceOver reads for the area outside the menu.
    func dsMenu(isPresented: Binding<Bool>, sections: [[DSMenu.Item]], dismissLabel: String? = nil) -> some View {
        modifier(DSMenuPresenter(isPresented: isPresented, sections: sections, dismissLabel: dismissLabel))
    }
}

struct DSMenuPresenter: ViewModifier {
    @Binding var isPresented: Bool
    let sections: [[DSMenu.Item]]
    var dismissLabel: String?
    var matchesAnchorWidth = false
    @State private var anchor = CGRect.zero

    func body(content: Content) -> some View {
        let anchor = anchor
        content
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { self.anchor = $0 }
            .modifier(DSOverlayPresenter(isPresented: $isPresented, speed: .quick) {
                DSMenuStage(
                    sections: sections, anchor: anchor, dismissLabel: dismissLabel, matchesAnchorWidth: matchesAnchorWidth
                ) { isPresented = false }
            })
    }
}

/// The window behind an open menu, with the menu next to its anchor.
private struct DSMenuStage: View {
    let sections: [[DSMenu.Item]]
    /// In window coordinates.
    let anchor: CGRect
    let dismissLabel: String?
    let matchesAnchorWidth: Bool
    let onDismiss: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    private var menu: DSMenu {
        var menu = DSMenu(sections, onDismiss: onDismiss)
        menu.fillsWidth = matchesAnchorWidth
        return menu
    }

    var body: some View {
        GeometryReader { area in
            let origin = area.frame(in: .global).origin
            DSOverlayLayer(
                scrim: .clear, alignment: .topLeading, transition: .opacity,
                onTapOutside: onDismiss, onEscape: onDismiss, dismissLabel: dismissLabel
            ) {
                DSAnchoredLayout(
                    placement: DSAnchoredPlacement(
                        edge: .bottom,
                        alignment: .start,
                        gap: theme.space.xs,
                        margin: theme.space.xs,
                        isRightToLeft: layoutDirection == .rightToLeft
                    ),
                    anchor: anchor.offsetBy(dx: -origin.x, dy: -origin.y),
                    // A longer menu scrolls, so the screen it belongs to stays in view.
                    heightShare: 0.6,
                    matchesAnchorWidth: matchesAnchorWidth
                ) {
                    menu
                }
            }
        }
    }
}
