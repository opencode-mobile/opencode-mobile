package dev.opencode.mobile.domain.home

import dev.opencode.mobile.domain.preferences.HomeStyle

/** Where this install is with the one-time Recents promo sheet (#1238). Wire values are stored. */
enum class RecentsPromoState(
    val wireValue: String,
) {
    /** A fresh install: waits for Home to first show a loaded list. */
    AwaitingHome("awaiting_home"),

    /** Shown on a later launch, once Home is loaded and idle. */
    Pending("pending"),

    /** Shown, or the person picked a Home style themselves. */
    Done("done"),
    ;

    companion object {
        fun fromWire(value: String?): RecentsPromoState? = entries.firstOrNull { it.wireValue == value }
    }
}

/** Pure rules for the Recents promo. No I/O. */
object RecentsPromoPolicy {
    /**
     * The state a launch starts from. A stored state always wins; a Home style the person already
     * chose ends the promo; otherwise an updated install is offered it on this launch and a fresh
     * install after Home first loads.
     */
    fun resolve(
        stored: RecentsPromoState?,
        existingInstall: Boolean,
        homeStyleChosen: Boolean,
    ): RecentsPromoState =
        when {
            stored != null -> stored
            homeStyleChosen -> RecentsPromoState.Done
            existingInstall -> RecentsPromoState.Pending
            else -> RecentsPromoState.AwaitingHome
        }

    /** Home showed a loaded list: a fresh install becomes pending for the next launch. */
    fun afterHomeLoaded(state: RecentsPromoState): RecentsPromoState =
        if (state == RecentsPromoState.AwaitingHome) RecentsPromoState.Pending else state

    /**
     * Whether to show the sheet now. [pendingAtLaunch] keeps a promo that became pending in this
     * process for the next launch.
     */
    fun shouldShow(
        state: RecentsPromoState,
        pendingAtLaunch: Boolean,
        homeStyle: HomeStyle,
        listLoaded: Boolean,
        homeIdle: Boolean,
        whatsNewOfferedThisLaunch: Boolean,
    ): Boolean =
        state == RecentsPromoState.Pending &&
            pendingAtLaunch &&
            homeStyle == HomeStyle.TimeLadder &&
            listLoaded &&
            homeIdle &&
            !whatsNewOfferedThisLaunch
}
