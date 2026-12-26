package uz.assistent.data

import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.data.db.MIGRATION_1_2
import uz.assistent.data.db.MIGRATION_2_3
import uz.assistent.data.db.MIGRATION_3_4
import uz.assistent.data.db.MIGRATION_4_5

class DatabaseMigrationTest {

    private fun recordingSqliteDb(executedSql: MutableList<String>): SupportSQLiteDatabase =
        Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            when (method.name) {
                "execSQL" -> {
                    val sql = args?.firstOrNull() as? String
                    if (sql != null) executedSql += sql
                    Unit
                }
                "isOpen" -> true
                "getVersion" -> 1
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    Double::class.javaPrimitiveType -> 0.0
                    Float::class.javaPrimitiveType -> 0f
                    Void.TYPE -> Unit
                    else -> null
                }
            }
        } as SupportSQLiteDatabase

    @Test
    fun migration1to2_addsColumnsAndCreatesSpacesAndMemoryTables() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)

        val sqls = mutableListOf<String>()
        MIGRATION_1_2.migrate(recordingSqliteDb(sqls))

        assertTrue(sqls.any { it.contains("ALTER TABLE conversations ADD COLUMN spaceId INTEGER") })
        assertTrue(sqls.any { it.contains("ALTER TABLE messages ADD COLUMN attachmentsJson TEXT") })
        assertTrue(sqls.any { it.contains("ALTER TABLE messages ADD COLUMN toolStepsJson TEXT") })
        assertTrue(sqls.any { it.contains("CREATE TABLE IF NOT EXISTS spaces") && it.contains("defaultFocus") })
        assertTrue(sqls.any { it.contains("CREATE TABLE IF NOT EXISTS memory_facts") && it.contains("fact TEXT NOT NULL") })
    }

    @Test
    fun migration2to3_createsToolLogsTable() {
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)

        val sqls = mutableListOf<String>()
        MIGRATION_2_3.migrate(recordingSqliteDb(sqls))

        assertEquals(1, sqls.size)
        val createSql = sqls.single()
        assertTrue(createSql.contains("CREATE TABLE IF NOT EXISTS tool_logs"))
        assertTrue(createSql.contains("toolName TEXT NOT NULL"))
        assertTrue(createSql.contains("actionType TEXT NOT NULL"))
        assertTrue(createSql.contains("payload TEXT NOT NULL"))
        assertTrue(createSql.contains("summary TEXT NOT NULL"))
        assertTrue(createSql.contains("status TEXT NOT NULL"))
        assertTrue(createSql.contains("timestamp INTEGER NOT NULL"))
    }

    @Test
    fun migration3to4_createsUsersTableAndUniqueEmailIndex() {
        assertEquals(3, MIGRATION_3_4.startVersion)
        assertEquals(4, MIGRATION_3_4.endVersion)

        val sqls = mutableListOf<String>()
        MIGRATION_3_4.migrate(recordingSqliteDb(sqls))

        assertEquals(2, sqls.size)
        val createSql = sqls[0]
        assertTrue(createSql.contains("CREATE TABLE IF NOT EXISTS users"))
        assertTrue(createSql.contains("name TEXT NOT NULL"))
        assertTrue(createSql.contains("email TEXT NOT NULL"))
        assertTrue(createSql.contains("passwordHash TEXT NOT NULL"))
        assertTrue(createSql.contains("salt TEXT NOT NULL"))
        assertTrue(createSql.contains("avatarPath TEXT"))
        assertTrue(createSql.contains("createdAt INTEGER NOT NULL"))
        val indexSql = sqls[1]
        assertTrue(indexSql.contains("CREATE UNIQUE INDEX IF NOT EXISTS index_users_email ON users (email)"))
    }

    @Test
    fun migration4to5_createsExecutionTracesTableAndIndex() {
        assertEquals(4, MIGRATION_4_5.startVersion)
        assertEquals(5, MIGRATION_4_5.endVersion)

        val sqls = mutableListOf<String>()
        MIGRATION_4_5.migrate(recordingSqliteDb(sqls))

        assertEquals(2, sqls.size)
        val createSql = sqls[0]
        assertTrue(createSql.contains("CREATE TABLE IF NOT EXISTS execution_traces"))
        assertTrue(createSql.contains("id TEXT NOT NULL PRIMARY KEY"))
        assertTrue(createSql.contains("selectedModel TEXT NOT NULL"))
        assertTrue(createSql.contains("spansJson TEXT NOT NULL"))
        assertTrue(createSql.contains("createdAtMs INTEGER NOT NULL"))
        assertTrue(sqls[1].contains("CREATE INDEX IF NOT EXISTS index_execution_traces_createdAtMs"))
    }
}
