package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.domain.command.ComposerShellCommand
import dev.opencode.mobile.domain.featureflags.SessionComposerStyle
import dev.opencode.mobile.ui.components.OpenCodeAttachmentPresentation
import dev.opencode.mobile.ui.components.OpenCodeAttachmentVariant
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeSessionComposer
import dev.opencode.mobile.ui.components.OpenCodeSessionComposerAction
import dev.opencode.mobile.ui.components.OpenCodeSessionComposerNote
import dev.opencode.mobile.ui.components.OpenCodeSessionComposerState
import dev.opencode.mobile.ui.components.rememberOpenCodeSessionComposerFocus

private enum class SessionComposerGalleryScenario(
    val label: String,
) {
    Empty("Empty"),
    Prompt("Prompt"),
    ManyAttachments("Many files"),
    SpeechModel("Mic, model 42%"),
    Mentions("Mentions"),
    Active("Active"),
    Attachments("Attachments"),
    Revert("Revert"),
    Shell("Shell"),
    SideQuestion("/btw"),
    CommandHint("Hint"),
    LimitNote("Limit"),
    ChildLockout("Child"),
    Permission("Permission"),
    PermissionEdit("Edit"),
    Queued("Queued"),
    SubagentPermission("Subagent"),
    Submitting("Submitting"),
    Error("Error"),
    DenyNote("Deny note"),
    Question("Question"),
    QuestionWizard("Wizard"),
    MultiSelect("Multi-select"),
    MultiSelectBounded("Up to 2"),
    Custom("Custom"),
    QuestionSubmitting("Q Submit"),
    QuestionError("Q Error"),
    SubagentQuestion("Q Subagent"),
}

internal const val MENTION_GALLERY_TEXT = "Ask @explore about this"
internal val MentionGalleryRanges = listOf(4 until 12)

private val SampleQuestionOptions =
    listOf(
        OpenCodeSessionComposerState.QuestionOption(
            label = "Minimal patch",
            description = "Touch only the failing path",
        ),
        OpenCodeSessionComposerState.QuestionOption(
            label = "Broader refactor",
            description = "Clean up nearby callers too",
        ),
        OpenCodeSessionComposerState.QuestionOption(
            label = "Investigate first",
            description = "Gather more evidence before changing code",
        ),
    )

