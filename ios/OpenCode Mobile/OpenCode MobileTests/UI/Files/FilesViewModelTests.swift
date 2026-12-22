import Foundation
import Observation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct FilesViewModelTests {
    @Test func startLoadsRootSortedWithHiddenFiltered() async {
        let repository = FakeProjectFilesRepository()
        repository.listings[""] = [
            entry("README.md"), entry(".git", dir: true), entry("src", dir: true), entry(".env"),
        ]
        let viewModel = makeViewModel(repository)

        viewModel.start()
        viewModel.start()
        await waitUntil { viewModel.state.rootPhase == .loaded }

        #expect(names(viewModel) == ["src", "README.md"])
        #expect(viewModel.state.projectName == "repo")
        #expect(repository.listCalls == [""])
    }

    @Test func toggleHiddenShowsDotEntries() async {
        let repository = FakeProjectFilesRepository()
        repository.listings[""] = [entry("README.md"), entry(".github", dir: true)]
        let viewModel = makeViewModel(repository)
        viewModel.start()
        await waitUntil { viewModel.state.rootPhase == .loaded }

        viewModel.toggleHidden()

        #expect(names(viewModel) == [".github", "README.md"])
        viewModel.toggleHidden()
        #expect(names(viewModel) == ["README.md"])
    }

    @Test func expandLoadsChildrenLazilyOnceAndKeepsNestedState() async {
        let repository = FakeProjectFilesRepository()
        repository.listings[""] = [entry("src", dir: true)]
        repository.listings["src"] = [entry("src/ui", dir: true), entry("src/a.swift")]
        repository.listings["src/ui"] = [entry("src/ui/View.swift")]
        let viewModel = makeViewModel(repository)
        viewModel.start()
        await waitUntil { viewModel.state.rootPhase == .loaded }

        repository.listGate = FilesAsyncGate()
        viewModel.toggleDirectory("src")
        #expect(viewModel.state.treeRows.first == .entry(entry("src", dir: true), depth: 0, isExpanded: true, isLoading: true))
        repository.listGate?.open()
        await waitUntil { names(viewModel).count == 3 }
        repository.listGate = nil
        #expect(names(viewModel) == ["src", "ui", "a.swift"])

        viewModel.toggleDirectory("src/ui")
        await waitUntil { names(viewModel).count == 4 }
        #expect(depths(viewModel) == [0, 1, 2, 1])

        viewModel.toggleDirectory("src")
        #expect(names(viewModel) == ["src"])
        viewModel.toggleDirectory("src")
        #expect(names(viewModel) == ["src", "ui", "View.swift", "a.swift"])
        #expect(repository.listCalls == ["", "src", "src/ui"])
    }

    @Test func emptyFolderAndChildFailureRows() async {
        let repository = FakeProjectFilesRepository()
        repository.listings[""] = [entry("empty", dir: true), entry("broken", dir: true)]
        repository.listings["empty"] = []
        repository.failingDirectories = ["broken"]
        let viewModel = makeViewModel(repository)
        viewModel.start()
        await waitUntil { viewModel.state.rootPhase == .loaded }

        viewModel.toggleDirectory("empty")
        viewModel.toggleDirectory("broken")
        await waitUntil { viewModel.state.treeRows.count == 4 }

        #expect(viewModel.state.treeRows.contains(.folderError(parentPath: "broken", depth: 1)))
        #expect(viewModel.state.treeRows.contains(.emptyFolder(parentPath: "empty", depth: 1)))

        repository.failingDirectories = []
        repository.listings["broken"] = [entry("broken/a.txt")]
        viewModel.retryFolder("broken")
        await waitUntil { names(viewModel).contains("a.txt") }
        #expect(!viewModel.state.treeRows.contains(.folderError(parentPath: "broken", depth: 1)))
    }

    @Test func rootFailureThenRetry() async {
        let repository = FakeProjectFilesRepository()
        repository.failingDirectories = [""]
        let viewModel = makeViewModel(repository)
        viewModel.start()
        await waitUntil { viewModel.state.rootPhase == .failed }

        repository.failingDirectories = []
        repository.listings[""] = [entry("a.txt")]
        viewModel.retryRoot()
        await waitUntil { viewModel.state.rootPhase == .loaded }
        #expect(names(viewModel) == ["a.txt"])
    }

    @Test func findDebouncesAndClearingRestoresTree() async {
        let repository = FakeProjectFilesRepository()
        repository.listings[""] = [entry("src", dir: true)]
        repository.listings["src"] = [entry("src/a.swift")]
        repository.findResults = [entry("src/a.swift")]
        let viewModel = makeViewModel(repository)
        viewModel.start()
        await waitUntil { viewModel.state.rootPhase == .loaded }
        viewModel.toggleDirectory("src")
        await waitUntil { names(viewModel).count == 2 }

        viewModel.setQuery("a")
        viewModel.setQuery("ab")
        #expect(viewModel.state.isFinding)
        #expect(viewModel.state.find == .searching)
        await waitUntil { viewModel.state.find == .results([entry("src/a.swift")]) }
        #expect(repository.findQueries == ["ab"])
        #expect(repository.findLimits == [50])

        viewModel.setQuery("")
        #expect(viewModel.state.find == .idle)
        #expect(!viewModel.state.isFinding)
        #expect(names(viewModel) == ["src", "a.swift"])
    }

    @Test func findWithNoResults() async {
        let repository = FakeProjectFilesRepository()
        repository.findResults = []
        let viewModel = makeViewModel(repository)
        viewModel.setQuery("zzz")
        await waitUntil { viewModel.state.find == .results([]) }
        #expect(viewModel.state.query == "zzz")
    }

    @Test func tabsOpenSelectAndClose() async {
        let repository = FakeProjectFilesRepository()
        let viewModel = makeViewModel(repository)

        viewModel.openFile("a.txt")
        viewModel.openFile("src/b.txt")
        viewModel.openFile("c.txt")
        #expect(viewModel.state.tabs.map(\.relativePath) == ["a.txt", "src/b.txt", "c.txt"])
        #expect(viewModel.state.tabs.map(\.name) == ["a.txt", "b.txt", "c.txt"])
        #expect(viewModel.state.activePath == "c.txt")

        viewModel.openFile("a.txt")
        #expect(viewModel.state.tabs.count == 3)
        #expect(viewModel.state.activePath == "a.txt")

        viewModel.selectTab("src/b.txt")
        #expect(viewModel.state.activePath == "src/b.txt")

        viewModel.closeTab("a.txt")
        #expect(viewModel.state.activePath == "src/b.txt")
        viewModel.closeTab("src/b.txt")
        #expect(viewModel.state.activePath == "c.txt")
        viewModel.closeTab("c.txt")
        #expect(viewModel.state.activePath == nil)
        #expect(viewModel.state.tabs.isEmpty)
        #expect(viewModel.state.viewers.isEmpty)
    }

    @Test func openFileCachesContentForInstantTabSwitch() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["a.swift"] = .text("let a = 1\n", isTruncated: false, totalBytes: 10)
        repository.contents["b.txt"] = .text("b", isTruncated: false, totalBytes: 1)
        let viewModel = makeViewModel(repository)

        viewModel.openFile("a.swift")
        await waitUntil { viewModel.state.viewers["a.swift"]?.textDocument != nil }
        viewModel.openFile("b.txt")
        await waitUntil { viewModel.state.viewers["b.txt"]?.textDocument != nil }
        viewModel.selectTab("a.swift")
        viewModel.openFile("a.swift")

        #expect(repository.readCalls == ["a.swift", "b.txt"])
        let document = viewModel.state.activeViewer?.textDocument
        #expect(document?.lines == ["let a = 1"])
        #expect(document?.metaText == "Swift · 1 line")
    }

    @Test func viewerBodiesForBinaryImageEmptyAndMarkdown() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["a.bin"] = .binary(mimeType: "application/zip", byteCount: 4)
        repository.contents["a.png"] = .image(Data([1, 2]), mimeType: "image/png")
        repository.contents["empty.txt"] = .empty
        repository.contents["README.md"] = .text("# Title\n\nBody", isTruncated: false, totalBytes: 13)
        let viewModel = makeViewModel(repository)

        for path in ["a.bin", "a.png", "empty.txt", "README.md"] {
            viewModel.openFile(path)
        }
        await waitUntil { viewModel.state.viewers["README.md"]?.markdownPreview != nil }
        await waitUntil { viewModel.state.viewers.values.allSatisfy { $0.body != .loading } }

        #expect(viewModel.state.viewers["a.bin"]?.body == .binary(mimeType: "application/zip"))
        #expect(viewModel.state.viewers["a.png"]?.body == .image(Data([1, 2]), mimeType: "image/png"))
        #expect(viewModel.state.viewers["empty.txt"]?.body == .empty)
        let markdown = viewModel.state.viewers["README.md"]
        #expect(markdown?.isMarkdown == true)
        #expect(markdown?.showsMarkdownPreview == true)

        viewModel.toggleMarkdownSource("README.md")
        #expect(viewModel.state.viewers["README.md"]?.showsMarkdownPreview == false)
        #expect(viewModel.state.viewers["README.md"]?.showsMarkdownSource == true)
    }

    @Test func tooLargeContentShowsTooLargeBody() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["huge.json"] = .tooLarge(byteCount: nil)
        repository.contents["photo.jpg"] = .tooLarge(byteCount: 40_000_000)
        let viewModel = makeViewModel(repository)

        viewModel.openFile("huge.json")
        viewModel.openFile("photo.jpg")
        await waitUntil { viewModel.state.viewers.values.allSatisfy { $0.body != .loading } }

        #expect(viewModel.state.viewers["huge.json"]?.body == .tooLarge(byteCount: nil))
        #expect(viewModel.state.viewers["photo.jpg"]?.body == .tooLarge(byteCount: 40_000_000))
    }

    @Test func fileErrorThenRetry() async {
        let repository = FakeProjectFilesRepository()
        repository.failingFiles = ["a.txt"]
        let viewModel = makeViewModel(repository)

        viewModel.openFile("a.txt")
        await waitUntil { viewModel.state.viewers["a.txt"]?.body == .failed }

        repository.failingFiles = []
        repository.contents["a.txt"] = .text("ok", isTruncated: false, totalBytes: 2)
        viewModel.retryFile("a.txt")
        await waitUntil { viewModel.state.viewers["a.txt"]?.textDocument != nil }
        #expect(viewModel.state.viewers["a.txt"]?.textDocument?.lines == ["ok"])
    }

    @Test func truncatedTextKeepsFlag() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["big.log"] = .text("a\nb", isTruncated: true, totalBytes: 5_000_000)
        let viewModel = makeViewModel(repository)
        viewModel.openFile("big.log")
        await waitUntil { viewModel.state.viewers["big.log"]?.textDocument != nil }
        #expect(viewModel.state.viewers["big.log"]?.textDocument?.isTruncated == true)
    }

    @Test func wrapToggleAndCopyPath() async {
        var copied: [String] = []
        let viewModel = FilesViewModel(
            worktree: "/repo",
            repository: FakeProjectFilesRepository(),
            findDebounce: .milliseconds(10),
            copyToPasteboard: { copied.append($0) }
        )
        #expect(!viewModel.state.wrapLines)
        viewModel.toggleWrap()
        #expect(viewModel.state.wrapLines)

        viewModel.copyPath("src/a.swift")
        #expect(copied == ["src/a.swift"])
        #expect(viewModel.state.snackbar?.text == "Path copied")
        viewModel.consumeSnackbar()
        #expect(viewModel.state.snackbar == nil)
    }

    @Test func plainTextShowsFirstThenHighlightCoreColorsIt() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["a.swift"] = .text("let a = 1\nlet b = 2", isTruncated: false, totalBytes: 19)
        let viewModel = makeViewModel(repository)
        viewModel.openFile("a.swift")
        await waitUntil { viewModel.state.viewers["a.swift"]?.textDocument != nil }
        await waitUntil { viewModel.highlightCorePass("a.swift")?.isFinished == true }

        #expect(viewModel.state.viewers["a.swift"]?.lineSpans == referenceLineSpans("let a = 1\nlet b = 2", language: "swift"))
        #expect(viewModel.state.viewers["a.swift"]?.lineSpans[0]?.first == NativeCodeSpan(start: 0, end: 3, role: .keyword))
        #expect(viewModel.state.viewers["a.swift"]?.lineSpans[1]?.first == NativeCodeSpan(start: 0, end: 3, role: .keyword))
    }

    @Test func blockCommentAcrossChunksStaysCommentThroughout() async {
        var lines = (0..<195).map { "let v\($0) = \($0)" }
        lines.append("/* starts at line 195")
        lines += (196..<210).map { "   still a comment \($0)" }
        lines.append("   ends at line 210 */")
        lines += (211..<230).map { "let w\($0) = \($0)" }
        let text = lines.joined(separator: "\n")
        let repository = FakeProjectFilesRepository()
        repository.contents["big.swift"] = .text(text, isTruncated: false, totalBytes: text.utf8.count)
        // Chunks of 100 lines put a chunk boundary inside the comment.
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: false, chunkLines: 100)

        viewModel.openFile("big.swift")
        await waitUntil { viewModel.highlightCorePass("big.swift")?.isFinished == true }

        let spans = viewModel.state.viewers["big.swift"]?.lineSpans ?? [:]
        #expect(spans == referenceLineSpans(text, language: "swift"))
        for line in 195...210 {
            #expect(spans[line] == [NativeCodeSpan(start: 0, end: lines[line].utf16.count, role: .comment)], "line \(line)")
        }
        #expect(spans[211]?.first == NativeCodeSpan(start: 0, end: 3, role: .keyword))
    }

    @Test func closingTheTabCancelsThePass() async {
        let repository = FakeProjectFilesRepository()
        let source = Self.longTypeScript
        repository.contents["big.ts"] = .text(source, isTruncated: false, totalBytes: source.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: true)
        viewModel.openFile("big.ts")
        await waitUntil { viewModel.state.viewers["big.ts"]?.lineSpans.count == 40 }
        let pass = viewModel.highlightCorePass("big.ts")

        viewModel.closeTab("big.ts")
        pass?.holdsBackgroundFill = false
        try? await Task.sleep(for: .milliseconds(50))

        #expect(viewModel.state.viewers["big.ts"] == nil)
        #expect(viewModel.highlightCorePass("big.ts") == nil)
        #expect(pass?.isFinished == false)
    }

    @Test func megabyteFileStaysResponsiveWhileHighlighting() async {
        let line = String(repeating: "x", count: 99)
        let text = Array(repeating: "let a = \(line)", count: 9_500).joined(separator: "\n") // ~1 MiB
        let repository = FakeProjectFilesRepository()
        repository.contents["big.swift"] = .text(text, isTruncated: false, totalBytes: text.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: true)

        viewModel.openFile("big.swift")
        await waitUntil { viewModel.state.viewers["big.swift"]?.textDocument != nil }
        // The main actor keeps serving the screen while the pass is pending.
        viewModel.toggleWrap()
        #expect(viewModel.state.wrapLines)
        #expect(viewModel.state.viewers["big.swift"]?.textDocument?.lines.count == 9_500)

        viewModel.highlightCorePass("big.swift")?.holdsBackgroundFill = false
        await waitUntil { viewModel.highlightCorePass("big.swift")?.isFinished == true }
        #expect(viewModel.state.viewers["big.swift"]?.lineSpans.count == 9_500)
        #expect(viewModel.state.viewers["big.swift"]?.lineSpans[9_499]?.first == NativeCodeSpan(start: 0, end: 3, role: .keyword))
    }

    @Test func plainTextStaysPlainWithoutAPass() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["LICENSE"] = .text("MIT", isTruncated: false, totalBytes: 3)
        let viewModel = makeViewModel(repository)
        viewModel.openFile("LICENSE")
        await waitUntil { viewModel.state.viewers["LICENSE"]?.textDocument != nil }

        try? await Task.sleep(for: .milliseconds(20))
        #expect(viewModel.highlightCorePass("LICENSE") == nil)
        #expect(viewModel.state.viewers["LICENSE"]?.lineSpans.isEmpty == true)
    }

    // MARK: Copy contents, Share, Save (#1200)

    @Test func copyContentsCopiesTheWholeTextFile() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["README.md"] = .text("# Demo\n\nHello", isTruncated: false, totalBytes: 14)
        var copied: [String] = []
        let viewModel = makeViewModel(repository, copyToPasteboard: { copied.append($0) })
        await open(viewModel, "README.md")

        viewModel.copyContents("README.md")

        #expect(copied == ["# Demo\n\nHello"])
        #expect(viewModel.state.snackbar?.text == "Contents copied")
    }

    @Test func copyContentsRefusesCutOrOversizedText() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["cut.log"] = .text("a\nb", isTruncated: true, totalBytes: 5_000_000)
        repository.contents["wide.txt"] = .text(
            String(repeating: "x", count: ProjectFileLimits.maxCopyBytes + 1),
            isTruncated: false,
            totalBytes: nil
        )
        var copied: [String] = []
        let viewModel = makeViewModel(repository, copyToPasteboard: { copied.append($0) })
        await open(viewModel, "cut.log")
        await open(viewModel, "wide.txt")

        viewModel.copyContents("cut.log")
        #expect(viewModel.state.snackbar?.text == "Too large to copy. Share or save the file instead.")
        viewModel.consumeSnackbar()
        viewModel.copyContents("wide.txt")
        #expect(viewModel.state.snackbar?.text == "Too large to copy. Share or save the file instead.")
        #expect(copied.isEmpty)
    }

    @Test func exportWholeTextStagesLoadedTextWithoutDownloading() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["src/a.swift"] = .text("let x = 1\n", isTruncated: false, totalBytes: 10)
        let staging = FakeFileExportStaging()
        let viewModel = makeViewModel(repository, staging: staging)
        await open(viewModel, "src/a.swift")

        viewModel.exportFile("src/a.swift", target: .share)
        await waitUntil { viewModel.state.export != nil }

        #expect(repository.downloadCalls.isEmpty)
        #expect(staging.staged.map(\.filename) == ["a.swift"])
        #expect(staging.staged.first?.data == Data("let x = 1\n".utf8))
        #expect(viewModel.state.export?.target == .share)
        #expect(viewModel.state.exportingPath == nil)
    }

    @Test func exportImageStagesLoadedBytes() async {
        let repository = FakeProjectFilesRepository()
        let png = Data([0x89, 0x50, 0x4E, 0x47])
        repository.contents["logo.png"] = .image(png, mimeType: "image/png")
        let staging = FakeFileExportStaging()
        let viewModel = makeViewModel(repository, staging: staging)
        await open(viewModel, "logo.png")

        viewModel.exportFile("logo.png", target: .save)
        await waitUntil { viewModel.state.export != nil }

        #expect(repository.downloadCalls.isEmpty)
        #expect(staging.staged.first?.data == png)
        #expect(viewModel.state.export?.target == .save)
    }

    @Test func exportCutPreviewAndBinaryDownloadTheWholeFile() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["cut.log"] = .text("a\nb", isTruncated: true, totalBytes: 2_000_000)
        repository.contents["app.bin"] = .binary(mimeType: "application/x-thing", byteCount: 10)
        let full = Data(repeating: 0x61, count: 2_000_000)
        repository.downloads["cut.log"] = .file(full, mimeType: "text/plain")
        repository.downloads["app.bin"] = .file(Data(count: 10), mimeType: "application/x-thing")
        let staging = FakeFileExportStaging()
        let viewModel = makeViewModel(repository, staging: staging)
        await open(viewModel, "cut.log")
        await open(viewModel, "app.bin")

        viewModel.exportFile("cut.log", target: .share)
        #expect(viewModel.state.exportingPath == "cut.log")
        #expect(viewModel.state.snackbar?.text == "Downloading file…")
        await waitUntil { viewModel.state.export != nil }
        #expect(staging.staged.first?.data.count == full.count)
        #expect(viewModel.state.snackbar == nil)

        viewModel.finishExport(saved: false)
        await waitUntil { staging.releases == 1 }
        viewModel.exportFile("app.bin", target: .save)
        await waitUntil { viewModel.state.export != nil }
        #expect(repository.downloadCalls == ["cut.log", "app.bin"])
        #expect(staging.staged.last?.filename == "app.bin")
    }

    @Test func exportExplainsTooLargeUnavailableAndFailure() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["huge.png"] = .tooLarge(byteCount: 40_000_000)
        repository.contents["build.log"] = .tooLarge(byteCount: nil)
        repository.contents["old.bin"] = .binary(mimeType: nil, byteCount: nil)
        repository.contents["gone.bin"] = .binary(mimeType: nil, byteCount: nil)
        repository.downloads["build.log"] = .tooLarge(byteCount: nil)
        repository.downloads["old.bin"] = .unavailable
        let staging = FakeFileExportStaging()
        let viewModel = makeViewModel(repository, staging: staging)
        for path in ["huge.png", "build.log", "old.bin", "gone.bin"] {
            await open(viewModel, path)
        }

        viewModel.exportFile("huge.png", target: .share)
        #expect(viewModel.state.snackbar?.text == "Too large to download. Files up to 25 MB can be shared or saved.")
        #expect(repository.downloadCalls.isEmpty)

        viewModel.exportFile("build.log", target: .share)
        await waitUntil { viewModel.state.exportingPath == nil }
        #expect(viewModel.state.snackbar?.text == "Too large to download. Files up to 25 MB can be shared or saved.")

        viewModel.exportFile("old.bin", target: .share)
        await waitUntil { viewModel.state.exportingPath == nil }
        #expect(viewModel.state.snackbar?.text == "This server doesn't send this file's contents.")

        viewModel.exportFile("gone.bin", target: .save)
        await waitUntil { viewModel.state.exportingPath == nil }
        #expect(viewModel.state.snackbar?.text == "Couldn't download the file.")
        #expect(staging.staged.isEmpty)
        #expect(viewModel.state.export == nil)
    }

    @Test func exportIgnoresLoadingAndFailedFiles() async {
        let repository = FakeProjectFilesRepository()
        repository.failingFiles = ["broken.swift"]
        let staging = FakeFileExportStaging()
        let viewModel = makeViewModel(repository, staging: staging)
        viewModel.openFile("broken.swift")
        await waitUntil { viewModel.state.viewers["broken.swift"]?.body == .failed }

        viewModel.exportFile("broken.swift", target: .share)

        #expect(viewModel.state.exportingPath == nil)
        #expect(staging.staged.isEmpty)
    }

    @Test func finishExportReleasesAndConfirmsSave() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["a.txt"] = .text("a", isTruncated: false, totalBytes: 1)
        let staging = FakeFileExportStaging()
        let viewModel = makeViewModel(repository, staging: staging)
        await open(viewModel, "a.txt")
        viewModel.exportFile("a.txt", target: .save)
        await waitUntil { viewModel.state.export != nil }

        viewModel.finishExport(saved: true)
        viewModel.finishExport(saved: true)

        #expect(viewModel.state.export == nil)
        #expect(viewModel.state.snackbar?.text == "File saved")
        await waitUntil { staging.releases == 1 }
        #expect(staging.releases == 1)
    }

    @Test func exportRulesMatchAndroid() {
        #expect(FileExportRules.safeFilename("README.md") == "README.md")
        #expect(FileExportRules.safeFilename(".env") == ".env")
        #expect(FileExportRules.safeFilename("Ünïcode name.txt") == "Ünïcode name.txt")
        #expect(FileExportRules.safeFilename("a:b?c.txt") == "a_b_c.txt")
        #expect(FileExportRules.safeFilename("..") == "file")
        #expect(FileExportRules.safeFilename("   ") == "file")
        #expect(FileExportRules.safeFilename(String(repeating: "x", count: 300)).count == 120)
        #expect(FileExportRules.canExport(.binary(mimeType: nil)))
        #expect(FileExportRules.canExport(.empty))
        #expect(!FileExportRules.canExport(.loading))
        #expect(!FileExportRules.canExport(.failed))
        #expect(!FileExportRules.canCopy(.image(Data([1]), mimeType: "image/png")))
        #expect(FileExportRules.localData(.empty) == Data())
        #expect(FileExportRules.localData(.binary(mimeType: nil)) == nil)
        #expect(FileExportRules.knownTooLarge(.tooLarge(byteCount: ProjectFileLimits.maxDownloadBytes + 1)))
        #expect(!FileExportRules.knownTooLarge(.tooLarge(byteCount: 12_000_000)))
        #expect(!FileExportRules.knownTooLarge(.tooLarge(byteCount: nil)))
    }

    @Test func temporaryStagingKeepsOneFileAndReleasesIt() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent("file-exports-test-\(UUID().uuidString)")
        let staging = TemporaryFileExportStaging(root: root)

        let first = try await staging.stage(Data("one".utf8), filename: "a.md")
        let second = try await staging.stage(Data("two".utf8), filename: "b.md")

        #expect(second.lastPathComponent == "b.md")
        #expect(!FileManager.default.fileExists(atPath: first.path))
        #expect(try Data(contentsOf: second) == Data("two".utf8))
        await staging.release()
        #expect(!FileManager.default.fileExists(atPath: root.path))
    }

    // MARK: Helpers

    private func open(_ viewModel: FilesViewModel, _ path: String) async {
        viewModel.openFile(path)
        await waitUntil {
            guard let body = viewModel.state.viewers[path]?.body else { return false }
            return body != .loading
        }
    }

    private func makeViewModel(
        _ repository: FakeProjectFilesRepository,
        copyToPasteboard: @escaping (String) -> Void = { _ in },
        staging: FakeFileExportStaging = FakeFileExportStaging()
    ) -> FilesViewModel {
        FilesViewModel(
            worktree: "/Users/demo/repo",
            repository: repository,
            findDebounce: .milliseconds(20),
            copyToPasteboard: copyToPasteboard,
            exportStaging: staging
        )
    }

    private func entry(_ path: String, dir: Bool = false, ignored: Bool = false) -> ProjectEntry {
        ProjectEntry(name: ProjectPaths.name(of: path), relativePath: path, isDirectory: dir, isIgnored: ignored)
    }

    private func names(_ viewModel: FilesViewModel) -> [String] {
        viewModel.state.treeRows.compactMap { row in
            if case let .entry(entry, _, _, _) = row { return entry.name }
            return nil
        }
    }

    private func depths(_ viewModel: FilesViewModel) -> [Int] {
        viewModel.state.treeRows.compactMap { row in
            if case let .entry(_, depth, _, _) = row { return depth }
            return nil
        }
    }

    // MARK: highlight-core (#872)

    /// A TypeScript file whose block comment runs from line 10 to line 2985, so a line far down
    /// colors right only from the state carried down from the top.
    private static let longTypeScript: String = {
        var lines = (0..<10).map { "const value\($0) = \($0); // head" }
        lines.append("/* opened here")
        lines += (11..<2985).map { "comment body \($0) const not = code" }
        lines.append("closed */ const after = \"text\";")
        lines += (2986..<3000).map { "export function f\($0)(x: number) { return x + \($0) }" }
        return lines.joined(separator: "\n")
    }()

    private func makeHighlightCoreViewModel(
        _ repository: FakeProjectFilesRepository,
        holdsBackgroundFill: Bool,
        chunkLines: Int = 250,
        maxColoredLines: Int = FileHighlightCorePass.Configuration().maxColoredLines
    ) -> FilesViewModel {
        let viewModel = makeViewModel(repository)
        var configuration = FileHighlightCorePass.Configuration()
        configuration.firstScreenLines = 40
        configuration.visibleLinesAround = 20
        configuration.chunkLines = chunkLines
        configuration.holdsBackgroundFill = holdsBackgroundFill
        configuration.maxColoredLines = maxColoredLines
        viewModel.highlightCoreConfiguration = configuration
        return viewModel
    }

    /// The whole file's own text colored in one highlight-core call, mapped to the display lines.
    private func referenceLineSpans(_ source: String, language: String) -> [Int: [NativeCodeSpan]] {
        let lines = FileTextDocument.displayLines(source)
        let spans = HighlightCoreHighlightingEngineTests.oneShot(language, source)
        return FileCodeHighlightMapper.displayLineSpans(
            spans,
            source: FileSourceLines(text: source),
            displayLines: lines,
            range: 0..<lines.count
        )
    }

    @Test func highlightCoreLexesTheFileTextAndMapsTabsAndCrLfToTheDisplay() async {
        let text = "func f() {\r\n\treturn \"a\tb\"\r\n}\r\n"
        let repository = FakeProjectFilesRepository()
        repository.contents["tabs.swift"] = .text(text, isTruncated: false, totalBytes: text.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: false)
        viewModel.openFile("tabs.swift")
        await waitUntil { viewModel.highlightCorePass("tabs.swift")?.isFinished == true }

        let viewer = viewModel.state.viewers["tabs.swift"]
        #expect(viewer?.textDocument?.lines == ["func f() {", "    return \"a    b\"", "}"])
        let spans = viewer?.lineSpans ?? [:]
        #expect(spans == referenceLineSpans(text, language: "swift"))
        #expect(spans.count == 3)
        #expect(spans[0]?.first == NativeCodeSpan(start: 0, end: 4, role: .keyword))
        // The tab before `return` is four display columns; the tab inside the string widens it.
        #expect(spans[1]?.contains(NativeCodeSpan(start: 4, end: 10, role: .keyword)) == true)
        #expect(spans[1]?.contains(NativeCodeSpan(start: 11, end: 19, role: .string)) == true)
        #expect(spans.values.allSatisfy { line in line.allSatisfy { $0.end <= 19 } })
    }

    @Test func aFinishedPassReleasesItsHighlightCoreSession() async {
        let repository = FakeProjectFilesRepository()
        let source = Self.longTypeScript
        repository.contents["big.ts"] = .text(source, isTruncated: false, totalBytes: source.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: true)
        viewModel.openFile("big.ts")
        await waitUntil { viewModel.state.viewers["big.ts"]?.lineSpans.count == 40 }
        let pass = viewModel.highlightCorePass("big.ts")
        weak var session = pass?.session
        #expect(session != nil)

        pass?.holdsBackgroundFill = false
        await waitUntil { pass?.isFinished == true }
        await waitUntil { pass?.session == nil }

        #expect(session == nil)
        // The tab keeps its colors.
        #expect(viewModel.state.viewers["big.ts"]?.lineSpans.count == 3_000)
    }

    @Test func aFileLongerThanTheColorLimitKeepsColorsOnlyAroundTheVisibleRows() async {
        let repository = FakeProjectFilesRepository()
        let source = Self.longTypeScript
        repository.contents["big.ts"] = .text(source, isTruncated: false, totalBytes: source.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: false, maxColoredLines: 1_000)
        viewModel.openFile("big.ts")
        await waitUntil { viewModel.state.viewers["big.ts"]?.lineSpans.count == 1_000 }
        #expect(viewModel.state.viewers["big.ts"]?.lineSpans[0] != nil)
        #expect(viewModel.state.viewers["big.ts"]?.lineSpans[2999] == nil)

        // Rows near the end appear after a scroll to the bottom; the top lines give up their colors.
        for line in 2980..<3000 { viewModel.lineAppeared("big.ts", line: line) }
        await waitUntil {
            let spans = viewModel.state.viewers["big.ts"]?.lineSpans ?? [:]
            return spans[2999] != nil && spans[0] == nil && spans.count == 1_000
        }
        let spans = viewModel.state.viewers["big.ts"]?.lineSpans ?? [:]
        #expect(spans.count == 1_000)
        #expect(spans[0] == nil)
        #expect(spans[2_000] != nil)
    }

    @Test func highlightCoreColorsTheFirstScreenFirstThenFillsTheRestInChunks() async {
        let repository = FakeProjectFilesRepository()
        let source = Self.longTypeScript
        repository.contents["big.ts"] = .text(source, isTruncated: false, totalBytes: source.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: true)
        viewModel.openFile("big.ts")
        await waitUntil { viewModel.state.viewers["big.ts"]?.lineSpans.count == 40 }
        let pass = viewModel.highlightCorePass("big.ts")
        let reference = referenceLineSpans(source, language: "typescript")

        #expect(pass?.served.first == FileHighlightCorePass.Served(kind: .firstScreen, lines: 0..<40, settledEndLine: 40))
        #expect(viewModel.state.viewers["big.ts"]?.lineSpans[39] == reference[39])
        #expect(viewModel.state.viewers["big.ts"]?.lineSpans[40] == nil)

        pass?.holdsBackgroundFill = false
        await waitUntil { pass?.isFinished == true }
        #expect(viewModel.state.viewers["big.ts"]?.lineSpans == reference)
        let kinds = pass?.served.dropFirst().map(\.kind) ?? []
        #expect(!kinds.isEmpty && kinds.allSatisfy { $0 == .background })
        #expect(pass?.served[1].lines == 40..<290)
        #expect(pass?.firstColorDuration != nil && pass?.fullColorDuration != nil)
    }

    @Test func highlightCoreColorsAJumpFarDownBeforeTheBackgroundFillGetsThere() async {
        let repository = FakeProjectFilesRepository()
        let source = Self.longTypeScript
        repository.contents["big.ts"] = .text(source, isTruncated: false, totalBytes: source.utf8.count)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: true)
        viewModel.openFile("big.ts")
        await waitUntil { viewModel.state.viewers["big.ts"]?.lineSpans.count == 40 }
        let reference = referenceLineSpans(source, language: "typescript")

        // Rows near the end appear after a scroll to the bottom.
        for line in 2980..<3000 { viewModel.lineAppeared("big.ts", line: line) }
        await waitUntil { viewModel.state.viewers["big.ts"]?.lineSpans[2999] != nil }
        let spans = viewModel.state.viewers["big.ts"]?.lineSpans ?? [:]

        #expect(viewModel.highlightCorePass("big.ts")?.served.last?.kind == .visible)
        // Inside the comment that opened at line 10, then the code after it closes.
        #expect(spans[2984] == reference[2984])
        #expect(spans[2984]?.first?.role == .comment)
        #expect(spans[2985] == reference[2985])
        #expect(spans[2999] == reference[2999])
        #expect(spans[1500] == nil)
        #expect(spans.count < 200)
    }

    /// Every file language the app maps has a highlight-core lexer, Ruby included.
    @Test func highlightCoreColorsRubyFiles() async {
        let repository = FakeProjectFilesRepository()
        repository.contents["a.rb"] = .text("puts 1", isTruncated: false, totalBytes: 6)
        let viewModel = makeHighlightCoreViewModel(repository, holdsBackgroundFill: false)
        viewModel.openFile("a.rb")
        await waitUntil { viewModel.state.viewers["a.rb"]?.lineSpans.isEmpty == false }

        #expect(viewModel.highlightCorePass("a.rb") != nil)
    }

    /// Re-checks `condition` whenever the observed screen state or highlight pass changes, so
    /// a slow runner (highlighting a large file takes real CPU time) never fails a wait.
    private func waitUntil(
        sourceLocation: SourceLocation = #_sourceLocation,
        _ condition: @escaping @MainActor () -> Bool
    ) async {
        await waitUntilObserved(sourceLocation: sourceLocation, condition)
    }
}

