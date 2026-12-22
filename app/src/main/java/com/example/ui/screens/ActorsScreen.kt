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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.VoiceCatalog
import com.example.data.CustomActor
import com.example.data.UiState
import com.example.ui.components.FriendlyNoticeCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActorsScreen(
    actorsState: UiState<List<CustomActor>>,
    onSaveActor: (name: String, visualStyle: String, appearancePrompt: String, personality: String, voiceId: String) -> Unit,
    onDeleteActor: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var visualStyle by rememberSaveable { mutableStateOf("humano_realista") }
    var appearance by rememberSaveable { mutableStateOf("") }
    var personality by rememberSaveable { mutableStateOf("") }
    var selectedVoiceId by rememberSaveable { mutableStateOf(VoiceCatalog.DEFAULT_VOICE_ID) }
    var showVoicePicker by remember { mutableStateOf(false) }

    val selectedVoice = VoiceCatalog.byId(selectedVoiceId)

    if (showVoicePicker) {
        AlertDialog(
            onDismissRequest = { showVoicePicker = false },
            title = { Text("Elige voz del elenco (30 voces)") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(VoiceCatalog.cast30, key = { it.id }) { v ->
                        Surface(
                            onClick = {
                                selectedVoiceId = v.id
                                showVoicePicker = false
                            },
                            color = if (v.id == selectedVoiceId) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "#${v.number} ${v.displayName} · ${v.category}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = v.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoicePicker = false }) { Text("Cerrar") }
            }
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
                        Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Actores Propios", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        text = "Crea tus personajes recurrentes (humanos realistas grandes en pantalla o anime adulto real, nunca muñequitos). Podrás seleccionarlos en Video Automático y en Desarrollador de Historias.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nombre del actor o personaje") },
                        placeholder = { Text("Ej. Elena Vargas o Kenji Sato") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("actor_name_input")
                    )

                    Text("Estilo visual del personaje", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = visualStyle == "humano_realista",
                            onClick = { visualStyle = "humano_realista" },
                            label = { Text("Humanos realistas grandes") }
                        )
                        FilterChip(
                            selected = visualStyle == "anime_adulto",
                            onClick = { visualStyle = "anime_adulto" },
                            label = { Text("Anime adulto real (sin muñequitos)") }
                        )
                    }

                    OutlinedTextField(
                        value = appearance,
                        onValueChange = { appearance = it },
                        label = { Text("Apariencia física y vestuario") },
                        placeholder = { Text("Ej. Adulto de 30 años, chaqueta oscura, rasgos definidos en plano grande") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("actor_appearance_input")
                    )

                    OutlinedTextField(
                        value = personality,
                        onValueChange = { personality = it },
                        label = { Text("Personalidad y papel en historias") },
                        placeholder = { Text("Ej. Valiente, serena, protectora y observadora") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = { showVoicePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Voz asignada: #${selectedVoice.number} ${selectedVoice.displayName}")
                    }

                    Button(
                        onClick = {
                            onSaveActor(name, visualStyle, appearance, personality, selectedVoiceId)
                            name = ""
                            appearance = ""
                            personality = ""
                        },
                        enabled = name.isNotBlank() && appearance.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("actors_save_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Guardar actor propio")
                    }
                }
            }

            Text("Tu elenco de Actores Propios", style = MaterialTheme.typography.titleLarge)
            when (actorsState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> FriendlyNoticeCard(message = actorsState.message, isError = true)
                is UiState.Success -> {
                    if (actorsState.data.isEmpty()) {
                        Text(
                            text = "Todavía no creaste actores propios. Añade uno arriba y quedará guardado en tu cuenta.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        actorsState.data.forEach { actor ->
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
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(actor.name, style = MaterialTheme.typography.titleMedium)
                                        val styleLabel = if (actor.visualStyle == "anime_adulto") {
                                            "Anime adulto real"
                                        } else {
                                            "Humano realista grande"
                                        }
                                        Text(
                                            text = "$styleLabel · Voz: ${actor.voiceName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = actor.appearancePrompt,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (actor.personality.isNotBlank()) {
                                            Text(
                                                text = "Personalidad: ${actor.personality}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteActor(actor.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Eliminar actor",
                                            modifier = Modifier.size(22.dp)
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
