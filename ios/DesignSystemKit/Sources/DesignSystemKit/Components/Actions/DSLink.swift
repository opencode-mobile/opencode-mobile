import SwiftUI

/// Text that goes somewhere when pressed. A `standalone` link is a control of its own. An `inline` one is
/// part of the sentence `before` + label + `after`, which wraps as one text in `sentenceRole`; the link
/// keeps the sentence's font and size. `sentenceTone` colours the words round it and not the link. A `quiet` one steps back beside something more important.
/// `role` is what a screen reader calls a control: `button` for one that does something in place. A link in a sentence is always one.
public struct DSLink: View {
    public enum Placement: String, CaseIterable, Sendable { case inline, standalone }
    public enum Emphasis: String, CaseIterable, Sendable { case `default`, quiet }
    public enum Role: String, CaseIterable, Sendable { case link, button }
    fileprivate enum Underline: String, CaseIterable { case none, always, pressed }

    private let label: String
    private let placement: Placement
    private let emphasis: Emphasis
    private let before: String
    private let after: String
    private let sentenceRole: DSTextRole
    private let sentenceTone: DSText.Tone
    private let trailingIcon: DSGlyph?
    private let isVisited: Bool
    private let role: Role
    private let look: DSLinkLook?
    private let action: () -> Void
    /// Set by a Section Header, which has settings of its own for its link.
    var words: DSTextStyle?
    var isSystem = false
    /// Set by a message whose fill has a content colour of its own.
    var tint: Color?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isEnabled) private var isEnabled

    /// Never opened: it only makes the words a link, and `openURL` calls the action instead.
    private static let address = URL(string: "ds-link:open")

    public init(
        _ label: String,
        placement: Placement = .standalone,
        emphasis: Emphasis = .default,
        before: String = "",
        after: String = "",
        sentenceRole: DSTextRole = .body,
        sentenceTone: DSText.Tone = .default,
        trailingIcon: DSGlyph? = nil,
        isVisited: Bool = false,
        role: Role = .link,
        look: DSLinkLook? = nil,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.placement = placement
        self.emphasis = emphasis
        self.before = before
        self.after = after
        self.sentenceRole = sentenceRole
        self.sentenceTone = sentenceTone
        self.trailingIcon = trailingIcon
        self.isVisited = isVisited
        self.role = role
        self.look = look
        self.action = action
    }

    public var body: some View {
        let style = theme.component("link", look: look)
        if placement == .inline, !(before.isEmpty && after.isEmpty) { sentence(style) } else { control(style) }
    }

    private func control(_ style: DSComponentStyle) -> some View {
        let isSystem = isSystem || style.option("press") == "system", isPlain = !isEnabled && style.option("disabledLook") == "plain"
        let color = isPlain ? theme.colors.textMuted : color(style), radius = theme.shape.sm
        return Button(action: action) {
            HStack(spacing: theme.space.xs) {
                if placement == .inline {
                    DSWords(label, theme.type[sentenceRole]).fontWeight(inlineWeight(style))
                } else {
                    DSWords(label, words ?? (emphasis == .quiet ? theme.type.caption : style.text("text", weight: "weight"))).multilineTextAlignment(.leading)
                }
                if let trailingIcon { DSIcon(trailingIcon, size: .small) }
            }
            .modifier(DSSystemLink(color: isSystem ? color : nil, isUnderlined: underline(style) == .always, radius: radius))
        }
        .modifier(DSLinkStyled(style: isSystem ? nil : DSLinkButtonStyle(color: color, underline: underline(style), radius: theme.shape.xs)))
        .transformEnvironment(\.dsSkipsDimming) { if isPlain { $0 = true } }
        .dsHooksFocus(radius: radius, activate: action)
        .accessibilityLabel(label)
        .accessibilityRemoveTraits(role == .button ? .isLink : .isButton)
        .accessibilityAddTraits(role == .button ? .isButton : .isLink)
    }

    /// One text, so the link wraps with its sentence. The system handles its input and VoiceOver.
    private func sentence(_ style: DSComponentStyle) -> some View {
        let color = color(style).opacity(isEnabled ? 1 : theme.state.disabledOpacity)
        let isUnderlined = underline(style) == .always || underline(style) == .pressed && previewState == .pressed
        // A no-break space, so the icon stays with the last word.
        let icon = trailingIcon.map { Text("\u{A0}\(theme.glyphImage($0, side: theme.size.iconSm, color: color))") } ?? Text(verbatim: "")
        return DSNumberFit([before, label, after], theme.type[sentenceRole]) { keep in
            Text("\(Text(verbatim: keep(before)))\(link(keep(label), color, style).underline(isUnderlined))\(icon)\(Text(verbatim: keep(after)))")
                .dsTextStyle(theme.type[sentenceRole])
        }
        .foregroundStyle(sentenceTone.color(sentenceRole, on: contentColor, in: theme))
        .tint(color)
        .environment(\.openURL, OpenURLAction { _ in
            action()
            return .handled
        })
    }

    private func link(_ label: String, _ color: Color, _ style: DSComponentStyle) -> Text {
        var words = AttributedString(label)
        words.foregroundColor = color
        if isEnabled { words.link = Self.address }
        return Text(words).fontWeight(inlineWeight(style))
    }

    private func color(_ style: DSComponentStyle) -> Color {
        tint ?? (isVisited || emphasis == .quiet ? theme.colors.textMuted : style.color("color"))
    }

    /// A quiet link is as heavy as its sentence.
    private func inlineWeight(_ style: DSComponentStyle) -> Font.Weight? { emphasis == .quiet ? nil : style.text("text").fontWeight }

    /// On glass its colour is gone, so the line has to say that it is a link.
    private func underline(_ style: DSComponentStyle) -> Underline { theme.isOnGlass ? .always : emphasis == .quiet ? .none : style.option("underline", as: Underline.self) }
}

