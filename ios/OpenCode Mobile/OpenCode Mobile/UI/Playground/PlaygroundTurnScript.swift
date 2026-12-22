import Foundation

/// One tool call a `PlaygroundTurnScript` runs: what it shows while pending and running, and what
/// it settles with.
struct PlaygroundToolCall {
    var name: String
    var title: String?
    var input: [String: AnyCodable]
    var output: String?
    var metadata: [String: AnyCodable]?
    var images: [FilePart] = []
    /// Set to fail the call with this message.
    var error: String?

    private typealias C = PlaygroundContent

    static func read(_ path: String, lines: [String]) -> PlaygroundToolCall {
        PlaygroundToolCall(
            name: "read",
            title: path,
            input: ["filePath": .string("\(C.worktree)/\(path)")],
            output: lines.enumerated().map { "\($0.offset + 1)\t\($0.element)" }.joined(separator: "\n")
        )
    }

    static func grep(_ pattern: String, in path: String = "src", matches: [String]) -> PlaygroundToolCall {
        PlaygroundToolCall(
            name: "grep",
            title: pattern,
            input: ["pattern": .string(pattern), "path": .string("\(C.worktree)/\(path)")],
            output: "Found \(matches.count) matches\n" + matches.joined(separator: "\n")
        )
    }

    static func glob(_ pattern: String, files: [String]) -> PlaygroundToolCall {
        PlaygroundToolCall(
            name: "glob",
            title: pattern,
            input: ["pattern": .string(pattern)],
            output: files.map { "\(C.worktree)/\($0)" }.joined(separator: "\n")
        )
    }

    /// An edit with its unified diff; the counts come from the patch's `+` and `-` lines.
    static func edit(_ path: String, patch: String) -> PlaygroundToolCall {
        let lines = patch.split(separator: "\n", omittingEmptySubsequences: false)
        let additions = lines.filter { $0.hasPrefix("+") && !$0.hasPrefix("+++") }.count
        let deletions = lines.filter { $0.hasPrefix("-") && !$0.hasPrefix("---") }.count
        let removed = lines.filter { $0.hasPrefix("-") && !$0.hasPrefix("---") }.map { String($0.dropFirst()) }
        let added = lines.filter { $0.hasPrefix("+") && !$0.hasPrefix("+++") }.map { String($0.dropFirst()) }
        return PlaygroundToolCall(
            name: "edit",
            title: path,
            input: [
                "filePath": .string("\(C.worktree)/\(path)"),
                "oldString": .string(removed.joined(separator: "\n")),
                "newString": .string(added.joined(separator: "\n")),
            ],
            output: "Edit applied successfully.",
            metadata: [
                "filediff": .dictionary([
                    "file": .string("\(C.worktree)/\(path)"),
                    "patch": .string(patch),
                    "additions": .int(additions),
                    "deletions": .int(deletions),
                ]),
            ]
        )
    }

    static func write(_ path: String, _ content: String) -> PlaygroundToolCall {
        PlaygroundToolCall(
            name: "write",
            title: path,
            input: ["filePath": .string("\(C.worktree)/\(path)"), "content": .string(content)],
            output: "Wrote file successfully."
        )
    }

    static func fetch(_ url: String, _ output: String) -> PlaygroundToolCall {
        PlaygroundToolCall(name: "webfetch", title: url, input: ["url": .string(url), "format": .string("markdown")], output: output)
    }

    /// A browser screenshot tool that returns `images`.
    static func screenshot(_ title: String, url: String, _ images: [FilePart]) -> PlaygroundToolCall {
        PlaygroundToolCall(
            name: "screenshot",
            title: title,
            input: ["url": .string(url), "fullPage": .bool(false)],
            output: "Captured \(images.count) screenshot\(images.count == 1 ? "" : "s").",
            images: images
        )
    }
}

/// Builds one long assistant turn as playground steps, beat by beat: reasoning and replies stream a
/// few words a frame, tool calls go pending → running → done one at a time, a command prints its
/// output line by line, the todo list moves on. Every beat changes the reply `messageID`.
struct PlaygroundTurnScript {
    let messageID: String
    private(set) var steps: [PlaygroundStep] = []
    /// Words a streaming frame adds, and the time between frames.
    var wordsPerFrame = 2
    var frameMs: Int64 = 100

