package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.theme.DSTheme

enum class DSPictureOverlayMode { dark, theme }

enum class DSPictureOverlayWordsPlace { bottom, top }

/**
 * A [picture], such as a `DSImage`, with places on it. Each corner takes a Tag, a Badge, a Button or an Avatar, or a few of them. [title]
 * and [caption] stand on a shade at the bottom or the top, and go under the picture when they are too many for it. [indicator] is a
 * `DSPageIndicator` at the bottom.
 *
 * All of it is drawn in the theme's dark colours, or with [mode] `theme` in those of the page. Buttons get the look `onPicture` when
 * they have none, and are never see-through.
 *
 * With [onClick] the picture and its words are one button, and [accessibilityLabel] says what the picture shows; what is in the corners is
 * pressed by itself.
 */
@Composable
fun DSPictureOverlay(
    picture: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    mode: DSPictureOverlayMode = DSPictureOverlayMode.dark,
    wordsPlace: DSPictureOverlayWordsPlace = DSPictureOverlayWordsPlace.bottom,
    topStart: (@Composable () -> Unit)? = null,
    topEnd: (@Composable () -> Unit)? = null,
    bottomStart: (@Composable () -> Unit)? = null,
    bottomEnd: (@Composable () -> Unit)? = null,
    title: String? = null,
    caption: String? = null,
    indicator: (@Composable () -> Unit)? = null,
    accessibilityLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val style = DSTheme.component("pictureOverlay")
    val pad = style.space("pad")
    val words: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
            title?.let { DSLabel(it, style.text("titleText"), color = DSTheme.colors.text) }
            caption?.let {
                val color = if (LocalDSMovedOut.current) DSTheme.colors.textMuted else DSTheme.colors.text
                DSLabel(it, style.text("captionText"), color = color)
            }
        }
    }
    OverlaidPicture(
        picture = picture,
        modifier = modifier,
        dark = mode == DSPictureOverlayMode.dark || DSTheme.isDark,
        fades = style.option("shade") == "fade",
        atTop = wordsPlace == DSPictureOverlayWordsPlace.top,
        padX = pad,
        padTop = pad,
        padBottom = pad,
        corners = PictureCorners(topStart, topEnd, bottomStart, bottomEnd),
        words = words.takeIf { title != null || caption != null },
        indicator = indicator,
        onClick = onClick,
        name = listOfNotNull(accessibilityLabel, title, caption).joinToString(", ").ifEmpty { null },
    )
}
