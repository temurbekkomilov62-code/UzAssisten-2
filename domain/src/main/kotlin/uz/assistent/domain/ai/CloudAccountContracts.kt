package uz.assistent.domain.ai

import kotlinx.coroutines.flow.StateFlow

data class CloudAccountState(
    val isSignedIn: Boolean = false,
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val isSyncing: Boolean = false,
    val syncedMemoriesCount: Int = 0,
    val syncedSpacesCount: Int = 0,
    val syncedChatsCount: Int = 0,
    val lastSyncAtMillis: Long = 0L,
    val errorMessage: String = "",
)

interface CloudSyncManager {
    val accountState: StateFlow<CloudAccountState>
    suspend fun syncAllNow(): Result<Unit>
    suspend fun clearCloudError()
}
