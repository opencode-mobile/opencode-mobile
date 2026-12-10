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
import androidx.compose.ui.res.pluralStringResource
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

private val LinkCardShape = RoundedCornerShape(OpenCodeRadius.small + 2.dp)
private val LinkCardMinHeight = 48.dp
private val LinkCardMarkSize = 30.dp
private val LinkCardIconSize = 16.dp

/** The cards [links] shows before the more row: all of them when expanded or when few. */
internal fun linkCardsShown(
    links: List<MarkdownLinkPreview>,
    expanded: Boolean,
): List<MarkdownLinkPreview> = if (expanded) links else links.take(LINK_CARDS_SHOWN_BEFORE_MORE)

/**
 * Link Cards: one card per web link at the end of a message, title over address, that opens the
 * link outside the app. Past [LINK_CARDS_SHOWN_BEFORE_MORE] cards a "+N more links" row shows the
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
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = LinkCardMinHeight)
                .clip(LinkCardShape)
                .background(openCodeColor("background-base"))
                .border(1.dp, openCodeColor("border-weak-base"), LinkCardShape)
                .clickable(role = Role.Button, onClick = onClick)
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = "${link.title}, ${link.displayUrl}"
                    onClick {
                        onClick()
                        true
                    }
                }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(LinkCardMarkSize)
                    .clip(OpenCodeSmallShape)
                    .background(openCodeColor("surface-raised-base")),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = OpenCodeIcons.Link,
                contentDescription = null,
                tint = openCodeColor("icon-base"),
                modifier = Modifier.size(LinkCardIconSize),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = link.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = openCodeColor("text-strong"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = link.displayUrl,
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-weak"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = OpenCodeIcons.ExternalLink,
            contentDescription = null,
            tint = openCodeColor("icon-weak-base"),
            modifier = Modifier.size(LinkCardIconSize),
        )
    }
}

internal val previewLinkCards =
    listOf(
        MarkdownLinkPreview("https://github.com/example/app/issues/12", "github.com", "example/app #12", "github.com/example/app/issues/12"),
        MarkdownLinkPreview(
            "https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events",
            "developer.mozilla.org",
            "Server-sent events",
            "developer.mozilla.org/en-US/docs/Web/API/Server-sent_events",
        ),
        MarkdownLinkPreview("http://localhost:4096/doc", "localhost", "localhost", "localhost:4096/doc"),
        MarkdownLinkPreview("https://example.com/guide", "example.com", "example.com", "example.com/guide"),
        MarkdownLinkPreview("https://example.org/changelog", "example.org", "Changelog", "example.org/changelog"),
    )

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
