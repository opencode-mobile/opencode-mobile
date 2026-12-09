import Foundation

/// Which links the apps hand to the system. Any other scheme (`file:`, `shortcuts:`, custom app
/// schemes) is dropped.
public nonisolated enum ExternalLinkPolicy {
    /// Links the server hands the app (SSE `status.action.link`, failure sheets), markdown links
    /// and terminal links open only as web pages.
    public static func isOpenable(_ url: URL) -> Bool {
        guard let scheme = url.scheme?.lowercased() else { return false }
        return scheme == "http" || scheme == "https"
    }

    /// A page's own hand-off to the system (Hex Code's in-app browser): web pages, mail and phone.
    public static func isSystemLink(_ url: URL) -> Bool {
        guard let scheme = url.scheme?.lowercased() else { return false }
        return isOpenable(url) || scheme == "mailto" || scheme == "tel"
    }

    public static func openableURL(_ raw: String?) -> URL? {
        guard let raw = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty,
              let url = URL(string: raw), isOpenable(url)
        else { return nil }
        return url
    }
}
