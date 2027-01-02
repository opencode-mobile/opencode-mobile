import CoreGraphics
import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

@MainActor
struct FeedbackTests {
    @Test func progressStaysBetweenEmptyAndFull() {
        #expect(dsProgressFraction(-1, isComplete: false) == 0)
        #expect(dsProgressFraction(0.4, isComplete: false) == 0.4)
        #expect(dsProgressFraction(7, isComplete: false) == 1)
        #expect(dsProgressFraction(.nan, isComplete: false) == 0)
        #expect(dsProgressFraction(0.2, isComplete: true) == 1)
    }

    @Test func snackbarsQueueAndReportTheirButton() async throws {
        let state = DSSnackbarHostState()
        let first = Task { await state.show("Moved", actionLabel: "Undo") }
        while state.queue.count < 1 { await Task.yield() }
        let second = Task { await state.show("Copied") }
        while state.queue.count < 2 { await Task.yield() }
        #expect(state.queue.map(\.message) == ["Moved", "Copied"])

        let id = try #require(state.queue.first?.id)
        state.finish(id, acted: true)
        state.finish(id, acted: false)
        #expect(await first.value)
        #expect(state.queue.map(\.message) == ["Copied"])

        second.cancel()
        #expect(await second.value == false)
        #expect(state.queue.isEmpty)
    }

    /// `ground`: a tint lies over the page's colour, whatever the notice stands on, or lets that through.
    @Test func aTintedNoticeHidesItsPlaceOrShowsIt() throws {
        func notice(_ ground: String, on place: Color) throws -> Data {
            let theme = try DSTheme(style: testStyle([:])).overriding("inlineNotice", ["fill": "tint", "ground": ground])
            return try picture(DSInlineNotice(body: "Try again.", tone: .danger).padding(-2).background(place).padding(2).clipped(), theme)
        }
        #expect(try picturesDiffer(notice("seeThrough", on: .blue), notice("seeThrough", on: .green)))
        #expect(try picturesDiffer(notice("opaque", on: .blue), notice("seeThrough", on: .blue)))
    }

    /// Every word a style can pick changes the picture.
    @Test(arguments: ["progressBar", "progressRing", "inlineNotice", "banner", "snackbar", "emptyState", "statusLabel"])
    func everySettingChangesTheDrawing(id: String) throws {
        let component = try #require(DSLibrary.shared.catalog.component(id))
        // Glass is the system's, and these tests run without it.
        for (key, setting) in component.settings where setting.type != "material" && !["inlineNotice.announce", "inlineNotice.ground"].contains("\(id).\(key)") && !CatalogPending.settings.contains("\(id).\(key)") {
            let words: [String]
            switch setting.type {
            case "stroke": words = ["none", "thick"]
            case "radius": words = ["none", "lg"]
            case "elevation": words = ["none", "high"]
            case "text": words = ["title", "code"]
            case "space": words = ["none", "xxl"]
            case "size": words = ["iconSm", "touch"]
            // `md` is as much as `auto` under a glyph, and `iconUnlessNeutral` is `icon` for an error: NoticeIconTests has the others.
            default: words = CatalogPending.drawn(setting.options ?? [], of: "\(id).\(key)").filter { !["emptyState.iconGap.md", "inlineNotice.accent.iconUnlessNeutral"].contains("\(id).\(key).\($0)") }
            }
            var pictures: [Data] = []
            for word in words {
                // Round corners, soft shadows, and an accent, a primary colour and a text colour that all differ.
                let theme = try DSTheme(style: testStyle([:], colors: ["text": "#7A1F5C"])).overriding(id, key == "actionOverflow" ? [key: word, "actionPlace": "end"] : [key: word])
                let picture = try picture(specimen(key == "actionOverflow" ? key : id), theme)
                #expect(!pictures.contains { !picturesDiffer($0, picture) }, "\(id).\(key): \(word)")
                pictures.append(picture)
            }
            #expect(words.count > 1, "\(id).\(key)")
        }
    }

    @ViewBuilder private func specimen(_ id: String) -> some View {
        switch id {
        case "progressBar":
            VStack {
                DSProgressBar(value: 0.5, accessibilityLabel: "Upload")
                TravellingBarSample()
            }
        case "progressRing": DSProgressRing(value: 0.5, label: "Synced", size: .large)
        case "inlineNotice": DSInlineNotice(title: "Upload failed", body: "Try again.", tone: .danger, action: .link, actionLabel: "Retry")
        // Too narrow for its longest word beside the action, which asks for more than half.
        case "actionOverflow": DSInlineNotice(body: "Synchronisation", action: .button, actionLabel: "Send again").frame(width: 200)
        case "banner": DSBanner("Back online.", tone: .success)
        case "snackbar": DSSnackbar("Moved to the archive")
        case "emptyState": DSEmptyState(title: "Nothing here yet", body: "Trips you save show up here, with the harbour and the hour they leave.", actionLabel: "Plan a trip")
        default: DSStatusLabel("Connected", tone: .success)
        }
    }

    /// The moving piece at one moment, as the settings have it.
    private struct TravellingBarSample: View {
        @Environment(\.dsTheme) private var theme

        var body: some View {
            let style = theme.component("progressBar"), bar = ProgressFill(color: .red, radius: 0, line: 0, hasStartLine: false, hasEndLine: false)
            TravellingBar(width: 200, bar: bar, isStill: false, isNarrow: style.option("segment") == "narrow", isEven: style.option("travel") == "even", moment: 0.3).frame(width: 200, height: 4)
        }
    }

    private func picture(_ view: some View, _ theme: DSTheme) throws -> Data {
        let renderer = ImageRenderer(content: view
            .frame(width: 460)
            .padding(40)
            .background(theme.colors.bg)
            .drawnStill(in: theme))
        renderer.scale = 2
        let image = try #require(renderer.cgImage)
        return try #require(image.dataProvider?.data) as Data
    }
}
