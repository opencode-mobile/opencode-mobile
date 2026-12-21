package dev.opencode.mobile.ui.connection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.domain.connection.PairingQRPayload
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeCodeSnippet
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStatusTone
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControl
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControlOption
import dev.opencode.mobile.ui.components.OpenCodeServerAddressInput
import dev.opencode.mobile.ui.components.OpenCodeTextInput
import dev.opencode.mobile.ui.components.OpenCodeTextInputKind
import dev.opencode.mobile.ui.components.OpenCodeTextInputSubmitAction
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve

internal fun qrAddressHint(urls: List<String>): UiText {
    val tunnel = urls.filter(PairingQRPayload::isRemoteTunnelUrl)
    val tailscale = urls.filter(PairingQRPayload::isTailscaleUrl)
    val local =
        urls.filter { url ->
            !PairingQRPayload.isTailscaleUrl(url) && !PairingQRPayload.isRemoteTunnelUrl(url)
        }
    if (tunnel.isNotEmpty() && tailscale.isEmpty() && local.isEmpty()) {
        return UiText.resource(R.string.connection_setup_addresses_hint_tunnel_only)
    }
    if (tailscale.isNotEmpty() && local.isNotEmpty() && tunnel.isEmpty()) {
        return UiText.resource(R.string.connection_setup_addresses_hint_tailscale_fallback)
    }
    return UiText.resource(R.string.connection_setup_addresses_hint_default)
}

internal fun qrAddressTitle(url: String): UiText =
    UiText.resource(
        when {
            PairingQRPayload.isTailscaleUrl(url) -> R.string.connection_setup_address_tailscale
            PairingQRPayload.isRemoteTunnelUrl(url) -> R.string.connection_setup_address_remote_tunnel
            else -> R.string.connection_setup_address_local_network
        },
    )

internal data class QrAddressRowUi(
    val title: UiText,
    val subtitle: UiText,
    val badge: UiText,
    val dimmed: Boolean,
)

internal fun qrAddressRows(uiState: ConnectionSetupUiState): List<QrAddressRowUi> {
    val chosen = if (uiState.addressProbeFinished) uiState.chosenUrl else null
    return uiState.serverUrls.map { url ->
        val normalized = ConnectionProfileIdentity.normalizeBaseUrl(url)
        val unreachable = uiState.addressProbeFinished && normalized in uiState.unreachableUrls
        val isChosen = chosen != null && ConnectionProfileIdentity.normalizeBaseUrl(chosen) == normalized
        val host = UiText.verbatim(ConnectionProfileIdentity.hostLabel(url))
        QrAddressRowUi(
            title = qrAddressTitle(url),
            subtitle = if (unreachable) UiText.resource(R.string.connection_setup_address_not_reachable, host) else host,
            badge =
                UiText.resource(
                    if (isChosen) R.string.connection_setup_address_using_now else R.string.connection_setup_address_saved,
                ),
            dimmed = unreachable,
        )
    }
}

