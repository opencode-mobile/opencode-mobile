import SwiftUI

/// A screen's frame. The bars run edge to edge and bring their own padding; the content gets the page
/// margin. The system bars and the keyboard are kept clear. A floating Tab Bar lies over the content, which
/// scrolls on under it.
///
/// The content scrolls, and a Top Bar in `topBar` follows it. Set `scrolls` to false for content that
/// scrolls by itself, such as a lazy list; it then gets the space between the bars, with side margins only.
/// `besideTabBar` holds one round button, an icon-only Floating Action Button, beside the Tab Bar in `bottomBar`.
/// `wash` is a colour that fades from the top of the screen into the page and scrolls with the content. `washReach` says how
/// far down it goes.
/// `placement` says where content stands that is shorter than the page, and `foot` is its last part, which `spread`
/// puts at the bottom edge. Both are for a page that scrolls. `fill` gives the content all the room between the bars,
/// without padding or scrolling, for one part that brings its own, such as a Split Pane.
/// `floating` holds a Floating Action Button, or a Snackbar Host, which takes the whole width. `strip` holds
/// something as wide as the content that stays just above the bottom bar. A Mini Player has its own margins there.
/// `floatingStart`, `floatingCenter` and `floatingBar` float at the bottom too: in the other corner, in the middle, and as a row as
/// wide as the content under those. `floatingTop` is a row under the Top Bar. A place draws nothing itself, and nothing on the
/// page shows through what stands in one. `floatingEdge` lets a Floating Action Button in a corner touch the side of the screen.
/// Chips or a Button Group that scroll straight in one of the rows run on to the side of the screen that nothing stands before.
/// `startPlace: .side` puts `floatingStart` at the side of the page, three fifths of the way down, for a button that is always
/// there and must not cover the first or the last rows. The page does not scroll clear of it.
/// `side` holds a Navigation Rail with the places of the Tab Bar. A window at least 600 wide draws it, beside everything
/// else and without the Tab Bar; the button of `besideTabBar` then stands in the bottom end corner. A narrower one draws
/// the Tab Bar only.
///
/// The on-screen keyboard covers what moves between places or starts something new, which stays where it is and takes no
/// focus until the keyboard goes: a Tab Bar, `besideTabBar`, `strip`, `side` and all that floats but a `DSSnackbarHost` and a
/// `floatingBar` with a field, which rises.
/// Any other `bottomBar`, such as a Toolbar, stands on the keyboard. The page's room ends there.
public struct DSScreenScaffold<
    Content: View, Foot: View, TopBar: View, BottomBar: View, BesideTabBar: View, Strip: View, Floating: View, Side: View
