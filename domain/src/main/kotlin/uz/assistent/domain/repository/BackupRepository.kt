package uz.assistent.domain.repository

/** Ilova va mini-app o'rtasida JSON zaxira nusxasini eksport/import qilish. */
interface BackupRepository {
    /** Barcha suhbatlar, xotira, eslatmalar va sozlamalarni JSON ko'rinishida qaytaradi. */
    suspend fun exportJson(): String

    /** JSON zaxira nusxasini tiklaydi. Qaytadi: tiklangan suhbatlar soni. */
    suspend fun importJson(raw: String): Int
}
