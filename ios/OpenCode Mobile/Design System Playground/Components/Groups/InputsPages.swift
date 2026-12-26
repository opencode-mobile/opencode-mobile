import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `inputs` group, by catalogue id. The choice controls are in `InputsChoicePages.swift`.
enum InputsPages {
    static let pages: [String: SpecimenPage] = [
        "textInput": .wide { TextInputSample(props: $0) },
        "textArea": textArea,
        "searchField": searchField,
        "formField": formField,
        "select": SpecimenPage(isWide: { $0["shape"] == "field" }) { props in
            let isEmpty = props.state == "empty" || props.state == "error"
            InputDemo(isEmpty ? nil : "Balcony") {
                DSSelect(
                    rooms, selection: $0, placeholder: "Choose a room", shape: props.variant("shape"), isError: props.state == "error",
                    accessibilityLabel: "Room"
                )
            }
            .dsSelectShowsOpen(props.state == "open")
        },
    ].merging(choices) { first, _ in first }

    private static let rooms = ["Kitchen", "Balcony", "Studio"].map { DSInputOption($0, label: $0) }
    private static let note = "Pack the small tent, two lamps and the blue rope."
    private static let longNote = """
    \(note)
    Check the weather the night before.
    Leave by eight and stop for bread on the way.
    """

    private static let searchField = SpecimenPage.wide(extra: [
        ExtraBlock(
            "icon: none",
            ExtraItem("empty", isWide: true) { search("", icon: .none) },
            ExtraItem("quiet, with a value", isWide: true) { search(tone: .quiet, icon: .none) }
        ),
        ExtraBlock(
            "clear",
            ExtraItem("plain", isWide: true) { search().specimenSettings("searchField", ["clear": "plain"]) },
            ExtraItem("filled", isWide: true) { search().specimenSettings("searchField", ["clear": "filled"]) },
            ExtraItem("filled, quiet", isWide: true) { search(tone: .quiet).specimenSettings("searchField", ["clear": "filled"]) },
            ExtraItem("filled, inverse", isWide: true) { search().specimenSettings("searchField", ["clear": "filled", "field": "inverse"]) }
        ),
        ExtraBlock(
            "quietHeight",
            ExtraItem("controlSm", isWide: true) { search(tone: .quiet).specimenSettings("searchField", ["quietHeight": "controlSm"]) },
            ExtraItem("controlMd", isWide: true) { search(tone: .quiet).specimenSettings("searchField", ["quietHeight": "controlMd"]) },
            ExtraItem("controlLg", isWide: true) { search(tone: .quiet).specimenSettings("searchField", ["quietHeight": "controlLg"]) }
        ),
    ]) { search($0.state == "empty" ? "" : "harbour", tone: $0.variant("tone"), icon: $0.variant("icon")) }

    private static func search(_ value: String = "harbour", tone: DSSearchField.Tone = .default, icon: DSSearchField.Icon = .search) -> some View {
        InputDemo(value) { DSSearchField(text: $0, placeholder: "Search places", clearLabel: "Clear", tone: tone, icon: icon) }
    }

    private static let textArea = SpecimenPage.wide(extra: [
        ExtraBlock("growth: auto, long text", ExtraItem("grows with the content", isWide: true) {
            InputDemo(longNote) { DSTextArea(text: $0, placeholder: "Add a note", growth: .auto, limit: 200, accessibilityLabel: "Note") }
        }),
    ]) { props in
        InputDemo(props.state == "empty" ? "" : note) {
            DSTextArea(
                text: $0, placeholder: "Add a note", growth: props.variant("growth"), limit: 120, isError: props.state == "error",
                accessibilityLabel: "Note"
            )
        }
    }

    private static let formField = SpecimenPage.wide(extra: [
        ExtraBlock(
            "other inputs",
            ExtraItem("textArea", isWide: true) {
                InputDemo(note) { text in
                    DSFormField("Note", requirement: .optional, requirementLabel: "Optional", helper: "Shown to everyone on the trip.") {
                        DSTextArea(text: text, limit: 120)
                    }
                }
            },
            ExtraItem("select", isWide: true) {
                InputDemo(String?.some("Balcony")) { room in
                    DSFormField("Room", helper: "You can change it later.") { DSSelect(rooms, selection: room, placeholder: "Choose a room") }
                }
            }
        ),
    ]) { props in
        let requirement: DSFormFieldRequirement = props.variant("requirement"), isError = props.state == "error"
        InputDemo(isError ? "hello@example" : "hello@example.com") { text in
            DSFormField(
                "Email", requirement: requirement, requirementLabel: requirement.rawValue.capitalized, helper: "We only write when a trip changes.",
                error: isError ? "Enter a full address, like name@example.com." : nil
            ) { DSTextInput(text: text, placeholder: "Email address", kind: .email) }
        }
    }
}

private struct TextInputSample: View {
    let props: SpecimenProps

    var body: some View {
        let kind: DSTextInput.Kind = props.variant("kind"), adornment: DSTextInput.Adornment = props.variant("adornment")
        let sample = Self.sample(kind)
        // Without text there is nothing to clear.
        InputDemo(props.state == "empty" && adornment != .clear ? "" : sample.value) {
            DSTextInput(
                text: $0, placeholder: sample.placeholder, kind: kind, adornment: adornment, isError: props.state == "error",
                isReadOnly: props.state == "readOnly", clearLabel: "Clear", accessibilityLabel: "Text"
            )
        }
    }

    private static func sample(_ kind: DSTextInput.Kind) -> (value: String, placeholder: String) {
        switch kind {
        case .plain: ("Weekend trip", "Name this list")
        case .secure: ("paper-lantern", "Password")
        case .number: ("24", "Amount")
        case .email: ("hello@example.com", "Email address")
        }
    }
}
