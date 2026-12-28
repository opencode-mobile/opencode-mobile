import SwiftUI

/// Link Cards: one card per pull request or issue linked in a message, at its end, that opens
/// it outside the app. Past `shownBeforeMore` cards a "+N more links" row shows the rest.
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
    private static let iconSize: CGFloat = 20

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                OpenCodeIconImage(icon: icon, size: Self.iconSize)
                    .foregroundStyle(OpenCodeColors.iconBase)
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

    private var icon: OpenCodeIcon {
        switch link.kind {
        case .pullRequest: .pullRequest
        case .issue: .issue
        }
    }

    private var subtitle: String {
        switch link.kind {
        case .pullRequest: String(localized: "component.link_card.pull_request", defaultValue: "Pull request · \(link.host)")
        case .issue: String(localized: "component.link_card.issue", defaultValue: "Issue · \(link.host)")
        }
    }
}

#if DEBUG
enum OpenCodeLinkCardsPreviewData {
    static let links: [NativeLinkPreview] = [
        link("Close the stream in the background", .pullRequest, 34),
        link("example/app #12", .issue, 12),
        link("example/app #13", .issue, 13),
        link("example/app #14", .issue, 14),
        link("example/app #35", .pullRequest, 35),
    ]

    private static func link(_ title: String, _ kind: NativeLinkKind, _ number: Int) -> NativeLinkPreview {
        let page = kind == .pullRequest ? "pull" : "issues"
        return NativeLinkPreview(
            url: "https://github.com/example/app/\(page)/\(number)", host: "github.com", title: title, kind: kind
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
