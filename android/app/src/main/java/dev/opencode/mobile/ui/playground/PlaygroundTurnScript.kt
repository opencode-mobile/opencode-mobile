package dev.opencode.mobile.ui.playground

import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.domain.session.SessionTodoStatus
import dev.opencode.mobile.ui.playground.PlaygroundContent.ROOT_SESSION_ID
import dev.opencode.mobile.ui.playground.PlaygroundContent.WORKTREE
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * One tool call a [PlaygroundTurnScript] runs: what it shows while pending and running, and what
 * it settles with. [error] fails the call with that message.
 */
data class PlaygroundToolCall(
    val name: String,
    val title: String?,
    val input: JsonObject,
    val output: String? = null,
    val metadata: JsonObject? = null,
    val images: List<MessagePart.File> = emptyList(),
    val error: String? = null,
) {
    companion object {
        fun read(
            path: String,
            lines: List<String>,
        ) = PlaygroundToolCall(
            name = "read",
            title = path,
            input = buildJsonObject { put("filePath", "$WORKTREE/$path") },
            output = lines.mapIndexed { index, line -> "${index + 1}\t$line" }.joinToString("\n"),
        )

        fun grep(
            pattern: String,
            path: String = "src",
            matches: List<String>,
        ) = PlaygroundToolCall(
            name = "grep",
            title = pattern,
            input =
                buildJsonObject {
                    put("pattern", pattern)
                    put("path", "$WORKTREE/$path")
                },
            output = "Found ${matches.size} matches\n" + matches.joinToString("\n"),
        )

        fun glob(
            pattern: String,
            files: List<String>,
        ) = PlaygroundToolCall(
            name = "glob",
            title = pattern,
            input = buildJsonObject { put("pattern", pattern) },
            output = files.joinToString("\n") { "$WORKTREE/$it" },
        )

        /** An edit with its unified diff; the counts come from the patch's `+` and `-` lines. */
        fun edit(
            path: String,
            patch: String,
        ): PlaygroundToolCall {
            val lines = patch.split("\n")
            val added = lines.filter { it.startsWith("+") && !it.startsWith("+++") }.map { it.drop(1) }
            val removed = lines.filter { it.startsWith("-") && !it.startsWith("---") }.map { it.drop(1) }
            return PlaygroundToolCall(
                name = "edit",
                title = path,
                input =
                    buildJsonObject {
                        put("filePath", "$WORKTREE/$path")
                        put("oldString", removed.joinToString("\n"))
                        put("newString", added.joinToString("\n"))
                    },
                output = "Edit applied successfully.",
                metadata =
                    buildJsonObject {
                        putJsonObject("filediff") {
                            put("file", "$WORKTREE/$path")
                            put("patch", patch)
                            put("additions", added.size)
                            put("deletions", removed.size)
                        }
                    },
            )
        }

        fun write(
            path: String,
            content: String,
        ) = PlaygroundToolCall(
            name = "write",
            title = path,
            input =
                buildJsonObject {
                    put("filePath", "$WORKTREE/$path")
                    put("content", content)
                },
            output = "Wrote file successfully.",
        )

        fun fetch(
            url: String,
            output: String,
        ) = PlaygroundToolCall(
            name = "webfetch",
            title = url,
            input =
                buildJsonObject {
                    put("url", url)
                    put("format", "markdown")
                },
            output = output,
        )

        /** A browser screenshot tool that returns [images]. */
        fun screenshot(
            title: String,
            url: String,
            images: List<MessagePart.File>,
        ) = PlaygroundToolCall(
            name = "screenshot",
            title = title,
            input =
                buildJsonObject {
                    put("url", url)
                    put("fullPage", false)
                },
            output = "Captured ${images.size} screenshot${if (images.size == 1) "" else "s"}.",
            images = images,
        )
    }
}

/**
 * Builds one long assistant turn as playground steps, beat by beat: reasoning and replies stream a
 * few words a frame, tool calls go pending → running → done one at a time, a command prints its
 * output line by line, the todo list moves on. Every beat changes the reply [messageId].
 */