    private var partCount = 0
    private let root = PlaygroundContent.rootSessionID

    init(messageID: String) {
        self.messageID = messageID
    }

    /// A step of its own, for anything the beats do not cover.
    mutating func step(_ label: String, afterMs: Int64, _ apply: @escaping (PlaygroundState, Int64) -> PlaygroundState) {
        steps.append(PlaygroundStep(afterMs: afterMs, label: label, apply: apply))
    }

    /// Reasoning streams in and closes with its last frame.
    mutating func think(_ label: String, _ text: String, afterMs: Int64 = 600) {
        let id = nextPartID("r")
        let (root, messageID) = (root, messageID)
        stream(label, text, afterMs: afterMs) { state, shown, now, last in
            let started = state.part(root, messageID, id).flatMap { part -> Int64? in
                if case let .reasoning(reasoning) = part { return reasoning.timeStartEpochMs }
                return nil
            } ?? now
            return state.upsertPart(root, messageID, .reasoning(ReasoningPart(
                id: id,
                text: shown,
                isStreaming: !last,
                timeStartEpochMs: started,
                timeEndEpochMs: last ? now : nil
            )))
        }
    }

    /// A reply paragraph streams in as a new text part, settled by its last frame.
    mutating func say(_ label: String, _ text: String, afterMs: Int64 = 500) {
        let id = nextPartID("x")
        let (root, messageID) = (root, messageID)
        stream(label, text, afterMs: afterMs) { state, shown, _, last in
            state.upsertPart(root, messageID, PlaygroundContent.text(id, shown, streaming: !last))
        }
    }

    /// Pictures in the reply, between paragraphs.
    mutating func attach(_ label: String, _ files: [FilePart], afterMs: Int64 = 600) {
        let (root, messageID) = (root, messageID)
        step(label, afterMs: afterMs) { state, _ in
            files.reduce(state) { acc, file in acc.upsertPart(root, messageID, .file(file)) }
        }
    }

    /// The calls show pending together, start together, then finish one by one `finishEveryMs` apart.
    mutating func tools(
        _ label: String,
        _ calls: [PlaygroundToolCall],
        afterMs: Int64 = 500,
        startMs: Int64 = 450,
        finishEveryMs: Int64 = 800
    ) {
        let ids = calls.map { _ in nextPartID("t") }
        let (root, messageID) = (root, messageID)
        var frames = [
            PlaygroundFrame(afterMs: afterMs) { state, now in
                zip(ids, calls).reduce(state) { acc, pair in
                    acc.upsertPart(root, messageID, .tool(Self.tool(pair.0, pair.1, .pending, start: now)))
                }
            },
            PlaygroundFrame(afterMs: startMs) { state, now in
                zip(ids, calls).reduce(state) { acc, pair in
                    acc.upsertPart(root, messageID, .tool(Self.tool(pair.0, pair.1, .running, start: Self.started(acc, root, messageID, pair.0) ?? now)))
                }
            },
        ]
        for (id, call) in zip(ids, calls) {
            frames.append(PlaygroundFrame(afterMs: finishEveryMs) { state, now in
                let start = Self.started(state, root, messageID, id) ?? now
                return state.upsertPart(root, messageID, .tool(Self.tool(id, call, call.error == nil ? .completed : .error, start: start, end: now)))
            })
        }
        steps.append(PlaygroundStep(label: label, frames: frames))
    }

    /// A command that prints `lines` one at a time while it runs, then exits; `error` fails it.
    mutating func command(
        _ label: String,
        _ command: String,
        lines: [String],
        afterMs: Int64 = 500,
        everyMs: Int64 = 280,
        error: String? = nil
    ) {
        let id = nextPartID("t")
        let (root, messageID) = (root, messageID)
        let call = PlaygroundToolCall(
            name: "bash",
            title: nil,
            input: ["command": .string(command), "description": .string("Run \(command)")],
            output: nil,
            error: error
        )
        var frames = [PlaygroundFrame(afterMs: afterMs) { state, now in
            state.upsertPart(root, messageID, .tool(Self.tool(id, call, .running, start: now)))
        }]
        for count in lines.indices.map({ $0 + 1 }) {
            frames.append(PlaygroundFrame(afterMs: everyMs) { state, now in
                var printing = call
                printing.output = lines.prefix(count).joined(separator: "\n")
                return state.upsertPart(root, messageID, .tool(Self.tool(id, printing, .running, start: Self.started(state, root, messageID, id) ?? now)))
            })
        }
        frames.append(PlaygroundFrame(afterMs: everyMs * 2) { state, now in
            var done = call
            done.output = lines.joined(separator: "\n")
            let start = Self.started(state, root, messageID, id) ?? now
            return state.upsertPart(root, messageID, .tool(Self.tool(id, done, error == nil ? .completed : .error, start: start, end: now)))
        })
        steps.append(PlaygroundStep(label: label, frames: frames))
    }

