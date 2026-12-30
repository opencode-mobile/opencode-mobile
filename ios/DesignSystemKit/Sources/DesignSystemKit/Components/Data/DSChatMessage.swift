import SwiftUI

public enum DSChatMessageKind: String, CaseIterable, Sendable { case sent, received, reply }
/// The place of a message among those its sender wrote after each other.
public enum DSChatMessageGroup: String, CaseIterable, Sendable { case single, first, middle, last }
public enum DSChatMessageState: String, CaseIterable, Sendable { case enabled, sending, failed, working }

/// Something to do with a message: a glyph in a row, or a small button with words, such as a quick answer.
public struct DSChatMessageAction {
    let glyph: DSGlyph?
    let label: String
    let isIcon: Bool
    let glyphFill: DSIcon.Fill
    let emphasis: DSButton.Emphasis
    let look: DSIconButtonLook?
    let action: () -> Void

    public init(_ glyph: DSGlyph, glyphFill: DSIcon.Fill = .outline, label: String, look: DSIconButtonLook? = nil, action: @escaping () -> Void) {
        self.glyph = glyph
        self.label = label
        isIcon = true
        self.glyphFill = glyphFill
        emphasis = .tertiary
        self.look = look
        self.action = action
    }

    public init(_ label: String, leadingIcon: DSGlyph? = nil, emphasis: DSButton.Emphasis = .secondary, action: @escaping () -> Void) {
        glyph = leadingIcon
        self.label = label
        isIcon = false
        glyphFill = .outline
        self.emphasis = emphasis
        look = nil
        self.action = action
    }
}

/// One message of a conversation. `sent` and `received` are bubbles as wide as their words, `reply` is a long answer on the
/// ground it stands on. It takes the whole width it is given and puts itself at its side of it.
///
/// The words are `text`, or a `document` that Rendered Markdown draws; a message has one of the two. A Chat Thread finds the
/// `group` by itself, unless it is given. New words are added in place.
public struct DSChatMessage: View {
    public typealias Kind = DSChatMessageKind
    public typealias Group = DSChatMessageGroup

