import Foundation

/// A glyph: one of the library's, a constant for each id in `icons.json`, or one of the app's own. A test fails when the constants
/// and the file differ.
///
/// An app registers a glyph once, before it draws, and names it with `own` wherever a component takes a glyph:
///
///     try DSGlyph.register("app.scooter", paths: ["M4 18h16"], isSolid: true)
///     DSIcon(.own("app.scooter"))
public struct DSGlyph: Hashable, Sendable {
    /// The id in `icons.json`, or the app's name with `app.` in front.
    public let rawValue: String

    /// Nil for a name that nobody has a drawing for.
    public init?(rawValue: String) {
        self.rawValue = rawValue
        if !Self.allCases.contains(self), Self.ownDrawings.drawing(rawValue) == nil { return nil }
    }

    private init(id: String) { rawValue = id }

    private static func library(_ id: String = #function) -> DSGlyph { DSGlyph(id: id) }

    // MARK: The app's own

    static let ownPrefix = "app."
    private static let ownDrawings = DSOwnDrawings()

    /// A glyph the app has registered, such as `own("app.scooter")`. Without a registration a debug build stops, and a release
    /// leaves the place of the glyph empty.
    public static func own(_ name: String) -> DSGlyph { DSGlyph(id: name) }

    /// Adds a glyph of the app's own, or replaces the one with that name. It is drawn as the library's are: the size of its place,
    /// lines as thick as the style's, in the colour the component picks.
    /// - Parameters:
    ///   - name: It starts with `app.`.
    ///   - paths: SVG path data on a grid of 24 units.
    ///   - mirrors: Whether it points the other way from right to left.
    ///   - isSolid: Whether it still reads when it is filled, which `glyphFill: .solid` asks for.
    ///   - filled: The places in `paths` that a solid one fills. All of them without it.
    ///   - isShape: A drawing made of filled areas, which has no lines and is always filled.
    public static func register(
        _ name: String, paths: [String], mirrors: Bool = false, isSolid: Bool = false, filled: [Int]? = nil, isShape: Bool = false
    ) throws {
        guard name.hasPrefix(ownPrefix), name.count > ownPrefix.count else { throw DSGlyphError.nameWithoutPrefix(name) }
        try ownDrawings.set(
            DSGlyphDrawing(paths: paths, filled: isShape || isSolid ? filled ?? Array(paths.indices) : nil, mirrors: mirrors, isShape: isShape),
            for: name
        )
    }

    /// Adds one of the library's glyphs under a name of the app's own, for an app whose glyph turns from right to left where the
    /// library's does not, or the other way round.
    public static func register(_ name: String, like glyph: DSGlyph, mirrors: Bool) throws {
        guard name.hasPrefix(ownPrefix), name.count > ownPrefix.count else { throw DSGlyphError.nameWithoutPrefix(name) }
        guard let drawing = DSLibrary.shared.drawing(of: glyph) else { throw DSGlyphError.unknown(glyph.rawValue) }
        ownDrawings.set(drawing.mirroring(mirrors), for: name)
    }

    var ownDrawing: DSGlyphDrawing? { Self.ownDrawings.drawing(rawValue) }
}

public enum DSGlyphError: Error, Equatable {
    /// The name of an app's own glyph starts with `app.`, so that it never is one of the library's.
    case nameWithoutPrefix(String)
    /// Nobody has a drawing for that glyph.
    case unknown(String)
}

/// Registered from anywhere, and read while drawing.
private final class DSOwnDrawings: @unchecked Sendable {
    private let lock = NSLock()
    private var drawings: [String: DSGlyphDrawing] = [:]

