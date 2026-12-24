import Foundation
import Observation

enum ConnectionSetupState: Equatable {
    case idle
    case connecting
    case saving
}

enum ConnectionSetupMode: Equatable {
    case first
    case add
    case edit
}

enum ConnectionCredentialSegment: Equatable {
    case password
    case pairingCode
}

enum ConnectionSetupEntry: Equatable {
    case instructions
    case manual
}

/// Add server asks for one thing at a time (#1350). Sign-in shows only when the server asks for it.
enum ConnectionAddStep: Equatable {
    case address
    case signIn
    case details
}

/// Edit server keeps a saved server's details apart from its connection (#1350).
enum ConnectionEditTab: Hashable {
    case details
    case connection
}

/// Choices #1350 left open. Change them here.
enum ConnectionSetupDefaults {
    /// The tab Edit server opens on.
    static let editOpeningTab: ConnectionEditTab = .details
}

enum ConnectionAddressRecovery: Equatable {
    case unreachable
    case unauthorized

    var message: OpenCodeText {
        switch self {
        case .unreachable:
            "connection.setup.pair_again.unreachable"
        case .unauthorized:
            "connection.setup.pair_again.unauthorized"
        }
    }
}

private enum ConnectFailureOrigin {
    case manual
    case scannedQr
}

/// A new server that matches one already saved. Saving can update the saved one instead.
struct ConnectionSaveConflict: Equatable {
    var profileId: String
    var displayName: String
    /// The saved name, kept when the form's name is blank.
    var savedName: String
}

struct ConnectionSetupAddressRow: Identifiable, Equatable {
    var url: String
    var title: OpenCodeText
    /// Host, verbatim; or "host · not reachable".
    var subtitle: OpenCodeText
    var badge: OpenCodeText
    var dimmed: Bool
    var isCurrent: Bool

    var id: String { url }
}

@MainActor
@Observable
final class ConnectionSetupViewModel {
    static var qrScanFailureMessage: String {
        String(
            localized: "connection.error.qr_scan_failed",
            defaultValue: "QR didn't connect. OpenCode 2's pairing API is still changing, so a scan can fail while this app is working. Enter the host and connect. Password is optional. A pairing code works too."
        )
    }

    static func savedAddressesHint(for urls: [String]) -> OpenCodeText {
        let kinds = urls.map { savedAddressKind(for: $0) }
        if !kinds.isEmpty, kinds.allSatisfy({ $0 == .tunnel }) {
            return "connection.setup.addresses.hint_tunnel_only"
        }
        if kinds.contains(.tailscale), kinds.contains(.local), !kinds.contains(.tunnel) {
            return "connection.setup.addresses.hint_tailscale_fallback"
        }
        return "connection.setup.addresses.hint_default"
    }

    static func savedAddressTitle(for url: String) -> OpenCodeText {
        switch savedAddressKind(for: url) {
        case .tailscale:
            "connection.setup.address.tailscale"
        case .tunnel:
            "connection.setup.address.remote_tunnel"
        case .local:
            "connection.setup.address.local_network"
        }
    }

    /// Body of the "Connection isn't encrypted" warning. Hosts are server content and stay verbatim.
    static func cleartextWarningMessage(hosts: [String]) -> OpenCodeText {
        guard !hosts.isEmpty else { return "connection.cleartext.message_this_address" }
        if hosts.count == 1 {
            let host = hosts[0]
            return OpenCodeText(LocalizedStringResource(
                "connection.cleartext.message_one_host",
                defaultValue: "\(host) uses plain http outside your local network or Tailscale. Your server password and everything in your sessions would travel unencrypted. Prefer https, a VPN, or a tunnel."
            ))
        }
        let joined = hosts.joined(separator: ", ")
        return OpenCodeText(LocalizedStringResource(
            "connection.cleartext.message_hosts",
            defaultValue: "\(joined) use plain http outside your local network or Tailscale. Your server password and everything in your sessions would travel unencrypted. Prefer https, a VPN, or a tunnel."
        ))
    }

    /// Probe failure as a field's error message.
    static func probeFailureText(_ error: ServerProbeError) -> OpenCodeText {
        switch error {
        case let .http(statusCode, _) where statusCode == 401 || statusCode == 403:
            "connection.error.auth_failed"
        case .unhealthy:
            "connection.error.unhealthy"
        case .transport, .http:
            "connection.error.unreachable"
        }
    }

    /// Probe failure shown to the user.
    static func probeFailureMessage(_ error: ServerProbeError) -> String {
        switch error {
        case let .http(statusCode, _) where statusCode == 401 || statusCode == 403:
            String(localized: "connection.error.auth_failed", defaultValue: "Authentication failed")
        case .unhealthy:
            String(localized: "connection.error.unhealthy", defaultValue: "Server reported unhealthy")
        case .transport, .http:
            String(localized: "connection.error.unreachable", defaultValue: "Unable to reach the server")
        }
    }

    private enum SavedAddressKind {
        case tailscale
        case tunnel
        case local
    }

    private static func savedAddressKind(for url: String) -> SavedAddressKind {
        if PairingQRPayload.isTailscaleURL(url) { return .tailscale }
        if PairingQRPayload.isOpenTunnelURL(url) { return .tunnel }
        return .local
    }

