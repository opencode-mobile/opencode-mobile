package dev.opencode.mobile.domain.push

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Why a push key or box was refused. */
class PushCryptoException(
    val reason: Reason,
) : Exception("push crypto: ${reason.name}") {
    enum class Reason { Ref, Key, Box, Text }
}

/** A P-256 key pair in the server's shapes: a 32-byte scalar and a 65-byte uncompressed point. */
class PushKeyPair(
    val privateKey: ByteArray,
    val publicKey: ByteArray,
)

/**
 * Push encryption as the opencode server defines it (#1171, `specs/v2/push.md`, `push/crypto.ts`):
 *
 * - key = HKDF-SHA256(ikm = ECDH(phone, server) x-coordinate, salt = utf8(ref), info = utf8([INFO]), 32 bytes)
 * - box = base64(nonce[12] + AES-256-GCM ciphertext + tag[16]), additional data utf8("[INFO]:<ref>")
 * - public keys travel as padded standard base64 of `04 || X || Y`.
 */
@OptIn(ExperimentalEncodingApi::class)
object PushCrypto {
    const val INFO = "OpenCode mobile notifications v2"

    /** Largest decoded box this app opens. */
    const val MAXIMUM_BOX_BYTES = 2700

    private const val MAXIMUM_BOX_BASE64 = MAXIMUM_BOX_BYTES / 3 * 4
    private const val NONCE = 12
    private const val TAG = 16
    private const val SCALAR = 32
    private const val POINT = 65
    private val canonicalBase64 = Regex("^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$")

    fun newRef(): String = UUID.randomUUID().toString()

    /** Refs are random UUIDs in lowercase canonical form, and double as the server's device id. */
    fun isValidRef(ref: String): Boolean =
        ref.length == 36 && ref == ref.lowercase() && runCatching { UUID.fromString(ref).toString() == ref }.getOrDefault(false)

