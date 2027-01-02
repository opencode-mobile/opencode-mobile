import Foundation
import Testing
@testable import DesignSystemKit

/// What the catalogue lists for a built component is in the package: its variant options as enums, its content as
/// parameters of an initializer and its settings where the component reads them. A failure names what is missing.
struct CatalogCoverageTests {
    private static let built = DSLibrary.shared.catalog.components.filter { !CatalogPending.components.contains($0.id) }

    /// What is missing against what is known to be: both what is new and what is on the list and drawn after all fail.
    private static func expect(_ missing: [String], owed: Set<String>, _ what: Comment) {
        #expect(Set(missing).subtracting(owed).sorted() == [], what)
        #expect(owed.subtracting(missing).sorted() == [], "in CatalogPending, but drawn")
    }

    // MARK: Variants

    @Test func everyVariantOptionIsAnEnumCase() {
        var missing: [String] = [], extra: [String] = []
        for component in Self.built {
            for variant in component.variants {
                let name = "\(component.id).\(variant.id)", values = Self.variants[name] ?? []
                missing += variant.values.filter { !values.contains($0) }.map { "\(name): \($0)" }
                extra += values.filter { !variant.values.contains($0) }.map { "\(name): \($0)" }
            }
        }
        Self.expect(missing, owed: CatalogPending.options, "in the catalogue and not in the package")
        #expect(extra == [], "in the package and not in the catalogue")
    }

    private static func values<Value: RawRepresentable & CaseIterable>(_: Value.Type) -> [String] where Value.RawValue == String {
        Value.allCases.map(\.rawValue)
    }