    let kind: DSChatMessageKind
    var group: DSChatMessageGroup?
    let state: DSChatMessageState
    let sender: String?
    let avatar: DSAvatar?
    /// Set by a thread for a message of a group whose first one has an avatar.
    var keepsAvatarRoom = false
    private let text: String?
    private let document: DSRenderedMarkdown?
    private let time: String?
    let status: String?
    private let actions: [DSChatMessageAction]
    private let look: DSChatMessageLook?
    private let label: String?
    private let attachments: AnyView?
    private let content: AnyView?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsSpeaker) private var speaker

    /// - Parameters:
    ///   - status: What is the matter with the message: "Sending", "Not sent", or what is being done while it is `working`.
    ///   - accessibilityLabel: What VoiceOver reads for the message. Without it that is the sender, the words, the time and
    ///     the status.
    ///   - content: A part of the message after its words, such as a Card.
    ///   - attachments: Images, Tags or a List Item each, before the words.
    public init(
        _ kind: DSChatMessageKind = .sent,
        text: String? = nil,
        document: DSRenderedMarkdown? = nil,
        group: DSChatMessageGroup? = nil,
        state: DSChatMessageState = .enabled,
        sender: String? = nil,
        avatar: DSAvatar? = nil,
        time: String? = nil,
        status: String? = nil,
        actions: [DSChatMessageAction] = [],
        look: DSChatMessageLook? = nil,
        accessibilityLabel: String? = nil,
        @ViewBuilder content: () -> some View = { EmptyView() },
        @ViewBuilder attachments: () -> some View = { EmptyView() }
    ) {
        assert(text == nil || document == nil, "Design system: a Chat Message has a text or a document")
        // Only an answer is waited for.
        self.kind = state == .working ? .reply : kind
        self.text = text
        self.document = document
        self.group = group
        self.state = state
        self.sender = sender
        self.avatar = avatar
        self.time = time
        self.status = status
        self.actions = actions
        self.look = look
        label = accessibilityLabel
        self.content = Self.slot(content())
        self.attachments = Self.slot(attachments())
    }

    private static func slot<Slot: View>(_ slot: Slot) -> AnyView? { Slot.self == EmptyView.self ? nil : AnyView(slot) }

    public var body: some View {
        let style = theme.component("chatMessage", look: look)
        DSChatMessageBody(
            message: self, style: style, text: style.text("text"), meta: style.text("metaText"), first: place.isStart && sender != nil ? style.text("metaText") : style.text("text")
        )
        .onAppear { if state == .working { speaker.say([status]) } }
        .onChange(of: state) { old, new in
            // Once when it begins and once when it is there. The words in between are not read out one by one.
            if new == .working { speaker.say([status]) } else if old == .working { speaker.say([spoken]) }
        }
    }

    var place: DSChatMessageGroup { kind == .reply ? .single : group ?? .single }

    /// Whether it is one element for VoiceOver.
    fileprivate var isPlain: Bool { document == nil && content == nil && attachments == nil }

    /// Who, the words, the time and the status.
    var spoken: String {
        label ?? [sender, text ?? document?.document.words, time, status].compactMap(\.self).filter { !$0.isEmpty }.joined(separator: ", ")
    }

    /// What names the group of a message that is read part by part.
    fileprivate var name: String { label ?? sender ?? "" }

    fileprivate var parts: Parts {
        let isLast = place.isEnd || state == .failed
        return Parts(
            sender: place.isStart ? sender : nil, text: text, document: document, attachments: attachments, content: content,
            time: isLast ? time : nil, status: isLast && state != .working ? status : nil, working: state == .working ? status ?? "" : nil,
            avatar: kind != .sent && place.isStart ? avatar : nil, keepsAvatarRoom: kind != .sent && !place.isStart && (keepsAvatarRoom || avatar != nil),
            actions: actions
        )
    }

    fileprivate struct Parts {
        let sender, text: String?
        let document: DSRenderedMarkdown?
        let attachments, content: AnyView?
        let time, status, working: String?
        let avatar: DSAvatar?
        let keepsAvatarRoom: Bool
        let actions: [DSChatMessageAction]

        var hasWords: Bool { sender != nil || text != nil || document != nil || attachments != nil || content != nil || working != nil }
    }
}

/// Tells a screen reader what has come.
struct DSSpeaker {
    var post: @MainActor (AttributedString) -> Void

    static let system = DSSpeaker { AccessibilityNotification.Announcement($0).post() }
    /// For a message in a thread, which speaks for all of them.
    static let silent = DSSpeaker { _ in }

    /// Politely: VoiceOver finishes what it is saying first. All that comes at the same time is one announcement, since the system
    /// may drop one for the next.
    @MainActor func say(_ words: [String?]) {
        let words = words.compactMap(\.self).filter { !$0.isEmpty }
        guard !words.isEmpty else { return }
        var announcement = AttributedString(words.joined(separator: "\n"))
        announcement.accessibilitySpeechAnnouncementPriority = .low
        post(announcement)
    }
}

extension EnvironmentValues {
    @Entry var dsSpeaker = DSSpeaker.system
}

extension DSChatMessageGroup {
    var isStart: Bool { self == .single || self == .first }
    var isEnd: Bool { self == .single || self == .last }
}

private struct DSChatMessageBody: View {
    let message: DSChatMessage
    let style: DSComponentStyle
    let text, meta: DSTextStyle
    /// The height of a line of words, and of the first line in the message.
    @ScaledMetric private var line: CGFloat
    @ScaledMetric private var firstLine: CGFloat
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var textSize
    @Environment(\.layoutDirection) private var layoutDirection

