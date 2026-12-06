import Foundation

/// Where an exported project file goes.
enum FileExportTarget: Equatable {
    /// The system share sheet (which also offers Save to Files).
    case share
    /// A folder the user picks in Files.
    case save
}

/// A project file staged on the device for the share sheet or the Files picker.
struct FileExport: Identifiable, Equatable {
    let id = UUID()
    let url: URL
    let target: FileExportTarget
}

/// What the File Viewer can copy and export for the content it shows. Pure, shared with Android.
nonisolated enum FileExportRules {
    enum Copy: Equatable {
        case text(String)
        /// A cut preview or a file past the clipboard limit; share or save it instead.
        case tooLarge
    }

    /// Copy contents applies to text files only.
    static func canCopy(_ body: ProjectFileViewerBody) -> Bool {
        if case .text = body { return true }
        return false
    }

    static func copy(_ document: FileTextDocument) -> Copy {
        if document.isTruncated || document.text.utf8.count > ProjectFileLimits.maxCopyBytes { return .tooLarge }
        return .text(document.text)
    }

    /// Share and Save apply once the file loaded, whatever it holds.
    static func canExport(_ body: ProjectFileViewerBody) -> Bool {
        switch body {
        case .loading, .failed: false
        case .text, .image, .binary, .tooLarge, .empty: true
        }
    }

    /// Bytes already on the device that are the whole file; nil when the server must send it.
    static func localData(_ body: ProjectFileViewerBody) -> Data? {
        switch body {
        case let .text(document): document.isTruncated ? nil : Data(document.text.utf8)
        case let .image(data, _): data
        case .empty: Data()
        case .loading, .failed, .binary, .tooLarge: nil
        }
    }

    /// True when the viewer already knows the file is past `ProjectFileLimits.maxDownloadBytes`.
    static func knownTooLarge(_ body: ProjectFileViewerBody) -> Bool {
        if case let .tooLarge(byteCount?) = body { return byteCount > ProjectFileLimits.maxDownloadBytes }
        return false
    }

    /// The file's own name, safe as one device file name: path separators and characters file
    /// systems reject become `_`. Leading dots stay (`.env` keeps its name).
    static func safeFilename(_ name: String) -> String {
        let base = name.split(whereSeparator: { $0 == "/" || $0 == "\\" }).last.map(String.init) ?? ""
        let rejected = CharacterSet(charactersIn: ":*?\"<>|").union(.controlCharacters)
        let cleaned = String(String.UnicodeScalarView(base.unicodeScalars.map { rejected.contains($0) ? "_" : $0 }))
            .trimmingCharacters(in: .whitespaces)
        let limited = String(cleaned.prefix(maxFilenameLength))
        return limited.isEmpty || limited == "." || limited == ".." ? fallbackFilename : limited
    }

    private static let maxFilenameLength = 120
    private static let fallbackFilename = "file"
}

/// Holds at most one exported project file on the device: each `stage` replaces the previous
/// file, so nothing piles up. The File Viewer releases it once the share sheet or the Files
/// picker closes.
protocol FileExportStaging: Sendable {
    func stage(_ data: Data, filename: String) async throws -> URL
    func release() async
}

/// Writes to `tmp/file-exports/` so share targets and Files see the original file name.
nonisolated struct TemporaryFileExportStaging: FileExportStaging {
    var root = FileManager.default.temporaryDirectory.appendingPathComponent("file-exports", isDirectory: true)

    @concurrent
    func stage(_ data: Data, filename: String) async throws -> URL {
        let fileManager = FileManager.default
        if fileManager.fileExists(atPath: root.path) {
            try fileManager.removeItem(at: root)
        }
        try fileManager.createDirectory(at: root, withIntermediateDirectories: true)
        let url = root.appendingPathComponent(filename, isDirectory: false)
        try data.write(to: url, options: [.atomic, .completeFileProtection])
        return url
    }

    @concurrent
    func release() async {
        let fileManager = FileManager.default
        guard fileManager.fileExists(atPath: root.path) else { return }
        do {
            try fileManager.removeItem(at: root)
        } catch {
            // The error text may hold the path; only its type is logged.
            DiagnosticLog.warning(.connection, "file export release failed error=\(type(of: error))")
        }
    }
}
