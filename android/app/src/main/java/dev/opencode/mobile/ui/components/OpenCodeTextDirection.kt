package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.mobile.ui.components.layout.startTextAlign

/**
 * For text that reads left to right in every language, such as a path, URL, address, slash
 * command or `@mention`: a left-to-right paragraph, so `~/Projects/app` doesn't turn into
 * `Projects/app/~` and a cut ends in `app…`, still aligned to the layout's start edge like the
 * labels around it.
 *
 * Components apply this to slots they know hold such text; callers don't mark the string.
 */
@Composable
fun TextStyle.leftToRightLiteral(): TextStyle =
    copy(textDirection = TextDirection.Ltr, textAlign = LocalLayoutDirection.current.startTextAlign())

/**
 * For a name or value from user or server content shown as a label, such as a project, file or
 * model name: the paragraph takes its direction from its own first strong letter, so
 * `opencode-mo…` keeps its ellipsis at the end, but it aligns to the layout's start edge like the
 * labels around it.
 */
@Composable
fun TextStyle.ownDirectionLabel(): TextStyle =
    copy(textDirection = TextDirection.Content, textAlign = LocalLayoutDirection.current.startTextAlign())

/**
 * For user and server content, such as a message: the paragraph takes its direction from its own
 * first strong letter and aligns to that side, as Rendered Markdown does. An English message in a
 * right-to-left app reads left to right with its full stop at the end. UI labels keep the
 * layout's direction and don't use this.
 */
fun TextStyle.ownParagraphDirection(): TextStyle = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

/**
 * The direction of the first strong letter in [texts], in order (the Unicode first-strong rule),
 * or null when none has a letter. For a block of several texts that should read and align as
 * one, such as a title and its body.
 */
fun firstStrongLayoutDirection(vararg texts: String?): LayoutDirection? {
    for (text in texts) {
        if (text == null) continue
        for (ch in text) {
            when (Character.getDirectionality(ch)) {
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return LayoutDirection.Ltr
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                -> return LayoutDirection.Rtl
            }
        }
    }
    return null
}
