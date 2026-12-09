import FactoryKit
import SwiftUI

struct TerminalRoute: Hashable {
    let worktree: String
    let projectTitle: String
    var ptyId: String? = nil
}

struct TerminalView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.externalOpener) private var externalOpener
    @State private var viewModel: TerminalViewModel
    @State private var emulatorController = TerminalEmulatorController()
    @State private var selectTextTarget: SessionChatSelectTextTarget?
    private let worktree: String
    private let projectTitle: String
    private let detailControl: OpenCodeSplitPaneDetailControl?
    private let usesReadableColumn: Bool

    init(
        worktree: String,
        projectTitle: String,
        ptyId: String? = nil,
        viewModel: TerminalViewModel? = nil,
        detailControl: OpenCodeSplitPaneDetailControl? = nil,
        usesReadableColumn: Bool = true
    ) {
        self.worktree = worktree
        self.projectTitle = projectTitle
        self.detailControl = detailControl
        self.usesReadableColumn = usesReadableColumn
        _viewModel = State(
            initialValue: viewModel ?? Container.makeTerminalViewModel(worktree: worktree, ptyId: ptyId)
        )
    }

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "terminal.title",
                subtitle: .verbatim(projectTitle),
                subtitleLeading: .letter(
                    letterCharacter(for: projectTitle),
                    letterAccent(for: worktree)
                ),
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                actions: topBarActions,
                showDivider: true
            )
            content
                .modifier(TerminalReadableColumnModifier(enabled: usesReadableColumn))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .background(OpenCodeColors.backgroundBase)
        .sessionChatSelectTextSheet(target: $selectTextTarget)
        .toolbar(.hidden, for: .navigationBar)
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.terminal,
                presentation: ProductAnalytics.Presentation.route
            )
            await viewModel.appear()
        }
        .onDisappear {
            viewModel.disappear()
        }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .active:
                Task { await viewModel.appear() }
            case .inactive, .background:
                viewModel.disappear()
            @unknown default:
                break
            }
        }
    }

    @ViewBuilder
    private var content: some View {
        switch viewModel.state {
        case .connecting:
            OpenCodeStatusStack(title: "terminal.connecting.title", subtitle: "terminal.connecting.subtitle")
        case .live, .reconnecting:
            livePane
        case .connectFailed:
            errorContent(
                title: "terminal.connect_failed.title",
                message: "terminal.connect_failed.message"
            )
        case .exited:
            errorContent(title: "terminal.exited", message: "terminal.exited")
        }
    }

    private var livePane: some View {
        let tokens = ThemeManager.shared.tokens(for: colorScheme)
        return VStack(spacing: 0) {
            TerminalEmulatorView(
                viewModel: viewModel,
                backgroundHex: tokens["background-base"],
                foregroundHex: tokens["text-strong"],
                controller: emulatorController,
                onData: emit,
                onResize: { cols, rows in
                    viewModel.resize(cols: cols, rows: rows)
                },
                // Terminal output is untrusted: its links open as web pages only.
                onOpenLink: { url in externalOpener.request(.web(url)) }
            )
            .openCodeTextScale(.code)
            TerminalControlStrip(onSend: emit)
        }
    }

    /// Paste and Select text, while there is a terminal to write to and read from.
    private var topBarActions: [OpenCodeTopBarAction] {
        switch viewModel.state {
        case .live, .reconnecting:
            return [
                .paste(accessibilityLabel: "terminal.paste", onPaste: { emulatorController.paste($0) }),
                .icon(.textSelect, accessibilityLabel: "terminal.select_text", action: showSelectText),
            ]
        case .connecting, .connectFailed, .exited:
            return []
        }
    }

    private func showSelectText() {
        Task {
            let text = await emulatorController.readText()
            guard !text.isEmpty else { return }
            // The sheet re-keys on the id; the terminal only ever shows one.
            selectTextTarget = SessionChatSelectTextTarget(id: "terminal", text: text)
        }
    }

    private func emit(_ text: String) {
        viewModel.sendInput(text)
    }

    private func errorContent(title: OpenCodeText, message: OpenCodeText) -> some View {
        OpenCodeEmptyState(
            title: title,
            message: message,
            primaryAction: OpenCodeEmptyStateAction(title: "terminal.retry") {
                Task { await viewModel.retry() }
            }
        )
    }
}

private struct TerminalReadableColumnModifier: ViewModifier {
    let enabled: Bool

    func body(content: Content) -> some View {
        if enabled {
            content.openCodeReadableColumn()
        } else {
            content
        }
    }
}
