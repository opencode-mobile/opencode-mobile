package dev.opencode.mobile.domain.push

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
class PushCryptoTest {
    private data class Vector(
        val name: String,
        val ref: String,
        val phonePrivateKey: ByteArray,
        val phonePublicKey: String,
        val serverPublicKey: String,
        val sharedKey: ByteArray,
        val plaintext: String,
        val box: String,
    )

    private val vectors: List<Vector> by lazy {
        val text =
            checkNotNull(PushCryptoTest::class.java.getResourceAsStream("/crypto-vectors.json")) {
                "shared/push/crypto-vectors.json is not on the test classpath"
            }.bufferedReader().use { it.readText() }
        val root = Json.parseToJsonElement(text) as JsonObject
        assertEquals(PushCrypto.INFO, root.getValue("context").jsonPrimitive.content)
        (root.getValue("vectors") as JsonArray).map { element ->
            val vector = element as JsonObject

            fun field(name: String) = vector.getValue(name).jsonPrimitive.content
            Vector(
                name = field("name"),
                ref = field("ref"),
                phonePrivateKey = Base64.decode(field("phonePrivateKeyRawBase64")),
                phonePublicKey = field("phonePublicKeyX963Base64"),
                serverPublicKey = field("serverPublicKeyX963Base64"),
                sharedKey = Base64.decode(field("sharedKeyBase64")),
                plaintext = field("plaintext"),
                box = field("box"),
            )
        }
    }

    @Test
    fun vectorsArePresent() {
        assertTrue("expected at least one vector", vectors.isNotEmpty())
    }

    @Test
    fun derivesEveryVectorsPublicKeyFromItsPrivateKey() {
        for (vector in vectors) {
            assertEquals(vector.name, vector.phonePublicKey, PushCrypto.encodeKey(PushCrypto.publicKeyOf(vector.phonePrivateKey)))
        }
    }

    @Test
    fun derivesEveryVectorsSharedKey() {
        for (vector in vectors) {
            val key = PushCrypto.sharedKey(vector.phonePrivateKey, vector.serverPublicKey, vector.ref)
            assertArrayEquals(vector.name, vector.sharedKey, key)
        }
    }

    @Test
    fun opensEveryVectorsBoxToTheExactPlaintext() {
        for (vector in vectors) {
            assertEquals(vector.name, vector.plaintext, PushCrypto.open(vector.box, vector.ref, vector.sharedKey))
        }
    }

    @Test
    fun aBoxDoesNotOpenUnderAnotherRefOrKey() {
        val vector = vectors.first()
        val otherRef = "00000000-0000-4000-8000-000000000000"
        assertFails { PushCrypto.open(vector.box, otherRef, vector.sharedKey) }
        assertFails { PushCrypto.open(vector.box, vector.ref, ByteArray(32)) }
    }

    @Test
    fun aTamperedBoxDoesNotOpen() {
        val vector = vectors.first()
        val bytes = Base64.decode(vector.box)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 1).toByte()
        assertFails { PushCrypto.open(Base64.encode(bytes), vector.ref, vector.sharedKey) }
    }

    @Test
    fun refusesBoxesOverTheLimitAndNonCanonicalBase64() {
        val vector = vectors.first()
        val oversized = PushCrypto.seal("x".repeat(PushCrypto.MAXIMUM_BOX_BYTES), vector.ref, vector.sharedKey, ByteArray(12))
        assertFails { PushCrypto.open(oversized, vector.ref, vector.sharedKey) }
        val padded = vectors.first { it.box.endsWith("=") }
        assertEquals(padded.plaintext, PushCrypto.open(padded.box, padded.ref, padded.sharedKey))
        assertFails { PushCrypto.open(padded.box.trimEnd('='), padded.ref, padded.sharedKey) }
        assertFails { PushCrypto.open("not base64!", vector.ref, vector.sharedKey) }
    }

    @Test
    fun aBoxAtTheLimitOpens() {
        val vector = vectors.first()
        val text = "y".repeat(PushCrypto.MAXIMUM_BOX_BYTES - 28)
        val box = PushCrypto.seal(text, vector.ref, vector.sharedKey, ByteArray(12) { it.toByte() })
        assertEquals(text, PushCrypto.open(box, vector.ref, vector.sharedKey))
    }

    @Test
    fun aGeneratedKeyPairAgreesWithTheServerSide() {
        val phone = PushCrypto.generateKeyPair()
        val phonePrivate = phone.privateKey
        val phonePublic = phone.publicKey
        assertEquals(65, phonePublic.size)
        assertArrayEquals(phonePublic, PushCrypto.publicKeyOf(phonePrivate))
        val server = PushCrypto.generateKeyPair()
        val serverPrivate = server.privateKey
        val serverPublic = server.publicKey
        val ref = PushCrypto.newRef()
        val phoneSide = PushCrypto.sharedKey(phonePrivate, PushCrypto.encodeKey(serverPublic), ref)
        val serverSide = PushCrypto.sharedKey(serverPrivate, PushCrypto.encodeKey(phonePublic), ref)
        assertArrayEquals(phoneSide, serverSide)
    }

    @Test
    fun refusesInvalidPeerKeysAndRefs() {
        val vector = vectors.first()
        assertFails { PushCrypto.sharedKey(vector.phonePrivateKey, "BAAA", vector.ref) }
        // A point that is not on the curve.
        val offCurve = Base64.encode(byteArrayOf(4) + ByteArray(64) { 1 })
        assertFails { PushCrypto.sharedKey(vector.phonePrivateKey, offCurve, vector.ref) }
        assertFails { PushCrypto.sharedKey(vector.phonePrivateKey, vector.serverPublicKey, vector.ref.uppercase()) }
    }

    @Test
    fun refsAreLowercaseCanonicalUuids() {
        assertTrue(PushCrypto.isValidRef("3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"))
        assertFalse(PushCrypto.isValidRef("3F1C2B8E-9D4A-4C6E-8B7F-2A1D0E9C8B7A"))
        assertFalse(PushCrypto.isValidRef("3f1c2b8e9d4a4c6e8b7f2a1d0e9c8b7a"))
        assertFalse(PushCrypto.isValidRef(""))
        assertTrue(PushCrypto.isValidRef(PushCrypto.newRef()))
    }

    @Test
    fun hkdfMatchesRfc5869CaseOne() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = ByteArray(13) { it.toByte() }
        val info = ByteArray(10) { (0xf0 + it).toByte() }
        val okm = PushCrypto.hkdfSha256(ikm = ikm, salt = salt, info = info, length = 42)
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.joinToString("") { "%02x".format(it) },
        )
    }

    private fun assertFails(block: () -> Unit) {
        val failed = runCatching(block).isFailure
        assertTrue("expected a failure", failed)
    }
}