    var name = ""
    var baseURL = "" {
        didSet {
            guard baseURL != oldValue, !suppressServerURLClear else { return }
            hostError = nil
            if !isEdit,
               ConnectionProfileIdentity.normalizeBaseURL(baseURL) != ConnectionProfileIdentity.normalizeBaseURL(oldValue)
            {
                // A sign-in typed for one host is not sent to another. Edit server keeps its saved one.
                if !password.isEmpty { password = "" }
                if !pairingCode.isEmpty { pairingCode = "" }
                passwordError = nil
            }
            if state == .connecting {
                // The check in flight is for the old address: drop it, so its late answer cannot
                // land on the new one.
                probeAttempt += 1
                state = .idle
            }
            systemBaseURL = nil
            leaveQRMode()
        }
    }
    private(set) var serverURLs: [String] = []
    var username = ConnectionProfile.formDefaults.username {
        didSet {
            if username != oldValue { passwordError = nil }
        }
    }
    var password = ConnectionProfile.formDefaults.password {
        didSet {
            if password != oldValue { passwordError = nil }
            if !password.isEmpty {
                pendingPairingCode = nil
            }
        }
    }
    /// Where Add server's host form is. Unused while editing.
    private(set) var addStep: ConnectionAddStep = .address
    /// The Edit server tab on screen. Unused while adding.
    private(set) var editTab: ConnectionEditTab = ConnectionSetupDefaults.editOpeningTab
    /// Shown under the address field: no host, or a host that did not answer.
    private(set) var hostError: OpenCodeText?
    /// Shown under the password field: the server rejected the sign-in.
    private(set) var passwordError: OpenCodeText?
    /// What the saved server answered as, for the "Connected" row of the name and icon step.
    private(set) var connectedProtocol: ServerProtocol?
    /// The name the profile was last saved with, so Done on the name step saves only a change.
    private var savedName = ""
    var pairingCode = ""
    private(set) var credentialSegment: ConnectionCredentialSegment = .password
    private(set) var state: ConnectionSetupState = .idle
    private(set) var mode: ConnectionSetupMode = .first
    private(set) var profileId = ""
    private(set) var requestPasswordFocus = false
    private(set) var snackbar: OpenCodeSnackbarMessage?
    private(set) var entry: ConnectionSetupEntry = .instructions
    private(set) var addressRecovery: ConnectionAddressRecovery?
    private(set) var saveConflict: ConnectionSaveConflict?

    private let connectionProbeService: ConnectionProbing
    private let connectionSessionCoordinator: ConnectionSessionCoordinator
    private let pairingCodeRedeemer: any PairingCodeRedeeming
    private var detectedProtocol: ServerProtocol?
    private var savedBaseURL = ""
    private var savedUsername = ""
    private var savedPassword = ""
    private var savedProtocol: ServerProtocol?
    private var isEditingExistingProfile = false
    private var pendingPairingCode: String?
    private var scannedQrPassword = ""
    /// Set after a scanned QR has been probed and, when it carries a code, redeemed.
    /// Save then stores the profile without spending the code again.
    private(set) var qrPairingReady = false
    /// Camera scan still pairing. A saved address list is not a scan.
    private var qrScanPending = false
    /// Paste applied an address list that this session has not saved yet.
    private var pastedConnectLinkUnconfirmed = false
    /// The link text a pasted connect link replaced, so Cancel on the cleartext warning can put it back.
    private var pastedConnectLinkText: String?
    /// Untrusted `http` hosts waiting for the user's "Connect anyway". `nil` when no warning shows.
    private(set) var cleartextWarningHosts: [String]?
    private var acknowledgedCleartextHosts: Set<String> = []
    private var pendingCleartextResume: (() async -> Bool)?
    private var pairedProtocol: ServerProtocol?
    private var addressProbeFinished = false
    private var unreachableAddresses = Set<String>()
    private var suppressServerURLClear = false
    /// Counts server checks, so an answer for a superseded check is ignored. Leaving counts too.
    private var probeAttempt = 0
    /// A save or removal that was already running finished after the screen closed: the server
    /// lists are out of date.
    private(set) var changedAfterLeaving = false
    /// Base URL written by QR apply, profile load, or address choice. The view
    /// change handler must not treat that write as the user editing the host.
    private var systemBaseURL: String?

    init(
        connectionProbeService: ConnectionProbing,
        connectionSessionCoordinator: ConnectionSessionCoordinator,
        pairingCodeRedeemer: any PairingCodeRedeeming = PairingCodeRedeemer(),
        initialProfile: ConnectionProfile? = nil,
        mode: ConnectionSetupMode = .first
    ) {
        self.connectionProbeService = connectionProbeService
        self.connectionSessionCoordinator = connectionSessionCoordinator
        self.pairingCodeRedeemer = pairingCodeRedeemer
        configure(initialProfile: initialProfile, mode: mode)
    }

    var usesQRLayout: Bool { !serverURLs.isEmpty }

    var showsInstructionEssay: Bool { entry == .instructions && !usesQRLayout }

    var showsManualForm: Bool { entry == .manual && !usesQRLayout }

    var savedAddressRows: [ConnectionSetupAddressRow] {
        let chosen = ConnectionProfileIdentity.normalizeBaseURL(baseURL)
        return serverURLs.map { url in
            let normalized = ConnectionProfileIdentity.normalizeBaseURL(url)
            let unreachable = addressProbeFinished && unreachableAddresses.contains(normalized)
            let isCurrent = addressProbeFinished && normalized == chosen && !unreachable
            let label = ConnectionProfileIdentity.hostLabel(normalized)
            let subtitle: OpenCodeText = unreachable
                ? OpenCodeText(LocalizedStringResource(
                    "connection.setup.address.not_reachable",
                    defaultValue: "\(label) · not reachable"
                ))
                : .verbatim(label)
            let badge: OpenCodeText = isCurrent ? "connection.setup.address.using_now" : "connection.setup.address.saved"
            return ConnectionSetupAddressRow(
                url: normalized,
                title: Self.savedAddressTitle(for: normalized),
                subtitle: subtitle,
                badge: badge,
                dimmed: unreachable,
                isCurrent: isCurrent
            )
        }
    }

