package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSearchFieldIcon
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.components.navigation.DSFloatingDock
import dev.opencode.designsystem.components.navigation.DSForcedItem
import dev.opencode.designsystem.components.navigation.DSMediaHeader
import dev.opencode.designsystem.components.navigation.DSMediaHeaderHeight
import dev.opencode.designsystem.components.navigation.DSMediaHeaderTitlePlace
import dev.opencode.designsystem.components.navigation.DSMiniPlayer
import dev.opencode.designsystem.components.navigation.DSMiniPlayerAction
import dev.opencode.designsystem.components.navigation.DSMiniPlayerActionTone
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.navigation.DSPageHeaderIcon
import dev.opencode.designsystem.components.navigation.DSPageHeaderSize
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSToolbarPlacement
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarDivider
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.OnBackdrop
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSMediaHeaderLook
import dev.opencode.designsystem.theme.DSTheme

private val wide: (SpecimenProps) -> Boolean = { true }

val NavigationPages: PageMap =
    mapOf(
        "topBar" to
            ComponentSample(wide, extra = { TopBars() }, settings = { TopBarSettings() }) {
                val leading = it.variant<DSTopBarLeading>("leading")
                DSTopBar(
                    title = "Weekend trip",
                    size = it.variant("size"),
                    leading = leading,
                    leadingLabel = leading.name,
                    actions = barActions,
                    scrolled = it.state == "scrolled",
                )
            },
        "pageHeader" to
            ComponentSample(wide, extra = { PageHeaders() }, settings = { PageHeaderSettings() }) {
                SampleHeader(size = it.variant("size"), icon = it.variant("icon"))
            },
        "tabBar" to
            ComponentSample(wide, holdsStates = true, extra = { DottedTabBar() }, settings = { TabBarSettings() }) {
                SecondItem(it.state) { SampleTabBar(it.variant("labels"), if (it.state == "selected") 1 else 0) }
            },
        "mediaHeader" to
            ComponentSample(wide, extra = { MediaHeaders() }, settings = { MediaHeaderSettings() }) {
                HeadedPage(it.variant("height"), it.variant("titlePlace"), isScrolled = it.state == "scrolled")
            },
        "tabs" to
            ComponentSample(wide, holdsStates = true, extra = { TabExtras() }, settings = { TabSettings() }) {
                SecondItem(it.state) { SampleTabs(it.variant("width"), if (it.state == "selected") 1 else 0, disabled = !it.enabled) }
            },
        "toolbar" to
            ComponentSample({ it["placement"] != "inline" }, settings = { ToolbarSettings() }) {
                // The bar that floats in the page is too short for all of them on a narrow phone.
                val placement = it.variant<DSToolbarPlacement>("placement")
                DSToolbar(
                    if (placement == DSToolbarPlacement.inline) edits.take(4) else edits,
                    placement = placement,
                    accessibilityLabel = "Page actions",
                )
            },
        "miniPlayer" to
            ComponentSample(wide, extra = { MiniPlayers() }, settings = { MiniPlayerSettings() }) { SamplePlayer() },
        "floatingDock" to
            ComponentSample(extra = { DockOverAScreen() }, settings = { DockSettings() }) {
                SampleDock()
            },
    )

@Composable
private fun SampleHeader(
    title: String = "Harbour and back",
    size: DSPageHeaderSize = DSPageHeaderSize.regular,
    icon: DSPageHeaderIcon = DSPageHeaderIcon.above,
) = DSPageHeader(title, eyebrow = "R-12", glyph = DSGlyph.pin, subtitle = "Three stops along the river.", size = size, icon = icon)

@Composable
private fun PageHeaders() {
    Block("title only") { DSPageHeader("Harbour and back") }
    Block("long title") {
        DSPageHeaderIcon.entries.forEach { icon ->
            WideSpecimen(icon.name) { SampleHeader("The long way round the lighthouse and home by the canal", icon = icon) }
        }
    }
    Block("content") { DSPageHeader("Harbour and back") { DSStatusLabel("Open now", tone = DSStatusLabelTone.success) } }
}

