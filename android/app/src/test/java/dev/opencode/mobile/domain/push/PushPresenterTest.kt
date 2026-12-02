package dev.opencode.mobile.domain.push

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun aPermissionOffersAllowOnceAndDenyAndListsItsResources() {
        val shown = requireNotNull(present(permission))
        assertEquals(PushChannel.NeedsYou, shown.channel)
        assertEquals("Fix the login bug", shown.title)
        assertEquals("Needs permission: shell", shown.text)
        assertEquals("Needs permission: shell\ngit add .\ngit push origin main", shown.expandedText)
        // "Always allow" stays in the app (#1176).
        assertEquals(
            listOf("once", "reject"),
            shown.actions.map { (it as PushAction.Permission).decision },
        )
        assertEquals(PushPending("ses_child", requestId = "per_1", formId = null), shown.pending)

        val rejectOnly = requireNotNull(present(permission.replace("\"once\",\"always\",\"reject\"", "\"reject\"")))
        assertEquals(listOf("reject"), rejectOnly.actions.map { (it as PushAction.Permission).decision })
        val alwaysOnly = requireNotNull(present(permission.replace("\"once\",\"always\",\"reject\"", "\"always\"")))
        assertTrue(alwaysOnly.actions.isEmpty())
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
    fun withoutATypedAnswerThreeOptionsFitAndFourDoNot() {
        val three =
            form
                .replace("\"custom\":true,", "")
                .replace("{\"label\":\"SQLite\",\"value\":\"sqlite\"}", "{\"label\":\"SQLite\"},{\"label\":\"Redis\"}")
        assertEquals(3, requireNotNull(present(three)).actions.filterIsInstance<PushAction.FormOption>().size)
        val four = three.replace("{\"label\":\"Redis\"}", "{\"label\":\"Redis\"},{\"label\":\"MySQL\"}")
        assertTrue(requireNotNull(present(four)).actions.isEmpty())
    }

    @Test
    fun aNotificationButtonCanNotSendAlwaysAllow() {
        assertTrue(PushReplyRequest.Permission("ses_child", "per_1", "once").isWellFormed())
        assertTrue(PushReplyRequest.Permission("ses_child", "per_1", "reject").isWellFormed())
        assertFalse(PushReplyRequest.Permission("ses_child", "per_1", "always").isWellFormed())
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

    @Test
    fun aMultiselectQuestionHasNoOptionButtons() {
        val multiselect = form.replace("\"type\":\"string\"", "\"type\":\"multiselect\"")
        val shown = requireNotNull(present(multiselect))
        // One button can't say several choices: only the typed answer is left.
        assertEquals(listOf(PushAction.FormText("ses_child", "frm_1", "q0", multiselect = true)), shown.actions)
        assertTrue(requireNotNull(present(multiselect.replace("\"custom\":true,", ""))).actions.isEmpty())
    }

    @Test
    fun aPermissionWithoutItsResourcesShowsHowManyThereAre() {
        val counted = permission.replace("\"resources\":[\"git add .\",\"git push origin main\"]", "\"resourceCount\":7")
        assertEquals("Needs permission: shell\n(7)", requireNotNull(present(counted)).expandedText)
        val listed = permission.replace("\"action\":\"shell\"", "\"action\":\"shell\",\"resourceCount\":2")
        assertEquals("Needs permission: shell\ngit add .\ngit push origin main", requireNotNull(present(listed)).expandedText)
    }

    @Test
    fun belowAndroid12NothingCanBeAnsweredFromTheNotification() {
        val shown = requireNotNull(present(permission))
        assertEquals(shown, shown.forDevice(sdkInt = 31))
        assertEquals(shown, shown.forDevice(sdkInt = 36))
        val locked = shown.forDevice(sdkInt = 30)
        assertTrue(locked.actions.isEmpty())
        assertTrue(shown.forDevice(sdkInt = 24).actions.isEmpty())
        // Reconcile still needs the ids, and the text is unchanged.
        assertEquals(shown.copy(actions = emptyList()), locked)
    }

    @Test
    fun aFailedReplyKeepsItsButtonsAndPendingIdsUnderTheFailureText() {
        val shown = requireNotNull(present(permission))
        val failed = shown.failed("Couldn't send that.")
        assertEquals("Couldn't send that.", failed.text)
        assertEquals("Couldn't send that.\nNeeds permission: shell\ngit add .\ngit push origin main", failed.expandedText)
        assertEquals(shown.actions, failed.actions)
        assertEquals(shown.pending, failed.pending)
        assertEquals(shown.channel, failed.channel)
        // A second failure doesn't stack the text.
        assertEquals(failed, failed.failed("Couldn't send that."))
    }

    @Test
    fun aPresentationSurvivesTheNotificationExtrasRoundTrip() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        listOf(permission, form).forEach { message ->
            val shown = requireNotNull(present(message))
            val text = json.encodeToString(PushPresentation.serializer(), shown)
            assertEquals(shown, json.decodeFromString(PushPresentation.serializer(), text))
        }
        val turn = PushPresentation(PushChannel.Finished, "t", "x", "x", listOf(PushAction.Reply), pending = null)
        assertEquals(turn, json.decodeFromString(PushPresentation.serializer(), json.encodeToString(PushPresentation.serializer(), turn)))
    }

    @Test
    fun aFailedReplyWhoseNotificationIsGoneOffersItsOwnButtonAgain() {
        val permission = PushReplyRequest.Permission("ses_child", "per_1", "once").retryPresentation("Fix the login bug")
        assertEquals(listOf(PushAction.Permission("ses_child", "per_1", "once")), permission.actions)
        assertEquals(PushPending("ses_child", requestId = "per_1", formId = null), permission.pending)
        assertEquals(PushChannel.NeedsYou, permission.channel)
        assertEquals("Couldn't send that.", permission.failed("Couldn't send that.").expandedText)

        val answer = PushReplyRequest.Answer("ses_child", "frm_1", "q0", multiselect = false).retryPresentation("t")
        assertEquals(listOf(PushAction.FormText("ses_child", "frm_1", "q0", multiselect = false)), answer.actions)
        assertEquals(PushPending("ses_child", requestId = null, formId = "frm_1"), answer.pending)

        val option = PushReplyRequest.Option("ses_child", "frm_1", "q0", multiselect = false, value = "sqlite").retryPresentation("t")
        assertEquals("sqlite", (option.actions.single() as PushAction.FormOption).value)

        val prompt = PushReplyRequest.Prompt("ses_parent").retryPresentation("t")
        assertEquals(listOf(PushAction.Reply), prompt.actions)
        assertNull(prompt.pending)
        assertEquals(PushChannel.Finished, prompt.channel)
    }

    @Test
    fun everyTapTargetAndButtonHasItsOwnIntentIdentity() {
        val first = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a:per_1"
        val second = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a:per_2"
        val identities =
            listOf(first, second).flatMap { key ->
                listOf(PushIntentIdentity.open(key)) +
                    (0..2).flatMap { slot -> listOf(true, false).map { typed -> PushIntentIdentity.action(key, slot, typed) } }
            }
        assertEquals(identities.size, identities.toSet().size)
        // An id is the server's text: it can't add path segments or end the URI early.
        val odd = PushIntentIdentity.action("ref:a/b?c#d e", slot = 0, typed = false)
        assertEquals("opencode-push://notification/ref%3Aa%2Fb%3Fc%23d+e/action/0/tap", odd)
        assertTrue(PushIntentIdentity.open("ref:a/open") != PushIntentIdentity.open("ref:a"))
    }
}
