import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension SampleScreen {
    var summary: String {
        switch self {
        case .signIn: "A form with an error, a notice and two ways in."
        case .home: "The first tab: search, filters, cards and a list."
        case .route: "One walk: a picture, numbers, stops and details."
        case .stats: "Numbers, charts, progress and an empty part."
        case .guide: "One long text, written in Markdown, with everything a text can hold."
        case .walks: "A long table with more columns than fit. Tap a header to sort by it."
        case .plan: "A day, a time and stops to put in order."
        case .settings: "Every kind of control on one page."
        case .overlays: "The route screen with one overlay open."
        case .offline: "A path back up, notices in order of urgency, and rows to swipe, hold and pull."
        case .photos: "A grid of pictures that open one by one."
        case .verify: "One field for a code sent by email."
        case .saved: "A list and its page side by side with a rail, or one at a time over a tab bar."
        case .refLinear: "Made for Linear, dark. Dense plain rows under pill tabs."
        case .refSpotify: "Made for Spotify, dark. A cover, round actions, chips and tracks."
        case .refWise: "Made for Wise, light. One card, three actions and a floating bar."
        case .refHex: "Made for Hex, light. One large sentence between two quiet bars."
        case .refSpotifySearch: "Made for Spotify, dark. A quiet search field, artists to follow and rows that scroll sideways."
        case .refSpotifyHome: "Made for Spotify, dark. Picture tiles, one large invitation and a mini player."
        case .refLinearReviews: "Made for Linear, dark. Three groups of one-line rows with their age."
        case .refLinearIssues: "Made for Linear, dark. Two short groups under a tab with a filter."
        case .refWiseRecipients: "Made for Wise, dark. Labelled buttons in the bar, people, and a notice at the foot."
        case .refWiseHome: "Made for Wise, dark. A warning, a balance, account cards and an offer."
        case .refLinearInbox: "Made for Linear, dark. Updates in two lines, one of them swiped open."
        case .refWiseCurrency: "Made for Wise, light. A large title, a search field and one choice from a long list."
        case .refLinearHome: "Made for Linear, dark. The places of a team as a tree that opens and closes."
        case .refWiseInterest: "Made for Wise, light. An amount over a chart of six months."
        }
    }

    /// Captures show the overlay as an app opens it, over the window. `start` is that overlay. Without one the
    /// playground's controls choose it, and `front` shows notices over it.
    @ViewBuilder func view(start: SampleOverlay?, front: ScreenNotices) -> some View {
        switch self {
        case .signIn: SignInScreen()
        case .home: HomeScreen()
        case .route: RouteScreen()
        case .stats: StatsScreen()
        case .guide: GuideScreen()
        case .walks: WalksScreen()
        case .plan: PlanScreen()
        case .settings: SettingsScreen()
        case .overlays: if let start { RouteScreen(start: start) } else { OverlaysScreen(front: front) }
        case .refLinear: ProjectScreen()
        case .refSpotify: PlaylistScreen()
        case .refWise: CardsScreen()
        case .refHex: TalkScreen()
        case .refSpotifySearch: MusicSearchScreen()
        case .refSpotifyHome: MusicHomeScreen()
        case .refLinearReviews: ReviewsScreen()
        case .refLinearIssues: IssuesScreen()
        case .refWiseRecipients: RecipientsScreen()
        case .refWiseHome: MoneyHomeScreen()
        case .offline: OfflineScreen()
        case .photos: PhotosScreen()
        case .verify: VerifyScreen()
        case .saved: SavedScreen()
        case .refLinearInbox: InboxScreen()
        case .refWiseCurrency: CurrencyScreen()
        case .refLinearHome: TeamsScreen()
        case .refWiseInterest: InterestScreen()
        }
    }
}

/// From here on a screen with a wide form shows it, and from `column` on the others stand in the middle.
private enum WindowRoom {
    static let wide: CGFloat = 840
    static let column: CGFloat = 600
    static let phone = CGSize(width: 402, height: 874)
}