    init(message: DSChatMessage, style: DSComponentStyle, text: DSTextStyle, meta: DSTextStyle, first: DSTextStyle) {
        self.message = message
        self.style = style
        self.text = text
        self.meta = meta
        _line = ScaledMetric(wrappedValue: text.lineHeight, relativeTo: text.reference)
        _firstLine = ScaledMetric(wrappedValue: first.lineHeight, relativeTo: first.reference)
    }

    private var isBubble: Bool { message.kind != .reply }
    private var isSent: Bool { message.kind == .sent }

    var body: some View {
        let parts = message.parts, space = theme.space
        let padX = isBubble ? style.space("padX") : 0, padY = isBubble ? style.space("padY") : 0
        DSChatMessageLayout(
            isAtEnd: isSent, share: isBubble ? (textSize.dsShowsAllWords ? 0.85 : 0.8) : 1, most: isBubble ? theme.size.touch * 12 : .infinity,
            gap: space.sm, underGap: space.xs, pad: padX, firstLine: padY + firstLine / 2
        ) {
            if parts.hasWords { words(parts, padX: padX, padY: padY).layoutValue(key: DSChatPart.self, value: .words) }
            if parts.time != nil || parts.status != nil { underLine(parts).layoutValue(key: DSChatPart.self, value: .line) }
            ForEach([true, false], id: \.self) { areIcons in
                let actions = parts.actions.filter { $0.isIcon == areIcons }
                if !actions.isEmpty { row(actions).layoutValue(key: DSChatPart.self, value: areIcons ? .glyphs : .buttons) }
            }
            if let avatar = parts.avatar {
                avatar.accessibilityHidden(true).layoutValue(key: DSChatPart.self, value: .avatar)
            } else if parts.keepsAvatarRoom {
                Color.clear.frame(width: theme.size.controlSm, height: 0).layoutValue(key: DSChatPart.self, value: .room)
            }
            if parts.avatar != nil || parts.keepsAvatarRoom {
                DSLongestWord([(parts.text ?? parts.document?.document.words ?? "", text), (parts.working ?? "", meta)])
                    .layoutValue(key: DSChatPart.self, value: .longestWord)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(message.isPlain ? "" : message.name)
    }

    // MARK: Words

    @ViewBuilder private func words(_ parts: DSChatMessage.Parts, padX: CGFloat, padY: CGFloat) -> some View {
        let isWide = parts.document?.document.isWide ?? false
        // The words follow their own language, all the rest follows the app.
        let direction = parts.text.flatMap { LayoutDirection(firstLetterOf: $0) } ?? parts.document?.document.ownDirection ?? layoutDirection
        let column = DSChatColumn(gap: theme.space.sm, fills: isWide || !isBubble) {
            if let sender = parts.sender { DSChatMuted(sender, style: meta) }
            if let attachments = parts.attachments { attachments }
            if let text = parts.text {
                DSWords(direction.leading(text), self.text).multilineTextAlignment(.leading).textSelection(.enabled)
                    .environment(\.layoutDirection, direction).layoutValue(key: DSChatColumn.StartsAtEnd.self, value: direction != layoutDirection)
            }
            if let document = parts.document {
                hugging(document, direction).dsMarkdownText(style.option("text"))
                    .layoutValue(key: DSChatColumn.StartsAtEnd.self, value: direction != layoutDirection)
            }
            if let content = parts.content { DSChatFreeSlot { content } }
            if let working = parts.working { DSChatWorking(words: working, style: meta) }
        }
        // Words that stream in take their place at once.
        .transaction { $0.animation = nil }
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: isWide || !isBubble ? .infinity : nil, alignment: .leading)
        Group {
            if isBubble {
                column
                    .modifier(DSChatInk(fill: isSent ? style.option("sentFill") : ""))
                    .padding(.horizontal, padX).padding(.vertical, padY)
                    .dsBox(box(padY: padY))
            } else {
                column
            }
        }
        .modifier(DSChatSpoken(label: message.isPlain ? message.spoken : nil))
    }

    private func hugging(_ document: DSRenderedMarkdown, _ direction: LayoutDirection) -> DSRenderedMarkdown {
        var document = document
        document.document = DSMarkdownDocument(document.document.blocks, direction: direction == .rightToLeft ? .rtl : .ltr)
        document.hugs = isBubble && !document.document.isWide
        return document
    }

    private func box(padY: CGFloat) -> DSBox {
        let word = style.option(isSent ? "sentFill" : "receivedFill"), stroke = style.stroke("stroke"), grounds = theme.grounds
        let fill = switch word {
        case "accent": grounds.fill(.solid, tone: .accent, stroke: stroke)
        case "primary": grounds.fill(.solid, tone: .primary, stroke: stroke)
        default: grounds.fill(DSFill(rawValue: word) ?? .sunken, stroke: stroke)
        }
        var box = DSBox(fill, radius: style.radius("radius"))
        box.corners = DSChatCorners.radii(
            group: message.place, isAtEnd: isSent, radius: style.radius("radius"), joined: style.radius("joinedRadius"),
            tail: style.option("tail") == "corner" ? theme.shape.xs : nil, most: (line + 2 * padY) / 2
        )
        return box
    }

    // MARK: Under the words

    private func underLine(_ parts: DSChatMessage.Parts) -> some View {
        let failed = message.state == .failed, danger = theme.content(.dangerText, .word)
        return DSFlow(gap: theme.space.sm, alignsToEnd: isSent) {
            if let time = parts.time { DSChatMuted(time, style: meta) }
            if failed || parts.status != nil {
                HStack(spacing: theme.space.xs) {
                    if failed { DSIcon(.error, size: .small).environment(\.dsContentColor, danger).accessibilityHidden(true) }
                    if let status = parts.status {
                        DSWords(status, meta).foregroundStyle(failed ? danger : theme.colors.textMuted).multilineTextAlignment(.leading)
                    }
                }
            }
        }
        .accessibilityHidden(message.isPlain)
    }

    private func row(_ actions: [DSChatMessageAction]) -> some View {
        DSChatActions(gap: actions.first?.isIcon == true ? 0 : theme.space.sm, isAtEnd: isSent) {
            ForEach(actions.indices, id: \.self) { index in
                let action = actions[index]
                if let glyph = action.glyph, action.isIcon {
                    DSIconButton(glyph, glyphFill: action.glyphFill, accessibilityLabel: action.label, emphasis: .tertiary, size: .compact, look: action.look, action: action.action)
                } else {
                    DSButton(action.label, emphasis: action.emphasis, size: .compact, leadingIcon: action.glyph, action: action.action)
                }
            }
        }
    }
}

/// The parts of a message under each other, as wide as the widest of them. Words in a language that reads the other way start at
/// the other side.
private struct DSChatColumn: Layout {
    enum StartsAtEnd: LayoutValueKey { static let defaultValue = false }

