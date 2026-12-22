package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DataSaverSettings
import com.example.core.NetworkStatus
import com.example.core.OfflineDraft
import com.example.core.formatBytesSpanish
import com.example.data.AutomationCheckpoint
import com.example.data.AutomationRunStatus
import com.example.data.UserProfile
import com.example.data.VideoGenre
import com.example.ui.components.NetworkAndSaverBadge
import com.example.ui.theme.LocalLirinColors

private data class HomeModuleItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String,
    val highlight: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun HomeScreen(
    profile: UserProfile?,
    networkStatus: NetworkStatus,
    settings: DataSaverSettings,
    drafts: List<OfflineDraft>,
    conversationCount: Int,
    videoCount: Int,
    voiceCount: Int,
    studyCount: Int,
    actorCount: Int,
    storyCount: Int,
    automationCheckpoint: AutomationCheckpoint,
    onNavigateToAutomation: () -> Unit,
    onOpenVideoGenre: (VideoGenre) -> Unit,
    onNavigateToBrain: () -> Unit,
    onNavigateToVoices: () -> Unit,
    onNavigateToStudies: () -> Unit,
    onNavigateToStoryDev: () -> Unit,
    onNavigateToActors: () -> Unit,
    onNavigateToRegistry: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onOpenConnectionGuide: () -> Unit,
    onOpenFullListenCommand: () -> Unit,
    onSyncDraft: (OfflineDraft) -> Unit,
    onDeleteDraft: (String) -> Unit
) {
    val extra = LocalLirinColors.current
    val saverActive = settings.isDataSaverActive(networkStatus)
    val greetingName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "Manuel"
    val totalRegistry = videoCount + storyCount + voiceCount + conversationCount + studyCount

    val creativeCards = listOf(
        HomeModuleItem(
            title = "Video Automático",
            subtitle = "De 1 frase a video completo",
            icon = Icons.Rounded.MovieCreation,
            testTag = "home_card_auto_video",
            highlight = true
        ) { onOpenVideoGenre(VideoGenre.VIDEO_AUTOMATICO) },
        HomeModuleItem(
            title = "Anime",
            subtitle = "Adultos reales, nunca muñequitos",
            icon = Icons.Rounded.Theaters,
            testTag = "home_card_anime"
        ) { onOpenVideoGenre(VideoGenre.ANIME) },
        HomeModuleItem(
            title = "Manhwa Narrado",
            subtitle = "Paneles 9:16 con narración",
            icon = Icons.Rounded.Book,
            testTag = "home_card_manhwa"
        ) { onOpenVideoGenre(VideoGenre.MANHWA_NARRADO) },
        HomeModuleItem(
            title = "Series",
            subtitle = "Capítulos con tu elenco",
            icon = Icons.Rounded.LiveTv,
            testTag = "home_card_series"
        ) { onOpenVideoGenre(VideoGenre.SERIES) },
        HomeModuleItem(
            title = "Cine",
            subtitle = "Actores grandes y música",
            icon = Icons.Rounded.Movie,
            testTag = "home_card_cine"
        ) { onOpenVideoGenre(VideoGenre.CINE) },
        HomeModuleItem(
            title = "Comedia",
            subtitle = "Historias alegres y ágiles",
            icon = Icons.Rounded.TheaterComedy,
            testTag = "home_card_comedia"
        ) { onOpenVideoGenre(VideoGenre.COMEDIA) },
        HomeModuleItem(
            title = "Música",
            subtitle = "Relatos y fondo armónico",
            icon = Icons.Rounded.MusicNote,
            testTag = "home_card_musica"
        ) { onOpenVideoGenre(VideoGenre.MUSICA) },
        HomeModuleItem(
            title = "Cocina",
            subtitle = "Recetas guiadas con voz",
            icon = Icons.Rounded.Restaurant,
            testTag = "home_card_cocina"
        ) { onOpenVideoGenre(VideoGenre.COCINA) },
        HomeModuleItem(
            title = "Niños",
            subtitle = "Cuentos cálidos y seguros",
            icon = Icons.Rounded.ChildCare,
            testTag = "home_card_ninos"
        ) { onOpenVideoGenre(VideoGenre.NINOS) },
        HomeModuleItem(
            title = "Documentales",
            subtitle = "Datos reales de internet",
            icon = Icons.Rounded.Public,
            testTag = "home_card_documentales"
        ) { onOpenVideoGenre(VideoGenre.DOCUMENTALES) },
        HomeModuleItem(
            title = "Historias Bíblicas",
            subtitle = "Relatos reverentes y épicos",
            icon = Icons.Rounded.MenuBook,
            testTag = "home_card_biblicas"
        ) { onOpenVideoGenre(VideoGenre.HISTORIAS_BIBLICAS) },
        HomeModuleItem(
            title = "Oración",
            subtitle = "1 voz agradable sincronizada",
            icon = Icons.Rounded.Favorite,
            testTag = "home_card_oracion"
        ) { onOpenVideoGenre(VideoGenre.ORACION) },
        HomeModuleItem(
            title = "Desarrollador de Historias",
            subtitle = "$storyCount guiones y capítulos",
            icon = Icons.Rounded.AutoStories,
            testTag = "home_card_stories",
            highlight = true,
            onClick = onNavigateToStoryDev
        ),
        HomeModuleItem(
            title = "Actores Propios",
            subtitle = "$actorCount personajes adultos",
            icon = Icons.Rounded.Groups,
            testTag = "home_card_actors",
            onClick = onNavigateToActors
        ),
        HomeModuleItem(
            title = "Registro",
            subtitle = "$totalRegistry creaciones guardadas",
            icon = Icons.Rounded.FolderSpecial,
            testTag = "home_card_registry",
            highlight = true,
            onClick = onNavigateToRegistry
        ),
        HomeModuleItem(
            title = "Voz y Elenco",
            subtitle = "30 voces · $voiceCount audios",
            icon = Icons.Rounded.GraphicEq,
            testTag = "home_card_voices",
            highlight = true,
            onClick = onNavigateToVoices
        ),
        HomeModuleItem(
            title = "Cerebro (Internet)",
            subtitle = "$conversationCount chats · Web real",
            icon = Icons.Rounded.Psychology,
            testTag = "home_card_brain",
            onClick = onNavigateToBrain
        ),
        HomeModuleItem(
            title = "Estudios",
            subtitle = "$studyCount temas y tutor",
            icon = Icons.Rounded.School,
            testTag = "home_card_studies",
            onClick = onNavigateToStudies
        )
    )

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
            // Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_lirin),
                    contentDescription = "Banner de LIRIN AI",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.2f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NetworkAndSaverBadge(
                        networkStatus = networkStatus,
                        dataSaverActive = saverActive
                    )
                    Text(
                        text = "¡Hola, $greetingName! Bienvenido a LIRIN",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Conectada a internet real con Gemini y búsqueda web gratuita, sin pagar nada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Botones rápidos: Escuchar completo + Probar Internet Real / Guía
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenFullListenCommand,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("home_full_listen_button")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Escuchar completo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenConnectionGuide,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("home_internet_guide_button")
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Internet real", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Módulo propio destacado: Sistema de Automatización Completo (3A)
            val autoBadge = when (automationCheckpoint.status) {
                AutomationRunStatus.RUNNING -> "En marcha · Paso ${automationCheckpoint.currentStepIndex}/11"
                AutomationRunStatus.PAUSED_OFFLINE,
                AutomationRunStatus.ERROR_RECOVERABLE -> "Pausado en Paso ${automationCheckpoint.currentStepIndex}/11 · Reanudar"
                AutomationRunStatus.NEEDS_DATA_APPROVAL -> "Esperando confirmar datos"
                AutomationRunStatus.AWAITING_FINAL_APPROVAL -> "Listo (${automationCheckpoint.qualityScore}/100) · Aprobar"
                AutomationRunStatus.APPROVED_COMPLETED -> "Último paquete aprobado (${automationCheckpoint.qualityScore}/100)"
                AutomationRunStatus.IDLE -> "1 orden → 11 pasos en cadena"
            }
            Card(
                onClick = onNavigateToAutomation,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_module_automation")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Sistema de Automatización Completo",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sistema de Automatización Completo",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Una orden: guion, reparto, escenas, voz, música, calidad 90+/100, Registro y paquete final.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = autoBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Text(
                            text = if (automationCheckpoint.runId.isBlank()) "Abrir módulo →" else "Ver avance →",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Tarjeta de Ahorro de datos móviles (sin Wi-Fi en casa)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DataSaverOn,
                        contentDescription = null,
                        tint = extra.success,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo Datos Móviles Ligeros", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Usado: ${formatBytesSpanish(settings.estimatedBytesUsed)} · Ahorrado: ${formatBytesSpanish(settings.estimatedBytesSaved)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = onNavigateToProfile) {
                        Text("Ajustes")
                    }
                }
            }

            Text(
                text = "Estudios y Mundos de LIRIN",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Cuadrícula completa de tarjetas grandes (2 por fila)
            creativeCards.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { item ->
                        LargeStudioCard(
                            item = item,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Borradores sin conexión
            if (drafts.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Borradores pendientes (${drafts.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        drafts.take(5).forEach { draft ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(draft.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            draft.prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSyncDraft(draft) },
                                        enabled = networkStatus.isOnline
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = "Enviar borrador")
                                    }
                                    IconButton(onClick = { onDeleteDraft(draft.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Borrar borrador")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compromiso 100% gratuito
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("100% gratis, privada y honesta", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Sin botones de pago ni cobros ocultos. Si un servicio en la nube alcanza su cuota gratuita, LIRIN usa la mejor alternativa local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Rounded.Person, contentDescription = "Perfil y Seguridad")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LargeStudioCard(
    item: HomeModuleItem,
    modifier: Modifier = Modifier
) {
    val container = if (item.highlight) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (item.highlight) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        onClick = item.onClick,
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .height(118.dp)
            .testTag(item.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.title,
                tint = if (item.highlight) content else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = content.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
