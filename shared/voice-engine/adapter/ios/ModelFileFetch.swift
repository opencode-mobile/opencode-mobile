import CryptoKit
import Foundation

/// Why a model file couldn't be fetched. The app maps these to its own copy.
public enum ModelFetchError: Error, Equatable, Sendable {
    /// The server answered 401, 403 or 404: the repo or file is gone or gated.
    case notFound
    /// Another HTTP status.
    case server(Int)
    /// The file arrived but its bytes don't match the hash Hugging Face lists.
    case verificationFailed
    /// The only network is one that charges for data and mobile data wasn't allowed.
    case expensiveNetwork
}

/// Downloads one file into `<file>.partial`, carrying on from what is already there with an HTTP `Range`, then checks
/// it against its hash and moves it into place. Cancelling the calling task stops it and keeps the partial file.
enum ModelFileFetch {
    /// Fetches `file` of `repo` into `folder` unless it is already there. `progress` gets the bytes of this file on
    /// the phone, and is also the sign that something arrived. `protocolClasses` replaces the request's URL
    /// protocols (tests stub the network with it); the session is otherwise ephemeral, so nothing is cached.
    static func fetch(
        _ file: SpeechModelFile,
        repo: String,
        revision: String,
        into folder: URL,
        allowsExpensiveNetwork: Bool,
        protocolClasses: [AnyClass]? = nil,
        progress: @escaping @Sendable (Int64) -> Void
    ) async throws {
        let target = folder.appending(path: file.path)
        if FileManager.default.fileExists(atPath: target.path) { return }
        let partial = target.appendingPathExtension("partial")
        try FileManager.default.createDirectory(at: partial.deletingLastPathComponent(), withIntermediateDirectories: true)
        if !FileManager.default.fileExists(atPath: partial.path) {
            FileManager.default.createFile(atPath: partial.path, contents: nil)
        }
        var had = (try? FileManager.default.attributesOfItem(atPath: partial.path)[.size] as? NSNumber)?.int64Value ?? 0
        if had > file.size {
            // Left by another file or revision: start it over.
            try FileManager.default.removeItem(at: partial)
            FileManager.default.createFile(atPath: partial.path, contents: nil)
            had = 0
        }
        if had < file.size {
            let url = HuggingFaceAPI.fileURL(repo: repo, revision: revision, path: file.path)
            try await Stream.run(
                url: url,
                into: partial,
                allowsExpensiveNetwork: allowsExpensiveNetwork,
                protocolClasses: protocolClasses,
                progress: progress
            )
        }
        let matches = try await Task.detached(priority: .utility) { try verify(partial, against: file) }.value
        guard matches else {
            try? FileManager.default.removeItem(at: partial)
            throw ModelFetchError.verificationFailed
        }
        try? FileManager.default.removeItem(at: target)
        try FileManager.default.moveItem(at: partial, to: target)
    }

    /// True when the file at `url` has `file`'s size and hash, under `SpeechModelFile.isVerifiable`'s rule: SHA-256
    /// where Hugging Face lists one, the git blob SHA-1 only for a small file kept in git.
    static func verify(_ url: URL, against file: SpeechModelFile) throws -> Bool {
        guard file.isVerifiable else { return false }
        let handle = try FileHandle(forReadingFrom: url)
        defer { try? handle.close() }
        let size = try handle.seekToEnd()
        guard Int64(size) == file.size else { return false }
        try handle.seek(toOffset: 0)
        if let expected = file.sha256 {
            var hash = SHA256()
            try read(handle) { hash.update(data: $0) }
            return hex(hash.finalize()) == expected.lowercased()
        }
        if let expected = file.gitBlobID {
            var hash = Insecure.SHA1()
            hash.update(data: Data("blob \(file.size)\0".utf8))
            try read(handle) { hash.update(data: $0) }
            return hex(hash.finalize()) == expected.lowercased()
        }
        return false
    }

