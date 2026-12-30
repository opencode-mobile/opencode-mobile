import DesignSystemKit
import SwiftUI

/// Pager position dots: the current page is a wide capsule, the others short dots.
struct OpenCodePageIndicator: View {
    let pageCount: Int
    let currentPage: Int

    init(pageCount: Int, currentPage: Int) {
        precondition(pageCount > 0, "Page Indicator needs at least one page")
        self.pageCount = pageCount
        self.currentPage = currentPage
    }

    var body: some View {
        DSPageIndicator(count: pageCount, current: currentPage + 1, accessibilityLabel: String(localized: pageLabel))
    }

    private var pageLabel: LocalizedStringResource {
        let page = currentPage + 1
        let count = pageCount
        return LocalizedStringResource("component.page_indicator.label", defaultValue: "Page \(page) of \(count)")
    }
}

#Preview("Page Indicator") {
    VStack(spacing: 16) {
        ForEach(0..<3, id: \.self) { page in
            OpenCodePageIndicator(pageCount: 3, currentPage: page)
        }
    }
    .padding()
    .openCodeTheme()
}
