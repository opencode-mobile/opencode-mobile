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
        case .externalLink: .own(Self.externalLinkGlyph)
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

    // The library turns the first from right to left and leaves the second; the app does the opposite.
    private nonisolated static let externalLinkGlyph = "app.externalLink"
    private nonisolated static let descriptionGlyph = "app.description"

    /// Once, before anything is drawn.
    nonisolated static func registerLibraryGlyphs() {
        do {
            try DSGlyph.register(externalLinkGlyph, like: .externalLink, mirrors: false)
            try DSGlyph.register(descriptionGlyph, like: .file, mirrors: true)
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
