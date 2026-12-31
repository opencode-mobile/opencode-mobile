import SwiftUI

/// A dot and a word for the state of something, such as a connection.
public struct DSStatusLabel: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, success, warning, danger, working }
    enum Marker: String, CaseIterable { case dot, pill, none }

    private let label: String
    private let tone: Tone
    private let maxLines: Int?
    @Environment(\.dsTheme) private var theme

    /// `maxLines` cuts a longer word with an ellipsis. Without it the words wrap.
    public init(_ label: String, tone: Tone = .neutral, maxLines: Int? = nil) {
        self.maxLines = maxLines
        self.label = label
        self.tone = tone
    }

    public var body: some View {
        let style = theme.component("statusLabel")
        let text = DSWords(label, style.text("text")).lineLimit(maxLines)
        let isWorking = tone == .working
        Group {
            switch style.option("marker", as: Marker.self) {
            case .dot:
                HStack(spacing: style.space("gap")) {
                    DSStatusDot(color: theme.marker(tone), isPulsing: isWorking, side: style.between("dot"))
                    // `text` is the colour of the place it stands in.
                    if style.option("color") == "textMuted" { text.foregroundStyle(theme.content(.textMuted, .word)) } else { text }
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
    /// A small step without one.
    var side: CGFloat?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSPulse(isOn: isPulsing) {
            dsShape(theme.shape.full).fill(color).frame(width: side ?? theme.space.sm, height: side ?? theme.space.sm)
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
