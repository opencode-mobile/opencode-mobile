import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// No shipped style names a custom renderer, so these register their own.
@MainActor
struct RendererTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    @Test func findsARendererByKeyAndConfiguration() {
        DSRenderers.register("test.spinner", for: DSSpinnerConfiguration.self) { Circle().fill($0.color) }
        let configuration = DSSpinnerConfiguration(kind: .ring, size: 20, color: .black, stroke: 2, track: nil, period: 1)
        #expect(DSRenderers.view("test.spinner", configuration) != nil)
        #expect(DSRenderers.view("test.spinner", "another component") == nil)
        #expect(DSRenderers.view("unknown", configuration) == nil)
        #expect(DSRenderers.view(nil, configuration) == nil)
    }

    @Test func aSwitchDrawsWithTheRendererItsStyleNames() throws {
        DSRenderers.register("test.switch", for: DSSwitchConfiguration.self) {
            Rectangle().fill($0.isOn ? .red : .blue).frame(width: 60, height: 20)
        }
        func picture(_ renderer: String?, isOn: Bool = true) throws -> Data {
            try self.picture(DSSwitch(isOn: .constant(isOn), accessibilityLabel: "Alerts"), "switch", renderer)
        }
        let plain = try picture(nil)
        #expect(try picturesDiffer(picture("test.switch"), plain))
        #expect(try picturesDiffer(picture("test.switch"), picture("test.switch", isOn: false)), "the renderer gets the state")
        #expect(try !picturesDiffer(picture("unknown"), plain), "an unknown key draws the default")
    }

    @Test func aSliderDrawsWithTheRendererItsStyleNames() throws {
        DSRenderers.register("test.slider", for: DSSliderConfiguration.self) { configuration in
            Rectangle().fill(.red).scaleEffect(x: configuration.fraction, anchor: .leading)
        }
        func picture(_ renderer: String?, value: Double = 0.5) throws -> Data {
            try self.picture(DSSlider(value: .constant(value), accessibilityLabel: "Volume"), "slider", renderer)
        }
        let plain = try picture(nil)
        #expect(try picturesDiffer(picture("test.slider"), plain))
        #expect(try picturesDiffer(picture("test.slider"), picture("test.slider", value: 0.9)), "the renderer gets the value")
        #expect(try !picturesDiffer(picture("test.switch"), plain), "a key of another component draws the default")
    }

    private func picture(_ view: some View, _ component: String, _ renderer: String?) throws -> Data {
        let theme = renderer.map { self.theme.overriding(component, ["renderer": $0]) } ?? theme
        let image = ImageRenderer(content: view.frame(width: 200, height: 60).background(theme.colors.bg).drawnStill(in: theme))
        return try #require(image.cgImage?.dataProvider?.data) as Data
    }
}
