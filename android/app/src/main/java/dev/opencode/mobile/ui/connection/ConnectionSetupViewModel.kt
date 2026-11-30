package dev.opencode.mobile.ui.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.data.local.ServerConnectionDefaults
import dev.opencode.mobile.domain.connection.CleartextPolicy
import dev.opencode.mobile.domain.connection.ConnectionProbing
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.domain.connection.ConnectionSessionCoordinator
import dev.opencode.mobile.domain.connection.DuplicateConnectionProfileException
import dev.opencode.mobile.domain.connection.PairingCodeRedeemException
import dev.opencode.mobile.domain.connection.PairingCodeRedeeming
import dev.opencode.mobile.domain.connection.PairingQRCredentials
import dev.opencode.mobile.domain.connection.PairingQRError
import dev.opencode.mobile.domain.connection.PairingQRParseResult
import dev.opencode.mobile.domain.connection.PairingQRPayload
import dev.opencode.mobile.domain.connection.ProbeStatus
import dev.opencode.mobile.domain.connection.SecureCredentialStoreException
import dev.opencode.mobile.domain.connection.ServerAddressProbe
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.connection.toProbeStatus
import dev.opencode.mobile.domain.project.ServerProbeError
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.network.ServerConnection
import dev.opencode.mobile.ui.components.OpenCodeSnackbarVariant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ConnectionSetupState {
    Idle,
    Connecting,
    Saving,
}

enum class ConnectionSetupMode {
    First,
    Add,
    Edit,
}

enum class ConnectionCredentialSegment {
    Password,
    PairingCode,
}

/** Instruction essay, or the host form a failed scan and the manual actions open. */
enum class ConnectionSetupEntry {
    Instructions,
    Manual,
}

/** A saved QR address list failed its probe. The screen asks the user to pair again. */
enum class SavedAddressRecovery {
    Unreachable,
    Unauthorized,
}

internal fun savedAddressPairAgainMessage(recovery: SavedAddressRecovery): UiText =
    when (recovery) {
        SavedAddressRecovery.Unreachable -> UiText.resource(R.string.connection_setup_pair_again_unreachable)
        SavedAddressRecovery.Unauthorized -> UiText.resource(R.string.connection_setup_pair_again_unauthorized)
    }

/** Error snackbar text in Connection setup. The view resolves [text] into an `OpenCodeSnackbarMessage`. */
data class ConnectionSetupSnackbar(
    val text: UiText,
    val variant: OpenCodeSnackbarVariant = OpenCodeSnackbarVariant.Error,
    val id: Long = System.nanoTime(),
)

/** Probe failure shown to the user. */
internal fun ServerProbeError.userMessageText(): UiText =
    UiText.resource(
        when (this) {
            is ServerProbeError.Transport -> R.string.connection_error_unreachable
            is ServerProbeError.Http ->
                if (statusCode == 401 || statusCode == 403) {
                    R.string.connection_error_auth_failed
                } else {
                    R.string.connection_error_unreachable
                }
            is ServerProbeError.Unhealthy -> R.string.connection_error_unhealthy
        },
    )

/** Body of the "Connection isn't encrypted" warning. Hosts are server content and stay verbatim. */
internal fun cleartextWarningMessage(hosts: List<String>): UiText =
    if (hosts.isEmpty()) {
        UiText.resource(R.string.connection_cleartext_message_this_address)
    } else {
        UiText.resource(
            if (hosts.size == 1) R.string.connection_cleartext_message_one_host else R.string.connection_cleartext_message_hosts,
            UiText.verbatim(hosts.joinToString(", ")),
        )
    }

private enum class ConnectFailureOrigin {
    Manual,
    ScannedQr,
}

/** A new server that matches one already saved. Saving can update the saved one instead. */
data class ConnectionSaveConflict(
    val profileId: String,
    val displayName: String,
    /** The saved name, kept when the form's name is blank. */
    val savedName: String,
)

