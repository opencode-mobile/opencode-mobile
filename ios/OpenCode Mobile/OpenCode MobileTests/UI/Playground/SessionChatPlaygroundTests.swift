import Foundation
import Testing
import UIKit
@testable import OpenCode_Mobile

@MainActor
@Suite(.serialized)
struct SessionChatPlaygroundTests {
    private let now: Int64 = 1_800_000_000_000

    private var root: String { PlaygroundContent.rootSessionID }

    @Test func everyScenarioBuildsAConsistentWorld() {
        for id in PlaygroundScenarioID.allCases {
            let scenario = PlaygroundScenarios.build(id, now: now)
            #expect(scenario.id == id)
            #expect(scenario.initial.session(scenario.boundSessionID) != nil, "\(id) binds a session it has")
            expectConsistent(id, scenario.initial)
            var state = scenario.initial
            for step in scenario.steps {
                state = step.apply(state, now)
                expectConsistent(id, state)
            }
            expectConsistent(id, scenario.finalState(now: now))
        }
    }

    @Test func sheetListsTwentyScenariosInFourGroups() {
        let codes = PlaygroundScenarioID.allCases.map(\.code)
        #expect(codes == ["M1", "M2", "M3"] + (1...5).map { "L\($0)" } + (1...11).map { "P\($0)" } + ["S1"])
        var groups: [PlaygroundScenarioGroup] = []
        for id in PlaygroundScenarioID.allCases where groups.last != id.group { groups.append(id.group) }
        #expect(groups == PlaygroundScenarioGroup.allCases)
        for id in PlaygroundScenarioID.allCases {
            #expect(id.group.title.first == id.code.first, "\(id) code matches its group")
            #expect(!id.summary.isEmpty)
        }
    }

    @Test func liveScenariosJumpToLatestAndFullLifecycleAreScripted() {
        let scripted = PlaygroundScenarioID.allCases.filter { PlaygroundScenarios.build($0, now: now).isScripted }
        #expect(scripted == [.longSession, .streamingTurn, .followUps, .subagents, .abortAndRetry, .jumpToLatest, .fullLifecycle])
    }

