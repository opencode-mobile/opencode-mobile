import Foundation

/// L1 Long session: a dark-mode feature built over four turns, a few minutes at 1×. Reasoning and
/// long replies stream, about forty tool calls run (reads, searches, edits with diffs, new files, a
/// fetch, commands that print as they go, a failing typecheck), the todo list moves, a steer and a
/// queued prompt land, two subagents run and one asks permission, and screenshots and a chart come
/// back as pictures drawn on the device.
extension PlaygroundScenarios {
    private typealias PC = PlaygroundContent
    private typealias Call = PlaygroundToolCall
    private typealias L = PlaygroundLongSessionContent

    private static let pagesChild = "pg-ls-child-pages"
    private static let accountChild = "pg-ls-child-account"

    static func longSession(_ now: Int64) -> PlaygroundScenario {
        let root = PlaygroundContent.rootSessionID
        var initial = state("Dark mode for the storefront", now: now, PC.baseHistory(now: now))
        initial.branch = PC.branch

        var steps: [PlaygroundStep] = [
            PlaygroundStep(afterMs: 800, label: "Prompt with a mockup") { state, now in
                state
                    .upsert(root, PC.userMessage("pg-ls-u1", L.prompt, now, files: [PC.picture("pg-ls-u1-img", "header-mockup.png", .mockup, seed: 0)]))
                    .upsert(root, working("pg-ls-a1", now))
                    .withActivity(root, .running)
            },
        ]
        steps += themeTurn().steps
        steps.append(PlaygroundStep(afterMs: 900, label: "Steer delivered") { state, now in
            complete(state, "pg-ls-a1", now: now)
                .deliver(root, "pg-ls-steer", now: now)
                .upsert(root, working("pg-ls-a2", now))
        })
        steps += checkoutTurn().steps
        steps.append(PlaygroundStep(afterMs: 900, label: "Queued prompt runs") { state, now in
            complete(state, "pg-ls-a2", now: now)
                .deliver(root, "pg-ls-q1", now: now)
                .upsert(root, working("pg-ls-a3", now))
        })
        steps += auditTurn().steps
        steps.append(PlaygroundStep(afterMs: 1_200, label: "Audit done") { state, now in
            complete(state, "pg-ls-a3", now: now).withActivity(root, .idle)
        })
        steps.append(PlaygroundStep(afterMs: 2_500, label: "Another prompt") { state, now in
            state
                .upsert(root, PC.userMessage("pg-ls-u4", L.releasePrompt, now))
                .upsert(root, working("pg-ls-a4", now))
                .withActivity(root, .running)
        })
        steps += releaseTurn().steps
        steps.append(PlaygroundStep(afterMs: 800, label: "Notes done") { state, now in
            complete(state, "pg-ls-a4", now: now).withActivity(root, .idle)
        })
        steps.append(PlaygroundStep(afterMs: 2_500, label: "One more prompt") { state, now in
            state
                .upsert(root, PC.userMessage("pg-ls-u5", L.snapshotPrompt, now))
                .upsert(root, working("pg-ls-a5", now))
                .withActivity(root, .running)
        })
        steps += snapshotTurn().steps
        steps.append(PlaygroundStep(afterMs: 800, label: "Session done") { state, now in
            var done = complete(state, "pg-ls-a5", now: now).withActivity(root, .idle)
            done.changedFiles = L.changedFiles
            done.turnDiff = L.turnDiff
            return done
        })
        return PlaygroundScenario(id: .longSession, initial: initial, steps: steps)
    }

    // MARK: - Turns

