import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Where a page is scrolled to and where its parts are. After a change of style the part that was at the top
/// is at the top again.
@Observable
final class PageScroller {
    var position = ScrollPosition()
    @ObservationIgnored private(set) var offset: CGFloat = 0
    /// How far down the page each part starts, by name.
    @ObservationIgnored private var tops: [String: CGFloat] = [:]
    @ObservationIgnored private var before: (offset: CGFloat, tops: [String: CGFloat])?
    @ObservationIgnored private var release: Task<Void, Never>?

    func scroll(to part: String) {
        if let top = tops[part] { position.scrollTo(y: top) }
    }

    func moved(to offset: CGFloat) { self.offset = offset }

    func placed(_ part: String, at top: CGFloat) {
        tops[part] = top
        guard let before else { return }
        position.scrollTo(y: ScrollKeeper.offset(before.offset, from: before.tops, to: tops))
    }

    func removed(_ part: String) { tops[part] = nil }

    /// Call when the style changes, before the page is laid out again.
    func styleChanged() {
        if before == nil { before = (offset, tops) }
        release?.cancel()
        release = Task {
            // The new layout can take a few frames. After that the page moves only by hand.
            do { try await Task.sleep(for: .milliseconds(300)) } catch { return }
            before = nil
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
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @State private var height: CGFloat = 0

    var body: some View {
        @Bindable var scroller = scroller
        ScrollView {
            VStack(alignment: .leading, spacing: theme.space.xl) { content }
                .frame(maxWidth: .infinity, alignment: .leading)
                .coordinateSpace(.pageContent)
                .padding(.vertical, theme.space.lg)
                .modifier(PageMargin(margin: margin))
        }
        .scrollPosition($scroller.position)
        .scrollDismissesKeyboard(.interactively)
        .environment(scroller)
        .onScrollGeometryChange(for: CGFloat.self) { $0.contentOffset.y + $0.contentInsets.top } action: { _, offset in
            scroller.moved(to: offset)
            if let savedAs { model.offsets[savedAs] = offset }
        }
        .onChange(of: theme.style.id) { scroller.styleChanged() }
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
    /// Tells the page around where this part of it is.
    func pagePart(_ name: String) -> some View { modifier(PagePart(name: name)) }
}

private struct PagePart: ViewModifier {
    let name: String
    @Environment(PageScroller.self) private var scroller: PageScroller?

    func body(content: Content) -> some View {
        content
            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .pageContent).minY } action: { scroller?.placed(name, at: $0) }
            .onDisappear { scroller?.removed(name) }
    }
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var pageContent: NamedCoordinateSpace { .named("pageContent") }
}
