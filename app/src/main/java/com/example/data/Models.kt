package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class BrainMode(
    val key: String,
    val label: String,
    val subtitle: String
) {
    GENERAL("general", "Equilibrado", "Rápido e inteligente"),
    PROFUNDO("profundo", "Razonamiento profundo", "Análisis complejo paso a paso"),
    RAPIDO("rapido", "Rápido / Ahorro", "Respuestas ligeras y breves");

    companion object {
        fun fromKey(raw: String?): BrainMode =
            entries.firstOrNull { it.key == raw } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val preferredTone: String = "cercano",
    val dataSaverDefault: Boolean = true,
    val shortResponsesDefault: Boolean = false,
    val largeTextEnabled: Boolean = false,
    val privacyConsentAccepted: Boolean = true,
    val estimatedBytesSaved: Long = 0L,
    val estimatedBytesUsed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BrainConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val mode: String = "general",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BrainMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val modelUsed: String = "",
    val thinkingMode: Boolean = false,
    val syncedFromDraft: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val style: String = "cinematografico",
    val aspectRatio: String = "16:9",
    val durationSeconds: Long = 8L,
    val status: String = "listo",
    val storyboardSummary: String = "",
    val sceneCaptions: List<String> = emptyList(),
    val videoSummary: String = "",
    val qualityMode: String = "ahorro",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoiceClip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val transcript: String = "",
    val voiceProfile: String = "Aoede (Cálida)",
    val kind: String = "tts",
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    val localFileName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyFlashcard(
    val front: String = "",
    val back: String = ""
)

@Keep
@IgnoreExtraProperties
data class StudyQuizQuestion(
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Long = 0L,
    val explanation: String = "",
    val selectedIndex: Long = -1L
)

@Keep
@IgnoreExtraProperties
data class StudyTaskItem(
    val title: String = "",
    val completed: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class StudySession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val topic: String = "",
    val level: String = "intermedio",
    val summary: String = "",
    val stepByStepGuide: String = "",
    val flashcards: List<StudyFlashcard> = emptyList(),
    val quizQuestions: List<StudyQuizQuestion> = emptyList(),
    val studyPlanTasks: List<StudyTaskItem> = emptyList(),
    val completedQuizzes: Long = 0L,
    val bestScorePercent: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
