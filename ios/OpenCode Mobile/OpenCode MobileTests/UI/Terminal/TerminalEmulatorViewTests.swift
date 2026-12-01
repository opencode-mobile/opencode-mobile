import Foundation
import Testing
@testable import OpenCode_Mobile

struct TerminalEmulatorViewTests {
    @Test func jsStringLiteralEncodesPlainText() {
        #expect(terminalJsStringLiteral("hello") == "\"hello\"")
    }

    @Test func terminalLinkOpensOnlyHttpUrlsWithAHost() {
        #expect(terminalLinkURL("https://example.com/login?code=1")?.absoluteString == "https://example.com/login?code=1")
        #expect(terminalLinkURL("http://192.0.2.1:4096/")?.absoluteString == "http://192.0.2.1:4096/")
        #expect(terminalLinkURL("javascript:alert(1)") == nil)
        #expect(terminalLinkURL("file:///etc/passwd") == nil)
        #expect(terminalLinkURL("tel:123") == nil)
        #expect(terminalLinkURL("https://") == nil)
        #expect(terminalLinkURL("not a url") == nil)
    }

    @Test func jsStringLiteralEscapesControlCharacters() {
        #expect(terminalJsStringLiteral("a\nb\t\"c\\") == "\"a\\nb\\t\\\"c\\\\\"")
    }
}
