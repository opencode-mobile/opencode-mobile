import SwiftUI

/// Takes one part of a Screen Scaffold's content out to both edges of the screen. It is for a part that stands
/// directly on the page, not inside a Card, a Bottom Sheet or a Readable Column.
///
/// `plain` gives the part the whole width: a Banner, a Divider, a picture. `scroll` is for a row that scrolls sideways,
/// such as Chips, Tabs, a Carousel or a Button Group: the page margin moves inside it, so its first item starts on the
/// page's text edge. Elsewhere than on a page nothing moves.
public struct DSEdgeToEdge<Content: View>: View {
    public typealias Kind = DSEdgeToEdgeKind
    public typealias Flush = DSEdgeToEdgeFlush

    private let kind: Kind
    private let flush: Flush
    private let content: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenMargin) private var margin

    /// `flush: .top` also closes the gap to the Top Bar, for the first part of the page.
    public init(kind: Kind = .plain, flush: Flush = .none, @ViewBuilder content: () -> Content) {
        self.kind = kind
        self.flush = flush
        self.content = content()
    }

    public var body: some View {
        content
            .environment(\.dsBleed, kind == .scroll ? margin ?? 0 : 0)
            // Out at the edge already, so nothing inside can go further.
            .environment(\.dsScreenMargin, nil)
            .padding(.horizontal, -(margin ?? 0))
            .padding(.top, flush == .top && margin != nil ? -theme.space.md : 0)
    }
}

public enum DSEdgeToEdgeKind: String, CaseIterable, Sendable { case plain, scroll }
public enum DSEdgeToEdgeFlush: String, CaseIterable, Sendable { case none, top }
