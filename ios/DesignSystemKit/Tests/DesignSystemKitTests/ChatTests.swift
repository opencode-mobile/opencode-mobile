import SwiftUI
import Testing
@testable import DesignSystemKit

/// The bubbles and replies of a Chat Message, and how a Chat Thread groups them and keeps its place.
@MainActor
struct ChatTests {
    /// Its sunken surface lets nothing through, so a bubble in red is red on the page.
    private let theme = DSTheme(style: DSLibrary.shared.style("hex") ?? DSLibrary.shared.defaultStyle)
        .overriding("chatMessage", ["padX": "lg", "padY": "md", "radius": "lg", "sentFill": "sunken", "receivedFill": "surface", "stroke": "none", "tail": "none"])
    private static let words = DSMarkdownWords(list: { "List, \($0) items" }, quote: "Quote", table: "Table", copy: "Copy", copied: "Copied")
    private static let long = "The ferry leaves a little later on Sundays, so there is time for one more coffee at the harbour before we go on board together."

    private func document(_ blocks: DSMarkdownBlock...) -> DSRenderedMarkdown {
        DSRenderedMarkdown(DSMarkdownDocument(blocks), imageLabel: "Image", words: Self.words) { _ in }
    }

    /// Where the bubble of a message is, found by a content slot as wide as the bubble's inside.
    private func bubble(_ kind: DSChatMessageKind, width: CGFloat, avatar: DSAvatar? = nil, rightToLeft: Bool = false, textSize: DynamicTypeSize = .large) throws -> CGRect {
        let message = DSChatMessage(kind, avatar: avatar) { Color.red.frame(height: 40) }
        return try red(picture(message.environment(\.layoutDirection, rightToLeft ? .rightToLeft : .leftToRight).dynamicTypeSize(textSize), width: width, theme: theme))
    }

    // MARK: What is being done

    @Test func theWorkingLineIsMuted() throws {
        let reds = theme.with(colors: theme.colors.replacing([.textMuted: .red]), wash: nil)
        let words = try red(picture(DSChatMessage(.reply, state: .working, status: "Reading the ferry times"), width: 300, theme: reds))
        // After the Spinner, which keeps the colour of text.
        #expect(!words.isNull && words.minX >= theme.size.iconSm && words.width > 60, "\(words)")
    }

    /// `padX` in from the bubble's edge, at the side of the message.
    @Test func theTimeStandsOnTheEdgeOfTheWords() throws {
        let theme = theme.overriding("chatMessage", ["sentFill": "accent", "receivedFill": "sunken"]), pad = theme.space.lg
        let reds = theme.with(colors: theme.colors.replacing([.textMuted: .red]), wash: nil)
        func time(_ kind: DSChatMessageKind, rightToLeft: Bool = false) throws -> CGRect {
            let message = DSChatMessage(kind, text: "On my way", time: "HH")
            return try red(picture(message.environment(\.layoutDirection, rightToLeft ? .rightToLeft : .leftToRight), width: 400, theme: reds))
        }
        // A letter has a little room of its own at its sides.
        #expect(try abs(time(.received).minX - pad) <= 2)
        #expect(try abs(time(.sent).maxX - (400 - pad)) <= 2)
        #expect(try time(.reply).minX <= 2)
        #expect(try abs(time(.received, rightToLeft: true).maxX - (400 - pad)) <= 2)
    }

    // MARK: The direction of the words

