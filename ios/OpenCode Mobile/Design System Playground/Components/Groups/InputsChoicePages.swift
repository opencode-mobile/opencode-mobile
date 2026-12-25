import DesignSystemKit
import SwiftUI

struct SwitchSpecimens: View {
    var body: some View {
        SpecimenSection("States") {
            SpecimenFlow {
                Specimen("off") { toggle(false) }
                Specimen("on") { toggle(true) }
                Specimen("pressed") { toggle(false).dsPreviewState(.pressed) }
                Specimen("focused") { toggle(false).dsPreviewState(.focused) }
                Specimen("disabled") { toggle(false).disabled(true) }
            }
        }
        SpecimenSection("States, on") {
            SpecimenFlow {
                Specimen("pressed") { toggle(true).dsPreviewState(.pressed) }
                Specimen("focused") { toggle(true).dsPreviewState(.focused) }
                Specimen("disabled") { toggle(true).disabled(true) }
            }
        }
        SpecimenSection("Settings a style can pick, default drawing") {
            SpecimenFlow {
                InputSettingOptions(component: "switch", setting: "thumb", options: ["inset", "flush"]) { toggle(true) }
                InputSettingOptions(component: "switch", setting: "onColor", options: ["accent", "primary", "success"]) { toggle(true) }
            }
        }
        CustomDrawings(component: "switch", renderers: ["slab.switch", "pebble.switch", "ledger.switch"]) {
            toggle(false)
            toggle(true)
        }
    }

    private func toggle(_ isOn: Bool) -> some View {
        InputDemo(isOn) { DSSwitch(isOn: $0, accessibilityLabel: "Notifications") }
    }
}

/// The library's custom drawings of a component, in the colours of the current style.
private struct CustomDrawings<Content: View>: View {
    let component: String
    let renderers: [String]
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Custom drawings") {
            ForEach(renderers, id: \.self) { renderer in
                Specimen(renderer) {
                    HStack(spacing: theme.space.lg) { content }
                        .environment(\.dsTheme, theme.overriding(component, ["renderer": renderer]))
                }
            }
        }
    }
}

struct CheckboxSpecimens: View {
    var body: some View {
        SpecimenSection("States") {
            SpecimenFlow {
                Specimen("unchecked") { box(.unchecked) }
                Specimen("checked") { box(.checked) }
                Specimen("indeterminate") { box(.indeterminate) }
                Specimen("pressed") { box(.unchecked).dsPreviewState(.pressed) }
                Specimen("focused") { box(.unchecked).dsPreviewState(.focused) }
                Specimen("disabled") { box(.unchecked).disabled(true) }
            }
        }
        SpecimenSection("States, checked") {
            SpecimenFlow {
                Specimen("pressed") { box(.checked).dsPreviewState(.pressed) }
                Specimen("focused") { box(.checked).dsPreviewState(.focused) }
                Specimen("disabled") { box(.checked).disabled(true) }
            }
        }
        SpecimenSection("Settings a style can pick") {
            SpecimenFlow {
                InputSettingOptions(component: "checkbox", setting: "mark", options: ["check", "fill", "cross"]) { box(.checked) }
                InputSettingOptions(component: "checkbox", setting: "onColor", options: ["accent", "primary"]) { box(.checked) }
            }
        }
    }

    private func box(_ value: DSCheckbox.Value) -> some View { InputDemo(value) { DSCheckbox("Send me the plan", value: $0) } }
}

struct RadioGroupSpecimens: View {
    var body: some View {
        SpecimenSection("Axis") {
            ForEach(DSRadioGroupAxis.allCases, id: \.self) { axis in
                Specimen(axis.rawValue) { group("Train", axis: axis) }
            }
        }
        SpecimenSection("States, on the first option") {
            Specimen("unselected") { group(nil) }
            Specimen("selected") { group("Train") }
            Specimen("pressed") { group("Ferry").dsPreviewState(.pressed) }
            Specimen("focused") { group("Ferry").dsPreviewState(.focused) }
            Specimen("disabled") { group("Ferry").disabled(true) }
        }
        SpecimenSection("Settings a style can pick") {
            InputSettingOptions(component: "radioGroup", setting: "mark", options: ["dot", "fill"]) { group("Train") }
            InputSettingOptions(component: "radioGroup", setting: "onColor", options: ["accent", "primary"]) { group("Train") }
        }
    }

    private func group(_ selection: String?, axis: DSRadioGroupAxis = .row) -> some View {
        InputDemo(selection) { DSRadioGroup(InputSamples.travel, selection: $0, axis: axis, accessibilityLabel: "Travel by") }
    }
}

