package com.bilandesgin.bilanpdf.compose

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BilanPdfComposeKitTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun rememberKitBuildsAllFacadesAndClosesDatabaseOnDispose() {
        val name = "compose-kit-${System.nanoTime()}.db"
        val show = mutableStateOf(true)
        var captured: BilanPdfComposeKit? = null

        try {
            composeRule.setContent {
                if (show.value) {
                    captured = rememberBilanPdfComposeKit(databaseName = name)
                }
            }
            composeRule.waitForIdle()

            val kit = requireNotNull(captured)
            assertEquals(0, runBlocking { kit.storage.documentCount() })
            assertNotNull(kit.tools)
            assertNotNull(kit.storage)
            assertNotNull(kit.ocr)
            assertNotNull(kit.signing)
            assertNotNull(kit.export)

            composeRule.runOnUiThread { show.value = false }
            composeRule.waitForIdle()
            val afterDispose = runCatching { runBlocking { kit.storage.documentCount() } }
            assertTrue("Database should be closed after disposal", afterDispose.isFailure)
        } finally {
            context.deleteDatabase(name)
        }
    }
}
