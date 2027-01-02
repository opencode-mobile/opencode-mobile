package dev.opencode.mobile.ui.components

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.featureflags.SessionComposerStyle
import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.bidiIsolated
import dev.opencode.mobile.platform.CutGuardedTextField
import dev.opencode.mobile.theme.CodeTextStyle
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeTextRegion
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodePageIndicator
import dev.opencode.mobile.ui.components.OpenCodeSelectionContainer
import dev.opencode.mobile.ui.components.layout.alongLayout
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.keyboard.ComposerReturnAction
import dev.opencode.mobile.ui.keyboard.CustomAnswerKeyAction
import dev.opencode.mobile.ui.keyboard.KeyboardNavigationRules
import dev.opencode.mobile.ui.keyboard.KeyboardPromptKind
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutAction
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutHandler
import dev.opencode.mobile.ui.keyboard.PromptRecallDirection
import dev.opencode.mobile.ui.text.currentLocale
import dev.opencode.mobile.ui.text.resolve
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** A line under the composer field; [isError] tints it, e.g. a draft over the server's limit. */
data class OpenCodeSessionComposerNote(
    val text: String,
    val isError: Boolean = false,
)

sealed interface OpenCodeSessionComposerState {
    data class Prompt(
        val text: String,
        val mentionRanges: List<IntRange> = emptyList(),
        val selectionStart: Int? = null,
        val selectionEnd: Int? = null,
        val selectionRevision: Int = 0,
        val attachments: List<OpenCodeAttachmentPresentation> = emptyList(),
        val showPendingRevert: Boolean = false,
        val selectedModelLabel: String,
        /**
         * What is wrong with the selected model ("Usage limit reached"), read after its name.
         * Non-null marks the model badge until another model is picked.
         */
        val selectedModelIssue: String? = null,
        val selectedModeLabel: String,
        val selectedVariantLabel: String,
        val showVariant: Boolean,
        val sendEnabled: Boolean,
        val attachEnabled: Boolean = true,
        val showStop: Boolean,
        val stopEnabled: Boolean,
        val followUpDelivery: FollowUpDelivery? = null,
        val showDictationButton: Boolean = false,
        /** A first speech model downloading, 0..1: the mic carries a ring and reads "Speech model N%". */
        val dictationProgress: Float? = null,
        /**
         * The draft starts with `!` and Send runs it as a shell command. The `!` is highlighted
         * and a selected Shell badge replaces the model and agent chips; tapping it sends
         * [OpenCodeSessionComposerAction.ExitShellMode].
         */
        val shellMode: Boolean = false,
        /**
         * Send asks a `/btw` side question instead of prompting. A selected `/btw` badge replaces
         * the model and agent chips and the field shows its own placeholder; tapping the badge or
         * deleting on an empty field sends [OpenCodeSessionComposerAction.ExitSideQuestionMode].
         */
        val sideQuestionMode: Boolean = false,
        /** An `@` or `/` suggestion list shows above the composer; a hardware Return does not send. */
        val suggestionsOpen: Boolean = false,
        /** This session's sent prompts, oldest first, for ↑ / ↓ recall with a hardware keyboard. */
        val promptHistory: List<String> = emptyList(),
        /** Replaces the default empty-field placeholder, e.g. "Reply, then resume the goal…". */
        val placeholder: String? = null,
        /**
         * Muted hint drawn right after a draft that is only a command waiting for its argument,
         * e.g. `/goal ` → "Describe what “done” looks like…".
         */
        val argumentHint: String? = null,
        /** A line under the field, such as a character count near a limit. */
        val note: OpenCodeSessionComposerNote? = null,
    ) : OpenCodeSessionComposerState

    /** The descendant subagent session asking a permission or question; Open shows that session. */
    data class RequestAttribution(
        val sessionId: String,
        val letter: String,
        /** "general · subagent wants to run: npm test" or "explore · subagent asks". */
        val summary: String,
    )

    /** A file an edit/write permission would change, with its diff size. */
    data class PermissionFile(
        val path: String,
        val additions: Int,
        val deletions: Int,
    )

    data class Permission(
        val requestId: String,
        val sessionId: String,
        val permission: String,
        val patterns: List<String>,
        /** Edit/write targets; shown as `path +N −N` instead of [patterns] when present. */
        val files: List<PermissionFile> = emptyList(),
        /** Patterns "Always" would save; the Always action shows only when non-empty. */
        val alwaysPatterns: List<String> = emptyList(),
        val queuePosition: Int = 1,
        val queueCount: Int = 1,
        val attribution: RequestAttribution? = null,
        val submitting: Boolean = false,
        val actionsEnabled: Boolean = true,
        val errorMessage: String? = null,
        /**
         * The "Deny with a note" draft; non-null shows the note step instead of the Deny / Always /
         * Allow once buttons.
         */
        val note: String? = null,
        /** Other waiting requests of the same session; denying this one rejects them too. */
        val otherPendingInSessionCount: Int = 0,
    ) : OpenCodeSessionComposerState

    data class QuestionOption(
        val label: String,
        val description: String,
    )

    data class Question(
        val requestId: String,
        val sessionId: String,
        val questionIndex: Int,
        val questionCount: Int,
        val header: String,
        val question: String,
        val options: List<QuestionOption>,
        val multiple: Boolean = false,
        /** Multiselect bounds from the form field; null means unbounded. */
        val minSelections: Int? = null,
        val maxSelections: Int? = null,
        val customAllowed: Boolean = true,
        val selectedLabels: List<String> = emptyList(),
        val customText: String = "",
        val customSelected: Boolean = false,
        val backEnabled: Boolean = false,
        val nextEnabled: Boolean = false,
        val submitEnabled: Boolean = false,
        val submitting: Boolean = false,
        val errorMessage: String? = null,
        /** 1-based position of this request among the waiting question requests. */
        val requestPosition: Int = 1,
        val requestCount: Int = 1,
        val attribution: RequestAttribution? = null,
    ) : OpenCodeSessionComposerState

    data class ChildLockout(
        val selectedModelLabel: String,
        val selectedVariantLabel: String,
        val showVariant: Boolean,
    ) : OpenCodeSessionComposerState
}

sealed interface OpenCodeSessionComposerAction {
    data class TextChanged(
        val text: String,
        val selectionStart: Int,
        val selectionEnd: Int = selectionStart,
    ) : OpenCodeSessionComposerAction

    data object SelectModel : OpenCodeSessionComposerAction

    data object SelectMode : OpenCodeSessionComposerAction

    data object SelectVariant : OpenCodeSessionComposerAction

    data object Attach : OpenCodeSessionComposerAction

    data object OpenCommands : OpenCodeSessionComposerAction

    data class RemoveAttachment(
        val id: String,
    ) : OpenCodeSessionComposerAction

    /** Every attachment goes; the composer has already asked for confirmation. */
    data object RemoveAllAttachments : OpenCodeSessionComposerAction

    /** An image or file was pasted into the prompt; only sent while [OpenCodeSessionComposerState.Prompt.attachEnabled]. */
    data class PasteContent(
        val content: OpenCodeComposerPastedContent,
    ) : OpenCodeSessionComposerAction

    data object CancelRevert : OpenCodeSessionComposerAction

    /** Drop the leading `!` so the draft is a prompt again. */
    data object ExitShellMode : OpenCodeSessionComposerAction

    /** Leave `/btw` side-question mode; the draft stays. */
    data object ExitSideQuestionMode : OpenCodeSessionComposerAction

    data object Send : OpenCodeSessionComposerAction

    data object ToggleFollowUp : OpenCodeSessionComposerAction

    data object Stop : OpenCodeSessionComposerAction

