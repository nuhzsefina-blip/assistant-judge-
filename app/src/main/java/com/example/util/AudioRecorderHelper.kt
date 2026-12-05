package com.example.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class AudioRecorderHelper(private val context: Context) {

    private var mediaRecorder: MediaRecorder? = null
    private var currentOutputFile: File? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    @Synchronized
    fun startRecording(): Result<Unit> {
        return try {
            cancelRecording()

            val tempFile = File.createTempFile("legal_voice_", ".mp4", context.cacheDir)
            currentOutputFile = tempFile

            @Suppress("DEPRECATION")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }

            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setOutputFile(tempFile.absolutePath)
                prepare()
                start()
            }

            mediaRecorder = recorder
            _isRecording.value = true
            _amplitude.value = 0f
            Result.success(Unit)
        } catch (e: Exception) {
            cancelRecording()
            Result.failure(e)
        }
    }

    @Synchronized
    fun getMaxAmplitude(): Int {
        val recorder = mediaRecorder ?: return 0
        return try {
            val maxAmp = recorder.maxAmplitude
            val normalized = (maxAmp.toFloat() / 32767f).coerceIn(0f, 1f)
            _amplitude.value = normalized
            maxAmp
        } catch (_: Exception) {
            0
        }
    }

    @Synchronized
    fun stopRecording(): File? {
        val recorder = mediaRecorder ?: return currentOutputFile
        return try {
            recorder.stop()
            recorder.release()
            mediaRecorder = null
            _isRecording.value = false
            _amplitude.value = 0f
            currentOutputFile
        } catch (_: Exception) {
            try {
                recorder.release()
            } catch (_: Exception) {}
            mediaRecorder = null
            _isRecording.value = false
            _amplitude.value = 0f
            try {
                currentOutputFile?.delete()
            } catch (_: Exception) {}
            currentOutputFile = null
            null
        }
    }

    @Synchronized
    fun cancelRecording() {
        try {
            mediaRecorder?.stop()
        } catch (_: Exception) {}
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {}
        mediaRecorder = null
        _isRecording.value = false
        _amplitude.value = 0f

        try {
            currentOutputFile?.delete()
        } catch (_: Exception) {}
        currentOutputFile = null
    }

    companion object {
        fun fileToBase64(file: File): String {
            val bytes = file.readBytes()
            return Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }
}
