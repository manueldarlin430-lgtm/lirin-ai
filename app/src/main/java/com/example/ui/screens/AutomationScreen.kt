package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.MediaController
import android.widget.VideoView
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.AUTOMATION_STEP_TITLES
import com.example.core.MediaUtils
import com.example.core.NetworkStatus
import com.example.data.AutomationCheckpoint
import com.example.data.AutomationRunStatus
import com.example.data.VideoGenre
import com.example.ui.components.FriendlyNoticeCard
import com.example.ui.theme.LocalLirinColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    checkpoint: AutomationCheckpoint,
    networkStatus: NetworkStatus,
    dataSaverActive: Boolean,
    onStartOrder: (String) -> Unit,
    onConfirmMobileData: () -> Unit,
    onResumeRun: () -> Unit,
    onApproveAndDownload: () -> Unit,
    onMarkPublishedApproved: () -> Unit,
    onResetRun: () -> Unit,
    onOpenRegistry: () -> Unit,
    onOpenFullListen: (onApplyText: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val extra = LocalLirinColors.current
    var orderText by rememberSaveable { mutableStateOf(checkpoint.orderPrompt) }
    var copiedNotice by remember { mutableStateOf(false) }

    LaunchedEffect(checkpoint.runId, checkpoint.orderPrompt) {
        if (checkpoint.orderPrompt.isNotBlank() && orderText.isBlank()) {
            orderText = checkpoint.orderPrompt
        }
    }

    val isRunning = checkpoint.status == AutomationRunStatus.RUNNING
    val isPausedOrError = checkpoint.status == AutomationRunStatus.PAUSED_OFFLINE ||
        checkpoint.status == AutomationRunStatus.ERROR_RECOVERABLE
    val needsDataConfirm = checkpoint.status == AutomationRunStatus.NEEDS_DATA_APPROVAL
    val isFinishedAwaiting = checkpoint.status == AutomationRunStatus.AWAITING_FINAL_APPROVAL ||
        checkpoint.status == AutomationRunStatus.APPROVED_COMPLETED

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Encabezado del módulo de Automatización Completa
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Automatización completa",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Automatización Completa",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Una sola orden y LIRIN hace los 11 pasos en cadena: guion, reparto, escenas, voz, subtítulos, música, QA 90+/100, Registro y paquete final.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DataSaverOn,
                                contentDescription = null,
                                tint = extra.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (dataSaverActive) {
                                    "Modo Datos Ligeros activo · 100% gratis · Solo pide aprobación antes de descargar o compartir."
                                } else {
                                    "100% gratis · Avance guardado en el teléfono paso a paso."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 2. Tarjeta de orden única
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Tu orden única para LIRIN",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    OutlinedTextField(
                        value = orderText,
                        onValueChange = { orderText = it },
                        enabled = !isRunning,
                        minLines = 3,
                        maxLines = 5,
                        label = { Text("Describe qué historia, video o tema completo quieres") },
                        placeholder = {
                            Text("Ej: Crea un video anime de dos hermanos adultos reencontrándose bajo la lluvia en formato 16:9 con música suave...")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("automation_order_input")
                    )

                    if (checkpoint.status == AutomationRunStatus.IDLE) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val quickIdeas = listOf(
                                "Documental corto de datos actuales del océano con voz cálida" to "Documental",
                                "Oración serena de gratitud y paz en formato 9:16" to "Oración",
                                "Historia anime de adultos enfrentando un misterio antiguo" to "Anime"
                            )
                            quickIdeas.forEach { (idea, label) ->
                                AssistChip(
                                    onClick = { orderText = idea },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenFullListen { spoken -> orderText = spoken } },
                            enabled = !isRunning,
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("automation_listen_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Dictar orden completa")
                            Spacer(Modifier.width(6.dp))
                            Text("Dictar")
                        }

                        Button(
                            onClick = { onStartOrder(orderText) },
                            enabled = orderText.isNotBlank() && !isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("automation_start_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (checkpoint.runId.isBlank()) "Iniciar Automatización" else "Nueva orden",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. Aviso de datos móviles antes de iniciar trabajo pesado
            if (needsDataConfirm) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Confirmación de datos móviles",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Estás en red móvil sin Wi-Fi. Consumo estimado para los 11 pasos: ${checkpoint.estimatedMobileMb} (comprimido y ligero). ¿Aprobar uso de datos para comenzar?",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onConfirmMobileData,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("automation_approve_data_button")
                            ) {
                                Text("Aprobar y comenzar")
                            }
                            OutlinedButton(
                                onClick = onResetRun,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Cancelar")
                            }
                        }
                    }
                }
            }

            // 4. Banner de pausa offline o error recuperable con reanudación exacta
            if (isPausedOrError) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = "Pausado con avance guardado",
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Avance guardado en Paso ${checkpoint.currentStepIndex.coerceAtLeast(1)}/11",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = checkpoint.errorMessage.ifBlank { checkpoint.stepDetail },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onResumeRun,
                                enabled = networkStatus.isOnline || checkpoint.currentStepIndex >= 3,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("automation_resume_button")
                            ) {
                                Icon(Icons.Rounded.PlayCircle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Continuar donde iba")
                            }
                            OutlinedButton(
                                onClick = onResetRun,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reiniciar")
                            }
                        }
                    }
                }
            }

            // 5. Checklist de los 11 pasos en orden
            if (checkpoint.runId.isNotBlank()) {
                val activeStep = checkpoint.currentStepIndex.coerceIn(0, 11)
                val progressFraction = if (isFinishedAwaiting) 1f else (activeStep / 11f).coerceIn(0.05f, 1f)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cadena de 11 pasos",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = if (isFinishedAwaiting) extra.successContainer else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (isFinishedAwaiting) "11/11 Listo" else "Paso $activeStep/11",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isFinishedAwaiting) extra.success else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (checkpoint.stepDetail.isNotBlank()) {
                            Text(
                                text = checkpoint.stepDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (checkpoint.noticeMessage.isNotBlank()) {
                            FriendlyNoticeCard(message = checkpoint.noticeMessage)
                        }

                        HorizontalDivider()

                        AUTOMATION_STEP_TITLES.forEachIndexed { idx, title ->
                            val stepNumber = idx + 1
                            val isDone = isFinishedAwaiting || stepNumber < activeStep
                            val isCurrent = !isFinishedAwaiting && stepNumber == activeStep && isRunning

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                when {
                                    isDone -> Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Completado",
                                        tint = extra.success,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    isCurrent -> CircularProgressIndicator(
                                        strokeWidth = 2.4.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Rounded.HourglassEmpty,
                                        contentDescription = "Pendiente",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "$stepNumber. $title",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        isDone -> MaterialTheme.colorScheme.onSurface
                                        isCurrent -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Resumen entendido + Reparto y voz
            if (checkpoint.understoodSummary.isNotBlank()) {
                val genreTitle = VideoGenre.fromKey(checkpoint.genreKey).title
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Lo que LIRIN entendió y planificó",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(checkpoint.understoodSummary, style = MaterialTheme.typography.bodyMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOfNotNull(
                                "Mundo: $genreTitle",
                                "Formato: ${checkpoint.aspectRatio}",
                                "Voz: ${checkpoint.voiceName}",
                                if (checkpoint.prayerMode) "Oración unificada" else null
                            ).forEach { badge ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        if (checkpoint.charactersUsed.isNotEmpty()) {
                            Text(
                                text = "Personajes / elenco: ${checkpoint.charactersUsed.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 7. Control de calidad /100 y reparación por escena
            if (checkpoint.qualityScore > 0 || checkpoint.sceneFilePaths.isNotEmpty()) {
                val qaPassed = checkpoint.qualityScore >= 90
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (qaPassed) Icons.Rounded.Verified else Icons.Rounded.AutoFixHigh,
                                    contentDescription = "Control de calidad",
                                    tint = if (qaPassed) extra.success else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Control de Calidad",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (checkpoint.qualityScore > 0) {
                                Surface(
                                    color = if (qaPassed) extra.successContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "${checkpoint.qualityScore}/100 · ${if (qaPassed) "APROBADO" else "REVISADO"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (qaPassed) extra.success else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (checkpoint.repairedScenesCount > 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Reparación selectiva: LIRIN rehízo ${checkpoint.repairedScenesCount} escena(s) que bajaron de 90 sin reiniciar el resto del video.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (checkpoint.qualityNotes.isNotBlank()) {
                            Text(
                                text = checkpoint.qualityNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        checkpoint.sceneFilePaths.forEachIndexed { idx, path ->
                            val bmp = remember(path) { MediaUtils.loadBitmapFromPath(path) }
                            val sc = checkpoint.sceneScores.getOrNull(idx)
                            val fb = checkpoint.sceneFeedback.getOrNull(idx).orEmpty()
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Escena ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(72.dp, 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Escena ${idx + 1}${if (sc != null) " · $sc/100" else ""}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = fb.ifBlank { checkpoint.sceneCaptions.getOrNull(idx).orEmpty() },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8. Candado de voz + Video final + Paquete listo para publicar + Aprobación final
            if (isFinishedAwaiting || checkpoint.voiceLockReason.isNotBlank()) {
                val mp4File = checkpoint.mp4Path.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                val lockOpen = checkpoint.voiceLockPassed && mp4File != null

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Candado de voz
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
                                    text = checkpoint.voiceLockReason.ifBlank { "Verificando candado de voz..." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (lockOpen) extra.success else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }

                        if (mp4File != null) {
                            val ratio = if (checkpoint.aspectRatio == "9:16") 9f / 16f else 16f / 9f
                            key(mp4File.absolutePath) {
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
                        }

                        if (checkpoint.publishTitle.isNotBlank()) {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Paquete listo para publicar",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = {
                                        val fullCopy = buildString {
                                            appendLine(checkpoint.publishTitle)
                                            appendLine()
                                            appendLine(checkpoint.publishDescription)
                                            appendLine()
                                            append(checkpoint.publishHashtags.joinToString(" "))
                                        }
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Paquete LIRIN", fullCopy))
                                        copiedNotice = true
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar paquete", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (copiedNotice) "Copiado" else "Copiar todo")
                                }
                            }

                            Text(
                                text = checkpoint.publishTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = checkpoint.publishDescription,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (checkpoint.publishHashtags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    checkpoint.publishHashtags.forEach { tag ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isFinishedAwaiting) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Tu video ya se guardó automáticamente en Registro. LIRIN espera tu aprobación final antes de guardar en Descargas o compartirlo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onApproveAndDownload,
                                    enabled = lockOpen,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("automation_approve_download_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Aprobar y Descargar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (mp4File != null && lockOpen) {
                                            MediaUtils.shareFile(
                                                context = context,
                                                file = mp4File,
                                                mimeType = "video/mp4",
                                                chooserTitle = "Publicar / Compartir: ${checkpoint.publishTitle}"
                                            )
                                            onMarkPublishedApproved()
                                        }
                                    },
                                    enabled = lockOpen,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("automation_approve_share_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Publicar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenRegistry,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.FolderSpecial, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ver en Registro")
                                }
                                TextButton(
                                    onClick = {
                                        orderText = ""
                                        onResetRun()
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Limpiar y nueva orden")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
