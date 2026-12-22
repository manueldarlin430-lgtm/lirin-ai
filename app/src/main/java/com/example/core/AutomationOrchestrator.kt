package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.AutomationCheckpoint
import com.example.data.AutomationRunStatus
import com.example.data.CustomActor
import com.example.data.GeminiAiService
import com.example.data.LirinFirestoreRepository
import com.example.data.VideoGenre
import com.example.data.VideoProject
import com.example.data.friendlySpanishAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

private const val TAG = "AutomationOrchestrator"

val AUTOMATION_STEP_TITLES = listOf(
    "Entender orden completa",
    "Guion maestro",
    "Reparto y voces",
    "Escenas visuales",
    "Animación y ritmo",
    "Narración grabada",
    "Subtítulos sincronizados",
    "Música bajo la voz",
    "Control de calidad /100",
    "Candado de voz y MP4",
    "Registro y paquete final"
)

class AutomationOrchestrator(
    private val appContext: Context,
    private val currentUserId: String,
    private val repository: LirinFirestoreRepository,
    private val dataSaverStore: DataSaverStore,
    private val aiService: GeminiAiService,
    private val voiceAudioController: VoiceAudioController
) {
    private val _checkpoint = MutableStateFlow(AutomationCheckpoint())
    val checkpoint: StateFlow<AutomationCheckpoint> = _checkpoint.asStateFlow()

    suspend fun loadSavedCheckpoint() {
        dataSaverStore.automationCheckpointFlow.collect { saved ->
            if (saved != null && _checkpoint.value.runId.isBlank() && saved.runId.isNotBlank()) {
                _checkpoint.value = saved
            }
        }
    }

    private suspend fun persist(updated: AutomationCheckpoint) {
        val stamped = updated.copy(updatedAtMillis = System.currentTimeMillis())
        _checkpoint.value = stamped
        dataSaverStore.saveAutomationCheckpoint(stamped)
    }

    suspend fun startNewOrder(
        rawOrder: String,
        isOnline: () -> Boolean,
        networkStatus: NetworkStatus,
        settings: DataSaverSettings,
        isDataSaverActive: () -> Boolean,
        actors: List<CustomActor>,
        ttsState: com.example.ui.TtsStudioState,
        onTraffic: suspend (Long, Long) -> Unit,
        confirmMobileData: Boolean = false
    ) {
        val clean = rawOrder.trim()
        if (clean.isEmpty()) return
        val saverActive = isDataSaverActive()
        val estMb = if (saverActive) "~0.9 a 1.6 MB" else "~2.5 a 4.5 MB"
        val runId = "auto_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"

        val cp = AutomationCheckpoint(
            runId = runId,
            orderPrompt = clean,
            status = when {
                !isOnline() -> AutomationRunStatus.PAUSED_OFFLINE
                networkStatus.isMetered && settings.wifiOnlyHeavyDownloads && !confirmMobileData ->
                    AutomationRunStatus.NEEDS_DATA_APPROVAL
                else -> AutomationRunStatus.RUNNING
            },
            currentStepIndex = if (!isOnline()) 1 else 0,
            stepDetail = if (!isOnline()) {
                "Sin internet al iniciar. Tu orden quedó guardada en Paso 1/11."
            } else {
                "Preparando orden completa..."
            },
            estimatedMobileMb = estMb,
            dataApprovedForRun = confirmMobileData || !networkStatus.isMetered || !settings.wifiOnlyHeavyDownloads
        )
        persist(cp)

        if (cp.status != AutomationRunStatus.RUNNING) return

        executeFromCheckpoint(
            initial = cp,
            isOnline = isOnline,
            isDataSaverActive = isDataSaverActive,
            actors = actors,
            ttsState = ttsState,
            onTraffic = onTraffic
        )
    }

    suspend fun confirmMobileDataAndResume(
        isOnline: () -> Boolean,
        isDataSaverActive: () -> Boolean,
        actors: List<CustomActor>,
        ttsState: com.example.ui.TtsStudioState,
        onTraffic: suspend (Long, Long) -> Unit
    ) {
        val curr = _checkpoint.value
        if (curr.runId.isBlank()) return
        val updated = curr.copy(
            dataApprovedForRun = true,
            status = AutomationRunStatus.RUNNING,
            errorMessage = ""
        )
        persist(updated)
        executeFromCheckpoint(updated, isOnline, isDataSaverActive, actors, ttsState, onTraffic)
    }

    suspend fun resumeExisting(
        isOnline: () -> Boolean,
        isDataSaverActive: () -> Boolean,
        actors: List<CustomActor>,
        ttsState: com.example.ui.TtsStudioState,
        onTraffic: suspend (Long, Long) -> Unit
    ) {
        val curr = _checkpoint.value
        if (curr.runId.isBlank() || curr.status == AutomationRunStatus.AWAITING_FINAL_APPROVAL) return
        val updated = curr.copy(
            status = AutomationRunStatus.RUNNING,
            errorMessage = ""
        )
        persist(updated)
        executeFromCheckpoint(updated, isOnline, isDataSaverActive, actors, ttsState, onTraffic)
    }

    suspend fun clearCheckpoint() {
        val runId = _checkpoint.value.runId
        if (runId.isNotBlank()) {
            File(appContext.filesDir, "automation_runs/$runId").deleteRecursively()
        }
        _checkpoint.value = AutomationCheckpoint()
        dataSaverStore.clearAutomationCheckpoint()
    }

    suspend fun markApprovedCompleted(notice: String) {
        val curr = _checkpoint.value
        if (curr.runId.isBlank()) return
        persist(
            curr.copy(
                status = AutomationRunStatus.APPROVED_COMPLETED,
                noticeMessage = notice
            )
        )
    }

    private suspend fun executeFromCheckpoint(
        initial: AutomationCheckpoint,
        isOnline: () -> Boolean,
        isDataSaverActive: () -> Boolean,
        actors: List<CustomActor>,
        ttsState: com.example.ui.TtsStudioState,
        onTraffic: suspend (Long, Long) -> Unit
    ) {
        var cp = initial
        val saverActive = isDataSaverActive()

        fun ensureInternetForStep(stepName: String): Boolean {
            if (isOnline()) return true
            return false
        }

        try {
            // PASO 1: Entender la orden completa
            if (cp.currentStepIndex < 1 || cp.understoodSummary.isBlank()) {
                if (!ensureInternetForStep("Entender orden")) {
                    persist(cp.copy(status = AutomationRunStatus.PAUSED_OFFLINE, stepDetail = "Sin internet en Paso 1/11. Tu orden quedó guardada."))
                    return
                }
                cp = cp.copy(status = AutomationRunStatus.RUNNING, currentStepIndex = 1, stepDetail = "Analizando tu orden completa...")
                persist(cp)

                val parsed = aiService.parseAutomationOrder(cp.orderPrompt, actors)
                val voice = VoiceCatalog.byId(parsed.voiceId)
                val matchedNames = actors.filter { it.id in parsed.matchedActorIds }.map { it.name }

                cp = cp.copy(
                    understoodSummary = parsed.understoodSummary,
                    genreKey = parsed.genre.key,
                    visualMode = parsed.visualMode,
                    aspectRatio = parsed.aspectRatio,
                    durationSeconds = parsed.durationSeconds,
                    prayerMode = parsed.prayerMode,
                    voiceId = voice.id,
                    voiceName = voice.displayName,
                    charactersUsed = matchedNames
                )
                onTraffic(3_500L, 0L)
                persist(cp)
            }

            val genre = VideoGenre.fromKey(cp.genreKey)

            // PASO 2: Guion maestro
            if (cp.currentStepIndex < 2 || cp.narrationScript.isBlank() || cp.sceneCaptions.isEmpty()) {
                if (!ensureInternetForStep("Guion")) {
                    persist(cp.copy(status = AutomationRunStatus.PAUSED_OFFLINE, stepDetail = "Sin internet en Paso 2/11 (Guion). Se reanudará aquí."))
                    return
                }
                cp = cp.copy(currentStepIndex = 2, stepDetail = "Escribiendo guion maestro y escenas adultas...")
                persist(cp)

                val matchedActorDesc = actors.filter { it.name in cp.charactersUsed }.map {
                    "- ${it.name} (${it.visualStyle}): ${it.appearancePrompt}. ${it.personality}"
                }
                val storyboard = aiService.generateVideoStoryboard(
                    prompt = cp.orderPrompt,
                    genre = genre,
                    visualMode = cp.visualMode,
                    aspectRatio = cp.aspectRatio,
                    durationSeconds = cp.durationSeconds,
                    actorDescriptions = matchedActorDesc,
                    prayerMode = cp.prayerMode,
                    useInternetResearch = genre == VideoGenre.DOCUMENTALES
                )
                val combinedChars = (cp.charactersUsed + storyboard.charactersDetected).distinct().take(10)
                cp = cp.copy(
                    storyboardSummary = storyboard.storyboardSummary,
                    sceneCaptions = storyboard.sceneCaptions.ifEmpty { listOf(cp.orderPrompt) },
                    visualPrompts = storyboard.visualPrompts.ifEmpty { listOf(cp.orderPrompt) },
                    narrationScript = storyboard.narrationScript,
                    videoSummary = storyboard.videoSummary,
                    charactersUsed = combinedChars
                )
                onTraffic(6_000L, 0L)
                persist(cp)
            }

            // PASO 3: Reparto y voces
            if (cp.currentStepIndex < 3) {
                val voice = VoiceCatalog.byId(cp.voiceId)
                cp = cp.copy(
                    currentStepIndex = 3,
                    voiceId = voice.id,
                    voiceName = voice.displayName,
                    stepDetail = "Reparto asignado y voz seleccionada: ${voice.displayName}."
                )
                persist(cp)
            }

            // PASO 4: Escenas visuales individuales (guardadas como PNG por escena)
            val targetScenesCount = cp.sceneCaptions.size.coerceIn(1, 3)
            val validSavedScenes = cp.sceneFilePaths.count { MediaUtils.loadBitmapFromPath(it) != null }
            if (cp.currentStepIndex < 4 || validSavedScenes < targetScenesCount) {
                cp = cp.copy(currentStepIndex = 4, stepDetail = "Creando $targetScenesCount escenas en pantalla grande...")
                persist(cp)

                val nextPaths = cp.sceneFilePaths.toMutableList()
                while (nextPaths.size < targetScenesCount) nextPaths.add("")
                var noticeAcc = cp.noticeMessage

                for (i in 0 until targetScenesCount) {
                    if (MediaUtils.loadBitmapFromPath(nextPaths[i]) != null) continue
                    val caption = cp.sceneCaptions.getOrElse(i) { cp.orderPrompt }
                    val vPrompt = cp.visualPrompts.getOrElse(i) {
                        "Medium close-up cinematic scene of mature adults, realistic proportions, $caption"
                    }
                    var bmp: Bitmap? = null
                    if (isOnline() && (!saverActive || i == 0)) {
                        try {
                            bmp = aiService.generateKeyframeBitmap(vPrompt, cp.aspectRatio)
                            if (bmp != null) onTraffic(140_000L, 0L)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Cloud image limit/error on scene $i; using free illustrated card", e)
                            if (noticeAcc.isBlank()) {
                                noticeAcc = "${friendlySpanishAiError(e)} Alternativa gratuita aplicada para escenas sin cuota."
                            }
                        }
                    }
                    if (bmp == null) {
                        bmp = MediaUtils.buildSingleSceneCardBitmap(i, caption, genre.title.uppercase(), cp.aspectRatio)
                    }
                    nextPaths[i] = MediaUtils.saveSceneBitmapPng(appContext, cp.runId, i, bmp)
                    cp = cp.copy(sceneFilePaths = nextPaths.toList(), noticeMessage = noticeAcc)
                    persist(cp)
                }
            }

            // PASO 5: Animación y ritmo visual
            if (cp.currentStepIndex < 5) {
                cp = cp.copy(
                    currentStepIndex = 5,
                    stepDetail = "Preparando movimiento cinematográfico y transiciones entre ${cp.sceneFilePaths.size} escenas..."
                )
                persist(cp)
            }

            // PASO 6: Narración grabada verificada audible
            val existingWav = cp.narrationWavPath.takeIf { it.isNotBlank() }?.let { File(it) }
            val wavReady = existingWav != null && existingWav.exists() && cp.narrationRms > 120.0
            if (cp.currentStepIndex < 6 || !wavReady) {
                cp = cp.copy(currentStepIndex = 6, stepDetail = "Grabando narración continua con '${cp.voiceName}'...")
                persist(cp)

                val voiceProfile = VoiceCatalog.byId(cp.voiceId)
                val narFileName = "auto_nar_${cp.runId}.wav"
                var wavFile: File? = null

                if (ttsState.useCloudGeminiTts && isOnline() && !saverActive) {
                    try {
                        val audio = aiService.generateGeminiSpeech(
                            textToSpeak = cp.narrationScript,
                            geminiVoiceName = voiceProfile.geminiVoiceName,
                            styleHint = if (cp.prayerMode) "serena, pausada y unificada para oración" else voiceProfile.description
                        )
                        wavFile = MediaUtils.writeAudioAsWavFile(appContext, narFileName, audio.bytes, audio.mimeType)
                        onTraffic(audio.bytes.size.toLong(), 0L)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Cloud TTS fallback to local Spanish voice", e)
                    }
                }
                if (wavFile == null || !wavFile.exists() || wavFile.length() <= 1024L) {
                    wavFile = voiceAudioController.synthesizeLocalToWav(
                        text = cp.narrationScript,
                        fileName = narFileName,
                        rate = if (cp.prayerMode) 0.92f else ttsState.speechRate,
                        pitch = if (cp.prayerMode) 0.97f else ttsState.speechPitch
                    )
                }
                val (rms, durMs) = wavFile?.let { MediaUtils.measureWavRmsAndDuration(it) } ?: (0.0 to 0L)
                cp = cp.copy(
                    narrationWavPath = wavFile?.absolutePath.orEmpty(),
                    narrationRms = rms,
                    durationSeconds = maxOf(cp.durationSeconds, ((durMs / 1000L).toInt().coerceIn(4, 30)))
                )
                persist(cp)
            }

            // PASO 7: Subtítulos sincronizados
            if (cp.currentStepIndex < 7 || cp.subtitleCount <= 0) {
                val subs = MediaUtils.buildSyncedSubtitles(cp.narrationScript, cp.durationSeconds * 1000L)
                cp = cp.copy(
                    currentStepIndex = 7,
                    subtitleCount = subs.size,
                    stepDetail = "Sincronizando ${subs.size} bloques de subtítulos grandes..."
                )
                persist(cp)
            }

            // PASO 8: Música suave bajo la voz
            if (cp.currentStepIndex < 8) {
                val mVol = if (cp.prayerMode) 0.14f else ttsState.musicVolume
                cp = cp.copy(
                    currentStepIndex = 8,
                    stepDetail = "Ajustando música suave atenuada bajo la voz (${(mVol * 100).toInt()}%)..."
                )
                persist(cp)
            }

            // PASO 9: Control de calidad /100 (90+ aprobado; rehacer solo escena fallida)
            if (cp.currentStepIndex < 9 || cp.qualityScore < 90) {
                var passes = cp.qaPassesDone
                var repaired = cp.repairedScenesCount
                val paths = cp.sceneFilePaths.toMutableList()
                var latestReport = evaluateCurrentScenes(cp, paths)

                while (latestReport.overallScore < 90 && passes < 2) {
                    passes++
                    val badIndices = latestReport.sceneScores.mapIndexedNotNull { idx, sc ->
                        if (sc < 90) idx else null
                    }.ifEmpty {
                        val minIdx = latestReport.sceneScores.indices.minByOrNull { latestReport.sceneScores[it] } ?: 0
                        listOf(minIdx)
                    }

                    cp = cp.copy(
                        currentStepIndex = 9,
                        qaPassesDone = passes,
                        qualityScore = latestReport.overallScore,
                        sceneScores = latestReport.sceneScores,
                        sceneFeedback = latestReport.sceneFeedback,
                        stepDetail = "QA ${latestReport.overallScore}/100: rehaciendo solo escena(s) ${badIndices.joinToString(",") { (it + 1).toString() }}..."
                    )
                    persist(cp)

                    for (badIdx in badIndices) {
                        if (badIdx !in paths.indices) continue
                        val caption = cp.sceneCaptions.getOrElse(badIdx) { cp.orderPrompt }
                        val fixedBmp = if (isOnline() && !saverActive) {
                            try {
                                val refinedPrompt = "High contrast sharp cinematic medium shot of mature adult protagonist, crisp details, zero artifacts: $caption"
                                aiService.generateKeyframeBitmap(refinedPrompt, cp.aspectRatio)
                            } catch (_: Exception) {
                                null
                            }
                        } else null
                        val finalBmp = fixedBmp ?: MediaUtils.buildSingleSceneCardBitmap(badIdx, caption, genre.title.uppercase(), cp.aspectRatio)
                        paths[badIdx] = MediaUtils.saveSceneBitmapPng(appContext, cp.runId, badIdx, finalBmp)
                        repaired++
                    }
                    latestReport = evaluateCurrentScenes(cp, paths)
                }

                cp = cp.copy(
                    currentStepIndex = 9,
                    sceneFilePaths = paths,
                    sceneScores = latestReport.sceneScores,
                    sceneFeedback = latestReport.sceneFeedback,
                    qualityScore = latestReport.overallScore,
                    qualityNotes = latestReport.summaryNotes,
                    repairedScenesCount = repaired,
                    qaPassesDone = passes,
                    stepDetail = "Control de calidad: ${latestReport.overallScore}/100 (${if (latestReport.overallScore >= 90) "APROBADO" else "Con observaciones"})."
                )
                persist(cp)
            }

            // PASO 10: Candado de voz + Ensamblado final MP4
            val existingMp4 = cp.mp4Path.takeIf { it.isNotBlank() }?.let { File(it) }
            if (cp.currentStepIndex < 10 || !cp.voiceLockPassed || existingMp4 == null || !existingMp4.exists()) {
                cp = cp.copy(currentStepIndex = 10, stepDetail = "Ensamblando MP4 final y comprobando Candado de voz...")
                persist(cp)

                val bitmaps = cp.sceneFilePaths.mapNotNull { MediaUtils.loadBitmapFromPath(it) }
                    .ifEmpty {
                        MediaUtils.buildStoryboardSceneCards(cp.sceneCaptions, genre.title.uppercase(), cp.aspectRatio)
                    }
                val wavFile = cp.narrationWavPath.takeIf { it.isNotBlank() }?.let { File(it) }
                val mp4Name = "auto_vid_${cp.runId}.mp4"
                val encoded = MediaUtils.encodeNarratedMp4(
                    context = appContext,
                    fileName = mp4Name,
                    bitmaps = bitmaps,
                    narrationWavFile = wavFile,
                    narrationText = cp.narrationScript,
                    aspectRatio = cp.aspectRatio,
                    minDurationSeconds = cp.durationSeconds,
                    voiceVolume = ttsState.voiceVolume,
                    musicVolume = if (cp.prayerMode) 0.14f else ttsState.musicVolume,
                    dataSaverActive = saverActive
                )
                val lockOk = encoded?.verification?.passed == true
                val lockMsg = encoded?.verification?.reason
                    ?: "Candado de voz bloqueado: no se pudo verificar audio en el video."

                cp = cp.copy(
                    currentStepIndex = 10,
                    mp4Path = encoded?.mp4File?.absolutePath.orEmpty(),
                    voiceLockPassed = lockOk,
                    voiceLockReason = lockMsg,
                    stepDetail = lockMsg
                )
                persist(cp)
            }

            // PASO 11: Guardado automático en Registro + Paquete listo para publicar + Esperar aprobación final
            if (cp.currentStepIndex < 11 || cp.registryProjectId.isBlank() || cp.publishTitle.isBlank()) {
                if (!ensureInternetForStep("Registro y paquete")) {
                    persist(cp.copy(status = AutomationRunStatus.PAUSED_OFFLINE, stepDetail = "Video listo; faltó internet para subir al Registro y crear hashtags."))
                    return
                }
                cp = cp.copy(currentStepIndex = 11, stepDetail = "Guardando en Registro y preparando paquete listo para publicar...")
                persist(cp)

                val wavName = File(cp.narrationWavPath).name
                val mp4Name = File(cp.mp4Path).name
                var regId = cp.registryProjectId
                if (regId.isBlank()) {
                    val vidProject = VideoProject(
                        userId = currentUserId,
                        prompt = cp.orderPrompt,
                        style = cp.genreKey,
                        visualMode = cp.visualMode,
                        aspectRatio = cp.aspectRatio,
                        durationSeconds = cp.durationSeconds.toLong().coerceIn(4L, 30L),
                        status = "listo",
                        storyboardSummary = cp.storyboardSummary,
                        sceneCaptions = cp.sceneCaptions,
                        narrationText = cp.narrationScript,
                        videoSummary = "${cp.videoSummary}\n[QA Automatización: ${cp.qualityScore}/100]",
                        qualityMode = if (saverActive) "ahorro" else "alta",
                        charactersUsed = cp.charactersUsed,
                        voiceId = cp.voiceId,
                        voiceName = cp.voiceName,
                        prayerMode = cp.prayerMode,
                        voiceLockPassed = cp.voiceLockPassed,
                        voiceLockReason = cp.voiceLockReason,
                        localVideoFileName = mp4Name,
                        localAudioFileName = wavName
                    )
                    regId = repository.saveVideoProject(currentUserId, vidProject).getOrDefault("local_${cp.runId}")
                }

                val pkg = if (cp.publishTitle.isBlank()) {
                    aiService.generatePublishPackage(
                        titleSeed = cp.orderPrompt,
                        genre = genre,
                        narrationScript = cp.narrationScript,
                        charactersUsed = cp.charactersUsed,
                        voiceName = cp.voiceName,
                        qualityScore = cp.qualityScore
                    )
                } else {
                    com.example.data.PublishPackageResult(cp.publishTitle, cp.publishDescription, cp.publishHashtags)
                }
                onTraffic(2_500L, 0L)

                cp = cp.copy(
                    status = AutomationRunStatus.AWAITING_FINAL_APPROVAL,
                    currentStepIndex = 11,
                    registryProjectId = regId,
                    publishTitle = pkg.title,
                    publishDescription = pkg.description,
                    publishHashtags = pkg.hashtags,
                    stepDetail = "Automatización completada (${cp.qualityScore}/100). Esperando tu aprobación antes de descargar o publicar."
                )
                persist(cp)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Automation paused cleanly at step ${cp.currentStepIndex}", e)
            val offlineLike = !isOnline() || e is java.io.IOException
            persist(
                cp.copy(
                    status = if (offlineLike) AutomationRunStatus.PAUSED_OFFLINE else AutomationRunStatus.ERROR_RECOVERABLE,
                    errorMessage = if (offlineLike) {
                        "Se cortó internet en el paso ${cp.currentStepIndex}/11. Tu avance está guardado y continuará aquí al volver."
                    } else {
                        "${friendlySpanishAiError(e)} Avance guardado en paso ${cp.currentStepIndex}/11."
                    }
                )
            )
        }
    }

    private suspend fun evaluateCurrentScenes(
        cp: AutomationCheckpoint,
        paths: List<String>
    ): com.example.data.AutomationQualityReport {
        val bitmaps = paths.mapNotNull { MediaUtils.loadBitmapFromPath(it) }
        return aiService.evaluateAutomationQuality(
            order = cp.orderPrompt,
            narrationScript = cp.narrationScript,
            sceneCaptions = cp.sceneCaptions,
            sceneBitmaps = bitmaps,
            narrationRms = cp.narrationRms,
            subtitleCount = cp.subtitleCount
        )
    }
}
