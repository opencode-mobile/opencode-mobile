import Combine
import FactoryKit
import PhotosUI
import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// A title that replaces the session title and opens a menu when tapped. The Session Chat
/// Playground names its scenario this way; the app passes none.
struct SessionChatTitleMenu {
    let title: String
    /// Entries listed first in the overflow menu, above the session's own.
    var menuEntries: [OpenCodeOverflowMenuEntry] = []
    let onClick: () -> Void
}

struct SessionChatView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.externalOpener) private var externalOpener
    @Environment(\.scenePhase) private var scenePhase
    @State private var viewModelStorage: SessionChatViewModel?
    /// `sessionNavigationTaskID` the current `viewModelStorage` was built for.
    @State private var viewModelTaskID: String?
    @State private var activePicker: ComposerPickerKind?
    @State private var activeModelProviderID: String?
    @State private var modelFilterText = ""
    @State private var modelPickerTab: ModelPickerContent.Tab = .favorites
    /// Favorites' edit mode and swiped-open row in the model sheet (#1278).
    @State private var modelFavoritesEditor = ModelPickerFavoritesEditor()
    /// Model options' staged effort and speed until Done.
    @State private var modelOptionsDraft = ModelOptionsDraft()
    @State private var showManageModels = false
    @State private var showSessionContext = false
    @State private var changesTarget: ChangesNavigationTarget?
    @State private var menuExpanded = false
    @State private var showDeleteConfirmation = false
    /// Session Chat's View options sheet (#1250), from the ⋯ menu.
    @State private var showViewOptions = false
    /// Report-a-problem sheet (#721); set to open it.
    @State private var feedbackModel: FeedbackViewModel?
    @State private var messageActionsTarget: SessionChatMessageActionsTarget?
    @State private var selectTextTarget: SessionChatSelectTextTarget?
    @State private var showPendingPromptsSheet = false
    @State private var toolDetailTarget: SessionChatToolDetailTarget?
    @State private var toolGroupTarget: SessionChatToolGroupTarget?
    @State private var childSessionTarget: ChildSessionNavigationTarget?
    @State private var terminalRoute: TerminalRoute?
    @State private var filesRoute: FilesRoute?
    @State private var showAttachmentSources = false
    @State private var showFilesPicker = false
    @State private var showPhotosPicker = false
    /// The drag-over card while images or files are dragged over the chat (#870).
    @State private var attachmentDropSummary: AttachmentDropSummary?
    @State private var selectedPhotoItems: [PhotosPickerItem] = []
    @State private var showSessionTodosSheet = false
    @State private var showSubagentsSheet = false
    @State private var holdingFinishedTodos = false
    @State private var sawUnfinishedTodos = false
    @State private var finishedHoldTask: Task<Void, Never>?
    /// Measured floating composer chrome height (composer + optional pending-prompts strip).
    @State private var composerOverlayHeight: CGFloat = 0
    /// The composer mode the measured height belongs to. A height measured for a new mode
    /// is the composer morphing: it lands at its end value at once, so the pills and the
    /// timeline take it on the composer's curve instead of jumping ahead of the shell.
    @State private var composerHeightKind: SessionChatComposerKind?
    /// True while the timeline takes a morphing composer height on the composer's curve.
    @State private var composerMorphing = false
    @State private var bottomSafeAreaInset: CGFloat = 0
    /// Keyboard overlap reported by `keyboardOverlapPadding`. Zero when hidden.
    @State private var keyboardOverlap: CGFloat = 0
    /// Set while the keyboard moves: the end-pinned timeline glides on the keyboard's
    /// curve, with the composer, instead of the inset spring's overshoot.
    @State private var keyboardGlideCurve: MessageListTimelineInsetCurve?
    /// Bumped by the Focus Composer keyboard shortcut.
    @State private var composerFocusRequest = 0
    @State private var keyboardInterruptOwner = UUID()
    /// False while another screen is pushed over this chat.
    @State private var isOnScreen = false
    /// This screen's lease on a view model it may share with the other Home layout.
    @State private var hostID = UUID()
    @State private var dictationDriver = ComposerDictationDriver()
    /// First-time dictation setup and the speech model pills (#1347).
    @State private var dictationSetup = DictationSetup()
    /// Speech models over the chat, from the setup card, the dictation pill or the mic past a no-model card.
    @State private var speechModelsRoute: DictationSetupRoute?
    /// Set once the server moved this session to another worktree; the chat rebinds there.
    @State private var movedWorktree: String?
    @State private var homeDisplayPreferences = HomeDisplayPreferences.shared
    /// The New session draft sheet open from the Run session in card (#1004).
    @State private var draftSheet: NewSessionCardRowKind?
    @Environment(\.homeProjects) private var homeProjects
    @Environment(\.refreshHomeWorktrees) private var refreshHomeWorktrees
    @Environment(\.showHomeWorktreeBranches) private var showHomeWorktreeBranches
    /// This screen's claim on Home's branch lookups.
    @State private var branchClaimOwner = UUID().uuidString
    @Environment(\.homeAddProject) private var homeAddProject
    @Environment(\.homeRunningCounts) private var homeRunningCounts

    private let session: SessionListItem
    private let injectedViewModel: SessionChatViewModel?
    /// Set when this chat is the trailing root of a tablet split view.
    private let detailControl: OpenCodeSplitPaneDetailControl?
    /// Replaces `dismiss()` when the chat is a split-view root with nothing to pop to.
    private let onLeaveSession: (() -> Void)?
    /// Set only by the Session Chat Playground: screens that load from a server (Changes,
    /// a child chat, Terminal, Files, Session context, tool groups) and the problem report
    /// do not open; their name is passed here instead.
    private let onUnavailableRoute: ((String) -> Void)?
    private let titleMenu: SessionChatTitleMenu?

    init(
        session: SessionListItem,
        viewModel: SessionChatViewModel? = nil,
        detailControl: OpenCodeSplitPaneDetailControl? = nil,
        onLeaveSession: (() -> Void)? = nil,
        onUnavailableRoute: ((String) -> Void)? = nil,
        titleMenu: SessionChatTitleMenu? = nil
    ) {
        self.session = session
        self.detailControl = detailControl
        self.onLeaveSession = onLeaveSession
        self.onUnavailableRoute = onUnavailableRoute
        self.titleMenu = titleMenu
        // Do not construct the ViewModel in `State(initialValue:)` — SwiftUI re-runs
        // View.init (and that expression) whenever the parent body refreshes, while
        // keeping one live `@State`. Eager make() was spawning bind storms and
        // exhausting URLSession.shared during compaction status churn.
        self.injectedViewModel = viewModel
    }

    /// Available after `.task` bootstrap, or on the first frame when injected; only
    /// read from content that is gated on `hasViewModel`.
    private var viewModel: SessionChatViewModel {
        (viewModelStorage ?? injectedViewModel)!
    }

    private var hasViewModel: Bool {
        viewModelStorage != nil || injectedViewModel != nil
    }

    /// Nothing exists on the server yet (#1004).
    private var isDraft: Bool {
        viewModel.uiState.draft != nil
    }

    private var draftContext: NewSessionDraftContext {
        NewSessionDraftContext(
            projects: homeProjects,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees,
            runningCounts: homeRunningCounts,
            missingDirectories: viewModel.missingFolderDirectories
        )
    }

    /// Temporarily off: bar currently only shows context usage.
    private static let showsSessionStatusBar = false

    var body: some View {
        Group {
            if hasViewModel {
                sessionChatBody
            } else {
                OpenCodeStatusStack(spinner: "session_chat.loading")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(OpenCodeColors.backgroundBase)
            }
        }
        // Hide system nav chrome on the root destination immediately — including the
        // pre-VM ProgressView — so NavigationStack never flashes the Liquid Glass
        // back button before OpenCodeTopBar mounts.
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .task(id: sessionNavigationTaskID) {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.sessionChat,
                presentation: ProductAnalytics.Presentation.route
            )
            let taskID = sessionNavigationTaskID
            switch SessionChatViewModelReuse.decision(
                currentTaskID: taskID,
                boundTaskID: viewModelTaskID,
                hasViewModel: viewModelStorage != nil
            ) {
            case .reuse:
                // Back from a pushed screen: `.onDisappear` stopped observing. Resume on
                // the same view model so the composer and timeline keep their state;
                // the timeline's warm path refreshes quietly.
                viewModel.attachHost(hostID)
                if !viewModel.hasCompletedInitialLoad {
                    await viewModel.loadMessages()
                }
            case .rebuild:
                dictationDriver.stop()
                viewModelStorage?.detachHost(hostID)
                // After a move every region binds to the new directory, so the handed-in
                // view model (bound to the old one) is not reused.
                viewModelStorage = (movedWorktree == nil ? injectedViewModel : nil) ?? Container.makeSessionChatViewModel(
                    sessionID: boundSession.id,
                    sessionTitle: session.title,
                    worktree: boundSession.worktree
                )
                viewModelTaskID = taskID
                // A view model handed over from the other Home layout may still be
                // observing and loaded; it keeps its subscription and timeline.
                viewModel.attachHost(hostID)
                if !viewModel.hasCompletedInitialLoad {
                    await viewModel.loadMessages()
                }
            }
        }
    }

    private var sessionNavigationTaskID: String {
        guard let movedWorktree else { return session.navigationID }
        return session.navigationID + "@" + movedWorktree
    }

    /// The session this chat shows: after a New session's first send, the created one rather than
    /// the placeholder the route keeps (#1427).
    private var currentSessionID: String {
        SessionChatMoveToWorktree.reboundSessionID(
            routeID: session.id,
            currentID: viewModelStorage?.uiState.sessionID
        )
    }

    /// The session as opened, in the worktree the server moved it to, or where a New session
    /// draft moved (or its first send created) the checkout.
    private var boundSession: SessionListItem {
        guard let movedWorktree else {
            guard hasViewModel else { return session }
            let directory = viewModel.uiState.directory
            guard !directory.isEmpty, directory != session.worktree else { return session }
            return SessionListItem(
                id: viewModel.uiState.sessionID,
                title: session.title,
                worktree: directory,
                parentID: session.parentID,
                directory: directory
            )
        }
        return SessionListItem(
            id: currentSessionID,
            title: session.title,
            worktree: movedWorktree,
            parentID: session.parentID,
            directory: movedWorktree
        )
    }

    // The modifier chain is split into small steps so each one type-checks quickly;
    // one long chain took the compiler several seconds and timed out on CI.
    private var sessionChatBody: some View {
        let sheets = sessionChatPickerSheets(sessionChatSheets(sessionChatLayout))
        let observed = sessionChatObservers(sessionChatDestinations(sheets))
        return sessionChatMoveToWorktree(sessionChatRoutes(sessionChatDialogs(sessionChatLifecycle(observed))))
            .sessionChatAttachmentDrop(
                isEnabled: attachmentDropEnabled,
                context: { attachmentDropContext },
                summary: $attachmentDropSummary,
                onDrop: { attachItemProviders($0, source: .drop) }
            )
            .overlay {
                if let summary = attachmentDropSummary {
                    OpenCodeDropOverlay(
                        variant: summary.rejected ? .reject : .accept,
                        title: OpenCodeText(summary.title),
                        subtitle: OpenCodeText(summary.subtitle),
                        previews: summary.previews.map(\.attachmentVariant)
                    )
                    .allowsHitTesting(false)
                    .transition(.opacity)
                }
            }
            .animation(.easeInOut(duration: 0.12), value: attachmentDropSummary)
            .onChange(of: attachmentDropEnabled) { _, enabled in
                if !enabled { attachmentDropSummary = nil }
            }
            .onChange(of: endingFailureLogLine, initial: true) { _, line in
                if let line { DiagnosticLog.info(.chat, line) }
            }
            .feedbackSheet(model: $feedbackModel)
            .newSessionDraftSheets(
                draft: viewModel.uiState.draft,
                presented: $draftSheet,
                addProject: homeAddProject,
                onSelectProject: { viewModel.selectDraftProject(key: $0) },
                onProjectAdded: { viewModel.selectDraftProject(addedPath: $0) },
                onSelectPlace: { viewModel.selectDraftPlace($0) },
                onSelectBase: { viewModel.selectDraftBaseBranch($0) },
                onLoadBases: { viewModel.loadDraftBaseBranches() }
            )
            .onChange(of: draftContext, initial: true) { _, context in
                viewModel.updateDraftContext(context)
                viewModel.refreshWorktreeInventory = refreshHomeWorktrees
            }
            .onChange(
                of: viewModel.shownBranchDirectories(moveProject: moveProject, draftWorktreeSheetOpen: draftSheet == .worktree),
                initial: true
            ) { _, directories in
                showHomeWorktreeBranches(branchClaimOwner, directories)
            }
            .onAppear {
                // Back from a pushed screen: claim again what onDisappear withdrew.
                showHomeWorktreeBranches(
                    branchClaimOwner,
                    viewModel.shownBranchDirectories(moveProject: moveProject, draftWorktreeSheetOpen: draftSheet == .worktree)
                )
            }
            .onDisappear { showHomeWorktreeBranches(branchClaimOwner, []) }
            .sessionChatImageViewer(
                state: viewModel.uiState.imageViewer,
                loader: viewModel.attachmentImageLoader,
                directory: boundSession.directory ?? boundSession.worktree,
                onIndexChange: { viewModel.showImageViewerPage($0) },
                onRetry: { viewModel.retryFullImage() },
                onDismiss: { viewModel.closeImageViewer() }
            )
            .environment(\.attachmentImageLoading, viewModel.attachmentImageLoader)
            .environment(\.attachmentImageDirectory, boundSession.directory ?? boundSession.worktree)
            .environment(\.openImageViewer, SessionChatOpenImageViewerAction { images, index, messageID in
                viewModel.openImageViewer(images: images, index: index, messageID: messageID)
            })
            .environment(\.openFullMessage) { target in
                logChatAction(ProductAnalytics.Action.chatShowFullMessage)
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionSelectText,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
                selectTextTarget = target
            }
    }

    private var sessionChatLayout: some View {
        // One read of the Screen Model state per pass: each read copies the whole state (#1224).
        let ui = viewModel.uiState
        return VStack(spacing: 0) {
            OpenCodeTopBarOverflowHost(
                isPresented: $menuExpanded,
                entries: sessionOverflowMenuEntries
            ) {
                OpenCodeTopBar(
                    title: ui.draft != nil
                        ? OpenCodeText(NewSessionDraftCopy.title)
                        : .verbatim(
                            titleMenu?.title
                                ?? (ui.sessionTitle.isEmpty ? session.title : ui.sessionTitle)
                        ),
                    subtitle: ui.draft != nil
                        ? OpenCodeText(NewSessionDraftCopy.draftSubtitle)
                        : .verbatim(ifPresent: ui.projectLabel),
                    subtitleLeading: {
                        if ui.draft != nil { return nil }
                        if ui.worktreeCheckout {
                            return .worktree
                        }
                        if let identity = ui.projectBadge?.identity {
                            return .badge(identity)
                        }
                        return nil
                    }(),
                    subtitleAccessory: .statusDot(ui.connectionStatus.openCodeStatus),
                    leading: OpenCodeSplitPane.detailLeading(detailControl, back: {
                        logChatAction(ProductAnalytics.Action.chatBack)
                        leaveSession()
                    }),
                    actions: [
                        .icon(.moreVert, accessibilityLabel: "session_chat.more_options") {
                            logChatAction(ProductAnalytics.Action.chatOpenOverflow)
                            ProductAnalytics.logScreenView(
                                screenId: ProductAnalytics.Screen.sessionOverflow,
                                presentation: ProductAnalytics.Presentation.overlay,
                                trigger: ProductAnalytics.Trigger.present
                            )
                            menuExpanded = true
                        },
                    ],
                    showDivider: true,
                    onTitleClick: titleMenu?.onClick
                )
            }

            // Hidden for now: status bar currently only shows context usage.
            // Session context remains available from the overflow menu.
            if Self.showsSessionStatusBar {
                OpenCodeSessionStatusBar(
                    contextUsageFraction: ui.contextUsageFraction,
                    onContextClick: {
                        logChatAction(ProductAnalytics.Action.chatOpenSessionContext)
                        showSessionContext = true
                    }
                )
            }

            if let archivedAt = ui.archivedAtEpochMs {
                OpenCodeInlineNotice(
                    message: OpenCodeText(LocalizedStringResource(
                        "session_chat.archived_banner",
                        defaultValue: "Archived \(RelativeTimeFormatting.format(epochMs: archivedAt))"
                    )),
                    variant: .banner,
                    action: ui.supportsArchivedSessions
                        ? OpenCodeInlineNoticeAction(title: "archived_sessions.unarchive") {
                            viewModel.unarchiveSession()
                        }
                        : nil
                )
                .accessibilityIdentifier("sessionChatArchivedBanner")
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .openCodeReadableColumn()
            }

            if ui.composer.isFolderMissing {
                OpenCodeInlineNotice(
                    message: OpenCodeText(SessionChatModelNotice.folderMissing),
                    tone: .error,
                    variant: .banner,
                    action: ui.draft?.usesProjectFolder == true
                        ? OpenCodeInlineNoticeAction(title: OpenCodeText(NewSessionDraftCopy.chooseProject)) {
                            draftSheet = .project
                        }
                        : nil
                )
                .accessibilityIdentifier("sessionChatFolderMissing")
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .openCodeReadableColumn()
            } else if let notice = ui.composer.modelNotice {
                OpenCodeInlineNotice(message: OpenCodeText(notice))
                    .padding(.horizontal, 16)
                    .padding(.bottom, 8)
                    .openCodeReadableColumn()
            }

            // Keyboard avoidance wraps only the timeline + composer so the top bar
            // stays fixed. Bottom alignment inside the modifier keeps multiline
            // growth above the keyboard (OPE-118) without sliding chrome under the
            // status bar.
            sessionChatTimelineArea
                .openCodeReadableColumn()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .keyboardOverlapPadding(overlap: $keyboardOverlap) {
                    keyboardGlideCurve = KeyboardOverlap.curve
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) {
                        keyboardGlideCurve = nil
                    }
                }
        }
        .background(OpenCodeColors.backgroundBase)
        .background {
            GeometryReader { geometry in
                Color.clear
                    .onAppear { bottomSafeAreaInset = geometry.safeAreaInsets.bottom }
                    .onChange(of: geometry.safeAreaInsets.bottom) { _, inset in
                        bottomSafeAreaInset = inset
                    }
            }
        }
    }

    private var sessionChatTimelineArea: some View {
        let ui = viewModel.uiState
        return ZStack(alignment: .bottom) {
            if let draft = ui.draft {
                NewSessionDraftContent(
                    draft: draft,
                    keyboardVisible: keyboardOverlap > 0,
                    // keyboardOverlapPadding already lifts this area above the keyboard;
                    // adding the overlap again pushed the card under the header.
                    bottomInset: sessionChatTimelineBottomInset(composerOverlayHeight)
                        + composerHomeIndicatorLift,
                    onOpenRow: { kind in draftSheet = kind }
                )
                .transition(.opacity)
            } else {
                sessionChatTimeline
            }

            switch composerStyle {
            case .outlineFade:
                // The timeline draws its own scrim under its floating pills.
                if ui.draft != nil {
                    OpenCodeSessionComposerScrim(solidHeight: composerScrimSolidHeight)
                }
            case .docked:
                EmptyView()
            }

            OpenCodeSnackbarHost(
                message: ui.snackbar.mapToOpenCodeSnackbarMessage(),
                onDismissed: { viewModel.consumeSnackbar() },
                onAction: { message in
                    guard message.id == viewModel.uiState.snackbar?.id else { return }
                    switch viewModel.uiState.snackbar?.action {
                    case let .retrySideQuestion(id):
                        viewModel.retrySideQuestions(id: id)
                    case .retryNewSession:
                        Task { await viewModel.retryDraftSend() }
                    case .retryStalledSend:
                        viewModel.retryStalledSend()
                    case nil:
                        break
                    }
                },
                bottomMargin: SessionChatCornerSlotsLayout.gapAboveComposer
            )
            // Covers the pills and the last row for a moment; the timeline never moves for it.
            // Sit just above the measured composer, like Android; 168 only
            // covers the first frame before the composer reports its height.
            .padding(.bottom, (composerOverlayHeight > 0 ? composerOverlayHeight : 168) + composerHomeIndicatorLift)

            // Its own host, so a dictation Undo never queues behind or replaces another message.
            DictationNoticeHost(
                notice: ui.dictationNotice,
                onUndo: { viewModel.undoDictationNotice() },
                onDismissed: { viewModel.dismissDictationNotice(id: $0) }
            )
            .padding(.bottom, (composerOverlayHeight > 0 ? composerOverlayHeight : 168) + composerHomeIndicatorLift)

            VStack(spacing: 0) {
                if SessionChatComposerKind.resolve(isChildSession: session.parentID != nil, uiState: ui) == .prompt,
                   ui.dictation == nil {
                    if ui.atSuggestionsVisible {
                        OpenCodeComposerSuggestionOverlay(
                            items: ui.atSuggestions.map { suggestion in
                                OpenCodeComposerSuggestionItem(
                                    id: suggestion.id,
                                    title: suggestion.title,
                                    subtitle: suggestion.subtitle,
                                    leadingIcon: suggestion.leadingIcon
                                )
                            },
                            emptyMessage: String(localized: "session_chat.suggestion.no_matches", defaultValue: "No matches"),
                            onSelect: { item in
                                viewModel.selectAtSuggestion(agentName: item.id)
                            }
                        )
                        .padding(.horizontal, 12)
                        .padding(.bottom, 4)
                    } else if ui.slashSuggestionsVisible {
                        OpenCodeComposerSuggestionOverlay(
                            items: ui.slashSuggestions.map { suggestion in
                                OpenCodeComposerSuggestionItem(
                                    id: suggestion.id,
                                    title: suggestion.title,
                                    subtitle: suggestion.commandName == SessionGoalKickoff.commandName
                                        ? SessionChatGoalCopy.commandSubtitle(shownGoal?.goal) ?? suggestion.subtitle
                                        : suggestion.subtitle,
                                    badge: suggestion.badge
                                )
                            },
                            emptyMessage: String(localized: "session_chat.suggestion.no_commands", defaultValue: "No commands"),
                            onSelect: { item in
                                viewModel.selectSlashSuggestion(commandName: item.id)
                            }
                        )
                        .padding(.horizontal, 12)
                        .padding(.bottom, 4)
                    }
                }
                VStack(spacing: 0) {
                    // Suggestions float above this stack. Corner pills float over the
                    // timeline, which reserves their row (`SessionChatCornerSlotsLayout`).
                    if let notice = ui.sideQuestions.unsupportedNotice {
                        OpenCodeInlineNotice(message: OpenCodeText(notice), variant: .banner)
                            .padding(.horizontal, 12)
                            .padding(.bottom, 6)
                    }
                    composer
                        .sessionChatPanelPulse(trigger: ui.inboxPanelPulse)
                }
                // Match home SessionList dock measurement — preference keys from a
                // background GeometryReader were staying at 0, so timeline clearance
                // never applied (LLDB: adjustedContentInset all zero, no footer).
                .background {
                    GeometryReader { geometry in
                        Color.clear
                            .onAppear {
                                composerOverlayHeight = geometry.size.height
                                composerHeightKind = composerKind
                            }
                            .onChange(of: geometry.size.height) { _, height in
                                guard abs(composerOverlayHeight - height) > 0.5 else { return }
                                let morphs = composerHeightKind != composerKind
                                composerHeightKind = composerKind
                                if morphs {
                                    composerMorphing = true
                                    withAnimation(OpenCodeSessionComposer.morphAnimation) {
                                        composerOverlayHeight = height
                                    }
                                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                                        composerMorphing = false
                                    }
                                } else {
                                    composerOverlayHeight = height
                                }
                            }
                    }
                }
            }
            // The composer animates its own morph, but its frame comes from here: without
            // this the frame jumps to the new height and the old content animates inside it
            // from the top. Animating it here keeps the bottom edge still and grows the top.
            .animation(OpenCodeSessionComposer.morphAnimation, value: composerKind)
            .animation(OpenCodeSessionComposer.morphAnimation, value: ui.dictation != nil)
            .padding(.bottom, composerHomeIndicatorLift)
        }
    }

    /// The timeline is a child view, so its body runs in its own pass (#1224). Only what the
    /// screen owns is handed in; the pane reads the Screen Model itself.
    private var sessionChatTimeline: some View {
        SessionChatTimelinePane(
            viewModel: viewModel,
            isChildSession: session.parentID != nil,
            layout: SessionChatTimelinePane.Layout(
                bottomOverlayInset: sessionChatTimelineBottomInset(composerOverlayHeight)
                    + composerHomeIndicatorLift
                    + keyboardOverlap,
                bottomOverlayCurve: composerMorphing
                    ? OpenCodeSessionComposer.morphCurve
                    : keyboardGlideCurve,
                composerScrimHeight: composerStyle == .outlineFade
                    ? composerScrimSolidHeight + keyboardOverlap
                    : nil,
                keyboardVisible: keyboardOverlap > 0,
                holdingFinishedTodos: holdingFinishedTodos,
                sheetHidesFloatStack: showSessionTodosSheet || showSubagentsSheet,
                dictationPill: dictationDriver.support.showsMic ? dictationSetup.state.pill : nil
            ),
            actions: sessionChatTimelineActions
        )
    }

    private var sessionChatTimelineActions: SessionChatTimelinePane.Actions {
        SessionChatTimelinePane.Actions(
            onActivityTap: handleActivityTap,
            onActivityClose: handleActivityClose,
            onSessionBranchTap: {
                logChatAction(ProductAnalytics.Action.chatOpenChanges)
                changesTarget = viewModel.uiState.changesNavigationTarget(worktree: boundSession.worktree)
            },
            onSessionTodosTap: {
                guard !blocksSessionTodosSheet else { return }
                logChatAction(ProductAnalytics.Action.chatOpenTodos)
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionTodos,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
                showSessionTodosSheet = true
            },
            onMessageActionsTap: { target in
                logChatAction(ProductAnalytics.Action.chatOpenMessageActions)
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionMessageActions,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
                messageActionsTarget = target
            },
            onToolDetailTap: { target in
                logChatAction(ProductAnalytics.Action.chatOpenToolDetail)
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionToolDetail,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
                toolDetailTarget = target
            },
            onToolGroupTap: { target in
                logChatAction(ProductAnalytics.Action.chatOpenToolGroup)
                toolGroupTarget = target
            },
            onChildSessionTap: { sessionID, title in
                logChatAction(ProductAnalytics.Action.chatOpenChildSession)
                childSessionTarget = ChildSessionNavigationTarget(
                    sessionID: sessionID,
                    sessionTitle: title,
                    worktree: boundSession.worktree,
                    optimisticNavigationInstanceID: nil,
                    parentID: currentSessionID
                )
            },
            onChangesReviewTap: { assistantMessageID, initialFilePath in
                logChatAction(ProductAnalytics.Action.chatOpenChangesFromTool)
                openLastTurnChanges(
                    assistantMessageID: assistantMessageID,
                    initialFilePath: initialFilePath
                )
            },
            onNewGoal: {
                viewModel.startNewGoal()
                composerFocusRequest += 1
            }
        )
    }

    private func handleActivityTap(_ item: SessionChatActivityItem) {
        switch item {
        case .reviewPermission:
            viewModel.showPermissionDock()
        case .answerQuestion:
            viewModel.showQuestionDock()
        case let .subagents(pill):
            if pill.needsInput, viewModel.openWaitingSubagentRequest() { return }
            logChatAction(ProductAnalytics.Action.chatOpenSubagents)
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.sessionSubagents,
                presentation: ProductAnalytics.Presentation.sheet,
                trigger: ProductAnalytics.Trigger.present
            )
            showSubagentsSheet = true
        case .sideQuestionsFailed:
            viewModel.retrySideQuestions()
        case .sideQuestionsReady:
            viewModel.openSideQuestionAnswer()
        case .queued:
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.sessionPendingPrompts,
                presentation: ProductAnalytics.Presentation.sheet,
                trigger: ProductAnalytics.Trigger.present
            )
            showPendingPromptsSheet = true
        case .thinking:
            viewModel.openLiveThought()
        case .dictation:
            if dictationSetup.state.pill == .invite { resignComposerKeyboard() }
            if let route = dictationSetup.tapPill() { speechModelsRoute = route }
        case .requestFailed, .sideQuestionsRunning:
            break
        }
    }

    private func handleActivityClose(_ item: SessionChatActivityItem) {
        if case .sideQuestionsFailed = item {
            viewModel.dismissFailedSideQuestions()
        } else if item == .dictation(.invite) {
            dictationSetup.dismissInvite()
        }
    }

    private func sessionChatSheets(_ content: some View) -> some View {
        content
            .sessionChatSideQuestionAnswerSheet(
                answer: viewModel.uiState.sideQuestions.presentedAnswer,
                onCopy: { viewModel.sideQuestionAnswerCopied() },
                onClose: { viewModel.closeSideQuestionAnswer() }
            )
            .onChange(of: viewSheetOpen, initial: true) { _, open in
                viewModel.setScreenSheetOpen(open)
            }
            .sessionChatViewOptionsSheet(
                isPresented: $showViewOptions,
                supportsFollowUpDelivery: viewModel.uiState.composer.supportsFollowUpDelivery,
                onFollowUpDelivery: { viewModel.setFollowUpDelivery($0) }
            )
            .sessionChatMessageActionsSheet(
                target: $messageActionsTarget,
                selectTextTarget: $selectTextTarget,
                onRevertMessage: { viewModel.revertMessage($0) },
                onForkFromMessage: { viewModel.openForkDialog(atMessageID: $0) }
            )
            .sessionChatSelectTextSheet(target: $selectTextTarget)
            .sessionChatPendingPromptsSheet(
                isPresented: $showPendingPromptsSheet,
                prompts: viewModel.uiState.pendingPrompts,
                onSteer: { viewModel.steerPendingPrompt($0) },
                onQueue: { viewModel.queuePendingPrompt($0) },
                onDelete: { viewModel.cancelPendingPrompt($0) },
                onClearAll: { viewModel.clearPendingPrompts() }
            )
            .onChange(of: viewModel.uiState.pendingPrompts.count) { _, count in
                if count == 0 {
                    showPendingPromptsSheet = false
                }
            }
            .sessionChatToolDetailSheet(
                target: $toolDetailTarget,
                onFailureAction: { action in
                    switch action {
                    case .pickModel:
                        openModelPicker()
                    case .compact:
                        viewModel.compactCurrentSession()
                    case .copy:
                        break
                    }
                },
                onOpenLink: { openServerLink($0) }
            )
            // The thought opened from the Thinking pill. The Screen Model owns it, so the text
            // keeps streaming in and settles in place (#1118). It rests at half height from the
            // first frame, so streaming grows the body inside it and never moves the sheet or its footer.
            .sessionChatToolDetailSheet(
                target: Binding(
                    get: { viewModel.uiState.presentedThought?.detailTarget },
                    set: { if $0 == nil { viewModel.closeThought() } }
                ),
                onOpenLink: { openServerLink($0) },
                height: .half,
                followsBottom: viewModel.uiState.presentedThought?.isStreaming == true
            )
            // Waits for any view-owned sheet to close so the picker never stacks on one.
            .sessionChatTimelineStylePicker(
                isPresented: viewModel.uiState.timelineStylePickerVisible && !viewSheetOpen,
                styles: SessionChatTimelineStyle.allCases,
                currentStyle: SessionChatDisplayPreferences.shared.timelineStyle,
                onUse: { viewModel.chooseTimelineStyleFromPicker($0) },
                onDismiss: { viewModel.dismissTimelineStylePicker() }
            )
            .sessionChatBackgroundWorkSheet(
                isPresented: $showSubagentsSheet,
                subagents: viewModel.uiState.subagents,
                shells: viewModel.uiState.shells,
                doneUnseen: viewModel.uiState.backgroundWorkDoneUnseen,
                onDoneVisibleChange: { viewModel.setBackgroundWorkDoneVisible($0) },
                onOpen: { subagent in
                    guard let childID = subagent.childSessionID else { return }
                    logChatAction(ProductAnalytics.Action.chatOpenChildSession)
                    childSessionTarget = ChildSessionNavigationTarget(
                        sessionID: childID,
                        sessionTitle: subagent.title ?? subagent.agentName,
                        worktree: boundSession.worktree,
                        optimisticNavigationInstanceID: nil,
                        parentID: currentSessionID
                    )
                },
                onOpenShell: { shell in
                    ProductAnalytics.logScreenView(
                        screenId: ProductAnalytics.Screen.sessionShellOutput,
                        presentation: ProductAnalytics.Presentation.sheet,
                        trigger: ProductAnalytics.Trigger.present
                    )
                    viewModel.openShellOutput(id: shell.id)
                }
            )
            .sessionChatShellOutputSheet(
                state: viewModel.uiState.shellOutput,
                onCopy: { viewModel.shellOutputCopied() },
                onStop: { viewModel.stopShell(id: $0) },
                onDismiss: { viewModel.closeShellOutput() }
            )
            // Output is read only while its sheet is up and the app is active.
            .task(id: shellOutputWatchKey) {
                guard viewModel.uiState.shellOutput != nil, scenePhase == .active else { return }
                await viewModel.watchShellOutput()
            }
            .sessionChatGoalSheet(
                state: shownGoal,
                onDismiss: { viewModel.closeGoalSheet() },
                onAction: { viewModel.performGoalAction($0) },
                onNewGoal: {
                    viewModel.startNewGoal()
                    composerFocusRequest += 1
                }
            )
            .sessionChatTodosSheet(
                isPresented: $showSessionTodosSheet,
                todos: viewModel.uiState.sessionTodos,
                completedCount: viewModel.uiState.sessionTodoCompletedCount,
                totalCount: max(viewModel.uiState.sessionTodoTotalCount, 1)
            )
            .sessionChatPickerSheet(
                activePicker: $activePicker,
                activeModelProviderID: $activeModelProviderID,
                modelFilterText: $modelFilterText,
                modelTab: $modelPickerTab,
                favoritesEditor: modelFavoritesEditor,
                modelOptionsDraft: modelOptionsDraft,
                composer: viewModel.uiState.composer,
                preferences: viewModel.modelPreferences,
                actions: SessionChatModelPickerActions(
                    onSelectModel: { viewModel.selectModel($0) },
                    onToggleFavorite: { viewModel.toggleFavoriteModel($0) },
                    onManageModels: { showManageModels = true },
                    onSelectMode: { viewModel.selectMode($0) },
                    onSelectVariant: { viewModel.selectVariant($0) },
                    onApplyModelOptions: { viewModel.applyModelOptions(variant: $0, fast: $1) }
                )
            )
    }

    private func sessionChatPickerSheets(_ content: some View) -> some View {
        content
            .openCodeBottomSheet(isPresented: attachmentSourcesBinding, title: "session_chat.attachment_source.title") {
                let sources = composerAttachmentSources
                if sources.photos {
                    OpenCodeBottomSheetEntry(
                        title: sources.acceptsAnyType
                            ? "session_chat.attachment_source.media"
                            : "session_chat.attachment_source.photos",
                        startDecorator: .icon(.description),
                        action: {
                            logAttachmentSourceAction(ProductAnalytics.Action.attachPickPhotos)
                            showAttachmentSources = false
                            showPhotosPicker = true
                        }
                    )
                }
                if sources.files {
                    OpenCodeBottomSheetEntry(
                        title: "session_chat.attachment_source.files",
                        startDecorator: .icon(.folder),
                        action: {
                            logAttachmentSourceAction(ProductAnalytics.Action.attachPickFiles)
                            showAttachmentSources = false
                            showFilesPicker = true
                        }
                    )
                }
                if sources.logFile {
                    OpenCodeBottomSheetEntry(
                        title: "session_chat.attachment_source.log_file",
                        startDecorator: .icon(.list),
                        action: {
                            logAttachmentSourceAction(ProductAnalytics.Action.attachPickLogFile)
                            showAttachmentSources = false
                            attachDiagnosticLog()
                        }
                    )
                }
            }
            .openCodeBottomSheet(
                isPresented: commandsSheetBinding,
                title: viewModel.uiState.mcpPageVisible ? "session_chat.commands.mcp_title" : "session_chat.commands.title",
                leadingAction: commandsSheetLeadingAction
            ) {
                if viewModel.uiState.mcpPageVisible {
                    SessionChatMcpServersSheetContent(
                        servers: viewModel.uiState.mcpServers,
                        loading: viewModel.uiState.mcpLoading,
                        errorMessage: viewModel.uiState.mcpErrorMessage,
                        summary: viewModel.uiState.mcpSummary
                    )
                } else {
                    CommandsActionTileGrid(
                        actions: viewModel.uiState.visibleClientSlashActions,
                        canMutate: !OptimisticSessionCreate.isPlaceholder(viewModel.uiState.sessionID) &&
                            viewModel.uiState.canMutate,
                        mcpBadge: viewModel.uiState.mcpSummary.actionTileBadge,
                        run: { viewModel.runClientSlashAction($0) }
                    )
                }
            }
            .photosPicker(
                isPresented: $showPhotosPicker,
                selection: $selectedPhotoItems,
                matching: composerAttachmentSources.acceptsAnyType ? .any(of: [.images, .videos]) : .images
            )
            .fileImporter(
                isPresented: $showFilesPicker,
                allowedContentTypes: composerAttachmentSources.acceptsAnyType
                    ? [.item]
                    : [.image, .pdf, .text, .sourceCode],
                allowsMultipleSelection: true
            ) { result in
                guard case let .success(urls) = result else { return }
                Task { await viewModel.addAttachmentFiles(urls) }
            }
    }

    private func sessionChatDestinations(_ content: some View) -> some View {
        content
            // Manage models reads only the loaded catalog and on-device preferences, so it opens
            // in the Playground too (no `availableRoute`): the same push as in production.
            .navigationDestination(isPresented: $showManageModels) {
                ManageModelsView(
                    options: { viewModel.uiState.composer.modelOptions },
                    preferences: { viewModel.modelPreferences },
                    onSetVisible: { viewModel.setModelVisible($0, visible: $1) },
                    onProviderAction: { viewModel.setProviderVisibility($0, action: $1) }
                )
            }
            .navigationDestination(isPresented: availableRoute($showSessionContext)) {
                SessionContextView(sessionID: viewModel.uiState.sessionID, worktree: boundSession.worktree)
            }
            .navigationDestination(item: availableRoute($changesTarget)) { target in
                ChangesView(
                    sessionID: target.sessionID,
                    worktree: target.worktree,
                    messageID: target.messageID,
                    initialSource: target.initialSource,
                    initialFilePath: target.initialFilePath
                )
            }
            .navigationDestination(item: availableRoute($toolGroupTarget)) { target in
                SessionChatToolGroupView(
                    target: target,
                    worktree: boundSession.worktree,
                    parentSessionID: currentSessionID,
                    supportsSessionMessageDiff: viewModel.uiState.supportsSessionMessageDiff,
                    makeChangesTarget: { assistantMessageID, initialFilePath in
                        viewModel.uiState.fileChangeNavigationTarget(
                            worktree: boundSession.worktree,
                            assistantMessageID: assistantMessageID,
                            initialFilePath: initialFilePath
                        )
                    },
                    lastTurnDiffUnavailable: lastTurnDiffUnavailable(assistantMessageID: target.messageID)
                )
            }
            .navigationDestination(item: availableRoute($childSessionTarget)) { target in
                SessionChatView(session: target.sessionListItem)
            }
            .onChange(of: showSessionContext) { _, open in
                if open { refuseRoute("Session context") { showSessionContext = false } }
            }
            .onChange(of: changesTarget != nil) { _, open in
                if open { refuseRoute("Changes") { changesTarget = nil } }
            }
            .onChange(of: toolGroupTarget != nil) { _, open in
                if open { refuseRoute("Tool groups") { toolGroupTarget = nil } }
            }
            .onReceive(NotificationCenter.default.publisher(for: .openCodeNewSessionFromKeyboard)) { _ in
                // ⌘N from a subagent chat: show the new session instead of the child.
                childSessionTarget = nil
            }
            .onChange(of: childSessionTarget != nil) { _, open in
                if open { refuseRoute("Opening a subagent") { childSessionTarget = nil } }
            }
            .onChange(of: terminalRoute != nil) { _, open in
                if open { refuseRoute("Terminal") { terminalRoute = nil } }
            }
            .onChange(of: filesRoute != nil) { _, open in
                if open { refuseRoute("Files") { filesRoute = nil } }
            }
    }

    /// The route as is, or one that never presents while the playground refuses routes.
    private func availableRoute<Target>(_ route: Binding<Target?>) -> Binding<Target?> {
        onUnavailableRoute == nil ? route : .constant(nil)
    }

    private func availableRoute(_ route: Binding<Bool>) -> Binding<Bool> {
        onUnavailableRoute == nil ? route : .constant(false)
    }

    private func refuseRoute(_ name: String, reset: () -> Void) {
        guard let onUnavailableRoute else { return }
        reset()
        onUnavailableRoute(name)
    }

    private func sessionChatObservers(_ content: some View) -> some View {
        content
            .onChange(of: activePicker) { _, picker in
                if picker != .model {
                    activeModelProviderID = nil
                    modelFilterText = ""
                }
                if let picker {
                    ProductAnalytics.logScreenView(
                        screenId: pickerScreenId(picker),
                        presentation: ProductAnalytics.Presentation.sheet,
                        trigger: ProductAnalytics.Trigger.present
                    )
                }
            }
            .onChange(of: viewModel.uiState.forkResultVisible) { _, visible in
                guard visible else { return }
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionForkResult,
                    presentation: ProductAnalytics.Presentation.dialog,
                    trigger: ProductAnalytics.Trigger.present
                )
            }
            .onChange(of: viewModel.uiState.shouldLeaveSession) { _, shouldLeave in
                if shouldLeave {
                    leaveSession()
                }
            }
            .onChange(of: viewModel.uiState.permissionRequest?.id) { _, _ in
                dismissSessionTodosSheetIfBlocked()
            }
            .onChange(of: viewModel.uiState.questionRequest?.id) { _, _ in
                dismissSessionTodosSheetIfBlocked()
            }
            .onChange(of: viewModel.uiState.sessionTodosFinished) { _, finished in
                updateFinishedTodosHold(finished: finished)
            }
            .onChange(of: viewModel.uiState.sessionTodos.isEmpty) { _, isEmpty in
                if isEmpty {
                    finishedHoldTask?.cancel()
                    holdingFinishedTodos = false
                    sawUnfinishedTodos = false
                    showSessionTodosSheet = false
                } else if !viewModel.uiState.sessionTodosFinished {
                    sawUnfinishedTodos = true
                }
            }
            .onChange(of: selectedPhotoItems) { _, items in
                guard !items.isEmpty else { return }
                Task { await importPhotos(items) }
            }
    }

    private func sessionChatLifecycle(_ content: some View) -> some View {
        content
            .openCodeDialog(
                isPresented: deleteDialogBinding,
                title: "session_chat.delete_dialog.title",
                subtitle: deleteDialogMessage,
                primaryOption: OpenCodeDialogOption(
                    title: "session_chat.delete_dialog.confirm",
                    enabled: !viewModel.uiState.isLifecycleActionInFlight
                ) {
                    ProductAnalytics.logUserAction(
                        screenId: ProductAnalytics.Screen.sessionDeleteConfirm,
                        actionId: ProductAnalytics.Action.chatDeleteConfirm
                    )
                    showDeleteConfirmation = false
                    viewModel.deleteSession()
                },
                secondaryOption: OpenCodeDialogOption(
                    title: "common.cancel",
                    enabled: !viewModel.uiState.isLifecycleActionInFlight
                ) {
                    ProductAnalytics.logUserAction(
                        screenId: ProductAnalytics.Screen.sessionDeleteConfirm,
                        actionId: ProductAnalytics.Action.chatDeleteCancel
                    )
                    showDeleteConfirmation = false
                }
            )
            .onAppear {
                isOnScreen = true
            }
            .onDisappear {
                isOnScreen = false
                dictationDriver.stop()
                viewModelStorage?.detachHost(hostID)
            }
            .onChange(of: scenePhase) { _, phase in
                guard viewModelStorage != nil else { return }
                if phase == .background {
                    // Stop the microphone now; the card follows when the model publishes.
                    dictationDriver.stop()
                    viewModel.cancelDictationForBackground()
                } else if phase == .active {
                    Task { await dictationDriver.refreshSupport() }
                }
            }
            .onChange(of: composerKind) { _, kind in
                // After this pass's height change has been measured: a mode change that
                // keeps the height must not make the next typing growth animate.
                DispatchQueue.main.async { composerHeightKind = kind }
                if kind != .prompt {
                    viewModel.cancelDictationForModeChange()
                }
            }
            .onChange(of: DictationSessionDemand(viewModel.uiState.dictation)) { _, demand in
                dictationDriver.apply(demand, to: viewModel.dictationRegion)
            }
            .onChange(of: dictationSetup.store.lastEvent) { _, event in
                dictationSetup.follow(event)
            }
            .onChange(of: dictationSetup.store.activeModel?.id) { _, _ in
                // A model turned ready, or the one in use went: the mic follows.
                Task { await dictationDriver.refreshSupport() }
            }
            .sheet(isPresented: Binding(get: { speechModelsRoute != nil }, set: { if !$0 { speechModelsRoute = nil } })) {
                NavigationStack { SpeechModelsView(opening: speechModelsRoute == .search ? .search : nil) }
            }
            .task {
                await dictationDriver.refreshSupport()
            }
            .openCodeKeyboardShortcut(
                .focusComposer,
                action: acceptsComposerFocusShortcut ? { composerFocusRequest += 1 } : nil
            )
            .openCodeKeyboardShortcut(
                .commandPalette,
                action: acceptsComposerFocusShortcut ? { handleComposerAction(.openCommands) } : nil
            )
            .openCodeKeyboardShortcut(
                .modelPicker,
                action: acceptsComposerFocusShortcut ? { handleComposerAction(.selectModel) } : nil
            )
            .modifier(promptChordPublisher(.promptPrimary))
            .modifier(promptChordPublisher(.promptAlwaysAllow))
            .modifier(promptChordPublisher(.promptReject))
            .modifier(promptChordPublisher(.promptRejectWithNote))
            // Esc twice interrupts the running turn, like the TUI; same path as Stop.
            .onChange(of: isOnScreen && keyboardInterruptAvailable, initial: true) { _, available in
                OpenCodeEscapeRouter.shared.setInterrupt(
                    keyboardInterruptOwner,
                    interrupt: available ? { Task { await viewModel.abortSession() } } : nil
                )
            }
            .onDisappear {
                OpenCodeEscapeRouter.shared.setInterrupt(keyboardInterruptOwner, interrupt: nil)
            }
    }

    /// ⌘⏎, ⌥⌘⏎, ⌘⌫ on the visible permission or question prompt, listed under the
    /// title of what they do now. They read the prompt when they fire and press
    /// the same button path, so a disabled button or a reply in flight does nothing.
    private func promptChordPublisher(_ shortcut: OpenCodeKeyboardShortcut) -> SessionChatPromptChordPublisher {
        let applies = isOnScreen && (composerKind == .permission || composerKind == .question) &&
            !showPhotosPicker && !showFilesPicker
        let outcome = applies ? OpenCodePromptChordRule.outcome(shortcut, state: composerState.promptChordState) : nil
        return SessionChatPromptChordPublisher(
            shortcut: shortcut,
            title: outcome?.title,
            action: outcome == nil ? nil : {
                let state = composerState
                guard let outcome = OpenCodePromptChordRule.outcome(shortcut, state: state.promptChordState),
                      let action = state.action(for: outcome)
                else { return }
                handleComposerAction(action)
            }
        )
    }

    /// The session is busy and Stop is enabled, so Esc can interrupt it.
    private var keyboardInterruptAvailable: Bool {
        viewModel.uiState.sessionStatusLabel != nil &&
            !viewModel.uiState.isAborting &&
            viewModel.uiState.canMutate
    }

    private func sessionChatDialogs(_ content: some View) -> some View {
        content
            .openCodeDialog(
                isPresented: renameDialogBinding,
                title: "session_chat.rename_dialog.title",
                primaryOption: OpenCodeDialogOption(
                    title: "session_chat.rename_dialog.save",
                    enabled: !viewModel.uiState.rename.isSubmitting &&
                        viewModel.uiState.canMutate
                ) {
                    Task { await viewModel.confirmRenameSession() }
                },
                secondaryOption: OpenCodeDialogOption(
                    title: "common.cancel",
                    enabled: !viewModel.uiState.rename.isSubmitting,
                    action: viewModel.cancelRenameSession
                ),
                textField: OpenCodeDialogTextField(
                    text: Binding(
                        get: { viewModel.uiState.rename.draftTitle },
                        set: viewModel.updateRenameDraft
                    ),
                    hint: "session_chat.title_hint",
                    enabled: !viewModel.uiState.rename.isSubmitting,
                    errorMessage: viewModel.uiState.rename.errorMessage
                )
            )
            .openCodeDialog(
                isPresented: forkDialogBinding,
                title: "session_chat.fork_dialog.title",
                primaryOption: OpenCodeDialogOption(
                    title: "session_chat.fork_dialog.confirm",
                    enabled: !viewModel.uiState.forkSubmitting &&
                        viewModel.uiState.canMutate
                ) {
                    viewModel.confirmFork()
                },
                secondaryOption: OpenCodeDialogOption(
                    title: "common.cancel",
                    enabled: !viewModel.uiState.forkSubmitting,
                    action: viewModel.cancelForkDialog
                ),
                textField: OpenCodeDialogTextField(
                    text: Binding(
                        get: { viewModel.uiState.forkDraftTitle },
                        set: viewModel.updateForkDraft
                    ),
                    hint: "session_chat.title_hint",
                    enabled: !viewModel.uiState.forkSubmitting,
                    // Already localised by the commands region, or the server's own error.
                    errorMessage: .verbatim(ifPresent: viewModel.uiState.forkErrorMessage)
                )
            )
            .openCodeDialog(
                isPresented: forkResultDialogBinding,
                title: "session_chat.fork_result.title",
                subtitle: forkResultMessage,
                primaryOption: OpenCodeDialogOption(title: "session_chat.fork_result.open") {
                    viewModel.chooseForkOpen()
                },
                secondaryOption: OpenCodeDialogOption(title: "session_chat.fork_result.stay_here") {
                    viewModel.chooseForkStay()
                }
            )
    }

    /// The session title is server content and stays an argument.
    private var deleteDialogMessage: OpenCodeText {
        let title = viewModel.uiState.sessionTitle
        return OpenCodeText(LocalizedStringResource(
            "session_chat.delete_dialog.message",
            defaultValue: "Delete session “\(title)”?"
        ))
    }

    /// The forked session's title is server content and stays an argument.
    private var forkResultMessage: OpenCodeText {
        let title = viewModel.uiState.forkedSessionTitle
        return OpenCodeText(LocalizedStringResource(
            "session_chat.fork_result.message_ready",
            defaultValue: "“\(title)” is ready."
        ))
    }

    /// Screens the view model asks to open: a replacement session, Terminal, and Files.
    private func sessionChatRoutes(_ content: some View) -> some View {
        content
            .onChange(of: viewModel.uiState.pendingSessionReplace) { _, _ in
                if let target = viewModel.uiState.pendingSessionReplace {
                    if OptimisticSessionCreate.isPlaceholder(target.sessionID) {
                        // `/new`: the draft starts in this chat's checkout unless one is kept.
                        let directory = NewSessionDraftLauncher.open(
                            start: NewSessionDraftStart.fromDirectory(
                                target.worktree,
                                projects: homeProjects,
                                worktreesEnabled: homeDisplayPreferences.showsWorktrees
                            )
                        )
                        childSessionTarget = ChildSessionNavigationTarget(
                            sessionID: target.sessionID,
                            sessionTitle: target.sessionTitle,
                            worktree: directory,
                            optimisticNavigationInstanceID: target.optimisticNavigationInstanceID
                        )
                    } else {
                        childSessionTarget = target
                    }
                    viewModel.consumePendingSessionReplace()
                }
            }
            .onChange(of: viewModel.uiState.pendingTerminalOpen) { _, _ in
                if let target = viewModel.uiState.pendingTerminalOpen {
                    terminalRoute = TerminalRoute(worktree: target.worktree, projectTitle: target.projectTitle)
                    viewModel.consumePendingTerminalOpen()
                }
            }
            .navigationDestination(item: availableRoute($terminalRoute)) { route in
                TerminalView(worktree: route.worktree, projectTitle: route.projectTitle, ptyId: route.ptyId)
            }
            .onChange(of: viewModel.uiState.pendingFilesOpen) { _, _ in
                if let target = viewModel.uiState.pendingFilesOpen {
                    filesRoute = FilesRoute(worktree: target.worktree)
                    viewModel.consumePendingFilesOpen()
                }
            }
            .navigationDestination(item: availableRoute($filesRoute)) { route in
                FilesView(worktree: route.worktree)
            }
    }

    /// Home-indicator lift for the floating composer. The timeline host ignores
    /// the bottom safe area so messages can fade to the physical edge; the
    /// composer stays above the indicator unless the keyboard already replaced it.
    private var composerHomeIndicatorLift: CGFloat {
        keyboardOverlap > 0 ? 0 : bottomSafeAreaInset
    }

    /// Read here so a flag changed in Settings applies on return to Session Chat.
    private var composerStyle: SessionComposerStyle {
        SessionComposerStyle.resolve(dockedEnabled: FeatureFlags.shared.isEnabled(.sessionComposerDocked))
    }

    /// From the bottom of the timeline area to the composer's top edge.
    private var composerScrimSolidHeight: CGFloat {
        sessionChatTimelineBottomInset(composerOverlayHeight)
            - OpenCodeBottomFade.overhang
            + composerHomeIndicatorLift
    }

    /// The goal the screen shows: none in a subagent session (a goal belongs to one session).
    private var shownGoal: SessionChatGoalUiState? {
        session.parentID == nil ? viewModel.uiState.goal : nil
    }

    /// A `/goal …` draft's hint, count and Send rule; nil for any other draft.
    private var goalDraft: SessionChatGoalDraftUiState? {
        guard session.parentID == nil else { return nil }
        let state = viewModel.uiState
        return SessionChatGoalDraftUiState.resolve(
            text: state.composer.text,
            goalCommandAvailable: state.goalCommandAvailable
        )
    }

    private var viewSheetOpen: Bool {
        let state = viewModel.uiState
        return (session.parentID == nil && state.goal?.sheetOpen == true)
            || messageActionsTarget != nil
            || selectTextTarget != nil
            || showPendingPromptsSheet
            || toolDetailTarget != nil
            || state.presentedThought != nil
            || showSessionTodosSheet
            || showSubagentsSheet
            || state.shellOutput != nil
            || showAttachmentSources
            || activePicker != nil
            || showDeleteConfirmation
            || showViewOptions
    }

    /// Restarts output reading when the open shell or the app's activity changes.
    private var shellOutputWatchKey: String {
        "\(viewModel.uiState.shellOutput?.shell.id ?? "")|\(scenePhase == .active)"
    }

    private var blocksSessionTodosSheet: Bool {
        let state = viewModel.uiState
        return state.permissionRequest != nil || state.questionRequest != nil
    }

    private func dismissSessionTodosSheetIfBlocked() {
        if blocksSessionTodosSheet {
            showSessionTodosSheet = false
        }
    }

    private func updateFinishedTodosHold(finished: Bool) {
        finishedHoldTask?.cancel()
        if !finished {
            if !viewModel.uiState.sessionTodos.isEmpty {
                sawUnfinishedTodos = true
            }
            holdingFinishedTodos = false
            return
        }
        guard SessionTodoList.shouldHoldFinished(
            sawUnfinished: sawUnfinishedTodos,
            todos: viewModel.uiState.sessionTodos
        ) else {
            holdingFinishedTodos = false
            return
        }
        holdingFinishedTodos = true
        finishedHoldTask = Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(1500))
            guard !Task.isCancelled else { return }
            holdingFinishedTodos = false
            showSessionTodosSheet = false
        }
    }

    private var deleteDialogBinding: Binding<Bool> {
        Binding(
            get: { showDeleteConfirmation },
            set: { visible in
                if !visible, !viewModel.uiState.isLifecycleActionInFlight {
                    showDeleteConfirmation = false
                }
            }
        )
    }

    private var renameDialogBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.rename.isDialogVisible },
            set: { visible in
                if !visible, !viewModel.uiState.rename.isSubmitting {
                    viewModel.cancelRenameSession()
                }
            }
        )
    }

    private var commandsSheetLeadingAction: OpenCodeBottomSheetHeaderAction? {
        guard viewModel.uiState.mcpPageVisible else { return nil }
        return OpenCodeBottomSheetHeaderAction(
            icon: .arrowBack,
            accessibilityLabel: "session_chat.commands.back",
            action: { viewModel.closeMcpServers() }
        )
    }

    private var commandsSheetBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.commandsSheetVisible },
            set: { visible in
                if !visible {
                    viewModel.dismissCommands()
                }
            }
        )
    }

    private var forkDialogBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.forkDialogVisible },
            set: { visible in
                if !visible, !viewModel.uiState.forkSubmitting {
                    viewModel.cancelForkDialog()
                }
            }
        )
    }

    private var forkResultDialogBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.forkResultVisible },
            set: { visible in
                if !visible {
                    viewModel.chooseForkStay()
                }
            }
        )
    }

    private func leaveSession() {
        // Release this screen's lease rather than stopping the shared model outright:
        // during a fold/unfold hand-off another screen may still host it.
        viewModelStorage?.detachHost(hostID)
        if detailControl != nil {
            onLeaveSession?()
        } else {
            dismiss()
        }
    }

    /// Pasted or dropped items (#870): each is copied to a temporary file, then attached like a file
    /// from the Files picker. Paste names an unnamed image `Pasted image N.png`.
    private func attachItemProviders(_ providers: [NSItemProvider], source: SessionChatAttachmentSource) {
        Task {
            let directory = FileManager.default.temporaryDirectory
                .appendingPathComponent("attachment-\(source.rawValue)-\(UUID().uuidString)", isDirectory: true)
            defer { try? FileManager.default.removeItem(at: directory) }
            var names = viewModel.uiState.composer.attachments.map(\.filename)
            var files: [URL] = []
            var folders = 0
            var unreadable = 0
            for provider in providers {
                switch AttachmentItemProviders.kind(of: provider) {
                case .folder:
                    folders += 1
                case nil:
                    continue
                case .some:
                    let unnamedImageName: (() -> String)? = source == .paste ? {
                        let name = AttachmentDropRouting.pastedImageName(draftFilenames: names)
                        names.append(name)
                        return name
                    } : nil
                    do {
                        files.append(try await AttachmentItemProviders.copy(provider, into: directory, unnamedImageName: unnamedImageName))
                    } catch {
                        unreadable += 1
                    }
                }
            }
            let added = await viewModel.addPastedOrDroppedFiles(files, skippedFolders: folders, unreadable: unreadable)
            if added {
                logAttachmentSourceAction(source == .paste ? ProductAnalytics.Action.attachPaste : ProductAnalytics.Action.attachDrop)
            }
        }
    }

    private func importPhotos(_ items: [PhotosPickerItem]) async {
        defer { selectedPhotoItems = [] }
        for (index, item) in items.enumerated() {
            if item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) }) {
                await importVideo(item)
                continue
            }
            guard let data = try? await item.loadTransferable(type: Data.self) else {
                viewModel.reportAttachmentReadFailure()
                continue
            }
            let type = item.supportedContentTypes.first(where: { $0.conforms(to: .image) })
            let fileExtension = type?.preferredFilenameExtension ?? "jpg"
            viewModel.addAttachmentData(
                data,
                filename: "Photo \(index + 1).\(fileExtension)",
                declaredMime: type?.preferredMIMEType
            )
        }
    }

    /// Videos come in as files, so a long clip is copied rather than held in memory.
    private func importVideo(_ item: PhotosPickerItem) async {
        guard let video = try? await item.loadTransferable(type: PickedVideoFile.self) else {
            viewModel.reportAttachmentReadFailure()
            return
        }
        await viewModel.addAttachmentFiles([video.url])
        try? FileManager.default.removeItem(at: video.url.deletingLastPathComponent())
    }

    // MARK: Move to worktree

    /// The Home project this session's directory belongs to.
    private var moveProject: HomeProject? {
        SessionChatMoveToWorktree.project(containing: boundSession.worktree, in: homeProjects)
    }

    /// The Move sheet's New worktree row.
    private func newWorktreeAvailability(sessionCreated: Bool) -> NewWorktreeAvailability {
        SessionChatMoveToWorktree.newWorktreeAvailability(
            supportsMove: viewModel.uiState.supportsSessionMove,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees,
            sessionCreated: sessionCreated,
            project: moveProject,
            serverCanCreate: viewModel.serverCanCreateWorktrees
        )
    }

    private func moveToWorktreeMenuEntry(sessionCreated: Bool) -> OpenCodeOverflowMenuEntry {
        let availability = SessionChatMoveToWorktree.availability(
            supportsMove: viewModel.uiState.supportsSessionMove,
            worktreesEnabled: homeDisplayPreferences.showsWorktrees,
            sessionCreated: sessionCreated,
            project: moveProject,
            newWorktree: newWorktreeAvailability(sessionCreated: sessionCreated)
        )
        return OpenCodeOverflowMenuEntry(
            title: OpenCodeText(SessionChatMoveToWorktree.menuTitle),
            subtitle: availability.subtitle.map(OpenCodeText.init),
            icon: .callSplit,
            enabled: availability.enabled,
            accessibilityIdentifier: "sessionMoveToWorktree",
            action: {
                logOverflowAction(ProductAnalytics.Action.chatOverflowMoveToWorktree)
                menuExpanded = false
                viewModel.openMoveToWorktree()
            }
        )
    }

    private var moveSheetBinding: Binding<Bool> {
        Binding(
            get: { viewModel.uiState.moveSheetVisible },
            set: { presented in
                if !presented { viewModel.dismissMoveToWorktree() }
            }
        )
    }

    private func sessionChatMoveToWorktree(_ content: some View) -> some View {
        content
            .openCodeBottomSheet(
                isPresented: moveSheetBinding,
                title: viewModel.worktreeCreate.state?.title ?? OpenCodeText(SessionChatMoveToWorktree.sheetTitle),
                leadingAction: WorktreeCreateSheetChrome.backAction(viewModel.worktreeCreate),
                keyboard: WorktreeCreateSheetChrome.keyboard(viewModel.worktreeCreate)
            ) {
                if viewModel.worktreeCreate.isPresented {
                    WorktreeCreateForm(model: viewModel.worktreeCreate) {
                        let refresh = refreshHomeWorktrees
                        let source = viewModel.worktreeCreate.state?.sourceDirectory ?? boundSession.worktree
                        Task {
                            await viewModel.submitMoveToNewWorktree { _ in await refresh(source) }
                        }
                    }
                } else if let project = moveProject {
                    ForEach(
                        SessionChatMoveToWorktree.options(project: project, currentDirectory: boundSession.worktree)
                    ) { option in
                        OpenCodeListItem(
                            title: .verbatim(option.title),
                            subtitle: .localized(option.subtitle),
                            selected: option.isCurrent,
                            enabled: option.isCurrent || !viewModel.uiState.moveInFlight,
                            startDecorator: .icon(.callSplit),
                            action: option.isCurrent ? nil : {
                                Task { await viewModel.moveSession(to: option.directory, worktreeTitle: option.title) }
                            }
                        ) {
                            if option.isCurrent {
                                OpenCodeIconImage(icon: .check, size: 18)
                                    .accessibilityHidden(true)
                            }
                        }
                        .accessibilityAddTraits(option.isCurrent ? .isSelected : [])
                        .accessibilityIdentifier(
                            option.isCurrent ? "sessionMoveToWorktreeCurrent" : "sessionMoveToWorktreeRow"
                        )
                    }
                    moveToNewWorktreeRow(project: project)
                } else {
                    moveToNewWorktreeRow(project: nil)
                }
            }
            .onChange(of: viewModel.uiState.movedDirectory, initial: true) { _, directory in
                // Also catches a view model handed over from the other Home layout after a move.
                guard let directory, directory != boundSession.worktree else { return }
                movedWorktree = directory
            }
    }

    private func moveToNewWorktreeRow(project: HomeProject?) -> some View {
        let sessionCreated = !OptimisticSessionCreate.isPlaceholder(viewModel.uiState.sessionID)
        let availability = newWorktreeAvailability(sessionCreated: sessionCreated)
        return NewWorktreeRow(
            availability: NewWorktreeAvailability(
                enabled: availability.enabled && !viewModel.uiState.moveInFlight,
                subtitle: availability.subtitle
            ),
            accessibilityIdentifier: "moveToNewWorktreeRow",
            action: {
                let source = boundSession.worktree
                viewModel.openMoveToNewWorktree(
                    projectID: project?.projectID,
                    sourceDirectory: source,
                    sourceBranch: project?.worktree(at: source)?.branch
                )
            }
        )
    }

    static let viewOptionsMenuEntryID = "sessionMenuViewOptions"

    private var sessionOverflowMenuEntries: [OpenCodeOverflowMenuEntry] {
        if isDraft {
            return [
                OpenCodeOverflowMenuEntry(
                    title: OpenCodeText(NewSessionDraftCopy.discardDraft),
                    icon: .delete,
                    enabled: viewModel.uiState.draft?.isCreating == false,
                    destructive: true,
                    accessibilityIdentifier: "newSessionDiscardDraft",
                    action: {
                        menuExpanded = false
                        viewModel.discardDraft()
                    }
                ),
            ]
        }
        let sessionCreated = !OptimisticSessionCreate.isPlaceholder(viewModel.uiState.sessionID)
        // The menu closes before a caller's entry acts, as it does for the session's own.
        let leading = (titleMenu?.menuEntries ?? []).map { entry in
            OpenCodeOverflowMenuEntry(
                id: entry.id,
                title: entry.title,
                subtitle: entry.subtitle,
                icon: entry.icon,
                enabled: entry.enabled,
                destructive: entry.destructive,
                dividerAbove: entry.dividerAbove,
                heading: entry.heading,
                trailing: entry.trailing,
                accessibilityLabel: entry.accessibilityLabel,
                accessibilityIdentifier: entry.accessibilityIdentifier,
                action: {
                    menuExpanded = false
                    entry.action()
                }
            )
        }
        let sections = SessionChatOverflowMenu.sections(supportsArchive: viewModel.uiState.supportsSessionArchive)
            .map { section in
                (group: section.group, entries: section.items.map { overflowMenuEntry($0, sessionCreated: sessionCreated) })
            }
        return leading + SessionChatOverflowMenu.flatten(sections, followsCallerEntries: !leading.isEmpty)
    }

    private func overflowMenuEntry(_ item: SessionOverflowItem, sessionCreated: Bool) -> OpenCodeOverflowMenuEntry {
        let lifecycleEnabled = sessionCreated && !viewModel.uiState.isLifecycleActionInFlight
        let shortcut = SessionChatOverflowMenu.shortcut(item, visibleSlashActions: viewModel.uiState.visibleClientSlashActions)
            .map(OpenCodeOverflowMenuEntryTrailing.shortcut)
        func entry(
            _ title: OpenCodeText,
            icon: OpenCodeIcon,
            enabled: Bool = sessionCreated,
            destructive: Bool = false,
            trailing: OpenCodeOverflowMenuEntryTrailing? = nil,
            identifier: String? = nil,
            action: @escaping () -> Void
        ) -> OpenCodeOverflowMenuEntry {
            OpenCodeOverflowMenuEntry(
                id: identifier ?? item.rawValue,
                title: title,
                icon: icon,
                enabled: enabled,
                destructive: destructive,
                trailing: trailing ?? shortcut,
                accessibilityIdentifier: identifier,
                action: {
                    menuExpanded = false
                    action()
                }
            )
        }
        switch item {
        case .newSession:
            return entry(
                "session_chat.menu.new_session",
                icon: .add,
                enabled: sessionCreated && viewModel.uiState.canMutate,
                identifier: "sessionMenuNewSession",
                action: { viewModel.startNewSessionFromMenu() }
            )
        case .forkSession:
            return entry("session_chat.menu.fork", icon: .callSplit) {
                logOverflowAction(ProductAnalytics.Action.chatOverflowFork)
                viewModel.openForkDialog()
            }
        case .renameSession:
            return entry("session_chat.menu.rename", icon: .edit) {
                logOverflowAction(ProductAnalytics.Action.chatOverflowRename)
                viewModel.openRenameSession()
            }
        case .moveToWorktree:
            return moveToWorktreeMenuEntry(sessionCreated: sessionCreated)
        case .reviewChanges:
            return entry(
                "session_chat.menu.review_changes",
                icon: .description,
                trailing: reviewChangesCount,
                action: {
                    logOverflowAction(ProductAnalytics.Action.chatOverflowReviewChanges)
                    changesTarget = viewModel.uiState.changesNavigationTarget(worktree: boundSession.worktree)
                }
            )
        case .sessionContext:
            return entry("session_chat.menu.session_context", icon: .architecture) {
                logOverflowAction(ProductAnalytics.Action.chatOverflowSessionContext)
                showSessionContext = true
            }
        case .copySessionID:
            return entry("session_chat.menu.copy_session_id", icon: .contentCopy) {
                logOverflowAction(ProductAnalytics.Action.chatOverflowCopySessionId)
                UIPasteboard.general.string = viewModel.uiState.sessionID
            }
        case .viewOptions:
            return entry("view_options.title", icon: .list, enabled: true, identifier: Self.viewOptionsMenuEntryID) {
                logOverflowAction(ProductAnalytics.Action.chatOpenViewOptions)
                showViewOptions = true
            }
        case .reportProblem:
            return entry("session_chat.menu.report_problem", icon: .edit, enabled: true) {
                reportProblem()
            }
        case .archive:
            return entry("session_chat.menu.archive", icon: .archive, enabled: lifecycleEnabled) {
                logOverflowAction(ProductAnalytics.Action.chatOverflowArchive)
                viewModel.archiveSession()
            }
        case .delete:
            return entry("session_chat.menu.delete", icon: .close, enabled: lifecycleEnabled, destructive: true) {
                logOverflowAction(ProductAnalytics.Action.chatOverflowDelete)
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionDeleteConfirm,
                    presentation: ProductAnalytics.Presentation.dialog,
                    trigger: ProductAnalytics.Trigger.present
                )
                showDeleteConfirmation = true
            }
        }
    }

    /// Review changes opens the working tree: its uncommitted file count, when the server reported any.
    private var reviewChangesCount: OpenCodeOverflowMenuEntryTrailing? {
        guard let summary = viewModel.uiState.sessionBranchPill?.summary,
              let label = summary.fileCountLabel else { return nil }
        return .count(summary.files.count, accessibilityLabel: .localized(label))
    }

    /// Captures this screen once the menu is gone, then opens the report sheet. The capture
    /// is only attached when the user taps "+ Screenshot" (the sheet itself draws over the window).
    private func reportProblem() {
        if let onUnavailableRoute {
            // The playground sends no reports: its content is fake and must stay on the device.
            onUnavailableRoute("Report a problem")
            return
        }
        resignComposerKeyboard()
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(250))
            let screenshot = FeedbackScreenCapture.captureKeyWindow()
            feedbackModel = Container.makeFeedbackViewModel(screen: .sessionChat, screenshot: screenshot)
        }
    }

    private var composerKind: SessionChatComposerKind {
        SessionChatComposerKind.resolve(isChildSession: session.parentID != nil, uiState: viewModel.uiState)
    }

    /// The prompt takes attachments: the Attach button, paste of images and files, and drops.
    private var promptAttachEnabled: Bool {
        let state = viewModel.uiState
        let composer = state.composer
        return composerAttachmentSources.isAttachEnabled &&
            (state.draft != nil || !OptimisticSessionCreate.isPlaceholder(state.sessionID)) &&
            composer.isModelSelectionReady &&
            !composer.isShellMode &&
            !state.sideQuestions.composerMode
    }

    /// Drops attach only where the Attach button would: a prompt composer that takes attachments,
    /// not mid-dictation. Otherwise drops fall through to the system default.
    private var attachmentDropEnabled: Bool {
        composerKind == .prompt && promptAttachEnabled && viewModel.uiState.dictation == nil
    }

    private var attachmentDropContext: AttachmentDropContext {
        let composer = viewModel.uiState.composer
        let option = composer.selectedModel?.option
        return AttachmentDropContext(
            imagesSupported: option?.supportsImageInput ?? true,
            pdfSupported: option?.supportsPdfInput ?? true,
            uploadAvailable: composer.streamedUploadAvailable,
            draft: composer.attachments
        )
    }

    /// Focus Composer applies while this chat is the visible screen and shows the
    /// prompt (not a permission, question, or child-session lockout) with no
    /// system picker on top.
    private var acceptsComposerFocusShortcut: Bool {
        isOnScreen && composerKind == .prompt && !showPhotosPicker && !showFilesPicker
    }

    /// The composer as it shows now. Prompt chords read it when they fire.
    private var composerState: OpenCodeSessionComposerState {
        // One read of the Screen Model state: each read copies the whole state (#1224).
        let ui = viewModel.uiState
        let composer = ui.composer
        let isSending = ui.isSending
        let kind = SessionChatComposerKind.resolve(isChildSession: session.parentID != nil, uiState: ui)
        let state: OpenCodeSessionComposerState

        if kind == .permission, let request = ui.permissionRequest {
            state = .permission(
                .init(
                    requestID: request.id,
                    sessionID: request.sessionID,
                    permission: request.permission,
                    patterns: request.patterns,
                    files: request.fileChanges.map {
                        .init(path: $0.path, additions: $0.additions, deletions: $0.deletions)
                    },
                    alwaysPatterns: request.always,
                    queuePosition: ui.permissionQueuePosition,
                    queueCount: ui.permissionQueueCount,
                    attribution: ui.permissionAttribution.map {
                        composerAttribution(
                            $0,
                            summary: $0.permissionSummary(
                                permission: request.permission,
                                target: request.fileChanges.first?.path ?? request.patterns.first
                            )
                        )
                    },
                    submitting: ui.permissionSubmitting,
                    actionsEnabled: ui.canMutate,
                    errorMessage: ui.permissionErrorMessage,
                    note: ui.permissionNote.flatMap { $0.requestID == request.id ? $0.text : nil },
                    otherPendingInSessionCount: ui.permissionOtherPendingInSessionCount
                )
            )
        } else if kind == .question, let request = ui.questionRequest {
            let questionCount = max(request.questions.count, 1)
            let index = min(max(ui.questionWizardIndex, 0), questionCount - 1)
            let question = request.questions.indices.contains(index) ? request.questions[index] : nil
            let isValid = question.map {
                isQuestionAnswerValid(
                    question: $0,
                    draft: QuestionAnswerDraft(
                        selectedLabels: ui.questionSelectedLabels,
                        customText: ui.questionCustomText,
                        customSelected: ui.questionCustomSelected
                    )
                )
            } ?? false
            state = .question(
                .init(
                    requestID: request.id,
                    sessionID: request.sessionID,
                    questionIndex: index,
                    questionCount: questionCount,
                    header: question?.header ?? "",
                    question: question?.question ?? "",
                    options: (question?.options ?? []).map { .init(label: $0.label, description: $0.description) },
                    multiple: question?.multiple ?? false,
                    minSelections: question?.minSelections,
                    maxSelections: question?.maxSelections,
                    customAllowed: question?.custom ?? true,
                    selectedLabels: ui.questionSelectedLabels,
                    customText: ui.questionCustomText,
                    customSelected: ui.questionCustomSelected,
                    backEnabled: index > 0 && !ui.questionSubmitting,
                    nextEnabled: isValid && index < questionCount - 1 && !ui.questionSubmitting,
                    submitEnabled: isValid && index == questionCount - 1 && !ui.questionSubmitting &&
                        ui.canMutate,
                    submitting: ui.questionSubmitting,
                    errorMessage: ui.questionErrorMessage,
                    requestPosition: ui.questionQueuePosition,
                    requestCount: ui.questionQueueCount,
                    attribution: ui.questionAttribution.map {
                        composerAttribution($0, summary: $0.questionSummary)
                    }
                )
            )
        } else if kind == .childLockout {
            state = .childLockout(
                .init(
                    selectedModelLabel: composer.selectedModelLabel,
                    selectedVariantLabel: composer.selectedVariantLabel,
                    showVariant: composer.canSelectVariant
                )
            )
        } else {
            let sideQuestions = ui.sideQuestions
            let sideQuestionMode = sideQuestions.composerMode
            let blockedSideQuestion = !sideQuestions.supported && SideQuestion.question(inDraft: composer.text) != nil
            let goalDraft = goalDraft
            let promptSendEnabled =
                composer.hasSendableContent &&
                (goalDraft?.canSend ?? true) &&
                !composer.hasPendingUploads &&
                composer.selectedModel != nil &&
                composer.isModelSelectionReady &&
                !isSending &&
                !blockedSideQuestion
            // A side question answers with the session's own model, so it needs no model pick.
            let sideQuestionSendEnabled =
                !composer.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            // A New session draft sends too: its first send creates the session.
            let sessionReady =
                (ui.draft != nil || !OptimisticSessionCreate.isPlaceholder(ui.sessionID)) &&
                ui.timeline != .creating &&
                ui.composerEnabled &&
                ui.pendingSend == nil
            let sendEnabled = (sideQuestionMode ? sideQuestionSendEnabled : promptSendEnabled) && sessionReady
            // Return does not send over an open @ or / suggestion list. The draft text is
            // checked live when Return arrives; the model's copy can lag queued keys.
            let suggestionsOpen = ui.atSuggestionsVisible || ui.slashSuggestionsVisible
            let returnKeyRule: OpenCodeReturnKeyRule = if composer.isShellMode && !sideQuestionMode {
                .fixed(sendEnabled && !suggestionsOpen)
            } else {
                OpenCodeReturnKeyRule(
                    readyIgnoringText: sessionReady && !suggestionsOpen && (goalDraft?.canSend ?? true) && (sideQuestionMode || (
                        !composer.hasPendingUploads &&
                            composer.selectedModel != nil &&
                            composer.isModelSelectionReady &&
                            !isSending &&
                            !blockedSideQuestion
                    )),
                    hasOtherContent: !sideQuestionMode && !composer.attachments.isEmpty
                )
            }
            state = .prompt(
                .init(
                    text: composer.text,
                    mentionRanges: composer.mentionRanges,
                    selectionStart: composer.cursor,
                    selectionEnd: composer.cursor,
                    selectionRevision: composer.selectionRevision,
                    attachments: composer.attachments.map(attachmentPresentation),
                    showPendingRevert: ui.hasPendingRevert,
                    selectedModelLabel: composer.selectedModelLabel,
                    selectedModelIssue: Self.selectedModelIssue(composer: composer, rows: ui.messages),
                    selectedModeLabel: composer.selectedModeLabel,
                    selectedVariantLabel: composer.selectedVariantLabel,
                    showVariant: composer.canSelectVariant,
                    sendEnabled: sendEnabled,
                    returnKeyRule: returnKeyRule,
                    attachEnabled: promptAttachEnabled,
                    showStop: ui.sessionStatusLabel != nil,
                    stopEnabled: !ui.isAborting &&
                        ui.canMutate,
                    followUpDelivery: composer.supportsFollowUpDelivery && !sideQuestionMode ? composer.followUpDelivery : nil,
                    showDictationButton: dictationDriver.support.showsMic,
                    dictationProgress: dictationDriver.support.showsMic ? dictationSetup.state.micProgress : nil,
                    shellMode: composer.isShellMode && !sideQuestionMode,
                    sideQuestionMode: sideQuestionMode,
                    history: OpenCodePromptHistory.entries(ui.messages.map { row in
                        OpenCodePromptHistory.Message(isUser: row.role == .user, text: row.text, isPending: row.isPending)
                    }),
                    placeholder: SessionChatGoalCopy.resumesAfterReply(shownGoal) ? SessionChatGoalCopy.resumePlaceholder : nil,
                    footnote: sideQuestionMode
                        ? nil
                        : goalDraft?.footnote.map { OpenCodeSessionComposerFootnote(text: $0, isError: goalDraft?.isOverLimit == true) }
                )
            )
        }
        return state
    }

    private var composer: some View {
        let ui = viewModel.uiState
        let kind = SessionChatComposerKind.resolve(isChildSession: session.parentID != nil, uiState: ui)
        let state = composerState
        let liveRetry = ui.retryCard
        let liveBody = SessionChatTimelineBlocks.newestLiveRetryProviderBody(
            in: ui.messages
        )
        let status = liveRetry.map { card in
            AnyView(
                SessionRetryCountdownCard(
                    card: card,
                    onOpenLink: { openServerLink($0) },
                    onOpenBody: liveBody.map { body in
                        {
                            guard let target = SessionChatToolDetailTarget.failure(
                                text: .verbatim(card.message),
                                providerBody: body,
                                action: nil,
                                actionLabel: nil,
                                linkLabel: card.actionLabel,
                                link: card.actionLink
                            ) else { return }
                            toolDetailTarget = target
                        }
                    }
                )
            )
        }

        return OpenCodeSessionComposer(
            state: state,
            focusRequestToken: composerFocusRequest,
            dictation: kind == .prompt ? ui.dictation.map {
                var card = $0.cardState(sendEnabled: viewModel.dictationSendEnabled)
                card.draftBefore = String(ui.composer.text.prefix(max(0, ui.composer.cursor)))
                card.draftAfter = String(ui.composer.text.dropFirst(max(0, ui.composer.cursor)))
                return card
            } : nil,
            takeover: kind == .prompt ? dictationSetupCard : nil,
            attachmentDragActive: attachmentDropSummary != nil,
            interruptHintVisible: OpenCodeEscapeRouter.shared.interruptArmedAt != nil && keyboardInterruptAvailable,
            style: composerStyle,
            // The composer sits `keyboardOverlap + composerHomeIndicatorLift` above the screen
            // bottom. The full safe area keeps the fill from falling short while the lift
            // animates away; any excess lands off-screen.
            dockedBottomInset: bottomSafeAreaInset + keyboardOverlap,
            onAction: { action in handleComposerAction(action) },
            status: status
        )
        .openCodeTextScale(.sessionChat)
    }

    /// First-time dictation setup in the composer's place.
    private var dictationSetupCard: AnyView? {
        guard let card = dictationSetup.state.card else { return nil }
        return AnyView(
            SpeechModelCardView(card: card, docked: true) { action in
                if let route = dictationSetup.perform(action) { speechModelsRoute = route }
            }
            .accessibilityElement(children: .contain)
            .accessibilityLabel(Text("dictation.setup_title"))
        )
    }

    /// Composer buttons and keyboard chords both answer through here.
    private func handleComposerAction(_ action: OpenCodeSessionComposerAction) {
        let composer = viewModel.uiState.composer
        switch action {
        case let .textChanged(text, selectionStart, _):
            viewModel.updateComposerText(text, cursor: selectionStart)
        case .selectModel:
            guard !composer.modelOptions.isEmpty else {
                Task { await viewModel.retryModelCatalog() }
                return
            }
            logChatAction(ProductAnalytics.Action.composerOpenModelPicker)
            openModelPicker()
        case .selectMode:
            logChatAction(ProductAnalytics.Action.composerOpenModePicker)
            activePicker = .mode
        case .selectVariant:
            logChatAction(ProductAnalytics.Action.composerOpenVariantPicker)
            activePicker = .variant
        case .attach:
            logChatAction(ProductAnalytics.Action.composerAttach)
            let sources = composerAttachmentSources
            if sources.showsSourceSheet {
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.sessionAttachmentSource,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
                showAttachmentSources = true
            } else if sources.photos {
                showPhotosPicker = true
            } else if sources.files {
                showFilesPicker = true
            }
        case let .removeAttachment(id):
            viewModel.removeAttachment(id: id)
        case .removeAllAttachments:
            viewModel.removeAllAttachments()
        case let .pasteAttachments(providers):
            attachItemProviders(providers, source: .paste)
        case .cancelRevert:
            viewModel.cancelRevert()
        case .exitShellMode:
            viewModel.exitShellMode()
        case .exitSideQuestionMode:
            viewModel.exitSideQuestionMode()
        case .openCommands:
            viewModel.openCommands()
        case .send:
            Task { await viewModel.sendPrompt() }
        case .toggleFollowUp:
            viewModel.toggleFollowUp()
        case .stop:
            Task { await viewModel.abortSession() }
        case let .allowPermissionOnce(requestID, sessionID):
            Task { await viewModel.allowPermissionOnce(requestID: requestID, sessionID: sessionID) }
        case let .denyPermission(requestID, sessionID):
            Task { await viewModel.denyPermission(requestID: requestID, sessionID: sessionID) }
        case let .alwaysAllowPermission(requestID, sessionID):
            Task { await viewModel.alwaysAllowPermission(requestID: requestID, sessionID: sessionID) }
        case let .openPermissionNote(requestID, sessionID):
            viewModel.openPermissionNote(requestID: requestID, sessionID: sessionID)
        case let .permissionNoteChanged(requestID, text):
            viewModel.updatePermissionNote(requestID: requestID, text: text)
        case let .cancelPermissionNote(requestID):
            viewModel.cancelPermissionNote(requestID: requestID)
        case let .sendPermissionNote(requestID, sessionID):
            Task { await viewModel.sendPermissionNote(requestID: requestID, sessionID: sessionID) }
        case let .hidePermission(requestID):
            viewModel.hidePermissionDock(requestID: requestID)
        case let .hideQuestion(requestID):
            viewModel.hideQuestionDock(requestID: requestID)
        case let .pageRequest(delta):
            if composerKind == .permission {
                viewModel.pagePermission(by: delta)
            } else {
                viewModel.pageQuestion(by: delta)
            }
        case let .openRequestSession(sessionID):
            openRequestSession(sessionID: sessionID)
        case let .toggleQuestionOption(requestID, sessionID, label):
            viewModel.toggleQuestionOption(requestID: requestID, sessionID: sessionID, label: label)
        case let .toggleQuestionCustom(requestID, sessionID):
            viewModel.toggleQuestionCustom(requestID: requestID, sessionID: sessionID)
        case let .questionCustomTextChanged(requestID, sessionID, text):
            viewModel.updateQuestionCustomText(requestID: requestID, sessionID: sessionID, text: text)
        case let .questionBack(requestID, sessionID):
            viewModel.questionBack(requestID: requestID, sessionID: sessionID)
        case let .questionNext(requestID, sessionID):
            viewModel.questionNext(requestID: requestID, sessionID: sessionID)
        case let .submitQuestion(requestID, sessionID):
            Task { await viewModel.submitQuestion(requestID: requestID, sessionID: sessionID) }
        case let .dismissQuestion(requestID, sessionID):
            Task { await viewModel.dismissQuestion(requestID: requestID, sessionID: sessionID) }
        case .backToMainSession:
            logChatAction(ProductAnalytics.Action.chatBack)
            leaveSession()
        case .beginDictation, .dictationRetry:
            Task {
                await dictationDriver.begin(viewModel.dictationRegion, beforeListening: resignComposerKeyboard)
                if dictationDriver.support == .setupNeeded {
                    resignComposerKeyboard()
                    if let route = dictationSetup.show() { speechModelsRoute = route }
                }
            }
        case let .dictation(action):
            viewModel.dictation(action)
        case .dictationCancel:
            viewModel.dictation(.close)
        case .dictationOpenSettings:
            externalOpener.request(.appSettings)
        case .dictationDownload:
            Task { await dictationDriver.downloadModel(viewModel.dictationRegion, beforeListening: resignComposerKeyboard) }
        }
    }

    /// Server-supplied links (retry cards, failure sheets) open as web pages only.
    private func openServerLink(_ url: URL) {
        externalOpener.request(.web(url))
    }

    private func composerAttribution(
        _ attribution: InboxRequestAttribution,
        summary: String
    ) -> OpenCodeSessionComposerState.RequestAttribution {
        .init(sessionID: attribution.sessionID, letter: attribution.letter, summary: summary)
    }

    /// Opens the subagent session a permission or question comes from, as a child session.
    private func openRequestSession(sessionID: String) {
        let attribution = [viewModel.uiState.permissionAttribution, viewModel.uiState.questionAttribution]
            .compactMap { $0 }
            .first { $0.sessionID == sessionID }
        guard let attribution else { return }
        logChatAction(ProductAnalytics.Action.chatOpenChildSession)
        childSessionTarget = ChildSessionNavigationTarget(
            sessionID: attribution.sessionID,
            sessionTitle: attribution.sessionTitle,
            worktree: boundSession.worktree,
            optimisticNavigationInstanceID: nil,
            parentID: attribution.parentID
        )
    }

    /// One export line each time the failure the chat points at changes (#1389).
    private var endingFailureLogLine: String? {
        let ui = viewModel.uiState
        return SessionChatPillSlots.endingFailureLogLine(
            sessionID: ui.sessionID,
            rows: ui.messages,
            modelMarked: Self.selectedModelIssue(composer: ui.composer, rows: ui.messages) != nil
        )
    }

    /// "Usage limit reached" while the composer's model is the one whose usage limit ended the
    /// last turn (#1389); nil otherwise. A fast speed counts as its standard model.
    static func selectedModelIssue(composer: SessionChatComposerState, rows: [SessionChatRow]) -> String? {
        guard let selected = composer.selectedModel?.option else { return nil }
        let modelIDs = Set([selected.modelID, composer.selectedStandardOption?.modelID].compactMap { $0 })
        guard SessionChatPillSlots.isSelectedModelOutOfUsage(
            in: rows,
            providerID: selected.providerID,
            modelIDs: modelIDs
        ) else { return nil }
        return SessionChatActivitySlotView.requestFailedLabel(isUsageLimit: true)
    }

    private func attachmentPresentation(_ attachment: Attachment) -> OpenCodeAttachmentPresentation {
        AttachmentPresentationMapper.presentation(
            from: attachment,
            loader: viewModel.attachmentImageLoader,
            directory: boundSession.directory ?? boundSession.worktree
        )
    }


    private func resignComposerKeyboard() {
        UIApplication.shared.sendAction(
            #selector(UIResponder.resignFirstResponder),
            to: nil,
            from: nil,
            for: nil
        )
    }

    private var composerAttachmentSources: ComposerAttachmentSources {
        viewModel.uiState.composer.attachmentSources
    }

    private func attachDiagnosticLog() {
        do {
            viewModel.addAttachments([try viewModel.makeDiagnosticLogAttachment()])
        } catch {
            viewModel.reportAttachmentReadFailure()
        }
    }

    private func openLastTurnChanges(assistantMessageID: String, initialFilePath: String?) {
        guard let target = viewModel.uiState.fileChangeNavigationTarget(
            worktree: boundSession.worktree,
            assistantMessageID: assistantMessageID,
            initialFilePath: initialFilePath
        ) else { return }
        if let messageID = target.messageID, viewModel.uiState.lastTurnSpansLocationChange(messageID: messageID) {
            viewModel.presentTurnDiffUnavailable()
            return
        }
        changesTarget = target
    }

    private func lastTurnDiffUnavailable(assistantMessageID: String) -> Bool {
        guard let messageID = viewModel.uiState.owningTurnMessageID(assistantMessageID: assistantMessageID) else {
            return false
        }
        return viewModel.uiState.lastTurnSpansLocationChange(messageID: messageID)
    }

    private func logChatAction(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.sessionChat,
            actionId: actionId
        )
    }

    private func logOverflowAction(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.sessionOverflow,
            actionId: actionId
        )
    }

    private func logAttachmentSourceAction(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.sessionAttachmentSource,
            actionId: actionId
        )
    }

    /// Opens on Favorites while it lists a visible model; otherwise on the Providers list. It
    /// never drills into a provider by itself (#1278).
    private func openModelPicker() {
        let composer = viewModel.uiState.composer
        let content = ModelPickerContent(
            options: composer.modelOptions,
            preferences: viewModel.modelPreferences,
            selected: composer.selectedModel?.option
        )
        let opening = content.opening
        modelPickerTab = opening.tab
        activeModelProviderID = opening.providerID
        modelFilterText = ""
        DiagnosticLog.info(
            .chat,
            "model picker open tab=\(opening.tab == .favorites ? "favorites" : "providers") favorites=\(content.favorites.count) providers=\(content.providers.count)"
        )
        activePicker = .model
    }

    private func pickerScreenId(_ picker: ComposerPickerKind) -> String {
        switch picker {
        case .model: ProductAnalytics.Screen.sessionModelPicker
        case .mode: ProductAnalytics.Screen.sessionModePicker
        case .variant: ProductAnalytics.Screen.sessionVariantPicker
        }
    }

    // Sheet-chrome dismissal only: entry taps clear the flag directly.
    private var attachmentSourcesBinding: Binding<Bool> {
        Binding(
            get: { showAttachmentSources },
            set: { presented in
                if !presented {
                    logAttachmentSourceAction(ProductAnalytics.Action.attachSourceDismiss)
                }
                showAttachmentSources = presented
            }
        )
    }
}

