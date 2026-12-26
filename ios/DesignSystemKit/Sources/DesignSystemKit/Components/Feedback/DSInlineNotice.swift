import SwiftUI

/// A message inside the page about the content near it.
public struct DSInlineNotice: View {
    public typealias Tone = DSMessageTone
    public enum Action: String, CaseIterable, Sendable { case none, link, button, dismiss }

    private enum Accent: String, CaseIterable { case icon, bar, none }

    private let title: String?
    private let message: String?
    private let tone: Tone
    private let glyph: DSGlyph
    private let media: DSImageSource?
    private let action: Action
    private let actionLabel: String
    private let isDismissible: Bool
    private let dismissLabel: String
    private let onAction: () -> Void
    private let onDismiss: () -> Void
    @Environment(\.dsTheme) private var theme

    /// The caller takes the notice away when it reports a dismissal.
    ///
    /// - Parameters:
    ///   - glyph: Nil shows the tone's own.
    ///   - media: A picture in place of the icon. It is decoration, so VoiceOver skips it.
    ///   - actionLabel: The text of the link or button, or what VoiceOver says for the close button of `dismiss`.
    ///   - isDismissible: Adds a close button beside whatever `action` is, with `dismissLabel` and `onDismiss`.
    public init(
        title: String? = nil,
        body: String? = nil,
        tone: Tone = .info,
        glyph: DSGlyph? = nil,
        media: DSImageSource? = nil,
        action: Action = .none,
        actionLabel: String = "",
        isDismissible: Bool = false,
        dismissLabel: String = "",
        onDismiss: @escaping () -> Void = {},
        onAction: @escaping () -> Void = {}
    ) {
        self.title = title
        message = body
        self.tone = tone
        self.glyph = glyph ?? tone.glyph
        self.media = media
        self.action = action
        self.actionLabel = actionLabel
        self.isDismissible = isDismissible || action == .dismiss
        self.dismissLabel = action == .dismiss ? actionLabel : dismissLabel
        self.onAction = onAction
        self.onDismiss = action == .dismiss ? onAction : onDismiss
    }

    public var body: some View {
        let style = theme.component("inlineNotice")
        let fillWord = style.fill("fill")
        let fill = theme.fill(fillWord, tone: fillWord == .surface ? .neutral : tone.fillTone, stroke: style.stroke("stroke"))
        let radius = style.radius("radius")
        let accent = style.option("accent", as: Accent.self)
        // The border covers the bar's outer edge, so the bar starts inside it.
        let border = fill.border == nil ? 0 : fill.borderWidth
        let barWidth = accent == .bar ? theme.stroke.thick * 2 + border : 0
        HStack(alignment: .top, spacing: theme.space.md) {
            if let media { picture(media) } else if accent == .icon { icon }
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                texts
                switch action {
                case .link: DSLink(actionLabel, action: onAction).padding(.top, theme.space.xs)
                case .button:
                    DSButton(actionLabel, emphasis: .secondary, size: .compact, action: onAction)
                        .padding(.top, theme.space.sm - theme.space.xxs)
                case .none, .dismiss: EmptyView()
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if isDismissible {
                DSMessageDismiss(label: dismissLabel, color: fill.content, action: onDismiss)
            }
        }
        .padding(.vertical, theme.space.md)
        .padding(.horizontal, theme.space.lg)
        .padding(.leading, barWidth)
        .background(alignment: .leading) {
            Color.clear
                .overlay(alignment: .leading) { Rectangle().fill(theme.text(tone.fillTone)).frame(width: barWidth) }
                .clipShape(dsShape(radius))
                .accessibilityHidden(true)
        }
        .dsBox(DSBox(fill, radius: radius))
        .accessibilityElement(children: .contain)
        .dsAnnounces([title, message].compactMap(\.self).joined(separator: ". "), when: tone == .danger)
    }

    private var texts: some View {
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            if let title { Text(title).dsTextStyle(theme.type.bodyStrong) }
            if let message { Text(message).dsTextStyle(theme.type.caption).foregroundStyle(theme.colors.text) }
        }
        .accessibilityElement(children: .combine)
    }

    private func picture(_ source: DSImageSource) -> some View {
        var image = DSImage(source, ratio: .wide)
        image.corners = theme.shape.xs
        return image.frame(width: theme.size.controlLg + theme.space.sm)
    }

    /// Centred on the first line of the text at every text size.
    private var icon: some View {
        Text(verbatim: " ")
            .dsTextStyle(title == nil ? theme.type.caption : theme.type.bodyStrong)
            .hidden()
            .frame(width: theme.size.iconMd)
            .overlay {
                DSIcon(glyph).environment(\.dsContentColor, theme.text(tone.fillTone))
            }
            .accessibilityHidden(true)
    }
}
