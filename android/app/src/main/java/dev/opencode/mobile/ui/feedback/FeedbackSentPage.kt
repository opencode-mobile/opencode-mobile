package dev.opencode.mobile.ui.feedback

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.feedback.FeedbackGitHubLinks
import dev.opencode.mobile.domain.feedback.FeedbackKind
import dev.opencode.mobile.theme.CodeTextStyle
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** The sent page (#1151): thanks, then the GitHub issue as it is posted, found later, or still posting. */
@Composable
internal fun FeedbackSentBody(
    kind: FeedbackKind,
    status: FeedbackSendStatus.Sent,
    onOpenLink: (String) -> Unit,
    onCopyLink: (String) -> Unit,
) {
    val issue = status.issue
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        OpenCodeEmptyState(
            title =
                stringResource(
                    if (issue is FeedbackIssueState.Posted) R.string.feedback_sent_github_title else R.string.feedback_sent_title,
                ),
            message = stringResource(issue.messageRes(kind)),
            icon = OpenCodeIcons.Check,
        )
        when (issue) {
            FeedbackIssueState.Posting -> PostingRow()
            is FeedbackIssueState.Posted ->
                IssueLinkRow(
                    title = stringResource(R.string.feedback_sent_issue, issue.number.toString()),
                    icon = OpenCodeIcons.MessageSquare,
                    onOpen = { onOpenLink(issue.url) },
                    onCopy = { onCopyLink(issue.url) },
                )
            is FeedbackIssueState.NotYet ->
                IssueLinkRow(
                    title = stringResource(R.string.feedback_sent_find),
                    icon = OpenCodeIcons.Search,
                    onOpen = { onOpenLink(issue.searchUrl) },
                    onCopy = { onCopyLink(issue.searchUrl) },
                )
        }
        Text(
            text = stringResource(R.string.feedback_sent_reference, status.reference),
            style = CodeTextStyle,
            color = openCodeColor("text-strong"),
            modifier =
                Modifier
                    .clip(OpenCodeSmallShape)
                    .background(openCodeColor("surface-raised-base"))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * While posting: a disabled "Getting your link…" button and a quiet Close, so waiting reads as the
 * expected path. Once there is a link: Done and the link button.
 */
@Composable
internal fun FeedbackSentActions(
    issue: FeedbackIssueState,
    onDone: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val link = issue.linkUrl
    if (link == null) {
        PostingActions(onClose = onDone)
        return
    }
    val done = stringResource(R.string.feedback_done)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.FullWidthText(done),
            contrast = OpenCodeButtonContrast.Low,
            onClick = onDone,
            modifier = Modifier.weight(1f),
        )
        OpenCodeButton(
            variant =
                OpenCodeButtonVariant.FullWidthText(
                    stringResource(
                        if (issue is FeedbackIssueState.Posted) R.string.feedback_sent_open_issue else R.string.feedback_sent_open_search,
                    ),
                ),
            onClick = { onOpenLink(link) },
            modifier = Modifier.weight(1f),
        )
    }
}

private fun FeedbackIssueState.messageRes(kind: FeedbackKind): Int =
    when (this) {
        is FeedbackIssueState.Posted -> R.string.feedback_sent_github_message
        is FeedbackIssueState.NotYet -> R.string.feedback_sent_later_message
        FeedbackIssueState.Posting ->
            when (kind) {
                FeedbackKind.Bug -> R.string.feedback_sent_bug
                FeedbackKind.Feedback -> R.string.feedback_sent_idea
            }
    }

@Composable
private fun PostingActions(onClose: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.feedback_sent_getting_link)),
            enabled = false,
            onClick = {},
        )
        OpenCodeButton(
            variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.bottom_sheet_close)),
            contrast = OpenCodeButtonContrast.Text,
            onClick = onClose,
        )
    }
}

/** The issue row's placeholder: same place and shape, filled in when the link arrives. Not tappable. */
@Composable
private fun PostingRow() {
    SentIssueRow(
        title = stringResource(R.string.feedback_sent_posting),
        icon = OpenCodeIcons.MessageSquare,
        onClick = null,
    ) {
        Box(modifier = Modifier.size(PostingTrailingSize), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(PostingSpinnerSize),
                strokeWidth = 2.dp,
                color = openCodeColor("icon-strong-base"),
            )
        }
    }
}

@Composable
private fun IssueLinkRow(
    title: String,
    icon: ImageVector,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
) {
    SentIssueRow(title = title, icon = icon, onClick = onOpen) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ContentCopy, stringResource(R.string.feedback_sent_copy_link)),
            contrast = OpenCodeButtonContrast.Low,
            onClick = onCopy,
        )
    }
}

@Composable
private fun SentIssueRow(
    title: String,
    icon: ImageVector,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit,
) {
    OpenCodeListItem(
        title = title,
        subtitle = FeedbackGitHubLinks.REPOSITORY_LABEL,
        subtitleReadsLeftToRight = true,
        style = OpenCodeListItemStyle.Card,
        startDecorator = StartDecorator.Icon(icon, null),
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 16.dp),
        trailing = trailing,
    )
}

/** The copy button's 40 dp footprint and 18 dp glyph, so the row keeps its size when the link arrives. */
private val PostingTrailingSize = 40.dp
private val PostingSpinnerSize = 18.dp

/** Opens [url] in the browser. Without a browser there is nothing to open; the copy button still works. */
internal fun openFeedbackLink(
    context: Context,
    url: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        // No app handles https links on this device.
    }
}

/** Puts [url] on the clipboard; Android 13 and later confirm it with their own overlay. */
internal fun copyFeedbackLink(
    context: Context,
    url: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("GitHub", url))
}
