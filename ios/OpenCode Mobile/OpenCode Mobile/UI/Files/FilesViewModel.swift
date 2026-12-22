import Foundation
import Observation
import UIKit

enum FilesRootPhase: Equatable {
    case loading
    case loaded
    case failed
}

/// One visible row of the flattened tree.
enum FilesTreeRow: Identifiable, Equatable {
    case entry(ProjectEntry, depth: Int, isExpanded: Bool, isLoading: Bool)
    case emptyFolder(parentPath: String, depth: Int)
    case folderError(parentPath: String, depth: Int)

    var id: String {
        switch self {
        case let .entry(entry, _, _, _): "entry:\(entry.relativePath)"
        case let .emptyFolder(parentPath, _): "empty:\(parentPath)"
        case let .folderError(parentPath, _): "error:\(parentPath)"
        }
    }
}

enum FilesFindPhase: Equatable {
    case idle
    case searching
    case results([ProjectEntry])
    case failed
}

struct FilesViewerTab: Identifiable, Equatable {
    var id: String { relativePath }
    let relativePath: String
    let name: String
}

/// Parsed markdown preview, compared by identity.
final class FileMarkdownPreview: Equatable {
    let id = UUID()
    let document: NativeMarkdownDocument

    init(document: NativeMarkdownDocument) {
        self.document = document
    }

    static func == (lhs: FileMarkdownPreview, rhs: FileMarkdownPreview) -> Bool {
        lhs.id == rhs.id
    }
}

enum ProjectFileViewerBody: Equatable {
    case loading
    case text(FileTextDocument)
    case image(Data, mimeType: String)
    case binary(mimeType: String?)
    case tooLarge(byteCount: Int?)
    case empty
    case failed
}

/// File Viewer copy shared with Android.
enum FileViewerCopy {
    static var tooLargeTitle: OpenCodeText { "file_viewer.too_large.title" }

    /// The message plus the file size on a second line when known.
    static func tooLargeDetail(byteCount: Int?) -> OpenCodeText {
        guard let byteCount else { return "file_viewer.too_large.message" }
        let size = fileSize(byteCount)
        return OpenCodeText(LocalizedStringResource(
            "file_viewer.too_large.message_size",
            defaultValue: "This file is bigger than the app previews.\n\(size)"
        ))
    }

    /// The MIME type, when known, on the line above the message. The type stays verbatim.
    static func binaryDetail(mimeType: String?) -> OpenCodeText {
        guard let mimeType else { return "file_viewer.binary.message" }
        return OpenCodeText(LocalizedStringResource(
            "file_viewer.binary.message_type",
            defaultValue: "\(mimeType)\nNo preview for this file type."
        ))
    }

    /// Decimal file-size units (`1.5 KB`, `40 MB`), like Android's platform formatter.
    nonisolated static func fileSize(_ bytes: Int) -> String {
        Int64(bytes).formatted(.byteCount(style: .file))
    }
}

struct ProjectFileViewerState: Equatable {
    let relativePath: String
    let name: String
    var body: ProjectFileViewerBody = .loading
    /// Markdown files open on the rendered preview; Source shows the text viewer.
    var showsMarkdownSource = false
    var markdownPreview: FileMarkdownPreview?
    /// Highlight spans by 0-based line, filled in one pass after the plain text shows.
    /// A line present with `[]` is settled as plain.
    var lineSpans: [Int: [NativeCodeSpan]] = [:]

    var isMarkdown: Bool { ProjectPaths.isMarkdown(name: name) }

    var showsMarkdownPreview: Bool {
        guard isMarkdown, !showsMarkdownSource, case .text = body else { return false }
        return true
    }

    var textDocument: FileTextDocument? {
        if case let .text(document) = body { return document }
        return nil
    }
}

struct FilesUiState: Equatable {
    let projectName: String
    var rootPhase: FilesRootPhase = .loading
    var treeRows: [FilesTreeRow] = []
    var query = ""
    var find: FilesFindPhase = .idle
    var showHidden = false
    var wrapLines = false
    var tabs: [FilesViewerTab] = []
    var activePath: String?
    var viewers: [String: ProjectFileViewerState] = [:]
    var snackbar: OpenCodeSnackbarMessage?
    /// The file being prepared for Share or Save, while the server sends it.
    var exportingPath: String?
    /// A staged file for the share sheet or the Files picker; `finishExport` releases it.
    var export: FileExport?

