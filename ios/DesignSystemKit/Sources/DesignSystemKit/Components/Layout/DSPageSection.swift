import SwiftUI

public enum DSPageSectionGround: String, CaseIterable, Sendable { case sunken, surface, subtle, raised }

/// A part of a page from edge to edge on a ground of its own, with an optional Section Header. What is in it stands on the
/// page's text edge, and an Edge to Edge inside works as on the page. It stands directly on the page, not in a sheet or a Card.
public struct DSPageSection<Content: View>: View {
    public typealias Ground = DSPageSectionGround

    private let ground: Ground
    private let header: DSSectionHeader?
    private let look: DSPageSectionLook?
    private let content: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenMargin) private var margin

    public init(ground: Ground = .sunken, header: DSSectionHeader? = nil, look: DSPageSectionLook? = nil, @ViewBuilder content: () -> Content) {
        self.ground = ground
        self.header = header
        self.look = look
        self.content = content()
    }

    public var body: some View {
        let style = theme.component("pageSection", look: look), margin = margin ?? 0
        let radius = style.radius("radius"), stroke = style.stroke("stroke")
        VStack(alignment: .leading, spacing: theme.space.sm) {
            header
            VStack(alignment: .leading, spacing: 0) { content }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, style.space("padY"))
        .padding(.horizontal, margin)
        .dsBox(DSBox(DSFillStyle(background: color, content: theme.colors.text, border: nil, borderWidth: 0), radius: radius))
        .overlay {
            VStack(spacing: 0) {
                theme.colors.border.frame(height: stroke)
                Spacer(minLength: 0)
                theme.colors.border.frame(height: stroke)
            }
            .clipShape(dsShape(radius))
            .allowsHitTesting(false)
            .accessibilityHidden(true)
        }
        .padding(.horizontal, -margin)
        .modifier(DSNamedGroup(name: header?.title))
    }

    private var color: Color {
        let colors = theme.grounds.colors
        return switch ground {
        case .sunken: colors.surfaceSunken
        case .surface: colors.surface
        case .subtle: colors.bgSubtle
        case .raised: colors.surfaceRaised
        }
    }
}

/// A group for VoiceOver, or nothing without a name.
private struct DSNamedGroup: ViewModifier {
    let name: String?

    func body(content: Content) -> some View {
        if let name { content.accessibilityElement(children: .contain).accessibilityLabel(name) } else { content }
    }
}
