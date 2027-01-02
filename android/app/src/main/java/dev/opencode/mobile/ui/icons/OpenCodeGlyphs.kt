package dev.opencode.mobile.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import dev.opencode.designsystem.draw.DSGlyphHook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.mobile.BuildConfig
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KProperty0

// It turns the other way from right to left in the app than in the library, which other apps draw with.
private val DescriptionGlyph = DSGlyph.own("app.description")

// The library has no such picture.
private val CommitGlyph = DSGlyph.own("app.commit")
private val RepositoryGlyph = DSGlyph.own("app.repository")
private val ServerGlyph = DSGlyph.own("app.server")

/** Adds the app's own glyphs to the library's, once before anything draws. */
internal fun registerOpenCodeGlyphs() {
    DSGlyph.register(DescriptionGlyph.name, like = DSGlyph.file, mirror = true)
    DSGlyph.register(CommitGlyph.name, listOf("M 9 12 a 3 3 0 1 0 6 0 a 3 3 0 1 0 -6 0", "M 3 12 L 9 12", "M 15 12 L 21 12"))
    DSGlyph.register(
        RepositoryGlyph.name,
        listOf(
            "M10 2v7.751a.25.25 0 0 0 .407.195l2.28-1.834a.5.5 0 0 1 .627 0l2.28 1.834A.25.25 0 0 0 16 9.751V2",
            "M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H19a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1H6.5a1 1 0 0 1 0-5H20",
        ),
    )
    DSGlyph.register(
        ServerGlyph.name,
        listOf(
            "M 4 2 h 16 a 2 2 0 0 1 2 2 v 4 a 2 2 0 0 1 -2 2 h -16 a 2 2 0 0 1 -2 -2 v -4 a 2 2 0 0 1 2 -2 z",
            "M 4 14 h 16 a 2 2 0 0 1 2 2 v 4 a 2 2 0 0 1 -2 2 h -16 a 2 2 0 0 1 -2 -2 v -4 a 2 2 0 0 1 2 -2 z",
            "M 6 6 L 6.01 6",
            "M 6 18 L 6.01 18",
        ),
    )
}

/**
 * The library's glyph for an icon of [OpenCodeIcons]: the same drawing, which `OpenCodeGlyphsTest` compares path by path. Null for any
 * other picture, such as a coloured file type, which a component takes as content of its own.
 */
internal val ImageVector.libraryGlyph: DSGlyph? get() = glyphs[name]

/** Pictures that are no icon of [OpenCodeIcons] and were asked for as one. */
private val strangers = ConcurrentHashMap<DSGlyph, ImageVector>()

/**
 * [libraryGlyph] for a component that has to have one. Any other picture stops a debug build, where the developer sees it. In a release
 * it is drawn as it is, through [OpenCodeGlyphHook], and logged once.
 */
internal val ImageVector.requiredGlyph: DSGlyph
    get() {
        libraryGlyph?.let { return it }
        check(!BuildConfig.DEBUG) { "$name is no icon of OpenCodeIcons" }
        return strangeGlyph()
    }

internal fun ImageVector.strangeGlyph(): DSGlyph {
    val glyph = DSGlyph.own("app.other.$name")
    if (strangers.putIfAbsent(glyph, this) == null) {
        // Only for the side it is drawn from: the hook has the picture.
        DSGlyph.register(glyph.name, like = DSGlyph.circleOutline, mirror = autoMirror)
        DiagnosticLog.warning(DiagnosticLogArea.Ui, "glyph missing icon=$name")
    }
    return glyph
}

