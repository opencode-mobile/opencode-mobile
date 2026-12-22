package dev.opencode.mobile.ui.sessionchat.view

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.ProductPresentedScreenViewEffect
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.agent.SelectableAgent
import dev.opencode.mobile.domain.model.ManageModelsShortList
import dev.opencode.mobile.domain.model.ModelBadges
import dev.opencode.mobile.domain.model.ModelPickerContent
import dev.opencode.mobile.domain.model.ModelPreferences
import dev.opencode.mobile.domain.model.ModelSelection
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.model.ModelSelectionProvider
import dev.opencode.mobile.domain.model.ModelVisibilitySource
import dev.opencode.mobile.domain.model.ProviderVisibilityAction
import dev.opencode.mobile.domain.model.ProviderVisibilitySummary
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.BottomSheetEntryDecorator
import dev.opencode.mobile.ui.components.OpenCodeAnchoredOverflowHost
import dev.opencode.mobile.ui.components.OpenCodeAnchoredOverflowPlacement
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntryAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntryActionTone
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntrySelection
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderTextAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetKeyboard
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeLayout
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemTextFlow
import dev.opencode.mobile.ui.components.OpenCodeOverflowMenuEntry
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSectionHeaderInset
import dev.opencode.mobile.ui.components.OpenCodeSectionHeaderTrailing
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControl
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControlOption
import dev.opencode.mobile.ui.components.OpenCodeSwipeToReveal
import dev.opencode.mobile.ui.components.OpenCodeSwipeToRevealContainer
import dev.opencode.mobile.ui.components.OpenCodeTextInput
import dev.opencode.mobile.ui.components.OpenCodeTextInputKind
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset
import dev.opencode.mobile.ui.components.openCodeBottomSheetScrollTarget
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.sessionchat.SessionChatVariantText
import dev.opencode.mobile.ui.sessionchat.SessionChatViewModel
import dev.opencode.mobile.ui.text.resolve
import kotlinx.coroutines.launch

internal enum class ComposerPickerKind(
    @StringRes val sheetTitle: Int,
) {
    Model(R.string.session_chat_sheet_picker_model),
    Mode(R.string.session_chat_sheet_picker_agent_mode),

    /** Model options: reasoning effort, and a Fast switch for models with a fast speed. */
    Variant(R.string.session_chat_sheet_picker_model_options),
    ;

    val productScreenId: String
        get() =
            when (this) {
                Model -> ProductAnalytics.Screen.SESSION_MODEL_PICKER
                Mode -> ProductAnalytics.Screen.SESSION_MODE_PICKER
                Variant -> ProductAnalytics.Screen.SESSION_VARIANT_PICKER
            }

    val productDismissActionId: String
        get() =
            when (this) {
                Model -> ProductAnalytics.Action.MODEL_PICKER_DISMISS
                Mode -> ProductAnalytics.Action.MODE_PICKER_DISMISS
                Variant -> ProductAnalytics.Action.VARIANT_PICKER_DISMISS
            }
}

/** The model sheet's two top-level segments (#1278). */
internal enum class ModelPickerTab {
    Favorites,
    Providers,
}

/** Where the model sheet is: its segment, a provider drilled into, or Manage models. */
internal data class ModelPickerLocation(
    val tab: ModelPickerTab = ModelPickerTab.Providers,
    val providerId: String? = null,
    val managing: Boolean = false,
    /** Favorites' edit mode: Remove on each favorite, Add on a current model that is not one. */
    val editingFavorites: Boolean = false,
) {
    /** On the Favorites segment itself, not drilled in or managing. */
    val onFavorites: Boolean
        get() = tab == ModelPickerTab.Favorites && providerId == null && !managing

    companion object {
        /** Favorites when a starred model is visible; otherwise the Providers list, not drilled in. */
        fun opening(content: ModelPickerContent): ModelPickerLocation =
            ModelPickerLocation(tab = if (content.opensOnFavorites) ModelPickerTab.Favorites else ModelPickerTab.Providers)
    }
}

internal object ModelPickerTags {
    const val TABS = "modelPickerTabs"
    const val MANAGE = "modelPickerManage"
    const val EDIT_FAVORITES = "modelPickerEditFavorites"
    const val FAST_SWITCH = "modelOptionsFast"
    const val DONE = "modelOptionsDone"

    /** The More button in a provider's header in Manage models. */
    fun providerMenu(providerId: String): String = "manageModelsMenu:$providerId"

