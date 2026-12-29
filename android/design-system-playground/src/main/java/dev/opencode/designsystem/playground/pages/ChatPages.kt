package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageAction
import dev.opencode.designsystem.components.data.DSChatMessageGroup
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatMessageMarkdown
import dev.opencode.designsystem.components.data.DSChatMessageState
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadEarlier
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.components.data.DSChatThreadStart
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownSamples
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.playground.sampleDocument
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private val wide: (SpecimenProps) -> Boolean = { true }

/** Messages, and the conversation they are in. */
val ChatPages: PageMap =
    mapOf(
        "chatMessage" to
            ComponentSample(wide, extra = { Messages() }, settings = { MessageSettings() }) {
                Message(it.variant("kind"), it.variant("group"), enumValueOf(it.state))
            },
        "chatThread" to
            ComponentSample(wide, extra = { Threads() }, settings = { ThreadSettings() }) {
                Thread(it.variant("start"), loading = it.state == "loadingEarlier", newBelow = it.state == "newBelow")
            },
    )

private val sampleMarkdown = DSChatMessageMarkdown("Image", "Copy", "Copied", "Table", onLink = {})

private val answerActions =
    listOf(
        DSChatMessageAction("Copy", DSGlyph.copy) {},
        DSChatMessageAction("Good answer", DSGlyph.thumbsUp) {},
        DSChatMessageAction("Bad answer", DSGlyph.thumbsDown) {},
        DSChatMessageAction("Answer again", DSGlyph.refresh) {},
    )

@Composable
private fun SmallAvatar() = DSAvatar("R")

/** The sample texts with these names, after each other. */
@Composable
private fun document(vararg names: String): DSMarkdownDocument? {
    val context = LocalContext.current
    return remember(context, names.joinToString()) {
        val parts = names.mapNotNull { sampleDocument(it) { DSMarkdownSamples.load(context) }.getOrNull() }
        DSMarkdownDocument(parts.flatMap { it.blocks }, parts.firstNotNullOfOrNull { it.direction }).takeIf { it.blocks.isNotEmpty() }
    }
}

@Composable
private fun Message(
    kind: DSChatMessageKind,
    group: DSChatMessageGroup = DSChatMessageGroup.single,
    state: DSChatMessageState = DSChatMessageState.enabled,
    text: String? = null,
) {
    val works = state == DSChatMessageState.working
    DSChatMessage(
        kind = if (works) DSChatMessageKind.reply else kind,
        group = group,
        state = state,
        text =
            text ?: when {
                works -> null
                kind == DSChatMessageKind.sent -> "On my way, ten minutes"
                kind == DSChatMessageKind.received -> "I am at the ferry steps"
                else -> "The harbour walk takes about an hour. It is flat, and the last ferry home leaves at eight."
            },
        sender = "Robin".takeIf { kind == DSChatMessageKind.received },
        avatar = if (kind == DSChatMessageKind.received) ({ SmallAvatar() }) else null,
        time = "9:41".takeUnless { works },
        status =
            when (state) {
                DSChatMessageState.enabled -> "Delivered".takeIf { kind == DSChatMessageKind.sent }
                DSChatMessageState.sending -> "Sending"
                DSChatMessageState.failed -> "Not sent"
                DSChatMessageState.working -> "Reading three files"
            },
        actions = if (state == DSChatMessageState.failed) listOf(DSChatMessageAction("Send again", DSGlyph.refresh) {}) else emptyList(),
    )
}

@Composable
private fun GroupOfThree(kind: DSChatMessageKind) {
    val words =
        when (kind) {
            DSChatMessageKind.sent -> listOf("Morning!", "Shall we take the harbour path? It is dry again after last week", "I bring tea")
            DSChatMessageKind.received -> listOf("Yes", "Give me twenty minutes, the dog has hidden one of my shoes", "Found it")
            DSChatMessageKind.reply -> listOf("The path is open.", "There is one gate, at the fish market.", "Dogs are welcome.")
        }
    val items =
        words.mapIndexed { index, text -> DSChatThreadItem.Message("$index", kind, "Robin") { group -> Message(kind, group, text = text) } }
    DSChatThread(items, NEW, start = DSChatThreadStart.top, accessibilityLabel = "Three messages")
}

@Composable
private fun Answer(document: DSMarkdownDocument?) =
    DSChatMessage(
        kind = DSChatMessageKind.reply,
        document = document,
        markdown = sampleMarkdown,
        accessibilityLabel = "Answer",
        actions = answerActions,
    )

@Composable
private fun Messages() {
    Block("three of one sender") { DSChatMessageKind.entries.forEach { WideSpecimen(it.name) { GroupOfThree(it) } } }
    Block("reply, a document") { Answer(document("default", "code")) }
    Block("a document in a bubble") {
        listOf("default", "code").forEach { name ->
            WideSpecimen(name) {
                DSChatMessage(document = document(name), markdown = sampleMarkdown, accessibilityLabel = "You", time = "9:41")
            }
        }
    }
    Block("working") {
        WideSpecimen("without words") { Message(DSChatMessageKind.reply, state = DSChatMessageState.working) }
        WideSpecimen("with words") {
            Message(DSChatMessageKind.reply, state = DSChatMessageState.working, text = "The path is open. I am looking up the ferry.")
        }
    }
    Block("attachments, content and quick answers") {
        WideSpecimen("attachments") {
            DSChatMessage(text = "Here is the way we took", attachments = { DSTag("harbour-walk.gpx", leadingIcon = DSGlyph.file) })
        }
        WideSpecimen("content") {
            DSChatMessage(
                kind = DSChatMessageKind.received,
                text = "This one?",
                sender = "Robin",
                avatar = { SmallAvatar() },
                content = { DSCard("Harbour and back", body = "4 km, flat") },
            )
        }
        WideSpecimen("quick answers") {
            DSChatMessage(
                kind = DSChatMessageKind.reply,
                text = "Shall I add the bakery as a stop?",
                actions = listOf("Yes, add it", "Not today", "Show other places").map { DSChatMessageAction(it) {} },
            )
        }
    }
    Block("long words") {
        Message(DSChatMessageKind.received, text = "https://example.com/walks/harbour/and/back/again/by/the/long/way/round?with=dog")
    }
}

