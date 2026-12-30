package com.alphaved.dailymicrojournal

import com.alphaved.dailymicrojournal.data.BackupException
import com.alphaved.dailymicrojournal.data.Draft
import com.alphaved.dailymicrojournal.data.JournalEntry
import com.alphaved.dailymicrojournal.data.SavedEntry
import com.alphaved.dailymicrojournal.data.planRestore
import com.alphaved.dailymicrojournal.data.readBackup
import com.alphaved.dailymicrojournal.data.writeBackup
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val written = SavedEntry(
        day = 20_000, createdAt = 5, updatedAt = 9,
        draft = Draft("A walk", "Line one\nLine \"two\" 😀", 4, true, listOf("park"), listOf("a.jpg", "b.mp4")),
    )
    private val moodOnly = SavedEntry(20_001, 6, 6, Draft(mood = 1))
    private val plain = SavedEntry(20_002, 7, 7, Draft(title = "No mood"))

    private fun backup(entries: List<SavedEntry>, from: File) =
        ByteArrayOutputStream().also { out -> writeBackup(out, entries) { File(from, it) } }.toByteArray()

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }.toByteArray()

    @Test
    fun backupComesBackAsItWas() {
        val from = folder.newFolder("from")
        File(from, "a.jpg").writeBytes(byteArrayOf(1, 2, 3))
        File(from, "b.mp4").writeBytes(ByteArray(100_000) { it.toByte() })
        val to = folder.newFolder("to")

        val read = readBackup(backup(listOf(written, moodOnly, plain), from).inputStream()) { File(to, it) }

        assertEquals(listOf(written, moodOnly, plain), read.entries)
        assertEquals(0, read.missing)
        assertEquals(setOf("a.jpg", "b.mp4"), to.list()!!.toSet())
        assertArrayEquals(File(from, "b.mp4").readBytes(), File(to, "b.mp4").readBytes())
    }

    @Test
    fun aPhotoThatIsNotThereIsLeftOut() {
        val from = folder.newFolder("from")
        File(from, "a.jpg").writeBytes(byteArrayOf(1))
        val to = folder.newFolder("to")

        val read = readBackup(backup(listOf(written), from).inputStream()) { File(to, it) }

        assertEquals(1, read.missing)
        assertEquals(listOf("a.jpg"), read.entries.single().draft.photos)
    }

    @Test
    fun aFileAlreadyOnThePhoneIsKept() {
        val from = folder.newFolder("from")
        File(from, "a.jpg").writeBytes(byteArrayOf(1))
        val to = folder.newFolder("to")
        File(to, "a.jpg").writeBytes(byteArrayOf(9))

        val read = readBackup(backup(listOf(written), from).inputStream()) { File(to, it) }

        assertEquals(emptyList<File>(), read.added)
        assertArrayEquals(byteArrayOf(9), File(to, "a.jpg").readBytes())
    }

    @Test
    fun aCutOffBackupLeavesNothingBehind() {
        val from = folder.newFolder("from")
        File(from, "a.jpg").writeBytes(byteArrayOf(1))
        File(from, "b.mp4").writeBytes(ByteArray(100_000) { it.toByte() })
        val to = folder.newFolder("to")
        val whole = backup(listOf(written), from)

        assertThrows(Exception::class.java) {
            readBackup(whole.copyOf(whole.size / 2).inputStream()) { File(to, it) }
        }
        assertEquals(emptyList<String>(), to.list()!!.toList())
    }

    @Test
    fun otherFilesAreRefused() {
        val to = folder.newFolder("to")
        listOf(
            "not a zip".toByteArray(),
            zip("holiday.txt" to "hello"),
            zip("journal.json" to "{}"),
            zip("journal.json" to """{"app":"Moment","format":99,"entries":[]}"""),
            zip("journal.json" to """{"app":"Moment","format":1,"entries":[{"day":1}]}"""),
        ).forEach { bytes ->
            assertThrows(BackupException::class.java) { readBackup(bytes.inputStream()) { File(to, it) } }
        }
    }

    @Test
    fun aBackupCannotWriteOutsideThePhotoFolder() {
        val to = folder.newFolder("to")
        val entry = """{"day":1,"createdAt":1,"updatedAt":1,"title":"t","content":"","favorite":false,""" +
            """"tags":[],"photos":["../escaped.jpg"]}"""
        val bytes = zip(
            "journal.json" to """{"app":"Moment","format":1,"entries":[$entry]}""",
            "media/../escaped.jpg" to "x",
        )

        val read = readBackup(bytes.inputStream()) { File(to, it) }

        assertEquals(emptyList<String>(), read.entries.single().draft.photos)
        assertEquals(false, File(folder.root, "escaped.jpg").exists())
    }

    @Test
    fun restoringAddsAndUpdatesButNeverTakesAway() {
        fun onPhone(id: Long, createdAt: Long, updatedAt: Long) =
            JournalEntry(id, "phone", "", null, 20_000, createdAt, updatedAt, false)
        val older = SavedEntry(1, createdAt = 10, updatedAt = 20, draft = Draft(title = "older"))
        val same = SavedEntry(1, createdAt = 11, updatedAt = 30, draft = Draft(title = "same"))
        val newer = SavedEntry(1, createdAt = 12, updatedAt = 40, draft = Draft(title = "newer"))
        val new = SavedEntry(1, createdAt = 13, updatedAt = 13, draft = Draft(title = "new"))
        val empty = SavedEntry(1, createdAt = 12, updatedAt = 99, draft = Draft())

        val plan = planRestore(
            listOf(onPhone(1, 10, 25), onPhone(2, 11, 30), onPhone(3, 12, 35), onPhone(4, 14, 1)),
            listOf(older, same, newer, new, empty),
        )

        assertEquals(listOf(new), plan.add)
        assertEquals(mapOf(3L to newer), plan.replace)
    }
}
