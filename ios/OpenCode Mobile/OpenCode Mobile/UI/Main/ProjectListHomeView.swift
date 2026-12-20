import FactoryKit
import SwiftUI

struct ProjectListHomeView: View {
    @State private var viewModel: ProjectListHomeViewModel
    @State private var showSettings = false
    /// The icon editor opened from a server badge in the Servers sheet or a project in Filter by project.
    @State private var iconEditor: ItemIconEditorModel?
    /// Sub-screen Settings opens on: Servers from the servers sheet's "Manage in Settings".
    @State private var settingsInitialDetail: SettingsDetail?
    /// Home's View options sheet (#1250), from the ⋯ menu.
    @State private var showViewOptions = false
    @State private var homeMenuPresented = false
    /// Home's stack as typed routes, so a layout flip can find the open session.
    /// The `NavigationStack` itself binds a type-erased `NavigationPath`: a typed
    /// path traps in SwiftUI (`comparisonTypeMismatch`) when the split's nested
    /// detail stack is torn down during a flip.
    @State private var homeRoutes: [HomeRoute] = []
    /// View models of the session routes, by `SessionListItem.navigationID`. Owned
    /// here rather than by the pushed chat so a fold ↔ unfold hands the live view
    /// model to the split detail pane and back.
    @State private var stackedChatViewModels: [String: SessionChatViewModel] = [:]
    @State private var connectionSetupPresentation: ConnectionSetupPresentation?
    @State private var serversRefreshToken = 0
    /// A New session draft's Project sheet opened Add project; it takes the added path.
    @State private var draftAddProjectCallback: (@MainActor (String) -> Void)?
    @State private var showProjectPicker = false
    /// The Recent window picker, opened from an empty Recent (#1217).
    @State private var showRecentWindowPicker = false
    /// Expanded project, Show all and Edit in the project picker; reset on every open.
    @State private var projectPickerState = HomeProjectPickerState()
    @State private var homeDisplayPreferences = HomeDisplayPreferences.shared
    /// Each server keeps its own project scope: a server with one project must not narrow the
    /// next server's Home to that project, and switching back restores where the user was.
    @State private var scopeByServer: [String: String] = [:]
    private var selectedSessionFilterId: String {
        get { scopeByServer[viewModel.uiState.servers.active?.id ?? ""] ?? SessionListFilterTab.allId }
        nonmutating set { scopeByServer[viewModel.uiState.servers.active?.id ?? ""] = newValue }
    }
    /// Filter of the All sessions screen (#1217): All or a project key. Set from Home's filter on
    /// each push and never written back to it.
    @State private var allSessionsFilterId = HomeScope.allID
    /// Trailing-pane chat in the regular-width split view. Unused on compact.
    @State private var splitSelection: SplitSessionSelection?
    /// Session ids from the last fully loaded Home list; detects a selected session disappearing.
    @State private var lastLoadedSessions: HomeLoadedSessions?
    /// Sessions as rendered in the list under the current filter, top to bottom.
    /// Drives Next/Previous Session.
    @State private var displayedSessions: [SessionListSession] = []
    /// Bumped when a keyboard shortcut selects a row so the list scrolls it into view.
    @State private var revealSelectedSessionToken = 0
    /// Height of the list's floating dock; Home's snackbar sits above it.
    @State private var homeDockHeight: CGFloat = 0
    /// The split's sidebar control, so ⌘F can reopen a collapsed sidebar to show search.
    @State private var splitSidebar = HomeSplitSidebarHandle()
    /// What's new sheet (#1027): shown once over an idle Home after an update.
    @State private var whatsNew = WhatsNewSheetModel()
    @State private var appLockState = AppLockState.shared
    /// Notification taps (#1171).
    @State private var pushNavigation = PushNavigation.shared
    /// A tap for another server: opened once Home shows that server.
    @State private var pushOpen = PushOpenSequence()
    @Environment(\.scenePhase) private var scenePhase
    var splitGate = OpenCodeSplitLayoutGate()
    @Binding private var presentConnectionSetupOnAppear: Bool

    init(
        viewModel: ProjectListHomeViewModel,
        presentConnectionSetupOnAppear: Binding<Bool> = .constant(false)
    ) {
        _viewModel = State(initialValue: viewModel)
        _presentConnectionSetupOnAppear = presentConnectionSetupOnAppear
    }