@Composable
private fun PageHeaderSettings() {
    listOf("eyebrowColor", "iconSize").forEach { key -> SettingSection("pageHeader", key) { SampleHeader() } }
    SettingSection("pageHeader", "gap", values = listOf("xs", "sm", "md")) { SampleHeader() }
}

private val playerActions =
    listOf(
        DSMiniPlayerAction(DSGlyph.devices, "Devices") {},
        DSMiniPlayerAction(DSGlyph.plusCircle, "Add") {},
        DSMiniPlayerAction(DSGlyph.play, "Play", DSIconFill.solid) {},
    )

@Composable
private fun SamplePlayer(
    progress: Float? = 0.3f,
    actions: List<DSMiniPlayerAction> = playerActions,
    title: String = "Night Ferry",
    subtitle: String = "Low Tide Club",
    tint: Color? = null,
) = DSMiniPlayer(DSSamplePicture.all[5], title, actions, {}, subtitle = subtitle, progress = progress, tint = tint)

private val playerTint = Color(0xFF476B67)

@Composable
private fun MiniPlayers() {
    Block("progress") {
        listOf("0" to 0f, "1" to 1f, "none" to null).forEach { (name, progress) -> WideSpecimen(name) { SamplePlayer(progress) } }
    }
    Block("actions") {
        val pause = DSMiniPlayerAction(DSGlyph.pause, "Pause", DSIconFill.solid) {}
        WideSpecimen("one") { SamplePlayer(actions = listOf(pause)) }
        WideSpecimen("two") { SamplePlayer(actions = listOf(playerActions[1], pause)) }
    }
    Block("an action in the accent tone") {
        val saved = DSMiniPlayerAction(DSGlyph.bookmark, "Saved", DSIconFill.solid, DSMiniPlayerActionTone.accent) {}
        listOf(null, playerTint).forEach { tint ->
            WideSpecimen(if (tint == null) "plain" else "tint") {
                SamplePlayer(actions = listOf(playerActions[0], saved, playerActions[2]), tint = tint)
            }
        }
    }
    Block("tint") { SamplePlayer(tint = playerTint) }
    Block("long words") {
        OnBackdrop { SamplePlayer(title = "The long way round the lighthouse", subtitle = "Slow Radio from the Northern Islands") }
    }
}

@Composable
private fun MiniPlayerSettings() {
    listOf("fill", "material").forEach { key -> SettingSection("miniPlayer", key) { SamplePlayer() } }
    SettingSection("miniPlayer", "pictureSize", values = listOf("controlSm", "controlMd", "controlLg")) { SamplePlayer() }
    listOf("progress", "progressTrack", "progressColor").forEach { key -> SettingSection("miniPlayer", key) { SamplePlayer() } }
}

/** Holds the second item in [state]. */
@Composable
private fun SecondItem(
    state: String,
    content: @Composable () -> Unit,
) {
    if (state == "pressed") DSForcedItem(1, DSInteractionState.pressed, content) else content()
}

@Composable
private fun SearchTopBar(
    initial: String,
    tone: DSSearchFieldTone = DSSearchFieldTone.default,
    icon: DSSearchFieldIcon = DSSearchFieldIcon.search,
    actions: List<DSBarItem> = emptyList(),
    below: (@Composable () -> Unit)? = null,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    DSTopBar(
        title = null,
        leading = DSTopBarLeading.back,
        leadingLabel = "Back",
        actions = actions,
        search = { DSSearchField(value, { value = it }, "Clear", placeholder = "Search places", tone = tone, icon = icon) },
        below = below,
    )
}

@Composable
private fun BadgedBar() {
    val count: @Composable () -> Unit = { DSBadge(kind = DSBadgeKind.count, count = 120, accessibilityLabel = "120 new") }
    DSTopBar(
        "Trips",
        leading = DSTopBarLeading.menu,
        leadingLabel = "Menu",
        actions =
            listOf(
                DSBarAction(DSGlyph.bell, "News", badgeContent = count) {},
                DSBarAction(DSGlyph.heart, "Favourites", badgeContent = count, badgePlace = DSBadgePlace.bottom) {},
                DSBarAction(DSGlyph.share, "Share") {},
            ),
        leadingBadge = { DSBadge(accessibilityLabel = "New places") },
    )
}