@Composable
fun SessionComposerGalleryScreen(modifier: Modifier = Modifier) {
    var scenarioName by rememberSaveable { mutableStateOf(SessionComposerGalleryScenario.Empty.name) }
    var draftText by rememberSaveable { mutableStateOf("Summarize the current changes") }
    var mentionText by rememberSaveable { mutableStateOf(MENTION_GALLERY_TEXT) }
    var mentionsCleared by rememberSaveable { mutableStateOf(false) }
    var shellText by rememberSaveable { mutableStateOf("!git status") }
    var sideQuestionText by rememberSaveable { mutableStateOf("What did we change so far?") }
    var sideQuestionMode by rememberSaveable { mutableStateOf(true) }
    var lastAction by rememberSaveable { mutableStateOf("None") }
    val composerFocus = rememberOpenCodeSessionComposerFocus()
    var selectedLabels by rememberSaveable { mutableStateOf(listOf("Minimal patch")) }
    var customSelected by rememberSaveable { mutableStateOf(false) }
    var customText by rememberSaveable { mutableStateOf("") }
    var questionIndex by rememberSaveable { mutableIntStateOf(0) }
    var permissionNote by rememberSaveable { mutableStateOf<String?>(null) }
    var composerStyleName by rememberSaveable { mutableStateOf(SessionComposerStyle.OutlineFade.name) }
    val composerStyle =
        runCatching { SessionComposerStyle.valueOf(composerStyleName) }
            .getOrDefault(SessionComposerStyle.OutlineFade)
    val scenario =
        runCatching { SessionComposerGalleryScenario.valueOf(scenarioName) }
            .getOrDefault(SessionComposerGalleryScenario.Empty)
    val questionAnswered =
        if (customSelected) {
            customText.isNotBlank()
        } else {
            selectedLabels.isNotEmpty()
        }
    val state =
        when (scenario) {
            SessionComposerGalleryScenario.Empty -> promptState(text = "")
            SessionComposerGalleryScenario.Prompt -> promptState(text = draftText)
            SessionComposerGalleryScenario.SpeechModel ->
                promptState(text = "").copy(showDictationButton = true, dictationProgress = 0.42f)
            SessionComposerGalleryScenario.Mentions ->
                promptState(
                    text = mentionText,
                    mentionRanges = if (mentionsCleared) emptyList() else MentionGalleryRanges,
                )
            SessionComposerGalleryScenario.Active ->
                promptState(
                    text = draftText,
                    showStop = true,
                )
            SessionComposerGalleryScenario.Attachments ->
                promptState(
                    text = "",
                    attachments =
                        listOf(
                            OpenCodeAttachmentPresentation(
                                id = "pdf",
                                filename = "requirements.pdf",
                                variant = OpenCodeAttachmentVariant.Pdf,
                            ),
                            OpenCodeAttachmentPresentation(
                                id = "text",
                                filename = "notes.md",
                                variant = OpenCodeAttachmentVariant.Text,
                            ),
                        ),
                )
            SessionComposerGalleryScenario.ManyAttachments ->
                promptState(
                    text = draftText,
                    attachments =
                        (1..14).map { index ->
                            OpenCodeAttachmentPresentation(
                                id = "file-$index",
                                filename = "screenshot-$index.png",
                                variant = OpenCodeAttachmentVariant.Image,
                            )
                        },
                )
            SessionComposerGalleryScenario.Revert ->
                promptState(
                    text = "Add a dark mode toggle to Settings",
                    showPendingRevert = true,
                )
            SessionComposerGalleryScenario.Shell ->
                promptState(text = shellText, shellMode = ComposerShellCommand.isShellMode(shellText))
            SessionComposerGalleryScenario.SideQuestion ->
                promptState(text = sideQuestionText, showStop = true, sideQuestionMode = sideQuestionMode)
            // A command waiting for its argument, and a placeholder that asks for a reply.
            SessionComposerGalleryScenario.CommandHint ->
                promptState(text = "/goal ").copy(
                    sendEnabled = false,
                    argumentHint = "Describe what “done” looks like…",
                    placeholder = "Reply, then resume the goal…",
                )
            SessionComposerGalleryScenario.LimitNote ->
                promptState(text = "/goal " + "Keep the public API the same. ".repeat(12)).copy(
                    sendEnabled = false,
                    note = OpenCodeSessionComposerNote("4,312 / 4,000 characters · shorten the objective to send", isError = true),
                )
            SessionComposerGalleryScenario.ChildLockout ->
                OpenCodeSessionComposerState.ChildLockout(
                    selectedModelLabel = "Claude Sonnet 4",
                    selectedVariantLabel = "High",
                    showVariant = true,
                )
            SessionComposerGalleryScenario.Permission -> permissionState(note = permissionNote)
            SessionComposerGalleryScenario.PermissionEdit -> permissionState(edit = true, note = permissionNote)
            SessionComposerGalleryScenario.Queued -> permissionState(queueCount = 3, note = permissionNote, otherPendingInSessionCount = 2)
            SessionComposerGalleryScenario.SubagentPermission ->
                permissionState(
                    note = permissionNote,
                    queuePosition = 2,
                    queueCount = 3,
                    attribution =
                        OpenCodeSessionComposerState.RequestAttribution(
                            sessionId = "session-gallery-child",
                            letter = "G",
                            summary = "general · subagent wants to run: npm test",
                        ),
                )
            SessionComposerGalleryScenario.Submitting -> permissionState(submitting = true)
            SessionComposerGalleryScenario.Error ->
                permissionState(note = permissionNote, errorMessage = "The permission response failed. Try again.")
            SessionComposerGalleryScenario.DenyNote ->
                permissionState(
                    queueCount = 2,
                    note = permissionNote,
                    otherPendingInSessionCount = 1,
                )
            SessionComposerGalleryScenario.Question ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    selectedLabels = selectedLabels,
                    customSelected = customSelected,
                    customText = customText,
                    submitEnabled = questionAnswered,
                )
            SessionComposerGalleryScenario.QuestionWizard ->
                questionState(
                    questionIndex = questionIndex,
                    questionCount = 2,
                    header = if (questionIndex == 0) "Approach" else "Tests",
                    question =
                        if (questionIndex == 0) {
                            "How should we implement this change?"
                        } else {
                            "Which tests should we prioritize?"
                        },
                    selectedLabels = selectedLabels,
                    customSelected = customSelected,
                    customText = customText,
                    backEnabled = questionIndex > 0,
                    nextEnabled = questionAnswered && questionIndex < 1,
                    submitEnabled = questionAnswered && questionIndex == 1,
                )
            SessionComposerGalleryScenario.MultiSelect ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    multiple = true,
                    selectedLabels = selectedLabels,
                    customAllowed = false,
                    submitEnabled = selectedLabels.isNotEmpty(),
                )
            SessionComposerGalleryScenario.MultiSelectBounded ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    multiple = true,
                    maxSelections = 2,
                    selectedLabels = selectedLabels.take(2),
                    customAllowed = false,
                    submitEnabled = selectedLabels.isNotEmpty(),
                )
            SessionComposerGalleryScenario.Custom ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    selectedLabels = selectedLabels,
                    customSelected = true,
                    customText = customText.ifBlank { "Ship a focused fix tonight" },
                    submitEnabled = true,
                )
            SessionComposerGalleryScenario.QuestionSubmitting ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    selectedLabels = listOf("Minimal patch"),
                    submitEnabled = true,
                    submitting = true,
                )
            SessionComposerGalleryScenario.QuestionError ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    selectedLabels = listOf("Minimal patch"),
                    submitEnabled = true,
                    errorMessage = "The question response failed. Try again.",
                )
            SessionComposerGalleryScenario.SubagentQuestion ->
                questionState(
                    questionIndex = 0,
                    questionCount = 1,
                    selectedLabels = selectedLabels,
                    submitEnabled = questionAnswered,
                    requestPosition = 1,
                    requestCount = 2,
                    attribution =
                        OpenCodeSessionComposerState.RequestAttribution(
                            sessionId = "session-gallery-child",
                            letter = "E",
                            summary = "explore · subagent asks",
                        ),
                )
        }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("State", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SessionComposerGalleryScenario.entries.forEach { option ->
                    OpenCodeChoiceBadge(
                        label = option.label,
                        selected = option == scenario,
                        onClick = {
                            scenarioName = option.name
                            permissionNote =
                                if (option == SessionComposerGalleryScenario.DenyNote) "Run the tests first, then push." else null
                            when (option) {
                                SessionComposerGalleryScenario.MultiSelect -> {
                                    selectedLabels = listOf("Minimal patch", "Investigate first")
                                    customSelected = false
                                    customText = ""
                                }
                                SessionComposerGalleryScenario.Custom -> {
                                    selectedLabels = emptyList()
                                    customSelected = true
                                    customText = "Ship a focused fix tonight"
                                }
                                SessionComposerGalleryScenario.QuestionWizard -> {
                                    questionIndex = 0
                                    selectedLabels = listOf("Minimal patch")
                                    customSelected = false
                                    customText = ""
                                }
                                SessionComposerGalleryScenario.Question -> {
                                    selectedLabels = listOf("Minimal patch")
                                    customSelected = false
                                    customText = ""
                                }
                                else -> Unit
                            }
                        },
                    )
                }
            }
            Text("Style", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SessionComposerStyle.entries.forEach { option ->
                    OpenCodeChoiceBadge(
                        label = option.name,
                        selected = option == composerStyle,
                        onClick = { composerStyleName = option.name },
                    )
                }
            }
            Text(
                "Last action: $lastAction",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.CompactText("Focus input"),
                    contrast = OpenCodeButtonContrast.Low,
                    enabled = composerFocus.canRequestFocus,
                    onClick = { composerFocus.requestFocus() },
                )
                Text(
                    if (composerFocus.isFocused) "Input focused" else "Input not focused",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        OpenCodeSessionComposer(
            state = state,
            focus = composerFocus,
            onAction = { action ->
                when (action) {
                    is OpenCodeSessionComposerAction.TextChanged ->
                        when (scenario) {
                            SessionComposerGalleryScenario.Mentions -> {
                                mentionText = action.text
                                mentionsCleared = true
                            }
                            SessionComposerGalleryScenario.Shell -> shellText = action.text
                            SessionComposerGalleryScenario.SideQuestion -> sideQuestionText = action.text
                            else -> draftText = action.text
                        }
                    OpenCodeSessionComposerAction.ExitShellMode -> shellText = ComposerShellCommand.exitShellMode(shellText)
                    OpenCodeSessionComposerAction.ExitSideQuestionMode -> sideQuestionMode = false
                    is OpenCodeSessionComposerAction.ToggleQuestionOption -> {
                        selectedLabels =
                            if (scenario == SessionComposerGalleryScenario.MultiSelect) {
                                if (action.label in selectedLabels) {
                                    selectedLabels - action.label
                                } else {
                                    selectedLabels + action.label
                                }
                            } else {
                                listOf(action.label)
                            }
                        customSelected = false
                    }
                    is OpenCodeSessionComposerAction.ToggleQuestionCustom -> {
                        customSelected = !customSelected
                        if (customSelected) {
                            selectedLabels = emptyList()
                        }
                    }
                    is OpenCodeSessionComposerAction.QuestionCustomTextChanged -> customText = action.text
                    is OpenCodeSessionComposerAction.OpenPermissionNote -> permissionNote = ""
                    is OpenCodeSessionComposerAction.PermissionNoteChanged -> permissionNote = action.text
                    is OpenCodeSessionComposerAction.CancelPermissionNote -> permissionNote = null
                    is OpenCodeSessionComposerAction.SendPermissionNote -> permissionNote = null
                    is OpenCodeSessionComposerAction.QuestionBack ->
                        questionIndex = (questionIndex - 1).coerceAtLeast(0)
                    is OpenCodeSessionComposerAction.QuestionNext ->
                        questionIndex = (questionIndex + 1).coerceAtMost(1)
                    else -> Unit
                }
                lastAction = action.label
            },
            style = composerStyle,
            // Docked applies the navigation bar inset inside its fill.
            modifier = if (composerStyle == SessionComposerStyle.Docked) Modifier else Modifier.navigationBarsPadding(),
        )
    }
}

