// How the website files its pages: one tab per level, one heading per group. Two questions decide the place:
//   1. How many places in the apps use it? One screen (or one part of Session Chat): One-off, under that screen.
//   2. Otherwise, is it a single element (Core) or a bigger piece that holds other content (Shared)?
// Use through another component counts: Button Group is Core because every Bottom Sheet header has one.
// Move a page when that changes. npm run gallery:check fails when a page is missing here or listed twice.
window.GROUPS = [
  { title: "Core", hint: "Tokens and small parts for any screen", groups: [
    { title: "Foundations", pages: ["colors", "typography", "icons", "file-icon", "skeleton-illustration"] },
    { title: "Actions", pages: ["button", "button-group"] },
    { title: "Inputs and choices", pages: ["text-input", "segmented-control", "choice-badge", "menu-chip", "chip-rows", "step-slider"] },
    { title: "Rows and labels", pages: ["list-item", "section-header", "key-value-row", "feature-item", "tag", "diff-stat"] },
    { title: "Status", pages: ["empty-state", "status-stack", "inline-notice", "progress-bar", "page-indicator"] },
  ] },
  { title: "Shared", hint: "Bigger pieces for any screen", groups: [
    { title: "Layout", pages: ["top-bar", "split-pane", "list-group"] },
    { title: "Overlays", pages: ["bottom-sheet", "dialog", "overflow-menu", "snackbar"] },
    { title: "Content", pages: ["rendered-markdown", "unified-diff", "code-snippet", "attachment"] },
    { title: "Editors", pages: ["dictation-card", "icon-editor"] },
  ] },
  { title: "One-off", hint: "Built for one place in the app", groups: [
    { title: "Home", pages: ["session-list", "session-list-skeleton", "session-list-dock", "reorderable-list", "bottom-fade", "action-bar"] },
    { title: "Chat timeline", pages: ["message-list", "outgoing-message", "assistant-message", "truncation-row", "link-cards", "message-note", "timeline-notice", "reasoning-row", "tool-call-card", "step-rail", "activity-card", "activity-line", "child-session-row", "image-gallery", "image-viewer"] },
    { title: "Chat composer", pages: ["session-composer", "composer-suggestion-overlay", "split-button", "action-tile", "keyboard-hint", "drop-overlay", "run-session-in-card"] },
    { title: "Chat pills and panels", pages: ["floating-pill", "background-work-pill", "session-branch-pill", "session-status-bar", "task-row", "shell-row", "session-todo-item", "option-card"] },
    { title: "Files and changes", pages: ["tree-row", "file-tabs", "code-file", "hunk-navigation-pill"] },
    { title: "Servers and settings", pages: ["server-address-input", "charts", "speech-models", "selectable-card"] },
    { title: "Not used in the apps", pages: ["modal", "action-pill", "review-changes-pill", "working-indicator"] },
  ] },
];