    let gap: CGFloat
    let fills: Bool

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let sizes = subviews.map { $0.sizeThatFits(ProposedViewSize(width: proposal.width, height: nil)) }
        let room = fills ? proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? 0 : 0
        return CGSize(width: max(sizes.map(\.width).max() ?? 0, room), height: sizes.map(\.height).reduce(0, +) + gap * CGFloat(max(0, sizes.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var y = bounds.minY
        for subview in subviews {
            let room = ProposedViewSize(width: bounds.width, height: nil), size = subview.sizeThatFits(room)
            subview.place(at: CGPoint(x: subview[StartsAtEnd.self] ? bounds.maxX - size.width : bounds.minX, y: y), proposal: room)
            y += size.height + gap
        }
    }
}

/// The corners of a bubble. Those at the sender's side that face another bubble of its group are `joined`.
enum DSChatCorners {
    static func radii(
        group: DSChatMessageGroup, isAtEnd: Bool, radius: CGFloat, joined: CGFloat, tail: CGFloat?, most: CGFloat
    ) -> RectangleCornerRadii {
        let round = min(radius, most)
        let top = group.isStart ? round : min(joined, most)
        let bottom = group.isEnd ? tail.map { min($0, most) } ?? round : min(joined, most)
        return RectangleCornerRadii(
            topLeading: isAtEnd ? round : top, bottomLeading: isAtEnd ? round : bottom,
            bottomTrailing: isAtEnd ? bottom : round, topTrailing: isAtEnd ? top : round
        )
    }
}

/// Everything inside a coloured bubble is in the colour that belongs to it.
private struct DSChatInk: ViewModifier {
    let fill: String
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        let colors = theme.offGlass.colors
        let ink: Color? = switch fill {
        case "soft": colors.onAccentSoft
        case "accent": colors.onAccent
        case "primary": colors.onPrimary
        default: nil
        }
        content.environment(\.dsTheme, ink.map(theme.inked) ?? theme)
    }
}

/// What the caller puts after the words brings a ground of its own, such as a Card, so it has the colours of the page.
private struct DSChatFreeSlot<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View { content.environment(\.dsTheme, theme.offInk) }
}

private struct DSChatMuted: View {
    let words: String
    let style: DSTextStyle
    @Environment(\.dsTheme) private var theme

