package dev.opencode.designsystem.components.data

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule

// A parsed Markdown text, in the words of the parser that an app uses. The README of the spec lists every block and inline. What
// a parser finds beyond them goes in `Other`, so that nothing is dropped.

@Serializable
enum class DSMarkdownDirection { ltr, rtl }

/** The [blocks] of a text, and the [direction] it is written in when that is known. */
@Immutable
@Serializable
class DSMarkdownDocument(
    val blocks: List<DSMarkdownBlock>,
    val direction: DSMarkdownDirection? = null,
)

@Immutable
@Serializable
sealed interface DSMarkdownBlock {
    @Serializable
    @SerialName("paragraph")
    class Paragraph(
        val inlines: List<DSMarkdownInline>,
    ) : DSMarkdownBlock

    /** [level] is 1 to 6. */
    @Serializable
    @SerialName("heading")
    class Heading(
        val level: Int,
        val inlines: List<DSMarkdownInline>,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("bulletList")
    class BulletList(
        val items: List<DSMarkdownItem>,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("orderedList")
    class OrderedList(
        val start: Int = 1,
        val items: List<DSMarkdownItem>,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("blockquote")
    class Blockquote(
        val inlines: List<DSMarkdownInline>,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("codeBlock")
    class CodeBlock(
        val code: String,
        val language: String? = null,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("diffBlock")
    class DiffBlock(
        val lines: List<DSMarkdownLine>,
        val language: String? = null,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("table")
    class Table(
        val header: DSMarkdownTableRow,
        val rows: List<DSMarkdownTableRow>,
    ) : DSMarkdownBlock

    @Serializable
    @SerialName("thematicBreak")
    data object ThematicBreak : DSMarkdownBlock

    /** Something this library does not know, as it was typed. */
    @Serializable
    @SerialName("other")
    class Other(
        val text: String = "",
    ) : DSMarkdownBlock
}

/** An item of a list, or a cell of a table. */
@Immutable
@Serializable
class DSMarkdownItem(
    val inlines: List<DSMarkdownInline>,
)

@Immutable
@Serializable
class DSMarkdownTableRow(
    val cells: List<DSMarkdownItem>,
)

@Serializable
enum class DSMarkdownLineKind { Header, Added, Deleted, Context }

@Immutable
@Serializable
class DSMarkdownLine(
    val kind: DSMarkdownLineKind,
    val text: String,
)

@Immutable
@Serializable
sealed interface DSMarkdownInline {
    @Serializable
    @SerialName("text")
    class Text(
        val text: String,
    ) : DSMarkdownInline

    @Serializable
    @SerialName("emphasis")
    class Emphasis(
        val children: List<DSMarkdownInline>,
    ) : DSMarkdownInline

    @Serializable
    @SerialName("strong")
    class Strong(
        val children: List<DSMarkdownInline>,
    ) : DSMarkdownInline

    @Serializable
    @SerialName("code")
    class Code(
        val code: String,
    ) : DSMarkdownInline

    @Serializable
    @SerialName("link")
    class Link(
        val destination: String,
        val children: List<DSMarkdownInline>,
    ) : DSMarkdownInline

    @Serializable
    @SerialName("imageAlt")
    class ImageAlt(
        val alt: String,
    ) : DSMarkdownInline

    @Serializable
    @SerialName("softBreak")
    data object SoftBreak : DSMarkdownInline

    @Serializable
    @SerialName("hardBreak")
    data object HardBreak : DSMarkdownInline

    /** Something this library does not know, as it was typed. */
    @Serializable
    @SerialName("other")
    class Other(
        val text: String = "",
    ) : DSMarkdownInline
}

/** The texts the playgrounds show, each already parsed. */
object DSMarkdownSamples {
    @Serializable
    private class Sample(
        val document: DSMarkdownDocument,
    )

    private val json =
        Json {
            ignoreUnknownKeys = true
            serializersModule =
                SerializersModule {
                    polymorphicDefaultDeserializer(DSMarkdownBlock::class) { DSMarkdownBlock.Other.serializer() }
                    polymorphicDefaultDeserializer(DSMarkdownInline::class) { DSMarkdownInline.Other.serializer() }
                }
        }

    fun load(context: Context): Map<String, DSMarkdownDocument> =
        parse(
            context.assets
                .open("design-system/samples/markdown.json")
                .bufferedReader()
                .use { it.readText() },
        )

    internal fun parse(text: String): Map<String, DSMarkdownDocument> =
        json.decodeFromString<Map<String, Sample>>(text).mapValues { it.value.document }
}
