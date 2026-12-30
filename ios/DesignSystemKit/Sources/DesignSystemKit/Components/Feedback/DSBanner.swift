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
        let fill = theme.grounds.fill(word, tone: word == .surface ? .neutral : tone.fillTone, stroke: style.stroke("stroke"))
        HStack(spacing: theme.space.md) {
            DSIcon(glyph).environment(\.dsContentColor, word == .solid ? fill.content : theme.glyph(tone.fillTone, on: fill))
            DSBannerWords(gap: theme.space.md, lineGap: theme.space.sm) {
                DSWords(message, theme.type.caption)
                DSLongestWord(message, theme.type.caption)
                if action == .button { button(on: word == .solid ? fill.content : nil) }
            }
            if action == .dismiss {
                DSMessageDismiss(label: actionLabel, color: fill.content, action: onAction)
                    // The button's own room reaches into the message's padding, so the message keeps its height.
                    .padding(.vertical, -theme.space.sm)
                    .padding(.trailing, -theme.space.sm)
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

/// The message, the width of its longest word, and a Button. The Button goes below the message, at its start, when the
/// message would get narrower than that word, or than the least width of words beside a Button.
struct DSBannerWords: Layout {
    let gap, lineGap: CGFloat
    var least = DSRowTextAndControl.words
    /// For a Snackbar, which is as wide as its words: a message shorter than `least` needs no more than it has.
    var hugs = false
    /// How far the Button reaches past the words' own edges, so that its label stands on them.
    var reach: CGFloat = 0

    private struct Plan {
        var text, button: CGRect
        var size: CGSize
    }

    private func plan(_ subviews: Subviews, width: CGFloat?) -> Plan {
        let line = subviews[0].sizeThatFits(.unspecified).width, natural = subviews.count > 2 ? subviews[2].sizeThatFits(.unspecified) : nil
        let width = width.flatMap { $0.isFinite ? $0 : nil } ?? line + (natural.map { gap + $0.width - reach } ?? 0)
        func text(_ room: CGFloat) -> CGSize {
            let size = subviews[0].sizeThatFits(ProposedViewSize(width: room, height: nil))
            return CGSize(width: hugs ? min(room, size.width) : room, height: size.height)
        }
        guard var button = natural else {
            let text = text(width)
            return Plan(text: CGRect(origin: .zero, size: text), button: .zero, size: text)
        }
        let room = width - gap - button.width + reach
        if room >= max(hugs ? min(least, line) : least, subviews[1].sizeThatFits(.unspecified).width) - 0.01 {
            let text = text(room), height = max(text.height, button.height)
            return Plan(
                text: CGRect(origin: CGPoint(x: 0, y: (height - text.height) / 2), size: text),
                button: CGRect(origin: CGPoint(x: text.width + gap, y: (height - button.height) / 2), size: button),
                size: CGSize(width: text.width + gap + button.width - reach, height: height)
            )
        }
        // Only a button wider than the banner has to wrap inside itself.
        if button.width > width + reach { button = subviews[2].sizeThatFits(ProposedViewSize(width: width + reach, height: nil)) }
        let text = text(width)
        return Plan(
            text: CGRect(origin: .zero, size: text), button: CGRect(origin: CGPoint(x: -reach, y: text.height + lineGap), size: button),
            size: CGSize(width: hugs ? max(text.width, button.width - reach) : width, height: text.height + lineGap + button.height)
        )
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        // The Button below the words.
        let least = max(subviews.prefix(2).leastWidth, (subviews.dropFirst(2).first?.leastWidth ?? 0) - reach)
        return plan(subviews, width: proposal.asksForLeast ? least : proposal.width).size
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width)
        for (view, frame) in zip(subviews, [plan.text, .zero, plan.button]) {
            view.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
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
