package dev.opencode.mobile.ui.worktrees

import androidx.lifecycle.viewModelScope
import dev.opencode.mobile.R
import dev.opencode.mobile.data.remote.V1CreatedWorktree
import dev.opencode.mobile.data.remote.V1WorktreeHttp
import dev.opencode.mobile.data.remote.WorktreeHttpException
import dev.opencode.mobile.data.remote.WorktreeRemote
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogBuffer
import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeWorktree
import dev.opencode.mobile.domain.home.HomeWorktreeRequest
import dev.opencode.mobile.domain.home.HomeWorktreeSession
import dev.opencode.mobile.domain.home.HomeWorktreesFeed
import dev.opencode.mobile.domain.home.HomeWorktreesSnapshot
import dev.opencode.mobile.domain.session.FileDiffStatus
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.session.VcsFileStatus
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.worktree.CreateWorktreeRequest
import dev.opencode.mobile.domain.worktree.CreatedWorktree
import dev.opencode.mobile.domain.worktree.DefaultWorktreeRepository
import dev.opencode.mobile.domain.worktree.RemoveWorktreeRequest
import dev.opencode.mobile.domain.worktree.WorktreeCreateError
import dev.opencode.mobile.domain.worktree.WorktreeCreateScope
import dev.opencode.mobile.domain.worktree.WorktreeLoad
import dev.opencode.mobile.domain.worktree.WorktreeRemoveError
import dev.opencode.mobile.domain.worktree.WorktreeRepository
import dev.opencode.mobile.ui.text.EnglishStrings
import dev.opencode.mobile.ui.text.english
import dev.opencode.mobile.ui.worktree.WorktreeCreateOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class WorktreesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun groupsWorktreesUnderTheirProjectWithSessionsRunningAndChanges() =
        runTest(dispatcher) {
            val feed = feed(sessions = listOf(session("s1", "/wt/search", running = true), session("s2", "/wt/search")))
            val model = model(feed, changes = mapOf("/wt/search" to 3, "/wt/typo" to 0))
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(2, state.worktreeCount)
            assertEquals(2, state.projectCount)
            val acme = state.groups.first()
            assertEquals("/repo", acme.mainCheckout)
            assertEquals(listOf("search", "typo"), acme.worktrees.map { it.name })
            val search = acme.worktrees.first()
            assertTrue(search.isRunning)
            assertEquals(3, search.changeCount)
            assertEquals(0, acme.worktrees[1].changeCount)
            assertTrue(state.groups[1].worktrees.isEmpty())
        }

    @Test
    fun aRunningSessionBlocksRemoveAndCanBeOpened() =
        runTest(dispatcher) {
            val feed = feed(sessions = listOf(session("s1", "/wt/search", running = true, title = "Search")))
            val model = model(feed)
            advanceUntilIdle()
            model.requestRemove("/wt/search")
            val dialog = model.state.value.dialog as WorktreeRemoveDialogUi.Blocked
            assertEquals("search", dialog.name)
            model.showRunningSession()
            advanceUntilIdle()

            assertNull(model.state.value.dialog)
            assertEquals(WorktreesEvent.OpenSession("s1", "Search", "/wt/search"), model.events.first())
        }

    @Test
    fun removeConfirmation_saysSessionsStayWithoutCountingThem() =
        runTest(dispatcher) {
            val feed = feed(sessions = listOf(session("s1", "/wt/search"), session("s2", "/wt/search")))
            val model = model(feed, changes = mapOf("/wt/search" to 0, "/wt/typo" to 0))
            advanceUntilIdle()

            model.requestRemove("/wt/search")
            assertTrue((model.state.value.dialog as WorktreeRemoveDialogUi.Confirm).hasSessions)
            model.dismissDialog()
            model.requestRemove("/wt/typo")
            assertFalse((model.state.value.dialog as WorktreeRemoveDialogUi.Confirm).hasSessions)
            // Home lists a window of sessions (#981), so the copy names no number.
            val note = EnglishStrings.string(R.string.worktrees_remove_sessions_stay, emptyArray())
            assertFalse(note.any { it.isDigit() } || note.contains("%"))
        }

    @Test
    fun uncommittedChangesForceTheRemoveAndTheRowLeaves() =
        runTest(dispatcher) {
            val feed = feed(sessions = listOf(session("s2", "/wt/search")))
            val repository = FakeRemoveRepository()
            val model = model(feed, repository, changes = mapOf("/wt/search" to 2))
            advanceUntilIdle()

            model.requestRemove("/wt/search")
            val confirm = model.state.value.dialog as WorktreeRemoveDialogUi.Confirm
            assertEquals(2, confirm.changeCount)
            assertTrue(confirm.hasSessions)
            assertTrue(confirm.losesChanges)
            model.confirmRemove()
            advanceUntilIdle()

            assertEquals(listOf(RemoveWorktreeRequest("acme", "/repo", "/wt/search", force = true)), repository.requests)
            assertEquals(listOf("typo"), model.state.value.groups.first().worktrees.map { it.name })
            assertEquals("search", (model.state.value.snackbar as WorktreesSnackbarUi.Removed).name)
            assertEquals(mapOf("/wt/search" to "acme"), feed.removed.value)
        }

    @Test
    fun aCleanWorktreeIsRemovedWithoutForceAndShowsRemovingMeanwhile() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val repository = FakeRemoveRepository(gate = gate)
            val model = model(feed(), repository, changes = mapOf("/wt/typo" to 0))
            advanceUntilIdle()

            model.requestRemove("/wt/typo")
            assertFalse((model.state.value.dialog as WorktreeRemoveDialogUi.Confirm).losesChanges)
            model.confirmRemove()
            advanceUntilIdle()
            assertTrue(model.state.value.groups.first().worktrees.single { it.name == "typo" }.isRemoving)
            gate.complete(Unit)
            advanceUntilIdle()

            assertFalse(repository.requests.single().force)
        }

    @Test
    fun forceRequiredAsksAgainWithUnknownChanges() =
        runTest(dispatcher) {
            val repository = FakeRemoveRepository(errors = mutableListOf(WorktreeRemoveError.ForceRequired("dirty")))
            val model = model(feed(), repository)
            advanceUntilIdle()

            model.requestRemove("/wt/typo")
            model.confirmRemove()
            advanceUntilIdle()
            val again = model.state.value.dialog as WorktreeRemoveDialogUi.Confirm
            assertTrue(again.changesUnknown)
            model.confirmRemove()
            advanceUntilIdle()

            assertEquals(listOf(false, true), repository.requests.map { it.force })
        }

    @Test
    fun anUnreadableChangeCountWarnsInsteadOfActingClean() =
        runTest(dispatcher) {
            // No status for /wt/typo: the request fails, as on a server that cannot tell.
            val repository = FakeRemoveRepository()
            val model = model(feed(), repository)
            advanceUntilIdle()

            model.requestRemove("/wt/typo")
            val confirm = model.state.value.dialog as WorktreeRemoveDialogUi.Confirm
            assertTrue(confirm.changesUnchecked)
            assertTrue(confirm.warnsAboutChanges)
            assertFalse(confirm.losesChanges)
            model.confirmRemove()
            advanceUntilIdle()

            // v2 does not force on a guess; a dirty checkout comes back as ForceRequired.
            assertFalse(repository.requests.single().force)
        }

    @Test
    fun anotherServerDropsTheCachedChangeCounts() =
        runTest(dispatcher) {
            val feed = feed()
            val status = FakeStatusRepository(mapOf("/wt/search" to 1, "/wt/typo" to 0))
            model(feed, status = status)
            advanceUntilIdle()
            assertEquals(2, status.calls)

            feed.clear()
            advanceUntilIdle()
            feed.publish(feed().snapshot.value)
            advanceUntilIdle()

            assertEquals(4, status.calls)
        }

    @Test
    fun aFailureKeepsTheRowAndOffersRetry() =
        runTest(dispatcher) {
            val repository = FakeRemoveRepository(errors = mutableListOf(WorktreeRemoveError.Failed("Invalid worktree directory")))
            val feed = feed()
            val model = model(feed, repository, changes = mapOf("/wt/typo" to 0))
            advanceUntilIdle()

            model.requestRemove("/wt/typo")
            model.confirmRemove()
            advanceUntilIdle()

            val failed = model.state.value.snackbar as WorktreesSnackbarUi.Failed
            assertEquals(UiText.verbatim("Invalid worktree directory"), failed.message)
            val row = model.state.value.groups.first().worktrees.single { it.name == "typo" }
            assertFalse(row.isRemoving)
            assertTrue(feed.removed.value.isEmpty())

            model.retry(failed.directory)
            assertTrue(model.state.value.dialog is WorktreeRemoveDialogUi.Confirm)
        }

    @Test
    fun showOnHomeAndNewSessionGoBackToHome() =
        runTest(dispatcher) {
            val feed = feed()
            val model = model(feed)
            advanceUntilIdle()
            model.openActions("/wt/search")
            assertEquals("Acme", model.state.value.actions?.projectName)
            model.showOnHome("/wt/search")
            assertNull(model.state.value.actions)
            model.newSessionHere("/wt/typo")
            advanceUntilIdle()

            assertEquals(HomeWorktreeRequest.ShowSessions("acme", "/wt/search"), feed.requests.first())
            assertEquals(HomeWorktreeRequest.NewSession("/wt/typo"), feed.requests.first())
            assertEquals(WorktreesEvent.Close, model.events.first())
            assertEquals(WorktreesEvent.Close, model.events.first())
        }

    @Test
    fun menuCountsWorktreesAndTheProjectsThatHaveThem() {
        val snapshot = feed().snapshot.value

        assertEquals(2, snapshot.worktreeCount)
        assertEquals(1, snapshot.projectsWithWorktrees)
        assertEquals(0, HomeWorktreesSnapshot().worktreeCount)
    }

    @Test
    fun aFolderTheServerDidNotListAsAWorktreeIsNotARow() =
        runTest(dispatcher) {
            // The added path /tmp/repo is the main checkout through a symlink: Home groups it as a
            // non-main entry, but the server never listed it as a worktree.
            val feed = HomeWorktreesFeed()
            feed.publish(
                HomeWorktreesSnapshot(
                    projects =
                        listOf(
                            HomeProject(
                                key = "acme",
                                projectId = "acme",
                                displayName = "Acme",
                                memberPaths = listOf("/tmp/repo"),
                                isRepository = true,
                                worktrees =
                                    listOf(
                                        HomeWorktree("/private/tmp/repo", branch = "main", isMain = true),
                                        HomeWorktree("/tmp/repo", branch = "main"),
                                        HomeWorktree("/wt/a"),
                                    ),
                            ),
                        ),
                    removableDirectories = setOf("/wt/a"),
                ),
            )
            val model = model(feed)
            advanceUntilIdle()

            assertEquals(listOf("/wt/a"), model.state.value.groups.single().worktrees.map { it.directory })
            model.requestRemove("/tmp/repo")
            assertNull(model.state.value.dialog)
            assertEquals(1, feed.snapshot.value.worktreeCount)
        }

    @Test
    fun oneFolderUnderTwoSpellingsIsOneRow() =
        runTest(dispatcher) {
            // v1 lists /tmp/…; Home also knows the folder (and the main checkout) as /private/tmp/….
            val feed = HomeWorktreesFeed()
            feed.publish(
                HomeWorktreesSnapshot(
                    projects =
                        listOf(
                            HomeProject(
                                key = "acme",
                                projectId = "acme",
                                displayName = "Acme",
                                memberPaths = listOf("/tmp/repo"),
                                isRepository = true,
                                worktrees =
                                    listOf(
                                        HomeWorktree("/private/tmp/repo", branch = "main", isMain = true),
                                        HomeWorktree("/private/tmp/wt/v1-cleanup", branch = "opencode/v1-cleanup"),
                                        HomeWorktree("/tmp/repo", branch = "main"),
                                        HomeWorktree("/tmp/wt/v1-cleanup", branch = "opencode/v1-cleanup"),
                                    ),
                            ),
                        ),
                    sessions = listOf(session("s1", "/private/tmp/wt/v1-cleanup")),
                    removableDirectories = setOf("/tmp/wt/v1-cleanup", "/tmp/repo"),
                ),
            )
            val model = model(feed, changes = mapOf("/tmp/wt/v1-cleanup" to 0))
            advanceUntilIdle()

            val rows = model.state.value.groups.single().worktrees
            assertEquals(listOf("/tmp/wt/v1-cleanup"), rows.map { it.directory })
            assertEquals("v1-cleanup", rows.single().name)
            assertEquals(1, feed.snapshot.value.worktreeCount)
            model.requestRemove("/private/tmp/wt/v1-cleanup")
            assertEquals("/tmp/wt/v1-cleanup", (model.state.value.dialog as WorktreeRemoveDialogUi.Confirm).directory)
        }

    @Test
    fun anUnreachableServerGetsAPlainMessage() =
        runTest(dispatcher) {
            val repository =
                FakeRemoveRepository(errors = mutableListOf(WorktreeRemoveError.Unreachable("unexpected end of stream on http://10.0.2.2:4096/")))
            val model = model(feed(), repository, changes = mapOf("/wt/typo" to 0))
            advanceUntilIdle()

            model.requestRemove("/wt/typo")
            model.confirmRemove()
            advanceUntilIdle()

            val failed = model.state.value.snackbar as WorktreesSnackbarUi.Failed
            assertNull(failed.message)
        }

    @Test
    fun theMainCheckoutCannotBeRemoved() =
        runTest(dispatcher) {
            val model = model(feed())
            advanceUntilIdle()

            model.requestRemove("/repo")
            model.openActions("/repo")

            assertNull(model.state.value.dialog)
            assertNull(model.state.value.actions)
        }

    @Test
    fun aProjectWithoutWorktreesIsAGroupOfItsProjectAndTheNewWorktreeRow() =
        runTest(dispatcher) {
            val model = model(feed())
            advanceUntilIdle()

            val web = model.state.value.groups[1]
            assertEquals("Web", web.displayName)
            assertTrue(web.worktrees.isEmpty())
            assertTrue(web.newWorktree.enabled)
            // An enabled row is the bare "New worktree…"; only a disabled one explains itself.
            assertNull(web.newWorktree.subtitle)
            assertTrue(model.state.value.groups.all { it.newWorktree.enabled })
        }

    @Test
    fun anotherServerClosesTheOpenCreateForm() =
        runTest(dispatcher) {
            val feed = feed()
            val model = model(feed, FakeRemoveRepository())
            advanceUntilIdle()
            model.openCreate("acme")
            advanceUntilIdle()
            assertEquals("/repo", model.state.value.createForm?.sourceDirectory)

            feed.publish(HomeWorktreesSnapshot())
            advanceUntilIdle()

            assertNull(model.state.value.createForm)
        }

    @Test
    fun newWorktreeCreatesInPlaceAndAsksHomeToListTheProjectAgain() =
        runTest(dispatcher) {
            val feed = feed()
            val repository = FakeRemoveRepository()
            val model = model(feed, repository)
            advanceUntilIdle()

            model.openCreate("acme")
            advanceUntilIdle()
            val form = model.state.value.createForm!!
            assertEquals(WorktreeCreateOrigin.Worktrees("acme"), form.origin)
            assertEquals("/repo", form.sourceDirectory)
            assertEquals("main", form.sourceBranch)
            assertEquals("Create", form.submitLabel.english())
            model.updateCreateName("tax-fix")
            model.submitCreate()
            advanceUntilIdle()

            assertEquals(listOf(CreateWorktreeRequest("acme", "/repo", "tax-fix", baseRef = null)), repository.createRequests)
            assertNull(model.state.value.createForm)
            // It stays on the screen: Home lists the project again, which adds the row here.
            assertEquals(HomeWorktreeRequest.Created("/repo"), feed.requests.first())
            assertTrue(model.events.isEmptyNow())
        }

    @Test
    fun aV2ServerPicksTheBaseInTheForm() =
        runTest(dispatcher) {
            val repository = FakeRemoveRepository(branches = listOf("main", "dev"))
            val model = model(feed(), repository, protocol = ServerProtocol.V2)
            advanceUntilIdle()

            model.openCreate("acme")
            advanceUntilIdle()
            assertTrue(model.state.value.createForm!!.baseSelectable)
            model.showCreateBasePicker()
            advanceUntilIdle()
            assertTrue(model.state.value.createForm!!.basePickerVisible)
            model.selectCreateBase("dev")
            model.updateCreateName("tax-fix")
            model.submitCreate()
            advanceUntilIdle()

            assertEquals(listOf(CreateWorktreeRequest("acme", "/repo", "tax-fix", baseRef = "dev")), repository.createRequests)
        }

    @Test
    fun aFailedCreateKeepsTheFormAndListsNothing() =
        runTest(dispatcher) {
            val feed = feed()
            val repository = FakeRemoveRepository(createError = WorktreeCreateError("fatal: already exists"))
            val model = model(feed, repository)
            advanceUntilIdle()

            model.openCreate("web")
            model.updateCreateName("tax-fix")
            model.submitCreate()
            advanceUntilIdle()

            val form = model.state.value.createForm!!
            assertEquals("Couldn't create the worktree: fatal: already exists", form.errorMessage?.english())
            assertEquals("tax-fix", form.name)
            model.dismissCreate()
            advanceUntilIdle()
            assertNull(model.state.value.createForm)
        }

    @Test
    fun closingTheFormMidCreateStillAsksHomeToListTheProjectAgain() =
        runTest(dispatcher) {
            DiagnosticLogBuffer.shared.clear()
            val feed = feed()
            val gate = CompletableDeferred<Unit>()
            val model = model(feed, FakeRemoveRepository(onCreate = { gate.await() }))
            advanceUntilIdle()
            model.openCreate("acme")
            model.submitCreate()
            advanceUntilIdle()

            model.dismissCreate()
            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(model.state.value.createForm)
            assertEquals(HomeWorktreeRequest.Created("/repo"), feed.nextRequest())
            assertEquals("worktree create success project=acme", loggedLine("worktree create"))
        }

    @Test
    fun closingTheFormBeforeAFailedCreateListsNothing() =
        runTest(dispatcher) {
            DiagnosticLogBuffer.shared.clear()
            val feed = feed()
            val gate = CompletableDeferred<Unit>()
            val error = WorktreeCreateError("fatal: already exists", logCause = "HTTP 409")
            val model = model(feed, FakeRemoveRepository(createError = error, onCreate = { gate.await() }))
            advanceUntilIdle()
            model.openCreate("acme")
            model.submitCreate()
            advanceUntilIdle()

            model.dismissCreate()
            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(model.state.value.createForm)
            assertNull(feed.nextRequest())
            assertEquals("worktree create failed project=acme cause=HTTP 409", loggedLine("worktree create"))
        }

    /** #1357: Back during a create used to cancel the request, and Home never listed the worktree. */
    @Test
    fun leavingTheScreenMidCreateStillAsksHomeToListTheProjectAgain() =
        runTest(dispatcher) {
            DiagnosticLogBuffer.shared.clear()
            val feed = feed()
            val gate = CompletableDeferred<Unit>()
            val model = model(feed, FakeRemoveRepository(onCreate = { gate.await() }))
            advanceUntilIdle()
            model.openCreate("acme")
            model.submitCreate()
            advanceUntilIdle()

            // What clearing the ViewModel does.
            model.viewModelScope.cancel()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(HomeWorktreeRequest.Created("/repo"), feed.nextRequest())
            assertEquals("worktree create success project=acme", loggedLine("worktree create"))
        }

    /** #1357: a create belongs to its server; the next server's Home is not asked about its folder. */
    @Test
    fun aCreateThatFinishesAfterAServerSwitchAsksTheNextHomeForNothing() =
        runTest(dispatcher) {
            DiagnosticLogBuffer.shared.clear()
            val feed = feed()
            val gate = CompletableDeferred<Unit>()
            var profile = "mac"
            val model = model(feed, FakeRemoveRepository(onCreate = { gate.await() }), profileId = { profile })
            advanceUntilIdle()
            model.openCreate("acme")
            model.submitCreate()
            advanceUntilIdle()

            profile = "linux"
            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(feed.nextRequest())
            assertEquals("worktree create success project=acme", loggedLine("worktree create"))
        }

    @Test
    fun aCancelledCreateLogsItsOutcome() =
        runTest(dispatcher) {
            DiagnosticLogBuffer.shared.clear()
            // The HTTP client closes under the request, as on a server switch.
            val model = model(feed(), FakeRemoveRepository(onCreate = { throw CancellationException("client closed") }))
            advanceUntilIdle()

            model.openCreate("acme")
            model.submitCreate()
            advanceUntilIdle()

            assertEquals("worktree create cancelled project=acme", loggedLine("worktree create"))
        }

    /** #1357: the row kept the count of the worktree removed at the same path. */
    @Test
    fun aWorktreeRecreatedAtARemovedPathLoadsItsOwnChangeCount() =
        runTest(dispatcher) {
            val feed = feed()
            val listed = feed.snapshot.value
            val status = FakeStatusRepository(mutableMapOf("/wt/search" to 3, "/wt/typo" to 0))
            val model = model(feed, status = status)
            advanceUntilIdle()
            model.requestRemove("/wt/search")
            model.confirmRemove()
            advanceUntilIdle()

            // Home publishes for another reason before it lists the project again.
            feed.publish(listed.copy(sessions = listOf(session("s1", "/repo"))))
            advanceUntilIdle()
            feed.publish(listed.copy(removableDirectories = setOf("/wt/typo")))
            advanceUntilIdle()
            status.changes["/wt/search"] = 0
            feed.publish(listed)
            advanceUntilIdle()

            val group = model.state.value.groups.first()
            assertEquals(listOf("search" to 0, "typo" to 0), group.worktrees.map { it.name to it.changeCount })
            // The worktree that stayed listed is not asked again.
            assertEquals(3, status.calls)
        }

    @Test
    fun aLateChangeCountOfARemovedWorktreeIsDropped() =
        runTest(dispatcher) {
            val feed = feed()
            val listed = feed.snapshot.value
            val gate = CompletableDeferred<Unit>()
            val status = FakeStatusRepository(mutableMapOf("/wt/search" to 3, "/wt/typo" to 0), firstAnswer = gate)
            val model = model(feed, status = status)
            advanceUntilIdle()

            feed.publish(listed.copy(removableDirectories = setOf("/wt/typo")))
            advanceUntilIdle()
            status.changes["/wt/search"] = 0
            feed.publish(listed)
            advanceUntilIdle()
            gate.complete(Unit)
            advanceUntilIdle()

            val group = model.state.value.groups.first()
            val row = group.worktrees.first { it.name == "search" }
            assertEquals(0, row.changeCount)
        }

    /** #1357: the log says why a create failed, without the server's words, a path or a branch. */
    @Test
    fun aFailedCreateLogsItsCauseWithoutServerText() =
        runTest(dispatcher) {
            for ((error, cause) in failures) {
                DiagnosticLogBuffer.shared.clear()
                val model = model(feed(), DefaultWorktreeRepository(FailingWorktreeRemote(error)) { ServerProtocol.V2 }, protocol = ServerProtocol.V2)
                advanceUntilIdle()

                model.openCreate("acme")
                model.updateCreateName("tax-fix")
                model.submitCreate()
                awaitIo { model.state.value.createForm?.errorMessage != null }

                assertEquals(
                    "Couldn't create the worktree: ${shownText(error)}",
                    model.state.value.createForm?.errorMessage?.english(),
                )
                assertEquals("worktree create failed project=acme cause=$cause", loggedLine("worktree create failed"))
            }
        }

    /** #1357: the same for a remove. */
    @Test
    fun aFailedRemoveLogsItsCauseWithoutServerText() =
        runTest(dispatcher) {
            for ((error, cause) in failures) {
                DiagnosticLogBuffer.shared.clear()
                val repository = DefaultWorktreeRepository(FailingWorktreeRemote(error)) { ServerProtocol.V2 }
                val model = model(feed(), repository, changes = mapOf("/wt/typo" to 0))
                advanceUntilIdle()

                model.requestRemove("/wt/typo")
                model.confirmRemove()
                advanceUntilIdle()

                val failed = model.state.value.snackbar as WorktreesSnackbarUi.Failed
                val expected = if (error is WorktreeHttpException) UiText.verbatim(shownText(error)) else null
                assertEquals(expected, failed.message)
                assertEquals("worktree remove failed project=acme cause=$cause", loggedLine("worktree remove failed"))
            }
        }

    @Test
    fun aServerThatCannotCreateDisablesEveryNewWorktreeRow() =
        runTest(dispatcher) {
            val repository = FakeRemoveRepository()
            val model = model(feed(), repository)
            advanceUntilIdle()

            repository.canCreate.value = false
            advanceUntilIdle()

            val row = model.state.value.groups.first().newWorktree
            assertFalse(row.enabled)
            assertEquals("This server can't create worktrees", row.subtitle?.english())
            model.openCreate("acme")
            advanceUntilIdle()
            assertNull(model.state.value.createForm)
        }

    @Test
    fun aboutOpensAndCloses() =
        runTest(dispatcher) {
            val model = model(feed())
            advanceUntilIdle()

            assertFalse(model.state.value.aboutVisible)
            model.openAbout()
            assertTrue(model.state.value.aboutVisible)
            model.dismissAbout()
            assertFalse(model.state.value.aboutVisible)
        }

    @Test
    fun theActionsSheetCarriesTheWorktreePath() =
        runTest(dispatcher) {
            val model = model(feed())
            advanceUntilIdle()

            model.openActions("/wt/search")

            assertEquals("/wt/search", model.state.value.actions?.directory)
            assertEquals("search", model.state.value.actions?.name)
        }

    /** Failures whose text names a path, a branch or the server, with the cause to log for each. */
    private val failures =
        listOf(
            WorktreeHttpException(409, """{"name":"WorktreeError","data":{"message":"$SERVER_TEXT"}}""") to "HTTP 409",
            WorktreeHttpException(502, SERVER_TEXT) to "HTTP 502",
            java.net.ConnectException("Failed to connect to /192.0.2.4:4096") to "ConnectException",
        )

    private fun shownText(error: Exception): String = if (error is WorktreeHttpException) SERVER_TEXT else error.message.orEmpty()

    private fun loggedLine(prefix: String): String? =
        DiagnosticLogBuffer.shared
            .snapshot()
            .entries
            .lastOrNull { it.message.startsWith(prefix) }
            ?.message

    /** The create form calls the repository on Dispatchers.IO, which the test scheduler does not drive. */
    private fun TestScope.awaitIo(done: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!done() && System.nanoTime() < deadline) {
            advanceUntilIdle()
            Thread.sleep(5)
        }
        advanceUntilIdle()
        assertTrue("the create did not finish", done())
    }

    private fun TestScope.model(
        feed: HomeWorktreesFeed,
        repository: WorktreeRepository = FakeRemoveRepository(),
        changes: Map<String, Int> = emptyMap(),
        protocol: ServerProtocol = ServerProtocol.V1,
        status: FakeStatusRepository = FakeStatusRepository(changes),
        profileId: () -> String? = { "mac" },
    ) = WorktreesViewModel(
        feed,
        repository,
        status,
        WorktreeCreateScope(CoroutineScope(SupervisorJob() + dispatcher)),
        profileId,
    ) { protocol }

    /** The next request Home has waiting; null when there is none. */
    private suspend fun HomeWorktreesFeed.nextRequest(): HomeWorktreeRequest? = withTimeoutOrNull(1) { requests.first() }

    /** Nothing is waiting in the one-shot events. */
    private fun kotlinx.coroutines.flow.Flow<WorktreesEvent>.isEmptyNow(): Boolean {
        var seen = false
        val job = kotlinx.coroutines.CoroutineScope(dispatcher).launch { collect { seen = true } }
        dispatcher.scheduler.runCurrent()
        job.cancel()
        return !seen
    }

    private fun feed(sessions: List<HomeWorktreeSession> = emptyList()) =
        HomeWorktreesFeed().apply {
            publish(
                HomeWorktreesSnapshot(
                    projects =
                        listOf(
                            HomeProject(
                                key = "acme",
                                projectId = "acme",
                                displayName = "Acme",
                                memberPaths = listOf("/repo"),
                                isRepository = true,
                                worktrees =
                                    listOf(
                                        HomeWorktree("/repo", branch = "main", isMain = true),
                                        HomeWorktree("/wt/search", branch = "feature/search"),
                                        HomeWorktree("/wt/typo"),
                                    ),
                            ),
                            HomeProject(
                                key = "web",
                                projectId = "web",
                                displayName = "Web",
                                memberPaths = listOf("/web"),
                                isRepository = true,
                                worktrees = listOf(HomeWorktree("/web", isMain = true)),
                            ),
                            HomeProject(
                                key = "path:/notes",
                                projectId = null,
                                displayName = "notes",
                                memberPaths = listOf("/notes"),
                                isRepository = false,
                                worktrees = emptyList(),
                            ),
                        ),
                    sessions = sessions,
                    removableDirectories = setOf("/wt/search", "/wt/typo"),
                ),
            )
        }

    private fun session(
        id: String,
        directory: String,
        running: Boolean = false,
        title: String = id,
    ) = HomeWorktreeSession(id = id, title = title, directory = directory, isRunning = running)

    private class FakeRemoveRepository(
        private val errors: MutableList<WorktreeRemoveError> = mutableListOf(),
        private val gate: CompletableDeferred<Unit>? = null,
        private val createError: WorktreeCreateError? = null,
        private val branches: List<String> = emptyList(),
        /** Runs while a create is in flight, before the server's answer. */
        private val onCreate: suspend () -> Unit = {},
    ) : WorktreeRepository {
        val requests = mutableListOf<RemoveWorktreeRequest>()
        val createRequests = mutableListOf<CreateWorktreeRequest>()
        override val canCreate = MutableStateFlow(true)

        override suspend fun create(request: CreateWorktreeRequest): CreatedWorktree {
            createRequests += request
            onCreate()
            createError?.let { throw it }
            return CreatedWorktree("/wt/${request.name}", request.name, branch = null)
        }

        override suspend fun baseBranches(directory: String): List<String> = branches

        override suspend fun remove(request: RemoveWorktreeRequest) {
            requests += request
            gate?.await()
            errors.removeFirstOrNull()?.let { throw it }
        }

        override suspend fun load(
            addedPath: String,
            projectId: String?,
            mainWorktree: String?,
        ): WorktreeLoad = WorktreeLoad.Unloaded

        override suspend fun loadRefreshed(
            addedPath: String,
            projectId: String?,
            mainWorktree: String?,
        ): WorktreeLoad = WorktreeLoad.Unloaded

        override suspend fun refresh(projectId: String): Boolean = false

        override suspend fun refetch(projectId: String): WorktreeLoad = WorktreeLoad.Unloaded

        override fun onDisconnected() = Unit

        override fun onConnection(key: String) = Unit
    }

    private class FailingWorktreeRemote(
        private val error: Exception,
    ) : WorktreeRemote {
        override suspend fun listV2(projectId: String): List<String> = throw error

        override suspend fun refreshV2(projectId: String): Unit = throw error

        override suspend fun listV1(directory: String): V1WorktreeHttp = throw error

        override suspend fun createV2(
            projectId: String,
            from: String,
            name: String,
            branch: String?,
        ): String = throw error

        override suspend fun createV1(
            directory: String,
            name: String,
        ): V1CreatedWorktree = throw error

        override suspend fun branchesV2(directory: String): List<String> = throw error

        override suspend fun removeV2(
            projectId: String,
            directory: String,
            force: Boolean,
        ): Unit = throw error

        override suspend fun removeV1(
            projectDirectory: String,
            directory: String,
        ): Unit = throw error
    }

    private companion object {
        const val SERVER_TEXT = "fatal: '/wt/tax-fix' is already used by branch 'feature/tax-fix'"
    }

    private class FakeStatusRepository(
        changes: Map<String, Int>,
        /** Holds the first answer, which is the count from when it was asked. */
        private val firstAnswer: CompletableDeferred<Unit>? = null,
    ) : SessionRepository by unsupportedSessionRepository() {
        val changes = changes.toMutableMap()
        var calls = 0

        override suspend fun getVcsStatus(directory: String?): List<VcsFileStatus> {
            calls += 1
            val isFirst = calls == 1
            val count = changes[directory] ?: error("no status for $directory")
            if (isFirst) firstAnswer?.await()
            return List(count) { VcsFileStatus("file$it.kt", FileDiffStatus.Modified, 1, 0) }
        }
    }
}

private fun unsupportedSessionRepository(): SessionRepository =
    Proxy.newProxyInstance(
        SessionRepository::class.java.classLoader,
        arrayOf(SessionRepository::class.java),
    ) { _, method, _ -> throw UnsupportedOperationException(method.name) } as SessionRepository
