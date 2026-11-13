package io.github.farprince.rsvpreader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.farprince.rsvpreader.engine.ReadingSession
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reading_sessions")
data class ReadingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceUrl: String?,
    val text: String,
    val createdAtEpochMillis: Long,
    val lastChunkIndex: Int,
    val chaptersJson: String = "",
    val firstChapterStartWord: Int = 0,
    val lastCharOffset: Int = -1,
    /** Unused. Added by a build with on-device AI summaries (since removed); kept so the schema stays at v4
     *  and a phone that already ran that build doesn't hit a Room downgrade. */
    val summary: String = "",
)

fun ReadingSessionEntity.toDomain() = ReadingSession(
    id = id,
    title = title,
    sourceUrl = sourceUrl,
    text = text,
    createdAtEpochMillis = createdAtEpochMillis,
    lastChunkIndex = lastChunkIndex,
    chaptersJson = chaptersJson,
    firstChapterStartWord = firstChapterStartWord,
    lastCharOffset = lastCharOffset,
)

fun ReadingSession.toEntity() = ReadingSessionEntity(
    id = id,
    title = title,
    sourceUrl = sourceUrl,
    text = text,
    createdAtEpochMillis = createdAtEpochMillis,
    lastChunkIndex = lastChunkIndex,
    chaptersJson = chaptersJson,
    firstChapterStartWord = firstChapterStartWord,
    lastCharOffset = lastCharOffset,
)

@Dao
interface ReadingSessionDao {
    @Query("SELECT * FROM reading_sessions ORDER BY createdAtEpochMillis DESC")
    fun observeAll(): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions WHERE id = :id")
    suspend fun byId(id: Long): ReadingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ReadingSessionEntity): Long

    @Query("UPDATE reading_sessions SET lastChunkIndex = :chunkIndex, lastCharOffset = :charOffset WHERE id = :id")
    suspend fun updateProgress(id: Long, chunkIndex: Int, charOffset: Int)

    @Delete
    suspend fun delete(session: ReadingSessionEntity)
}

/** Adds the EPUB chapter columns (v0.1.4). Existing rows get "" / 0 -- "no chapters known". */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reading_sessions ADD COLUMN chaptersJson TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE reading_sessions ADD COLUMN firstChapterStartWord INTEGER NOT NULL DEFAULT 0")
    }
}

/** Adds the chunk-size-independent resume position (v0.1.5). Existing rows get
 *  -1 -- "no char offset saved", so a resume falls back to the old
 *  lastChunkIndex-based seek for them instead of misreading -1 as a real
 *  offset. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reading_sessions ADD COLUMN lastCharOffset INTEGER NOT NULL DEFAULT -1")
    }
}

/** Adds the `summary` column (v0.1.9). It held on-device AI summaries in a build that was never released; the
 *  feature is gone but the column stays so that build's v4 database opens without a downgrade. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reading_sessions ADD COLUMN summary TEXT NOT NULL DEFAULT ''")
    }
}

@Database(entities = [ReadingSessionEntity::class], version = 4, exportSchema = false)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun readingSessionDao(): ReadingSessionDao

    companion object {
        @Volatile
        private var instance: LibraryDatabase? = null

        fun getInstance(context: Context): LibraryDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LibraryDatabase::class.java,
                    "rsvp-library.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
    }
}
