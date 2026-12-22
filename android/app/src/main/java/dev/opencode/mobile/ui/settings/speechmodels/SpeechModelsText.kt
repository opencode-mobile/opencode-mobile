package dev.opencode.mobile.ui.settings.speechmodels

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.speech.SpeechModel
import dev.opencode.mobile.domain.speech.SpeechModelCoverage
import dev.opencode.mobile.domain.speech.SpeechModelNote
import dev.opencode.mobile.domain.speech.SpeechModelProblem
import dev.opencode.mobile.domain.speech.SpeechModelsState
import java.util.Locale

/** The platform's name in "No <language> model for <device> yet": a product name, not translated. */
internal const val SPEECH_MODELS_DEVICE_NAME = "Android"

/** The language's name in the app's language, from the platform's locale data. */
@Composable
@ReadOnlyComposable
fun spokenLanguageName(
    code: String,
    capitalized: Boolean = true,
): String {
    val appLocale = LocalConfiguration.current.locales[0]
    return languageName(code, appLocale, capitalized)
}

/** The name as [appLocale] writes it inside a sentence ("anglais" in French), or [capitalized] for the start of a line. */
fun languageName(
    code: String,
    appLocale: Locale,
    capitalized: Boolean = true,
): String {
    val name = Locale.forLanguageTag(code).getDisplayLanguage(appLocale).ifBlank { code }
    return if (capitalized) startOfLine(name, appLocale) else name
}

/** Capitalises the first letter, for a line whose translation may begin with a language name. */
fun startOfLine(
    text: String,
    appLocale: Locale,
): String = text.replaceFirstChar { it.titlecase(appLocale) }

/**
 * A line whose translation may begin with a language name: the name in its in-sentence form as the first argument,
 * [formatArgs] after it, the line capitalised ("Dictée en anglais", "Inglese non supportato").
 */
@Composable
@ReadOnlyComposable
fun spokenLanguageLine(
    resId: Int,
    code: String,
    vararg formatArgs: Any,
): String {
    val appLocale = LocalConfiguration.current.locales[0]
    return startOfLine(stringResource(resId, languageName(code, appLocale, capitalized = false), *formatArgs), appLocale)
}

/** Decimal MB and GB, as the platform formats file sizes. */
@Composable
fun speechModelSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** "A · B · C" with the shared joiner. */
@Composable
fun joinedSpeechText(parts: List<String>): String =
    parts.filter { it.isNotBlank() }.reduceOrNull { acc, part -> stringResource(R.string.speech_models_joined, acc, part) }.orEmpty()

/** The name a model shows: built-in dictation's comes from strings, every other is verbatim. */
@Composable
fun speechModelName(model: SpeechModel): String = if (model.builtIn) stringResource(R.string.speech_models_built_in) else model.name

@Composable
fun speechModelNote(note: SpeechModelNote): String =
    stringResource(
        when (note) {
            SpeechModelNote.Fastest -> R.string.speech_models_note_fastest
            SpeechModelNote.MoreAccurateSlower -> R.string.speech_models_note_more_accurate_slower
            SpeechModelNote.WeakerOutsideMajor -> R.string.speech_models_note_weaker_outside_major
            SpeechModelNote.AccurateButSlow -> R.string.speech_models_note_accurate_but_slow
            SpeechModelNote.BuiltIn -> R.string.speech_models_note_built_in
        },
    )

@Composable
fun speechModelCoverage(coverage: SpeechModelCoverage): String =
    when (coverage) {
        is SpeechModelCoverage.Named -> coverage.codes.map { spokenLanguageName(it) }.let { joinedSpeechText(it) }
        SpeechModelCoverage.European -> stringResource(R.string.speech_models_languages_european)
        SpeechModelCoverage.Many -> stringResource(R.string.speech_models_languages_many)
        is SpeechModelCoverage.Count -> pluralStringResource(R.plurals.speech_models_languages_count, coverage.count, coverage.count)
    }

@Composable
fun speechModelProblem(problem: SpeechModelProblem): String =
    stringResource(
        when (problem) {
            SpeechModelProblem.Connection -> R.string.speech_models_download_failed
            SpeechModelProblem.Storage -> R.string.speech_models_failed_storage
            SpeechModelProblem.Damaged -> R.string.speech_models_failed_damaged
            SpeechModelProblem.Missing -> R.string.speech_models_failed_missing
            SpeechModelProblem.Setup -> R.string.speech_models_failed_setup
        },
    )

/** A picker row's subtitle: size, note or coverage, Not tested, On this phone; built-in shows its note. */
@Composable
fun speechModelAbout(
    model: SpeechModel,
    onPhone: Boolean,
): String {
    if (model.builtIn) return speechModelNote(SpeechModelNote.BuiltIn)
    return joinedSpeechText(
        listOfNotNull(
            speechModelSize(model.bytes),
            model.note?.let { speechModelNote(it) } ?: speechModelCoverage(model.coverage),
            stringResource(R.string.speech_models_not_tested).takeIf { model.untested },
            stringResource(R.string.speech_models_on_phone).takeIf { onPhone },
        ),
    )
}

/** The Settings row's subtitle: the chosen model; null hides the row where dictation can't run. */
@Composable
fun speechModelsSummary(state: SpeechModelsState): String? {
    if (!state.loaded || !state.available) return null
    return state.choice
        .model(state.choice.chosen)
        ?.let { speechModelName(it) }
        .orEmpty()
}

/** "2 models · 685 MB". */
@Composable
fun speechModelTotals(
    count: Int,
    bytes: Long,
): String = joinedSpeechText(listOf(pluralStringResource(R.plurals.speech_models_model_count, count, count), speechModelSize(bytes)))
