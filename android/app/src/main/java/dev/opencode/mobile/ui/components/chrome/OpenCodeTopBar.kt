package dev.opencode.mobile.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.navigation.DSApartFromBar
import dev.opencode.designsystem.components.navigation.DSBarPart
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarDivider
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.badgeColors
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

private val NoInsets = WindowInsets(0, 0, 0, 0)
private val TopBarLetterBadgeSize = 16.dp
private val TopBarLetterBadgeRadius = 4.dp
private val TopBarLetterGlyphSize = 9.sp

/** A minimum: with a large system font the two lines need more, and the bar grows with them. */
private val TopBarTitleBlockMinHeight = 48.dp
private val TopBarTitleChevronSize = 18.dp

/** Room the press highlight of a quiet title block keeps around its content. */
private val TopBarQuietTitleInset = 4.dp
private val TopBarQuietTitleSpacing = 6.dp
private val TopBarQuietDotSize = 7.dp
private const val TOP_BAR_STATUS_MOVE_MILLIS = 220
private const val TOP_BAR_STATUS_FADE_IN_MILLIS = 160
private const val TOP_BAR_STATUS_FADE_IN_DELAY_MILLIS = 80
private const val TOP_BAR_STATUS_FADE_OUT_MILLIS = 80

sealed interface OpenCodeTopBarSubtitleAccessory {
    data class StatusDot(
        val status: OpenCodeSessionConnectionStatus,
    ) : OpenCodeTopBarSubtitleAccessory

    /**
     * The dot sits after the title and only changes color. The status text appears under the
     * title while the connection needs attention; see [OpenCodeQuietConnectionStatusState] for
     * when. Any `subtitle` is ignored.
     */
    data class QuietStatus(
        val status: OpenCodeSessionConnectionStatus,
    ) : OpenCodeTopBarSubtitleAccessory
}

enum class OpenCodeTopBarActionStyle {
    /** Filled circles with a hairline. */
    Outlined,

    /** The same fill without the hairline, for bars whose title should lead. */
    Quiet,
}

sealed interface OpenCodeTopBarSubtitleLeading {
    data class Letter(
        val glyph: BadgeGlyph,
        val accent: LetterAccent,
    ) : OpenCodeTopBarSubtitleLeading {
        constructor(character: Char, accent: LetterAccent) : this(BadgeGlyph.letter(character), accent)
    }

    /** Worktree checkout. The icon is CallSplit; the subtitle is the checkout name. */
    data object Worktree : OpenCodeTopBarSubtitleLeading
}

sealed interface OpenCodeTopBarLeading {
    data object None : OpenCodeTopBarLeading

    /** [contentDescription] defaults to the localised "Back" (`R.string.top_bar_back`). */
    class Back(
        val onClick: () -> Unit,
        val contentDescription: String? = null,
    ) : OpenCodeTopBarLeading

    /** [contentDescription] defaults to the localised "Close" (`R.string.component_close`). */
    class Close(
        val onClick: () -> Unit,
        val contentDescription: String? = null,
    ) : OpenCodeTopBarLeading

    class CustomIcon(
        val imageVector: androidx.compose.ui.graphics.vector.ImageVector,
        val contentDescription: String,
        val onClick: () -> Unit,
    ) : OpenCodeTopBarLeading
}

sealed interface OpenCodeTopBarAction {
    class Icon(
        val imageVector: androidx.compose.ui.graphics.vector.ImageVector,
        val contentDescription: String,
        val enabled: Boolean = true,
        val onClick: () -> Unit,
    ) : OpenCodeTopBarAction

    class Label(
        val title: String,
        val enabled: Boolean = true,
        val onClick: () -> Unit,
    ) : OpenCodeTopBarAction

    /**
     * Pastes the clipboard's text: a tap reads it and hands it to [onPaste], and does nothing
     * while the clipboard holds no text. iOS draws the system paste control for the same action.
     */
    class Paste(
        val contentDescription: String,
        val enabled: Boolean = true,
        val onPaste: (String) -> Unit,
    ) : OpenCodeTopBarAction
}

/**
 * The bar at the top of a screen. The Design System library draws the bar, its title and its line; the round buttons, the paste action and
 * what stands beside the subtitle are the app's. It keeps no room for the status bar: the screens do.
 */
