import Observation

/// What was done on one copy of the specimens: text typed, switches turned, things opened.
///
/// It lives outside the views, so Compare can show it in two styles.
@MainActor
public final class SpecimenStore {
    @Observable
    final class Box {
        var value: Any
        init(_ value: Any) { self.value = value }
    }

    private var boxes: [String: Box] = [:]
    /// The side of Compare that the last change was made on. The other one follows it at once.
    public private(set) var hand: Int?

    public init() {}

    /// The value of the control at `place`, which starts as `initial`.
    public func value<Value>(at place: String, initial: Value) -> Value {
        if let box = boxes[place], let value = box.value as? Value { return value }
        let box = Box(initial)
        boxes[place] = box
        // Read through the box, so the view that asked hears of the next change.
        return box.value as? Value ?? initial
    }

    public func set(_ value: some Any, at place: String, by hand: Int? = nil) {
        self.hand = hand
        if let box = boxes[place] { box.value = value } else { boxes[place] = Box(value) }
    }
}
