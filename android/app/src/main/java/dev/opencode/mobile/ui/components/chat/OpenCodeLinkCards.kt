package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import dev.opencode.mobile.markdown.MarkdownLinkKind
import dev.opencode.mobile.markdown.MarkdownLinkPreview
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** Cards shown before the rest fold behind a "+N more links" row. */
const val LINK_CARDS_SHOWN_BEFORE_MORE = 3

private val LinkCardShape = RoundedCornerShape(OpenCodeRadius.small)
private val LinkCardMinHeight = 48.dp
private val LinkCardIconSize = 20.dp

/** The cards [links] shows before the more row: all of them when expanded or when few. */
internal fun linkCardsShown(
    links: List<MarkdownLinkPreview>,
    expanded: Boolean,
): List<MarkdownLinkPreview> = if (expanded) links else links.take(LINK_CARDS_SHOWN_BEFORE_MORE)

/**
 * Link Cards: one card per pull request or issue linked in a message, at its end, that opens it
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
    val subtitle =
        when (link.kind) {
            MarkdownLinkKind.PullRequest -> stringResource(R.string.component_link_card_pull_request, link.host)
            MarkdownLinkKind.Issue -> stringResource(R.string.component_link_card_issue, link.host)
        }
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
        Icon(
            imageVector =
                when (link.kind) {
                    MarkdownLinkKind.PullRequest -> OpenCodeIcons.PullRequest
                    MarkdownLinkKind.Issue -> OpenCodeIcons.Issue
                },
            contentDescription = null,
            tint = openCodeColor("icon-base"),
            modifier = Modifier.size(LinkCardIconSize),
        )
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

internal val previewLinkCards =
    listOf(
        previewLinkCard("Close the stream in the background", MarkdownLinkKind.PullRequest, 34),
        previewLinkCard("example/app #12", MarkdownLinkKind.Issue, 12),
        previewLinkCard("example/app #13", MarkdownLinkKind.Issue, 13),
        previewLinkCard("example/app #14", MarkdownLinkKind.Issue, 14),
        previewLinkCard("example/app #35", MarkdownLinkKind.PullRequest, 35),
    )

private fun previewLinkCard(
    title: String,
    kind: MarkdownLinkKind,
    number: Int,
): MarkdownLinkPreview {
    val page = if (kind == MarkdownLinkKind.PullRequest) "pull" else "issues"
    return MarkdownLinkPreview("https://github.com/example/app/$page/$number", "github.com", title, kind)
}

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