    var body: some View {
        NavigationStack(path: homeNavigationPath) {
            Group {
                if isSplitLayout {
                    OpenCodeSplitPane(
                        screen: .home,
                        onCollapsedChange: { _ in
                            ProductAnalytics.logUserAction(
                                screenId: ProductAnalytics.Screen.home,
                                actionId: ProductAnalytics.Action.splitPaneToggleSidebar
                            )
                        }
                    ) {
                        homePane
                    } trailing: { control in
                        homeDetailPane(control)
                    }
                } else {
                    homePane
                }
            }
            // ⌘N, ⌘, and ⌘1–9 (#869). Closures read live Home state when they fire.
            .openCodeKeyboardShortcut(.newSession, action: acceptsNewSessionShortcut ? { newSessionFromKeyboard() } : nil)
            .openCodeKeyboardShortcut(.settings, action: acceptsHomeShortcuts ? { openSettings() } : nil)
            .openCodeKeyboardShortcut(.searchSessions, action: acceptsSearchShortcut ? { openSearch() } : nil)
            .openCodeProjectShortcuts(
                titles: liveProjectTabs.map(\.dockTitle),
                select: acceptsHomeShortcuts ? { index in selectProjectFromKeyboard(index) } : nil
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(OpenCodeColors.backgroundBase)
            // Custom OpenCodeTopBar owns chrome; keep the system bar out of this stack
            // so pushes do not animate in the Liquid Glass back button.
            .toolbar(.hidden, for: .navigationBar)
            .onPreferenceChange(SessionListDockHeightKey.self) { height in
                guard abs(homeDockHeight - height) > 0.5 else { return }
                homeDockHeight = height
            }
            .overlay(alignment: .bottom) {
                OpenCodeSnackbarHost(
                    // All sessions shows the snackbar over itself while it is on top.
                    message: homeRoutes.last == .allSessions ? nil : viewModel.uiState.snackbar,
                    onDismissed: {
                        viewModel.consumeProjectRemovalSnackbar()
                    },
                    onAction: { message in viewModel.onSnackbarAction(message) }
                )
                // Above the floating dock (Add project, New session) while Home's list shows.
                .padding(.bottom, snackbarDockLift)
            }
            .navigationDestination(isPresented: $showSettings) {
                SettingsView(
                    onAddServer: { presentConnectionSetup(mode: .add) },
                    onEditProfile: { profile in
                        connectionSetupPresentation = ConnectionSetupPresentation(
                            initialProfile: profile,
                            mode: .edit
                        )
                    },
                    serversRefreshToken: serversRefreshToken,
                    initialDetail: settingsInitialDetail
                )
            }
            .navigationDestination(for: HomeRoute.self) { route in
                switch route {
                case let .session(session):
                    SessionChatView(session: session, viewModel: stackedChatViewModels[session.navigationID])
                case .terminalsCatalog:
                    TerminalsCatalogView { worktree, projectTitle, ptyId in
                        homeRoutes.append(
                            .terminal(TerminalRoute(worktree: worktree, projectTitle: projectTitle, ptyId: ptyId))
                        )
                    }
                case let .terminal(terminal):
                    TerminalView(
                        worktree: terminal.worktree,
                        projectTitle: terminal.projectTitle,
                        ptyId: terminal.ptyId
                    )
                case let .archivedSessions(scopeID):
                    ArchivedSessionsView(scopeID: scopeID) { session in
                        openSession(session)
                    }
                case .allSessions:
                    allSessionsScreen
                case .worktrees:
                    WorktreesView(
                        feed: viewModel.homeWorktreesFeed,
                        homeShowsWorktrees: homeDisplayPreferences.showsWorktrees,
                        onOpenSession: { session in openSession(session) }
                    )
                }
            }
            .task {
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.home,
                    presentation: ProductAnalytics.Presentation.route
                )
                let decision = ConnectionSetupOnAppear.consume(presentConnectionSetupOnAppear)
                presentConnectionSetupOnAppear = decision.pending
                if decision.shouldPresent {
                    presentConnectionSetup()
                }
                await viewModel.refresh()
            }
            .onChange(of: viewModel.uiState.pendingSessionOpen) { _, _ in
                if let session = viewModel.uiState.pendingSessionOpen {
                    openSession(session)
                    viewModel.consumePendingSessionOpen()
                }
            }
            .onChange(of: isSplitLayout) { _, split in
                carryNavigationAcrossLayoutFlip(toSplit: split)
            }
            .onChange(of: homeRoutes) { _, routes in
                // Popped chats release their view models.
                let open = Set(routes.compactMap { $0.session?.navigationID })
                stackedChatViewModels = stackedChatViewModels.filter { open.contains($0.key) }
                // A popped All sessions ends its search.
                if !routes.contains(.allSessions), allSessionsSearch.isPresented {
                    allSessionsSearch.close()
                }
            }
            .onChange(of: viewModel.uiState.servers.active?.id) { _, activeID in
                // The next server's Home painted in this same step: the previous one fades out over it.
                ServerSwitchSnapshot.shared.release(animated: true)
                // Clear All Data (active profile becomes nil) and profile switches
                // drop every session the trailing pane could be showing.
                selectedSession = nil
                lastLoadedSessions = nil
                sessionSearch.close()
                closeAllSessions()
                // A notification tap that switched servers opens its session once the switch landed.
                if let request = pushOpen.activeServerChanged(to: activeID) {
                    openPushSession(request)
                }
            }
            .onChange(of: pushNavigation.pending, initial: true) { _, _ in
                handlePushOpen()
            }
            .onChange(of: searchHomeWhilePresented) { _, snapshot in
                if let snapshot { sessionSearch.homeChanged(snapshot) }
            }
            .onChange(of: allSessionsSearch.isPresented ? searchHome : nil) { _, snapshot in
                if let snapshot { allSessionsSearch.homeChanged(snapshot) }
            }
            .onChange(of: loadedSessions) { _, current in
                guard let current else { return }
                if let selectedSession,
                   HomeSplitSelection.wasRemoved(
                       selectedID: selectedSession.id,
                       previous: lastLoadedSessions,
                       current: current
                   )
                {
                    // Deleted (here or on another device) while open in the trailing pane.
                    self.selectedSession = nil
                }
                lastLoadedSessions = current
            }
            .onChange(of: homeWorktreesSnapshot, initial: true) { _, snapshot in
                viewModel.homeWorktreesFeed.publish(snapshot)
            }
            .onChange(of: viewModel.uiState.pendingScopeRequest?.filterID) { _, worktree in
                if let worktree {
                    if viewModel.uiState.pendingScopeRequest?.overridesAll == true
                        || selectedSessionFilterId != SessionListFilterTab.allId
                    {
                        selectedSessionFilterId = worktree
                    }
                    viewModel.consumePendingSelectedFilter()
                }
            }
            .onChange(of: isHomeVisible) { _, visible in
                if visible {
                    viewModel.onHomeRevealed()
                } else {
                    viewModel.markHomeHidden()
                }
            }
            .onAppear {
                if isHomeVisible {
                    viewModel.onHomeRevealed()
                }
            }
            .homeViewOptionsSheet(isPresented: $showViewOptions)
            .openCodeBottomSheet(
                isPresented: addProjectPresentedBinding,
                title: "add_project.title",
                height: .fitContent
            ) {
                AddProjectSuggestions(
                    sheet: viewModel.uiState.addProject.sheet,
                    onSelectSuggestion: { path in Task { await viewModel.selectAddProjectSuggestion(path: path) } },
                    onBrowse: viewModel.browseAddProjectFolders,
                    onRetry: { Task { await viewModel.retryAddProjectListing() } }
                )
            }
            .fullScreenCover(isPresented: addProjectBrowsingBinding) {
                AddProjectBrowser(
                    sheet: viewModel.uiState.addProject.sheet,
                    onBack: viewModel.closeAddProjectBrowser,
                    onFieldChange: viewModel.updateAddProjectField,
                    onSubmitField: { Task { await viewModel.submitAddProjectField() } },
                    onUp: { Task { await viewModel.addProjectUp() } },
                    onSelectRoot: { path in Task { await viewModel.selectAddProjectRoot(path: path) } },
                    onOpenFolder: { path in Task { await viewModel.openAddProjectFolder(path: path) } },
                    onRowAppeared: { path in viewModel.addProjectFolderRowAppeared(path: path) },
                    onRowDisappeared: { path in viewModel.addProjectFolderRowDisappeared(path: path) },
                    onAdd: { Task { await viewModel.confirmAddProject() } },
                    onRetry: { Task { await viewModel.retryAddProjectListing() } }
                )
            }
            // .dismiss would suit this list better; .keep preserves today's
            // behavior until #680 revisits it.
            .openCodeBottomSheet(
                isPresented: projectPickerBinding,
                title: "home.filter_sheet.title",
                trailingAction: projectPickerEditAction,
                height: .half,
                keyboard: .keep
            ) {
                SessionListProjectPickerRows(
                    rows: projectPickerRows,
                    isEditing: projectPickerState.isEditing,
                    onSelect: { filterId in
                        ProductAnalytics.logUserAction(
                            screenId: ProductAnalytics.Screen.homeFilterProjectPicker,
                            actionId: ProductAnalytics.Action.homeSelectSessionFilter
                        )
                        selectedSessionFilterId = filterId
                        showProjectPicker = false
                    },
                    onToggleExpanded: { projectKey in
                        withAnimation(.easeInOut(duration: 0.2)) {
                            projectPickerState.toggleExpanded(projectKey)
                        }
                    },
                    onToggleShowAll: { projectKey in
                        withAnimation(.easeInOut(duration: 0.2)) {
                            projectPickerState.toggleShowAll(projectKey)
                        }
                    },
                    onRemoveProject: { projectKey in
                        viewModel.requestRemoveProject(worktree: projectKey)
                    },
                    onEditProjectIcon: { tabID in openProjectIconEditor(tabID: tabID) },
                    onReorderProjects: { projectKeys in
                        let byKey: [String: [String]] = Dictionary(
                            viewModel.uiState.projects.map { ($0.key, $0.memberPaths) },
                            uniquingKeysWith: { first, _ in first }
                        )
                        viewModel.reorderProjects(worktrees: projectKeys.flatMap { byKey[$0] ?? [] })
                    }
                )
            }
            .openCodeBottomSheet(
                isPresented: serversSheetBinding,
                title: "servers.title"
            ) {
                VStack(alignment: .leading, spacing: 0) {
                    if let active = viewModel.uiState.servers.active {
                        OpenCodeSectionHeader(title: "home.servers_sheet.using_now")
                        OpenCodeListItem(
                            title: .verbatim(active.displayName),
                            subtitle: .verbatim(active.baseURL.trimmingCharacters(in: CharacterSet(charactersIn: "/"))),
                            status: ConnectionProfileListMeta.status(
                                active,
                                isActive: true,
                                signInFailed: viewModel.uiState.activeServerSignInFailed
                            ),
                            caption: .verbatim(ifPresent: ConnectionProfileListMeta.caption(active, isActive: true)),
                            style: .card,
                            startDecorator: .badge(serverBadge(active), editable: true),
                            startDecoratorAction: serverIconAction(active),
                            action: { viewModel.dismissServersSheet() },
                            footer: viewModel.uiState.activeServerSignInFailed ? AnyView(serversSheetRepairFooter) : nil
                        )
                    }
                    if !viewModel.uiState.servers.others.isEmpty {
                        OpenCodeSectionHeader(title: "home.servers_sheet.switch_to")
                        ForEach(viewModel.uiState.servers.others, id: \.id) { profile in
                            OpenCodeListItem(
                                title: .verbatim(profile.displayName),
                                subtitle: .verbatim(ConnectionProfileIdentity.hostLabel(profile.baseURL)),
                                status: ConnectionProfileListMeta.status(profile, isActive: false),
                                caption: .verbatim(ifPresent: ConnectionProfileListMeta.caption(profile, isActive: false)),
                                startDecorator: .badge(serverBadge(profile), editable: true),
                                startDecoratorAction: serverIconAction(profile),
                                action: {
                                    // The screen as it is now stays on top until the next server's
                                    // Home paints, then fades out over it.
                                    ServerSwitchSnapshot.shared.capture()
                                    withAnimation(.easeInOut(duration: 0.18)) {
                                        viewModel.switchProfile(id: profile.id)
                                        homeRoutes = []
                                        selectedSession = nil
                                    }
                                }
                            )
                        }
                    }
                }
                .padding(.horizontal, 16)
            } pinnedBottom: {
                VStack(spacing: 8) {
                    OpenCodeButton(variant: .fullWidthText(title: "servers.add")) {
                        viewModel.dismissServersSheet()
                        presentConnectionSetup(mode: .add)
                    }
                    OpenCodeButton(variant: .fullWidthText(title: "home.servers_sheet.manage"), contrast: .low) {
                        viewModel.dismissServersSheet()
                        settingsInitialDetail = .servers
                        showSettings = true
                    }
                }
            }
            .itemIconEditorSheet(model: $iconEditor)
            .openCodeBottomSheet(
                isPresented: sessionActionsSheetBinding,
                title: "home.session_actions.title"
            ) {
                // Recents (#1217): Mark as read, then the Recents entry, first as on Android.
                if viewModel.uiState.sessionActions.canMarkRead {
                    OpenCodeBottomSheetEntry(
                        title: SessionListRecentsCopy.markAsRead,
                        startDecorator: .icon(.check),
                        action: { viewModel.chooseSessionMarkRead() }
                    )
                }
                switch viewModel.uiState.sessionActions.recentsAction {
                case .remove:
                    // An active session stays in Recents: shown disabled with the reason, not hidden.
                    let blocked = viewModel.uiState.sessionActions.recentsRemovalBlocked
                    OpenCodeBottomSheetEntry(
                        title: SessionListRecentsCopy.remove,
                        subtitle: blocked.map(SessionListRecentsCopy.staysInRecents),
                        enabled: blocked == nil,
                        startDecorator: .icon(.close),
                        action: { viewModel.chooseSessionRecentsAction() }
                    )
                case .show:
                    // Explains the All sessions row mark it clears.
                    OpenCodeBottomSheetEntry(
                        title: "recents.show_in_recents",
                        subtitle: SessionListRecentsCopy.removedLabel,
                        startDecorator: .icon(.clock),
                        action: { viewModel.chooseSessionRecentsAction() }
                    )
                case nil:
                    EmptyView()
                }
                OpenCodeBottomSheetEntry(
                    title: "home.session_actions.rename",
                    startDecorator: .icon(.edit),
                    action: { viewModel.openSessionRename() }
                )
                OpenCodeBottomSheetEntry(
                    title: "home.session_actions.fork",
                    startDecorator: .icon(.contentCopy),
                    action: { viewModel.openSessionFork() }
                )
                if viewModel.uiState.sessionActions.canArchive {
                    OpenCodeBottomSheetEntry(
                        title: "home.session_actions.archive",
                        enabled: !viewModel.uiState.sessionActions.actionInFlight,
                        startDecorator: .icon(.archive),
                        action: { Task { await viewModel.archiveSessionAction() } }
                    )
                }
                OpenCodeBottomSheetEntry(
                    title: "common.delete",
                    enabled: !viewModel.uiState.sessionActions.actionInFlight,
                    destructive: true,
                    startDecorator: .icon(.close),
                    action: { viewModel.requestDeleteSessionAction() }
                )
            }
            .fullScreenCover(item: $connectionSetupPresentation) { presentation in
                ConnectionSetupView(
                    viewModel: presentation.viewModel,
                    onDismiss: {
                        connectionSetupPresentation = nil
                        serversRefreshToken += 1
                        Task { await viewModel.refreshServersChrome() }
                    }
                )
                .openCodeTheme()
            }
            .openCodeDialog(
                isPresented: projectRemovalBinding,
                title: "home.remove_project.title",
                subtitle: pendingProjectRemoval.map { project in Self.removeProjectMessage(project.displayName) },
                primaryOption: OpenCodeDialogOption(
                    title: "common.remove",
                    destructive: true
                ) {
                    showProjectPicker = false
                    Task { await viewModel.confirmRemoveProject() }
                },
                secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                    viewModel.dismissProjectRemoval()
                }
            )
            .openCodeDialog(
                isPresented: sessionRenameDialogBinding,
                title: "home.rename.title",
                primaryOption: OpenCodeDialogOption(
                    title: "common.save",
                    enabled: !viewModel.uiState.sessionActions.renameDialog.isSubmitting
                ) {
                    Task { await viewModel.confirmSessionRename() }
                },
                secondaryOption: OpenCodeDialogOption(
                    title: "common.cancel",
                    enabled: !viewModel.uiState.sessionActions.renameDialog.isSubmitting,
                    action: viewModel.cancelSessionRename
                ),
                textField: OpenCodeDialogTextField(
                    text: Binding(
                        get: { viewModel.uiState.sessionActions.renameDialog.draftTitle },
                        set: viewModel.updateSessionRenameDraft
                    ),
                    hint: "home.session_title_hint",
                    enabled: !viewModel.uiState.sessionActions.renameDialog.isSubmitting,
                    errorMessage: viewModel.uiState.sessionActions.renameDialog.errorMessage
                )
            )
            .openCodeDialog(
                isPresented: sessionForkDialogBinding,
                title: "home.fork.title",
                primaryOption: OpenCodeDialogOption(
                    title: "home.fork.confirm",
                    enabled: !viewModel.uiState.sessionActions.forkDialog.isSubmitting
                        && viewModel.uiState.sessionActions.forkDialog.blockedMessage == nil
                ) {
                    Task { await viewModel.confirmSessionFork() }
                },
                secondaryOption: OpenCodeDialogOption(
                    title: "common.cancel",
                    enabled: !viewModel.uiState.sessionActions.forkDialog.isSubmitting,
                    action: viewModel.cancelSessionFork
                ),
                textField: OpenCodeDialogTextField(
                    text: Binding(
                        get: { viewModel.uiState.sessionActions.forkDialog.draftTitle },
                        set: viewModel.updateSessionForkDraft
                    ),
                    hint: "home.session_title_hint",
                    enabled: !viewModel.uiState.sessionActions.forkDialog.isSubmitting,
                    errorMessage: forkDialogError
                )
            )
            .openCodeDialog(
                isPresented: sessionForkResultBinding,
                title: "home.fork_result.title",
                subtitle: Self.forkResultMessage(viewModel.uiState.sessionActions.forkResult.forkedTitle),
                primaryOption: OpenCodeDialogOption(title: "common.open") {
                    viewModel.chooseSessionForkOpen()
                },
                secondaryOption: OpenCodeDialogOption(title: "home.fork_result.stay") {
                    viewModel.chooseSessionForkStay()
                }
            )
            .openCodeDialog(
                isPresented: sessionDeleteConfirmBinding,
                title: "home.delete.title",
                subtitle: viewModel.uiState.sessionActions.target.map { target in Self.deleteSessionMessage(target.title) },
                primaryOption: OpenCodeDialogOption(
                    title: "common.delete",
                    enabled: !viewModel.uiState.sessionActions.actionInFlight,
                    destructive: true
                ) {
                    Task { await viewModel.confirmDeleteSessionAction() }
                },
                secondaryOption: OpenCodeDialogOption(
                    title: "common.cancel",
                    enabled: !viewModel.uiState.sessionActions.actionInFlight,
                    action: viewModel.cancelDeleteSessionAction
                )
            )
            .whatsNewSheet(whatsNew)
            .recentsPromoSheet(
                isPresented: viewModel.uiState.recentsPromoVisible,
                onTry: viewModel.tryRecentsFromPromo,
                onDismiss: viewModel.dismissRecentsPromo
            )
            .task(id: isIdleForWhatsNew) {
                guard isIdleForWhatsNew else { return }
                // Let Home settle first; anything that opens meanwhile cancels this.
                try? await Task.sleep(for: .milliseconds(600))
                guard !Task.isCancelled, isIdleForWhatsNew else { return }
                whatsNew.homeIsIdle()
                // What's new goes first; on a launch with notes the Recents promo waits.
                viewModel.homeIsIdleForRecentsPromo(whatsNewOfferedThisLaunch: whatsNew.offeredThisLaunch)
            }
        }
        // Session Chat's "Move to worktree…" lists the session's project worktrees from Home.
        .environment(\.homeProjects, viewModel.uiState.projects)
        // and refreshes them after it creates one.
        .environment(\.refreshHomeWorktrees, { [viewModel] directory in
            await viewModel.refreshWorktreeInventory(containing: directory)
        })
        // …and tells Home which worktree branches its lists show (#1124).
        .environment(\.showHomeWorktreeBranches, { [viewModel] owner, directories in
            viewModel.showSessionChatBranches(owner: owner, directories)
        })
        // A New session draft's Project sheet adds projects through Home (#1004)…
        .environment(\.homeAddProject, HomeAddProjectAction { onAdded in
            draftAddProjectCallback = onAdded
            Task { await viewModel.showAddProjectSheet() }
        })
        // …and its Worktree sheet shows the running count per checkout.
        .environment(\.homeRunningCounts, homeRunningCounts)
        .onChange(of: viewModel.uiState.lastAddedProject) { _, added in
            guard let added, let callback = draftAddProjectCallback else { return }
            draftAddProjectCallback = nil
            callback(added.path)
        }
    }

    /// Running sessions per canonical checkout.
    private var homeRunningCounts: [String: Int] {
        homeWorktreesSnapshot.sessions
            .filter(\.isRunning)
            .reduce(into: [:]) { counts, session in counts[session.directory, default: 0] += 1 }
    }

    /// The Servers sheet badge's own tap: edit that server's icon. The rest of the row keeps its action.
    private func serverIconAction(_ profile: ConnectionProfile) -> OpenCodeListItemDecoratorAction? {
        guard !profile.id.isEmpty else { return nil }
        return OpenCodeListItemDecoratorAction(accessibilityLabel: "item_icon.edit") {
            iconEditor = ItemIconEditorModel(target: .server(
                profileID: profile.id,
                name: profile.displayName,
                host: ConnectionProfileIdentity.hostLabel(profile.baseURL)
            ))
        }
    }

    /// Filter by project: a project's icon editor, keyed by its primary path on the active server.
    private func openProjectIconEditor(tabID: String) {
        guard let project = viewModel.uiState.projects.first(where: { HomeScope.project($0.key).id == tabID }),
              let active = viewModel.uiState.servers.active,
              !active.id.isEmpty
        else { return }
        iconEditor = ItemIconEditorModel(target: .project(
            profileID: active.id,
            serverName: active.displayName,
            path: project.primaryPath,
            name: project.displayName,
            subtitle: compactHomePath(project.primaryPath, hideUserDirectoryPrefix: true)
        ))
    }

    private var serversSheetBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.servers.sheetVisible },
            set: { visible in
                if !visible { viewModel.dismissServersSheet() }
            }
        )
    }

    private var sessionActionsSheetBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.sessionActions.sheetVisible },
            set: { visible in
                if !visible { viewModel.dismissSessionActions() }
            }
        )
    }

    private var sessionRenameDialogBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.sessionActions.renameDialog.isVisible },
            set: { visible in
                if !visible { viewModel.cancelSessionRename() }
            }
        )
    }

    private var sessionForkDialogBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.sessionActions.forkDialog.isVisible },
            set: { visible in
                if !visible { viewModel.cancelSessionFork() }
            }
        )
    }

    private var sessionForkResultBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.sessionActions.forkResult.isVisible },
            set: { visible in
                if !visible { viewModel.chooseSessionForkStay() }
            }
        )
    }

    private var sessionDeleteConfirmBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.sessionActions.deleteConfirmVisible },
            set: { visible in
                if !visible { viewModel.cancelDeleteSessionAction() }
            }
        )
    }

    private var projectRemovalBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.pendingProjectRemoval != nil },
            set: { visible in
                if !visible {
                    viewModel.dismissProjectRemoval()
                }
            }
        )
    }

    private var pendingProjectRemoval: ProjectRemovalItem? {
        viewModel.uiState.pendingProjectRemoval
    }

    private var isHomeVisible: Bool {
        homeRoutes.isEmpty && !showSettings && scenePhase == .active
    }

    /// How far Home's snackbar rises to clear the list's dock; 0 over a pushed screen or search.
    private var snackbarDockLift: CGFloat {
        homeRoutes.isEmpty && !showSettings && !sessionSearch.isPresented ? homeDockHeight : 0
    }

    /// Home is the visible screen with nothing over it: no connection setup or
    /// onboarding, sheet, dialog, menu, search or App Lock, and no pushed screen
    /// (so not a Session Chat the app opened into).
    private var isIdleForWhatsNew: Bool {
        guard isHomeVisible,
              !appLockState.isLocked,
              connectionSetupPresentation == nil,
              !presentConnectionSetupOnAppear,
              !homeMenuPresented,
              !showProjectPicker,
              !showViewOptions,
              !showRecentWindowPicker,
              !sessionSearch.isPresented,
              !viewModel.uiState.addProject.isPresented,
              !viewModel.uiState.servers.sheetVisible,
              !viewModel.uiState.sessionActions.sheetVisible,
              !viewModel.uiState.sessionActions.renameDialog.isVisible,
              !viewModel.uiState.sessionActions.forkDialog.isVisible,
              !viewModel.uiState.sessionActions.forkResult.isVisible,
              !viewModel.uiState.sessionActions.deleteConfirmVisible,
              !viewModel.uiState.recentsPromoVisible,
              viewModel.uiState.pendingProjectRemoval == nil,
              viewModel.uiState.pendingSessionOpen == nil
        else { return false }
        switch viewModel.uiState.content {
        case .loaded, .empty, .probeFailed: return true
        case .disconnected, .probing, .loading: return false
        }
    }

    private var homeSections: [ProjectSectionItem] {
        if case let .loaded(sections, _, _, _) = viewModel.uiState.content { return sections }
        return []
    }

    /// Home rows, filed under their Home project.
    private var homeSessions: [SessionListSession] {
        homeSections.crossProjectSessionListSessions(
            projects: viewModel.uiState.projects,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees,
            removedDirectories: viewModel.uiState.worktrees.removedDirectories
        )
    }

    /// Home's projects and sessions for the Worktrees screen.
    private var homeWorktreesSnapshot: HomeWorktreesSnapshot {
        HomeWorktreesSnapshot(
            projects: homeSections.isEmpty ? [] : viewModel.uiState.projects,
            sessions: homeSessions.map { session in
                let isRunning: Bool
                switch session.status {
                case .running, .retrying: isRunning = true
                default: isRunning = false
                }
                return HomeWorktreeSession(
                    id: session.id,
                    title: session.title,
                    directory: ServerPathPolicy.canonical(session.directory),
                    isRunning: isRunning
                )
            },
            removableDirectories: viewModel.uiState.worktrees.removableDirectories,
            worktreesLoaded: viewModel.uiState.worktrees.hasListedWorktrees
        )
    }

    private func homeFilterTabs(projects: [HomeProject]) -> [SessionListFilterTab] {
        var loads: [String: SessionListScopeLoad] = [:]
        for project in projects {
            loads[project.key] = SessionListHomeChrome.projectLoad(project, loadStates: viewModel.uiState.projectLoadStates)
        }
        return SessionListHomeChrome.filterTabs(
            projects: projects,
            loads: loads,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees
        )
    }

    /// Every push goes through `homeRoutes`, so the stack only ever shrinks on its
    /// own (Back, swipe, pop to root); mirror that by dropping the popped routes.
    private var homeNavigationPath: Binding<NavigationPath> {
        Binding(
            get: { NavigationPath(homeRoutes) },
            set: { path in
                if path.count < homeRoutes.count {
                    homeRoutes = Array(homeRoutes.prefix(path.count))
                }
            }
        )
    }

    private var isSplitLayout: Bool {
        splitGate.usesSplitLayout
    }

    /// Every session in a fully loaded Home list; nil while loading, disconnected,
    /// or when a project failed to load, so partial lists never clear the selection.
    private var loadedSessions: HomeLoadedSessions? {
        switch viewModel.uiState.content {
        case .empty:
            return HomeLoadedSessions()
        case let .loaded(sections, _, _, _):
            guard sections.allSatisfy({ $0.loadError == nil }) else { return nil }
            return HomeLoadedSessions(sections: sections)
        default:
            return nil
        }
    }

    /// Building the view model with the selection lets the new chat's first frame
    /// render its top bar and composer, so switching sessions crossfades instead of
    /// flashing a full-pane spinner.
    private var selectedSession: SessionListItem? {
        get { splitSelection?.session }
        nonmutating set {
            splitSelection = newValue.map { session in
                SplitSessionSelection(session: session, viewModel: Self.makeChatViewModel(session))
            }
        }
    }

    private func openSession(_ session: SessionListItem) {
        // Opening a session brings it back to Recent (#1217).
        viewModel.noteSessionOpened(sessionId: session.id)
        if isSplitLayout {
            withAnimation(.easeInOut(duration: 0.2)) {
                selectedSession = session
            }
        } else {
            stackedChatViewModels[session.navigationID] = Self.makeChatViewModel(session)
            homeRoutes.append(.session(session))
        }
    }

    /// Opens a tapped notification's server and session (#1171).
    private func handlePushOpen() {
        guard let request = pushNavigation.consume() else { return }
        // A tap or the plugin setup can come from Settings or the server editor; the session
        // opens on Home's stack once those are closed.
        let covered = connectionSetupPresentation != nil || showSettings
        connectionSetupPresentation = nil
        showSettings = false
        Task {
            // The store, not Home's chrome: on a cold launch from the tap, Home has not loaded
            // its servers yet.
            let store = Container.shared.connectionProfileStore()
            let activeID = await store.activeProfile()?.id
            let savedIDs = Set(await store.listProfiles().map(\.id))
            switch pushOpen.start(request, activeProfileID: activeID, savedProfileIDs: savedIDs) {
            case .missing:
                return
            case .active:
                if covered { try? await Task.sleep(for: .milliseconds(450)) }
                openPushSession(request)
            case .switched:
                // Like a pick in the server switcher: the previous server's chats close now, so
                // Back from the notification's session never lands in one of them. The session
                // opens once Home shows the new server (`activeServerChanged`), after it bound.
                homeRoutes = []
                selectedSession = nil
                await Container.shared.connectionSessionCoordinator().switchProfile(id: request.profileID)
            }
        }
    }

    /// Without a session and folder the tap only brings the server's Home forward.
    private func openPushSession(_ request: PushOpenRequest) {
        let openIDs = Set([homeRoutes.last?.session?.id, selectedSession?.id].compactMap { $0 })
        guard let session = PushOpenSequence.session(for: request, openSessionIDs: openIDs) else { return }
        openSession(session)
    }

    private static func makeChatViewModel(_ session: SessionListItem) -> SessionChatViewModel {
        Container.makeSessionChatViewModel(
            sessionID: session.id,
            sessionTitle: session.title,
            worktree: session.worktree
        )
    }

    /// Fold ↔ unfold (or an iPad resize) swapped the stacked and split layouts. The
    /// open chat moves between the stack and the detail pane with its view model, so
    /// the draft, timeline and live subscription carry over. Screens pushed inside
    /// that chat (Changes, Files, child sessions…) belong to the outgoing layout's
    /// stack and close; the chat itself stays open.
    private func carryNavigationAcrossLayoutFlip(toSplit split: Bool) {
        let current = HomeNavigationState(routes: homeRoutes, selection: selectedSession)
        let next = split ? HomeLayoutContinuity.toSplit(current) : HomeLayoutContinuity.toStacked(current)
        guard next != current else { return }
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction) {
            if split {
                splitSelection = next.selection.map { session in
                    SplitSessionSelection(
                        session: session,
                        viewModel: stackedChatViewModels[session.navigationID] ?? Self.makeChatViewModel(session)
                    )
                }
            } else {
                if let splitSelection {
                    stackedChatViewModels[splitSelection.session.navigationID] = splitSelection.viewModel
                }
                splitSelection = nil
            }
            homeRoutes = next.routes
        }
    }

    private var homePane: some View {
        ZStack {
            homeListPane
                .accessibilityHidden(sessionSearch.isPresented)
            if sessionSearch.isPresented {
                SessionSearchView(
                    model: sessionSearch,
                    rowStyle: homeDisplayPreferences.sessionRowStyle,
                    selectedSessionId: isSplitLayout ? selectedSession?.id : nil,
                    onOpen: { session in openListSession(session) },
                    onLongPress: { session in
                        viewModel.onSessionLongPress(
                            sessionId: session.id,
                            title: session.title,
                            worktree: session.directory
                        )
                    }
                )
                // Esc clears the query, then closes, while search is the visible screen.
                .openCodeScreenEscape(isHomeVisible && connectionSetupPresentation == nil ? { sessionSearch.escape() } : nil)
                .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.18), value: sessionSearch.isPresented)
    }

    private var homeListPane: some View {
        let entries = homeMenuEntries
        let markAllVisible = homeMenuPresented ? entries.contains { $0.id == HomeMenu.markAllAsReadID } : nil
        return VStack(spacing: 0) {
            OpenCodeTopBarOverflowHost(isPresented: $homeMenuPresented, entries: entries) {
                OpenCodeTopBar(
                    title: viewModel.uiState.servers.title,
                    subtitleAccessory: showsLiveUpdatesStatus
                        ? .statusDot(viewModel.uiState.liveConnectionStatus.openCodeStatus)
                        : nil,
                    actions: homeTopBarActions,
                    onTitleClick: viewModel.uiState.servers.isSwitcher ? { viewModel.showServersSheet() } : nil,
                    titleMenuExpanded: viewModel.uiState.servers.sheetVisible
                )
            }
            .onChange(of: markAllVisible, initial: true) { _, visible in
                if let visible { viewModel.markAllVisibilityChanged(visible: visible) }
            }
            content
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .id(viewModel.uiState.servers.active?.id ?? "")
                .transition(.opacity)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// "Show all sessions" pushes All sessions, filtered like Home to start with.
    private func openAllSessions() {
        guard !homeRoutes.contains(.allSessions) else { return }
        let filter = liveHomeFilter
        let tabs = filter.tabs
        allSessionsFilterId = AllSessionsFilter.resolvedID(
            AllSessionsFilter.initialID(
                homeScopeId: filter.selectedId,
                projects: filter.projects,
                worktreesEnabled: filter.worktreesEnabled
            ),
            tabs: tabs
        )
        allSessionsSearch.homeChanged(searchHome)
        allSessionsSearch.open(homeScopeId: allSessionsFilterId)
        homeRoutes.append(.allSessions)
    }

    /// Back from All sessions: drops it and whatever was pushed over it.
    private func closeAllSessions() {
        guard let index = homeRoutes.firstIndex(of: .allSessions) else { return }
        homeRoutes = Array(homeRoutes.prefix(index))
    }

    private func selectAllSessionsFilter(_ id: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeSelectSessionFilter
        )
        allSessionsFilterId = id
        allSessionsSearch.selectScope(id)
    }

    /// What Home's list shows for the Home style.
    private var sessionListMode: SessionListMode {
        switch homeDisplayPreferences.homeStyle {
        case .timeLadder: .timeLadder
        case .recents: .recents(
            removals: viewModel.uiState.recentsRemovals,
            clockEpochMs: viewModel.uiState.recentsClockEpochMs
        )
        }
    }

    /// Trailing pane root. Its own stack keeps chat pushes (context, changes,
    /// tool groups, child sessions, terminal) inside the detail pane.
    private func homeDetailPane(_ control: OpenCodeSplitPaneDetailControl) -> some View {
        // ZStack overlays the outgoing and incoming stacks while they crossfade.
        ZStack {
            detailStack(control)
                // A new stack per session drops the previous chat's pushed screens and state.
                .id(selectedSessionNavigationID)
                .transition(.opacity)
        }
        .openCodeKeyboardShortcut(.toggleSidebar, action: homeShortcutsActive ? control.toggle : nil)
        .onChange(of: control.isCollapsed, initial: true) { _, _ in
            splitSidebar.control = control
        }
        .onDisappear { splitSidebar.control = nil }
        .openCodeKeyboardShortcut(
            .nextSession,
            action: homeShortcutsActive && !displayedSessions.isEmpty ? { selectAdjacentSession(.next) } : nil
        )
        .openCodeKeyboardShortcut(
            .previousSession,
            action: homeShortcutsActive && !displayedSessions.isEmpty ? { selectAdjacentSession(.previous) } : nil
        )
    }

    private func detailStack(_ control: OpenCodeSplitPaneDetailControl) -> some View {
        NavigationStack {
            Group {
                if let splitSelection {
                    SessionChatView(
                        session: splitSelection.session,
                        viewModel: splitSelection.viewModel,
                        detailControl: control,
                        onLeaveSession: { self.selectedSession = nil }
                    )
                } else {
                    VStack(spacing: 0) {
                        OpenCodeTopBar(
                            title: "",
                            leading: OpenCodeSplitPane.detailLeading(control, back: {})
                        )
                        OpenCodeEmptyState(
                            title: "home.no_session_selected.title",
                            message: "home.no_session_selected.message",
                            icon: .list
                        )
                        .openCodeReadableColumn()
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(OpenCodeColors.backgroundBase)
                    .toolbar(.hidden, for: .navigationBar)
                }
            }
        }
    }

    /// Settings and Switch Project apply while Home itself (or its split) is the
    /// visible screen.
    private var acceptsHomeShortcuts: Bool {
        isHomeVisible && connectionSetupPresentation == nil
    }

    /// New Session also applies over a chat pushed from Home (same project).
    private var acceptsNewSessionShortcut: Bool {
        scenePhase == .active && !showSettings && connectionSetupPresentation == nil &&
            HomeKeyboardShortcutContext.acceptsNewSession(topRouteIsSession: homeRoutes.last.map { $0.session != nil })
    }

    /// Home's filter state as it is now, for shortcuts that fire later than the render.
    private var liveHomeFilter: (projects: [HomeProject], tabs: [SessionListFilterTab], selectedId: String, worktreesEnabled: Bool) {
        let worktreesEnabled = homeDisplayPreferences.showsWorktrees
        let projects = homeSections.isEmpty ? [] : viewModel.uiState.projects
        let tabs = homeFilterTabs(projects: projects)
        let selectedId = SessionListHomeChrome.resolvedFilterId(
            selectedId: selectedSessionFilterId,
            tabs: tabs,
            projects: projects,
            worktreesEnabled: worktreesEnabled
        )
        return (projects, tabs, selectedId, worktreesEnabled)
    }

    private var liveProjectTabs: [SessionListFilterTab] {
        HomeKeyboardShortcutContext.projectTabs(liveHomeFilter.tabs)
    }

    /// ⌘N: the New session draft in the open chat's checkout, else where the dock's New
    /// session starts. A kept draft wins either way.
    private func newSessionFromKeyboard() {
        // A subagent chat pushed over the open chat would hide the new session.
        NotificationCenter.default.post(name: .openCodeNewSessionFromKeyboard, object: nil)
        let openChat = HomeKeyboardShortcutContext.openChat(
            topRoute: homeRoutes.last?.session,
            splitSelection: isSplitLayout ? selectedSession : nil
        )
        let openChatModel = openChat.flatMap { chat in
            isSplitLayout ? splitSelection?.viewModel : stackedChatViewModels[chat.navigationID]
        }
        // The open chat is the draft already.
        if openChatModel?.isDraft == true { return }
        let filter = liveHomeFilter
        if let directory = HomeKeyboardShortcutContext.newSessionDirectory(
            // A promoted draft may run in a worktree its first send created.
            openChatDirectory: openChatModel?.uiState.directory ?? openChat?.directory,
            openChatWorktree: openChat?.worktree
        ) {
            viewModel.openNewSessionDraft(
                NewSessionDraftStart.fromDirectory(
                    directory,
                    projects: filter.projects,
                    worktreesEnabled: filter.worktreesEnabled
                )
            )
            return
        }
        openNewSessionDraft(projects: filter.projects, selectedFilterId: filter.selectedId, worktreesEnabled: filter.worktreesEnabled)
    }

    /// The dock's New session (and ⌘N on Home): the filter's project or worktree; in All, the
    /// place of the most recent session.
    private func openNewSessionDraft(projects: [HomeProject], selectedFilterId: String, worktreesEnabled: Bool) {
        guard let start = NewSessionDraftStart.fromHome(
            projects: projects,
            selectedFilterId: selectedFilterId,
            worktreesEnabled: worktreesEnabled,
            recentSessions: homeSessions.map { session in
                NewSessionRecentSession(
                    projectKey: session.worktree,
                    directory: session.directory,
                    updatedAtEpochMs: session.updatedAtEpochMs
                )
            }
        ) else { return }
        viewModel.openNewSessionDraft(start)
    }

    private var sessionSearch: SessionSearchModel {
        viewModel.sessionSearch
    }

    private var allSessionsSearch: SessionSearchModel {
        viewModel.allSessionsSearch
    }

    /// Search needs Home's sessions: a loaded Home, visible, like Settings.
    private var acceptsSearchShortcut: Bool {
        acceptsHomeShortcuts && homeLoaded
    }

    private var homeLoaded: Bool {
        if case .loaded = viewModel.uiState.content { return true }
        return false
    }

    /// What search reads from Home, kept current only while it is open.
    private var searchHomeWhilePresented: SessionSearchHome? {
        sessionSearch.isPresented ? searchHome : nil
    }

    private var searchHome: SessionSearchHome {
        let filter = liveHomeFilter
        return SessionSearchHome(
            rows: homeSections.crossProjectSessionListSessions(
                projects: filter.projects,
                worktreesEnabled: filter.worktreesEnabled
            ),
            projects: filter.projects,
            sections: homeSections,
            worktreesEnabled: filter.worktreesEnabled,
            extraDirectories: viewModel.uiState.worktrees.extraDirectories
        )
    }

    /// From the Home menu or ⌘F: opens search on Home's scope, or puts the caret back in its field.
    private func openSearch() {
        homeMenuPresented = false
        if let control = splitSidebar.control, isSplitLayout, control.isCollapsed {
            control.toggle()
        }
        if sessionSearch.isPresented {
            sessionSearch.focusField()
            return
        }
        sessionSearch.homeChanged(searchHome)
        sessionSearch.open(homeScopeId: liveHomeFilter.selectedId)
    }

    /// From the Home menu or ⌘,.
    private func openSettings() {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeOpenSettings
        )
        homeMenuPresented = false
        settingsInitialDetail = nil
        showSettings = true
    }

    private func openViewOptions() {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeOpenViewOptions
        )
        homeMenuPresented = false
        showViewOptions = true
    }

    private func selectProjectFromKeyboard(_ index: Int) {
        let tabs = liveProjectTabs
        guard tabs.indices.contains(index) else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeSelectSessionFilter
        )
        selectedSessionFilterId = tabs[index].id
    }

    /// Split-view shortcuts apply while the split is the visible screen: nothing
    /// pushed over it and connection setup not presented.
    private var homeShortcutsActive: Bool {
        isSplitLayout && isHomeVisible && connectionSetupPresentation == nil
    }

    /// Next/Previous Session: opens the adjacent row exactly as a tap would.
    private func selectAdjacentSession(_ direction: OpenCodeSessionNavigationDirection) {
        guard let targetID = OpenCodeSessionNavigation.adjacentSessionID(
            orderedIDs: displayedSessions.map(\.id),
            selectedID: selectedSession?.id,
            direction: direction
        ),
            let target = displayedSessions.first(where: { $0.id == targetID })
        else { return }
        openListSession(target)
        revealSelectedSessionToken += 1
    }

    private func openListSession(_ session: SessionListSession) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeOpenSession
        )
        openSession(
            SessionListItem(
                id: session.id,
                title: session.title,
                worktree: session.directory
            )
        )
    }

    private var selectedSessionNavigationID: String {
        selectedSession?.navigationID ?? "none"
    }

    private var forkDialogError: OpenCodeText? {
        viewModel.uiState.sessionActions.forkDialog.errorMessage ?? viewModel.uiState.sessionActions.forkDialog.blockedMessage
    }

    /// Project and session names stay arguments, never looked up.
    private static func removeProjectMessage(_ name: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource(
            "home.remove_project.message",
            defaultValue: "Remove \"\(name)\" from home? Its sessions stay on the server."
        ))
    }

    private static func forkResultMessage(_ title: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource("home.fork_result.message", defaultValue: "\u{201C}\(title)\u{201D} is ready."))
    }

    private static func deleteSessionMessage(_ title: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource("home.delete.message", defaultValue: "Delete session \u{201C}\(title)\u{201D}?"))
    }

    private var showsTerminalAction: Bool {
        SessionListHomeChrome.terminalAction(projects: viewModel.uiState.projects) == .openCatalog
    }

    private var homeTopBarActions: [OpenCodeTopBarAction] {
        var actions: [OpenCodeTopBarAction] = []
        if showsTerminalAction {
            actions.append(
                .icon(.terminal, accessibilityLabel: "common.terminal", action: handleTerminalTap)
            )
        }
        actions.append(
            .icon(.moreVert, accessibilityLabel: "home.more_options", action: {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.home,
                    actionId: ProductAnalytics.Action.homeOpenMenu
                )
                // Before presenting, so the Archived sessions entry is in the menu from its first frame.
                viewModel.refreshArchivedMenu(
                    scopeID: selectedSessionFilterId,
                    worktreesEnabled: homeDisplayPreferences.showsWorktrees
                )
                homeMenuPresented = true
            })
        )
        return actions
    }

    static let searchMenuEntryID = "homeMenuSearchSessions"

    /// Feature entries go in `features`, top to bottom; `HomeMenu` adds Settings last.
    private var homeMenuEntries: [OpenCodeOverflowMenuEntry] {
        // Search needs Home's sessions, so it waits for a loaded Home.
        let search: [OpenCodeOverflowMenuEntry] = homeLoaded ? [
            OpenCodeOverflowMenuEntry(
                id: Self.searchMenuEntryID,
                title: "session_search.title",
                icon: .search,
                accessibilityIdentifier: Self.searchMenuEntryID,
                action: openSearch
            ),
        ] : []
        return HomeMenu.entries(
            features: search + [markAllAsReadMenuEntry, archivedMenuEntry, worktreesMenuEntry].compactMap { $0 }
                + [HomeMenu.viewOptionsEntry(action: openViewOptions)],
            openSettings: openSettings
        )
    }

    /// Recents' Mark all as read: shown while the selected scope lists an unread finished session.
    private var markAllAsReadMenuEntry: OpenCodeOverflowMenuEntry? {
        guard homeDisplayPreferences.homeStyle == .recents else { return nil }
        let unread = homeSessions.visibleForFilter(selectedSessionFilterId).filter(\.canMarkAsRead).map(\.id)
        guard !unread.isEmpty else { return nil }
        return OpenCodeOverflowMenuEntry(
            id: HomeMenu.markAllAsReadID,
            title: SessionListRecentsCopy.markAllAsRead,
            icon: .check,
            accessibilityIdentifier: HomeMenu.markAllAsReadID,
            action: {
                homeMenuPresented = false
                viewModel.markAllAsRead(sessionIds: unread)
            }
        )
    }

    private var worktreesMenuEntry: OpenCodeOverflowMenuEntry {
        OpenCodeOverflowMenuEntry(
            id: "homeMenuWorktrees",
            title: "worktrees.title",
            subtitle: .verbatim(ifPresent: WorktreesCopy.menuSubtitle(viewModel.homeWorktreesFeed.snapshot)),
            icon: .callSplit,
            accessibilityIdentifier: "homeMenuWorktrees",
            action: openWorktrees
        )
    }

    private func openWorktrees() {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeOpenWorktrees
        )
        homeMenuPresented = false
        homeRoutes.append(.worktrees)
    }

    private var archivedMenuEntry: OpenCodeOverflowMenuEntry? {
        guard let entry = viewModel.uiState.archivedMenu else { return nil }
        return OpenCodeOverflowMenuEntry(
            id: HomeMenu.archivedSessionsID,
            title: "archived_sessions.title",
            subtitle: entry.count.map { count in
                OpenCodeText(LocalizedStringResource(
                    "home.menu.archived_count",
                    defaultValue: "\(count) in \(entry.scopeTitle)"
                ))
            } ?? .verbatim(entry.scopeTitle),
            icon: .archive,
            accessibilityIdentifier: HomeMenu.archivedSessionsID,
            action: {
                homeMenuPresented = false
                homeRoutes.append(.archivedSessions(scopeID: selectedSessionFilterId))
            }
        )
    }

    private func handleTerminalTap() {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeOpenTerminal
        )
        if case .openCatalog = SessionListHomeChrome.terminalAction(projects: viewModel.uiState.projects) {
            homeRoutes.append(.terminalsCatalog)
        }
    }

    private var addProjectBrowsingBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.addProject.isPresented && viewModel.uiState.addProject.sheet.isBrowsing },
            set: { presented in
                if !presented {
                    viewModel.closeAddProjectBrowser()
                }
            }
        )
    }

    private var addProjectPresentedBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.addProject.isPresented },
            set: { presented in
                if !presented {
                    ProductAnalytics.logUserAction(
                        screenId: ProductAnalytics.Screen.homeAddProject,
                        actionId: ProductAnalytics.Action.addProjectDismiss
                    )
                    viewModel.dismissAddProjectSheet()
                }
            }
        )
    }

    private var projectPickerRows: [HomeProjectPickerRow] {
        let projects = viewModel.uiState.projects
        return HomeProjectPickerRow.rows(
            tabs: homeFilterTabs(projects: projects),
            projects: projects,
            state: projectPickerState,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees
        )
    }

    /// Edit / Done in the picker header. Reordering needs two projects; with fewer it stays
    /// visible but disabled.
    private var projectPickerEditAction: OpenCodeBottomSheetHeaderAction {
        let editing = projectPickerState.isEditing
        return OpenCodeBottomSheetHeaderAction(
            text: editing ? "common.done" : "common.edit",
            enabled: editing || viewModel.uiState.projects.count >= 2,
            active: editing,
            accessibilityIdentifier: "projectPickerEditButton",
            action: {
                withAnimation(.easeInOut(duration: 0.2)) {
                    projectPickerState.setEditing(!editing)
                }
            }
        )
    }

    private var projectPickerBinding: Binding<Bool> {
        Binding(
            get: { showProjectPicker },
            set: { presented in
                if !presented {
                    ProductAnalytics.logUserAction(
                        screenId: ProductAnalytics.Screen.homeFilterProjectPicker,
                        actionId: ProductAnalytics.Action.projectPickerDismiss
                    )
                }
                if presented, !showProjectPicker {
                    resetProjectPickerState()
                }
                showProjectPicker = presented
            }
        )
    }

    /// Under the active server when its sign-in failed: Re-pair opens setup for that server.
    private var serversSheetRepairFooter: some View {
        HStack(alignment: .center, spacing: 12) {
            Text("home.servers_sheet.sign_in_failed_hint")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            OpenCodeButton(variant: .compactText(title: "home.servers_sheet.repair")) {
                viewModel.dismissServersSheet()
                presentConnectionSetup(mode: .edit)
            }
            .accessibilityIdentifier("homeServersRepair")
        }
    }

    private func presentConnectionSetup(mode: ConnectionSetupMode = .first) {
        switch mode {
        case .first, .add:
            connectionSetupPresentation = ConnectionSetupPresentation(initialProfile: nil, mode: mode)
        case .edit:
            if let profile = Container.shared.activeConnectionManager().currentProfile() {
                connectionSetupPresentation = ConnectionSetupPresentation(initialProfile: profile, mode: .edit)
                return
            }
            Task {
                let profile = await Container.shared.connectionProfileStore().activeProfile()
                connectionSetupPresentation = ConnectionSetupPresentation(initialProfile: profile, mode: .edit)
            }
        }
    }

    private var showsLiveUpdatesStatus: Bool {
        switch viewModel.uiState.content {
        case .disconnected, .probing, .loading:
            false
        default:
            true
        }
    }

    @ViewBuilder
    private var content: some View {
        switch viewModel.uiState.content {
        case .probing, .loading:
            // A cold start with cached projects paints them within the grace: no loader flash.
            OpenCodeStatusStack(
                title: "common.loading_sessions",
                subtitle: "common.checking_server",
                reveal: .afterGrace,
                accessibilityIdentifier: "homeLoading"
            )
        case .disconnected:
            ConnectionOnboardingView(onConnectClick: {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.homeConnectionEmpty,
                    actionId: ProductAnalytics.Action.homeConnect
                )
                presentConnectionSetup()
            })
            .onAppear {
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.homeConnectionEmpty,
                    presentation: ProductAnalytics.Presentation.embedded
                )
            }
        case let .probeFailed(message):
            probeFailed(message)
        case let .empty(_, _, createError):
            homeProjectsList(sections: [], createError: createError)
        case let .loaded(sections, _, _, createError):
            homeProjectsList(sections: sections, createError: createError)
        }
    }

    private func probeFailed(_ message: String) -> some View {
        OpenCodeEmptyState(
            title: "home.probe_failed.title",
            message: .verbatim(message, fallback: "home.probe_failed.message"),
            primaryAction: OpenCodeEmptyStateAction(title: "common.retry") {
                Task { await viewModel.retryProbe() }
            },
            secondaryAction: OpenCodeEmptyStateAction(title: "home.probe_failed.edit_connection") {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.homeProbeFailed,
                    actionId: ProductAnalytics.Action.homeEditConnection
                )
                presentConnectionSetup(mode: .edit)
            }
        )
        .onAppear {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.homeProbeFailed,
                presentation: ProductAnalytics.Presentation.embedded
            )
        }
    }

    /// The picker opens collapsed, or on the selected worktree's project.
    private func resetProjectPickerState() {
        projectPickerState = HomeProjectPickerState.initial(
            selectedScopeId: selectedSessionFilterId,
            projects: viewModel.uiState.projects,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees
        )
    }

    /// All sessions, pushed from Recent (#1217). Reads Home's data, with its own filter.
    private var allSessionsScreen: some View {
        let filterTabs = liveHomeFilter.tabs
        let selectedFilterId = AllSessionsFilter.resolvedID(allSessionsFilterId, tabs: filterTabs)
        return AllSessionsScreen(
            search: allSessionsSearch,
            filterTabs: filterTabs,
            selectedFilterId: selectedFilterId,
            rowStyle: homeDisplayPreferences.sessionRowStyle,
            selectedSessionId: isSplitLayout ? selectedSession?.id : nil,
            snackbar: homeRoutes.last == .allSessions ? viewModel.uiState.snackbar : nil,
            onSelectFilter: selectAllSessionsFilter,
            onOpen: { session in openListSession(session) },
            onLongPress: { session in
                viewModel.onSessionLongPress(
                    sessionId: session.id,
                    title: session.title,
                    worktree: session.directory
                )
            },
            onSnackbarDismissed: { viewModel.consumeProjectRemovalSnackbar() },
            onSnackbarAction: { message in viewModel.onSnackbarAction(message) },
            onBack: closeAllSessions
        ) {
            allSessionsList(filterTabs: filterTabs, selectedFilterId: selectedFilterId)
        }
        .onChange(of: selectedFilterId) { _, resolved in
            // A removed project falls back to All; search follows.
            if allSessionsFilterId != resolved { selectAllSessionsFilter(resolved) }
        }
    }

    @ViewBuilder
    private func allSessionsList(filterTabs: [SessionListFilterTab], selectedFilterId: String) -> some View {
        switch viewModel.uiState.content {
        case let .loaded(sections, _, _, _):
            let worktreesEnabled = homeDisplayPreferences.showsWorktrees
            let projects = viewModel.uiState.projects
            SessionList(
                sessions: sections.crossProjectSessionListSessions(
                    projects: projects,
                    worktreesEnabled: worktreesEnabled,
                    removedDirectories: viewModel.uiState.worktrees.removedDirectories
                ),
                filterTabs: filterTabs,
                selectedFilterId: selectedFilterId,
                selectedSessionId: isSplitLayout ? selectedSession?.id : nil,
                onSessionSelected: { session in openListSession(session) },
                onSessionLongPress: { session in
                    viewModel.onSessionLongPress(
                        sessionId: session.id,
                        title: session.title,
                        worktree: session.directory
                    )
                },
                onAddProject: {},
                onNewSession: {},
                onRetryScopeLoad: { scopeID in
                    let paths = projects.first { $0.key == scopeID }?.memberPaths ?? [scopeID]
                    for path in paths where viewModel.uiState.projectLoadStates[path] != nil {
                        Task { await viewModel.retryProjectLoad(worktree: path) }
                    }
                },
                onRefresh: { await viewModel.pullToRefresh() },
                onVisibleSessionsChange: { visible in
                    viewModel.showBranches(.allSessionsRows, visible.map(\.directory))
                },
                onNearEnd: { viewModel.loadMoreSessions(scopeId: selectedFilterId) },
                showsLoadingFooter: viewModel.showsLoadMoreFooter(scopeId: selectedFilterId),
                canLoadMore: viewModel.canLoadMoreSessions(scopeId: selectedFilterId),
                mode: .allSessions(
                    removals: viewModel.uiState.recentsRemovals,
                    clockEpochMs: viewModel.uiState.recentsClockEpochMs
                ),
                onRecentsReorderTick: { viewModel.onRecentsReorderTick() }
            )
            .openCodeTextScale(.homeList)
        default:
            OpenCodeStatusStack(
                title: "common.loading_sessions",
                subtitle: "common.checking_server",
                reveal: .afterGrace
            )
        }
    }

    @ViewBuilder
    private func homeProjectsList(
        sections: [ProjectSectionItem],
        createError: String?
    ) -> some View {
        let worktreesEnabled = homeDisplayPreferences.showsWorktrees
        let projects = sections.isEmpty ? [] : viewModel.uiState.projects
        let sessions = sections.crossProjectSessionListSessions(
            projects: projects,
            worktreesEnabled: worktreesEnabled,
            removedDirectories: viewModel.uiState.worktrees.removedDirectories
        )
        let filterTabs = homeFilterTabs(projects: projects)
        let selectedFilterId = SessionListHomeChrome.resolvedFilterId(
            selectedId: selectedSessionFilterId,
            tabs: filterTabs,
            projects: projects,
            worktreesEnabled: worktreesEnabled
        )
        let mode = sessionListMode
        let loadMore: (() -> Void)? = mode.isRecents ? nil : { viewModel.loadMoreSessions(scopeId: selectedFilterId) }
        SessionList(
            sessions: sessions,
            filterTabs: filterTabs,
            selectedFilterId: selectedFilterId,
            selectedScopeTab: SessionListHomeChrome.selectedScopeTab(
                selectedId: selectedFilterId,
                tabs: filterTabs,
                projects: projects,
                worktreesEnabled: worktreesEnabled
            ),
            selectedSessionId: isSplitLayout ? selectedSession?.id : nil,
            createError: createError,
            onOpenProjectPicker: {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.home,
                    actionId: ProductAnalytics.Action.homeOpenProjectPicker
                )
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.homeFilterProjectPicker,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
                resetProjectPickerState()
                showProjectPicker = true
            },
            onFilterSelected: { filterId in
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.home,
                    actionId: ProductAnalytics.Action.homeSelectSessionFilter
                )
                selectedSessionFilterId = filterId
            },
            onSessionSelected: { session in
                openListSession(session)
            },
            onSessionLongPress: { session in
                viewModel.onSessionLongPress(
                    sessionId: session.id,
                    title: session.title,
                    worktree: session.directory
                )
            },
            onAddProject: { Task { await viewModel.showAddProjectSheet() } },
            onNewSession: {
                openNewSessionDraft(projects: projects, selectedFilterId: selectedFilterId, worktreesEnabled: worktreesEnabled)
            },
            onRetryScopeLoad: { scopeID in
                let paths = projects.first { $0.key == scopeID }?.memberPaths ?? [scopeID]
                for path in paths where viewModel.uiState.projectLoadStates[path] != nil {
                    Task { await viewModel.retryProjectLoad(worktree: path) }
                }
            },
            onRefresh: { await viewModel.pullToRefresh() },
            revealNewestToken: viewModel.uiState.revealNewestToken,
            revealSelectedSessionToken: revealSelectedSessionToken,
            onDisplayedSessionsChange: { rendered in
                if rendered != displayedSessions {
                    displayedSessions = rendered
                }
            },
            onVisibleSessionsChange: { visible in
                viewModel.showBranches(.homeRows, visible.map(\.directory))
            },
            // Recent is about the newest sessions; older ones page in on All sessions.
            onNearEnd: loadMore,
            showsLoadingFooter: !mode.isRecents && viewModel.showsLoadMoreFooter(scopeId: selectedFilterId),
            canLoadMore: !mode.isRecents && viewModel.canLoadMoreSessions(scopeId: selectedFilterId),
            showsEmptyContent: sections.isEmpty,
            mode: mode,
            onRemoveFromRecents: { session in
                viewModel.removeFromRecents(sessionId: session.id, title: session.title)
            },
            onMarkAsRead: { session in viewModel.markAsRead(sessionId: session.id) },
            onSwipeCancelled: { viewModel.recentsSwipeCancelled(sessionId: $0) },
            onRecentsReorderTick: { viewModel.onRecentsReorderTick() },
            onShowAllSessions: { openAllSessions() },
            onChangeRecentWindow: { showRecentWindowPicker = true },
            emptyContent: { NoProjectsEmptyState() }
        )
        .openCodeRecentWindowPicker(isPresented: $showRecentWindowPicker)
        .onChange(of: homeDisplayPreferences.homeStyle) { _, style in
            if style == .timeLadder { closeAllSessions() }
        }
        .openCodeTextScale(.homeList)
        .onChange(of: selectedFilterId, initial: true) { _, resolved in
            if selectedSessionFilterId != resolved {
                selectedSessionFilterId = resolved
            }
        }
        .onChange(
            of: SessionListHomeChrome.shownBranchDirectories(
                projects: projects,
                state: projectPickerState,
                pickerShown: showProjectPicker,
                selectedFilterId: selectedFilterId,
                worktreesEnabled: worktreesEnabled
            ),
            initial: true
        ) { _, directories in
            viewModel.showBranches(.picker, directories)
        }
        .onDisappear { viewModel.showBranches(.picker, []) }
    }
}

