package dev.opencode.mobile.platform

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri

/**
 * Something outside the app that the system opens: a web page, a settings screen, a share sheet.
 * Every such hand-off goes through an [ExternalLauncher], which is the only code that calls
 * `startActivity` for one, so a device with no app for it gets a result instead of a crash (#1229).
 */
sealed interface ExternalTarget {
    /** A web page. Only `http` and `https` open; anything else is [ExternalLaunchResult.Rejected]. */
    data class Web(
        val url: String,
    ) : ExternalTarget

    /** A link an in-app browser hands to the system: `http`, `https`, `mailto` or `tel`. */
    data class SystemLink(
        val url: String,
    ) : ExternalTarget

    /** An app's store page: the store app first, then its web page. */
    data class StoreListing(
        val packageName: String,
    ) : ExternalTarget

    /** This app's page in system settings. */
    data object AppSettings : ExternalTarget

    /** This app's notification settings; [AppSettings] where the system has no such page. */
    data object AppNotificationSettings : ExternalTarget

    /** The system share sheet for [send] (an `ACTION_SEND` or `ACTION_SEND_MULTIPLE` intent). */
    class Share(
        val send: Intent,
        val chooserTitle: String,
    ) : ExternalTarget
}

sealed interface ExternalLaunchResult {
    data object Opened : ExternalLaunchResult

    /** No app on the device takes it. [copyable] is the link, when the target is one. */
    data class NoHandler(
        val copyable: String?,
    ) : ExternalLaunchResult

    /** The system refused the launch (a restricted profile, a handler that is not exported). */
    data class Blocked(
        val copyable: String?,
    ) : ExternalLaunchResult

    /** Not a target the app opens: a scheme outside the target's list, or no scheme at all. */
    data object Rejected : ExternalLaunchResult
}

/**
 * What goes to logs and analytics when a launch fails. Identifiers only: never the link, and
 * never the exception, whose message holds the link.
 */
data class ExternalLaunchFailure(
    val kind: String,
    val reason: String,
) {
    companion object {
        const val REASON_NO_HANDLER = "no_handler"
        const val REASON_BLOCKED = "blocked"

        /** Not a target the app opens; nothing was handed to the system. Same value on iOS. */
        const val REASON_REJECTED = "rejected"

        /** [GuardedLaunch]'s kind: a picker, a save dialog or the camera. */
        const val KIND_ACTIVITY_RESULT = "activity_result"
    }
}

interface ExternalLauncher {
    fun open(target: ExternalTarget): ExternalLaunchResult
}

/** One intent to try. Plain values, so [ExternalLaunchPlanner] runs in a JVM test. */
sealed interface ExternalLaunchAttempt {
    data class View(
        val uri: String,
    ) : ExternalLaunchAttempt

    /** A settings screen by its intent [action]; [packageUri] adds a `package:` data URI. */
    data class Settings(
        val action: String,
        val packageName: String,
        val packageUri: Boolean,
    ) : ExternalLaunchAttempt

    class Chooser(
        val send: Intent,
        val title: String,
    ) : ExternalLaunchAttempt
}

/** The attempts for a target, in order; the first one the system takes wins. */
data class ExternalLaunchPlan(
    val kind: String,
    val attempts: List<ExternalLaunchAttempt>,
    /** The link to offer for copying when nothing opens it. */
    val copyable: String? = null,
)

object ExternalLaunchPlanner {
    const val ACTION_APP_SETTINGS = "android.settings.APPLICATION_DETAILS_SETTINGS"
    const val ACTION_APP_NOTIFICATION_SETTINGS = "android.settings.APP_NOTIFICATION_SETTINGS"

    /** Android 8.0, the first with a notification settings page per app. */
    private const val SDK_O = 26

    private val webSchemes = setOf("http", "https")
    private val systemLinkSchemes = webSchemes + setOf("mailto", "tel")
    private val schemePattern = Regex("^([A-Za-z][A-Za-z0-9+.-]*):(.+)$", RegexOption.DOT_MATCHES_ALL)

    /** What [target] is, for logs and analytics. The link kinds and settings kinds match iOS. */
    fun kind(target: ExternalTarget): String =
        when (target) {
            is ExternalTarget.Web -> "web"
            is ExternalTarget.SystemLink -> "system_link"
            is ExternalTarget.StoreListing -> "store"
            ExternalTarget.AppSettings -> "app_settings"
            ExternalTarget.AppNotificationSettings -> "notification_settings"
            is ExternalTarget.Share -> "share"
        }

    /** Null when [target] is not one the app opens. */
    fun plan(
        target: ExternalTarget,
        packageName: String,
        sdkInt: Int,
    ): ExternalLaunchPlan? =
        when (target) {
            is ExternalTarget.Web -> link(kind(target), target.url, webSchemes)
            is ExternalTarget.SystemLink -> link(kind(target), target.url, systemLinkSchemes)
            is ExternalTarget.StoreListing -> {
                val web = "https://play.google.com/store/apps/details?id=${target.packageName}"
                ExternalLaunchPlan(
                    kind = kind(target),
                    attempts =
                        listOf(
                            ExternalLaunchAttempt.View("market://details?id=${target.packageName}"),
                            ExternalLaunchAttempt.View(web),
                        ),
                    copyable = web,
                )
            }
            ExternalTarget.AppSettings -> ExternalLaunchPlan(kind(target), listOf(appSettings(packageName)))
            ExternalTarget.AppNotificationSettings ->
                ExternalLaunchPlan(
                    kind = kind(target),
                    attempts =
                        buildList {
                            if (sdkInt >= SDK_O) {
                                add(ExternalLaunchAttempt.Settings(ACTION_APP_NOTIFICATION_SETTINGS, packageName, packageUri = false))
                            }
                            add(appSettings(packageName))
                        },
                )
            is ExternalTarget.Share ->
                ExternalLaunchPlan(kind(target), listOf(ExternalLaunchAttempt.Chooser(target.send, target.chooserTitle)))
        }

