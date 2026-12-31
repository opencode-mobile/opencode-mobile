package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components = emptySet<String>()

    val options =
        setOf(
            "button.emphasis: accent",
            "button.shape: auto",
            "button.shape: pill",
            "iconButton.emphasis: accent",
            "iconButton.shape: auto",
            "iconButton.shape: circle",
            "iconButton.shape: square",
            "sectionHeader.emphasis: default",
            "sectionHeader.emphasis: quiet",
            "sectionHeader.inset: page",
            "sectionHeader.inset: none",
            "featureItem.tone: neutral",
            "featureItem.tone: success",
            "charts.kind: strip",
            "charts.tone: auto",
            "charts.tone: accent",
            "charts.tone: success",
            "charts.tone: warning",
            "charts.tone: danger",
            "meter.layout: stacked",
            "meter.layout: row",
            "meter.tone: info",
            "codeSnippet.copy: button",
            "codeSnippet.copy: none",
            "codeSnippet.lines: scroll",
            "codeSnippet.lines: wrap",
            "progressRing.kind: determinate",
            "progressRing.kind: indeterminate",
            "progressRing.tone: accent",
            "progressRing.tone: text",
            "progressRing.tone: muted",
            "progressRing.tone: success",
            "progressRing.tone: warning",
            "progressRing.tone: danger",
            "bottomFade.strength: full",
            "bottomFade.strength: part",
        )

    val content =
        setOf(
            "button.maxLines",
            "button.minScale",
            "button.longPress",
            "iconButton.letters",
            "iconButton.longPress",
            "actionTile.labelMaxLines",
            "actionTile.badge",
            "actionTile.accessibilityLabel",
            "slider.stepLabels",
            "slider.defaultStep",
            "sectionHeader.value",
            "sectionHeader.pressable",
            "sectionHeader.detail",
            "sectionHeader.maxLines",
            "sectionHeader.titleCut",
            "sectionHeader.accessibilityLabel",
            "treeRow.leading",
            "treeRow.subtitle",
            "treeRow.titleMaxLines",
            "treeRow.titleCut",
            "treeRow.subtitleMaxLines",
            "treeRow.subtitleCut",
            "treeRow.dimmed",
            "treeRow.tag",
            "treeRow.tagContent",
            "treeRow.loadingLabel",
            "featureItem.textDirection",
            "selectableCard.preview",
            "selectableCard.tag",
            "selectableCard.tagTone",
            "selectableCard.tagContent",
            "selectableCard.titleMaxLines",
            "selectableCard.bodyMaxLines",
            "selectableCard.accessibilityLabel",
            "statTile.detail",
            "statTile.labelMaxLines",
            "statTile.valueMaxLines",
            "statTile.detailMaxLines",
            "statTile.minScale",
            "charts.gaps",
            "codeSnippet.runs",
            "codeSnippet.codeColors",
            "progressRing.diameter",
            "progressRing.decorative",
            "readableColumn.maxWidth",
            "flowLayout.gap",
            "flowLayout.lineGap",
            "grid.minItemWidth",
            "grid.minColumns",
            "grid.maxColumns",
            "bottomFade.height",
        )

    val settings =
        setOf(
            "button.press",
            "button.disabledLook",
            "button.disabledLine",
            "button.lineColor",
            "button.labelCut",
            "iconButton.squareRadius",
            "iconButton.lettersText",
            "iconButton.dangerFill",
            "link.weight",
            "link.press",
            "link.disabledLook",
            "actionTile.labelText",
            "actionTile.press",
            "actionTile.disabledLook",
            "actionTile.disabledColor",
            "slider.trackEnds",
            "slider.thumbFill",
            "slider.tick",
            "slider.tickPassed",
            "slider.defaultMark",
            "sectionHeader.quietText",
            "sectionHeader.detailColor",
            "sectionHeader.actionText",
            "sectionHeader.actionPress",
            "treeRow.subtitleText",
            "treeRow.subtitleColor",
            "treeRow.chevronColor",
            "treeRow.glyphColor",
            "treeRow.press",
            "featureItem.bodyColor",
            "selectableCard.mark",
            "selectableCard.ringColor",
            "selectableCard.titleText",
            "selectableCard.bodyText",
            "selectableCard.bodyColor",
            "selectableCard.gap",
            "selectableCard.previewPlace",
            "selectableCard.tagGap",
            "selectableCard.press",
            "statTile.gap",
            "statTile.labelColor",
            "statTile.detailText",
            "charts.range",
            "charts.gapWidth",
            "charts.barWidth",
            "charts.baseline",
            "charts.zero",
            "charts.highColor",
            "meter.rowText",
            "meter.rowSplit",
        )

    /** New words of a setting that is read already. Whoever draws one moves it to `drawn-words.txt`. */
    val settingValues =
        setOf(
            "slider.color: text",
            "slider.trackColor: borderSoft",
            "treeRow.selected: surface",
            "featureItem.iconContainer: surface",
            "selectableCard.selected: wash",
            "charts.area: fade",
            "meter.trackColor: borderSoft",
            "meter.trackColor: surface",
            "codeSnippet.fill: quiet",
            "progressRing.trackColor: tint",
        )

    /** Colour roles a theme may have that [dev.opencode.designsystem.spec.DSColors] does not name. */
    val colorRoles = setOf("glyphMuted", "glyphFaint", "surfacePressed")

    /** Fields of a style file that are not read. The platform's are those under `android`. */
    val styleFields = emptySet<String>()

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand =
        setOf(
            "featureItem.iconContainer: surface, tinted in the tone success",
            "treeRow.states: loading",
            "charts: a point's tone, and one that was not measured",
            "charts: bars that are all zero are a line at the foot",
        )

    /** Sizes between two steps that no component asks for yet. */
    val between =
        setOf(
            "button.padX",
            "button.padY",
            "button.pillPadX",
            "button.pillWidth",
            "button.accentOff",
            "button.pressFade",
            "button.pressScale",
            "button.hold",
            "iconButton.glyph",
            "iconButton.letters",
            "actionTile.padX",
            "actionTile.padTop",
            "actionTile.padBottom",
            "actionTile.minHeight",
            "actionTile.disabled",
            "actionTile.pressScale",
            "slider.track",
            "slider.tick",
            "slider.tickDefault",
            "slider.shadow",
            "slider.shadowStrength",
            "sectionHeader.words",
            "sectionHeader.tracking",
            "treeRow.radius",
            "treeRow.gap",
            "treeRow.chevronGap",
            "treeRow.height",
            "treeRow.heightTwo",
            "treeRow.padStart",
            "treeRow.padEnd",
            "treeRow.padY",
            "treeRow.icon",
            "treeRow.spinner",
            "treeRow.dimmed",
            "featureItem.box",
            "featureItem.gap",
            "card.padX",
            "card.padY",
            "card.slotGap",
            "selectableCard.radius",
            "selectableCard.minHeight",
            "selectableCard.previewGap",
            "selectableCard.check",
            "selectableCard.disabled",
            "statTile.padX",
            "statTile.padY",
            "charts.stroke",
            "charts.dot",
            "charts.inset",
            "charts.fade",
            "charts.barCorner",
            "charts.stripCorner",
            "charts.highSize",
            "meter.track",
            "meter.gap",
            "meter.labelWidth",
            "meter.least",
            "codeSnippet.padX",
            "codeSnippet.padY",
            "progressRing.inset",
            "progressRing.fill",
            "grid.gap",
        )

    /** What has looks and does not take one yet. */
    val looks = emptySet<String>()

    /** What has looks that only a style names, and does not take one yet. */
    val looksOfAStyle = setOf("selectableCard", "codeSnippet")

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
