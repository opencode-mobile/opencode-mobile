import Foundation

/// Where registering, unregistering and the Notifications setting's server checks go (#1176): the
/// saved address that answers now, chosen the same way as for replies and reconcile
/// (`ServerAddressProbe.betterAddress`: Tailscale first, credentials to one host only). Nothing is
/// stored; the active connection keeps its own address.
///
/// Unlike `PushReplyAddress`, the protocol is detected rather than assumed, since the setting
/// tells a v1 server apart.
enum PushRegistrationAddress {
    /// Nil when the profile's stored address is not a URL.
    static func connection(for profile: ConnectionProfile, probing: any ConnectionProbing) async -> ServerConnection? {
        if ConnectionProfileIdentity.normalizedAddressList(profile.serverURLs).count > 1,
           let better = await ServerAddressProbe.betterAddress(for: profile, probing: probing) {
            var target = profile
            target.baseURL = better.baseURL
            return ServerConnection(profile: target)?.withProtocol(better.serverProtocol)
        }
        // One saved address, or no other answered: the stored one, probing a protocol never detected.
        guard let connection = ServerConnection(profile: profile) else { return nil }
        if connection.serverProtocol != nil { return connection }
        guard let detected = try? await probing.probe(connection: connection) else { return connection }
        return connection.withProtocol(detected)
    }
}
