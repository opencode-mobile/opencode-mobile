package dev.opencode.mobile.network

/**
 * Ktor's request log reports a cancelled call ("REQUEST … failed with exception:
 * JobCancellationException …", OkHttp's "IOException: Canceled") as a failure. Those calls were
 * cancelled by their caller, so the line says cancelled instead (same as iOS `API cancelled`).
 */
internal object ApiLogLines {
    private const val FAILED = " failed with exception: "

    fun describe(message: String): String {
        val at = message.indexOf(FAILED)
        if (at < 0) return message
        val cause = message.substring(at + FAILED.length)
        val cancelled =
            cause.contains("CancellationException") ||
                cause.startsWith("java.io.IOException: Canceled") ||
                cause.startsWith("java.io.IOException: canceled")
        if (!cancelled) return message
        return message.substring(0, at) + " cancelled"
    }
}