@Composable
fun ConnectionSetupFields(
    uiState: ConnectionSetupUiState,
    onNameChanged: (String) -> Unit,
    onBaseUrlChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onCredentialSegmentChanged: (ConnectionCredentialSegment) -> Unit,
    onPairingCodeChanged: (String) -> Unit,
    onPasswordFocusConsumed: () -> Unit,
    showManualForm: Boolean,
    onScanInstead: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTabChanged: (ConnectionEditTab) -> Unit = {},
    /** The saved server's Icon section, right under Name; null hides it. */
    iconSection: (@Composable () -> Unit)? = null,
) {
    val passwordFocusRequester = remember { FocusRequester() }

    LaunchedEffect(uiState.requestPasswordFocus, uiState.credentialSegment, showManualForm) {
        if (
            uiState.requestPasswordFocus &&
            uiState.credentialSegment == ConnectionCredentialSegment.Password &&
            !uiState.usesQrLayout &&
            showManualForm
        ) {
            passwordFocusRequester.requestFocus()
            onPasswordFocusConsumed()
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
    ) {
        if (uiState.showsAddDetails) {
            // Add server, last step: the server is saved; name and icon are optional.
            OpenCodeListItem(
                title = stringResource(R.string.connection_setup_connected_title),
                subtitle = uiState.connectedDetail.resolve(),
                style = OpenCodeListItemStyle.Card,
                startDecorator =
                    StartDecorator.IconCircle(
                        imageVector = OpenCodeIcons.Check,
                        contentDescription = null,
                        tone = OpenCodeListItemStatusTone.Success,
                    ),
            )
            Spacer(modifier = Modifier.height(12.dp))
            NameAndIcon(uiState, onNameChanged, iconSection)
            return@Column
        }
        if (uiState.isEdit) {
            OpenCodeSegmentedControl(
                options =
                    listOf(
                        OpenCodeSegmentedControlOption(ConnectionEditTab.Details, stringResource(R.string.connection_setup_tab_details)),
                        OpenCodeSegmentedControlOption(
                            ConnectionEditTab.Connection,
                            stringResource(R.string.connection_setup_tab_connection),
                        ),
                    ),
                selection = uiState.editTab,
                onSelect = onEditTabChanged,
                enabled = !uiState.isBusy,
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (uiState.editTab == ConnectionEditTab.Details) {
                NameAndIcon(uiState, onNameChanged, iconSection)
                return@Column
            }
        }
        val pairAgainMessage = uiState.pairAgainMessage
        if (pairAgainMessage != null && uiState.usesQrLayout) {
            Text(
                text = pairAgainMessage.resolve(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OpenCodeCodeSnippet(code = "opencode pair --remote")
            return@Column
        }
        if (uiState.usesQrLayout) {
            Text(
                text = qrAddressHint(uiState.serverUrls).resolve(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            QrAddressGroup(qrAddressRows(uiState))
            // Edit server keeps the name on its Details tab; a scanned QR names the server here.
            if (!uiState.isEdit) {
                Spacer(modifier = Modifier.height(12.dp))
                NameAndIcon(uiState, onNameChanged, iconSection = null)
            }
            return@Column
        }
        if (!showManualForm) {
            PairingInstructions()
            return@Column
        }
        val signInStep = !uiState.isEdit && uiState.addStep == ConnectionAddStep.SignIn
        if (signInStep) {
            OpenCodeInlineNotice(
                message = uiState.signInNotice.resolve(),
                variant = OpenCodeInlineNoticeVariant.Banner,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Credentials(
                uiState = uiState,
                onUsernameChanged = onUsernameChanged,
                onPasswordChanged = onPasswordChanged,
                onCredentialSegmentChanged = onCredentialSegmentChanged,
                onPairingCodeChanged = onPairingCodeChanged,
                passwordFocusRequester = passwordFocusRequester,
            )
            return@Column
        }
        // Always shown on the manual form, keyboard up or not, so the IME never adds or
        // removes it and the fields never move (#1084).
        OpenCodeListItem(
            title = stringResource(R.string.connection_setup_action_scan_qr_instead),
            subtitle = stringResource(R.string.connection_setup_scan_qr_instead_hint),
            enabled = !uiState.isBusy,
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(imageVector = OpenCodeIcons.QrCode, contentDescription = null),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = onScanInstead,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OpenCodeServerAddressInput(
            value = uiState.baseUrl,
            onValueChange = onBaseUrlChanged,
            hint = stringResource(R.string.connection_setup_host_hint),
            accessibilityLabel = stringResource(R.string.connection_setup_host_label),
            // Add server's address step ends here; Edit server goes on to the sign-in fields.
            submitAction = if (uiState.isEdit) OpenCodeTextInputSubmitAction.Next else OpenCodeTextInputSubmitAction.Done,
            enabled = !uiState.isBusy,
            errorMessage = uiState.hostError?.resolve(),
        )
        HelpText(stringResource(R.string.connection_setup_host_help))
        if (!uiState.isEdit) {
            HelpText(stringResource(R.string.connection_setup_sign_in_next_help))
            return@Column
        }
        Spacer(modifier = Modifier.height(12.dp))
        Credentials(
            uiState = uiState,
            onUsernameChanged = onUsernameChanged,
            onPasswordChanged = onPasswordChanged,
            onCredentialSegmentChanged = onCredentialSegmentChanged,
            onPairingCodeChanged = onPairingCodeChanged,
            passwordFocusRequester = passwordFocusRequester,
        )
    }
}

@Composable
private fun HelpText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
    )
}

/** The optional name, and the Icon section once the server is saved. */
@Composable
private fun NameAndIcon(
    uiState: ConnectionSetupUiState,
    onNameChanged: (String) -> Unit,
    iconSection: (@Composable () -> Unit)?,
) {
    OpenCodeTextInput(
        value = uiState.name,
        onValueChange = onNameChanged,
        hint = stringResource(R.string.connection_setup_name_hint),
        submitAction = OpenCodeTextInputSubmitAction.Done,
        enabled = !uiState.isBusy,
    )
    iconSection?.let { section ->
        Spacer(modifier = Modifier.height(16.dp))
        section()
    }
}

/** Password / Pairing code and the fields of the chosen one. */
@Composable
private fun Credentials(
    uiState: ConnectionSetupUiState,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onCredentialSegmentChanged: (ConnectionCredentialSegment) -> Unit,
    onPairingCodeChanged: (String) -> Unit,
    passwordFocusRequester: FocusRequester,
) {
    CredentialSegmentControl(
        selected = uiState.credentialSegment,
        enabled = !uiState.isBusy,
        onSelected = onCredentialSegmentChanged,
    )
    Spacer(modifier = Modifier.height(12.dp))
    when (uiState.credentialSegment) {
        ConnectionCredentialSegment.Password -> {
            OpenCodeTextInput(
                value = uiState.username,
                onValueChange = onUsernameChanged,
                hint = stringResource(R.string.connection_setup_username_hint),
                kind = OpenCodeTextInputKind.Username,
                submitAction = OpenCodeTextInputSubmitAction.Next,
                enabled = !uiState.isBusy,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OpenCodeTextInput(
                value = uiState.password,
                onValueChange = onPasswordChanged,
                hint = stringResource(R.string.connection_setup_password_hint),
                kind = OpenCodeTextInputKind.Password,
                enabled = !uiState.isBusy,
                errorMessage = uiState.passwordError?.resolve(),
                modifier = Modifier.focusRequester(passwordFocusRequester),
            )
            HelpText(stringResource(R.string.connection_setup_password_help))
        }
        ConnectionCredentialSegment.PairingCode -> {
            OpenCodeTextInput(
                value = uiState.pairingCode,
                onValueChange = onPairingCodeChanged,
                hint = stringResource(R.string.connection_setup_pairing_code_hint),
                kind = OpenCodeTextInputKind.Url,
                enabled = !uiState.isBusy,
            )
            HelpText(stringResource(R.string.connection_setup_pairing_code_help))
        }
    }
}

@Composable
private fun PairingInstructions() {
    Text(
        text = stringResource(R.string.connection_setup_instructions_run),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(12.dp))
    OpenCodeCodeSnippet(code = "opencode pair --remote")
    Text(
        text = stringResource(R.string.connection_setup_instructions_first_run),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    Text(
        text = stringResource(R.string.connection_setup_instructions_same_wifi_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 20.dp),
    )
    Text(
        text = stringResource(R.string.connection_setup_instructions_same_wifi_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(modifier = Modifier.height(12.dp))
    OpenCodeCodeSnippet(code = "opencode service set hostname 0.0.0.0")
    Spacer(modifier = Modifier.height(8.dp))
    OpenCodeCodeSnippet(code = "opencode pair")
}

@Composable
private fun CredentialSegmentControl(
    selected: ConnectionCredentialSegment,
    enabled: Boolean,
    onSelected: (ConnectionCredentialSegment) -> Unit,
) {
    OpenCodeSegmentedControl(
        options =
            listOf(
                OpenCodeSegmentedControlOption(ConnectionCredentialSegment.Password, stringResource(R.string.connection_setup_segment_password)),
                OpenCodeSegmentedControlOption(ConnectionCredentialSegment.PairingCode, stringResource(R.string.connection_setup_segment_pairing_code)),
            ),
        selection = selected,
        onSelect = onSelected,
        enabled = enabled,
    )
}

@Composable
private fun QrAddressGroup(rows: List<QrAddressRowUi>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column {
            rows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = Dp.Hairline,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                QrAddressRow(row)
            }
        }
    }
}

@Composable
private fun QrAddressRow(row: QrAddressRowUi) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .alpha(if (row.dimmed) 0.38f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title.resolve(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = row.subtitle.resolve(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = row.badge.resolve(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
