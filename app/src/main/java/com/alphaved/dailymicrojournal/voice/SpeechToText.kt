package com.alphaved.dailymicrojournal.voice

import android.content.Context
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model

/** The model in assets/speech. A newer one needs a new name, so that it is copied out again. */
private const val ModelName = "en-us-0.15"

/**
 * The speech model that comes with the app. It turns speech into text on the phone: the sound is not
 * sent anywhere.
 */
class SpeechToText(private val context: Context) {
    /** The app only carries an English model. */
    val available get() = Locale.getDefault().language == "en"

    /**
     * Loads the model, which takes a few seconds. The caller closes it. Null if the phone's language
     * has none, or it cannot be loaded.
     */
    suspend fun load(): Model? = withContext(Dispatchers.IO) {
        if (!available) return@withContext null
        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            Model(unpack().path)
        } catch (e: Exception) {
            null
        } catch (e: LinkageError) {
            // The phone's processor is one the library has no code for.
            null
        }
    }

    /** The library reads the model from files, so it is copied out of the app package the first time. */
    @Synchronized
    private fun unpack(): File {
        // Not backed up and not moved to a new phone: it comes with the app.
        val folder = File(context.noBackupFilesDir, "speech/$ModelName")
        val done = File(folder, "done")
        if (!done.exists()) {
            folder.deleteRecursively()
            copy("speech/$ModelName", folder)
            done.createNewFile()
        }
        return folder
    }

    private fun copy(asset: String, to: File) {
        // A file has nothing listed under it.
        val inside = context.assets.list(asset).orEmpty()
        if (inside.isEmpty()) {
            to.parentFile?.mkdirs()
            context.assets.open(asset).use { input -> to.outputStream().use { input.copyTo(it) } }
        } else {
            inside.forEach { copy("$asset/$it", File(to, it)) }
        }
    }
}
