package dev.opencode.mobile.ui.connection

import androidx.navigation3.runtime.NavKey
import dev.opencode.mobile.ConnectionSetupHome
import dev.opencode.mobile.ServerHealth
import dev.opencode.mobile.ServersHome
import dev.opencode.mobile.SettingsHome
import dev.opencode.mobile.closeConnectionSetup
import dev.opencode.mobile.domain.composer.InMemoryComposerDraftStore
import dev.opencode.mobile.domain.connection.ConnectionProbing
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileCatalog
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ConnectionSessionCoordinator
import dev.opencode.mobile.domain.connection.PairingCodeRedeemException
import dev.opencode.mobile.domain.connection.PairingCodeRedeeming
import dev.opencode.mobile.domain.connection.SecureCredentialStore
import dev.opencode.mobile.domain.connection.SecureCredentialStoreException
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.connection.testConnectionSessionCoordinator
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.model.ModelSelectionConnectionIdentity
import dev.opencode.mobile.domain.model.SessionModelSelection
import dev.opencode.mobile.domain.model.SessionModelSelectionStore
import dev.opencode.mobile.domain.project.ServerProbeError
import dev.opencode.mobile.network.ActiveConnectionManager
import dev.opencode.mobile.network.OpencodeHttpClient
import dev.opencode.mobile.network.OpencodeSseHttpClient
import dev.opencode.mobile.network.ServerConnection
import dev.opencode.mobile.ui.components.OpenCodeSnackbarVariant
import dev.opencode.mobile.ui.text.english
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val qrScanFailureMessage =
    "QR didn't connect. OpenCode 2's pairing API is still changing, so a scan can fail while this app is working. " +
        "Enter the host and connect. Password is optional. A pairing code works too."

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionSetupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun newForm_startsWithEmptyHostAndCollapsedCredentials() {
        val viewModel = viewModel(probe = neverProbe())
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        val state = viewModel.uiState.value
        assertEquals("", state.baseUrl)
        assertEquals("Continue", state.primaryActionLabel.english())
        assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
        assertTrue(ConnectionSetupViewModel.hostIsBlank(state.baseUrl))
    }

    @Test
    fun submit_emptyHost_showsHostError() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = neverProbe())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertEquals("Enter a host", viewModel.uiState.value.hostError?.english())
            assertNull(viewModel.uiState.value.snackbar)
        }

    @Test
    fun submit_create_probesThenSaves() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe = ConnectionProbing { ServerProtocol.V1 },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertEquals(1, store.saved.size)
            assertEquals(ServerProtocol.V1, store.saved.last().serverProtocol)
            assertTrue(store.saved.last().serverUrls.isEmpty())
            assertFalse(viewModel.uiState.value.usesQrLayout)
        }

    @Test
    fun submit_rejectedSignIn_showsPasswordError() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Http(401, "Unauthorized")
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.onPasswordChanged("wrong")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            // The address step found a server that wants a sign-in; this is the sign-in step.
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            val state = viewModel.uiState.value
            assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
            assertTrue(state.requestPasswordFocus)
            assertEquals(ConnectionAddStep.SignIn, state.addStep)
            assertEquals("Authentication failed", state.passwordError?.english())
            assertNull(state.snackbar)
        }

    @Test
    fun submit_unreachableHost_showsHostError() =
        runTest(dispatcher) {
            val failing =
                viewModel(
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Transport(IllegalStateException("down"))
                        },
                )
            failing.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            failing.onBaseUrlChanged("http://10.0.0.1:4096/")
            var saved = false
            failing.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertEquals(ConnectionCredentialSegment.Password, failing.uiState.value.credentialSegment)
            assertEquals("Unable to reach the server", failing.uiState.value.hostError?.english())
            assertNull(failing.uiState.value.snackbar)
        }

    @Test
    fun revertedEdit_keepsSavedProtocol() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe = neverProbe(),
                )
            viewModel.configure(
                initialProfile =
                    ConnectionProfile(
                        baseUrl = "http://10.0.0.1:4096/",
                        username = "opencode",
                        password = "secret",
                        serverProtocol = ServerProtocol.V2,
                        id = "home",
                        name = "Home",
                    ),
                mode = ConnectionSetupMode.Edit,
            )
            assertEquals("Save", viewModel.uiState.value.primaryActionLabel.english())
            assertEquals(ConnectionCredentialSegment.Password, viewModel.uiState.value.credentialSegment)
            assertTrue(viewModel.uiState.value.canSubmitWithoutProbe)

            viewModel.onBaseUrlChanged("http://10.0.0.9:4096/")
            assertFalse(viewModel.uiState.value.canSubmitWithoutProbe)

            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            assertTrue(viewModel.uiState.value.canSubmitWithoutProbe)

            viewModel.submit {}
            advanceUntilIdle()

            assertEquals(ServerProtocol.V2, store.saved.last().serverProtocol)
        }

    @Test
    fun edit_savedQrProfile_renameShowsSaveAndPersistsAddresses() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe = neverProbe(),
                )
            val serverUrls = listOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/")
            viewModel.configure(
                initialProfile =
                    ConnectionProfile(
                        baseUrl = "http://100.64.0.4:4096/",
                        username = "opencode",
                        password = "secret",
                        serverProtocol = ServerProtocol.V2,
                        id = "home",
                        name = "Home",
                        serverUrls = serverUrls,
                    ),
                mode = ConnectionSetupMode.Edit,
            )
            val before = viewModel.uiState.value
            assertTrue(before.showsPrimaryAction)
            assertEquals("Save", before.primaryActionLabel.english())
            assertTrue(before.usesQrLayout)
            assertTrue(before.canSubmitWithoutProbe)

            viewModel.onNameChanged("Studio")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()

            assertTrue(saved)
            assertEquals("Studio", store.saved.last().name)
            assertEquals(serverUrls, store.saved.last().serverUrls)
            assertEquals(ServerProtocol.V2, store.saved.last().serverProtocol)
            assertEquals("secret", store.saved.last().password)
        }

    @Test
    fun qrAddressRows_opentunnelHost_isRemoteTunnel() {
        val rows =
            qrAddressRows(
                ConnectionSetupUiState(
                    baseUrl = "https://Box.OpenTunnel.XYZ/",
                    serverUrls = listOf("https://Box.OpenTunnel.XYZ/"),
                ),
            )
        assertEquals("Remote tunnel", rows.single().title.english())
    }

    @Test
    fun qrAddressHint_tunnelOnly() {
        assertEquals(
            "Remote tunnel saved. Nothing else to pick. It stays until you turn remote access off.",
            qrAddressHint(listOf("https://a.opentunnel.xyz/", "https://b.opentunnel.xyz/")).english(),
        )
    }

    @Test
    fun qrAddressHint_tailscalePlusLocalNetwork() {
        assertEquals(
            "Tailscale is used when it answers. Local network is the fallback.",
            qrAddressHint(listOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/")).english(),
        )
    }

    @Test
    fun savedAddresses_allUnreachable_offersPairAgainWithoutPasswordFocus() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Transport(IllegalStateException("down"))
                        },
                )
            viewModel.configure(
                initialProfile =
                    ConnectionProfile(
                        baseUrl = "http://192.168.1.3:4096/",
                        username = "opencode",
                        password = "secret",
                        id = "home",
                        serverUrls =
                            listOf(
                                "http://192.168.1.3:4096/",
                                "http://100.64.0.4:4096/",
                            ),
                    ),
                mode = ConnectionSetupMode.Edit,
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertTrue(state.usesQrLayout)
            assertFalse(state.requestPasswordFocus)
            assertEquals(SavedAddressRecovery.Unreachable, state.addressRecovery)
            assertEquals("Can't reach the saved address. Pair again.", state.pairAgainMessage?.english())
            assertEquals(null, state.snackbar)
        }

    @Test
    fun savedAddress_unauthorized_offersPairAgainWithoutPasswordFocus() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Http(401, "Unauthorized")
                        },
                )
            viewModel.configure(
                initialProfile =
                    ConnectionProfile(
                        baseUrl = "http://192.168.1.3:4096/",
                        username = "opencode",
                        password = "secret",
                        id = "home",
                        serverUrls = listOf("http://192.168.1.3:4096/"),
                    ),
                mode = ConnectionSetupMode.Edit,
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertTrue(state.usesQrLayout)
            assertFalse(state.requestPasswordFocus)
            assertEquals(SavedAddressRecovery.Unauthorized, state.addressRecovery)
            assertEquals(
                "This server rejected the saved sign-in. Pair again. A new password logs every device out.",
                state.pairAgainMessage?.english(),
            )
            assertEquals(null, state.snackbar)
        }

    @Test
    fun hostIsBlank_detectsSchemeOnly() {
        assertTrue(ConnectionSetupViewModel.hostIsBlank(""))
        assertTrue(ConnectionSetupViewModel.hostIsBlank("http://"))
        assertTrue(ConnectionSetupViewModel.hostIsBlank("https://"))
        assertFalse(ConnectionSetupViewModel.hostIsBlank("http://10.0.0.1:4096/"))
    }

    @Test
    fun applyPairingQR_usesQrLayoutWithoutPasswordField() {
        val viewModel = viewModel(probe = neverProbe())
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        viewModel.applyPairingQR(
            """{"urls":["http://192.168.1.3:4096"],"username":"opencode","password":"secret"}""",
        )
        val state = viewModel.uiState.value
        assertEquals("http://192.168.1.3:4096/", state.baseUrl)
        assertEquals("opencode", state.username)
        assertEquals("secret", state.password)
        assertTrue(state.usesQrLayout)
        assertEquals(listOf("http://192.168.1.3:4096/"), state.serverUrls)
        assertEquals(listOf("Saved"), qrAddressRows(state).map { it.badge.english() })
        assertEquals("Local network", qrAddressRows(state).single().title.english())
        assertEquals(
            "Saved addresses are tried until one answers. Tailscale is preferred when it answers.",
            qrAddressHint(state.serverUrls).english(),
        )
        assertEquals(null, state.snackbar)
    }

    @Test
    fun applyPairingQR_fillsTailscaleHostWhenPresent() {
        val viewModel = viewModel(probe = neverProbe())
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        viewModel.applyPairingQR(
            """{"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}""",
        )
        assertEquals("http://100.64.0.4:4096/", viewModel.uiState.value.baseUrl)
    }

    @Test
    fun submit_untrustedHttpHost_warnsBeforeAnythingIsSent() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://203.0.113.5:4096/")
            viewModel.onPasswordChanged("secret")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertEquals(listOf("203.0.113.5:4096"), viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(viewModel.uiState.value.cleartextWarningMessage.english().startsWith("203.0.113.5:4096 uses plain http"))
            assertTrue(probed.isEmpty())
            assertTrue(store.saved.isEmpty())
            assertEquals(ConnectionSetupState.Idle, viewModel.uiState.value.state)

            viewModel.confirmCleartextWarning()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.cleartextWarningHosts)
            assertEquals(listOf("http://203.0.113.5:4096/"), probed)
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)

            // Acknowledged for this screen: the sign-in step does not ask again.
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertEquals("http://203.0.113.5:4096/", store.saved.last().baseUrl)
            assertEquals("secret", store.saved.last().password)
        }

    @Test
    fun submit_untrustedHttpHost_cancelSendsNothing() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://devbox.example.com:4096/")
            viewModel.onPasswordChanged("secret")
            viewModel.submit {}
            advanceUntilIdle()
            assertEquals(listOf("devbox.example.com:4096"), viewModel.uiState.value.cleartextWarningHosts)
            viewModel.dismissCleartextWarning()
            viewModel.confirmCleartextWarning()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(probed.isEmpty())
            assertTrue(store.saved.isEmpty())
        }

    @Test
    fun submit_trustedOrEncryptedHost_connectsWithoutWarning() =
        runTest(dispatcher) {
            listOf(
                "http://192.168.1.3:4096/",
                "http://100.64.0.4:4096/",
                "http://mybox.tail1234.ts.net:4096/",
                "https://devbox.example.com/",
            ).forEach { url ->
                val probed = mutableListOf<String>()
                val viewModel =
                    viewModel(
                        probe =
                            ConnectionProbing { connection ->
                                probed += connection.baseUrl
                                ServerProtocol.V2
                            },
                    )
                viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
                viewModel.onBaseUrlChanged(url)
                var saved = false
                viewModel.submit { saved = true }
                advanceUntilIdle()
                assertTrue(url, viewModel.uiState.value.showsAddDetails)
                assertFalse(url, saved)
                assertNull(url, viewModel.uiState.value.cleartextWarningHosts)
                assertEquals(url, listOf(url), probed)
            }
        }

    @Test
    fun submit_pairingCode_untrustedHttpHost_waitsBeforeRedeeming() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "typed-token")
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V2
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onBaseUrlChanged("http://203.0.113.5:4096/")
            viewModel.onPairingCodeChanged("once-code")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertEquals(listOf("203.0.113.5:4096"), viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(redeem.calls.isEmpty())
            assertTrue(probed.isEmpty())

            viewModel.confirmCleartextWarning()
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            assertTrue(redeem.calls.isEmpty())

            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertEquals(1, redeem.calls.size)
            assertEquals("typed-token", store.saved.last().password)
        }

    @Test
    fun submit_pastedConnectLink_untrustedHttpHost_probesNothingAndCancelKeepsTheLink() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "pasted-token")
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V2
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            val link = "http://203.0.113.5:4096/auth/connect/XJdLmg9llko9nmn3jN2XLw"
            viewModel.onBaseUrlChanged(link)
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertEquals(listOf("203.0.113.5:4096"), viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(probed.isEmpty())
            assertTrue(redeem.calls.isEmpty())

            viewModel.dismissCleartextWarning()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.cleartextWarningHosts)
            assertEquals(link, viewModel.uiState.value.baseUrl)
            assertFalse(viewModel.uiState.value.usesQrLayout)
            assertTrue(probed.isEmpty())

            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertEquals(listOf("203.0.113.5:4096"), viewModel.uiState.value.cleartextWarningHosts)
            viewModel.confirmCleartextWarning()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertEquals(listOf("http://203.0.113.5:4096/" to "XJdLmg9llko9nmn3jN2XLw"), redeem.calls)
            assertEquals("pasted-token", store.saved.last().password)
        }

    @Test
    fun configure_forgetsCleartextAcknowledgments() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel = viewModel(store = store, probe = ConnectionProbing { ServerProtocol.V2 })
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://203.0.113.5:4096/")
            viewModel.onPasswordChanged("secret")
            viewModel.submit {}
            advanceUntilIdle()
            viewModel.confirmCleartextWarning()
            advanceUntilIdle()
            assertEquals(1, store.saved.size)

            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://203.0.113.5:4096/")
            viewModel.onPasswordChanged("secret")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertEquals(listOf("203.0.113.5:4096"), viewModel.uiState.value.cleartextWarningHosts)
            assertEquals(1, store.saved.size)
        }

    @Test
    fun applyPairingQR_untrustedHttpAddress_warnsBeforeRedeeming() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "paired-token")
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V2
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR("""{"code":"abc_DEF-123","urls":["http://203.0.113.5:49374","http://100.64.0.3:49374"]}""")
            advanceUntilIdle()
            assertEquals(listOf("203.0.113.5:49374"), viewModel.uiState.value.cleartextWarningHosts)
            assertTrue(redeem.calls.isEmpty())
            assertTrue(probed.isEmpty())
            assertFalse(viewModel.uiState.value.qrPairingReady)

            viewModel.confirmCleartextWarning()
            advanceUntilIdle()
            assertEquals(1, redeem.calls.size)
            assertTrue(viewModel.uiState.value.qrPairingReady)
        }

    @Test
    fun applyPairingQR_untrustedHttpAddress_cancelReturnsToTheHostForm() =
        runTest(dispatcher) {
            val redeem = RecordingPairingCodeRedeeming(token = "paired-token")
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            ServerProtocol.V2
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR("""{"code":"abc_DEF-123","urls":["http://203.0.113.5:49374"]}""")
            advanceUntilIdle()
            assertEquals(ConnectionSetupEntry.Instructions, viewModel.uiState.value.entry)

            viewModel.dismissCleartextWarning()
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertNull(state.cleartextWarningHosts)
            assertFalse(state.usesQrLayout)
            assertFalse(state.qrScanPending)
            assertEquals(ConnectionSetupEntry.Manual, state.entry)
            assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
            assertNull(state.snackbar)
            assertTrue(probed.isEmpty())
            assertTrue(redeem.calls.isEmpty())
        }

    @Test
    fun submit_whenTheSecureStoreRefusesThePassword_showsTheErrorAndDoesNotSave() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore().apply { failWithSecureStoreError = true }
            val viewModel = viewModel(store = store, probe = ConnectionProbing { ServerProtocol.V2 })
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://192.168.0.5:4096/")
            viewModel.onPasswordChanged("secret")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertTrue(store.saved.isEmpty())
            assertEquals(ConnectionSetupState.Idle, viewModel.uiState.value.state)
            assertEquals(SecureCredentialStoreException.USER_MESSAGE, viewModel.uiState.value.snackbar?.text?.english())
        }

    @Test
    fun submit_pairingQr_sendsThePasswordOnlyToTheChosenHost() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val probed = mutableListOf<Pair<String, String?>>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl to connection.password
                            if (connection.password.isNullOrEmpty()) {
                                throw ServerProbeError.Http(401, "Unauthorized")
                            }
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}""",
            )
            advanceUntilIdle()
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(saved)
            val withPassword = probed.filter { !it.second.isNullOrEmpty() }.map { it.first }.toSet()
            assertEquals(setOf("http://100.64.0.4:4096/"), withPassword)
            val withoutPassword = probed.filter { it.second.isNullOrEmpty() }.map { it.first }.toSet()
            assertEquals(setOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/"), withoutPassword)
            assertEquals("http://100.64.0.4:4096/", store.saved.last().baseUrl)
        }

    @Test
    fun submit_pairingQr_bothReachable_savesTailscale() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}""",
            )
            advanceUntilIdle()
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(saved)
            assertEquals(
                setOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/"),
                probed.toSet(),
            )
            assertEquals("http://100.64.0.4:4096/", store.saved.last().baseUrl)
            assertEquals(
                listOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/"),
                store.saved.last().serverUrls,
            )
            assertEquals("secret", store.saved.last().password)
            assertTrue(viewModel.uiState.value.usesQrLayout)
            assertEquals("http://100.64.0.4:4096/", viewModel.uiState.value.baseUrl)
            val rows = qrAddressRows(viewModel.uiState.value)
            assertEquals("Using now", rows.first { it.title.english() == "Tailscale" }.badge.english())
            assertEquals("Saved", rows.first { it.title.english() == "Local network" }.badge.english())
            assertFalse(rows.any { it.dimmed })
        }

    @Test
    fun submit_pairingQr_tailscaleDown_savesLan() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            if (connection.baseUrl.contains("100.64.0.4")) {
                                throw ServerProbeError.Transport(IllegalStateException("tailscale down"))
                            }
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}""",
            )
            advanceUntilIdle()
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(saved)
            assertEquals("http://192.168.1.3:4096/", store.saved.last().baseUrl)
            assertEquals(
                listOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/"),
                store.saved.last().serverUrls,
            )
            assertEquals("http://192.168.1.3:4096/", viewModel.uiState.value.baseUrl)
            val rows = qrAddressRows(viewModel.uiState.value)
            assertEquals("Using now", rows.first { it.title.english() == "Local network" }.badge.english())
            val tailscale = rows.first { it.title.english() == "Tailscale" }
            assertEquals("Saved", tailscale.badge.english())
            assertTrue(tailscale.dimmed)
            assertTrue(tailscale.subtitle.english().endsWith("· not reachable"))
        }

    @Test
    fun submit_pairingQr_authFailure_doesNotSave() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Http(401, "Unauthorized")
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"wrong"}""",
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertFalse(state.usesQrLayout)
            assertTrue(state.serverUrls.isEmpty())
            assertEquals("http://100.64.0.4:4096/", state.baseUrl)
            assertEquals("wrong", state.password)
            assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
            assertTrue(state.showsPrimaryAction)
            assertTrue(state.primaryEnabled)
            assertEquals("Continue", state.primaryActionLabel.english())
            assertEquals(qrScanFailureMessage, state.snackbar?.text?.english())
            assertEquals(OpenCodeSnackbarVariant.Error, state.snackbar?.variant)
            assertTrue(state.showsManualForm)
            assertTrue(store.saved.isEmpty())
        }

    @Test
    fun onBaseUrlChanged_whileServerUrlsSet_clearsServerUrls() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V1
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}""",
            )
            viewModel.onNameChanged("Studio")
            assertTrue(viewModel.uiState.value.usesQrLayout)
            assertEquals("Studio", viewModel.uiState.value.name)
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            assertFalse(viewModel.uiState.value.usesQrLayout)
            assertTrue(viewModel.uiState.value.serverUrls.isEmpty())
            // The scanned sign-in belonged to the scanned addresses; it is not sent to the typed one.
            assertEquals("", viewModel.uiState.value.password)
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            // The address step found a server that wants a sign-in; this is the sign-in step.
            viewModel.onPasswordChanged("typed")
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertEquals(listOf("http://10.0.0.1:4096/", "http://10.0.0.1:4096/"), probed)
            assertEquals("http://10.0.0.1:4096/", store.saved.last().baseUrl)
            assertTrue(store.saved.last().serverUrls.isEmpty())
            assertEquals("typed", store.saved.last().password)
        }

    @Test
    fun applyPairingQR_codeJson_pairsAndOffersSave() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "paired-token")
            val viewModel =
                viewModel(
                    store = store,
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}""",
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertEquals("http://100.64.0.3:49374/", state.baseUrl)
            assertEquals("opencode", state.username)
            assertEquals("paired-token", state.password)
            assertTrue(state.qrPairingReady)
            assertEquals("Save", state.primaryActionLabel.english())
            assertTrue(state.showsPrimaryAction)
            assertTrue(store.saved.isEmpty())
            assertEquals(null, state.snackbar)
            assertEquals("Using now", qrAddressRows(state).first { it.title.english() == "Tailscale" }.badge.english())
        }

    @Test
    fun submit_pairingCode_bothUnauthorized_redeemsTailscaleOnce() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "pairing-token")
            val viewModel =
                viewModel(
                    store = store,
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}""",
            )
            advanceUntilIdle()
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(saved)
            assertEquals(listOf("http://100.64.0.3:49374/" to "abc_DEF-123"), redeem.calls)
            assertEquals("pairing-token", store.saved.last().password)
            assertEquals("http://100.64.0.3:49374/", store.saved.last().baseUrl)
            assertEquals(
                listOf("http://192.168.1.2:49374/", "http://100.64.0.3:49374/"),
                store.saved.last().serverUrls,
            )
            assertTrue(viewModel.uiState.value.usesQrLayout)
            val rows = qrAddressRows(viewModel.uiState.value)
            assertEquals("Using now", rows.first { it.title.english() == "Tailscale" }.badge.english())
            assertEquals("Saved", rows.first { it.title.english() == "Local network" }.badge.english())
        }

    @Test
    fun submit_pairingCode_tailscaleDown_redeemsLan() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "lan-token")
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            if (!connection.password.isNullOrEmpty()) return@ConnectionProbing ServerProtocol.V2
                            if (connection.baseUrl.contains("100.64.0.3")) {
                                throw ServerProbeError.Transport(IllegalStateException("tailscale down"))
                            }
                            throw ServerProbeError.Http(401, "Unauthorized")
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}""",
            )
            advanceUntilIdle()
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(saved)
            assertEquals(listOf("http://192.168.1.2:49374/" to "abc_DEF-123"), redeem.calls)
            assertEquals("lan-token", store.saved.last().password)
            assertEquals("http://192.168.1.2:49374/", store.saved.last().baseUrl)
            assertEquals(
                listOf("http://192.168.1.2:49374/", "http://100.64.0.3:49374/"),
                store.saved.last().serverUrls,
            )
        }

    @Test
    fun submit_pairingCode_allUnreachable_doesNotRedeem() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Transport(IllegalStateException("down"))
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}""",
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertTrue(redeem.calls.isEmpty())
            assertTrue(store.saved.isEmpty())
            assertFalse(state.usesQrLayout)
            assertEquals("http://100.64.0.3:49374/", state.baseUrl)
            assertEquals("", state.password)
            assertEquals("", state.pairingCode)
            assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
            assertTrue(state.showsPrimaryAction)
            assertTrue(state.primaryEnabled)
            assertEquals(qrScanFailureMessage, state.snackbar?.text?.english())
            assertEquals(OpenCodeSnackbarVariant.Error, state.snackbar?.variant)
        }

    @Test
    fun submit_pairingCode_redeemExpired_showsUsedLinkMessage() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem =
                RecordingPairingCodeRedeeming(
                    failure = PairingCodeRedeemException.Expired(),
                )
            val viewModel =
                viewModel(
                    store = store,
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}""",
            )
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertEquals(1, redeem.calls.size)
            assertTrue(store.saved.isEmpty())
            assertFalse(state.usesQrLayout)
            assertEquals("http://100.64.0.3:49374/", state.baseUrl)
            assertEquals("", state.password)
            assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
            assertTrue(state.showsPrimaryAction)
            assertEquals(qrScanFailureMessage, state.snackbar?.text?.english())
            assertEquals(OpenCodeSnackbarVariant.Error, state.snackbar?.variant)
        }

    @Test
    fun submit_pastedConnectLink_redeemsAndSavesToken() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "pasted-token")
            val viewModel =
                viewModel(
                    store = store,
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://192.168.1.83:4096/auth/connect/XJdLmg9llko9nmn3jN2XLw")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertEquals(
                listOf("http://192.168.1.83:4096/" to "XJdLmg9llko9nmn3jN2XLw"),
                redeem.calls,
            )
            assertEquals("pasted-token", store.saved.last().password)
            assertEquals("http://192.168.1.83:4096/", store.saved.last().baseUrl)
            assertEquals(listOf("http://192.168.1.83:4096/"), store.saved.last().serverUrls)
            assertTrue(viewModel.uiState.value.usesQrLayout)
        }

    @Test
    fun submit_pastedConnectLink_transportFailure_restoresConnect() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Transport(IllegalStateException("down"))
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://192.168.1.83:4096/auth/connect/XJdLmg9llko9nmn3jN2XLw")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertTrue(redeem.calls.isEmpty())
            assertTrue(store.saved.isEmpty())
            val state = viewModel.uiState.value
            assertFalse(state.usesQrLayout)
            assertTrue(state.serverUrls.isEmpty())
            assertTrue(state.showsPrimaryAction)
            assertTrue(state.primaryEnabled)
            assertEquals("Continue", state.primaryActionLabel.english())
            assertEquals("http://192.168.1.83:4096/", state.baseUrl)
            assertEquals("opencode", state.username)
            assertEquals("Unable to reach the server", state.hostError?.english())
            assertNull(state.snackbar)

            viewModel.consumeSnackbar()
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertTrue(store.saved.isEmpty())
            assertTrue(viewModel.uiState.value.showsPrimaryAction)
            assertEquals("Continue", viewModel.uiState.value.primaryActionLabel.english())
            assertEquals("Unable to reach the server", viewModel.uiState.value.hostError?.english())
        }

    @Test
    fun submit_pairingCode_typedPassword_savesReplacementWithoutSecondRedeem() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming()
            val viewModel =
                viewModel(
                    store = store,
                    probe = ConnectionProbing { ServerProtocol.V2 },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.applyPairingQR(
                """{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}""",
            )
            advanceUntilIdle()
            viewModel.onPasswordChanged("user-secret")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(saved)
            assertEquals(1, redeem.calls.size)
            assertEquals("user-secret", store.saved.last().password)
        }

    @Test
    fun applyPairingQR_invalid_showsSnackbar() {
        val viewModel = viewModel(probe = neverProbe())
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        viewModel.applyPairingQR("nope")
        assertEquals(
            "This isn't an OpenCode 2 pairing QR",
            viewModel.uiState.value.snackbar
                ?.text?.english(),
        )
        assertEquals("", viewModel.uiState.value.baseUrl)
    }

    @Test
    fun pairingQRCameraDenied_showsSnackbar() {
        val viewModel = viewModel(probe = neverProbe())
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        viewModel.pairingQRCameraDenied()
        assertEquals(
            "Allow camera access to scan the pairing QR",
            viewModel.uiState.value.snackbar
                ?.text?.english(),
        )
    }

    @Test
    fun pairingQRCameraUnavailable_showsSnackbar() {
        val viewModel = viewModel(probe = neverProbe())
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        viewModel.pairingQRCameraUnavailable()
        assertEquals(
            "Camera isn't available on this device",
            viewModel.uiState.value.snackbar
                ?.text?.english(),
        )
    }

    @Test
    fun submit_passwordSegment_emptyPassword_probesAndSavesWithoutRedeem() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming()
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            ServerProtocol.V1
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.onUsernameChanged("")
            viewModel.onPasswordChanged("")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.Password)
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertTrue(redeem.calls.isEmpty())
            assertEquals(listOf("http://10.0.0.1:4096/"), probed)
            assertEquals("opencode", store.saved.last().username)
            assertEquals("", store.saved.last().password)
            assertTrue(store.saved.last().serverUrls.isEmpty())
        }

    @Test
    fun submit_pairingCodeSegment_redeemsOnceAndSavesToken() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "typed-token")
            val viewModel =
                viewModel(
                    store = store,
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onPairingCodeChanged("once-code")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            // The address step found a server that wants a sign-in; this is the sign-in step.
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertEquals(listOf("http://10.0.0.8:4096/" to "once-code"), redeem.calls)
            assertEquals("typed-token", store.saved.last().password)
            assertEquals("http://10.0.0.8:4096/", store.saved.last().baseUrl)
            assertTrue(store.saved.last().serverUrls.isEmpty())
        }

    @Test
    fun submit_pairingCodeSegment_customUsername_savesAndProbesAsOpencode() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming(token = "typed-token")
            val probed = mutableListOf<Pair<String, String?>>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.username to connection.password
                            if (connection.password.isNullOrEmpty()) {
                                throw ServerProbeError.Http(401, "Unauthorized")
                            }
                            ServerProtocol.V2
                        },
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onUsernameChanged("alice")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
            viewModel.onPairingCodeChanged("once-code")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            // The address step found a server that wants a sign-in; this is the sign-in step.
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertEquals(listOf("http://10.0.0.8:4096/" to "once-code"), redeem.calls)
            assertEquals("opencode", store.saved.last().username)
            val authenticated = probed.filter { !it.second.isNullOrEmpty() }
            assertEquals(1, authenticated.size)
            assertTrue(authenticated.all { it.first == "opencode" })
        }

    @Test
    fun submit_pairingCodeSegment_blankCode_showsSnackbarWithoutRedeem() =
        runTest(dispatcher) {
            val redeem = RecordingPairingCodeRedeeming()
            val viewModel =
                viewModel(
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onPairingCodeChanged("   ")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            // The address step found a server that wants a sign-in; this is the sign-in step.
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertTrue(redeem.calls.isEmpty())
            assertEquals(
                "Enter a pairing code",
                viewModel.uiState.value.snackbar?.text?.english(),
            )
        }

    @Test
    fun submit_pairingCodeSegment_blankHost_showsEnterHost() =
        runTest(dispatcher) {
            val redeem = RecordingPairingCodeRedeeming()
            val viewModel =
                viewModel(
                    probe = neverProbe(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onPairingCodeChanged("once-code")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertFalse(saved)
            assertTrue(redeem.calls.isEmpty())
            assertEquals("Enter a host", viewModel.uiState.value.hostError?.english())
        }

    @Test
    fun submit_passwordSegment_afterPairingCode_doesNotRedeem() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val redeem = RecordingPairingCodeRedeeming()
            val viewModel =
                viewModel(
                    store = store,
                    probe = unauthorizedUntilPassword(),
                    redeem = redeem,
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
            viewModel.onPasswordChanged("secret")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onPairingCodeChanged("leftover-code")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.Password)
            assertEquals("secret", viewModel.uiState.value.password)
            assertEquals("leftover-code", viewModel.uiState.value.pairingCode)
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            // The address step found a server that wants a sign-in; this is the sign-in step.
            viewModel.submit { saved = true }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertFalse(saved)
            assertTrue(redeem.calls.isEmpty())
            assertEquals("secret", store.saved.last().password)
            // The unused code does not outlive the saved server.
            assertEquals("", viewModel.uiState.value.pairingCode)
        }

    // Add server steps and Edit server tabs (#1350)

    @Test
    fun add_noPasswordServer_savesFromTheAddressStep_thenAsksForNameAndIcon() =
        runTest(dispatcher) {
            listOf(ServerProtocol.V1, ServerProtocol.V2).forEach { protocol ->
                val store = RecordingConnectionProfileStore()
                val viewModel = viewModel(store = store, probe = ConnectionProbing { protocol })
                viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
                viewModel.showHostPasswordForm()
                assertEquals("Address", viewModel.uiState.value.stepSubtitle?.english())
                assertEquals("Continue", viewModel.uiState.value.primaryActionLabel.english())
                viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
                var closed = 0
                viewModel.submit { closed += 1 }
                advanceUntilIdle()

                val state = viewModel.uiState.value
                assertEquals(0, closed)
                assertEquals(ConnectionAddStep.Details, state.addStep)
                assertEquals("Name and icon", state.stepSubtitle?.english())
                assertEquals("Done", state.primaryActionLabel.english())
                assertEquals("10.0.0.1:4096 · API ${protocol.wireValue}", state.connectedDetail.english())
                assertEquals(1, store.saved.size)
                assertEquals(protocol, store.saved.last().serverProtocol)
                assertEquals("", store.saved.last().password)
                assertEquals("", store.saved.last().name)

                // Done with a name saves it without another probe, then closes.
                viewModel.onNameChanged("Studio")
                viewModel.submit { closed += 1 }
                advanceUntilIdle()
                assertEquals(1, closed)
                assertEquals(2, store.saved.size)
                assertEquals("Studio", store.saved.last().name)
                assertEquals(protocol, store.saved.last().serverProtocol)
            }
        }

    @Test
    fun add_nameStep_doneWithoutAName_closesWithoutSavingAgain() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val probed = mutableListOf<String>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            probed += connection.baseUrl
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            var closed = false
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertTrue(closed)
            assertEquals(1, store.saved.size)
            assertEquals(1, probed.size)
            // Backing out instead leaves the same thing behind: a server named after its host.
            assertEquals("10.0.0.1:4096", store.saved.last().displayName)
        }

    @Test
    fun add_addressStep_probesWithoutThePassword() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val passwords = mutableListOf<String?>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            passwords += connection.password
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            // Left over from an earlier sign-in step; the address step does not show it.
            viewModel.onPasswordChanged("secret")
            viewModel.submit { }
            advanceUntilIdle()
            assertTrue(passwords.all { it.isNullOrEmpty() })
            assertEquals("", store.saved.last().password)
        }

    @Test
    fun add_signInRequired_opensTheSignInStepInsteadOfAnError() =
        runTest(dispatcher) {
            listOf(401 to ServerProtocol.V1, 403 to ServerProtocol.V2).forEach { (status, protocol) ->
                val store = RecordingConnectionProfileStore()
                val viewModel =
                    viewModel(
                        store = store,
                        probe =
                            ConnectionProbing { connection ->
                                if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(status, "denied")
                                protocol
                            },
                    )
                viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
                viewModel.showHostPasswordForm()
                viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
                var closed = false
                viewModel.submit { closed = true }
                advanceUntilIdle()

                val state = viewModel.uiState.value
                assertEquals(ConnectionAddStep.SignIn, state.addStep)
                assertEquals("Sign-in", state.stepSubtitle?.english())
                assertEquals("Connect", state.primaryActionLabel.english())
                assertEquals("10.0.0.1:4096 needs a sign-in.", state.signInNotice.english())
                assertNull(state.snackbar)
                assertNull(state.hostError)
                assertNull(state.passwordError)
                assertEquals(ConnectionCredentialSegment.Password, state.credentialSegment)
                assertTrue(store.saved.isEmpty())

                viewModel.onPasswordChanged("secret")
                viewModel.submit { closed = true }
                advanceUntilIdle()
                assertFalse(closed)
                assertTrue(viewModel.uiState.value.showsAddDetails)
                assertEquals("secret", store.saved.last().password)
                assertEquals(protocol, store.saved.last().serverProtocol)
                assertEquals("10.0.0.1:4096 · API ${protocol.wireValue}", viewModel.uiState.value.connectedDetail.english())
            }
        }

    @Test
    fun add_enterAPairingCode_keepsItsSegmentForTheSignInStep() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showPairingCodeForm()
            assertEquals(ConnectionAddStep.Address, viewModel.uiState.value.addStep)
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            assertEquals(ConnectionCredentialSegment.PairingCode, viewModel.uiState.value.credentialSegment)
        }

    @Test
    fun add_rejectedSignIn_errorClearsWhenThePasswordChanges() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = ConnectionProbing { throw ServerProbeError.Http(401, "Unauthorized") })
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            viewModel.onPasswordChanged("wrong")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals("Authentication failed", viewModel.uiState.value.passwordError?.english())
            viewModel.onPasswordChanged("wrong2")
            assertNull(viewModel.uiState.value.passwordError)
        }

    @Test
    fun add_unreachableOnTheSignInStep_goesBackToTheAddressWithItsError() =
        runTest(dispatcher) {
            var down = false
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            if (down) throw ServerProbeError.Transport(IllegalStateException("down"))
                            throw ServerProbeError.Http(401, "Unauthorized")
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            down = true
            viewModel.onPasswordChanged("secret")
            viewModel.submit { }
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertEquals(ConnectionAddStep.Address, state.addStep)
            assertEquals("Unable to reach the server", state.hostError?.english())
            assertNull(state.snackbar)
            viewModel.onBaseUrlChanged("http://10.0.0.2:4096/")
            assertNull(viewModel.uiState.value.hostError)
        }

    @Test
    fun add_unreachableThenANewAddress_signsInAndConnects() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            if (connection.baseUrl.contains("10.0.0.1")) {
                                throw ServerProbeError.Transport(IllegalStateException("down"))
                            }
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.Address, viewModel.uiState.value.addStep)
            assertEquals("Unable to reach the server", viewModel.uiState.value.hostError?.english())

            // Editing the address clears the old answer.
            viewModel.onBaseUrlChanged("http://10.0.0.2:4096/")
            assertNull(viewModel.uiState.value.hostError)
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            assertNull(viewModel.uiState.value.hostError)

            viewModel.onPasswordChanged("secret")
            viewModel.submit { }
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertTrue(state.showsAddDetails)
            assertNull(state.hostError)
            assertNull(state.passwordError)
            assertEquals("http://10.0.0.2:4096/", store.saved.single().baseUrl)
        }

    @Test
    fun add_newCheckClearsTheEarlierAddressError() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            var attempts = 0
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            attempts += 1
                            if (attempts > 1) gate.await()
                            throw ServerProbeError.Transport(IllegalStateException("down"))
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals("Unable to reach the server", viewModel.uiState.value.hostError?.english())

            // Same address again: the error goes as soon as the new check starts.
            val before = attempts
            viewModel.submit { }
            runCurrent()
            assertTrue(attempts > before)
            assertTrue(viewModel.uiState.value.isBusy)
            assertNull(viewModel.uiState.value.hostError)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals("Unable to reach the server", viewModel.uiState.value.hostError?.english())
        }

    @Test
    fun add_lateAnswerForTheOldAddress_doesNotOverwriteTheNewOne() =
        runTest(dispatcher) {
            val oldAddress = CompletableDeferred<Unit>()
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing { connection ->
                            if (connection.baseUrl.contains("10.0.0.1")) {
                                oldAddress.await()
                                throw ServerProbeError.Transport(IllegalStateException("down"))
                            }
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            runCurrent()
            assertTrue(viewModel.uiState.value.isBusy)

            // A new address drops the check in flight.
            viewModel.onBaseUrlChanged("http://10.0.0.2:4096/")
            assertFalse(viewModel.uiState.value.isBusy)
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)

            // The old address answers late, as unreachable.
            oldAddress.complete(Unit)
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            assertNull(viewModel.uiState.value.hostError)
            assertFalse(viewModel.uiState.value.isBusy)

            viewModel.onPasswordChanged("secret")
            viewModel.submit { }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertNull(viewModel.uiState.value.hostError)
        }

    /**
     * The Screen Model outlives the screen: Back closes it during a check, and opening another
     * server configures the same instance while the old answer is still on its way.
     */
    private suspend fun TestScope.reopenDuringPairing(
        gateFinalProbe: Boolean,
        failure: Exception? = null,
        scanned: Boolean = false,
    ) {
        val gate = CompletableDeferred<Unit>()
        var waiting = false
        val waitForGate: suspend () -> Unit = {
            waiting = true
            gate.await()
            failure?.let { throw it }
        }
        val store = RecordingConnectionProfileStore()
        val viewModel =
            viewModel(
                store = store,
                probe =
                    ConnectionProbing { connection ->
                        if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                        if (gateFinalProbe) waitForGate()
                        ServerProtocol.V2
                    },
                redeem =
                    PairingCodeRedeeming { _, _ ->
                        if (!gateFinalProbe) waitForGate()
                        "old-token"
                    },
            )
        var closed = false
        viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
        if (scanned) {
            viewModel.applyPairingQR("""{"code":"once-code","urls":["http://10.0.0.8:4096"]}""")
        } else {
            viewModel.showPairingCodeForm()
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
            viewModel.submit { closed = true }
            advanceUntilIdle()
            viewModel.onPairingCodeChanged("once-code")
            viewModel.submit { closed = true }
        }
        advanceUntilIdle()
        assertTrue(waiting)
        assertTrue(viewModel.uiState.value.isBusy)

        assertFalse(viewModel.navigateBack())
        viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
        advanceUntilIdle()
        viewModel.onNameChanged("Half typed")
        val reopened = viewModel.uiState.value

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(reopened, viewModel.uiState.value)
        assertTrue(store.saved.isEmpty())
        assertFalse(closed)
    }

    @Test
    fun pairingCode_reopenedDuringRedeem_dropsTheToken() = runTest(dispatcher) { reopenDuringPairing(gateFinalProbe = false) }

    @Test
    fun pairingCode_reopenedDuringRedeem_dropsTheFailure() =
        runTest(dispatcher) {
            reopenDuringPairing(gateFinalProbe = false, failure = PairingCodeRedeemException.Expired())
        }

    @Test
    fun pairingCode_reopenedDuringFinalProbe_savesNothing() = runTest(dispatcher) { reopenDuringPairing(gateFinalProbe = true) }

    @Test
    fun pairingCode_reopenedDuringFinalProbe_dropsTheFailure() =
        runTest(dispatcher) {
            reopenDuringPairing(gateFinalProbe = true, failure = ServerProbeError.Http(401, "Unauthorized"))
        }

    @Test
    fun pairingQR_reopenedDuringRedeem_dropsTheFailure() =
        runTest(dispatcher) {
            reopenDuringPairing(gateFinalProbe = false, failure = PairingCodeRedeemException.Expired(), scanned = true)
        }

    @Test
    fun pairingQR_reopenedDuringFinalProbe_doesNotOfferSave() =
        runTest(dispatcher) { reopenDuringPairing(gateFinalProbe = true, scanned = true) }

    @Test
    fun pairingCode_supersededDuringFinalProbe_leavesTheNewerCheckRunning() =
        runTest(dispatcher) {
            val old = CompletableDeferred<Unit>()
            val newer = CompletableDeferred<Unit>()
            val store = RecordingConnectionProfileStore()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            if (connection.password.isNullOrEmpty()) throw ServerProbeError.Http(401, "Unauthorized")
                            if (connection.baseUrl.contains("10.0.0.8")) old.await() else newer.await()
                            ServerProtocol.V2
                        },
                    redeem = PairingCodeRedeeming { _, _ -> "old-token" },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showPairingCodeForm()
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            viewModel.onPairingCodeChanged("once-code")
            viewModel.submit { }
            advanceUntilIdle()

            viewModel.onBaseUrlChanged("http://10.0.0.2:4096/")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.Password)
            viewModel.onPasswordChanged("secret")
            viewModel.submit { }
            advanceUntilIdle()
            old.complete(Unit)
            advanceUntilIdle()
            assertEquals(ConnectionSetupState.Connecting, viewModel.uiState.value.state)
            assertTrue(store.saved.isEmpty())

            newer.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isBusy)
            assertEquals("http://10.0.0.2:4096/", store.saved.single().baseUrl)
            assertEquals("secret", store.saved.single().password)
        }

    @Test
    fun add_addressStep_readsCheckingWhileTheProbeRuns() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            gate.await()
                            ServerProtocol.V2
                        },
                )
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            runCurrent()
            assertEquals("Checking…", viewModel.uiState.value.primaryActionLabel.english())
            assertFalse(viewModel.uiState.value.primaryEnabled)
            gate.complete(Unit)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
        }

    private enum class CheckStage { Address, Password, Redeem, FinalProbe }

    /** Back during [stage] of a check closes the screen, and the late answer changes nothing. */
    private suspend fun TestScope.leaveDuringCheck(
        stage: CheckStage,
        edit: Boolean,
    ) {
        val gate = CompletableDeferred<Unit>()
        var waiting = false
        val waitForGate: suspend () -> Unit = {
            waiting = true
            gate.await()
        }
        val store = RecordingConnectionProfileStore()
        val viewModel =
            viewModel(
                store = store,
                probe =
                    ConnectionProbing { connection ->
                        if (connection.password.isNullOrEmpty()) {
                            if (stage != CheckStage.Address) throw ServerProbeError.Http(401, "Unauthorized")
                            waitForGate()
                        } else if (stage != CheckStage.Redeem) {
                            waitForGate()
                        }
                        ServerProtocol.V2
                    },
                redeem =
                    PairingCodeRedeeming { _, _ ->
                        if (stage == CheckStage.Redeem) waitForGate()
                        "late-token"
                    },
            )
        var closed = false
        if (edit) {
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
        } else {
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.8:4096/")
        }
        if (!edit && stage != CheckStage.Address) {
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
        }
        when (stage) {
            CheckStage.Address -> Unit
            CheckStage.Password -> viewModel.onPasswordChanged("typed-password")
            CheckStage.Redeem, CheckStage.FinalProbe -> {
                viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
                viewModel.onPairingCodeChanged("once-code")
            }
        }
        viewModel.submit { closed = true }
        advanceUntilIdle()
        assertTrue("$stage edit=$edit", waiting && viewModel.uiState.value.isBusy)

        assertTrue(viewModel.uiState.value.handlesSystemBack)
        assertFalse(viewModel.navigateBack())
        val left = viewModel.uiState.value
        assertFalse(left.isBusy)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("$stage edit=$edit", left, viewModel.uiState.value)
        assertTrue("$stage edit=$edit", store.saved.isEmpty())
        assertFalse("$stage edit=$edit", closed)
    }

    @Test
    fun add_leftDuringACheck_savesNothingAndClosesNothing() =
        runTest(dispatcher) {
            CheckStage.entries.forEach { stage -> leaveDuringCheck(stage, edit = false) }
        }

    @Test
    fun edit_leftDuringACheck_savesNothingAndClosesNothing() =
        runTest(dispatcher) {
            (CheckStage.entries - CheckStage.Address).forEach { stage -> leaveDuringCheck(stage, edit = true) }
        }

    @Test
    fun edit_leftDuringTheSave_finishesItWithoutTouchingTheNextForm() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val recorded = RecordingConnectionProfileStore()
            val store =
                object : ConnectionProfileStore by recorded {
                    override suspend fun saveProfile(profile: ConnectionProfile) {
                        gate.await()
                        recorded.saveProfile(profile)
                    }
                }
            val viewModel = viewModel(store = store, probe = ConnectionProbing { ServerProtocol.V2 })
            var refreshes = 0
            backgroundScope.launch { viewModel.changedAfterLeaving.collect { refreshes += 1 } }
            runCurrent()
            var closed = false
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
            viewModel.onPasswordChanged("new-password")
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertEquals(ConnectionSetupState.Saving, viewModel.uiState.value.state)

            assertTrue(viewModel.uiState.value.handlesSystemBack)
            assertFalse(viewModel.navigateBack())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            val next = viewModel.uiState.value
            gate.complete(Unit)
            advanceUntilIdle()
            runCurrent()
            assertEquals("new-password", recorded.saved.single().password)
            assertEquals(next, viewModel.uiState.value)
            assertFalse(closed)
            assertEquals(1, refreshes)
        }

    @Test
    fun edit_leftDuringARemoval_doesNotCloseTheNextScreen() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val catalog = CatalogConnectionProfileStore()
            catalog.saveProfile(savedMini)
            val store =
                object : ConnectionProfileStore by catalog {
                    override suspend fun removeProfile(id: String) = gate.await()
                }
            val viewModel = viewModel(store = store, probe = neverProbe())
            var refreshes = 0
            backgroundScope.launch { viewModel.changedAfterLeaving.collect { refreshes += 1 } }
            runCurrent()
            var closed = false
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
            viewModel.removeConnection { closed = true }
            advanceUntilIdle()
            assertFalse(viewModel.navigateBack())
            gate.complete(Unit)
            advanceUntilIdle()
            runCurrent()
            assertFalse(closed)
            assertEquals(1, refreshes)
        }

    @Test
    fun add_waitsPatientlyForTheOneTypedHost() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            // Gives up at once, as on a slow network, unless asked to be patient.
            val impatient =
                object : ConnectionProbing {
                    override suspend fun probe(connection: ServerConnection): ServerProtocol =
                        throw ServerProbeError.Transport(IllegalStateException("timed out"))

                    override fun patient() = unauthorizedUntilPassword()
                }
            val viewModel =
                viewModel(store = store, probe = impatient, redeem = PairingCodeRedeeming { _, _ -> "paired-token" })
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showPairingCodeForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            viewModel.onPairingCodeChanged("once-code")
            viewModel.submit { }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertEquals("paired-token", store.saved.single().password)
        }

    @Test
    fun navigateBack_stepsBackInsideAddServer() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            // Entry screen: the screen closes.
            assertFalse(viewModel.navigateBack())

            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)

            // Sign-in goes back to the address, which keeps the host.
            assertTrue(viewModel.navigateBack())
            assertEquals(ConnectionAddStep.Address, viewModel.uiState.value.addStep)
            assertEquals("http://10.0.0.1:4096/", viewModel.uiState.value.baseUrl)
            assertTrue(viewModel.uiState.value.showsManualForm)

            // The address goes back to the entry screen.
            assertTrue(viewModel.navigateBack())
            assertEquals(ConnectionSetupEntry.Instructions, viewModel.uiState.value.entry)
            assertNull(viewModel.uiState.value.stepSubtitle)
            assertFalse(viewModel.navigateBack())
        }

    @Test
    fun navigateBack_fromTheNameStep_closesAndTheServerStaysSaved() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel = viewModel(store = store, probe = ConnectionProbing { ServerProtocol.V2 })
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showsAddDetails)
            // System back takes the same way out as the top bar's Back: the list reloads, then shows.
            assertTrue(viewModel.uiState.value.handlesSystemBack)
            assertFalse(viewModel.navigateBack())
            val backStack = mutableListOf<NavKey>(SettingsHome, ServersHome, ConnectionSetupHome)
            var savedWhenRefreshed = 0
            backStack.closeConnectionSetup { savedWhenRefreshed = store.saved.size }
            assertEquals(1, savedWhenRefreshed)
            assertEquals(listOf(SettingsHome, ServersHome), backStack)
            // Another screen opened over it stays.
            val covered = mutableListOf<NavKey>(ServersHome, ConnectionSetupHome, ServerHealth("mini-id"))
            covered.closeConnectionSetup { }
            assertEquals(listOf(ServersHome, ServerHealth("mini-id")), covered)
        }

    @Test
    fun edit_opensOnDetails_andANameOnlyEditSavesWithoutAProbe() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel = viewModel(store = store, probe = neverProbe())
            viewModel.configure(initialProfile = savedMini.copy(serverProtocol = ServerProtocol.V1), mode = ConnectionSetupMode.Edit)
            assertEquals(ConnectionEditTab.Details, viewModel.uiState.value.editTab)
            assertNull(viewModel.uiState.value.stepSubtitle)
            assertFalse(viewModel.navigateBack())

            viewModel.onNameChanged("Mini two")
            var closed = false
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertTrue(closed)
            assertEquals("Mini two", store.saved.last().name)
            assertEquals("old-password", store.saved.last().password)
            assertEquals(ServerProtocol.V1, store.saved.last().serverProtocol)
            assertEquals(ConnectionEditTab.Details, viewModel.uiState.value.editTab)
        }

    @Test
    fun edit_nameOnlySave_ignoresAnEmptyPairingCodeOnTheOtherTab() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val viewModel = viewModel(store = store, probe = neverProbe())
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
            viewModel.onEditTabChanged(ConnectionEditTab.Connection)
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.onEditTabChanged(ConnectionEditTab.Details)
            viewModel.onNameChanged("Mini two")
            var closed = false
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertTrue(closed)
            assertEquals("Mini two", store.saved.last().name)
        }

    @Test
    fun edit_failedSave_showsTheConnectionTabWithTheErrorOnItsField() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            var failure: ServerProbeError = ServerProbeError.Transport(IllegalStateException("down"))
            val viewModel = viewModel(store = store, probe = ConnectionProbing { throw failure })
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
            viewModel.onEditTabChanged(ConnectionEditTab.Connection)
            viewModel.onBaseUrlChanged("http://192.168.1.9:4096/")
            viewModel.onEditTabChanged(ConnectionEditTab.Details)
            var closed = false
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertFalse(closed)
            assertEquals(ConnectionEditTab.Connection, viewModel.uiState.value.editTab)
            assertEquals("Unable to reach the server", viewModel.uiState.value.hostError?.english())
            assertNull(viewModel.uiState.value.passwordError)
            assertNull(viewModel.uiState.value.snackbar)

            failure = ServerProbeError.Http(401, "Unauthorized")
            viewModel.onEditTabChanged(ConnectionEditTab.Details)
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertFalse(closed)
            assertEquals(ConnectionEditTab.Connection, viewModel.uiState.value.editTab)
            assertNull(viewModel.uiState.value.hostError)
            assertEquals("Authentication failed", viewModel.uiState.value.passwordError?.english())
            assertTrue(store.saved.isEmpty())
        }

    @Test
    fun edit_changedConnection_probesWithThePassword_beforeSaving() =
        runTest(dispatcher) {
            val store = RecordingConnectionProfileStore()
            val passwords = mutableListOf<String?>()
            val viewModel =
                viewModel(
                    store = store,
                    probe =
                        ConnectionProbing { connection ->
                            passwords += connection.password
                            ServerProtocol.V1
                        },
                )
            viewModel.configure(initialProfile = savedMini.copy(serverProtocol = ServerProtocol.V2), mode = ConnectionSetupMode.Edit)
            viewModel.onPasswordChanged("new-password")
            var closed = false
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertTrue(closed)
            assertEquals(listOf<String?>("new-password"), passwords)
            assertEquals(ServerProtocol.V1, store.saved.last().serverProtocol)
        }

    @Test
    fun add_differentAddress_clearsTheTypedSignIn_andKeepsTheUsername() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionAddStep.SignIn, viewModel.uiState.value.addStep)
            viewModel.onUsernameChanged("admin")
            viewModel.onPasswordChanged("secret")
            viewModel.onPairingCodeChanged("ABCD-1234")
            assertTrue(viewModel.navigateBack())

            viewModel.onBaseUrlChanged("http://10.0.0.2:4096/")
            val state = viewModel.uiState.value
            assertEquals("", state.password)
            assertEquals("", state.pairingCode)
            assertNull(state.passwordError)
            assertEquals("admin", state.username)
        }

    @Test
    fun add_differentScheme_clearsTheTypedSignIn() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = neverProbe())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.onPasswordChanged("secret")
            viewModel.onBaseUrlChanged("https://10.0.0.1:4096/")
            assertEquals("", viewModel.uiState.value.password)
        }

    @Test
    fun add_sameAddress_keepsTheTypedSignIn() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            viewModel.onPasswordChanged("secret")
            viewModel.onPairingCodeChanged("ABCD-1234")
            // Back and forward, and the same address written without its trailing slash.
            assertTrue(viewModel.navigateBack())
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096")
            viewModel.onBaseUrlChanged("http://10.0.0.1:4096/")
            assertEquals("secret", viewModel.uiState.value.password)
            assertEquals("ABCD-1234", viewModel.uiState.value.pairingCode)
        }

    @Test
    fun edit_differentAddress_keepsTheSavedSignIn() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = neverProbe())
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
            viewModel.onBaseUrlChanged("http://192.168.1.9:4096/")
            assertEquals("old-password", viewModel.uiState.value.password)
            assertEquals("opencode", viewModel.uiState.value.username)
        }

    @Test
    fun edit_savedAddressesFailingInTheBackground_leaveTheDetailsTabAlone() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    probe =
                        ConnectionProbing {
                            throw ServerProbeError.Transport(IllegalStateException("down"))
                        },
                )
            viewModel.configure(
                initialProfile =
                    ConnectionProfile(
                        baseUrl = "http://192.168.1.3:4096/",
                        username = "opencode",
                        password = "secret",
                        id = "home",
                        serverUrls = listOf("http://192.168.1.3:4096/", "http://100.64.0.4:4096/"),
                    ),
                mode = ConnectionSetupMode.Edit,
            )
            advanceUntilIdle()
            // The background check found the saved addresses down; the user may be typing a name.
            assertEquals(SavedAddressRecovery.Unreachable, viewModel.uiState.value.addressRecovery)
            assertEquals(ConnectionEditTab.Details, viewModel.uiState.value.editTab)
        }

    @Test
    fun edit_changedConnectionWithAnEmptyPairingCode_showsTheConnectionTab() =
        runTest(dispatcher) {
            val viewModel = viewModel(probe = neverProbe())
            viewModel.configure(initialProfile = savedMini, mode = ConnectionSetupMode.Edit)
            viewModel.onBaseUrlChanged("http://192.168.1.9:4096/")
            viewModel.onCredentialSegmentChanged(ConnectionCredentialSegment.PairingCode)
            viewModel.submit { }
            advanceUntilIdle()
            assertEquals(ConnectionEditTab.Connection, viewModel.uiState.value.editTab)
            assertEquals("Enter a pairing code", viewModel.uiState.value.snackbar?.text?.english())
        }

    @Test
    fun add_matchingSavedServer_doneOnTheNameStepClosesWithTheUpdatedServer() =
        runTest(dispatcher) {
            val store = CatalogConnectionProfileStore()
            store.saveProfile(savedMini)
            val viewModel = viewModel(store = store, probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.showHostPasswordForm()
            viewModel.onBaseUrlChanged("http://192.168.1.2:4096/")
            viewModel.submit { }
            advanceUntilIdle()
            viewModel.onPasswordChanged("new-password")
            viewModel.submit { }
            advanceUntilIdle()
            viewModel.confirmSaveConflict()
            advanceUntilIdle()
            viewModel.onNameChanged("Mini two")
            var closed = false
            viewModel.submit { closed = true }
            advanceUntilIdle()
            assertTrue(closed)
            val profile = store.listProfiles().single()
            assertEquals("mini-id", profile.id)
            assertEquals("Mini two", profile.name)
            assertEquals("new-password", profile.password)
        }

    private fun neverProbe(): ConnectionProbing = ConnectionProbing { error("probe should not run") }

    private fun unauthorizedUntilPassword(): ConnectionProbing =
        ConnectionProbing { connection ->
            if (connection.password.isNullOrEmpty()) {
                throw ServerProbeError.Http(401, "Unauthorized")
            }
            ServerProtocol.V2
        }

    @Test
    fun add_matchingSavedServer_asksToUpdateIt_andUpdateKeepsItsIdAndName() =
        runTest(dispatcher) {
            val store = CatalogConnectionProfileStore()
            store.saveProfile(savedMini)
            val viewModel = viewModel(store = store, probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://192.168.1.2:4096/")
            viewModel.onPasswordChanged("new-password")

            var saved = 0
            viewModel.submit { saved += 1 }
            advanceUntilIdle()
            viewModel.submit { saved += 1 }
            advanceUntilIdle()

            assertEquals(0, saved)
            assertNull(viewModel.uiState.value.snackbar)
            assertEquals(ConnectionSaveConflict("mini-id", "Mini", "Mini"), viewModel.uiState.value.saveConflict)
            assertEquals(
                "“Mini” already uses this address and username. Update it with the new sign-in? Its sessions stay.",
                viewModel.uiState.value.saveConflictMessage.english(),
            )

            viewModel.confirmSaveConflict()
            advanceUntilIdle()

            // Updated; the name step now edits the saved server.
            assertEquals(0, saved)
            assertTrue(viewModel.uiState.value.showsAddDetails)
            assertEquals("mini-id", viewModel.uiState.value.profileId)
            assertEquals("Mini", viewModel.uiState.value.name)
            assertNull(viewModel.uiState.value.saveConflict)
            assertEquals(ConnectionSetupState.Idle, viewModel.uiState.value.state)
            val profiles = store.listProfiles()
            assertEquals(1, profiles.size)
            assertEquals("mini-id", profiles.single().id)
            assertEquals("Mini", profiles.single().name)
            assertEquals("new-password", profiles.single().password)
            assertEquals("mini-id", store.activeProfile()?.id)
        }

    @Test
    fun add_matchingSavedServer_cancelLeavesItUntouched() =
        runTest(dispatcher) {
            val store = CatalogConnectionProfileStore()
            store.saveProfile(savedMini)
            val viewModel = viewModel(store = store, probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://192.168.1.2:4096/")
            viewModel.onPasswordChanged("new-password")
            var saved = false
            viewModel.submit { saved = true }
            advanceUntilIdle()
            viewModel.submit { saved = true }
            advanceUntilIdle()

            viewModel.dismissSaveConflict()
            advanceUntilIdle()

            assertFalse(saved)
            assertNull(viewModel.uiState.value.saveConflict)
            assertEquals("http://192.168.1.2:4096/", viewModel.uiState.value.baseUrl)
            assertEquals("old-password", store.listProfiles().single().password)
        }

    @Test
    fun add_matchingSavedServer_typedNameReplacesTheSavedName() =
        runTest(dispatcher) {
            val store = CatalogConnectionProfileStore()
            store.saveProfile(savedMini)
            val viewModel = viewModel(store = store, probe = ConnectionProbing { ServerProtocol.V2 })
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onNameChanged("Studio")
            viewModel.onBaseUrlChanged("http://192.168.1.2:4096/")
            viewModel.onPasswordChanged("new-password")
            viewModel.submit { }
            advanceUntilIdle()

            viewModel.confirmSaveConflict()
            advanceUntilIdle()

            assertEquals("Studio", store.listProfiles().single().name)
        }

    @Test
    fun add_matchingInactiveSavedServer_updateSwitchesToIt() =
        runTest(dispatcher) {
            val store = CatalogConnectionProfileStore()
            store.saveProfile(savedMini)
            store.saveProfile(
                ConnectionProfile(baseUrl = "http://192.168.1.3:4096/", username = "opencode", password = "other", id = "other-id"),
            )
            assertEquals("other-id", store.activeProfile()?.id)
            val viewModel = viewModel(store = store, probe = unauthorizedUntilPassword())
            viewModel.configure(initialProfile = null, mode = ConnectionSetupMode.Add)
            viewModel.onBaseUrlChanged("http://192.168.1.2:4096/")
            viewModel.onPasswordChanged("new-password")
            viewModel.submit { }
            advanceUntilIdle()
            viewModel.submit { }
            advanceUntilIdle()

            viewModel.confirmSaveConflict()
            advanceUntilIdle()

            assertEquals("mini-id", store.activeProfile()?.id)
            assertEquals("new-password", store.activeProfile()?.password)
        }

    @Test
    fun edit_matchingAnotherSavedServer_staysAnError() =
        runTest(dispatcher) {
            val store = CatalogConnectionProfileStore()
            store.saveProfile(savedMini)
            val other = ConnectionProfile(baseUrl = "http://192.168.1.3:4096/", username = "opencode", password = "other", id = "other-id", name = "Other")
            store.saveProfile(other)
            val viewModel = viewModel(store = store, probe = ConnectionProbing { ServerProtocol.V2 })
            viewModel.configure(initialProfile = other, mode = ConnectionSetupMode.Edit)
            viewModel.onBaseUrlChanged("http://192.168.1.2:4096/")
            viewModel.submit { }
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.saveConflict)
            assertEquals(
                "A server with this host and username is already saved",
                viewModel.uiState.value.snackbar?.text?.english(),
            )
        }

    private val savedMini =
        ConnectionProfile(
            baseUrl = "http://192.168.1.2:4096/",
            username = "opencode",
            password = "old-password",
            id = "mini-id",
            name = "Mini",
        )

    private fun viewModel(
        store: ConnectionProfileStore = RecordingConnectionProfileStore(),
        probe: ConnectionProbing,
        redeem: PairingCodeRedeeming = PairingCodeRedeeming { _, _ -> error("redeem should not run") },
    ): ConnectionSetupViewModel =
        ConnectionSetupViewModel(
            connectionProbeService = probe,
            connectionSessionCoordinator = coordinator(store),
            pairingCodeRedeeming = redeem,
        )

    private fun coordinator(store: ConnectionProfileStore): ConnectionSessionCoordinator {
        val activeConnectionManager = ActiveConnectionManager(store)
        return testConnectionSessionCoordinator(
            activeConnectionManager = activeConnectionManager,
            connectionProfileStore = store,
            secureCredentialStore = NoOpSecureCredentialStore(),
            sessionModelSelectionStore = NoOpSessionModelSelectionStore(),
            composerDraftStore = InMemoryComposerDraftStore(),
            httpClient = OpencodeHttpClient(json, activeConnectionManager),
            sseHttpClient = OpencodeSseHttpClient(json, activeConnectionManager),
            eventStream = FakeForegroundEventStream(),
        )
    }
}

private class RecordingConnectionProfileStore : ConnectionProfileStore {
    val saved = mutableListOf<ConnectionProfile>()
    var failWithSecureStoreError = false

    override suspend fun activeProfile(): ConnectionProfile? = saved.lastOrNull()

    override suspend fun saveProfile(profile: ConnectionProfile) {
        if (failWithSecureStoreError) throw SecureCredentialStoreException("keystore unavailable")
        saved += profile
    }

    override suspend fun addedWorktrees(serverBaseUrl: String): List<String> = emptyList()

    override suspend fun addWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun removeWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun setAddedWorktrees(
        serverBaseUrl: String,
        worktrees: List<String>,
    ) = Unit

    override suspend fun clearAll() {
        saved.clear()
    }
}

/** Saves through the real catalog, so duplicates throw as they do in the app. */
private class CatalogConnectionProfileStore : ConnectionProfileStore {
    private var catalog = ConnectionProfileCatalog()

    override suspend fun activeProfile(): ConnectionProfile? = catalog.activeProfile()

    override suspend fun listProfiles(): List<ConnectionProfile> = catalog.profiles

    override suspend fun saveProfile(profile: ConnectionProfile) {
        catalog = catalog.save(profile)
    }

    override suspend fun applyProfile(id: String) {
        catalog = catalog.apply(id)
    }

    override suspend fun addedWorktrees(serverBaseUrl: String): List<String> = emptyList()

    override suspend fun addWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun removeWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun setAddedWorktrees(
        serverBaseUrl: String,
        worktrees: List<String>,
    ) = Unit

    override suspend fun clearAll() {
        catalog = ConnectionProfileCatalog()
    }
}

private class RecordingPairingCodeRedeeming(
    private val token: String = "pairing-token",
    private val failure: PairingCodeRedeemException? = null,
) : PairingCodeRedeeming {
    val calls = mutableListOf<Pair<String, String>>()

    override suspend fun redeem(
        baseUrl: String,
        code: String,
    ): String {
        calls += baseUrl to code
        failure?.let { throw it }
        return token
    }
}

private class NoOpSecureCredentialStore : SecureCredentialStore {
    override fun readPassword(serverBaseUrl: String): String? = null

    override fun writePassword(
        serverBaseUrl: String,
        password: String,
    ) = Unit

    override fun deletePassword(serverBaseUrl: String) = Unit

    override fun clearAll() = Unit
}

private class NoOpSessionModelSelectionStore : SessionModelSelectionStore {
    override suspend fun loadSession(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        sessionId: String,
    ): SessionModelSelection? = null

    override suspend fun saveSession(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        sessionId: String,
        selection: SessionModelSelection,
    ) = Unit

    override suspend fun deleteSession(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        sessionId: String,
    ) = Unit

    override suspend fun deleteSessionEntries(
        connectionIdentity: ModelSelectionConnectionIdentity,
        sessionId: String,
    ) = Unit

    override suspend fun loadNewSessionPreference(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
    ): SessionModelSelection? = null

    override suspend fun saveNewSessionPreference(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        selection: SessionModelSelection,
    ) = Unit

    override suspend fun clearAll() = Unit
}
