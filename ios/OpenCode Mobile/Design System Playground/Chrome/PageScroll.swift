import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Where a page is scrolled to and where its parts are. After a change of style or width the part that was at
/// the top is at the top again. A layout too short for that stops at its end, and the place is kept for the next one.
@Observable
final class PageScroller {
    var position = ScrollPosition()
    /// The height of a bar that stays over the top of the page.
    @ObservationIgnored var bar: CGFloat = 0
    /// How far the page has moved, up to `follows`, for what moves along with its top.
    private(set) var start: CGFloat = 0
    @ObservationIgnored var follows: CGFloat = 0 { didSet { follow() } }
    /// The parts of the page in order, and the one that is being read.
    @ObservationIgnored var sections: [String] = []
    private(set) var section: String?
    /// The one that was asked for, until the page moves on from there.
    @ObservationIgnored private var asked: (section: String, offset: CGFloat)?
    @ObservationIgnored private(set) var most: CGFloat = 0
    @ObservationIgnored private(set) var offset: CGFloat = 0
    /// How far down the page each part starts, by name.
    @ObservationIgnored private var tops: [String: CGFloat] = [:]
    /// The place the person has scrolled to and the layout it was in, once that has changed.
    @ObservationIgnored private var before: (offset: CGFloat, tops: [String: CGFloat])?
    @ObservationIgnored private var release: Task<Void, Never>?
    @ObservationIgnored private let once = ScrollOnce()
    @ObservationIgnored private var windowWidth: CGFloat?
    @ObservationIgnored private var pageWidth: CGFloat?

    func scroll(to part: String) {
        guard let top = tops[part] else { return }
        let to = min(max(0, top - bar), max(0, most))
        asked = (part, to)
        section = part
        position.scrollTo(y: to)
    }

    /// Shows a part that is out of sight, in the middle of the page.
    func reveal(_ part: String, in height: CGFloat) {
        guard let top = tops[part], top < offset + 24 || top > offset + height - 120 else { return }
        position.scrollTo(y: min(max(0, top - height / 2), max(0, most)))
    }

    private func follow() {
        let now = min(offset, follows)
        if now != start { start = now }
    }

    private func read() {
        guard let first = sections.first else { return }
        if let asked, abs(asked.offset - offset) < 1 || position.isPositionedByUser == false { return section = asked.section }
        asked = nil
        // The last one may be too short to reach the top.
        let isAtEnd = most > 1 && offset >= most - 1
        let now = isAtEnd ? sections.last : sections.last { tops[$0].map { $0 <= offset + bar + 32 } ?? false }
        if section != now ?? first { section = now ?? first }
    }

    /// With a new width this and `placed` come after the layout, in any order. The first one keeps the old places.
    func moved(to offset: CGFloat, width: CGFloat, most: CGFloat) {
        self.most = most
        if let windowWidth, windowWidth != width { keepPlace() }
        windowWidth = width
        // Not the new layout: the person has moved the page.
        if release == nil, abs(offset - self.offset) > 0.5 { before = nil }
        self.offset = offset
        follow()
        read()
    }

    func placed(_ part: String, at top: CGFloat, width: CGFloat) {
        if let pageWidth, pageWidth != width { keepPlace() }
        pageWidth = width
        tops[part] = top
        read()
        guard release != nil, before != nil else { return }
        once.ask { [self] in
            before.map { (offset, ScrollKeeper.offset($0.offset, from: $0.tops, to: tops)) }
        } scroll: { [self] in position.scrollTo(y: $0) }
    }

    func removed(_ part: String) { tops[part] = nil }

    /// Call before the page is laid out in another way.
    func keepPlace() {
        if before == nil { before = (offset, tops) }
        release?.cancel()
        release = Task {
            // The new layout can take a few frames. After that the page moves only by hand.
            do { try await Task.sleep(for: .milliseconds(300)) } catch { return }
            release = nil
        }
    }
}

/// The vertical scroll every page sits in. Its content keeps its own margins, since a stage has none.
struct PageScroll<Content: View>: View {
    /// The name to remember the scroll offset under, for a page people come back to.
    var savedAs: String?
    /// Whether a capture may start further down (`button@1`).
    var startsDown = true
    var spacing: CGFloat = 32
    @State var scroller = PageScroller()
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: spacing) { content }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, 16)
                .padding(.bottom, 64)
                .coordinateSpace(.pageContent)
        }
        .modifier(KeepsPlace(scroller: scroller, style: theme.style.id, savedAs: savedAs, startsDown: startsDown))
        .environment(scroller)
    }
}

/// Makes a scroll view one that `scroller` moves.
struct KeepsPlace: ViewModifier {
    @Bindable var scroller: PageScroller
    /// The style the page shows.
    let style: String
    var savedAs: String?
    var startsDown = true
    @Environment(PlaygroundModel.self) private var model
    @State private var height: CGFloat = 0

    private nonisolated struct Place: Equatable { let offset, width, most: CGFloat }

    func body(content: Content) -> some View {
        content
            .scrollPosition($scroller.position)
            .scrollDismissesKeyboard(.interactively)
            .onScrollGeometryChange(for: Place.self) {
                Place(
                    offset: $0.contentOffset.y + $0.contentInsets.top, width: $0.containerSize.width,
                    most: $0.contentSize.height + $0.contentInsets.top + $0.contentInsets.bottom - $0.containerSize.height
                )
            } action: { _, place in
                scroller.moved(to: place.offset, width: place.width, most: place.most)
                if let savedAs { model.offsets[savedAs] = place.offset }
            }
            .onChange(of: style) { scroller.keepPlace() }
            .onAppear {
                if model.startScreenful == 0, let savedAs, let offset = model.offsets[savedAs] { scroller.position.scrollTo(y: offset) }
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
            .onChange(of: height) {
                if startsDown, model.startScreenful > 0 { scroller.position.scrollTo(y: height * CGFloat(model.startScreenful)) }
            }
    }
}

extension View {
    /// Tells the page around where this part of it is, and the specimens in it which part they are.
    func pagePart(_ name: String) -> some View { modifier(PagePart(name: name)).environment(\.specimenPart, name) }
}

private struct PagePart: ViewModifier {
    let name: String
    @Environment(PageScroller.self) private var scroller: PageScroller?

    private nonisolated struct Place: Equatable { let top, width: CGFloat }

    func body(content: Content) -> some View {
        content
            .onGeometryChange(for: Place.self) {
                Place(top: $0.frame(in: .pageContent).minY, width: $0.bounds(of: .pageContent)?.width ?? 0)
            } action: { scroller?.placed(name, at: $0.top, width: $0.width) }
            .onDisappear { scroller?.removed(name) }
    }
}

extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var pageContent: NamedCoordinateSpace { .named("pageContent") }
}
