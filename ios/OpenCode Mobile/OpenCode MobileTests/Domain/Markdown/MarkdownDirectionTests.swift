import Testing
@testable import OpenCode_Mobile

struct MarkdownDirectionTests {
    @Test func englishReplyIsLeftToRight() {
        #expect(OpenCodeRenderedMarkdownParser.parse("# How formatting works\n\nIt divides by 100.", variant: .assistantMessage).direction == "ltr")
    }

    @Test func arabicReplyIsRightToLeft() {
        #expect(OpenCodeRenderedMarkdownParser.parse("`formatMoney()` تقسم على 100.").direction == "rtl")
    }
}
