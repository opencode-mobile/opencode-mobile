import SwiftUI

/// A message across the top of the screen about the whole app or page.
public struct DSBanner: View {
    public typealias Tone = DSMessageTone
    public enum Action: String, CaseIterable, Sendable { case none, button, dismiss }

    private let message: String
    private let tone: Tone
    private let glyph: DSGlyph
    private let action: Action
    private let actionLabel: String
    private let onAction: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var typeSize

    /// `glyph` nil shows the tone's own. `actionLabel` is the button's text, or what VoiceOver says for the
    /// close button. The caller takes the banner away when `onAction` reports a dismissal.
    public init(
        _ message: String,
        tone: Tone = .info,
        glyph: DSGlyph? = nil,
        action: Action = .none,
        actionLabel: String = "",
        onAction: @escaping () -> Void = {}
    ) {
        self.message = message
        self.tone = tone
        self.glyph = glyph ?? tone.glyph
        self.action = action
        self.actionLabel = actionLabel
        self.onAction = onAction
    }

    public var body: some View {
        let style = theme.component("banner")
        let word = style.fill("fill")
        let fill = theme.fill(word, tone: word == .surface ? .neutral : tone.fillTone, stroke: style.stroke("stroke"))
        // The button goes under the message when large text leaves no room beside it.
        let stacks = typeSize.isAccessibilitySize
        let layout = stacks
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: theme.space.sm))
            : AnyLayout(HStackLayout(spacing: theme.space.md))
        layout {
            HStack(spacing: theme.space.md) {
                DSIcon(glyph).environment(\.dsContentColor, word == .solid ? fill.content : theme.text(tone.fillTone))
                Text(message)
                    .dsTextStyle(theme.type.caption)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if action == .dismiss {
                    DSMessageDismiss(label: actionLabel, color: fill.content, action: onAction)
                        // The button's own room reaches into the message's padding, so the message keeps its height.
                        .padding(.vertical, -theme.space.sm)
                        .padding(.trailing, -theme.space.sm)
                }
            }
            if action == .button {
                button(on: word == .solid ? fill.content : nil)
                    .fixedSize(horizontal: !stacks, vertical: false)
            }
        }
        .padding(.vertical, theme.space.sm)
        .padding(.horizontal, theme.space.screen)
        .frame(minHeight: theme.size.touch)
        .dsBox(DSBox(fill.withoutBorder, radius: theme.shape.none))
        .overlay(alignment: .bottom) {
            if let border = fill.border {
                Rectangle().fill(border).frame(height: fill.borderWidth).allowsHitTesting(false).accessibilityHidden(true)
            }
        }
        .accessibilityElement(children: .contain)
        .dsAnnounces(message, when: tone == .danger)
    }

    /// A see-through button on a solid banner takes the banner's content colour.
    @ViewBuilder private func button(on solidContent: Color?) -> some View {
        let style = theme.component("button")
        let fill = theme.fill(style.fill("secondaryFill"), stroke: style.stroke("stroke"))
        if let solidContent, fill.background == nil {
            DSMessageButton(label: actionLabel, fill: fill.recoloured(solidContent), padX: style.space("padX"), action: onAction)
        } else {
            DSButton.onMessage(actionLabel, action: onAction)
        }
    }
}

private extension DSFillStyle {
    var withoutBorder: DSFillStyle {
        var copy = self
        copy.border = nil
        return copy
    }
}
