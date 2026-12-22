package dev.opencode.mobile.ui.settings.speechmodels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.speech.SpeechModel
import dev.opencode.mobile.domain.speech.SpeechModelNote
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeAction
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeTone
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlin.math.roundToInt

/** What the card's buttons do. */
data class SpeechModelsCardActions(
    val onDownload: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onUseMobileData: () -> Unit = {},
    val onTryIt: () -> Unit = {},
    val onUseBuiltIn: () -> Unit = {},
    val onFindMore: () -> Unit = {},
    /** The no-model card: changes "I speak". The screen opens its language sheet; the composer opens Speech models. */
    val onChangeLanguage: () -> Unit = {},
    /** Docked in the composer: closes the card. */
    val onNotNow: () -> Unit = {},
    /** Docked in the composer: opens Speech models. */
    val onOpenModels: () -> Unit = {},
    /** Docked in the composer: tucks a running or failed download into the pill. */
    val onHide: () -> Unit = {},
)

/**
 * The dictation card: "<Language> dictation", the chosen model's state, and its one action
 * (Download · size, progress with Cancel, Use mobile data, Try Again, or Try it).
 */
@Composable
fun SpeechModelsCardView(
    card: SpeechModelsCard,
    spoken: String,
    actions: SpeechModelsCardActions,
    modifier: Modifier = Modifier,
    /** In the composer's place on first use: adds Not now, Speech models and Hide. */
    docked: Boolean = false,
) {
    val title = spokenLanguageLine(R.string.speech_models_dictation_in, spoken)
    val setupTitle = stringResource(R.string.dictation_setup_title)
    OpenCodeListItem(
        title = title,
        subtitle = cardSubtitle(card, spoken),
        style = OpenCodeListItemStyle.Card,
        startDecorator = StartDecorator.Icon(OpenCodeIcons.Mic, null),
        modifier =
            modifier
                .testTag(if (docked) "dictationSetupCard" else "speechModelsCard")
                .then(if (docked) Modifier.semantics { paneTitle = setupTitle } else Modifier),
        footer = { CardFooter(card, actions, docked) },
    )
}

@Composable
private fun cardSubtitle(
    card: SpeechModelsCard,
    spoken: String,
): String =
    when (card) {
        is SpeechModelsCard.Gap -> spokenLanguageLine(R.string.speech_models_no_model, spoken, SPEECH_MODELS_DEVICE_NAME)
        is SpeechModelsCard.Ready ->
            if (card.model.builtIn) {
                joinedSpeechText(listOf(speechModelName(card.model), speechModelNote(SpeechModelNote.BuiltIn)))
            } else {
                joinedSpeechText(listOf(card.model.name, speechModelSize(card.model.bytes), stringResource(R.string.speech_models_ready)))
            }
        is SpeechModelsCard.Offer ->
            card.inUse?.let { stringResource(R.string.speech_models_using_until_ready, card.model.name, speechModelName(it)) }
                ?: joinedSpeechText(listOf(card.model.name, stringResource(R.string.speech_models_works_offline)))
        is SpeechModelsCard.Downloading -> progressSubtitle(card.model, card.inUse)
        is SpeechModelsCard.WaitingForWifi -> progressSubtitle(card.model, card.inUse)
        is SpeechModelsCard.Failed -> progressSubtitle(card.model, card.inUse)
    }

@Composable
private fun progressSubtitle(
    model: SpeechModel,
    inUse: SpeechModel?,
): String =
    inUse?.let { stringResource(R.string.speech_models_using_until_ready, model.name, speechModelName(it)) }
        ?: joinedSpeechText(listOf(model.name, speechModelSize(model.bytes)))

