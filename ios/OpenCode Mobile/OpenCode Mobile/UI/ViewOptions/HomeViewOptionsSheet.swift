import SwiftUI

extension View {
    /// Home's View options (#1250): how Home lists sessions. Home's ⋯ menu and Settings › Home
    /// open the same sheet. Picker rows open their choices as a page of this sheet, with Back in
    /// the header.
    func homeViewOptionsSheet(isPresented: Binding<Bool>) -> some View {
        modifier(HomeViewOptionsSheet(isPresented: isPresented))
    }
}

private struct HomeViewOptionsSheet: ViewModifier {
    enum Page: Equatable {
        case options
        case homeStyle
        case recentWindow
        case sessionRows
    }

    @Binding var isPresented: Bool
    @State private var page: Page = .options
    @State private var preferences = HomeDisplayPreferences.shared

    private let screenId = ProductAnalytics.Screen.homeViewOptions

    func body(content: Content) -> some View {
        content
            .openCodeBottomSheet(
                isPresented: $isPresented,
                title: title,
                leadingAction: page == .options ? nil : OpenCodeBottomSheetHeaderAction(
                    icon: .arrowBack,
                    accessibilityLabel: "top_bar.back",
                    accessibilityIdentifier: "viewOptionsBack",
                    action: back
                ),
                scrollTargetID: page == .recentWindow
                    ? RecentWindowOptions.scrollTargetID(preferences.recentWindowHours)
                    : nil
            ) {
                switch page {
                case .options: options
                case .homeStyle: homeStyleChoices
                case .recentWindow: RecentWindowOptions(screenId: screenId, onSelect: { page = .options })
                case .sessionRows: sessionRowChoices
                }
            }
            .onChange(of: isPresented) { _, presented in
                guard presented else { return }
                page = .options
                ProductAnalytics.logScreenView(
                    screenId: screenId,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
            }
    }

    private var title: OpenCodeText {
        switch page {
        case .options: "view_options.title"
        case .homeStyle: "settings.home_style.title"
        case .recentWindow: "settings.recent_window.title"
        case .sessionRows: "settings.session_rows.title"
        }
    }

    private func back() {
        if page == .recentWindow {
            // Back without a choice; a choice returns to the options page on its own.
            log(ProductAnalytics.Action.recentWindowDismiss)
        }
        page = .options
    }

    @ViewBuilder
    private var options: some View {
        ForEach(HomeViewOptionsRow.rows, id: \.self) { row in
            switch row {
            case .homeStyle:
                OpenCodeListItem(
                    title: "settings.home_style.title",
                    subtitle: preferences.homeStyle.settingsTitle,
                    startDecorator: .icon(.clock, accessibilityLabel: "settings.home_style.title"),
                    accessory: .disclosure,
                    action: { page = .homeStyle }
                )
                .accessibilityIdentifier("settingsHomeStyle")
            case .recentWindow:
                OpenCodeListItem(
                    title: "settings.recent_window.title",
                    subtitle: RecentWindowLabel.long(preferences.recentWindowHours),
                    startDecorator: .icon(.list, accessibilityLabel: "settings.recent_window.title"),
                    accessory: .disclosure,
                    action: {
                        log(ProductAnalytics.Action.settingsOpenRecentWindowPicker)
                        ProductAnalytics.logScreenView(
                            screenId: ProductAnalytics.Screen.settingsRecentWindowPicker,
                            presentation: ProductAnalytics.Presentation.sheet,
                            trigger: ProductAnalytics.Trigger.present
                        )
                        page = .recentWindow
                    }
                )
                .accessibilityIdentifier("settingsRecentWindow")
            case .sessionRows:
                OpenCodeListItem(
                    title: "settings.session_rows.title",
                    subtitle: preferences.sessionRowStyle.settingsTitle,
                    startDecorator: .icon(.list, accessibilityLabel: "settings.session_rows.title"),
                    accessory: .disclosure,
                    action: {
                        log(ProductAnalytics.Action.settingsOpenSessionRowsPicker)
                        page = .sessionRows
                    }
                )
                .accessibilityIdentifier("settingsSessionRows")
            case .worktrees:
                OpenCodeListItem(
                    title: "settings.worktrees.title",
                    subtitle: "settings.worktrees.subtitle",
                    textFlow: .wrapped,
                    startDecorator: .icon(.callSplit, accessibilityLabel: "settings.worktrees.title"),
                    accessory: .toggle(
                        isOn: Binding(
                            get: { preferences.showsWorktrees },
                            set: { newValue in
                                log(ProductAnalytics.Action.settingsToggleWorktrees)
                                preferences.setShowsWorktrees(newValue)
                            }
                        ),
                        accessibilityLabel: "settings.worktrees.title"
                    )
                )
                .accessibilityIdentifier("settingsWorktreesToggle")
            case .shortPaths:
                OpenCodeListItem(
                    title: "settings.hide_user_directory.title",
                    subtitle: "settings.hide_user_directory.subtitle",
                    textFlow: .wrapped,
                    startDecorator: .icon(.folder, accessibilityLabel: "settings.hide_user_directory.title"),
                    accessory: .toggle(
                        isOn: Binding(
                            get: { preferences.hideUserDirectoryPrefix },
                            set: { newValue in
                                log(ProductAnalytics.Action.settingsToggleHideUserDirectory)
                                preferences.setHideUserDirectoryPrefix(newValue)
                            }
                        ),
                        accessibilityLabel: "settings.hide_user_directory.title"
                    )
                )
                .accessibilityIdentifier("viewOptionsShortPaths")
            case .textSize:
                AppTextSizeSlider(region: .homeList, label: "view_options.text_size", screenId: screenId)
                    .openCodeBottomSheetContentInset()
                    .padding(.vertical, 8)
            }
        }
    }

    @ViewBuilder
    private var homeStyleChoices: some View {
        ForEach(HomeStyle.allCases, id: \.self) { style in
            OpenCodeBottomSheetEntry(
                title: style.settingsTitle,
                subtitle: style.settingsSubtitle,
                selected: style == preferences.homeStyle,
                tag: style.settingsTag,
                action: {
                    preferences.setHomeStyle(style)
                    page = .options
                }
            )
        }
    }

    @ViewBuilder
    private var sessionRowChoices: some View {
        ForEach(HomeSessionRowStyle.allCases, id: \.self) { style in
            OpenCodeBottomSheetEntry(
                title: style.settingsTitle,
                subtitle: style.settingsSubtitle,
                selected: style == preferences.sessionRowStyle,
                action: {
                    ProductAnalytics.logUserAction(
                        screenId: screenId,
                        actionId: ProductAnalytics.Action.settingsSessionRows,
                        parameters: [ProductAnalytics.Param.mode: style.wireValue]
                    )
                    preferences.setSessionRowStyle(style)
                    page = .options
                }
            )
        }
    }

    private func log(_ actionId: String) {
        ProductAnalytics.logUserAction(screenId: screenId, actionId: actionId)
    }
}
