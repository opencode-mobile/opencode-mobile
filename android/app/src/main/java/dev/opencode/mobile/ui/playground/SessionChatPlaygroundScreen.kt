package dev.opencode.mobile.ui.playground

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.message.DisplayMessagePreparing
import dev.opencode.mobile.domain.message.MessageContentPreparer
import dev.opencode.mobile.domain.message.asDisplayMessagePreparing
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeOverflowMenuEntry
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.sessionchat.SessionChatScreen
import dev.opencode.mobile.ui.sessionchat.SessionChatTitleMenu
import dev.opencode.mobile.ui.viewoptions.settingsSubtitleRes
import dev.opencode.mobile.ui.viewoptions.settingsTitleRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * Developer Tools → Session Chat Playground: the real Session Chat screen over a
 * [PlaygroundWorld]. The chat title picks the scenario; floating controls switch between the
 * scenarios of a section and play a script; the overflow menu switches the Timeline Style.
 */
@HiltViewModel
class SessionChatPlaygroundViewModel
    internal constructor(
        private val preparing: DisplayMessagePreparing,
        /** Draws the scenarios' pictures; JVM tests keep the bundled swatches, where nothing can be drawn. */
        painter: PlaygroundPainter = PlaygroundPainter.Swatches,
        private val nowMs: () -> Long = { System.currentTimeMillis() },
    ) : ViewModel() {
        @Inject
        constructor(contentPreparer: MessageContentPreparer) : this(contentPreparer.asDisplayMessagePreparing(), PlaygroundBitmapPainter)

        // Nothing the playground does may reach analytics or the real preferences.
        private val isolation = PlaygroundIsolation.begin()
        private var closed = false

        /** Pictures drawn for this visit, shared by every scenario it opens. */
        private val pictures = PlaygroundPictures(painter)
        private var generation = 0
        private val _session = MutableStateFlow(open(PlaygroundScenarioId.entries.first(), fast = false))

        /** The open scenario; a new value is a fresh world and screen model. */
        val session: StateFlow<OpenedPlayground> = _session.asStateFlow()

        /** How many steps each scenario's script has; zero for a still scenario. */
        val stepCounts: Map<PlaygroundScenarioId, Int> =
            PlaygroundScenarioId.entries.associateWith { PlaygroundScenarios.build(it, nowMs()).steps.size }

        /** Opens [id] fresh; a scripted one plays at once, at the speed the last one had. */
        fun select(id: PlaygroundScenarioId) {
            val current = _session.value.session
            val fast = current.player.progress.value.isFast
            current.close()
            _session.value = open(id, fast)
        }

        fun restart() = select(_session.value.session.scenario.id)

        /** The Timeline Style the chat shows: the one from Settings until the overflow menu picks another. */
        val timelineStyle: SessionChatTimelineStyle get() = SessionChatDisplayPreferences.timelineStyle

        /** Shows [style] in the playground only; Settings keeps its own once the playground closes. */
        fun setTimelineStyle(style: SessionChatTimelineStyle) {
            if (!closed) SessionChatDisplayPreferences.updateTimelineStyle(style)
        }

        fun selectPrevious() = select(neighbour(-1))

        fun selectNext() = select(neighbour(1))

        private fun neighbour(offset: Int): PlaygroundScenarioId {
            val all = PlaygroundScenarioId.entries
            val index = all.indexOf(_session.value.session.scenario.id)
            return all[(index + offset).mod(all.size)]
        }

        private fun open(
            id: PlaygroundScenarioId,
            fast: Boolean,
        ): OpenedPlayground {
            generation += 1
            val scenario = PlaygroundScenarios.build(id, nowMs())
            val session = PlaygroundSession(scenario, preparing, viewModelScope, nowMs, pictures)
            session.player.setFast(fast)
            return OpenedPlayground(generation, session)
        }

        override fun onCleared() {
            _session.value.session.close()
            closed = true
            isolation.close()
        }
    }

data class OpenedPlayground(
    val generation: Int,
    val session: PlaygroundSession,
)

