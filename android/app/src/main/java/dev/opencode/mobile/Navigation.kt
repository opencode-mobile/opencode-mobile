package dev.opencode.mobile

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.app.AppVersion
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.domain.feedback.FeedbackScreen
import dev.opencode.mobile.domain.preferences.AnalyticsConsentPreferences
import dev.opencode.mobile.domain.preferences.AppLockPreferences
import dev.opencode.mobile.domain.preferences.AppearancePreferences
import dev.opencode.mobile.domain.preferences.DeveloperToolsPreferences
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.push.PushDeepLinks
import dev.opencode.mobile.domain.security.AppLockAvailability
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeAppDarkTheme
import dev.opencode.mobile.ui.archived.ArchivedSessionsScreen
import dev.opencode.mobile.ui.componentgallery.ComponentGalleryDetailScreen
import dev.opencode.mobile.ui.componentgallery.ComponentGalleryEntries
import dev.opencode.mobile.ui.componentgallery.ComponentGalleryEntryId
import dev.opencode.mobile.ui.componentgallery.ComponentGalleryScreen
import dev.opencode.mobile.ui.componentgallery.ComponentGalleryThemeMode
import dev.opencode.mobile.ui.componentgallery.components.ActionBarGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ActionPillGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ActionTileGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ActivityCardGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ActivityLineGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.AssistantMessageGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.AttachmentGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.BackgroundWorkPillGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.BottomFadeGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.BottomSheetGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ButtonGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ButtonGroupGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ChartsGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ChildSessionRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ChipRowsGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ChoiceBadgeGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.CodeFileGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.CodeSnippetGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ComposerSuggestionOverlayGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.DialogGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.DictationCardGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.DiffStatGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.DropOverlayGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.EmptyStateGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.FeatureItemGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.FileIconGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.FileTabsGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.FloatingPillGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.HunkNavigationPillGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.IconEditorGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.IconsGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ImageGalleryGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.InlineNoticeGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.KeyValueRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.KeyboardHintGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.LinkCardsGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ListGroupGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ListItemGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.MenuChipGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.MessageListGalleryDetailScreen
import dev.opencode.mobile.ui.componentgallery.components.MessageNoteGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ModalGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.OptionCardGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.OutgoingMessageGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.OverflowMenuGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.PageIndicatorGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.PickerCardGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ReasoningRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.RenderedMarkdownGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ReorderableListGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ReviewChangesPillGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SectionHeaderGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SegmentedControlGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SelectableCardGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ServerAddressInputGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionBranchPillGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionComposerGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionListDockGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionListGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionListSkeletonGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionStatusBarGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SessionTodoItemGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ShellRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SkeletonIllustrationGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SnackbarGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SpeechModelsGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SplitButtonGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.SplitPaneGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.StatusStackGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.StepRailGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TagGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TaskRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TextInputGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TextSizeSliderGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TimelineNoticeGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.ToolCallCardGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TopBarGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TreeRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.TruncationRowGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.UnifiedDiffGalleryScreen
import dev.opencode.mobile.ui.componentgallery.components.WorkingIndicatorGalleryScreen
import dev.opencode.mobile.ui.componentgallery.foundation.ColorGalleryScreen
import dev.opencode.mobile.ui.componentgallery.foundation.TypographyGalleryScreen
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeSplitPane
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneScreen
import dev.opencode.mobile.ui.components.OpenCodeStatusStack
import dev.opencode.mobile.ui.components.OpenCodeStatusStackReveal
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.currentOpenCodeUsesSplitLayout
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.connection.ConnectionSetupMode
import dev.opencode.mobile.ui.connection.ConnectionSetupScreen
import dev.opencode.mobile.ui.connection.ConnectionSetupViewModel
import dev.opencode.mobile.ui.feedback.FeedbackSheet
import dev.opencode.mobile.ui.feedback.rememberFeedbackSheetState
import dev.opencode.mobile.ui.icon.ItemIconEditorSheet
import dev.opencode.mobile.ui.icon.ItemIconEditorViewModel
import dev.opencode.mobile.ui.icon.ItemIconTarget
import dev.opencode.mobile.ui.icon.ServerIconSection
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutAction
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutHandler
import dev.opencode.mobile.ui.main.AllSessionsScreen
import dev.opencode.mobile.ui.main.MainScreen
import dev.opencode.mobile.ui.main.SessionOpenTarget
import dev.opencode.mobile.ui.onboarding.AppOnboardingScreen
import dev.opencode.mobile.ui.playground.SessionChatPlaygroundScreen
import dev.opencode.mobile.ui.push.PushOpenViewModel
import dev.opencode.mobile.ui.push.handlePushOpens
import dev.opencode.mobile.ui.root.AppRootState
import dev.opencode.mobile.ui.root.AppRootViewModel
import dev.opencode.mobile.ui.serverhealth.ServerHealthScreen
import dev.opencode.mobile.ui.settings.AboutScreen
import dev.opencode.mobile.ui.settings.AgentSettingsRoute
import dev.opencode.mobile.ui.settings.AgentSettingsViewModel
import dev.opencode.mobile.ui.settings.AppearanceSettingsScreen
import dev.opencode.mobile.ui.settings.AppearanceSettingsViewModel
import dev.opencode.mobile.ui.settings.DeveloperToolsScreen
import dev.opencode.mobile.ui.settings.DiagnosticLogsScreen
import dev.opencode.mobile.ui.settings.DiagnosticLogsViewModel
import dev.opencode.mobile.ui.settings.FeatureFlagsRoute
import dev.opencode.mobile.ui.settings.LanguageSettingsScreen
import dev.opencode.mobile.ui.settings.LanguageSettingsViewModel
import dev.opencode.mobile.ui.settings.NotificationsEditServerRow
import dev.opencode.mobile.ui.settings.NotificationsSettingsRoute
import dev.opencode.mobile.ui.settings.NotificationsSettingsViewModel
import dev.opencode.mobile.ui.settings.PrivacySecurityScreen
import dev.opencode.mobile.ui.settings.ServersScreen
import dev.opencode.mobile.ui.settings.ServersViewModel
import dev.opencode.mobile.ui.settings.SettingsDetail
import dev.opencode.mobile.ui.settings.SettingsScreen
import dev.opencode.mobile.ui.settings.SettingsViewModel
import dev.opencode.mobile.ui.settings.StorageScreen
import dev.opencode.mobile.ui.settings.SupportUsScreen
import dev.opencode.mobile.ui.settings.SyntaxHighlightPickerScreen
import dev.opencode.mobile.ui.settings.ThemePickerScreen
import dev.opencode.mobile.ui.settings.aboutVersionLabel
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsRoute
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsStorageRoute
import dev.opencode.mobile.ui.settings.speechmodels.speechModelsSummary
import dev.opencode.mobile.ui.terminal.TerminalsCatalogScreen
import dev.opencode.mobile.ui.text.resolve
import dev.opencode.mobile.ui.whatsnew.WhatsNewHistoryViewModel
import dev.opencode.mobile.ui.whatsnew.WhatsNewScreen
import dev.opencode.mobile.ui.whatsnew.WhatsNewSheet
import dev.opencode.mobile.ui.whatsnew.WhatsNewSheetViewModel
import dev.opencode.mobile.ui.worktrees.WorktreesScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Entry decorators for the root [NavDisplay]. The ViewModelStore decorator scopes every
 * `hiltViewModel(key = …)` inside an entry to that entry, so screen ViewModels are cleared
 * (and `onCleared` runs) when the entry is popped instead of accumulating in the Activity store.
 */
internal fun <T> MutableList<T>.popRouteUnlessRoot() {
    if (size > 1) {
        removeAt(lastIndex)
    }
}