/** Every icon of the app and the glyph it is. Three pairs of icons are one glyph. */
private val pairs: List<Pair<KProperty0<ImageVector>, DSGlyph>> =
    listOf(
        OpenCodeIcons::Add to DSGlyph.plus,
        OpenCodeIcons::ArrowBack to DSGlyph.arrowLeft,
        OpenCodeIcons::ArrowForward to DSGlyph.arrowRight,
        OpenCodeIcons::ArrowUpward to DSGlyph.arrowUp,
        OpenCodeIcons::ArrowWarmUp to DSGlyph.arrowUpRight,
        OpenCodeIcons::Link to DSGlyph.link,
        OpenCodeIcons::ArrowDownward to DSGlyph.arrowDown,
        OpenCodeIcons::Check to DSGlyph.check,
        OpenCodeIcons::ChevronRight to DSGlyph.chevronRight,
        OpenCodeIcons::KeyboardArrowDown to DSGlyph.chevronDown,
        OpenCodeIcons::Close to DSGlyph.close,
        OpenCodeIcons::ContentCopy to DSGlyph.copy,
        OpenCodeIcons::ContentPaste to DSGlyph.paste,
        OpenCodeIcons::TextSelect to DSGlyph.textSelect,
        OpenCodeIcons::CollapseContent to DSGlyph.collapse,
        OpenCodeIcons::Delete to DSGlyph.trash,
        OpenCodeIcons::Description to DescriptionGlyph,
        OpenCodeIcons::Edit to DSGlyph.edit,
        OpenCodeIcons::ExpandContent to DSGlyph.expand,
        OpenCodeIcons::Agent to DSGlyph.brain,
        OpenCodeIcons::Folder to DSGlyph.folder,
        OpenCodeIcons::CreateNewFolder to DSGlyph.folderPlus,
        OpenCodeIcons::FolderCheck to DSGlyph.folderCheck,
        OpenCodeIcons::List to DSGlyph.list,
        OpenCodeIcons::MoreVert to DSGlyph.moreVertical,
        OpenCodeIcons::Search to DSGlyph.search,
        OpenCodeIcons::Settings to DSGlyph.settings,
        OpenCodeIcons::Sidebar to DSGlyph.sidebar,
        OpenCodeIcons::Terminal to DSGlyph.terminal,
        OpenCodeIcons::Architecture to DSGlyph.component,
        OpenCodeIcons::Archive to DSGlyph.archive,
        OpenCodeIcons::Unarchive to DSGlyph.unarchive,
        OpenCodeIcons::Cloud to DSGlyph.cloud,
        OpenCodeIcons::Stop to DSGlyph.stop,
        OpenCodeIcons::StopCircle to DSGlyph.stopCircle,
        OpenCodeIcons::SubdirectoryArrowRight to DSGlyph.cornerDownRight,
        OpenCodeIcons::Undo to DSGlyph.returnArrow,
        OpenCodeIcons::Redo to DSGlyph.redoArrow,
        OpenCodeIcons::CallSplit to DSGlyph.fork,
        OpenCodeIcons::VerticalAlignCenter to DSGlyph.foldVertical,
        // Before the radio button, which is the one of the two that the library draws.
        OpenCodeIcons::Issue to DSGlyph.circleDot,
        OpenCodeIcons::RadioButtonChecked to DSGlyph.circleDot,
        OpenCodeIcons::RadioButtonUnchecked to DSGlyph.circleOutline,
        OpenCodeIcons::Widgets to DSGlyph.grid,
        OpenCodeIcons::Slash to DSGlyph.slash,
        OpenCodeIcons::Mic to DSGlyph.mic,
        OpenCodeIcons::Plug to DSGlyph.plug,
        OpenCodeIcons::Code to DSGlyph.code,
        OpenCodeIcons::Lock to DSGlyph.lock,
        OpenCodeIcons::EyeOff to DSGlyph.eyeOff,
        OpenCodeIcons::GitBranch to DSGlyph.branch,
        OpenCodeIcons::ChevronLeft to DSGlyph.chevronLeft,
        OpenCodeIcons::Play to DSGlyph.play,
        OpenCodeIcons::Pause to DSGlyph.pause,
        OpenCodeIcons::SkipNext to DSGlyph.nextTrack,
        OpenCodeIcons::Restart to DSGlyph.restart,
        OpenCodeIcons::Minimize to DSGlyph.collapse,
        OpenCodeIcons::DragHandle to DSGlyph.grip,
        OpenCodeIcons::Star to DSGlyph.star,
        OpenCodeIcons::RateReview to DSGlyph.review,
        OpenCodeIcons::AtSign to DSGlyph.at,
        OpenCodeIcons::Sparkles to DSGlyph.sparkles,
        OpenCodeIcons::Image to DSGlyph.image,
        OpenCodeIcons::Keyboard to DSGlyph.keyboard,
        OpenCodeIcons::Paperclip to DSGlyph.paperclip,
        OpenCodeIcons::QrCode to DSGlyph.qrCode,
        OpenCodeIcons::Clock to DSGlyph.clock,
        OpenCodeIcons::Target to DSGlyph.target,
        OpenCodeIcons::GitFork to DSGlyph.fork,
        OpenCodeIcons::Wrench to DSGlyph.wrench,
        OpenCodeIcons::Language to DSGlyph.translate,
        OpenCodeIcons::Smartphone to DSGlyph.mobile,
        OpenCodeIcons::MessageSquare to DSGlyph.message,
        OpenCodeIcons::Share to DSGlyph.share,
        OpenCodeIcons::Download to DSGlyph.download,
        OpenCodeIcons::Bell to DSGlyph.bell,
        OpenCodeIcons::Heart to DSGlyph.heart,
        OpenCodeIcons::Tag to DSGlyph.tag,
        OpenCodeIcons::PullRequest to DSGlyph.pullRequest,
        OpenCodeIcons::Commit to CommitGlyph,
        OpenCodeIcons::Repository to RepositoryGlyph,
        OpenCodeIcons::Server to ServerGlyph,
    )

private val glyphs: Map<String, DSGlyph> = pairs.associate { (icon, glyph) -> icon.name to glyph }

private val icons: Map<DSGlyph, KProperty0<ImageVector>> = pairs.associate { (icon, glyph) -> glyph to icon }

/** The library's components draw the app's own pictures of the glyphs, so that an icon is the same to the pixel wherever it stands. */
internal val OpenCodeGlyphHook = DSGlyphHook { glyph, _ -> (icons[glyph]?.get() ?: strangers[glyph])?.let { rememberVectorPainter(it) } }