nonisolated struct SessionListItem: Identifiable, Hashable {
    let id: String
    let title: String
    let worktree: String
    /// What the row says about a busy session; nil while it is idle.
    let busyStatus: SessionBusyStatus?
    let updatedAtEpochMs: Int64?
    let isReady: Bool
    /// v2 server unread: how the unseen run ended (Done / Failed / Stopped). Nil when read,
    /// or on v1 (which uses `isReady`).
    let unreadOutcome: SessionIdleOutcome?
    let statusIsStale: Bool
    /// Unique per optimistic new-session navigation so back-stack entries do not reuse a promoted chat.
    let optimisticNavigationInstanceID: UUID?
    let parentID: String?
    /// Directory the session runs in. Nil when the row should use the added project path.
    let directory: String?
    /// A permission or question for this session (or a child rolled up to it) waits on the user.
    var needsInput: Bool
    /// v2: when the unseen run finished (`time.idle`). Nil when read, and on v1.
    var finishedAtEpochMs: Int64?

    init(
        id: String,
        title: String,
        worktree: String,
        busyStatus: SessionBusyStatus? = nil,
        updatedAtEpochMs: Int64? = nil,
        isReady: Bool = false,
        unreadOutcome: SessionIdleOutcome? = nil,
        statusIsStale: Bool = false,
        optimisticNavigationInstanceID: UUID? = nil,
        parentID: String? = nil,
        directory: String? = nil,
        needsInput: Bool = false,
        finishedAtEpochMs: Int64? = nil
    ) {
        self.id = id
        self.title = title
        self.worktree = worktree
        self.busyStatus = busyStatus
        self.updatedAtEpochMs = updatedAtEpochMs
        self.isReady = isReady
        self.unreadOutcome = unreadOutcome
        self.statusIsStale = statusIsStale
        self.optimisticNavigationInstanceID = optimisticNavigationInstanceID
        self.parentID = parentID
        self.directory = directory
        self.needsInput = needsInput
        self.finishedAtEpochMs = finishedAtEpochMs
    }
}