data class ConnectionSetupUiState(
    val name: String = "",
    val baseUrl: String = "",
    val username: String = ServerConnectionDefaults.USERNAME,
    val password: String = "",
    val state: ConnectionSetupState = ConnectionSetupState.Idle,
    val mode: ConnectionSetupMode = ConnectionSetupMode.First,
    val profileId: String = "",
    val connectionUnchanged: Boolean = false,
    val credentialSegment: ConnectionCredentialSegment = ConnectionCredentialSegment.Password,
    val pairingCode: String = "",
    val requestPasswordFocus: Boolean = false,
    val snackbar: ConnectionSetupSnackbar? = null,
    val serverUrls: List<String> = emptyList(),
    val addressProbeFinished: Boolean = false,
    val unreachableUrls: Set<String> = emptySet(),
    val chosenUrl: String? = null,
    val qrPairingReady: Boolean = false,
    /** Camera scan still pairing. A saved address list is not a scan. */
    val qrScanPending: Boolean = false,
    val addressRecovery: SavedAddressRecovery? = null,
    val entry: ConnectionSetupEntry = ConnectionSetupEntry.Instructions,
    /** Untrusted `http` hosts waiting for the user's "Connect anyway". `null` when no warning shows. */
    val cleartextWarningHosts: List<String>? = null,
    /** Adding a server that is already saved; the "Update saved server?" dialog shows. */
    val saveConflict: ConnectionSaveConflict? = null,
) {
    val cleartextWarningMessage: UiText
        get() = cleartextWarningMessage(cleartextWarningHosts.orEmpty())

    val saveConflictMessage: UiText
        get() =
            UiText.resource(
                R.string.connection_save_conflict_message,
                UiText.verbatim(saveConflict?.displayName.orEmpty()),
            )

    val usesQrLayout: Boolean
        get() = serverUrls.isNotEmpty()

    /** The host form. Hidden while a QR address list is on screen. */
    val showsManualForm: Boolean
        get() = entry == ConnectionSetupEntry.Manual && !usesQrLayout

    val pairAgainMessage: UiText?
        get() = addressRecovery?.let(::savedAddressPairAgainMessage)

    val screenTitle: UiText
        get() =
            UiText.resource(
                when (mode) {
                    ConnectionSetupMode.First -> R.string.connection_setup_title_first
                    ConnectionSetupMode.Add -> R.string.connection_setup_title_add
                    ConnectionSetupMode.Edit -> R.string.connection_setup_title_edit
                },
            )

    val primaryActionLabel: UiText
        get() =
            UiText.resource(
                when {
                    state == ConnectionSetupState.Connecting ->
                        if (mode == ConnectionSetupMode.Edit) {
                            R.string.connection_setup_action_saving
                        } else {
                            R.string.connection_setup_action_connecting
                        }
                    state == ConnectionSetupState.Saving -> R.string.connection_setup_action_saving
                    mode == ConnectionSetupMode.Edit || qrPairingReady -> R.string.connection_setup_action_save
                    else -> R.string.connection_setup_action_connect
                },
            )

    /** A camera scan hides Save until pairing succeeds. Editing a saved QR profile, and a failed paste, keep the button. */
    val showsPrimaryAction: Boolean
        get() = !qrScanPending || isBusy || qrPairingReady

    val canRemove: Boolean
        get() = mode == ConnectionSetupMode.Edit && profileId.isNotBlank()

    /** Rename-only edit can save without a probe. Create/dirty always use primary. */
    val canSubmitWithoutProbe: Boolean
        get() = connectionUnchanged

    val isBusy: Boolean
        get() = state == ConnectionSetupState.Connecting || state == ConnectionSetupState.Saving

    val primaryEnabled: Boolean
        get() = !isBusy
}

