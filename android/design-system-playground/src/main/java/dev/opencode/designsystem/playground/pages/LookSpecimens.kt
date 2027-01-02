package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSInputChips
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSAvatarLook
import dev.opencode.designsystem.spec.DSBottomSheetLook
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSCarouselLook
import dev.opencode.designsystem.spec.DSChatMessageLook
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSCodeSnippetLook
import dev.opencode.designsystem.spec.DSDividerLook
import dev.opencode.designsystem.spec.DSFloatingActionButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSImageLook
import dev.opencode.designsystem.spec.DSLinkLook
import dev.opencode.designsystem.spec.DSListGroupLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSMediaHeaderLook
import dev.opencode.designsystem.spec.DSModalLook
import dev.opencode.designsystem.spec.DSPageSectionLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.spec.DSSelectableCardLook
import dev.opencode.designsystem.spec.DSSpinnerLook
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.spec.DSSwipeActionsLook
import dev.opencode.designsystem.spec.DSTabsLook
import dev.opencode.designsystem.spec.DSTagLook
import dev.opencode.designsystem.spec.DSTextInputLook
import dev.opencode.designsystem.spec.DSTopBarLook
import dev.opencode.designsystem.theme.DSTheme

/** Draws a component in the look with this name, null for the default, in the variants that the settings it [sets] show in. */
typealias LookSpecimen = @Composable (look: String?, sets: Set<String>) -> Unit

