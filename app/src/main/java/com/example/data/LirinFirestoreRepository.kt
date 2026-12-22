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
import org.json.JSONArray
import org.json.JSONObject

class LirinFirestoreRepository(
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
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder a tus datos.")

    private fun checkUserMatch(userId: String) {
        val uid = requireUserId()
        check(uid == userId) { "La sesión activa cambió; operación cancelada." }
    }

    // --- PERFIL DE USUARIO ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        checkUserMatch(userId)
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
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileExists(
        userId: String,
        displayName: String,
        email: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            checkUserMatch(userId)
            val docRef = db.collection("users").document(userId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Usuario LIRIN" }.take(60)
                val safeEmail = email?.trim()?.take(120)
                val payload = mapOf(
                    "userId" to userId,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "preferredTone" to "cercano",
                    "dataSaverDefault" to true,
                    "shortResponsesDefault" to false,
                    "largeTextEnabled" to false,
                    "privacyConsentAccepted" to true,
                    "estimatedBytesSaved" to 0L,
                    "estimatedBytesUsed" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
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

    suspend fun updateProfilePreferences(
        userId: String,
        displayName: String? = null,
        preferredTone: String? = null,
        dataSaverDefault: Boolean? = null,
        shortResponsesDefault: Boolean? = null,
        largeTextEnabled: Boolean? = null,
        privacyConsentAccepted: Boolean? = null,
        estimatedBytesSaved: Long? = null,
        estimatedBytesUsed: Long? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            checkUserMatch(userId)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.trim()?.take(60)?.takeIf { it.isNotEmpty() }?.let {
                updates["displayName"] = it
            }
            preferredTone?.takeIf { it in setOf("cercano", "profesional", "academico", "conciso") }?.let {
                updates["preferredTone"] = it
            }
            dataSaverDefault?.let { updates["dataSaverDefault"] = it }
            shortResponsesDefault?.let { updates["shortResponsesDefault"] = it }
            largeTextEnabled?.let { updates["largeTextEnabled"] = it }
            privacyConsentAccepted?.let { updates["privacyConsentAccepted"] = it }
            estimatedBytesSaved?.let { updates["estimatedBytesSaved"] = it.coerceIn(0L, 10_000_000_000L) }
            estimatedBytesUsed?.let { updates["estimatedBytesUsed"] = it.coerceIn(0L, 10_000_000_000L) }

            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- CEREBRO (CONVERSACIONES Y MENSAJES) ---

    fun observeConversations(userId: String): Flow<List<BrainConversation>> = flow {
        checkUserMatch(userId)
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users").document(userId).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BrainConversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, userId, path)
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<BrainMessage>> = flow {
        checkUserMatch(userId)
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BrainMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun createConversation(
        userId: String,
        title: String,
        mode: BrainMode
    ): Result<String> {
        val path = "users/$userId/conversations"
        return try {
            checkUserMatch(userId)
            val docRef = db.collection("users").document(userId).collection("conversations").document()
            val payload = mapOf(
                "userId" to userId,
                "title" to title.trim().ifBlank { "Nueva conversación" }.take(120),
                "mode" to mode.key,
                "lastMessagePreview" to "",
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

    suspend fun addMessage(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        modelUsed: String,
        thinkingMode: Boolean,
        syncedFromDraft: Boolean,
        mode: BrainMode,
        updateTitleIfFirst: String? = null
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId/messages"
        return try {
            checkUserMatch(userId)
            val convRef = db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            val safeText = text.trim().ifBlank { "..." }.take(12000)

            val msgPayload = mapOf(
                "userId" to userId,
                "role" to (if (role == "model") "model" else "user"),
                "text" to safeText,
                "modelUsed" to modelUsed.take(80),
                "thinkingMode" to thinkingMode,
                "syncedFromDraft" to syncedFromDraft,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()

            val convUpdates = mutableMapOf<String, Any>(
                "mode" to mode.key,
                "lastMessagePreview" to safeText.replace("\n", " ").take(240),
                "messageCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updateTitleIfFirst.isNullOrBlank()) {
                convUpdates["title"] = updateTitleIfFirst.trim().take(120)
            }
            convRef.update(convUpdates).await()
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
            checkUserMatch(userId)
            val convRef = db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
            val messages = convRef.collection("messages").get().await()
            for (doc in messages.documents) {
                doc.reference.delete().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- VIDEO ---

    fun observeVideos(userId: String): Flow<List<VideoProject>> = flow {
        checkUserMatch(userId)
        val path = "users/$userId/videos"
        emitAll(
            db.collection("users").document(userId).collection("videos")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun saveVideoProject(userId: String, project: VideoProject): Result<String> {
        val path = "users/$userId/videos"
        return try {
            checkUserMatch(userId)
            val docRef = db.collection("users").document(userId).collection("videos").document()
            val payload = mapOf(
                "userId" to userId,
                "prompt" to project.prompt.trim().ifBlank { "Video" }.take(1000),
                "style" to project.style,
                "aspectRatio" to project.aspectRatio,
                "durationSeconds" to project.durationSeconds.coerceIn(4L, 15L),
                "status" to project.status,
                "storyboardSummary" to project.storyboardSummary.take(6000),
                "sceneCaptions" to project.sceneCaptions.take(12).map { it.take(300) },
                "videoSummary" to project.videoSummary.take(4000),
                "qualityMode" to project.qualityMode,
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

    suspend fun deleteVideoProject(userId: String, videoId: String): Result<Unit> {
        val path = "users/$userId/videos/$videoId"
        return try {
            checkUserMatch(userId)
            db.collection("users").document(userId).collection("videos").document(videoId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- VOCES ---

    fun observeVoices(userId: String): Flow<List<VoiceClip>> = flow {
        checkUserMatch(userId)
        val path = "users/$userId/voices"
        emitAll(
            db.collection("users").document(userId).collection("voices")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VoiceClip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun saveVoiceClip(userId: String, clip: VoiceClip): Result<String> {
        val path = "users/$userId/voices"
        return try {
            checkUserMatch(userId)
            val docRef = db.collection("users").document(userId).collection("voices").document()
            val payload = mapOf(
                "userId" to userId,
                "title" to clip.title.trim().ifBlank { "Audio LIRIN" }.take(120),
                "transcript" to clip.transcript.trim().ifBlank { "..." }.take(6000),
                "voiceProfile" to clip.voiceProfile.take(60),
                "kind" to (if (clip.kind == "vivo") "vivo" else "tts"),
                "speechRate" to clip.speechRate.coerceIn(0.5, 2.0),
                "speechPitch" to clip.speechPitch.coerceIn(0.5, 2.0),
                "localFileName" to clip.localFileName.take(160),
                "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteVoiceClip(userId: String, voiceId: String): Result<Unit> {
        val path = "users/$userId/voices/$voiceId"
        return try {
            checkUserMatch(userId)
            db.collection("users").document(userId).collection("voices").document(voiceId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ESTUDIOS ---

    fun observeStudySessions(userId: String): Flow<List<StudySession>> = flow {
        checkUserMatch(userId)
        val path = "users/$userId/studySessions"
        emitAll(
            db.collection("users").document(userId).collection("studySessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StudySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun saveStudySession(userId: String, session: StudySession): Result<String> {
        val path = "users/$userId/studySessions"
        return try {
            checkUserMatch(userId)
            val docRef = db.collection("users").document(userId).collection("studySessions").document()
            val payload = mapOf(
                "userId" to userId,
                "topic" to session.topic.trim().ifBlank { "Tema de estudio" }.take(140),
                "level" to session.level,
                "summary" to session.summary.take(8000),
                "stepByStepGuide" to session.stepByStepGuide.take(8000),
                "flashcards" to session.flashcards.take(20).map {
                    mapOf("front" to it.front.take(400), "back" to it.back.take(600))
                },
                "quizQuestions" to session.quizQuestions.take(15).map { q ->
                    mapOf(
                        "question" to q.question.take(500),
                        "options" to q.options.take(6),
                        "correctIndex" to q.correctIndex,
                        "explanation" to q.explanation.take(600),
                        "selectedIndex" to q.selectedIndex
                    )
                },
                "studyPlanTasks" to session.studyPlanTasks.take(20).map { t ->
                    mapOf("title" to t.title.take(200), "completed" to t.completed)
                },
                "completedQuizzes" to session.completedQuizzes.coerceIn(0L, 1000L),
                "bestScorePercent" to session.bestScorePercent.coerceIn(0L, 100L),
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

    suspend fun updateStudyProgress(
        userId: String,
        sessionId: String,
        quizQuestions: List<StudyQuizQuestion>,
        studyPlanTasks: List<StudyTaskItem>,
        completedQuizzes: Long,
        bestScorePercent: Long
    ): Result<Unit> {
        val path = "users/$userId/studySessions/$sessionId"
        return try {
            checkUserMatch(userId)
            val updates = mapOf(
                "quizQuestions" to quizQuestions.take(15).map { q ->
                    mapOf(
                        "question" to q.question.take(500),
                        "options" to q.options.take(6),
                        "correctIndex" to q.correctIndex,
                        "explanation" to q.explanation.take(600),
                        "selectedIndex" to q.selectedIndex
                    )
                },
                "studyPlanTasks" to studyPlanTasks.take(20).map { t ->
                    mapOf("title" to t.title.take(200), "completed" to t.completed)
                },
                "completedQuizzes" to completedQuizzes.coerceIn(0L, 1000L),
                "bestScorePercent" to bestScorePercent.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(userId)
                .collection("studySessions").document(sessionId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudySession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/studySessions/$sessionId"
        return try {
            checkUserMatch(userId)
            db.collection("users").document(userId)
                .collection("studySessions").document(sessionId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- EXPORTACIÓN Y BORRADO COMPLETO DE DATOS ---

    suspend fun exportAllUserDataJson(userId: String): Result<String> {
        val path = "users/$userId"
        return try {
            checkUserMatch(userId)
            val userDoc = db.collection("users").document(userId).get().await()
            val conversationsSnap = db.collection("users").document(userId).collection("conversations").get().await()
            val videosSnap = db.collection("users").document(userId).collection("videos").get().await()
            val voicesSnap = db.collection("users").document(userId).collection("voices").get().await()
            val studiesSnap = db.collection("users").document(userId).collection("studySessions").get().await()

            val convArray = JSONArray()
            for (conv in conversationsSnap.documents) {
                val msgsSnap = conv.reference.collection("messages").get().await()
                val msgArray = JSONArray()
                for (m in msgsSnap.documents) {
                    msgArray.put(JSONObject(m.data ?: emptyMap<String, Any>()))
                }
                val convJson = JSONObject(conv.data ?: emptyMap<String, Any>())
                convJson.put("id", conv.id)
                convJson.put("messages", msgArray)
                convArray.put(convJson)
            }

            val root = JSONObject().apply {
                put("app", "LIRIN AI")
                put("userId", userId)
                put("profile", JSONObject(userDoc.data ?: emptyMap<String, Any>()))
                put("conversations", convArray)
                put("videos", JSONArray(videosSnap.documents.map { it.data ?: emptyMap<String, Any>() }))
                put("voices", JSONArray(voicesSnap.documents.map { it.data ?: emptyMap<String, Any>() }))
                put("studySessions", JSONArray(studiesSnap.documents.map { it.data ?: emptyMap<String, Any>() }))
            }
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            checkUserMatch(userId)
            val userRef = db.collection("users").document(userId)
            val convs = userRef.collection("conversations").get().await()
            for (c in convs.documents) {
                val msgs = c.reference.collection("messages").get().await()
                for (m in msgs.documents) m.reference.delete().await()
                c.reference.delete().await()
            }
            val videos = userRef.collection("videos").get().await()
            for (v in videos.documents) v.reference.delete().await()
            val voices = userRef.collection("voices").get().await()
            for (v in voices.documents) v.reference.delete().await()
            val studies = userRef.collection("studySessions").get().await()
            for (s in studies.documents) s.reference.delete().await()
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, userId: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(toLog, OperationType.LIST, path)
        }
    }
}
