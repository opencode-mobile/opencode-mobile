import UIKit

/// Pictures the playground draws on the device instead of shipping them: made-up storefront
/// screenshots, phone screens, a design mockup and a chart. A scenario names one with a
/// `playground-picture:` placeholder as a file's data URL (`PlaygroundContent.picture`); the
/// playground repositories swap in the drawn PNG (`paint`) before Session Chat sees it, so the
/// scenarios stay plain data and the app bundle carries no images.
nonisolated enum PlaygroundPicture: String, CaseIterable {
    case storefrontLight = "storefront-light"
    case storefrontDark = "storefront-dark"
    case phoneLight = "phone-light"
    case phoneDark = "phone-dark"
    case mockup
    case chart

    static let scheme = "playground-picture:"

    /// Pixel size; a screenshot is wide, a phone screen tall.
    var size: CGSize {
        switch self {
        case .storefrontLight, .storefrontDark: CGSize(width: 1280, height: 800)
        case .phoneLight, .phoneDark: CGSize(width: 390, height: 844)
        case .mockup: CGSize(width: 960, height: 600)
        case .chart: CGSize(width: 960, height: 540)
        }
    }

    var isDark: Bool { self == .storefrontDark || self == .phoneDark }

    /// `playground-picture:storefront-dark:2`; `seed` picks the accent colour and the layout details.
    func placeholder(seed: Int) -> String { "\(Self.scheme)\(rawValue):\(seed)" }

    /// The picture and seed a placeholder names; nil for any other data URL.
    static func parse(_ dataURL: String) -> (PlaygroundPicture, Int)? {
        guard dataURL.hasPrefix(scheme) else { return nil }
        let fields = dataURL.dropFirst(scheme.count).split(separator: ":")
        guard fields.count == 2, let picture = PlaygroundPicture(rawValue: String(fields[0])), let seed = Int(fields[1]) else {
            return nil
        }
        return (picture, seed)
    }
}

enum PlaygroundPictures {
    /// Drawn PNGs by placeholder; a scenario draws each picture once a playground visit.
    private static var cache: [String: String] = [:]

    /// `messages` with every picture placeholder, in files and tool images, replaced by its PNG.
    static func paint(_ messages: [Message]) -> [Message] {
        guard messages.contains(where: { hasPlaceholder($0) }) else { return messages }
        return messages.map { message in
            guard hasPlaceholder(message) else { return message }
            return message.replacing(text: message.text, parts: message.parts.map { part in
                switch part {
                case let .file(file): .file(paint(file))
                case let .tool(tool) where !tool.images.isEmpty: .tool(tool.withImages(tool.images.map { paint($0) }))
                default: part
                }
            })
        }
    }

    static func paint(_ file: FilePart) -> FilePart {
        guard let (picture, seed) = PlaygroundPicture.parse(file.dataURL) else { return file }
        return FilePart(id: file.id, filename: file.filename, mime: "image/png", kind: .image, dataURL: dataURL(picture, seed: seed))
    }

    /// Forgets the drawn pictures; the playground calls it when it closes.
    static func clear() { cache.removeAll() }

    nonisolated private static func hasPlaceholder(_ message: Message) -> Bool {
        message.parts.contains { part in
            switch part {
            case let .file(file): file.dataURL.hasPrefix(PlaygroundPicture.scheme)
            case let .tool(tool): tool.images.contains { $0.dataURL.hasPrefix(PlaygroundPicture.scheme) }
            default: false
            }
        }
    }

    static func dataURL(_ picture: PlaygroundPicture, seed: Int) -> String {
        let key = picture.placeholder(seed: seed)
        if let cached = cache[key] { return cached }
        let png = PlaygroundPictureDrawing(picture: picture, seed: seed).png()
        let url = "data:image/png;base64," + png.base64EncodedString()
        cache[key] = url
        return url
    }
}

/// Draws one picture with flat shapes: bars stand in for text, so nothing reads as a real product.
private struct PlaygroundPictureDrawing {
    let picture: PlaygroundPicture
    let seed: Int

    private static let accents: [UIColor] = [
        UIColor(red: 0.08, green: 0.72, blue: 0.65, alpha: 1),
        UIColor(red: 0.96, green: 0.62, blue: 0.04, alpha: 1),
        UIColor(red: 0.55, green: 0.36, blue: 0.96, alpha: 1),
        UIColor(red: 0.96, green: 0.25, blue: 0.37, alpha: 1),
        UIColor(red: 0.05, green: 0.65, blue: 0.91, alpha: 1),
    ]

