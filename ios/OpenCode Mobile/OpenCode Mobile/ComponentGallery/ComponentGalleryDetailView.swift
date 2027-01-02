import SwiftUI

struct ComponentGalleryDetailView: View {
    let entry: ComponentGalleryEntry
    @Binding var themeMode: ComponentGalleryThemeMode
    @Environment(\.dismiss) private var dismiss
    @State private var messageListGalleryModel = MessageListGalleryModel()
    private let horizontalPadding: CGFloat = 16

    var body: some View {
        VStack(spacing: 0) {
            if entry.id == .messageList {
                messageListTopBar
            } else {
                OpenCodeTopBar(
                    title: .verbatim(entry.title),
                    leading: .back(action: { dismiss() }),
                    showDivider: true
                )
            }

            Group {
            if entry.id == .messageList {
                MessageListGalleryView(model: messageListGalleryModel)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if entry.id == .sessionComposer || entry.id == .composerSuggestionOverlay {
                VStack(alignment: .leading, spacing: 20) {
                    Text(entry.description)
                        .font(OpenCodeTypography.bodySecondary)
                        .foregroundStyle(OpenCodeColors.textBase)
                        .padding(.horizontal, horizontalPadding)

                    ComponentGalleryControls(themeMode: $themeMode)
                        .padding(.horizontal, horizontalPadding)

                    if entry.id == .composerSuggestionOverlay {
                        content
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .padding(.horizontal, horizontalPadding)
                    } else {
                        content
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                }
                .padding(.top, 16)
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 20) {
                        Text(entry.description)
                            .font(OpenCodeTypography.bodySecondary)
                            .foregroundStyle(OpenCodeColors.textBase)
                            .padding(.horizontal, horizontalPadding)

                        ComponentGalleryControls(themeMode: $themeMode)
                            .padding(.horizontal, horizontalPadding)

                        if entry.id == .topBar || entry.id == .overflowMenu || entry.id == .sessionStatusBar {
                            content
                        } else {
                            content
                                .padding(.horizontal, horizontalPadding)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.vertical, 16)
                }
            }
            }
            .openCodeReadableColumn()
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .background(OpenCodeColors.backgroundBase)
        .navigationBarHidden(true)
    }

    @ViewBuilder
    private var content: some View {
        switch entry.id {
        case .colors:
            ColorGalleryView()
        case .typography:
            TypographyGalleryView()
        case .icons:
            IconsGalleryView()
        case .fileIcon:
            FileIconGalleryView()
        case .skeletonIllustration:
            SkeletonIllustrationGalleryView()
        case .pageIndicator:
            PageIndicatorGalleryView()
        case .bottomFade:
            BottomFadeGalleryView()
        case .actionBar:
            ActionBarGalleryView()
        case .tag:
            TagGalleryView()
        case .segmentedControl:
            SegmentedControlGalleryView()
        case .iconEditor:
            IconEditorGalleryView()
        case .stepSlider:
            StepSliderGalleryView()
        case .keyValueRow:
            KeyValueRowGalleryView()
        case .charts:
            ChartsGalleryView()
        case .featureItem:
            FeatureItemGalleryView()
        case .attachment:
            AttachmentGalleryView()
        case .imageGallery:
            ImageGalleryGalleryView()
        case .imageViewer:
            ImageViewerGalleryView()
        case .outgoingMessage:
            OutgoingMessageGalleryView()
        case .truncationRow:
            TruncationRowGalleryView()
        case .sessionBranchPill:
            SessionBranchPillGalleryView()
        case .assistantMessage:
            AssistantMessageGalleryView()
        case .toolCallCard:
            ToolCallCardGalleryView()
        case .messageNote:
            MessageNoteGalleryView()
        case .linkCards:
            LinkCardsGalleryView()
        case .timelineNotice:
            TimelineNoticeGalleryView()
        case .childSessionRow:
            ChildSessionRowGalleryView()
        case .taskRow:
            TaskRowGalleryView()
        case .shellRow:
            ShellRowGalleryView()
        case .stepRail:
            StepRailGalleryView()
        case .activityCard:
            ActivityCardGalleryView()
        case .activityLine:
            ActivityLineGalleryView()
        case .workingIndicator:
            WorkingIndicatorGalleryView()
        case .reasoningRow:
            ReasoningRowGalleryView()
        case .topBar:
            TopBarGalleryView()
        case .splitPane:
            SplitPaneGalleryView()
        case .overflowMenu:
            OverflowMenuGalleryView()
        case .bottomSheet:
            BottomSheetGalleryView()
        case .dialog:
            DialogGalleryView()
        case .modal:
            ModalGalleryView()
        case .snackbar:
            SnackbarGalleryView()
        case .listItem:
            ListItemGalleryView()
        case .selectableCard:
            SelectableCardGalleryView()
        case .optionCard:
            OptionCardGalleryView()
        case .listGroup:
            ListGroupGalleryView()
        case .runSessionInCard:
            RunSessionInCardGalleryView()
        case .sectionHeader:
            SectionHeaderGalleryView()
        case .reorderableList:
            ReorderableListGalleryView()
        case .choiceBadge:
            ChoiceBadgeGalleryView()
        case .menuChip:
            MenuChipGalleryView()
        case .chipRows:
            ChipRowsGalleryView()
        case .actionPill:
            ActionPillGalleryView()
        case .actionTile:
            ActionTileGalleryView()
        case .floatingPill:
            FloatingPillGalleryView()
        case .backgroundWorkPill:
            BackgroundWorkPillGalleryView()
        case .reviewChangesPill:
            ReviewChangesPillGalleryView()
        case .sessionTodoItem:
            SessionTodoItemGalleryView()
        case .hunkNavigationPill:
            HunkNavigationPillGalleryView()
        case .unifiedDiff:
            UnifiedDiffGalleryView()
        case .codeFile:
            CodeFileGalleryView()
        case .treeRow:
            TreeRowGalleryView()
        case .fileTabs:
            FileTabsGalleryView()
        case .button:
            ButtonGalleryView()
        case .splitButton:
            SplitButtonGalleryView()
        case .buttonGroup:
            ButtonGroupGalleryView()
        case .textInput:
            TextInputGalleryView()
        case .serverAddressInput:
            ServerAddressInputGalleryView()
        case .emptyState:
            EmptyStateGalleryView()
        case .statusStack:
            StatusStackGalleryView()
        case .diffStat:
            DiffStatGalleryView()
        case .inlineNotice:
            InlineNoticeGalleryView()
        case .keyboardHint:
            KeyboardHintGalleryView()
        case .codeSnippet:
            CodeSnippetGalleryView()
        case .sessionList:
            SessionListGalleryView()
        case .sessionListDock:
            SessionListDockGalleryView()
        case .sessionListSkeleton:
            SessionListSkeletonGalleryView()
        case .sessionStatusBar:
            SessionStatusBarGalleryView()
        case .sessionComposer:
            SessionComposerGalleryView()
        case .dictationCard:
            DictationCardGalleryView()
        case .speechModels:
            SpeechModelsGalleryView()
        case .progressBar:
            ProgressBarGalleryView()
        case .dropOverlay:
            DropOverlayGalleryView()
        case .composerSuggestionOverlay:
            ComposerSuggestionOverlayGalleryView()
        case .renderedMarkdown:
            RenderedMarkdownGalleryView()
        case .messageList:
            EmptyView()
        }
    }

    private var messageListTopBar: some View {
        ZStack(alignment: .trailing) {
            OpenCodeTopBar(
                title: .verbatim(entry.title),
                leading: .back(action: { dismiss() }),
                showDivider: true
            )

            Menu {
                Toggle(
                    "Live messages",
                    isOn: $messageListGalleryModel.liveMessagesEnabled
                )
                Toggle(
                    "Auto-follow new messages",
                    isOn: $messageListGalleryModel.autoFollowEnabled
                )
            } label: {
                OpenCodeButton(
                    variant: .iconCircle(.moreVert, accessibilityLabel: "More options"),
                    contrast: .low,
                    action: {}
                )
            }
            .padding(.trailing, 12)
            .padding(.vertical, 12)
        }
    }
}

#Preview {
    NavigationStack {
        ComponentGalleryDetailView(entry: componentGalleryEntries[0], themeMode: .constant(.system))
    }
    .openCodeTheme()
}
