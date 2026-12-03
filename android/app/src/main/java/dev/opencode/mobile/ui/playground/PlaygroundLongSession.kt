package dev.opencode.mobile.ui.playground

import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.domain.session.SessionActivity
import dev.opencode.mobile.ui.playground.PlaygroundContent.ROOT_SESSION_ID
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import dev.opencode.mobile.ui.playground.PlaygroundLongSessionContent as L
import dev.opencode.mobile.ui.playground.PlaygroundToolCall as Call

/**
 * L1 Long session: a dark-mode feature built over four turns, a few minutes at 1×. Reasoning and
 * long replies stream, about forty tool calls run (reads, searches, edits with diffs, new files, a
 * fetch, commands that print as they go, a failing typecheck), the todo list moves, a steer and a
 * queued prompt land, two subagents run and one asks permission, and screenshots and a chart come
 * back as pictures drawn on the device.
 */
internal object PlaygroundLongSession {
    private const val PAGES_CHILD = "pg-ls-child-pages"
    private const val ACCOUNT_CHILD = "pg-ls-child-account"

    fun build(nowMs: Long): PlaygroundScenario {
        val initial =
            PlaygroundState(
                rootSessionId = ROOT_SESSION_ID,
                sessions =
                    listOf(
                        PlaygroundContent.session(
                            ROOT_SESSION_ID,
                            "Dark mode for the storefront",
                            nowMs,
                            agentName = PlaygroundContent.AGENT,
                        ),
                    ),
                messages = mapOf(ROOT_SESSION_ID to PlaygroundContent.baseHistory(nowMs)),
                branch = PlaygroundContent.BRANCH,
            )
        val steps =
            buildList {
                add(
                    PlaygroundStep(800, "Prompt with a mockup") { state, now ->
                        state
                            .upsert(
                                ROOT_SESSION_ID,
                                PlaygroundContent.userMessage(
                                    "pg-ls-u1",
                                    L.PROMPT,
                                    now,
                                    files =
                                        listOf(
                                            PlaygroundContent.picture("pg-ls-u1-img", "header-mockup.png", PlaygroundPicture.Mockup),
                                        ),
                                ),
                            ).upsert(ROOT_SESSION_ID, working("pg-ls-a1", now))
                            .withActivity(ROOT_SESSION_ID, SessionActivity.Running)
                    },
                )
                addAll(themeTurn().steps)
                add(
                    PlaygroundStep(900, "Steer delivered") { state, now ->
                        state
                            .completed(ROOT_SESSION_ID, "pg-ls-a1", now)
                            .deliver(ROOT_SESSION_ID, "pg-ls-steer", now)
                            .upsert(ROOT_SESSION_ID, working("pg-ls-a2", now))
                    },
                )
                addAll(checkoutTurn().steps)
                add(
                    PlaygroundStep(900, "Queued prompt runs") { state, now ->
                        state
                            .completed(ROOT_SESSION_ID, "pg-ls-a2", now)
                            .deliver(ROOT_SESSION_ID, "pg-ls-q1", now)
                            .upsert(ROOT_SESSION_ID, working("pg-ls-a3", now))
                    },
                )
                addAll(auditTurn().steps)
                add(
                    PlaygroundStep(1_200, "Audit done") { state, now ->
                        state.completed(ROOT_SESSION_ID, "pg-ls-a3", now).withActivity(ROOT_SESSION_ID, SessionActivity.Idle)
                    },
                )
                add(
                    PlaygroundStep(2_500, "Another prompt") { state, now ->
                        state
                            .upsert(ROOT_SESSION_ID, PlaygroundContent.userMessage("pg-ls-u4", L.RELEASE_PROMPT, now))
                            .upsert(ROOT_SESSION_ID, working("pg-ls-a4", now))
                            .withActivity(ROOT_SESSION_ID, SessionActivity.Running)
                    },
                )
                addAll(releaseTurn().steps)
                add(
                    PlaygroundStep(800, "Notes done") { state, now ->
                        state.completed(ROOT_SESSION_ID, "pg-ls-a4", now).withActivity(ROOT_SESSION_ID, SessionActivity.Idle)
                    },
                )
                add(
                    PlaygroundStep(2_500, "One more prompt") { state, now ->
                        state
                            .upsert(ROOT_SESSION_ID, PlaygroundContent.userMessage("pg-ls-u5", L.SNAPSHOT_PROMPT, now))
                            .upsert(ROOT_SESSION_ID, working("pg-ls-a5", now))
                            .withActivity(ROOT_SESSION_ID, SessionActivity.Running)
                    },
                )
                addAll(snapshotTurn().steps)
                add(
                    PlaygroundStep(800, "Session done") { state, now ->
                        state
                            .completed(ROOT_SESSION_ID, "pg-ls-a5", now)
                            .withActivity(ROOT_SESSION_ID, SessionActivity.Idle)
                            .copy(changedFiles = L.changedFiles, turnDiff = L.turnDiff)
                    },
                )
            }
        return PlaygroundScenario(id = PlaygroundScenarioId.LongSession, initial = initial, steps = steps)
    }

