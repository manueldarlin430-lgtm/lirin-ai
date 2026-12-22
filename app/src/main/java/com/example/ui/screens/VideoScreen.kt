package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.core.MediaUtils
import com.example.core.VoiceCatalog
import com.example.data.CustomActor
import com.example.data.UiState
import com.example.data.VideoGenre
import com.example.data.VideoProject
import com.example.ui.TtsStudioState
import com.example.ui.VideoAnalysisState
import com.example.ui.VideoStudioState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.FriendlyNoticeCard
import com.example.ui.theme.LocalLirinColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoScreen(
    selectedGenre: VideoGenre,
    preselectedPrompt: String?,
    onClearPreselectedPrompt: () -> Unit,
    ttsState: TtsStudioState,
    studioState: VideoStudioState,
    analysisState: VideoAnalysisState,
    videosState: UiState<List<VideoProject>>,
    actorsState: UiState<List<CustomActor>>,
    onSelectGenre: (VideoGenre) -> Unit,
    onCreateAutoVideo: (
        prompt: String,
        genre: VideoGenre,
        visualMode: String,
        aspectRatio: String,
        durationSeconds: Int,
        actorIds: List<String>,
        voiceId: String,
        prayerMode: Boolean,
        customImageUris: List<Uri>,
        confirmMobileData: Boolean
    ) -> Unit,
    onDismissMobileConfirm: () -> Unit,
    onDownloadFile: (File, String, String) -> Unit,
    onAnalyzeVideo: (Uri) -> Unit,
    onDeleteVideo: (String) -> Unit,
    onOpenFullListen: (onApplyText: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val extra = LocalLirinColors.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var visualMode by rememberSaveable(selectedGenre.key) { mutableStateOf(selectedGenre.defaultVisualMode) }
    var selectedAspect by rememberSaveable(selectedGenre.key) { mutableStateOf(selectedGenre.defaultAspectRatio) }
    var selectedDuration by rememberSaveable { mutableIntStateOf(8) }
    var selectedVoiceId by rememberSaveable(selectedGenre.key) {
        mutableStateOf(
            if (selectedGenre == VideoGenre.ORACION) VoiceCatalog.PRAYER_VOICE_ID else ttsState.selectedVoiceId
        )
    }
    var prayerMode by rememberSaveable(selectedGenre.key) {
        mutableStateOf(selectedGenre == VideoGenre.ORACION)
    }
    var selectedActorIds by remember { mutableStateOf(setOf<String>()) }
    var customImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showVoicePicker by remember { mutableStateOf(false) }

    LaunchedEffect(preselectedPrompt) {
        if (!preselectedPrompt.isNullOrBlank()) {
            prompt = preselectedPrompt
            onClearPreselectedPrompt()
        }
    }

    val actors = (actorsState as? UiState.Success)?.data.orEmpty()
    val currentVoice = VoiceCatalog.byId(if (prayerMode) VoiceCatalog.PRAYER_VOICE_ID else selectedVoiceId)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) customImageUris = uris
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAnalyzeVideo(uri)
    }

    if (studioState is VideoStudioState.MobileDataConfirmNeeded) {
        AlertDialog(
            onDismissRequest = onDismissMobileConfirm,
            title = { Text("Aviso de consumo en datos móviles") },
            text = {
                Text(
                    "Estás usando red celular (sin Wi-Fi). Crear este video narrado consumirá aprox. ${studioState.estimatedMb} con el Modo Ahorro. ¿Quieres crearlo ahora?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateAutoVideo(
                            studioState.prompt,
                            studioState.genre,
                            studioState.visualMode,
                            studioState.aspectRatio,
                            studioState.durationSeconds,
                            studioState.actorIds,
                            studioState.voiceId,
                            studioState.prayerMode,
                            studioState.customImageUris,
                            true
                        )
                    }
                ) {
                    Text("Crear con datos")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissMobileConfirm) { Text("Cancelar") }
            }
        )
    }

    if (showVoicePicker) {
        AlertDialog(
            onDismissRequest = { showVoicePicker = false },
            title = { Text("Elige voz para la narración (30 voces)") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(VoiceCatalog.cast30, key = { it.id }) { v ->
                        Surface(
                            onClick = {
                                selectedVoiceId = v.id
                                prayerMode = v.category == "Oración"
                                showVoicePicker = false
                            },
                            color = if (v.id == currentVoice.id) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("#${v.number} ${v.displayName} · ${v.category}", style = MaterialTheme.typography.titleSmall)
                                Text(v.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showVoicePicker = false }) { Text("Cerrar") } }
        )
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
                painter = painterResource(id = R.drawable.img_video_studio),
                contentDescription = "Estudio de Video Automático LIRIN",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("Video Automático") }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Describir / Resumir") }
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
                        Text("${selectedGenre.title} · Video Automático", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "De una sola frase crea guion, escenas con personajes grandes en pantalla (nunca muñequitos), voz audible, subtítulos grandes y música suave.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text("Escribe o dicta tu frase o idea") },
                            placeholder = { Text("Ej. Un viajero encuentra una ciudad iluminada bajo la lluvia") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_prompt_input")
                        )

                        OutlinedButton(
                            onClick = {
                                onOpenFullListen { spoken ->
                                    prompt = if (prompt.isBlank()) spoken else "$prompt $spoken"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Escuchar completo sin interrumpir")
                        }

                        Text("Mundo o categoría", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VideoGenre.entries.forEach { g ->
                                FilterChip(
                                    selected = selectedGenre == g,
                                    onClick = { onSelectGenre(g) },
                                    label = { Text(g.title) }
                                )
                            }
                        }

                        Text("Personajes en pantalla", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = visualMode == "humano_realista",
                                onClick = { visualMode = "humano_realista" },
                                label = { Text("Humanos realistas grandes") }
                            )
                            FilterChip(
                                selected = visualMode == "anime_adulto",
                                onClick = { visualMode = "anime_adulto" },
                                label = { Text("Anime adulto real (sin muñequitos)") }
                            )
                        }

                        if (actors.isNotEmpty()) {
                            Text("Usar Actores Propios", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                actors.forEach { act ->
                                    val sel = act.id in selectedActorIds
                                    FilterChip(
                                        selected = sel,
                                        onClick = {
                                            selectedActorIds = if (sel) selectedActorIds - act.id else selectedActorIds + act.id
                                        },
                                        label = { Text(act.name) }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showVoicePicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("#${currentVoice.number} ${currentVoice.displayName}", maxLines = 1)
                            }
                            FilterChip(
                                selected = prayerMode,
                                onClick = { prayerMode = !prayerMode },
                                leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Oración") }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(
                                selected = selectedAspect == "16:9",
                                onClick = { selectedAspect = "16:9" },
                                label = { Text("16:9 Horizontal") }
                            )
                            FilterChip(
                                selected = selectedAspect == "9:16",
                                onClick = { selectedAspect = "9:16" },
                                label = { Text("9:16 Vertical") }
                            )
                            listOf(4, 8, 12).forEach { sec ->
                                FilterChip(
                                    selected = selectedDuration == sec,
                                    onClick = { selectedDuration = sec },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (customImageUris.isEmpty()) "Opcional: usar mis fotos (${0})"
                                else "Fotos listas: ${customImageUris.size} seleccionadas"
                            )
                        }

                        Button(
                            onClick = {
                                onCreateAutoVideo(
                                    prompt,
                                    selectedGenre,
                                    visualMode,
                                    selectedAspect,
                                    selectedDuration,
                                    selectedActorIds.toList(),
                                    currentVoice.id,
                                    prayerMode,
                                    customImageUris,
                                    false
                                )
                            },
                            enabled = prompt.isNotBlank() && studioState !is VideoStudioState.Working,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("video_create_button")
                        ) {
                            Icon(Icons.Rounded.MovieCreation, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Crear Video Automático")
                        }
                    }
                }

                when (studioState) {
                    is VideoStudioState.Working -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(studioState.stageLabel, style = MaterialTheme.typography.titleMedium)
                                LinearProgressIndicator(progress = { studioState.progress }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                    is VideoStudioState.Ready -> {
                        val mp4File = studioState.localMp4Path?.let { File(it) }?.takeIf { it.exists() }
                        val wavFile = studioState.localNarrationWavPath?.let { File(it) }?.takeIf { it.exists() }
                        val lockOpen = studioState.project.voiceLockPassed && mp4File != null

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Video Automático listo", style = MaterialTheme.typography.titleLarge)

                                // Candado de Voz (estricto)
                                Surface(
                                    color = if (lockOpen) extra.successContainer else MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (lockOpen) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                            contentDescription = "Candado de voz",
                                            tint = if (lockOpen) extra.success else MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = studioState.project.voiceLockReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (lockOpen) extra.success else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }

                                if (studioState.noticeMessage != null) {
                                    FriendlyNoticeCard(message = studioState.noticeMessage)
                                }

                                if (mp4File != null) {
                                    val ratio = if (studioState.project.aspectRatio == "9:16") 9f / 16f else 16f / 9f
                                    AndroidView(
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                val ctrl = MediaController(ctx)
                                                ctrl.setAnchorView(this)
                                                setMediaController(ctrl)
                                                setVideoPath(mp4File.absolutePath)
                                                setOnPreparedListener { mp ->
                                                    mp.isLooping = true
                                                    start()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(ratio)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            if (mp4File != null && lockOpen) {
                                                onDownloadFile(mp4File, "LIRIN_Video_${System.currentTimeMillis()}.mp4", "video/mp4")
                                            }
                                        },
                                        enabled = lockOpen,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("video_download_mp4_button")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Descargar MP4")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (mp4File != null && lockOpen) {
                                                MediaUtils.shareFile(context, mp4File, "video/mp4", "Publicar / Compartir video LIRIN")
                                            }
                                        },
                                        enabled = lockOpen,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("video_share_mp4_button")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Publicar / Enviar")
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (wavFile != null) {
                                            onDownloadFile(wavFile, "LIRIN_Narracion_${System.currentTimeMillis()}.wav", "audio/wav")
                                        }
                                    },
                                    enabled = wavFile != null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Descargar narración por separado (WAV)")
                                }

                                if (studioState.project.storyboardSummary.isNotBlank()) {
                                    FormattedAiText(text = studioState.project.storyboardSummary, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                    is VideoStudioState.Error -> FriendlyNoticeCard(message = studioState.message, isError = true)
                    else -> Unit
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Describir o resumir un video", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Usa el selector nativo de Android sin permisos amplios y comprime fotogramas antes de analizar.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            enabled = analysisState !is VideoAnalysisState.Working,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("video_pick_analyze_button")
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Elegir video y resumir")
                        }
                        when (analysisState) {
                            is VideoAnalysisState.Working -> CircularProgressIndicator()
                            is VideoAnalysisState.Ready -> {
                                FriendlyNoticeCard(message = analysisState.savedBytesLabel)
                                FormattedAiText(text = analysisState.summary, color = MaterialTheme.colorScheme.onSurface)
                            }
                            is VideoAnalysisState.Error -> FriendlyNoticeCard(message = analysisState.message, isError = true)
                            else -> Unit
                        }
                    }
                }
            }

            Text("Tus videos recientes", style = MaterialTheme.typography.titleLarge)
            when (videosState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> FriendlyNoticeCard(message = videosState.message, isError = true)
                is UiState.Success -> {
                    videosState.data.take(8).forEach { vid ->
                        val localMp4 = vid.localVideoFileName.takeIf { it.isNotBlank() }
                            ?.let { File(File(context.filesDir, "videos"), it) }
                            ?.takeIf { it.exists() }
                        val unlocked = vid.voiceLockPassed && localMp4 != null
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
                                Icon(
                                    imageVector = if (unlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                    contentDescription = if (unlocked) "Candado abierto" else "Candado bloqueado",
                                    tint = if (unlocked) extra.success else MaterialTheme.colorScheme.error
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(vid.prompt, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${VideoGenre.fromKey(vid.style).title} · Voz: ${vid.voiceName} · ${vid.durationSeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (localMp4 != null && unlocked) {
                                            onDownloadFile(localMp4, "LIRIN_${vid.id.take(6)}.mp4", "video/mp4")
                                        }
                                    },
                                    enabled = unlocked
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Descargar video")
                                }
                                IconButton(onClick = { onDeleteVideo(vid.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar video")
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
