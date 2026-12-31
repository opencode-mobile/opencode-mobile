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
        )

    val content =
        setOf(
            "searchField.submit",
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
        )

    val settings =
        setOf(
            "listItem.selectedFill",
            "listItem.subtitleColor",
            "listItem.disabledSubtitle",
            "textInput.caretColor",
            "textInput.areaPlaceholder",
            "searchField.clearRoom",
            "searchField.clearFocus",
            "formField.countColor",
            "formField.countDigits",
            "textInput.errorStroke",
            "textInput.strokePlace",
            "searchField.strokePlace",
            "searchField.markColor",
            "searchField.clearColor",
            "searchField.clearCross",
            "formField.errorMark",
        )

    /** New words of a setting that is read already. Whoever draws one moves it to `drawn-words.txt`. */
    val settingValues =
        setOf(
            "iconButton.secondaryFill: wash",
            "inlineNotice.actionOverflow: halves",
            "keyValueRow.inlineOverflow: halves",
            "listItem.selected: none",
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
            "moves: textInput.focus",
        )

    /** Sizes between two steps that no component asks for yet. */
    val between =
        setOf(
            "listItem.selectedCorner",
            "listItem.pressSpring",
            "listItem.pressDamping",
            "textInput.areaPadY",
            "searchField.clearGap",
            "searchField.spinner",
            "formField.disabled",
            "textInput.disabled",
            "searchField.mark",
            "searchField.clearGlyph",
            "searchField.clearDisc",
            "searchField.clearPlace",
            "searchField.disabled",
            "formField.gap",
            "listItem.leadingPlace",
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
