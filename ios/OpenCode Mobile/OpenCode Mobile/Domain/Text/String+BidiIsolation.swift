import Foundation

extension String {
    /// The value wrapped in Unicode first-strong isolates (U+2068 … U+2069), for inserting into
    /// translated text without its own direction reordering the text around it.
    ///
    /// Without them, two Latin names around an arrow in right-to-left text ("build ← plan") are
    /// laid out as one left-to-right run and the arrow points the wrong way. Isolated, each name
    /// keeps its own direction and the arrow follows the sentence. The marks are invisible and
    /// VoiceOver skips them.
    var bidiIsolated: String { "\u{2068}\(self)\u{2069}" }
}
