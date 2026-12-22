package dev.opencode.mobile.domain.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder

class FeedbackGitHubLinksTest {
    private val metadata =
        FeedbackMetadata(
            version = "1.1.0",
            build = "214",
            osVersion = "Android 16",
            device = "Pixel 9",
            locale = "en-GB",
            screen = FeedbackScreen.Settings,
            serverProtocol = "v2",
            serverVersion = "1.3.2",
        )

    @Test
    fun bugForm_usesTheBugTemplateWithPlatformVersionAndBody() {
        val url = FeedbackGitHubLinks.newIssueUrl(FeedbackKind.Bug, "List stays Running\nafter unlock", metadata)

        assertTrue(url.startsWith("https://github.com/opencode-mobile/opencode-mobile/issues/new?template=bug_report.yml&"))
        val query = query(url)
        assertEquals(listOf("template", "title", "platform", "version", "what-happened"), query.map { it.first })
        assertEquals("List stays Running", query.value("title"))
        assertEquals("Android", query.value("platform"))
        assertEquals("1.1.0 (214)", query.value("version"))
        assertEquals(
            "List stays Running\nafter unlock\n\nApp 1.1.0 (214) · Android 16 · Pixel 9 · server 1.3.2 v2",
            query.value("what-happened"),
        )
    }

    @Test
    fun ideaForm_usesTheFeatureTemplateWithProblem() {
        val withoutServer = metadata.copy(serverVersion = null, serverProtocol = null)
        val url = FeedbackGitHubLinks.newIssueUrl(FeedbackKind.Feedback, "Dark icon", withoutServer)

        val query = query(url)
        assertEquals(listOf("template", "title", "problem"), query.map { it.first })
        assertEquals("feature_request.yml", query.value("template"))
        assertEquals("Dark icon", query.value("title"))
        assertEquals("Dark icon\n\nApp 1.1.0 (214) · Android 16 · Pixel 9", query.value("problem"))
    }

    @Test
    fun emptyMessage_leavesTheTitleEmptyAndSendsOnlyTheFacts() {
        val query = query(FeedbackGitHubLinks.newIssueUrl(FeedbackKind.Bug, "   ", metadata))

        assertEquals("", query.value("title"))
        assertEquals("App 1.1.0 (214) · Android 16 · Pixel 9 · server 1.3.2 v2", query.value("what-happened"))
    }

    @Test
    fun longMessage_isCutTo1500CharactersInTheBody() {
        val body = FeedbackGitHubLinks.issueBody("a".repeat(2000), metadata)

        assertEquals("a".repeat(1500) + "\n\nApp 1.1.0 (214) · Android 16 · Pixel 9 · server 1.3.2 v2", body)
    }

    @Test
    fun nonLatinMessage_isCutUntilTheEncodedBodyFits() {
        val facts = "App 1.1.0 (214) · Android 16 · Pixel 9 · server 1.3.2 v2"
        val url = FeedbackGitHubLinks.newIssueUrl(FeedbackKind.Bug, "ж".repeat(1500), metadata)

        val pairs = URI(url).rawQuery.split('&')
        val encoded = pairs.first { it.startsWith("what-happened=") }.removePrefix("what-happened=")
        assertTrue("encoded body is ${encoded.length}", encoded.length <= FeedbackGitHubLinks.MAX_ENCODED_BODY)
        val body = URLDecoder.decode(encoded, Charsets.UTF_8.name())
        assertTrue(body.endsWith("\n\n$facts"))
        val kept = body.removeSuffix("\n\n$facts")
        assertTrue(kept.isNotEmpty() && kept.all { it == 'ж' })
        // One more character would not fit.
        assertTrue(FeedbackGitHubLinks.percentEncode("ж$kept\n\n$facts").length > FeedbackGitHubLinks.MAX_ENCODED_BODY)
    }

