import Foundation

@MainActor
protocol QuestionLiveStore: AnyObject, Sendable {
    func observeQuestions(directory: String) -> AsyncStream<[QuestionRequest]>
    /// The pending questions a live observation of `directory` already holds, readable before the first
    /// paint; nil when nothing observes it or nothing has loaded yet.
    func currentQuestions(directory: String) -> [QuestionRequest]?
    func clearCache()
    func invalidate(directory: String?)
}

extension QuestionLiveStore {
    func currentQuestions(directory: String) -> [QuestionRequest]? { nil }

    func invalidate(directory: String?) {}
}
