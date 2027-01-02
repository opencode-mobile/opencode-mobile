import SwiftUI

/// The dictation's text as one flowing paragraph. Each recording is a run inside it; in Review
/// a tap on a run selects that recording, and the selected run is drawn inverted. Highlights
/// and taps come from the text's own line layout, so the recordings flow as one paragraph. The
/// prompt's own text is dimmed around them, as it will read once they are inserted.
struct OpenCodeDictationTranscript: View {
    /// The take being recorded, shown in place of the recording it re-records, or at the end.
    struct Live: Equatable {
        var replacesID: Int?
        var committed: String
        var volatile: String
        /// "Listening…" after the text; hidden while transcribing.
        var listening: Bool
    }

    let recordings: [OpenCodeDictationCardRecording]
    var draftBefore = ""
    var draftAfter = ""
    var selectedID: Int?
    var live: Live?
    /// Review: recordings are buttons.
    var interactive: Bool
    var maxHeight: CGFloat
    var onSelect: (Int) -> Void = { _ in }

    @Environment(\.openCodeTextScale) private var textScale
    @State private var contentHeight: CGFloat = 0
    @State private var fadesTop = false
    @State private var fadesBottom = false
    @State private var tracker = FollowTracker()

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                transcriptText
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, Self.runPadding.width)
                    .padding(.vertical, Self.runPadding.height)
                    .id(ContentID.text)
                    .onGeometryChange(for: CGRect.self) { $0.frame(in: .named(ContentID.viewport)) } action: { frame in
                        if contentHeight != frame.height { contentHeight = frame.height }
                        tracker.contentHeight = frame.height
                        tracker.offset = -frame.minY
                        scrolledOrResized(proxy)
                    }
            }
            .coordinateSpace(.named(ContentID.viewport))
            .scrollIndicators(.hidden)
            .scrollBounceBehavior(.basedOnSize)
            .frame(height: viewportHeight(contentHeight))
            // Highlights reach past the text; the text itself lines up with the header.
            .padding(.horizontal, -Self.runPadding.width)
            // An edge fades while there is more text past it, instead of showing a clipped sliver of a line.
            .mask {
                if contentHeight > maxHeight {
                    VStack(spacing: 0) {
                        LinearGradient(colors: [fadesTop ? .clear : .black, .black], startPoint: .top, endPoint: .bottom)
                            .frame(height: Self.edgeFade)
                        Color.black
                        LinearGradient(colors: [.black, fadesBottom ? .clear : .black], startPoint: .top, endPoint: .bottom)
                            .frame(height: Self.edgeFade)
                    }
                } else {
                    Color.black
                }
            }
            .onChange(of: selectedID) { _, selected in
                guard let selected else { return }
                reveal(proxy, recording: selected)
            }
            .onChange(of: recordings.map(\.id)) { previous, ids in
                // Keep the new or re-recorded text in view.
                if let added = ids.first(where: { !previous.contains($0) }) {
                    reveal(proxy, recording: added)
                }
            }
            .onChange(of: live != nil) { _, recording in
                tracker.follow = OpenCodeDictationFollow()
                if recording { scrollToLiveEnd(proxy) }
            }
            .onPreferenceChange(RunBoundsKey.self) { bounds in
                MainActor.assumeIsolated {
                    tracker.bounds = bounds
                    scrolledOrResized(proxy)
                }
            }
        }
        .accessibilityRepresentation { accessibilityContent }
    }

    // MARK: - Following

    private func viewportHeight(_ contentHeight: CGFloat) -> CGFloat {
        min(contentHeight, maxHeight)
    }

    /// Runs on every scroll frame, so it writes view state only when a fade turns on or off.
    private func scrolledOrResized(_ proxy: ScrollViewProxy) {
        let viewport = viewportHeight(tracker.contentHeight)
        let below = tracker.contentHeight - viewport - tracker.offset
        if fadesTop != (tracker.offset > Self.fadeSlop) { fadesTop.toggle() }
        if fadesBottom != (below > Self.fadeSlop) { fadesBottom.toggle() }

        guard let liveEnd else { return }
        let needsScroll = tracker.follow.update(
            offset: tracker.offset,
            contentHeight: tracker.contentHeight,
            viewportHeight: viewport,
            liveEnd: liveEnd
        )
        if needsScroll { scrollToLiveEnd(proxy) }
    }

    /// The bottom of the take being recorded: the text's end, or the middle when re-recording.
    private var liveEnd: CGFloat? {
        guard live != nil else { return nil }
        if case .live = pieces.last?.kind { return tracker.contentHeight }
        return tracker.bounds[OpenCodeDictationTranscriptPiece.liveRangeID]?.maxY
    }

    private func scrollToLiveEnd(_ proxy: ScrollViewProxy) {
        // After this pass lays the new text out. The user may have scrolled back by then.
        DispatchQueue.main.async {
            guard tracker.follow.isFollowing, let liveEnd else { return }
            scroll(proxy, to: liveEnd - viewportHeight(tracker.contentHeight))
        }
    }

    /// Scrolls just far enough to show a recording, or to its start when it is taller than the view.
    private func reveal(_ proxy: ScrollViewProxy, recording id: Int) {
        DispatchQueue.main.async {
            guard let bounds = tracker.bounds[id] else { return }
            let viewport = viewportHeight(tracker.contentHeight)
            if bounds.minY < tracker.offset || bounds.height > viewport {
                scroll(proxy, to: bounds.minY)
            } else if bounds.maxY > tracker.offset + viewport {
                scroll(proxy, to: bounds.maxY - viewport)
            }
        }
    }

    /// iOS 17 has no scroll-to-offset. An anchor lines up the same fraction of the text and the
    /// view, so the right fraction of the whole text is an exact offset.
    private func scroll(_ proxy: ScrollViewProxy, to offset: CGFloat) {
        let end = tracker.contentHeight - viewportHeight(tracker.contentHeight)
        guard end > 0 else { return }
        let anchor = UnitPoint(x: 0, y: min(max(offset / end, 0), 1))
        withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(ContentID.text, anchor: anchor) }
    }

    // MARK: - Text

    private var pieces: [OpenCodeDictationTranscriptPiece] {
        OpenCodeDictationTranscriptPiece.pieces(
            recordings: recordings, live: live, draftBefore: draftBefore, draftAfter: draftAfter
        )
    }

    private var transcriptText: some View {
        let pieces = pieces
        let ranges = OpenCodeDictationTranscriptPiece.recordingRanges(pieces)
        let drawn = OpenCodeDictationTranscriptPiece.joined(pieces)
        return pieces.enumerated().reduce(Text(verbatim: "")) { text, entry in
            let (index, piece) = entry
            let separator = Text(verbatim: index == 0 ? "" : piece.separator)
            return text + separator + styled(piece)
        }
        .font(OpenCodeTypography.Style.title.font(scale: textScale).weight(.semibold))
        .lineSpacing(Self.lineSpacing * textScale)
        .fixedSize(horizontal: false, vertical: true)
        .backgroundPreferenceValue(Text.LayoutKey.self) { layouts in
            GeometryReader { geometry in
                highlights(OpenCodeDictationTranscriptLayout.rects(layouts, geometry: geometry, text: drawn, ranges: ranges))
            }
        }
        .overlayPreferenceValue(Text.LayoutKey.self) { layouts in
            GeometryReader { geometry in
                let rects = OpenCodeDictationTranscriptLayout.rects(layouts, geometry: geometry, text: drawn, ranges: ranges)
                ZStack(alignment: .topLeading) {
                    Color.clear.preference(key: RunBoundsKey.self, value: Self.bounds(rects))
                    Color.clear
                        .contentShape(Rectangle())
                        .onTapGesture(coordinateSpace: .local) { location in
                            if let id = OpenCodeDictationTranscriptLayout.hit(rects, at: location) { onSelect(id) }
                        }
                        .allowsHitTesting(interactive)
                }
            }
        }
    }

    private func styled(_ piece: OpenCodeDictationTranscriptPiece) -> Text {
        switch piece.kind {
        case let .draft(text):
            return Text(verbatim: text).foregroundStyle(OpenCodeColors.textWeak)
        case let .recording(id, text):
            return Text(verbatim: text).foregroundStyle(recordingColor(id))
        case let .live(committed, volatile, listening):
            var text = Text(verbatim: committed).foregroundStyle(OpenCodeColors.textStrong)
            if !volatile.isEmpty {
                text = text + Text(verbatim: volatile).foregroundStyle(OpenCodeColors.textBase)
            }
            if listening {
                let gap = committed.isEmpty && volatile.isEmpty ? "" : " "
                text = text + Text(verbatim: gap)
                    + Text(verbatim: Self.listeningLabel).fontWeight(.regular).foregroundStyle(OpenCodeColors.textWeak)
            }
            return text
        }
    }

    private func recordingColor(_ id: Int) -> Color {
        if !interactive { return OpenCodeColors.textWeak }
        guard let selectedID else { return OpenCodeColors.textStrong }
        return selectedID == id ? OpenCodeColors.surfaceBase : OpenCodeColors.textWeak
    }

    @ViewBuilder
    private func highlights(_ rects: [Int: [CGRect]]) -> some View {
        if interactive {
            let marked = Path { path in
                for (id, boxes) in rects where id != OpenCodeDictationTranscriptPiece.liveRangeID {
                    guard selectedID == nil || id == selectedID else { continue }
                    for box in boxes {
                        path.addRoundedRect(in: Self.padded(box), cornerSize: CGSize(width: 4, height: 4))
                    }
                }
            }
            marked.fill(selectedID == nil ? OpenCodeColors.textStrong.opacity(0.09) : OpenCodeColors.textStrong)
                .animation(.easeOut(duration: 0.15), value: selectedID)
        }
    }

    /// Each run's bounds in the scrolled content, which pads the text.
    private static func bounds(_ rects: [Int: [CGRect]]) -> [Int: CGRect] {
        rects.mapValues { boxes in
            boxes.reduce(CGRect.null) { $0.union($1) }.offsetBy(dx: runPadding.width, dy: runPadding.height)
        }
    }

    // MARK: - Accessibility

    @ViewBuilder
    private var accessibilityContent: some View {
        VStack {
            ForEach(Array(pieces.enumerated()), id: \.offset) { _, piece in
                switch piece.kind {
                case let .draft(text):
                    Text(verbatim: text)
                case let .recording(id, text):
                    let position = (recordings.firstIndex { $0.id == id } ?? 0) + 1
                    let label = OpenCodeDictationCardCopy.recordingDescription(
                        position: position, count: recordings.count, text: text
                    )
                    if interactive {
                        Button(label) { onSelect(id) }
                            .accessibilityAddTraits(selectedID == id ? .isSelected : [])
                    } else {
                        Text(verbatim: label)
                    }
                case let .live(committed, volatile, listening):
                    let heard = (committed + volatile).trimmingCharacters(in: .whitespaces)
                    if !heard.isEmpty {
                        Text(verbatim: heard)
                    } else if listening {
                        Text(verbatim: Self.listeningLabel)
                    }
                }
            }
        }
    }

    private nonisolated enum ContentID: Hashable {
        case text
        case viewport
    }

    private struct RunBoundsKey: PreferenceKey {
        static let defaultValue: [Int: CGRect] = [:]
        static func reduce(value: inout [Int: CGRect], nextValue: () -> [Int: CGRect]) {
            value.merge(nextValue()) { $1 }
        }
    }

    /// Scroll positions change every frame; a plain object keeps them from redrawing the text.
    @MainActor
    private final class FollowTracker {
        var follow = OpenCodeDictationFollow()
        var offset: CGFloat = 0
        var contentHeight: CGFloat = 0
        /// Where each recording and the live take lie in the content.
        var bounds: [Int: CGRect] = [:]
    }

    private static func padded(_ rect: CGRect) -> CGRect {
        rect.insetBy(dx: -runPadding.width, dy: -runPadding.height)
    }

    private static var listeningLabel: String {
        String(localized: "dictation.listening_placeholder", defaultValue: "Listening…")
    }
    private static let runPadding = CGSize(width: 2, height: 1)
    private static let edgeFade: CGFloat = 14
    private static let fadeSlop: CGFloat = 2
    private static let lineSpacing: CGFloat = 3
}

