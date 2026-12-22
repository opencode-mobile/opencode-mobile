package dev.opencode.mobile.ui.push

import dev.opencode.mobile.domain.push.PushDeepLink
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PushOpenHandlerTest {
    private val requests = MutableStateFlow<PushDeepLink?>(null)
    private val steps = mutableListOf<String>()
    private val opened = mutableListOf<PushOpenTarget>()

    private fun link(
        profileId: String,
        sessionId: String?,
    ) = PushDeepLink(profileId = profileId, sessionId = sessionId, directory = "/Users/example/project", title = "Title")

    private fun consume(link: PushDeepLink) {
        steps += "consume ${link.sessionId}"
        requests.compareAndSet(link, null)
    }

    @Test
    fun aLinkForAnotherServerSwitchesAndOpensItsSessionAfterItWasConsumed() =
        runTest {
            val switch = CompletableDeferred<PushOpenViewModel.Result>()
            backgroundScope.launch {
                handlePushOpens(
                    requests = requests,
                    consume = ::consume,
                    activate = {
                        steps += "switch ${it.profileId}"
                        switch.await()
                    },
                    awaitSwitchReset = { steps += "reset" },
                    openSession = {
                        steps += "open ${it.sessionId}"
                        opened += it
                        true
                    },
                )
            }

            requests.value = link(profileId = "other", sessionId = "ses_b")
            runCurrent()
            // Consumed and still switching: the cleared request must not stop the open.
            assertNull(requests.value)
            assertEquals(listOf("consume ses_b", "switch other"), steps)

            switch.complete(PushOpenViewModel.Result.Switched)
            runCurrent()

            assertEquals(listOf("consume ses_b", "switch other", "reset", "open ses_b"), steps)
            assertEquals(listOf(PushOpenTarget("ses_b", "/Users/example/project", "Title")), opened)
        }

    @Test
    fun aTapDuringASwitchOpensAfterIt() =
        runTest {
            val firstSwitch = CompletableDeferred<PushOpenViewModel.Result>()
            backgroundScope.launch {
                handlePushOpens(
                    requests = requests,
                    consume = ::consume,
                    activate = { if (it.sessionId == "ses_b") firstSwitch.await() else PushOpenViewModel.Result.Active },
                    awaitSwitchReset = {},
                    openSession = {
                        opened += it
                        true
                    },
                )
            }

            requests.value = link(profileId = "other", sessionId = "ses_b")
            runCurrent()
            requests.value = link(profileId = "other", sessionId = "ses_c")
            runCurrent()
            firstSwitch.complete(PushOpenViewModel.Result.Switched)
            runCurrent()

            assertEquals(listOf("ses_b", "ses_c"), opened.map { it.sessionId })
        }

    @Test
    fun aRemovedServerOrALinkWithoutASessionOpensNothing() =
        runTest {
            backgroundScope.launch {
                handlePushOpens(
                    requests = requests,
                    consume = ::consume,
                    activate = {
                        if (it.profileId == "gone") PushOpenViewModel.Result.Missing else PushOpenViewModel.Result.Active
                    },
                    awaitSwitchReset = {},
                    openSession = {
                        opened += it
                        true
                    },
                )
            }

            requests.value = link(profileId = "gone", sessionId = "ses_b")
            runCurrent()
            requests.value = link(profileId = "active", sessionId = null)
            runCurrent()

            assertEquals(emptyList<PushOpenTarget>(), opened)
        }
}
