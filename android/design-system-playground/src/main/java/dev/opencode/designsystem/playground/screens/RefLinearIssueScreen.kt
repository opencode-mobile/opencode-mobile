package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageAction
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.components.data.DSChatThreadStart
import dev.opencode.designsystem.components.data.DSMarkdownBlock
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownInline
import dev.opencode.designsystem.components.data.DSMarkdownItem
import dev.opencode.designsystem.components.data.DSRenderedMarkdown
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSFlowLayout
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListGroupScope
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.DSListItemToneOf
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.components.overlays.DSModal
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSModalLook
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.spec.DSTextInputLook

/** What lies over the page of a task. */
internal enum class TaskOver { AtAGlance, Talk }

private fun words(text: String) = DSMarkdownInline.Text(text)

private fun code(text: String) = DSMarkdownInline.Code(text)

private fun line(vararg parts: DSMarkdownInline) = DSMarkdownBlock.Paragraph(parts.toList())

private fun strong(text: String) = line(DSMarkdownInline.Strong(listOf(words(text))))

private fun points(vararg items: List<DSMarkdownInline>) = DSMarkdownBlock.BulletList(items.map(::DSMarkdownItem))

private val task =
    DSMarkdownDocument(
        listOf(
            line(
                words(
                    "A shower that passes in ten minutes should not buzz five phones. One person in the group gets the alert, and the " +
                        "others see it on the map.",
                ),
            ),
            line(
                words("Today "),
                code("RainWatch"),
                words(" and "),
                code("GroupWalk"),
                words(" both send one, and "),
                code("AlertQueue"),
                words(" keeps them apart only by their time. "),
                code("StormWatch"),
                words(" stays as it is."),
            ),
            strong("Done when:"),
            points(
                listOf(code("GroupWalk"), words(" asks "), code("AlertQueue"), words(" before it sends anything")),
                listOf(words("The map shows a small cloud over the next stop")),
                listOf(words("A storm still reaches everyone, with a sound")),
                listOf(words("The guide can turn the shared alert off for one walk")),
            ),
            strong("Later:"),
            points(
                listOf(words("Say how long the rain will last")),
                listOf(words("Offer a dry place to wait on the way")),
            ),
        ),
    )

/** One task of a planning app, made for Linear in dark. The bar over its end is a field between two buttons. */
@Composable
internal fun RefLinearIssueScreen(
    place: SampleScreenPlace,
    over: TaskOver?,
) {
    var open by sample("over") { over }
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                actions = listOf(DSBarAction(DSGlyph.more, "More", onClick = tapNotice("More"))),
                scrolled = scroll.isScrolled(),
            )
        },
        floatingBar = { AnswerBar() },
        scroll = scroll,
        notices = notices,
    ) {
        ScreenColumn {
            Column {
                DSPageHeader(title = "One rain alert for a whole group of walkers", eyebrow = "TR-84")
                PartOf()
                Facts(onMore = { open = TaskOver.AtAGlance })
            }
            DSRenderedMarkdown(task, "Image", "Copy", "Copied", "Table", onLink = notices::demo)
        }
        DSBottomFade(fixed = true)
    }
    Covers(open)
    ScreenPanels(place) {
        AtAGlance(open == TaskOver.AtAGlance, { open = null }, notices::demo)
        Talk(open == TaskOver.Talk, { open = null }, notices::demo)
    }
}

@Composable
private fun AnswerBar() {
    var answer by sample("answer") { "" }
    DSFloatingActionButton(DSGlyph.focus, "Ask about this alert", tapNotice("Ask about this alert"))
    DSTextInput(answer, { answer = it }, placeholder = "Say it", accessibilityLabel = "Your comment", look = DSTextInputLook.quiet)
    DSFloatingActionButton(DSGlyph.compose, "Rewrite this page", tapNotice("Rewrite this page"))
}

@Composable
private fun PartOf() =
    DSListItem(
        title = "Weather on the way, autumn round",
        tone = DSListItemTone.muted,
        look = DSListItemLook.tight,
        leading = DSListItemLeading.control,
        leadingContent = {
            DSText("Part of", tone = DSTextTone.muted)
            DSIcon(DSGlyph.verified, size = DSIconSize.small, tone = DSIconTone.accent)
        },
        onClick = tapNotice("Weather on the way, autumn round"),
    )

/** A small pill on the page itself; the ones in the sheet are larger. */
@Composable
private fun Fact(
    label: String,
    glyph: DSGlyph,
) = DSButton(label, tapNotice(label), emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.mini, leadingIcon = glyph)

@Composable
private fun Facts(onMore: () -> Unit) =
    DSSurface(level = DSSurfaceLevel.sunken, look = DSSurfaceLook.tight) {
        Together {
            DSSplitRow(
                start = {
                    Fact("Next up", DSGlyph.circle)
                    Fact("Soon", DSGlyph.priority)
                },
                end = { DSIconButton(DSGlyph.plus, "Note something else", onMore, size = DSIconButtonSize.mini) },
            )
            DSFlowLayout {
                Fact("Odile", DSGlyph.user)
                Fact("Rain +2", DSGlyph.tag)
                Fact("Trail watch", DSGlyph.mobile)
            }
        }
    }