/// Whether the transcript keeps the newest words in view while recording. It does until the user
/// scrolls away from them, and again once they scroll back. Android's `DictationFollow` is the
/// same rule.
struct OpenCodeDictationFollow: Equatable {
    private struct Layout: Equatable {
        var contentHeight: CGFloat
        var viewportHeight: CGFloat
        var liveEnd: CGFloat
    }

    /// How far from the newest words still counts as being there.
    static let slop: CGFloat = 8

    private(set) var isFollowing = true
    private var layout: Layout?
    private var distance: CGFloat = 0

    /// Takes the current position and says whether to scroll to the newest words. Only the user
    /// moves away from them while the text stays the same; growing text is never a scroll.
    mutating func update(offset: CGFloat, contentHeight: CGFloat, viewportHeight: CGFloat, liveEnd: CGFloat) -> Bool {
        let end = max(contentHeight - viewportHeight, 0)
        let target = min(max(liveEnd - viewportHeight, 0), end)
        let newDistance = abs(min(max(offset, 0), end) - target)
        let newLayout = Layout(contentHeight: contentHeight, viewportHeight: viewportHeight, liveEnd: liveEnd)
        let layoutChanged = newLayout != layout
        if !layoutChanged {
            if newDistance <= Self.slop {
                isFollowing = true
            } else if newDistance > distance {
                isFollowing = false
            }
        }
        layout = newLayout
        distance = newDistance
        return isFollowing && layoutChanged && newDistance > 0
    }
}

