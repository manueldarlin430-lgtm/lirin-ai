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
import com.google.firebase.ai.type.Tool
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

data class GroundedSource(
    val title: String,
    val domain: String,
    val url: String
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
    val narrationScript: String,
    val visualPrompts: List<String>,
    val charactersDetected: List<String>,
    val videoSummary: String
)

data class GeneratedStoryResult(
    val title: String,
    val synopsis: String,
    val charactersSummary: String,
    val chapters: List<String>,
    val narrationScript: String
)

data class GeneratedAudioData(
    val bytes: ByteArray,
    val mimeType: String,
    val modelUsed: String
)

data class InternetCheckResult(
    val ok: Boolean,
    val summary: String,
    val dateLabel: String,
    val sources: List<GroundedSource>
)

data class ParsedAutomationOrder(
    val understoodSummary: String,
    val genre: VideoGenre,
    val visualMode: String,
    val aspectRatio: String,
    val durationSeconds: Int,
    val prayerMode: Boolean,
    val voiceId: String,
    val matchedActorIds: List<String>
)

data class AutomationQualityReport(
    val overallScore: Int,
    val sceneScores: List<Int>,
    val sceneFeedback: List<String>,
    val summaryNotes: String
)

data class PublishPackageResult(
    val title: String,
    val description: String,
    val hashtags: List<String>
)

class GeminiAiService {

