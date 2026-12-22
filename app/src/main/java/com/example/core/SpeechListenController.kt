package com.example.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FullListenState(
    val isListening: Boolean = false,
    val accumulatedText: String = "",
    val livePartialText: String = "",
    val rmsDb: Float = 0f,
    val statusText: String = "Toca el micrófono y habla tranquilo. LIRIN escuchará completo antes de ejecutar.",
    val errorMessage: String? = null,
    val isSpeechAvailable: Boolean = true
) {
    val fullPreviewText: String
        get() = listOf(accumulatedText.trim(), livePartialText.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

/**
 * Escucha continua sin interrumpir ni ejecutar automáticamente:
 * acumula lo que entiende en pantalla y espera confirmación explícita del usuario.
 */
class SpeechListenController(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        FullListenState(isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<FullListenState> = _state.asStateFlow()

    fun setEditedText(text: String) {
        _state.value = _state.value.copy(
            accumulatedText = text,
            livePartialText = "",
            errorMessage = null
        )
    }

    fun clear() {
        stopListening()
        _state.value = FullListenState(
            isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)
        )
    }

    fun startPatientListening() {
        val available = SpeechRecognizer.isRecognitionAvailable(appContext)
        if (!available) {
            _state.value = _state.value.copy(
                isSpeechAvailable = false,
                isListening = false,
                errorMessage = "Este dispositivo o emulador no tiene el servicio de reconocimiento de voz de Google activo. Puedes usar el botón de dictado clásico o escribir directamente."
            )
            return
        }

        stopListeningInternalOnly()
        val rec = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = rec
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(
                    isListening = true,
                    errorMessage = null,
                    statusText = "Escuchando sin interrumpir... habla todo lo que necesites."
                )
            }

            override fun onBeginningOfSpeech() {
                _state.value = _state.value.copy(
                    statusText = "Te estoy escuchando con atención..."
                )
            }

            override fun onRmsChanged(rmsdB: Float) {
                _state.value = _state.value.copy(rmsDb = rmsdB)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(
                    statusText = "Procesando lo que dijiste..."
                )
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "No alcancé a distinguir palabras claras. Puedes volver a dictar o editar el texto."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Pausa larga detectada. Revisa lo que entendí o toca 'Seguir hablando'."
                    SpeechRecognizer.ERROR_AUDIO -> "No se pudo capturar audio del micrófono."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "El dictado por red tuvo un corte. Intenta de nuevo o escribe tu idea."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Falta el permiso de micrófono."
                    else -> "El dictado se detuvo (código $error). Revisa lo que entendí abajo."
                }
                _state.value = _state.value.copy(
                    isListening = false,
                    livePartialText = "",
                    statusText = "Escucha pausada. No se ejecutó nada todavía.",
                    errorMessage = msg
                )
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                val prev = _state.value.accumulatedText.trim()
                val combined = listOf(prev, spoken).filter { it.isNotEmpty() }.joinToString(" ")
                _state.value = _state.value.copy(
                    isListening = false,
                    accumulatedText = combined,
                    livePartialText = "",
                    statusText = "Listo: revisa lo que entendí y confirma cuando quieras ejecutar.",
                    errorMessage = null
                )
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    _state.value = _state.value.copy(livePartialText = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-419")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Esperar pausas largas sin interrumpir al usuario
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L)
        }
        try {
            rec.startListening(intent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isListening = false,
                errorMessage = "No se pudo iniciar el micrófono: ${e.localizedMessage ?: "error desconocido"}"
            )
        }
    }

    fun stopListening() {
        val currentPartial = _state.value.livePartialText.trim()
        val prev = _state.value.accumulatedText.trim()
        val merged = listOf(prev, currentPartial).filter { it.isNotEmpty() }.joinToString(" ")
        stopListeningInternalOnly()
        _state.value = _state.value.copy(
            isListening = false,
            accumulatedText = merged,
            livePartialText = "",
            statusText = "Escucha finalizada. Verifica el texto antes de ejecutar."
        )
    }

    private fun stopListeningInternalOnly() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    fun release() {
        stopListeningInternalOnly()
    }
}
