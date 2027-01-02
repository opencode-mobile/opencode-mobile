import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `actions` group, by catalogue id.
enum ActionsPages {
    private static let share = DSSwipeAction(.share, label: "Share") {}
    private static let delete = DSSwipeAction(.trash, label: "Delete", tone: .danger) {}

    private static let swipeActions = SpecimenPage(usualState: "revealed", isWide: { _ in true }, extra: [
        ExtraBlock("two actions", ExtraItem(isWide: true) { SwipeSample(trailing: [share, delete], start: .trailing) }),
        ExtraBlock("try it", ExtraItem("both edges", isWide: true) {
            SwipeSample(leading: [DSSwipeAction(.bookmark, label: "Keep", tone: .accent) {}], trailing: [share, delete])
        }),
    ], settings: [
        ExtraBlock("swipeActions", setting: "fill", ["solid", "tonal"], isWide: true) { SwipeSample(tone: .accent) },
        ExtraBlock("swipeActions", setting: "label", ["below", "beside", "hidden"], isWide: true) { SwipeSample() },
        ExtraBlock("swipeActions", setting: "shape", ["band", "card"], isWide: true) { SwipeSample(tone: .danger) },
        ExtraBlock("no glyph", ExtraItem(isWide: true) { SwipeSample(trailing: [DSSwipeAction(label: "Remove", tone: .danger) {}], start: .trailing) }),
        ExtraBlock("swipeActions", setting: "radius", ["none", "md", "xl"], isWide: true) { SwipeSample(edge: .leading, tone: .accent) },
    ]) { SwipeSample(edge: $0.variant("edge"), tone: $0.variant("tone"), isOpen: $0.state == "revealed") }

    private static let actionRow = SpecimenPage(isWide: { _ in true }, extra: [
        ExtraBlock("buttons alone", ExtraItem(isWide: true) {
            DSActionRow {
                DSButton("Skip", emphasis: .tertiary) {}
                DSButton("Later", emphasis: .secondary) {}
                DSButton("Accept") {}
            }
        }),
        ExtraBlock("the first is loading", ExtraItem(isWide: true) { SampleActionRow(isLoading: true) }),
        ExtraBlock("too long for one line", ExtraItem(isWide: true) { SampleActionRow(answers: SampleActionRow.long) }),
        ExtraBlock("two, too long for one line", ExtraItem(isWide: true) { SampleActionRow(answers: [SampleActionRow.long[1], "Whenever the others can come too"]) }),
    ], settings: [
        ExtraBlock("actionRow", setting: "gap", ["xs", "sm", "lg"], isWide: true) { SampleActionRow() },
        // So narrow that the answers stand on one line only when they tighten, and for `overflow` not even then.
        ExtraBlock("actionRow", setting: "fit", ["tighten", "wrap"], isWide: true) { SampleActionRow().frame(width: 268) },
        ExtraBlock("actionRow", setting: "overflow", ["share", "stack"], isWide: true) { SampleActionRow().frame(width: 228) },
    ]) { _ in SampleActionRow() }