    @Test func contentStaysObviouslyFake() throws {
        let links = try Regex(#"https?://([a-z0-9.-]+)"#)
        let homes = try Regex(#"/Users/([A-Za-z0-9_-]+)"#)
        for id in PlaygroundScenarioID.allCases {
            let scenario = PlaygroundScenarios.build(id, now: now)
            // Everything the world holds: titles, directories, message text, tool input, output
            // and metadata, file names, branch, changed files, diffs and requests.
            let text = [scenario.initial, scenario.finalState(now: now)].map { String(reflecting: $0) }.joined(separator: "\n")
            for match in text.matches(of: links) {
                let host = String(text[match.output[1].range!])
                #expect(host.hasSuffix("example.com"), "\(id) links \(host)")
            }
            for match in text.matches(of: homes) {
                #expect(String(text[match.output[1].range!]) == "example", "\(id) names a home folder")
            }
            for session in scenario.finalState(now: now).sessions {
                #expect(
                    [PlaygroundContent.worktree, PlaygroundContent.worktreeCheckout].contains(session.directory),
                    "\(id) session \(session.id) lives in the fake project"
                )
                #expect(session.projectID == PlaygroundContent.projectID)
            }
            let paths = scenario.initial.changedFiles.map(\.path) + scenario.initial.turnDiff.map(\.path)
            #expect(paths.allSatisfy { $0.hasPrefix("src/") }, "\(id) changes only fake project files")
            if let branch = scenario.initial.branch { #expect(branch == PlaygroundContent.branch) }
        }
        #expect(PlaygroundContent.worktree.hasPrefix("/Users/example/acme-"))
        #expect(PlaygroundContent.worktreeCheckout.hasPrefix("/Users/example/acme-"))
    }

    @Test func everyScenarioKeepsItsMessagesInTimeOrder() {
        for id in PlaygroundScenarioID.allCases {
            let scenario = PlaygroundScenarios.build(id, now: now)
            for state in [scenario.initial, scenario.finalState(now: now)] {
                for (sessionID, messages) in state.messages {
                    let times = messages.compactMap(\.sentAtEpochMs)
                    #expect(times == times.sorted(), "\(id)/\(sessionID) is out of order")
                }
            }
        }
    }

    @Test func longConversationHoldsEveryMessageKind() {
        let scenario = PlaygroundScenarios.build(.longConversation, now: now)
        let messages = scenario.initial.messages(root)
        #expect(messages.count > 60)
        #expect(!scenario.initial.isBusy(root))
        #expect(!scenario.isScripted)

        let files = messages.flatMap(\.parts).compactMap { part -> FilePart? in
            if case let .file(file) = part { return file }
            return nil
        }
        #expect(files.filter { $0.kind == .image }.count == 7)
        #expect(files.filter { $0.kind == .pdf }.count == 1)
        #expect(files.contains { PlaygroundPicture.parse($0.dataURL) != nil }, "some pictures are drawn on the device")
        #expect(messages.contains { !$0.promptSkills.isEmpty })
        #expect(messages.contains { $0.role == .user && $0.text.contains("\n") })

        let allTools = tools(messages)
        #expect(allTools.contains { $0.title == "Shell" && $0.output != nil })
        #expect(Set(allTools.map(\.status)) == [.completed, .error])
        #expect(allTools.contains { $0.toolName == "edit" && $0.metadata != nil })
        #expect(allTools.contains { $0.toolName == "todowrite" })
        #expect(allTools.contains { $0.toolName == "task" && $0.status == .completed })
        #expect(allTools.contains { !$0.images.isEmpty })
        #expect(messages.flatMap(\.parts).contains { if case .reasoning = $0 { true } else { false } })

        let noticeKinds = Set(messages.flatMap(\.parts).compactMap { part -> String? in
            guard case let .notice(notice) = part else { return nil }
            switch notice.kind {
            case .agentChanged: return "agentChanged"
            case .modelChanged: return "modelChanged"
            case .moved: return "moved"
            case .instructionsUpdated: return "instructionsUpdated"
            case .systemNote: return "systemNote"
            case .restart: return "restart"
            case .goalSet: return "goalSet"
            }
        })
        #expect(noticeKinds == ["agentChanged", "modelChanged", "moved", "instructionsUpdated"])
        #expect(messages.flatMap(\.parts).contains { if case .compaction = $0 { true } else { false } })
        #expect(messages.contains { $0.stopReason == .interrupted })
        #expect(messages.contains { $0.failure != nil })
        #expect(messages.filter { $0.role == .assistant }.allSatisfy { $0.completedAtEpochMs != nil })

        #expect(PlaygroundScenarios.build(.emptySession, now: now).initial.messages(root).isEmpty)
    }

    @Test func longSessionStreamsForMinutesWithRichContent() {
        let scenario = PlaygroundScenarios.build(.longSession, now: now)
        #expect(!scenario.initial.isBusy(root))
        let playMs = scenario.steps.flatMap(\.frames).map(\.afterMs).reduce(0, +)
        #expect(playMs > 150_000, "plays for \(playMs / 1_000) s at 1×")
        #expect(scenario.steps.count > 40)

        let states = runningFold(scenario)
        #expect(states.contains { !$0.permissions.isEmpty }, "a subagent asks permission")
        #expect(states.contains { pendingPrompts($0).contains { $0.delivery == .steer } })
        #expect(states.contains { pendingPrompts($0).contains { $0.delivery == .queue } })
        #expect(states.contains { $0.todos.count == 6 && $0.todos.contains { $0.status == .inProgress } })
        #expect(states.contains { $0.activity.count == 3 }, "two subagents run beside the session")

        let final = states.last!
        let messages = final.messages(root)
        #expect(!final.isBusy(root))
        #expect(final.permissions.isEmpty)
        #expect(pendingPrompts(final).isEmpty)
        #expect(final.todos.allSatisfy { $0.status == .completed })
        #expect(!final.changedFiles.isEmpty)
        let replies = messages.filter { $0.id.hasPrefix("pg-ls-a") }
        #expect(replies.count == 5)
        #expect(replies.allSatisfy { $0.completedAtEpochMs != nil })
        let replyTools = tools(replies)
        #expect(replyTools.count >= 35)
        #expect(Set(replyTools.map(\.toolName)).isSuperset(of: ["read", "grep", "glob", "edit", "write", "bash", "webfetch", "todowrite", "task", "screenshot"]))
        #expect(replyTools.contains { $0.status == .error }, "the first typecheck fails")
        #expect(replyTools.filter { !$0.images.isEmpty }.count == 3)
        #expect(replies.flatMap(\.parts).contains { if case .file = $0 { true } else { false } })
        #expect(!replies.flatMap(\.parts).contains { part in
            switch part {
            case let .text(text): text.isStreaming
            case let .reasoning(reasoning): reasoning.isStreaming
            default: false
            }
        })
        #expect(replies.map(\.text).joined().split(separator: " ").count > 1_000)
    }

