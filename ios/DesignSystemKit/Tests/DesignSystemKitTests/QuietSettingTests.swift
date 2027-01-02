import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// The quiet ground, the soft hairline, a field's own line and placeholder, and corners and heights between two steps.
@MainActor
struct QuietSettingTests {
    /// The role a setting names is red and nothing else is, so red shows only when the setting is drawn.
    private func theme(_ id: String, _ settings: [String: String], red role: DSColorRole) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": [id: settings]]))
        return theme.with(colors: theme.colors.replacing([role: .red]), wash: nil)
    }

    /// Each component with what a setting needs to show, the setting, its word and the role that word names.
    @Test(arguments: [
        ("listGroup", ["container": "card"], "fill", "quiet", DSColorRole.surfaceQuiet),
        ("listGroup", ["separator": "divider", "stroke": "none"], "separatorColor", "borderSoft", .borderSoft),
        ("picker", ["container": "card"], "fill", "quiet", .surfaceQuiet),
        ("picker", ["separator": "divider"], "separatorColor", "borderSoft", .borderSoft),
        ("card", [:], "fill", "quiet", .surfaceQuiet),
        ("dialog", [:], "fill", "quiet", .surfaceQuiet),
        ("modal", [:], "fill", "quiet", .surfaceQuiet),
        ("divider", [:], "color", "borderSoft", .borderSoft),
        ("topBar", ["rule": "thick", "ruleAlways": "true"], "ruleColor", "borderSoft", .borderSoft),
        ("textInput", ["field": "filled", "stroke": "thick"], "lineColor", "borderSoft", .borderSoft),
        ("textInput", [:], "placeholderColor", "textFaint", .textFaint),
        ("searchField", ["field": "filled", "stroke": "thick"], "lineColor", "borderSoft", .borderSoft),
        ("searchField", ["field": "filled"], "fieldFill", "deep", .bgDeep),
    ])
    func aWordDrawsItsRole(id: String, needs: [String: String], key: String, word: String, role: DSColorRole) throws {
        let usual = try #require(DSLibrary.shared.catalog.component(id)?.settings[key]?.default)
        func isRed(_ word: String) throws -> Bool {
            let theme = try theme(id, needs.merging([key: word]) { $1 }, red: role)
            return try !red(picture(specimen(id), width: 320, theme: theme)).isNull
        }
        #expect(try isRed(word) && !isRed(usual), "\(id).\(key)")
    }

    @Test func thePlaceholderOfASearchFieldHasItsOwnColour() throws {
        for (id, input) in [("textInput", true), ("searchField", false)] {
            let theme = try theme(id, ["placeholderColor": "textFaint"], red: .textFaint)
            #expect((DSFieldLook(input: theme.component("textInput")).placeholder == .textFaint) == input)
            #expect((DSFieldLook(search: theme).placeholder == .textFaint) != input)
        }
    }

    /// Text Area, Select and Field Group follow Text Input. Input Chips has a ground of its own.
    @Test func theOtherFieldsFollowTextInput() throws {
        let theme = try theme("textInput", ["field": "filled", "fieldFill": "deep", "lineColor": "borderSoft", "placeholderColor": "textFaint"], red: .bgDeep)
        for id in ["textArea", "select", "fieldGroup"] {
            let look = DSFieldLook(input: theme.component(id))
            #expect(look.ground == .deep && look.line == .borderSoft && look.placeholder == .textFaint, "\(id)")
        }
        func isRed(_ theme: DSTheme) throws -> Bool {
            try !red(picture(DSInputChips(tokens: .constant([]), placeholder: "Add") { $0 }, width: 300, theme: theme)).isNull
        }
        #expect(try !isRed(theme) && isRed(theme.overriding("inputChips", ["fieldFill": "deep"])))
    }

    @Test func theRaisedSegmentCanHaveThePagesColour() throws {
        for (word, role) in [("raised", DSColorRole.surfaceRaised), ("bg", .bg)] {
            for other in [DSColorRole.surfaceRaised, .bg] {
                let theme = try theme("segmentedControl", ["indicator": "raised", "track": "sunken", "thumbFill": word], red: other)
                #expect(try red(picture(segments, width: 300, theme: theme)).isNull == (other != role), "\(word), \(other)")
            }
        }
    }

    @Test func cornersAndHeightsBetweenTwoSteps() throws {
        let theme = try DSTheme(style: testStyle([:]))
        for id in ["actionTile", "codeSnippet", "dialog", "floatingDock", "segmentedControl"] {
            #expect(theme.sizing(id, ["radius": 11]).component(id).radius("radius") == 11, "\(id)")
            #expect(theme.component(id).radius("radius") != 11, "\(id)")
        }
        #expect(theme.component("card").radius("radius") > 0, "one that takes no such size")
        #expect(theme.sizing("dialog", ["radius": 11]).overriding("dialog", ["radius": "md"]).component("dialog").radius("radius") == theme.shape.md, "a step that is asked for")
        let low = theme.overriding("segmentedControl", ["height": "controlMd"])
        #expect(try picture(segments, width: 300, theme: low.sizing("segmentedControl", ["height": 36])).height == 36)
        #expect(try picture(segments, width: 300, theme: low).height == Int(theme.size.controlMd))
    }

    private var segments: some View {
        DSSegmentedControl([DSInputOption("Day"), DSInputOption("Week")], selection: .constant("Day"), width: .fill, accessibilityLabel: "Range")
    }

    @ViewBuilder private func specimen(_ id: String) -> some View {
        switch id {
        case "listGroup":
            DSListGroup {
                DSText("Harbour")
                DSText("Garden")
            }
        case "picker": DSPicker(options: [DSPickerOption("Harbour"), DSPickerOption("Garden")], selection: .constant(nil), accessibilityLabel: "Place")
        case "card": DSCard("Harbour")
        case "dialog": DSDialog("Leave?", message: "Nothing is saved.", actions: []).frame(height: 400)
        case "modal": DSModal("Trip", leadingLabel: "Close", onDismiss: {}) { DSText("Harbour") }.frame(height: 400)
        case "divider": DSDivider()
        case "topBar": DSTopBar("Trip")
        default: RestingField(isSearch: id == "searchField")
        }
    }

    /// A field without its system text field, which a picture cannot draw.
    private struct RestingField: View {
        let isSearch: Bool
        @Environment(\.dsTheme) private var theme

        var body: some View {
            let look = isSearch ? DSFieldLook(search: theme) : DSFieldLook(input: theme.component("textInput"))
            theme.placeholder("Harbour", look).dsTextStyle(look.text).dsFieldFrame(look, DSFieldStatus())
        }
    }
}