    /** The row under a provider's models that opens its full list or goes back to the short one. */
    fun providerFooter(providerId: String): String = "manageModelsFooter:$providerId"

    /** One bulk action in that provider's menu. */
    fun providerAction(
        providerId: String,
        action: ProviderVisibilityAction,
    ): String = "manageModels:${action.logValue}:$providerId"
}

@Composable
internal fun SessionChatPickerSheet(
    activePicker: ComposerPickerKind?,
    modelLocation: ModelPickerLocation,
    modelFilterText: String,
    modelOptions: List<ModelSelectionOption>,
    modelPreferences: ModelPreferences,
    selectedModel: ModelSelection?,
    selectedMode: String,
    selectableAgents: List<SelectableAgent>,
    selectedVariant: String?,
    variantOptions: List<String>,
    onDismiss: () -> Unit,
    onModelLocationChange: (ModelPickerLocation) -> Unit,
    onModelFilterTextChange: (String) -> Unit,
    onSelectModel: (ModelSelectionOption) -> Unit,
    onToggleFavorite: (ModelSelectionOption) -> Unit,
    onSetModelVisible: (ModelSelectionOption, Boolean) -> Unit,
    onSetProviderVisibility: (String, ProviderVisibilityAction) -> Unit,
    onSelectMode: (String) -> Unit,
    onApplyModelOptions: (variant: String, fast: Boolean) -> Unit,
) {
    val content =
        remember(modelOptions, modelPreferences, selectedModel?.option) {
            ModelPickerContent.build(modelOptions, modelPreferences, selectedModel?.option)
        }
    val isModel = activePicker == ComposerPickerKind.Model
    val activeProvider =
        modelLocation.providerId
            ?.takeIf { isModel && !modelLocation.managing }
            ?.let { id -> content.providers.firstOrNull { it.id == id } }
    // Provider labels come from the server and stay verbatim.
    val sheetTitle =
        when {
            isModel && modelLocation.managing -> stringResource(R.string.session_chat_model_picker_manage)
            isModel -> activeProvider?.label ?: stringResource(ComposerPickerKind.Model.sheetTitle)
            else -> activePicker?.let { stringResource(it.sheetTitle) }.orEmpty()
        }
    val showsModelFilter =
        isModel &&
            (
                modelLocation.managing ||
                    (activeProvider != null && activeProvider.models.size > SessionChatViewModel.ModelFilterThreshold)
            )
    val showsTabs = isModel && !modelLocation.managing && activeProvider == null
    val headerLeadingAction =
        when {
            isModel && modelLocation.managing ->
                OpenCodeBottomSheetHeaderAction(
                    imageVector = OpenCodeIcons.ArrowBack,
                    contentDescription = stringResource(R.string.session_chat_sheet_picker_back_to_providers),
                    onClick = {
                        onModelLocationChange(modelLocation.copy(managing = false, providerId = null))
                        onModelFilterTextChange("")
                    },
                )
            isModel && activeProvider != null ->
                OpenCodeBottomSheetHeaderAction(
                    imageVector = OpenCodeIcons.ArrowBack,
                    contentDescription = stringResource(R.string.session_chat_sheet_picker_back_to_providers),
                    onClick = {
                        ProductAnalytics.logUserAction(
                            screenId = ProductAnalytics.Screen.SESSION_MODEL_PICKER,
                            actionId = ProductAnalytics.Action.MODEL_PICKER_BACK_TO_PROVIDERS,
                        )
                        onModelLocationChange(modelLocation.copy(tab = ModelPickerTab.Providers, providerId = null))
                        onModelFilterTextChange("")
                    },
                )
            else -> null
        }
    // Center the selected model when its provider list opens, unless the filter hides it.
    val modelPickerScrollTarget =
        selectedModel?.option?.takeIf { selected ->
            isModel && activeProvider?.models?.any { it == selected && it.matchesFilter(modelFilterText) } == true
        }
    // Filtering fires per keystroke and the query is user text: report engagement
    // once per provider list, never the query itself.
    var filterEditReported by remember(activePicker, modelLocation) { mutableStateOf(false) }

    // Favorites can be edited while there is something to edit: a favorite, or a current model to add.
    val favoritesEditable = content.favorites.isNotEmpty() || content.current != null
    val editingFavorites = isModel && modelLocation.onFavorites && modelLocation.editingFavorites && favoritesEditable
    // Removing the last favorite with nothing left to add ends edit mode.
    LaunchedEffect(favoritesEditable, modelLocation) {
        if (modelLocation.editingFavorites && !favoritesEditable) onModelLocationChange(modelLocation.copy(editingFavorites = false))
    }
    // At most one favorite shows its swiped-open Remove; any change of place or mode closes it.
    var revealedFavorite by remember(activePicker, modelLocation) { mutableStateOf<String?>(null) }
    val headerTrailingAction =
        if (isModel && modelLocation.onFavorites && favoritesEditable) {
            OpenCodeBottomSheetHeaderTextAction(
                title = stringResource(if (editingFavorites) R.string.common_done else R.string.common_edit),
                onClick = { onModelLocationChange(modelLocation.copy(editingFavorites = !editingFavorites)) },
                testTag = ModelPickerTags.EDIT_FAVORITES,
            )
        } else {
            null
        }

    // Model options are applied together on Done; the sheet starts from the session's choice.
    var stagedVariant by remember { mutableStateOf(ModelSelection.DefaultVariantLabel) }
    var stagedFast by remember { mutableStateOf(false) }
    LaunchedEffect(activePicker) {
        if (activePicker == ComposerPickerKind.Variant) {
            stagedVariant = selectedVariant ?: ModelSelection.DefaultVariantLabel
            stagedFast = selectedModel?.speed?.faster == true
        }
    }

    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.SESSION_MODEL_PICKER,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = activePicker == ComposerPickerKind.Model,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.SESSION_MODE_PICKER,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = activePicker == ComposerPickerKind.Mode,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.SESSION_VARIANT_PICKER,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = activePicker == ComposerPickerKind.Variant,
    )

    OpenCodeBottomSheet(
        visible = activePicker != null,
        title = sheetTitle,
        onDismissRequest = {
            activePicker?.let { picker ->
                ProductAnalytics.logUserAction(
                    screenId = picker.productScreenId,
                    actionId = picker.productDismissActionId,
                )
            }
            onDismiss()
        },
        headerLeadingAction = headerLeadingAction,
        headerTrailingAction = headerTrailingAction,
        scrollTargetKey = modelPickerScrollTarget ?: modelLocation.takeIf { isModel },
        // The model filter is a long list typed into: fixed height with the keyboard kept.
        height =
            when {
                // Effort levels, the Fast switch and Done all show at once: Fast must not hide
                // below the fold on a short phone.
                activePicker == ComposerPickerKind.Variant -> OpenCodeBottomSheetHeight.FitAllContent
                // Favorites, Providers and Manage models grow up to the window's tallest sheet, so
                // whole rows (and Manage's filter and provider actions) show on a short phone at
                // once; a large catalog scrolls inside, and the Keep keyboard shrinks it to fit.
                isModel && (modelLocation.managing || activeProvider == null) -> OpenCodeBottomSheetHeight.FitAllContent
                showsModelFilter || (isModel && modelOptions.size > SessionChatViewModel.ModelFilterThreshold) ->
                    OpenCodeBottomSheetHeight.Half
                else -> OpenCodeBottomSheetHeight.FitContent
            },
        keyboard = if (showsModelFilter) OpenCodeBottomSheetKeyboard.Keep else OpenCodeBottomSheetKeyboard.Dismiss,
        pinnedTop = {
            if (showsTabs) {
                OpenCodeSegmentedControl(
                    options =
                        listOf(
                            OpenCodeSegmentedControlOption(
                                id = ModelPickerTab.Favorites,
                                title = stringResource(R.string.session_chat_model_picker_tab_favorites),
                            ),
                            OpenCodeSegmentedControlOption(
                                id = ModelPickerTab.Providers,
                                title = stringResource(R.string.session_chat_model_picker_tab_providers),
                            ),
                        ),
                    selection = modelLocation.tab,
                    onSelect = { onModelLocationChange(ModelPickerLocation(tab = it)) },
                    // Free-form pinned content takes the sheet's content inset (narrow phones put
                    // the track against the card edge otherwise).
                    modifier =
                        Modifier
                            .openCodeBottomSheetContentInset()
                            .padding(bottom = 8.dp)
                            .testTag(ModelPickerTags.TABS),
                )
            }
            if (showsModelFilter) {
                ModelPickerFilterField(
                    // Manage models looks across providers; a provider's list filters its own rows.
                    searchesProviders = modelLocation.managing,
                    value = modelFilterText,
                    onValueChange = { text ->
                        if (!filterEditReported) {
                            filterEditReported = true
                            ProductAnalytics.logUserAction(
                                screenId = ProductAnalytics.Screen.SESSION_MODEL_PICKER,
                                actionId = ProductAnalytics.Action.MODEL_PICKER_FILTER,
                            )
                        }
                        onModelFilterTextChange(text)
                    },
                )
            }
        },
        pinnedBottom =
            if (activePicker == ComposerPickerKind.Variant) {
                {
                    OpenCodeButton(
                        variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.common_done)),
                        onClick = { onApplyModelOptions(stagedVariant, stagedFast) },
                        modifier = Modifier.testTag(ModelPickerTags.DONE),
                    )
                }
            } else {
                null
            },
    ) {
        when (activePicker) {
            ComposerPickerKind.Model ->
                when {
                    modelLocation.managing ->
                        ManageModelsContent(
                            providers = content.allProviders,
                            preferences = modelPreferences,
                            filterText = modelFilterText,
                            onSetModelVisible = onSetModelVisible,
                            onSetProviderVisibility = onSetProviderVisibility,
                        )
                    activeProvider != null ->
                        ProviderModelsContent(
                            provider = activeProvider,
                            preferences = modelPreferences,
                            selectedModel = selectedModel?.option,
                            filterText = modelFilterText,
                            onSelectModel = onSelectModel,
                            onToggleFavorite = onToggleFavorite,
                        )
                    modelLocation.tab == ModelPickerTab.Favorites ->
                        FavoritesContent(
                            content = content,
                            selectedModel = selectedModel?.option,
                            editing = editingFavorites,
                            revealedFavorite = revealedFavorite,
                            onRevealedFavoriteChange = { revealedFavorite = it },
                            onSelectModel = onSelectModel,
                            onToggleFavorite = onToggleFavorite,
                            onManage = {
                                onModelLocationChange(modelLocation.copy(managing = true, editingFavorites = false))
                                onModelFilterTextChange("")
                            },
                        )
                    else ->
                        ProvidersContent(
                            providers = content.providers,
                            selectedModel = selectedModel?.option,
                            onSelectProvider = { provider ->
                                ProductAnalytics.logUserAction(
                                    screenId = ProductAnalytics.Screen.SESSION_MODEL_PICKER,
                                    actionId = ProductAnalytics.Action.MODEL_PICKER_SELECT_PROVIDER,
                                )
                                onModelLocationChange(modelLocation.copy(tab = ModelPickerTab.Providers, providerId = provider.id))
                                onModelFilterTextChange("")
                            },
                            onManage = {
                                onModelLocationChange(modelLocation.copy(managing = true))
                                onModelFilterTextChange("")
                            },
                        )
                }
            ComposerPickerKind.Mode ->
                selectableAgents.forEach { agent ->
                    OpenCodeBottomSheetEntry(
                        title = agent.displayName,
                        selected = agent.id.equals(selectedMode, ignoreCase = true),
                        onClick = { onSelectMode(agent.id) },
                    )
                }
            ComposerPickerKind.Variant ->
                ModelOptionsContent(
                    selectedModel = selectedModel,
                    variantOptions = variantOptions,
                    stagedVariant = stagedVariant,
                    stagedFast = stagedFast,
                    onVariantChange = { stagedVariant = it },
                    onFastChange = { stagedFast = it },
                )
            null -> Unit
        }
    }
}