    init(_ words: String, style: DSTextStyle) {
        self.words = words
        self.style = style
    }

    var body: some View { DSWords(words, style).foregroundStyle(theme.colors.textMuted).multilineTextAlignment(.leading) }
}

/// A small Spinner on the first line of what is being done.
private struct DSChatWorking: View {
    let words: String
    let style: DSTextStyle
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: theme.space.sm) {
            // In the middle of the line, also when that is taller.
            Text(verbatim: " ").dsTextStyle(style).hidden().frame(width: theme.size.iconSm).overlay { DSSpinner(size: .small) }
            if !words.isEmpty { DSChatMuted(words, style: style) }
        }
    }
}

/// One element with `label`, or its parts one by one without.
private struct DSChatSpoken: ViewModifier {
    let label: String?

    func body(content: Content) -> some View {
        if let label { content.accessibilityElement(children: .ignore).accessibilityLabel(label).accessibilityAddTraits(.isStaticText) } else { content }
    }
}

private extension DSRenderedMarkdown {
    /// In the text role of the message.
    func dsMarkdownText(_ role: String) -> some View { modifier(DSMarkdownRole(role: role)) }
}

private struct DSMarkdownRole: ViewModifier {
    let role: String
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.environment(\.dsTheme, theme.overriding("renderedMarkdown", ["text": role])) }
}

// MARK: Layout

private enum DSChatPart: LayoutValueKey {
    static let defaultValue: Role = .words
    enum Role { case words, line, glyphs, buttons, avatar, room, longestWord }
}

/// The parts of a message under each other at its side, and the avatar before them.
private struct DSChatMessageLayout: Layout {
    let isAtEnd: Bool
    /// How much of the width the words may take, and how many units at most.
    let share, most: CGFloat
    let gap, underGap, pad: CGFloat
    /// From the top of the words to the middle of their first line.
    let firstLine: CGFloat

    private struct Place {
        let index: Int
        let origin: CGPoint
        let width: CGFloat
    }

