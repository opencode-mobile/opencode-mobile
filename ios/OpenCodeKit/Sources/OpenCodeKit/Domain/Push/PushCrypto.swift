import CryptoKit
import Foundation

/// The phone's side of opencode's encrypted push format (#1171). The server side is
/// `packages/core/src/push/crypto.ts` in opencode: it agrees a key with the phone's P-256 public
/// key, derives the AES key with HKDF, and seals each message with AES-256-GCM. CryptoKit does
/// the same steps here, so the relay, FCM and APNs only ever carry ciphertext.
public nonisolated enum PushCrypto {
    /// HKDF `info`, and the prefix of the GCM additional data. Fixed by the server.
    public static let context = "OpenCode mobile notifications v2"
    /// Decoded boxes larger than this are refused (contract §2).
    public static let boxByteLimit = 2700
    /// The relay never forwards a longer box string (contract §3).
    public static let boxTextLimit = 3700

    public enum CryptoError: Error, Equatable, Sendable {
        case badRef
        case badPrivateKey
        case badServerKey
        case badBox
        case notUTF8
    }

    // MARK: Refs

    /// A fresh ref: a random UUID in lowercase, used as the server's `deviceID`.
    public static func newRef() -> String {
        UUID().uuidString.lowercased()
    }

    /// `xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx` in lowercase hex.
    public static func isValidRef(_ ref: String) -> Bool {
        let groups = ref.split(separator: "-", omittingEmptySubsequences: false)
        guard groups.map(\.count) == [8, 4, 4, 4, 12] else { return false }
        return groups.allSatisfy { group in
            group.unicodeScalars.allSatisfy { ("0"..."9").contains($0) || ("a"..."f").contains($0) }
        }
    }

    // MARK: Keys

    /// A new P-256 private key, returned as CryptoKit's 32-byte raw representation.
    public static func newPrivateKey() -> Data {
        P256.KeyAgreement.PrivateKey().rawRepresentation
    }

    /// The uncompressed public key (`04 || X || Y`, 65 bytes) for a raw private key.
    public static func publicKey(privateKey: Data) throws -> Data {
        try agreementKey(privateKey).publicKey.x963Representation
    }

    /// The public key as the server's `publicKey` field: padded standard base64.
    public static func publicKeyBase64(privateKey: Data) throws -> String {
        try publicKey(privateKey: privateKey).base64EncodedString()
    }

    /// The 32-byte AES key both sides derive for `ref`: ECDH with the server's public key, then
    /// HKDF-SHA256 with the ref as salt and `context` as info.
    public static func sharedKey(privateKey: Data, serverPublicKey: String, ref: String) throws -> Data {
        guard isValidRef(ref) else { throw CryptoError.badRef }
        // Like the server's check of the phone's key: canonical base64 of an uncompressed point.
        guard let point = canonicalBase64(serverPublicKey), point.count == 65, point[point.startIndex] == 0x04,
              let serverKey = try? P256.KeyAgreement.PublicKey(x963Representation: point)
        else { throw CryptoError.badServerKey }
        let agreement = try agreementKey(privateKey)
        guard let secret = try? agreement.sharedSecretFromKeyAgreement(with: serverKey) else {
            throw CryptoError.badServerKey
        }
        let symmetric = secret.hkdfDerivedSymmetricKey(
            using: SHA256.self,
            salt: Data(ref.utf8),
            sharedInfo: Data(context.utf8),
            outputByteCount: 32
        )
        return symmetric.withUnsafeBytes { Data($0) }
    }

    // MARK: Boxes

    /// Opens a box (`base64(nonce || ciphertext || tag)`) and returns its UTF-8 text.
    public static func open(box: String, ref: String, sharedKey: Data) throws -> String {
        guard isValidRef(ref) else { throw CryptoError.badRef }
        guard sharedKey.count == 32, box.utf8.count <= boxTextLimit,
              let combined = canonicalBase64(box), combined.count <= boxByteLimit
        else { throw CryptoError.badBox }
        let plaintext: Data
        do {
            plaintext = try AES.GCM.open(
                AES.GCM.SealedBox(combined: combined),
                using: SymmetricKey(data: sharedKey),
                authenticating: additionalData(ref)
            )
        } catch {
            throw CryptoError.badBox
        }
        guard let text = String(data: plaintext, encoding: .utf8) else { throw CryptoError.notUTF8 }
        return text
    }

    /// Seals text the way the server's `seal` does. The app only opens boxes; tests use this.
    public static func seal(plaintext: String, ref: String, sharedKey: Data, nonce: Data? = nil) throws -> String {
        guard isValidRef(ref) else { throw CryptoError.badRef }
        let gcmNonce = try nonce.map { try AES.GCM.Nonce(data: $0) } ?? AES.GCM.Nonce()
        let sealed = try AES.GCM.seal(
            Data(plaintext.utf8),
            using: SymmetricKey(data: sharedKey),
            nonce: gcmNonce,
            authenticating: additionalData(ref)
        )
        guard let combined = sealed.combined else { throw CryptoError.badBox }
        return combined.base64EncodedString()
    }

    // MARK: Helpers

    /// Base64 that the server would have written itself: decoding and encoding again gives the
    /// same text, so padding and alphabet are the standard ones.
    static func canonicalBase64(_ text: String) -> Data? {
        guard let data = Data(base64Encoded: text), data.base64EncodedString() == text else { return nil }
        return data
    }

    private static func additionalData(_ ref: String) -> Data {
        Data((context + ":" + ref).utf8)
    }

    private static func agreementKey(_ raw: Data) throws -> P256.KeyAgreement.PrivateKey {
        guard raw.count == 32, let key = try? P256.KeyAgreement.PrivateKey(rawRepresentation: raw) else {
            throw CryptoError.badPrivateKey
        }
        return key
    }
}
