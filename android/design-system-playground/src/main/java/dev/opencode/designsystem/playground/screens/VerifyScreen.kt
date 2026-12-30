package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.inputs.DSCodeInput
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.layout.DSReadableColumn
import dev.opencode.designsystem.components.layout.DSReadableColumnWidth
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.navigation.DSPageHeaderSize
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.spec.DSGlyph

/** Any six digits are right but these, so that both ends can be seen. */
private const val WRONG = "000000"
private const val DIGITS = 6

/** A code sent by email. */
@Composable
internal fun VerifyScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var code by sample("code") { "" }
    val field = remember { FocusRequester() }
    val wrong = code == WRONG
    val signIn = { notices.show("Signed in", DSSnackbarTone.success) }
    SampleScaffold(
        topBar = {
            DSTopBar(null, leading = DSTopBarLeading.back, onLeading = place.onBack, leadingLabel = "Back", scrolled = scroll.isScrolled())
        },
        scroll = scroll,
        notices = notices,
    ) {
        DSReadableColumn(width = DSReadableColumnWidth.narrow) {
            ScreenColumn {
                DSPageHeader(
                    title = "Check your email",
                    glyph = DSGlyph.mail,
                    subtitle = "Enter the six digits sent to sam@example.com.",
                    size = DSPageHeaderSize.large,
                )
                DSFormField(
                    label = "Code",
                    helper = "It is valid for ten minutes.",
                    error = if (wrong) "That code is not right. Try again." else null,
                ) {
                    DSCodeInput(
                        value = code,
                        onValueChange = { code = it },
                        modifier = Modifier.focusRequester(field),
                        onComplete = { if (it != WRONG) signIn() },
                    )
                }
                DSButton(
                    label = "Continue",
                    onClick = {
                        when {
                            code.length < DIGITS -> field.requestFocus()
                            !wrong -> signIn()
                        }
                    },
                    width = DSButtonWidth.fill,
                )
                DSLink("Send a new code", tapNotice("Send a new code"))
            }
        }
    }
}
