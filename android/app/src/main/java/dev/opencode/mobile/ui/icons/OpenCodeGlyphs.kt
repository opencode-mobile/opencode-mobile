package dev.opencode.mobile.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import dev.opencode.designsystem.spec.DSGlyph

// These two turn the other way from right to left in the app than in the library, which other apps draw with.
private val DescriptionGlyph = DSGlyph.own("app.description")
private val ExternalLinkGlyph = DSGlyph.own("app.externalLink")

/** Adds the app's own glyphs to the library's, once before anything draws. */
internal fun registerOpenCodeGlyphs() {
    DSGlyph.register(DescriptionGlyph.name, like = DSGlyph.file, mirror = true)
    DSGlyph.register(ExternalLinkGlyph.name, like = DSGlyph.externalLink, mirror = false)
}

/**
 * The library's glyph for an icon of [OpenCodeIcons]: the same drawing, which `OpenCodeGlyphsTest` compares path by path. Null for any
 * other picture, such as a coloured file type, which a component takes as content of its own.
 */
internal val ImageVector.libraryGlyph: DSGlyph? get() = glyphs[name]

private val glyphs: Map<String, DSGlyph> =
    mapOf(
        "Add" to DSGlyph.plus,
        "ArrowBack" to DSGlyph.arrowLeft,
        "ArrowForward" to DSGlyph.arrowRight,
        "ArrowUpward" to DSGlyph.arrowUp,
        "ArrowWarmUp" to DSGlyph.arrowUpRight,
        "Link" to DSGlyph.link,
        "ExternalLink" to ExternalLinkGlyph,
        "ArrowDownward" to DSGlyph.arrowDown,
        "Check" to DSGlyph.check,
        "ChevronRight" to DSGlyph.chevronRight,
        "KeyboardArrowDown" to DSGlyph.chevronDown,
        "Close" to DSGlyph.close,
        "ContentCopy" to DSGlyph.copy,
        "ContentPaste" to DSGlyph.paste,
        "TextSelect" to DSGlyph.textSelect,
        "CollapseContent" to DSGlyph.collapse,
        "Delete" to DSGlyph.trash,
        "Description" to DescriptionGlyph,
        "Edit" to DSGlyph.edit,
        "ExpandContent" to DSGlyph.expand,
        "Agent" to DSGlyph.brain,
        "Folder" to DSGlyph.folder,
        "CreateNewFolder" to DSGlyph.folderPlus,
        "FolderCheck" to DSGlyph.folderCheck,
        "List" to DSGlyph.list,
        "MoreVert" to DSGlyph.moreVertical,
        "Search" to DSGlyph.search,
        "Settings" to DSGlyph.settings,
        "Sidebar" to DSGlyph.sidebar,
        "Terminal" to DSGlyph.terminal,
        "Architecture" to DSGlyph.component,
        "Archive" to DSGlyph.archive,
        "Unarchive" to DSGlyph.unarchive,
        "Cloud" to DSGlyph.cloud,
        "Stop" to DSGlyph.stop,
        "StopCircle" to DSGlyph.stopCircle,
        "SubdirectoryArrowRight" to DSGlyph.cornerDownRight,
        "Undo" to DSGlyph.returnArrow,
        "Redo" to DSGlyph.redoArrow,
        "CallSplit" to DSGlyph.fork,
        "VerticalAlignCenter" to DSGlyph.foldVertical,
        "RadioButtonChecked" to DSGlyph.circleDot,
        "RadioButtonUnchecked" to DSGlyph.circleOutline,
        "Widgets" to DSGlyph.grid,
        "Slash" to DSGlyph.slash,
        "Mic" to DSGlyph.mic,
        "Plug" to DSGlyph.plug,
        "Code" to DSGlyph.code,
        "Lock" to DSGlyph.lock,
        "EyeOff" to DSGlyph.eyeOff,
        "GitBranch" to DSGlyph.branch,
        "ChevronLeft" to DSGlyph.chevronLeft,
        "Play" to DSGlyph.play,
        "Pause" to DSGlyph.pause,
        "SkipNext" to DSGlyph.nextTrack,
        "Restart" to DSGlyph.restart,
        "Minimize" to DSGlyph.collapse,
        "DragHandle" to DSGlyph.grip,
        "Star" to DSGlyph.star,
        "RateReview" to DSGlyph.review,
        "AtSign" to DSGlyph.at,
        "Sparkles" to DSGlyph.sparkles,
        "Image" to DSGlyph.image,
        "Keyboard" to DSGlyph.keyboard,
        "Paperclip" to DSGlyph.paperclip,
        "QrCode" to DSGlyph.qrCode,
        "Clock" to DSGlyph.clock,
        "Target" to DSGlyph.target,
        "GitFork" to DSGlyph.fork,
        "Wrench" to DSGlyph.wrench,
        "Language" to DSGlyph.translate,
        "Smartphone" to DSGlyph.mobile,
        "MessageSquare" to DSGlyph.message,
        "Share" to DSGlyph.share,
        "Download" to DSGlyph.download,
        "Bell" to DSGlyph.bell,
    )
