import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// What lies behind and around a page: the wash, the strip behind the status bar and the corners under a Top Bar. And the Tab
/// Bar under a sheet, which stays in use.
@MainActor
struct PageGroundTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("topBar", ["fill": "surface", "rule": "none"])

    private func reds(_ role: DSColorRole, _ settings: [String: String] = [:]) -> DSTheme {
        theme.with(colors: theme.colors.replacing([role: .red]), wash: nil).overriding("screenScaffold", settings)
    }

    @Test func aWashReachesAsFarAsItSays() throws {
        // The last row in which something of it shows.
        func reach(_ reach: DSScreenScaffoldWashReach) throws -> Int {
            let page = DSScreenScaffold(wash: .red, washReach: reach) { Color.clear }.frame(height: 600), theme = theme.with(colors: theme.colors.replacing([.bg: .white]), wash: nil)
            let image = try picture(page, width: 10, theme: theme.overriding("screenScaffold", ["fill": "bg"]))
            func row(_ y: Int) throws -> CGImage { try #require(image.cropping(to: CGRect(x: 0, y: y, width: 10, height: 1))) }
            let plain = try picture(Color.white.frame(height: 1), width: 10)
            func bytes(_ image: CGImage) throws -> [UInt8] {
                let context = try #require(CGContext(data: nil, width: 10, height: 1, bitsPerComponent: 8, bytesPerRow: 40, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue))
                context.draw(image, in: CGRect(x: 0, y: 0, width: 10, height: 1))
                return Array(UnsafeRawBufferPointer(start: context.data, count: 4))
            }
            let white = try bytes(plain)
            return try (0 ..< 600).last { y in try zip(bytes(row(y)), white).contains { abs(Int($0) - Int($1)) > 2 } } ?? -1
        }
        #expect(try abs(reach(.regular) - 320) < 6)
        #expect(try abs(reach(.short) - 240) < 6)
        #expect(try abs(reach(.page) - 600) < 10)
    }

    @Test func theStatusBarHasAStripBehindIt() throws {
        func strip(_ page: some View, _ fill: String = "subtle") throws -> CGRect {
            try red(picture(page.safeAreaPadding(.top, 40).frame(height: 400), width: 300, theme: reds(.bgSubtle, ["statusFill": fill, "fill": "bg"])))
        }
        let page = DSScreenScaffold { Color.clear }
        #expect(try strip(page) == CGRect(x: 0, y: 0, width: 300, height: 40))
        #expect(try strip(page, "page").isNull)
        #expect(try strip(DSScreenScaffold { Color.clear } topBar: { DSTopBar("Trip") }) == CGRect(x: 0, y: 0, width: 300, height: 40))
        #expect(try strip(DSScreenScaffold(wash: .blue) { Color.clear }).isNull)
        let pictured = DSScreenScaffold(scrolls: false) { DSMediaHeader { Color.blue } }
        #expect(try strip(pictured).isNull)
    }

    @Test func thePageHasRoundCornersUnderASurfaceBar() throws {
        func ground(_ radius: String, bar: String = "surface", wash: Color? = nil) throws -> CGRect {
            let theme = theme.with(colors: theme.colors.replacing([.surface: .red]), wash: nil).overriding("screenScaffold", ["pageRadius": radius]).overriding("topBar", ["fill": bar])
            return try red(picture(DSScreenScaffold(scrolls: false, wash: wash) { Color.clear } topBar: { DSTopBar() }.frame(height: 400), width: 300, theme: theme))
        }
        let square = try ground("none"), round = try ground("lg")
        #expect(square.height > 0 && round.width == 300)
        #expect(round.maxY > square.maxY && round.maxY <= square.maxY + theme.shape.lg)
        #expect(try ground("lg", bar: "bg").isNull)
        #expect(try ground("lg", wash: .blue).isNull || ground("lg", wash: .blue).maxY == ground("none", wash: .blue).maxY)
        // Only the corners show it.
        let corner = DSPageCorners(radius: 20).path(in: CGRect(x: 0, y: 0, width: 300, height: 20))
        #expect(corner.contains(CGPoint(x: 1, y: 1)) && corner.contains(CGPoint(x: 299, y: 1)) && !corner.contains(CGPoint(x: 150, y: 1)) && !corner.contains(CGPoint(x: 1, y: 19.5)))
    }

    // MARK: A tab under a sheet

    @Observable final class Places {
        var tab = 0
        var isOpen = true
        var closed = 0
    }

    private struct Page: View {
        @Bindable var places: Places
        /// Attached to the scaffold and not to something in its page.
        let isOutside: Bool

        var body: some View {
            if isOutside { page(Color.clear.frame(height: 10)).modifier(sheet) } else { page(Color.clear.frame(height: 10).modifier(sheet)) }
        }

        private var sheet: Sheet { Sheet(places: places) }

        private func page(_ content: some View) -> some View {
            DSScreenScaffold { content } bottomBar: {
                DSTabBar([DSTabBarItem(id: 0, glyph: .home, label: "Home"), DSTabBarItem(id: 1, glyph: .user, label: "Profile")], selection: $places.tab)
            }
        }
    }

    private struct Sheet: ViewModifier {
        @Bindable var places: Places

        func body(content: Content) -> some View {
            content.dsBottomSheet(isPresented: $places.isOpen, title: "Sort", edge: .aboveBar) { Text("Nearest first") }
        }
    }

    /// A tap there closes the sheet and switches at once, also where the scrim lies over the page above.
    @Test(arguments: ["docked", "floating"], [false, true]) func aTabUnderASheetIsInUse(container: String, isOutside: Bool) async throws {
        let places = Places(), size = CGSize(width: 300, height: 500), theme = theme.overriding("tabBar", ["container": container, "material": "solid"])
        let host = NSHostingView(rootView: Page(places: places, isOutside: isOutside).frame(width: size.width, height: size.height).environment(\.dsTheme, theme))
        let window = NSWindow(contentRect: CGRect(origin: CGPoint(x: -4000, y: -4000), size: size), styleMask: .borderless, backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        window.contentView = host
        // Only a window that is there takes a tap. It stands outside of every screen.
        window.orderFrontRegardless()
        defer { window.close() }
        func settle(_ time: Int) async throws {
            for _ in 0 ..< time / 10 {
                host.layoutSubtreeIfNeeded()
                try await Task.sleep(for: .milliseconds(10))
            }
        }
        func tap(_ point: CGPoint) async throws {
            for type in [NSEvent.EventType.leftMouseDown, .leftMouseUp] {
                let event = try #require(NSEvent.mouseEvent(with: type, location: point, modifierFlags: [], timestamp: ProcessInfo.processInfo.systemUptime, windowNumber: window.windowNumber, context: nil, eventNumber: 0, clickCount: 1, pressure: 1))
                window.sendEvent(event)
                try await settle(50)
            }
        }
        try await settle(800)
        #expect(places.isOpen)
        // In the middle of the second item, counted from the bottom.
        try await tap(CGPoint(x: 220, y: container == "docked" ? 28 : 44))
        #expect(places.tab == 1, "it switches")
        #expect(!places.isOpen, "and the sheet closes")
    }
}