    var isFinding: Bool { !query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    var activeViewer: ProjectFileViewerState? { activePath.flatMap { viewers[$0] } }
}

/// Files Screen Model: one project worktree, a lazily loaded tree, server find, and a cache of
/// open files (iPad tabs switch instantly). The tree and open files live as long as the screen.
@Observable
@MainActor
final class FilesViewModel {
    static var copiedPathMessage: String {
        String(localized: "files.path_copied", defaultValue: "Path copied")
    }

    static var contentsCopiedMessage: String {
        String(localized: "file_viewer.contents_copied", defaultValue: "Contents copied")
    }

    static var copyTooLargeMessage: String {
        String(localized: "file_viewer.copy_too_large", defaultValue: "Too large to copy. Share or save the file instead.")
    }

    static var downloadingMessage: String {
        String(localized: "file_viewer.downloading", defaultValue: "Downloading file…")
    }

    static var downloadTooLargeMessage: String {
        let size = FileViewerCopy.fileSize(ProjectFileLimits.maxDownloadBytes)
        return String(
            localized: "file_viewer.download_too_large",
            defaultValue: "Too large to download. Files up to \(size) can be shared or saved."
        )
    }

    static var downloadUnavailableMessage: String {
        String(localized: "file_viewer.download_unavailable", defaultValue: "This server doesn't send this file's contents.")
    }

    static var downloadFailedMessage: String {
        String(localized: "file_viewer.download_failed", defaultValue: "Couldn't download the file.")
    }

    static var savedMessage: String {
        String(localized: "file_viewer.saved", defaultValue: "File saved")
    }

    private(set) var state: FilesUiState

    let worktree: String
    @ObservationIgnored private let repository: any ProjectFilesRepository
    @ObservationIgnored private let findDebounce: Duration
    @ObservationIgnored private let copyToPasteboard: (String) -> Void
    @ObservationIgnored private let exportStaging: any FileExportStaging
    @ObservationIgnored private var exportTask: Task<Void, Never>?

    @ObservationIgnored private var folders: [String: FolderLoad] = [:]
    @ObservationIgnored private var expanded: Set<String> = []
    @ObservationIgnored private var folderTasks: [String: Task<Void, Never>] = [:]
    @ObservationIgnored private var findTask: Task<Void, Never>?
    @ObservationIgnored private var fileTasks: [String: Task<Void, Never>] = [:]
    @ObservationIgnored private var started = false

    @ObservationIgnored var highlightCoreConfiguration = FileHighlightCorePass.Configuration.standard
    /// Observed so a test can await a pass starting; the screen reads only `state`.
    private var highlightCorePasses: [String: FileHighlightCorePass] = [:]

    private enum FolderLoad: Equatable {
        case loading
        case loaded([ProjectEntry])
        case failed
    }

    init(
        worktree: String,
        repository: any ProjectFilesRepository,
        findDebounce: Duration = .milliseconds(250),
        copyToPasteboard: @escaping (String) -> Void = { UIPasteboard.general.string = $0 },
        exportStaging: any FileExportStaging = TemporaryFileExportStaging()
    ) {
        self.worktree = worktree
        self.repository = repository
        self.findDebounce = findDebounce
        self.copyToPasteboard = copyToPasteboard
        self.exportStaging = exportStaging
        state = FilesUiState(projectName: ProjectPaths.projectName(worktree: worktree))
    }

    // MARK: Tree

    /// Loads root children once per screen.
    func start() {
        guard !started else { return }
        started = true
        loadFolder("")
    }

    func toggleDirectory(_ relativePath: String) {
        if expanded.contains(relativePath) {
            expanded.remove(relativePath)
        } else {
            expanded.insert(relativePath)
            switch folders[relativePath] {
            case nil, .failed?: loadFolder(relativePath)
            default: break
            }
        }
        rebuildTree()
    }

    func retryRoot() {
        loadFolder("")
    }