    private fun appSettings(packageName: String) = ExternalLaunchAttempt.Settings(ACTION_APP_SETTINGS, packageName, packageUri = true)

    /**
     * A link opens when its scheme is one of [schemes]. Only the scheme is judged: the rest of a
     * link a person can tap is often not a strict URI (a `|` or a space in a query), and the app
     * that opens it copes.
     */
    private fun link(
        kind: String,
        raw: String,
        schemes: Set<String>,
    ): ExternalLaunchPlan? {
        val url = raw.trim()
        val match = schemePattern.find(url) ?: return null
        val scheme = match.groupValues[1].lowercase()
        if (scheme !in schemes) return null
        return ExternalLaunchPlan(kind, listOf(ExternalLaunchAttempt.View(url)), copyable = url)
    }
}

/**
 * Runs a plan through [start], which throws [ActivityNotFoundException] or [SecurityException]
 * when the system does not take an attempt. Only those two are caught; anything else is a bug
 * and propagates. [onFailure] gets identifiers only, for a rejected target too.
 */
class PlannedExternalLauncher(
    private val packageName: String,
    private val sdkInt: Int,
    private val onFailure: (ExternalLaunchFailure) -> Unit,
    private val start: (ExternalLaunchAttempt) -> Unit,
) : ExternalLauncher {
    override fun open(target: ExternalTarget): ExternalLaunchResult {
        val plan = ExternalLaunchPlanner.plan(target, packageName, sdkInt)
        if (plan == null) {
            onFailure(ExternalLaunchFailure(ExternalLaunchPlanner.kind(target), ExternalLaunchFailure.REASON_REJECTED))
            return ExternalLaunchResult.Rejected
        }
        var blocked = false
        for (attempt in plan.attempts) {
            try {
                start(attempt)
                return ExternalLaunchResult.Opened
            } catch (_: ActivityNotFoundException) {
                // The exception's message holds the link: it is dropped, not logged.
                blocked = false
            } catch (_: SecurityException) {
                blocked = true
            }
        }
        // The last attempt's failure is the one the user is told about.
        return if (blocked) {
            onFailure(ExternalLaunchFailure(plan.kind, ExternalLaunchFailure.REASON_BLOCKED))
            ExternalLaunchResult.Blocked(plan.copyable)
        } else {
            onFailure(ExternalLaunchFailure(plan.kind, ExternalLaunchFailure.REASON_NO_HANDLER))
            ExternalLaunchResult.NoHandler(plan.copyable)
        }
    }
}

/**
 * Guards a launch that is not an [ExternalTarget]: an activity-result launcher's `launch` (a
 * picker, a save dialog, the camera). Same two exceptions, same identifiers-only [onFailure].
 */
object GuardedLaunch {
    fun run(
        onFailure: (ExternalLaunchFailure) -> Unit,
        launch: () -> Unit,
    ): ExternalLaunchResult =
        try {
            launch()
            ExternalLaunchResult.Opened
        } catch (_: ActivityNotFoundException) {
            onFailure(ExternalLaunchFailure(ExternalLaunchFailure.KIND_ACTIVITY_RESULT, ExternalLaunchFailure.REASON_NO_HANDLER))
            ExternalLaunchResult.NoHandler(copyable = null)
        } catch (_: SecurityException) {
            onFailure(ExternalLaunchFailure(ExternalLaunchFailure.KIND_ACTIVITY_RESULT, ExternalLaunchFailure.REASON_BLOCKED))
            ExternalLaunchResult.Blocked(copyable = null)
        }
}

/**
 * The launcher for [context]. Outside an activity an intent needs `FLAG_ACTIVITY_NEW_TASK`,
 * which this adds.
 */
fun androidExternalLauncher(
    context: Context,
    onFailure: (ExternalLaunchFailure) -> Unit,
): ExternalLauncher {
    val needsNewTask = !context.isActivity()
    return PlannedExternalLauncher(context.packageName, Build.VERSION.SDK_INT, onFailure) { attempt ->
        val intent = attempt.toIntent()
        if (needsNewTask) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

private fun ExternalLaunchAttempt.toIntent(): Intent =
    when (this) {
        is ExternalLaunchAttempt.View -> Intent(Intent.ACTION_VIEW, uri.toUri())
        is ExternalLaunchAttempt.Settings ->
            if (packageUri) {
                Intent(action, Uri.fromParts("package", packageName, null))
            } else {
                Intent(action).putExtra(EXTRA_APP_PACKAGE, packageName)
            }
        is ExternalLaunchAttempt.Chooser -> Intent.createChooser(send, title)
    }

/** `Settings.EXTRA_APP_PACKAGE`, which is API 26; the string is the same on every version. */
private const val EXTRA_APP_PACKAGE = "android.provider.extra.APP_PACKAGE"

private fun Context.isActivity(): Boolean {
    var current: Context? = this
    while (current != null) {
        if (current is Activity) return true
        current = (current as? ContextWrapper)?.baseContext
    }
    return false
}