/**
 * Closes Add or Edit server. The lists behind it reload first: the name step leaves a saved server
 * behind. Removes that route only: a tapped notification may have opened another screen over it.
 */
internal fun MutableList<NavKey>.closeConnectionSetup(refreshServerLists: () -> Unit) {
    refreshServerLists()
    removeAll { it == ConnectionSetupHome }
}

/** Pushes [route] unless it is already on top, so a double tap does not stack it twice. */
private fun <T> MutableList<T>.addRouteUnlessTop(route: T) {
    if (lastOrNull() != route) {
        add(route)
    }
}

@Composable
internal fun <T : Any> rememberMainNavEntryDecorators(): List<NavEntryDecorator<T>> =
    listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    )

/** [appCovered]: the privacy cover or App Lock hides the app, so Home is not idle. */
@Composable
fun MainNavigation(appCovered: Boolean = false) {
    val rootViewModel: AppRootViewModel = hiltViewModel()
    val rootState by rootViewModel.state.collectAsStateWithLifecycle()
    val presentConnectionSetupAfterOnboarding by
        rootViewModel.presentConnectionSetup.collectAsStateWithLifecycle()
    val setupViewModel: ConnectionSetupViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val setupUiState by setupViewModel.uiState.collectAsStateWithLifecycle()
    val sessionCacheSizeLabel by settingsViewModel.sessionCacheSizeLabel.collectAsStateWithLifecycle()
    val serversSummary by settingsViewModel.serversSummary.collectAsStateWithLifecycle()
    val whatsNewBadgePending by settingsViewModel.whatsNewBadgePending.collectAsStateWithLifecycle()
    val serversViewModel: ServersViewModel = hiltViewModel()
    val serversUiState by serversViewModel.uiState.collectAsStateWithLifecycle()
    // Shared by the Settings row, the Notifications screen and Edit server's row (#1273), so a
    // choice on the screen shows in both summaries at once.
    val notificationsViewModel: NotificationsSettingsViewModel = hiltViewModel()
    val iconEditorViewModel: ItemIconEditorViewModel = hiltViewModel()
    val notificationsState by notificationsViewModel.state.collectAsStateWithLifecycle()

    val backStack = rememberNavBackStack(ProjectListHome)
    // Home's Screen Model lives here, outside the route entries, so All sessions (#1217), pushed
    // over Home, lists and acts on the very same Home.
    val homeViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) { "MainNavigation needs a ViewModelStoreOwner" }
    LaunchedEffect(serversViewModel) {
        serversViewModel.openHealthRequests.collect { profileId ->
            backStack.addRouteUnlessTop(ServerHealth(profileId))
        }
    }
    val rootChatFlowNavigator = remember(backStack) { backStack.rootChatFlowNavigator() }
    val homeResetGeneration by rootViewModel.homeResetGeneration.collectAsStateWithLifecycle()
    LaunchedEffect(homeResetGeneration) {
        if (homeResetGeneration == 0) return@LaunchedEffect
        // Also the ones beneath Settings: Back must never reopen the previous server's session.
        val kept = backStack.filterIndexed { index, route -> index == 0 || !route.isSessionScoped() }
        if (kept.size != backStack.size) {
            backStack.retainAll(kept.toSet())
        }
    }

    // A tapped push notification (#1171): switch to its profile, then open its session.
    val pushOpenViewModel: PushOpenViewModel = hiltViewModel()
    // Keyed on Home only, not on the pending link: consuming the link must not cancel the server
    // switch and session open that follow it, or a tap for another server opens only its Home.
    val homeShown = rootState == AppRootState.Home
    LaunchedEffect(homeShown) {
        if (!homeShown) return@LaunchedEffect
        var resetBefore = rootViewModel.homeResetGeneration.value
        handlePushOpens(
            requests = PushDeepLinks.requests,
            consume = PushDeepLinks::consume,
            activate = { link ->
                resetBefore = rootViewModel.homeResetGeneration.value
                pushOpenViewModel.activate(link)
            },
            awaitSwitchReset = {
                // The switch clears session routes; open the session after that, not before.
                withTimeoutOrNull(PUSH_OPEN_RESET_WAIT_MS) {
                    rootViewModel.homeResetGeneration.first { it != resetBefore }
                }
                withFrameNanos {}
                withFrameNanos {}
            },
            openSession = { target ->
                val route = SessionChat(sessionId = target.sessionId, sessionTitle = target.title, worktree = target.directory)
                val opens = backStack.lastOrNull() != route
                backStack.addRouteUnlessTop(route)
                opens
            },
        )
    }

    fun refreshServerLists() {
        serversViewModel.refresh()
        settingsViewModel.refreshServersSummary()
    }

    fun leaveConnectionSetup() = backStack.closeConnectionSetup { refreshServerLists() }

    LaunchedEffect(setupViewModel) {
        setupViewModel.changedAfterLeaving.collect { refreshServerLists() }
    }

    fun presentConnectionSetup(
        initialProfile: ConnectionProfile?,
        mode: ConnectionSetupMode = if (initialProfile == null) ConnectionSetupMode.First else ConnectionSetupMode.Edit,
    ) {
        setupViewModel.configure(initialProfile, mode)
        if (backStack.lastOrNull() != ConnectionSetupHome) {
            backStack.add(ConnectionSetupHome)
        }
    }

    LaunchedEffect(rootState, presentConnectionSetupAfterOnboarding) {
        if (rootState == AppRootState.Home && presentConnectionSetupAfterOnboarding) {
            presentConnectionSetup(initialProfile = null)
            rootViewModel.consumePresentConnectionSetup()
        }
    }
    // Compact width: a Settings detail opened from another detail (About's Developer Tools) stacks.
    val openStackedSettingsDetail: (SettingsDetail) -> Unit = { detail -> backStack.addRouteUnlessTop(detail.route) }
    val speechModelsContent: @Composable (OpenCodeSplitPaneDetailControl?, Boolean, () -> Unit) -> Unit =
        { detailControl, openSearch, onNavigateBack ->
            ProductRouteScreenViewEffect(
                screenId = ProductAnalytics.Screen.SETTINGS_SPEECH_MODELS,
                presentation =
                    if (detailControl != null) {
                        ProductAnalytics.Presentation.EMBEDDED
                    } else {
                        ProductAnalytics.Presentation.ROUTE
                    },
            )
            SpeechModelsRoute(
                viewModel = hiltViewModel(),
                onNavigateBack = onNavigateBack,
                detailControl = detailControl,
                openSearch = openSearch,
                onOpenStorage = {
                    if (backStack.lastOrNull() != SpeechModelsStorageHome) {
                        backStack.add(SpeechModelsStorageHome)
                    }
                },
            )
        }
    val settingsDetailContent:
        @Composable (SettingsDetail, OpenCodeSplitPaneDetailControl?, (SettingsDetail) -> Unit, () -> Unit) -> Unit =
        { detail, detailControl, openDetail, onNavigateBack ->
            val detailPresentation =
                if (detailControl != null) ProductAnalytics.Presentation.EMBEDDED else ProductAnalytics.Presentation.ROUTE
            when (detail) {
                SettingsDetail.Servers -> {
                    LaunchedEffect(Unit) {
                        serversViewModel.refresh()
                    }
                    ServersScreen(
                        uiState = serversUiState,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        onAddServer = {
                            presentConnectionSetup(
                                initialProfile = null,
                                mode = ConnectionSetupMode.Add,
                            )
                        },
                        onSelectProfile = { profile -> serversViewModel.switchTo(profile.id) },
                        onEditProfile = { profile ->
                            presentConnectionSetup(
                                initialProfile = profile,
                                mode = ConnectionSetupMode.Edit,
                            )
                        },
                        onOpenHealth = serversViewModel::openHealth,
                    )
                }
                SettingsDetail.Notifications ->
                    NotificationsSettingsRoute(
                        viewModel = notificationsViewModel,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                    )
                SettingsDetail.Agents -> {
                    ProductRouteScreenViewEffect(screenId = ProductAnalytics.Screen.SETTINGS_AGENTS, presentation = detailPresentation)
                    val agentsViewModel: AgentSettingsViewModel = hiltViewModel()
                    AgentSettingsRoute(
                        viewModel = agentsViewModel,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                    )
                }
                SettingsDetail.Appearance -> {
                    ProductRouteScreenViewEffect(
                        screenId = ProductAnalytics.Screen.SETTINGS_APPEARANCE,
                        presentation =
                            if (detailControl != null) {
                                ProductAnalytics.Presentation.EMBEDDED
                            } else {
                                ProductAnalytics.Presentation.ROUTE
                            },
                    )
                    val appearanceViewModel: AppearanceSettingsViewModel = hiltViewModel()
                    val appearanceState by appearanceViewModel.state.collectAsStateWithLifecycle()
                    LifecycleResumeEffect(appearanceViewModel) {
                        appearanceViewModel.refresh()
                        onPauseOrDispose {}
                    }
                    // The View options sheets set text sizes too, also beside this screen in the split view.
                    LaunchedEffect(AppearancePreferences.textSizes) { appearanceViewModel.refresh() }
                    AppearanceSettingsScreen(
                        state = appearanceState,
                        onModeSelect = appearanceViewModel::selectMode,
                        onTextSizeSelect = appearanceViewModel::selectTextSize,
                        onResetTextSizes = appearanceViewModel::resetTextSizes,
                        onResetAll = appearanceViewModel::resetAll,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        onThemeClick = {
                            if (backStack.lastOrNull() != ThemePickerHome) {
                                backStack.add(ThemePickerHome)
                            }
                        },
                        onSyntaxClick = {
                            if (backStack.lastOrNull() != SyntaxPickerHome) {
                                backStack.add(SyntaxPickerHome)
                            }
                        },
                    )
                }
                SettingsDetail.SpeechModels -> speechModelsContent(detailControl, false, onNavigateBack)
                SettingsDetail.Language -> {
                    ProductRouteScreenViewEffect(
                        screenId = ProductAnalytics.Screen.SETTINGS_LANGUAGE,
                        presentation =
                            if (detailControl != null) {
                                ProductAnalytics.Presentation.EMBEDDED
                            } else {
                                ProductAnalytics.Presentation.ROUTE
                            },
                    )
                    val languageViewModel: LanguageSettingsViewModel = hiltViewModel()
                    val languageState by languageViewModel.state.collectAsStateWithLifecycle()
                    // Also runs after the language-change recreation and after the system screen.
                    LifecycleResumeEffect(languageViewModel) {
                        languageViewModel.refresh()
                        onPauseOrDispose {}
                    }
                    LanguageSettingsScreen(
                        state = languageState,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        onUseDeviceLanguage = languageViewModel::useDeviceLanguage,
                        onSelect = languageViewModel::select,
                        onQueryChange = languageViewModel::setQuery,
                    )
                }
                SettingsDetail.DiagnosticLogs -> {
                    val diagnosticLogsViewModel: DiagnosticLogsViewModel = hiltViewModel()
                    val diagnosticLogsState by diagnosticLogsViewModel.state.collectAsStateWithLifecycle()
                    val externalOpener = LocalExternalOpener.current
                    val shareSubject = stringResource(R.string.share_diagnostics_subject)
                    val shareChooserTitle = stringResource(R.string.share_diagnostics_chooser_title)
                    DiagnosticLogsScreen(
                        state = diagnosticLogsState,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        onShareViaApps = {
                            diagnosticLogsViewModel.shareViaApps { intent ->
                                intent.putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                externalOpener.open(ExternalTarget.Share(intent, shareChooserTitle))
                            }
                        },
                        onSaveToUri = diagnosticLogsViewModel::saveToUri,
                        onClear = diagnosticLogsViewModel::clear,
                        onExportWindowChange = diagnosticLogsViewModel::setExportWindow,
                    )
                }
                SettingsDetail.WhatsNew -> {
                    val whatsNewHistoryViewModel: WhatsNewHistoryViewModel = hiltViewModel()
                    val whatsNewHistoryState by whatsNewHistoryViewModel.state.collectAsStateWithLifecycle()
                    WhatsNewScreen(
                        state = whatsNewHistoryState,
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                    )
                }
                SettingsDetail.PrivacySecurity -> {
                    ProductRouteScreenViewEffect(
                        screenId = ProductAnalytics.Screen.SETTINGS_PRIVACY_SECURITY,
                        presentation = detailPresentation,
                    )
                    val context = LocalContext.current
                    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                    PrivacySecurityScreen(
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        appLockEnabled = AppLockPreferences.enabled,
                        // Re-checked on resume: the user may have just set a screen lock.
                        appLockAvailable =
                            remember(context, lifecycleState) {
                                AppLockAvailability.canAuthenticate(context)
                            },
                        onAppLockEnabledChange = settingsViewModel::setAppLockEnabled,
                        productAnalyticsConsented = AnalyticsConsentPreferences.productAnalyticsConsented,
                        onProductAnalyticsConsentedChange = settingsViewModel::setProductAnalyticsConsented,
                    )
                }
                SettingsDetail.Storage -> {
                    ProductRouteScreenViewEffect(
                        screenId = ProductAnalytics.Screen.SETTINGS_STORAGE,
                        presentation = detailPresentation,
                    )
                    StorageScreen(
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        sessionCacheSizeLabel = sessionCacheSizeLabel,
                        onRefreshSessionCacheSize = settingsViewModel::refreshSessionCacheSize,
                        onClearSessionCache = settingsViewModel::clearSessionCache,
                        onClearData = settingsViewModel::clearAllData,
                    )
                }
                SettingsDetail.About -> {
                    ProductRouteScreenViewEffect(
                        screenId = ProductAnalytics.Screen.SETTINGS_ABOUT,
                        presentation = detailPresentation,
                    )
                    val context = LocalContext.current
                    val appVersion = remember(context) { AppVersion.from(context) }
                    AboutScreen(
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        versionLabel = aboutVersionLabel(appVersion.version, appVersion.build),
                        onSupportUsClick = { openDetail(SettingsDetail.SupportUs) },
                        onDeveloperToolsClick = { openDetail(SettingsDetail.DeveloperTools) },
                    )
                }
                SettingsDetail.SupportUs -> {
                    ProductRouteScreenViewEffect(
                        screenId = ProductAnalytics.Screen.SETTINGS_SUPPORT_US,
                        presentation = detailPresentation,
                    )
                    SupportUsScreen(onNavigateBack = onNavigateBack, detailControl = detailControl)
                }
                // Each tool opens as a full-screen route, also on wide windows.
                SettingsDetail.DeveloperTools ->
                    DeveloperToolsScreen(
                        onNavigateBack = onNavigateBack,
                        detailControl = detailControl,
                        onComponentGalleryClick = { backStack.addRouteUnlessTop(ComponentGalleryHome) },
                        onSessionChatPlaygroundClick = { backStack.addRouteUnlessTop(SessionChatPlaygroundHome) },
                        onFeatureFlagsClick = { backStack.addRouteUnlessTop(FeatureFlagsHome) },
                        // Null in release builds.
                        onHighlightingLabClick =
                            HighlightingLabSeam.homeRoute?.let { route -> { backStack.addRouteUnlessTop(route) } },
                    )
            }
        }
    var themeMode by rememberSaveable { mutableStateOf(ComponentGalleryThemeMode.System) }
    // The gallery's System follows the app's Appearance mode (#1044), which follows the phone.
    val appDarkTheme = openCodeAppDarkTheme()
    val darkTheme =
        when (themeMode) {
            ComponentGalleryThemeMode.System -> appDarkTheme
            ComponentGalleryThemeMode.Light -> false
            ComponentGalleryThemeMode.Dark -> true
        }

    OpenCodeTheme(darkTheme = darkTheme, textSizes = AppearancePreferences.textSizes) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Ctrl+,: Settings from Home and the session screens; not from Settings itself.
                val settingsShortcutApplies =
                    rootState == AppRootState.Home &&
                        when (backStack.lastOrNull()) {
                            is ProjectListHome,
                            is SessionChat,
                            is SessionContext,
                            is Changes,
                            is FileBrowser,
                            is SessionToolGroup,
                            is Terminal,
                            is TerminalsCatalog,
                            is WorktreesHome,
                            -> true
                            else -> false
                        }
                KeyboardShortcutHandler(KeyboardShortcutAction.Settings, enabled = settingsShortcutApplies) {
                    backStack.add(SettingsHome)
                }
                when (rootState) {
                    AppRootState.Loading -> {
                        ProductRouteScreenViewEffect(screenId = ProductAnalytics.Screen.APP_LOADING)
                        OpenCodeStatusStack(
                            title = stringResource(R.string.common_loading_sessions),
                            subtitle = stringResource(R.string.common_checking_server),
                            testTag = "appRootLoading",
                            reveal = OpenCodeStatusStackReveal.AfterGrace,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    AppRootState.AppOnboarding ->
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .systemBarsPadding()
                                    .displayCutoutPadding(),
                        ) {
                            AppOnboardingScreen(
                                onSkip = { rootViewModel.completeAppOnboarding(openConnectionSetup = false) },
                                onConnect = { rootViewModel.completeAppOnboarding(openConnectionSetup = true) },
                            )
                        }
                    AppRootState.Home ->
                        NavDisplay(
                            modifier =
                                Modifier.windowInsetsPadding(
                                    WindowInsets.systemBars
                                        .union(WindowInsets.displayCutout)
                                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                                ),
                            backStack = backStack,
                            onBack = { backStack.popRouteUnlessRoot() },
                            entryDecorators = rememberMainNavEntryDecorators(),
                            transitionSpec = { forwardRouteTransition() },
                            popTransitionSpec = { backwardRouteTransition() },
                            predictivePopTransitionSpec = { backwardRouteTransition() },
                            entryProvider =
                                entryProvider {
                                    entry<ProjectListHome> {
                                        RouteSurface(edgeToEdgeBottom = true) {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.HOME,
                                            )
                                            val useSplitLayout = currentOpenCodeUsesSplitLayout()
                                            // Trailing pane stack; its root is the selected session.
                                            val paneStack = rememberNavBackStack(HomeSessionPanePlaceholder)
                                            val paneSelection = paneStack.paneSelection
                                            var handledHomeResetGeneration by rememberSaveable {
                                                mutableIntStateOf(homeResetGeneration)
                                            }
                                            LaunchedEffect(homeResetGeneration) {
                                                if (homeResetGeneration != handledHomeResetGeneration) {
                                                    handledHomeResetGeneration = homeResetGeneration
                                                    paneStack.resetPane()
                                                }
                                            }
                                            val showsSplit =
                                                rememberHomeSessionPaneHandoff(useSplitLayout, paneStack) { routes ->
                                                    backStack.addAll(routes)
                                                }
                                            // What's new waits for Home to be the idle, visible screen: nothing pushed
                                            // over it and nothing over its list.
                                            val whatsNewViewModel: WhatsNewSheetViewModel = hiltViewModel()
                                            val whatsNewState by whatsNewViewModel.state.collectAsStateWithLifecycle()
                                            var homeContentIdle by remember { mutableStateOf(false) }
                                            val homeLifecycleState by
                                                LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                                            val homeIdle =
                                                homeContentIdle &&
                                                    !appCovered &&
                                                    homeLifecycleState.isAtLeast(Lifecycle.State.RESUMED) &&
                                                    // A session open in the tablet pane still leaves Home visible.
                                                    backStack.lastOrNull() == ProjectListHome
                                            LaunchedEffect(homeIdle) { whatsNewViewModel.onHomeIdleChange(homeIdle) }
                                            WhatsNewSheet(state = whatsNewState, onDismiss = whatsNewViewModel::dismiss)
                                            // Screens pushed in the pane pop through its own NavDisplay first.
                                            BackHandler(
                                                enabled = useSplitLayout && paneSelection != null && paneStack.size == 1,
                                            ) {
                                                paneStack.resetPane()
                                            }
                                            val home: @Composable () -> Unit = {
                                                MainScreen(
                                                    onSettingsClick = { backStack.add(SettingsHome) },
                                                    onTerminalClick = { backStack.add(TerminalsCatalog) },
                                                    onArchivedSessionsClick = { scopeId -> backStack.add(ArchivedSessions(scopeId)) },
                                                    onWorktreesClick = { backStack.add(WorktreesHome) },
                                                    onShowAllSessions = { homeFilterId ->
                                                        backStack.addRouteUnlessTop(AllSessionsHome(homeFilterId))
                                                    },
                                                    onSearchSessions = { homeFilterId ->
                                                        // All sessions on top focuses its own field (its Ctrl+F).
                                                        if (backStack.lastOrNull() !is AllSessionsHome) {
                                                            backStack.add(AllSessionsHome(homeFilterId, focusSearch = true))
                                                        }
                                                    },
                                                    onSessionClick = { target ->
                                                        if (useSplitLayout) {
                                                            paneStack.selectPaneSession(target.toSessionChatRoute())
                                                        } else {
                                                            backStack.add(target.toSessionChatRoute())
                                                        }
                                                    },
                                                    onEditConnectionClick = { profile ->
                                                        presentConnectionSetup(initialProfile = profile, mode = ConnectionSetupMode.Edit)
                                                    },
                                                    onConnectClick = {
                                                        presentConnectionSetup(initialProfile = null, mode = ConnectionSetupMode.First)
                                                    },
                                                    onAddServerClick = {
                                                        presentConnectionSetup(initialProfile = null, mode = ConnectionSetupMode.Add)
                                                    },
                                                    onManageServersClick = { backStack.addAll(manageServersRoutes(useSplitLayout)) },
                                                    selectedSessionId = if (useSplitLayout) paneSelection?.sessionId else null,
                                                    sessionKeyboardNavigationEnabled = useSplitLayout,
                                                    onHomeIdleChange = { homeContentIdle = it },
                                                    recentsPromoReady = homeIdle && whatsNewState.launchDecided,
                                                    whatsNewOfferedThisLaunch = whatsNewState.offeredThisLaunch,
                                                    onSupportUsClick = { backStack.addRouteUnlessTop(SupportUsHome) },
                                                    viewModel = hiltViewModel(homeViewModelStoreOwner),
                                                )
                                            }
                                            if (showsSplit) {
                                                OpenCodeSplitPane(
                                                    screen = OpenCodeSplitPaneScreen.Home,
                                                    leading = home,
                                                    trailing = { control ->
                                                        KeyboardShortcutHandler(
                                                            KeyboardShortcutAction.ToggleSidebar,
                                                            onShortcut = control.toggle,
                                                        )
                                                        HomeSessionPane(
                                                            paneStack = paneStack,
                                                            detailControl = control,
                                                        )
                                                    },
                                                )
                                            } else {
                                                home()
                                            }
                                        }
                                    }
                                    entry<SettingsHome> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.SETTINGS,
                                            )
                                            LaunchedEffect(Unit) {
                                                settingsViewModel.refreshServersSummary()
                                                notificationsViewModel.refresh()
                                            }
                                            val context = LocalContext.current
                                            val appVersion = remember(context) { AppVersion.from(context) }
                                            val useSplitLayout = currentOpenCodeUsesSplitLayout()
                                            var settingsDetail by rememberSaveable { mutableStateOf(SettingsDetail.Servers) }
                                            val visibleSettingsDetail = settingsDetail
                                            // Last layout this entry rendered, so only a split -> compact
                                            // transition (not first composition) hands off the detail.
                                            var settingsRenderedSplit by rememberSaveable { mutableStateOf(useSplitLayout) }
                                            LaunchedEffect(useSplitLayout) {
                                                if (settingsRenderedSplit && !useSplitLayout) {
                                                    // Window narrowed: hand the open detail to the stacked route.
                                                    // The selection is kept for when the window widens again.
                                                    val route = visibleSettingsDetail.route
                                                    if (backStack.lastOrNull() != route) {
                                                        backStack.add(route)
                                                    }
                                                }
                                                settingsRenderedSplit = useSplitLayout
                                            }

                                            fun openSettingsDetail(detail: SettingsDetail) {
                                                if (useSplitLayout) {
                                                    settingsDetail = detail
                                                } else if (backStack.lastOrNull() != detail.route) {
                                                    backStack.add(detail.route)
                                                }
                                            }
                                            // The Language row's subtitle. In the split pane this is the
                                            // same Screen Model the Language detail uses.
                                            val languageViewModel: LanguageSettingsViewModel = hiltViewModel()
                                            val languageState by languageViewModel.state.collectAsStateWithLifecycle()
                                            LifecycleResumeEffect(languageViewModel) {
                                                languageViewModel.refresh()
                                                onPauseOrDispose {}
                                            }
                                            val languageSummary = languageState.summary.resolve()
                                            val speechModelsState by settingsViewModel.speechModels.collectAsStateWithLifecycle()
                                            val feedbackSheet = rememberFeedbackSheetState()
                                            FeedbackSheet(
                                                sheetState = feedbackSheet,
                                                screen = FeedbackScreen.Settings,
                                                captureScreen = false,
                                            )
                                            val settings: @Composable () -> Unit = {
                                                SettingsScreen(
                                                    onSendFeedbackClick = feedbackSheet::open,
                                                    onDeveloperToolsClick = {
                                                        openSettingsDetail(SettingsDetail.DeveloperTools)
                                                    },
                                                    onDiagnosticLogsClick = {
                                                        openSettingsDetail(SettingsDetail.DiagnosticLogs)
                                                    },
                                                    onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                    onServersClick = {
                                                        serversViewModel.refresh()
                                                        openSettingsDetail(SettingsDetail.Servers)
                                                    },
                                                    onAppearanceClick = {
                                                        openSettingsDetail(SettingsDetail.Appearance)
                                                    },
                                                    onPrivacySecurityClick = {
                                                        openSettingsDetail(SettingsDetail.PrivacySecurity)
                                                    },
                                                    onStorageClick = {
                                                        openSettingsDetail(SettingsDetail.Storage)
                                                    },
                                                    onAboutClick = {
                                                        openSettingsDetail(SettingsDetail.About)
                                                    },
                                                    languageSummary = languageSummary,
                                                    onLanguageClick = {
                                                        openSettingsDetail(SettingsDetail.Language)
                                                    },
                                                    speechModelsSummary = speechModelsSummary(speechModelsState),
                                                    onSpeechModelsClick = {
                                                        openSettingsDetail(SettingsDetail.SpeechModels)
                                                    },
                                                    onWhatsNewClick = {
                                                        openSettingsDetail(SettingsDetail.WhatsNew)
                                                    },
                                                    whatsNewBadgePending = whatsNewBadgePending,
                                                    selectedDetail = if (useSplitLayout) visibleSettingsDetail else null,
                                                    serversSummary = serversSummary,
                                                    notificationsSummary = notificationsState.settingsSummary.resolve(),
                                                    onNotificationsClick = {
                                                        openSettingsDetail(SettingsDetail.Notifications)
                                                    },
                                                    onAgentsClick = {
                                                        openSettingsDetail(SettingsDetail.Agents)
                                                    },
                                                    sessionCacheSizeLabel = sessionCacheSizeLabel,
                                                    onRefreshSessionCacheSize = settingsViewModel::refreshSessionCacheSize,
                                                    versionLabel = aboutVersionLabel(appVersion.version, appVersion.build),
                                                    supportsFollowUpDelivery =
                                                        settingsViewModel.supportsFollowUpDelivery(),
                                                    pinDeveloperTools = DeveloperToolsPreferences.pinInSettings,
                                                )
                                            }
                                            if (useSplitLayout) {
                                                OpenCodeSplitPane(
                                                    screen = OpenCodeSplitPaneScreen.Settings,
                                                    leading = settings,
                                                    trailing = { control ->
                                                        KeyboardShortcutHandler(
                                                            KeyboardShortcutAction.ToggleSidebar,
                                                            onShortcut = control.toggle,
                                                        )
                                                        settingsDetailContent(visibleSettingsDetail, control, ::openSettingsDetail) {}
                                                    },
                                                )
                                            } else {
                                                settings()
                                            }
                                        }
                                    }
                                    entry<AppearanceHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.Appearance, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<AgentsHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.Agents, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<LanguageHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.Language, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<SpeechModelsHome> { key ->
                                        RouteSurface {
                                            speechModelsContent(null, key.openSearch) { backStack.popRouteUnlessRoot() }
                                        }
                                    }
                                    entry<SpeechModelsStorageHome> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.SETTINGS_SPEECH_MODELS_STORAGE,
                                            )
                                            SpeechModelsStorageRoute(
                                                viewModel = hiltViewModel(),
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                            )
                                        }
                                    }
                                    entry<ThemePickerHome> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.SETTINGS_THEME_PICKER,
                                            )
                                            ThemePickerScreen(
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                onSelect = settingsViewModel::applyPreset,
                                            )
                                        }
                                    }
                                    entry<SyntaxPickerHome> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.SETTINGS_SYNTAX_PICKER,
                                            )
                                            SyntaxHighlightPickerScreen(
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                onSelect = settingsViewModel::applySyntaxPreset,
                                            )
                                        }
                                    }
                                    entry<ServersHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.Servers, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<NotificationsHome> { key ->
                                        RouteSurface {
                                            NotificationsSettingsRoute(
                                                viewModel = notificationsViewModel,
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                focusProfileId = key.focusProfileId,
                                            )
                                        }
                                    }
                                    entry<ServerHealth> { key ->
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.SERVER_HEALTH,
                                            )
                                            ServerHealthScreen(
                                                profileId = key.profileId,
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                            )
                                        }
                                    }
                                    entry<ConnectionSetupHome> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.CONNECTION_SETUP,
                                            )
                                            ConnectionSetupScreen(
                                                uiState = setupUiState,
                                                onNavigateBack = {
                                                    // Add server steps back inside the form first.
                                                    if (!setupViewModel.navigateBack()) {
                                                        leaveConnectionSetup()
                                                    }
                                                },
                                                onEditTabChanged = setupViewModel::onEditTabChanged,
                                                onNameChanged = setupViewModel::onNameChanged,
                                                onBaseUrlChanged = setupViewModel::onBaseUrlChanged,
                                                onUsernameChanged = setupViewModel::onUsernameChanged,
                                                onPasswordChanged = setupViewModel::onPasswordChanged,
                                                onCredentialSegmentChanged =
                                                    setupViewModel::onCredentialSegmentChanged,
                                                onPairingCodeChanged = setupViewModel::onPairingCodeChanged,
                                                onPasswordFocusConsumed =
                                                    setupViewModel::consumePasswordFocusRequest,
                                                onSubmit = {
                                                    setupViewModel.submit {
                                                        leaveConnectionSetup()
                                                    }
                                                },
                                                onSnackbarDismissed = setupViewModel::consumeSnackbar,
                                                onPairingQRScanned = setupViewModel::applyPairingQR,
                                                onPairingQRCameraDenied =
                                                    setupViewModel::pairingQRCameraDenied,
                                                onPairingQRCameraUnavailable =
                                                    setupViewModel::pairingQRCameraUnavailable,
                                                onShowPairingCodeForm = setupViewModel::showPairingCodeForm,
                                                onShowHostPasswordForm = setupViewModel::showHostPasswordForm,
                                                onShowScanInstructions = setupViewModel::showScanInstructions,
                                                onConfirmCleartext = setupViewModel::confirmCleartextWarning,
                                                onDismissCleartext = setupViewModel::dismissCleartextWarning,
                                                onConfirmSaveConflict = setupViewModel::confirmSaveConflict,
                                                onDismissSaveConflict = setupViewModel::dismissSaveConflict,
                                                iconSection = {
                                                    val badges by iconEditorViewModel.badges.collectAsStateWithLifecycle()
                                                    val profileId = setupUiState.profileId
                                                    val serverName =
                                                        setupUiState.name.trim().ifBlank {
                                                            ConnectionProfileIdentity.hostLabel(setupUiState.baseUrl)
                                                        }
                                                    val subject = BadgeSubject.server(profileId, serverName)
                                                    ServerIconSection(
                                                        subject = subject,
                                                        icon = badges.servers.icon(subject.key),
                                                        color = badges.servers.color(subject.key),
                                                        enabled = !setupUiState.isBusy,
                                                        onClick = {
                                                            iconEditorViewModel.open(
                                                                ItemIconTarget.Server(
                                                                    profileId = profileId,
                                                                    name = serverName,
                                                                    host = ConnectionProfileIdentity.hostLabel(setupUiState.baseUrl),
                                                                ),
                                                            )
                                                        },
                                                    )
                                                },
                                                notificationsSection = {
                                                    val profileId = setupUiState.profileId
                                                    LaunchedEffect(profileId) { notificationsViewModel.refresh() }
                                                    NotificationsEditServerRow(
                                                        summary = notificationsState.editRowSummary(profileId)?.resolve(),
                                                        onClick = {
                                                            backStack.addRouteUnlessTop(
                                                                NotificationsHome(focusProfileId = profileId),
                                                            )
                                                        },
                                                        modifier = Modifier.padding(top = 24.dp).padding(horizontal = 20.dp),
                                                    )
                                                },
                                                onRemove = {
                                                    setupViewModel.removeConnection {
                                                        leaveConnectionSetup()
                                                    }
                                                },
                                            )
                                            ItemIconEditorSheet(viewModel = iconEditorViewModel)
                                        }
                                    }
                                    entry<DeveloperToolsHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.DeveloperTools, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<FeatureFlagsHome> {
                                        RouteSurface {
                                            FeatureFlagsRoute(onNavigateBack = { backStack.popRouteUnlessRoot() })
                                        }
                                    }
                                    entry<WhatsNewHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.WhatsNew, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<PrivacySecurityHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.PrivacySecurity, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<StorageHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.Storage, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<AboutHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.About, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<SupportUsHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.SupportUs, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<DiagnosticLogsHome> {
                                        RouteSurface {
                                            settingsDetailContent(SettingsDetail.DiagnosticLogs, null, openStackedSettingsDetail) {
                                                backStack.popRouteUnlessRoot()
                                            }
                                        }
                                    }
                                    entry<SessionChatPlaygroundHome> {
                                        RouteSurface(edgeToEdgeBottom = true) {
                                            SessionChatPlaygroundScreen(onNavigateBack = { backStack.popRouteUnlessRoot() })
                                        }
                                    }
                                    entry<ComponentGalleryHome> {
                                        RouteSurface {
                                            ComponentGalleryScreen(
                                                onEntryClick = { entryId -> backStack.add(ComponentGalleryDetail(entryId)) },
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                            )
                                        }
                                    }
                                    entry<ComponentGalleryDetail> { key ->
                                        RouteSurface(edgeToEdgeBottom = key.entryId.usesEdgeToEdgeBottomChrome()) {
                                            val entry = ComponentGalleryEntries.first { it.id == key.entryId }
                                            if (key.entryId == ComponentGalleryEntryId.MessageList) {
                                                MessageListGalleryDetailScreen(
                                                    onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                )
                                            } else {
                                                ComponentGalleryDetailScreen(
                                                    entry = entry,
                                                    themeMode = themeMode,
                                                    onThemeModeChange = { themeMode = it },
                                                    onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                ) {
                                                    when (key.entryId) {
                                                        ComponentGalleryEntryId.Colors -> ColorGalleryScreen()
                                                        ComponentGalleryEntryId.Typography -> TypographyGalleryScreen()
                                                        ComponentGalleryEntryId.Icons -> IconsGalleryScreen()
                                                        ComponentGalleryEntryId.FileIcon -> FileIconGalleryScreen()
                                                        ComponentGalleryEntryId.SkeletonIllustration ->
                                                            SkeletonIllustrationGalleryScreen()
                                                        ComponentGalleryEntryId.PageIndicator -> PageIndicatorGalleryScreen()
                                                        ComponentGalleryEntryId.BottomFade -> BottomFadeGalleryScreen()
                                                        ComponentGalleryEntryId.Tag -> TagGalleryScreen()
                                                        ComponentGalleryEntryId.KeyValueRow -> KeyValueRowGalleryScreen()
                                                        ComponentGalleryEntryId.Charts -> ChartsGalleryScreen()
                                                        ComponentGalleryEntryId.Attachment -> AttachmentGalleryScreen()
                                                        ComponentGalleryEntryId.ImageGallery -> ImageGalleryGalleryScreen()
                                                        ComponentGalleryEntryId.OutgoingMessage -> OutgoingMessageGalleryScreen()
                                                        ComponentGalleryEntryId.TruncationRow -> TruncationRowGalleryScreen()
                                                        ComponentGalleryEntryId.AssistantMessage -> AssistantMessageGalleryScreen()
                                                        ComponentGalleryEntryId.ToolCallCard -> ToolCallCardGalleryScreen()
                                                        ComponentGalleryEntryId.MessageNote -> MessageNoteGalleryScreen()
                                                        ComponentGalleryEntryId.LinkCards -> LinkCardsGalleryScreen()
                                                        ComponentGalleryEntryId.TimelineNotice -> TimelineNoticeGalleryScreen()
                                                        ComponentGalleryEntryId.ChildSessionRow -> ChildSessionRowGalleryScreen()
                                                        ComponentGalleryEntryId.TaskRow -> TaskRowGalleryScreen()
                                                        ComponentGalleryEntryId.ShellRow -> ShellRowGalleryScreen()
                                                        ComponentGalleryEntryId.StepRail -> StepRailGalleryScreen()
                                                        ComponentGalleryEntryId.ActivityCard -> ActivityCardGalleryScreen()
                                                        ComponentGalleryEntryId.ActivityLine -> ActivityLineGalleryScreen()
                                                        ComponentGalleryEntryId.WorkingIndicator ->
                                                            WorkingIndicatorGalleryScreen()
                                                        ComponentGalleryEntryId.ReasoningRow -> ReasoningRowGalleryScreen()
                                                        ComponentGalleryEntryId.TopBar -> TopBarGalleryScreen()
                                                        ComponentGalleryEntryId.ActionBar -> ActionBarGalleryScreen()
                                                        ComponentGalleryEntryId.SplitPane -> SplitPaneGalleryScreen()
                                                        ComponentGalleryEntryId.OverflowMenu -> OverflowMenuGalleryScreen()
                                                        ComponentGalleryEntryId.BottomSheet -> BottomSheetGalleryScreen()
                                                        ComponentGalleryEntryId.Dialog -> DialogGalleryScreen()
                                                        ComponentGalleryEntryId.Modal -> ModalGalleryScreen()
                                                        ComponentGalleryEntryId.Snackbar -> SnackbarGalleryScreen()
                                                        ComponentGalleryEntryId.ListItem -> ListItemGalleryScreen()
                                                        ComponentGalleryEntryId.SelectableCard ->
                                                            SelectableCardGalleryScreen()
                                                        ComponentGalleryEntryId.OptionCard -> OptionCardGalleryScreen()
                                                        ComponentGalleryEntryId.PickerCard -> PickerCardGalleryScreen()
                                                        ComponentGalleryEntryId.IconEditor -> IconEditorGalleryScreen()
                                                        ComponentGalleryEntryId.ListGroup -> ListGroupGalleryScreen()
                                                        ComponentGalleryEntryId.SectionHeader -> SectionHeaderGalleryScreen()
                                                        ComponentGalleryEntryId.FeatureItem -> FeatureItemGalleryScreen()
                                                        ComponentGalleryEntryId.ReorderableList -> ReorderableListGalleryScreen()
                                                        ComponentGalleryEntryId.ChoiceBadge -> ChoiceBadgeGalleryScreen()
                                                        ComponentGalleryEntryId.SegmentedControl -> SegmentedControlGalleryScreen()
                                                        ComponentGalleryEntryId.TextSizeSlider -> TextSizeSliderGalleryScreen()
                                                        ComponentGalleryEntryId.MenuChip -> MenuChipGalleryScreen()
                                                        ComponentGalleryEntryId.ChipRows -> ChipRowsGalleryScreen()
                                                        ComponentGalleryEntryId.ActionPill -> ActionPillGalleryScreen()
                                                        ComponentGalleryEntryId.ActionTile -> ActionTileGalleryScreen()
                                                        ComponentGalleryEntryId.FloatingPill -> FloatingPillGalleryScreen()
                                                        ComponentGalleryEntryId.BackgroundWorkPill -> BackgroundWorkPillGalleryScreen()
                                                        ComponentGalleryEntryId.ComposerSuggestionOverlay ->
                                                            ComposerSuggestionOverlayGalleryScreen()
                                                        ComponentGalleryEntryId.ReviewChangesPill -> ReviewChangesPillGalleryScreen()
                                                        ComponentGalleryEntryId.SessionBranchPill ->
                                                            SessionBranchPillGalleryScreen()
                                                        ComponentGalleryEntryId.SessionTodoItem -> SessionTodoItemGalleryScreen()
                                                        ComponentGalleryEntryId.HunkNavigationPill -> HunkNavigationPillGalleryScreen()
                                                        ComponentGalleryEntryId.UnifiedDiff -> UnifiedDiffGalleryScreen()
                                                        ComponentGalleryEntryId.CodeFile -> CodeFileGalleryScreen()
                                                        ComponentGalleryEntryId.TreeRow -> TreeRowGalleryScreen()
                                                        ComponentGalleryEntryId.FileTabs -> FileTabsGalleryScreen()
                                                        ComponentGalleryEntryId.Button -> ButtonGalleryScreen()
                                                        ComponentGalleryEntryId.SplitButton -> SplitButtonGalleryScreen()
                                                        ComponentGalleryEntryId.ButtonGroup -> ButtonGroupGalleryScreen()
                                                        ComponentGalleryEntryId.TextInput -> TextInputGalleryScreen()
                                                        ComponentGalleryEntryId.ServerAddressInput ->
                                                            ServerAddressInputGalleryScreen()
                                                        ComponentGalleryEntryId.EmptyState ->
                                                            EmptyStateGalleryScreen()
                                                        ComponentGalleryEntryId.StatusStack ->
                                                            StatusStackGalleryScreen()
                                                        ComponentGalleryEntryId.DiffStat -> DiffStatGalleryScreen()
                                                        ComponentGalleryEntryId.InlineNotice ->
                                                            InlineNoticeGalleryScreen()
                                                        ComponentGalleryEntryId.KeyboardHint ->
                                                            KeyboardHintGalleryScreen()
                                                        ComponentGalleryEntryId.CodeSnippet ->
                                                            CodeSnippetGalleryScreen()
                                                        ComponentGalleryEntryId.SessionList ->
                                                            SessionListGalleryScreen()
                                                        ComponentGalleryEntryId.SessionListSkeleton ->
                                                            SessionListSkeletonGalleryScreen()
                                                        ComponentGalleryEntryId.SessionListDock ->
                                                            SessionListDockGalleryScreen()
                                                        ComponentGalleryEntryId.SessionStatusBar ->
                                                            SessionStatusBarGalleryScreen()
                                                        ComponentGalleryEntryId.SessionComposer ->
                                                            SessionComposerGalleryScreen()
                                                        ComponentGalleryEntryId.DictationCard ->
                                                            DictationCardGalleryScreen()
                                                        ComponentGalleryEntryId.SpeechModels ->
                                                            SpeechModelsGalleryScreen()
                                                        ComponentGalleryEntryId.DropOverlay ->
                                                            DropOverlayGalleryScreen()
                                                        ComponentGalleryEntryId.RenderedMarkdown ->
                                                            RenderedMarkdownGalleryScreen()
                                                        ComponentGalleryEntryId.MessageList -> Unit
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    entry<TerminalsCatalog> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.TERMINALS_CATALOG,
                                            )
                                            TerminalsCatalogScreen(
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                onOpenTerminal = { worktree, projectTitle, ptyId ->
                                                    backStack.add(
                                                        Terminal(
                                                            worktree = worktree,
                                                            projectTitle = projectTitle,
                                                            ptyId = ptyId,
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                    entry<ArchivedSessions> { key ->
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.ARCHIVED_SESSIONS,
                                            )
                                            ArchivedSessionsScreen(
                                                scopeId = key.scopeId,
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                onOpenSession = { directory, sessionId, title ->
                                                    backStack.add(SessionChat(sessionId = sessionId, sessionTitle = title, worktree = directory))
                                                },
                                            )
                                        }
                                    }
                                    entry<AllSessionsHome> { key ->
                                        RouteSurface(edgeToEdgeBottom = true) {
                                            AllSessionsScreen(
                                                homeFilterId = key.homeFilterId,
                                                focusSearch = key.focusSearch,
                                                homeViewModel = hiltViewModel(homeViewModelStoreOwner),
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                onSessionClick = { target -> backStack.add(target.toSessionChatRoute()) },
                                            )
                                        }
                                    }
                                    entry<WorktreesHome> {
                                        RouteSurface {
                                            ProductRouteScreenViewEffect(
                                                screenId = ProductAnalytics.Screen.WORKTREES,
                                            )
                                            WorktreesScreen(
                                                onNavigateBack = { backStack.popRouteUnlessRoot() },
                                                onOpenSession = { sessionId, title, directory ->
                                                    backStack.add(
                                                        SessionOpenTarget(sessionId = sessionId, title = title, worktree = directory)
                                                            .toSessionChatRoute(),
                                                    )
                                                },
                                                homeShowsWorktrees = HomeDisplayPreferences.showsWorktrees,
                                            )
                                        }
                                    }
                                    chatFlowEntries(rootChatFlowNavigator)
                                },
                        )
                }
            }
        }
    }
}