/**
 * Favorites: the session's model when it is not starred, then the starred models. Rows carry no
 * star or check; the session's model is tinted. A swipe toward the start reveals Remove on a
 * favorite, and Edit shows Remove on every favorite and Add on the current model. Edits never
 * pick a model or close the sheet.
 */
@Composable
private fun FavoritesContent(
    content: ModelPickerContent,
    selectedModel: ModelSelectionOption?,
    editing: Boolean,
    revealedFavorite: String?,
    onRevealedFavoriteChange: (String?) -> Unit,
    onSelectModel: (ModelSelectionOption) -> Unit,
    onToggleFavorite: (ModelSelectionOption) -> Unit,
    onManage: () -> Unit,
) {
    val removeLabel = stringResource(R.string.common_remove)
    content.current?.let { current ->
        OpenCodeSectionHeader(title = stringResource(R.string.session_chat_model_picker_section_current))
        ModelRow(
            model = current,
            selected = current == selectedModel,
            showProvider = true,
            // Edit mode picks nothing; the row only offers Add.
            onSelectModel = { if (!editing) onSelectModel(it) },
            trailingAction =
                if (editing) {
                    OpenCodeBottomSheetEntryAction.Text(
                        title = stringResource(R.string.common_add),
                        tone = OpenCodeBottomSheetEntryActionTone.Interactive,
                        contentDescription = stringResource(R.string.session_chat_model_picker_favorite_add, current.modelLabel),
                        onClick = { onToggleFavorite(current) },
                    )
                } else {
                    null
                },
        )
    }
    if (content.favorites.isEmpty()) {
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.session_chat_model_picker_favorites_empty),
            enabled = false,
            startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Star),
            onClick = {},
        )
    } else {
        if (content.current != null) {
            OpenCodeSectionHeader(title = stringResource(R.string.session_chat_model_picker_section_favorites))
        }
        content.favorites.forEach { model ->
            val removeDescription = stringResource(R.string.session_chat_model_picker_favorite_remove, model.modelLabel)
            key(model.preferenceKey) {
                OpenCodeSwipeToReveal(
                    actionLabel = removeLabel,
                    actionDescription = removeDescription,
                    revealed = revealedFavorite == model.preferenceKey,
                    onRevealedChange = { open ->
                        onRevealedFavoriteChange(if (open) model.preferenceKey else null)
                    },
                    onAction = { onToggleFavorite(model) },
                    // Edit mode shows Remove on the row itself.
                    enabled = !editing,
                    container = OpenCodeSwipeToRevealContainer.Sheet,
                ) {
                    ModelRow(
                        model = model,
                        selected = model == selectedModel,
                        showProvider = true,
                        onSelectModel = { if (!editing) onSelectModel(it) },
                        trailingAction =
                            if (editing) {
                                OpenCodeBottomSheetEntryAction.Text(
                                    title = removeLabel,
                                    tone = OpenCodeBottomSheetEntryActionTone.Destructive,
                                    contentDescription = removeDescription,
                                    onClick = { onToggleFavorite(model) },
                                )
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
    if (!editing) ManageModelsEntry(onManage)
}

@Composable
private fun ProvidersContent(
    providers: List<ModelSelectionProvider>,
    selectedModel: ModelSelectionOption?,
    onSelectProvider: (ModelSelectionProvider) -> Unit,
    onManage: () -> Unit,
) {
    if (providers.isEmpty()) {
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.session_chat_model_picker_all_hidden),
            enabled = false,
            onClick = {},
        )
    }
    providers.forEach { provider ->
        OpenCodeBottomSheetEntry(
            title = provider.label,
            selected = provider.id == selectedModel?.providerId,
            selection = OpenCodeBottomSheetEntrySelection.Highlight,
            onClick = { onSelectProvider(provider) },
        )
    }
    // Reachable even when every model is hidden.
    ManageModelsEntry(onManage)
}

@Composable
private fun ProviderModelsContent(
    provider: ModelSelectionProvider,
    preferences: ModelPreferences,
    selectedModel: ModelSelectionOption?,
    filterText: String,
    onSelectModel: (ModelSelectionOption) -> Unit,
    onToggleFavorite: (ModelSelectionOption) -> Unit,
) {
    val filteredModels = provider.models.filter { it.matchesFilter(filterText) }
    if (filteredModels.isEmpty()) {
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.session_chat_sheet_picker_no_models_match),
            enabled = false,
            onClick = {},
        )
    } else {
        filteredModels.forEach { model ->
            val starred = preferences.isFavorite(model)
            ModelRow(
                model = model,
                selected = model == selectedModel,
                showProvider = false,
                onSelectModel = onSelectModel,
                trailingAction =
                    OpenCodeBottomSheetEntryAction.Favorite(
                        starred = starred,
                        contentDescription =
                            stringResource(
                                if (starred) {
                                    R.string.session_chat_model_picker_favorite_remove
                                } else {
                                    R.string.session_chat_model_picker_favorite_add
                                },
                                model.modelLabel,
                            ),
                        onClick = { onToggleFavorite(model) },
                    ),
                modifier = Modifier.openCodeBottomSheetScrollTarget(model),
            )
        }
    }
}

@Composable
private fun ManageModelsEntry(onManage: () -> Unit) {
    OpenCodeBottomSheetEntry(
        title = stringResource(R.string.session_chat_model_picker_manage),
        startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.EyeOff),
        endDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.ChevronRight),
        onClick = onManage,
        modifier = Modifier.testTag(ModelPickerTags.MANAGE),
    )
}

