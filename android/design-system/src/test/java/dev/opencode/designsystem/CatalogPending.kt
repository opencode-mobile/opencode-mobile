package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components =
        emptySet<String>()

    val options =
        setOf(
            "textInput.kind: url",
            "textInput.kind: username",
            "textInput.kind: filter",
            "textInput.submit: auto",
            "textInput.submit: next",
            "textInput.submit: done",
            "textInput.submit: go",
            "bottomSheet.detent: compact",
            "bottomSheet.grows: none",
            "bottomSheet.grows: full",
            "bottomSheet.keyboard: auto",
            "bottomSheet.keyboard: dismiss",
            "bottomSheet.keyboard: keep",
            "bottomSheet.keyboard: expand",
            "modal.kind: page",
            "modal.kind: centered",
        )

    val content =
        setOf(
            "searchField.submit",
            "contextMenu.opens",
            "splitPane.overflow",
            "textInput.maxLength",
            "textInput.onSubmit",
            "textInput.onFocusChange",
            "textInput.onEscape",
            "textArea.minLines",
            "textArea.maxLines",
            "textArea.maxLength",
            "textArea.onFocusChange",
            "textArea.onReturn",
            "textArea.onEscape",
            "searchField.busy",
            "searchField.busyLabel",
            "searchField.onSubmit",
            "searchField.onFocusChange",
            "searchField.onEscape",
            "formField.count",
            "snackbar.detail",
            "snackbar.actionContent",
            "snackbar.onHeightChange",
            "bottomSheet.top",
            "bottomSheet.titleContent",
            "bottomSheet.titleMaxLines",
            "bottomSheet.growLabel",
            "bottomSheet.shrinkLabel",
            "bottomSheet.onStopChange",
            "dialog.content",
            "dialog.dismissOutside",
            "modal.accessibilityLabel",
            "modal.dismissOutside",
        )

    val settings =
        setOf(
            "snackbar.shadowForm",
            "dialog.shadowForm",
            "dialog.actionSize",
            "bottomSheet.compactOf",
            "bottomSheet.footRoom",
            "listItem.selectedFill",
            "listItem.subtitleColor",
            "listItem.disabledSubtitle",
            "textInput.caretColor",
            "textInput.areaPlaceholder",
            "searchField.clearRoom",
            "searchField.clearFocus",
            "formField.countColor",
            "formField.countDigits",
            "menu.separatorStroke",
            "menu.tallest",
            "menu.noRoom",
            "menu.strokePlace",
            "menu.countDigits",
            "menu.trackingGrows",
            "menu.itemRadius",
            "contextMenu.held",
            "surface.shadowForm",
            "topBar.ruleReach",
            "topBar.windowControls",
            "splitPane.handlePress",
            "textInput.errorStroke",
            "textInput.strokePlace",
            "searchField.strokePlace",
            "searchField.markColor",
            "searchField.clearColor",
            "searchField.clearCross",
            "formField.errorMark",
            "snackbar.toneShows",
            "snackbar.width",
            "snackbar.text",
            "snackbar.detailText",
            "snackbar.actionOverflow",
            "snackbar.queue",
            "snackbar.hold",
            "snackbar.tap",
            "snackbar.announce",
            "snackbar.travel",
            "bottomSheet.fill",
            "bottomSheet.footRadius",
            "bottomSheet.headGroup",
            "bottomSheet.letGo",
            "bottomSheet.wide",
            "bottomSheet.travel",
            "dialog.bodyText",
            "dialog.actionsWidth",
            "dialog.firstFocus",
            "dialog.tooTall",
            "dialog.travel",
        )

    /** New words of a setting that is read already. Whoever draws one moves it to `drawn-words.txt`. */
    val settingValues =
        setOf(
            "iconButton.secondaryFill: wash",
            "inlineNotice.actionOverflow: halves",
            "keyValueRow.inlineOverflow: halves",
            "listItem.selected: none",
            "snackbar.fill: raised",
            "bottomSheet.foot: window",
        )

    /** Colour roles a theme may have that [dev.opencode.designsystem.spec.DSColors] does not name. */
    val colorRoles =
        setOf(
            "glyphMuted",
            "glyphFaint",
            "surfacePressed",
            "surfaceFloating",
        )

    /** Fields of a style file that are not read. The platform's are those under `android`. */
    val styleFields =
        emptySet<String>()

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand =
        setOf(
            "moves: bottomSheet.resize",
            "moves: textInput.focus",
            "moves: menu.enter",
            "moves: menu.leave",
            "moves: snackbar.enter",
            "moves: snackbar.leave",
            "moves: bottomSheet.enter",
            "moves: bottomSheet.leave",
            "moves: bottomSheet.settle",
            "moves: dialog.enter",
            "moves: dialog.leave",
            "moves: modal.enter",
            "moves: modal.leave",
        )

    /** Sizes between two steps that no component asks for yet. */
    val between =
        setOf(
            "snackbar.inset",
            "snackbar.textGap",
            "snackbar.actionPadX",
            "dialog.scrim",
            "dialog.rise",
            "dialog.riseOut",
            "bottomSheet.topGap",
            "bottomSheet.bodyFoot",
            "bottomSheet.footLeast",
            "bottomSheet.headHeight",
            "listItem.selectedCorner",
            "listItem.pressSpring",
            "listItem.pressDamping",
            "textInput.areaPadY",
            "searchField.clearGap",
            "searchField.spinner",
            "formField.disabled",
            "menu.endInset",
            "menu.trailingGap",
            "menu.itemInset",
            "topBar.leastBare",
            "textInput.disabled",
            "searchField.mark",
            "searchField.clearGlyph",
            "searchField.clearDisc",
            "searchField.clearPlace",
            "searchField.disabled",
            "formField.gap",
            "listItem.leadingPlace",
            "snackbar.time",
            "snackbar.padX",
            "snackbar.padY",
            "snackbar.padEnd",
            "snackbar.gap",
            "snackbar.height",
            "snackbar.shadow",
            "snackbar.shadowY",
            "snackbar.shadowStrength",
            "bottomSheet.cardWidth",
            "bottomSheet.compactMost",
            "bottomSheet.halfPlus",
            "bottomSheet.headTop",
            "bottomSheet.headBottom",
            "bottomSheet.headGap",
            "bottomSheet.bodyTop",
            "bottomSheet.bodyBottom",
            "bottomSheet.footTop",
            "bottomSheet.under",
            "bottomSheet.wideInset",
            "dialog.width",
            "dialog.inset",
            "dialog.pad",
            "dialog.partGap",
            "dialog.buttonGap",
            "dialog.shadow",
            "dialog.shadowY",
            "dialog.shadowStrength",
            "modal.width",
            "modal.cardRadius",
            "modal.pad",
            "modal.padTop",
            "modal.corner",
        )

    /** What has looks and does not take one yet. */
    val looks =
        emptySet<String>()

    /** What has looks that only a style names, and does not take one yet. */
    val looksOfAStyle =
        emptySet<String>()

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
