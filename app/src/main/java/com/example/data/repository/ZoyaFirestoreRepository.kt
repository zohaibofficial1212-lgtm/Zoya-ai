package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationRecord
import com.example.data.model.AutomationStatus
import com.example.data.model.ChatMessage
import com.example.data.model.ConversationSession
import com.example.data.model.GestureAction
import com.example.data.model.GestureMapping
import com.example.data.model.GestureType
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MessageMode
import com.example.data.model.NoteCategory
import com.example.data.model.SmartReminder
import com.example.data.model.UserProfile
import com.example.data.model.ZoyaLanguage
import com.example.data.model.ZoyaNote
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

class ZoyaFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.GET, path, uid) }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val existing = userDoc(uid).get().await()
            if (!existing.exists()) {
                val cleanName = displayName.trim().ifBlank { "Commander" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "preferredLanguage" to ZoyaLanguage.ROMAN_URDU.name,
                    "voiceName" to "",
                    "voiceSpeed" to 1.0,
                    "voicePitch" to 1.05,
                    "memoryConsentEnabled" to true,
                    "biometricLockEnabled" to false,
                    "offlineFallbackEnabled" to true,
                    "darkThemeEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String? = null,
        preferredLanguage: ZoyaLanguage? = null,
        voiceName: String? = null,
        voiceSpeed: Double? = null,
        voicePitch: Double? = null,
        memoryConsentEnabled: Boolean? = null,
        biometricLockEnabled: Boolean? = null,
        offlineFallbackEnabled: Boolean? = null,
        darkThemeEnabled: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.let { updates["displayName"] = it.trim().ifBlank { "Commander" }.take(80) }
            preferredLanguage?.let { updates["preferredLanguage"] = it.name }
            voiceName?.let { updates["voiceName"] = it.take(120) }
            voiceSpeed?.let { updates["voiceSpeed"] = it.coerceIn(0.5, 2.0) }
            voicePitch?.let { updates["voicePitch"] = it.coerceIn(0.5, 2.0) }
            memoryConsentEnabled?.let { updates["memoryConsentEnabled"] = it }
            biometricLockEnabled?.let { updates["biometricLockEnabled"] = it }
            offlineFallbackEnabled?.let { updates["offlineFallbackEnabled"] = it }
            darkThemeEnabled?.let { updates["darkThemeEnabled"] = it }

            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Conversations & Messages ---

    fun observeConversations(userId: String): Flow<List<ConversationSession>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/conversations"
        emitAll(
            userDoc(uid).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ConversationSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        require(conversationId.isNotBlank())
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            userDoc(uid).collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun createConversation(
        userId: String,
        title: String,
        language: ZoyaLanguage
    ): Result<String> {
        val path = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = userDoc(uid).collection("conversations").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Zoya Session" }.take(120),
                "summary" to "Active conversation",
                "language" to language.name,
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessageToConversation(
        userId: String,
        conversationId: String,
        role: String,
        content: String,
        language: ZoyaLanguage,
        mode: MessageMode
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(conversationId.isNotBlank())
            val safeContent = content.trim().ifBlank { "..." }.take(16000)
            val convRef = userDoc(uid).collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            val msgPayload = mapOf(
                "userId" to uid,
                "role" to if (role == "user") "user" else "zoya",
                "content" to safeContent,
                "language" to language.name,
                "mode" to mode.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()
            convRef.update(
                mapOf(
                    "summary" to safeContent.take(180),
                    "messageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val convRef = userDoc(uid).collection("conversations").document(conversationId)
            val msgs = convRef.collection("messages").get().await()
            val batch = db.batch()
            msgs.documents.forEach { batch.delete(it.reference) }
            batch.delete(convRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Memories ---

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/memories"
        emitAll(
            userDoc(uid).collection("memories")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun addMemory(
        userId: String,
        category: MemoryCategory,
        content: String,
        pinned: Boolean = false
    ): Result<Unit> {
        val path = "users/$userId/memories"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val clean = content.trim().take(500)
            require(clean.isNotEmpty()) { "Memory content cannot be blank." }
            val docRef = userDoc(uid).collection("memories").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "category" to category.name,
                    "content" to clean,
                    "pinned" to pinned,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemoryPinned(userId: String, memoryId: String, pinned: Boolean): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("memories").document(memoryId).update(
                mapOf("pinned" to pinned, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("memories").document(memoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Notes & Documents ---

    fun observeNotes(userId: String): Flow<List<ZoyaNote>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/notes"
        emitAll(
            userDoc(uid).collection("notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ZoyaNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun addNote(
        userId: String,
        title: String,
        content: String,
        category: NoteCategory
    ): Result<Unit> {
        val path = "users/$userId/notes"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeTitle = title.trim().ifBlank { "Untitled Note" }.take(160)
            val docRef = userDoc(uid).collection("notes").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "content" to content.take(20000),
                    "category" to category.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        val path = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("notes").document(noteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Smart Reminders ---

    fun observeReminders(userId: String): Flow<List<SmartReminder>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/reminders"
        emitAll(
            userDoc(uid).collection("reminders")
                .orderBy("dueAtMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(SmartReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun addReminder(
        userId: String,
        title: String,
        details: String,
        dueAtMillis: Long
    ): Result<Unit> {
        val path = "users/$userId/reminders"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeTitle = title.trim().ifBlank { "Reminder" }.take(160)
            val docRef = userDoc(uid).collection("reminders").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "details" to details.take(500),
                    "dueAtMillis" to dueAtMillis.coerceAtLeast(0L),
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReminderCompleted(userId: String, reminderId: String, completed: Boolean): Result<Unit> {
        val path = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("reminders").document(reminderId).update(
                mapOf("completed" to completed, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(userId: String, reminderId: String): Result<Unit> {
        val path = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("reminders").document(reminderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Automation History & Routines ---

    fun observeAutomations(userId: String): Flow<List<AutomationRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/automations"
        emitAll(
            userDoc(uid).collection("automations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(AutomationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun logAutomation(
        userId: String,
        title: String,
        actionType: AutomationActionType,
        commandTrigger: String,
        targetPayload: String,
        status: AutomationStatus,
        requiresConfirmation: Boolean
    ): Result<Unit> {
        val path = "users/$userId/automations"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = userDoc(uid).collection("automations").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "Automation" }.take(120),
                    "actionType" to actionType.name,
                    "commandTrigger" to commandTrigger.take(160),
                    "targetPayload" to targetPayload.take(500),
                    "status" to status.name,
                    "requiresConfirmation" to requiresConfirmation,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Gesture Mappings ---

    fun observeGestureMappings(userId: String): Flow<List<GestureMapping>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/gesture_mappings"
        emitAll(
            userDoc(uid).collection("gesture_mappings")
                .snapshots()
                .map { snap -> snap.toObjects(GestureMapping::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun ensureDefaultGestures(userId: String): Result<Unit> {
        val path = "users/$userId/gesture_mappings"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val col = userDoc(uid).collection("gesture_mappings")
            val existing = col.get().await()
            if (existing.isEmpty) {
                val defaults = listOf(
                    GestureType.OPEN_PALM to GestureAction.ACTIVATE_GESTURE_MODE,
                    GestureType.THUMBS_UP to GestureAction.CONFIRM_ACTION,
                    GestureType.PEACE_SIGN to GestureAction.OPEN_VOICE,
                    GestureType.SWIPE_LEFT to GestureAction.NEXT_SCREEN,
                    GestureType.SWIPE_RIGHT to GestureAction.PREV_SCREEN,
                    GestureType.PINCH to GestureAction.PLAY_PAUSE_MEDIA
                )
                val batch = db.batch()
                defaults.forEach { (gesture, action) ->
                    val ref = col.document(gesture.name.lowercase())
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "gestureKey" to gesture.name,
                            "actionKey" to action.name,
                            "enabled" to true,
                            "calibrated" to false,
                            "sensitivity" to 0.72,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGestureMapping(
        userId: String,
        gestureId: String,
        action: GestureAction? = null,
        enabled: Boolean? = null,
        calibrated: Boolean? = null,
        sensitivity: Double? = null
    ): Result<Unit> {
        val path = "users/$userId/gesture_mappings/$gestureId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            action?.let { updates["actionKey"] = it.name }
            enabled?.let { updates["enabled"] = it }
            calibrated?.let { updates["calibrated"] = it }
            sensitivity?.let { updates["sensitivity"] = it.coerceIn(0.1, 1.0) }
            userDoc(uid).collection("gesture_mappings").document(gestureId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Privacy: Clear User Data ---

    suspend fun clearCollection(userId: String, collectionName: String): Result<Unit> {
        val path = "users/$userId/$collectionName"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val snap = userDoc(uid).collection(collectionName).get().await()
            val batch = db.batch()
            snap.documents.forEach { doc -> batch.delete(doc.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllConversations(userId: String): Result<Unit> {
        val path = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val convs = userDoc(uid).collection("conversations").get().await()
            for (conv in convs.documents) {
                val msgs = conv.reference.collection("messages").get().await()
                val batch = db.batch()
                msgs.documents.forEach { batch.delete(it.reference) }
                batch.delete(conv.reference)
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logAndRethrow(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
