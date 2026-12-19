package uz.assistent.data

import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.data.db.MIGRATION_1_2
import uz.assistent.data.db.MIGRATION_2_3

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
}
