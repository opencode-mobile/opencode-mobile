package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowAlign
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.spec.DSTabsLook
import dev.opencode.designsystem.theme.DSTheme

/** A person's own page, made for Reddit in dark. */
@Composable
internal fun RefRedditProfileScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leadingContent = {
                    DSButton(
                        label = "robin_oakes",
                        onClick = tapNotice("robin_oakes"),
                        emphasis = DSButtonEmphasis.tertiary,
                        size = DSButtonSize.compact,
                        trailingIcon = DSGlyph.chevronDown,
                    )
                },
                scrolled = scroll.isScrolled(),
                actions =
                    listOf(
                        DSBarAction(DSGlyph.search, "Search your page", onClick = tapNotice("Search your page")),
                        DSBarAction(DSGlyph.settings, "Settings", onClick = tapNotice("Settings")),
                        DSBarAction(DSGlyph.moreVertical, "More", onClick = tapNotice("More")),
                    ),
            )
        },
        bottomBar = { RedditTabBar(selected = 3) },
        scroll = scroll,
    ) {
        Together {
            DSSplitRow(
                start = { FaceAvatar(Face(picture = 5), DSAvatarSize.xxl, "Your picture") },
                end = {
                    ProfileButton("Edit", DSButtonEmphasis.secondary)
                    ProfileButton("Invite", DSButtonEmphasis.primary)
                },
                align = DSSplitRowAlign.top,
            )
            Person()
            DSEdgeToEdge {
                val kinds = listOf("Diary", "Maps", "Songs", "Notes")
                DSTabs(
                    items = kinds.map { DSTabsItem(it) },
                    selected = 0,
                    onSelect = tabNotices(kinds, 0),
                    width = DSTabsWidth.fill,
                    accessibilityLabel = "Your page",
                    look = DSTabsLook.own("reddit.page"),
                )
            }
            ScreenColumn {
                DSButton(
                    label = "Only with pictures",
                    onClick = tapNotice("Only with pictures"),
                    emphasis = DSButtonEmphasis.secondary,
                    size = DSButtonSize.compact,
                    leadingIcon = RedditGlyphs.tune,
                    look = DSButtonLook.own("reddit.filter"),
                )
                Guests()
            }
            EdgeLine()
            Feed(written)
        }
    }
}

@Composable
private fun ProfileButton(
    label: String,
    emphasis: DSButtonEmphasis,
) = DSButton(label, tapNotice(label), emphasis = emphasis, size = DSButtonSize.medium, look = DSButtonLook.own("reddit.snug"))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Person() =
    Close {
        DSText("Robin of the Quay", role = DSTextRole.title)
        DSText("On the north quay since spring", role = DSTextRole.caption, tone = DSTextTone.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg)) {
            listOf("Opening hours", "Lamp list").forEach {
                DSButton(
                    label = it,
                    onClick = tapNotice(it),
                    emphasis = DSButtonEmphasis.tertiary,
                    size = DSButtonSize.compact,
                    trailingIcon = DSGlyph.chevronRight,
                    look = DSButtonLook.own("reddit.lead"),
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        ) {
            listOf("212" to "Lamps", "14" to "Quays", "38" to "Walks", "3" to "Boats").forEachIndexed { index, (value, label) ->
                if (index > 0) Box(Modifier.fillMaxRowHeight()) { DSDivider(axis = DSDividerAxis.vertical) }
                Column {
                    DSText(value, role = DSTextRole.bodyStrong)
                    DSText(label, role = DSTextRole.micro, tone = DSTextTone.muted)
                }
            }
        }
    }

@Composable
private fun Guests() {
    val words = "Guests can read this page from May"
    DSSurface(
        modifier = Modifier.fillMaxWidth(),
        level = DSSurfaceLevel.raised,
        onClick = tapNotice(words),
        look = DSSurfaceLook.own("reddit.row"),
    ) {
        Line(Modifier.fillMaxWidth(), gap = DSTheme.space.md) {
            DSIcon(DSGlyph.eye, size = DSIconSize.small)
            DSText(words, Modifier.weight(1f))
            DSIcon(DSGlyph.chevronRight, size = DSIconSize.small)
        }
    }
}

private val written =
    listOf(
        Post(
            name = "g/smallharbours",
            age = "5w",
            face = Face(picture = 3),
            title = "I counted the lamps on the north quay so that you do not have to",
            votes = "88",
            voted = true,
            replies = "31",
        ) { DSImage(picture(6), "Lit windows at night", ratio = DSImageRatio.wide) },
        Post("g/slowbread", "3mo", Face(initials = "SB"), "The apple starter: an update", votes = "140", replies = "26") {
            DSText("My grandmother was right.", tone = DSTextTone.muted)
        },
    )
