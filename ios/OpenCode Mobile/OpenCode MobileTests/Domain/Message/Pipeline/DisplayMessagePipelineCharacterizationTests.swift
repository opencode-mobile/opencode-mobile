import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite(.serialized)
@MainActor
struct DisplayMessagePipelineCharacterizationTests {
    @Test func smallFinalHistoryPublishesSinglePreparedFrame() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("hi")], isFromCache: false))
        // Reads with `first` so a missing frame fails the expectation instead of crashing.
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(collector.emissions.count == 1)
        #expect(collector.emissions.first?.first?.text == "hi")
        #expect(harness.preparer.prepareMessagesInvocations.count == 1)
        #expect(harness.preparer.prepareMessagesInvocations.first?.mode == .final)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func finishedTextRunKeepsMarkdownWhileALaterRunStreams() async {
        let source = ControllableSnapshotSource()
        let pipeline = DisplayMessagePipeline(
            snapshotSource: source,
            contentPreparer: MessageContentPreparer(),
            clock: ControllablePipelineClock(holdSleep: false),
            decorationCache: BlockDecorationCache(maxEntries: 32)
        )
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }
        let reply = textRunAssistant(
            id: "a1",
            parts: [
                .text(TextPart(id: "prt-plan", text: textRunPlan, isStreaming: false)),
                .tool(ToolPart(id: "prt-read", toolName: "read", status: .completed)),
                .text(TextPart(id: "prt-now", text: "Checking **now**", isStreaming: true)),
            ]
        )

        await source.emit(.messages([reply], isFromCache: false))

        let planID = PresentationBlockId.mergedText(["prt-plan"])
        let formatted = await waitUntil { collector.emissions.last?.first?.textRunMarkdown[planID] != nil }
        #expect(formatted, "the finished run has no markdown")

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func replyFinishedInTheFrameThatStartsTheNextTurnStillRendersMarkdown() async {
        let source = ControllableSnapshotSource()
        let pipeline = DisplayMessagePipeline(
            snapshotSource: source,
            contentPreparer: MessageContentPreparer(),
            clock: ControllablePipelineClock(holdSleep: false),
            decorationCache: BlockDecorationCache(maxEntries: 32)
        )
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }
        await source.emit(.messages([
            textRunAssistant(id: "a1", parts: [.text(TextPart(id: "prt-a1", text: "## Pl", isStreaming: true))]),
        ], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }

        // The reply's last tokens and the next turn's first arrive together, so the pass that
        // finishes the reply never runs before the next streaming frame.
        await source.emit(.messages([
            textRunAssistant(id: "a1", parts: [.text(TextPart(id: "prt-a1", text: textRunPlan, isStreaming: false))]),
            textRunAssistant(id: "a2", parts: [.text(TextPart(id: "prt-a2", text: "Next", isStreaming: true))]),
        ], isFromCache: false))

        let finishedFrame = await waitUntil { collector.emissions.last?.count == 2 }
        #expect(finishedFrame)
        let finished = collector.emissions.last?.first { $0.id == "a1" }
        #expect(finished?.text == textRunPlan)
        #expect(finished?.renderedMarkdown != nil, "the finished reply has no markdown")

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func identicalNonStreamingSnapshot_doesNotPrepareAgain() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }
        let messages = [plainAssistant("hi")]
        await harness.source.emit(.messages(messages, isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        #expect(harness.preparer.prepareMessagesInvocations.count == 1)

        await harness.source.emit(.messages(messages, isFromCache: false))
        try? await Task.sleep(for: .milliseconds(20))
        #expect(harness.preparer.prepareMessagesInvocations.count == 1)
        #expect(collector.emissions.count == 1)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func largeHistoryPublishesFormatFirstThenAtMostTwoEnrichmentFrames() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        let history = (1...5).map { index in
            markdownAssistant(
                id: "msg-\(index)",
                text: "# Heading \(index)\n\n" + String(repeating: "Some prose with `code`. ", count: 80)
            )
        }
        #expect(
            history.reduce(0) { $0 + $1.text.count }
                >= MessageContentPreparer.historyPlainFirstMarkdownCharacterThreshold
        )

        await harness.source.emit(.messages(history, isFromCache: false))
        // Newest-first HistoryPlainFirst: newest message frame, then remaining history.
        let formatFirst = await waitUntil {
            collector.emissions.count == 2
                && collector.emissions[0].last?.renderedMarkdown != nil
                && collector.emissions[1].allSatisfy { $0.renderedMarkdown != nil }
        }
        #expect(formatFirst)
        #expect(harness.preparer.prepareMessagesInvocations[0].mode == .historyPlainFirst)
        let enrichmentParked = await waitUntil { harness.clock.pendingSleep == .milliseconds(48) }
        #expect(enrichmentParked)
        #expect(harness.clock.pendingSleep == .milliseconds(48))

        harness.clock.releaseSleep()
        let enriched = await waitUntil {
            collector.emissions.count >= 3
                && collector.emissions.last?.allSatisfy { $0.renderedMarkdown != nil } == true
        }
        #expect(enriched)

        let enrichmentFrames = Array(collector.emissions.dropFirst(2))
        #expect(enrichmentFrames.count <= 2)
        #expect(enrichmentFrames.last?.count == 5)
        #expect(enrichmentFrames.last?.allSatisfy { $0.renderedMarkdown != nil } == true)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func firstHistoryFrameFormatsTheWholeNewestTurn() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }
        let body = String(repeating: "Some prose with `code` and **bold**. ", count: 40)
        let history = [
            userPrompt(id: "old-prompt"),
            markdownAssistant(id: "old-reply", text: body),
            userPrompt(id: "prompt"),
            markdownAssistant(id: "step-1", text: body),
            markdownAssistant(id: "step-2", text: body),
            userPrompt(id: "shell-finished", isSynthetic: true),
            markdownAssistant(id: "step-3", text: body),
            markdownAssistant(id: "step-4", text: body),
            markdownAssistant(id: "step-5", text: body),
        ]

        await harness.source.emit(.messages(history, isFromCache: false))
        let published = await waitUntil { !collector.emissions.isEmpty }
        #expect(published)
        #expect(
            collector.emissions.first?.filter { $0.renderedMarkdown != nil }.map(\.id)
                == ["step-1", "step-2", "step-3", "step-4", "step-5"]
        )

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func firstHistoryFrameAddsWholeEarlierTurnsWhenTheNewestIsShort() {
        let history = [
            userPrompt(id: "prompt-1"),
            markdownAssistant(id: "reply-1", text: "**one**"),
            userPrompt(id: "prompt-2"),
            markdownAssistant(id: "reply-2a", text: "**two**"),
            markdownAssistant(id: "reply-2b", text: "**two**"),
            markdownAssistant(id: "reply-2c", text: "**two**"),
            userPrompt(id: "prompt-3"),
            markdownAssistant(id: "reply-3", text: "**three**"),
        ]

        #expect(newestTurnMarkdownMessages(history).map(\.id) == ["reply-3", "reply-2c", "reply-2b", "reply-2a"])
    }

    @Test func largeSingleMessageHistoryPublishesFormatFirstThenOneViewportEnrichment() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([largeMarkdownAssistant(id: "msg-1")], isFromCache: false))
        // Newest-first publishes the single message, then the remaining plain-first pass.
        let formatFirst = await waitUntil {
            collector.emissions.count == 2
                && collector.emissions.last?.first?.renderedMarkdown != nil
        }
        #expect(formatFirst)
        let enrichmentParked = await waitUntil { harness.clock.pendingSleep == .milliseconds(48) }
        #expect(enrichmentParked)
        #expect(harness.clock.pendingSleep == .milliseconds(48))
        harness.clock.releaseSleep()
        let enriched = await waitUntil { collector.emissions.count >= 3 }
        #expect(enriched)
        #expect(collector.emissions.last?.first?.renderedMarkdown != nil)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func streamingPublishesAfterQuietWindowUnderDeterministicClock() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "Hello")], isFromCache: false))
        let waiting = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(waiting)
        #expect(collector.emissions.isEmpty)
        #expect(harness.clock.pendingSleep == .nanoseconds(Int64(streamingPrepareDebounceNs)))

        harness.clock.releaseSleep()
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(collector.emissions[0].first?.text == "Hello")
        #expect(collector.emissions[0].first?.isStreaming == true)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func streamingCoalescesDeltasInsideOpenWindow() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()
        harness.clock.resetSleepCallCount()

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "Hel")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(collector.emissions.isEmpty)

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "Hello")], isFromCache: false))
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "Hello world")], isFromCache: false))
        #expect(collector.emissions.isEmpty)
        #expect(harness.clock.sleepCallCount == 1)
        #expect(harness.clock.pendingSleep == .nanoseconds(Int64(streamingPrepareDebounceNs)))

        harness.clock.releaseSleep()
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(collector.emissions[0].first?.text == "Hello world")
        #expect(collector.emissions[0].first?.isStreaming == true)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func streamingFlushesWhenMaxBatchAgeExceeded() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "A")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        harness.clock.releaseSleep()
        _ = await waitUntil { collector.emissions.count == 1 }

        harness.clock.advance(by: streamingPrepareMaxBatchDuration)
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "AB")], isFromCache: false))
        let published = await waitUntil { collector.emissions.count == 2 }
        #expect(published)
        #expect(collector.emissions[1].first?.text == "AB")

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func finalizationPublishesPlaceholderThenFinal() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "# Hi")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()

        await harness.source.emit(.messages([finalAssistant(id: "msg-1", text: "# Hi")], isFromCache: false))
        let published = await waitUntil { collector.emissions.count == 2 }
        #expect(published)
        #expect(
            harness.preparer.prepareMessagesInvocations.map(\.mode)
                == [.finalPlaceholder, .final]
        )

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func loadFailurePublishesLoadFailedAndDropsPendingWork() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "pending")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(collector.emissions.isEmpty)

        await harness.source.emit(.loadFailed(TestPipelineError.boom))
        let failed = await waitUntil {
            collector.failures.count == 1
        }
        #expect(failed)

        if harness.clock.pendingSleep != nil {
            harness.clock.releaseSleep()
        }
        try? await Task.sleep(for: .milliseconds(20))
        #expect(collector.emissions.isEmpty)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func observationCompletionDropsPendingStreamingSnapshot() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "flush-me")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(collector.emissions.isEmpty)

        harness.source.finish()
        try? await Task.sleep(for: .milliseconds(30))
        #expect(collector.emissions.isEmpty)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func stalePrepareDoesNotPublishAfterNewerSnapshot() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        harness.preparer.holdNextPrepareMessages()
        await harness.source.emit(.messages([plainAssistant("one")], isFromCache: false))
        let held = await waitUntil { harness.preparer.hasPendingPrepareMessagesHold }
        #expect(held)
        #expect(collector.emissions.isEmpty)

        await harness.source.emit(.messages([plainAssistant("two")], isFromCache: false))
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(collector.emissions[0].first?.text == "two")

        harness.preparer.releaseNextPrepareMessages()
        try? await Task.sleep(for: .milliseconds(30))
        #expect(collector.emissions.count == 1)
        #expect(collector.emissions[0].first?.text == "two")

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func repeatedCancellationStressNeverPublishesHeldStalePreparation() async {
        for index in 0..<12 {
            let harness = Harness()
            let collector = CharacterizationDisplayCollector()
            let task = Task {
                await collector.collect(
                    harness.pipeline.observeDisplayMessages(sessionID: "ses-stress-\(index)", directory: nil)
                )
            }

            harness.preparer.holdNextPrepareMessages()
            await harness.source.emit(.messages([plainAssistant("stale-\(index)")], isFromCache: false))
            #expect(await waitUntil { harness.preparer.hasPendingPrepareMessagesHold })

            let currentText = "current-\(index)"
            await harness.source.emit(.messages([plainAssistant(currentText)], isFromCache: false))
            #expect(await waitUntil { collector.emissions.last?.first?.text == currentText })
            let emissionCount = collector.emissions.count

            harness.preparer.releaseNextPrepareMessages()
            try? await Task.sleep(for: .milliseconds(10))
            #expect(collector.emissions.count == emissionCount)
            #expect(collector.emissions.last?.first?.text == currentText)

            task.cancel()
            harness.source.finish()
            _ = await waitUntil { collector.isFinished }
        }
    }

    @Test func cancelledEnrichmentPrepareDoesNotPublishAfterNewerLiveSnapshot() async {
        let harness = Harness(holdSleep: true)
        // Needs a published plain-first baseline before parking enrich.
        guard !MessageContentPreparer.holdReadyUntilNewestMarkdown else { return }

        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([largeMarkdownAssistant(id: "history")], isFromCache: false))
        // Newest-first publishes plain-first before enrichment is scheduled.
        let plainFirst = await waitUntil { collector.emissions.count == 2 }
        #expect(plainFirst)
        let enrichmentParked = await waitUntil { harness.clock.pendingSleep == .milliseconds(48) }
        #expect(enrichmentParked)
        #expect(harness.clock.pendingSleep == .milliseconds(48))

        // Hold the enrichment prepare (not plain-first) after the 48ms gate is parked.
        harness.preparer.holdNextPrepareMessage()
        harness.clock.releaseSleep()
        let held = await waitUntil { harness.preparer.hasPendingPrepareMessageHold }
        #expect(held)

        await harness.source.emit(.messages([streamingAssistant(id: "live", text: "token")], isFromCache: false))
        let streamingParked = await waitUntil {
            harness.clock.pendingSleep == .nanoseconds(Int64(streamingPrepareDebounceNs))
        }
        #expect(streamingParked)
        harness.clock.releaseSleep()
        let livePublished = await waitUntil { collector.emissions.count >= 3 }
        #expect(livePublished)
        let emissionsBeforeRelease = collector.emissions.count

        harness.preparer.releaseNextPrepareMessage()
        if harness.clock.pendingSleep != nil {
            harness.clock.releaseSleep()
        }
        try? await Task.sleep(for: .milliseconds(30))
        #expect(collector.emissions.count == emissionsBeforeRelease)
        #expect(!harness.preparer.hasPendingPrepareMessageHold)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func blockedPreparerDoesNotDelayPlainStreamingTextLane() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()

        harness.preparer.holdNextPrepareMessages()
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "# Hello")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(collector.emissions.isEmpty)

        harness.clock.releaseSleep()
        let plainPublished = await waitUntil { collector.emissions.count == 1 }
        #expect(plainPublished)
        #expect(collector.emissions[0].first?.text == "# Hello")
        #expect(collector.emissions[0].first?.isStreaming == true)
        // Structure-first paints markdown chrome without waiting on highlighting.
        #expect(collector.emissions[0].first?.renderedMarkdown != nil)

        harness.clock.advance(by: streamingPrepareMaxBatchDuration)
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "# Hello world")], isFromCache: false))
        let secondPlain = await waitUntil { collector.emissions.count == 2 }
        #expect(secondPlain)
        #expect(collector.emissions[1].first?.text == "# Hello world")
        #expect(collector.emissions[1].first?.renderedMarkdown != nil)

        harness.preparer.releaseNextPrepareMessages()
        if harness.clock.pendingSleep != nil {
            harness.clock.releaseSleep()
        }
        try? await Task.sleep(for: .milliseconds(30))
        #expect(collector.emissions.last?.first?.text == "# Hello world")

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func slowPreparer_doesNotBlockStructureFirstStreamingLane() async {
        let harness = Harness(holdSleep: true)
        harness.preparer.minimumPrepareDelay = .seconds(5)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()

        harness.preparer.holdNextPrepareMessages()
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "# Stream")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        harness.clock.releaseSleep()
        let first = await waitUntil { collector.emissions.last?.first?.text == "# Stream" }
        #expect(first)

        harness.clock.advance(by: streamingPrepareMaxBatchDuration)
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "# Stream more")], isFromCache: false))
        let second = await waitUntil { collector.emissions.last?.first?.text == "# Stream more" }
        #expect(second)

        harness.preparer.releaseNextPrepareMessages()
        if harness.clock.pendingSleep != nil {
            harness.clock.releaseSleep()
        }
        try? await Task.sleep(for: .milliseconds(30))
        #expect(collector.emissions.last?.first?.text == "# Stream more")

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func streamingColorsReuseTheStructureParse() async {
        let source = ControllableSnapshotSource()
        let pipeline = DisplayMessagePipeline(
            snapshotSource: source,
            contentPreparer: MessageContentPreparer(),
            clock: ControllablePipelineClock(holdSleep: false),
            decorationCache: BlockDecorationCache(maxEntries: 32)
        )
        let fenced = "```swift\nlet reuseStreamingParse = 42\n```"
        let collector = CharacterizationDisplayCollector()
        await confirmation("one parse for both frames", expectedCount: 1) { parsed in
            let probe = MarkdownInputProbe.observe { stage, text in
                if case .parse = stage, text == fenced { parsed() }
            }
            defer { MarkdownInputProbe.stopObserving(probe) }
            let task = Task {
                await collector.collect(pipeline.observeDisplayMessages(sessionID: "ses-reuse", directory: nil))
            }
            await source.emit(.messages([streamingAssistant(id: "reuse", text: fenced)], isFromCache: false))
            let colored = await waitUntil {
                guard case .codeBlock(_, _, let spans) = collector.emissions.last?.first?.renderedMarkdown?.blocks.first
                else { return false }
                return !spans.isEmpty
            }
            #expect(colored)
            task.cancel()
            await task.value
        }
    }

    @Test func structureFirstStreamingPublishesCodeBlockChromeBeforeHighlighting() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }
        let fenced = """
        ```javascript
        const x = 1
        ```
        """

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()

        harness.preparer.holdNextPrepareMessages()
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: fenced)], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        harness.clock.releaseSleep()
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        let doc = collector.emissions[0].first?.renderedMarkdown
        #expect(doc != nil)
        let hasCode = doc?.blocks.contains { block in
            if case .codeBlock = block { return true }
            return false
        } ?? false
        #expect(hasCode)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func structureFirstStreamingPreservesSiblingAwaitingTextMateUpgrade() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        let history = (1...5).map { index in
            markdownAssistant(
                id: "hist-\(index)",
                text: "# Heading \(index)\n\n" + String(repeating: "Some prose with `code`. ", count: 80)
            )
        }
        precondition(
            history.reduce(0) { $0 + $1.text.count }
                >= MessageContentPreparer.historyPlainFirstMarkdownCharacterThreshold
        )

        await harness.source.emit(.messages(history, isFromCache: false))
        let formatFirstReady = await waitUntil {
            collector.emissions.last?.allSatisfy { $0.awaitingTextMateUpgrade } == true
        }
        #expect(formatFirstReady)

        collector.emissions.removeAll()
        let fenced = """
        ```javascript
        const x = 1
        ```
        """
        await harness.source.emit(
            .messages(history + [streamingAssistant(id: "stream-1", text: fenced)], isFromCache: false)
        )
        let streamingParked = await waitUntil {
            harness.clock.pendingSleep == .nanoseconds(Int64(streamingPrepareDebounceNs))
        }
        #expect(streamingParked)
        harness.clock.releaseSleep()
        let preserved = await waitUntil {
            guard let frame = collector.emissions.last else { return false }
            let siblings = frame.filter { $0.id.hasPrefix("hist-") }
            return siblings.count == 5
                && siblings.allSatisfy { $0.awaitingTextMateUpgrade && $0.renderedMarkdown != nil }
                && frame.contains { $0.id == "stream-1" }
        }
        #expect(preserved)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func largeStreamingStillFormatsMarkdownStructure() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        let largeText = "# " + String(
            repeating: "x",
            count: MessageContentPreparer.streamingPlainTextCharacterThreshold
        )
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: largeText)], isFromCache: false))
        let streamed = await waitUntil { collector.emissions.count >= 1 }
        #expect(streamed)
        #expect(collector.emissions.contains { frame in
            frame.contains { $0.renderedMarkdown != nil }
        })

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func largeStreamingSkipsDecorationUntilFinalization() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        let largeText = "# " + String(
            repeating: "x",
            count: MessageContentPreparer.streamingPlainTextCharacterThreshold
        )
        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: largeText)], isFromCache: false))
        let streamed = await waitUntil { collector.emissions.count >= 1 }
        #expect(streamed)
        #expect(harness.preparer.prepareMessagesInvocations.allSatisfy { $0.mode != .streaming })

        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()
        await harness.source.emit(.messages([finalAssistant(id: "msg-1", text: largeText)], isFromCache: false))
        let finalized = await waitUntil { collector.emissions.count == 2 }
        #expect(finalized)
        #expect(
            harness.preparer.prepareMessagesInvocations.map(\.mode)
                == [.finalPlaceholder, .final]
        )

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    /// Dense max-batch deltas must not cancel every in-flight prepare before publish.
    /// Repro: overlapping prepares under continuous streaming (see ses_06118 logs).
    @Test func denseStreamingMaxBatchPublishesProgressively() async {
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()

        harness.clock.advance(by: streamingPrepareMaxBatchDuration)
        harness.preparer.minimumPrepareDelay = .milliseconds(40)

        for count in 1 ... 8 {
            let text = String(repeating: "x", count: count)
            await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: text)], isFromCache: false))
            // Lets a quiet-window publish run between deltas, as on a live stream.
            await Task.yield()
        }

        // The last delta lands through a quiet-window task that can still be running here.
        let published = await waitUntil {
            collector.emissions.last?.first?.text == "xxxxxxxx"
        }
        #expect(published)
        #expect(collector.emissions.count >= 2)
        #expect(collector.emissions.last?.first?.text == "xxxxxxxx")
        #expect(collector.emissions.last?.first?.isStreaming == true)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func cacheSyncConfirmed_clearsFromCacheFlagBeforeInFlightPublish() async {
        // Regression: CacheSyncConfirmed must clear sourceIsFromCache so an
        // in-flight cache-seed prepare cannot publish Syncing again.
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        harness.preparer.holdNextPrepareMessages()
        await harness.source.emit(.messages([plainAssistant("cached")], isFromCache: true))
        let held = await waitUntil { harness.preparer.hasPendingPrepareMessagesHold }
        #expect(held)
        #expect(collector.emissions.isEmpty)

        await harness.source.emit(.cacheSyncConfirmed)
        let confirmed = await waitUntil { collector.sawCacheSyncConfirmed }
        #expect(confirmed)

        harness.preparer.releaseNextPrepareMessages()
        let published = await waitUntil {
            collector.emissions.count == 1 && collector.fromCacheFlags.last == false
        }
        #expect(published)
        #expect(collector.emissions[0].first?.text == "cached")
        #expect(collector.fromCacheFlags == [false])

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func networkFrameIdenticalToCacheSeed_confirmsCacheSync() async {
        // Regression: a network frame equal to the cache-seeded one was skipped as a
        // no-op without confirming the cache, leaving Syncing… up (compacted v2 tail).
        let harness = Harness()
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("cached")], isFromCache: true))
        let seeded = await waitUntil { collector.fromCacheFlags == [true] }
        #expect(seeded)

        await harness.source.emit(.messages([plainAssistant("cached")], isFromCache: false))
        let confirmed = await waitUntil { collector.sawCacheSyncConfirmed }
        #expect(confirmed)
        #expect(collector.fromCacheFlags == [true])

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func reasoningDeltasShareOnePublishInsideOpenWindow() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        // The first live frame is never held back.
        await harness.source.emit(.messages([plainAssistant("seed"), reasoningAssistant("a")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 2 }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()
        harness.clock.resetSleepCallCount()

        for thought in ["ab", "abc", "abcd"] {
            await harness.source.emit(
                .messages([plainAssistant("seed"), reasoningAssistant(thought)], isFromCache: false)
            )
        }
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(collector.emissions.isEmpty)
        #expect(harness.preparer.prepareMessagesInvocations.isEmpty)
        #expect(harness.clock.sleepCallCount == 1)
        #expect(harness.clock.pendingSleep == .nanoseconds(Int64(streamingPrepareDebounceNs)))

        harness.clock.releaseSleep()
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(harness.preparer.prepareMessagesInvocations.count == 1)
        #expect(collector.emissions.first?.last?.message == reasoningAssistant("abcd"))

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func toolArgumentDeltasShareOnePublishInsideOpenWindow() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        await harness.source.emit(.messages([plainAssistant("seed"), receivingTool("{")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 2 }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()

        await harness.source.emit(.messages([plainAssistant("seed"), receivingTool("{\"con")], isFromCache: false))
        await harness.source.emit(
            .messages([plainAssistant("seed"), receivingTool("{\"content")], isFromCache: false)
        )
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        #expect(collector.emissions.isEmpty)

        harness.clock.releaseSleep()
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(harness.preparer.prepareMessagesInvocations.count == 1)
        #expect(collector.emissions.first?.last?.message == receivingTool("{\"content"))

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func liveDeltaPublishesAtOnceWhenMaxBatchAgeExceeded() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        await harness.source.emit(.messages([plainAssistant("seed"), reasoningAssistant("a")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 2 }
        collector.emissions.removeAll()
        harness.clock.resetSleepCallCount()

        harness.clock.advance(by: streamingPrepareMaxBatchDuration)
        await harness.source.emit(.messages([plainAssistant("seed"), reasoningAssistant("ab")], isFromCache: false))
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        #expect(harness.clock.sleepCallCount == 0)
        #expect(collector.emissions.first?.last?.message == reasoningAssistant("ab"))

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func settledSnapshotReplacesAHeldLiveDelta() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([plainAssistant("seed")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        await harness.source.emit(.messages([plainAssistant("seed"), reasoningAssistant("a")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 2 }
        await harness.source.emit(.messages([plainAssistant("seed"), reasoningAssistant("ab")], isFromCache: false))
        _ = await waitUntil { harness.clock.pendingSleep != nil }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()

        // The thought ends: published at once, and the held frame never follows it.
        let settled = [plainAssistant("seed"), reasoningAssistant("abc", isStreaming: false)]
        await harness.source.emit(.messages(settled, isFromCache: false))
        let published = await waitUntil { collector.emissions.count == 1 }
        #expect(published)
        harness.clock.releaseSleep()
        _ = await waitUntil { harness.clock.pendingSleep == nil }
        await Task.yield()

        #expect(collector.emissions.count == 1)
        #expect(collector.emissions.first?.map(\.message) == settled)
        #expect(harness.preparer.prepareMessagesInvocations.count == 1)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func textStreamEndingIntoReasoningFinalizesAtOnce() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        await harness.source.emit(.messages([streamingAssistant(id: "msg-1", text: "# Hi")], isFromCache: false))
        _ = await waitUntil { collector.emissions.count == 1 }
        collector.emissions.removeAll()
        harness.preparer.prepareMessagesInvocations.removeAll()
        harness.clock.resetSleepCallCount()

        await harness.source.emit(
            .messages([finalAssistant(id: "msg-1", text: "# Hi"), reasoningAssistant("a")], isFromCache: false)
        )
        let published = await waitUntil { collector.emissions.count == 2 }
        #expect(published)
        #expect(harness.clock.sleepCallCount == 0)
        #expect(harness.preparer.prepareMessagesInvocations.map(\.mode) == [.finalPlaceholder, .final])

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func cacheSeededLiveDeltaIsNotHeldAndStillConfirms() async {
        let harness = Harness(holdSleep: true)
        let collector = CharacterizationDisplayCollector()
        let task = Task {
            await collector.collect(harness.pipeline.observeDisplayMessages(sessionID: "ses-1", directory: nil))
        }

        let cached = [plainAssistant("seed"), reasoningAssistant("a")]
        await harness.source.emit(.messages(cached, isFromCache: true))
        _ = await waitUntil { collector.fromCacheFlags.last == true }
        harness.clock.resetSleepCallCount()

        await harness.source.emit(.messages(cached, isFromCache: false))
        let confirmed = await waitUntil { collector.sawCacheSyncConfirmed }
        #expect(confirmed)
        #expect(harness.clock.sleepCallCount == 0)

        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }
}

@MainActor
private final class Harness {
    let source = ControllableSnapshotSource()
    let preparer = ControllableDisplayMessagePreparing()
    let clock: ControllablePipelineClock
    let pipeline: DisplayMessagePipeline

    init(holdSleep: Bool = false) {
        let clock = ControllablePipelineClock(holdSleep: holdSleep)
        self.clock = clock
        self.pipeline = DisplayMessagePipeline(
            snapshotSource: source,
            contentPreparer: preparer,
            clock: clock
        )
    }
}

private final class ControllableSnapshotSource: DisplayMessageSnapshotSource, @unchecked Sendable {
    private struct QueuedEmit {
        let id: UUID
        let update: MessageListUpdate
        let claim: CheckedContinuation<UInt64?, Never>
    }

    private struct EpochWait {
        let id: UUID
        let after: UInt64
        let continuation: CheckedContinuation<Void, Never>
    }

    private let lock = NSLock()
    private var pullEpoch: UInt64 = 0
    private var queue: [QueuedEmit] = []
    private var waitingPull: CheckedContinuation<MessageListUpdate?, Never>?
    private var epochWaits: [EpochWait] = []
    private var finished = false
    private lazy var stream: AsyncStream<MessageListUpdate> = AsyncStream(unfolding: { [weak self] in
        guard let self else { return nil }
        return await self.pull()
    }, onCancel: { [weak self] in
        self?.finish()
    })

    func observeMessages(sessionID: String, directory: String?) -> AsyncStream<MessageListUpdate> {
        stream
    }

    /// Hands `update` to the consumer and returns once it pulls again. Waits on the consumer,
    /// not on time; the backstop only ends an emit a stuck pipeline never takes.
    func emit(_ update: MessageListUpdate, sourceLocation: SourceLocation = #_sourceLocation) async {
        let id = UUID()
        let backstop = Task { [weak self] in
            try? await Task.sleep(for: AwaitCondition.backstop)
            guard !Task.isCancelled, let self, self.expire(id) else { return }
            Issue.record("the pipeline never took the update", sourceLocation: sourceLocation)
        }
        defer { backstop.cancel() }
        guard let deliveryPull = await deliver(update, id: id) else { return }
        // Wait until the consumer pulls again, so the for-await body has stored this update.
        await waitUntilPulledAgain(after: deliveryPull, id: id)
    }

    func finish() {
        lock.lock()
        finished = true
        let pull = waitingPull
        waitingPull = nil
        let queued = queue
        queue.removeAll()
        let waits = epochWaits
        epochWaits.removeAll()
        lock.unlock()
        pull?.resume(returning: nil)
        for item in queued {
            item.claim.resume(returning: nil)
        }
        for wait in waits {
            wait.continuation.resume()
        }
    }

    private func pull() async -> MessageListUpdate? {
        lock.lock()
        pullEpoch &+= 1
        let epoch = pullEpoch
        let readyWaits = takeReadyEpochWaitsLocked()
        if !queue.isEmpty {
            let item = queue.removeFirst()
            lock.unlock()
            resume(readyWaits)
            item.claim.resume(returning: epoch)
            return item.update
        }
        if finished {
            lock.unlock()
            resume(readyWaits)
            return nil
        }
        lock.unlock()
        resume(readyWaits)
        return await withCheckedContinuation { (continuation: CheckedContinuation<MessageListUpdate?, Never>) in
            self.lock.lock()
            if !self.queue.isEmpty {
                let item = self.queue.removeFirst()
                self.lock.unlock()
                item.claim.resume(returning: epoch)
                continuation.resume(returning: item.update)
                return
            }
            if self.finished {
                self.lock.unlock()
                continuation.resume(returning: nil)
                return
            }
            self.waitingPull = continuation
            self.lock.unlock()
        }
    }

    private func deliver(_ update: MessageListUpdate, id: UUID) async -> UInt64? {
        await withCheckedContinuation { (continuation: CheckedContinuation<UInt64?, Never>) in
            self.lock.lock()
            if let pull = self.waitingPull {
                let epoch = self.pullEpoch
                self.waitingPull = nil
                self.lock.unlock()
                pull.resume(returning: update)
                continuation.resume(returning: epoch)
                return
            }
            if self.finished {
                self.lock.unlock()
                continuation.resume(returning: nil)
                return
            }
            self.queue.append(QueuedEmit(id: id, update: update, claim: continuation))
            self.lock.unlock()
        }
    }

    private func waitUntilPulledAgain(after deliveryPull: UInt64, id: UUID) async {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            self.lock.lock()
            if self.pullEpoch > deliveryPull || self.finished {
                self.lock.unlock()
                continuation.resume()
                return
            }
            self.epochWaits.append(
                EpochWait(id: id, after: deliveryPull, continuation: continuation)
            )
            self.lock.unlock()
        }
    }

    private func takeReadyEpochWaitsLocked() -> [EpochWait] {
        let ready = epochWaits.filter { pullEpoch > $0.after || finished }
        if ready.isEmpty { return [] }
        let ids = Set(ready.map(\.id))
        epochWaits.removeAll { ids.contains($0.id) }
        return ready
    }

    private func resume(_ waits: [EpochWait]) {
        for wait in waits {
            wait.continuation.resume()
        }
    }

    /// Ends emit `id` if it is still waiting; true when it was.
    private func expire(_ id: UUID) -> Bool {
        lock.lock()
        let item = queue.firstIndex(where: { $0.id == id }).map { queue.remove(at: $0) }
        let wait = epochWaits.firstIndex(where: { $0.id == id }).map { epochWaits.remove(at: $0) }
        lock.unlock()
        item?.claim.resume(returning: nil)
        wait?.continuation.resume()
        return item != nil || wait != nil
    }
}

private final class ControllableDisplayMessagePreparing: DisplayMessagePreparing, @unchecked Sendable {
    struct PrepareMessagesInvocation: Sendable {
        let mode: MessagePreparationMode
    }

    private let lock = NSLock()
    private var _prepareMessagesInvocations: [PrepareMessagesInvocation] = []
    private var prepareMessagesHold: CheckedContinuation<Void, Never>?
    private var prepareMessageHold: CheckedContinuation<Void, Never>?
    private var holdNextPrepareMessagesRequested = false
    private var holdNextPrepareMessageRequested = false
    private var documentSerial = 1
    /// Wall-clock delay inside `prepareMessages` so dense intake can overlap prepares.
    var minimumPrepareDelay: Duration?

    var prepareMessagesInvocations: [PrepareMessagesInvocation] {
        get {
            lock.lock()
            defer { lock.unlock() }
            return _prepareMessagesInvocations
        }
        set {
            lock.lock()
            _prepareMessagesInvocations = newValue
            lock.unlock()
            pipelineChanges.notify()
        }
    }

    var hasPendingPrepareMessagesHold: Bool {
        lock.lock()
        defer { lock.unlock() }
        return prepareMessagesHold != nil
    }

    var hasPendingPrepareMessageHold: Bool {
        lock.lock()
        defer { lock.unlock() }
        return prepareMessageHold != nil
    }

    func holdNextPrepareMessages() {
        lock.lock()
        holdNextPrepareMessagesRequested = true
        lock.unlock()
        pipelineChanges.notify()
    }

    func releaseNextPrepareMessages() {
        lock.lock()
        let continuation = prepareMessagesHold
        prepareMessagesHold = nil
        holdNextPrepareMessagesRequested = false
        lock.unlock()
        pipelineChanges.notify()
        continuation?.resume()
    }

    func holdNextPrepareMessage() {
        lock.lock()
        holdNextPrepareMessageRequested = true
        lock.unlock()
        pipelineChanges.notify()
    }

    func releaseNextPrepareMessage() {
        lock.lock()
        let continuation = prepareMessageHold
        prepareMessageHold = nil
        holdNextPrepareMessageRequested = false
        lock.unlock()
        pipelineChanges.notify()
        continuation?.resume()
    }

    func prepareMessages(
        _ messages: [Message],
        previousByID: [String: DisplayMessage],
        mode: MessagePreparationMode
    ) async -> [DisplayMessage] {
        lock.lock()
        _prepareMessagesInvocations.append(
            PrepareMessagesInvocation(mode: mode)
        )
        // Take the hold so a concurrent newer prepare is not blocked by it.
        let shouldHold = holdNextPrepareMessagesRequested
        holdNextPrepareMessagesRequested = false
        lock.unlock()
        pipelineChanges.notify()

        if shouldHold {
            await withCheckedContinuation { continuation in
                lock.lock()
                prepareMessagesHold = continuation
                lock.unlock()
                pipelineChanges.notify()
            }
        }

        if let minimumPrepareDelay {
            try? await Task.sleep(for: minimumPrepareDelay)
        }

        return messages.map { message in
            prepareMessageOnWorker(
                message,
                previous: previousByID[message.id],
                mode: mode
            )
        }
    }

    func prepareMessage(
        _ message: Message,
        previous: DisplayMessage?,
        mode: MessagePreparationMode
    ) async -> DisplayMessage {
        lock.lock()
        let shouldHold = holdNextPrepareMessageRequested
        holdNextPrepareMessageRequested = false
        lock.unlock()
        pipelineChanges.notify()

        if shouldHold {
            await withCheckedContinuation { continuation in
                lock.lock()
                prepareMessageHold = continuation
                lock.unlock()
                pipelineChanges.notify()
            }
        }

        return prepareMessageOnWorker(
            message,
            previous: previous,
            mode: mode
        )
    }

    func highlightStreamingTextBlock(
        blockID: String,
        structure: NativeMarkdownDocument,
        sessionKey: String
    ) async -> StreamingHighlight? {
        nil
    }

    func prepareStructureOnlyTextBlock(
        blockID: String,
        plain: String,
        sessionKey: String
    ) async -> NativeMarkdownDocument? {
        // Must never share the prepareMessages hold — format-first is text-lane work.
        guard OpenCodeRenderedMarkdownDetector.shouldRender(plain) else {
            return nil
        }
        return OpenCodeRenderedMarkdownParser.parse(plain, structureOnly: true)
    }

    private func prepareMessageOnWorker(
        _ message: Message,
        previous: DisplayMessage?,
        mode: MessagePreparationMode
    ) -> DisplayMessage {
        if mode == .historyPlainFirst {
            guard OpenCodeRenderedMarkdownDetector.shouldRender(message.text) else {
                return DisplayMessage(message: message, renderedMarkdown: nil)
            }
            let document = OpenCodeRenderedMarkdownParser.parse(message.text, structureOnly: true)
            return DisplayMessage(
                message: message,
                renderedMarkdown: document,
                awaitingTextMateUpgrade: true
            )
        }
        if mode == .finalPlaceholder, let previousDoc = previous?.renderedMarkdown {
            return DisplayMessage(message: message, renderedMarkdown: previousDoc)
        }
        lock.lock()
        let hash = documentSerial
        documentSerial += 1
        lock.unlock()
        pipelineChanges.notify()
        let document = NativeMarkdownDocument(
            sourceHash: hash,
            blocks: [.paragraph([.text(message.text)])]
        )
        return DisplayMessage(message: message, renderedMarkdown: document)
    }
}

nonisolated private final class ControllablePipelineClock: DisplayMessagePipelineClock, @unchecked Sendable {
    private let lock = NSLock()
    private var _now: Duration = .zero
    private let holdSleep: Bool
    private var _pendingSleep: Duration?
    private var sleepContinuations: [UUID: CheckedContinuation<Void, Never>] = [:]
    private var _sleepCallCount = 0

    var now: Duration {
        lock.lock()
        defer { lock.unlock() }
        return _now
    }

    var pendingSleep: Duration? {
        lock.lock()
        defer { lock.unlock() }
        return _pendingSleep
    }

    var sleepCallCount: Int {
        lock.lock()
        defer { lock.unlock() }
        return _sleepCallCount
    }

    init(holdSleep: Bool) {
        self.holdSleep = holdSleep
    }

    func advance(by duration: Duration) {
        lock.lock()
        _now += duration
        lock.unlock()
        pipelineChanges.notify()
    }

    func resetSleepCallCount() {
        lock.lock()
        _sleepCallCount = 0
        lock.unlock()
        pipelineChanges.notify()
    }

    func releaseSleep() {
        lock.lock()
        let waiting = Array(sleepContinuations.values)
        sleepContinuations.removeAll()
        _pendingSleep = nil
        lock.unlock()
        pipelineChanges.notify()
        for continuation in waiting {
            continuation.resume()
        }
    }

    func sleep(for duration: Duration) async {
        lock.withLock {
            _sleepCallCount += 1
            _now += duration
        }
        pipelineChanges.notify()
        guard holdSleep else { return }
        let id = UUID()
        await withTaskCancellationHandler {
            await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
                lock.lock()
                if Task.isCancelled {
                    lock.unlock()
                    continuation.resume()
                    return
                }
                _pendingSleep = duration
                sleepContinuations[id] = continuation
                lock.unlock()
                pipelineChanges.notify()
            }
        } onCancel: {
            lock.lock()
            let continuation = sleepContinuations.removeValue(forKey: id)
            if sleepContinuations.isEmpty {
                _pendingSleep = nil
            }
            lock.unlock()
            pipelineChanges.notify()
            continuation?.resume()
        }
    }
}

private final class CharacterizationDisplayCollector: @unchecked Sendable {
    private let lock = NSLock()
    private var _emissions: [[DisplayMessage]] = []
    private var _fromCacheFlags: [Bool] = []
    private var _failures: [Error] = []
    private var _isFinished = false
    private var _sawCacheSyncConfirmed = false

    var emissions: [[DisplayMessage]] {
        get {
            lock.lock()
            defer { lock.unlock() }
            return _emissions
        }
        set {
            lock.lock()
            _emissions = newValue
            lock.unlock()
            pipelineChanges.notify()
        }
    }

    var fromCacheFlags: [Bool] {
        lock.lock()
        defer { lock.unlock() }
        return _fromCacheFlags
    }

    var sawCacheSyncConfirmed: Bool {
        lock.lock()
        defer { lock.unlock() }
        return _sawCacheSyncConfirmed
    }

    var failures: [Error] {
        lock.lock()
        defer { lock.unlock() }
        return _failures
    }

    var isFinished: Bool {
        lock.lock()
        defer { lock.unlock() }
        return _isFinished
    }

    func collect(_ stream: AsyncStream<DisplayMessageListUpdate>) async {
        for await update in stream {
            switch update {
            case .messages(let messages, let isFromCache, _):
                lock.lock()
                _emissions.append(messages)
                _fromCacheFlags.append(isFromCache)
                lock.unlock()
                pipelineChanges.notify()
            case .loadFailed(let error):
                lock.lock()
                _failures.append(error)
                lock.unlock()
                pipelineChanges.notify()
            case .cacheSyncConfirmed:
                lock.lock()
                _sawCacheSyncConfirmed = true
                lock.unlock()
                pipelineChanges.notify()
            }
        }
        lock.lock()
        _isFinished = true
        lock.unlock()
        pipelineChanges.notify()
    }
}

private enum TestPipelineError: Error {
    case boom
}

private let textRunPlan = "## Plan\n**first**\n\n| Check | Result |\n| --- | --- |\n| Types | pass |"

private func textRunAssistant(id: String, parts: [MessagePart]) -> Message {
    let text = parts.compactMap { part -> String? in
        if case .text(let textPart) = part { return textPart.text }
        return nil
    }.joined(separator: "\n")
    return Message(id: id, role: .assistant, text: text, parts: parts, model: nil, mode: nil, sentAtEpochMs: nil)
}

private func plainAssistant(_ text: String) -> Message {
    Message(
        id: "msg-plain",
        role: .assistant,
        text: text,
        parts: [.text(TextPart(text: text, isStreaming: false))],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

private func streamingAssistant(id: String, text: String) -> Message {
    Message(
        id: id,
        role: .assistant,
        text: text,
        parts: [.text(TextPart(text: text, isStreaming: true))],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

private func reasoningAssistant(_ thought: String, isStreaming: Bool = true) -> Message {
    Message(
        id: "msg-live",
        role: .assistant,
        text: "",
        parts: [.reasoning(ReasoningPart(id: "prt-reasoning", text: thought, isStreaming: isStreaming))],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

private func receivingTool(_ rawArguments: String) -> Message {
    Message(
        id: "msg-live",
        role: .assistant,
        text: "",
        parts: [
            .tool(
                ToolPart(
                    id: "prt-tool",
                    toolName: "write",
                    status: .pending,
                    input: [ToolArgumentsPreview.inputKey: .string(rawArguments)]
                )
            )
        ],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

private func finalAssistant(id: String, text: String) -> Message {
    Message(
        id: id,
        role: .assistant,
        text: text,
        parts: [.text(TextPart(text: text, isStreaming: false))],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

private func largeMarkdownAssistant(id: String) -> Message {
    let text = String(repeating: "# Heading\n\nSome prose with `code`. ", count: 400)
    precondition(text.count >= MessageContentPreparer.historyPlainFirstMarkdownCharacterThreshold)
    precondition(text.count >= MessageContentPreparer.historyEnrichViewportCharacterBudget)
    return markdownAssistant(id: id, text: text)
}

private func userPrompt(id: String, isSynthetic: Bool = false) -> Message {
    Message(
        id: id,
        role: .user,
        text: "Continue",
        parts: [.text(TextPart(text: "Continue", isStreaming: false, isSynthetic: isSynthetic))],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

private func markdownAssistant(id: String, text: String) -> Message {
    Message(
        id: id,
        role: .assistant,
        text: text,
        parts: [.text(TextPart(text: text, isStreaming: false))],
        model: nil,
        mode: nil,
        sentAtEpochMs: nil
    )
}

/// Notified by the collector, preparer, and clock fakes whenever their state changes.
nonisolated private let pipelineChanges = TestStateSignal()

/// Re-checks `condition` after each change in the fakes, so a slow runner never fails a wait.
@MainActor
private func waitUntil(
    sourceLocation: SourceLocation = #_sourceLocation,
    _ condition: @escaping @MainActor () -> Bool
) async -> Bool {
    await pipelineChanges.wait(until: condition, sourceLocation: sourceLocation)
}

struct StreamingDocumentPruningTests {
    @Test func aStreamingDocumentGoesWhenItsMessageFinalizesOrLeaves() {
        let document = NativeMarkdownDocument(sourceHash: 1, blocks: [.codeBlock(language: "swift", code: "let a = 1", spans: [])])
        let documents = ["live": document, "settled": document, "gone": document]

        let kept = streamingDocumentsStillStreaming(
            documents,
            in: [streamingAssistant(id: "live", text: "```swift\nlet a = 1"), finalAssistant(id: "settled", text: "done")]
        )

        #expect(Set(kept.keys) == ["live"])
        #expect(streamingDocumentsStillStreaming(documents, in: []).isEmpty)
        #expect(streamingDocumentsStillStreaming([:], in: [streamingAssistant(id: "live", text: "x")]).isEmpty)
    }
}
