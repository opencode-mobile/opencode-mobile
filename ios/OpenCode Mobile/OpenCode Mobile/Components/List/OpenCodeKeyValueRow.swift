import DesignSystemKit
import SwiftUI

enum OpenCodeKeyValueStyle {
    /// Label and value on one line.
    case inline
    /// Label above the value.
    case stacked
}

/// Label and value pair used for detail lines and stat cells.
struct OpenCodeKeyValueRow: View {
    let label: OpenCodeText
    /// Shown verbatim: values are data, not app text.
    let value: String
    var style: OpenCodeKeyValueStyle = .inline

    var body: some View {
        Group {
            switch style {
            case .inline: DSKeyValueRow(label.resolved, value: value, ownPadding: true)
            case .stacked: DSKeyValueRow(label.resolved, value: value, layout: .stacked, valueMaxLines: 2, minScale: 0.85, ownPadding: true)
            }
        }
        .openCodeLibraryFixedText()
    }
}

#Preview("Key Value") {
    VStack(alignment: .leading, spacing: 16) {
        OpenCodeKeyValueRow(label: "Outcome", value: "Highlighted")
        OpenCodeKeyValueRow(label: "Tokens", value: "12.4k", style: .stacked)
    }
    .padding()
    .openCodeTheme()
}
