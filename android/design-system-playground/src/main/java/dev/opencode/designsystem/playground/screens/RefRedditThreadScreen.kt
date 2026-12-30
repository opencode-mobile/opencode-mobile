package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputAdornment
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarPart
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSDividerLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSImageLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSTextInputLook
import dev.opencode.designsystem.spec.DSTopBarLook
import dev.opencode.designsystem.theme.DSTheme

/** A post's replies, made for Reddit in dark. */
@Composable
internal fun RefRedditThreadScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "g/lamps",
                leading = DSTopBarLeading.close,
                onLeading = onBack,
                leadingLabel = "Close",
                look = DSTopBarLook.small,
                scrolled = scroll.isScrolled(),
                actions =
                    listOf(
                        DSBarAction(DSGlyph.search, "Search in replies", onClick = tapNotice("Search in replies")),
                        DSBarAction(RedditGlyphs.tune, "Sort", onClick = tapNotice("Sort")),
                        DSBarAction(DSGlyph.moreVertical, "More", onClick = tapNotice("More")),
                        DSBarPart { FaceAvatar(Face(picture = 5), DSAvatarSize.small, "Your profile") },
                    ),
            )
        },
        bottomBar = {
            var reply by sample("reply") { "" }
            DSToolbar(accessibilityLabel = "Reply") {
                DSTextInput(
                    value = reply,
                    onValueChange = { reply = it },
                    modifier = Modifier.weight(1f),
                    placeholder = "Say something kind",
                    adornment = DSTextInputAdornment.leadingIcon,
                    leadingIcon = DSGlyph.plus,
                    accessibilityLabel = "Your reply",
                    look = DSTextInputLook.quiet,
                )
            }
        },
        floating = {
            DSFloatingActionButton(DSGlyph.chevronDown, "Next reply", tapNotice("Next reply"), size = DSFloatingActionButtonSize.small)
        },
        scroll = scroll,
    ) {
        Together {
            PaidPost()
            EdgeLine(DSDividerLook.own("reddit.band"))
            replies.forEach { Comment(it, isFirst = true) }
        }
    }
}

@Composable
private fun PaidPost() {
    Byline("paperharbour", "Paid post", Face(picture = 3), inset = true)
    Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xl)) {
        DSText(
            "The night boat has new blankets. They are grey, heavy and smell faintly of soap. Bring your own cup.",
            Modifier.weight(1f - PICTURE_SHARE),
            role = DSTextRole.bodyTight,
            tone = DSTextTone.soft,
        )
        Box(Modifier.weight(PICTURE_SHARE)) { DSImage(picture(4), "The harbour at dusk", look = DSImageLook.small) }
    }
    DSListGroup {
        row {
            DSListItem(
                title = "Paper Harbour Boats",
                subtitle = "Timetable, tides and soup",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.control,
                leadingContent = {
                    Box(Modifier.width(DSTheme.size.controlSm + DSTheme.space.xs)) { DSImage(picture(3), null, look = DSImageLook.small) }
                },
                trailing = DSListItemTrailing.control,
                trailingContent = {
                    DSButton(
                        label = "Look inside",
                        onClick = tapNotice("Look inside"),
                        emphasis = DSButtonEmphasis.secondary,
                        size = DSButtonSize.compact,
                        look = DSButtonLook.own("reddit.fill"),
                    )
                },
                look = DSListItemLook.own("reddit.app"),
            )
        }
    }
}

private class Reply(
    val name: String,
    val age: String,
    val face: Face,
    val votes: String,
    val words: String,
    val voted: Boolean = false,
    val tag: String? = null,
    val more: String? = null,
    val replies: List<Reply> = emptyList(),
)

