import SwiftUI

/// One notice of a Status Stack. `id` tells it apart from the others for as long as it is shown.
public struct DSStatusStackNotice: Identifiable {
    public let id: String
    let notice: DSInlineNotice

    public init(id: String, _ notice: DSInlineNotice) {
        self.id = id
        self.notice = notice
    }
}

/// Several notices, the most important first. Closed, it shows some of them and a button that says how many more there are.
/// The caller takes a notice away when it reports its dismissal, and the next one takes its place.
public struct DSStatusStack: View {
    private enum Collapsed: String, CaseIterable { case list, pile }

    private let notices: [DSStatusStackNotice]
    private let visible: Int
    private let external: Binding<Bool>?
    private let label: String
    private let moreLabel: (Int) -> String
    private let lessLabel: String
    @State private var ownIsExpanded = false
    /// The notice whose close button VoiceOver goes to, after one before it was dismissed.
    @State private var next: String?
    /// Whether the keyboard was on the close button that was used last.
    @State private var hadKeyFocus = false
    /// The notices there were at the last change, in their order.
    @State private var known: [String]?
    @Environment(\.dsTheme) private var theme

    /// - Parameters:
    ///   - visible: How many a closed `list` shows. A `pile` shows one.
    ///   - isExpanded: Whether all of them show, for a screen that decides it.
    ///   - moreLabel: The words on the button for a number of notices that do not show, such as "3 more".
    ///   - lessLabel: The words on it while all of them show.
    public init(
        notices: [DSStatusStackNotice], visible: Int = 1, isExpanded: Binding<Bool>? = nil, accessibilityLabel: String,
        moreLabel: @escaping (_ count: Int) -> String, lessLabel: String
    ) {
        self.notices = notices
        self.visible = max(1, visible)
        external = isExpanded
        label = accessibilityLabel
        self.moreLabel = moreLabel
        self.lessLabel = lessLabel
    }

    public var body: some View {
        let style = theme.component("statusStack")
        let isPile = style.option("collapsed", as: Collapsed.self) == .pile
        let all = Self.sorted(notices), limit = isPile ? 1 : visible
        let isExpanded = external?.wrappedValue ?? ownIsExpanded
        let shown = isExpanded ? all : Array(all.prefix(limit))
        // Without a notice it takes no room, and no gap in a column either.
        if !all.isEmpty {
            VStack(alignment: isPile ? .center : .leading, spacing: 0) {
                VStack(spacing: style.space("gap")) {
                    ForEach(shown) { item in
                        DSStackedNotice(item: item, isNext: next == item.id, hadKeyFocus: $hadKeyFocus) { next = nil }
                    }
                }
                .environment(\.dsTheme, noticeTheme(style))
                .accessibilityElement(children: .contain)
                .accessibilityLabel(label)
                if isPile, !isExpanded { edges(all, style) }
                if all.count > limit { button(isExpanded, more: all.count - limit, isPile: isPile) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .onChange(of: notices.map(\.id), initial: true) { changed() }
        }
    }

    static func sorted(_ notices: [DSStatusStackNotice]) -> [DSStatusStackNotice] {
        let order: [DSMessageTone] = [.danger, .warning, .info, .success, .neutral]
        return order.flatMap { tone in notices.filter { $0.notice.tone == tone } }
    }

    /// Its notices read Inline Notice's settings, with the ones the style sets here.
    private func noticeTheme(_ style: DSComponentStyle) -> DSTheme {
        theme.overriding("inlineNotice", Dictionary(uniqueKeysWithValues: ["radius", "fill", "stroke", "accent"].map { ($0, style.option($0)) }))
    }

    /// The lower edges of the two notices behind the first one.
    @ViewBuilder private func edges(_ all: [DSStatusStackNotice], _ style: DSComponentStyle) -> some View {
        let word = style.fill("fill"), radius = style.radius("radius")
        ForEach(1 ..< 3, id: \.self) { depth in
            if depth < all.count {
                let fill = theme.grounds.fill(word, tone: word == .surface ? .neutral : all[depth].notice.tone.fillTone, stroke: style.stroke("stroke"))
                let line = fill.border == nil ? 0 : fill.borderWidth
                // Twice as high as what shows, or its corners would be half as round.
                let hidden = theme.space.sm + line
                Color.clear
                    .frame(height: hidden + theme.space.sm)
                    .dsBox(square(fill, radius: min(radius, theme.space.sm)))
                    .padding(.top, -hidden)
                    .clipped()
                    .padding(.horizontal, max(radius, theme.space.md) * CGFloat(depth))
                    .accessibilityHidden(true)
                    .zIndex(Double(-depth))
            }
        }
    }

    private func square(_ fill: DSFillStyle, radius: CGFloat) -> DSBox {
        var box = DSBox(fill, radius: radius)
        box.squareEdges = .top
        return box
    }

    private func button(_ isExpanded: Bool, more: Int, isPile: Bool) -> some View {
        DSButton(isExpanded ? lessLabel : moreLabel(more), emphasis: .tertiary, size: .compact) {
            if let external { external.wrappedValue.toggle() } else { ownIsExpanded.toggle() }
        }
        .padding(.top, theme.space.xs)
        // Its words stand on the page's text edge under a list.
        .padding(.leading, isPile ? 0 : -theme.component("button").space("padX"))
    }

    private func changed() {
        let ids = Self.sorted(notices).map(\.id)
        for item in notices where known.map({ !$0.contains(item.id) }) ?? (item.notice.tone == .danger) {
            var text = AttributedString(item.notice.spokenText)
            text.accessibilitySpeechAnnouncementPriority = item.notice.tone == .danger ? .high : .default
            AccessibilityNotification.Announcement(text).post()
        }
        if let known, let gone = known.firstIndex(where: { !ids.contains($0) }) {
            next = known.dropFirst(gone + 1).first { ids.contains($0) } ?? ids.last
        }
        known = ids
    }
}

/// A notice that takes VoiceOver and the keyboard to its close button when it is the next one.
private struct DSStackedNotice: View {
    let item: DSStatusStackNotice
    let isNext: Bool
    @Binding var hadKeyFocus: Bool
    let onFocus: () -> Void
    #if os(iOS)
        @State private var close = DSFocusAnchor.Box()
    #endif
    @AccessibilityFocusState private var focus: Bool

    var body: some View {
        var notice = item.notice
        let _ = notice.stackFocus = $focus
        #if os(iOS)
            let _ = notice.close = close
            let _ = notice.onDismiss = {
                hadKeyFocus = DSFocusInView.shared.isFocus(in: close.view)
                item.notice.onDismiss()
            }
        #endif
        notice.onChange(of: isNext, initial: true) {
            guard isNext else { return }
            focus = true
            #if os(iOS)
                if hadKeyFocus { takeKeyFocus() }
            #endif
            onFocus()
        }
    }

    #if os(iOS)
        private func takeKeyFocus() {
            hadKeyFocus = false
            Task {
                // A notice that has just come has its place then.
                do { try await Task.sleep(for: .milliseconds(100)) } catch { return }
                guard let view = close.view else { return }
                DSFocusAreaController.around(view)?.moveFocus(toControlIn: view)
            }
        }
    #endif
}
