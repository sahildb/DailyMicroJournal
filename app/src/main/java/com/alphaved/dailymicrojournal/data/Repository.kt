package com.alphaved.dailymicrojournal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.math.roundToInt

/** The editable content of one entry. */
data class Draft(
    val title: String = "",
    val content: String = "",
    val mood: Int? = null,
    val isFavorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val photos: List<String> = emptyList(),
) {
    val isEmpty get() = title.isBlank() && content.isBlank() && mood == null &&
        !isFavorite && tags.isEmpty() && photos.isEmpty()

    /** Only a mood, as picked on the home screen. */
    val isMoodOnly get() = mood != null && copy(mood = null).isEmpty
}

fun EntryWithDetails.toDraft() = Draft(
    entry.title, entry.content, entry.mood, entry.isFavorite,
    tags.map { it.name }, photos.sortedBy { it.id }.map { it.localImagePath },
)

/** A feeling picked on its own is kept for the calendar and charts, but is not listed or counted as a memory. */
val EntryWithDetails.isMoment get() = !toDraft().isMoodOnly

/**
 * How a restore went: how many memories and entries were added (entries include days with only a mood),
 * how many were replaced by a newer version, and how many photos and videos the file did not have.
 */
data class Restored(val memories: Int, val entries: Int, val replaced: Int, val missing: Int)

class JournalRepository(private val context: Context, private val db: JournalDatabase) {
    private val dao = db.dao()
    private val writeLock = Mutex()
    private val photoDir get() = File(context.filesDir, "photos").apply { mkdirs() }

    val entries = dao.observeAll()

    fun photoFile(name: String) = File(photoDir, name)

    suspend fun find(id: Long): Draft? = dao.find(id)?.toDraft()

    suspend fun hasMoment(day: Long) = dao.findByDay(day).any { it.isMoment }

    /** Stores [draft] as entry [id], or as a new entry when [id] is 0. Returns the entry's id. */
    suspend fun save(id: Long, day: Long, draft: Draft): Long = writeLock.withLock {
        var removed = emptyList<String>()
        val savedId = db.withTransaction {
            val existing = if (id == 0L) null else dao.find(id)
            removed = existing?.toDraft()?.photos.orEmpty() - draft.photos.toSet()
            write(day, existing?.entry, draft)
        }
        deleteFiles(removed)
        savedId
    }

    suspend fun delete(id: Long) = writeLock.withLock {
        val files = dao.find(id)?.toDraft()?.photos.orEmpty()
        db.withTransaction {
            dao.delete(id)
            dao.deleteUnusedTags()
        }
        deleteFiles(files)
    }

    /** Picks or clears the mood of the day's latest entry, creating an entry if there is none. */
    suspend fun setMood(day: Long, mood: Int) {
        writeLock.withLock {
            db.withTransaction {
                val all = dao.findByDay(day)
                val target = all.firstOrNull { it.entry.mood != null } ?: all.firstOrNull()
                val old = target?.toDraft() ?: Draft()
                write(day, target?.entry, old.copy(mood = if (old.mood == mood) null else mood))
            }
        }
    }

    suspend fun toggleFavorite(id: Long) {
        writeLock.withLock {
            db.withTransaction {
                val item = dao.find(id) ?: return@withTransaction
                val new = item.toDraft().let { it.copy(isFavorite = !it.isFavorite) }
                // A heart alone is not worth keeping, but a tap in a list must not delete the entry.
                if (!new.isEmpty) write(item.entry.entryDate, item.entry, new)
            }
        }
    }

    /** Removes media no entry uses, left behind when the app was closed before saving. */
    suspend fun removeOrphans() {
        val used = dao.photoNames().toSet()
        // Recent files may belong to a form that is still open.
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        withContext(Dispatchers.IO) {
            photoDir.listFiles()?.filter { it.name !in used && it.lastModified() < cutoff }?.forEach { it.delete() }
        }
    }

    /** The entries that count as memories, without the days that only have a mood. */
    suspend fun memories(): List<SavedEntry> = dao.all().filter { it.isMoment }.map { it.toSaved() }

    /** Writes the whole journal to [out]. Returns how many photos and videos could not be found. */
    suspend fun backUp(out: OutputStream): Int = writeLock.withLock {
        val entries = dao.all().map { it.toSaved() }
        withContext(Dispatchers.IO) { writeBackup(out, entries, ::photoFile) }
    }

