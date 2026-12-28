import SwiftUI

/// Link Cards: one card per web link in a message, at its end, that opens
/// the link outside the app. Past `shownBeforeMore` cards a "+N more links" row shows the rest.
/// Draws nothing for no links.
struct OpenCodeLinkCards: View {
    let links: [NativeLinkPreview]
    /// Nil opens the link through the app's opener.
    var onOpen: ((URL) -> Void)? = nil

    /// Cards shown before the rest fold behind the more row.
    static let shownBeforeMore = 3

    @State private var expanded = false
    @Environment(\.externalOpener) private var externalOpener

    /// The cards `links` shows before the more row: all of them when expanded or when few.
    static func shown(_ links: [NativeLinkPreview], expanded: Bool) -> [NativeLinkPreview] {
        expanded ? links : Array(links.prefix(shownBeforeMore))
    }

    static func moreLabel(hidden: Int) -> String {
        String(localized: "component.link_cards.more", defaultValue: "+\(hidden) more links")
    }

    var body: some View {
        if !links.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                ForEach(Self.shown(links, expanded: expanded)) { link in
                    OpenCodeLinkCard(link: link) { open(link) }
                }
                let hidden = links.count - Self.shownBeforeMore
                if !expanded, hidden > 0 {
                    Button {
                        expanded = true
                    } label: {
                        Text(Self.moreLabel(hidden: hidden))
                            .openCodeFont(.caption)
                            .foregroundStyle(OpenCodeColors.textWeak)
                            .padding(.horizontal, 2)
                            .padding(.vertical, 4)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .onChange(of: links.map(\.url)) { _, _ in expanded = false }
        }
    }

    private func open(_ link: NativeLinkPreview) {
        guard let url = ExternalLinkPolicy.openableURL(link.url) else { return }
        if let onOpen {
            onOpen(url)
        } else {
            externalOpener.request(.web(url))
        }
    }
}

/// One Link Card: what the link is, its title, and the site it is on.
private struct OpenCodeLinkCard: View {
    let link: NativeLinkPreview
    let action: () -> Void

    private static let cornerRadius: CGFloat = OpenCodeRadius.small
    private static let minHeight: CGFloat = 48
    private static let tileSize: CGFloat = 30
    private static let iconSize: CGFloat = 18

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                tile
                VStack(alignment: .leading, spacing: 0) {
                    Text(verbatim: link.title)
                        .openCodeFont(.bodySecondary, weight: .medium)
                        .foregroundStyle(OpenCodeColors.textStrong)
                    Text(verbatim: subtitle)
                        .openCodeFont(.caption)
                        .foregroundStyle(OpenCodeColors.textWeak)
                }
                .lineLimit(1)
                .truncationMode(.tail)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .frame(minHeight: Self.minHeight)
            .background(OpenCodeColors.backgroundBase, in: RoundedRectangle(cornerRadius: Self.cornerRadius))
            .overlay {
                RoundedRectangle(cornerRadius: Self.cornerRadius)
                    .strokeBorder(OpenCodeColors.markdownCodeBorder, lineWidth: 1)
            }
            .contentShape(RoundedRectangle(cornerRadius: Self.cornerRadius))
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: link.title))
        .accessibilityValue(Text(verbatim: subtitle))
        .accessibilityAddTraits(.isLink)
        .openCodeKeyboardFocusable(.roundedRectangle(cornerRadius: Self.cornerRadius), activate: action)
    }

    /// What the link is, or its site's letter: the same letter and color wherever that site is linked.
    @ViewBuilder private var tile: some View {
        let shape = RoundedRectangle(cornerRadius: OpenCodeRadius.small)
        if let icon {
            OpenCodeIconImage(icon: icon, size: Self.iconSize)
                .foregroundStyle(OpenCodeColors.iconBase)
                .frame(width: Self.tileSize, height: Self.tileSize)
                .background(OpenCodeColors.surfaceRaisedBase, in: shape)
        } else {
            let accent = LetterAccent.allCases[badgeSlot(for: link.site)]
            BadgeGlyphText(glyph: .letter(for: link.site), tint: accent.badgeTint, letterSize: 14)
                .frame(width: Self.tileSize, height: Self.tileSize)
                .background(accent.badgeFill, in: shape)
        }
    }

    private var icon: OpenCodeIcon? {
        switch link.kind {
        case .pullRequest: .pullRequest
        case .issue: .issue
        case .repository: .repository
        case .file: .description
        case .folder: .folder
        case .release: .tag
        case .commit: .commit
        case .discussion: .messageSquare
        case .localServer: .server
        case .web: nil
        }
    }

    private var subtitle: String {
        switch link.kind {
        case .pullRequest: String(localized: "component.link_card.pull_request", defaultValue: "Pull request · \(link.place)")
        case .issue: String(localized: "component.link_card.issue", defaultValue: "Issue · \(link.place)")
        case .repository: String(localized: "component.link_card.repository", defaultValue: "Repository · \(link.place)")
        case .file: String(localized: "component.link_card.file", defaultValue: "File · \(link.place)")
        case .folder: String(localized: "component.link_card.folder", defaultValue: "Folder · \(link.place)")
        case .release: String(localized: "component.link_card.release", defaultValue: "Release · \(link.place)")
        case .commit: String(localized: "component.link_card.commit", defaultValue: "Commit · \(link.place)")
        case .discussion: String(localized: "component.link_card.discussion", defaultValue: "Discussion · \(link.place)")
        case .localServer: String(localized: "component.link_card.local_server", defaultValue: "Local server · \(link.place)")
        case .web: link.place
        }
    }
}

#if DEBUG
enum OpenCodeLinkCardsPreviewData {
    static let links: [NativeLinkPreview] = [
        gitHub("Close the stream in the background", .pullRequest, "pull/34"),
        gitHub("example/app #12", .issue, "issues/12"),
        NativeLinkPreview(
            url: "https://docs.example.com/guides/event-streams", title: "Event streams",
            place: "docs.example.com › guides", site: "example.com", kind: .web
        ),
        gitHub("example/app", .repository, ""),
        NativeLinkPreview(
            url: "http://localhost:4096/doc", title: "localhost:4096",
            place: "localhost:4096/doc", site: "localhost", kind: .localServer
        ),
    ]

    private static func gitHub(_ title: String, _ kind: NativeLinkKind, _ page: String) -> NativeLinkPreview {
        NativeLinkPreview(
            url: "https://github.com/example/app/\(page)", title: title, place: "github.com", site: "github.com", kind: kind
        )
    }
}

#Preview("Link Cards") {
    VStack(spacing: 24) {
        OpenCodeLinkCards(links: Array(OpenCodeLinkCardsPreviewData.links.prefix(2)), onOpen: { _ in })
        OpenCodeLinkCards(links: OpenCodeLinkCardsPreviewData.links, onOpen: { _ in })
    }
    .padding()
    .openCodeTheme()
}
#endif
