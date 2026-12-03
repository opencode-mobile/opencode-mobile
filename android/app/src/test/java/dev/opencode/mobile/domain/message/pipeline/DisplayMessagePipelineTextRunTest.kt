package dev.opencode.mobile.domain.message

import dev.opencode.mobile.markdown.HighlightCoreHighlightingEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

/**
 * Finished text keeps its markdown while a later turn or text run streams: a reply split
 * into text runs by tools, and a reply whose finishing pass the next turn cancelled.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DisplayMessagePipelineTextRunTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val source = Channel<MessageListUpdate>(Channel.UNLIMITED)
    private val timeSource = TestTimeSource()
    private val pipeline =
        DisplayMessagePipeline(
            snapshotSource = { _, _ -> source.receiveAsFlow() },
            contentPreparer =
                MessageContentPreparer(HighlightCoreHighlightingEngine())
                    .apply { computationDispatcher = testDispatcher }
                    .asDisplayMessagePreparing(),
            timeSource = timeSource,
            delayMillis = { timeSource += it.milliseconds },
        )

    @Before
    fun clearDecorationCache() {
        BlockDecorationCache.clear()
    }

    @Test
    fun finishedTextRunKeepsMarkdownWhileALaterRunStreams() =
        runTest(testDispatcher) {
            val frames = collectFrames()
            val reply =
                assistant(
                    "a1",
                    MessagePart.Text(text = PLAN, id = "prt-plan"),
                    MessagePart.Tool(toolName = "read", status = ToolStatus.Completed, id = "prt-read"),
                    MessagePart.Text(text = "Checking **now**", id = "prt-now", isStreaming = true),
                )

            source.send(MessageListUpdate.Messages(listOf(reply)))
            advanceUntilIdle()

            val display = frames.last().single()
            val plan = display.textRunMarkdown[PresentationBlockId.mergedText(listOf("prt-plan"))]
            assertNotNull("the finished run has no markdown", plan?.document)
        }

    @Test
    fun replyFinishedInTheFrameThatStartsTheNextTurnStillRendersMarkdown() =
        runTest(testDispatcher) {
            val frames = collectFrames()
            source.send(
                MessageListUpdate.Messages(
                    listOf(assistant("a1", MessagePart.Text(text = "## Pl", id = "prt-a1", isStreaming = true))),
                ),
            )
            advanceUntilIdle()

            // The reply's last tokens and the next turn's first arrive together, so the pass that
            // finishes the reply never runs before the next streaming frame.
            source.send(
                MessageListUpdate.Messages(
                    listOf(
                        assistant("a1", MessagePart.Text(text = PLAN, id = "prt-a1")),
                        assistant("a2", MessagePart.Text(text = "Next", id = "prt-a2", isStreaming = true)),
                    ),
                ),
            )
            advanceUntilIdle()

            val finished = frames.last().first { it.id == "a1" }
            assertEquals(PLAN, finished.text)
            assertNotNull("the finished reply has no markdown", finished.renderedMarkdown)
        }

    private fun kotlinx.coroutines.test.TestScope.collectFrames(): MutableList<List<DisplayMessage>> {
        val frames = mutableListOf<List<DisplayMessage>>()
        backgroundScope.launch {
            pipeline.observeDisplayMessages("ses-1", null).collect { update ->
                if (update is DisplayMessageListUpdate.Messages) frames += update.messages
            }
        }
        return frames
    }

    private fun assistant(
        id: String,
        vararg parts: MessagePart,
    ): Message =
        Message(
            id = id,
            role = MessageRole.Assistant,
            text = parts.filterIsInstance<MessagePart.Text>().joinToString("\n") { it.text },
            parts = parts.toList(),
        )

    private companion object {
        const val PLAN = "## Plan\n**first**\n\n| Check | Result |\n| --- | --- |\n| Types | pass |"
    }
}