    /** Turn 1: plan, explore, build the theme, fail a typecheck, fix it, test, screenshot, summarise. */
    private fun themeTurn() =
        PlaygroundTurnScript("pg-ls-a1").apply {
            think("Reasoning streams", L.REASONING)
            say("Plan streams", L.PLAN)
            todos("Todos written", L.todoItems, completed = 0)
            tools(
                "Exploring the code",
                listOf(
                    Call.glob("src/**/*.{css,ts,tsx}", L.sourceFiles),
                    Call.grep("--color-", matches = L.tokenMatches),
                    Call.grep("#[0-9a-fA-F]{6}", matches = L.hexMatches),
                    Call.read("src/theme/tokens.ts", L.tokensFile),
                    Call.read("tailwind.config.ts", L.tailwindFile),
                    Call.read("src/components/Header.tsx", L.headerFile),
                ),
                finishEveryMs = 650,
            )
            say("Findings stream", L.FINDINGS)
            todos("First todo done", L.todoItems, completed = 1)
            tools(
                "Tokens and provider",
                listOf(
                    Call.edit("src/theme/tokens.ts", L.TOKENS_PATCH),
                    Call.write("src/theme/ThemeProvider.tsx", L.PROVIDER_FILE),
                ),
                finishEveryMs = 1_400,
            )
            tools(
                "Toggle in the header",
                listOf(
                    Call.write("src/components/ThemeToggle.tsx", L.TOGGLE_FILE),
                    Call.edit("src/components/Header.tsx", L.HEADER_PATCH),
                    Call.edit("index.html", L.INDEX_PATCH),
                ),
                finishEveryMs = 1_000,
            )
            todos("Three todos done", L.todoItems, completed = 3)
            command("Typecheck fails", "npm run typecheck", L.typecheckFailure, error = "Process exited with code 2")
            think("Rethinks the types", L.TYPES_REASONING)
            tools("Fixes the types", listOf(Call.edit("src/theme/ThemeProvider.tsx", L.PROVIDER_PATCH)))
            step("A steer arrives", 600) { state, now ->
                state.upsert(
                    ROOT_SESSION_ID,
                    PlaygroundContent.userMessage("pg-ls-steer", L.STEER, now, delivery = FollowUpDelivery.Steer, waitingForPickup = true),
                )
            }
            command("Typecheck passes", "npm run typecheck", L.typecheckPass)
            command("Tests print as they run", "npm test -- theme", L.themeTests, everyMs = 320)
            todos("Four todos done", L.todoItems, completed = 4)
            tools(
                "Screenshots",
                listOf(
                    Call.screenshot(
                        "Storefront, light and dark",
                        "https://shop.example.com/",
                        listOf(
                            PlaygroundContent.picture("pg-ls-shot-light", "storefront-light.png", PlaygroundPicture.StorefrontLight),
                            PlaygroundContent.picture("pg-ls-shot-dark", "storefront-dark.png", PlaygroundPicture.StorefrontDark),
                        ),
                    ),
                ),
                finishEveryMs = 1_600,
            )
            say("Summary streams", L.SUMMARY)
            attach(
                "Phone pictures",
                listOf(
                    PlaygroundContent.picture("pg-ls-phone-light", "product-light.png", PlaygroundPicture.PhoneLight, seed = 2),
                    PlaygroundContent.picture("pg-ls-phone-dark", "product-dark.png", PlaygroundPicture.PhoneDark, seed = 2),
                ),
            )
            say("Checks stream", L.CHECKS)
        }

    /** Turn 2, the steer: the checkout card form in dark mode; a prompt is queued meanwhile. */
    private fun checkoutTurn() =
        PlaygroundTurnScript("pg-ls-a2").apply {
            think("Reasoning streams", L.CHECKOUT_REASONING)
            tools(
                "Reads the card form",
                listOf(
                    Call.read("src/checkout/CardForm.tsx", L.cardFormFile),
                    Call.grep("bg-white|#fff", path = "src/checkout", matches = L.cardFormMatches),
                ),
            )
            step("A prompt is queued", 700) { state, now ->
                state.upsert(
                    ROOT_SESSION_ID,
                    PlaygroundContent.userMessage(
                        "pg-ls-q1",
                        L.QUEUED_PROMPT,
                        now,
                        delivery = FollowUpDelivery.Queue,
                        waitingForPickup = true,
                    ),
                )
            }
            tools(
                "Edits the card form",
                listOf(
                    Call.edit("src/checkout/CardForm.module.css", L.CARD_FORM_CSS_PATCH),
                    Call.edit("src/checkout/CardForm.tsx", L.CARD_FORM_PATCH),
                ),
                finishEveryMs = 1_100,
            )
            command("Checkout tests", "npm test -- checkout", L.checkoutTests)
            tools(
                "Screenshot",
                listOf(
                    Call.screenshot(
                        "Checkout on a phone, dark",
                        "https://shop.example.com/checkout",
                        listOf(
                            PlaygroundContent.picture("pg-ls-checkout-dark", "checkout-dark.png", PlaygroundPicture.PhoneDark, seed = 3),
                        ),
                    ),
                ),
                finishEveryMs = 1_400,
            )
            say("Reply streams", L.CHECKOUT_REPLY)
        }

