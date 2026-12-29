package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWords
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSDividerLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSTagLook
import dev.opencode.designsystem.theme.DSTheme

// What the screens of a discussion app share.

/** Glyphs of this app that the library has in another shape or not at all. */
internal object RedditGlyphs {
    val repost =
        own(
            "repost",
            listOf("M20 12.5A8 8 0 0 0 12 4H9.5", "m12.6 7.2L9.4 4l3.2-3.2", "M4 11.5a8 8 0 0 0 8 8.5h2.5", "m11.4 16.8 3.2 3.2-3.2 3.2"),
        )
    val forward = own("forward", listOf("M13 4.5 21.5 12 13 19.5v-4.3c-4.8 0-7.8 1.2-10.3 4.6.6-6 4-10.4 10.3-11z"), mirror = true)
    val answer = own("answer", listOf("m10 3.5-6.5 6.5 6.5 6.5", "M3.5 10H14a6.5 6.5 0 0 1 6.5 6.5v4"), mirror = true)
    val medal =
        own(
            "medal",
            listOf("M5 9a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "m6.6 13.6-3.4 5 3.5.3 1.7 2.8 3-5.6", "m17.4 13.6 3.4 5-3.5.3-1.7 2.8-3-5.6"),
        )
    val tune =
        own(
            "tune",
            listOf(
                "M2.5 7H14",
                "M14 7a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0",
                "M3.2 17a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0",
                "M10 17h11.5",
            ),
        )

    private fun own(
        name: String,
        paths: List<String>,
        mirror: Boolean = false,
    ): DSGlyph {
        DSGlyph.register("app.$name", paths, mirror)
        return DSGlyph.own("app.$name")
    }
}

/** Who or what an Avatar stands for: a picture by its number, or letters. */
internal class Face(
    val picture: Int? = null,
    val initials: String = "",
    val glyph: DSGlyph? = null,
)

@Composable
internal fun FaceAvatar(
    face: Face,
    size: DSAvatarSize,
    label: String? = null,
) = DSAvatar(
    initials = face.initials,
    size = size,
    content =
        when {
            face.picture != null -> DSAvatarContent.image
            face.glyph != null -> DSAvatarContent.icon
            else -> DSAvatarContent.initials
        },
    glyph = face.glyph ?: DSGlyph.user,
    source = face.picture?.let { picture(it) },
    accessibilityLabel = label,
)

@Composable
internal fun RedditTabBar(selected: Int) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Home"),
            DSTabBarItem(DSGlyph.plus, "Write"),
            DSTabBarItem(DSGlyph.bell, "News"),
            DSTabBarItem(DSGlyph.user, "Me"),
        )
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected))
}

/** The line that parts the page from edge to edge. */
@Composable
internal fun EdgeLine(look: DSDividerLook? = null) = DSEdgeToEdge { DSDivider(look = look) }

/** Parts with nothing between them. */
@Composable
internal fun Close(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), content = content)

/** A small bare button. */
@Composable
internal fun QuietButton(
    glyph: DSGlyph,
    label: String,
    modifier: Modifier = Modifier,
    look: DSIconButtonLook? = null,
    glyphFill: DSIconFill = DSIconFill.outline,
    onClick: () -> Unit = tapNotice(label),
) = DSIconButton(
    glyph = glyph,
    accessibilityLabel = label,
    onClick = onClick,
    modifier = modifier,
    emphasis = DSIconButtonEmphasis.tertiary,
    size = DSIconButtonSize.compact,
    look = look,
    glyphFill = glyphFill,
)

/**
 * Who posted, where and when. At large text the age goes under the name, and the buttons at the end keep their place beside it. [button] is
 * the last one, whose glyph stands on the edge of the page unless the line is [inset].
 */
@Composable
internal fun Byline(
    name: String,
    age: String,
    face: Face,
    size: DSAvatarSize = DSAvatarSize.tiny,
    tag: String? = null,
    inset: Boolean = false,
    end: (@Composable () -> Unit)? = null,
    button: @Composable (Modifier) -> Unit = { QuietButton(DSGlyph.moreVertical, "More for $name", it) },
) = Line(Modifier.fillMaxWidth()) {
    val gap = Arrangement.spacedBy(DSTheme.space.xs)
    FaceAvatar(face, size)
    FlowRow(Modifier.weight(1f), horizontalArrangement = gap, itemVerticalAlignment = Alignment.CenterVertically) {
        DSText(name, role = DSTextRole.label)
        tag?.let { DSTag(it, tone = DSTagTone.info, look = DSTagLook.plain) }
        DSText("· $age", role = DSTextRole.caption, tone = DSTextTone.muted)
    }
    end?.invoke()
    val aroundGlyph = (DSTheme.size.controlSm - DSTheme.size.iconSm) / 2
    button(if (inset) Modifier else Modifier.offset(x = aroundGlyph))
}

/** A post of a feed: who, a title, what it holds and what can be done with it. */
internal class Post(
    val name: String,
    val age: String,
    val face: Face,
    val title: String,
    val votes: String,
    val replies: String,
    val voted: Boolean = false,
    val end: (@Composable () -> Unit)? = null,
    val holds: @Composable ColumnScope.() -> Unit,
)

@Composable
internal fun Feed(posts: List<Post>) =
    Together {
        posts.forEachIndexed { index, post ->
            if (index > 0) EdgeLine()
            Together {
                Close {
                    Byline(post.name, post.age, post.face, end = post.end)
                    DSText(post.title, role = DSTextRole.bodyStrong)
                }
                post.holds(this)
                PostActions(post)
            }
        }
    }

/** The votes with both arrows in one shape, the replies, and two buttons at the end. */
@Composable
private fun PostActions(post: Post) {
    val voted = if (post.voted) DSButtonLook.own("reddit.voted") else countLook
    val secondary = DSButtonEmphasis.secondary
    DSSplitRow(
        start = {
            DSButtonGroup(
                buttons =
                    listOf(
                        DSButtonGroupItem(post.votes, tapNotice(post.votes), secondary, DSGlyph.blockUp, look = voted),
                        DSButtonGroupItem(
                            "Vote down",
                            tapNotice("Vote down"),
                            secondary,
                            DSGlyph.blockDown,
                            words = DSButtonWords.hidden,
                            look = countLook,
                        ),
                    ),
                size = DSButtonSize.compact,
                accessibilityLabel = "Votes",
                look = DSButtonGroupLook.joined,
            )
            CountButton(post.replies, DSGlyph.comment)
        },
        end = {
            CountButton("Post again", RedditGlyphs.repost, DSButtonWords.hidden)
            CountButton("Share", RedditGlyphs.forward, DSButtonWords.hidden)
        },
    )
}

/** A small button with a faint line, as wide as what is in it. */
@Composable
private fun CountButton(
    label: String,
    glyph: DSGlyph,
    words: DSButtonWords = DSButtonWords.shown,
) = DSButton(
    label = label,
    onClick = tapNotice(label),
    emphasis = DSButtonEmphasis.secondary,
    size = DSButtonSize.compact,
    leadingIcon = glyph,
    look = countLook,
    words = words,
)

internal val countLook = DSButtonLook.own("reddit.count")
