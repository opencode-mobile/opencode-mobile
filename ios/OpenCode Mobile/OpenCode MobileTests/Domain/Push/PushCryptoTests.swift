import Foundation
import Testing
@testable import OpenCode_Mobile

/// `shared/push/crypto-vectors.json`: the bytes the opencode server produces. Both apps pass all of them.
struct PushCryptoTests {
    struct Vector: Decodable {
        let name: String
        let ref: String
        let phonePrivateKeyRawBase64: String
        let phonePublicKeyX963Base64: String
        let serverPublicKeyX963Base64: String
        let sharedKeyBase64: String
        let plaintext: String
        let box: String
    }

    struct Vectors: Decodable {
        let context: String
        let vectors: [Vector]
    }

    static func loadVectors(from filePath: String = #filePath) throws -> Vectors {
        var url = URL(fileURLWithPath: filePath)
        while url.pathComponents.count > 1 {
            let candidate = url.appendingPathComponent("shared/push/crypto-vectors.json")
            if FileManager.default.fileExists(atPath: candidate.path) {
                return try JSONDecoder().decode(Vectors.self, from: Data(contentsOf: candidate))
            }
            url.deleteLastPathComponent()
        }
        throw CocoaError(.fileNoSuchFile)
    }

    @Test func vectorsUseTheServerContext() throws {
        let vectors = try Self.loadVectors()
        #expect(vectors.context == PushCrypto.context)
        #expect(!vectors.vectors.isEmpty)
    }

    @Test func everyVector_derivesPublicKeySharedKeyAndOpensBox() throws {
        for vector in try Self.loadVectors().vectors {
            let privateKey = try #require(Data(base64Encoded: vector.phonePrivateKeyRawBase64), "\(vector.name)")
            #expect(try PushCrypto.publicKeyBase64(privateKey: privateKey) == vector.phonePublicKeyX963Base64, "\(vector.name)")

            let shared = try PushCrypto.sharedKey(
                privateKey: privateKey,
                serverPublicKey: vector.serverPublicKeyX963Base64,
                ref: vector.ref
            )
            #expect(shared.base64EncodedString() == vector.sharedKeyBase64, "\(vector.name)")

            let text = try PushCrypto.open(box: vector.box, ref: vector.ref, sharedKey: shared)
            #expect(text == vector.plaintext, "\(vector.name)")
            #expect(PushMessage.parse(text) != nil, "\(vector.name)")
        }
    }

    @Test func open_rejectsAnotherRefsAdditionalData() throws {
        let vector = try #require(try Self.loadVectors().vectors.first)
        let shared = try #require(Data(base64Encoded: vector.sharedKeyBase64))
        #expect(throws: PushCrypto.CryptoError.badBox) {
            try PushCrypto.open(box: vector.box, ref: PushCrypto.newRef(), sharedKey: shared)
        }
    }

    @Test func open_rejectsTamperedAndOversizedBoxes() throws {
        let vector = try #require(try Self.loadVectors().vectors.first)
        let shared = try #require(Data(base64Encoded: vector.sharedKeyBase64))
        var bytes = try #require(Data(base64Encoded: vector.box))
        bytes[bytes.count - 1] ^= 0x01
        #expect(throws: PushCrypto.CryptoError.badBox) {
            try PushCrypto.open(box: bytes.base64EncodedString(), ref: vector.ref, sharedKey: shared)
        }
        let oversized = Data(repeating: 1, count: PushCrypto.boxByteLimit + 1).base64EncodedString()
        #expect(throws: PushCrypto.CryptoError.badBox) {
            try PushCrypto.open(box: oversized, ref: vector.ref, sharedKey: shared)
        }
        // Base64 without padding is not the server's encoding.
        let unpadded = vector.box.trimmingCharacters(in: CharacterSet(charactersIn: "="))
        if unpadded != vector.box {
            #expect(throws: PushCrypto.CryptoError.badBox) {
                try PushCrypto.open(box: unpadded, ref: vector.ref, sharedKey: shared)
            }
        }
    }

    @Test func sharedKey_rejectsBadPublicKeysAndRefs() throws {
        let vector = try #require(try Self.loadVectors().vectors.first)
        let privateKey = try #require(Data(base64Encoded: vector.phonePrivateKeyRawBase64))
        #expect(throws: PushCrypto.CryptoError.badServerKey) {
            try PushCrypto.sharedKey(privateKey: privateKey, serverPublicKey: "AAAA", ref: vector.ref)
        }
        #expect(throws: PushCrypto.CryptoError.badRef) {
            try PushCrypto.sharedKey(privateKey: privateKey, serverPublicKey: vector.serverPublicKeyX963Base64, ref: vector.ref.uppercased())
        }
    }

    @Test func sealThenOpen_roundTripsWithAFreshKeyPair() throws {
        let ref = PushCrypto.newRef()
        #expect(PushCrypto.isValidRef(ref))
        let phone = PushCrypto.newPrivateKey()
        let server = PushCrypto.newPrivateKey()
        let phoneShared = try PushCrypto.sharedKey(
            privateKey: phone,
            serverPublicKey: try PushCrypto.publicKeyBase64(privateKey: server),
            ref: ref
        )
        let serverShared = try PushCrypto.sharedKey(
            privateKey: server,
            serverPublicKey: try PushCrypto.publicKeyBase64(privateKey: phone),
            ref: ref
        )
        #expect(phoneShared == serverShared)
        let box = try PushCrypto.seal(plaintext: #"{"v":1,"type":"turn"}"#, ref: ref, sharedKey: serverShared)
        #expect(try PushCrypto.open(box: box, ref: ref, sharedKey: phoneShared) == #"{"v":1,"type":"turn"}"#)
    }

    @Test func refs_mustBeLowercaseCanonicalUUIDs() {
        #expect(PushCrypto.isValidRef("3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"))
        #expect(!PushCrypto.isValidRef("3F1C2B8E-9D4A-4C6E-8B7F-2A1D0E9C8B7A"))
        #expect(!PushCrypto.isValidRef("3f1c2b8e9d4a4c6e8b7f2a1d0e9c8b7a"))
        #expect(!PushCrypto.isValidRef(""))
    }
}
