/// A button of a permission or question prompt.
enum OpenCodePromptAnswer { case deny, always, once, note, dismiss, back, next, submit }

/// Which button sent the answer that is on its way: that one shows the spinner. An answer sent from elsewhere has no button, and then
/// none shows it.
struct OpenCodeSentAnswer {
    /// What is asked now, and whether an answer to it is being sent.
    struct Step: Equatable {
        let place: String
        let isSending: Bool
    }

    private var answer: OpenCodePromptAnswer?

    mutating func send(_ answer: OpenCodePromptAnswer) { self.answer = answer }

    /// The start of sending keeps the button. The end of it, another request and another step do not.
    mutating func move(from previous: Step, to current: Step) {
        if previous.place != current.place || !current.isSending { answer = nil }
    }

    func shows(_ answer: OpenCodePromptAnswer, in step: Step) -> Bool { step.isSending && self.answer == answer }
}