/// The screens of one group: the invented app's own, or those that follow the app of a style.
struct ScreensPage: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        GeometryReader { area in
            if area.size.width >= WindowRoom.wide {
                HStack(spacing: 0) {
                    ScrollView { ScreenGroups().toolMargins().padding(.vertical, 16) }
                        .frame(width: 280)
                        .overlay(alignment: .trailing) { Rectangle().fill(ToolColor.line).frame(width: 1) }
                    GroupPage(width: area.size.width - 280)
                }
            } else {
                VStack(spacing: 0) {
                    ScreenGroupSelect().toolMargins().padding(.vertical, 8).frame(maxWidth: .infinity, alignment: .leading).toolLine(.bottom)
                    GroupPage(width: area.size.width)
                }
            }
        }
    }
}

private extension PlaygroundModel {
    /// Shows the group in its style, and says so.
    func open(group: ScreenList.Group) {
        choose(screenGroup: group.id)
        let words = library.style(group.id) == nil ? group.spoken : "\(group.spoken), shown in \(style.name)"
        AccessibilityNotification.Announcement(words).post()
    }
}

/// The groups beside the page, as the component list is drawn.
private struct ScreenGroups: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        VStack(spacing: 0) {
            ForEach(model.screens.groups) { group in
                let isChosen = group.id == model.screenGroup.id
                Button { model.open(group: group) } label: {
                    HStack(spacing: 8) {
                        Text(group.name).tool(isChosen ? .strong : .ui).frame(maxWidth: .infinity, alignment: .leading)
                        Text(group.screens.count.formatted()).tool(.ui, .faint)
                    }
                    .frame(minHeight: ToolSize.touch)
                    .contentShape(Rectangle())
                }
                .buttonStyle(ToolPress(outset: 8))
                .background { if isChosen { RoundedRectangle(cornerRadius: ToolSize.control).fill(ToolColor.fill).padding(.horizontal, -8) } }
                .toolLine(.bottom)
                .accessibilityLabel(group.spoken)
                .accessibilityAddTraits(isChosen ? .isSelected : [])
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Screens of")
    }
}

private struct ScreenGroupSelect: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ToolSelect(
            label: "Screens of", name: "Screens of", choices: model.screens.groups.map { ToolChoice(id: $0.id, name: "\($0.name) · \($0.screens.count)", spoken: $0.spoken) },
            value: model.screenGroup.id
        ) { id in
            if let group = model.screens.groups.first(where: { $0.id == id }) { model.open(group: group) }
        }
        .tint(ToolColor.text)
    }
}

/// The list of one group.
private struct GroupPage: View {
    /// Of the room it has.
    let width: CGFloat
    @Environment(PlaygroundModel.self) private var model

    private var columns: Int { width >= ToolWindow.wide ? 2 : 1 }

    var body: some View {
        let group = model.screenGroup, screens = group.screens.filter { !$0.isWebOnly }
        PageScroll(savedAs: "screens \(group.id)", spacing: 16) {
            VStack(spacing: 0) {
                ForEach(Array(stride(from: 0, to: screens.count, by: columns)), id: \.self) { start in
                    HStack(alignment: .top, spacing: 32) {
                        ForEach(0 ..< columns, id: \.self) { column in
                            if start + column < screens.count { row(screens[start + column]) } else { Color.clear.frame(height: 1) }
                        }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
            .toolMargins()
            if let note = group.webOnlyNote { Text(note).tool(.body, .muted).toolMargins() }
        }
        // Each group has its own place.
        .id(group.id)
    }

    private func row(_ screen: ScreenList.Screen) -> some View {
        Button { model.open(page: .screen(screen.id)) } label: {
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 8) {
                    Text(screen.title).tool(.strong)
                    if screen.hasWideForm {
                        Text("Wide").tool(.caption, .muted).padding(.horizontal, 6).background(ToolColor.fill, in: RoundedRectangle(cornerRadius: 4))
                    }
                }
                Text(SampleScreen(rawValue: screen.id)?.summary ?? "").tool(.caption, .muted)
                if screen.hasWideForm, width < WindowRoom.wide {
                    Text("Its wide form needs a window at least 840 units wide").tool(.caption, .faint)
                }
            }
            .multilineTextAlignment(.leading)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .contentShape(Rectangle())
        }
        .buttonStyle(ToolPress(outset: 8))
        .toolLine(.bottom)
    }
}

/// A sample screen under the playground's controls, which captures leave out.
struct ScreenPage: View {
    let id: String
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @Environment(\.verticalSizeClass) private var height

