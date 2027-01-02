import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The controls people choose with.
extension InputsPages {
    static let choices: [String: SpecimenPage] = [
        "switch": SpecimenPage(extra: [
            ExtraBlock(
                "on",
                ExtraItem("pressed") { toggle(true).dsPreviewState(.pressed) },
                ExtraItem("focused") { toggle(true).dsPreviewState(.focused) },
                ExtraItem("disabled") { toggle(true).disabled(true) }
            ),
        ]) { toggle($0.state == "on") },
        "checkbox": SpecimenPage(extra: [
            ExtraBlock(
                "checked",
                ExtraItem("pressed") { box(.checked).dsPreviewState(.pressed) },
                ExtraItem("focused") { box(.checked).dsPreviewState(.focused) },
                ExtraItem("disabled") { box(.checked).disabled(true) }
            ),
        ]) { box(DSCheckbox.Value(rawValue: $0.state) ?? .unchecked) },
        // The state is that of the first option.
        "radioGroup": SpecimenPage { props in
            let selected: String? = ["unselected": nil, "selected": "Train"][props.state] ?? "Ferry"
            InputDemo(selected) {
                DSRadioGroup(options("Train", "Ferry", "Bicycle"), selection: $0, axis: props.variant("axis"), accessibilityLabel: "Travel by")
            }
        },
        "segmentedControl": SpecimenPage(isWide: { $0["width"] == "fill" }, extra: [
            ExtraBlock("count and unseen", ExtraItem(isWide: true) { counted }),
        ], settings: [
            ExtraBlock("segmentedControl", setting: "overflow", ["stack", "shrink"], isWide: true) { counted.frame(width: 200) },
            ExtraBlock("segmentedControl", setting: "thumbMotion", ["none", "slide"], isWide: true) { counted },
        ]) { props in
            InputDemo(props.state == "selected" ? "Week" : "Day") {
                DSSegmentedControl(
                    [DSInputOption("Day", icon: .sun), DSInputOption("Week", icon: .list), DSInputOption("Month", icon: .calendar)],
                    selection: $0, width: props.variant("width"), content: props.variant("content"), accessibilityLabel: "Range"
                )
            }
        },
        "slider": .wide(settings: [
            ExtraBlock("thumbSize: small, every thumb", smallThumb("round"), smallThumb("square"), smallThumb("bar")),
            slider("trackEnds", ["edge", "thumb"]), slider("thumbFill", ["color", "bg", "surface"]), slider("tick", ["line", "dot"]),
            slider("tickPassed", ["plain", "color"], ["tick": "dot"]), slider("defaultMark", ["large", "faint"], ["tick": "dot"]),
        ]) { slider($0.variant("kind")) },
        "stepper": SpecimenPage { props in
            InputDemo(["atMinimum": 1, "atMaximum": 9][props.state] ?? 2) { DSStepper(value: $0, in: 1 ... 9, accessibilityLabel: "Guests") }
        },
        "chips": .wide(extra: [
            ExtraBlock("leading", ExtraItem("scroll", isWide: true) { LedChips() }, ExtraItem("wrap", isWide: true) { LedChips(layout: .wrap) }),
            ExtraBlock("size: mini, wrap", ExtraItem("two lines", isWide: true) {
                InputDemo(String?.some("Quiet")) {
                    DSChips(ChipsSample.filters + ChipsSample.more, selection: $0, layout: .wrap, size: .mini, accessibilityLabel: "Filters")
                }
            }),
            ExtraBlock("leadingDot", ExtraItem(isWide: true) {
                InputDemo(String?.some("Coast")) {
                    DSChips([
                        DSInputOption("Coast", dot: Color(red: 0.71, green: 0.53, blue: 1)), DSInputOption("Harbour", dot: Color(red: 0.44, green: 0.85, blue: 0.55)),
                    ], selection: $0, layout: .wrap, accessibilityLabel: "Labels")
                }
            }),
        ], settings: [
            ExtraBlock("chips", setting: "fill", ["outline", "tonal", "surface", "quiet", "ghost", "soft"], isWide: true) { LedChips(isLed: false) },
            ExtraBlock("chips", setting: "selectedStroke", ["none", "thick"], isWide: true) { LedChips(isLed: false).specimenSettings("chips", ["selectedFill": "outline"]) },
            ExtraBlock("chips", setting: "glyphSize", ["iconSm", "between", "iconMd"], isWide: true) { LedChips() },
            ExtraBlock("chips", setting: "glyphGap", ["xs", "sm", "md"], isWide: true) { LedChips() },
            ExtraBlock("chips", setting: "selectedFill", ["solid", "tonal", "outline", "neutral", "surface"], isWide: true) { LedChips(isLed: false) },
            ExtraBlock("chips", setting: "padY", ["xxs", "sm"], isWide: true) { LedChips(isLed: false) },
            ExtraBlock("chips", setting: "lineColor", ["auto", "borderSoft"], isWide: true) { LedChips(isLed: false) },
            ExtraBlock("chips", setting: "disabledLook", ["fade", "plain"], isWide: true) { LedChips(isLed: false).disabled(true) },
            ExtraBlock("chips", setting: "leadingGap", ["xs", "md", "xl"], isWide: true) { LedChips() },
        ]) { ChipsSample(props: $0) },
    ]

