import SwiftUI

extension DSRenderers {
    /// The renderers the library ships. One line each; the drawing lives in its own file here.
    static func registerBuiltIns() {
        register("slab.spinner", for: DSSpinnerConfiguration.self) { SlabSpinner(configuration: $0) }
        registerInputs()
    }
}