@Composable
private fun CardFooter(
    card: SpeechModelsCard,
    actions: SpeechModelsCardActions,
    docked: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (card) {
            is SpeechModelsCard.Gap -> {
                if (card.builtInAvailable) {
                    WideButton(stringResource(R.string.speech_models_use_built_in), actions.onUseBuiltIn)
                }
                WideButton(
                    stringResource(R.string.speech_models_find_more),
                    actions.onFindMore,
                    contrast = if (card.builtInAvailable) OpenCodeButtonContrast.Low else OpenCodeButtonContrast.High,
                )
                if (docked) {
                    ButtonPair(
                        stringResource(R.string.dictation_not_now) to actions.onNotNow,
                        stringResource(R.string.speech_models_change_language) to actions.onChangeLanguage,
                    )
                } else {
                    WideButton(
                        stringResource(R.string.speech_models_change_language),
                        actions.onChangeLanguage,
                        contrast = OpenCodeButtonContrast.Low,
                        modifier = Modifier.testTag("speechModelsChangeLanguage"),
                    )
                }
            }
            is SpeechModelsCard.Offer -> {
                if (docked) {
                    Text(
                        text = stringResource(R.string.dictation_setup_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = openCodeColor("text-weak"),
                    )
                }
                WideButton(
                    stringResource(R.string.speech_models_download_size, speechModelSize(card.model.bytes)),
                    actions.onDownload,
                    modifier = Modifier.testTag("speechModelsDownload"),
                )
                if (docked) {
                    ButtonPair(
                        stringResource(R.string.dictation_not_now) to actions.onNotNow,
                        stringResource(R.string.speech_models_title) to actions.onOpenModels,
                    )
                }
            }
            is SpeechModelsCard.Downloading -> {
                SpeechModelProgress(card.model, card.fraction)
                CancelOrHide(actions, docked)
            }
            is SpeechModelsCard.WaitingForWifi -> {
                SpeechModelProgress(card.model, card.fraction, caption = stringResource(R.string.speech_models_waiting_for_wifi))
                WideButton(stringResource(R.string.speech_models_use_mobile_data), actions.onUseMobileData)
                CancelOrHide(actions, docked)
            }
            is SpeechModelsCard.Failed -> {
                OpenCodeInlineNotice(
                    message = speechModelProblem(card.problem),
                    tone = OpenCodeInlineNoticeTone.Error,
                    variant = OpenCodeInlineNoticeVariant.Banner,
                    action = OpenCodeInlineNoticeAction(stringResource(R.string.dictation_action_try_again), actions.onDownload),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (docked) WideButton(stringResource(R.string.dictation_hide), actions.onHide, contrast = OpenCodeButtonContrast.Low)
            }
            is SpeechModelsCard.Ready ->
                WideButton(
                    stringResource(R.string.speech_models_try_it),
                    actions.onTryIt,
                    contrast = OpenCodeButtonContrast.Low,
                    modifier = Modifier.testTag("speechModelsTryIt"),
                )
        }
    }
}

/** Cancel, and in the composer Hide beside it. */
@Composable
private fun CancelOrHide(
    actions: SpeechModelsCardActions,
    docked: Boolean,
) {
    if (docked) {
        ButtonPair(
            stringResource(R.string.common_cancel) to actions.onCancel,
            stringResource(R.string.dictation_hide) to actions.onHide,
        )
    } else {
        WideButton(stringResource(R.string.common_cancel), actions.onCancel, contrast = OpenCodeButtonContrast.Low)
    }
}

/** Two quiet buttons side by side. */
@Composable
private fun ButtonPair(
    start: Pair<String, () -> Unit>,
    end: Pair<String, () -> Unit>,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(start, end).forEach { (title, onClick) ->
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(title),
                onClick = onClick,
                contrast = OpenCodeButtonContrast.Low,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WideButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contrast: OpenCodeButtonContrast = OpenCodeButtonContrast.High,
) {
    OpenCodeButton(
        variant = OpenCodeButtonVariant.FullWidthText(title),
        onClick = onClick,
        contrast = contrast,
        modifier = modifier.fillMaxWidth(),
    )
}

/** The download's bar and percent, monochrome like the dictation card's. */
@Composable
internal fun SpeechModelProgress(
    model: SpeechModel,
    fraction: Float,
    modifier: Modifier = Modifier,
    caption: String? = null,
) {
    val percent = (fraction.coerceIn(0f, 1f) * 100).roundToInt()
    val label = stringResource(R.string.speech_models_downloading_named, model.name)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
                    },
            color = openCodeColor("text-strong"),
            trackColor = openCodeColor("border-weak-base"),
            drawStopIndicator = {},
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = caption.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-weak"),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-weak"),
                modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics {},
            )
        }
    }
}