/** Catalogue id to how its looks are shown. The row around it is generated. */
val lookSpecimens: Map<String, LookSpecimen> =
    mapOf(
        "surface" to { look, _ -> DSSurface(look = look?.let(DSSurfaceLook::own)) { DSText("Content") } },
        "card" to
            { look, _ -> DSCard("Cabin by the lake", body = "Sleeps four, with a stove.", look = look?.let(DSCardLook::own)) },
        "selectableCard" to
            { look, _ ->
                Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                    listOf(true, false).forEach {
                        DSSelectableCard(
                            title = "Cabin",
                            selected = it,
                            onClick = {},
                            body = "Quiet, by the water",
                            tag = "New",
                            look = look?.let(DSSelectableCardLook::own),
                        )
                    }
                }
            },
        "codeSnippet" to
            { look, _ ->
                DSCodeSnippet("npm run build", "Copy", "Copied", kind = DSCodeSnippetKind.block, look = look?.let(DSCodeSnippetLook::own))
            },
        "carousel" to { look, _ -> CardCarousel(look = look?.let(DSCarouselLook::own)) },
        "divider" to { look, _ -> DSDivider(look = look?.let(DSDividerLook::own)) },
        "avatar" to
            { look, _ ->
                SpecimenRow {
                    listOf(DSAvatarSize.small, DSAvatarSize.large).forEach {
                        DSAvatar("MO", size = it, accessibilityLabel = "Sample person", look = look?.let(DSAvatarLook::own))
                    }
                }
            },
        "image" to
            { look, _ ->
                val wide = Modifier.width(DSTheme.size.row * 2.5f)
                DSImage(DSSamplePicture.all[0], "Hills under a low sun", wide, look = look?.let(DSImageLook::own))
            },
        "button" to
            { look, sets ->
                SpecimenRow {
                    DSButtonEmphasis.entries.shownBy(sets, DSButtonEmphasis.secondary).forEach {
                        DSButton("Continue", {}, emphasis = it, look = look?.let(DSButtonLook::own))
                    }
                }
            },
        "buttonGroup" to
            { look, _ ->
                val days = listOf("Day", "Week", "Month").map { DSButtonGroupItem(it, {}, DSButtonEmphasis.secondary) }
                DSButtonGroup(days, look = look?.let(DSButtonGroupLook::own))
            },
        "splitButton" to
            { look, sets ->
                SpecimenRow {
                    DSSplitButtonEmphasis.entries.shownBy(sets, DSSplitButtonEmphasis.secondary).forEach {
                        DSSplitButton("Merge", {}, "More ways to merge", {}, emphasis = it, look = look?.let(DSButtonLook::own))
                    }
                }
            },
        "iconButton" to
            { look, sets ->
                SpecimenRow {
                    DSIconButtonEmphasis.entries.shownBy(sets, DSIconButtonEmphasis.secondary).forEach {
                        DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = it, look = look?.let(DSIconButtonLook::own))
                    }
                }
            },
        "fab" to
            { look, _ -> DSFloatingActionButton(DSGlyph.plus, "New trip", {}, look = look?.let(DSFloatingActionButtonLook::own)) },
        "link" to { look, _ -> DSLink("Read more", {}, look = look?.let(DSLinkLook::own)) },
        "spinner" to { look, _ -> DSSpinner(look = look?.let(DSSpinnerLook::own)) },
        "chips" to
            { look, _ ->
                val chips = listOf(DSChip("Quiet", DSGlyph.moon), DSChip("Near water"), DSChip("Garden"))
                DSChips(chips, selected = setOf(1), accessibilityLabel = "Filters", look = look?.let(DSChipsLook::own))
            },
        "inputChips" to
            { look, _ ->
                val people = listOf(DSChip("Robin"), DSChip("Alma"))
                DSInputChips(people, {}, "", {}, { "Remove $it" }, accessibilityLabel = "Friends", look = look?.let(DSChipsLook::own))
            },
        "textInput" to
            { look, _ -> DSTextInput("", {}, placeholder = "Name this list", look = look?.let(DSTextInputLook::own)) },
        "listItem" to { look, _ -> LookRow("Reminders", look) },
        "swipeActions" to { look, _ -> LookedSwipe(look?.let(DSSwipeActionsLook::own)) },
        "listGroup" to
            { look, _ ->
                DSListGroup(look = look?.let(DSListGroupLook::own)) {
                    row { LookRow("Reminders") }
                    row { LookRow("Alerts") }
                }
            },
        "chatMessage" to
            { look, _ ->
                Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
                    DSChatMessage(text = "Shall we meet at the ferry?", look = look?.let(DSChatMessageLook::own))
                    DSChatMessage(
                        text = "Yes, at nine",
                        kind = DSChatMessageKind.received,
                        sender = "Robin",
                        look = look?.let(DSChatMessageLook::own),
                    )
                }
            },
        "topBar" to
            { look, _ ->
                DSTopBar(
                    "Harbour walk",
                    subtitle = "Three stops",
                    actions = listOf(DSBarAction(DSGlyph.share, "Share") {}),
                    look = look?.let(DSTopBarLook::own),
                )
            },
        "bottomSheet" to { look, _ -> LookedSheet(look?.let(DSBottomSheetLook::own)) },
        "modal" to { look, _ -> LookedModal(look?.let(DSModalLook::own)) },
        "mediaHeader" to { look, _ -> HeadedPage(look = look?.let(DSMediaHeaderLook::own)) },
        "tabs" to
            { look, _ ->
                DSTabs(listOf("Places", "Trips", "Saved").map { DSTabsItem(it) }, 0, {}, look = look?.let(DSTabsLook::own))
            },
        "screenScaffold" to { look, _ -> FloatingScaffold(look = look?.let(DSScreenScaffoldLook::own)) },
        "pageSection" to { look, _ -> SectionedPage(look = look?.let(DSPageSectionLook::own)) },
        "tag" to
            { look, _ ->
                SpecimenRow { DSTagTone.entries.forEach { DSTag(it.name, tone = it, look = look?.let(DSTagLook::own)) } }
            },
    )

/** The emphases whose settings are among [sets], such as `secondary` for `secondaryFill`, or the [usual] one. */
private fun <E : Enum<E>> List<E>.shownBy(
    sets: Set<String>,
    usual: E,
): List<E> = filter { emphasis -> sets.any { it.startsWith(emphasis.name) } }.ifEmpty { listOf(usual) }

@Composable
private fun LookRow(
    title: String,
    look: String? = null,
) = DSListItem(
    title = title,
    subtitle = "Two set for today",
    lines = DSListItemLines.two,
    leading = DSListItemLeading.icon,
    leadingIcon = DSGlyph.bell,
    trailing = DSListItemTrailing.chevron,
    onClick = {},
    look = look?.let(DSListItemLook::own),
)
