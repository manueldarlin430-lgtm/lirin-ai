package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun friendlySpanishAiError(e: Throwable): String {
    val msg = e.message.orEmpty()
    val lower = msg.lowercase()
    return when {
        "quota" in lower || "resource_exhausted" in lower || "resource exhausted" in lower || "429" in lower ->
            "Se alcanzó la cuota gratuita disponible de este servicio en este momento. Espera un minuto o intenta más tarde."
        "app check" in lower || "403" in lower ->
            "No se pudo verificar la sesión segura de Firebase App Check (HTTP 403). Reintenta desde la app instalada."
        "billing" in lower || "blaze" in lower ->
            "Esta función visual en la nube requiere tener habilitada facturación Blaze en el proyecto Firebase o alcanzó su límite gratuito."
        "unavailable" in lower || "503" in lower || "overloaded" in lower || "high demand" in lower ->
            "El servicio está con alta demanda temporal. Intenta de nuevo en unos segundos."
        "network" in lower || "unable to resolve host" in lower || "connect" in lower ->
            "No hay conexión estable a internet. Puedes guardar tu borrador y enviarlo luego."
        else -> msg.ifBlank { "Ocurrió un error inesperado al procesar tu solicitud." }
    }
}

fun friendlySpanishFirestoreError(e: Throwable): String {
    val root = generateSequence(e) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    val msg = (root?.message ?: e.message).orEmpty().lowercase()
    return when {
        "quota" in msg ->
            "Se alcanzó la cuota diaria gratuita de Firestore. La cuota se restablecerá mañana."
        "permission_denied" in msg || "insufficient permissions" in msg ->
            "No tienes permiso para acceder a este recurso o tu sesión expiró. Vuelve a iniciar sesión."
        "unavailable" in msg || "offline" in msg ->
            "Sin conexión con la nube. Los cambios locales se sincronizarán al volver a conectarte."
        else -> "No se pudo sincronizar con la nube en este momento."
    }
}
