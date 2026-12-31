import SwiftUI
import Testing
@testable import DesignSystemKit

/// "Named looks" in the spec.
@MainActor
struct LookTests {
    private func theme(_ looks: [String: [String: [String: String]]], _ components: [String: [String: String]] = [:]) throws -> DSTheme {
        try DSTheme(style: testStyle(["looks": looks, "components": components]))
    }

    @Test func aLookGoesBeforeTheStyleAndTheRestStays() throws {
        let theme = try theme(["button": ["strong": ["secondaryFill": "tonal"]]], ["button": ["secondaryFill": "surface", "padX": "xl"]])
        let plain = theme.component("button"), strong = theme.component("button", look: DSButtonLook.strong)
        #expect(plain.fill("secondaryFill") == .surface && strong.fill("secondaryFill") == .tonal)
        #expect(strong.space("padX") == theme.space.xl)
        #expect(strong.settings.first { $0.key == "secondaryFill" }?.source == .look)
    }

    @Test func aNameTheStyleDoesNotDefineChangesNothing() throws {
        let theme = try theme(["button": ["strong": ["secondaryFill": "tonal"]]])
        let plain = theme.component("button").settings.map(\.value)
        #expect(theme.component("button", look: DSButtonLook.quiet).settings.map(\.value) == plain)
        #expect(theme.component("button", look: DSButtonLook.own("other.thing")).settings.map(\.value) == plain)
        #expect(try !differ(
            picture(DSButton("Continue", emphasis: .secondary, look: .quiet) {}, theme: theme), picture(DSButton("Continue", emphasis: .secondary) {}, theme: theme)
        ))
    }

    /// Split Button takes its settings from Button, and its looks too.
    @Test func aChildHasTheLooksOfItsParent() throws {
        let theme = try theme(["button": ["strong": ["primaryFill": "outline"]]], ["splitButton": ["primaryFill": "solid"]])
        #expect(theme.component("splitButton", look: DSButtonLook.strong).fill("primaryFill") == .outline)
        #expect(theme.looks(of: "splitButton") == ["strong"])
    }

    /// `needs` is looked at with the look's values in place.
    @Test func whatASettingNeedsMayComeFromTheLook() throws {
        let theme = try theme(
            ["topBar": ["small": ["actionFill": "tonal", "actionMaterial": "glass"], "ruled": ["actionMaterial": "glass"]]], ["topBar": ["actionFill": "ghost"]]
        )
        #expect(theme.component("topBar", look: DSTopBarLook.small).option("actionMaterial") == "glass")
        #expect(theme.component("topBar", look: DSTopBarLook.ruled).option("actionMaterial") == "solid")
    }

    @Test func theCommonNamesAreThoseOfTheCatalogue() {
        func names<Look: DSLook>(_: Look.Type) -> [String] { Look.common.map(\.name) }
        let types = [
            "avatar": names(DSAvatarLook.self), "fab": names(DSFloatingActionButtonLook.self), "surface": names(DSSurfaceLook.self), "divider": names(DSDividerLook.self), "image": names(DSImageLook.self), "button": names(DSButtonLook.self),
            "iconButton": names(DSIconButtonLook.self), "chips": names(DSChipsLook.self), "listItem": names(DSListItemLook.self),
            "listGroup": names(DSListGroupLook.self), "tag": names(DSTagLook.self), "topBar": names(DSTopBarLook.self), "tabs": names(DSTabsLook.self),
            "screenScaffold": names(DSScreenScaffoldLook.self), "bottomSheet": names(DSBottomSheetLook.self), "modal": names(DSModalLook.self),
            "chatMessage": names(DSChatMessageLook.self), "mediaHeader": names(DSMediaHeaderLook.self), "pageSection": names(DSPageSectionLook.self),
            "buttonGroup": names(DSButtonGroupLook.self), "carousel": names(DSCarouselLook.self), "textInput": names(DSTextInputLook.self), "card": names(DSCardLook.self), "link": names(DSLinkLook.self),
        ]
        #expect(types == DSLibrary.shared.catalog.components.filter { !$0.looks.isEmpty && !CatalogPending.looks.contains($0.id) }.reduce(into: [:]) { $0[$1.id] = $1.looks })
    }

    /// Every look a style ships resolves, and changes what it says it changes.
    @Test func everyShippedLookResolves() {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style)
            for (id, looks) in style.looks {
                // One built on another component has that one's looks too.
                #expect(Set(theme.looks(of: id)).isSuperset(of: looks.keys))
                for (name, values) in looks {
                    let settings = theme.component(id, look: DSButtonLook.own(name)).settings
                    for (key, value) in values { #expect(settings.first { $0.key == key }?.value == value, "\(style.id) \(id).\(name).\(key)") }
                }
            }
        }
    }

    /// A style may use a word that this library does not draw yet. It draws the default then, and a debug build does not stop.
    @Test func shippedStylesDrawWithWordsThatAreAhead() throws {
        for shipped in DSLibrary.shared.styles {
            let theme = DSTheme(style: shipped)
            func look(_ id: String) -> [String?] { [nil] + theme.looks(of: id) }
            func draws(_ view: some View, _ what: String) throws { #expect(try picture(view, width: 300, theme: theme).height > 0, "\(shipped.id) \(what)") }
            for name in look("topBar") { try draws(DSTopBar("Trip", leading: .back, leadingLabel: "Back", look: name.map { .own($0) }), "topBar \(name ?? "")") }
            for name in look("button") { try draws(DSButton("Go", look: name.map { .own($0) }) {}, "button \(name ?? "")") }
            for name in look("iconButton") {
                try draws(HStack {
                    DSIconButton(.plus, accessibilityLabel: "", emphasis: .secondary, look: name.map { .own($0) }) {}
                    DSIconButton(.plus, accessibilityLabel: "", emphasis: .tertiary, look: name.map { .own($0) }) {}
                }, "iconButton \(name ?? "")")
            }
            for name in look("listItem") { try draws(DSListItem("Seats", trailing: .chevron, look: name.map { .own($0) }), "listItem \(name ?? "")") }
            for name in look("chips") { try draws(DSChips([DSInputOption("Quiet"), DSInputOption("Garden")], selection: .constant("Quiet"), layout: .wrap, look: name.map { .own($0) }, accessibilityLabel: ""), "chips \(name ?? "")") }
            for name in look("tabs") { try draws(DSTabs([DSTabsItem(id: 0, label: "Shelf"), DSTabsItem(id: 1, label: "Purse")], selection: .constant(0), width: .fill, look: name.map { .own($0) }), "tabs \(name ?? "")") }
            try draws(DSFloatingDock([DSBarAction(.more, label: "More") {}]), "floatingDock")
            try draws(DSAvatar("MO"), "avatar")
            try draws(DSSlider(value: .constant(0.5), accessibilityLabel: ""), "slider")
        }
    }

    @Test func eachComponentDrawsItsLook() throws {
        func check(_ id: String, _ settings: [String: String], _ draw: (Bool) -> some View) throws {
            let theme = try theme([id: ["own.x": settings]])
            #expect(try differ(picture(draw(true), width: 300, theme: theme), picture(draw(false), width: 300, theme: theme)), "\(id)")
        }
        try check("surface", ["stroke": "thick"]) { DSSurface(look: $0 ? .own("own.x") : nil) { Color.clear.frame(height: 40) } }
        try check("divider", ["stroke": "thick"]) { DSDivider(look: $0 ? .own("own.x") : nil) }
        try check("image", ["radius": "xl"]) { DSImage(.sample(.one), look: $0 ? .own("own.x") : nil) }
        try check("button", ["primaryFill": "outline"]) { DSButton("Go", look: $0 ? .own("own.x") : nil) {} }
        try check("button", ["primaryFill": "outline"]) { DSButtonGroup([DSButtonGroupItem("Go", look: $0 ? .own("own.x") : nil) {}]) }
        try check("iconButton", ["tertiaryColor": "accent"]) { hasLook in
            DSChatMessage(.reply, text: "Until two.", actions: [DSChatMessageAction(.copy, label: "Copy", look: hasLook ? .own("own.x") : nil) {}])
        }
        try check("button", ["primaryFill": "outline"]) { DSSplitButton("Go", menuAccessibilityLabel: "", look: $0 ? .own("own.x") : nil, isMenuOpen: .constant(false)) {} }
        try check("iconButton", ["secondaryFill": "outline"]) { DSIconButton(.plus, accessibilityLabel: "", look: $0 ? .own("own.x") : nil) {} }
        try check("chips", ["height": "controlLg"]) {
            DSChips([DSInputOption("Quiet")], selection: .constant(String?.none), layout: .wrap, look: $0 ? .own("own.x") : nil, accessibilityLabel: "")
        }
        try check("chips", ["height": "controlLg"]) { DSInputChips(tokens: .constant([DSInputToken("Mika")]), look: $0 ? .own("own.x") : nil) { $0 } }
        try check("listItem", ["titleText": "title"]) { DSListItem("Seats", look: $0 ? .own("own.x") : nil) }
        try check("listGroup", ["container": "inset"]) { DSListGroup(look: $0 ? .own("own.x") : nil) { DSListItem("Seats") } }
        try check("tag", ["fill": "solid"]) { DSTag("New", look: $0 ? .own("own.x") : nil) }
        try check("topBar", ["titleText": "title"]) { DSTopBar("Trip", look: $0 ? .own("own.x") : nil) }
        try check("tabs", ["text": "title"]) { DSTabs([DSTabsItem(id: 0, label: "Day")], selection: .constant(0), width: .fill, look: $0 ? .own("own.x") : nil) }
    }

    /// The page margin of a look moves what stands on the page's edge with it.
    @Test func theMarginOfALookMovesTheBarToo() throws {
        let theme = try theme(["screenScaffold": ["roomy": ["padX": "xxl"]]])
        func bar(_ look: DSScreenScaffoldLook?) throws -> CGRect {
            let page = DSScreenScaffold(scrolls: false, look: look) { Color.clear } topBar: {
                DSTopBar(leadingContent: { Color.red.frame(width: 20, height: 20) })
            }
            return try red(picture(page.frame(height: 200), width: 300, theme: theme))
        }
        #expect(try abs(bar(.roomy).minX - theme.space.xxl) <= 1)
        #expect(try abs(bar(nil).minX - theme.space.screen) <= 1)
    }

    /// Drawn as its own emphasis and look say, in the size of the bar's circles, and beside a joined capsule.
    @Test func anActionOfATopBarMayHaveItsOwn() throws {
        let theme = try theme(
            ["iconButton": ["strong": ["secondaryFill": "outline"]]], ["topBar": ["actionFill": "tonal", "actionGroup": "joined", "actionSize": "controlLg"]]
        )
        func bar(_ emphasis: DSIconButton.Emphasis, _ look: DSIconButtonLook?) throws -> CGImage {
            try picture(DSTopBar(actions: [
                DSBarAction(.share, label: "Share") {}, DSBarAction(.more, label: "More") {}, DSBarAction(.plus, label: "Add", emphasis: emphasis, look: look) {},
            ]), width: 300, theme: theme)
        }
        let plain = try bar(.secondary, nil)
        #expect(try !differ(plain, bar(.secondary, .quiet)), "not defined")
        #expect(try differ(plain, bar(.secondary, .strong)) && differ(bar(.tertiary, .strong), bar(.secondary, .strong)))
    }

    // MARK: Glyphs of the app's own

    @Test func anAppBringsAGlyph() throws {
        try DSGlyph.register("app.test.line", paths: ["M4 12h16"], isSolid: true)
        try DSGlyph.register("app.test.area", paths: ["M2 2h20v20h-20z", "M8 8h8v8h-8z"], isShape: true)
        #expect(DSGlyph(rawValue: "app.test.line") == .own("app.test.line") && DSGlyph(rawValue: "app.test.nobody") == nil)
        #expect(DSGlyph(rawValue: "check") == .check)
        #expect(try differ(picture(DSIcon(.own("app.test.line"), size: .large)), picture(DSIcon(.own("app.test.area"), size: .large))))
        // An area is always filled, with the hole of the even-odd rule.
        #expect(try !differ(picture(DSIcon(.own("app.test.area"), size: .large)), picture(DSIcon(.own("app.test.area"), size: .large, fill: .solid))))
        let area = try picture(DSIcon(.own("app.test.area"), size: .large).environment(\.dsContentColor, .red))
        #expect(try red(area).width >= 18)
        #expect(throws: DSGlyphError.nameWithoutPrefix("check")) { try DSGlyph.register("check", paths: []) }
    }
}
