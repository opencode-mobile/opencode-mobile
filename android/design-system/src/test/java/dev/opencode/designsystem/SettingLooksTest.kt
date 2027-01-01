package dev.opencode.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.actions.LocalDSFieldInk
import dev.opencode.designsystem.components.actions.LocalDSInMessage
import dev.opencode.designsystem.components.actions.LocalDSOnBar
import dev.opencode.designsystem.components.actions.buttonFill
import dev.opencode.designsystem.components.actions.corners
import dev.opencode.designsystem.components.actions.fabFill
import dev.opencode.designsystem.components.actions.fabSide
import dev.opencode.designsystem.components.actions.height
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.actions.iconButtonLabelColor
import dev.opencode.designsystem.components.actions.inField
import dev.opencode.designsystem.components.actions.miniGlyph
import dev.opencode.designsystem.components.actions.secondaryButtonFill
import dev.opencode.designsystem.components.actions.splitButtonFill
import dev.opencode.designsystem.components.data.DSMediaTileShape
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.data.cardTitleInk
import dev.opencode.designsystem.components.data.cornerInset
import dev.opencode.designsystem.components.data.equalHeight
import dev.opencode.designsystem.components.data.pictureCorner
import dev.opencode.designsystem.components.data.pictureHeight
import dev.opencode.designsystem.components.data.tagFill
import dev.opencode.designsystem.components.data.titleLines
import dev.opencode.designsystem.components.feedback.noticeFill
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.inputs.FieldLook
import dev.opencode.designsystem.components.inputs.RowPlace
import dev.opencode.designsystem.components.inputs.background
import dev.opencode.designsystem.components.inputs.chipFill
import dev.opencode.designsystem.components.inputs.chipGlyph
import dev.opencode.designsystem.components.inputs.choiceFill
import dev.opencode.designsystem.components.inputs.discColor
import dev.opencode.designsystem.components.inputs.dividerInsets
import dev.opencode.designsystem.components.inputs.dotColor
import dev.opencode.designsystem.components.inputs.fieldStart
import dev.opencode.designsystem.components.inputs.ink
import dev.opencode.designsystem.components.inputs.inputLook
import dev.opencode.designsystem.components.inputs.joined
import dev.opencode.designsystem.components.inputs.lineColor
import dev.opencode.designsystem.components.inputs.lineInUse
import dev.opencode.designsystem.components.inputs.restingLine
import dev.opencode.designsystem.components.inputs.restingLineColor
import dev.opencode.designsystem.components.inputs.searchLook
import dev.opencode.designsystem.components.inputs.shape
import dev.opencode.designsystem.components.inputs.sliderGap
import dev.opencode.designsystem.components.inputs.sliderThumbSize
import dev.opencode.designsystem.components.inputs.sliderTrackColor
import dev.opencode.designsystem.components.inputs.startMark
import dev.opencode.designsystem.components.inputs.thumbColor
import dev.opencode.designsystem.components.inputs.wheelRows
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.layout.gap
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.RowPlaces
import dev.opencode.designsystem.components.lists.besideTitle
import dev.opencode.designsystem.components.lists.featureFill
import dev.opencode.designsystem.components.lists.glyphColor
import dev.opencode.designsystem.components.lists.glyphSize
import dev.opencode.designsystem.components.lists.iconFill
import dev.opencode.designsystem.components.lists.ink
import dev.opencode.designsystem.components.lists.leadGap
import dev.opencode.designsystem.components.lists.rowInset
import dev.opencode.designsystem.components.lists.rowPlaces
import dev.opencode.designsystem.components.lists.titleColor
import dev.opencode.designsystem.components.navigation.BarButtonLook
import dev.opencode.designsystem.components.navigation.CountPlace
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarPart
import dev.opencode.designsystem.components.navigation.DSDockLabel
import dev.opencode.designsystem.components.navigation.DSMediaHeaderHeight
import dev.opencode.designsystem.components.navigation.actionGroups
import dev.opencode.designsystem.components.navigation.backGlyph
import dev.opencode.designsystem.components.navigation.barButtonLook
import dev.opencode.designsystem.components.navigation.barFill
import dev.opencode.designsystem.components.navigation.barHang
import dev.opencode.designsystem.components.navigation.between
import dev.opencode.designsystem.components.navigation.buttonHang
import dev.opencode.designsystem.components.navigation.circleFill
import dev.opencode.designsystem.components.navigation.countPlace
import dev.opencode.designsystem.components.navigation.dockButtonFill
import dev.opencode.designsystem.components.navigation.dockLabelRoom
import dev.opencode.designsystem.components.navigation.eyebrowColor
import dev.opencode.designsystem.components.navigation.headerIconSize
import dev.opencode.designsystem.components.navigation.itemText
import dev.opencode.designsystem.components.navigation.labelsFit
import dev.opencode.designsystem.components.navigation.leadingOutset
import dev.opencode.designsystem.components.navigation.moreLeadingGap
import dev.opencode.designsystem.components.navigation.on
import dev.opencode.designsystem.components.navigation.pictureGlyph
import dev.opencode.designsystem.components.navigation.pillFill
import dev.opencode.designsystem.components.navigation.selectedColors
import dev.opencode.designsystem.components.navigation.selectedGlyphInk
import dev.opencode.designsystem.components.navigation.tabHeight
import dev.opencode.designsystem.components.navigation.tabWidths
import dev.opencode.designsystem.components.overlays.asksForStops
import dev.opencode.designsystem.components.overlays.barSettings
import dev.opencode.designsystem.components.overlays.footLift
import dev.opencode.designsystem.components.overlays.hasHead
import dev.opencode.designsystem.components.overlays.sheetName
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.avatarFill
import dev.opencode.designsystem.components.primitives.firstLetter
import dev.opencode.designsystem.components.primitives.forFreeImage
import dev.opencode.designsystem.components.primitives.letterShare
import dev.opencode.designsystem.components.primitives.side
import dev.opencode.designsystem.draw.DSCarouselItem
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.fill
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.draw.inside
import dev.opencode.designsystem.draw.keepsStrongTitles
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.scrollToShow
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSSolidBorder
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the components draw with when a style changes one of these settings. */
class SettingLooksTest {
    private val style = sampleStyle()
    private val colors = style.themes.first().light
    private val strokes = style.stroke
    private val solid = "actionMaterial" to "solid"

    @Test
    fun `a top bar's circles are tonal except for a primary action`() {
        val tonal = DSFill(colors.surfaceSunken, colors.text, colors.border)
        assertEquals(tonal, look("topBar", solid) { circleFill(DSIconButtonEmphasis.tertiary, 0.dp) })
        assertEquals(tonal, look("topBar", solid) { circleFill(DSIconButtonEmphasis.secondary, 0.dp) })
        val primary = look("iconButton", "primaryColor" to "accent") { circleFill(DSIconButtonEmphasis.primary, 0.dp) }
        assertEquals(listOf(colors.accent, colors.onAccent), listOf(primary.background, primary.content))
    }

    @Test
    fun `red words have a role of their own and what is painted keeps danger`() {
        val red = style.themes.last().dark
        assertNotEquals(red.danger, red.dangerText)

        fun fill(word: String) = red.fill(word, DSTone.danger, 1.dp, strokes, DSSolidBorder.fill)
        assertEquals(listOf(red.danger, red.onDanger), fill("solid").run { listOf(background, content) })
        assertEquals(listOf(red.dangerSoft, red.dangerText), fill("tonal").run { listOf(background, content) })
        assertEquals(listOf(red.danger, red.dangerText), fill("outline").run { listOf(border, content) })
        assertEquals(red.dangerText, fill("ghost").content)
        assertEquals(red.danger, red.tone(DSTone.danger).line)
    }

