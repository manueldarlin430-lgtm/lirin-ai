package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

private const val TAG = "MediaUtils"

data class CompressedFramesResult(
    val frames: List<Bitmap>,
    val durationMs: Long,
    val originalEstimateBytes: Long,
    val compressedBytes: Long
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

        if (isAlreadyWav || mimeType.contains("wav", ignoreCase = true) && isAlreadyWav) {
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
        buffer.putInt(16) // PCM chunk size
        buffer.putShort(1.toShort()) // PCM format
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

    /**
     * Ensambla un archivo MP4 real a partir de fotogramas reales generados por Gemini.
     */
    suspend fun encodeBitmapsToMp4(
        context: Context,
        fileName: String,
        bitmaps: List<Bitmap>,
        aspectRatio: String,
        durationSeconds: Int,
        dataSaverActive: Boolean
    ): File? = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext null
        val dir = File(context.filesDir, "videos").apply { mkdirs() }
        val outputFile = File(dir, fileName)
        if (outputFile.exists()) outputFile.delete()

        val (width, height) = if (aspectRatio == "9:16") {
            if (dataSaverActive) 368 to 640 else 544 to 960
        } else {
            if (dataSaverActive) 640 to 368 else 960 to 544
        }
        val fps = 15
        val totalFrames = (durationSeconds.coerceIn(4, 15)) * fps
        val bitrate = if (dataSaverActive) 900_000 else 2_200_000

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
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

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                while (true) {
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIndex >= 0) {
                        val encodedData = codec.getOutputBuffer(outIndex)
                        if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            val framesPerBitmap = max(1, totalFrames / bitmaps.size)
            for (frameIdx in 0 until totalFrames) {
                val bmpIdx = min(bitmaps.lastIndex, frameIdx / framesPerBitmap)
                val bmp = bitmaps[bmpIdx]
                val localProgress = (frameIdx % framesPerBitmap).toFloat() / framesPerBitmap.toFloat()
                val zoom = 1.0f + 0.06f * localProgress

                val canvas: Canvas = surface.lockCanvas(null)
                try {
                    val scaleBase = max(width.toFloat() / bmp.width, height.toFloat() / bmp.height) * zoom
                    val matrix = Matrix().apply {
                        postScale(scaleBase, scaleBase)
                        val dx = (width - bmp.width * scaleBase) / 2f
                        val dy = (height - bmp.height * scaleBase) / 2f
                        postTranslate(dx, dy)
                    }
                    canvas.drawBitmap(bmp, matrix, paint)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(false)
            }
            drainEncoder(true)
            surface.release()
            outputFile
        } catch (e: Exception) {
            Log.e(TAG, "Error encoding MP4 from keyframes", e)
            if (outputFile.exists()) outputFile.delete()
            null
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            } catch (_: Exception) {
            }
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
