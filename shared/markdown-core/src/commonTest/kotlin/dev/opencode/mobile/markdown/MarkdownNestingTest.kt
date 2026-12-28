package dev.opencode.mobile.markdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lists, quotes, tasks and tables, drawn as an outline: two spaces per level. */
class MarkdownNestingTest {
    @Test
    fun indentedItemsNestUnderTheirParent() {
        assertOutline(
            """
            - one
              - two
                - three
              - two again
            - one again
            """,
            "- one\n  - two\n    - three\n  - two again\n- one again",
        )
    }

    @Test
    fun twoFourAndTabIndentsNestUnderANumber() {
        for (indent in listOf("  ", "   ", "    ", "\t")) {
            assertOutlineOf(
                "1. one\n${indent}- a\n$indent$indent- b\n${indent}- c\n2. two",
                "1. one\n  - a\n    - b\n  - c\n2. two",
            )
        }
    }

    @Test
    fun blankLinesBetweenItemsKeepOneList() {
        assertOutlineOf("- a\n\n- b\n\n\n- c", "- a\n- b\n- c")
        assertOutlineOf("1. a\n\n2. b\n\n   more\n\n3. c", "1. a\n2. b\n  more\n3. c")
        assertOutlineOf("1. a\n\n1. b", "1. a\n2. b")
    }

    @Test
    fun aNumberOutOfOrderAfterABlankLineShowsAsWritten() {
        assertOutlineOf("1. a\n\n5. b", "1. a\n5. b")
        assertEquals(2, OpenCodeMarkdownParser.parse("1. a\n\n5. b").blocks.size)
    }

    @Test
    fun anIndentedLineContinuesItsItem() {
        val list = assertIs<MarkdownBlock.BulletList>(OpenCodeMarkdownParser.parse("- first line\n  second line\n- next").blocks.single())

        assertEquals("first line\nsecond line", plainTextFromMarkdownInlines(list.items[0].inlines))
        assertEquals(2, list.items.size)
    }

    @Test
    fun anUnindentedLineEndsTheList() {
        assertOutlineOf("- item\nAfter", "- item\nAfter")
    }

    @Test
    fun codeInAnItemStaysInItWithoutItsIndentation() {
        val document = OpenCodeMarkdownParser.parse("1. Run\n   ```bash\n   ls\n     -la\n   ```\n2. Done")
        val list = assertIs<MarkdownBlock.OrderedList>(document.blocks.single())

        assertEquals("ls\n  -la", assertIs<MarkdownBlock.CodeBlock>(list.items[0].blocks.single()).code)
        assertEquals("Done", plainTextFromMarkdownInlines(list.items[1].inlines))
    }

    @Test
    fun aFenceInAnItemKeepsLinesThatAreNotIndented() {
        val document = OpenCodeMarkdownParser.parse("- Run\n  ```\nls\n\n- not an item\n  ```\n- Done")
        val list = assertIs<MarkdownBlock.BulletList>(document.blocks.single())

        assertEquals("ls\n\n- not an item", assertIs<MarkdownBlock.CodeBlock>(list.items[0].blocks.single()).code)
        assertEquals(2, list.items.size)
    }

    @Test
    fun taskItemsKnowWhetherTheyAreDone() {
        val list = assertIs<MarkdownBlock.BulletList>(OpenCodeMarkdownParser.parse("- [x] a\n- [ ] b\n- [X] c\n- d\n- [x](https://example.com)").blocks.single())

        assertEquals(listOf(true, false, true, null, null), list.items.map { it.checked })
        assertEquals(listOf("a", "b", "c", "d", "x"), list.items.map { plainTextFromMarkdownInlines(it.inlines) })
    }

    @Test
    fun quotesHoldQuotesAndLists() {
        assertOutlineOf("> outer\n> > inner\n>\n> - a\n>   - b", "> outer\n  > inner\n  - a\n    - b")
    }

    @Test
    fun markersBeyondTheDepthLimitAreText() {
        val document = OpenCodeMarkdownParser.parse("> ".repeat(5_000) + "deep\n\n" + "- ".repeat(5_000) + "x")

        assertEquals(2, document.blocks.size)
    }

