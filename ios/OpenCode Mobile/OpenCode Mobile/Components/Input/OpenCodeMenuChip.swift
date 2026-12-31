import DesignSystemKit
import SwiftUI

/// What leads a menu chip's title.
enum OpenCodeMenuChipLeading {
    case none
    case icon(OpenCodeIcon)
    /// A project's letter badge.
    case letter(BadgeGlyph, LetterAccent)
}

/// How a menu chip behaves.
enum OpenCodeMenuChipVariant {
    /// Shows the current choice of a menu and opens it; ends with a chevron.
    case menu
    /// Turns an option on and off; no chevron. `selected` is on.
    case toggle
    /// One option of a single-choice set, such as a filter; no chevron. `selected` is the chosen one.
    case choice
}

/// Capsule that shows the current choice of a menu and opens it: leading icon or letter badge,
/// the choice, then a chevron. `selected` marks a non-default choice with the interactive tint.
/// The `toggle` variant is an on/off chip for the same row: no chevron, and `selected` is on.
/// The `choice` variant is one option of a single-choice set: no chevron, `selected` is chosen.
struct OpenCodeMenuChip: View {
    let variant: OpenCodeMenuChipVariant
    let title: OpenCodeText
    let leading: OpenCodeMenuChipLeading
    let selected: Bool
    let enabled: Bool
    let accessibilityLabel: OpenCodeText?
    let action: () -> Void

    init(
        variant: OpenCodeMenuChipVariant = .menu,
        title: OpenCodeText,
        leading: OpenCodeMenuChipLeading = .none,
        selected: Bool = false,
        enabled: Bool = true,
        accessibilityLabel: OpenCodeText? = nil,
        action: @escaping () -> Void
    ) {
        self.variant = variant
        self.title = title
        self.leading = leading
        self.selected = selected
        self.enabled = enabled
        self.accessibilityLabel = accessibilityLabel
        self.action = action
    }

    @Environment(\.openCodePressedPreview) private var pressedPreview

    var body: some View {
        chip
            .dsKeepsIconSize()
            .openCodeLibraryFixedText()
            .dsPreviewState(pressedPreview.matches() ? .pressed : nil)
            .environment(\.dsFocusHook, .openCode)
            .disabled(!enabled)
    }

    @ViewBuilder
    private var chip: some View {
        switch variant {
        case .menu, .toggle:
            DSChips([option], layout: .wrap, look: .own("opencode.menu"), accessibilityLabel: "", selected: selected ? [true] : [], action: { _ in action() })
        case .choice:
            DSChips(
                [option], selection: Binding { selected ? true : nil } set: { _ in action() }, layout: .wrap, look: .own("opencode.menu"), accessibilityLabel: ""
            )
        }
    }

    private var option: DSInputOption<Bool> {
        let (icon, letter): (DSGlyph?, DSLeadingLetter?) = switch leading {
        case .none: (nil, nil)
        case let .icon(icon): (icon.libraryGlyph, nil)
        case let .letter(glyph, accent): (nil, DSLeadingLetter(glyph.text, color: accent.badgeTint, ground: accent.badgeFill, emojiSize: glyph.emojiSize))
        }
        return DSInputOption(
            true, label: title.resolved, icon: icon, accessibilityLabel: (accessibilityLabel ?? title).resolved, letter: letter, opensMenu: variant == .menu,
            isSwitch: variant == .toggle
        )
    }
}

private extension BadgeGlyph {
    /// Nil for a letter. The library's letters have the size of the style.
    var emojiSize: CGFloat? { if case .emoji = self { pointSize(letterSize: menuChipLetterGlyphSize) } else { nil } }
}

private let menuChipLetterGlyphSize: CGFloat = 10

#Preview("Menu Chip") {
    VStack(alignment: .leading, spacing: 12) {
        OpenCodeMenuChip(title: "All projects", leading: .icon(.widgets), action: {})
        OpenCodeMenuChip(title: "acme-invoices", leading: .letter("a", .cyan), selected: true, action: {})
        OpenCodeMenuChip(title: "Disabled", enabled: false, action: {})
        OpenCodeMenuChip(variant: .toggle, title: "Include archived · 3", leading: .icon(.archive), action: {})
        OpenCodeMenuChip(variant: .toggle, title: "Include archived · 3", leading: .icon(.archive), selected: true, action: {})
        HStack(spacing: 8) {
            OpenCodeMenuChip(variant: .choice, title: "All", leading: .icon(.widgets), selected: true, action: {})
            OpenCodeMenuChip(variant: .choice, title: "acme-invoices", leading: .letter("a", .cyan), action: {})
        }
    }
    .padding()
    .openCodeTheme()
}
