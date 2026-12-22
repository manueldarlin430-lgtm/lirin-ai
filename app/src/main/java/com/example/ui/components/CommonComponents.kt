package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.FullListenState
import com.example.core.NetworkStatus
import com.example.core.OwnerPasscodeLock
import com.example.data.InternetCheckResult
import com.example.ui.InternetTestUiState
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
            "${networkStatus.labelSpanish} · Ahorro"
        )
        else -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.Wifi,
            "${networkStatus.labelSpanish} · Normal"
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = fg,
                modifier = Modifier.size(15.dp)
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
    color: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val urlRegex = remember { Regex("https?://[^\\s)]+") }
    val lines = text.lines()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            val urlMatch = urlRegex.find(trimmed)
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
                urlMatch != null -> {
                    val url = urlMatch.value
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: Exception) {
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = "Abrir fuente",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = trimmed.removePrefix("• ").removePrefix("- "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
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
    color: Color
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

/**
 * Diálogo de Escucha Completa sin Interrupciones:
 * Muestra exactamente lo que LIRIN entendió antes de ejecutar nada.
 */
@Composable
fun FullListenDialog(
    state: FullListenState,
    actionLabel: String,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onEditText: (String) -> Unit,
    onConfirmExecute: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartListening()
    }

    AlertDialog(
        onDismissRequest = {
            onStopListening()
            onDismiss()
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Escuchar completo antes de actuar")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = state.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.isListening) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state.errorMessage != null) {
                    FriendlyNoticeCard(message = state.errorMessage, isError = true)
                }
                OutlinedTextField(
                    value = state.fullPreviewText,
                    onValueChange = onEditText,
                    label = { Text("Esto es lo que entendí (editable):") },
                    placeholder = { Text("Habla o escribe aquí tu petición completa...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("full_listen_preview_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!state.isListening) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onStartListening()
                                else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.fullPreviewText.isBlank()) "Hablar ahora" else "Seguir dictando")
                        }
                    } else {
                        Button(
                            onClick = onStopListening,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pausar mic")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalTxt = state.fullPreviewText.trim()
                    if (finalTxt.isNotEmpty()) {
                        onStopListening()
                        onConfirmExecute(finalTxt)
                    }
                },
                enabled = state.fullPreviewText.isNotBlank()
            ) {
                Text(actionLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onStopListening()
                    onDismiss()
                }
            ) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Centro de Conexión Real a Internet + Guía transparente de Gemini / Google AI Studio.
 */
@Composable
fun ConnectionAndGuideDialog(
    networkStatus: NetworkStatus,
    testState: InternetTestUiState,
    onRunConnectionTest: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extra = LocalLirinColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Internet Real y Gemini AI")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = extra.successContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No necesitas pegar claves a mano",
                            style = MaterialTheme.typography.titleSmall,
                            color = extra.success
                        )
                        Text(
                            text = "LIRIN AI ya está conectada a Gemini con Firebase AI Logic, App Check y Búsqueda de Google en tiempo real (${networkStatus.labelSpanish}).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Button(
                    onClick = onRunConnectionTest,
                    enabled = networkStatus.isOnline && testState !is InternetTestUiState.Testing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testState is InternetTestUiState.Testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Consultando internet en vivo...")
                    } else {
                        Icon(Icons.Rounded.Language, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Probar internet y noticias hoy")
                    }
                }

                when (testState) {
                    is InternetTestUiState.Success -> {
                        val res: InternetCheckResult = testState.result
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Respuesta real (${res.dateLabel}):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(res.summary, style = MaterialTheme.typography.bodySmall)
                                if (res.sources.isNotEmpty()) {
                                    Text("Fuentes encontradas:", style = MaterialTheme.typography.labelSmall)
                                    res.sources.forEach { src ->
                                        Text(
                                            text = "• ${src.title.ifBlank { src.domain }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable {
                                                try {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url)))
                                                } catch (_: Exception) {
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is InternetTestUiState.Error -> {
                        FriendlyNoticeCard(message = testState.message, isError = true)
                    }
                    else -> Unit
                }

                Text(
                    text = "Guía paso a paso sobre Google AI Studio (opcional / referencia):",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "1. En esta app ya no hace falta pegar ninguna API key manualmente: la conexión gratuita y segura se gestiona con Firebase App Check.\n" +
                        "2. Si algún servicio visual (como generar imágenes de cine en la nube) alcanza el límite gratuito, te avisamos con claridad y activamos la alternativa gratuita local.\n" +
                        "3. Si alguna vez deseas consultar tu cuenta gratuita en Google AI Studio, puedes entrar a aistudio.google.com con tu cuenta Google; LIRIN nunca te pedirá pegar secretos ni guardará contraseñas de tus cuentas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo")
            }
        }
    )
}

