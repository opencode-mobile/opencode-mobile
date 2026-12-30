package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextAlign
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme

/** Something new, step by step, made for Wise in dark. */
@Composable
internal fun RefWiseIntroScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                leadingEmphasis = DSIconButtonEmphasis.secondary,
                leadingLook = DSIconButtonLook.accent,
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = {
            Changed("toolbar", "fill" to "surface") {
                DSToolbar(accessibilityLabel = "Begin") {
                    DSButtonGroup(
                        buttons = listOf(DSButtonGroupItem("Fold one", tapNotice("Fold one"))),
                        modifier = Modifier.weight(1f),
                        distribution = DSButtonGroupDistribution.fill,
                        accessibilityLabel = "Begin",
                    )
                }
            }
        },
        scroll = scroll,
    ) {
        Apart(DSTheme.space.xl) {
            Drawn(
                source = LANTERNS,
                label = "Three paper lanterns over the water",
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = DSTheme.size.touch * DRAWING_TARGETS)
                        .fillMaxWidth()
                        .aspectRatio(WIDE),
            )
            Apart(DSTheme.space.xxl) {
                DSText("Light up the old quay tonight", Modifier.fillMaxWidth(), role = DSTextRole.display, align = DSTextAlign.center)
                Features(
                    Triple(DSGlyph.palette, "Pick a colour that your whole street can agree on", ""),
                    Triple(
                        DSGlyph.edit,
                        "Write a wish inside with a soft pencil, in any language, as long as it fits on two short lines",
                        "",
                    ),
                    Triple(DSGlyph.pin, "Hang it by the water before eight", ""),
                    Triple(DSGlyph.camera, "Find it again the next day in the pictures of the morning", ""),
                )
            }
        }
    }
}

/** How many touch targets the drawing is wide. */
private const val DRAWING_TARGETS = 6

private const val WIDE = 16f / 9f

/** Three paper lanterns over the water. */
private val LANTERNS =
    drawing(
        200,
        150,
        """
        <path d="M38 128q15.5-10 31 0t31 0 31 0 31 0v12H38z" fill="#4b7fa6"/><path d="M48 138q13-7 26 0t26 0 26 0 26 0v8H48z" fill="#2f5f86"/>
        <g><path d="M92 8h16l3 8H89z" fill="#8c4a1f"/><path d="M88 16h24l5 14-5 14H88l-5-14z" fill="#f2a65a"/><path d="M96 16h8v28h-8z" fill="#ffd89a"/></g>
        <g><path d="M54 40h20l3 9H51z" fill="#5b2f66"/><path d="M50 49h28l6 17-6 17H50l-6-17z" fill="#b56ac4"/><path d="M59 49h10v34H59z" fill="#e3b4ea"/></g>
        <g><path d="M108 58h30l4 12h-38z" fill="#8c2f39"/><path d="M103 70h40l9 25-9 25h-40l-9-25z" fill="#ec6a52"/><path d="M116 70h14v50h-14z" fill="#ffc2a8"/></g>
        """,
    )
