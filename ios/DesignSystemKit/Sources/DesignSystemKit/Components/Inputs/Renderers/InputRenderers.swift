import SwiftUI

extension DSRenderers {
    /// The custom drawings of the inputs group.
    static func registerInputs() {
        register("slab.switch", for: DSSwitchConfiguration.self) { SlabSwitch(configuration: $0) }
        register("pebble.switch", for: DSSwitchConfiguration.self) { PebbleSwitch(configuration: $0) }
        register("ledger.switch", for: DSSwitchConfiguration.self) { LedgerSwitch(configuration: $0) }
        register("ledger.slider", for: DSSliderConfiguration.self) { LedgerSlider(configuration: $0) }
    }
}
