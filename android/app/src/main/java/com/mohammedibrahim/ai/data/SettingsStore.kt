package com.mohammedibrahim.ai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.mohammedibrahim.ai.ai.llm.LlmConfig

data class AppSettings(
    val apiBaseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    val allowPageToAi: Boolean = false,
    val strictVerification: Boolean = true,
    val maxSteps: Int = 25,
    val startUrl: String = "",
    val sectionLabel: String = "Surfing",
    val language: String = "system"
) {
    fun llmConfig(): LlmConfig? =
        if (apiKey.isBlank() || apiBaseUrl.isBlank()) null else LlmConfig(apiBaseUrl, apiKey, model)
}

/**
 * Everything (not only the API key) lives in Keystore-backed EncryptedSharedPreferences.
 * API keys are entered by the user at runtime — nothing is hardcoded or shipped in the APK.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = run {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "secure_settings", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            apiBaseUrl = prefs.getString("base", d.apiBaseUrl) ?: d.apiBaseUrl,
            apiKey = prefs.getString("key", "") ?: "",
            model = prefs.getString("model", d.model) ?: d.model,
            allowPageToAi = prefs.getBoolean("allowPage", d.allowPageToAi),
            strictVerification = prefs.getBoolean("strict", d.strictVerification),
            maxSteps = prefs.getInt("maxSteps", d.maxSteps),
            startUrl = prefs.getString("startUrl", "") ?: "",
            sectionLabel = prefs.getString("section", d.sectionLabel) ?: d.sectionLabel,
            language = prefs.getString("lang", d.language) ?: d.language
        )
    }

    fun save(s: AppSettings) {
        prefs.edit()
            .putString("base", s.apiBaseUrl.trim()).putString("key", s.apiKey.trim()).putString("model", s.model.trim())
            .putBoolean("allowPage", s.allowPageToAi).putBoolean("strict", s.strictVerification)
            .putInt("maxSteps", s.maxSteps.coerceIn(5, 60)).putString("startUrl", s.startUrl.trim())
            .putString("section", s.sectionLabel.trim()).putString("lang", s.language)
            .apply()
    }
}
