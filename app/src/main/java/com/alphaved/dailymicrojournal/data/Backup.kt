package com.alphaved.dailymicrojournal.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.DateTimeException
import java.time.LocalDate
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One entry as it goes into a file: its date, what was written, and when it was made and last changed. */
data class SavedEntry(val day: Long, val createdAt: Long, val updatedAt: Long, val draft: Draft)

fun EntryWithDetails.toSaved() = SavedEntry(entry.entryDate, entry.createdAt, entry.updatedAt, toDraft())

/** A backup that cannot be used. The message is shown to the person. */
class BackupException(message: String) : Exception(message)

// A backup is a zip: the entries in journal.json, then their photos and videos in media/.
private const val Index = "journal.json"
private const val MediaFolder = "media/"
private const val Format = 1

/** A plain file name. A backup can come from anywhere, so a path in it must not be followed. */
private val MediaName = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")

/** Writes [entries] and their media to [out]. Returns how many photos and videos could not be found. */
fun writeBackup(out: OutputStream, entries: List<SavedEntry>, media: (String) -> File): Int {
    var missing = 0
    ZipOutputStream(out.buffered()).use { zip ->
        zip.putNextEntry(ZipEntry(Index))
        zip.write(encode(entries).toByteArray())
        zip.closeEntry()
        // Photos and videos are compressed already.
        zip.setLevel(Deflater.NO_COMPRESSION)
        entries.flatMap { it.draft.photos }.distinct().forEach { name ->
            val file = media(name)
            if (!file.isFile) {
                missing++
                return@forEach
            }
            zip.putNextEntry(ZipEntry(MediaFolder + name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    return missing
}

/** What a backup held. [added] are the media files that were not on this phone before. */
class ReadBackup(val entries: List<SavedEntry>, val added: List<File>, val missing: Int)

/**
 * Reads a backup, copying its photos and videos to where [media] puts them. A file that is already there
 * is left alone, as a name is never used twice. Nothing stays behind if reading fails.
 */
fun readBackup(input: InputStream, media: (String) -> File): ReadBackup {
    val added = mutableListOf<File>()
    try {
        ZipInputStream(input.buffered()).use { zip ->
            if (zip.nextEntry?.name != Index) throw BackupException("This file is not a Moment backup.")
            val entries = decode(zip.readBytes().decodeToString())
            val wanted = entries.flatMapTo(HashSet()) { it.draft.photos }
            while (true) {
                val next = zip.nextEntry ?: break
                val name = next.name.removePrefix(MediaFolder)
                if (name == next.name || name !in wanted) continue
                val file = media(name)
                if (file.exists()) continue
                // Copied under another name first, so that half a file is never taken for the real one.
                val part = File(file.path + ".part")
                try {
                    part.outputStream().use { zip.copyTo(it) }
                    if (!part.renameTo(file)) throw IOException("Could not store $name")
                } finally {
                    part.delete()
                }
                added += file
            }
            val found = wanted.filterTo(HashSet()) { media(it).isFile }
            val usable = entries.map { it.copy(draft = it.draft.copy(photos = it.draft.photos.filter(found::contains))) }
            return ReadBackup(usable, added, wanted.size - found.size)
        }
    } catch (e: Throwable) {
        added.forEach { it.delete() }
        throw e
    }
}

/** What restoring does: the entries to add, and those on this phone (by id) to replace with a newer version. */
data class RestorePlan(val add: List<SavedEntry>, val replace: Map<Long, SavedEntry>)

/**
 * An entry is known by the moment it was created. Nothing is ever taken away, and an entry on the phone
 * only changes if the backup's version was written later.
 */
fun planRestore(onPhone: List<JournalEntry>, backup: List<SavedEntry>): RestorePlan {
    val known = onPhone.associateBy { it.createdAt }
    // Saving an empty draft deletes an entry, so those are left out.
    val usable = backup.filterNot { it.draft.isEmpty }
    return RestorePlan(
        add = usable.filter { it.createdAt !in known },
        replace = usable.mapNotNull { saved ->
            known[saved.createdAt]?.takeIf { saved.updatedAt > it.updatedAt }?.let { it.id to saved }
        }.toMap(),
    )
}

private fun encode(entries: List<SavedEntry>): String = JSONObject()
    .put("app", "Moment")
    .put("format", Format)
    .put(
        "entries",
        JSONArray(
            entries.map {
                JSONObject()
                    .put("day", it.day)
                    .put("createdAt", it.createdAt)
                    .put("updatedAt", it.updatedAt)
                    .put("title", it.draft.title)
                    .put("content", it.draft.content)
                    // Left out when no mood was chosen.
                    .put("mood", it.draft.mood)
                    .put("favorite", it.draft.isFavorite)
                    .put("tags", JSONArray(it.draft.tags))
                    .put("photos", JSONArray(it.draft.photos))
            },
        ),
    )
    .toString()

private fun decode(text: String): List<SavedEntry> {
    val damaged = "This backup is damaged and cannot be read."
    return try {
        val root = JSONObject(text)
        if (root.optString("app") != "Moment") throw BackupException("This file is not a Moment backup.")
        if (root.getInt("format") > Format) {
            throw BackupException("This backup was made by a newer version of Moment. Update the app first.")
        }
        val list = root.getJSONArray("entries")
        List(list.length()) { index ->
            val item = list.getJSONObject(index)
            SavedEntry(
                // A date that does not exist would stop the app every time it showed the entry.
                day = item.getLong("day").also { LocalDate.ofEpochDay(it) },
                createdAt = item.getLong("createdAt"),
                updatedAt = item.getLong("updatedAt"),
                draft = Draft(
                    title = item.getString("title"),
                    content = item.getString("content"),
                    mood = item.optInt("mood").takeIf { it in 1..5 },
                    isFavorite = item.getBoolean("favorite"),
                    tags = item.getJSONArray("tags").strings().filter { it.isNotBlank() }.distinct(),
                    photos = item.getJSONArray("photos").strings().filter(MediaName::matches).distinct(),
                ),
            )
        }
    } catch (e: JSONException) {
        throw BackupException(damaged)
    } catch (e: DateTimeException) {
        throw BackupException(damaged)
    }
}

private fun JSONArray.strings() = List(length()) { getString(it) }