@Composable
fun SessionChatPlaygroundScreen(
    onNavigateBack: () -> Unit,
    viewModel: SessionChatPlaygroundViewModel = hiltViewModel(),
) {
    val opened by viewModel.session.collectAsStateWithLifecycle()
    val session = opened.session
    val scenario = session.scenario
    val ready by session.ready.collectAsStateWithLifecycle()
    val progress by session.player.progress.collectAsStateWithLifecycle()
    var sheetVisible by remember { mutableStateOf(false) }
    var timelineStyleSheetVisible by remember { mutableStateOf(false) }
    val timelineStyle = viewModel.timelineStyle
    val timelineStyleTitle = stringResource(R.string.settings_timeline_style_title)
    val menuEntries =
        listOf(
            OpenCodeOverflowMenuEntry(
                title = timelineStyleTitle,
                subtitle = stringResource(timelineStyle.settingsTitleRes()),
                icon = OpenCodeIcons.Widgets,
                testTag = "playgroundTimelineStyleMenu",
                onClick = { timelineStyleSheetVisible = true },
            ),
            OpenCodeOverflowMenuEntry(
                title = "Scenarios",
                subtitle = scenario.id.label,
                icon = OpenCodeIcons.List,
                testTag = "playgroundScenariosMenu",
                onClick = { sheetVisible = true },
            ),
        )
    var snackbar by remember { mutableStateOf<OpenCodeSnackbarMessage?>(null) }
    // Kept across scenarios, so the capsule stays where it was put.
    val capsule = rememberSaveable(saver = PlaygroundCapsulePlacement.Saver) { PlaygroundCapsulePlacement() }

    LaunchedEffect(session) {
        session.world.notices.collect { snackbar = OpenCodeSnackbarMessage(it) }
    }
    val notAvailable: (String) -> Unit = { action -> session.world.notice(action) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (ready) {
            key(opened.generation) {
                val bound = scenario.boundSession
                SessionChatScreen(
                    sessionId = bound.id,
                    sessionTitle = bound.title,
                    worktree = bound.directory ?: PlaygroundContent.WORKTREE,
                    parentId = bound.parentId,
                    onNavigateBack = onNavigateBack,
                    onSessionContextClick = { _, _ -> notAvailable("Session context") },
                    onReviewChangesClick = { notAvailable("Changes") },
                    onChildSessionClick = { notAvailable("Opening a subagent") },
                    onToolGroupClick = { notAvailable("Tool groups") },
                    onSessionReplaceRequested = { notAvailable("Switching sessions") },
                    onTerminalRequested = { _, _ -> notAvailable("Terminal") },
                    onFilesRequested = { notAvailable("Files") },
                    onReportProblem = { notAvailable("Report a problem") },
                    titleMenu = SessionChatTitleMenu(scenario.id.title, menuEntries) { sheetVisible = true },
                    viewModel = session.chatViewModel,
                )
            }
        }
        PlaygroundPlaybackCapsule(
            scenario = scenario.id,
            progress = progress.takeIf { scenario.isScripted },
            idleLabel = if (scenario.isScripted) scenario.hint ?: "Ready" else scenario.id.title,
            placement = capsule,
            onSelect = viewModel::select,
            onPlayPause = { if (progress.isPlaying) session.player.pause() else session.player.play() },
            onNext = session.player::next,
            onRestart = viewModel::restart,
            onToggleSpeed = { session.player.setFast(!progress.isFast) },
        )
        PlaygroundScenarioSheet(
            visible = sheetVisible,
            current = scenario.id,
            stepCounts = viewModel.stepCounts,
            onSelect = { id ->
                sheetVisible = false
                viewModel.select(id)
            },
            onPrevious = viewModel::selectPrevious,
            onNext = viewModel::selectNext,
            onDismissRequest = { sheetVisible = false },
        )
        OpenCodeBottomSheet(
            visible = timelineStyleSheetVisible,
            title = timelineStyleTitle,
            onDismissRequest = { timelineStyleSheetVisible = false },
        ) {
            SessionChatTimelineStyle.entries.forEach { style ->
                OpenCodeBottomSheetEntry(
                    title = stringResource(style.settingsTitleRes()),
                    subtitle = stringResource(style.settingsSubtitleRes()),
                    selected = style == timelineStyle,
                    onClick = {
                        viewModel.setTimelineStyle(style)
                        timelineStyleSheetVisible = false
                    },
                    modifier = Modifier.testTag("playgroundTimelineStyle.${style.wireValue}"),
                )
            }
        }
        OpenCodeSnackbarHost(
            message = snackbar,
            onDismissed = { snackbar = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
