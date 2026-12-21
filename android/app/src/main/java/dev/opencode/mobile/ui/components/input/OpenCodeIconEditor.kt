package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.icon.BadgeEmoji
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.badgeColors
import dev.opencode.mobile.theme.openCodeColor

/** Whose badge an [OpenCodeIconEditor] edits; picks the captions. */
enum class OpenCodeIconEditorKind { Server, Project }

/**
 * What an [OpenCodeIconEditor] shows: the item's [name] and [subtitle] (host or path) for the
 * example row, the draft ([emoji] null is Letter; [pickedColor] null is Auto), the color the
 * draft resolves to, and how many other items in the scope use each accent.
 */
@Immutable
data class OpenCodeIconEditorState(
    val kind: OpenCodeIconEditorKind,
    val name: String,
    val subtitle: String,
    val emoji: String? = null,
    val pickedColor: LetterAccent? = null,
    val resolvedColor: LetterAccent,
    val othersUsing: Map<LetterAccent, Int> = emptyMap(),
    /** The server a project belongs to, for the project captions. */
    val serverName: String = "",
) {
    val isAutomatic: Boolean get() = emoji == null && pickedColor == null

    val glyph: BadgeGlyph
        get() = emoji?.let(BadgeGlyph::Emoji) ?: BadgeGlyph.letterOf(name)
}

/** The curated emoji grid of the icon editor, shared with iOS. */
object OpenCodeIconEditorEmoji {
    val placesAndMachines =
        listOf("💻", "🖥️", "🏠", "🏢", "☁️", "🧪", "🛠️", "📱", "🍎", "🐧", "🤖", "⚙️", "🗄️", "🌐", "🔒", "🛰️")
    val things = listOf("🚀", "🔥", "⚡️", "🎯", "📦", "🧠", "🎨", "📚", "✏️", "🧩", "🔭", "🎮", "🎧", "📈", "🧾", "💡")
    val nature = listOf("🌙", "☀️", "🌲", "🌊", "🍀", "🌵", "🍄", "🌸", "🐙", "🦊", "🐳", "🐝", "🦉", "🐢", "🦀", "🐞")

    /** What switching to Emoji picks when no emoji is chosen yet. */
    const val DEFAULT = "🚀"
}

object OpenCodeIconEditorTags {
    const val LETTER_SEGMENT = "icon_editor_letter"
    const val EMOJI_SEGMENT = "icon_editor_emoji"
    const val AUTO_SWATCH = "icon_editor_swatch_auto"
    const val RESET = "icon_editor_reset"

    fun swatch(accent: LetterAccent) = "icon_editor_swatch_${accent.id}"

    fun emoji(emoji: String) = "icon_editor_emoji_$emoji"
}

/** The display name of a badge accent. */
@Composable
fun LetterAccent.displayName(): String =
    stringResource(
        when (this) {
            LetterAccent.Red -> R.string.item_icon_accent_red
            LetterAccent.Amber -> R.string.item_icon_accent_amber
            LetterAccent.Lime -> R.string.item_icon_accent_lime
            LetterAccent.Green -> R.string.item_icon_accent_green
            LetterAccent.Cyan -> R.string.item_icon_accent_cyan
            LetterAccent.Blue -> R.string.item_icon_accent_blue
            LetterAccent.Violet -> R.string.item_icon_accent_violet
            LetterAccent.Rose -> R.string.item_icon_accent_rose
        },
    )

/**
 * The server or project icon editor: a live example row, a Letter / Emoji switch, the color
 * swatches with how many others use each, the emoji grid and field (Emoji only), Reset to
 * automatic (only when something is customised), and where the icon is kept. Stateless: the
 * caller owns the draft and saves it on Done.
 *
 * The editor sheet pins [OpenCodeIconEditorPreview] under its header and scrolls
 * [OpenCodeIconEditorOptions], so the icon being edited stays in view. This composable stacks
 * both for hosts that scroll as a whole.
 */
@Composable
fun OpenCodeIconEditor(
    state: OpenCodeIconEditorState,
    onEmojiChange: (String?) -> Unit,
    onColorChange: (LetterAccent?) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OpenCodeIconEditorPreview(state = state, onEmojiChange = onEmojiChange)
        OpenCodeIconEditorOptions(
            state = state,
            onEmojiChange = onEmojiChange,
            onColorChange = onColorChange,
            onReset = onReset,
        )
    }
}

