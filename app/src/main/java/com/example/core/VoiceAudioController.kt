package com.example.core

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

private const val TAG = "VoiceAudioCtrl"

data class VoicePlaybackState(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val activeLabel: String = "",
    val activeFileName: String = "",
    val statusText: String = ""
)

class VoiceAudioController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val locales = listOf(
                Locale.forLanguageTag("es-419"),
                Locale.forLanguageTag("es-MX"),
                Locale.forLanguageTag("es-ES"),
                Locale("es")
            )
            for (loc in locales) {
                val res = tts?.setLanguage(loc)
                if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsReady = true
                    break
                }
            }
            if (!ttsReady) {
                tts?.language = Locale.getDefault()
                ttsReady = true
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _state.value = _state.value.copy(
                        isPlaying = true,
                        isPaused = false,
                        statusText = "Reproduciendo lectura en voz alta..."
                    )
                }

                override fun onDone(utteranceId: String?) {
                    _state.value = VoicePlaybackState(statusText = "Reproducción finalizada.")
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.value = VoicePlaybackState(statusText = "Error al reproducir voz local.")
                }
            })
        } else {
            Log.w(TAG, "TextToSpeech init failed with status=$status")
        }
    }

    fun speakLocal(
        text: String,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        volume: Float = 0.95f,
        pauseMs: Int = 350,
        label: String = "Lectura rápida"
    ) {
        stopAll()
        if (!ttsReady || tts == null) {
            _state.value = VoicePlaybackState(statusText = "El motor de voz del dispositivo aún se está preparando.")
            return
        }
        val clean = text.replace(Regex("[*#`_]"), "").take(3800)
        tts?.setSpeechRate(rate.coerceIn(0.6f, 1.6f))
        tts?.setPitch(pitch.coerceIn(0.75f, 1.25f))
        val volBundle = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1.0f))
        }
        _state.value = VoicePlaybackState(
            isPlaying = true,
            isPaused = false,
            activeLabel = label,
            statusText = "Leyendo en español..."
        )

        val sentences = clean.split(Regex("(?<=[.!?\\n])\\s+")).filter { it.isNotBlank() }
        if (sentences.size <= 1 || pauseMs <= 50) {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, volBundle, "lirin_tts_${System.currentTimeMillis()}")
        } else {
            sentences.forEachIndexed { idx, sentence ->
                val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                tts?.speak(sentence, mode, volBundle, "lirin_tts_s_${idx}_${System.currentTimeMillis()}")
                if (idx < sentences.lastIndex) {
                    tts?.playSilentUtterance(pauseMs.toLong().coerceIn(50L, 2000L), TextToSpeech.QUEUE_ADD, "lirin_pause_$idx")
                }
            }
        }
    }

    suspend fun synthesizeLocalToWav(
        text: String,
        fileName: String,
        rate: Float,
        pitch: Float
    ): File? = suspendCancellableCoroutine { cont ->
        if (!ttsReady || tts == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val dir = File(appContext.filesDir, "voices").apply { mkdirs() }
        val outFile = File(dir, fileName)
        val uttId = "synth_${System.currentTimeMillis()}"
        tts?.setSpeechRate(rate.coerceIn(0.6f, 1.6f))
        tts?.setPitch(pitch.coerceIn(0.75f, 1.25f))
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == uttId && cont.isActive) {
                    cont.resume(if (outFile.exists() && outFile.length() > 44L) outFile else null)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == uttId && cont.isActive) {
                    cont.resume(null)
                }
            }
        })
        val clean = text.replace(Regex("[*#`_]"), "").take(3800)
        val res = tts?.synthesizeToFile(clean, Bundle(), outFile, uttId)
        if (res != TextToSpeech.SUCCESS && cont.isActive) {
            cont.resume(null)
        }
    }

    fun playAudioFile(
        file: File,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        volume: Float = 0.95f,
        label: String = file.name
    ) {
        stopAll()
        if (!file.exists()) {
            _state.value = VoicePlaybackState(statusText = "El archivo de audio no se encontró localmente.")
            return
        }
        try {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            val v = volume.coerceIn(0.1f, 1.0f)
            mp.setVolume(v, v)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mp.playbackParams = PlaybackParams().apply {
                    speed = rate.coerceIn(0.6f, 1.6f)
                    this.pitch = pitch.coerceIn(0.75f, 1.25f)
                }
            }
            mp.setOnCompletionListener {
                _state.value = VoicePlaybackState(statusText = "Audio completado.")
                releaseMediaPlayer()
            }
            mp.setOnErrorListener { _, _, _ ->
                _state.value = VoicePlaybackState(statusText = "No se pudo reproducir este archivo.")
                releaseMediaPlayer()
                true
            }
            mp.start()
            mediaPlayer = mp
            _state.value = VoicePlaybackState(
                isPlaying = true,
                isPaused = false,
                activeLabel = label,
                activeFileName = file.name,
                statusText = "Reproduciendo audio..."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error playing audio file", e)
            _state.value = VoicePlaybackState(statusText = "Error al reproducir: ${e.localizedMessage ?: "desconocido"}")
            releaseMediaPlayer()
        }
    }

    fun pauseOrResume() {
        val mp = mediaPlayer
        if (mp != null) {
            if (mp.isPlaying) {
                mp.pause()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isPaused = true,
                    statusText = "En pausa"
                )
            } else {
                mp.start()
                _state.value = _state.value.copy(
                    isPlaying = true,
                    isPaused = false,
                    statusText = "Reproduciendo audio..."
                )
            }
        } else if (tts?.isSpeaking == true) {
            stopAll()
        }
    }

    fun updatePlaybackSettingsIfPlaying(rate: Float, pitch: Float, volume: Float) {
        val mp = mediaPlayer ?: return
        val v = volume.coerceIn(0.1f, 1.0f)
        try {
            mp.setVolume(v, v)
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mp.isPlaying) {
            try {
                mp.playbackParams = PlaybackParams().apply {
                    speed = rate.coerceIn(0.6f, 1.6f)
                    this.pitch = pitch.coerceIn(0.75f, 1.25f)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun stopAll() {
        try {
            if (tts?.isSpeaking == true) tts?.stop()
        } catch (_: Exception) {
        }
        releaseMediaPlayer()
        _state.value = VoicePlaybackState()
    }

    private fun releaseMediaPlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun release() {
        stopAll()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
