package dev.opencode.mobile.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.DSTreeRow
import dev.opencode.designsystem.components.lists.DSTreeRowKind
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeFileIcon
import dev.opencode.mobile.ui.icons.OpenCodeFileIconKind
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** Indent added per tree depth level. */
val OpenCodeTreeRowIndent: Dp = 16.dp

private val TreeRowIconSize = 18.dp

enum class OpenCodeTreeRowDisclosure {
    /** Leaf row: the disclosure slot stays empty so titles align. */
    None,
    Collapsed,
    Expanded,
}

/** Leading icon of a [OpenCodeTreeRow]. */
sealed interface OpenCodeTreeRowIcon {
    /** A catalog glyph tinted with the row's icon colour. */
    data class Glyph(
        val icon: ImageVector,
    ) : OpenCodeTreeRowIcon

    /**
     * The colour [OpenCodeFileIcon] for [path]. Rows with a disclosure use the folder art,
     * open when [OpenCodeTreeRowDisclosure.Expanded].
     */
    data class FileType(
        val path: String,
    ) : OpenCodeTreeRowIcon
}

enum class OpenCodeTreeRowState {
    Normal,
    Selected,

    /** De-emphasised, for example a `.gitignore`d entry; pair with a tag. */
    Dimmed,

    /** Children are loading: shows a trailing spinner. */
    Loading,
}

/** [OpenCodeTreeRow] with a catalog glyph as its leading icon. */
@Composable
fun OpenCodeTreeRow(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    depth: Int = 0,
    subtitle: String? = null,
    disclosure: OpenCodeTreeRowDisclosure = OpenCodeTreeRowDisclosure.None,
    state: OpenCodeTreeRowState = OpenCodeTreeRowState.Normal,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
) {
    OpenCodeTreeRow(
        title = title,
        icon = OpenCodeTreeRowIcon.Glyph(icon),
        modifier = modifier,
        depth = depth,
        subtitle = subtitle,
        disclosure = disclosure,
        state = state,
        tag = tag,
        onClick = onClick,
    )
}

/**
 * One row of a hierarchical list (File Browser tree, find results). Depth indents by
 * [OpenCodeTreeRowIndent]; folders show a rotating disclosure chevron. The Design System library draws it.
 */
@Composable
fun OpenCodeTreeRow(
    title: String,
    icon: OpenCodeTreeRowIcon,
    modifier: Modifier = Modifier,
    depth: Int = 0,
    subtitle: String? = null,
    disclosure: OpenCodeTreeRowDisclosure = OpenCodeTreeRowDisclosure.None,
    state: OpenCodeTreeRowState = OpenCodeTreeRowState.Normal,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
) {
    require(title.isNotBlank()) { "Tree Row requires a non-blank title" }
    val selected = state == OpenCodeTreeRowState.Selected
    val isBranch = disclosure != OpenCodeTreeRowDisclosure.None
    val resolvedSubtitle = subtitle?.takeIf { it.isNotBlank() }
    val expandedLabel = stringResource(R.string.common_expanded)
    val collapsedLabel = stringResource(R.string.common_collapsed)
    OpenCodeLibraryPress {
        DSTreeRow(
            title = title,
            onClick = onClick,
            modifier =
                modifier
                    .treeRowInset()
                    .clip(OpenCodeSmallShape)
                    .then(if (onClick != null) Modifier.openCodeControl() else Modifier)
                    .semantics {
                        this.selected = selected
                        when (disclosure) {
                            OpenCodeTreeRowDisclosure.Expanded -> stateDescription = expandedLabel
                            OpenCodeTreeRowDisclosure.Collapsed -> stateDescription = collapsedLabel
                            OpenCodeTreeRowDisclosure.None -> Unit
                        }
                    },
            kind = if (isBranch) DSTreeRowKind.branch else DSTreeRowKind.leaf,
            depth = depth.coerceAtLeast(0),
            expanded = disclosure == OpenCodeTreeRowDisclosure.Expanded,
            selected = selected,
            trailing = if (state == OpenCodeTreeRowState.Loading) ({ TreeRowSpinner() }) else null,
            leading = { TreeRowPicture(icon, disclosure, selected) },
            subtitle = resolvedSubtitle,
            titleMaxLines = 1,
            subtitleMaxLines = 1,
            offersExpand = false,
            tagContent = tag?.let { { OpenCodeTag(title = it) } },
            dimmed = state == OpenCodeTreeRowState.Dimmed,
            accessibilityLabel = listOfNotNull(title, if (isBranch) "folder" else null, resolvedSubtitle, tag).joinToString(", "),
        )
    }
}

/**
 * Keeps the row's shape 8 dp from both edges. The library lets the shape reach past the row's content, by 2 dp at the start and
 * 8 dp at the end, so the content is inset by that much more. Each length is rounded to pixels as the library rounds it.
 */
@Composable
private fun Modifier.treeRowInset(): Modifier =
    with(LocalDensity.current) {
        val edge = 8.dp.roundToPx()
        val reachStart = 2.dp.roundToPx()
        val reachBoth = (2.dp + 8.dp).roundToPx()
        padding(start = (edge + reachStart).toDp(), end = (edge + reachBoth - reachStart).toDp())
    }

@Composable
private fun TreeRowPicture(
    icon: OpenCodeTreeRowIcon,
    disclosure: OpenCodeTreeRowDisclosure,
    selected: Boolean,
) {
    val isBranch = disclosure != OpenCodeTreeRowDisclosure.None
    when (icon) {
        is OpenCodeTreeRowIcon.Glyph ->
            Icon(
                imageVector = icon.icon,
                contentDescription = null,
                modifier = Modifier.size(TreeRowIconSize),
                tint = openCodeColor(if (selected) "icon-strong-base" else "icon-base"),
            )
        is OpenCodeTreeRowIcon.FileType ->
            OpenCodeFileIcon(
                path = icon.path,
                kind = if (isBranch) OpenCodeFileIconKind.Directory else OpenCodeFileIconKind.File,
                expanded = disclosure == OpenCodeTreeRowDisclosure.Expanded,
                size = TreeRowIconSize,
            )
    }
}

/** The app's own, since the library's spinner of a row has no ring behind it. */
@Composable
private fun TreeRowSpinner() =
    CircularProgressIndicator(
        modifier = Modifier.size(14.dp),
        strokeWidth = 2.dp,
        color = openCodeColor("text-base"),
        trackColor = openCodeColor("border-weaker-base"),
    )

@Preview(showBackground = true, name = "Tree Row")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Tree Row Dark")
@Composable
private fun OpenCodeTreeRowPreview() {
    OpenCodeTheme {
        Column {
            OpenCodeTreeRow("src", OpenCodeIcons.Folder, disclosure = OpenCodeTreeRowDisclosure.Expanded)
            OpenCodeTreeRow("main.kt", OpenCodeIcons.Description, depth = 1, state = OpenCodeTreeRowState.Selected)
            OpenCodeTreeRow(
                "build",
                OpenCodeIcons.Folder,
                disclosure = OpenCodeTreeRowDisclosure.Collapsed,
                state = OpenCodeTreeRowState.Dimmed,
                tag = "ignored",
            )
            OpenCodeTreeRow(
                "docs",
                OpenCodeIcons.Folder,
                disclosure = OpenCodeTreeRowDisclosure.Expanded,
                state = OpenCodeTreeRowState.Loading,
            )
            OpenCodeTreeRow("Button.kt", OpenCodeIcons.Description, subtitle = "ui/components")
        }
    }
}