    data class AllowPermissionOnce(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class DenyPermission(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class AlwaysAllowPermission(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    /** "Deny with a note…" from the Deny menu: show the note step. */
    data class OpenPermissionNote(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class PermissionNoteChanged(
        val requestId: String,
        val text: String,
    ) : OpenCodeSessionComposerAction

    /** Back from the note step to the permission prompt; nothing is answered. */
    data class CancelPermissionNote(
        val requestId: String,
    ) : OpenCodeSessionComposerAction

    /** Deny the request with the note. */
    data class SendPermissionNote(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    /** Collapse the permission dock without answering it. */
    data class HidePermission(
        val requestId: String,
    ) : OpenCodeSessionComposerAction

    /** Collapse the question panel without answering or dismissing it. */
    data class HideQuestion(
        val requestId: String,
    ) : OpenCodeSessionComposerAction

    /** Page the permission or question panel to another waiting request; [delta] is +1 or -1. */
    data class PageRequest(
        val delta: Int,
    ) : OpenCodeSessionComposerAction

    /** Open the subagent session a request comes from. */
    data class OpenRequestSession(
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class ToggleQuestionOption(
        val requestId: String,
        val sessionId: String,
        val label: String,
    ) : OpenCodeSessionComposerAction

    data class ToggleQuestionCustom(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class QuestionCustomTextChanged(
        val requestId: String,
        val sessionId: String,
        val text: String,
    ) : OpenCodeSessionComposerAction

    data class QuestionBack(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class QuestionNext(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class SubmitQuestion(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data class DismissQuestion(
        val requestId: String,
        val sessionId: String,
    ) : OpenCodeSessionComposerAction

    data object BackToMainSession : OpenCodeSessionComposerAction

    data object BeginDictation : OpenCodeSessionComposerAction

    data object DictationCancelRecording : OpenCodeSessionComposerAction

    data object DictationDone : OpenCodeSessionComposerAction

    data object DictationSend : OpenCodeSessionComposerAction

    data object DictationReviewInstead : OpenCodeSessionComposerAction

    data object DictationDiscard : OpenCodeSessionComposerAction

    data object DictationClearSelection : OpenCodeSessionComposerAction

    data object DictationRecordMore : OpenCodeSessionComposerAction

    data object DictationRerecord : OpenCodeSessionComposerAction

    data object DictationInsert : OpenCodeSessionComposerAction

    data class DictationSelect(
        val recordingId: Long,
    ) : OpenCodeSessionComposerAction

    data object DictationDelete : OpenCodeSessionComposerAction

    data object DictationClear : OpenCodeSessionComposerAction

    /** Closes an unavailable card. */
    data object DictationCancel : OpenCodeSessionComposerAction

    data object DictationOpenSettings : OpenCodeSessionComposerAction

    data object DictationDownload : OpenCodeSessionComposerAction

    data object DictationRetry : OpenCodeSessionComposerAction
}

/**
 * Focus handle for the prompt text input of [OpenCodeSessionComposer]. Hoist it with
 * [rememberOpenCodeSessionComposerFocus] to move the caret into the prompt (for example from a
 * hardware keyboard shortcut) or to observe whether the prompt is focused.
 */
@Stable
class OpenCodeSessionComposerFocus {
    internal val requester = FocusRequester()
    private var attachedPromptInputs by mutableIntStateOf(0)
    private var showsPrompt by mutableStateOf(false)

    /** True while the prompt text input holds focus. */
    var isFocused by mutableStateOf(false)
        private set

    /** True while the composer shows a prompt text input that can take focus. */
    val canRequestFocus: Boolean
        get() = showsPrompt && attachedPromptInputs > 0

    /**
     * Focuses the prompt text input and returns true. A no-op returning false when the composer
     * cannot take input: permission, question, or child-session lockout content, or no composer.
     */
    fun requestFocus(): Boolean {
        if (!canRequestFocus) return false
        requester.requestFocus()
        return true
    }

    internal fun updateShowsPrompt(value: Boolean) {
        showsPrompt = value
    }

    internal fun attachPromptInput() {
        attachedPromptInputs += 1
    }

    internal fun detachPromptInput() {
        attachedPromptInputs = (attachedPromptInputs - 1).coerceAtLeast(0)
        if (attachedPromptInputs == 0) isFocused = false
    }

    internal fun updateFocused(focused: Boolean) {
        isFocused = focused
    }
}

@Composable
fun rememberOpenCodeSessionComposerFocus(): OpenCodeSessionComposerFocus = remember { OpenCodeSessionComposerFocus() }

/** ~5 body lines — enough for a long prompt without swallowing the chat (OPE-127). */
private const val PromptMaxVisibleLines = 5

/** What the dictation card shows in place of prompt entry. */
data class ComposerDictationCardModel(
    val state: ComposerDictationUiState,
    val elapsedSeconds: Long,
)

/** Custom question answer grows from 3 lines up to 5, then scrolls. */
private const val QuestionCustomMinLines = 3
private const val QuestionCustomMaxLines = 5

/** The Session Chat composer, at the Session Chat text size (#1044). */
@Composable
fun OpenCodeSessionComposer(
    state: OpenCodeSessionComposerState,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
    modifier: Modifier = Modifier,
    focus: OpenCodeSessionComposerFocus? = null,
    status: (@Composable () -> Unit)? = null,
    dictation: ComposerDictationCardModel? = null,
    /**
     * Other content in prompt entry's place, such as the dictation setup card on first use. The
     * dictation card wins over it.
     */
    takeover: (@Composable () -> Unit)? = null,
    /** The first Esc armed the interrupt: shows "Esc again to interrupt" above the content. */
    interruptArmed: Boolean = false,
    /** [SessionComposerStyle.Docked] applies the keyboard and navigation bar insets itself. */
    style: SessionComposerStyle = SessionComposerStyle.OutlineFade,
) {
    OpenCodeTextRegion(AppearanceTextRegion.SessionChat) {
        OpenCodeSessionComposerContent(state, onAction, modifier, focus, status, dictation, takeover, interruptArmed, style)
    }
}

@Composable
private fun OpenCodeSessionComposerContent(
    state: OpenCodeSessionComposerState,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
    modifier: Modifier,
    focus: OpenCodeSessionComposerFocus?,
    status: (@Composable () -> Unit)?,
    dictation: ComposerDictationCardModel?,
    takeover: (@Composable () -> Unit)?,
    interruptArmed: Boolean,
    style: SessionComposerStyle,
) {
    val composerFocus = focus ?: rememberOpenCodeSessionComposerFocus()
    val showsPrompt = state is OpenCodeSessionComposerState.Prompt
    SideEffect { composerFocus.updateShowsPrompt(showsPrompt) }
    val requestEdgeColor =
        when (state) {
            is OpenCodeSessionComposerState.Permission ->
                if (state.errorMessage == null) openCodeColor("warning") else openCodeColor("error")
            is OpenCodeSessionComposerState.Question,
            is OpenCodeSessionComposerState.ChildLockout,
            is OpenCodeSessionComposerState.Prompt,
            -> null
        }
    val styleEdgeColor = openCodeComposerEdgeColor()
    val docked = style == SessionComposerStyle.Docked
    val outline =
        when (style) {
            SessionComposerStyle.OutlineFade -> BorderStroke(1.dp, requestEdgeColor ?: styleEdgeColor)
            SessionComposerStyle.Docked -> null
        }
    val announceBlocking =
        state is OpenCodeSessionComposerState.Permission || state is OpenCodeSessionComposerState.Question
    // A new permission or question request must start with nothing focused, so keys meant for
    // the composer, the timeline, the session list or the previous request cannot answer it.
    // Park focus rather than letting Android pick a control (it would fall to the top bar).
    val focusManager = LocalFocusManager.current
    val inputFocusRegistry = LocalOpenCodeInputFocusRegistry.current
    val promptId = state.promptRequestId
    val shownPromptId = remember { arrayOfNulls<String>(1) }
    LaunchedEffect(promptId) {
        val previous = shownPromptId[0]
        shownPromptId[0] = promptId
        val parks =
            KeyboardNavigationRules.parksFocusOnPromptChange(
                previousPromptId = previous,
                currentPromptId = promptId,
                otherFieldFocused = inputFocusRegistry?.focusedTextInput == OpenCodeFocusedTextInput.Field,
                surfaceOpen = inputFocusRegistry?.hasModalSurface == true,
            )
        if (parks) {
            inputFocusRegistry?.parkFocus?.invoke() ?: focusManager.clearFocus(force = true)
        }
    }
    val shellShape =
        if (docked) {
            RoundedCornerShape(
                topStart = OpenCodeComposerDockedCornerRadius,
                topEnd = OpenCodeComposerDockedCornerRadius,
            )
        } else {
            RoundedCornerShape(OpenCodeFloatingChromeCornerRadius)
        }
    val currentOnAction by rememberUpdatedState(onAction)
    val onSwipePage = remember { { delta: Int -> currentOnAction(OpenCodeSessionComposerAction.PageRequest(delta)) } }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (docked) Modifier else Modifier.padding(horizontal = 12.dp).padding(bottom = 4.dp)),
    ) {
        OpenCodeFloatingChrome(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (docked) Modifier.composerDockedSeparation(requestEdgeColor) else Modifier),
            shape = shellShape,
            border = outline,
            shadowElevation = if (docked) 0.dp else 4.dp,
            // Opaque: at 95% the timeline rows behind show through as faint rectangles.
            opaque = true,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        // Docked: the fill runs through the inset while the controls stay above it.
                        .then(
                            if (docked) {
                                Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                            } else {
                                Modifier
                            },
                        ),
            ) {
                if (status != null) {
                    status()
                    HorizontalDivider(color = openCodeColor("border-weak-base"))
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .requestPageSwipe(
                                enabled = state.pagesRequests,
                                layoutDirection = LocalLayoutDirection.current,
                                onPage = onSwipePage,
                            )
                            .then(
                                if (announceBlocking) {
                                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                } else {
                                    Modifier
                                },
                            ),
                ) {
                    if (interruptArmed) {
                        OpenCodeKeyboardHint(
                            text = KeyboardNavigationRules.INTERRUPT_ARMED_HINT,
                            tone = OpenCodeKeyboardHintTone.Warning,
                            modifier = Modifier.padding(bottom = 8.dp).testTag("sessionComposerInterruptHint"),
                        )
                    }
                    AnimatedContent(
                        targetState = state,
                        modifier = Modifier.fillMaxWidth(),
                        // The shell is pinned to the bottom of the screen, so the content is too: both
                        // states stay still while the shell resizes around them and crossfade, which
                        // reads as one surface morphing instead of the old content sliding down.
                        contentAlignment = Alignment.BottomStart,
                        transitionSpec = {
                            (
                                fadeIn(
                                    animationSpec = tween(durationMillis = 180, delayMillis = 60),
                                ) togetherWith
                                    fadeOut(
                                        animationSpec = tween(durationMillis = 120),
                                    )
                            ).using(
                                SizeTransform(clip = true) { _, _ ->
                                    tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                },
                            )
                        },
                        // Each permission or question request gets fresh content, so focus and
                        // keyboard state never carry over to the next queued request.
                        contentKey = { it.promptRequestId ?: it::class },
                        label = "composer-content",
                    ) { state ->
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            when (state) {
                                is OpenCodeSessionComposerState.Prompt ->
                                    if (dictation != null) {
                                        DictationTakeover(
                                            card = dictation,
                                            onAction = onAction,
                                        )
                                    } else if (takeover != null) {
                                        takeover()
                                    } else {
                                        PromptEntryContent(
                                            state = state,
                                            onAction = onAction,
                                            focus = composerFocus,
                                        )
                                    }

                                is OpenCodeSessionComposerState.Permission ->
                                    PermissionApprovalContent(
                                        state = state,
                                        onAction = onAction,
                                    )

                                is OpenCodeSessionComposerState.Question ->
                                    QuestionRequestContent(
                                        state = state,
                                        onAction = onAction,
                                    )

                                is OpenCodeSessionComposerState.ChildLockout ->
                                    ChildLockoutContent(
                                        state = state,
                                        onAction = onAction,
                                    )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The mic; while a first speech model downloads, a ring shows how far and the label says so. */
@Composable
private fun ComposerMicButton(
    progress: Float?,
    onClick: () -> Unit,
) {
    val label =
        if (progress == null) {
            stringResource(R.string.component_composer_dictate)
        } else {
            stringResource(R.string.dictation_speech_model_progress, (progress.coerceIn(0f, 1f) * 100).roundToInt())
        }
    Box(contentAlignment = Alignment.Center) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Mic, label),
            contrast = OpenCodeButtonContrast.Low,
            onClick = onClick,
        )
        if (progress != null) {
            CircularProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.matchParentSize().clearAndSetSemantics {},
                color = openCodeColor("text-strong"),
                trackColor = Color.Transparent,
                strokeWidth = 2.dp,
                gapSize = 0.dp,
            )
        }
    }
}

@Composable
private fun DictationTakeover(
    card: ComposerDictationCardModel,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        focusManager.clearFocus()
        enter.animateTo(1f, animationSpec = tween(durationMillis = 240))
    }
    val currentOnAction by rememberUpdatedState(onAction)
    val actions = remember { composerDictationActions { currentOnAction(it) } }
    OpenCodeDictationCard(
        state = card.state,
        elapsedSeconds = card.elapsedSeconds,
        actions = actions,
        modifier =
            Modifier.graphicsLayer {
                alpha = enter.value
                translationY = with(density) { (12.dp * (1f - enter.value)).toPx() }
            },
    )
}

/** Every card action as a composer action. */
internal fun composerDictationActions(onAction: (OpenCodeSessionComposerAction) -> Unit): OpenCodeDictationCardActions =
    OpenCodeDictationCardActions(
        onCancelRecording = { onAction(OpenCodeSessionComposerAction.DictationCancelRecording) },
        onDone = { onAction(OpenCodeSessionComposerAction.DictationDone) },
        onSend = { onAction(OpenCodeSessionComposerAction.DictationSend) },
        onReviewInstead = { onAction(OpenCodeSessionComposerAction.DictationReviewInstead) },
        onDiscard = { onAction(OpenCodeSessionComposerAction.DictationDiscard) },
        onClearSelection = { onAction(OpenCodeSessionComposerAction.DictationClearSelection) },
        onRecordMore = { onAction(OpenCodeSessionComposerAction.DictationRecordMore) },
        onRerecord = { onAction(OpenCodeSessionComposerAction.DictationRerecord) },
        onInsert = { onAction(OpenCodeSessionComposerAction.DictationInsert) },
        onSelect = { onAction(OpenCodeSessionComposerAction.DictationSelect(it)) },
        onDelete = { onAction(OpenCodeSessionComposerAction.DictationDelete) },
        onClear = { onAction(OpenCodeSessionComposerAction.DictationClear) },
        onCancel = { onAction(OpenCodeSessionComposerAction.DictationCancel) },
        onOpenSettings = { onAction(OpenCodeSessionComposerAction.DictationOpenSettings) },
        onDownload = { onAction(OpenCodeSessionComposerAction.DictationDownload) },
        onRetry = { onAction(OpenCodeSessionComposerAction.DictationRetry) },
    )

@Composable
private fun ColumnScope.PromptEntryContent(
    state: OpenCodeSessionComposerState.Prompt,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
    focus: OpenCodeSessionComposerFocus,
) {
    val focusManager = LocalFocusManager.current
    val reportFocus = rememberOpenCodeTextInputFocusReport(OpenCodeFocusedTextInput.SessionComposer)
    val hardwareKeyboard = rememberOpenCodeHardwareKeyboardConnected()
    val returnSendScope = rememberCoroutineScope()
    val recall = remember { ComposerPromptRecall() }
    var promptTextLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val latestSendEnabled by rememberUpdatedState(state.sendEnabled)
    DisposableEffect(focus) {
        focus.attachPromptInput()
        onDispose { focus.detachPromptInput() }
    }
    val attachmentReview = rememberComposerAttachmentReview()
    val removeAttachment: (String) -> Unit = { onAction(OpenCodeSessionComposerAction.RemoveAttachment(it)) }
    OpenCodeComposerAttachmentReview(
        state = attachmentReview,
        attachments = state.attachments,
        addEnabled = state.attachEnabled,
        onAdd = { onAction(OpenCodeSessionComposerAction.Attach) },
        onRemove = removeAttachment,
        onRemoveAll = { onAction(OpenCodeSessionComposerAction.RemoveAllAttachments) },
    )
    if (state.showPendingRevert || state.attachments.isNotEmpty()) {
        Column(
            // The text field and the action rows measure first; the attachments take what is left.
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.showPendingRevert) {
                PendingRevertChip(onCancel = { onAction(OpenCodeSessionComposerAction.CancelRevert) })
            }
            if (state.attachments.isNotEmpty()) {
                OpenCodeComposerAttachmentTray(
                    attachments = state.attachments,
                    onOpen = attachmentReview::view,
                    onShowAll = attachmentReview::showAll,
                    onRemove = removeAttachment,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }

    val mentionColor = openCodeColor("syntax-type")
    val bodyColor = openCodeColor("text-strong")
    // The shell prefix shares the mention highlight so the mode reads in the text itself.
    val highlightRanges =
        remember(state.mentionRanges, state.shellMode) {
            if (state.shellMode) listOf(0..0) + state.mentionRanges else state.mentionRanges
        }
    val mentionTransformation =
        remember(highlightRanges, mentionColor) {
            MentionVisualTransformation(mentionRanges = highlightRanges, mentionColor = mentionColor)
        }

    // Own TextFieldValue so typing keeps the caret, while programmatic text
    // updates (slash/mention insert, atomic delete, restore, clear) sync selection.
    // Mention chrome is applied via VisualTransformation so it always tracks
    // state.mentionRanges (AnnotatedString on TextFieldValue is dropped by IME updates).
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = state.text, selection = TextRange(state.text.length)))
    }
    var suppressImeEcho by remember { mutableStateOf(false) }
    // The text the keyboard last typed, to rebase keystrokes that land on it after a programmatic change.
    var lastImeText by remember { mutableStateOf(state.text) }
    val attachmentPaste = rememberComposerAttachmentPaste()
    val onPasteContent: (OpenCodeComposerPastedContent) -> Unit = { content ->
        onAction(OpenCodeSessionComposerAction.PasteContent(content))
    }
    LaunchedEffect(state.text, state.selectionRevision) {
        val selectionStart = (state.selectionStart ?: state.text.length).coerceIn(0, state.text.length)
        val selectionEnd = (state.selectionEnd ?: selectionStart).coerceIn(0, state.text.length)
        if (textFieldValue.text != state.text ||
            textFieldValue.selection != TextRange(selectionStart, selectionEnd)
        ) {
            textFieldValue =
                TextFieldValue(
                    text = state.text,
                    selection = TextRange(selectionStart, selectionEnd),
                )
            suppressImeEcho = true
        }
    }

    // Cap growth so chips/send stay above the keyboard; further text scrolls
    // inside the field (OPE-127). Matches iOS OpenCodeMentionTextView (~5 body lines).
    ComposerKeyboardContentInsertion(enabled = state.attachEnabled, onPaste = onPasteContent) {
        // A Cut the clipboard refuses as too long leaves the text in place (#1223).
        CutGuardedTextField(
            value = textFieldValue,
            onValueChange = { newValue ->
                val rebased = rebaseAppendedComposerInput(shown = lastImeText, typed = newValue.text, current = state.text)
                if (rebased != null) {
                    suppressImeEcho = false
                    lastImeText = rebased
                    textFieldValue = TextFieldValue(text = rebased, selection = TextRange(rebased.length))
                    onAction(OpenCodeSessionComposerAction.TextChanged(text = rebased, selectionStart = rebased.length))
                    return@CutGuardedTextField
                }
                if (newValue.text != state.text && textFieldValue.text != state.text) {
                    return@CutGuardedTextField
                }
                if (suppressImeEcho) {
                    suppressImeEcho = false
                    val typedOntoDroppedPrefix =
                        typedOntoDroppedComposerPrefix(shown = lastImeText, typed = newValue.text, current = state.text)
                    if (newValue.text != state.text && !typedOntoDroppedPrefix) return@CutGuardedTextField
                }
                textFieldValue = newValue
                lastImeText = newValue.text
                onAction(
                    OpenCodeSessionComposerAction.TextChanged(
                        text = newValue.text,
                        selectionStart = newValue.selection.start,
                        selectionEnd = newValue.selection.end,
                    ),
                )
            },
        ) { guardedOnValueChange ->
            BasicTextField(
                value = textFieldValue,
                onValueChange = guardedOnValueChange,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = bodyColor),
                onTextLayout = { promptTextLayout = it },
                cursorBrush = SolidColor(bodyColor),
                visualTransformation = mentionTransformation,
                // A shell command must reach the server as typed: no autocorrect or auto-capitalization.
                keyboardOptions =
                    if (state.shellMode) {
                        KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)
                    } else {
                        KeyboardOptions.Default
                    },
                maxLines = PromptMaxVisibleLines,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .focusRequester(focus.requester)
                        .onFocusChanged {
                            focus.updateFocused(it.isFocused)
                            reportFocus(it.isFocused)
                        }.composerAttachmentPasteMenu(
                            attachmentPaste,
                            enabled = state.attachEnabled,
                            pasteLabel = stringResource(android.R.string.paste),
                            onPaste = onPasteContent,
                        )
                        // Before the IME: a soft keyboard that handles hardware keys (Gboard) would otherwise turn
                        // Return into a new line. Return sends, like the Send button; Shift+Return adds a line.
                        .onInterceptKeyBeforeSoftKeyboard { event ->
                            if (focusManager.moveFocusOnHardwareTab(event, hardwareKeyboard)) return@onInterceptKeyBeforeSoftKeyboard true
                            if (recall.handleKey(event, state, textFieldValue, promptTextLayout, hardwareKeyboard, onAction)) {
                                return@onInterceptKeyBeforeSoftKeyboard true
                            }
                            val returnAction =
                                KeyboardNavigationRules.composerReturn(
                                    isReturn = event.key == Key.Enter || event.key == Key.NumPadEnter,
                                    fromHardwareKeyboard =
                                        KeyboardNavigationRules.fromHardwareKeyboard(hardwareKeyboard, event.nativeKeyEvent.flags),
                                    shift = event.isShiftPressed,
                                    ctrl = event.isCtrlPressed,
                                    alt = event.isAltPressed,
                                    meta = event.isMetaPressed,
                                    composing = textFieldValue.composition != null,
                                    sendEnabled =
                                        KeyboardNavigationRules.liveSendEnabled(
                                            stateSendEnabled = state.sendEnabled,
                                            stateText = state.text,
                                            liveText = textFieldValue.text,
                                        ),
                                    suggestionsOpen = state.suggestionsOpen,
                                )
                            when (returnAction) {
                                ComposerReturnAction.Send -> {
                                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                        // Return is read before the IME: hand the field's text to the screen
                                        // first, then send on the next frame once Send reflects it.
                                        val live = textFieldValue
                                        if (live.text != state.text) {
                                            onAction(
                                                OpenCodeSessionComposerAction.TextChanged(
                                                    text = live.text,
                                                    selectionStart = live.selection.start,
                                                    selectionEnd = live.selection.end,
                                                ),
                                            )
                                        }
                                        returnSendScope.launch {
                                            withFrameNanos { }
                                            if (latestSendEnabled) onAction(OpenCodeSessionComposerAction.Send)
                                        }
                                    }
                                    true
                                }
                                ComposerReturnAction.Ignore -> true
                                ComposerReturnAction.PassThrough -> false
                            }
                        }.onPreviewKeyEvent { event ->
                            if (state.attachEnabled && attachmentPaste.handleKey(event, onPasteContent)) return@onPreviewKeyEvent true
                            // Delete on an empty field changes no text; in side-question mode it leaves the mode.
                            val leavesMode =
                                state.sideQuestionMode &&
                                    state.text.isEmpty() &&
                                    event.key == Key.Backspace &&
                                    event.type == KeyEventType.KeyDown
                            if (leavesMode) onAction(OpenCodeSessionComposerAction.ExitSideQuestionMode)
                            leavesMode
                        },
                decorationBox = { innerTextField ->
                    Box {
                        if (state.text.isBlank()) {
                            Text(
                                text =
                                    when {
                                        state.sideQuestionMode -> stringResource(R.string.component_composer_side_question_placeholder)
                                        state.placeholder != null -> state.placeholder
                                        else -> stringResource(R.string.component_composer_placeholder)
                                    },
                                style = MaterialTheme.typography.bodyLarge,
                                color = openCodeColor("text-weak"),
                            )
                        } else if (state.argumentHint != null) {
                            // The draft drawn invisibly, so the hint starts where the typed text ends.
                            Text(
                                text =
                                    buildAnnotatedString {
                                        withStyle(SpanStyle(color = Color.Transparent)) { append(state.text) }
                                        append(state.argumentHint)
                                    },
                                style = MaterialTheme.typography.bodyLarge,
                                color = openCodeColor("text-weak"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
        state.note?.let { note ->
            Text(
                text = note.text,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (note.isError) openCodeColor("error") else openCodeColor("text-weak"),
            )
        }
    }

    PickerChipsRow(state = state, onAction = onAction)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Add, stringResource(R.string.component_composer_add_attachment)),
                enabled = state.attachEnabled,
                contrast = OpenCodeButtonContrast.Low,
                onClick = { onAction(OpenCodeSessionComposerAction.Attach) },
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Slash, stringResource(R.string.component_composer_open_commands)),
                contrast = OpenCodeButtonContrast.Low,
                onClick = { onAction(OpenCodeSessionComposerAction.OpenCommands) },
            )
            if (state.showDictationButton) {
                ComposerMicButton(state.dictationProgress) { onAction(OpenCodeSessionComposerAction.BeginDictation) }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.showStop) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Stop, stringResource(R.string.component_composer_abort)),
                    enabled = state.stopEnabled,
                    contrast = OpenCodeButtonContrast.Low,
                    onClick = { onAction(OpenCodeSessionComposerAction.Stop) },
                )
            }
            OpenCodeButton(
                variant =
                    OpenCodeButtonVariant.IconCircle(
                        imageVector =
                            if (state.followUpDelivery == FollowUpDelivery.Steer && !state.sideQuestionMode) {
                                OpenCodeIcons.ArrowWarmUp
                            } else {
                                OpenCodeIcons.ArrowUpward
                            },
                        contentDescription =
                            sessionComposerSendLabel(
                                followUpDelivery = state.followUpDelivery,
                                hasActiveWork = state.showStop,
                                shellMode = state.shellMode,
                                sideQuestionMode = state.sideQuestionMode,
                            ).resolve(),
                    ),
                enabled = state.sendEnabled,
                // A side question is not a prompt, so its Send does not look like one.
                contrast = if (state.sideQuestionMode) OpenCodeButtonContrast.High else OpenCodeButtonContrast.Accent,
                onLongClick =
                    state.followUpDelivery?.let {
                        { onAction(OpenCodeSessionComposerAction.ToggleFollowUp) }
                    },
                onClick = {
                    // OPE-138: send leaves editing intent; clear focus so the IME dismisses.
                    focusManager.clearFocus()
                    onAction(OpenCodeSessionComposerAction.Send)
                },
            )
        }
    }
}

/**
 * Keystrokes typed onto [shown] after the state replaced it with [current] (the field had not caught
 * up yet). When they only append and the state only dropped a leading part, such as the `/btw `
 * that switches to side-question mode, the appended text lands on [current] instead of being lost.
 * Null when that does not apply.
 */
internal fun rebaseAppendedComposerInput(
    shown: String,
    typed: String,
    current: String,
): String? {
    if (shown == current || typed.length <= shown.length || !typed.startsWith(shown)) return null
    if (!shown.endsWith(current)) return null
    return current + typed.substring(shown.length)
}

/**
 * The first keystroke after the state dropped a leading part of [shown] (the field shows [current]
 * now) is real typing when it appends to [current], not a stale echo of [shown].
 */
internal fun typedOntoDroppedComposerPrefix(
    shown: String,
    typed: String,
    current: String,
): Boolean =
    shown != current &&
        shown.endsWith(current) &&
        typed != shown &&
        typed.length > current.length &&
        typed.startsWith(current)

/** Selection hint under a question; reflects a multiselect's `minItems` / `maxItems`. */
internal fun questionSelectionHint(
    multiple: Boolean,
    minSelections: Int? = null,
    maxSelections: Int? = null,
): UiText {
    if (!multiple || maxSelections == 1) return UiText.resource(R.string.component_composer_select_one)
    val min = minSelections?.takeIf { it > 1 }
    return when {
        min != null && maxSelections != null && maxSelections > min ->
            UiText.resource(R.string.component_composer_select_range, min, maxSelections)
        min != null && maxSelections != null -> UiText.resource(R.string.component_composer_select_exactly, min)
        min != null -> UiText.resource(R.string.component_composer_select_at_least, min)
        maxSelections != null -> UiText.resource(R.string.component_composer_select_up_to, maxSelections)
        else -> UiText.resource(R.string.component_composer_select_all_that_apply)
    }
}

/**
 * Send button label. Steer/Queue only describe what Send does while work is running;
 * an idle session just sends. A shell command always runs now.
 */
internal fun sessionComposerSendLabel(
    followUpDelivery: FollowUpDelivery?,
    hasActiveWork: Boolean,
    shellMode: Boolean = false,
    sideQuestionMode: Boolean = false,
): UiText =
    if (sideQuestionMode) {
        UiText.resource(R.string.component_composer_send_side_question)
    } else {
        sessionComposerPromptSendLabel(followUpDelivery, hasActiveWork, shellMode)
    }

private fun sessionComposerPromptSendLabel(
    followUpDelivery: FollowUpDelivery?,
    hasActiveWork: Boolean,
    shellMode: Boolean,
): UiText =
    when (followUpDelivery.takeIf { hasActiveWork && !shellMode }) {
        FollowUpDelivery.Steer -> UiText.resource(R.string.component_composer_send_steer)
        FollowUpDelivery.Queue -> UiText.resource(R.string.component_composer_send_queue)
        null -> UiText.resource(if (shellMode) R.string.component_composer_run_shell_command else R.string.component_composer_send)
    }

private class MentionVisualTransformation(
    private val mentionRanges: List<IntRange>,
    private val mentionColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (mentionRanges.isEmpty() || text.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val styled =
            buildAnnotatedString {
                append(text)
                mentionRanges.forEach { range ->
                    val start = range.first.coerceIn(0, text.length)
                    val end = (range.last + 1).coerceIn(0, text.length)
                    if (start < end) {
                        addStyle(SpanStyle(color = mentionColor), start, end)
                    }
                }
            }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

@Composable
private fun PendingRevertChip(onCancel: () -> Unit) {
    val chipShape = RoundedCornerShape(OpenCodeRadius.small)
    val revertingTitle = stringResource(R.string.component_composer_reverting_title)
    val revertTag = stringResource(R.string.component_composer_revert_tag).uppercase(currentLocale())
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .border(1.dp, openCodeColor("border-weaker-base"), chipShape)
                .background(openCodeColor("surface-raised-base"), chipShape)
                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                OpenCodeIcons.Undo,
                contentDescription = null,
                tint = openCodeColor("icon-base"),
            )
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .describedAs("$revertingTitle, $revertTag"),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = revertingTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-strong"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = revertTag,
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-base"),
            )
        }
        IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
            Icon(
                OpenCodeIcons.Close,
                contentDescription = stringResource(R.string.component_composer_cancel_revert),
                tint = openCodeColor("icon-strong-base"),
            )
        }
    }
}

