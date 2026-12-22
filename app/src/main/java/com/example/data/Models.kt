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
    INTERNET("internet", "Internet y Noticias", "Búsqueda web real con fuentes y fecha"),
    GENERAL("general", "Equilibrado", "Rápido e inteligente"),
    PROFUNDO("profundo", "Razonamiento profundo", "Análisis complejo paso a paso"),
    RAPIDO("rapido", "Rápido / Ahorro", "Respuestas ligeras y breves");

    companion object {
        fun fromKey(raw: String?): BrainMode =
            entries.firstOrNull { it.key == raw } ?: INTERNET
    }
}

enum class VideoGenre(
    val key: String,
    val title: String,
    val subtitle: String,
    val defaultVisualMode: String,
    val defaultAspectRatio: String,
    val defaultVoiceId: String
) {
    VIDEO_AUTOMATICO(
        "video_automatico",
        "Video Automático",
        "De una frase a video completo narrado",
        "humano_realista",
        "16:9",
        "sofia_serena"
    ),
    ANIME(
        "anime",
        "Anime",
        "Personajes anime adultos reales en escena",
        "anime_adulto",
        "16:9",
        "renata_anime"
    ),
    MANHWA_NARRADO(
        "manhwa_narrado",
        "Manhwa Narrado",
        "Paneles verticales narrados estilo webcómic",
        "anime_adulto",
        "9:16",
        "claudia_manhwa"
    ),
    SERIES(
        "series",
        "Series",
        "Capítulos dramáticos con elenco continuo",
        "humano_realista",
        "16:9",
        "lorena_series"
    ),
    CINE(
        "cine",
        "Cine",
        "Encuadre cinematográfico y actores grandes",
        "humano_realista",
        "16:9",
        "diego_cine"
    ),
    COMEDIA(
        "comedia",
        "Comedia",
        "Escenas ágiles con ritmo humorístico",
        "humano_realista",
        "9:16",
        "marina_comedia"
    ),
    MUSICA(
        "musica",
        "Música",
        "Narración musical con ambiente armónico",
        "humano_realista",
        "16:9",
        "fernanda_musica"
    ),
    COCINA(
        "cocina",
        "Cocina",
        "Recetas paso a paso narradas en detalle",
        "humano_realista",
        "9:16",
        "paula_cocina"
    ),
    NINOS(
        "ninos",
        "Niños",
        "Cuentos y aprendizaje cálido y seguro",
        "anime_adulto",
        "16:9",
        "lucia_dulce"
    ),
    DOCUMENTALES(
        "documentales",
        "Documentales",
        "Investigación real con fecha y fuentes",
        "humano_realista",
        "16:9",
        "elena_doc"
    ),
    HISTORIAS_BIBLICAS(
        "historias_biblicas",
        "Historias Bíblicas",
        "Relatos bíblicos épicos y respetuosos",
        "humano_realista",
        "16:9",
        "david_biblico"
    ),
    ORACION(
        "oracion",
        "Oración",
        "Una sola voz agradable, todo sincronizado",
        "humano_realista",
        "9:16",
        "valeria_oracion"
    );

    companion object {
        fun fromKey(raw: String?): VideoGenre =
            entries.firstOrNull { it.key == raw } ?: VIDEO_AUTOMATICO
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
    val mode: String = "internet",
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
    val style: String = "video_automatico",
    val visualMode: String = "humano_realista",
    val aspectRatio: String = "16:9",
    val durationSeconds: Long = 8L,
    val status: String = "listo",
    val storyboardSummary: String = "",
    val sceneCaptions: List<String> = emptyList(),
    val narrationText: String = "",
    val videoSummary: String = "",
    val qualityMode: String = "ahorro",
    val charactersUsed: List<String> = emptyList(),
    val voiceId: String = "sofia_serena",
    val voiceName: String = "Sofía Serena",
    val prayerMode: Boolean = false,
    val voiceLockPassed: Boolean = false,
    val voiceLockReason: String = "",
    val localVideoFileName: String = "",
    val localAudioFileName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomActor(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val visualStyle: String = "humano_realista",
    val appearancePrompt: String = "",
    val personality: String = "",
    val voiceId: String = "sofia_serena",
    val voiceName: String = "Sofía Serena",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val genre: String = "anime",
    val synopsis: String = "",
    val charactersSummary: String = "",
    val chapters: List<String> = emptyList(),
    val narrationScript: String = "",
    val voiceName: String = "Sofía Serena",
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
    val voiceProfile: String = "Sofía Serena",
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

enum class AutomationRunStatus(val key: String, val label: String) {
    IDLE("idle", "Listo para iniciar"),
    NEEDS_DATA_APPROVAL("needs_data_approval", "Esperando confirmación de datos móviles"),
    RUNNING("running", "Ejecutando automatización"),
    PAUSED_OFFLINE("paused_offline", "Pausado sin internet (avance guardado)"),
    ERROR_RECOVERABLE("error_recoverable", "Pausado con error recuperable (avance guardado)"),
    AWAITING_FINAL_APPROVAL("awaiting_final_approval", "Terminado · Esperando tu aprobación final"),
    APPROVED_COMPLETED("approved_completed", "Aprobado y listo");

    companion object {
        fun fromKey(raw: String?): AutomationRunStatus =
            entries.firstOrNull { it.key == raw } ?: IDLE
    }
}

data class AutomationCheckpoint(
    val runId: String = "",
    val orderPrompt: String = "",
    val status: AutomationRunStatus = AutomationRunStatus.IDLE,
    val currentStepIndex: Int = 0, // 0..11
    val stepDetail: String = "",
    val understoodSummary: String = "",
    val genreKey: String = VideoGenre.VIDEO_AUTOMATICO.key,
    val visualMode: String = "humano_realista",
    val aspectRatio: String = "16:9",
    val durationSeconds: Int = 10,
    val prayerMode: Boolean = false,
    val voiceId: String = "sofia_serena",
    val voiceName: String = "Sofía Serena",
    val charactersUsed: List<String> = emptyList(),
    val storyboardSummary: String = "",
    val sceneCaptions: List<String> = emptyList(),
    val visualPrompts: List<String> = emptyList(),
    val narrationScript: String = "",
    val videoSummary: String = "",
    val sceneFilePaths: List<String> = emptyList(),
    val sceneScores: List<Int> = emptyList(),
    val sceneFeedback: List<String> = emptyList(),
    val narrationWavPath: String = "",
    val narrationRms: Double = 0.0,
    val subtitleCount: Int = 0,
    val qualityScore: Int = 0,
    val qualityNotes: String = "",
    val repairedScenesCount: Int = 0,
    val qaPassesDone: Int = 0,
    val mp4Path: String = "",
    val voiceLockPassed: Boolean = false,
    val voiceLockReason: String = "",
    val registryProjectId: String = "",
    val publishTitle: String = "",
    val publishDescription: String = "",
    val publishHashtags: List<String> = emptyList(),
    val estimatedMobileMb: String = "~1.2 MB",
    val dataApprovedForRun: Boolean = false,
    val noticeMessage: String = "",
    val errorMessage: String = "",
    val updatedAtMillis: Long = 0L
)