@Composable
private fun TopBars() {
    Block("subtitle") {
        WideSpecimen("with a back button") {
            DSTopBar("Weekend trip", subtitle = "Three stops", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = barActions)
        }
        WideSpecimen("a long title") {
            DSTopBar(
                "A very long title that cannot fit on one line of a phone",
                leading = DSTopBarLeading.close,
                leadingLabel = "Close",
                actions = barActions,
            )
        }
    }
    Block("a title that opens something, and what stands beside the subtitle") { TitlesWithMore() }
    Block("badge") {
        WideSpecimen("a dot on the leading button") {
            DSTopBar(
                "Weekend trip",
                leading = DSTopBarLeading.menu,
                leadingLabel = "Menu",
                actions = barActions,
                leadingBadge = { DSBadge(tone = DSBadgeTone.accent, accessibilityLabel = "New places") },
            )
        }
        SettingSection("topBar", "actionGroup", with = mapOf("actionFill" to "tonal")) { BadgedBar() }
        SettingSection("topBar", "actionFill", with = mapOf("actionGroup" to "separate")) { BadgedBar() }
    }
    Block("one action with a look among tonal ones") {
        SettingSection("topBar", "actionGroup", with = mapOf("actionFill" to "tonal")) {
            DSTopBar(
                "Weekend trip",
                leading = DSTopBarLeading.back,
                leadingLabel = "Back",
                actions =
                    listOf(
                        DSBarAction(DSGlyph.share, "Share") {},
                        DSBarAction(DSGlyph.bookmark, "Save") {},
                        DSBarAction(DSGlyph.heart, "Favourite", look = ownIconLook()) {},
                    ),
            )
        }
    }
    Block("status") {
        val titles = listOf("Paused", "Ready", "Needs input", "Failed", "Working")
        DSStatusLabelTone.entries.zip(titles).forEach { (tone, title) ->
            WideSpecimen(tone.name) { DSTopBar(title, status = tone, actions = barActions) }
        }
        listOf(
            "two lines" to "Waiting for an answer about the harbour",
            "cut short" to "Waiting for an answer about the harbour, the lighthouse and the last ferry back to the mainland",
        ).forEach { (label, title) ->
            WideSpecimen(label) {
                DSTopBar(
                    title,
                    status = DSStatusLabelTone.warning,
                    leading = DSTopBarLeading.back,
                    leadingLabel = "Back",
                    actions = barActions,
                )
            }
        }
    }
    Block("a danger action at the end") {
        SampleTopBar(listOf(DSBarAction(DSGlyph.share, "Share") {}, DSBarAction(DSGlyph.trash, "Delete", DSIconButtonEmphasis.danger) {}))
    }
    Block("labelled Buttons") {
        WideSpecimen("both ends") {
            DSTopBar(
                title = null,
                leadingContent = { GiveButton() },
                actions = listOf(DSBarButton("New", DSButtonEmphasis.primary, DSGlyph.plus) {}, DSBarAction(DSGlyph.more, "More") {}),
            )
        }
        WideSpecimen("a long title") {
            DSTopBar(
                title = "Walks along the northern coast",
                leading = DSTopBarLeading.back,
                leadingLabel = "Back",
                actions =
                    listOf(
                        DSBarButton("New", DSButtonEmphasis.primary, DSGlyph.plus) {},
                        DSBarButton("Share", leadingIcon = DSGlyph.share) {},
                    ),
            )
        }
        WideSpecimen("large") {
            DSTopBar(
                title = "People",
                size = DSTopBarSize.large,
                leadingContent = { DSAvatar("MO", accessibilityLabel = "Sample person", badge = { DSBadge() }) },
                actions = listOf(DSBarButton("Say hello", DSButtonEmphasis.primary) {}),
            )
        }
        WideSpecimen("large, scrolled, no room for the title") {
            DSTopBar(
                title = "Neighbourhood walks",
                size = DSTopBarSize.large,
                leadingContent = { GiveButton() },
                actions = listOf(DSBarButton("New", DSButtonEmphasis.primary, DSGlyph.plus) {}, DSBarButton("Scan") {}),
                scrolled = true,
            )
        }
    }
    Block("labelled Buttons, too little room") {
        val narrow = Modifier.width(DSTheme.size.row * 5)
        val actions =
            listOf(DSBarButton("New", DSButtonEmphasis.primary, DSGlyph.plus) {}, DSBarButton("Scan", leadingIcon = DSGlyph.focus) {})
        WideSpecimen("the last one drops its label") { DSTopBar(null, narrow, leadingContent = { GiveButton() }, actions = actions) }
        WideSpecimen("the primary one keeps its label longest") {
            DSTopBar(null, Modifier.width(DSTheme.size.row * 4), leadingContent = { GiveButton() }, actions = actions)
        }
    }
    Block("search") {
        WideSpecimen("search") { SearchTopBar("") }
        WideSpecimen("search, quiet, no icon, with a value") { SearchTopBar("harbour", DSSearchFieldTone.quiet, DSSearchFieldIcon.none) }
        WideSpecimen("search with an action") { SearchTopBar("", actions = listOf(DSBarButton("Filter", leadingIcon = DSGlyph.filter) {})) }
    }
    Block("below") {
        WideSpecimen("under a search") { SearchTopBar("", below = { KindsOfPlace() }) }
        WideSpecimen("under a title") { DSTopBar("Places", actions = barActions, below = { KindsOfPlace() }) }
    }
    Block("scroll it") { DSTopBarSize.entries.forEach { size -> WideSpecimen(size.name) { ScrollingTopBar(size) } } }
}