    fun generateKeyPair(): PushKeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        val point = (pair.public as ECPublicKey).w
        return PushKeyPair(
            privateKey = (pair.private as ECPrivateKey).s.to32Bytes(),
            publicKey = uncompressed(point),
        )
    }

    /** The uncompressed public point of [privateKey], computed directly on the curve. */
    fun publicKeyOf(privateKey: ByteArray): ByteArray {
        if (privateKey.size != SCALAR) fail(PushCryptoException.Reason.Key)
        val scalar = BigInteger(1, privateKey)
        if (scalar.signum() == 0 || scalar >= p256.order) fail(PushCryptoException.Reason.Key)
        val point = P256Math.times(scalar, p256.generator) ?: fail(PushCryptoException.Reason.Key)
        return uncompressed(point)
    }

    fun encodeKey(bytes: ByteArray): String = Base64.encode(bytes)

    /** Padded standard base64 in its one canonical spelling, or null. */
    fun decodeCanonical(text: String): ByteArray? {
        if (!canonicalBase64.matches(text)) return null
        val bytes = runCatching { Base64.decode(text) }.getOrNull() ?: return null
        // Rejects spellings whose unused bits aren't zero, which decode to the same bytes.
        return bytes.takeIf { Base64.encode(it) == text }
    }

    fun sharedKey(
        privateKey: ByteArray,
        serverPublicKey: String,
        ref: String,
    ): ByteArray {
        if (!isValidRef(ref)) fail(PushCryptoException.Reason.Ref)
        val point = decodeCanonical(serverPublicKey)
        if (point == null || point.size != POINT || point[0] != 4.toByte()) fail(PushCryptoException.Reason.Key)
        val server = ECPoint(BigInteger(1, point.copyOfRange(1, 33)), BigInteger(1, point.copyOfRange(33, POINT)))
        if (!P256Math.contains(server)) fail(PushCryptoException.Reason.Key)
        if (privateKey.size != SCALAR) fail(PushCryptoException.Reason.Key)
        val secret =
            try {
                val factory = KeyFactory.getInstance("EC")
                val agreement = KeyAgreement.getInstance("ECDH")
                agreement.init(factory.generatePrivate(ECPrivateKeySpec(BigInteger(1, privateKey), p256)))
                agreement.doPhase(factory.generatePublic(ECPublicKeySpec(server, p256)), true)
                agreement.generateSecret()
            } catch (_: java.security.GeneralSecurityException) {
                fail(PushCryptoException.Reason.Key)
            }
        return hkdfSha256(ikm = secret, salt = ref.encodeToByteArray(), info = INFO.encodeToByteArray(), length = 32)
    }

    fun open(
        box: String,
        ref: String,
        key: ByteArray,
    ): String {
        if (!isValidRef(ref)) fail(PushCryptoException.Reason.Ref)
        if (key.size != 32) fail(PushCryptoException.Reason.Key)
        if (box.length > MAXIMUM_BOX_BASE64) fail(PushCryptoException.Reason.Box)
        val bytes = decodeCanonical(box) ?: fail(PushCryptoException.Reason.Box)
        if (bytes.size <= NONCE + TAG || bytes.size > MAXIMUM_BOX_BYTES) fail(PushCryptoException.Reason.Box)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val plain =
            try {
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG * 8, bytes.copyOfRange(0, NONCE)))
                cipher.updateAAD(associatedData(ref))
                cipher.doFinal(bytes.copyOfRange(NONCE, bytes.size))
            } catch (_: AEADBadTagException) {
                fail(PushCryptoException.Reason.Box)
            } catch (_: java.security.GeneralSecurityException) {
                fail(PushCryptoException.Reason.Box)
            }
        return try {
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(plain))
                .toString()
        } catch (_: CharacterCodingException) {
            fail(PushCryptoException.Reason.Text)
        }
    }

    /** The server side of [open], used by tests to build boxes. */
    internal fun seal(
        text: String,
        ref: String,
        key: ByteArray,
        nonce: ByteArray,
    ): String {
        require(nonce.size == NONCE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG * 8, nonce))
        cipher.updateAAD(associatedData(ref))
        return Base64.encode(nonce + cipher.doFinal(text.encodeToByteArray()))
    }

    /** RFC 5869: extract with HMAC(salt, ikm), then expand T(i) = HMAC(prk, T(i-1) | info | i). */
    internal fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int,
    ): ByteArray {
        require(length in 1..255 * 32)
        val prk = hmac(salt, ikm)
        val okm = ByteArrayOutputStream()
        var previous = ByteArray(0)
        for (i in 1..(length + 31) / 32) {
            previous = hmac(prk, previous + info + byteArrayOf(i.toByte()))
            okm.write(previous)
        }
        return okm.toByteArray().copyOf(length)
    }

    private fun hmac(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun associatedData(ref: String): ByteArray = "$INFO:$ref".encodeToByteArray()

    private fun uncompressed(point: ECPoint): ByteArray = byteArrayOf(4) + point.affineX.to32Bytes() + point.affineY.to32Bytes()

    private fun BigInteger.to32Bytes(): ByteArray {
        val raw = toByteArray()
        val out = ByteArray(SCALAR)
        val count = minOf(raw.size, SCALAR)
        System.arraycopy(raw, raw.size - count, out, SCALAR - count, count)
        return out
    }

    private fun fail(reason: PushCryptoException.Reason): Nothing = throw PushCryptoException(reason)

    private val p256: ECParameterSpec by lazy {
        val parameters = AlgorithmParameters.getInstance("EC")
        parameters.init(ECGenParameterSpec("secp256r1"))
        parameters.getParameterSpec(ECParameterSpec::class.java)
    }
}

/** Affine arithmetic on P-256 (SEC 2), to check server points and derive a stored key's public point. */
private object P256Math {
    private val prime = BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16)
    private val a = prime.subtract(BigInteger.valueOf(3))
    private val three = BigInteger.valueOf(3)
    private val b = BigInteger("5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b", 16)

    fun contains(point: ECPoint): Boolean {
        val x = point.affineX
        val y = point.affineY
        if (x.signum() < 0 || y.signum() < 0 || x >= prime || y >= prime) return false
        val left = (y * y).mod(prime)
        val right = (x * x * x + a * x + b).mod(prime)
        return left == right
    }

    /** `k * point` by double-and-add; null is the point at infinity. */
    fun times(
        k: BigInteger,
        point: ECPoint,
    ): ECPoint? {
        var sum: ECPoint? = null
        var addend: ECPoint? = point
        for (bit in 0 until k.bitLength()) {
            if (k.testBit(bit)) sum = plus(sum, addend)
            addend = plus(addend, addend)
        }
        return sum
    }

    private fun plus(
        first: ECPoint?,
        second: ECPoint?,
    ): ECPoint? {
        if (first == null) return second
        if (second == null) return first
        val lambda =
            if (first.affineX == second.affineX) {
                val ySum = (first.affineY + second.affineY).mod(prime)
                if (ySum.signum() == 0) return null
                val numerator = first.affineX * first.affineX * three + a
                numerator * (first.affineY + first.affineY).modInverse(prime)
            } else {
                (second.affineY - first.affineY) * (second.affineX - first.affineX).modInverse(prime)
            }.mod(prime)
        val x = (lambda * lambda - first.affineX - second.affineX).mod(prime)
        val y = (lambda * (first.affineX - x) - first.affineY).mod(prime)
        return ECPoint(x, y)
    }
}
