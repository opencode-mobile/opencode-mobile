package dev.opencode.mobile.domain.push

import android.content.Context
import androidx.core.util.AtomicFile
import dev.opencode.mobile.data.local.secure.AesGcmValueCipher
import dev.opencode.mobile.data.local.secure.KeystoreSecretKeys
import java.io.File
import java.io.IOException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Small named secrets. Implementations throw [PushKeyStore.Failure] when they can't read or write. */
interface PushKeyVault {
    fun get(name: String): ByteArray?

    fun put(
        name: String,
        value: ByteArray,
    )

    fun delete(name: String)
}

/**
 * Per-ref push keys (#1171): the phone's private scalar (`<ref>.private`) and the derived shared
 * key (`<ref>.shared`). The public key is always recomputed from the scalar, so the two can't
 * disagree. Reads and writes that fail throw: a public key is only handed out once its private
 * key is known to be stored.
 */
class PushKeyStore(
    private val vault: PushKeyVault,
) {
    class Failure(
        message: String,
    ) : Exception(message)

    /** The ref's public key (base64 X9.63), creating and storing a key pair the first time. */
    @Synchronized
    fun publicKey(ref: String): String {
        checkRef(ref)
        val stored = vault.get(privateName(ref))
        val scalar =
            stored ?: PushCrypto.generateKeyPair().privateKey.also { fresh ->
                vault.put(privateName(ref), fresh)
                if (!vault.get(privateName(ref)).contentEqualsOrNull(fresh)) throw Failure("private key not stored")
            }
        return PushCrypto.encodeKey(PushCrypto.publicKeyOf(scalar))
    }

    /** Derives and stores the shared key from the server's public key in its registration reply. */
    @Synchronized
    fun saveSharedKey(
        ref: String,
        serverPublicKey: String,
    ) {
        checkRef(ref)
        val scalar = vault.get(privateName(ref)) ?: throw Failure("no private key")
        val shared = PushCrypto.sharedKey(scalar, serverPublicKey, ref)
        vault.put(sharedName(ref), shared)
        if (!vault.get(sharedName(ref)).contentEqualsOrNull(shared)) throw Failure("shared key not stored")
    }

    /** The stored shared key, or null when the ref has none (or isn't a ref). */
    @Synchronized
    fun sharedKey(ref: String): ByteArray? {
        if (!PushCrypto.isValidRef(ref)) return null
        return runCatching { vault.get(sharedName(ref)) }.getOrNull()?.takeIf { it.size == 32 }
    }

    @Synchronized
    fun remove(ref: String) {
        if (!PushCrypto.isValidRef(ref)) return
        vault.delete(sharedName(ref))
        vault.delete(privateName(ref))
    }

    private fun checkRef(ref: String) {
        if (!PushCrypto.isValidRef(ref)) throw PushCryptoException(PushCryptoException.Reason.Ref)
    }

    private fun privateName(ref: String) = "$ref.private"

    private fun sharedName(ref: String) = "$ref.shared"

    private fun ByteArray?.contentEqualsOrNull(other: ByteArray): Boolean = this != null && contentEquals(other)

    companion object {
        /** Keys sealed by a non-exportable Android Keystore key, in `noBackupFilesDir` so no backup carries them. */
        fun keystore(context: Context): PushKeyStore =
            PushKeyStore(KeystorePushKeyVault(File(context.applicationContext.noBackupFilesDir, "push-keys")))
    }
}

/** A [PushKeyVault] in memory, for JVM tests. */
class InMemoryPushKeyVault : PushKeyVault {
    private val values = mutableMapOf<String, ByteArray>()

    @Synchronized override fun get(name: String): ByteArray? = values[name]?.copyOf()

    @Synchronized override fun put(
        name: String,
        value: ByteArray,
    ) {
        values[name] = value.copyOf()
    }

    @Synchronized override fun delete(name: String) {
        values.remove(name)
    }
}

/** One [AtomicFile] per secret, its content AES-GCM sealed with an Android Keystore key. */
@OptIn(ExperimentalEncodingApi::class)
private class KeystorePushKeyVault(
    private val directory: File,
) : PushKeyVault {
    private val cipher = AesGcmValueCipher { KeystoreSecretKeys.getOrCreate(KEY_ALIAS) }

    private fun file(name: String) = AtomicFile(File(directory, "$name.sealed"))

    @Synchronized override fun get(name: String): ByteArray? {
        val file = file(name)
        if (!file.baseFile.exists()) return null
        val sealed =
            try {
                file.readFully().decodeToString()
            } catch (error: IOException) {
                throw PushKeyStore.Failure("read failed: ${error::class.java.simpleName}")
            }
        val opened = runCatching { cipher.decrypt(sealed) }.getOrNull() ?: throw PushKeyStore.Failure("unseal failed")
        return runCatching { Base64.decode(opened) }.getOrElse { throw PushKeyStore.Failure("corrupt secret") }
    }

    @Synchronized override fun put(
        name: String,
        value: ByteArray,
    ) {
        val sealed =
            runCatching { cipher.encrypt(Base64.encode(value)) }
                .getOrElse { throw PushKeyStore.Failure("seal failed: ${it::class.java.simpleName}") }
        if (!directory.isDirectory && !directory.mkdirs()) throw PushKeyStore.Failure("no directory")
        val file = file(name)
        val stream =
            try {
                file.startWrite()
            } catch (error: IOException) {
                throw PushKeyStore.Failure("write failed: ${error::class.java.simpleName}")
            }
        try {
            stream.write(sealed.encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: IOException) {
            file.failWrite(stream)
            throw PushKeyStore.Failure("write failed: ${error::class.java.simpleName}")
        }
    }

    @Synchronized override fun delete(name: String) {
        file(name).delete()
    }

    private companion object {
        const val KEY_ALIAS = "opencode-push-vault-v1"
    }
}
