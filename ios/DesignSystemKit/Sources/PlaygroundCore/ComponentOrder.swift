import DesignSystemKit

/// The component pages one after the other, as the list has them, for turning from one to the next.
public struct ComponentOrder: Equatable, Sendable {
    public let ids: [String]

    /// The built components of the list, whatever is typed in its search.
    public init(_ list: ComponentSearch) { ids = list.sections.flatMap(\.components).map(\.id) }

    public init(ids: [String]) { self.ids = ids }

    public func place(of id: String) -> Int? { ids.firstIndex(of: id) }

    /// The page and the ones beside it. No others are kept.
    public func kept(around id: String) -> [String] {
        guard let place = place(of: id) else { return [id] }
        return Array(ids[max(0, place - 1) ... min(ids.count - 1, place + 1)])
    }

    /// Where a page starts on a strip of all pages, each `width` wide. From right to left the first is at the right end.
    public func start(of place: Int, width: Double, isRightToLeft: Bool) -> Double {
        Double(isRightToLeft ? ids.count - 1 - place : place) * width
    }

    /// The page most of the window shows when the strip has moved by `offset`. Past the ends it is the first or the last.
    public func id(at offset: Double, width: Double, isRightToLeft: Bool) -> String? {
        guard width > 0, !ids.isEmpty else { return nil }
        let place = min(ids.count - 1, max(0, Int((offset / width).rounded())))
        return ids[isRightToLeft ? ids.count - 1 - place : place]
    }
}
