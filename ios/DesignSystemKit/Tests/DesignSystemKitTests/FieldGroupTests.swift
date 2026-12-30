import SwiftUI
import Testing
@testable import DesignSystemKit

/// Field Group, and what the single fields take from the same rounds.
@MainActor
struct FieldGroupTests {
    private func made(_ components: [String: [String: String]] = [:], _ red: [DSColorRole] = [], looks: [String: Any] = [:]) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": components, "looks": looks]))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func marked(_ view: some View, _ theme: DSTheme) throws -> (red: CGRect, size: CGSize) {
        let image = try picture(view, width: 300, theme: theme)
        return try (red(image), CGSize(width: image.width, height: image.height))
    }

    private func input(_ text: String = "Mill Lane 4", isError: Bool = false) -> DSTextInput {
        DSTextInput(text: .constant(text), placeholder: "Where to?", isError: isError, isReadOnly: true, accessibilityLabel: "From")
    }

    private func group(_ count: Int = 2, rail: DSFieldGroupRail = .none, error: String? = nil) -> DSFieldGroup {
        DSFieldGroup(fields: (0 ..< count).map { index in DSGroupField(error: index == 0 ? error : nil) { input() } }, rail: rail, accessibilityLabel: "Trip")
    }

    // MARK: Text Input

    @Test func aFieldHasAGroundAndAColourInUse() throws {
        for (word, role) in [("surface", DSColorRole.surface), ("bg", .bg), ("deep", .bgDeep)] {
            for field in ["filled", "outlined"] {
                let theme = try made(["textInput": ["fieldFill": word, "field": field]])
                #expect(DSFieldLook(input: theme.component("textInput")).fill(theme).background == theme.colors[role], "\(word), \(field)")
            }
            let line = try made(["textInput": ["fieldFill": word, "field": "underlined"]])
            #expect(DSFieldLook(input: line.component("textInput")).fill(line).background == nil)
        }
        for (word, role) in [("accent", DSColorRole.accent), ("focus", .focus)] {
            for other in [DSColorRole.accent, .focus] {
                let theme = try made(["textInput": ["focusColor": word]], [other])
                #expect(try marked(input().environment(\.dsPreviewState, .focused), theme).red.isNull == (other != role), "\(word), \(other)")
            }
        }
    }

    @Test func aFieldTakesALook() throws {
        let theme = try made(["textInput": ["focusColor": "focus"]], [.accent], looks: ["textInput": ["quiet": ["focusColor": "accent"]]])
        func isRed(_ look: DSTextInputLook?) throws -> Bool {
            try !marked(DSTextInput(text: .constant("Pier"), isReadOnly: true, look: look).environment(\.dsPreviewState, .focused), theme).red.isNull
        }
        #expect(try isRed(.quiet) && !isRed(nil) && !isRed(.own("test.other")))
    }

    // MARK: Search Field

    @Test func onlyThePlaceholderStandsInTheMiddle() throws {
        func alignment(_ text: String, _ word: String) throws -> TextAlignment {
            DSSearchField.alignment(text, in: try made(["searchField": ["align": word]]))
        }
        #expect(try alignment("", "center") == .center && alignment("harbour", "center") == .leading && alignment("", "start") == .leading)
    }

    /// On an inverse field `primary` may be the colour of the field.
    @Test func aPrimaryButtonChangesPlacesWithAnInverseField() throws {
        func isRed(_ part: some View, _ role: DSColorRole, _ color: String = "primary", _ tone: DSSearchField.Tone = .default) throws -> Bool {
            let theme = try made(["searchField": ["field": "inverse"], "button": ["primaryColor": color, "primaryFill": "solid", "text": "title"], "iconButton": ["primaryColor": color]])
            // The words of the field itself have this colour too, so the button stands alone here.
            let red = theme.with(colors: theme.colors.replacing([role: .red]), wash: nil)
            return try !marked(part.environment(\.dsEndPlace, DSEndPlace(height: 44, edge: 12, step: 4, ink: tone == .default ? red.colors.textInverse : nil)), red).red.isNull
        }
        let button = DSButton("HHH", size: .compact) {}, icon = DSIconButton(.stop, accessibilityLabel: "", emphasis: .primary, size: .large) {}
        for (name, part) in [("button", AnyView(button)), ("icon", AnyView(icon))] {
            #expect(try isRed(part, .textInverse), "the fill of \(name)")
            #expect(try isRed(part, .surfaceInverse), "the words of \(name)")
            #expect(try !isRed(part, .primary))
            #expect(try isRed(part, .accent, "accent") && !isRed(part, .textInverse, "accent"), "another colour stays")
            #expect(try isRed(part, .primary, "primary", .quiet), "a quiet field is not inverse")
        }
    }

    // MARK: Code Input

    @Test func aPinIsARowOfDots() throws {
        let code = ["codeInput": ["field": "dots", "gap": "sm"]]
        func dots(_ value: String, _ role: DSColorRole, _ settings: [String: String] = [:], isError: Bool = false) throws -> (red: CGRect, size: CGSize) {
            try marked(DSCodeInput(value: .constant(value), length: .four, isError: isError), made(["codeInput": code["codeInput"]!.merging(settings) { $1 }], [role]))
        }
        let theme = try made(code), side = theme.size.iconSm, all = side * 4 + theme.space.sm * 3
        let empty = try dots("", .borderControl), two = try dots("24", .text), rest = try dots("24", .borderControl)
        #expect(abs(empty.red.width - all) <= 1 && abs(empty.red.midX - 150) <= 1 && empty.red.height == side, "\(empty)")
        #expect(empty.size.height == theme.size.touch)
        #expect(abs(two.red.width - side * 2 - theme.space.sm) <= 1 && two.red.minX == empty.red.minX, "\(two)")
        #expect(abs(rest.red.maxX - empty.red.maxX) <= 1 && rest.red.minX > two.red.maxX)
        #expect(try !dots("24", .success, ["dotColor": "success"]).red.isNull && dots("24", .success).red.isNull)
        #expect(try abs(dots("24", .danger, isError: true).red.width - all) <= 1)
        #expect(try !differ(
            picture(DSCodeInput(value: .constant("1234"), length: .four), width: 300, theme: theme), picture(DSCodeInput(value: .constant("9876"), length: .four), width: 300, theme: theme)
        ), "never which digit")
    }

    // MARK: Field Group

    @Test func rowsShareOneBox() throws {
        let look = ["field": "outlined", "stroke": "thin", "height": "controlLg"]
        let theme = try made(["textInput": look, "fieldGroup": ["divider": "none"]], [.borderControl]), (line, size) = try marked(group(), theme)
        #expect(size.height == theme.size.controlLg * 2 && line.size == size, "\(line), \(size)")
        // Nothing of the line runs between the rows.
        let image = try picture(group(), width: 300, theme: theme), middle = try #require(image.cropping(to: CGRect(x: 40, y: 20, width: 200, height: image.height - 40)))
        #expect(try red(middle).isNull)
    }

    @Test func aLineStandsBetweenRows() throws {
        func line(_ divider: String, _ rail: DSFieldGroupRail = .none, rows: Int = 2) throws -> CGRect {
            try marked(group(rows, rail: rail), made(["textInput": ["field": "outlined", "padX": "md"], "fieldGroup": ["divider": divider]], [.border])).red
        }
        let theme = try made(), pad = theme.space.md
        let inset = try line("inset"), marks = try line("inset", .marks)
        #expect(inset.minX == pad && inset.maxX == 300 - pad, "\(inset)")
        #expect(marks.minX == pad * 2 + theme.size.iconSm && marks.maxX == inset.maxX, "\(marks)")
        #expect(try line("full").width >= 298 && line("none").isNull && line("inset", rows: 1).isNull)
    }

    @Test func theRailJoinsTheMarks() throws {
        let settings = ["textInput": ["field": "outlined", "padX": "md"], "fieldGroup": ["startMark": "accent"]]
        let theme = try made(settings), side = theme.size.iconSm
        let first = try marked(group(3, rail: .marks), made(settings, [.accentText])).red
        #expect(first.minX == theme.space.md && first.width == side && first.height == side, "\(first)")
        #expect(try marked(group(3, rail: .marks), made(["textInput": ["field": "outlined"]], [.accentText])).red.isNull)
        let empty = DSFieldGroup(fields: (0 ..< 3).map { _ in DSGroupField { input("") } }, rail: .marks)
        let rail = try marked(empty, made(["textInput": ["field": "outlined", "padX": "md"], "fieldGroup": [:]], [.text])).red
        let row = theme.component("fieldGroup").size("height")
        #expect(rail.width == side && abs(rail.minY - (row - side) / 2) <= 1 && abs(rail.maxY - (row * 2.5 + side / 2)) <= 1, "\(rail)")
        let mirrored = try marked(empty.environment(\.layoutDirection, .rightToLeft), made(["textInput": ["field": "outlined", "padX": "md"]], [.text])).red
        #expect(mirrored.maxX == 300 - theme.space.md)
    }

    /// Without padding the words stand a small step from the marks, and so does the line between two rows.
    @Test func anUnderlinedGroupKeepsARoomAfterTheRail() throws {
        func reach(_ role: DSColorRole, _ rail: DSFieldGroupRail = .marks) throws -> CGRect {
            let theme = try made(["textInput": ["field": "underlined"], "fieldGroup": ["divider": "inset"]], [role])
            let fields = (0 ..< 2).map { _ in DSGroupField { DSTextInput(text: .constant("HHH"), leadingIcon: .stop, isReadOnly: true) } }
            let image = try picture(DSFieldGroup(fields: fields, rail: rail), width: 300, theme: theme)
            // After the marks, which are in the colour of the words.
            let from = rail == .marks && role == .text ? Int(theme.size.iconSm) + 1 : 0
            return try red(#require(image.cropping(to: CGRect(x: from, y: 0, width: image.width - from, height: image.height)))).offsetBy(dx: CGFloat(from), dy: 0)
        }
        let theme = try made(), start = theme.size.iconSm + theme.space.sm
        #expect(try reach(.border).minX == start && reach(.border).maxX == 300 && reach(.border, .none).minX == 0)
        #expect(try abs(reach(.text).minX - start) <= 2 && reach(.text, .none).minX <= 2)
    }

    /// The Form Field's error is about all fields.
    @Test func anErrorOnTheFormIsThatOfTheWholeBox() throws {
        let theme = try made(["textInput": ["field": "outlined"], "fieldGroup": ["divider": "none"]], [.danger])
        for phase in [nil, DSPreviewState.focused] {
            let fields = (0 ..< 2).map { index in DSGroupField { input().environment(\.dsPreviewState, index == 0 ? phase : nil) } }
            func form(_ error: String?) -> some View { DSFormField("Trip", helper: "Two places", error: error) { DSFieldGroup(fields: fields) } }
            #expect(try marked(form("Closed"), theme).red.width == 300 && marked(form(nil), theme).red.isNull, "\(String(describing: phase))")
        }
        let wrong = DSFormContext(label: "Trip", note: "Closed", isError: true, requirement: nil), helped = DSFormContext(label: "Trip", note: "Two places", isError: false, requirement: nil)
        #expect(DSFieldGroup.context(nil, in: wrong).note == "Closed" && DSFieldGroup.context("Too far", in: wrong).note == "Too far")
        #expect(DSFieldGroup.context(nil, in: helped).note == nil && DSFieldGroup.context(nil, in: wrong).label == nil)
    }

    @Test func theBoxMayReachPastTheText() throws {
        let theme = try made(["textInput": ["field": "outlined", "stroke": "thin"], "fieldGroup": ["outset": "sm", "divider": "none"]], [.borderControl])
        #expect(try marked(group().padding(.horizontal, 40), theme).red.width == 220 + theme.space.sm * 2)
    }

    /// One line round the whole, while any row is in use.
    @Test func theBoxHasTheLineOfTheRowInUse() throws {
        let settings = ["textInput": ["field": "outlined", "focusStroke": "thick"], "fieldGroup": ["divider": "none"]]
        func pair(wrong: Int? = nil) -> DSFieldGroup {
            DSFieldGroup(fields: (0 ..< 2).map { index in
                DSGroupField { input("Pier", isError: index == wrong).environment(\.dsPreviewState, index == 1 ? .focused : nil) }
            })
        }
        let line = try marked(pair(), made(settings, [.focus]))
        #expect(line.red.size == line.size, "\(line)")
        #expect(try marked(group(), made(settings, [.focus])).red.isNull)
        #expect(try marked(pair(wrong: 1), made(settings, [.danger])).red.width == 300, "the one in use is wrong")
        #expect(try marked(pair(wrong: 0), made(settings, [.danger])).red.isNull, "another one is")
        #expect(try marked(group(error: "Too far"), made(settings, [.danger])).red.width == 300)
    }

    @Test func errorsStandUnderTheBoxInTheOrderOfTheRows() throws {
        let theme = try made(["textInput": ["field": "outlined"]]), plain = try marked(group(), theme).size.height
        let one = try marked(group(error: "Too far"), theme).size.height
        let two = try marked(DSFieldGroup(fields: ["Too far", "Closed"].map { error in DSGroupField(error: error) { input() } }), theme).size.height
        #expect(one > plain && abs(two - one - (one - plain)) <= 1, "\(plain), \(one), \(two)")
    }

    @Test func aSelectStandsInAGroupToo() throws {
        let theme = try made(["textInput": ["field": "outlined", "stroke": "thin"], "fieldGroup": ["divider": "none"]], [.borderControl])
        let days = DSFieldGroup(fields: ["First day", "Last day"].map { name in
            DSGroupField { DSSelect([DSInputOption("Friday")], selection: .constant("Friday"), placeholder: name, accessibilityLabel: name) }
        })
        let (line, size) = try marked(days, theme)
        #expect(size.height == theme.component("fieldGroup").size("height") * 2 && line.size == size, "\(size), \(line)")
    }
}