// The sample-state builders below are shared with the debug Component Capture registry.
internal fun promptState(
    text: String,
    mentionRanges: List<IntRange> = emptyList(),
    attachments: List<OpenCodeAttachmentPresentation> = emptyList(),
    showPendingRevert: Boolean = false,
    showStop: Boolean = false,
    shellMode: Boolean = false,
    sideQuestionMode: Boolean = false,
) = OpenCodeSessionComposerState.Prompt(
    text = text,
    mentionRanges = mentionRanges,
    attachments = attachments,
    showPendingRevert = showPendingRevert,
    selectedModelLabel = "Claude Sonnet 4",
    selectedModeLabel = "Build",
    selectedVariantLabel = "Default",
    showVariant = true,
    sendEnabled =
        if (shellMode) ComposerShellCommand.command(text) != null else text.isNotBlank() || attachments.isNotEmpty(),
    attachEnabled = !shellMode && !sideQuestionMode,
    showStop = showStop,
    stopEnabled = showStop,
    shellMode = shellMode,
    sideQuestionMode = sideQuestionMode,
)

internal fun permissionState(
    queuePosition: Int = 1,
    queueCount: Int = 1,
    attribution: OpenCodeSessionComposerState.RequestAttribution? = null,
    submitting: Boolean = false,
    errorMessage: String? = null,
    edit: Boolean = false,
    note: String? = null,
    otherPendingInSessionCount: Int = 0,
) = OpenCodeSessionComposerState.Permission(
    requestId = "permission-gallery",
    sessionId = "session-gallery",
    permission = if (edit) "edit" else "bash",
    patterns = if (edit) listOf("README.md", "notes/todo.md") else listOf("git status --short", "git diff --stat"),
    files =
        if (edit) {
            listOf(
                OpenCodeSessionComposerState.PermissionFile("README.md", additions = 1, deletions = 1),
                OpenCodeSessionComposerState.PermissionFile("notes/todo.md", additions = 4, deletions = 0),
            )
        } else {
            emptyList()
        },
    alwaysPatterns = if (edit) listOf("*") else listOf("git status *", "git diff *"),
    queuePosition = queuePosition,
    queueCount = queueCount,
    attribution = attribution,
    submitting = submitting,
    errorMessage = errorMessage,
    note = note,
    otherPendingInSessionCount = otherPendingInSessionCount,
)

