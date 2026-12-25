package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupAxis
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputAdornment
import dev.opencode.designsystem.components.inputs.DSTextInputKind
import dev.opencode.designsystem.components.layout.DSReadableColumn
import dev.opencode.designsystem.components.layout.DSReadableColumnWidth
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import kotlinx.coroutines.delay

@Composable
internal fun SignInScreen() {
    var email by remember { mutableStateOf("sam@example.com") }
    var password by remember { mutableStateOf("paper-lantern") }
    var stay by remember { mutableStateOf(true) }
    var signingIn by remember { mutableStateOf(false) }
    val notices = rememberTapNotices()
    LaunchedEffect(signingIn) {
        if (signingIn) {
            delay(SIGN_IN_TIME)
            signingIn = false
            notices.show("Signed in", DSSnackbarTone.success)
        }
    }
    SampleScaffold(notices = notices) {
        DSReadableColumn(width = DSReadableColumnWidth.narrow) {
            ScreenColumn {
                Together {
                    DSIcon(DSGlyph.pin, size = DSIconSize.large, tone = DSIconTone.accent)
                    DSText("Trail", role = DSTextRole.display, isHeading = true)
                    DSText("Plan a walk, bring a friend.", tone = DSTextTone.muted)
                }
                DSInlineNotice("That password is not right", body = "Try again or reset it.", tone = DSInlineNoticeTone.danger)
                DSFormField("Email") {
                    DSTextInput(
                        value = email,
                        onValueChange = { email = it },
                        kind = DSTextInputKind.email,
                        adornment = DSTextInputAdornment.leadingIcon,
                        leadingIcon = DSGlyph.mail,
                    )
                }
                DSFormField(
                    label = "Password",
                    requirement = DSFormFieldRequirement.required,
                    requirementLabel = "Required",
                    helper = "At least 10 characters",
                ) {
                    DSTextInput(
                        value = password,
                        onValueChange = { password = it },
                        kind = DSTextInputKind.secure,
                        adornment = DSTextInputAdornment.leadingIcon,
                        leadingIcon = DSGlyph.lock,
                        error = true,
                    )
                }
                DSCheckbox(stay, { stay = it }, label = "Keep me signed in")
                DSButtonGroup(
                    buttons =
                        listOf(
                            DSButtonGroupItem("Sign in", { signingIn = true }, loading = signingIn),
                            DSButtonGroupItem(
                                label = "Continue with a passkey",
                                onClick = tapNotice("Continue with a passkey"),
                                emphasis = DSButtonEmphasis.secondary,
                                leadingIcon = DSGlyph.globe,
                            ),
                        ),
                    axis = DSButtonGroupAxis.stack,
                    distribution = DSButtonGroupDistribution.fill,
                )
                DSLink("Forgot your password?", tapNotice("Forgot your password?"))
            }
        }
    }
}

/** Milliseconds that signing in takes. */
private const val SIGN_IN_TIME = 1500L
