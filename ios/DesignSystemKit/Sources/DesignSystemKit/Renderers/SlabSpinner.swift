import SwiftUI

/// `slab.spinner`: four square blocks, one solid at a time and the rest faint, stepping around a 2 by 2 grid.
struct SlabSpinner: View {
    let configuration: DSSpinnerConfiguration

    private static let faint = 0.25

    var body: some View {
        let gap = configuration.size / 8
        let block = (configuration.size - gap) / 2
        DSPhase(period: configuration.period) { phase in
            let step = Int(phase * 4) % 4
            VStack(spacing: gap) {
                HStack(spacing: gap) {
                    square(block, isOn: step == 0)
                    square(block, isOn: step == 1)
                }
                HStack(spacing: gap) {
                    square(block, isOn: step == 3)
                    square(block, isOn: step == 2)
                }
            }
        }
    }

    private func square(_ side: CGFloat, isOn: Bool) -> some View {
        Rectangle()
            .fill(configuration.color.opacity(isOn ? 1 : Self.faint))
            .frame(width: side, height: side)
    }
}
