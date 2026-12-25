package dev.opencode.designsystem.components.inputs

import dev.opencode.designsystem.draw.DSRenderers

/** Custom drawing for this group. */
internal fun registerInputsRenderers() {
    DSRenderers.register<DSSwitchConfig>("slab.switch") { config, modifier -> SlabSwitch(config, modifier) }
    DSRenderers.register<DSSwitchConfig>("pebble.switch") { config, modifier -> PebbleSwitch(config, modifier) }
    DSRenderers.register<DSSwitchConfig>("ledger.switch") { config, modifier -> LedgerSwitch(config, modifier) }
    DSRenderers.register<DSSliderConfig>(LEDGER_SLIDER) { config, modifier -> LedgerSlider(config, modifier) }
}