internal fun questionState(
    questionIndex: Int,
    questionCount: Int,
    header: String = "Approach",
    question: String = "How should we implement this change?",
    multiple: Boolean = false,
    maxSelections: Int? = null,
    customAllowed: Boolean = true,
    selectedLabels: List<String> = emptyList(),
    customText: String = "",
    customSelected: Boolean = false,
    backEnabled: Boolean = false,
    nextEnabled: Boolean = false,
    submitEnabled: Boolean = false,
    submitting: Boolean = false,
    errorMessage: String? = null,
    requestPosition: Int = 1,
    requestCount: Int = 1,
    attribution: OpenCodeSessionComposerState.RequestAttribution? = null,
) = OpenCodeSessionComposerState.Question(
    requestId = "question-gallery",
    sessionId = "session-gallery",
    questionIndex = questionIndex,
    questionCount = questionCount,
    header = header,
    question = question,
    options = SampleQuestionOptions,
    multiple = multiple,
    maxSelections = maxSelections,
    customAllowed = customAllowed,
    selectedLabels = selectedLabels,
    customText = customText,
    customSelected = customSelected,
    backEnabled = backEnabled,
    nextEnabled = nextEnabled,
    submitEnabled = submitEnabled,
    submitting = submitting,
    errorMessage = errorMessage,
    requestPosition = requestPosition,
    requestCount = requestCount,
    attribution = attribution,
)

