import SwiftUI

/// A message inside the page about the content near it.
public struct DSInlineNotice: View {
    public typealias Tone = DSMessageTone
    public enum Action: String, CaseIterable, Sendable { case none, link, button, dismiss }

    /// `solid` fills the notice with the tone's own colour, for the one message a page must not hide.
    public enum Emphasis: String, CaseIterable, Sendable { case soft, solid }

    private enum Accent: String, CaseIterable { case icon, bar, none }

    private let title: String?
    private let message: String?
    let tone: Tone
    private let emphasis: Emphasis
    private let glyph: DSGlyph
    private let media: DSImageSource?
    private let action: Action
    private let actionLabel: String
    private let isDismissible: Bool
    private let dismissLabel: String
    let onAction: () -> Void
    var onDismiss: () -> Void
    /// Set by a Status Stack, which announces its notices itself and moves VoiceOver to the close button of the next one.
    var stackFocus: AccessibilityFocusState<Bool>.Binding?
    #if os(iOS)
        /// The place of the close button, for a Status Stack that gives it keyboard focus.
        var close: DSFocusAnchor.Box?
    #endif
    @DSIconScale private var iconScale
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
        emphasis: Emphasis = .soft,
        glyph: DSGlyph? = nil,
        media: DSImageSource? = nil,
        action: Action = .none,
        actionLabel: String = "",
        isDismissible: Bool = false,
        dismissLabel: String = "",
        onAction: @escaping () -> Void = {},
        onDismiss: @escaping () -> Void = {}
    ) {
        self.title = title
        message = body
        self.tone = tone
        self.emphasis = emphasis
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
        let fill = fill(style)
        let radius = style.radius("radius")
        let accent = style.option("accent", as: Accent.self)
        let mark = isSolid ? fill.content : theme.glyph(tone.fillTone, on: fill)
        // The border covers the bar's outer edge, so the bar starts inside it.
        let border = fill.border == nil ? 0 : fill.borderWidth
        let barWidth = accent == .bar ? theme.stroke.thick * 2 + border : 0
        let hasCircle = theme.component("iconButton").fill("secondaryFill") == .tonal
        DSNoticeLayout(
            space: theme.space, bar: barWidth,
            closeInset: hasCircle ? CGSize(width: theme.space.sm, height: theme.space.sm)
                : CGSize(width: theme.space.lg - theme.space.sm, height: theme.space.md - theme.space.sm)
        ) {
            Group {
                if let media { picture(media) } else if accent == .icon { icon(mark) }
            }
            .layoutValue(key: DSNoticePart.self, value: .mark)
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                texts(on: isSolid ? fill.content : theme.colors.text)
                control(fill)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .layoutValue(key: DSNoticePart.self, value: .text)
            longestWord.layoutValue(key: DSNoticePart.self, value: .word)
            if isDismissible {
                DSMessageDismiss(
                    label: dismissLabel, color: hasCircle && !isSolid ? theme.colors.text : fill.content,
                    circle: !hasCircle ? nil : isSolid ? DSFillStyle(background: fill.content.opacity(Self.circleOnSolid), content: fill.content, border: nil, borderWidth: 0) : theme.fill(.tonal, stroke: theme.component("iconButton").stroke("stroke")),
                    action: onDismiss
                )
                .modifier(DSStackFocus(focus: stackFocus))
                #if os(iOS)
                    .background { if let close { DSFocusAnchor(box: close).accessibilityHidden(true) } }
                #endif
                .layoutValue(key: DSNoticePart.self, value: .close)
            }
        }
        .background(alignment: .leading) {
            Color.clear
                .overlay(alignment: .leading) { Rectangle().fill(isSolid ? fill.content : theme.marks[tone.fillTone.paintRole]).frame(width: barWidth) }
                .clipShape(dsShape(radius))
                .accessibilityHidden(true)
        }
        .dsBox(DSBox(fill, radius: radius))
        // The usual ring can match a solid fill.
        .environment(\.dsTheme, isSolid ? theme.overriding("focusRing", ["color": contentRole.rawValue]) : theme)
        .accessibilityElement(children: .contain)
        .dsAnnounces(spokenText, when: tone == .danger && stackFocus == nil)
    }

    var spokenText: String { [title, message].compactMap(\.self).joined(separator: ". ") }

    /// How strong the circle of the close button is on a solid notice.
    private static let circleOnSolid = 0.12

    private var isSolid: Bool { emphasis == .solid }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        if isSolid { return theme.fill(tone == .neutral ? .inverse : .solid, tone: tone.fillTone) }
        let word = style.fill("fill")
        return theme.grounds.fill(word, tone: word == .surface ? .neutral : tone.fillTone, stroke: style.stroke("stroke"))
    }

    /// What a solid notice draws its content in.
    private var contentRole: DSColorRole {
        switch tone {
        case .info: .onInfo
        case .success: .onSuccess
        case .warning: .onWarning
        case .danger: .onDanger
        case .neutral: .textInverse
        }
    }

    @ViewBuilder private func control(_ fill: DSFillStyle) -> some View {
        switch action {
        case .link: link(isSolid ? fill.content : nil).padding(.top, theme.space.xs)
        case .button:
            Group {
                if isSolid {
                    // Its fill and label change places with the notice's.
                    DSMessageButton(
                        label: actionLabel, fill: DSFillStyle(background: fill.content, content: fill.background ?? .clear, border: nil, borderWidth: 0),
                        padX: theme.component("button").space("padX"), action: onAction
                    )
                } else {
                    DSButton.onMessage(actionLabel, action: onAction)
                }
            }
            .padding(.top, theme.space.sm - theme.space.xxs)
        case .none, .dismiss: EmptyView()
        }
    }

    private func link(_ tint: Color?) -> DSLink {
        var link = DSLink(actionLabel, action: onAction)
        link.tint = tint
        return link
    }

    /// The room the title, the body and the action need so that none of their words breaks. It only measures.
    private var longestWord: some View {
        let words = action == .link || action == .button ? actionLabel.dsWholeParts : []
        let text = theme.component(action == .link ? "link" : "button").text("text")
        return ZStack {
            DSLongestWord([title.map { ($0, theme.type.bodyStrong) }, message.map { ($0, theme.type.caption) }].compactMap(\.self))
            ZStack { ForEach(words, id: \.self) { Text($0).dsTextStyle(text).fixedSize() } }
                .padding(.horizontal, action == .button ? theme.component("button").space("padX") : 0)
        }
        .hidden()
        .accessibilityHidden(true)
    }

    private func texts(on color: Color) -> some View {
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            if let title { DSWords(title, theme.type.bodyStrong) }
            if let message { DSWords(message, theme.type.caption).foregroundStyle(color) }
        }
        .accessibilityElement(children: .combine)
    }

    private func picture(_ source: DSImageSource) -> some View {
        var image = DSImage(source, ratio: .wide)
        image.corners = theme.shape.xs
        return image.frame(width: theme.size.controlLg + theme.space.sm)
    }

    /// Centred on the first line of the text at every text size.
    private func icon(_ color: Color) -> some View {
        Text(verbatim: " ")
            .dsTextStyle(title == nil ? theme.type.caption : theme.type.bodyStrong)
            .hidden()
            .frame(width: theme.size.iconMd * iconScale)
            .overlay {
                DSIcon(glyph).environment(\.dsContentColor, color)
            }
            .accessibilityHidden(true)
    }
}

