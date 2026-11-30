package com.bolform.app.domain.stt

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Built-in on-device / system Speech-to-Text manager using Android SpeechRecognizer.
 * Designed to work alongside Wispr Flow (default OFF, toggled ON by the worker).
 * Supports Hindi (hi-IN) and English (en-IN).
 */
class BuiltInSttManager(
    context: Context,
    private val onFinalTranscript: (String) -> Unit,
    /** Called with segmented field map each time a final result is produced. */
    private val onSegmentedFields: (Map<String, String>) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val segmentationEngine = SpeechSegmentationEngine()

    // Accumulates all partial + final spoken chunks across continuous listening restarts
    private val accumulatedTranscript = StringBuilder()

    private var speechRecognizer: SpeechRecognizer? = null
    private var usingOnDeviceRecognizer = false
    private var keepListeningUntilStopped = false
    private var activeLanguageTag = "hi-IN"
    private var activePreferOnDevice = true

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _isOnDeviceSupported = MutableStateFlow(
        SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
    )
    val isOnDeviceSupported: StateFlow<Boolean> = _isOnDeviceSupported

    fun startListening(
        languageTag: String = "hi-IN",
        preferOnDevice: Boolean = true,
        continuous: Boolean = true
    ) {
        keepListeningUntilStopped = continuous
        activeLanguageTag = languageTag
        activePreferOnDevice = preferOnDevice
        // Clear accumulated transcript for a fresh listening session
        accumulatedTranscript.clear()
        startListeningInternal(languageTag, preferOnDevice)
    }

    private fun startListeningInternal(languageTag: String, preferOnDevice: Boolean) {
        mainHandler.post {
            _errorMessage.value = null
            _partialText.value = ""

            if (!SpeechRecognizer.isRecognitionAvailable(appContext) &&
                !SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
            ) {
                keepListeningUntilStopped = false
                _errorMessage.value = "No speech recognition service available on this device."
                _isListening.value = false
                return@post
            }

            destroyRecognizerInternal()

            val canUseOnDevice = preferOnDevice && SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
            usingOnDeviceRecognizer = canUseOnDevice
            speechRecognizer = if (canUseOnDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }

            speechRecognizer?.setRecognitionListener(createListener(languageTag))

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // Extended silence & minimum speech window so STT stays open until user stops speaking
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 30_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8_000L)
            }

            try {
                _isListening.value = true
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                keepListeningUntilStopped = false
                _isListening.value = false
                _errorMessage.value = e.localizedMessage ?: "Failed to start built-in STT."
            }
        }
    }

    fun stopListening() {
        keepListeningUntilStopped = false
        mainHandler.post {
            _isListening.value = false
            _partialText.value = ""
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            // Run FSM segmentation over the full accumulated transcript when user explicitly stops
            val fullTranscript = accumulatedTranscript.toString().trim()
            if (fullTranscript.isNotBlank()) {
                val fieldMap = segmentationEngine.segment(fullTranscript)
                onSegmentedFields(fieldMap)
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun destroy() {
        mainHandler.post {
            destroyRecognizerInternal()
        }
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun createListener(languageTag: String): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _errorMessage.value = null
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (!keepListeningUntilStopped) {
                    _isListening.value = false
                }
            }

            override fun onError(error: Int) {
                // If on-device pack isn't downloaded for this language, fall back once to system recognizer
                if (usingOnDeviceRecognizer && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                ) {
                    activePreferOnDevice = false
                    startListeningInternal(languageTag = languageTag, preferOnDevice = false)
                    return
                }

                // In continuous mode, keep listening across brief pauses/timeouts until user taps Stop
                if (keepListeningUntilStopped && (error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                ) {
                    mainHandler.postDelayed({
                        if (keepListeningUntilStopped) {
                            startListeningInternal(activeLanguageTag, activePreferOnDevice)
                        }
                    }, 150L)
                    return
                }

                keepListeningUntilStopped = false
                _isListening.value = false
                _partialText.value = ""
                _errorMessage.value = mapError(error)
            }

            override fun onResults(results: Bundle?) {
                _partialText.value = ""
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.trim()
                if (!spoken.isNullOrBlank()) {
                    // Append to accumulated buffer (across continuous restarts)
                    if (accumulatedTranscript.isNotEmpty()) accumulatedTranscript.append(' ')
                    accumulatedTranscript.append(spoken)
                    onFinalTranscript(spoken)
                }
                if (keepListeningUntilStopped) {
                    mainHandler.postDelayed({
                        if (keepListeningUntilStopped) {
                            startListeningInternal(activeLanguageTag, activePreferOnDevice)
                        }
                    }, 150L)
                } else {
                    _isListening.value = false
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim()
                if (!partial.isNullOrBlank()) {
                    _partialText.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    private fun mapError(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone input."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Speech service unavailable offline for this language."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Please speak clearly and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer is busy. Please wait a moment."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected (timeout)."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Selected language pack is not available on this device."
        else -> "Speech recognition error (code $errorCode)."
    }
}
