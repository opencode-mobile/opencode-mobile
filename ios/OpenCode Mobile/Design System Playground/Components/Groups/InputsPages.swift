import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `inputs` group, by catalogue id. The choice controls are in `InputsChoicePages.swift`,
/// those that take names, codes and a choice in place in `InputsEntryPages.swift`, and days and times in `InputsDatePages.swift`.
enum InputsPages {
    static let pages: [String: SpecimenPage] = [
        "textInput": textInput,
        "textArea": textArea,
        "searchField": searchField,
        "formField": formField,
        "fieldGroup": fieldGroup,
        "select": SpecimenPage(isWide: { $0["shape"] == "field" }, extra: [
            ExtraBlock(
                "leading",
                ExtraItem("a picture, in a chip") { room(.chip) { DSAvatar("", content: .image, source: .sample(.five)) } },
                ExtraItem("a glyph, in a chip") { room(.chip) { DSIcon(.home, size: .small) } },
                ExtraItem("a picture, in a field", isWide: true) { room(.field) { DSAvatar("", content: .image, source: .sample(.five)) } }
            ),
        ], settings: [
            ExtraBlock("select", setting: "indicatorColor", ["muted", "accent"], isWide: true) { room(.field) {} },
        ]) { props in
            let isEmpty = props.state == "empty" || props.state == "error"
            InputDemo(isEmpty ? nil : "Balcony") {
                DSSelect(
                    rooms, selection: $0, placeholder: "Choose a room", shape: props.variant("shape"), isError: props.state == "error",
                    accessibilityLabel: "Room"
                )
            }
            .dsSelectShowsOpen(props.state == "open")
        },
    ].merging(choices) { first, _ in first }.merging(entries) { first, _ in first }.merging(dates) { first, _ in first }

    private static func room(_ shape: DSSelectShape, @ViewBuilder leading: @escaping () -> some View) -> some View {
        InputDemo(String?.some("Balcony")) { DSSelect(rooms, selection: $0, placeholder: "Choose a room", shape: shape, accessibilityLabel: "Room", leading: leading) }
    }

    private static let rooms = ["Kitchen", "Balcony", "Studio"].map { DSInputOption($0, label: $0) }
    private static let note = "Pack the small tent, two lamps and the blue rope."
    private static let longNote = """
    \(note)
    Check the weather the night before.
    Leave by eight and stop for bread on the way.
    """

    private static let textInput = SpecimenPage.wide(extra: EndParts.blocks(button: "Suggest", icon: .bolt) { text, isOff, part in
        InputDemo(text ? "Autumn walks" : "") {
            DSTextInput(text: $0, placeholder: "Name this list", accessibilityLabel: "Name") { part }.disabled(isOff)
        }
    }, settings: [
        ExtraBlock("textInput", setting: "trailingRule", ["none", "hairline", "thick"], isWide: true) {
            InputDemo("") { DSTextInput(text: $0, placeholder: "Name this list", accessibilityLabel: "Name") { DSButton("Suggest", emphasis: .tertiary, size: .compact) {} } }
        },
        ExtraBlock("textInput", setting: "fieldFill", ["auto", "surface", "bg", "deep"], isWide: true) { named("Autumn walks") },
        ExtraBlock("textInput", setting: "focusColor", ["focus", "accent"], isWide: true) { named("Autumn walks").dsPreviewState(.focused) },
    ]) { TextInputSample(props: $0) }

    static func named(_ value: String, look: DSTextInputLook? = nil) -> some View {
        InputDemo(value) { DSTextInput(text: $0, placeholder: "Name this list", accessibilityLabel: "Name", look: look) }
    }

    private static let fieldGroup = SpecimenPage.wide(extra: [
        ExtraBlock("in use", ExtraItem("the second row, with a part at its end", isWide: true) { TripFields(rail: .marks, to: "", isInUse: true) }),
        ExtraBlock("other pairs", ExtraItem("sign in", isWide: true) { SignInFields() }, ExtraItem("two Selects", isWide: true) { DayFields() }),
        ExtraBlock("three stops", ExtraItem(isWide: true) { TripFields(rail: .marks, to: "Upper lock", stop: "Harbour bandstand") }),
        ExtraBlock("in a Form Field, with an error of the whole", ExtraItem(isWide: true) {
            DSFormField("Trip", error: "The road between these is closed today.") { TripFields(to: "Upper lock") }
        }),
    ], settings: [
        ExtraBlock("fieldGroup", setting: "divider", ["inset", "full", "none"], isWide: true) { TripFields(rail: .marks) },
        ExtraBlock("fieldGroup", setting: "startMark", ["text", "accent"], isWide: true) { TripFields(rail: .marks) },
        ExtraBlock("fieldGroup", setting: "outset", ["none", "sm"], isWide: true) { TripFields() },
    ]) { TripFields(rail: $0.variant("rail"), error: $0.state == "error" ? "Choose where the trip ends." : nil) }

