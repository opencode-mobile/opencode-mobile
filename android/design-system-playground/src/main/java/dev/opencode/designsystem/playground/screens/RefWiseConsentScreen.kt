package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** A question with two answers, made for Wise in dark. */
@Composable
internal fun RefWiseConsentScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(topBar = { DSTopBar(title = null, scrolled = scroll.isScrolled()) }, scroll = scroll) {
        Apart(DSTheme.space.xl) {
            ScreenColumn {
                DSPageHeader(
                    title = "May we count your steps on the coast path from now on, day and night?",
                    subtitle =
                        "Steps tell us which stretch wears out first. We add them up once a week and never look at who walked, " +
                            "or at what hour they did.",
                )
                Apart(DSTheme.space.xl) {
                    Answer(
                        answer = "With your steps",
                        glyph = DSGlyph.map,
                        title = "Holes are filled sooner",
                        words =
                            "The crew goes where most feet have been, often before the rain does. You can stop counting on any day.",
                    )
                    Answer(
                        answer = "Without them",
                        glyph = DSGlyph.calendar,
                        title = "We look twice a year",
                        words =
                            "Someone walks the whole path in spring and in autumn, with a notebook, and may miss a hole or two.",
                    )
                }
            }
            Box(Modifier.fillMaxWidth().padding(bottom = DSTheme.space.sm), Alignment.Center) {
                DSLink(
                    label = "path notes",
                    onClick = tapNotice("path notes"),
                    placement = DSLinkPlacement.inline,
                    before = "The long answer is in the ",
                    after = ".",
                )
            }
            ScreenColumn {
                DSButton("Count mine", tapNotice("Count mine"), width = DSButtonWidth.fill)
                DSButton(
                    label = "Rather not",
                    onClick = tapNotice("Rather not"),
                    emphasis = DSButtonEmphasis.tertiary,
                    width = DSButtonWidth.fill,
                    look = DSButtonLook.accent,
                )
            }
        }
    }
}

@Composable
private fun Answer(
    answer: String,
    glyph: DSGlyph,
    title: String,
    words: String,
) = Apart(DSTheme.space.xl) {
    DSSectionHeader(answer)
    Features(Triple(glyph, title, words))
}