    @Test func picturesAreDrawnOnTheDevice() throws {
        let file = PlaygroundContent.picture("pic", "storefront-dark.png", .storefrontDark, seed: 2)
        #expect(PlaygroundPicture.parse(file.dataURL)! == (.storefrontDark, 2))
        let painted = PlaygroundPictures.paint(file)
        #expect(painted.dataURL.hasPrefix("data:image/png;base64,"))
        let data = try #require(Data(base64Encoded: String(painted.dataURL.dropFirst("data:image/png;base64,".count))))
        let image = try #require(UIImage(data: data))
        #expect(image.size == PlaygroundPicture.storefrontDark.size)
        #expect(PlaygroundPictures.paint(file).dataURL == painted.dataURL, "drawn once, then reused")

        let message = PlaygroundContent.assistant("m", now, [
            .file(file),
            .tool(PlaygroundContent.toolPart("t", "screenshot", .completed, start: now, images: [file])),
        ])
        let paintedMessage = PlaygroundPictures.paint([message])[0]
        let urls = paintedMessage.parts.flatMap { part -> [String] in
            switch part {
            case let .file(file): [file.dataURL]
            case let .tool(tool): tool.images.map(\.dataURL)
            default: []
            }
        }
        #expect(urls.count == 2 && urls.allSatisfy { $0 == painted.dataURL })
        #expect(PlaygroundPictures.paint([PlaygroundContent.userMessage("u", "plain", now)]) == [PlaygroundContent.userMessage("u", "plain", now)])
    }

    @Test func timelineStyleSwitchesInThePlaygroundOnly() {
        let defaults = freshDefaults("style")
        defaults.set("standard", forKey: "timelineStyle")
        let preferences = SessionChatDisplayPreferences(defaults: defaults)
        let model = SessionChatPlaygroundModel(preferences: preferences)
        #expect(model.timelineStyle == .standard, "starts on the style from Settings")
        model.setTimelineStyle(.activityCard)
        #expect(model.timelineStyle == .activityCard)
        #expect(preferences.activityCardTimeline)
        model.select(.longSession)
        #expect(model.timelineStyle == .activityCard, "a new scenario keeps the style")
        model.close()
        #expect(preferences.timelineStyle == .standard)
        #expect(defaults.string(forKey: "timelineStyle") == "standard")
        model.setTimelineStyle(.stepRail)
        #expect(preferences.timelineStyle == .standard, "a closed playground changes nothing")
    }

