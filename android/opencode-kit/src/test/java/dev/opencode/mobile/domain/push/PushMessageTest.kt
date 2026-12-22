package dev.opencode.mobile.domain.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The examples are the ones in opencode's `specs/v2/push.md`. */
class PushMessageTest {
    private val permission =
        """
        {"v":1,"type":"permission","id":"per_1","time":1795644290720,"sessionID":"ses_parent","directory":"/home/me/shop",
         "attention":true,"title":"Fix the login bug","body":"Needs permission: shell",
         "data":{"requestID":"per_1","replySessionID":"ses_child","action":"shell","resources":["git add .","git push origin main"],
          "save":["git add *","git push *"],"decisions":["once","always","reject"],
          "source":{"type":"tool","messageID":"msg_1","id":"call_1"}}}
        """.trimIndent()

    private val form =
        """
        {"v":1,"type":"form","id":"frm_1","time":1795644290720,"sessionID":"ses_parent","directory":"/home/me/shop","attention":true,
         "title":"Fix the login bug","body":"Which database should the cache use?",
         "data":{"formID":"frm_1","replySessionID":"ses_child","kind":"question","fieldCount":1,"inlineReply":true,
          "source":{"type":"tool","messageID":"msg_1","id":"call_1"},
          "fields":[{"key":"q0","type":"string","title":"Database","description":"Which database should the cache use?","custom":true,
           "options":[{"label":"Postgres","description":"Best for production"},{"label":"SQLite","value":"sqlite"}]}]}}
        """.trimIndent()

    private val turn =
        """
        {"v":1,"type":"turn","id":"ses_parent","time":1795644290720,"sessionID":"ses_parent","directory":"/home/me/shop",
         "title":"Fix the login bug","body":"Failed",
         "data":{"outcome":"failed","messageID":"msg_9","idleMessageID":"msg_10","text":"Running the tests now.",
          "error":{"type":"provider.rate-limit","message":"Rate limit exceeded","status":429,"retryAfterMs":30000}}}
        """.trimIndent()

    @Test
    fun parsesThePermissionExample() {
        val message = requireNotNull(PushMessage.parse(permission))
        assertEquals(PushMessage.Kind.Permission, message.kind)
        assertEquals("per_1", message.id)
        assertEquals(1795644290720, message.time)
        assertEquals("ses_parent", message.sessionID)
        assertEquals("/home/me/shop", message.directory)
        assertTrue(message.attention)
        assertEquals("Fix the login bug", message.title)
        assertEquals("Needs permission: shell", message.body)
        val data = requireNotNull(message.permission)
        assertEquals("per_1", data.requestID)
        assertEquals("ses_child", data.replySessionID)
        assertEquals(listOf("git add .", "git push origin main"), data.resources)
        assertEquals(listOf("once", "always", "reject"), data.decisions)
        // "Always allow" is answered in the app, never from a notification (#1176).
        assertEquals(listOf("once", "reject"), data.offeredDecisions)
    }

    @Test
    fun parsesTheFormExample() {
        val message = requireNotNull(PushMessage.parse(form))
        assertEquals(PushMessage.Kind.Form, message.kind)
        val data = requireNotNull(message.form)
        assertEquals("frm_1", data.formID)
        assertEquals("ses_child", data.replySessionID)
        assertEquals("question", data.kind)
        val field = requireNotNull(data.inlineField)
        assertEquals("q0", field.key)
        assertTrue(field.custom)
        assertEquals(listOf("Postgres", "sqlite"), field.options.map { it.answer })
        assertEquals("Best for production", field.options.first().description)
    }

    @Test
    fun parsesTheTurnExample() {
        val message = requireNotNull(PushMessage.parse(turn))
        assertEquals(PushMessage.Kind.Turn, message.kind)
        val data = requireNotNull(message.turn)
        assertEquals("failed", data.outcome)
        assertEquals("Running the tests now.", data.text)
        assertEquals("provider.rate-limit", data.errorType)
        assertEquals("Rate limit exceeded", data.errorMessage)
    }

    @Test
    fun parsesTheClearExample() {
        val message = requireNotNull(PushMessage.parse("""{ "v": 1, "type": "clear", "ids": ["per_1", "per_2"], "time": 1795644290725 }"""))
        assertEquals(PushMessage.Kind.Clear, message.kind)
        assertEquals(listOf("per_1", "per_2"), message.ids)
        assertEquals(1795644290725, message.time)
        assertNull(message.body)
    }