@Composable
private fun KindsOfPlace() =
    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
        DSChips(
            items = listOf("Harbours", "Lighthouses", "Beaches", "Gardens", "Mills").map { DSChip(it) },
            onPress = {},
            selection = DSChipsSelection.none,
            accessibilityLabel = "Kinds of place",
        )
    }

@Composable
private fun GiveButton() =
    DSButton("Give", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact, leadingIcon = DSGlyph.gift)

@Composable
private fun ScrollingTopBar(size: DSTopBarSize) {
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    ChromeFrame(height = 300.dp, page = {}) {
        Column {
            DSTopBar("Places", size = size, leading = DSTopBarLeading.back, leadingLabel = "Back", scrolled = scrolled)
            Column(Modifier.weight(1f).verticalScroll(scroll)) { repeat(3) { SampleRows() } }
        }
    }
}

/** A look of Icon Button that the current style has, or one that changes nothing in a style without any. */
@Composable
private fun ownIconLook(): DSIconButtonLook =
    DSIconButtonLook.own(
        DSTheme.style
            .looks("iconButton")
            .keys
            .firstOrNull() ?: DSIconButtonLook.quiet.name,
    )

@Composable
private fun MediaHeaders() {
    Block("with an Avatar") {
        WideSpecimen("over") { HeadedPage(hasAvatar = true) }
        WideSpecimen("under") { HeadedPage(DSMediaHeaderHeight.short, DSMediaHeaderTitlePlace.under, hasAvatar = true) }
    }
    Block("a long title") {
        WideSpecimen("moves out when it takes too much") {
            HeadedPage(DSMediaHeaderHeight.short, title = "The long way round the lighthouse and home by the old canal")
        }
    }
}

