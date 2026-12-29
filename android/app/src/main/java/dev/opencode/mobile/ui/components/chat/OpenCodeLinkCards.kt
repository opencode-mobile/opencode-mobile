package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.icon.BadgeColorAssignment
import dev.opencode.mobile.markdown.MarkdownLinkKind
import dev.opencode.mobile.markdown.MarkdownLinkPreview
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.badgeColors
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** Cards shown before the rest fold behind a "+N more links" row. */
const val LINK_CARDS_SHOWN_BEFORE_MORE = 3

private val LinkCardShape = RoundedCornerShape(OpenCodeRadius.small)
private val LinkCardMinHeight = 48.dp
private val LinkCardTileSize = 30.dp
private val LinkCardIconSize = 18.dp

/** The cards [links] shows before the more row: all of them when expanded or when few. */
internal fun linkCardsShown(
    links: List<MarkdownLinkPreview>,
    expanded: Boolean,
): List<MarkdownLinkPreview> = if (expanded) links else links.take(LINK_CARDS_SHOWN_BEFORE_MORE)

/**
 * Link Cards: one card per web link in a message, at its end, that opens the link
 * outside the app. Past [LINK_CARDS_SHOWN_BEFORE_MORE] cards a "+N more links" row shows the
 * rest. Draws nothing for no links.
 */
@Composable
fun OpenCodeLinkCards(
    links: List<MarkdownLinkPreview>,
    modifier: Modifier = Modifier,
    onOpen: ((String) -> Unit)? = null,
) {
    if (links.isEmpty()) return
    val externalOpener = LocalExternalOpener.current
    val open = onOpen ?: { url: String -> externalOpener.open(ExternalTarget.Web(url)) }
    var expanded by rememberSaveable(links.map { it.url }) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        linkCardsShown(links, expanded).forEach { link ->
            LinkCard(link = link, onClick = { open(link.url) })
        }
        val hidden = links.size - LINK_CARDS_SHOWN_BEFORE_MORE
        if (!expanded && hidden > 0) {
            val label = pluralStringResource(R.plurals.component_link_cards_more, hidden, hidden)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = openCodeColor("text-weak"),
                modifier =
                    Modifier
                        .clip(OpenCodeSmallShape)
                        .clickable(role = Role.Button, onClick = { expanded = true })
                        .padding(horizontal = 2.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LinkCard(
    link: MarkdownLinkPreview,
    onClick: () -> Unit,
) {
    val subtitle = link.subtitle()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = LinkCardMinHeight)
                .clip(LinkCardShape)
                .background(openCodeColor("background-base"))
                .border(1.dp, openCodeColor("markdown-code-border"), LinkCardShape)
                .clickable(role = Role.Button, onClick = onClick)
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = "${link.title}, $subtitle"
                    onClick {
                        onClick()
                        true
                    }
                }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LinkCardTile(link)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = link.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = openCodeColor("text-strong"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-weak"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MarkdownLinkPreview.subtitle(): String =
    when (kind) {
        MarkdownLinkKind.PullRequest -> stringResource(R.string.component_link_card_pull_request, place)
        MarkdownLinkKind.Issue -> stringResource(R.string.component_link_card_issue, place)
        MarkdownLinkKind.Repository -> stringResource(R.string.component_link_card_repository, place)
        MarkdownLinkKind.File -> stringResource(R.string.component_link_card_file, place)
        MarkdownLinkKind.Folder -> stringResource(R.string.component_link_card_folder, place)
        MarkdownLinkKind.Release -> stringResource(R.string.component_link_card_release, place)
        MarkdownLinkKind.Commit -> stringResource(R.string.component_link_card_commit, place)
        MarkdownLinkKind.Discussion -> stringResource(R.string.component_link_card_discussion, place)
        MarkdownLinkKind.LocalServer -> stringResource(R.string.component_link_card_local_server, place)
        MarkdownLinkKind.Web -> place
    }

/** What the link is, or its site's letter: the same letter and color wherever that site is linked. */
@Composable
private fun LinkCardTile(link: MarkdownLinkPreview) {
    val icon = link.kind.icon()
    val (fill, tint) =
        if (icon != null) {
            openCodeColor("surface-raised-base") to openCodeColor("icon-base")
        } else {
            BadgeColorAssignment.provisional(link.site, emptyMap()).badgeColors(LocalOpenCodeDarkTheme.current)
        }
    Box(
        modifier = Modifier.size(LinkCardTileSize).clip(OpenCodeSmallShape).background(fill),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(LinkCardIconSize))
        } else {
            BadgeGlyphText(
                glyph = BadgeGlyph.letterOf(link.site),
                letterSize = BadgeGlyphScale.Row.letter,
                emojiSize = BadgeGlyphScale.Row.emoji,
                tint = tint,
            )
        }
    }
}

private fun MarkdownLinkKind.icon(): ImageVector? =
    when (this) {
        MarkdownLinkKind.PullRequest -> OpenCodeIcons.PullRequest
        MarkdownLinkKind.Issue -> OpenCodeIcons.Issue
        MarkdownLinkKind.Repository -> OpenCodeIcons.Repository
        MarkdownLinkKind.File -> OpenCodeIcons.Description
        MarkdownLinkKind.Folder -> OpenCodeIcons.Folder
        MarkdownLinkKind.Release -> OpenCodeIcons.Tag
        MarkdownLinkKind.Commit -> OpenCodeIcons.Commit
        MarkdownLinkKind.Discussion -> OpenCodeIcons.MessageSquare
        MarkdownLinkKind.LocalServer -> OpenCodeIcons.Server
        MarkdownLinkKind.Web -> null
    }

internal val previewLinkCards =
    listOf(
        previewLinkCard("Close the stream in the background", MarkdownLinkKind.PullRequest, "pull/34"),
        previewLinkCard("example/app #12", MarkdownLinkKind.Issue, "issues/12"),
        MarkdownLinkPreview(
            url = "https://docs.example.com/guides/event-streams",
            title = "Event streams",
            place = "docs.example.com › guides",
            site = "example.com",
            kind = MarkdownLinkKind.Web,
        ),
        previewLinkCard("example/app", MarkdownLinkKind.Repository, ""),
        MarkdownLinkPreview("http://localhost:4096/doc", "localhost:4096", "localhost:4096/doc", "localhost", MarkdownLinkKind.LocalServer),
    )

private fun previewLinkCard(
    title: String,
    kind: MarkdownLinkKind,
    page: String,
) = MarkdownLinkPreview("https://github.com/example/app/$page", title, "github.com", "github.com", kind)

@Preview(showBackground = true, name = "Link Cards")
@Composable
private fun OpenCodeLinkCardsPreview() {
    OpenCodeTheme(darkTheme = true) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            OpenCodeLinkCards(links = previewLinkCards.take(2), onOpen = {})
            OpenCodeLinkCards(links = previewLinkCards, onOpen = {})
        }
    }
}
