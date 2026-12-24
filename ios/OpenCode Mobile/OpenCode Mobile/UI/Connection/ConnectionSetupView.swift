import AVFoundation
import SwiftUI
import UIKit
import VisionKit

struct ConnectionSetupView: View {
    @Bindable var viewModel: ConnectionSetupViewModel
    let onDismiss: () -> Void
    /// A save or removal finished after the screen closed, so the server lists need a reload.
    var onChangedAfterLeaving: () -> Void = {}
    @State private var nameFocused = false
    @State private var urlFocused = false
    @State private var usernameFocused = false
    @State private var passwordFocused = false
    @State private var pairingCodeFocused = false
    @State private var showRemoveConfirm = false
    @State private var showPairingScanner = false
    /// Field-edit Analytics fires once per field so keystrokes are not events and
    /// no field value can leak into a parameter.
    @State private var loggedBaseURLEdit = false
    @State private var loggedUsernameEdit = false
    @State private var loggedPasswordEdit = false
    /// Software-keyboard overlap. Connect is pinned only while this is zero so it
    /// is not trapped under the keys. No keyboard toolbar: iOS 26 draws that Done
    /// control as a floating pill over the primary action.
    @State private var keyboardOverlap: CGFloat = 0
    /// The Notifications screen pushed from the row, focused on this server (#1273).
    @State private var notificationsFocusID: String?
    /// The icon editor for the server being edited. Done saves the icon at once (#1218); it is
    /// device-local and not part of the form's Save.
    @State private var iconEditor: ItemIconEditorModel?
    /// Shared by the Notifications row and the screen it opens.
    @State private var notifications = NotificationsSettingsViewModel.live()

