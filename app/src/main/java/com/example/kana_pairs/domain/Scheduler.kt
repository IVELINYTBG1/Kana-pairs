package com.example.kana_pairs.domain

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * A faithful port of Anki's SM-2 scheduler (default deck options),
 * minus the decks. Pure Kotlin, unit-testable on the JVM.
 */

enum class Rating(val value: Int) { AGAIN(1), HARD(2), GOOD(3), EASY(4) }

object CardState {
    const val NEW = 0
    const val LEARNING = 1
    const val REVIEW = 2
    const val RELEARNING = 3
}

/** The scheduling-relevant slice of a card. */
data class SchedState(
    val state: Int,
    val step: Int,
    val ease: Double,
    val ivlDays: Double,
    val due: Long,
    val lapses: Int,
    val reps: Int,
    /** Set when this answer crossed the leech threshold; caller should suspend the card. */
    val leech: Boolean = false,
)

fun xpFor(rating: Rating): Int = when (rating) {
    Rating.AGAIN -> 2
    Rating.HARD -> 5
    Rating.GOOD -> 10
    Rating.EASY -> 10
}

/**
 * Streak of consecutive study days ending today (or yesterday, i.e. still
 * salvageable today). [reviewDaysDesc] must be distinct day indexes, newest first.
 */
fun currentStreak(reviewDaysDesc: List<Long>, today: Long): Int {
    val first = reviewDaysDesc.firstOrNull() ?: return 0
    if (first != today && first != today - 1) return 0
    var expected = first
    var streak = 0
    for (d in reviewDaysDesc) {
        if (d == expected) {
            streak++
            expected--
        } else if (d < expected) break
    }
    return streak
}

object Scheduler {
    // Anki's default deck options.
    val LEARNING_STEPS_MIN = listOf(1L, 10L)
    val RELEARNING_STEPS_MIN = listOf(10L)
    const val GRADUATING_IVL = 1.0
    const val EASY_IVL = 4.0
    const val START_EASE = 2.5
    const val MIN_EASE = 1.3
    const val HARD_MULT = 1.2
    const val EASY_BONUS = 1.3
    const val LAPSE_IVL_MULT = 0.0 // "new interval" 0% — lapsed cards restart at 1d
    const val MIN_IVL = 1.0
    const val MAX_IVL = 36500.0
    const val LEECH_LAPSES = 8
    const val LEARN_AHEAD_MS = 20L * MINUTE_MS

    fun answer(s: SchedState, rating: Rating, now: Long, fuzz: Boolean = true): SchedState {
        val base = when (s.state) {
            CardState.NEW, CardState.LEARNING ->
                answerLearning(s, rating, now, LEARNING_STEPS_MIN, relearning = false)
            CardState.RELEARNING ->
                answerLearning(s, rating, now, RELEARNING_STEPS_MIN, relearning = true)
            else -> answerReview(s, rating, now)
        }
        val fuzzed = if (fuzz && base.state == CardState.REVIEW && base.ivlDays > 2.5) {
            val delta = max(1.0, base.ivlDays * 0.05)
            val ivl = (base.ivlDays + Random.nextDouble(-delta, delta))
                .roundToInt().toDouble().coerceIn(MIN_IVL, MAX_IVL)
            base.copy(ivlDays = ivl, due = dueForIvl(now, ivl))
        } else base
        return fuzzed.copy(reps = s.reps + 1)
    }

    /** Button label preview, e.g. "<1m", "10m", "4d", "2.1mo" — like Anki shows above its buttons. */
    fun previewLabel(s: SchedState, rating: Rating, now: Long): String {
        val next = answer(s, rating, now, fuzz = false)
        return if (next.state == CardState.LEARNING || next.state == CardState.RELEARNING) {
            formatMillis(next.due - now)
        } else {
            formatDays(next.ivlDays)
        }
    }

    private fun dueForIvl(now: Long, ivlDays: Double): Long =
        dayStartMillis(dayIndexOf(now) + ivlDays.roundToInt())

    private fun answerLearning(
        s: SchedState,
        rating: Rating,
        now: Long,
        steps: List<Long>,
        relearning: Boolean,
    ): SchedState {
        val learnState = if (relearning) CardState.RELEARNING else CardState.LEARNING
        return when (rating) {
            Rating.AGAIN -> s.copy(state = learnState, step = 0, due = now + steps[0] * MINUTE_MS)

            Rating.HARD -> {
                val delayMin = when {
                    s.step == 0 && steps.size > 1 -> (steps[0] + steps[1]) / 2.0
                    steps.size == 1 -> steps[0] * 1.5
                    else -> steps[s.step.coerceAtMost(steps.lastIndex)].toDouble()
                }
                s.copy(state = learnState, due = now + (delayMin * MINUTE_MS).toLong())
            }

            Rating.GOOD -> {
                if (relearning) {
                    // Graduate back to review with the post-lapse interval.
                    val ivl = max(MIN_IVL, s.ivlDays)
                    s.copy(state = CardState.REVIEW, step = 0, ivlDays = ivl, due = dueForIvl(now, ivl))
                } else {
                    val next = s.step + 1
                    if (next >= steps.size) {
                        s.copy(
                            state = CardState.REVIEW, step = 0,
                            ivlDays = GRADUATING_IVL, due = dueForIvl(now, GRADUATING_IVL),
                        )
                    } else {
                        s.copy(state = CardState.LEARNING, step = next, due = now + steps[next] * MINUTE_MS)
                    }
                }
            }

            Rating.EASY -> {
                val ivl = if (relearning) max(MIN_IVL, s.ivlDays) + 1 else EASY_IVL
                s.copy(state = CardState.REVIEW, step = 0, ivlDays = ivl, due = dueForIvl(now, ivl))
            }
        }
    }

    private fun answerReview(s: SchedState, rating: Rating, now: Long): SchedState {
        val today = dayIndexOf(now)
        val late = max(0L, today - dayIndexOf(s.due)).toDouble()

        if (rating == Rating.AGAIN) {
            val lapses = s.lapses + 1
            val leech = lapses >= LEECH_LAPSES && (lapses - LEECH_LAPSES) % max(1, LEECH_LAPSES / 2) == 0
            return s.copy(
                state = CardState.RELEARNING,
                step = 0,
                ease = max(MIN_EASE, s.ease - 0.20),
                ivlDays = max(MIN_IVL, s.ivlDays * LAPSE_IVL_MULT),
                due = now + RELEARNING_STEPS_MIN[0] * MINUTE_MS,
                lapses = lapses,
                leech = leech,
            )
        }

        // Anki keeps the three buttons strictly increasing: hard < good < easy.
        val hardIvl = max(s.ivlDays * HARD_MULT, s.ivlDays + 1)
        val goodIvl = max((s.ivlDays + late / 2) * s.ease, hardIvl + 1)
        val easyIvl = max((s.ivlDays + late) * s.ease * EASY_BONUS, goodIvl + 1)

        val (ivl, ease) = when (rating) {
            Rating.HARD -> hardIvl to max(MIN_EASE, s.ease - 0.15)
            Rating.GOOD -> goodIvl to s.ease
            else -> easyIvl to s.ease + 0.15
        }
        val bounded = ivl.roundToInt().toDouble().coerceIn(MIN_IVL, MAX_IVL)
        return s.copy(state = CardState.REVIEW, ease = ease, ivlDays = bounded, due = dueForIvl(now, bounded))
    }
}