extension SessionListItem {
    /// The session as Recent membership and the removal store read it (#1217).
    var recentsCandidate: RecentsCandidate {
        RecentsCandidate(
            id: id,
            updatedAtEpochMs: updatedAtEpochMs,
            isBusy: busyStatus != nil,
            isUnseen: sessionListStatus(hasPendingPermission: needsInput).isReady,
            needsInput: needsInput,
            finishedAtEpochMs: finishedAtEpochMs
        )
    }

    /// Needs input > Running / Retrying > Ready or unseen > Idle (#1217).
    func sessionListStatus(hasPendingPermission: Bool = false) -> SessionListStatus {
        if hasPendingPermission { return .needsInput }
        switch busyStatus {
        case .running:
            return SessionListStatus.running
        case let .retrying(attempt):
            return SessionListStatus.retrying(attempt: attempt)
        case nil:
            switch unreadOutcome {
            case .succeeded: return SessionListStatus.done
            case .failed: return SessionListStatus.failed
            case .interrupted: return SessionListStatus.stopped
            case nil: return isReady ? SessionListStatus.ready : SessionListStatus.idle
            }
        }
    }
}

/// The sessions a loaded Home list shows, and how far back each section's window reaches.
struct HomeLoadedSessions: Equatable {
    struct Listed: Equatable {
        /// Added path of the section that lists the session.
        let worktree: String
        let updatedAtEpochMs: Int64?
    }

