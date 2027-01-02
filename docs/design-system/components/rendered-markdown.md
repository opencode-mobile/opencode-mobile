# Rendered Markdown

## Intent

Render message text that contains markdown structure, code blocks, or fenced
diffs while preserving native screen ownership around the rendered content.
Feature screens should use it for formatted message text and future diff-review
surfaces, not for general web content.

## Public API

- Variants: `assistantMessage`, `outgoingMessage`, `standalone`.
- States: default, streaming, empty. Collapsed and expanded are not public
  message states in this version.
- Required content: a parsed native markdown document and the variant. Raw
  markdown remains owned by the message/domain layer.
- Optional content: link-tap callback, streaming flag, initial height seed for
  timeline layout (`initialHeight`), and platform-specific measured-height
  reporting callbacks.

## Token Usage

- Semantic tokens: background, raised surface, text, interactive, border,
  markdown, syntax, and diff tokens.
- Code-block syntax colors follow the shared `CodeTokenRole` mapping in
  `docs/design-system/tokens.md`: each colored role has its own syntax token
  (`Function` → `syntax-function`, `Number` → `syntax-number`, and so on), and
  variables, operators, and punctuation draw in the plain code text color.
- Component tokens: `outgoingMessage.*` when composed inside
  `OpenCodeOutgoingMessage`; `assistantMessage.*` when composed inside
  `OpenCodeAssistantMessage`.
- Typography: message text is 16 on a 24 line height, first and last lines at
  full height. Headings are semibold: 22/28, 19/25, 17/24, then 16/24. Table
  cells use `type.bodySecondary`; code uses `type.code`.

## Spacing

| Between | Gap |
|---|---|
| Two blocks | 12 |
| A block and the heading after it | 22 |
| A heading and the block after it | 8 |
| A rule and the blocks around it | 20 |
| List items, and an item and its nested list | 6 |
| An item and other blocks inside it | 8 |

A paragraph that is all bold (`**Note**` or `**Note**:`) is spaced as a heading.

## Behavior

The component renders a safe GFM subset: paragraphs, headings, bold, italic,
strikethrough, links, bullet, ordered and task lists, blockquotes, inline code,
fenced code, tables with column alignment, and fenced `diff` blocks. List items
and quotes hold any of these blocks, nested up to 12 levels. A line belongs to
a list item when it is indented by two spaces or more. An underscore inside a
word, as in `snake_case`, is text, and a backslash makes punctuation literal.

Bare `http(s)` URLs and `<https://…>` autolinks are promoted to the same link
nodes as `[label](url)`. Links keep the text's weight and color, with a dimmer
underline (`markdown-link-underline`). Inline code sits in a rounded chip on
`markdown-code-bg`, at 0.875 of the text around it; code that wraps gets a
whole chip on each line. A task item shows a checkbox in the marker column; it
is a state, not a control.

Code blocks and diffs have a header with the language name and a copy button.
A fence with no language has only the button. Lines never wrap: the block
scrolls sideways and fades at its right edge while there is more to see. The
fill is `background-base`, or the raised surface where the document sits on the
app background, unless the syntax preset has its own.

Chat callers should mount it whenever markdown markers exist, including simple
inline code, emphasis, and links. Messages with no markdown markers stay on the
plain native text path.

Streaming callers pass the streaming state through the public API. When
markdown is detected, the text lane always attaches a structure-only
formatted scaffold (OPE-92). Token colors from highlight-core (#872) arrive
later; the renderer must not strip structure to unprocessed plain source.
Finalization may briefly reuse the last streaming document while the colored
document is prepared. Large
finalized code, diff, and inline attributed-string construction must stay off
the UI thread; a temporary uncolored representation is preferable to blocking
scroll or input.

Fenced code blocks remain fully visible on both platforms. The renderer may
defer styling work while content is streaming, but it must not truncate the
source or require a platform-specific expand action to reveal later lines.

Raw HTML is not interpreted. Remote images, arbitrary navigation, network loads,
WebView runtime, and broad JavaScript bridges are not part of the component.
Link taps are owned by native code and only `http`/`https` URLs may leave the
renderer.

Copy and restore actions use the original raw markdown text. A code block's copy
button copies its code; a tap elsewhere on the block opens message actions.

Outgoing messages always render at full height through `OpenCodeOutgoingMessage`;
this component does not expose in-message collapse controls for outgoing
variants.

## Platform Notes

- iOS: implemented with SwiftUI text, stacks, scroll views, and attributed text.
  It consumes `OpenCodeMarkdownCore.parseMarkdownJson` and decodes the shared
  render tree into Swift structs. Message preparation and document caching run
  outside the UI actor; rendering remains SwiftUI-owned. Code blocks render
  their complete source, matching Android. Inline code chips use a
  `TextRenderer`; iOS 17 draws a plain background instead. List markers share one column width
  (sized to the widest marker, trailing-aligned) so item text lines up.
- Android: implemented with Compose text, stacks, scroll views, and attributed
  strings consuming `shared/markdown-core` directly. Large finalized
  attributed strings are prepared on a background dispatcher before Compose
  replaces the temporary plain representation. List marker columns match iOS
  (measure widest marker, end-aligned).

## Previews

- Light: assistant release checklist with a link, inline code, and highlighted
  Kotlin or Swift code.
- Dark: long outgoing review request, rendered through `OpenCodeOutgoingMessage`.
- Default: highlighted TypeScript code, a native table, and a multi-language
  syntax sweep covering Kotlin, Swift, TypeScript, Python, JSON, Shell, and YAML.
- Rich content: blockquote, ordered list, emphasis, link, safe image-alt label,
  and thematic break. Tables share one measured width per column across all
  rows so vertical borders stay aligned, then expand those columns to fill the
  available width when content is narrower than the container.
- Lists: nested and task lists, code in an item, a nested quote, and an aligned
  table.
- Diff: fenced session-chat patch with added and deleted lines.
- Streaming: same content re-rendered through native chat updates.
- Empty: native placeholder remains the caller's responsibility.

## Parity And Divergence

iOS 17 shows inline code on a square background without rounded ends. No other
visual divergence is intended. Track temporary differences on
the GitHub issue.
