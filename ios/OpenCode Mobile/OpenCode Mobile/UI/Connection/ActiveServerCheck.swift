import SwiftUI

private let activeServerCheckSize: CGFloat = 18

/// Marks the active server in a list of servers. The row carries the selected state; the check stays silent.
struct ActiveServerCheck: View {
    var body: some View {
        OpenCodeIconImage(icon: .check, size: activeServerCheckSize)
            .foregroundStyle(OpenCodeColors.interactive)
            .accessibilityHidden(true)
    }
}