/** A row of the sheet: a fact, or in grey what is still empty. */
@Composable
private fun FactRow(
    glyph: DSGlyph,
    title: String,
    onTap: (String) -> Unit,
    tone: DSIconTone = DSIconTone.default,
    empty: Boolean = false,
) = DSListItem(
    title = title,
    look = DSListItemLook.roomy,
    leading = DSListItemLeading.icon,
    leadingIcon = glyph.takeIf { empty },
    leadingContent = if (empty) null else ({ DSIcon(glyph, tone = tone) }),
    tone = if (empty) DSListItemTone.faint else DSListItemTone.default,
    toneOf = if (empty) DSListItemToneOf.row else DSListItemToneOf.title,
    onClick = { onTap(title) },
)

private val topics =
    listOf(
        "Rain" to Color(0xFFB588FF),
        "Ferries" to Color(0xFF6CE894),
        "Bells" to Color(0xFF439CFF),
        "Wrist" to Color(0xFFB588FF),
    )

@Composable
private fun AtAGlance(
    open: Boolean,
    onClose: () -> Unit,
    onTap: (String) -> Unit,
) = DSBottomSheet(
    open = open,
    onDismiss = onClose,
    title = "At a glance",
    edge = DSBottomSheetEdge.floating,
    headEnd = listOf(DSBarAction(DSGlyph.close, "Close", onClick = onClose)),
) {
    ScreenColumn {
        DSListGroup {
            row { FactRow(DSGlyph.circle, "Next up", onTap) }
            row { FactRow(DSGlyph.priority, "Soon", onTap) }
            row {
                DSListItem(
                    title = "Odile",
                    look = DSListItemLook.roomy,
                    leading = DSListItemLeading.avatar,
                    leadingContent = {
                        DSAvatar(
                            "O",
                            size = DSAvatarSize.tiny,
                            content = DSAvatarContent.image,
                            source = picture(5),
                            accessibilityLabel = "",
                        )
                    },
                    onClick = { onTap("Odile") },
                )
            }
            row { FactRow(DSGlyph.calendar, "No day picked yet", onTap, empty = true) }
        }
        Together {
            DSSectionHeader("What it touches")
            DSFlowLayout {
                topics.forEach { (label, dot) ->
                    DSButton(label, { onTap(label) }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact, leadingDot = dot)
                }
                DSIconButton(DSGlyph.plus, "Name one more", { onTap("Name one more") }, size = DSIconButtonSize.compact)
            }
        }
        SheetPart("Where it belongs") {
            row {
                DSListItem(
                    title = "Trail watch",
                    look = DSListItemLook.tight,
                    leading = DSListItemLeading.icon,
                    leadingContent = { DSIcon(DSGlyph.mobile, tone = DSIconTone.accent) },
                    trailing = DSListItemTrailing.control,
                    trailingContent = {
                        DSIconButton(
                            DSGlyph.chevronRight,
                            "Open Trail watch",
                            { onTap("Open Trail watch") },
                            size = DSIconButtonSize.compact,
                        )
                    },
                    onClick = { onTap("Trail watch") },
                )
            }
            row { FactRow(DSGlyph.circleDashed, "Not in a season yet", onTap, empty = true) }
        }
        SheetPart("Goes with") { row { FactRow(DSGlyph.plus, "Tie it to another page", onTap, empty = true) } }
        SheetPart("Close to this") {
            row { FactRow(DSGlyph.circle, "Umbrella count at the start", onTap) }
            row { FactRow(DSGlyph.circle, "Dry places on the map", onTap) }
        }
    }
}

/** Dense: the header sits right on its rows. */
@Composable
private fun SheetPart(
    title: String,
    rows: DSListGroupScope.() -> Unit,
) = Column {
    DSSectionHeader(title)
    DSListGroup(rows = rows)
}

private const val QUESTION = "Will we stay dry?"
private const val ANSWER = "Until about two. After that the hut by the weir is the closest roof."

@Composable
private fun Talk(
    open: Boolean,
    onClose: () -> Unit,
    onTap: (String) -> Unit,
) {
    var next by sample("next") { "" }
    val action = { glyph: DSGlyph, label: String -> DSChatMessageAction(label, glyph, look = DSIconButtonLook.quiet) { onTap(label) } }
    DSModal(
        open = open,
        onDismiss = onClose,
        title = "Rain",
        leadingLabel = "Close",
        look = DSModalLook.own("linear.talk"),
        headEnd =
            listOf(
                DSBarAction(DSGlyph.history, "Earlier talks") { onTap("Earlier talks") },
                DSBarAction(DSGlyph.plus, "New talk") { onTap("New talk") },
            ),
        foot = {
            DSTextInput(
                next,
                { next = it },
                placeholder = "And then?",
                accessibilityLabel = "Your next question",
                look = DSTextInputLook.quiet,
            )
        },
    ) {
        DSChatThread(
            items =
                listOf(
                    DSChatThreadItem.Message("question", DSChatMessageKind.sent) { DSChatMessage(text = QUESTION, group = it) },
                    DSChatThreadItem.Message("answer", DSChatMessageKind.reply) {
                        DSChatMessage(
                            text = ANSWER,
                            kind = DSChatMessageKind.reply,
                            group = it,
                            actions =
                                listOf(
                                    action(DSGlyph.thumbsUp, "Good answer"),
                                    action(DSGlyph.thumbsDown, "Bad answer"),
                                    action(DSGlyph.copy, "Copy the answer"),
                                ),
                        )
                    },
                ),
            newLabel = "New messages",
            start = DSChatThreadStart.top,
            accessibilityLabel = "Rain",
        )
    }
}