@Composable
fun OpenCodeTopBar(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    subtitleLeading: OpenCodeTopBarSubtitleLeading? = null,
    subtitleAccessory: OpenCodeTopBarSubtitleAccessory? = null,
    leading: OpenCodeTopBarLeading = OpenCodeTopBarLeading.None,
    actions: List<OpenCodeTopBarAction> = emptyList(),
    showDivider: Boolean = false,
    onTitleClick: (() -> Unit)? = null,
    titleMenuExpanded: Boolean = false,
    actionStyle: OpenCodeTopBarActionStyle = OpenCodeTopBarActionStyle.Outlined,
) {
    require(actions.size <= 3) { "OpenCodeTopBar supports up to 3 trailing actions." }
    require(actions.count { it is OpenCodeTopBarAction.Label } <= 1) {
        "OpenCodeTopBar supports at most 1 labeled trailing action."
    }

    val resolvedTitle = title?.takeIf { it.isNotBlank() }
    val resolvedSubtitle = subtitle?.takeIf { it.isNotBlank() }
    val resolvedLeading =
        if (resolvedSubtitle != null || subtitleAccessory != null) subtitleLeading else null

    val quietStatus = (subtitleAccessory as? OpenCodeTopBarSubtitleAccessory.QuietStatus)?.status
    if (resolvedTitle != null && quietStatus != null) {
        OpenCodeLibraryPress {
            DSTopBar(
                title = null,
                modifier = modifier,
                leadingContent = leadingControl(leading),
                actions = actions.map { action -> DSBarPart { DSApartFromBar { TrailingAction(action, actionStyle) } } },
                // The library has no place for a mark between a title and its chevron, nor a subtitle that comes and goes. So the app
                // draws the block. The bar starts it where a title starts, so the room of its press highlight reaches back from there.
                titleContent = {
                    TopBarQuietTitleBlock(
                        resolvedTitle,
                        quietStatus,
                        onTitleClick,
                        titleMenuExpanded,
                        Modifier.reachesBack(TopBarQuietTitleInset),
                    )
                },
                divider = if (showDivider) DSTopBarDivider.shown else DSTopBarDivider.hidden,
                windowInsets = NoInsets,
            )
        }
        return
    }

    val hasSubtitleLine = resolvedSubtitle != null || subtitleAccessory != null
    val block =
        if (resolvedTitle == null) {
            Modifier
        } else {
            val description = titleBlockAccessibilityLabel(resolvedTitle, resolvedSubtitle, resolvedLeading, subtitleAccessory)
            // Heard beside the words inside it, over all the room the title has.
            Modifier.fillMaxWidth().semantics { contentDescription = description }
        }
    OpenCodeLibraryPress {
        DSTopBar(
            title = resolvedTitle,
            modifier = modifier,
            subtitle = resolvedSubtitle.takeIf { resolvedTitle != null },
            leadingContent = leadingControl(leading),
            actions = actions.map { action -> DSBarPart { DSApartFromBar { TrailingAction(action, actionStyle) } } },
            titleAction = onTitleClick.takeIf { resolvedTitle != null },
            subtitleLeading = resolvedLeading?.let { mark -> { SubtitleMark(mark) } },
            subtitleTrailing =
                subtitleAccessory.takeIf { hasSubtitleLine && resolvedTitle != null }?.let { accessory ->
                    { SubtitleStatus(accessory, afterWords = resolvedSubtitle != null) }
                },
            divider = if (showDivider) DSTopBarDivider.shown else DSTopBarDivider.hidden,
            titleModifier = block,
            // The screens keep clear of the status bar and the cutout, for the bar and what is under it at once.
            windowInsets = NoInsets,
            titleIsHeading = false,
        )
    }
}

/** Starts this far before its place, and is as much wider, so that its end stays. */
private fun Modifier.reachesBack(by: Dp) =
    layout { measurable, constraints ->
        val back = by.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = back))
        layout((placeable.width - back).coerceAtLeast(0), placeable.height) { placeable.placeRelative(-back, 0) }
    }

