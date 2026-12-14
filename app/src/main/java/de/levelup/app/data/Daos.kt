package de.levelup.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM events WHERE epochDay BETWEEN :fromDay AND :toDay ORDER BY epochDay, minuteOfDay, id")
    fun observeRange(fromDay: Long, toDay: Long): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE id = :id")
    fun observe(id: Long): Flow<EventEntity?>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun get(id: Long): EventEntity?

    @Query("SELECT * FROM events WHERE seriesId = :seriesId ORDER BY epochDay, minuteOfDay, id")
    suspend fun forSeries(seriesId: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE seriesId = :seriesId ORDER BY epochDay, minuteOfDay, id")
    fun observeSeriesEvents(seriesId: Long): Flow<List<EventEntity>>

    @Insert
    suspend fun insert(event: EventEntity): Long

    @Insert
    suspend fun insertAll(events: List<EventEntity>): List<Long>

    @Update
    suspend fun update(event: EventEntity)

    @Update
    suspend fun updateAll(events: List<EventEntity>)

    @Query("DELETE FROM events WHERE id IN (:ids)")
    suspend fun deleteIdsChunk(ids: List<Long>)

    @Query(
        "SELECT * FROM events WHERE reminderEnabled = 1 AND isDone = 0 AND epochDay >= :fromDay " +
            "ORDER BY epochDay, minuteOfDay LIMIT :limit",
    )
    suspend fun reminderCandidates(fromDay: Long, limit: Int): List<EventEntity>

    @Query("UPDATE events SET lastNotifiedTrigger = :trigger WHERE id = :id")
    suspend fun markNotified(id: Long, trigger: Long)

    @Query("UPDATE events SET isDone = :done, updatedAt = :now WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean, now: Long)

    @Query("UPDATE events SET reminderEnabled = :enabled, updatedAt = :now WHERE id = :id")
    suspend fun setReminderEnabled(id: Long, enabled: Boolean, now: Long)

    @Query("SELECT COUNT(*) FROM events")
    fun observeCount(): Flow<Int>
}

suspend fun EventDao.deleteIds(ids: Collection<Long>) {
    // SQLite erlaubt max. 999 Parameter pro Statement
    ids.chunked(500).forEach { deleteIdsChunk(it) }
}

@Dao
interface SeriesDao {
    @Insert
    suspend fun insert(series: SeriesEntity): Long

    @Update
    suspend fun update(series: SeriesEntity)

    @Query("SELECT * FROM series WHERE id = :id")
    suspend fun get(id: Long): SeriesEntity?

    @Query("SELECT * FROM series WHERE id = :id")
    fun observe(id: Long): Flow<SeriesEntity?>

    @Query("DELETE FROM series WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM series")
    fun observeCount(): Flow<Int>
}
