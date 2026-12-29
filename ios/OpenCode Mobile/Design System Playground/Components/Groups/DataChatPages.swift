import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DataPages {
    // MARK: Chat Message

    static let chatMessage = SpecimenPage.wide(ownStates: ["sending", "failed", "working"], extra: [
        ExtraBlock("a group of three", ExtraItem("sent", isWide: true) { ChatGroup(kind: .sent) }, ExtraItem("received", isWide: true) { ChatGroup(kind: .received) }, ExtraItem("reply", isWide: true) { ChatGroup(kind: .reply) }),
        ExtraBlock("a long reply", ExtraItem(isWide: true) { ChatReply() }),
        ExtraBlock("code in a bubble", ExtraItem(isWide: true) { ChatWords("code") { DSChatMessage(document: $0) } }),
        ExtraBlock("failed, with its action", ExtraItem(isWide: true) { ChatSamples.failed }),
        ExtraBlock("working", ExtraItem("without words", isWide: true) { ChatSamples.working }, ExtraItem("with words", isWide: true) {
            DSChatMessage(.reply, text: "The path along the wall is open again.", state: .working, status: "Checking the ferry times")
        }),
        ExtraBlock("content and attachments", ExtraItem("a picture", isWide: true) {
            DSChatMessage(text: "This was the view from the top", time: "14:20") {} attachments: { DSImage(.sample(.two), ratio: .wide, accessibilityLabel: "Hills in the evening") }
        }, ExtraItem("a card", isWide: true) {
            DSChatMessage(.received, text: "Shall we take this one?", sender: "Robin", avatar: DSAvatar("RO")) { DSCard("Cabin by the lake", body: "Sleeps four, with a stove.") }
        }),
        ExtraBlock("words in another language",
                   ExtraItem("sent", isWide: true) { DSChatMessage(text: "أراك عند المنارة.\nBring a lamp.", time: "9:41", status: "Delivered") },
                   ExtraItem("received", isWide: true) { DSChatMessage(.received, text: "לא היום", sender: "Robin from the harbour", avatar: DSAvatar("RO"), time: "9:42") },
                   ExtraItem("reply", isWide: true) { DSChatMessage(.reply, text: "الطريق مفتوح حتى السادسة.") },
                   ExtraItem("without a letter", isWide: true) { DSChatMessage(text: "12:30?", time: "9:43") }),
        ExtraBlock("quick answers", ExtraItem(isWide: true) {
            DSChatMessage(.reply, text: "Which ferry do you want to take?", actions: [
                DSChatMessageAction("The early one") {}, DSChatMessageAction("The late one") {}, DSChatMessageAction("Stay the night") {},
            ])
        }),
    ], settings: [
        message("sentFill", ["sunken", "surface", "soft", "accent", "primary"]) { ChatWords("default") { DSChatMessage(document: $0) } },
        message("receivedFill", ["surface", "sunken", "raised"]) { ChatSamples.received }, message("stroke", ["none", "hairline", "thin"]) { ChatSamples.received },
        message("radius", ["none", "md", "full"]) { ChatSamples.sent }, message("tail", ["none", "corner"]) { ChatSamples.sent },
        message("joinedRadius", ["none", "sm", "lg"]) { ChatGroup(kind: .sent) }, message("padX", ["md", "xl"]) { ChatSamples.sent },
        message("padY", ["sm", "lg"]) { ChatSamples.sent },
    ]) { props in
        DSChatMessage(
            props.state == "working" ? .reply : props.variant("kind"), text: props.state == "working" ? nil : "The ferry leaves at ten past nine",
            group: props.variant("group"), state: DSChatMessageState(rawValue: props.state) ?? .enabled, sender: props["kind"] == "received" ? "Robin" : nil,
            time: props.state == "working" ? nil : "9:41", status: ["sending": "Sending", "failed": "Not sent", "working": "Looking at the map"][props.state],
            actions: props.state == "failed" ? [DSChatMessageAction("Try again") {}] : []
        )
    }

    private static func message(_ setting: String, _ values: [String], @ViewBuilder draw: @escaping () -> some View) -> ExtraBlock {
        ExtraBlock("chatMessage", setting: setting, values, isWide: true, draw: draw)
    }

    // MARK: Chat Thread

    static let chatThread = SpecimenPage.wide(ownStates: ["loadingEarlier", "newBelow"], extra: [
        ExtraBlock("two days", ExtraItem(isWide: true) { ChatDays() }),
        ExtraBlock("try it", ExtraItem("write, scroll up, ask for earlier ones", isWide: true) { LiveChat() }),
    ], settings: [
        thread("gap", ["md", "xxl"]), thread("groupGap", ["none", "sm"]), thread("dateText", ["caption", "overline"]), thread("dateLine", ["none", "rule", "pill"]),
    ]) { props in
        if props["start"] == "top", props.state == "enabled" {
            DSChatThread(ChatSamples.short, start: .top, accessibilityLabel: "Messages")
        } else {
            ChatBox {
                DSChatThread(
                    props.state == "enabled" ? ChatSamples.short : ChatSamples.long, isLoadingEarlier: props.state == "loadingEarlier", newLabel: "New messages",
                    accessibilityLabel: "Messages", hasNewBelow: props.state == "newBelow"
                )
            }
        }
    }

    private static func thread(_ setting: String, _ values: [String]) -> ExtraBlock {
        ExtraBlock("chatThread", setting: setting, values, isWide: true) { DSChatThread(ChatSamples.short, start: .top, accessibilityLabel: "Messages") }
    }
}