/// One run of the transcript: the prompt's own text, a recording, or the take being recorded.
struct OpenCodeDictationTranscriptPiece: Equatable {
    enum Kind: Equatable {
        case draft(String)
        case recording(id: Int, text: String)
        case live(committed: String, volatile: String, listening: Bool)
    }

    let kind: Kind
    /// Goes between this piece and the one before it.
    var separator = " "

    /// The run exactly as drawn, so its length matches the layout's.
    var text: String {
        switch kind {
        case let .draft(text), let .recording(_, text):
            return text
        case let .live(committed, volatile, listening):
            let heard = committed + volatile
            guard listening else { return heard }
            let label = String(localized: "dictation.listening_placeholder", defaultValue: "Listening…")
            return heard.isEmpty ? label : heard + " " + label
        }
    }

    /// The live take's highlight key; it is never a button.
    static let liveRangeID = -1

    /// Recordings in order, with the take in place of the one it replaces, or at the end, inside
    /// the draft. The draft is joined the way `DictationInsertion` splices the text in.
    static func pieces(
        recordings: [OpenCodeDictationCardRecording],
        live: OpenCodeDictationTranscript.Live?,
        draftBefore: String = "",
        draftAfter: String = ""
    ) -> [OpenCodeDictationTranscriptPiece] {
        var pieces = recordings.map { OpenCodeDictationTranscriptPiece(kind: .recording(id: $0.id, text: $0.text)) }
        if let live {
            let piece = OpenCodeDictationTranscriptPiece(
                kind: .live(committed: live.committed, volatile: live.volatile, listening: live.listening)
            )
            if let replaced = live.replacesID, let index = recordings.firstIndex(where: { $0.id == replaced }) {
                pieces[index] = piece
            } else {
                pieces.append(piece)
            }
        }
        if !draftBefore.isEmpty {
            if !pieces.isEmpty { pieces[0].separator = draftBefore.last?.isWhitespace == true ? "" : " " }
            pieces.insert(OpenCodeDictationTranscriptPiece(kind: .draft(draftBefore)), at: 0)
        }
        if !draftAfter.isEmpty {
            pieces.append(OpenCodeDictationTranscriptPiece(kind: .draft(draftAfter), separator: ""))
        }
        // "I had never Listening…" would read as one sentence, so with nothing heard it takes its own line.
        if pieces.count > 1, case let .live(committed, volatile, true) = pieces.last?.kind,
           (committed + volatile).allSatisfy(\.isWhitespace), pieces[pieces.count - 2].text.last?.isNewline != true {
            pieces[pieces.count - 1].separator = "\n"
        }
        return pieces
    }

