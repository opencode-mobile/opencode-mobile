package dev.opencode.mobile.domain.diagnostic

import android.util.Log
import dev.opencode.kit.BuildConfig

/**
 * Dual-writes redacted diagnostic lines without requiring DI.
 * Prefer [DiagnosticLogger] at Hilt-injected call sites.
 */
object DiagnosticLog {
    fun debug(
        area: DiagnosticLogArea,
        message: String,
    ) {
        write(area, DiagnosticLogLevel.Debug, message)
    }

    fun info(
        area: DiagnosticLogArea,
        message: String,
    ) {
        write(area, DiagnosticLogLevel.Info, message)
    }

    fun warning(
        area: DiagnosticLogArea,
        message: String,
        throwable: Throwable? = null,
    ) {
        write(area, DiagnosticLogLevel.Warning, message, throwable)
    }

    fun error(
        area: DiagnosticLogArea,
        message: String,
        throwable: Throwable? = null,
    ) {
        write(area, DiagnosticLogLevel.Error, message, throwable)
    }

    private fun write(
        area: DiagnosticLogArea,
        level: DiagnosticLogLevel,
        message: String,
        throwable: Throwable? = null,
    ) {
        // Debug lines reach neither the buffer nor, outside debug builds, logcat.
        if (level == DiagnosticLogLevel.Debug && !BuildConfig.DEBUG) return
        // Redacted once here for both sinks; the buffer stores it as is.
        val redacted = DiagnosticLogRedactor.redact(DiagnosticLogCause.appendTo(message, throwable))
        if (level != DiagnosticLogLevel.Debug) {
            DiagnosticLogBuffer.shared.appendRedacted(area = area, level = level, redactedMessage = redacted)
        }
        val tag = "OpenCode.${area.wireValue}"
        // Release builds log only the redacted line: a raw Throwable carries its unredacted
        // message (URLs with credentials, server replies) into logcat, and Log.d is stripped by R8.
        val attachThrowable = BuildConfig.DEBUG
        runCatching {
            when (level) {
                DiagnosticLogLevel.Debug -> if (BuildConfig.DEBUG) Log.d(tag, redacted)
                DiagnosticLogLevel.Info -> Log.i(tag, redacted)
                DiagnosticLogLevel.Warning ->
                    if (throwable == null || !attachThrowable) Log.w(tag, redacted) else Log.w(tag, redacted, throwable)
                DiagnosticLogLevel.Error ->
                    if (throwable == null || !attachThrowable) Log.e(tag, redacted) else Log.e(tag, redacted, throwable)
            }
        }
    }
}