@MainActor private enum ChatSamples {
    static let sent = DSChatMessage(text: "The ferry leaves at ten past nine", time: "9:41")
    static let received = DSChatMessage(.received, text: "I will bring the map", sender: "Robin", time: "9:42")
    static let working = DSChatMessage(.reply, state: .working, status: "Looking at the map")
    static let failed = DSChatMessage(text: "See you at the pier", state: .failed, time: "9:44", status: "Not sent", actions: [DSChatMessageAction("Try again") {}])

    static let short: [DSChatThreadItem] = [
        .date("day", "Today"), .message(1, sent), .message(2, DSChatMessage(text: "Shall we meet there?", time: "9:41", status: "Delivered")), .message(3, received),
    ]

    static let long: [DSChatThreadItem] = [.date("day", "Today")] + (1 ... 12).map { index in
        .message(index, DSChatMessage(index.isMultiple(of: 3) ? .received : .sent, text: "Stop \(index) is by the water"))
    }

    static let replyActions = [
        DSChatMessageAction(.copy, label: "Copy") {}, DSChatMessageAction(.thumbsUp, label: "Good answer") {}, DSChatMessageAction(.thumbsDown, label: "Bad answer") {},
        DSChatMessageAction(.refresh, label: "Answer again") {},
    ]
}

/// Six touches tall, so that a few messages are more than it can show.
private struct ChatBox<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View { SpecimenFrame(height: theme.size.touch * 6) { content.dsScreenInset(theme.space.lg) } }
}

/// Draws a message with one of the sample texts.
private struct ChatWords<Content: View>: View {
    let name: String
    let content: (DSRenderedMarkdown) -> Content

    init(_ name: String, @ViewBuilder content: @escaping (DSRenderedMarkdown) -> Content) {
        self.name = name
        self.content = content
    }

    var body: some View {
        switch MarkdownSamples.named(name) {
        case let .success(document): content(DSRenderedMarkdown(document, imageLabel: "Image", words: .sample) { _ in })
        case let .failure(missing): DSText(missing.reason, tone: .danger)
        }
    }
}

private struct ChatGroup: View {
    let kind: DSChatMessageKind

    var body: some View {
        let sender = kind == .received ? "Robin" : nil, avatar = kind == .received ? DSAvatar("RO") : nil
        DSChatThread([
            .message(1, DSChatMessage(kind, text: "Good morning", sender: sender, avatar: avatar, time: "9:40")),
            .message(2, DSChatMessage(kind, text: "It rained all night, so the lower path is still under water near the old mill", sender: sender, avatar: avatar, time: "9:40")),
            .message(3, DSChatMessage(kind, text: "We could start at the top", sender: sender, avatar: avatar, time: "9:41")),
        ], start: .top, accessibilityLabel: "Three messages")
    }
}

