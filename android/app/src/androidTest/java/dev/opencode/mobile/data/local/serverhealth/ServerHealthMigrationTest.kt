package dev.opencode.mobile.data.local.serverhealth

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import dev.opencode.mobile.data.local.sessioncache.OpenCodeMobileDatabase
import dev.opencode.mobile.domain.serverhealth.ServerHealthConnectionState
import dev.opencode.mobile.domain.serverhealth.ServerHealthEvent
import dev.opencode.mobile.domain.serverhealth.ServerHealthFailureCategory
import dev.opencode.mobile.domain.serverhealth.ServerHealthFailureDetail
import dev.opencode.mobile.domain.serverhealth.ServerHealthPing
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Opens a version 2 database, as shipped before failed checks kept their details, with the
 * current schema: the recorded history must survive and new details must be storable.
 */
class ServerHealthMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun deleteDatabase() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun version2History_survivesTheMoveToVersion3() {
        createVersion2Database()

        val database =
            Room
                .databaseBuilder(context, OpenCodeMobileDatabase::class.java, NAME)
                .addMigrations(*OPEN_CODE_MOBILE_MIGRATIONS)
                .build()
        try {
            val store = RoomServerHealthStore(database.serverHealthDao())
            runBlocking {
                val old = store.pings("p1", 0)
                assertEquals(listOf(20, null), old.map { it.latencyMs })
                assertEquals(ServerHealthFailureCategory.Timeout, old.last().failure)
                assertNull(old.last().detail)
                assertEquals("1.4.0", old.first().version)
                assertEquals(
                    listOf(
                        ServerHealthEvent.state("p1", 900, ServerHealthConnectionState.Live),
                        ServerHealthEvent.failure("p1", 1_500, ServerHealthFailureCategory.Heartbeat),
                        ServerHealthEvent.restart("p1", 1_800, "1.4.1", "1.4.0"),
                    ),
                    store.events("p1", 0),
                )

                val detail = ServerHealthFailureDetail(request = "GET /api/info", httpStatus = 503)
                store.appendPing(ServerHealthPing("p1", 3_000, null, ServerHealthFailureCategory.Server, detail = detail))
                assertEquals(detail, store.pings("p1", 3_000).single().detail)

                val open = ServerHealthEvent.failure("p1", 4_000, ServerHealthFailureCategory.Network)
                val merged = ServerHealthEvent.failure("p1", 9_000, ServerHealthFailureCategory.Network, count = 2, firstAtMs = 4_000)
                store.appendEvent(open)
                store.replaceEvent(open, merged)
                assertEquals(merged, store.events("p1", 3_000).last())
                assertEquals(2, store.events("p1", 3_000).size)
            }
            assertEquals(3, database.openHelper.readableDatabase.version)
        } finally {
            database.close()
        }
    }

    /** The first released schema plus [MIGRATION_1_2], filled with a little history. */
    private fun createVersion2Database() {
        val configuration =
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(NAME)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(2) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `session_cache_snapshot` (
                                    `cache_key` TEXT NOT NULL,
                                    `connection_id` TEXT NOT NULL,
                                    `worktree` TEXT NOT NULL,
                                    `kind` TEXT NOT NULL,
                                    `entry_id` TEXT NOT NULL,
                                    `payload_json` TEXT NOT NULL,
                                    `schema_version` INTEGER NOT NULL,
                                    `synced_at_ms` INTEGER NOT NULL,
                                    `retained_at_ms` INTEGER,
                                    PRIMARY KEY(`cache_key`)
                                )
                                """.trimIndent(),
                            )
                            MIGRATION_1_2.migrate(db)
                        }

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = Unit
                    },
                ).build()
        FrameworkSQLiteOpenHelperFactory().create(configuration).use { helper ->
            val db = helper.writableDatabase
            db.execSQL(
                "INSERT INTO server_health_ping (profile_id, at_ms, latency_ms, failure, pid, version) " +
                    "VALUES ('p1', 1000, 20, NULL, 7, '1.4.0'), ('p1', 2000, NULL, 'timeout', NULL, NULL)",
            )
            db.execSQL(
                "INSERT INTO server_health_event (profile_id, at_ms, kind, value, detail) VALUES " +
                    "('p1', 900, 'state', 'live', NULL), ('p1', 1500, 'failure', 'heartbeat', NULL), " +
                    "('p1', 1800, 'restart', '1.4.1', '1.4.0')",
            )
        }
    }

    private companion object {
        const val NAME = "server-health-migration-test.db"
    }
}