    private static func read(_ handle: FileHandle, _ chunk: (Data) -> Void) throws {
        while let data = try handle.read(upToCount: 4 << 20), !data.isEmpty {
            chunk(data)
        }
    }

    private static func hex<D: Sequence>(_ digest: D) -> String where D.Element == UInt8 {
        digest.map { String(format: "%02x", $0) }.joined()
    }

    /// One HTTP request streamed into the partial file.
    private final class Stream: NSObject, URLSessionDataDelegate, @unchecked Sendable {
        private let handle: FileHandle
        private let progress: @Sendable (Int64) -> Void
        private let lock = NSLock()
        private var written: Int64
        private var continuation: CheckedContinuation<Void, any Error>?
        private var failure: (any Error)?

        private init(handle: FileHandle, written: Int64, progress: @escaping @Sendable (Int64) -> Void) {
            self.handle = handle
            self.written = written
            self.progress = progress
        }

        static func run(
            url: URL,
            into partial: URL,
            allowsExpensiveNetwork: Bool,
            protocolClasses: [AnyClass]?,
            progress: @escaping @Sendable (Int64) -> Void
        ) async throws {
            let handle = try FileHandle(forWritingTo: partial)
            defer { try? handle.close() }
            let start = try handle.seekToEnd()
            let stream = Stream(handle: handle, written: Int64(start), progress: progress)
            let configuration = URLSessionConfiguration.ephemeral
            configuration.allowsExpensiveNetworkAccess = allowsExpensiveNetwork
            configuration.timeoutIntervalForRequest = 60
            configuration.httpAdditionalHeaders = ["User-Agent": "VoiceEngineKit"]
            if let protocolClasses { configuration.protocolClasses = protocolClasses }
            let queue = OperationQueue()
            queue.maxConcurrentOperationCount = 1
            let session = URLSession(configuration: configuration, delegate: stream, delegateQueue: queue)
            defer { session.finishTasksAndInvalidate() }
            var request = URLRequest(url: url)
            if start > 0 { request.setValue("bytes=\(start)-", forHTTPHeaderField: "Range") }
            let task = session.dataTask(with: request)
            try await withTaskCancellationHandler {
                try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, any Error>) in
                    stream.lock.withLock { stream.continuation = continuation }
                    task.resume()
                }
            } onCancel: {
                task.cancel()
            }
        }

        func urlSession(
            _ session: URLSession,
            dataTask: URLSessionDataTask,
            didReceive response: URLResponse,
            completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
        ) {
            let status = (response as? HTTPURLResponse)?.statusCode ?? 0
            switch status {
            case 206:
                completionHandler(.allow)
            case 200:
                // The server sent the whole file: start the partial file over.
                do {
                    try handle.truncate(atOffset: 0)
                    lock.withLock { written = 0 }
                    completionHandler(.allow)
                } catch {
                    lock.withLock { failure = error }
                    completionHandler(.cancel)
                }
            default:
                lock.withLock { failure = [401, 403, 404].contains(status) ? ModelFetchError.notFound : ModelFetchError.server(status) }
                completionHandler(.cancel)
            }
        }

        func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
            do {
                try handle.write(contentsOf: data)
                let total = lock.withLock {
                    written += Int64(data.count)
                    return written
                }
                progress(total)
            } catch {
                lock.withLock { failure = error }
                dataTask.cancel()
            }
        }

        func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: (any Error)?) {
            let (continuation, failure) = lock.withLock {
                let pending = (self.continuation, self.failure)
                self.continuation = nil
                return pending
            }
            if let failure {
                continuation?.resume(throwing: failure)
            } else if let error = error as? URLError {
                if error.code == .cancelled {
                    continuation?.resume(throwing: CancellationError())
                } else if error.networkUnavailableReason == .expensive {
                    continuation?.resume(throwing: ModelFetchError.expensiveNetwork)
                } else {
                    continuation?.resume(throwing: error)
                }
            } else if let error {
                continuation?.resume(throwing: error)
            } else {
                continuation?.resume()
            }
        }
    }
}
