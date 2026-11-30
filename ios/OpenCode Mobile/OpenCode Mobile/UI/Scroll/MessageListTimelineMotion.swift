import Foundation

/// Timeline motion: while the list follows the end, growth glides instead of jumping a line
/// at a time, and rows that arrive while the thread is open fade and rise into place.
enum MessageListTimelineMotion {
    /// Time constant of the follow glide. Each frame closes `1 - e^(-dt/τ)` of the remaining
    /// distance, so a new batch mid-glide just moves the target and the motion stays continuous.
    static let followGlideTimeConstant: CFTimeInterval = 0.075
    /// Farther than this (in viewport heights) still snaps: a long jump is not worth animating.
    static let followGlideMaxViewports: CGFloat = 1.5

    static let arrivalDuration: TimeInterval = 0.26
    static let arrivalRise: CGFloat = 12

    // Prototype A/B switches, from launch arguments:
    // `-OPENCODE_MOTION_GLIDE 0` / `-OPENCODE_MOTION_ARRIVAL 0`.
    static let followGlideEnabled = UserDefaults.standard.object(forKey: "OPENCODE_MOTION_GLIDE") as? String != "0"
    static let arrivalEnabled = UserDefaults.standard.object(forKey: "OPENCODE_MOTION_ARRIVAL") as? String != "0"
}
