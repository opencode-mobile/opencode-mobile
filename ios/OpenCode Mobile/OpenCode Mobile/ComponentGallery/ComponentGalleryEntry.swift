import Foundation

enum ComponentGalleryCategory: String, CaseIterable {
    case foundations = "Foundations"
    case controls = "Controls"
    case lists = "Lists"
    case navigation = "Navigation"
    case chat = "Chat"
    case session = "Session"
    case diffs = "Diffs"
}

enum ComponentGalleryEntryID: String, Hashable {
    case colors
    case typography
    case icons
    case fileIcon
    case skeletonIllustration
    case pageIndicator
    case bottomFade
    case actionBar
    case tag
    case segmentedControl
    case iconEditor
    case stepSlider
    case keyValueRow
    case charts
    case featureItem
    case attachment
    case imageGallery
    case imageViewer
    case outgoingMessage
    case truncationRow
    case assistantMessage
    case toolCallCard
    case messageNote
    case linkCards
    case timelineNotice
    case childSessionRow
    case taskRow
    case shellRow
    case stepRail
    case activityCard
    case activityLine
    case workingIndicator
    case reasoningRow
    case topBar
    case splitPane
    case overflowMenu
    case bottomSheet
    case dialog
    case modal
    case snackbar
    case listItem
    case selectableCard
    case optionCard
    case listGroup
    case runSessionInCard
    case sectionHeader
    case reorderableList
    case choiceBadge
    case menuChip
    case chipRows
    case actionPill
    case actionTile
    case floatingPill
    case backgroundWorkPill
    case reviewChangesPill
    case sessionTodoItem
    case hunkNavigationPill
    case unifiedDiff
    case codeFile
    case treeRow
    case fileTabs
    case button
    case splitButton
    case buttonGroup
    case textInput
    case serverAddressInput
    case emptyState
    case statusStack
    case diffStat
    case inlineNotice
    case keyboardHint
    case codeSnippet
    case sessionList
    case sessionListDock
    case sessionListSkeleton
    case sessionStatusBar
    case sessionBranchPill
    case sessionComposer
    case dictationCard
    case speechModels
    case progressBar
    case dropOverlay
    case composerSuggestionOverlay
    case renderedMarkdown
    case messageList
}

struct ComponentGalleryEntry: Identifiable, Hashable {
    let id: ComponentGalleryEntryID
    let title: String
    let description: String
    let category: ComponentGalleryCategory
}