@Composable
private fun MediaHeaderSettings() {
    SettingSection("mediaHeader", "pageRadius", values = listOf("none", "lg", "xl")) { HeadedPage() }
    SettingSection("mediaHeader", "actionGlyph") { HeadedPage() }
    SettingSection("mediaHeader", "titleAlign") { HeadedPage(hasAvatar = true) }
    SettingSection("mediaHeader", "subtitlePlace") { HeadedPage() }
    SettingSection("mediaHeader", "foot", with = mapOf("pageRadius" to "none")) { HeadedPage() }
    val tinted = mapOf("pageRadius" to "none", "foot" to "page")
    SettingSection("mediaHeader", "foot", hint = "With a tint.", values = listOf("page"), with = tinted) {
        HeadedPage(tint = Color(0xFF501F19))
        HeadedPage(
            DSMediaHeaderHeight.short,
            title = "Lighthousekeepersassociation and the long way home by the old canal",
            tint = Color(0xFF501F19),
        )
    }
    SettingSection("mediaHeader", "titleText", values = listOf("title", "display")) { HeadedPage() }
    SettingSection("mediaHeader", "subtitleText", values = listOf("caption", "body")) { HeadedPage() }
}

/** A page that scrolls under its picture, from its top or from where the picture has gone. */
@Composable
internal fun HeadedPage(
    height: DSMediaHeaderHeight = DSMediaHeaderHeight.regular,
    titlePlace: DSMediaHeaderTitlePlace = DSMediaHeaderTitlePlace.over,
    title: String = "Walks by the sea",
    hasAvatar: Boolean = false,
    isScrolled: Boolean = false,
    look: DSMediaHeaderLook? = null,
    tint: Color? = null,
) = ChromeFrame(height = 640.dp, page = {}) {
    val start = with(LocalDensity.current) { 420.dp.roundToPx() }
    val scroll = rememberScrollState(if (isScrolled) start else 0)
    DSScreenScaffold(scroll = scroll) {
        DSMediaHeader(
            picture = { DSImage(DSSamplePicture.all[3], "A bay between two hills") },
            title = title,
            subtitle = "Twelve routes, most of them flat",
            avatar = if (hasAvatar) ({ DSAvatar("WS", size = DSAvatarSize.large) }) else null,
            height = height,
            titlePlace = titlePlace,
            leading = DSTopBarLeading.back,
            leadingLabel = "Back",
            actions = listOf(DSBarAction(DSGlyph.bookmark, "Save") {}, DSBarAction(DSGlyph.share, "Share") {}),
            look = look,
            tint = tint,
        )
        repeat(3) { SampleRows() }
    }
}

@Composable
private fun TopBarSettings() {
    SettingSection("topBar", "subtitlePlace") { DSTopBar("Harbour walk", subtitle = "Playing next", actions = barActions) }
    SettingSection("topBar", "subtitleText", values = listOf("labelSmall", "caption", "body")) {
        DSTopBar("Harbour walk", subtitle = "Playing next", actions = barActions)
    }
    TitleSettings()
    SettingSection("topBar", "ruleAbove", with = mapOf("rule" to "thin", "ruleAlways" to "true")) { SampleTopBar() }
    SettingSection("topBar", "actionFill") { SampleTopBar(barActions + addAction) }
    val tonal = mapOf("actionFill" to "tonal")
    SettingSection(
        "topBar",
        "actionSize",
        hint = "With tonal actions.",
        values = listOf("controlSm", "controlMd", "touch", "controlLg"),
        with = tonal,
    ) { SampleTopBar() }
    listOf("ghost", "tonal").forEach { fill ->
        SettingSection("topBar", "actionGlyph", hint = "With $fill actions.", with = mapOf("actionFill" to fill)) { SampleTopBar() }
    }
    SettingSection(
        "topBar",
        "actionGroup",
        hint = "With tonal actions: a primary one too, one alone, then the first pressed, focused and disabled.",
        with = tonal,
    ) {
        Column {
            SampleTopBar(barActions + addAction)
            SampleTopBar(barActions.take(1))
            DSForcedItem(0, DSInteractionState.pressed) { SampleTopBar() }
            DSForcedItem(0, DSInteractionState.focused) { SampleTopBar() }
            SampleTopBar(firstDisabled)
        }
    }
    listOf("separate", "joined").forEach { group ->
        SettingSection("topBar", "actionStroke", hint = "With $group tonal actions.", with = tonal + ("actionGroup" to group)) {
            SampleTopBar()
        }
    }
    listOf("separate", "joined").forEach { group ->
        SettingSection(
            "topBar",
            "actionMaterial",
            hint = "With $group tonal actions, then the first disabled.",
            with = tonal + ("actionGroup" to group),
        ) {
            Column {
                SampleTopBar(barActions + addAction)
                SampleTopBar(firstDisabled)
            }
        }
    }
    SettingSection("topBar", "searchFill") { SearchTopBar("", below = { KindsOfPlace() }) }
    SettingSection("topBar", "backGlyph") { SampleTopBar() }
    SettingSection("topBar", "textGap", values = listOf("none", "xs", "sm")) { DSTopBar("Harbour walk", subtitle = "Playing next") }
    SettingSection("topBar", "subtitleColor") { DSTopBar("Harbour walk", subtitle = "Playing next") }
    listOf("actionGap", "leadingGap").forEach { key -> SettingSection("topBar", key) { SampleTopBar() } }
    SettingSection("topBar", "topGap", values = listOf("none", "sm", "lg")) { SampleTopBar() }
    SettingSection("topBar", "belowFoot", values = listOf("none", "sm", "lg")) {
        DSTopBar("Weekend trip", below = { SampleTabs(DSTabsWidth.fill) })
    }
}