    @Test
    fun `a theme without a red for words uses its danger`() {
        val light =
            bundledLibrary()
                .style("linear")
                .themes
                .first()
                .light
        assertEquals(light.danger, light.dangerText)
    }

    @Test
    fun `M18-4 - the line of an empty control is borderControl, and borderStrong in a theme without it`() {
        val themes = bundledLibrary().styles.flatMap { it.themes }.flatMap { listOf(it.light, it.dark) }
        val own = themes.first { it.borderControl != it.borderStrong }

        fun line(field: String) = FieldLook(field, 0.dp, 1.dp, 2.dp, 40.dp, 8.dp).restingLineColor(own)
        assertEquals(listOf(own.borderControl, own.borderControl, own.border), listOf("outlined", "underlined", "filled").map(::line))
        assertEquals(colors.borderControl, look("checkbox") { choiceFill(on = false, solid = true, DSTone.accent, 2.dp) }.border)
        // An outlined Button keeps the line of cards and dividers.
        assertEquals(own.borderStrong, own.fill("outline", DSTone.neutral, 1.dp, strokes, DSSolidBorder.fill).border)
        assertEquals("borderStrong", bundledLibrary().catalog.colorFallback["borderControl"])
    }

    @Test
    fun `N18-5 - an avatar's letters get smaller with their number, and a wheel lower with its room`() {
        assertEquals(listOf(0.6f, 0.45f, 0.36f, 0.3f, 0.3f), (1..5).map(::letterShare))
        assertEquals(listOf(5, 5, 3, 3, null), listOf(9f, 5f, 4.9f, 3f, 2.9f).map(::wheelRows))
    }

    @Test
    fun `a count grows with the text while the bar has room, and at its usual size moves down over the glyph`() {
        val height = { scale: Float -> 20.dp * scale }
        assertEquals(CountPlace(1.5f, 0.dp), countPlace(1.5f, 40.dp, height))
        val part = countPlace(2f, 30.dp, height)
        assertEquals(1.5f, part.scale, 0.051f)
        assertEquals(0.dp, part.down)
        assertEquals(CountPlace(1f, 4.dp), countPlace(2f, 16.dp, height))
        // Smaller text is not made larger.
        assertEquals(CountPlace(0.8f, 0.dp), countPlace(0.8f, 40.dp, height))
    }

    @Test
    fun `a top bar lines its circles but not a primary one, and keeps danger red`() {
        val lined = look("topBar", solid) { circleFill(DSIconButtonEmphasis.tertiary, 1.dp) }
        assertEquals(DSFill(colors.surfaceSunken, colors.text, colors.border, 1.dp), lined)
        val danger = look("topBar", solid) { circleFill(DSIconButtonEmphasis.danger, 1.dp) }
        assertEquals(DSFill(colors.surfaceSunken, colors.dangerText, colors.border, 1.dp), danger)
        assertEquals(0.dp, look("topBar", solid) { circleFill(DSIconButtonEmphasis.primary, 1.dp) }.borderWidth)
        assertEquals(strokes.thin, look("topBar", "actionFill" to "tonal", "actionStroke" to "thin") { it.barButtonLook() }.stroke)
        // A ghost action has no shape to line.
        assertEquals(0.dp, look("topBar", "actionFill" to "ghost", "actionStroke" to "thin") { it.barButtonLook() }.stroke)
    }

    @Test
    fun `a top bar's buttons follow its size, glyph and group settings`() {
        val size = style.size
        val tonal = "actionFill" to "tonal"
        assertEquals(
            BarButtonLook(circled = true, side = size.controlMd, glyphSize = size.iconMd, joined = false, stroke = 0.dp),
            look("topBar", tonal, "actionSize" to "controlMd", "actionGlyph" to "auto") { it.barButtonLook() },
        )
        assertEquals(
            BarButtonLook(circled = true, side = size.touch, glyphSize = size.iconLg, joined = true, stroke = 0.dp),
            look("topBar", tonal, "actionSize" to "touch", "actionGlyph" to "iconLg", "actionGroup" to "joined") { it.barButtonLook() },
        )
        val compact = look("iconButton") { it.size("sizeCompact") }
        assertEquals(
            BarButtonLook(circled = false, side = compact, glyphSize = size.iconSm, joined = false, stroke = 0.dp),
            look("topBar", "actionFill" to "ghost", "actionGlyph" to "auto", "actionGroup" to "joined") { it.barButtonLook() },
        )
        assertEquals(size.iconLg, look("topBar", "actionFill" to "ghost", "actionGlyph" to "iconLg") { it.barButtonLook() }.glyphSize)
    }

    @Test
    fun `joined actions share a capsule without the primary one`() {
        val plain = DSBarAction(DSGlyph.search, "Search") {}
        val primary = DSBarAction(DSGlyph.plus, "Add", DSIconButtonEmphasis.primary) {}
        assertEquals(listOf(listOf(0), listOf(1)), actionGroups(listOf(plain, plain), joined = false))
        assertEquals(listOf(listOf(0, 1), listOf(2)), actionGroups(listOf(plain, plain, primary), joined = true))
        assertEquals(listOf(listOf(0, 2), listOf(1)), actionGroups(listOf(plain, primary, plain), joined = true))
        assertEquals(listOf(listOf(0), listOf(1)), actionGroups(listOf(primary, plain), joined = true))
        assertEquals(listOf(listOf(0, 2), listOf(1)), actionGroups(listOf(plain, plain, plain), joined = true, apart = setOf(1)))
    }

    @Test
    fun `the back button's glyph follows the setting`() {
        assertEquals(DSGlyph.arrowLeft, look("topBar", "backGlyph" to "arrow") { it.backGlyph() })
        assertEquals(DSGlyph.chevronLeft, look("topBar", "backGlyph" to "chevron") { it.backGlyph() })
    }

    @Test
    fun `a surface floating button is raised with an edge of its own, whatever its stroke`() {
        val edges =
            listOf("none", "hairline").map { edge ->
                look("fab", "color" to "surface", "stroke" to "thick", "surfaceStroke" to edge) { it.fabFill() }
            }
        assertEquals(listOf(strokes.none, strokes.hairline).map { DSFill(colors.surfaceRaised, colors.text, colors.border, it) }, edges)
        assertEquals(strokes.hairline, look("fab", "color" to "surface", "stroke" to "none") { it.fabFill() }.borderWidth)
        assertEquals(colors.primary, look("fab", "color" to "primary") { it.fabFill() }.background)
    }

    @Test
    fun `an avatar stands back or leads somewhere, with a faint line when told`() {
        fun fill(vararg settings: Pair<String, String>) = look("avatar", *settings) { it.avatarFill() }
        assertEquals(listOf(colors.borderStrong, colors.text), fill("fill" to "muted").run { listOf(background, content) })
        assertEquals(listOf(colors.link, colors.bg), fill("fill" to "link").run { listOf(background, content) })
        assertEquals(colors.borderStrong, fill("fill" to "outline").border)
        assertEquals(colors.border, fill("fill" to "outline", "outlineColor" to "faint").border)
        val sizes = listOf("iconMd", "iconLg").map { step -> look("avatar", "sizeTiny" to step) { DSAvatarSize.tiny.side(it) } }
        assertEquals(listOf(style.size.iconMd, style.size.iconLg), sizes)
    }

