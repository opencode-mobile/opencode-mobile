import SwiftUI

/// Custom drawings a style can name with `"renderer"`. A renderer gets the component's configuration
/// and only draws; behaviour and accessibility stay with the component.
@MainActor
public enum DSRenderers {
    private static var drawings: [String: Any] = [:]
    private static var hasBuiltIns = false

    /// `configuration` is the type the component passes, such as `DSSpinnerConfiguration`.
    public static func register<Configuration>(
        _ key: String,
        for configuration: Configuration.Type,
        @ViewBuilder draw: @escaping @MainActor (Configuration) -> some View
    ) {
        loadBuiltIns()
        drawings[key] = Drawing<Configuration> { AnyView(draw($0)) }
    }

    /// Nil when the key is unknown or draws another component.
    static func view<Configuration>(_ key: String?, _ configuration: Configuration) -> AnyView? {
        loadBuiltIns()
        guard let key, let drawing = drawings[key] as? Drawing<Configuration> else { return nil }
        return drawing.draw(configuration)
    }

    /// First, so an app's own registration of the same key wins.
    private static func loadBuiltIns() {
        guard !hasBuiltIns else { return }
        hasBuiltIns = true
        registerBuiltIns()
    }

    private struct Drawing<Configuration> {
        let draw: @MainActor (Configuration) -> AnyView
    }
}

/// Draws a configuration with the style's renderer, or with the default drawing when there is none.
struct DSRendered<Configuration, Default: View>: View {
    let renderer: String?
    let configuration: Configuration
    @ViewBuilder let drawDefault: (Configuration) -> Default

    var body: some View {
        if let custom = DSRenderers.view(renderer, configuration) { custom } else { drawDefault(configuration) }
    }
}
