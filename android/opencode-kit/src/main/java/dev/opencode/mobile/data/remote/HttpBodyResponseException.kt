package dev.opencode.mobile.data.remote

import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * A non-2xx response whose body was read, so callers can surface the server's
 * own error `message` instead of Ktor's request description.
 */
class HttpBodyResponseException(
    response: HttpResponse,
    val bodyText: String,
) : ResponseException(response, bodyText)

/**
 * This response, or [HttpBodyResponseException] for a non-2xx one. The app's client does not
 * check the status itself, and an error body can decode as a DTO whose fields all have defaults.
 */
internal suspend fun HttpResponse.requireSuccess(): HttpResponse {
    if (status.isSuccess()) return this
    val text =
        try {
            bodyAsText()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // The status alone still says the request failed.
            ""
        }
    throw HttpBodyResponseException(this, text)
}