    /** Adds what a backup holds to the journal. Nothing is removed; see [planRestore]. */
    suspend fun restore(input: InputStream): Restored = writeLock.withLock {
        val backup = withContext(Dispatchers.IO) { readBackup(input, ::photoFile) }
        try {
            db.withTransaction {
                val plan = planRestore(dao.all().map { it.entry }, backup.entries)
                plan.add.forEach { write(it.day, null, it.draft, it.updatedAt, it.createdAt) }
                plan.replace.forEach { (id, saved) ->
                    write(saved.day, dao.find(id)!!.entry, saved.draft, saved.updatedAt, saved.createdAt)
                }
                Restored(plan.add.count { !it.draft.isMoodOnly }, plan.add.size, plan.replace.size, backup.missing)
            }
        } catch (e: Throwable) {
            backup.added.forEach { it.delete() }
            throw e
        }
    }

    /** An entry that ends up empty is removed. Returns the entry's id, or 0 if there is none. */
    private suspend fun write(
        day: Long,
        existing: JournalEntry?,
        draft: Draft,
        updatedAt: Long = System.currentTimeMillis(),
        createdAt: Long = existing?.createdAt ?: updatedAt,
    ): Long {
        if (draft.isEmpty) {
            existing?.let { dao.delete(it.id) }
            dao.deleteUnusedTags()
            return 0
        }
        val entry = JournalEntry(
            existing?.id ?: 0, draft.title, draft.content, draft.mood, day,
            createdAt, updatedAt, draft.isFavorite,
        )
        val id = if (existing == null) dao.insert(entry) else entry.id.also { dao.update(entry) }
        dao.clearPhotos(id)
        dao.insertPhotos(draft.photos.map { JournalPhoto(entryId = id, localImagePath = it) })
        dao.clearTags(id)
        draft.tags.forEach { name ->
            dao.insertTag(JournalTag(name = name))
            dao.link(EntryTag(id, dao.tagId(name)))
        }
        dao.deleteUnusedTags()
        return id
    }

    /** Copies a picked photo or video into private storage. Null if it could not be read. */
    suspend fun importMedia(uri: Uri): String? {
        val type = context.contentResolver.getType(uri).orEmpty()
        return if (type.startsWith("video/")) importVideo(uri, type) else importPhoto(uri)
    }

    private suspend fun importVideo(uri: Uri, type: String): String? = withContext(Dispatchers.IO) {
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "mp4"
        val name = "${UUID.randomUUID()}.$extension"
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                photoFile(name).outputStream().use { input.copyTo(it) }
            }
            name
        }.onFailure { photoFile(name).delete() }.getOrNull()
    }

    /** Copies a picked image into private storage, upright and at most about 2048px. Null if unreadable. */
    private suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }!!
            val degrees = resolver.openInputStream(uri)!!.use { ExifInterface(it).rotationDegrees }
            val upright = if (degrees == 0) bitmap else Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height,
                Matrix().apply { postRotate(degrees.toFloat()) }, true,
            )
            writePhoto(upright)
        }.getOrNull()
    }

    /** Writes [bitmap] as a new photo and returns its name. */
    private fun writePhoto(bitmap: Bitmap): String {
        val name = "${UUID.randomUUID()}.jpg"
        photoFile(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return name
    }

    /**
     * Copies part of a stored photo to a new one, the sides given as fractions of its width and height.
     * Null if that failed.
     */
    suspend fun cropPhoto(name: String, left: Float, top: Float, right: Float, bottom: Float): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val whole = BitmapFactory.decodeFile(photoFile(name).path)!!
                val x = (left * whole.width).roundToInt().coerceIn(0, whole.width - 1)
                val y = (top * whole.height).roundToInt().coerceIn(0, whole.height - 1)
                val width = ((right - left) * whole.width).roundToInt().coerceIn(1, whole.width - x)
                val height = ((bottom - top) * whole.height).roundToInt().coerceIn(1, whole.height - y)
                writePhoto(Bitmap.createBitmap(whole, x, y, width, height))
            }.getOrNull()
        }

    fun deleteFiles(names: List<String>) = names.forEach { photoFile(it).delete() }
}