    @Test
    fun cutNeverSplitsASurrogatePair() {
        val body = FeedbackGitHubLinks.issueBody("🐛".repeat(750), metadata)

        assertTrue(FeedbackGitHubLinks.percentEncode(body).length <= FeedbackGitHubLinks.MAX_ENCODED_BODY)
        val kept = body.substringBefore("\n\nApp ")
        assertEquals(0, kept.length % 2)
        assertTrue(kept.codePoints().allMatch { it == "🐛".codePointAt(0) })
    }

    @Test
    fun title_collapsesWhitespaceAndCutsAt60WithAnEllipsis() {
        assertEquals("One two three", FeedbackGitHubLinks.issueTitle("  One \t two   three \nsecond line"))
        val cut = FeedbackGitHubLinks.issueTitle("word ".repeat(30))
        assertEquals(60, cut.length)
        assertTrue(cut.endsWith("…"))
        assertEquals("x".repeat(60), FeedbackGitHubLinks.issueTitle("x".repeat(60)))
        assertEquals("x".repeat(59) + "…", FeedbackGitHubLinks.issueTitle("x".repeat(61)))
    }

    @Test
    fun values_arePercentEncodedKeepingOnlyUnreservedCharacters() {
        assertEquals("aZ09-._~", FeedbackGitHubLinks.percentEncode("aZ09-._~"))
        assertEquals("a%20b%26c%3Dd%2Be%23f%2Fg%3F%0A", FeedbackGitHubLinks.percentEncode("a b&c=d+e#f/g?\n"))
        assertEquals("%C2%B7%E2%80%A6%F0%9F%90%9B", FeedbackGitHubLinks.percentEncode("·…🐛"))

        val url = FeedbackGitHubLinks.newIssueUrl(FeedbackKind.Feedback, "a&b=c #1", metadata)
        assertEquals("a&b=c #1", query(url).value("title"))
        assertFalse(url.contains(' '))
    }

    @Test
    fun form_neverCarriesTheServerAddressOrLocale() {
        val url = FeedbackGitHubLinks.newIssueUrl(FeedbackKind.Bug, "Broken", metadata)

        assertFalse(url.contains("en-GB"))
        assertFalse(url.contains("settings"))
    }

    @Test
    fun searchUrl_findsTheFullReportIdInTheBody() {
        assertEquals(
            "https://github.com/opencode-mobile/opencode-mobile/issues?q=" +
                "%221f0de9a4-6c1b-4f3e-9d2a-7b8c9d0e1f2a%22%20in%3Abody",
            FeedbackGitHubLinks.searchUrl("1f0de9a4-6c1b-4f3e-9d2a-7b8c9d0e1f2a"),
        )
    }

    @Test
    fun chooserUrl() {
        assertEquals("https://github.com/opencode-mobile/opencode-mobile/issues/new/choose", FeedbackGitHubLinks.CHOOSER_URL)
    }

    @Test
    fun isGitHubUrl_acceptsOnlyHttpsGitHub() {
        assertTrue(FeedbackGitHubLinks.isGitHubUrl("https://github.com/opencode-mobile/opencode-mobile/issues/1142"))
        assertFalse(FeedbackGitHubLinks.isGitHubUrl("http://github.com/opencode-mobile/opencode-mobile/issues/1142"))
        assertFalse(FeedbackGitHubLinks.isGitHubUrl("https://github.com.example.com/issues/1"))
        assertFalse(FeedbackGitHubLinks.isGitHubUrl("https://example.com/issues/1"))
        assertFalse(FeedbackGitHubLinks.isGitHubUrl("not a url"))
    }

    private fun query(url: String): List<Pair<String, String>> =
        URI(url).rawQuery.split('&').map { pair ->
            val (key, value) = pair.split('=', limit = 2)
            // URLDecoder treats '+' as a space; the encoder never emits a bare '+'.
            key to URLDecoder.decode(value, Charsets.UTF_8.name())
        }

    private fun List<Pair<String, String>>.value(key: String): String = first { it.first == key }.second
}