/**
 * Horizontal model / mode / variant chips. Enables horizontal scroll only when
 * the measured chip row is wider than the available composer width.
 */
@Composable
private fun PickerChipsRow(
    state: OpenCodeSessionComposerState.Prompt,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val scrollState = rememberScrollState()
    var contentWidthPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        val canScroll = contentWidthPx > maxWidthPx

        LaunchedEffect(canScroll) {
            if (!canScroll && scrollState.value != 0) {
                scrollState.scrollTo(0)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(scrollState, enabled = canScroll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier =
                    Modifier
                        .wrapContentWidth()
                        .onSizeChanged { contentWidthPx = it.width },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.sideQuestionMode) {
                    OpenCodeChoiceBadge(
                        label = SIDE_QUESTION_COMMAND,
                        selected = true,
                        onClick = { onAction(OpenCodeSessionComposerAction.ExitSideQuestionMode) },
                        variant = OpenCodeChoiceBadgeVariant.Glass,
                        modifier = Modifier.describedAs(stringResource(R.string.component_composer_side_question_mode_description)),
                    )
                } else if (state.shellMode) {
                    // Like the TUI, shell mode shows "Shell" in place of the agent and model.
                    OpenCodeChoiceBadge(
                        label = stringResource(R.string.component_composer_shell),
                        selected = true,
                        onClick = { onAction(OpenCodeSessionComposerAction.ExitShellMode) },
                        variant = OpenCodeChoiceBadgeVariant.Glass,
                        modifier = Modifier.describedAs(stringResource(R.string.component_composer_shell_mode_description)),
                    )
                } else {
                    val modelIssue = state.selectedModelIssue
                    OpenCodeChoiceBadge(
                        label = state.selectedModelLabel,
                        selected = false,
                        onClick = { onAction(OpenCodeSessionComposerAction.SelectModel) },
                        variant = OpenCodeChoiceBadgeVariant.Glass,
                        status = if (modelIssue != null) OpenCodeChoiceBadgeStatus.Error else OpenCodeChoiceBadgeStatus.Default,
                        modifier = if (modelIssue != null) Modifier.semantics { stateDescription = modelIssue } else Modifier,
                    )
                    OpenCodeChoiceBadge(
                        label = state.selectedModeLabel,
                        selected = false,
                        onClick = { onAction(OpenCodeSessionComposerAction.SelectMode) },
                        variant = OpenCodeChoiceBadgeVariant.Glass,
                    )
                    if (state.showVariant) {
                        OpenCodeChoiceBadge(
                            label = state.selectedVariantLabel,
                            selected = false,
                            onClick = { onAction(OpenCodeSessionComposerAction.SelectVariant) },
                            variant = OpenCodeChoiceBadgeVariant.Glass,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChildLockoutContent(
    state: OpenCodeSessionComposerState.ChildLockout,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val lockoutLabel =
        if (state.showVariant) {
            stringResource(R.string.component_composer_model_effort, state.selectedModelLabel, state.selectedVariantLabel)
        } else {
            stringResource(R.string.component_composer_model, state.selectedModelLabel)
        }
    val textStrong = openCodeColor("text-strong")
    val ctaFill = textStrong.copy(alpha = 0.14f)
    val ctaShape = RoundedCornerShape(percent = 50)
    val chipShape = RoundedCornerShape(percent = 50)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    contentDescription = lockoutLabel
                },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LockoutChip(label = state.selectedModelLabel, fill = ctaFill, textColor = textStrong, shape = chipShape)
        if (state.showVariant) {
            LockoutChip(label = state.selectedVariantLabel, fill = ctaFill, textColor = textStrong, shape = chipShape)
        }
    }
    Text(
        text = stringResource(R.string.component_composer_child_lockout),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(ctaShape)
                .background(textStrong.copy(alpha = 0.05f))
                .openCodeFocusRing(ctaShape)
                .clickable { onAction(OpenCodeSessionComposerAction.BackToMainSession) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.component_composer_back_to_main_session),
            color = textStrong,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun LockoutChip(
    label: String,
    fill: Color,
    textColor: Color,
    shape: RoundedCornerShape,
) {
    Text(
        text = label,
        color = textColor,
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        modifier =
            Modifier
                .background(fill, shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun ColumnScope.PermissionApprovalContent(
    state: OpenCodeSessionComposerState.Permission,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val note = state.note
    if (note != null) {
        PermissionNoteContent(state = state, note = note, onAction = onAction)
    } else {
        PermissionPromptContent(state = state, onAction = onAction)
    }
}

@Composable
private fun ColumnScope.PermissionPromptContent(
    state: OpenCodeSessionComposerState.Permission,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val actionsEnabled = state.actionsEnabled && !state.submitting
    val showsAlways = state.alwaysPatterns.isNotEmpty()
    // Reading order: Deny, Always (when offered), Allow once.
    val actionTargetsEnabled = listOfNotNull(actionsEnabled, actionsEnabled.takeIf { showsAlways }, actionsEnabled)
    val keyboard = rememberPromptKeyboardFocus(KeyboardPromptKind.Permission, actionTargetsEnabled)
    // Chords answer through the same actions, and the same enabled rules, as the buttons.
    KeyboardShortcutHandler(KeyboardShortcutAction.PromptPrimary, enabled = actionsEnabled, title = UiText.resource(R.string.keyboard_shortcuts_allow_once)) {
        onAction(OpenCodeSessionComposerAction.AllowPermissionOnce(state.requestId, state.sessionId))
    }
    KeyboardShortcutHandler(KeyboardShortcutAction.PromptAlways, enabled = actionsEnabled && showsAlways, title = UiText.resource(R.string.keyboard_shortcuts_always_allow)) {
        onAction(OpenCodeSessionComposerAction.AlwaysAllowPermission(state.requestId, state.sessionId))
    }
    KeyboardShortcutHandler(KeyboardShortcutAction.PromptReject, enabled = actionsEnabled, title = UiText.resource(R.string.keyboard_shortcuts_deny)) {
        onAction(OpenCodeSessionComposerAction.DenyPermission(state.requestId, state.sessionId))
    }
    KeyboardShortcutHandler(
        KeyboardShortcutAction.PromptRejectWithNote,
        enabled = actionsEnabled,
        title = UiText.resource(R.string.keyboard_shortcuts_deny_with_note),
    ) {
        onAction(OpenCodeSessionComposerAction.OpenPermissionNote(state.requestId, state.sessionId))
    }
    val bodyScroll = remember(state.requestId) { ScrollState(0) }
    // The title and the actions stay put; the request between them scrolls when it is long.
    PromptKeyboardColumn(keyboard, modifier = Modifier.weight(1f, fill = false)) {
        state.attribution?.let { RequestAttributionRow(it, onAction) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.component_composer_permission_requested),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            RequestPager(
                position = state.queuePosition,
                count = state.queueCount,
                enabled = !state.submitting,
                kind = RequestPagerKind.Permission,
                onAction = onAction,
            )
            OpenCodeButton(
                variant =
                    OpenCodeButtonVariant.IconCircle(
                        OpenCodeIcons.KeyboardArrowDown,
                        stringResource(R.string.component_composer_hide_permission),
                    ),
                contrast = OpenCodeButtonContrast.Low,
                onClick = { onAction(OpenCodeSessionComposerAction.HidePermission(state.requestId)) },
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = promptBodyMaxHeight())
                    // Nobody should allow a command without seeing that it goes on.
                    .scrollFadingEdges(bodyScroll)
                    .verticalScroll(bodyScroll)
                    .testTag("sessionComposerPermissionBody")
                    .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(state.permission.replace('_', ' '), style = MaterialTheme.typography.bodyMedium)
            OpenCodeSelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.files.isNotEmpty()) {
                        state.files.forEach { file -> PermissionFileLine(file) }
                    } else {
                        state.patterns.forEach { Text(it, style = PermissionCodeStyle) }
                    }
                }
            }
            if (state.alwaysPatterns.isNotEmpty()) {
                Text(
                    // Isolated: a pattern such as "node *" would otherwise reorder in right-to-left text.
                    text =
                        stringResource(
                            R.string.component_composer_always_allows,
                            state.alwaysPatterns.joinToString(", ").bidiIsolated(),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-weak"),
                )
            }
            state.errorMessage?.let {
                Text(it, color = openCodeColor("error"), style = MaterialTheme.typography.bodySmall)
            }
        }
        PromptKeyboardHint(keyboard)
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PermissionDenyButton(
                state = state,
                enabled = actionsEnabled,
                onAction = onAction,
                modifier = Modifier.focusRequester(keyboard.target(0)),
            )
            Spacer(Modifier.weight(1f))
            if (state.submitting) {
                CircularProgressIndicator(modifier = Modifier.padding(horizontal = 8.dp), strokeWidth = 2.dp)
            }
            if (showsAlways) {
                OpenCodeButton(
                    OpenCodeButtonVariant.CompactText(stringResource(R.string.component_composer_always)),
                    onClick = {
                        onAction(OpenCodeSessionComposerAction.AlwaysAllowPermission(state.requestId, state.sessionId))
                    },
                    enabled = actionsEnabled,
                    contrast = OpenCodeButtonContrast.Low,
                    modifier = Modifier.focusRequester(keyboard.target(1)),
                )
            }
            OpenCodeButton(
                OpenCodeButtonVariant.CompactText(stringResource(R.string.component_composer_allow_once)),
                onClick = {
                    onAction(OpenCodeSessionComposerAction.AllowPermissionOnce(state.requestId, state.sessionId))
                },
                enabled = actionsEnabled,
                modifier = Modifier.focusRequester(keyboard.target(if (showsAlways) 2 else 1)),
            )
        }
        RequestPageDots(position = state.queuePosition, count = state.queueCount)
    }
}

/** Split Deny: one tap denies; ▾ or a long-press opens Deny / Deny with a note…. */
@Composable
private fun PermissionDenyButton(
    state: OpenCodeSessionComposerState.Permission,
    enabled: Boolean,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember(state.requestId) { mutableStateOf(false) }
    // A reply in flight or a lost connection closes the menu; it does not reopen by itself.
    LaunchedEffect(enabled) { if (!enabled) menuOpen = false }
    val denyTitle = stringResource(R.string.component_composer_deny)
    val entries =
        listOf(
            OpenCodeOverflowMenuEntry(
                title = denyTitle,
                icon = OpenCodeIcons.Close,
                enabled = enabled,
                testTag = "sessionComposerDenyMenuDeny",
                onClick = { onAction(OpenCodeSessionComposerAction.DenyPermission(state.requestId, state.sessionId)) },
            ),
            OpenCodeOverflowMenuEntry(
                title = stringResource(R.string.component_composer_deny_with_note_menu),
                subtitle = stringResource(R.string.component_composer_deny_with_note_menu_subtitle),
                icon = OpenCodeIcons.Edit,
                enabled = enabled,
                testTag = "sessionComposerDenyMenuWithNote",
                onClick = { onAction(OpenCodeSessionComposerAction.OpenPermissionNote(state.requestId, state.sessionId)) },
            ),
        )
    OpenCodeAnchoredOverflowHost(
        expanded = menuOpen && enabled,
        onDismissRequest = { menuOpen = false },
        entries = entries,
    ) {
        OpenCodeSplitButton(
            title = denyTitle,
            menuContentDescription = stringResource(R.string.component_composer_deny_options),
            onClick = { onAction(OpenCodeSessionComposerAction.DenyPermission(state.requestId, state.sessionId)) },
            onMenu = { menuOpen = true },
            enabled = enabled,
            contrast = OpenCodeButtonContrast.Low,
            modifier = modifier.testTag("sessionComposerDeny"),
        )
    }
}

/**
 * "Deny with a note": the permission's summary, a note field (focused on open), and Cancel /
 * Send. Return sends, Shift+Return adds a line, Esc goes back to the prompt without answering.
 */
@Composable
private fun PermissionNoteContent(
    state: OpenCodeSessionComposerState.Permission,
    note: String,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val sendEnabled = state.actionsEnabled && !state.submitting && note.isNotBlank()
    val currentSendEnabled by rememberUpdatedState(sendEnabled)
    val hardwareKeyboard = rememberOpenCodeHardwareKeyboardConnected()
    val reportNoteFocus = rememberOpenCodeTextInputFocusReport(OpenCodeFocusedTextInput.PermissionNote)
    val leaveField = rememberOpenCodeLeaveTextInput()
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val field = remember { FocusRequester() }
    val send = { onAction(OpenCodeSessionComposerAction.SendPermissionNote(state.requestId, state.sessionId)) }
    val cancel = {
        leaveField()
        onAction(OpenCodeSessionComposerAction.CancelPermissionNote(state.requestId))
    }
    // The note step opens on purpose (menu or Ctrl+Alt+Backspace), so the field takes focus and
    // the soft keyboard comes up. Wait a frame for the Deny menu's popup to hand window focus back.
    LaunchedEffect(state.requestId) {
        withFrameNanos { }
        if (field.tryRequestFocus()) softwareKeyboard?.show()
    }
    KeyboardShortcutHandler(
        KeyboardShortcutAction.PromptPrimary,
        enabled = sendEnabled,
        title = UiText.resource(R.string.keyboard_shortcuts_send_note),
    ) {
        send()
    }
    Column(
        modifier = Modifier.fillMaxWidth().testTag("sessionComposerPermissionNote"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.attribution?.let { RequestAttributionRow(it, onAction) }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.component_composer_deny_with_note_title),
                style = MaterialTheme.typography.titleMedium,
            )
            PermissionNoteSummary(state)
            OpenCodeTextInput(
                value = note,
                onValueChange = { text -> onAction(OpenCodeSessionComposerAction.PermissionNoteChanged(state.requestId, text)) },
                hint = stringResource(R.string.component_composer_deny_note_placeholder),
                enabled = !state.submitting,
                modifier =
                    Modifier
                        .focusRequester(field)
                        .onFocusChanged { reportNoteFocus(it.hasFocus) }
                        .onInterceptKeyBeforeSoftKeyboard { event ->
                            customAnswerKey(
                                event = event,
                                hardwareKeyboard = hardwareKeyboard,
                                onSave = { if (currentSendEnabled) send() },
                                onLeave = cancel,
                            )
                        }.testTag("sessionComposerPermissionNoteField"),
                minLines = QuestionCustomMinLines,
                maxLines = QuestionCustomMaxLines,
            )
            if (state.otherPendingInSessionCount > 0) {
                Text(
                    pluralStringResource(
                        R.plurals.component_composer_deny_note_also_denies,
                        state.otherPendingInSessionCount,
                        state.otherPendingInSessionCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-weak"),
                )
            }
            state.errorMessage?.let {
                Text(it, color = openCodeColor("error"), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OpenCodeButton(
                OpenCodeButtonVariant.CompactText(stringResource(R.string.common_cancel)),
                onClick = cancel,
                enabled = !state.submitting,
                contrast = OpenCodeButtonContrast.Low,
                modifier = Modifier.testTag("sessionComposerPermissionNoteCancel"),
            )
            Spacer(Modifier.weight(1f))
            if (state.submitting) {
                CircularProgressIndicator(modifier = Modifier.padding(horizontal = 8.dp), strokeWidth = 2.dp)
            }
            OpenCodeButton(
                OpenCodeButtonVariant.CompactText(stringResource(R.string.component_composer_send)),
                onClick = send,
                enabled = sendEnabled,
                modifier = Modifier.testTag("sessionComposerPermissionNoteSend"),
            )
        }
    }
}

/** "bash  git push origin main": the permission kind, then its first pattern or file in code type. */
@Composable
private fun PermissionNoteSummary(state: OpenCodeSessionComposerState.Permission) {
    val target = state.files.firstOrNull()?.path ?: state.patterns.firstOrNull()
    val muted = openCodeColor("text-weak")
    Text(
        text =
            buildAnnotatedString {
                append(state.permission.replace('_', ' '))
                if (!target.isNullOrBlank()) {
                    append("  ")
                    withStyle(
                        SpanStyle(
                            fontFamily = PermissionCodeStyle.fontFamily,
                            fontSize = PermissionCodeStyle.fontSize,
                            color = muted,
                        ),
                    ) { append(target) }
                }
            },
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The permission or question request this content answers; null for the prompt input and lockout. */
private val OpenCodeSessionComposerState.promptRequestId: String?
    get() =
        when (this) {
            is OpenCodeSessionComposerState.Permission -> "permission:$requestId"
            is OpenCodeSessionComposerState.Question -> "question:$requestId"
            is OpenCodeSessionComposerState.Prompt,
            is OpenCodeSessionComposerState.ChildLockout,
            -> null
        }

private val OpenCodeSessionComposerState.pagesRequests: Boolean
    get() =
        when (this) {
            is OpenCodeSessionComposerState.Permission -> queueCount > 1
            is OpenCodeSessionComposerState.Question -> requestCount > 1
            is OpenCodeSessionComposerState.Prompt,
            is OpenCodeSessionComposerState.ChildLockout,
            -> false
        }

/**
 * Horizontal swipe on a request panel pages between waiting requests: toward the start for the
 * next one, like turning a page in the reading direction.
 */
private fun Modifier.requestPageSwipe(
    enabled: Boolean,
    layoutDirection: LayoutDirection,
    onPage: (delta: Int) -> Unit,
): Modifier {
    if (!enabled) return this
    return pointerInput(onPage, layoutDirection) {
        var dragX = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragX = 0f },
            onDragEnd = {
                if (abs(dragX) > RequestPageSwipeThresholdPx * density) {
                    onPage(if (layoutDirection.alongLayout(dragX) < 0) 1 else -1)
                }
            },
            onHorizontalDrag = { _, amount -> dragX += amount },
        )
    }
}

private const val RequestPageSwipeThresholdPx = 60f

/** Light amber row naming the subagent that asks, with Open to show its session. */
@Composable
private fun RequestAttributionRow(
    attribution: OpenCodeSessionComposerState.RequestAttribution,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(openCodeColor("warning").copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                .testTag("sessionChatRequestAttribution"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(22.dp)
                    .background(openCodeColor("warning").copy(alpha = 0.28f), CircleShape)
                    // The summary already names the agent; the letter is decoration.
                    .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(
                attribution.letter,
                style = MaterialTheme.typography.labelMedium,
                color = openCodeColor("text-strong"),
            )
        }
        Text(
            attribution.summary,
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-strong"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        OpenCodeButton(
            variant = OpenCodeButtonVariant.CompactText(stringResource(R.string.common_open)),
            contrast = OpenCodeButtonContrast.Low,
            onClick = { onAction(OpenCodeSessionComposerAction.OpenRequestSession(attribution.sessionId)) },
            modifier = Modifier.describedAs(stringResource(R.string.component_composer_open_subagent_session)),
        )
    }
}

/** "‹ 1 of 2 ›" beside the panel title while more than one request waits. */
@Composable
private fun RequestPager(
    position: Int,
    count: Int,
    enabled: Boolean,
    kind: RequestPagerKind,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    if (count <= 1) return
    val previousLabel = stringResource(kind.previous)
    val nextLabel = stringResource(kind.next)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ArrowBack, previousLabel),
            enabled = enabled && position > 1,
            contrast = OpenCodeButtonContrast.Low,
            onClick = { onAction(OpenCodeSessionComposerAction.PageRequest(-1)) },
        )
        Text(stringResource(R.string.component_composer_request_position, position, count), style = MaterialTheme.typography.bodySmall)
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ArrowForward, nextLabel),
            enabled = enabled && position < count,
            contrast = OpenCodeButtonContrast.Low,
            onClick = { onAction(OpenCodeSessionComposerAction.PageRequest(1)) },
        )
    }
}

@Composable
private fun RequestPageDots(
    position: Int,
    count: Int,
) {
    if (count <= 1) return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        OpenCodePageIndicator(pageCount = count, currentPage = (position - 1).coerceIn(0, count - 1))
    }
}

