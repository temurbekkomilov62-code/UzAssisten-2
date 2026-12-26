package uz.assistent.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val pinned: Boolean = false,
    val updatedAt: Long,
    val spaceId: Long? = null,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("conversationId")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String,
    val content: String,
    val sourcesJson: String = "[]",
    val relatedJson: String = "[]",
    val attachmentsJson: String = "[]",
    val toolStepsJson: String = "[]",
    val createdAt: Long,
)

@Entity(tableName = "spaces")
data class SpaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val instructions: String,
    val defaultFocus: String = "ALL",
    val iconKey: String = "spark",
    val isBuiltin: Boolean = false,
    val updatedAt: Long,
)

@Entity(tableName = "memory_facts")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fact: String,
    val createdAt: Long,
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY pinned DESC, updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id")
    fun observeMessages(id: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id")
    suspend fun messages(id: Long): List<MessageEntity>

    @Insert
    suspend fun insertConversation(entity: ConversationEntity): Long

    @Insert
    suspend fun insertMessage(entity: MessageEntity): Long

    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun setTitle(id: Long, title: String)

    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE conversations SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE messages SET toolStepsJson = :toolStepsJson WHERE id = :messageId")
    suspend fun updateToolSteps(messageId: Long, toolStepsJson: String)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND id >= :fromId")
    suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long)

    @Query("SELECT * FROM conversations ORDER BY id")
    suspend fun allConversations(): List<ConversationEntity>

    @Query("SELECT * FROM messages ORDER BY id")
    suspend fun allMessages(): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversations(entities: List<ConversationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(entities: List<MessageEntity>)

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()
}

@Dao
interface SpaceDao {
    @Query("SELECT * FROM spaces ORDER BY isBuiltin DESC, updatedAt DESC")
    fun observeSpaces(): Flow<List<SpaceEntity>>

    @Query("SELECT COUNT(*) FROM spaces")
    suspend fun count(): Int

    @Query("SELECT * FROM spaces WHERE id = :id")
    suspend fun getById(id: Long): SpaceEntity?

    @Insert
    suspend fun insert(entity: SpaceEntity): Long

    @Insert
    suspend fun insertAll(entities: List<SpaceEntity>)

    @Update
    suspend fun update(entity: SpaceEntity)

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM spaces ORDER BY id")
    suspend fun all(): List<SpaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllReplace(entities: List<SpaceEntity>)

    @Query("DELETE FROM spaces")
    suspend fun deleteAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_facts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memory_facts ORDER BY createdAt DESC LIMIT 30")
    suspend fun snapshot(): List<MemoryEntity>

    @Insert
    suspend fun insert(entity: MemoryEntity): Long

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM memory_facts")
    suspend fun clear()

    @Query("SELECT * FROM memory_facts ORDER BY id")
    suspend fun all(): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<MemoryEntity>)

    @Query("DELETE FROM memory_facts")
    suspend fun deleteAll()
}

@Entity(tableName = "tool_logs")
data class ToolLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolName: String,
    val actionType: String,
    val payload: String,
    val summary: String,
    val status: String,
    val timestamp: Long,
)

@Dao
interface ToolLogDao {
    @Query("SELECT * FROM tool_logs ORDER BY timestamp DESC")
    fun observeLogs(): Flow<List<ToolLogEntity>>

    @Insert
    suspend fun insertLog(entity: ToolLogEntity): Long

    @Query("DELETE FROM tool_logs")
    suspend fun clearLogs()
}

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)],
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val email: String,
    val passwordHash: String,
    val salt: String,
    val avatarPath: String? = null,
    val createdAt: Long,
)

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun findByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<UserEntity?>

    @Insert
    suspend fun insert(entity: UserEntity): Long

    @Query("UPDATE users SET name = :name, avatarPath = :avatarPath WHERE id = :id")
    suspend fun updateProfile(id: Long, name: String, avatarPath: String?)
}

@Entity(
    tableName = "execution_traces",
    indices = [Index(value = ["createdAtMs"])],
)
data class ExecutionTraceEntity(
    @PrimaryKey val id: String,
    val promptSummary: String,
    val domain: String,
    val complexityTier: String,
    val selectedModel: String,
    val usedToolsJson: String = "[]",
    val spansJson: String = "[]",
    val latencyMs: Long = 0L,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val succeeded: Boolean = true,
    val errorSummary: String = "",
    val createdAtMs: Long,
)

@Dao
interface TraceDao {
    @Query("SELECT * FROM execution_traces ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ExecutionTraceEntity>>

    @Query("SELECT * FROM execution_traces ORDER BY createdAtMs DESC LIMIT :limit")
    suspend fun listRecent(limit: Int): List<ExecutionTraceEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExecutionTraceEntity)

    @Query("DELETE FROM execution_traces")
    suspend fun clear()
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE conversations ADD COLUMN spaceId INTEGER")
        db.execSQL("ALTER TABLE messages ADD COLUMN attachmentsJson TEXT NOT NULL DEFAULT '[]'")
        db.execSQL("ALTER TABLE messages ADD COLUMN toolStepsJson TEXT NOT NULL DEFAULT '[]'")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS spaces (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                instructions TEXT NOT NULL,
                defaultFocus TEXT NOT NULL DEFAULT 'ALL',
                iconKey TEXT NOT NULL DEFAULT 'spark',
                isBuiltin INTEGER NOT NULL DEFAULT 0,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memory_facts (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                fact TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS tool_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                toolName TEXT NOT NULL,
                actionType TEXT NOT NULL,
                payload TEXT NOT NULL,
                summary TEXT NOT NULL,
                status TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                email TEXT NOT NULL,
                passwordHash TEXT NOT NULL,
                salt TEXT NOT NULL,
                avatarPath TEXT,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_users_email ON users (email)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS execution_traces (
                id TEXT NOT NULL PRIMARY KEY,
                promptSummary TEXT NOT NULL,
                domain TEXT NOT NULL,
                complexityTier TEXT NOT NULL,
                selectedModel TEXT NOT NULL,
                usedToolsJson TEXT NOT NULL DEFAULT '[]',
                spansJson TEXT NOT NULL DEFAULT '[]',
                latencyMs INTEGER NOT NULL DEFAULT 0,
                promptTokens INTEGER NOT NULL DEFAULT 0,
                completionTokens INTEGER NOT NULL DEFAULT 0,
                succeeded INTEGER NOT NULL DEFAULT 1,
                errorSummary TEXT NOT NULL DEFAULT '',
                createdAtMs INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_execution_traces_createdAtMs ON execution_traces (createdAtMs)")
    }
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        SpaceEntity::class,
        MemoryEntity::class,
        ToolLogEntity::class,
        UserEntity::class,
        ExecutionTraceEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun spaceDao(): SpaceDao
    abstract fun memoryDao(): MemoryDao
    abstract fun toolLogDao(): ToolLogDao
    abstract fun userDao(): UserDao
    abstract fun traceDao(): TraceDao
}