    private fun currentSpanishDateTime(): String {
        val fmt = SimpleDateFormat("EEEE dd 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("es-419"))
        return fmt.format(Date())
    }

    private fun systemInstructionFor(tone: String, shortResponses: Boolean, withWebSearch: Boolean): Content {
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
        val searchInstruction = if (withWebSearch) {
            " Fecha actual del usuario: ${currentSpanishDateTime()}. Tienes acceso a búsqueda web en Google: " +
                "investiga noticias y datos actualizados cuando haga falta, indica fechas concretas y sé transparente si un dato no aparece."
        } else {
            " Fecha actual: ${currentSpanishDateTime()}."
        }
        return content {
            text(
                "Eres LIRIN AI, un asistente personal integral en español (es-419). $toneText$brevity$searchInstruction " +
                    "Nunca inventes cifras ni fuentes; ayuda con precisión y claridad."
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

    private fun formatSourcesFooter(sources: List<GroundedSource>, dateLabel: String): String {
        if (sources.isEmpty()) return ""
        val sb = StringBuilder("\n\n**Fuentes verificadas en internet ($dateLabel):**\n")
        sources.distinctBy { it.url }.take(5).forEach { s ->
            val label = s.title.ifBlank { s.domain.ifBlank { "Fuente web" } }
            sb.append("• $label — ${s.url}\n")
        }
        return sb.toString()
    }

    // --- 1. CEREBRO: INTERNET EN VIVO (GOOGLE SEARCH), CHAT STREAMING Y RAZONAMIENTO ---

    suspend fun streamChatReply(
        historyMessages: List<BrainMessage>,
        userPrompt: String,
        mode: BrainMode,
        tone: String,
        shortResponses: Boolean,
        onPartialText: (String) -> Unit
    ): Pair<String, String> {
        val useWeb = mode == BrainMode.INTERNET
        val sysInstruction = systemInstructionFor(tone, shortResponses, withWebSearch = useWeb)
        val sdkHistory = historyMessages.takeLast(14).map { msg ->
            content(if (msg.role == "model") "model" else "user") {
                text(msg.text)
            }
        }
        val toolsList = if (useWeb) listOf(Tool.googleSearch()) else null

        val fastModel by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                },
                tools = toolsList,
                systemInstruction = sysInstruction
            )
        }

        val generalModel by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                },
                tools = toolsList,
                systemInstruction = sysInstruction
            )
        }

        val deepModel by lazy {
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

        val primaryLabel = if (useWeb) "gemini-4-hydrogen + Google Search" else "gemini-4-hydrogen"
        val fallbackLabel = if (useWeb) "gemini-3.5-flash-lite + Google Search" else "gemini-3.5-flash-lite"
        val dateStamp = currentSpanishDateTime()

        return runWithFallback(
            primary = generalModel,
            fallback = fastModel,
            primaryName = primaryLabel,
            fallbackName = fallbackLabel
        ) { model, _ ->
            val chat = model.startChat(history = sdkHistory)
            val acc = StringBuilder()
            val collectedSources = mutableListOf<GroundedSource>()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    acc.append(delta)
                    onPartialText(acc.toString())
                }
                val chunks = chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks
                chunks?.forEach { gc ->
                    val web = gc.web
                    if (web != null && !web.uri.isNullOrBlank()) {
                        collectedSources.add(
                            GroundedSource(
                                title = web.title.orEmpty(),
                                domain = web.domain.orEmpty(),
                                url = web.uri.orEmpty()
                            )
                        )
                    }
                }
            }
            val finalStr = acc.toString() + if (useWeb) formatSourcesFooter(collectedSources, dateStamp) else ""
            if (useWeb && collectedSources.isNotEmpty()) {
                onPartialText(finalStr)
            }
            finalStr
        }
    }

    suspend fun testLiveInternetConnection(): InternetCheckResult {
        val dateStamp = currentSpanishDateTime()
        val model by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                },
                tools = listOf(Tool.googleSearch()),
                systemInstruction = systemInstructionFor("conciso", shortResponses = true, withWebSearch = true)
            )
        }
        val fallback by lazy {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                },
                tools = listOf(Tool.googleSearch()),
                systemInstruction = systemInstructionFor("conciso", shortResponses = true, withWebSearch = true)
            )
        }

        val (result, _) = runWithFallback(model, fallback) { m, _ ->
            val resp = m.generateContent(
                "Confirma en 2 líneas una noticia real o dato de actualidad de hoy ($dateStamp) en español con su fuente."
            )
            val sources = resp.candidates.firstOrNull()?.groundingMetadata?.groundingChunks
                ?.mapNotNull { it.web }
                ?.filter { !it.uri.isNullOrBlank() }
                ?.map { GroundedSource(it.title.orEmpty(), it.domain.orEmpty(), it.uri.orEmpty()) }
                ?: emptyList()
            Triple(resp.text.orEmpty(), sources, dateStamp)
        }
        return InternetCheckResult(
            ok = result.first.isNotBlank(),
            summary = result.first.ifBlank { "Conexión confirmada con Gemini." },
            dateLabel = result.third,
            sources = result.second.distinctBy { it.url }.take(4)
        )
    }

    // --- 2. VIDEO AUTOMÁTICO + GÉNEROS + DESARROLLADOR DE HISTORIAS ---

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "storyboardSummary" to Schema.string(description = "Guion narrativo completo de escenas en español"),
            "sceneCaptions" to Schema.array(
                items = Schema.string(),
                description = "4 descripciones claras de escenas en español"
            ),
            "narrationScript" to Schema.string(
                description = "Texto exacto y fluido listo para ser leído en voz alta como narración continua sincronizada (40-90 palabras)"
            ),
            "visualPrompts" to Schema.array(
                items = Schema.string(),
                description = "3 prompts visuales en inglés con personajes ADULTOS en primer plano o cuerpo entero ocupando la pantalla, nunca muñequitos ni chibi"
            ),
            "charactersDetected" to Schema.array(
                items = Schema.string(),
                description = "Nombres de los personajes que aparecen en el guion"
            ),
            "videoSummary" to Schema.string(description = "Sinopsis breve del video en español")
        )
    )

    suspend fun generateVideoStoryboard(
        prompt: String,
        genre: VideoGenre,
        visualMode: String,
        aspectRatio: String,
        durationSeconds: Int,
        actorDescriptions: List<String>,
        prayerMode: Boolean,
        useInternetResearch: Boolean
    ): GeneratedStoryboard {
        val toolsList = if (useInternetResearch || genre == VideoGenre.DOCUMENTALES) {
            listOf(Tool.googleSearch())
        } else null

        fun buildModel(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            },
            tools = toolsList
        )
        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val visualDirective = if (visualMode == "anime_adulto") {
            "Estilo visual obligatorio: ANIME ADULTO REALISTA Y DETALLADO, proporciones adultas maduras, " +
                "personajes grandes ocupando al menos 70% del encuadre, NUNCA estilo chibi, NUNCA muñequitos pequeños."
        } else {
            "Estilo visual obligatorio: PERSONAJES HUMANOS REALISTAS DE CINE en primer plano o plano medio grande, " +
                "actores adultos con iluminación cinematográfica real, NUNCA dibujos infantiles ni muñequitos."
        }

        val actorSection = if (actorDescriptions.isNotEmpty()) {
            "\nActores propios que DEBEN protagonizar las escenas y respetar exactamente su apariencia:\n" +
                actorDescriptions.joinToString("\n")
        } else ""

        val prayerDirective = if (prayerMode || genre == VideoGenre.ORACION) {
            "\nMODO ORACIÓN ACTIVO: escribe una oración continua, serena y profunda en primera/segunda persona con ritmo pausado, una sola voz narradora unificada y escena pacífica."
        } else ""

        val kidsSafetyDirective = if (genre == VideoGenre.NINOS) {
            "\nGÉNERO NIÑOS: contenido educativo y sano, usando personajes adultos o mentores amigables bien dibujados/realistas (sin deformaciones ni caricaturas diminutas)."
        } else ""

        val dateNow = currentSpanishDateTime()
        val fullPrompt = """
            Fecha actual: $dateNow.
            Crea el guion maestro y narración para un video género "${genre.title}" de $durationSeconds segundos, formato $aspectRatio.
            Idea o frase del usuario: "$prompt".
            $visualDirective$actorSection$prayerDirective$kidsSafetyDirective

            Reglas para JSON:
            - storyboardSummary: guion detallado por escenas en español (es-419).
            - sceneCaptions: exactamente 4 descripciones de escena en español.
            - narrationScript: narración continua natural en español (aprox 35 a 75 palabras) sin etiquetas tipo "Narrador:" ni asteriscos, lista para leer en voz alta.
            - visualPrompts: 3 prompts visuales detallados en inglés especificando cámara cercana, personajes adultos grandes en pantalla, estilo $visualMode, nunca chibi ni muñequitos.
            - charactersDetected: lista con los nombres de personajes participantes.
            - videoSummary: resumen breve en español.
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
        }.ifEmpty {
            listOf("Medium close-up cinematic shot of mature adult protagonists, expressive lighting, $prompt")
        }

        val charsArr = json.optJSONArray("charactersDetected")
        val charsDetected = buildList {
            if (charsArr != null) {
                for (i in 0 until charsArr.length()) {
                    val c = charsArr.optString(i).trim()
                    if (c.isNotEmpty()) add(c.take(50))
                }
            }
        }

        val rawNarration = json.optString("narrationScript").trim()
            .ifBlank { captions.joinToString(". ") }
            .ifBlank { prompt }

        return GeneratedStoryboard(
            storyboardSummary = json.optString("storyboardSummary").take(6000),
            sceneCaptions = captions,
            narrationScript = rawNarration.take(3000),
            visualPrompts = visualPrompts,
            charactersDetected = charsDetected,
            videoSummary = json.optString("videoSummary").take(4000)
        )
    }

    private val storySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Título atractivo de la historia en español"),
            "synopsis" to Schema.string(description = "Sinopsis completa de la trama"),
            "charactersSummary" to Schema.string(description = "Fichas de personajes adultos principales y roles"),
            "chapters" to Schema.array(
                items = Schema.string(),
                description = "4 capítulos o actos desarrollados paso a paso"
            ),
            "narrationScript" to Schema.string(description = "Guion narrado completo listo para convertir a Video Automático")
        )
    )

    suspend fun developStoryProject(
        premise: String,
        genre: VideoGenre,
        actorDescriptions: List<String>
    ): GeneratedStoryResult {
        fun buildModel(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storySchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            }
        )
        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val actorsInfo = if (actorDescriptions.isNotEmpty()) {
            "\nActores propios a incluir obligatoriamente:\n" + actorDescriptions.joinToString("\n")
        } else ""

        val prompt = """
            Eres el Desarrollador de Historias profesional de LIRIN AI.
            Desarrolla una historia completa en español (es-419) para el género "${genre.title}".
            Premisa del usuario: "$premise".$actorsInfo
            Personajes siempre adultos o bien proporcionados (nunca infantiles caricaturescos salvo relato familiar digno).
            Devuelve título, sinopsis, fichas de personajes, 4 capítulos claros y un guion narrado listo para pasarse a Video Automático.
        """.trimIndent()

        val (jsonStr, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val json = JSONObject(jsonStr)
        val chArr = json.optJSONArray("chapters")
        val chapters = buildList {
            if (chArr != null) {
                for (i in 0 until chArr.length()) {
                    val s = chArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s.take(1500))
                }
            }
        }
        return GeneratedStoryResult(
            title = json.optString("title").ifBlank { premise.take(60) }.take(120),
            synopsis = json.optString("synopsis").take(4000),
            charactersSummary = json.optString("charactersSummary").take(3000),
            chapters = chapters,
            narrationScript = json.optString("narrationScript").take(5000)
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

    // --- 3. ESTUDIOS: GENERACIÓN ESTRUCTURADA ---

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

    // --- 4. VOCES: GEMINI TTS + LIVE API ---

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateGeminiSpeech(
        textToSpeak: String,
        geminiVoiceName: String,
        styleHint: String = "natural, cálida y clara en español latinoamericano"
    ): GeneratedAudioData {
        val ttsModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(geminiVoiceName))
            }
        )
        return withTimeout(45_000L) {
            val response = ttsModel.generateContent(
                "Lee en voz alta con entonación $styleHint (es-419), sin agregar comentarios ni títulos, exactamente este texto: $textToSpeak"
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
                        "Escucha completo al usuario sin interrumpir antes de responder. " +
                        "Habla siempre en español latinoamericano natural (es-419) con tono $tone."
                )
            }
        )
    }

    // --- 5. AUTOMATIZACIÓN COMPLETA: ANÁLISIS, QA /100 Y PAQUETE FINAL ---

    private val automationOrderSchema = Schema.obj(
        properties = mapOf(
            "understoodSummary" to Schema.string(description = "Resumen claro en español de la orden completa del usuario"),
            "genreKey" to Schema.string(description = "Una clave exacta de género: video_automatico, anime, manhwa_narrado, series, cine, comedia, musica, cocina, ninos, documentales, historias_biblicas, oracion"),
            "visualMode" to Schema.string(description = "humano_realista o anime_adulto"),
            "aspectRatio" to Schema.string(description = "16:9 o 9:16"),
            "durationSeconds" to Schema.integer(description = "Duración sugerida entre 8 y 15 segundos"),
            "prayerMode" to Schema.boolean(description = "true si es una oración o meditación espiritual"),
            "voiceId" to Schema.string(description = "ID de la voz más adecuada del catálogo"),
            "matchedActorIds" to Schema.array(items = Schema.string())
        )
    )

    suspend fun parseAutomationOrder(
        order: String,
        availableActors: List<CustomActor>
    ): ParsedAutomationOrder {
        fun buildModel(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = automationOrderSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            }
        )
        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val voicesDesc = com.example.core.VoiceCatalog.cast30.joinToString("\n") {
            "${it.id} -> ${it.displayName} (${it.category}): ${it.description}"
        }
        val actorsDesc = if (availableActors.isEmpty()) "Ninguno creado aún." else availableActors.joinToString("\n") {
            "${it.id} -> ${it.name} (${it.visualStyle}): ${it.appearancePrompt}"
        }

        val prompt = """
            Analiza esta única orden completa del usuario Daniel en español: "$order".
            Elige el género exacto, estilo visual (humano_realista o anime_adulto, nunca muñequitos), formato (16:9 o 9:16), duración (8..15), si es modo oración (una sola voz serena), la mejor voz de la lista y qué actores propios encajan si aplica.

            Voces disponibles:
            $voicesDesc

            Actores propios del usuario:
            $actorsDesc
        """.trimIndent()

        val (jsonStr, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(jsonStr)
        val genre = VideoGenre.fromKey(json.optString("genreKey"))
        val prayerMode = json.optBoolean("prayerMode", genre == VideoGenre.ORACION)
        val rawVisual = json.optString("visualMode", genre.defaultVisualMode)
        val visualMode = if (rawVisual == "anime_adulto") "anime_adulto" else "humano_realista"
        val rawAspect = json.optString("aspectRatio", genre.defaultAspectRatio)
        val aspectRatio = if (rawAspect == "9:16") "9:16" else "16:9"
        val duration = json.optInt("durationSeconds", 10).coerceIn(8, 15)
        val voiceId = if (prayerMode || genre == VideoGenre.ORACION) {
            com.example.core.VoiceCatalog.PRAYER_VOICE_ID
        } else {
            com.example.core.VoiceCatalog.byId(json.optString("voiceId", genre.defaultVoiceId)).id
        }
        val matchedArr = json.optJSONArray("matchedActorIds")
        val validActorIds = availableActors.map { it.id }.toSet()
        val matched = buildList {
            if (matchedArr != null) {
                for (i in 0 until matchedArr.length()) {
                    val id = matchedArr.optString(i).trim()
                    if (id in validActorIds) add(id)
                }
            }
        }
        return ParsedAutomationOrder(
            understoodSummary = json.optString("understoodSummary")
                .ifBlank { "Video género ${genre.title} basado en: $order" }
                .take(400),
            genre = genre,
            visualMode = visualMode,
            aspectRatio = aspectRatio,
            durationSeconds = duration,
            prayerMode = prayerMode,
            voiceId = voiceId,
            matchedActorIds = matched
        )
    }

    private val qualitySchema = Schema.obj(
        properties = mapOf(
            "overallScore" to Schema.integer(description = "Puntaje global 0..100"),
            "sceneScores" to Schema.array(items = Schema.integer(), description = "Puntaje 0..100 para cada escena en orden"),
            "sceneFeedback" to Schema.array(items = Schema.string(), description = "Observación breve por escena"),
            "summaryNotes" to Schema.string(description = "Diagnóstico general de calidad en español")
        )
    )

    suspend fun evaluateAutomationQuality(
        order: String,
        narrationScript: String,
        sceneCaptions: List<String>,
        sceneBitmaps: List<Bitmap>,
        narrationRms: Double,
        subtitleCount: Int
    ): AutomationQualityReport {
        val localVisualScores = sceneBitmaps.map { com.example.core.MediaUtils.measureBitmapVisualScore(it) }
        val audioBonusOk = narrationRms > 120.0 && subtitleCount > 0 && narrationScript.isNotBlank()

        return try {
            val primary by lazy {
                Firebase.ai.generativeModel(
                    modelName = "gemini-4-hydrogen",
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = qualitySchema
                        maxOutputTokens = 2048
                        thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                    }
                )
            }
            val fallback by lazy {
                Firebase.ai.generativeModel(
                    modelName = "gemini-3.5-flash-lite",
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = qualitySchema
                        maxOutputTokens = 2048
                        thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                    }
                )
            }

            val evalPrompt = """
                Evalúa rigurosamente la calidad /100 de este proyecto audiovisual automático (aprobado si >= 90):
                - Orden original: "$order"
                - Guion narrado: "$narrationScript"
                - Escenas (${sceneCaptions.size}): ${sceneCaptions.mapIndexed { i, c -> "${i + 1}) $c" }.joinToString(" | ")}
                - Audio narración verificado: ${if (narrationRms > 120.0) "Audible y nítido (RMS ${narrationRms.toInt()})" else "Bajo o vacío"}
                - Subtítulos sincronizados: $subtitleCount segmentos

                Revisa las imágenes adjuntas en orden (una por escena). Penaliza (< 90) cualquier escena borrosa, vacía, con texto roto, incongruente o estilo muñequito infantil.
                Devuelve overallScore (0..100), sceneScores (misma cantidad que las escenas), sceneFeedback y summaryNotes en español.
            """.trimIndent()

            val input = content {
                text(evalPrompt)
                sceneBitmaps.forEach { image(it) }
            }

            val (jsonStr, _) = runWithFallback(primary, fallback) { model, _ ->
                val sb = StringBuilder()
                model.generateContentStream(input).collect { sb.append(it.text.orEmpty()) }
                sb.toString()
            }
            val json = JSONObject(jsonStr)
            val scoresArr = json.optJSONArray("sceneScores")
            val fbArr = json.optJSONArray("sceneFeedback")

            val combinedSceneScores = sceneBitmaps.indices.map { i ->
                val aiScore = scoresArr?.optInt(i, 92)?.coerceIn(40, 100) ?: 92
                val localScore = localVisualScores.getOrElse(i) { 90 }
                if (localScore < 80) minOf(aiScore, localScore) else aiScore
            }
            val feedbacks = sceneBitmaps.indices.map { i ->
                fbArr?.optString(i)?.takeIf { it.isNotBlank() } ?: "Escena ${i + 1} verificada."
            }
            val rawOverall = json.optInt("overallScore", combinedSceneScores.average().toInt()).coerceIn(40, 100)
            val audioPenalty = if (audioBonusOk) 0 else 25
            val finalOverall = minOf(rawOverall, combinedSceneScores.average().toInt() + 2).minus(audioPenalty).coerceIn(30, 100)

            AutomationQualityReport(
                overallScore = finalOverall,
                sceneScores = combinedSceneScores,
                sceneFeedback = feedbacks,
                summaryNotes = json.optString("summaryNotes")
                    .ifBlank { "Control de calidad /100 completado." }
                    .take(600)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val avg = if (localVisualScores.isEmpty()) 50 else localVisualScores.average().toInt()
            val overall = (if (audioBonusOk) avg else avg - 25).coerceIn(30, 100)
            AutomationQualityReport(
                overallScore = overall,
                sceneScores = localVisualScores,
                sceneFeedback = localVisualScores.mapIndexed { idx, s ->
                    if (s >= 90) "Escena ${idx + 1} nítida y legible." else "Escena ${idx + 1} con bajo contraste."
                },
                summaryNotes = "Control técnico local completado (audio ${if (audioBonusOk) "ok" else "bajo"})."
            )
        }
    }

    private val publishPackageSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Título atractivo en español para publicar"),
            "description" to Schema.string(description = "Descripción completa atractiva en español lista para publicar"),
            "hashtags" to Schema.array(items = Schema.string(), description = "Entre 5 y 7 hashtags empezando con #")
        )
    )

    suspend fun generatePublishPackage(
        titleSeed: String,
        genre: VideoGenre,
        narrationScript: String,
        charactersUsed: List<String>,
        voiceName: String,
        qualityScore: Int
    ): PublishPackageResult {
        fun buildModel(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = publishPackageSchema
                maxOutputTokens = 1536
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            }
        )
        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val prompt = """
            Prepara el paquete final listo para publicar en español (es-419):
            - Idea original: "$titleSeed"
            - Género: ${genre.title}
            - Reparto: ${charactersUsed.joinToString(", ").ifBlank { "Elenco LIRIN" }}
            - Voz narradora: $voiceName
            - Calidad QA: $qualityScore/100
            - Narración: "$narrationScript"

            Devuelve title, description y hashtags (#LIRINAI + etiquetas relevantes).
        """.trimIndent()

        val (jsonStr, _) = runWithFallback(primary, fallback) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(jsonStr)
        val hArr = json.optJSONArray("hashtags")
        val hashtags = buildList {
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    val tag = hArr.optString(i).trim()
                    if (tag.isNotEmpty()) add(if (tag.startsWith("#")) tag else "#$tag")
                }
            }
        }.ifEmpty { listOf("#LIRINAI", "#${genre.title.replace(" ", "")}", "#VideoNarrado") }

        return PublishPackageResult(
            title = json.optString("title").ifBlank { titleSeed.take(70) }.take(120),
            description = json.optString("description")
                .ifBlank { "$narrationScript\n\nVoz: $voiceName · Calidad: $qualityScore/100." }
                .take(1500),
            hashtags = hashtags.take(8)
        )
    }
}
