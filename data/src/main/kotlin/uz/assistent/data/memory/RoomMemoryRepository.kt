package uz.assistent.data.memory

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import uz.assistent.data.db.MemoryDao
import uz.assistent.data.db.MemoryEntity
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.model.MemoryFact

@Singleton
class RoomMemoryRepository @Inject constructor(private val dao: MemoryDao) : MemoryRepository {
    override fun facts(): Flow<List<MemoryFact>> =
        dao.observeAll().map { list -> list.map { MemoryFact(it.id, it.fact, it.createdAt) } }

    override suspend fun snapshot(): List<MemoryFact> =
        dao.snapshot().map { MemoryFact(it.id, it.fact, it.createdAt) }

    override suspend fun add(fact: String): Long =
        dao.insert(MemoryEntity(fact = fact.trim(), createdAt = System.currentTimeMillis()))

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun clear() = dao.clear()
}