    @Test
    fun spacedRulesAreRulesNotLists() {
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.ThematicBreak), OpenCodeMarkdownParser.parse("* * *").blocks)
    }

    @Test
    fun tableColumnsKeepTheirAlignment() {
        val table = assertIs<MarkdownBlock.Table>(OpenCodeMarkdownParser.parse("| a | b | c |\n|:--|:-:|--:|\n| 1 | x \\| y | 3 |").blocks.single())

        assertEquals(listOf(MarkdownTableAlignment.Start, MarkdownTableAlignment.Center, MarkdownTableAlignment.End), table.alignments)
        assertEquals(listOf("1", "x | y", "3"), table.rows.single().cells.map { plainTextFromMarkdownInlines(it.inlines) })
    }

    @Test
    fun nestedFencesAreHighlightedInPlace() {
        val source = "- a\n  ```kotlin\n  val a = 1\n  ```\n\n> ```kotlin\n> val b = 2\n> ```"
        val document = OpenCodeMarkdownParser.parse(source, OpenCodeStructureOnlyHighlighter)
        val fences = document.codeFences("m", HighlightRevision(1), policyEpoch = 0)
        val spans = listOf(CodeSpan(0, 3, CodeTokenRole.Keyword))

        assertEquals(listOf("val a = 1", "val b = 2"), fences.map { it.source })
        val attached =
            document.attachTextMateResult(
                fences[1],
                HighlightResult(fences[1].key, fences[1].revision, fences[1].source, "kotlin", 0, spans, TextMateParseOutcome.Highlighted, emptyList()),
            )
        val blocks = assertIs<MarkdownHighlightAttachment.Attached>(attached).document.blocks.codeBlocks()
        assertEquals(listOf(emptyList(), spans), blocks.map { it.spans })
    }

    @Test
    fun emphasisFollowsWordsAndEscapes() {
        assertInline("session_list_item", "session_list_item")
        assertInline("use my_var and your_var", "use my_var and your_var")
        assertInline("2 * 3 * 4", "2 * 3 * 4")
        assertInline("_a_ and *b*", "<i>a</i> and <i>b</i>")
        assertInline("***both***", "<b><i>both</i></b>")
        assertInline("**bold *it***", "<b>bold <i>it</i></b>")
        assertInline("*a **b** c*", "<i>a <b>b</b> c</i>")
        assertInline("**use `a**b` now**", "<b>use <code>a**b</code> now</b>")
        assertInline("~~gone~~ but ~5 ~10", "<s>gone</s> but ~5 ~10")
        assertInline("\\*not italic\\* C:\\Users", "*not italic* C:\\Users")
        assertInline("a ****** b", "a ****** b")
    }

    @Test
    fun longTextsOfUnclosedMarkersParse() {
        for (piece in listOf("**a ", "*a ", "_a ", "~~a ", "*", "`a ", "\\*")) {
            val document = OpenCodeMarkdownParser.parse("x " + piece.repeat(50_000))
            assertTrue(document.blocks.isNotEmpty(), piece)
        }
    }

    @Test
    fun languagesHaveReadableNames() {
        assertEquals("TypeScript", MarkdownCodeLanguage.displayName("ts"))
        assertEquals("Shell", MarkdownCodeLanguage.displayName("BASH"))
        assertEquals("brainfuck", MarkdownCodeLanguage.displayName("brainfuck"))
        assertNull(MarkdownCodeLanguage.displayName("text"))
        assertNull(MarkdownCodeLanguage.displayName(null))
    }

    private fun assertInline(
        markdown: String,
        expected: String,
    ) = assertEquals(expected, inlines(assertIs<MarkdownBlock.Paragraph>(OpenCodeMarkdownParser.parse(markdown).blocks.single()).inlines))

    private fun assertOutline(
        markdown: String,
        expected: String,
    ) = assertOutlineOf(markdown.trimIndent(), expected)

    private fun assertOutlineOf(
        markdown: String,
        expected: String,
    ) = assertEquals(expected, outline(OpenCodeMarkdownParser.parse(markdown).blocks, "").joinToString("\n"))

    private fun outline(
        blocks: List<MarkdownBlock>,
        indent: String,
    ): List<String> =
        blocks.flatMap { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> listOf(indent + inlines(block.inlines))
                is MarkdownBlock.BulletList -> block.items.flatMap { item(it, "-", indent) }
                is MarkdownBlock.OrderedList -> block.items.flatMapIndexed { index, it -> item(it, "${block.start + index}.", indent) }
                is MarkdownBlock.BlockQuote -> {
                    val lines = outline(block.blocks, "$indent  ")
                    listOf("$indent> " + lines.first().trimStart()) + lines.drop(1)
                }
                else -> listOf(indent + block)
            }
        }

    private fun item(
        item: MarkdownListItem,
        marker: String,
        indent: String,
    ): List<String> = listOf("$indent$marker " + inlines(item.inlines)) + outline(item.blocks, "$indent  ")

    private fun inlines(inlines: List<MarkdownInline>): String =
        inlines.joinToString("") { inline ->
            when (inline) {
                is MarkdownInline.Strong -> "<b>${inlines(inline.children)}</b>"
                is MarkdownInline.Emphasis -> "<i>${inlines(inline.children)}</i>"
                is MarkdownInline.Strikethrough -> "<s>${inlines(inline.children)}</s>"
                is MarkdownInline.Code -> "<code>${inline.code}</code>"
                else -> plainTextFromMarkdownInlines(listOf(inline))
            }
        }

    @Test
    fun cutLineWithManyOpeners_closesOnlyTheFirstOfAKind() {
        assertEquals("*.kt .swift .js*", OpenCodeMarkdownParser.closeMarkersLeftOpen("*.kt *.swift *.js"))
        assertEquals("*a b ~~c~~*", OpenCodeMarkdownParser.closeMarkersLeftOpen("*a *b ~~c"))
        assertEquals("a b **c**", OpenCodeMarkdownParser.closeMarkersLeftOpen("[a [b **c"))

        // Enough of them to overflow the stack if each one nested in the last.
        val count = 20_000
        for (opener in listOf("*", "**", "_", "~~")) {
            val repaired = OpenCodeMarkdownParser.closeMarkersLeftOpen("${opener}a ".repeat(count) + "b")
            assertEquals(opener + "a ".repeat(count) + "b" + opener, repaired)
        }
        assertEquals("a ".repeat(count) + "b", OpenCodeMarkdownParser.closeMarkersLeftOpen("[a ".repeat(count) + "b"))
    }
}
