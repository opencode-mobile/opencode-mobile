import Foundation
import Observation
import OpenCodeMarkdownCore

/// The lines one highlight-core call colored in an open file.
nonisolated struct FileHighlightChunk: Sendable {
    let status: HighlightCoreFenceStatus
    let startLine: Int
    /// Lines `[startLine, settledEndLine)` are colored; a colored line with no span maps to `[]`.
    let settledEndLine: Int
    let lineSpans: [Int: [NativeCodeSpan]]
}

/// One open file's highlight-core session (#872): the file's own text, as Android lexes it, with
/// spans mapped to the display lines (tabs expanded, long lines cut; see `FileTextDocument`).
/// Calls run one at a time on the file's own queue, apart from chat's, so a large file never
/// delays a chat fence.
nonisolated final class HighlightCoreFileSession: @unchecked Sendable {
    let lineCount: Int
    private let session: HighlightSession
    private let text: String
    private let lines: [String]
    /// Built on the queue by `open`.
    private var sourceLines = FileSourceLines(text: "")
    private let cancelFlag = HighlightCancelFlag()
    /// Not user-facing.
    private static let queueLabel = "dev.opencode.mobile.highlight-core.file"
    private let queue = DispatchQueue(label: HighlightCoreFileSession.queueLabel)

    /// nil when highlight-core has no lexer for `language`.
    init?(document: FileTextDocument, language: String) {
        guard HighlightCore.shared.supports(language: language), !document.lines.isEmpty else { return nil }
        session = HighlightSession(language: language, limits: HighlightLimits.companion.standard)
        text = document.text
        lines = document.lines
        lineCount = document.lines.count
    }

    /// Stops the call in progress and every later one.
    func cancel() {
        cancelFlag.cancel()
    }

    /// Indexes the file's text and colors lines `[0, endLine)`.
    func open(endLine: Int, deadlineMilliseconds: Double) async -> FileHighlightChunk {
        await run(qos: .userInitiated) { [self] in
            sourceLines = FileSourceLines(text: text)
            return chunk(
                session.open(
                    text: text,
                    endLine: Int32(clamping: endLine),
                    cancel: cancelFlag,
                    deadline: HighlightDeadline.companion.after(milliseconds: deadlineMilliseconds)
                )
            )
        }
    }

    /// Colors `lines`. Lines below what earlier calls reached first get their start state from
    /// the state-only pass, which emits no spans.
    func highlight(_ range: Range<Int>, deadlineMilliseconds: Double, qos: DispatchQoS) async -> FileHighlightChunk {
        await run(qos: qos) { [self] in
            chunk(
                session.highlight(
                    startLine: Int32(clamping: range.lowerBound),
                    endLine: Int32(clamping: range.upperBound),
                    cancel: cancelFlag,
                    deadline: HighlightDeadline.companion.after(milliseconds: deadlineMilliseconds)
                )
            )
        }
    }

    private func run(qos: DispatchQoS, _ body: @escaping @Sendable () -> FileHighlightChunk) async -> FileHighlightChunk {
        await withCheckedContinuation { continuation in
            queue.async(qos: qos) { continuation.resume(returning: body()) }
        }
    }

    /// The session has one more line than the display when the text ends with a newline; the
    /// settled range stops at the display's last line.
    private func chunk(_ result: HighlightCallResult) -> FileHighlightChunk {
        let start = min(Int(result.startLine), lineCount)
        let status: HighlightCoreFenceStatus
        let end: Int
        switch result.status {
        case .complete:
            status = .complete
            end = min(Int(result.endLine), lineCount)
        case .partial:
            status = .partial
            end = min(Int(result.highlightedEndLine), lineCount)
        case .cancelled:
            return FileHighlightChunk(status: .cancelled, startLine: start, settledEndLine: start, lineSpans: [:])
        default:
            return FileHighlightChunk(status: .failed, startLine: start, settledEndLine: start, lineSpans: [:])
        }
        guard end > start else {
            return FileHighlightChunk(status: status, startLine: start, settledEndLine: start, lineSpans: [:])
        }
        let spans = HighlightCoreSpans.codeSpans(HighlightCoreSpans.packedInts(result.spans))
        return FileHighlightChunk(
            status: status,
            startLine: start,
            settledEndLine: end,
            lineSpans: FileCodeHighlightMapper.displayLineSpans(
                spans,
                source: sourceLines,
                displayLines: lines,
                range: start..<end
            )
        )
    }
}

