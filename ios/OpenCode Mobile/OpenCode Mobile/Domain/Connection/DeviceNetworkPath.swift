import Foundation

nonisolated enum DeviceNetworkPathStatus: Equatable, Sendable {
    case ready
    case unavailable
}

protocol DeviceNetworkPath: Sendable {
    var status: DeviceNetworkPathStatus { get }
    /// Low Data Mode: background work such as transcript prefetch stays off.
    var isConstrained: Bool { get }
    func updates() -> AsyncStream<DeviceNetworkPathStatus>
    func waitUntilReady() async
}

extension DeviceNetworkPath {
    var isConstrained: Bool { false }
}

struct ReadyDeviceNetworkPath: DeviceNetworkPath {
    var status: DeviceNetworkPathStatus { .ready }

    func updates() -> AsyncStream<DeviceNetworkPathStatus> {
        AsyncStream { continuation in
            continuation.yield(.ready)
            continuation.finish()
        }
    }

    func waitUntilReady() async {}
}