    private func arrange(_ width: CGFloat, _ subviews: Subviews) -> (places: [Place], height: CGFloat) {
        func index(_ role: DSChatPart.Role) -> Int? { subviews.firstIndex { $0[DSChatPart.self] == role } }
        func size(_ index: Int, _ width: CGFloat) -> CGSize { subviews[index].sizeThatFits(ProposedViewSize(width: width, height: nil)) }
        var places: [Place] = [], y: CGFloat = 0
        let avatar = index(.avatar), side = (avatar ?? index(.room)).map { subviews[$0].sizeThatFits(.unspecified) }
        let word = index(.longestWord).map { subviews[$0].sizeThatFits(.unspecified).width + 2 * pad } ?? 0
        func room(_ indent: CGFloat) -> CGFloat { max(0, min(width - indent, width * share, most)) }
        var indent = side.map { $0.width + gap } ?? 0
        if word > room(indent) { indent = 0 }
        if let avatar, let side {
            if indent == 0 {
                places.append(Place(index: avatar, origin: .zero, width: side.width))
                y = side.height + gap
            } else {
                let top = firstLine - side.height / 2
                places.append(Place(index: avatar, origin: CGPoint(x: 0, y: max(0, top)), width: side.width))
                y = max(0, -top)
            }
        }
        var last: DSChatPart.Role?
        for role in [DSChatPart.Role.words, .line, .glyphs, .buttons] {
            guard let index = index(role) else { continue }
            if let last { y += last == .words && role == .line ? underGap : gap }
            // The line and the glyphs stand on the edge of the words, buttons with a label on the edge of the bubble.
            let inset = role == .line || role == .glyphs ? pad : 0
            let room = role == .words ? room(indent) : max(0, width - indent - 2 * inset), size = size(index, room)
            places.append(Place(index: index, origin: CGPoint(x: isAtEnd ? width - size.width - inset : indent + inset, y: y), width: role == .words ? room : size.width))
            y += size.height
            last = role
        }
        let foot = avatar.flatMap { avatar in places.first { $0.index == avatar } }.map { $0.origin.y + (side?.height ?? 0) } ?? 0
        return (places, max(y, foot))
    }

    private func width(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGFloat {
        if proposal.asksForLeast { return subviews.map { $0.leastWidth / ($0[DSChatPart.self] == .words ? share : 1) }.max() ?? 0 }
        if let width = proposal.width, width.isFinite { return width }
        return subviews.map { $0.sizeThatFits(.unspecified).width }.max().map { $0 / share } ?? 0
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = width(proposal, subviews)
        return CGSize(width: width, height: arrange(width, subviews).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for place in arrange(bounds.width, subviews).places {
            subviews[place.index].place(
                at: CGPoint(x: bounds.minX + place.origin.x, y: bounds.minY + place.origin.y), proposal: ProposedViewSize(width: place.width, height: nil)
            )
        }
    }
}

/// Buttons in lines at one side. The glyph of an icon button there, not its shape, stands on the edge.
private struct DSChatActions: Layout {
    let gap: CGFloat
    let isAtEnd: Bool

    private func arrange(_ width: CGFloat, _ subviews: Subviews) -> (lines: [DSFlow.Line], sizes: [CGSize]) {
        let sizes = subviews.map { subview in
            let natural = subview.sizeThatFits(.unspecified)
            return natural.width <= width ? natural : subview.sizeThatFits(ProposedViewSize(width: width, height: nil))
        }
        return (DSFlow.lines(sizes, width: width, gap: gap), sizes)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let lines = arrange(proposal.width ?? .infinity, subviews).lines
        return CGSize(width: lines.map(\.size.width).max() ?? 0, height: lines.map(\.size.height).reduce(0, +) + gap * CGFloat(max(0, lines.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let (lines, sizes) = arrange(bounds.width, subviews)
        var y = bounds.minY
        for line in lines {
            let edge = subviews[isAtEnd ? line.items.upperBound - 1 : line.items.lowerBound][DSGlyphInset.self]
            var x = isAtEnd ? bounds.maxX - line.size.width + edge : bounds.minX - edge
            for index in line.items {
                subviews[index].place(at: CGPoint(x: x, y: y + (line.size.height - sizes[index].height) / 2), proposal: ProposedViewSize(sizes[index]))
                x += sizes[index].width + gap
            }
            y += line.size.height + gap
        }
    }
}
