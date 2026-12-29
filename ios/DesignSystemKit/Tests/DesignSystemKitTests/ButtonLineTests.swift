import SwiftUI
import Testing
@testable import DesignSystemKit

/// Lines, fills, dots and hidden words of buttons, and what Chips and a Select take from the same rounds.
@MainActor
struct ButtonLineTests {
    private func made(_ components: [String: [String: String]] = [:], _ red: [DSColorRole] = [], looks: [String: Any] = [:]) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": components, "looks": looks]))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func marked(_ view: some View, _ theme: DSTheme, width: CGFloat? = nil) throws -> (red: CGRect, size: CGSize) {
        let image = try picture(view, width: width, theme: theme)
        return try (red(image), CGSize(width: image.width, height: image.height))
    }

    // MARK: The line of an outline

    @Test func anOutlinesLineHasTheColourTheStyleNames() throws {
        let roles: [(String, DSColorRole)] = [("strong", .borderStrong), ("faint", .border), ("control", .borderControl), ("label", .accentText)]
        for (id, button) in [("button", AnyView(DSButton("", emphasis: .secondary) {})), ("iconButton", AnyView(DSIconButton(.plus, accessibilityLabel: "") {}))] {
            for (word, role) in roles {
                for (other, _) in roles {
                    let theme = try made([id: ["secondaryFill": "outline", "outlineColor": other, "secondaryColor": "accent", "stroke": "thin"]], [role])
                    let red = try marked(button, theme).red
                    // The line is as wide as the button; a glyph in the same colour is not.
                    #expect((red.width > theme.size.controlMd / 2) == (word == other), "\(id), \(other): \(word), \(red)")
                }
            }
            let tonal = try made([id: ["secondaryFill": "tonal", "outlineColor": "control", "stroke": "thin"]], [.borderControl])
            #expect(try marked(button, tonal).red.isNull, "only of an outline")
        }
    }

    /// The line between its two parts goes with it.
    @Test func aSplitButtonsLinesHaveTheColourToo() throws {
        for (word, role) in [("strong", DSColorRole.borderStrong), ("faint", .border), ("control", .borderControl), ("label", .accentText)] {
            let theme = try made(["button": ["secondaryFill": "outline", "outlineColor": word, "secondaryColor": "accent", "stroke": "thin"], "splitButton": ["separator": "thick"]], [role])
            let image = try picture(DSSplitButton("", emphasis: .secondary, menuAccessibilityLabel: "", isMenuOpen: .constant(false)) {}, theme: theme)
            #expect(try red(image).width == CGFloat(image.width), "\(word)")
            // Between the outer lines and before the glyph.
            let inner = try red(#require(image.cropping(to: CGRect(x: 4, y: 6, width: image.width - Int(theme.size.touch) + 2, height: 4))))
            #expect(!inner.isNull && inner.width <= 3, "\(word): \(inner)")
        }
    }

    // MARK: Little room

    /// Text does not grow with the text size on a Mac, so the row is narrow instead.
    @Test func buttonsThatShareALineGoUnderEachOtherBeforeAWordBreaks() throws {
        let theme = try made(["buttonGroup": ["gap": "sm", "join": "separate"]]), gap = theme.space.sm
        func height(_ width: CGFloat, _ words: [String], join: String = "separate") throws -> CGFloat {
            let theme = theme.overriding("buttonGroup", ["join": join])
            return try marked(DSButtonGroup(words.map { DSButtonGroupItem($0, trailingIcon: .search) {} }, distribution: .fill), theme, width: width).size.height
        }
        let least = try marked(DSButton("Gathering", trailingIcon: .search) {}, theme).size.width, one = try height(400, ["Gathering", "Gathering"])
        #expect(try height(2 * least + gap + 2, ["Gathering", "Gathering"]) == one)
        #expect(try height(2 * least + gap - 8, ["Gathering", "Gathering"]) == 2 * one + gap)
        // A label of two words takes two lines first, and joined buttons stay one shape.
        #expect(try height(2 * least + gap + 2, ["Gathering", "Gathering all"]) < 2 * one)
        #expect(try height(2 * least - 8, ["Gathering", "Gathering"], join: "attached") < 2 * one)
    }

    /// Also when they are one shape.
    @Test(arguments: ["separate", "attached"]) func glyphsOfButtonsThatShareALineKeepTheirSize(join: String) throws {
        let theme = try made(["buttonGroup": ["join": join]])
        func draw(_ growth: CGFloat?, _ distribution: DSButtonGroup.Distribution) throws -> CGImage {
            let group = DSButtonGroup(["One", "Two"].map { DSButtonGroupItem($0, leadingIcon: .search) {} }, distribution: distribution)
            return try picture(group.environment(\.dsIconGrowth, growth), width: 300, theme: theme)
        }
        #expect(try !differ(draw(nil, .fill), draw(1.6, .fill)))
        #expect(try differ(draw(nil, .hug), draw(1.6, .hug)), "a row that is only as wide as its words has the room")
    }

    // MARK: Button

    @Test func aButtonMayBeFilledWithTheSelectionColour() throws {
        let theme = try made(["button": ["primaryColor": "selection"]], [.selection])
        #expect(try !marked(DSButton("Go") {}, theme).red.isNull && marked(DSButton("Go") {}, made([:], [.selection])).red.isNull)
    }

    @Test func aButtonWithoutWordsIsAsWideAsItsGlyph() throws {
        let theme = try made()
        func width(_ words: DSButton.Words, _ icon: DSGlyph?, _ label: String = "Vote down") throws -> CGFloat {
            try marked(DSButton(label, words: words, leadingIcon: icon) {}, theme).size.width
        }
        #expect(try width(.hidden, .chevronDown) == theme.size.iconMd + theme.component("button").space("padX") * 2)
        #expect(try width(.hidden, nil) == width(.shown, nil), "without a glyph there is only the label")
        #expect(try width(.shown, .chevronDown) > width(.hidden, .chevronDown))
        #expect(try marked(DSButton("Vote down", words: .hidden, leadingIcon: .chevronDown) {}, theme).size.height == theme.size.controlLg)
    }

    @Test func aButtonWithoutWordsKeepsItsName() throws {
        let host = NSHostingView(rootView: DSButton("Vote down", words: .hidden, leadingIcon: .chevronDown) {}.drawnStill(in: try made()))
        host.frame = CGRect(x: 0, y: 0, width: 100, height: 60)
        let window = NSWindow(contentRect: host.frame, styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        host.layoutSubtreeIfNeeded()
        func labels(_ element: Any) -> [String] {
            guard let element = element as? NSObject else { return [] }
            let own = (element.value(forKey: "accessibilityLabel") as? String).flatMap { $0.isEmpty ? nil : $0 }
            return (own.map { [$0] } ?? []) + (element.value(forKey: "accessibilityChildren") as? [Any] ?? []).flatMap(labels)
        }
        #expect(labels(host) == ["Vote down"])
    }

    @Test func aDotTakesThePlaceOfTheGlyph() throws {
        let theme = try made()
        let dot = try marked(DSButton("Coast", emphasis: .secondary, leadingIcon: .plus, leadingDot: .red) {}, theme)
        #expect(abs(dot.red.width - 10) <= 1 && abs(dot.red.height - 10) <= 1, "\(dot.red)")
        let plain = try marked(DSButton("Coast", emphasis: .secondary) {}, theme).size.width
        #expect(dot.size.width - plain == 10 + theme.space.sm, "no glyph beside it")
        let chips = DSChips([DSInputOption("Coast", icon: .plus, dot: .red)], selection: .constant(String?.none), layout: .wrap, accessibilityLabel: "")
        #expect(try abs(marked(chips, theme).red.width - 10) <= 1)
        #expect(try !marked(DSButtonGroup([DSButtonGroupItem("Coast", leadingDot: .red) {}]), theme).red.isNull)
    }

    /// One shape with a line between, whatever the others in the style do.
    @Test func aLookJoinsAButtonGroup() throws {
        let theme = try made(["buttonGroup": ["join": "separate", "gap": "sm"], "button": ["secondaryFill": "outline", "stroke": "thin"]], looks: ["buttonGroup": ["joined": ["join": "attached"]]])
        let items = [DSButtonGroupItem("214", emphasis: .secondary, leadingIcon: .chevronUp) {}, DSButtonGroupItem("Vote down", emphasis: .secondary, words: .hidden, leadingIcon: .chevronDown) {}]
        func size(_ look: DSButtonGroupLook?) throws -> CGSize { try marked(DSButtonGroup(items, size: .compact, look: look), theme).size }
        let apart = try size(nil), joined = try size(.joined)
        #expect(apart.width - joined.width == theme.space.sm + theme.stroke.thin && apart.height == joined.height, "\(apart), \(joined)")
        #expect(try size(.own("test.other")) == apart)
    }

    // MARK: Icon Button

    @Test func aFillWithAnInkOfItsOwnKeepsIt() throws {
        for (word, role) in [("inverse", DSColorRole.textInverse), ("soft", .onAccentSoft), ("subtle", .text), ("tonal", .text)] {
            let theme = try made(["iconButton": ["secondaryFill": word, "stroke": "none"]], [role])
            #expect(try !marked(DSIconButton(.stop, accessibilityLabel: "", size: .large) {}, theme).red.isNull, "\(word)")
        }
        for (word, takes) in [("soft", true), ("inverse", false), ("subtle", true)] {
            let theme = try made(["iconButton": ["secondaryFill": word, "secondaryColor": "accent"]], [.accentText])
            #expect(try marked(DSIconButton(.stop, accessibilityLabel: "", size: .large) {}, theme).red.isNull != takes, "\(word), accent")
        }
        let subtle = try made(["iconButton": ["secondaryFill": "subtle"]], [.bgSubtle])
        let disc = try marked(DSIconButton(.plus, accessibilityLabel: "") {}, subtle).red
        #expect(disc.width == subtle.component("iconButton").size("size"), "\(disc)")
    }

    @Test func aQuietGlyphMayBeFaintOrALink() throws {
        for (word, role) in [("textFaint", DSColorRole.textFaint), ("link", .link)] {
            let theme = try made(["iconButton": ["tertiaryColor": word]], [role]), button = DSIconButton(.stop, accessibilityLabel: "", emphasis: .tertiary, size: .large) {}
            #expect(try !marked(button, theme).red.isNull && marked(button.dsOnGlass(true), theme).red.isNull, "\(word)")
        }
    }

    /// A picture shows through half a fill, and nothing does in a floating place.
    @Test func halfAFillLetsAPictureThrough() throws {
        func corner(_ strength: String, _ over: DSOver?) throws -> Bool {
            let theme = try made(["iconButton": ["secondaryFill": "surface", "secondaryStrength": strength, "stroke": "none", "elevation": "none", "radius": "none"]])
            let button = DSIconButton(.plus, accessibilityLabel: "") {}.environment(\.dsOver, over)
            // With a full fill nothing tells what is behind.
            return try differ(picture(button.background(.black), theme: theme), picture(button.background(.white), theme: theme))
        }
        for over in [nil, DSOver.picture] { #expect(try corner("half", over) && !corner("full", over), "\(String(describing: over))") }
        #expect(try !corner("half", .page))
        let glass = try made(["iconButton": ["secondaryFill": "tonal", "secondaryStrength": "half"]]), whole = glass.overriding("iconButton", ["secondaryStrength": "full"])
        #expect(try !differ(picture(DSIconButton(.plus, accessibilityLabel: "") {}.dsOnGlass(true), theme: glass), picture(DSIconButton(.plus, accessibilityLabel: "") {}.dsOnGlass(true), theme: whole)))
    }

    // MARK: Chips

    private func chips(_ size: DSChipsSize = .regular, selected: String? = nil) -> some View {
        DSChips([DSInputOption("Quiet", icon: .stop)], selection: .constant(selected), layout: .wrap, size: size, accessibilityLabel: "")
    }

    @Test func aChipsGlyphHasASizeAndAGap() throws {
        func width(_ settings: [String: String], _ size: DSChipsSize = .regular) throws -> CGFloat {
            try picture(HStack { chips(size) }.fixedSize(), theme: made(["chips": settings])).width.cg
        }
        let theme = try made(), usual = try width([:]), step = theme.size.iconMd - theme.size.iconSm
        #expect(try width(["glyphSize": "iconMd"]) - usual == step && abs(width(["glyphSize": "between"]) - usual - step / 2) <= 1)
        #expect(try width(["glyphGap": "lg"]) - usual == theme.space.lg - theme.space.xs)
        #expect(try width(["glyphSize": "iconMd", "glyphGap": "lg"], .mini) == width([:], .mini), "a mini one keeps its own")
    }

    @Test func aChosenChipHasALineAtLeastSoWide() throws {
        for fill in ["solid", "tonal", "outline"] {
            let plain = try made(["chips": ["selectedFill": fill, "stroke": "none"]]), lined = plain.overriding("chips", ["selectedStroke": "thick"])
            let before = plain.chipBox(plain.component("chips"), isSelected: true).fill, box = lined.chipBox(lined.component("chips"), isSelected: true).fill
            #expect(box.border != nil && box.borderWidth == lined.stroke.thick && before.borderWidth < box.borderWidth, "\(fill)")
            #expect(lined.chipBox(lined.component("chips"), isSelected: false).fill.borderWidth < lined.stroke.thick)
            #expect(try picture(chips(selected: "Quiet"), theme: plain).width == picture(chips(selected: "Quiet"), theme: lined).width, "\(fill) does not grow")
        }
        let wider = try made(["chips": ["selectedFill": "outline", "stroke": "thick", "selectedStroke": "hairline"]])
        #expect(wider.chipBox(wider.component("chips"), isSelected: true).fill.borderWidth == wider.stroke.thick)
    }

    // MARK: Select

    private func select(_ shape: DSSelectShape, _ value: String? = "Pier") -> some View {
        DSSelect([DSInputOption("Pier")], selection: .constant(value), placeholder: "Where", shape: shape) { DSAvatar("RO") }
    }

    @Test func aSelectShowsWhatIsChosen() throws {
        for shape in DSSelectShape.allCases {
            let theme = try made(["avatar": ["fill": "tonal", "stroke": "none"], "chips": ["fill": "outline", "selectedFill": "outline"], "select": ["field": "outlined"]], [.surfaceSunken])
            let (red, size) = try marked(select(shape), theme, width: 300)
            #expect(red.width == theme.size.iconLg && red.height == theme.size.iconLg, "\(shape): \(red)")
            #expect(abs(red.midY - size.height / 2) <= 1)
            let image = DSSelect([DSInputOption("Pier")], selection: .constant("Pier"), placeholder: "", shape: shape) { DSImage(.loading, ratio: .wide) }
            #expect(try marked(image, theme, width: 300).red.width == theme.size.iconLg, "\(shape), a picture")
        }
        let plain = DSSelect([DSInputOption("Pier")], selection: .constant("Pier"), placeholder: ""), empty = DSSelect([DSInputOption("Pier")], selection: .constant("Pier"), placeholder: "") { EmptyView() }
        #expect(try !differ(picture(plain, width: 300), picture(empty, width: 300)))
    }

    @Test func theArrowOfASelectMayBeInTheAccent() throws {
        for shape in DSSelectShape.allCases {
            for (word, isAccent) in [("accent", true), ("muted", false)] {
                let theme = try made(["select": ["indicatorColor": word, "indicator": "caret"], "chips": ["fill": "tonal", "selectedFill": "neutral"]], [.accentText])
                #expect(try marked(select(shape, nil), theme, width: 300).red.isNull != isAccent, "\(shape), \(word)")
            }
        }
    }
}

private extension Int { var cg: CGFloat { CGFloat(self) }
}
