import SwiftUI

/// A bar of actions for the current screen or selection.
public struct DSToolbar: View {
    public enum Placement: String, CaseIterable, Sendable { case bottom, inline }
    private enum Fill: String, CaseIterable { case bg, surface }

    private let placement: Placement
    private let label: String?
    private let actions: [DSBarAction]
    private let content: AnyView?
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.dsBarPlacement) private var place
    /// Whether it holds a field to write in.
    @State private var hasField = false

    public init(_ actions: [DSBarAction], placement: Placement = .bottom, accessibilityLabel: String? = nil) {
        self.actions = actions
        self.placement = placement
        label = accessibilityLabel
        content = nil
    }

    /// For actions that are more than icons, such as a group of buttons.
    public init(placement: Placement = .bottom, accessibilityLabel: String? = nil, @ViewBuilder actions: () -> some View) {
        self.actions = []
        self.placement = placement
        label = accessibilityLabel
        content = AnyView(actions())
    }

    public var body: some View {
        let style = theme.component("toolbar")
        let stroke = style.stroke("stroke")
        let elevation = style.elevation("elevation")
        let isInline = placement == .inline
        let isGlass = style.isGlass("material", isInPlace: !isInline, in: glassRoom)
        let background = theme.isOnGlass ? theme.grounds.colors.surface : style.option("fill", as: Fill.self) == .bg ? theme.colors.bg : theme.grounds.colors.surface
        let row = HStack(spacing: theme.space.xs) {
            ForEach(actions.indices, id: \.self) { index in
                DSBarActionButton(actions[index]).frame(maxWidth: isInline ? nil : .infinity)
            }
            if let content {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: theme.space.sm) { content }
                    // A label breaks between words only, so with large text the icons beside it give way.
                    HStack(spacing: theme.space.sm) { content }.environment(\.dsHoldsIconSize, true)
                }
            }
        }
        .onPreferenceChange(DSHasField.self) { found in Task { @MainActor in hasField = found } }
        // Labelled buttons line up with the page; bare icons and a field keep the bar's own margin.
        .padding(.vertical, isInline || isNarrow ? theme.space.xs : theme.space.sm)
        .padding(.horizontal, isInline ? theme.space.xs : isNarrow ? theme.space.sm : theme.space.screen)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label ?? "")
        .environment(\.dsKeepsGlyphColor, true)

        if isInline {
            row.padding(stroke)
                .frame(minHeight: theme.size.controlLg)
                .dsBox(DSBox(fill(background, stroke), radius: theme.component("surface").radius("radius"), elevation: elevation))
        } else {
            row.dsStands(in: DSBox(fill(background, 0), radius: 0).glass(isGlass, holds: .words))
                .padding(.top, stroke)
                .frame(maxWidth: .infinity, minHeight: theme.size.controlLg)
                .overlay(alignment: .top) {
                    Rectangle().fill(theme.colors.border).frame(height: stroke).opacity(isGlass || theme.isOnGlass ? 0 : 1).ignoresSafeArea(edges: .horizontal).accessibilityHidden(true)
                }
                // One shape out to the edges of the screen, or its shadow would show under the buttons.
                .backgroundPreferenceValue(DSHoldsWords.self) { hasWords in
                    Color.clear.dsBox(DSBox(fill(background, 0), radius: theme.shape.none, elevation: elevation).glass(isGlass, holds: hasWords ? .words : .glyphs))
                        .dsGlassStaysBehind()
                        .padding(.bottom, isGlass ? -place.overhang : 0)
                        .ignoresSafeArea(edges: [.bottom, .horizontal])
                }
        }
    }

    private var isNarrow: Bool { content == nil || hasField }

    private func fill(_ background: Color, _ stroke: CGFloat) -> DSFillStyle {
        var fill = theme.fill(.surface, stroke: stroke)
        fill.background = background
        return fill
    }
}
