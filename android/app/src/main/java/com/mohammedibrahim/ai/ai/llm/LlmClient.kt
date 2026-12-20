package com.mohammedibrahim.ai.ai.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class LlmConfig(val baseUrl: String, val apiKey: String, val model: String)

/**
 * Minimal OpenAI-compatible Chat Completions client (works with OpenAI, OpenRouter, Groq, Azure-compatible
 * gateways, local Ollama/LM Studio, ...). The key is supplied by the user at runtime and kept in
 * EncryptedSharedPreferences — it is never in source or in BuildConfig.
 */
class LlmClient(private val cfg: LlmConfig) {

    /** Returns parsed JSON or null on ANY failure; callers must always have a local fallback. */
    suspend fun chatJson(system: String, user: String, maxTokens: Int = 500): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(cfg.baseUrl.trimEnd('/') + "/chat/completions")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 25_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
                }
                val body = JSONObject().apply {
                    put("model", cfg.model)
                    put("temperature", 0)
                    put("max_tokens", maxTokens)
                    put("response_format", JSONObject().put("type", "json_object"))
                    put("messages", JSONArray()
                        .put(JSONObject().put("role", "system").put("content", system))
                        .put(JSONObject().put("role", "user").put("content", user)))
                }
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                if (conn.responseCode !in 200..299) {
                    conn.errorStream?.close()
                    return@runCatching null
                }
                val resp = conn.inputStream.bufferedReader().use { it.readText() }
                val content = JSONObject(resp).getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
                JSONObject(content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
            }.getOrNull()
        }
}
