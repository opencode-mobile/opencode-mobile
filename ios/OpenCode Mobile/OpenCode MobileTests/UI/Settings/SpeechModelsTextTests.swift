import Foundation
import Testing
@testable import OpenCode_Mobile

/// Language names inside a sentence keep the locale's own case; a line that starts with one is capitalised.
@MainActor
struct SpeechModelsTextTests {
    private let french = Locale(identifier: "fr_FR")

    @Test func languageInSentence_keepsTheLocalesCase() {
        #expect(SpeechModelsText.languageInSentence("en", locale: french) == "anglais")
        #expect(SpeechModelsText.languageInSentence("en", locale: Locale(identifier: "en_US")) == "English")
    }

    @Test func language_standsAtTheStartOfALine() {
        #expect(SpeechModelsText.language("en", locale: french) == "Anglais")
        #expect(SpeechModelsText.language("de", locale: french) == "Allemand")
    }

    @Test func startOfLine_capitalisesOnlyTheFirstLetter() {
        #expect(SpeechModelsText.startOfLine("anglais dictée", locale: french) == "Anglais dictée")
        #expect(SpeechModelsText.startOfLine("über", locale: Locale(identifier: "de_DE")) == "Über")
        #expect(SpeechModelsText.startOfLine("", locale: french).isEmpty)
    }

    @Test func linesWithALanguage_readInEnglish() {
        #expect(SpeechModelsText.dictationIn("en") == "English dictation")
        #expect(SpeechModelsText.forLanguage("de") == "For German")
        #expect(SpeechModelsText.noSupport("ja") == "No support for Japanese")
    }
}
