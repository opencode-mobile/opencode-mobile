import DesignSystemKit
import SwiftUI

/// Holds the value of a specimen, so every control on a page works.
struct InputDemo<Value, Content: View>: View {
    @SpecimenValue private var value: Value
    private let content: (Binding<Value>) -> Content

    init(_ value: Value, line: UInt = #line, @ViewBuilder content: @escaping (Binding<Value>) -> Content) {
        _value = SpecimenValue(wrappedValue: value, line: line)
        self.content = content
    }

    var body: some View { content($value) }
}

/// A piece of a phone's screen to show bars and overlays in.
struct SpecimenFrame<Content: View>: View {
    let height: CGFloat
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let radius = theme.component("surface").radius("radius")
        content
            .frame(maxWidth: .infinity)
            .frame(height: height, alignment: .top)
            .background(theme.colors.bg)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .dsBox(DSBox(theme.fill(.outline), radius: radius))
    }
}

/// The screen behind an overlay.
struct SpecimenScreen: View {
    @Environment(\.dsTheme) private var theme

    private static let rows = [
        ("Harbour walk", "Two hours, mostly flat"), ("Lighthouse", "Open until six"), ("Market hall", "Closed on Mondays"),
        ("Old mill", "Bring good shoes"), ("Rose garden", "Best in June"), ("Ferry pier", "Every forty minutes"),
    ]

    var body: some View {
        // The rows run on past the end of a short frame without making the screen taller.
        Color.clear.overlay(alignment: .topLeading) { page }
    }

    private var page: some View {
        VStack(alignment: .leading, spacing: 0) {
            DSTopBar("Places", actions: [DSBarAction(.more, label: "More") {}])
            VStack(alignment: .leading, spacing: theme.space.lg) {
                ForEach(Self.rows, id: \.0) { title, detail in
                    VStack(alignment: .leading, spacing: 0) {
                        DSText(title, role: .bodyStrong)
                        DSText(detail, role: .caption, tone: .muted)
                    }
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            .padding(theme.space.screen)
        }
    }
}

extension View {
    /// A width in list rows, for a specimen that would take whatever width it is offered.
    func specimenWidth(rows: CGFloat) -> some View { modifier(SpecimenWidth(rows: rows)) }

    /// Draws with other settings than the style's.
    func specimenSettings(_ component: String, _ settings: [String: String]) -> some View {
        modifier(SpecimenSettings(component: component, settings: settings))
    }
}

private struct SpecimenWidth: ViewModifier {
    let rows: CGFloat
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.frame(width: theme.size.row * rows) }
}

private struct SpecimenSettings: ViewModifier {
    let component: String
    let settings: [String: String]
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content.environment(\.dsTheme, theme.overriding(component, settings.merging(["renderer": ""]) { own, _ in own }))
    }
}
