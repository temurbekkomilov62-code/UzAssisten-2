package uz.assistent.data.cloud

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import uz.assistent.domain.ai.CloudAccountState
import uz.assistent.domain.ai.CloudSyncManager
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.SpaceRepository
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.Space
import uz.assistent.domain.repository.SettingsRepository

@Singleton
class FirestoreCloudSyncManager @Inject constructor(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val memoryRepository: MemoryRepository,
    private val spaceRepository: SpaceRepository,
    private val conversationRepository: ConversationRepository,
    private val settingsRepository: SettingsRepository,
) : CloudSyncManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var observerJobs: List<Job> = emptyList()
    private var activeObservedUid: String? = null

    private val _accountState = MutableStateFlow(CloudAccountState())
    override val accountState: StateFlow<CloudAccountState> = _accountState.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        if (user != null && user.uid.isNotBlank()) {
            val uid = user.uid
            _accountState.update { cur ->
                cur.copy(
                    isSignedIn = true,
                    uid = uid,
                    displayName = user.displayName.orEmpty().ifBlank { "UzAssistent User" },
                    email = user.email.orEmpty(),
                    photoUrl = user.photoUrl?.toString(),
                    errorMessage = "",
                )
            }
            if (activeObservedUid != uid) {
                startUserObservers(uid)
                scope.launch { syncAllNow() }
            }
        } else {
            stopUserObservers()
            _accountState.value = CloudAccountState()
        }
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun startUserObservers(uid: String) {
        stopUserObservers()
        activeObservedUid = uid

        val memJob = scope.launch {
            val path = "users/$uid/memories"
            db.collection("users").document(uid).collection("memories")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path, auth)
                        _accountState.update { it.copy(errorMessage = root.localizedMessage ?: "Cloud sync error") }
                    }
                }
                .collect { items ->
                    _accountState.update { it.copy(syncedMemoriesCount = items.size) }
                }
        }

        val spaceJob = scope.launch {
            val path = "users/$uid/spaces"
            db.collection("users").document(uid).collection("spaces")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreSpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path, auth)
                    }
                }
                .collect { items ->
                    _accountState.update { it.copy(syncedSpacesCount = items.size) }
                }
        }

        val convJob = scope.launch {
            val path = "users/$uid/conversations"
            db.collection("users").document(uid).collection("conversations")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreConversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path, auth)
                    }
                }
                .collect { items ->
                    _accountState.update { it.copy(syncedChatsCount = items.size) }
                }
        }

        observerJobs = listOf(memJob, spaceJob, convJob)
    }

    private fun stopUserObservers() {
        observerJobs.forEach { it.cancel() }
        observerJobs = emptyList()
        activeObservedUid = null
    }

    override suspend fun clearCloudError() {
        _accountState.update { it.copy(errorMessage = "") }
    }

    override suspend fun syncAllNow(): Result<Unit> = syncMutex.withLock {
        val currentUser = auth.currentUser
        if (currentUser == null || currentUser.uid.isBlank()) {
            return Result.failure(IllegalStateException("Google akkauntga kirilmagan"))
        }
        val uid = currentUser.uid
        _accountState.update { it.copy(isSyncing = true, errorMessage = "") }

        return try {
            // 1. Upsert user profile document
            upsertProfile(uid)

            // 2. Bidirectional sync for Memories
            syncMemories(uid)

            // 3. Bidirectional sync for Custom Spaces
            syncSpaces(uid)

            // 4. Push top 30 Conversation summaries
            syncConversations(uid)

            _accountState.update {
                it.copy(
                    isSyncing = false,
                    lastSyncAtMillis = System.currentTimeMillis(),
                    errorMessage = "",
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            _accountState.update { it.copy(isSyncing = false) }
            throw e
        } catch (e: Exception) {
            Log.w("CloudSync", "Sync failed: ${e.message}", e)
            _accountState.update {
                it.copy(
                    isSyncing = false,
                    errorMessage = e.localizedMessage ?: "Sinxronizatsiya xatosi",
                )
            }
            Result.failure(e)
        }
    }

    private suspend fun upsertProfile(uid: String) {
        val user = auth.currentUser ?: return
        val docRef = db.collection("users").document(uid)
        val path = docRef.path
        val appSettings = settingsRepository.settings.first()
        val lang = appSettings.language.name.takeIf { it in setOf("SYSTEM", "UZ", "RU", "EN") } ?: "UZ"
        val displayName = user.displayName.orEmpty().trim().take(80).ifBlank { "UzAssistent User" }
        val email = user.email.orEmpty().trim().take(120)
        val photo = user.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotBlank() }

        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photo,
                    "preferredLanguage" to lang,
                    "agentToolsEnabled" to appSettings.agentToolsEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photo,
                    "preferredLanguage" to lang,
                    "agentToolsEnabled" to appSettings.agentToolsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            throw e
        }
    }

    private suspend fun syncMemories(uid: String) {
        val colPath = "users/$uid/memories"
        val colRef = db.collection("users").document(uid).collection("memories")
        try {
            val remoteList = colRef.get().await()
                .toObjects(FirestoreMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localList = memoryRepository.snapshot()

            // Pull cloud memories missing locally
            val localFactsLower = localList.map { it.fact.trim().lowercase() }.toSet()
            remoteList.forEach { remote ->
                val clean = remote.fact.trim()
                if (clean.isNotBlank() && clean.lowercase() !in localFactsLower) {
                    memoryRepository.add(clean)
                }
            }

            // Push local memories to Firestore
            val updatedLocal = memoryRepository.snapshot()
            val remoteByDocId = remoteList.associateBy { it.id }
            val remoteFactsLower = remoteList.map { it.fact.trim().lowercase() }.toSet()
            updatedLocal.take(80).forEach { mem ->
                val fact = mem.fact.trim().take(500)
                if (fact.isBlank()) return@forEach
                val docId = "mem_${mem.id}"
                val existingRemote = remoteByDocId[docId]
                if (existingRemote == null && fact.lowercase() !in remoteFactsLower) {
                    colRef.document(docId).set(
                        mapOf(
                            "userId" to uid,
                            "fact" to fact,
                            "localId" to mem.id,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                } else if (existingRemote != null && existingRemote.fact != fact) {
                    colRef.document(docId).update(
                        mapOf(
                            "fact" to fact,
                            "localId" to mem.id,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath, auth)
            throw e
        }
    }

    private suspend fun syncSpaces(uid: String) {
        val colPath = "users/$uid/spaces"
        val colRef = db.collection("users").document(uid).collection("spaces")
        try {
            val remoteList = colRef.get().await()
                .toObjects(FirestoreSpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val localList = spaceRepository.spaces().first()

            val localNames = localList.map { it.name.trim().lowercase() }.toSet()
            remoteList.forEach { remote ->
                if (!remote.builtinFlag && remote.name.isNotBlank() && remote.name.trim().lowercase() !in localNames) {
                    val focus = Focus.entries.firstOrNull { it.name == remote.defaultFocus } ?: Focus.ALL
                    spaceRepository.save(
                        Space(
                            name = remote.name.take(80),
                            description = remote.description.take(300),
                            instructions = remote.instructions.take(4000),
                            defaultFocus = focus,
                            iconKey = remote.iconKey.ifBlank { "spark" }.take(40),
                            isBuiltin = false,
                        ),
                    )
                }
            }

            val customLocal = spaceRepository.spaces().first().filter { !it.isBuiltin }
            val remoteById = remoteList.associateBy { it.id }
            customLocal.take(40).forEach { space ->
                val docId = "space_${space.id}"
                val name = space.name.trim().take(80).ifBlank { "Space" }
                val desc = space.description.trim().take(300)
                val instr = space.instructions.trim().take(4000).ifBlank { name }
                val focus = space.defaultFocus.name
                val icon = space.iconKey.trim().take(40).ifBlank { "spark" }
                val existingRemote = remoteById[docId]
                if (existingRemote == null) {
                    colRef.document(docId).set(
                        mapOf(
                            "userId" to uid,
                            "name" to name,
                            "description" to desc,
                            "instructions" to instr,
                            "defaultFocus" to focus,
                            "iconKey" to icon,
                            "builtinFlag" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                } else {
                    colRef.document(docId).update(
                        mapOf(
                            "name" to name,
                            "description" to desc,
                            "instructions" to instr,
                            "defaultFocus" to focus,
                            "iconKey" to icon,
                            "builtinFlag" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath, auth)
            throw e
        }
    }

    private suspend fun syncConversations(uid: String) {
        val colPath = "users/$uid/conversations"
        val colRef = db.collection("users").document(uid).collection("conversations")
        try {
            val existingIds = colRef.get().await().documents.map { it.id }.toSet()
            val conversations = conversationRepository.conversations().first().take(30)
            conversations.forEach { conv ->
                val docId = "conv_${conv.id}"
                val msgs = conversationRepository.history(conv.id)
                val preview = msgs.lastOrNull()?.content.orEmpty().trim().take(1000)
                val title = conv.title.trim().take(200).ifBlank { "Suhbat" }
                val msgCount = msgs.size.coerceIn(0, 10_000)
                if (docId !in existingIds) {
                    colRef.document(docId).set(
                        mapOf(
                            "userId" to uid,
                            "title" to title,
                            "pinned" to conv.pinned,
                            "lastPreview" to preview,
                            "messageCount" to msgCount,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                } else {
                    colRef.document(docId).update(
                        mapOf(
                            "title" to title,
                            "pinned" to conv.pinned,
                            "lastPreview" to preview,
                            "messageCount" to msgCount,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath, auth)
            throw e
        }
    }
}
