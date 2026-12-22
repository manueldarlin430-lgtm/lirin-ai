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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    isOwnerLockConfigured: Boolean,
    onSetOwnerPasscode: (String) -> Result<Unit>,
    onRemoveOwnerPasscode: () -> Unit,
    onOpenConnectionGuide: () -> Unit,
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
        mutableStateOf(profile?.displayName ?: "Manuel")
    }
    var selectedTone by rememberSaveable(profile?.preferredTone) {
        mutableStateOf(profile?.preferredTone ?: "cercano")
    }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPasscodeDialog by remember { mutableStateOf(false) }
    var newPasscode by rememberSaveable { mutableStateOf("") }
    var confirmPasscode by rememberSaveable { mutableStateOf("") }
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

    if (showPasscodeDialog) {
        AlertDialog(
            onDismissRequest = { showPasscodeDialog = false },
            title = { Text(if (isOwnerLockConfigured) "Cambiar contraseña exclusiva" else "Crear contraseña exclusiva") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Solo protege el acceso a LIRIN AI en este teléfono mediante cifrado PBKDF2 local. Nunca guarda contraseñas de tus cuentas Google.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newPasscode,
                        onValueChange = { newPasscode = it },
                        label = { Text("Contraseña exclusiva (mín. 6 caracteres)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPasscode,
                        onValueChange = { confirmPasscode = it },
                        label = { Text("Repite tu contraseña") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPasscode.trim() != confirmPasscode.trim()) {
                            accountNotice = "Las dos contraseñas no coinciden."
                        } else {
                            onSetOwnerPasscode(newPasscode)
                                .onSuccess {
                                    newPasscode = ""
                                    confirmPasscode = ""
                                    showPasscodeDialog = false
                                    accountNotice = "Contraseña exclusiva guardada y cifrada en este teléfono."
                                }
                                .onFailure { err ->
                                    accountNotice = err.localizedMessage ?: "No se pudo guardar."
                                }
                        }
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showPasscodeDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("¿Eliminar todos tus datos y tu cuenta?") },
            text = {
                Text(
                    "Esta acción borrará permanentemente tu perfil, conversaciones, actores propios, historias, proyectos de video, audios, sesiones de estudio, caché local y tu cuenta en Firebase Auth."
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
                ) { Text("Eliminar todo") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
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
                FriendlyNoticeCard(message = accountNotice!!, onDismiss = { accountNotice = null })
            }

            // Perfil editable
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    Text("Tono preferido", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "cercano" to "Cercano",
                            "profesional" to "Profesional",
                            "academico" to "Académico",
                            "conciso" to "Conciso"
                        ).forEach { (key, label) ->
                            FilterChip(selected = selectedTone == key, onClick = { selectedTone = key }, label = { Text(label) })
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

            // Seguridad exclusiva del dueño
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Seguridad exclusiva (Solo tú entras)", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        text = if (isOwnerLockConfigured) {
                            "Contraseña exclusiva activa y cifrada en este teléfono. LIRIN nunca guarda contraseñas de tus cuentas externas."
                        } else {
                            "Activa una contraseña exclusiva para que nadie más abra LIRIN AI desde tu teléfono."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showPasscodeDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isOwnerLockConfigured) "Cambiar clave" else "Crear clave exclusiva")
                        }
                        if (isOwnerLockConfigured) {
                            OutlinedButton(
                                onClick = {
                                    onRemoveOwnerPasscode()
                                    accountNotice = "Contraseña exclusiva desactivada."
                                }
                            ) { Text("Quitar") }
                        }
                    }
                }
            }

            // Panel de Ahorro de datos móviles (sin Wi-Fi en casa)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ahorro de Datos Móviles (${networkStatus.labelSpanish})", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Consumo estimado: ${formatBytesSpanish(settings.estimatedBytesUsed)} · Ahorro estimado: ${formatBytesSpanish(settings.estimatedBytesSaved)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    SettingToggleRow(
                        title = "Ahorro automático en redes móviles",
                        subtitle = "Optimiza todo para datos celulares sin Wi-Fi (calidad ligera e imágenes reducidas).",
                        checked = settings.dataSaverOnMobileDefault,
                        onCheckedChange = onSetDataSaverOnMobile
                    )
                    SettingToggleRow(
                        title = "Forzar ahorro siempre",
                        subtitle = "Mantiene consumo mínimo en cualquier red.",
                        checked = settings.forceDataSaver,
                        onCheckedChange = onSetForceDataSaver
                    )
                    SettingToggleRow(
                        title = "Respuestas cortas",
                        subtitle = "Respuestas breves y directas para ahorrar datos.",
                        checked = settings.shortResponses,
                        onCheckedChange = onSetShortResponses
                    )
                    SettingToggleRow(
                        title = "Avisar antes de descargas grandes en datos móviles",
                        subtitle = "Muestra los MB estimados antes de generar videos con datos celulares.",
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Accesibilidad y tema", style = MaterialTheme.typography.titleLarge)
                    SettingToggleRow(
                        title = "Textos grandes",
                        subtitle = "Amplía la letra en toda la aplicación.",
                        checked = settings.largeTextEnabled,
                        onCheckedChange = onSetLargeText
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("oscuro" to "Oscuro", "claro" to "Claro", "sistema" to "Sistema").forEach { (key, label) ->
                            FilterChip(selected = settings.themeMode == key, onClick = { onSetThemeMode(key) }, label = { Text(label) })
                        }
                    }
                }
            }

            // Internet Real, Privacidad y Cuenta
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Conexión, Privacidad y Cuenta", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = onOpenConnectionGuide, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(Icons.Rounded.Language, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Internet Real y Guía Google AI Studio")
                    }
                    OutlinedButton(onClick = { showPrivacyDialog = true }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Icon(Icons.Rounded.PrivacyTip, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Privacidad y consentimiento")
                    }
                    OutlinedButton(
                        onClick = {
                            onExportData { file ->
                                MediaUtils.shareFile(context, file, "application/json", "Exportar mis datos de LIRIN AI")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_export_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Exportar todos mis datos")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_sign_out_button")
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
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_delete_account_button")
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
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
