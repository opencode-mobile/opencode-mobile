package dev.opencode.mobile.domain.push

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushPresenterTest {
    private fun present(json: String): PushPresentation? =
        PushPresenter.present(
            message = requireNotNull(PushMessage.parse(json)),
            fallbackTitle = "OpenCode",
        )

    private val permission =
        """{"v":1,"type":"permission","id":"per_1","time":5,"sessionID":"ses_parent","attention":true,"title":"Fix the login bug",
           "body":"Needs permission: shell","data":{"requestID":"per_1","replySessionID":"ses_child","action":"shell",
           "resources":["git add .","git push origin main"],"decisions":["once","always","reject"]}}"""

    private val form =
        """{"v":1,"type":"form","id":"frm_1","time":5,"sessionID":"ses_parent","attention":true,"title":"Fix the login bug",
           "body":"Which database should the cache use?","data":{"formID":"frm_1","replySessionID":"ses_child","fieldCount":1,
           "inlineReply":true,"fields":[{"key":"q0","type":"string","description":"Which database should the cache use?","custom":true,
           "options":[{"label":"Postgres"},{"label":"SQLite","value":"sqlite"}]}]}}"""

    @Test
    fun aPermissionOffersExactlyItsDecisionsAndListsItsResources() {
        val shown = requireNotNull(present(permission))
        assertEquals(PushChannel.NeedsYou, shown.channel)
        assertEquals("Fix the login bug", shown.title)
        assertEquals("Needs permission: shell", shown.text)
        assertEquals("Needs permission: shell\ngit add .\ngit push origin main", shown.expandedText)
        assertEquals(
            listOf("once", "always", "reject"),
            shown.actions.map { (it as PushAction.Permission).decision },
        )
        assertEquals(PushPending("ses_child", requestId = "per_1", formId = null), shown.pending)

        val onceOnly = requireNotNull(present(permission.replace("\"once\",\"always\",\"reject\"", "\"once\",\"reject\"")))
        assertEquals(listOf("once", "reject"), onceOnly.actions.map { (it as PushAction.Permission).decision })
    }

    @Test
    fun aTruncatedPermissionNeverOffersAllow() {
        val shown = requireNotNull(present(permission.replace("\"action\":\"shell\"", "\"action\":\"shell\",\"truncated\":true")))
        assertEquals(listOf("reject"), shown.actions.map { (it as PushAction.Permission).decision })
    }

    @Test
    fun anInlineFormOffersItsOptionsAndATypedAnswerWhenCustom() {
        val shown = requireNotNull(present(form))
        assertEquals(PushChannel.NeedsYou, shown.channel)
        val options = shown.actions.filterIsInstance<PushAction.FormOption>()
        assertEquals(listOf("Postgres", "SQLite"), options.map { it.label })
        assertEquals(listOf("Postgres", "sqlite"), options.map { it.value })
        assertTrue(shown.actions.last() is PushAction.FormText)
        assertEquals(PushPending("ses_child", requestId = null, formId = "frm_1"), shown.pending)
    }

    @Test
    fun aFormThatCantBeAnsweredInlineOnlyOpensTheSession() {
        assertTrue(requireNotNull(present(form.replace("\"inlineReply\":true,", ""))).actions.isEmpty())
        assertTrue(requireNotNull(present(form.replace("\"fieldCount\":1", "\"fieldCount\":3"))).actions.isEmpty())
        assertTrue(requireNotNull(present(form.replace("\"type\":\"string\"", "\"type\":\"boolean\""))).actions.isEmpty())
    }

    @Test
    fun withoutCustomOnlyTheOptionsAreOffered() {
        val shown = requireNotNull(present(form.replace("\"custom\":true,", "")))
        assertEquals(2, shown.actions.size)
        assertTrue(shown.actions.all { it is PushAction.FormOption })
    }

    @Test
    fun moreOptionsThanFitAreNotOfferedAsButtons() {
        val many = form.replace("{\"label\":\"SQLite\",\"value\":\"sqlite\"}", "{\"label\":\"SQLite\"},{\"label\":\"Redis\"}")
        val shown = requireNotNull(present(many))
        // Custom leaves room for two option buttons; three options means none, plus the typed answer.
        assertEquals(listOf(PushAction.FormText("ses_child", "frm_1", "q0", multiselect = false)), shown.actions)
    }

    @Test
    fun aTurnShowsItsTextAndOffersReply() {
        val turn =
            """{"v":1,"type":"turn","id":"ses_parent","time":5,"sessionID":"ses_parent","title":"Fix the login bug","body":"Finished",
               "data":{"outcome":"succeeded","text":"All tests pass."}}"""
        val shown = requireNotNull(present(turn))
        assertEquals(PushChannel.Finished, shown.channel)
        assertEquals("All tests pass.", shown.text)
        assertEquals(listOf(PushAction.Reply), shown.actions)
        assertNull(shown.pending)
        assertEquals("Finished", requireNotNull(present(turn.replace("\"text\":\"All tests pass.\"", "\"x\":1"))).text)
    }

    @Test
    fun anUnknownTypeShowsTitleAndBodyWithoutActions() {
        val shown = requireNotNull(present("""{"v":1,"type":"goal","id":"g","time":1,"title":"Goal","body":"Reached"}"""))
        assertEquals("Goal", shown.title)
        assertEquals("Reached", shown.text)
        assertTrue(shown.actions.isEmpty())
        val laterVersion = requireNotNull(present(permission.replaceFirst("\"v\":1", "\"v\":2")))
        assertTrue(laterVersion.actions.isEmpty())
        assertEquals("Needs permission: shell", laterVersion.text)
    }

    @Test
    fun nothingIsShownWithoutABody() {
        assertNull(present("""{"v":1,"type":"clear","ids":["per_1"],"time":1}"""))
        assertNull(present("""{"v":1,"type":"goal","title":"Goal"}"""))
        assertEquals("OpenCode", present("""{"v":1,"type":"goal","body":"Reached"}""")?.title)
    }

    @Test
    fun formAnswersUseAStringOrAListByFieldType() {
        assertEquals(JsonPrimitive("sqlite"), PushReplySender.answerBody("q0", "sqlite", multiselect = false).answer["q0"])
        assertEquals(
            JsonArray(listOf(JsonPrimitive("a"))),
            PushReplySender.answerBody("q0", "a", multiselect = true).answer["q0"],
        )
    }
}
