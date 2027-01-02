package dev.opencode.mobile.markdown

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenCodeMarkdownDetectorTest {
    // The patterns the detector was written as before it became a hand-written scan. They stay
    // here as the definition of what it must answer.
    private val blockPattern =
        Regex(
            """(?m)(^#{1,6}\s)|(^\s*[-*+]\s+)|(^\s*\d+[.)]\s+)|(^>\s)|(^```)|(^~~~)|(^\s*\|.+\|\s*$)|(^\s{4,}\S)|(^\s*(-{3,}|\*{3,}|_{3,})\s*$)""",
        )
    private val inlinePattern =
        Regex(
            """(`[^`]+`)|(!?\[[^]]+]\([^)]+\))|(https?://\S+)|(<(https?://[^>\s]+)>)|(\*\*[^*\n]+\*\*)|(__[^_\n]+__)|(~~[^~\n]+~~)|((^|[^\*])\*[^*\n]+\*($|[^\*]))|((^|[^_])_[^_\n]+_($|[^_]))""",
        )

    private fun reference(text: String): Boolean = blockPattern.containsMatchIn(text) || inlinePattern.containsMatchIn(text)

    private fun assertMatchesReference(text: String) {
        assertEquals(reference(text), OpenCodeMarkdownDetector.shouldRender(text), "For ${describe(text)}")
    }

    private fun describe(text: String): String =
        buildString {
            for (char in text) {
                if (char in ' '..'~') append(char) else append("\\u").append(char.code.toString(16).padStart(4, '0'))
            }
        }

    @Test
    fun plainTextIsNotMarkdown() {
        val plain =
            listOf(
                "",
                " ",
                "\n\n\n",
                "Plain text stays native.",
                "First paragraph.\n\nSecond paragraph.",
                "It costs 3.50 and a-b is hyphenated, 2 * 3 = 6.",
                "   three spaces of indentation",
                "\n\n\n\n",
                "#hashtag and ####### seven",
                "1.no space, 2)none, -none, +none",
                ">quote without a space",
                "`` is an empty code span",
                "[label] (not a link) and [](empty) and [a]()",
                "http:// and https:// and shttp//",
                "a ** b and __ and *\nsplit* and _\nsplit_",
                "| one pipe and || two",
                "-- and ** and __ and - - -x",
                "~5 minutes, ~10 and ~~~~",
                "~~split\nlines~~",
            )
        for (text in plain) {
            assertFalse(OpenCodeMarkdownDetector.shouldRender(text), "For ${describe(text)}")
            assertMatchesReference(text)
        }
    }

    @Test
    fun blockAndInlineMarkersAreMarkdown() {
        val markdown =
            listOf(
                "# Heading",
                "text\n###### Six",
                "- Item",
                "  * Item",
                "+\tItem",
                "text\r\n1. One",
                "\n\n 12) Twelve",
                "> Quote",
                "```kotlin",
                "~~~",
                "| a | b |",
                "  |a|  \nnext",
                "    indented code",
                "\n\n\n\nx",
                "---",
                " ***  \r\n",
                "text\n___",
                "Use `inline code` here.",
                "`a\nb`",
                "Read [the docs](https://example.com).",
                "![alt](image.png)",
                "[a](b)",
                "See https://example.com/docs for details.",
                "Open <http://example.com>.",
                "This is **important**.",
                "This is __important__.",
                "This is ~~gone~~.",
                "An *emphasised* word",
                "snake_case_name",
                "line one\u2028- item",
            )
        for (text in markdown) {
            assertTrue(OpenCodeMarkdownDetector.shouldRender(text), "For ${describe(text)}")
            assertMatchesReference(text)
        }
    }

    @Test
    fun answersAsThePatternsDoOnGeneratedTexts() {
        val random = Random(SEED)
        val words = listOf("a", "b", "1", "23", ".", "!", "\\", "h", "s", "http", "https", "://", "http://", "https://x")
        val spaces = listOf(" ", " ", "  ", "    ", "\t", "\u000B", "\u000C", "\u00A0")
        val lineEnds = listOf("\n", "\n", "\r", "\r\n", "\u0085", "\u2028", "\u2029")
        val blockMarkers = listOf("#", "##", "#######", "-", "---", "+", ">", "```", "~", "~~~", "|", ")")
        val inlineMarkers = listOf("*", "**", "***", "_", "__", "___", "`", "[", "]", "(", ")", "](", "<", ">")
        val pieces = words + spaces + lineEnds + blockMarkers + inlineMarkers
        repeat(GENERATED_TEXTS) {
            val text = buildString { repeat(random.nextInt(MAX_PIECES)) { append(pieces[random.nextInt(pieces.size)]) } }
            assertMatchesReference(text)
        }
    }

    // Shapes that made a pattern, or would make a careless scan, read the rest of the text again
    // from every marker. Too long to ask the patterns, so each has its answer written out.
    @Test
    fun longTextsOfUnclosedMarkersArePlain() {
        val plain =
            listOf(
                "[a ".repeat(LONG_REPEATS),
                "[a](".repeat(LONG_REPEATS),
                "[a]( b".repeat(LONG_REPEATS) + "]",
                "![".repeat(LONG_REPEATS),
                "x" + "\n\n\n x".repeat(LONG_REPEATS),
                "x" + "\n \n".repeat(LONG_REPEATS).trimEnd(),
                "x\n" + "| a ".repeat(LONG_REPEATS),
                "x\n" + "-".repeat(LONG_REPEATS) + "x",
                "x\n" + "9".repeat(LONG_REPEATS),
                "x " + "*".repeat(LONG_REPEATS),
                "x " + "_\n".repeat(LONG_REPEATS),
                "x " + "**a\n".repeat(LONG_REPEATS),
                "htt".repeat(LONG_REPEATS),
                "Plain sentence with nothing special in it at all, just words.\n".repeat(LONG_REPEATS),
            )
        for (text in plain) {
            assertFalse(OpenCodeMarkdownDetector.shouldRender(text), "For ${describe(text.take(12))} of ${text.length} characters")
        }
    }

    @Test
    fun longTextsAreMarkdownOnceAMarkerCloses() {
        val markdown =
            listOf(
                "[a ".repeat(LONG_REPEATS) + "](b)",
                "[a](".repeat(LONG_REPEATS) + "b)",
                "![".repeat(LONG_REPEATS) + "a](b)",
                "x" + "\n\n\n x".repeat(LONG_REPEATS) + "\n\n\n\n\nx",
                "x" + "\n \n".repeat(LONG_REPEATS) + "- item",
                "x\n" + "| a ".repeat(LONG_REPEATS) + "|",
                "x\n" + "-".repeat(LONG_REPEATS),
                "x\n" + "9".repeat(LONG_REPEATS) + ". item",
                "x " + "*".repeat(LONG_REPEATS) + " *a*",
                "x " + "**a\n".repeat(LONG_REPEATS) + "**a**",
                "htt".repeat(LONG_REPEATS) + "p://a",
                "Plain sentence with nothing special in it at all, just words.\n".repeat(LONG_REPEATS) + "`code`",
            )
        for (text in markdown) {
            assertTrue(OpenCodeMarkdownDetector.shouldRender(text), "For ${describe(text.take(12))} of ${text.length} characters")
        }
    }

    private companion object {
        const val SEED = 20_260_101
        const val GENERATED_TEXTS = 5_000
        const val LONG_REPEATS = 50_000
        const val MAX_PIECES = 14
    }
}
