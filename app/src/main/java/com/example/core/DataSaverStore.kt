package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

private val Context.lirinDataStore by preferencesDataStore(name = "lirin_preferences")

data class DataSaverSettings(
    val dataSaverOnMobileDefault: Boolean = true,
    val forceDataSaver: Boolean = false,
    val shortResponses: Boolean = false,
    val wifiOnlyHeavyDownloads: Boolean = true,
    val largeTextEnabled: Boolean = false,
    val themeMode: String = "oscuro",
    val estimatedBytesUsed: Long = 0L,
    val estimatedBytesSaved: Long = 0L
) {
    fun isDataSaverActive(networkStatus: NetworkStatus): Boolean {
        return forceDataSaver || (dataSaverOnMobileDefault && networkStatus.isMetered)
    }
}

data class OfflineDraft(
    val id: String,
    val kind: String, // "chat" | "study" | "video"
    val title: String,
    val prompt: String,
    val extra: String,
    val createdAtMillis: Long
)

class DataSaverStore(private val context: Context) {

    private object Keys {
        val DATA_SAVER_MOBILE = booleanPreferencesKey("data_saver_mobile_default")
        val FORCE_DATA_SAVER = booleanPreferencesKey("force_data_saver")
        val SHORT_RESPONSES = booleanPreferencesKey("short_responses")
        val WIFI_ONLY_HEAVY = booleanPreferencesKey("wifi_only_heavy")
        val LARGE_TEXT = booleanPreferencesKey("large_text_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BYTES_USED = longPreferencesKey("estimated_bytes_used")
        val BYTES_SAVED = longPreferencesKey("estimated_bytes_saved")
        val RESPONSE_CACHE_JSON = stringPreferencesKey("response_cache_json")
        val OFFLINE_DRAFTS_JSON = stringPreferencesKey("offline_drafts_json")
        val AUTOMATION_CHECKPOINT_JSON = stringPreferencesKey("automation_checkpoint_json")
    }

    val settingsFlow: Flow<DataSaverSettings> = context.lirinDataStore.data.map { prefs ->
        DataSaverSettings(
            dataSaverOnMobileDefault = prefs[Keys.DATA_SAVER_MOBILE] ?: true,
            forceDataSaver = prefs[Keys.FORCE_DATA_SAVER] ?: false,
            shortResponses = prefs[Keys.SHORT_RESPONSES] ?: false,
            wifiOnlyHeavyDownloads = prefs[Keys.WIFI_ONLY_HEAVY] ?: true,
            largeTextEnabled = prefs[Keys.LARGE_TEXT] ?: false,
            themeMode = prefs[Keys.THEME_MODE] ?: "oscuro",
            estimatedBytesUsed = prefs[Keys.BYTES_USED] ?: 0L,
            estimatedBytesSaved = prefs[Keys.BYTES_SAVED] ?: 0L
        )
    }

    val draftsFlow: Flow<List<OfflineDraft>> = context.lirinDataStore.data.map { prefs ->
        parseDrafts(prefs[Keys.OFFLINE_DRAFTS_JSON])
    }

    val automationCheckpointFlow: Flow<com.example.data.AutomationCheckpoint?> = context.lirinDataStore.data.map { prefs ->
        parseAutomationCheckpoint(prefs[Keys.AUTOMATION_CHECKPOINT_JSON])
    }

    suspend fun saveAutomationCheckpoint(cp: com.example.data.AutomationCheckpoint?) {
        context.lirinDataStore.edit { prefs ->
            if (cp == null) {
                prefs.remove(Keys.AUTOMATION_CHECKPOINT_JSON)
            } else {
                prefs[Keys.AUTOMATION_CHECKPOINT_JSON] = serializeAutomationCheckpoint(cp)
            }
        }
    }

    suspend fun clearAutomationCheckpoint() {
        context.lirinDataStore.edit { it.remove(Keys.AUTOMATION_CHECKPOINT_JSON) }
    }

    suspend fun setDataSaverOnMobile(enabled: Boolean) {
        context.lirinDataStore.edit { it[Keys.DATA_SAVER_MOBILE] = enabled }
    }

    suspend fun setForceDataSaver(enabled: Boolean) {
        context.lirinDataStore.edit { it[Keys.FORCE_DATA_SAVER] = enabled }
    }

    suspend fun setShortResponses(enabled: Boolean) {
        context.lirinDataStore.edit { it[Keys.SHORT_RESPONSES] = enabled }
    }

    suspend fun setWifiOnlyHeavyDownloads(enabled: Boolean) {
        context.lirinDataStore.edit { it[Keys.WIFI_ONLY_HEAVY] = enabled }
    }

