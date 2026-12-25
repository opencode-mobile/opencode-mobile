import SwiftUI

/// A dot and a word for the state of something, such as a connection.
public struct DSStatusLabel: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, success, warning, danger, working }
    private enum Marker: String, CaseIterable { case dot, pill, none }

    private let label: String
    private let tone: Tone
    @Environment(\.dsTheme) private var theme

    public init(_ label: String, tone: Tone = .neutral) {
        self.label = label
        self.tone = tone
    }

    public var body: some View {
        let style = theme.component("statusLabel")
        let text = Text(label).dsTextStyle(style.text("text"))
        let isWorking = tone == .working
        Group {
            switch style.option("marker", as: Marker.self) {
            case .dot:
                HStack(spacing: theme.space.sm) {
                    DSPulse(isOn: isWorking) { dot(markerColor) }
                    text
                }
            case .pill:
                let fill = theme.fill(.tonal, tone: fillTone)
                HStack(spacing: theme.space.xs) {
                    if isWorking { DSPulse { dot(fill.content) } }
                    text
                }
                .padding(.vertical, theme.space.xs)
                .padding(.horizontal, theme.space.sm)
                .dsBox(DSBox(fill, radius: theme.shape.full))
            case .none:
                DSPulse(isOn: isWorking) { text.foregroundStyle(markerColor) }
            }
        }
        .accessibilityElement(children: .combine)
    }

    private func dot(_ color: Color) -> some View {
        dsShape(theme.shape.full)
            .fill(color)
            .frame(width: theme.space.sm, height: theme.space.sm)
            .accessibilityHidden(true)
    }

    private var fillTone: DSTone {
        switch tone {
        case .neutral: .neutral
        case .success: .success
        case .warning: .warning
        case .danger: .danger
        case .working: .accent
        }
    }

    private var markerColor: Color { tone == .neutral ? theme.colors.textMuted : theme.text(fillTone) }
}