    func configure(initialProfile: ConnectionProfile?, mode: ConnectionSetupMode = .first) {
        self.mode = mode
        isEditingExistingProfile = initialProfile != nil && mode == .edit
        pendingPairingCode = nil
        scannedQrPassword = ""
        pairingCode = ""
        credentialSegment = .password
        qrPairingReady = false
        qrScanPending = false
        pastedConnectLinkUnconfirmed = false
        pastedConnectLinkText = nil
        cleartextWarningHosts = nil
        acknowledgedCleartextHosts = []
        pendingCleartextResume = nil
        saveConflict = nil
        pairedProtocol = nil
        detectedProtocol = nil
        state = .idle
        requestPasswordFocus = false
        snackbar = nil
        addressRecovery = nil
        addressProbeFinished = false
        unreachableAddresses = []
        addStep = .address
        editTab = ConnectionSetupDefaults.editOpeningTab
        hostError = nil
        passwordError = nil
        connectedProtocol = nil
        savedName = mode == .edit ? (initialProfile?.name ?? "") : ""
        entry = isEditingExistingProfile ? .manual : .instructions
        if let initialProfile, mode == .edit {
            name = initialProfile.name
            setBaseURLFromSystem(initialProfile.baseURL)
            serverURLs = ConnectionProfileIdentity.normalizedAddressList(initialProfile.serverURLs)
            username = initialProfile.username
            password = initialProfile.password
            profileId = initialProfile.id
            detectedProtocol = initialProfile.serverProtocol
            savedBaseURL = initialProfile.baseURL
            savedUsername = initialProfile.username
            savedPassword = initialProfile.password
            savedProtocol = initialProfile.serverProtocol
        } else {
            name = ""
            setBaseURLFromSystem(ConnectionProfile.formDefaults.baseURL)
            serverURLs = []
            username = ConnectionProfile.formDefaults.username
            password = ConnectionProfile.formDefaults.password
            profileId = ""
            savedBaseURL = ""
            savedUsername = ""
            savedPassword = ""
            savedProtocol = nil
        }
    }

    var screenTitle: OpenCodeText {
        switch mode {
        case .first: "connection.setup.title.first"
        case .add: "connection.setup.title.add"
        case .edit: "connection.setup.title.edit"
        }
    }

    var isEdit: Bool { mode == .edit }

    /// Add server's saved profile is waiting for its optional name and icon.
    var showsAddDetails: Bool { !isEdit && addStep == .details }

    /// One of Add server's host-form steps is on screen: address, or sign-in.
    var showsAddStepForm: Bool { !isEdit && !showsAddDetails && showsManualForm }

    /// Edit server's Details tab is on screen.
    var showsEditDetails: Bool { isEdit && editTab == .details }

    /// The step name under the top bar title. `nil` on the entry screen, a QR address list, and Edit.
    var stepSubtitle: OpenCodeText? {
        if showsAddDetails { return "connection.setup.step.details" }
        guard showsAddStepForm else { return nil }
        return addStep == .signIn ? "connection.setup.step.sign_in" : "connection.setup.step.address"
    }

    /// "host needs a sign-in." The host is server content and stays verbatim.
    var signInNotice: OpenCodeText {
        let host = ConnectionProfileIdentity.hostLabel(baseURL)
        return OpenCodeText(LocalizedStringResource(
            "connection.setup.needs_sign_in",
            defaultValue: "\(host) needs a sign-in."
        ))
    }

    /// "host · API v2" under "Connected".
    var connectedDetail: OpenCodeText {
        let host = ConnectionProfileIdentity.hostLabel(baseURL)
        guard let version = connectedProtocol?.wireValue else { return .verbatim(host) }
        return OpenCodeText(LocalizedStringResource(
            "connection.setup.connected_detail",
            defaultValue: "\(host) · API \(version)"
        ))
    }

    /// The one primary action of Edit server's Details tab and of the name and icon step.
    var detailsActionLabel: OpenCodeText {
        if isBusy { return "connection.setup.action.saving" }
        return isEdit ? "connection.setup.action.save" : "common.done"
    }

    var primaryActionLabel: OpenCodeText {
        if showsAddDetails { return detailsActionLabel }
        if addressRecovery != nil {
            switch state {
            case .connecting:
                return mode == .edit ? "connection.setup.action.saving" : "connection.setup.action.connecting"
            case .saving:
                return "connection.setup.action.saving"
            case .idle:
                return "connection.setup.action.scan_new_qr"
            }
        }
        if showsInstructionEssay {
            return "connection.setup.action.scan_qr"
        }
        if isEdit {
            return isBusy ? "connection.setup.action.saving" : "connection.setup.action.save"
        }
        // A scanned QR pairs first and saves on its own button.
        if qrScanPending || qrPairingReady {
            switch state {
            case .connecting: return "connection.setup.action.connecting"
            case .saving: return "connection.setup.action.saving"
            case .idle: return "connection.setup.action.save"
            }
        }
        if addStep == .signIn {
            return isBusy ? "connection.setup.action.connecting" : "connection.setup.action.connect"
        }
        return isBusy ? "connection.setup.action.checking" : "connection.setup.action.continue"
    }

    /// A camera scan hides Save until pairing succeeds. Editing a saved QR profile, and a failed paste, keep the button.
    var showsPrimaryAction: Bool {
        if qrScanPending, !isBusy, !qrPairingReady { return false }
        return true
    }

    var canRemove: Bool {
        mode == .edit && !profileId.isEmpty
    }

    /// The saved profile whose Icon row shows: on Edit server's Details tab and on the name and
    /// icon step. nil until the server is saved.
    var iconProfileID: String? {
        guard showsEditDetails || showsAddDetails, !profileId.isEmpty else { return nil }
        return profileId
    }

    /// The saved profile whose Notifications setting this screen shows (#1171); nil while adding.
    var notificationsProfileID: String? {
        canRemove ? profileId : nil
    }

    var connectionUnchanged: Bool {
        isEditingExistingProfile &&
            ConnectionProfileIdentity.normalizeBaseURL(baseURL) ==
            ConnectionProfileIdentity.normalizeBaseURL(savedBaseURL) &&
            ConnectionProfileIdentity.normalizeUsername(username) ==
            ConnectionProfileIdentity.normalizeUsername(savedUsername) &&
            password == savedPassword
    }

    var canSubmitWithoutProbe: Bool {
        connectionUnchanged
    }

    var isBusy: Bool {
        state == .connecting || state == .saving
    }

    var primaryEnabled: Bool {
        !isBusy
    }

    func onFieldChanged() {
        guard pairedProtocol == nil else { return }
        detectedProtocol = connectionUnchanged ? savedProtocol : nil
    }

    /// View hook for host edits. System writes set `systemBaseURL` so they keep `serverURLs`.
    func onBaseURLChanged() {
        if systemBaseURL == baseURL {
            systemBaseURL = nil
            onFieldChanged()
            return
        }
        systemBaseURL = nil
        leaveQRMode()
        onFieldChanged()
    }