    var body: some View {
        NavigationStack {
            ZStack(alignment: .bottom) {
            VStack(spacing: 0) {
                OpenCodeTopBar(
                    title: viewModel.screenTitle,
                    subtitle: viewModel.stepSubtitle,
                    leading: .back(action: {
                        ProductAnalytics.logUserAction(
                            screenId: ProductAnalytics.Screen.connectionSetup,
                            actionId: ProductAnalytics.Action.connectionBackCancel
                        )
                        // Add server steps back inside the form first.
                        if viewModel.navigateBack() {
                            dismissKeyboard()
                        } else {
                            close()
                        }
                    }),
                    actions: removeAction,
                    showDivider: true
                )

                VStack(spacing: 0) {
                    ScrollViewReader { proxy in
                        GeometryReader { geo in
                            ScrollView {
                                ZStack(alignment: .topLeading) {
                                    Color.clear
                                        .frame(minWidth: geo.size.width, minHeight: geo.size.height)
                                        .contentShape(Rectangle())
                                        .onTapGesture(perform: dismissKeyboard)
                                    VStack(alignment: .leading, spacing: 12) {
                                        if viewModel.showsAddDetails {
                                            // Add server, last step: the server is saved; name
                                            // and icon are optional.
                                            connectedRow
                                            connectionNameField
                                            serverIconSection
                                        } else if viewModel.isEdit {
                                            editTabControl
                                            if viewModel.showsEditDetails {
                                                connectionNameField
                                                serverIconSection
                                                // A row to this server on the Notifications screen
                                                // (#1273): a choice there applies at once and isn't
                                                // part of the form Save submits.
                                                if let profileID = viewModel.notificationsProfileID {
                                                    NotificationsEditServerRow(
                                                        profileID: profileID,
                                                        model: notifications,
                                                        action: { notificationsFocusID = profileID }
                                                    )
                                                    .padding(.top, 8)
                                                }
                                            } else {
                                                connectionContent
                                            }
                                        } else {
                                            connectionContent
                                        }
                                        if !pinsPrimaryActions {
                                            connectionSetupActions
                                                .padding(.top, 4)
                                                .id(ConnectionSetupKeyboardLayout.actionsScrollID)
                                        }
                                    }
                                    .padding(.horizontal, 20)
                                    .padding(.top, 16)
                                    .padding(.bottom, 16)
                                }
                            }
                            .scrollDismissesKeyboard(.interactively)
                            .onChange(of: focusToken) { _, token in
                                scrollFocusedField(proxy, token: token)
                            }
                            .onChange(of: keyboardOverlap) { old, new in
                                guard ConnectionSetupKeyboardLayout.needsRescroll(
                                    oldOverlap: Double(old),
                                    newOverlap: Double(new)
                                ) else { return }
                                scrollFocusedField(proxy, token: focusToken)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                    if pinsPrimaryActions {
                        connectionSetupActions
                            .padding(.horizontal, 20)
                            .padding(.bottom, 24)
                    }
                }
                .openCodeReadableColumn()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }

            OpenCodeSnackbarHost(
                message: viewModel.snackbar,
                onDismissed: { viewModel.consumeSnackbar() }
            )
            .padding(.bottom, 128)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .onAppear {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.connectionSetup,
                presentation: ProductAnalytics.Presentation.fullscreen,
                trigger: ProductAnalytics.Trigger.present
            )
        }
        .onChange(of: viewModel.baseURL) { _, _ in
            logFieldEditOnce(&loggedBaseURLEdit, ProductAnalytics.Action.connectionEditBaseUrl)
            viewModel.onBaseURLChanged()
        }
        .onChange(of: viewModel.username) { _, _ in
            logFieldEditOnce(&loggedUsernameEdit, ProductAnalytics.Action.connectionEditUsername)
            viewModel.onFieldChanged()
        }
        .onChange(of: viewModel.password) { _, _ in
            logFieldEditOnce(&loggedPasswordEdit, ProductAnalytics.Action.connectionEditPassword)
            viewModel.onFieldChanged()
        }
        .onChange(of: viewModel.requestPasswordFocus) { _, needsFocus in
            guard needsFocus else { return }
            passwordFocused = true
            viewModel.consumePasswordFocusRequest()
        }
        .openCodeDialog(
            isPresented: $showRemoveConfirm,
            title: removeDialogTitle,
            subtitle: "servers.remove_dialog.message",
            primaryOption: OpenCodeDialogOption(title: "common.remove", destructive: true) {
                closeWhenDone { await viewModel.removeConnection() }
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                showRemoveConfirm = false
            }
        )
        .openCodeDialog(
            isPresented: Binding(
                get: { viewModel.cleartextWarningHosts != nil },
                set: { shown in if !shown { viewModel.dismissCleartextWarning() } }
            ),
            title: "connection.cleartext.title",
            subtitle: viewModel.cleartextWarningMessage,
            primaryOption: OpenCodeDialogOption(title: "connection.cleartext.connect_anyway") {
                closeWhenDone { await viewModel.confirmCleartextWarning() }
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                viewModel.dismissCleartextWarning()
            }
        )
        .openCodeDialog(
            isPresented: Binding(
                get: { viewModel.saveConflict != nil },
                set: { shown in if !shown { viewModel.dismissSaveConflict() } }
            ),
            title: "connection.save_conflict.title",
            subtitle: viewModel.saveConflictMessage,
            primaryOption: OpenCodeDialogOption(title: "connection.save_conflict.update") {
                closeWhenDone { await viewModel.confirmSaveConflict() }
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                viewModel.dismissSaveConflict()
            }
        )
        .fullScreenCover(isPresented: $showPairingScanner) {
            PairingQRScannerView(
                onScanned: { raw in
                    showPairingScanner = false
                    Task { await viewModel.applyPairingQR(raw) }
                },
                onDismiss: { showPairingScanner = false }
            )
        }
        .toolbar(.hidden, for: .navigationBar)
        .itemIconEditorSheet(model: $iconEditor)
        .navigationDestination(item: $notificationsFocusID) { profileID in
            NotificationsSettingsView(model: notifications, focusProfileID: profileID)
        }
        .background {
            GeometryReader { geo in
                Color.clear
                    .onReceive(
                        NotificationCenter.default.publisher(for: UIResponder.keyboardWillChangeFrameNotification)
                    ) { notification in
                        keyboardOverlap = KeyboardOverlap.amount(
                            from: notification,
                            in: geo.frame(in: .global)
                        )
                    }
                    .onReceive(
                        NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)
                    ) { _ in
                        KeyboardOverlap.noteHidden()
                        keyboardOverlap = 0
                    }
            }
        }
        }
    }

    /// The address and sign-in: Add server's steps, and Edit server's Connection tab.
    @ViewBuilder
    private var connectionContent: some View {
        if viewModel.usesQRLayout {
            savedAddressContent
            // Edit server keeps the name on its Details tab; a scanned QR names the server here.
            if !viewModel.isEdit {
                connectionNameField
            }
        } else if viewModel.showsInstructionEssay {
            instructionEssay
        } else if !viewModel.isEdit, viewModel.addStep == .signIn {
            OpenCodeInlineNotice(message: viewModel.signInNotice, variant: .banner)
            manualCredentials
        } else {
            scanQRInsteadRow
            manualHostField
            if viewModel.isEdit {
                manualCredentials
            }
        }
    }

    private var editTabControl: some View {
        OpenCodeSegmentedControl(
            options: [
                OpenCodeSegmentedControlOption(
                    id: ConnectionEditTab.details,
                    title: "connection.setup.tab.details",
                    accessibilityIdentifier: "editServerTabDetails"
                ),
                OpenCodeSegmentedControlOption(
                    id: ConnectionEditTab.connection,
                    title: "connection.setup.tab.connection",
                    accessibilityIdentifier: "editServerTabConnection"
                ),
            ],
            selection: viewModel.editTab,
            isEnabled: !viewModel.isBusy,
            onSelect: { tab in
                dismissKeyboard()
                viewModel.selectEditTab(tab)
            }
        )
    }

    private var connectedRow: some View {
        OpenCodeListItem(
            title: "connection.setup.connected_title",
            subtitle: viewModel.connectedDetail,
            style: .card,
            startDecorator: .iconCircle(.check, tone: .success)
        )
    }

    private var savedAddressContent: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let recovery = viewModel.addressRecovery {
                Text(openCode: recovery.message)
                    .font(OpenCodeTypography.body)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                Text(openCode: ConnectionSetupViewModel.savedAddressesHint(for: viewModel.serverURLs))
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.leading, 2)
                ConnectionSetupSavedAddressRows(rows: viewModel.savedAddressRows)
            }
        }
    }

    private var instructionEssay: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("connection.setup.instructions.run")
                .font(OpenCodeTypography.body)
                .foregroundStyle(OpenCodeColors.textStrong)
                .fixedSize(horizontal: false, vertical: true)
            OpenCodeCodeSnippet("opencode pair --remote")
            Text("connection.setup.instructions.first_run")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)
            VStack(alignment: .leading, spacing: 8) {
                Text("connection.setup.instructions.same_wifi_title")
                    .font(OpenCodeTypography.body)
                    .fontWeight(.semibold)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .padding(.top, 8)
                Text("connection.setup.instructions.same_wifi_body")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .fixedSize(horizontal: false, vertical: true)
                OpenCodeCodeSnippet("opencode service set hostname 0.0.0.0")
                OpenCodeCodeSnippet("opencode pair")
            }
        }
    }

    /// Always shown on the manual form, keyboard up or not, so a keyboard
    /// report never adds or removes it and the fields never move (#1084).
    private var scanQRInsteadRow: some View {
        OpenCodeListItem(
            title: "connection.setup.action.scan_qr_instead",
            subtitle: "connection.setup.scan_qr_instead_hint",
            enabled: !viewModel.isBusy,
            style: .card,
            startDecorator: .icon(.qrCode),
            accessory: .disclosure,
            action: { viewModel.showScanInstructions() }
        )
    }

    private var manualHostField: some View {
        VStack(alignment: .leading, spacing: 12) {
            OpenCodeServerAddressInput(
                value: $viewModel.baseURL,
                hint: "connection.setup.host_hint",
                accessibilityLabel: "connection.setup.host_label",
                enabled: !viewModel.isBusy,
                errorMessage: viewModel.hostError,
                // Add server's address step ends here; Edit server goes on to the sign-in fields.
                submitAction: viewModel.isEdit ? .next : .done,
                isFocused: $urlFocused,
                onSubmit: {
                    guard viewModel.isEdit else {
                        urlFocused = false
                        return
                    }
                    switch viewModel.credentialSegment {
                    case .password:
                        usernameFocused = true
                    case .pairingCode:
                        pairingCodeFocused = true
                    }
                }
            )
            .id(ConnectionSetupKeyboardLayout.urlFieldID)
            Text("connection.setup.host_help")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .padding(.leading, 2)
            if !viewModel.isEdit {
                Text("connection.setup.sign_in_next_help")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .padding(.leading, 2)
            }
        }
    }

    /// The saved server's Icon section with one row that opens the icon editor.
    @ViewBuilder
    private var serverIconSection: some View {
        if let profileID = viewModel.iconProfileID {
            let name = serverIconName
            let badge = BadgeIconResolver.shared.server(id: profileID, name: name)
            let icon = BadgeIconResolver.shared.serverIcon(profileID: profileID)
            VStack(alignment: .leading, spacing: 0) {
                OpenCodeSectionHeader(title: "item_icon.row_title", inset: .flush)
                OpenCodeListItem(
                    title: "item_icon.row_title",
                    subtitle: .verbatim(OpenCodeIconEditorCopy.summary(icon: icon, resolved: badge.accent)),
                    style: .card,
                    startDecorator: .badge(badge),
                    accessory: .disclosure,
                    action: {
                        dismissKeyboard()
                        iconEditor = ItemIconEditorModel(target: .server(
                            profileID: profileID,
                            name: name,
                            host: ConnectionProfileIdentity.hostLabel(viewModel.baseURL)
                        ))
                    }
                )
                .accessibilityIdentifier("editServerIcon")
            }
        }
    }

    private var serverIconName: String {
        let trimmed = viewModel.name.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? ConnectionProfileIdentity.hostLabel(viewModel.baseURL) : trimmed
    }

    private var connectionNameField: some View {
        OpenCodeTextInput(
            text: $viewModel.name,
            hint: "connection.setup.name_hint",
            kind: .text,
            enabled: !viewModel.isBusy,
            submitAction: .done,
            isFocused: $nameFocused,
            onSubmit: { nameFocused = false }
        )
        .id(ConnectionSetupKeyboardLayout.nameFieldID)
    }

    private var manualCredentials: some View {
        VStack(alignment: .leading, spacing: 12) {
            credentialSegmentControl
            switch viewModel.credentialSegment {
            case .password:
                OpenCodeTextInput(
                    text: $viewModel.username,
                    hint: "connection.setup.username_hint",
                    kind: .username,
                    enabled: !viewModel.isBusy,
                    submitAction: .next,
                    isFocused: $usernameFocused,
                    onSubmit: { passwordFocused = true }
                )
                .id(ConnectionSetupKeyboardLayout.usernameFieldID)
                OpenCodeTextInput(
                    text: $viewModel.password,
                    hint: "connection.setup.password_hint",
                    kind: .password,
                    enabled: !viewModel.isBusy,
                    errorMessage: viewModel.passwordError,
                    isFocused: $passwordFocused,
                    onSubmit: { passwordFocused = false }
                )
                .id(ConnectionSetupKeyboardLayout.passwordFieldID)
                Text("connection.setup.password_help")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .padding(.leading, 2)
            case .pairingCode:
                ConnectionPairingCodeField(
                    text: $viewModel.pairingCode,
                    enabled: !viewModel.isBusy,
                    isFocused: $pairingCodeFocused,
                    onSubmit: { pairingCodeFocused = false }
                )
                .id(ConnectionSetupKeyboardLayout.pairingFieldID)
                Text("connection.setup.pairing_code_help")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .padding(.leading, 2)
            }
        }
    }

    private var connectionSetupActions: some View {
        VStack(spacing: 12) {
            if viewModel.showsAddDetails || viewModel.showsEditDetails {
                // Details and the name step always end in the one primary action.
                OpenCodeButton(
                    variant: .fullWidthText(title: viewModel.detailsActionLabel),
                    enabled: viewModel.primaryEnabled
                ) {
                    closeWhenDone { await viewModel.submit() }
                }
            } else if viewModel.addressRecovery != nil {
                OpenCodeCodeSnippet("opencode pair --remote")
                OpenCodeButton(
                    variant: .fullWidthText(title: viewModel.primaryActionLabel),
                    enabled: !viewModel.isBusy,
                    action: openPairingScanner
                )
            } else if viewModel.showsInstructionEssay {
                OpenCodeButton(
                    variant: .fullWidthText(title: "connection.setup.action.scan_qr"),
                    enabled: !viewModel.isBusy,
                    action: openPairingScanner
                )
                OpenCodeButton(
                    variant: .fullWidthText(title: "connection.setup.action.enter_pairing_code"),
                    enabled: !viewModel.isBusy,
                    contrast: .low,
                    action: { viewModel.showPairingCodeForm() }
                )
                OpenCodeButton(
                    variant: .link(title: "connection.setup.action.use_host_password"),
                    enabled: !viewModel.isBusy,
                    action: { viewModel.showHostPasswordForm() }
                )
            } else {
                if viewModel.showsPrimaryAction {
                    OpenCodeButton(
                        variant: .fullWidthText(title: viewModel.primaryActionLabel),
                        enabled: viewModel.primaryEnabled
                    ) {
                        closeWhenDone { await viewModel.submit() }
                    }
                }
            }
        }
    }

    private var credentialSegmentControl: some View {
        OpenCodeSegmentedControl(
            options: [
                OpenCodeSegmentedControlOption(
                    id: ConnectionCredentialSegment.password,
                    title: "connection.setup.segment.password"
                ),
                OpenCodeSegmentedControlOption(
                    id: ConnectionCredentialSegment.pairingCode,
                    title: "connection.setup.segment.pairing_code"
                ),
            ],
            selection: viewModel.credentialSegment,
            isEnabled: !viewModel.isBusy,
            onSelect: { viewModel.selectCredentialSegment($0) }
        )
    }

    private var isKeyboardVisible: Bool {
        keyboardOverlap > 0
    }

    private var pinsPrimaryActions: Bool {
        ConnectionSetupKeyboardLayout.pinsPrimaryActions(
            keyboardVisible: isKeyboardVisible,
            fieldFocused: !focusToken.isEmpty
        )
    }

    private var focusToken: String {
        if passwordFocused { return ConnectionSetupKeyboardLayout.passwordFieldID }
        if pairingCodeFocused { return ConnectionSetupKeyboardLayout.pairingFieldID }
        if usernameFocused { return ConnectionSetupKeyboardLayout.usernameFieldID }
        if nameFocused { return ConnectionSetupKeyboardLayout.nameFieldID }
        if urlFocused { return ConnectionSetupKeyboardLayout.urlFieldID }
        return ""
    }

    private func scrollFocusedField(_ proxy: ScrollViewProxy, token: String) {
        guard !token.isEmpty else { return }
        // The actions are in the scroll content whenever a field is focused, so they can be the target.
        let target = ConnectionSetupKeyboardLayout.scrollTarget(
            fieldID: token,
            keyboardVisible: !pinsPrimaryActions
        )
        DispatchQueue.main.async {
            withAnimation(.easeOut(duration: 0.2)) {
                proxy.scrollTo(target.id, anchor: UnitPoint(x: 0.5, y: CGFloat(target.anchorY)))
            }
        }
    }

    private func dismissKeyboard() {
        urlFocused = false
        nameFocused = false
        usernameFocused = false
        passwordFocused = false
        pairingCodeFocused = false
        UIApplication.shared.sendAction(
            #selector(UIResponder.resignFirstResponder),
            to: nil,
            from: nil,
            for: nil
        )
    }

    /// Ends editing before the cover goes, so the keyboard leaves with it.
    private func close() {
        dismissKeyboard()
        onDismiss()
    }

    /// Closes the screen when `action` says so. It answers no once the screen was left, since
    /// another setup screen may be open by then.
    private func closeWhenDone(_ action: @escaping @MainActor () async -> Bool) {
        Task {
            if await action() {
                close()
            } else if viewModel.changedAfterLeaving {
                onChangedAfterLeaving()
            }
        }
    }

    private func openPairingScanner() {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.connectionSetup,
            actionId: ProductAnalytics.Action.connectionOpenPairingQR
        )
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            presentPairingScanner()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { granted in
                Task { @MainActor in
                    if granted {
                        presentPairingScanner()
                    } else {
                        viewModel.pairingQRCameraDenied()
                    }
                }
            }
        default:
            viewModel.pairingQRCameraDenied()
        }
    }

    private func presentPairingScanner() {
        if DataScannerViewController.isSupported, DataScannerViewController.isAvailable {
            showPairingScanner = true
        } else {
            viewModel.pairingQRCameraUnavailable()
        }
    }

    /// The profile name is user content and stays an argument.
    private var removeDialogTitle: OpenCodeText {
        guard !viewModel.name.isEmpty else { return "connection.setup.remove_dialog.title_unnamed" }
        let name = viewModel.name
        return OpenCodeText(LocalizedStringResource(
            "servers.remove_dialog.title_named",
            defaultValue: "Remove “\(name)”?"
        ))
    }

    private var removeAction: [OpenCodeTopBarAction] {
        guard viewModel.canRemove else { return [] }
        return [
            .icon(
                .delete,
                accessibilityLabel: "connection.setup.remove_server",
                enabled: !viewModel.isBusy,
                action: { showRemoveConfirm = true }
            ),
        ]
    }

    private struct ConnectionSetupSavedAddressRows: View {
        let rows: [ConnectionSetupAddressRow]

        var body: some View {
            VStack(spacing: 0) {
                ForEach(Array(rows.enumerated()), id: \.element.id) { index, row in
                    if index > 0 {
                        Rectangle()
                            .fill(OpenCodeColors.borderWeakerBase)
                            .frame(height: 1)
                    }
                    ConnectionSetupSavedAddressRow(row: row)
                }
            }
            .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: OpenCodeRadius.small))
            .overlay(
                RoundedRectangle(cornerRadius: OpenCodeRadius.small)
                    .stroke(OpenCodeColors.borderWeakerBase, lineWidth: 1)
            )
        }
    }

    private struct ConnectionSetupSavedAddressRow: View {
        let row: ConnectionSetupAddressRow

        var body: some View {
            HStack(alignment: .center, spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(openCode: row.title)
                        .font(OpenCodeTypography.heading)
                        .foregroundStyle(OpenCodeColors.textStrong)
                    Text(openCode: row.subtitle)
                        .font(OpenCodeTypography.bodySecondary)
                        .foregroundStyle(OpenCodeColors.textBase)
                }
                Spacer(minLength: 8)
                Text(openCode: row.badge)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(row.isCurrent ? OpenCodeColors.textStrong : OpenCodeColors.textBase)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(
                        row.isCurrent ? OpenCodeColors.surfaceBase : OpenCodeColors.surfaceInteractiveWeak,
                        in: Capsule()
                    )
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .opacity(row.dimmed ? 0.55 : 1)
            .accessibilityElement(children: .combine)
        }
    }

    private func logFieldEditOnce(_ alreadyLogged: inout Bool, _ actionId: String) {
        guard !alreadyLogged else { return }
        alreadyLogged = true
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.connectionSetup,
            actionId: actionId
        )
    }
}

