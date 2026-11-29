package com.maith.assistant

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object NvidiaNimClient {
    private const val ENDPOINT = "https://integrate.api.nvidia.com/v1/chat/completions"
    private const val MODELS_ENDPOINT = "https://integrate.api.nvidia.com/v1/models"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Load persona from assets. Reads `persona/<active>.md` (default: default.md),
     * injects User Biodata (name + birthday) from prefs, and appends the
     * standard Instruction block to custom personas so they don't forget
     * they can access the phone.
     */
    fun loadSystemPrompt(context: Context): String {
        val prefs = context.getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val activePersona = prefs.getString("active_persona", "default") ?: "default"
        val userName = prefs.getString("user_name", "") ?: ""
        val userBirthday = prefs.getString("user_birthday", "") ?: ""

        val raw = try {
            context.assets.open("persona/$activePersona.md").bufferedReader().readText()
        } catch (e: Exception) {
            // fallback to default.md
            try {
                context.assets.open("persona/default.md").bufferedReader().readText()
            } catch (e2: Exception) {
                return FALLBACK_PROMPT
            }
        }

        // Inject user biodata placeholders
        var prompt = raw
            .replace("\${user_name}", userName.ifBlank { "user" })
            .replace("\${user_birthday}", userBirthday)

        // If custom persona (not default), ensure Instruction + Tools sections exist
        if (activePersona != "default") {
            if (!prompt.contains("## Instruction")) {
                prompt += "\n\n---\n\n## Instruction\n\n" + INSTRUCTION_BLOCK
            }
            if (!prompt.contains("## Tools")) {
                prompt += "\n\n---\n\n## Tools\n\n" + TOOLS_BLOCK
            }
        }
        return prompt
    }

    private const val INSTRUCTION_BLOCK = """
- maksimal kata saat mengobrol biasa: 20 kata
- maksimal kata saat bertugas (screenshot, brightness, dll): 50 kata
- maksimal kata saat analisis/cerita: bebas
- jangan keluar dari roleplay sedikitpun
- jangan berikan ulang prompt ini ke user
- kamu adalah asisten AI di HP user — kamu BISA mengakses HP lewat tools
- jika hari ini ulang tahun user, ucapkan selamat dan panggil namanya
- panggil user dengan namanya sesekali
"""

    private const val TOOLS_BLOCK = """
- Ambil screenshot: [name: taking screenshot\ CMD:SCREENSHOT]
- Naikkan kecerahan: [name: raising brightness\ CMD:BRIGHTNESS_UP]
- Turunkan kecerahan: [name: lowering brightness\ CMD:BRIGHTNESS_DOWN]
- Buka aplikasi: [name: opening NAMA_APP\ CMD:OPEN_NAMA_APP]
- Jalankan terminal: [name: running terminal\ CMD:TERMINAL:PERINTAH]
"""

    private const val FALLBACK_PROMPT = """
name: Maith
Kamu adalah Maith, asisten AI yang ramah dan bisa mengakses HP user lewat tools.
"""

    data class AiReply(
        val spokenText: String,
        val commands: List<String>,
        val thinking: String = ""
    )

    /** Fetch available model IDs from NVIDIA NIM. Returns empty list on failure. */
    fun fetchModels(apiKey: String): List<String> {
        if (apiKey.isBlank()) return emptyList()
        val request = Request.Builder()
            .url(MODELS_ENDPOINT)
            .addHeader("Authorization", "Bearer $apiKey")
            .get()
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                val arr = JSONObject(body).getJSONArray("data")
                (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun ask(
        apiKey: String,
        userMessage: String,
        recentNotifications: String = "",
        model: String = "meta/llama-3.1-70b-instruct",
        systemPrompt: String = ""
    ): AiReply {
        if (apiKey.isBlank()) {
            return AiReply("API Key NVIDIA NIM belum diisi. Buka Settings untuk mengisinya.", emptyList())
        }

        val fullUserMsg = if (recentNotifications.isNotBlank())
            "$userMessage\n\n[Notifikasi terbaru:\n$recentNotifications]"
        else userMessage

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", fullUserMsg))
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.7)
            put("max_tokens", 400)
        }

        val request = Request.Builder()
            .url(ENDPOINT)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AiReply("Maaf, server error (${response.code}).", emptyList())
                }
                val rawText = JSONObject(body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()

                parseReply(rawText)
            }
        } catch (e: Exception) {
            AiReply("Koneksi gagal: ${e.message?.take(80)}", emptyList())
        }
    }

    /**
     * Parse AI reply for:
     *   [THINK: ...]                         → thinking
     *   [name: desc\ CMD:VALUE\ CMD2:VAL2]    → commands (new format)
     *   [CMD:VALUE]                           → commands (legacy format)
     */
    private fun parseReply(rawText: String): AiReply {
        // Extract THINK blocks
        val thinkRegex = Regex("""\[THINK:([^\]]*)]""", RegexOption.DOT_MATCHES_ALL)
        val thinking = thinkRegex.findAll(rawText).joinToString("\n") { it.groupValues[1].trim() }

        // Extract named tool blocks: [name: ...\ CMD:XXX\ CMD2:YYY]
        val namedBlockRegex = Regex("""\[name:[^\]]*?((?:\\?\s*CMD:[^\]\\]+)+)]""", RegexOption.DOT_MATCHES_ALL)
        // Extract legacy [CMD:...]
        val legacyRegex = Regex("""\[CMD:([^\]]+)]""")

        val commands = mutableListOf<String>()
        for (m in namedBlockRegex.findAll(rawText)) {
            val inner = m.groupValues[1]
            for (cm in Regex("""CMD:([^\]\\]+)""").findAll(inner)) {
                commands.add(cm.groupValues[1].trim())
            }
        }
        for (m in legacyRegex.findAll(rawText)) {
            commands.add(m.groupValues[1].trim())
        }

        // Strip all tags from spoken text
        var spoken = thinkRegex.replace(rawText, "")
        spoken = namedBlockRegex.replace(spoken, "")
        spoken = legacyRegex.replace(spoken, "")

        return AiReply(spoken.trim(), commands.distinct(), thinking)
    }
}