/// Colors one open file with highlight-core: the first screen on open, then the rows the lazy
/// stack shows (a jump far down colors at once, through the state-only pass), then the rest in
/// background chunks with a deadline each. Visible rows are served before the next chunk.
/// Observable so a test can await its progress (`served`, `isFinished`, `session`) instead of
/// polling it; nothing in the app observes it.
@MainActor
@Observable
final class FileHighlightCorePass {
    nonisolated struct Configuration: Sendable {
        var firstScreenLines = 80
        /// Lines colored on each side of a row that appears uncolored.
        var visibleLinesAround = 64
        var chunkLines = 2_000
        var visibleDeadlineMilliseconds = 16.0
        var chunkDeadlineMilliseconds = 8.0
        /// Most lines that keep their colors; a longer file keeps them around the visible rows only.
        var maxColoredLines = 10_000
        /// Starts with the background fill held; tests release it with `holdsBackgroundFill`.
        var holdsBackgroundFill = false

        static let standard = Configuration()
    }

    nonisolated struct Served: Equatable, Sendable {
        enum Kind: Equatable, Sendable {
            case firstScreen
            case visible
            case background
        }

        let kind: Kind
        let lines: Range<Int>
        let settledEndLine: Int
    }

    /// Released when the pass ends (finished, failed, or cancelled), so a colored tab keeps no
    /// highlight-core session.
    private(set) var session: HighlightCoreFileSession?
    let configuration: Configuration
    private let apply: @MainActor ([Int: [NativeCodeSpan]]) -> Void
    /// Lines whose colors were dropped because they moved out of the kept window.
    private let release: @MainActor (IndexSet) -> Void
    @ObservationIgnored private var lastVisibleLine = 0
    @ObservationIgnored private var colored = IndexSet()
    @ObservationIgnored private var visibleRequests: [Int] = []
    @ObservationIgnored private var fillLine = 0
    @ObservationIgnored private var task: Task<Void, Never>?
    @ObservationIgnored private var idle: CheckedContinuation<Void, Never>?
    @ObservationIgnored private var started = ContinuousClock.now

    /// Calls in the order they ran, for tests and timing logs.
    private(set) var served: [Served] = []
    private(set) var firstColorDuration: Duration?
    private(set) var fullColorDuration: Duration?
    private(set) var isFinished = false

    /// While true only the first screen and visible rows are colored; tests use it to look at
    /// what visible rows color on their own.
    @ObservationIgnored var holdsBackgroundFill: Bool {
        didSet { if !holdsBackgroundFill { wake() } }
    }

    init(
        session: HighlightCoreFileSession,
        configuration: Configuration = .standard,
        apply: @escaping @MainActor ([Int: [NativeCodeSpan]]) -> Void,
        release: @escaping @MainActor (IndexSet) -> Void = { _ in }
    ) {
        self.session = session
        self.configuration = configuration
        self.apply = apply
        self.release = release
        holdsBackgroundFill = configuration.holdsBackgroundFill
    }

    func start() {
        guard task == nil else { return }
        started = .now
        task = Task { [weak self] in
            guard let self, let session = self.session else { return }
            await self.run(session)
            self.session = nil
        }
    }

    func cancel() {
        session?.cancel()
        task?.cancel()
        wake()
    }

    func isColored(_ line: Int) -> Bool {
        colored.contains(line)
    }

    /// A row appeared in the lazy stack; an uncolored one is colored before the next chunk.
    func lineAppeared(_ line: Int) {
        guard !isFinished else { return }
        if let lineCount = session?.lineCount, lineCount > configuration.maxColoredLines {
            let kept = keptLines(lineCount: lineCount)
            lastVisibleLine = line
            if keptLines(lineCount: lineCount) != kept { wake() }
        }
        guard !colored.contains(line) else { return }
        visibleRequests.append(line)
        if visibleRequests.count > 256 { visibleRequests.removeFirst(visibleRequests.count - 256) }
        wake()
    }

    private func wake() {
        idle?.resume()
        idle = nil
    }

