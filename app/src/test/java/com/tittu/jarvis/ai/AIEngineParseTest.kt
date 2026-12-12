package com.tittu.jarvis.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AIEngineParseTest {

    @Test
    fun `parseResponse handles markdown json fences and valid action`() {
        val raw = """
            ```json
            {"reply":"WhatsApp khol diya","action":{"type":"open_app","param":"whatsapp"}}
            ```
        """.trimIndent()
        val res = AIEngine.parseResponse(raw, "GROQ")
        assertEquals("WhatsApp khol diya", res.reply)
        assertEquals(AiAction("open_app", "whatsapp"), res.action)
        assertEquals("GROQ", res.provider)
    }

    @Test
    fun `parseResponse converts numeric param and treats unknown or null action as null`() {
        val timerRaw = """{"reply":"5 minute timer","action":{"type":"set_timer","param":300}}"""
        val timerRes = AIEngine.parseResponse(timerRaw, "GEMINI")
        assertEquals(AiAction("set_timer", "300"), timerRes.action)

        val unknownRaw = """{"reply":"New Delhi hai","action":{"type":"unknown","param":""}}"""
        val unknownRes = AIEngine.parseResponse(unknownRaw, "GROQ")
        assertEquals("New Delhi hai", unknownRes.reply)
        assertNull(unknownRes.action)

        val nullRaw = """{"reply":"Sab badhiya hai sir","action":null}"""
        val nullRes = AIEngine.parseResponse(nullRaw, "OPENROUTER")
        assertNull(nullRes.action)
    }

    @Test
    fun `parseResponse falls back gracefully on plain text`() {
        val res = AIEngine.parseResponse("Hello Tittu, kaise ho?", "GROQ")
        assertEquals("Hello Tittu, kaise ho?", res.reply)
        assertNull(res.action)
        assertFalse(res.isError)
    }

    @Test
    fun `selectProviders respects explicit preference and auto order`() {
        assertEquals(listOf("groq", "gemini", "openrouter"), AIEngine.selectProviders("auto"))
        assertEquals(listOf("gemini"), AIEngine.selectProviders("gemini"))
        assertEquals(listOf("groq"), AIEngine.selectProviders("groq"))
        assertEquals(listOf("openrouter"), AIEngine.selectProviders("openrouter"))
    }

    @Test
    fun `formatFailureMessage distinguishes missing keys from network or auth failures`() {
        val noKey = AIEngine.formatFailureMessage(missingKeys = 3, totalProviders = 3, errors = emptyList(), providerPref = "auto")
        assertTrue(noKey.isError)
        assertTrue(noKey.reply.contains("configured nahi hai"))

        val apiErr = AIEngine.formatFailureMessage(
            missingKeys = 2,
            totalProviders = 3,
            errors = listOf("GROQ: invalid API key"),
            providerPref = "auto"
        )
        assertTrue(apiErr.isError)
        assertTrue(apiErr.reply.contains("GROQ: invalid API key"))
    }
}
