package com.yearzero.app.core.network

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmTest {
    @Test
    fun jsonIsRecoveredFromFencesChatterAndRawNewlines() {
        assertEquals("x", LlmJson.extractObject("```json\n{\"a\":\"x\"}\n```").text("a"))
        assertEquals("x", LlmJson.extractObject("Sure! Here it is: {\"a\":\"x\"} Enjoy.").text("a"))
        assertEquals("line 1\nline \"2\"", LlmJson.extractObject("{\"a\":\"line 1\nline \\\"2\\\"\"}").text("a"))
        assertThrows(IllegalArgumentException::class.java) { LlmJson.extractObject("no json here") }
    }

    @Test
    fun autoTriesOnlyConfiguredProvidersInOrder() {
        val config = AiConfig(ollamaUrl = "http://192.168.1.5:11434", withKey = setOf(AiProvider.GROQ, AiProvider.GEMINI))
        assertEquals(listOf(AiProvider.OLLAMA, AiProvider.GEMINI, AiProvider.GROQ), config.route())
        assertEquals(listOf(AiProvider.GROQ), config.copy(provider = AiProvider.GROQ).route())
        assertTrue(config.copy(provider = AiProvider.SARVAM).route().isEmpty())
        assertFalse(AiConfig().anyConfigured)
    }

    @Test
    fun requestsCarryRolesAndRepliesAreRead() {
        val messages = listOf(LlmMessage(true, "hi"), LlmMessage(false, "hello"), LlmMessage(true, "how?"))
        val gemini = LlmWire.geminiBody("sys", messages, json = true, maxTokens = 100)
        assertEquals(listOf("user", "model", "user"), gemini.objects("contents").map { it.text("role") })
        val openAi = LlmWire.openAiBody("m", "sys", messages, json = false, maxTokens = 100)
        assertEquals(listOf("system", "user", "assistant", "user"), openAi.objects("messages").map { it.text("role") })
        assertFalse("response_format" in openAi)

        assertEquals("ab", LlmWire.readGemini("""{"candidates":[{"content":{"parts":[{"text":"hmm","thought":true},{"text":"a"},{"text":"b"}]}}]}"""))
        assertEquals("ok", LlmWire.readOpenAi("""{"choices":[{"message":{"role":"assistant","content":"ok"}}]}"""))
    }

    @Test
    fun plainHttpIsOnlyForPrivateAddresses() {
        assertTrue(Http.isPrivate(InetAddress.getByName("192.168.1.5")))
        assertTrue(Http.isPrivate(InetAddress.getByName("10.0.0.2")))
        assertFalse(Http.isPrivate(InetAddress.getByName("8.8.8.8")))
        assertThrows(java.io.IOException::class.java) { Http.get("http://8.8.8.8/") }
        assertThrows(java.io.IOException::class.java) { Http.get("file:///etc/passwd") }
    }
}