@Suppress("ktlint:standard:property-naming")
private const val RouteTransitionDurationMillis = 220

/** How long a push notification's profile switch may take to reset Home before its session opens. */
private const val PUSH_OPEN_RESET_WAIT_MS = 3_000L

internal fun forwardRouteTransition() =
    (
        slideInHorizontally(
            animationSpec = tween(RouteTransitionDurationMillis),
            initialOffsetX = { it / 5 },
        ) + fadeIn(animationSpec = tween(RouteTransitionDurationMillis))
    ) togetherWith (
        slideOutHorizontally(
            animationSpec = tween(RouteTransitionDurationMillis),
            targetOffsetX = { -it / 8 },
        ) + fadeOut(animationSpec = tween(RouteTransitionDurationMillis))
    )

internal fun backwardRouteTransition() =
    (
        slideInHorizontally(
            animationSpec = tween(RouteTransitionDurationMillis),
            initialOffsetX = { -it / 8 },
        ) + fadeIn(animationSpec = tween(RouteTransitionDurationMillis))
    ) togetherWith (
        slideOutHorizontally(
            animationSpec = tween(RouteTransitionDurationMillis),
            targetOffsetX = { it / 5 },
        ) + fadeOut(animationSpec = tween(RouteTransitionDurationMillis))
    )

