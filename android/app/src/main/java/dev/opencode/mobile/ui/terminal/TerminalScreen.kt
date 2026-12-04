package dev.opencode.mobile.ui.terminal

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.ThemeManager
import dev.opencode.mobile.theme.ThemeResolver
import dev.opencode.mobile.theme.letterAccentForWorktree
import dev.opencode.mobile.theme.letterCharacterForProject
import dev.opencode.mobile.theme.openCodeRegionTextSize
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeEmptyStateAction
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeStatusStack
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarAction
import dev.opencode.mobile.ui.components.OpenCodeTopBarSubtitleLeading
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.sessionchat.view.SessionChatMessageActionsTarget
import dev.opencode.mobile.ui.sessionchat.view.SessionChatSelectTextSheet

@Composable
fun TerminalScreen(
    worktree: String,
    projectTitle: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    ptyId: String? = null,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
    usesReadableColumn: Boolean = true,
    viewModel: TerminalViewModel = hiltViewModel(key = "terminal-$worktree-${ptyId.orEmpty()}"),
) {
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.appear(worktree, ptyId)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.disappear()
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val controller = remember { TerminalEmulatorController() }
    var selectTextTarget by remember { mutableStateOf<SessionChatMessageActionsTarget?>(null) }
    SessionChatSelectTextSheet(target = selectTextTarget, onDismiss = { selectTextTarget = null })
    val isLive = uiState is TerminalUiState.Live || uiState is TerminalUiState.Reconnecting
    val selectTextLabel = stringResource(R.string.terminal_select_text)
    val pasteLabel = stringResource(R.string.terminal_paste)
    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = stringResource(R.string.terminal_title),
            subtitle = projectTitle,
            subtitleLeading =
                OpenCodeTopBarSubtitleLeading.Letter(
                    letterCharacterForProject(projectTitle),
                    letterAccentForWorktree(worktree),
                ),
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            actions =
                if (isLive) {
                    listOf(
                        OpenCodeTopBarAction.Paste(pasteLabel, onPaste = controller::paste),
                        OpenCodeTopBarAction.Icon(OpenCodeIcons.TextSelect, selectTextLabel) {
                            controller.readText { text ->
                                if (text.isNotEmpty()) selectTextTarget = terminalSelectTextTarget(text)
                            }
                        },
                    )
                } else {
                    emptyList()
                },
            showDivider = true,
        )
        val terminalBody: @Composable () -> Unit = {
            when (uiState) {
                TerminalUiState.Connecting ->
                    OpenCodeStatusStack(
                        title = stringResource(R.string.terminal_connecting_title),
                        subtitle = stringResource(R.string.terminal_connecting_subtitle),
                        modifier = Modifier.fillMaxSize(),
                    )
                is TerminalUiState.Live,
                is TerminalUiState.Reconnecting,
                ->
                    TerminalLivePane(viewModel = viewModel, controller = controller)
                TerminalUiState.ConnectFailed ->
                    TerminalErrorContent(
                        title = stringResource(R.string.terminal_connect_failed_title),
                        message = stringResource(R.string.terminal_connect_failed_message),
                        onRetry = viewModel::retry,
                    )
                TerminalUiState.Exited ->
                    TerminalErrorContent(
                        title = stringResource(R.string.terminal_exited),
                        message = stringResource(R.string.terminal_exited),
                        onRetry = viewModel::retry,
                    )
            }
        }
        if (usesReadableColumn) {
            OpenCodeReadableColumn(modifier = Modifier.weight(1f)) { terminalBody() }
        } else {
            Box(Modifier.weight(1f)) { terminalBody() }
        }
    }
}

@Composable
private fun TerminalLivePane(
    viewModel: TerminalViewModel,
    controller: TerminalEmulatorController,
) {
    val isDark = LocalOpenCodeDarkTheme.current
    val tokens = if (isDark) ThemeManager.resolvedDark else ThemeManager.resolvedLight
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .imePadding(),
    ) {
        // Code text size (#1044) over the phone's font scale; xterm takes CSS px, which are dp.
        val fontSizePx = openCodeRegionTextSize(AppearanceTextRegion.Code, TERMINAL_BASE_FONT_SIZE_PX.sp).value
        TerminalEmulator(
            output = viewModel.output,
            backgroundHex = tokens["background-base"],
            foregroundHex = tokens["text-strong"],
            fontSizePx = fontSizePx,
            controller = controller,
            onEvent = { event ->
                when (event) {
                    TerminalEmulatorEvent.Ready -> Unit
                    is TerminalEmulatorEvent.Data -> viewModel.sendInput(event.text)
                    is TerminalEmulatorEvent.Resize -> viewModel.resize(event.cols, event.rows)
                    is TerminalEmulatorEvent.OpenLink -> context.openTerminalLink(event.url)
                }
            },
            modifier =
                Modifier
                    .weight(1f)
                    .background(ThemeResolver.parseHexColor(tokens["background-base"])),
        )
        TerminalControlStrip(onSend = viewModel::sendInput)
    }
}

/** The Select text sheet re-keys on the target id; the terminal only ever shows one. */
private fun terminalSelectTextTarget(text: String) =
    SessionChatMessageActionsTarget(id = "terminal", text = text, showsRevertMessage = false)

/** Opens a link from the terminal in the user's browser; a phone with none leaves it unopened. */
private fun Context.openTerminalLink(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Log.w("TerminalScreen", "No app can open a terminal link")
    }
}

@Composable
private fun TerminalErrorContent(
    title: String,
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        OpenCodeEmptyState(
            title = title,
            message = message,
            primaryAction = OpenCodeEmptyStateAction(title = stringResource(R.string.terminal_retry), onClick = onRetry),
        )
    }
}
