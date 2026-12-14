import Foundation
import Testing
@testable import OpenCode_Mobile

struct SessionChatTimelineProjectorTests {
    @Test func metadataLabel_titleCasesModeModelAndVariant() {
        let label = SessionChatTimelineProjector.metadataLabel(
            mode: "build",
            model: "grok-4.6",
            variant: "high"
        )
        #expect(label == "Build · Grok 4.6 · High")
    }

    @Test func interleavedTextToolText_blockIDsStableAcrossReproject() {
        let parts: [MessagePart] = [
            text("t1", "Before"),
            .tool(
                ToolPart(
                    id: "bash-1",
                    toolName: "bash",
                    status: .completed,
                    input: ["command": .string("ls")],
                    output: "a.txt"
                )
            ),
            text("t2", "After"),
        ]
        let message = makeMessage(id: "msg-1", parts: parts, text: "Before\nAfter")
        let frame1 = displayFrame(messages: [DisplayMessage(message: message)])
        let first = project(frame1)
        #expect(first.rows.count == 1)
        let blockIDs = first.rows[0].blocks.map(\.blockID)
        #expect(blockIDs == [
            PresentationBlockId.direct("t1"),
            PresentationBlockId.direct("bash-1"),
            PresentationBlockId.direct("t2"),
        ])

        let frame2 = DisplayFrame(
            sessionKey: frame1.sessionKey,
            frameRevision: 2,
            sourceRevision: 2,
            messages: frame1.messages
        )
        let second = project(frame2, previous: first)
        #expect(second.changedRowIDs.isEmpty)
        #expect(second.layoutChangedRowIDs.isEmpty)
        #expect(second.rows[0].blocks.map(\.blockID) == blockIDs)
        #expect(second.rows[0].layoutRevision == first.rows[0].layoutRevision)
    }

    @Test func toolGroupMembershipChange_changesBlockIDAndMarksRowChanged() {
        let twoParts: [MessagePart] = [
            .tool(ToolPart(id: "r1", toolName: "read", status: .completed)),
            .tool(ToolPart(id: "g1", toolName: "grep", status: .completed)),
        ]
        let threeParts: [MessagePart] = [
            .tool(ToolPart(id: "r1", toolName: "read", status: .completed)),
            .tool(ToolPart(id: "g1", toolName: "grep", status: .completed)),
            .tool(ToolPart(id: "l1", toolName: "glob", status: .completed)),
        ]
        let firstMessage = makeMessage(id: "msg-group", parts: twoParts, text: "")
        let secondMessage = makeMessage(id: "msg-group", parts: threeParts, text: "")
        let first = project(displayFrame(messages: [DisplayMessage(message: firstMessage)]))
        #expect(first.rows[0].blocks.map(\.blockID) == [
            PresentationBlockId.toolGroup(["r1", "g1"]),
        ])

        let second = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: secondMessage)]),
            previous: first
        )
        #expect(second.rows[0].blocks.map(\.blockID) == [
            PresentationBlockId.toolGroup(["r1", "g1", "l1"]),
        ])
        #expect(second.changedRowIDs.contains("msg-group"))
        #expect(second.layoutChangedRowIDs.contains("msg-group"))
        #expect(second.rows[0].layoutRevision == first.rows[0].layoutRevision &+ 1)
    }

    @Test func optimisticThenAuthoritative_reconcilesNewEcho() {
        let pending = TimelineRow(
            id: "optimistic-1",
            role: .user,
            text: "Hello",
            metadataLabel: "build · deepseek-v4-flash-free · high",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-1"),
                    text: "Hello",
                    renderedMarkdown: nil
                ),
            ],
            contentRevision: ContentRevision.of("Hello"),
            layoutRevision: 1
        )
        let empty = project(displayFrame(messages: []))
        #expect(empty.rows.isEmpty)

        let withOptimistic = project(
            displayFrame(revision: 1, messages: []),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            ),
            previous: empty
        )
        #expect(withOptimistic.rows.map(\.id) == ["optimistic-1"])

        let authoritative = makeMessage(
            id: "server-1",
            role: .user,
            parts: [text("u1", "Hello")],
            text: "Hello"
        )
        let reconciled = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: authoritative)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            ),
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["server-1"])
        #expect(reconciled.rows.allSatisfy { !$0.isPending })
        #expect(reconciled.rows[0].metadataLabel == "build · deepseek-v4-flash-free · high")
        #expect(reconciled.removedRowIDs.contains("optimistic-1"))
        #expect(reconciled.insertedRowIDs.contains("server-1"))
    }

    @Test func metadataArrivingOnSameUserRow_updatesLabelAndLayout() {
        let sparse = Message(
            id: "msg-user",
            role: .user,
            text: "Hello",
            parts: [text("u1", "Hello")],
            model: nil,
            mode: nil,
            sentAtEpochMs: nil
        )
        let first = SessionChatTimelineProjector.project(
            frame: displayFrame(messages: [DisplayMessage(message: sparse)])
        )
        #expect(first.rows[0].metadataLabel.isEmpty)

        let enriched = Message(
            id: "msg-user",
            role: .user,
            text: "Hello",
            parts: [text("u1", "Hello")],
            model: "deepseek-v4-flash-free",
            variant: "high",
            mode: "build",
            sentAtEpochMs: 1_710_000_000_000
        )
        let second = SessionChatTimelineProjector.project(
            frame: displayFrame(revision: 2, messages: [DisplayMessage(message: enriched)]),
            previous: first
        )
        let expected = SessionChatTimelineProjector.metadataLabel(for: enriched)
        #expect(!expected.isEmpty)
        #expect(second.rows[0].metadataLabel == expected)
        #expect(second.changedRowIDs.contains("msg-user"))
        #expect(second.layoutChangedRowIDs.contains("msg-user"))
    }

    @Test func unchangedContent_retainsLayoutRevisionAndEmptyChangeSets() {
        let message = makeMessage(
            id: "stable",
            parts: [text("t1", "Steady")],
            text: "Steady"
        )
        let first = project(displayFrame(messages: [DisplayMessage(message: message)]))
        let second = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: message)]),
            previous: first
        )
        #expect(second.changedRowIDs.isEmpty)
        #expect(second.layoutChangedRowIDs.isEmpty)
        #expect(second.insertedRowIDs.isEmpty)
        #expect(second.removedRowIDs.isEmpty)
        #expect(second.rows[0].layoutRevision == first.rows[0].layoutRevision)
        #expect(second.rows[0].contentRevision == first.rows[0].contentRevision)
    }

    @Test func plainToDecorated_advancesLayoutRevisionAndLayoutChangedIDs() {
        let message = makeMessage(
            id: "decorate-me",
            parts: [text("t1", "# Title")],
            text: "# Title"
        )
        let plain = project(displayFrame(messages: [DisplayMessage(message: message)]))
        #expect(plain.rows[0].renderedMarkdown == nil)
        guard case .text(_, _, let plainDoc) = plain.rows[0].blocks[0] else {
            Issue.record("Expected text block")
            return
        }
        #expect(plainDoc == nil)

        let document = NativeMarkdownDocument(
            sourceHash: stableMarkdownSourceHash("# Title"),
            blocks: [.paragraph([.text("Title")])]
        )
        let decoratedDisplay = DisplayMessage(message: message, renderedMarkdown: document)
        let decorated = project(
            displayFrame(revision: 2, messages: [decoratedDisplay]),
            previous: plain
        )
        #expect(decorated.changedRowIDs.contains("decorate-me"))
        #expect(decorated.layoutChangedRowIDs.contains("decorate-me"))
        #expect(decorated.rows[0].layoutRevision == plain.rows[0].layoutRevision &+ 1)
        #expect(decorated.rows[0].renderedMarkdown?.sourceHash == document.sourceHash)
        guard case .text(_, _, let blockDoc) = decorated.rows[0].blocks[0] else {
            Issue.record("Expected text block with markdown")
            return
        }
        #expect(blockDoc?.sourceHash == document.sourceHash)
    }

    @Test func streamingTextGrowth_marksGrewBottomNotLayoutChanged() {
        let firstMessage = makeMessage(
            id: "stream-1",
            parts: [text("t1", "Hi", isStreaming: true)],
            text: "Hi"
        )
        let first = project(displayFrame(messages: [DisplayMessage(message: firstMessage)]))
        let secondMessage = makeMessage(
            id: "stream-1",
            parts: [text("t1", "Hi there", isStreaming: true)],
            text: "Hi there"
        )
        let second = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: secondMessage)]),
            previous: first
        )
        #expect(second.changedRowIDs.contains("stream-1"))
        #expect(second.layoutChangedRowIDs.isEmpty)
        #expect(second.layoutAffectingRowIDs.isEmpty)
        #expect(second.grewBottomRowIDs == ["stream-1"])
        #expect(second.rows[0].layoutRevision == first.rows[0].layoutRevision)
        #expect(second.rows[0].isStreaming)
    }

    @Test func streamingEnd_marksLayoutChanged() {
        let streamingMessage = makeMessage(
            id: "stream-end",
            parts: [text("t1", "Done", isStreaming: true)],
            text: "Done"
        )
        let streaming = project(displayFrame(messages: [DisplayMessage(message: streamingMessage)]))
        let finalizedMessage = makeMessage(
            id: "stream-end",
            parts: [text("t1", "Done", isStreaming: false)],
            text: "Done"
        )
        let finalized = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: finalizedMessage)]),
            previous: streaming
        )
        #expect(finalized.changedRowIDs.contains("stream-end"))
        #expect(finalized.layoutChangedRowIDs.contains("stream-end"))
        #expect(finalized.decorateRowIDs.isEmpty)
        #expect(finalized.grewBottomRowIDs.isEmpty)
        #expect(finalized.rows[0].layoutRevision == streaming.rows[0].layoutRevision &+ 1)
        let kinds = TimelineApply.classify(finalized).kinds
        #expect(kinds.contains(.structure))
        #expect(!kinds.contains(.decorate))
    }

    @Test func plainToDecorated_marksDecorateKind() {
        let message = makeMessage(
            id: "decorate-me",
            parts: [text("t1", "# Title")],
            text: "# Title"
        )
        let plain = project(displayFrame(messages: [DisplayMessage(message: message)]))
        let document = NativeMarkdownDocument(
            sourceHash: stableMarkdownSourceHash("# Title"),
            blocks: [.paragraph([.text("Title")])]
        )
        let decoratedDisplay = DisplayMessage(message: message, renderedMarkdown: document)
        let decorated = project(
            displayFrame(revision: 2, messages: [decoratedDisplay]),
            previous: plain
        )
        #expect(decorated.decorateRowIDs == ["decorate-me"])
        let kinds = TimelineApply.classify(decorated).kinds
        #expect(kinds.contains(.decorate))
        #expect(!kinds.contains(.structure))
    }

    @Test func classify_requiredAndGrowBottom_carryMultipleKinds() {
        let firstMessage = makeMessage(
            id: "stream-1",
            parts: [text("t1", "Hi", isStreaming: true)],
            text: "Hi"
        )
        let first = project(displayFrame(messages: [DisplayMessage(message: firstMessage)]))
        let secondMessage = makeMessage(
            id: "stream-1",
            parts: [text("t1", "Hi there", isStreaming: true)],
            text: "Hi there"
        )
        let grew = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: secondMessage)]),
            previous: first
        ).withRequired(true)
        let kinds = TimelineApply.classify(grew).kinds
        #expect(kinds == [.required, .growBottom])
    }

    @Test func displayFrameBuilder_attachesBlockDecorationCacheHits() {
        let cache = BlockDecorationCache(maxEntries: 8)
        let plain = "# Cached"
        let blockID = PresentationBlockId.direct("t1")
        let document = NativeMarkdownDocument(
            sourceHash: 42,
            blocks: [.paragraph([.text("Cached")])]
        )
        cache.put(
            sessionKey: "session-a",
            blockID: blockID,
            contentRevision: ContentRevision.of(plain),
            isStreaming: false,
            document: document
        )
        let message = makeMessage(
            id: "cached-msg",
            parts: [text("t1", plain)],
            text: plain
        )
        let blocks = DisplayFrameBuilder.attachCachedBlockMarkdown(
            [
                .text(blockID: blockID, text: plain, renderedMarkdown: nil),
            ],
            sessionKey: "session-a",
            isStreaming: false,
            cache: cache
        )
        guard case .text(_, _, let attached) = blocks[0] else {
            Issue.record("Expected text block")
            return
        }
        #expect(attached?.sourceHash == 42)

        let frame = DisplayFrameBuilder.build(
            sessionKey: "session-a",
            frameRevision: 1,
            sourceRevision: 1,
            displayMessages: [DisplayMessage(message: message, renderedMarkdown: nil)]
        )
        // Shared cache is separate; builder default uses .shared — ensure sole-text
        // bridge remains nil when message has no root markdown and shared misses.
        #expect(frame.messages[0].renderedMarkdown == nil)
    }

    @Test(arguments: [false, true])
    func displayFrameBuilder_finishedReplySplitByATool_rendersMarkdownInEveryTextRun(stepRail: Bool) async {
        let plan = "## Plan\n**first**"
        let checks = "## Checks\n| A | B |\n| --- | --- |\n| 1 | 2 |"
        let message = makeMessage(
            id: "split-msg",
            parts: [
                text("t1", plan),
                .tool(ToolPart(id: "b1", toolName: "bash", status: .completed, input: ["command": .string("ls")])),
                text("t2", checks),
            ],
            text: plan + "\n" + checks
        )
        let display = await MessageContentPreparer().prepareMessage(message, mode: .final)

        let frame = DisplayFrameBuilder.build(
            sessionKey: "session-split",
            frameRevision: 1,
            sourceRevision: 1,
            displayMessages: [display],
            stepRail: stepRail
        )

        let texts = frame.messages.flatMap(\.blocks).compactMap(\.textContent)
        #expect(texts.map(\.text) == [plan, checks])
        #expect(texts.allSatisfy { $0.renderedMarkdown != nil })
    }

    @Test func displayFrameBuilder_stepRail_attachesRootAndCachedMarkdownToItsTextBlock() {
        let plain = "# Narration"
        let toolPart: MessagePart = .tool(
            ToolPart(id: "b1", toolName: "bash", status: .completed, input: ["command": .string("ls -la")])
        )
        let message = makeMessage(id: "rail-msg", parts: [text("t1", plain), toolPart], text: plain)
        let root = NativeMarkdownDocument(
            sourceHash: stableMarkdownSourceHash(plain),
            blocks: [.paragraph([.text("Narration")])]
        )

        let frame = DisplayFrameBuilder.build(
            sessionKey: "session-a",
            frameRevision: 1,
            sourceRevision: 1,
            displayMessages: [DisplayMessage(message: message, renderedMarkdown: root)],
            stepRail: true
        )
        #expect(frame.messages.count == 1)
        guard case .text(let blockID, let blockText, let markdown)? = frame.messages[0].blocks.first else {
            Issue.record("Expected the narration text block")
            return
        }
        #expect(blockID == PresentationBlockId.direct("t1"))
        #expect(markdown?.sourceHash == root.sourceHash)
        guard case .stepRail? = frame.messages[0].blocks.last else {
            Issue.record("Expected a step rail after the narration")
            return
        }

        // Per-block cache lookup keys on the text block id.
        let cache = BlockDecorationCache(maxEntries: 4)
        let cached = NativeMarkdownDocument(sourceHash: 77, blocks: [.paragraph([.text("Cached")])])
        cache.put(
            sessionKey: "session-a",
            blockID: blockID,
            contentRevision: ContentRevision.of(plain),
            isStreaming: false,
            document: cached
        )
        let attached = DisplayFrameBuilder.attachCachedBlockMarkdown(
            [.text(blockID: blockID, text: blockText, renderedMarkdown: nil)],
            sessionKey: "session-a",
            isStreaming: false,
            cache: cache
        )
        #expect(attached[0].textContent?.renderedMarkdown?.sourceHash == 77)

        // Projected row bridges the sole text block's markdown.
        let projected = project(frame)
        #expect(projected.rows[0].renderedMarkdown?.sourceHash == root.sourceHash)
        #expect(projected.rows[0].text == plain)
    }

    @Test(arguments: [(stepRail: true, activityCard: false), (stepRail: false, activityCard: true)])
    func mergedTurn_rowTextCoversEveryStep(style: (stepRail: Bool, activityCard: Bool)) {
        func shell(_ id: String) -> MessagePart {
            .tool(ToolPart(id: id, toolName: "bash", status: .completed, input: ["command": .string("ls")]))
        }
        // v2 sends each model step as its own assistant message; both styles merge them into one row.
        let steps = [
            makeMessage(id: "step-1", parts: [text("t1", "First step."), shell("b1")], text: "First step.", sentAtEpochMs: 1),
            makeMessage(id: "step-2", parts: [shell("b2")], text: "", sentAtEpochMs: 2),
            makeMessage(id: "step-3", parts: [text("t3", "Second step."), shell("b3")], text: "Second step.", sentAtEpochMs: 3),
            makeMessage(id: "step-4", parts: [text("t4", "Final answer.")], text: "Final answer.", sentAtEpochMs: 4),
        ]

        let frame = DisplayFrameBuilder.build(
            sessionKey: "session-a",
            frameRevision: 1,
            sourceRevision: 1,
            displayMessages: steps.map { DisplayMessage(message: $0, renderedMarkdown: nil) },
            stepRail: style.stepRail,
            activityCard: style.activityCard
        )
        let projected = project(frame)

        #expect(projected.rows.count == 1)
        #expect(projected.rows.first?.text == "First step.\n\nSecond step.\n\nFinal answer.")
    }

    @Test(arguments: [(stepRail: true, activityCard: false), (stepRail: false, activityCard: true)])
    func mergedTurn_textOfEachStepKeepsItsMarkdown(style: (stepRail: Bool, activityCard: Bool)) {
        // Only a hidden tool sits between the two replies, so nothing visible splits their text (#1267).
        func todo(_ id: String) -> MessagePart {
            .tool(ToolPart(id: id, toolName: "todowrite", status: .completed))
        }
        func step(_ id: String, textID: String, _ plain: String, at time: Int64) -> DisplayMessage {
            let message = makeMessage(id: id, parts: [text(textID, plain), todo("todo-\(id)")], text: plain, sentAtEpochMs: time)
            let root = NativeMarkdownDocument(
                sourceHash: stableMarkdownSourceHash(plain),
                blocks: [.paragraph([.text(plain)])]
            )
            return DisplayMessage(message: message, renderedMarkdown: root)
        }
        let first = "- **Android:** https://example.com/runs/1 (running)"
        let second = "Both builds finished.\n\n- **iOS:** https://example.com/runs/2"

        let frame = DisplayFrameBuilder.build(
            sessionKey: "session-a",
            frameRevision: 1,
            sourceRevision: 1,
            displayMessages: [step("step-1", textID: "t1", first, at: 1), step("step-2", textID: "t2", second, at: 2)],
            stepRail: style.stepRail,
            activityCard: style.activityCard
        )

        #expect(frame.messages.count == 1)
        let texts = frame.messages.flatMap(\.blocks).compactMap(\.textContent)
        #expect(texts.map(\.blockID) == [PresentationBlockId.direct("t1"), PresentationBlockId.direct("t2")])
        #expect(texts.map(\.text) == [first, second])
        #expect(texts.map { $0.renderedMarkdown?.sourceHash } == [stableMarkdownSourceHash(first), stableMarkdownSourceHash(second)])
    }

    @Test func displayFrameBuilder_keepsEmptyStreamingAssistant() {
        let message = makeMessage(
            id: "msg-2",
            parts: [text("prt-1", "", isStreaming: true)],
            text: ""
        )
        let frame = displayFrame(messages: [DisplayMessage(message: message)])
        #expect(frame.messages.map(\.id) == ["msg-2"])
        #expect(frame.messages[0].blocks.map(\.blockID) == [PresentationBlockId.messageFallback("msg-2")])
    }

    @Test func contentRevision_usesTextHashAndLength() {
        let revision = ContentRevision.of("abc")
        #expect(revision.textLength == 3)
        #expect(revision.textHash == stableMarkdownSourceHash("abc"))
    }

    @Test func displayFrameBuilder_sortsOldestToNewestWithoutAnAssistant() {
        let later = userMessage(id: "msg-2", text: "Later", sentAtEpochMs: 2_000)
        let earlier = userMessage(id: "msg-1", text: "Earlier", sentAtEpochMs: 1_000)
        let frame = displayFrame(messages: [
            DisplayMessage(message: later),
            DisplayMessage(message: earlier),
        ])
        #expect(frame.messages.map(\.id) == ["msg-1", "msg-2"])
    }

    @Test func displayFrameBuilder_keepsStoreUserBeforeAssistantWhenUserTimestampIsLater() {
        let prompt = userMessage(
            id: "msg-photo",
            text: "What is it",
            sentAtEpochMs: 3_000,
            parts: [
                text("u1", "What is it"),
                .file(filePart(id: "server-file", dataURL: "https://example.test/photo.jpg")),
            ]
        )
        let assistant = makeMessage(
            id: "msg-asst",
            parts: [text("a1", "A photo of a cat", isStreaming: true)],
            text: "A photo of a cat",
            sentAtEpochMs: 1_000
        )
        let hey = userMessage(id: "msg-hey", text: "hey", sentAtEpochMs: 2_000)
        let frame = displayFrame(messages: [
            DisplayMessage(message: prompt),
            DisplayMessage(message: assistant),
            DisplayMessage(message: hey),
        ])
        #expect(frame.messages.map(\.id) == ["msg-photo", "msg-asst", "msg-hey"])
    }

    @Test func displayFrameBuilder_keepsEachStoreUserBeforeItsOwnAssistantAcrossTurns() {
        func assistant(_ id: String, _ sentAtEpochMs: Int64) -> DisplayMessage {
            DisplayMessage(message: makeMessage(id: id, parts: [text("t-\(id)", id)], text: id, sentAtEpochMs: sentAtEpochMs))
        }
        func user(_ id: String, _ sentAtEpochMs: Int64) -> DisplayMessage {
            DisplayMessage(message: userMessage(id: id, text: id, sentAtEpochMs: sentAtEpochMs))
        }
        // Store order, with every user stamped after the reply it was stored in front of.
        let stored = [user("u1", 30), assistant("a1", 10), user("u2", 60), assistant("a2", 20), assistant("a3", 40), user("u3", 50)]
        let ordered = DisplayFrameBuilder.orderedDisplayMessages(stored)
        #expect(ordered.map(\.id) == ["u1", "a1", "u2", "a2", "a3", "u3"])
    }

    @Test func optimisticFile_reconcilesWhenLocalDataURLDiffersFromServer() {
        let pendingFile = filePart(id: "local-file", dataURL: "data:image/jpeg;base64,abc")
        let pending = TimelineRow(
            id: "optimistic-photo",
            role: .user,
            text: "What is it",
            metadataLabel: "build",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-photo"),
                    text: "What is it",
                    renderedMarkdown: nil
                ),
                .attachment(blockID: PresentationBlockId.direct("local-file"), file: pendingFile),
            ],
            contentRevision: ContentRevision.of("What is it"),
            layoutRevision: 1
        )
        let withOptimistic = project(
            displayFrame(messages: []),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            )
        )
        #expect(withOptimistic.rows.map(\.id) == ["optimistic-photo"])

        let assistant = makeMessage(
            id: "msg-asst",
            parts: [text("a1", "Working", isStreaming: true)],
            text: "Working"
        )
        let serverUser = userMessage(
            id: "msg-photo",
            text: "What is it",
            parts: [
                text("u1", "What is it"),
                .file(filePart(id: "server-file", dataURL: "https://example.test/photo.jpg")),
            ]
        )
        let reconciled = project(
            displayFrame(revision: 2, messages: [
                DisplayMessage(message: serverUser),
                DisplayMessage(message: assistant),
            ]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            ),
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-photo", "msg-asst"])
        #expect(reconciled.rows.allSatisfy { !$0.isPending })
        #expect(reconciled.removedRowIDs.contains("optimistic-photo"))
    }

    @Test func skillPromptWithImage_collapsesOntoOneRowAndDropsOptimisticCopy() {
        let args = "prototype me a better list item"
        let collapsed = "[/publish-prototype] \(args)"
        let message = Message(
            id: "msg-user",
            role: .user,
            text: args,
            parts: [
                text("u1", args),
                .file(filePart(id: "server-file", dataURL: "data:image/png;base64,YQ==", filename: "16136.png")),
            ],
            model: nil,
            mode: nil,
            sentAtEpochMs: 1,
            promptSkills: [PromptSkill(id: "publish-prototype", name: "publish-prototype")]
        )
        let frame = DisplayFrameBuilder.build(
            sessionKey: "session-a",
            frameRevision: 1,
            sourceRevision: 1,
            displayMessages: [DisplayMessage(message: message)],
            commandCatalog: .init([
                ServerCommand(name: "publish-prototype", source: .skill, skillID: "publish-prototype"),
            ])
        )
        let serverTexts = frame.messages.flatMap { body in
            body.blocks.compactMap { block -> String? in
                if case let .text(_, text, _) = block { return text }
                return nil
            }
        }
        #expect(serverTexts == [collapsed])

        let pendingFile = filePart(id: "local-file", dataURL: "data:image/jpeg;base64,abc", filename: "16136.png")
        let pending = TimelineRow(
            id: "optimistic-photo",
            role: .user,
            text: collapsed,
            metadataLabel: "",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-photo"),
                    text: collapsed,
                    renderedMarkdown: nil
                ),
                .attachment(blockID: PresentationBlockId.direct("local-file"), file: pendingFile),
            ],
            contentRevision: ContentRevision.of(collapsed),
            layoutRevision: 1
        )
        let reconciled = project(
            frame,
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            )
        )
        #expect(reconciled.rows.map(\.id) == ["msg-user"])
        #expect(reconciled.rows.allSatisfy { !$0.isPending })
    }

    @Test func optimisticFile_reconcilesWhenLiveInboxOmitsFile() {
        let pendingFile = filePart(id: "local-file", dataURL: "data:image/jpeg;base64,abc")
        let pending = TimelineRow(
            id: "optimistic-photo",
            role: .user,
            text: "What",
            metadataLabel: "Build · MiMo V2.5 Free",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-photo"),
                    text: "What",
                    renderedMarkdown: nil
                ),
                .attachment(blockID: PresentationBlockId.direct("local-file"), file: pendingFile),
            ],
            contentRevision: ContentRevision.of("What"),
            layoutRevision: 1
        )
        let withOptimistic = project(
            displayFrame(messages: []),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            )
        )
        let serverUser = userMessage(id: "msg-photo", text: "What", parts: [text("u1", "What")])
        let reconciled = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: serverUser)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            ),
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-photo"])
        #expect(reconciled.rows.allSatisfy { !$0.isPending })
        #expect(reconciled.removedRowIDs.contains("optimistic-photo"))
        #expect(reconciled.rows[0].hasAttachments)
        #expect(reconciled.rows[0].metadataLabel == "Build · MiMo V2.5 Free")
    }

    @Test func optimisticFile_reconcilesOntoNewestTextOnlyWhenHistorySharesText() {
        let previous = userMessage(id: "msg-old", text: "What", sentAtEpochMs: 1)
        let history = project(displayFrame(messages: [DisplayMessage(message: previous)]))
        let baseline = Set(history.rows.map(\.id))
        let pendingFile = filePart(id: "local-file", dataURL: "data:image/jpeg;base64,abc")
        let pending = TimelineRow(
            id: "optimistic-photo",
            role: .user,
            text: "What",
            metadataLabel: "Build",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-photo"),
                    text: "What",
                    renderedMarkdown: nil
                ),
                .attachment(blockID: PresentationBlockId.direct("local-file"), file: pendingFile),
            ],
            contentRevision: ContentRevision.of("What"),
            layoutRevision: 1
        )
        let withOptimistic = project(
            displayFrame(messages: [DisplayMessage(message: previous)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: baseline,
                mergePending: true
            )
        )
        #expect(withOptimistic.rows.map(\.id) == ["msg-old", "optimistic-photo"])

        let live = userMessage(id: "msg-new", text: "What", sentAtEpochMs: 2)
        let reconciled = project(
            displayFrame(revision: 2, messages: [
                DisplayMessage(message: previous),
                DisplayMessage(message: live),
            ]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: baseline,
                mergePending: true
            ),
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-old", "msg-new"])
        #expect(!reconciled.rows[0].hasAttachments)
        #expect(reconciled.rows[1].hasAttachments)
        #expect(reconciled.rows[1].metadataLabel == "Build")
        #expect(reconciled.removedRowIDs.contains("optimistic-photo"))
    }

    @Test func unmatchedPendingUser_insertsBeforeStreamingAssistant() {
        let pending = TimelineRow(
            id: "optimistic-photo",
            role: .user,
            text: "What is it",
            metadataLabel: "",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-photo"),
                    text: "What is it",
                    renderedMarkdown: nil
                ),
            ],
            contentRevision: ContentRevision.of("What is it"),
            layoutRevision: 1
        )
        let assistant = makeMessage(
            id: "msg-asst",
            parts: [text("a1", "Working", isStreaming: true)],
            text: "Working"
        )
        let hey = userMessage(id: "msg-hey", text: "hey")
        let merged = project(
            displayFrame(messages: [
                DisplayMessage(message: assistant),
                DisplayMessage(message: hey),
            ]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: ["msg-asst", "msg-hey"],
                mergePending: true
            )
        )
        #expect(merged.rows.map(\.id) == ["optimistic-photo", "msg-asst", "msg-hey"])
    }

    @Test func streamingMarkdownSourceHashChange_isGrowBottomNotLayout() {
        let firstMessage = makeMessage(
            id: "msg-1",
            parts: [text("prt-1", "Hi", isStreaming: true)],
            text: "Hi"
        )
        let first = project(
            displayFrame(
                messages: [
                    DisplayMessage(
                        message: firstMessage,
                        renderedMarkdown: NativeMarkdownDocument(sourceHash: 1, blocks: [])
                    ),
                ]
            )
        )
        let secondMessage = makeMessage(
            id: "msg-1",
            parts: [text("prt-1", "Hi there", isStreaming: true)],
            text: "Hi there"
        )
        let second = project(
            displayFrame(
                revision: 2,
                messages: [
                    DisplayMessage(
                        message: secondMessage,
                        renderedMarkdown: NativeMarkdownDocument(sourceHash: 2, blocks: [])
                    ),
                ]
            ),
            previous: first
        )
        #expect(second.changedRowIDs == ["msg-1"])
        #expect(second.layoutChangedRowIDs.isEmpty)
        #expect(second.grewBottomRowIDs == ["msg-1"])
        #expect(second.layoutAffectingRowIDs.isEmpty)
        #expect(second.rows[0].layoutRevision == first.rows[0].layoutRevision)
        let kinds = TimelineApply.classify(second).kinds
        #expect(kinds.contains(.growBottom))
        #expect(!kinds.contains(.structure))
    }

    @Test func streamingReasoningGrowth_isOmittedFromTimeline() {
        let firstMessage = makeMessage(
            id: "msg-1",
            parts: [.reasoning(ReasoningPart(id: "prt-r", text: "Think", isStreaming: true))],
            text: ""
        )
        let first = project(displayFrame(messages: [DisplayMessage(message: firstMessage)]))
        let secondMessage = makeMessage(
            id: "msg-1",
            parts: [.reasoning(ReasoningPart(id: "prt-r", text: "Think harder", isStreaming: true))],
            text: ""
        )
        let second = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: secondMessage)]),
            previous: first
        )
        #expect(first.rows.isEmpty)
        #expect(second.rows.isEmpty)
        #expect(second.changedRowIDs.isEmpty)
        #expect(second.layoutChangedRowIDs.isEmpty)
        #expect(second.layoutAffectingRowIDs.isEmpty)
    }

    @Test func reasoningComplete_insertsSettledThoughtRow() {
        let firstMessage = makeMessage(
            id: "msg-1",
            parts: [.reasoning(ReasoningPart(id: "prt-r", text: "Think", isStreaming: true))],
            text: ""
        )
        let first = project(displayFrame(messages: [DisplayMessage(message: firstMessage)]))
        let secondMessage = makeMessage(
            id: "msg-1",
            parts: [
                .reasoning(
                    ReasoningPart(
                        id: "prt-r",
                        text: "Think",
                        isStreaming: false,
                        timeStartEpochMs: 1,
                        timeEndEpochMs: 2
                    )
                ),
            ],
            text: ""
        )
        let second = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: secondMessage)]),
            previous: first
        )
        #expect(first.rows.isEmpty)
        #expect(second.rows.count == 1)
        #expect(second.insertedRowIDs == ["msg-1"])
        guard case .reasoning(_, let text, let isStreaming, _) = second.rows[0].blocks.first else {
            Issue.record("expected settled reasoning row")
            return
        }
        #expect(text == "Think")
        #expect(isStreaming == false)
        let kinds = TimelineApply.classify(second).kinds
        #expect(kinds.contains(.structure))
    }

    @Test func toolTitleChange_isContentNotLayout() {
        let firstMessage = makeMessage(
            id: "msg-1",
            parts: [
                .tool(ToolPart(id: "prt-1", toolName: "task", status: .running, title: "Working…")),
            ],
            text: ""
        )
        let secondMessage = makeMessage(
            id: "msg-1",
            parts: [
                .tool(
                    ToolPart(
                        id: "prt-1",
                        toolName: "task",
                        status: .running,
                        title: "explore",
                        input: ["agent": .string("explore")]
                    )
                ),
            ],
            text: ""
        )
        let first = project(displayFrame(messages: [DisplayMessage(message: firstMessage)]))
        let second = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: secondMessage)]),
            previous: first
        )
        #expect(second.changedRowIDs == ["msg-1"])
        #expect(second.layoutChangedRowIDs.isEmpty)
        #expect(second.layoutAffectingRowIDs.isEmpty)
        #expect(second.rows[0].layoutRevision == first.rows[0].layoutRevision)
    }

    @Test func project_excludesQueuePendingUserMessage() {
        let message = userMessage(
            id: "msg-user",
            text: "Held until idle"
        ).withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let frame = project(displayFrame(messages: [DisplayMessage(message: message)]))
        #expect(frame.rows.isEmpty)
    }

    @Test func project_waitingSteerWithNoRunningTurn_showsAsPlainPrompt() {
        // v2 enqueues an idle prompt as a steer too; with no turn running it is not steering.
        let message = userMessage(
            id: "msg-user",
            text: "Waiting to steer"
        ).withPickupState(isWaitingForPickup: true, followUpDelivery: .steer)
        let frame = project(displayFrame(messages: [DisplayMessage(message: message)]))
        #expect(frame.rows.map(\.id) == ["msg-user"])
        #expect(frame.rows.first?.steer == nil)
    }

    @Test func project_showsOptimisticSteerRowAsPendingSteer() {
        let pending = TimelineRow(
            id: "optimistic-1",
            role: .user,
            text: "Hello",
            metadataLabel: "build · deepseek-v4-flash-free · high",
            pendingDelivery: .steer,
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-1"),
                    text: "Hello",
                    renderedMarkdown: nil
                ),
            ],
            contentRevision: ContentRevision.of("Hello"),
            layoutRevision: 1
        )
        let earlier = userMessage(id: "msg-user-0", text: "Earlier")
        let frame = project(
            displayFrame(revision: 1, messages: [DisplayMessage(message: earlier)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: ["msg-user-0"],
                mergePending: true
            )
        )
        #expect(frame.rows.map(\.id) == ["msg-user-0", "optimistic-1"])
        #expect(frame.rows.last?.steer == SessionChatSteer(isPending: true, showsLabel: true))
    }

    @Test func optimisticThenQueuePendingEcho_dropsOptimisticAndHidesEcho() {
        let pending = TimelineRow(
            id: "optimistic-1",
            role: .user,
            text: "Hello",
            metadataLabel: "build · deepseek-v4-flash-free · high",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.messageFallback("optimistic-1"),
                    text: "Hello",
                    renderedMarkdown: nil
                ),
            ],
            contentRevision: ContentRevision.of("Hello"),
            layoutRevision: 1
        )
        let earlier = userMessage(id: "msg-user-0", text: "Earlier")
        let withOptimistic = project(
            displayFrame(revision: 1, messages: [DisplayMessage(message: earlier)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: ["msg-user-0"],
                mergePending: true
            )
        )
        #expect(withOptimistic.rows.map(\.id) == ["msg-user-0", "optimistic-1"])

        let queuePending = userMessage(
            id: "msg-user-1",
            text: "Hello"
        ).withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let reconciled = project(
            displayFrame(
                revision: 2,
                messages: [
                    DisplayMessage(message: earlier),
                    DisplayMessage(message: queuePending),
                ]
            ),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: ["msg-user-0"],
                mergePending: true
            ),
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-user-0"])
        #expect(!reconciled.rows.contains { $0.id == "optimistic-1" })
        #expect(!reconciled.rows.contains { $0.id == "msg-user-1" })
    }

    @Test func unmatchedPending_keepsOptimisticWhenBaselineHasHiddenInboxSameText() {
        let pending = pendingUserRow(id: "optimistic-1", text: "Hold this")
        let inbox = userMessage(id: "msg-inbox", text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let inboxRow = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: inbox)])
        ).first!
        let leftover = SessionChatTimelineProjector.unmatchedPending(
            [pending],
            serverRows: [inboxRow],
            baselineIDs: [inboxRow.id]
        )
        #expect(leftover.map(\.id) == ["optimistic-1"])
    }

    @Test func unmatchedPending_dropsOptimisticWhenNewEchoArrives() {
        let pending = pendingUserRow(id: "optimistic-1", text: "Hold this")
        let inbox = userMessage(id: "msg-inbox", text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let echo = userMessage(id: "msg-echo", text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let serverRows = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [
                DisplayMessage(message: inbox),
                DisplayMessage(message: echo),
            ])
        )
        let leftover = SessionChatTimelineProjector.unmatchedPending(
            [pending],
            serverRows: serverRows,
            baselineIDs: [serverRows[0].id]
        )
        #expect(leftover.isEmpty)
    }

    @Test func project_keepsOptimisticWhenBaselineHasHiddenInboxSameText() {
        let pending = pendingUserRow(id: "optimistic-1", text: "Hold this")
        let inbox = userMessage(id: "msg-inbox", text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let inboxRow = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: inbox)])
        ).first!
        let frame = project(
            displayFrame(messages: [DisplayMessage(message: inbox)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [inboxRow.id],
                mergePending: true
            )
        )
        #expect(frame.rows.map(\.id) == ["optimistic-1"])
    }

    @Test func project_dropsOptimisticWhenNewEchoArrives() {
        let pending = pendingUserRow(id: "optimistic-1", text: "Hold this")
        let inbox = userMessage(id: "msg-inbox", text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let echo = userMessage(id: "msg-echo", text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .queue)
        let inboxRow = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: inbox)])
        ).first!
        let frame = project(
            displayFrame(messages: [
                DisplayMessage(message: inbox),
                DisplayMessage(message: echo),
            ]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [inboxRow.id],
                mergePending: true
            )
        )
        #expect(frame.rows.isEmpty)
        #expect(!frame.rows.contains { $0.id == "optimistic-1" })
    }

    @Test func project_attachmentOnlyOptimistic_dropsWhenMatchingAttachmentEchoArrives() {
        let pendingFile = FilePart(
            id: "local-file",
            filename: "notes.txt",
            mime: "text/plain",
            kind: .text,
            dataURL: "data:text/plain;base64,abc"
        )
        let pending = TimelineRow(
            id: "optimistic-file",
            role: .user,
            text: "",
            metadataLabel: "Build",
            isPending: true,
            blocks: [
                .attachment(blockID: PresentationBlockId.direct("local-file"), file: pendingFile),
            ],
            contentRevision: ContentRevision.of(""),
            layoutRevision: 1
        )
        let withOptimistic = project(
            displayFrame(messages: []),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            )
        )
        #expect(withOptimistic.rows.map(\.id) == ["optimistic-file"])

        let serverUser = userMessage(
            id: "msg-file",
            text: "",
            parts: [
                .file(
                    FilePart(
                        id: "server-file",
                        filename: "notes.txt",
                        mime: "text/plain",
                        kind: .text,
                        dataURL: "https://example.test/notes.txt"
                    )
                ),
            ]
        )
        let reconciled = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: serverUser)]),
            optimistic: OptimisticInputs(
                pendingRows: [pending],
                baselineIDs: [],
                mergePending: true
            ),
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-file"])
        #expect(!reconciled.rows.contains { $0.id == "optimistic-file" })
        #expect(reconciled.removedRowIDs.contains("optimistic-file"))
    }

    @Test func unmatchedPending_blankTextDoesNotMatchAttachmentlessServerRow() {
        let pendingFile = FilePart(
            id: "local-file",
            filename: "notes.txt",
            mime: "text/plain",
            kind: .text,
            dataURL: "local"
        )
        let pending = TimelineRow(
            id: "optimistic-file",
            role: .user,
            text: "",
            metadataLabel: "",
            isPending: true,
            blocks: [
                .attachment(blockID: PresentationBlockId.direct("local-file"), file: pendingFile),
            ],
            contentRevision: ContentRevision.of(""),
            layoutRevision: 1
        )
        let blank = userMessage(id: "msg-blank", text: "", parts: [text("u-blank", "")])
        let blankRow = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: blank)])
        ).first
        let leftover = SessionChatTimelineProjector.unmatchedPending(
            [pending],
            serverRows: blankRow.map { [$0] } ?? [],
            baselineIDs: []
        )
        #expect(leftover.map(\.id) == ["optimistic-file"])
    }

    @Test func displayedOptimisticSendRows_excludesQueuedRows() {
        let hidden = SessionChatRow(
            id: "pending-1",
            role: .user,
            text: "Hold this",
            metadataLabel: "",
            pendingDelivery: .queue,
            isPending: true
        )
        let visible = SessionChatRow(
            id: "pending-2",
            role: .user,
            text: "Just sent",
            metadataLabel: "",
            isPending: true
        )
        #expect(
            SessionChatTimelineProjector.displayedOptimisticSendRows([hidden, visible]).map(\.id)
                == ["pending-2"]
        )
        #expect(
            !SessionChatTimelineProjector.shouldMarkTimelineReadyAfterOptimisticSend(
                displayedRows: [],
                hadPriorDisplayedRows: false
            )
        )
        #expect(
            SessionChatTimelineProjector.shouldMarkTimelineReadyAfterOptimisticSend(
                displayedRows: [],
                hadPriorDisplayedRows: true
            )
        )
    }

    @Test func project_optimisticEcho_keepsOptimisticListIdentity() {
        let pending = pendingUserRow(id: "optimistic-1", text: "What do you see here")
        let optimistic = OptimisticInputs(
            pendingRows: [pending],
            baselineIDs: [],
            mergePending: true
        )
        let withOptimistic = project(displayFrame(messages: []), optimistic: optimistic)
        #expect(withOptimistic.listIDAliases.isEmpty)

        let echo = userMessage(id: "msg-1", text: "What do you see here")
        let reconciled = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: echo)]),
            optimistic: optimistic,
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-1"])
        #expect(reconciled.listIDAliases == ["msg-1": "optimistic-1"])

        let reply = makeMessage(id: "msg-2", parts: [text("a1", "A cat")], text: "A cat", sentAtEpochMs: 2)
        let later = project(
            displayFrame(revision: 3, messages: [DisplayMessage(message: echo), DisplayMessage(message: reply)]),
            previous: reconciled
        )
        #expect(later.listIDAliases == ["msg-1": "optimistic-1"])

        let cleared = project(displayFrame(revision: 4, messages: [DisplayMessage(message: reply)]), previous: later)
        #expect(cleared.listIDAliases.isEmpty)
    }

    @Test func project_imageEchoReencodedByServer_stillReplacesOptimisticRow() {
        let local = FilePart(
            id: "local-photo",
            filename: "Photo 1.png",
            mime: "image/png",
            kind: .image,
            dataURL: "",
            previewData: Data([1])
        )
        let pending = TimelineRow(
            id: "optimistic-photo",
            role: .user,
            text: "What do you see here",
            metadataLabel: "",
            isPending: true,
            blocks: [
                .text(blockID: PresentationBlockId.direct("optimistic-text"), text: "What do you see here", renderedMarkdown: nil),
                .attachment(blockID: PresentationBlockId.direct("local-photo"), file: local),
            ],
            contentRevision: ContentRevision.of("What do you see here"),
            layoutRevision: 1
        )
        let optimistic = OptimisticInputs(pendingRows: [pending], baselineIDs: [], mergePending: true)
        let withOptimistic = project(displayFrame(messages: []), optimistic: optimistic)

        let echo = userMessage(
            id: "msg-photo",
            text: "What do you see here",
            parts: [
                text("u-photo", "What do you see here"),
                .file(
                    FilePart(
                        id: "msg-photo:file:0",
                        filename: "Photo 1.png",
                        mime: "image/jpeg",
                        kind: .image,
                        dataURL: "data:image/jpeg;base64,/9j/"
                    )
                ),
            ]
        )
        let reconciled = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: echo)]),
            optimistic: optimistic,
            previous: withOptimistic
        )
        #expect(reconciled.rows.map(\.id) == ["msg-photo"])
        #expect(reconciled.listIDAliases == ["msg-photo": "optimistic-photo"])
    }

    @Test func project_steerEchoBeforeDelivery_keepsOptimisticRowShown() {
        let pending = pendingUserRow(id: "optimistic-1", text: "What do you see here")
        let optimistic = OptimisticInputs(
            pendingRows: [pending],
            baselineIDs: [],
            mergePending: true
        )
        let withOptimistic = project(displayFrame(messages: []), optimistic: optimistic)

        // v2 enqueues an idle send as a steer before delivery; that copy is hidden.
        let delivered = userMessage(id: "msg-1", text: "What do you see here")
        let waiting = delivered.withPickupState(isWaitingForPickup: true, followUpDelivery: .steer)
        let inInbox = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: waiting)]),
            optimistic: optimistic,
            previous: withOptimistic
        )
        #expect(inInbox.rows.map(\.id) == ["optimistic-1"])
        #expect(inInbox.removedRowIDs.isEmpty)
        #expect(
            SessionChatTimelineProjector.unmatchedPending(
                [pending],
                serverRows: SessionChatTimelineProjector.serverRows(
                    from: displayFrame(revision: 2, messages: [DisplayMessage(message: waiting)])
                ),
                baselineIDs: []
            ).map(\.id) == ["optimistic-1"]
        )

        let shown = project(
            displayFrame(revision: 3, messages: [DisplayMessage(message: delivered)]),
            optimistic: optimistic,
            previous: inInbox
        )
        #expect(shown.rows.map(\.id) == ["msg-1"])
        #expect(shown.listIDAliases == ["msg-1": "optimistic-1"])
    }

    @Test func project_serverRowWithoutOptimisticPredecessor_keepsOwnListIdentity() {
        let echo = userMessage(id: "msg-1", text: "Hello")
        let first = project(displayFrame(messages: [DisplayMessage(message: echo)]))
        #expect(first.listIDAliases.isEmpty)
    }

    // MARK: - Helpers

    @Test func unmatchedPending_commandRowRetiredByFirstNewUserRowWhateverItsText() {
        let pending = pendingUserRow(id: "pending-command", text: "[/review-diff] money")
        let earlier = userMessage(id: "msg-earlier", text: "[/review-diff] money")
        let echo = userMessage(id: "msg-echo", text: "Review the staged diff. Focus: money")
        let before = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: earlier)])
        )
        let after = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: earlier), DisplayMessage(message: echo)])
        )

        #expect(
            SessionChatTimelineProjector.unmatchedPending([pending], serverRows: before, baselineIDs: ["msg-earlier"])
                .map(\.id) == ["pending-command"]
        )
        #expect(
            SessionChatTimelineProjector.unmatchedPending([pending], serverRows: after, baselineIDs: ["msg-earlier"])
                .isEmpty
        )
    }

    @Test func project_commandEchoReplacesOptimisticRowOnce() {
        let pending = pendingUserRow(id: "pending-command", text: "[/review-diff] money")
        let earlier = userMessage(id: "msg-earlier", text: "Earlier")
        let echo = userMessage(id: "msg-echo", text: "Review the staged diff. Focus: money")
        let optimistic = OptimisticInputs(pendingRows: [pending], baselineIDs: ["msg-earlier"], mergePending: true)
        let sent = project(displayFrame(messages: [DisplayMessage(message: earlier)]), optimistic: optimistic)
        let echoed = project(
            displayFrame(revision: 2, messages: [DisplayMessage(message: earlier), DisplayMessage(message: echo)]),
            optimistic: optimistic,
            previous: sent
        )

        #expect(echoed.rows.map(\.id) == ["msg-earlier", "msg-echo"])
    }

    @Test func unmatchedPending_clientIDEchoRetiresRowWhateverItsText() {
        let pending = pendingUserRow(id: Self.clientID, text: "[/review] the diff")
        let serverRows = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [
                DisplayMessage(message: userMessage(id: Self.clientID, text: "Review the staged diff and list risks.")),
            ])
        )

        let leftover = SessionChatTimelineProjector.unmatchedPending(
            [pending],
            serverRows: serverRows,
            baselineIDs: []
        )

        #expect(leftover.isEmpty)
    }

    @Test func unmatchedPending_clientIDIgnoresSameTextUnderAnotherID() {
        let pending = pendingUserRow(id: Self.clientID, text: "yes")
        let serverRows = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: userMessage(id: "msg_from_another_client", text: "yes"))])
        )

        let leftover = SessionChatTimelineProjector.unmatchedPending(
            [pending],
            serverRows: serverRows,
            baselineIDs: []
        )

        #expect(leftover.map(\.id) == [Self.clientID])
    }

    @Test func unmatchedPending_clientIDWaitingSteerEchoKeepsShownRow() {
        let pending = pendingUserRow(id: Self.clientID, text: "Hold this")
        let steer = userMessage(id: Self.clientID, text: "Hold this")
            .withPickupState(isWaitingForPickup: true, followUpDelivery: .steer)
        let serverRows = SessionChatTimelineProjector.serverRows(
            from: displayFrame(messages: [DisplayMessage(message: steer)])
        )

        let leftover = SessionChatTimelineProjector.unmatchedPending(
            [pending],
            serverRows: serverRows,
            baselineIDs: []
        )

        #expect(leftover.map(\.id) == [Self.clientID])
    }

    @Test func project_clientIDEchoReplacesOptimisticRowOnce() {
        let pending = pendingUserRow(id: Self.clientID, text: "[/review] the diff")
        let optimistic = OptimisticInputs(pendingRows: [pending], baselineIDs: [], mergePending: true)
        let sent = project(displayFrame(messages: []), optimistic: optimistic)
        let echoed = project(
            displayFrame(revision: 2, messages: [
                DisplayMessage(message: userMessage(id: Self.clientID, text: "Review the staged diff and list risks.")),
            ]),
            optimistic: optimistic,
            previous: sent
        )

        #expect(echoed.rows.map(\.id) == [Self.clientID])
        #expect(echoed.rows.first?.isPending == false)
        #expect(echoed.rows.first?.text == "Review the staged diff and list risks.")
    }

    private static let clientID = "msg_19a1b2c3d4e5AbCdEfGhIjKlMn"

    @Test func duplicateMessageIDs_doNotTrapAcrossReprojection() {
        let first = makeMessage(id: "dup", role: .user, parts: [text("p1", "Hello")], text: "Hello", sentAtEpochMs: 1)
        let second = makeMessage(id: "dup", role: .user, parts: [text("p1", "Hello again")], text: "Hello again", sentAtEpochMs: 1)
        let other = makeMessage(id: "other", parts: [text("p2", "Reply")], text: "Reply", sentAtEpochMs: 2)
        let messages = [first, second, other].map { DisplayMessage(message: $0) }

        let projected = project(displayFrame(revision: 1, messages: messages))
        let reprojected = project(displayFrame(revision: 2, messages: messages), previous: projected)

        #expect(reprojected.rows.contains { $0.id == "other" })
    }

    private func project(
        _ frame: DisplayFrame,
        optimistic: OptimisticInputs = .none,
        previous: TimelineFrame? = nil
    ) -> TimelineFrame {
        SessionChatTimelineProjector.project(
            frame: frame,
            optimistic: optimistic,
            previous: previous,
            metadataLabel: { _ in "" }
        )
    }

    private func displayFrame(
        revision: UInt64 = 1,
        messages: [DisplayMessage]
    ) -> DisplayFrame {
        DisplayFrameBuilder.build(
            sessionKey: "session-a",
            frameRevision: revision,
            sourceRevision: revision,
            displayMessages: messages
        )
    }

    private func makeMessage(
        id: String,
        role: MessageRole = .assistant,
        parts: [MessagePart],
        text: String,
        sentAtEpochMs: Int64 = 1
    ) -> Message {
        Message(
            id: id,
            role: role,
            text: text,
            parts: parts,
            model: nil,
            mode: nil,
            sentAtEpochMs: sentAtEpochMs
        )
    }

    private func pendingUserRow(id: String, text: String) -> TimelineRow {
        TimelineRow(
            id: id,
            role: .user,
            text: text,
            metadataLabel: "",
            isPending: true,
            blocks: [
                .text(
                    blockID: PresentationBlockId.direct(id),
                    text: text,
                    renderedMarkdown: nil
                ),
            ],
            contentRevision: ContentRevision.of(text),
            layoutRevision: 1
        )
    }

    private func userMessage(
        id: String,
        text: String,
        sentAtEpochMs: Int64? = 1,
        parts: [MessagePart]? = nil
    ) -> Message {
        Message(
            id: id,
            role: .user,
            text: text,
            parts: parts ?? [self.text("u-\(id)", text)],
            model: nil,
            mode: nil,
            sentAtEpochMs: sentAtEpochMs
        )
    }

    private func filePart(id: String, dataURL: String, filename: String = "IMG_1234.JPG") -> FilePart {
        FilePart(
            id: id,
            filename: filename,
            mime: "image/jpeg",
            kind: .image,
            dataURL: dataURL
        )
    }

    private func text(_ id: String, _ value: String, isStreaming: Bool = false) -> MessagePart {
        .text(TextPart(id: id, text: value, isStreaming: isStreaming))
    }
}