    /// The whole transcript exactly as drawn.
    static func joined(_ pieces: [OpenCodeDictationTranscriptPiece]) -> String {
        pieces.enumerated().map { ($0 == 0 ? "" : $1.separator) + $1.text }.joined()
    }

    /// Each recording's UTF-16 range in the joined text, which is how
    /// the text layout counts characters. The live take uses `liveRangeID`.
    static func recordingRanges(_ pieces: [OpenCodeDictationTranscriptPiece]) -> [(id: Int, range: Range<Int>)] {
        var offset = 0
        var ranges: [(id: Int, range: Range<Int>)] = []
        for (index, piece) in pieces.enumerated() {
            if index > 0 { offset += piece.separator.utf16.count }
            let length = piece.text.utf16.count
            switch piece.kind {
            case .draft: break
            case let .recording(id, _): ranges.append((id, offset ..< offset + length))
            case .live: ranges.append((liveRangeID, offset ..< offset + length))
            }
            offset += length
        }
        return ranges
    }
}

/// Where each recording's run lies, line by line, in the laid-out transcript.
enum OpenCodeDictationTranscriptLayout {
    /// `text` is the transcript exactly as drawn; `ranges` count its UTF-16 units.
    static func rects(
        _ layouts: [Text.LayoutKey.AnchoredLayout],
        geometry: GeometryProxy,
        text: String,
        ranges: [(id: Int, range: Range<Int>)]
    ) -> [Int: [CGRect]] {
        let paragraphs = paragraphStarts(text)
        var result: [Int: [CGRect]] = [:]
        for anchored in layouts {
            let origin = geometry[anchored.origin]
            // Character indices start over in every paragraph, and an empty one has none.
            var paragraph = -1
            var first: Text.Layout.CharacterIndex?
            var last: Text.Layout.CharacterIndex?
            for line in anchored.layout {
                let indices = line.flatMap { run in run.compactMap(\.characterIndices.first) }
                guard let lineStart = indices.min(), let lineEnd = indices.max() else {
                    paragraph += 1
                    (first, last) = (nil, nil)
                    continue
                }
                if last.map({ lineStart <= $0 }) ?? true {
                    paragraph += 1
                    first = lineStart
                }
                last = lineEnd
                guard let first, paragraphs.indices.contains(paragraph) else { continue }
                var lineRects: [Int: CGRect] = [:]
                for run in line {
                    for slice in run {
                        guard let index = slice.characterIndices.first else { continue }
                        let offset = paragraphs[paragraph] + first.distance(to: index)
                        guard let id = ranges.first(where: { $0.range.contains(offset) })?.id else { continue }
                        let box = slice.typographicBounds.rect.offsetBy(dx: origin.x, dy: origin.y)
                        lineRects[id] = lineRects[id].map { $0.union(box) } ?? box
                    }
                }
                for (id, box) in lineRects {
                    result[id, default: []].append(box)
                }
            }
        }
        return result
    }

    /// The UTF-16 offset at which each paragraph of `text` starts.
    static func paragraphStarts(_ text: String) -> [Int] {
        let text = text as NSString
        var starts = [0]
        var next = 0
        while next < text.length {
            var contentsEnd = 0
            text.getParagraphStart(nil, end: &next, contentsEnd: &contentsEnd, for: NSRange(location: next, length: 0))
            if contentsEnd < next { starts.append(next) }
        }
        return starts
    }

    /// The recording under `point`; the live take is never one.
    static func hit(_ rects: [Int: [CGRect]], at point: CGPoint) -> Int? {
        let slop: CGFloat = 4
        return rects.first { id, boxes in
            id != OpenCodeDictationTranscriptPiece.liveRangeID
                && boxes.contains { $0.insetBy(dx: -slop, dy: -slop).contains(point) }
        }?.key
    }
}
