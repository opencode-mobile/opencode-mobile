package dev.opencode.designsystem.components.feedback

import dev.opencode.designsystem.draw.DSRenderers

/** Custom drawing for this group. */
internal fun registerFeedbackRenderers() {
    DSRenderers.register<DSSpinnerConfig>("slab.spinner") { config, modifier -> SlabSpinner(config, modifier) }
}