/** Title, dot and chevron on one line, with the status text under them only while it is needed. */
@Composable
private fun TopBarQuietTitleBlock(
    title: String,
    status: OpenCodeSessionConnectionStatus,
    onTitleClick: (() -> Unit)?,
    titleMenuExpanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val displayed = rememberQuietConnectionStatus(status)
    // Both lines always have their room, so the content below never moves, at any font size.
    val twoLineHeight =
        with(LocalDensity.current) {
            MaterialTheme.typography.titleLarge.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp()
        }
    val interaction =
        if (onTitleClick != null) {
            Modifier
                .clip(OpenCodeSmallShape)
                .openCodeFocusRing(OpenCodeSmallShape)
                .clickable(role = Role.Button, onClick = onTitleClick)
        } else {
            Modifier.semantics(mergeDescendants = true) {}
        }
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Column(
            modifier =
                interaction
                    .heightIn(min = max(TopBarTitleBlockMinHeight, twoLineHeight))
                    .padding(horizontal = TopBarQuietTitleInset),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TopBarQuietTitleSpacing),
            ) {
                TopBarTitleText(title = title, modifier = Modifier.weight(1f, fill = false))
                TopBarQuietDot(status = displayed.dot)
                if (onTitleClick != null) {
                    TopBarTitleChevron(expanded = titleMenuExpanded, tint = openCodeColor("text-strong"))
                }
            }
            AnimatedVisibility(
                visible = displayed.showsText,
                enter =
                    expandVertically(tween(TOP_BAR_STATUS_MOVE_MILLIS), expandFrom = Alignment.Top) +
                        fadeIn(tween(TOP_BAR_STATUS_FADE_IN_MILLIS, delayMillis = TOP_BAR_STATUS_FADE_IN_DELAY_MILLIS)),
                exit =
                    shrinkVertically(tween(TOP_BAR_STATUS_MOVE_MILLIS), shrinkTowards = Alignment.Top) +
                        fadeOut(tween(TOP_BAR_STATUS_FADE_OUT_MILLIS)),
            ) {
                val locale = LocalConfiguration.current.locales[0]
                Text(
                    text = stringResource(displayed.text.label).replaceFirstChar { it.titlecase(locale) },
                    // The dot already says it to accessibility services.
                    modifier = Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-base"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TopBarQuietDot(status: OpenCodeSessionConnectionStatus) {
    val description = status.accessibilityLabel()
    val color by animateColorAsState(status.dotColor(), tween(TOP_BAR_STATUS_MOVE_MILLIS), label = "topBarStatusDot")
    Box(
        modifier =
            Modifier
                .size(TopBarQuietDotSize)
                .background(color, CircleShape)
                .semantics { contentDescription = description },
    )
}

@Composable
private fun TopBarTitleText(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        modifier = modifier,
        style = MaterialTheme.typography.titleLarge,
        color = openCodeColor("text-strong"),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Points up while the title's menu is open. */
@Composable
private fun TopBarTitleChevron(
    expanded: Boolean,
    tint: Color,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(TOP_BAR_STATUS_MOVE_MILLIS),
        label = "topBarTitleChevron",
    )
    Icon(
        imageVector = OpenCodeIcons.KeyboardArrowDown,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(TopBarTitleChevronSize).graphicsLayer { rotationZ = rotation },
    )
}

/** What stands before the subtitle: the project's letter, or the mark of a worktree. */
@Composable
private fun SubtitleMark(mark: OpenCodeTopBarSubtitleLeading) {
    when (mark) {
        is OpenCodeTopBarSubtitleLeading.Letter -> TopBarLetterBadge(glyph = mark.glyph, accent = mark.accent)
        OpenCodeTopBarSubtitleLeading.Worktree ->
            Icon(
                imageVector = OpenCodeIcons.CallSplit,
                contentDescription = stringResource(R.string.component_worktree),
                modifier = Modifier.size(12.dp),
                tint = openCodeColor("icon-strong-base"),
            )
    }
}

/** The connection, with a dot before it when it stands after the words of a subtitle. */
@Composable
private fun SubtitleStatus(
    accessory: OpenCodeTopBarSubtitleAccessory,
    afterWords: Boolean,
) {
    if (afterWords) {
        Text(
            text = "\u00b7",
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weaker"),
        )
    }
    when (accessory) {
        is OpenCodeTopBarSubtitleAccessory.StatusDot -> OpenCodeConnectionStatusLabel(status = accessory.status)
        // Drawn by TopBarQuietTitleBlock, never as a second line here.
        is OpenCodeTopBarSubtitleAccessory.QuietStatus -> Unit
    }
}

@Composable
private fun TopBarLetterBadge(
    glyph: BadgeGlyph,
    accent: LetterAccent,
) {
    val dark = LocalOpenCodeDarkTheme.current
    val (fill, tint) = accent.badgeColors(dark)
    val letter = glyph.text
    val isEmoji = glyph is BadgeGlyph.Emoji
    val textMeasurer = rememberTextMeasurer()
    val textStyle =
        TextStyle(
            color = tint,
            fontSize = if (isEmoji) BadgeGlyphScale.TopBar.emoji else TopBarLetterGlyphSize,
            fontWeight = if (isEmoji) FontWeight.Normal else FontWeight.Bold,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle =
                LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
        )
    Canvas(
        modifier =
            Modifier
                .size(TopBarLetterBadgeSize)
                .clip(RoundedCornerShape(TopBarLetterBadgeRadius))
                .background(fill)
                .semantics { hideFromAccessibility() },
    ) {
        val layout = textMeasurer.measure(text = AnnotatedString(letter), style = textStyle)
        if (isEmoji) {
            // An emoji is one picture across several chars: center its whole line box.
            drawText(
                textLayoutResult = layout,
                topLeft = Offset((size.width - layout.size.width) / 2f, (size.height - layout.size.height) / 2f),
            )
            return@Canvas
        }
        // Center on glyph ink bounds; layout width/side bearings leave O/etc. visually left-biased.
        val ink = layout.getBoundingBox(0)
        drawText(
            textLayoutResult = layout,
            topLeft =
                Offset(
                    x = (size.width - ink.width) / 2f - ink.left,
                    y = (size.height - ink.height) / 2f - ink.top,
                ),
        )
    }
}

@Composable
private fun titleBlockAccessibilityLabel(
    title: String,
    subtitle: String?,
    subtitleLeading: OpenCodeTopBarSubtitleLeading?,
    subtitleAccessory: OpenCodeTopBarSubtitleAccessory?,
): String {
    val parts = mutableListOf<String>()
    if (subtitle != null) {
        val letter =
            (subtitleLeading as? OpenCodeTopBarSubtitleLeading.Letter)
                ?.glyph
                ?.text
        parts +=
            when {
                letter != null -> stringResource(R.string.component_top_bar_project_subtitle, letter, subtitle)
                subtitleLeading is OpenCodeTopBarSubtitleLeading.Worktree ->
                    stringResource(R.string.component_top_bar_worktree_subtitle, subtitle)
                else -> subtitle
            }
    }
    when (subtitleAccessory) {
        is OpenCodeTopBarSubtitleAccessory.StatusDot ->
            parts += subtitleAccessory.status.accessibilityLabel()
        is OpenCodeTopBarSubtitleAccessory.QuietStatus, null -> Unit
    }
    return if (parts.isEmpty()) title else parts.joinToString(prefix = "$title, ", separator = ", ")
}

/** The button before the title, or null when there is none. The app draws it, as every other round button. */
private fun leadingControl(leading: OpenCodeTopBarLeading): (@Composable () -> Unit)? =
    if (leading == OpenCodeTopBarLeading.None) null else ({ DSApartFromBar { LeadingControl(leading) } })

@Composable
private fun LeadingControl(leading: OpenCodeTopBarLeading) {
    when (leading) {
        OpenCodeTopBarLeading.None -> Unit
        is OpenCodeTopBarLeading.Back -> {
            // ArrowBack auto-mirrors (icons/manifest.yaml), so it points to the leading edge in RTL.
            OpenCodeButton(
                variant =
                    OpenCodeButtonVariant.IconCircle(
                        OpenCodeIcons.ArrowBack,
                        leading.contentDescription ?: stringResource(R.string.top_bar_back),
                    ),
                contrast = OpenCodeButtonContrast.Low,
                onClick = leading.onClick,
            )
        }
        is OpenCodeTopBarLeading.Close ->
            OpenCodeButton(
                variant =
                    OpenCodeButtonVariant.IconCircle(
                        OpenCodeIcons.Close,
                        leading.contentDescription ?: stringResource(R.string.component_close),
                    ),
                contrast = OpenCodeButtonContrast.Low,
                onClick = leading.onClick,
            )
        is OpenCodeTopBarLeading.CustomIcon ->
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(leading.imageVector, leading.contentDescription),
                contrast = OpenCodeButtonContrast.Low,
                onClick = leading.onClick,
            )
    }
}