private func sessionChatTimelineBottomInset(_ composerOverlayHeight: CGFloat) -> CGFloat {
    // Home list uses a fixed scroll spacer; keep a fallback so the first frame
    // before GeometryReader measures still clears the floating composer.
    let height = composerOverlayHeight > 0 ? composerOverlayHeight : 168
    return height + OpenCodeBottomFade.overhang
}

private extension SessionChatSnackbar {
    func mapToOpenCodeSnackbarMessage() -> OpenCodeSnackbarMessage {
        OpenCodeSnackbarMessage(
            text: message,
            variant: tone == .error ? .error : .default,
            actionLabel: action?.label,
            id: id
        )
    }
}

private extension Optional where Wrapped == SessionChatSnackbar {
    func mapToOpenCodeSnackbarMessage() -> OpenCodeSnackbarMessage? {
        self?.mapToOpenCodeSnackbarMessage()
    }
}

/// Live retry status fused to the top of the composer. The link is the only button while the sheet is closed.
private struct SessionRetryCountdownCard: View {
    let card: SessionRetryCard
    let onOpenLink: (URL) -> Void
    let onOpenBody: (() -> Void)?
    @State private var now = Date()

    var body: some View {
        let seconds = max(0, Int((Double(card.nextAtMs) / 1000.0) - now.timeIntervalSince1970))
        let label = card.actionLabel?.trimmingCharacters(in: .whitespacesAndNewlines)
        let link = card.actionLink?.trimmingCharacters(in: .whitespacesAndNewlines)
        // Server-supplied links open as web pages only; other schemes get no button.
        let url = ExternalLinkPolicy.openableURL(link)
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(card.message)
                    .font(OpenCodeTypography.body)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .lineLimit(1)
                Text(retryStatus(seconds: seconds))
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .modifier(RetryStatusBodyTap(onOpenBody: onOpenBody))
            if let label, !label.isEmpty, let url {
                // The server names its own link.
                OpenCodeButton(variant: .compactText(title: .verbatim(label))) {
                    onOpenLink(url)
                }
            }
        }
        .padding(.leading, 12)
        .padding(.trailing, 10)
        .padding(.vertical, 8)
        .onReceive(Timer.publish(every: 1, on: .main, in: .common).autoconnect()) { now = $0 }
    }

    private func retryStatus(seconds: Int) -> LocalizedStringResource {
        guard let attempt = card.attempt else {
            return LocalizedStringResource("timeline.retry.retrying_in", defaultValue: "retrying in \(seconds)s")
        }
        return LocalizedStringResource(
            "timeline.retry.attempt_retrying_in",
            defaultValue: "attempt \(attempt), retrying in \(seconds)s"
        )
    }
}

