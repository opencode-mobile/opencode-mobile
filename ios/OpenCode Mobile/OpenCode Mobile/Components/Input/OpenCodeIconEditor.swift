import SwiftUI

private let iconEditorGridColumns = 8
private let iconEditorEmojiCellSize: CGFloat = 36
private let iconEditorEmojiSize: CGFloat = 22
private let iconEditorSwatchSize: CGFloat = 28
private let iconEditorSwatchSpacing: CGFloat = 2
private let iconEditorCountBadgeSize: CGFloat = 15

/// Letter or Emoji, the editor's glyph switch.
enum OpenCodeIconEditorGlyphMode: Hashable {
    case letter
    case emoji
}

/// Everything the icon editor shows. The Screen Model builds it from a draft `ItemIcon`; the
/// component only draws it and reports actions.
struct OpenCodeIconEditorState: Equatable {
    /// The example row: the item's own name and host or path.
    var title: String
    var subtitle: String
    var badge: BadgeIdentity
    var emoji: String?
    var pickedColor: LetterAccent?
    /// The colour the draft resolves to: picked, or automatic.
    var resolvedColor: LetterAccent
    /// How many other items in the scope use each colour.
    var usage: [LetterAccent: Int]
    var caption: OpenCodeText
    var footnote: OpenCodeText

    var mode: OpenCodeIconEditorGlyphMode { emoji == nil ? .letter : .emoji }
    var canReset: Bool { emoji != nil || pickedColor != nil }
}

enum OpenCodeIconEditorAction: Equatable {
    case selectMode(OpenCodeIconEditorGlyphMode)
    case selectEmoji(String)
    /// Text typed in the emoji field; the last emoji in it is taken.
    case typeEmoji(String)
    /// nil is Auto.
    case pickColor(LetterAccent?)
    case reset
}

/// The curated emoji grid, by category.
enum OpenCodeIconEditorEmoji {
    struct Category: Identifiable {
        let id: String
        let title: OpenCodeText
        let emoji: [String]
    }

    static let defaultEmoji = "🚀"

    static let categories: [Category] = [
        Category(
            id: "places",
            title: "item_icon.category.places",
            emoji: ["💻", "🖥️", "🏠", "🏢", "☁️", "🧪", "🛠️", "📱", "🍎", "🐧", "🤖", "⚙️", "🗄️", "🌐", "🔒", "🛰️"]
        ),
        Category(
            id: "things",
            title: "item_icon.category.things",
            emoji: ["🚀", "🔥", "⚡️", "🎯", "📦", "🧠", "🎨", "📚", "✏️", "🧩", "🔭", "🎮", "🎧", "📈", "🧾", "💡"]
        ),
        Category(
            id: "nature",
            title: "item_icon.category.nature",
            emoji: ["🌙", "☀️", "🌲", "🌊", "🍀", "🌵", "🍄", "🌸", "🐙", "🦊", "🐳", "🐝", "🦉", "🐢", "🦀", "🐞"]
        ),
    ]
}

/// Edits a server's or project's icon: a live example row, a Letter / Emoji switch, the colour
/// swatches with usage counts, the emoji grid and field, and Reset to automatic. Shown in a
/// bottom sheet whose Done saves (see `itemIconEditorSheet`); the sheet pins
/// `OpenCodeIconEditorPreview` under its header and scrolls `OpenCodeIconEditorOptions`, so
/// the icon being edited stays in view. This view stacks both for hosts that scroll as a whole.
struct OpenCodeIconEditor: View {
    let state: OpenCodeIconEditorState
    let onAction: (OpenCodeIconEditorAction) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            OpenCodeIconEditorPreview(state: state, onAction: onAction)
            OpenCodeIconEditorOptions(state: state, onAction: onAction)
        }
    }
}

/// The icon editor's fixed part: the example row showing the draft icon, and the Letter / Emoji
/// switch.
struct OpenCodeIconEditorPreview: View {
    let state: OpenCodeIconEditorState
    let onAction: (OpenCodeIconEditorAction) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            OpenCodeListItem(
                title: .verbatim(state.title),
                subtitle: .verbatim(state.subtitle),
                style: .card,
                startDecorator: .letter(state.badge.glyph, state.badge.accent)
            )

            OpenCodeSegmentedControl(
                options: [
                    OpenCodeSegmentedControlOption(id: OpenCodeIconEditorGlyphMode.letter, title: "item_icon.glyph_letter"),
                    OpenCodeSegmentedControlOption(id: OpenCodeIconEditorGlyphMode.emoji, title: "item_icon.glyph_emoji"),
                ],
                selection: state.mode,
                onSelect: { onAction(.selectMode($0)) }
            )
        }
    }
}

/// The icon editor's scrolling part: the colour swatches first, so they keep their place when
/// the switch changes, then the emoji grid and field (Emoji only), Reset and the footnote.
struct OpenCodeIconEditorOptions: View {
    let state: OpenCodeIconEditorState
    let onAction: (OpenCodeIconEditorAction) -> Void

    @State private var typedEmoji = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            colorSection

            if state.mode == .emoji {
                emojiPicker
            }

            if state.canReset {
                OpenCodeButton(variant: .fullWidthText(title: "item_icon.reset"), contrast: .low) {
                    onAction(.reset)
                }
            }

            Text(openCode: state.footnote)
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    // MARK: Emoji

