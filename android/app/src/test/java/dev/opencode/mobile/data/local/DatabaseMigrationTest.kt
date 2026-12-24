package dev.opencode.mobile.data.local

import androidx.room.RoomDatabase
import androidx.room.RoomOpenDelegate
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.opencode.mobile.data.local.serverhealth.OPEN_CODE_MOBILE_MIGRATIONS
import dev.opencode.mobile.data.local.sessioncache.OpenCodeMobileDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

/**
 * Runs the real migrations on a real SQLite and checks the result with the validation Room
 * generated for the current entities, the one that crashes the app on a mismatch. An entity
 * change without a matching migration and version fails here. `ServerHealthMigrationTest` does
 * the same through Android's own SQLite on a device.
 */
class DatabaseMigrationTest {
    private lateinit var jdbc: Connection
    private val delegate = currentSchema()

    @Before
    fun createFirstReleasedDatabase() {
        jdbc = DriverManager.getConnection("jdbc:sqlite::memory:")
        execute(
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
    }

    @After
    fun close() = jdbc.close()

    @Test
    fun theMigrationsLeadFromTheFirstReleaseToTheCurrentVersion() {
        val steps = OPEN_CODE_MOBILE_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1 until delegate.version).map { it to it + 1 }, steps)
    }

    @Test
    fun theMigratedDatabaseIsTheOneRoomExpects() {
        OPEN_CODE_MOBILE_MIGRATIONS.forEach { it.migrate(migrationDatabase()) }

        val result = delegate.onValidateSchema(JdbcConnection(jdbc))
        assertTrue(result.expectedFoundMsg.orEmpty(), result.isValid)
    }

    @Test
    fun aSkippedMigrationIsCaught() {
        OPEN_CODE_MOBILE_MIGRATIONS.dropLast(1).forEach { it.migrate(migrationDatabase()) }

        assertFalse(delegate.onValidateSchema(JdbcConnection(jdbc)).isValid)
    }

    @Test
    fun version2HistorySurvivesTheMoveToVersion3() {
        OPEN_CODE_MOBILE_MIGRATIONS.filter { it.endVersion <= 2 }.forEach { it.migrate(migrationDatabase()) }
        execute(
            "INSERT INTO server_health_ping (profile_id, at_ms, latency_ms, failure, pid, version) " +
                "VALUES ('p1', 1000, 20, NULL, 7, '1.4.0'), ('p1', 2000, NULL, 'timeout', NULL, NULL)",
        )
        execute("INSERT INTO server_health_event (profile_id, at_ms, kind, value, detail) VALUES ('p1', 1800, 'restart', '1.4.1', '1.4.0')")

        OPEN_CODE_MOBILE_MIGRATIONS.filter { it.startVersion >= 2 }.forEach { it.migrate(migrationDatabase()) }

        assertEquals(
            listOf(listOf("p1", 1000, 20, null, 7, "1.4.0", null), listOf("p1", 2000, null, "timeout", null, null, null)),
            rows("SELECT profile_id, at_ms, latency_ms, failure, pid, version, detail FROM server_health_ping ORDER BY id"),
        )
        assertEquals(
            listOf(listOf("p1", 1800, "restart", "1.4.1", "1.4.0")),
            rows("SELECT profile_id, at_ms, kind, value, detail FROM server_health_event ORDER BY id"),
        )
    }

    private fun execute(sql: String) {
        jdbc.createStatement().use { it.execute(sql) }
    }

    private fun rows(sql: String): List<List<Any?>> =
        jdbc.createStatement().use { statement ->
            val result = statement.executeQuery(sql)
            buildList {
                while (result.next()) add(List(result.metaData.columnCount) { result.getObject(it + 1) })
            }
        }

    /** The migrations only run SQL; anything else they start to use has to be added here. */
    private fun migrationDatabase(): SupportSQLiteDatabase =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, method, arguments ->
            check(method.name == "execSQL" && arguments.size == 1) { "Not supported in this test: $method" }
            execute(arguments.single() as String)
        } as SupportSQLiteDatabase

    /** What Room generated for the entities. The generated database hands it only to Room itself. */
    private fun currentSchema(): RoomOpenDelegate {
        val database =
            Class
                .forName(OpenCodeMobileDatabase::class.java.name + "_Impl")
                .getDeclaredConstructor()
                .newInstance() as RoomDatabase
        val method = database.javaClass.getDeclaredMethod("createOpenDelegate").apply { isAccessible = true }
        return try {
            method.invoke(database) as RoomOpenDelegate
        } catch (error: InvocationTargetException) {
            throw error.targetException
        }
    }

    /** The read side of a [SQLiteConnection], as Room's schema validation uses it. */
    private class JdbcConnection(
        private val jdbc: Connection,
    ) : SQLiteConnection {
        override fun prepare(sql: String): SQLiteStatement = JdbcStatement(jdbc.prepareStatement(sql))

        override fun close() = Unit
    }

    private class JdbcStatement(
        private val statement: PreparedStatement,
    ) : SQLiteStatement {
        private var result: ResultSet? = null

        private fun row(): ResultSet = checkNotNull(result) { "step() first" }

        override fun step(): Boolean {
            val open = result ?: statement.executeQuery().also { result = it }
            return open.next()
        }

        override fun getText(index: Int): String = row().getString(index + 1)

        override fun getLong(index: Int): Long = row().getLong(index + 1)

        override fun getDouble(index: Int): Double = row().getDouble(index + 1)

        override fun getBlob(index: Int): ByteArray = row().getBytes(index + 1)

        override fun isNull(index: Int): Boolean = row().getObject(index + 1) == null

        override fun getColumnCount(): Int = statement.metaData.columnCount

        override fun getColumnName(index: Int): String = statement.metaData.getColumnName(index + 1)

        override fun getColumnType(index: Int): Int = error("Not used by schema validation")

        override fun bindBlob(
            index: Int,
            value: ByteArray,
        ) = statement.setBytes(index, value)

        override fun bindDouble(
            index: Int,
            value: Double,
        ) = statement.setDouble(index, value)

        override fun bindLong(
            index: Int,
            value: Long,
        ) = statement.setLong(index, value)

        override fun bindText(
            index: Int,
            value: String,
        ) = statement.setString(index, value)

        override fun bindNull(index: Int) = statement.setNull(index, java.sql.Types.NULL)

        override fun reset() {
            result?.close()
            result = null
        }

        override fun clearBindings() = statement.clearParameters()

        override fun close() = statement.close()
    }
}
