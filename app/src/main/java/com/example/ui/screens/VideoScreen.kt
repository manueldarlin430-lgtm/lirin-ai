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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.core.DataSaverSettings
import com.example.core.MediaUtils
import com.example.core.NetworkStatus
import com.example.data.UiState
import com.example.data.VideoProject
import com.example.ui.VideoAnalysisState
import com.example.ui.VideoStudioState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.FriendlyNoticeCard
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoScreen(
    studioState: VideoStudioState,
    analysisState: VideoAnalysisState,
    videosState: UiState<List<VideoProject>>,
    networkStatus: NetworkStatus,
    settings: DataSaverSettings,
    onCreateVideo: (prompt: String, style: String, aspectRatio: String, durationSeconds: Int, bypassWifiGuard: Boolean) -> Unit,
    onAnalyzeVideo: (Uri) -> Unit,
    onDeleteVideo: (String) -> Unit
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var selectedStyle by rememberSaveable { mutableStateOf("cinematografico") }
    var selectedAspect by rememberSaveable { mutableStateOf("16:9") }
    var selectedDuration by rememberSaveable { mutableIntStateOf(8) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAnalyzeVideo(uri)
        }
    }

    val styles = listOf(
        "cinematografico" to "Cinematográfico",
        "animacion" to "Animación",
        "documental" to "Documental",
        "minimalista" to "Minimalista",
        "educativo" to "Educativo"
    )
    val durations = listOf(4, 8, 12, 15)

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
                painter = painterResource(id = R.drawable.img_video_studio),
                contentDescription = "Estudio de Video LIRIN AI",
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
                    Text("Crear video")
                }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Describir / Resumir")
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
                        Text("Estudio de texto a video", style = MaterialTheme.typography.titleLarge)

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text("Describe tu video en español") },
                            placeholder = { Text("Ej. Un dron sobrevolando montañas nubladas al amanecer") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_prompt_input")
                        )

                        Text("Estilo visual", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            styles.forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedStyle == key,
                                    onClick = { selectedStyle = key },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text("Formato", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }

                        Text("Duración", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            durations.forEach { sec ->
                                FilterChip(
                                    selected = selectedDuration == sec,
                                    onClick = { selectedDuration = sec },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }

                        if (networkStatus.isMetered && settings.wifiOnlyHeavyDownloads) {
                            FriendlyNoticeCard(
                                message = "Red móvil detectada con 'Descargas pesadas solo con Wi-Fi'. Puedes encolarlo o confirmar la creación ahora."
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onCreateVideo(prompt, selectedStyle, selectedAspect, selectedDuration, false)
                                },
                                enabled = prompt.isNotBlank() && studioState !is VideoStudioState.Working,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("video_create_button")
                            ) {
                                Icon(Icons.Rounded.MovieCreation, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (networkStatus.isMetered && settings.wifiOnlyHeavyDownloads) "Encolar Wi-Fi"
                                    else "Crear video"
                                )
                            }
                            if (networkStatus.isMetered && settings.wifiOnlyHeavyDownloads) {
                                OutlinedButton(
                                    onClick = {
                                        onCreateVideo(prompt, selectedStyle, selectedAspect, selectedDuration, true)
                                    },
                                    enabled = prompt.isNotBlank() && studioState !is VideoStudioState.Working,
                                    modifier = Modifier.height(52.dp)
                                ) {
                                    Text("Crear ya")
                                }
                            }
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
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(studioState.stageLabel, style = MaterialTheme.typography.titleMedium)
                                LinearProgressIndicator(
                                    progress = { studioState.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    is VideoStudioState.Ready -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Resultado del estudio", style = MaterialTheme.typography.titleLarge)

                                if (studioState.noticeMessage != null) {
                                    FriendlyNoticeCard(message = studioState.noticeMessage)
                                }

                                if (studioState.localMp4Path != null) {
                                    val mp4File = File(studioState.localMp4Path)
                                    val ratioFloat = if (studioState.project.aspectRatio == "9:16") 9f / 16f else 16f / 9f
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
                                            .aspectRatio(ratioFloat)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Button(
                                        onClick = {
                                            MediaUtils.shareFile(context, mp4File, "video/mp4", "Compartir video LIRIN AI")
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Compartir video MP4")
                                    }
                                } else if (studioState.keyframeBitmaps.isNotEmpty()) {
                                    studioState.keyframeBitmaps.forEachIndexed { idx, bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Fotograma clave ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(180.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                        )
                                    }
                                }

                                if (studioState.project.storyboardSummary.isNotBlank()) {
                                    FormattedAiText(
                                        text = studioState.project.storyboardSummary,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (studioState.project.sceneCaptions.isNotEmpty()) {
                                    Text("Escenas:", style = MaterialTheme.typography.titleSmall)
                                    studioState.project.sceneCaptions.forEachIndexed { idx, cap ->
                                        Text("${idx + 1}. $cap", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        MediaUtils.shareText(
                                            context,
                                            "Guion de video LIRIN AI",
                                            "${studioState.project.prompt}\n\n${studioState.project.storyboardSummary}"
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Compartir guion")
                                }
                            }
                        }
                    }
                    is VideoStudioState.Error -> {
                        FriendlyNoticeCard(message = studioState.message, isError = true)
                    }
                    is VideoStudioState.Idle -> Unit
                }
            } else {
                // Tab 2: Describir o resumir video usando Android Photo Picker sin permisos amplios
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Describir o resumir un video", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Selecciona un video de tu galería sin otorgar permisos amplios de almacenamiento. Con Ahorro de datos extraemos y comprimimos solo fotogramas clave antes de enviarlo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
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
                            is VideoAnalysisState.Working -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                    Text("Comprimiendo fotogramas y analizando con Gemini...")
                                }
                            }
                            is VideoAnalysisState.Ready -> {
                                FriendlyNoticeCard(message = analysisState.savedBytesLabel)
                                FormattedAiText(
                                    text = analysisState.summary,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = {
                                        MediaUtils.shareText(context, "Resumen de video LIRIN AI", analysisState.summary)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Compartir resumen")
                                }
                            }
                            is VideoAnalysisState.Error -> {
                                FriendlyNoticeCard(message = analysisState.message, isError = true)
                            }
                            is VideoAnalysisState.Idle -> Unit
                        }
                    }
                }
            }

            // Biblioteca de videos
            Text("Tu biblioteca de videos", style = MaterialTheme.typography.titleLarge)
            when (videosState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> FriendlyNoticeCard(message = videosState.message, isError = true)
                is UiState.Success -> {
                    if (videosState.data.isEmpty()) {
                        Text(
                            text = "Aún no tienes videos guardados. Crea uno arriba o resume un video de tu galería.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        videosState.data.forEach { vid ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(vid.prompt, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${vid.style.uppercase()} · ${vid.aspectRatio} · ${vid.durationSeconds}s · ${vid.status}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (vid.videoSummary.isNotBlank()) {
                                            Text(
                                                text = vid.videoSummary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            MediaUtils.shareText(
                                                context,
                                                vid.prompt,
                                                "${vid.prompt}\n\n${vid.storyboardSummary}"
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Compartir proyecto")
                                    }
                                    IconButton(onClick = { onDeleteVideo(vid.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar video")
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
