package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.MediaUtils
import com.example.core.NetworkStatus
import com.example.core.VoicePlaybackState
import com.example.data.BrainConversation
import com.example.data.BrainMessage
import com.example.data.BrainMode
import com.example.data.UiState
import com.example.ui.BrainStreamState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.FriendlyNoticeCard
import java.util.Locale

@Composable
fun BrainScreen(
    conversationsState: UiState<List<BrainConversation>>,
    activeConversationId: String?,
    messagesState: UiState<List<BrainMessage>>,
    selectedMode: BrainMode,
    streamState: BrainStreamState,
    networkStatus: NetworkStatus,
    playbackState: VoicePlaybackState,
    onSelectMode: (BrainMode) -> Unit,
    onNewConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onSpeakAloud: (String) -> Unit,
    onStopSpeaking: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var inputText by rememberSaveable { mutableStateOf("") }
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(messages.size, streamState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    val launchDictation = {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-419")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla tu pregunta para LIRIN AI")
            }
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            voiceNotice = "Este dispositivo o emulador no tiene dictado por voz de Google instalado. Puedes escribir tu consulta o usar Voces."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchDictation()
        } else {
            voiceNotice = "Permiso de micrófono denegado. Puedes escribir directamente."
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Historial de conversaciones
            val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = activeConversationId == null,
                        onClick = onNewConversation,
                        label = { Text("Nueva charla") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("brain_new_chat_chip")
                    )
                }
                items(conversations, key = { it.id }) { conv ->
                    FilterChip(
                        selected = conv.id == activeConversationId,
                        onClick = { onSelectConversation(conv.id) },
                        label = { Text(conv.title.take(22)) },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteConversation(conv.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Eliminar conversación",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    )
                }
            }

            // Selector de modo de razonamiento
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(BrainMode.entries) { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.label) },
                        leadingIcon = if (mode == BrainMode.PROFUNDO) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier.testTag("brain_mode_${mode.key}")
                    )
                }
            }

            if (voiceNotice != null) {
                FriendlyNoticeCard(
                    message = voiceNotice!!,
                    onDismiss = { voiceNotice = null },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            if (copiedNotice) {
                FriendlyNoticeCard(
                    message = "Respuesta copiada al portapapeles.",
                    onDismiss = { copiedNotice = false },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Lista de mensajes
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty() && streamState is BrainStreamState.Idle) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Cerebro · ${selectedMode.label}",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = when (selectedMode) {
                                        BrainMode.PROFUNDO ->
                                            "Modo de razonamiento profundo activo (Pensamiento Alto). Ideal para problemas complejos, código, análisis o decisiones paso a paso."
                                        BrainMode.RAPIDO ->
                                            "Modo rápido y ahorro de datos: respuestas directas y compactas."
                                        BrainMode.GENERAL ->
                                            "Asistente integral con memoria de conversación guardada en tu cuenta."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Sugerencias rápidas:",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                listOf(
                                    "Organiza mi semana con metas realistas",
                                    "Explícame cómo funciona la inteligencia artificial paso a paso",
                                    "Ayúdame a redactar un correo claro y amable"
                                ).forEach { suggestion ->
                                    Surface(
                                        onClick = { onSendMessage(suggestion) },
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    ChatBubble(
                        isUser = isUser,
                        text = msg.text,
                        badge = if (isUser) {
                            if (msg.syncedFromDraft) "Enviado desde borrador" else null
                        } else {
                            msg.modelUsed.takeIf { it.isNotBlank() }
                        },
                        isPlayingAudio = playbackState.isPlaying,
                        onCopy = {
                            clipboard.setText(AnnotatedString(msg.text))
                            copiedNotice = true
                        },
                        onShare = { MediaUtils.shareText(context, "Respuesta de LIRIN AI", msg.text) },
                        onSpeak = { onSpeakAloud(msg.text) },
                        onStopSpeak = onStopSpeaking
                    )
                }

                when (val st = streamState) {
                    is BrainStreamState.Thinking -> {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Text(
                                        text = if (selectedMode == BrainMode.PROFUNDO) {
                                            "Analizando en profundidad..."
                                        } else {
                                            "Pensando respuesta..."
                                        },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                    is BrainStreamState.Streaming -> {
                        item {
                            ChatBubble(
                                isUser = false,
                                text = st.text,
                                badge = "Escribiendo...",
                                isPlayingAudio = false,
                                onCopy = {},
                                onShare = {},
                                onSpeak = {},
                                onStopSpeak = {}
                            )
                        }
                    }
                    is BrainStreamState.Error -> {
                        item {
                            FriendlyNoticeCard(message = st.message, isError = true)
                        }
                    }
                    is BrainStreamState.Idle -> Unit
                }
            }

            // Barra inferior de entrada
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) launchDictation()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.testTag("brain_dictation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Dictar pregunta por voz"
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                if (networkStatus.isOnline) "Escribe tu pregunta para LIRIN..."
                                else "Sin red: se guardará como borrador..."
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("brain_input_field")
                    )

                    Button(
                        onClick = {
                            val prompt = inputText.trim()
                            if (prompt.isNotEmpty()) {
                                inputText = ""
                                onSendMessage(prompt)
                            }
                        },
                        enabled = inputText.isNotBlank() &&
                            streamState !is BrainStreamState.Thinking &&
                            streamState !is BrainStreamState.Streaming,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("brain_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Enviar mensaje"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    isUser: Boolean,
    text: String,
    badge: String?,
    isPlayingAudio: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSpeak: () -> Unit,
    onStopSpeak: () -> Unit
) {
    val bg = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val fg = if (isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = bg),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!badge.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (isUser) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = fg
                    )
                } else {
                    FormattedAiText(text = text, color = fg)
                }

                if (!isUser && badge != "Escribiendo...") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copiar respuesta",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Compartir respuesta",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = if (isPlayingAudio) onStopSpeak else onSpeak) {
                            Icon(
                                imageVector = if (isPlayingAudio) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                contentDescription = if (isPlayingAudio) "Detener lectura" else "Escuchar en voz alta",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