    func selectCredentialSegment(_ segment: ConnectionCredentialSegment) {
        credentialSegment = segment
        hostError = nil
        passwordError = nil
    }

    func selectEditTab(_ tab: ConnectionEditTab) {
        editTab = tab
    }

    /// Both manual entries open the address step; the sign-in step then starts on the segment.
    func showPairingCodeForm() {
        entry = .manual
        addStep = .address
        selectCredentialSegment(.pairingCode)
    }

    func showHostPasswordForm() {
        entry = .manual
        addStep = .address
        selectCredentialSegment(.password)
    }

    func showScanInstructions() {
        guard !usesQRLayout else { return }
        entry = .instructions
        addStep = .address
        hostError = nil
        passwordError = nil
    }

    /// Back inside Add server: sign-in returns to the address, the address to the entry screen.
    /// Returns false when the screen itself should close: Edit, the entry screen, a QR address
    /// list, work in flight, and the name and icon step, whose server is already saved. Closing
    /// abandons a check in flight.
    func navigateBack() -> Bool {
        guard showsAddStepForm, !isBusy else {
            abandonWork(trigger: "back")
            return false
        }
        switch addStep {
        case .signIn:
            logStep(.address, trigger: "back")
            addStep = .address
        case .address:
            DiagnosticLog.info(.connection, "server setup step step=entry trigger=back")
            entry = .instructions
        case .details:
            return false
        }
        hostError = nil
        passwordError = nil
        snackbar = nil
        return true
    }

    /// The screen closes: a check in flight is dropped. A save or removal that already started
    /// finishes, but no longer touches the form or closes a screen.
    func abandonWork(trigger: String) {
        probeAttempt += 1
        pendingCleartextResume = nil
        if state == .connecting {
            DiagnosticLog.info(.connection, "server setup check cancelled trigger=\(trigger)")
        }
        state = .idle
    }

    private func noteChangedAfterLeaving() {
        DiagnosticLog.info(.connection, "server setup change finished after leaving")
        changedAfterLeaving = true
    }

    private func logStep(_ step: ConnectionAddStep, trigger: String) {
        let name = switch step {
        case .address: "address"
        case .signIn: "sign-in"
        case .details: "details"
        }
        DiagnosticLog.info(.connection, "server setup step step=\(name) trigger=\(trigger)")
    }

    func consumePasswordFocusRequest() {
        requestPasswordFocus = false
    }

    func consumeSnackbar() {
        snackbar = nil
    }

    func applyPairingQR(_ raw: String) async {
        switch PairingQRPayload.parse(raw) {
        case let .success(credentials):
            apply(credentials)
            pastedConnectLinkUnconfirmed = false
            qrScanPending = true
            logConnectionAction(
                ProductAnalytics.Action.connectionPairingQRScan,
                outcome: ProductAnalytics.Outcome.success
            )
            await completeScannedPairing()
        case .failure(.invalidPayload):
            snackbar = OpenCodeSnackbarMessage(
                text: String(localized: "connection.error.invalid_qr", defaultValue: "This isn't an OpenCode 2 pairing QR"),
                variant: .error
            )
            logConnectionAction(
                ProductAnalytics.Action.connectionPairingQRScan,
                outcome: ProductAnalytics.Outcome.failure
            )
        case .failure(.noReachableURL):
            snackbar = OpenCodeSnackbarMessage(
                text: String(localized: "connection.error.localhost_qr", defaultValue: "That QR only has a localhost address"),
                variant: .error
            )
            logConnectionAction(
                ProductAnalytics.Action.connectionPairingQRScan,
                outcome: ProductAnalytics.Outcome.failure
            )
        }
    }

    func pairingQRCameraDenied() {
        snackbar = OpenCodeSnackbarMessage(
            text: String(
                localized: "connection.error.camera_denied",
                defaultValue: "Allow camera access to scan the pairing QR"
            ),
            variant: .error
        )
    }

    func pairingQRCameraUnavailable() {
        snackbar = OpenCodeSnackbarMessage(
            text: String(localized: "connection.error.camera_unavailable", defaultValue: "Camera isn't available on this device"),
            variant: .error
        )
    }

    /// Primary CTA: rename-only Save skips probe; otherwise probe then save.
    @discardableResult
    func submit() async -> Bool {
        guard !isBusy else { return false }
        if showsAddDetails {
            return await finishAddDetails()
        }
        if qrScanPending, !qrPairingReady {
            return false
        }
        if qrPairingReady {
            return await persist()
        }
        hostError = nil
        passwordError = nil
        if Self.hostIsBlank(baseURL) {
            showConnectionTab(trigger: "save-failed")
            hostError = "connection.error.enter_host"
            // The address field is on the host form, not on the scan instructions.
            if !usesQRLayout { entry = .manual }
            return false
        }
        let adoptedLink = adoptPastedConnectLink()
        return await connectAndSave(adoptedLink: adoptedLink)
    }

    /// Everything after the pasted-link adoption, so the cleartext warning can resume here.
    private func connectAndSave(adoptedLink: Bool) async -> Bool {
        let resume: () async -> Bool = { [weak self] in
            await self?.connectAndSave(adoptedLink: adoptedLink) ?? false
        }
        if adoptedLink {
            if let code = pendingPairingCode, !code.isEmpty, password.isEmpty {
                if requiresCleartextConfirmation(resume: resume) { return false }
                return await redeemThenSave(code: code)
            }
            if canSubmitWithoutProbe {
                return await persist()
            }
            if requiresCleartextConfirmation(resume: resume) { return false }
            return await probeThenSave()
        }
        if !isEdit, addStep == .address {
            if requiresCleartextConfirmation(resume: resume) { return false }
            return await probeAddressStep()
        }
        switch credentialSegment {
        case .password:
            if canSubmitWithoutProbe {
                return await persist()
            }
            if requiresCleartextConfirmation(resume: resume) { return false }
            return await probeThenSave()
        case .pairingCode:
            let code = pairingCode.trimmingCharacters(in: .whitespacesAndNewlines)
            if code.isEmpty {
                // Edit server's Save covers both tabs: an untouched connection saves the
                // details even when the hidden tab sits on an empty Pairing code.
                if isEdit, canSubmitWithoutProbe {
                    return await persist()
                }
                showConnectionTab(trigger: "save-failed")
                snackbar = OpenCodeSnackbarMessage(
                    text: String(localized: "connection.error.enter_pairing_code", defaultValue: "Enter a pairing code"),
                    variant: .error
                )
                return false
            }
            // Typed codes redeem for user opencode. The username field is hidden here.
            username = ConnectionProfile.formDefaults.username
            if requiresCleartextConfirmation(resume: resume) { return false }
            return await redeemThenSave(code: code)
        }
    }