>: View {
    public typealias Placement = DSScreenScaffoldPlacement
    public typealias FloatingEdge = DSScreenScaffoldFloatingEdge
    public typealias WashReach = DSScreenScaffoldWashReach
    public typealias StartPlace = DSScreenScaffoldStartPlace
    private enum StatusFill: String, CaseIterable { case page, subtle }

    private let scrolls: Bool
    private let placement: Placement
    private let look: DSScreenScaffoldLook?
    private let wash: Color?
    private let washReach: WashReach
    private let startPlace: StartPlace
    private let content: Content
    private let foot: Foot
    private let topBar: TopBar
    private let bottomBar: BottomBar
    private let besideTabBar: BesideTabBar
    private let strip: Strip
    private let floating: Floating
    private let floatingEdge: FloatingEdge
    private let floatingStart, floatingCenter, floatingBar, floatingTop: AnyView?
    private let side: Side
    @State private var isScrolled = false
    /// Whether the large title of the bar is gone. See `DSLargeTitle`.
    @State private var isFolded = false
    @State private var largeTitle = DSLargeTitle()
    @State private var safeBottom: CGFloat = 0
    /// Where the page ends, down the window, without a keyboard.
    @State private var safeEnd: CGFloat = 0
    /// The height between the bars.
    @State private var room: CGFloat = 0
    /// With large text the floating buttons are taller than usual.
    @State private var floatingHeight: CGFloat = 0
    @State private var sideHeight: CGFloat = 0
    @State private var stripHeight: CGFloat = 0
    @State private var topHeight: CGFloat = 0
    @State private var rowHeight: CGFloat = 0
    /// Whether the floating row rises with the on-screen keyboard.
    @State private var rowHasField = false
    /// The bottom bar's, without a keyboard under it.
    @State private var barHeight: CGFloat = 0
    /// Whether the bottom bar stays under the on-screen keyboard.
    @State private var barStays = false
    /// How far the wash has moved up with the content.
    @State private var washShift: CGFloat = 0
    /// The page with the bars of the system, and how much the one at the top takes of it.
    @State private var window = CGSize.zero
    @State private var safeTop: CGFloat = 0
    /// Whether a sheet is open above the Tab Bar.
    @State private var hasSheet = false
    @State private var closesSheet: (@MainActor () -> Void)?
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection
    @DSGlassReader private var glassRoom
    @Environment(\.dsHasSide) private var isBesideSide
    @Environment(\.dsSheetsFromOutside) private var outerSheets

    /// How far content has to move before it counts as scrolled. More than nothing, so a large title that
    /// collapses does not come back at once.
    private static var scrollThreshold: CGFloat { 8 }
    /// How far down the wash goes. Nil is as far as the screen is tall.
    private var washHeight: CGFloat? {
        switch washReach {
        case .regular: 320
        case .short: 240
        case .page: nil
        }
    }

    public init<Start: View, Center: View, Row: View, Top: View>(
        scrolls: Bool = true,
        placement: Placement = .top,
        wash: Color? = nil,
        washReach: WashReach = .regular,
        look: DSScreenScaffoldLook? = nil,
        floatingEdge: FloatingEdge = .inset,
        startPlace: StartPlace = .corner,
        @ViewBuilder content: () -> Content,
        @ViewBuilder foot: () -> Foot = { EmptyView() },
        @ViewBuilder topBar: () -> TopBar = { EmptyView() },
        @ViewBuilder bottomBar: () -> BottomBar = { EmptyView() },
        @ViewBuilder besideTabBar: () -> BesideTabBar = { EmptyView() },
        @ViewBuilder strip: () -> Strip = { EmptyView() },
        @ViewBuilder floating: () -> Floating = { EmptyView() },
        @ViewBuilder floatingStart: () -> Start = { EmptyView() },
        @ViewBuilder floatingCenter: () -> Center = { EmptyView() },
        @ViewBuilder floatingBar: () -> Row = { EmptyView() },
        @ViewBuilder floatingTop: () -> Top = { EmptyView() },
        @ViewBuilder side: () -> Side = { EmptyView() }
    ) {
        self.scrolls = scrolls
        self.placement = placement
        self.wash = wash
        self.washReach = washReach
        self.startPlace = startPlace
        self.look = look
        self.content = content()
        self.foot = foot()
        self.topBar = topBar()
        self.bottomBar = bottomBar()
        self.besideTabBar = besideTabBar()
        self.strip = strip()
        self.floating = floating()
        self.floatingEdge = floatingEdge
        self.floatingStart = Start.self == EmptyView.self ? nil : AnyView(floatingStart())
        self.floatingCenter = Center.self == EmptyView.self ? nil : AnyView(floatingCenter())
        self.floatingBar = Row.self == EmptyView.self ? nil : AnyView(floatingBar())
        self.floatingTop = Top.self == EmptyView.self ? nil : AnyView(floatingTop())
        self.side = side()
    }

    public var body: some View {
        let style = theme.component("screenScaffold", look: look)
        let color = style.color("fill")
        let padX = style.space("padX")
        DSKeyboardReader { covered in
            if Side.self == EmptyView.self {
                page(padX: padX, hasSide: false, covered: covered)
            } else {
                GeometryReader { area in
                    let window = DSWindowWidth(area.size.width + area.safeAreaInsets.leading + area.safeAreaInsets.trailing)
                    HStack(spacing: 0) {
                        if window != .compact { side.environment(\.dsWindow, window) }
                        page(padX: padX, hasSide: window != .compact, covered: covered)
                    }
                }
            }
        }
        .background {
            color
                .overlay(alignment: .top) {
                    if let wash {
                        LinearGradient(colors: [wash, wash.opacity(0)], startPoint: .top, endPoint: .bottom)
                            .frame(height: washHeight)
                            .offset(y: -washShift)
                            .accessibilityHidden(true)
                    }
                }
                .clipped()
                .ignoresSafeArea()
        }
        .environment(\.dsScreenColor, color)
        .environment(\.dsPageMargin, theme.defines(look, of: "screenScaffold") ? padX : nil)
        .dsTooltipHost()
    }

    private func page(padX: CGFloat, hasSide: Bool, covered: CGFloat) -> some View {
        let gap = Strip.self == EmptyView.self ? 0 : theme.space.sm
        return VStack(spacing: 0) {
            topBar.environment(\.dsScreenIsScrolled, isScrolled).environment(\.dsLargeTitle, largeTitle).environment(\.dsKeepsLargeTitle, !isFolded).environment(\.dsScreenHasWash, wash != nil).dsBusy(hasSheet).dsHidesContent(hasSheet)
                // The page comes up over the bar with round corners, and scrolls under them.
                .overlayPreferenceValue(DSBarGround.self, alignment: .bottom) { ground in
                    if let ground, wash == nil, pageRadius > 0 { DSPageCorners(radius: pageRadius).fill(ground).frame(height: pageRadius).offset(y: pageRadius).allowsHitTesting(false).accessibilityHidden(true) }
                }
                .zIndex(pageRadius > 0 ? 1 : 0)
            middle(padX: padX, bottomSpace: bottomSpace(hasSide: hasSide, covered: covered, gap: gap))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .environment(\.dsPageRoom, DSPageRoom(window: window, top: TopBar.self == EmptyView.self ? safeTop : 0, padding: scrolls ? topSpace : 0))
                .overlay(alignment: .top) {
                    if let floatingTop {
                        DSFloatingRow(bleed: padX) { floatingTop }
                            .environment(\.dsOver, .page)
                            .padding(.horizontal, padX)
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { topHeight = $0 }
                            .dsFocusMark(.cover)
                            .padding(.top, theme.space.sm)
                            .accessibilitySortPriority(1)
                    }
                }
                .overlay {
                    if let floatingStart, startPlace == .side {
                        // As tall as without the keyboard, which covers it where it stands.
                        DSSidePlace(margin: floatingEdge == .attached ? 0 : padX, below: room(covered: covered, gap: gap) - barHeight) {
                            floatingStart.dsFocusMark(.cover).environment(\.dsOver, .page).environment(\.dsIsInFloatingSlot, true)
                                .accessibilityElement(children: .contain).dsUnderKeyboard(lowest: theme.size.controlLg)
                        }
                    }
                }
                // The bar of a Media Header, over the page and before it in reading order.
                .overlayPreferenceValue(DSPinnedBar.self, alignment: .top) { bar in
                    bar?.view.dsFocusMark(.cover).accessibilityElement(children: .contain).accessibilitySortPriority(1)
                }
                .accessibilityElement(children: .contain)
                .dsBusy(hasSheet)
                .dsHidesContent(hasSheet)
                .safeAreaInset(edge: .bottom, spacing: 0) {
                    // A part of the room the page keeps free, so its last part scrolls clear of any height.
                    DSBottomParts(covered: covered, isBarRaised: !barStays, gap: gap, floatingGap: theme.space.lg, fade: fade) {
                        floating(hasSide: hasSide, padX: padX)
                            .environment(\.dsPageEnd, covered > 0 ? safeEnd - room(covered: covered, gap: gap) : nil)
                            .padding(.horizontal, padX)
                            .frame(maxWidth: .infinity, alignment: .trailing)
                            .accessibilityElement(children: .contain)
                            .dsBusy(hasSheet)
                            .dsHidesContent(hasSheet)
                        DSStripLayout(margin: padX) { strip }
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { stripHeight = $0 }
                            .dsUnderKeyboard()
                            .dsBusy(hasSheet)
                            .dsHidesContent(hasSheet)
                        VStack(spacing: 0) { bottom(padX: padX, hasSide: hasSide) }
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { barHeight = $0 }
                            .dsUnderKeyboard(barStays)
                            // Over the scrim of a sheet there is another one.
                            .dsBusy(hasSheet && barFloats)
                            .dsHidesContent(hasSheet && barFloats)
                            .onPreferenceChange(DSStaysUnderKeyboard.self) { stays in
                                Task { @MainActor in barStays = stays }
                            }
                            // The bar's own fill goes on under the keyboard, which has round corners.
                            .safeAreaPadding(.bottom, barStays ? 0 : covered)
                            .background { if fade > 0 { DSPageFade(reach: fade) } }
                            // The page fades out under what floats too.
                            .zIndex(theme.tabBarFades || fade > 0 ? -1 : 0)
                    }
                }
        }
        // The strip behind the status bar. A wash, or a picture up to the top edge, takes its place.
        .overlayPreferenceValue(DSPinnedBar.self, alignment: .top) { bar in
            if bar == nil, wash == nil, theme.component("screenScaffold", look: look).option("statusFill", as: StatusFill.self) == .subtle {
                Color.clear.frame(height: 0).background(theme.colors.bgSubtle, ignoresSafeAreaEdges: .top).allowsHitTesting(false).accessibilityHidden(true)
            }
        }
        .environment(\.dsHasBarForSheet, barStays && !hasSide)
        .environment(\.dsSheetsFromOutside, barStays && !hasSide ? [] : outerSheets)
        .overlayPreferenceValue(DSBarSheets.self) { sheets($0 + (barStays && !hasSide ? outerSheets : []), padX: padX, covered: covered) }
        .transformPreference(DSBarsForSheets.self) { if barStays, !hasSide { $0 = 1 } }
        .environment(\.dsClosesSheet, closesSheet)
        .environment(\.dsHasSide, hasSide || isBesideSide)
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { safeBottom = $0 }
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.top } action: { safeTop = $0 }
        .onGeometryChange(for: CGSize.self) { area in
            CGSize(width: area.size.width, height: area.size.height + area.safeAreaInsets.top + area.safeAreaInsets.bottom)
        } action: { window = $0 }
        .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { safeEnd = $0 }
    }

    private var barFloats: Bool { theme.component("tabBar").option("container", as: DSTabBarContainer.self) == .floating }

    /// The sheets above the Tab Bar. A docked bar stays free of them. A floating one lies over the scrim, so it is drawn there
    /// once more, and the one under the scrim takes nothing.
    private func sheets(_ sheets: [DSBarSheets.Sheet], padX: CGFloat, covered: CGFloat) -> some View {
        let isDocked = !barFloats && covered == 0
        return ZStack(alignment: .bottom) {
            ForEach(sheets) { sheet in
                sheet.overlay.view
                    .environment(\.dsBarRoom, DSBarRoom(height: max(barHeight, covered), isDocked: isDocked))
                    .accessibilitySortPriority(1)
            }
            if !sheets.isEmpty, barFloats, covered == 0 { VStack(spacing: 0) { bottom(padX: padX, hasSide: false) } }
        }
        .environment(\.dsClosesSheet) { sheets.last?.close() }
        .onChange(of: sheets.map(\.id)) {
            hasSheet = !sheets.isEmpty
            closesSheet = sheets.last?.close
        }
    }

    /// The room that the bars and the keyboard take from the page.
    private func room(covered: CGFloat, gap: CGFloat) -> CGFloat {
        DSBottomParts.room(bar: barHeight + (barStays ? 0 : covered), strip: stripHeight, gap: gap, covered: covered, isBarRaised: !barStays, fade: fade)
    }

    /// How far above a floating Tab Bar the page starts to fade out behind it. Only a Tab Bar stays under the keyboard.
    private var fade: CGFloat { barStays && theme.pageFadesBehindTabBar ? theme.space.xxl : 0 }

    private var hasPlaces: Bool { floatingStart != nil && startPlace == .corner || floatingCenter != nil || floatingBar != nil }
    private var pageRadius: CGFloat { theme.component("screenScaffold", look: look).radius("pageRadius") }

    /// The two corners, the middle and the row, by themselves for the keyboard on the screen, which only the row can escape.
    @ViewBuilder private func places(hasSide: Bool, padX: CGFloat) -> some View {
        let isSnackbar = Floating.self == DSSnackbarHost.self, lowest = theme.size.controlLg
        let attached = floatingEdge == .attached
        if isSnackbar { floating }
        DSFloatingStack(gap: theme.space.sm) {
            if let floatingStart, startPlace == .corner {
                floatingStart.dsFocusMark(.cover).accessibilitySortPriority(4)
                    .environment(\.dsAttached, attached ? DSAttached(edge: .leading, distance: padX) : nil)
                    .dsUnderKeyboard(lowest: lowest).layoutValue(key: DSFloatingPlace.self, value: .start)
            }
            if let floatingCenter {
                floatingCenter.dsFocusMark(.cover).accessibilitySortPriority(3)
                    .dsUnderKeyboard(lowest: lowest).layoutValue(key: DSFloatingPlace.self, value: .center)
            }
            if !isSnackbar && Floating.self != EmptyView.self || hasSide && BesideTabBar.self != EmptyView.self {
                VStack(alignment: .trailing, spacing: theme.space.md) {
                    if !isSnackbar { floating.environment(\.dsAttached, attached ? DSAttached(edge: .trailing, distance: padX) : nil) }
                    if hasSide { besideTabBar }
                }
                .dsFocusMark(.cover).accessibilityElement(children: .contain).accessibilitySortPriority(2)
                .dsUnderKeyboard(lowest: lowest).layoutValue(key: DSFloatingPlace.self, value: .end)
            }
            if let floatingBar {
                DSFloatingRow(bleed: padX) { floatingBar }
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { rowHeight = $0 }
                    .onPreferenceChange(DSHasField.self) { found in Task { @MainActor in rowHasField = found } }
                    .dsFocusMark(.cover).accessibilitySortPriority(1)
                    .dsUnderKeyboard(!rowHasField, lowest: lowest)
                    .modifier(DSRises(isOn: rowHasField, gap: theme.space.sm))
                    .layoutValue(key: DSFloatingPlace.self, value: .bar)
            }
        }
        .dsGlassGroup(gap: theme.space.sm)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { floatingHeight = $0 }
    }

    private func floating(hasSide: Bool, padX: CGFloat) -> some View {
        VStack(alignment: .trailing, spacing: hasPlaces ? theme.space.sm : theme.space.md) {
            if hasPlaces {
                places(hasSide: hasSide, padX: padX)
            } else {
                // A Snackbar goes away by itself.
                if Floating.self == DSSnackbarHost.self {
                    floating
                } else {
                    floating.environment(\.dsAttached, floatingEdge == .attached ? DSAttached(edge: .trailing, distance: padX) : nil)
                        .modifier(DSFloatingPart { floatingHeight = $0 })
                }
                if hasSide { besideTabBar.modifier(DSFloatingPart { sideHeight = $0 }) }
            }
        }
        .environment(\.dsIsInFloatingSlot, true)
        .environment(\.dsOver, .page)
        // Or a control that stands alone would take the frame of the whole slot.
        .accessibilityElement(children: .contain)
        // Any control, the app's own too. The lowest one decides.
        .dsUnderKeyboard(!hasPlaces, lowest: theme.size.controlLg)
        // A message is not covered with the controls it stands among.
        .overlayPreferenceValue(DSSlotMessages.self) { messages in
            GeometryReader { area in
                ForEach(messages) { message in
                    let place = area[message.place]
                    DSSnackbarMessages(state: message.state)
                        // As tall as it needs, and its place follows.
                        .fixedSize(horizontal: false, vertical: true)
                        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { message.state.height = $0 }
                        .frame(width: place.width, height: max(0, place.maxY), alignment: .bottom)
                        // A place counts from the left, an offset towards the end.
                        .offset(x: layoutDirection == .rightToLeft ? area.size.width - place.maxX : place.minX)
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilitySortPriority(1)
        }
    }

    @ViewBuilder private func bottom(padX: CGFloat, hasSide: Bool) -> some View {
        let gap = max(0, theme.space.md - safeBottom)
        let tabBar = theme.component("tabBar"), floats = tabBar.option("container", as: DSTabBarContainer.self) == .floating
        let inset = floats ? tabBar.space("inset") : padX, besideGap = tabBar.space("besideGap")
        if hasSide {
            bottomBar.environment(\.dsHidesTabBar, true).environment(\.dsBarPlacement, DSBarPlacement(overhang: theme.space.lg))
        } else if BesideTabBar.self == EmptyView.self {
            bottomBar.environment(\.dsBarPlacement, DSBarPlacement(margin: inset, bottomGap: gap, overhang: theme.space.lg))
        } else {
            // Over a docked bar, which keeps this much free under it.
            let room = theme.size.controlLg + theme.space.sm * 2 + padX
            DSBarWithButton(gap: floats ? besideGap : nil) {
                bottomBar.environment(\.dsBarPlacement, DSBarPlacement(margin: inset, trailing: floats ? 0 : room, overhang: theme.space.lg))
                // It lies on a docked bar.
                besideTabBar.padding(.trailing, inset).dsOnGlass(!floats && tabBar.isGlass("material", in: glassRoom))
            }
            .dsGlassGroup(gap: besideGap)
            .padding(.bottom, floats ? gap : 0)
        }
    }

    @ViewBuilder private func middle(padX: CGFloat, bottomSpace: CGFloat) -> some View {
        let column = column(bottomSpace: bottomSpace)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, padX)
            .environment(\.dsScreenMargin, padX)
            .environment(\.dsBleed, 0)
        if placement == .fill {
            content.environment(\.dsScreenMargin, nil)
        } else if scrolls {
            ScrollView {
                column.environment(\.dsIsInPage, true).padding(.top, topSpace).padding(.bottom, bottomSpace)
                    .dsKeepsPlace()
                    .onGeometryChange(for: CGRect.self) { $0.frame(in: .dsScreenScroll) } action: { page in
                        let offset = -page.minY
                        if offset > Self.scrollThreshold { isScrolled = true } else if offset <= 0 { isScrolled = false }
                        isFolded = DSLargeTitle.folds(isFolded, offset: offset, page: page.height, room: room, title: largeTitle.height, threshold: Self.scrollThreshold)
                        // Pulled down past its start, the page moves and the colour stays at the edge.
                        if wash != nil { washShift = min(washHeight ?? window.height, max(0, offset)) }
                    }
            }
            .coordinateSpace(.dsScreenScroll)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { room = $0 }
            .scrollDismissesKeyboard(.interactively)
            .overlayPreferenceValue(DSPageFades.self) { fades in
                if fades {
                    Color.clear.overlay(alignment: .bottom) { DSBottomFade() }.ignoresSafeArea(.container, edges: .bottom).allowsHitTesting(false)
                }
            }
            .transformPreference(DSPageFades.self) { $0 = false }
        } else {
            column
        }
    }

    @ViewBuilder private func column(bottomSpace: CGFloat) -> some View {
        if placement == .top, Foot.self == EmptyView.self {
            VStack(alignment: .leading, spacing: 0) { content }
        } else {
            DSPlacedColumn(placement: placement, room: scrolls ? room - topSpace - bottomSpace : 0, gap: theme.space.lg) {
                VStack(alignment: .leading, spacing: 0) { content }
                VStack(alignment: .leading, spacing: 0) { foot }
            }
        }
    }

    private var topSpace: CGFloat {
        (TopBar.self == EmptyView.self ? theme.space.xl : theme.space.md) + (floatingTop == nil || topHeight == 0 ? 0 : topHeight + theme.space.sm)
    }

    /// The last item can scroll clear of a floating control. A Snackbar goes away by itself.
    private func bottomSpace(hasSide: Bool, covered: CGFloat, gap: CGFloat) -> CGFloat {
        let hasButton = Floating.self != EmptyView.self && Floating.self != DSSnackbarHost.self || hasSide && BesideTabBar.self != EmptyView.self
        guard hasButton || hasPlaces else {
            // A foot at the bottom of the screen keeps its distance from the screen's edge, or stands on the home indicator's
            // area where that is taller. The page ends above that area already.
            let isAtTheEdge = placement == .spread && Foot.self != EmptyView.self && covered == 0 && barHeight == 0 && stripHeight == 0
            return isAtTheEdge ? max(0, theme.space.xl - safeBottom) : theme.space.xl
        }
        let height = floatingHeight + (hasSide && !hasPlaces ? sideHeight + (floatingHeight > 0 && sideHeight > 0 ? theme.space.md : 0) : 0)
        let space = max(theme.size.controlLg + theme.space.xxl, height + theme.space.lg + theme.space.xl)
        // The control stands on the bars. The fade behind them, or the keyboard, has taken some of its room or all.
        let rise = room(covered: covered, gap: gap) - barHeight - gap - stripHeight
        // A row that has risen stands on what the page has left.
        let risen = covered > 0 && floatingBar != nil && rowHasField ? rowHeight + theme.space.sm + theme.space.xl : 0
        return max(theme.space.xl, space - rise, risen)
    }
}

