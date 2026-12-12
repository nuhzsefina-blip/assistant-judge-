package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File

private const val TAG = "AudioHelper"
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // Stay safely under Gemini 20MB limit

data class LoadedAudioData(
    val bytes: ByteArray,
    val mimeType: String,
    val displayName: String
)

object AudioPermissionHelper {
    fun hasRecordAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
}

class VoiceRecorderController {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun startRecording(context: Context): Result<File> {
        stopSilently()
        return runCatching {
            val dir = File(context.cacheDir, "voice_recordings").apply { mkdirs() }
            val file = File(dir, "rec_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = file
            file
        }.onFailure { err ->
            Log.e(TAG, "Failed to start audio recording", err)
            stopSilently()
        }
    }

    fun stopRecording(): File? {
        val currentFile = outputFile
        val mr = recorder
        recorder = null
        outputFile = null
        if (mr == null || currentFile == null) return null

        return try {
            mr.stop()
            mr.release()
            if (currentFile.exists() && currentFile.length() > 512L) {
                currentFile
            } else {
                currentFile.delete()
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Recorder stop error (recording may be too short)", e)
            runCatching { mr.release() }
            if (currentFile.exists() && currentFile.length() > 1024L) {
                currentFile
            } else {
                currentFile.delete()
                null
            }
        }
    }

    fun stopSilently() {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        if (file != null && file.exists()) {
            runCatching { file.delete() }
        }
    }
}

class AudioPlaybackController {
    private var mediaPlayer: MediaPlayer? = null
    private var tempPlaybackFile: File? = null
    private var isPrepared: Boolean = false
    private var isPaused: Boolean = false

    fun playWavBytes(
        context: Context,
        wavBytes: ByteArray,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        try {
            val dir = File(context.cacheDir, "tts_playback").apply { mkdirs() }
            val wavFile = File(dir, "reply_${System.currentTimeMillis()}.wav").apply {
                writeBytes(wavBytes)
            }
            tempPlaybackFile = wavFile

            val player = MediaPlayer().apply {
                setDataSource(wavFile.absolutePath)
                setOnPreparedListener { mp ->
                    isPrepared = true
                    isPaused = false
                    onStarted()
                    mp.start()
                }
                setOnCompletionListener {
                    stop()
                    onCompleted()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stop()
                    onError("የድምፅ ማጫወቻ ስህተት ተከስቷል።")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Failed playing WAV bytes", e)
            stop()
            onError(e.localizedMessage ?: "ድምፁን ማጫወት አልተቻለም።")
        }
    }

    fun pause(): Boolean {
        val mp = mediaPlayer ?: return false
        if (!isPrepared || isPaused) return false
        return runCatching {
            if (mp.isPlaying) {
                mp.pause()
                isPaused = true
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun resume(): Boolean {
        val mp = mediaPlayer ?: return false
        if (!isPrepared || !isPaused) return false
        return runCatching {
            mp.start()
            isPaused = false
            true
        }.getOrDefault(false)
    }

    fun stop() {
        isPrepared = false
        isPaused = false
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        tempPlaybackFile?.let { file ->
            runCatching { file.delete() }
        }
        tempPlaybackFile = null
    }
}

object AudioFileReader {
    fun readFromUri(context: Context, uri: Uri): Result<LoadedAudioData> = runCatching {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(context, uri) ?: "audio_${System.currentTimeMillis()}"
        val rawMime = resolver.getType(uri).orEmpty().lowercase()
        val mimeType = normalizeGeminiAudioMime(rawMime, displayName)

        val bytes = resolver.openInputStream(uri)?.use { stream ->
            val data = stream.readBytes()
            if (data.isEmpty()) {
                error("የተመረጠው የድምፅ ፋይል ባዶ ነው።")
            }
            if (data.size > MAX_INLINE_AUDIO_BYTES) {
                error("የድምፅ ፋይሉ ከ 18MB በላይ ነው፤ እባክዎ አጠር ያለ ፋይል ይምረጡ።")
            }
            data
        } ?: error("የድምፅ ፋይሉን መክፈት አልተቻለም።")

        LoadedAudioData(
            bytes = bytes,
            mimeType = mimeType,
            displayName = displayName
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private fun normalizeGeminiAudioMime(mime: String, fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            mime == "audio/mp4" || mime == "audio/m4a" || mime == "audio/x-m4a" || ext == "m4a" -> "audio/mp4"
            mime == "audio/mpeg" || mime == "audio/mp3" || ext == "mp3" -> "audio/mp3"
            mime == "audio/wav" || mime == "audio/x-wav" || ext == "wav" -> "audio/wav"
            mime == "audio/aac" || ext == "aac" -> "audio/aac"
            mime == "audio/ogg" || mime == "audio/opus" || ext == "ogg" || ext == "opus" -> "audio/opus"
            mime == "audio/flac" || ext == "flac" -> "audio/flac"
            mime == "audio/webm" || ext == "webm" -> "audio/webm"
            mime.startsWith("audio/") -> mime
            else -> "audio/mp4"
        }
    }
}
