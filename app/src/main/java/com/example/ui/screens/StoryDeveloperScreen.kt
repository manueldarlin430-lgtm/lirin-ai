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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.CustomActor
import com.example.data.StoryProject
import com.example.data.UiState
import com.example.data.VideoGenre
import com.example.ui.StoryDevState
import com.example.ui.components.FriendlyNoticeCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryDeveloperScreen(
    storyDevState: StoryDevState,
    storiesState: UiState<List<StoryProject>>,
    actorsState: UiState<List<CustomActor>>,
    onDevelopStory: (premise: String, genre: VideoGenre, actorIds: List<String>) -> Unit,
    onDeleteStory: (String) -> Unit,
    onConvertToAutoVideo: (StoryProject) -> Unit,
    onOpenFullListen: (onApplyText: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var premise by rememberSaveable { mutableStateOf("") }
    var selectedGenreKey by rememberSaveable { mutableStateOf(VideoGenre.ANIME.key) }
    var selectedActorIds by remember { mutableStateOf(setOf<String>()) }

    val selectedGenre = VideoGenre.fromKey(selectedGenreKey)
    val actors = (actorsState as? UiState.Success)?.data.orEmpty()

    val storyGenres = listOf(
        VideoGenre.ANIME,
        VideoGenre.MANHWA_NARRADO,
        VideoGenre.SERIES,
        VideoGenre.CINE,
        VideoGenre.COMEDIA,
        VideoGenre.HISTORIAS_BIBLICAS,
        VideoGenre.DOCUMENTALES,
        VideoGenre.NINOS
    )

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
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Desarrollador de Historias", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        text = "Convierte una idea o frase en sinopsis, elenco de personajes adultos, 4 capítulos completos y guion listo para narrar en Video Automático.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = premise,
                        onValueChange = { premise = it },
                        label = { Text("Tu idea o frase inicial") },
                        placeholder = { Text("Ej. Un espadachín retirado protege un pueblo costero bajo tormenta") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_premise_input")
                    )

                    OutlinedButton(
                        onClick = {
                            onOpenFullListen { spoken ->
                                premise = if (premise.isBlank()) spoken else "$premise $spoken"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Dictar idea completa sin interrumpir")
                    }

                    Text("Género de la historia", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        storyGenres.forEach { g ->
                            FilterChip(
                                selected = selectedGenre == g,
                                onClick = { selectedGenreKey = g.key },
                                label = { Text(g.title) }
                            )
                        }
                    }

                    if (actors.isNotEmpty()) {
                        Text("Incluir Actores Propios", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            actors.forEach { actor ->
                                val chosen = actor.id in selectedActorIds
                                FilterChip(
                                    selected = chosen,
                                    onClick = {
                                        selectedActorIds = if (chosen) {
                                            selectedActorIds - actor.id
                                        } else {
                                            selectedActorIds + actor.id
                                        }
                                    },
                                    label = { Text(actor.name) }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { onDevelopStory(premise, selectedGenre, selectedActorIds.toList()) },
                        enabled = premise.isNotBlank() && storyDevState !is StoryDevState.Working,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("story_develop_button")
                    ) {
                        if (storyDevState is StoryDevState.Working) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Desarrollando historia...")
                        } else {
                            Icon(Icons.Rounded.AutoStories, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Desarrollar historia completa")
                        }
                    }
                }
            }

            when (storyDevState) {
                is StoryDevState.Error -> FriendlyNoticeCard(message = storyDevState.message, isError = true)
                is StoryDevState.Ready -> StoryResultCard(
                    story = storyDevState.story,
                    onConvertToVideo = { onConvertToAutoVideo(storyDevState.story) },
                    onShare = {
                        val txt = buildString {
                            appendLine(storyDevState.story.title)
                            appendLine()
                            appendLine(storyDevState.story.synopsis)
                            appendLine()
                            appendLine("Personajes: ${storyDevState.story.charactersSummary}")
                            storyDevState.story.chapters.forEachIndexed { idx, ch ->
                                appendLine("\nCapítulo ${idx + 1}: $ch")
                            }
                            appendLine("\nGuion de narración:\n${storyDevState.story.narrationScript}")
                        }
                        MediaUtils.shareText(context, storyDevState.story.title, txt)
                    }
                )
                else -> Unit
            }

            Text("Historias guardadas", style = MaterialTheme.typography.titleLarge)
            when (storiesState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> FriendlyNoticeCard(message = storiesState.message, isError = true)
                is UiState.Success -> {
                    if (storiesState.data.isEmpty()) {
                        Text(
                            text = "Aún no desarrollaste historias. Escribe una premisa arriba.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        storiesState.data.forEach { st ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(st.title, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "${VideoGenre.fromKey(st.genre).title} · Voz: ${st.voiceName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onDeleteStory(st.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar historia")
                                        }
                                    }
                                    Text(
                                        text = st.synopsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { onConvertToAutoVideo(st) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.MovieCreation, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Crear Video Automático con esta historia")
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

@Composable
private fun StoryResultCard(
    story: StoryProject,
    onConvertToVideo: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(story.title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Género: ${VideoGenre.fromKey(story.genre).title}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(story.synopsis, style = MaterialTheme.typography.bodyMedium)
            if (story.charactersSummary.isNotBlank()) {
                Text("Personajes:", style = MaterialTheme.typography.titleSmall)
                Text(story.charactersSummary, style = MaterialTheme.typography.bodySmall)
            }
            if (story.chapters.isNotEmpty()) {
                Text("Capítulos:", style = MaterialTheme.typography.titleSmall)
                story.chapters.forEachIndexed { idx, ch ->
                    Text("${idx + 1}. $ch", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (story.narrationScript.isNotBlank()) {
                Text("Guion listo para narración:", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = story.narrationScript,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onConvertToVideo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.MovieCreation, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Convertir en Video Automático")
            }
            OutlinedButton(
                onClick = onShare,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Compartir historia completa")
            }
        }
    }
}
