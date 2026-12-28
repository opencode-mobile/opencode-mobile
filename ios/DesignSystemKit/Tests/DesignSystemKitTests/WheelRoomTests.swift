import SwiftUI
import Testing
@testable import DesignSystemKit

@MainActor @Observable private final class Form {
    var room: CGFloat = 60
    var length: String? = "1 hour"
}

private struct LengthSheet: View {
    @Bindable var form: Form
    let lengths: [String]
    var body: some View {
        DSPicker(options: lengths.map { DSPickerOption($0) }, selection: $form.length, kind: .wheel, accessibilityLabel: "Length")
            .environment(\.dsScrollRoom, form.room).frame(width: 240, height: 400, alignment: .top)
    }
}

/// "Less room" of the Picker in the spec.
@MainActor
struct WheelRoomTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
    private let lengths = ["30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day"]

    private func wheel(_ room: CGFloat?, hasWheelBeside: Bool = false, chosen: String = "1 hour") throws -> CGImage {
        try picture(
            DSPicker(options: lengths.map { DSPickerOption($0) }, selection: .constant(chosen), kind: .wheel, accessibilityLabel: "Length")
                .environment(\.dsScrollRoom, room).environment(\.dsHasWheelBeside, hasWheelBeside),
            width: 240, theme: theme
        )
    }

    @Test func fiveRowsThenThreeThenNoWheel() {
        func rows(_ room: CGFloat, _ hasWheelBeside: Bool = false) -> Int? { DSWheelRoom.rows(room: room, row: 44, hasWheelBeside: hasWheelBeside) }
        #expect(rows(.infinity) == 5 && rows(220) == 5)
        #expect(rows(219) == 3 && rows(132) == 3)
        #expect(rows(131) == nil && rows(0) == nil)
        #expect(rows(219, true) == 3 && rows(131, true) == 1 && rows(0, true) == 1, "wheels side by side go down to one row")
        // Rows are as tall as large text needs.
        #expect(DSWheelRoom.rows(room: 219, row: 74, hasWheelBeside: false) == nil)
    }

    @Test func aWheelIsAsTallAsItsRows() throws {
        let row = CGFloat(try wheel(nil).height) / 5
        #expect(row >= theme.size.touch)
        #expect(try CGFloat(wheel(row * 5).height) == row * 5)
        #expect(try CGFloat(wheel(row * 5 - 2).height) == row * 3)
        #expect(try CGFloat(wheel(row * 3 - 2).height) == row * CGFloat(lengths.count), "every option stands")
        #expect(try CGFloat(wheel(row * 3 - 2, hasWheelBeside: true).height) == row)
    }

    @Test func theChoiceOfAStandingWheelIsOnTheBandsFill() throws {
        #expect(try differ(wheel(60), wheel(60, chosen: "Half a day")))
        // All of it is drawn, so the first and the last can be chosen.
        #expect(try wheel(60).height == wheel(60, chosen: "Half a day").height)
    }

    /// The bar and the actions of a sheet do not count, and the content does not either: a body that is as tall as its content is
    /// measured by how tall it may be.
    @Test func theRoomIsWhatTheBodyOfAnOverlayMayHave() async throws {
        struct Told: View {
            @Environment(\.dsScrollRoom) private var room
            let tell: (CGFloat?) -> Void
            var body: some View { Color.clear.frame(height: 40).onAppear { tell(room) }.onChange(of: room) { tell(room) } }
        }
        for hugs in [true, false] {
            var told: CGFloat?
            let column = DSOverlayColumn(room: 400, label: "Sheet", hugs: hugs) { Color.clear.frame(height: 60) } content: { Told { told = $0 } } foot: { Color.clear.frame(height: 80) }
            let host = NSHostingView(rootView: column.frame(width: 300, height: 400).environment(\.dsTheme, theme))
            let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 300, height: 400), styleMask: [], backing: .buffered, defer: false)
            window.contentView = host
            for _ in 0 ..< 200 where told != 260 {
                host.layoutSubtreeIfNeeded()
                try await Task.sleep(for: .milliseconds(5))
            }
            #expect(told == 260, "hugs: \(hugs)")
        }
    }

    /// The keyboard closes under a sheet or the device is turned: the wheel has more or fewer rows and nobody has chosen anything.
    @Test func theChoiceStaysWhenTheRoomChanges() async throws {
        let form = Form()
        let host = NSHostingView(rootView: LengthSheet(form: form, lengths: lengths).environment(\.dsTheme, theme))
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 240, height: 400), styleMask: [], backing: .buffered, defer: false)
        window.contentView = host
        for room in [60, 150, 400, 150, 60, 400, 60] as [CGFloat] {
            form.room = room
            // Longer than a wheel waits before it chooses what it has come to rest on.
            for _ in 0 ..< 20 {
                host.layoutSubtreeIfNeeded()
                try await Task.sleep(for: .milliseconds(20))
            }
            #expect(form.length == "1 hour", "room \(room)")
        }
    }

    @Test func aPopoverMayBeAsTallAsItsBetterSide() {
        let placement = DSAnchoredPlacement(edge: .bottom, alignment: .start, gap: 4, margin: 16, isRightToLeft: false)
        let area = CGRect(x: 0, y: 0, width: 400, height: 380)
        #expect(placement.room(anchor: CGRect(x: 0, y: 60, width: 44, height: 44), in: area) == 268)
        #expect(placement.room(anchor: CGRect(x: 0, y: 300, width: 44, height: 44), in: area) == 292)
    }
}
