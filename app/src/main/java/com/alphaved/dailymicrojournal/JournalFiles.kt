package com.alphaved.dailymicrojournal

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.alphaved.dailymicrojournal.data.BackupException
import com.alphaved.dailymicrojournal.data.Restored
import com.alphaved.dailymicrojournal.data.writePdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** How the last export, backup or restore is going, for the Settings screen to show. */
sealed interface FileTask {
    data object Idle : FileTask
    data class Working(val message: String) : FileTask
    data class Done(val title: String, val message: String) : FileTask
}

/**
 * Saves the journal to a file the person chooses, and reads a backup back. It lives on the activity, like
 * [MediaImporter], so the answer still arrives if Android closed the app while the file screen was open.
 */
class JournalFiles(private val activity: ComponentActivity) {
    private val app get() = activity.application as JournalApp

    private val newPdf =
        activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            uri?.let(::savePdf)
        }
    private val newBackup =
        activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            uri?.let(::saveBackup)
        }
    private val oldBackup =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::readFrom) }

    fun exportPdf() = launch(newPdf, "Moment-journal-${LocalDate.now()}.pdf")

    fun backUp() = launch(newBackup, "Moment-backup-${LocalDate.now()}.zip")

    // Some file apps do not know a zip for what it is.
    fun restore() =
        launch(oldBackup, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))

    private fun <T> launch(launcher: ActivityResultLauncher<T>, input: T) {
        try {
            launcher.launch(input)
        } catch (e: ActivityNotFoundException) {
            app.fileTask.value = FileTask.Done("Can't open files", "No app on this phone can choose a file.")
        }
    }

    private fun savePdf(uri: Uri) = run("Creating PDF…", "PDF saved", "PDF not saved", created = uri) {
        val memories = app.repository.memories()
        withContext(Dispatchers.IO) {
            output(uri).use { writePdf(app, it, memories, app.repository::photoFile) }
        }
        "Your journal is now in the file you chose."
    }

    private fun saveBackup(uri: Uri) = run("Saving backup…", "Backup saved", "Backup not saved", created = uri) {
        val missing = output(uri).use { app.repository.backUp(it) }
        if (missing == 0) "Your journal is now in the file you chose."
        else "Saved, but $missing photos or videos could not be found on this phone."
    }

    private fun readFrom(uri: Uri) = run("Restoring…", "Backup restored", "Not restored") {
        app.contentResolver.openInputStream(uri)!!.use { summary(app.repository.restore(it)) }
    }

    private fun summary(restored: Restored): String {
        fun memories(count: Int) = if (count == 1) "1 memory" else "$count memories"
        if (restored.entries == 0 && restored.replaced == 0) return "Everything in this backup is already in your journal."
        return listOfNotNull(
            "Added ${memories(restored.memories)}.".takeIf { restored.memories > 0 },
            "Updated ${memories(restored.replaced)}.".takeIf { restored.replaced > 0 },
            "Your moods were restored.".takeIf { restored.memories == 0 && restored.replaced == 0 },
            "Some photos or videos were not in the file.".takeIf { restored.missing > 0 },
        ).joinToString(" ")
    }

    private fun output(uri: Uri) = app.contentResolver.openOutputStream(uri, "wt")!!

    /** Runs [work] in the background. [created] is the file made for it, removed again if it fails. */
    private fun run(working: String, done: String, failed: String, created: Uri? = null, work: suspend () -> String) {
        app.fileTask.value = FileTask.Working(working)
        app.scope.launch {
            app.fileTask.value = try {
                FileTask.Done(done, work())
            } catch (e: Throwable) {
                // A half-written file would look like a good one.
                created?.let { runCatching { DocumentsContract.deleteDocument(app.contentResolver, it) } }
                val reason = when {
                    e is BackupException -> e.message.orEmpty()
                    created == null -> "The file could not be read. Nothing in your journal was changed."
                    else -> "The file could not be written. Check that there is enough free space."
                }
                FileTask.Done(failed, reason)
            }
        }
    }
}