private struct DSStackFocus: ViewModifier {
    let focus: AccessibilityFocusState<Bool>.Binding?

    func body(content: Content) -> some View {
        if let focus { content.accessibilityFocused(focus) } else { content }
    }
}

private struct DSNoticePart: LayoutValueKey {
    enum Part { case mark, text, word, close }
    static let defaultValue = Part.text
}

/// The icon or picture beside the text, and the close button in the corner. The icon goes above the text when
/// the longest word would not fit beside it.
private struct DSNoticeLayout: Layout {
    let space: DSScale<DSSpaceStep, CGFloat>
    let bar: CGFloat
    /// From the top and end edges to the close button.
    let closeInset: CGSize

    private struct Plan {
        var mark, text, close: CGRect?
        var height: CGFloat
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        func part(_ part: DSNoticePart.Part) -> LayoutSubview? { subviews.first { $0[DSNoticePart.self] == part } }
        let mark = part(.mark)?.sizeThatFits(.unspecified), close = part(.close)?.sizeThatFits(.unspecified)
        let start = bar + space.lg
        let end = close.map { $0.width + closeInset.width + space.md } ?? space.lg
        let word = part(.word)?.sizeThatFits(.unspecified).width ?? 0
        let beside = mark.map { $0.width + space.md } ?? 0
        let isAbove = mark != nil && word > width - start - end - beside + 0.5
        let x = start + (isAbove ? 0 : beside)
        let y = space.md + (isAbove ? (mark?.height ?? 0) + space.sm : 0)
        let room = max(0, width - x - end)
        let text = part(.text)?.sizeThatFits(ProposedViewSize(width: room, height: nil)).height ?? 0
        var height = max(y + text, space.md + (mark?.height ?? 0)) + space.md
        if let close { height = max(height, close.height + space.sm * 2) }
        return Plan(
            mark: mark.map { CGRect(origin: CGPoint(x: start, y: space.md), size: $0) },
            text: CGRect(x: x, y: y, width: room, height: text),
            close: close.map { CGRect(origin: CGPoint(x: width - closeInset.width - $0.width, y: closeInset.height), size: $0) },
            height: height
        )
    }

    /// The icon above the text.
    private func least(_ subviews: Subviews) -> CGFloat {
        let close = subviews.first { $0[DSNoticePart.self] == .close }?.sizeThatFits(.unspecified).width
        return bar + space.lg + subviews.filter { $0[DSNoticePart.self] != .close }.leastWidth + (close.map { $0 + closeInset.width + space.md } ?? space.lg)
    }

    /// Everything beside each other with the text on one line.
    private func ideal(_ subviews: Subviews) -> CGFloat {
        subviews.reduce(bar + space.lg * 2) { width, view in
            let own = view.sizeThatFits(.unspecified).width
            return switch view[DSNoticePart.self] {
            case .text: width + own
            case .mark, .close: width + own + space.md
            case .word: width
            }
        }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.asksForLeast ? least(subviews) : proposal.room ?? ideal(subviews)
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width)
        for view in subviews {
            let frame: CGRect? = switch view[DSNoticePart.self] {
            case .mark: plan.mark
            case .text, .word: plan.text
            case .close: plan.close
            }
            guard let frame else { continue }
            view.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}