/** Commands and paths read as code (iOS: `OpenCodeTypography.code`). */
private val PermissionCodeStyle = CodeTextStyle.copy(fontSize = 13.sp, lineHeight = 18.sp)

@Composable
private fun PermissionFileLine(file: OpenCodeSessionComposerState.PermissionFile) {
    Text(
        text =
            buildAnnotatedString {
                append(file.path)
                if (file.additions > 0 || file.deletions > 0) {
                    append("  ")
                    append(LEFT_TO_RIGHT_ISOLATE)
                    withStyle(SpanStyle(color = openCodeColor("diff-add"))) { append("+${file.additions}") }
                    append(" ")
                    withStyle(SpanStyle(color = openCodeColor("diff-delete"))) { append("\u2212${file.deletions}") }
                    append(POP_DIRECTIONAL_ISOLATE)
                }
            },
        style = PermissionCodeStyle,
    )
}

@Composable
private fun ColumnScope.QuestionRequestContent(
    state: OpenCodeSessionComposerState.Question,
    onAction: (OpenCodeSessionComposerAction) -> Unit,
) {
    val showBack = state.questionIndex > 0
    val showNext = state.questionIndex < state.questionCount - 1
    val selectionHint =
        questionSelectionHint(
            multiple = state.multiple,
            minSelections = state.minSelections,
            maxSelections = state.maxSelections,
        ).resolve()
    // Every option row shares one enabled state; the first row (or "Type your own answer") leads.
    val keyboard = rememberPromptKeyboardFocus(KeyboardPromptKind.Question, listOf(!state.submitting))
    val customRow = remember { FocusRequester() }
    val customField = remember { FocusRequester() }
    // Picking "Type your own answer" moves into its field, so the keyboard opens and the field
    // scrolls into view above it. Only a pick on this question counts: paging to a question whose
    // answer was already typed leaves the keyboard closed.
    var customAnswerPicked by remember(state.requestId, state.questionIndex) { mutableStateOf(false) }
    val advance = remember { FocusRequester() }
    // Ctrl+Enter: Next or Submit when that button is enabled; Ctrl+Backspace: Dismiss.
    val advanceEnabled = !state.submitting && if (showNext) state.nextEnabled else state.submitEnabled
    KeyboardShortcutHandler(
        KeyboardShortcutAction.PromptPrimary,
        enabled = advanceEnabled,
        title =
            UiText.resource(
                if (showNext) R.string.keyboard_shortcuts_next_question else R.string.keyboard_shortcuts_submit_answers,
            ),
    ) {
        onAction(
            if (showNext) {
                OpenCodeSessionComposerAction.QuestionNext(state.requestId, state.sessionId)
            } else {
                OpenCodeSessionComposerAction.SubmitQuestion(state.requestId, state.sessionId)
            },
        )
    }
    KeyboardShortcutHandler(KeyboardShortcutAction.PromptReject, enabled = !state.submitting, title = UiText.resource(R.string.keyboard_shortcuts_dismiss_question)) {
        onAction(OpenCodeSessionComposerAction.DismissQuestion(state.requestId, state.sessionId))
    }
    val inputFocusRegistry = LocalOpenCodeInputFocusRegistry.current
    val reportCustomAnswerFocus = rememberOpenCodeTextInputFocusReport(OpenCodeFocusedTextInput.QuestionCustomAnswer)
    // Bare 1–9 pick an option once focus is inside the prompt, as tapping it would.
    val pickByDigit =
        Modifier.onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            val native = event.nativeKeyEvent
            val index =
                KeyboardNavigationRules.questionDigitPick(
                    keyCode = native.keyCode,
                    ctrl = native.isCtrlPressed,
                    alt = native.isAltPressed,
                    shift = native.isShiftPressed,
                    meta = native.isMetaPressed,
                    focusInsidePrompt = keyboard.focusInside,
                    textFieldFocused = inputFocusRegistry?.focusedTextInput != null,
                    optionCount = state.options.size,
                ) ?: return@onKeyEvent false
            if (native.repeatCount == 0 && !state.submitting) {
                onAction(
                    OpenCodeSessionComposerAction.ToggleQuestionOption(
                        requestId = state.requestId,
                        sessionId = state.sessionId,
                        label = state.options[index].label,
                    ),
                )
            }
            true
        }
    // The prompt takes what is left after the composer chrome; inside it the body scrolls.
    PromptKeyboardColumn(keyboard, modifier = Modifier.weight(1f, fill = false).then(pickByDigit)) {
        state.attribution?.let { RequestAttributionRow(it, onAction) }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // The action row measures first; the body takes what is left, up to half the window.
                    .weight(1f, fill = false)
                    .heightIn(max = promptBodyMaxHeight())
                    // Each question and request opens at its top, not where the previous one was left.
                    .verticalScroll(remember(state.requestId, state.questionIndex) { ScrollState(0) })
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.header.ifBlank { stringResource(R.string.component_composer_question) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (state.questionCount > 1) {
                    // With a request pager beside it, name this counter so the two read apart.
                    Text(
                        stringResource(
                            if (state.requestCount > 1) {
                                R.string.component_composer_question_step
                            } else {
                                R.string.component_composer_question_position
                            },
                            state.questionIndex + 1,
                            state.questionCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                RequestPager(
                    position = state.requestPosition,
                    count = state.requestCount,
                    enabled = !state.submitting,
                    kind = RequestPagerKind.Question,
                    onAction = onAction,
                )
                OpenCodeButton(
                    variant =
                        OpenCodeButtonVariant.IconCircle(
                            OpenCodeIcons.KeyboardArrowDown,
                            stringResource(R.string.component_composer_hide_question),
                        ),
                    contrast = OpenCodeButtonContrast.Low,
                    onClick = { onAction(OpenCodeSessionComposerAction.HideQuestion(state.requestId)) },
                )
            }
            Text(state.question, style = MaterialTheme.typography.bodyMedium)
            Text(
                selectionHint,
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-base"),
            )
            Column(modifier = Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.options.forEachIndexed { index, option ->
                    val optionSelected = option.label in state.selectedLabels
                    OpenCodeListItem(
                        modifier = if (index == 0) Modifier.focusRequester(keyboard.target(0)) else Modifier,
                        title = option.label,
                        subtitle = option.description.takeIf { it.isNotBlank() },
                        selected = optionSelected,
                        enabled = !state.submitting,
                        style = OpenCodeListItemStyle.Card,
                        startDecorator = questionSelectionDecorator(selected = optionSelected),
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                        onClick = {
                            onAction(
                                OpenCodeSessionComposerAction.ToggleQuestionOption(
                                    requestId = state.requestId,
                                    sessionId = state.sessionId,
                                    label = option.label,
                                ),
                            )
                        },
                    )
                }
                if (state.customAllowed) {
                    OpenCodeListItem(
                        modifier =
                            Modifier
                                .focusRequester(customRow)
                                .then(if (state.options.isEmpty()) Modifier.focusRequester(keyboard.target(0)) else Modifier),
                        title = stringResource(R.string.component_composer_custom_answer_title),
                        subtitle =
                            if (!state.customSelected) {
                                state.customText.takeIf { it.isNotBlank() }
                            } else {
                                null
                            },
                        selected = state.customSelected,
                        enabled = !state.submitting,
                        style = OpenCodeListItemStyle.Card,
                        startDecorator = questionSelectionDecorator(selected = state.customSelected),
                        onClick = {
                            customAnswerPicked = !state.customSelected
                            onAction(
                                OpenCodeSessionComposerAction.ToggleQuestionCustom(
                                    requestId = state.requestId,
                                    sessionId = state.sessionId,
                                ),
                            )
                        },
                    )
                    if (state.customSelected) {
                        LaunchedEffect(customAnswerPicked) {
                            if (customAnswerPicked) {
                                customAnswerPicked = false
                                customField.tryRequestFocus()
                            }
                        }
                        OpenCodeTextInput(
                            value = state.customText,
                            onValueChange = { text ->
                                onAction(
                                    OpenCodeSessionComposerAction.QuestionCustomTextChanged(
                                        requestId = state.requestId,
                                        sessionId = state.sessionId,
                                        text = text,
                                    ),
                                )
                            },
                            hint = stringResource(R.string.component_composer_custom_answer_hint),
                            enabled = !state.submitting,
                            modifier =
                                Modifier
                                    .focusRequester(customField)
                                    .onFocusChanged { reportCustomAnswerFocus(it.hasFocus) }
                                    .onInterceptKeyBeforeSoftKeyboard { event ->
                                        customAnswerKey(
                                            event = event,
                                            hardwareKeyboard = keyboard.hardwareKeyboard,
                                            onSave = { advance.tryRequestFocus() },
                                            onLeave = { customRow.tryRequestFocus() },
                                        )
                                    },
                            minLines = QuestionCustomMinLines,
                            maxLines = QuestionCustomMaxLines,
                        )
                    }
                }
            }
            state.errorMessage?.let {
                Text(it, color = openCodeColor("error"), style = MaterialTheme.typography.bodySmall)
            }
        }
        PromptKeyboardHint(keyboard)
        Row(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.CompactText(stringResource(R.string.component_composer_dismiss)),
                onClick = {
                    onAction(OpenCodeSessionComposerAction.DismissQuestion(state.requestId, state.sessionId))
                },
                enabled = !state.submitting,
                contrast = OpenCodeButtonContrast.Low,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(modifier = Modifier.padding(horizontal = 4.dp), strokeWidth = 2.dp)
                }
                if (showBack) {
                    OpenCodeButton(
                        OpenCodeButtonVariant.CompactText(stringResource(R.string.top_bar_back)),
                        onClick = {
                            onAction(OpenCodeSessionComposerAction.QuestionBack(state.requestId, state.sessionId))
                        },
                        enabled = state.backEnabled && !state.submitting,
                        contrast = OpenCodeButtonContrast.Low,
                    )
                }
                if (showNext) {
                    OpenCodeButton(
                        OpenCodeButtonVariant.CompactText(stringResource(R.string.component_composer_next)),
                        onClick = {
                            onAction(OpenCodeSessionComposerAction.QuestionNext(state.requestId, state.sessionId))
                        },
                        enabled = state.nextEnabled && !state.submitting,
                        modifier = Modifier.focusRequester(advance),
                    )
                } else {
                    OpenCodeButton(
                        OpenCodeButtonVariant.CompactText(stringResource(R.string.component_composer_submit)),
                        onClick = {
                            onAction(OpenCodeSessionComposerAction.SubmitQuestion(state.requestId, state.sessionId))
                        },
                        enabled = state.submitEnabled && !state.submitting,
                        modifier = Modifier.focusRequester(advance),
                    )
                }
            }
        }
        RequestPageDots(position = state.requestPosition, count = state.requestCount)
    }
}