#Preview("Connection Setup Create") {
    ConnectionSetupPreview(mode: .add)
        .openCodeTheme()
}

#Preview("Connection Setup Edit") {
    ConnectionSetupPreview(mode: .edit)
        .openCodeTheme()
}

private struct ConnectionSetupPreview: View {
    @State private var viewModel: ConnectionSetupViewModel

    @MainActor
    init(mode: ConnectionSetupMode) {
        _viewModel = State(initialValue: ConnectionSetupPreview.makeViewModel(mode: mode))
    }

    var body: some View {
        ConnectionSetupView(viewModel: viewModel, onDismiss: {})
    }

    @MainActor
    private static func makeViewModel(mode: ConnectionSetupMode) -> ConnectionSetupViewModel {
        let profile =
            mode == .edit
                ? ConnectionProfile(
                    baseURL: "http://192.168.1.2:4096/",
                    username: "opencode",
                    password: "",
                    id: "preview-profile",
                    name: "Mac Mini V1"
                )
                : nil
        return ConnectionSetupViewModel(
            connectionProbeService: PreviewConnectionProbeService(),
            connectionSessionCoordinator: ConnectionSessionCoordinator(
                activeConnectionManager: ActiveConnectionManager(),
                connectionProfileStore: PreviewConnectionProfileStore()
            ),
            initialProfile: profile,
            mode: mode
        )
    }
}

