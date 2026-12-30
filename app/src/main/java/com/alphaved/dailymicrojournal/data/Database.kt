package com.alphaved.dailymicrojournal.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(indices = [Index("entryDate")])
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    /** 1 (bad) to 5 (great), null when not chosen. */
    val mood: Int?,
    /** LocalDate.toEpochDay(). */
    val entryDate: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val isFavorite: Boolean,
)

@Entity(
    foreignKeys = [ForeignKey(JournalEntry::class, ["id"], ["entryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("entryId")],
)
data class JournalPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    /** File name inside the app-private photo directory. */
    val localImagePath: String,
)

@Entity(indices = [Index(value = ["name"], unique = true)])
data class JournalTag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    primaryKeys = ["entryId", "tagId"],
    foreignKeys = [
        ForeignKey(JournalEntry::class, ["id"], ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(JournalTag::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class EntryTag(val entryId: Long, val tagId: Long)

data class EntryWithDetails(
    @Embedded val entry: JournalEntry,
    @Relation(parentColumn = "id", entityColumn = "entryId")
    val photos: List<JournalPhoto>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(EntryTag::class, parentColumn = "entryId", entityColumn = "tagId"),
    )
    val tags: List<JournalTag>,
)

@Dao
interface JournalDao {
    @Transaction
    @Query("SELECT * FROM JournalEntry ORDER BY entryDate DESC, createdAt DESC")
    fun observeAll(): Flow<List<EntryWithDetails>>

    /** The whole journal, oldest day first. */
    @Transaction
    @Query("SELECT * FROM JournalEntry ORDER BY entryDate, createdAt")
    suspend fun all(): List<EntryWithDetails>

    @Transaction
    @Query("SELECT * FROM JournalEntry WHERE id = :id")
    suspend fun find(id: Long): EntryWithDetails?

    /** Newest first. */
    @Transaction
    @Query("SELECT * FROM JournalEntry WHERE entryDate = :day ORDER BY createdAt DESC")
    suspend fun findByDay(day: Long): List<EntryWithDetails>

    @Query("SELECT localImagePath FROM JournalPhoto")
    suspend fun photoNames(): List<String>

    @Insert
    suspend fun insert(entry: JournalEntry): Long

    @Update
    suspend fun update(entry: JournalEntry)

    @Query("DELETE FROM JournalEntry WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertPhotos(photos: List<JournalPhoto>)

    @Query("DELETE FROM JournalPhoto WHERE entryId = :entryId")
    suspend fun clearPhotos(entryId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: JournalTag)

    @Query("SELECT id FROM JournalTag WHERE name = :name")
    suspend fun tagId(name: String): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun link(entryTag: EntryTag)

    @Query("DELETE FROM EntryTag WHERE entryId = :entryId")
    suspend fun clearTags(entryId: Long)

    @Query("DELETE FROM JournalTag WHERE id NOT IN (SELECT tagId FROM EntryTag)")
    suspend fun deleteUnusedTags()
}

/** Version 1 allowed one entry per day. Only the index changes; entries are untouched. */
private val AllowSeveralEntriesPerDay = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS `index_JournalEntry_entryDate`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_JournalEntry_entryDate` ON `JournalEntry` (`entryDate`)")
    }
}

/** Version 3 adds the account. Nothing that existed is touched. */
private val AddUserAccount = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `UserAccount` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`email` TEXT NOT NULL, `name` TEXT NOT NULL, `passwordHash` TEXT NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_UserAccount_email` ON `UserAccount` (`email`)")
    }
}

/** Version 4 takes the account away again. Version 3 is on phones, so the version cannot go back. */
private val RemoveUserAccount = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `UserAccount`")
    }
}

/** Version 5, never released, kept recordings in a table of their own. What was said moves into the entry's text. */
private val RemoveVoiceNotes = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.query("SELECT entryId, transcript FROM JournalVoiceNote WHERE transcript != '' ORDER BY id").use { notes ->
            while (notes.moveToNext()) {
                val words = notes.getString(1)
                db.execSQL(
                    "UPDATE JournalEntry SET content = CASE WHEN content = '' THEN ? ELSE content || char(10) || ? END " +
                        "WHERE id = ?",
                    arrayOf<Any>(words, words, notes.getLong(0)),
                )
            }
        }
        // The sound files are no longer named anywhere, so the clean-up of unused media removes them.
        db.execSQL("DROP TABLE JournalVoiceNote")
    }
}

/** Version 6 has the same tables as version 4. */
private val SkipVoiceNotes = object : Migration(4, 6) {
    override fun migrate(db: SupportSQLiteDatabase) = Unit
}

@Database(entities = [JournalEntry::class, JournalPhoto::class, JournalTag::class, EntryTag::class], version = 6)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun dao(): JournalDao

    companion object {
        fun create(context: Context) =
            Room.databaseBuilder(context, JournalDatabase::class.java, "journal.db")
                .addMigrations(AllowSeveralEntriesPerDay, AddUserAccount, RemoveUserAccount, SkipVoiceNotes, RemoveVoiceNotes)
                .build()
    }
}