/**
 * A permission's or question's body scrolls inside half of the window above the keyboard, so long
 * commands and option lists keep the action row below it reachable. No minimum: with little room
 * (landscape with the keyboard up) a short scrolling body beats pushing the actions off screen.
 */
@Composable
private fun promptBodyMaxHeight(): Dp {
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val imeHeight = WindowInsets.ime.getBottom(density)
    val visible = with(density) { (windowHeight - imeHeight).coerceAtLeast(0).toDp() }
    return visible * PromptBodyMaxHeightFraction
}

private const val PromptBodyMaxHeightFraction = 0.5f

/** ↑ / ↓ prompt history of one composer (see [KeyboardNavigationRules.promptRecall]). */
private class ComposerPromptRecall {
    private var index: Int? = null
    private var shownText: String? = null

    fun handleKey(
        event: androidx.compose.ui.input.key.KeyEvent,
        state: OpenCodeSessionComposerState.Prompt,
        field: TextFieldValue,
        layout: TextLayoutResult?,
        hardwareKeyboard: Boolean,
        onAction: (OpenCodeSessionComposerAction) -> Unit,
    ): Boolean {
        val direction =
            when (event.key) {
                Key.DirectionUp -> PromptRecallDirection.Older
                Key.DirectionDown -> PromptRecallDirection.Newer
                else -> return false
            }
        val native = event.nativeKeyEvent
        if (native.isCtrlPressed || native.isAltPressed || native.isShiftPressed || native.isMetaPressed) return false
        if (!KeyboardNavigationRules.fromHardwareKeyboard(hardwareKeyboard, native.flags) || field.composition != null) return false
        val step =
            KeyboardNavigationRules.promptRecall(
                history = state.promptHistory,
                browsingIndex = index,
                unedited = shownText == state.text,
                text = state.text,
                hasAttachments = state.attachments.isNotEmpty(),
                caretAtStart = field.selection.collapsed && field.selection.start == 0,
                caretOnFirstLine = field.caretOnFirstLine(layout),
                caretOnLastLine = field.caretOnLastLine(layout),
                direction = direction,
            ) ?: return false
        if (event.type == KeyEventType.KeyDown) {
            index = step.index
            shownText = step.text.takeIf { step.index != null }
            onAction(OpenCodeSessionComposerAction.TextChanged(text = step.text, selectionStart = step.text.length))
        }
        return true
    }
}