    /// Turn 1: plan, explore, build the theme, fail a typecheck, fix it, test, screenshot, summarise.
    private static func themeTurn() -> PlaygroundTurnScript {
        let root = PlaygroundContent.rootSessionID
        var turn = PlaygroundTurnScript(messageID: "pg-ls-a1")
        turn.think("Reasoning streams", L.reasoning)
        turn.say("Plan streams", L.plan)
        turn.todos("Todos written", L.todoItems, completed: 0)
        turn.tools("Exploring the code", [
            Call.glob("src/**/*.{css,ts,tsx}", files: L.sourceFiles),
            Call.grep("--color-", matches: L.tokenMatches),
            Call.grep("#[0-9a-fA-F]{6}", matches: L.hexMatches),
            Call.read("src/theme/tokens.ts", lines: L.tokensFile),
            Call.read("tailwind.config.ts", lines: L.tailwindFile),
            Call.read("src/components/Header.tsx", lines: L.headerFile),
        ], finishEveryMs: 650)
        turn.say("Findings stream", L.findings)
        turn.todos("First todo done", L.todoItems, completed: 1)
        turn.tools("Tokens and provider", [
            Call.edit("src/theme/tokens.ts", patch: L.tokensPatch),
            Call.write("src/theme/ThemeProvider.tsx", L.providerFile),
        ], finishEveryMs: 1_400)
        turn.tools("Toggle in the header", [
            Call.write("src/components/ThemeToggle.tsx", L.toggleFile),
            Call.edit("src/components/Header.tsx", patch: L.headerPatch),
            Call.edit("index.html", patch: L.indexPatch),
        ], finishEveryMs: 1_000)
        turn.todos("Three todos done", L.todoItems, completed: 3)
        turn.command("Typecheck fails", "npm run typecheck", lines: L.typecheckFailure, error: "Process exited with code 2")
        turn.think("Rethinks the types", L.typesReasoning)
        turn.tools("Fixes the types", [Call.edit("src/theme/ThemeProvider.tsx", patch: L.providerPatch)])
        turn.step("A steer arrives", afterMs: 600) { state, now in
            state.upsert(root, PC.userMessage("pg-ls-steer", L.steer, now, delivery: .steer, waitingForPickup: true))
        }
        turn.command("Typecheck passes", "npm run typecheck", lines: L.typecheckPass)
        turn.command("Tests print as they run", "npm test -- theme", lines: L.themeTests, everyMs: 320)
        turn.todos("Four todos done", L.todoItems, completed: 4)
        turn.tools("Screenshots", [
            Call.screenshot("Storefront, light and dark", url: "https://shop.example.com/", [
                PC.picture("pg-ls-shot-light", "storefront-light.png", .storefrontLight, seed: 0),
                PC.picture("pg-ls-shot-dark", "storefront-dark.png", .storefrontDark, seed: 0),
            ]),
        ], finishEveryMs: 1_600)
        turn.say("Summary streams", L.summary)
        turn.attach("Phone pictures", [
            PC.picture("pg-ls-phone-light", "product-light.png", .phoneLight, seed: 2),
            PC.picture("pg-ls-phone-dark", "product-dark.png", .phoneDark, seed: 2),
        ])
        turn.say("Checks stream", L.checks)
        return turn
    }

    /// Turn 2, the steer: the checkout card form in dark mode; a prompt is queued meanwhile.
    private static func checkoutTurn() -> PlaygroundTurnScript {
        let root = PlaygroundContent.rootSessionID
        var turn = PlaygroundTurnScript(messageID: "pg-ls-a2")
        turn.think("Reasoning streams", L.checkoutReasoning)
        turn.tools("Reads the card form", [
            Call.read("src/checkout/CardForm.tsx", lines: L.cardFormFile),
            Call.grep("bg-white|#fff", in: "src/checkout", matches: L.cardFormMatches),
        ])
        turn.step("A prompt is queued", afterMs: 700) { state, now in
            state.upsert(root, queued("pg-ls-q1", L.queuedPrompt, now))
        }
        turn.tools("Edits the card form", [
            Call.edit("src/checkout/CardForm.module.css", patch: L.cardFormCssPatch),
            Call.edit("src/checkout/CardForm.tsx", patch: L.cardFormPatch),
        ], finishEveryMs: 1_100)
        turn.command("Checkout tests", "npm test -- checkout", lines: L.checkoutTests)
        turn.tools("Screenshot", [
            Call.screenshot("Checkout on a phone, dark", url: "https://shop.example.com/checkout", [
                PC.picture("pg-ls-checkout-dark", "checkout-dark.png", .phoneDark, seed: 3),
            ]),
        ], finishEveryMs: 1_400)
        turn.say("Reply streams", L.checkoutReply)
        return turn
    }

