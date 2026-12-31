package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components = emptySet<String>()

    val options =
        emptySet<String>()

    val content =
        setOf(
            "listItem.role",
            "splitButton.maxLines",
            "swipeActions.staysOpen",
            "listItem.titleMaxLines",
            "listItem.subtitleMaxLines",
            "splitPane.hint",
            "splitPane.width",
            "splitPane.collapsed",
            "splitPane.stacked",
            "splitPane.dividerRoom",
            "splitPane.locked",
            "menu.placement",
            "contextMenu.at",
            "topBar.titleAction",
            "topBar.subtitleLeading",
            "topBar.subtitleTrailing",
            "topBar.divider",
            "topBar.accessibilityLabel",
        )

    val settings =
        setOf(
            "listItem.disabledPart",
            "listItem.pressPlace",
            "listItem.strokePlace",
            "listItem.measures",
            "button.disabledMix",
            "buttonGroup.pressPlace",
            "splitButton.corners",
            "chips.letterWeight",
            "chips.letterFace",
            "sectionHeader.trackingGrows",
            "swipeActions.letGo",
            "swipeActions.labelFit",
            "swipeActions.press",
            "button.labelAlign",
            "fab.shadowForm",
            "listItem.footerStroke",
            "splitPane.activeOn",
            "splitPane.handleColor",
            "splitPane.handleHover",
            "splitPane.closedHandle",
            "splitPane.grab",
            "splitPane.tap",
            "splitPane.closes",
            "splitPane.closing",
            "splitPane.heardAs",
            "splitPane.handleKeys",
            "menu.subtitleText",
            "menu.subtitleColor",
            "menu.headingText",
            "menu.headingWeight",
            "menu.headingCase",
            "menu.labelCut",
            "menu.width",
            "menu.glyphColumn",
            "menu.dangerColor",
            "menu.disabledLook",
            "menu.press",
            "menu.runs",
            "topBar.actionPress",
            "topBar.titleTarget",
            "topBar.titlePress",
            "topBar.subtitleKeeps",
            "topBar.rowHeight",
            "topBar.overflow",
            "surface.strokePlace",
            "fab.surfaceFill",
            "fab.surfaceLine",
            "fab.press",
            "fab.disabledLook",
        )

    /** New words of a setting that is read already. Whoever draws one moves it to `drawn-words.txt`. */
    val settingValues =
        setOf(
            "iconButton.secondaryFill: wash",
            "inlineNotice.actionOverflow: halves",
            "keyValueRow.inlineOverflow: halves",
            "splitPane.activeColor: accentFill",
            "splitPane.activeColor: onAccentSoft",
            "topBar.actionFill: own",
        )

    /** Colour roles a theme may have that [dev.opencode.designsystem.spec.DSColors] does not name. */
    val colorRoles = setOf("glyphMuted", "glyphFaint", "surfacePressed", "surfaceFloating")

    /** Fields of a style file that are not read. The platform's are those under `android`. */
    val styleFields = setOf("platforms.typography")

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand =
        setOf(
            "platforms.state: pointer",
            "moves: iconButton.enable",
            "moves: chips.press",
            "moves: sectionHeader.press",
            "platforms.state: pressPlace",
            "platforms.state: hoverOverlay",
            "platforms.state: focusOverlay",
            "surface.material: glass",
            "moves: splitPane.pane",
            "moves: fab.press",
        )

    /** Sizes between two steps that no component asks for yet. */
    val between =
        setOf(
            "sectionHeader.ringRadius",
            "listItem.highlightDisabled",
            "listItem.popStrength",
            "buttonGroup.glyph",
            "fab.glassGroundDisabled",
            "chips.emojiText",
            "sectionHeader.padTop",
            "swipeActions.resist",
            "swipeActions.flingAt",
            "swipeActions.dragStart",
            "swipeActions.dragSlope",
            "listItem.wordsEnd",
            "splitPane.least",
            "splitPane.most",
            "splitPane.leastSecond",
            "splitPane.closeAt",
            "splitPane.grip",
            "splitPane.gripHeight",
            "splitPane.targetWidth",
            "splitPane.targetHeight",
            "menu.padX",
            "menu.padY",
            "menu.subtitlePadY",
            "menu.textGap",
            "menu.leastWidth",
            "menu.labelWidth",
            "menu.offset",
            "menu.barInset",
            "menu.windowInset",
            "menu.disabled",
            "menu.headingTracking",
            "topBar.padX",
            "topBar.padY",
            "topBar.least",
            "topBar.titleInset",
            "topBar.leading",
            "topBar.titleMark",
            "topBar.subtitleGap",
            "topBar.subtitleWidth",
            "topBar.actionGlassGround",
            "topBar.actionDisabled",
            "surface.radius",
            "surface.edge",
            "surface.ground",
            "surface.shadow",
            "surface.shadowY",
            "surface.shadowStrength",
            "surface.glassGround",
            "fab.glassGround",
            "fab.sizeSmall",
            "fab.padX",
            "fab.gap",
            "fab.glyph",
            "fab.shadow",
            "fab.shadowY",
            "fab.shadowStrength",
            "fab.disabled",
        )

    /** What has looks and does not take one yet. */
    val looks = emptySet<String>()

    /** What has looks that only a style names, and does not take one yet. */
    val looksOfAStyle = emptySet<String>()

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