/** `titleAction`, `subtitleLeading`, `subtitleTrailing` and `divider`. */
@Composable
private fun TitlesWithMore() {
    DSTopBarDivider.entries.forEach { divider ->
        WideSpecimen("divider: ${divider.name}") { BarWithSlots(divider = divider) }
    }
    WideSpecimen("too long for its line") { BarWithSlots("Harbour walk with the lighthouse", "From the old harbour to the ferry") }
    WideSpecimen("no subtitle") { BarWithSlots(subtitle = null) }
    WideSpecimen("titleOpen: press the title") {
        var open by remember { mutableStateOf(true) }
        DSTopBar("Harbour walk", actions = barActions, titleAction = { open = !open }, titleOpen = open)
    }
    WideSpecimen("titleContent") {
        DSTopBar(
            title = null,
            leading = DSTopBarLeading.back,
            leadingLabel = "Back",
            actions = barActions,
            titleContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm), verticalAlignment = Alignment.CenterVertically) {
                    DSAvatar("WT")
                    DSText("Weekend trip", role = DSTextRole.label, isHeading = true)
                }
            },
        )
    }
}

@Composable
private fun BarWithSlots(
    title: String = "Harbour walk",
    subtitle: String? = "Three stops",
    divider: DSTopBarDivider = DSTopBarDivider.style,
) = DSTopBar(
    title,
    subtitle = subtitle,
    leading = DSTopBarLeading.back,
    leadingLabel = "Back",
    actions = barActions,
    titleAction = {},
    subtitleLeading = { DSBadge(tone = DSBadgeTone.accent, accessibilityLabel = "New") },
    subtitleTrailing = { DSText("Open", tone = DSTextTone.muted) },
    divider = divider,
)

@Composable
private fun TitleSettings() {
    listOf("titleTarget", "subtitleKeeps").forEach { key ->
        SettingSection("topBar", key) { BarWithSlots("Harbour walk with the lighthouse", "From the old harbour to the ferry") }
    }
    SettingSection("topBar", "rowHeight") { BarWithSlots() }
    SettingSection("topBar", "overflow") {
        DSTopBar("Harbour walk with the lighthouse", actions = listOf(DSBarButton("Filter", leadingIcon = DSGlyph.filter) {}))
    }
}

private val addAction = DSBarAction(DSGlyph.plus, "Add", DSIconButtonEmphasis.primary) {}