/// Rises with the on-screen keyboard, or stays.
private struct DSRises: ViewModifier {
    let isOn: Bool
    let gap: CGFloat

    func body(content: Content) -> some View { content.dsAboveKeyboard(gap: isOn ? gap : -.infinity) }
}

/// The page's end behind a floating Tab Bar and everything beside it, in the page's own colour.
private struct DSPageFade: View {
    /// Above the bar.
    let reach: CGFloat
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenColor) private var screenColor

    var body: some View {
        let color = screenColor ?? theme.component("screenScaffold").color("fill"), most = color.opacity(0.9)
        VStack(spacing: 0) {
            LinearGradient(colors: [color.opacity(0), most], startPoint: .top, endPoint: .bottom).frame(height: reach)
            LinearGradient(colors: [most, color], startPoint: .top, endPoint: .bottom)
        }
        .padding(.top, -reach)
        .ignoresSafeArea(edges: [.bottom, .horizontal])
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// A Tab Bar and the button at its end: beside it with a `gap`, over it without one.
private struct DSBarWithButton: Layout {
    let gap: CGFloat?

    private func bar(_ width: CGFloat?, _ subviews: Subviews) -> ProposedViewSize {
        let button = subviews.dropFirst().first?.sizeThatFits(.unspecified).width ?? 0
        return ProposedViewSize(width: width.map { max(0, $0 - (gap.map { $0 + button } ?? 0)) }, height: nil)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard let first = subviews.first else { return .zero }
        let size = first.sizeThatFits(bar(proposal.width, subviews)), button = subviews.dropFirst().first?.sizeThatFits(.unspecified) ?? .zero
        return CGSize(width: proposal.width ?? size.width + (gap.map { $0 + button.width } ?? 0), height: gap == nil ? size.height : max(size.height, button.height))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: CGPoint(x: bounds.minX, y: bounds.midY), anchor: .leading, proposal: bar(bounds.width, subviews))
        subviews.dropFirst().first?.place(at: CGPoint(x: bounds.maxX, y: bounds.midY), anchor: .trailing, proposal: .unspecified)
    }
}

