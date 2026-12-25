import SwiftUI

/// A message inside the page about the content near it.
public struct DSInlineNotice: View {
    public typealias Tone = DSMessageTone
    public enum Action: String, CaseIterable, Sendable { case none, link, dismiss }

    private enum Accent: String, CaseIterable { case icon, bar, none }

    private let title: String
    private let message: String?
    private let tone: Tone
    private let glyph: DSGlyph
    private let action: Action
    private let actionLabel: String
    private let onAction: () -> Void
    @Environment(\.dsTheme) private var theme

    /// `glyph` nil shows the tone's own. `actionLabel` is the link's text, or what VoiceOver says for the
    /// close button. The caller takes the notice away when `onAction` reports a dismissal.
    public init(
        title: String,
        body: String? = nil,
        tone: Tone = .info,
        glyph: DSGlyph? = nil,
        action: Action = .none,
        actionLabel: String = "",
        onAction: @escaping () -> Void = {}
    ) {
        self.title = title
        message = body
        self.tone = tone
        self.glyph = glyph ?? tone.glyph
        self.action = action
        self.actionLabel = actionLabel
        self.onAction = onAction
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
            if accent == .icon { icon }
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                texts
                if action == .link {
                    DSMessageLink(label: actionLabel, action: onAction).padding(.top, theme.space.xs)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if action == .dismiss {
                DSMessageDismiss(label: actionLabel, color: fill.content, action: onAction)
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
            Text(title).dsTextStyle(theme.type.bodyStrong)
            if let message { Text(message).dsTextStyle(theme.type.caption).foregroundStyle(theme.colors.text) }
        }
        .accessibilityElement(children: .combine)
    }

    /// Centred on the first line of the title at every text size.
    private var icon: some View {
        Text(verbatim: " ")
            .dsTextStyle(theme.type.bodyStrong)
            .hidden()
            .frame(width: theme.size.iconMd)
            .overlay {
                DSIcon(glyph).environment(\.dsContentColor, theme.text(tone.fillTone))
            }
            .accessibilityHidden(true)
    }
}
