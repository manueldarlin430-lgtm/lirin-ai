package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AutomationOrchestrator
import com.example.core.DataSaverSettings
import com.example.core.DataSaverStore
import com.example.core.FullListenState
import com.example.core.MediaUtils
import com.example.core.NetworkMonitor
import com.example.core.NetworkStatus
import com.example.core.OfflineDraft
import com.example.core.SpeechListenController
import com.example.core.VoiceAudioController
import com.example.core.VoiceCatalog
import com.example.core.VoicePlaybackState
import com.example.data.AutomationCheckpoint
import com.example.data.AutomationRunStatus
import com.example.data.BrainConversation
import com.example.data.BrainMessage
import com.example.data.BrainMode
import com.example.data.CustomActor
import com.example.data.GeminiAiService
import com.example.data.InternetCheckResult
import com.example.data.LirinFirestoreRepository
import com.example.data.StoryProject
import com.example.data.StudySession
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VideoGenre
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

sealed interface InternetTestUiState {
    data object Idle : InternetTestUiState
    data object Testing : InternetTestUiState
    data class Success(val result: InternetCheckResult) : InternetTestUiState
    data class Error(val message: String) : InternetTestUiState
}

sealed interface VideoStudioState {
    data object Idle : VideoStudioState
    data class Working(val stageLabel: String, val progress: Float) : VideoStudioState
    data class MobileDataConfirmNeeded(
        val prompt: String,
        val genre: VideoGenre,
        val visualMode: String,
        val aspectRatio: String,
        val durationSeconds: Int,
        val actorIds: List<String>,
        val voiceId: String,
        val prayerMode: Boolean,
        val customImageUris: List<Uri>,
        val estimatedMb: String
    ) : VideoStudioState
    data class Ready(
        val project: VideoProject,
        val localMp4Path: String?,
        val localNarrationWavPath: String?,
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

sealed interface StoryDevState {
    data object Idle : StoryDevState
    data object Working : StoryDevState
    data class Ready(val story: StoryProject) : StoryDevState
    data class Error(val message: String) : StoryDevState
}

data class LiveVoiceState(
    val isConnecting: Boolean = false,
    val isActive: Boolean = false,
    val selectedVoiceId: String = VoiceCatalog.DEFAULT_VOICE_ID,
    val transcriptLines: List<String> = emptyList(),
    val statusText: String = "Listo para conversar por voz en tiempo real en español (sin interrumpir).",
    val errorMessage: String? = null
)

data class TtsStudioState(
    val isGenerating: Boolean = false,
    val selectedVoiceId: String = VoiceCatalog.DEFAULT_VOICE_ID,
    val useCloudGeminiTts: Boolean = true,
    val voiceVolume: Float = VoiceCatalog.NORMAL_VOICE_VOLUME,
    val speechRate: Float = VoiceCatalog.NORMAL_RATE,
    val speechPitch: Float = VoiceCatalog.NORMAL_PITCH,
    val pauseMs: Int = VoiceCatalog.NORMAL_PAUSE_MS,
    val musicVolume: Float = VoiceCatalog.NORMAL_MUSIC_VOLUME,
    val prayerMode: Boolean = false,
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
    private val voiceAudioController: VoiceAudioController,
    private val speechListenController: SpeechListenController
) : ViewModel() {

    val networkStatus: StateFlow<NetworkStatus> = networkMonitor.status

    val dataSaverSettings: StateFlow<DataSaverSettings> = dataSaverStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataSaverSettings())

    val offlineDrafts: StateFlow<List<OfflineDraft>> = dataSaverStore.draftsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val playbackState: StateFlow<VoicePlaybackState> = voiceAudioController.state
    val fullListenState: StateFlow<FullListenState> = speechListenController.state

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

    @OptIn(ExperimentalCoroutinesApi::class)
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

    val actorsState: StateFlow<UiState<List<CustomActor>>> =
        repository.observeActors(currentUserId)
            .map<List<CustomActor>, UiState<List<CustomActor>>> { UiState.Success(it) }
            .catch { error ->
                val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fs == null && error is CancellationException) throw error
                emit(UiState.Error(friendlySpanishFirestoreError(fs ?: error)))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val storiesState: StateFlow<UiState<List<StoryProject>>> =
        repository.observeStories(currentUserId)
            .map<List<StoryProject>, UiState<List<StoryProject>>> { UiState.Success(it) }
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

    private val _selectedBrainMode = MutableStateFlow(BrainMode.INTERNET)
    val selectedBrainMode: StateFlow<BrainMode> = _selectedBrainMode.asStateFlow()

    private val _brainStreamState = MutableStateFlow<BrainStreamState>(BrainStreamState.Idle)
    val brainStreamState: StateFlow<BrainStreamState> = _brainStreamState.asStateFlow()

    private val _internetTestState = MutableStateFlow<InternetTestUiState>(InternetTestUiState.Idle)
    val internetTestState: StateFlow<InternetTestUiState> = _internetTestState.asStateFlow()

    private val _selectedVideoGenre = MutableStateFlow(VideoGenre.VIDEO_AUTOMATICO)
    val selectedVideoGenre: StateFlow<VideoGenre> = _selectedVideoGenre.asStateFlow()

    private val _videoStudioState = MutableStateFlow<VideoStudioState>(VideoStudioState.Idle)
    val videoStudioState: StateFlow<VideoStudioState> = _videoStudioState.asStateFlow()

    private val _videoAnalysisState = MutableStateFlow<VideoAnalysisState>(VideoAnalysisState.Idle)
    val videoAnalysisState: StateFlow<VideoAnalysisState> = _videoAnalysisState.asStateFlow()

    private val _storyDevState = MutableStateFlow<StoryDevState>(StoryDevState.Idle)
    val storyDevState: StateFlow<StoryDevState> = _storyDevState.asStateFlow()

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
    private var automationJob: Job? = null

    private val automationOrchestrator = AutomationOrchestrator(
        appContext = appContext,
        currentUserId = currentUserId,
        repository = repository,
        dataSaverStore = dataSaverStore,
        aiService = aiService,
        voiceAudioController = voiceAudioController
    )
    val automationCheckpoint: StateFlow<AutomationCheckpoint> = automationOrchestrator.checkpoint

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                repository.ensureProfileExists(
                    userId = currentUserId,
                    displayName = user.displayName ?: "Manuel",
                    email = user.email
                )
            }
        }
        viewModelScope.launch {
            automationOrchestrator.loadSavedCheckpoint()
        }
        viewModelScope.launch {
            networkStatus.collect { net ->
                val cp = automationCheckpoint.value
                if (net.isOnline &&
                    cp.runId.isNotBlank() &&
                    cp.status == AutomationRunStatus.PAUSED_OFFLINE &&
                    cp.dataApprovedForRun &&
                    (automationJob == null || automationJob?.isActive == false)
                ) {
                    resumeAutomationRun()
                }
            }
        }
    }

    // --- 3A. SISTEMA DE AUTOMATIZACIÓN COMPLETO ---

    fun startAutomationOrder(order: String, confirmMobileData: Boolean = false) {
        automationJob?.cancel()
        automationJob = viewModelScope.launch {
            val actors = (actorsState.value as? UiState.Success)?.data.orEmpty()
            automationOrchestrator.startNewOrder(
                rawOrder = order,
                isOnline = { networkStatus.value.isOnline },
                networkStatus = networkStatus.value,
                settings = dataSaverSettings.value,
                isDataSaverActive = { isDataSaverActive() },
                actors = actors,
                ttsState = _ttsStudioState.value,
                onTraffic = { used, saved -> recordTraffic(used, saved) },
                confirmMobileData = confirmMobileData
            )
        }
    }

    fun confirmAutomationMobileData() {
        automationJob?.cancel()
        automationJob = viewModelScope.launch {
            val actors = (actorsState.value as? UiState.Success)?.data.orEmpty()
            automationOrchestrator.confirmMobileDataAndResume(
                isOnline = { networkStatus.value.isOnline },
                isDataSaverActive = { isDataSaverActive() },
                actors = actors,
                ttsState = _ttsStudioState.value,
                onTraffic = { used, saved -> recordTraffic(used, saved) }
            )
        }
    }

    fun resumeAutomationRun() {
        if (automationJob?.isActive == true) return
        automationJob = viewModelScope.launch {
            val actors = (actorsState.value as? UiState.Success)?.data.orEmpty()
            automationOrchestrator.resumeExisting(
                isOnline = { networkStatus.value.isOnline },
                isDataSaverActive = { isDataSaverActive() },
                actors = actors,
                ttsState = _ttsStudioState.value,
                onTraffic = { used, saved -> recordTraffic(used, saved) }
            )
        }
    }

    fun approveAndDownloadAutomation() {
        val cp = automationCheckpoint.value
        val mp4File = cp.mp4Path.takeIf { it.isNotBlank() }?.let { File(it) }
        val wavFile = cp.narrationWavPath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (!cp.voiceLockPassed || mp4File == null || !mp4File.exists()) {
            _bannerMessage.value = "Candado de voz bloqueado: verifica que el video tenga narración audible."
            return
        }
        viewModelScope.launch {
            val stamp = System.currentTimeMillis()
            val mp4Res = MediaUtils.saveFileToPublicDownloads(
                appContext,
                mp4File,
                "LIRIN_Auto_$stamp.mp4",
                "video/mp4"
            )
            if (wavFile != null && wavFile.exists()) {
                MediaUtils.saveFileToPublicDownloads(
                    appContext,
                    wavFile,
                    "LIRIN_Auto_Voz_$stamp.wav",
                    "audio/wav"
                )
            }
            mp4Res.onSuccess { msg ->
                automationOrchestrator.markApprovedCompleted("Aprobado y guardado: $msg (y audio WAV separado).")
                _bannerMessage.value = msg
            }.onFailure { err ->
                _bannerMessage.value = "No se pudo guardar: ${err.localizedMessage ?: "error"}"
            }
        }
    }

    fun markAutomationPublishedApproved() {
        viewModelScope.launch {
            automationOrchestrator.markApprovedCompleted("Aprobado para publicar con tu título, descripción y hashtags.")
        }
    }

    fun resetAutomationRun() {
        automationJob?.cancel()
        automationJob = null
        viewModelScope.launch {
            automationOrchestrator.clearCheckpoint()
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun isDataSaverActive(): Boolean = dataSaverSettings.value.isDataSaverActive(networkStatus.value)

    // --- ESCUCHA COMPLETA SIN INTERRUPCIONES ---

    fun startFullListening() = speechListenController.startPatientListening()
    fun stopFullListening() = speechListenController.stopListening()
    fun editFullListenText(text: String) = speechListenController.setEditedText(text)
    fun clearFullListen() = speechListenController.clear()

    // --- INTERNET REAL & CONEXIÓN ---

    fun runLiveInternetTest() {
        if (!networkStatus.value.isOnline) {
            _internetTestState.value = InternetTestUiState.Error("Tu teléfono está sin conexión a internet.")
            return
        }
        viewModelScope.launch {
            _internetTestState.value = InternetTestUiState.Testing
            try {
                val res = aiService.testLiveInternetConnection()
                _internetTestState.value = InternetTestUiState.Success(res)
                recordTraffic(used = 3_500L, saved = 0L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _internetTestState.value = InternetTestUiState.Error(friendlySpanishAiError(e))
            }
        }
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
                _bannerMessage.value = "Sin conexión: tu consulta se guardó como borrador y podrás enviarla cuando tengas señal."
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
                val canCache = currentMessages.isEmpty() && effectiveMode != BrainMode.INTERNET
                val cacheKey = "${effectiveMode.key}|$shortMode|$prompt"
                val cached = if (canCache) dataSaverStore.getCachedResponse(cacheKey) else null
                if (cached != null) {
                    repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = cached,
                        modelUsed = "Caché ahorro",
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

                if (canCache) {
                    dataSaverStore.putCachedResponse(cacheKey, replyText)
                }
                val usedBytes = (prompt.length + replyText.length).toLong() * 2L
                val savedBytes = if (shortMode) (usedBytes * 0.45).toLong() else 0L
                recordTraffic(used = usedBytes, saved = savedBytes)
                _brainStreamState.value = BrainStreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brain chat timeout", e)
                _brainStreamState.value = BrainStreamState.Error(
                    "La consulta tardó demasiado. Intenta con una frase más directa."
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
            volume = ttsState.voiceVolume,
            pauseMs = ttsState.pauseMs,
            label = "Lectura de Cerebro"
        )
    }

    fun stopAudioPlayback() = voiceAudioController.stopAll()
    fun pauseOrResumeAudioPlayback() = voiceAudioController.pauseOrResume()

    // --- BORRADORES SIN CONEXIÓN ---

    fun syncOfflineDraft(draft: OfflineDraft) {
        if (!networkStatus.value.isOnline) {
            _bannerMessage.value = "Aún sigues sin señal de internet."
            return
        }
        viewModelScope.launch {
            dataSaverStore.removeOfflineDraft(draft.id)
            when (draft.kind) {
                "study" -> createStudySession(draft.prompt, draft.extra.ifBlank { "intermedio" })
                "video" -> createAutoVideo(
                    prompt = draft.prompt,
                    genre = VideoGenre.fromKey(draft.extra),
                    visualMode = VideoGenre.fromKey(draft.extra).defaultVisualMode,
                    aspectRatio = "16:9",
                    durationSeconds = 8,
                    actorIds = emptyList(),
                    voiceId = _ttsStudioState.value.selectedVoiceId,
                    prayerMode = false,
                    customImageUris = emptyList(),
                    confirmMobileData = true
                )
                else -> {
                    _selectedBrainMode.value = BrainMode.fromKey(draft.extra)
                    sendBrainMessage(draft.prompt, syncedFromDraft = true)
                }
            }
        }
    }

    fun deleteOfflineDraft(draftId: String) {
        viewModelScope.launch { dataSaverStore.removeOfflineDraft(draftId) }
    }

    // --- VIDEO AUTOMÁTICO + CANDADO DE VOZ ---

    fun selectVideoGenre(genre: VideoGenre) {
        _selectedVideoGenre.value = genre
        if (genre == VideoGenre.ORACION) {
            activatePrayerSingleVoiceMode()
        } else {
            selectCastVoice(genre.defaultVoiceId)
        }
    }

    fun dismissVideoMobileConfirm() {
        _videoStudioState.value = VideoStudioState.Idle
    }

    fun createAutoVideo(
        prompt: String,
        genre: VideoGenre,
        visualMode: String,
        aspectRatio: String,
        durationSeconds: Int,
        actorIds: List<String>,
        voiceId: String,
        prayerMode: Boolean,
        customImageUris: List<Uri>,
        confirmMobileData: Boolean = false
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
                        title = "${genre.title}: ${cleanPrompt.take(36)}",
                        prompt = cleanPrompt,
                        extra = genre.key,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
                _bannerMessage.value = "Sin conexión: video guardado como borrador para crear en cuanto tengas red."
            }
            return
        }

        // Aviso antes de consumos grandes en datos móviles (sin bloquear esperando Wi-Fi inexistente)
        if (net.isMetered && settings.wifiOnlyHeavyDownloads && !confirmMobileData) {
            val estMb = if (saverActive) "~0.8 a 1.5 MB" else "~2.5 a 4.0 MB"
            _videoStudioState.value = VideoStudioState.MobileDataConfirmNeeded(
                prompt = cleanPrompt,
                genre = genre,
                visualMode = visualMode,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds,
                actorIds = actorIds,
                voiceId = voiceId,
                prayerMode = prayerMode,
                customImageUris = customImageUris,
                estimatedMb = estMb
            )
            return
        }

        viewModelScope.launch {
            try {
                val allActors = (actorsState.value as? UiState.Success)?.data ?: emptyList()
                val chosenActors = allActors.filter { it.id in actorIds }
                val actorDescriptions = chosenActors.map {
                    "- ${it.name} (${it.visualStyle}): ${it.appearancePrompt}. Personalidad: ${it.personality}"
                }

                val effectiveVoiceId = if (prayerMode || genre == VideoGenre.ORACION) {
                    VoiceCatalog.PRAYER_VOICE_ID
                } else {
                    voiceId
                }
                val voiceProfile = VoiceCatalog.byId(effectiveVoiceId)
                val ttsCfg = _ttsStudioState.value

                _videoStudioState.value = VideoStudioState.Working(
                    "1/4 Creando guion, escenas de personajes adultos y narración...",
                    0.22f
                )
                val storyboard = aiService.generateVideoStoryboard(
                    prompt = cleanPrompt,
                    genre = genre,
                    visualMode = visualMode,
                    aspectRatio = aspectRatio,
                    durationSeconds = durationSeconds,
                    actorDescriptions = actorDescriptions,
                    prayerMode = prayerMode || genre == VideoGenre.ORACION,
                    useInternetResearch = genre == VideoGenre.DOCUMENTALES
                )

                // 2/4: Generar narración WAV audible separada
                _videoStudioState.value = VideoStudioState.Working(
                    "2/4 Grabando narración con '${voiceProfile.displayName}'...",
                    0.46f
                )
                val narrationFileName = "lirin_nar_${System.currentTimeMillis()}.wav"
                var narrationWav: File? = null
                var narrationUsedCloud = false

                if (ttsCfg.useCloudGeminiTts && !saverActive) {
                    try {
                        val audio = aiService.generateGeminiSpeech(
                            textToSpeak = storyboard.narrationScript,
                            geminiVoiceName = voiceProfile.geminiVoiceName,
                            styleHint = if (prayerMode) "serena, pausada y unificada para oración" else voiceProfile.description
                        )
                        narrationWav = MediaUtils.writeAudioAsWavFile(
                            context = appContext,
                            fileName = narrationFileName,
                            rawAudioBytes = audio.bytes,
                            mimeType = audio.mimeType
                        )
                        narrationUsedCloud = narrationWav.exists() && narrationWav.length() > 1024L
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Cloud Gemini TTS failed for video; using local es-419 synthesizer", e)
                    }
                }

                if (narrationWav == null || !narrationWav.exists() || narrationWav.length() <= 1024L) {
                    val effRate = if (prayerMode) 0.92f else ttsCfg.speechRate
                    val effPitch = if (prayerMode) 0.97f else ttsCfg.speechPitch
                    narrationWav = voiceAudioController.synthesizeLocalToWav(
                        text = storyboard.narrationScript,
                        fileName = narrationFileName,
                        rate = effRate,
                        pitch = effPitch
                    )
                }

                // 3/4: Fotogramas visuales (fotos propias, Gemini Nano Banana o tarjetas escénicas gratuitas)
                _videoStudioState.value = VideoStudioState.Working(
                    "3/4 Generando escenas visuales adultas en pantalla grande...",
                    0.68f
                )
                val bitmaps = mutableListOf<Bitmap>()
                var visualNotice: String? = null

                if (customImageUris.isNotEmpty()) {
                    bitmaps.addAll(MediaUtils.loadCompressedBitmapsFromUris(appContext, customImageUris, saverActive))
                }

                if (bitmaps.isEmpty()) {
                    try {
                        val limit = if (saverActive) 1 else 2
                        for (vp in storyboard.visualPrompts.take(limit)) {
                            val bmp = aiService.generateKeyframeBitmap(vp, aspectRatio)
                            if (bmp != null) bitmaps.add(bmp)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Nano Banana visual gen hit limit/error", e)
                        visualNotice = "${friendlySpanishAiError(e)} Alternativa gratuita aplicada: " +
                            "ensamblamos tu video con tarjetas visuales de escenas, subtítulos grandes y la narración completa (también puedes añadir tus propias fotos)."
                    }
                }

                if (bitmaps.isEmpty()) {
                    bitmaps.addAll(
                        MediaUtils.buildStoryboardSceneCards(
                            sceneCaptions = storyboard.sceneCaptions,
                            genreLabel = genre.title.uppercase(),
                            aspectRatio = aspectRatio
                        )
                    )
                    if (visualNotice == null) {
                        visualNotice = "Modo ligero/gratuito activo: video ensamblado con guion escénico ilustrado, subtítulos grandes y narración real."
                    }
                }

                // 4/4: Ensamblado H.264 + AAC (voz + música suave bajo la voz) + Subtítulos + Candado de Voz
                _videoStudioState.value = VideoStudioState.Working(
                    "4/4 Sincronizando subtítulos, música bajo la voz y Candado de voz...",
                    0.88f
                )
                val mp4FileName = "lirin_vid_${System.currentTimeMillis()}.mp4"
                val encoded = MediaUtils.encodeNarratedMp4(
                    context = appContext,
                    fileName = mp4FileName,
                    bitmaps = bitmaps,
                    narrationWavFile = narrationWav,
                    narrationText = storyboard.narrationScript,
                    aspectRatio = aspectRatio,
                    minDurationSeconds = durationSeconds,
                    voiceVolume = ttsCfg.voiceVolume,
                    musicVolume = if (prayerMode) 0.15f else ttsCfg.musicVolume,
                    dataSaverActive = saverActive
                )

                val lockPassed = encoded?.verification?.passed == true
                val lockReason = encoded?.verification?.reason
                    ?: "Candado de voz bloqueado: no se pudo generar la pista de audio en el MP4."

                val charactersList = (chosenActors.map { it.name } + storyboard.charactersDetected)
                    .distinct()
                    .take(10)

                val project = VideoProject(
                    userId = currentUserId,
                    prompt = cleanPrompt,
                    style = genre.key,
                    visualMode = visualMode,
                    aspectRatio = aspectRatio,
                    durationSeconds = ((encoded?.verification?.durationMs ?: (durationSeconds * 1000L)) / 1000L).coerceIn(4L, 30L),
                    status = "listo",
                    storyboardSummary = storyboard.storyboardSummary,
                    sceneCaptions = storyboard.sceneCaptions,
                    narrationText = storyboard.narrationScript,
                    videoSummary = storyboard.videoSummary,
                    qualityMode = if (saverActive) "ahorro" else "alta",
                    charactersUsed = charactersList,
                    voiceId = voiceProfile.id,
                    voiceName = voiceProfile.displayName,
                    prayerMode = prayerMode || genre == VideoGenre.ORACION,
                    voiceLockPassed = lockPassed,
                    voiceLockReason = lockReason,
                    localVideoFileName = encoded?.mp4File?.name.orEmpty(),
                    localAudioFileName = narrationWav?.name.orEmpty()
                )
                repository.saveVideoProject(currentUserId, project)

                val estimatedTraffic = (if (narrationUsedCloud) 90_000L else 4_000L) +
                    (if (bitmaps.size <= 2 && visualNotice == null) 210_000L else 6_000L)
                recordTraffic(
                    used = estimatedTraffic,
                    saved = if (saverActive) 450_000L else 0L
                )

                _videoStudioState.value = VideoStudioState.Ready(
                    project = project,
                    localMp4Path = encoded?.mp4File?.absolutePath,
                    localNarrationWavPath = narrationWav?.absolutePath,
                    keyframeBitmaps = bitmaps,
                    noticeMessage = visualNotice
                )
            } catch (e: TimeoutCancellationException) {
                _videoStudioState.value = VideoStudioState.Error("La creación del video tardó demasiado. Intenta con menor duración o modo Ahorro.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto video failed", e)
                _videoStudioState.value = VideoStudioState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun downloadFileToPhone(
        file: File,
        displayName: String,
        mimeType: String
    ) {
        viewModelScope.launch {
            MediaUtils.saveFileToPublicDownloads(appContext, file, displayName, mimeType)
                .onSuccess { msg -> _bannerMessage.value = msg }
                .onFailure { err -> _bannerMessage.value = "No se pudo guardar: ${err.localizedMessage ?: "error"}" }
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
                    style = VideoGenre.DOCUMENTALES.key,
                    visualMode = "humano_realista",
                    aspectRatio = "16:9",
                    durationSeconds = (extracted.durationMs / 1000L).coerceIn(4L, 30L),
                    status = "listo",
                    storyboardSummary = summary,
                    sceneCaptions = emptyList(),
                    narrationText = "",
                    videoSummary = summary.take(350),
                    qualityMode = if (saverActive) "ahorro" else "alta",
                    charactersUsed = emptyList(),
                    voiceId = VoiceCatalog.DEFAULT_VOICE_ID,
                    voiceName = "Análisis visual",
                    prayerMode = false,
                    voiceLockPassed = false,
                    voiceLockReason = "Resumen de video externo (sin exportación como video propio).",
                    localVideoFileName = "",
                    localAudioFileName = ""
                )
                repository.saveVideoProject(currentUserId, project)

                val savedLabel = if (savedBytes > 0L) {
                    "Compresión móvil: ahorraste aprox. ${com.example.core.formatBytesSpanish(savedBytes)}."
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

    // --- ACTORES PROPIOS ---

    fun saveCustomActor(
        name: String,
        visualStyle: String,
        appearancePrompt: String,
        personality: String,
        voiceId: String
    ) {
        val voice = VoiceCatalog.byId(voiceId)
        viewModelScope.launch {
            repository.saveCustomActor(
                currentUserId,
                CustomActor(
                    userId = currentUserId,
                    name = name.trim(),
                    visualStyle = visualStyle,
                    appearancePrompt = appearancePrompt.trim(),
                    personality = personality.trim(),
                    voiceId = voice.id,
                    voiceName = voice.displayName
                )
            ).onSuccess {
                _bannerMessage.value = "Actor propio '${name.trim()}' guardado para usar en videos e historias."
            }.onFailure {
                _bannerMessage.value = friendlySpanishFirestoreError(it)
            }
        }
    }

    fun deleteCustomActor(actorId: String) {
        viewModelScope.launch {
            repository.deleteCustomActor(currentUserId, actorId)
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    // --- DESARROLLADOR DE HISTORIAS ---

    fun developStory(premise: String, genre: VideoGenre, actorIds: List<String>) {
        val clean = premise.trim()
        if (clean.isEmpty()) return
        if (!networkStatus.value.isOnline) {
            _storyDevState.value = StoryDevState.Error("Necesitas conexión a internet para desarrollar la historia.")
            return
        }
        viewModelScope.launch {
            _storyDevState.value = StoryDevState.Working
            try {
                val actors = (actorsState.value as? UiState.Success)?.data.orEmpty().filter { it.id in actorIds }
                val actorDesc = actors.map { "${it.name} (${it.visualStyle}): ${it.appearancePrompt}. ${it.personality}" }
                val generated = aiService.developStoryProject(clean, genre, actorDesc)
                val voice = VoiceCatalog.byId(_ttsStudioState.value.selectedVoiceId)
                val project = StoryProject(
                    userId = currentUserId,
                    title = generated.title,
                    genre = genre.key,
                    synopsis = generated.synopsis,
                    charactersSummary = generated.charactersSummary,
                    chapters = generated.chapters,
                    narrationScript = generated.narrationScript,
                    voiceName = voice.displayName
                )
                repository.saveStoryProject(currentUserId, project)
                    .onSuccess { newId ->
                        _storyDevState.value = StoryDevState.Ready(project.copy(id = newId))
                    }
                    .onFailure { err ->
                        _storyDevState.value = StoryDevState.Error(friendlySpanishFirestoreError(err))
                    }
                recordTraffic(used = 8_000L, saved = 0L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _storyDevState.value = StoryDevState.Error(friendlySpanishAiError(e))
            }
        }
    }

    fun deleteStoryProject(storyId: String) {
        viewModelScope.launch {
            repository.deleteStoryProject(currentUserId, storyId)
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    // --- VOCES Y ELENCO DE 30 VOCES ---

    fun selectLiveVoice(voiceId: String) {
        _liveVoiceState.value = _liveVoiceState.value.copy(selectedVoiceId = voiceId)
    }

    fun startLiveVoiceConversation() {
        if (!networkStatus.value.isOnline) {
            _liveVoiceState.value = _liveVoiceState.value.copy(
                errorMessage = "La conversación por voz en vivo requiere conexión a internet."
            )
            return
        }
        stopLiveVoiceConversation()
        val voice = VoiceCatalog.byId(_liveVoiceState.value.selectedVoiceId)
        val tone = (profileState.value as? UiState.Success)?.data?.preferredTone ?: "cercano"

        liveJob = viewModelScope.launch {
            _liveVoiceState.value = _liveVoiceState.value.copy(
                isConnecting = true,
                isActive = false,
                errorMessage = null,
                statusText = "Conectando voz en vivo (${voice.displayName})..."
            )
            try {
                val model = aiService.buildLiveModel(voiceName = voice.geminiVoiceName, tone = tone)
                val session = model.connect()
                liveSession = session
                _liveVoiceState.value = _liveVoiceState.value.copy(
                    isConnecting = false,
                    isActive = true,
                    statusText = "En vivo con ${voice.displayName}. Habla tranquilo sin prisas."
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
                            statusText = "La sesión alcanzó el límite de tiempo. Inicia una nueva cuando quieras."
                        )
                    },
                    enableInterruptions = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live voice conversation failed", e)
                _liveVoiceState.value = _liveVoiceState.value.copy(
                    isConnecting = false,
                    isActive = false,
                    errorMessage = friendlySpanishAiError(e),
                    statusText = "No se pudo mantener la sesión en vivo."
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
        val voice = VoiceCatalog.byId(_liveVoiceState.value.selectedVoiceId)
        viewModelScope.launch {
            val clip = VoiceClip(
                userId = currentUserId,
                title = "Conversación en vivo (${voice.displayName})",
                transcript = lines.joinToString("\n").take(6000),
                voiceProfile = voice.displayName,
                kind = "vivo",
                speechRate = 1.0,
                speechPitch = 1.0,
                localFileName = ""
            )
            repository.saveVoiceClip(currentUserId, clip)
                .onSuccess { _bannerMessage.value = "Transcripción guardada en Registro y Voces." }
                .onFailure { _bannerMessage.value = friendlySpanishFirestoreError(it) }
        }
    }

    fun selectCastVoice(voiceId: String) {
        val v = VoiceCatalog.byId(voiceId)
        _ttsStudioState.value = _ttsStudioState.value.copy(
            selectedVoiceId = v.id,
            speechRate = v.defaultRate,
            speechPitch = v.defaultPitch,
            pauseMs = v.defaultPauseMs,
            prayerMode = v.category == "Oración",
            statusMessage = "Voz seleccionada: #${v.number} ${v.displayName}"
        )
        _liveVoiceState.value = _liveVoiceState.value.copy(selectedVoiceId = v.id)
    }

    fun updateTtsConfig(
        voiceId: String? = null,
        useCloud: Boolean? = null,
        volume: Float? = null,
        rate: Float? = null,
        pitch: Float? = null,
        pauseMs: Int? = null,
        musicVolume: Float? = null
    ) {
        val curr = _ttsStudioState.value
        val nextVol = volume ?: curr.voiceVolume
        val nextRate = rate ?: curr.speechRate
        val nextPitch = pitch ?: curr.speechPitch
        _ttsStudioState.value = curr.copy(
            selectedVoiceId = voiceId ?: curr.selectedVoiceId,
            useCloudGeminiTts = useCloud ?: curr.useCloudGeminiTts,
            voiceVolume = nextVol,
            speechRate = nextRate,
            speechPitch = nextPitch,
            pauseMs = pauseMs ?: curr.pauseMs,
            musicVolume = musicVolume ?: curr.musicVolume
        )
        voiceAudioController.updatePlaybackSettingsIfPlaying(nextRate, nextPitch, nextVol)
    }

    fun resetToNormalPleasantVoice() {
        _ttsStudioState.value = _ttsStudioState.value.copy(
            selectedVoiceId = VoiceCatalog.DEFAULT_VOICE_ID,
            voiceVolume = VoiceCatalog.NORMAL_VOICE_VOLUME,
            speechRate = VoiceCatalog.NORMAL_RATE,
            speechPitch = VoiceCatalog.NORMAL_PITCH,
            pauseMs = VoiceCatalog.NORMAL_PAUSE_MS,
            musicVolume = VoiceCatalog.NORMAL_MUSIC_VOLUME,
            prayerMode = false,
            statusMessage = "Restablecido a voz normal y agradable (Sofía Serena)."
        )
        voiceAudioController.updatePlaybackSettingsIfPlaying(
            VoiceCatalog.NORMAL_RATE,
            VoiceCatalog.NORMAL_PITCH,
            VoiceCatalog.NORMAL_VOICE_VOLUME
        )
    }

    fun activatePrayerSingleVoiceMode() {
        val prayerVoice = VoiceCatalog.byId(VoiceCatalog.PRAYER_VOICE_ID)
        _ttsStudioState.value = _ttsStudioState.value.copy(
            selectedVoiceId = prayerVoice.id,
            voiceVolume = 0.95f,
            speechRate = prayerVoice.defaultRate,
            speechPitch = prayerVoice.defaultPitch,
            pauseMs = prayerVoice.defaultPauseMs,
            musicVolume = 0.15f,
            prayerMode = true,
            statusMessage = "Modo Oración activo: una sola voz agradable (${prayerVoice.displayName}), ritmo sereno y sincronizado."
        )
    }

    fun synthesizeAndPlayTts(text: String, saveToLibrary: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val cfg = _ttsStudioState.value
        val voice = VoiceCatalog.byId(cfg.selectedVoiceId)
        val saverActive = isDataSaverActive()
        val net = networkStatus.value

        viewModelScope.launch {
            _ttsStudioState.value = cfg.copy(isGenerating = true, errorMessage = null, statusMessage = null)
            val fileName = "lirin_voz_${System.currentTimeMillis()}.wav"

            if (cfg.useCloudGeminiTts && net.isOnline && !saverActive) {
                try {
                    val audio = aiService.generateGeminiSpeech(
                        textToSpeak = clean,
                        geminiVoiceName = voice.geminiVoiceName,
                        styleHint = if (cfg.prayerMode) "serena y pausada para oración" else voice.description
                    )
                    val wavFile = MediaUtils.writeAudioAsWavFile(
                        context = appContext,
                        fileName = fileName,
                        rawAudioBytes = audio.bytes,
                        mimeType = audio.mimeType
                    )
                    recordTraffic(used = audio.bytes.size.toLong(), saved = 0L)
                    voiceAudioController.playAudioFile(wavFile, cfg.speechRate, cfg.speechPitch, cfg.voiceVolume, clean.take(40))
                    if (saveToLibrary) {
                        repository.saveVoiceClip(
                            currentUserId,
                            VoiceClip(
                                userId = currentUserId,
                                title = clean.take(60),
                                transcript = clean.take(6000),
                                voiceProfile = voice.displayName,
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
                        statusMessage = if (saveToLibrary) "Audio generado con ${voice.displayName} y guardado." else "Reproduciendo con ${voice.displayName}."
                    )
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Gemini TTS failed, falling back to local Spanish TTS", e)
                }
            }

            val localWav = if (saveToLibrary) {
                voiceAudioController.synthesizeLocalToWav(clean, fileName, cfg.speechRate, cfg.speechPitch)
            } else null

            voiceAudioController.speakLocal(
                text = clean,
                rate = cfg.speechRate,
                pitch = cfg.speechPitch,
                volume = cfg.voiceVolume,
                pauseMs = cfg.pauseMs,
                label = "${voice.displayName} (Local)"
            )
            if (saveToLibrary) {
                repository.saveVoiceClip(
                    currentUserId,
                    VoiceClip(
                        userId = currentUserId,
                        title = clean.take(60),
                        transcript = clean.take(6000),
                        voiceProfile = "${voice.displayName} (Local)",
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
                lastModelUsed = "Voz local sin gasto de datos",
                statusMessage = if (saverActive) {
                    "Ahorro de datos activo: reproducido con voz local (${voice.displayName}) sin gastar datos."
                } else {
                    "Reproducido en español con ${voice.displayName}."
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
            voiceAudioController.playAudioFile(file, cfg.speechRate, cfg.speechPitch, cfg.voiceVolume, clip.title)
        } else {
            voiceAudioController.speakLocal(clip.transcript, cfg.speechRate, cfg.speechPitch, cfg.voiceVolume, cfg.pauseMs, clip.title)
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
        viewModelScope.launch { dataSaverStore.setForceDataSaver(enabled) }
    }

    fun setShortResponses(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setShortResponses(enabled)
            repository.updateProfilePreferences(currentUserId, shortResponsesDefault = enabled)
        }
    }

    fun setWifiOnlyHeavyDownloads(enabled: Boolean) {
        viewModelScope.launch { dataSaverStore.setWifiOnlyHeavyDownloads(enabled) }
    }

    fun setLargeTextEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dataSaverStore.setLargeTextEnabled(enabled)
            repository.updateProfilePreferences(currentUserId, largeTextEnabled = enabled)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { dataSaverStore.setThemeMode(mode) }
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
        speechListenController.release()
        networkMonitor.unregister()
    }
}
