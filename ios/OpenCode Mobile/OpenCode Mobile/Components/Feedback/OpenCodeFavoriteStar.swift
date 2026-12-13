import SwiftUI

/// The favorite star (#1278): filled in the interactive text color when saved, an outline in the
/// weak icon color otherwise. Never gold or a warning tone. Lucide's star only comes as an outline,
/// so both states draw the same five-point shape on Lucide's 24 pt grid (1.5 pt round stroke),
/// which keeps them the same size and weight as the icon set. Decorative: the button that holds it
/// carries the label and the selected trait.
struct OpenCodeFavoriteStar: View {
    let isOn: Bool
    var size: CGFloat = 20

    var body: some View {
        let shape = OpenCodeStarShape()
        let stroke = StrokeStyle(lineWidth: 1.5 * size / 24, lineCap: .round, lineJoin: .round)
        ZStack {
            if isOn {
                shape.fill(OpenCodeColors.textInteractiveBase)
                shape.stroke(OpenCodeColors.textInteractiveBase, style: stroke)
            } else {
                shape.stroke(OpenCodeColors.iconWeakBase, style: stroke)
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// A five-point star inside Lucide's 24 × 24 grid: tips on a 10.2 pt radius around (12, 12.4),
/// inner corners on 5.1 pt, like the Lucide `star` outline.
struct OpenCodeStarShape: Shape {
    func path(in rect: CGRect) -> Path {
        let scale = min(rect.width, rect.height) / 24
        let center = CGPoint(x: rect.midX, y: rect.minY + 12.4 * scale)
        let outer = 10.2 * scale
        let inner = 5.1 * scale
        var path = Path()
        for index in 0 ..< 10 {
            let radius = index.isMultiple(of: 2) ? outer : inner
            let angle = -Double.pi / 2 + Double(index) * Double.pi / 5
            let point = CGPoint(x: center.x + radius * cos(angle), y: center.y + radius * sin(angle))
            if index == 0 { path.move(to: point) } else { path.addLine(to: point) }
        }
        path.closeSubpath()
        return path
    }
}

#Preview {
    HStack(spacing: 16) {
        OpenCodeFavoriteStar(isOn: true)
        OpenCodeFavoriteStar(isOn: false)
        OpenCodeIconImage(icon: .star, size: 20)
    }
    .padding()
    .openCodeTheme()
}
