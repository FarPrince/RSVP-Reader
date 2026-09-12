package io.github.farprince.rsvpreader.data

import io.github.farprince.rsvpreader.engine.ReadingSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LibraryRepository(private val dao: ReadingSessionDao) {

    val sessions: Flow<List<ReadingSession>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun byId(id: Long): ReadingSession? = dao.byId(id)?.toDomain()

    suspend fun save(session: ReadingSession): Long = dao.upsert(session.toEntity())

    suspend fun updateProgress(id: Long, chunkIndex: Int, charOffset: Int) = dao.updateProgress(id, chunkIndex, charOffset)

    suspend fun delete(session: ReadingSession) = dao.delete(session.toEntity())
}
