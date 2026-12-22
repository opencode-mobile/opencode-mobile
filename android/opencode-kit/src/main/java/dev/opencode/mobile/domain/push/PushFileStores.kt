package dev.opencode.mobile.domain.push

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Registrations as one JSON file. Put it in `noBackupFilesDir`: a callback and ref restored onto
 * another phone would have no key to open pushes with.
 */
class FilePushRegistrationStore(
    file: File,
) : PushRegistrationStore {
    private val json = JsonFile(file, ListSerializer(PushRegistrationRecord.serializer()), emptyList())
    private val mutex = Mutex()

    override suspend fun all(): List<PushRegistrationRecord> = mutex.withLock { json.read() }

    override suspend fun put(record: PushRegistrationRecord) =
        mutex.withLock {
            json.write(json.read().filterNot { it.profileId == record.profileId } + record)
        }

    override suspend fun remove(profileId: String) =
        mutex.withLock {
            json.write(json.read().filterNot { it.profileId == profileId })
        }
}

/** The [PushLedger], kept in one JSON file and changed under a lock so concurrent pushes apply in turn. */
class FilePushLedgerStore(
    file: File,
) {
    private val json = JsonFile(file, PushLedger.serializer(), PushLedger())
    private val mutex = Mutex()

    /** Applies [change] and returns its result. */
    suspend fun <T> update(change: (PushLedger) -> Pair<PushLedger, T>): T =
        mutex.withLock {
            val ledger = json.read()
            val (next, result) = change(ledger)
            if (next != ledger) json.write(next)
            result
        }
}

internal class JsonFile<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val empty: T,
) {
    private val format = Json { ignoreUnknownKeys = true }

    suspend fun read(): T =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext empty
            runCatching { format.decodeFromString(serializer, file.readText()) }.getOrDefault(empty)
        }

    suspend fun write(value: T) =
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(format.encodeToString(serializer, value))
            if (!temp.renameTo(file)) {
                temp.delete()
                error("push store write failed")
            }
        }
}