    private static func options(_ labels: String...) -> [DSInputOption<String>] { labels.map { DSInputOption($0, label: $0) } }

    private static var counted: some View {
        InputDemo("Open") {
            DSSegmentedControl([
                DSInputOption("Open", label: "Open", count: 2), DSInputOption("Closed", label: "Closed", count: 12, isUnseen: true, unseenLabel: "new"),
            ], selection: $0, width: .fill, accessibilityLabel: "Trips")
        }
    }

    private static func toggle(_ isOn: Bool) -> some View { InputDemo(isOn) { DSSwitch(isOn: $0, accessibilityLabel: "Notifications") } }

    private static func box(_ value: DSCheckbox.Value) -> some View { InputDemo(value) { DSCheckbox("Send me the plan", value: $0) } }

    private static func slider(_ kind: DSSlider.Kind) -> some View {
        // The nearest of five steps.
        InputDemo(kind == .stepped ? 50.0 : 60.0) { DSSlider(value: $0, in: 0 ... 100, kind: kind, steps: 5, accessibilityLabel: "Volume") }
    }

    /// A small step of its own is the usual one.
    private static func slider(_ setting: String, _ values: [String], _ others: [String: String] = [:]) -> ExtraBlock {
        ExtraBlock("slider", setting: setting, values, isWide: true) {
            InputDemo(75.0) { DSSlider(value: $0, in: 0 ... 100, kind: .stepped, steps: 5, defaultStep: 1, accessibilityLabel: "Volume") }
                .specimenSettings("slider", others)
        }
    }

    private static func smallThumb(_ thumb: String) -> ExtraItem {
        ExtraItem(thumb, isWide: true) { slider(.stepped).specimenSettings("slider", ["thumbSize": "small", "thumb": thumb]) }
    }
}

private struct LedChips: View {
    var layout = DSChipsLayout.scroll
    var isLed = true

    var body: some View {
        InputDemo(String?.some("Near water")) {
            DSChips(ChipsSample.filters, selection: $0, layout: layout, accessibilityLabel: "Filters") {
                if isLed { DSAvatar("RO", content: .image, source: .sample(.five), accessibilityLabel: "Robin") }
            }
        }
    }
}

struct ChipsSample: View {
    let props: SpecimenProps

    static let more = ["Open all year", "Dogs welcome", "Showers", "Near a station"].map { DSInputOption($0) }
    static let filters = [
        DSInputOption("Quiet", icon: .moon), DSInputOption("Near water"), DSInputOption("Garden", icon: .sun),
        DSInputOption("Workshop"), DSInputOption("Late"),
    ]

    var body: some View {
        let layout: DSChipsLayout = props.variant("layout"), isSelected = props.state == "selected"
        switch props["selection"] {
        case "single":
            InputDemo(String?.some(isSelected ? "Quiet" : "Near water")) {
                DSChips(Self.filters, selection: $0, layout: layout, size: props.variant("size"), accessibilityLabel: "Filters")
            }
        case "multiple":
            InputDemo(Set(["Near water", "Garden"] + (isSelected ? ["Quiet"] : []))) {
                DSChips(Self.filters, selection: $0, layout: layout, size: props.variant("size"), accessibilityLabel: "Filters")
            }
        default:
            DSChips(Self.filters, layout: layout, size: props.variant("size"), accessibilityLabel: "Filters") { _ in }
        }
    }
}