private struct ChatReply: View {
    static let document = DSMarkdownDocument([
        .heading(level: 2, [.text("Two ways to the lighthouse")]),
        .paragraph([.text("Both start at the "), .strong([.text("ferry pier")]), .text(". The second is longer and mostly flat.")]),
        .bulletList([[.text("Over the headland, with the view")], [.text("Round the bay, past "), .link(destination: "https://example.com/mill", [.text("the old mill")])]]),
        .codeBlock("trail export headland --format gpx --with-stops --with-heights --to watch"),
        .paragraph([.text("Run "), .code("trail sync"), .text(" before you leave.")]),
    ])

    var body: some View {
        DSChatMessage(.reply, document: DSRenderedMarkdown(Self.document, imageLabel: "Image", words: .sample) { _ in }, actions: ChatSamples.replyActions)
    }
}

private struct ChatDays: View {
    var body: some View {
        let avatar = DSAvatar("RO")
        DSChatThread([
            .date("first", "Yesterday"),
            .message(1, DSChatMessage(text: "What is the best way to the lighthouse?", time: "18:02")),
            .message(2, DSChatMessage(.reply, state: .working, status: "Reading the map")),
            .date("second", "Today"),
            .message(3, DSChatMessage(
                .reply, document: DSRenderedMarkdown(ChatReply.document, imageLabel: "Image", words: .sample) { _ in }, actions: ChatSamples.replyActions
            )),
            .message(4, DSChatMessage(.received, text: "Morning!", sender: "Robin", avatar: avatar)),
            .message(5, DSChatMessage(.received, text: "I am at the pier", sender: "Robin", avatar: avatar)),
            .message(6, DSChatMessage(.received, text: "Bring a warm layer", sender: "Robin", avatar: avatar, time: "9:41")),
        ], start: .top, accessibilityLabel: "Messages")
    }
}

/// A conversation that goes on: what is written, an answer that comes word by word, and older messages above.
private struct LiveChat: View {
    @State private var first = 20
    @State private var written: [Written] = []
    @State private var isLoading = false
    @State private var answering: Task<Void, Never>?

    private struct Written: Identifiable {
        let id: Int
        let isMine: Bool
        var words: String
        var isDone = true
    }

    private static let answer = "Take the upper path. It is dry all year, it has the better view, and it comes out right behind the lighthouse. The way back is shorter if you go down the steps."

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ChatBox {
                DSChatThread(items, isLoadingEarlier: isLoading, earlier: DSOverlayAction("Earlier messages") { load() }, newLabel: "New messages", accessibilityLabel: "Messages")
            }
            DSButton("Ask the way", size: .compact) { ask() }
        }
        .onDisappear { answering?.cancel() }
    }

    private var items: [DSChatThreadItem] {
        [.date("day", "Today")] + (first ..< 30).map { .message($0, DSChatMessage($0.isMultiple(of: 4) ? .received : .sent, text: "Stop \($0) is by the water")) }
            + written.map { line in
                .message("written \(line.id)", line.isMine
                    ? DSChatMessage(text: line.words)
                    : DSChatMessage(.reply, text: line.words.isEmpty ? nil : line.words, state: line.isDone ? .enabled : .working, status: line.isDone ? nil : "Looking at the map"))
            }
    }

    private func load() {
        isLoading = true
        Task {
            try? await Task.sleep(for: .seconds(1))
            first -= 10
            isLoading = false
        }
    }

    private func ask() {
        answering?.cancel()
        for index in written.indices { written[index].isDone = true }
        let id = written.count
        written += [Written(id: id, isMine: true, words: "Which way is dry?"), Written(id: id + 1, isMine: false, words: "", isDone: false)]
        answering = Task {
            for word in Self.answer.split(separator: " ") {
                do { try await Task.sleep(for: .milliseconds(120)) } catch { return }
                written[id + 1].words += (written[id + 1].words.isEmpty ? "" : " ") + word
            }
            written[id + 1].isDone = true
        }
    }
}