/// One-shot gate a fake call awaits until the test opens it.
private final class FilesAsyncGate: @unchecked Sendable {
    private let lock = NSLock()
    private var isOpen = false
    private var waiters: [CheckedContinuation<Void, Never>] = []

    func wait() async {
        await withCheckedContinuation { continuation in
            lock.lock()
            if isOpen {
                lock.unlock()
                continuation.resume()
            } else {
                waiters.append(continuation)
                lock.unlock()
            }
        }
    }

    func open() {
        lock.lock()
        isOpen = true
        let pending = waiters
        waiters = []
        lock.unlock()
        pending.forEach { $0.resume() }
    }
}

private final class FakeProjectFilesRepository: ProjectFilesRepository, @unchecked Sendable {
    var listings: [String: [ProjectEntry]] = [:]
    var failingDirectories: Set<String> = []
    var findResults: [ProjectEntry] = []
    var contents: [String: ProjectFileContent] = [:]
    var failingFiles: Set<String> = []
    var listGate: FilesAsyncGate?

    private(set) var listCalls: [String] = []
    private(set) var findQueries: [String] = []
    private(set) var findLimits: [Int] = []
    private(set) var readCalls: [String] = []
    var downloads: [String: ProjectFileDownload] = [:]
    private(set) var downloadCalls: [String] = []