    struct Window: Equatable {
        var hasMore = false
        var oldestUpdatedAtEpochMs: Int64?
    }

    var sessions: [String: Listed] = [:]
    /// By added path.
    var windows: [String: Window] = [:]

    init(sessions: [String: Listed] = [:], windows: [String: Window] = [:]) {
        self.sessions = sessions
        self.windows = windows
    }

    init(sections: [ProjectSectionItem]) {
        for section in sections {
            windows[section.worktree] = Window(
                hasMore: section.hasMoreSessions,
                oldestUpdatedAtEpochMs: section.oldestWindowUpdatedAtEpochMs
            )
            for session in section.allSessions where sessions[session.id] == nil {
                sessions[session.id] = Listed(worktree: section.worktree, updatedAtEpochMs: session.updatedAtEpochMs)
            }
        }
    }
}

/// Rules for keeping the Home split-view selection in sync with the session list.
enum HomeSplitSelection {
    /// Whether the selected session was in the previous loaded list and is gone
    /// from the current one. Sessions not listed yet (a fresh fork, an optimistic
    /// create placeholder that has not been reconciled) are never treated as removed.
    /// A session that only fell out of a window with more behind it (older than the window's
    /// oldest row) is not removed either.
    static func wasRemoved(
        selectedID: String,
        previous: HomeLoadedSessions?,
        current: HomeLoadedSessions
    ) -> Bool {
        guard !OptimisticSessionCreate.isPlaceholder(selectedID),
              let listed = previous?.sessions[selectedID],
              current.sessions[selectedID] == nil
        else { return false }
        guard let window = current.windows[listed.worktree], window.hasMore else { return true }
        guard let oldest = window.oldestUpdatedAtEpochMs else { return false }
        return (listed.updatedAtEpochMs ?? 0) >= oldest
    }
}