    static let pages: [String: SpecimenPage] = [
        "button": button,
        "iconButton": iconButton,
        "buttonGroup": buttonGroup,
        "actionRow": actionRow,
        "splitButton": SpecimenPage { SampleSplitButton(emphasis: $0.variant("emphasis")) },
        "fab": SpecimenPage(isWide: { $0["width"] == "fill" }, extra: [
            ExtraBlock(
                "small, extended",
                ExtraItem { fab(size: .small, label: .extended) },
                ExtraItem("no glyph") { DSFloatingActionButton("New note", size: .small) {}.overBackdrop("fab") }
            ),
            ExtraBlock(
                "extended, fill",
                ExtraItem("regular", isWide: true) { fab(label: .extended, width: .fill) },
                ExtraItem("small", isWide: true) { fab(size: .small, label: .extended, width: .fill) }
            ),
        ], settings: [
            ExtraBlock("look: quiet, for something offered for a moment", ExtraItem {
                DSFloatingActionButton(.arrowDown, labelContent: "Scroll to end", size: .small, label: .extended, look: .quiet) {}
            }, ExtraItem("disabled") {
                DSFloatingActionButton(.arrowDown, labelContent: "Scroll to end", size: .small, label: .extended, look: .quiet) {}.disabled(true)
            }),
            ExtraBlock(glass: "fab", needs: ["color": "surface"]) { fab() },
        ]) { fab(size: $0.variant("size"), label: $0.variant("label"), width: $0.variant("width")) },
        "link": link,
        "swipeActions": swipeActions,
        "actionTile": SpecimenPage(extra: [
            ExtraBlock(
                "source, inline",
                ExtraItem { DSActionTile(source: .sample(.one), label: "Morning walk", layout: .inline) {}.specimenWidth(rows: 4) },
                ExtraItem("a long label") {
                    DSActionTile(source: .sample(.six), label: "Every ferry timetable for the islands this summer", layout: .inline) {}
                        .specimenWidth(rows: 4)
                },
                ExtraItem("selected") {
                    DSActionTile(source: .sample(.four), label: "Evening walk", layout: .inline, isSelected: true) {}.specimenWidth(rows: 4)
                }
            ),
            ExtraBlock(
                "trailing, inline",
                ExtraItem("an Icon") { DSActionTile(.eye, label: "Who can read this", layout: .inline) {} trailing: { DSIcon(.chevronRight, size: .small) }.specimenWidth(rows: 4) },
                ExtraItem("a compact Button") {
                    DSActionTile(.pin, label: "Pier", layout: .inline) {} trailing: { DSButton("Go", emphasis: .secondary, size: .compact) {} }.specimenWidth(rows: 4)
                },
                ExtraItem("no room beside the words") {
                    DSActionTile(.pin, label: "Which pier do we leave from?", caption: "Any will do", layout: .inline) {} trailing: {
                        DSButton("Leave later", emphasis: .secondary, size: .compact) {}
                    }
                    .specimenWidth(rows: 4)
                }
            ),
            ExtraBlock("glyphFill: solid", ExtraItem {
                DSActionTile(.heart, glyphFill: .solid, label: "Favourites", layout: .inline) {}.specimenWidth(rows: 4)
            }),
            ExtraBlock("badge", ExtraItem {
                DSActionTile(.bell, label: "Notices", accessibilityLabel: "Notices, 3 new") {} badge: { DSBadge(kind: .count, count: 3) }.specimenWidth(rows: 2.6)
            }),
        ], settings: [
            ExtraBlock("actionTile", setting: "press", ["auto", "ground"]) { DSActionTile(.camera, label: "Scan a page") {}.dsPreviewState(.pressed).specimenWidth(rows: 2.6) },
            ExtraBlock("actionTile", setting: "disabledLook", ["fade", "quiet"]) { DSActionTile(.camera, label: "Scan a page") {}.disabled(true).specimenWidth(rows: 2.6) },
        ]) { props in
            DSActionTile(
                .camera, label: "Scan a page", caption: "Uses the camera", layout: props.variant("layout"), isSelected: props.state == "selected"
            ) {}
                .specimenWidth(rows: props["layout"] == "stacked" ? 2.6 : 4)
        },
    ]

    private static func fab(
        size: DSFloatingActionButton.Size = .regular, label: DSFloatingActionButton.Label = .icon, width: DSFloatingActionButton.Width = .hug
    ) -> some View {
        DSFloatingActionButton(.plus, labelContent: "New note", size: size, label: label, width: width) {}.overBackdrop("fab", isWide: width == .fill)
    }

