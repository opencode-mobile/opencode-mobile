package dev.opencode.mobile.ui.files

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.filesystem.ProjectEntry
import dev.opencode.mobile.domain.filesystem.ProjectFileContent
import dev.opencode.mobile.domain.filesystem.ProjectFileDownload
import dev.opencode.mobile.domain.filesystem.ProjectFileHighlightSession
import dev.opencode.mobile.domain.filesystem.ProjectFileHighlighter
import dev.opencode.mobile.domain.filesystem.ProjectFileLimits
import dev.opencode.mobile.domain.filesystem.ProjectFileLineSpans
import dev.opencode.mobile.domain.filesystem.ProjectFilesException
import dev.opencode.mobile.domain.filesystem.ProjectFilesRepository
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.markdown.CodeSpan
import dev.opencode.mobile.markdown.CodeTokenRole
import dev.opencode.mobile.ui.components.OpenCodeCodeLine
import dev.opencode.mobile.ui.text.GermanFormatsStrings
import dev.opencode.mobile.ui.text.english
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FilesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        repository: FakeFilesRepository,
        highlighter: ProjectFileHighlighter = FakeHighlighter(),
        staging: FakeExportStaging = FakeExportStaging(),
    ) = FilesViewModel(repository, highlighter, staging, dispatcher)

    // Copy contents, Share file, Save to device (#1200)

    @Test
    fun copyContents_textFile_emitsWholeSource() =
        runTest(dispatcher) {
            val viewModel = openedViewModel(FakeFilesRepository(), "README.md")

            viewModel.copyContents("README.md")

            assertEquals(FilesViewerEffect.CopyText("# Demo\n\nHello **world**."), viewModel.uiState.value.effect)
            viewModel.consumeEffect()
            assertNull(viewModel.uiState.value.effect)
        }

    @Test
    fun copyContents_cutPreviewOrPastClipboardLimit_explainsInsteadOfCopying() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val viewModel = openedViewModel(repository, "cut.log")

            viewModel.copyContents("cut.log")

            assertNull(viewModel.uiState.value.effect)
            assertEquals(
                "Too large to copy. Share or save the file instead.",
                viewModel.uiState.value.message!!
                    .english(),
            )
            viewModel.consumeMessage()

            viewModel.openFile("wide.txt")
            advanceUntilIdle()
            viewModel.copyContents("wide.txt")
            assertNull(viewModel.uiState.value.effect)
            assertEquals(
                "Too large to copy. Share or save the file instead.",
                viewModel.uiState.value.message!!
                    .english(),
            )
        }

    @Test
    fun copyContents_nonText_doesNothing() =
        runTest(dispatcher) {
            val viewModel = openedViewModel(FakeFilesRepository(), "logo.png")

            viewModel.copyContents("logo.png")

            assertNull(viewModel.uiState.value.effect)
            assertNull(viewModel.uiState.value.message)
        }

    @Test
    fun exportFile_wholeTextFile_stagesLoadedTextWithoutDownloading() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "src/main.kt", staging)

            viewModel.exportFile("src/main.kt", FilesExportTarget.Share)
            advanceUntilIdle()

            assertEquals(emptyList<String>(), repository.downloadRequests)
            val staged = staging.staged.single()
            assertEquals("main.kt", staged.filename)
            assertEquals("text/plain", staged.mimeType)
            assertArrayEquals("fun main() {\n}\n".encodeToByteArray(), staged.bytes)
            val effect = viewModel.uiState.value.effect as FilesViewerEffect.Export
            assertEquals(FilesExportTarget.Share, effect.target)
            assertEquals("main.kt", effect.file.filename)
            assertNull(viewModel.uiState.value.exportingPath)
        }

    @Test
    fun exportFile_image_stagesLoadedBytesWithItsType() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "logo.png", staging)

            viewModel.exportFile("logo.png", FilesExportTarget.Save)
            advanceUntilIdle()

            assertEquals(emptyList<String>(), repository.downloadRequests)
            assertArrayEquals(byteArrayOf(1, 2, 3), staging.staged.single().bytes)
            assertEquals("image/png", staging.staged.single().mimeType)
            assertEquals(FilesExportTarget.Save, (viewModel.uiState.value.effect as FilesViewerEffect.Export).target)
        }

    @Test
    fun exportFile_cutPreview_downloadsTheWholeFile() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "cut.log", staging)

            viewModel.exportFile("cut.log", FilesExportTarget.Share)
            assertEquals("cut.log", viewModel.uiState.value.exportingPath)
            assertEquals(
                "Downloading file…",
                viewModel.uiState.value.message!!
                    .english(),
            )
            advanceUntilIdle()

            assertEquals(listOf("cut.log"), repository.downloadRequests)
            assertEquals(
                FULL_LOG.size,
                staging.staged
                    .single()
                    .bytes.size,
            )
            assertEquals("text/plain", staging.staged.single().mimeType)
            assertNull(viewModel.uiState.value.exportingPath)
            assertTrue(viewModel.uiState.value.effect is FilesViewerEffect.Export)
        }

    @Test
    fun exportFile_binary_downloadsWithServerType() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "app.bin", staging)

            viewModel.exportFile("app.bin", FilesExportTarget.Save)
            advanceUntilIdle()

            assertEquals(listOf("app.bin"), repository.downloadRequests)
            assertEquals("application/x-thing", staging.staged.single().mimeType)
        }

    @Test
    fun exportFile_knownPastCap_refusesWithoutDownloading() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "huge.png", staging)

            viewModel.exportFile("huge.png", FilesExportTarget.Share)
            advanceUntilIdle()

            assertEquals(emptyList<String>(), repository.downloadRequests)
            assertTrue(staging.staged.isEmpty())
            assertEquals(
                "Too large to download. Files up to 25 MB can be shared or saved.",
                viewModel.uiState.value.message!!
                    .english(),
            )
        }

    @Test
    fun exportFile_serverSaysTooLargeOrUnavailable_explains() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "build.log", staging)

            viewModel.exportFile("build.log", FilesExportTarget.Share)
            advanceUntilIdle()
            assertEquals(
                "Too large to download. Files up to 25 MB can be shared or saved.",
                viewModel.uiState.value.message!!
                    .english(),
            )

            viewModel.openFile("old.bin")
            advanceUntilIdle()
            viewModel.exportFile("old.bin", FilesExportTarget.Share)
            advanceUntilIdle()
            assertEquals(
                "This server doesn't send this file's contents.",
                viewModel.uiState.value.message!!
                    .english(),
            )
            assertTrue(staging.staged.isEmpty())
            assertNull(viewModel.uiState.value.effect)
        }

    @Test
    fun exportFile_downloadFails_explainsAndClearsProgress() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val viewModel = openedViewModel(repository, "cut.log")
            repository.failingDownloads += "cut.log"

            viewModel.exportFile("cut.log", FilesExportTarget.Share)
            advanceUntilIdle()

            assertEquals(
                "Couldn't download the file.",
                viewModel.uiState.value.message!!
                    .english(),
            )
            assertNull(viewModel.uiState.value.exportingPath)
            assertNull(viewModel.uiState.value.effect)
        }

    @Test
    fun exportFile_whileLoadingOrFailed_doesNothing() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository(failingFiles = mutableSetOf("broken.kt"))
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(repository, "broken.kt", staging)

            viewModel.exportFile("broken.kt", FilesExportTarget.Share)
            advanceUntilIdle()

            assertTrue(staging.staged.isEmpty())
            assertNull(viewModel.uiState.value.effect)
            assertNull(viewModel.uiState.value.exportingPath)
        }

    @Test
    fun finishSave_writesThenReleases_orReleasesWhenCancelled() =
        runTest(dispatcher) {
            val staging = FakeExportStaging()
            val viewModel = openedViewModel(FakeFilesRepository(), "src/main.kt", staging)
            viewModel.exportFile("src/main.kt", FilesExportTarget.Save)
            advanceUntilIdle()
            val file = (viewModel.uiState.value.effect as FilesViewerEffect.Export).file
            viewModel.consumeEffect()

            viewModel.finishSave(file, "content://example/doc")
            advanceUntilIdle()
            assertEquals(listOf("content://example/doc"), staging.saved)
            assertEquals(1, staging.releases)
            assertEquals(
                "File saved",
                viewModel.uiState.value.message!!
                    .english(),
            )

            viewModel.finishSave(file, null)
            assertEquals(2, staging.releases)

            staging.failSave = true
            viewModel.finishSave(file, "content://example/other")
            advanceUntilIdle()
            assertEquals(
                "Couldn't save the file.",
                viewModel.uiState.value.message!!
                    .english(),
            )
            assertEquals(3, staging.releases)
        }

    private fun kotlinx.coroutines.test.TestScope.openedViewModel(
        repository: FakeFilesRepository,
        path: String,
        staging: FakeExportStaging = FakeExportStaging(),
    ): FilesViewModel {
        val viewModel = viewModel(repository, staging = staging)
        viewModel.bind("/repo")
        advanceUntilIdle()
        viewModel.openFile(path)
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun bind_loadsRootAndHidesDotEntriesUntilToggled() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val viewModel = viewModel(repository)

            viewModel.bind("/work/demo")
            assertEquals(FilesFolderState.Loading, viewModel.uiState.value.root)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("demo", state.projectName)
            assertEquals(listOf("src", "empty", "README.md"), state.entryNames())
            assertEquals(listOf(""), repository.listRequests)

            viewModel.toggleHidden()
            assertEquals(listOf(".github", "src", "empty", ".env", "README.md"), viewModel.uiState.value.entryNames())
        }

    @Test
    fun toggleDirectory_loadsChildrenLazilyOnceAndKeepsExpandedState() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.toggleDirectory("src")
            val loadingRow = viewModel.uiState.value.entryRow("src")
            assertTrue(loadingRow.isExpanded)
            assertTrue(loadingRow.isLoading)
            advanceUntilIdle()

            val rows = viewModel.uiState.value.treeRows
            assertEquals(listOf("src", "src/ui", "src/main.kt", "empty", "README.md"), rows.entryPaths())
            assertEquals(
                1,
                viewModel.uiState.value
                    .entryRow("src/main.kt")
                    .depth,
            )
            assertFalse(
                viewModel.uiState.value
                    .entryRow("src")
                    .isLoading,
            )

            viewModel.toggleDirectory("src/ui")
            advanceUntilIdle()
            viewModel.toggleDirectory("src")
            assertEquals(
                listOf("src", "empty", "README.md"),
                viewModel.uiState.value.treeRows
                    .entryPaths(),
            )

            viewModel.toggleDirectory("src")
            advanceUntilIdle()
            assertEquals(
                listOf("src", "src/ui", "src/ui/Button.kt", "src/main.kt", "empty", "README.md"),
                viewModel.uiState.value.treeRows
                    .entryPaths(),
            )
            assertEquals(listOf("", "src", "src/ui"), repository.listRequests)
        }

    @Test
    fun emptyFolder_showsInlineEmptyRow() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeFilesRepository())
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.toggleDirectory("empty")
            advanceUntilIdle()

            val row =
                viewModel.uiState.value.treeRows
                    .filterIsInstance<FilesTreeRow.EmptyFolder>()
                    .single()
            assertEquals("empty", row.folderPath)
            assertEquals(1, row.depth)
        }

    @Test
    fun childLoadFailure_showsInlineErrorThenRetryLoads() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository(failingFolders = mutableSetOf("src"))
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.toggleDirectory("src")
            advanceUntilIdle()
            val error =
                viewModel.uiState.value.treeRows
                    .filterIsInstance<FilesTreeRow.FolderError>()
                    .single()
            assertEquals("src", error.folderPath)
            assertEquals(UiText.verbatim("Server said no."), error.message)

            repository.failingFolders.clear()
            viewModel.retryFolder("src")
            advanceUntilIdle()
            assertTrue(
                viewModel.uiState.value.treeRows
                    .none { it is FilesTreeRow.FolderError },
            )
            assertTrue(
                "src/main.kt" in
                    viewModel.uiState.value.treeRows
                        .entryPaths(),
            )
        }

    @Test
    fun rootFailure_isFullErrorAndRetryRecovers() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository(failingFolders = mutableSetOf(""))
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()

            assertEquals(FilesFolderState.Failed(UiText.verbatim("Server said no.")), viewModel.uiState.value.root)
            assertTrue(
                viewModel.uiState.value.treeRows
                    .isEmpty(),
            )

            repository.failingFolders.clear()
            viewModel.retryFolder(FilesViewModel.ROOT)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.root is FilesFolderState.Loaded)
            assertEquals(listOf("src", "empty", "README.md"), viewModel.uiState.value.entryNames())
        }

    @Test
    fun setQuery_debouncesFindAndClearingReturnsToTree() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()
            viewModel.toggleDirectory("src")
            advanceUntilIdle()
            val treeBefore = viewModel.uiState.value.treeRows

            viewModel.setQuery("ma")
            assertEquals(FilesFindState.Loading, viewModel.uiState.value.find)
            advanceTimeBy(200)
            viewModel.setQuery("main")
            advanceTimeBy(200)
            runCurrent()
            assertTrue(repository.findRequests.isEmpty())
            advanceTimeBy(60)
            runCurrent()

            assertEquals(listOf("main"), repository.findRequests)
            val results = viewModel.uiState.value.find as FilesFindState.Results
            assertEquals(listOf("src/main.kt"), results.entries.map { it.relativePath })
            assertTrue(viewModel.uiState.value.isFinding)

            viewModel.setQuery("")
            advanceUntilIdle()
            assertEquals(FilesFindState.Idle, viewModel.uiState.value.find)
            assertFalse(viewModel.uiState.value.isFinding)
            assertEquals(treeBefore, viewModel.uiState.value.treeRows)
        }

    @Test
    fun find_withoutMatches_isEmptyResults() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeFilesRepository())
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.setQuery("zzz")
            advanceUntilIdle()

            assertEquals(FilesFindState.Results(emptyList()), viewModel.uiState.value.find)
        }

    @Test
    fun tabs_openSelectAndCloseActivateLastRemaining() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository()
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("README.md")
            viewModel.openFile("src/main.kt")
            viewModel.openFile("notes.txt")
            advanceUntilIdle()
            assertEquals(listOf("README.md", "src/main.kt", "notes.txt"), viewModel.uiState.value.tabs)
            assertEquals("notes.txt", viewModel.uiState.value.activePath)

            viewModel.selectTab("README.md")
            advanceUntilIdle()
            assertEquals("README.md", viewModel.uiState.value.activePath)
            assertEquals(3, repository.readRequests.size)

            viewModel.closeTab("README.md")
            assertEquals(listOf("src/main.kt", "notes.txt"), viewModel.uiState.value.tabs)
            assertEquals("notes.txt", viewModel.uiState.value.activePath)
            assertNull(viewModel.uiState.value.viewers["README.md"])

            viewModel.closeTab("src/main.kt")
            assertEquals("notes.txt", viewModel.uiState.value.activePath)
            viewModel.closeTab("notes.txt")
            assertTrue(
                viewModel.uiState.value.tabs
                    .isEmpty(),
            )
            assertNull(viewModel.uiState.value.activePath)
        }

    @Test
    fun openText_publishesHighlightedLinesAndMeta() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeFilesRepository())
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("src/main.kt")
            assertEquals(
                FilesViewerContent.Loading,
                viewModel.uiState.value.activeViewer
                    ?.content,
            )
            advanceUntilIdle()

            val text =
                viewModel.uiState.value.activeViewer
                    ?.content as FilesViewerContent.Text
            assertEquals(listOf("fun main() {", "}"), text.lines.map { it.text })
            assertEquals(listOf(CodeSpan(0, 3, CodeTokenRole.Keyword)), text.lines.first().spans)
            assertEquals("Kotlin · 2 lines", text.metaLabel.english())
            assertFalse(text.isTruncated)
            assertNull(text.markdown)
        }

    @Test
    fun openMarkdown_defaultsToPreviewAndTogglesSource() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeFilesRepository())
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("README.md")
            advanceUntilIdle()
            assertTrue(
                viewModel.uiState.value.activeViewer!!
                    .showsMarkdownPreview,
            )

            viewModel.toggleMarkdownSource("README.md")
            assertFalse(
                viewModel.uiState.value.activeViewer!!
                    .showsMarkdownPreview,
            )
            assertTrue(
                viewModel.uiState.value.activeViewer!!
                    .showsMarkdownSource,
            )
        }

    @Test
    fun openFile_mapsBinaryImageAndEmptyStates() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeFilesRepository())
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("app.bin")
            viewModel.openFile("logo.png")
            viewModel.openFile("empty.txt")
            advanceUntilIdle()

            val viewers = viewModel.uiState.value.viewers
            assertEquals(FilesViewerContent.Binary("application/octet-stream"), viewers.getValue("app.bin").content)
            assertTrue(viewers.getValue("logo.png").content is FilesViewerContent.Image)
            assertEquals(FilesViewerContent.Empty, viewers.getValue("empty.txt").content)
        }

    @Test
    fun openFile_mapsTooLargeWithAndWithoutSize() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeFilesRepository())
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("build.log")
            viewModel.openFile("huge.png")
            advanceUntilIdle()

            val viewers = viewModel.uiState.value.viewers
            val log = viewers.getValue("build.log").content as FilesViewerContent.TooLarge
            assertEquals(FilesViewerContent.TooLarge(byteCount = null), log)
            assertEquals("Too large to preview", log.title.english())
            assertEquals("This file is bigger than the app previews.", log.message.english())
            val image = viewers.getValue("huge.png").content as FilesViewerContent.TooLarge
            assertEquals("This file is bigger than the app previews.\n40 MB", image.message.english())
        }

    @Test
    fun formatFileSize_usesDecimalUnits() {
        assertEquals("1 byte", formatFileSize(1).english())
        assertEquals("999 bytes", formatFileSize(999).english())
        assertEquals("1.5 KB", formatFileSize(1_500).english())
        assertEquals("10 MB", formatFileSize(10_485_760).english())
        assertEquals("1 MB", formatFileSize(999_600).english())
        assertEquals("2.1 GB", formatFileSize(2_100_000_000).english())
        assertEquals("1,5 KB", formatFileSize(1_500).resolve(GermanFormatsStrings))
        assertEquals("2,1 GB", formatFileSize(2_100_000_000).resolve(GermanFormatsStrings))
    }

    @Test
    fun metaLabel_keepsTheLanguageVerbatimAndPluralizesLines() {
        val oneLine =
            FilesViewerContent.Text(
                lines = listOf(OpenCodeCodeLine("x")),
                source = "x",
                languageName = "Kotlin",
                isTruncated = false,
            )

        assertEquals(
            UiText.resource(
                R.string.file_viewer_meta,
                UiText.verbatim("Kotlin"),
                UiText.plural(R.plurals.file_viewer_line_count, 1),
            ),
            oneLine.metaLabel,
        )
        assertEquals("Kotlin · 1 line", oneLine.metaLabel.english())
    }

    @Test
    fun failureWithoutServerDetail_asksToCheckTheConnection() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository(failingFiles = mutableSetOf("notes.txt"), failureDetail = null)
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("notes.txt")
            advanceUntilIdle()

            val failed =
                viewModel.uiState.value.activeViewer
                    ?.content as FilesViewerContent.Failed
            assertEquals(UiText.resource(R.string.files_error_check_server_connection), failed.message)
            assertEquals("Check the connection to the server and try again.", failed.message.english())
        }

    @Test
    fun fileFailure_showsErrorAndRetryReloads() =
        runTest(dispatcher) {
            val repository = FakeFilesRepository(failingFiles = mutableSetOf("notes.txt"))
            val viewModel = viewModel(repository)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("notes.txt")
            advanceUntilIdle()
            assertEquals(
                FilesViewerContent.Failed(UiText.verbatim("Server said no.")),
                viewModel.uiState.value.activeViewer
                    ?.content,
            )

            repository.failingFiles.clear()
            viewModel.retryFile("notes.txt")
            advanceUntilIdle()
            assertTrue(
                viewModel.uiState.value.activeViewer
                    ?.content is FilesViewerContent.Text,
            )
        }

    @Test
    fun toggleWrap_flipsSharedSetting() {
        val viewModel = viewModel(FakeFilesRepository())
        assertFalse(viewModel.uiState.value.wrapLines)
        viewModel.toggleWrap()
        assertTrue(viewModel.uiState.value.wrapLines)
    }

    @Test
    fun progressiveSession_colorsTheVisibleLinesFirstThenFillsTheRestInChunks() =
        runTest(dispatcher) {
            val highlighter = SessionHighlighter()
            val viewModel = viewModel(FakeFilesRepository(), highlighter)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("long.kt")
            advanceUntilIdle()

            val first = FilesViewModel.INITIAL_VISIBLE_LINES + FilesViewModel.VISIBLE_MARGIN_LINES
            assertEquals(
                listOf(0 until first, first until first + 2_000, first + 2_000 until first + 4_000, first + 4_000 until 5_000),
                highlighter.calls,
            )
            val lines = viewModel.activeText().lines
            assertEquals(5_000, lines.size)
            assertTrue(lines.all { it.spans == listOf(CodeSpan(0, 3, CodeTokenRole.Keyword)) })
            assertEquals("fun f5000() {}", lines.last().text)
        }

    @Test
    fun progressiveSession_scrollingFarDownColorsTheNewRangeBeforeTheNextChunk() =
        runTest(dispatcher) {
            val highlighter = SessionHighlighter()
            val viewModel = viewModel(FakeFilesRepository(), highlighter)
            var coloredWhileFilling: Pair<Boolean, Boolean>? = null
            highlighter.onCall = { call ->
                // During the first background chunk the user jumps near the end.
                if (call == 2) viewModel.onVisibleLinesChange("long.kt", 4_500, 4_540)
                if (call == 5) {
                    val lines = viewModel.activeText().lines
                    coloredWhileFilling = lines[4_500].spans.isNotEmpty() to lines[3_000].spans.isNotEmpty()
                }
            }
            // The first call for the far range only computes line states, as a deadline would stop it.
            highlighter.stallFrom = 4_000
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("long.kt")
            advanceUntilIdle()

            assertEquals(0 until 100, highlighter.calls[0])
            assertEquals(100 until 2_100, highlighter.calls[1])
            assertEquals(4_480 until 4_561, highlighter.calls[2])
            assertEquals(4_480 until 4_561, highlighter.calls[3])
            assertEquals(2_100 until 4_100, highlighter.calls[4])
            assertEquals(true to false, coloredWhileFilling)
            val lines = viewModel.activeText().lines
            assertTrue(lines.all { it.spans.isNotEmpty() })
        }

    @Test
    fun progressiveSession_aFileLongerThanTheColorLimitKeepsColorsOnlyAroundTheVisibleLines() =
        runTest(dispatcher) {
            val highlighter = SessionHighlighter()
            val viewModel = viewModel(FakeFilesRepository(), highlighter)
            viewModel.bind("/repo")
            advanceUntilIdle()

            viewModel.openFile("huge.kt")
            advanceUntilIdle()
            var lines = viewModel.activeText().lines
            assertEquals(25_000, lines.size)
            assertEquals(FilesViewModel.MAX_COLORED_LINES, lines.count { it.spans.isNotEmpty() })
            assertTrue(lines[0].spans.isNotEmpty())
            assertTrue(lines[24_999].spans.isEmpty())

            viewModel.onVisibleLinesChange("huge.kt", 24_000, 24_040)
            advanceUntilIdle()
            lines = viewModel.activeText().lines
            assertTrue(lines[24_999].spans.isNotEmpty())
            assertTrue(lines[0].spans.isEmpty())
            assertEquals("fun f1() {}", lines[0].text)
            assertEquals(FilesViewModel.MAX_COLORED_LINES, lines.count { it.spans.isNotEmpty() })
        }

    private fun FilesViewModel.activeText(): FilesViewerContent.Text {
        val viewer = requireNotNull(uiState.value.activeViewer)
        return viewer.content as FilesViewerContent.Text
    }

    private fun FilesUiState.entryNames(): List<String> = treeRows.filterIsInstance<FilesTreeRow.Entry>().map { it.entry.name }

    private fun List<FilesTreeRow>.entryPaths(): List<String> = filterIsInstance<FilesTreeRow.Entry>().map { it.entry.relativePath }

    private fun FilesUiState.entryRow(path: String): FilesTreeRow.Entry =
        treeRows.filterIsInstance<FilesTreeRow.Entry>().first { it.entry.relativePath == path }
}

