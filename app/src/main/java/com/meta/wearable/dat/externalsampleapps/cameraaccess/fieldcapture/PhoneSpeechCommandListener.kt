package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.meta.wearable.dat.externalsampleapps.cameraaccess.R
import java.util.Locale

class PhoneSpeechCommandListener(
    context: Context,
    private val onTranscript: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
  private val applicationContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private val recognizer =
      if (SpeechRecognizer.isRecognitionAvailable(applicationContext)) {
        SpeechRecognizer.createSpeechRecognizer(applicationContext)
      } else {
        null
      }
  private var enabled = false
  private var destroyed = false

  init {
    recognizer?.setRecognitionListener(
        object : RecognitionListener {
          override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
          override fun onBeginningOfSpeech() = Unit
          override fun onRmsChanged(rmsdB: Float) = Unit
          override fun onBufferReceived(buffer: ByteArray?) = Unit
          override fun onEndOfSpeech() = Unit
          override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
          override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit

          override fun onResults(results: android.os.Bundle?) {
            val transcript =
                results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
            if (enabled && !transcript.isNullOrEmpty()) onTranscript(transcript)
            scheduleNextListening()
          }

          override fun onError(error: Int) {
            if (!enabled) return
            if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            ) {
              onError(errorMessage(error))
            }
            scheduleNextListening()
          }
        },
    )
  }

  fun start() {
    if (destroyed) return
    enabled = true
    if (recognizer == null) {
      onError(applicationContext.getString(R.string.fieldcapture_speech_unavailable))
      return
    }
    startListening()
  }

  fun stop() {
    enabled = false
    mainHandler.removeCallbacksAndMessages(null)
    recognizer?.cancel()
  }

  fun close() {
    stop()
    destroyed = true
    recognizer?.destroy()
  }

  private fun scheduleNextListening() {
    if (!enabled || destroyed) return
    mainHandler.postDelayed({ startListening() }, RESTART_DELAY_MS)
  }

  private fun startListening() {
    if (!enabled || destroyed) return
    val speechRecognizer = recognizer ?: return
    try {
      speechRecognizer.startListening(
          Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
          },
      )
    } catch (error: SecurityException) {
      enabled = false
      onError(applicationContext.getString(R.string.fieldcapture_mic_required))
    } catch (error: IllegalStateException) {
      enabled = false
      onError(
          applicationContext.getString(
              R.string.fieldcapture_speech_start_error,
              error.message ?: "",
          ),
      )
    }
  }

  private fun errorMessage(error: Int): String =
      when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            applicationContext.getString(R.string.fieldcapture_mic_required)
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            applicationContext.getString(R.string.fieldcapture_speech_network)
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
            applicationContext.getString(R.string.fieldcapture_speech_busy)
        SpeechRecognizer.ERROR_SERVER ->
            applicationContext.getString(R.string.fieldcapture_speech_server)
        else ->
            applicationContext.getString(R.string.fieldcapture_speech_error_code, error)
      }

  companion object {
    private const val RESTART_DELAY_MS = 500L
  }
}