/// 320 units, 240, or as far as the screen is tall.
public enum DSScreenScaffoldWashReach: String, CaseIterable, Sendable { case regular, short, page }
public enum DSScreenScaffoldPlacement: String, CaseIterable, Sendable { case top, center, spread, fill }

/// How wide a window is, or the part of it a Screen Scaffold has.
public enum DSWindowWidth: String, CaseIterable, Sendable {
    /// Under 600 units.
    case compact
    case medium
    /// From 840 units.
    case expanded

    public init(_ width: CGFloat) { self = width < 600 ? .compact : width < 840 ? .medium : .expanded }
}

/// The content and the foot of a page, in `room` when they are shorter. Taller ones start at the top.
struct DSPlacedColumn: Layout {
    let placement: DSScreenScaffoldPlacement
    let room: CGFloat
    let gap: CGFloat

    private func heights(_ subviews: Subviews, width: CGFloat?) -> (content: CGFloat, foot: CGFloat, all: CGFloat) {
        let heights = subviews.map { $0.sizeThatFits(ProposedViewSize(width: width, height: nil)).height }
        // An empty foot, or one whose notice is gone, takes no gap either.
        return (heights[0], heights[1], heights[0] + (heights[1] > 0 ? gap + heights[1] : 0))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        return CGSize(width: width, height: max(heights(subviews, width: width).all, placement == .top ? 0 : room))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let heights = heights(subviews, width: bounds.width), spare = bounds.height - heights.all
        let top = bounds.minY + (placement == .center ? spare / 2 : 0)
        let foot = top + heights.all - heights.foot + (placement == .spread ? spare : 0)
        subviews[0].place(at: CGPoint(x: bounds.minX, y: top), proposal: ProposedViewSize(width: bounds.width, height: heights.content))
        subviews[1].place(at: CGPoint(x: bounds.minX, y: foot), proposal: ProposedViewSize(width: bounds.width, height: heights.foot))
    }
}

