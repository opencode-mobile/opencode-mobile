/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = []
    static let options: Set<String> = [
        "splitButton.emphasis: accent", "splitButton.size: medium", "splitButton.size: regular",
        "button.emphasis: accent", "button.shape: auto", "button.shape: pill",
        "iconButton.emphasis: accent", "iconButton.shape: auto", "iconButton.shape: circle", "iconButton.shape: square",
        "sectionHeader.emphasis: default", "sectionHeader.emphasis: quiet", "sectionHeader.inset: none", "sectionHeader.inset: page",
        "bottomFade.strength: full", "bottomFade.strength: part",
        "codeSnippet.copy: button", "codeSnippet.copy: none", "codeSnippet.lines: scroll", "codeSnippet.lines: wrap",
        "featureItem.tone: neutral", "featureItem.tone: success",
        "meter.layout: row", "meter.layout: stacked", "meter.tone: info",
        "progressRing.kind: determinate", "progressRing.kind: indeterminate", "progressRing.tone: accent", "progressRing.tone: danger", "progressRing.tone: muted", "progressRing.tone: success", "progressRing.tone: text", "progressRing.tone: warning",
    ]
    static let content: Set<String> = [
        "contextMenu.opens", "splitPane.overflow",
        "listItem.role", "splitButton.maxLines", "swipeActions.staysOpen",
        "listItem.titleMaxLines", "listItem.subtitleMaxLines",
        "splitPane.collapsed", "splitPane.dividerRoom", "splitPane.hint", "splitPane.locked", "splitPane.stacked", "splitPane.width",
        "contextMenu.at",
        "menu.placement",
        "topBar.accessibilityLabel", "topBar.divider", "topBar.subtitleLeading", "topBar.subtitleTrailing", "topBar.titleAction",
        "listItem.caption", "listItem.captionMark", "listItem.detailRuns", "listItem.emphasized", "listItem.footer", "listItem.highlight", "listItem.longPress", "listItem.status", "listItem.subtitleContent", "listItem.subtitleRuns", "listItem.titleContent", "listItem.wrap",
        "swipeActions.open",
        "buttonGroup.active", "chips.leadingLetter", "chips.menuOpen", "chips.role", "chips.trailing", "splitButton.longPress", "splitButton.menuLabel", "splitButton.menuOpen",
        "button.longPress", "button.maxLines", "button.minScale", "iconButton.letters", "iconButton.longPress",
        "sectionHeader.accessibilityLabel", "sectionHeader.detail", "sectionHeader.maxLines", "sectionHeader.pressable", "sectionHeader.titleCut", "sectionHeader.value",
        "actionTile.accessibilityLabel", "actionTile.badge", "actionTile.labelMaxLines",
        "bottomFade.height",
        "codeSnippet.codeColors", "codeSnippet.runs",
        "featureItem.textDirection",
        "flowLayout.gap", "flowLayout.lineGap",
        "grid.maxColumns", "grid.minColumns", "grid.minItemWidth",
        "progressRing.decorative", "progressRing.diameter",
        "readableColumn.maxWidth",
        "selectableCard.accessibilityLabel", "selectableCard.bodyMaxLines", "selectableCard.preview", "selectableCard.tag", "selectableCard.tagContent", "selectableCard.tagTone", "selectableCard.titleMaxLines",
        "statTile.detail", "statTile.detailMaxLines", "statTile.labelMaxLines", "statTile.minScale", "statTile.valueMaxLines",
    ]
    static let settings: Set<String> = [
        "menu.separatorStroke",
        "menu.tallest", "menu.noRoom", "menu.strokePlace", "menu.countDigits", "menu.trackingGrows", "menu.itemRadius", "contextMenu.held", "surface.shadowForm", "topBar.ruleReach", "topBar.windowControls", "splitPane.handlePress",
        "listItem.disabledPart", "listItem.pressPlace", "listItem.strokePlace", "listItem.measures", "button.disabledMix", "buttonGroup.pressPlace", "splitButton.corners", "chips.letterWeight", "chips.letterFace", "sectionHeader.trackingGrows", "swipeActions.letGo", "swipeActions.labelFit", "swipeActions.press",
        "button.labelAlign", "fab.shadowForm",
        "listItem.footerStroke",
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
        "selectableCard.press",
        "actionTile.disabledColor", "actionTile.disabledLook", "actionTile.labelText", "actionTile.press",
        "featureItem.bodyColor",
        "meter.rowSplit", "meter.rowText",
        "selectableCard.bodyColor", "selectableCard.bodyText", "selectableCard.gap", "selectableCard.mark", "selectableCard.previewPlace", "selectableCard.ringColor", "selectableCard.tagGap", "selectableCard.titleText",
        "statTile.detailText", "statTile.gap", "statTile.labelColor",
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = [
        "iconButton.secondaryFill: wash",
        "topBar.actionFill: own",
        "listItem.selected: inset",
        "chips.fill: wash", "chips.selectedFill: wash",
        "featureItem.iconContainer: surface",
        "progressRing.trackColor: tint",
    ]
    /// What has looks and does not take one yet.
    static let looks: Set<String> = ["fab", "link"]
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
        "platforms.glassRefused: system", "between: menu.endInset", "between: menu.trailingGap", "between: menu.itemInset", "between: topBar.leastBare", "moves: menu.enter", "moves: menu.leave",
        "between: sectionHeader.ringRadius",
        "platforms.state: pressLeast", "platforms.state: holdHaptic", "between: listItem.highlightDisabled", "between: listItem.popStrength", "between: buttonGroup.glyph", "between: fab.glassGroundDisabled", "between: chips.emojiText", "between: sectionHeader.padTop", "between: swipeActions.resist", "between: swipeActions.flingAt", "between: swipeActions.dragStart", "between: swipeActions.dragSlope", "moves: iconButton.enable", "moves: chips.press", "moves: sectionHeader.press",
        "platforms.state: pressPlace", "between: listItem.wordsEnd",
        "platforms.glass: system", "surface.material: glass", "between: fab.glassGround",
        "between: menu.padX", "between: menu.padY", "between: menu.subtitlePadY",
        "between: splitPane.least", "between: splitPane.most", "between: splitPane.leastSecond", "between: splitPane.closeAt",
        "between: splitPane.grip", "between: splitPane.gripHeight", "between: splitPane.targetWidth", "between: splitPane.targetHeight",
        "moves: splitPane.pane",
        "between: menu.textGap", "between: menu.leastWidth", "between: menu.labelWidth", "between: menu.offset",
        "between: menu.barInset", "between: menu.windowInset", "between: menu.disabled", "between: menu.headingTracking",
        "between: surface.radius", "between: surface.edge", "between: surface.ground", "between: surface.shadow", "between: surface.shadowY", "between: surface.shadowStrength", "between: surface.glassGround",
        "moves: button.press", "moves: button.enable", "moves: iconButton.press", "moves: buttonGroup.press",
        "moves: buttonGroup.state", "moves: fab.press", "moves: actionTile.press", "moves: swipeActions.open",
        "moves: listItem.press", "moves: listItem.pop",
        "moves: listItem.settle", "moves: selectableCard.press", "moves: progressRing.fill", "between: selectableCard.pressScale", "moves: meter.fill",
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
