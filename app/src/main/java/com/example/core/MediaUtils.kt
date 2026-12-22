package com.example.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "MediaUtils"

data class CompressedFramesResult(
    val frames: List<Bitmap>,
    val durationMs: Long,
    val originalEstimateBytes: Long,
    val compressedBytes: Long
)

data class SubtitleSegment(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class AudioLockVerificationResult(
    val passed: Boolean,
    val reason: String,
    val durationMs: Long,
    val hasAudioTrackInMp4: Boolean,
    val narrationRms: Double
)

data class EncodedMp4Result(
    val mp4File: File,
    val verification: AudioLockVerificationResult
)

private data class EncodedSample(
    val data: ByteArray,
    val presentationTimeUs: Long,
    val flags: Int
)

object MediaUtils {

    fun compressBitmapForDataSaver(
        source: Bitmap,
        dataSaverActive: Boolean
    ): Pair<Bitmap, Long> {
        val maxDim = if (dataSaverActive) 640 else 1080
        val quality = if (dataSaverActive) 68 else 88
        val scale = min(1f, maxDim.toFloat() / max(source.width, source.height).toFloat())
        val targetW = max(16, (source.width * scale).toInt())
        val targetH = max(16, (source.height * scale).toInt())
        val scaled = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return scaled to baos.size().toLong()
    }

    suspend fun loadCompressedBitmapsFromUris(
        context: Context,
        uris: List<Uri>,
        dataSaverActive: Boolean
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        uris.take(6).mapNotNull { uri ->
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val raw = android.graphics.BitmapFactory.decodeStream(stream) ?: return@use null
                    val (compressed, _) = compressBitmapForDataSaver(raw, dataSaverActive)
                    if (compressed !== raw) raw.recycle()
                    compressed
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to decode picked image", e)
                null
            }
        }
    }

    suspend fun extractVideoKeyframes(
        context: Context,
        videoUri: Uri,
        dataSaverActive: Boolean
    ): CompressedFramesResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 4000L
            val fileSize = context.contentResolver.openAssetFileDescriptor(videoUri, "r")?.use {
                it.length.coerceAtLeast(0L)
            } ?: 0L

            val frameCount = if (dataSaverActive) 3 else 5
            val step = (durationMs.coerceAtLeast(1000L)) / (frameCount + 1)
            val frames = mutableListOf<Bitmap>()
            var totalCompressedBytes = 0L

            for (i in 1..frameCount) {
                val timeUs = step * i * 1000L
                val rawFrame = retriever.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (rawFrame != null) {
                    val (compressed, bytes) = compressBitmapForDataSaver(rawFrame, dataSaverActive)
                    frames.add(compressed)
                    totalCompressedBytes += bytes
                    if (compressed !== rawFrame) rawFrame.recycle()
                }
            }
            CompressedFramesResult(
                frames = frames,
                durationMs = durationMs,
                originalEstimateBytes = fileSize,
                compressedBytes = totalCompressedBytes
            )
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Genera tarjetas visuales de guion escénico con tipografía grande legible
     * cuando el usuario elige modo gratuito sin render de imagen en la nube.
     */
    fun buildStoryboardSceneCards(
        sceneCaptions: List<String>,
        genreLabel: String,
        aspectRatio: String
    ): List<Bitmap> {
        val (w, h) = if (aspectRatio == "9:16") 544 to 960 else 960 to 544
        val items = sceneCaptions.ifEmpty { listOf("Escena narrada por LIRIN AI") }
        val palettes = listOf(
            intArrayOf(0xFF0B1533.toInt(), 0xFF1D3557.toInt()),
            intArrayOf(0xFF132238.toInt(), 0xFF2B4C7E.toInt()),
            intArrayOf(0xFF1A1B3A.toInt(), 0xFF3E2F5B.toInt()),
            intArrayOf(0xFF0F2C38.toInt(), 0xFF1F5A6E.toInt())
        )
        return items.mapIndexed { idx, caption ->
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val colors = palettes[idx % palettes.size]
            val bgPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    colors[0], colors[1], Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7DD3FC.toInt()
                textSize = (w * 0.032f).coerceIn(20f, 34f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(
                "$genreLabel · ESCENA ${idx + 1}",
                w * 0.08f,
                h * 0.14f,
                badgePaint
            )

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (w * 0.044f).coerceIn(26f, 44f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val layout = StaticLayout.Builder
                .obtain(caption, 0, caption.length, titlePaint, (w * 0.84f).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(6f, 1.15f)
                .build()
            canvas.save()
            canvas.translate(w * 0.08f, h * 0.24f)
            layout.draw(canvas)
            canvas.restore()
            bmp
        }
    }

    fun buildSingleSceneCardBitmap(
        sceneIndex: Int,
        caption: String,
        genreLabel: String,
        aspectRatio: String
    ): Bitmap {
        val (w, h) = if (aspectRatio == "9:16") 544 to 960 else 960 to 544
        val palettes = listOf(
            intArrayOf(0xFF0B1533.toInt(), 0xFF27496D.toInt()),
            intArrayOf(0xFF132238.toInt(), 0xFF2B588C.toInt()),
            intArrayOf(0xFF1A1B3A.toInt(), 0xFF47376E.toInt()),
            intArrayOf(0xFF0F2C38.toInt(), 0xFF246A82.toInt())
        )
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val colors = palettes[sceneIndex % palettes.size]
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                colors[0], colors[1], Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Encuadre cinematográfico y luz ambiental para alto contraste y lectura clara
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4438BDF8
        }
        canvas.drawCircle(w * 0.78f, h * 0.34f, min(w, h) * 0.30f, glowPaint)

        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55060D1E
        }
        canvas.drawRoundRect(
            RectF(w * 0.05f, h * 0.07f, w * 0.95f, h * 0.88f),
            24f, 24f, panelPaint
        )

        val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
        }
        canvas.drawRect(w * 0.08f, h * 0.165f, w * 0.24f, h * 0.175f, accentBarPaint)

        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF7DD3FC.toInt()
            textSize = (w * 0.032f).coerceIn(20f, 34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "$genreLabel · ESCENA ${sceneIndex + 1}",
            w * 0.08f,
            h * 0.14f,
            badgePaint
        )

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (w * 0.044f).coerceIn(26f, 44f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeCaption = caption.ifBlank { "Escena narrada por LIRIN AI" }
        val layout = StaticLayout.Builder
            .obtain(safeCaption, 0, safeCaption.length, titlePaint, (w * 0.82f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(w * 0.08f, h * 0.24f)
        layout.draw(canvas)
        canvas.restore()
        return bmp
    }

    suspend fun saveSceneBitmapPng(
        context: Context,
        runId: String,
        sceneIndex: Int,
        bitmap: Bitmap
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "automation_runs/$runId").apply { mkdirs() }
        val outFile = File(dir, "scene_$sceneIndex.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        outFile.absolutePath
    }

    fun loadBitmapFromPath(path: String): Bitmap? {
        if (path.isBlank()) return null
        val f = File(path)
        if (!f.exists() || f.length() < 256L) return null
        return try {
            android.graphics.BitmapFactory.decodeFile(f.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Comprueba contraste, luminancia y variedad visual local (evita escenas negras o corruptas).
     */
    fun measureBitmapVisualScore(bmp: Bitmap): Int {
        if (bmp.width < 64 || bmp.height < 64) return 40
        var sumLum = 0.0
        var sumSqLum = 0.0
        var minLum = 255.0
        var maxLum = 0.0
        var samples = 0
        val stepX = max(1, bmp.width / 32)
        val stepY = max(1, bmp.height / 32)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val px = bmp.getPixel(x, y)
                val lum = 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
                sumLum += lum
                sumSqLum += lum * lum
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
                samples++
                x += stepX
            }
            y += stepY
        }
        if (samples == 0) return 50
        val mean = sumLum / samples
        val variance = (sumSqLum / samples) - (mean * mean)
        val stdDev = sqrt(max(0.0, variance))
        val lumRange = maxLum - minLum
        return when {
            mean < 8.0 || stdDev < 5.0 || lumRange < 30.0 -> 55
            stdDev < 8.0 && lumRange < 90.0 -> 78
            else -> 94
        }
    }

    suspend fun writeAudioAsWavFile(
        context: Context,
        fileName: String,
        rawAudioBytes: ByteArray,
        mimeType: String
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "voices").apply { mkdirs() }
        val outFile = File(dir, fileName)
        val isAlreadyWav = rawAudioBytes.size >= 12 &&
            rawAudioBytes[0] == 'R'.code.toByte() &&
            rawAudioBytes[1] == 'I'.code.toByte() &&
            rawAudioBytes[2] == 'F'.code.toByte() &&
            rawAudioBytes[3] == 'F'.code.toByte()

        if (isAlreadyWav) {
            FileOutputStream(outFile).use { it.write(rawAudioBytes) }
            return@withContext outFile
        }

        val sampleRate = Regex("rate=(\\d+)").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: 24000
        val wavBytes = wrapPcmAsWav(rawAudioBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        FileOutputStream(outFile).use { it.write(wavBytes) }
        outFile
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmData.size
        val totalSize = 36 + dataSize

        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(totalSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1.toShort())
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign.toShort())
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        buffer.put(pcmData)
        return buffer.array()
    }

    fun measureWavRmsAndDuration(wavFile: File): Pair<Double, Long> {
        if (!wavFile.exists() || wavFile.length() <= 44L) return 0.0 to 0L
        val (pcm, rms) = readWavAsMonoPcm44k(wavFile)
        val durMs = if (pcm.isNotEmpty()) (pcm.size * 1000L) / 44100L else 0L
        return rms to durMs
    }

    private fun readWavAsMonoPcm44k(wavFile: File): Pair<ShortArray, Double> {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return ShortArray(0) to 0.0
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        var channels = 1
        var sampleRate = 24000
        var bitsPerSample = 16
        var dataOffset = 44
        var dataSize = bytes.size - 44

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            if (chunkId == "fmt " && pos + 8 + 16 <= bytes.size) {
                channels = buf.getShort(pos + 10).toInt().coerceAtLeast(1)
                sampleRate = buf.getInt(pos + 12).coerceIn(8000, 96000)
                bitsPerSample = buf.getShort(pos + 22).toInt().coerceAtLeast(8)
            } else if (chunkId == "data") {
                dataOffset = pos + 8
                dataSize = min(chunkSize.coerceAtLeast(0), bytes.size - dataOffset)
                break
            }
            val next = pos + 8 + chunkSize + (chunkSize % 2)
            if (next <= pos) break
            pos = next
        }

        if (bitsPerSample != 16 || dataSize < 2) return ShortArray(0) to 0.0
        val frameCount = dataSize / (2 * channels)
        val monoSrc = ShortArray(frameCount)
        var sumSq = 0.0
        for (i in 0 until frameCount) {
            var sampleSum = 0
            for (c in 0 until channels) {
                val byteIdx = dataOffset + (i * channels + c) * 2
                sampleSum += buf.getShort(byteIdx).toInt()
            }
            val sample = (sampleSum / channels).toShort()
            monoSrc[i] = sample
            sumSq += sample.toDouble() * sample.toDouble()
        }
        val rms = if (monoSrc.isNotEmpty()) sqrt(sumSq / monoSrc.size) else 0.0

        val targetRate = 44100
        if (sampleRate == targetRate || monoSrc.isEmpty()) return monoSrc to rms

        val targetCount = ((monoSrc.size.toLong() * targetRate) / sampleRate).toInt().coerceAtLeast(1)
        val resampled = ShortArray(targetCount)
        for (i in 0 until targetCount) {
            val srcPos = (i.toDouble() * sampleRate) / targetRate
            val idx0 = srcPos.toInt().coerceIn(0, monoSrc.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, monoSrc.lastIndex)
            val frac = srcPos - idx0
            resampled[i] = (monoSrc[idx0] * (1.0 - frac) + monoSrc[idx1] * frac).toInt().toShort()
        }
        return resampled to rms
    }

    /**
     * Mezcla la narración con una cama musical suave atenuada automáticamente bajo la voz.
     */
    private fun mixVoiceAndMusicPcm44k(
        voicePcm: ShortArray,
        voiceVolume: Float,
        musicVolume: Float,
        targetDurationMs: Long
    ): ShortArray {
        val sampleRate = 44100
        val minSamples = ((targetDurationMs.coerceIn(4000L, 45_000L) * sampleRate) / 1000L).toInt()
        val totalSamples = max(voicePcm.size, minSamples)
        val out = ShortArray(totalSamples)

        // Progresión armónica suave en frecuencias graves/medias (no compite con frecuencias vocales)
        val chords = arrayOf(
            doubleArrayOf(130.81, 196.00, 261.63), // C
            doubleArrayOf(174.61, 220.00, 261.63), // F
            doubleArrayOf(146.83, 220.00, 293.66), // Dm
            doubleArrayOf(196.00, 246.94, 293.66)  // G
        )
        val vGain = voiceVolume.coerceIn(0.2f, 1.0f)
        val mGain = musicVolume.coerceIn(0f, 0.6f)

        var smoothedEnv = 0.0
        for (i in 0 until totalSamples) {
            val rawVoice = if (i < voicePcm.size) voicePcm[i].toDouble() * vGain else 0.0
            val instant = abs(rawVoice)
            smoothedEnv = smoothedEnv * 0.995 + instant * 0.005

            val musicSample = if (mGain > 0.01f) {
                val t = i.toDouble() / sampleRate
                val chord = chords[((t / 3.0).toInt()) % chords.size]
                val pad = (sin(2.0 * PI * chord[0] * t) * 0.45 +
                    sin(2.0 * PI * chord[1] * t) * 0.30 +
                    sin(2.0 * PI * chord[2] * t) * 0.25) * 4200.0 * mGain
                // Atenuación automática ("ducking") cuando hay voz activa
                val duckFactor = if (smoothedEnv > 450.0) 0.32 else 1.0
                val fadeOut = if (i > totalSamples - sampleRate) {
                    (totalSamples - i).toDouble() / sampleRate.toDouble()
                } else 1.0
                pad * duckFactor * fadeOut.coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val mixed = (rawVoice + musicSample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = mixed.toShort()
        }
        return out
    }

    fun buildSyncedSubtitles(narrationText: String, totalDurationMs: Long): List<SubtitleSegment> {
        val rawSentences = narrationText
            .split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(narrationText.trim().ifBlank { "LIRIN AI" }) }

        // Dividir frases largas en bloques legibles de <= 72 caracteres
        val chunks = mutableListOf<String>()
        rawSentences.forEach { sentence ->
            if (sentence.length <= 72) {
                chunks.add(sentence)
            } else {
                val words = sentence.split(" ")
                val sb = StringBuilder()
                words.forEach { w ->
                    if (sb.length + w.length + 1 > 68 && sb.isNotEmpty()) {
                        chunks.add(sb.toString().trim())
                        sb.clear()
                    }
                    sb.append(w).append(' ')
                }
                if (sb.isNotEmpty()) chunks.add(sb.toString().trim())
            }
        }

        val totalChars = chunks.sumOf { it.length }.coerceAtLeast(1)
        var cursorMs = 0L
        return chunks.mapIndexed { idx, txt ->
            val sliceMs = if (idx == chunks.lastIndex) {
                (totalDurationMs - cursorMs).coerceAtLeast(400L)
            } else {
                ((txt.length.toDouble() / totalChars) * totalDurationMs).toLong().coerceAtLeast(600L)
            }
            val seg = SubtitleSegment(
                text = txt,
                startMs = cursorMs,
                endMs = (cursorMs + sliceMs).coerceAtMost(totalDurationMs)
            )
            cursorMs = seg.endMs
            seg
        }
    }

    /**
     * Ensambla un video MP4 completo con:
     * - Pista de video H.264 con subtítulos grandes sincronizados quemados en pantalla
     * - Pista de audio AAC-LC real (narración + música atenuada bajo la voz)
     * - Verificación independiente con MediaExtractor para el Candado de Voz
     */
    suspend fun encodeNarratedMp4(
        context: Context,
        fileName: String,
        bitmaps: List<Bitmap>,
        narrationWavFile: File?,
        narrationText: String,
        aspectRatio: String,
        minDurationSeconds: Int,
        voiceVolume: Float,
        musicVolume: Float,
        dataSaverActive: Boolean
    ): EncodedMp4Result? = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext null
        val dir = File(context.filesDir, "videos").apply { mkdirs() }
        val outputFile = File(dir, fileName)
        if (outputFile.exists()) outputFile.delete()

        val (voicePcm, narrationRms) = if (narrationWavFile != null && narrationWavFile.exists()) {
            readWavAsMonoPcm44k(narrationWavFile)
        } else {
            ShortArray(0) to 0.0
        }

        val voiceDurationMs = if (voicePcm.isNotEmpty()) (voicePcm.size * 1000L) / 44100L else 0L
        val targetDurationMs = max(minDurationSeconds.coerceIn(4, 30) * 1000L, voiceDurationMs)
        val subtitles = buildSyncedSubtitles(narrationText, targetDurationMs)

        val hasAudibleVoiceInput = voicePcm.isNotEmpty() && narrationRms > 120.0 && voiceDurationMs >= 400L
        val mixedAudioPcm = if (hasAudibleVoiceInput) {
            mixVoiceAndMusicPcm44k(
                voicePcm = voicePcm,
                voiceVolume = voiceVolume,
                musicVolume = musicVolume,
                targetDurationMs = targetDurationMs
            )
        } else {
            ShortArray(0)
        }

        val (width, height) = if (aspectRatio == "9:16") {
            if (dataSaverActive) 368 to 640 else 544 to 960
        } else {
            if (dataSaverActive) 640 to 368 else 960 to 544
        }
        val fps = 12
        val totalFrames = ((targetDurationMs * fps) / 1000L).toInt().coerceAtLeast(fps * 4)
        val bitrate = if (dataSaverActive) 750_000 else 1_800_000

        try {
            val (videoFormat, videoSamples) = encodeVideoFramesToH264(
                bitmaps = bitmaps,
                subtitles = subtitles,
                width = width,
                height = height,
                fps = fps,
                totalFrames = totalFrames,
                bitrate = bitrate
            ) ?: return@withContext null

            val audioResult = if (mixedAudioPcm.isNotEmpty()) {
                encodeMonoPcm44kToAac(mixedAudioPcm)
            } else null

            val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val videoTrackIdx = muxer.addTrack(videoFormat)
                val audioTrackIdx = if (audioResult != null) muxer.addTrack(audioResult.first) else -1
                muxer.start()

                val info = MediaCodec.BufferInfo()
                videoSamples.forEach { s ->
                    info.set(0, s.data.size, s.presentationTimeUs, s.flags)
                    muxer.writeSampleData(videoTrackIdx, ByteBuffer.wrap(s.data), info)
                }
                if (audioResult != null && audioTrackIdx >= 0) {
                    audioResult.second.forEach { s ->
                        info.set(0, s.data.size, s.presentationTimeUs, s.flags)
                        muxer.writeSampleData(audioTrackIdx, ByteBuffer.wrap(s.data), info)
                    }
                }
                muxer.stop()
            } finally {
                muxer.release()
            }

            val verification = verifyMp4HasAudibleVoiceTrack(
                mp4File = outputFile,
                narrationRms = narrationRms,
                hasAudibleVoiceInput = hasAudibleVoiceInput
            )
            EncodedMp4Result(mp4File = outputFile, verification = verification)
        } catch (e: Exception) {
            Log.e(TAG, "Error encoding narrated MP4", e)
            if (outputFile.exists()) outputFile.delete()
            null
        }
    }

    private fun encodeVideoFramesToH264(
        bitmaps: List<Bitmap>,
        subtitles: List<SubtitleSegment>,
        width: Int,
        height: Int,
        fps: Int,
        totalFrames: Int,
        bitrate: Int
    ): Pair<MediaFormat, List<EncodedSample>>? {
        var codec: MediaCodec? = null
        val samples = mutableListOf<EncodedSample>()
        var outputFormat: MediaFormat? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val subTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (min(width, height) * 0.068f).coerceIn(24f, 44f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val subBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCC060C1A.toInt()
            }

            fun drain(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                while (true) {
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        outputFormat = codec.outputFormat
                    } else if (outIdx >= 0) {
                        val buf = codec.getOutputBuffer(outIdx)
                        if (buf != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            val bytes = ByteArray(bufferInfo.size)
                            buf.position(bufferInfo.offset)
                            buf.get(bytes)
                            samples.add(
                                EncodedSample(
                                    data = bytes,
                                    presentationTimeUs = bufferInfo.presentationTimeUs,
                                    flags = bufferInfo.flags
                                )
                            )
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            val framesPerBitmap = max(1, totalFrames / bitmaps.size)
            for (frameIdx in 0 until totalFrames) {
                val bmpIdx = min(bitmaps.lastIndex, frameIdx / framesPerBitmap)
                val bmp = bitmaps[bmpIdx]
                val localProgress = (frameIdx % framesPerBitmap).toFloat() / framesPerBitmap.toFloat()
                val zoom = if (bmpIdx % 2 == 0) 1.0f + 0.08f * localProgress else 1.08f - 0.06f * localProgress
                val panFraction = if (bmpIdx % 2 == 0) (localProgress - 0.5f) * 0.04f else (0.5f - localProgress) * 0.04f
                val currentMs = (frameIdx * 1000L) / fps
                val activeSub = subtitles.firstOrNull { currentMs in it.startMs..it.endMs }
                    ?: subtitles.lastOrNull()

                val canvas = surface.lockCanvas(null)
                try {
                    val scaleBase = max(width.toFloat() / bmp.width, height.toFloat() / bmp.height) * zoom
                    val matrix = Matrix().apply {
                        postScale(scaleBase, scaleBase)
                        val dx = (width - bmp.width * scaleBase) / 2f + width * panFraction
                        val dy = (height - bmp.height * scaleBase) / 2f
                        postTranslate(dx, dy)
                    }
                    canvas.drawBitmap(bmp, matrix, paint)

                    if (activeSub != null && activeSub.text.isNotBlank()) {
                        val maxTextW = (width * 0.86f).toInt()
                        val layout = StaticLayout.Builder
                            .obtain(activeSub.text, 0, activeSub.text.length, subTextPaint, maxTextW)
                            .setAlignment(Layout.Alignment.ALIGN_CENTER)
                            .setLineSpacing(2f, 1.08f)
                            .build()
                        val padX = 22f
                        val padY = 14f
                        val boxH = layout.height + padY * 2f
                        val top = height - boxH - (height * 0.06f)
                        val rect = RectF(
                            (width - maxTextW) / 2f - padX,
                            top,
                            (width + maxTextW) / 2f + padX,
                            top + boxH
                        )
                        canvas.drawRoundRect(rect, 18f, 18f, subBoxPaint)
                        canvas.save()
                        canvas.translate((width - maxTextW) / 2f, top + padY)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drain(false)
            }
            drain(true)
            surface.release()
            val fmt = outputFormat ?: return null
            return fmt to samples
        } catch (e: Exception) {
            Log.e(TAG, "H264 encoding failed", e)
            return null
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun encodeMonoPcm44kToAac(pcm: ShortArray): Pair<MediaFormat, List<EncodedSample>>? {
        var codec: MediaCodec? = null
        val samples = mutableListOf<EncodedSample>()
        var outputFormat: MediaFormat? = null
        val sampleRate = 44100
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val byteData = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { byteData.putShort(it) }
            val rawBytes = byteData.array()

            val bufferInfo = MediaCodec.BufferInfo()
            var offset = 0
            var eosSent = false
            var eosReceived = false
            var samplesWritten = 0L

            while (!eosReceived) {
                if (!eosSent) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val remaining = rawBytes.size - offset
                            if (remaining <= 0) {
                                val ptsUs = (samplesWritten * 1_000_000L) / sampleRate
                                codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                eosSent = true
                            } else {
                                val chunk = min(inBuf.remaining(), remaining)
                                inBuf.put(rawBytes, offset, chunk)
                                val ptsUs = (samplesWritten * 1_000_000L) / sampleRate
                                codec.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                                offset += chunk
                                samplesWritten += (chunk / 2)
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    outputFormat = codec.outputFormat
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        val bytes = ByteArray(bufferInfo.size)
                        outBuf.position(bufferInfo.offset)
                        outBuf.get(bytes)
                        samples.add(
                            EncodedSample(
                                data = bytes,
                                presentationTimeUs = bufferInfo.presentationTimeUs,
                                flags = bufferInfo.flags
                            )
                        )
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        eosReceived = true
                    }
                }
            }
            val fmt = outputFormat ?: return null
            return fmt to samples
        } catch (e: Exception) {
            Log.e(TAG, "AAC encoding failed", e)
            return null
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Candado de Voz independiente: abre el MP4 final con MediaExtractor y comprueba
     * que contiene pista de audio real no vacía y que la narración original fue audible.
     */
    fun verifyMp4HasAudibleVoiceTrack(
        mp4File: File,
        narrationRms: Double,
        hasAudibleVoiceInput: Boolean
    ): AudioLockVerificationResult {
        if (!mp4File.exists() || mp4File.length() < 1024L) {
            return AudioLockVerificationResult(
                passed = false,
                reason = "Candado de voz bloqueado: archivo de video inexistente o incompleto.",
                durationMs = 0L,
                hasAudioTrackInMp4 = false,
                narrationRms = narrationRms
            )
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(mp4File.absolutePath)
            var audioTrackIndex = -1
            var audioDurationUs = 0L
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioDurationUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        fmt.getLong(MediaFormat.KEY_DURATION)
                    } else 0L
                    break
                }
            }
            if (audioTrackIndex < 0) {
                return AudioLockVerificationResult(
                    passed = false,
                    reason = "Candado de voz bloqueado: el video MP4 no contiene pista de narración.",
                    durationMs = 0L,
                    hasAudioTrackInMp4 = false,
                    narrationRms = narrationRms
                )
            }
            extractor.selectTrack(audioTrackIndex)
            val pkt = ByteBuffer.allocate(8192)
            var packetCount = 0
            var totalBytes = 0
            while (packetCount < 40) {
                val sz = extractor.readSampleData(pkt, 0)
                if (sz < 0) break
                if (sz > 0) {
                    packetCount++
                    totalBytes += sz
                }
                extractor.advance()
            }

            val durMs = audioDurationUs / 1000L
            val passed = hasAudibleVoiceInput && packetCount >= 4 && totalBytes > 128 && narrationRms > 120.0
            val reason = if (passed) {
                "Candado de voz abierto: narración audible verificada dentro del video MP4."
            } else {
                "Candado de voz bloqueado: no se detectó narración audible suficiente dentro del MP4."
            }
            return AudioLockVerificationResult(
                passed = passed,
                reason = reason,
                durationMs = durMs,
                hasAudioTrackInMp4 = true,
                narrationRms = narrationRms
            )
        } catch (e: Exception) {
            return AudioLockVerificationResult(
                passed = false,
                reason = "Candado de voz bloqueado al inspeccionar el video: ${e.localizedMessage ?: "error"}",
                durationMs = 0L,
                hasAudioTrackInMp4 = false,
                narrationRms = narrationRms
            )
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun saveFileToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists()) {
                return@withContext Result.failure(IllegalStateException("El archivo no existe en este dispositivo."))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/LIRIN_AI")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir la carpeta Descargas."))
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { it.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Error al escribir en Descargas."))
                Result.success("Guardado en Descargas/LIRIN_AI/$displayName")
            } else {
                shareFile(context, sourceFile, mimeType, "Guardar $displayName")
                Result.success("Abierto menú para guardar $displayName")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save to Downloads", e)
            Result.failure(e)
        }
    }

    fun shareText(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir con"))
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
