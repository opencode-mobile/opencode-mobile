package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.domain.icon.BadgeColorAssignment
import dev.opencode.mobile.domain.icon.BadgeColorItem
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.BadgeGlyph
import dev.opencode.mobile.ui.components.OpenCodeIconEditor
import dev.opencode.mobile.ui.components.OpenCodeIconEditorKind
import dev.opencode.mobile.ui.components.OpenCodeIconEditorState
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.StartDecorator

private val galleryProjects = listOf("/Users/example/api", "/Users/example/web", "/Users/example/docs")

/** The icon editor on placeholder projects, every badge glyph kind, and the editable pencil. */
@Composable
fun IconEditorGalleryScreen(modifier: Modifier = Modifier) {
    var emoji by remember { mutableStateOf<String?>(null) }
    var color by remember { mutableStateOf<LetterAccent?>(null) }
    val key = "/Users/example/web-app"
    val resolution =
        BadgeColorAssignment.resolve(
            (galleryProjects + key).map { BadgeColorItem(it, if (it == key) color else null) },
            emptyMap(),
        )
    val others =
        resolution.colors
            .filterKeys { it != key }
            .values
            .groupingBy { it }
            .eachCount()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OpenCodeSectionHeader(title = "Badges")
        listOf(
            Triple("Letter", BadgeGlyph.letterOf("web-app"), LetterAccent.Blue),
            Triple("Emoji with modifiers", BadgeGlyph.Emoji("👩🏽‍💻"), LetterAccent.Amber),
            Triple("Flag", BadgeGlyph.Emoji("🇺🇦"), LetterAccent.Cyan),
            Triple("Keycap", BadgeGlyph.Emoji("1️⃣"), LetterAccent.Violet),
        ).forEach { (title, glyph, accent) ->
            OpenCodeListItem(
                title = title,
                subtitle = "~/example",
                style = OpenCodeListItemStyle.Card,
                startDecorator = StartDecorator.Letter(glyph = glyph, accent = accent, editable = title == "Letter"),
            )
        }
        OpenCodeSectionHeader(title = "Editor")
        OpenCodeIconEditor(
            state =
                OpenCodeIconEditorState(
                    kind = OpenCodeIconEditorKind.Project,
                    name = "web-app",
                    subtitle = "~/web-app",
                    emoji = emoji,
                    pickedColor = color,
                    resolvedColor = resolution.colors.getValue(key),
                    othersUsing = others,
                    serverName = "Studio",
                ),
            onEmojiChange = { emoji = it },
            onColorChange = { color = it },
            onReset = {
                emoji = null
                color = null
            },
        )
    }
}
