package dev.opencode.mobile.domain.push

import dev.opencode.mobile.data.remote.SessionsApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PushReconcileTest {
    @Test
    fun waitingIdsAreThePermissionsAndFormsOfTheSession() =
        runTest {
            val paths = mutableListOf<String>()
            val api =
                api { path ->
                    paths += path
                    when (path) {
                        "/api/session/ses_child/permission" ->
                            HttpStatusCode.OK to """{"data":[{"id":"per_1","sessionID":"ses_child","action":"shell"}]}"""
                        else -> HttpStatusCode.OK to """{"data":[{"id":"frm_1","sessionID":"ses_child"}]}"""
                    }
                }
            assertEquals(setOf("per_1", "frm_1"), PushReconcile.waitingIds(api, "ses_child"))
            assertEquals(listOf("/api/session/ses_child/permission", "/api/session/ses_child/form"), paths)
        }

    @Test
    fun aDeletedSessionHasNothingWaiting() =
        runTest {
            val api = api { HttpStatusCode.NotFound to """{"_tag":"NotFound","message":"Session not found"}""" }
            assertTrue(PushReconcile.waitingIds(api, "ses_gone").isEmpty())
        }

    @Test
    fun aServerThatCouldNotAnswerIsNotTakenForAnEmptyOne() =
        runTest {
            listOf(HttpStatusCode.InternalServerError, HttpStatusCode.Unauthorized, HttpStatusCode.ServiceUnavailable).forEach { status ->
                try {
                    PushReconcile.waitingIds(api { status to "" }, "ses_child")
                    fail("expected a failure for $status")
                } catch (error: ResponseException) {
                    assertEquals(status, error.response.status)
                }
            }
        }

    @Test
    fun onlyNotificationsWhoseRequestIsNoLongerWaitingAreSettled() {
        val shown =
            listOf(
                "ref:per_1" to PushPending("ses_child", requestId = "per_1", formId = null),
                "ref:per_2" to PushPending("ses_child", requestId = "per_2", formId = null),
                "ref:frm_1" to PushPending("ses_child", requestId = null, formId = "frm_1"),
                "ref:none" to PushPending("ses_child", requestId = null, formId = null),
            )
        assertEquals(listOf("ref:per_2"), PushReconcile.settled(shown, waiting = setOf("per_1", "frm_1")))
        // A deleted session: every request of it is settled.
        assertEquals(listOf("ref:per_1", "ref:per_2", "ref:frm_1"), PushReconcile.settled(shown, waiting = emptySet()))
    }

    private fun api(answer: (String) -> Pair<HttpStatusCode, String>): SessionsApi {
        val json = Json { ignoreUnknownKeys = true }
        val client =
            HttpClient(
                MockEngine { request ->
                    val (status, body) = answer(request.url.encodedPath)
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ) {
                install(ContentNegotiation) { json(json) }
            }
        return SessionsApi(client, json)
    }
}
