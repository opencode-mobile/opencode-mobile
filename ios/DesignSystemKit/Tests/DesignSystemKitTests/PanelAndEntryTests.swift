import SwiftUI
import Testing
@testable import DesignSystemKit

/// Modal, Popover, Context Menu, Breadcrumbs, Input Chips, Code Input, Picker, Status Stack and Image Viewer.
@MainActor
struct PanelAndEntryTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    // MARK: Settings

    @Test(arguments: [
        ("modal", "titleAlign"), ("modal", "cover"), ("modal", "radius"), ("popover", "arrow"), ("popover", "stroke"), ("popover", "radius"), ("popover", "pad"),
        ("contextMenu", "lift"), ("breadcrumbs", "separator"), ("breadcrumbs", "color"), ("breadcrumbs", "gap"), ("breadcrumbs", "text"),
        ("inputChips", "fill"), ("inputChips", "radius"), ("inputChips", "gap"), ("codeInput", "field"), ("codeInput", "split"), ("codeInput", "gap"),
        ("picker", "container"), ("picker", "separator"), ("picker", "selection"), ("picker", "padY"), ("statusStack", "collapsed"), ("statusStack", "gap"),
        ("statusStack", "fill"), ("imageViewer", "mode"), ("imageViewer", "position"),
    ])
    func aSettingDraws(id: String, key: String) throws {
        let theme = try DSTheme(style: testStyle([:])).overriding("modal", ["cover": "card"]).overriding("popover", ["arrow": "true"])
            .overriding("statusStack", ["collapsed": "list"])
        let tokens = ["radius": ["none", "lg"], "gap": ["xs", "xl"], "pad": ["xs", "xl"], "padY": ["xs", "xl"], "stroke": ["none", "thick"],
                      "text": ["caption", "heading"], "fill": ["surface", "solid"]]
        // A setting can also come from the component this one extends.
        let words = try #require(DSLibrary.shared.catalog.component(id)?.settings[key]?.options ?? tokens[key], "\(id).\(key)")
        let first = try #require(words.first), last = try #require(words.last)
        let pictures = try [first, last].map { try picture(sample(id), width: 340, theme: theme.overriding(id, [key: $0])) }
        #expect(try differ(pictures[0], pictures[1]), "\(id).\(key): \(first), \(last)")
    }

    @ViewBuilder private func sample(_ id: String) -> some View {
        switch id {
        case "modal":
            DSModal("New route", leadingLabel: "Close") { Text("Name") }.environment(\.dsOverlayPhase, .still).frame(height: 300)
        case "popover": DSPopover("Streak") { Text("Anchor") } content: { Text("Five days") }.padding(20)
        case "contextMenu": DSContextMenu([[.plain("Open") {}]]) { DSListItem("Harbour walk", action: {}) }.padding(20)
        case "breadcrumbs": DSBreadcrumbs([DSBreadcrumb("Trips"), DSBreadcrumb("Coast"), DSBreadcrumb("Harbour")], accessibilityLabel: "Path", moreLabel: "More")
        case "inputChips": DSInputChips(tokens: .constant([DSInputToken("Alma"), DSInputToken("Jo")]), accessibilityLabel: "Friends") { "Remove \($0)" }
        case "codeInput": DSCodeInput(value: .constant("12"), accessibilityLabel: "Code")
        case "picker": DSPicker(options: [DSPickerOption("Easy"), DSPickerOption("Steady")], selection: .constant("Easy"), accessibilityLabel: "Pace")
        case "statusStack":
            stack([("a", .danger), ("b", .warning), ("c", .info)], visible: 2)
        default:
            DSImageViewer(
                "Photos", pictures: [DSViewerPicture(.image(Image(systemName: "photo")), label: "Hills"), DSViewerPicture(.image(Image(systemName: "photo")), label: "Shore")], current: .constant(0),
                labels: DSImageViewerLabels(close: "Close", zoomIn: "Zoom in", zoomOut: "Zoom out", previous: "Previous", next: "Next") { "\($0) of \($1)" }
            )
            .frame(height: 300)
        }
    }

    // MARK: Popover

    @Test func anOverlayGoesWhereItFits() {
        func frame(_ edge: VerticalEdge, _ alignment: DSAnchoredPlacement.Alignment, height: CGFloat, anchorY: CGFloat, isRightToLeft: Bool = false) -> CGRect {
            DSAnchoredPlacement(edge: edge, alignment: alignment, gap: 10, margin: 16, isRightToLeft: isRightToLeft)
                .frame(of: CGSize(width: 200, height: height), anchor: CGRect(x: 180, y: anchorY, width: 40, height: 40), in: CGRect(x: 0, y: 0, width: 400, height: 600))
        }
        #expect(frame(.bottom, .start, height: 100, anchorY: 100) == CGRect(x: 180, y: 150, width: 200, height: 100))
        #expect(frame(.bottom, .end, height: 100, anchorY: 100).minX == 20)
        #expect(frame(.bottom, .end, height: 100, anchorY: 100, isRightToLeft: true).minX == 180)
        #expect(frame(.bottom, .center, height: 100, anchorY: 100).midX == 200)
        // The other edge, when only that one has room.
        #expect(frame(.bottom, .start, height: 100, anchorY: 500).maxY == 490)
        #expect(frame(.top, .start, height: 100, anchorY: 50).minY == 100)
        // Neither: the side with more room, and as tall as that is.
        #expect(frame(.bottom, .start, height: 900, anchorY: 400) == CGRect(x: 180, y: 10, width: 200, height: 380))
    }

    @Test func theArrowStaysClearOfTheCorners() {
        let box = CGRect(x: 0, y: 0, width: 200, height: 100)
        func tip(_ x: CGFloat, isOnTop: Bool = true) -> CGRect {
            DSPopoverShape(radius: 20, tip: .init(x: x, side: 12, isOnTop: isOnTop)).path(in: box).boundingRect
        }
        let reach = 12 * 0.5.squareRoot()
        #expect(abs(tip(100).minY + reach) < 0.01 && abs(tip(100).maxY - 100) < 0.01)
        #expect(abs(tip(100, isOnTop: false).maxY - 100 - reach) < 0.01)
        let corner = DSPopoverShape(radius: 20, tip: .init(x: 0, side: 12, isOnTop: true)).path(in: box)
        #expect(corner.contains(CGPoint(x: 20 + reach, y: -reach + 1)))
        #expect(DSPopoverShape(radius: 20, tip: nil).path(in: box).boundingRect.integral == box)
    }

    // MARK: Breadcrumbs

    @Test func aLongPathStaysOnOneLine() throws {
        func path(_ names: [String], isCollapsed: Bool = false) -> some View {
            DSBreadcrumbs(names.map { DSBreadcrumb($0) }, isCollapsed: isCollapsed, accessibilityLabel: "Path", moreLabel: "More")
        }
        let one = try picture(path(["Trips"]), width: 200, theme: theme)
        let long = ["Trips", "Northern coast", "Harbour towns", "Everything we saw on the way home"]
        #expect(try picture(path(long), width: 200, theme: theme).height == one.height)
        // It takes the short form by itself.
        #expect(try !differ(picture(path(long), width: 200, theme: theme), picture(path(long, isCollapsed: true), width: 200, theme: theme)))
        let short = ["Trips", "Coast", "Pier"]
        #expect(try differ(picture(path(short), width: 300, theme: theme), picture(path(short, isCollapsed: true), width: 300, theme: theme)))
    }

    // MARK: Input Chips

    @Test func namesComeApartAtCommasAndOnlyOnce() {
        #expect(DSInputChips.names(in: " Jo , alma,Kim\nkim,, ", besides: ["Alma"]) == ["Jo", "Kim"])
        #expect(DSInputChips.names(in: "  ", besides: []).isEmpty)
    }

    // MARK: Code Input

    @Test func aCodeKeepsOnlyItsDigits() {
        #expect(DSCodeInput.digits(in: "12 34-5678", atMost: 6) == "123456")
        #expect(DSCodeInput.digits(in: "\u{0661}\u{0662}a\u{BD}", atMost: 6) == "12")
    }

    @Test func aSecureCodeDoesNotShowItsDigits() throws {
        func code(_ value: String, _ kind: DSCodeInput.Kind) throws -> CGImage {
            try picture(DSCodeInput(value: .constant(value), kind: kind, accessibilityLabel: "Code"), width: 340, theme: theme)
        }
        #expect(try !differ(code("1234", .secure), code("9876", .secure)))
        #expect(try differ(code("1234", .digits), code("9876", .digits)))
        #expect(try differ(code("1234", .secure), code("123", .secure)))
    }

    // MARK: Picker

    @Test func theLeadingSlotGoesAboveAWordThatDoesNotFitBesideIt() throws {
        func height(_ label: String, width: CGFloat, detail: String? = nil) throws -> Int {
            let option = DSPickerOption(label, label: label, detail: detail) { Color.red.frame(width: 60, height: 40) }
            let picker = DSPicker(options: [option], selection: .constant(nil), accessibilityLabel: "Currency")
            return try picture(picker, width: width, theme: theme.overriding("picker", ["container": "card", "padY": "md"])).height
        }
        let beside = try height("EUR", width: 340)
        #expect(try height("EUR", width: 200) == beside)
        // More than the row's own least height: the slot has a line of its own.
        #expect(try height("EUROPEAN", width: 200) > beside)
        #expect(try height("EUR", width: 200, detail: "Everywhere") > height("EUR", width: 340, detail: "Everywhere"))
        // Words that fit wrap beside it.
        #expect(try height("EUR EUR", width: 200) < height("EUROPEAN", width: 200))
    }

    // MARK: Status Stack

    private func stack(_ notices: [(String, DSMessageTone)], visible: Int = 1, isExpanded: Bool = false) -> DSStatusStack {
        DSStatusStack(
            notices: notices.map { DSStatusStackNotice(id: $0.0, DSInlineNotice(title: "Old town", tone: $0.1)) }, visible: visible,
            isExpanded: .constant(isExpanded), accessibilityLabel: "Notices", moreLabel: { "\($0) more" }, lessLabel: "Show less"
        )
    }

    @Test func theMostUrgentNoticeIsFirst() {
        let tones: [DSMessageTone] = [.neutral, .success, .info, .danger, .warning, .danger]
        let notices = tones.enumerated().map { DSStatusStackNotice(id: "\($0.offset)", DSInlineNotice(title: "A", tone: $0.element)) }
        // Those of one tone keep their order.
        #expect(DSStatusStack.sorted(notices).map(\.id) == ["3", "5", "4", "2", "1", "0"])
    }

    @Test func aStackShowsSomeAndThenAll() throws {
        let theme = theme.overriding("statusStack", ["collapsed": "list"])
        let three: [(String, DSMessageTone)] = [("a", .danger), ("b", .info), ("c", .info)]
        let one = try picture(stack(three), width: 340, theme: theme).height, two = try picture(stack(three, visible: 2), width: 340, theme: theme).height
        let all = try picture(stack(three, isExpanded: true), width: 340, theme: theme).height
        #expect(one < two && two < all)
        // All of them fit, so there is no button.
        #expect(try picture(stack(three, visible: 3), width: 340, theme: theme).height < all)
    }

    // MARK: Image Viewer

    @Test func aDarkViewerIsDarkInLightMode() throws {
        #expect(!theme.isDark)
        let pictures = try [true, false].map {
            try picture(sample("imageViewer"), width: 340, theme: DSTheme(style: theme.style, dark: $0).overriding("imageViewer", ["mode": "dark"]))
        }
        #expect(try !differ(pictures[0], pictures[1]))
    }
}
