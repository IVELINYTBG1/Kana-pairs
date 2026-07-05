package com.example.kana_pairs.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KanaDao {

    // --- setup ---
    @Query("SELECT COUNT(*) FROM cards")
    suspend fun cardCount(): Int

    @Insert
    suspend fun insertCards(cards: List<Card>)

    @Update
    suspend fun updateCard(card: Card)

    @Delete
    suspend fun deleteCard(card: Card)

    @Query("SELECT MAX(id) FROM cards")
    suspend fun maxCardId(): Int?

    // --- study queue ---
    @Query("SELECT * FROM cards WHERE suspended = 0 AND state IN (1, 3) AND due <= :cutoff ORDER BY due LIMIT 1")
    suspend fun nextLearning(cutoff: Long): Card?

    @Query("SELECT * FROM cards WHERE suspended = 0 AND state = 2 AND due <= :now ORDER BY due LIMIT 1")
    suspend fun nextReview(now: Long): Card?

    @Query("SELECT * FROM cards WHERE suspended = 0 AND state = 0 ORDER BY ord LIMIT 1")
    suspend fun nextNew(): Card?

    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state IN (1, 3) AND due <= :cutoff")
    suspend fun learningCount(cutoff: Long): Int

    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state = 2 AND due <= :now")
    suspend fun reviewCount(now: Long): Int

    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state = 0")
    suspend fun newCount(): Int

    @Query("SELECT COUNT(*) FROM cards WHERE firstReviewDay = :day")
    suspend fun introducedOn(day: Long): Int

    // --- reactive (home screen) ---
    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state IN (1, 3) AND due <= :cutoff")
    fun learningCountFlow(cutoff: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state = 2 AND due <= :now")
    fun reviewCountFlow(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards WHERE suspended = 0 AND state = 0")
    fun newCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards WHERE firstReviewDay = :day")
    fun introducedOnFlow(day: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards WHERE state != 0")
    fun seenCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards WHERE state = 2 AND ivl >= 21")
    fun matureCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards")
    fun totalCountFlow(): Flow<Int>

    @Query("SELECT MIN(due) FROM cards WHERE suspended = 0 AND state IN (1, 2, 3)")
    fun nextDueFlow(): Flow<Long?>

    @Query("SELECT * FROM cards ORDER BY ord")
    fun allCardsFlow(): Flow<List<Card>>

    // --- review log ---
    @Insert
    suspend fun insertLog(log: ReviewLog): Long

    @Query("DELETE FROM revlog WHERE id = :id")
    suspend fun deleteLog(id: Long)

    @Query("SELECT dayIdx, COUNT(*) AS n FROM revlog GROUP BY dayIdx")
    fun heatmapFlow(): Flow<List<DayCount>>

    @Query("SELECT COALESCE(SUM(xp), 0) FROM revlog WHERE dayIdx = :day")
    fun xpOnFlow(day: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM revlog")
    fun totalReviewsFlow(): Flow<Int>

    @Query("SELECT DISTINCT dayIdx FROM revlog ORDER BY dayIdx DESC")
    suspend fun reviewDays(): List<Long>

    @Query("SELECT DISTINCT dayIdx FROM revlog ORDER BY dayIdx DESC")
    fun reviewDaysFlow(): Flow<List<Long>>

    // --- sync ---
    @Query("SELECT * FROM cards")
    suspend fun allCardsOnce(): List<Card>

    @Query("SELECT * FROM revlog")
    suspend fun allLogsOnce(): List<ReviewLog>

    @Insert
    suspend fun insertLogs(logs: List<ReviewLog>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCards(cards: List<Card>)

    @Query("DELETE FROM cards WHERE id IN (:ids)")
    suspend fun deleteCardsByIds(ids: List<Int>)

    @Query("SELECT * FROM tombstones")
    suspend fun allTombstones(): List<Tombstone>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTombstones(tombstones: List<Tombstone>)
}
