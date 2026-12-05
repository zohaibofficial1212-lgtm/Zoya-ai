package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OfflineZoyaBrain
import com.example.automation.ZoyaAutomationEngine
import com.example.data.model.AutomationActionType
import com.example.data.model.ZoyaLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Zoya AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Zoya AI", appName)
    }

    @Test
    fun `offline brain answers Roman Urdu greeting naturally`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val brain = OfflineZoyaBrain(context)
        val reply = brain.processOffline("Zoya, kya haal hai?", ZoyaLanguage.ROMAN_URDU)
        assertTrue(reply.replyText.contains("theek", ignoreCase = true))
        assertEquals(null, reply.detectedAction)
    }

    @Test
    fun `offline brain computes arithmetic expressions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val brain = OfflineZoyaBrain(context)
        val reply = brain.processOffline("25 * 4", ZoyaLanguage.ENGLISH)
        assertTrue(reply.replyText.contains("100"))
    }

    @Test
    fun `offline brain requires explicit confirmation for sensitive commands`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val brain = OfflineZoyaBrain(context)
        val reply = brain.processOffline("Zoya transfer payment 5000", ZoyaLanguage.ROMAN_URDU)
        assertNotNull(reply.detectedAction)
        assertTrue(reply.detectedAction!!.requiresConfirmation)
    }

    @Test
    fun `offline brain detects alarm command`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val brain = OfflineZoyaBrain(context)
        val reply = brain.processOffline("Set alarm for 6:30 am", ZoyaLanguage.ENGLISH)
        assertEquals(AutomationActionType.ALARM, reply.detectedAction?.actionType)
        assertEquals("6:30", reply.detectedAction?.targetPayload)
        assertFalse(reply.detectedAction!!.requiresConfirmation)
    }

    @Test
    fun `automation engine refuses overlay start without permission`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = ZoyaAutomationEngine(context)
        val outcome = engine.startFloatingBubble()
        assertFalse(outcome.success)
    }
}
