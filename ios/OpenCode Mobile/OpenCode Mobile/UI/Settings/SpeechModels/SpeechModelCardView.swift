import SwiftUI

/// What a tap on the dictation card asks for.
enum SpeechModelCardAction: Equatable {
    /// Download, or Try Again after a failure.
    case download
    case cancel
    case useMobileData
    case tryIt
    case useBuiltIn
    case findMore
    /// The no-model card: change "I speak". The screen opens its language sheet; the composer opens Speech models.
    case changeLanguage
    /// The composer's setup card: closes it, leaving any download running.
    case notNow
    /// The composer's setup card: opens Settings › Speech models.
    case openModels
    /// The composer's setup card: tucks it away while the download runs on, shown as a pill.
    case hide
}

/// The one card that downloads a speech model, shows its progress and offers Try it. On the Speech models screen it
/// sits under "I speak"; `docked`, it stands in the composer's place for first-time setup and adds Not now,
/// Speech models and Hide.
struct SpeechModelCardView: View {
    let card: SpeechModelsUiState.Card
    var docked = false
    let onAction: (SpeechModelCardAction) -> Void

    var body: some View {
        OpenCodeListItem(
            title: .verbatim(card.title),
            subtitle: .verbatim(card.subtitle),
            // Docked, the composer's shell is the card.
            style: docked ? .plain : .card,
            textFlow: .wrapped,
            startDecorator: .icon(.mic, accessibilityLabel: nil),
            footer: AnyView(footer)
        )
        .accessibilityIdentifier("speechModelCard")
    }

    private var footer: some View {
        VStack(alignment: .leading, spacing: 8) {
            switch card.body {
            case let .gap(offersBuiltIn):
                if offersBuiltIn {
                    wide("speech_models.use_built_in", .useBuiltIn, contrast: .high, id: "speechModelUseBuiltIn")
                }
                wide("speech_models.find_more", .findMore, contrast: offersBuiltIn ? .low : .high, id: "speechModelFindMore")
                if docked {
                    pair(("dictation.not_now", .notNow), ("speech_models.change_language", .changeLanguage))
                } else {
                    wide("speech_models.change_language", .changeLanguage, contrast: .low, id: "speechModelChangeLanguage")
                }
            case let .download(button):
                if docked {
                    Text("dictation.setup_info")
                        .openCodeFont(.caption)
                        .foregroundStyle(OpenCodeColors.textWeak)
                        .fixedSize(horizontal: false, vertical: true)
                }
                wide(.verbatim(button), .download, contrast: .high, id: "speechModelDownload")
                if docked { pair(("dictation.not_now", .notNow), ("speech_models.title", .openModels)) }
            case let .progress(percent, label):
                OpenCodeProgressBar(value: .percent(percent), accessibilityLabel: .verbatim(label))
                underway
            case let .waitingForWiFi(percent):
                OpenCodeProgressBar(value: .percent(percent), accessibilityLabel: "speech_models.waiting_for_wifi")
                OpenCodeInlineNotice(
                    message: "speech_models.waiting_for_wifi",
                    variant: .banner,
                    action: OpenCodeInlineNoticeAction(title: "speech_models.use_mobile_data") { onAction(.useMobileData) }
                )
                underway
            case .settingUp:
                OpenCodeProgressBar(
                    value: .indeterminate(caption: "speech_models.setting_up"),
                    accessibilityLabel: "speech_models.setting_up"
                )
                if docked { wide("dictation.hide", .hide, contrast: .low, id: "speechModelHide") }
            case let .failed(message):
                OpenCodeInlineNotice(
                    message: .verbatim(message),
                    tone: .error,
                    variant: .banner,
                    action: OpenCodeInlineNoticeAction(title: "dictation.action.try_again") { onAction(.download) }
                )
                if docked { wide("dictation.hide", .hide, contrast: .low, id: "speechModelHide") }
            case .ready:
                wide("speech_models.try_it", .tryIt, contrast: .low, id: "speechModelTryIt")
            }
        }
        .padding(.top, 4)
    }

    /// Cancel under the bar; docked, Cancel and Hide side by side.
    @ViewBuilder
    private var underway: some View {
        if docked {
            pair(("common.cancel", .cancel), ("dictation.hide", .hide))
        } else {
            wide("common.cancel", .cancel, contrast: .low, id: "speechModelCancel")
        }
    }

    private func wide(_ title: OpenCodeText, _ action: SpeechModelCardAction, contrast: OpenCodeButtonContrast, id: String) -> some View {
        OpenCodeButton(variant: .fullWidthText(title: title), contrast: contrast) { onAction(action) }
            .accessibilityIdentifier(id)
    }

    private func pair(_ first: (OpenCodeText, SpeechModelCardAction), _ second: (OpenCodeText, SpeechModelCardAction)) -> some View {
        HStack(spacing: 8) {
            OpenCodeButton(variant: .fullWidthText(title: first.0), contrast: .low) { onAction(first.1) }
            OpenCodeButton(variant: .fullWidthText(title: second.0), contrast: .low) { onAction(second.1) }
        }
    }
}
