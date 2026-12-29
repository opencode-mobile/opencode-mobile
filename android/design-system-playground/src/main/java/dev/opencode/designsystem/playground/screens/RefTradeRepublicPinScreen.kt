package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSLinkEmphasis
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.inputs.DSCodeInput
import dev.opencode.designsystem.components.inputs.DSCodeInputKind
import dev.opencode.designsystem.components.inputs.DSCodeInputLength
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSScreenScaffoldPlacement
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme

private const val LONG = 4

/** A short code, made for Trade Republic in dark. */
@Composable
internal fun RefTradeRepublicPinScreen(onBack: () -> Unit) {
    val notices = rememberTapNotices()
    val space = DSTheme.space
    var pin by sample("pin") { "27" }
    val unlocked = { notices.show("Unlocked", DSSnackbarTone.success) }
    SampleScaffold(
        notices = notices,
        placement = DSScreenScaffoldPlacement.spread,
        foot = {
            ScreenColumn {
                // It stands about half way between the title and the keys.
                Column(
                    Modifier.fillMaxWidth().padding(bottom = space.xxl * 3),
                    Arrangement.spacedBy(space.xl),
                    Alignment.CenterHorizontally,
                ) {
                    DSCodeInput(
                        value = pin,
                        onValueChange = { pin = it },
                        length = DSCodeInputLength.four,
                        kind = DSCodeInputKind.secure,
                        accessibilityLabel = "Four digits",
                        onComplete = { unlocked() },
                    )
                    DSLink(
                        "Answer the riddle",
                        tapNotice("Answer the riddle"),
                        emphasis = DSLinkEmphasis.quiet,
                        trailingIcon = DSGlyph.chevronRight,
                    )
                }
                DSLink(
                    "Pick another",
                    tapNotice("Pick another"),
                    placement = DSLinkPlacement.inline,
                    before = "Not your jar? ",
                    sentenceRole = DSTextRole.caption,
                    sentenceTone = DSTextTone.muted,
                )
                Keys(
                    onDigit = {
                        pin = (pin + it).take(LONG)
                        if (pin.length == LONG) unlocked()
                    },
                    onBack = { pin = pin.dropLast(1) },
                )
                DSIconButton(DSGlyph.chevronLeft, "Back", onBack, look = DSIconButtonLook.own("traderepublic.foot"))
            }
        },
    ) { DSPageHeader("What opens the jar?") }
}

/** The digits as on a phone. The last one goes with the arrow. */
@Composable
private fun Keys(
    onDigit: (Int) -> Unit,
    onBack: () -> Unit,
) = DSEdgeToEdge {
    Groups {
        (1..9).chunked(3).forEach { digits -> DSGrid(columns = DSGridColumns.three) { digits.forEach { Key(it, onDigit) } } }
        DSGrid(columns = DSGridColumns.three) {
            Spacer(Modifier)
            Key(0, onDigit)
            Box(contentAlignment = Alignment.Center) {
                DSIconButton(
                    DSGlyph.arrowLeft,
                    "Take back the last digit",
                    onBack,
                    emphasis = DSIconButtonEmphasis.tertiary,
                    size = DSIconButtonSize.large,
                )
            }
        }
    }
}

@Composable
private fun Key(
    digit: Int,
    onDigit: (Int) -> Unit,
) = DSButton(
    "$digit",
    { onDigit(digit) },
    emphasis = DSButtonEmphasis.tertiary,
    width = DSButtonWidth.fill,
    look = DSButtonLook.own("traderepublic.key"),
)
