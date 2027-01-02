import Foundation
import Testing
@testable import OpenCode_Mobile

/// #1203 review follow-ups: committing the open-time (or coordinator-driven) REST page under the
/// session's own live edits. Mirrors Android `MessageSyncOpenLoadLiveEditsTest`.
/// Serialized: three race tests hold one interleaving in place by waiting on a semaphore inside a
/// synchronous commit hook (production calls the hook from synchronous code, outside every lock).
/// That parks a cooperative-pool thread until the other side signals. Run in parallel, several
/// parked threads starved the other MessageSync suites running alongside, which then timed out.
@Suite(.serialized) struct MessageSyncLiveEditsTests {
    private static let session = "ses-1"
    private static let directory = "/repo"
    private static let slot = "local\u{1f}/repo\u{1f}ses-1"

    // MARK: - #1: a page ahead of the live copy must not double in-flight deltas

    @Test func pageAheadOfLiveText_inFlightDeltasAfterCommit_areNotDoubled() async {
        let harness = Harness(cache: staleCache(), page: page(lastText: "Working"))
        await harness.open()
        await harness.duringLoad([
            info("msg-4", role: "assistant"),
            textPart("prt-4", in: "msg-4", text: ""),
            delta("prt-4", in: "msg-4", "Wo"),
        ])
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] && $0.last?.text == "Working" })

        // Deltas the page already holds arrive after the commit, then one new delta.
        harness.emit([delta("prt-4", in: "msg-4", "rk"), delta("prt-4", in: "msg-4", "ing"), delta("prt-4", in: "msg-4", "!")])
        #expect(await harness.waitFor { $0.last?.text.hasSuffix("!") == true })
        #expect(harness.frames.latest()?.last?.text == "Working!")
        harness.close()
    }

    @Test func pageAheadOfLiveReasoning_inFlightDeltasAfterCommit_areNotDoubled() async {
        var page = staleCache()
        page.append(Message(
            id: "msg-4",
            role: .assistant,
            text: "",
            parts: [.reasoning(ReasoningPart(id: "prt-r", text: "Thinking", isStreaming: true))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 5
        ))
        let harness = Harness(cache: staleCache(), page: page)
        await harness.open()
        await harness.duringLoad([
            info("msg-4", role: "assistant"),
            reasoningPart("prt-r", in: "msg-4", text: ""),
            delta("prt-r", in: "msg-4", "Thi", field: "reasoning"),
        ])
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { reasoning(in: $0.last) == "Thinking" })

        harness.emit([
            delta("prt-r", in: "msg-4", "nk", field: "reasoning"),
            delta("prt-r", in: "msg-4", "ing", field: "reasoning"),
            delta("prt-r", in: "msg-4", "!", field: "reasoning"),
        ])
        #expect(await harness.waitFor { reasoning(in: $0.last)?.hasSuffix("!") == true })
        #expect(reasoning(in: harness.frames.latest()?.last) == "Thinking!")
        harness.close()
    }

    /// v1 sends `message.part.updated` with the part's text so far plus the `delta`.
    @Test func v1PartUpdatedCarryingDeltas_aroundTheCommit_endWithTheStreamedText() async {
        let harness = Harness(cache: staleCache(), page: page(lastText: "Working"))
        await harness.open()
        await harness.duringLoad([
            info("msg-4", role: "assistant"),
            textPart("prt-4", in: "msg-4", text: "Wo", delta: "Wo"),
        ])
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] })
        harness.emit([
            textPart("prt-4", in: "msg-4", text: "Work", delta: "rk"),
            textPart("prt-4", in: "msg-4", text: "Working", delta: "ing"),
            textPart("prt-4", in: "msg-4", text: "Working!", delta: "!"),
        ])
        #expect(await harness.waitFor { $0.last?.text.hasSuffix("!") == true })
        #expect(harness.frames.latest()?.last?.text == "Working!")
        harness.close()
    }

    // MARK: - #7: a page that is neither a prefix nor an extension of the live copy

    /// The cached copy "Wo" missed deltas; "g" arrives during the load; the page reads
    /// "Workin". The page wins, so the live "g" may be lost: a follow-up page must settle it.
    @Test func pageNeitherPrefixNorExtensionOfLiveText_reloads() async {
        let cachedRunning = Message(
            id: "msg-4",
            role: .assistant,
            text: "Wo",
            parts: [.text(TextPart(id: "prt-4", text: "Wo", isStreaming: true))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 5
        )
        let harness = Harness(cache: staleCache() + [cachedRunning], page: page(lastText: "Workin"))
        harness.pages.hold(call: 2)
        await harness.open()
        await harness.duringLoad([delta("prt-4", in: "msg-4", "g")])
        harness.pages.release(call: 1)
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 2) })
        harness.pages.page = page(lastText: "Working")
        harness.pages.release(call: 2)
        #expect(await harness.waitFor { $0.last?.text == "Working" })
        harness.close()
    }

    // MARK: - #8: a message touched only through its info

    @Test func infoOnlyTouch_pageWithoutParts_keepsAndFinishesThePriorParts() async {
        let cachedRunning = Message(
            id: "msg-4",
            role: .assistant,
            text: "Done",
            parts: [.text(TextPart(id: "prt-4", text: "Done", isStreaming: true))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 5
        )
        var page = staleCache()
        page.append(Message(id: "msg-4", role: .assistant, text: "Done", parts: [], model: nil, mode: nil, sentAtEpochMs: 5))
        let harness = Harness(cache: staleCache() + [cachedRunning], page: page)
        await harness.open()
        await harness.duringLoad([info("msg-4", role: "assistant")])
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { frame in
            guard let message = frame.first(where: { $0.id == "msg-4" }),
                  case .text(let text)? = message.parts.first
            else { return false }
            return text.text == "Done" && !text.isStreaming
        })
        harness.close()
    }

    // MARK: - Removed parts

    @Test func partRemovedDuringTheLoad_staysRemovedFromThePage() async {
        var page = staleCache()
        page.append(Message(
            id: "msg-2",
            role: .assistant,
            text: "AB",
            parts: [
                .text(TextPart(id: "prt-2a", text: "A", isStreaming: false)),
                .text(TextPart(id: "prt-2b", text: "B", isStreaming: false)),
            ],
            model: nil,
            mode: nil,
            sentAtEpochMs: 2,
            completedAtEpochMs: 3
        ))
        let harness = Harness(cache: staleCache(), page: page)
        await harness.open()
        await harness.duringLoad([partRemoved("prt-2b", in: "msg-2")])
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { frame in
            frame.first(where: { $0.id == "msg-2" })?.parts.map(partID) == ["prt-2a"]
        })
        harness.close()
    }

    // MARK: - Compare-and-set retry and exhaustion

    @Test func commitRetriesWhenTheStoreChangesBetweenReadAndCommit() async {
        let attempts = Counter()
        let harness = Harness(cache: staleCache(), page: page(lastText: "Working")) { stage, engine in
            guard case .attempt = stage else { return }
            // Two writes land between the read and the compare-and-set.
            if attempts.increment() <= 2 { bumpRevision(engine) }
        }
        await harness.open()
        await harness.duringLoad(streamingWindow())
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] && $0.last?.text == "Working" })
        #expect(attempts.value == 3)
        #expect(harness.pages.calls == 1)
        harness.close()
    }

    @Test func commitThatNeverLandsEndsDiscardedAndReloads() async {
        let attempts = Counter()
        let pages = GatedPages(page: page(lastText: "Working"))
        pages.hold(call: 1)
        let harness = Harness(cache: staleCache(), pages: pages) { stage, engine in
            guard case .attempt = stage, pages.calls == 1 else { return }
            attempts.increment()
            bumpRevision(engine)
        }
        await harness.open()
        await harness.duringLoad(streamingWindow())
        harness.pages.release(call: 1)
        #expect(await harness.waitUntil { harness.pages.calls >= 2 })
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] })
        #expect(attempts.value == 8)
        harness.close()
    }

    // MARK: - #3: window infos commit under the same lock as the page

    @Test func newerInfoAppliedRightAfterTheCommit_isNotOverwrittenByAnOlderWindowInfo() async {
        let harness = Harness(cache: staleCache(), page: page(lastText: "Working")) { stage, engine in
            guard stage == .merged else { return }
            // The event loop applies a newer, complete info for the same message in the gap.
            _ = engine.apply(
                sessionID: Self.slot,
                patch: .infoUpdated(infoDict("msg-4", role: "assistant", created: 5, completed: 9))
            )
        }
        await harness.open()
        await harness.duringLoad([
            info("msg-4", role: "assistant", created: 5),
            textPart("prt-4", in: "msg-4", text: ""),
            delta("prt-4", in: "msg-4", "Working"),
        ])
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] })
        #expect(harness.engine.message(sessionID: Self.slot, messageID: "msg-4")?.completedAtEpochMs == 9)
        harness.close()
    }

    // MARK: - #4: a set-aside page on the coordinator path reloads promptly

    @Test func revertDuringPullToRefresh_reloadsInsteadOfReportingFresh() async {
        let harness = Harness(cache: nil, page: staleCache(), holdFirst: false)
        await harness.open()
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1"] })
        harness.pages.hold(call: 2)
        let refresh = Task { _ = try? await harness.sync.refreshMessages(sessionID: Self.session, directory: Self.directory) }
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 2) })
        // The event loop applies the revert while the refresh's page is in flight.
        harness.emit([revert("msg-1")])
        #expect(await harness.waitFor { $0.isEmpty })
        harness.pages.page = staleCache() + [completed("msg-2", "After the revert")]
        harness.pages.release(call: 2)
        #expect(await harness.waitUntil { harness.pages.calls >= 3 })
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2"] })
        _ = await refresh.value
        harness.close()
    }

    // MARK: - #2: a load that outlived its observation must not end a newer window

    /// Loads for one session can overlap: a closed session's load may still be waiting on its
    /// page when the session reopens (#1263: unregistering cancels it, but a fetch may not stop
    /// at once). Each load keeps its own window: the stale one ending must not end or replace
    /// the new one's, and must not start another load, or the new load commits its page
    /// without the live edits made during it.
    @Test func overlappingLoads_eachCommitUnderItsOwnWindowsEdits() async {
        let pages = GatedPages(page: page(lastText: "Work"))
        let harness = Harness(cache: nil, pages: pages, stopTimeoutMs: 20)
        // Observation A loads, then starts a pull-to-refresh whose page stays in flight.
        await harness.open()
        #expect(await harness.waitFor { $0.last?.id == "msg-4" })
        pages.hold(call: 2)
        let refresh = Task { _ = try? await harness.sync.refreshMessages(sessionID: "ses-1", directory: "/repo") }
        #expect(await harness.waitUntil { pages.isWaiting(call: 2) })
        harness.emit([info("msg-1", role: "user")])
        #expect(await harness.waitUntil { harness.stagedCount >= 1 })
        // A closes; its loop ends (on its next event, once the observation stopped) while its
        // refresh load is still waiting on the page.
        harness.close()
        #expect(await harness.waitUntil {
            harness.emit([info("msg-1", role: "user")])
            return harness.stagedCount == 0
        })

        // Observation B starts its own load, and its live events queue during it.
        pages.hold(call: 3)
        await harness.open()
        #expect(await harness.waitUntil { pages.isWaiting(call: 3) })
        await harness.duringLoad([
            textPart("prt-4", in: "msg-4", text: "Work"),
            delta("prt-4", in: "msg-4", "ing"),
        ])
        // A's stale load ends: it neither commits nor starts another load next to B's.
        pages.release(call: 2)
        _ = await refresh.value
        #expect(pages.calls == 3)
        // B's page, which also carries a newer prompt (so it is not behind the store as a
        // whole), commits under B's window with its live edits kept.
        pages.page = page(lastText: "Work") + [Message(
            id: "msg-5",
            role: .user,
            text: "A newer prompt",
            parts: [.text(TextPart(id: "prt-5", text: "A newer prompt", isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 6
        )]
        pages.release(call: 3)
        #expect(await harness.waitFor { frame in
            frame.last?.id == "msg-5" && frame.first(where: { $0.id == "msg-4" })?.text == "Working"
        })
        harness.close()
    }

    // MARK: - Round 2: publishing the committed page

    /// A: a live frame published after the commit but before the loader publishes its page is
    /// built on the frame from before the commit, so it lacks the page's rows. The loader must
    /// still publish the store as it is (the old code skipped it as superseded).
    @Test func livePublishBeforeThePageIsPublished_isReplacedByTheCompletePage() async {
        let box = HookBox()
        let harness = Harness(cache: nil, page: staleCache(), holdFirst: false) { stage, _ in
            guard box.armed, let harness = box.harness else { return }
            switch stage {
            case .publishing where box.fire():
                // The loader waits, holding no lock, until the event loop has published "!".
                harness.stream.emit(delta("prt-4", in: "msg-4", "!"))
                #expect(box.livePublished.wait())
            case .livePublished:
                box.livePublished.send()
            default:
                break
            }
        }
        box.harness = harness
        await openWithStreamingReplyAndHeldRefresh(harness)
        box.arm()
        harness.pages.release(call: 2)
        #expect(await harness.waitUntil { box.fired })
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] && $0.last?.text == "Work!" })
        // Later live frames keep building on the complete one.
        harness.emit([delta("prt-4", in: "msg-4", "?")])
        #expect(await harness.waitFor { $0.last?.text == "Work!?" })
        #expect(harness.frames.latest()?.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"])
        harness.close()
    }

    /// A: a live change applied before the loader publishes its page, whose frame is built only
    /// after that publish, must build on the page's frame (the publish lock orders the two).
    @Test func liveFrameBuiltAfterThePageIsPublished_buildsOnThePage() async {
        let box = HookBox()
        let harness = Harness(cache: nil, page: staleCache(), holdFirst: false) { stage, _ in
            guard box.armed else { return }
            switch stage {
            case .liveFraming where box.fire():
                // The event loop waits, holding no lock, until the loader has published its page.
                #expect(box.published.wait())
            case .published:
                box.published.send()
            default:
                break
            }
        }
        box.harness = harness
        await openWithStreamingReplyAndHeldRefresh(harness)
        box.arm()
        harness.emit([delta("prt-4", in: "msg-4", "!")])
        #expect(await harness.waitUntil { box.fired })
        harness.pages.release(call: 2)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] && $0.last?.text == "Work!" })
        harness.emit([delta("prt-3", in: "msg-3", "?")])
        #expect(await harness.waitFor { $0.first(where: { $0.id == "msg-3" })?.text == "Next?" })
        #expect(harness.frames.latest()?.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"])
        #expect(harness.frames.latest()?.last?.text == "Work!")
        harness.close()
    }

    /// Opens with a reply streaming "Wo", then starts a pull-to-refresh whose page ("Work" plus
    /// two missed turns) is held while "rk" streams in.
    private func openWithStreamingReplyAndHeldRefresh(_ harness: Harness) async {
        await harness.open()
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1"] })
        harness.emit(streamingWindow())
        #expect(await harness.waitFor { $0.last?.text == "Wo" })
        harness.pages.page = page(lastText: "Work")
        harness.pages.hold(call: 2)
        Task { _ = try? await harness.sync.refreshMessages(sessionID: Self.session, directory: Self.directory) }
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 2) })
        harness.emit([delta("prt-4", in: "msg-4", "rk")])
        #expect(await harness.waitFor { $0.last?.text == "Work" })
    }

    /// C: a page committed under live edits confirms the cache, even after live frames.
    @Test func committedPageUnderLiveEdits_confirmsTheCache() async {
        let harness = Harness(cache: staleCache(), page: page(lastText: "Working"))
        await harness.open()
        await harness.duringLoad(streamingWindow())
        harness.pages.release(call: 1)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"] })
        #expect(await harness.waitUntil {
            let kinds = harness.frames.kinds()
            guard let lastCache = kinds.lastIndex(of: .cache) else { return false }
            return (kinds.lastIndex(of: .confirmed) ?? -1) > lastCache
        }, "kinds=\(harness.frames.kinds())")
        harness.close()
    }

    /// B: a follow-up page that is lossy again keeps its page instead of asking for another.
    /// The cached "Wo" missed deltas, so the first page ("Workin") wins over the live "Wog".
    /// During the follow-up, "X" lands on "Workin" while the page reads "Working".
    @Test func followUpThatIsLossyAgain_doesNotChain() async {
        let cachedRunning = Message(
            id: "msg-4",
            role: .assistant,
            text: "Wo",
            parts: [.text(TextPart(id: "prt-4", text: "Wo", isStreaming: true))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 5
        )
        let harness = Harness(cache: staleCache() + [cachedRunning], page: page(lastText: "Workin"))
        harness.pages.hold(call: 2)
        await harness.open()
        await harness.duringLoad([delta("prt-4", in: "msg-4", "g")])
        harness.pages.release(call: 1)
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 2) })
        await harness.duringLoad([delta("prt-4", in: "msg-4", "X")])
        harness.pages.page = page(lastText: "Working")
        harness.pages.hold(call: 3)
        harness.pages.release(call: 2)
        #expect(await harness.waitFor { $0.last?.text == "Working" })
        // A chained follow-up would hold the loop in its reload, and "!" would not show.
        harness.emit([delta("prt-4", in: "msg-4", "!")])
        #expect(await harness.waitFor { $0.last?.text == "Working!" })
        #expect(harness.pages.calls == 2)
        harness.pages.release(call: 3)
        harness.close()
    }

    /// B: waking the loop for a follow-up keeps the events queued behind it.
    @Test func recoveryWakeKeepsQueuedEvents() async {
        let staging = MessageEventStaging(capacity: 8, byteCapacity: 1 << 20)
        staging.enqueue(delta("prt-4", in: "msg-4", "a"), sessionID: "ses-1")
        staging.enqueue(delta("prt-4", in: "msg-4", "b"), sessionID: "ses-1")
        staging.requestRecoveryKeepingQueue()
        // Finished, so dequeue returns nil once the queue is empty instead of waiting.
        staging.finish()
        var kinds: [String] = []
        while let item = await staging.dequeue() {
            switch item {
            case .recoveryRequired: kinds.append("recovery")
            case .event(let event, _): kinds.append(event.rawProperties?["delta"]?.stringValue ?? "?")
            default: kinds.append("other")
            }
        }
        #expect(kinds == ["recovery", "a", "b"])
    }

    // MARK: - Round 3

    /// 1: a wake requested while the consumer is busy and the queue is full is not lost.
    @Test func recoveryWakeWithAFullQueue_isNotLost() async {
        let staging = MessageEventStaging(capacity: 2, byteCapacity: 1 << 20)
        staging.enqueue(delta("prt-4", in: "msg-4", "a"), sessionID: "ses-1")
        staging.enqueue(delta("prt-4", in: "msg-4", "b"), sessionID: "ses-1")
        staging.requestRecoveryKeepingQueue()
        staging.finish()
        var kinds: [String] = []
        while let item = await staging.dequeue() {
            switch item {
            case .recoveryRequired: kinds.append("recovery")
            case .event(let event, _): kinds.append(event.rawProperties?["delta"]?.stringValue ?? "?")
            default: kinds.append("other")
            }
        }
        #expect(kinds == ["recovery", "a", "b"])
    }

    /// 2: an older-page load publishes under the same lock as live frames. A live change applied
    /// before it whose frame is built after it must build on the frame with the older rows.
    @Test func livePublishWhileAnOlderPageLoads_keepsBoth() async {
        let box = HookBox()
        let tail = [
            Message(
                id: "msg-3",
                role: .user,
                text: "Next",
                parts: [.text(TextPart(id: "prt-3", text: "Next", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 4
            ),
            Message(
                id: "msg-4",
                role: .assistant,
                text: "Wo",
                parts: [.text(TextPart(id: "prt-4", text: "Wo", isStreaming: true))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 5
            ),
        ]
        let harness = Harness(
            cache: nil,
            page: tail,
            holdFirst: false,
            olderPage: staleCache() + [completed("msg-2", "Earlier reply")]
        ) { stage, _ in
            guard box.armed else { return }
            switch stage {
            case .liveFraming where box.fire():
                // The event loop waits, holding no lock, until the older page is published.
                #expect(box.published.wait())
            case .published:
                box.published.send()
            default:
                break
            }
        }
        box.harness = harness
        await harness.open()
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-3", "msg-4"] })
        box.arm()
        // "!" is applied and its frame waits; the older page is published first.
        harness.emit([delta("prt-4", in: "msg-4", "!")])
        #expect(await harness.waitUntil { box.fired })
        _ = try? await harness.sync.loadOlderMessages(sessionID: Self.session, directory: Self.directory)
        #expect(await harness.waitFor { $0.last?.text == "Wo!" })
        // A live change to another existing message is spliced onto the published frame, which
        // must hold both the older rows and the "!".
        harness.emit([delta("prt-3", in: "msg-3", "?")])
        #expect(await harness.waitFor { $0.first(where: { $0.id == "msg-3" })?.text == "Next?" })
        let frame = harness.frames.latest() ?? []
        #expect(frame.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"])
        #expect(frame.first(where: { $0.id == "msg-4" })?.text == "Wo!", "frame=\(frame.map { "\($0.id):\($0.text)" })")
        harness.close()
    }

    /// 3: a follow-up whose own page is set aside again reloads once more without waiting for
    /// another session event, and that reload still commits under its live edits: it is not
    /// sent down the overflow path, and its window's events do not force yet another reload.
    @Test func followUpThatIsDiscardedAgain_reloadsWithoutAnotherEvent() async {
        // The second page set aside in a row waits one backoff step: taken at once here.
        let delays = DelayLog()
        let harness = Harness(cache: nil, page: staleCache(), holdFirst: false, recoveryDelay: delays.record)
        await harness.open()
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1"] })
        harness.pages.hold(call: 2)
        harness.pages.hold(call: 3)
        let refresh = Task { _ = try? await harness.sync.refreshMessages(sessionID: Self.session, directory: Self.directory) }
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 2) })
        harness.emit([revert("msg-1")])
        #expect(await harness.waitFor { $0.isEmpty })
        harness.pages.release(call: 2)
        // The follow-up is in flight; another revert lands in its window.
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 3) })
        await harness.duringLoad([revert("msg-1")])
        harness.pages.page = staleCache() + [completed("msg-2", "After the reverts")]
        harness.pages.hold(call: 4)
        harness.pages.release(call: 3)
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 4) })
        // A new reply starts streaming while that reload is in flight.
        await harness.duringLoad([
            info("msg-3", role: "assistant"),
            textPart("prt-3", in: "msg-3", text: ""),
            delta("prt-3", in: "msg-3", "Hi"),
        ])
        harness.pages.release(call: 4)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3"] && $0.last?.text == "Hi" })
        harness.emit([delta("prt-3", in: "msg-3", "!")])
        #expect(await harness.waitFor { $0.last?.text == "Hi!" })
        #expect(harness.pages.calls == 4)
        #expect(delays.values == [500])
        _ = await refresh.value
        harness.close()
    }

    /// From the second discard in a row on, the follow-up waits one backoff step (as Android's
    /// coordinator retry does), so a stream that keeps setting pages aside is not re-fetched once
    /// per round trip. A committed page resets the count.
    @Test func consecutiveDiscardedFollowUps_backOff_andACommitResetsTheCount() async {
        let delays = DelayLog()
        let harness = Harness(cache: nil, page: staleCache(), holdFirst: false, recoveryDelay: delays.record)
        await harness.open()
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1"] })

        // Three pages in a row are set aside by a revert in their window.
        for call in 2...5 { harness.pages.hold(call: call) }
        let refresh = Task { _ = try? await harness.sync.refreshMessages(sessionID: Self.session, directory: Self.directory) }
        for call in 2...4 {
            #expect(await harness.waitUntil { harness.pages.isWaiting(call: call) })
            await harness.duringLoad([revert("msg-1")])
            harness.pages.release(call: call)
        }
        // The fourth page commits. It is held until it carries the new reply: with the backoff
        // taken at once it could otherwise be read before the swap, and a later read would fetch it.
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 5) })
        harness.pages.page = staleCache() + [completed("msg-2", "After the reverts")]
        harness.pages.release(call: 5)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2"] })
        #expect(harness.pages.calls == 5)
        #expect(delays.values == [500, 1_000])
        _ = await refresh.value

        // After the commit, the next discard follows up at once again.
        harness.pages.hold(call: 6)
        let again = Task { _ = try? await harness.sync.refreshMessages(sessionID: Self.session, directory: Self.directory) }
        #expect(await harness.waitUntil { harness.pages.isWaiting(call: 6) })
        await harness.duringLoad([revert("msg-1")])
        harness.pages.page = staleCache() + [completed("msg-2", "After the reverts"), completed("msg-3", "Later")]
        harness.pages.release(call: 6)
        #expect(await harness.waitFor { $0.map(\.id) == ["msg-1", "msg-2", "msg-3"] })
        #expect(delays.values == [500, 1_000])
        _ = await again.value
        harness.close()
    }

    // MARK: - Fixtures

    private func staleCache() -> [Message] {
        [Message(
            id: "msg-1",
            role: .user,
            text: "Hello",
            parts: [.text(TextPart(id: "prt-1", text: "Hello", isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 1
        )]
    }

    private func completed(_ id: String, _ text: String) -> Message {
        Message(
            id: id,
            role: .assistant,
            text: text,
            parts: [.text(TextPart(id: "\(id)-text", text: text, isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 2,
            completedAtEpochMs: 3
        )
    }

    /// Two turns the cache never saw, and the running reply with `lastText` so far.
    private func page(lastText: String) -> [Message] {
        staleCache() + [
            completed("msg-2", "Earlier reply"),
            Message(
                id: "msg-3",
                role: .user,
                text: "Next",
                parts: [.text(TextPart(id: "prt-3", text: "Next", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 4
            ),
            Message(
                id: "msg-4",
                role: .assistant,
                text: lastText,
                parts: [.text(TextPart(id: "prt-4", text: lastText, isStreaming: true))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 5
            ),
        ]
    }

    private func streamingWindow() -> [OpencodeEvent] {
        [info("msg-4", role: "assistant"), textPart("prt-4", in: "msg-4", text: ""), delta("prt-4", in: "msg-4", "Wo")]
    }
}

// MARK: - Harness

private final class Harness: @unchecked Sendable {
    let pages: GatedPages
    let stream = FakeForegroundEventStream()
    let engine = SessionMessageEngine(store: InMemoryMessageStore())
    let frames = FrameCollector()
    let sync: MessageSync
    private var task: Task<Void, Never>?

    convenience init(
        cache: [Message]?,
        page: [Message],
        holdFirst: Bool = true,
        stopTimeoutMs: Int = LiveStoreRefreshPolicy.subscriberStopTimeoutMs,
        olderPage: [Message]? = nil,
        recoveryDelay: (@Sendable (Int) async -> Void)? = nil,
        onCommit: (@Sendable (LiveCommitStage, SessionMessageEngine) -> Void)? = nil
    ) {
        let pages = GatedPages(page: page)
        if holdFirst { pages.hold(call: 1) }
        self.init(
            cache: cache,
            pages: pages,
            stopTimeoutMs: stopTimeoutMs,
            olderPage: olderPage,
            recoveryDelay: recoveryDelay,
            onCommit: onCommit
        )
    }

    /// `olderPage`, when set, is served behind a cursor on the newest page.
    init(
        cache: [Message]?,
        pages: GatedPages,
        stopTimeoutMs: Int = LiveStoreRefreshPolicy.subscriberStopTimeoutMs,
        olderPage: [Message]? = nil,
        recoveryDelay: (@Sendable (Int) async -> Void)? = nil,
        onCommit: (@Sendable (LiveCommitStage, SessionMessageEngine) -> Void)? = nil
    ) {
        self.pages = pages
        stream.setConnectionState(.connected)
        let engine = self.engine
        let pageFetcher: MessagePageFetcher? = olderPage.map { older in
            { _, _, query in
                switch query {
                case .newest:
                    MessageHistoryPage(messages: await pages.list(), olderCursor: "older-1", hasOlder: true)
                case .older:
                    MessageHistoryPage(messages: older, olderCursor: nil, hasOlder: false)
                }
            }
        }
        sync = MessageSync(
            listMessages: { _, _ in await pages.list() },
            listMessagePage: pageFetcher,
            store: engine,
            eventStream: stream,
            subscriberStopTimeoutMs: stopTimeoutMs,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: recoveryDelay ?? { ms in try? await Task.sleep(for: .milliseconds(ms)) },
            sessionCache: cache.map { SeedOnlyCache(messages: $0) } ?? NoOpSessionCache.shared,
            liveCommitObserver: onCommit.map { hook in { stage in hook(stage, engine) } }
        )
    }

    var stagedCount: Int { sync.stagedEventCount(sessionID: "ses-1", directory: "/repo") }

    func open() async {
        frames.reset()
        let sync = self.sync
        let frames = self.frames
        task = Task { await frames.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        // The sync coordinator subscribes to events too: wait for the message loop's own
        // subscription, or an event emitted next can reach only the coordinator.
        _ = await waitUntil { self.stream.eventSubscriberCount >= 2 }
    }

    func close() {
        task?.cancel()
        task = nil
    }

    /// Emits events while a page is in flight and returns once the loop has staged them.
    func duringLoad(_ events: [OpencodeEvent]) async {
        let before = stagedCount
        emit(events)
        #expect(await waitUntil { self.stagedCount >= before + events.count })
    }

    func emit(_ events: [OpencodeEvent]) {
        events.forEach { stream.emit($0) }
    }

    func waitFor(_ predicate: @escaping ([Message]) -> Bool) async -> Bool {
        await waitUntil { self.frames.latest().map(predicate) ?? false }
    }

    /// Waits for state the sync's tasks reach; the timeout is only a backstop for a broken test.
    func waitUntil(_ predicate: @escaping () -> Bool) async -> Bool {
        let deadline = Date().addingTimeInterval(TimeInterval(TestWait.backstopMs) / 1_000)
        while Date() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(5))
        }
        return predicate()
    }
}

/// Serves one page; chosen calls wait until released. The page is read at release time.
private final class GatedPages: @unchecked Sendable {
    private let lock = NSLock()
    private var held: Set<Int> = []
    private var waiting: [Int: CheckedContinuation<Void, Never>] = [:]
    private var _calls = 0
    private var _page: [Message]

    init(page: [Message]) {
        _page = page
    }

    var page: [Message] {
        get { lock.withLock { _page } }
        set { lock.withLock { _page = newValue } }
    }

    var calls: Int { lock.withLock { _calls } }

    func hold(call: Int) {
        lock.withLock { _ = held.insert(call) }
    }

    func isWaiting(call: Int) -> Bool {
        lock.withLock { waiting[call] != nil }
    }

    func release(call: Int) {
        let continuation = lock.withLock { () -> CheckedContinuation<Void, Never>? in
            held.remove(call)
            return waiting.removeValue(forKey: call)
        }
        continuation?.resume()
    }

    func list() async -> [Message] {
        let (call, hold) = lock.withLock { () -> (Int, Bool) in
            _calls += 1
            return (_calls, held.contains(_calls))
        }
        if hold {
            await withCheckedContinuation { continuation in
                lock.withLock { waiting[call] = continuation }
            }
        }
        return page
    }
}

private final class FrameCollector: @unchecked Sendable {
    enum Kind: Equatable {
        case cache, live, confirmed
    }

    private let lock = NSLock()
    private var frames: [[Message]] = []
    private var updateKinds: [Kind] = []

    func collect(_ stream: AsyncStream<MessageListUpdate>) async {
        for await update in stream {
            switch update {
            case .messages(let messages, let isFromCache):
                lock.withLock {
                    frames.append(messages)
                    updateKinds.append(isFromCache ? .cache : .live)
                }
            case .cacheSyncConfirmed:
                lock.withLock { updateKinds.append(.confirmed) }
            default:
                break
            }
        }
    }

    func reset() {
        lock.withLock {
            frames.removeAll()
            updateKinds.removeAll()
        }
    }

    func kinds() -> [Kind] {
        lock.withLock { updateKinds }
    }

    func latest() -> [Message]? {
        lock.withLock { frames.last }
    }
}

/// Lets a synchronous commit hook reach the harness, fire once, and signal the other side. Hooks
/// run outside every lock (see `LiveCommitStage`), so one side may wait for the other's signal.
private final class HookBox: @unchecked Sendable {
    private let lock = NSLock()
    private var _fired = false
    private var _armed = false
    var harness: Harness?
    let livePublished = Signal()
    let published = Signal()

    var fired: Bool { lock.withLock { _fired } }
    var armed: Bool { lock.withLock { _armed } }

    func arm() {
        lock.withLock { _armed = true }
    }

    func fire() -> Bool {
        lock.withLock {
            if _fired { return false }
            _fired = true
            return true
        }
    }
}

/// A signal one side of an interleaving sends from a hook and the other waits on.
private final class Signal: @unchecked Sendable {
    private let semaphore = DispatchSemaphore(value: 0)

    func send() {
        semaphore.signal()
    }

    /// Waits for `send()`; the timeout only bounds a broken test.
    func wait(timeout: TimeInterval = 60) -> Bool {
        semaphore.wait(timeout: .now() + timeout) == .success
    }
}

/// Records the delays asked of an injected clock and returns at once.
private final class DelayLog: @unchecked Sendable {
    private let lock = NSLock()
    private var recorded: [Int] = []

    var values: [Int] { lock.withLock { recorded } }

    @Sendable func record(_ ms: Int) async {
        lock.withLock { recorded.append(ms) }
    }
}

private final class Counter: @unchecked Sendable {
    private let lock = NSLock()
    private var count = 0

    var value: Int { lock.withLock { count } }

    @discardableResult
    func increment() -> Int {
        lock.withLock {
            count += 1
            return count
        }
    }
}

private final class SeedOnlyCache: SessionCache, @unchecked Sendable {
    private let messages: [Message]

    init(messages: [Message]) {
        self.messages = messages
    }

    func seedSessions(worktree: String) async -> [Session]? { nil }
    func rememberSessions(worktree: String, sessions: [Session]) async {}
    func openMessages(sessionID: String, worktree: String) -> any SessionMessageCacheHandle {
        SeedOnlyHandle(messages: messages)
    }
    func purgeWorktree(serverBaseURL: String, worktree: String) async {}
    func clearAll() async {}
    func estimatedSizeBytes() async -> Int64 { 0 }
}

private final class SeedOnlyHandle: SessionMessageCacheHandle, @unchecked Sendable {
    private let messages: [Message]

    init(messages: [Message]) {
        self.messages = messages
    }

    func seed() async -> [Message]? { messages }
    func note(messages: [Message]) {}
    func flush() async {}
    func close() {}
}

// MARK: - Events

private func event(_ type: String, _ properties: String) -> OpencodeEvent {
    EventDomainAdapter().parseEvent(dataLine: #"{"payload":{"type":"\#(type)","properties":{\#(properties)}}}"#)!
}

private func infoDict(_ id: String, role: String, created: Int64? = nil, completed: Int64? = nil) -> [String: AnySendable] {
    var info: [String: AnySendable] = ["id": .string(id), "role": .string(role), "sessionID": .string("ses-1")]
    var time: [String: AnySendable] = [:]
    if let created { time["created"] = .int64(created) }
    if let completed { time["completed"] = .int64(completed) }
    if !time.isEmpty { info["time"] = .dictionary(time) }
    return info
}

private func info(_ id: String, role: String, created: Int64? = nil) -> OpencodeEvent {
    let time = created.map { #","time":{"created":\#($0)}"# } ?? ""
    return event("message.updated", #""info":{"id":"\#(id)","role":"\#(role)","sessionID":"ses-1"\#(time)}"#)
}

private func textPart(_ partID: String, in messageID: String, text: String, delta: String? = nil) -> OpencodeEvent {
    let deltaJSON = delta.map { #","delta":"\#($0)""# } ?? ""
    return event(
        "message.part.updated",
        #""part":{"id":"\#(partID)","messageID":"\#(messageID)","sessionID":"ses-1","type":"text","text":"\#(text)"}\#(deltaJSON)"#
    )
}

private func reasoningPart(_ partID: String, in messageID: String, text: String) -> OpencodeEvent {
    event(
        "message.part.updated",
        #""part":{"id":"\#(partID)","messageID":"\#(messageID)","sessionID":"ses-1","type":"reasoning","text":"\#(text)"}"#
    )
}

private func delta(_ partID: String, in messageID: String, _ delta: String, field: String = "text") -> OpencodeEvent {
    event(
        "message.part.delta",
        #""sessionID":"ses-1","messageID":"\#(messageID)","partID":"\#(partID)","field":"\#(field)","delta":"\#(delta)""#
    )
}

private func partRemoved(_ partID: String, in messageID: String) -> OpencodeEvent {
    event("message.part.removed", #""sessionID":"ses-1","messageID":"\#(messageID)","partID":"\#(partID)""#)
}

private func revert(_ messageID: String) -> OpencodeEvent {
    event("session.revert.committed", #""sessionID":"ses-1","messageID":"\#(messageID)""#)
}

private func bumpRevision(_ engine: SessionMessageEngine) {
    _ = engine.apply(sessionID: "local\u{1f}/repo\u{1f}ses-1", patch: .infoUpdated(infoDict("msg-1", role: "user")))
}

private func reasoning(in message: Message?) -> String? {
    message?.parts.lazy.compactMap { part -> String? in
        if case .reasoning(let reasoning) = part { return reasoning.text }
        return nil
    }.first
}

private func partID(_ part: MessagePart) -> String? {
    switch part {
    case .text(let text): text.id
    case .reasoning(let reasoning): reasoning.id
    case .tool(let tool): tool.id
    case .file(let file): file.id
    case .compaction(let compaction): compaction.id
    case .notice(let notice): notice.id
    }
}