@Composable
internal fun RouteSurface(
    edgeToEdgeBottom: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (edgeToEdgeBottom) Modifier else Modifier.navigationBarsPadding()),
        color = MaterialTheme.colorScheme.background,
        content = content,
    )
}

private fun ComponentGalleryEntryId.usesEdgeToEdgeBottomChrome(): Boolean =
    this == ComponentGalleryEntryId.SessionList ||
        this == ComponentGalleryEntryId.SessionListDock ||
        this == ComponentGalleryEntryId.SessionComposer

/** Routes that show one server's sessions, so a server switch or clear removes them. */
internal fun NavKey.isSessionScoped(): Boolean =
    when (this) {
        is SessionChat,
        is SessionContext,
        is Changes,
        is FileBrowser,
        is SessionToolGroup,
        is Terminal,
        is TerminalsCatalog,
        is WorktreesHome,
        is AllSessionsHome,
        -> true
        else -> false
    }

private fun SessionOpenTarget.toSessionChatRoute(): SessionChat =
    SessionChat(
        sessionId = sessionId,
        sessionTitle = title,
        worktree = worktree,
        optimisticNavigationInstanceId = optimisticNavigationInstanceId,
    )

/**
 * Routes Home's "Manage in Settings" pushes: Settings with Servers open (#1250). On compact width
 * Servers stacks on Settings, so Back returns to the Settings root; the split view shows Servers
 * as Settings' default detail.
 */
