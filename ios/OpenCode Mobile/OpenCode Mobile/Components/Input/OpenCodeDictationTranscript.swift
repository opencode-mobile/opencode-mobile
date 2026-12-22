import SwiftUI

/// The dictation's text as one flowing paragraph. Each recording is a run inside it; in Review
/// a tap on a run selects that recording, and the selected run is drawn inverted. Highlights
/// and taps come from the text's own line layout, so the recordings flow as one paragraph.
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
    var selectedID: Int?
    var live: Live?
    /// Review: recordings are buttons.
    var interactive: Bool
    var maxHeight: CGFloat
    var minHeight: CGFloat = 0
    var onSelect: (Int) -> Void = { _ in }

    @Environment(\.openCodeTextScale) private var textScale
    @State private var contentHeight: CGFloat = 0

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                transcriptText
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, Self.runPadding.width)
                    .padding(.vertical, Self.runPadding.height)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { contentHeight = $0 }
            }
            .scrollIndicators(.hidden)
            .scrollBounceBehavior(.basedOnSize)
            .frame(height: min(max(contentHeight, minHeight), maxHeight))
            // Overflowing text fades at the edges instead of showing a clipped sliver of a line.
            .mask {
                if contentHeight > maxHeight {
                    VStack(spacing: 0) {
                        LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                            .frame(height: Self.edgeFade)
                        Color.black
                        LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom)
                            .frame(height: Self.edgeFade)
                    }
                } else {
                    Color.black
                }
            }
            .onChange(of: selectedID) { _, selected in
                guard let selected else { return }
                scroll(proxy, to: AnchorID.recording(selected))
            }
            .onChange(of: recordings.map(\.id)) { previous, ids in
                // Keep the new or re-recorded text in view.
                if let added = ids.first(where: { !previous.contains($0) }) {
                    scroll(proxy, to: AnchorID.recording(added))
                }
            }
            .onChange(of: live) { _, live in
                guard live != nil else { return }
                scroll(proxy, to: AnchorID.live)
            }
        }
        .accessibilityRepresentation { accessibilityContent }
    }

    // MARK: - Text

    private var pieces: [OpenCodeDictationTranscriptPiece] {
        OpenCodeDictationTranscriptPiece.pieces(recordings: recordings, live: live)
    }

    private var transcriptText: some View {
        let pieces = pieces
        let ranges = OpenCodeDictationTranscriptPiece.recordingRanges(pieces)
        return pieces.enumerated().reduce(Text(verbatim: "")) { text, entry in
            let (index, piece) = entry
            let separator = index == 0 ? Text(verbatim: "") : Text(verbatim: " ")
            return text + separator + styled(piece)
        }
        .font(OpenCodeTypography.Style.title.font(scale: textScale).weight(.semibold))
        .lineSpacing(Self.lineSpacing * textScale)
        .fixedSize(horizontal: false, vertical: true)
        .backgroundPreferenceValue(Text.LayoutKey.self) { layouts in
            GeometryReader { geometry in
                highlights(OpenCodeDictationTranscriptLayout.rects(layouts, geometry: geometry, ranges: ranges))
            }
        }
        .overlayPreferenceValue(Text.LayoutKey.self) { layouts in
            GeometryReader { geometry in
                let rects = OpenCodeDictationTranscriptLayout.rects(layouts, geometry: geometry, ranges: ranges)
                ZStack(alignment: .topLeading) {
                    scrollAnchors(rects)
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
                    + Text(verbatim: Self.listeningLabel).fontWeight(.regular).foregroundStyle(OpenCodeColors.textWeaker)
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

    private func scrollAnchors(_ rects: [Int: [CGRect]]) -> some View {
        ForEach(Array(rects.keys).sorted(), id: \.self) { id in
            let bounds = (rects[id] ?? []).reduce(CGRect.null) { $0.union($1) }
            Color.clear
                .frame(width: max(bounds.width, 1), height: max(bounds.height, 1))
                .offset(x: bounds.minX, y: bounds.minY)
                .id(id == OpenCodeDictationTranscriptPiece.liveRangeID ? AnchorID.live : AnchorID.recording(id))
                .allowsHitTesting(false)
        }
    }

    private func scroll(_ proxy: ScrollViewProxy, to anchor: AnchorID) {
        // After this pass lays the new text out, so the anchor is where the text is.
        DispatchQueue.main.async {
            withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(anchor) }
        }
    }

    // MARK: - Accessibility

    @ViewBuilder
    private var accessibilityContent: some View {
        VStack {
            ForEach(Array(pieces.enumerated()), id: \.offset) { _, piece in
                switch piece.kind {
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

    private enum AnchorID: Hashable {
        case recording(Int)
        case live
    }

    private static func padded(_ rect: CGRect) -> CGRect {
        rect.insetBy(dx: -runPadding.width, dy: -runPadding.height)
    }

    private static var listeningLabel: String {
        String(localized: "dictation.listening_placeholder", defaultValue: "Listening…")
    }
    private static let runPadding = CGSize(width: 2, height: 1)
    private static let edgeFade: CGFloat = 14
    private static let lineSpacing: CGFloat = 3
}

/// One run of the transcript: a recording, or the take being recorded.
struct OpenCodeDictationTranscriptPiece: Equatable {
    enum Kind: Equatable {
        case recording(id: Int, text: String)
        case live(committed: String, volatile: String, listening: Bool)
    }

    let kind: Kind

    /// The run exactly as drawn, so its length matches the layout's.
    var text: String {
        switch kind {
        case let .recording(_, text):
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

    /// Recordings in order, with the take in place of the one it replaces, or at the end.
    static func pieces(
        recordings: [OpenCodeDictationCardRecording],
        live: OpenCodeDictationTranscript.Live?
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
        return pieces
    }

    /// Each piece's UTF-16 range in the joined text (one space between pieces), which is how
    /// the text layout counts characters. The live take uses `liveRangeID`.
    static func recordingRanges(_ pieces: [OpenCodeDictationTranscriptPiece]) -> [(id: Int, range: Range<Int>)] {
        var offset = 0
        var ranges: [(id: Int, range: Range<Int>)] = []
        for (index, piece) in pieces.enumerated() {
            if index > 0 { offset += 1 }
            let length = piece.text.utf16.count
            switch piece.kind {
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
    static func rects(
        _ layouts: [Text.LayoutKey.AnchoredLayout],
        geometry: GeometryProxy,
        ranges: [(id: Int, range: Range<Int>)]
    ) -> [Int: [CGRect]] {
        var result: [Int: [CGRect]] = [:]
        for anchored in layouts {
            let origin = geometry[anchored.origin]
            var first: Text.Layout.CharacterIndex?
            for line in anchored.layout {
                var lineRects: [Int: CGRect] = [:]
                for run in line {
                    for slice in run {
                        guard let index = slice.characterIndices.first else { continue }
                        let start = first ?? index
                        first = start
                        let offset = start.distance(to: index)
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

    /// The recording under `point`; the live take is never one.
    static func hit(_ rects: [Int: [CGRect]], at point: CGPoint) -> Int? {
        let slop: CGFloat = 4
        return rects.first { id, boxes in
            id != OpenCodeDictationTranscriptPiece.liveRangeID
                && boxes.contains { $0.insetBy(dx: -slop, dy: -slop).contains(point) }
        }?.key
    }
}