    /** Turn 3, the queued prompt: two subagents audit the pages, one asks permission, then fixes land. */
    private fun auditTurn() =
        PlaygroundTurnScript("pg-ls-a3").apply {
            say("Splits the audit", L.AUDIT_INTRO)
            step("Subagents start", 900) { state, now ->
                state
                    .copy(
                        sessions =
                            state.sessions +
                                listOf(
                                    PlaygroundContent.session(
                                        PAGES_CHILD,
                                        "Audit product and search pages",
                                        now,
                                        ROOT_SESSION_ID,
                                        "explore",
                                    ),
                                    PlaygroundContent.session(
                                        ACCOUNT_CHILD,
                                        "Audit account and checkout pages",
                                        now,
                                        ROOT_SESSION_ID,
                                        "general",
                                    ),
                                ),
                    ).withAudit(now, pagesDone = false, accountDone = false, progress = 1)
            }
            step("Subagents read files", 1_800) { state, now -> state.withAudit(now, pagesDone = false, accountDone = false, progress = 2) }
            step("explore asks permission", 1_600) { state, _ ->
                state.copy(
                    permissions =
                        listOf(
                            PlaygroundContent.bashPermission(
                                "pg-ls-perm",
                                PAGES_CHILD,
                                command = "npx stylelint \"src/pages/**/*.css\"",
                                always = "npx stylelint *",
                            ),
                        ),
                )
            }
            step("Permission allowed", 3_500) { state, now ->
                state.withAudit(now, pagesDone = false, accountDone = false, progress = 3).copy(permissions = emptyList())
            }
            step("general finishes", 2_200) { state, now -> state.withAudit(now, pagesDone = false, accountDone = true, progress = 3) }
            step("explore finishes", 2_200) { state, now -> state.withAudit(now, pagesDone = true, accountDone = true, progress = 3) }
            say("Findings table streams", L.AUDIT_FINDINGS)
            todos("Five todos done", L.todoItems, completed = 5)
            tools("Fixes what the audit found", L.auditFixes.map { (path, patch) -> Call.edit(path, patch) }, finishEveryMs = 550)
            command("Lint passes", "npx stylelint \"src/**/*.css\"", L.lintPass)
            todos("All todos done", L.todoItems, completed = L.todoItems.size)
            say("Chart intro", L.CHART_INTRO)
            attach("Chart", listOf(PlaygroundContent.picture("pg-ls-chart", "css-per-page.png", PlaygroundPicture.Chart, seed = 4)))
            say("Wrap-up streams", L.AUDIT_WRAP_UP)
        }

    /** Turn 4: a long markdown reply with every block kind, after a fetch and a few reads. */
    private fun releaseTurn() =
        PlaygroundTurnScript("pg-ls-a4").apply {
            think("Reasoning streams", L.RELEASE_REASONING)
            tools(
                "Reads the changelog and the docs",
                listOf(
                    Call.read("CHANGELOG.md", L.changelogFile),
                    Call.glob("docs/**/*.md", L.docsFiles),
                    Call.fetch("https://example.com/docs/theming", L.FETCHED_DOCS),
                ),
                finishEveryMs = 900,
            )
            wordsPerFrame = 3
            say("Release notes stream", L.RELEASE_NOTES)
            attach(
                "Before and after",
                listOf(
                    PlaygroundContent.picture("pg-ls-notes-light", "release-light.png", PlaygroundPicture.StorefrontLight, seed = 1),
                    PlaygroundContent.picture("pg-ls-notes-dark", "release-dark.png", PlaygroundPicture.StorefrontDark, seed = 1),
                ),
            )
            say("Migration guide streams", L.MIGRATION_GUIDE)
        }