    /// The notices of what is open on the overlays screen.
    @State private var front = ScreenNotices()
    @State private var width: CGFloat?

    var body: some View {
        let screen = SampleScreen(rawValue: id)
        ZStack {
            if width == nil {
                Color.clear
            } else if let screen {
                let view = screen.view(start: model.isCapturing ? SampleOverlay.picked(in: model) : nil, front: front)
                    // At its end with `@1`.
                    .defaultScrollAnchor(model.startScreenful == 0 ? .topLeading : .bottomLeading)
                    // What a person does on the screen lasts as long as this. A change of style does not touch it.
                    .id(model.screenIdentity)
                // The controls above stay in use while the screen has something open.
                if model.isCapturing, !isInColumn(screen) {
                    view
                } else {
                    view.environment(model)
                        .inStyle()
                        .dsOverlayHost(maxSize: isInColumn(screen) ? WindowRoom.phone : nil) {
                            if !model.isCapturing { bar(screen).environment(model) }
                        } front: {
                            ZStack {
                                frontNotices
                                if isInColumn(screen) { edge }
                            }
                        }
                        .onChange(of: model.screenIdentity) { front = ScreenNotices() }
                }
            } else {
                VStack(spacing: 0) {
                    bar(nil)
                    Text("There is no screen \"\(id)\".").tool(.body, .danger).frame(maxHeight: .infinity)
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .background {
            // All of it is a stage. Round a phone's screen in the middle of a tablet is the playground.
            if screen.map(isInColumn) ?? true { Rectangle().fill(ToolColor.page).ignoresSafeArea() } else { theme.colors.bg.ignoresSafeArea() }
        }
    }

    private func isInColumn(_ screen: SampleScreen) -> Bool { !(model.screens.screen(screen.id)?.hasWideForm ?? false) && width ?? 0 >= WindowRoom.column }

    private var edge: some View {
        Rectangle().strokeBorder(ToolColor.edge).allowsHitTesting(false).accessibilityHidden(true)
    }

    /// Clear of the panel and the page's bars: high over a sheet, low under a dialog.
    private var frontNotices: some View {
        DSSnackbarHost(front.host)
            .padding(.vertical, theme.size.row * 2)
            .frame(maxHeight: .infinity, alignment: SampleOverlay.picked(in: model) == .bottomSheet ? .top : .bottom)
    }

    private func bar(_ screen: SampleScreen?) -> some View {
        ControlBar(hasOneLine: height == .compact || width ?? 0 >= ToolWindow.wide) {
            HStack(spacing: 12) {
                BackButton(title: "Screens", label: "Back to the playground") { model.open(page: nil) }
                if screen == .overlays { overlays }
            }
        } tools: {
            ModeButton()
            ToolButton("Reset", glyph: .refresh) { model.reset() }
        }
        .environment(\.toolMargin, height != .compact && width ?? 0 >= ToolWindow.wide ? 40 : 16)
    }

    /// Choosing the one that is open opens it again.
    private var overlays: some View {
        Menu {
            ForEach(SampleOverlay.allCases, id: \.self) { overlay in Button(overlay.title) { model.pick(overlay: overlay.rawValue) } }
        } label: {
            ToolMenuLabel(SampleOverlay.picked(in: model).title)
                .padding(.horizontal, 10)
                .frame(minHeight: 32)
                .overlay { RoundedRectangle(cornerRadius: ToolSize.control).strokeBorder(ToolColor.edge) }
                .padding(.vertical, 6)
                .contentShape(Rectangle())
        }
        .menuOrder(.fixed)
        .buttonStyle(.plain)
        .padding(.vertical, -6)
        .accessibilityLabel("Overlay")
        .accessibilityValue(SampleOverlay.picked(in: model).title)
    }
}