    /// Turn 3, the queued prompt: two subagents audit the pages, one asks permission, then fixes land.
    private static func auditTurn() -> PlaygroundTurnScript {
        let root = PlaygroundContent.rootSessionID
        let message = "pg-ls-a3"
        var turn = PlaygroundTurnScript(messageID: message)
        turn.say("Splits the audit", L.auditIntro)
        turn.step("Subagents start", afterMs: 900) { state, now in
            var started = state
            started.sessions += [
                PC.session(pagesChild, "Audit product and search pages", now: now, parentID: root, agentName: "explore"),
                PC.session(accountChild, "Audit account and checkout pages", now: now, parentID: root, agentName: "general"),
            ]
            return withAudit(started, now: now, pagesDone: false, accountDone: false, progress: 1)
        }
        turn.step("Subagents read files", afterMs: 1_800) { state, now in
            withAudit(state, now: now, pagesDone: false, accountDone: false, progress: 2)
        }
        turn.step("explore asks permission", afterMs: 1_600) { state, _ in
            var asking = state
            asking.permissions = [PC.bashPermission(
                "pg-ls-perm",
                sessionID: pagesChild,
                command: "npx stylelint \"src/pages/**/*.css\"",
                always: "npx stylelint *"
            )]
            return asking
        }
        turn.step("Permission allowed", afterMs: 3_500) { state, now in
            var allowed = withAudit(state, now: now, pagesDone: false, accountDone: false, progress: 3)
            allowed.permissions = []
            return allowed
        }
        turn.step("general finishes", afterMs: 2_200) { state, now in
            withAudit(state, now: now, pagesDone: false, accountDone: true, progress: 3)
        }
        turn.step("explore finishes", afterMs: 2_200) { state, now in
            withAudit(state, now: now, pagesDone: true, accountDone: true, progress: 3)
        }
        turn.say("Findings table streams", L.auditFindings)
        turn.todos("Five todos done", L.todoItems, completed: 5)
        turn.tools("Fixes what the audit found", L.auditFixes.map { Call.edit($0.path, patch: $0.patch) }, finishEveryMs: 550)
        turn.command("Lint passes", "npx stylelint \"src/**/*.css\"", lines: L.lintPass)
        turn.todos("All todos done", L.todoItems, completed: L.todoItems.count)
        turn.say("Chart intro", L.chartIntro)
        turn.attach("Chart", [PC.picture("pg-ls-chart", "css-per-page.png", .chart, seed: 4)])
        turn.say("Wrap-up streams", L.auditWrapUp)
        return turn
    }

    /// Turn 4: a long markdown reply with every block kind, after a fetch and a few reads.
    private static func releaseTurn() -> PlaygroundTurnScript {
        var turn = PlaygroundTurnScript(messageID: "pg-ls-a4")
        turn.think("Reasoning streams", L.releaseReasoning)
        turn.tools("Reads the changelog and the docs", [
            Call.read("CHANGELOG.md", lines: L.changelogFile),
            Call.glob("docs/**/*.md", files: L.docsFiles),
            Call.fetch("https://example.com/docs/theming", L.fetchedDocs),
        ], finishEveryMs: 900)
        turn.wordsPerFrame = 3
        turn.say("Release notes stream", L.releaseNotes)
        turn.attach("Before and after", [
            PC.picture("pg-ls-notes-light", "release-light.png", .storefrontLight, seed: 1),
            PC.picture("pg-ls-notes-dark", "release-dark.png", .storefrontDark, seed: 1),
        ])
        turn.say("Migration guide streams", L.migrationGuide)
        return turn
    }

