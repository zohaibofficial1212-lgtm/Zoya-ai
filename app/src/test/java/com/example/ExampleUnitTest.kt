package com.example

import com.example.ai.AiProviderMode
import com.example.ai.GeminiApiKeyStore
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationStatus
import com.example.data.model.GestureAction
import com.example.data.model.GestureType
import com.example.data.model.MemoryCategory
import com.example.data.model.MessageMode
import com.example.data.model.NoteCategory
import com.example.data.model.ZoyaLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `enum deserialization falls back safely on unknown raw strings`() {
        assertEquals(ZoyaLanguage.ROMAN_URDU, ZoyaLanguage.fromRaw("UNKNOWN"))
        assertEquals(ZoyaLanguage.URDU, ZoyaLanguage.fromRaw("URDU"))
        assertEquals(MessageMode.VISION, MessageMode.fromRaw("VISION"))
        assertEquals(MemoryCategory.ROUTINE, MemoryCategory.fromRaw("ROUTINE"))
        assertEquals(NoteCategory.CODE, NoteCategory.fromRaw("CODE"))
        assertEquals(AutomationActionType.ALARM, AutomationActionType.fromRaw("ALARM"))
        assertEquals(AutomationStatus.CONFIRMED, AutomationStatus.fromRaw("CONFIRMED"))
        assertEquals(GestureType.PEACE_SIGN, GestureType.fromRaw("PEACE_SIGN"))
        assertEquals(GestureAction.OPEN_VOICE, GestureAction.fromRaw("OPEN_VOICE"))
        assertEquals(AiProviderMode.FIREBASE_FREE, AiProviderMode.fromRaw("INVALID"))
        assertEquals(AiProviderMode.AUTO_HYBRID, AiProviderMode.fromRaw("AUTO_HYBRID"))
    }

    @Test
    fun `api key masking hides middle characters`() {
        val masked = GeminiApiKeyStore.maskKey("AIzaSyDemoFreeGeminiKey1234")
        assertTrue(masked.startsWith("AIza"))
        assertTrue(masked.endsWith("1234"))
        assertFalse(masked.contains("DemoFreeGemini"))
    }
}
