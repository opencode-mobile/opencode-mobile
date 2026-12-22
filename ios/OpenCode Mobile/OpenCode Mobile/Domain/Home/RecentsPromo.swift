import Foundation

/// Where this install is with the one-time Recents promo sheet (#1238). Wire values are stored.
nonisolated enum RecentsPromoState: String, Sendable {
    /// A fresh install: waits for Home to first show a loaded list.
    case awaitingHome = "awaiting_home"
    /// Shown on a later launch, once Home is loaded and idle.
    case pending
    /// Shown, or the person picked a Home style themselves.
    case done

    var wireValue: String { rawValue }

    static func fromWire(_ value: String?) -> RecentsPromoState? {
        value.flatMap(RecentsPromoState.init(rawValue:))
    }
}

/// Pure rules for the Recents promo. No I/O.
nonisolated enum RecentsPromoPolicy {
    /// The state a launch starts from. A stored state always wins; a Home style the person
    /// already chose ends the promo; otherwise an updated install is offered it on this launch
    /// and a fresh install after Home first loads.
    static func resolve(
        stored: RecentsPromoState?,
        existingInstall: Bool,
        homeStyleChosen: Bool
    ) -> RecentsPromoState {
        if let stored { return stored }
        if homeStyleChosen { return .done }
        return existingInstall ? .pending : .awaitingHome
    }

    /// Home showed a loaded list: a fresh install becomes pending for the next launch.
    static func afterHomeLoaded(_ state: RecentsPromoState) -> RecentsPromoState {
        state == .awaitingHome ? .pending : state
    }

    /// Whether to show the sheet now. `pendingAtLaunch` keeps a promo that became pending in
    /// this process for the next launch.
    static func shouldShow(
        state: RecentsPromoState,
        pendingAtLaunch: Bool,
        homeStyle: HomeStyle,
        listLoaded: Bool,
        homeIdle: Bool,
        whatsNewOfferedThisLaunch: Bool
    ) -> Bool {
        state == .pending
            && pendingAtLaunch
            && homeStyle == .timeLadder
            && listLoaded
            && homeIdle
            && !whatsNewOfferedThisLaunch
    }
}