class PlaygroundTurnScript(
    val messageId: String,
) {
    private val _steps = mutableListOf<PlaygroundStep>()
    val steps: List<PlaygroundStep> get() = _steps

    /** Words a streaming frame adds, and the time between frames. */
    var wordsPerFrame = 2
    var frameMs = 100L

    private var partCount = 0

    /** A step of its own, for anything the beats do not cover. */
    fun step(
        label: String,
        afterMs: Long,
        apply: (PlaygroundState, Long) -> PlaygroundState,
    ) {
        _steps += PlaygroundStep(afterMs, label, apply)
    }

    /** Reasoning streams in and closes with its last frame. */
    fun think(
        label: String,
        text: String,
        afterMs: Long = 600,
    ) {
        val id = nextPartId("r")
        stream(label, text, afterMs) { state, shown, now, last ->
            val started = (state.part(messageId, id) as? MessagePart.Reasoning)?.timeStartEpochMs ?: now
            state.upsertPart(
                ROOT_SESSION_ID,
                messageId,
                MessagePart.Reasoning(
                    text = shown,
                    isStreaming = !last,
                    id = id,
                    timeStartEpochMs = started,
                    timeEndEpochMs = if (last) now else null,
                ),
            )
        }
    }

    /** A reply paragraph streams in as a new text part, settled by its last frame. */
    fun say(
        label: String,
        text: String,
        afterMs: Long = 500,
    ) {
        val id = nextPartId("x")
        stream(label, text, afterMs) { state, shown, _, last ->
            state.upsertPart(ROOT_SESSION_ID, messageId, PlaygroundContent.text(id, shown, streaming = !last))
        }
    }

    /** Pictures in the reply, between paragraphs. */
    fun attach(
        label: String,
        files: List<MessagePart.File>,
        afterMs: Long = 600,
    ) = step(label, afterMs) { state, _ -> files.fold(state) { acc, file -> acc.upsertPart(ROOT_SESSION_ID, messageId, file) } }

    /** The calls show pending together, start together, then finish one by one [finishEveryMs] apart. */
    fun tools(
        label: String,
        calls: List<PlaygroundToolCall>,
        afterMs: Long = 500,
        startMs: Long = 450,
        finishEveryMs: Long = 800,
    ) {
        val ids = calls.map { nextPartId("t") }
        val frames =
            mutableListOf(
                PlaygroundFrame(afterMs) { state, now ->
                    ids
                        .zip(
                            calls,
                        ).fold(
                            state,
                        ) { acc, (id, call) -> acc.upsertPart(ROOT_SESSION_ID, messageId, tool(id, call, ToolStatus.Pending, now)) }
                },
                PlaygroundFrame(startMs) { state, now ->
                    ids.zip(calls).fold(state) { acc, (id, call) ->
                        acc.upsertPart(ROOT_SESSION_ID, messageId, tool(id, call, ToolStatus.Running, acc.started(id) ?: now))
                    }
                },
            )
        ids.zip(calls).forEach { (id, call) ->
            frames +=
                PlaygroundFrame(finishEveryMs) { state, now ->
                    val status = if (call.error == null) ToolStatus.Completed else ToolStatus.Error
                    state.upsertPart(ROOT_SESSION_ID, messageId, tool(id, call, status, state.started(id) ?: now, now))
                }
        }
        _steps += PlaygroundStep(label, frames)
    }

    /** A command that prints [lines] one at a time while it runs, then exits; [error] fails it. */
    fun command(
        label: String,
        command: String,
        lines: List<String>,
        afterMs: Long = 500,
        everyMs: Long = 280,
        error: String? = null,
    ) {
        val id = nextPartId("t")
        val call =
            PlaygroundToolCall(
                name = "bash",
                title = null,
                input =
                    buildJsonObject {
                        put("command", command)
                        put("description", "Run $command")
                    },
                error = error,
            )
        val frames =
            mutableListOf(
                PlaygroundFrame(
                    afterMs,
                ) { state, now -> state.upsertPart(ROOT_SESSION_ID, messageId, tool(id, call, ToolStatus.Running, now)) },
            )
        for (count in 1..lines.size) {
            frames +=
                PlaygroundFrame(everyMs) { state, now ->
                    val printing = call.copy(output = lines.take(count).joinToString("\n"))
                    state.upsertPart(ROOT_SESSION_ID, messageId, tool(id, printing, ToolStatus.Running, state.started(id) ?: now))
                }
        }
        frames +=
            PlaygroundFrame(everyMs * 2) { state, now ->
                val done = call.copy(output = lines.joinToString("\n"))
                val status = if (error == null) ToolStatus.Completed else ToolStatus.Error
                state.upsertPart(ROOT_SESSION_ID, messageId, tool(id, done, status, state.started(id) ?: now, now))
            }
        _steps += PlaygroundStep(label, frames)
    }

    /** The todo list moves on: a `todowrite` call lands and the session's todos follow it. */
    fun todos(
        label: String,
        items: List<String>,
        completed: Int,
        afterMs: Long = 600,
    ) {
        val id = nextPartId("t")
        val list = PlaygroundContent.todoList(items, completed)
        val remaining = items.size - completed.coerceAtMost(items.size)
        val call =
            PlaygroundToolCall(
                name = "todowrite",
                title = "$remaining todos",
                input =
                    buildJsonObject {
                        put(
                            "todos",
                            buildJsonArray {
                                list.forEach { todo ->
                                    add(
                                        buildJsonObject {
                                            put("content", todo.content)
                                            put("status", wireStatus(todo.status))
                                            put("priority", todo.priority)
                                        },
                                    )
                                }
                            },
                        )
                    },
                output = "$remaining todos",
            )
        step(label, afterMs) { state, now ->
            state.upsertPart(ROOT_SESSION_ID, messageId, tool(id, call, ToolStatus.Completed, now, now)).copy(todos = list)
        }
    }

    private fun nextPartId(kind: String): String {
        partCount += 1
        return "$messageId-$kind$partCount"
    }

    /** Streams [text] a few words a frame; [write] gets the text so far and whether it is the last frame. */
    private fun stream(
        label: String,
        text: String,
        afterMs: Long,
        write: (state: PlaygroundState, shown: String, now: Long, last: Boolean) -> PlaygroundState,
    ) {
        val words = PlaygroundScenarios.words(text)
        val perFrame = wordsPerFrame.coerceAtLeast(1)
        val frameCount = ((words.size + perFrame - 1) / perFrame).coerceAtLeast(1)
        val frames =
            (0 until frameCount).map { index ->
                val shown = words.take((index + 1) * perFrame).joinToString("").trimEnd()
                val last = index == frameCount - 1
                PlaygroundFrame(if (index == 0) afterMs else frameMs) { state, now -> write(state, shown, now, last) }
            }
        _steps += PlaygroundStep(label, frames)
    }

    private fun PlaygroundState.part(
        messageId: String,
        partId: String,
    ): MessagePart? =
        messages(ROOT_SESSION_ID)
            .firstOrNull { it.id == messageId }
            ?.parts
            ?.firstOrNull { it.playgroundPartId == partId }

    private fun PlaygroundState.started(partId: String): Long? = (part(messageId, partId) as? MessagePart.Tool)?.timeStartEpochMs

    private fun tool(
        id: String,
        call: PlaygroundToolCall,
        status: ToolStatus,
        startMs: Long,
        endMs: Long? = null,
    ): MessagePart.Tool {
        val settled = status == ToolStatus.Completed || status == ToolStatus.Error
        return MessagePart.Tool(
            toolName = call.name,
            status = status,
            title = call.title,
            error = if (status == ToolStatus.Error) call.error else null,
            callId = "$id-call",
            input = call.input,
            output = if (settled || call.name == "bash") call.output else null,
            metadata = if (settled) call.metadata else null,
            id = id,
            timeStartEpochMs = startMs,
            timeEndEpochMs = if (settled) endMs ?: startMs else null,
            images = if (settled) call.images else emptyList(),
        )
    }

    private fun wireStatus(status: SessionTodoStatus): String =
        when (status) {
            SessionTodoStatus.Pending -> "pending"
            SessionTodoStatus.InProgress -> "in_progress"
            SessionTodoStatus.Completed -> "completed"
            SessionTodoStatus.Cancelled -> "cancelled"
        }
}