extension Array where Element == ProjectSectionItem {
    /// Every session on Home once, newest first, filed under its Home project. A session listed
    /// by two added paths (worktrees of one project on v2, or the same id twice) keeps the newer row.
    /// `projects` defaults to one project per added path.
    func crossProjectSessionListSessions(
        projects: [HomeProject]? = nil,
        worktreesEnabled: Bool = true,
        removedDirectories: Set<String> = []
    ) -> [SessionListSession] {
        let projects = projects ?? HomeProjectGrouping.group(addedPaths: map(\.worktree), resolutions: [:])
        let flattened = flatMap { section in
            section.allSessions.map { session in
                (section: section, session: session)
            }
        }
        var chosenIndexById: [String: Int] = [:]
        for (index, row) in flattened.enumerated() {
            let timestamp = row.session.updatedAtEpochMs ?? 0
            if let chosenIndex = chosenIndexById[row.session.id] {
                let chosenTimestamp = flattened[chosenIndex].session.updatedAtEpochMs ?? 0
                if timestamp > chosenTimestamp {
                    chosenIndexById[row.session.id] = index
                }
            } else {
                chosenIndexById[row.session.id] = index
            }
        }
        let projectByPath = Dictionary(
            projects.flatMap { project in project.memberPaths.map { ($0, project) } },
            uniquingKeysWith: { first, _ in first }
        )
        return chosenIndexById.values.sorted { lhs, rhs in
            let leftTimestamp = flattened[lhs].session.updatedAtEpochMs ?? 0
            let rightTimestamp = flattened[rhs].session.updatedAtEpochMs ?? 0
            if leftTimestamp != rightTimestamp {
                return leftTimestamp > rightTimestamp
            }
            return lhs < rhs
        }.map { index in
            let section = flattened[index].section
            let session = flattened[index].session
            let directory = session.directory?.isEmpty == false ? session.directory! : section.worktree
            let project = projectByPath[section.worktree]
            let worktreeScopeID = project.flatMap { project -> String? in
                guard worktreesEnabled, project.hasManyWorktrees,
                      let worktree = project.worktree(at: directory)
                else { return nil }
                return HomeScope.worktree(projectKey: project.key, directory: worktree.directory).id
            }
            return SessionListSession(
                id: session.id,
                title: session.title,
                worktree: project?.key ?? section.worktree,
                badge: .project(
                    path: project?.primaryPath ?? section.worktree,
                    name: project?.displayName ?? section.displayName
                ),
                subtitle: section.pathSubtitle,
                status: session.sessionListStatus(hasPendingPermission: session.needsInput),
                statusIsStale: session.statusIsStale,
                caption: session.updatedAtEpochMs.map { RelativeTimeFormatting.format(epochMs: $0) } ?? "",
                updatedAtEpochMs: session.updatedAtEpochMs,
                directory: directory,
                worktreeScopeID: worktreeScopeID,
                location: project.flatMap {
                    HomeRowLocation.make(
                        project: $0,
                        sessionDirectory: directory,
                        includesProjectName: false,
                        worktreesEnabled: worktreesEnabled,
                        removedDirectories: removedDirectories
                    )
                },
                projectName: project?.displayName,
                worktreeLabel: project.flatMap {
                    HomeCompactRowPath.worktreeLabel(
                        project: $0,
                        sessionDirectory: directory,
                        worktreesEnabled: worktreesEnabled
                    )
                },
                worktreeRemoved: project.map { project in
                    let canonical = ServerPathPolicy.canonical(directory)
                    return project.worktree(at: canonical) == nil && HomeRowLocation.isRemoved(canonical, in: removedDirectories)
                } ?? false,
                finishedAtEpochMs: session.finishedAtEpochMs
            )
        }
    }
}

