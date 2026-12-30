import SwiftUI
import Testing
@testable import DesignSystemKit

/// The part at the end of a field and of an inline Action Tile.
@MainActor
struct EndPartTests {
    private func made(_ components: [String: [String: String]] = [:]) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": components]))
        return theme.with(colors: theme.colors.replacing([.primary: .red, .onPrimary: .red]), wash: nil)
    }

    /// Read only, since a picture has a red sign in place of a text field that can be typed in.
    private func field(_ trailing: some View, text: String = "") -> some View {
        DSTextInput(text: .constant(text), placeholder: "", isReadOnly: true, accessibilityLabel: "Name") { trailing }
    }

    /// Where the red of `view` is, 300 wide.
    private func marked(_ view: some View, _ theme: DSTheme, width: CGFloat = 300, growth: CGFloat = 1) throws -> (red: CGRect, size: CGSize) {
        let image = try picture(view.environment(\.dsTextFit, growth), width: width, theme: theme)
        return try (red(image), CGSize(width: image.width, height: image.height))
    }

    /// The last 100 points of a field, where its text does not reach.
    private func end(_ image: CGImage) throws -> CGImage { try #require(image.cropping(to: CGRect(x: image.width - 100, y: 0, width: 100, height: image.height))) }

    @Test func aFieldWithoutAPartIsDrawnAsBefore() throws {
        let theme = try made(), text = Binding.constant("Pier")
        let plain = DSTextInput(text: text, adornment: .clear, clearLabel: "Clear", accessibilityLabel: "Name")
        let empty = DSTextInput(text: text, adornment: .clear, clearLabel: "Clear", accessibilityLabel: "Name") { if false { Color.red } }
        let drawn = try picture(plain, width: 300, theme: theme), bare = try picture(empty, width: 300, theme: theme)
        // `SearchBarTests.aQuietFieldHasItsOwnHeight` says why a height may be wrong.
        #expect(drawn.height == bare.height, "\(drawn.height) and \(bare.height)")
        #expect(try !differ(drawn, bare), "nor with a part that is not there")
    }

    @Test func aButtonWithAShapeStandsAStepFromTheEndAndNoTaller() throws {
        for padX in ["sm", "lg"] {
            let theme = try made(["textInput": ["padX": padX, "height": "controlMd"], "iconButton": ["size": "row"]]), step = theme.space.xs
            for growth in [1, 2] as [CGFloat] {
                let (red, size) = try marked(field(DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}), theme, growth: growth)
                #expect(abs(size.width - red.maxX - step) <= 1, "\(padX), \(growth): \(red) in \(size)")
                #expect(red.height <= size.height - step * 2 + 1 && red.height >= size.height - step * 2 - 3, "\(padX), \(growth): \(red) in \(size)")
                #expect(abs(red.midY - size.height / 2) <= 1)
            }
            #expect(try marked(field(DSIconButton(.plus, accessibilityLabel: "Add") {}), theme).size.height == theme.size.controlMd, "the field does not grow")
        }
    }

    @Test func aBareGlyphAndAnIconEndWhereTheTextWould() throws {
        let usual = try made(["textInput": ["padX": "lg"]]), theme = usual.with(colors: usual.colors.replacing([.text: .red, .textMuted: .red]), wash: nil)
        let square = DSGlyph.stop
        let icon = try marked(field(DSIcon(square)), theme), button = try marked(field(DSIconButton(square, accessibilityLabel: "Stop", emphasis: .tertiary) {}), theme)
        #expect(abs(icon.red.maxX - button.red.maxX) <= 1, "\(icon.red), \(button.red)")
        #expect(icon.red.maxX <= 300 - theme.space.lg && icon.red.maxX > 300 - theme.space.lg - theme.size.iconMd / 2)
    }

    @Test func aLongLabelMakesRoomForTheText() throws {
        let theme = try made(["textInput": ["height": "controlLg"]]), label = "Read it from a photo"
        func at(_ width: CGFloat, _ icon: DSGlyph?) throws -> (red: CGRect, size: CGSize) {
            try marked(field(DSButton(label, size: .compact, leadingIcon: icon) {}), theme, width: width)
        }
        let wide = try at(400, .camera), narrow = try at(200, .camera), under = try at(200, nil)
        #expect(wide.red.width > 100 && narrow.red.width <= narrow.red.height + 1, "only its glyph: \(narrow.red)")
        #expect(narrow.size.height == theme.size.controlLg && wide.size.height == theme.size.controlLg)
        // One without a glyph goes below the text.
        #expect(under.size.height > theme.size.controlLg && under.red.width > 100 && under.red.minY > theme.size.controlLg / 2, "\(under)")
        #expect(abs(under.size.height - under.red.maxY - theme.space.xs) <= 1 && abs(200 - under.red.maxX - theme.space.xs) <= 1)
        #expect(try at(400, nil).size.height == theme.size.controlLg)
    }

    @Test func aLineStandsBeforeThePartOnly() throws {
        for component in ["textInput", "searchField"] {
            func image(_ rule: String, _ hasPart: Bool) throws -> CGImage {
                let theme = try DSTheme(style: testStyle(["components": [component: ["trailingRule": rule, "stroke": "none", "field": "filled"]]]))
                let part = Group { if hasPart { DSIcon(.camera) } }
                let field = component == "textInput" ? AnyView(self.field(part)) : AnyView(DSSearchField(text: .constant(""), placeholder: "", clearLabel: "", trailing: { part }))
                return try end(picture(field, width: 300, theme: theme.with(colors: theme.colors.replacing([.border: .red]), wash: nil)))
            }
            let line = try red(image("thick", true))
            #expect(line.width >= 2 && line.width <= 3, "\(component): \(line)")
            #expect(try red(image("none", true)).isNull && red(image("thick", false)).isNull)
        }
    }

    @Test func aDisabledFieldLeavesItsPartAlone() throws {
        let theme = try made()
        let on = try marked(field(DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}), theme)
        let off = try marked(field(DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}).disabled(true), theme)
        #expect(on.red == off.red, "still as strong")
        let own = try marked(field(DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}.disabled(true)), theme)
        #expect(own.red.isNull, "its own state counts")
        #expect(try differ(picture(field(Color.red.frame(width: 9, height: 9), text: "Pier"), width: 300, theme: theme),
                           picture(field(Color.red.frame(width: 9, height: 9), text: "Pier").disabled(true), width: 300, theme: theme)))
    }

    @Test func onAnInverseFieldABarePartHasItsInk() throws {
        let usual = try made(["searchField": ["field": "inverse"]]), theme = usual.with(colors: usual.colors.replacing([.textInverse: .red]), wash: nil)
        func red(_ part: some View) throws -> CGRect {
            try DesignSystemKitTests.red(end(picture(DSSearchField(text: .constant(""), placeholder: "", clearLabel: "", icon: .none, trailing: { part }), width: 300, theme: theme)))
        }
        #expect(try !red(DSIcon(.camera, tone: .muted)).isNull)
        #expect(try !red(DSIconButton(.camera, accessibilityLabel: "", emphasis: .tertiary) {}).isNull)
        #expect(try !red(DSButton("Near me", emphasis: .tertiary, size: .mini) {}).isNull)
    }

    @Test func aTouchTargetMayGrowMoreTowardsTheStart() {
        var target = DSTouchTarget(minimum: 44, reach: CGSize(width: 4, height: 8))
        let button = CGRect(x: 100, y: 0, width: 24, height: 24)
        #expect(target.path(in: button).boundingRect == CGRect(x: 96, y: -8, width: 32, height: 40))
        target.startReach = .infinity
        #expect(target.path(in: button).boundingRect == CGRect(x: 84, y: -8, width: 44, height: 40))
        target.startReach = 2
        #expect(target.path(in: button).boundingRect == CGRect(x: 98, y: -8, width: 30, height: 40))
    }

    // MARK: Action Tile

    private func tile(_ trailing: some View, label: String = "Pier", source: DSImageSource? = nil) -> some View {
        DSActionTile(.eye, source: source, label: label, layout: .inline) {} trailing: { trailing }
    }

    @Test func aTileHoldsAPartAtItsEnd() throws {
        let theme = try made()
        let plain = try marked(DSActionTile(.eye, label: "Pier", layout: .inline) {}, theme)
        for source in [nil, DSImageSource.sample(.one)] {
            let button = try marked(tile(DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}, source: source), theme)
            #expect(abs(300 - button.red.maxX - theme.space.xs) <= 1 && abs(button.red.midY - button.size.height / 2) <= 1, "\(button)")
            #expect(button.size.height <= plain.size.height + 1, "the tile does not grow")
        }
        let below = try marked(tile(DSButton("Leave later", size: .compact) {}, label: "Which pier do we leave from?"), theme, width: 200)
        #expect(below.red.minY > plain.size.height / 2 && abs(200 - below.red.maxX - theme.space.xs) <= 1, "\(below)")
    }

    @Test func theTileAndItsPartAreTwoButtons() throws {
        startsScreenReader()
        let host = NSHostingView(rootView: tile(DSIconButton(.plus, accessibilityLabel: "Add") {}).frame(width: 300).drawnStill(in: try made()))
        host.frame = CGRect(x: 0, y: 0, width: 300, height: 60)
        let window = NSWindow(contentRect: host.frame, styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        host.layoutSubtreeIfNeeded()
        func labels(_ element: Any) -> [String] {
            guard let element = element as? NSObject else { return [] }
            let own = (element.value(forKey: "accessibilityLabel") as? String).flatMap { $0.isEmpty ? nil : $0 }
            return (own.map { [$0] } ?? []) + (element.value(forKey: "accessibilityChildren") as? [Any] ?? []).flatMap(labels)
        }
        #expect(labels(host).sorted() == ["Add", "Pier"])
    }

    // MARK: A long count in a bar

    /// 320 wide with text twice as large, "99+" stays in its own item.
    @Test func aLongCountStaysInItsOwnItem() throws {
        let usual = try DSTheme(style: testStyle([:])), theme = usual.with(colors: usual.colors.replacing([.danger: .red, .onDanger: .red]), wash: nil)
        let items = (0 ..< 5).map { DSTabBarItem(id: $0, glyph: .home, label: "Home", badge: $0 == 1 ? .count(128) : nil) }
        for labels in DSTabBarLabels.allCases {
            for growth in [1, 2] as [CGFloat] {
                // With large labels only the selected item has one, and takes the room the others leave.
                let touch = theme.size.touch, isTight = labels != .none && growth > 1
                let widths = isTight ? DSTabPlaces(spacing: 0).widths([nil, touch * 1.5, touch, touch, touch], in: 320) : Array(repeating: 64, count: 5)
                for direction in [LayoutDirection.leftToRight, .rightToLeft] {
                    let bar = DSTabBar(items, selection: .constant(0), labels: labels).environment(\.layoutDirection, direction)
                    let red = try marked(bar, theme, width: 320, growth: growth).red
                    let start = direction == .leftToRight ? red.minX : 320 - red.maxX
                    #expect(!red.isNull && start >= widths[0] && start + red.width <= widths[0] + widths[1] + 0.5, "\(labels), \(growth), \(direction): \(red) in \(widths)")
                }
            }
        }
        let bar = DSTopBar("Pier", actions: [
            DSBarAction(.bell, label: "Notices", badge: DSBadge(kind: .count, count: 128)) {}, DSBarAction(.more, label: "More") {},
        ])
        let more = try marked(DSTopBar("Pier", actions: [DSBarAction(.stop, label: "Stop") {}, DSBarAction(.stop, label: "More") {}]),
                              usual.with(colors: usual.colors.replacing([.text: .red]), wash: nil), width: 320, growth: 2).red
        let red = try marked(bar, theme, width: 320, growth: 2).red
        #expect(!red.isNull && red.maxX < more.maxX - theme.size.iconMd, "\(red), \(more)")
    }
}