/// How a link in a sentence looks, for text that is put together elsewhere.
struct DSInlineLinkLook {
    let color: Color
    let weight: Int
    let isUnderlined: Bool

    init(_ theme: DSTheme) {
        let style = theme.component("link")
        color = style.color("color")
        weight = style.text("text").weight
        isUnderlined = theme.isOnGlass || theme.ink != nil || style.option("underline", as: DSLink.Underline.self) == .always
    }
}

/// What the platform's own plain button holds.
private struct DSSystemLink: ViewModifier {
    /// Nil for a link that is pressed as the style says.
    let color: Color?
    let isUnderlined: Bool
    let radius: CGFloat

    func body(content: Content) -> some View {
        if let color { content.underline(isUnderlined).foregroundStyle(color).dsInSystemButton(radius: radius) } else { content }
    }
}

private struct DSLinkStyled: ViewModifier {
    let style: DSLinkButtonStyle?

    func body(content: Content) -> some View { if let style { content.buttonStyle(style) } else { content.buttonStyle(.plain) } }
}

/// The shared press look without a fill, plus the underline that may depend on the press.
private struct DSLinkButtonStyle: ButtonStyle {
    let color: Color
    let underline: DSLink.Underline
    let radius: CGFloat

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSLinkBody(color: color, underline: underline, radius: radius, label: configuration.label, isPressed: $0) }
    }
}

private struct DSLinkBody<Label: View>: View {
    let color: Color
    let underline: DSLink.Underline
    let radius: CGFloat
    let label: Label
    let isPressed: Bool
    @State private var isUnderPointer = false
    @DSPointer private var pointer

    var body: some View {
        let isTouched = isPressed || isUnderPointer && pointer.canRest
        let fill = DSFillStyle(background: nil, content: color, border: nil, borderWidth: 0, isUnderlined: underline == .always || underline == .pressed && isTouched)
        DSPressableBody(box: DSBox(fill, radius: radius), label: label, isPressed: isPressed).onHover { isUnderPointer = $0 }
    }
}
