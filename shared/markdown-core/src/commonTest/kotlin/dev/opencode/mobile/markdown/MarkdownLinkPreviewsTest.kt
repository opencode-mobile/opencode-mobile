package dev.opencode.mobile.markdown

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarkdownLinkPreviewsTest {
    private fun links(markdown: String) = OpenCodeMarkdownParser.parse(markdown).links

    @Test
    fun pullRequestsAndIssuesGetCardsInReadingOrder() {
        val links =
            links(
                "https://github.com/example/app/issues/12, <https://github.com/example/app/pull/34> " +
                    "and [the fix](https://www.github.com/example/app/pull/56/files#diff-1).",
            )

        assertEquals(listOf("example/app #12", "example/app #34", "the fix"), links.map { it.title })
        assertEquals(
            listOf(MarkdownLinkKind.Issue, MarkdownLinkKind.PullRequest, MarkdownLinkKind.PullRequest),
            links.map { it.kind },
        )
        assertEquals("https://www.github.com/example/app/pull/56/files#diff-1", links[2].url)
        assertEquals("github.com", links[2].host)
    }

    @Test
    fun otherLinksStayInTheText() {
        val links =
            links(
                "[docs](https://example.com/docs) https://github.com/example/app https://github.com/example/app/issues " +
                    "https://github.com/example/app/blob/main/README.md https://github.com/example/app/pull/new " +
                    "https://github.com.example.com/a/b/pull/1 https://example.com/github.com/a/b/pull/1 " +
                    "[mail](mailto:someone@example.com) `https://github.com/example/app/pull/1`\n\n" +
                    "```\nhttps://github.com/example/app/pull/2\n```",
            )

        assertTrue(links.isEmpty(), links.toString())
    }

    @Test
    fun oneCardPerTargetWhateverItsSpelling() {
        val links =
            links(
                "[first](https://github.com/example/app/pull/7) then https://GitHub.com/Example/app/pull/7/ " +
                    "and http://www.github.com/example/app/pull/7/files",
            )

        assertEquals(listOf("first"), links.map { it.title })
    }

    @Test
    fun linkTextThatIsAnAddressIsNotATitle() {
        val link = links("[github.com/example/app/pull/7](https://github.com/example/app/pull/7)").single()

        assertEquals("example/app #7", link.title)
    }

    @Test
    fun readsEveryKindOfBlock() {
        fun url(number: Int) = "https://github.com/example/app/issues/$number"
        val links =
            links(
                "# ${url(1)}\n\n- ${url(2)}\n  - ${url(3)}\n\n> ${url(4)}\n\n~~${url(5)}~~\n\n" +
                    "| a | b |\n| --- | --- |\n| ${url(6)} | |",
            )

        assertEquals((1..6).map { "example/app #$it" }, links.map { it.title })
    }

    @Test
    fun linksReachIosThroughTheDocumentJson() {
        val json =
            OpenCodeMarkdownJson.json.parseToJsonElement(
                OpenCodeMarkdownJson.parseMarkdownJson("""{"markdown":"Open https://github.com/example/app/pull/34"}"""),
            )
        val link = json.jsonObject.getValue("links").jsonArray.single().jsonObject

        assertEquals("example/app #34", link.getValue("title").jsonPrimitive.content)
        assertEquals("PullRequest", link.getValue("kind").jsonPrimitive.content)
    }
}