    /// The todo list moves on: a `todowrite` call lands and the session's todos follow it.
    mutating func todos(_ label: String, _ items: [String], completed: Int, afterMs: Int64 = 600) {
        let id = nextPartID("t")
        let (root, messageID) = (root, messageID)
        let list = PlaygroundContent.todoList(items, completed: completed)
        let call = PlaygroundToolCall(
            name: "todowrite",
            title: "\(items.count - min(completed, items.count)) todos",
            input: ["todos": .array(list.map { todo in
                .dictionary([
                    "content": .string(todo.content),
                    "status": .string(Self.wireStatus(todo.status)),
                    "priority": .string(todo.priority),
                ])
            })],
            output: "\(items.count - min(completed, items.count)) todos"
        )
        step(label, afterMs: afterMs) { state, now in
            var next = state.upsertPart(root, messageID, .tool(Self.tool(id, call, .completed, start: now, end: now)))
            next.todos = list
            return next
        }
    }

    // MARK: - Pieces

    private mutating func nextPartID(_ kind: String) -> String {
        partCount += 1
        return "\(messageID)-\(kind)\(partCount)"
    }

    /// Streams `text` a few words a frame; `write` gets the text so far and whether it is the last frame.
    private mutating func stream(
        _ label: String,
        _ text: String,
        afterMs: Int64,
        write: @escaping (PlaygroundState, String, Int64, Bool) -> PlaygroundState
    ) {
        let words = PlaygroundScenarios.words(text)
        let perFrame = max(1, wordsPerFrame)
        let frameCount = max(1, (words.count + perFrame - 1) / perFrame)
        let frames = (0..<frameCount).map { index in
            let shown = PlaygroundScenarios.trimmingTrailingWhitespace(words.prefix((index + 1) * perFrame).joined())
            let last = index == frameCount - 1
            return PlaygroundFrame(afterMs: index == 0 ? afterMs : frameMs) { state, now in write(state, shown, now, last) }
        }
        steps.append(PlaygroundStep(label: label, frames: frames))
    }

    private static func tool(_ id: String, _ call: PlaygroundToolCall, _ status: ToolStatus, start: Int64, end: Int64? = nil) -> ToolPart {
        let settled = status == .completed || status == .error
        return ToolPart(
            id: id,
            toolName: call.name,
            status: status,
            title: call.title,
            error: status == .error ? call.error : nil,
            callID: "\(id)-call",
            input: call.input,
            output: settled || call.name == "bash" ? call.output : nil,
            metadata: settled ? call.metadata : nil,
            timeStartEpochMs: start,
            timeEndEpochMs: settled ? (end ?? start) : nil,
            images: settled ? call.images : []
        )
    }

    private static func wireStatus(_ status: SessionTodoStatus) -> String {
        switch status {
        case .pending: "pending"
        case .inProgress: "in_progress"
        case .completed: "completed"
        case .cancelled: "cancelled"
        }
    }

    private static func started(_ state: PlaygroundState, _ root: String, _ messageID: String, _ partID: String) -> Int64? {
        guard case let .tool(tool) = state.part(root, messageID, partID) else { return nil }
        return tool.timeStartEpochMs
    }
}

extension PlaygroundState {
    /// The part of `messageID` with `partID`, if it has landed.
    func part(_ sessionID: String, _ messageID: String, _ partID: String) -> MessagePart? {
        messages(sessionID).first { $0.id == messageID }?.parts.first { $0.playgroundPartID == partID }
    }
}