    @Test
    fun `the line of an outlined button is the one its style names`() {
        val lines = mapOf("strong" to colors.borderStrong, "faint" to colors.border, "control" to colors.borderControl)

        fun settings(word: String) = arrayOf("secondaryFill" to "outline", "secondaryColor" to "accent", "outlineColor" to word)

        fun button(word: String) = look("button", *settings(word)) { it.buttonFill(DSButtonEmphasis.secondary) }.border

        fun icon(word: String) = look("iconButton", *settings(word)) { it.iconButtonFill(DSIconButtonEmphasis.secondary) }.border
        assertEquals(lines, lines.mapValues { (word, _) -> button(word) })
        assertEquals(lines, lines.mapValues { (word, _) -> icon(word) })
        assertEquals(listOf(colors.accentText, colors.accentText), listOf(button("label"), icon("label")))
        // Another fill has its own line.
        val tonal = look("button", "secondaryFill" to "tonal", "outlineColor" to "label") { it.buttonFill(DSButtonEmphasis.secondary) }
        assertEquals(colors.border, tonal.border)
        val chosen = look("button", "primaryFill" to "solid", "primaryColor" to "selection") { it.buttonFill(DSButtonEmphasis.primary) }
        assertEquals(listOf(colors.selection, colors.onSelection), listOf(chosen.background, chosen.content))
    }

    @Test
    fun `an icon button is subtle, soft or inverse, and half as strong where nothing scrolls under it`() {
        fun fill(vararg settings: Pair<String, String>) =
            look("iconButton", *settings) { it.iconButtonFill(DSIconButtonEmphasis.secondary) }.run { listOf(background, content) }
        val accent = "secondaryColor" to "accent"
        assertEquals(listOf(colors.bgSubtle, colors.accentText), fill("secondaryFill" to "subtle", accent))
        assertEquals(listOf(colors.accentSoft, colors.onAccentSoft), fill("secondaryFill" to "soft"))
        assertEquals(listOf(colors.surfaceInverse, colors.textInverse), fill("secondaryFill" to "inverse", accent))
        val half = arrayOf("secondaryFill" to "tonal", "secondaryStrength" to "half")
        assertEquals(colors.surfaceSunken.run { copy(alpha = alpha * 0.5f) }, fill(*half).first())
        var floating: DSFill? = null
        look("iconButton", *half) {
            CompositionLocalProvider(LocalDSOverPage provides true) { floating = it.iconButtonFill(DSIconButtonEmphasis.secondary) }
        }
        assertEquals(colors.surfaceSunken, floating?.background)
        val quiet =
            listOf("textFaint", "link").map { word ->
                look("iconButton", "tertiaryColor" to word) { it.iconButtonFill(DSIconButtonEmphasis.tertiary) }.content
            }
        assertEquals(listOf(colors.textFaint, colors.link), quiet)
    }

    @Test
    fun `a chip is soft, has a larger glyph and a stronger line once chosen`() {
        assertEquals(
            listOf(colors.accentSoft, colors.onAccentSoft),
            look("chips", "fill" to "soft") {
                it.chipFill(false)
            }.run { listOf(background, content) },
        )
        val sizes = listOf("iconSm", "between", "iconMd").map { word -> look("chips", "glyphSize" to word) { it.chipGlyph() } }
        assertEquals(listOf(style.size.iconSm, (style.size.iconSm + style.size.iconMd) / 2, style.size.iconMd), sizes)
        val wide = arrayOf("selectedFill" to "outline", "stroke" to "thin", "selectedStroke" to "thick")
        assertEquals(
            listOf(strokes.thick, strokes.thin),
            listOf(true, false).map { chosen ->
                look("chips", *wide) { it.chipFill(chosen) }.borderWidth
            },
        )
        assertEquals(0.dp, look("chips", "selectedFill" to "neutral", "selectedStroke" to "thick") { it.chipFill(true) }.borderWidth)
    }

    @Test
    fun `a field has the ground and the line in use that its style says`() {
        fun ground(vararg settings: Pair<String, String>) = look("textInput", *settings) { it.inputLook() }.background(colors)
        val filled = "field" to "filled"
        val grounds = listOf("auto", "surface", "bg", "deep").map { ground(filled, "fieldFill" to it) }
        assertEquals(listOf(colors.surfaceSunken, colors.surface, colors.bg, colors.bgDeep), grounds)
        assertEquals(Color.Transparent, ground("field" to "underlined", "fieldFill" to "deep"))
        // Text Area and Select take theirs from Text Input too.
        assertEquals(colors.bgDeep, look("select", filled, "fieldFill" to "deep") { it.inputLook() }.background(colors))
        val lines = listOf("focus", "accent").map { word -> look("select", "focusColor" to word) { it.inputLook() }.lineInUse(colors) }
        assertEquals(listOf(colors.focus, colors.accent), lines)
        val dots = listOf("text", "success").map { word -> look("codeInput", "dotColor" to word) { it.dotColor(wrong = false) } }
        assertEquals(listOf(colors.text, colors.success), dots)
        assertEquals(colors.danger, look("codeInput", "dotColor" to "success") { it.dotColor(wrong = true) })
    }

    @Test
    fun `a row's faint glyphs, its larger chevron and the room after its leading part`() {
        assertEquals(colors.textFaint, look("listItem", "chevronColor" to "textFaint") { it.glyphColor("chevronColor") })
        assertEquals(style.size.iconLg * 4 / 3, look("listItem", "chevronSize" to "iconXl") { it.glyphSize("chevronSize") })
        val gaps = listOf("auto", "sm", "lg").map { word -> look("listItem", "leadingGap" to word) { it.leadGap() } }
        assertEquals(listOf(null, style.space.sm, style.space.lg), gaps)
        assertEquals(RowPlaces(), rowPlaces(width = 100, before = 20, end = 0, gap = 30, word = 70, leadGap = 10))
        assertEquals(RowPlaces(beforeIsAbove = true), rowPlaces(width = 100, before = 20, end = 0, gap = 30, word = 70))
        val lines =
            listOf("strong", "faint").map { word ->
                look("featureItem", "iconContainer" to "outline", "outlineColor" to word) { it.featureFill() }.border
            }
        assertEquals(listOf(colors.borderStrong, colors.border), lines)
    }

