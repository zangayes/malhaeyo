package com.malhaeyo.korean.logic

import android.content.Context
import com.malhaeyo.korean.ai.AzureOpenAiBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Natural Korean neural voices from Azure Speech – female voices only. */
object AzureVoices {
    /** name to label. */
    val options = listOf(
        "ko-KR-SunHiNeural" to "Sun-Hi",
        "ko-KR-JiMinNeural" to "Ji-Min",
        "ko-KR-YuJinNeural" to "Yu-Jin",
    )
    const val DEFAULT = "ko-KR-SunHiNeural"
}

class AzureSpeechException(message: String) : Exception(message)

/** Fetches speech audio from Azure and keeps it in the app's cache, so each phrase is downloaded once. */
class AzureVoice(context: Context) {
    private val dir = File(context.cacheDir, "tts").apply { mkdirs() }

    private fun cacheFile(voice: String, rate: Float, text: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest("$voice|$rate|$text".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.mp3")
    }

    fun cached(voice: String, rate: Float, text: String): File? =
        cacheFile(voice, rate, text).takeIf { it.exists() && it.length() > 0 }

    /** [rate]: 1.0 = Azure's natural speed; the app's "Normal" is a bit slower for a learner. */
    suspend fun audio(key: String, endpoint: String, voice: String, rate: Float, text: String): File =
        withContext(Dispatchers.IO) {
            cached(voice, rate, text)?.let { return@withContext it }
            val pct = ((rate - 1f) * 100).toInt().coerceIn(-50, 50)
            val ssml = """<speak version="1.0" xmlns="http://www.w3.org/2001/10/synthesis" xml:lang="ko-KR">""" +
                """<voice name="$voice"><prosody rate="${if (pct >= 0) "+" else ""}$pct%">${escape(text)}</prosody></voice></speak>"""
            val url = AzureOpenAiBackend.normalizeEndpoint(endpoint) + "/tts/cognitiveservices/v1"
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 10_000; c.readTimeout = 20_000
                c.doOutput = true
                c.setRequestProperty("Ocp-Apim-Subscription-Key", key.trim())
                c.setRequestProperty("Content-Type", "application/ssml+xml")
                c.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
                c.setRequestProperty("User-Agent", "Malhaeyo")
                c.outputStream.use { it.write(ssml.toByteArray(Charsets.UTF_8)) }
                when (val code = c.responseCode) {
                    200 -> Unit
                    401, 403 -> throw AzureSpeechException("Azure rejected the key for voices – check the Azure key in Settings.")
                    400 -> throw AzureSpeechException("Azure didn't accept the voice \"$voice\".")
                    404 -> throw AzureSpeechException("No Azure voices at this endpoint – check the endpoint in Settings.")
                    429 -> throw AzureSpeechException("Azure voice limit reached for now – using the phone voice.")
                    else -> throw AzureSpeechException("Azure Speech error ($code).")
                }
                val out = cacheFile(voice, rate, text)
                val tmp = File(out.path + ".part")
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (!tmp.renameTo(out)) tmp.copyTo(out, overwrite = true).also { tmp.delete() }
                out
            } catch (e: IOException) {
                throw AzureSpeechException("No connection to Azure voices (${e.javaClass.simpleName}).")
            } finally {
                c.disconnect()
            }
        }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")
}
