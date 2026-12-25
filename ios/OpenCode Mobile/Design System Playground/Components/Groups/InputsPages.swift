import DesignSystemKit
import SwiftUI

/// Pages of the `inputs` group, by catalogue id. The choice controls are in `InputsChoicePages.swift`.
enum InputsPages {
    static let pages: [String: SpecimenPage] = [
        "textInput": SpecimenPage { TextInputSpecimens() },
        "textArea": SpecimenPage { TextAreaSpecimens() },
        "searchField": SpecimenPage { SearchFieldSpecimens() },
        "formField": SpecimenPage { FormFieldSpecimens() },
        "switch": SpecimenPage { SwitchSpecimens() },
        "checkbox": SpecimenPage { CheckboxSpecimens() },
        "radioGroup": SpecimenPage { RadioGroupSpecimens() },
        "segmentedControl": SpecimenPage { SegmentedControlSpecimens() },
        "slider": SpecimenPage { SliderSpecimens() },
        "stepper": SpecimenPage { StepperSpecimens() },
        "select": SpecimenPage { SelectSpecimens() },
        "chips": SpecimenPage { ChipsSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { InputsOverview() }
}

/// Holds the value of a specimen, so every control on a page works.
struct InputDemo<Value, Content: View>: View {
    @State private var value: Value
    private let content: (Binding<Value>) -> Content

    init(_ value: Value, @ViewBuilder content: @escaping (Binding<Value>) -> Content) {
        _value = State(initialValue: value)
        self.content = content
    }

    var body: some View { content($value) }
}

/// Draws the content once per option of a setting, whichever the current style uses.
struct InputSettingOptions<Content: View>: View {
    let component: String
    let setting: String
    let options: [String]
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ForEach(options, id: \.self) { option in
            Specimen("\(setting): \(option)") {
                content.environment(\.dsTheme, theme.overriding(component, [setting: option, "renderer": ""]))
            }
        }
    }
}

private struct InputsOverview: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        InputDemo("hello@example.com") { text in
            DSFormField("Email", helper: "We only write when a trip changes.") {
                DSTextInput(text: text, placeholder: "Email address", kind: .email, adornment: .leadingIcon)
            }
        }
        InputDemo("") { DSSearchField(text: $0, placeholder: "Search places", clearLabel: "Clear") }
        HStack(spacing: theme.space.lg) {
            InputDemo(true) { DSSwitch(isOn: $0, accessibilityLabel: "Notifications") }
            InputDemo(false) { DSSwitch(isOn: $0, accessibilityLabel: "Sounds") }
            InputDemo(true) { DSCheckbox("Lamps", isChecked: $0) }
        }
        InputDemo("Day") { DSSegmentedControl(InputSamples.ranges, selection: $0, width: .fill, accessibilityLabel: "Range") }
        InputDemo(60.0) { DSSlider(value: $0, in: 0 ... 100, accessibilityLabel: "Volume") }
        InputDemo(Set(["Near water", "Garden"])) {
            DSChips(InputSamples.filters, selection: $0, layout: .wrap, accessibilityLabel: "Filters")
        }
    }
}

enum InputSamples {
    static let ranges = [
        DSInputOption("Day", icon: .sun), DSInputOption("Week", icon: .list), DSInputOption("Month", icon: .calendar),
    ]
    static let filters = [
        DSInputOption("Quiet", icon: .moon), DSInputOption("Near water"), DSInputOption("Garden", icon: .sun),
        DSInputOption("Workshop"), DSInputOption("Late"),
    ]
    static let travel = [DSInputOption("Train"), DSInputOption("Ferry"), DSInputOption("Bicycle")]
    static let rooms = [DSInputOption("Kitchen"), DSInputOption("Balcony"), DSInputOption("Studio")]
}

private struct TextInputSpecimens: View {
    var body: some View {
        SpecimenSection("States") {
            Specimen("empty") { field("") }
            Specimen("filled") { field("Weekend trip") }
            Specimen("focused") { field("Weekend trip").dsPreviewState(.focused) }
            Specimen("disabled") { field("Weekend trip").disabled(true) }
            Specimen("error") { InputDemo("hello@example") { DSTextInput(text: $0, placeholder: "Email address", kind: .email, isError: true) } }
            Specimen("readOnly") { InputDemo("Weekend trip") { DSTextInput(text: $0, isReadOnly: true, accessibilityLabel: "List") } }
        }
        SpecimenSection("Adornment") {
            ForEach(DSTextInput.Adornment.allCases, id: \.self) { adornment in
                Specimen(adornment.rawValue) {
                    InputDemo("Weekend trip") { DSTextInput(text: $0, placeholder: "Name this list", adornment: adornment, clearLabel: "Clear") }
                }
            }
        }
        SpecimenSection("Kind") {
            Specimen("plain") { field("Weekend trip") }
            Specimen("secure") { InputDemo("paper-lantern") { DSTextInput(text: $0, placeholder: "Password", kind: .secure, adornment: .leadingIcon) } }
            Specimen("number") { InputDemo("24") { DSTextInput(text: $0, placeholder: "Amount", kind: .number, adornment: .leadingIcon) } }
            Specimen("email") { InputDemo("") { DSTextInput(text: $0, placeholder: "Email address", kind: .email, adornment: .leadingIcon) } }
        }
        SpecimenSection("Every field a style can pick") {
            InputSettingOptions(component: "textInput", setting: "field", options: ["outlined", "filled", "underlined"]) { field("Weekend trip") }
        }
    }