/** One model with its badges; the session's model is tinted, never checked. */
@Composable
private fun ModelRow(
    model: ModelSelectionOption,
    selected: Boolean,
    showProvider: Boolean,
    onSelectModel: (ModelSelectionOption) -> Unit,
    trailingAction: OpenCodeBottomSheetEntryAction?,
    modifier: Modifier = Modifier,
) {
    OpenCodeBottomSheetEntry(
        title = model.modelLabel,
        subtitle = modelDetail(model, showProvider),
        tags = modelTags(model),
        selected = selected,
        selection = OpenCodeBottomSheetEntrySelection.Highlight,
        onClick = { onSelectModel(model) },
        trailingAction = trailingAction,
        modifier = modifier,
    )
}

@Composable
private fun modelTags(model: ModelSelectionOption): List<String> =
    listOfNotNull(
        stringResource(R.string.session_chat_model_badge_free).takeIf { model.isFree },
        stringResource(R.string.session_chat_model_badge_latest).takeIf { model.isLatest },
    )

/** Provider (where the list mixes them), context size and price; parts the server lacks are left out. */
@Composable
private fun modelDetail(
    model: ModelSelectionOption,
    showProvider: Boolean,
): String? {
    val context = ModelBadges.context(model)?.let { stringResource(R.string.session_chat_model_badge_context, it) }
    val price = ModelBadges.price(model)?.let { (input, output) -> stringResource(R.string.session_chat_model_badge_price, input, output) }
    return listOfNotNull(model.providerLabel.takeIf { showProvider }, context, price)
        .joinToString(" · ")
        .ifEmpty { null }
}

