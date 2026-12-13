import SwiftUI

/// Design-system mapping of the badge palette. The cases and their order live in OpenCodeKit
/// (`LetterAccent`), because the automatic-colour rule and stored icons depend on them.
extension LetterAccent {
    var badgeFill: Color {
        switch self {
        case .red: OpenCodeColors.listItemLetterRedFill
        case .amber: OpenCodeColors.listItemLetterAmberFill
        case .lime: OpenCodeColors.listItemLetterLimeFill
        case .green: OpenCodeColors.listItemLetterGreenFill
        case .cyan: OpenCodeColors.listItemLetterCyanFill
        case .blue: OpenCodeColors.listItemLetterBlueFill
        case .violet: OpenCodeColors.listItemLetterVioletFill
        case .rose: OpenCodeColors.listItemLetterRoseFill
        }
    }

    var badgeTint: Color {
        switch self {
        case .red: OpenCodeColors.listItemLetterRedTint
        case .amber: OpenCodeColors.listItemLetterAmberTint
        case .lime: OpenCodeColors.listItemLetterLimeTint
        case .green: OpenCodeColors.listItemLetterGreenTint
        case .cyan: OpenCodeColors.listItemLetterCyanTint
        case .blue: OpenCodeColors.listItemLetterBlueTint
        case .violet: OpenCodeColors.listItemLetterVioletTint
        case .rose: OpenCodeColors.listItemLetterRoseTint
        }
    }

    /// Colour name shown in the icon editor.
    var displayName: String {
        switch self {
        case .red: String(localized: "item_icon.accent_red", defaultValue: "Red")
        case .amber: String(localized: "item_icon.accent_amber", defaultValue: "Amber")
        case .lime: String(localized: "item_icon.accent_lime", defaultValue: "Lime")
        case .green: String(localized: "item_icon.accent_green", defaultValue: "Green")
        case .cyan: String(localized: "item_icon.accent_cyan", defaultValue: "Cyan")
        case .blue: String(localized: "item_icon.accent_blue", defaultValue: "Blue")
        case .violet: String(localized: "item_icon.accent_violet", defaultValue: "Violet")
        case .rose: String(localized: "item_icon.accent_rose", defaultValue: "Rose")
        }
    }
}
