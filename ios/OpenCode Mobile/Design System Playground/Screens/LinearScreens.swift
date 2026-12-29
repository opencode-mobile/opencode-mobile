import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `linear` is modelled on.
    static let linear: [DrawnScreen] = [
        DrawnScreen("refLinearIssue", "Made for Linear, dark. A title, short facts as pills, formatted text, and a glass bar to answer that floats over the end.") {
            TaskScreen()
        },
        DrawnScreen(
            "refLinearProperties",
            "Made for Linear, dark. A sheet that floats over a task, with a close button: rows with icons, short words as pills, and what is still empty in grey."
        ) { TaskScreen(over: .facts) },
        DrawnScreen(
            "refLinearChat", "Made for Linear, dark. A page over the task: a question, a plain answer with three small actions, and a field at its foot to go on."
        ) { TaskScreen(over: .talk) },
    ]
}

/// Follows the layout of an issue in the Linear app, the sheet with its facts, and the assistant over it.
private struct TaskScreen: View {
    nonisolated enum Over { case facts, talk }

    @State private var over: Over?
    @State private var comment = ""
    @State private var question = ""
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    init(over: Over? = nil) { _over = State(initialValue: over) }

    var body: some View {
        DSScreenScaffold {
            ZStack(alignment: .bottom) {
                ScreenColumn {
                    VStack(alignment: .leading, spacing: 0) {
                        DSPageHeader("One rain alert for a whole group of walkers", eyebrow: "TR-84")
                        DSListItem("Weather on the way, autumn round", leading: .avatar, tone: .muted, look: .tight, leadingContent: {
                            DSText("Part of", tone: .muted)
                            DSIcon(.verified, size: .small, tone: .accent)
                        })
                        facts
                    }
                    DSRenderedMarkdown(Self.document, imageLabel: "Picture", words: .sample) { notices.tap($0) }
                }
                DSBottomFade()
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", actions: [DSBarAction(.more, label: "More") { notices.tap("More") }], onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingBar: {
            DSFloatingActionButton(.focus, labelContent: "Ask about this alert") { notices.tap("Ask about this alert") }
            DSTextInput(text: $comment, placeholder: "Say it", accessibilityLabel: "Your comment", look: .quiet)
            DSFloatingActionButton(.compose, labelContent: "Rewrite this page") { notices.tap("Rewrite this page") }
        }
        .dsBottomSheet(isPresented: $over.shows(.facts), title: "At a glance", edge: .floating, headEnd: [DSBarAction(.close, label: "Close") { over = nil }]) {
            TaskFacts(notices: notices)
        }
        .dsModal(isPresented: $over.shows(.talk), title: "Rain", leadingLabel: "Close", look: .own("linear.talk"), headEnd: [
            DSBarAction(.history, label: "Earlier talks") { notices.tap("Earlier talks") },
            DSBarAction(.plus, label: "New talk") { notices.tap("New talk") },
        ]) {
            talk
        } foot: {
            DSTextInput(text: $question, placeholder: "And then?", accessibilityLabel: "Your next question", look: .quiet)
        }
    }

    private var facts: some View {
        DSSurface(level: .sunken, look: .tight) {
            ScreenGroup {
                DSSplitRow {
                    fact("Next up", .circle)
                    fact("Soon", .priority)
                } end: {
                    DSIconButton(.plus, accessibilityLabel: "Note something else", size: .mini) { over = .facts }
                }
                DSFlowLayout {
                    fact("Odile", .user)
                    fact("Rain +2", .tag)
                    fact("Trail watch", .mobile)
                }
            }
        }
    }

    /// The small pills on the page itself; the ones in the sheet are larger.
    private func fact(_ label: String, _ glyph: DSGlyph) -> some View {
        DSButton(label, emphasis: .secondary, size: .mini, leadingIcon: glyph) { notices.tap(label) }
    }

    private var talk: some View {
        DSChatThread([
            .message("question", DSChatMessage(.sent, text: "Will we stay dry?")),
            .message("answer", DSChatMessage(.reply, text: "Until about two. After that the hut by the weir is the closest roof.", actions: [
                answer(.thumbsUp, "Good answer"), answer(.thumbsDown, "Bad answer"), answer(.copy, "Copy the answer"),
            ])),
        ], start: .top, accessibilityLabel: "Rain")
    }

    private func answer(_ glyph: DSGlyph, _ label: String) -> DSChatMessageAction {
        DSChatMessageAction(glyph, label: label, look: .quiet) { notices.tap(label) }
    }

    private static let document = DSMarkdownDocument([
        .paragraph([.text("A shower that passes in ten minutes should not buzz five phones. One person in the group gets the alert, and the others see it on the map.")]),
        .paragraph([
            .text("Today "), .code("RainWatch"), .text(" and "), .code("GroupWalk"), .text(" both send one, and "), .code("AlertQueue"),
            .text(" keeps them apart only by their time. "), .code("StormWatch"), .text(" stays as it is."),
        ]),
        .paragraph([.strong([.text("Done when:")])]),
        .bulletList([
            [.code("GroupWalk"), .text(" asks "), .code("AlertQueue"), .text(" before it sends anything")],
            [.text("The map shows a small cloud over the next stop")],
            [.text("A storm still reaches everyone, with a sound")],
            [.text("The guide can turn the shared alert off for one walk")],
        ]),
        .paragraph([.strong([.text("Later:")])]),
        .bulletList([[.text("Say how long the rain will last")], [.text("Offer a dry place to wait on the way")]]),
    ])
}

/// What the sheet of a task says.
private struct TaskFacts: View {
    let notices: ScreenNotices