    private func field(_ text: String) -> some View {
        InputDemo(text) { DSTextInput(text: $0, placeholder: "Name this list") }
    }
}

private struct TextAreaSpecimens: View {
    private static let note = "Pack the small tent, two lamps and the blue rope."
    private static let longNote = """
    Pack the small tent, two lamps and the blue rope.
    Check the weather the night before.
    Leave by eight and stop for bread on the way.
    """

    var body: some View {
        SpecimenSection("States") {
            Specimen("empty") { area("") }
            Specimen("filled") { area(Self.note) }
            Specimen("focused") { area(Self.note).dsPreviewState(.focused) }
            Specimen("disabled") { area(Self.note).disabled(true) }
            Specimen("error") { InputDemo(Self.note) { DSTextArea(text: $0, limit: 120, isError: true, accessibilityLabel: "Note") } }
        }
        SpecimenSection("Growth, long text") {
            ForEach(DSTextArea.Growth.allCases, id: \.self) { growth in
                Specimen(growth.rawValue) {
                    InputDemo(Self.longNote) { DSTextArea(text: $0, growth: growth, limit: 200, accessibilityLabel: "Note") }
                }
            }
            Specimen("counter") { InputDemo(Self.note) { DSTextArea(text: $0, counter: "Saved", accessibilityLabel: "Note") } }
        }
    }

    private func area(_ text: String) -> some View {
        InputDemo(text) { DSTextArea(text: $0, placeholder: "Add a note", limit: 120, accessibilityLabel: "Note") }
    }
}

private struct SearchFieldSpecimens: View {
    var body: some View {
        SpecimenSection("States") {
            Specimen("empty") { field("") }
            Specimen("filled") { field("harbour") }
            Specimen("focused") { field("harbour").dsPreviewState(.focused) }
            Specimen("disabled") { field("harbour").disabled(true) }
        }
        SpecimenSection("Every field a style can pick") {
            InputSettingOptions(component: "searchField", setting: "field", options: ["filled", "outlined", "underlined", "inverse"]) {
                field("harbour")
                field("")
            }
        }
    }

    private func field(_ text: String) -> some View {
        InputDemo(text) { DSSearchField(text: $0, placeholder: "Search places", clearLabel: "Clear") }
    }
}

private struct FormFieldSpecimens: View {
    private static let helper = "We only write when a trip changes."

    var body: some View {
        SpecimenSection("Requirement") {
            ForEach(DSFormField<EmptyView>.Requirement.allCases, id: \.self) { requirement in
                Specimen(requirement.rawValue) { field(requirement) }
            }
        }
        SpecimenSection("States") {
            Specimen("enabled") { field() }
            Specimen("error") {
                InputDemo("hello@example") { text in
                    DSFormField("Email", helper: Self.helper, error: "Enter a full address, like name@example.com.") {
                        DSTextInput(text: text, kind: .email)
                    }
                }
            }
            Specimen("disabled") { field().disabled(true) }
        }
        SpecimenSection("Other inputs") {
            Specimen("textArea") {
                InputDemo("Pack the small tent.") { text in
                    DSFormField("Note", requirement: .optional, requirementLabel: "Optional", helper: "Shown to everyone on the trip.") { DSTextArea(text: text, limit: 120) }
                }
            }
            Specimen("select") {
                InputDemo(String?.some("Balcony")) { room in
                    DSFormField("Room", helper: "You can change it later.") {
                        DSSelect(InputSamples.rooms, selection: room, placeholder: "Choose a room")
                    }
                }
            }
        }
    }

    private func field(_ requirement: DSFormFieldRequirement = .none) -> some View {
        InputDemo("hello@example.com") { text in
            DSFormField("Email", requirement: requirement, requirementLabel: requirement.rawValue.capitalized, helper: Self.helper) { DSTextInput(text: text, kind: .email) }
        }
    }
}

private struct SelectSpecimens: View {
    var body: some View {
        ForEach(DSSelectShape.allCases, id: \.self) { shape in
            SpecimenSection("States, \(shape.rawValue)") {
                Specimen("empty") { select(nil, shape) }
                Specimen("filled") { select("Balcony", shape) }
                Specimen("open") { select("Balcony", shape).dsSelectShowsOpen() }
                Specimen("disabled") { select("Balcony", shape).disabled(true) }
                Specimen("error") { select(nil, shape, isError: true) }
            }
        }
        SpecimenSection("Every indicator a style can pick") {
            InputSettingOptions(component: "select", setting: "indicator", options: ["chevron", "caret", "arrows"]) { select("Balcony", .field) }
        }
    }

    private func select(_ room: String?, _ shape: DSSelectShape, isError: Bool = false) -> some View {
        InputDemo(room) {
            DSSelect(InputSamples.rooms, selection: $0, placeholder: "Choose a room", shape: shape, isError: isError, accessibilityLabel: "Room")
        }
    }
}