    @Test func streamingTurnStreamsThenEndsIdle() {
        let scenario = PlaygroundScenarios.build(.streamingTurn, now: now)
        #expect(scenario.steps.count == 10)
        #expect(scenario.steps.filter { $0.frames.count > 1 }.map(\.label) == ["Reasoning streams", "Reply streams"])

        // Each frame of the reply shows more of it.
        let replyStep = scenario.steps.firstIndex { $0.label == "Reply streams" }!
        var state = scenario.steps.prefix(replyStep).reduce(scenario.initial) { $1.apply($0, now) }
        let shown = scenario.steps[replyStep].frames.map { frame in
            state = frame.apply(state, now)
            return state.messages(root).last!.text
        }
        for (before, after) in zip(shown, shown.dropFirst()) {
            #expect(after.hasPrefix(before) && after.count > before.count)
        }

        let final = scenario.finalState(now: now)
        #expect(!final.isBusy(root))
        let reply = final.messages(root).last!
        #expect(reply.text == shown.last)
        #expect(reply.completedAtEpochMs != nil)
        let replyTools = tools([reply])
        #expect(replyTools.map(\.toolName) == ["read", "grep", "edit", "bash"])
        #expect(replyTools.allSatisfy { $0.status == .completed })
        #expect(!reply.parts.contains { part in
            switch part {
            case let .text(text): text.isStreaming
            case let .reasoning(reasoning): reasoning.isStreaming
            default: false
            }
        })
    }

    @Test func followUpsDeliverTheSteerThenRunTheQueue() {
        let scenario = PlaygroundScenarios.build(.followUps, now: now)
        let states = runningFold(scenario)
        let pending = states.map { pendingPrompts($0).map(\.delivery) }
        #expect(pending[0] == [.queue, .queue])
        #expect(pending[1].count == 3)
        #expect(pending[1].contains(.steer))
        #expect(pending[2].count == 2)
        #expect(pending[scenario.steps.firstIndex { $0.label == "First queued prompt runs" }! + 1].count == 1)
        #expect(pending.last!.isEmpty)
        let final = scenario.finalState(now: now)
        #expect(!final.isBusy(root))
        #expect(final.messages(root).filter { $0.role == .assistant }.allSatisfy { $0.completedAtEpochMs != nil })
    }

    @Test func subagentsScriptAsksThenFinishes() {
        let scenario = PlaygroundScenarios.build(.subagents, now: now)
        #expect(pill(scenario.initial)?.label == "2 subagents")

        let asking = scenario.steps[0].apply(scenario.initial, now)
        #expect(pill(asking)?.label == "explore needs input · 1 running")

        let final = scenario.finalState(now: now)
        #expect(pill(final) == nil)
        #expect(final.permissions.isEmpty)
        #expect(final.activity.isEmpty)
    }

    @Test func abortAndRetryInterruptsThenRetriesThenFinishes() {
        let scenario = PlaygroundScenarios.build(.abortAndRetry, now: now)
        let states = runningFold(scenario)
        let stopped = states[scenario.steps.firstIndex { $0.label == "Stop interrupts it" }! + 1]
        #expect(!stopped.isBusy(root))
        #expect(stopped.messages(root).last?.stopReason == .interrupted)
        let retrying = states[scenario.steps.firstIndex { $0.label == "Next prompt waits to retry" }! + 1]
        if case .retrying = retrying.activity(root) {} else { Issue.record("the next prompt waits to retry") }
        let final = states.last!
        #expect(!final.isBusy(root))
        #expect(final.messages(root).last?.completedAtEpochMs != nil)
        #expect(final.messages(root).last?.stopReason == nil)
    }

    @Test func jumpToLatestScriptAddsThreeMessagesBelow() {
        let scenario = PlaygroundScenarios.build(.jumpToLatest, now: now)
        #expect(scenario.hint != nil)
        let before = scenario.initial.messages(scenario.boundSessionID)
        let after = scenario.finalState(now: now).messages(scenario.boundSessionID)
        #expect(after.count == before.count + 3)
        #expect(after.suffix(3).map(\.role) == [.user, .assistant, .user])
        #expect(after[after.count - 2].completedAtEpochMs != nil)
        #expect(scenario.finalState(now: now).isBusy(scenario.boundSessionID))
    }

    @Test func fullLifecycleGoesFromSendToDone() {
        let scenario = PlaygroundScenarios.build(.fullLifecycle, now: now)
        #expect(!scenario.initial.isBusy(root))
        let states = runningFold(scenario)
        func after(_ label: String) -> PlaygroundState { states[scenario.steps.firstIndex { $0.label == label }! + 1] }
        #expect(pendingPrompts(after("A prompt is queued")).count == 1)
        #expect(pill(after("Subagents start"))?.label == "2 subagents")
        #expect(pill(after("explore needs input"))?.needsInput == true)
        #expect(pill(after("Subagents finish")) == nil)
        #expect(after("Subagents finish").isBusy(root))
        #expect(pendingPrompts(after("Queued prompt runs")).isEmpty)
        let final = states.last!
        #expect(!final.isBusy(root))
        #expect(final.permissions.isEmpty)
        #expect(final.messages(root).filter { $0.role == .assistant }.allSatisfy { $0.completedAtEpochMs != nil })
    }

    @Test func stillScenariosSetUpTheirMoment() {
        func build(_ id: PlaygroundScenarioID) -> PlaygroundScenario { PlaygroundScenarios.build(id, now: now) }

        let idle = build(.idleOnBranch).initial
        #expect(!idle.isBusy(idle.rootSessionID))
        #expect(idle.changedFiles.map(\.additions).reduce(0, +) == 128)
        #expect(idle.changedFiles.map(\.deletions).reduce(0, +) == 14)
        #expect(idle.todos.filter { $0.status == .completed }.count == 3)
        #expect(idle.todos.count == 5)

        let clean = build(.cleanWorktree)
        #expect(clean.boundSession.directory == PlaygroundContent.worktreeCheckout)
        #expect(clean.initial.changedFiles.isEmpty)
        #expect(clean.initial.branch != nil)

        let queued = build(.runningQueued).initial
        #expect(queued.isBusy(queued.rootSessionID))
        #expect(pendingPrompts(queued).count == 2)

        #expect(pill(build(.backgroundWork).initial)?.label == "2 subagents")

        let needsInput = build(.needsInput)
        #expect(needsInput.collapsesPermission)
        #expect(pill(needsInput.initial)?.needsInput == true)
        #expect(needsInput.initial.questions.count == 1)

        let side = build(.sideQuestionReady)
        #expect(side.readySideQuestions.count == 1)
        #expect(side.initial.isBusy(side.boundSessionID))

        let failed = build(.requestFailed).initial
        #expect(failed.messages(failed.rootSessionID).last?.failure != nil)

        let repeated = build(.repeatedFailure).initial
        let limits = repeated.messages(repeated.rootSessionID).compactMap(\.failure).filter(\.isUsageLimit)
        #expect(limits.count == 5)
        #expect(Set(limits.map(\.message)).count == 1)

        let busy = build(.busyCorner)
        #expect(busy.collapsesPermission)
        #expect(busy.readySideQuestions.count == 1 && busy.runningSideQuestions.count == 1)
        #expect(pendingPrompts(busy.initial).count == 2)
        #expect(pill(busy.initial) != nil)

        let keyboard = build(.keyboardUp).initial
        #expect(pill(keyboard)?.needsInput == false)
        #expect(keyboard.branch != nil)

        #expect(build(.childSession).boundSession.parentID != nil)
    }

    @Test func cleanWorktreeShowsTheWorktreeCheckout() async {
        let scenario = PlaygroundScenarios.build(.cleanWorktree, now: now)
        let session = PlaygroundSession(scenario: scenario)
        defer { session.close() }
        await session.prepare()
        let viewModel = session.chatViewModel
        viewModel.startObserving()
        await viewModel.loadMessages()

        #expect(await eventually { viewModel.uiState.worktreeCheckout })
        #expect(viewModel.uiState.projectLabel == "acme-web-coupon-field")
        viewModel.stopObserving()
    }

    @Test func nextFinishesAStreamingStepThenRunsTheNextAtOnce() async {
        let clock = ManualTestClock(epochMs: now)
        let session = PlaygroundSession(scenario: scripted([
            PlaygroundStep(label: "stream", frames: ["one", "one two", "one two three"].enumerated().map { index, text in
                PlaygroundFrame(afterMs: index == 0 ? 100 : 500) { state, _ in branch(state, text) }
            }),
            PlaygroundStep(afterMs: 5_000, label: "done") { state, _ in branch(state, "done") },
        ]), clock: clock)
        defer { session.close() }
        await session.prepare()
        // Two frames of the three-frame step have streamed.
        #expect(await finishWait(clock, waiting: 1, ms: 100))
        #expect(await eventually { session.world.state.branch == "one" })
        #expect(await finishWait(clock, waiting: 2, ms: 500))
        #expect(await eventually { session.world.state.branch == "one two" })
        #expect(session.player.progress.shownSteps == 1)
        #expect(session.player.progress.label == "stream")

        session.player.next()
        #expect(session.world.state.branch == "one two three")
        #expect(session.player.progress.isPlaying)

        session.player.pause()
        session.player.next()
        #expect(session.world.state.branch == "done")
        #expect(session.player.progress.shownSteps == 2)
        #expect(session.player.progress.isFinished)
        #expect(!session.player.progress.isPlaying)
    }

    @Test func fastPlayWaitsAQuarterAndScalesAWaitInProgress() async {
        let clock = ManualTestClock(epochMs: now)
        let session = PlaygroundSession(scenario: scripted([
            PlaygroundStep(afterMs: 200, label: "first") { state, _ in branch(state, "first") },
            PlaygroundStep(afterMs: 2_000, label: "second") { state, _ in branch(state, "second") },
        ]), clock: clock)
        defer { session.close() }
        session.player.setFast(true)
        #expect(session.player.progress.isFast)
        #expect(session.player.nextWaitMs == 50)

        await session.prepare()
        #expect(await finishWait(clock, waiting: 1, ms: 50))
        #expect(await eventually { session.world.state.branch == "first" })
        // 2 000 ms at 4× is 500 ms; pause partway, then the speed scales what is left.
        #expect(await eventually { clock.requestedSleeps.count == 2 && clock.pendingSleeps == 1 })
        #expect(clock.requestedSleeps.last == .milliseconds(500))
        clock.advance(by: .milliseconds(100))
        session.player.pause()
        #expect(session.player.nextWaitMs == 400)
        session.player.setFast(false)
        #expect(session.player.nextWaitMs == 400 * PlaygroundPlayer.fastFactor)
        session.player.setFast(true)
        #expect(session.player.nextWaitMs == 400)
        #expect(session.world.state.branch == "first")

        session.player.play()
        // Play waits only the quarter-speed remainder, not a full wait at either speed.
        #expect(await eventually { clock.requestedSleeps.count == 3 && clock.pendingSleeps == 1 })
        #expect(clock.requestedSleeps.last == .milliseconds(400))
        clock.advance(by: .milliseconds(399))
        #expect(session.world.state.branch == "first")
        clock.advance(by: .milliseconds(1))
        #expect(await eventually { session.world.state.branch == "second" })
    }

    @Test func realScreenModelStreamsTheReplyIncrementally() async {
        let scenario = PlaygroundScenarios.build(.streamingTurn, now: now)
        let session = PlaygroundSession(scenario: scenario)
        defer { session.close() }
        await session.prepare()
        // Step through the script here instead of waiting on its timers.
        session.player.pause()
        let viewModel = session.chatViewModel
        viewModel.startObserving()
        await viewModel.loadMessages()

        let replyStep = scenario.steps.firstIndex { $0.label == "Reply streams" }!
        for step in scenario.steps.prefix(replyStep) {
            session.world.update { step.apply($0, now) }
        }
        var seen: [String] = []
        for frame in scenario.steps[replyStep].frames {
            session.world.update { frame.apply($0, now) }
            let expected = session.world.state.messages(root).last!.text
            #expect(await eventually { viewModel.uiState.messages.first { $0.id == "pg-l1-a" }?.text == expected })
            if let shown = viewModel.uiState.messages.first(where: { $0.id == "pg-l1-a" })?.text, shown != seen.last {
                seen.append(shown)
            }
        }
        #expect(seen.count >= 5, "the reply showed in several frames: \(seen)")
        for (before, after) in zip(seen, seen.dropFirst()) {
            #expect(after.hasPrefix(before))
        }
        #expect(seen.last == scenario.finalState(now: now).messages(root).last?.text)
        viewModel.stopObserving()
    }

    @Test func realScreenModelFollowsTheSubagentsScript() async {
        let scenario = PlaygroundScenarios.build(.subagents, now: now)
        let session = PlaygroundSession(scenario: scenario)
        defer { session.close() }
        await session.prepare()
        // Step through the script here instead of waiting on its timers.
        session.player.pause()
        let viewModel = session.chatViewModel
        viewModel.startObserving()
        await viewModel.loadMessages()

        #expect(await eventually { viewModel.uiState.backgroundWorkPill?.label == "2 subagents" })

        session.world.update { scenario.steps[0].apply($0, now) }
        #expect(await eventually { viewModel.uiState.backgroundWorkPill?.label == "explore needs input · 1 running" })
        #expect(viewModel.uiState.permissionRequest != nil)

        for step in scenario.steps.dropFirst() {
            session.world.update { step.apply($0, now) }
        }
        #expect(await eventually { viewModel.uiState.backgroundWorkPill == nil && viewModel.uiState.permissionRequest == nil })
        viewModel.stopObserving()
    }

    @Test func leavingMidScriptStopsTheScript() async {
        let clock = ManualTestClock(epochMs: now)
        let session = PlaygroundSession(scenario: scripted([
            PlaygroundStep(afterMs: 50, label: "first") { state, _ in branch(state, "first") },
            PlaygroundStep(afterMs: 150, label: "second") { state, _ in branch(state, "second") },
        ]), clock: clock)
        await session.prepare()
        #expect(session.player.progress.isPlaying)
        #expect(await finishWait(clock, waiting: 1, ms: 50))
        #expect(await eventually { session.world.state.branch == "first" })
        #expect(await eventually { clock.requestedSleeps.count == 2 && clock.pendingSleeps == 1 })
        session.close()
        let afterClose = session.world.state
        // Closing cancelled the wait for the second step; time passing runs nothing.
        #expect(await eventually { clock.pendingSleeps == 0 })
        clock.advance(by: .milliseconds(300))
        await Task.yield()
        #expect(session.world.state == afterClose)
        #expect(session.world.state.branch == "first")
        #expect(!session.player.progress.isPlaying)
    }

    @Test func pauseThenPlayKeepsTheRemainingWait() async {
        let clock = ManualTestClock(epochMs: now)
        let session = PlaygroundSession(scenario: scripted([
            PlaygroundStep(afterMs: 600, label: "only") { state, _ in branch(state, "done") },
        ]), clock: clock)
        defer { session.close() }
        await session.prepare()
        #expect(await eventually { clock.pendingSleeps == 1 })
        clock.advance(by: .milliseconds(300))
        session.player.pause()
        #expect(session.player.nextWaitMs == 300)
        #expect(session.world.state.branch != "done")

        session.player.play()
        // Play waits the remaining 300 ms, not a full 600 ms again.
        #expect(await eventually { clock.requestedSleeps.count == 2 && clock.pendingSleeps == 1 })
        #expect(clock.requestedSleeps.last == .milliseconds(300))
        clock.advance(by: .milliseconds(299))
        #expect(session.world.state.branch != "done")
        clock.advance(by: .milliseconds(1))
        #expect(await eventually { session.world.state.branch == "done" })
        #expect(session.player.progress.isFinished)
    }

    @Test func restartMidScriptStartsAFreshWorldWithoutStackingIsolation() async {
        let preferences = SessionChatDisplayPreferences(defaults: freshDefaults("restart"))
        let before = ProductAnalytics.suppressionCount
        let model = SessionChatPlaygroundModel(preferences: preferences)
        defer { model.close() }
        #expect(model.session?.scenario.id == .longConversation)
        #expect(ProductAnalytics.suppressionCount == before + 1)
        #expect(preferences.isSandboxed)

        model.select(.streamingTurn)
        let first = model.session!
        #expect(await eventually { model.isReady && first.player.progress.shownSteps == 1 })
        first.player.setFast(true)

        model.restart()
        let second = model.session!
        #expect(second !== first)
        #expect(second.scenario.id == .streamingTurn)
        #expect(second.player.progress.shownSteps == 0)
        #expect(second.player.progress.isFast, "restart keeps the speed")
        #expect(!first.player.progress.isPlaying)
        let firstAfterRestart = first.world.state
        #expect(await eventually { model.isReady && second.player.progress.isPlaying })
        try? await Task.sleep(for: .milliseconds(300))
        #expect(first.world.state == firstAfterRestart)

        model.selectNext()
        #expect(model.session?.scenario.id == .followUps)
        model.selectPrevious()
        model.selectPrevious()
        #expect(model.session?.scenario.id == .longSession)
        model.select(.childSession)
        model.selectNext()
        #expect(model.session?.scenario.id == .longConversation)
        #expect(model.stepCounts[.streamingTurn] == 10)
        #expect(model.stepCounts[.longConversation] == 0)
        // Switching scenarios does not stack isolation.
        #expect(ProductAnalytics.suppressionCount == before + 1)
    }

    @Test func closingReleasesAnalyticsAndPreferences() {
        let defaults = freshDefaults("close")
        let preferences = SessionChatDisplayPreferences(defaults: defaults)
        let before = ProductAnalytics.suppressionCount
        let model = SessionChatPlaygroundModel(preferences: preferences)
        #expect(ProductAnalytics.suppressionCount == before + 1)
        #expect(preferences.isSandboxed)

        model.close()
        model.close()
        #expect(ProductAnalytics.suppressionCount == before)
        #expect(!preferences.isSandboxed)
        #expect(model.isClosed)
        let session = model.session
        model.select(.idleOnBranch)
        #expect(model.session === session, "a closed playground opens nothing")
    }

    @Test func playgroundLeavesRealPreferencesUntouched() {
        let defaults = freshDefaults("untouched")
        // An updated install that has not answered the Timeline Style picker yet.
        defaults.set("standard", forKey: "timelineStyle")
        defaults.set(false, forKey: "timelineStylePickerDone")
        let stored = defaults.dictionaryRepresentation().filter { Self.preferenceKeys.contains($0.key) }
        let preferences = SessionChatDisplayPreferences(defaults: defaults)
        #expect(preferences.timelineStylePickerPending)

        let model = SessionChatPlaygroundModel(preferences: preferences)
        // The one-time picker stays for the real app.
        #expect(!preferences.timelineStylePickerPending)
        // What Session Chat writes when the user answers it or switches delivery.
        preferences.dismissTimelineStylePicker()
        preferences.setTimelineStyle(.stepRail)
        preferences.setFollowUpDelivery(.queue)
        preferences.setCollapseConsecutiveToolCalls(false)
        #expect(preferences.timelineStyle == .stepRail)
        model.close()

        let after = defaults.dictionaryRepresentation().filter { Self.preferenceKeys.contains($0.key) }
        #expect(NSDictionary(dictionary: after).isEqual(to: stored))
        #expect(preferences.timelineStylePickerPending)
        #expect(preferences.timelineStyle == .standard)
        #expect(preferences.followUpDelivery == .steer)
        #expect(preferences.collapseConsecutiveToolCalls)
    }

    private static let preferenceKeys: Set<String> = [
        "collapseConsecutiveToolCalls", "chipTimeline", "timelineStyle", "followUpDelivery",
        "timelineStylePickerDone",
    ]

    private func freshDefaults(_ name: String) -> UserDefaults {
        let suite = "SessionChatPlaygroundTests.\(name)"
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        return defaults
    }

    /// Subagents with `steps` in place of its script.
    private func scripted(_ steps: [PlaygroundStep]) -> PlaygroundScenario {
        var scenario = PlaygroundScenarios.build(.subagents, now: now)
        scenario.steps = steps
        return scenario
    }

    /// Waits until the script has asked for its `waiting`-th sleep, then lets `ms` pass.
    private func finishWait(_ clock: ManualTestClock, waiting: Int, ms: Int64) async -> Bool {
        guard await eventually({ clock.requestedSleeps.count == waiting && clock.pendingSleeps == 1 }),
              clock.requestedSleeps.last == .milliseconds(ms)
        else { return false }
        clock.advance(by: .milliseconds(ms))
        return true
    }

    private func runningFold(_ scenario: PlaygroundScenario) -> [PlaygroundState] {
        scenario.steps.reduce(into: [scenario.initial]) { states, step in states.append(step.apply(states.last!, now)) }
    }

    private func pendingPrompts(_ state: PlaygroundState) -> [PendingPrompt] {
        SessionChatViewModel.pendingPrompts(loaded: state.messages(state.rootSessionID), optimistic: [])
    }

    private func tools(_ messages: [Message]) -> [ToolPart] {
        messages.flatMap(\.parts).compactMap { part -> ToolPart? in
            if case let .tool(tool) = part { return tool }
            return nil
        }
    }

    private func eventually(_ condition: () -> Bool) async -> Bool {
        let deadline = ContinuousClock.now + TestWait.backstop
        while ContinuousClock.now < deadline {
            if condition() { return true }
            try? await Task.sleep(for: .milliseconds(50))
        }
        return condition()
    }

    private func pill(_ state: PlaygroundState) -> SessionChatBackgroundWorkPill? {
        SessionChatBackgroundWork.pill(for: SessionChatBackgroundWork.subagents(
            messages: state.messages(state.rootSessionID),
            sessions: state.sessions,
            busySessionIDs: Set(state.activity.keys),
            requestSessionIDs: state.permissions.map(\.sessionID) + state.questions.map(\.sessionID)
        ))
    }

    private func expectConsistent(_ id: PlaygroundScenarioID, _ state: PlaygroundState) {
        let sessionIDs = Set(state.sessions.map(\.id))
        #expect(state.messages.keys.allSatisfy(sessionIDs.contains), "\(id) has messages only for its sessions")
        #expect(state.activity.keys.allSatisfy(sessionIDs.contains), "\(id) is busy only in its sessions")
        let askers = state.permissions.map(\.sessionID) + state.questions.map(\.sessionID)
        #expect(askers.allSatisfy(sessionIDs.contains), "\(id) asks only from its sessions")
        for (sessionID, messages) in state.messages {
            #expect(Set(messages.map(\.id)).count == messages.count, "\(id)/\(sessionID) message ids are unique")
            let toolIDs = messages.flatMap(\.parts).compactMap { part -> String? in
                if case let .tool(tool) = part { return tool.id }
                return nil
            }
            #expect(Set(toolIDs).count == toolIDs.count, "\(id)/\(sessionID) tool ids are unique")
        }
    }
}

private func branch(_ state: PlaygroundState, _ name: String) -> PlaygroundState {
    var copy = state
    copy.branch = name
    return copy
}

private extension PlaygroundSession {
    /// A session whose world reads `clock` and whose script waits on it.
    convenience init(scenario: PlaygroundScenario, clock: ManualTestClock) {
        self.init(scenario: scenario, now: { clock.epochMs }, sleep: { try await clock.sleep($0) })
    }
}