private class FakeFilesRepository(
    val failingFolders: MutableSet<String> = mutableSetOf(),
    val failingFiles: MutableSet<String> = mutableSetOf(),
    /** Null fails file reads with a non-server error, which has no detail to show. */
    val failureDetail: String? = "Server said no.",
) : ProjectFilesRepository {
    val listRequests = mutableListOf<String>()
    val findRequests = mutableListOf<String>()
    val readRequests = mutableListOf<String>()
    val downloadRequests = mutableListOf<String>()
    val failingDownloads = mutableSetOf<String>()

    private val tree =
        mapOf(
            "" to
                listOf(
                    dir(".github"),
                    dir("src"),
                    dir("empty"),
                    file(".env"),
                    file("README.md"),
                ),
            "src" to listOf(dir("src/ui"), file("src/main.kt")),
            "src/ui" to listOf(file("src/ui/Button.kt")),
            "empty" to emptyList(),
        )

    override suspend fun listEntries(
        worktree: String,
        relativeDirectory: String,
    ): List<ProjectEntry> {
        listRequests += relativeDirectory
        if (relativeDirectory in failingFolders) throw ProjectFilesException("Couldn't load folder", "Server said no.")
        return tree[relativeDirectory].orEmpty()
    }

    override suspend fun findFiles(
        worktree: String,
        query: String,
        limit: Int,
    ): List<ProjectEntry> {
        findRequests += query
        return tree.values.flatten().filter { !it.isDirectory && it.name.contains(query, ignoreCase = true) }
    }

    override suspend fun readFile(
        worktree: String,
        relativePath: String,
    ): ProjectFileContent {
        readRequests += relativePath
        if (relativePath in failingFiles) {
            throw failureDetail?.let { ProjectFilesException("Couldn't open file", it) } ?: IllegalStateException("offline")
        }
        return when (relativePath) {
            "src/main.kt" -> ProjectFileContent.Text("fun main() {\n}\n")
            "long.kt" -> ProjectFileContent.Text((1..5_000).joinToString("\n", postfix = "\n") { "fun f$it() {}" })
            "huge.kt" -> ProjectFileContent.Text((1..25_000).joinToString("\n", postfix = "\n") { "fun f$it() {}" })
            "README.md" -> ProjectFileContent.Text("# Demo\n\nHello **world**.")
            "app.bin" -> ProjectFileContent.Binary(mimeType = "application/octet-stream", byteCount = 10)
            "logo.png" -> ProjectFileContent.Image(byteArrayOf(1, 2, 3), "image/png")
            "empty.txt" -> ProjectFileContent.Empty
            "build.log" -> ProjectFileContent.TooLarge(byteCount = null)
            "huge.png" -> ProjectFileContent.TooLarge(byteCount = 40_000_000)
            "cut.log" -> ProjectFileContent.Text("line 1\nline 2", isTruncated = true, totalBytes = FULL_LOG.size.toLong())
            "wide.txt" -> ProjectFileContent.Text("x".repeat(ProjectFileLimits.COPY_BYTES + 1))
            "old.bin" -> ProjectFileContent.Binary(mimeType = null)
            else -> ProjectFileContent.Text("plain notes")
        }
    }

    override suspend fun downloadFile(
        worktree: String,
        relativePath: String,
    ): ProjectFileDownload {
        downloadRequests += relativePath
        if (relativePath in failingDownloads) throw ProjectFilesException("Couldn't download file", "Server said no.")
        return when (relativePath) {
            "cut.log" -> ProjectFileDownload.File(FULL_LOG, "text/plain")
            "app.bin" -> ProjectFileDownload.File(ByteArray(10), "application/x-thing")
            "build.log" -> ProjectFileDownload.TooLarge(byteCount = null)
            "old.bin" -> ProjectFileDownload.Unavailable
            else -> ProjectFileDownload.File("plain notes".encodeToByteArray(), null)
        }
    }

    private fun dir(path: String) = ProjectEntry(path.substringAfterLast('/'), path, isDirectory = true)

    private fun file(path: String) = ProjectEntry(path.substringAfterLast('/'), path, isDirectory = false)
}

