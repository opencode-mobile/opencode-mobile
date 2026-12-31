/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = []
    static let options: Set<String> = [
        "textInput.kind: url", "textInput.kind: username", "textInput.kind: filter", "textInput.submit: auto", "textInput.submit: next", "textInput.submit: done", "textInput.submit: go",
        "bottomSheet.detent: compact", "bottomSheet.grows: none", "bottomSheet.grows: full", "bottomSheet.keyboard: auto", "bottomSheet.keyboard: dismiss", "bottomSheet.keyboard: keep", "bottomSheet.keyboard: expand",
        "modal.kind: page", "modal.kind: centered",
        "splitButton.emphasis: accent", "splitButton.size: medium", "splitButton.size: regular",
        "button.emphasis: accent", "button.shape: auto", "button.shape: pill",
        "iconButton.emphasis: accent", "iconButton.shape: auto", "iconButton.shape: circle", "iconButton.shape: square",
        "sectionHeader.emphasis: default", "sectionHeader.emphasis: quiet", "sectionHeader.inset: none", "sectionHeader.inset: page",
    ]
    static let content: Set<String> = [
        "searchField.submit",
        "contextMenu.opens", "splitPane.overflow",
        "listItem.role", "splitButton.maxLines", "swipeActions.staysOpen",
        "listItem.titleMaxLines", "listItem.subtitleMaxLines",
        "textInput.maxLength", "textInput.onSubmit", "textInput.onFocusChange", "textInput.onEscape",
        "textArea.minLines", "textArea.maxLines", "textArea.maxLength", "textArea.onFocusChange", "textArea.onReturn", "textArea.onEscape",
        "searchField.busy", "searchField.busyLabel", "searchField.onFocusChange", "searchField.onEscape",
        "formField.count",
        "snackbar.detail", "snackbar.actionContent", "snackbar.onHeightChange",
        "bottomSheet.top", "bottomSheet.titleContent", "bottomSheet.titleMaxLines", "bottomSheet.growLabel", "bottomSheet.shrinkLabel", "bottomSheet.onStopChange",
        "dialog.content", "dialog.dismissOutside",
        "modal.accessibilityLabel", "modal.dismissOutside",
        "splitPane.collapsed", "splitPane.dividerRoom", "splitPane.hint", "splitPane.locked", "splitPane.stacked", "splitPane.width",
        "contextMenu.at",
        "menu.placement",
        "topBar.accessibilityLabel", "topBar.divider", "topBar.subtitleLeading", "topBar.subtitleTrailing", "topBar.titleAction",
        "listItem.caption", "listItem.captionMark", "listItem.detailRuns", "listItem.emphasized", "listItem.footer", "listItem.highlight", "listItem.longPress", "listItem.status", "listItem.subtitleContent", "listItem.subtitleRuns", "listItem.titleContent", "listItem.wrap",
        "swipeActions.open",
        "buttonGroup.active", "chips.leadingLetter", "chips.menuOpen", "chips.role", "chips.trailing", "splitButton.longPress", "splitButton.menuLabel", "splitButton.menuOpen",
        "button.longPress", "button.maxLines", "button.minScale", "iconButton.letters", "iconButton.longPress",
        "sectionHeader.accessibilityLabel", "sectionHeader.detail", "sectionHeader.maxLines", "sectionHeader.pressable", "sectionHeader.titleCut", "sectionHeader.value",
    ]
    static let settings: Set<String> = [
        "snackbar.shadowForm", "dialog.shadowForm", "dialog.actionSize", "bottomSheet.compactOf", "bottomSheet.footRoom", "listItem.selectedFill", "listItem.subtitleColor", "listItem.disabledSubtitle", "textInput.caretColor", "textInput.areaPlaceholder", "searchField.clearRoom", "searchField.clearFocus", "formField.countColor", "formField.countDigits",
        "menu.separatorStroke",
        "menu.tallest", "menu.noRoom", "menu.strokePlace", "menu.countDigits", "menu.trackingGrows", "menu.itemRadius", "contextMenu.held", "surface.shadowForm", "topBar.ruleReach", "topBar.windowControls", "splitPane.handlePress",
        "listItem.disabledPart", "listItem.pressPlace", "listItem.strokePlace", "listItem.measures", "button.disabledMix", "buttonGroup.pressPlace", "splitButton.corners", "chips.letterWeight", "chips.letterFace", "sectionHeader.trackingGrows", "swipeActions.letGo", "swipeActions.labelFit", "swipeActions.press",
        "button.labelAlign", "fab.shadowForm",
        "listItem.footerStroke",
        "textInput.errorStroke", "textInput.strokePlace",
        "searchField.strokePlace", "searchField.markColor", "searchField.clearColor", "searchField.clearCross",
        "formField.errorMark",
        "snackbar.toneShows", "snackbar.width", "snackbar.text", "snackbar.detailText", "snackbar.actionOverflow", "snackbar.queue", "snackbar.hold", "snackbar.tap", "snackbar.announce", "snackbar.travel",
        "bottomSheet.fill", "bottomSheet.footRadius", "bottomSheet.headGroup", "bottomSheet.letGo", "bottomSheet.wide", "bottomSheet.travel",
        "dialog.bodyText", "dialog.actionsWidth", "dialog.firstFocus", "dialog.tooTall", "dialog.travel",
        "featureItem.titleWeight", "charts.labelRoom", "selectableCard.titleWeight", "focusRing.place", "slider.defaultMarkColor", "slider.disabledLook", "slider.thumbShadow", "statTile.unitOrder", "meter.unitOrder",
        "inlineNotice.ground",
        "segmentedControl.thumbShadow", "segmentedControl.trackCut",
        "tag.labelCut",
        "splitPane.activeOn", "splitPane.closedHandle", "splitPane.closes", "splitPane.closing", "splitPane.grab", "splitPane.handleColor", "splitPane.handleHover", "splitPane.handleKeys", "splitPane.heardAs", "splitPane.tap",
        "menu.dangerColor", "menu.disabledLook", "menu.glyphColumn", "menu.headingCase", "menu.headingText", "menu.headingWeight", "menu.labelCut", "menu.press", "menu.runs", "menu.subtitleColor", "menu.subtitleText", "menu.width",
        "topBar.actionPress", "topBar.overflow", "topBar.rowHeight", "topBar.subtitleKeeps", "topBar.titlePress", "topBar.titleTarget",
        "surface.strokePlace",
        "listItem.captionColor", "listItem.captionDigits", "listItem.captionMarkColor", "listItem.captionPlace", "listItem.captionText", "listItem.container", "listItem.containerRadius", "listItem.disabledLook", "listItem.press", "listItem.staleColor", "listItem.status", "listItem.statusText", "listItem.subtitleWeight", "listItem.titleWeight",
        "swipeActions.labelColor", "swipeActions.reveal", "swipeActions.shape", "swipeActions.weight",
        "chips.labelColor", "chips.weight", "fab.disabledLook", "fab.press", "fab.surfaceFill", "fab.surfaceLine", "splitButton.halves",
        "button.disabledLine", "button.disabledLook", "button.labelCut", "button.lineColor", "button.press",
        "iconButton.dangerFill", "iconButton.lettersText", "iconButton.squareRadius", "link.disabledLook", "link.press", "link.weight",
        "sectionHeader.actionPress", "sectionHeader.actionText", "sectionHeader.detailColor", "sectionHeader.gap", "sectionHeader.quietText",
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = [
        "listItem.selected: none",
        "iconButton.secondaryFill: wash",
        "snackbar.fill: raised",
        "bottomSheet.foot: window",
        "topBar.actionFill: own",
        "listItem.selected: inset",
        "chips.fill: wash", "chips.selectedFill: wash",
    ]
    /// What has looks and does not take one yet.
    static let looks: Set<String> = ["fab", "link"]
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
        "between: snackbar.inset", "between: snackbar.textGap", "between: snackbar.actionPadX", "between: dialog.scrim", "between: dialog.rise", "between: dialog.riseOut", "between: bottomSheet.topGap", "between: bottomSheet.bodyFoot", "between: bottomSheet.footLeast", "between: bottomSheet.headHeight", "between: listItem.selectedCorner", "between: listItem.pressSpring", "between: listItem.pressDamping", "between: textInput.areaPadY", "between: searchField.clearGap", "between: searchField.spinner", "between: formField.disabled", "moves: bottomSheet.resize", "moves: textInput.focus",
        "platforms.glassRefused: system", "between: menu.endInset", "between: menu.trailingGap", "between: menu.itemInset", "between: topBar.leastBare", "moves: menu.enter", "moves: menu.leave",
        "between: textInput.disabled",
        "between: sectionHeader.ringRadius",
        "platforms.state: pressLeast", "platforms.state: holdHaptic", "between: listItem.highlightDisabled", "between: listItem.popStrength", "between: buttonGroup.glyph", "between: fab.glassGroundDisabled", "between: chips.emojiText", "between: sectionHeader.padTop", "between: swipeActions.resist", "between: swipeActions.flingAt", "between: swipeActions.dragStart", "between: swipeActions.dragSlope", "moves: iconButton.enable", "moves: chips.press", "moves: sectionHeader.press",
        "between: searchField.mark", "between: searchField.clearGlyph", "between: searchField.clearDisc", "between: searchField.clearPlace", "between: searchField.disabled",
        "between: formField.gap",
        "between: listItem.wordsEnd",
        "platforms.glass: system", "platforms.state: focusOffset", "surface.material: glass", "between: fab.glassGround",
        "between: menu.padX", "between: menu.padY", "between: menu.subtitlePadY",
        "between: splitPane.least", "between: splitPane.most", "between: splitPane.leastSecond", "between: splitPane.closeAt",
        "between: splitPane.grip", "between: splitPane.gripHeight", "between: splitPane.targetWidth", "between: splitPane.targetHeight",
        "moves: splitPane.pane",
        "between: menu.textGap", "between: menu.leastWidth", "between: menu.labelWidth", "between: menu.offset",
        "between: menu.barInset", "between: menu.windowInset", "between: menu.disabled", "between: menu.headingTracking",
        "between: surface.radius", "between: surface.edge", "between: surface.ground", "between: surface.shadow", "between: surface.shadowY", "between: surface.shadowStrength", "between: surface.glassGround",
        "moves: button.press", "moves: button.enable", "moves: iconButton.press", "moves: buttonGroup.press",
        "moves: buttonGroup.state", "moves: fab.press", "moves: swipeActions.open",
        "moves: listItem.press", "moves: listItem.pop",
        "moves: listItem.settle", "between: selectableCard.pressScale", "moves: meter.fill",
        "between: listItem.leadingPlace",
        "between: snackbar.time", "between: snackbar.padX", "between: snackbar.padY", "between: snackbar.padEnd", "between: snackbar.gap", "between: snackbar.height", "between: snackbar.shadow", "between: snackbar.shadowY", "between: snackbar.shadowStrength",
        "between: bottomSheet.cardWidth", "between: bottomSheet.compactMost", "between: bottomSheet.halfPlus", "between: bottomSheet.headTop", "between: bottomSheet.headBottom", "between: bottomSheet.headGap", "between: bottomSheet.bodyTop", "between: bottomSheet.bodyBottom", "between: bottomSheet.footTop", "between: bottomSheet.under", "between: bottomSheet.wideInset",
        "between: dialog.width", "between: dialog.inset", "between: dialog.pad", "between: dialog.partGap", "between: dialog.buttonGap", "between: dialog.shadow", "between: dialog.shadowY", "between: dialog.shadowStrength",
        "between: modal.width", "between: modal.cardRadius", "between: modal.pad", "between: modal.padTop", "between: modal.corner",
        "moves: snackbar.enter", "moves: snackbar.leave",
        "moves: bottomSheet.enter", "moves: bottomSheet.leave", "moves: bottomSheet.settle",
        "moves: dialog.enter", "moves: dialog.leave",
        "moves: modal.enter", "moves: modal.leave",
    ]

    /// The options of a variant, or the words of a setting, that are drawn: `drawn(values, of: "badge.kind")`.
    static func drawn(_ values: [String], of name: String) -> [String] {
        values.filter { !options.contains("\(name): \($0)") && !settingValues.contains("\(name): \($0)") }
    }
}
