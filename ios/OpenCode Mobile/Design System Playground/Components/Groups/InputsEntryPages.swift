import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Input Chips, Code Input and Picker.
extension InputsPages {
    static let entries: [String: SpecimenPage] = [
        "inputChips": .wide(extra: [
            ExtraBlock(
                "tokens",
                ExtraItem("several lines", isWide: true) {
                    names(["Alma", "Mika", "Jo", "Everyone from the Thursday walk", "Robin"].map { DSInputToken($0) })
                },
                ExtraItem("with an icon", isWide: true) {
                    names([DSInputToken("Harbour", icon: .pin), DSInputToken("Old town", icon: .pin)], placeholder: "Add a place")
                }
            ),
        ], settings: [
            ExtraBlock("inputChips", setting: "fill", ["tonal", "outline", "surface", "soft"], isWide: true) { names(friends) },
        ]) { names($0.state == "empty" ? [] : friends, isError: $0.state == "error") },
        "codeInput": .wide(usualState: "filled", extra: [
            ExtraBlock("partly filled", ExtraItem("focused, three of six", isWide: true) { code("246").dsPreviewState(.focused) }),
        ], settings: [
            ExtraBlock("codeInput", setting: "field", ["outlined", "filled", "underlined", "dots"], isWide: true) { code("246", kind: .secure) },
            ExtraBlock("codeInput", setting: "dotColor", ["text", "success"], isWide: true) { code("246", kind: .secure).specimenSettings("codeInput", ["field": "dots"]) },
            ExtraBlock("codeInput", setting: "split", ["none", "middle"], isWide: true) { code() },
            ExtraBlock("codeInput", setting: "gap", ["xs", "sm", "md"], isWide: true) { code() },
        ]) { props in
            let length: DSCodeInput.Length = props.variant("length")
            code(
                props.state == "empty" ? "" : length == .four ? "2468" : "246813", length: length, kind: props.variant("kind"),
                isError: props.state == "error"
            )
        },
        "picker": .wide(extra: [
            ExtraBlock("sections, with leading content", ExtraItem(isWide: true) { PeoplePicker() }),
            ExtraBlock("one option disabled", ExtraItem(isWide: true) {
                InputDemo(String?.some("Steady")) { DSPicker(options: paces(isLastEnabled: false), selection: $0, accessibilityLabel: "Pace") }
            }),
        ], settings: [
            ExtraBlock("picker", setting: "selection", ["check", "fill", "outline"], isWide: true) { pace() },
            ExtraBlock("selection, wheel", wheel("check"), wheel("fill"), wheel("outline")),
            ExtraBlock("picker", setting: "container", ["plain", "card"], isWide: true) { pace() },
            ExtraBlock("picker", setting: "separator", ["none", "divider"], isWide: true) { pace() },
        ]) { props in
            // The state is that of the first option.
            if props["kind"] == "wheel" { length() } else { pace(["selected", "pressed"].contains(props.state) ? "Easy" : "Steady") }
        },
    ]

    private static let friends = [DSInputToken("Alma"), DSInputToken("Mika")]

    private static func names(_ tokens: [DSInputToken], placeholder: String = "Add a friend", isError: Bool = false) -> some View {
        InputDemo(tokens) {
            DSInputChips(tokens: $0, placeholder: placeholder, isError: isError, accessibilityLabel: "Friends", removeLabel: { "Remove \($0)" })
        }
    }

    private static func code(
        _ value: String = "246813", length: DSCodeInput.Length = .six, kind: DSCodeInput.Kind = .digits, isError: Bool = false
    ) -> some View {
        InputDemo(value) { DSCodeInput(value: $0, length: length, kind: kind, isError: isError, accessibilityLabel: "Code") }
    }

    private static func paces(isLastEnabled: Bool = true) -> [DSPickerOption<String>] {
        [
            DSPickerOption("Easy", detail: "Plenty of stops"), DSPickerOption("Steady", detail: "About four kilometres an hour"),
            DSPickerOption("Brisk", label: "Brisk", detail: "Few stops", isEnabled: isLastEnabled),
        ]
    }

    private static func pace(_ value: String = "Steady") -> some View {
        InputDemo(String?.some(value)) { DSPicker(options: paces(), selection: $0, accessibilityLabel: "Pace") }
    }

    private static func length() -> some View {
        InputDemo(String?.some("1 h 30 min")) {
            DSPicker(
                options: ["30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day"].map { DSPickerOption($0) },
                selection: $0, kind: .wheel, accessibilityLabel: "Length"
            )
        }
    }

    private static func wheel(_ selection: String) -> ExtraItem {
        ExtraItem(selection, isWide: true) { length().specimenSettings("picker", ["selection": selection]) }
    }
}

private struct PeoplePicker: View {
    var body: some View {
        InputDemo(String?.some("Mika")) {
            DSPicker(sections: [
                DSPickerSection("Used before", options: [person("AL", "Alma"), person("MK", "Mika")]),
                DSPickerSection("Everyone", options: [person("JO", "Jo"), person("RO", "Robin")]),
            ], selection: $0, accessibilityLabel: "Who leads")
        }
    }

    private func person(_ initials: String, _ name: String) -> DSPickerOption<String> { DSPickerOption(name, label: name) { DSAvatar(initials) } }
}
