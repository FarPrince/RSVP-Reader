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
)

fun ReadingSessionEntity.toDomain() = ReadingSession(
    id = id,
    title = title,
    sourceUrl = sourceUrl,
    text = text,
    createdAtEpochMillis = createdAtEpochMillis,
    lastChunkIndex = lastChunkIndex,
)

fun ReadingSession.toEntity() = ReadingSessionEntity(
    id = id,
    title = title,
    sourceUrl = sourceUrl,
    text = text,
    createdAtEpochMillis = createdAtEpochMillis,
    lastChunkIndex = lastChunkIndex,
)

@Dao
interface ReadingSessionDao {
    @Query("SELECT * FROM reading_sessions ORDER BY createdAtEpochMillis DESC")
    fun observeAll(): Flow<List<ReadingSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ReadingSessionEntity): Long

    @Query("UPDATE reading_sessions SET lastChunkIndex = :chunkIndex WHERE id = :id")
    suspend fun updateProgress(id: Long, chunkIndex: Int)

    @Delete
    suspend fun delete(session: ReadingSessionEntity)
}

@Database(entities = [ReadingSessionEntity::class], version = 1, exportSchema = false)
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
                ).build().also { instance = it }
            }
    }
}
