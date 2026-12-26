import SwiftUI

/// A screen's frame. The bars run edge to edge and bring their own padding; the content gets the page
/// margin. The system bars and the keyboard are kept clear. A floating Tab Bar lies over the content, which
/// scrolls on under it.
///
/// The content scrolls, and a Top Bar in `topBar` follows it. Set `scrolls` to false for content that
/// scrolls by itself, such as a lazy list; it then gets the space between the bars, with side margins only.
/// `besideTabBar` holds one round button, an icon-only Floating Action Button, beside the Tab Bar in `bottomBar`.
/// `wash` is a colour that fades from the top of the screen into the page and scrolls with the content.
/// `floating` holds a Floating Action Button, or a Snackbar Host, which takes the whole width. `strip` holds
/// something as wide as the content that stays just above the bottom bar. A Mini Player has its own margins there.
public struct DSScreenScaffold<Content: View, TopBar: View, BottomBar: View, BesideTabBar: View, Strip: View, Floating: View>: View {
    private let scrolls: Bool
    private let wash: Color?
    private let content: Content
    private let topBar: TopBar
    private let bottomBar: BottomBar
    private let besideTabBar: BesideTabBar
    private let strip: Strip
    private let floating: Floating
    @State private var isScrolled = false
    @State private var safeBottom: CGFloat = 0
    /// The height between the bars.
    @State private var room: CGFloat = 0
    /// How far the wash has moved up with the content.
    @State private var washShift: CGFloat = 0
    @Environment(\.dsTheme) private var theme

    /// How far content has to move before it counts as scrolled. More than nothing, so a large title that
    /// collapses does not come back at once.
    private static var scrollThreshold: CGFloat { 8 }
    private static var washHeight: CGFloat { 320 }

    public init(
        scrolls: Bool = true,
        wash: Color? = nil,
        @ViewBuilder content: () -> Content,
        @ViewBuilder topBar: () -> TopBar = { EmptyView() },
        @ViewBuilder bottomBar: () -> BottomBar = { EmptyView() },
        @ViewBuilder besideTabBar: () -> BesideTabBar = { EmptyView() },
        @ViewBuilder strip: () -> Strip = { EmptyView() },
        @ViewBuilder floating: () -> Floating = { EmptyView() }
    ) {
        self.scrolls = scrolls
        self.wash = wash
        self.content = content()
        self.topBar = topBar()
        self.bottomBar = bottomBar()
        self.besideTabBar = besideTabBar()
        self.strip = strip()
        self.floating = floating()
    }

    public var body: some View {
        let style = theme.component("screenScaffold")
        let color = style.color("fill")
        let padX = style.space("padX")
        VStack(spacing: 0) {
            topBar.environment(\.dsScreenIsScrolled, isScrolled).environment(\.dsScreenHasWash, wash != nil)
            middle(padX: padX)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .overlay(alignment: .bottomTrailing) {
                    floating
                        .environment(\.dsIsInFloatingSlot, true)
                        .padding(.horizontal, padX)
                        .padding(.bottom, theme.space.lg)
                }
                .safeAreaInset(edge: .bottom, spacing: 0) {
                    // A part of the room the page keeps free, so its last part scrolls clear of any height.
                    VStack(spacing: Strip.self == EmptyView.self ? 0 : theme.space.sm) {
                        DSStripLayout(margin: padX) { strip }
                        bottom(padX: padX)
                    }
                }
        }
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { safeBottom = $0 }
        .background {
            color
                .overlay(alignment: .top) {
                    if let wash {
                        LinearGradient(colors: [wash, wash.opacity(0)], startPoint: .top, endPoint: .bottom)
                            .frame(height: Self.washHeight)
                            .offset(y: -washShift)
                            .accessibilityHidden(true)
                    }
                }
                .clipped()
                .ignoresSafeArea()
        }
        .environment(\.dsScreenColor, color)
        .dsTooltipHost()
    }

    @ViewBuilder private func bottom(padX: CGFloat) -> some View {
        let gap = max(0, theme.space.md - safeBottom)
        if BesideTabBar.self == EmptyView.self {
            bottomBar.environment(\.dsBarPlacement, DSBarPlacement(margin: padX, bottomGap: gap))
        } else {
            switch theme.component("tabBar").option("container", as: DSTabBarContainer.self) {
            case .floating:
                HStack(spacing: theme.space.sm) {
                    bottomBar.environment(\.dsBarPlacement, DSBarPlacement(margin: padX, trailing: 0))
                    besideTabBar.padding(.trailing, padX)
                }
                .padding(.bottom, gap)
            case .docked:
                let button = theme.size.controlLg + theme.space.sm
                bottomBar
                    .environment(\.dsBarPlacement, DSBarPlacement(margin: padX, trailing: button + theme.space.sm + padX))
                    .overlay(alignment: .trailing) { besideTabBar.padding(.trailing, padX) }
            }
        }
    }

