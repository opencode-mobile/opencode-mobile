import Observation
import SwiftUI

/// Screen Model of the icon editor sheet (#1218). Holds a draft `ItemIcon`; previews resolve it
/// against a copy of the colour store, and only Done writes it.
@MainActor
@Observable
final class ItemIconEditorModel: Identifiable {
    enum Target: Equatable {
        case server(profileID: String, name: String, host: String)
        /// `serverName` is the server the project's icon is saved for.
        case project(profileID: String, serverName: String, path: String, name: String, subtitle: String)
    }

    let id = UUID()
    let target: Target
    private(set) var draft: ItemIcon
    private(set) var isSaving = false
    @ObservationIgnored private let resolver: BadgeIconResolver

    /// nil uses the app's shared resolver.
    init(target: Target, resolver: BadgeIconResolver? = nil) {
        let resolver = resolver ?? .shared
        self.target = target
        self.resolver = resolver
        switch target {
        case let .server(profileID, _, _):
            draft = resolver.serverIcon(profileID: profileID) ?? .automatic
        case let .project(profileID, _, path, _, _):
            draft = resolver.projectIcon(path: path, profileID: profileID) ?? .automatic
        }
    }

    var title: OpenCodeText {
        switch target {
        case .server: "item_icon.title_server"
        case .project: "item_icon.title_project"
        }
    }

    var state: OpenCodeIconEditorState {
        let preview = resolver.preview(key: key, scope: scope, draft: draft)
        let accent = draft.color ?? preview.accent
        return OpenCodeIconEditorState(
            title: name,
            subtitle: subtitle,
            badge: BadgeIdentity(glyph: .glyph(for: name, icon: draft), accent: accent),
            emoji: draft.emoji,
            pickedColor: draft.color,
            resolvedColor: accent,
            usage: preview.usage,
            caption: caption,
            footnote: footnote
        )
    }

    func send(_ action: OpenCodeIconEditorAction) {
        switch action {
        case let .selectMode(mode):
            switch mode {
            case .letter: draft.emoji = nil
            case .emoji: if draft.emoji == nil { draft.emoji = OpenCodeIconEditorEmoji.defaultEmoji }
            }
        case let .selectEmoji(emoji):
            if ItemIcon.isValidEmoji(emoji) { draft.emoji = emoji }
        case let .typeEmoji(text):
            if let emoji = ItemIcon.lastEmoji(in: text) { draft.emoji = emoji }
        case let .pickColor(color):
            draft.color = color
        case .reset:
            draft = .automatic
        }
    }

    /// Done: saves the draft on this device. Nothing is sent to the opencode server.
    func save() async {
        isSaving = true
        defer { isSaving = false }
        switch target {
        case let .server(profileID, _, _):
            await resolver.setServerIcon(profileID: profileID, icon: draft.storable)
        case let .project(profileID, _, path, _, _):
            await resolver.setProjectIcon(profileID: profileID, path: path, icon: draft.storable)
        }
    }

    private var key: String {
        switch target {
        case let .server(profileID, _, _): profileID
        case let .project(_, _, path, _, _): path
        }
    }

    private var scope: BadgeScope {
        switch target {
        case .server: .servers
        case let .project(profileID, _, _, _, _): .projects(profileID: profileID)
        }
    }

    private var name: String {
        switch target {
        case let .server(_, name, _): name
        case let .project(_, _, _, name, _): name
        }
    }

    private var subtitle: String {
        switch target {
        case let .server(_, _, host): host
        case let .project(_, _, _, _, subtitle): subtitle
        }
    }

    private var caption: OpenCodeText {
        switch target {
        case .server:
            "item_icon.caption_server"
        case let .project(_, serverName, _, _, _):
            OpenCodeText(LocalizedStringResource(
                "item_icon.caption_project",
                defaultValue: "Auto picks the color fewest other projects on \(serverName) use. A number shows how many already use a color."
            ))
        }
    }

    private var footnote: OpenCodeText {
        switch target {
        case .server:
            "item_icon.footnote_server"
        case let .project(_, serverName, _, _, _):
            OpenCodeText(LocalizedStringResource(
                "item_icon.footnote_project",
                defaultValue: "Saved on this device for \(serverName). Not sent to the opencode server."
            ))
        }
    }
}

extension View {
    /// Presents the icon editor while `model` is set. Done saves and closes; dismissing discards.
    func itemIconEditorSheet(model: Binding<ItemIconEditorModel?>) -> some View {
        modifier(ItemIconEditorSheet(model: model))
    }
}

private struct ItemIconEditorSheet: ViewModifier {
    @Binding var model: ItemIconEditorModel?
    /// Keeps the last model while the sheet plays its exit motion.
    @State private var shown: ItemIconEditorModel?

    func body(content: Content) -> some View {
        content
            .openCodeBottomSheet(
                isPresented: Binding(
                    get: { model != nil },
                    set: { if !$0 { model = nil } }
                ),
                title: (model ?? shown)?.title ?? "item_icon.title_server",
                trailingAction: OpenCodeBottomSheetHeaderAction(
                    text: "common.done",
                    enabled: model?.isSaving != true,
                    accessibilityIdentifier: "itemIconEditorDone"
                ) {
                    guard let current = model else { return }
                    Task {
                        await current.save()
                        if model === current { model = nil }
                    }
                },
                // Letter wraps its few rows; Emoji grows to show the grid without scrolling.
                height: .fitAllContent,
                keyboard: .expand,
                pinnedTop: {
                    // Stays under the header so the icon is in view while its colour or emoji is picked.
                    if let editor = model ?? shown {
                        ItemIconEditorPreview(model: editor)
                    }
                },
                content: {
                    if let editor = model ?? shown {
                        ItemIconEditorContent(model: editor)
                    }
                }
            )
            .onChange(of: model?.id) { _, _ in
                if let model { shown = model }
            }
    }
}

/// Reads the model in its own body so draft changes redraw the preview inside the sheet.
private struct ItemIconEditorPreview: View {
    let model: ItemIconEditorModel

    var body: some View {
        OpenCodeIconEditorPreview(state: model.state, onAction: model.send)
            .padding(.horizontal, 16)
            .padding(.bottom, 16)
    }
}

/// Reads the model in its own body so draft changes redraw the editor inside the sheet.
private struct ItemIconEditorContent: View {
    let model: ItemIconEditorModel

    var body: some View {
        OpenCodeIconEditorOptions(state: model.state, onAction: model.send)
            .padding(.horizontal, 16)
            .padding(.bottom, 16)
    }
}