private struct RetryStatusBodyTap: ViewModifier {
    let onOpenBody: (() -> Void)?

    func body(content: Content) -> some View {
        if let onOpenBody {
            content
                .onTapGesture(perform: onOpenBody)
                .accessibilityAddTraits(.isButton)
        } else {
            content
        }
    }
}

private struct CommandsActionTileGrid: View {
    let actions: [ClientSlashAction]
    let canMutate: Bool
    let mcpBadge: OpenCodeActionTileBadge?
    let run: (ClientSlashAction) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(ClientSlashActionCatalog.sections(actions), id: \.group) { section in
                OpenCodeSectionHeader(title: OpenCodeText(section.group.titleResource))
                    .accessibilityIdentifier("sessionCommandsSection_\(section.group.rawValue)")
                OpenCodeActionTileGrid(items: section.actions) { action in
                    tile(action)
                }
                .padding(.vertical, 4)
            }
        }
    }

    private func tile(_ action: ClientSlashAction) -> OpenCodeActionTile {
        let requiresLive = action == .new || action == .fork || action == .terminal || action == .files
        return OpenCodeActionTile(
            icon: action.tileIcon,
            label: OpenCodeText(action.tileLabelResource),
            accessibilityLabel: OpenCodeText(action.descriptionResource),
            enabled: !requiresLive || canMutate,
            badge: action == .mcp ? mcpBadge : nil,
            action: { run(action) }
        )
    }
}