    private struct Palette {
        let background: UIColor
        let surface: UIColor
        let border: UIColor
        let strong: UIColor
        let muted: UIColor
    }

    private var palette: Palette {
        picture.isDark
            ? Palette(
                background: UIColor(white: 0.07, alpha: 1),
                surface: UIColor(white: 0.13, alpha: 1),
                border: UIColor(white: 0.22, alpha: 1),
                strong: UIColor(white: 0.92, alpha: 1),
                muted: UIColor(white: 0.42, alpha: 1)
            )
            : Palette(
                background: UIColor(white: 0.97, alpha: 1),
                surface: .white,
                border: UIColor(white: 0.88, alpha: 1),
                strong: UIColor(white: 0.12, alpha: 1),
                muted: UIColor(white: 0.72, alpha: 1)
            )
    }

    private var accent: UIColor { Self.accents[abs(seed) % Self.accents.count] }

    func png() -> Data {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        return UIGraphicsImageRenderer(size: picture.size, format: format).pngData { context in
            let canvas = context.cgContext
            switch picture {
            case .storefrontLight, .storefrontDark: storefront(canvas)
            case .phoneLight, .phoneDark: phone(canvas)
            case .mockup: mockup(canvas)
            case .chart: chart(canvas)
            }
        }
    }

    // MARK: - Pictures

    private func storefront(_ canvas: CGContext) {
        let size = picture.size
        let colors = palette
        fill(canvas, CGRect(origin: .zero, size: size), colors.background)
        // Header: logo, nav, the theme toggle.
        fill(canvas, CGRect(x: 0, y: 0, width: size.width, height: 72), colors.surface)
        fill(canvas, CGRect(x: 0, y: 72, width: size.width, height: 1), colors.border)
        circle(canvas, center: CGPoint(x: 44, y: 36), radius: 14, accent)
        label(canvas, "acme", at: CGPoint(x: 66, y: 22), size: 22, colors.strong)
        for index in 0..<4 {
            bar(canvas, CGRect(x: 360 + CGFloat(index) * 110, y: 30, width: 72, height: 12), colors.muted)
        }
        toggle(canvas, CGRect(x: size.width - 96, y: 22, width: 56, height: 28), on: picture.isDark)
        // Hero.
        let hero = CGRect(x: 32, y: 104, width: size.width - 64, height: 220)
        gradient(canvas, hero, radius: 20, from: accent, to: accent.withAlphaComponent(0.55))
        bar(canvas, CGRect(x: 72, y: 150, width: 420, height: 28), UIColor.white.withAlphaComponent(0.95))
        bar(canvas, CGRect(x: 72, y: 196, width: 300, height: 16), UIColor.white.withAlphaComponent(0.75))
        rounded(canvas, CGRect(x: 72, y: 248, width: 150, height: 44), radius: 22, .white)
        bar(canvas, CGRect(x: 104, y: 264, width: 86, height: 12), accent)
        // Product grid.
        let columns = 4
        let gap: CGFloat = 24
        let top: CGFloat = 356
        let width = (size.width - 64 - gap * CGFloat(columns - 1)) / CGFloat(columns)
        var random = SeededRandom(seed)
        for index in 0..<columns {
            let card = CGRect(x: 32 + CGFloat(index) * (width + gap), y: top, width: width, height: size.height - top - 32)
            rounded(canvas, card, radius: 16, colors.surface, stroke: colors.border)
            let tint = Self.accents[(abs(seed) + index + 1) % Self.accents.count].withAlphaComponent(picture.isDark ? 0.45 : 0.3)
            rounded(canvas, CGRect(x: card.minX + 16, y: card.minY + 16, width: card.width - 32, height: card.height * 0.55), radius: 12, tint)
            bar(canvas, CGRect(x: card.minX + 16, y: card.minY + card.height * 0.55 + 36, width: (card.width - 32) * random.unit(0.5, 0.9), height: 14), colors.strong)
            bar(canvas, CGRect(x: card.minX + 16, y: card.minY + card.height * 0.55 + 62, width: (card.width - 32) * random.unit(0.3, 0.6), height: 12), colors.muted)
            bar(canvas, CGRect(x: card.minX + 16, y: card.maxY - 40, width: 64, height: 16), accent)
        }
    }

