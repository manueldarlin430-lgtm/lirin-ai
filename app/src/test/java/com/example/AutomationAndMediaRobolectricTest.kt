package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.core.DataSaverStore
import com.example.core.MediaUtils
import com.example.core.OwnerPasscodeLock
import com.example.data.AutomationCheckpoint
import com.example.data.AutomationRunStatus
import com.example.data.VideoGenre
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AutomationAndMediaRobolectricTest {

    @Test
    fun `checkpoint persists and restores exact step across store instances`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = DataSaverStore(context)

        val checkpoint = AutomationCheckpoint(
            runId = "auto_test_01",
            orderPrompt = "Documental corto de arrecifes coralinos",
            status = AutomationRunStatus.PAUSED_OFFLINE,
            currentStepIndex = 4,
            stepDetail = "Pausado en Paso 4/11",
            understoodSummary = "Documental educativo en 16:9",
            genreKey = VideoGenre.DOCUMENTALES.key,
            aspectRatio = "16:9",
            durationSeconds = 10,
            voiceId = "sofia_serena",
            voiceName = "Sofía Serena",
            charactersUsed = listOf("Elena", "Mateo"),
            sceneCaptions = listOf("Escena 1", "Escena 2"),
            sceneFilePaths = listOf("/tmp/scene_0.png", "/tmp/scene_1.png"),
            sceneScores = listOf(94, 82),
            sceneFeedback = listOf("Clara", "Rehacer escena 2"),
            qualityScore = 88,
            repairedScenesCount = 1,
            voiceLockPassed = true,
            publishTitle = "Secretos del arrecife",
            publishDescription = "Recorrido narrado por LIRIN",
            publishHashtags = listOf("#Documental", "#Oceano"),
            dataApprovedForRun = true
        )

        store.saveAutomationCheckpoint(checkpoint)
        val restored = store.automationCheckpointFlow.first()
        assertNotNull(restored)
        assertEquals("auto_test_01", restored?.runId)
        assertEquals(AutomationRunStatus.PAUSED_OFFLINE, restored?.status)
        assertEquals(4, restored?.currentStepIndex)
        assertEquals(listOf(94, 82), restored?.sceneScores)
        assertEquals(listOf("#Documental", "#Oceano"), restored?.publishHashtags)
        assertTrue(restored?.voiceLockPassed == true)

        store.clearAutomationCheckpoint()
        assertNull(store.automationCheckpointFlow.first())
    }

    @Test
    fun `visual QA fails flat black bitmap and approves rich scene card`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val flatBlack = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
        }
        val flatScore = MediaUtils.measureBitmapVisualScore(flatBlack)
        assertTrue("Flat black frame should fail 90+ QA, got $flatScore", flatScore < 90)

        val sceneBmp = MediaUtils.buildSingleSceneCardBitmap(
            sceneIndex = 0,
            caption = "Dos exploradores adultos contemplan las estrellas desde la montaña.",
            genreLabel = "DOCUMENTALES",
            aspectRatio = "16:9"
        )
        val sceneScore = MediaUtils.measureBitmapVisualScore(sceneBmp)
        assertTrue("Rich scene card should pass 90+ QA, got $sceneScore", sceneScore >= 90)

        val savedPath = MediaUtils.saveSceneBitmapPng(context, "test_run", 0, sceneBmp)
        val loaded = MediaUtils.loadBitmapFromPath(savedPath)
        assertNotNull(loaded)
        assertEquals(sceneBmp.width, loaded?.width)
    }

    @Test
    fun `synced subtitles split narration cleanly across video duration`() {
        val text = "Primera frase de prueba para narrar. Segunda frase con más contenido visual. Cierre sereno."
        val segments = MediaUtils.buildSyncedSubtitles(text, 9000L)
        assertTrue(segments.size >= 3)
        assertEquals(0L, segments.first().startMs)
        assertEquals(9000L, segments.last().endMs)
        for (i in 1 until segments.size) {
            assertEquals(segments[i - 1].endMs, segments[i].startMs)
        }
    }

    @Test
    fun `owner exclusive passcode verifies and clears properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lock = OwnerPasscodeLock(context, "uid_test_owner")
        lock.removeExclusivePasscode()
        assertFalse(lock.isLockConfigured())

        assertTrue(lock.setExclusivePasscode("12345").isFailure)
        assertTrue(lock.setExclusivePasscode("Lirin2026!").isSuccess)
        assertTrue(lock.isLockConfigured())
        assertEquals(
            OwnerPasscodeLock.VerificationResult.Success,
            lock.verifyPasscode("Lirin2026!")
        )
        val wrong = lock.verifyPasscode("incorrecta")
        assertTrue(wrong is OwnerPasscodeLock.VerificationResult.WrongPasscode)

        lock.removeExclusivePasscode()
        assertFalse(lock.isLockConfigured())
    }
}
