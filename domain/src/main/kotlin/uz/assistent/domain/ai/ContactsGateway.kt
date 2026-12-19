package uz.assistent.domain.ai

data class ContactMatch(
    val name: String,
    val phoneNumber: String,
)

sealed interface ContactSearchResult {
    data object PermissionDenied : ContactSearchResult
    data class Found(val matches: List<ContactMatch>) : ContactSearchResult
    data class Error(val message: String) : ContactSearchResult
}

/** Telefondagi kontaktlarni ism bo'yicha qidirish interfeysi. */
interface ContactsGateway {
    fun hasReadPermission(): Boolean
    suspend fun searchByName(query: String): ContactSearchResult
}
