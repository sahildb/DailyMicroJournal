package com.alphaved.dailymicrojournal.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/** The rate the speech model expects. */
private const val SampleRate = 16_000

private val LoneI = Regex("\\bi\\b")

/** What was heard, piece by piece, as one line. The model writes everything in small letters. */
fun sentenceOf(pieces: List<String>) =
    pieces.filter { it.isNotBlank() }.joinToString(" ").replace(LoneI, "I").replaceFirstChar { it.uppercase() }

/** [text] with [words] carrying on from it. A new line the writer typed is left as it is. */
fun addWords(text: String, words: String) = when {
    words.isEmpty() -> text
    text.isBlank() -> words
    text.last().isWhitespace() -> text + words
    else -> "$text $words"
}

/** One of the recognizer's answers, such as {"text": "hello"}. */
private fun said(answer: String, key: String) = JSONObject(answer).optString(key)

/**
 * One go at speaking instead of typing: what the microphone hears is turned into text by [speech] as
 * it comes in. The sound itself is not stored.
 */
class Dictation(private val speech: SpeechToText) {
    var seconds by mutableIntStateOf(0)
        private set

    /** What has been made out so far. */
    var text by mutableStateOf("")
        private set

    /** True if the speech model could not be loaded, so nothing said will become text. */
    var failed by mutableStateOf(false)
        private set

    @Volatile
    private var listening = false

    @Volatile
    private var discarded = false
    private val heard = Channel<ShortArray>(Channel.UNLIMITED)
    private var writingDown: Deferred<String>? = null

    /** False if the microphone cannot be used. The caller has made sure that it is allowed. */
    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope): Boolean {
        val format = AudioFormat.ENCODING_PCM_16BIT
        val channel = AudioFormat.CHANNEL_IN_MONO
        // Room for a second, so that nothing is lost while the phone is busy loading the model.
        val room = maxOf(AudioRecord.getMinBufferSize(SampleRate, channel, format), SampleRate * 2)
        val microphone = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SampleRate, channel, format, room)
        } catch (e: IllegalArgumentException) {
            return false
        }
        if (microphone.state == AudioRecord.STATE_INITIALIZED) microphone.startRecording()
        if (microphone.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            microphone.release()
            return false
        }
        listening = true
        scope.launch(Dispatchers.IO) { listen(microphone) }
        writingDown = scope.async(Dispatchers.Default) { transcribe() }
        return true
    }

    /** Stops listening. The text is complete a moment later: see [finish]. */
    fun stop() {
        listening = false
    }

    /** Waits for the rest of the sound to be worked through and returns the whole text. */
    suspend fun finish(): String = writingDown?.await().orEmpty()

    /** Stops and forgets what was said. */
    fun discard() {
        // Not by cancelling: a model that is still loading has to arrive, to be closed.
        discarded = true
        stop()
    }

    private fun listen(microphone: AudioRecord) {
        var samples = 0L
        try {
            val buffer = ShortArray(SampleRate / 10)
            while (listening) {
                val count = microphone.read(buffer, 0, buffer.size)
                if (count <= 0) break
                heard.trySend(buffer.copyOf(count))
                samples += count
                seconds = (samples / SampleRate).toInt()
            }
        } finally {
            microphone.stop()
            microphone.release()
            heard.close()
        }
    }

    private suspend fun transcribe(): String {
        val model = speech.load()
        if (model == null) {
            failed = true
            stop()
            return ""
        }
        return try {
            recognize(model)
        } catch (e: IOException) {
            failed = true
            stop()
            ""
        } finally {
            model.close()
        }
    }

    private suspend fun recognize(model: Model): String {
        Recognizer(model, SampleRate.toFloat()).use { recognizer ->
            val pieces = mutableListOf<String>()
            for (chunk in heard) {
                if (discarded) return ""
                // True at a pause, when the words so far are settled.
                if (recognizer.acceptWaveForm(chunk, chunk.size)) {
                    pieces += said(recognizer.result, "text")
                    text = sentenceOf(pieces)
                } else {
                    text = sentenceOf(pieces + said(recognizer.partialResult, "partial"))
                }
            }
            pieces += said(recognizer.finalResult, "text")
            return sentenceOf(pieces).also { text = it }
        }
    }
}