    private func phone(_ canvas: CGContext) {
        let size = picture.size
        let colors = palette
        fill(canvas, CGRect(origin: .zero, size: size), colors.background)
        // Status bar and a title bar with the toggle.
        bar(canvas, CGRect(x: 28, y: 18, width: 44, height: 12), colors.strong)
        bar(canvas, CGRect(x: size.width - 76, y: 18, width: 48, height: 12), colors.strong)
        label(canvas, "acme", at: CGPoint(x: 24, y: 56), size: 28, colors.strong)
        toggle(canvas, CGRect(x: size.width - 80, y: 62, width: 56, height: 28), on: picture.isDark)
        // Product photo, title, price and the card form below.
        gradient(canvas, CGRect(x: 24, y: 120, width: size.width - 48, height: 280), radius: 24, from: accent, to: accent.withAlphaComponent(0.4))
        circle(canvas, center: CGPoint(x: size.width / 2, y: 260), radius: 64, UIColor.white.withAlphaComponent(0.35))
        bar(canvas, CGRect(x: 24, y: 424, width: 240, height: 22), colors.strong)
        bar(canvas, CGRect(x: 24, y: 458, width: 120, height: 16), accent)
        var y: CGFloat = 500
        for index in 0..<3 {
            rounded(canvas, CGRect(x: 24, y: y, width: size.width - 48, height: 56), radius: 12, colors.surface, stroke: colors.border)
            bar(canvas, CGRect(x: 40, y: y + 22, width: [180, 120, 90][index], height: 12), colors.muted)
            y += 68
        }
        rounded(canvas, CGRect(x: 24, y: size.height - 104, width: size.width - 48, height: 56), radius: 28, accent)
        bar(canvas, CGRect(x: size.width / 2 - 50, y: size.height - 82, width: 100, height: 12), .white)
    }

    private func mockup(_ canvas: CGContext) {
        let size = picture.size
        fill(canvas, CGRect(origin: .zero, size: size), UIColor(white: 0.93, alpha: 1))
        // Two header variants, light over dark, with the toggle called out.
        for (index, dark) in [false, true].enumerated() {
            let frame = CGRect(x: 60, y: 70 + CGFloat(index) * 250, width: size.width - 120, height: 190)
            let surface = dark ? UIColor(white: 0.12, alpha: 1) : .white
            let strong = dark ? UIColor(white: 0.92, alpha: 1) : UIColor(white: 0.12, alpha: 1)
            rounded(canvas, frame, radius: 18, surface, stroke: UIColor(white: 0.8, alpha: 1))
            circle(canvas, center: CGPoint(x: frame.minX + 48, y: frame.midY), radius: 18, accent)
            label(canvas, dark ? "Dark" : "Light", at: CGPoint(x: frame.minX + 80, y: frame.midY - 16), size: 26, strong)
            for item in 0..<3 {
                bar(canvas, CGRect(x: frame.minX + 260 + CGFloat(item) * 100, y: frame.midY - 6, width: 70, height: 12), strong.withAlphaComponent(0.35))
            }
            let toggleFrame = CGRect(x: frame.maxX - 120, y: frame.midY - 20, width: 80, height: 40)
            toggle(canvas, toggleFrame, on: dark)
            canvas.setStrokeColor(accent.cgColor)
            canvas.setLineWidth(3)
            canvas.setLineDash(phase: 0, lengths: [8, 6])
            canvas.stroke(toggleFrame.insetBy(dx: -14, dy: -14))
            canvas.setLineDash(phase: 0, lengths: [])
        }
        label(canvas, "Header · theme toggle", at: CGPoint(x: 60, y: 24), size: 22, UIColor(white: 0.35, alpha: 1))
    }