/** The caret's line is the first visual line (soft wraps count), or the first line without a layout yet. */
private fun TextFieldValue.caretOnFirstLine(layout: TextLayoutResult?): Boolean {
    val caret = selection.start.coerceIn(0, text.length)
    return if (layout != null && layout.layoutInput.text.length == text.length) {
        layout.getLineForOffset(caret) == 0
    } else {
        '\n' !in text.substring(0, caret)
    }
}

/** The caret's line is the last visual line (soft wraps count), or the last line without a layout yet. */
private fun TextFieldValue.caretOnLastLine(layout: TextLayoutResult?): Boolean {
    val caret = selection.end.coerceIn(0, text.length)
    return if (layout != null && layout.layoutInput.text.length == text.length) {
        layout.getLineForOffset(caret) == layout.lineCount - 1
    } else {
        '\n' !in text.substring(caret)
    }
}

/** Keyboard focus state of one permission or question prompt. */
@Stable
private class PromptKeyboardFocus(
    val kind: KeyboardPromptKind,
    val hardwareKeyboard: Boolean,
) {
    private val targets = mutableListOf<FocusRequester>()

    /**
     * Focus handle of the prompt's control at [index] in reading order; the first Tab or arrow
     * focuses the first enabled one (see [KeyboardNavigationRules.promptInitialTarget]).
     */
    fun target(index: Int): FocusRequester {
        while (targets.size <= index) targets += FocusRequester()
        return targets[index]
    }

    var focusInside by mutableStateOf(false)
}