internal fun manageServersRoutes(useSplitLayout: Boolean): List<NavKey> =
    if (useSplitLayout) listOf(SettingsHome) else listOf(SettingsHome, ServersHome)

/** Stacked route that shows a Settings detail on compact width. */
private val SettingsDetail.route: NavKey
    get() =
        when (this) {
            SettingsDetail.Servers -> ServersHome
            SettingsDetail.Notifications -> NotificationsHome()
            SettingsDetail.Agents -> AgentsHome
            SettingsDetail.Appearance -> AppearanceHome
            SettingsDetail.Language -> LanguageHome
            SettingsDetail.SpeechModels -> SpeechModelsHome()
            SettingsDetail.DiagnosticLogs -> DiagnosticLogsHome
            SettingsDetail.DeveloperTools -> DeveloperToolsHome
            SettingsDetail.WhatsNew -> WhatsNewHome
            SettingsDetail.PrivacySecurity -> PrivacySecurityHome
            SettingsDetail.Storage -> StorageHome
            SettingsDetail.About -> AboutHome
            SettingsDetail.SupportUs -> SupportUsHome
        }

/**
 * Hands the Home split pane's screens to the stacked routes when the window narrows, and returns
 * whether the split must still be composed. Navigation3 only clears the ViewModels of entries it
 * sees leave the stack while composed, so the pane stays until it has recomposed with its reset
 * stack instead of disappearing in the same frame and keeping the handed-off ViewModels.
 */