    private func chart(_ canvas: CGContext) {
        let size = picture.size
        let colors = palette
        fill(canvas, CGRect(origin: .zero, size: size), colors.surface)
        label(canvas, "CSS per page (kB)", at: CGPoint(x: 48, y: 28), size: 24, colors.strong)
        let plot = CGRect(x: 72, y: 96, width: size.width - 120, height: size.height - 160)
        for line in 0...4 {
            let y = plot.minY + plot.height * CGFloat(line) / 4
            fill(canvas, CGRect(x: plot.minX, y: y, width: plot.width, height: 1), colors.border)
        }
        var random = SeededRandom(seed)
        let groups = 8
        let slot = plot.width / CGFloat(groups)
        let before = UIColor(white: 0.62, alpha: 1)
        for group in 0..<groups {
            let old = random.unit(0.45, 0.95)
            let new = old * random.unit(0.55, 0.85)
            let x = plot.minX + CGFloat(group) * slot + slot * 0.18
            let barWidth = slot * 0.3
            rounded(canvas, CGRect(x: x, y: plot.maxY - plot.height * old, width: barWidth, height: plot.height * old), radius: 6, before)
            rounded(canvas, CGRect(x: x + barWidth + 6, y: plot.maxY - plot.height * new, width: barWidth, height: plot.height * new), radius: 6, accent)
        }
        rounded(canvas, CGRect(x: size.width - 260, y: 34, width: 18, height: 18), radius: 4, before)
        label(canvas, "before", at: CGPoint(x: size.width - 234, y: 30), size: 18, colors.strong)
        rounded(canvas, CGRect(x: size.width - 150, y: 34, width: 18, height: 18), radius: 4, accent)
        label(canvas, "after", at: CGPoint(x: size.width - 124, y: 30), size: 18, colors.strong)
    }

    // MARK: - Shapes

    private func fill(_ canvas: CGContext, _ rect: CGRect, _ color: UIColor) {
        canvas.setFillColor(color.cgColor)
        canvas.fill(rect)
    }

    private func rounded(_ canvas: CGContext, _ rect: CGRect, radius: CGFloat, _ color: UIColor, stroke: UIColor? = nil) {
        let path = UIBezierPath(roundedRect: rect, cornerRadius: radius)
        canvas.setFillColor(color.cgColor)
        canvas.addPath(path.cgPath)
        canvas.fillPath()
        if let stroke {
            canvas.setStrokeColor(stroke.cgColor)
            canvas.setLineWidth(2)
            canvas.addPath(path.cgPath)
            canvas.strokePath()
        }
    }

    /// A text stand-in: a fully rounded bar.
    private func bar(_ canvas: CGContext, _ rect: CGRect, _ color: UIColor) {
        rounded(canvas, rect, radius: rect.height / 2, color)
    }

    private func circle(_ canvas: CGContext, center: CGPoint, radius: CGFloat, _ color: UIColor) {
        canvas.setFillColor(color.cgColor)
        canvas.fillEllipse(in: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2))
    }

    private func toggle(_ canvas: CGContext, _ rect: CGRect, on: Bool) {
        rounded(canvas, rect, radius: rect.height / 2, on ? accent : UIColor(white: 0.8, alpha: 1))
        let knob = rect.height / 2 - 3
        circle(canvas, center: CGPoint(x: on ? rect.maxX - knob - 3 : rect.minX + knob + 3, y: rect.midY), radius: knob, .white)
    }

    private func gradient(_ canvas: CGContext, _ rect: CGRect, radius: CGFloat, from: UIColor, to: UIColor) {
        canvas.saveGState()
        canvas.addPath(UIBezierPath(roundedRect: rect, cornerRadius: radius).cgPath)
        canvas.clip()
        let colors = [from.cgColor, to.cgColor] as CFArray
        if let gradient = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0, 1]) {
            canvas.drawLinearGradient(gradient, start: CGPoint(x: rect.minX, y: rect.minY), end: CGPoint(x: rect.maxX, y: rect.maxY), options: [])
        }
        canvas.restoreGState()
    }

    private func label(_ canvas: CGContext, _ text: String, at point: CGPoint, size: CGFloat, _ color: UIColor) {
        UIGraphicsPushContext(canvas)
        (text as NSString).draw(at: point, withAttributes: [
            .font: UIFont.systemFont(ofSize: size, weight: .bold),
            .foregroundColor: color,
        ])
        UIGraphicsPopContext()
    }
}

/// A small deterministic generator, so a seed draws the same picture every time.
private struct SeededRandom {
    private var state: UInt64

    init(_ seed: Int) { state = UInt64(truncatingIfNeeded: seed &* 2_654_435_761 &+ 97) }

    /// A value between `low` and `high`.
    mutating func unit(_ low: CGFloat, _ high: CGFloat) -> CGFloat {
        state = state &* 6_364_136_223_846_793_005 &+ 1_442_695_040_888_963_407
        let fraction = CGFloat((state >> 33) % 10_000) / 10_000
        return low + (high - low) * fraction
    }
}
