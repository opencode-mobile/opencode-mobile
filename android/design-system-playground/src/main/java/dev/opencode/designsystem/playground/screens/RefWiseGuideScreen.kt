package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonLabel
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSelectShape
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.navigation.DSMediaHeader
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSDividerLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme

/** A trip and the money for it, made for Wise in dark. */
@Composable
internal fun RefWiseGuideScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(scroll = scroll) {
        Apart(DSTheme.space.xxl) {
            Column {
                DSMediaHeader(
                    picture = { DSImage(picture(2), "The island at dusk", ratio = DSImageRatio.free) },
                    title = "Heron Isle",
                    subtitle = "Three days on",
                    avatar = { FaceAvatar(Face(picture = 5), DSAvatarSize.xl) },
                    leading = DSTopBarLeading.back,
                    onLeading = onBack,
                    leadingLabel = "Back",
                    scrolled = scroll.isScrolled(),
                )
                Left()
            }
            Apart(DSTheme.space.xl) {
                DSGrid(columns = DSGridColumns.three) {
                    TripAction(DSGlyph.pin, "Huts near by")
                    TripAction(DSGlyph.plus, "Put some in", DSIconButtonEmphasis.primary)
                    TripAction(DSGlyph.users, "Share a bill")
                }
                DSDivider(look = DSDividerLook.strong)
            }
            Apart(DSTheme.space.xl) {
                Features(Triple(DSGlyph.moon, "Pack a torch", "The north path has no lamps, and it is dark by six."))
                Together {
                    Features(
                        Triple(
                            DSGlyph.clock,
                            "The last boat leaves at nine, from the pier by the old lighthouse",
                            "It does not wait. Whoever misses it gets soup and a bunk from the harbour master.",
                        ),
                    )
                    DSLink("See every sailing", tapNotice("See every sailing"))
                }
            }
        }
    }
}

/** What is left, and the pot it comes from. */
@Composable
private fun Left() =
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val pots = listOf("Walking money", "Boat fund")
        var pot by sample("pot") { pots.first() }
        DSSelect(
            options = pots,
            value = pot,
            onValueChange = { pot = it },
            shape = DSSelectShape.chip,
            accessibilityLabel = "Pay from",
            leading = { FaceAvatar(Face(picture = 4), DSAvatarSize.small) },
        )
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs), horizontalAlignment = Alignment.CenterHorizontally) {
            Line(gap = DSTheme.space.none) {
                DSText("Left for the trip", tone = DSTextTone.muted)
                QuietButton(DSGlyph.help, "About this amount")
            }
            DSText("64 EUR", role = DSTextRole.figure)
        }
    }

@Composable
private fun TripAction(
    glyph: DSGlyph,
    label: String,
    emphasis: DSIconButtonEmphasis = DSIconButtonEmphasis.secondary,
) = DSIconButton(
    glyph = glyph,
    accessibilityLabel = label,
    onClick = tapNotice(label),
    emphasis = emphasis,
    label = DSIconButtonLabel.below,
    look = if (emphasis == DSIconButtonEmphasis.secondary) DSIconButtonLook.own("wise.soft") else null,
)