private extension EventStreamConnectionState {
    var openCodeSessionConnectionStatus: OpenCodeSessionConnectionStatus {
        switch self {
        case .connected:
            .live
        case .connecting, .reconnecting:
            .connecting
        case .authFailed:
            .authFailed
        case .idle, .disconnected:
            .offline
        }
    }
}

#if DEBUG
#Preview {
    ProjectListHomeView(viewModel: previewProjectListHomeViewModel())
        .openCodeTheme()
}

@MainActor
private func previewProjectListHomeViewModel() -> ProjectListHomeViewModel {
    let manager = ActiveConnectionManager()
    manager.apply(ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: ""))
    let store = PreviewConnectionProfileStore()
    let coordinator = ConnectionSessionCoordinator(
        activeConnectionManager: manager,
        connectionProfileStore: store
    )
    let previewEventStream = PreviewForegroundEventStream()
    let sessionStatusLiveStore = DefaultSessionStatusLiveStore(
        sessionRepository: PreviewSessionRepository(),
        eventStream: previewEventStream
    )
    let sessionLiveStore = DefaultSessionLiveStore(
        sessionRepository: PreviewSessionRepository(),
        eventStream: previewEventStream,
        sessionCache: NoOpSessionCache.shared
    )
    let sessionReadyStore = DefaultSessionReadyStore(
        sessionStatusLiveStore: sessionStatusLiveStore,
        eventStream: previewEventStream
    )
    let previewSessionRepository = PreviewSessionRepository()
    return ProjectListHomeViewModel(
        projectRepository: PreviewProjectRepository(),
        filesystemRepository: PreviewFilesystemRepository(),
        sessionRepository: previewSessionRepository,
        messageRepository: PreviewMessageRepository(),
        connectionProfileStore: store,
        activeConnectionManager: manager,
        sessionLiveStore: sessionLiveStore,
        sessionStatusLiveStore: sessionStatusLiveStore,
        sessionReadyStore: sessionReadyStore,
        connectionSessionCoordinator: coordinator
    )
}

