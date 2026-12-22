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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.remember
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
import com.example.core.VoiceCatalog
import com.example.core.VoicePlaybackState
import com.example.data.UiState
import com.example.data.VoiceClip
import com.example.ui.LiveVoiceState
import com.example.ui.TtsStudioState
import com.example.ui.components.FriendlyNoticeCard
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoicesScreen(
    liveState: LiveVoiceState,
    ttsState: TtsStudioState,
    playbackState: VoicePlaybackState,
    voicesState: UiState<List<VoiceClip>>,
    dataSaverActive: Boolean,
    onSelectCastVoice: (String) -> Unit,
    onSelectLiveVoice: (String) -> Unit,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit,
    onSendLiveText: (String) -> Unit,
    onSaveLiveTranscript: () -> Unit,
    onUpdateTtsConfig: (
        voiceId: String?,
        useCloud: Boolean?,
        volume: Float?,
        rate: Float?,
        pitch: Float?,
        pauseMs: Int?,
        musicVolume: Float?
    ) -> Unit,
    onResetNormalPleasantVoice: () -> Unit,
    onActivatePrayerSingleVoiceMode: () -> Unit,
    onSynthesizeAndPlay: (text: String, save: Boolean) -> Unit,
    onPauseOrResume: () -> Unit,
    onStopPlayback: () -> Unit,
    onPlayClip: (VoiceClip) -> Unit,
    onDownloadFile: (File, String, String) -> Unit,
    onDeleteClip: (String, String) -> Unit,
    onOpenFullListen: (onApplyText: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var ttsInput by rememberSaveable { mutableStateOf("") }
    var voiceFilter by rememberSaveable { mutableStateOf("Todas") }
    var liveTextInput by rememberSaveable { mutableStateOf("") }
    var permissionDeniedMsg by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedCastVoice = VoiceCatalog.byId(ttsState.selectedVoiceId)
    val categories = remember {
        listOf("Todas") + VoiceCatalog.cast30.map { it.category }.distinct()
    }
    val filteredVoices = remember(voiceFilter) {
        if (voiceFilter == "Todas") VoiceCatalog.cast30
        else VoiceCatalog.cast30.filter { it.category == voiceFilter }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            onStartLive()
        } else {
            permissionDeniedMsg = "Necesitamos permiso de micrófono para la conversación por voz en vivo."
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_voice_wave),
                contentDescription = "Elenco de 30 Voces LIRIN",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("Elenco (30 voces)") }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Voz en vivo") }
            }

            if (activeTab == 0) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Elenco de 30 voces normales y agradables", style = MaterialTheme.typography.titleLarge)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onResetNormalPleasantVoice,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voices_reset_normal_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Volver a voz normal agradable", maxLines = 2)
                            }
                            OutlinedButton(
                                onClick = onActivatePrayerSingleVoiceMode,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voices_prayer_mode_button")
                            ) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Oración: 1 voz sincronizada", maxLines = 2)
                            }
                        }

                        // Categorías del elenco
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(categories) { cat ->
                                FilterChip(
                                    selected = voiceFilter == cat,
                                    onClick = { voiceFilter = cat },
                                    label = { Text(cat) }
                                )
                            }
                        }

                        // Lista horizontal del elenco de 30 voces
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filteredVoices, key = { it.id }) { v ->
                                val chosen = v.id == ttsState.selectedVoiceId
                                Surface(
                                    onClick = { onSelectCastVoice(v.id) },
                                    color = if (chosen) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = "#${v.number} ${v.displayName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (chosen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${v.category} · ${v.description}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Voz activa: #${selectedCastVoice.number} ${selectedCastVoice.displayName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )

                        // 5 Deslizantes: Volumen, Velocidad, Tono, Pausas y Música
                        Text("Volumen de voz: ${(ttsState.voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = ttsState.voiceVolume,
                            onValueChange = { onUpdateTtsConfig(null, null, it, null, null, null, null) },
                            valueRange = 0.3f..1.0f
                        )

                        Text(
                            text = "Velocidad: ${String.format(Locale.US, "%.2fx", ttsState.speechRate)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = ttsState.speechRate,
                            onValueChange = { onUpdateTtsConfig(null, null, null, it, null, null, null) },
                            valueRange = 0.6f..1.6f
                        )

                        Text(
                            text = "Tono: ${String.format(Locale.US, "%.2fx", ttsState.speechPitch)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = ttsState.speechPitch,
                            onValueChange = { onUpdateTtsConfig(null, null, null, null, it, null, null) },
                            valueRange = 0.75f..1.25f
                        )

                        Text(
                            text = "Pausas entre frases: ${ttsState.pauseMs} ms",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = ttsState.pauseMs.toFloat(),
                            onValueChange = { onUpdateTtsConfig(null, null, null, null, null, it.toInt(), null) },
                            valueRange = 0f..1200f
                        )

                        Text(
                            text = "Música bajo la voz (en videos): ${(ttsState.musicVolume * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = ttsState.musicVolume,
                            onValueChange = { onUpdateTtsConfig(null, null, null, null, null, null, it) },
                            valueRange = 0f..0.45f
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Usar voz neuronal Gemini en la nube", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (dataSaverActive) "Ahorro móvil activo: prioriza voz local gratis." else "Si falla o alcanza cuota, usa voz local es-419.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = ttsState.useCloudGeminiTts && !dataSaverActive,
                                onCheckedChange = { onUpdateTtsConfig(null, it, null, null, null, null, null) }
                            )
                        }

                        OutlinedTextField(
                            value = ttsInput,
                            onValueChange = { ttsInput = it },
                            label = { Text("Texto para escuchar o guardar audio") },
                            placeholder = { Text("Escribe aquí un guion, oración o narración...") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tts_text_input")
                        )

                        OutlinedButton(
                            onClick = {
                                onOpenFullListen { spoken ->
                                    ttsInput = if (ttsInput.isBlank()) spoken else "$ttsInput $spoken"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Dictar texto completo sin interrumpir")
                        }

                        if (ttsState.statusMessage != null) FriendlyNoticeCard(message = ttsState.statusMessage)
                        if (ttsState.errorMessage != null) FriendlyNoticeCard(message = ttsState.errorMessage, isError = true)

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
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Creando...")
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
                                        Text(playbackState.activeLabel.ifBlank { "Reproductor" }, style = MaterialTheme.typography.titleSmall)
                                        Text(playbackState.statusText, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = onPauseOrResume) {
                                        Icon(
                                            if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playbackState.isPlaying) "Pausar" else "Reanudar"
                                        )
                                    }
                                    IconButton(onClick = onStopPlayback) {
                                        Icon(Icons.Rounded.Stop, contentDescription = "Detener")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Voz en vivo sin interrupciones", style = MaterialTheme.typography.titleLarge)
                        Text(liveState.statusText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            VoiceCatalog.cast30.take(8).forEach { v ->
                                FilterChip(
                                    selected = liveState.selectedVoiceId == v.id,
                                    onClick = { onSelectLiveVoice(v.id) },
                                    label = { Text(v.displayName) },
                                    enabled = !liveState.isActive && !liveState.isConnecting
                                )
                            }
                        }

                        if (permissionDeniedMsg != null) FriendlyNoticeCard(message = permissionDeniedMsg!!, isError = true)
                        if (liveState.errorMessage != null) FriendlyNoticeCard(message = liveState.errorMessage, isError = true)

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            if (!liveState.isActive) {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                        if (granted) onStartLive() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    enabled = !liveState.isConnecting,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("voice_live_start_button")
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (liveState.isConnecting) "Conectando..." else "Iniciar voz en vivo")
                                }
                            } else {
                                Button(
                                    onClick = onStopLive,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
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
                                OutlinedButton(onClick = onSaveLiveTranscript, modifier = Modifier.height(54.dp)) {
                                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Guardar transcripción")
                                }
                            }
                        }

                        if (liveState.isActive) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = liveTextInput,
                                    onValueChange = { liveTextInput = it },
                                    placeholder = { Text("O escribe aquí durante la charla...") },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        onSendLiveText(liveTextInput)
                                        liveTextInput = ""
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar")
                                }
                            }
                        }

                        if (liveState.transcriptLines.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    liveState.transcriptLines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                }
            }

            Text("Audios guardados", style = MaterialTheme.typography.titleLarge)
            when (voicesState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> FriendlyNoticeCard(message = voicesState.message, isError = true)
                is UiState.Success -> {
                    voicesState.data.take(10).forEach { clip ->
                        val wav = clip.localFileName.takeIf { it.isNotBlank() }
                            ?.let { File(File(context.filesDir, "voices"), it) }
                            ?.takeIf { it.exists() && it.length() > 44L }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(onClick = { onPlayClip(clip) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir audio")
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(clip.title, style = MaterialTheme.typography.titleSmall)
                                    Text(clip.voiceProfile, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                if (wav != null) {
                                    IconButton(onClick = { onDownloadFile(wav, "LIRIN_Voz_${clip.id.take(6)}.wav", "audio/wav") }) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Descargar audio WAV")
                                    }
                                    IconButton(onClick = { MediaUtils.shareFile(context, wav, "audio/wav", "Compartir audio") }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Compartir audio")
                                    }
                                }
                                IconButton(onClick = { onDeleteClip(clip.id, clip.localFileName) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar audio")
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