private val OpenCodeSessionComposerAction.label: String
    get() =
        when (this) {
            is OpenCodeSessionComposerAction.TextChanged -> "Text changed"
            OpenCodeSessionComposerAction.SelectModel -> "Select model"
            OpenCodeSessionComposerAction.SelectMode -> "Select mode"
            OpenCodeSessionComposerAction.SelectVariant -> "Select variant"
            OpenCodeSessionComposerAction.Attach -> "Attach"
            OpenCodeSessionComposerAction.OpenCommands -> "Open commands"
            is OpenCodeSessionComposerAction.RemoveAttachment -> "Remove attachment"
            is OpenCodeSessionComposerAction.PasteContent -> "Paste attachment"
            OpenCodeSessionComposerAction.CancelRevert -> "Cancel revert"
            OpenCodeSessionComposerAction.ExitShellMode -> "Exit shell mode"
            OpenCodeSessionComposerAction.ExitSideQuestionMode -> "Exit side question mode"
            OpenCodeSessionComposerAction.Send -> "Send"
            OpenCodeSessionComposerAction.ToggleFollowUp -> "Toggle follow-up"
            OpenCodeSessionComposerAction.Stop -> "Stop"
            is OpenCodeSessionComposerAction.AllowPermissionOnce -> "Allow once"
            is OpenCodeSessionComposerAction.DenyPermission -> "Deny"
            is OpenCodeSessionComposerAction.AlwaysAllowPermission -> "Always"
            is OpenCodeSessionComposerAction.OpenPermissionNote -> "Deny with a note"
            is OpenCodeSessionComposerAction.PermissionNoteChanged -> "Note changed"
            is OpenCodeSessionComposerAction.CancelPermissionNote -> "Cancel note"
            is OpenCodeSessionComposerAction.SendPermissionNote -> "Send note"
            is OpenCodeSessionComposerAction.HidePermission -> "Hide permission"
            is OpenCodeSessionComposerAction.HideQuestion -> "Hide question"
            is OpenCodeSessionComposerAction.PageRequest -> if (delta < 0) "Previous request" else "Next request"
            is OpenCodeSessionComposerAction.OpenRequestSession -> "Open subagent session"
            is OpenCodeSessionComposerAction.ToggleQuestionOption -> "Toggle option"
            is OpenCodeSessionComposerAction.ToggleQuestionCustom -> "Toggle custom"
            is OpenCodeSessionComposerAction.QuestionCustomTextChanged -> "Custom text changed"
            is OpenCodeSessionComposerAction.QuestionBack -> "Back"
            is OpenCodeSessionComposerAction.QuestionNext -> "Next"
            is OpenCodeSessionComposerAction.SubmitQuestion -> "Submit"
            is OpenCodeSessionComposerAction.DismissQuestion -> "Dismiss"
            OpenCodeSessionComposerAction.BackToMainSession -> "Back to main session"
            OpenCodeSessionComposerAction.BeginDictation -> "Dictate"
            OpenCodeSessionComposerAction.DictationCancelRecording -> "Cancel recording"
            OpenCodeSessionComposerAction.DictationDone -> "Done"
            OpenCodeSessionComposerAction.DictationSend -> "Send"
            OpenCodeSessionComposerAction.DictationReviewInstead -> "Review instead"
            OpenCodeSessionComposerAction.DictationDiscard -> "Discard dictation"
            OpenCodeSessionComposerAction.DictationClearSelection -> "Clear selection"
            OpenCodeSessionComposerAction.DictationRecordMore -> "Record more"
            OpenCodeSessionComposerAction.DictationRerecord -> "Re-record"
            OpenCodeSessionComposerAction.DictationInsert -> "Insert"
            is OpenCodeSessionComposerAction.DictationSelect -> "Select recording"
            OpenCodeSessionComposerAction.DictationDelete -> "Delete recording"
            OpenCodeSessionComposerAction.DictationClear -> "Clear"
            OpenCodeSessionComposerAction.DictationCancel -> "Close dictation"
            OpenCodeSessionComposerAction.DictationOpenSettings -> "Open Settings"
            OpenCodeSessionComposerAction.DictationDownload -> "Download"
            OpenCodeSessionComposerAction.DictationRetry -> "Retry"
        }
