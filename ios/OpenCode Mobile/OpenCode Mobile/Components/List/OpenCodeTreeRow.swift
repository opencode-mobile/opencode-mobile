import DesignSystemKit
import SwiftUI

/// What the row represents. Folders get a disclosure chevron and a folder icon.
enum OpenCodeTreeRowKind: Equatable {
    case folder(isExpanded: Bool)
    case file
}

/// Leading icon style. `.generic` draws the catalog folder or document glyph; `.fileType`
/// draws the colour `OpenCodeFileIcon` for `path`, using the open-folder art when expanded.
enum OpenCodeTreeRowIcon: Equatable {
    case generic
    case fileType(path: String)
}

enum OpenCodeTreeRowState: Equatable {
    case normal
    case selected
    /// Children are loading; a small spinner trails the title.
    case loading
}

/// One row of a file tree: depth indent, disclosure, leading icon, title, optional subtitle,
/// and an optional dimmed treatment with a small trailing tag (such as git-ignored entries).
struct OpenCodeTreeRow: View {
    let title: String
    let subtitle: String?
    let kind: OpenCodeTreeRowKind
    let icon: OpenCodeTreeRowIcon
    let depth: Int
    let state: OpenCodeTreeRowState
    let isDimmed: Bool
    let tag: String?
    let action: () -> Void

    init(
        title: String,
        subtitle: String? = nil,
        kind: OpenCodeTreeRowKind,
        icon: OpenCodeTreeRowIcon = .generic,
        depth: Int = 0,
        state: OpenCodeTreeRowState = .normal,
        isDimmed: Bool = false,
        tag: String? = nil,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.subtitle = subtitle?.isEmpty == true ? nil : subtitle
        self.kind = kind
        self.icon = icon
        self.depth = max(0, depth)
        self.state = state
        self.isDimmed = isDimmed
        self.tag = tag?.isEmpty == true ? nil : tag
        self.action = action
    }

    /// Leading inset for a row at `depth`, so inline notes under a folder line up with its children.
    static func contentInset(depth: Int) -> CGFloat {
        outerInset + CGFloat(max(0, depth)) * 16 + 16 + 6
    }

    /// The library's row reaches out of its place by this much on both sides, up to the edges of the tree.
    private static let outerInset: CGFloat = 12

    var body: some View {
        DSTreeRow(item, depth: depth, isExpanded: Binding { isExpanded } set: { _ in action() }, words: Self.words, onTap: action)
            .padding(.horizontal, Self.outerInset)
            .environment(\.dsFocusHook, .openCodeInset)
    }

    private var isFolder: Bool { kind != .file }
    private var isExpanded: Bool { kind == .folder(isExpanded: true) }

    private var item: DSTreeItem {
        DSTreeItem(
            title: title, titleMaxLines: 1, titleCut: .middle, subtitle: subtitle, subtitleMaxLines: 1, subtitleCut: .start,
            isSelected: state == .selected, isDimmed: isDimmed, isLoading: state == .loading,
            loadingLabel: isFolder ? String(localized: "component.tree_row.loading", defaultValue: "Loading") : nil,
            accessibilityLabel: [title, subtitle, tag].compactMap(\.self).joined(separator: ", "),
            items: isFolder ? [] : nil, leadingColor: icon == .generic ? isFolder ? OpenCodeColors.iconBase : OpenCodeColors.iconWeakBase : nil
        ) {
            leadingIcon
        } tagContent: {
            trailingTag
        }
    }

    @ViewBuilder private var leadingIcon: some View {
        switch icon {
        case .generic:
            OpenCodeIconImage(icon: isFolder ? .folder : .description, size: 18)
        case let .fileType(path):
            OpenCodeFileIcon(path: path, kind: isFolder ? .directory : .file, expanded: isExpanded, size: 18)
        }
    }

    /// The room between the words and what follows them is twice the gap of the row, also with nothing after them.
    private var trailingTag: some View {
        HStack(spacing: 0) {
            if let tag {
                Text(tag)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .lineLimit(1)
                    .fixedSize()
                    .padding(.horizontal, 6)
                    .padding(.vertical, 1)
                    .background(OpenCodeColors.surfaceRaisedBase, in: Capsule())
                    .padding(.leading, 6)
            }
        }
    }

    private static var words: DSTreeWords {
        DSTreeWords(
            expanded: String(localized: "common.expanded", defaultValue: "Expanded"),
            collapsed: String(localized: "common.collapsed", defaultValue: "Collapsed")
        ) { _, _, _ in "" }
    }
}

#Preview("Tree Row") {
    VStack(spacing: 0) {
        OpenCodeTreeRow(title: "Sources", kind: .folder(isExpanded: true)) {}
        OpenCodeTreeRow(title: "App", kind: .folder(isExpanded: false), depth: 1, state: .loading) {}
        OpenCodeTreeRow(title: "ContentView.swift", kind: .file, depth: 1, state: .selected) {}
        OpenCodeTreeRow(title: "build", kind: .folder(isExpanded: false), isDimmed: true, tag: "ignored") {}
        OpenCodeTreeRow(title: "FilesView.swift", subtitle: "ios/OpenCode Mobile/UI/Files", kind: .file) {}
    }
    .padding()
    .openCodeTheme()
}

#Preview("File Type Icons") {
    VStack(spacing: 0) {
        OpenCodeTreeRow(title: "src", kind: .folder(isExpanded: true), icon: .fileType(path: "src")) {}
        OpenCodeTreeRow(title: "App.swift", kind: .file, icon: .fileType(path: "src/App.swift"), depth: 1) {}
        OpenCodeTreeRow(title: "tests", kind: .folder(isExpanded: false), icon: .fileType(path: "tests")) {}
        OpenCodeTreeRow(title: "package.json", kind: .file, icon: .fileType(path: "package.json"), state: .selected) {}
        OpenCodeTreeRow(
            title: "node_modules",
            kind: .folder(isExpanded: false),
            icon: .fileType(path: "node_modules"),
            isDimmed: true,
            tag: "ignored"
        ) {}
    }
    .padding()
    .openCodeTheme()
}