    private static let searchField = SpecimenPage.wide(extra: EndParts.blocks(button: "Near me", icon: .pin) { text, isOff, part in
        InputDemo(text ? "harbour" : "") { DSSearchField(text: $0, placeholder: "Search places", clearLabel: "Clear", trailing: { part }).disabled(isOff) }
    } + [
        ExtraBlock(
            "icon: none",
            ExtraItem("empty", isWide: true) { search("", icon: .none) },
            ExtraItem("quiet, with a value", isWide: true) { search(tone: .quiet, icon: .none) }
        ),
    ], settings: [
        ExtraBlock("searchField", setting: "clear", ["plain", "filled"], isWide: true) { search() },
        ExtraBlock(
            "clear: filled",
            ExtraItem("quiet", isWide: true) { search(tone: .quiet).specimenSettings("searchField", ["clear": "filled"]) },
            ExtraItem("inverse", isWide: true) { search().specimenSettings("searchField", ["clear": "filled", "field": "inverse"]) }
        ),
        ExtraBlock("searchField", setting: "trailingRule", ["none", "hairline", "thick"], isWide: true) {
            InputDemo("") { DSSearchField(text: $0, placeholder: "Search places", clearLabel: "Clear", trailing: { DSButton("Near me", emphasis: .tertiary, size: .compact) {} }) }
        },
        ExtraBlock("field: inverse, trailing", ExtraItem(isWide: true) {
            InputDemo("harbour") { DSSearchField(text: $0, placeholder: "Search places", clearLabel: "Clear", trailing: { EndParts.camera(.tertiary) }) }
                .specimenSettings("searchField", ["field": "inverse"])
        }),
        ExtraBlock("searchField", setting: "align", ["start", "center"], isWide: true) { search("") },
        ExtraBlock("searchField", setting: "quietHeight", ["controlSm", "controlMd", "controlLg"], isWide: true) { search(tone: .quiet) },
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

private struct TripFields: View {
    var rail = DSFieldGroupRail.none
    @State var to = ""
    @State var stop: String?
    var error: String?
    var isInUse = false
    @State private var from = "Mill Lane 4"

    var body: some View {
        let first = DSGroupField { DSTextInput(text: $from, placeholder: "Where from?", accessibilityLabel: "From") }
        let last = DSGroupField(error: error) {
            if isInUse {
                DSTextInput(text: $to, placeholder: "Where to?", accessibilityLabel: "To") { DSIconButton(.map, accessibilityLabel: "Choose it on the map", size: .compact) {} }
                    .dsPreviewState(.focused)
            } else {
                DSTextInput(text: $to, placeholder: "Where to?", accessibilityLabel: "To")
            }
        }
        let middle = stop.map { stop in DSGroupField { DSTextInput(text: Binding { stop } set: { self.stop = $0 }, accessibilityLabel: "Stop") } }
        DSFieldGroup(fields: [first, middle, last].compactMap(\.self), rail: rail, accessibilityLabel: "Trip")
    }
}

private struct SignInFields: View {
    @State private var name = "hello@example.com"
    @State private var password = "paper-lantern"

    var body: some View {
        DSFieldGroup(fields: [
            DSGroupField { DSTextInput(text: $name, placeholder: "Email address", kind: .email, accessibilityLabel: "Email address") },
            DSGroupField { DSTextInput(text: $password, placeholder: "Password", kind: .secure, accessibilityLabel: "Password") },
        ], accessibilityLabel: "Sign in")
    }
}

private struct DayFields: View {
    @State private var first: String? = "Friday 3 May"
    @State private var last: String?

    var body: some View {
        DSFieldGroup(fields: [
            DSGroupField { DSSelect(["Friday 3 May", "Saturday 4 May"].map { DSInputOption($0) }, selection: $first, placeholder: "First day", accessibilityLabel: "First day") },
            DSGroupField { DSSelect(["Sunday 5 May", "Monday 6 May"].map { DSInputOption($0) }, selection: $last, placeholder: "Last day", accessibilityLabel: "Last day") },
        ], accessibilityLabel: "Dates")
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
