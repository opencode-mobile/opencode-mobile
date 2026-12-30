import SwiftUI

public enum DSChatThreadStart: String, CaseIterable, Sendable { case bottom, top }

/// One line of a Chat Thread: a message, the words of a new day, or something else over the whole width.
public struct DSChatThreadItem: Identifiable {
    enum Content {
        case message(DSChatMessage, at: Date?)
        case date(String)
        case other(AnyView)
    }

    public let id: AnyHashable
    var content: Content

    /// `at` is when it was written. Messages more than five minutes apart are not one group.
    public static func message(_ id: some Hashable, at time: Date? = nil, _ message: DSChatMessage) -> DSChatThreadItem {
        DSChatThreadItem(id: AnyHashable(id), content: .message(message, at: time))
    }

    /// `words` such as "Today".
    public static func date(_ id: some Hashable, _ words: String) -> DSChatThreadItem {
        DSChatThreadItem(id: AnyHashable(id), content: .date(words))
    }

    /// Whether the thread can keep its place by this line. A date stays at the top of its day when earlier messages of that day
    /// come in under it, so what is read would move.
    var holdsPlace: Bool { if case .date = content { false } else { true } }

    public static func content(_ id: some Hashable, @ViewBuilder _ content: () -> some View) -> DSChatThreadItem {
        DSChatThreadItem(id: AnyHashable(id), content: .other(AnyView(content())))
    }

    var message: DSChatMessage? { if case let .message(message, _) = content { message } else { nil } }
}

/// The messages of a conversation, the oldest first, with the days between them.
///
/// `start: .bottom` is a page of its own, such as the content of a Screen Scaffold with `placement: .fill`: it scrolls by
/// itself, opens at its end and stays there while new words come, as long as the person is near the end. `start: .top` leaves
/// the scrolling to the page. The field to write in is not part of it.
public struct DSChatThread: View {
    public typealias Start = DSChatThreadStart
    private enum DateLine: String, CaseIterable { case none, rule, pill }

