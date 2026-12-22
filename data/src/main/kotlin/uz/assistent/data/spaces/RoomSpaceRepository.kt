package uz.assistent.data.spaces

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import uz.assistent.data.db.SpaceDao
import uz.assistent.data.db.SpaceEntity
import uz.assistent.domain.ai.SpaceRepository
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.Space

@Singleton
class RoomSpaceRepository @Inject constructor(private val dao: SpaceDao) : SpaceRepository {

    override fun spaces(): Flow<List<Space>> = dao.observeSpaces().map { list -> list.map { it.toDomain() } }

    override suspend fun get(id: Long): Space? = dao.getById(id)?.toDomain()

    override suspend fun save(space: Space): Long {
        val entity = SpaceEntity(
            id = space.id,
            name = space.name,
            description = space.description,
            instructions = space.instructions,
            defaultFocus = space.defaultFocus.name,
            iconKey = space.iconKey,
            isBuiltin = space.isBuiltin,
            updatedAt = System.currentTimeMillis(),
        )
        return if (space.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            space.id
        }
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun ensureBuiltins() {
        if (dao.count() > 0) return
        val now = System.currentTimeMillis()
        dao.insertAll(
            listOf(
                SpaceEntity(
                    name = "Dasturchi / Code Architect",
                    description = "Toza kod, arxitektura, debugging va skriptlar",
                    instructions = "Sen tajribali Senior Software Engineer'san. Har doim ishlaydigan, zamonaviy va xavfsiz kod yoz, qisqa tushuntir va xatolarni aniq ko'rsat.",
                    defaultFocus = Focus.ALL.name,
                    iconKey = "code",
                    isBuiltin = true,
                    updatedAt = now,
                ),
                SpaceEntity(
                    name = "Tarjimon (UZ · RU · EN)",
                    description = "Tabiiy, kontekstga mos professional tarjima",
                    instructions = "Sen professional tarjimon va muharrirsan. Matnni ma'nosini yo'qotmasdan tabiiy va ravon tarjima qil, kerak bo'lsa terminlarni izohla.",
                    defaultFocus = Focus.ALL.name,
                    iconKey = "translate",
                    isBuiltin = true,
                    updatedAt = now - 1,
                ),
                SpaceEntity(
                    name = "Ilmiy tadqiqotchi",
                    description = "Maqolalar, chuqur tahlil va faktlarga asoslangan hisobot",
                    instructions = "Sen ilmiy tadqiqotchi yordamchisan. Dalillarga asoslan, har bir da'voga manba keltir, faraz va faktni ajratib ko'rsat.",
                    defaultFocus = Focus.ACADEMIC.name,
                    iconKey = "science",
                    isBuiltin = true,
                    updatedAt = now - 2,
                ),
                SpaceEntity(
                    name = "Biznes va Strategiya",
                    description = "Reja, tahlil, marketing matnlari va KPI",
                    instructions = "Sen biznes maslahatchi va strategsan. Amaliy rejalar, jadval ko'rinishidagi taqqoslashlar va aniq harakat qadamlarini ber.",
                    defaultFocus = Focus.FINANCE.name,
                    iconKey = "business",
                    isBuiltin = true,
                    updatedAt = now - 3,
                ),
                SpaceEntity(
                    name = "O'qituvchi / Repetitor",
                    description = "Murakkab mavzularni sodda tushuntirish va mashqlar",
                    instructions = "Sen sabrli va tushunarli o'qituvchisan. Mavzuni oddiy misollar bilan bosqichma-bosqich tushuntir va oxirida kichik tekshiruv savoli ber.",
                    defaultFocus = Focus.ALL.name,
                    iconKey = "school",
                    isBuiltin = true,
                    updatedAt = now - 4,
                ),
            ),
        )
    }

    private fun SpaceEntity.toDomain() = Space(
        id = id,
        name = name,
        description = description,
        instructions = instructions,
        defaultFocus = Focus.entries.firstOrNull { it.name == defaultFocus } ?: Focus.ALL,
        iconKey = iconKey,
        isBuiltin = isBuiltin,
        updatedAt = updatedAt,
    )
}
