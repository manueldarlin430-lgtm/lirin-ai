package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.MediaUtils
import com.example.core.VoicePlaybackState
import com.example.data.UiState
import com.example.data.VoiceClip
import com.example.ui.LiveVoiceState
import com.example.ui.TtsStudioState
import com.example.ui.components.FriendlyNoticeCard
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoicesScreen(
    liveState: LiveVoiceState,
    ttsState: TtsStudioState,
    playbackState: VoicePlaybackState,
    voicesState: UiState<List<VoiceClip>>,
    dataSaverActive: Boolean,
    onSelectLiveVoice: (String) -> Unit,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit,
    onSendLiveText: (String) -> Unit,
    onSaveLiveTranscript: () -> Unit,
    onUpdateTtsConfig: (voice: String?, useCloud: Boolean?, rate: Float?, pitch: Float?) -> Unit,
    onSynthesizeAndPlay: (text: String, save: Boolean) -> Unit,
    onPauseOrResume: () -> Unit,
    onStopPlayback: () -> Unit,
    onPlayClip: (VoiceClip) -> Unit,
    onDeleteClip: (String, String) -> Unit
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var ttsInput by rememberSaveable { mutableStateOf("") }
    var liveTextInput by rememberSaveable { mutableStateOf("") }
    var permissionDeniedMsg by rememberSaveable { mutableStateOf<String?>(null) }

    val availableVoices = listOf(
        "Aoede" to "Aoede (Cálida)",
        "Kore" to "Kore (Clara)",
        "Puck" to "Puck (Expresiva)",
        "Charon" to "Charon (Grave)",
        "Fenrir" to "Fenrir (Firme)"
    )

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            onStartLive()
        } else {
            permissionDeniedMsg = "Necesitamos permiso de micrófono para la conversación por voz en tiempo real."
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_voice_wave),
                contentDescription = "Estudio de Voz LIRIN AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Voz en vivo")
                }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Texto a voz")
                }
            }

            if (activeTab == 0) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Conversación por voz en tiempo real", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = liveState.statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text("Voz del asistente", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableVoices.forEach { (id, label) ->
                                FilterChip(
                                    selected = liveState.selectedVoice == id,
                                    onClick = { onSelectLiveVoice(id) },
                                    label = { Text(label) },
                                    enabled = !liveState.isActive && !liveState.isConnecting
                                )
                            }
                        }

                        if (permissionDeniedMsg != null) {
                            FriendlyNoticeCard(message = permissionDeniedMsg!!, isError = true)
                        }
                        if (liveState.errorMessage != null) {
                            FriendlyNoticeCard(message = liveState.errorMessage, isError = true)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            if (!liveState.isActive) {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) onStartLive()
                                        else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    enabled = !liveState.isConnecting,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("voice_live_start_button")
                                ) {
                                    if (liveState.isConnecting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Conectando...")
                                    } else {
                                        Icon(Icons.Rounded.Mic, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Iniciar voz en vivo")
                                    }
                                }
                            } else {
                                Button(
                                    onClick = onStopLive,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("voice_live_stop_button")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Detener sesión")
                                }
                            }

                            if (liveState.transcriptLines.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onSaveLiveTranscript,
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Guardar transcripción")
                                }
                            }
                        }

                        if (liveState.isActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = liveTextInput,
                                    onValueChange = { liveTextInput = it },
                                    placeholder = { Text("También puedes escribir aquí en la sesión en vivo...") },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        onSendLiveText(liveTextInput)
                                        liveTextInput = ""
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar a sesión en vivo")
                                }
                            }
                        }

                        if (liveState.transcriptLines.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Transcripción en tiempo real", style = MaterialTheme.typography.titleSmall)
                                    liveState.transcriptLines.forEach { line ->
                                        Text(line, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Texto a voz
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Texto a voz natural", style = MaterialTheme.typography.titleLarge)

                        OutlinedTextField(
                            value = ttsInput,
                            onValueChange = { ttsInput = it },
                            label = { Text("Texto que quieres escuchar") },
                            placeholder = { Text("Escribe un resumen, discurso o nota para convertir en audio...") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tts_text_input")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Usar voz neuronal Gemini TTS", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (dataSaverActive) {
                                        "Ahorro de datos activo: usará voz local sin gastar red."
                                    } else {
                                        "Si se desactiva o alcanza cuota, usa voz local es-419."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = ttsState.useCloudGeminiTts && !dataSaverActive,
                                onCheckedChange = { onUpdateTtsConfig(null, it, null, null) }
                            )
                        }

                        Text("Voz natural", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableVoices.forEach { (id, label) ->
                                FilterChip(
                                    selected = ttsState.selectedVoice == id,
                                    onClick = { onUpdateTtsConfig(id, null, null, null) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text(
                            text = "Velocidad: ${String.format("%.1fx", ttsState.speechRate)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = ttsState.speechRate,
                            onValueChange = { onUpdateTtsConfig(null, null, it, null) },
                            valueRange = 0.5f..2.0f
                        )

                        Text(
                            text = "Tono: ${String.format("%.1fx", ttsState.speechPitch)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = ttsState.speechPitch,
                            onValueChange = { onUpdateTtsConfig(null, null, null, it) },
                            valueRange = 0.5f..2.0f
                        )

                        if (ttsState.statusMessage != null) {
                            FriendlyNoticeCard(message = ttsState.statusMessage)
                        }
                        if (ttsState.errorMessage != null) {
                            FriendlyNoticeCard(message = ttsState.errorMessage, isError = true)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onSynthesizeAndPlay(ttsInput, false) },
                                enabled = ttsInput.isNotBlank() && !ttsState.isGenerating,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("tts_play_button")
                            ) {
                                if (ttsState.isGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Generando...")
                                } else {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Escuchar")
                                }
                            }
                            OutlinedButton(
                                onClick = { onSynthesizeAndPlay(ttsInput, true) },
                                enabled = ttsInput.isNotBlank() && !ttsState.isGenerating,
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("tts_save_button")
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Guardar")
                            }
                        }

                        // Controles de reproducción activos
                        if (playbackState.isPlaying || playbackState.isPaused || playbackState.statusText.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playbackState.activeLabel.ifBlank { "Reproductor de voz" },
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = playbackState.statusText,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    IconButton(onClick = onPauseOrResume) {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playbackState.isPlaying) "Pausar" else "Reanudar"
                                        )
                                    }
                                    IconButton(onClick = onStopPlayback) {
                                        Icon(Icons.Rounded.Stop, contentDescription = "Detener audio")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Biblioteca de audios guardados
            Text("Audios y sesiones guardadas", style = MaterialTheme.typography.titleLarge)
            when (voicesState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> FriendlyNoticeCard(message = voicesState.message, isError = true)
                is UiState.Success -> {
                    if (voicesState.data.isEmpty()) {
                        Text(
                            text = "Aún no guardaste audios ni transcripciones de voz.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        voicesState.data.forEach { clip ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(onClick = { onPlayClip(clip) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir audio guardado")
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(clip.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${clip.voiceProfile} · ${clip.kind.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = clip.transcript,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val file = if (clip.localFileName.isNotBlank()) {
                                                File(File(context.filesDir, "voices"), clip.localFileName)
                                            } else null
                                            if (file != null && file.exists() && file.length() > 44L) {
                                                MediaUtils.shareFile(context, file, "audio/wav", "Compartir audio LIRIN AI")
                                            } else {
                                                MediaUtils.shareText(context, clip.title, clip.transcript)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Compartir audio")
                                    }
                                    IconButton(onClick = { onDeleteClip(clip.id, clip.localFileName) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar audio")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
