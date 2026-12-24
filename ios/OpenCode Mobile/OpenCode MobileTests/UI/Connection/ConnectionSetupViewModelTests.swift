import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct ConnectionSetupViewModelTests {
    @Test func newForm_startsWithEmptyHostAndCollapsedCredentials() {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        #expect(viewModel.baseURL.isEmpty)
        #expect(viewModel.showsInstructionEssay)
        #expect(viewModel.showsManualForm == false)
        #expect(viewModel.primaryActionLabel.resolved == "Scan QR")
        #expect(viewModel.credentialSegment == .password)
        #expect(ConnectionSetupViewModel.hostIsBlank(viewModel.baseURL))
    }

    @Test func submit_emptyHost_showsHostError() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.hostError?.resolved == "Enter a host")
        #expect(viewModel.snackbar == nil)
    }

    @Test func submit_create_probesThenSaves() async {
        let store = RecordingConnectionProfileStore()
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v2)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        viewModel.baseURL = "http://10.0.0.1:4096/"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(store.saved.count == 1)
        #expect(store.saved.last?.serverProtocol == .v2)
        #expect(store.saved.last?.serverURLs.isEmpty == true)
        #expect(viewModel.usesQRLayout == false)
    }

    @Test func submit_rejectedSignIn_showsPasswordError() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(
                result: .failure(ServerProbeError.http(statusCode: 401, message: "Unauthorized"))
            ),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        viewModel.baseURL = "http://10.0.0.1:4096/"
        viewModel.password = "wrong"
        // The address step finds a server that wants a sign-in; this is the sign-in step.
        _ = await viewModel.submit()
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.requestPasswordFocus == true)
        #expect(viewModel.addStep == .signIn)
        #expect(viewModel.passwordError?.resolved == "Authentication failed")
        #expect(viewModel.snackbar == nil)
    }

    @Test func submit_unreachableHost_showsHostError() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(
                result: .failure(ServerProbeError.transport("down"))
            ),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        viewModel.baseURL = "http://10.0.0.1:4096/"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")
        #expect(viewModel.snackbar == nil)
    }

    @Test func fieldChange_clearsDetectedProtocolUntilReprobe() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        // After successful submit we dismiss in UI; here stay and dirty host
        viewModel.configure(
            initialProfile: ConnectionProfile(
                baseURL: "http://10.0.0.1:4096/",
                username: "opencode",
                password: "secret",
                serverProtocol: .v1,
                id: "p1",
                name: "P"
            ),
            mode: .edit
        )
        #expect(viewModel.canSubmitWithoutProbe == true)
        viewModel.baseURL = "http://10.0.0.9:4096/"
        viewModel.onFieldChanged()
        #expect(viewModel.canSubmitWithoutProbe == false)
    }

    @Test func revertedEdit_keepsSavedProtocol() async {
        let store = RecordingConnectionProfileStore()
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            )
        )
        viewModel.configure(
            initialProfile: ConnectionProfile(
                baseURL: "http://10.0.0.1:4096/",
                username: "opencode",
                password: "secret",
                serverProtocol: .v2,
                id: "home",
                name: "Home"
            ),
            mode: .edit
        )
        #expect(viewModel.primaryActionLabel.resolved == "Save")
        #expect(viewModel.showsManualForm)
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.canSubmitWithoutProbe == true)

        viewModel.baseURL = "http://10.0.0.9:4096/"
        viewModel.onFieldChanged()
        #expect(viewModel.canSubmitWithoutProbe == false)

        viewModel.baseURL = "http://10.0.0.1:4096/"
        viewModel.onFieldChanged()
        #expect(viewModel.canSubmitWithoutProbe == true)

        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(store.saved.last?.serverProtocol == .v2)
    }

    @Test func edit_savedQrProfile_renameShowsSaveAndPersistsAddresses() async {
        let store = RecordingConnectionProfileStore()
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(
                result: .failure(ServerProbeError.transport("down"))
            ),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            )
        )
        let serverURLs = ["http://192.168.1.3:4096/", "http://100.64.0.4:4096/"]
        viewModel.configure(
            initialProfile: ConnectionProfile(
                baseURL: "http://100.64.0.4:4096/",
                serverURLs: serverURLs,
                username: "opencode",
                password: "secret",
                serverProtocol: .v2,
                id: "home",
                name: "Home"
            ),
            mode: .edit
        )
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.primaryActionLabel.resolved == "Save")
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.canSubmitWithoutProbe)
        viewModel.name = "Studio"
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(store.saved.last?.name == "Studio")
        #expect(store.saved.last?.serverURLs == serverURLs)
        #expect(store.saved.last?.serverProtocol == .v2)
        #expect(store.saved.last?.password == "secret")
    }

    @Test func hostIsBlank_detectsSchemeOnly() {
        #expect(ConnectionSetupViewModel.hostIsBlank(""))
        #expect(ConnectionSetupViewModel.hostIsBlank("http://"))
        #expect(ConnectionSetupViewModel.hostIsBlank("https://"))
        #expect(ConnectionSetupViewModel.hostIsBlank("http://10.0.0.1:4096/") == false)
    }

    @Test func applyPairingQR_fillsHostAndExpandsCredentials() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096"],"username":"opencode","password":"secret"}
            """
        )
        #expect(viewModel.baseURL == "http://192.168.1.3:4096/")
        #expect(viewModel.username == "opencode")
        #expect(viewModel.password == "secret")
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.qrPairingReady)
        #expect(viewModel.primaryActionLabel.resolved == "Save")
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.snackbar == nil)
    }

    @Test func applyPairingQR_fillsTailscaleHostWhenPresent() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}
            """
        )
        #expect(viewModel.baseURL == "http://100.64.0.4:4096/")
    }

    @Test func submit_pairingQR_bothReachable_savesTailscale() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(successProtocol: .v2)
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}
            """
        )
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(Set(probe.probed) == Set([
            "http://192.168.1.3:4096/",
            "http://100.64.0.4:4096/",
        ]))
        #expect(store.saved.last?.baseURL == "http://100.64.0.4:4096/")
        #expect(viewModel.baseURL == "http://100.64.0.4:4096/")
        #expect(Set(store.saved.last?.serverURLs ?? []) == Set([
            "http://192.168.1.3:4096/",
            "http://100.64.0.4:4096/",
        ]))
        #expect(viewModel.usesQRLayout)
    }

    @Test func submit_untrustedHttpHost_warnsBeforeAnythingIsSent() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe()
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        viewModel.baseURL = "http://203.0.113.5:4096/"
        viewModel.password = "secret"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.cleartextWarningHosts == ["203.0.113.5:4096"])
        #expect(viewModel.cleartextWarningMessage.resolved.hasPrefix("203.0.113.5:4096 uses plain http"))
        #expect(probe.probed.isEmpty)
        #expect(store.saved.isEmpty)
        #expect(viewModel.state == .idle)

        let confirmed = await viewModel.confirmCleartextWarning()
        #expect(confirmed == false)
        #expect(viewModel.cleartextWarningHosts == nil)
        #expect(probe.probed == ["http://203.0.113.5:4096/"])
        #expect(viewModel.addStep == .signIn)

        // Acknowledged for this screen: the sign-in step does not ask again.
        let again = await viewModel.submit()
        #expect(again == false)
        #expect(viewModel.cleartextWarningHosts == nil)
        #expect(viewModel.showsAddDetails)
        #expect(store.saved.last?.baseURL == "http://203.0.113.5:4096/")
        #expect(store.saved.last?.password == "secret")
    }

    @Test func submit_untrustedHttpHost_cancelSendsNothing() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(successProtocol: .v2)
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        viewModel.baseURL = "http://devbox.example.com:4096/"
        viewModel.password = "secret"
        _ = await viewModel.submit()
        #expect(viewModel.cleartextWarningHosts == ["devbox.example.com:4096"])
        viewModel.dismissCleartextWarning()
        #expect(viewModel.cleartextWarningHosts == nil)
        #expect(probe.probed.isEmpty)
        #expect(store.saved.isEmpty)
        let confirmed = await viewModel.confirmCleartextWarning()
        #expect(confirmed == false)
        #expect(probe.probed.isEmpty)
    }

    @Test(arguments: [
        "http://192.168.1.3:4096/",
        "http://100.64.0.4:4096/",
        "http://mybox.tail1234.ts.net:4096/",
        "https://devbox.example.com/",
    ])
    func submit_trustedOrEncryptedHost_connectsWithoutWarning(url: String) async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(successProtocol: .v2)
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        viewModel.baseURL = url
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(viewModel.cleartextWarningHosts == nil)
        #expect(probe.probed == [url])
    }

    @Test func submit_pairingCode_untrustedHttpHost_waitsBeforeRedeeming() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "typed-token")
        let probe = ScriptedHostProbe()
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        viewModel.baseURL = "http://203.0.113.5:4096/"
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.pairingCode = "once-code"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.cleartextWarningHosts == ["203.0.113.5:4096"])
        #expect(redeemer.calls.isEmpty)
        #expect(probe.probed.isEmpty)

        let confirmed = await viewModel.confirmCleartextWarning()
        #expect(confirmed == false)
        #expect(viewModel.addStep == .signIn)
        #expect(redeemer.calls.isEmpty)

        let connected = await viewModel.submit()
        #expect(connected == false)
        #expect(viewModel.cleartextWarningHosts == nil)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.count == 1)
        #expect(store.saved.last?.password == "typed-token")
    }

    @Test func submit_pastedConnectLink_untrustedHttpHost_cancelKeepsTheLinkRedeemable() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "pasted-token")
        let probe = ScriptedHostProbe()
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        let link = "http://203.0.113.5:4096/auth/connect/XJdLmg9llko9nmn3jN2XLw"
        viewModel.baseURL = link
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.cleartextWarningHosts == ["203.0.113.5:4096"])
        #expect(probe.probed.isEmpty)
        #expect(redeemer.calls.isEmpty)

        viewModel.dismissCleartextWarning()
        #expect(viewModel.cleartextWarningHosts == nil)
        #expect(viewModel.baseURL == link)
        #expect(viewModel.usesQRLayout == false)
        #expect(probe.probed.isEmpty)

        let retried = await viewModel.submit()
        #expect(retried == false)
        #expect(viewModel.cleartextWarningHosts == ["203.0.113.5:4096"])
        let confirmed = await viewModel.confirmCleartextWarning()
        #expect(confirmed == false)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.count == 1)
        #expect(redeemer.calls.first?.code == "XJdLmg9llko9nmn3jN2XLw")
        #expect(store.saved.last?.password == "pasted-token")
    }

    @Test func configure_forgetsCleartextAcknowledgments() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(successProtocol: .v2)
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        viewModel.baseURL = "http://203.0.113.5:4096/"
        viewModel.password = "secret"
        _ = await viewModel.submit()
        _ = await viewModel.confirmCleartextWarning()
        #expect(store.saved.count == 1)

        viewModel.configure(initialProfile: nil, mode: .add)
        viewModel.baseURL = "http://203.0.113.5:4096/"
        viewModel.password = "secret"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.cleartextWarningHosts == ["203.0.113.5:4096"])
        #expect(store.saved.count == 1)
    }

    @Test func applyPairingQR_untrustedHttpAddress_warnsBeforeRedeeming() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "paired-token")
        let probe = ScriptedHostProbe()
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        await viewModel.applyPairingQR(
            """
            {"code":"abc_DEF-123","urls":["http://203.0.113.5:49374","http://100.64.0.3:49374"]}
            """
        )
        #expect(viewModel.cleartextWarningHosts == ["203.0.113.5:49374"])
        #expect(redeemer.calls.isEmpty)
        #expect(probe.probed.isEmpty)
        #expect(viewModel.qrPairingReady == false)

        let dismissResult = await viewModel.confirmCleartextWarning()
        #expect(dismissResult == false)
        #expect(redeemer.calls.count == 1)
        #expect(viewModel.qrPairingReady)
    }

    @Test func submit_pairingQR_sendsThePasswordOnlyToTheChosenHost() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(authenticated: .success(.v2))
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}
            """
        )
        let saved = await viewModel.submit()
        #expect(saved == true)
        let withPassword = probe.connections.filter { !($0.password ?? "").isEmpty }
        #expect(withPassword.map { $0.baseURL.absoluteString } == ["http://100.64.0.4:4096/"])
        let withoutPassword = probe.connections.filter { ($0.password ?? "").isEmpty }
        #expect(Set(withoutPassword.map { $0.baseURL.absoluteString }) == Set([
            "http://192.168.1.3:4096/",
            "http://100.64.0.4:4096/",
        ]))
        #expect(store.saved.last?.baseURL == "http://100.64.0.4:4096/")
    }

    @Test func submit_pairingQR_tailscaleDown_savesLan() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(
            failingHosts: ["100.64.0.4"],
            successProtocol: .v2
        )
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}
            """
        )
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(store.saved.last?.baseURL == "http://192.168.1.3:4096/")
        #expect(viewModel.baseURL == "http://192.168.1.3:4096/")
        #expect(viewModel.addressRecovery == nil)
        #expect(Set(store.saved.last?.serverURLs ?? []) == Set([
            "http://192.168.1.3:4096/",
            "http://100.64.0.4:4096/",
        ]))
    }

    @Test func editingHost_whileServerURLsSet_clearsThemAndLeavesQRLayout() async {
        let probe = RecordingURLProbeService(successProtocol: .v2)
        let store = RecordingConnectionProfileStore()
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}
            """
        )
        viewModel.name = "Studio"
        #expect(viewModel.serverURLs.count == 2)
        #expect(viewModel.usesQRLayout)

        viewModel.baseURL = "http://10.0.0.9:4096/"
        viewModel.onBaseURLChanged()
        #expect(viewModel.serverURLs.isEmpty)
        #expect(viewModel.usesQRLayout == false)
        #expect(viewModel.password.isEmpty)

        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(probe.probed.contains("http://10.0.0.9:4096/"))
        #expect(probe.probed.last == "http://10.0.0.9:4096/")
        #expect(store.saved.last?.baseURL == "http://10.0.0.9:4096/")
        #expect(store.saved.last?.serverURLs.isEmpty == true)
    }

    @Test func submit_pairingQR_authFailure_doesNotSave() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(authFailingHosts: ["192.168.1.3", "100.64.0.4"])
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"wrong"}
            """
        )
        #expect(viewModel.usesQRLayout == false)
        #expect(viewModel.serverURLs.isEmpty)
        #expect(viewModel.baseURL == "http://100.64.0.4:4096/")
        #expect(viewModel.password == "wrong")
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.primaryEnabled)
        #expect(viewModel.primaryActionLabel.resolved == "Continue")
        #expect(viewModel.snackbar?.text == qrScanFailureMessage)
        #expect(viewModel.snackbar?.variant == .error)
        #expect(store.saved.isEmpty)
    }

    @Test func submit_pairingQR_customHost_probesOnlyEditedURL() async {
        let probe = RecordingURLProbeService()
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        await viewModel.applyPairingQR(
            """
            {"urls":["http://192.168.1.3:4096","http://100.64.0.4:4096"],"username":"opencode","password":"secret"}
            """
        )
        viewModel.baseURL = "http://10.0.0.1:4096/"
        viewModel.onFieldChanged()
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(probe.probed.contains("http://10.0.0.1:4096/"))
        #expect(probe.probed.last == "http://10.0.0.1:4096/")
    }

    @Test func applyPairingQR_invalid_showsSnackbar() async {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        await viewModel.applyPairingQR("nope")
        #expect(viewModel.snackbar?.text == "This isn't an OpenCode 2 pairing QR")
        #expect(viewModel.baseURL.isEmpty)
    }

    @Test func pairingQRCameraDenied_showsSnackbar() {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        viewModel.pairingQRCameraDenied()
        #expect(viewModel.snackbar?.text == "Allow camera access to scan the pairing QR")
    }

    @Test func applyPairingQR_codeJSON_pairsAndOffersSave() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "paired-token")
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(),
            redeemer: redeemer,
            store: store
        )
        await viewModel.applyPairingQR(pairingCodeJSON)
        #expect(viewModel.baseURL == "http://100.64.0.3:49374/")
        #expect(viewModel.username == "opencode")
        #expect(viewModel.password == "paired-token")
        #expect(viewModel.qrPairingReady)
        #expect(viewModel.primaryActionLabel.resolved == "Save")
        #expect(viewModel.showsPrimaryAction)
        #expect(store.saved.isEmpty)
        #expect(viewModel.snackbar == nil)
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.savedAddressRows.first { $0.url.contains("100.64") }?.badge.resolved == "Using now")
    }

    @Test func submit_pairingCode_bothAuthFailed_redeemsTailscaleOnce() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe()
        let redeemer = ScriptedPairingRedeemer(token: "paired-token")
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        await viewModel.applyPairingQR(pairingCodeJSON)
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(redeemer.calls.count == 1)
        #expect(redeemer.calls.first?.baseURL == "http://100.64.0.3:49374/")
        #expect(redeemer.calls.first?.code == "abc_DEF-123")
        #expect(store.saved.last?.password == "paired-token")
        #expect(store.saved.last?.baseURL == "http://100.64.0.3:49374/")
        #expect(Set(store.saved.last?.serverURLs ?? []) == Set([
            "http://192.168.1.2:49374/",
            "http://100.64.0.3:49374/",
        ]))
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.savedAddressRows.first { $0.url.contains("100.64") }?.badge.resolved == "Using now")
        #expect(viewModel.savedAddressRows.first { $0.url.contains("192.168") }?.badge.resolved == "Saved")
        #expect(viewModel.savedAddressRows.allSatisfy { !$0.dimmed })
        #expect(viewModel.snackbar == nil)
    }

    @Test func submit_pairingCode_tailscaleTransport_redeemsLan() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(transportHosts: ["100.64.0.3"])
        let redeemer = ScriptedPairingRedeemer(token: "paired-token")
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        await viewModel.applyPairingQR(pairingCodeJSON)
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(redeemer.calls.count == 1)
        #expect(redeemer.calls.first?.baseURL == "http://192.168.1.2:49374/")
        #expect(redeemer.calls.first?.code == "abc_DEF-123")
        #expect(store.saved.last?.baseURL == "http://192.168.1.2:49374/")
        #expect(store.saved.last?.password == "paired-token")
        #expect(Set(store.saved.last?.serverURLs ?? []) == Set([
            "http://192.168.1.2:49374/",
            "http://100.64.0.3:49374/",
        ]))
        let tailscale = viewModel.savedAddressRows.first { $0.url.contains("100.64") }
        let lan = viewModel.savedAddressRows.first { $0.url.contains("192.168") }
        #expect(tailscale?.dimmed == true)
        #expect(tailscale?.badge.resolved == "Saved")
        #expect(tailscale?.subtitle.resolved.contains("not reachable") == true)
        #expect(lan?.badge.resolved == "Using now")
        #expect(lan?.dimmed == false)
    }

    @Test func submit_pairingCode_allTransport_doesNotRedeem() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(
            defaultUnauthenticated: .failure(ServerProbeError.transport("down"))
        )
        let redeemer = ScriptedPairingRedeemer()
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        await viewModel.applyPairingQR(pairingCodeJSON)
        #expect(redeemer.calls.isEmpty)
        #expect(store.saved.isEmpty)
        #expect(viewModel.usesQRLayout == false)
        #expect(viewModel.baseURL == "http://100.64.0.3:49374/")
        #expect(viewModel.password.isEmpty)
        #expect(viewModel.pairingCode.isEmpty)
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.primaryEnabled)
        #expect(viewModel.snackbar?.text == qrScanFailureMessage)
        #expect(viewModel.snackbar?.variant == .error)
    }

    @Test func submit_pairingCode_redeemExpired_showsSnackbarOnce() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(error: PairingCodeRedeemError.expired)
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(),
            redeemer: redeemer,
            store: store
        )
        await viewModel.applyPairingQR(pairingCodeJSON)
        #expect(redeemer.calls.count == 1)
        #expect(store.saved.isEmpty)
        #expect(viewModel.usesQRLayout == false)
        #expect(viewModel.baseURL == "http://100.64.0.3:49374/")
        #expect(viewModel.password.isEmpty)
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.snackbar?.text == qrScanFailureMessage)
        #expect(viewModel.snackbar?.variant == .error)
    }

    @Test func submit_pastedConnectLink_redeemsAndSavesOrigin() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "paired-token")
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(),
            redeemer: redeemer,
            store: store
        )
        viewModel.baseURL = "http://192.168.1.83:4096/auth/connect/XJdLmg9llko9nmn3jN2XLw"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.count == 1)
        #expect(redeemer.calls.first?.baseURL == "http://192.168.1.83:4096/")
        #expect(redeemer.calls.first?.code == "XJdLmg9llko9nmn3jN2XLw")
        #expect(store.saved.last?.password == "paired-token")
        #expect(store.saved.last?.baseURL == "http://192.168.1.83:4096/")
        #expect(store.saved.last?.serverURLs == ["http://192.168.1.83:4096/"])
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.savedAddressRows.count == 1)
        #expect(viewModel.username == "opencode")
    }

    @Test func submit_pastedConnectLink_transportFailure_restoresConnect() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer()
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(
                defaultUnauthenticated: .failure(ServerProbeError.transport("down"))
            ),
            redeemer: redeemer,
            store: store
        )
        viewModel.baseURL = "http://192.168.1.83:4096/auth/connect/XJdLmg9llko9nmn3jN2XLw"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(redeemer.calls.isEmpty)
        #expect(store.saved.isEmpty)
        #expect(viewModel.usesQRLayout == false)
        #expect(viewModel.serverURLs.isEmpty)
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.primaryEnabled)
        #expect(viewModel.primaryActionLabel.resolved == "Continue")
        #expect(viewModel.baseURL == "http://192.168.1.83:4096/")
        #expect(viewModel.username == "opencode")
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")
        #expect(viewModel.snackbar == nil)
        viewModel.consumeSnackbar()
        let retried = await viewModel.submit()
        #expect(retried == false)
        #expect(store.saved.isEmpty)
        #expect(viewModel.showsPrimaryAction)
        #expect(viewModel.primaryActionLabel.resolved == "Continue")
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")
    }

    @Test func typedPassword_afterScan_savesReplacementWithoutRedeemingAgain() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(
            defaultUnauthenticated: .failure(ServerProbeError.http(statusCode: 401, message: "Unauthorized")),
            authenticated: .success(.v2)
        )
        let redeemer = ScriptedPairingRedeemer(token: "paired-token")
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        await viewModel.applyPairingQR(pairingCodeJSON)
        #expect(redeemer.calls.count == 1)
        #expect(viewModel.qrPairingReady)
        viewModel.password = "user-secret"
        let saved = await viewModel.submit()
        #expect(saved == true)
        #expect(redeemer.calls.count == 1)
        #expect(store.saved.last?.password == "user-secret")
    }

    @Test func pairingQRCameraUnavailable_showsSnackbar() {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        viewModel.pairingQRCameraUnavailable()
        #expect(viewModel.snackbar?.text == "Camera isn't available on this device")
    }

    @Test func submit_passwordSegment_emptyPassword_probesAndSavesWithoutRedeem() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer()
        let probe = RecordingURLProbeService(successProtocol: .v1)
        let viewModel = makePairingSetupViewModel(probe: probe, redeemer: redeemer, store: store)
        viewModel.baseURL = "http://10.0.0.1:4096/"
        viewModel.username = ""
        viewModel.password = ""
        viewModel.selectCredentialSegment(.password)
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.isEmpty)
        #expect(probe.probed == ["http://10.0.0.1:4096/"])
        #expect(store.saved.last?.username == "opencode")
        #expect(store.saved.last?.password.isEmpty == true)
        #expect(store.saved.last?.serverURLs.isEmpty == true)
    }

    @Test func submit_pairingCodeSegment_redeemsOnceAndSavesToken() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "typed-token")
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(),
            redeemer: redeemer,
            store: store
        )
        viewModel.baseURL = "http://10.0.0.8:4096/"
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.pairingCode = "once-code"
        // The address step finds a server that wants a sign-in; this is the sign-in step.
        _ = await viewModel.submit()
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.count == 1)
        #expect(redeemer.calls.first?.baseURL == "http://10.0.0.8:4096/")
        #expect(redeemer.calls.first?.code == "once-code")
        #expect(store.saved.last?.password == "typed-token")
        #expect(store.saved.last?.baseURL == "http://10.0.0.8:4096/")
        #expect(store.saved.last?.serverURLs.isEmpty == true)
    }

    @Test func submit_pairingCodeSegment_customUsername_savesAndProbesAsOpencode() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer(token: "typed-token")
        let probe = ScriptedHostProbe()
        let viewModel = makePairingSetupViewModel(
            probe: probe,
            redeemer: redeemer,
            store: store
        )
        viewModel.username = "alice"
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.baseURL = "http://10.0.0.8:4096/"
        viewModel.pairingCode = "once-code"
        // The address step finds a server that wants a sign-in; this is the sign-in step.
        _ = await viewModel.submit()
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.count == 1)
        #expect(store.saved.last?.username == "opencode")
        let authenticated = probe.connections.filter { !($0.password ?? "").isEmpty }
        #expect(authenticated.count == 1)
        #expect(authenticated.allSatisfy { $0.username == "opencode" })
    }

    @Test func submit_pairingCodeSegment_blankCode_showsSnackbarWithoutRedeem() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer()
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(),
            redeemer: redeemer,
            store: store
        )
        viewModel.baseURL = "http://10.0.0.8:4096/"
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.pairingCode = "   "
        // The address step finds a server that wants a sign-in; this is the sign-in step.
        _ = await viewModel.submit()
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(redeemer.calls.isEmpty)
        #expect(viewModel.snackbar?.text == "Enter a pairing code")
        #expect(store.saved.isEmpty)
    }

    @Test func submit_pairingCodeSegment_blankHost_showsEnterHost() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer()
        let viewModel = makePairingSetupViewModel(
            probe: FakeConnectionProbeService(result: .success(.v1)),
            redeemer: redeemer,
            store: store
        )
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.pairingCode = "once-code"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(redeemer.calls.isEmpty)
        #expect(viewModel.hostError?.resolved == "Enter a host")
    }

    @Test func submit_passwordSegment_afterPairingCode_doesNotRedeem() async {
        let store = RecordingConnectionProfileStore()
        let redeemer = ScriptedPairingRedeemer()
        let viewModel = makePairingSetupViewModel(
            probe: ScriptedHostProbe(),
            redeemer: redeemer,
            store: store
        )
        viewModel.baseURL = "http://10.0.0.8:4096/"
        viewModel.password = "secret"
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.pairingCode = "leftover-code"
        viewModel.selectCredentialSegment(.password)
        #expect(viewModel.password == "secret")
        #expect(viewModel.pairingCode == "leftover-code")
        // The address step finds a server that wants a sign-in; this is the sign-in step.
        _ = await viewModel.submit()
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.showsAddDetails)
        #expect(redeemer.calls.isEmpty)
        #expect(store.saved.last?.password == "secret")
        // The unused code does not outlive the saved server.
        #expect(viewModel.pairingCode.isEmpty)
    }

    @Test func instructions_pairingCodeAndHostForm_roundTrip() {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v1)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        #expect(viewModel.showsInstructionEssay)
        viewModel.showPairingCodeForm()
        #expect(viewModel.showsManualForm)
        #expect(viewModel.credentialSegment == .pairingCode)
        viewModel.showScanInstructions()
        #expect(viewModel.showsInstructionEssay)
        #expect(viewModel.primaryActionLabel.resolved == "Scan QR")
        viewModel.showHostPasswordForm()
        #expect(viewModel.showsManualForm)
        #expect(viewModel.credentialSegment == .password)
        #expect(viewModel.primaryActionLabel.resolved == "Continue")
    }

    @Test func savedOpenTunnelAddress_rowTitleIsRemoteTunnel() {
        let viewModel = makeSavedAddressViewModel(
            urls: ["https://Route.ABC.OpenTunnel.XYZ/"],
            probe: FakeConnectionProbeService(result: .success(.v2))
        )
        #expect(viewModel.savedAddressRows.map(\.title.resolved) == ["Remote tunnel"])
        #expect(PairingQRPayload.isTailscaleURL(viewModel.serverURLs[0]) == false)
    }

    @Test func savedAddressesHint_tunnelOnly() {
        let urls = ["https://ab12.cd34.opentunnel.xyz/", "https://other.route.opentunnel.xyz/"]
        #expect(
            ConnectionSetupViewModel.savedAddressesHint(for: urls).resolved
                == "Remote tunnel saved. Nothing else to pick. It stays until you turn remote access off."
        )
    }

    @Test func savedAddressesHint_tailscaleAndLocalNetwork() {
        let urls = ["http://192.168.1.3:4096/", "http://100.64.0.4:4096/"]
        let viewModel = makeSavedAddressViewModel(
            urls: urls,
            probe: FakeConnectionProbeService(result: .success(.v2))
        )
        #expect(viewModel.savedAddressRows.map(\.title.resolved) == ["Local network", "Tailscale"])
        #expect(
            ConnectionSetupViewModel.savedAddressesHint(for: urls).resolved
                == "Tailscale is used when it answers. Local network is the fallback."
        )
    }

    @Test func savedAddressesHint_otherMix() {
        let urls = ["https://ab12.cd34.opentunnel.xyz/", "http://192.168.1.3:4096/"]
        #expect(
            ConnectionSetupViewModel.savedAddressesHint(for: urls).resolved
                == "Saved addresses are tried until one answers. Tailscale is preferred when it answers."
        )
    }

    @Test func submit_savedAddresses_allUnreachable_asksToPairAgainWithoutPasswordFocus() async {
        let viewModel = makeSavedAddressViewModel(
            urls: ["https://ab12.cd34.opentunnel.xyz/"],
            probe: FakeConnectionProbeService(
                result: .failure(ServerProbeError.transport("down"))
            )
        )
        viewModel.password = "rotated"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.requestPasswordFocus == false)
        #expect(viewModel.addressRecovery == .unreachable)
        #expect(viewModel.addressRecovery?.message.resolved == "Can't reach the saved address. Pair again.")
        #expect(viewModel.primaryActionLabel.resolved == "Scan a new QR")
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.snackbar == nil)
    }

    @Test func submit_savedAddress_unauthorized_asksToPairAgainWithoutPasswordFocus() async {
        let viewModel = makeSavedAddressViewModel(
            urls: ["https://ab12.cd34.opentunnel.xyz/"],
            probe: FakeConnectionProbeService(
                result: .failure(ServerProbeError.http(statusCode: 401, message: "Unauthorized"))
            )
        )
        viewModel.password = "rotated"
        let saved = await viewModel.submit()
        #expect(saved == false)
        #expect(viewModel.requestPasswordFocus == false)
        #expect(viewModel.addressRecovery == .unauthorized)
        #expect(
            viewModel.addressRecovery?.message.resolved
                == "This server rejected the saved sign-in. Pair again. A new password logs every device out."
        )
        #expect(viewModel.primaryActionLabel.resolved == "Scan a new QR")
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.snackbar == nil)
    }

    @Test func screenTitle_isTheModeKey() {
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v2)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: FakeSetupConnectionProfileStore()
            ),
            mode: .add
        )
        #expect(viewModel.screenTitle == "connection.setup.title.add")
        #expect(viewModel.screenTitle.resolved == "Add server")
    }

    @Test func cleartextWarning_oneHost_namesTheHostVerbatim() {
        let message = ConnectionSetupViewModel.cleartextWarningMessage(hosts: ["203.0.113.5:4096"]).resolved
        #expect(message == "203.0.113.5:4096 uses plain http outside your local network or Tailscale. "
            + "Your server password and everything in your sessions would travel unencrypted. "
            + "Prefer https, a VPN, or a tunnel.")
    }

    @Test func cleartextWarning_severalHosts_joinsTheHosts() {
        let message = ConnectionSetupViewModel.cleartextWarningMessage(hosts: ["a.example.com", "b.example.com"]).resolved
        #expect(message.hasPrefix("a.example.com, b.example.com use plain http outside"))
    }

    @Test func cleartextWarning_noHosts_namesThisAddress() {
        let message = ConnectionSetupViewModel.cleartextWarningMessage(hosts: []).resolved
        #expect(message.hasPrefix("This address uses plain http outside"))
    }

    @Test func probeFailureMessage_mapsErrors() {
        #expect(ConnectionSetupViewModel.probeFailureMessage(.http(statusCode: 403, message: nil)) == "Authentication failed")
        #expect(ConnectionSetupViewModel.probeFailureMessage(.http(statusCode: 500, message: nil)) == "Unable to reach the server")
        #expect(ConnectionSetupViewModel.probeFailureMessage(.transport("down")) == "Unable to reach the server")
        #expect(ConnectionSetupViewModel.probeFailureMessage(.unhealthy(version: nil)) == "Server reported unhealthy")
    }

    @Test func savedAddressRow_keepsTheHostVerbatim() {
        let viewModel = makeSavedAddressViewModel(
            urls: ["http://192.168.1.2:4096/"],
            probe: FakeConnectionProbeService(result: .success(.v2))
        )
        #expect(viewModel.savedAddressRows.first?.subtitle == .verbatim("192.168.1.2:4096"))
    }
}

private let qrScanFailureMessage = "QR didn't connect. OpenCode 2's pairing API is still changing, so a scan can fail while this app is working. Enter the host and connect. Password is optional. A pairing code works too."

private let pairingCodeJSON = """
{"code":"abc_DEF-123","urls":["http://192.168.1.2:49374","http://100.64.0.3:49374"]}
"""

@MainActor
private func makeSavedAddressViewModel(
    urls: [String],
    probe: ConnectionProbing
) -> ConnectionSetupViewModel {
    let viewModel = ConnectionSetupViewModel(
        connectionProbeService: probe,
        connectionSessionCoordinator: ConnectionSessionCoordinator(
            activeConnectionManager: ActiveConnectionManager(),
            connectionProfileStore: FakeSetupConnectionProfileStore()
        )
    )
    viewModel.configure(
        initialProfile: ConnectionProfile(
            baseURL: urls[0],
            serverURLs: urls,
            username: "opencode",
            password: "secret",
            serverProtocol: .v2,
            id: "saved",
            name: "Saved"
        ),
        mode: .edit
    )
    return viewModel
}

@MainActor
private func makePairingSetupViewModel(
    probe: ConnectionProbing,
    redeemer: PairingCodeRedeeming,
    store: RecordingConnectionProfileStore
) -> ConnectionSetupViewModel {
    ConnectionSetupViewModel(
        connectionProbeService: probe,
        connectionSessionCoordinator: ConnectionSessionCoordinator(
            activeConnectionManager: ActiveConnectionManager(),
            connectionProfileStore: store
        ),
        pairingCodeRedeemer: redeemer,
        mode: .add
    )
}

private struct FakeConnectionProbeService: ConnectionProbing {
    let result: Result<ServerProtocol, Error>

    func probe(connection: ServerConnection) async throws -> ServerProtocol {
        try result.get()
    }
}

private final class RecordingURLProbeService: ConnectionProbing, @unchecked Sendable {
    private let lock = NSLock()
    private var probedURLs: [String] = []
    var probed: [String] {
        lock.withLock { probedURLs }
    }

    private let failingHosts: Set<String>
    private let authFailingHosts: Set<String>
    private let successProtocol: ServerProtocol

    init(
        failingHosts: Set<String> = [],
        authFailingHosts: Set<String> = [],
        successProtocol: ServerProtocol = .v1
    ) {
        self.failingHosts = failingHosts
        self.authFailingHosts = authFailingHosts
        self.successProtocol = successProtocol
    }

    func probe(connection: ServerConnection) async throws -> ServerProtocol {
        let url = connection.baseURL.absoluteString
        record(url)
        if authFailingHosts.contains(where: { url.contains($0) }) {
            throw ServerProbeError.http(statusCode: 401, message: "Unauthorized")
        }
        if failingHosts.contains(where: { url.contains($0) }) {
            throw ServerProbeError.transport("down")
        }
        return successProtocol
    }

    private func record(_ url: String) {
        lock.withLock { probedURLs.append(url) }
    }
}

private final class ScriptedHostProbe: ConnectionProbing, @unchecked Sendable {
    private let lock = NSLock()
    private var recorded: [String] = []
    var probed: [String] {
        lock.withLock { recorded }
    }

    private var recordedConnections: [ServerConnection] = []
    var connections: [ServerConnection] {
        lock.withLock { recordedConnections }
    }

    private let transportHosts: Set<String>
    private let defaultUnauthenticated: Result<ServerProtocol, Error>
    private let authenticated: Result<ServerProtocol, Error>

    init(
        transportHosts: Set<String> = [],
        defaultUnauthenticated: Result<ServerProtocol, Error> = .failure(
            ServerProbeError.http(statusCode: 401, message: "Unauthorized")
        ),
        authenticated: Result<ServerProtocol, Error> = .success(.v2)
    ) {
        self.transportHosts = transportHosts
        self.defaultUnauthenticated = defaultUnauthenticated
        self.authenticated = authenticated
    }

    func probe(connection: ServerConnection) async throws -> ServerProtocol {
        let url = connection.baseURL.absoluteString
        lock.withLock {
            recorded.append(url)
            recordedConnections.append(connection)
        }
        if !(connection.password ?? "").isEmpty {
            return try authenticated.get()
        }
        if transportHosts.contains(where: { url.contains($0) }) {
            throw ServerProbeError.transport("down")
        }
        return try defaultUnauthenticated.get()
    }
}

/// Holds every check of one host until `open()`, then fails it as unreachable. Other hosts ask
/// for a sign-in and accept any password.
private final class GatedHostProbe: ConnectionProbing, @unchecked Sendable {
    private let gatedHost: String
    private let lock = NSLock()
    private var isOpen = false
    private var hasEntered = false
    private var enteredWaiters: [CheckedContinuation<Void, Never>] = []
    private var openWaiters: [CheckedContinuation<Void, Never>] = []

    init(gatedHost: String) {
        self.gatedHost = gatedHost
    }

    func open() {
        let waiters = lock.withLock {
            isOpen = true
            defer { openWaiters = [] }
            return openWaiters
        }
        waiters.forEach { $0.resume() }
    }

    func close() {
        lock.withLock {
            isOpen = false
            hasEntered = false
        }
    }

    func waitUntilEntered() async {
        await withCheckedContinuation { continuation in
            let entered = lock.withLock {
                if !hasEntered { enteredWaiters.append(continuation) }
                return hasEntered
            }
            if entered { continuation.resume() }
        }
    }

    func probe(connection: ServerConnection) async throws -> ServerProtocol {
        guard connection.baseURL.absoluteString.contains(gatedHost) else {
            if (connection.password ?? "").isEmpty {
                throw ServerProbeError.http(statusCode: 401, message: "Unauthorized")
            }
            return .v2
        }
        let waiters = lock.withLock {
            hasEntered = true
            defer { enteredWaiters = [] }
            return enteredWaiters
        }
        waiters.forEach { $0.resume() }
        await withCheckedContinuation { continuation in
            let open = lock.withLock {
                if !isOpen { openWaiters.append(continuation) }
                return isOpen
            }
            if open { continuation.resume() }
        }
        throw ServerProbeError.transport("down")
    }
}

/// Where a pairing check is when something newer replaces it.
enum PairingStage: CaseIterable {
    case redeem
    case finalProbe
}

/// Where a check is when the user leaves the screen.
enum LeftStage: CaseIterable {
    case address
    case password
    case redeem
    case finalProbe
}

/// Holds whoever calls `pass()` until `open()`.
private actor CheckGate {
    private var isOpen = false
    private var hasEntered = false
    private var enteredWaiters: [CheckedContinuation<Void, Never>] = []
    private var openWaiters: [CheckedContinuation<Void, Never>] = []

    func pass() async {
        hasEntered = true
        enteredWaiters.forEach { $0.resume() }
        enteredWaiters = []
        if !isOpen { await withCheckedContinuation { openWaiters.append($0) } }
    }

    func waitUntilEntered() async {
        if !hasEntered { await withCheckedContinuation { enteredWaiters.append($0) } }
    }

    func open() {
        isOpen = true
        openWaiters.forEach { $0.resume() }
        openWaiters = []
    }
}

private struct ClosureProbe: ConnectionProbing {
    let answer: @Sendable (ServerConnection) async throws -> ServerProtocol

    func probe(connection: ServerConnection) async throws -> ServerProtocol {
        try await answer(connection)
    }
}

/// Gives up at once, as on a slow network, unless asked to be patient.
private struct ImpatientProbe: ConnectionProbing {
    let patientProbe: any ConnectionProbing

    func patient() -> any ConnectionProbing { patientProbe }

    func probe(connection _: ServerConnection) async throws -> ServerProtocol {
        throw ServerProbeError.transport("timed out")
    }
}

private struct ClosureRedeemer: PairingCodeRedeeming {
    let token: @Sendable (_ code: String) async throws -> String

    func redeem(baseURL _: String, code: String) async throws -> String {
        try await token(code)
    }
}

private final class ScriptedPairingRedeemer: PairingCodeRedeeming, @unchecked Sendable {
    private let lock = NSLock()
    private var recorded: [(baseURL: String, code: String)] = []
    var calls: [(baseURL: String, code: String)] {
        lock.withLock { recorded }
    }

    private let token: String
    private let error: Error?

    init(token: String = "paired-token", error: Error? = nil) {
        self.token = token
        self.error = error
    }

    func redeem(baseURL: String, code: String) async throws -> String {
        lock.withLock { recorded.append((baseURL, code)) }
        if let error {
            throw error
        }
        return token
    }
}

@MainActor
struct ConnectionSetupSaveConflictTests {
    @Test func add_matchingSavedServer_asksToUpdateIt_andUpdateKeepsItsIdAndName() async throws {
        let store = CatalogConnectionProfileStore()
        try await store.saveProfile(Self.savedMini)
        let viewModel = makeAddViewModel(store: store)

        #expect(await viewModel.submit() == false)
        #expect(viewModel.addStep == .signIn)
        #expect(await viewModel.submit() == false)
        #expect(viewModel.snackbar == nil)
        #expect(viewModel.saveConflict == ConnectionSaveConflict(profileId: "mini-id", displayName: "Mini", savedName: "Mini"))
        #expect(viewModel.saveConflictMessage.resolved
            == "“Mini” already uses this address and username. Update it with the new sign-in? Its sessions stay.")

        // Updated; the name step now edits the saved server.
        #expect(await viewModel.confirmSaveConflict() == false)
        #expect(viewModel.showsAddDetails)
        #expect(viewModel.profileId == "mini-id")
        #expect(viewModel.name == "Mini")
        #expect(viewModel.saveConflict == nil)
        #expect(viewModel.state == .idle)
        let profiles = await store.listProfiles()
        #expect(profiles.count == 1)
        #expect(profiles.first?.id == "mini-id")
        #expect(profiles.first?.name == "Mini")
        #expect(profiles.first?.password == "new-password")
        #expect(await store.activeProfile()?.id == "mini-id")
    }

    @Test func add_matchingSavedServer_cancelLeavesItUntouched() async throws {
        let store = CatalogConnectionProfileStore()
        try await store.saveProfile(Self.savedMini)
        let viewModel = makeAddViewModel(store: store)
        _ = await viewModel.submit()
        _ = await viewModel.submit()

        viewModel.dismissSaveConflict()

        #expect(viewModel.saveConflict == nil)
        #expect(viewModel.baseURL == "http://192.168.1.2:4096/")
        #expect(await store.listProfiles().first?.password == "old-password")
    }

    @Test func add_matchingSavedServer_typedNameReplacesTheSavedName() async throws {
        let store = CatalogConnectionProfileStore()
        try await store.saveProfile(Self.savedMini)
        let viewModel = makeAddViewModel(store: store)
        viewModel.name = "Studio"
        _ = await viewModel.submit()
        _ = await viewModel.submit()

        #expect(await viewModel.confirmSaveConflict() == false)
        #expect(await store.listProfiles().first?.name == "Studio")
    }

    @Test func add_matchingInactiveSavedServer_updateSwitchesToIt() async throws {
        let store = CatalogConnectionProfileStore()
        try await store.saveProfile(Self.savedMini)
        try await store.saveProfile(ConnectionProfile(
            baseURL: "http://192.168.1.3:4096/",
            username: "opencode",
            password: "other",
            id: "other-id"
        ))
        #expect(await store.activeProfile()?.id == "other-id")
        let viewModel = makeAddViewModel(store: store)
        _ = await viewModel.submit()
        _ = await viewModel.submit()

        #expect(await viewModel.confirmSaveConflict() == false)
        #expect(await store.activeProfile()?.id == "mini-id")
        #expect(await store.activeProfile()?.password == "new-password")
    }

    @Test func edit_matchingAnotherSavedServer_staysAnError() async throws {
        let store = CatalogConnectionProfileStore()
        try await store.saveProfile(Self.savedMini)
        let other = ConnectionProfile(
            baseURL: "http://192.168.1.3:4096/",
            username: "opencode",
            password: "other",
            id: "other-id",
            name: "Other"
        )
        try await store.saveProfile(other)
        let viewModel = ConnectionSetupViewModel(
            connectionProbeService: FakeConnectionProbeService(result: .success(.v2)),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            initialProfile: other,
            mode: .edit
        )
        viewModel.baseURL = "http://192.168.1.2:4096/"

        #expect(await viewModel.submit() == false)
        #expect(viewModel.saveConflict == nil)
        #expect(viewModel.snackbar?.text == "A server with this host and username is already saved")
    }

    private static let savedMini = ConnectionProfile(
        baseURL: "http://192.168.1.2:4096/",
        username: "opencode",
        password: "old-password",
        id: "mini-id",
        name: "Mini"
    )

    private func makeAddViewModel(store: CatalogConnectionProfileStore) -> ConnectionSetupViewModel {
        let viewModel = ConnectionSetupViewModel(
            // Asks for a sign-in, so the new password is what the update carries.
            connectionProbeService: ScriptedHostProbe(),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            mode: .add
        )
        viewModel.baseURL = "http://192.168.1.2:4096/"
        viewModel.password = "new-password"
        return viewModel
    }
}

private final class RecordingConnectionProfileStore: ConnectionProfileStore, @unchecked Sendable {
    var saved: [ConnectionProfile] = []
    /// Holds each save and removal until it opens.
    var writeGate: CheckGate?

    func activeProfile() async -> ConnectionProfile? { saved.last }
    func saveProfile(_ profile: ConnectionProfile) async throws {
        await writeGate?.pass()
        saved.append(profile)
    }
    func removeProfile(id _: String) async { await writeGate?.pass() }
    func addedWorktrees(serverBaseURL: String) async -> [String] { [] }
    func addWorktree(serverBaseURL: String, worktree: String) async {}
    func removeWorktree(serverBaseURL: String, worktree: String) async {}
    func setAddedWorktrees(serverBaseURL: String, worktrees: [String]) async {}
    func clearAll() async { saved.removeAll() }
}

private struct FakeSetupConnectionProfileStore: ConnectionProfileStore {
    func activeProfile() async -> ConnectionProfile? { nil }
    func saveProfile(_ profile: ConnectionProfile) async {}
    func addedWorktrees(serverBaseURL: String) async -> [String] { [] }
    func addWorktree(serverBaseURL: String, worktree: String) async {}
    func removeWorktree(serverBaseURL: String, worktree: String) async {}
    func setAddedWorktrees(serverBaseURL: String, worktrees: [String]) async {}
    func clearAll() async {}
}

/// Add server steps and Edit server tabs (#1350).
@MainActor
struct ConnectionSetupStepsTests {
    private static let savedMini = ConnectionProfile(
        baseURL: "http://192.168.1.2:4096/",
        username: "opencode",
        password: "old-password",
        serverProtocol: .v1,
        id: "mini-id",
        name: "Mini"
    )

    private func makeViewModel(
        probe: ConnectionProbing,
        store: ConnectionProfileStore = RecordingConnectionProfileStore(),
        initialProfile: ConnectionProfile? = nil
    ) -> ConnectionSetupViewModel {
        ConnectionSetupViewModel(
            connectionProbeService: probe,
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: store
            ),
            initialProfile: initialProfile,
            mode: initialProfile == nil ? .add : .edit
        )
    }

    @Test(arguments: [ServerProtocol.v1, .v2])
    func add_noPasswordServer_savesFromTheAddressStep_thenAsksForNameAndIcon(detected: ServerProtocol) async {
        let store = RecordingConnectionProfileStore()
        let viewModel = makeViewModel(probe: FakeConnectionProbeService(result: .success(detected)), store: store)
        viewModel.showHostPasswordForm()
        #expect(viewModel.stepSubtitle?.resolved == "Address")
        #expect(viewModel.primaryActionLabel.resolved == "Continue")
        viewModel.baseURL = "http://10.0.0.1:4096/"

        #expect(await viewModel.submit() == false)
        #expect(viewModel.addStep == .details)
        #expect(viewModel.stepSubtitle?.resolved == "Name and icon")
        #expect(viewModel.primaryActionLabel.resolved == "Done")
        #expect(viewModel.connectedDetail.resolved == "10.0.0.1:4096 · API \(detected.wireValue)")
        #expect(store.saved.count == 1)
        #expect(store.saved.last?.serverProtocol == detected)
        #expect(store.saved.last?.password.isEmpty == true)
        #expect(store.saved.last?.name.isEmpty == true)

        // Done with a name saves it without another probe, then closes.
        viewModel.name = "Studio"
        #expect(await viewModel.submit() == true)
        #expect(store.saved.count == 2)
        #expect(store.saved.last?.name == "Studio")
        #expect(store.saved.last?.serverProtocol == detected)
    }

    @Test func add_nameStep_doneWithoutAName_closesWithoutSavingAgain() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService(successProtocol: .v2)
        let viewModel = makeViewModel(probe: probe, store: store)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()

        #expect(await viewModel.submit() == true)
        #expect(store.saved.count == 1)
        #expect(probe.probed.count == 1)
        // Backing out instead leaves the same thing behind: a server named after its host.
        #expect(store.saved.last?.displayName == "10.0.0.1:4096")
    }

    @Test func add_addressStep_probesWithoutThePassword() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(defaultUnauthenticated: .success(.v2))
        let viewModel = makeViewModel(probe: probe, store: store)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        // Left over from an earlier sign-in step; the address step does not show it.
        viewModel.password = "secret"
        _ = await viewModel.submit()
        #expect(probe.connections.allSatisfy { ($0.password ?? "").isEmpty })
        #expect(store.saved.last?.password.isEmpty == true)
    }

    @Test(arguments: [(401, ServerProtocol.v1), (403, ServerProtocol.v2)])
    func add_signInRequired_opensTheSignInStepInsteadOfAnError(status: Int, detected: ServerProtocol) async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(
            defaultUnauthenticated: .failure(ServerProbeError.http(statusCode: status, message: "denied")),
            authenticated: .success(detected)
        )
        let viewModel = makeViewModel(probe: probe, store: store)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"

        #expect(await viewModel.submit() == false)
        #expect(viewModel.addStep == .signIn)
        #expect(viewModel.stepSubtitle?.resolved == "Sign-in")
        #expect(viewModel.primaryActionLabel.resolved == "Connect")
        #expect(viewModel.signInNotice.resolved == "10.0.0.1:4096 needs a sign-in.")
        #expect(viewModel.snackbar == nil)
        #expect(viewModel.hostError == nil)
        #expect(viewModel.passwordError == nil)
        #expect(viewModel.credentialSegment == .password)
        #expect(store.saved.isEmpty)

        viewModel.password = "secret"
        #expect(await viewModel.submit() == false)
        #expect(viewModel.showsAddDetails)
        #expect(store.saved.last?.password == "secret")
        #expect(store.saved.last?.serverProtocol == detected)
        #expect(viewModel.connectedDetail.resolved == "10.0.0.1:4096 · API \(detected.wireValue)")
    }

    @Test func add_enterAPairingCode_keepsItsSegmentForTheSignInStep() async {
        let viewModel = makeViewModel(probe: ScriptedHostProbe())
        viewModel.showPairingCodeForm()
        #expect(viewModel.addStep == .address)
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .signIn)
        #expect(viewModel.credentialSegment == .pairingCode)
    }

    @Test func add_rejectedSignIn_errorClearsWhenThePasswordChanges() async {
        let viewModel = makeViewModel(
            probe: FakeConnectionProbeService(result: .failure(ServerProbeError.http(statusCode: 401, message: "Unauthorized")))
        )
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        viewModel.password = "wrong"
        #expect(await viewModel.submit() == false)
        #expect(viewModel.passwordError?.resolved == "Authentication failed")
        #expect(viewModel.snackbar == nil)
        viewModel.password = "wrong2"
        #expect(viewModel.passwordError == nil)
    }

    @Test func add_unreachableOnTheSignInStep_goesBackToTheAddressWithItsError() async {
        // Asks for a sign-in, then goes down once the password arrives.
        let probe = ScriptedHostProbe(authenticated: .failure(ServerProbeError.transport("down")))
        let viewModel = makeViewModel(probe: probe)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .signIn)

        viewModel.password = "secret"
        #expect(await viewModel.submit() == false)
        #expect(viewModel.addStep == .address)
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")
        #expect(viewModel.snackbar == nil)
        viewModel.baseURL = "http://10.0.0.2:4096/"
        #expect(viewModel.hostError == nil)
    }

    @Test func add_unreachableThenANewAddress_signsInAndConnects() async {
        let store = RecordingConnectionProfileStore()
        let viewModel = makeViewModel(probe: ScriptedHostProbe(transportHosts: ["10.0.0.1"]), store: store)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        #expect(await viewModel.submit() == false)
        #expect(viewModel.addStep == .address)
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")

        // Editing the address clears the old answer.
        viewModel.baseURL = "http://10.0.0.2:4096/"
        #expect(viewModel.hostError == nil)
        #expect(await viewModel.submit() == false)
        #expect(viewModel.addStep == .signIn)
        #expect(viewModel.hostError == nil)

        viewModel.password = "secret"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .details)
        #expect(viewModel.hostError == nil)
        #expect(viewModel.passwordError == nil)
        #expect(store.saved.last?.baseURL == "http://10.0.0.2:4096/")
    }

    @Test func add_newCheckClearsTheEarlierAddressError() async {
        let probe = GatedHostProbe(gatedHost: "10.0.0.1")
        probe.open()
        let viewModel = makeViewModel(probe: probe)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")

        // Same address again: the error goes as soon as the new check starts.
        probe.close()
        let second = Task { await viewModel.submit() }
        await probe.waitUntilEntered()
        #expect(viewModel.isBusy)
        #expect(viewModel.hostError == nil)
        probe.open()
        _ = await second.value
        #expect(viewModel.hostError?.resolved == "Unable to reach the server")
    }

    @Test func add_lateAnswerForTheOldAddress_doesNotOverwriteTheNewOne() async {
        let probe = GatedHostProbe(gatedHost: "10.0.0.1")
        let viewModel = makeViewModel(probe: probe)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        let first = Task { await viewModel.submit() }
        await probe.waitUntilEntered()
        #expect(viewModel.isBusy)

        // A new address drops the check in flight.
        viewModel.baseURL = "http://10.0.0.2:4096/"
        #expect(viewModel.isBusy == false)
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .signIn)

        // The old address answers late, as unreachable.
        probe.open()
        #expect(await first.value == false)
        #expect(viewModel.addStep == .signIn)
        #expect(viewModel.hostError == nil)
        #expect(viewModel.isBusy == false)

        viewModel.password = "secret"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .details)
        #expect(viewModel.hostError == nil)
    }

    @Test(arguments: PairingStage.allCases, [false, true])
    func add_addressChangedDuringPairing_dropsTheLateAnswer(stage: PairingStage, fails: Bool) async {
        let old = CheckGate()
        let newer = CheckGate()
        let store = RecordingConnectionProfileStore()
        let viewModel = makePairingSetupViewModel(
            probe: ClosureProbe { connection in
                guard let password = connection.password, !password.isEmpty else {
                    throw ServerProbeError.http(statusCode: 401, message: "Unauthorized")
                }
                if password == "secret" {
                    await newer.pass()
                } else if stage == .finalProbe {
                    await old.pass()
                    if fails { throw ServerProbeError.http(statusCode: 401, message: "Unauthorized") }
                }
                return .v2
            },
            redeemer: ClosureRedeemer { _ in
                if stage == .redeem {
                    await old.pass()
                    if fails { throw PairingCodeRedeemError.expired }
                }
                return "old-token"
            },
            store: store
        )
        viewModel.showPairingCodeForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        viewModel.pairingCode = "once-code"
        let first = Task { await viewModel.submit() }
        await old.waitUntilEntered()
        #expect(viewModel.isBusy)

        // A new address drops the check in flight, and a newer check takes over.
        viewModel.baseURL = "http://10.0.0.2:4096/"
        viewModel.selectCredentialSegment(.password)
        viewModel.password = "secret"
        let second = Task { await viewModel.submit() }
        await newer.waitUntilEntered()

        await old.open()
        #expect(await first.value == false)
        #expect(viewModel.state == .connecting)
        #expect(viewModel.password == "secret")
        #expect(viewModel.snackbar == nil)
        #expect(viewModel.passwordError == nil)
        #expect(store.saved.isEmpty)

        await newer.open()
        _ = await second.value
        #expect(viewModel.isBusy == false)
        #expect(store.saved.map(\.baseURL) == ["http://10.0.0.2:4096/"])
        #expect(store.saved.map(\.password) == ["secret"])
    }

    @Test(arguments: PairingStage.allCases, [false, true])
    func secondScanDuringPairing_dropsTheLateAnswerOfTheFirst(stage: PairingStage, fails: Bool) async {
        let old = CheckGate()
        let viewModel = makePairingSetupViewModel(
            probe: ClosureProbe { connection in
                guard let password = connection.password, !password.isEmpty else {
                    throw ServerProbeError.http(statusCode: 401, message: "Unauthorized")
                }
                if stage == .finalProbe, password == "first" {
                    await old.pass()
                    if fails { throw ServerProbeError.transport("down") }
                }
                return .v2
            },
            redeemer: ClosureRedeemer { code in
                if stage == .redeem, code == "first" {
                    await old.pass()
                    if fails { throw PairingCodeRedeemError.expired }
                }
                return code
            },
            store: RecordingConnectionProfileStore()
        )
        let first = Task {
            await viewModel.applyPairingQR(#"{"code":"first","urls":["http://10.0.0.1:4096"]}"#)
        }
        await old.waitUntilEntered()
        await viewModel.applyPairingQR(#"{"code":"second","urls":["http://10.0.0.2:4096"]}"#)
        #expect(viewModel.qrPairingReady)

        await old.open()
        await first.value
        #expect(viewModel.qrPairingReady)
        #expect(viewModel.usesQRLayout)
        #expect(viewModel.baseURL == "http://10.0.0.2:4096/")
        #expect(viewModel.password == "second")
        #expect(viewModel.snackbar == nil)
    }

    @Test(arguments: LeftStage.allCases, [false, true])
    func leftDuringACheck_savesNothingAndDoesNotClose(stage: LeftStage, edit: Bool) async {
        // Edit server has no address step.
        if edit, stage == .address { return }
        let gate = CheckGate()
        let store = RecordingConnectionProfileStore()
        let viewModel = makePairingSetupViewModel(
            probe: ClosureProbe { connection in
                if (connection.password ?? "").isEmpty {
                    guard stage == .address else {
                        throw ServerProbeError.http(statusCode: 401, message: "Unauthorized")
                    }
                    await gate.pass()
                } else if stage != .redeem {
                    await gate.pass()
                }
                return .v2
            },
            redeemer: ClosureRedeemer { _ in
                if stage == .redeem { await gate.pass() }
                return "late-token"
            },
            store: store
        )
        if edit {
            viewModel.configure(initialProfile: Self.savedMini, mode: .edit)
        } else {
            viewModel.showHostPasswordForm()
            viewModel.baseURL = "http://10.0.0.8:4096/"
            if stage != .address {
                _ = await viewModel.submit()
                #expect(viewModel.addStep == .signIn)
            }
        }
        switch stage {
        case .address:
            break
        case .password:
            viewModel.password = "typed-password"
        case .redeem, .finalProbe:
            viewModel.selectCredentialSegment(.pairingCode)
            viewModel.pairingCode = "once-code"
        }
        let step = viewModel.addStep
        let check = Task { await viewModel.submit() }
        await gate.waitUntilEntered()
        #expect(viewModel.isBusy)

        #expect(viewModel.navigateBack() == false)
        #expect(viewModel.isBusy == false)
        await gate.open()
        #expect(await check.value == false)
        #expect(store.saved.isEmpty)
        #expect(viewModel.addStep == step)
        #expect(viewModel.isBusy == false)
        #expect(viewModel.snackbar == nil)
        #expect(viewModel.changedAfterLeaving == false)
    }

    @Test func edit_leftDuringTheSave_finishesItWithoutClosing() async {
        let gate = CheckGate()
        let store = RecordingConnectionProfileStore()
        store.writeGate = gate
        let viewModel = makeViewModel(
            probe: FakeConnectionProbeService(result: .success(.v2)),
            store: store,
            initialProfile: Self.savedMini
        )
        viewModel.password = "new-password"
        let save = Task { await viewModel.submit() }
        await gate.waitUntilEntered()
        #expect(viewModel.state == .saving)

        #expect(viewModel.navigateBack() == false)
        await gate.open()
        #expect(await save.value == false)
        #expect(store.saved.map(\.password) == ["new-password"])
        #expect(viewModel.changedAfterLeaving)
    }

    @Test func edit_leftDuringARemoval_doesNotClose() async {
        let gate = CheckGate()
        let store = RecordingConnectionProfileStore()
        store.writeGate = gate
        let viewModel = makeViewModel(
            probe: FakeConnectionProbeService(result: .success(.v2)),
            store: store,
            initialProfile: Self.savedMini
        )
        let removal = Task { await viewModel.removeConnection() }
        await gate.waitUntilEntered()
        #expect(viewModel.navigateBack() == false)
        await gate.open()
        #expect(await removal.value == false)
        #expect(viewModel.changedAfterLeaving)
    }

    @Test func add_waitsPatientlyForTheOneTypedHost() async {
        let store = RecordingConnectionProfileStore()
        let viewModel = makePairingSetupViewModel(
            probe: ImpatientProbe(patientProbe: ScriptedHostProbe()),
            redeemer: ScriptedPairingRedeemer(token: "paired-token"),
            store: store
        )
        viewModel.showPairingCodeForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .signIn)
        viewModel.pairingCode = "once-code"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .details)
        #expect(store.saved.map(\.password) == ["paired-token"])
    }

    @Test func navigateBack_stepsBackInsideAddServer() async {
        let viewModel = makeViewModel(probe: ScriptedHostProbe())
        // Entry screen: the screen closes.
        #expect(viewModel.navigateBack() == false)

        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .signIn)

        // Sign-in goes back to the address, which keeps the host.
        #expect(viewModel.navigateBack() == true)
        #expect(viewModel.addStep == .address)
        #expect(viewModel.baseURL == "http://10.0.0.1:4096/")
        #expect(viewModel.showsManualForm)

        // The address goes back to the entry screen.
        #expect(viewModel.navigateBack() == true)
        #expect(viewModel.showsInstructionEssay)
        #expect(viewModel.stepSubtitle == nil)
        #expect(viewModel.navigateBack() == false)
    }

    @Test func navigateBack_fromTheNameStep_closesAndTheServerStaysSaved() async {
        let store = RecordingConnectionProfileStore()
        let viewModel = makeViewModel(probe: FakeConnectionProbeService(result: .success(.v2)), store: store)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.showsAddDetails)
        #expect(viewModel.navigateBack() == false)
        #expect(store.saved.count == 1)
    }

    @Test func edit_opensOnDetails_andANameOnlyEditSavesWithoutAProbe() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService()
        let viewModel = makeViewModel(probe: probe, store: store, initialProfile: Self.savedMini)
        #expect(viewModel.editTab == .details)
        #expect(viewModel.stepSubtitle == nil)
        #expect(viewModel.navigateBack() == false)

        viewModel.name = "Mini two"
        #expect(await viewModel.submit() == true)
        #expect(probe.probed.isEmpty)
        #expect(store.saved.last?.name == "Mini two")
        #expect(store.saved.last?.password == "old-password")
        #expect(store.saved.last?.serverProtocol == .v1)
        #expect(viewModel.editTab == .details)
    }

    @Test func edit_nameOnlySave_ignoresAnEmptyPairingCodeOnTheOtherTab() async {
        let store = RecordingConnectionProfileStore()
        let probe = RecordingURLProbeService()
        let viewModel = makeViewModel(probe: probe, store: store, initialProfile: Self.savedMini)
        viewModel.selectEditTab(.connection)
        viewModel.selectCredentialSegment(.pairingCode)
        viewModel.selectEditTab(.details)
        viewModel.name = "Mini two"
        #expect(await viewModel.submit() == true)
        #expect(probe.probed.isEmpty)
        #expect(store.saved.last?.name == "Mini two")
    }

    @Test func edit_failedSave_showsTheConnectionTabWithTheErrorOnItsField() async {
        let store = RecordingConnectionProfileStore()
        let down = makeViewModel(
            probe: FakeConnectionProbeService(result: .failure(ServerProbeError.transport("down"))),
            store: store,
            initialProfile: Self.savedMini
        )
        down.baseURL = "http://192.168.1.9:4096/"
        #expect(down.editTab == .details)
        #expect(await down.submit() == false)
        #expect(down.editTab == .connection)
        #expect(down.hostError?.resolved == "Unable to reach the server")
        #expect(down.passwordError == nil)
        #expect(down.snackbar == nil)

        let rejected = makeViewModel(
            probe: FakeConnectionProbeService(result: .failure(ServerProbeError.http(statusCode: 401, message: "Unauthorized"))),
            store: store,
            initialProfile: Self.savedMini
        )
        rejected.password = "wrong"
        #expect(await rejected.submit() == false)
        #expect(rejected.editTab == .connection)
        #expect(rejected.hostError == nil)
        #expect(rejected.passwordError?.resolved == "Authentication failed")
        #expect(store.saved.isEmpty)
    }

    @Test func edit_changedConnection_probesWithThePassword_beforeSaving() async {
        let store = RecordingConnectionProfileStore()
        let probe = ScriptedHostProbe(authenticated: .success(.v2))
        let viewModel = makeViewModel(probe: probe, store: store, initialProfile: Self.savedMini)
        viewModel.password = "new-password"
        #expect(await viewModel.submit() == true)
        #expect(probe.connections.map(\.password) == ["new-password"])
        #expect(store.saved.last?.serverProtocol == .v2)
    }

    @Test func add_differentAddress_clearsTheTypedSignIn_andKeepsTheUsername() async {
        let viewModel = makeViewModel(probe: ScriptedHostProbe())
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        #expect(viewModel.addStep == .signIn)
        viewModel.username = "admin"
        viewModel.password = "secret"
        viewModel.pairingCode = "ABCD-1234"
        #expect(viewModel.navigateBack())

        viewModel.baseURL = "http://10.0.0.2:4096/"
        #expect(viewModel.password == "")
        #expect(viewModel.pairingCode == "")
        #expect(viewModel.passwordError == nil)
        #expect(viewModel.username == "admin")
    }

    @Test func add_differentScheme_clearsTheTypedSignIn() async {
        let viewModel = makeViewModel(probe: ScriptedHostProbe())
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        viewModel.password = "secret"
        viewModel.baseURL = "https://10.0.0.1:4096/"
        #expect(viewModel.password == "")
    }

    @Test func add_sameAddress_keepsTheTypedSignIn() async {
        let viewModel = makeViewModel(probe: ScriptedHostProbe())
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://10.0.0.1:4096/"
        _ = await viewModel.submit()
        viewModel.password = "secret"
        viewModel.pairingCode = "ABCD-1234"
        // Back and forward, and the same address written without its trailing slash.
        #expect(viewModel.navigateBack())
        viewModel.baseURL = "http://10.0.0.1:4096"
        viewModel.baseURL = "http://10.0.0.1:4096/"
        #expect(viewModel.password == "secret")
        #expect(viewModel.pairingCode == "ABCD-1234")
    }

    @Test func edit_differentAddress_keepsTheSavedSignIn() async {
        let viewModel = makeViewModel(probe: RecordingURLProbeService(), initialProfile: Self.savedMini)
        viewModel.baseURL = "http://192.168.1.9:4096/"
        #expect(viewModel.password == "old-password")
        #expect(viewModel.username == "opencode")
    }

    @Test func edit_changedConnectionWithAnEmptyPairingCode_showsTheConnectionTab() async {
        let viewModel = makeViewModel(probe: RecordingURLProbeService(), initialProfile: Self.savedMini)
        viewModel.baseURL = "http://192.168.1.9:4096/"
        viewModel.selectCredentialSegment(.pairingCode)
        #expect(await viewModel.submit() == false)
        #expect(viewModel.editTab == .connection)
        #expect(viewModel.snackbar?.text == "Enter a pairing code")
    }

    @Test func add_matchingSavedServer_doneOnTheNameStepClosesWithTheUpdatedServer() async throws {
        let store = CatalogConnectionProfileStore()
        try await store.saveProfile(Self.savedMini)
        let viewModel = makeViewModel(probe: ScriptedHostProbe(), store: store)
        viewModel.showHostPasswordForm()
        viewModel.baseURL = "http://192.168.1.2:4096/"
        _ = await viewModel.submit()
        viewModel.password = "new-password"
        _ = await viewModel.submit()
        #expect(await viewModel.confirmSaveConflict() == false)
        viewModel.name = "Mini two"
        #expect(await viewModel.submit() == true)
        let profiles = await store.listProfiles()
        #expect(profiles.count == 1)
        #expect(profiles.first?.id == "mini-id")
        #expect(profiles.first?.name == "Mini two")
        #expect(profiles.first?.password == "new-password")
    }
}