    private static let touched = [("Rain", 0xB588FF), ("Ferries", 0x6CE894), ("Bells", 0x439CFF), ("Wrist", 0xB588FF)]

    var body: some View {
        ScreenColumn {
            DSListGroup {
                line("Next up", .circle)
                line("Soon", .priority)
                DSListItem("Odile", leading: .avatar, look: .roomy, leadingContent: { DSAvatar("O", size: .tiny, content: .image, source: .sample(.five)) })
                empty("No day picked yet", .calendar)
            }
            ScreenGroup {
                DSSectionHeader("What it touches")
                DSFlowLayout {
                    ForEach(Self.touched, id: \.0) { label, color in
                        DSButton(label, emphasis: .secondary, size: .compact, leadingDot: Color(drawn: color)) { notices.tap(label) }
                    }
                    DSIconButton(.plus, accessibilityLabel: "Name one more", size: .compact) { notices.tap("Name one more") }
                }
            }
            section("Where it belongs") {
                DSListItem("Trail watch", leading: .avatar, trailing: .control, look: .tight, controlIsSeparate: true, action: { notices.tap("Trail watch") }, leadingContent: {
                    DSIcon(.mobile, tone: .accent)
                }, trailingContent: {
                    DSIconButton(.chevronRight, accessibilityLabel: "Open Trail watch", size: .compact) { notices.tap("Open Trail watch") }
                })
                empty("Not in a season yet", .circleDashed)
            }
            section("Goes with") { empty("Tie it to another page", .plus) }
            section("Close to this") {
                line("Umbrella count at the start", .circle)
                line("Dry places on the map", .circle)
            }
        }
    }

    /// Dense: the header sits right on its rows.
    private func section(_ title: String, @DSListRowBuilder rows: () -> [DSListRow]) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            DSSectionHeader(title)
            DSListGroup(rows: rows)
        }
    }

    private func line(_ title: String, _ glyph: DSGlyph) -> some View {
        DSListItem(title, leading: .avatar, look: .roomy, leadingContent: { DSIcon(glyph) })
    }

    private func empty(_ title: String, _ glyph: DSGlyph) -> some View {
        DSListItem(title, leading: .icon, tone: .faint, toneOf: .row, look: .roomy, leadingContent: { DSIcon(glyph) })
    }
}