    @Test
    fun `a field group's box, its lines between rows and its rail`() {
        val box = FieldLook("outlined", radius = 99.dp, stroke = 1.dp, focusStroke = 2.dp, height = 40.dp, padX = 16.dp).joined()
        assertEquals(20.dp, box.radius)
        assertEquals(16.dp, box.padX)
        assertEquals(0.dp, look("fieldGroup", "field" to "underlined", "padX" to "lg") { it.inputLook().joined() }.padX)

        val first = RowPlace(isFirst = true, isLast = false, hasRail = true)
        val last = RowPlace(isFirst = false, isLast = true, hasRail = true)
        val pad = style.space.lg
        val start = look("fieldGroup") { last.fieldStart(pad) }
        assertEquals(pad + style.size.iconSm, start)
        assertEquals(style.size.iconSm + style.space.sm, look("fieldGroup") { last.fieldStart(0.dp) })
        assertEquals(0.dp, look("fieldGroup") { last.copy(hasRail = false).fieldStart(pad) })
        // A ring in the first row follows the box at its end, and not beside the rail.
        val corners = RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 4.dp, bottomStart = 4.dp)
        assertEquals(corners, first.shape(12.dp, inner = 4.dp))
        // From where the words start to the padding, from edge to edge, and never over the first row.
        assertEquals(start + pad to pad, dividerInsets("inset", last, start, pad))
        assertEquals(0.dp to 0.dp, dividerInsets("full", last, start, pad))
        assertEquals(null, dividerInsets("none", last, start, pad))
        assertEquals(null, dividerInsets("full", first, start, pad))
        val marks = listOf("text", "accent").map { word -> look("fieldGroup", "startMark" to word) { it.startMark() } }
        assertEquals(listOf(colors.text, colors.accentText), marks)
    }

    @Test
    fun `titles are strong on the page and on a card, and not on a fill, on glass or in a role that is no title`() {
        val linear = bundledLibrary().style("linear")
        val theme = linear.themes.first { it.dark.textStrong != it.dark.text }.dark
        assertEquals(listOf(true, false), listOf(linear.type.title, linear.type.body).map { it.isTitle })
        val grounds = listOf(theme.bg, theme.surface, theme.ground(theme.surfaceRaised), Color.Transparent)
        assertEquals(listOf(true), grounds.map { DSFill(it, theme.text).keepsStrongTitles(theme) }.distinct())
        assertEquals(false, DSFill(theme.primary, theme.onPrimary).keepsStrongTitles(theme))
        assertEquals(false, DSFill(theme.surface, theme.text, material = DSFillMaterial.glass).keepsStrongTitles(theme))
        assertEquals(colors.text, colors.textStrong)
    }

    @Test
    fun `a chosen chip is the selection where it is solid, and a placeholder is muted also where the theme has a fainter colour`() {
        val spotify =
            bundledLibrary()
                .style("spotify")
                .themes
                .first { it.dark.selection != it.dark.accent }
                .dark

        fun fill(word: String) = spotify.fill(word, DSTone.selection, 0.dp, strokes, DSSolidBorder.fill)
        assertEquals(listOf(spotify.selection, spotify.onSelection), fill("solid").run { listOf(background, content) })
        assertEquals(spotify.accentText, fill("outline").content)
        assertEquals(colors.selection, look("chips", "selectedFill" to "solid") { it.chipFill(true) }.background)
        val faint =
            bundledLibrary()
                .style("linear")
                .themes
                .first()
                .dark
        assertNotEquals(faint.textMuted, faint.textFaint)
        assertEquals(faint.textMuted, FieldLook("filled", 0.dp, 0.dp, 2.dp, 40.dp, 8.dp).ink(faint).placeholder)
    }

    @Test
    fun `a soft secondary button is tonal inside a message`() {
        assertEquals(DSFill(colors.accentSoft, colors.onAccentSoft, colors.border), look("button") { dsFill("soft", DSTone.neutral) })
        val words = listOf(false, true).map { inside -> look("button", "secondaryFill" to "soft") { it.secondaryButtonFill(inside) } }
        assertEquals(listOf("soft", "tonal"), words)
        assertEquals("outline", look("button", "secondaryFill" to "outline") { it.secondaryButtonFill(true) })
    }

    @Test
    fun `a solid notice is the tone's own colour whatever the fill setting`() {
        val danger = look("inlineNotice", "fill" to "surface", "stroke" to "thin") { it.noticeFill(DSTone.danger, solid = true) }
        assertEquals(listOf(colors.danger, colors.onDanger), listOf(danger.background, danger.content))
        assertEquals(0.dp, danger.borderWidth)
        val neutral = look("inlineNotice") { it.noticeFill(DSTone.neutral, solid = true) }
        assertEquals(listOf(colors.surfaceInverse, colors.textInverse), listOf(neutral.background, neutral.content))
    }

    @Test
    fun `a selected row's title takes the accent only with text`() {
        val ghost = DSFill(Color.Transparent, colors.text)
        assertEquals(colors.accentText, look("listItem") { titleColor("text", ghost) })
        assertEquals(colors.text, look("listItem") { titleColor("bar", ghost) })
        assertEquals(colors.text, look("listItem") { titleColor(null, ghost) })
    }

    @Test
    fun `selectedRadius is a radius token`() {
        assertEquals(style.shape.none, look("listItem", "selectedRadius" to "none") { it.radius("selectedRadius") })
        assertEquals(style.shape.md, look("listItem", "selectedRadius" to "md") { it.radius("selectedRadius") })
    }

    @Test
    fun `a leading icon's container follows the setting and the selection`() {
        assertNull(look("listItem", "iconContainer" to "none") { it.iconFill(null) })
        val tonal = look("listItem", "iconContainer" to "tonal") { it.iconFill(null) }
        assertEquals(colors.surfaceSunken, tonal?.background)
        assertEquals(colors.text, tonal?.content)
        val outline = look("listItem", "iconContainer" to "outline") { it.iconFill(null) }
        assertEquals(DSFill(Color.Transparent, colors.text, colors.border, strokes.hairline), outline)
        assertEquals(
            colors.onAccentSoft,
            look("listItem", "iconContainer" to "tonal") { it.iconFill(colors.onAccentSoft) }?.content,
        )
    }

    @Test
    fun `a quiet search field has a height and corners of its own`() {
        val settings =
            arrayOf(
                "field" to "inverse",
                "radius" to "xs",
                "height" to "controlLg",
                "quietRadius" to "full",
                "quietHeight" to "controlSm",
            )
        val looks = DSSearchFieldTone.entries.map { tone -> look("searchField", *settings) { it.searchLook(tone) } }
        val sizes = look("searchField") { listOf(DSTheme.size.controlLg, DSTheme.size.controlSm) }
        assertEquals(sizes, looks.map { it.height })
        assertEquals(listOf("inverse", "filled"), looks.map { it.field })
    }

    @Test
    fun `the disc of a filled clear button is muted, and part of the text colour on an inverse field`() {
        val (inverse, quiet) = DSSearchFieldTone.entries.map { tone -> look("searchField", "field" to "inverse") { it.searchLook(tone) } }
        assertEquals(colors.textMuted, quiet.discColor(colors))
        assertEquals(colors.textInverse.copy(alpha = 0.7f), inverse.discColor(colors))
    }

    @Test
    fun `an inverse search field turns its colours round and has no line`() {
        val inverse = FieldLook("inverse", 8.dp, 2.dp, 2.dp, 40.dp, 12.dp)
        assertEquals(colors.surfaceInverse, inverse.background(colors))
        assertEquals(0.dp, inverse.restingLine(strokes.thin))
        val ink = inverse.ink(colors)
        assertEquals(listOf(colors.textInverse, colors.textInverse), listOf(ink.text, ink.glyph))
        assertEquals(colors.textInverse.copy(alpha = 0.7f), ink.placeholder)
        val outlined = FieldLook("outlined", 8.dp, 0.dp, 2.dp, 40.dp, 12.dp)
        assertEquals(colors.surface, outlined.background(colors))
        assertEquals(strokes.thin, outlined.restingLine(strokes.thin))
        assertEquals(listOf(colors.text, colors.textMuted), listOf(outlined.ink(colors).text, outlined.ink(colors).placeholder))
    }

    @Test
    fun `an inverse switch thumb is the same on and off`() {
        val thumbs: @Composable (DSComponentStyle) -> List<Color> = { switch ->
            listOf(true, false).map { switch.thumbColor(it, dsFill("solid")) }
        }
        assertEquals(listOf(colors.onPrimary, colors.bg), look("switch", "thumbColor" to "content", read = thumbs))
        assertEquals(listOf(colors.surfaceInverse, colors.surfaceInverse), look("switch", "thumbColor" to "inverse", read = thumbs))
    }

    @Test
    fun `a small slider thumb is 14 across and a bar keeps its width`() {
        val linear = bundledLibrary().style("linear")
        val large = linear.size.iconLg
        assertEquals(
            DpSize(large, large),
            look("slider", "thumbSize" to "regular", "thumb" to "round", of = linear) { it.sliderThumbSize() },
        )
        assertEquals(
            DpSize(14.dp, 14.dp),
            look("slider", "thumbSize" to "small", "thumb" to "square", of = linear) { it.sliderThumbSize() },
        )
        val bar = look("slider", "thumbSize" to "small", "thumb" to "bar", "stroke" to "none", of = linear) { it.sliderThumbSize() }
        assertEquals(DpSize(4.dp, 14.dp), bar)
        // A size between two steps comes before all of these.
        val own = openCodeOver("""{ "between": { "slider": { "thumb": 22 } } }""")
        assertEquals(DpSize(22.dp, 22.dp), look("slider", "thumbSize" to "small", of = own) { it.sliderThumbSize() })
    }

    @Test
    fun `the unfilled slider track takes the setting's colour`() {
        val expected =
            mapOf(
                "strong" to colors.borderStrong,
                "border" to colors.border,
                "borderSoft" to colors.borderSoft,
                "sunken" to colors.surfaceSunken,
            )
        assertEquals(expected, expected.mapValues { (word, _) -> look("slider", "trackColor" to word) { it.sliderTrackColor() } })
    }

    @Test
    fun `quiet chips have no edge`() {
        assertEquals(DSFill(Color.Transparent, colors.textMuted), look("chips", "fill" to "ghost") { it.chipFill(false) })
        val neutral = look("chips", "selectedFill" to "neutral", "stroke" to "thick") { it.chipFill(true) }
        assertEquals(listOf(colors.surfaceSunken, colors.text), listOf(neutral.background, neutral.content))
        assertEquals(0.dp, neutral.borderWidth)
    }

    @Test
    fun `a tab bar fills with the page's colour when told`() {
        assertEquals(colors.surface, look("tabBar", "fill" to "surface") { it.barFill(1.dp) }.background)
        assertEquals(DSFill(colors.bg, colors.text, colors.border, 1.dp), look("tabBar", "fill" to "bg") { it.barFill(1.dp) })
    }

    @Test
    fun `the page fades out behind a docked tab bar only`() {
        fun fill(container: String) = look("tabBar", "fill" to "fade", "container" to container, "material" to "glass") { it.barFill(1.dp) }
        assertEquals(DSFill(Color.Transparent, colors.text), fill("docked"))
        assertEquals(DSFill(colors.bg, colors.text, colors.border, 1.dp), fill("floating"))
    }

    @Test
    fun `a tab bar's label at rest can be regular`() {
        val weights =
            listOf("same", "regular").map { word ->
                look("tabBar", "text" to "label", "restWeight" to word) { bar ->
                    listOf(true, false).map {
                        bar.itemText(it).text.fontWeight
                    }
                }
            }
        assertEquals(listOf(listOf(FontWeight(700), FontWeight(700)), listOf(FontWeight(700), FontWeight.Normal)), weights)
    }

    @Test
    fun `an icon button's glyph follows its colours, and the bar's on a bar`() {
        val accent =
            look(
                "iconButton",
                "secondaryFill" to "tonal",
                "secondaryColor" to "accent",
            ) { it.iconButtonFill(DSIconButtonEmphasis.secondary) }
        assertEquals(listOf(colors.surfaceSunken, colors.accentText), listOf(accent.background, accent.content))
        val plain = { onBar: Boolean ->
            look("iconButton", "tertiaryColor" to "textMuted") { style ->
                var fill: DSFill? = null
                CompositionLocalProvider(LocalDSOnBar provides onBar) { fill = style.iconButtonFill(DSIconButtonEmphasis.tertiary) }
                fill?.content
            }
        }
        assertEquals(listOf(colors.textMuted, colors.text), listOf(plain(false), plain(true)))
    }

    @Test
    fun `an icon button's accent is the one for words`() =
        assertEquals(
            colors.accentText,
            look("iconButton", "tertiaryColor" to "accent") { it.iconButtonFill(DSIconButtonEmphasis.tertiary).content },
        )

    @Test
    fun `a button's words take the colour its style asks for, except where the fill or a message has one`() {
        fun ink(
            emphasis: DSButtonEmphasis,
            vararg settings: Pair<String, String>,
            inMessage: Boolean = false,
        ) = look("button", *settings) { style ->
            var fill: DSFill? = null
            CompositionLocalProvider(LocalDSInMessage provides inMessage) { fill = style.buttonFill(emphasis) }
            requireNotNull(fill)
        }
        val secondary = DSButtonEmphasis.secondary
        listOf("outline", "tonal", "surface").forEach { word ->
            assertEquals(word, colors.accentText, ink(secondary, "secondaryFill" to word, "secondaryColor" to "accent").content)
            assertEquals(word, colors.textMuted, ink(secondary, "secondaryFill" to word, "secondaryColor" to "textMuted").content)
        }
        assertEquals(colors.borderStrong, ink(secondary, "secondaryFill" to "outline", "secondaryColor" to "accent").border)
        assertEquals(colors.onAccentSoft, ink(secondary, "secondaryFill" to "soft", "secondaryColor" to "textMuted").content)
        assertEquals(colors.text, ink(secondary, "secondaryFill" to "outline", "secondaryColor" to "accent", inMessage = true).content)
        val link = ink(DSButtonEmphasis.tertiary, "tertiaryFill" to "underline", "tertiaryColor" to "accent")
        assertEquals(colors.accentText to true, link.content to link.underline)
    }

    @Test
    fun `a tag on the grey fill and on none keeps the word in its tone's colour`() {
        val inks =
            mapOf(DSTagTone.neutral to colors.text, DSTagTone.accent to colors.accentText, DSTagTone.danger to colors.dangerText)
        inks.forEach { (tone, ink) ->
            val neutral = look("tag", "fill" to "neutral", "stroke" to "thin", "neutralColor" to "text") { it.tagFill(tone) }
            assertEquals(DSFill(colors.surfaceSunken, ink, colors.border, 1.dp), neutral)
            assertEquals(
                DSFill(Color.Transparent, ink),
                look("tag", "fill" to "ghost", "stroke" to "thin", "neutralColor" to "text") {
                    it.tagFill(tone)
                },
            )
        }
    }

    @Test
    fun `a solid container is primary with its glyph on it, and only a ring takes the tone of its row`() {
        val solid = look("listItem", "iconContainer" to "solid") { it.iconFill(colors.onAccentSoft, colors.dangerText) }
        assertEquals(colors.primary to colors.onPrimary, solid?.background to solid?.content)
        val ring = look("listItem", "iconContainer" to "outline") { it.iconFill(null, colors.dangerText, destructive = true) }
        assertEquals(colors.dangerText to true, ring?.content to ring?.destructive)
        val tonal = look("listItem", "iconContainer" to "tonal") { it.iconFill(null, colors.dangerText) }
        assertEquals(colors.text, tonal?.content)
    }

    @Test
    fun `a title takes the tone of its row unless the row is selected with a colour`() {
        val fill = DSFill(Color.Transparent, colors.onAccentSoft)
        val inks =
            mapOf(
                DSListItemTone.muted to colors.textMuted,
                DSListItemTone.accent to colors.accentText,
                DSListItemTone.danger to colors.dangerText,
                DSListItemTone.faint to colors.textMuted,
                DSListItemTone.link to colors.link,
            )
        inks.forEach { (tone, ink) ->
            fun title(mark: String?) = look("listItem") { titleColor(mark, fill, tone.ink()) }
            assertEquals(listOf(ink, ink, ink), listOf(title(null), title("bar"), title("outline")))
            assertEquals(listOf(colors.onAccentSoft, colors.accentText), listOf(title("tonal"), title("text")))
        }
        assertEquals(colors.onAccentSoft, look("listItem") { titleColor(null, fill, DSListItemTone.default.ink()) })
        assertEquals(colors.accentText, look("listItem", "leadingColor" to "accent") { it.glyphColor("leadingColor") })
    }

    @Test
    fun `the end of a row stands beside its title and not further out than its padding`() {
        assertEquals(2, besideTitle(top = 0, title = 24, own = 20, row = 64, reach = 12))
        assertEquals(-8, besideTitle(top = 0, title = 24, own = 40, row = 64, reach = 12))
        assertEquals(-4, besideTitle(top = 0, title = 24, own = 40, row = 64, reach = 4))
        assertEquals(12, besideTitle(top = 20, title = 24, own = 40, row = 40, reach = 12))
    }

    @Test
    fun `a button on an inverse field has the field's ink, and one in primary turns round`() {
        fun onInverse(fill: @Composable () -> DSFill): @Composable () -> DSFill =
            {
                var found: DSFill? = null
                CompositionLocalProvider(LocalDSFieldInk provides colors.textInverse) { found = fill() }
                requireNotNull(found)
            }

        fun button(
            emphasis: DSButtonEmphasis,
            inPrimary: Boolean = false,
        ) = look(
            "button",
            "tertiaryFill" to "ghost",
            "secondaryFill" to "outline",
        ) { onInverse { it.buttonFill(emphasis).inField(inPrimary) }() }
        assertEquals(colors.textInverse, button(DSButtonEmphasis.tertiary).content)
        assertEquals(colors.textInverse, button(DSButtonEmphasis.secondary).content)
        assertEquals(
            listOf(colors.textInverse, colors.surfaceInverse),
            button(DSButtonEmphasis.primary, true).run { listOf(background, content) },
        )
        assertEquals(listOf(colors.selection, colors.onSelection), button(DSButtonEmphasis.primary).run { listOf(background, content) })
        // On any other field it stays as it is.
        val quiet = look("button", "primaryFill" to "solid") { it.buttonFill(DSButtonEmphasis.primary).inField(true) }
        assertEquals(listOf(colors.selection, colors.onSelection), listOf(quiet.background, quiet.content))
    }

    @Test
    fun `a button in a group has the corners of its own look`() {
        val zalando = bundledLibrary().style("zalando")
        val corners = mutableListOf<RoundedCornerShape>()
        compose {
            DSTheme(zalando, dark = false) {
                listOf(null, DSButtonLook.own("zalando.block")).forEach { corners += DSButtonGroupItem("Later", {}, look = it).corners() }
            }
        }
        assertEquals(listOf(zalando.shape.full, zalando.shape.sm).map { RoundedCornerShape(it) }, corners)
    }

    @Test
    fun `the line of an outlined split button is the one its style names`() {
        val lines =
            mapOf(
                "strong" to colors.borderStrong,
                "faint" to colors.border,
                "control" to colors.borderControl,
                "label" to colors.text,
            )

        fun line(
            fill: String,
            word: String,
        ) = look(
            "splitButton",
            "secondaryFill" to fill,
            "outlineColor" to word,
        ) { it.splitButtonFill(DSSplitButtonEmphasis.secondary) }.border
        assertEquals(lines, lines.mapValues { (word, _) -> line("outline", word) })
        assertEquals(colors.border, line("tonal", "label"))
    }

    @Test
    fun `a field with something wrong keeps the danger line while it is in use`() {
        val field = FieldLook("outlined", 8.dp, 1.dp, 2.dp, 40.dp, 12.dp).joined()
        assertEquals(
            listOf(colors.danger, colors.danger),
            listOf(true, false).map { field.lineColor(colors, focused = it, isError = true) },
        )
        assertEquals(colors.focus, field.lineColor(colors, focused = true, isError = false))
    }

    @Test
    fun `the line between two fields starts where the words do, also without a ground`() {
        val row = RowPlace(isFirst = false, isLast = true, hasRail = true)
        listOf(0.dp, 12.dp).forEach { pad ->
            val start = look("fieldGroup") { row.fieldStart(pad) }
            assertEquals(start + pad to pad, dividerInsets("inset", row, start, pad))
        }
        assertEquals(style.size.iconSm + style.space.sm, look("fieldGroup") { row.fieldStart(0.dp) })
    }

    @Test
    fun `a badge's middle lies on the edge of the shape at 45 degrees`() {
        assertEquals(0.1464f, cornerInset(40.dp, 999.dp), 0.0001f)
        assertEquals(0.1464f, cornerInset(40.dp, 20.dp), 0.0001f)
        assertEquals(0.0732f, cornerInset(40.dp, 10.dp), 0.0001f)
        assertEquals(0f, cornerInset(40.dp, 0.dp), 0f)
    }

    @Test
    fun `a tiny avatar shows one whole character`() =
        assertEquals(
            listOf("", "R", "🚶", "E\u0301", "👩\u200D👧"),
            listOf("", "RO", "🚶A", "E\u0301A", "👩\u200D👧B").map { it.firstLetter() },
        )

    @Test
    fun `a row's fill keeps clear of its text`() {
        val open = rowInset(padX = 0.dp, clear = 8.dp, inBlock = false, flush = false)
        assertEquals(listOf(8.dp, 8.dp, 0.dp), listOf(open.outset, open.padding, open.content))
        val block = rowInset(padX = 0.dp, clear = 8.dp, inBlock = true, flush = false)
        assertEquals(listOf(0.dp, 8.dp), listOf(block.outset, block.padding))
        val wide = rowInset(padX = 14.dp, clear = 8.dp, inBlock = false, flush = false)
        assertEquals(listOf(0.dp, 14.dp), listOf(wide.outset, wide.padding))
        val sheet = rowInset(padX = 14.dp, clear = 8.dp, inBlock = false, flush = true)
        assertEquals(0.dp, sheet.content)
    }

    @Test
    fun `a labelled icon button's label takes its tone at every emphasis`() {
        val expected = mapOf("default" to colors.text, "muted" to colors.textMuted, "accent" to colors.accentText)
        assertEquals(expected, expected.mapValues { (tone, _) -> look("iconButton", "labelTone" to tone) { it.iconButtonLabelColor() } })
    }

    @Test
    fun `a media tile's corners are a circle only when it is one`() {
        fun corner(
            radius: String,
            shape: DSMediaTileShape,
        ) = look("mediaTile", "pictureRadius" to radius) { it.pictureCorner(shape) }
        assertEquals(style.shape.sm, corner("sm", DSMediaTileShape.square))
        assertEquals(style.shape.lg, corner("full", DSMediaTileShape.wide))
        assertEquals(style.shape.full, corner("sm", DSMediaTileShape.circle))
    }

    @Test
    fun `a media tile's title takes the setting's lines, or all with large text`() {
        val lines = listOf("one", "two").map { word -> look("mediaTile", "titleLines" to word) { it.titleLines(whole = false) } }
        assertEquals(listOf(1, 2), lines)
        assertEquals(Int.MAX_VALUE, look("mediaTile", "titleLines" to "one") { it.titleLines(whole = true) })
    }

    @Test
    fun `a wide tile shows its picture whole at the height the style sets`() {
        fun height(
            word: String,
            shape: DSMediaTileShape,
        ) = look("mediaTile", "pictureHeight" to word) { it.pictureHeight(shape) }
        val wide = DSMediaTileShape.wide
        assertEquals(
            listOf(null, style.size.controlMd, style.size.controlLg),
            listOf("auto", "controlMd", "controlLg").map { height(it, wide) },
        )
        assertNull(height("controlMd", DSMediaTileShape.square))
    }

    @Test
    fun `the ground of a card or a surface can be the page's or a shade of it`() {
        val grounds = listOf("surface", "bg", "subtle").map { word -> look("card") { dsFill(word, stroke = 1.dp) } }
        assertEquals(listOf(colors.surface, colors.bg, colors.bgSubtle).map { DSFill(it, colors.text, colors.border, 1.dp) }, grounds)
    }

    @Test
    fun `an outset counts on a page and for nothing in a carousel`() {
        assertEquals(listOf(12.dp, 0.dp, 0.dp), DSCarouselItem.entries.map { it.outset(12.dp) })
        // What is in a card that fills its item does not fill it once more, and is still in the carousel.
        assertEquals(listOf(DSCarouselItem.none, DSCarouselItem.own, DSCarouselItem.own), DSCarouselItem.entries.map { it.inside })
    }

    @Test
    fun `equal items are as tall as the tallest and never lower than asked`() {
        assertEquals(
            listOf(90, 120, 0),
            listOf(equalHeight(listOf(40, 90, 60), 80), equalHeight(listOf(40, 90), 120), equalHeight(emptyList(), 0)),
        )
    }

    @Test
    fun `a page header's eyebrow and icon follow their settings`() {
        val expected = mapOf("textSubtle" to colors.textSubtle, "textMuted" to colors.textMuted, "accent" to colors.accentText)
        assertEquals(expected, expected.mapValues { (word, _) -> look("pageHeader", "eyebrowColor" to word) { it.eyebrowColor() } })
        val sizes = listOf("iconMd", "iconLg").map { word -> look("pageHeader", "iconSize" to word) { it.headerIconSize() } }
        assertEquals(listOf(DSIconSize.medium, DSIconSize.large), sizes)
    }

    @Test
    fun `a split row's gaps are its two settings or nothing`() {
        val gaps = look("splitRow", "gap" to "md", "gapTight" to "xs") { row -> DSSplitRowGap.entries.map { row.gap(it) } }
        assertEquals(listOf(style.space.md, style.space.xs, 0.dp), gaps)
    }

    @Test
    fun `a size between two steps reaches the control it names`() {
        fun <T> on(
            id: String,
            component: String,
            look: DSLook? = null,
            read: @Composable (DSComponentStyle) -> T,
        ): T {
            val results = mutableListOf<T>()
            compose { DSTheme(bundledLibrary().style(id), dark = true) { results += read(DSTheme.component(component, look)) } }
            return results.single()
        }
        assertEquals(DpSize(9.dp, 9.dp), on("spotify", "slider") { it.sliderThumbSize() })
        assertEquals(
            listOf(0.dp, style.space.xxs, style.space.xxs),
            look("slider") { listOf(sliderGap(9.dp), sliderGap(14.dp), sliderGap(24.dp)) },
        )
        assertEquals(36.dp, on("reddit", "button", DSButtonLook.own("reddit.filter")) { it.height(DSButtonSize.compact) })
        val reddit = bundledLibrary().style("reddit")
        val compact = on("reddit", "button") { button -> button.height(DSButtonSize.compact) to button.size("heightCompact") }
        assertEquals(compact.second, compact.first)
        assertNotEquals(36.dp, compact.first)
        assertEquals(reddit.size.iconLg, on("reddit", "button", DSButtonLook.own("reddit.filter")) { it.height(DSButtonSize.mini) })
        assertEquals(
            14.5f,
            on("linear", "button") {
                it
                    .textBetween("textMini")
                    ?.text
                    ?.fontSize
                    ?.value
            },
        )
        assertEquals(listOf(15.dp, 12.dp), listOf("linear", "opencode").map { id -> on(id, "button") { it.miniGlyph() } })
    }

    @Test
    fun `a top bar's own room and its largest glyph`() {
        val bare = look("topBar", "actionFill" to "ghost", "actionGlyph" to "iconXl", "actionGap" to "lg") { it.barButtonLook() }
        assertEquals(listOf(style.size.iconLg * 4 / 3, style.space.lg), listOf(bare.glyphSize, bare.gap))
        assertNull(look("topBar", "actionGap" to "auto") { it.barButtonLook() }.gap)
        val more = listOf("auto", "md", "lg").map { word -> look("topBar", "leadingGap" to word) { it.moreLeadingGap() } }
        assertEquals(listOf(0.dp, style.space.md - style.space.sm, style.space.lg - style.space.sm), more)
    }

    @Test
    fun `the glyph on a header's picture is a compact icon button's or what the style sets`() {
        val sizes = listOf("auto", "iconMd", "iconLg").map { word -> look("mediaHeader", "actionGlyph" to word) { it.pictureGlyph() } }
        assertEquals(listOf(style.size.iconSm, style.size.iconMd, style.size.iconLg), sizes)
    }

    @Test
    fun `a button of a media header is at one place in both bars`() {
        val back = DSBarAction(DSGlyph.arrowLeft, "Back") {}
        // On a page the glyph of a bare button hangs out to the edge. On the picture it is in a circle that stands there.
        val hangs =
            listOf(false, true).map { inHeader ->
                look("topBar", "actionFill" to "ghost") { bar -> barHang(bar.barButtonLook(), back, 16.dp, inHeader) }
            }
        assertEquals(16.dp, hangs.last())
        assertNotEquals(16.dp, hangs.first())
        val gaps = listOf(false, true).map { inHeader -> look("topBar", "actionFill" to "ghost") { it.barButtonLook().between(inHeader) } }
        assertEquals(listOf(style.space.xs, style.space.sm), gaps)
    }

    @Test
    fun `a modal's bar has its own title size and no room to a status bar it is not under`() {
        val whole = look("modal", "cover" to "full", "titleText" to "auto") { it.barSettings() }
        assertEquals(setOf("titleAlign", "fill"), whole.keys)
        val card = look("modal", "cover" to "card", "titleText" to "label") { it.barSettings() }
        assertEquals(listOf("label", "none"), listOf(card["titleText"], card["topGap"]))
    }

    @Test
    fun `a tab bar's label at rest has a role of its own`() {
        val sizes =
            look("tabBar", "text" to "label", "restText" to "micro") { bar -> listOf(true, false).map { bar.itemText(it).text.fontSize } }
        assertEquals(listOf(style.type.label.text.fontSize, style.type.micro.text.fontSize), sizes)
    }

    @Test
    fun `only a glyph without a shape behind it has a colour apart from its label's`() {
        fun ink(
            word: String,
            indicator: String,
        ) = look("tabBar", "selectedColor" to "text", "selectedGlyphColor" to word, "indicator" to indicator) { it.selectedGlyphInk() }
        assertEquals(listOf(null, colors.accentText, colors.primary), listOf("same", "accent", "primary").map { ink(it, "none") })
        assertEquals(listOf(colors.accentText, null, null), listOf("bar", "pill", "block").map { ink("accent", it) })
    }

    @Test
    fun `tabs are as high as the style says and a pill can be a shade of the page`() {
        fun height(
            word: String,
            indicator: String = "underline",
        ) = look("tabs", "itemHeight" to word, "indicator" to indicator) { it.tabHeight() }
        assertEquals(listOf(style.size.touch, style.size.controlSm), listOf("auto", "controlSm").map { height(it) })
        assertEquals(style.size.controlMd, height("auto", "pill"))

        fun pill(
            fill: String,
            color: String,
        ) = look("tabs", "pillFill" to fill, "selectedColor" to color) { it.pillFill(selectedColors(color)) }
        assertEquals(listOf(colors.surfaceSunken, colors.bgSubtle), listOf("auto", "subtle").map { pill(it, "text") })
        assertEquals(colors.accentSoft, pill("subtle", "accent"))
    }

    @Test
    fun `a dock in the primary colour swaps with its primary action`() {
        assertEquals(DSFill(colors.primary, colors.onPrimary), look("floatingDock") { dsFill("primary") }.copy(border = Color.Transparent))
        val inks = DSIconButtonEmphasis.entries.filter { it != DSIconButtonEmphasis.danger && it != DSIconButtonEmphasis.secondary }
        val onPrimary = inks.associateWith { look("iconButton") { button -> button.dockButtonFill(it, "primary") } }
        assertEquals(colors.onPrimary to colors.primary, onPrimary.getValue(DSIconButtonEmphasis.primary).run { background to content })
        assertEquals(colors.onPrimary, onPrimary.getValue(DSIconButtonEmphasis.tertiary).content)
        assertEquals(colors.text, look("iconButton") { it.dockButtonFill(DSIconButtonEmphasis.tertiary, "surface") }.content)
    }

    @Test
    fun `a dock with labels is never glass`() {
        val materials =
            listOf("none", "below").map { labels ->
                look("floatingDock", "material" to "glass", "fill" to "surface", "labels" to labels) { it.asksForGlass("material") }
            }
        assertEquals(listOf(true, false), materials)
    }

    @Test
    fun `a round button and a header's picture take a size between two steps`() {
        fun side(id: String): Pair<Dp, Dp> {
            var sides = 0.dp to 0.dp
            compose {
                DSTheme(bundledLibrary().style(id), dark = true) {
                    sides =
                        DSTheme.component("fab").fabSide() to DSTheme.size.controlLg + DSTheme.space.sm
                }
            }
            return sides
        }
        assertEquals(listOf(47.dp, 47.dp), listOf("linear", "zalando").map { side(it).first })
        assertEquals(side("opencode").second, side("opencode").first)
        assertEquals(listOf(384.dp, 400.dp), listOf(384.dp, 400.dp).map { DSMediaHeaderHeight.regular.on(412.dp, 900.dp, it) })
        assertEquals("no taller than the page is wide", 360.dp, DSMediaHeaderHeight.regular.on(360.dp, 900.dp, 384.dp))
        assertEquals("only a regular one", DSMediaHeaderHeight.tall.on(412.dp, 900.dp), DSMediaHeaderHeight.tall.on(412.dp, 900.dp, 384.dp))
    }

    @Test
    fun `a sheet without a title, a grabber and buttons has no head and is named by its label`() {
        fun head(
            grabber: String,
            title: String = "",
            hasButtons: Boolean = false,
        ) = look("bottomSheet", "grabber" to grabber) { it.hasHead(title, hasButtons) }
        assertEquals(false, head("none"))
        assertEquals(listOf(true, true, true), listOf(head("bar"), head("none", "Sort places"), head("none", hasButtons = true)))
        assertEquals(
            listOf("Sort places", "Create", ""),
            listOf(sheetName("Sort places", "Create"), sheetName("", "Create"), sheetName("", null)),
        )
    }

    @Test
    fun `a style asks for the panel with stops for every sheet, and no shipped one does`() {
        val asks = bundledLibrary().styles.filter { look("bottomSheet", of = it) { sheet -> sheet.asksForStops() } }
        assertEquals(emptyList<String>(), asks.map { it.id })
        val words = listOf("letGo" to "near", "travel" to "slideFade", "foot" to "window", "footRadius" to "display", "wide" to "card")
        words.forEach { assertEquals(it.first, true, look("bottomSheet", it) { sheet -> sheet.asksForStops() }) }
    }

    @Test
    fun `a floating sheet ends where a bar would begin when told`() {
        val lifts = listOf("edge", "clear").map { foot -> look("bottomSheet", "foot" to foot, "inset" to "sm") { it.footLift() } }
        assertEquals(listOf(0.dp, style.size.controlLg + style.space.sm), lifts)
    }

    @Test
    fun `labels of a dock are all drawn or none, by their words and two lines`() {
        val fits = DSDockLabel(longestWord = 60f, lines = 2)
        assertEquals(true, labelsFit(listOf(fits, DSDockLabel(64f, 1)), room = 64f))
        assertEquals("a word is never broken", false, labelsFit(listOf(fits, DSDockLabel(65f, 2)), room = 64f))
        assertEquals("no third line", false, labelsFit(listOf(fits, DSDockLabel(60f, 3)), room = 64f))
        assertEquals("three gaps and the ends", 88.dp, dockLabelRoom(424.dp, count = 4, gap = 8.dp, padding = 4.dp))
        assertEquals("no room at all", 0.dp, dockLabelRoom(20.dp, count = 4, gap = 8.dp, padding = 4.dp))
    }

    @Test
    fun `the title of a card is strong whether it can be pressed or not, but not on a colour`() {
        val linear = bundledLibrary().style("linear")
        val theme = linear.themes.first { it.dark.textStrong != it.dark.text }
        val inks = mutableListOf<Color>()
        compose {
            DSTheme(linear, theme.id, dark = true) {
                val card = dsFill(DSTheme.component("card").option("fill")).asGround()
                inks += card.cardTitleInk()
                inks += DSFill(DSTheme.colors.primary, DSTheme.colors.onPrimary).cardTitleInk()
            }
        }
        assertEquals(listOf(theme.dark.textStrong, theme.dark.onPrimary), inks)
    }

    @Test
    fun `an icon button in a bar's leading place has its glyph on the edge, and its circle as it is`() {
        val outsets = mutableListOf<Dp>()
        compose {
            DSTheme(style, dark = false) {
                val bare = BarButtonLook(circled = false, side = 48.dp, glyphSize = 24.dp, joined = false, stroke = 0.dp)
                val quiet = DSBarAction(DSGlyph.close, "Close", emphasis = DSIconButtonEmphasis.tertiary) {}
                outsets += leadingOutset(bare, quiet)
                outsets += leadingOutset(bare.copy(circled = true), quiet)
            }
        }
        assertEquals(listOf(12.dp, 0.dp), outsets)
    }

    @Test
    fun `an avatar among the actions of a bar stands alone and on the text edge`() {
        val actions = listOf(DSBarAction(DSGlyph.search, "Search") {}, DSBarAction(DSGlyph.more, "More") {}, DSBarPart {})
        assertEquals(listOf(listOf(0, 1), listOf(2)), actionGroups(actions, joined = true))
        val hangs = mutableListOf<Dp>()
        compose {
            DSTheme(
                style,
                dark = false,
            ) { hangs += buttonHang(BarButtonLook(false, 32.dp, 16.dp, false, 0.dp), actions.last(), 16.dp) }
        }
        assertEquals(listOf(16.dp), hangs)
    }

    @Test
    fun `tabs that share the width scroll as soon as one label does not fit its part`() {
        assertEquals(listOf(101, 100, 100), tabWidths(room = 301, own = listOf(60, 100, 40), gap = 0, more = 24))
        assertEquals(listOf(84, 125, 64), tabWidths(room = 301, own = listOf(60, 101, 40), gap = 0, more = 24))
        assertEquals(listOf(96, 96, 96), tabWidths(room = 304, own = listOf(60, 96, 40), gap = 8, more = 24))
        assertEquals(listOf(60, 97, 40), tabWidths(room = 304, own = listOf(60, 97, 40), gap = 8, more = -8))
    }

    @Test
    fun `a free image is as tall as its picture, and fills a place that has a height`() {
        assertEquals(Constraints.fixed(300, 200), Constraints(minWidth = 300, maxWidth = 300).forFreeImage(1.5f))
        assertEquals(Constraints.fixed(300, 200), Constraints(minWidth = 300, maxWidth = 300, maxHeight = 90).forFreeImage(1.5f))
        assertEquals(Constraints.fixed(300, 90), Constraints.fixed(300, 90).forFreeImage(1.5f))
        assertEquals(Constraints.fixed(135, 90), Constraints(maxHeight = 90).forFreeImage(1.5f))
    }

    @Test
    fun `a chosen tab scrolls into view inside the inset of a row from edge to edge`() {
        // Four tabs of 100 in a view of 300 with an inset of 16: the row is 432 wide and scrolls by 132 at most.
        fun shown(
            index: Int,
            at: Int,
        ) = scrollToShow(index * 100..index * 100 + 100 + 2 * 16, at, view = 300)
        assertEquals(listOf(null, null, 32, 132), List(4) { shown(it, at = 0) })
        assertEquals(listOf(0, 100, null, null), List(4) { shown(it, at = 132) })
        // Of one wider than the view its start shows, and nothing moves once it does.
        assertEquals(50, scrollToShow(50..400, at = 0, view = 300))
        assertEquals(null, scrollToShow(50..400, at = 50, view = 300))
    }

    /** What [read] gives for [component] in the sample style with these [settings]. */
    private fun <T> look(
        component: String,
        vararg settings: Pair<String, String>,
        of: DSStyle = style,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose {
            DSTheme(of.withSettings(mapOf(component to settings.toMap())), dark = false) {
                results +=
                    read(DSTheme.component(component))
            }
        }
        return results.single()
    }
}