struct SegmentedControlSpecimens: View {
    var body: some View {
        SpecimenSection("Width and content") {
            ForEach(DSSegmentedControlWidth.allCases, id: \.self) { width in
                Specimen(width.rawValue) { control(width: width) }
            }
            ForEach(DSSegmentedControlContent.allCases, id: \.self) { content in
                Specimen(content.rawValue) { control(content: content) }
            }
        }
        SpecimenSection("States") {
            Specimen("enabled") { control() }
            Specimen("selected") { control("Week") }
            Specimen("pressed") { control().dsPreviewState(.pressed) }
            Specimen("focused") { control().dsPreviewState(.focused) }
            Specimen("disabled") { control().disabled(true) }
        }
        SpecimenSection("Settings a style can pick") {
            InputSettingOptions(
                component: "segmentedControl", setting: "indicator", options: ["raised", "solid", "outline", "underline"]
            ) { control() }
            InputSettingOptions(component: "segmentedControl", setting: "track", options: ["sunken", "outline", "none"]) { control() }
        }
    }

    private func control(
        _ selection: String = "Day", width: DSSegmentedControlWidth = .hug, content: DSSegmentedControlContent = .label
    ) -> some View {
        InputDemo(selection) {
            DSSegmentedControl(InputSamples.ranges, selection: $0, width: width, content: content, accessibilityLabel: "Range")
        }
    }
}

struct ChipsSpecimens: View {
    var body: some View {
        SpecimenSection("Selection") {
            Specimen("single") { single("Near water") }
            Specimen("multiple") { multiple(["Near water", "Garden"]) }
            Specimen("none") { DSChips(InputSamples.filters, layout: .wrap, accessibilityLabel: "Filters") { _ in } }
        }
        SpecimenSection("Layout") {
            ForEach(DSChipsLayout.allCases, id: \.self) { layout in
                Specimen(layout.rawValue) { multiple(["Near water"], layout: layout) }
            }
        }
        SpecimenSection("States, on the first chip") {
            Specimen("enabled") { single("Near water") }
            Specimen("selected") { single("Quiet") }
            Specimen("pressed") { single("Near water").dsPreviewState(.pressed) }
            Specimen("focused") { single("Near water").dsPreviewState(.focused) }
            Specimen("disabled") { single("Near water").disabled(true) }
        }
        SpecimenSection("Settings a style can pick") {
            InputSettingOptions(component: "chips", setting: "fill", options: ["outline", "tonal", "surface"]) { single("Near water") }
            InputSettingOptions(component: "chips", setting: "selectedFill", options: ["solid", "tonal", "outline"]) { single("Near water") }
        }
    }

    private func single(_ selection: String?) -> some View {
        InputDemo(selection) { DSChips(InputSamples.filters, selection: $0, layout: .wrap, accessibilityLabel: "Filters") }
    }

    private func multiple(_ selection: Set<String>, layout: DSChipsLayout = .wrap) -> some View {
        InputDemo(selection) { DSChips(InputSamples.filters, selection: $0, layout: layout, accessibilityLabel: "Filters") }
    }
}

struct SliderSpecimens: View {
    var body: some View {
        ForEach(DSSlider.Kind.allCases, id: \.self) { kind in
            SpecimenSection("States, \(kind.rawValue)") {
                Specimen("enabled") { slider(kind) }
                Specimen("dragging") { slider(kind).dsPreviewState(.pressed) }
                Specimen("focused") { slider(kind).dsPreviewState(.focused) }
                Specimen("disabled") { slider(kind).disabled(true) }
            }
        }
        SpecimenSection("Settings a style can pick, default drawing") {
            InputSettingOptions(component: "slider", setting: "track", options: ["slim", "regular", "chunky"]) { slider(.continuous) }
            InputSettingOptions(component: "slider", setting: "thumb", options: ["round", "square", "bar"]) { slider(.continuous) }
            InputSettingOptions(component: "slider", setting: "color", options: ["accent", "primary"]) { slider(.continuous) }
        }
        CustomDrawings(component: "slider", renderers: ["ledger.slider"]) { slider(.continuous) }
    }

    private func slider(_ kind: DSSlider.Kind) -> some View {
        InputDemo(kind == .stepped ? 50.0 : 60.0) { DSSlider(value: $0, in: 0 ... 100, kind: kind, accessibilityLabel: "Volume") }
    }
}

struct StepperSpecimens: View {
    var body: some View {
        SpecimenSection("States") {
            SpecimenFlow {
                Specimen("enabled") { stepper(2) }
                Specimen("atMinimum") { stepper(1) }
                Specimen("atMaximum") { stepper(9) }
                Specimen("disabled") { stepper(2).disabled(true) }
            }
        }
        SpecimenSection("Settings a style can pick") {
            SpecimenFlow {
                InputSettingOptions(component: "stepper", setting: "fill", options: ["outline", "tonal", "surface"]) { stepper(2) }
            }
        }
    }

    private func stepper(_ value: Int) -> some View {
        InputDemo(value) { DSStepper(value: $0, in: 1 ... 9, accessibilityLabel: "Guests") }
    }
}