    @Test func theFirstLetterGivesTheDirection() {
        #expect(LayoutDirection(firstLetterOf: "On my way") == .leftToRight && LayoutDirection(firstLetterOf: "10 דקות, ok") == .rightToLeft)
        for word in ["שלום", "أهلا", "ܫܠܡܐ", "ދިވެހި", "ߒߞߏ", "\u{FEDF}"] { #expect(LayoutDirection(firstLetterOf: word) == .rightToLeft, "\(word)") }
        #expect(LayoutDirection(firstLetterOf: "123 456?") == nil && LayoutDirection(firstLetterOf: "👍") == nil)
        #expect(LayoutDirection.leftToRight.leading("One\nTwo") == "One\nTwo")
        #expect(LayoutDirection.rightToLeft.leading("אב\nHH.\n") == "אב\n\u{200F}HH.\n")
        func own(_ blocks: DSMarkdownBlock...) -> LayoutDirection? { DSMarkdownDocument(blocks).ownDirection }
        #expect(own(.codeBlock("ls"), .paragraph([.code("ls"), .text(" אב")])) == .rightToLeft && own(.paragraph([.text("12")])) == nil)
        #expect(DSMarkdownDocument([.paragraph([.text("One")])], direction: .rtl).ownDirection == .rightToLeft)
    }

    /// The bubble, its width, the sender and the time stand as they do for any message of the app. Only the words change sides.
    @Test(arguments: [false, true]) func theWordsFollowTheirOwnLanguage(isDocument: Bool) throws {
        func places(_ words: String, _ interface: LayoutDirection, _ kind: DSChatMessageKind = .sent) throws -> (words: CGRect, bubble: CGRect, muted: CGRect) {
            func draw(_ colors: [DSColorRole: Color]) throws -> CGRect {
                let theme = theme.overriding("chatMessage", ["sentFill": "sunken"])
                let message = DSChatMessage(
                    kind, text: isDocument ? nil : words, document: isDocument ? document(.paragraph([.text(words)])) : nil,
                    sender: "A sender with a rather long name", time: "9:41"
                )
                // A reply has the colour of the page.
                let drawn = message.foregroundStyle(colors[.text] ?? .black).environment(\.layoutDirection, interface)
                return try red(picture(drawn, width: 400, theme: theme.with(colors: theme.colors.replacing(colors), wash: nil)))
            }
            return try (draw([.text: .red]), draw([.surfaceSunken: .red]), draw([.textMuted: .red]))
        }
        for interface in [LayoutDirection.leftToRight, .rightToLeft] {
            let latin = try places("HHH", interface), hebrew = try places("ההה", interface), number = try places("123", interface)
            #expect(latin.bubble == hebrew.bubble && latin.muted == hebrew.muted && latin.bubble == number.bubble, "\(latin) \(hebrew)")
            #expect(try abs(latin.words.minX - latin.bubble.minX - theme.space.lg) <= 2, "\(latin)")
            #expect(try abs(hebrew.bubble.maxX - hebrew.words.maxX - theme.space.lg) <= 2, "\(hebrew)")
            // Without a letter it is the side of the app.
            #expect((number.words.midX < number.bubble.midX) == (interface == .leftToRight), "\(number)")
            // A reply has the whole width.
            let reply = try places("HHH", interface, .reply)
            #expect(reply.words.minX <= 2, "\(reply)")
            #expect(try places("ההה", interface, .reply).words.maxX >= 398)
        }
    }

    /// Its full stop is at the left, as that of every line of a message in Hebrew.
    @Test func aSecondLineInAnotherLanguageReadsLikeTheFirst() throws {
        func stopIsAtTheLeft(_ message: DSChatMessage) throws -> Bool {
            let image = try picture(message.foregroundStyle(.red), width: 400, theme: theme), half = image.height / 2
            let line = try #require(image.cropping(to: CGRect(x: 0, y: half, width: image.width, height: image.height - half))), ink = try red(line)
            return try red(#require(line.cropping(to: CGRect(x: ink.minX, y: 0, width: 3, height: CGFloat(line.height))))).height < 6
        }
        #expect(try stopIsAtTheLeft(DSChatMessage(.reply, text: "אב\nHHH.")))
        #expect(try !stopIsAtTheLeft(DSChatMessage(.reply, text: "HH\nHHH.")))
        #expect(try stopIsAtTheLeft(DSChatMessage(.reply, document: document(.paragraph([.text("אב")]), .paragraph([.text("HHH.")])))))
        #expect(try stopIsAtTheLeft(DSChatMessage(.reply, document: document(.paragraph([.text("אב"), .hardBreak, .text("HHH.")])))))
    }

    // MARK: Room

    @Test func aBubbleTakesFourFifthsAtItsSide() throws {
        let pad = theme.space.lg
        #expect(try bubble(.sent, width: 400) == CGRect(x: 80 + pad, y: theme.space.md, width: 320 - 2 * pad, height: 40))
        #expect(try bubble(.received, width: 400) == CGRect(x: pad, y: theme.space.md, width: 320 - 2 * pad, height: 40))
        #expect(try bubble(.reply, width: 400) == CGRect(x: 0, y: 0, width: 400, height: 40))
        // More with large text, and in units it ends at twelve touches.
        #expect(try bubble(.sent, width: 400, textSize: .accessibility3).width == 340 - 2 * pad)
        #expect(try bubble(.sent, width: 1200).width == 12 * theme.size.touch - 2 * pad)
    }

    @Test func theSidesChangeFromRightToLeft() throws {
        #expect(try bubble(.sent, width: 400, rightToLeft: true).minX == theme.space.lg)
        #expect(try bubble(.received, width: 400, rightToLeft: true).maxX == 400 - theme.space.lg)
    }

    @Test func aBubbleIsAsWideAsItsWords() throws {
        let theme = theme.overriding("chatMessage", ["sentFill": "accent"])
        func width(_ message: DSChatMessage) throws -> CGFloat {
            // The bubble alone is not `bg`.
            let image = try picture(message.background(.white), width: 400, theme: theme)
            return try extent(image).width
        }
        let short = try width(DSChatMessage(text: "On my way")), long = try width(DSChatMessage(text: Self.long))
        #expect(short < 160 && long > 240 && long <= 320)
        #expect(try abs(width(DSChatMessage(document: document(.paragraph([.text("On my way")])))) - short) <= 1)
        // Code takes all it may have, and no more.
        #expect(try width(DSChatMessage(document: document(.codeBlock("ls")))) == 320)
        #expect(try width(DSChatMessage(document: document(.codeBlock(String(repeating: "trail export ", count: 30))))) == 320)
    }

    /// The box round what is not white.
    private func extent(_ image: CGImage) throws -> CGRect {
        let context = try #require(CGContext(
            data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width * 4,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        let data = try #require(context.data).assumingMemoryBound(to: UInt8.self)
        var bounds = CGRect.null
        // The last row may be a part of one.
        for y in 0 ..< image.height - 1 {
            for x in 0 ..< image.width where (0 ..< 3).contains(where: { data[(y * image.width + x) * 4 + $0] < 245 }) {
                bounds = bounds.union(CGRect(x: x, y: y, width: 1, height: 1))
            }
        }
        return bounds
    }

    @Test func anAvatarStandsBeforeTheWordsAndTheGroupKeepsItsRoom() throws {
        let side = theme.size.controlSm + theme.space.sm, avatar = DSAvatar("RO")
        #expect(try bubble(.received, width: 400, avatar: avatar).minX == side + theme.space.lg)
        #expect(try bubble(.reply, width: 400, avatar: avatar).minX == side)
        // What the person wrote has none.
        #expect(try bubble(.sent, width: 400, avatar: avatar).maxX == 400 - theme.space.lg)
        var second = DSChatMessage(.received, group: .last) { Color.red.frame(height: 40) }
        second.keepsAvatarRoom = true
        #expect(try red(picture(second, width: 400, theme: theme)).minX == side + theme.space.lg)
    }

    @Test func theAvatarGoesAboveAWordThatDoesNotFitBesideIt() throws {
        func message(_ word: String) -> DSChatMessage { DSChatMessage(.received, text: word, avatar: DSAvatar("RO")) { Color.red.frame(height: 10) } }
        #expect(try red(picture(message("Harbour"), width: 200, theme: theme)).minX > theme.size.controlSm)
        let above = try red(picture(message("Harbourmasterships").dynamicTypeSize(.accessibility5), width: 200, theme: theme))
        #expect(above.minX == theme.space.lg && above.minY > theme.size.controlSm)
    }

    // MARK: Groups

    @Test func theCornersBetweenTwoBubblesAreJoined() {
        func corners(_ group: DSChatMessageGroup, isAtEnd: Bool = true, tail: CGFloat? = nil) -> [CGFloat] {
            let radii = DSChatCorners.radii(group: group, isAtEnd: isAtEnd, radius: 16, joined: 6, tail: tail, most: 20)
            return [radii.topLeading, radii.topTrailing, radii.bottomTrailing, radii.bottomLeading]
        }
        #expect(corners(.single) == [16, 16, 16, 16])
        #expect(corners(.first) == [16, 16, 6, 16])
        #expect(corners(.middle) == [16, 6, 6, 16])
        #expect(corners(.last) == [16, 6, 16, 16])
        #expect(corners(.middle, isAtEnd: false) == [6, 16, 16, 6])
        #expect(corners(.last, tail: 2) == [16, 6, 2, 16] && corners(.first, tail: 2) == corners(.first))
        let pill = DSChatCorners.radii(group: .single, isAtEnd: true, radius: 999, joined: 999, tail: nil, most: 20)
        #expect(pill.topLeading == 20 && pill.bottomTrailing == 20)
    }

    @Test func aThreadFindsItsGroups() {
        let start = Date(timeIntervalSince1970: 0)
        func message(_ id: Int, _ kind: DSChatMessageKind, _ sender: String? = nil, minutes: Double? = nil, group: DSChatMessageGroup? = nil) -> DSChatThreadItem {
            .message(id, at: minutes.map { start.addingTimeInterval($0 * 60) }, DSChatMessage(kind, text: "x", group: group, sender: sender))
        }
        func groups(_ items: [DSChatThreadItem]) -> [DSChatMessageGroup?] { DSChatThread.grouped(items).map { $0.message?.place } }
        #expect(groups([message(1, .sent), message(2, .sent), message(3, .sent)]) == [.first, .middle, .last])
        #expect(groups([message(1, .received, "A"), message(2, .received, "B"), message(3, .received, "B")]) == [.single, .first, .last])
        #expect(groups([message(1, .sent), .date(2, "Today"), message(3, .sent)]) == [.single, nil, .single])
        #expect(groups([message(1, .sent), .content(2) { Text("x") }, message(3, .sent)]) == [.single, nil, .single])
        #expect(groups([message(1, .reply), message(2, .reply)]) == [.single, .single])
        #expect(groups([message(1, .sent, minutes: 0), message(2, .sent, minutes: 5), message(3, .sent, minutes: 11)]) == [.first, .last, .single])
        #expect(groups([message(1, .sent, group: .single), message(2, .sent)]) == [.single, .last])
        #expect(groups([message(1, .sent), message(2, .reply, group: .middle)]) == [.single, .single], "a reply is always by itself")
    }

    @Test(arguments: DSChatMessageKind.allCases) func whatIsAtWorkIsAReplyByItself(kind: DSChatMessageKind) throws {
        func message(_ kind: DSChatMessageKind, _ group: DSChatMessageGroup?) -> DSChatMessage {
            DSChatMessage(kind, text: "Two ways", group: group, state: .working, sender: "Robin", status: "Reading the map")
        }
        #expect(message(kind, .middle).place == .single)
        #expect(try !differ(picture(message(kind, .middle), width: 300, theme: theme), picture(message(.reply, nil), width: 300, theme: theme)))
    }

    @Test func onlyTheEndsOfAGroupSayWhoAndWhen() throws {
        func height(_ group: DSChatMessageGroup, state: DSChatMessageState = .enabled) throws -> Int {
            try picture(DSChatMessage(.received, text: "Hi", group: group, state: state, sender: "Robin", time: "9:41"), width: 300, theme: theme).height
        }
        let single = try height(.single), first = try height(.first), middle = try height(.middle), last = try height(.last)
        #expect(single > first && first > middle && last > middle && single > last)
        // One that failed says so wherever it is.
        #expect(try height(.middle, state: .failed) >= last)
    }

    // MARK: Colours

    @Test(arguments: [("soft", DSColorRole.onAccentSoft), ("accent", .onAccent), ("primary", .onPrimary)])
    func everythingInAColouredBubbleHasItsColour(fill: String, role: DSColorRole) {
        let ink = theme.colors[role], inside = theme.inked(ink)
        for role in [DSColorRole.text, .textMuted, .textSubtle, .accentText, .dangerText] { #expect(inside.colors[role] == ink) }
        #expect(DSInlineLinkLook(inside).isUnderlined && DSInlineLinkLook(inside).color == ink)
        // A ground in it is the page's again.
        #expect(inside.grounds.colors.text == theme.colors.text && inside.grounds.ink == nil)
        #expect(inside.inside(DSBox(inside.grounds.fill(.surface), radius: 0)).ink == nil)
        #expect(inside != theme && inside.offInk == theme)
    }

    @Test(arguments: ["sentFill", "receivedFill", "stroke", "radius", "tail", "joinedRadius", "padX", "padY", "text", "metaText"])
    func everySettingOfAMessageDraws(key: String) throws {
        let values = [
            "sentFill": ["sunken", "accent"], "receivedFill": ["surface", "sunken"], "stroke": ["none", "thick"], "radius": ["none", "lg"], "tail": ["none", "corner"],
            "joinedRadius": ["none", "lg"], "padX": ["sm", "xl"], "padY": ["sm", "xl"],
        ][key] ?? ["caption", "heading"]
        let pictures = try values.map { value in
            try picture(VStack {
                DSChatMessage(text: "Hello there", group: .first)
                DSChatMessage(text: "Hello again", group: .last, time: "9:41")
                DSChatMessage(.received, text: "Hello", time: "9:42")
            }, width: 300, theme: theme.overriding("chatMessage", [key: value]))
        }
        #expect(try differ(pictures[0], pictures[1]))
    }

    @Test func aMessageDrawsItsLook() throws {
        let theme = try DSTheme(style: testStyle(["looks": ["chatMessage": ["strong": ["sentFill": "accent"]]]]))
        func message(_ look: DSChatMessageLook?) throws -> CGImage { try picture(DSChatMessage(text: "Hello", look: look), width: 300, theme: theme) }
        #expect(try differ(message(.strong), message(nil)) && !differ(message(.quiet), message(nil)))
    }

    @Test(arguments: ["gap", "groupGap", "dateText", "dateLine"])
    func everySettingOfAThreadDraws(key: String) throws {
        let values = ["dateText": ["caption", "heading"], "dateLine": ["none", "pill"]][key] ?? ["xs", "xl"]
        let pictures = try values.map { try picture(thread, width: 300, theme: theme.overriding("chatThread", [key: $0])) }
        #expect(try differ(pictures[0], pictures[1]))
    }

    private var thread: DSChatThread {
        DSChatThread([
            .date("day", "Today"), .message(1, DSChatMessage(text: "One")), .message(2, DSChatMessage(text: "Two")), .message(3, DSChatMessage(.reply, text: "Three")),
        ], start: .top, accessibilityLabel: "Messages")
    }

    // MARK: Spoken

    @Test func aMessageIsReadAsOneLine() {
        #expect(DSChatMessage(text: "On my way", sender: "You", time: "9:41", status: "delivered").spoken == "You, On my way, 9:41, delivered")
        #expect(DSChatMessage(text: "On my way", accessibilityLabel: "You, on my way").spoken == "You, on my way")
        #expect(DSChatMessage(.reply, document: document(.heading(level: 2, [.text("Pack")]), .codeBlock("ls"), .bulletList([[.text("Water")]]))).spoken.hasPrefix("Pack"))
    }

    // MARK: Place

    @Test func theThreadStaysAtItsEnd() {
        var place = DSThreadPlace()
        place.moved(to: 460, end: 500, reach: 44, starts: [1: 0, 2: 480])
        #expect(place.isAtEnd && place.offset(460, end: 620, starts: [1: 0, 2: 480, 3: 700]) == 620)
    }

    @Test func nothingMovesUnderSomeoneWhoReads() {
        var place = DSThreadPlace()
        place.moved(to: 200, end: 500, reach: 44, starts: [1: 0, 2: 180, 3: 260])
        #expect(!place.isAtEnd)
        // New words below.
        #expect(place.offset(200, end: 900, starts: [1: 0, 2: 180, 3: 260, 4: 800]) == 200)
        // Older ones above.
        #expect(place.offset(200, end: 1100, starts: [0: 0, 1: 600, 2: 780, 3: 860]) == 800)
        // The line has gone, and the thread is shorter.
        #expect(place.offset(200, end: 90, starts: [1: 0]) == 90)
    }

    @Test func aDateLineDoesNotHoldThePlace() {
        // Earlier messages of its day come in under it, and it stays where it is.
        #expect(!DSChatThreadItem.date("day", "Today").holdsPlace)
        #expect(DSChatThreadItem.message(1, DSChatMessage(text: "Hello")).holdsPlace)
        #expect(DSChatThreadItem.content("more") { Color.clear }.holdsPlace)
    }
}