private extension ClientSlashActionGroup {
    var titleResource: LocalizedStringResource {
        switch self {
        case .session: "session_chat.commands.group.session"
        case .history: "session_chat.commands.group.history"
        case .project: "session_chat.commands.group.project"
        }
    }
}

private extension ClientSlashAction {
    var tileLabelResource: LocalizedStringResource {
        switch self {
        case .new: "session_chat.commands.new.label"
        case .fork: "session_chat.commands.fork.label"
        case .undo: "session_chat.commands.undo.label"
        case .redo: "session_chat.commands.redo.label"
        case .compact: "session_chat.commands.compact.label"
        case .terminal: "session_chat.commands.terminal.label"
        case .files: "session_chat.commands.files.label"
        case .mcp: "session_chat.commands.mcp.label"
        case .btw: "session_chat.commands.btw.label"
        }
    }

    var descriptionResource: LocalizedStringResource {
        switch self {
        case .new: "session_chat.commands.new.description"
        case .fork: "session_chat.commands.fork.description"
        case .undo: "session_chat.commands.undo.description"
        case .redo: "session_chat.commands.redo.description"
        case .compact: "session_chat.commands.compact.description"
        case .terminal: "session_chat.commands.terminal.description"
        case .files: "session_chat.commands.files.description"
        case .mcp: "session_chat.commands.mcp.description"
        case .btw: "session_chat.commands.btw.description"
        }
    }