    private let items: [DSChatThreadItem]
    private let start: DSChatThreadStart
    private let isLoadingEarlier: Bool
    private let earlier: DSOverlayAction?
    private let newLabel: String?
    private let label: String
    @State private var keeper = DSThreadKeeper()
    /// The height of what shows of the thread.
    @State private var room: CGFloat = 0
    @State private var hasNewBelow: Bool
    @State private var news = DSThreadNews()
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsSpeaker) private var speaker
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// - Parameters:
    ///   - isLoadingEarlier: Shows a Spinner at the top, in place of the button of `earlier`.
    ///   - earlier: Asks for older messages. Without it there is nothing before the first one.
    ///   - newLabel: Names the button that goes to the end when something new has come below, such as "New messages". Without
    ///     it there is no button.
    ///   - hasNewBelow: Starts with that button, until the end is reached. For previews.
    public init(
        _ items: [DSChatThreadItem],
        start: DSChatThreadStart = .bottom,
        isLoadingEarlier: Bool = false,
        earlier: DSOverlayAction? = nil,
        newLabel: String? = nil,
        accessibilityLabel: String,
        hasNewBelow: Bool = false
    ) {
        self.items = Self.grouped(items)
        self.start = start
        self.isLoadingEarlier = isLoadingEarlier
        self.earlier = earlier
        self.newLabel = newLabel
        label = accessibilityLabel
        _hasNewBelow = State(initialValue: hasNewBelow)
    }

    public var body: some View {
        Group {
            switch start {
            case .top: column
            case .bottom: page
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
        .onChange(of: items.map(\.id)) { old, new in came(after: old, new) }
        .onChange(of: DSThreadNews.State(items, isLoading: isLoadingEarlier), initial: true) { _, new in
            let told = news.came(new), messages = Dictionary(items.map { ($0.id, $0.message) }) { first, _ in first }
            speaker.say(told.map { id in messages[id]?.flatMap { $0.state == .working ? $0.status : $0.spoken } })
        }
    }

    private var page: some View {
        ScrollView {
            column
                .padding(.vertical, theme.space.md)
                .frame(maxWidth: .infinity, minHeight: room, alignment: .bottom)
                .background { DSThreadAnchor(keeper: keeper).accessibilityHidden(true) }
        }
        .modifier(DSThreadOpensAtEnd())
        .scrollDismissesKeyboard(.interactively)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { room = $0 }
        .overlay(alignment: .bottom) {
            if hasNewBelow, let newLabel {
                DSFloatingActionButton(.arrowDown, labelContent: newLabel, size: .small) {
                    keeper.goToEnd(over: reducesMotion ? 0 : theme.motion.seconds(.standard))
                    hasNewBelow = false
                }
                .dsFocusMark(.cover)
                .padding(.bottom, theme.space.sm)
            }
        }
        .onAppear {
            keeper.reach = theme.size.touch
            keeper.onEnd = { if hasNewBelow { hasNewBelow = false } }
        }
    }

    private var column: some View {
        let style = theme.component("chatThread")
        return DSThreadColumn(places: keeper.places) {
            if isLoadingEarlier || earlier != nil {
                ZStack {
                    if isLoadingEarlier { DSSpinner() } else if let earlier { DSButton(earlier.label, emphasis: .tertiary, size: .compact, action: earlier.action) }
                }
                .frame(maxWidth: .infinity, minHeight: theme.component("button").between("heightCompact") ?? theme.component("button").size("heightCompact"))
            }
            // By their own names: a line that gets another place stays the same view, with the focus and the state in it.
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                line(item, style)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .layoutValue(key: DSThreadRow.self, value: item.holdsPlace ? item.id : nil)
                    .layoutValue(key: DSThreadGap.self, value: joins(index) ? style.space("groupGap") : style.space("gap"))
            }
        }
    }

    @ViewBuilder private func line(_ item: DSChatThreadItem, _ style: DSComponentStyle) -> some View {
        switch item.content {
        case let .message(message, _): message.environment(\.dsSpeaker, .silent)
        case let .date(words): date(words, style)
        case let .other(content): content
        }
    }

    private func date(_ words: String, _ style: DSComponentStyle) -> some View {
        let text = DSWords(words, style.text("dateText")).foregroundStyle(theme.colors.textMuted).multilineTextAlignment(.center)
        return Group {
            switch style.option("dateLine", as: DateLine.self) {
            case .none: text
            case .rule:
                HStack(spacing: theme.space.md) {
                    DSDivider()
                    text.layoutPriority(1)
                    DSDivider()
                }
            case .pill:
                text.padding(.horizontal, theme.space.md).padding(.vertical, theme.space.xs).dsBox(DSBox(theme.fill(.sunken), radius: theme.shape.full))
            }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(words)
        .accessibilityAddTraits(.isHeader)
        .accessibilityHeading(.h2)
    }

    /// Whether a line belongs to the group of the one before it.
    private func joins(_ index: Int) -> Bool {
        guard index > 0, let message = items[index].message, items[index - 1].message != nil else { return false }
        return !message.place.isStart
    }

    private func came(after old: [AnyHashable], _ new: [AnyHashable]) {
        // Older ones above are nothing new.
        guard let last = old.last, let place = new.lastIndex(of: last), place < new.count - 1 else { return }
        if start == .bottom, !keeper.isAtEnd { hasNewBelow = true }
    }

    // MARK: Groups

    /// Messages of one kind and sender after each other, no more than five minutes apart. A `group` that is given stays.
    static func grouped(_ items: [DSChatThreadItem]) -> [DSChatThreadItem] {
        func belong(_ first: DSChatThreadItem, _ second: DSChatThreadItem) -> Bool {
            guard case let .message(one, start) = first.content, case let .message(two, end) = second.content else { return false }
            guard one.kind != .reply, one.kind == two.kind, one.sender == two.sender else { return false }
            guard let start, let end else { return true }
            return end.timeIntervalSince(start) <= 5 * 60
        }
        var items = items, hasAvatar = false
        let joins = items.indices.map { $0 > 0 && belong(items[$0 - 1], items[$0]) }
        for index in items.indices {
            guard case .message(var message, let time) = items[index].content else { continue }
            let isJoined = joins[index], isFollowed = index + 1 < items.count && joins[index + 1]
            message.group = message.group ?? (isJoined ? (isFollowed ? .middle : .last) : (isFollowed ? .first : .single))
            hasAvatar = (isJoined && hasAvatar) || message.avatar != nil
            message.keepsAvatarRoom = hasAvatar
            items[index].content = .message(message, at: time)
        }
        return items
    }
}

// MARK: What is new

/// Which messages a screen reader is told of. Each is followed by its id.
struct DSThreadNews {
    struct State: Equatable {
        struct Line: Equatable {
            let id: AnyHashable
            let isWorking: Bool
        }

        var lines: [Line]
        var isLoading = false

        init(_ items: [DSChatThreadItem], isLoading: Bool) {
            lines = items.compactMap { item in item.message.map { Line(id: item.id, isWorking: $0.state == .working) } }
            self.isLoading = isLoading
        }
    }

    /// Every message that was there whole or was told of, for as long as the conversation lives. None is told again.
    private var done: Set<AnyHashable> = []
    /// Those still at work, also while they are away.
    private var working: Set<AnyHashable> = []
    private var shown: Set<AnyHashable> = []
    /// Whether the messages that come first are those the thread opens with.
    private var isOpening = true

    /// The messages to tell of, in their order: those after the last one known, whoever wrote them, those that begin their work, and those
    /// that have ended it, wherever they stand. What a conversation opens with or was loading is history, and only what is at work in it is told.
    mutating func came(_ state: State) -> [AnyHashable] {
        let ids = Set(state.lines.map(\.id))
        // Nothing is left of what was there: another conversation. An empty thread is still the same one.
        if !shown.isEmpty, !ids.isEmpty, shown.isDisjoint(with: ids) { self = DSThreadNews() }
        let last = state.lines.lastIndex { done.contains($0.id) || working.contains($0.id) } ?? -1
        let told = state.lines.enumerated().filter { index, line in
            if done.contains(line.id) { return false }
            if working.contains(line.id) { return !line.isWorking }
            return line.isWorking || !isOpening && index > last
        }.map(\.element.id)
        for line in state.lines where !done.contains(line.id) {
            if line.isWorking {
                working.insert(line.id)
            } else {
                working.remove(line.id)
                done.insert(line.id)
            }
        }
        shown = ids
        isOpening = done.isEmpty && working.isEmpty && state.isLoading
        return told
    }
}

// MARK: Where the lines are

private struct DSThreadRow: LayoutValueKey { static var defaultValue: AnyHashable? { nil } }
private struct DSThreadGap: LayoutValueKey { static let defaultValue: CGFloat = 0 }

/// Where each line of a thread starts. A layout writes it and the scroll view's keeper reads it, both on the main thread.
final class DSThreadPlaces: @unchecked Sendable {
    var starts: [AnyHashable: CGFloat] = [:]
}

/// Lines under each other. It notes where they are at once, before anything is drawn.
private struct DSThreadColumn: Layout {
    let places: DSThreadPlaces

    func makeCache(subviews _: Subviews) -> [CGFloat: [CGFloat]] { [:] }
    func updateCache(_ cache: inout [CGFloat: [CGFloat]], subviews _: Subviews) { cache = [:] }

    private func heights(_ width: CGFloat, _ subviews: Subviews, _ cache: inout [CGFloat: [CGFloat]]) -> [CGFloat] {
        if let known = cache[width] { return known }
        let heights = subviews.map { $0.sizeThatFits(ProposedViewSize(width: width, height: nil)).height }
        cache[width] = heights
        return heights
    }

    private func width(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGFloat {
        proposal.asksForLeast ? subviews.leastWidth : proposal.room ?? subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout [CGFloat: [CGFloat]]) -> CGSize {
        let width = width(proposal, subviews)
        return CGSize(width: width, height: heights(width, subviews, &cache).reduce(0, +) + subviews.dropFirst().map { $0[DSThreadGap.self] }.reduce(0, +))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache: inout [CGFloat: [CGFloat]]) {
        let heights = heights(bounds.width, subviews, &cache)
        var y: CGFloat = 0, starts: [AnyHashable: CGFloat] = [:]
        for index in subviews.indices {
            if index > 0 { y += subviews[index][DSThreadGap.self] }
            if let id = subviews[index][DSThreadRow.self] { starts[id] = y }
            subviews[index].place(at: CGPoint(x: bounds.minX, y: bounds.minY + y), proposal: ProposedViewSize(width: bounds.width, height: heights[index]))
            y += heights[index]
        }
        places.starts = starts
    }
}

/// What a thread does with its place when it changes: it stays at its end, or the line that is read stays where it is.
struct DSThreadPlace {
    /// The first line that starts below the top of what shows, and how far along the thread it was.
    var reading: (id: AnyHashable, start: CGFloat)?
    var isAtEnd = true

    /// - Parameter end: The offset at which the thread shows its end.
    mutating func moved(to offset: CGFloat, end: CGFloat, reach: CGFloat, starts: [AnyHashable: CGFloat]) {
        isAtEnd = end - offset <= reach
        let below = starts.filter { $0.value >= offset }.min { $0.value < $1.value }
        reading = (below ?? starts.max { $0.value < $1.value }).map { ($0.key, $0.value) }
    }

    /// The offset after a change, from `offset` before it.
    func offset(_ offset: CGFloat, end: CGFloat, starts: [AnyHashable: CGFloat]) -> CGFloat {
        if isAtEnd { return end }
        guard let reading, let now = starts[reading.id] else { return min(offset, end) }
        return min(end, offset + now - reading.start)
    }
}

/// Holds the scroll view of a thread at its end, or where the person has scrolled to.
@MainActor final class DSThreadKeeper {
    let places = DSThreadPlaces()
    var reach: CGFloat = 0
    var onEnd: () -> Void = {}
    private(set) var place = DSThreadPlace()

    var isAtEnd: Bool { place.isAtEnd }

    #if os(iOS)
        private weak var scroll: UIScrollView?
        private var watching: [NSKeyValueObservation] = []
        /// The sizes the place is for: of the thread and of what shows of it.
        private var sizes: [CGSize] = []
        private var offset: CGFloat = 0
        private var isPutting = false

        func watch(_ found: UIScrollView?) {
            guard found !== scroll else { return }
            scroll = found
            watching = []
            sizes = []
            guard let found else { return }
            let changed: @Sendable (UIScrollView) -> Void = { [weak self] _ in MainActor.assumeIsolated { self?.look() } }
            watching = [
                found.observe(\.contentOffset) { scroll, _ in changed(scroll) },
                found.observe(\.contentSize) { scroll, _ in changed(scroll) },
            ]
            look()
        }

        private func end(of scroll: UIScrollView) -> CGFloat {
            max(-scroll.adjustedContentInset.top, scroll.contentSize.height + scroll.adjustedContentInset.bottom - scroll.bounds.height)
        }

        func look() {
            guard let scroll, !isPutting, scroll.bounds.height > 0, scroll.contentSize.height > 0 else { return }
            let now = [scroll.contentSize, scroll.bounds.inset(by: scroll.adjustedContentInset).size], end = end(of: scroll)
            if now == sizes {
                offset = scroll.contentOffset.y
                let wasAtEnd = isAtEnd
                place.moved(to: offset, end: end, reach: reach, starts: places.starts)
                if isAtEnd, !wasAtEnd { Task { onEnd() } }
            } else {
                sizes = now
                put(place.offset(offset, end: end, starts: places.starts), in: scroll)
                place.moved(to: offset, end: end, reach: isAtEnd ? .infinity : -1, starts: places.starts)
            }
        }

        private func put(_ to: CGFloat, in scroll: UIScrollView) {
            offset = max(to, -scroll.adjustedContentInset.top)
            guard abs(offset - scroll.contentOffset.y) > 0.5 else { return }
            isPutting = true
            scroll.contentOffset.y = offset
            isPutting = false
        }

        func goToEnd(over seconds: Double) {
            guard let scroll else { return }
            let end = end(of: scroll)
            place.isAtEnd = true
            isPutting = true
            offset = end
            UIView.animate(withDuration: seconds) { scroll.contentOffset.y = end } completion: { [weak self] _ in
                self?.isPutting = false
                self?.sizes = []
                self?.look()
            }
        }
    #else
        func goToEnd(over _: Double) {}
    #endif
}

/// The system opens it at the end where nothing keeps it there.
private struct DSThreadOpensAtEnd: ViewModifier {
    func body(content: Content) -> some View {
        #if os(iOS)
            content
        #else
            content.defaultScrollAnchor(.bottom)
        #endif
    }
}

#if os(iOS)
    /// Lies behind the lines, as large as all of them, and so hears of every change.
    private struct DSThreadAnchor: UIViewRepresentable {
        let keeper: DSThreadKeeper

        func makeUIView(context _: Context) -> Anchor { Anchor(keeper: keeper) }
        func updateUIView(_: Anchor, context _: Context) {}

        final class Anchor: UIView {
            private let keeper: DSThreadKeeper

            init(keeper: DSThreadKeeper) {
                self.keeper = keeper
                super.init(frame: .zero)
                isUserInteractionEnabled = false
            }

            @available(*, unavailable) required init?(coder _: NSCoder) { nil }

            override func didMoveToWindow() {
                super.didMoveToWindow()
                guard window != nil else { return keeper.watch(nil) }
                keeper.watch(sequence(first: self as UIView, next: \.superview).lazy.compactMap { $0 as? UIScrollView }.first)
            }

            override func layoutSubviews() {
                super.layoutSubviews()
                keeper.look()
            }
        }
    }
#else
    private struct DSThreadAnchor: View {
        let keeper: DSThreadKeeper
        var body: some View { Color.clear }
    }
#endif