    private static let button = SpecimenPage(isWide: { $0["width"] == "fill" }, extra: [
        ExtraBlock(
            "icons",
            ExtraItem("leadingIcon") { DSButton("Continue", leadingIcon: .plus) {} },
            ExtraItem("trailingIcon") { DSButton("Continue", emphasis: .secondary, trailingIcon: .arrowRight) {} }
        ),
        ExtraBlock("leadingDot", ExtraItem {
            HStack(spacing: 12) {
                DSButton("Coast", emphasis: .secondary, size: .compact, leadingDot: Color(red: 0.71, green: 0.53, blue: 1)) {}
                DSButton("Harbour", emphasis: .secondary, size: .compact, leadingDot: Color(red: 0.44, green: 0.85, blue: 0.55)) {}
            }
        }),
        ExtraBlock("all sizes", ExtraItem(isWide: true) {
            DSFlowLayout {
                ForEach([DSButton.Size.regular, .medium, .compact, .mini], id: \.self) { DSButton($0.rawValue.capitalized, size: $0, leadingIcon: .plus) {} }
            }
        }),
    ], settings: [
        ExtraBlock("button", setting: "secondaryColor", ["text", "textMuted", "accent"]) {
            DSButton("Continue", emphasis: .secondary, leadingIcon: .plus) {}.specimenSettings("button", ["secondaryFill": "outline"])
        },
        ExtraBlock("button", setting: "tertiaryColor", ["text", "textMuted", "accent"]) { DSButton("Continue", emphasis: .tertiary, leadingIcon: .plus) {} },
        ExtraBlock("button", setting: "outlineColor", ["strong", "faint", "control", "label"]) {
            DSButton("Continue", emphasis: .secondary) {}.specimenSettings("button", ["secondaryFill": "outline"])
        },
        ExtraBlock("secondaryFill: soft", ExtraItem {
            DSButton("Continue", emphasis: .secondary, leadingIcon: .plus) {}.specimenSettings("button", ["secondaryFill": "soft"])
        }),
    ]) { props in
        DSButton(
            "Continue", emphasis: props.variant("emphasis"), size: props.variant("size"), width: props.variant("width"), words: props.variant("words"),
            leadingIcon: props["words"] == "hidden" ? .send : nil,
            isLoading: props.state == "loading"
        ) {}
    }

    private static func labelled(
        _ caption: String, _ emphasis: DSIconButton.Emphasis = .secondary, size: DSIconButton.Size = .regular, isLoading: Bool = false,
        state: DSPreviewState? = nil
    ) -> ExtraItem {
        ExtraItem(caption) {
            DSIconButton(.plus, accessibilityLabel: "Add", emphasis: emphasis, size: size, label: .below, isLoading: isLoading) {}
                .dsPreviewState(state)
        }
    }

