package com.example.kana_pairs.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.kana_pairs.domain.CardDto
import com.example.kana_pairs.domain.Category
import com.example.kana_pairs.domain.LogDto
import com.example.kana_pairs.domain.SchedState
import com.example.kana_pairs.domain.Scheduler

@Entity(tableName = "cards")
data class Card(
    @PrimaryKey val id: Int,
    val type: Int,
    val script: Int,
    /** What's shown on the front: a kana glyph or a word. */
    val front: String,
    /** For kana: the partner glyph in the other script. Empty for words. */
    val pair: String,
    val romaji: String,
    /** English meaning; empty for bare kana. */
    val meaning: String,
    val category: Int,
    /** New-card introduction order. Negative for user words: they go first. */
    val ord: Int,
    // --- scheduling ---
    val state: Int = 0,
    val step: Int = 0,
    val ease: Double = Scheduler.START_EASE,
    val ivl: Double = 0.0,
    val due: Long = 0,
    val lapses: Int = 0,
    val reps: Int = 0,
    val suspended: Boolean = false,
    /** Day index when first studied, -1 if never; used for the daily new-card limit. */
    val firstReviewDay: Long = -1,
    /** Last local change, for last-writer-wins sync merging. */
    val modifiedAt: Long = 0,
)

val Card.isCustom: Boolean get() = category == Category.CUSTOM

fun Card.sched() = SchedState(state, step, ease, ivl, due, lapses, reps)

fun Card.applySched(s: SchedState) = copy(
    state = s.state, step = s.step, ease = s.ease,
    ivl = s.ivlDays, due = s.due, lapses = s.lapses, reps = s.reps,
)

@Entity(tableName = "revlog")
data class ReviewLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Int,
    val ts: Long,
    val dayIdx: Long,
    val rating: Int,
    val xp: Int,
    val stateAfter: Int,
    val ivlAfter: Double,
)

/** Remembers deletions so sync doesn't resurrect deleted cards. */
@Entity(tableName = "tombstones")
data class Tombstone(
    @PrimaryKey val cardId: Int,
    val deletedAt: Long,
)

data class DayCount(val dayIdx: Long, val n: Int)

data class LogKey(val cardId: Int, val ts: Long)

// --- DTO mapping for sync / shared seed ---

fun Card.toDto() = CardDto(
    id, type, script, front, pair, romaji, meaning, category, ord,
    state, step, ease, ivl, due, lapses, reps, suspended, firstReviewDay, modifiedAt,
)

fun CardDto.toCard() = Card(
    id, type, script, front, pair, romaji, meaning, category, ord,
    state, step, ease, ivl, due, lapses, reps, suspended, firstReviewDay, modifiedAt,
)

fun ReviewLog.toDto() = LogDto(cardId, ts, dayIdx, rating, xp, stateAfter, ivlAfter)

fun LogDto.toLog() = ReviewLog(0, cardId, ts, dayIdx, rating, xp, stateAfter, ivlAfter)