private struct PreviewProjectRepository: ProjectRepository {
    func probeServer() async throws {}
    func listProjects() async throws -> [Project] { [] }
    func getCurrentProject(directory: String?) async throws -> Project {
        Project(id: "1", worktree: "/demo", displayName: "demo")
    }
}

private struct PreviewFilesystemRepository: FilesystemRepository {
    func getPaths() async throws -> ServerPaths {
        ServerPaths(home: "/demo", directory: "/demo", worktree: "/")
    }

    func listDirectory(path: String) async throws -> DirectoryListing {
        DirectoryListing(folders: [], isGitRepository: false)
    }
}

private struct PreviewConnectionProfileStore: ConnectionProfileStore {
    func activeProfile() async -> ConnectionProfile? {
        ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "")
    }
    func saveProfile(_ profile: ConnectionProfile) async {}
    func addedWorktrees(serverBaseURL: String) async -> [String] { ["/demo"] }
    func addWorktree(serverBaseURL: String, worktree: String) async {}
    func removeWorktree(serverBaseURL: String, worktree: String) async {}
    func setAddedWorktrees(serverBaseURL: String, worktrees: [String]) async {}
    func clearAll() async {}
}

private struct PreviewSessionRepository: SessionRepository {
    /// Preview fixture data, not app text.
    private static let sampleTitle = "Alpha"

    func listSessions(directory: String?) async throws -> [Session] {
        [Session(id: "1", title: Self.sampleTitle, slug: nil, projectID: nil, directory: directory, parentID: nil, updatedAtEpochMs: 1)]
    }
    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session { fatalError() }
    func getAllSessionStatuses(directory: String?) async throws -> [SessionStatus] { [] }
    func getSession(id: String, directory: String?) async throws -> Session { fatalError() }
    func updateSession(id: String, title: String?, directory: String?) async throws -> Session { fatalError() }
    func archiveSession(id: String, directory: String?) async throws -> Session { fatalError() }
    func deleteSession(id: String, directory: String?) async throws -> Bool { fatalError() }
    func listChildSessions(id: String) async throws -> [Session] { fatalError() }
    func listSessionTodos(id: String, directory: String?) async throws -> [SessionTodo] { fatalError() }
    func initializeSessionAgents(id: String, messageID: String, providerID: String, modelID: String) async throws -> Bool { fatalError() }
    func forkSession(id: String, atMessageID: String?) async throws -> Session { fatalError() }
    func abortSession(id: String, directory: String?) async throws -> Bool { fatalError() }
    func shareSession(id: String) async throws -> Session { fatalError() }
    func unshareSession(id: String) async throws -> Session { fatalError() }
    func getSessionDiff(id: String, messageID: String?, directory: String?) async throws -> [FileDiff] { fatalError() }
    func summarizeSession(id: String, providerID: String, modelID: String) async throws -> Bool { fatalError() }
    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool { fatalError() }
    func unrevertSession(id: String) async throws -> Bool { fatalError() }
    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory: String?,
        message: String?
    ) async throws -> Bool { fatalError() }
}

private struct PreviewMessageRepository: MessageRepository {
    func observeMessages(sessionID: String, directory: String?) -> AsyncStream<MessageListUpdate> {
        AsyncStream { $0.finish() }
    }

    func observeDisplayMessages(sessionID: String, directory: String?) -> AsyncStream<DisplayMessageListUpdate> {
        AsyncStream { $0.finish() }
    }

    func refreshMessages(sessionID: String, directory: String?) async throws -> [Message] { [] }
    func refreshDisplayMessages(sessionID: String, directory: String?) async throws -> [DisplayMessage] { [] }
    func prepareOptimisticUserMessage(id: String, text: String) async -> DisplayMessage { fatalError() }
    func clearMessageCache() {}
    func listMessages(sessionID: String, directory: String?) async throws -> [Message] { [] }
    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws {}

    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory: String?) async throws {}
}

nonisolated private final class PreviewForegroundEventStream: ForegroundEventStream, @unchecked Sendable {
    var connectionState: EventStreamConnectionState = .connecting

    func connectionStateUpdates() -> AsyncStream<EventStreamConnectionState> {
        AsyncStream { continuation in
            continuation.yield(connectionState)
        }
    }

    func events() -> AsyncStream<OpencodeEvent> { AsyncStream { _ in } }
    func start() {}
    func stop() async {}
}
#endif

/// Holds the split's sidebar control for handlers that run outside the trailing pane.
/// Written from `onChange`, never read during a render.
private final class HomeSplitSidebarHandle {
    var control: OpenCodeSplitPaneDetailControl?
}

private struct SplitSessionSelection {
    let session: SessionListItem
    let viewModel: SessionChatViewModel
}

extension Notification.Name {
    /// ⌘N is opening a new session: chats close the subagent session pushed over them.
    static let openCodeNewSessionFromKeyboard = Notification.Name("OpenCodeNewSessionFromKeyboard")
}

/// Rules for Home's keyboard shortcuts.
nonisolated enum HomeKeyboardShortcutContext {
    /// ⌘1–9 address the dock's projects in order: no All, no worktree scopes.
    static func projectTabs(_ tabs: [SessionListFilterTab]) -> [SessionListFilterTab] {
        tabs.filter { !$0.isAll && !$0.isWorktree }
    }

    /// New Session fires on Home itself or over a chat pushed from it, not over
    /// another pushed screen (terminal). `topRouteIsSession` is nil with nothing pushed.
    static func acceptsNewSession(topRouteIsSession: Bool?) -> Bool {
        topRouteIsSession ?? true
    }

    /// The chat ⌘N takes its project from: the chat pushed on Home, else the split's
    /// selection. A child (subagent) session opens inside its parent's chat, so the
    /// parent decides; a child opened as its own route decides itself. Either way
    /// the new session is a top-level session in that directory.
    static func openChat(topRoute: SessionListItem?, splitSelection: SessionListItem?) -> SessionListItem? {
        topRoute ?? splitSelection
    }

    /// The open chat's directory, so the new session joins its project (and
    /// worktree). Nil with no chat open: the dock's selection decides.
    static func newSessionDirectory(openChatDirectory: String?, openChatWorktree: String?) -> String? {
        if let openChatDirectory, !openChatDirectory.isEmpty { return openChatDirectory }
        if let openChatWorktree, !openChatWorktree.isEmpty { return openChatWorktree }
        return nil
    }
}