    /// Shows the "not encrypted" warning when any address about to be contacted is plain `http`
    /// outside loopback, private, or Tailscale ranges. Nothing (password, pairing code, probe)
    /// is sent until the user confirms; `resume` continues where the caller stopped.
    private func requiresCleartextConfirmation(resume: @escaping () async -> Bool) -> Bool {
        let hosts = CleartextPolicy.untrustedCleartextHosts(in: urlsToProbe())
            .filter { !acknowledgedCleartextHosts.contains($0) }
        guard !hosts.isEmpty else { return false }
        cleartextWarningHosts = hosts
        pendingCleartextResume = resume
        state = .idle
        snackbar = nil
        return true
    }

    var cleartextWarningMessage: OpenCodeText {
        Self.cleartextWarningMessage(hosts: cleartextWarningHosts ?? [])
    }

    /// "Connect anyway": remembers the hosts for this screen and continues the interrupted action.
    func confirmCleartextWarning() async -> Bool {
        guard let hosts = cleartextWarningHosts, let resume = pendingCleartextResume else { return false }
        acknowledgedCleartextHosts.formUnion(hosts)
        cleartextWarningHosts = nil
        pendingCleartextResume = nil
        return await resume()
    }

    /// "Cancel": nothing was sent. A scan that was waiting goes back to the host form; a pasted
    /// connect link goes back into the host field so Connect redeems its pairing code again.
    func dismissCleartextWarning() {
        cleartextWarningHosts = nil
        pendingCleartextResume = nil
        if pastedConnectLinkUnconfirmed, let pastedLink = pastedConnectLinkText {
            discardUnconfirmedPastedLayout()
            setBaseURLFromSystem(pastedLink)
            onFieldChanged()
            return
        }
        if qrScanPending {
            qrScanPending = false
            leaveQRMode()
        }
    }

