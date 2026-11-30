package dev.opencode.mobile.domain.message

import dev.opencode.mobile.data.remote.dto.MessageDto
import dev.opencode.mobile.data.remote.dto.MessageInfoDto
import dev.opencode.mobile.data.remote.dto.MessagePartDto
import dev.opencode.mobile.data.remote.dto.V2InboxItemDto
import dev.opencode.mobile.data.remote.dto.V2InboxUserPayloadDto
import dev.opencode.mobile.domain.agent.AgentMention
import dev.opencode.mobile.domain.agent.FileMention
import dev.opencode.mobile.domain.agent.SkillMention
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageDomainAdapterTest {
    private val adapter = MessageDomainAdapter()
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun toMessage_mapsUserTextParts() {
        val dto =
            MessageDto(
                info =
                    MessageInfoDto(
                        id = "msg-1",
                        sessionId = "ses-1",
                        role = "user",
                        agent = "build",
                        model = null,
                        time = null,
                    ),
                parts = listOf(MessagePartDto(type = "text", text = "Hello")),
            )

        val message = adapter.toMessage(dto)

        assertEquals(MessageRole.User, message.role)
        assertEquals("Hello", message.text)
        assertEquals("build", message.mode)
    }

    @Test
    fun toMessage_toolPartsLeaveTextEmpty() {
        val raw =
            """
            {
              "info": { "id": "msg-2", "role": "assistant" },
              "parts": [
                { "type": "tool", "tool": "glob" }
              ]
            }
            """.trimIndent()

        val dto = json.decodeFromString<MessageDto>(raw)
        val message = adapter.toMessage(dto)

        assertEquals(MessageRole.Assistant, message.role)
        assertEquals("", message.text)
        val tool = message.parts.single() as MessagePart.Tool
        assertEquals(ToolStatus.Pending, tool.status)
        assertEquals("glob", tool.toolName)
    }

    @Test
    fun toMessage_mapsV2ToolNameWhenToolFieldAbsent() {
        val raw =
            """
            {
              "info": { "id": "msg-2", "role": "assistant" },
              "parts": [
                { "type": "tool", "name": "websearch", "state": { "status": "completed" } }
              ]
            }
            """.trimIndent()

        val dto = json.decodeFromString<MessageDto>(raw)
        val message = adapter.toMessage(dto)
        val tool = message.parts.single() as MessagePart.Tool
        assertEquals("websearch", tool.toolName)
        assertEquals(ToolStatus.Completed, tool.status)
    }

    @Test
    fun toMessage_mapsAssistantErrorWhenPartsEmpty() {
        val raw =
            """
            {
              "info": {
                "id": "msg-3",
                "role": "assistant",
                "error": {
                  "name": "APIError",
                  "data": {
                    "message": "Forbidden: unauthorized: not licensed to use Copilot",
                    "statusCode": 403
                  }
                }
              },
              "parts": []
            }
            """.trimIndent()

        val dto = json.decodeFromString<MessageDto>(raw)
        val message = adapter.toMessage(dto)

        assertEquals(MessageRole.Assistant, message.role)
        assertEquals("", message.text)
        assertEquals("APIError", message.failure?.type)
        assertEquals("HTTP 403 · Forbidden: unauthorized: not licensed to use Copilot", message.failure?.line())
        assertNull(message.failure?.providerBody)
    }

    @Test
    fun sendRequests_carryClientMessageId() {
        val options = PromptSendOptions(text = "Hello", messageId = "msg_client")

        assertEquals("msg_client", adapter.toSendRequest(options).messageId)
        assertEquals("msg_client", adapter.toV2PromptRequest(options).id)
        assertEquals(null, adapter.toV2PromptRequest(PromptSendOptions(text = "Hello")).id)
    }

    @Test
    fun toSendRequest_includesModelAndNonDefaultVariant() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "Hello",
                    model = PromptModelSelection(providerId = "anthropic", modelId = "claude-sonnet"),
                    variant = "high",
                ),
            )

        assertEquals(listOf("Hello"), body.parts.map { it.text })
        assertEquals("anthropic", body.model?.providerId)
        assertEquals("claude-sonnet", body.model?.modelId)
        assertEquals("high", body.variant)
    }

    @Test
    fun toSendRequest_omitsDefaultVariant() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "Hello",
                    model = PromptModelSelection(providerId = "anthropic", modelId = "claude-sonnet"),
                    variant = null,
                ),
            )

        assertEquals("anthropic", body.model?.providerId)
        assertEquals(null, body.variant)
    }

    @Test
    fun toSendRequest_mapsModeToAgent() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "Hello",
                    model = PromptModelSelection(providerId = "anthropic", modelId = "claude-sonnet"),
                    mode = "plan",
                ),
            )

        assertEquals("plan", body.agent)
    }

    @Test
    fun toSendRequest_omitsModeWhenNull() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "Hello",
                    model = PromptModelSelection(providerId = "anthropic", modelId = "claude-sonnet"),
                ),
            )

        assertEquals(null, body.agent)
    }

    @Test
    fun toSendRequest_mapsTextAndAttachmentsToPromptParts() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "Describe these",
                    attachments =
                        listOf(
                            Attachment(
                                id = "attachment-1",
                                filename = "photo.png",
                                mime = "image/png",
                                kind = AttachmentKind.Image,
                                dataUrl = "data:image/png;base64,AA==",
                                byteCount = 1,
                            ),
                            Attachment(
                                id = "attachment-2",
                                filename = "notes.txt",
                                mime = "text/plain",
                                kind = AttachmentKind.Text,
                                dataUrl = "data:text/plain;base64,SGk=",
                                byteCount = 2,
                            ),
                        ),
                ),
            )

        assertEquals(listOf("text", "file", "file"), body.parts.map { it.type })
        assertEquals("Describe these", body.parts[0].text)
        assertEquals("image/png", body.parts[1].mime)
        assertEquals("data:image/png;base64,AA==", body.parts[1].url)
        assertEquals("photo.png", body.parts[1].filename)
    }

    @Test
    fun toSendRequest_allowsAttachmentOnlyPrompt() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "",
                    attachments =
                        listOf(
                            Attachment(
                                id = "attachment-1",
                                filename = "brief.pdf",
                                mime = "application/pdf",
                                kind = AttachmentKind.Pdf,
                                dataUrl = "data:application/pdf;base64,AA==",
                                byteCount = 1,
                            ),
                        ),
                ),
            )

        assertEquals(listOf("file"), body.parts.map { it.type })
        assertEquals("brief.pdf", body.parts.single().filename)
    }

    @Test
    fun toSendRequest_includesStructuredAgentPartsForMentions() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "@explore please",
                    agentMentions =
                        listOf(
                            AgentMention(id = "m1", name = "explore", start = 0, end = 8),
                        ),
                    mode = "build",
                ),
            )

        assertEquals(listOf("text", "agent"), body.parts.map { it.type })
        assertEquals("@explore please", body.parts[0].text)
        assertEquals("explore", body.parts[1].name)
        assertEquals("@explore", body.parts[1].source?.value)
        assertEquals(0, body.parts[1].source?.start)
        assertEquals(8, body.parts[1].source?.end)
        assertEquals("build", body.agent)
    }

    @Test
    fun toSendRequest_includesFileReferencePartsWithoutAttachmentBytes() {
        val body =
            adapter.toSendRequest(
                PromptSendOptions(
                    text = "see @src/App.kt",
                    fileMentions = listOf(FileMention(id = "f1", path = "src/App.kt", start = 4, end = 15)),
                    worktree = "/repo",
                    attachments =
                        listOf(
                            Attachment(
                                id = "attachment-1",
                                filename = "notes.txt",
                                mime = "text/plain",
                                kind = AttachmentKind.Text,
                                dataUrl = "data:text/plain;base64,SGk=",
                                byteCount = 2,
                            ),
                        ),
                ),
            )
        assertEquals(listOf("text", "file", "file"), body.parts.map { it.type })
        val reference = body.parts[1]
        assertEquals("file:///repo/src/App.kt", reference.url)
        assertEquals("App.kt", reference.filename)
        assertEquals("text/plain", reference.mime)
        assertEquals("src/App.kt", reference.fileSource?.path)
        assertEquals("@src/App.kt", reference.fileSource?.value)
        assertEquals(4, reference.fileSource?.start)
        assertEquals(15, reference.fileSource?.end)
        assertEquals(null, reference.source)
        assertEquals("data:text/plain;base64,SGk=", body.parts[2].url)
        assertEquals(null, body.parts[2].fileSource)
    }

    @Test
    fun toV2PromptRequest_appendsFileMentionsAfterAttachments() {
        val body =
            adapter.toV2PromptRequest(
                PromptSendOptions(
                    text = "see @src/App.kt",
                    fileMentions = listOf(FileMention(id = "f1", path = "src/App.kt", start = 4, end = 15)),
                    worktree = "/repo",
                    attachments =
                        listOf(
                            Attachment(
                                id = "attachment-1",
                                filename = "notes.txt",
                                mime = "text/plain",
                                kind = AttachmentKind.Text,
                                dataUrl = "data:text/plain;base64,SGk=",
                                byteCount = 2,
                            ),
                        ),
                ),
            )
        assertEquals("data:text/plain;base64,SGk=", body.files?.single()?.uri)
        val mention = body.fileMentions?.single()
        assertEquals("file:///repo/src/App.kt", mention?.uri)
        assertEquals("App.kt", mention?.name)
        assertEquals("@src/App.kt", mention?.mention?.text)
        assertEquals(4, mention?.mention?.start)
        assertEquals(15, mention?.mention?.end)
    }

    @Test
    fun toV2PromptRequest_mapsTextFilesAndAgents() {
        val body =
            adapter.toV2PromptRequest(
                PromptSendOptions(
                    text = "@explore please",
                    attachments =
                        listOf(
                            Attachment(
                                id = "attachment-1",
                                filename = "notes.txt",
                                mime = "text/plain",
                                kind = AttachmentKind.Text,
                                dataUrl = "data:text/plain;base64,SGk=",
                                byteCount = 2,
                            ),
                        ),
                    agentMentions =
                        listOf(
                            AgentMention(id = "m1", name = "explore", start = 0, end = 8),
                        ),
                    mode = "build",
                ),
            )

        assertEquals("@explore please", body.text)
        assertEquals("steer", body.delivery)
        assertEquals("data:text/plain;base64,SGk=", body.files?.single()?.uri)
        assertEquals("notes.txt", body.files?.single()?.name)
        assertEquals("text/plain", body.files?.single()?.mime)
        assertEquals("explore", body.agents?.single()?.name)
        assertEquals(null, body.skills)
        assertEquals(
            "@explore",
            body.agents
                ?.single()
                ?.mention
                ?.text,
        )
    }

    @Test
    fun toV2PromptRequest_mapsSkillMentionsDedupedWithOffsets() {
        val body =
            adapter.toV2PromptRequest(
                PromptSendOptions(
                    text = "/OpenCode check /OpenCode the /tdd error",
                    skillMentions =
                        listOf(
                            SkillMention(id = "s1", skillId = "opencode", name = "OpenCode", start = 0, end = 9),
                            SkillMention(id = "s2", skillId = "opencode", name = "OpenCode", start = 16, end = 25),
                            SkillMention(id = "s3", skillId = "tdd", name = "tdd", start = 30, end = 34),
                            SkillMention(id = "s4", skillId = "stale", name = "stale", start = 35, end = 40),
                        ),
                ),
            )
        assertEquals("/OpenCode check /OpenCode the /tdd error", body.text)
        val skills = body.skills.orEmpty()
        assertEquals(listOf("opencode", "tdd"), skills.map { it.id })
        val first = skills.first().mention
        assertEquals(0, first?.start)
        assertEquals(9, first?.end)
        assertEquals("/OpenCode", first?.text)
        assertEquals("/tdd", skills.last().mention?.text)
    }

    @Test
    fun projectV2_userSkillsRoundTripIntoSkillMentions() {
        val message =
            projectV2(
                """
                [
                  {
                    "id":"msg_user",
                    "type":"user",
                    "text":"/tdd the login flow",
                    "skills":[{"id":"tdd","name":"tdd","mention":{"start":0,"end":4,"text":"/tdd"}},{"id":"bare"}],
                    "time":{"created":1}
                  }
                ]
                """,
            ).single()

        assertEquals(listOf("tdd", "bare"), message.promptSkills.map { it.id })
        assertEquals("tdd", message.promptSkills[0].name)
        assertEquals(0, message.promptSkills[0].mentionStart)
        assertEquals(4, message.promptSkills[0].mentionEnd)
        assertEquals("bare", message.promptSkills[1].name)
        assertEquals(null, message.promptSkills[1].mentionStart)
        assertEquals("/tdd the login flow".length + "/tdd".length, message.contextEstimate.userCharacters)
    }

    @Test
    fun toV2SwitchModelRequest_mapsProviderModelAndVariant() {
        val body =
            adapter.toV2SwitchModelRequest(
                PromptSendOptions(
                    text = "Hello",
                    model = PromptModelSelection(providerId = "anthropic", modelId = "claude-sonnet"),
                    variant = "high",
                ),
            )

        assertEquals("claude-sonnet", body?.model?.id)
        assertEquals("anthropic", body?.model?.providerId)
        assertEquals("high", body?.model?.variant)
    }

    @Test
    fun compactToolLabel_pending_returnsHourglass() {
        assertEquals(
            "\u231B webfetch",
            adapter.compactToolLabel(MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Pending)),
        )
    }

    @Test
    fun compactToolLabel_runningWithoutTitle_returnsHourglassWithName() {
        assertEquals(
            "\u23F3 webfetch",
            adapter.compactToolLabel(MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Running)),
        )
    }

    @Test
    fun compactToolLabel_runningWithTitle_returnsHourglassWithTitle() {
        assertEquals(
            "\u23F3 Searching...",
            adapter.compactToolLabel(
                MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Running, title = "Searching..."),
            ),
        )
    }

    @Test
    fun compactToolLabel_completed_returnsCheckmark() {
        assertEquals(
            "\u2713 webfetch",
            adapter.compactToolLabel(MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Completed)),
        )
    }

    @Test
    fun compactToolLabel_errorWithoutMessage_returnsCrossWithDefault() {
        assertEquals(
            "\u2715 webfetch: failed",
            adapter.compactToolLabel(MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Error)),
        )
    }

    @Test
    fun compactToolLabel_errorWithMessage_returnsCrossWithMessage() {
        assertEquals(
            "\u2715 webfetch: timeout",
            adapter.compactToolLabel(
                MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Error, error = "timeout"),
            ),
        )
    }

    @Test
    fun toToolStatus_missingOrUnrecognized_mapsToPending() {
        assertEquals(ToolStatus.Pending, adapter.toToolStatus(null))
        assertEquals(ToolStatus.Pending, adapter.toToolStatus("unknown"))
        assertEquals(ToolStatus.Pending, adapter.toToolStatus(""))
    }

    @Test
    fun toMessagePart_textType_returnsTextPart() {
        val dto = MessagePartDto(id = "prt-1", type = "text", text = "Hello")
        val part = adapter.toMessagePart(dto)
        assertTrue(part is MessagePart.Text)
        assertEquals("Hello", (part as MessagePart.Text).text)
        assertFalse(part.isStreaming)
        assertFalse(part.isSynthetic)
        assertFalse(part.isIgnored)
        assertEquals("prt-1", part.id)
    }

    @Test
    fun toMessagePart_textType_mapsSyntheticAndIgnoredFlags() {
        val dto =
            MessagePartDto(
                id = "prt-1",
                type = "text",
                text = "file body",
                synthetic = true,
                ignored = true,
            )
        val part = adapter.toMessagePart(dto) as MessagePart.Text
        assertTrue(part.isSynthetic)
        assertTrue(part.isIgnored)
        assertFalse(part.isDisplayable)
    }

    @Test
    fun toMessagePart_reasoningType_returnsReasoningPart() {
        val dto = MessagePartDto(id = "prt-1", type = "reasoning", text = "thinking...")
        val part = adapter.toMessagePart(dto)
        assertTrue(part is MessagePart.Reasoning)
        assertEquals("thinking...", (part as MessagePart.Reasoning).text)
        assertEquals("prt-1", part.id)
    }

    @Test
    fun toMessagePart_toolType_returnsStructuredToolPart() {
        val state = buildJsonObject { put("status", "completed") }
        val dto =
            MessagePartDto(
                id = "prt-1",
                type = "tool",
                tool = "webfetch",
                callId = "call-1",
                state = state,
            )
        val part = adapter.toMessagePart(dto)
        assertTrue(part is MessagePart.Tool)
        val tool = part as MessagePart.Tool
        assertEquals("webfetch", tool.toolName)
        assertEquals(ToolStatus.Completed, tool.status)
        assertEquals("prt-1", tool.id)
        assertEquals("call-1", tool.callId)
        assertNull(tool.title)
        assertNull(tool.error)
        assertEquals("\u2713 webfetch", adapter.compactToolLabel(tool))
    }

    @Test
    fun toMessagePart_missingToolState_mapsPending() {
        val dto = MessagePartDto(id = "prt-1", type = "tool", tool = "glob")
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals(ToolStatus.Pending, tool.status)
        assertEquals("\u231B glob", adapter.compactToolLabel(tool))
    }

    @Test
    fun toMessagePart_unknownStatus_mapsPending() {
        val state = buildJsonObject { put("status", "unknown") }
        val dto = MessagePartDto(id = "prt-1", type = "tool", tool = "webfetch", state = state)
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals(ToolStatus.Pending, tool.status)
        assertEquals("\u231B webfetch", adapter.compactToolLabel(tool))
    }

    @Test
    fun toMessagePart_runningWithTitleAndInput() {
        val state =
            buildJsonObject {
                put("status", "running")
                put("title", "Searching...")
                put("input", buildJsonObject { put("query", "opencode") })
            }
        val dto = MessagePartDto(id = "prt-1", type = "tool", tool = "websearch", state = state)
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals(ToolStatus.Running, tool.status)
        assertEquals("Searching...", tool.title)
        assertEquals(
            "opencode",
            tool.input
                ?.get("query")
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals("\u23F3 Searching...", adapter.compactToolLabel(tool))
    }

    @Test
    fun toMessagePart_runningMapsTimeStart() {
        val state =
            buildJsonObject {
                put("status", "running")
                put(
                    "time",
                    buildJsonObject {
                        put("start", 1_710_000_000_000)
                    },
                )
            }
        val dto = MessagePartDto(id = "prt-1", type = "tool", tool = "task", state = state)
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals(1_710_000_000_000, tool.timeStartEpochMs)
        assertEquals(null, tool.timeEndEpochMs)
    }

    @Test
    fun toMessagePart_completedMapsTimeEnd() {
        val state =
            buildJsonObject {
                put("status", "completed")
                put(
                    "time",
                    buildJsonObject {
                        put("start", 1_710_000_000_000)
                        put("end", 1_710_000_045_000)
                    },
                )
            }
        val dto = MessagePartDto(id = "prt-1", type = "tool", tool = "task", state = state)
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals(1_710_000_045_000, tool.timeEndEpochMs)
    }

    @Test
    fun toMessagePart_errorPreservesErrorText() {
        val state =
            buildJsonObject {
                put("status", "error")
                put("error", "timeout")
            }
        val dto = MessagePartDto(id = "prt-1", type = "tool", tool = "webfetch", state = state)
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals(ToolStatus.Error, tool.status)
        assertEquals("timeout", tool.error)
        assertEquals("\u2715 webfetch: timeout", adapter.compactToolLabel(tool))
    }

    @Test
    fun toMessagePart_completedEdit_preservesMetadataWhileCompactLabelStaysSimple() {
        val state =
            buildJsonObject {
                put("status", "completed")
                put("title", "src/Main.kt")
                put("output", "edited")
                put(
                    "metadata",
                    buildJsonObject {
                        put(
                            "filediff",
                            buildJsonObject {
                                put("file", "src/Main.kt")
                                put("additions", 3)
                                put("deletions", 1)
                            },
                        )
                    },
                )
            }
        val dto =
            MessagePartDto(
                id = "prt-1",
                type = "tool",
                tool = "edit",
                callId = "call-edit-1",
                state = state,
            )
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals("edit", tool.toolName)
        assertEquals(ToolStatus.Completed, tool.status)
        assertEquals("src/Main.kt", tool.title)
        assertEquals("edited", tool.output)
        assertEquals("call-edit-1", tool.callId)
        val filediff = tool.metadata?.get("filediff")?.jsonObject
        assertEquals("src/Main.kt", filediff?.get("file")?.jsonPrimitive?.content)
        assertEquals(3, filediff?.get("additions")?.jsonPrimitive?.int)
        assertEquals(1, filediff?.get("deletions")?.jsonPrimitive?.int)
        assertEquals("\u2713 edit", adapter.compactToolLabel(tool))
    }

    @Test
    fun toMessagePart_hiddenTypes_returnNull() {
        val hiddenTypes = listOf("step-start", "step-finish", "agent", "subtask", "retry", "snapshot", "patch")
        for (type in hiddenTypes) {
            val dto = MessagePartDto(id = "prt-1", type = type)
            assertNull("$type should return null", adapter.toMessagePart(dto))
        }
    }

    @Test
    fun toMessagePart_compaction_returnsCompactionPart() {
        val dto = MessagePartDto(id = "prt-c", type = "compaction", auto = true)
        val part = adapter.toMessagePart(dto) as MessagePart.Compaction
        assertEquals("prt-c", part.id)
        assertTrue(part.auto)
    }

    @Test
    fun toMessagePart_textTypeMissingText_returnsNull() {
        val dto = MessagePartDto(id = "prt-1", type = "text")
        assertNull(adapter.toMessagePart(dto))
    }

    @Test
    fun toMessagePart_toolTypeMissingTool_returnsNamelessTool() {
        val dto = MessagePartDto(id = "prt-1", type = "tool")
        val tool = adapter.toMessagePart(dto) as MessagePart.Tool
        assertEquals("", tool.toolName)
        assertEquals("prt-1", tool.id)
    }

    @Test
    fun toMessagePart_dataUrlFile_returnsFilePart() {
        val dto =
            MessagePartDto(
                id = "prt-file",
                type = "file",
                mime = "image/png",
                url = "data:image/png;base64,AA==",
                filename = "photo.png",
            )

        val file = adapter.toMessagePart(dto) as MessagePart.File

        assertEquals("prt-file", file.id)
        assertEquals("photo.png", file.filename)
        assertEquals(AttachmentKind.Image, file.kind)
        assertEquals("data:image/png;base64,AA==", file.dataUrl)
    }

    @Test
    fun toMessagePart_dataUrlFileWithoutMime_infersMime() {
        val dto =
            MessagePartDto(
                id = "prt-file",
                type = "file",
                filename = "Photo 1.jpeg",
                url = "data:image/jpeg;base64,AA==",
            )

        val file = adapter.toMessagePart(dto) as MessagePart.File

        assertEquals("Photo 1.jpeg", file.filename)
        assertEquals("image/jpeg", file.mime)
        assertEquals(AttachmentKind.Image, file.kind)
        assertEquals("data:image/jpeg;base64,AA==", file.dataUrl)
    }

    @Test
    fun toMessagePart_nonDataUrlFile_returnsNull() {
        val dto = MessagePartDto(type = "file", mime = "text/plain", url = "file:///repo/readme.txt", filename = "readme.txt")

        assertNull(adapter.toMessagePart(dto))
    }

    @Test
    fun toMessagePart_fileWithoutUrl_keepsImagePlaceholder() {
        val dto =
            MessagePartDto(
                id = "prt-file",
                type = "file",
                mime = "image/jpeg",
                filename = "Photo 1.jpeg",
            )

        val file = adapter.toMessagePart(dto) as MessagePart.File

        assertEquals("prt-file", file.id)
        assertEquals("Photo 1.jpeg", file.filename)
        assertEquals("image/jpeg", file.mime)
        assertEquals(AttachmentKind.Image, file.kind)
        assertEquals("", file.dataUrl)
    }

    @Test
    fun toMessagePart_fileWithoutUrlOrMime_infersImageFromFilename() {
        val dto =
            MessagePartDto(
                id = "prt-file",
                type = "file",
                filename = "Photo 1.jpeg",
            )

        val file = adapter.toMessagePart(dto) as MessagePart.File

        assertEquals("image/jpeg", file.mime)
        assertEquals(AttachmentKind.Image, file.kind)
        assertEquals("", file.dataUrl)
    }

    @Test
    fun toMessagePart_dataUrlMimeHeaderMismatch_returnsNull() {
        val dto =
            MessagePartDto(
                type = "file",
                mime = "image/png",
                url = "data:image/jpeg;base64,AA==",
                filename = "photo.png",
            )

        assertNull(adapter.toMessagePart(dto))
    }

    @Test
    fun toMessagePart_malformedDataUrlHeader_returnsNull() {
        val dto =
            MessagePartDto(
                type = "file",
                mime = "image/png",
                url = "data:image/png,AA==",
                filename = "photo.png",
            )

        assertNull(adapter.toMessagePart(dto))
    }

    @Test
    fun toMessagePart_invalidBase64_returnsNull() {
        val dto =
            MessagePartDto(
                type = "file",
                mime = "text/plain",
                url = "data:text/plain;base64,not base64!",
                filename = "notes.txt",
            )

        assertNull(adapter.toMessagePart(dto))
    }

    @Test
    fun toMessagePart_unsupportedDataUrlKind_returnsNull() {
        val dto =
            MessagePartDto(
                type = "file",
                mime = "application/zip",
                url = "data:application/zip;base64,AA==",
                filename = "archive.zip",
            )

        assertNull(adapter.toMessagePart(dto))
    }

    @Test
    fun toMessagePart_missingId_usesDataUrlAsStableIdentity() {
        val dataUrl = "data:text/plain;base64,SGk="
        val dto = MessagePartDto(type = "file", mime = "text/plain", url = dataUrl, filename = "notes.txt")

        val file = adapter.toMessagePart(dto) as MessagePart.File

        assertEquals(dataUrl, file.id)
    }

    @Test
    fun flattenedText_singleTextPart() {
        val parts = listOf<MessagePart>(MessagePart.Text("Hello"))
        assertEquals("Hello", adapter.flattenedText(parts))
    }

    @Test
    fun flattenedText_multipleTextPartsJoinedByNewline() {
        val parts = listOf<MessagePart>(MessagePart.Text("First"), MessagePart.Text("Second"))
        assertEquals("First\nSecond", adapter.flattenedText(parts))
    }

    @Test
    fun flattenedText_textAndToolParts_isTextOnly() {
        val parts =
            listOf<MessagePart>(
                MessagePart.Text("Look at this"),
                MessagePart.Tool(toolName = "webfetch", status = ToolStatus.Completed),
            )
        assertEquals("Look at this", adapter.flattenedText(parts))
    }

    @Test
    fun flattenedText_emptyParts_returnsEmptyString() {
        assertEquals("", adapter.flattenedText(emptyList()))
    }

    @Test
    fun flattenedText_skipsSyntheticAndIgnoredTextParts() {
        val parts =
            listOf<MessagePart>(
                MessagePart.Text("User prompt", id = "prt-1"),
                MessagePart.Text(
                    "Called the Read tool with the following input: {\"filePath\":\"notes.txt\"}",
                    id = "prt-2",
                    isSynthetic = true,
                ),
                MessagePart.Text("file body contents", id = "prt-3", isSynthetic = true),
                MessagePart.Text("ignored", id = "prt-4", isIgnored = true),
            )
        assertEquals("User prompt", adapter.flattenedText(parts))
    }

    @Test
    fun toMessage_hidesSyntheticTextFileBodyFromDisplayText() {
        val dataUrl = "data:text/plain;base64,ZmlsZSBib2R5"
        val raw =
            """
            {
              "info": { "id": "msg-1", "role": "user", "sessionID": "ses-1" },
              "parts": [
                { "type": "text", "id": "prt-1", "text": "I attached logs" },
                {
                  "type": "text",
                  "id": "prt-2",
                  "text": "Called the Read tool with the following input: {\"filePath\":\"notes.txt\"}",
                  "synthetic": true
                },
                { "type": "text", "id": "prt-3", "text": "file body", "synthetic": true },
                {
                  "type": "file",
                  "id": "prt-4",
                  "mime": "text/plain",
                  "filename": "notes.txt",
                  "url": "$dataUrl"
                }
              ]
            }
            """.trimIndent()
        val dto = json.decodeFromString<MessageDto>(raw)
        val message = adapter.toMessage(dto)
        assertEquals("I attached logs", message.text)
        assertEquals(4, message.parts.size)
        assertTrue((message.parts[1] as MessagePart.Text).isSynthetic)
        assertTrue((message.parts[2] as MessagePart.Text).isSynthetic)
        assertTrue(message.parts[3] is MessagePart.File)
    }

    @Test
    fun toMessage_parsesPartsIntoFlattenedText() {
        val raw =
            """
            {
              "info": { "id": "msg-1", "role": "assistant", "sessionID": "ses-1" },
              "parts": [
                { "type": "text", "id": "prt-1", "text": "Here is the answer." },
                { "type": "tool", "id": "prt-2", "tool": "bash", "state": { "status": "completed" } }
              ]
            }
            """.trimIndent()
        val dto = json.decodeFromString<MessageDto>(raw)
        val message = adapter.toMessage(dto)
        assertEquals("Here is the answer.", message.text)
        assertEquals(2, message.parts.size)
        val tool = message.parts[1] as MessagePart.Tool
        assertEquals(ToolStatus.Completed, tool.status)
        assertEquals("bash", tool.toolName)
    }

    @Test
    fun toMessage_countsFilePartSourceTextForContextEstimate() {
        val dto =
            json.decodeFromString<MessageDto>(
                """
                {
                  "info": {"id": "msg-file", "role": "user"},
                  "parts": [
                    {
                      "id": "prt-file",
                      "sessionID": "ses-1",
                      "messageID": "msg-file",
                      "type": "file",
                      "mime": "text/plain",
                      "url": "file:///repo/file.txt",
                      "source": {
                        "type": "file",
                        "path": "/repo/file.txt",
                        "text": {"value": "file source text", "start": 0, "end": 16}
                      }
                    }
                  ]
                }
                """.trimIndent(),
            )

        val message = adapter.toMessage(dto)

        assertEquals("file source text".length, message.contextEstimate.userCharacters)
    }

    @Test
    fun toMessage_countsAgentPartSourceTextForContextEstimate() {
        val dto =
            json.decodeFromString<MessageDto>(
                """
                {
                  "info": {"id": "msg-agent", "role": "user"},
                  "parts": [
                    {
                      "id": "prt-agent",
                      "sessionID": "ses-1",
                      "messageID": "msg-agent",
                      "type": "agent",
                      "name": "review",
                      "source": {"value": "agent prompt text", "start": 0, "end": 17}
                    }
                  ]
                }
                """.trimIndent(),
            )

        val message = adapter.toMessage(dto)

        assertEquals("agent prompt text".length, message.contextEstimate.userCharacters)
    }

    @Test
    fun projectV2_mapsUserAssistantAndSwitchNotice() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {"id":"msg_switch","type":"agent-switched","agent":"build","time":{"created":1}},
                  {"id":"msg_user","type":"user","text":"Hello","time":{"created":2}},
                  {
                    "id":"msg_asst",
                    "type":"assistant",
                    "agent":"build",
                    "model":{"id":"gpt-5","providerID":"openai"},
                    "content":[
                      {"type":"text","id":"txt_1","text":"Hi there"},
                      {
                        "type":"tool",
                        "id":"tool_1",
                        "name":"bash",
                        "state":{
                          "status":"completed",
                          "input":{"command":"ls"},
                          "content":[{"type":"text","text":"src"}],
                          "structured":{}
                        }
                      }
                    ],
                    "cost":0.1,
                    "tokens":{"input":10,"output":4,"reasoning":0,"cache":{"read":0,"write":0}},
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val projected = adapter.projectV2(dtos)
        assertEquals(listOf("msg_switch", "msg_user", "msg_asst"), projected.map { it.id })
        assertEquals(MessageRole.Notice, projected[0].role)
        val messages = projected.drop(1)

        assertEquals(2, messages.size)
        assertEquals(MessageRole.User, messages[0].role)
        assertEquals("Hello", messages[0].text)
        assertEquals("build", messages[0].mode)
        assertEquals(MessageRole.Assistant, messages[1].role)
        assertEquals("Hi there", messages[1].text)
        assertEquals("gpt-5", messages[1].modelId)
        assertEquals("openai", messages[1].modelProviderId)
        val tool = messages[1].parts.filterIsInstance<MessagePart.Tool>().single()
        assertEquals("bash", tool.toolName)
        assertEquals(ToolStatus.Completed, tool.status)
        assertEquals("src", tool.output)
    }

    @Test
    fun projectV2_mapsReasoningContentIntoThoughtPart() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_asst",
                    "type":"assistant",
                    "content":[
                      {"type":"reasoning","id":"r1","text":"Need to greet the user."},
                      {"type":"text","id":"t1","text":"Hello!"}
                    ],
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val parts = adapter.projectV2(dtos).single().parts
        val reasoning = parts.filterIsInstance<MessagePart.Reasoning>().single()
        assertEquals("Need to greet the user.", reasoning.text)
        assertEquals("r1", reasoning.id)
        assertEquals("Hello!", parts.filterIsInstance<MessagePart.Text>().single().text)
    }

    @Test
    fun projectV2_thinkingAliasGetsReasoningPartAndId() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_asst",
                    "type":"assistant",
                    "content":[
                      {"type":"thinking","text":"Need to greet the user."},
                      {"type":"text","text":"Hello!"}
                    ],
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val parts = adapter.projectV2(dtos).single().parts
        val reasoning = parts.filterIsInstance<MessagePart.Reasoning>().single()
        assertEquals("Need to greet the user.", reasoning.text)
        assertEquals("msg_asst:reasoning:0", reasoning.id)
        assertEquals("msg_asst:text:0", parts.filterIsInstance<MessagePart.Text>().single().id)
    }

    @Test
    fun projectV2_idsTextAndReasoningByPerKindOrdinalLikeLiveEvents() {
        // Live v2 events number each kind from 0 per assistant message, so REST
        // must too, or a reload would add a second copy of the live text.
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_a",
                    "type":"assistant",
                    "content":[
                      {"type":"reasoning","text":"Plan"},
                      {"type":"text","text":"Let me look around."},
                      {"type":"tool","id":"call_1","name":"glob","state":{"status":"completed","input":{}}},
                      {"type":"reasoning","text":"More"},
                      {"type":"text","text":"Found it."}
                    ],
                    "time":{"created":3}
                  },
                  {
                    "id":"msg_b",
                    "type":"assistant",
                    "content":[{"type":"text","text":"Done."}],
                    "time":{"created":4}
                  }
                ]
                """.trimIndent(),
            )

        val messages = adapter.projectV2(dtos)
        assertEquals(
            listOf("msg_a:reasoning:0", "msg_a:text:0", "call_1", "msg_a:reasoning:1", "msg_a:text:1"),
            messages[0].parts.map { it.partId() },
        )
        assertEquals(listOf("msg_b:text:0"), messages[1].parts.map { it.partId() })
    }

    @Test
    fun projectV2_toolTitleComesFromMetadata() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_a",
                    "type":"assistant",
                    "content":[
                      {"type":"tool","id":"call_1","name":"sim_task","state":{"status":"error","input":{"title":"Backfill users"},"error":{"type":"tool.execution","message":"lock timeout"},"metadata":{"title":"Backfill users · step 3/3"}}},
                      {"type":"tool","id":"call_2","name":"read","state":{"status":"completed","input":{"path":"README.md"},"metadata":{"truncated":false}}}
                    ],
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val tools = adapter.projectV2(dtos).single().parts.filterIsInstance<MessagePart.Tool>()
        assertEquals(listOf("Backfill users · step 3/3", null), tools.map { it.title })
    }

    @Test
    fun projectV2_assistantInheritsCarriedAgentAndModel() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {"id":"msg_agent","type":"agent-switched","agent":"build","time":{"created":1}},
                  {"id":"msg_model","type":"model-switched","model":{"id":"gpt-5","providerID":"openai"},"time":{"created":2}},
                  {
                    "id":"msg_asst",
                    "type":"assistant",
                    "content":[{"type":"text","id":"t1","text":"Hi"}],
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val message = adapter.projectV2(dtos).single { it.role == MessageRole.Assistant }

        assertEquals("build", message.mode)
        assertEquals("gpt-5", message.modelId)
        assertEquals("openai", message.modelProviderId)
    }

    @Test
    fun projectV2_countsAgentMentionTextForContextEstimate() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_user",
                    "type":"user",
                    "text":"",
                    "agents":[{"name":"review","mention":{"start":0,"end":17,"text":"agent prompt text"}}],
                    "time":{"created":1}
                  }
                ]
                """.trimIndent(),
            )

        val message = adapter.projectV2(dtos).single()

        assertEquals("agent prompt text".length, message.contextEstimate.userCharacters)
    }

    @Test
    fun projectV2_expandsShellAndCompaction() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_shell",
                    "type":"shell",
                    "callID":"call_1",
                    "command":"pwd",
                    "output":"/repo",
                    "time":{"created":1,"completed":2}
                  },
                  {
                    "id":"msg_compact",
                    "type":"compaction",
                    "reason":"auto",
                    "summary":"Earlier work summarized",
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val messages = adapter.projectV2(dtos)

        assertEquals(3, messages.size)
        assertEquals(MessageRole.User, messages[0].role)
        assertEquals("pwd", messages[0].text)
        assertEquals("msg_shell:assistant", messages[1].id)
        val shellTool = messages[1].parts.filterIsInstance<MessagePart.Tool>().single()
        assertEquals("bash", shellTool.toolName)
        assertEquals("/repo", shellTool.output)
        assertEquals("compaction", messages[2].mode)
        // The summary is model context: it rides on the compaction part, never as reply text.
        assertEquals("", messages[2].text)
        val compaction = messages[2].parts.single() as MessagePart.Compaction
        assertTrue(compaction.auto)
        assertFalse(compaction.completed)
        assertEquals("Earlier work summarized", compaction.summary)
    }

    @Test
    fun projectV2_compactionStatusCompleted_marksPartComplete() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_compact",
                    "type":"compaction",
                    "reason":"manual",
                    "status":"completed",
                    "summary":"Done",
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val message = adapter.projectV2(dtos).single()
        val compaction = message.parts.filterIsInstance<MessagePart.Compaction>().single()
        assertTrue(compaction.completed)
        assertFalse(compaction.auto)
    }

    @Test
    fun projectV2_subagentMapsMetadataSessionIdAndOmitsToolNameTitle() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_asst",
                    "type":"assistant",
                    "content":[
                      {
                        "type":"tool",
                        "id":"call_1",
                        "name":"subagent",
                        "state":{
                          "status":"completed",
                          "input":{"agent":"explore","description":"Find git projects"},
                          "metadata":{"sessionID":"ses_child","status":"completed"}
                        },
                        "time":{"created":10,"completed":42}
                      }
                    ],
                    "time":{"created":3}
                  }
                ]
                """.trimIndent(),
            )

        val tool = adapter.projectV2(dtos).single().parts.filterIsInstance<MessagePart.Tool>().single()

        assertEquals("subagent", tool.toolName)
        assertEquals(ToolStatus.Completed, tool.status)
        assertNull(tool.title)
        assertEquals(
            "explore",
            tool.input
                ?.get("agent")
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals(
            "ses_child",
            tool.metadata
                ?.get("sessionID")
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals(10L, tool.timeStartEpochMs)
        assertEquals(42L, tool.timeEndEpochMs)
    }

    @Test
    fun projectV2_userInlineFileDataBuildsDataUrl() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_user",
                    "type":"user",
                    "text":"see file",
                    "files":[{
                      "name":"notes.txt",
                      "mime":"text/plain",
                      "data":"SGk=",
                      "source":{"type":"inline"}
                    }]
                  }
                ]
                """.trimIndent(),
            )

        val file =
            adapter
                .projectV2(dtos)
                .single()
                .parts
                .filterIsInstance<MessagePart.File>()
                .single()
        assertEquals("notes.txt", file.filename)
        assertEquals("text/plain", file.mime)
        assertEquals("data:text/plain;base64,SGk=", file.dataUrl)
    }

    @Test
    fun projectV2_userFileWithoutUri_keepsImagePlaceholder() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_user",
                    "type":"user",
                    "text":"What",
                    "files":[{
                      "name":"Photo 1.jpeg",
                      "mime":"image/jpeg"
                    }]
                  }
                ]
                """.trimIndent(),
            )

        val file =
            adapter
                .projectV2(dtos)
                .single()
                .parts
                .filterIsInstance<MessagePart.File>()
                .single()
        assertEquals("Photo 1.jpeg", file.filename)
        assertEquals("image/jpeg", file.mime)
        assertEquals(AttachmentKind.Image, file.kind)
        assertEquals("", file.dataUrl)
    }

    @Test
    fun projectV2_shellOutputObjectDoesNotFailDecode() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_shell",
                    "type":"shell",
                    "command":"pwd",
                    "output":{"output":"/repo","truncated":false},
                    "time":{"created":1,"completed":2}
                  }
                ]
                """.trimIndent(),
            )

        val tool =
            adapter
                .projectV2(dtos)[1]
                .parts
                .filterIsInstance<MessagePart.Tool>()
                .single()
        assertEquals("/repo", tool.output)
    }

    @Test
    fun projectV2_shellCarriesCommandInputAndExitCode() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {
                    "id":"msg_shell",
                    "type":"shell",
                    "shellID":"sh_1",
                    "command":"false",
                    "status":"exited",
                    "exit":1,
                    "output":{"output":"","truncated":false},
                    "time":{"created":1,"completed":2}
                  }
                ]
                """.trimIndent(),
            )

        val projected = adapter.projectV2(dtos)
        val tool = projected[1].parts.filterIsInstance<MessagePart.Tool>().single()

        assertEquals(listOf("msg_shell", "msg_shell:assistant"), projected.map { it.id })
        assertEquals("msg_shell:tool", tool.id)
        assertEquals(
            "false",
            tool.input
                ?.get("command")
                ?.jsonPrimitive
                ?.content,
        )
        assertEquals(
            "1",
            tool.metadata
                ?.get("exit")
                ?.jsonPrimitive
                ?.content,
        )
    }

    @Test
    fun mergeInbox_marksExistingUserMessageWaiting() {
        val messages =
            listOf(
                Message(id = "msg-1", role = MessageRole.User, text = "Hello"),
                Message(id = "msg-2", role = MessageRole.Assistant, text = "Hi"),
            )
        val merged =
            adapter.mergeInbox(
                messages,
                listOf(
                    V2InboxItemDto(
                        id = "msg-1",
                        timeCreated = 10,
                        type = "user",
                        payload = V2InboxUserPayloadDto("Hello"),
                        delivery = "steer",
                    ),
                ),
            )

        assertEquals(2, merged.size)
        assertTrue(merged[0].isWaitingForPickup)
        assertEquals(FollowUpDelivery.Steer, merged[0].followUpDelivery)
        assertFalse(merged[1].isWaitingForPickup)
    }

    @Test
    fun mergeInbox_materialisesMissingUserItem() {
        val messages = listOf(Message(id = "msg-1", role = MessageRole.User, text = "Hello"))
        val merged =
            adapter.mergeInbox(
                messages,
                listOf(
                    V2InboxItemDto(
                        id = "inbox-2",
                        timeCreated = 20,
                        type = "user",
                        payload = V2InboxUserPayloadDto("Held prompt"),
                        delivery = "queue",
                    ),
                ),
            )

        assertEquals(2, merged.size)
        assertEquals("inbox-2", merged[1].id)
        assertEquals("Held prompt", merged[1].text)
        assertEquals(MessageRole.User, merged[1].role)
        assertTrue(merged[1].isWaitingForPickup)
        assertEquals(FollowUpDelivery.Queue, merged[1].followUpDelivery)
        assertEquals(20L, merged[1].sentAtEpochMs)
    }

    @Test
    fun mergeInbox_ignoresNonUserItems() {
        val messages = listOf(Message(id = "msg-1", role = MessageRole.User, text = "Hello"))
        val merged =
            adapter.mergeInbox(
                messages,
                listOf(
                    V2InboxItemDto(id = "syn-1", type = "synthetic", timeCreated = 1),
                    V2InboxItemDto(id = "cmp-1", type = "compaction", timeCreated = 2),
                    V2InboxItemDto(id = "mov-1", type = "move", timeCreated = 3),
                ),
            )

        assertEquals(messages, merged)
    }

    @Test
    fun projectV2_keepsAssistantErrorBesideReplyText() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [{
                  "id":"a1","type":"assistant","finish":"error",
                  "content":[{"type":"text","text":"Partial answer"}],
                  "error":{"type":"provider.rate-limit","message":"{\"type\":\"message\",\"message\":\"Slow down\"}","status":429,
                    "response":{"body":"{\"error\":\"overloaded\"}"}}
                }]
                """.trimIndent(),
            )
        val message = adapter.projectV2(dtos).single()
        assertEquals("Partial answer", message.text)
        assertEquals("provider.rate-limit", message.failure?.type)
        assertEquals("HTTP 429 · Slow down", message.failure?.line())
        assertEquals("{\"error\":\"overloaded\"}", message.failure?.providerBody)
        assertEquals(false, message.failure?.isNeutral)
    }

    @Test
    fun projectV2_freeLimitCarriesRetryAfterFromTheCompletedTime() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [{
                  "id":"a1","type":"assistant","finish":"error","content":[],
                  "time":{"created":1000,"completed":2000},
                  "error":{"type":"provider.free-limit",
                    "message":"Free usage limit reached. Connect a provider or subscribe to OpenCode Go to keep going, or switch models.",
                    "status":429,"retryAfterMs":3600000}
                }]
                """.trimIndent(),
            )
        val failure = MessageDomainAdapter(nowEpochMs = { 9_999L }).projectV2(dtos).single().failure
        assertEquals("provider.free-limit", failure?.type)
        assertEquals(
            "HTTP 429 · Free usage limit reached. Connect a provider or subscribe to OpenCode Go to keep going, or switch models.",
            failure?.line(),
        )
        assertEquals(FailureAction.PickModel, failure?.action())
        assertEquals(3_600_000L, failure?.retryAfterMs)
        assertEquals(2_000L, failure?.recordedAtEpochMs)
        assertEquals(3_602_000L, failure?.retryAtEpochMs())
    }

    @Test
    fun projectV2_budgetLimitsFromTheConsoleEnvelope() {
        // Payloads as anomalyco/opencode#58694 builds them (dev only, no release sends them yet).
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {"id":"a1","type":"assistant","finish":"error","content":[],
                    "error":{"type":"provider.budget-limit",
                      "message":"Workspace usage limit reached. Model use is paused until the limit resets.",
                      "status":429,"retryAfterMs":120000,
                      "response":{"body":"{\"type\":\"error\",\"error\":{\"type\":\"BudgetLimitError\"}}"}}},
                  {"id":"u2","type":"user","text":"again","time":{"created":3000}},
                  {"id":"a2","type":"assistant","finish":"error","content":[],"time":{"created":3001,"completed":3002},
                    "error":{"type":"provider.model-budget-limit",
                      "message":"You've reached the spend limit for this model. Switch models to keep going.",
                      "status":429,
                      "response":{"body":"{\"type\":\"error\",\"error\":{\"type\":\"BudgetLimitError\",\"metadata\":{\"coverage\":\"models\"}}}"}}}
                ]
                """.trimIndent(),
            )
        val messages = MessageDomainAdapter(nowEpochMs = { 9_999L }).projectV2(dtos)
        val budget = messages.first().failure
        assertEquals("HTTP 429 · Workspace usage limit reached. Model use is paused until the limit resets.", budget?.line())
        assertNull(budget?.action())
        // No completed time on the failed message: the countdown runs from when the app received it.
        assertEquals(9_999L, budget?.recordedAtEpochMs)
        assertEquals(129_999L, budget?.retryAtEpochMs())

        val modelBudget = messages.last().failure
        assertEquals("provider.model-budget-limit", modelBudget?.type)
        assertEquals(FailureAction.PickModel, modelBudget?.action())
        assertNull(modelBudget?.retryAtEpochMs())
        assertNull(modelBudget?.recordedAtEpochMs)
    }

    @Test
    fun v1Failure_hasNoRetryTime() {
        val dto =
            json.decodeFromString<MessageDto>(
                """
                {"info":{"id":"m1","role":"assistant","time":{"created":1,"completed":2},
                  "error":{"name":"APIError","data":{"message":"Rate limited","statusCode":429,"isRetryable":true}}},
                 "parts":[]}
                """.trimIndent(),
            )
        val failure = adapter.toMessage(dto).failure
        assertEquals("HTTP 429 · Rate limited", failure?.line())
        assertNull(failure?.retryAfterMs)
        assertNull(failure?.recordedAtEpochMs)
        assertNull(failure?.retryAtEpochMs())
    }

    @Test
    fun projectV2_hidesAbortAndProjectsFailedIdleAndCompaction() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {"id":"a1","type":"assistant","error":{"type":"aborted","message":"stopped"},"content":[{"type":"text","text":"Hi"}]},
                  {"id":"c1","type":"compaction","summary":"Earlier","error":{"type":"compaction.failed","message":"Could not compact"}},
                  {"id":"i1","type":"idle","outcome":"failed","error":{"type":"provider.auth","message":"Sign in again"}},
                  {"id":"i2","type":"idle","outcome":"interrupted","error":{"type":"compaction.interrupted","message":"nope"}}
                ]
                """.trimIndent(),
            )
        val messages = adapter.projectV2(dtos)
        assertEquals(3, messages.size)
        assertNull(messages[0].failure)
        assertEquals("Could not compact", messages[1].failure?.message)
        assertEquals(FailureSource.Compaction, messages[1].failure?.source)
        assertNull(messages[1].failure?.action())
        assertEquals("Sign in again", messages[2].failure?.message)
        assertEquals(FailureSource.Execution, messages[2].failure?.source)
        assertNull(messages[2].failure?.action())
    }

    @Test
    fun projectV2_malformedToolCallIsDistinctFromAFailedRun() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [{
                  "id":"a1","type":"assistant",
                  "content":[{"type":"tool","id":"t1","name":"read","state":{
                    "status":"error","executed":false,
                    "error":{"type":"tool.input-json","message":"bad json"}
                  }}]
                }]
                """.trimIndent(),
            )
        val tool = adapter.projectV2(dtos).single().parts.filterIsInstance<MessagePart.Tool>().single()
        assertTrue(tool.isMalformed)
        assertEquals("bad json", tool.error)
    }

    @Test
    fun projectV2_idleFailureIsSkippedWhenTheAssistantAlreadyShowsIt() {
        val dtos =
            json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(
                """
                [
                  {"id":"a1","type":"assistant","content":[],"error":{"type":"unknown","message":"boom"}},
                  {"id":"i1","type":"idle","outcome":"failed","error":{"type":"unknown","message":"boom"}}
                ]
                """.trimIndent(),
            )
        assertEquals(1, adapter.projectV2(dtos).size)
    }

    @Test
    fun projectV2_userSkillAndFile_keepsArgumentsAndSkillRefWithoutSkillBody() {
        val message =
            projectV2(
                """
                [
                  {
                    "id":"msg_user",
                    "type":"user",
                    "text":"prototype me a better list item",
                    "files":[{"name":"16136.png","mime":"image/png","uri":"data:image/png;base64,YQ=="}],
                    "skills":[{
                      "id":"publish-prototype",
                      "name":"publish-prototype",
                      "text":"SKILL BODY should stay off the transcript"
                    }]
                  }
                ]
                """,
            ).single()

        assertEquals("prototype me a better list item", message.text)
        assertFalse(message.text.contains("SKILL BODY"))
        assertFalse(message.parts.any { it is MessagePart.Text && it.text.contains("SKILL BODY") })
        assertEquals(
            listOf(PromptSkill(id = "publish-prototype", name = "publish-prototype")),
            message.promptSkills,
        )
        assertEquals(1, message.parts.filterIsInstance<MessagePart.File>().size)
    }

    @Test
    fun mergeInbox_emptyInboxIsNoOp() {
        val messages = listOf(Message(id = "msg-1", role = MessageRole.User, text = "Hello"))
        assertEquals(messages, adapter.mergeInbox(messages, emptyList()))
    }

    // MARK: v2 timeline notices

    @Test
    fun toV2PromptRequest_namesUploadedFilesInTextAndMetadata_andKeepsThemOutOfFiles() {
        val uploaded =
            Attachment(
                id = "u1",
                filename = "data.zip",
                mime = "application/zip",
                kind = AttachmentKind.File,
                dataUrl = "",
                byteCount = 50_000_000,
                localPath = "/tmp/staged/data.zip",
                upload = AttachmentUpload.Uploaded("/srv/tmp/uploads/abc/data.zip"),
            )
        val inline =
            Attachment(
                id = "i1",
                filename = "shot.png",
                mime = "image/png",
                kind = AttachmentKind.Image,
                dataUrl = "data:image/png;base64,AA==",
                byteCount = 1,
            )

        val body = adapter.toV2PromptRequest(PromptSendOptions(text = "look", attachments = listOf(inline, uploaded)))

        assertEquals("look\nAttached file: `/srv/tmp/uploads/abc/data.zip`", body.text)
        assertEquals(listOf("shot.png"), body.files?.map { it.name })
        assertEquals(
            """{"attachments":[{"name":"data.zip","mime":"application/zip","path":"/srv/tmp/uploads/abc/data.zip"}]}""",
            body.metadata.toString(),
        )
    }

    @Test
    fun toV2PromptRequest_withoutUploadsHasNoMetadataAndKeepsTheText() {
        val body = adapter.toV2PromptRequest(PromptSendOptions(text = "plain"))

        assertEquals("plain", body.text)
        assertEquals(null, body.metadata)
    }

    @Test
    fun projectV2_userMetadataAttachmentsBecomeFilePartsAndDropTheAttachedFileLines() {
        val message =
            projectV2(
                """
                [
                  {
                    "id":"msg_user",
                    "type":"user",
                    "text":"look\nAttached file: `/srv/tmp/uploads/abc/data.zip`\nAttached file: `/srv/tmp/uploads/def/shot.png`",
                    "metadata":{"attachments":[
                      {"name":"data.zip","mime":"application/zip","path":"/srv/tmp/uploads/abc/data.zip"},
                      {"name":"shot.png","mime":"image/png","path":"/srv/tmp/uploads/def/shot.png"}
                    ]},
                    "time":{"created":1}
                  }
                ]
                """,
            ).single()

        assertEquals("look", message.text)
        val files = message.parts.filterIsInstance<MessagePart.File>()
        assertEquals(listOf(AttachmentKind.File, AttachmentKind.Image), files.map { it.kind })
        assertEquals(listOf("/srv/tmp/uploads/abc/data.zip", "/srv/tmp/uploads/def/shot.png"), files.map { it.serverPath })
        assertEquals(listOf("data.zip", "shot.png"), files.map { it.filename })
    }

    @Test
    fun projectV2_keepsATypedAttachedFileLineWithoutMatchingMetadata() {
        val typed = "see Attached file: `/srv/tmp/uploads/u1/data.zip`"
        val plain = projectV2("""[{"id":"m1","type":"user","text":"$typed","time":{"created":1}}]""").single()
        assertEquals(typed, plain.text)

        val other =
            projectV2(
                """
                [{"id":"m2","type":"user","text":"Attached file: `/typed/by/user.txt`\nAttached file: `/srv/real.zip`",
                  "metadata":{"attachments":[{"name":"real.zip","mime":"application/zip","path":"/srv/real.zip"}]},
                  "time":{"created":1}}]
                """,
            ).single()
        assertEquals("Attached file: `/typed/by/user.txt`", other.text)
    }

    @Test
    fun projectV2_attachmentOnlyUploadLeavesNoTextPart() {
        val message =
            projectV2(
                """
                [{"id":"m","type":"user","text":"Attached file: `/t/a.bin`",
                  "metadata":{"attachments":[{"name":"a.bin","mime":"application/octet-stream","path":"/t/a.bin"}]},
                  "time":{"created":1}}]
                """,
            ).single()

        assertEquals(emptyList<MessagePart.Text>(), message.parts.filterIsInstance<MessagePart.Text>())
        assertEquals(1, message.parts.filterIsInstance<MessagePart.File>().size)
    }

    private fun projectV2(body: String): List<Message> =
        adapter.projectV2(json.decodeFromString<List<dev.opencode.mobile.data.remote.dto.V2SessionMessageDto>>(body.trimIndent()))

    private fun Message.notice(): TimelineNotice = parts.filterIsInstance<MessagePart.Notice>().single().notice

    @Test
    fun projectV2_projectsEveryNoticeKindInOrderAsItsOwnRow() {
        val messages =
            projectV2(
                """
                [
                  {"id":"msg_moved","type":"location-switched","location":{"directory":"/repo/.worktrees/feat"},
                   "projectID":"prj_1","previous":{"location":{"directory":"/repo"},"projectID":"prj_1"},
                   "time":{"created":1}},
                  {"id":"msg_agent","type":"agent-switched","agent":"plan","previous":"build","time":{"created":2}},
                  {"id":"msg_model","type":"model-switched","model":{"id":"gpt-5","providerID":"openai"},
                   "previous":{"id":"claude","providerID":"anthropic"},"time":{"created":3}},
                  {"id":"msg_instr","type":"system","text":"<model-facing>","description":"Instructions updated: AGENTS.md, CLAUDE.md",
                   "metadata":{"notice":"instructions","instructionSources":["AGENTS.md","CLAUDE.md"]},"time":{"created":4}},
                  {"id":"msg_restart","type":"synthetic","text":"Continue the turn.","metadata":{"notice":"restart"},
                   "time":{"created":5}},
                  {"id":"msg_user","type":"user","text":"Go","time":{"created":6}}
                ]
                """,
            )

        assertEquals(
            listOf("msg_moved", "msg_agent", "msg_model", "msg_instr", "msg_restart", "msg_user"),
            messages.map { it.id },
        )
        val notices = messages.dropLast(1)
        notices.forEach { message ->
            assertEquals(MessageRole.Notice, message.role)
            assertEquals("", message.text)
            assertNull(message.mode)
            assertNull(message.model)
            assertEquals(MessageContextEstimate(), message.contextEstimate)
            assertEquals(message.id, message.parts.single().partId())
        }
        assertEquals(TimelineNotice.Moved("/repo/.worktrees/feat", previousDirectory = "/repo"), notices[0].notice())
        assertEquals(TimelineNotice.AgentChanged(agent = "plan", previous = "build"), notices[1].notice())
        assertEquals(
            TimelineNotice.ModelChanged(
                model = NoticeModelRef(providerId = "openai", modelId = "gpt-5"),
                previous = NoticeModelRef(providerId = "anthropic", modelId = "claude"),
            ),
            notices[2].notice(),
        )
        assertEquals(TimelineNotice.InstructionsUpdated(listOf("AGENTS.md", "CLAUDE.md")), notices[3].notice())
        assertEquals(TimelineNotice.Restart, notices[4].notice())
        assertEquals(1L, notices[0].sentAtEpochMs)
    }

    @Test
    fun projectV2_noticesKeepTheRunningAgentAndModelForLaterPrompts() {
        val messages =
            projectV2(
                """
                [
                  {"id":"msg_agent","type":"agent-switched","agent":"plan","time":{"created":1}},
                  {"id":"msg_model","type":"model-switched","model":{"id":"gpt-5","providerID":"openai","variant":"high"},
                   "time":{"created":2}},
                  {"id":"msg_moved","type":"location-switched","location":{"directory":"/repo/b"},"time":{"created":3}},
                  {"id":"msg_user","type":"user","text":"Go","time":{"created":4}}
                ]
                """,
            )

        val user = messages.single { it.role == MessageRole.User }
        assertEquals("plan", user.mode)
        assertEquals("gpt-5", user.modelId)
        assertEquals("high", user.variant)
    }

    @Test
    fun projectV2_agentNoticeWithoutPrevious() {
        val notice =
            projectV2("""[{"id":"msg_a","type":"agent-switched","agent":"build","time":{"created":1}}]""")
                .single()
                .notice()

        assertEquals(TimelineNotice.AgentChanged(agent = "build", previous = null), notice)
    }

    /** Servers before opencode v2.4.2 recorded a switch for every `/agent` post, even an unchanged one. */
    @Test
    fun projectV2_dropsAnAgentNoticeThatKeepsTheSameAgent() {
        val messages =
            projectV2(
                """
                [
                  {"id":"a1","type":"agent-switched","agent":"build","time":{"created":1}},
                  {"id":"a2","type":"agent-switched","agent":"build","previous":"build","time":{"created":2}},
                  {"id":"a3","type":"agent-switched","agent":"plan","previous":"build","time":{"created":3}},
                  {"id":"u1","type":"user","text":"hi","time":{"created":4}}
                ]
                """.trimIndent(),
            )

        assertEquals(listOf("a1", "a3", "u1"), messages.map { it.id })
        assertEquals(TimelineNotice.AgentChanged(agent = "build", previous = null), messages[0].notice())
        assertEquals(TimelineNotice.AgentChanged(agent = "plan", previous = "build"), messages[1].notice())
        assertEquals("plan", messages[2].mode)
    }

    @Test
    fun projectV2_modelNoticeTellsAVariantOnlyChangeFromAModelChange() {
        val messages =
            projectV2(
                """
                [
                  {"id":"msg_v","type":"model-switched","model":{"id":"gpt-5","providerID":"openai","variant":"high"},
                   "previous":{"id":"gpt-5","providerID":"openai"},"time":{"created":1}},
                  {"id":"msg_m","type":"model-switched","model":{"id":"gpt-5","providerID":"openai"},
                   "previous":{"id":"gpt-5","providerID":"azure"},"time":{"created":2}},
                  {"id":"msg_n","type":"model-switched","model":{"id":"gpt-5","providerID":"openai"},"time":{"created":3}}
                ]
                """,
            )

        val notices = messages.map { it.notice() as TimelineNotice.ModelChanged }
        assertTrue(notices[0].isVariantOnly)
        assertEquals("high", notices[0].model.variant)
        assertFalse(notices[1].isVariantOnly)
        assertFalse(notices[2].isVariantOnly)
    }

    @Test
    fun projectV2_systemNoticeReadsSourcesFromMetadataThenDescription() {
        val messages =
            projectV2(
                """
                [
                  {"id":"msg_meta","type":"system","text":"model text","description":"Instructions updated: A.md",
                   "metadata":{"notice":"instructions","instructionSources":["AGENTS.md","docs/RULES.md"]},"time":{"created":1}},
                  {"id":"msg_desc","type":"system","text":"model text","description":"Instructions updated: AGENTS.md, CLAUDE.md",
                   "time":{"created":2}},
                  {"id":"msg_other","type":"system","text":"model text","description":"Tools changed","time":{"created":3}},
                  {"id":"msg_bare","type":"system","text":"model text","time":{"created":4}}
                ]
                """,
            )

        assertEquals(
            listOf(
                TimelineNotice.InstructionsUpdated(listOf("AGENTS.md", "docs/RULES.md")),
                TimelineNotice.InstructionsUpdated(listOf("AGENTS.md", "CLAUDE.md")),
                TimelineNotice.SystemNote("Tools changed"),
                TimelineNotice.InstructionsUpdated(emptyList()),
            ),
            messages.map { it.notice() },
        )
        // The model-facing text is never shown.
        assertTrue(messages.none { it.text.contains("model text") })
    }

    @Test
    fun projectV2_restartSyntheticIsANoticeWhileOtherSyntheticStaysHiddenUserText() {
        val messages =
            projectV2(
                """
                [
                  {"id":"msg_r","type":"synthetic","text":"Resume.","description":"Continuing after restart","time":{"created":1}},
                  {"id":"msg_s","type":"synthetic","text":"Subagent finished.","description":"Subagent done",
                   "metadata":{"source":"subagent"},"time":{"created":2}}
                ]
                """,
            )

        assertEquals(MessageRole.Notice, messages[0].role)
        assertEquals(TimelineNotice.Restart, messages[0].notice())
        assertEquals(MessageRole.User, messages[1].role)
        val text = messages[1].parts.single() as MessagePart.Text
        assertEquals("Subagent done", text.text)
        assertTrue(text.isSynthetic)
    }

    @Test
    fun toMessage_decodesTheLiveNoticeProjection() {
        val dto =
            json.decodeFromString<MessageDto>(
                """
                {
                  "info": {"id": "msg_n", "role": "notice", "time": {"created": 5}},
                  "parts": [
                    {"id": "msg_n", "messageID": "msg_n", "type": "notice",
                     "notice": {"kind": "agent", "agent": "plan", "previous": "build"}}
                  ]
                }
                """.trimIndent(),
            )

        val message = adapter.toMessage(dto)

        assertEquals(MessageRole.Notice, message.role)
        assertEquals("", message.text)
        assertEquals(TimelineNotice.AgentChanged(agent = "plan", previous = "build"), message.notice())
    }

    @Test
    fun timelineNoticeCodec_roundTripsEveryKind() {
        val notices =
            listOf(
                TimelineNotice.Moved("/repo/b", previousDirectory = "/repo/a"),
                TimelineNotice.Moved("/repo/b"),
                TimelineNotice.AgentChanged("plan", previous = "build"),
                TimelineNotice.ModelChanged(
                    model = NoticeModelRef("openai", "gpt-5", variant = "high"),
                    previous = NoticeModelRef("openai", "gpt-5"),
                ),
                TimelineNotice.InstructionsUpdated(listOf("AGENTS.md")),
                TimelineNotice.SystemNote("Tools changed"),
                TimelineNotice.Restart,
            )

        notices.forEach { assertEquals(it, TimelineNoticeCodec.decode(TimelineNoticeCodec.encode(it))) }
    }
}

private fun MessagePart.partId(): String? =
    when (this) {
        is MessagePart.Text -> id
        is MessagePart.Tool -> id
        is MessagePart.File -> id
        is MessagePart.Compaction -> id
        is MessagePart.Notice -> id
        is MessagePart.Reasoning -> id
    }