    @Test
    fun anUnknownTypeOrVersionFallsBackToTitleAndBody() {
        val goal = """{"v":1,"type":"goal","id":"g1","time":5,"title":"T","body":"B","sessionID":"ses_1"}"""
        val unknownType = requireNotNull(PushMessage.parse(goal))
        assertEquals(PushMessage.Kind.Other, unknownType.kind)
        assertEquals("T", unknownType.title)
        assertEquals("B", unknownType.body)
        assertEquals("ses_1", unknownType.sessionID)

        val unknownVersion = requireNotNull(PushMessage.parse(permission.replaceFirst("\"v\":1", "\"v\":7")))
        assertEquals(PushMessage.Kind.Other, unknownVersion.kind)
        val laterClear = requireNotNull(PushMessage.parse("""{"v":2,"type":"clear","ids":["a"],"time":1}"""))
        assertEquals(PushMessage.Kind.Other, laterClear.kind)
    }

    @Test
    fun onlyVAndTypeAreRequired() {
        assertNull(PushMessage.parse("""{"type":"turn"}"""))
        assertNull(PushMessage.parse("""{"v":1}"""))
        assertNull(PushMessage.parse("""{"v":"1","type":"turn"}"""))
        assertNull(PushMessage.parse("[]"))
        assertNull(PushMessage.parse("not json"))
        val bare = requireNotNull(PushMessage.parse("""{"v":1,"type":"turn"}"""))
        assertEquals(PushMessage.Kind.Turn, bare.kind)
        assertEquals(0, bare.time)
        assertNull(bare.id)
        assertNull(bare.body)
    }

    @Test
    fun ignoresUnknownKeysAndWrongTypes() {
        val message =
            requireNotNull(
                PushMessage.parse(
                    """{"v":1,"type":"turn","id":"ses_1","time":"soon","title":3,"body":"Finished","extra":{"x":1},"data":{"outcome":"succeeded","new":true}}""",
                ),
            )
        assertEquals(0, message.time)
        assertNull(message.title)
        assertEquals("Finished", message.body)
        assertEquals("succeeded", message.turn?.outcome)
    }

    @Test
    fun idsThatWouldChangeARequestPathAreDropped() {
        val traversal = permission.replace("\"replySessionID\":\"ses_child\"", "\"replySessionID\":\"../../x\"")
        val message = requireNotNull(PushMessage.parse(traversal))
        assertNull(message.permission)
        assertEquals(PushMessage.Kind.Other, message.kind)
        val badSession = requireNotNull(PushMessage.parse(turn.replace("\"sessionID\":\"ses_parent\"", "\"sessionID\":\"ses/1\"")))
        assertNull(badSession.sessionID)
    }

    @Test
    fun aPermissionReadsHowManyResourcesWereLeftOut() {
        val counted = permission.replace("\"action\":\"shell\"", "\"action\":\"shell\",\"resourceCount\":7")
        assertEquals(7, PushMessage.parse(counted)?.permission?.resourceCount)
        assertNull(PushMessage.parse(permission)?.permission?.resourceCount)
        val wrongType = permission.replace("\"action\":\"shell\"", "\"action\":\"shell\",\"resourceCount\":\"7\"")
        assertNull(PushMessage.parse(wrongType)?.permission?.resourceCount)
    }

    @Test
    fun aTruncatedPermissionOffersOnlyDeny() {
        val truncated = permission.replace("\"action\":\"shell\"", "\"action\":\"shell\",\"truncated\":true")
        val data = requireNotNull(PushMessage.parse(truncated)?.permission)
        assertTrue(data.truncated)
        assertEquals(listOf("reject"), data.offeredDecisions)
    }

    @Test
    fun unknownDecisionsAreLeftOut() {
        val odd = permission.replace("[\"once\",\"always\",\"reject\"]", "[\"once\",\"later\",\"reject\"]")
        assertEquals(listOf("once", "reject"), PushMessage.parse(odd)?.permission?.offeredDecisions)
    }

    @Test
    fun formsAnswerInlineOnlyWhenTheMessageCarriesEverything() {
        fun inline(json: String) = PushMessage.parse(json)?.form?.inlineField

        assertNotNull(inline(form))
        assertNull(inline(form.replace("\"inlineReply\":true,", "")))
        assertNull(inline(form.replace("\"fieldCount\":1", "\"fieldCount\":2")))
        assertNull(inline(form.replace("\"type\":\"string\"", "\"type\":\"number\"")))
        assertNotNull(inline(form.replace("\"type\":\"string\"", "\"type\":\"multiselect\"")))
    }

    @Test
    fun customIsFalseUnlessSent() {
        val strict = PushMessage.parse(form.replace("\"custom\":true,", ""))
        assertFalse(requireNotNull(strict?.form?.inlineField).custom)
    }
}