    private static let variants: [String: [String]] = [
        "text.role": values(DSTextRole.self), "text.tone": values(DSText.Tone.self),
        "icon.size": values(DSIcon.Size.self), "icon.tone": values(DSIcon.Tone.self), "icon.fill": values(DSIcon.Fill.self),
        "surface.level": values(DSSurfaceLevel.self), "surface.corner": values(DSSurfaceCorner.self),
        "divider.axis": values(DSDivider.Axis.self), "divider.inset": values(DSDivider.Inset.self),
        "image.fit": values(DSImage.Fit.self), "image.ratio": values(DSImage.Ratio.self),
        "avatar.size": values(DSAvatar.Size.self), "avatar.content": values(DSAvatar.Content.self), "avatar.badgePlace": values(DSAvatar.BadgePlace.self),
        "avatarGroup.size": values(DSAvatarGroup.Size.self),
        "skeleton.shape": values(DSSkeleton.Shape.self),
        "button.emphasis": values(DSButton.Emphasis.self), "button.size": values(DSButton.Size.self), "button.width": values(DSButton.Width.self),
        "button.words": values(DSButton.Words.self), "button.shape": values(DSButton.Shape.self), "iconButton.shape": values(DSIconButton.Shape.self),
        "iconButton.emphasis": values(DSIconButton.Emphasis.self), "iconButton.size": values(DSIconButton.Size.self),
        "iconButton.label": values(DSIconButton.Label.self), "iconButton.badgePlace": values(DSIconButton.BadgePlace.self),
        "buttonGroup.axis": values(DSButtonGroup.Axis.self), "buttonGroup.distribution": values(DSButtonGroup.Distribution.self),
        "buttonGroup.layout": values(DSButtonGroup.Layout.self),
        "splitButton.emphasis": values(DSSplitButton.Emphasis.self), "splitButton.size": values(DSSplitButton.Size.self),
        "fab.size": values(DSFloatingActionButton.Size.self), "fab.label": values(DSFloatingActionButton.Label.self),
        "fab.width": values(DSFloatingActionButton.Width.self),
        "link.placement": values(DSLink.Placement.self), "link.emphasis": values(DSLink.Emphasis.self),
        "swipeActions.edge": values(DSSwipeActionsEdge.self), "swipeActions.tone": values(DSSwipeActionsTone.self),
        "actionTile.layout": values(DSActionTile.Layout.self),
        "textInput.kind": values(DSTextInput.Kind.self), "textInput.adornment": values(DSTextInput.Adornment.self),
        "textArea.growth": values(DSTextArea.Growth.self),
        "searchField.tone": values(DSSearchField.Tone.self), "searchField.icon": values(DSSearchField.Icon.self),
        "formField.requirement": values(DSFormFieldRequirement.self),
        "radioGroup.axis": values(DSRadioGroupAxis.self),
        "segmentedControl.width": values(DSSegmentedControlWidth.self), "segmentedControl.content": values(DSSegmentedControlContent.self),
        "slider.kind": values(DSSlider.Kind.self),
        "fieldGroup.rail": values(DSFieldGroupRail.self),
        "codeInput.length": values(DSCodeInput.Length.self), "codeInput.kind": values(DSCodeInput.Kind.self),
        "picker.kind": values(DSPickerKind.self),
        "select.shape": values(DSSelectShape.self), "dateTimePicker.kind": values(DSDateAndTimePicker.Kind.self),
        "chips.selection": values(DSChipsSelection.self), "chips.layout": values(DSChipsLayout.self), "chips.size": values(DSChipsSize.self),
        "listItem.lines": values(DSListItemLines.self), "listItem.leading": values(DSListItemLeading.self),
        "listItem.trailing": values(DSListItemTrailing.self), "listItem.leadingSize": values(DSListItemLeadingSize.self),
        "listItem.tone": values(DSListItemTone.self), "listItem.toneOf": values(DSListItemToneOf.self),
        "sectionHeader.action": values(DSSectionHeader.Action.self), "sectionHeader.emphasis": values(DSSectionHeader.Emphasis.self), "sectionHeader.inset": values(DSSectionHeader.Inset.self),
        "keyValueRow.layout": values(DSKeyValueRow.Layout.self),
        "accordion.group": values(DSAccordion.Group.self),
        "featureItem.layout": values(DSFeatureItem.Layout.self), "featureItem.tone": values(DSFeatureItem.Tone.self),
        "stepList.axis": values(DSStepList.Axis.self),
        "table.density": values(DSTableDensity.self), "treeRow.kind": values(DSTreeRow.Kind.self),
        "reorderableList.handleSide": values(DSReorderableListHandleSide.self), "charts.kind": values(DSCharts.Kind.self), "charts.tone": values(DSCharts.Tone.self),
        "card.emphasis": values(DSCardEmphasis.self), "card.media": values(DSCardMedia.self),
        "tag.tone": values(DSTag.Tone.self),
        "badge.kind": values(DSBadge.Kind.self), "badge.tone": values(DSBadge.Tone.self),
        "statTile.trend": values(DSStatTile.Trend.self),
        "meter.kind": values(DSMeter.Kind.self), "meter.tone": values(DSMeter.Tone.self), "meter.layout": values(DSMeter.Layout.self),
        "mediaTile.shape": values(DSMediaTile.Shape.self), "mediaTile.align": values(DSMediaTile.Align.self),
        "mediaTile.badgePlace": values(DSMediaTile.BadgePlace.self),
        "carousel.kind": values(DSCarouselKind.self), "carousel.heights": values(DSCarouselHeights.self),
        "codeSnippet.kind": values(DSCodeSnippet.Kind.self), "codeSnippet.copy": values(DSCodeSnippet.Copy.self), "codeSnippet.lines": values(DSCodeSnippet.Lines.self),
        "chatMessage.kind": values(DSChatMessageKind.self), "chatMessage.group": values(DSChatMessageGroup.self),
        "chatThread.start": values(DSChatThreadStart.self), "clampedContent.height": values(DSClampedContentHeight.self),
        "screenScaffold.washReach": values(DSScreenScaffoldWashReach.self), "screenScaffold.startPlace": values(DSScreenScaffoldStartPlace.self),
        "screenScaffold.floatingEdge": values(DSScreenScaffoldFloatingEdge.self),
        "mediaHeader.height": values(DSMediaHeaderHeight.self), "mediaHeader.titlePlace": values(DSMediaHeaderTitlePlace.self),
        "pageSection.ground": values(DSPageSectionGround.self), "carousel.indicator": values(DSCarouselIndicator.self),
        "pictureOverlay.mode": values(DSPictureOverlayMode.self), "pictureOverlay.wordsPlace": values(DSPictureOverlayWordsPlace.self),
        "spinner.size": values(DSSpinner.Size.self), "spinner.tone": values(DSSpinner.Tone.self),
        "progressBar.kind": values(DSProgressBar.Kind.self), "progressBar.tone": values(DSProgressBar.Tone.self),
        "progressRing.size": values(DSProgressRing.Size.self), "progressRing.kind": values(DSProgressRing.Kind.self), "progressRing.tone": values(DSProgressRing.Tone.self),
        "tag.size": values(DSTag.Size.self),
        "inlineNotice.tone": values(DSMessageTone.self), "inlineNotice.action": values(DSInlineNotice.Action.self),
        "inlineNotice.emphasis": values(DSInlineNotice.Emphasis.self),
        "banner.tone": values(DSMessageTone.self), "banner.action": values(DSBanner.Action.self),
        "snackbar.tone": values(DSSnackbar.Tone.self), "snackbar.action": values(DSSnackbar.Action.self),
        "emptyState.kind": values(DSEmptyState.Kind.self),
        "statusLabel.tone": values(DSStatusLabel.Tone.self),
        "topBar.size": values(DSTopBar.Size.self), "topBar.leading": values(DSTopBar.Leading.self),
        "pageHeader.size": values(DSPageHeaderSize.self), "pageHeader.icon": values(DSPageHeaderIcon.self),
        "tabBar.labels": values(DSTabBarLabels.self), "tabs.width": values(DSTabsWidth.self),
        "navigationRail.width": values(DSNavigationRailWidth.self),
        "toolbar.placement": values(DSToolbar.Placement.self),
        "bottomSheet.detent": values(DSBottomSheetDetent.self), "bottomSheet.edge": values(DSBottomSheetEdge.self), "dialog.kind": values(DSDialog.Kind.self),
        "modal.leading": values(DSModalLeading.self),
        "popover.edge": values(DSPopoverEdge.self), "popover.align": values(DSPopoverAlign.self),
        "menu.item": values(DSMenu.Item.Variant.self), "tooltip.edge": values(DSTooltip.Edge.self),
        "screenScaffold.placement": values(DSScreenScaffoldPlacement.self),
        "edgeToEdge.kind": values(DSEdgeToEdgeKind.self), "edgeToEdge.flush": values(DSEdgeToEdgeFlush.self),
        "readableColumn.width": values(DSReadableColumnWidth.self), "grid.columns": values(DSGridColumns.self),
        "bottomFade.strength": values(DSBottomFade.Strength.self),
        "splitRow.align": values(DSSplitRowAlign.self), "splitRow.glyphEdge": values(DSSplitRowGlyphEdge.self),
        "splitRow.startGap": values(DSSplitRowGap.self), "splitRow.endGap": values(DSSplitRowGap.self),
    ]