@Composable
private fun rememberPromptKeyboardFocus(
    kind: KeyboardPromptKind,
    actionsEnabled: List<Boolean>,
): PromptKeyboardFocus {
    val hardwareKeyboard = rememberOpenCodeHardwareKeyboardConnected()
    val focus = remember(kind, hardwareKeyboard) { PromptKeyboardFocus(kind, hardwareKeyboard) }
    val inputModeManager = LocalInputModeManager.current
    val currentActionsEnabled by rememberUpdatedState(actionsEnabled)
    // Nothing is focused when a prompt appears; only the first Tab or arrow moves in, landing on
    // the first enabled control, and not at all when none is enabled.
    OpenCodePromptKeyboardEntryEffect {
        val index = KeyboardNavigationRules.promptInitialTarget(currentActionsEnabled)
        if (index == null) {
            false
        } else {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            focus.target(index).tryRequestFocus()
        }
    }
    return focus
}

/** Groups a prompt's content so focus inside it is known; keeps the composer's 10 dp rhythm. */
@Composable
private fun PromptKeyboardColumn(
    focus: PromptKeyboardFocus,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .onFocusChanged { focus.focusInside = it.hasFocus },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

/** "Press Tab to answer with the keyboard", while a hardware keyboard is connected and focus is outside the prompt. */
@Composable
private fun PromptKeyboardHint(focus: PromptKeyboardFocus) {
    if (!KeyboardNavigationRules.promptHintVisible(focus.hardwareKeyboard, focus.focusInside)) return
    OpenCodeKeyboardHint(
        text = stringResource(R.string.component_keyboard_hint_prompt),
        modifier = Modifier.testTag("sessionComposerPromptKeyboardHint"),
    )
}

/** Return saves a custom answer and moves on to Next / Submit; Esc goes back to its option row. */
private fun customAnswerKey(
    event: androidx.compose.ui.input.key.KeyEvent,
    hardwareKeyboard: Boolean,
    onSave: () -> Unit,
    onLeave: () -> Unit,
): Boolean {
    val action =
        KeyboardNavigationRules.customAnswerKey(
            isReturn = event.key == Key.Enter || event.key == Key.NumPadEnter,
            isEscape = event.key == Key.Escape,
            fromHardwareKeyboard = KeyboardNavigationRules.fromHardwareKeyboard(hardwareKeyboard, event.nativeKeyEvent.flags),
            shift = event.isShiftPressed,
            ctrl = event.isCtrlPressed,
            alt = event.isAltPressed,
            meta = event.isMetaPressed,
        )
    if (action == CustomAnswerKeyAction.PassThrough) return false
    if (event.type == KeyEventType.KeyDown) {
        when (action) {
            CustomAnswerKeyAction.Save -> onSave()
            CustomAnswerKeyAction.Leave -> onLeave()
            CustomAnswerKeyAction.PassThrough -> Unit
        }
    }
    return true
}

private fun FocusRequester.tryRequestFocus(): Boolean = runCatching { requestFocus() }.getOrDefault(false)

@Composable
private fun questionSelectionDecorator(selected: Boolean): StartDecorator =
    StartDecorator.Icon(
        imageVector = if (selected) OpenCodeIcons.RadioButtonChecked else OpenCodeIcons.RadioButtonUnchecked,
        contentDescription = stringResource(if (selected) R.string.common_selected else R.string.component_composer_not_selected),
    )

/** What the request pager steps through; names its Previous and Next buttons. */
private enum class RequestPagerKind(
    @param:StringRes val previous: Int,
    @param:StringRes val next: Int,
) {
    Permission(R.string.component_composer_previous_permission, R.string.component_composer_next_permission),
    Question(R.string.component_composer_previous_question, R.string.component_composer_next_question),
}

/** The side-question command; typed by the user, so never translated. */
private const val SIDE_QUESTION_COMMAND = "/btw"

private fun Modifier.describedAs(description: String): Modifier = semantics { contentDescription = description }

@Preview(showBackground = true)
@Composable
private fun PermissionComposerPreview() {
    PermissionComposerPreviewContent()
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PermissionComposerDarkPreview() {
    PermissionComposerPreviewContent()
}

@Preview(showBackground = true)
@Composable
private fun MentionComposerPreview() {
    MentionComposerPreviewContent()
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MentionComposerDarkPreview() {
    MentionComposerPreviewContent()
}

@Composable
private fun PermissionComposerPreviewContent() {
    OpenCodeTheme {
        OpenCodeSessionComposer(
            state =
                OpenCodeSessionComposerState.Permission(
                    requestId = "permission-preview",
                    sessionId = "session-preview",
                    permission = "bash",
                    patterns = listOf("git status", "git diff --stat"),
                    queueCount = 2,
                ),
            onAction = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PendingRevertComposerPreview() {
    PendingRevertComposerPreviewContent()
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PendingRevertComposerDarkPreview() {
    PendingRevertComposerPreviewContent()
}

@Composable
private fun PendingRevertComposerPreviewContent() {
    OpenCodeTheme {
        OpenCodeSessionComposer(
            state =
                OpenCodeSessionComposerState.Prompt(
                    text = "Add a dark mode toggle to Settings",
                    showPendingRevert = true,
                    selectedModelLabel = "Claude Sonnet 4",
                    selectedModeLabel = "Build",
                    selectedVariantLabel = "Default",
                    showVariant = true,
                    sendEnabled = true,
                    showStop = false,
                    stopEnabled = false,
                ),
            onAction = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ShellModeComposerPreview() {
    ShellModeComposerPreviewContent()
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ShellModeComposerDarkPreview() {
    ShellModeComposerPreviewContent()
}

@Composable
private fun ShellModeComposerPreviewContent() {
    OpenCodeTheme {
        OpenCodeSessionComposer(
            state =
                OpenCodeSessionComposerState.Prompt(
                    text = "!git status",
                    selectedModelLabel = "Claude Sonnet 4",
                    selectedModeLabel = "Build",
                    selectedVariantLabel = "Default",
                    showVariant = true,
                    sendEnabled = true,
                    attachEnabled = false,
                    showStop = false,
                    stopEnabled = false,
                    shellMode = true,
                ),
            onAction = {},
        )
    }
}

@Composable
private fun MentionComposerPreviewContent() {
    OpenCodeTheme {
        OpenCodeSessionComposer(
            state =
                OpenCodeSessionComposerState.Prompt(
                    text = "Ask @explore about this",
                    mentionRanges = listOf(4 until 12),
                    selectedModelLabel = "Claude Sonnet 4",
                    selectedModeLabel = "Build",
                    selectedVariantLabel = "Default",
                    showVariant = true,
                    sendEnabled = true,
                    showStop = false,
                    stopEnabled = false,
                ),
            onAction = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun QuestionComposerPreview() {
    QuestionComposerPreviewContent()
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuestionComposerDarkPreview() {
    QuestionComposerPreviewContent()
}

@Composable
private fun QuestionComposerPreviewContent() {
    OpenCodeTheme {
        OpenCodeSessionComposer(
            state =
                OpenCodeSessionComposerState.Question(
                    requestId = "question-preview",
                    sessionId = "session-preview",
                    questionIndex = 0,
                    questionCount = 2,
                    header = "Approach",
                    question = "How should we implement this change?",
                    options =
                        listOf(
                            OpenCodeSessionComposerState.QuestionOption(
                                label = "Minimal patch",
                                description = "Touch only the failing path",
                            ),
                            OpenCodeSessionComposerState.QuestionOption(
                                label = "Broader refactor",
                                description = "Clean up nearby callers too",
                            ),
                        ),
                    selectedLabels = listOf("Minimal patch"),
                    submitEnabled = false,
                    nextEnabled = true,
                ),
            onAction = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChildLockoutComposerPreview() {
    ChildLockoutComposerPreviewContent()
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ChildLockoutComposerDarkPreview() {
    ChildLockoutComposerPreviewContent()
}

@Composable
private fun ChildLockoutComposerPreviewContent() {
    OpenCodeTheme {
        OpenCodeSessionComposer(
            state =
                OpenCodeSessionComposerState.ChildLockout(
                    selectedModelLabel = "Claude Sonnet 4",
                    selectedVariantLabel = "High",
                    showVariant = true,
                ),
            onAction = {},
        )
    }
}