    func set(_ drawing: DSGlyphDrawing, for name: String) { lock.withLock { drawings[name] = drawing } }
    func drawing(_ name: String) -> DSGlyphDrawing? { lock.withLock { drawings[name] } }
}

extension DSGlyph: CaseIterable {
    /// The library's.
    public static let allCases: [DSGlyph] = [
        .chevronRight, .chevronLeft, .chevronDown, .chevronUp, .arrowLeft, .arrowRight, .check, .close, .plus, .minus, .search,
        .settings, .user, .home, .star, .heart, .bell, .trash, .edit, .more, .moreVertical, .info, .warning, .error, .success,
        .failed, .menu, .calendar, .clock, .copy, .eye, .eyeOff, .lock, .mail, .image, .download, .share, .sliders, .filter,
        .grip, .externalLink, .folder, .file, .bookmark, .send, .refresh, .grid, .list, .sun, .moon, .palette, .card, .pin,
        .phone, .camera, .mic, .play, .pause, .bolt, .shield, .chart, .inbox, .logOut, .globe, .target, .paperclip, .stop,
        .library, .devices, .plusCircle, .verified, .music, .pullRequest, .pullRequestDraft, .compose, .focus, .chevronsUpDown,
        .note, .priority, .circle, .circleDashed, .gift, .users, .transfer, .bank, .zoomIn, .zoomOut, .map, .sidebar, .arrowUp,
        .arrowDown, .blockUp, .blockDown, .triangleUp, .triangleDown, .comment, .reply, .shareArrow, .returnArrow, .thumbsUp,
        .thumbsDown, .award, .sparkles, .translate, .help, .history, .mailOpen, .shuffle, .loop, .previousTrack, .nextTrack,
        .queue, .downloadCircle, .bag, .tag, .ticket, .receipt, .percent, .parcel, .ruler, .shirt, .banknote, .coins, .lockOpen,
        .calendarClock, .plane, .bus, .bike, .glass, .mobile, .cursor, .swap, .seal,
        .arrowUpRight, .cornerDownRight, .redoArrow, .restart, .expand, .collapse, .foldVertical, .link, .at, .code,
        .slash, .terminal, .keyboard, .textSelect, .paste, .folderPlus, .folderCheck, .archive, .unarchive, .branch, .fork,
        .message, .review, .brain, .component, .cloud, .plug, .wrench, .qrCode, .stopCircle, .circleDot, .circleOutline,
    ]
}

public extension DSGlyph {
    static var chevronRight: Self { library() }
    static var chevronLeft: Self { library() }
    static var chevronDown: Self { library() }
    static var chevronUp: Self { library() }
    static var arrowLeft: Self { library() }
    static var arrowRight: Self { library() }
    static var check: Self { library() }
    static var close: Self { library() }
    static var plus: Self { library() }
    static var minus: Self { library() }
    static var search: Self { library() }
    static var settings: Self { library() }
    static var user: Self { library() }
    static var home: Self { library() }
    static var star: Self { library() }
    static var heart: Self { library() }
    static var bell: Self { library() }
    static var trash: Self { library() }
    static var edit: Self { library() }
    static var more: Self { library() }
    static var moreVertical: Self { library() }
    static var info: Self { library() }
    static var warning: Self { library() }
    static var error: Self { library() }
    static var success: Self { library() }
    static var failed: Self { library() }
    static var menu: Self { library() }
    static var calendar: Self { library() }
    static var clock: Self { library() }
    static var copy: Self { library() }
    static var eye: Self { library() }
    static var eyeOff: Self { library() }
    static var lock: Self { library() }
    static var mail: Self { library() }
    static var image: Self { library() }
    static var download: Self { library() }
    static var share: Self { library() }
    static var sliders: Self { library() }
    static var filter: Self { library() }
    static var grip: Self { library() }
    static var externalLink: Self { library() }
    static var folder: Self { library() }
    static var file: Self { library() }
    static var bookmark: Self { library() }
    static var send: Self { library() }
    static var refresh: Self { library() }
    static var grid: Self { library() }
    static var list: Self { library() }
    static var sun: Self { library() }
    static var moon: Self { library() }
    static var palette: Self { library() }
    static var card: Self { library() }
    static var pin: Self { library() }
    static var phone: Self { library() }
    static var camera: Self { library() }
    static var mic: Self { library() }
    static var play: Self { library() }
    static var pause: Self { library() }
    static var bolt: Self { library() }
    static var shield: Self { library() }
    static var chart: Self { library() }
    static var inbox: Self { library() }
    static var logOut: Self { library() }
    static var globe: Self { library() }
    static var target: Self { library() }
    static var paperclip: Self { library() }
    static var stop: Self { library() }
    static var library: Self { library() }
    static var devices: Self { library() }
    static var plusCircle: Self { library() }
    static var verified: Self { library() }
    static var music: Self { library() }
    static var pullRequest: Self { library() }
    static var pullRequestDraft: Self { library() }
    static var compose: Self { library() }
    static var focus: Self { library() }
    static var chevronsUpDown: Self { library() }
    static var note: Self { library() }
    static var priority: Self { library() }
    static var circle: Self { library() }
    static var circleDashed: Self { library() }
    static var gift: Self { library() }
    static var users: Self { library() }
    static var transfer: Self { library() }
    static var bank: Self { library() }
    static var zoomIn: Self { library() }
    static var zoomOut: Self { library() }
    static var map: Self { library() }
    static var sidebar: Self { library() }
    static var arrowUp: Self { library() }
    static var arrowDown: Self { library() }
    static var blockUp: Self { library() }
    static var blockDown: Self { library() }
    static var triangleUp: Self { library() }
    static var triangleDown: Self { library() }
    static var comment: Self { library() }
    static var reply: Self { library() }
    static var shareArrow: Self { library() }
    static var returnArrow: Self { library() }
    static var thumbsUp: Self { library() }
    static var thumbsDown: Self { library() }
    static var award: Self { library() }
    static var sparkles: Self { library() }
    static var translate: Self { library() }
    static var help: Self { library() }
    static var history: Self { library() }
    static var mailOpen: Self { library() }
    static var shuffle: Self { library() }
    static var loop: Self { library() }
    static var previousTrack: Self { library() }
    static var nextTrack: Self { library() }
    static var queue: Self { library() }
    static var downloadCircle: Self { library() }
    static var bag: Self { library() }
    static var tag: Self { library() }
    static var ticket: Self { library() }
    static var receipt: Self { library() }
    static var percent: Self { library() }
    static var parcel: Self { library() }
    static var ruler: Self { library() }
    static var shirt: Self { library() }
    static var banknote: Self { library() }
    static var coins: Self { library() }
    static var lockOpen: Self { library() }
    static var calendarClock: Self { library() }
    static var plane: Self { library() }
    static var bus: Self { library() }
    static var bike: Self { library() }
    static var glass: Self { library() }
    static var mobile: Self { library() }
    static var cursor: Self { library() }
    static var swap: Self { library() }
    static var seal: Self { library() }
    static var arrowUpRight: Self { library() }
    static var cornerDownRight: Self { library() }
    static var redoArrow: Self { library() }
    static var restart: Self { library() }
    static var expand: Self { library() }
    static var collapse: Self { library() }
    static var foldVertical: Self { library() }
    static var link: Self { library() }
    static var at: Self { library() }
    static var code: Self { library() }
    static var slash: Self { library() }
    static var terminal: Self { library() }
    static var keyboard: Self { library() }
    static var textSelect: Self { library() }
    static var paste: Self { library() }
    static var folderPlus: Self { library() }
    static var folderCheck: Self { library() }
    static var archive: Self { library() }
    static var unarchive: Self { library() }
    static var branch: Self { library() }
    static var fork: Self { library() }
    static var message: Self { library() }
    static var review: Self { library() }
    static var brain: Self { library() }
    static var component: Self { library() }
    static var cloud: Self { library() }
    static var plug: Self { library() }
    static var wrench: Self { library() }
    static var qrCode: Self { library() }
    static var stopCircle: Self { library() }
    static var circleDot: Self { library() }
    static var circleOutline: Self { library() }
}