private struct ConnectionPairingCodeField: View {
    @Binding var text: String
    var enabled: Bool
    var isFocused: Binding<Bool>
    var onSubmit: () -> Void
    @FocusState private var focused: Bool

    var body: some View {
        TextField(String(localized: "connection.setup.pairing_code_hint", defaultValue: "Pairing code"), text: $text)
            .font(OpenCodeTypography.body)
            .foregroundStyle(OpenCodeColors.textStrong)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .focused($focused)
            .submitLabel(.done)
            .onSubmit(onSubmit)
            .padding(.horizontal, 12)
            .frame(minHeight: 48)
            .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: OpenCodeRadius.small))
            .overlay {
                RoundedRectangle(cornerRadius: OpenCodeRadius.small)
                    .stroke(focused ? OpenCodeColors.interactive : OpenCodeColors.borderWeakerBase, lineWidth: focused ? 2 : 1)
            }
            .disabled(!enabled)
            .opacity(enabled ? 1 : 0.6)
            .accessibilityLabel(Text("connection.setup.pairing_code_hint"))
            .onChange(of: focused) { _, value in
                if isFocused.wrappedValue != value {
                    isFocused.wrappedValue = value
                }
            }
            .onChange(of: isFocused.wrappedValue, initial: true) { _, value in
                if focused != value {
                    focused = value
                }
            }
    }
}

private struct PreviewConnectionProbeService: ConnectionProbing {
    func probe(connection: ServerConnection) async throws -> ServerProtocol { .v1 }
}

private struct PreviewConnectionProfileStore: ConnectionProfileStore {
    func activeProfile() async -> ConnectionProfile? { nil }
    func saveProfile(_ profile: ConnectionProfile) async {}
    func addedWorktrees(serverBaseURL: String) async -> [String] { [] }
    func addWorktree(serverBaseURL: String, worktree: String) async {}
    func removeWorktree(serverBaseURL: String, worktree: String) async {}
    func setAddedWorktrees(serverBaseURL: String, worktrees: [String]) async {}
    func clearAll() async {}
}
