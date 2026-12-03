package com.malhaeyo.korean.logic

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** Azure Speech settings; null = use the phone's own voice. */
data class AzureVoiceConfig(val key: String, val endpoint: String, val voice: String)

/** A Korean phone voice she can pick. */
data class VoiceOption(val name: String, val label: String, val detail: String)

/** Speeds offered in Settings (phone speech rate; Azure maps 1.0 to its natural speed). */
object Speeds {
    val options = listOf(0.75f to "Slower", 0.9f to "Normal", 1.05f to "Faster")
}

/**
 * Korean text-to-speech. With an [AzureVoiceConfig], phrases are spoken by a natural Azure neural voice
 * (cached on the phone); the phone's Korean voice is the fallback when Azure fails or is not set up.
 */
class Speaker(context: Context, engine: String?, private var voiceName: String?, private var rate: Float) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null

    var ready by mutableStateOf(false); private set
    var voices by mutableStateOf<List<VoiceOption>>(emptyList()); private set
    var engines by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set
    var currentEngine by mutableStateOf<String?>(null); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val azureVoice = AzureVoice(appContext)
    private var azure: AzureVoiceConfig? = null
    private var player: MediaPlayer? = null
    private var lastError: String? = null
    /** Called with a message when Azure fails (once per distinct error). */
    var onError: ((String) -> Unit)? = null

    fun configureAzure(config: AzureVoiceConfig?) { azure = config; lastError = null }

    init { start(engine) }

    private fun start(engine: String?) {
        ready = false
        tts?.shutdown()
        var created: TextToSpeech? = null
        created = TextToSpeech(appContext, { status ->
            val t = created ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            engines = t.engines.map { it.name to it.label }
            currentEngine = t.defaultEngine.takeIf { engine == null } ?: engine
            val r = t.setLanguage(Locale.KOREA)
            voices = koreanVoices(t)
            applyVoice(t)
            t.setSpeechRate(rate)
            ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED || voices.isNotEmpty()
        }, engine)
        tts = created
    }

    private fun koreanVoices(t: TextToSpeech): List<VoiceOption> {
        val all = runCatching { t.voices?.toList() }.getOrNull().orEmpty()
            .filter { it.locale.language == "ko" }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.isNetworkConnectionRequired }.thenBy { it.name })
        return all.mapIndexed { i, v ->
            val parts = buildList {
                if (v.quality >= Voice.QUALITY_HIGH) add("high quality")
                if (v.isNetworkConnectionRequired) add("needs internet")
            }
            VoiceOption(v.name, "Phone voice ${i + 1}", parts.joinToString(" · "))
        }
    }

    private fun applyVoice(t: TextToSpeech) {
        val wanted = voiceName ?: return
        t.voices?.firstOrNull { it.name == wanted }?.let { t.voice = it }
    }

    fun setEngine(engine: String) { if (engine != currentEngine) start(engine) }

    fun setVoice(name: String?) {
        voiceName = name
        val t = tts ?: return
        if (name == null) t.setLanguage(Locale.KOREA) else applyVoice(t)
    }

    fun setRate(r: Float) { rate = r; tts?.setSpeechRate(r) }

    /** [slow]: one-off slower playback ("play slowly" button). */
    fun speak(text: String, slow: Boolean = false) {
        stop()
        val r = if (slow) (rate - 0.25f).coerceAtLeast(0.5f) else rate
        val az = azure ?: return phoneSpeak(text, r)
        scope.launch {
            try {
                play(azureVoice.audio(az.key, az.endpoint, az.voice, r, text))
            } catch (e: Exception) {
                val msg = e.message ?: "Azure voice failed."
                if (msg != lastError) { lastError = msg; onError?.invoke(msg) }
                phoneSpeak(text, r)
            }
        }
    }

    /** Downloads the audio in the background so it plays instantly later (Azure only). */
    fun prefetch(text: String) {
        val az = azure ?: return
        if (azureVoice.cached(az.voice, rate, text) != null) return
        scope.launch { runCatching { azureVoice.audio(az.key, az.endpoint, az.voice, rate, text) } }
    }

    private fun phoneSpeak(text: String, r: Float) {
        if (!ready) return
        tts?.setSpeechRate(r)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "malhaeyo")
        if (r != rate) tts?.setSpeechRate(rate)
    }

    private fun play(file: File) {
        player?.release()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            setDataSource(file.path)
            setOnCompletionListener { it.release(); if (player === it) player = null }
            prepare()
            start()
        }
    }

    fun stop() {
        if (ready) tts?.stop()
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }

    fun shutdown() {
        stop()
        scope.cancel()
        tts?.shutdown()
    }

    companion object {
        /** Opens Android's text-to-speech settings (engine choice, voice downloads). */
        fun openSystemSettings(context: Context) {
            val i = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(i) }.onFailure {
                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
