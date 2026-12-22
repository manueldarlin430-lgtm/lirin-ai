package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DataSaverSettings
import com.example.core.DataSaverStore
import com.example.core.MediaUtils
import com.example.core.NetworkMonitor
import com.example.core.NetworkStatus
import com.example.core.OfflineDraft
import com.example.core.VoiceAudioController
import com.example.core.VoicePlaybackState
import com.example.data.BrainConversation
import com.example.data.BrainMessage
import com.example.data.BrainMode
import com.example.data.GeminiAiService
import com.example.data.LirinFirestoreRepository
import com.example.data.StudySession
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VideoProject
import com.example.data.VoiceClip
import com.example.data.friendlySpanishAiError
import com.example.data.friendlySpanishFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

private const val TAG = "LirinViewModel"

sealed interface BrainStreamState {
    data object Idle : BrainStreamState
    data object Thinking : BrainStreamState
    data class Streaming(val text: String) : BrainStreamState
    data class Error(val message: String) : BrainStreamState
}

sealed interface VideoStudioState {
    data object Idle : VideoStudioState
    data class Working(val stageLabel: String, val progress: Float) : VideoStudioState
    data class Ready(
        val project: VideoProject,
        val localMp4Path: String?,
        val keyframeBitmaps: List<Bitmap>,
        val noticeMessage: String? = null
    ) : VideoStudioState
    data class Error(val message: String) : VideoStudioState
}

sealed interface VideoAnalysisState {
    data object Idle : VideoAnalysisState
    data object Working : VideoAnalysisState
    data class Ready(val summary: String, val savedBytesLabel: String) : VideoAnalysisState
    data class Error(val message: String) : VideoAnalysisState
}

data class LiveVoiceState(
    val isConnecting: Boolean = false,
    val isActive: Boolean = false,
    val selectedVoice: String = "Aoede",
    val transcriptLines: List<String> = emptyList(),
    val statusText: String = "Listo para conversar por voz en tiempo real en español.",
    val errorMessage: String? = null
)

