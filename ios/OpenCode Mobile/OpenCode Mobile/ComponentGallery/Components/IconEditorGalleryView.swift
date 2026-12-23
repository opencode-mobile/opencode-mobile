import SwiftUI

/// Icon editor and badge glyphs with fixture data. The editor here keeps its draft locally; the
/// app's sheet drives it from `ItemIconEditorModel`.
struct IconEditorGalleryView: View {
    @State private var draft = ItemIcon()

    private static let usage: [LetterAccent: Int] = [.cyan: 1, .blue: 2, .violet: 1]
    private static let automatic: LetterAccent = .rose

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            OpenCodeSectionHeader(title: .verbatim("Badges at 40 / 32 / 18 / 16"), variant: .plain, inset: .flush)
            badgeSizes
            OpenCodeSectionHeader(title: .verbatim("Editable badge"), variant: .plain, inset: .flush)
            OpenCodeListItem(
                title: .verbatim("Studio"),
                subtitle: .verbatim("192.0.2.10:4096"),
                style: .card,
                startDecorator: .letter(.emoji("🛰️"), .cyan, editable: true),
                startDecoratorAction: OpenCodeListItemDecoratorAction(accessibilityLabel: "item_icon.edit") {}
            )
            OpenCodeSectionHeader(title: .verbatim("Editor"), variant: .plain, inset: .flush)
            OpenCodeIconEditor(state: Self.editorState(draft), onAction: apply)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var badgeSizes: some View {
        let glyphs: [(BadgeGlyph, LetterAccent)] = [
            ("W", .red), (.emoji("🚀"), .amber), (.emoji("👩🏽‍💻"), .lime), (.emoji("🏳️‍🌈"), .green),
            (.emoji("🇺🇦"), .cyan), (.emoji("1️⃣"), .blue), ("П", .violet), ("?", .rose),
        ]
        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                ForEach(glyphs.indices, id: \.self) { index in
                    RunSessionInCardTileSample(glyph: glyphs[index].0, accent: glyphs[index].1)
                }
            }
            HStack(spacing: 6) {
                ForEach(glyphs.indices, id: \.self) { index in
                    BadgeGlyphText(glyph: glyphs[index].0, tint: glyphs[index].1.badgeTint, letterSize: 14)
                        .frame(width: 32, height: 32)
                        .background(glyphs[index].1.badgeFill, in: Circle())
                }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(glyphs.indices, id: \.self) { index in
                        OpenCodeMenuChip(title: .verbatim("x"), leading: .letter(glyphs[index].0, glyphs[index].1), action: {})
                    }
                }
            }
            HStack(spacing: 6) {
                ForEach(glyphs.indices, id: \.self) { index in
                    BadgeGlyphText(glyph: glyphs[index].0, tint: glyphs[index].1.badgeTint, letterSize: 9, design: .default)
                        .frame(width: 16, height: 16)
                        .background(glyphs[index].1.badgeFill, in: RoundedRectangle(cornerRadius: 4, style: .continuous))
                }
            }
        }
    }

    static func editorState(_ draft: ItemIcon) -> OpenCodeIconEditorState {
        OpenCodeIconEditorState(
            title: "web-app",
            subtitle: "~/Projects/web-app",
            badge: BadgeIdentity(glyph: .glyph(for: "web-app", icon: draft), accent: draft.color ?? automatic),
            emoji: draft.emoji,
            pickedColor: draft.color,
            resolvedColor: draft.color ?? automatic,
            usage: usage,
            caption: OpenCodeText(LocalizedStringResource(
                "item_icon.caption_project",
                defaultValue: "Auto picks the color fewest other projects on \("Studio") use. A number shows how many already use a color."
            )),
            footnote: OpenCodeText(LocalizedStringResource(
                "item_icon.footnote_project",
                defaultValue: "Saved on this device for \("Studio"). Not sent to the opencode server."
            ))
        )
    }

    private func apply(_ action: OpenCodeIconEditorAction) {
        switch action {
        case let .selectMode(mode):
            draft.emoji = mode == .letter ? nil : (draft.emoji ?? OpenCodeIconEditorEmoji.defaultEmoji)
        case let .selectEmoji(emoji):
            draft.emoji = emoji
        case let .typeEmoji(text):
            draft.emoji = ItemIcon.lastEmoji(in: text) ?? draft.emoji
        case let .pickColor(color):
            draft.color = color
        case .reset:
            draft = ItemIcon()
        }
    }
}

/// A 40pt Run-in tile badge, the largest badge size.
private struct RunSessionInCardTileSample: View {
    let glyph: BadgeGlyph
    let accent: LetterAccent

    var body: some View {
        BadgeGlyphText(glyph: glyph, tint: accent.badgeTint, letterSize: 17)
            .frame(width: 40, height: 40)
            .background(accent.badgeFill, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

#Preview {
    ScrollView {
        IconEditorGalleryView()
            .padding()
    }
    .openCodeTheme()
}
