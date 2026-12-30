import DesignSystemKit
import SwiftUI

/// What VoiceOver reads for the components that put more than one word together. An app passes its translations.
extension DSReorderWords {
    static let sample = DSReorderWords(
        handle: { "Move \($0)" }, lifted: { "\($0) picked up, \($1) of \($2)" }, moved: { "\($0) of \($1)" }, dropped: { "\($0) is now \($1) of \($2)" },
        cancelled: { "\($0) is back at \($1) of \($2)" }, moveUp: "Move up", moveDown: "Move down", moveToTop: "Move to top", moveToBottom: "Move to bottom"
    )
}

extension DSTreeWords {
    static let sample = DSTreeWords(expanded: "Expanded", collapsed: "Collapsed") { "Level \($0), \($1) of \($2)" }
}

extension DSMarkdownWords {
    static let sample = DSMarkdownWords(
        list: { $0 == 1 ? "List, 1 item" : "List, \($0) items" }, quote: "Quote", table: "Table", copy: "Copy", copied: "Copied"
    )
}

extension DSDateAndTimePickerWords {
    static let sample = DSDateAndTimePickerWords(
        previousMonth: "Previous month", nextMonth: "Next month", month: "Month", year: "Year", today: "Today", expanded: "Expanded", collapsed: "Collapsed"
    )
}