/**
 * Manage models: a short list of shown models per provider with a switch each, and a footer that
 * opens the provider's full list. A filter looks through every model. A row says where its
 * visibility comes from only when that is not the default "shown automatically". Show all, Hide
 * all and Reset to default sit in the provider header's menu, beside how many models are shown.
 */
@Composable
private fun ManageModelsContent(
    providers: List<ModelSelectionProvider>,
    preferences: ModelPreferences,
    filterText: String,
    onSetModelVisible: (ModelSelectionOption, Boolean) -> Unit,
    onSetProviderVisibility: (String, ProviderVisibilityAction) -> Unit,
) {
    var menuProviderId by remember { mutableStateOf<String?>(null) }
    var openProviderIds by remember { mutableStateOf(emptySet<String>()) }
    val preferencesAtOpen = remember { preferences }
    val filtering = filterText.isNotBlank()
    val listed =
        providers
            .map { provider -> provider to provider.models.filter { it.matchesFilter(filterText) } }
            .filter { (_, models) -> models.isNotEmpty() }
    // The search field stays put while the list scrolls, so each new search starts at its top.
    val listTop = remember { BringIntoViewRequester() }
    LaunchedEffect(filterText) { listTop.bringIntoView() }
    // An empty rectangle cannot be brought into view, hence the 1dp.
    Spacer(modifier = Modifier.fillMaxWidth().height(1.dp).bringIntoViewRequester(listTop))
    if (listed.isEmpty()) {
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.session_chat_sheet_picker_no_models_match),
            enabled = false,
            onClick = {},
        )
        return
    }
    listed.forEachIndexed { index, (provider, matches) ->
        key(provider.id) {
            if (index > 0) {
                HorizontalDivider(color = openCodeColor("border-weak-base"), modifier = Modifier.padding(top = 8.dp))
            }
            val open = provider.id in openProviderIds
            val shortList = ManageModelsShortList.of(provider.models, preferencesAtOpen)
            ManageModelsProviderSection(
                provider = provider,
                models =
                    when {
                        filtering -> matches
                        open -> provider.models
                        else -> shortList
                    },
                preferences = preferences,
                // A filtered list shows part of the provider, so its count and bulk actions step aside.
                showsSummary = !filtering,
                footer =
                    when {
                        filtering || shortList.size == provider.models.size -> null
                        open -> ManageModelsFooter.Fewer
                        else -> ManageModelsFooter.All
                    },
                menuOpen = menuProviderId == provider.id,
                onMenuOpenChange = { menuOpen -> menuProviderId = provider.id.takeIf { menuOpen } },
                onOpenChange = { openProviderIds = if (it) openProviderIds + provider.id else openProviderIds - provider.id },
                onAction = { onSetProviderVisibility(provider.id, it) },
                onSetModelVisible = onSetModelVisible,
            )
        }
    }
    Text(
        text = stringResource(R.string.session_chat_manage_models_intro),
        style = MaterialTheme.typography.bodySmall,
        color = openCodeColor("text-weak"),
        modifier = Modifier.openCodeBottomSheetContentInset().padding(top = 16.dp, bottom = 8.dp),
    )
}

