import SwiftUI

/// A message inside the page about the content near it.
public struct DSInlineNotice: View {
    public typealias Tone = DSMessageTone
    public enum Action: String, CaseIterable, Sendable { case none, link, button, dismiss }

    /// `solid` fills the notice with the tone's own colour, for the one message a page must not hide. `plain` is the words alone.
    public enum Emphasis: String, CaseIterable, Sendable { case soft, solid, plain }

    /// `iconUnlessNeutral` leaves an ordinary notice as words alone, unless the caller passes a glyph.
    private enum Accent: String, CaseIterable { case icon, iconUnlessNeutral, bar, none }

    fileprivate enum ActionOverflow: String, CaseIterable { case under, squeeze, halves }

    private let title: String?
    private let message: String?
    let tone: Tone
    private let emphasis: Emphasis
    private let glyph: DSGlyph
    private let hasOwnGlyph: Bool
    private let media: DSImageSource?
    private let action: Action
    private let actionLabel: String
    private let actionContent: AnyView?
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
    ///   - actionContent: One control of the caller's own in place of the link or button.
    ///   - isDismissible: Adds a close button beside whatever `action` is, with `dismissLabel` and `onDismiss`.
    public init<ActionContent: View>(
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
        onDismiss: @escaping () -> Void = {},
        @ViewBuilder actionContent: () -> ActionContent = { EmptyView() }
    ) {
        self.actionContent = ActionContent.self == EmptyView.self ? nil : AnyView(actionContent())
        self.title = title
        message = body
        self.tone = tone
        self.emphasis = emphasis
        self.glyph = glyph ?? tone.glyph
        hasOwnGlyph = glyph != nil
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
        let isPlain = emphasis == .plain, actionIsBeside = style.option("actionPlace") == "end" && hasAction
        let barWidth = accent == .bar && !isPlain ? theme.stroke.thick * 2 + border : 0
        let hasCircle = theme.component("iconButton").fill("secondaryFill") == .tonal
        let overflow = style.option("actionOverflow", as: ActionOverflow.self)
        DSNoticeLayout(
            overflow: overflow, space: theme.space, bar: barWidth, padX: isPlain ? 0 : style.space("padX"), padY: isPlain ? 0 : theme.space.md,
            closeInset: isPlain ? .zero : hasCircle ? CGSize(width: theme.space.sm, height: theme.space.sm)
                : CGSize(width: theme.space.lg - theme.space.sm, height: theme.space.md - theme.space.sm)
        ) {
            Group {
                if let media { picture(media) } else if accent == .icon || accent == .iconUnlessNeutral && (tone != .neutral || hasOwnGlyph) { icon(mark) }
            }
            .layoutValue(key: DSNoticePart.self, value: .mark)
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                texts(on: bodyColor(style, fill))
                if !actionIsBeside { control(fill) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .layoutValue(key: DSNoticePart.self, value: .text)
            if actionIsBeside {
                control(fill, isBeside: true).layoutPriority(overflow == .squeeze ? 1 : 0).layoutValue(key: DSNoticePart.self, value: .action)
            }
            longestWord(hasAction: !actionIsBeside).layoutValue(key: DSNoticePart.self, value: .word)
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
        .dsBox(box(style, fill, radius: radius))
        // The usual ring can match a solid fill.
        .environment(\.dsTheme, isSolid ? theme.overriding("focusRing", ["color": contentRole.rawValue]) : theme)
        .accessibilityElement(children: .contain)
        .dsAnnounces(spokenText, when: tone == .danger && stackFocus == nil && style.option("announce") == "auto")
    }

    var spokenText: String { [title, message].compactMap(\.self).joined(separator: ". ") }

    /// How strong the circle of the close button is on a solid notice.
    private static let circleOnSolid = 0.12

    private var hasAction: Bool { actionContent != nil || action == .link || action == .button }

    private func bodyColor(_ style: DSComponentStyle, _ fill: DSFillStyle) -> Color {
        guard !isSolid, style.option("bodyColor") == "tone" else { return isSolid ? fill.content : theme.colors.text }
        return tone == .neutral ? theme.content(.textMuted, .word) : fill.content
    }

    private var isSolid: Bool { emphasis == .solid }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        if isSolid { return theme.fill(tone == .neutral ? .inverse : .solid, tone: tone.fillTone) }
        let stroke = style.stroke("stroke"), word = style.fill("fill"), isTint = style.option("fill") == "tint"
        let fill = isTint ? theme.grounds.component("inlineNotice").tinted(tone.fillTone, stroke: stroke)
            : theme.grounds.fill(word, tone: word == .surface ? .neutral : tone.fillTone, stroke: stroke)
        return emphasis == .plain ? .plain(fill.content) : fill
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

    /// Beside the words it has no room of its own above it.
    @ViewBuilder private func control(_ fill: DSFillStyle, isBeside: Bool = false) -> some View {
        if let actionContent { actionContent.padding(.top, isBeside ? 0 : theme.space.xs) } else { ownControl(fill, isBeside: isBeside) }
    }

    @ViewBuilder private func ownControl(_ fill: DSFillStyle, isBeside: Bool) -> some View {
        switch action {
        case .link: link(isSolid ? fill.content : nil).padding(.top, isBeside ? 0 : theme.space.xs)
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
            .padding(.top, isBeside ? 0 : theme.space.sm - theme.space.xxs)
        case .none, .dismiss: EmptyView()
        }
    }

    /// A tint lies over `bg`, or lets through what the notice stands on.
    private func box(_ style: DSComponentStyle, _ fill: DSFillStyle, radius: CGFloat) -> DSBox {
        var box = DSBox(fill, radius: radius)
        if style.option("fill") == "tint", style.option("ground") == "opaque" { box.ground = theme.offGlass.grounds.colors.bg }
        return box
    }

    private func link(_ tint: Color?) -> DSLink {
        var link = DSLink(actionLabel, action: onAction)
        link.tint = tint
        return link
    }

    /// The room the title, the body and the action need so that none of their words breaks. It only measures.
    private func longestWord(hasAction: Bool) -> some View {
        let words = hasAction && actionContent == nil && (action == .link || action == .button) ? actionLabel.dsWholeParts : []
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
    enum Part { case mark, text, action, word, close }
    static let defaultValue = Part.text
}

/// The icon or picture beside the text, and the close button in the corner. The icon goes above the text when
/// the longest word would not fit beside it.
private struct DSNoticeLayout: Layout {
    let overflow: DSInlineNotice.ActionOverflow
    let space: DSScale<DSSpaceStep, CGFloat>
    let bar: CGFloat
    /// At the two sides, and above and below.
    let padX, padY: CGFloat
    /// From the top and end edges to the close button.
    let closeInset: CGSize

    private struct Plan {
        var mark, text, action, close: CGRect?
        /// The words and the action in one row, where the action never goes under them.
        var row: CGRect?
        /// Where the row came out wider than its room. Nil is the width that was asked for.
        var width: CGFloat?
        /// The height the row was offered.
        var rowLimit: CGFloat?
        var height: CGFloat
    }

    /// `limit` is the height it was offered. Where the action never goes under the words, they are cut to it, as in the system's row.
    private func plan(_ subviews: Subviews, width: CGFloat, limit: CGFloat?) -> Plan {
        func part(_ part: DSNoticePart.Part) -> LayoutSubview? { subviews.first { $0[DSNoticePart.self] == part } }
        let mark = part(.mark)?.sizeThatFits(.unspecified), close = part(.close)?.sizeThatFits(.unspecified)
        let start = bar + padX
        let edge = close.map { $0.width + closeInset.width + space.md } ?? padX
        let word = part(.word)?.sizeThatFits(.unspecified).width ?? 0
        let beside = mark.map { $0.width + space.md } ?? 0
        // `squeeze` offers the action the whole line and `halves` half of it, as the system's row does. Else it goes under the words where
        // the longest one would not fit beside it.
        let line = max(0, width - start - edge - beside - space.md)
        let offered: CGFloat? = switch overflow {
        case .under: nil
        case .squeeze: line
        case .halves: line / 2
        }
        let action = part(.action)?.sizeThatFits(ProposedViewSize(width: offered, height: nil))
        let isUnder = overflow == .under && action.map { word > width - start - edge - beside - $0.width - space.md + 0.5 } ?? false
        let end = edge + (isUnder ? 0 : action.map { $0.width + space.md } ?? 0)
        let isAbove = mark != nil && word > width - start - end - beside + 0.5
        let x = start + (isAbove ? 0 : beside)
        let y = padY + (isAbove ? (mark?.height ?? 0) + space.sm : 0)
        let room = max(0, width - x - end)
        let tallest = overflow == .under ? nil : limit.map { max(0, $0 - y - padY) }
        let text = part(.text)?.sizeThatFits(ProposedViewSize(width: room, height: tallest)).height ?? 0
        if overflow != .under, action != nil, let pair = pair(subviews) {
            let size = pair.size(width - x - edge, tallest)
            let inner = max(y - padY + size.height, mark?.height ?? 0)
            let own = max(text, mark?.height ?? 0)
            return Plan(
                mark: mark.map { CGRect(origin: CGPoint(x: start, y: padY + (isAbove ? 0 : max(0, inner - own) / 2)), size: $0) },
                close: close.map { CGRect(origin: CGPoint(x: width - closeInset.width - $0.width, y: closeInset.height), size: $0) },
                row: CGRect(origin: CGPoint(x: x, y: isAbove ? y : padY + (inner - size.height) / 2), size: size), width: x + size.width + edge,
                rowLimit: tallest, height: max(inner + padY * 2, close.map { $0.height + space.sm * 2 } ?? 0)
            )
        }
        let under = isUnder ? action.map { $0.height + space.sm } ?? 0 : 0
        // Beside a taller action the mark and the words stand in the middle too.
        let own = max(y + text + under, padY + (mark?.height ?? 0)) - padY, inner = max(own, isUnder ? 0 : action?.height ?? 0), down = (inner - own) / 2
        var height = inner + padY * 2
        if let close { height = max(height, close.height + space.sm * 2) }
        return Plan(
            mark: mark.map { CGRect(origin: CGPoint(x: start, y: padY + down), size: $0) },
            text: CGRect(x: x, y: y + down, width: room, height: text),
            action: action.map { size in
                isUnder ? CGRect(origin: CGPoint(x: x, y: y + text + space.sm), size: CGSize(width: min(size.width, room), height: size.height))
                    : CGRect(origin: CGPoint(x: width - edge - size.width, y: padY + (inner - size.height) / 2), size: size)
            },
            close: close.map { CGRect(origin: CGPoint(x: width - closeInset.width - $0.width, y: closeInset.height), size: $0) },
            height: height
        )
    }

    /// The system's own row shares the room and rounds to pixels, so a notice stands where an app's own row would.
    private struct Pair {
        let layout: AnyLayout
        let views: Subviews

        /// It rounds its parts to pixels, so it can be a part of a point wider than its room.
        func size(_ width: CGFloat, _ height: CGFloat?) -> CGSize {
            var cache = layout.makeCache(subviews: views)
            return layout.sizeThatFits(proposal: ProposedViewSize(width: max(0, width), height: height), subviews: views, cache: &cache)
        }

        func place(in frame: CGRect, room: CGFloat, height: CGFloat?) {
            var cache = layout.makeCache(subviews: views)
            layout.placeSubviews(in: frame, proposal: ProposedViewSize(width: max(0, room), height: height), subviews: views, cache: &cache)
        }
    }

    /// The words and the action, which follow each other.
    private func pair(_ subviews: Subviews) -> Pair? {
        guard let words = subviews.firstIndex(where: { $0[DSNoticePart.self] == .text }), let action = subviews.firstIndex(where: { $0[DSNoticePart.self] == .action }) else { return nil }
        return Pair(layout: AnyLayout(HStackLayout(alignment: .center, spacing: space.md)), views: subviews[words ... action])
    }

    /// The icon above the text.
    private func least(_ subviews: Subviews) -> CGFloat {
        let close = subviews.first { $0[DSNoticePart.self] == .close }?.sizeThatFits(.unspecified).width
        return bar + padX + subviews.filter { $0[DSNoticePart.self] != .close }.leastWidth + (close.map { $0 + closeInset.width + space.md } ?? padX)
    }

    /// Everything beside each other with the text on one line.
    private func ideal(_ subviews: Subviews) -> CGFloat {
        subviews.reduce(bar + padX * 2) { width, view in
            let own = view.sizeThatFits(.unspecified).width
            return switch view[DSNoticePart.self] {
            case .text: width + own
            case .mark, .action, .close: width + own + space.md
            case .word: width
            }
        }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.asksForLeast ? least(subviews) : proposal.room ?? ideal(subviews)
        let plan = plan(subviews, width: width, limit: proposal.height)
        return CGSize(width: plan.width ?? width, height: plan.height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        // The room it was measured with, which `bounds` can be a part of a point wider than.
        let width = overflow == .under || proposal.asksForLeast ? bounds.width : proposal.room ?? bounds.width
        let plan = plan(subviews, width: width, limit: proposal.height)
        if let row = plan.row { pair(subviews)?.place(in: row.offsetBy(dx: bounds.minX, dy: bounds.minY), room: width - (plan.width ?? width) + row.width, height: plan.rowLimit) }
        for view in subviews {
            let frame: CGRect? = switch view[DSNoticePart.self] {
            case .mark: plan.mark
            case .text: plan.text
            case .word: plan.text ?? plan.row
            case .action: plan.action
            case .close: plan.close
            }
            guard let frame else { continue }
            view.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}