    // MARK: Content and settings

    @Test func everyContentFieldIsAParameter() throws {
        let sources = try Sources()
        let missing = Self.built.flatMap { component in
            let parameters = sources.parameters(of: component)
            return component.content.map { "\(component.id).\($0)" }
                .filter { !parameters.contains(Self.contentNames[$0] ?? String($0.split(separator: ".")[1])) }
        }
        Self.expect(missing, owed: CatalogPending.content, "no initializer takes it")
    }

    @Test func everySettingIsRead() throws {
        let sources = try Sources()
        let missing = Self.built.flatMap { component in
            let code = sources.readers(of: component, also: Self.sharedReaders[component.id] ?? [])
            return component.settingKeys.filter { !code.contains("\"\($0)\"") }.map { "\(component.id).\($0)" }
        }
        Self.expect(missing, owed: CatalogPending.settings, "no code reads it")
    }

    /// Content with another name in Swift.
    private static let contentNames = [
        "chips.leadingLetter": "items", "chips.menuOpen": "items", "chips.role": "items", "chips.trailing": "items",
        "buttonGroup.active": "isActive", "splitButton.longPress": "opensWhenHeld", "splitButton.menuLabel": "menuAccessibilityLabel", "splitButton.menuOpen": "isMenuOpen",
        "textInput.value": "text", "textArea.value": "text", "searchField.value": "text", "select.value": "selection",
        // An item brings its badge.
        "navigationRail.badge": "items", "navigationDrawer.badge": "sections",
        // An option brings its label, its icon and its dot.
        "chips.leadingIcon": "items", "chips.leadingDot": "items",
        "carousel.pages": "page", "treeRow.dimmed": "isDimmed", "inlineNotice.dismissible": "isDismissible", "dialog.body": "message", "progressRing.decorative": "isDecorative", "menu.items": "sections",
        "contextMenu.items": "sections",
    ]