    func retryFolder(_ relativePath: String) {
        loadFolder(relativePath)
    }

    func toggleHidden() {
        state.showHidden.toggle()
        rebuildTree()
    }

    /// Reloads the root and every expanded folder in place, then re-runs an active find.
    func refresh() {
        let paths = [""] + expanded.sorted()
        for path in paths {
            if case .loaded = folders[path] {
                loadFolder(path, silently: true)
            } else {
                loadFolder(path)
            }
        }
        if state.isFinding {
            runFind(query: state.query, debounce: false)
        }
    }

    func isExpanded(_ relativePath: String) -> Bool {
        expanded.contains(relativePath)
    }

    private func loadFolder(_ path: String, silently: Bool = false) {
        folderTasks[path]?.cancel()
        if !silently {
            folders[path] = .loading
            if path.isEmpty { state.rootPhase = .loading }
            rebuildTree()
        }
        let worktree = worktree
        let repository = repository
        folderTasks[path] = Task { [weak self] in
            do {
                let entries = try await repository.listEntries(worktree: worktree, relativeDirectory: path)
                guard !Task.isCancelled, let self else { return }
                self.folders[path] = .loaded(entries)
                if path.isEmpty { self.state.rootPhase = .loaded }
            } catch {
                guard !Task.isCancelled, let self else { return }
                if case .loaded = self.folders[path], silently {
                    // Keep the visible listing on a failed refresh.
                } else {
                    self.folders[path] = .failed
                    if path.isEmpty { self.state.rootPhase = .failed }
                }
            }
            self?.folderTasks[path] = nil
            self?.rebuildTree()
        }
    }

    private func rebuildTree() {
        var rows: [FilesTreeRow] = []
        appendRows(parent: "", depth: 0, into: &rows)
        state.treeRows = rows
    }

    private func appendRows(parent: String, depth: Int, into rows: inout [FilesTreeRow]) {
        guard case let .loaded(entries) = folders[parent] else { return }
        for entry in ProjectFilesListingPolicy.visible(entries, showHidden: state.showHidden) {
            let path = entry.relativePath
            let isOpen = entry.isDirectory && expanded.contains(path)
            let load = folders[path]
            rows.append(.entry(entry, depth: depth, isExpanded: isOpen, isLoading: isOpen && load == .loading))
            guard isOpen else { continue }
            switch load {
            case let .loaded(children):
                if ProjectFilesListingPolicy.visible(children, showHidden: state.showHidden).isEmpty {
                    rows.append(.emptyFolder(parentPath: path, depth: depth + 1))
                } else {
                    appendRows(parent: path, depth: depth + 1, into: &rows)
                }
            case .failed:
                rows.append(.folderError(parentPath: path, depth: depth + 1))
            case .loading, nil:
                break
            }
        }
    }

    // MARK: Find

    /// Debounced server find. Clearing the query returns to the tree with its expanded state.
    func setQuery(_ query: String) {
        guard query != state.query else { return }
        state.query = query
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            findTask?.cancel()
            findTask = nil
            state.find = .idle
            return
        }
        runFind(query: query, debounce: true)
    }

    func retryFind() {
        guard state.isFinding else { return }
        runFind(query: state.query, debounce: false)
    }

    private func runFind(query: String, debounce: Bool) {
        findTask?.cancel()
        state.find = .searching
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let worktree = worktree
        let repository = repository
        let delay = debounce ? findDebounce : .zero
        findTask = Task { [weak self] in
            if delay > .zero {
                try? await Task.sleep(for: delay)
            }
            guard !Task.isCancelled else { return }
            do {
                let results = try await repository.findFiles(
                    worktree: worktree,
                    query: trimmed,
                    limit: ProjectFileLimits.findLimit
                )
                guard !Task.isCancelled, let self else { return }
                self.state.find = .results(results)
            } catch {
                guard !Task.isCancelled, let self else { return }
                self.state.find = .failed
            }
        }
    }

    // MARK: Viewer