@Composable
internal fun rememberHomeSessionPaneHandoff(
    useSplitLayout: Boolean,
    paneStack: MutableList<NavKey>,
    onHandOff: (List<NavKey>) -> Unit,
): Boolean {
    val currentOnHandOff by rememberUpdatedState(onHandOff)
    var handoffPending by remember { mutableStateOf(false) }
    LaunchedEffect(useSplitLayout) {
        if (!useSplitLayout && paneStack.paneSelection != null) {
            handoffPending = true
            currentOnHandOff(paneStack.handOffPane())
        }
    }
    val hasSelection = paneStack.paneSelection != null
    if (handoffPending && !hasSelection) {
        // Runs after the composition that recomposed the pane with its reset stack.
        SideEffect { handoffPending = false }
    }
    return useSplitLayout || hasSelection || handoffPending
}

private const val HomeSessionPaneCrossfadeMillis = 200

private fun homeSessionPaneCrossfade() =
    fadeIn(animationSpec = tween(HomeSessionPaneCrossfadeMillis)) togetherWith
        fadeOut(animationSpec = tween(HomeSessionPaneCrossfadeMillis))

/**
 * Trailing pane of the Home split view: a nested [NavDisplay] over [paneStack], so screens
 * opened from the selected session stay inside the pane. Each entry gets its own ViewModelStore,
 * cleared when the entry leaves the pane stack, matching how a popped root route behaves.
 */