/** The icon editor's fixed part: the example row showing the draft icon, and the Letter / Emoji switch. */
@Composable
fun OpenCodeIconEditorPreview(
    state: OpenCodeIconEditorState,
    onEmojiChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OpenCodeListItem(
            title = state.name,
            subtitle = state.subtitle,
            subtitleReadsLeftToRight = true,
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Letter(glyph = state.glyph, accent = state.resolvedColor),
        )
        val emojiMode = state.emoji != null
        OpenCodeSegmentedControl(
            options =
                listOf(
                    OpenCodeSegmentedControlOption(false, stringResource(R.string.item_icon_glyph_letter), OpenCodeIconEditorTags.LETTER_SEGMENT),
                    OpenCodeSegmentedControlOption(true, stringResource(R.string.item_icon_glyph_emoji), OpenCodeIconEditorTags.EMOJI_SEGMENT),
                ),
            selection = emojiMode,
            onSelect = { toEmoji ->
                if (toEmoji != emojiMode) onEmojiChange(if (toEmoji) OpenCodeIconEditorEmoji.DEFAULT else null)
            },
        )
    }
}

/**
 * The icon editor's scrolling part: the color swatches first, so they keep their place when the
 * switch changes, then the emoji grid and field (Emoji only), Reset and the footnote.
 */
@Composable
fun OpenCodeIconEditorOptions(
    state: OpenCodeIconEditorState,
    onEmojiChange: (String?) -> Unit,
    onColorChange: (LetterAccent?) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ColorSection(state = state, onColorChange = onColorChange)
        if (state.emoji != null) {
            EmojiPicker(selected = state.emoji, onEmojiChange = { onEmojiChange(it) })
        }
        if (!state.isAutomatic) {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.item_icon_reset)),
                onClick = onReset,
                contrast = OpenCodeButtonContrast.Low,
                modifier = Modifier.testTag(OpenCodeIconEditorTags.RESET),
            )
        }
        Text(
            text =
                when (state.kind) {
                    OpenCodeIconEditorKind.Server -> stringResource(R.string.item_icon_footnote_server)
                    OpenCodeIconEditorKind.Project -> stringResource(R.string.item_icon_footnote_project, state.serverName)
                },
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun EmojiPicker(
    selected: String?,
    onEmojiChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            R.string.item_icon_category_places to OpenCodeIconEditorEmoji.placesAndMachines,
            R.string.item_icon_category_things to OpenCodeIconEditorEmoji.things,
            R.string.item_icon_category_nature to OpenCodeIconEditorEmoji.nature,
        ).forEach { (title, emoji) ->
            OpenCodeSectionHeader(title = stringResource(title), inset = OpenCodeSectionHeaderInset.Flush)
            EmojiGrid(emoji = emoji, selected = selected, onSelect = onEmojiChange)
        }
        var typed by rememberSaveable { mutableStateOf("") }
        OpenCodeTextInput(
            value = typed,
            onValueChange = { text ->
                // Typing replaces the emoji with the last one typed; anything else stays in the field.
                val emoji = BadgeEmoji.lastEmoji(text)
                if (emoji != null) {
                    onEmojiChange(emoji)
                    typed = ""
                } else {
                    typed = text
                }
            },
            hint = stringResource(R.string.item_icon_emoji_field_placeholder),
        )
    }
}