private val replies =
    listOf(
        Reply(
            name = "quietgravel",
            age = "18h",
            face = Face(picture = 4),
            votes = "75",
            words = "The best part is that somebody called this in the second thread and everyone told them to calm down.",
            replies =
                listOf(
                    Reply(
                        name = "teapotweather",
                        age = "12h",
                        face = Face(initials = "TW"),
                        votes = "62",
                        voted = true,
                        words = "I love finding those old guesses after the season ends.",
                        more = "4 more replies",
                        replies =
                            listOf(
                                Reply(
                                    name = "mossandrope",
                                    age = "12h",
                                    face = Face(picture = 6),
                                    votes = "23",
                                    tag = "Author",
                                    words = "It is either a stroke of genius or the wildest idea anyone ever typed. No middle ground.",
                                    replies = listOf(Reply("lanternfish", "9h", Face(initials = "LF"), "8", "Mine was the second kind.")),
                                ),
                            ),
                    ),
                ),
        ),
        Reply("northplatform", "14h", Face(initials = "NP"), "41", "I missed it twice and I was watching for it."),
    )

/** A comment with its replies under it, each level beside a line of its own. The [isFirst] of a thread has the word on its reply button. */
@Composable
private fun Comment(
    reply: Reply,
    isFirst: Boolean,
) {
    Together {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
            Byline(reply.name, reply.age, reply.face, DSAvatarSize.small, reply.tag, inset = true) {
                QuietButton(DSGlyph.translate, "Translation for ${reply.name}", it, DSIconButtonLook.own("reddit.link"))
            }
            DSText(reply.words, role = DSTextRole.bodyTight, tone = DSTextTone.soft)
        }
        DSSplitRow(
            start = {},
            end = {
                QuietButton(DSGlyph.moreVertical, "More for ${reply.name}", look = DSIconButtonLook.quiet)
                if (isFirst) {
                    DSButton(
                        label = "Answer",
                        onClick = tapNotice("Answer"),
                        emphasis = DSButtonEmphasis.tertiary,
                        size = DSButtonSize.compact,
                        leadingIcon = RedditGlyphs.answer,
                        look = DSButtonLook.own("reddit.quiet"),
                    )
                } else {
                    QuietButton(RedditGlyphs.answer, "Answer ${reply.name}", look = DSIconButtonLook.quiet)
                }
                QuietButton(RedditGlyphs.medal, "Give an award", look = DSIconButtonLook.quiet)
                Votes(reply)
            },
        )
        if (reply.replies.isNotEmpty()) {
            BesideLine {
                Together {
                    reply.replies.forEach { Comment(it, isFirst = false) }
                    reply.more?.let {
                        DSButton(
                            it,
                            tapNotice(it),
                            emphasis = DSButtonEmphasis.tertiary,
                            size = DSButtonSize.compact,
                            leadingIcon = DSGlyph.plusCircle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Votes(reply: Reply) =
    Line(gap = DSTheme.space.none) {
        QuietButton(
            glyph = DSGlyph.blockUp,
            label = "Vote up",
            look = if (reply.voted) DSIconButtonLook.accent else DSIconButtonLook.quiet,
            glyphFill = if (reply.voted) DSIconFill.solid else DSIconFill.outline,
        )
        DSText(reply.votes, role = DSTextRole.labelSmall, tone = if (reply.voted) DSTextTone.accent else DSTextTone.muted)
        QuietButton(DSGlyph.blockDown, "Vote down", look = DSIconButtonLook.quiet)
    }

/** [content] beside a line as high as it is. */
@Composable
private fun BesideLine(content: @Composable () -> Unit) {
    val gap = DSTheme.space.lg
    Layout(contents = listOf({ DSDivider(axis = DSDividerAxis.vertical) }, content)) { (line, words), constraints ->
        // A hairline, whatever its height.
        val across = line.single().maxIntrinsicWidth(0)
        val start = across + gap.roundToPx()
        val beside = words.single().measure(Constraints.fixedWidth(constraints.maxWidth - start))
        val drawn = line.single().measure(Constraints.fixedHeight(beside.height))
        layout(constraints.maxWidth, beside.height) {
            drawn.placeRelative(0, 0)
            beside.placeRelative(start, 0)
        }
    }
}

/** How much of the width the picture of a paid post has. */
private const val PICTURE_SHARE = 0.375f