    suspend fun setLargeTextEnabled(enabled: Boolean) {
        context.lirinDataStore.edit { it[Keys.LARGE_TEXT] = enabled }
    }

    suspend fun setThemeMode(mode: String) {
        context.lirinDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun recordDataTraffic(usedBytes: Long, savedBytes: Long) {
        context.lirinDataStore.edit { prefs ->
            val currentUsed = prefs[Keys.BYTES_USED] ?: 0L
            val currentSaved = prefs[Keys.BYTES_SAVED] ?: 0L
            prefs[Keys.BYTES_USED] = (currentUsed + usedBytes.coerceAtLeast(0L)).coerceAtMost(10_000_000_000L)
            prefs[Keys.BYTES_SAVED] = (currentSaved + savedBytes.coerceAtLeast(0L)).coerceAtMost(10_000_000_000L)
        }
    }

    suspend fun getCachedResponse(cacheKeyRaw: String): String? {
        val key = sha256(cacheKeyRaw)
        val raw = context.lirinDataStore.data.first()[Keys.RESPONSE_CACHE_JSON] ?: return null
        return try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optString("k") == key) {
                    return obj.optString("v").takeIf { it.isNotBlank() }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun putCachedResponse(cacheKeyRaw: String, responseText: String) {
        if (responseText.isBlank() || responseText.length > 10_000) return
        val key = sha256(cacheKeyRaw)
        context.lirinDataStore.edit { prefs ->
            val arr = try {
                JSONArray(prefs[Keys.RESPONSE_CACHE_JSON] ?: "[]")
            } catch (_: Exception) {
                JSONArray()
            }
            val next = JSONArray()
            next.put(JSONObject().put("k", key).put("v", responseText))
            var count = 1
            for (i in 0 until arr.length()) {
                if (count >= 30) break
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("k") != key) {
                    next.put(obj)
                    count++
                }
            }
            prefs[Keys.RESPONSE_CACHE_JSON] = next.toString()
        }
    }

    suspend fun addOfflineDraft(draft: OfflineDraft) {
        context.lirinDataStore.edit { prefs ->
            val list = parseDrafts(prefs[Keys.OFFLINE_DRAFTS_JSON]).toMutableList()
            list.add(0, draft)
            if (list.size > 40) {
                list.subList(40, list.size).clear()
            }
            prefs[Keys.OFFLINE_DRAFTS_JSON] = serializeDrafts(list)
        }
    }

    suspend fun removeOfflineDraft(draftId: String) {
        context.lirinDataStore.edit { prefs ->
            val list = parseDrafts(prefs[Keys.OFFLINE_DRAFTS_JSON]).filterNot { it.id == draftId }
            prefs[Keys.OFFLINE_DRAFTS_JSON] = serializeDrafts(list)
        }
    }

    suspend fun clearAllLocalData() {
        context.lirinDataStore.edit { it.clear() }
    }

    private fun parseDrafts(raw: String?): List<OfflineDraft> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        OfflineDraft(
                            id = obj.optString("id"),
                            kind = obj.optString("kind", "chat"),
                            title = obj.optString("title"),
                            prompt = obj.optString("prompt"),
                            extra = obj.optString("extra"),
                            createdAtMillis = obj.optLong("createdAtMillis", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeDrafts(list: List<OfflineDraft>): String {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("kind", d.kind)
                    .put("title", d.title)
                    .put("prompt", d.prompt)
                    .put("extra", d.extra)
                    .put("createdAtMillis", d.createdAtMillis)
            )
        }
        return arr.toString()
    }

    private fun parseAutomationCheckpoint(raw: String?): com.example.data.AutomationCheckpoint? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            fun strList(key: String): List<String> {
                val arr = o.optJSONArray(key) ?: return emptyList()
                return buildList { for (i in 0 until arr.length()) add(arr.optString(i)) }
            }
            fun intList(key: String): List<Int> {
                val arr = o.optJSONArray(key) ?: return emptyList()
                return buildList { for (i in 0 until arr.length()) add(arr.optInt(i)) }
            }
            com.example.data.AutomationCheckpoint(
                runId = o.optString("runId"),
                orderPrompt = o.optString("orderPrompt"),
                status = com.example.data.AutomationRunStatus.fromKey(o.optString("status")),
                currentStepIndex = o.optInt("currentStepIndex", 0),
                stepDetail = o.optString("stepDetail"),
                understoodSummary = o.optString("understoodSummary"),
                genreKey = o.optString("genreKey", com.example.data.VideoGenre.VIDEO_AUTOMATICO.key),
                visualMode = o.optString("visualMode", "humano_realista"),
                aspectRatio = o.optString("aspectRatio", "16:9"),
                durationSeconds = o.optInt("durationSeconds", 10),
                prayerMode = o.optBoolean("prayerMode", false),
                voiceId = o.optString("voiceId", "sofia_serena"),
                voiceName = o.optString("voiceName", "Sofía Serena"),
                charactersUsed = strList("charactersUsed"),
                storyboardSummary = o.optString("storyboardSummary"),
                sceneCaptions = strList("sceneCaptions"),
                visualPrompts = strList("visualPrompts"),
                narrationScript = o.optString("narrationScript"),
                videoSummary = o.optString("videoSummary"),
                sceneFilePaths = strList("sceneFilePaths"),
                sceneScores = intList("sceneScores"),
                sceneFeedback = strList("sceneFeedback"),
                narrationWavPath = o.optString("narrationWavPath"),
                narrationRms = o.optDouble("narrationRms", 0.0),
                subtitleCount = o.optInt("subtitleCount", 0),
                qualityScore = o.optInt("qualityScore", 0),
                qualityNotes = o.optString("qualityNotes"),
                repairedScenesCount = o.optInt("repairedScenesCount", 0),
                qaPassesDone = o.optInt("qaPassesDone", 0),
                mp4Path = o.optString("mp4Path"),
                voiceLockPassed = o.optBoolean("voiceLockPassed", false),
                voiceLockReason = o.optString("voiceLockReason"),
                registryProjectId = o.optString("registryProjectId"),
                publishTitle = o.optString("publishTitle"),
                publishDescription = o.optString("publishDescription"),
                publishHashtags = strList("publishHashtags"),
                estimatedMobileMb = o.optString("estimatedMobileMb", "~1.2 MB"),
                dataApprovedForRun = o.optBoolean("dataApprovedForRun", false),
                noticeMessage = o.optString("noticeMessage"),
                errorMessage = o.optString("errorMessage"),
                updatedAtMillis = o.optLong("updatedAtMillis", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun serializeAutomationCheckpoint(cp: com.example.data.AutomationCheckpoint): String {
        return JSONObject().apply {
            put("runId", cp.runId)
            put("orderPrompt", cp.orderPrompt)
            put("status", cp.status.key)
            put("currentStepIndex", cp.currentStepIndex)
            put("stepDetail", cp.stepDetail)
            put("understoodSummary", cp.understoodSummary)
            put("genreKey", cp.genreKey)
            put("visualMode", cp.visualMode)
            put("aspectRatio", cp.aspectRatio)
            put("durationSeconds", cp.durationSeconds)
            put("prayerMode", cp.prayerMode)
            put("voiceId", cp.voiceId)
            put("voiceName", cp.voiceName)
            put("charactersUsed", JSONArray(cp.charactersUsed))
            put("storyboardSummary", cp.storyboardSummary)
            put("sceneCaptions", JSONArray(cp.sceneCaptions))
            put("visualPrompts", JSONArray(cp.visualPrompts))
            put("narrationScript", cp.narrationScript)
            put("videoSummary", cp.videoSummary)
            put("sceneFilePaths", JSONArray(cp.sceneFilePaths))
            put("sceneScores", JSONArray(cp.sceneScores))
            put("sceneFeedback", JSONArray(cp.sceneFeedback))
            put("narrationWavPath", cp.narrationWavPath)
            put("narrationRms", cp.narrationRms)
            put("subtitleCount", cp.subtitleCount)
            put("qualityScore", cp.qualityScore)
            put("qualityNotes", cp.qualityNotes)
            put("repairedScenesCount", cp.repairedScenesCount)
            put("qaPassesDone", cp.qaPassesDone)
            put("mp4Path", cp.mp4Path)
            put("voiceLockPassed", cp.voiceLockPassed)
            put("voiceLockReason", cp.voiceLockReason)
            put("registryProjectId", cp.registryProjectId)
            put("publishTitle", cp.publishTitle)
            put("publishDescription", cp.publishDescription)
            put("publishHashtags", JSONArray(cp.publishHashtags))
            put("estimatedMobileMb", cp.estimatedMobileMb)
            put("dataApprovedForRun", cp.dataApprovedForRun)
            put("noticeMessage", cp.noticeMessage)
            put("errorMessage", cp.errorMessage)
            put("updatedAtMillis", cp.updatedAtMillis)
        }.toString()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

fun formatBytesSpanish(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.2f MB", mb)
}