    /// Opens (or activates) the file's tab and loads its content once.
    func openFile(_ relativePath: String) {
        let name = ProjectPaths.name(of: relativePath)
        if !state.tabs.contains(where: { $0.relativePath == relativePath }) {
            state.tabs.append(FilesViewerTab(relativePath: relativePath, name: name))
        }
        state.activePath = relativePath
        if let viewer = state.viewers[relativePath], viewer.body != .failed { return }
        loadFile(relativePath)
    }

    func selectTab(_ relativePath: String) {
        guard state.tabs.contains(where: { $0.relativePath == relativePath }) else { return }
        state.activePath = relativePath
    }

    /// Closing the active tab activates the last remaining tab.
    func closeTab(_ relativePath: String) {
        state.tabs.removeAll { $0.relativePath == relativePath }
        state.viewers[relativePath] = nil
        fileTasks[relativePath]?.cancel()
        fileTasks[relativePath] = nil
        cancelHighlighting(relativePath)
        if state.activePath == relativePath {
            state.activePath = state.tabs.last?.relativePath
        }
    }

    func retryFile(_ relativePath: String) {
        loadFile(relativePath)
    }

    func toggleWrap() {
        state.wrapLines.toggle()
    }

    func toggleMarkdownSource(_ relativePath: String) {
        setMarkdownSource(relativePath, showsSource: !(state.viewers[relativePath]?.showsMarkdownSource ?? false))
    }

    func setMarkdownSource(_ relativePath: String, showsSource: Bool) {
        state.viewers[relativePath]?.showsMarkdownSource = showsSource
    }

    func copyPath(_ relativePath: String) {
        copyToPasteboard(relativePath)
        state.snackbar = OpenCodeSnackbarMessage(text: Self.copiedPathMessage)
    }

    func consumeSnackbar() {
        state.snackbar = nil
    }

    // MARK: Copy contents, Share, Save

    /// Copies the whole text file. A cut preview or a file past `ProjectFileLimits.maxCopyBytes`
    /// is not copied; the message points to Share or Save instead.
    func copyContents(_ relativePath: String) {
        guard let document = state.viewers[relativePath]?.textDocument else { return }
        switch FileExportRules.copy(document) {
        case let .text(text):
            copyToPasteboard(text)
            showMessage(Self.contentsCopiedMessage)
        case .tooLarge:
            showMessage(Self.copyTooLargeMessage)
        }
    }

    /// Writes the whole file to the device for the share sheet or the Files picker. Content the
    /// viewer holds whole is used as is; a cut preview, a binary, or a file too large to preview
    /// is read again in full, up to `ProjectFileLimits.maxDownloadBytes`.
    func exportFile(_ relativePath: String, target: FileExportTarget) {
        guard exportTask == nil, state.export == nil, let viewer = state.viewers[relativePath] else { return }
        let body = viewer.body
        guard FileExportRules.canExport(body) else { return }
        if FileExportRules.knownTooLarge(body) {
            showMessage(Self.downloadTooLargeMessage)
            return
        }
        let local = FileExportRules.localData(body)
        let filename = FileExportRules.safeFilename(viewer.name)
        let worktree = worktree
        let repository = repository
        let staging = exportStaging
        state.exportingPath = relativePath
        if local == nil { showMessage(Self.downloadingMessage) }
        exportTask = Task { [weak self] in
            defer {
                self?.exportTask = nil
                self?.state.exportingPath = nil
            }
            do {
                let data: Data
                if let local {
                    data = local
                } else {
                    switch try await repository.downloadFile(worktree: worktree, relativePath: relativePath) {
                    case let .file(bytes, _):
                        data = bytes
                    case .tooLarge:
                        self?.showMessage(Self.downloadTooLargeMessage)
                        return
                    case .unavailable:
                        self?.showMessage(Self.downloadUnavailableMessage)
                        return
                    }
                }
                let url = try await staging.stage(data, filename: filename)
                guard !Task.isCancelled, let self else {
                    await staging.release()
                    return
                }
                // The downloading note goes away once the sheet or picker is up.
                self.state.snackbar = nil
                self.state.export = FileExport(url: url, target: target)
            } catch is CancellationError {
                return
            } catch {
                DiagnosticLog.warning(.connection, "files export failed error=\(type(of: error))")
                self?.showMessage(Self.downloadFailedMessage)
            }
        }
    }