public extension View {
    /// Puts the page margin back inside something that runs from edge to edge, such as a list that scrolls
    /// by itself in a scaffold whose `scrolls` is false.
    ///
    /// `margin` takes the place of the style's page margin, for a piece of a page inside something else.
    func dsScreenInset(_ margin: CGFloat? = nil) -> some View { modifier(DSScreenInset(own: margin)) }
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

/// A button over the content.
private struct DSFloatingPart: ViewModifier {
    let onHeight: (CGFloat) -> Void

    func body(content: Content) -> some View {
        content.dsFocusMark(.cover).onGeometryChange(for: CGFloat.self) { $0.size.height } action: { onHeight($0) }
    }
}

private struct DSScreenInset: ViewModifier {
    let own: CGFloat?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPageMargin) private var pageMargin

    func body(content: Content) -> some View {
        let margin = own ?? pageMargin ?? theme.component("screenScaffold").space("padX")
        content
            .environment(\.dsBleed, 0)
            .environment(\.dsScreenMargin, margin)
            .padding(.horizontal, margin)
    }
}

/// Where a bar stands on its screen, and the room a floating one keeps around itself. Nothing outside a scaffold.
struct DSBarPlacement {
    var margin: CGFloat = 0
    /// The room at the end when a button stands there.
    var trailing: CGFloat?
    var bottomGap: CGFloat = 0
    /// How far docked glass runs on below the screen, which leaves the rim of its bottom edge out of sight.
    var overhang: CGFloat = 0
}