@HiltViewModel
class ConnectionSetupViewModel
    @Inject
    constructor(
        private val connectionProbeService: ConnectionProbing,
        private val connectionSessionCoordinator: ConnectionSessionCoordinator,
        private val pairingCodeRedeeming: PairingCodeRedeeming,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ConnectionSetupUiState())
        val uiState: StateFlow<ConnectionSetupUiState> = _uiState.asStateFlow()

        // Field edits fire on every keystroke; report only the first edit per field
        // per screen appearance so analytics stays a signal of engagement, not volume.
        private val reportedFieldEdits = mutableSetOf<String>()
        private var isEditingExistingProfile = false
        private var detectedProtocol: ServerProtocol? = null
        private var savedBaseUrl = ""
        private var savedUsername = ""
        private var savedPassword = ""
        private var savedProtocol: ServerProtocol? = null
        private var pendingPairingCode: String? = null
        private var scannedQrPassword: String = ""
        private var addressProbeGeneration = 0
        /** Paste applied an address list that this session has not saved yet. */
        private var pastedConnectLinkUnconfirmed = false
        /** The link text a pasted connect link replaced, so Cancel on the cleartext warning can put it back. */
        private var pastedConnectLinkText: String? = null
        private val acknowledgedCleartextHosts = mutableSetOf<String>()
        private var pendingCleartextResume: (() -> Unit)? = null
        private var pendingConflictSaved: (() -> Unit)? = null

        fun configure(
            initialProfile: ConnectionProfile?,
            mode: ConnectionSetupMode = if (initialProfile == null) ConnectionSetupMode.First else ConnectionSetupMode.Edit,
        ) {
            reportedFieldEdits.clear()
            pendingPairingCode = null
            scannedQrPassword = ""
            pastedConnectLinkUnconfirmed = false
            pastedConnectLinkText = null
            acknowledgedCleartextHosts.clear()
            pendingCleartextResume = null
            pendingConflictSaved = null
            addressProbeGeneration += 1
            isEditingExistingProfile = initialProfile != null && mode == ConnectionSetupMode.Edit
            detectedProtocol = initialProfile?.serverProtocol
            if (initialProfile == null || mode != ConnectionSetupMode.Edit) {
                savedBaseUrl = ""
                savedUsername = ""
                savedPassword = ""
                savedProtocol = null
                _uiState.value = ConnectionSetupUiState(mode = mode)
            } else {
                savedBaseUrl = initialProfile.baseUrl
                savedUsername = initialProfile.username
                savedPassword = initialProfile.password
                savedProtocol = initialProfile.serverProtocol
                _uiState.value =
                    ConnectionSetupUiState(
                        name = initialProfile.name,
                        baseUrl = initialProfile.baseUrl,
                        username = initialProfile.username,
                        password = initialProfile.password,
                        mode = ConnectionSetupMode.Edit,
                        profileId = initialProfile.id,
                        connectionUnchanged = true,
                        serverUrls = initialProfile.serverUrls,
                        entry =
                            if (initialProfile.serverUrls.isEmpty() && !hostIsBlank(initialProfile.baseUrl)) {
                                ConnectionSetupEntry.Manual
                            } else {
                                ConnectionSetupEntry.Instructions
                            },
                    )
            }
            if (_uiState.value.serverUrls.isNotEmpty()) {
                startAddressProbe()
            }
        }

        fun configureFromCurrentProfile() {
            configure(connectionSessionCoordinator.currentProfile(), ConnectionSetupMode.Edit)
        }

        fun onNameChanged(value: String) {
            val current = _uiState.value
            _uiState.value = current.copy(name = value)
        }

        fun onBaseUrlChanged(value: String) {
            reportFieldEdit(ProductAnalytics.Action.CONNECTION_EDIT_BASE_URL)
            if (_uiState.value.serverUrls.isNotEmpty()) {
                addressProbeGeneration += 1
                pendingPairingCode = null
                pastedConnectLinkUnconfirmed = false
                _uiState.value =
                    _uiState.value.copy(
                        serverUrls = emptyList(),
                        addressProbeFinished = false,
                        unreachableUrls = emptySet(),
                        chosenUrl = null,
                        qrPairingReady = false,
                        qrScanPending = false,
                        addressRecovery = null,
                        credentialSegment = ConnectionCredentialSegment.Password,
                    )
            }
            updateFields(baseUrl = value)
        }

        fun onUsernameChanged(value: String) {
            reportFieldEdit(ProductAnalytics.Action.CONNECTION_EDIT_USERNAME)
            updateFields(username = value)
        }

        fun onPasswordChanged(value: String) {
            reportFieldEdit(ProductAnalytics.Action.CONNECTION_EDIT_PASSWORD)
            if (value.isNotEmpty()) {
                pendingPairingCode = null
            }
            updateFields(password = value)
        }

        fun onCredentialSegmentChanged(segment: ConnectionCredentialSegment) {
            _uiState.value = _uiState.value.copy(credentialSegment = segment)
        }

        fun showPairingCodeForm() {
            _uiState.value =
                _uiState.value.copy(
                    entry = ConnectionSetupEntry.Manual,
                    credentialSegment = ConnectionCredentialSegment.PairingCode,
                )
        }

        fun showHostPasswordForm() {
            _uiState.value =
                _uiState.value.copy(
                    entry = ConnectionSetupEntry.Manual,
                    credentialSegment = ConnectionCredentialSegment.Password,
                )
        }

        fun showScanInstructions() {
            if (_uiState.value.usesQrLayout) return
            _uiState.value = _uiState.value.copy(entry = ConnectionSetupEntry.Instructions)
        }

        fun onPairingCodeChanged(value: String) {
            _uiState.value = _uiState.value.copy(pairingCode = value)
        }

        fun consumePasswordFocusRequest() {
            if (_uiState.value.requestPasswordFocus) {
                _uiState.value = _uiState.value.copy(requestPasswordFocus = false)
            }
        }

        fun consumeSnackbar() {
            if (_uiState.value.snackbar != null) {
                _uiState.value = _uiState.value.copy(snackbar = null)
            }
        }

        fun applyPairingQR(raw: String) {
            when (val result = PairingQRPayload.parse(raw)) {
                is PairingQRParseResult.Ready -> {
                    logAction(
                        ProductAnalytics.Action.CONNECTION_PAIRING_QR_SCAN,
                        mapOf(ProductAnalytics.Param.OUTCOME to ProductAnalytics.Outcome.SUCCESS),
                    )
                    applyPairingCredentials(result.credentials, scheduleProbe = false)
                    pastedConnectLinkUnconfirmed = false
                    _uiState.value = _uiState.value.copy(qrScanPending = true)
                    pairScannedQr()
                }
                is PairingQRParseResult.Failed -> {
                    logAction(
                        ProductAnalytics.Action.CONNECTION_PAIRING_QR_SCAN,
                        mapOf(ProductAnalytics.Param.OUTCOME to ProductAnalytics.Outcome.FAILURE),
                    )
                    showError(pairingErrorText(result.error))
                }
            }
        }

        fun pairingQRCameraDenied() {
            showError(UiText.resource(R.string.connection_error_camera_denied))
        }

        fun pairingQRCameraUnavailable() {
            showError(UiText.resource(R.string.connection_error_camera_unavailable))
        }

        private fun reportFieldEdit(actionId: String) {
            if (!reportedFieldEdits.add(actionId)) return
            logAction(actionId)
        }

        private fun logAction(
            actionId: String,
            parameters: Map<String, String> = emptyMap(),
        ) {
            ProductAnalytics.logUserAction(
                screenId = ProductAnalytics.Screen.CONNECTION_SETUP,
                actionId = actionId,
                parameters = parameters,
            )
        }

        private fun updateFields(
            name: String = _uiState.value.name,
            baseUrl: String = _uiState.value.baseUrl,
            username: String = _uiState.value.username,
            password: String = _uiState.value.password,
        ) {
            val current = _uiState.value
            val unchanged = isConnectionUnchanged(baseUrl, username, password)
            if (current.state == ConnectionSetupState.Idle || current.state == ConnectionSetupState.Connecting) {
                detectedProtocol = if (unchanged) savedProtocol else null
            }
            _uiState.value =
                current.copy(
                    name = name,
                    baseUrl = baseUrl,
                    username = username,
                    password = password,
                    connectionUnchanged = unchanged,
                )
        }

        /**
         * Primary CTA: rename-only Save skips probe; otherwise probe then save (Connect / dirty Save).
         */
        fun submit(onSaved: () -> Unit) {
            if (_uiState.value.isBusy) return
            if (_uiState.value.qrScanPending && !_uiState.value.qrPairingReady) return
            if (_uiState.value.qrPairingReady) {
                persist(onSaved)
                return
            }
            if (hostIsBlank(_uiState.value.baseUrl)) {
                showError(UiText.resource(R.string.connection_error_enter_host))
                return
            }
            if (PairingQRPayload.isConnectLink(_uiState.value.baseUrl)) {
                if (!applySubmittedConnectLink()) return
                connectAndSave(onSaved, adoptedLink = true)
                return
            }
            connectAndSave(onSaved, adoptedLink = false)
        }

        /** Everything after the pasted-link adoption, so the cleartext warning can resume here. */
        private fun connectAndSave(
            onSaved: () -> Unit,
            adoptedLink: Boolean,
        ) {
            val resume = { connectAndSave(onSaved, adoptedLink) }
            if (adoptedLink) {
                val redeeming = pendingPairingCode != null && _uiState.value.password.isEmpty()
                if (_uiState.value.canSubmitWithoutProbe && !redeeming) {
                    persist(onSaved)
                    return
                }
                if (requiresCleartextConfirmation(resume)) return
                probeThenSave(onSaved)
                return
            }
            when (_uiState.value.credentialSegment) {
                ConnectionCredentialSegment.Password -> {
                    if (_uiState.value.canSubmitWithoutProbe) {
                        persist(onSaved)
                        return
                    }
                    if (requiresCleartextConfirmation(resume)) return
                    probeThenSave(onSaved, redeemPendingCode = false)
                }
                ConnectionCredentialSegment.PairingCode -> {
                    val code = _uiState.value.pairingCode.trim()
                    if (code.isEmpty()) {
                        showError(UiText.resource(R.string.connection_error_enter_pairing_code))
                        return
                    }
                    // Typed codes redeem for user opencode. The username field is hidden here.
                    updateFields(username = ServerConnectionDefaults.USERNAME)
                    if (requiresCleartextConfirmation(resume)) return
                    redeemTypedPairingCode(code, onSaved)
                }
            }
        }

        /**
         * Shows the "not encrypted" warning when any address about to be contacted is plain `http`
         * outside loopback, private, or Tailscale ranges. Nothing (password, pairing code, probe)
         * is sent until the user confirms; [resume] continues where the caller stopped.
         */
        private fun requiresCleartextConfirmation(resume: () -> Unit): Boolean {
            val hosts =
                CleartextPolicy
                    .untrustedCleartextHosts(urlsToProbe())
                    .filter { it !in acknowledgedCleartextHosts }
            if (hosts.isEmpty()) return false
            pendingCleartextResume = resume
            _uiState.value =
                _uiState.value.copy(
                    state = ConnectionSetupState.Idle,
                    snackbar = null,
                    cleartextWarningHosts = hosts,
                )
            return true
        }

        /** "Connect anyway": remembers the hosts for this screen and continues the interrupted action. */
        fun confirmCleartextWarning() {
            val hosts = _uiState.value.cleartextWarningHosts ?: return
            val resume = pendingCleartextResume ?: return
            acknowledgedCleartextHosts += hosts
            pendingCleartextResume = null
            _uiState.value = _uiState.value.copy(cleartextWarningHosts = null)
            resume()
        }

        /**
         * "Cancel": nothing was sent. A scan that was waiting goes back to the host form; a pasted
         * connect link goes back into the host field so Connect redeems its pairing code again.
         */
        fun dismissCleartextWarning() {
            pendingCleartextResume = null
            val pastedLink = pastedConnectLinkText
            if (pastedConnectLinkUnconfirmed && pastedLink != null) {
                dropUnconfirmedPastedLayout()
                _uiState.value = _uiState.value.copy(cleartextWarningHosts = null)
                updateFields(baseUrl = pastedLink)
                return
            }
            _uiState.value = _uiState.value.copy(cleartextWarningHosts = null)
            if (_uiState.value.qrScanPending) leaveScannedQr(snackbar = null)
        }

        private fun probeThenSave(
            onSaved: () -> Unit,
            redeemPendingCode: Boolean = true,
            origin: ConnectFailureOrigin = ConnectFailureOrigin.Manual,
        ) {
            logAction(ProductAnalytics.Action.CONNECTION_TEST)
            val generation = ++addressProbeGeneration
            viewModelScope.launch {
                if (generation != addressProbeGeneration) return@launch
                _uiState.value =
                    _uiState.value.copy(
                        state = ConnectionSetupState.Connecting,
                        snackbar = null,
                        addressProbeFinished = false,
                        unreachableUrls = emptySet(),
                        chosenUrl = null,
                    )
                val pendingCode = pendingPairingCode
                if (redeemPendingCode && pendingCode != null && _uiState.value.password.isEmpty()) {
                    redeemAnsweredHost(pendingCode, generation, onSaved, origin = origin)
                    return@launch
                }
                // Unauthenticated sweep first; the password then goes to the one chosen host.
                val summary = probeAddresses(urlsToProbe())
                if (generation != addressProbeGeneration) return@launch
                publishAddressProbe(summary)
                if (stopForSavedAddressRecovery()) return@launch
                val detected = summary.reachableProtocol
                if (detected != null) {
                    detectedProtocol = detected
                    persistAfterProbe(onSaved)
                    return@launch
                }
                detectedProtocol = null
                handleProbeFailure(summary.failure ?: unreachableError(), origin)
            }
        }

        private fun redeemTypedPairingCode(
            code: String,
            onSaved: () -> Unit,
        ) {
            logAction(ProductAnalytics.Action.CONNECTION_TEST)
            val generation = ++addressProbeGeneration
            viewModelScope.launch {
                if (generation != addressProbeGeneration) return@launch
                _uiState.value =
                    _uiState.value.copy(
                        state = ConnectionSetupState.Connecting,
                        snackbar = null,
                        addressProbeFinished = false,
                        unreachableUrls = emptySet(),
                        chosenUrl = null,
                    )
                redeemAnsweredHost(
                    code,
                    generation,
                    onSaved,
                    persistOnSuccess = true,
                    origin = ConnectFailureOrigin.Manual,
                )
            }
        }

        private fun applyPairingCredentials(
            credentials: PairingQRCredentials,
            scheduleProbe: Boolean = true,
        ) {
            scannedQrPassword = credentials.password
            pendingPairingCode = credentials.code
            updateFields(
                baseUrl = credentials.baseUrl,
                username = credentials.username,
                password = credentials.password,
            )
            _uiState.value =
                _uiState.value.copy(
                    serverUrls = ConnectionProfileIdentity.normalizeServerUrls(credentials.urls),
                    snackbar = null,
                    addressProbeFinished = false,
                    unreachableUrls = emptySet(),
                    chosenUrl = null,
                    qrPairingReady = false,
                    addressRecovery = null,
                )
            if (scheduleProbe) startAddressProbe()
        }

        private fun pairScannedQr() {
            if (requiresCleartextConfirmation(resume = ::pairScannedQr)) return
            val generation = ++addressProbeGeneration
            viewModelScope.launch {
                if (generation != addressProbeGeneration) return@launch
                _uiState.value =
                    _uiState.value.copy(
                        state = ConnectionSetupState.Connecting,
                        snackbar = null,
                        qrPairingReady = false,
                    )
                val pendingCode = pendingPairingCode
                if (pendingCode != null && _uiState.value.password.isEmpty()) {
                    redeemAnsweredHost(
                        pendingCode,
                        generation,
                        onSaved = {},
                        persistOnSuccess = false,
                        origin = ConnectFailureOrigin.ScannedQr,
                    )
                    return@launch
                }
                val summary = probeAddresses(urlsToProbe())
                if (generation != addressProbeGeneration) return@launch
                publishAddressProbe(summary)
                if (stopForSavedAddressRecovery()) return@launch
                val detected = summary.reachableProtocol
                if (detected != null) {
                    detectedProtocol = detected
                    _uiState.value =
                        _uiState.value.copy(
                            state = ConnectionSetupState.Idle,
                            qrPairingReady = true,
                            qrScanPending = false,
                        )
                    return@launch
                }
                detectedProtocol = null
                handleProbeFailure(summary.failure ?: unreachableError(), ConnectFailureOrigin.ScannedQr)
            }
        }

        private fun applySubmittedConnectLink(): Boolean {
            when (val result = PairingQRPayload.parse(_uiState.value.baseUrl.trim())) {
                is PairingQRParseResult.Ready -> {
                    pastedConnectLinkText = _uiState.value.baseUrl
                    // No background sweep: the cleartext check runs first, then the submit path probes.
                    applyPairingCredentials(result.credentials, scheduleProbe = false)
                    pastedConnectLinkUnconfirmed = true
                    return true
                }
                is PairingQRParseResult.Failed -> {
                    showError(pairingErrorText(result.error))
                    return false
                }
            }
        }

        private fun pairingErrorText(error: PairingQRError): UiText =
            when (error) {
                PairingQRError.InvalidPayload -> UiText.resource(R.string.connection_error_invalid_qr)
                PairingQRError.NoReachableUrl -> UiText.resource(R.string.connection_error_localhost_qr)
            }

        private suspend fun redeemAnsweredHost(
            code: String,
            generation: Int,
            onSaved: () -> Unit,
            persistOnSuccess: Boolean = true,
            origin: ConnectFailureOrigin = ConnectFailureOrigin.Manual,
        ) {
            // No password yet: the sweep is unauthenticated and the code is redeemed on one host only.
            val summary = probeAddresses(urlsToProbe(), password = "")
            if (generation != addressProbeGeneration) return
            publishAddressProbe(summary)
            if (stopForSavedAddressRecovery()) return
            val winner = summary.winner
            if (winner == null) {
                detectedProtocol = null
                handleProbeFailure(unreachableError(), origin)
                return
            }
            val token =
                try {
                    pairingCodeRedeeming.redeem(winner, code)
                } catch (error: PairingCodeRedeemException) {
                    detectedProtocol = null
                    when (error) {
                        is PairingCodeRedeemException.Expired ->
                            if (origin == ConnectFailureOrigin.ScannedQr) {
                                presentScannedQrFailure()
                            } else {
                                dropUnconfirmedPastedLayout()
                                _uiState.value =
                                    _uiState.value.copy(
                                        state = ConnectionSetupState.Idle,
                                        snackbar =
                                            ConnectionSetupSnackbar(
                                                UiText.resource(R.string.connection_error_pairing_link_expired),
                                            ),
                                    )
                            }
                        is PairingCodeRedeemException.Unreachable ->
                            handleProbeFailure(
                                ServerProbeError.Transport(
                                    error.cause ?: IllegalStateException("Unable to reach the server"),
                                ),
                                origin,
                            )
                    }
                    return
                }
            if (generation != addressProbeGeneration) return
            _uiState.value = _uiState.value.copy(password = token, baseUrl = winner)
            when (val authed = probeOutcome(winner)) {
                is ProbeOutcome.Reachable -> {
                    detectedProtocol = authed.protocol
                    if (persistOnSuccess) {
                        persistAfterProbe(onSaved)
                    } else {
                        pendingPairingCode = null
                        _uiState.value =
                            _uiState.value.copy(
                                state = ConnectionSetupState.Idle,
                                qrPairingReady = true,
                                qrScanPending = false,
                            )
                    }
                }
                is ProbeOutcome.Failed -> {
                    detectedProtocol = null
                    handleProbeFailure(authed.error, origin)
                }
            }
        }

        private fun unreachableError(): ServerProbeError =
            ServerProbeError.Transport(IllegalStateException("Unable to reach the server"))

        private suspend fun probeOutcome(url: String): ProbeOutcome =
            try {
                ProbeOutcome.Reachable(url, connectionProbeService.probe(draftConnection(url)))
            } catch (error: ServerProbeError) {
                ProbeOutcome.Failed(url, error)
            } catch (error: Throwable) {
                ProbeOutcome.Failed(url, ServerProbeError.Transport(error))
            }

        private sealed interface ProbeOutcome {
            val url: String

            data class Reachable(
                override val url: String,
                val protocol: ServerProtocol,
            ) : ProbeOutcome

            data class Failed(
                override val url: String,
                val error: ServerProbeError,
            ) : ProbeOutcome
        }

        /** One address resolution: who answered without credentials, who got the password, and how it went. */
        private data class AddressProbeSummary(
            val resolution: ServerAddressProbe.Resolution,
        ) {
            val winner: String?
                get() = resolution.chosen

            val unreachable: Set<String>
                get() = resolution.unreachable

            val reachableProtocol: ServerProtocol?
                get() = resolution.reachableProtocol

            val failure: ServerProbeError?
                get() = resolution.failure
        }

        private fun urlsToProbe(): List<String> {
            val saved = ConnectionProfileIdentity.normalizeServerUrls(_uiState.value.serverUrls)
            if (saved.isNotEmpty()) return saved
            return listOf(ConnectionProfileIdentity.normalizeBaseUrl(_uiState.value.baseUrl))
        }

        private fun startAddressProbe() {
            val urls = ConnectionProfileIdentity.normalizeServerUrls(_uiState.value.serverUrls)
            if (urls.isEmpty()) return
            val generation = ++addressProbeGeneration
            _uiState.value =
                _uiState.value.copy(
                    addressProbeFinished = false,
                    unreachableUrls = emptySet(),
                    chosenUrl = null,
                )
            viewModelScope.launch {
                if (generation != addressProbeGeneration) return@launch
                val summary = probeAddresses(urls)
                if (generation != addressProbeGeneration) return@launch
                if (_uiState.value.serverUrls.isEmpty()) return@launch
                publishAddressProbe(summary)
            }
        }

        private suspend fun probeAddresses(
            urls: List<String>,
            password: String = _uiState.value.password,
        ): AddressProbeSummary {
            val draft = draftProfile()
            return AddressProbeSummary(
                ServerAddressProbe.resolve(
                    urls = urls,
                    username = draft.username,
                    password = password,
                    currentBaseUrl = _uiState.value.baseUrl,
                    probing = connectionProbeService,
                ),
            )
        }

        private fun publishAddressProbe(summary: AddressProbeSummary) {
            val current = _uiState.value
            val winner = summary.winner?.let(ConnectionProfileIdentity::normalizeBaseUrl)
            if (current.serverUrls.isEmpty()) {
                val nextBase =
                    if (winner != null && winner != ConnectionProfileIdentity.normalizeBaseUrl(current.baseUrl)) {
                        winner
                    } else {
                        current.baseUrl
                    }
                if (nextBase != current.baseUrl || current.addressRecovery != null) {
                    _uiState.value =
                        current.copy(
                            baseUrl = nextBase,
                            addressRecovery = null,
                            connectionUnchanged = isConnectionUnchanged(nextBase, current.username, current.password),
                        )
                }
                return
            }
            val baseUrl = winner ?: current.baseUrl
            val recovery = if (isSavedAddressList()) savedAddressRecovery(summary) else null
            _uiState.value =
                current.copy(
                    baseUrl = baseUrl,
                    addressProbeFinished = true,
                    unreachableUrls = summary.unreachable,
                    chosenUrl = winner,
                    addressRecovery = recovery,
                    requestPasswordFocus = if (recovery != null) false else current.requestPasswordFocus,
                    connectionUnchanged = isConnectionUnchanged(baseUrl, current.username, current.password),
                )
        }

        /** Pair-again applies to a stored address list, not a scan or an unconfirmed paste. */
        private fun isSavedAddressList(): Boolean =
            _uiState.value.serverUrls.isNotEmpty() &&
                !_uiState.value.qrScanPending &&
                !pastedConnectLinkUnconfirmed

        private fun savedAddressRecovery(summary: AddressProbeSummary): SavedAddressRecovery? {
            val resolution = summary.resolution
            if (resolution.answers.isEmpty() || resolution.reachableProtocol != null) return null
            if (resolution.nothingAnswered) return SavedAddressRecovery.Unreachable
            if (resolution.failure?.isAuthRejection() == true) return SavedAddressRecovery.Unauthorized
            return null
        }

        private fun ServerProbeError.isAuthRejection(): Boolean {
            val http = this as? ServerProbeError.Http ?: return false
            return http.statusCode == 401 || http.statusCode == 403
        }

        /** Saved-list auth and transport failures stay on pair-again. They do not open the password field. */
        private fun stopForSavedAddressRecovery(): Boolean {
            val current = _uiState.value
            if (current.addressRecovery == null || current.serverUrls.isEmpty()) return false
            _uiState.value =
                current.copy(
                    state = ConnectionSetupState.Idle,
                    requestPasswordFocus = false,
                )
            return true
        }

        private fun isConnectionUnchanged(
            baseUrl: String,
            username: String,
            password: String,
        ): Boolean =
            isEditingExistingProfile &&
                ConnectionProfileIdentity.sameConnectionIdentity(
                    baseUrl,
                    username,
                    savedBaseUrl,
                    savedUsername,
                ) &&
                password == savedPassword

        private fun dropUnconfirmedPastedLayout() {
            if (!pastedConnectLinkUnconfirmed) return
            pastedConnectLinkUnconfirmed = false
            pastedConnectLinkText = null
            pendingPairingCode = null
            _uiState.value =
                _uiState.value.copy(
                    serverUrls = emptyList(),
                    addressProbeFinished = false,
                    unreachableUrls = emptySet(),
                    chosenUrl = null,
                    qrPairingReady = false,
                    qrScanPending = false,
                    addressRecovery = null,
                )
        }

        private fun handleProbeFailure(
            error: ServerProbeError,
            origin: ConnectFailureOrigin = ConnectFailureOrigin.Manual,
        ) {
            if (origin == ConnectFailureOrigin.ScannedQr) {
                presentScannedQrFailure()
                return
            }
            dropUnconfirmedPastedLayout()
            val authFailed = error.toProbeStatus() == ProbeStatus.AuthFailed
            val focusPassword =
                authFailed &&
                    _uiState.value.credentialSegment == ConnectionCredentialSegment.Password &&
                    !_uiState.value.usesQrLayout
            _uiState.value =
                _uiState.value.copy(
                    state = ConnectionSetupState.Idle,
                    requestPasswordFocus = focusPassword,
                    snackbar = ConnectionSetupSnackbar(error.userMessageText()),
                )
        }

        private fun presentScannedQrFailure() {
            leaveScannedQr(
                snackbar = ConnectionSetupSnackbar(QrScanFailureMessage),
            )
        }

        /** Back to the host form with the scanned address and password, as after a failed scan. */
        private fun leaveScannedQr(snackbar: ConnectionSetupSnackbar?) {
            pendingPairingCode = null
            pastedConnectLinkUnconfirmed = false
            val current = _uiState.value
            val password = scannedQrPassword
            _uiState.value =
                current.copy(
                    state = ConnectionSetupState.Idle,
                    password = password,
                    serverUrls = emptyList(),
                    addressProbeFinished = false,
                    unreachableUrls = emptySet(),
                    chosenUrl = null,
                    qrPairingReady = false,
                    qrScanPending = false,
                    addressRecovery = null,
                    credentialSegment = ConnectionCredentialSegment.Password,
                    entry = ConnectionSetupEntry.Manual,
                    requestPasswordFocus = false,
                    connectionUnchanged = isConnectionUnchanged(current.baseUrl, current.username, password),
                    snackbar = snackbar,
                )
        }

        private fun persist(onSaved: () -> Unit) {
            pastedConnectLinkUnconfirmed = false
            logAction(
                actionId = ProductAnalytics.Action.CONNECTION_SAVE,
                parameters = mapOf(ProductAnalytics.Param.IS_EDIT to isEditingExistingProfile.toString()),
            )
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(state = ConnectionSetupState.Saving, snackbar = null)
                saveDraft(onSaved)
            }
        }

        private fun showSaveFailure(text: UiText) {
            _uiState.value =
                _uiState.value.copy(
                    state = ConnectionSetupState.Idle,
                    snackbar = ConnectionSetupSnackbar(text),
                )
        }

        private suspend fun persistAfterProbe(onSaved: () -> Unit) {
            pastedConnectLinkUnconfirmed = false
            logAction(
                actionId = ProductAnalytics.Action.CONNECTION_SAVE,
                parameters = mapOf(ProductAnalytics.Param.IS_EDIT to isEditingExistingProfile.toString()),
            )
            _uiState.value = _uiState.value.copy(state = ConnectionSetupState.Saving)
            saveDraft(onSaved)
        }

        private suspend fun saveDraft(onSaved: () -> Unit) {
            try {
                connectionSessionCoordinator.saveProfile(draftProfile(), detectedProtocol)
                _uiState.value = _uiState.value.copy(state = ConnectionSetupState.Idle)
                onSaved()
            } catch (duplicate: DuplicateConnectionProfileException) {
                val conflict = saveConflictFor(duplicate)
                if (conflict == null) {
                    showSaveFailure(UiText.resource(R.string.connection_error_duplicate_profile))
                    return
                }
                // Adding a server that is already saved: offer to update the saved one.
                pendingConflictSaved = onSaved
                _uiState.value = _uiState.value.copy(state = ConnectionSetupState.Idle, saveConflict = conflict)
            } catch (_: SecureCredentialStoreException) {
                showSaveFailure(credentialStoreFailure)
            }
        }

        /** Only a new server can turn into an update. Editing one saved server so it matches another stays an error. */
        private suspend fun saveConflictFor(duplicate: DuplicateConnectionProfileException): ConnectionSaveConflict? {
            if (_uiState.value.profileId.isNotBlank()) return null
            val existing =
                connectionSessionCoordinator.listProfiles().firstOrNull { it.id == duplicate.conflictingId }
                    ?: return null
            return ConnectionSaveConflict(
                profileId = existing.id,
                displayName = existing.displayName,
                savedName = existing.name,
            )
        }

        /** "Update": writes the new sign-in and addresses into the saved server and makes it active. */
        fun confirmSaveConflict() {
            val conflict = _uiState.value.saveConflict ?: return
            val onSaved = pendingConflictSaved
            pendingConflictSaved = null
            val draft = draftProfile()
            val profile =
                draft.copy(
                    id = conflict.profileId,
                    name = draft.name.takeIf { it.isNotBlank() } ?: conflict.savedName,
                )
            _uiState.value = _uiState.value.copy(saveConflict = null, state = ConnectionSetupState.Saving)
            viewModelScope.launch {
                try {
                    connectionSessionCoordinator.saveProfileAndActivate(profile, detectedProtocol)
                    _uiState.value = _uiState.value.copy(state = ConnectionSetupState.Idle)
                    onSaved?.invoke()
                } catch (_: DuplicateConnectionProfileException) {
                    showSaveFailure(UiText.resource(R.string.connection_error_duplicate_profile))
                } catch (_: SecureCredentialStoreException) {
                    showSaveFailure(credentialStoreFailure)
                }
            }
        }

        /** "Cancel": the saved server stays as it was; the form keeps what was entered. */
        fun dismissSaveConflict() {
            pendingConflictSaved = null
            _uiState.value = _uiState.value.copy(saveConflict = null)
        }

        private fun showError(text: UiText) {
            _uiState.value = _uiState.value.copy(snackbar = ConnectionSetupSnackbar(text))
        }

        fun removeConnection(onRemoved: () -> Unit) {
            val id = _uiState.value.profileId
            if (id.isBlank()) return
            viewModelScope.launch {
                connectionSessionCoordinator.removeProfile(id)
                onRemoved()
            }
        }

        private fun draftProfile(): ConnectionProfile =
            ConnectionProfile(
                baseUrl = _uiState.value.baseUrl,
                username = ConnectionProfileIdentity.normalizeUsername(_uiState.value.username),
                password = _uiState.value.password,
                serverProtocol =
                    detectedProtocol
                        ?: savedProtocol.takeIf { _uiState.value.connectionUnchanged },
                id = _uiState.value.profileId,
                name = _uiState.value.name,
                serverUrls = ConnectionProfileIdentity.normalizeServerUrls(_uiState.value.serverUrls),
            )

        private fun draftConnection(baseUrl: String = _uiState.value.baseUrl): ServerConnection =
            ServerConnection.fromProfile(draftProfile().copy(baseUrl = baseUrl))

        companion object {
            val QrScanFailureMessage: UiText = UiText.resource(R.string.connection_error_qr_scan_failed)

            /**
             * The credential store's own message. Its wording differs per platform (iOS adds the
             * Keychain status), so it stays in the domain error for now instead of a shared key.
             */
            private val credentialStoreFailure: UiText = UiText.verbatim(SecureCredentialStoreException.USER_MESSAGE)

            fun hostIsBlank(baseUrl: String): Boolean {
                val trimmed = baseUrl.trim()
                if (trimmed.isEmpty()) return true
                // Scheme-only values from the address input (e.g. "http://")
                val withoutScheme =
                    trimmed
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .trim('/')
                return withoutScheme.isEmpty()
            }
        }
    }