    /// The share sheet or the Files picker closed; `saved` when the picker wrote the file.
    func finishExport(saved: Bool) {
        guard state.export != nil else { return }
        state.export = nil
        if saved { showMessage(Self.savedMessage) }
        let staging = exportStaging
        Task { await staging.release() }
    }

    private func showMessage(_ text: String) {
        state.snackbar = OpenCodeSnackbarMessage(text: text)
    }

    private func loadFile(_ path: String) {
        fileTasks[path]?.cancel()
        cancelHighlighting(path)
        let name = ProjectPaths.name(of: path)
        state.viewers[path] = ProjectFileViewerState(relativePath: path, name: name)
        let worktree = worktree
        let repository = repository
        fileTasks[path] = Task { [weak self] in
            let body: ProjectFileViewerBody
            var preview: FileMarkdownPreview?
            do {
                let content = try await repository.readFile(worktree: worktree, relativePath: path)
                body = await Self.viewerBody(for: content, fileName: name)
                if case let .text(document) = body, ProjectPaths.isMarkdown(name: name) {
                    preview = await Self.markdownPreview(document.text)
                }
            } catch {
                body = .failed
            }
            guard !Task.isCancelled, let self, self.state.viewers[path] != nil else { return }
            self.state.viewers[path]?.body = body
            self.state.viewers[path]?.markdownPreview = preview
            self.fileTasks[path] = nil
            if case let .text(document) = body {
                self.startHighlighting(path, document: document)
            }
        }
    }

    private static func viewerBody(for content: ProjectFileContent, fileName: String) async -> ProjectFileViewerBody {
        switch content {
        case .empty:
            return .empty
        case let .binary(mimeType, _):
            return .binary(mimeType: mimeType)
        case let .tooLarge(byteCount):
            return .tooLarge(byteCount: byteCount)
        case let .image(data, mimeType):
            return .image(data, mimeType: mimeType)
        case let .text(text, isTruncated, _):
            if text.isEmpty { return .empty }
            let document = await Task.detached(priority: .userInitiated) {
                FileTextDocument(text: text, fileName: fileName, isTruncated: isTruncated)
            }.value
            return .text(document)
        }
    }

    private static func markdownPreview(_ text: String) async -> FileMarkdownPreview {
        let document = await Task.detached(priority: .userInitiated) {
            OpenCodeRenderedMarkdownParser.parse(text, variant: .standalone)
        }.value
        return FileMarkdownPreview(document: document)
    }

    // MARK: Highlighting

    /// Colors an open file with highlight-core after the plain text shows (#872): the first
    /// screen, then rows as they appear, then the rest in background chunks. A language with no
    /// highlight-core lexer stays plain. Closing the tab or reloading the file cancels the pass.
    private func startHighlighting(_ path: String, document: FileTextDocument) {
        cancelHighlighting(path)
        guard let language = document.language,
              let session = HighlightCoreFileSession(document: document, language: language.id)
        else { return }
        let pass = FileHighlightCorePass(
            session: session,
            configuration: highlightCoreConfiguration,
            apply: { [weak self] spans in
                guard let self, self.state.viewers[path]?.textDocument == document else { return }
                self.state.viewers[path]?.lineSpans.merge(spans) { _, new in new }
            },
            release: { [weak self] lines in
                guard let self, self.state.viewers[path]?.textDocument == document else { return }
                // Take the spans out so they are edited in place, then put them back once.
                guard var spans = self.state.viewers[path]?.lineSpans else { return }
                self.state.viewers[path]?.lineSpans = [:]
                for line in lines { spans[line] = nil }
                self.state.viewers[path]?.lineSpans = spans
            }
        )
        highlightCorePasses[path] = pass
        pass.start()
    }

    private func cancelHighlighting(_ path: String) {
        highlightCorePasses.removeValue(forKey: path)?.cancel()
    }

    /// A row of an open file appeared; highlight-core colors uncolored visible rows first.
    func lineAppeared(_ path: String, line: Int) {
        highlightCorePasses[path]?.lineAppeared(line)
    }

    func highlightCorePass(_ path: String) -> FileHighlightCorePass? {
        highlightCorePasses[path]
    }
}