    private static let iconButton = SpecimenPage(extra: [
        ExtraBlock(
            "label: below",
            labelled("primary", .primary), labelled("secondary"), labelled("tertiary", .tertiary), labelled("danger", .danger),
            labelled("compact", size: .compact), labelled("pressed", state: .pressed), labelled("loading", .primary, isLoading: true),
            labelled("focused", state: .focused)
        ),
        ExtraBlock("all sizes", ExtraItem {
            HStack(spacing: 16) {
                ForEach([DSIconButton.Size.large, .regular, .compact, .mini], id: \.self) { DSIconButton(.play, glyphFill: .solid, accessibilityLabel: "Play", size: $0) {} }
            }
        }),
        ExtraBlock("match, beside a regular Button", ExtraItem {
            HStack(spacing: 8) {
                DSButton("Set off") {}
                DSIconButton(.bookmark, accessibilityLabel: "Bookmark", size: .match) {}
            }
        }),
        ExtraBlock("badge, badgePlace: top", marked(.top)),
        ExtraBlock("badge, badgePlace: bottom", marked(.bottom)),
        ExtraBlock("label: below, in a Grid", ExtraItem(isWide: true) {
            DSGrid(columns: .three) {
                DSIconButton(.camera, accessibilityLabel: "Scan", emphasis: .secondary, label: .below) {}
                DSIconButton(.send, accessibilityLabel: "Send to a friend", emphasis: .secondary, label: .below) {}
                DSIconButton(.bell, accessibilityLabel: "Notifications", emphasis: .secondary, label: .below) {}
            }
        }),
        ExtraBlock(
            "glyphFill: solid",
            ExtraItem("play") { DSIconButton(.play, glyphFill: .solid, accessibilityLabel: "Play", emphasis: .primary) {} },
            ExtraItem("bookmark") { DSIconButton(.bookmark, glyphFill: .solid, accessibilityLabel: "Bookmark", emphasis: .tertiary) {} }
        ),
    ], settings: [
        ExtraBlock("iconButton", setting: "labelTone", ["default", "muted", "accent"]) {
            DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .secondary, label: .below) {}
        },
        ExtraBlock("iconButton", setting: "secondaryColor", ["text", "accent"]) { DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .secondary) {} },
        ExtraBlock("iconButton", setting: "tertiaryColor", ["text", "textMuted", "accent", "textFaint", "link"]) { DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {} },
        ExtraBlock("iconButton", setting: "secondaryFill", ["outline", "tonal", "surface", "subtle", "soft", "inverse"]) { DSIconButton(.plus, accessibilityLabel: "Add") {} },
        ExtraBlock("iconButton", setting: "outlineColor", ["strong", "faint", "control", "label"]) {
            DSIconButton(.plus, accessibilityLabel: "Add") {}.specimenSettings("iconButton", ["secondaryFill": "outline"])
        },
        ExtraBlock("iconButton", setting: "secondaryStrength", ["full", "half"]) {
            DSIconButton(.plus, accessibilityLabel: "Add") {}.padding(16).background { DSSamplePicture.two.image.resizable().scaledToFill() }.clipped()
        },
    ]) { props in
        DSIconButton(
            .plus, accessibilityLabel: "Add", emphasis: props.variant("emphasis"), size: props.variant("size"), label: props.variant("label"),
            badge: props["badgePlace"] == "bottom" ? DSBadge(accessibilityLabel: "New") : nil, badgePlace: props.variant("badgePlace"),
            isLoading: props.state == "loading"
        ) {}
    }

    private static func marked(_ place: DSBadgePlace) -> ExtraItem {
        ExtraItem("secondary, tertiary, compact tertiary") {
            VStack(alignment: .leading, spacing: 16) {
                ForEach(0 ..< 3) { row in
                    HStack(spacing: 24) {
                        ForEach(SampleBadges.all.indices, id: \.self) {
                            DSIconButton(
                                .bell, accessibilityLabel: "Notices", emphasis: row == 0 ? .secondary : .tertiary, size: row == 2 ? .compact : .regular,
                                badge: SampleBadges.all[$0], badgePlace: place
                            ) {}
                        }
                    }
                }
            }
        }
    }

    private static var pair: [DSButtonGroupItem] { [DSButtonGroupItem("Save") {}, DSButtonGroupItem("Discard", emphasis: .secondary) {}] }

    static func votes(_ look: DSButtonGroupLook?) -> some View {
        DSButtonGroup([
            DSButtonGroupItem("214", emphasis: .secondary, leadingIcon: .chevronUp) {},
            DSButtonGroupItem("Vote down", emphasis: .secondary, words: .hidden, leadingIcon: .chevronDown) {},
        ], size: .compact, look: look, accessibilityLabel: "Votes")
    }

    private static let buttonGroup = SpecimenPage(isWide: { $0["distribution"] == "fill" || $0["layout"] == "scroll" }, extra: [
        ExtraBlock("three buttons", ExtraItem {
            DSButtonGroup(["Day", "Week", "Month"].map { DSButtonGroupItem($0, emphasis: .secondary) {} }, size: .compact)
        }),
        ExtraBlock("look: joined, a number and one without words", ExtraItem { votes(.joined) }),
        ExtraBlock("stack, fill", ExtraItem(isWide: true) { DSButtonGroup(pair, axis: .stack, distribution: .fill) }),
        ExtraBlock("scroll, more than fit", ExtraItem(isWide: true) {
            DSButtonGroup(
                [DSButtonGroupItem("Set off") {}] + ["Add a stop", "Ask Mika", "Pick a day"].map { DSButtonGroupItem($0, emphasis: .secondary) {} }
                    + [DSButtonGroupItem("Scan", emphasis: .secondary, leadingIcon: .focus) {}],
                layout: .scroll
            )
        }),
    ]) { DSButtonGroup(pair, axis: $0.variant("axis"), distribution: $0.variant("distribution"), layout: $0.variant("layout")) }

    private static let link = SpecimenPage(extra: [
        ExtraBlock("in a sentence", ExtraItem {
            DSLink(
                "Check the timetable", placement: .inline, before: "Trains fill up early in summer. ",
                after: " a day ahead and keep a seat by the window."
            ) {}
        }),
        ExtraBlock("trailingIcon", ExtraItem { DSLink("Read the guide", trailingIcon: .externalLink) {} }),
        ExtraBlock("quiet, standalone", ExtraItem { DSLink("Details", emphasis: .quiet, trailingIcon: .chevronRight) {} }),
    ]) { DSLink("Read the guide", placement: $0.variant("placement"), emphasis: $0.variant("emphasis"), isVisited: $0.state == "visited") {} }
}