    /// Files that read the settings of a component handed to them.
    private static let sharedReaders = [
        "textInput": ["FieldFrame"], "fieldGroup": ["FieldFrame", "DSTextInput"], "codeInput": ["FieldFrame"], "meter": ["DSComponentStyle"], "progressBar": ["DSComponentStyle"], "progressRing": ["DSComponentStyle"],
        "listGroup": ["DSComponentStyle"], "listItem": ["DSListItemWords"], "picker": ["DSComponentStyle"],
    ]
}

private extension DSCatalogComponent {
    var typeName: String { title.split(separator: " ").map { $0.prefix(1).uppercased() + $0.dropFirst() }.joined() }
}

/// The package's Swift files without their comments.
private struct Sources {
    private let files: [String: String]

    init() throws {
        let root = URL(filePath: #filePath).deletingLastPathComponent().appending(path: "../../Sources/DesignSystemKit").standardized
        let paths = try #require(FileManager.default.enumerator(at: root, includingPropertiesForKeys: nil))
        var files: [String: String] = [:]
        for case let file as URL in paths where file.pathExtension == "swift" {
            let lines = try String(contentsOf: file, encoding: .utf8).split(separator: "\n")
            files[file.deletingPathExtension().lastPathComponent] = lines
                .filter { !$0.drop { $0 == " " }.hasPrefix("//") }.joined(separator: "\n")
        }
        self.files = files
    }

    /// The names, outside and inside, of what the public initializers in the component's file take. An overlay is
    /// shown by a function instead.
    func parameters(of component: DSCatalogComponent) -> Set<String> {
        let code = files["DS\(component.typeName)"] ?? ""
        var names: Set<String> = []
        for start in code.matches(of: /(?:public )?(?:init|func ds\w+)(?:<[^(]*>)?\(/) {
            var depth = 1, end = start.range.upperBound
            while depth > 0, end < code.endIndex {
                if code[end] == "(" { depth += 1 } else if code[end] == ")" { depth -= 1 }
                end = code.index(after: end)
            }
            for parameter in code[start.range.upperBound ..< end].matches(of: /(\w+)(?: (\w+))?:/) {
                names.insert(String(parameter.1))
                if let inner = parameter.2 { names.insert(String(inner)) }
            }
        }
        return names
    }

    func readers(of component: DSCatalogComponent, also shared: [String]) -> String {
        files.filter { $0.key == "DS\(component.typeName)" || shared.contains($0.key) || $0.value.contains("component(\"\(component.id)\")") }
            .values.joined(separator: "\n")
    }
}