@Composable
private fun TrailingAction(
    action: OpenCodeTopBarAction,
    style: OpenCodeTopBarActionStyle,
) {
    val contrast =
        when (style) {
            OpenCodeTopBarActionStyle.Outlined -> OpenCodeButtonContrast.Low
            OpenCodeTopBarActionStyle.Quiet -> OpenCodeButtonContrast.Quiet
        }
    when (action) {
        is OpenCodeTopBarAction.Icon ->
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(action.imageVector, action.contentDescription),
                enabled = action.enabled,
                contrast = contrast,
                onClick = action.onClick,
            )
        is OpenCodeTopBarAction.Label ->
            OpenCodeButton(
                variant = OpenCodeButtonVariant.CompactText(action.title),
                enabled = action.enabled,
                contrast = contrast,
                onClick = action.onClick,
            )
        is OpenCodeTopBarAction.Paste -> {
            val context = LocalContext.current
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ContentPaste, action.contentDescription),
                enabled = action.enabled,
                contrast = contrast,
                onClick = { context.clipboardText()?.let(action.onPaste) },
            )
        }
    }
}

/** The clipboard's first item as text, or null when it is empty or holds no text. */
private fun Context.clipboardText(): String? {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return null
    val item = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return null
    return item.coerceToText(this)?.toString()?.takeIf { it.isNotEmpty() }
}

