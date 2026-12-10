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
    fun collectsBareAngleAndMarkdownLinksInReadingOrder() {
        val links =
            links("See https://example.com/a, <https://example.org/b> and [the docs](https://docs.example.net/start).")

        assertEquals(
            listOf("https://example.com/a", "https://example.org/b", "https://docs.example.net/start"),
            links.map { it.url },
        )
    }

    @Test
    fun linkTextIsTheTitleWhenItSaysMoreThanTheAddress() {
        val link = links("Read [the pull request](https://example.com/pr/7/).").single()

        assertEquals("the pull request", link.title)
        assertEquals("example.com", link.host)
        assertEquals("example.com/pr/7", link.displayUrl)
    }

    @Test
    fun bareAddressesAreNamedByHostWithoutWww() {
        val link = links("Spec: https://www.example.com/docs/events").single()

        assertEquals("example.com", link.title)
        assertEquals("example.com", link.host)
        assertEquals("example.com/docs/events", link.displayUrl)
    }

    @Test
    fun gitHubIssuesPullRequestsAndRepositoriesGetShortNames() {
        val links =
            links(
                "https://github.com/example/app/issues/12 https://github.com/example/app/pull/34 " +
                    "https://github.com/example/app https://github.com/example/app/blob/main/README.md",
            )

        assertEquals(
            listOf("example/app #12", "example/app #34", "example/app", "github.com"),
            links.map { it.title },
        )
    }

    @Test
    fun oneCardPerAddressWhateverItsSpelling() {
        val links =
            links("[first](https://example.com/x) then https://EXAMPLE.com/x/ and http://www.example.com/x")

        assertEquals(1, links.size)
        assertEquals("first", links.single().title)
    }

    @Test
    fun skipsNonWebLinksAndCode() {
        val links =
            links(
                "[mail](mailto:someone@example.com) [file](./README.md) `https://example.com/in-code`\n\n" +
                    "```\nhttps://example.com/in-fence\n```",
            )

        assertTrue(links.isEmpty())
    }

    @Test
    fun readsListsQuotesHeadingsAndTables() {
        val links =
            links(
                "# https://example.com/h\n\n- https://example.com/l\n\n> https://example.com/q\n\n" +
                    "| a |\n| --- |\n| https://example.com/t |",
            )

        assertEquals(
            listOf("example.com/h", "example.com/l", "example.com/q", "example.com/t"),
            links.map { it.displayUrl },
        )
    }

    @Test
    fun localServerKeepsItsPort() {
        val link = links("Schema at http://localhost:4096/doc").single()

        assertEquals("localhost", link.host)
        assertEquals("localhost:4096/doc", link.displayUrl)
    }

    @Test
    fun linksReachIosThroughTheDocumentJson() {
        val json =
            OpenCodeMarkdownJson.json.parseToJsonElement(
                OpenCodeMarkdownJson.parseMarkdownJson("""{"markdown":"Open https://example.com/a"}"""),
            )
        val link = json.jsonObject.getValue("links").jsonArray.single().jsonObject

        assertEquals("https://example.com/a", link.getValue("url").jsonPrimitive.content)
        assertEquals("example.com", link.getValue("title").jsonPrimitive.content)
    }
}