    /// Add server's address step: one probe with no password. A server without one is saved at
    /// once; `401`/`403` opens the sign-in step instead of failing. The password field is not on
    /// screen yet, so whatever it holds is never sent from here.
    private func probeAddressStep() async -> Bool {
        state = .connecting
        snackbar = nil
        probeAttempt += 1
        let attempt = probeAttempt
        DiagnosticLog.info(.connection, "server setup address probe start")
        let resolution = await resolveAddresses(urlsToProbe(), password: "")
        guard attempt == probeAttempt else { return false }
        noteAddressProbe(resolution)
        if let winner = resolution.chosen, let detected = resolution.reachableProtocol {
            DiagnosticLog.info(
                .connection,
                "server setup address probe success protocol=\(detected.wireValue) auth=none"
            )
            addressRecovery = nil
            detectedProtocol = detected
            if ConnectionProfileIdentity.normalizeBaseURL(winner) !=
                ConnectionProfileIdentity.normalizeBaseURL(baseURL)
            {
                setBaseURLFromSystem(winner)
            }
            // The server asked for nothing, so nothing is stored for it.
            password = ""
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.success
            )
            return await persist()
        }
        detectedProtocol = nil
        let failure = resolution.failure ?? .transport("Unable to reach the server")
        if isUnauthorized(failure) {
            DiagnosticLog.info(.connection, "server setup address probe rejected next=sign-in")
            logStep(.signIn, trigger: "auth-required")
            state = .idle
            addStep = .signIn
            hostError = nil
            passwordError = nil
            return false
        }
        handleProbeFailure(failure, origin: .manual, resolution: resolution)
        logConnectionAction(
            ProductAnalytics.Action.connectionTest,
            outcome: ProductAnalytics.Outcome.failure
        )
        return false
    }

    private func probeThenSave(
        persistOnSuccess: Bool = true,
        origin: ConnectFailureOrigin = .manual
    ) async -> Bool {
        state = .connecting
        snackbar = nil
        probeAttempt += 1
        let attempt = probeAttempt
        // Unauthenticated sweep first; the password then goes to the one chosen host.
        let resolution = await resolveAddresses(urlsToProbe(), password: password)
        guard attempt == probeAttempt else { return false }
        noteAddressProbe(resolution)
        if let winner = resolution.chosen, let detected = resolution.reachableProtocol {
            addressRecovery = nil
            detectedProtocol = detected
            if ConnectionProfileIdentity.normalizeBaseURL(winner) !=
                ConnectionProfileIdentity.normalizeBaseURL(baseURL)
            {
                setBaseURLFromSystem(winner)
            }
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.success
            )
            if persistOnSuccess {
                return await persist()
            }
            markQrPaired(detected)
            return true
        }
        detectedProtocol = nil
        handleProbeFailure(
            resolution.failure ?? .transport("Unable to reach the server"),
            origin: origin,
            resolution: resolution
        )
        logConnectionAction(
            ProductAnalytics.Action.connectionTest,
            outcome: ProductAnalytics.Outcome.failure
        )
        return false
    }

    /// Unauthenticated reachability, then one redeem against the host that answered.
    private func redeemThenSave(
        code: String,
        persistOnSuccess: Bool = true,
        origin: ConnectFailureOrigin = .manual
    ) async -> Bool {
        state = .connecting
        snackbar = nil
        probeAttempt += 1
        let attempt = probeAttempt
        // No password yet: the sweep is unauthenticated and the code is redeemed on one host only.
        let resolution = await resolveAddresses(urlsToProbe(), password: "")
        guard attempt == probeAttempt else { return false }
        noteAddressProbe(resolution)
        guard let winner = resolution.chosen else {
            detectedProtocol = nil
            handleProbeFailure(
                .transport("Unable to reach the server"),
                origin: origin,
                resolution: resolution
            )
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        }
        if ConnectionProfileIdentity.normalizeBaseURL(winner) !=
            ConnectionProfileIdentity.normalizeBaseURL(baseURL)
        {
            setBaseURLFromSystem(winner)
        }
        let token: String
        do {
            token = try await pairingCodeRedeemer.redeem(baseURL: winner, code: code)
        } catch let error as PairingCodeRedeemError {
            guard attempt == probeAttempt else { return false }
            detectedProtocol = nil
            switch error {
            case .expired:
                if origin == .scannedQr {
                    presentScannedQrFailure()
                } else {
                    discardUnconfirmedPastedLayout()
                    showConnectionTab(trigger: "save-failed")
                    pendingPairingCode = nil
                    addressRecovery = nil
                    state = .idle
                    snackbar = OpenCodeSnackbarMessage(
                        text: String(
                            localized: "connection.error.pairing_link_expired",
                            defaultValue: "This pairing link expired or was already used"
                        ),
                        variant: .error
                    )
                }
            case .unreachable:
                handleProbeFailure(.transport("Unable to reach the server"), origin: origin)
            }
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        } catch {
            guard attempt == probeAttempt else { return false }
            detectedProtocol = nil
            handleProbeFailure(.transport("Unable to reach the server"), origin: origin)
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        }
        guard attempt == probeAttempt else { return false }
        password = token
        do {
            guard let connection = draftConnection(baseURL: winner) else {
                throw ServerProbeError.transport("Invalid server address")
            }
            let detected = try await connectionProbeService.patient().probe(connection: connection)
            guard attempt == probeAttempt else { return false }
            addressRecovery = nil
            detectedProtocol = detected
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.success
            )
            if persistOnSuccess {
                return await persist()
            }
            markQrPaired(detected)
            return true
        } catch let error as ServerProbeError {
            guard attempt == probeAttempt else { return false }
            detectedProtocol = nil
            handleProbeFailure(error, origin: origin)
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        } catch {
            guard attempt == probeAttempt else { return false }
            detectedProtocol = nil
            handleProbeFailure(.transport("Unable to reach the server"), origin: origin)
            logConnectionAction(
                ProductAnalytics.Action.connectionTest,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        }
    }

    private func adoptPastedConnectLink() -> Bool {
        let trimmed = baseURL.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !trimmed.hasPrefix("{") else { return false }
        guard case let .success(credentials) = PairingQRPayload.parse(trimmed),
              let code = credentials.code,
              !code.isEmpty
        else { return false }
        pastedConnectLinkText = baseURL
        apply(credentials)
        pastedConnectLinkUnconfirmed = true
        return true
    }

    private func apply(_ credentials: PairingQRCredentials) {
        setBaseURLFromSystem(credentials.baseURL)
        serverURLs = ConnectionProfileIdentity.normalizedAddressList(credentials.urls)
        addressProbeFinished = false
        unreachableAddresses = []
        addressRecovery = nil
        qrPairingReady = false
        pairedProtocol = nil
        scannedQrPassword = credentials.password
        username = credentials.username
        password = credentials.password
        if let code = credentials.code, !code.isEmpty {
            pendingPairingCode = code
        } else {
            pendingPairingCode = nil
        }
        snackbar = nil
        onFieldChanged()
    }

    private func resolveAddresses(
        _ urls: [String],
        password: String
    ) async -> ServerAddressProbe.Resolution {
        await ServerAddressProbe.resolve(
            urls: urls,
            username: username,
            password: password,
            currentBaseURL: baseURL,
            probing: connectionProbeService,
            chosenHostProbing: connectionProbeService.patient()
        )
    }

    private func noteAddressProbe(_ resolution: ServerAddressProbe.Resolution) {
        unreachableAddresses = resolution.unreachable
        addressProbeFinished = true
    }

    private func urlsToProbe() -> [String] {
        let saved = ConnectionProfileIdentity.normalizedAddressList(serverURLs)
        let current = ConnectionProfileIdentity.normalizeBaseURL(baseURL)
        if saved.isEmpty {
            return current.isEmpty ? [] : [current]
        }
        if current.isEmpty || saved.contains(current) {
            return saved
        }
        return ConnectionProfileIdentity.normalizedAddressList([current] + saved)
    }

    private func setBaseURLFromSystem(_ url: String) {
        systemBaseURL = url
        guard baseURL != url else { return }
        suppressServerURLClear = true
        baseURL = url
        suppressServerURLClear = false
    }

    private func leaveQRMode() {
        guard !serverURLs.isEmpty else { return }
        serverURLs = []
        unreachableAddresses = []
        addressProbeFinished = false
        addressRecovery = nil
        pendingPairingCode = nil
        qrPairingReady = false
        qrScanPending = false
        pastedConnectLinkUnconfirmed = false
        pairedProtocol = nil
        password = ""
        credentialSegment = .password
        entry = .manual
    }

    /// Probe every saved address and redeem a pairing code. Does not store the profile.
    private func completeScannedPairing() async {
        let resume: () async -> Bool = { [weak self] in
            await self?.completeScannedPairing()
            return false
        }
        if requiresCleartextConfirmation(resume: resume) { return }
        if let code = pendingPairingCode, !code.isEmpty, password.isEmpty {
            _ = await redeemThenSave(code: code, persistOnSuccess: false, origin: .scannedQr)
            return
        }
        _ = await probeThenSave(persistOnSuccess: false, origin: .scannedQr)
    }

    private func markQrPaired(_ detected: ServerProtocol) {
        pairedProtocol = detected
        detectedProtocol = detected
        pendingPairingCode = nil
        qrPairingReady = true
        qrScanPending = false
        state = .idle
    }

    private func discardUnconfirmedPastedLayout() {
        guard pastedConnectLinkUnconfirmed else { return }
        pastedConnectLinkUnconfirmed = false
        pastedConnectLinkText = nil
        pendingPairingCode = nil
        serverURLs = []
        unreachableAddresses = []
        addressProbeFinished = false
        qrPairingReady = false
        qrScanPending = false
        pairedProtocol = nil
        entry = .manual
    }

    private func handleProbeFailure(
        _ error: ServerProbeError,
        origin: ConnectFailureOrigin = .manual,
        resolution: ServerAddressProbe.Resolution? = nil
    ) {
        if origin == .scannedQr {
            presentScannedQrFailure()
            return
        }
        let recovery: ConnectionAddressRecovery?
        if let resolution {
            recovery = savedAddressRecovery(from: resolution)
        } else {
            recovery = authRecovery(for: error)
        }
        discardUnconfirmedPastedLayout()
        if let recovery, !serverURLs.isEmpty {
            if addressRecovery == nil { showConnectionTab(trigger: "recovery") }
            addressRecovery = recovery
            requestPasswordFocus = false
            state = .idle
            snackbar = nil
            return
        }
        showConnectionTab(trigger: "save-failed")
        addressRecovery = nil
        let authFailed = error.probeStatus == .authFailed
        state = .idle
        let reason: String
        if authFailed {
            reason = "auth"
        } else if case .unhealthy = error {
            reason = "unhealthy"
        } else {
            reason = "unreachable"
        }
        DiagnosticLog.info(.connection, "server setup probe failed reason=\(reason)")
        // A saved QR address list has no host or password field to carry the message.
        if usesQRLayout {
            requestPasswordFocus = false
            snackbar = OpenCodeSnackbarMessage(text: Self.probeFailureMessage(error), variant: .error)
            return
        }
        entry = .manual
        if authFailed {
            // A rejected sign-in belongs on the sign-in step, where its fields are.
            if addStep == .address { addStep = .signIn }
            if credentialSegment == .password {
                passwordError = Self.probeFailureText(error)
                requestPasswordFocus = true
            } else {
                // The pairing-code field shows no token, so its failure stays a snackbar.
                snackbar = OpenCodeSnackbarMessage(text: Self.probeFailureMessage(error), variant: .error)
            }
            return
        }
        // The address is wrong or down: Add server goes back to the step that holds it.
        if addStep == .signIn {
            if !isEdit { logStep(.address, trigger: "unreachable") }
            addStep = .address
        }
        requestPasswordFocus = false
        hostError = Self.probeFailureText(error)
    }

    /// Edit server: a failed Save shows the Connection tab, where the failing field is.
    private func showConnectionTab(trigger: String) {
        guard isEdit, editTab != .connection else { return }
        DiagnosticLog.info(.connection, "server setup edit tab tab=connection trigger=\(trigger)")
        editTab = .connection
    }

    /// Pair again only for a saved address list. A pasted link is not saved yet.
    private func savedAddressRecovery(
        from resolution: ServerAddressProbe.Resolution
    ) -> ConnectionAddressRecovery? {
        guard !serverURLs.isEmpty, !pastedConnectLinkUnconfirmed, !resolution.answers.isEmpty else { return nil }
        if resolution.reachableProtocol != nil {
            return nil
        }
        if resolution.nothingAnswered {
            return .unreachable
        }
        return isUnauthorized(resolution.failure) ? .unauthorized : nil
    }

    private func authRecovery(for error: ServerProbeError) -> ConnectionAddressRecovery? {
        guard !serverURLs.isEmpty, !pastedConnectLinkUnconfirmed, isUnauthorized(error) else { return nil }
        return .unauthorized
    }

    private func isUnauthorized(_ error: ServerProbeError?) -> Bool {
        guard case let .http(statusCode, _)? = error else { return false }
        return statusCode == 401 || statusCode == 403
    }

    private func presentScannedQrFailure() {
        let keptPassword = scannedQrPassword
        pastedConnectLinkUnconfirmed = false
        serverURLs = []
        unreachableAddresses = []
        addressProbeFinished = false
        qrPairingReady = false
        qrScanPending = false
        pairedProtocol = nil
        credentialSegment = .password
        requestPasswordFocus = false
        addressRecovery = nil
        entry = .manual
        if password != keptPassword {
            password = keptPassword
        }
        pendingPairingCode = nil
        state = .idle
        snackbar = OpenCodeSnackbarMessage(text: Self.qrScanFailureMessage, variant: .error)
    }

    private func persist() async -> Bool {
        pastedConnectLinkUnconfirmed = false
        state = .saving
        snackbar = nil
        let attempt = probeAttempt
        // A scanned QR showed its name field before Save; the host form asks for it next.
        let asksDetailsNext = !isEdit && !showsAddDetails && !qrPairingReady
        let savingProtocol = pairedProtocol ?? detectedProtocol
        do {
            try await connectionSessionCoordinator.saveProfile(
                draftProfile(),
                serverProtocol: detectedProtocol
            )
            logConnectionAction(
                ProductAnalytics.Action.connectionSave,
                outcome: ProductAnalytics.Outcome.success
            )
            return await finishSave(asksDetailsNext: asksDetailsNext, savingProtocol: savingProtocol, attempt: attempt)
        } catch let duplicate as DuplicateConnectionProfileException {
            let conflict = await saveConflict(for: duplicate)
            guard attempt == probeAttempt else { return false }
            state = .idle
            if let conflict {
                // Adding a server that is already saved: offer to update the saved one.
                saveConflict = conflict
                return false
            }
            snackbar = OpenCodeSnackbarMessage(
                text: String(
                    localized: "connection.error.duplicate_profile",
                    defaultValue: "A server with this host and username is already saved"
                ),
                variant: .error
            )
            logConnectionAction(
                ProductAnalytics.Action.connectionSave,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        } catch {
            guard attempt == probeAttempt else { return false }
            state = .idle
            snackbar = OpenCodeSnackbarMessage(
                text: error.localizedDescription,
                variant: .error
            )
            logConnectionAction(
                ProductAnalytics.Action.connectionSave,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        }
    }

    /// After a save: Add server's host form goes on to the name and icon step; everything else
    /// closes. Returns whether the screen should close.
    private func finishSave(
        asksDetailsNext: Bool,
        savingProtocol: ServerProtocol?,
        attempt: Int,
        savedId: String? = nil
    ) async -> Bool {
        guard attempt == probeAttempt else {
            noteChangedAfterLeaving()
            return false
        }
        state = .idle
        guard asksDetailsNext else { return true }
        let profiles = await connectionSessionCoordinator.listProfiles()
        guard attempt == probeAttempt else {
            noteChangedAfterLeaving()
            return false
        }
        let draft = draftProfile()
        let saved = profiles.first { profile in
            if let savedId { return profile.id == savedId }
            return ConnectionProfileIdentity.normalizeBaseURL(profile.baseURL) ==
                ConnectionProfileIdentity.normalizeBaseURL(draft.baseURL) &&
                ConnectionProfileIdentity.normalizeUsername(profile.username) == draft.username
        }
        guard let saved else { return true }
        // From here the form edits a saved profile: Done saves a name with no further probe.
        isEditingExistingProfile = true
        profileId = saved.id
        savedBaseURL = baseURL
        savedUsername = username
        savedPassword = password
        // The protocol the save carried: a field change handler may have cleared the detected one since.
        savedProtocol = savingProtocol ?? saved.serverProtocol
        detectedProtocol = savedProtocol
        savedName = saved.name
        name = saved.name
        pairingCode = ""
        pendingPairingCode = nil
        connectedProtocol = savedProtocol
        hostError = nil
        passwordError = nil
        snackbar = nil
        DiagnosticLog.info(.connection, "server setup saved profile=\(saved.id)")
        logStep(.details, trigger: "saved")
        addStep = .details
        return false
    }

    /// Done on the name and icon step: saves a changed name with no probe, then closes.
    private func finishAddDetails() async -> Bool {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed != savedName.trimmingCharacters(in: .whitespacesAndNewlines) else {
            DiagnosticLog.info(.connection, "server setup name save skipped profile=\(profileId) reason=unchanged")
            return true
        }
        DiagnosticLog.info(.connection, "server setup name save start profile=\(profileId)")
        let saved = await persist()
        if saved {
            DiagnosticLog.info(.connection, "server setup name save success profile=\(profileId)")
        }
        return saved
    }

    /// Only a new server can turn into an update. Editing one saved server so it matches
    /// another stays an error.
    private func saveConflict(for duplicate: DuplicateConnectionProfileException) async -> ConnectionSaveConflict? {
        guard profileId.isEmpty else { return nil }
        let saved = await connectionSessionCoordinator.listProfiles()
        guard let existing = saved.first(where: { $0.id == duplicate.conflictingId }) else { return nil }
        return ConnectionSaveConflict(
            profileId: existing.id,
            displayName: existing.displayName,
            savedName: existing.name
        )
    }

    var saveConflictMessage: OpenCodeText {
        let name = saveConflict?.displayName ?? ""
        return OpenCodeText(LocalizedStringResource(
            "connection.save_conflict.message",
            defaultValue: "“\(name)” already uses this address and username. Update it with the new sign-in? Its sessions stay."
        ))
    }

    /// "Update": writes the new sign-in and addresses into the saved server and makes it active.
    func confirmSaveConflict() async -> Bool {
        guard let conflict = saveConflict else { return false }
        saveConflict = nil
        var profile = draftProfile()
        profile.id = conflict.profileId
        if profile.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            profile.name = conflict.savedName
        }
        state = .saving
        let attempt = probeAttempt
        let asksDetailsNext = !isEdit && !qrPairingReady
        let savingProtocol = pairedProtocol ?? detectedProtocol
        do {
            try await connectionSessionCoordinator.saveProfileAndActivate(profile, serverProtocol: detectedProtocol)
            logConnectionAction(
                ProductAnalytics.Action.connectionSave,
                outcome: ProductAnalytics.Outcome.success
            )
            return await finishSave(
                asksDetailsNext: asksDetailsNext,
                savingProtocol: savingProtocol,
                attempt: attempt,
                savedId: conflict.profileId
            )
        } catch {
            guard attempt == probeAttempt else { return false }
            state = .idle
            snackbar = OpenCodeSnackbarMessage(text: error.localizedDescription, variant: .error)
            logConnectionAction(
                ProductAnalytics.Action.connectionSave,
                outcome: ProductAnalytics.Outcome.failure
            )
            return false
        }
    }

    /// "Cancel": the saved server stays as it was; the form keeps what was entered.
    func dismissSaveConflict() {
        saveConflict = nil
    }

    /// Returns whether the screen should close: not when it already did.
    func removeConnection() async -> Bool {
        guard !profileId.isEmpty else { return true }
        let attempt = probeAttempt
        await connectionSessionCoordinator.removeProfile(id: profileId)
        guard attempt == probeAttempt else {
            noteChangedAfterLeaving()
            return false
        }
        return true
    }

    private func logConnectionAction(_ actionId: String, outcome: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.connectionSetup,
            actionId: actionId,
            parameters: [ProductAnalytics.Param.outcome: outcome]
        )
    }

    private func draftProfile() -> ConnectionProfile {
        ConnectionProfile(
            baseURL: baseURL,
            serverURLs: serverURLs,
            username: ConnectionProfileIdentity.normalizeUsername(username),
            password: password,
            serverProtocol: pairedProtocol ?? detectedProtocol ?? (connectionUnchanged ? savedProtocol : nil),
            id: profileId,
            name: name
        )
    }

    private func draftConnection(baseURL: String? = nil) -> ServerConnection? {
        var profile = draftProfile()
        if let baseURL {
            profile.baseURL = baseURL
        }
        return ServerConnection(profile: profile)
    }

    static func hostIsBlank(_ baseURL: String) -> Bool {
        let trimmed = baseURL.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty { return true }
        var rest = trimmed
        if rest.lowercased().hasPrefix("https://") {
            rest = String(rest.dropFirst("https://".count))
        } else if rest.lowercased().hasPrefix("http://") {
            rest = String(rest.dropFirst("http://".count))
        }
        return rest.trimmingCharacters(in: CharacterSet(charactersIn: "/")).isEmpty
    }
}