extension EnvironmentValues {
    /// Whether the content of the scaffold around has moved under its Top Bar.
    @Entry var dsScreenIsScrolled = false
    /// Where a Top Bar says how tall its large title is.
    @Entry var dsLargeTitle: DSLargeTitle?
    /// Whether the page is scrolled and the large title stays all the same.
    @Entry var dsKeepsLargeTitle = false
    @Entry var dsScreenHasWash = false
    /// The page margin of the scaffold around. Nil outside its content.
    @Entry var dsScreenMargin: CGFloat?
    /// The page margin of a scaffold whose look has one of its own, also for its bars. Nil for the style's.
    @Entry var dsPageMargin: CGFloat?
    /// How far this view reaches past the page margin. Scrolling content keeps that much inside.
    @Entry var dsBleed: CGFloat = 0
    @Entry var dsBarPlacement = DSBarPlacement()
    @Entry var dsIsInFloatingSlot = false
    /// The window of the scaffold whose side this is. Nil elsewhere.
    @Entry var dsWindow: DSWindowWidth?
    /// Whether a scaffold around draws its side.
    @Entry var dsHasSide = false
    @Entry var dsHidesTabBar = false
}

/// What a part of a page needs to know to reach the top of the screen.
struct DSPageRoom: Equatable {
    /// The page, up to all edges of the screen.
    var window: CGSize
    /// What the status bar covers of the page, and the page's own padding under it.
    var top, padding: CGFloat
}

extension EnvironmentValues {
    /// Nil outside the content of a Screen Scaffold.
    @Entry var dsPageRoom: DSPageRoom?
}

/// A bar that a part of the page keeps at its top.
struct DSPinnedBar: PreferenceKey {
    struct Bar { let view: AnyView }
    static var defaultValue: Bar? { nil }
    static func reduce(value: inout Bar?, nextValue: () -> Bar?) { value = value ?? nextValue() }
}

extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var dsScreenScroll: NamedCoordinateSpace { .named("dsScreenScroll") }
}

/// The large title of a Screen Scaffold's bar. It leaves its height to the page when it folds. A page that is only a little too
/// long would fit then, go back to its start and unfold the title again, and nobody would see its end. So there it stays.
@MainActor final class DSLargeTitle {
    var height: CGFloat = 0

    /// - Parameters:
    ///   - offset: How far the page is scrolled.
    ///   - room: The height that shows of the page now.
    ///   - title: What the title takes from that until it folds.
    nonisolated static func folds(_ isFolded: Bool, offset: CGFloat, page: CGFloat, room: CGFloat, title: CGFloat, threshold: CGFloat) -> Bool {
        if offset <= 0 { return false }
        return isFolded || offset > threshold && page - room - title > threshold
    }
}
