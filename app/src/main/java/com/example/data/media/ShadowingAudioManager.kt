package com.example.data.media

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class ShadowingState(
    val isVisible: Boolean = false,
    val isRecording: Boolean = false,
    val hasRecording: Boolean = false,
    val isPlayingBackSelf: Boolean = false,
    val isListeningSpeechCheck: Boolean = false,
    val recognizedTranscript: String = "",
    val statusNote: String = "Tap record and repeat the current line"
)

class ShadowingAudioManager(private val context: Context) {

    private val _state = MutableStateFlow(ShadowingState())
    val state: StateFlow<ShadowingState> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private val recordingFile: File
        get() = File(context.cacheDir, "shadowing_clip.m4a")

    fun toggleVisibility() {
        val next = !_state.value.isVisible
        if (!next) {
            stopRecording()
            stopSelfPlayback()
            stopSpeechCheck()
        }
        _state.value = _state.value.copy(isVisible = next)
    }

    fun startRecording() {
        stopSelfPlayback()
        stopSpeechCheck()
        if (recordingFile.exists()) recordingFile.delete()

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        runCatching {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(96000)
            mr.setOutputFile(recordingFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            _state.value = _state.value.copy(
                isRecording = true,
                hasRecording = false,
                recognizedTranscript = "",
                statusNote = "Recording... tap stop when finished"
            )
        }.onFailure { err ->
            runCatching { mr.release() }
            recorder = null
            _state.value = _state.value.copy(
                isRecording = false,
                statusNote = err.message ?: "Unable to start microphone recording"
            )
        }
    }

    fun stopRecording() {
        val mr = recorder ?: return
        runCatching {
            mr.stop()
        }
        runCatching {
            mr.release()
        }
        recorder = null
        val exists = recordingFile.exists() && recordingFile.length() > 0L
        _state.value = _state.value.copy(
            isRecording = false,
            hasRecording = exists,
            statusNote = if (exists) "Recorded. Compare your voice against the clip." else "Recording discarded"
        )
    }

    fun toggleSelfPlayback() {
        if (_state.value.isPlayingBackSelf) {
            stopSelfPlayback()
            return
        }
        if (!recordingFile.exists()) return
        stopSelfPlayback()

        val mp = MediaPlayer()
        runCatching {
            mp.setDataSource(recordingFile.absolutePath)
            mp.setOnCompletionListener {
                stopSelfPlayback()
            }
            mp.prepare()
            mp.start()
            player = mp
            _state.value = _state.value.copy(
                isPlayingBackSelf = true,
                statusNote = "Playing your recording..."
            )
        }.onFailure {
            runCatching { mp.release() }
            player = null
            _state.value = _state.value.copy(isPlayingBackSelf = false)
        }
    }

    fun stopSelfPlayback() {
        player?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        player = null
        if (_state.value.isPlayingBackSelf) {
            _state.value = _state.value.copy(
                isPlayingBackSelf = false,
                statusNote = "Ready to compare"
            )
        }
    }

    fun startSpeechCheck(bcp47Language: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                statusNote = "On-device SpeechRecognizer unavailable on this device"
            )
            return
        }
        stopRecording()
        stopSelfPlayback()
        stopSpeechCheck()

        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(
                    isListeningSpeechCheck = true,
                    recognizedTranscript = "",
                    statusNote = "Listening ($bcp47Language)..."
                )
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                _state.value = _state.value.copy(
                    isListeningSpeechCheck = false,
                    statusNote = "Speech check ended (code $error)"
                )
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = matches?.firstOrNull().orEmpty()
                _state.value = _state.value.copy(
                    isListeningSpeechCheck = false,
                    recognizedTranscript = top,
                    statusNote = if (top.isNotBlank()) "Heard: $top" else "No speech matched"
                )
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    _state.value = _state.value.copy(recognizedTranscript = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47Language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        sr.startListening(intent)
    }

    fun stopSpeechCheck() {
        speechRecognizer?.let {
            runCatching { it.stopListening() }
            runCatching { it.destroy() }
        }
        speechRecognizer = null
        if (_state.value.isListeningSpeechCheck) {
            _state.value = _state.value.copy(isListeningSpeechCheck = false)
        }
    }

    fun release() {
        stopRecording()
        stopSelfPlayback()
        stopSpeechCheck()
    }
}