    private func run(_ session: HighlightCoreFileSession) async {
        let lineCount = session.lineCount
        let first = await session.open(
            endLine: configuration.firstScreenLines,
            deadlineMilliseconds: configuration.visibleDeadlineMilliseconds
        )
        guard record(first, kind: .firstScreen, lines: 0..<min(configuration.firstScreenLines, lineCount)) else { return }
        while !Task.isCancelled, colored.count < lineCount {
            if let line = nextVisibleRequest() {
                let lines = max(0, line - configuration.visibleLinesAround)
                    ..< min(lineCount, line + configuration.visibleLinesAround)
                let chunk = await session.highlight(
                    lines,
                    deadlineMilliseconds: configuration.visibleDeadlineMilliseconds,
                    qos: .userInitiated
                )
                guard record(chunk, kind: .visible, lines: lines) else { return }
                if !colored.contains(line) { visibleRequests.append(line) }
            } else if holdsBackgroundFill {
                await withCheckedContinuation { idle = $0 }
            } else if lineCount > configuration.maxColoredLines {
                // Keep colors only for the lines around the visible rows; color those, then wait
                // for a scroll that moves them.
                let kept = keptLines(lineCount: lineCount)
                let released = IndexSet(integersIn: 0..<lineCount).subtracting(IndexSet(integersIn: kept)).intersection(colored)
                if !released.isEmpty {
                    colored.subtract(released)
                    release(released)
                }
                guard let next = IndexSet(integersIn: kept).subtracting(colored).first else {
                    await withCheckedContinuation { idle = $0 }
                    continue
                }
                let lines = next..<min(kept.upperBound, next + configuration.chunkLines)
                let chunk = await session.highlight(
                    lines,
                    deadlineMilliseconds: configuration.chunkDeadlineMilliseconds,
                    qos: .utility
                )
                guard record(chunk, kind: .background, lines: lines) else { return }
                await Task.yield()
            } else {
                while colored.contains(fillLine) { fillLine += 1 }
                let lines = fillLine..<min(lineCount, fillLine + configuration.chunkLines)
                let chunk = await session.highlight(
                    lines,
                    deadlineMilliseconds: configuration.chunkDeadlineMilliseconds,
                    qos: .utility
                )
                guard record(chunk, kind: .background, lines: lines) else { return }
                await Task.yield()
            }
        }
        guard !Task.isCancelled else { return }
        isFinished = true
        let duration = ContinuousClock.now - started
        fullColorDuration = duration
        DiagnosticLog.info(
            .session,
            "highlight-core file: \(lineCount) lines fully colored in \(Self.milliseconds(duration)) ms, \(served.count) calls"
        )
    }

    /// false when the pass should stop: cancelled, or the lexer failed (the rest stays plain).
    private func record(_ chunk: FileHighlightChunk, kind: Served.Kind, lines: Range<Int>) -> Bool {
        guard !Task.isCancelled, chunk.status != .cancelled, chunk.status != .failed else { return false }
        served.append(Served(kind: kind, lines: lines, settledEndLine: chunk.settledEndLine))
        guard chunk.settledEndLine > chunk.startLine else { return true }
        colored.insert(integersIn: chunk.startLine..<chunk.settledEndLine)
        apply(chunk.lineSpans)
        let duration = ContinuousClock.now - started
        if firstColorDuration == nil {
            firstColorDuration = duration
            DiagnosticLog.info(
                .session,
                "highlight-core file: first \(chunk.settledEndLine) lines colored in \(Self.milliseconds(duration)) ms"
            )
        } else if kind == .visible {
            DiagnosticLog.info(
                .session,
                "highlight-core file: visible lines \(chunk.startLine)..<\(chunk.settledEndLine) colored at \(Self.milliseconds(duration)) ms"
            )
        }
        return true
    }

    /// The `maxColoredLines` lines centered on the last visible row, inside the file.
    func keptLines(lineCount: Int) -> Range<Int> {
        let first = min(max(0, lastVisibleLine - configuration.maxColoredLines / 2), max(0, lineCount - configuration.maxColoredLines))
        return first..<min(lineCount, first + configuration.maxColoredLines)
    }

    private func nextVisibleRequest() -> Int? {
        while let line = visibleRequests.popLast() {
            if !colored.contains(line) { return line }
        }
        return nil
    }

    private static func milliseconds(_ duration: Duration) -> String {
        let value = Double(duration.components.seconds) * 1_000 + Double(duration.components.attoseconds) / 1e15
        return String(format: "%.1f", value)
    }
}
