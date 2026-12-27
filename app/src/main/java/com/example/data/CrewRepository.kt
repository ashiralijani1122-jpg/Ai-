package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class CrewRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to sync CrewCall data.")

    private fun handleStreamError(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    // ---- USER PROFILE ----

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleStreamError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed; refusing cross-user write." }
            val docRef = db.collection("users").document(userId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Creator" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredLanguage" to PreferredLanguage.AUTO.name,
                    "ttsRate" to 1.0,
                    "voiceEnabled" to true,
                    "rememberHistory" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileSettings(
        userId: String,
        preferredLanguage: PreferredLanguage? = null,
        ttsRate: Double? = null,
        voiceEnabled: Boolean? = null,
        rememberHistory: Boolean? = null,
        youtubeHandle: String? = null,
        youtubeChannelTitle: String? = null,
        youtubeSubscribers: String? = null,
        activeWorkspaceId: String? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed; refusing cross-user write." }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            preferredLanguage?.let { updates["preferredLanguage"] = it.name }
            ttsRate?.let { updates["ttsRate"] = it.coerceIn(0.5, 2.0) }
            voiceEnabled?.let { updates["voiceEnabled"] = it }
            rememberHistory?.let { updates["rememberHistory"] = it }
            youtubeHandle?.let { updates["youtubeHandle"] = it.trim().take(120) }
            youtubeChannelTitle?.let { updates["youtubeChannelTitle"] = it.trim().take(120) }
            youtubeSubscribers?.let { updates["youtubeSubscribers"] = it.trim().take(60) }
            activeWorkspaceId?.let { updates["activeWorkspaceId"] = it.trim().take(128) }
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- INDEPENDENT AGENT MESSAGES ----

    fun observeMessages(userId: String): Flow<List<AgentMessage>> = flow {
        val path = "users/$userId/messages"
        emitAll(
            db.collection("users").document(userId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AgentMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun addMessage(
        userId: String,
        agentId: AgentId,
        role: String,
        text: String,
        sources: List<String> = emptyList(),
        actionTag: String = ""
    ): Result<String> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed; refusing cross-user write." }
            val trimmedText = text.trim().take(16000)
            require(trimmedText.isNotEmpty()) { "Message text cannot be blank." }
            val safeRole = if (role in listOf("USER", "AGENT", "SYSTEM")) role else "USER"
            val docRef = db.collection("users").document(userId).collection("messages").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "agentId" to agentId.name,
                "role" to safeRole,
                "text" to trimmedText,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (sources.isNotEmpty()) {
                payload["sources"] = sources.take(10).map { it.take(400) }
            }
            if (actionTag.isNotBlank()) {
                payload["actionTag"] = actionTag.take(80)
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMessages(userId: String): Result<Unit> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            val snap = db.collection("users").document(userId).collection("messages").get().await()
            val batch = db.batch()
            snap.documents.take(450).forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- TASKS & DELEGATIONS ----

    fun observeTasks(userId: String): Flow<List<AgentTask>> = flow {
        val path = "users/$userId/tasks"
        emitAll(
            db.collection("users").document(userId).collection("tasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AgentTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun createTask(
        userId: String,
        agentId: AgentId,
        title: String,
        summary: String = "",
        status: String = "RUNNING"
    ): Result<String> {
        val path = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            val safeTitle = title.trim().ifBlank { "Agent Task" }.take(160)
            val safeStatus = if (status in listOf("QUEUED", "RUNNING", "WAITING_APPROVAL", "COMPLETED", "CANCELLED", "FAILED")) {
                status
            } else "QUEUED"
            val docRef = db.collection("users").document(userId).collection("tasks").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "agentId" to agentId.name,
                    "title" to safeTitle,
                    "summary" to summary.trim().take(4000),
                    "status" to safeStatus,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(
        userId: String,
        taskId: String,
        status: String,
        summary: String
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            require(taskId.isNotBlank()) { "Task ID is required." }
            val safeStatus = if (status in listOf("QUEUED", "RUNNING", "WAITING_APPROVAL", "COMPLETED", "CANCELLED", "FAILED")) {
                status
            } else "COMPLETED"
            db.collection("users").document(userId).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "status" to safeStatus,
                        "summary" to summary.trim().take(4000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllTasks(userId: String): Result<Unit> {
        val path = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            val snap = db.collection("users").document(userId).collection("tasks").get().await()
            val batch = db.batch()
            snap.documents.take(450).forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- YOUTUBE AUDITS ----

    fun observeYouTubeAudits(userId: String): Flow<List<YouTubeAudit>> = flow {
        val path = "users/$userId/youtube_audits"
        emitAll(
            db.collection("users").document(userId).collection("youtube_audits")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(YouTubeAudit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun saveYouTubeAudit(userId: String, score: LiveTitleScore): Result<String> {
        val path = "users/$userId/youtube_audits"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            val safeTitle = score.title.trim().take(200)
            require(safeTitle.isNotEmpty()) { "Title cannot be blank." }
            val docRef = db.collection("users").document(userId).collection("youtube_audits").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "videoTitle" to safeTitle,
                "seoScore" to score.seoPercent.coerceIn(0, 100),
                "ctrScore" to score.ctrPercent.coerceIn(0, 100),
                "verdict" to score.verdict.trim().ifBlank { "Analyzed" }.take(160),
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (score.whatsRight.isNotEmpty()) payload["whatsRight"] = score.whatsRight.take(8).map { it.take(240) }
            if (score.whatsWrong.isNotEmpty()) payload["whatsWrong"] = score.whatsWrong.take(8).map { it.take(240) }
            val bestAlt = score.alternativeTitles.firstOrNull().orEmpty().trim()
            if (bestAlt.isNotEmpty()) payload["suggestedTitle"] = bestAlt.take(200)
            if (score.suggestedTags.isNotEmpty()) payload["suggestedTags"] = score.suggestedTags.take(15).map { it.take(60) }
            if (score.hookTip.isNotBlank()) payload["hookTip"] = score.hookTip.trim().take(800)
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteYouTubeAudit(userId: String, auditId: String): Result<Unit> {
        val path = "users/$userId/youtube_audits/$auditId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            db.collection("users").document(userId).collection("youtube_audits").document(auditId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- REAL-TIME MULTI-USER COLLABORATIVE WORKSPACES ----

    fun observeMyWorkspaces(userId: String): Flow<List<WorkspaceRoom>> = flow {
        val path = "workspaces"
        emitAll(
            db.collection("workspaces")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WorkspaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleStreamError(error, userId, path)
                    throw error
                }
        )
    }

    fun observeWorkspace(workspaceId: String, userId: String): Flow<WorkspaceRoom?> = flow {
        val path = "workspaces/$workspaceId"
        emitAll(
            db.collection("workspaces").document(workspaceId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WorkspaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleStreamError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun createWorkspace(
        userId: String,
        displayName: String,
        roomName: String,
        initialTitle: String = "",
        initialScript: String = ""
    ): Result<WorkspaceRoom> {
        val code = "CREW-${Random.nextInt(1000, 9999)}"
        val path = "workspaces/$code"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            val safeName = roomName.trim().ifBlank { "Creator Room" }.take(80)
            val safeEditor = displayName.trim().ifBlank { "Creator" }.take(80)
            val payload = mapOf(
                "ownerId" to uid,
                "name" to safeName,
                "joinCode" to code,
                "memberUids" to listOf(uid),
                "activeScript" to initialScript.take(16000),
                "videoTitle" to initialTitle.take(200),
                "editPlan" to "",
                "researchNotes" to "",
                "lastEditedBy" to safeEditor,
                "lastEditedAgent" to "Nova",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("workspaces").document(code).set(payload).await()
            updateProfileSettings(userId = userId, activeWorkspaceId = code)
            Result.success(
                WorkspaceRoom(
                    id = code,
                    ownerId = uid,
                    name = safeName,
                    joinCode = code,
                    memberUids = listOf(uid),
                    activeScript = initialScript,
                    videoTitle = initialTitle,
                    lastEditedBy = safeEditor,
                    lastEditedAgent = "Nova"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinWorkspaceByCode(userId: String, rawCode: String): Result<String> {
        val cleanCode = rawCode.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        if (cleanCode.length < 4 || cleanCode.length > 20) {
            return Result.failure(IllegalArgumentException("Enter a valid room code like CREW-4821."))
        }
        val path = "workspaces/$cleanCode"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Account changed." }
            val docRef = db.collection("workspaces").document(cleanCode)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(NoSuchElementException("Room '$cleanCode' was not found."))
            }
            val currentMembers = (snap.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            if (uid !in currentMembers) {
                if (currentMembers.size >= 20) {
                    return Result.failure(IllegalStateException("This room has reached its 20-member limit."))
                }
                docRef.update(
                    mapOf(
                        "memberUids" to currentMembers + uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            updateProfileSettings(userId = userId, activeWorkspaceId = cleanCode)
            Result.success(cleanCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceContent(
        workspaceId: String,
        editorName: String,
        agentName: String,
        videoTitle: String? = null,
        activeScript: String? = null,
        editPlan: String? = null,
        researchNotes: String? = null
    ): Result<Unit> {
        val path = "workspaces/$workspaceId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "lastEditedBy" to editorName.trim().ifBlank { "Creator" }.take(80),
                "lastEditedAgent" to agentName.trim().ifBlank { "Manual" }.take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            videoTitle?.let { updates["videoTitle"] = it.take(200) }
            activeScript?.let { updates["activeScript"] = it.take(16000) }
            editPlan?.let { updates["editPlan"] = it.take(8000) }
            researchNotes?.let { updates["researchNotes"] = it.take(12000) }
            db.collection("workspaces").document(workspaceId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