    /// Turn 5: a test file written, a long test run printing line by line, a gallery of snapshots.
    private static func snapshotTurn() -> PlaygroundTurnScript {
        var turn = PlaygroundTurnScript(messageID: "pg-ls-a5")
        turn.think("Reasoning streams", L.snapshotReasoning)
        turn.tools("Looks at the existing tests", [
            Call.glob("tests/**/*", files: L.specFiles),
            Call.read("playwright.config.ts", lines: L.playwrightConfigFile),
        ])
        turn.tools("Writes the test", [
            Call.write("tests/themes.spec.ts", L.themesSpecFile),
            Call.edit("playwright.config.ts", patch: L.playwrightConfigPatch),
        ], finishEveryMs: 1_500)
        turn.command("Playwright prints as it runs", "npx playwright test themes", lines: L.playwrightRun, everyMs: 380)
        turn.tools("Snapshots", [
            Call.screenshot("Snapshots, phone and desktop", url: "https://shop.example.com/", [
                PC.picture("pg-ls-snap-phone-light", "home-phone-light.png", .phoneLight, seed: 4),
                PC.picture("pg-ls-snap-phone-dark", "home-phone-dark.png", .phoneDark, seed: 4),
                PC.picture("pg-ls-snap-desktop-light", "search-light.png", .storefrontLight, seed: 2),
                PC.picture("pg-ls-snap-desktop-dark", "search-dark.png", .storefrontDark, seed: 2),
            ]),
        ], finishEveryMs: 1_800)
        turn.say("Summary streams", L.snapshotSummary)
        return turn
    }

    // MARK: - Subagents

    /// The two audit tasks in `pg-ls-a3` and their child sessions; `progress` is how many child tool calls each shows.
    private static func withAudit(_ state: PlaygroundState, now: Int64, pagesDone: Bool, accountDone: Bool, progress: Int) -> PlaygroundState {
        let root = PlaygroundContent.rootSessionID
        let start = state.messages(root).first { $0.id == "pg-ls-a3" }?.sentAtEpochMs ?? now
        func calls(_ prefix: String, _ files: [String], done: Bool) -> [AnyCodable] {
            files.prefix(progress).enumerated().map { index, file in
                PC.childToolCall("\(prefix)-c\(index)", index == 2 ? "bash" : "read", input: index == 2
                    ? ["command": .string("npx stylelint \"src/pages/**/*.css\"")]
                    : ["filePath": .string(file)], running: !done && index == progress - 1)
            }
        }
        var next = state
            .upsertPart(root, "pg-ls-a3", PC.subagentTask(
                "pg-ls-a3-task1", child: pagesChild, agent: "explore", description: "Audit product and search pages",
                pagesDone ? .completed : .running, start: start,
                output: pagesDone ? L.pagesAuditResult : nil,
                childTools: calls("pg-ls-pages", ["src/pages/Product.tsx", "src/pages/Search.tsx", ""], done: pagesDone)
            ))
            .upsertPart(root, "pg-ls-a3", PC.subagentTask(
                "pg-ls-a3-task2", child: accountChild, agent: "general", description: "Audit account and checkout pages",
                accountDone ? .completed : .running, start: start,
                output: accountDone ? L.accountAuditResult : nil,
                childTools: calls("pg-ls-account", ["src/pages/Account.tsx", "src/checkout/Summary.tsx", ""], done: accountDone)
            ))
        next.messages[pagesChild] = childTranscript(pagesChild, "Audit product and search pages", now: now, running: !pagesDone)
        next.messages[accountChild] = childTranscript(accountChild, "Audit account and checkout pages", now: now, running: !accountDone)
        return next
            .withActivity(pagesChild, pagesDone ? .idle : .running)
            .withActivity(accountChild, accountDone ? .idle : .running)
    }
}
