import DesignSystemKit
import SwiftUI

/// Pages of the `actions` group, by catalogue id.
enum ActionsPages {
    static let pages: [String: SpecimenPage] = [
        "button": SpecimenPage { ButtonSpecimens() },
        "iconButton": SpecimenPage { IconButtonSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { ActionsOverview() }
}

private struct ActionsOverview: View {
    var body: some View {
        SpecimenFlow {
            DSButton("Start walk", trailingIcon: .arrowRight) {}
            DSButton("Save", emphasis: .secondary) {}
            DSButton("Not now", emphasis: .tertiary) {}
            DSButton("Delete", emphasis: .danger) {}
        }
        SpecimenFlow {
            DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}
            DSIconButton(.heart, accessibilityLabel: "Favourite") {}
            DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {}
        }
    }
}

private struct ButtonSpecimens: View {
    var body: some View {
        SpecimenSection("Emphasis") {
            SpecimenFlow {
                ForEach(DSButton.Emphasis.allCases, id: \.self) { emphasis in
                    Specimen(emphasis.rawValue) { DSButton("Continue", emphasis: emphasis) {} }
                }
            }
        }
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSButton.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSButton("Continue", size: size) {} }
                }
            }
        }
        SpecimenSection("Width") {
            Specimen("hug") { DSButton("Continue", width: .hug) {} }
            Specimen("fill") { DSButton("Continue", width: .fill) {} }
        }
        SpecimenSection("Icons") {
            SpecimenFlow {
                Specimen("leadingIcon") { DSButton("Add", emphasis: .secondary, leadingIcon: .plus) {} }
                Specimen("trailingIcon") { DSButton("Next", emphasis: .secondary, trailingIcon: .arrowRight) {} }
            }
        }
        ForEach(DSButton.Emphasis.allCases, id: \.self) { emphasis in
            SpecimenSection("States, \(emphasis.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { DSButton("Send", emphasis: emphasis) {} }
                    Specimen("pressed") { DSButton("Send", emphasis: emphasis) {}.dsPreviewState(.pressed) }
                    Specimen("focused") { DSButton("Send", emphasis: emphasis) {}.dsPreviewState(.focused) }
                    Specimen("disabled") { DSButton("Send", emphasis: emphasis) {}.disabled(true) }
                    Specimen("loading") { DSButton("Send", emphasis: emphasis, isLoading: true) {} }
                }
            }
        }
    }
}

private struct IconButtonSpecimens: View {
    var body: some View {
        SpecimenSection("Emphasis") {
            SpecimenFlow {
                ForEach(DSIconButton.Emphasis.allCases, id: \.self) { emphasis in
                    Specimen(emphasis.rawValue) { DSIconButton(.edit, accessibilityLabel: "Edit", emphasis: emphasis) {} }
                }
            }
        }
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSIconButton.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSIconButton(.edit, accessibilityLabel: "Edit", size: size) {} }
                }
            }
        }
        ForEach(DSIconButton.Emphasis.allCases, id: \.self) { emphasis in
            SpecimenSection("States, \(emphasis.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { button(emphasis) }
                    Specimen("pressed") { button(emphasis).dsPreviewState(.pressed) }
                    Specimen("focused") { button(emphasis).dsPreviewState(.focused) }
                    Specimen("disabled") { button(emphasis).disabled(true) }
                    Specimen("loading") { button(emphasis, isLoading: true) }
                }
            }
        }
    }

    private func button(_ emphasis: DSIconButton.Emphasis, isLoading: Bool = false) -> DSIconButton {
        DSIconButton(.send, accessibilityLabel: "Send", emphasis: emphasis, isLoading: isLoading) {}
    }
}