@Composable
private fun OpenCodeTopBarPreviewContent() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "Title only", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(title = "Component Gallery")

        Text(text = "Back + divider", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Session",
            leading = OpenCodeTopBarLeading.Back(onClick = {}),
            showDivider = true,
        )

        Text(text = "Close + icon actions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Session actions",
            leading = OpenCodeTopBarLeading.Close(onClick = {}),
            actions =
                listOf(
                    OpenCodeTopBarAction.Icon(OpenCodeIcons.Search, "Search", onClick = {}),
                    OpenCodeTopBarAction.Icon(OpenCodeIcons.MoreVert, "More actions", onClick = {}),
                ),
        )

        Text(text = "Labeled action", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Project settings",
            actions = listOf(OpenCodeTopBarAction.Label("Done", onClick = {})),
        )

        Text(text = "Disabled action", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Rename session",
            leading = OpenCodeTopBarLeading.CustomIcon(OpenCodeIcons.Edit, "Edit", onClick = {}),
            actions = listOf(OpenCodeTopBarAction.Label("Save", enabled = false, onClick = {})),
            showDivider = true,
        )

        Text(text = "Two-line title", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Session",
            subtitle = "Importing icons explanation",
            leading = OpenCodeTopBarLeading.Back(onClick = {}),
            actions = listOf(OpenCodeTopBarAction.Icon(OpenCodeIcons.MoreVert, "More actions", onClick = {})),
            showDivider = true,
        )

        Text(text = "Status subtitle", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Importing icons explanation",
            subtitleAccessory = OpenCodeTopBarSubtitleAccessory.StatusDot(OpenCodeSessionConnectionStatus.Live),
            leading = OpenCodeTopBarLeading.Back(onClick = {}),
            actions = listOf(OpenCodeTopBarAction.Icon(OpenCodeIcons.MoreVert, "More actions", onClick = {})),
            showDivider = true,
        )

        Text(text = "Project + status", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        OpenCodeTopBar(
            title = "Wire session project chrome",
            subtitle = "opencode-mobile",
            subtitleLeading = OpenCodeTopBarSubtitleLeading.Letter('O', LetterAccent.Blue),
            subtitleAccessory = OpenCodeTopBarSubtitleAccessory.StatusDot(OpenCodeSessionConnectionStatus.Live),
            leading = OpenCodeTopBarLeading.Back(onClick = {}),
            actions = listOf(OpenCodeTopBarAction.Icon(OpenCodeIcons.MoreVert, "More actions", onClick = {})),
            showDivider = true,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeTopBarLightPreview() {
    OpenCodeTheme(darkTheme = false) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OpenCodeTopBarPreviewContent()
        }
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun OpenCodeTopBarLargeTextPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeTopBarPreviewContent()
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeTopBarDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OpenCodeTopBarPreviewContent()
        }
    }
}
