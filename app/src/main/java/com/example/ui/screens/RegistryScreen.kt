package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.MediaUtils
import com.example.data.BrainConversation
import com.example.data.StoryProject
import com.example.data.StudySession
import com.example.data.UiState
import com.example.data.VideoGenre
import com.example.data.VideoProject
import com.example.data.VoiceClip
import com.example.ui.theme.LocalLirinColors
import com.google.firebase.Timestamp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

private sealed class RegistryEntry(val sortMillis: Long, val filterKey: String) {
    data class VideoEntry(val item: VideoProject, val millis: Long) : RegistryEntry(millis, "videos")
    data class StoryEntry(val item: StoryProject, val millis: Long) : RegistryEntry(millis, "historias")
    data class VoiceEntry(val item: VoiceClip, val millis: Long) : RegistryEntry(millis, "voces")
    data class ChatEntry(val item: BrainConversation, val millis: Long) : RegistryEntry(millis, "chats")
    data class StudyEntry(val item: StudySession, val millis: Long) : RegistryEntry(millis, "estudios")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistryScreen(
    videosState: UiState<List<VideoProject>>,
    storiesState: UiState<List<StoryProject>>,
    voicesState: UiState<List<VoiceClip>>,
    conversationsState: UiState<List<BrainConversation>>,
    studiesState: UiState<List<StudySession>>,
    onDownloadFile: (File, String, String) -> Unit,
    onPlayVoiceClip: (VoiceClip) -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenStudy: (String) -> Unit,
    onConvertStoryToVideo: (StoryProject) -> Unit,
    onDeleteVideo: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onDeleteVoice: (String, String) -> Unit
) {
    val context = LocalContext.current
    val extra = LocalLirinColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf("todos") }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-419")) }

    fun tsMillis(ts: Timestamp?): Long = ts?.toDate()?.time ?: 0L
    fun fmtDate(ts: Timestamp?): String = ts?.toDate()?.let { dateFmt.format(it) } ?: "Reciente"

    val videos = (videosState as? UiState.Success)?.data.orEmpty()
    val stories = (storiesState as? UiState.Success)?.data.orEmpty()
    val voices = (voicesState as? UiState.Success)?.data.orEmpty()
    val chats = (conversationsState as? UiState.Success)?.data.orEmpty()
    val studies = (studiesState as? UiState.Success)?.data.orEmpty()

    val allEntries = remember(videos, stories, voices, chats, studies) {
        buildList {
            videos.forEach { add(RegistryEntry.VideoEntry(it, tsMillis(it.createdAt))) }
            stories.forEach { add(RegistryEntry.StoryEntry(it, tsMillis(it.createdAt))) }
            voices.forEach { add(RegistryEntry.VoiceEntry(it, tsMillis(it.createdAt))) }
            chats.forEach { add(RegistryEntry.ChatEntry(it, tsMillis(it.updatedAt ?: it.createdAt))) }
            studies.forEach { add(RegistryEntry.StudyEntry(it, tsMillis(it.createdAt))) }
        }.sortedByDescending { it.sortMillis }
    }

    val q = query.trim().lowercase(Locale.forLanguageTag("es-419"))
    val filtered = remember(allEntries, activeFilter, q) {
        allEntries.filter { entry ->
            val matchesFilter = activeFilter == "todos" || entry.filterKey == activeFilter
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            when (entry) {
                is RegistryEntry.VideoEntry -> {
                    val v = entry.item
                    v.prompt.lowercase().contains(q) ||
                        v.voiceName.lowercase().contains(q) ||
                        v.charactersUsed.any { it.lowercase().contains(q) } ||
                        VideoGenre.fromKey(v.style).title.lowercase().contains(q) ||
                        fmtDate(v.createdAt).lowercase().contains(q)
                }
                is RegistryEntry.StoryEntry -> {
                    val s = entry.item
                    s.title.lowercase().contains(q) ||
                        s.synopsis.lowercase().contains(q) ||
                        s.charactersSummary.lowercase().contains(q) ||
                        s.voiceName.lowercase().contains(q) ||
                        fmtDate(s.createdAt).lowercase().contains(q)
                }
                is RegistryEntry.VoiceEntry -> {
                    val c = entry.item
                    c.title.lowercase().contains(q) ||
                        c.voiceProfile.lowercase().contains(q) ||
                        c.transcript.lowercase().contains(q) ||
                        fmtDate(c.createdAt).lowercase().contains(q)
                }
                is RegistryEntry.ChatEntry -> {
                    val ch = entry.item
                    ch.title.lowercase().contains(q) ||
                        ch.lastMessagePreview.lowercase().contains(q) ||
                        fmtDate(ch.updatedAt ?: ch.createdAt).lowercase().contains(q)
                }
                is RegistryEntry.StudyEntry -> {
                    val st = entry.item
                    st.topic.lowercase().contains(q) ||
                        st.level.lowercase().contains(q) ||
                        fmtDate(st.createdAt).lowercase().contains(q)
                }
            }
        }
    }