let componentGalleryEntries = [
    ComponentGalleryEntry(
        id: .colors,
        title: "Colors",
        description: "Review semantic light and dark color tokens.",
        category: .foundations
    ),
    ComponentGalleryEntry(
        id: .icons,
        title: "Icons",
        description: "Lucide catalog synced from icons/manifest.yaml.",
        category: .foundations
    ),
    ComponentGalleryEntry(
        id: .fileIcon,
        title: "File Icon",
        description: "Colour file-type and folder icons picked from a path, as in opencode.",
        category: .foundations
    ),
    ComponentGalleryEntry(
        id: .skeletonIllustration,
        title: "Skeleton Illustration",
        description: "Wireframe hero with one spotlit element for onboarding, tutorials, and hints.",
        category: .foundations
    ),
    ComponentGalleryEntry(
        id: .pageIndicator,
        title: "Page Indicator",
        description: "Pager position dots under onboarding and promo carousels.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .bottomFade,
        title: "Bottom Fade",
        description: "Gradient that fades list content into the background under a dock.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .actionBar,
        title: "Action Bar",
        description: "Bottom-pinned primary action naming what it acts on; disabled titles give the reason.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .tag,
        title: "Tag",
        description: "Static capsule label.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .segmentedControl,
        title: "Segmented Control",
        description: "Short exclusive choice as equal-width segments, such as the Appearance mode.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .iconEditor,
        title: "Icon Editor",
        description: "Server or project icon: Letter or emoji, Auto or one of 8 colors with usage counts. Badge glyphs at every size.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .stepSlider,
        title: "Step Slider",
        description: "Slider that snaps to named steps with ticks; the text-size variant frames it with a small and a large A.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .keyValueRow,
        title: "Key Value Row",
        description: "Label and value for detail lines and stat cells.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .charts,
        title: "Charts",
        description: "Sparkline, band chart, status strip, bar chart, chart card, stat tile, and proportion row.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .featureItem,
        title: "Feature Item",
        description: "Icon tile, title and body for one feature or fix, as in What's new.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .typography,
        title: "Typography",
        description: "Review shared type roles and platform mappings.",
        category: .foundations
    ),
    ComponentGalleryEntry(
        id: .actionPill,
        title: "Action Pill",
        description: "Floating pill for contextual overlay actions such as scroll to end.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .actionTile,
        title: "Action Tile",
        description: "Labeled icon tile for two-column action palettes such as Commands.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .floatingPill,
        title: "Floating Pill",
        description: "Shared Session Chat pill: icon + label, icon only, live counter, or label with close, in live, ready, needs attention, error, and done.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .backgroundWorkPill,
        title: "Background Work Pill",
        description: "Session Chat counter of running subagents and shells on the floating pill, amber when a subagent needs input, and the background work panel with live timers.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .button,
        title: "Button",
        description: "Reusable action component with text and icon variants.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .splitButton,
        title: "Split Button",
        description: "Compact button with a ▾ half that opens a menu of related actions; long-press opens it too.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .buttonGroup,
        title: "Button Group",
        description: "Related actions joined in one capsule, such as a sheet header's Edit and Close.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .choiceBadge,
        title: "Choice Badge",
        description: "Selectable pill for compact single-choice controls.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .menuChip,
        title: "Menu Chip",
        description: "Capsule showing a menu's current choice; opens the menu.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .chipRows,
        title: "Chip Rows",
        description: "Chips in two balanced rows that scroll sideways together, such as a project filter.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .textInput,
        title: "Text Input",
        description: "Single-line entry with in-field hint for text, URLs, usernames, passwords, and filters.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .serverAddressInput,
        title: "Server Address Input",
        description: "HTTP/HTTPS prefix plus IP and port field with paste parsing.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .emptyState,
        title: "Empty State",
        description: "Centered title and message for empty screen regions.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .statusStack,
        title: "Status Stack",
        description: "Centered mid-well indeterminate status for first content load.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .diffStat,
        title: "Diff Stat",
        description: "Addition and deletion counts for changed files.",
        category: .diffs
    ),
    ComponentGalleryEntry(
        id: .inlineNotice,
        title: "Inline Notice",
        description: "Tonal inline message with an optional trailing action.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .keyboardHint,
        title: "Keyboard Hint",
        description: "Caption about a hardware-keyboard key, neutral or warning.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .codeSnippet,
        title: "Code Snippet",
        description: "Monospace command block.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .listGroup,
        title: "List Group",
        description: "Bordered and separated container for related List Item rows.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .runSessionInCard,
        title: "Run Session In Card",
        description: "Where a New session draft runs: project, worktree and base rows with icon tiles.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .listItem,
        title: "List Item",
        description: "Reusable project and session row treatment.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .selectableCard,
        title: "Selectable Card",
        description: "Title, blurb, and preview slot that can be selected.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .optionCard,
        title: "Option Card",
        description: "Single-choice card with a radio, tag, subtitle, and preview illustration.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .sectionHeader,
        title: "Section Header",
        description: "Caption title above a group of rows with optional count or action.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .reorderableList,
        title: "Reorderable List",
        description: "Stacked rows that lift on long-press and reorder by drag.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .bottomSheet,
        title: "Bottom Sheet",
        description: "Modal action sheet with title, close affordance, and entries.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .dialog,
        title: "Dialog",
        description: "Centered popup with title, optional subtitle, two options, and optional text field.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .modal,
        title: "Modal",
        description: "Centered card with a close button and custom content for promos and short walkthroughs.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .snackbar,
        title: "Snackbar",
        description: "Auto-dismissing transient success or error feedback overlay.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .overflowMenu,
        title: "Overflow Menu",
        description: "Compact anchored popup menu with icon and label entries.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .splitPane,
        title: "Split Pane",
        description: "Tablet list and detail panes with a resizable, collapsible sidebar.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .topBar,
        title: "Top Bar",
        description: "Page-level navigation bar with leading affordance and actions.",
        category: .navigation
    ),
    ComponentGalleryEntry(
        id: .attachment,
        title: "Attachment",
        description: "Pending attachment chips and sent image, PDF, and text rows.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .imageGallery,
        title: "Image Gallery",
        description: "Inline images by count: one at its own shape, a pair, one large plus two, or four tiles with +N; loading and failed tiles.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .imageViewer,
        title: "Image Viewer",
        description: "Full-screen pager over a group: index label, pinch and double-tap zoom, swipe down to close, share.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .messageList,
        title: "Message List",
        description: "Scrollable outgoing and incoming message list with scroll-to-end pill.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .outgoingMessage,
        title: "Outgoing Message",
        description: "Trailing prompt card that renders sent prompts at full height.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .truncationRow,
        title: "Truncation Row",
        description: "Row at the cut of a long message that opens the whole text.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .assistantMessage,
        title: "Assistant Message",
        description: "Leading reply card for assistant text in Session Chat.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .renderedMarkdown,
        title: "Rendered Markdown",
        description: "Safe markdown, code, and fenced diff rendering for message text.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .toolCallCard,
        title: "Tool Call Card",
        description: "Collapsed tool-agnostic assistant tool row with status variants.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .messageNote,
        title: "Message Note",
        description: "Muted note under a reply that was cut off or interrupted.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .linkCards,
        title: "Link Cards",
        description: "One card per linked pull request or issue at the end of a message, with a more row past three.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .timelineNotice,
        title: "Timeline Notice",
        description: "Quiet line for a moved directory, agent or model change, instructions, or a restart.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .childSessionRow,
        title: "Child Session Row",
        description: "Quiet person/thread row for a child session in Session Chat.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .taskRow,
        title: "Task Row",
        description: "A background task such as a subagent: title, agent tag, step or result, and time, by state.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .shellRow,
        title: "Shell Row",
        description: "A running shell command in the background work panel: terminal glyph, monospace command, description, live timer.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .stepRail,
        title: "Step Rail",
        description: "One line per agent step on a vertical rail, live while the agent works.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .activityCard,
        title: "Activity Card",
        description: "One live card per run of agent steps, with running agents and the current tool, that settles into an N steps line with the agents it used.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .activityLine,
        title: "Activity Line",
        description: "A run of agent steps as one muted line of text with a chevron: the running step, then what the run did.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .workingIndicator,
        title: "Working Indicator",
        description: "Pulsing status row for a turn that is working, idle, or collapsed.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .reasoningRow,
        title: "Reasoning Row",
        description: "Thinking and Thought rows for a reasoning block.",
        category: .chat
    ),
    ComponentGalleryEntry(
        id: .sessionList,
        title: "Session List",
        description: "Cross-project sessions with status and relative time: time ladder, Recents with swipe to remove (openCodeSwipeAction; Running and Needs input rows resist and stay), and All sessions (a removed session shows a muted mark before its time).",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .sessionListDock,
        title: "Session List Dock",
        description: "Scope control and Add project / New session actions.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .sessionListSkeleton,
        title: "Session List Skeleton",
        description: "Shimmering session-row placeholders while a project's sessions load, with an optional slow caption.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .sessionComposer,
        title: "Session Composer",
        description: "Prompt entry and blocking permission states in one persistent session surface.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .speechModels,
        title: "Speech Models",
        description: "On-device dictation models: the download card in each phase, the composer's setup card, its pills, and the Settings screen over a fake engine.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .progressBar,
        title: "Progress Bar",
        description: "Thin download bar with its percent, an indeterminate bar with a caption, and the small progress ring for pills and buttons.",
        category: .controls
    ),
    ComponentGalleryEntry(
        id: .dictationCard,
        title: "Dictation Card",
        description: "Print dictation: recording, review of the recordings, and why dictation cannot start.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .dropOverlay,
        title: "Drop Overlay",
        description: "Drag-over scrim card for images and files dropped on Session Chat.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .composerSuggestionOverlay,
        title: "Composer Suggestion Overlay",
        description: "Compact suggestion list anchored above the Session Chat composer for / commands.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .sessionBranchPill,
        title: "Session Branch Pill",
        description: "Floating branch pill with working-tree line counts and a branch details popover.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .sessionStatusBar,
        title: "Session Status Bar",
        description: "Compact session id, live-update status, and context usage strip.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .hunkNavigationPill,
        title: "Hunk Navigation Pill",
        description: "Floating hunk movement and context controls for unified diffs.",
        category: .diffs
    ),
    ComponentGalleryEntry(
        id: .reviewChangesPill,
        title: "Review Changes Pill",
        description: "Contextual shortcut to files changed by the latest completed turn.",
        category: .diffs
    ),
    ComponentGalleryEntry(
        id: .sessionTodoItem,
        title: "Session Todo Item",
        description: "View-only Session Todo status row for the todos sheet.",
        category: .session
    ),
    ComponentGalleryEntry(
        id: .unifiedDiff,
        title: "Unified Diff",
        description: "Read-only file changes with stable old and new line gutters.",
        category: .diffs
    ),
    ComponentGalleryEntry(
        id: .codeFile,
        title: "Code File",
        description: "Read-only source file with a line-number gutter, highlighting, and wrap on or off.",
        category: .diffs
    ),
    ComponentGalleryEntry(
        id: .treeRow,
        title: "Tree Row",
        description: "File tree row with depth indent, disclosure, icon, and selected, dimmed, or loading states.",
        category: .lists
    ),
    ComponentGalleryEntry(
        id: .fileTabs,
        title: "File Tabs",
        description: "Open files in the tablet viewer, with close buttons.",
        category: .navigation
    ),
]
