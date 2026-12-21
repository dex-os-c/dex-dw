package com.dex.dw.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Offline commands first; anything else goes to Gemini, which answers or plans commands. */
class Assistant(private val context: Context) {
    private val engine = AssistantEngine(context)

    /** Null only when no API key is set and the text is not an offline command. */
    suspend fun handle(text: String): String? {
        engine.run(text)?.let { return it }
        val key = GeminiKey.load(context) ?: return null
        val plan = runCatching { withContext(Dispatchers.IO) { ask(key, text) } }
            .getOrElse { return "Gemini failed: ${it.message}" }
        val commands = plan.optJSONArray("commands") ?: JSONArray()
        for (i in 0 until commands.length()) {
            if (i > 0) delay(1800)
            val result = engine.run(commands.getString(i))
            if (result != "Done, boss.") return result ?: "I could not do: ${commands.getString(i)}"
        }
        return plan.optString("say").ifBlank { "Done, boss." }
    }

    private fun ask(key: String, text: String): JSONObject {
        val body = JSONObject()
            .put("systemInstruction", part(PROMPT))
            .put("contents", JSONArray().put(part(text)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val http = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            http.requestMethod = "POST"
            http.doOutput = true
            http.connectTimeout = 10_000
            http.readTimeout = 20_000
            http.setRequestProperty("Content-Type", "application/json")
            http.setRequestProperty("x-goog-api-key", key)
            http.outputStream.use { it.write(body.toString().toByteArray()) }
            check(http.responseCode == 200) { "error ${http.responseCode}" }
            val reply = JSONObject(http.inputStream.bufferedReader().readText())
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            return JSONObject(reply)
        } finally {
            http.disconnect()
        }
    }

    private fun part(text: String) =
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))

    private companion object {
        const val ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
        const val PROMPT = """You are Mr. Dex, a phone assistant. Reply with JSON {"commands":[],"say":""}.
commands may only use these forms: open <app>; <wifi|bluetooth|display|sound|battery|location> settings;
call <contact name or number>; text <contact name or number> saying <message>; search <query>; youtube <query>; navigate to <place>;
torch on|off; volume up|down; set timer <n> minutes; tap <visible label>; type <text>;
scroll up|down; go back; go home; show notifications.
For questions, leave commands empty and answer briefly in say. If the phone task is impossible with
these forms, leave commands empty and say so. Never claim to have done something that has no command."""
    }
}

/** The Gemini key, encrypted with a key that stays in the Android Keystore. */
object GeminiKey {
    private const val ALIAS = "dex_gemini"

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE)

    fun save(context: Context, key: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
        prefs(context).edit()
            .putString("iv", encode(cipher.iv))
            .putString("key", encode(cipher.doFinal(key.toByteArray())))
            .apply()
    }

    fun load(context: Context): String? = runCatching {
        fun read(name: String) = Base64.decode(prefs(context).getString(name, null)!!, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, read("iv")))
        String(cipher.doFinal(read("key")))
    }.getOrNull()
}