    func listEntries(worktree _: String, relativeDirectory: String) async throws -> [ProjectEntry] {
        await MainActor.run { listCalls.append(relativeDirectory) }
        if let listGate { await listGate.wait() }
        if failingDirectories.contains(relativeDirectory) { throw ProjectFilesError.server(statusCode: 500) }
        return listings[relativeDirectory] ?? []
    }

    func findFiles(worktree _: String, query: String, limit: Int) async throws -> [ProjectEntry] {
        await MainActor.run {
            findQueries.append(query)
            findLimits.append(limit)
        }
        return findResults
    }

    func readFile(worktree _: String, relativePath: String) async throws -> ProjectFileContent {
        await MainActor.run { readCalls.append(relativePath) }
        if failingFiles.contains(relativePath) { throw ProjectFilesError.notFound }
        return contents[relativePath] ?? .empty
    }

    func downloadFile(worktree _: String, relativePath: String) async throws -> ProjectFileDownload {
        await MainActor.run { downloadCalls.append(relativePath) }
        guard let download = downloads[relativePath] else { throw ProjectFilesError.notFound }
        return download
    }
}

/// Observable so a test can await a release.
@Observable
private final class FakeFileExportStaging: FileExportStaging, @unchecked Sendable {
    struct Staged {
        let data: Data
        let filename: String
    }

    private(set) var staged: [Staged] = []
    private(set) var releases = 0

    func stage(_ data: Data, filename: String) async throws -> URL {
        await MainActor.run { staged.append(Staged(data: data, filename: filename)) }
        return URL(fileURLWithPath: "/tmp/file-exports/\(filename)")
    }

    func release() async {
        await MainActor.run { releases += 1 }
    }
}
