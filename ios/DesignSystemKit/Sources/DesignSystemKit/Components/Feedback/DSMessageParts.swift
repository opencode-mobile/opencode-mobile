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
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("iconButton")
        let side = style.size("sizeCompact")
        Button(action: action) {
            DSIcon(.close, size: .small).frame(width: side, height: side)
        }
        .buttonStyle(.dsPressable(DSBox(theme.fill(.ghost).recoloured(color), radius: style.radius("radius"))))
        .accessibilityLabel(label)
        // The button's own room reaches into the message's padding, so the message keeps its height.
        .padding(.vertical, -theme.space.sm)
        .padding(.trailing, -theme.space.sm)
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
            Text(label)
                .dsTextStyle(style.text("text"))
                .multilineTextAlignment(.center)
                .padding(.horizontal, padX)
                .padding(.vertical, theme.space.xs)
                .frame(minHeight: style.size("heightCompact"))
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: style.radius("radius"))))
    }
}

/// The link of a notice, drawn from Link's settings.
struct DSMessageLink: View {
    let label: String
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Button(action: action) {
            Text(label)
                .dsTextStyle(theme.component("link").text("text"))
                .multilineTextAlignment(.leading)
        }
        .buttonStyle(DSMessageLinkStyle(theme: theme))
        .accessibilityAddTraits(.isLink)
    }
}

private struct DSMessageLinkStyle: ButtonStyle {
    private enum Underline: String, CaseIterable { case none, always, pressed }

    let theme: DSTheme

    func makeBody(configuration: Configuration) -> some View {
        let style = theme.component("link")
        var fill = theme.fill(.ghost).recoloured(style.color("color"))
        fill.isUnderlined = switch style.option("underline", as: Underline.self) {
        case .none: false
        case .always: true
        case .pressed: configuration.isPressed
        }
        return DSPressableStyle(box: DSBox(fill, radius: theme.shape.xs)).makeBody(configuration: configuration)
    }
}

extension DSFillStyle {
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
    func dsAnnounces(_ message: String, when isUrgent: Bool) -> some View {
        onAppear {
            guard isUrgent else { return }
            var text = AttributedString(message)
            text.accessibilitySpeechAnnouncementPriority = .high
            AccessibilityNotification.Announcement(text).post()
        }
    }
}
