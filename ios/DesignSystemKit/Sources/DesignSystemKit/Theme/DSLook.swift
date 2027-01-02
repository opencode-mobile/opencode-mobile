/// The name of a look: a second way that a style draws one component, for one instance of it. Each component with looks has a type
/// with its common names. A name the style does not define draws the default, so a screen written for one style reads in every
/// other one, and nothing on it may need the look to be understood.
public protocol DSLook: Hashable, Sendable {
    var name: String { get }
    /// The common names, in the catalogue's order.
    static var common: [Self] { get }
    init(name: String)
}

public extension DSLook {
    /// A name of a style's own, with the style's id in front, such as `own("traderepublic.foot")`.
    static func own(_ name: String) -> Self { Self(name: name) }
}

public struct DSSurfaceLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.tight, .roomy]
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
}

public struct DSSpinnerLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = []
}

public struct DSDividerLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .strong]
    public static let quiet = Self(name: "quiet")
    public static let strong = Self(name: "strong")
}

public struct DSImageLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.large, .small, .square]
    public static let large = Self(name: "large")
    public static let small = Self(name: "small")
    public static let square = Self(name: "square")
}

public struct DSButtonLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .strong, .accent, .onPicture]
    public static let quiet = Self(name: "quiet")
    public static let strong = Self(name: "strong")
    public static let accent = Self(name: "accent")
    public static let onPicture = Self(name: "onPicture")
}

public struct DSFloatingActionButtonLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet]
    public static let quiet = Self(name: "quiet")
}

public struct DSIconButtonLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .strong, .accent, .onPicture]
    public static let quiet = Self(name: "quiet")
    public static let strong = Self(name: "strong")
    public static let accent = Self(name: "accent")
    public static let onPicture = Self(name: "onPicture")
}

public struct DSChipsLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .strong, .action, .onPicture]
    public static let quiet = Self(name: "quiet")
    public static let strong = Self(name: "strong")
    public static let action = Self(name: "action")
    public static let onPicture = Self(name: "onPicture")
}

public struct DSSwipeActionsLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = []
}

public struct DSListItemLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.plain, .disc, .tight, .roomy, .strong]
    public static let plain = Self(name: "plain")
    public static let disc = Self(name: "disc")
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
    public static let strong = Self(name: "strong")
}

public struct DSListGroupLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.plain, .ruled]
    public static let plain = Self(name: "plain")
    public static let ruled = Self(name: "ruled")
}

public struct DSTagLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .strong, .plain, .onPicture]
    public static let quiet = Self(name: "quiet")
    public static let strong = Self(name: "strong")
    public static let plain = Self(name: "plain")
    public static let onPicture = Self(name: "onPicture")
}

public struct DSChatMessageLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .strong]
    public static let quiet = Self(name: "quiet")
    public static let strong = Self(name: "strong")
}

public struct DSTopBarLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.small, .ruled, .onPicture]
    public static let small = Self(name: "small")
    public static let ruled = Self(name: "ruled")
    public static let onPicture = Self(name: "onPicture")
}

public struct DSTabsLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.title]
    public static let title = Self(name: "title")
}

public struct DSMediaHeaderLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.small]
    public static let small = Self(name: "small")
}

public struct DSBottomSheetLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.tight, .roomy]
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
}

public struct DSModalLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.tight, .roomy]
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
}

public struct DSScreenScaffoldLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.tight, .roomy]
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
}

public struct DSPageSectionLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.tight, .roomy]
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
}

public struct DSAvatarLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet]
    public static let quiet = Self(name: "quiet")
}

public struct DSCarouselLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.tight, .roomy]
    public static let tight = Self(name: "tight")
    public static let roomy = Self(name: "roomy")
}

public struct DSButtonGroupLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.joined]
    public static let joined = Self(name: "joined")
}

public struct DSTextInputLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet]
    public static let quiet = Self(name: "quiet")
}

public struct DSCardLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.quiet, .tight]
    public static let quiet = Self(name: "quiet")
    public static let tight = Self(name: "tight")
}

public struct DSCodeSnippetLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = []
}

public struct DSSelectableCardLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = []
}

public struct DSLinkLook: DSLook {
    public let name: String
    public init(name: String) { self.name = name }

    public static let common: [Self] = [.strong]
    public static let strong = Self(name: "strong")
}