/**
 * Pantalla de bloqueo exclusivo del dueño (contraseña cifrada con PBKDF2 en este teléfono).
 */
@Composable
fun OwnerLockGateScreen(
    isLockConfigured: Boolean,
    userEmail: String?,
    lock: OwnerPasscodeLock,
    onUnlocked: () -> Unit,
    onSkipFirstSetup: () -> Unit,
    onSignOutForRecovery: () -> Unit
) {
    var passcodeInput by rememberSaveable { mutableStateOf("") }
    var confirmInput by rememberSaveable { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Acceso exclusivo",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isLockConfigured) "Acceso exclusivo a LIRIN AI" else "Protege tu LIRIN AI",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Text(
                    text = if (isLockConfigured) {
                        "Solo tú puedes entrar. Escribe tu contraseña exclusiva de este teléfono para desbloquear tu espacio."
                    } else {
                        "Crea una contraseña exclusiva para que solo tú entres a LIRIN AI en este teléfono. Se guarda cifrada (PBKDF2) solo aquí; LIRIN nunca guarda contraseñas de tus cuentas Google ni de otros sitios."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (errorMsg != null) {
                    FriendlyNoticeCard(message = errorMsg!!, isError = true)
                }

                OutlinedTextField(
                    value = passcodeInput,
                    onValueChange = {
                        passcodeInput = it
                        errorMsg = null
                    },
                    label = {
                        Text(if (isLockConfigured) "Tu contraseña exclusiva" else "Nueva contraseña exclusiva (mín. 6 caracteres)")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_lock_passcode_input")
                )

                if (!isLockConfigured) {
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = {
                            confirmInput = it
                            errorMsg = null
                        },
                        label = { Text("Repite tu contraseña exclusiva") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Button(
                    onClick = {
                        if (isLockConfigured) {
                            when (val res = lock.verifyPasscode(passcodeInput)) {
                                is OwnerPasscodeLock.VerificationResult.Success -> {
                                    passcodeInput = ""
                                    onUnlocked()
                                }
                                is OwnerPasscodeLock.VerificationResult.WrongPasscode -> {
                                    errorMsg = "Contraseña incorrecta. Te quedan ${res.attemptsLeft} intentos antes de la pausa de seguridad."
                                }
                                is OwnerPasscodeLock.VerificationResult.LockedOut -> {
                                    errorMsg = "Demasiados intentos. Espera ${res.secondsRemaining} segundos e intenta de nuevo."
                                }
                                is OwnerPasscodeLock.VerificationResult.NotConfigured -> onUnlocked()
                            }
                        } else {
                            if (passcodeInput.trim() != confirmInput.trim()) {
                                errorMsg = "Las dos contraseñas no coinciden."
                            } else {
                                lock.setExclusivePasscode(passcodeInput)
                                    .onSuccess {
                                        passcodeInput = ""
                                        confirmInput = ""
                                        onUnlocked()
                                    }
                                    .onFailure { err ->
                                        errorMsg = err.localizedMessage ?: "Contraseña inválida."
                                    }
                            }
                        }
                    },
                    enabled = passcodeInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("owner_lock_submit_button")
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isLockConfigured) "Desbloquear LIRIN AI" else "Guardar clave exclusiva y entrar")
                }

                if (!isLockConfigured) {
                    OutlinedButton(
                        onClick = onSkipFirstSetup,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Configurar más tarde en Perfil")
                    }
                } else {
                    TextButton(
                        onClick = onSignOutForRecovery,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Cambiar cuenta o restablecer con Google Sign-In")
                    }
                }
            }
        }
    }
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
                    "• Acceso exclusivo protegido: tu cuenta usa Google Sign-In y puedes activar la contraseña exclusiva local cifrada con PBKDF2. LIRIN jamás guarda contraseñas de tus cuentas externas.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Tus datos son solo tuyos: todas tus historias, actores, videos, voces y conversaciones se guardan bajo tu UID privado en Firestore.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Sin pagos ocultos ni venta de datos: LIRIN AI es 100% gratuita, sin muros de pago ni rastreo publicitario.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "• Permisos mínimos: el micrófono solo se solicita al activar Voz en vivo, Dictado o Escucha completa; fotos y videos usan el selector nativo de Android.",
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