    var tileIcon: OpenCodeIcon {
        switch self {
        case .new: .add
        case .terminal: .terminal
        case .files: .folder
        case .fork: .callSplit
        case .undo: .undo
        case .redo: .redo
        case .compact: .verticalAlignCenter
        case .mcp: .plug
        case .btw: .subdirectoryArrowRight
        }
    }
}

#Preview {
    NavigationStack {
        SessionChatView(
            session: .init(id: "1", title: "Importing icons explanation", worktree: "/Users/demo/opencode-mobile")
        )
    }
    .openCodeTheme()
}

private struct SessionChatPromptChordPublisher: ViewModifier {
    let shortcut: OpenCodeKeyboardShortcut
    let title: LocalizedStringResource?
    let action: (() -> Void)?

    func body(content: Content) -> some View {
        content.openCodeKeyboardShortcut(shortcut, title: title, action: action)
    }
}

/// A video from the photo library, copied into its own temporary directory under its library name.
private struct PickedVideoFile: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(importedContentType: .movie) { received in
            let directory = FileManager.default.temporaryDirectory
                .appendingPathComponent(UUID().uuidString, isDirectory: true)
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            let copy = directory.appendingPathComponent(received.file.lastPathComponent)
            try FileManager.default.copyItem(at: received.file, to: copy)
            return PickedVideoFile(url: copy)
        }
    }
}
