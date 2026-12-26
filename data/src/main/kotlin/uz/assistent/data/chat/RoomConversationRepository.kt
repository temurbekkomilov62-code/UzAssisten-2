package uz.assistent.data.chat

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import uz.assistent.data.db.ChatDao
import uz.assistent.data.db.ConversationEntity
import uz.assistent.data.db.MessageEntity
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.ToolStep

@Singleton
class RoomConversationRepository @Inject constructor(private val dao: ChatDao) : ConversationRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val sourcesSer = ListSerializer(Source.serializer())
    private val stringsSer = ListSerializer(String.serializer())
    private val attachmentsSer = ListSerializer(Attachment.serializer())
    private val toolStepsSer = ListSerializer(ToolStep.serializer())

    override fun conversations(): Flow<List<Conversation>> =
        dao.observeConversations().map { list ->
            list.map { Conversation(it.id, it.title, it.pinned, it.updatedAt, it.spaceId) }
        }

    override fun messages(conversationId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list -> list.map { it.toDomain() } }

    override suspend fun history(conversationId: Long): List<ChatMessage> =
        dao.messages(conversationId).map { it.toDomain() }

    override suspend fun create(title: String, spaceId: Long?): Long =
        dao.insertConversation(
            ConversationEntity(
                title = title,
                updatedAt = System.currentTimeMillis(),
                spaceId = spaceId,
            ),
        )

    override suspend fun addMessage(conversationId: Long, message: ChatMessage): Long {
        val now = System.currentTimeMillis()
        // Base64 rasm ma'lumotini Room'da og'irlashtirmaslik uchun faqat metadata va qisqa matn saqlanadi
        val lightAttachments = message.attachments.map {
            it.copy(base64Data = "", textContent = it.textContent.take(1500))
        }
        val id = dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = message.role.name,
                content = message.content,
                sourcesJson = json.encodeToString(sourcesSer, message.sources),
                relatedJson = json.encodeToString(stringsSer, message.related),
                attachmentsJson = json.encodeToString(attachmentsSer, lightAttachments),
                toolStepsJson = json.encodeToString(toolStepsSer, message.toolSteps),
                createdAt = now,
            ),
        )
        dao.touch(conversationId, now)
        return id
    }

    override suspend fun rename(id: Long, title: String) = dao.setTitle(id, title)
    override suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)
    override suspend fun delete(id: Long) = dao.delete(id)
    override suspend fun deleteMessage(messageId: Long) = dao.deleteMessage(messageId)

    override suspend fun updateMessageToolSteps(messageId: Long, toolSteps: List<ToolStep>) {
        dao.updateToolSteps(messageId, json.encodeToString(toolStepsSer, toolSteps))
    }
    override suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long) =
        dao.deleteMessagesFrom(conversationId, fromId)

    private fun MessageEntity.toDomain() = ChatMessage(
        id = id,
        role = Role.entries.firstOrNull { it.name == role } ?: Role.USER,
        content = content,
        sources = runCatching { json.decodeFromString(sourcesSer, sourcesJson) }.getOrDefault(emptyList()),
        related = runCatching { json.decodeFromString(stringsSer, relatedJson) }.getOrDefault(emptyList()),
        attachments = runCatching { json.decodeFromString(attachmentsSer, attachmentsJson) }.getOrDefault(emptyList()),
        toolSteps = runCatching { json.decodeFromString(toolStepsSer, toolStepsJson) }.getOrDefault(emptyList()),
    )
}
