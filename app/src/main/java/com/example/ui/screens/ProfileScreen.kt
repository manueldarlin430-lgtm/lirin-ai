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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.core.DataSaverSettings
import com.example.core.MediaUtils
import com.example.core.NetworkStatus
import com.example.core.formatBytesSpanish
import com.example.data.UserProfile
import com.example.ui.components.FriendlyNoticeCard
import com.example.ui.components.PrivacyPolicyDialog
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profile: UserProfile?,
    userEmail: String?,
    networkStatus: NetworkStatus,
    settings: DataSaverSettings,
    onSaveProfile: (name: String, tone: String) -> Unit,
    onSetDataSaverOnMobile: (Boolean) -> Unit,
    onSetForceDataSaver: (Boolean) -> Unit,
    onSetShortResponses: (Boolean) -> Unit,
    onSetWifiOnlyHeavy: (Boolean) -> Unit,
    onSetLargeText: (Boolean) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onExportData: ((File) -> Unit) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccountAndData: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var nameInput by rememberSaveable(profile?.displayName) {
        mutableStateOf(profile?.displayName ?: "Usuario LIRIN")
    }
    var selectedTone by rememberSaveable(profile?.preferredTone) {
        mutableStateOf(profile?.preferredTone ?: "cercano")
    }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var accountNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profile) {
        if (profile != null) {
            if (nameInput.isBlank()) nameInput = profile.displayName
            selectedTone = profile.preferredTone
        }
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("¿Eliminar todos tus datos y tu cuenta?") },
            text = {
                Text(
                    "Esta acción borrará permanentemente tu perfil, conversaciones, proyectos de video, audios, sesiones de estudio, caché local y tu cuenta en Firebase Auth."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccountAndData(
                            { accountNotice = "Cuenta y datos eliminados." },
                            { err -> accountNotice = err }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Eliminar todo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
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
            if (accountNotice != null) {
                FriendlyNoticeCard(
                    message = accountNotice!!,
                    onDismiss = { accountNotice = null }
                )
            }

            // Perfil editable
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Tu perfil en LIRIN AI", style = MaterialTheme.typography.titleLarge)
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = "Cuenta Google: $userEmail",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nombre visible") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )
                    Text("Tono preferido del asistente", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "cercano" to "Cercano",
                            "profesional" to "Profesional",
                            "academico" to "Académico",
                            "conciso" to "Conciso"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedTone == key,
                                onClick = { selectedTone = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Button(
                        onClick = { onSaveProfile(nameInput, selectedTone) },
                        enabled = nameInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_save_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Guardar cambios")
                    }
                }
            }

            // Panel de Ahorro de datos
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Ahorro de datos (${networkStatus.labelSpanish})", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Consumo estimado: ${formatBytesSpanish(settings.estimatedBytesUsed)} · Ahorro estimado: ${formatBytesSpanish(settings.estimatedBytesSaved)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    SettingToggleRow(
                        title = "Ahorro automático en redes móviles",
                        subtitle = "Comprime imágenes/video y prioriza modelos ligeros en datos celulares.",
                        checked = settings.dataSaverOnMobileDefault,
                        onCheckedChange = onSetDataSaverOnMobile
                    )
                    SettingToggleRow(
                        title = "Forzar ahorro de datos siempre",
                        subtitle = "Reduce consumo incluso cuando estás conectado a Wi-Fi.",
                        checked = settings.forceDataSaver,
                        onCheckedChange = onSetForceDataSaver
                    )
                    SettingToggleRow(
                        title = "Respuestas cortas",
                        subtitle = "Pide a Gemini respuestas breves y directas para ahorrar datos.",
                        checked = settings.shortResponses,
                        onCheckedChange = onSetShortResponses
                    )
                    SettingToggleRow(
                        title = "Generaciones pesadas solo con Wi-Fi",
                        subtitle = "Encola videos en red móvil hasta contar con Wi-Fi o confirmación.",
                        checked = settings.wifiOnlyHeavyDownloads,
                        onCheckedChange = onSetWifiOnlyHeavy
                    )
                }
            }

            // Accesibilidad y Apariencia
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Accesibilidad y tema", style = MaterialTheme.typography.titleLarge)
                    SettingToggleRow(
                        title = "Textos grandes",
                        subtitle = "Amplía el tamaño de lectura en toda la aplicación.",
                        checked = settings.largeTextEnabled,
                        onCheckedChange = onSetLargeText
                    )
                    Text("Apariencia", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("oscuro" to "Oscuro", "claro" to "Claro", "sistema" to "Sistema")
                            .forEach { (key, label) ->
                                FilterChip(
                                    selected = settings.themeMode == key,
                                    onClick = { onSetThemeMode(key) },
                                    label = { Text(label) }
                                )
                            }
                    }
                }
            }

            // Privacidad, Exportación y Cuenta
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Privacidad y control de cuenta", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Acceso seguro con Google Sign-In (Firebase Auth). Si necesitas correo/contraseña y recuperación adicional, se habilitan desde Firebase Console.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Rounded.PrivacyTip, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Privacidad y consentimiento")
                    }
                    OutlinedButton(
                        onClick = {
                            onExportData { file ->
                                MediaUtils.shareFile(
                                    context,
                                    file,
                                    "application/json",
                                    "Exportar mis datos de LIRIN AI"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_export_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Exportar todos mis datos")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Cerrar sesión")
                    }
                    Button(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_delete_account_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Borrar mis datos y cuenta")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
