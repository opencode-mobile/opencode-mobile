import DesignSystemKit
import SwiftUI

/// The library's glyph for each icon of the app. Both draw the same Lucide icon.
extension OpenCodeIcon {
    nonisolated var libraryGlyph: DSGlyph {
        switch self {
        case .add: .plus
        case .arrowBack: .arrowLeft
        case .arrowForward: .arrowRight
        case .arrowUpward: .arrowUp
        case .arrowWarmUp: .arrowUpRight
        case .link: .link
        case .pullRequest: .pullRequest
        case .issue: .circleDot
        case .repository: .own(Self.repositoryGlyph)
        case .tag: .tag
        case .commit: .own(Self.commitGlyph)
        case .server: .own(Self.serverGlyph)
        case .arrowDownward: .arrowDown
        case .check: .check
        case .chevronRight: .chevronRight
        case .keyboardArrowDown: .chevronDown
        case .close: .close
        case .contentCopy: .copy
        case .contentPaste: .paste
        case .textSelect: .textSelect
        case .collapseContent: .collapse
        case .delete: .trash
        case .description: .own(Self.descriptionGlyph)
        case .edit: .edit
        case .expandContent: .expand
        case .agent: .brain
        case .folder: .folder
        case .createNewFolder: .folderPlus
        case .folderCheck: .folderCheck
        case .list: .list
        case .moreVert: .moreVertical
        case .search: .search
        case .settings: .settings
        case .sidebar: .sidebar
        case .terminal: .terminal
        case .architecture: .component
        case .archive: .archive
        case .unarchive: .unarchive
        case .cloud: .cloud
        case .stop: .stop
        case .stopCircle: .stopCircle
        case .subdirectoryArrowRight: .cornerDownRight
        case .undo: .returnArrow
        case .redo: .redoArrow
        case .callSplit: .fork
        case .verticalAlignCenter: .foldVertical
        case .radioButtonChecked: .circleDot
        case .radioButtonUnchecked: .circleOutline
        case .widgets: .grid
        case .slash: .slash
        case .mic: .mic
        case .plug: .plug
        case .code: .code
        case .lock: .lock
        case .eyeOff: .eyeOff
        case .gitBranch: .branch
        case .chevronLeft: .chevronLeft
        case .play: .play
        case .pause: .pause
        case .skipNext: .nextTrack
        case .restart: .restart
        case .minimize: .collapse
        case .dragHandle: .grip
        case .star: .star
        case .heart: .heart
        case .rateReview: .review
        case .atSign: .at
        case .sparkles: .sparkles
        case .image: .image
        case .keyboard: .keyboard
        case .paperclip: .paperclip
        case .qrCode: .qrCode
        case .clock: .clock
        case .target: .target
        case .gitFork: .fork
        case .wrench: .wrench
        case .language: .translate
        case .smartphone: .mobile
        case .messageSquare: .message
        case .share: .share
        case .download: .download
        case .bell: .bell
        }
    }

    // The library does not turn it from right to left; the app does.
    private nonisolated static let descriptionGlyph = "app.description"
    // The library has no such picture.
    private nonisolated static let commitGlyph = "app.commit"
    private nonisolated static let repositoryGlyph = "app.repository"
    private nonisolated static let serverGlyph = "app.server"

    /// Once, before anything is drawn.
    nonisolated static func registerLibraryGlyphs() {
        do {
            try DSGlyph.register(descriptionGlyph, like: .file, mirrors: true)
            try DSGlyph.register(commitGlyph, paths: ["M 9 12 a 3 3 0 1 0 6 0 a 3 3 0 1 0 -6 0", "M 3 12 L 9 12", "M 15 12 L 21 12"])
            try DSGlyph.register(repositoryGlyph, paths: [
                "M10 2v7.751a.25.25 0 0 0 .407.195l2.28-1.834a.5.5 0 0 1 .627 0l2.28 1.834A.25.25 0 0 0 16 9.751V2",
                "M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H19a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1H6.5a1 1 0 0 1 0-5H20",
            ])
            try DSGlyph.register(serverGlyph, paths: [
                "M 4 2 h 16 a 2 2 0 0 1 2 2 v 4 a 2 2 0 0 1 -2 2 h -16 a 2 2 0 0 1 -2 -2 v -4 a 2 2 0 0 1 2 -2 z",
                "M 4 14 h 16 a 2 2 0 0 1 2 2 v 4 a 2 2 0 0 1 -2 2 h -16 a 2 2 0 0 1 -2 -2 v -4 a 2 2 0 0 1 2 -2 z",
                "M 6 6 L 6.01 6", "M 6 18 L 6.01 18",
            ])
        } catch {
            assertionFailure("Design system: \(error)")
        }
    }
}

extension DSGlyphHook {
    /// The library's glyphs in the app's own pictures.
    static let openCode = DSGlyphHook(id: "opencode") { glyph, side in
        icons[glyph].map { AnyView(OpenCodeIconImage(icon: $0, size: side)) }
    } inText: { glyph, side in
        icons[glyph].flatMap { OpenCodeInlineIcon.image($0, pointSize: side) }
    }

    private static let icons = Dictionary(OpenCodeIcon.allCases.map { ($0.libraryGlyph, $0) }) { first, _ in first }
}