/** A session that marks the first three characters of a source starting with `fun`. */
private class FakeHighlighter : ProjectFileHighlighter {
    override fun openSession(
        path: String,
        grammar: String,
        source: String,
    ): ProjectFileHighlightSession =
        object : ProjectFileHighlightSession {
            override fun highlight(
                startLine: Int,
                endLine: Int,
                deadlineMillis: Double,
            ): ProjectFileLineSpans {
                val marked = startLine == 0 && source.startsWith("fun")
                return ProjectFileLineSpans(startLine, endLine, if (marked) listOf(CodeSpan(0, 3, CodeTokenRole.Keyword)) else emptyList())
            }
        }
}

/** A progressive session that marks the first three characters of every line it reaches. */
private class SessionHighlighter : ProjectFileHighlighter {
    val calls = mutableListOf<IntRange>()
    var onCall: (Int) -> Unit = {}

    /** The first call starting at or after this line reaches none, like a state-only pass cut by its deadline. */
    var stallFrom = Int.MAX_VALUE

    override fun openSession(
        path: String,
        grammar: String,
        source: String,
    ): ProjectFileHighlightSession {
        val starts = listOf(0) + source.indices.filter { source[it] == '\n' }.map { it + 1 }
        return object : ProjectFileHighlightSession {
            override fun highlight(
                startLine: Int,
                endLine: Int,
                deadlineMillis: Double,
            ): ProjectFileLineSpans {
                calls += startLine until endLine
                onCall(calls.size)
                if (startLine >= stallFrom) {
                    stallFrom = Int.MAX_VALUE
                    return ProjectFileLineSpans(startLine, startLine, emptyList())
                }
                val spans = (startLine until endLine).map { CodeSpan(starts[it], starts[it] + 3, CodeTokenRole.Keyword) }
                return ProjectFileLineSpans(startLine, endLine, spans)
            }
        }
    }
}

private val FULL_LOG = ByteArray(2_000_000) { 'a'.code.toByte() }

private class FakeExportStaging : ProjectFileExportStaging {
    class Staged(
        val bytes: ByteArray,
        val filename: String,
        val mimeType: String,
    )

    val staged = mutableListOf<Staged>()
    val saved = mutableListOf<String>()
    var releases = 0
    var failSave = false

    override suspend fun stage(
        bytes: ByteArray,
        filename: String,
        mimeType: String,
    ): StagedProjectFile {
        staged += Staged(bytes, filename, mimeType)
        return StagedProjectFile(filename, mimeType, "content://example/shared-files/$filename")
    }

    override suspend fun save(
        file: StagedProjectFile,
        destinationUri: String,
    ) {
        if (failSave) throw java.io.IOException("disk full")
        saved += destinationUri
    }

    override fun release() {
        releases++
    }
}
