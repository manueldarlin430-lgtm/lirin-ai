package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.core.NetworkStatus
import com.example.ui.theme.LocalLirinColors

@Composable
fun NetworkAndSaverBadge(
    networkStatus: NetworkStatus,
    dataSaverActive: Boolean,
    modifier: Modifier = Modifier
) {
    val extra = LocalLirinColors.current
    val (bg, fg, icon, text) = when {
        !networkStatus.isOnline -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.CloudOff,
            "Sin conexión"
        )
        dataSaverActive -> Quad(
            extra.successContainer,
            extra.success,
            Icons.Rounded.DataSaverOn,
            "${networkStatus.labelSpanish} · Ahorro activo"
        )
        else -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.Wifi,
            "${networkStatus.labelSpanish} · Calidad completa"
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = fg
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun FriendlyNoticeCard(
    message: String,
    isError: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val container = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val content = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.Info,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = content,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text("Cerrar", color = content)
                }
            }
        }
    }
}

@Composable
fun FormattedAiText(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val lines = text.lines()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> Spacer(modifier = Modifier.size(2.dp))
                trimmed.startsWith("### ") -> Text(
                    text = trimmed.removePrefix("### "),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                trimmed.startsWith("## ") -> Text(
                    text = trimmed.removePrefix("## "),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                trimmed.startsWith("# ") -> Text(
                    text = trimmed.removePrefix("# "),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("•", style = MaterialTheme.typography.bodyLarge, color = color)
                        InlineStyledText(trimmed.drop(2), color)
                    }
                }
                else -> InlineStyledText(trimmed, color)
            }
        }
    }
}

@Composable
private fun InlineStyledText(
    line: String,
    color: androidx.compose.ui.graphics.Color
) {
    val annotated = buildAnnotatedString {
        var idx = 0
        while (idx < line.length) {
            val startBold = line.indexOf("**", idx)
            if (startBold == -1) {
                append(line.substring(idx))
                break
            }
            if (startBold > idx) {
                append(line.substring(idx, startBold))
            }
            val endBold = line.indexOf("**", startBold + 2)
            if (endBold == -1) {
                append(line.substring(startBold))
                break
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(line.substring(startBold + 2, endBold))
            }
            idx = endBold + 2
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = color
    )
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Privacidad y Seguridad en LIRIN AI",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "• Tus datos son solo tuyos: todas las conversaciones, notas de estudio, videos y audios se guardan bajo tu UID privado en Firestore y las reglas de seguridad bloquean cualquier acceso de terceros.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Sin venta de datos ni rastreo publicitario: LIRIN AI es gratuita y no incluye anuncios, muros de pago ni venta de información personal.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Permisos mínimos: el micrófono solo se solicita cuando activas Voz en vivo o Dictado, y la galería usa el selector nativo de Android sin permisos amplios de almacenamiento.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Control total: puedes exportar toda tu información o eliminar tus datos y tu cuenta en cualquier momento desde Perfil.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido")
            }
        }
    )
}
