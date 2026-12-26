package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSLinkEmphasis
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private const val COMMAND = "bun run db:reset\nbun test auth"

/** Hex Code's home while it waits for an approval, made for Hex in light. */
@Composable
internal fun RefHexScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var asking by sample("asking") { false }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Needs input",
                status = DSStatusLabelTone.warning,
                actions =
                    listOf(
                        DSBarAction(DSGlyph.target, "Goal", onClick = tapNotice("Goal")),
                        DSBarAction(DSGlyph.settings, "Settings", onClick = tapNotice("Settings")),
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { TalkBar() },
        scroll = scroll,
        notices = notices,
        scrolls = false,
    ) {
        // In the middle of the room between the bars, and from its top when there is too little.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .verticalScroll(scroll)
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .padding(vertical = DSTheme.space.md),
                Arrangement.spacedBy(DSTheme.space.xl, Alignment.CenterVertically),
            ) { Waiting { asking = true } }
        }
    }
    Covers("asking".takeIf { asking })
    ScreenPanels(place) {
        PermissionSheet(asking, { asking = false }) {
            asking = false
            notices.demo(it)
        }
    }
}

@Composable
private fun Waiting(onReview: () -> Unit) {
    ScreenColumn {
        DSText("Waiting for you · Login screen rewrite", role = DSTextRole.caption, tone = DSTextTone.subtle)
        DSText("The auth tests need a clean database. Waiting for your approval.", role = DSTextRole.display, isHeading = true)
        DSText("Next: Then run the auth tests.", tone = DSTextTone.muted)
    }
    DSMeter(0.75f, "4 of 4 · Auth tests", kind = DSMeterKind.segments, segments = 4, valueText = "")
    DSSplitRow(
        start = {
            DSStatusLabel("1 running", tone = DSStatusLabelTone.success)
            DSLink("Details", tapNotice("Details"), emphasis = DSLinkEmphasis.quiet, trailingIcon = DSGlyph.chevronRight)
        },
        end = {
            DSIcon(DSGlyph.refresh, size = DSIconSize.small, tone = DSIconTone.muted)
            DSText("now", role = DSTextRole.code, tone = DSTextTone.subtle)
        },
        endGap = DSSplitRowGap.tight,
    )
    DSInlineNotice(
        title = "Approval needed",
        body = "bun run db:reset, bun test auth",
        tone = DSInlineNoticeTone.warning,
        action = DSInlineNoticeAction.link,
        actionLabel = "Review",
        onAction = onReview,
    )
}

@Composable
private fun TalkBar() =
    DSToolbar(accessibilityLabel = "Talk") {
        DSIconButton(DSGlyph.paperclip, "Attach", tapNotice("Attach"), emphasis = DSIconButtonEmphasis.tertiary)
        DSFloatingActionButton(
            glyph = DSGlyph.mic,
            labelContent = "Hold to talk",
            onClick = tapNotice("Hold to talk"),
            modifier = Modifier.weight(1f),
            label = DSFloatingActionButtonLabel.extended,
            width = DSFloatingActionButtonWidth.fill,
        )
        DSIconButton(
            glyph = DSGlyph.stop,
            accessibilityLabel = "Stop",
            onClick = tapNotice("Stop"),
            emphasis = DSIconButtonEmphasis.danger,
            glyphFill = DSIconFill.solid,
        )
    }

@Composable
private fun PermissionSheet(
    open: Boolean,
    onClose: () -> Unit,
    onSay: (String) -> Unit,
) = DSBottomSheet(open, onClose, "Permission requested") {
    Together {
        DSText("Run a command", tone = DSTextTone.muted)
        DSCodeSnippet(COMMAND, "Copy", "Copied", kind = DSCodeSnippetKind.block)
        DSText("Always allows bun * in this project, from now on.", role = DSTextRole.caption, tone = DSTextTone.subtle)
        val instead = "Say what to do instead"
        DSActionTile(DSGlyph.mic, instead, { onSay(instead) }, Modifier.fillMaxWidth(), layout = DSActionTileLayout.inline)
        DSSplitRow(
            modifier = Modifier.padding(top = DSTheme.space.sm),
            start = { DSButton("Deny", onClose, emphasis = DSButtonEmphasis.danger, size = DSButtonSize.compact) },
            end = {
                DSButtonGroup(
                    buttons =
                        listOf(
                            DSButtonGroupItem("Always", onClose, DSButtonEmphasis.secondary),
                            DSButtonGroupItem("Allow once", onClose),
                        ),
                    size = DSButtonSize.compact,
                )
            },
        )
    }
}