/** What the row under a provider's models does. */
private enum class ManageModelsFooter {
    /** Opens the provider's full list. */
    All,

    /** Goes back to the short list. */
    Fewer,
}

@Composable
private fun ManageModelsProviderSection(
    provider: ModelSelectionProvider,
    models: List<ModelSelectionOption>,
    preferences: ModelPreferences,
    showsSummary: Boolean,
    footer: ManageModelsFooter?,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onOpenChange: (Boolean) -> Unit,
    onAction: (ProviderVisibilityAction) -> Unit,
    onSetModelVisible: (ModelSelectionOption, Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val header = remember { BringIntoViewRequester() }
    ManageModelsProviderHeader(
        provider = provider,
        preferences = preferences,
        showsSummary = showsSummary,
        menuOpen = menuOpen,
        onMenuOpenChange = onMenuOpenChange,
        onAction = onAction,
        modifier = Modifier.bringIntoViewRequester(header),
    )
    models.forEach { model ->
        key(model.modelId) {
            OpenCodeListItem(
                title = model.modelLabel,
                subtitle = ModelVisibilitySource.of(model, preferences).labelRes?.let { stringResource(it) },
                titleTag = modelTags(model).joinToString(" · ").ifEmpty { null },
                // Long model names stay whole on narrow phones.
                textFlow = OpenCodeListItemTextFlow.Wrapped,
                accessory =
                    OpenCodeListItemAccessory.Toggle(
                        checked = preferences.isVisible(model),
                        onCheckedChange = { onSetModelVisible(model, it) },
                    ),
                modifier = Modifier.padding(horizontal = ManageModelsRowInset),
            )
        }
    }
    footer?.let {
        ManageModelsFooterRow(
            footer = it,
            modelCount = provider.models.size,
            onClick = {
                when (it) {
                    ManageModelsFooter.All -> onOpenChange(true)
                    // Back to the provider's name first: closing a long list from its end would
                    // otherwise leave the user among other providers.
                    ManageModelsFooter.Fewer ->
                        scope.launch {
                            try {
                                header.bringIntoView()
                            } finally {
                                // A touch that stops the scroll still closes the list.
                                onOpenChange(false)
                            }
                        }
                }
            },
            modifier = Modifier.testTag(ModelPickerTags.providerFooter(provider.id)),
        )
    }
}

@Composable
private fun ManageModelsFooterRow(
    footer: ManageModelsFooter,
    modelCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp)
                .openCodeBottomSheetContentInset(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text =
                when (footer) {
                    ManageModelsFooter.All ->
                        pluralStringResource(R.plurals.session_chat_manage_models_see_all, modelCount, modelCount)
                    ManageModelsFooter.Fewer -> stringResource(R.string.home_show_fewer)
                },
            style = MaterialTheme.typography.labelLarge,
            color = openCodeColor("text-base"),
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            imageVector = OpenCodeIcons.KeyboardArrowDown,
            contentDescription = null,
            tint = openCodeColor("text-base"),
            modifier = Modifier.size(18.dp).rotate(if (footer == ManageModelsFooter.Fewer) 180f else 0f),
        )
    }
}

