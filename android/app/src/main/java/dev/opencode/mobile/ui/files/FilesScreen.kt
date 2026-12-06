package dev.opencode.mobile.ui.files

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.backwardRouteTransition
import dev.opencode.mobile.forwardRouteTransition
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeFileTab
import dev.opencode.mobile.ui.components.OpenCodeFileTabs
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeSplitPane
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneScreen
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarLeading
import dev.opencode.mobile.ui.components.currentOpenCodeUsesSplitLayout
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve
import kotlinx.serialization.Serializable

@Serializable
private data object FilesTreeRoute : NavKey

@Serializable
private data class FilesViewerRoute(
    val path: String,
) : NavKey

/**
 * Read-only File Browser for the Session Chat [worktree]. Phones push the File Viewer over the
 * tree; split layouts show the tree beside a tabbed viewer.
 */
@Composable
fun FilesScreen(
    worktree: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Lab builds only: opens a loaded text file in the Highlighting Lab. */
    onOpenInHighlightingLab: ((path: String, source: String) -> Unit)? = null,
    viewModel: FilesViewModel = hiltViewModel(key = "files-$worktree"),
) {
    LaunchedEffect(worktree) { viewModel.bind(worktree) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val backStack = rememberNavBackStack(FilesTreeRoute)
    val useSplitLayout = currentOpenCodeUsesSplitLayout()
    val context = LocalContext.current
    var snackbar by remember { mutableStateOf<OpenCodeSnackbarMessage?>(null) }
    val pathCopied = stringResource(R.string.files_path_copied)
    val copyPath: (String) -> Unit = { path ->
        logFilesAction(ProductAnalytics.Action.FILES_VIEWER_COPY_PATH, viewer = true)
        copyFilePathToClipboard(context, path)
        snackbar = OpenCodeSnackbarMessage(pathCopied)
    }
    val treeActions =
        FilesTreeActions(
            onNavigateBack = {
                logFilesAction(ProductAnalytics.Action.FILES_BACK)
                onNavigateBack()
            },
            onToggleHidden = {
                logFilesAction(ProductAnalytics.Action.FILES_TOGGLE_HIDDEN)
                viewModel.toggleHidden()
            },
            onRefresh = {
                logFilesAction(ProductAnalytics.Action.FILES_REFRESH)
                viewModel.refresh()
            },
            onQueryChange = { query ->
                if (state.query.isBlank() && query.isNotBlank()) logFilesAction(ProductAnalytics.Action.FILES_UPDATE_QUERY)
                viewModel.setQuery(query)
            },
            onToggleDirectory = { path ->
                logFilesAction(ProductAnalytics.Action.FILES_TOGGLE_FOLDER)
                viewModel.toggleDirectory(path)
            },
            onRetryFolder = { path ->
                logFilesAction(ProductAnalytics.Action.FILES_RETRY)
                viewModel.retryFolder(path)
            },
            onRetryFind = {
                logFilesAction(ProductAnalytics.Action.FILES_RETRY)
                viewModel.retryFind()
            },
        )
    val openFile: (String) -> Unit = { path ->
        logFilesAction(ProductAnalytics.Action.FILES_OPEN_FILE)
        viewModel.openFile(path)
    }
    val toggleWrap = {
        logFilesAction(ProductAnalytics.Action.FILES_VIEWER_TOGGLE_WRAP, viewer = true)
        viewModel.toggleWrap()
    }
    val retryFile: (String) -> Unit = { path ->
        logFilesAction(ProductAnalytics.Action.FILES_VIEWER_RETRY, viewer = true)
        viewModel.retryFile(path)
    }
    val contentsCopied = stringResource(R.string.file_viewer_contents_copied)
    val shareChooserTitle = stringResource(R.string.file_viewer_share_file)
    val copyContents: (String) -> Unit = { path ->
        logFilesAction(ProductAnalytics.Action.FILES_VIEWER_COPY_CONTENTS, viewer = true)
        viewModel.copyContents(path)
    }
    val exportFile: (String, FilesExportTarget) -> Unit = { path, target ->
        logFilesAction(
            when (target) {
                FilesExportTarget.Share -> ProductAnalytics.Action.FILES_VIEWER_SHARE_FILE
                FilesExportTarget.Save -> ProductAnalytics.Action.FILES_VIEWER_SAVE_FILE
            },
            viewer = true,
        )
        viewModel.exportFile(path, target)
    }
    var pendingSave by remember { mutableStateOf<StagedProjectFile?>(null) }
    val saveLauncher =
        rememberLauncherForActivityResult(CreateProjectFileDocument()) { uri ->
            pendingSave?.let { viewModel.finishSave(it, uri?.toString()) }
            pendingSave = null
        }
    val effect = state.effect
    LaunchedEffect(effect) {
        when (effect) {
            null -> return@LaunchedEffect
            is FilesViewerEffect.CopyText -> {
                copyTextToClipboard(context, "File contents", effect.text)
                snackbar = OpenCodeSnackbarMessage(contentsCopied)
            }
            is FilesViewerEffect.Export ->
                when (effect.target) {
                    FilesExportTarget.Share -> context.startActivity(shareChooser(effect.file, shareChooserTitle))
                    FilesExportTarget.Save -> {
                        pendingSave = effect.file
                        try {
                            saveLauncher.launch(effect.file)
                        } catch (_: ActivityNotFoundException) {
                            // No document provider: drop the staged file; Share still works.
                            viewModel.finishSave(effect.file, null)
                            pendingSave = null
                        }
                    }
                }
        }
        viewModel.consumeEffect()
    }
    val message = state.message?.resolve()
    LaunchedEffect(state.message) {
        if (message != null) {
            snackbar = OpenCodeSnackbarMessage(message)
            viewModel.consumeMessage()
        }
    }
    val toggleMarkdownSource: (String) -> Unit = { path ->
        logFilesAction(ProductAnalytics.Action.FILES_VIEWER_TOGGLE_MARKDOWN_SOURCE, viewer = true)
        viewModel.toggleMarkdownSource(path)
    }

    // Hand the open file between the pushed viewer (compact) and the active tab (split).
    LaunchedEffect(useSplitLayout) {
        if (useSplitLayout) {
            if (backStack.lastOrNull() is FilesViewerRoute) backStack.removeLastOrNull()
        } else {
            val active = viewModel.uiState.value.activePath
            if (active != null && backStack.lastOrNull() !is FilesViewerRoute) {
                backStack.add(FilesViewerRoute(active))
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (useSplitLayout) {
            OpenCodeSplitPane(
                screen = OpenCodeSplitPaneScreen.Files,
                leading = {
                    FilesTreePane(
                        state = state,
                        actions = treeActions,
                        selectedPath = state.activePath,
                        onOpenFile = openFile,
                    )
                },
                trailing = { control ->
                    val viewer = state.activeViewer
                    if (viewer == null) {
                        Column(Modifier.fillMaxSize()) {
                            OpenCodeTopBar(leading = openCodeDetailLeading(control) {})
                            OpenCodeEmptyState(
                                title = stringResource(R.string.files_no_file_title),
                                message = stringResource(R.string.files_no_file_message),
                                icon = OpenCodeIcons.Description,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        FilesViewerPane(
                            viewer = viewer,
                            wrapLines = state.wrapLines,
                            leading = openCodeDetailLeading(control) {},
                            onCopyPath = { copyPath(viewer.path) },
                            onToggleWrap = toggleWrap,
                            onCopyContents = { copyContents(viewer.path) },
                            onExport = { target -> exportFile(viewer.path, target) },
                            isExporting = state.exportingPath != null,
                            onRetry = { retryFile(viewer.path) },
                            onToggleMarkdownSource = { toggleMarkdownSource(viewer.path) },
                            onOpenInHighlightingLab = onOpenInHighlightingLab,
                            onVisibleLinesChange = { first, last -> viewModel.onVisibleLinesChange(viewer.path, first, last) },
                            tabs = {
                                OpenCodeFileTabs(
                                    tabs = state.tabs.map { path -> OpenCodeFileTab(id = path, title = path.substringAfterLast('/')) },
                                    selectedTabId = state.activePath,
                                    onSelect = { path ->
                                        logFilesAction(ProductAnalytics.Action.FILES_SELECT_TAB)
                                        viewModel.selectTab(path)
                                    },
                                    onClose = { path ->
                                        logFilesAction(ProductAnalytics.Action.FILES_CLOSE_TAB)
                                        viewModel.closeTab(path)
                                    },
                                )
                            },
                        )
                    }
                },
            )
        } else {
            val closeViewer: (String) -> Unit = { path ->
                backStack.removeLastOrNull()
                viewModel.closeTab(path)
            }
            NavDisplay(
                modifier = Modifier.fillMaxSize(),
                backStack = backStack,
                onBack = {
                    val top = backStack.lastOrNull()
                    if (top is FilesViewerRoute) closeViewer(top.path) else onNavigateBack()
                },
                transitionSpec = { forwardRouteTransition() },
                popTransitionSpec = { backwardRouteTransition() },
                predictivePopTransitionSpec = { backwardRouteTransition() },
                entryProvider =
                    entryProvider {
                        entry<FilesTreeRoute> {
                            FilesTreePane(
                                state = state,
                                actions = treeActions,
                                selectedPath = null,
                                onOpenFile = { path ->
                                    openFile(path)
                                    backStack.add(FilesViewerRoute(path))
                                },
                            )
                        }
                        entry<FilesViewerRoute> { route ->
                            LaunchedEffect(route.path) {
                                // Restored after process death: the Screen Model starts empty.
                                if (viewModel.uiState.value.viewers[route.path] == null) viewModel.openFile(route.path)
                            }
                            // Keep the last content while the pop transition runs after the tab closes.
                            val current = state.viewers[route.path]
                            var shown by remember(route.path) { mutableStateOf(current) }
                            if (current != null) shown = current
                            shown?.let { viewer ->
                                FilesViewerPane(
                                    viewer = viewer,
                                    wrapLines = state.wrapLines,
                                    leading =
                                        OpenCodeTopBarLeading.Back(
                                            onClick = {
                                                logFilesAction(ProductAnalytics.Action.FILES_VIEWER_BACK, viewer = true)
                                                closeViewer(viewer.path)
                                            },
                                        ),
                                    onCopyPath = { copyPath(viewer.path) },
                                    onToggleWrap = toggleWrap,
                                    onCopyContents = { copyContents(viewer.path) },
                                    onExport = { target -> exportFile(viewer.path, target) },
                                    isExporting = state.exportingPath != null,
                                    onRetry = { retryFile(viewer.path) },
                                    onToggleMarkdownSource = { toggleMarkdownSource(viewer.path) },
                                    onOpenInHighlightingLab = onOpenInHighlightingLab,
                                    onVisibleLinesChange = { first, last ->
                                        viewModel.onVisibleLinesChange(viewer.path, first, last)
                                    },
                                )
                            }
                        }
                    },
            )
        }
        OpenCodeSnackbarHost(
            message = snackbar,
            onDismissed = { snackbar = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun logFilesAction(
    actionId: String,
    viewer: Boolean = false,
) {
    ProductAnalytics.logUserAction(
        screenId = if (viewer) ProductAnalytics.Screen.FILES_VIEWER else ProductAnalytics.Screen.FILES,
        actionId = actionId,
    )
}

private fun copyFilePathToClipboard(
    context: Context,
    path: String,
) {
    copyTextToClipboard(context, "File path", path)
}

private fun copyTextToClipboard(
    context: Context,
    label: String,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** The system share sheet for a staged project file, readable by the app the user picks. */
private fun shareChooser(
    file: StagedProjectFile,
    title: String,
): Intent {
    val uri = Uri.parse(file.contentUri)
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, file.filename)
            clipData = ClipData.newRawUri(file.filename, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return Intent.createChooser(send, title)
}

/** "Save to device": a new document named after the file, in a folder the user picks. */
private class CreateProjectFileDocument : ActivityResultContract<StagedProjectFile, Uri?>() {
    override fun createIntent(
        context: Context,
        input: StagedProjectFile,
    ): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type =
                FilesExportRules.saveMimeType(input.mimeType, input.filename) {
                    MimeTypeMap.getSingleton().getExtensionFromMimeType(it)
                }
            putExtra(Intent.EXTRA_TITLE, input.filename)
        }

    override fun parseResult(
        resultCode: Int,
        intent: Intent?,
    ): Uri? = intent?.takeIf { resultCode == Activity.RESULT_OK }?.data
}
