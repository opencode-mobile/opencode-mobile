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
        assertEquals("github.com", links[2].place)
    }

    private fun assertCard(
        markdown: String,
        title: String,
        place: String,
        kind: MarkdownLinkKind = MarkdownLinkKind.Web,
    ) {
        val link = links(markdown).single()
        assertEquals(listOf(title, place, kind.name), listOf(link.title, link.place, link.kind.name), markdown)
    }

    @Test
    fun gitHubPagesSayWhatTheyAre() {
        val repo = "https://github.com/example/app"
        assertCard(repo, "example/app", "github.com", MarkdownLinkKind.Repository)
        assertCard("$repo/blob/main/docs/README.md", "README.md", "example/app", MarkdownLinkKind.File)
        assertCard("[`apps/` folder]($repo/tree/main/apps)", "apps/ folder", "example/app", MarkdownLinkKind.Folder)
        assertCard("$repo/releases/tag/v2.1.0", "v2.1.0", "example/app", MarkdownLinkKind.Release)
        assertCard("$repo/commit/0a1b2c3d4e5f", "0a1b2c3", "example/app", MarkdownLinkKind.Commit)
        assertCard("$repo/discussions/45", "#45", "example/app", MarkdownLinkKind.Discussion)
        assertCard("$repo/pull/new", "New", "github.com › example › app › pull")
    }

    @Test
    fun unknownSitesAreNamedByTheirPath() {
        assertCard("https://www.example.com/blog/2026/getting-started-with-kmp?utm_source=x", "Getting started with kmp", "example.com › blog")
        assertCard("https://docs.example.org/en-US/guides/event_streams.html", "Event streams", "docs.example.org › guides")
        assertCard("https://example.net/posts/8f3a9c1b2d", "Posts", "example.net")
        assertCard("https://example.net/posts/native-lists-8f3a9c1b2d/", "Native lists", "example.net › posts")
        assertCard("https://example.com/caf%C3%A9-guide", "Café guide", "example.com")
        assertCard("https://example.com/2026/12/28", "example.com", "example.com")
        assertCard("https://example.com", "example.com", "example.com")
    }

    @Test
    fun linkTextNamesTheCardUnlessItSaysNothing() {
        assertCard("[a talk on lists](https://example.net/watch?v=1)", "a talk on lists", "example.net › watch")
        assertCard("[here](https://example.com/docs/events)", "Events", "example.com › docs")
        assertCard("[https://other.example/login](https://example.com/docs)", "Docs", "example.com")
        assertCard("[Node.js](https://example.com/docs)", "Node.js", "example.com › docs")
    }

    @Test
    fun localServersKeepTheirPort() {
        assertCard("http://localhost:4096/doc", "localhost:4096", "localhost:4096/doc", MarkdownLinkKind.LocalServer)
        assertCard("[the page](http://192.168.1.2:8080/)", "the page", "192.168.1.2:8080", MarkdownLinkKind.LocalServer)
        assertCard("http://box.tail1234.ts.net/a", "box.tail1234.ts.net", "box.tail1234.ts.net/a", MarkdownLinkKind.LocalServer)
        assertCard("http://203.0.113.5/status", "Status", "203.0.113.5")
        assertEquals(2, links("[a](http://localhost:4096/doc) [b](http://localhost:3000/doc)").size)
    }

    // Read directly: markdown treats the brackets and backslash as its own syntax.
    @Test
    fun unusualAddressesAreReadAsABrowserWould() {
        fun card(address: String) = parseWebAddress(address)!!.preview("")
        assertEquals(MarkdownLinkKind.Web, card("https://[2001:db8::1]/status").kind)
        assertEquals("Status", card("https://[2001:db8::1]/status").title)
        listOf("http://[::1]:4096/doc", "http://[fd12::1]/doc", "http://[fe80::1]/doc").forEach {
            assertEquals(MarkdownLinkKind.LocalServer, card(it).kind, it)
        }
        assertEquals("example/app", card("""https://github.com\example\app""").title)
    }

    @Test
    fun theRealSiteAlwaysShows() {
        assertCard("[x](https://github.com@example.org/a1/pull/1)", "x", "example.org › pull")
        assertCard("https://github.com.example.com/example/app/pull/1", "Pull", "github.com.example.com › example › app")
        assertCard("[x](https://github.com.signin.account.verify.example.com)", "x", "…signin.account.verify.example.com")
        assertCard("[x](https://example.com/a%E2%80%AEb-page)", "x", "example.com › a%E2%80%AEb-page")
        assertCard("[x](https://example.com/a\u202Eb-page)", "x", "example.com › ab-page")
        assertCard("[other.com](https://example.com/docs)", "Docs", "example.com")
        assertCard("[README.md](https://example.com/docs)", "README.md", "example.com › docs")
        assertEquals("example.com", links("https://docs.example.com./a").single().site)
        assertEquals("example.co.uk", links("https://docs.example.co.uk/a").single().site)
        assertEquals("example.com", links("https://docs.example.com/a").single().site)
    }

    @Test
    fun nonWebLinksAndCodeGetNoCard() {
        val links =
            links(
                "[mail](mailto:someone@example.com) [file](./README.md) [none](https://) `https://example.com/in-code`\n\n" +
                    "```\nhttps://example.com/in-fence\n```",
            )

        assertTrue(links.isEmpty(), links.toString())
    }

    @Test
    fun oneCardPerAddressWhateverItsSpelling() {
        val links = links("[first](https://example.com/x) then https://EXAMPLE.com/x/ and http://www.example.com/x")

        assertEquals(listOf("first"), links.map { it.title })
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
