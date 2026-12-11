package org.arcania.game

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Listens for one spoken answer with Android's speech recogniser, on the device
 * (offline) when it can, falling back to the system recogniser otherwise.
 *
 * Main thread only.
 */
class VoiceListener(private val context: Context) {

    sealed interface Event {
        data object Listening : Event
        data class Partial(val text: String) : Event
        data class Done(val hypotheses: List<String>) : Event
        /** Nothing usable was heard, or recognition is not possible. */
        data class Failed(val code: Int) : Event
    }

    private var recognizer: SpeechRecognizer? = null
    private var triedOnDevice = false

    val available: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context) || onDeviceAvailable

    private val onDeviceAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun listen(onEvent: (Event) -> Unit) {
        stop()
        val onDevice = onDeviceAvailable && !triedOnDevice
        val r = if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onEvent(Event.Listening)
            override fun onPartialResults(partial: Bundle?) {
                partial.texts().firstOrNull()?.let { onEvent(Event.Partial(it)) }
            }
            override fun onResults(results: Bundle?) {
                val texts = results.texts()
                onEvent(if (texts.isEmpty()) Event.Failed(SpeechRecognizer.ERROR_NO_MATCH) else Event.Done(texts))
            }
            override fun onError(error: Int) {
                // The on-device model may lack the language: try the regular recogniser once.
                val languageMissing = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                if (onDevice && languageMissing && SpeechRecognizer.isRecognitionAvailable(context)) {
                    triedOnDevice = true
                    listen(onEvent)
                } else onEvent(Event.Failed(error))
            }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        )
    }

    fun stop() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun Bundle?.texts(): List<String> =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
}