    val filters = listOf(
        "todos" to "Todos (${allEntries.size})",
        "videos" to "Videos (${videos.size})",
        "historias" to "Historias (${stories.size})",
        "voces" to "Voces (${voices.size})",
        "chats" to "Chats (${chats.size})",
        "estudios" to "Estudios (${studies.size})"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Registro propio buscable", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Todo lo que creas se guarda con nombre, fecha, personajes, voces y estado del Candado de voz. Nada se pierde al salir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Buscar por nombre, personaje, voz o fecha") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("registry_search_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filters.forEach { (key, label) ->
                    FilterChip(
                        selected = activeFilter == key,
                        onClick = { activeFilter = key },
                        label = { Text(label) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (allEntries.isEmpty()) {
                            "Tu registro todavía está vacío. Crea un video, historia, audio o consulta para verlo aquí."
                        } else {
                            "No se encontraron resultados para '$query'."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                filtered.forEach { entry ->
                    when (entry) {
                        is RegistryEntry.VideoEntry -> {
                            val v = entry.item
                            val mp4File = v.localVideoFileName.takeIf { it.isNotBlank() }
                                ?.let { File(File(context.filesDir, "videos"), it) }
                                ?.takeIf { it.exists() }
                            val wavFile = v.localAudioFileName.takeIf { it.isNotBlank() }
                                ?.let { File(File(context.filesDir, "voices"), it) }
                                ?.takeIf { it.exists() }
                            val canUnlockVideo = v.voiceLockPassed && mp4File != null

                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(v.prompt, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "${VideoGenre.fromKey(v.style).title} · ${fmtDate(v.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onDeleteVideo(v.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar video")
                                        }
                                    }
                                    Text(
                                        text = "Voz: ${v.voiceName.ifBlank { "Estándar" }} · Personajes: ${v.charactersUsed.joinToString(", ").ifBlank { "Escena principal" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        color = if (canUnlockVideo) extra.successContainer else MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                if (canUnlockVideo) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = if (canUnlockVideo) extra.success else MaterialTheme.colorScheme.error
                                            )
                                            Text(
                                                text = if (canUnlockVideo) "Candado de voz abierto" else "Candado de voz bloqueado",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (canUnlockVideo) extra.success else MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                if (mp4File != null) {
                                                    onDownloadFile(mp4File, "LIRIN_${v.id.take(6)}.mp4", "video/mp4")
                                                }
                                            },
                                            enabled = canUnlockVideo,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("MP4")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (wavFile != null) {
                                                    onDownloadFile(wavFile, "LIRIN_narracion_${v.id.take(6)}.wav", "audio/wav")
                                                }
                                            },
                                            enabled = wavFile != null,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Voz WAV")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (mp4File != null && canUnlockVideo) {
                                                    MediaUtils.shareFile(context, mp4File, "video/mp4", "Publicar / Compartir video")
                                                }
                                            },
                                            enabled = canUnlockVideo,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Enviar")
                                        }
                                    }
                                }
                            }
                        }
                        is RegistryEntry.StoryEntry -> {
                            val s = entry.item
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(s.title, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "Historia · ${VideoGenre.fromKey(s.genre).title} · ${fmtDate(s.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onDeleteStory(s.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar historia")
                                        }
                                    }
                                    Text("Personajes: ${s.charactersSummary}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    OutlinedButton(onClick = { onConvertStoryToVideo(s) }, modifier = Modifier.fillMaxWidth()) {
                                        Text("Crear Video Automático con esta historia")
                                    }
                                }
                            }
                        }
                        is RegistryEntry.VoiceEntry -> {
                            val c = entry.item
                            val wavFile = c.localFileName.takeIf { it.isNotBlank() }
                                ?.let { File(File(context.filesDir, "voices"), it) }
                                ?.takeIf { it.exists() }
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
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Voz: ${c.voiceProfile} · ${fmtDate(c.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onPlayVoiceClip(c) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Escuchar voz")
                                    }
                                    if (wavFile != null) {
                                        IconButton(
                                            onClick = {
                                                onDownloadFile(wavFile, "LIRIN_voz_${c.id.take(6)}.wav", "audio/wav")
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Descargar audio WAV")
                                        }
                                    }
                                    IconButton(onClick = { onDeleteVoice(c.id, c.localFileName) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar audio")
                                    }
                                }
                            }
                        }
                        is RegistryEntry.ChatEntry -> {
                            val ch = entry.item
                            Card(
                                onClick = { onOpenConversation(ch.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ch.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Chat (${ch.messageCount} mensajes) · ${fmtDate(ch.updatedAt ?: ch.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        is RegistryEntry.StudyEntry -> {
                            val st = entry.item
                            Card(
                                onClick = { onOpenStudy(st.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.School, contentDescription = null, tint = extra.success)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(st.topic, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Estudio (${st.level}) · Mejor nota: ${st.bestScorePercent}% · ${fmtDate(st.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extra.success
                                        )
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