@Composable
private fun EmojiGrid(
    emoji: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
) {
    val interactive = openCodeColor("interactive")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        emoji.chunked(EMOJI_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { item ->
                    val isSelected = item == selected
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .then(if (isSelected) Modifier.border(2.dp, interactive, RoundedCornerShape(10.dp)) else Modifier)
                                .clickable(role = Role.Button) { onSelect(item) }
                                .semantics {
                                    contentDescription = item
                                    this.selected = isSelected
                                }.testTag(OpenCodeIconEditorTags.emoji(item)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = item, style = TextStyle(fontSize = 22.sp, lineHeight = 22.sp, textAlign = TextAlign.Center))
                    }
                }
                repeat(EMOJI_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ColorSection(
    state: OpenCodeIconEditorState,
    onColorChange: (LetterAccent?) -> Unit,
) {
    val resolvedName = state.resolvedColor.displayName()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenCodeSectionHeader(
            title = stringResource(R.string.item_icon_color),
            inset = OpenCodeSectionHeaderInset.Flush,
            trailing =
                OpenCodeSectionHeaderTrailing.Detail(
                    state.pickedColor?.displayName() ?: stringResource(R.string.item_icon_auto_color, resolvedName),
                ),
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val count = LetterAccent.entries.size + 1
            val swatch = ((maxWidth - SwatchSpacing * (count - 1)) / count).coerceIn(28.dp, 40.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(SwatchSpacing)) {
                AutoSwatch(size = swatch, selected = state.pickedColor == null, onClick = { onColorChange(null) })
                LetterAccent.entries.forEach { accent ->
                    AccentSwatch(
                        accent = accent,
                        size = swatch,
                        selected = state.pickedColor == accent,
                        othersUsing = state.othersUsing[accent] ?: 0,
                        onClick = { onColorChange(accent) },
                    )
                }
            }
        }
        Text(
            text =
                when (state.kind) {
                    OpenCodeIconEditorKind.Server -> stringResource(R.string.item_icon_caption_server)
                    OpenCodeIconEditorKind.Project -> stringResource(R.string.item_icon_caption_project, state.serverName)
                },
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun AutoSwatch(
    size: Dp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.item_icon_auto)
    SwatchFrame(size = size, selected = selected, onClick = onClick, description = label, tag = OpenCodeIconEditorTags.AUTO_SWATCH) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(openCodeColor("surface-raised-base")),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = TextStyle(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold),
                color = openCodeColor("text-strong"),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AccentSwatch(
    accent: LetterAccent,
    size: Dp,
    selected: Boolean,
    othersUsing: Int,
    onClick: () -> Unit,
) {
    val (fill, tint) = accent.badgeColors(LocalOpenCodeDarkTheme.current)
    val name = accent.displayName()
    val description =
        if (othersUsing > 0) "$name, ${stringResource(R.string.item_icon_swatch_used_by, othersUsing)}" else name
    SwatchFrame(
        size = size,
        selected = selected,
        onClick = onClick,
        description = description,
        tag = OpenCodeIconEditorTags.swatch(accent),
        badge = {
            if (othersUsing > 0) {
                Box(
                    modifier =
                        Modifier
                            .offset(x = 4.dp, y = (-4).dp)
                            .widthIn(min = 16.dp)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(openCodeColor("text-strong"))
                            .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = othersUsing.toString(),
                        style = TextStyle(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold),
                        color = openCodeColor("background-base"),
                    )
                }
            }
        },
    ) {
        // As on iOS: the accent's fill with a small dot in its glyph color.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(fill),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(SwatchDotSize)
                        .clip(CircleShape)
                        .background(tint),
            )
        }
    }
}

/** A round swatch of [size]; selected, an interactive ring with a gap circles a smaller fill. [badge] overhangs its top-end edge. */
@Composable
private fun SwatchFrame(
    size: Dp,
    selected: Boolean,
    onClick: () -> Unit,
    description: String,
    tag: String,
    badge: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val ring = openCodeColor("interactive")
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .clickable(role = Role.RadioButton, onClick = onClick)
                    .semantics {
                        contentDescription = description
                        this.selected = selected
                    }.testTag(tag)
                    .then(if (selected) Modifier.border(2.dp, ring, CircleShape).padding(4.dp) else Modifier),
        ) {
            content()
        }
        Box(modifier = Modifier.align(Alignment.TopEnd)) { badge() }
    }
}

private const val EMOJI_COLUMNS = 8
private val SwatchSpacing = 6.dp
private val SwatchDotSize = 8.dp

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun OpenCodeIconEditorPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeIconEditor(
            state =
                OpenCodeIconEditorState(
                    kind = OpenCodeIconEditorKind.Server,
                    name = "Studio",
                    subtitle = "192.0.2.10:4096",
                    emoji = "🚀",
                    resolvedColor = LetterAccent.Blue,
                    othersUsing = mapOf(LetterAccent.Cyan to 1, LetterAccent.Red to 2),
                ),
            onEmojiChange = {},
            onColorChange = {},
            onReset = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