@Composable
private fun TabBarSettings() {
    SettingSection("tabBar", "fill", hint = "Docked, over a screen.", with = mapOf("container" to "docked"), overAPage = true) {
        BarOnAScreen()
    }
    SettingSection("tabBar", "material") { SampleTabBar() }
    SettingSection("tabBar", "material", hint = "Docked, over a screen.", with = mapOf("container" to "docked"), overAPage = true) {
        BarOnAScreen()
    }
    listOf("selectedGlyph", "glyphSize", "restColor", "restWeight", "itemPlace", "badgeTone").forEach { key ->
        SettingSection("tabBar", key) { SampleTabBar() }
    }
    SettingSection("tabBar", "height", values = listOf("controlLg", "row")) { SampleTabBar() }
    SettingSection("tabBar", "restText", values = listOf("same", "caption", "micro"), with = mapOf("text" to "label")) { SampleTabBar() }
    SettingSection("tabBar", "selectedGlyphColor", with = mapOf("selectedColor" to "text", "indicator" to "none")) { SampleTabBar() }
    val floating = mapOf("container" to "floating")
    SettingSection("tabBar", "behind", hint = "Floating, with a round button.", with = floating, overAPage = true) { BarOnAScreen(true) }
    SettingSection("tabBar", "inset", hint = "Floating, with a round button.", listOf("sm", "screen", "xxl"), floating, overAPage = true) {
        BarOnAScreen(true)
    }
    SettingSection("tabBar", "besideGap", hint = "Floating, with a round button.", listOf("xs", "sm", "lg"), floating, overAPage = true) {
        BarOnAScreen(true)
    }
}

/** The bar where it belongs, with a page to scroll under it. */
@Composable
private fun BarOnAScreen(withButton: Boolean = false) =
    ChromeFrame(height = 300.dp, page = {}) {
        DSScreenScaffold(
            bottomBar = { SampleTabBar() },
            besideBar = if (withButton) ({ DSFloatingActionButton(DSGlyph.plus, "New note", {}) }) else null,
        ) { repeat(3) { SampleRows() } }
    }

@Composable
private fun ToolbarSettings() {
    SettingSection("toolbar", "material") { DSToolbar(edits, accessibilityLabel = "Page actions") }
    SettingSection("toolbar", "material", hint = "Over a screen.", overAPage = true) {
        ChromeFrame(height = 300.dp, page = {}) {
            DSScreenScaffold(bottomBar = { DSToolbar(edits, accessibilityLabel = "Page actions") }) { repeat(3) { SampleRows() } }
        }
    }
}

@Composable
private fun DockSettings() {
    listOf("material", "fill", "labels", "width").forEach { key -> SettingSection("floatingDock", key) { SampleDock() } }
    SettingSection(
        "floatingDock",
        "width",
        hint = "In a scaffold, with labels.",
        with = mapOf("labels" to "below", "fill" to "primary"),
        overAPage = true,
    ) {
        ChromeFrame(height = 300.dp, page = {}) { DSScreenScaffold(floatingCenter = { SampleDock() }) { repeat(3) { SampleRows() } } }
    }
}

@Composable
private fun SampleDock() = DSFloatingDock(dockActions, accessibilityLabel = "Quick actions")

@Composable
private fun SampleTabs(
    width: DSTabsWidth,
    start: Int = 0,
    disabled: Boolean = false,
) {
    var selected by rememberSaveable { mutableIntStateOf(start) }
    val items =
        listOf("Overview", "Route", "Packing", "Budget", "Photos", "Notes")
            .take(if (width == DSTabsWidth.fill) 3 else 6)
            .mapIndexed { index, label -> DSTabsItem(label, enabled = !(disabled && index == 1)) }
    DSTabs(items, selected, { selected = it }, width = width, accessibilityLabel = "Trip")
}

@Composable
private fun TabSettings() {
    val line = mapOf("indicator" to "underline")
    SettingSection("tabs", "indicator") { SampleTabs(DSTabsWidth.scroll) }
    SettingSection("tabs", "indicatorWidth", with = line) { MarkedTabs() }
    SettingSection("tabs", "edge", with = line) { SampleTabs(DSTabsWidth.scroll) }
    listOf("underline", "pill").forEach { indicator ->
        SettingSection("tabs", "itemHeight", hint = "With $indicator.", with = mapOf("indicator" to indicator)) {
            SampleTabs(DSTabsWidth.scroll)
        }
    }
    val pill = mapOf("indicator" to "pill", "selectedColor" to "text")
    SettingSection("tabs", "pillFill", with = pill) { SampleTabs(DSTabsWidth.scroll) }
    SettingSection("tabs", "pillRadius", values = listOf("sm", "lg", "full"), with = pill) { SampleTabs(DSTabsWidth.scroll) }
}