/// The answers to one question. The first has more ways to say it.
private struct SampleActionRow: View {
    static let long = ["Not this weekend", "Only on Saturday morning", "Every weekend"]

    var answers = ["Decline", "Once", "Always"]
    var isLoading = false
    @SpecimenValue private var isOpen = false

    var body: some View {
        DSActionRow {
            DSSplitButton(answers[0], emphasis: .secondary, menuAccessibilityLabel: "More ways to answer \(answers[0])", isLoading: isLoading, isMenuOpen: $isOpen) {}
            ForEach(answers.dropFirst(), id: \.self) { DSButton($0, emphasis: $0 == answers.last ? .primary : .secondary) {} }
        }
    }
}

/// Keeps the open state that a screen would use to show its menu.
private struct SampleSplitButton: View {
    let emphasis: DSSplitButton.Emphasis
    @SpecimenValue private var isOpen = false

    var body: some View { DSSplitButton("Merge", emphasis: emphasis, menuAccessibilityLabel: "More ways to merge", isMenuOpen: $isOpen) {} }
}

private struct SwipeSample: View {
    let leading: [DSSwipeAction]
    let trailing: [DSSwipeAction]
    @SpecimenValue private var revealed: DSSwipeActionsEdge?

    init(leading: [DSSwipeAction] = [], trailing: [DSSwipeAction], start: DSSwipeActionsEdge? = nil) {
        self.leading = leading
        self.trailing = trailing
        _revealed = SpecimenValue(wrappedValue: start)
    }

    /// One action.
    init(edge: DSSwipeActionsEdge = .trailing, tone: DSSwipeActionsTone = .neutral, isOpen: Bool = true) {
        let glyph: DSGlyph = switch tone {
        case .neutral: .more
        case .accent: .bookmark
        case .success: .check
        case .warning: .clock
        case .danger: .trash
        }
        let one = [DSSwipeAction(glyph, label: "Keep", tone: tone) {}]
        self.init(leading: edge == .leading ? one : [], trailing: edge == .trailing ? one : [], start: isOpen ? edge : nil)
    }

    var body: some View {
        DSSwipeActions(leading: leading, trailing: trailing, fullSwipe: true, open: $revealed) {
            DSListItem("Harbour walk", subtitle: "Two hours, mostly flat", lines: .two, leading: .icon, leadingContent: { DSIcon(.pin) })
        }
        .dsSwipeStaysOpen()
    }
}
