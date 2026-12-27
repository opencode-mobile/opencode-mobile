import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Where a page is scrolled to and where its parts are. After a change of style or width the part that was at
/// the top is at the top again. A layout too short for that stops at its end, and the place is kept for the next one.
@Observable
final class PageScroller {
    var position = ScrollPosition()
    @ObservationIgnored private(set) var offset: CGFloat = 0
    /// How far down the page each part starts, by name.
    @ObservationIgnored private var tops: [String: CGFloat] = [:]
    /// The place the person has scrolled to and the layout it was in, once that has changed.
    @ObservationIgnored private var before: (offset: CGFloat, tops: [String: CGFloat])?
    @ObservationIgnored private var release: Task<Void, Never>?
    @ObservationIgnored private var windowWidth: CGFloat?
    @ObservationIgnored private var pageWidth: CGFloat?

    func scroll(to part: String) {
        if let top = tops[part] { position.scrollTo(y: top) }
    }

    /// With a new width this and `placed` come after the layout, in any order. The first one keeps the old places.
    func moved(to offset: CGFloat, width: CGFloat) {
        if let windowWidth, windowWidth != width { keepPlace() }
        windowWidth = width
        // Not the new layout: the person has moved the page.
        if release == nil, abs(offset - self.offset) > 0.5 { before = nil }
        self.offset = offset
    }

    func placed(_ part: String, at top: CGFloat, width: CGFloat) {
        if let pageWidth, pageWidth != width { keepPlace() }
        pageWidth = width
        tops[part] = top
        guard release != nil, let before else { return }
        position.scrollTo(y: ScrollKeeper.offset(before.offset, from: before.tops, to: tops))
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

/// The vertical scroll every page sits in, with the page margins.
struct PageScroll<Content: View>: View {
    /// The name to remember the scroll offset under, for a page people come back to.
    var savedAs: String?
    /// The space at the sides, where it is not the page margin of the style.
    var margin: KeyPath<DSScale<DSSpaceStep, CGFloat>, CGFloat>?
    @State var scroller = PageScroller()
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: theme.space.xl) { content }
                .frame(maxWidth: .infinity, alignment: .leading)
                .coordinateSpace(.pageContent)
                .padding(.vertical, theme.space.lg)
                .modifier(PageMargin(margin: margin))
        }
        .modifier(KeepsPlace(scroller: scroller, style: theme.style.id, savedAs: savedAs))
        .environment(scroller)
    }
}

/// Makes a scroll view one that `scroller` moves.
struct KeepsPlace: ViewModifier {
    @Bindable var scroller: PageScroller
    /// The style the page shows.
    let style: String
    var savedAs: String?
    @Environment(PlaygroundModel.self) private var model
    @State private var height: CGFloat = 0

    private nonisolated struct Place: Equatable { let offset, width: CGFloat }

    func body(content: Content) -> some View {
        content
            .scrollPosition($scroller.position)
            .scrollDismissesKeyboard(.interactively)
            .onScrollGeometryChange(for: Place.self) {
                Place(offset: $0.contentOffset.y + $0.contentInsets.top, width: $0.containerSize.width)
            } action: { _, place in
                scroller.moved(to: place.offset, width: place.width)
                if let savedAs { model.offsets[savedAs] = place.offset }
            }
            .onChange(of: style) { scroller.keepPlace() }
            .onAppear {
                if model.startScreenful == 0, let savedAs, let offset = model.offsets[savedAs] { scroller.position.scrollTo(y: offset) }
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
            .onChange(of: height) {
                if model.startScreenful > 0 { scroller.position.scrollTo(y: height * CGFloat(model.startScreenful)) }
            }
    }
}

private struct PageMargin: ViewModifier {
    let margin: KeyPath<DSScale<DSSpaceStep, CGFloat>, CGFloat>?
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        if let margin { content.padding(.horizontal, theme.space[keyPath: margin]) } else { content.dsScreenInset() }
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