@Composable
private fun MarkedTabs() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val items = listOf(DSTabsItem("Planned", trailingIcon = DSGlyph.filter), DSTabsItem("Walked"), DSTabsItem("Wished for"))
    DSTabs(items, selected, { selected = it }, accessibilityLabel = "Walks")
}

@Composable
private fun TabExtras() {
    Block("trailingIcon") { MarkedTabs() }
    TabsWithPanels()
}

@Composable
private fun DottedTabBar() =
    Block("badge") {
        WideSpecimen("a count and a dot") {
            var selected by rememberSaveable { mutableIntStateOf(0) }
            val items = places.toMutableList()
            items[2] = DSTabBarItem(DSGlyph.calendar, "Plans", accessibilityLabel = "Plans, new", dot = true)
            DSTabBar(items, selected, { selected = it })
        }
        WideSpecimen("99+ on every item") {
            DSTabBar(places.map { DSTabBarItem(it.glyph, it.label, badge = 120) }, selected = 1, onSelect = {})
        }
    }

@Composable
private fun TabsWithPanels() =
    Block("with panels") {
        var selected by rememberSaveable { mutableIntStateOf(0) }
        val texts = listOf("Harbour, lighthouse, mill.", "Tent, lamp, two flasks.", "Forty for food, twenty for the ferry.")
        DSTabs(
            items = listOf("Route", "Packing", "Budget").map { DSTabsItem(it) },
            selected = selected,
            onSelect = { selected = it },
            width = DSTabsWidth.fill,
        )
        DSText(texts[selected])
    }

@Composable
private fun DockOverAScreen() =
    Block("over a screen") {
        ChromeFrame(height = 300.dp) {
            DSFloatingDock(dockActions, Modifier.align(Alignment.BottomCenter).padding(bottom = DSTheme.space.xl))
        }
    }

private val barActions = listOf(DSBarAction(DSGlyph.search, "Search") {}, DSBarAction(DSGlyph.more, "More") {})

private val firstDisabled = listOf(DSBarAction(DSGlyph.search, "Search", enabled = false) {}) + barActions.drop(1)

@Composable
private fun SampleTopBar(actions: List<DSBarAction> = barActions) {
    DSTopBar("Weekend trip", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = actions)
}

private val places =
    listOf(
        DSTabBarItem(DSGlyph.home, "Home"),
        DSTabBarItem(DSGlyph.inbox, "Inbox", badge = 3, accessibilityLabel = "Inbox, 3 new"),
        DSTabBarItem(DSGlyph.calendar, "Plans"),
        DSTabBarItem(DSGlyph.user, "Profile"),
    )

@Composable
private fun SampleTabBar(
    labels: DSTabBarLabels = DSTabBarLabels.always,
    start: Int = 0,
) {
    var selected by rememberSaveable { mutableIntStateOf(start) }
    DSTabBar(places, selected, { selected = it }, labels = labels)
}

private val edits =
    listOf(
        DSBarAction(DSGlyph.share, "Share") {},
        DSBarAction(DSGlyph.edit, "Edit") {},
        DSBarAction(DSGlyph.copy, "Copy") {},
        DSBarAction(DSGlyph.bookmark, "Save", enabled = false) {},
        DSBarAction(DSGlyph.trash, "Delete") {},
    )

private val dockActions =
    listOf(
        DSBarAction(DSGlyph.list, "List") {},
        DSBarAction(DSGlyph.search, "Search") {},
        DSBarAction(DSGlyph.plus, "Add", DSIconButtonEmphasis.primary) {},
        DSBarAction(DSGlyph.bell, "Alerts") {},
    )
