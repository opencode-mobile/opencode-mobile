import Observation

/// What was done on one copy of the specimens: text typed, switches turned, things opened.
///
/// It lives outside the views, so Compare can show it in another style and take a copy of it.
@MainActor
public final class SpecimenStore {
    @Observable
    final class Box {
        var value: Any
        init(_ value: Any) { self.value = value }
    }

    private var boxes: [String: Box] = [:]
    /// Whether anything was done here since it was made.
    public private(set) var isEdited = false

    public init() {}

    /// The value of the control at `place`, which starts as `initial`.
    public func value<Value>(at place: String, initial: Value) -> Value {
        if let box = boxes[place], let value = box.value as? Value { return value }
        let box = Box(initial)
        boxes[place] = box
        // Read through the box, so the view that asked hears of the next change.
        return box.value as? Value ?? initial
    }

    public func set(_ value: some Any, at place: String) {
        isEdited = true
        if let box = boxes[place] { box.value = value } else { boxes[place] = Box(value) }
    }

    /// The same values, which go their own way from here on.
    func copy() -> SpecimenStore {
        let copy = SpecimenStore()
        copy.boxes = boxes.mapValues { Box($0.value) }
        return copy
    }
}
