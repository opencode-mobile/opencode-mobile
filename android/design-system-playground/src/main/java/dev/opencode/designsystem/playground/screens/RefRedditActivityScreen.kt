package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSPageSection
import dev.opencode.designsystem.components.layout.DSPageSectionGround
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSImageLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSPageSectionLook
import dev.opencode.designsystem.spec.DSTabsLook

/** The page of notices, made for Reddit in dark. */
@Composable
internal fun RefRedditActivityScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "News",
                leading = DSTopBarLeading.menu,
                onLeading = tapNotice("Menu"),
                leadingLabel = "Menu",
                leadingBadge = { DSBadge(tone = DSBadgeTone.accent, accessibilityLabel = "Something new") },
                scrolled = scroll.isScrolled(),
                actions =
                    listOf(
                        DSBarAction(DSGlyph.moreVertical, "More", onClick = tapNotice("More")),
                        DSBarAction(DSGlyph.mailOpen, "Mark all as read", onClick = tapNotice("Mark all as read")),
                    ),
                below = {
                    val kinds = listOf("Unread", "Everything")
                    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                        DSTabs(
                            items = kinds.map { DSTabsItem(it) },
                            selected = 0,
                            onSelect = tabNotices(kinds, 0),
                            accessibilityLabel = "News",
                            look = DSTabsLook.own("reddit.news"),
                        )
                    }
                },
            )
        },
        bottomBar = { RedditTabBar(selected = 2) },
        scroll = scroll,
    ) {
        var answered by sample("answered") { false }
        var folded by sample("folded") { false }
        Close {
            if (!answered) Question { answered = true }
            NewsBand(news)
            DSSplitRow(
                start = { DSText("From further away", role = DSTextRole.bodyStrong) },
                end = {
                    DSIconButton(
                        glyph = if (folded) DSGlyph.chevronDown else DSGlyph.chevronUp,
                        accessibilityLabel = if (folded) "Show what is further away" else "Hide what is further away",
                        onClick = { folded = !folded },
                        emphasis = DSIconButtonEmphasis.tertiary,
                    )
                },
                glyphEdge = DSSplitRowGlyphEdge.end,
            )
            if (!folded) NewsBand(furtherAway)
        }
    }
}

@Composable
private fun Question(onDone: () -> Unit) =
    DSPageSection {
        DSCard(look = DSCardLook.quiet) {
            ScreenColumn {
                Together {
                    DSSplitRow(
                        start = { DSText("Quiet after ten?", role = DSTextRole.labelSmall) },
                        end = { QuietButton(DSGlyph.close, "Put this away", onClick = onDone) },
                        glyphEdge = DSSplitRowGlyphEdge.end,
                    )
                    DSText(
                        "What comes in at night can wait in a pile and be there with your morning coffee.",
                        role = DSTextRole.caption,
                        tone = DSTextTone.muted,
                    )
                }
                DSSplitRow(
                    start = {},
                    end = {
                        DSButton("Leave it", onDone, emphasis = DSButtonEmphasis.tertiary, size = DSButtonSize.compact, look = countLook)
                        DSButton("Hold it", tapNotice("Hold it"), size = DSButtonSize.compact, look = countLook)
                    },
                )
            }
        }
    }

private class News(
    val title: String,
    val words: String,
    val age: String,
    val face: Face,
    val picture: Int? = null,
)

private val news =
    listOf(
        News("g/smallharbours", "The harbour master has read your list of lamps and has questions", "40m", Face(picture = 3), 6),
        News(
            title = "Your loaf in g/slowbread",
            words = "Somebody baked it again with rye and it came out better. They are sorry",
            age = "5h",
            face = Face(initials = "SB"),
            picture = 1,
        ),
        News("g/hillwalking", "Fog again. Bring a whistle", "4d", Face(picture = 1), 2),
        News("Lamp of the month", "Yours came second. The winner is a bicycle light in a jam jar", "3w", Face(glyph = DSGlyph.star)),
    )

private val furtherAway =
    listOf(
        News("g/nighttrains", "Which window seat has the heater?", "6d", Face(picture = 2), 4),
        News("g/cyclecommute", "Someone knitted a cover for the bell", "2w", Face(initials = "CC"), 5),
    )

@Composable
private fun NewsBand(items: List<News>) =
    DSPageSection(ground = DSPageSectionGround.raised, look = DSPageSectionLook.own("reddit.list")) {
        DSListGroup {
            items.forEach { item ->
                row {
                    DSListItem(
                        title = item.title,
                        subtitle = item.words,
                        meta = item.age,
                        lines = DSListItemLines.three,
                        leading = DSListItemLeading.avatar,
                        leadingContent = { FaceAvatar(item.face, DSAvatarSize.small) },
                        trailing = if (item.picture == null) DSListItemTrailing.none else DSListItemTrailing.control,
                        trailingContent = item.picture?.let { { DSImage(picture(it), null, look = DSImageLook.small) } },
                        look = DSListItemLook.own("reddit.news"),
                        onClick = tapNotice(item.title),
                    )
                }
            }
        }
    }