/** The provider's name, how many of its models are shown, and the menu of bulk actions. */
@Composable
private fun ManageModelsProviderHeader(
    provider: ModelSelectionProvider,
    preferences: ModelPreferences,
    showsSummary: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onAction: (ProviderVisibilityAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = ProviderVisibilitySummary.of(provider.models, preferences)
    Row(
        modifier = modifier.fillMaxWidth().openCodeBottomSheetContentInset().padding(bottom = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OpenCodeSectionHeader(
            title = provider.label,
            trailing =
                OpenCodeSectionHeaderTrailing
                    .Detail(stringResource(R.string.session_chat_manage_models_shown_count, summary.shown, summary.total))
                    .takeIf { showsSummary },
            inset = OpenCodeSectionHeaderInset.Flush,
            modifier = Modifier.weight(1f),
        )
        if (!showsSummary) return@Row
        OpenCodeAnchoredOverflowHost(
            expanded = menuOpen,
            onDismissRequest = { onMenuOpenChange(false) },
            entries =
                ProviderVisibilityAction.entries.map { action ->
                    OpenCodeOverflowMenuEntry(
                        title = stringResource(action.labelRes),
                        icon = null,
                        enabled = summary.allows(action),
                        onClick = { onAction(action) },
                        testTag = ModelPickerTags.providerAction(provider.id, action),
                    )
                },
            // The header's line of text is shorter than the button: the button hangs past it
            // evenly, so its glyph sits on the line.
            modifier =
                Modifier
                    .offset(x = ManageModelsMenuOutset)
                    .height(ManageModelsHeaderLineHeight)
                    .wrapContentHeight(unbounded = true),
            placement = OpenCodeAnchoredOverflowPlacement.BelowEnd,
        ) {
            OpenCodeButton(
                variant =
                    OpenCodeButtonVariant.IconCircle(
                        imageVector = OpenCodeIcons.MoreVert,
                        contentDescription = stringResource(R.string.component_overflow_menu_more_options),
                    ),
                contrast = OpenCodeButtonContrast.Text,
                onClick = { onMenuOpenChange(true) },
                modifier = Modifier.testTag(ModelPickerTags.providerMenu(provider.id)),
            )
        }
    }
}

/** The section header's text line with its bottom padding, which the menu button centers on. */
private val ManageModelsHeaderLineHeight = 24.dp

/** Moves the menu button out by the room around its glyph, so the glyph ends where the switches do. */
private val ManageModelsMenuOutset = 11.dp

/** Puts a list item's text, which has its own 16dp inset, on the sheet's content edge. */
private val ManageModelsRowInset = OpenCodeLayout.SheetContentHorizontalInset - 16.dp

private val ProviderVisibilityAction.labelRes: Int
    get() =
        when (this) {
            ProviderVisibilityAction.ShowAll -> R.string.session_chat_manage_models_show_all
            ProviderVisibilityAction.HideAll -> R.string.session_chat_manage_models_hide_all
            ProviderVisibilityAction.Reset -> R.string.session_chat_manage_models_reset
        }

/** Where the visibility comes from; null for the default "shown automatically", which needs no note. */
private val ModelVisibilitySource.labelRes: Int?
    @StringRes get() =
        when (this) {
            ModelVisibilitySource.AutomaticShown -> null
            ModelVisibilitySource.AutomaticHidden -> R.string.session_chat_manage_models_auto_hidden
            ModelVisibilitySource.ShownByUser -> R.string.session_chat_manage_models_shown_by_you
            ModelVisibilitySource.HiddenByUser -> R.string.session_chat_manage_models_hidden_by_you
        }

/** Reasoning effort, then a Fast switch with a cost hint for a model that has a fast speed. */
@Composable
private fun ModelOptionsContent(
    selectedModel: ModelSelection?,
    variantOptions: List<String>,
    stagedVariant: String,
    stagedFast: Boolean,
    onVariantChange: (String) -> Unit,
    onFastChange: (Boolean) -> Unit,
) {
    val option = selectedModel?.option
    if (option?.supportsVariants == true) {
        OpenCodeSectionHeader(title = stringResource(R.string.session_chat_model_options_effort))
        variantOptions.forEach { variant ->
            OpenCodeBottomSheetEntry(
                title = SessionChatVariantText.label(variant).resolve(),
                selected = variant.equals(stagedVariant, ignoreCase = true),
                onClick = { onVariantChange(variant) },
            )
        }
    }
    val fast = option?.fastSpeed ?: return
    val factor = ModelBadges.speedPriceFactor(option, fast)
    OpenCodeListItem(
        title = stringResource(R.string.session_chat_model_options_fast),
        subtitle =
            factor
                ?.let { stringResource(R.string.session_chat_model_options_fast_cost_factor, ModelBadges.factorLabel(it)) }
                ?: stringResource(R.string.session_chat_model_options_fast_cost_more),
        // The cost hint is the reason to choose: keep it whole at large text sizes.
        textFlow = OpenCodeListItemTextFlow.Wrapped,
        accessory = OpenCodeListItemAccessory.Toggle(checked = stagedFast, onCheckedChange = onFastChange),
        modifier = Modifier.padding(top = 8.dp).testTag(ModelPickerTags.FAST_SWITCH),
    )
}

@Composable
private fun ModelPickerFilterField(
    searchesProviders: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeTextInput(
        value = value,
        onValueChange = onValueChange,
        hint =
            stringResource(
                if (searchesProviders) {
                    R.string.session_chat_manage_models_search_hint
                } else {
                    R.string.session_chat_sheet_picker_filter_models_hint
                },
            ),
        kind = if (searchesProviders) OpenCodeTextInputKind.Search else OpenCodeTextInputKind.Filter,
        modifier =
            modifier
                .openCodeBottomSheetContentInset()
                .padding(top = if (searchesProviders) 4.dp else 0.dp, bottom = 8.dp),
    )
}