@Composable
private fun MessageSettings() {
    val both =
        @Composable {
            Column {
                DSChatMessage(document = document("links"), markdown = sampleMarkdown, accessibilityLabel = "You", time = "9:41")
                DSChatMessage(
                    Modifier.padding(top = DSTheme.space.md),
                    text = "I am at the ferry steps",
                    kind = DSChatMessageKind.received,
                    time = "9:42",
                )
            }
        }
    listOf("sentFill", "receivedFill", "tail").forEach { SettingSection("chatMessage", it, content = both) }
    SettingSection("chatMessage", "sentFill", hint = "With code.") {
        DSChatMessage(document = document("code"), markdown = sampleMarkdown, accessibilityLabel = "You")
    }
    SettingSection("chatMessage", "stroke", values = listOf("none", "hairline", "thick"), content = both)
    SettingSection("chatMessage", "radius", values = listOf("none", "md", "full"), content = both)
    val group = @Composable { GroupOfThree(DSChatMessageKind.sent) }
    SettingSection("chatMessage", "joinedRadius", values = listOf("none", "xs", "lg"), content = group)
}

@Composable
private fun twoDays(): List<DSChatThreadItem> {
    val answer = document("default", "code")

    fun mine(
        key: String,
        text: String,
        minute: Int,
    ) = DSChatThreadItem.Message(key, DSChatMessageKind.sent, at = minute * MINUTE) { group ->
        DSChatMessage(text = text, group = group, time = "9:%02d".format(minute), status = "Delivered")
    }

    fun robin(
        key: String,
        text: String,
        minute: Int,
    ) = DSChatThreadItem.Message(key, DSChatMessageKind.received, "Robin", minute * MINUTE) { group ->
        DSChatMessage(
            text = text,
            kind = DSChatMessageKind.received,
            group = group,
            sender = "Robin",
            avatar = { SmallAvatar() },
            time = "9:%02d".format(minute),
        )
    }
    return listOf(
        DSChatThreadItem.Date("saturday", "Saturday"),
        mine("ask", "What do we need for a day at the harbour?", 10),
        DSChatThreadItem.Message("answer", DSChatMessageKind.reply) { Answer(answer) },
        DSChatThreadItem.Date("today", "Today"),
        robin("one", "Morning", 30),
        robin("two", "The dog has hidden one of my shoes", 31),
        robin("three", "Found it", 32),
        mine("late", "Is the bakery open this early?", 40),
        DSChatThreadItem.Message("working", DSChatMessageKind.reply) {
            Message(DSChatMessageKind.reply, state = DSChatMessageState.working)
        },
    )
}

@Composable
private fun Thread(
    start: DSChatThreadStart,
    loading: Boolean = false,
    newBelow: Boolean = false,
    items: List<DSChatThreadItem> = twoDays(),
) {
    val thread =
        @Composable {
            DSChatThread(
                items = items,
                newLabel = NEW,
                start = start,
                earlier = DSChatThreadEarlier("Earlier messages") {},
                loadingEarlier = loading,
                newBelow = newBelow,
                opensAt = "today".takeIf { newBelow },
                accessibilityLabel = "Conversation with Robin",
            )
        }
    if (start == DSChatThreadStart.top) thread() else Box(Modifier.height(DSTheme.size.touch * if (newBelow) 6 else 10)) { thread() }
}

@Composable
private fun Threads() {
    Block("new messages", hint = "Scroll up, then add one.") {
        var more by rememberSaveable { mutableIntStateOf(0) }
        val added =
            List(more) {
                DSChatThreadItem.Message("new $it", DSChatMessageKind.sent, announcement = "You, here is one more") { group ->
                    DSChatMessage(text = "Here is one more", group = group)
                }
            }
        Thread(DSChatThreadStart.bottom, newBelow = false, items = twoDays() + added)
        DSButton("Add a message", { more++ }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
    }
    Block("few messages") { Thread(DSChatThreadStart.bottom, items = twoDays().take(2)) }
}

@Composable
private fun ThreadSettings() {
    SettingSection("chatThread", "dateLine") { Thread(DSChatThreadStart.top, items = twoDays().drop(3).take(4)) }
    listOf("gap" to listOf("sm", "xl"), "groupGap" to listOf("none", "xxs", "sm")).forEach { (key, values) ->
        SettingSection("chatThread", key, values = values) { Thread(DSChatThreadStart.top, items = twoDays().drop(3).take(5)) }
    }
}

private const val NEW = "New messages"
private const val MINUTE = 60_000L