@Composable
private fun HomeSessionPane(
    paneStack: NavBackStack<NavKey>,
    detailControl: OpenCodeSplitPaneDetailControl,
) {
    // Entries are built once per stack change, so they read the live control through state.
    val currentDetailControl by rememberUpdatedState(detailControl)
    val navigator = remember(paneStack) { paneStack.paneChatFlowNavigator() }
    NavDisplay(
        backStack = paneStack,
        onBack = { paneStack.popRouteUnlessRoot() },
        entryDecorators = rememberMainNavEntryDecorators(),
        transitionSpec = {
            // A new pane root is a selection change, not a push: crossfade so the shared top
            // bar and composer stay put while the chat content changes.
            if (targetState.previousEntries.isEmpty()) {
                homeSessionPaneCrossfade()
            } else {
                forwardRouteTransition()
            }
        },
        popTransitionSpec = { backwardRouteTransition() },
        predictivePopTransitionSpec = { backwardRouteTransition() },
        entryProvider =
            entryProvider {
                chatFlowEntries(
                    navigator = navigator,
                    sessionChatDetailControl = { key ->
                        // A previous selection fading out has left the stack; it keeps the
                        // sidebar toggle instead of flashing a back arrow. Pushed child chats
                        // carry a parentId.
                        val isRoot = paneStack.firstOrNull() == key || (key.parentId == null && key !in paneStack)
                        currentDetailControl.takeIf { isRoot }
                    },
                )
                entry<HomeSessionPanePlaceholder> {
                    RouteSurface(edgeToEdgeBottom = true) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            OpenCodeTopBar(leading = openCodeDetailLeading(currentDetailControl) {})
                            OpenCodeEmptyState(
                                title = stringResource(R.string.home_no_session_selected_title),
                                message = stringResource(R.string.home_no_session_selected_message),
                                icon = OpenCodeIcons.List,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .navigationBarsPadding(),
                            )
                        }
                    }
                }
            },
    )
}
