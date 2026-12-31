import SwiftUI

/// The tone of a message. Inline Notice and Banner share it.
public enum DSMessageTone: String, CaseIterable, Sendable {
    case info, success, warning, danger, neutral

    var fillTone: DSTone {
        switch self {
        case .info: .info
        case .success: .success
        case .warning: .warning
        case .danger: .danger
        case .neutral: .neutral
        }
    }

    var glyph: DSGlyph {
        switch self {
        case .info: .info
        case .success: .success
        case .warning: .warning
        case .danger: .error
        case .neutral: .bell
        }
    }
}

/// The close button of a message, in the message's own content colour.
struct DSMessageDismiss: View {
    let label: String
    let color: Color
    /// Behind the glyph. Nil for none.
    var circle: DSFillStyle?
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    private var fill: DSFillStyle {
        circle?.withContent(color) ?? theme.fill(.ghost).recoloured(color)
    }

    var body: some View {
        let style = theme.component("iconButton")
        let side = style.size("sizeCompact")
        Button(action: action) {
            DSIcon(.close, size: .small).dsIconFrame(side)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: style.radius("radius"))))
        .accessibilityLabel(label)
    }
}

/// A compact button without a background, in the content colour of the message it sits on.
struct DSMessageButton: View {
    let label: String
    let fill: DSFillStyle
    let padX: CGFloat
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("button")
        Button(action: action) {
            DSWords(label, style.text("text"))
                .multilineTextAlignment(.center)
                .padding(.horizontal, padX)
                .padding(.vertical, theme.space.xs)
                .frame(minHeight: style.between("heightCompact") ?? style.size("heightCompact"))
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: style.radius("radius"))))
    }
}

extension DSFillStyle {
    func withContent(_ color: Color) -> DSFillStyle {
        var copy = self
        copy.content = color
        return copy
    }

    /// A see-through fill with its content, and its border when it has one, in another colour.
    func recoloured(_ color: Color) -> DSFillStyle {
        guard background == nil else { return self }
        var copy = self
        copy.content = color
        if border != nil { copy.border = color }
        return copy
    }
}

extension View {
    /// Reads an urgent message out when it appears.
    func dsAnnounces(_ message: String, when isUrgent: Bool) -> some View { modifier(DSAnnounces(message: message, isUrgent: isUrgent)) }
}

public extension EnvironmentValues {
    /// False where a danger Inline Notice or Banner is standing content of a screen and no event, so nothing is read out when it appears.
    /// It is still read when a person comes to it.
    @Entry var dsAnnouncesMessages = true
}

extension EnvironmentValues {
    /// For tests: hears what is announced.
    @Entry var dsAnnouncementHeard: (@MainActor (String) -> Void)?
}

private struct DSAnnounces: ViewModifier {
    let message: String
    let isUrgent: Bool
    @Environment(\.dsAnnouncesMessages) private var announces
    @Environment(\.dsAnnouncementHeard) private var heard

    func body(content: Content) -> some View {
        content.onAppear {
            guard isUrgent, announces else { return }
            var text = AttributedString(message)
            text.accessibilitySpeechAnnouncementPriority = .high
            AccessibilityNotification.Announcement(text).post()
            heard?(message)
        }
    }
}

extension DSButton {
    /// The action of a message that keeps the style's own button.
    static func onMessage(_ label: String, action: @escaping () -> Void) -> DSButton {
        var button = DSButton(label, emphasis: .secondary, size: .compact, action: action)
        button.isOnMessage = true
        return button
    }
}
