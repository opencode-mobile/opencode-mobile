import SwiftUI

/// A dot and a word for the state of something, such as a connection.
public struct DSStatusLabel: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, success, warning, danger, working }
    enum Marker: String, CaseIterable { case dot, pill, none }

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
                    DSStatusDot(color: theme.marker(tone), isPulsing: isWorking)
                    text
                }
            case .pill:
                let fill = theme.fill(.tonal, tone: tone.fillTone)
                HStack(spacing: theme.space.xs) {
                    if isWorking { DSStatusDot(color: fill.content, isPulsing: true) }
                    text
                }
                .padding(.vertical, theme.space.xs)
                .padding(.horizontal, theme.space.sm)
                .dsBox(DSBox(fill, radius: theme.shape.full))
            case .none:
                DSPulse(isOn: isWorking) { text.foregroundStyle(theme.content(tone == .neutral ? .textMuted : tone.fillTone.textRole, .word)) }
            }
        }
        .accessibilityElement(children: .combine)
    }
}

/// The dot of a state, which breathes while something is going on.
struct DSStatusDot: View {
    let color: Color
    let isPulsing: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSPulse(isOn: isPulsing) {
            dsShape(theme.shape.full).fill(color).frame(width: theme.space.sm, height: theme.space.sm)
        }
        .accessibilityHidden(true)
    }
}

private extension DSStatusLabel.Tone {
    var fillTone: DSTone {
        switch self {
        case .neutral: .neutral
        case .success: .success
        case .warning: .warning
        case .danger: .danger
        case .working: .accent
        }
    }
}

extension DSTheme {
    /// The colour of a state's dot.
    func marker(_ tone: DSStatusLabel.Tone) -> Color { tone == .neutral ? marks.textMuted : marks[tone.fillTone.paintRole] }
}