    @ViewBuilder private func middle(padX: CGFloat) -> some View {
        let column = VStack(alignment: .leading, spacing: 0) { content }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, padX)
            .environment(\.dsScreenMargin, padX)
            .environment(\.dsBleed, 0)
            .environment(\.dsScreenRoom, scrolls ? max(0, room - topSpace - bottomSpace) : nil)
        if scrolls {
            ScrollView {
                column.padding(.top, topSpace).padding(.bottom, bottomSpace)
                    .onGeometryChange(for: CGFloat.self) { -$0.frame(in: .dsScreenScroll).minY } action: { offset in
                        if offset > Self.scrollThreshold { isScrolled = true } else if offset <= 0 { isScrolled = false }
                        // Pulled down past its start, the page moves and the colour stays at the edge.
                        if wash != nil { washShift = min(Self.washHeight, max(0, offset)) }
                    }
            }
            .coordinateSpace(.dsScreenScroll)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { room = $0 }
            .scrollDismissesKeyboard(.interactively)
        } else {
            column
        }
    }

    private var topSpace: CGFloat { TopBar.self == EmptyView.self ? theme.space.xl : theme.space.md }

    /// The last item can scroll clear of a floating control. A Snackbar goes away by itself.
    private var bottomSpace: CGFloat {
        Floating.self == EmptyView.self || Floating.self == DSSnackbarHost.self ? theme.space.xl : theme.size.controlLg + theme.space.xxl
    }
}

public extension View {
    /// Runs from edge to edge of the screen inside a Screen Scaffold, for a Banner or scrolling Chips.
    /// `top` also closes the gap to the Top Bar, for the first item of the content.
    func dsScreenBleed(top: Bool = false) -> some View { modifier(DSScreenBleed(top: top)) }
}

public extension View {
    /// Puts the page margin back inside something that runs from edge to edge, such as a list that scrolls
    /// by itself in a scaffold whose `scrolls` is false.
    func dsScreenInset() -> some View { modifier(DSScreenInset()) }
}

public extension View {
    /// At least as tall as the room between the bars of a scaffold that scrolls, so a `Spacer` in it moves the last
    /// part to the bottom edge when there is room.
    func dsScreenFill() -> some View { modifier(DSScreenFill()) }
}

/// How far a strip stays from the sides of the screen, when that is not the page margin.
struct DSStripMargin: LayoutValueKey {
    static let defaultValue: CGFloat? = nil
}

private struct DSStripLayout: Layout {
    let margin: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let sizes = subviews.map { $0.sizeThatFits(room(for: $0, width: proposal.width)) }
        return CGSize(width: proposal.width ?? sizes.map(\.width).max() ?? 0, height: sizes.map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews {
            subview.place(at: CGPoint(x: bounds.midX, y: bounds.minY), anchor: .top, proposal: room(for: subview, width: bounds.width))
        }
    }

    private func room(for subview: LayoutSubview, width: CGFloat?) -> ProposedViewSize {
        ProposedViewSize(width: width.map { max(0, $0 - 2 * (subview[DSStripMargin.self] ?? margin)) }, height: nil)
    }
}

private struct DSScreenFill: ViewModifier {
    @Environment(\.dsScreenRoom) private var room

    func body(content: Content) -> some View { content.frame(minHeight: room, alignment: .top) }
}

private struct DSScreenInset: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        let margin = theme.component("screenScaffold").space("padX")
        content
            .environment(\.dsBleed, 0)
            .environment(\.dsScreenMargin, margin)
            .padding(.horizontal, margin)
    }
}

private struct DSScreenBleed: ViewModifier {
    let top: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenMargin) private var margin
    @Environment(\.dsBleed) private var bleed

    func body(content: Content) -> some View {
        content
            .environment(\.dsBleed, margin ?? bleed)
            // Out at the edge already, so nothing inside can go further.
            .environment(\.dsScreenMargin, nil)
            .padding(.horizontal, -(margin ?? 0))
            .padding(.top, top && margin != nil ? -theme.space.md : 0)
    }
}

/// The room a floating bar keeps around itself. Nothing outside a scaffold.
struct DSBarPlacement {
    var margin: CGFloat = 0
    /// The room at the end when a button stands there.
    var trailing: CGFloat?
    var bottomGap: CGFloat = 0
}

extension EnvironmentValues {
    /// Whether the content of the scaffold around has moved under its Top Bar.
    @Entry var dsScreenIsScrolled = false
    @Entry var dsScreenHasWash = false
    /// The page margin of the scaffold around. Nil outside its content.
    @Entry var dsScreenMargin: CGFloat?
    /// The height the content has without scrolling. Nil where it does not scroll.
    @Entry var dsScreenRoom: CGFloat?
    /// How far this view reaches past the page margin. Scrolling content keeps that much inside.
    @Entry var dsBleed: CGFloat = 0
    @Entry var dsBarPlacement = DSBarPlacement()
    @Entry var dsIsInFloatingSlot = false
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var dsScreenScroll: NamedCoordinateSpace { .named("dsScreenScroll") }
}