    private var emojiPicker: some View {
        VStack(alignment: .leading, spacing: 4) {
            ForEach(OpenCodeIconEditorEmoji.categories) { category in
                OpenCodeSectionHeader(title: category.title, inset: .flush)
                LazyVGrid(
                    columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: iconEditorGridColumns),
                    spacing: 4
                ) {
                    ForEach(category.emoji, id: \.self) { emoji in
                        emojiCell(emoji)
                    }
                }
            }
            OpenCodeTextInput(
                text: $typedEmoji,
                hint: "item_icon.emoji_field_placeholder",
                submitAction: .done
            )
            .padding(.top, 8)
            .onChange(of: typedEmoji) { _, text in
                guard !text.isEmpty else { return }
                if ItemIcon.lastEmoji(in: text) != nil {
                    onAction(.typeEmoji(text))
                }
                typedEmoji = ""
            }
        }
    }

    private func emojiCell(_ emoji: String) -> some View {
        let selected = state.emoji == emoji
        return Button {
            onAction(.selectEmoji(emoji))
        } label: {
            Text(verbatim: emoji)
                .font(.system(size: iconEditorEmojiSize))
                .frame(width: iconEditorEmojiCellSize, height: iconEditorEmojiCellSize)
                .background {
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .fill(selected ? OpenCodeColors.interactive.opacity(0.12) : .clear)
                }
                .overlay {
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .stroke(selected ? OpenCodeColors.interactive : .clear, lineWidth: 2)
                }
                .frame(maxWidth: .infinity)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: emoji))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    // MARK: Colour

    private var colorSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                OpenCodeSectionHeader(title: "item_icon.color", inset: .flush)
                Spacer(minLength: 8)
                Text(verbatim: colorDetail)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
            }
            HStack(spacing: iconEditorSwatchSpacing) {
                autoSwatch
                ForEach(LetterAccent.allCases, id: \.self) { accent in
                    swatch(accent)
                }
            }
            .frame(maxWidth: .infinity)
            Text(openCode: state.caption)
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private var colorDetail: String {
        if let picked = state.pickedColor { return picked.displayName }
        return OpenCodeIconEditorCopy.autoNamed(state.resolvedColor)
    }

    private var autoSwatch: some View {
        let selected = state.pickedColor == nil
        return Button {
            onAction(.pickColor(nil))
        } label: {
            Text("item_icon.auto")
                .font(.system(size: 9, weight: .semibold))
                .foregroundStyle(OpenCodeColors.textStrong)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .frame(width: iconEditorSwatchSize, height: iconEditorSwatchSize)
                .background(OpenCodeColors.surfaceRaisedBase, in: Circle())
                .overlay(Circle().stroke(OpenCodeColors.borderWeakerBase, lineWidth: 1))
                .padding(3)
                .overlay {
                    Circle().stroke(selected ? OpenCodeColors.interactive : .clear, lineWidth: 2)
                }
        }
        .buttonStyle(.plain)
        .frame(maxWidth: .infinity)
        .accessibilityLabel(Text("item_icon.auto"))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private func swatch(_ accent: LetterAccent) -> some View {
        let selected = state.pickedColor == accent
        let count = state.usage[accent] ?? 0
        return Button {
            onAction(.pickColor(accent))
        } label: {
            Circle()
                .fill(accent.badgeFill)
                .overlay(Circle().fill(accent.badgeTint).frame(width: 8, height: 8))
                .frame(width: iconEditorSwatchSize, height: iconEditorSwatchSize)
                .padding(3)
                .overlay {
                    Circle().stroke(selected ? OpenCodeColors.interactive : .clear, lineWidth: 2)
                }
                .overlay(alignment: .topTrailing) {
                    if count > 0 {
                        Text(verbatim: "\(count)")
                            .font(.system(size: 9, weight: .bold).monospacedDigit())
                            .foregroundStyle(OpenCodeColors.backgroundBase)
                            .frame(minWidth: iconEditorCountBadgeSize, minHeight: iconEditorCountBadgeSize)
                            .background(OpenCodeColors.textStrong, in: Capsule())
                            .overlay(Capsule().stroke(OpenCodeColors.backgroundBase, lineWidth: 1.5))
                            .offset(x: 2, y: -2)
                    }
                }
        }
        .buttonStyle(.plain)
        .frame(maxWidth: .infinity)
        .accessibilityLabel(Text(verbatim: OpenCodeIconEditorCopy.swatchLabel(accent, count: count)))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

/// Editor copy built from values.
enum OpenCodeIconEditorCopy {
    static func autoNamed(_ accent: LetterAccent) -> String {
        let name = accent.displayName
        return String(localized: LocalizedStringResource("item_icon.auto_color", defaultValue: "Auto · \(name)"))
    }

    static func swatchLabel(_ accent: LetterAccent, count: Int) -> String {
        guard count > 0 else { return accent.displayName }
        let used = String(localized: LocalizedStringResource("item_icon.swatch_used_by", defaultValue: "Used by \(count)"))
        return "\(accent.displayName), \(used)"
    }

    /// The Edit server Icon row subtitle: "Automatic · Blue", "Emoji 🚀 · Blue", "Letter · Blue".
    static func summary(icon: ItemIcon?, resolved: LetterAccent) -> String {
        let colorPart = icon?.color?.displayName ?? autoNamed(resolved)
        if let emoji = icon?.emoji {
            return String(localized: LocalizedStringResource("item_icon.summary_emoji", defaultValue: "Emoji \(emoji) · \(colorPart)"))
        }
        if let picked = icon?.color {
            let name = picked.displayName
            return String(localized: LocalizedStringResource("item_icon.summary_letter", defaultValue: "Letter · \(name)"))
        }
        let name = resolved.displayName
        return String(localized: LocalizedStringResource("item_icon.summary_automatic", defaultValue: "Automatic · \(name)"))
    }
}