data class TtsStudioState(
    val isGenerating: Boolean = false,
    val selectedVoice: String = "Aoede",
    val useCloudGeminiTts: Boolean = true,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val lastSavedFileName: String? = null,
    val lastModelUsed: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

sealed interface StudyActionState {
    data object Idle : StudyActionState
    data object Loading : StudyActionState
    data class TutorReply(val text: String) : StudyActionState
    data class Error(val message: String) : StudyActionState
}

@OptIn(PublicPreviewAPI::class)
class LirinViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val repository: LirinFirestoreRepository,
    private val dataSaverStore: DataSaverStore,
    private val networkMonitor: NetworkMonitor,
    private val aiService: GeminiAiService,
    private val voiceAudioController: VoiceAudioController
) : ViewModel() {

    val networkStatus: StateFlow<NetworkStatus> = networkMonitor.status

    val dataSaverSettings: StateFlow<DataSaverSettings> = dataSaverStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataSaverSettings())

    val offlineDrafts: StateFlow<List<OfflineDraft>> = dataSaverStore.draftsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val playbackState: StateFlow<VoicePlaybackState> = voiceAudioController.state

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
            emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val conversationsState: StateFlow<UiState<List<BrainConversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<BrainConversation>, UiState<List<BrainConversation>>> { UiState.Success(it) }
            .catch { error ->
                val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessagesState: StateFlow<UiState<List<BrainMessage>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, convId)
                    .map<List<BrainMessage>, UiState<List<BrainMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                        if (fs == null && error is CancellationException) throw error
                        emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val videosState: StateFlow<UiState<List<VideoProject>>> =
        repository.observeVideos(currentUserId)
            .map<List<VideoProject>, UiState<List<VideoProject>>> { UiState.Success(it) }
            .catch { error ->
                val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val voicesState: StateFlow<UiState<List<VoiceClip>>> =
        repository.observeVoices(currentUserId)
            .map<List<VoiceClip>, UiState<List<VoiceClip>>> { UiState.Success(it) }
            .catch { error ->
                val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val studySessionsState: StateFlow<UiState<List<StudySession>>> =
        repository.observeStudySessions(currentUserId)
            .map<List<StudySession>, UiState<List<StudySession>>> { UiState.Success(it) }
            .catch { error ->
                val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedBrainMode = MutableStateFlow(BrainMode.GENERAL)
    val selectedBrainMode: StateFlow<BrainMode> = _selectedBrainMode.asStateFlow()

    private val _brainStreamState = MutableStateFlow<BrainStreamState>(BrainStreamState.Idle)
    val brainStreamState: StateFlow<BrainStreamState> = _brainStreamState.asStateFlow()

    private val _videoStudioState = MutableStateFlow<VideoStudioState>(VideoStudioState.Idle)
    val videoStudioState: StateFlow<VideoStudioState> = _videoStudioState.asStateFlow()

    private val _videoAnalysisState = MutableStateFlow<VideoAnalysisState>(VideoAnalysisState.Idle)
    val videoAnalysisState: StateFlow<VideoAnalysisState> = _videoAnalysisState.asStateFlow()

    private val _liveVoiceState = MutableStateFlow(LiveVoiceState())
    val liveVoiceState: StateFlow<LiveVoiceState> = _liveVoiceState.asStateFlow()

    private val _ttsStudioState = MutableStateFlow(TtsStudioState())
    val ttsStudioState: StateFlow<TtsStudioState> = _ttsStudioState.asStateFlow()

    private val _studyActionState = MutableStateFlow<StudyActionState>(StudyActionState.Idle)
    val studyActionState: StateFlow<StudyActionState> = _studyActionState.asStateFlow()

    private val _activeStudySessionId = MutableStateFlow<String?>(null)
    val activeStudySessionId: StateFlow<String?> = _activeStudySessionId.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private var liveSession: LiveSession? = null
    private var liveJob: Job? = null

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                repository.ensureProfileExists(
                    userId = currentUserId,
                    displayName = user.displayName ?: "Usuario LIRIN",
                    email = user.email
                )
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun isDataSaverActive(): Boolean {
        return dataSaverSettings.value.isDataSaverActive(networkStatus.value)
    }

    // --- CEREBRO ---

    fun selectBrainMode(mode: BrainMode) {
        _selectedBrainMode.value = mode
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        _brainStreamState.value = BrainStreamState.Idle
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _brainStreamState.value = BrainStreamState.Idle
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(currentUserId, conversationId)
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
        }
    }

    fun sendBrainMessage(rawInput: String, syncedFromDraft: Boolean = false) {
        val prompt = rawInput.trim()
        if (prompt.isEmpty()) return

        val net = networkStatus.value
        val settings = dataSaverSettings.value
        val saverActive = settings.isDataSaverActive(net)
        val effectiveMode = if (saverActive && _selectedBrainMode.value == BrainMode.GENERAL && settings.shortResponses) {
            BrainMode.RAPIDO
        } else {
            _selectedBrainMode.value
        }

        if (!net.isOnline) {
            viewModelScope.launch {
                dataSaverStore.addOfflineDraft(
                    OfflineDraft(
                        id = UUID.randomUUID().toString(),
                        kind = "chat",
                        title = prompt.take(50),
                        prompt = prompt,
                        extra = effectiveMode.key,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
                _bannerMessage.value = "Sin conexión: tu pregunta se guardó como borrador y podrás enviarla cuando tengas red."
            }
            return
        }

        viewModelScope.launch {
            _brainStreamState.value = BrainStreamState.Thinking
            try {
                var convId = _activeConversationId.value
                val currentMessages = (activeMessagesState.value as? UiState.Success)?.data ?: emptyList()
                val isFirst = convId.isNullOrBlank() || currentMessages.isEmpty()

                if (convId.isNullOrBlank()) {
                    val created = repository.createConversation(
                        userId = currentUserId,
                        title = prompt.take(60),
                        mode = effectiveMode
                    )
                    convId = created.getOrElse {
                        _brainStreamState.value = BrainStreamState.Error(friendlySpanishFirestoreError(it))
                        return@launch
                    }
                    _activeConversationId.value = convId
                }

                repository.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "user",
                    text = prompt,
                    modelUsed = "usuario",
                    thinkingMode = effectiveMode == BrainMode.PROFUNDO,
                    syncedFromDraft = syncedFromDraft,
                    mode = effectiveMode,
                    updateTitleIfFirst = if (isFirst) prompt.take(60) else null
                )

                val shortMode = settings.shortResponses || saverActive
                val cacheKey = "${effectiveMode.key}|$shortMode|$prompt"
                val cached = if (currentMessages.isEmpty()) dataSaverStore.getCachedResponse(cacheKey) else null
                if (cached != null) {
                    repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = cached,
                        modelUsed = "Caché inteligente",
                        thinkingMode = effectiveMode == BrainMode.PROFUNDO,
                        syncedFromDraft = false,
                        mode = effectiveMode
                    )
                    recordTraffic(used = 250L, saved = 4800L)
                    _brainStreamState.value = BrainStreamState.Idle
                    return@launch
                }

                val profileTone = (profileState.value as? UiState.Success)?.data?.preferredTone ?: "cercano"
                val (replyText, modelUsed) = aiService.streamChatReply(
                    historyMessages = currentMessages,
                    userPrompt = prompt,
                    mode = effectiveMode,
                    tone = profileTone,
                    shortResponses = shortMode
                ) { partial ->
                    _brainStreamState.value = BrainStreamState.Streaming(partial)
                }

                if (replyText.isBlank()) {
                    _brainStreamState.value = BrainStreamState.Error("El modelo no devolvió texto. Intenta reformular tu pregunta.")
                    return@launch
                }

                repository.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "model",
                    text = replyText,
                    modelUsed = modelUsed,
                    thinkingMode = effectiveMode == BrainMode.PROFUNDO,
                    syncedFromDraft = false,
                    mode = effectiveMode
                )

                if (currentMessages.isEmpty()) {
                    dataSaverStore.putCachedResponse(cacheKey, replyText)
                }
                val usedBytes = (prompt.length + replyText.length).toLong() * 2L
                val savedBytes = if (shortMode) (usedBytes * 0.45).toLong() else 0L
                recordTraffic(used = usedBytes, saved = savedBytes)
                _brainStreamState.value = BrainStreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brain chat timeout", e)
                _brainStreamState.value = BrainStreamState.Error(
                    "La respuesta tardó demasiado. Intenta con una pregunta más corta o usa el modo Equilibrado."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Brain chat error", e)
                _brainStreamState.value = BrainStreamState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun speakTextAloud(text: String) {
        val ttsState = _ttsStudioState.value
        voiceAudioController.speakLocal(
            text = text,
            rate = ttsState.speechRate,
            pitch = ttsState.speechPitch,
            label = "Lectura de Cerebro"
        )
    }

    fun stopAudioPlayback() {
        voiceAudioController.stopAll()
    }

    fun pauseOrResumeAudioPlayback() {
        voiceAudioController.pauseOrResume()
    }

    // --- BORRADORES SIN CONEXIÓN ---

    fun syncOfflineDraft(draft: OfflineDraft) {
        if (!networkStatus.value.isOnline) {
            _bannerMessage.value = "Aún sigues sin conexión a internet."
            return
        }
        viewModelScope.launch {
            dataSaverStore.removeOfflineDraft(draft.id)
            when (draft.kind) {
                "study" -> createStudySession(draft.prompt, draft.extra.ifBlank { "intermedio" })
                "video" -> createVideoFromPrompt(draft.prompt, draft.extra.ifBlank { "cinematografico" }, "16:9", 8, bypassWifiGuard = true)
                else -> {
                    _selectedBrainMode.value = BrainMode.fromKey(draft.extra)
                    sendBrainMessage(draft.prompt, syncedFromDraft = true)
                }
            }
        }
    }

    fun deleteOfflineDraft(draftId: String) {
        viewModelScope.launch {
            dataSaverStore.removeOfflineDraft(draftId)
        }
    }

    // --- ESTUDIO DE VIDEO ---

    fun createVideoFromPrompt(
        prompt: String,
        style: String,
        aspectRatio: String,
        durationSeconds: Int,
        bypassWifiGuard: Boolean = false
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return

        val net = networkStatus.value
        val settings = dataSaverSettings.value
        val saverActive = settings.isDataSaverActive(net)

        if (!net.isOnline) {
            viewModelScope.launch {
                dataSaverStore.addOfflineDraft(
                    OfflineDraft(
                        id = UUID.randomUUID().toString(),
                        kind = "video",
                        title = "Video: ${cleanPrompt.take(40)}",
                        prompt = cleanPrompt,
                        extra = style,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
                _bannerMessage.value = "Sin conexión: proyecto de video guardado como borrador."
            }
            return
        }

        if (net.isMetered && settings.wifiOnlyHeavyDownloads && !bypassWifiGuard) {
            viewModelScope.launch {
                val queued = VideoProject(
                    userId = currentUserId,
                    prompt = cleanPrompt,
                    style = style,
                    aspectRatio = aspectRatio,
                    durationSeconds = durationSeconds.toLong(),
                    status = "en_cola_wifi",
                    storyboardSummary = "En espera de Wi-Fi para evitar consumo de datos móviles.",
                    sceneCaptions = emptyList(),
                    videoSummary = "En cola de Ahorro de datos.",
                    qualityMode = "ahorro"
                )
                repository.saveVideoProject(currentUserId, queued)
                _bannerMessage.value = "En red móvil: proyecto guardado en cola para Wi-Fi. Puedes forzar su creación si lo prefieres."
            }
            return
        }

        viewModelScope.launch {
            try {
                _videoStudioState.value = VideoStudioState.Working("Diseñando guion y escenas con Gemini...", 0.25f)
                val storyboard = aiService.generateVideoStoryboard(
                    prompt = cleanPrompt,
                    style = style,
                    aspectRatio = aspectRatio,
                    durationSeconds = durationSeconds
                )

                _videoStudioState.value = VideoStudioState.Working("Generando fotogramas visuales...", 0.55f)
                val bitmaps = mutableListOf<Bitmap>()
                var visualNotice: String? = null
                try {
                    val promptLimit = if (saverActive) 1 else 2
                    for (vp in storyboard.visualPrompts.take(promptLimit)) {
                        val bmp = aiService.generateKeyframeBitmap(vp, aspectRatio)
                        if (bmp != null) bitmaps.add(bmp)
                    }
                    if (bitmaps.isEmpty()) {
                        visualNotice = "El modelo visual no devolvió fotogramas; se guardó el guion completo de escenas."
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Keyframe visual generation unavailable/failed", e)
                    visualNotice = friendlySpanishAiError(e) + " Se guardó tu guion y escenas en tu biblioteca."
                }

                var mp4File: File? = null
                if (bitmaps.isNotEmpty()) {
                    _videoStudioState.value = VideoStudioState.Working("Ensamblando video MP4...", 0.85f)
                    val fileName = "lirin_vid_${System.currentTimeMillis()}.mp4"
                    mp4File = MediaUtils.encodeBitmapsToMp4(
                        context = appContext,
                        fileName = fileName,
                        bitmaps = bitmaps,
                        aspectRatio = aspectRatio,
                        durationSeconds = durationSeconds,
                        dataSaverActive = saverActive
                    )
                    if (mp4File == null && visualNotice == null) {
                        visualNotice = "El códec del dispositivo no pudo ensamblar el MP4; se muestran los fotogramas generados."
                    }
                }

                val project = VideoProject(
                    userId = currentUserId,
                    prompt = cleanPrompt,
                    style = style,
                    aspectRatio = aspectRatio,
                    durationSeconds = durationSeconds.toLong(),
                    status = "listo",
                    storyboardSummary = storyboard.storyboardSummary,
                    sceneCaptions = storyboard.sceneCaptions,
                    videoSummary = storyboard.videoSummary,
                    qualityMode = if (saverActive) "ahorro" else "alta"
                )
                repository.saveVideoProject(currentUserId, project)
                recordTraffic(
                    used = if (bitmaps.isEmpty()) 4_000L else 180_000L,
                    saved = if (saverActive) 320_000L else 0L
                )

                _videoStudioState.value = VideoStudioState.Ready(
                    project = project,
                    localMp4Path = mp4File?.absolutePath,
                    keyframeBitmaps = bitmaps,
                    noticeMessage = visualNotice
                )
            } catch (e: TimeoutCancellationException) {
                _videoStudioState.value = VideoStudioState.Error("La generación de video tardó demasiado. Intenta de nuevo.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video generation failed", e)
                _videoStudioState.value = VideoStudioState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun analyzeSelectedVideo(videoUri: Uri) {
        if (!networkStatus.value.isOnline) {
            _videoAnalysisState.value = VideoAnalysisState.Error("Necesitas conexión para resumir el video.")
            return
        }
        viewModelScope.launch {
            _videoAnalysisState.value = VideoAnalysisState.Working
            try {
                val saverActive = isDataSaverActive()
                val extracted = MediaUtils.extractVideoKeyframes(appContext, videoUri, saverActive)
                if (extracted.frames.isEmpty()) {
                    _videoAnalysisState.value = VideoAnalysisState.Error("No se pudieron extraer fotogramas de este video.")
                    return@launch
                }
                val summary = aiService.describeVideoFromKeyframes(
                    frames = extracted.frames,
                    durationMs = extracted.durationMs,
                    shortMode = dataSaverSettings.value.shortResponses || saverActive
                )
                val savedBytes = (extracted.originalEstimateBytes - extracted.compressedBytes).coerceAtLeast(0L)
                recordTraffic(used = extracted.compressedBytes, saved = savedBytes)

                val project = VideoProject(
                    userId = currentUserId,
                    prompt = "Análisis y resumen de video seleccionado",
                    style = "documental",
                    aspectRatio = "16:9",
                    durationSeconds = (extracted.durationMs / 1000L).coerceIn(4L, 15L),
                    status = "listo",
                    storyboardSummary = summary,
                    sceneCaptions = emptyList(),
                    videoSummary = summary.take(350),
                    qualityMode = if (saverActive) "ahorro" else "alta"
                )
                repository.saveVideoProject(currentUserId, project)

                val savedLabel = if (savedBytes > 0L) {
                    "Compresión inteligente: ahorraste aprox. ${com.example.core.formatBytesSpanish(savedBytes)} antes de subir."
                } else {
                    "Análisis optimizado con ${extracted.frames.size} fotogramas."
                }
                _videoAnalysisState.value = VideoAnalysisState.Ready(summary, savedLabel)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video analysis failed", e)
                _videoAnalysisState.value = VideoAnalysisState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun deleteVideoProject(videoId: String) {
        viewModelScope.launch {
            repository.deleteVideoProject(currentUserId, videoId)
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    // --- VOCES: VOZ EN VIVO (GEMINI LIVE) Y TTS ---

    fun selectLiveVoice(voiceName: String) {
        _liveVoiceState.value = _liveVoiceState.value.copy(selectedVoice = voiceName)
    }

    fun startLiveVoiceConversation() {
        if (!networkStatus.value.isOnline) {
            _liveVoiceState.value = _liveVoiceState.value.copy(
                errorMessage = "La conversación por voz en vivo requiere conexión a internet."
            )
            return
        }
        stopLiveVoiceConversation()
        val voiceName = _liveVoiceState.value.selectedVoice
        val tone = (profileState.value as? UiState.Success)?.data?.preferredTone ?: "cercano"

        liveJob = viewModelScope.launch {
            _liveVoiceState.value = _liveVoiceState.value.copy(
                isConnecting = true,
                isActive = false,
                errorMessage = null,
                statusText = "Conectando sesión de voz en vivo con Gemini..."
            )
            try {
                val model = aiService.buildLiveModel(voiceName = voiceName, tone = tone)
                val session = model.connect()
                liveSession = session
                _liveVoiceState.value = _liveVoiceState.value.copy(
                    isConnecting = false,
                    isActive = true,
                    statusText = "Sesión en vivo activa. Habla con naturalidad en español."
                )
                session.startAudioConversation(
                    transcriptHandler = { userTx, modelTx ->
                        val nextLines = _liveVoiceState.value.transcriptLines.toMutableList()
                        val uText = userTx?.text?.trim().orEmpty()
                        val mText = modelTx?.text?.trim().orEmpty()
                        if (uText.isNotEmpty()) nextLines.add("Tú: $uText")
                        if (mText.isNotEmpty()) nextLines.add("LIRIN: $mText")
                        _liveVoiceState.value = _liveVoiceState.value.copy(
                            transcriptLines = nextLines.takeLast(40)
                        )
                    },
                    goAwayHandler = {
                        _liveVoiceState.value = _liveVoiceState.value.copy(
                            isActive = false,
                            statusText = "La sesión en vivo alcanzó el límite de tiempo. Puedes iniciar una nueva."
                        )
                    },
                    enableInterruptions = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live voice conversation failed", e)
                _liveVoiceState.value = _liveVoiceState.value.copy(
                    isConnecting = false,
                    isActive = false,
                    errorMessage = friendlySpanishAiError(e),
                    statusText = "No se pudo mantener la sesión de voz en vivo."
                )
            }
        }
    }

    fun sendLiveTextMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val session = liveSession ?: run {
            _liveVoiceState.value = _liveVoiceState.value.copy(
                errorMessage = "Primero inicia la sesión de voz en vivo."
            )
            return
        }
        viewModelScope.launch {
            try {
                session.send(clean)
                val next = _liveVoiceState.value.transcriptLines + "Tú (texto): $clean"
                _liveVoiceState.value = _liveVoiceState.value.copy(transcriptLines = next.takeLast(40))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _liveVoiceState.value = _liveVoiceState.value.copy(errorMessage = friendlySpanishAiError(e))
            }
        }
    }

    fun stopLiveVoiceConversation() {
        liveJob?.cancel()
        liveJob = null
        val s = liveSession
        liveSession = null
        if (s != null) {
            try {
                s.stopAudioConversation()
            } catch (_: Exception) {
            }
            viewModelScope.launch {
                try {
                    s.close()
                } catch (_: Exception) {
                }
            }
        }
        _liveVoiceState.value = _liveVoiceState.value.copy(
            isConnecting = false,
            isActive = false,
            statusText = "Sesión de voz detenida."
        )
    }

    fun saveLiveTranscriptToLibrary() {
        val lines = _liveVoiceState.value.transcriptLines
        if (lines.isEmpty()) {
            _bannerMessage.value = "Aún no hay transcripción para guardar."
            return
        }
        viewModelScope.launch {
            val clip = VoiceClip(
                userId = currentUserId,
                title = "Conversación en vivo",
                transcript = lines.joinToString("\n").take(6000),
                voiceProfile = _liveVoiceState.value.selectedVoice,
                kind = "vivo",
                speechRate = 1.0,
                speechPitch = 1.0,
                localFileName = ""
            )
            repository.saveVoiceClip(currentUserId, clip)
                .onSuccess { _bannerMessage.value = "Transcripción guardada en tu biblioteca de Voces." }
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    fun updateTtsConfig(
        voice: String? = null,
        useCloud: Boolean? = null,
        rate: Float? = null,
        pitch: Float? = null
    ) {
        val curr = _ttsStudioState.value
        val nextRate = rate ?: curr.speechRate
        val nextPitch = pitch ?: curr.speechPitch
        _ttsStudioState.value = curr.copy(
            selectedVoice = voice ?: curr.selectedVoice,
            useCloudGeminiTts = useCloud ?: curr.useCloudGeminiTts,
            speechRate = nextRate,
            speechPitch = nextPitch
        )
        voiceAudioController.updateSpeedAndPitchIfPlaying(nextRate, nextPitch)
    }

    fun synthesizeAndPlayTts(text: String, saveToLibrary: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val cfg = _ttsStudioState.value
        val saverActive = isDataSaverActive()
        val net = networkStatus.value

        viewModelScope.launch {
            _ttsStudioState.value = cfg.copy(isGenerating = true, errorMessage = null, statusMessage = null)
            val fileName = "lirin_voz_${System.currentTimeMillis()}.wav"

            if (cfg.useCloudGeminiTts && net.isOnline && !saverActive) {
                try {
                    val audio = aiService.generateGeminiSpeech(clean, cfg.selectedVoice)
                    val wavFile = MediaUtils.writeAudioAsWavFile(
                        context = appContext,
                        fileName = fileName,
                        rawAudioBytes = audio.bytes,
                        mimeType = audio.mimeType
                    )
                    recordTraffic(used = audio.bytes.size.toLong(), saved = 0L)
                    voiceAudioController.playAudioFile(wavFile, cfg.speechRate, cfg.speechPitch, clean.take(40))
                    if (saveToLibrary) {
                        repository.saveVoiceClip(
                            currentUserId,
                            VoiceClip(
                                userId = currentUserId,
                                title = clean.take(60),
                                transcript = clean.take(6000),
                                voiceProfile = "${cfg.selectedVoice} (Gemini)",
                                kind = "tts",
                                speechRate = cfg.speechRate.toDouble(),
                                speechPitch = cfg.speechPitch.toDouble(),
                                localFileName = wavFile.name
                            )
                        )
                    }
                    _ttsStudioState.value = _ttsStudioState.value.copy(
                        isGenerating = false,
                        lastSavedFileName = wavFile.name,
                        lastModelUsed = audio.modelUsed,
                        statusMessage = if (saveToLibrary) "Audio generado y guardado." else "Audio listo."
                    )
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Gemini TTS failed, falling back to local Spanish TTS", e)
                    _ttsStudioState.value = _ttsStudioState.value.copy(
                        statusMessage = "${friendlySpanishAiError(e)} Usando voz local del dispositivo."
                    )
                }
            }

            // Modo Ahorro / Sin conexión / Respaldo local sin consumo de datos
            val localWav = if (saveToLibrary) {
                voiceAudioController.synthesizeLocalToWav(clean, fileName, cfg.speechRate, cfg.speechPitch)
            } else null

            voiceAudioController.speakLocal(clean, cfg.speechRate, cfg.speechPitch, clean.take(40))
            if (saveToLibrary) {
                repository.saveVoiceClip(
                    currentUserId,
                    VoiceClip(
                        userId = currentUserId,
                        title = clean.take(60),
                        transcript = clean.take(6000),
                        voiceProfile = "Voz local es-419",
                        kind = "tts",
                        speechRate = cfg.speechRate.toDouble(),
                        speechPitch = cfg.speechPitch.toDouble(),
                        localFileName = localWav?.name.orEmpty()
                    )
                )
            }
            recordTraffic(used = 0L, saved = 45_000L)
            _ttsStudioState.value = _ttsStudioState.value.copy(
                isGenerating = false,
                lastSavedFileName = localWav?.name,
                lastModelUsed = "Voz local (0 KB de datos)",
                statusMessage = if (saverActive) {
                    "Ahorro de datos activo: reproducido con voz local sin consumir red."
                } else {
                    "Reproducido con voz natural en español."
                }
            )
        }
    }

    fun playSavedVoiceClip(clip: VoiceClip) {
        val cfg = _ttsStudioState.value
        val file = if (clip.localFileName.isNotBlank()) {
            File(File(appContext.filesDir, "voices"), clip.localFileName)
        } else null

        if (file != null && file.exists() && file.length() > 44L) {
            voiceAudioController.playAudioFile(file, cfg.speechRate, cfg.speechPitch, clip.title)
        } else {
            voiceAudioController.speakLocal(clip.transcript, cfg.speechRate, cfg.speechPitch, clip.title)
        }
    }

    fun deleteVoiceClip(voiceId: String, localFileName: String) {
        viewModelScope.launch {
            if (localFileName.isNotBlank()) {
                File(File(appContext.filesDir, "voices"), localFileName).delete()
            }
            repository.deleteVoiceClip(currentUserId, voiceId)
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    // --- ESTUDIOS ---

    fun selectStudySession(sessionId: String?) {
        _activeStudySessionId.value = sessionId
        _studyActionState.value = StudyActionState.Idle
    }

    fun createStudySession(topic: String, level: String) {
        val cleanTopic = topic.trim()
        if (cleanTopic.isEmpty()) return

        if (!networkStatus.value.isOnline) {
            viewModelScope.launch {
                dataSaverStore.addOfflineDraft(
                    OfflineDraft(
                        id = UUID.randomUUID().toString(),
                        kind = "study",
                        title = "Estudio: ${cleanTopic.take(40)}",
                        prompt = cleanTopic,
                        extra = level,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
                _bannerMessage.value = "Sin conexión: tema guardado en borradores para generar al conectarte."
            }
            return
        }

        viewModelScope.launch {
            _studyActionState.value = StudyActionState.Loading
            try {
                val shortMode = isDataSaverActive() || dataSaverSettings.value.shortResponses
                val pack = aiService.generateStudyPack(cleanTopic, level, shortMode)
                val session = StudySession(
                    userId = currentUserId,
                    topic = cleanTopic,
                    level = level,
                    summary = pack.summary,
                    stepByStepGuide = pack.stepByStepGuide,
                    flashcards = pack.flashcards,
                    quizQuestions = pack.quizQuestions,
                    studyPlanTasks = pack.studyPlanTasks,
                    completedQuizzes = 0L,
                    bestScorePercent = 0L
                )
                val res = repository.saveStudySession(currentUserId, session)
                res.onSuccess { newId ->
                    _activeStudySessionId.value = newId
                    _studyActionState.value = StudyActionState.Idle
                }.onFailure { err ->
                    _studyActionState.value = StudyActionState.Error(friendlySpanishFirestoreError(err))
                }
                recordTraffic(used = 6_500L, saved = if (shortMode) 2_500L else 0L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study generation failed", e)
                _studyActionState.value = StudyActionState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun askTutorQuestion(session: StudySession, question: String) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        if (!networkStatus.value.isOnline) {
            _studyActionState.value = StudyActionState.Error("Necesitas internet para consultar al tutor paso a paso.")
            return
        }
        viewModelScope.launch {
            _studyActionState.value = StudyActionState.Loading
            try {
                val answer = aiService.askStudyTutor(session.topic, session.level, clean)
                _studyActionState.value = StudyActionState.TutorReply(answer)
                recordTraffic(used = (clean.length + answer.length) * 2L, saved = 0L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studyActionState.value = StudyActionState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun answerQuizQuestion(session: StudySession, questionIdx: Int, optionIdx: Int) {
        val updatedQuestions = session.quizQuestions.mapIndexed { idx, q ->
            if (idx == questionIdx) q.copy(selectedIndex = optionIdx.toLong()) else q
        }
        val answered = updatedQuestions.filter { it.selectedIndex >= 0L }
        val correct = answered.count { it.selectedIndex == it.correctIndex }
        val scorePercent = if (updatedQuestions.isNotEmpty()) {
            ((correct * 100.0) / updatedQuestions.size).toLong().coerceIn(0L, 100L)
        } else 0L
        val allAnswered = answered.size == updatedQuestions.size && updatedQuestions.isNotEmpty()
        val completedCount = if (allAnswered) session.completedQuizzes + 1L else session.completedQuizzes
        val bestScore = maxOf(session.bestScorePercent, scorePercent)

        viewModelScope.launch {
            repository.updateStudyProgress(
                userId = currentUserId,
                sessionId = session.id,
                quizQuestions = updatedQuestions,
                studyPlanTasks = session.studyPlanTasks,
                completedQuizzes = completedCount,
                bestScorePercent = bestScore
            ).onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    fun toggleStudyTask(session: StudySession, taskIndex: Int) {
        val updatedTasks = session.studyPlanTasks.mapIndexed { idx, t ->
            if (idx == taskIndex) t.copy(completed = !t.completed) else t
        }
        viewModelScope.launch {
            repository.updateStudyProgress(
                userId = currentUserId,
                sessionId = session.id,
                quizQuestions = session.quizQuestions,
                studyPlanTasks = updatedTasks,
                completedQuizzes = session.completedQuizzes,
                bestScorePercent = session.bestScorePercent
            ).onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    fun deleteStudySession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteStudySession(currentUserId, sessionId)
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
            if (_activeStudySessionId.value == sessionId) {
                _activeStudySessionId.value = null
            }
        }
    }

    // --- PERFIL, AHORRO DE DATOS Y PRIVACIDAD ---

    fun updateDisplayNameAndTone(displayName: String, tone: String) {
        viewModelScope.launch {
            repository.updateProfilePreferences(
                userId = currentUserId,
                displayName = displayName,
                preferredTone = tone
            ).onSuccess {
                _bannerMessage.value = "Perfil actualizado correctamente."
            }.onFailure {
                _bannerMessage.value = friendlySpanishFirestoreError(it)
            }
        }
    }

    fun setDataSaverOnMobile(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setDataSaverOnMobile(enabled)
            repository.updateProfilePreferences(currentUserId, dataSaverDefault = enabled)
        }
    }

    fun setForceDataSaver(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setForceDataSaver(enabled)
        }
    }

    fun setShortResponses(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setShortResponses(enabled)
            repository.updateProfilePreferences(currentUserId, shortResponsesDefault = enabled)
        }
    }

    fun setWifiOnlyHeavyDownloads(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setWifiOnlyHeavyDownloads(enabled)
        }
    }

    fun setLargeTextEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setLargeTextEnabled(enabled)
            repository.updateProfilePreferences(currentUserId, largeTextEnabled = enabled)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            dataSaverStore.setThemeMode(mode)
        }
    }

    fun exportUserData(onReadyToShare: (File) -> Unit) {
        viewModelScope.launch {
            val res = repository.exportAllUserDataJson(currentUserId)
            res.onSuccess { json ->
                val dir = File(appContext.filesDir, "exports").apply { mkdirs() }
                val file = File(dir, "lirin_ai_mis_datos.json")
                file.writeText(json)
                onReadyToShare(file)
            }.onFailure {
                _bannerMessage.value = "No se pudieron exportar tus datos: ${friendlySpanishFirestoreError(it)}"
            }
        }
    }

    fun deleteAccountAndAllData(onDeleted: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            stopLiveVoiceConversation()
            voiceAudioController.stopAll()
            val delRes = repository.deleteAllUserData(currentUserId)
            if (delRes.isFailure) {
                onError(friendlySpanishFirestoreError(delRes.exceptionOrNull()!!))
                return@launch
            }
            dataSaverStore.clearAllLocalData()
            File(appContext.filesDir, "voices").deleteRecursively()
            File(appContext.filesDir, "videos").deleteRecursively()
            File(appContext.filesDir, "exports").deleteRecursively()
            try {
                Firebase.auth.currentUser?.delete()?.await()
                onDeleted()
            } catch (e: Exception) {
                Log.w(TAG, "Auth account deletion requires recent login or failed", e)
                Firebase.auth.signOut()
                onError(
                    "Tus datos en Firestore fueron eliminados. Por seguridad, vuelve a iniciar sesión si deseas completar la baja definitiva de Google Auth."
                )
            }
        }
    }

    private suspend fun recordTraffic(used: Long, saved: Long) {
        dataSaverStore.recordDataTraffic(used, saved)
        val latest = dataSaverStore.settingsFlow.first()
        repository.updateProfilePreferences(
            userId = currentUserId,
            estimatedBytesUsed = latest.estimatedBytesUsed,
            estimatedBytesSaved = latest.estimatedBytesSaved
        )
    }

    override fun onCleared() {
        super.onCleared()
        liveJob?.cancel()
        try {
            liveSession?.stopAudioConversation()
        } catch (_: Exception) {
        }
        voiceAudioController.release()
        networkMonitor.unregister()
    }
}
