package dev.opencode.mobile.ui.componentgallery.components

import dev.opencode.mobile.markdown.MarkdownDocument
import dev.opencode.mobile.markdown.OpenCodeHighlightCoreCodeHighlighter
import dev.opencode.mobile.markdown.OpenCodeMarkdownParser
import dev.opencode.mobile.ui.components.OpenCodeRenderedMarkdownVariant

data class RenderedMarkdownGalleryMock(
    val id: String,
    val label: String,
    val variant: OpenCodeRenderedMarkdownVariant,
    val rawMarkdown: String,
    val document: MarkdownDocument,
)

object RenderedMarkdownGalleryMocks {
    private val codeHighlighter = OpenCodeHighlightCoreCodeHighlighter

    private val assistantMarkdown =
        """
        ### Release checklist

        The session is ready for review. Start with the **native render tree**,
        then verify the [session status](https://example.com/session-status).

        - Preserve raw markdown for copy and restore.
        - Keep `http` and `https` links native-owned.

        ```kotlin
        val renderer = NativeMarkdownRenderer(platform = Platform.Android)
        renderer.render(document)
        ```
        """.trimIndent()

    private val outgoingMarkdown =
        """
        Please review the markdown migration before merging. The response should
        call out any regression in `SessionChat`, confirm that `diff` blocks keep
        horizontal scrolling, and include the exact test command to rerun after
        resolving comments. This intentionally long formatted paragraph verifies
        that an outgoing inline-markdown message remains fully readable.
        """.trimIndent()

    private val codeMarkdown =
        """
        ```typescript
        export function renderSessionMarkdown(source: string): RenderTree {
          return parseMarkdown(source, { highlight: "textmate", allowHtml: false })
        }
        ```
        """.trimIndent()

    private val syntaxRolesMarkdown =
        """
        ```typescript
        class HttpClient {
          #baseUrl;

          request(path: string) {
            const url = `${'$'}{this.#baseUrl}${'$'}{path}`;
            return url ?? "";
          }
        }
        ```

        ```kotlin
        @JvmInline
        value class Retry(val count: Int)

        const val MAX_RETRIES = 3

        fun backoff(retry: Retry): Long = retry.count * 250L + MAX_RETRIES // ms
        ```
        """.trimIndent()

    private val languagesMarkdown =
        """
        ### Syntax language sweep

        ```kotlin
        data class Session(val id: String, val active: Boolean)
        ```

        ```swift
        let status = sessions.first(where: \.isActive)
        ```

        ```typescript
        const retry = async <T>(work: () => Promise<T>): Promise<T> => work()
        ```

        ```python
        def summarize(messages: list[str]) -> str:
            return "\\n".join(messages)
        ```

        ```json
        { "renderer": "native", "network": false }
        ```

        ```bash
        ./gradlew :app:assembleDebug
        ```

        ```yaml
        markdown:
          renderer: native
          streaming: debounce
        ```

        ```java
        public class Main {
            public static void main(String[] args) {
                System.out.println("hello");
            }
        }
        ```

        ```csharp
        public sealed class SessionService {
            public string Label(string id) => id;
        }
        ```

        ```sql
        SELECT id, label FROM sessions WHERE active = TRUE;
        ```

        ```toml
        [markdown]
        renderer = "native"
        ```

        ```makefile
        .PHONY: build test
        build:
        \t@npm run build
        test:
        \t@npm test
        ```
        """.trimIndent()

    private val richMarkdown =
        """
        ## Review decision

        > Ship the native renderer only when the message stays readable on a
        > narrow screen and links remain platform-owned.

        1. Verify **assistant** and _outgoing_ variants.
        2. Check `diff` colors in light and dark themes.
        3. Open the [release checklist](https://example.com/release-checklist).

        ![Mobile session screenshot](https://example.com/session.png)

        ---

        The image is represented as safe alt text; no remote content is loaded.
        """.trimIndent()

    private val tableMarkdown =
        """
        ### Verification matrix

        | Surface | Expected result | Owner |
        | --- | --- | --- |
        | Session Chat | Native text and code blocks | Mobile |
        | Streaming | No forced scroll after user scrolls up | Mobile |
        | Links | Only HTTPS leaves the app | Platform |
        """.trimIndent()

    private val diffMarkdown =
        """
        ```diff
        @@ SessionChatScreen.kt
        -Text(message.text)
        +OpenCodeRenderedMarkdown(document = message.renderedMarkdown)
        ```
        """.trimIndent()

    private val headingsMarkdown =
        """
        # Heading one

        ## Heading two

        ### Heading three

        Body text with *emphasis*, **strong**, `inline code`, a [link](https://example.com), and https://example.com/bare.
        """.trimIndent()

    private val listsMarkdown =
        """
        1. Update the parser
           - Keep nested items **indented**
           - Read `- [x]` task markers
        2. Run the checks
           - [x] Parser tests
           - [ ] Android and iOS screens
             ```bash
             scripts/evidence.sh rendered-markdown ios android
             ```
        3. Rename session_list_item, not ~~session list item~~

        > The reviewer asked:
        >
        > > Do names in `shared/markdown-core` and `android/app` stay whole when a line wraps?

        | File | Added | Removed |
        | :--- | ---: | ---: |
        | OpenCodeMarkdown.kt | 412 | 187 |
        | Theme.kt | 9 | 7 |
        """.trimIndent()

    val samples: List<RenderedMarkdownGalleryMock> =
        listOf(
            RenderedMarkdownGalleryMock(
                id = "assistant",
                label = "Assistant",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = assistantMarkdown,
                document = OpenCodeMarkdownParser.parse(assistantMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "lists",
                label = "Lists",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = listsMarkdown,
                document = OpenCodeMarkdownParser.parse(listsMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "headings",
                label = "Headings",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = headingsMarkdown,
                document = OpenCodeMarkdownParser.parse(headingsMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "request",
                label = "Request",
                variant = OpenCodeRenderedMarkdownVariant.OutgoingMessage,
                rawMarkdown = outgoingMarkdown,
                document = OpenCodeMarkdownParser.parse(outgoingMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "code",
                label = "Code",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = codeMarkdown,
                document = OpenCodeMarkdownParser.parse(codeMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "syntax-roles",
                label = "Syntax roles",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = syntaxRolesMarkdown,
                document = OpenCodeMarkdownParser.parse(syntaxRolesMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "languages",
                label = "Languages",
                variant = OpenCodeRenderedMarkdownVariant.Standalone,
                rawMarkdown = languagesMarkdown,
                document = OpenCodeMarkdownParser.parse(languagesMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "rich",
                label = "Rich",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = richMarkdown,
                document = OpenCodeMarkdownParser.parse(richMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "table",
                label = "Table",
                variant = OpenCodeRenderedMarkdownVariant.AssistantMessage,
                rawMarkdown = tableMarkdown,
                document = OpenCodeMarkdownParser.parse(tableMarkdown, codeHighlighter = codeHighlighter),
            ),
            RenderedMarkdownGalleryMock(
                id = "diff",
                label = "Diff",
                variant = OpenCodeRenderedMarkdownVariant.Standalone,
                rawMarkdown = diffMarkdown,
                document = OpenCodeMarkdownParser.parse(diffMarkdown, codeHighlighter = codeHighlighter),
            ),
        )
}