    /** Turn 5: a test file written, a long test run printing line by line, a gallery of snapshots. */
    private fun snapshotTurn() =
        PlaygroundTurnScript("pg-ls-a5").apply {
            think("Reasoning streams", L.SNAPSHOT_REASONING)
            tools(
                "Looks at the existing tests",
                listOf(
                    Call.glob("tests/**/*", L.specFiles),
                    Call.read("playwright.config.ts", L.playwrightConfigFile),
                ),
            )
            tools(
                "Writes the test",
                listOf(
                    Call.write("tests/themes.spec.ts", L.THEMES_SPEC_FILE),
                    Call.edit("playwright.config.ts", L.PLAYWRIGHT_CONFIG_PATCH),
                ),
                finishEveryMs = 1_500,
            )
            command("Playwright prints as it runs", "npx playwright test themes", L.playwrightRun, everyMs = 380)
            tools(
                "Snapshots",
                listOf(
                    Call.screenshot(
                        "Snapshots, phone and desktop",
                        "https://shop.example.com/",
                        listOf(
                            PlaygroundContent.picture(
                                "pg-ls-snap-phone-light",
                                "home-phone-light.png",
                                PlaygroundPicture.PhoneLight,
                                seed = 4,
                            ),
                            PlaygroundContent.picture(
                                "pg-ls-snap-phone-dark",
                                "home-phone-dark.png",
                                PlaygroundPicture.PhoneDark,
                                seed = 4,
                            ),
                            PlaygroundContent.picture(
                                "pg-ls-snap-desktop-light",
                                "search-light.png",
                                PlaygroundPicture.StorefrontLight,
                                seed = 2,
                            ),
                            PlaygroundContent.picture(
                                "pg-ls-snap-desktop-dark",
                                "search-dark.png",
                                PlaygroundPicture.StorefrontDark,
                                seed = 2,
                            ),
                        ),
                    ),
                ),
                finishEveryMs = 1_800,
            )
            say("Summary streams", L.SNAPSHOT_SUMMARY)
        }

    /** An assistant reply that is still running and has nothing to show yet. */
    private fun working(
        id: String,
        nowMs: Long,
    ): Message = PlaygroundContent.assistant(id, nowMs, emptyList(), completedAtMs = null)

    /** The two audit tasks in `pg-ls-a3` and their child sessions; [progress] is how many child tool calls each shows. */
    private fun PlaygroundState.withAudit(
        nowMs: Long,
        pagesDone: Boolean,
        accountDone: Boolean,
        progress: Int,
    ): PlaygroundState {
        val start = messages(ROOT_SESSION_ID).firstOrNull { it.id == "pg-ls-a3" }?.sentAtEpochMs ?: nowMs

        fun calls(
            prefix: String,
            files: List<String>,
            done: Boolean,
        ): List<JsonObject> =
            files.take(progress).mapIndexed { index, file ->
                PlaygroundContent.childToolCall(
                    "$prefix-c$index",
                    if (index == 2) "bash" else "read",
                    if (index == 2) {
                        buildJsonObject { put("command", "npx stylelint \"src/pages/**/*.css\"") }
                    } else {
                        buildJsonObject { put("filePath", file) }
                    },
                    running = !done && index == progress - 1,
                )
            }
        val withTasks =
            upsertPart(
                ROOT_SESSION_ID,
                "pg-ls-a3",
                PlaygroundContent.subagentTask(
                    "pg-ls-a3-task1",
                    PAGES_CHILD,
                    "explore",
                    "Audit product and search pages",
                    if (pagesDone) ToolStatus.Completed else ToolStatus.Running,
                    start,
                    output = if (pagesDone) L.PAGES_AUDIT_RESULT else null,
                    childTools = calls("pg-ls-pages", listOf("src/pages/Product.tsx", "src/pages/Search.tsx", ""), pagesDone),
                ),
            ).upsertPart(
                ROOT_SESSION_ID,
                "pg-ls-a3",
                PlaygroundContent.subagentTask(
                    "pg-ls-a3-task2",
                    ACCOUNT_CHILD,
                    "general",
                    "Audit account and checkout pages",
                    if (accountDone) ToolStatus.Completed else ToolStatus.Running,
                    start,
                    output = if (accountDone) L.ACCOUNT_AUDIT_RESULT else null,
                    childTools = calls("pg-ls-account", listOf("src/pages/Account.tsx", "src/checkout/Summary.tsx", ""), accountDone),
                ),
            )
        return withTasks
            .copy(
                messages =
                    withTasks.messages +
                        (
                            PAGES_CHILD to
                                PlaygroundScenarios.childTranscript(
                                    PAGES_CHILD,
                                    "Audit product and search pages",
                                    nowMs,
                                    running = !pagesDone,
                                )
                        ) +
                        (
                            ACCOUNT_CHILD to
                                PlaygroundScenarios.childTranscript(
                                    ACCOUNT_CHILD,
                                    "Audit account and checkout pages",
                                    nowMs,
                                    running = !accountDone,
                                )
                        ),
            ).withActivity(PAGES_CHILD, if (pagesDone) SessionActivity.Idle else SessionActivity.Running)
            .withActivity(ACCOUNT_CHILD, if (accountDone) SessionActivity.Idle else SessionActivity.Running)
    }
}
