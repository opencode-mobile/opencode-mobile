import DesignSystemKit
import SwiftUI

/// One headline number on a card: label, value, and an optional detail line.
struct OpenCodeStatTile: View {
    let label: OpenCodeText
    /// Shown verbatim: values are data, not app text.
    let value: String
    let detail: OpenCodeText?

    init(label: OpenCodeText, value: String, detail: OpenCodeText? = nil) {
        self.label = label
        self.value = value
        self.detail = detail
    }

    var body: some View {
        DSStatTile(
            value: value, label: label.resolved, detail: detail?.resolved, labelMaxLines: 1, valueMaxLines: 1, detailMaxLines: 2, minScale: 0.7,
            valueDigits: .tabular
        )
        .dsFillsHeight()
        .openCodeLibraryFixedText()
    }
}

#Preview("Stat tile") {
    HStack(spacing: 10) {
        OpenCodeStatTile(label: .verbatim("Uptime"), value: "99.82%", detail: .verbatim("of 6 h 12 m measured"))
        OpenCodeStatTile(label: .verbatim("Reconnects"), value: "2", detail: .verbatim("back in 4.2 s median"))
    }
    .fixedSize(horizontal: false, vertical: true)
    .padding()
    .openCodeTheme()
}
