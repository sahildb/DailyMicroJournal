package com.alphaved.dailymicrojournal

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Gets photos and videos from other apps into the open form. It lives on the activity, not on a screen,
 * so a result still arrives if the app locked, or Android closed it, while the camera was open.
 */
class MediaImporter(private val activity: ComponentActivity) {
    private var session = ""
    private var capture: String? = null

    private val gallery = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) return@registerForActivityResult
        val clip = data.clipData
        add(if (clip != null) List(clip.itemCount) { clip.getItemAt(it).uri } else listOfNotNull(data.data))
    }
    private val picker = activity.registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10), ::add)
    private val files = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), ::add)
    private val photoCamera = activity.registerForActivityResult(ActivityResultContracts.TakePicture(), ::captured)
    private val videoCamera = activity.registerForActivityResult(ActivityResultContracts.CaptureVideo(), ::captured)

    /** Call from onCreate, after super. */
    fun restore() {
        val registry = activity.savedStateRegistry
        registry.consumeRestoredStateForKey(KEY)?.let {
            session = it.getString("session").orEmpty()
            capture = it.getString("capture")
        }
        registry.registerSavedStateProvider(KEY) {
            Bundle().apply {
                putString("session", session)
                putString("capture", capture)
            }
        }
    }

    fun fromGallery(session: String) = launch(
        session,
        gallery,
        Intent(Intent.ACTION_PICK)
            .setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, MIME_TYPES)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
    )

    fun fromPhotoPicker(session: String) =
        launch(session, picker, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))

    fun fromFiles(session: String) = launch(session, files, MIME_TYPES)

    fun takePhoto(session: String) = launch(session, photoCamera, captureTarget("jpg"))

    fun recordVideo(session: String) = launch(session, videoCamera, captureTarget("mp4"))

    private fun <T> launch(session: String, launcher: ActivityResultLauncher<T>, input: T) {
        this.session = session
        try {
            launcher.launch(input)
        } catch (e: ActivityNotFoundException) {
            toast("No app on this phone can do that")
        }
    }

    private fun captureTarget(extension: String): Uri {
        val folder = File(activity.cacheDir, "captures").apply { mkdirs() }
        val file = File(folder, "${UUID.randomUUID()}.$extension")
        capture = file.name
        return uriFor(file)
    }

    private fun uriFor(file: File) = FileProvider.getUriForFile(activity, "${activity.packageName}.files", file)

    private fun captured(saved: Boolean) {
        val file = File(activity.cacheDir, "captures/${capture ?: return}")
        capture = null
        // A cancelled capture can still leave a file behind, for example a video the user rejected.
        if (saved && file.length() > 0) add(listOf(uriFor(file))) { file.delete() } else file.delete()
    }

    private fun add(uris: List<Uri>) = add(uris) {}

    private fun add(uris: List<Uri>, done: () -> Unit) {
        if (uris.isEmpty()) return
        val app = activity.application as JournalApp
        val target = session
        app.imports.value = Imports(target, busy = true)
        app.scope.launch {
            // Nothing is added to the journal here; the form does that when the user saves.
            val names = uris.mapNotNull { app.repository.importMedia(it) }
            app.imports.value = Imports(target, files = names)
            if (names.size < uris.size) toast("Some items could not be added")
            done()
        }
    }

    private fun toast(message: String) =
        Toast.makeText(activity.applicationContext, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val KEY = "media-importer"
        val MIME_TYPES = arrayOf("image/*", "video/*")
    }
}
