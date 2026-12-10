import SwiftUI

/// Link Cards: one card per web link at the end of a message, title over address, that opens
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

/// One Link Card: a link mark, the title over the address, and an open-outside mark.
private struct OpenCodeLinkCard: View {
    let link: NativeLinkPreview
    let action: () -> Void

    private static let cornerRadius: CGFloat = OpenCodeRadius.small + 2
    private static let minHeight: CGFloat = 48
    private static let markSize: CGFloat = 30
    private static let iconSize: CGFloat = 16

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                OpenCodeIconImage(icon: .link, size: Self.iconSize)
                    .foregroundStyle(OpenCodeColors.iconBase)
                    .frame(width: Self.markSize, height: Self.markSize)
                    .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: OpenCodeRadius.small))
                VStack(alignment: .leading, spacing: 0) {
                    Text(verbatim: link.title)
                        .openCodeFont(.bodySecondary)
                        .fontWeight(.semibold)
                        .foregroundStyle(OpenCodeColors.textStrong)
                    Text(verbatim: link.displayUrl)
                        .openCodeFont(.caption)
                        .foregroundStyle(OpenCodeColors.textWeak)
                }
                .lineLimit(1)
                .truncationMode(.tail)
                .frame(maxWidth: .infinity, alignment: .leading)
                OpenCodeIconImage(icon: .externalLink, size: Self.iconSize)
                    .foregroundStyle(OpenCodeColors.iconWeakBase)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .frame(minHeight: Self.minHeight)
            .background(OpenCodeColors.backgroundBase, in: RoundedRectangle(cornerRadius: Self.cornerRadius))
            .overlay {
                RoundedRectangle(cornerRadius: Self.cornerRadius)
                    .strokeBorder(OpenCodeColors.borderWeakBase, lineWidth: 1)
            }
            .contentShape(RoundedRectangle(cornerRadius: Self.cornerRadius))
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: link.title))
        .accessibilityValue(Text(verbatim: link.displayUrl))
        .accessibilityAddTraits(.isLink)
        .openCodeKeyboardFocusable(.roundedRectangle(cornerRadius: Self.cornerRadius), activate: action)
    }
}

#if DEBUG
enum OpenCodeLinkCardsPreviewData {
    static let links: [NativeLinkPreview] = [
        NativeLinkPreview(
            url: "https://github.com/example/app/issues/12",
            host: "github.com",
            title: "example/app #12",
            displayUrl: "github.com/example/app/issues/12"
        ),
        NativeLinkPreview(
            url: "https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events",
            host: "developer.mozilla.org",
            title: "Server-sent events",
            displayUrl: "developer.mozilla.org/en-US/docs/Web/API/Server-sent_events"
        ),
        NativeLinkPreview(url: "http://localhost:4096/doc", host: "localhost", title: "localhost", displayUrl: "localhost:4096/doc"),
        NativeLinkPreview(url: "https://example.com/guide", host: "example.com", title: "example.com", displayUrl: "example.com/guide"),
        NativeLinkPreview(url: "https://example.org/changelog", host: "example.org", title: "Changelog", displayUrl: "example.org/changelog"),
    ]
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
