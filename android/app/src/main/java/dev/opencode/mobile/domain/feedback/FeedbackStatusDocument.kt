package dev.opencode.mobile.domain.feedback

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Reads the backend's Firestore `feedbackStatus/{reportId}` document (#1151) from its REST
 * encoding: `fields.status.stringValue`, `fields.issueNumber.integerValue` (a decimal string)
 * and `fields.issueUrl.stringValue`.
 */
object FeedbackStatusDocument {
    const val STATUS_FILED = "filed"
    const val STATUS_REJECTED = "rejected"
    const val STATUS_ERROR = "error"

    fun parse(document: JsonObject): FeedbackIssueStatus {
        val fields = runCatching { document["fields"]?.jsonObject }.getOrNull() ?: return FeedbackIssueStatus.Pending
        val status = fields.value("status", "stringValue") ?: return FeedbackIssueStatus.Pending
        when (status) {
            STATUS_FILED -> Unit
            STATUS_REJECTED, STATUS_ERROR -> return FeedbackIssueStatus.Unavailable
            // A status this build does not know yet: keep asking until the window ends.
            else -> return FeedbackIssueStatus.Pending
        }
        val number = fields.value("issueNumber", "integerValue")?.toIntOrNull()?.takeIf { it > 0 }
        val url = fields.value("issueUrl", "stringValue")?.takeIf(FeedbackGitHubLinks::isGitHubUrl)
        return if (number != null && url != null) {
            FeedbackIssueStatus.Posted(number, url)
        } else {
            FeedbackIssueStatus.Unavailable
        }
    }

    private fun JsonObject.value(
        field: String,
        type: String,
    ): String? {
        val wrapper = runCatching { this[field]?.jsonObject }.getOrNull() ?: return null
        return runCatching { wrapper[type]?.jsonPrimitive?.contentOrNull }.getOrNull()
    }
}
