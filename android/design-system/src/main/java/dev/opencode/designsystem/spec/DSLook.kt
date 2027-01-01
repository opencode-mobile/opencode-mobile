package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable

/**
 * The name of a second way in which a style draws a component, for the `look` of one instance. It says what the look is for, not what
 * it draws. A style that does not define it draws its default, so a screen must not need one to be understood.
 *
 * Each component has a type with a constant for every common name. A name that only one style has goes in `own`, with the style's id in
 * front: `DSIconButtonLook.own("traderepublic.foot")`.
 */
@Immutable
sealed interface DSLook {
    val name: String
}

/** A look of `DSSurface`. */
@JvmInline
value class DSSurfaceLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val tight = DSSurfaceLook("tight")
        val roomy = DSSurfaceLook("roomy")

        fun own(name: String) = DSSurfaceLook(name)
    }
}

/** A look of `DSDivider`. */
@JvmInline
value class DSDividerLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSDividerLook("quiet")
        val strong = DSDividerLook("strong")

        fun own(name: String) = DSDividerLook(name)
    }
}

/** A look of `DSImage`. */
@JvmInline
value class DSImageLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val large = DSImageLook("large")
        val small = DSImageLook("small")
        val square = DSImageLook("square")

        fun own(name: String) = DSImageLook(name)
    }
}

/** A look of `DSButton`. */
@JvmInline
value class DSButtonLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSButtonLook("quiet")
        val strong = DSButtonLook("strong")
        val accent = DSButtonLook("accent")
        val onPicture = DSButtonLook("onPicture")

        fun own(name: String) = DSButtonLook(name)
    }
}

/** A look of `DSIconButton`. */
@JvmInline
value class DSIconButtonLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSIconButtonLook("quiet")
        val strong = DSIconButtonLook("strong")
        val accent = DSIconButtonLook("accent")
        val onPicture = DSIconButtonLook("onPicture")

        fun own(name: String) = DSIconButtonLook(name)
    }
}

/** A look of `DSChips`. */
@JvmInline
value class DSChipsLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSChipsLook("quiet")
        val strong = DSChipsLook("strong")
        val action = DSChipsLook("action")
        val onPicture = DSChipsLook("onPicture")

        fun own(name: String) = DSChipsLook(name)
    }
}

/** A look of `DSListItem`. */
@JvmInline
value class DSListItemLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val plain = DSListItemLook("plain")
        val disc = DSListItemLook("disc")
        val tight = DSListItemLook("tight")
        val roomy = DSListItemLook("roomy")
        val strong = DSListItemLook("strong")

        fun own(name: String) = DSListItemLook(name)
    }
}

/** A look of `DSSwipeActions`. */
@JvmInline
value class DSSwipeActionsLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        fun own(name: String) = DSSwipeActionsLook(name)
    }
}

/** A look of `DSListGroup`. */
@JvmInline
value class DSListGroupLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val plain = DSListGroupLook("plain")
        val ruled = DSListGroupLook("ruled")

        fun own(name: String) = DSListGroupLook(name)
    }
}

/** A look of `DSTag`. */
@JvmInline
value class DSTagLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSTagLook("quiet")
        val strong = DSTagLook("strong")
        val plain = DSTagLook("plain")
        val onPicture = DSTagLook("onPicture")

        fun own(name: String) = DSTagLook(name)
    }
}

/** A look of `DSChatMessage`. */
@JvmInline
value class DSChatMessageLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSChatMessageLook("quiet")
        val strong = DSChatMessageLook("strong")

        fun own(name: String) = DSChatMessageLook(name)
    }
}

/** A look of `DSTopBar`. */
@JvmInline
value class DSTopBarLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val small = DSTopBarLook("small")
        val ruled = DSTopBarLook("ruled")
        val onPicture = DSTopBarLook("onPicture")

        fun own(name: String) = DSTopBarLook(name)
    }
}

/** A look of `DSTabs`. */
@JvmInline
value class DSTabsLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val title = DSTabsLook("title")

        fun own(name: String) = DSTabsLook(name)
    }
}

/** A look of `DSMediaHeader`. */
@JvmInline
value class DSMediaHeaderLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val small = DSMediaHeaderLook("small")

        fun own(name: String) = DSMediaHeaderLook(name)
    }
}

/** A look of `DSBottomSheet`. */
@JvmInline
value class DSBottomSheetLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val tight = DSBottomSheetLook("tight")
        val roomy = DSBottomSheetLook("roomy")

        fun own(name: String) = DSBottomSheetLook(name)
    }
}

/** A look of `DSModal`. */
@JvmInline
value class DSModalLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val tight = DSModalLook("tight")
        val roomy = DSModalLook("roomy")

        fun own(name: String) = DSModalLook(name)
    }
}

/** A look of `DSScreenScaffold`. */
@JvmInline
value class DSScreenScaffoldLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val tight = DSScreenScaffoldLook("tight")
        val roomy = DSScreenScaffoldLook("roomy")

        fun own(name: String) = DSScreenScaffoldLook(name)
    }
}

/** A look of `DSPageSection`. */
@JvmInline
value class DSPageSectionLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val tight = DSPageSectionLook("tight")
        val roomy = DSPageSectionLook("roomy")

        fun own(name: String) = DSPageSectionLook(name)
    }
}

/** A look of `DSAvatar`. */
@JvmInline
value class DSAvatarLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSAvatarLook("quiet")

        fun own(name: String) = DSAvatarLook(name)
    }
}

/** A look of `DSCarousel`. */
@JvmInline
value class DSCarouselLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val tight = DSCarouselLook("tight")
        val roomy = DSCarouselLook("roomy")

        fun own(name: String) = DSCarouselLook(name)
    }
}

/** A look of `DSButtonGroup`. */
@JvmInline
value class DSButtonGroupLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val joined = DSButtonGroupLook("joined")

        fun own(name: String) = DSButtonGroupLook(name)
    }
}

/** A look of `DSTextInput`. */
@JvmInline
value class DSTextInputLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSTextInputLook("quiet")

        fun own(name: String) = DSTextInputLook(name)
    }
}

/** A look of `DSCard`. */
@JvmInline
value class DSCardLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSCardLook("quiet")
        val tight = DSCardLook("tight")

        fun own(name: String) = DSCardLook(name)
    }
}

/** A look of `DSLink`. */
@JvmInline
value class DSLinkLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val strong = DSLinkLook("strong")

        fun own(name: String) = DSLinkLook(name)
    }
}

/** A look of `DSSpinner`. No name is common to all styles. */
@JvmInline
value class DSSpinnerLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        fun own(name: String) = DSSpinnerLook(name)
    }
}

/** A look of `DSFloatingActionButton`. */
@JvmInline
value class DSFloatingActionButtonLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        val quiet = DSFloatingActionButtonLook("quiet")

        fun own(name: String) = DSFloatingActionButtonLook(name)
    }
}

/** A look of `DSSelectableCard`. No name is common to all styles. */
@JvmInline
value class DSSelectableCardLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        fun own(name: String) = DSSelectableCardLook(name)
    }
}

/** A look of `DSCodeSnippet`. No name is common to all styles. */
@JvmInline
value class DSCodeSnippetLook private constructor(
    override val name: String,
) : DSLook {
    companion object {
        fun own(name: String) = DSCodeSnippetLook(name)
    }
}
