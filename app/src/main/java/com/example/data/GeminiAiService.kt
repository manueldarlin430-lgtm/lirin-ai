package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val DEEP_REASONING_TIMEOUT_MS = 50_000L
private const val MEDIA_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedStudyPack(
    val summary: String,
    val stepByStepGuide: String,
    val flashcards: List<StudyFlashcard>,
    val quizQuestions: List<StudyQuizQuestion>,
    val studyPlanTasks: List<StudyTaskItem>
)

data class GeneratedStoryboard(
    val storyboardSummary: String,
    val sceneCaptions: List<String>,
    val visualPrompts: List<String>,
    val videoSummary: String
)

data class GeneratedAudioData(
    val bytes: ByteArray,
    val mimeType: String,
    val modelUsed: String
)

class GeminiAiService {

    private fun systemInstructionFor(tone: String, shortResponses: Boolean): Content {
        val toneText = when (tone) {
            "profesional" -> "Usa un tono profesional, claro y estructurado."
            "academico" -> "Usa un tono didáctico, riguroso y bien fundamentado."
            "conciso" -> "Sé directo, concreto y fácil de escanear."
            else -> "Usa un tono cercano, respetuoso, claro y en español latinoamericano (es-419)."
        }
        val brevity = if (shortResponses) {
            " MODO AHORRO ACTIVO: responde de forma breve y directa (máximo 2 o 3 párrafos cortos o viñetas compactas)."
        } else {
            ""
        }
        return content {
            text(
                "Eres LIRIN AI, un asistente personal integral en español (es-419). $toneText$brevity " +
                    "Nunca inventes cifras ni prometas servicios ilimitados; ayuda con precisión y claridad."
            )
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryName: String = "gemini-4-hydrogen",
        fallbackName: String = "gemini-3.5-flash-lite",
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel, String) -> T
    ): Pair<T, String> {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary, primaryName) to primaryName }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback, fallbackName) to fallbackName }
    }

    // --- 1. CEREBRO: CHAT EN STREAMING + RAZONAMIENTO PROFUNDO ---

    suspend fun streamChatReply(
        historyMessages: List<BrainMessage>,
        userPrompt: String,
        mode: BrainMode,
        tone: String,
        shortResponses: Boolean,
        onPartialText: (String) -> Unit
    ): Pair<String, String> {
        val sysInstruction = systemInstructionFor(tone, shortResponses)
        val sdkHistory = historyMessages.takeLast(14).map { msg ->
            content(if (msg.role == "model") "model" else "user") {
                text(msg.text)
            }
        }

        val fastModel by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                },
                systemInstruction = sysInstruction
            )
        }

        val generalModel by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                },
                systemInstruction = sysInstruction
            )
        }

        val deepModel by lazy {
            // Requerimiento explícito: gemini-4-carbon con ThinkingLevel.HIGH y sin maxOutputTokens
            Firebase.ai.generativeModel(
                modelName = "gemini-4-carbon",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.HIGH }
                },
                systemInstruction = sysInstruction
            )
        }

        if (mode == BrainMode.RAPIDO) {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = fastModel.startChat(history = sdkHistory)
                val acc = StringBuilder()
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onPartialText(acc.toString())
                    }
                }
                acc.toString() to "gemini-3.5-flash-lite"
            }
        }

        if (mode == BrainMode.PROFUNDO) {
            return runWithFallback(
                primary = deepModel,
                fallback = generalModel,
                primaryName = "gemini-4-carbon (Pensamiento Alto)",
                fallbackName = "gemini-4-hydrogen",
                primaryTimeoutMs = DEEP_REASONING_TIMEOUT_MS,
                fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
            ) { model, _ ->
                val chat = model.startChat(history = sdkHistory)
                val acc = StringBuilder()
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onPartialText(acc.toString())
                    }
                }
                acc.toString()
            }
        }

        return runWithFallback(
            primary = generalModel,
            fallback = fastModel,
            primaryName = "gemini-4-hydrogen",
            fallbackName = "gemini-3.5-flash-lite"
        ) { model, _ ->
            val chat = model.startChat(history = sdkHistory)
            val acc = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    acc.append(delta)
                    onPartialText(acc.toString())
                }
            }
            acc.toString()
        }
    }

    // --- 2. ESTUDIOS: GENERACIÓN ESTRUCTURADA ---

    private val studySchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Resumen claro del tema en español"),
            "stepByStepGuide" to Schema.string(description = "Explicación paso a paso adaptada al nivel"),
            "flashcards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "front" to Schema.string(description = "Pregunta o concepto clave"),
                        "back" to Schema.string(description = "Respuesta o definición clara")
                    )
                ),
                description = "Entre 4 y 6 tarjetas de memoria"
            ),
            "quizQuestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Pregunta de opción múltiple"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "4 opciones de respuesta"
                        ),
                        "correctIndex" to Schema.integer(description = "Índice de 0 a 3 de la opción correcta"),
                        "explanation" to Schema.string(description = "Explicación de por qué es la correcta")
                    )
                ),
                description = "Entre 3 y 5 preguntas de autoevaluación"
            ),
            "studyPlanTasks" to Schema.array(
                items = Schema.string(),
                description = "4 tareas prácticas de estudio"
            )
        )
    )

    suspend fun generateStudyPack(
        topic: String,
        level: String,
        shortMode: Boolean
    ): GeneratedStudyPack {
        val levelLabel = when (level) {
            "basico" -> "básico (principiante, ejemplos cotidianos)"
            "avanzado" -> "avanzado (profundidad técnica y rigor)"
            else -> "intermedio (equilibrado)"
        }
        val brevityHint = if (shortMode) "Sé conciso para ahorrar datos." else "Sé claro y didáctico."

        fun buildModel(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = studySchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            }
        )

        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val prompt = """
            Crea un paquete completo de estudio en español (es-419) sobre "$topic" para nivel $levelLabel.
            $brevityHint
            Incluye:
            - summary: resumen claro y estructurado
            - stepByStepGuide: explicación paso a paso numerada
            - flashcards: 4 tarjetas de memoria (front/back)
            - quizQuestions: 4 preguntas con 4 opciones cada una, correctIndex (0..3) y explanation
            - studyPlanTasks: 4 tareas concretas para estudiar el tema
        """.trimIndent()

        val (jsonString, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val json = JSONObject(jsonString)
        val flashcardsArr = json.optJSONArray("flashcards")
        val flashcards = buildList {
            if (flashcardsArr != null) {
                for (i in 0 until flashcardsArr.length()) {
                    val obj = flashcardsArr.optJSONObject(i) ?: continue
                    add(
                        StudyFlashcard(
                            front = obj.optString("front").take(400),
                            back = obj.optString("back").take(600)
                        )
                    )
                }
            }
        }

        val quizArr = json.optJSONArray("quizQuestions")
        val quizzes = buildList {
            if (quizArr != null) {
                for (i in 0 until quizArr.length()) {
                    val obj = quizArr.optJSONObject(i) ?: continue
                    val optsArr = obj.optJSONArray("options")
                    val options = buildList {
                        if (optsArr != null) {
                            for (j in 0 until optsArr.length()) {
                                add(optsArr.optString(j))
                            }
                        }
                    }
                    if (options.isNotEmpty()) {
                        add(
                            StudyQuizQuestion(
                                question = obj.optString("question").take(500),
                                options = options.take(6),
                                correctIndex = obj.optLong("correctIndex", 0L)
                                    .coerceIn(0L, (options.size - 1).coerceAtLeast(0).toLong()),
                                explanation = obj.optString("explanation").take(600),
                                selectedIndex = -1L
                            )
                        )
                    }
                }
            }
        }

        val tasksArr = json.optJSONArray("studyPlanTasks")
        val tasks = buildList {
            if (tasksArr != null) {
                for (i in 0 until tasksArr.length()) {
                    val title = tasksArr.optString(i).trim()
                    if (title.isNotEmpty()) {
                        add(StudyTaskItem(title = title.take(200), completed = false))
                    }
                }
            }
        }

        return GeneratedStudyPack(
            summary = json.optString("summary").take(8000),
            stepByStepGuide = json.optString("stepByStepGuide").take(8000),
            flashcards = flashcards,
            quizQuestions = quizzes,
            studyPlanTasks = tasks
        )
    }

    suspend fun askStudyTutor(topic: String, level: String, question: String): String {
        val primary by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                }
            )
        }
        val fallback by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                }
            )
        }
        val prompt = "Como tutor paciente de '$topic' (nivel $level), responde paso a paso en español a esta duda: $question"
        val (text, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        return text
    }

    // --- 3. VIDEO: GUION + FOTOGRAMAS NANO BANANA + ANÁLISIS MULTIMODAL ---

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "storyboardSummary" to Schema.string(description = "Guion narrativo del video en español"),
            "sceneCaptions" to Schema.array(
                items = Schema.string(),
                description = "3 o 4 descripciones cortas de escenas en español"
            ),
            "visualPrompts" to Schema.array(
                items = Schema.string(),
                description = "2 prompts visuales detallados en inglés para generar fotogramas clave"
            ),
            "videoSummary" to Schema.string(description = "Sinopsis breve del video")
        )
    )

    suspend fun generateVideoStoryboard(
        prompt: String,
        style: String,
        aspectRatio: String,
        durationSeconds: Int
    ): GeneratedStoryboard {
        fun buildModel(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            }
        )
        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val fullPrompt = """
            Diseña un guion para un video de $durationSeconds segundos en formato $aspectRatio, estilo $style.
            Idea del usuario: "$prompt".
            Devuelve storyboardSummary en español, 3 sceneCaptions en español, 2 visualPrompts detallados y videoSummary breve.
        """.trimIndent()

        val (jsonString, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val json = JSONObject(jsonString)
        val captionsArr = json.optJSONArray("sceneCaptions")
        val captions = buildList {
            if (captionsArr != null) {
                for (i in 0 until captionsArr.length()) {
                    val s = captionsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s.take(280))
                }
            }
        }
        val promptsArr = json.optJSONArray("visualPrompts")
        val visualPrompts = buildList {
            if (promptsArr != null) {
                for (i in 0 until promptsArr.length()) {
                    val s = promptsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.ifEmpty { listOf(prompt) }

        return GeneratedStoryboard(
            storyboardSummary = json.optString("storyboardSummary").take(6000),
            sceneCaptions = captions,
            visualPrompts = visualPrompts,
            videoSummary = json.optString("videoSummary").take(4000)
        )
    }

    suspend fun generateKeyframeBitmap(
        visualPrompt: String,
        aspectRatio: String
    ): Bitmap? {
        val ratio = if (aspectRatio == "9:16") AspectRatio.PORTRAIT_9x16 else AspectRatio.LANDSCAPE_16x9
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
        return withTimeout(MEDIA_GEN_TIMEOUT_MS) {
            val response = model.generateContent(visualPrompt)
            response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
    }

    suspend fun describeVideoFromKeyframes(
        frames: List<Bitmap>,
        durationMs: Long,
        shortMode: Boolean
    ): String {
        val primary by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                }
            )
        }
        val fallback by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                }
            )
        }
        val secs = (durationMs / 1000L).coerceAtLeast(1L)
        val instruction = if (shortMode) {
            "Describe y resume este video (~${secs}s) de forma breve en 3 viñetas claras en español a partir de estos fotogramas clave."
        } else {
            "Describe detalladamente y resume en español (es-419) lo que ocurre en este video (~${secs}s) usando estos fotogramas secuenciales: escenario, acciones principales y resumen final."
        }

        val inputContent = content {
            text(instruction)
            frames.forEach { bmp -> image(bmp) }
        }

        val (result, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        return result
    }

    // --- 4. VOCES: GEMINI TTS + LIVE API ---

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateGeminiSpeech(
        textToSpeak: String,
        voiceName: String
    ): GeneratedAudioData {
        val ttsModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(voiceName))
            }
        )
        return withTimeout(45_000L) {
            val response = ttsModel.generateContent(
                "Lee en voz alta con pronunciación natural en español (es-419) exactamente el siguiente texto: $textToSpeak"
            )
            val audioPart = response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.startsWith("audio") }
                ?: throw IllegalStateException("El modelo TTS no devolvió datos de audio.")
            GeneratedAudioData(
                bytes = audioPart.inlineData,
                mimeType = audioPart.mimeType,
                modelUsed = "gemini-3.1-flash-tts-preview"
            )
        }
    }

    @OptIn(PublicPreviewAPI::class)
    fun buildLiveModel(voiceName: String, tone: String): LiveGenerativeModel {
        return Firebase.ai.liveModel(
            modelName = "gemini-4-live",
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(voiceName))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            systemInstruction = content {
                text(
                    "Eres LIRIN AI en modo de conversación por voz en vivo. " +
                        "Habla siempre en español latinoamericano natural (es-419) con tono $tone. " +
                        "Responde con frases claras y conversacionales."
                )
            }
        )
    }
}
